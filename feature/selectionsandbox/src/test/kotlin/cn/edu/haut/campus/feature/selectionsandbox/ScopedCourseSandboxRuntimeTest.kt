package cn.edu.haut.campus.feature.selectionsandbox

import android.os.Looper
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.selection.ClassSlot
import cn.edu.haut.campus.core.selection.CourseOffering
import cn.edu.haut.campus.core.selection.TeachingClass
import cn.edu.haut.campus.core.selection.TeachingWeeks
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxStatus
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxUiAction
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxUiState
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.Instant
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
    fun runsAgainstLocalOccupancyAndRestoresDraftOnlyInCurrentSession() {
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
        val repository = session.repository
        val termId = repository.termRepository.currentTermContext().viewingTermId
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
        val scope = repository.currentAccountScope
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
