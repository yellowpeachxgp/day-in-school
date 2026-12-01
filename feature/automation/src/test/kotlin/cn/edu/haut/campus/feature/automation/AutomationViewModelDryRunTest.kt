package cn.edu.haut.campus.feature.automation

import cn.edu.haut.campus.core.automation.ActionOutcome
import cn.edu.haut.campus.core.automation.ActionOutcomeStatus
import cn.edu.haut.campus.core.automation.ActionRisk
import cn.edu.haut.campus.core.automation.AutomationRule
import cn.edu.haut.campus.core.automation.AutomationRun
import cn.edu.haut.campus.core.automation.BuiltinAutomationTemplates
import cn.edu.haut.campus.core.automation.BuiltinAutomationTypes
import cn.edu.haut.campus.core.automation.Certainty
import cn.edu.haut.campus.core.automation.ConditionResult
import cn.edu.haut.campus.core.automation.Evidence
import cn.edu.haut.campus.core.automation.RunStatus
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.feature.automation.preview.AutomationPreviewFixtures
import cn.edu.haut.campus.feature.automation.state.AutomationScreenMode
import cn.edu.haut.campus.feature.automation.state.AutomationUiAction
import cn.edu.haut.campus.feature.automation.state.AutomationUiState
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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
            val firstDeferred = CompletableDeferred<AutomationRun>()
            val secondDeferred = CompletableDeferred<AutomationRun>()
            var calls = 0
            val gateway = FakeAutomationRuntimeGateway().apply {
                dryRunHandler = {
                    calls += 1
                    if (calls == 1) firstDeferred.await() else secondDeferred.await()
                }
            }
            val viewModel = AutomationViewModel(gateway)
            advanceUntilIdle()

            viewModel.dispatch(AutomationUiAction.NewRule)
            val ruleId = viewModel.uiState.value.draft.id
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.latestDryRun)

            // 第一次试运行挂起期间用户编辑草稿，随后旧结果到达不得回写。
            viewModel.dispatch(AutomationUiAction.UpdateDraft { it.copy(name = "编辑后的规则") })
            firstDeferred.complete(sampleRun(runId = "dryrun-stale-1", ruleId = ruleId))
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.latestDryRun)

            // 第二次试运行正常完成写入最新结果。
            viewModel.dispatch(AutomationUiAction.DryRunDraft)
            advanceUntilIdle()
            val freshRun = sampleRun(runId = "dryrun-fresh-2", ruleId = ruleId)
            secondDeferred.complete(freshRun)
            advanceUntilIdle()
            assertEquals(freshRun, viewModel.uiState.value.latestDryRun)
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
        override val scope: SchoolAccountScope = AutomationPreviewFixtures.scope
        private val rulesFlow = MutableStateFlow(initialRules)
        private val runsFlow = MutableStateFlow<List<AutomationRun>>(emptyList())
        var dryRunHandler: suspend (AutomationRule) -> AutomationRun = {
            error("未配置 dryRunHandler")
        }

        override fun observeRules(): Flow<List<AutomationRule>> = rulesFlow

        override suspend fun upsertRule(rule: AutomationRule) {
            rulesFlow.value = rulesFlow.value.filterNot { it.id == rule.id } + rule
        }

        override suspend fun deleteRule(ruleId: String) {
            rulesFlow.value = rulesFlow.value.filterNot { it.id == ruleId }
        }

        override suspend fun setRuleEnabled(ruleId: String, enabled: Boolean) {
            rulesFlow.value = rulesFlow.value.map { if (it.id == ruleId) it.copy(enabled = enabled) else it }
        }

        override suspend fun dryRun(rule: AutomationRule): AutomationRun = dryRunHandler(rule)

        override fun observeRuns(ruleId: String): Flow<List<AutomationRun>> = runsFlow
    }
}
