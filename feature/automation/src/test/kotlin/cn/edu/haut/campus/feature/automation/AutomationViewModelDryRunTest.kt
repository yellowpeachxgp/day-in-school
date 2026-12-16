package cn.edu.haut.campus.feature.automation

import cn.edu.haut.campus.core.automation.ActionOutcome
import cn.edu.haut.campus.core.automation.ActionOutcomeStatus
import cn.edu.haut.campus.core.automation.ActionRisk
import cn.edu.haut.campus.core.automation.AutomationRule
import cn.edu.haut.campus.core.automation.AutomationRun
import cn.edu.haut.campus.core.automation.AutomationRunLink
import cn.edu.haut.campus.core.automation.BuiltinAutomationTemplates
import cn.edu.haut.campus.core.automation.BuiltinAutomationTypes
import cn.edu.haut.campus.core.automation.Certainty
import cn.edu.haut.campus.core.automation.ConditionResult
import cn.edu.haut.campus.core.automation.Evidence
import cn.edu.haut.campus.core.automation.RunStatus
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.feature.automation.preview.AutomationPreviewFixtures
import cn.edu.haut.campus.feature.automation.state.AutomationScreenMode
import cn.edu.haut.campus.feature.automation.state.AutomationTriggerChoice
import cn.edu.haut.campus.feature.automation.state.AutomationUiAction
import cn.edu.haut.campus.feature.automation.state.AutomationUiEffect
import cn.edu.haut.campus.feature.automation.state.AutomationUiState
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AutomationViewModelDryRunTest {
    private val baseTime: Instant = Instant.parse("2026-12-01T00:00:00Z")

    @Test
    fun defaultUiStateKeepsLatestDryRunNullForBackwardCompatibility() {
        assertNull(AutomationUiState().latestDryRun)
        assertTrue(AutomationPreviewFixtures.stateMatrix.values.all { it.latestDryRun == null })
    }

    @Test
    fun dryRunDraftPopulatesStructuredLatestDryRunAndPreservesMessage() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val gateway = FakeAutomationRuntimeGateway()
            val viewModel = AutomationViewModel(gateway)
            advanceUntilIdle()

            viewModel.dispatch(AutomationUiAction.NewRule)
            val ruleId = viewModel.uiState.value.draft.id
            val uncertainRun = sampleRun(
                runId = "dryrun-uncertain",
                ruleId = ruleId,
                status = RunStatus.CONDITIONS_NOT_MET,
                statusReason = "天气证据不足，按不通过处理",
                evaluations = listOf(
                    ConditionResult(
                        conditionType = BuiltinAutomationTypes.CONDITION_HAS_CLASS_TODAY,
                        passed = true,
                        certainty = Certainty.CERTAIN,
                        evidence = listOf(Evidence("timetable.today", "今日有 2 节课程", at = baseTime))
                    ),
                    ConditionResult(
                        conditionType = BuiltinAutomationTypes.CONDITION_WEATHER_PRECIPITATION,
                        passed = false,
                        certainty = Certainty.UNKNOWN,
                        reason = "尚未同意 MET Norway 条款",
                        evidence = listOf(Evidence("weather.terms", "termsAccepted=false", at = baseTime))
                    )
                ),
                outcomes = emptyList()
            )
            gateway.dryRunHandler = { uncertainRun }

            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(uncertainRun, state.latestDryRun)
            assertEquals("试运行：CONDITIONS_NOT_MET · 天气证据不足，按不通过处理", state.message)
            assertNull(state.error)
            assertEquals(2, state.latestDryRun?.evaluations?.size)
            assertEquals(Certainty.UNKNOWN, state.latestDryRun?.evaluations?.get(1)?.certainty)
            assertFalse(state.latestDryRun!!.evaluations[1].effectivePassed)
            assertEquals("weather.terms", state.latestDryRun!!.evaluations[1].evidence.single().source)

            val executableRun = sampleRun(
                runId = "dryrun-exec",
                ruleId = ruleId,
                status = RunStatus.WOULD_EXECUTE,
                statusReason = null,
                evaluations = listOf(
                    ConditionResult(
                        conditionType = BuiltinAutomationTypes.CONDITION_HAS_CLASS_TODAY,
                        passed = true,
                        certainty = Certainty.CERTAIN,
                        evidence = listOf(Evidence("timetable.today", "今日有课", at = baseTime))
                    )
                ),
                outcomes = listOf(
                    ActionOutcome(
                        actionType = BuiltinAutomationTypes.ACTION_LOCAL_NOTIFICATION,
                        risk = ActionRisk.LOCAL_NOTIFY,
                        status = ActionOutcomeStatus.DRY_RUN_PREVIEW,
                        detail = "将发送本地通知：自动化提醒"
                    )
                )
            )
            gateway.dryRunHandler = { executableRun }

            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            advanceUntilIdle()

            assertEquals(executableRun, viewModel.uiState.value.latestDryRun)
            assertEquals("试运行：WOULD_EXECUTE", viewModel.uiState.value.message)
            assertEquals(
                ActionOutcomeStatus.DRY_RUN_PREVIEW,
                viewModel.uiState.value.latestDryRun?.outcomes?.single()?.status
            )
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun dryRunDraftClearsLatestDryRunWhenValidationFailsOrRuntimeThrows() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val gateway = FakeAutomationRuntimeGateway()
            val viewModel = AutomationViewModel(gateway)
            advanceUntilIdle()

            viewModel.dispatch(AutomationUiAction.NewRule)
            gateway.dryRunHandler = { rule -> sampleRun(runId = "dryrun-ok", ruleId = rule.id) }
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            advanceUntilIdle()
            assertEquals("dryrun-ok", viewModel.uiState.value.latestDryRun?.runId)

            gateway.dryRunHandler = { throw IllegalStateException("离线不可用") }
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.latestDryRun)
            assertEquals("试运行失败：离线不可用", viewModel.uiState.value.error)

            gateway.dryRunHandler = { rule -> sampleRun(runId = "dryrun-ok-2", ruleId = rule.id) }
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            advanceUntilIdle()
            assertEquals("dryrun-ok-2", viewModel.uiState.value.latestDryRun?.runId)

            viewModel.dispatch(AutomationUiAction.UpdateDraft { it.copy(name = "   ") })
            assertNull(viewModel.uiState.value.latestDryRun)
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.latestDryRun)
            assertEquals("请填写规则名称", viewModel.uiState.value.draft.error)
            assertEquals("请填写规则名称", viewModel.uiState.value.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun editingNavigatingAndClearingManageLatestDryRunLifecycle() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val gateway = FakeAutomationRuntimeGateway(listOf(AutomationPreviewFixtures.sampleRule))
            gateway.dryRunHandler = { rule -> sampleRun(runId = "dryrun-" + rule.id, ruleId = rule.id) }
            val viewModel = AutomationViewModel(gateway)
            advanceUntilIdle()

            // ClearMessage 仅关闭顶部提示横幅，保留当前草稿有效的结构化试运行结果。
            viewModel.dispatch(AutomationUiAction.EditRule(AutomationPreviewFixtures.sampleRule))
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            advanceUntilIdle()
            val populated = viewModel.uiState.value.latestDryRun
            assertEquals(AutomationPreviewFixtures.sampleRule.id, populated?.ruleId)
            viewModel.dispatch(AutomationUiAction.ClearMessage)
            assertNull(viewModel.uiState.value.message)
            assertEquals(populated, viewModel.uiState.value.latestDryRun)

            // ClearDryRun 显式清空试运行结果面板。
            viewModel.dispatch(AutomationUiAction.ClearDryRun)
            assertNull(viewModel.uiState.value.latestDryRun)

            // UpdateDraft 清理陈旧试运行结果。
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            advanceUntilIdle()
            assertEquals(AutomationPreviewFixtures.sampleRule.id, viewModel.uiState.value.latestDryRun?.ruleId)
            viewModel.dispatch(AutomationUiAction.UpdateDraft { it.copy(name = "早八带伞（已改名）") })
            assertNull(viewModel.uiState.value.latestDryRun)

            // NewRule / UseTemplate / EditRule / BackToList / OpenRuns / SaveDraft 均清理 latestDryRun。
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.latestDryRun != null)
            viewModel.dispatch(AutomationUiAction.NewRule)
            assertNull(viewModel.uiState.value.latestDryRun)

            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.latestDryRun != null)
            viewModel.dispatch(AutomationUiAction.UseTemplate(BuiltinAutomationTemplates.TEMPLATE_EARLY_RAIN_UMBRELLA))
            assertNull(viewModel.uiState.value.latestDryRun)

            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.latestDryRun != null)
            viewModel.dispatch(AutomationUiAction.EditRule(AutomationPreviewFixtures.sampleRule))
            assertNull(viewModel.uiState.value.latestDryRun)

            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.latestDryRun != null)
            viewModel.dispatch(AutomationUiAction.BackToList)
            assertEquals(AutomationScreenMode.LIST, viewModel.uiState.value.mode)
            assertNull(viewModel.uiState.value.latestDryRun)

            viewModel.dispatch(AutomationUiAction.EditRule(AutomationPreviewFixtures.sampleRule))
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.latestDryRun != null)
            viewModel.dispatch(AutomationUiAction.OpenRuns(AutomationPreviewFixtures.sampleRule))
            assertEquals(AutomationScreenMode.RUNS, viewModel.uiState.value.mode)
            assertNull(viewModel.uiState.value.latestDryRun)

            viewModel.dispatch(AutomationUiAction.EditRule(AutomationPreviewFixtures.sampleRule))
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.latestDryRun != null)
            viewModel.dispatch(AutomationUiAction.DeleteRule(AutomationPreviewFixtures.sampleRule))
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.latestDryRun)

            viewModel.dispatch(AutomationUiAction.EditRule(AutomationPreviewFixtures.sampleRule))
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.latestDryRun != null)
            viewModel.dispatch(AutomationUiAction.SaveDraft)
            advanceUntilIdle()
            assertEquals(AutomationScreenMode.LIST, viewModel.uiState.value.mode)
            assertNull(viewModel.uiState.value.latestDryRun)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun staleInFlightDryRunIsIgnoredAfterDraftEditOrNewerDryRun() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val firstStarted = CompletableDeferred<Unit>()
            val firstCancelProbe = CompletableDeferred<AutomationRun>()
            val firstLateResult = CompletableDeferred<AutomationRun>()
            val secondDeferred = CompletableDeferred<AutomationRun>()
            var calls = 0
            var firstCancelled = false
            val gateway = FakeAutomationRuntimeGateway().apply {
                dryRunHandler = {
                    calls += 1
                    if (calls == 1) {
                        firstStarted.complete(Unit)
                        try {
                            firstCancelProbe.await()
                        } catch (_: CancellationException) {
                            firstCancelled = true
                            withContext(NonCancellable) { firstLateResult.await() }
                        }
                    } else {
                        secondDeferred.await()
                    }
                }
            }
            val viewModel = AutomationViewModel(gateway)
            advanceUntilIdle()

            viewModel.dispatch(AutomationUiAction.NewRule)
            val ruleId = viewModel.uiState.value.draft.id
            val initialMessage = viewModel.uiState.value.message
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            runCurrent()
            assertTrue(firstStarted.isCompleted)
            assertNull(viewModel.uiState.value.latestDryRun)

            // 第一次试运行挂起期间用户编辑草稿；即使底层 NonCancellable 迟到返回也不得回写结果或覆写提示。
            viewModel.dispatch(AutomationUiAction.UpdateDraft { it.copy(name = "编辑后的规则") })
            runCurrent()
            assertTrue(firstCancelled)
            firstLateResult.complete(
                sampleRun(
                    runId = "dryrun-stale-1",
                    ruleId = ruleId,
                    status = RunStatus.CONDITIONS_NOT_MET,
                    statusReason = "陈旧草稿试运行"
                )
            )
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.latestDryRun)
            assertEquals(initialMessage, viewModel.uiState.value.message)
            assertNull(viewModel.uiState.value.error)

            // 第二次试运行正常完成写入最新结果。
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            runCurrent()
            val freshRun = sampleRun(runId = "dryrun-fresh-2", ruleId = ruleId)
            secondDeferred.complete(freshRun)
            advanceUntilIdle()
            assertEquals(freshRun, viewModel.uiState.value.latestDryRun)
            assertEquals("试运行：WOULD_EXECUTE", viewModel.uiState.value.message)
            assertNull(viewModel.uiState.value.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun overlappingDryRunDraftKeepsOnlyLatestResultAndMessage() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val firstStarted = CompletableDeferred<Unit>()
            val firstCancelProbe = CompletableDeferred<AutomationRun>()
            val firstLateResult = CompletableDeferred<AutomationRun>()
            val secondStarted = CompletableDeferred<Unit>()
            val secondResult = CompletableDeferred<AutomationRun>()
            var calls = 0
            var firstCancelled = false
            val gateway = FakeAutomationRuntimeGateway().apply {
                dryRunHandler = {
                    calls += 1
                    if (calls == 1) {
                        firstStarted.complete(Unit)
                        try {
                            firstCancelProbe.await()
                        } catch (_: CancellationException) {
                            firstCancelled = true
                            withContext(NonCancellable) { firstLateResult.await() }
                        }
                    } else {
                        secondStarted.complete(Unit)
                        secondResult.await()
                    }
                }
            }
            val viewModel = AutomationViewModel(gateway)
            advanceUntilIdle()

            viewModel.dispatch(AutomationUiAction.NewRule)
            val ruleId = viewModel.uiState.value.draft.id

            // 连续两次真正重叠的 DryRunDraft：先发挂起期间触发第二次试运行。
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            runCurrent()
            assertTrue(firstStarted.isCompleted)
            assertNull(viewModel.uiState.value.latestDryRun)

            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            runCurrent()
            assertEquals(2, calls)
            assertTrue(firstCancelled)
            assertTrue(secondStarted.isCompleted)
            assertNull(viewModel.uiState.value.latestDryRun)

            // 最新一次试运行先完成。
            val latestRun = sampleRun(
                runId = "dryrun-overlap-2",
                ruleId = ruleId,
                status = RunStatus.WOULD_EXECUTE,
                statusReason = "最新试运行"
            )
            secondResult.complete(latestRun)
            runCurrent()
            assertEquals(latestRun, viewModel.uiState.value.latestDryRun)
            assertEquals("试运行：WOULD_EXECUTE · 最新试运行", viewModel.uiState.value.message)
            assertNull(viewModel.uiState.value.error)

            // 先发试运行在 NonCancellable 中迟到返回，revision 防护必须将其丢弃且不覆写 message。
            firstLateResult.complete(
                sampleRun(
                    runId = "dryrun-overlap-1-stale",
                    ruleId = ruleId,
                    status = RunStatus.CONDITIONS_NOT_MET,
                    statusReason = "先发迟到结果"
                )
            )
            advanceUntilIdle()
            assertEquals(latestRun, viewModel.uiState.value.latestDryRun)
            assertEquals("试运行：WOULD_EXECUTE · 最新试运行", viewModel.uiState.value.message)
            assertNull(viewModel.uiState.value.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun dryRunTriggeredDuringSaveDraftDoesNotLeakIntoListModeOrOverwriteMessage() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val upsertStarted = CompletableDeferred<Unit>()
            val upsertGate = CompletableDeferred<Unit>()
            val dryRunStarted = CompletableDeferred<Unit>()
            val dryRunCancelProbe = CompletableDeferred<AutomationRun>()
            val dryRunLateResult = CompletableDeferred<AutomationRun>()
            var dryRunCancelled = false
            val gateway = FakeAutomationRuntimeGateway(listOf(AutomationPreviewFixtures.sampleRule)).apply {
                upsertRuleHandler = {
                    upsertStarted.complete(Unit)
                    upsertGate.await()
                }
                dryRunHandler = {
                    dryRunStarted.complete(Unit)
                    try {
                        dryRunCancelProbe.await()
                    } catch (_: CancellationException) {
                        dryRunCancelled = true
                        withContext(NonCancellable) { dryRunLateResult.await() }
                    }
                }
            }
            val viewModel = AutomationViewModel(gateway)
            advanceUntilIdle()

            viewModel.dispatch(AutomationUiAction.EditRule(AutomationPreviewFixtures.sampleRule))
            assertEquals(AutomationScreenMode.EDITOR, viewModel.uiState.value.mode)

            // SaveDraft 挂起在 upsertRule 期间，并发触发 DryRunDraft。
            viewModel.dispatch(AutomationUiAction.SaveDraft)
            runCurrent()
            assertTrue(upsertStarted.isCompleted)
            assertEquals(AutomationScreenMode.EDITOR, viewModel.uiState.value.mode)

            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            runCurrent()
            assertTrue(dryRunStarted.isCompleted)
            assertFalse(dryRunCancelled)

            // 保存成功切回 LIST，必须再次取消在途试运行。
            upsertGate.complete(Unit)
            runCurrent()
            assertTrue(dryRunCancelled)
            assertEquals(AutomationScreenMode.LIST, viewModel.uiState.value.mode)
            assertNull(viewModel.uiState.value.latestDryRun)
            assertEquals("规则已保存；当前仍为暂停状态", viewModel.uiState.value.message)
            assertNull(viewModel.uiState.value.error)

            // 迟到试运行在 NonCancellable 中返回，不得回写 latestDryRun 或覆写保存提示。
            dryRunLateResult.complete(
                sampleRun(
                    runId = "dryrun-stale-after-save",
                    ruleId = AutomationPreviewFixtures.sampleRule.id,
                    status = RunStatus.CONDITIONS_NOT_MET,
                    statusReason = "保存后迟到试运行"
                )
            )
            advanceUntilIdle()
            assertEquals(AutomationScreenMode.LIST, viewModel.uiState.value.mode)
            assertNull(viewModel.uiState.value.latestDryRun)
            assertEquals("规则已保存；当前仍为暂停状态", viewModel.uiState.value.message)
            assertNull(viewModel.uiState.value.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun dryRunDuringDeleteRuleDoesNotWriteBackDeletedRuleOrOverwriteMessage() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val firstDeleteStarted = CompletableDeferred<Unit>()
            val firstDeleteGate = CompletableDeferred<Unit>()
            val firstDryRunStarted = CompletableDeferred<Unit>()
            val firstDryRunCancelProbe = CompletableDeferred<AutomationRun>()
            val firstDryRunLateResult = CompletableDeferred<AutomationRun>()
            var firstDryRunCancelled = false

            val secondDeleteStarted = CompletableDeferred<Unit>()
            val secondDeleteGate = CompletableDeferred<Unit>()
            val secondDryRunStarted = CompletableDeferred<Unit>()
            val secondDryRunCancelProbe = CompletableDeferred<AutomationRun>()
            val secondDryRunLateResult = CompletableDeferred<AutomationRun>()
            var secondDryRunCancelled = false

            var deleteCalls = 0
            var dryRunCalls = 0
            val gateway = FakeAutomationRuntimeGateway(listOf(AutomationPreviewFixtures.sampleRule)).apply {
                deleteRuleHandler = {
                    deleteCalls += 1
                    if (deleteCalls == 1) {
                        firstDeleteStarted.complete(Unit)
                        firstDeleteGate.await()
                    } else {
                        secondDeleteStarted.complete(Unit)
                        secondDeleteGate.await()
                    }
                }
                dryRunHandler = {
                    dryRunCalls += 1
                    if (dryRunCalls == 1) {
                        firstDryRunStarted.complete(Unit)
                        try {
                            firstDryRunCancelProbe.await()
                        } catch (_: CancellationException) {
                            firstDryRunCancelled = true
                            withContext(NonCancellable) { firstDryRunLateResult.await() }
                        }
                    } else {
                        secondDryRunStarted.complete(Unit)
                        try {
                            secondDryRunCancelProbe.await()
                        } catch (_: CancellationException) {
                            secondDryRunCancelled = true
                            withContext(NonCancellable) { secondDryRunLateResult.await() }
                        }
                    }
                }
            }
            val viewModel = AutomationViewModel(gateway)
            advanceUntilIdle()

            // 场景 A：DeleteRule 挂起期间并发触发同规则 DryRunDraft，删除完成后迟到试运行不得回写。
            viewModel.dispatch(AutomationUiAction.EditRule(AutomationPreviewFixtures.sampleRule))
            viewModel.dispatch(AutomationUiAction.DeleteRule(AutomationPreviewFixtures.sampleRule))
            runCurrent()
            assertTrue(firstDeleteStarted.isCompleted)

            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            runCurrent()
            assertTrue(firstDryRunStarted.isCompleted)
            assertFalse(firstDryRunCancelled)

            firstDeleteGate.complete(Unit)
            runCurrent()
            assertTrue(firstDryRunCancelled)
            assertNull(viewModel.uiState.value.latestDryRun)
            assertEquals("规则与本地运行记录已删除", viewModel.uiState.value.message)
            assertNull(viewModel.uiState.value.error)

            firstDryRunLateResult.complete(
                sampleRun(
                    runId = "dryrun-stale-after-delete-a",
                    ruleId = AutomationPreviewFixtures.sampleRule.id,
                    status = RunStatus.WOULD_EXECUTE,
                    statusReason = "已删规则迟到结果 A"
                )
            )
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.latestDryRun)
            assertEquals("规则与本地运行记录已删除", viewModel.uiState.value.message)
            assertNull(viewModel.uiState.value.error)

            // 场景 B：DryRunDraft 已在途，再派发 DeleteRule 立即取消同规则试运行并阻止迟到回写。
            viewModel.dispatch(AutomationUiAction.EditRule(AutomationPreviewFixtures.sampleRule))
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            runCurrent()
            assertTrue(secondDryRunStarted.isCompleted)
            assertFalse(secondDryRunCancelled)

            viewModel.dispatch(AutomationUiAction.DeleteRule(AutomationPreviewFixtures.sampleRule))
            runCurrent()
            assertTrue(secondDryRunCancelled)
            assertTrue(secondDeleteStarted.isCompleted)

            secondDeleteGate.complete(Unit)
            runCurrent()
            assertNull(viewModel.uiState.value.latestDryRun)
            assertEquals("规则与本地运行记录已删除", viewModel.uiState.value.message)

            secondDryRunLateResult.complete(
                sampleRun(
                    runId = "dryrun-stale-after-delete-b",
                    ruleId = AutomationPreviewFixtures.sampleRule.id,
                    status = RunStatus.WOULD_EXECUTE,
                    statusReason = "已删规则迟到结果 B"
                )
            )
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.latestDryRun)
            assertEquals("规则与本地运行记录已删除", viewModel.uiState.value.message)
            assertNull(viewModel.uiState.value.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun backActionCancelsInFlightDryRunAndIgnoresLateFailure() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val dryRunStarted = CompletableDeferred<Unit>()
            val dryRunCancelProbe = CompletableDeferred<AutomationRun>()
            val lateFailureGate = CompletableDeferred<Unit>()
            var dryRunCancelled = false
            val gateway = FakeAutomationRuntimeGateway().apply {
                dryRunHandler = {
                    dryRunStarted.complete(Unit)
                    try {
                        dryRunCancelProbe.await()
                    } catch (_: CancellationException) {
                        dryRunCancelled = true
                        withContext(NonCancellable) { lateFailureGate.await() }
                        throw IllegalStateException("退出后迟到失败")
                    }
                }
            }
            val viewModel = AutomationViewModel(gateway)
            val effects = mutableListOf<AutomationUiEffect>()
            val collector = backgroundScope.launch {
                viewModel.effects.collect { effects += it }
            }
            advanceUntilIdle()

            viewModel.dispatch(AutomationUiAction.NewRule)
            val initialMessage = viewModel.uiState.value.message
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            runCurrent()
            assertTrue(dryRunStarted.isCompleted)

            viewModel.dispatch(AutomationUiAction.Back)
            runCurrent()
            assertTrue(dryRunCancelled)
            assertEquals(listOf(AutomationUiEffect.NavigateBack), effects)

            lateFailureGate.complete(Unit)
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.latestDryRun)
            assertEquals(initialMessage, viewModel.uiState.value.message)
            assertNull(viewModel.uiState.value.error)
            collector.cancel()
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun dryRunDraftHandlesToRuleIllegalArgumentExceptionWithoutCrashingAndCancelsPriorDryRun() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            var dryRunCalls = 0
            val gateway = FakeAutomationRuntimeGateway().apply {
                dryRunHandler = { rule ->
                    dryRunCalls += 1
                    sampleRun(runId = "dryrun-valid-" + dryRunCalls, ruleId = rule.id)
                }
            }
            val viewModel = AutomationViewModel(gateway)
            advanceUntilIdle()

            // 先生成一次有效试运行，再依次构造通过 validate() 但在 toRule() 抛 IllegalArgumentException 的真实草稿。
            viewModel.dispatch(AutomationUiAction.NewRule)
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            advanceUntilIdle()
            assertEquals("dryrun-valid-1", viewModel.uiState.value.latestDryRun?.runId)
            assertEquals(1, dryRunCalls)

            // 1. ON_EVENT 非命名空间事件名：通过 validate()，但在 TriggerSpec.OnEvent.init 抛 IllegalArgumentException。
            viewModel.dispatch(
                AutomationUiAction.UpdateDraft {
                    it.copy(
                        triggerChoice = AutomationTriggerChoice.ON_EVENT,
                        eventTypeText = "InvalidEvent"
                    )
                }
            )
            assertNull(viewModel.uiState.value.draft.validate())
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.latestDryRun)
            assertEquals(
                "试运行失败：eventType 必须是 lowercase.dot.namespace 形式: InvalidEvent",
                viewModel.uiState.value.error
            )
            assertEquals(1, dryRunCalls)

            // 2. 超过 128 字的规则名：通过 validate()，但在 AutomationRule.init 抛 IllegalArgumentException。
            viewModel.dispatch(
                AutomationUiAction.UpdateDraft {
                    it.copy(
                        triggerChoice = AutomationTriggerChoice.AT_TIME,
                        name = "规".repeat(129)
                    )
                }
            )
            assertNull(viewModel.uiState.value.draft.validate())
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.latestDryRun)
            assertEquals("试运行失败：规则名称为空或过长", viewModel.uiState.value.error)
            assertEquals(1, dryRunCalls)

            // 3. 含换行控制符的规则名：通过 validate()，但在 AutomationRule.init 抛 IllegalArgumentException。
            viewModel.dispatch(AutomationUiAction.UpdateDraft { it.copy(name = "早八\n带伞") })
            assertNull(viewModel.uiState.value.draft.validate())
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.latestDryRun)
            assertEquals("试运行失败：规则名称不能包含控制字符", viewModel.uiState.value.error)
            assertEquals(1, dryRunCalls)

            // 4. 空白 draft.id：dryRunRuleId 回落为 null，不崩溃且由 try/catch 统一捕获。
            viewModel.dispatch(AutomationUiAction.UpdateDraft { it.copy(id = "   ", name = "合法名称") })
            assertNull(viewModel.uiState.value.draft.validate())
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.latestDryRun)
            assertEquals("试运行失败：rule id 为空或过长", viewModel.uiState.value.error)
            assertEquals(1, dryRunCalls)

            // 5. 保留旧 latestDryRun 时，toRule(runtime.scope) 抛 IllegalArgumentException 必须先清空旧结果再报试运行失败。
            viewModel.dispatch(AutomationUiAction.NewRule)
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            advanceUntilIdle()
            assertEquals("dryrun-valid-2", viewModel.uiState.value.latestDryRun?.runId)
            assertEquals(2, dryRunCalls)

            gateway.scopeProvider = { throw IllegalArgumentException("规则作用域无效") }
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            assertNull(viewModel.uiState.value.latestDryRun)
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.latestDryRun)
            assertEquals("试运行失败：规则作用域无效", viewModel.uiState.value.error)
            assertEquals(2, dryRunCalls)

            // 6. 先前试运行仍在途时，下一次试运行在 toRule(runtime.scope) 抛异常仍必须先取消旧在途任务并丢弃迟到结果。
            gateway.scopeProvider = { AutomationPreviewFixtures.scope }
            val priorStarted = CompletableDeferred<Unit>()
            val priorCancelProbe = CompletableDeferred<AutomationRun>()
            val priorLateResult = CompletableDeferred<AutomationRun>()
            var priorCancelled = false
            gateway.dryRunHandler = {
                dryRunCalls += 1
                priorStarted.complete(Unit)
                try {
                    priorCancelProbe.await()
                } catch (_: CancellationException) {
                    priorCancelled = true
                    withContext(NonCancellable) { priorLateResult.await() }
                }
            }
            val currentRuleId = viewModel.uiState.value.draft.id
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            runCurrent()
            assertTrue(priorStarted.isCompleted)
            assertFalse(priorCancelled)

            gateway.scopeProvider = { throw IllegalArgumentException("构造规则前置失败") }
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            runCurrent()
            assertTrue(priorCancelled)
            assertNull(viewModel.uiState.value.latestDryRun)
            assertEquals("试运行失败：构造规则前置失败", viewModel.uiState.value.error)

            priorLateResult.complete(
                sampleRun(
                    runId = "dryrun-stale-before-torule-error",
                    ruleId = currentRuleId,
                    status = RunStatus.WOULD_EXECUTE,
                    statusReason = "旧在途迟到结果"
                )
            )
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.latestDryRun)
            assertEquals("试运行失败：构造规则前置失败", viewModel.uiState.value.error)

            // 恢复合法草稿后可继续正常试运行，验证 finally 已正确清理状态。
            gateway.scopeProvider = { AutomationPreviewFixtures.scope }
            gateway.dryRunHandler = { rule ->
                dryRunCalls += 1
                sampleRun(runId = "dryrun-recovered", ruleId = rule.id)
            }
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            advanceUntilIdle()
            assertEquals("dryrun-recovered", viewModel.uiState.value.latestDryRun?.runId)
            assertNull(viewModel.uiState.value.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun saveDraftFailureCancelsInFlightDryRunAndPreservesSaveError() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val firstUpsertStarted = CompletableDeferred<Unit>()
            val firstUpsertGate = CompletableDeferred<Unit>()
            val firstDryRunStarted = CompletableDeferred<Unit>()
            val firstDryRunCancelProbe = CompletableDeferred<AutomationRun>()
            val firstDryRunLateResult = CompletableDeferred<AutomationRun>()
            var firstDryRunCancelled = false

            val secondUpsertStarted = CompletableDeferred<Unit>()
            val secondUpsertGate = CompletableDeferred<Unit>()
            val secondDryRunStarted = CompletableDeferred<Unit>()
            val secondDryRunCancelProbe = CompletableDeferred<AutomationRun>()
            val secondDryRunLateFailureGate = CompletableDeferred<Unit>()
            var secondDryRunCancelled = false

            var upsertCalls = 0
            var dryRunCalls = 0
            val gateway = FakeAutomationRuntimeGateway(listOf(AutomationPreviewFixtures.sampleRule)).apply {
                upsertRuleHandler = {
                    upsertCalls += 1
                    if (upsertCalls == 1) {
                        firstUpsertStarted.complete(Unit)
                        firstUpsertGate.await()
                        throw IllegalStateException("磁盘只读")
                    } else {
                        secondUpsertStarted.complete(Unit)
                        secondUpsertGate.await()
                        throw IllegalStateException("数据库锁定")
                    }
                }
                dryRunHandler = {
                    dryRunCalls += 1
                    if (dryRunCalls == 1) {
                        firstDryRunStarted.complete(Unit)
                        try {
                            firstDryRunCancelProbe.await()
                        } catch (_: CancellationException) {
                            firstDryRunCancelled = true
                            withContext(NonCancellable) { firstDryRunLateResult.await() }
                        }
                    } else {
                        secondDryRunStarted.complete(Unit)
                        try {
                            secondDryRunCancelProbe.await()
                        } catch (_: CancellationException) {
                            secondDryRunCancelled = true
                            withContext(NonCancellable) { secondDryRunLateFailureGate.await() }
                            throw IllegalStateException("试运行迟到异常")
                        }
                    }
                }
            }
            val viewModel = AutomationViewModel(gateway)
            advanceUntilIdle()

            // 场景 A：upsertRule 挂起期间触发 DryRunDraft，随后保存抛异常；迟到试运行结果不得覆写保存失败提示。
            viewModel.dispatch(AutomationUiAction.EditRule(AutomationPreviewFixtures.sampleRule))
            viewModel.dispatch(AutomationUiAction.SaveDraft)
            runCurrent()
            assertTrue(firstUpsertStarted.isCompleted)

            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            runCurrent()
            assertTrue(firstDryRunStarted.isCompleted)
            assertFalse(firstDryRunCancelled)

            firstUpsertGate.complete(Unit)
            runCurrent()
            assertTrue(firstDryRunCancelled)
            assertEquals(AutomationScreenMode.EDITOR, viewModel.uiState.value.mode)
            assertNull(viewModel.uiState.value.latestDryRun)
            assertEquals("保存失败：磁盘只读", viewModel.uiState.value.error)

            firstDryRunLateResult.complete(
                sampleRun(
                    runId = "dryrun-stale-after-save-failure",
                    ruleId = AutomationPreviewFixtures.sampleRule.id,
                    status = RunStatus.WOULD_EXECUTE,
                    statusReason = "保存失败后迟到结果"
                )
            )
            advanceUntilIdle()
            assertEquals(AutomationScreenMode.EDITOR, viewModel.uiState.value.mode)
            assertNull(viewModel.uiState.value.latestDryRun)
            assertEquals("保存失败：磁盘只读", viewModel.uiState.value.error)

            // 场景 B：保存抛异常取消在途试运行后，即使被取消试运行在 NonCancellable 中迟到抛错，也不得覆写保存失败提示。
            viewModel.dispatch(AutomationUiAction.SaveDraft)
            runCurrent()
            assertTrue(secondUpsertStarted.isCompleted)

            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            runCurrent()
            assertTrue(secondDryRunStarted.isCompleted)
            assertFalse(secondDryRunCancelled)

            secondUpsertGate.complete(Unit)
            runCurrent()
            assertTrue(secondDryRunCancelled)
            assertEquals(AutomationScreenMode.EDITOR, viewModel.uiState.value.mode)
            assertNull(viewModel.uiState.value.latestDryRun)
            assertEquals("保存失败：数据库锁定", viewModel.uiState.value.error)

            secondDryRunLateFailureGate.complete(Unit)
            advanceUntilIdle()
            assertEquals(AutomationScreenMode.EDITOR, viewModel.uiState.value.mode)
            assertNull(viewModel.uiState.value.latestDryRun)
            assertEquals("保存失败：数据库锁定", viewModel.uiState.value.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun deletingUnrelatedRuleDoesNotCancelOrClearOtherRuleDryRun() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        Dispatchers.setMain(dispatcher)
        try {
            val ruleA = AutomationPreviewFixtures.sampleRule
            val ruleB = ruleA.copy(id = "rule-b", name = "晚间水电提醒")
            val ruleC = ruleA.copy(id = "rule-c", name = "无关规则 C")
            val ruleD = ruleA.copy(id = "rule-d", name = "待删规则 D")

            val dryRunAStarted = CompletableDeferred<Unit>()
            val dryRunAResult = CompletableDeferred<AutomationRun>()
            var dryRunACancelled = false

            val deleteAStarted = CompletableDeferred<Unit>()
            val deleteAGate = CompletableDeferred<Unit>()
            val dryRunBStarted = CompletableDeferred<Unit>()
            val dryRunBResult = CompletableDeferred<AutomationRun>()
            var dryRunBCancelled = false

            val deleteDStarted = CompletableDeferred<Unit>()
            val deleteDGate = CompletableDeferred<Unit>()
            val runBFinished = sampleRun(
                runId = "dryrun-rule-b-finished",
                ruleId = ruleB.id,
                status = RunStatus.WOULD_EXECUTE,
                statusReason = "规则 B 已完成结果"
            )

            var dryRunBCalls = 0
            val gateway = FakeAutomationRuntimeGateway(listOf(ruleA, ruleB, ruleC, ruleD)).apply {
                deleteRuleHandler = { ruleId ->
                    when (ruleId) {
                        ruleA.id -> {
                            deleteAStarted.complete(Unit)
                            deleteAGate.await()
                        }
                        ruleD.id -> {
                            deleteDStarted.complete(Unit)
                            deleteDGate.await()
                        }
                    }
                }
                dryRunHandler = { rule ->
                    when (rule.id) {
                        ruleA.id -> {
                            dryRunAStarted.complete(Unit)
                            try {
                                dryRunAResult.await()
                            } catch (cancel: CancellationException) {
                                dryRunACancelled = true
                                throw cancel
                            }
                        }
                        ruleB.id -> {
                            dryRunBCalls += 1
                            if (dryRunBCalls == 1) {
                                dryRunBStarted.complete(Unit)
                                try {
                                    dryRunBResult.await()
                                } catch (cancel: CancellationException) {
                                    dryRunBCancelled = true
                                    throw cancel
                                }
                            } else {
                                runBFinished
                            }
                        }
                        else -> sampleRun(runId = "dryrun-" + rule.id, ruleId = rule.id)
                    }
                }
            }
            val viewModel = AutomationViewModel(gateway)
            advanceUntilIdle()

            // 场景 A：规则 A 试运行在途时删除无关规则 C，不得误取消规则 A 试运行。
            viewModel.dispatch(AutomationUiAction.EditRule(ruleA))
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            runCurrent()
            assertTrue(dryRunAStarted.isCompleted)
            assertFalse(dryRunACancelled)

            viewModel.dispatch(AutomationUiAction.DeleteRule(ruleC))
            runCurrent()
            assertFalse(dryRunACancelled)
            assertFalse(viewModel.uiState.value.rules.any { it.id == ruleC.id })

            val runA = sampleRun(
                runId = "dryrun-rule-a",
                ruleId = ruleA.id,
                status = RunStatus.WOULD_EXECUTE,
                statusReason = "规则 A 有效"
            )
            dryRunAResult.complete(runA)
            advanceUntilIdle()
            assertEquals(runA, viewModel.uiState.value.latestDryRun)
            assertEquals("试运行：WOULD_EXECUTE · 规则 A 有效", viewModel.uiState.value.message)
            assertNull(viewModel.uiState.value.error)

            // 场景 B：删除规则 A 挂起期间切换到规则 B 发起试运行，规则 A 删除完成不得误取消规则 B 在途试运行。
            viewModel.dispatch(AutomationUiAction.EditRule(ruleA))
            viewModel.dispatch(AutomationUiAction.DeleteRule(ruleA))
            runCurrent()
            assertTrue(deleteAStarted.isCompleted)

            viewModel.dispatch(AutomationUiAction.EditRule(ruleB))
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            runCurrent()
            assertTrue(dryRunBStarted.isCompleted)
            assertFalse(dryRunBCancelled)

            deleteAGate.complete(Unit)
            runCurrent()
            assertFalse(dryRunBCancelled)
            assertFalse(viewModel.uiState.value.rules.any { it.id == ruleA.id })

            val runB = sampleRun(
                runId = "dryrun-rule-b-inflight",
                ruleId = ruleB.id,
                status = RunStatus.WOULD_EXECUTE,
                statusReason = "规则 B 在途完成"
            )
            dryRunBResult.complete(runB)
            advanceUntilIdle()
            assertEquals(runB, viewModel.uiState.value.latestDryRun)
            assertEquals("试运行：WOULD_EXECUTE · 规则 B 在途完成", viewModel.uiState.value.message)
            assertNull(viewModel.uiState.value.error)

            // 场景 C：删除规则 D 挂起期间切换到规则 B 且试运行已完成，规则 D 删除完成不得误清规则 B 的 latestDryRun。
            viewModel.dispatch(AutomationUiAction.EditRule(ruleD))
            viewModel.dispatch(AutomationUiAction.DeleteRule(ruleD))
            runCurrent()
            assertTrue(deleteDStarted.isCompleted)

            viewModel.dispatch(AutomationUiAction.EditRule(ruleB))
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            runCurrent()
            assertEquals(runBFinished, viewModel.uiState.value.latestDryRun)

            deleteDGate.complete(Unit)
            advanceUntilIdle()
            assertEquals(runBFinished, viewModel.uiState.value.latestDryRun)
            assertFalse(viewModel.uiState.value.rules.any { it.id == ruleD.id })
            assertEquals("规则与本地运行记录已删除", viewModel.uiState.value.message)
            assertNull(viewModel.uiState.value.error)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun editingShowsOnlyThisRulesHistoryAndClearsItForNewDrafts() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val first = AutomationPreviewFixtures.sampleRule
            val second = first.copy(id = "second")
            val gateway = FakeAutomationRuntimeGateway(listOf(first, second))
            val viewModel = AutomationViewModel(gateway)
            val committed = sampleRun("stored", first.id, RunStatus.EXECUTED).copy(dryRun = false)
            gateway.runsFlow.value = listOf(committed, committed.copy(ruleId = second.id), committed.copy(dryRun = true))
            viewModel.dispatch(AutomationUiAction.EditRule(first))
            advanceUntilIdle()
            assertEquals(listOf(committed), viewModel.uiState.value.runs)
            viewModel.dispatch(AutomationUiAction.NewRule)
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.runs.isEmpty())
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun clickingAnotherReminderShowsOnlyItsCommittedRun() = runTest {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val first = AutomationPreviewFixtures.sampleRule.copy(enabled = true)
            val second = first.copy(id = "second")
            val gateway = FakeAutomationRuntimeGateway(listOf(first, second))
            val viewModel = AutomationViewModel(gateway)
            advanceUntilIdle()
            for (rule in listOf(first, second)) {
                val run = sampleRun("run-" + rule.id, rule.id, RunStatus.EXECUTED).copy(dryRun = false)
                gateway.notificationResult = run
                viewModel.openNotification(AutomationRunLink("digest", run.runId, baseTime.plusSeconds(60)))
                advanceUntilIdle()
                assertEquals(AutomationScreenMode.RUNS, viewModel.uiState.value.mode)
                assertEquals(rule.id, viewModel.uiState.value.selectedRuleId)
                assertEquals(listOf(run), viewModel.uiState.value.runs)
            }
        } finally {
            Dispatchers.resetMain()
        }
    }

    private fun sampleRun(
        runId: String,
        ruleId: String,
        status: RunStatus = RunStatus.WOULD_EXECUTE,
        statusReason: String? = null,
        evaluations: List<ConditionResult> = listOf(
            ConditionResult(
                conditionType = BuiltinAutomationTypes.CONDITION_HAS_CLASS_TODAY,
                passed = true,
                certainty = Certainty.CERTAIN,
                evidence = listOf(Evidence("timetable.today", "今日有课", at = baseTime))
            )
        ),
        outcomes: List<ActionOutcome> = listOf(
            ActionOutcome(
                actionType = BuiltinAutomationTypes.ACTION_LOCAL_NOTIFICATION,
                risk = ActionRisk.LOCAL_NOTIFY,
                status = ActionOutcomeStatus.DRY_RUN_PREVIEW,
                detail = "将发送本地通知"
            )
        )
    ): AutomationRun = AutomationRun(
        runId = runId,
        ruleId = ruleId,
        triggerInstanceKey = "dryrun:" + runId,
        firedAt = baseTime,
        evaluations = evaluations,
        outcomes = outcomes,
        status = status,
        dryRun = true,
        dedupeKey = "dryrun:dedupe:" + runId,
        startedAt = baseTime,
        finishedAt = baseTime.plusSeconds(1),
        statusReason = statusReason
    )

    private class FakeAutomationRuntimeGateway(
        initialRules: List<AutomationRule> = emptyList()
    ) : AutomationRuntimeGateway {
        var scopeProvider: () -> SchoolAccountScope = { AutomationPreviewFixtures.scope }
        override val scope: SchoolAccountScope get() = scopeProvider()
        private val rulesFlow = MutableStateFlow(initialRules)
        val runsFlow = MutableStateFlow<List<AutomationRun>>(emptyList())
        var dryRunHandler: suspend (AutomationRule) -> AutomationRun = {
            error("未配置 dryRunHandler")
        }
        var upsertRuleHandler: (suspend (AutomationRule) -> Unit)? = null
        var deleteRuleHandler: (suspend (String) -> Unit)? = null

        override fun observeRules(): Flow<List<AutomationRule>> = rulesFlow

        override suspend fun upsertRule(rule: AutomationRule) {
            upsertRuleHandler?.invoke(rule)
            rulesFlow.value = rulesFlow.value.filterNot { it.id == rule.id } + rule
        }

        override suspend fun deleteRule(ruleId: String) {
            deleteRuleHandler?.invoke(ruleId)
            rulesFlow.value = rulesFlow.value.filterNot { it.id == ruleId }
        }

        override suspend fun setRuleEnabled(ruleId: String, enabled: Boolean) {
            rulesFlow.value = rulesFlow.value.map { if (it.id == ruleId) it.copy(enabled = enabled) else it }
        }

        override suspend fun dryRun(rule: AutomationRule): AutomationRun = dryRunHandler(rule)

        var notificationResult: AutomationRun? = null
        override suspend fun notificationRun(link: AutomationRunLink): AutomationRun? = notificationResult
        override fun observeRuns(ruleId: String): Flow<List<AutomationRun>> = runsFlow
    }
}
