package cn.edu.haut.campus.feature.automation.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.automation.ActionOutcome
import cn.edu.haut.campus.core.automation.ActionOutcomeStatus
import cn.edu.haut.campus.core.automation.ActionRisk
import cn.edu.haut.campus.core.automation.ActionSpec
import cn.edu.haut.campus.core.automation.AutomationRule
import cn.edu.haut.campus.core.automation.AutomationRun
import cn.edu.haut.campus.core.automation.BuiltinAutomationTemplates
import cn.edu.haut.campus.core.automation.BuiltinAutomationTypes
import cn.edu.haut.campus.core.automation.Certainty
import cn.edu.haut.campus.core.automation.CompareOp
import cn.edu.haut.campus.core.automation.ConditionResult
import cn.edu.haut.campus.core.automation.ConditionSpec
import cn.edu.haut.campus.core.automation.Evidence
import cn.edu.haut.campus.core.automation.MetricRef
import cn.edu.haut.campus.core.automation.RunStatus
import cn.edu.haut.campus.core.automation.TriggerSpec
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.feature.automation.state.AutomationEditorDraft
import cn.edu.haut.campus.feature.automation.state.AutomationScreenMode
import cn.edu.haut.campus.feature.automation.state.AutomationScreenStatus
import cn.edu.haut.campus.feature.automation.state.AutomationTemplateUiItem
import cn.edu.haut.campus.feature.automation.state.AutomationUiState
import cn.edu.haut.campus.feature.automation.ui.AutomationScreen
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** MASTER_PLAN §10.2 的 11 态矩阵 fixtures；编辑器与运行记录是额外骨架状态。 */
object AutomationPreviewFixtures {
    val scope = SchoolAccountScope(
        schoolId = SchoolId("haut"),
        accountId = AccountId("preview-account"),
        profileId = ProfileId("preview-profile"),
        campusId = CampusId("haut-lianhuajie")
    )

    val sampleRule = AutomationRule(
        id = "preview-rule",
        scope = scope,
        name = "早八带伞",
        enabled = false,
        trigger = TriggerSpec.AtTime(LocalTime.of(7, 20), setOf(DayOfWeek.MONDAY, DayOfWeek.TUESDAY)),
        conditions = listOf(
            ConditionSpec(BuiltinAutomationTypes.CONDITION_HAS_CLASS_TODAY),
            ConditionSpec(BuiltinAutomationTypes.CONDITION_WEATHER_PRECIPITATION)
        ),
        actions = listOf(
            ActionSpec(
                BuiltinAutomationTypes.ACTION_LOCAL_NOTIFICATION,
                JsonValue.Obj(
                    mapOf(
                        "title" to JsonValue.Str("早八天气提醒"),
                        "body" to JsonValue.Str("未来 3 小时可能有降水，出门前记得带伞。")
                    )
                )
            ),
            ActionSpec(BuiltinAutomationTypes.ACTION_REFRESH_HOME)
        ),
        templateId = BuiltinAutomationTemplates.TEMPLATE_EARLY_RAIN_UMBRELLA
    )

    val templateItems: List<AutomationTemplateUiItem> = BuiltinAutomationTemplates.all.map {
        AutomationTemplateUiItem(
            id = it.id,
            title = it.title,
            description = it.description,
            requiredEvidence = it.requiredEvidence
        )
    }

    val loadingState = AutomationUiState(
        loading = true,
        status = AutomationScreenStatus.LOADING,
        templates = templateItems
    )
    val emptyState = AutomationUiState(
        loading = false,
        status = AutomationScreenStatus.EMPTY,
        rules = emptyList(),
        templates = templateItems
    )
    val contentState = AutomationUiState(
        loading = false,
        status = AutomationScreenStatus.CONTENT,
        rules = listOf(sampleRule),
        templates = templateItems
    )
    val partialState = contentState.copy(
        status = AutomationScreenStatus.PARTIAL,
        statusDetail = "部分通勤证据不可用；相关条件会按 UNKNOWN 处理"
    )
    val staleState = contentState.copy(
        status = AutomationScreenStatus.STALE,
        statusDetail = "课表或天气证据可能已过期；过期证据不会触发确定性结论"
    )
    val retryableErrorState = contentState.copy(
        status = AutomationScreenStatus.ERROR_RETRYABLE,
        statusDetail = "本地数据库暂时忙碌，可重试",
        statusRetryable = true
    )
    val nonRetryableErrorState = contentState.copy(
        status = AutomationScreenStatus.ERROR_NON_RETRYABLE,
        statusDetail = "规则存储版本不兼容，需升级或清除后重建"
    )
    val needsPermissionState = contentState.copy(
        status = AutomationScreenStatus.NEEDS_PERMISSION,
        statusDetail = "通知权限未授予；启用通知动作前需要用户授权"
    )
    val needsLoginState = contentState.copy(
        status = AutomationScreenStatus.NEEDS_LOGIN,
        statusDetail = "需要选择或登录学校账号后才能使用账号级自动化"
    )
    val offlineState = contentState.copy(
        status = AutomationScreenStatus.OFFLINE,
        statusDetail = "当前离线；天气等外部输入不可用时不会误触发"
    )
    val unsupportedState = contentState.copy(
        status = AutomationScreenStatus.UNSUPPORTED,
        statusDetail = "当前学校缺少校区参考坐标或水电读数能力"
    )

    /** §10.2 要求的 11 态矩阵，测试直接断言不缺项。 */
    val stateMatrix: Map<AutomationScreenStatus, AutomationUiState> = linkedMapOf(
        AutomationScreenStatus.LOADING to loadingState,
        AutomationScreenStatus.EMPTY to emptyState,
        AutomationScreenStatus.CONTENT to contentState,
        AutomationScreenStatus.PARTIAL to partialState,
        AutomationScreenStatus.STALE to staleState,
        AutomationScreenStatus.ERROR_RETRYABLE to retryableErrorState,
        AutomationScreenStatus.ERROR_NON_RETRYABLE to nonRetryableErrorState,
        AutomationScreenStatus.NEEDS_PERMISSION to needsPermissionState,
        AutomationScreenStatus.NEEDS_LOGIN to needsLoginState,
        AutomationScreenStatus.OFFLINE to offlineState,
        AutomationScreenStatus.UNSUPPORTED to unsupportedState
    )

    // 免打扰说明会展示时区名称，预览统一使用基线中的校区时区。
    private val previewCampusZone = ZoneId.of("Asia/Shanghai")

    val editorState = contentState.copy(
        mode = AutomationScreenMode.EDITOR,
        draft = AutomationEditorDraft(
            name = "早八带伞",
            enabled = false,
            quietZone = previewCampusZone,
            templateId = BuiltinAutomationTemplates.TEMPLATE_EARLY_RAIN_UMBRELLA,
            weatherPrecipitation = true,
            weatherTermsAccepted = false
        )
    )
    val commuteEditorState = editorState.copy(
        draft = cn.edu.haut.campus.feature.automation.draftFromRule(
            BuiltinAutomationTemplates.byId(BuiltinAutomationTemplates.TEMPLATE_CROSS_CAMPUS_COMMUTE)!!.instantiate(scope)
        ).copy(travelMinutesText = "35", quietZone = previewCampusZone)
    )
    val runsState = contentState.copy(mode = AutomationScreenMode.RUNS)

    // --- 阶段 N 增量夹具（只增不删，不触碰既有 11 态 stateMatrix 与阶段 S 符号） ---

    private val stageNFixedInstant: Instant = Instant.parse("2026-12-01T00:20:00Z")

    val enabledUtilityRule = AutomationRule(
        id = "preview-rule-utility",
        scope = scope,
        name = "宿舍电费低余额提醒",
        enabled = true,
        trigger = TriggerSpec.Threshold(
            metric = MetricRef(BuiltinAutomationTypes.METRIC_UTILITY_ELECTRICITY_CENTIUNITS),
            op = CompareOp.LESS_THAN,
            value = BigDecimal("2000")
        ),
        conditions = listOf(
            ConditionSpec(BuiltinAutomationTypes.CONDITION_DATA_FRESHNESS)
        ),
        actions = listOf(
            ActionSpec(
                BuiltinAutomationTypes.ACTION_LOCAL_NOTIFICATION,
                JsonValue.Obj(
                    mapOf(
                        "title" to JsonValue.Str("电费余额偏低"),
                        "body" to JsonValue.Str("当前电表剩余低于 20 度，请及时查看宿舍余额。")
                    )
                )
            ),
            ActionSpec(BuiltinAutomationTypes.ACTION_REFRESH_HOME)
        ),
        templateId = BuiltinAutomationTemplates.TEMPLATE_FRIDAY_UTILITY_LOW_BALANCE
    )

    val richContentState = contentState.copy(
        rules = listOf(enabledUtilityRule, sampleRule)
    )

    val dryRunExecutableRun = AutomationRun(
        runId = "dryrun-preview-hit",
        ruleId = sampleRule.id,
        triggerInstanceKey = "dryrun-key-hit",
        firedAt = stageNFixedInstant,
        evaluations = listOf(
            ConditionResult(
                conditionType = BuiltinAutomationTypes.CONDITION_HAS_CLASS_TODAY,
                passed = true,
                certainty = Certainty.CERTAIN,
                evidence = listOf(
                    Evidence(
                        source = "timetable.today",
                        detail = "今日共 3 节课程，首节 08:30 高等数学",
                        at = stageNFixedInstant
                    )
                )
            ),
            ConditionResult(
                conditionType = BuiltinAutomationTypes.CONDITION_WEATHER_PRECIPITATION,
                passed = true,
                certainty = Certainty.CERTAIN,
                evidence = listOf(
                    Evidence(
                        source = "met.norway.campus",
                        detail = "未来 3 小时降水概率 65%，预计降水量 1.2 mm（Data from MET Norway）",
                        at = stageNFixedInstant
                    )
                )
            )
        ),
        outcomes = listOf(
            ActionOutcome(
                actionType = BuiltinAutomationTypes.ACTION_LOCAL_NOTIFICATION,
                risk = ActionRisk.LOCAL_NOTIFY,
                status = ActionOutcomeStatus.DRY_RUN_PREVIEW,
                detail = "将发送本地通知：早八天气提醒（未来 3 小时可能有降水，出门前记得带伞）"
            ),
            ActionOutcome(
                actionType = BuiltinAutomationTypes.ACTION_REFRESH_HOME,
                risk = ActionRisk.LOCAL_SILENT,
                status = ActionOutcomeStatus.DRY_RUN_PREVIEW,
                detail = "将静默刷新今日校园卡片与桌面小组件"
            )
        ),
        status = RunStatus.WOULD_EXECUTE,
        dryRun = true,
        dedupeKey = "dryrun-dedupe-hit",
        startedAt = stageNFixedInstant,
        finishedAt = stageNFixedInstant.plusMillis(42),
        statusReason = "全部 2 项条件基于新鲜证据通过，模拟将执行 2 项本地动作"
    )

    val dryRunUncertainRun = AutomationRun(
        runId = "dryrun-preview-unknown",
        ruleId = sampleRule.id,
        triggerInstanceKey = "dryrun-key-unknown",
        firedAt = stageNFixedInstant,
        evaluations = listOf(
            ConditionResult(
                conditionType = BuiltinAutomationTypes.CONDITION_HAS_CLASS_TODAY,
                passed = true,
                certainty = Certainty.CERTAIN,
                evidence = listOf(
                    Evidence(
                        source = "timetable.today",
                        detail = "今日有 2 节课程",
                        at = stageNFixedInstant
                    )
                )
            ),
            ConditionResult(
                conditionType = BuiltinAutomationTypes.CONDITION_WEATHER_PRECIPITATION,
                passed = false,
                certainty = Certainty.UNKNOWN,
                reason = "天气证据已过期或尚未同意 MET Norway 条款，按未知保守跳过",
                evidence = listOf(
                    Evidence(
                        source = "weather.terms",
                        detail = "termsAccepted=false，拒绝联网查询且不触发确定性结论",
                        at = stageNFixedInstant
                    )
                )
            )
        ),
        outcomes = emptyList(),
        status = RunStatus.CONDITIONS_NOT_MET,
        dryRun = true,
        dedupeKey = "dryrun-dedupe-unknown",
        startedAt = stageNFixedInstant,
        finishedAt = stageNFixedInstant.plusMillis(18),
        statusReason = "存在未知或陈旧证据，规则不会触发任何动作"
    )

    val dryRunResultState = editorState.copy(
        latestDryRun = dryRunExecutableRun
    )

    val dryRunUncertainState = editorState.copy(
        latestDryRun = dryRunUncertainRun
    )

    val richRuns: List<AutomationRun> = listOf(
        AutomationRun(
            runId = "run-executed-1",
            ruleId = sampleRule.id,
            triggerInstanceKey = "trig-executed-1",
            firedAt = stageNFixedInstant,
            evaluations = dryRunExecutableRun.evaluations,
            outcomes = listOf(
                ActionOutcome(
                    actionType = BuiltinAutomationTypes.ACTION_LOCAL_NOTIFICATION,
                    risk = ActionRisk.LOCAL_NOTIFY,
                    status = ActionOutcomeStatus.SUCCESS,
                    detail = "已发送本地通知：早八天气提醒"
                ),
                ActionOutcome(
                    actionType = BuiltinAutomationTypes.ACTION_REFRESH_HOME,
                    risk = ActionRisk.LOCAL_SILENT,
                    status = ActionOutcomeStatus.SUCCESS,
                    detail = "首页概览与小组件已更新"
                )
            ),
            status = RunStatus.EXECUTED,
            dryRun = false,
            dedupeKey = "dedupe-executed-1",
            startedAt = stageNFixedInstant,
            finishedAt = stageNFixedInstant.plusMillis(65),
            statusReason = "条件全部通过并完成 2 项本地动作"
        ),
        AutomationRun(
            runId = "run-stale-ignored-2",
            ruleId = sampleRule.id,
            triggerInstanceKey = "trig-stale-2",
            firedAt = stageNFixedInstant.minusSeconds(3600),
            evaluations = listOf(
                ConditionResult(
                    conditionType = BuiltinAutomationTypes.CONDITION_DATA_FRESHNESS,
                    passed = false,
                    certainty = Certainty.UNKNOWN,
                    reason = "课表快照已过期超过 24 小时，按陈旧数据忽略",
                    evidence = listOf(
                        Evidence(
                            source = "timetable.freshness",
                            detail = "上次同步距今 31 小时，高于阈值 24 小时",
                            at = stageNFixedInstant.minusSeconds(3600)
                        )
                    )
                )
            ),
            outcomes = emptyList(),
            status = RunStatus.CONDITIONS_NOT_MET,
            dryRun = false,
            dedupeKey = "dedupe-stale-2",
            startedAt = stageNFixedInstant.minusSeconds(3600),
            finishedAt = stageNFixedInstant.minusSeconds(3600).plusMillis(15),
            statusReason = "依赖缓存陈旧，保守忽略本次触发"
        ),
        AutomationRun(
            runId = "run-suppressed-3",
            ruleId = sampleRule.id,
            triggerInstanceKey = "trig-suppressed-3",
            firedAt = stageNFixedInstant.minusSeconds(7200),
            evaluations = listOf(
                ConditionResult(
                    conditionType = BuiltinAutomationTypes.CONDITION_HAS_CLASS_TODAY,
                    passed = true,
                    certainty = Certainty.CERTAIN
                )
            ),
            outcomes = listOf(
                ActionOutcome(
                    actionType = BuiltinAutomationTypes.ACTION_LOCAL_NOTIFICATION,
                    risk = ActionRisk.LOCAL_NOTIFY,
                    status = ActionOutcomeStatus.SKIPPED_QUIET_HOURS,
                    detail = "当前处于静默免打扰时段，通知已跳过"
                )
            ),
            status = RunStatus.SUPPRESSED,
            dryRun = false,
            dedupeKey = "dedupe-suppressed-3",
            startedAt = stageNFixedInstant.minusSeconds(7200),
            finishedAt = stageNFixedInstant.minusSeconds(7200).plusMillis(12),
            statusReason = "命中静默免打扰窗口，已跳过通知提醒"
        ),
        dryRunExecutableRun,
        AutomationRun(
            runId = "run-failed-5",
            ruleId = sampleRule.id,
            triggerInstanceKey = "trig-failed-5",
            firedAt = stageNFixedInstant.minusSeconds(10800),
            evaluations = listOf(
                ConditionResult(
                    conditionType = BuiltinAutomationTypes.CONDITION_HAS_CLASS_TODAY,
                    passed = true,
                    certainty = Certainty.CERTAIN
                )
            ),
            outcomes = listOf(
                ActionOutcome(
                    actionType = BuiltinAutomationTypes.ACTION_LOCAL_NOTIFICATION,
                    risk = ActionRisk.LOCAL_NOTIFY,
                    status = ActionOutcomeStatus.FAILED,
                    detail = "未授予系统通知权限，动作执行失败"
                )
            ),
            status = RunStatus.FAILED,
            dryRun = false,
            dedupeKey = "dedupe-failed-5",
            startedAt = stageNFixedInstant.minusSeconds(10800),
            finishedAt = stageNFixedInstant.minusSeconds(10800).plusMillis(20),
            statusReason = "本地通知渠道不可用"
        )
    )

    val quietEditorWithHistory = editorState.copy(
        selectedRuleId = sampleRule.id,
        draft = cn.edu.haut.campus.feature.automation.draftFromRule(sampleRule).copy(
            quietEnabled = true,
            quietZone = previewCampusZone
        ),
        runs = richRuns
    )

    val richRunsState = runsState.copy(
        selectedRuleId = sampleRule.id,
        runs = richRuns
    )
}

@Preview(showBackground = true, name = "自动化-Loading")
@Composable
private fun AutomationLoadingPreview() = AutomationScreen(AutomationPreviewFixtures.loadingState) {}

@Preview(showBackground = true, name = "自动化-Empty")
@Composable
private fun AutomationEmptyPreview() = AutomationScreen(AutomationPreviewFixtures.emptyState) {}

@Preview(showBackground = true, name = "自动化-Content")
@Composable
private fun AutomationContentPreview() = AutomationScreen(AutomationPreviewFixtures.contentState) {}

@Preview(showBackground = true, name = "自动化-Partial")
@Composable
private fun AutomationPartialPreview() = AutomationScreen(AutomationPreviewFixtures.partialState) {}

@Preview(showBackground = true, name = "自动化-Stale")
@Composable
private fun AutomationStalePreview() = AutomationScreen(AutomationPreviewFixtures.staleState) {}

@Preview(showBackground = true, name = "自动化-ErrorRetryable")
@Composable
private fun AutomationRetryableErrorPreview() = AutomationScreen(AutomationPreviewFixtures.retryableErrorState) {}

@Preview(showBackground = true, name = "自动化-ErrorNonRetryable")
@Composable
private fun AutomationNonRetryableErrorPreview() = AutomationScreen(AutomationPreviewFixtures.nonRetryableErrorState) {}

@Preview(showBackground = true, name = "自动化-NeedsPermission")
@Composable
private fun AutomationNeedsPermissionPreview() = AutomationScreen(AutomationPreviewFixtures.needsPermissionState) {}

@Preview(showBackground = true, name = "自动化-NeedsLogin")
@Composable
private fun AutomationNeedsLoginPreview() = AutomationScreen(AutomationPreviewFixtures.needsLoginState) {}

@Preview(showBackground = true, name = "自动化-Offline")
@Composable
private fun AutomationOfflinePreview() = AutomationScreen(AutomationPreviewFixtures.offlineState) {}

@Preview(showBackground = true, name = "自动化-Unsupported")
@Composable
private fun AutomationUnsupportedPreview() = AutomationScreen(AutomationPreviewFixtures.unsupportedState) {}

@Preview(showBackground = true, name = "自动化-编辑器")
@Composable
private fun AutomationEditorPreview() = AutomationScreen(AutomationPreviewFixtures.editorState) {}

@Preview(showBackground = true, name = "自动化-运行记录")
@Composable
private fun AutomationRunsPreview() = AutomationScreen(AutomationPreviewFixtures.runsState) {}

@Preview(showBackground = true, name = "自动化-阶段N-深色规则与模板")
@Composable
private fun AutomationStageNDarkContentPreview() = CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
    AutomationScreen(AutomationPreviewFixtures.richContentState) {}
}

@Preview(showBackground = true, name = "自动化-阶段N-200%字号规则列表")
@Composable
private fun AutomationStageNFont200ContentPreview() = CampusPreviewHarness(fontScale = 2f, reduceMotion = true) {
    AutomationScreen(AutomationPreviewFixtures.richContentState) {}
}

@Preview(showBackground = true, name = "自动化-阶段N-试运行命中详情")
@Composable
private fun AutomationStageNDryRunHitPreview() = CampusPreviewHarness(reduceMotion = true) {
    AutomationScreen(AutomationPreviewFixtures.dryRunResultState) {}
}

@Preview(showBackground = true, name = "自动化-阶段N-深色试运行未知证据")
@Composable
private fun AutomationStageNDarkDryRunUnknownPreview() = CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
    AutomationScreen(AutomationPreviewFixtures.dryRunUncertainState) {}
}

@Preview(showBackground = true, name = "自动化-阶段N-运行记录时间线")
@Composable
private fun AutomationStageNRunHistoryPreview() = CampusPreviewHarness(reduceMotion = true) {
    AutomationScreen(AutomationPreviewFixtures.richRunsState) {}
}
