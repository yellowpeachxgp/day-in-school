package cn.edu.haut.campus.core.guide

import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.packages.datapack.DisDatapackKind
import cn.edu.haut.campus.core.timeline.BusyLevel
import cn.edu.haut.campus.core.timeline.DefaultTimelineService
import cn.edu.haut.campus.core.timeline.TimeWindow
import cn.edu.haut.campus.core.timeline.TimelineFilter
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.core.timeline.TimelineTextSafety
import cn.edu.haut.campus.core.timeline.TimelineTimeSemantics
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GuideTimelineSourceTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val clock = Clock.fixed(Instant.parse("2026-11-28T12:00:00Z"), ZoneOffset.UTC)
    private val window = TimeWindow(
        Instant.parse("2026-03-02T00:00:00Z"),
        Instant.parse("2026-03-06T00:00:00Z")
    )

    @Test
    fun scheduled_procedure_step_projects_timed_tentative_event() = runTest {
        val pack = procedurePack()
        val store = InMemoryGuideProgressStore()
        val runner = FlowRunner(store, clock)
        runner.start(GuideTestFixtures.scope, pack, "student-certificate")
        runner.scheduleStep(
            GuideTestFixtures.scope,
            pack,
            "student-certificate",
            "prepare",
            Instant.parse("2026-03-02T01:00:00Z"),
            Duration.ofMinutes(30)
        )
        val source = GuideTimelineSource(listOf(pack), store, zone)

        val events = source.observe(GuideTestFixtures.scope, window).first()

        assertEquals(1, events.size)
        val event = events.single()
        assertEquals(TimelineKind.PROCEDURE_STEP, event.kind)
        assertEquals(TimelineTimeSemantics.TIMED, event.timeSemantics)
        assertEquals(Instant.parse("2026-03-02T01:30:00Z"), event.end)
        assertEquals(BusyLevel.TENTATIVE, event.busy)
        assertEquals("guide", event.id.sourceId)
        assertEquals("prepare", event.sourceMetadata["stepId"])
        assertEquals("haut/lianhuajie/service/student-affairs", event.place?.id)
    }

    @Test
    fun step_without_positive_duration_is_uncertain_never_fake_deadline() = runTest {
        val item = GuideTestFixtures.simpleProcedure()
        val pack = GuideTestFixtures.guidePackage(DisDatapackKind.PROCEDURE_GUIDE, listOf(item))
        val store = InMemoryGuideProgressStore()
        val runner = FlowRunner(store, clock)
        runner.start(GuideTestFixtures.scope, pack, "simple")
        runner.scheduleStep(
            GuideTestFixtures.scope,
            pack,
            "simple",
            "only",
            Instant.parse("2026-03-02T02:00:00Z")
        )
        val source = GuideTimelineSource(listOf(pack), store, zone)

        val event = source.observe(GuideTestFixtures.scope, window).first().single()

        assertEquals(TimelineTimeSemantics.UNCERTAIN, event.timeSemantics)
        assertEquals(null, event.end)
        assertEquals(BusyLevel.FREE, event.busy)
        assertEquals(null, event.place)
        assertTrue(event.isTimeUncertain)
    }

    @Test
    fun tracked_opportunity_deadline_projects_deadline_point_event() = runTest {
        val pack = opportunityPack()
        val store = InMemoryGuideProgressStore()
        val tracker = OpportunityProgressTracker(store, clock)
        tracker.track(GuideTestFixtures.scope, pack, "innovation-grant")
        val source = GuideTimelineSource(listOf(pack), store, zone)

        val event = source.observe(GuideTestFixtures.scope, window).first().single()

        assertEquals(TimelineKind.OPPORTUNITY_MILESTONE, event.kind)
        assertEquals(TimelineTimeSemantics.DEADLINE, event.timeSemantics)
        assertEquals(Instant.parse("2026-03-05T08:00:00Z"), event.start)
        assertEquals(null, event.end)
        assertEquals(BusyLevel.FREE, event.busy)
        assertEquals("innovation-grant", event.sourceMetadata["itemId"])
    }

    @Test
    fun personal_reminders_without_official_deadline_keep_identity_and_private_notes_out_of_timeline() = runTest {
        val item = GuideTestFixtures.opportunity().copy(deadlineAt = null)
        val pack = GuideTestFixtures.guidePackage(DisDatapackKind.OPPORTUNITY_CATALOG, listOf(item))
        val store = InMemoryGuideProgressStore()
        val scope = GuideTestFixtures.scope
        val tracker = OpportunityProgressTracker(store, clock)
        tracker.track(scope, pack, item.id)
        val source = GuideTimelineSource(listOf(pack), store, zone)
        val task = OpportunityTask("mock", "核对个人编号", Instant.parse("2026-03-02T02:00:00Z"), "个人凭证")
        tracker.replaceTasks(scope, pack, item.id, emptyList(), listOf(task, task.copy(id = "no-time", at = null)))
        val first = source.observe(scope, window).first().single()
        assertEquals(task.at, first.start)
        assertEquals(null, first.place)
        assertEquals(BusyLevel.FREE, first.busy)
        assertTrue("deadlineAt" !in first.sourceMetadata && !first.toString().contains("个人凭证"))
        val changed = task.copy(at = task.at?.plusSeconds(60), completed = true)
        tracker.replaceTasks(scope, pack, item.id, listOf(task, task.copy(id = "no-time", at = null)), listOf(changed))
        val next = source.observe(scope, window).first().single()
        assertEquals(first.id, next.id)
        assertEquals(changed.at, next.start)
        assertEquals(cn.edu.haut.campus.core.timeline.EventStatus.DONE, next.status)
        tracker.replaceTasks(scope, pack, item.id, listOf(changed), emptyList())
        assertTrue(source.observe(scope, window).first().isEmpty())
    }

    @Test
    fun untracked_opportunity_does_not_pollute_personal_timeline() = runTest {
        val pack = opportunityPack()
        val store = InMemoryGuideProgressStore()
        val source = GuideTimelineSource(listOf(pack), store, zone)

        val events = source.observe(GuideTestFixtures.scope, window).first()

        assertTrue(events.isEmpty())
    }

    @Test
    fun control_characters_in_procedure_step_title_do_not_crash_projection_and_roundtrip() = runTest {
        val rawTitle = "准备\n\u0001\u0085材料"
        val baseItem = GuideTestFixtures.branchProcedure()
        val item = baseItem.copy(
            steps = baseItem.steps.map { step ->
                if (step.id == "prepare") step.copy(title = rawTitle) else step
            }
        )
        val pack = GuideTestFixtures.guidePackage(DisDatapackKind.PROCEDURE_GUIDE, listOf(item))
        val store = InMemoryGuideProgressStore()
        val runner = FlowRunner(store, clock)
        runner.start(GuideTestFixtures.scope, pack, "student-certificate")
        runner.scheduleStep(
            GuideTestFixtures.scope,
            pack,
            "student-certificate",
            "prepare",
            Instant.parse("2026-03-02T01:00:00Z"),
            Duration.ofMinutes(30)
        )
        val source = GuideTimelineSource(listOf(pack), store, zone)

        val event = source.observe(GuideTestFixtures.scope, window).first().single()

        assertTrue(event.title.none { it.isISOControl() })
        assertTrue(event.title.any { it == '\uFFFD' })
        assertEquals(rawTitle, TimelineTextSafety.decodeLosslessText(event.sourceMetadata, "guide.title"))
    }

    @Test
    fun control_characters_in_opportunity_title_do_not_crash_deadline_projection_and_roundtrip() = runTest {
        val rawItemTitle = "创新\n\u0007项目"
        val item = GuideTestFixtures.opportunity().copy(title = rawItemTitle)
        val pack = GuideTestFixtures.guidePackage(DisDatapackKind.OPPORTUNITY_CATALOG, listOf(item))
        val store = InMemoryGuideProgressStore()
        val tracker = OpportunityProgressTracker(store, clock)
        tracker.track(GuideTestFixtures.scope, pack, "innovation-grant")
        val source = GuideTimelineSource(listOf(pack), store, zone)

        val event = source.observe(GuideTestFixtures.scope, window).first().single()

        assertTrue(event.title.none { it.isISOControl() })
        assertEquals(rawItemTitle + " 截止", TimelineTextSafety.decodeLosslessText(event.sourceMetadata, "guide.title"))
    }

    @Test
    fun stale_and_invalid_runs_do_not_hide_other_merged_events() = runTest {
        val scope = GuideTestFixtures.scope
        val staleItem = GuideTestFixtures.branchProcedure()
        val brokenItem = GuideTestFixtures.simpleProcedure("broken")
        val goodItem = GuideTestFixtures.simpleProcedure()
        val pack = GuideTestFixtures.guidePackage(
            DisDatapackKind.PROCEDURE_GUIDE, listOf(staleItem, brokenItem, goodItem)
        )
        val opportunity = opportunityPack()
        val store = InMemoryGuideProgressStore()
        val runner = FlowRunner(store, clock)
        val start = Instant.parse("2026-03-02T01:00:00Z")
        runner.start(scope, pack, staleItem.id)
        val stale = runner.scheduleStep(scope, pack, staleItem.id, "prepare", start).snapshot
            .copy(artifactSha256 = "e".repeat(64), revision = 3)
        store.saveProcedureRun(stale)
        val broken = runner.start(scope, pack, brokenItem.id).snapshot
            .copy(answers = mapOf("missing" to "answer"), scheduledSteps = mapOf("only" to ScheduledStep(start)))
        store.saveProcedureRun(broken)
        runner.start(scope, pack, goodItem.id)
        runner.scheduleStep(scope, pack, goodItem.id, "only", start)
        OpportunityProgressTracker(store, clock).track(scope, opportunity, "innovation-grant")
        val service = DefaultTimelineService(GuideTimelineSource(listOf(pack, opportunity), store, zone))

        val events = service.observe(scope, window, TimelineFilter.ALL).first()

        assertEquals(listOf(goodItem.id, "innovation-grant"), events.map { it.sourceMetadata["itemId"] })
        assertEquals(stale, store.loadProcedureRun(scope, pack.packId, staleItem.id))
    }

    @Test
    fun guide_source_passes_default_timeline_service_consistency_merge() = runTest {
        val pack = opportunityPack()
        val store = InMemoryGuideProgressStore()
        val tracker = OpportunityProgressTracker(store, clock)
        tracker.track(GuideTestFixtures.scope, pack, "innovation-grant")
        val service = DefaultTimelineService(GuideTimelineSource(listOf(pack), store, zone))

        val events = service.observe(GuideTestFixtures.scope, window, TimelineFilter.ALL).first()

        assertEquals(1, events.size)
        assertEquals(TimelineKind.OPPORTUNITY_MILESTONE, events.single().kind)
    }

    @Test
    fun unreadable_procedure_progress_does_not_stop_opportunity_projection() = runTest {
        val scope = GuideTestFixtures.scope
        val opportunity = opportunityPack()
        val store = InMemoryGuideProgressStore()
        OpportunityProgressTracker(store, clock).track(scope, opportunity, "innovation-grant")
        val unreadable = object : GuideProgressStore by store {
            override fun observeProcedureRuns(scope: SchoolAccountScope): Flow<List<ProcedureRunSnapshot>> = flow {
                throw GuidePersistenceException("旧流程快照无法解码")
            }
        }
        val service = DefaultTimelineService(GuideTimelineSource(listOf(procedurePack(), opportunity), unreadable, zone))

        val events = service.observe(scope, window, TimelineFilter.ALL).first()

        assertEquals(TimelineKind.OPPORTUNITY_MILESTONE, events.single().kind)
    }

    private fun procedurePack() = GuideTestFixtures.guidePackage(
        DisDatapackKind.PROCEDURE_GUIDE,
        listOf(GuideTestFixtures.branchProcedure())
    )

    private fun opportunityPack() = GuideTestFixtures.guidePackage(
        DisDatapackKind.OPPORTUNITY_CATALOG,
        listOf(GuideTestFixtures.opportunity())
    )
}
