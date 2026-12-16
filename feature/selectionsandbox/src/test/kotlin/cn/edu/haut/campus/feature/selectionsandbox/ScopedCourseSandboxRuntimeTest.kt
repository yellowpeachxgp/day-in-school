package cn.edu.haut.campus.feature.selectionsandbox

import android.os.Looper
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.selection.ClassSlot
import cn.edu.haut.campus.core.selection.CourseOffering
import cn.edu.haut.campus.core.selection.TeachingClass
import cn.edu.haut.campus.core.selection.TeachingWeeks
import cn.edu.haut.campus.core.selectionsandbox.CourseSandboxPlanner
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxStatus
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxUiAction
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxUiState
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/** 离线合成候选与真实账号库的最小运行切片。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class ScopedCourseSandboxRuntimeTest {
    @Test
    fun runsAgainstLocalOccupancyAndRestoresDraftOnlyInCurrentSession() = runOffline(::exercise)

    @Test
    fun reopenedDraftUsesEditedCandidateTimesWithoutLosingTheSelectedClass() = runOffline(::exerciseCandidateEdit)

    @Test
    fun reopeningAndReplacingFullClassRequiresExplicitRelaxation() = runOffline { coordinator, phase ->
        val previous = coordinator.initialize()
        val profile = coordinator.createOfflineProfile(previous.school, "沙盘满员替补独立档案")
        val session = coordinator.switchProfile(profile.id)
        try {
            exerciseReplacement(coordinator, session, phase)
        } finally {
            coordinator.switchProfile(previous.profileId)
        }
    }

    private suspend fun exerciseReplacement(
        coordinator: AccountSessionCoordinator,
        session: ActiveSession,
        phase: AtomicReference<String>
    ) {
        // 固定本次业务时刻，仍按真实档案时区、课表和作息读取。两次打开使用同一份独立账号库。
        val now = Instant.now()
        val term = addTimetableOccupation(session, now)
        fun runtime() = ScopedCourseSandboxRuntime(coordinator, session, CourseSandboxCatalogSource.Unavailable) { now }
        fun model(store: ScopedCourseSandboxRuntime) = CourseSandboxViewModel(
            store::loadPage, store, store::export, nowProvider = { now }, saveCandidates = store::saveCandidates
        )
        val first = runtime()
        val baseline = first.loadPage().input
        assertEquals(term, baseline.termId)
        assertTrue(baseline.draft.isEmpty && baseline.offerings.isEmpty())
        assertTrue(baseline.fixedEvents.isNotEmpty())
        assertTrue(baseline.fixedEvents.all { "合成固定上课占用" in it.title })
        val grid = baseline.timeGrid
        val afternoon = grid.periodTimes.values.first {
            it.start >= LocalTime.NOON && it.start < LocalTime.of(18, 0)
        }.section
        val catalogText = listOf(
            "合成课程|原班|20|2|2|2|1|MA101",
            "合成课程|早八班|20|3|1|1|1|MA101",
            "合成课程|周五班|20|5|$afternoon|$afternoon|1|MA101"
        ).joinToString("\n")
        first.saveCandidates(term, catalogText)

        suspend fun awaitCatalog(model: CourseSandboxViewModel): CourseSandboxUiState {
            val loaded = waitFor(model) { !it.working && it.status != CourseSandboxStatus.LOADING }
            assertEquals(CourseSandboxStatus.PARTIAL, loaded.status)
            assertEquals(term, loaded.termLabel)
            assertTrue(loaded.catalogAvailable && loaded.canSolve)
            assertEquals(0, loaded.draftEntryCount)
            val editor = requireNotNull(loaded.localCandidates)
            assertEquals(catalogText, editor.appliedText)
            assertFalse(editor.hasChanges)
            assertEquals(3, editor.teachingClassCount)
            val course = requireNotNull(loaded.catalog).courses.single()
            assertEquals(setOf("原班", "早八班", "周五班"), course.classes.map { it.id }.toSet())
            return loaded
        }

        // 求解在点击时同步置忙。终态不符合预期时立即报告具体阶段，不再把无解或错误等成超时。
        suspend fun awaitResult(model: CourseSandboxViewModel): CourseSandboxUiState {
            val state = waitFor(model) { !it.working }
            assertTrue(
                "阶段=${phase.get()}，状态=${state.status}，方案数=${state.generatedPlans.size}，" +
                    "无解=${state.infeasibleStatusLabel}，空结果=${state.emptyOutcomeLabel}，有错误=${state.errorMessage != null}",
                state.errorMessage == null && state.emptyOutcomeLabel == null &&
                    (state.infeasibleStatusLabel != null || state.generatedPlans.isNotEmpty())
            )
            return state
        }

        phase.set("保存有学分下限、避早八和周五留空的方案")
        val initial = model(first)
        val id = try {
            val ready = awaitCatalog(initial)
            assertTrue(ready.savedScenarios.isEmpty())
            assertFalse(ready.constraints.excludeFirstSection || ready.constraints.keepFridayAfternoonFree)
            initial.onAction(CourseSandboxUiAction.CreditMinimumChanged("20"))
            initial.onAction(CourseSandboxUiAction.ToggleExcludeFirstSection)
            initial.onAction(CourseSandboxUiAction.ToggleFriday)
            initial.onAction(CourseSandboxUiAction.SolveClicked)
            val solved = awaitResult(initial)
            assertTrue("初次求解应生成原班方案", solved.generatedPlans.isNotEmpty())
            assertEquals("20 学分", solved.generatedPlans.single().creditsLabel)
            assertTrue(solved.generatedPlans.single().selections.single().contains("原班"))
            initial.onAction(CourseSandboxUiAction.SaveGeneratedPlanClicked(0))
            waitFor(initial) { it.savedScenarios.isNotEmpty() }.savedScenarios.single().id
        } finally {
            initial.closeForSessionEnd()
        }

        phase.set("重新进入沙盘，标记原班已满后只按原约束重算")
        val reopened = runtime()
        val next = model(reopened)
        try {
            val fresh = awaitCatalog(next)
            assertEquals(id, fresh.savedScenarios.single().id)
            assertFalse(fresh.constraints.keepFridayAfternoonFree)
            val course = requireNotNull(fresh.catalog).courses.single()
            next.onAction(CourseSandboxUiAction.ToggleFull(course.id, "原班"))
            next.onAction(CourseSandboxUiAction.RecalculateSaved(id))
            val blocked = awaitResult(next)
            assertTrue(blocked.generatedPlans.isEmpty() && blocked.infeasibleStatusLabel != null)
            assertEquals("20", blocked.constraints.creditMinimumInput)
            assertTrue(blocked.constraints.excludeFirstSection && blocked.constraints.keepFridayAfternoonFree)
            assertEquals(setOf(course.id to "原班"), blocked.constraints.manualFull)

            phase.set("本人仅放宽周五限制，保留早八限制、满员标记及原方案")
            next.onAction(CourseSandboxUiAction.ToggleFriday)
            next.onAction(CourseSandboxUiAction.SolveClicked)
            val relaxed = awaitResult(next)
            assertTrue("放宽后应只生成周五班方案", relaxed.generatedPlans.isNotEmpty())
            assertTrue(relaxed.generatedPlans.single().selections.single().contains("周五班"))
            val original = requireNotNull(reopened.load(id))
            assertTrue(original.constraints.keepFridayAfternoonFree)
            assertEquals("原班", original.selections.single().teachingClassId)
        } finally {
            next.closeForSessionEnd()
        }
    }

    @Test
    fun importedClassesReplaceEmptyCatalogUntilCleared() = runOffline { coordinator, phase ->
        val session = coordinator.initialize()
        val termId = addTimetableOccupation(session)
        val imported = LocalSandboxCandidates.fromSheet(
            """
            课程名,教学班,学分,星期,起节,止节,周次,课程号
            算法导论,甲班,3,2,1,1,1,CS201
            算法导论,甲班,3,3,1,1,1,CS201
            算法导论,乙班,3,4,1,1,1,CS201
            """.trimIndent()
        )
        fun openModel(): CourseSandboxViewModel {
            val runtime = ScopedCourseSandboxRuntime(coordinator, session, CourseSandboxCatalogSource.Unavailable, Instant::now)
            return CourseSandboxViewModel(runtime::loadPage, runtime, runtime::export, saveCandidates = runtime::saveCandidates)
        }
        suspend fun loaded(model: CourseSandboxViewModel) =
            waitFor(model) { !it.working && it.status != CourseSandboxStatus.LOADING }

        fun checkImported(state: CourseSandboxUiState) {
            assertEquals(termId, state.termLabel)
            assertEquals(CourseSandboxStatus.PARTIAL, state.status)
            assertTrue(state.catalogAvailable && state.canSolve)
            assertFalse(state.showEmptyCatalog)
            assertEquals(imported, state.localCandidates?.appliedText)
            assertEquals(2, state.localCandidates?.teachingClassCount)
            assertEquals(2, state.catalog?.courses?.single()?.classes?.size)
            // 即使外层空态标记滞后，也不能和已保存的班数同时显示。
            assertFalse(state.copy(status = CourseSandboxStatus.EMPTY, canSolve = false).showEmptyCatalog)
        }

        phase.set("空目录导入三行课次并保存两个班")
        val model = openModel()
        try {
            val empty = loaded(model)
            assertTrue(empty.showEmptyCatalog)
            assertFalse(empty.canSolve)
            model.onAction(CourseSandboxUiAction.LocalCandidatesChanged(imported))
            val pending = model.uiState.value
            assertFalse(pending.showEmptyCatalog)
            assertEquals(0, pending.localCandidates?.teachingClassCount)
            assertFalse(pending.canSolve)
            model.onAction(CourseSandboxUiAction.SaveLocalCandidatesClicked)
            checkImported(loaded(model))
        } finally {
            model.closeForSessionEnd()
        }

        phase.set("重新打开已保存目录并清空")
        val reopened = openModel()
        try {
            checkImported(loaded(reopened))
            reopened.onAction(CourseSandboxUiAction.LocalCandidatesChanged(""))
            reopened.onAction(CourseSandboxUiAction.SaveLocalCandidatesClicked)
            val cleared = loaded(reopened)
            assertTrue(cleared.showEmptyCatalog)
            assertFalse(cleared.canSolve || cleared.catalogAvailable)
            assertEquals(0, cleared.localCandidates?.teachingClassCount)
            assertTrue(cleared.catalog?.courses?.isEmpty() == true)
        } finally {
            reopened.closeForSessionEnd()
        }
    }

    private fun runOffline(exercise: suspend (AccountSessionCoordinator, AtomicReference<String>) -> Unit) {
        val coordinator = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        val phase = AtomicReference("初始化本地账号")
        val worker = scope.async { exercise(coordinator, phase) }
        try {
            val mainLooper = Shadows.shadowOf(Looper.getMainLooper())
            // 账号初始化使用 Android 本地组件，推进主循环以处理其回调。
            for (attempt in 0 until 2_000) {
                if (worker.isCompleted) break
                mainLooper.idle()
                Thread.sleep(15)
            }
            assertTrue("本地集成未结束，当前步骤 " + phase.get(), worker.isCompleted)
            runBlocking { worker.await() }
        } finally {
            scope.cancel()
        }
    }

    private suspend fun exercise(coordinator: AccountSessionCoordinator, phase: AtomicReference<String>) {
        val session = coordinator.initialize()
        phase.set("写入合成课表")
        val termId = addTimetableOccupation(session)
        val scope = session.repository.currentAccountScope
        val catalog = CourseSandboxCatalogSource { requestedScope, requestedTerm ->
            assertEquals(scope, requestedScope)
            assertEquals(termId, requestedTerm)
            CourseSandboxCatalog(scope, termId, listOf(offering(termId)))
        }

        phase.set("沙盘加载")
        val runtime = ScopedCourseSandboxRuntime(coordinator, session, catalog, Instant::now)
        val model = CourseSandboxViewModel(runtime::loadPage, runtime, runtime::export)
        try {
            withTimeout(15_000) {
                model.uiState.first { it.status == CourseSandboxStatus.PARTIAL && it.canSolve }
            }
            val input = runtime.loadPage().input
            assertTrue(input.fixedEvents.isNotEmpty())
            assertNull(input.auditReport)
            phase.set("无解与多方案")
            model.onAction(CourseSandboxUiAction.CreditMinimumChanged("4"))
            model.onAction(CourseSandboxUiAction.SolveClicked)
            val blocked = waitFor(model) { !it.working && it.infeasibleStatusLabel != null }
            assertTrue(blocked.generatedPlans.isEmpty())

            model.onAction(CourseSandboxUiAction.CreditMinimumChanged("1"))
            model.onAction(CourseSandboxUiAction.SolveClicked)
            val solved = waitFor(model) { !it.working && it.generatedPlans.size >= 2 }
            assertTrue(solved.generatedPlans.all { it.selections.none { choice -> "冲突班" in choice } })

            phase.set("保存与导出")
            model.onAction(CourseSandboxUiAction.SaveGeneratedPlanClicked(0))
            val savedId = waitFor(model) { it.savedScenarios.isNotEmpty() }.savedScenarios.single().id
            model.onAction(CourseSandboxUiAction.ExportScenarioClicked(savedId))
            waitFor(model) { it.draftEntryCount == 1 && it.notice?.contains("本地选课草稿") == true }
            assertEquals(1, runtime.loadPage().input.draft.entries.size)
        } finally {
            model.closeForSessionEnd()
        }

        phase.set("重新打开与会话隔离")
        val restored = ScopedCourseSandboxRuntime(coordinator, session, catalog, Instant::now)
        try {
            val stored = restored.loadPage().input.draft
            assertEquals("fixture-option", stored.entries.single().offeringId)
            assertEquals(1L, stored.revision)
            assertEquals(1, restored.list().size)

            val absent = ScopedCourseSandboxRuntime(coordinator, session, CourseSandboxCatalogSource.Unavailable, Instant::now)
            absent.use {
                val noCatalog = it.loadPage().input
                assertFalse(noCatalog.catalogAvailable)
                assertTrue(noCatalog.offerings.isEmpty())
                assertEquals(stored, noCatalog.draft)
            }

            val wrongCatalog = CourseSandboxCatalogSource { _, _ ->
                CourseSandboxCatalog(scope.copy(profileId = ProfileId("fixture-other-profile")), termId, emptyList())
            }
            ScopedCourseSandboxRuntime(coordinator, session, wrongCatalog, Instant::now).use {
                val failure = runCatching { it.loadPage() }.exceptionOrNull() as CourseSandboxContextException
                assertEquals(CourseSandboxStatus.ERROR_TERMINAL, failure.status)
            }

            val savedBeforeSwitch = restored.list().single()
            val other = coordinator.createOfflineProfile(session.school, "沙盘测试隔离档案")
            val next = coordinator.switchProfile(other.id)
            val expired = runCatching { restored.loadPage() }.exceptionOrNull() as CourseSandboxContextException
            assertEquals(CourseSandboxStatus.NEEDS_LOGIN, expired.status)
            val stoppedExport = runCatching { restored.export(savedBeforeSwitch) }.exceptionOrNull() as CourseSandboxContextException
            assertEquals(CourseSandboxStatus.NEEDS_LOGIN, stoppedExport.status)
            ScopedCourseSandboxRuntime(coordinator, next, CourseSandboxCatalogSource.Unavailable, Instant::now).use {
                assertTrue(it.loadPage().input.draft.isEmpty)
                assertTrue(it.list().isEmpty())
            }
        } finally {
            restored.close()
        }
    }

    private suspend fun exerciseCandidateEdit(coordinator: AccountSessionCoordinator, phase: AtomicReference<String>) {
        val session = coordinator.initialize()
        val termId = addTimetableOccupation(session)
        val source = CourseSandboxCatalogSource.Unavailable
        fun candidates(weekday: Int): String =
            "合成换时课程|甲班|3|$weekday|1|1|1\n合成换时课程|乙班|3|3|1|1|1"

        phase.set("求解并导出周二甲班")
        val original = ScopedCourseSandboxRuntime(coordinator, session, source, Instant::now).use { runtime ->
            runtime.saveCandidates(termId, candidates(2))
            val initial = runtime.loadPage().input
            val plan = CourseSandboxPlanner.evaluate(initial).generatedPlans.first {
                it.solution.selections.single().option.id == "甲班"
            }
            val scenario = CourseSandboxPlanner.scenarioFromPlan(initial, plan, "合成换时方案", Instant.now())
            runtime.save(scenario)
            val exported = runtime.export(scenario)
            assertEquals(1L, exported.revision)
            assertEquals(2, exported.entries.single().slots.single().weekday)
            runtime.saveCandidates(termId, candidates(1))
            scenario
        }

        phase.set("重新打开后用周一时段验证冲突")
        val reopened = ScopedCourseSandboxRuntime(coordinator, session, source, Instant::now)
        val model = CourseSandboxViewModel(reopened::loadPage, reopened, reopened::export, saveCandidates = reopened::saveCandidates)
        try {
            val initialUi = waitFor(model) { it.canSolve && it.draftEntryCount == 1 }
            assertTrue(initialUi.candidateConflictMessages.single().contains("甲班"))
            val historical = reopened.loadPage().input.draft
            assertEquals(1L, historical.revision)
            assertEquals("甲班", historical.entries.single().teachingClassId)
            assertEquals(2, historical.entries.single().slots.single().weekday)
            assertEquals(original.selections, reopened.load(original.id)?.selections)

            model.onAction(CourseSandboxUiAction.SolveClicked)
            val infeasible = waitFor(model) { !it.working && (it.infeasibleStatusLabel != null || it.generatedPlans.isNotEmpty()) }
            assertTrue("改到周一后，已经锁定的甲班应与课表冲突", infeasible.generatedPlans.isEmpty())
            assertTrue(infeasible.infeasibleStatusLabel != null)
            assertTrue(infeasible.draftConflictMessages.single().contains("合成固定上课占用"))

            phase.set("改到周四后只生成锁定班次的新时段")
            val repaired = candidates(4)
            model.onAction(CourseSandboxUiAction.LocalCandidatesChanged(repaired))
            model.onAction(CourseSandboxUiAction.SaveLocalCandidatesClicked)
            val repairedUi = waitFor(model) { it.canSolve && it.localCandidates?.appliedText == repaired }
            assertTrue(repairedUi.candidateConflictMessages.isEmpty())
            model.onAction(CourseSandboxUiAction.SolveClicked)
            val solved = waitFor(model) { !it.working && it.generatedPlans.isNotEmpty() }
            val fresh = solved.generatedPlans.single().selections.single()
            assertTrue(fresh.contains("甲班") && fresh.contains("周四"))

            model.onAction(CourseSandboxUiAction.SaveGeneratedPlanClicked(0))
            waitFor(model) { it.notice?.contains("已保存本地候选方案") == true }
            val latest = reopened.list().single { it.selections.single().slots.single().weekday == 4 }
            assertTrue(original.id != latest.id)
            assertEquals(2, reopened.load(original.id)?.selections?.single()?.slots?.single()?.weekday)
            model.onAction(CourseSandboxUiAction.ExportScenarioClicked(latest.id))
            waitFor(model) { it.notice?.contains("本地选课草稿（版本 2）") == true }
            val replaced = reopened.loadPage().input.draft
            assertEquals(2L, replaced.revision)
            assertEquals("甲班", replaced.entries.single().teachingClassId)
            assertEquals(4, replaced.entries.single().slots.single().weekday)
        } finally {
            model.closeForSessionEnd()
        }
    }

    private suspend fun addTimetableOccupation(session: ActiveSession, now: Instant = Instant.now()): String {
        val repository = session.repository
        val termId = repository.termRepository.currentTermContext(now.atZone(repository.timeZone).toLocalDate()).viewingTermId
        repository.timetableRepository.addManualCourseWithRule(
            termId = termId,
            name = "合成固定上课占用",
            teacher = null,
            rawRoom = "本地测试教室",
            weekday = DayOfWeek.MONDAY,
            startPeriod = 1,
            endPeriod = 1,
            weeks = setOf(1),
            colorArgb = 0xff454a5a
        )
        return termId
    }

    private fun offering(termId: String): CourseOffering {
        val id = "fixture-option"
        val weeks = TeachingWeeks.of(setOf(1))
        return CourseOffering(
            id = id,
            name = "合成候选课程",
            termId = termId,
            roundId = "fixture-round",
            credits = BigDecimal("3"),
            classes = listOf(
                TeachingClass("冲突班", id, "冲突班", slots = listOf(ClassSlot(1, 1, 1, weeks))),
                TeachingClass("可选班甲", id, "可选班甲", slots = listOf(ClassSlot(2, 1, 1, weeks))),
                TeachingClass("可选班乙", id, "可选班乙", slots = listOf(ClassSlot(3, 1, 1, weeks)))
            )
        )
    }

    private suspend fun waitFor(model: CourseSandboxViewModel, ready: (CourseSandboxUiState) -> Boolean): CourseSandboxUiState =
        withTimeout(15_000) { model.uiState.first(ready) }
}
