package cn.edu.haut.campus.feature.map.simulation

import cn.edu.haut.campus.core.location.GisBuildingFootprint
import cn.edu.haut.campus.core.location.GisCampusVectorDataset
import cn.edu.haut.campus.core.location.GisGeoPoint
import cn.edu.haut.campus.core.model.Building
import cn.edu.haut.campus.core.model.CampusCategory
import cn.edu.haut.campus.core.timeline.EventStatus
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.feature.map.replay.DayReplayStop
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteRehearsalTest {
    private val date = LocalDate.of(2026, 12, 21)
    private val from = TeachingDistrict.south
    private val router = DistrictRouter(WalkScenario(reserve = 5))
    private val node = TeachingDistrict.points.getValue("r_t3_gate")
    private val building = Building("b_t3", "lianhuajie", "合成教学楼", "用例", node.lat, node.lon,
        CampusCategory.TEACHING_BUILDING, emptyList(), "", date)
    private val exam = DayReplayStop("exam", TimelineKind.EXAM, "合成考试", 3, 80, null, building, EventStatus.SCHEDULED)

    @Test fun 报到不指定官方地点并按手选起终点规划() {
        val targets = guideTargets(GuidePurpose.ARRIVAL, emptyList())
        assertTrue(targets.all { it.deadline == null && it.entry != null && it.entry in TeachingDistrict.entrances.values })
        val goal = targets.single { it.entry == node.id }
        assertNull(router.rehearse(date, node.id, goal))
        val route = requireNotNull(router.rehearse(date, from, goal))
        assertNull(route.latestDeparture)
        assertEquals(from, route.legs.first().points.first().id)
        assertEquals(node.id, route.legs.last().points.last().id)
        assertEquals(route.walking + 5, route.total)
        val closed = DistrictRouter(WalkScenario(closedEntry = node.id))
        assertNull(closed.rehearse(date, from, goal))
        assertTrue(guideTargets(GuidePurpose.LEAVING, emptyList()).any { it.entry == from })
    }

    @Test fun 考试与办事按本人日程分开且缺考场不连线() {
        val missing = exam.copy(eventId = "待定考场", building = null)
        val work = exam.copy(eventId = "办理", kind = TimelineKind.PROCEDURE_STEP)
        val cancelled = exam.copy(eventId = "取消", status = EventStatus.CANCELLED_TODAY)
        val list = listOf(exam, missing, work, cancelled)
        val targets = guideTargets(GuidePurpose.EXAM, list)
        assertEquals(2, targets.size)
        assertNull(router.rehearse(date, from, targets.last()))
        val examWalk = requireNotNull(router.rehearse(date, from, targets.first()))
        assertEquals(date.minusDays(1), examWalk.latestDeparture?.toLocalDate())
        assertEquals(date.atStartOfDay().plusMinutes(3), examWalk.latestDeparture?.plusMinutes(examWalk.total.toLong()))
        assertEquals(node.id, guideTargets(GuidePurpose.PROCEDURE, list).single().entry)
        assertTrue(guideTargets(GuidePurpose.EXAM, emptyList()).isEmpty())
    }

    @Test fun 假设排队只计入经停且任一段断路就停止() {
        val goal = GuideTarget("合成终点", node.id, 600)
        val queue = QueueAssumption(5, 30)
        val direct = requireNotNull(router.rehearse(date, from, goal, queue = queue, stopMinutes = 15))
        val detour = requireNotNull(router.rehearse(date, from, goal, "r_lib_gate", queue, 15))
        assertEquals(0, direct.queue + direct.stay)
        assertEquals(3, detour.queue)
        assertEquals(2, detour.legs.size)
        assertEquals(detour.walking + 3 + 15 + 5, detour.total)
        assertTrue(detour.latestDeparture!! < direct.latestDeparture!!)
        assertNull(DistrictRouter(WalkScenario(closedEntry = "r_lib_gate")).rehearse(date, from, goal, "r_lib_gate"))
    }

    @Test fun 片区缺轮廓不补楼体且切面和视角确实改变投影() {
        val ring = listOf(node, TeachingDistrict.points.getValue("r_s_t3"), TeachingDistrict.points.getValue("r_s_t4"))
            .map { GisGeoPoint(it.lat, it.lon) }
        val valid = GisBuildingFootprint("fixture", null, "合成轮廓", null, 0, 4, null,
            node.lat, node.lon, ring + ring.first(), building.id)
        val dataset = GisCampusVectorDataset(emptyList(), emptyList(), listOf(valid, valid.copy(outerRing = emptyList()),
            valid.copy(centerLat = Double.NaN), valid.copy(outerRing = ring + GisGeoPoint(0.0, 0.0))), emptyList(), 0L, false)
        assertTrue(districtShells(null).isEmpty())
        val shell = districtShells(dataset).single()
        assertEquals(3, shell.ring.size)
        val camera = DistrictCamera(600f, 400f, 0f, 45f, 1f)
        val walls = camera.shellFaces(shell, null)
        assertEquals(4, walls.size)
        assertNotEquals(walls.last(), camera.shellFaces(shell, 1).last())
        assertEquals(walls, camera.shellFaces(shell, 42))
        val turned = DistrictCamera(600f, 400f, 90f, 45f, 1f)
        assertNotEquals(walls, turned.shellFaces(shell, null))
        assertFalse(walls.flatten().any { !it.x.isFinite() || !it.y.isFinite() })
    }
}
