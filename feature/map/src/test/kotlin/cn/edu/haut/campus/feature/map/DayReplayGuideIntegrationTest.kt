package cn.edu.haut.campus.feature.map.replay

import cn.edu.haut.campus.core.guide.FlowRunner
import cn.edu.haut.campus.core.guide.GuideTimelineSource
import cn.edu.haut.campus.core.guide.InMemoryGuideProgressStore
import cn.edu.haut.campus.core.guide.android.EmbeddedHautProcedurePack
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.timeline.CourseScheduleTimelineSnapshot
import cn.edu.haut.campus.core.timeline.ExamTimelineSnapshot
import cn.edu.haut.campus.core.timeline.PersonalEventTimelineInputProvider
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.feature.map.preview.DayReplayPreviewFixtures
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 以应用内签名办事资料和正式流程引擎验证从登记、共享时间流到通勤计划的读取。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DayReplayGuideIntegrationTest {
    private val date = LocalDate.of(2026, 11, 30)
    private val zone = ZoneId.of("Asia/Shanghai")
    private val scope = SchoolAccountScope(SchoolId("haut"), AccountId("sample"), ProfileId("sample-profile"))

    @Test
    fun scheduledLibraryVisitEntersComparisonAndUnschedulingRemovesOnlyThatVisit() = runBlocking {
        val pack = EmbeddedHautProcedurePack.load(RuntimeEnvironment.getApplication(), date)
        val store = InMemoryGuideProgressStore()
        val runner = FlowRunner(store)
        val procedure = "library-card-loss-report"
        val step = "report-library-loss"
        runner.start(scope, pack, procedure)
        runner.scheduleStep(scope, pack, procedure, step, date.atTime(10, 0).atZone(zone).toInstant(), Duration.ofMinutes(15))
        val evidence = DataProvenance(
            providerId = "test", schoolId = scope.schoolId, accountId = scope.accountId, sourceSystem = "test"
        )
        val projection = DayReplayEventsProjection(
            accountScope = scope,
            zone = zone,
            currentTermFlow = flowOf(null),
            courseSnapshots = flowOf(CourseScheduleTimelineSnapshot(zone, evidence, 1)),
            examSnapshots = flowOf(ExamTimelineSnapshot(zone, evidence, 1)),
            personalInputProvider = PersonalEventTimelineInputProvider { _, _ -> flowOf(emptyList()) },
            guideSource = GuideTimelineSource(listOf(pack), store, zone),
            nowDate = { date }
        )
        val event = projection.observeEvents().first().single()
        assertEquals(TimelineKind.PROCEDURE_STEP, event.kind)
        val visit = DayReplayTimelineMapper.toStopInput(event, zone, emptyMap())
        assertEquals("b_lib", visit.buildingIdHint)
        val library = DayReplayPreviewFixtures.library
        val wrongCampus = library.copy(campusId = "songshanlu")
        assertNull(resolveReplayBuilding(visit, mapOf(library.id to wrongCampus), listOf(wrongCampus), emptyList()))
        val buildings = DayReplayPreviewFixtures.fixtureBuildings
        val lookup = buildings.associateBy { it.id }
        val estimator = NavigatorWalkingLegEstimator(buildings)
        val lesson = visit.copy(
            eventId = "course:morning", kind = TimelineKind.COURSE, title = "上午课程",
            startMinute = 480, endMinute = 560, buildingIdHint = "b_t3"
        )
        fun plan(inputs: List<DayReplayStopInput>) = DayReplayEngine.buildPlan(
            "当日安排", date, inputs, { resolveReplayBuilding(it, lookup, buildings, emptyList()) },
            ReplayTravelTimeMatrix(lookup, estimator), estimator
        )
        val comparison = DayReplayEngine.compare(plan(listOf(lesson)), plan(listOf(lesson, visit)))
        assertEquals(1, comparison.deltaCrossings)
        assertTrue(comparison.deltaMeters > 0)
        assertEquals(library, comparison.alternate.stops.last().building)
        runner.unscheduleStep(scope, pack, procedure, step)
        assertTrue(projection.observeEvents().first().isEmpty())
    }
}
