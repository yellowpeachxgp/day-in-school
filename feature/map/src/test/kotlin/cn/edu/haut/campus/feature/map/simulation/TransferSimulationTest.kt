package cn.edu.haut.campus.feature.map.simulation

import cn.edu.haut.campus.core.model.Building
import cn.edu.haut.campus.core.model.CampusCategory
import cn.edu.haut.campus.core.timeline.EventStatus
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.feature.map.replay.DayReplayStop
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TransferSimulationTest {
    private val first = lesson("b_t4", 480)
    private val next = lesson("b_lib", 535)
    private val base = DistrictRouter(WalkScenario())

    private fun lesson(id: String, minute: Int): DayReplayStop {
        val entry = TeachingDistrict.points.getValue(TeachingDistrict.entrances.getValue(id))
        val building = Building(id, "lianhuajie", "合成地点", id, entry.lat, entry.lon,
            CampusCategory.TEACHING_BUILDING, emptyList(), "", LocalDate.of(2026, 1, 1))
        return DayReplayStop(id, TimelineKind.COURSE, "课表用例", minute, minute + 50, null,
            building, EventStatus.SCHEDULED)
    }

    @Test fun 同一课表试排与雨天预留改变风险且不改写原安排() {
        val original = listOf(first, next)
        val a = base.simulate(original)
        val b = base.simulate(trialTimetable(original, next.eventId, 15))
        assertEquals(TransferResult.TIGHT, a.transfers.single().result)
        assertEquals(TransferResult.ENOUGH, b.transfers.single().result)
        assertEquals(a.walkingMetres, b.walkingMetres)
        val rainy = DistrictRouter(WalkScenario(rain = true, reserve = 2)).simulate(original)
        assertTrue(rainy.walkingMinutes > a.walkingMinutes)
        assertEquals(TransferResult.LATE, rainy.transfers.single().result)
        assertEquals(535, next.startMinute)
        assertEquals(TransferResult.OVERLAP,
            base.simulate(trialTimetable(original, next.eventId, -10)).transfers.single().result)
        assertFalse(first.copy(kind = TimelineKind.EXAM).canShift(10))
        assertFalse(first.copy(startMinute = 0).canShift(-5))
    }

    @Test fun 双向封路后绕行且断路和入口关闭均无直线替代() {
        val from = "r_t4_gate"
        val to = "r_lib_gate"
        val regular = requireNotNull(base.route(from, to))
        val road = "4教北侧通道"
        assertTrue(road in regular.roads)
        val diverted = DistrictRouter(WalkScenario(closedRoad = road))
        val detour = requireNotNull(diverted.route(from, to))
        assertTrue(detour.metres > regular.metres)
        assertFalse(road in detour.roads)
        assertFalse(road in requireNotNull(diverted.route(to, from)).roads)
        assertEquals(detour.points.last(), detour.position(1.0))
        val blocked = DistrictRouter(WalkScenario(closedRoad = "图书馆南广场步道"))
        assertNull(blocked.route(from, to))
        assertEquals(TransferResult.BLOCKED, blocked.simulate(listOf(first, next)).transfers.single().result)
        assertNull(DistrictRouter(WalkScenario(closedEntry = to)).route(from, to))
        assertNull(base.route("未知地点", to))
    }

    @Test fun 缺地点及跨校区不推断路线且取消和纯时间项不参与步行() {
        val unknown = lesson("b_t3", 531).copy(building = null)
        val later = next.copy(startMinute = 585, endMinute = 635)
        val day = base.simulate(listOf(first, unknown, later))
        assertEquals(2, day.unknown)
        assertEquals(0, day.walkingMetres)
        assertTrue(day.transfers.all { it.path == null })
        assertNull(day.traveller(531f))
        val other = next.copy(building = next.building!!.copy(campusId = "songshanlu"))
        assertEquals(1, base.simulate(listOf(first, other)).crossCampus)
        assertNull(next.building!!.copy(latitude = Double.NaN).districtEntry())
        assertNull(next.building!!.copy(id = "未收录").districtEntry())
        val filtered = base.simulate(listOf(first, unknown.copy(status = EventStatus.CANCELLED_TODAY),
            unknown.copy(kind = TimelineKind.OPPORTUNITY_MILESTONE), later))
        assertEquals(2, filtered.stops.size)
        assertTrue(filtered.traveller(531f) != null)
        assertNull(filtered.traveller(590f))
        assertNull(base.simulate(listOf(first.copy(endMinute = null), later)).transfers.single().path)
    }

    @Test fun 仅同楼双端有层号时统计上行层数() {
        val same = first.copy(eventId = "第二节", startMinute = 540, endMinute = 590)
        assertNull(base.simulate(listOf(first, same)).knownClimb)
        assertEquals(3, base.simulate(listOf(first, same)) { if (it == first) 1 else 4 }.knownClimb)
        assertNull(base.simulate(listOf(first, next)) { 3 }.knownClimb)
        assertEquals(25, WalkCalibration(predicted = 6, observed = 8).relativePercent)
    }
}
