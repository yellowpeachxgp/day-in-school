package cn.edu.haut.campus.feature.selectionsandbox

import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.selection.ClassSlot
import cn.edu.haut.campus.core.selection.CourseOffering
import cn.edu.haut.campus.core.selection.DraftEntry
import cn.edu.haut.campus.core.selection.InMemorySelectionDraftStore
import cn.edu.haut.campus.core.selection.SelectionDraft
import cn.edu.haut.campus.core.selection.SelectionScope
import cn.edu.haut.campus.core.selection.TeachingClass
import cn.edu.haut.campus.core.selection.TeachingWeeks
import cn.edu.haut.campus.core.selectionsandbox.CourseSandboxInput
import cn.edu.haut.campus.core.selectionsandbox.InMemoryCourseSandboxScenarioStore
import cn.edu.haut.campus.core.solver.PeriodTime
import cn.edu.haut.campus.core.solver.PrecomputedTravelTimeMatrix
import cn.edu.haut.campus.core.solver.TeachingTimeGrid
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxStatus
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxUiAction
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxUiState
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** ViewModel 显式动作回归：求解、保存、比较与导出草稿；导出绝不触发网络提交。 */
class CourseSandboxViewModelTest {
    private val scope = SchoolAccountScope(SchoolId("school"), AccountId("acct"), ProfileId("prof"))
    private val termId = "2026-spring"

    @Test
    fun loadingCannotAdvertiseReadyOrQueueAnEarlySolve() = runBlocking {
        // 不依赖调度顺序，分别检查首次发射以及正在等待目录的状态。
        fun assertLoading(state: CourseSandboxUiState) {
            assertEquals(CourseSandboxStatus.LOADING, state.status)
            assertFalse(state.catalogAvailable)
            assertFalse(state.canSolve)
            assertTrue(state.generatedPlans.isEmpty())
        }
        assertLoading(CourseSandboxUiState())
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val model = CourseSandboxViewModel(
            contextProvider = {
                entered.complete(Unit)
                release.await()
                input()
            },
            scenarioStore = InMemoryCourseSandboxScenarioStore(scope),
            draftStore = InMemorySelectionDraftStore()
        )
        try {
            assertLoading(model.uiState.value)
            withTimeout(5_000) { entered.await() }
            assertLoading(model.uiState.value)
            model.onAction(CourseSandboxUiAction.SolveClicked)
            assertLoading(model.uiState.value)
            release.complete(Unit)
            waitFor("目录加载完成") { model.uiState.value.canSolve }
            val loaded = model.uiState.value
            assertEquals(CourseSandboxStatus.PARTIAL, loaded.status)
            assertEquals(termId, loaded.termLabel)
            assertTrue(loaded.catalogAvailable && !loaded.working && loaded.generatedPlans.isEmpty())
            model.onAction(CourseSandboxUiAction.SolveClicked)
            waitFor("用户主动求解") { !model.uiState.value.working }
            assertEquals(1, model.uiState.value.generatedPlans.size)
        } finally {
            model.closeForSessionEnd()
        }
    }

    @Test
    fun solveSaveCompareAndExportDraftWithoutSubmission() = runBlocking {
        val scenarioStore = InMemoryCourseSandboxScenarioStore(scope)
        val draftStore = InMemorySelectionDraftStore()
        val input = input()
        val viewModel = CourseSandboxViewModel(
            contextProvider = { input },
            scenarioStore = scenarioStore,
            draftStore = draftStore,
            nowProvider = { Instant.parse("2026-03-01T08:00:00Z") }
        )
        try {
            waitFor("初始加载") { viewModel.uiState.value.status != CourseSandboxStatus.LOADING }
            assertEquals(CourseSandboxStatus.PARTIAL, viewModel.uiState.value.status)

            viewModel.onAction(CourseSandboxUiAction.SolveClicked)
            waitFor("求解完成") { !viewModel.uiState.value.working && viewModel.uiState.value.generatedPlans.isNotEmpty() }
            assertEquals(1, viewModel.uiState.value.generatedPlans.size)

            viewModel.onAction(CourseSandboxUiAction.SaveGeneratedPlanClicked(0))
            waitFor("方案保存") { viewModel.uiState.value.savedScenarios.isNotEmpty() }
            val saved = viewModel.uiState.value.savedScenarios.single()
            assertEquals("可行", saved.statusLabel)

            viewModel.onAction(CourseSandboxUiAction.ScenarioCompareToggled(saved.id))
            assertEquals(setOf(saved.id), viewModel.uiState.value.compareScenarioIds)

            viewModel.onAction(CourseSandboxUiAction.ExportScenarioClicked(saved.id))
            waitFor("草稿导出") {
                draftStore.load(exportedScope()).entries.isNotEmpty() &&
                    viewModel.uiState.value.notice?.contains("仍需用户在学校系统自行提交") == true
            }
            val exported = draftStore.load(exportedScope())
            assertEquals(1, exported.entries.size)
            assertEquals("off-cs101", exported.entries.single().offeringId)
            assertTrue(viewModel.uiState.value.notice?.contains("仍需用户在学校系统自行提交") == true)
        } finally {
            viewModel.closeForSessionEnd()
        }
    }

    private suspend fun waitFor(label: String, condition: () -> Boolean) {
        withTimeout(5_000) {
            while (!condition()) delay(10)
        }
    }

    private fun exportedScope() = SelectionScope(scope.schoolId, scope.accountId, termId)

    private fun input(): CourseSandboxInput {
        val weeks = TeachingWeeks.range(1, 2)
        val slot = ClassSlot(1, 1, 2, weeks, "A101")
        val offering = CourseOffering(
            id = "off-cs101",
            name = "程序设计基础",
            termId = termId,
            roundId = "round-1",
            courseCode = "CS101",
            credits = BigDecimal("3"),
            classes = listOf(TeachingClass("cs101-a", "off-cs101", "程序设计基础 1 班", slots = listOf(slot)))
        )
        return CourseSandboxInput(
            scope = scope,
            termId = termId,
            offerings = listOf(offering),
            draft = SelectionDraft(
                scope = exportedScope(),
                revision = 0,
                entries = listOf(DraftEntry("off-cs101", "程序设计基础", "cs101-a", slots = listOf(slot)))
            ),
            auditReport = null,
            timeGrid = TeachingTimeGrid(
                weekCount = 2,
                sectionsPerDay = 4,
                firstWeekMonday = LocalDate.of(2026, 3, 2),
                zone = ZoneId.of("Asia/Shanghai"),
                periodTimes = mapOf(
                    1 to PeriodTime(1, LocalTime.of(8, 0), LocalTime.of(8, 45)),
                    2 to PeriodTime(2, LocalTime.of(8, 55), LocalTime.of(9, 40)),
                    3 to PeriodTime(3, LocalTime.of(10, 0), LocalTime.of(10, 45)),
                    4 to PeriodTime(4, LocalTime.of(11, 0), LocalTime.of(11, 45))
                )
            ),
            travel = PrecomputedTravelTimeMatrix(emptyMap())
        )
    }
}
