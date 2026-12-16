package cn.edu.haut.campus.feature.map.replay

import androidx.room.Room
import cn.edu.haut.campus.core.campusgraph.LegacyCampusGraphMigration
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.guide.GuideTimelineSource
import cn.edu.haut.campus.core.guide.InMemoryGuideProgressStore
import cn.edu.haut.campus.core.guide.OpportunityApplicationStatus
import cn.edu.haut.campus.core.guide.OpportunityProgressTracker
import cn.edu.haut.campus.core.guide.OpportunityTask
import cn.edu.haut.campus.core.guide.android.EmbeddedHautOpportunityPack
import cn.edu.haut.campus.core.guide.android.GuideAndroidRuntimeRegistry
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.PlaceRef
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.timeline.CourseScheduleTimelineSnapshot
import cn.edu.haut.campus.core.timeline.ExamTimelineSnapshot
import cn.edu.haut.campus.core.timeline.PersonalEventTimelineInputProvider
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.core.timeline.TimelineSource
import cn.edu.haut.campus.feature.map.preview.DayReplayPreviewFixtures
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class DayReplayGuideProgressTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val date = LocalDate.of(2026, 12, 16)
    private val scope = SchoolAccountScope(SchoolId("haut"), AccountId("sample"), ProfileId("sample-profile"))
    private val opportunity = "physics-cupt-school-selection"

    private fun projection(guide: TimelineSource?, account: SchoolAccountScope = scope): DayReplayEventsProjection {
        val evidence = DataProvenance(
            providerId = "test", schoolId = account.schoolId, accountId = account.accountId, sourceSystem = "test"
        )
        return DayReplayEventsProjection(
            accountScope = account, zone = zone, currentTermFlow = flowOf(null),
            courseSnapshots = flowOf(CourseScheduleTimelineSnapshot(zone, evidence, 1)),
            examSnapshots = flowOf(ExamTimelineSnapshot(zone, evidence, 1)),
            personalInputProvider = PersonalEventTimelineInputProvider { _, _ -> flowOf(emptyList()) },
            guideSource = guide, nowDate = { date }
        )
    }

    private fun plan(inputs: List<DayReplayStopInput>): DayReplayPlan {
        val buildings = DayReplayPreviewFixtures.fixtureBuildings
        val lookup = buildings.associateBy { it.id }
        val estimator = NavigatorWalkingLegEstimator(buildings)
        return DayReplayEngine.buildPlan(
            "当日安排", date, inputs, { resolveReplayBuilding(it, lookup, buildings, emptyList()) },
            ReplayTravelTimeMatrix(lookup, estimator), estimator
        )
    }

    @Test
    fun sharedDatabaseKeepsPersonalRemindersSeparateFromVisitsAndOtherProfiles() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val database = Room.inMemoryDatabaseBuilder(context, HautDatabase::class.java).build()
        try {
            val runtime = GuideAndroidRuntimeRegistry.hautGuide(context, database, zone, date)
            val procedures = runtime.procedurePackage.getOrThrow()
            val procedure = "library-card-loss-report"
            val step = "report-library-loss"
            runtime.flowRunner.start(scope, procedures, procedure)
            runtime.flowRunner.scheduleStep(scope, procedures, procedure, step,
                date.atTime(10, 0).atZone(zone).toInstant(), Duration.ofMinutes(15))
            val tracker = runtime.opportunityTracker
            val pack = runtime.opportunityPackage
            tracker.track(scope, pack, opportunity)
            val task = OpportunityTask("demo", "私有步骤名称", date.atTime(9, 0).atZone(zone).toInstant(), "私有凭证内容")
            tracker.replaceTasks(scope, pack, opportunity, emptyList(), listOf(task, task.copy(id = "later", at = null)))

            val source = GuideAndroidRuntimeRegistry.hautGuide(context, database, zone, date).timelineSource
            val timeline = projection(source)
            val events = timeline.observeEvents().first().filter { DayReplayTimelineMapper.isOnDate(it, date, zone) }
            val day = plan(events.map { DayReplayTimelineMapper.toStopInput(it, zone, emptyMap()) })
            assertEquals(DayReplayPreviewFixtures.library, day.stops.single().building)
            val reminder = day.reminders.single()
            assertEquals(TimelineKind.OPPORTUNITY_MILESTONE, reminder.kind)
            assertEquals(540, reminder.startMinute)
            assertFalse(task.title in reminder.title || task.note in reminder.title)
            assertTrue(day.legs.isEmpty())
            assertTrue(projection(source, scope.copy(profileId = ProfileId("other"))).observeEvents().first().isEmpty())
            assertTrue(projection(null).observeEvents().first().isEmpty())

            val visit = events.single { it.kind == TimelineKind.PROCEDURE_STEP }
            val campus = LegacyCampusGraphMigration.LIANHUAJIE_CAMPUS_ID
            val room = LegacyCampusGraphMigration.migrateHautLegacySnapshot().rooms(campusId = campus)
                .single { it.roomNumber == "3101" }
            val start = DayReplayTimelineMapper.toStopInput(visit.copy(place = room.ref), zone, emptyMap())
                .copy(eventId = "start", startMinute = 480, endMinute = 510)
            val unknown = DayReplayTimelineMapper.toStopInput(
                visit.copy(place = PlaceRef("haut/lianhuajie/building/unknown", scope.schoolId, campus)), zone, emptyMap()
            ).copy(eventId = "unknown", startMinute = 550, endMinute = 570)
            val end = DayReplayTimelineMapper.toStopInput(visit, zone, emptyMap())
            val direct = plan(listOf(start, reminder, end))
            assertEquals(DayReplayPreviewFixtures.teaching3, direct.stops.first().building)
            assertEquals(DayReplayLegStatus.WALK, direct.legs.single().status)
            val interrupted = plan(listOf(start, reminder, unknown, end))
            assertEquals(listOf("start", "unknown", end.eventId), interrupted.stops.map { it.eventId })
            assertNull(interrupted.stops[1].building)
            assertEquals(2, interrupted.stats.unresolvedLegs)
            assertTrue(interrupted.legs.all { it.waypoints.isEmpty() && it.minutes == null && it.distanceMeters == null })
            assertEquals(0, interrupted.stats.walkMeters)
            assertNull(DayReplayEngine.playbackPosition(interrupted, 560f).latitude)

            tracker.setApplicationStatus(scope, pack, opportunity, OpportunityApplicationStatus.WITHDRAWN)
            assertEquals(visit.id, timeline.observeEvents().first().single().id)
            runtime.flowRunner.unscheduleStep(scope, procedures, procedure, step)
            assertTrue(timeline.observeEvents().first().isEmpty())
        } finally {
            database.close()
        }
    }

    @Test
    fun syntheticDeadlineAtLocalMidnightIsOnlyAReminderOnTheNewDay() = runBlocking {
        val original = EmbeddedHautOpportunityPack.load(RuntimeEnvironment.getApplication(), date)
        val item = requireNotNull(original.opportunityOrNull(opportunity))
        // 仅在合成测试目录中补入边界时间，不为内置项目推测截止日期。
        val pack = original.copy(
            artifactSha256 = "b".repeat(64),
            items = listOf(item.copy(deadlineAt = "2026-12-15T16:00:00Z")),
            itemMetadata = mapOf(item.id to original.metadataFor(item.id))
        )
        val store = InMemoryGuideProgressStore()
        OpportunityProgressTracker(store).track(scope, pack, item.id)
        val event = projection(GuideTimelineSource(listOf(pack), store, zone)).observeEvents().first().single()
        assertTrue(DayReplayTimelineMapper.isOnDate(event, date, zone))
        assertFalse(DayReplayTimelineMapper.isOnDate(event, date.minusDays(1), zone))
        val day = plan(listOf(DayReplayTimelineMapper.toStopInput(event, zone, emptyMap())))
        assertEquals(0, day.reminders.single().startMinute)
        assertTrue(day.stops.isEmpty() && day.legs.isEmpty())
        assertEquals(DayReplayCommuteStats.ZERO, day.stats)
    }
}
