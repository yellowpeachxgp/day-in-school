package cn.edu.haut.campus.feature.procedures.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.theme.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.guide.GuideRunStatus
import cn.edu.haut.campus.core.guide.GuideStepStatus
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.packages.datapack.DataPackContactKind
import cn.edu.haut.campus.core.packages.datapack.DataPackFreshness
import cn.edu.haut.campus.core.packages.datapack.DataPackSource
import cn.edu.haut.campus.feature.procedures.state.ProcedureContactUi
import cn.edu.haut.campus.feature.procedures.state.ProcedureFeedbackDraft
import cn.edu.haut.campus.feature.procedures.state.ProcedureFeedbackKind
import cn.edu.haut.campus.feature.procedures.state.ProcedureItemUi
import cn.edu.haut.campus.feature.procedures.state.ProcedureLinkOpenFailure
import cn.edu.haut.campus.feature.procedures.state.ProcedureMapTargetUi
import cn.edu.haut.campus.feature.procedures.state.ProcedureMaterialUi
import cn.edu.haut.campus.feature.procedures.state.ProcedureQuestionOptionUi
import cn.edu.haut.campus.feature.procedures.state.ProcedureQuestionUi
import cn.edu.haut.campus.feature.procedures.state.ProcedureScheduleDraft
import cn.edu.haut.campus.feature.procedures.state.ProcedureStepUi
import cn.edu.haut.campus.feature.procedures.state.ProceduresStatus
import cn.edu.haut.campus.feature.procedures.state.ProceduresUiState
import cn.edu.haut.campus.feature.procedures.ui.ProceduresScreen
import java.time.Instant

/** 办事导航完整骨架状态矩阵；全部为合成数据，不冒充真实学校事实。 */
object ProceduresPreviewFixtures {
    private val source = DataPackSource(
        url = "https://example.com/haut/procedure-notice",
        title = "校医院报销公开通知（示例）",
        retrievedAt = "2026-11-20"
    )
    private val mapTarget = ProcedureMapTargetUi(
        placeRef = "haut/lianhuajie/building/b_hospital",
        label = "校医院与后勤楼",
        destinationRef = "haut/lianhuajie/building/b_hospital",
        precision = cn.edu.haut.campus.feature.procedures.state.MapPrecision.BUILDING
    )

    private fun step(
        id: String,
        title: String,
        status: GuideStepStatus,
        scheduled: Boolean = false
    ) = ProcedureStepUi(
        id = id,
        title = title,
        instruction = title + "；以下来源通知为准。",
        placeRef = mapTarget.placeRef,
        mapTarget = mapTarget,
        estimatedMinutes = 20,
        status = status,
        current = status == GuideStepStatus.CURRENT,
        scheduledStartAt = if (scheduled) Instant.parse("2026-12-01T06:30:00Z") else null,
        scheduledDurationMinutes = if (scheduled) 30 else null
    )

    private fun material(completed: Boolean = false, userNote: String? = null) = ProcedureMaterialUi(
        index = 0,
        name = "门诊收费票据（示例）",
        required = true,
        validDays = null,
        sourceNote = "电子发票打印在 A4 纸上",
        completedAt = if (completed) Instant.parse("2026-11-20T02:00:00Z") else null,
        userNote = userNote
    )

    private fun question(actionable: Boolean = true, answered: String? = null) = ProcedureQuestionUi(
        id = "reimbursement-kind",
        question = "要报销的是普通转外门诊还是急诊？",
        options = listOf(
            ProcedureQuestionOptionUi("regular-referral", "普通转外门诊"),
            ProcedureQuestionOptionUi("emergency", "急诊")
        ),
        answeredValue = answered,
        actionable = actionable
    )

    fun item(
        id: String = "medical-expense-reimbursement",
        tracked: Boolean = false,
        runStatus: GuideRunStatus? = null,
        freshness: DataPackFreshness = DataPackFreshness.CURRENT,
        definitionChanged: Boolean = false,
        scheduled: Boolean = false,
        materialCompleted: Boolean = false,
        answer: String? = null
    ): ProcedureItemUi {
        val effectiveStatus = if (tracked && !definitionChanged) runStatus ?: GuideRunStatus.AWAITING_QUESTION else null
        val route = buildList {
            add("confirm-scope" to "确认报销范围")
            add("prepare-materials" to "准备报销材料")
            if (answer == "regular-referral") add("regular-referral" to "取得转诊证明")
            if (answer != null) add("submit-review" to "提交审核")
        }
        val completedCount = when {
            effectiveStatus == GuideRunStatus.COMPLETED -> route.size
            tracked && !definitionChanged -> 1
            else -> 0
        }
        return ProcedureItemUi(
            id = id,
            title = "转外门诊或急诊医疗费报销（示例）",
            summary = "参保学生按公开通知准备票据、病历和银行卡材料，在指定时间地点提交审核。",
            officeHours = "每周二 14:30—18:00（寒暑假及节假日除外，示例）",
            contacts = listOf(ProcedureContactUi(DataPackContactKind.PHONE, "00000000000", "校医院医保科（示例）")),
            verificationLevel = VerificationLevel.UNVERIFIED,
            freshness = freshness,
            verifiedAt = "2026-11-20",
            reviewBy = if (freshness == DataPackFreshness.REVIEW_DUE) "2026-11-27" else "2027-05-20",
            sources = listOf(source),
            packVersion = "2026.11.28",
            artifactSha256Short = "0123456789ab",
            tracked = tracked,
            definitionChanged = definitionChanged,
            runStatus = effectiveStatus,
            completedCount = completedCount,
            resolvedStepCount = route.size,
            pathComplete = answer != null,
            hasConditionalBranch = true,
            materials = buildList {
                add(material(materialCompleted, if (materialCompleted) "发票已按页打印（示例备注）" else null))
                if (answer != "emergency") {
                    add(material().copy(
                        index = 1,
                        name = "转诊证明",
                        required = answer == "regular-referral",
                        sourceNote = "普通转外门诊需要，急诊无需提交",
                        awaitingBranch = answer == null
                    ))
                }
            },
            steps = route.mapIndexed { index, (stepId, title) ->
                val status = when {
                    index < completedCount -> GuideStepStatus.COMPLETED
                    index == completedCount -> GuideStepStatus.CURRENT
                    else -> GuideStepStatus.UPCOMING
                }
                step(stepId, title, status, scheduled && stepId == "regular-referral")
            },
            questions = listOf(question(actionable = effectiveStatus == GuideRunStatus.AWAITING_QUESTION, answered = answer)),
            currentStepId = route.getOrNull(completedCount)?.first,
            itemMapTarget = mapTarget
        )
    }

    fun unavailableCatalog() = definitionChanged().copy(
        items = emptyList(), totalCount = 0, selectedItemId = null,
        history = listOf("示例旧清单 · 来源暂不可用，请重新确认。")
    )

    fun loading() = ProceduresUiState(status = ProceduresStatus.LOADING)

    fun error() = ProceduresUiState(
        status = ProceduresStatus.ERROR,
        errorMessage = "嵌入式流程包验签失败（示例）"
    )

    fun unsupported() = ProceduresUiState(
        status = ProceduresStatus.UNSUPPORTED,
        errorMessage = "当前学校暂无办事流程数据包（示例）"
    )

    fun emptyFilter() = ProceduresUiState(
        status = ProceduresStatus.READY,
        query = "不存在",
        totalCount = 2,
        items = emptyList()
    )

    fun untracked() = ready(item())

    fun awaitingQuestion() = ready(item(tracked = true, runStatus = GuideRunStatus.AWAITING_QUESTION))

    fun inProgress() = ready(item(tracked = true, runStatus = GuideRunStatus.IN_PROGRESS, answer = "regular-referral", materialCompleted = true))

    fun emergencyBranch() = ready(item(tracked = true, runStatus = GuideRunStatus.IN_PROGRESS, answer = "emergency"))

    fun scheduledReminder() = ready(item(tracked = true, runStatus = GuideRunStatus.IN_PROGRESS, answer = "regular-referral", scheduled = true))

    fun completed() = ready(item(tracked = true, runStatus = GuideRunStatus.COMPLETED, answer = "regular-referral", materialCompleted = true))

    fun reviewDue() = ready(item(freshness = DataPackFreshness.REVIEW_DUE))

    fun definitionChanged() = ready(item(tracked = true, definitionChanged = true)).copy(outdatedProgressCount = 1)

    fun busy() = ready(item(tracked = true)).copy(busyItemId = "medical-expense-reimbursement")

    fun scheduleDialog() = inProgress().copy(
        scheduleDraft = ProcedureScheduleDraft(
            itemId = "medical-expense-reimbursement",
            stepId = "regular-referral",
            stepTitle = "取得转诊证明",
            dateTimeInput = "2026-12-01 14:30",
            durationInput = "30"
        )
    )

    fun feedbackDialog() = inProgress().copy(
        feedbackDraft = ProcedureFeedbackDraft(
            itemId = "medical-expense-reimbursement",
            itemTitle = "转外门诊或急诊医疗费报销（示例）",
            kind = ProcedureFeedbackKind.CONTACT_INVALID,
            note = "公开电话无法接通（示例）",
            generatedText = "# 办事流程数据纠错草稿\n\n- 问题类型：联系电话或入口失效（示例）"
        )
    )

    fun invalidSchedule() = scheduleDialog().let { state ->
        state.copy(scheduleDraft = state.scheduleDraft?.copy(
            dateTimeInput = "2026-02-30 09:00",
            errorMessage = "提醒时间不是真实存在的日期时间"
        ))
    }

    fun linkOpenFailure() = inProgress().copy(
        linkOpenFailure = ProcedureLinkOpenFailure(source.url, "medical-expense-reimbursement")
    )

    fun restartConfirmation() = inProgress().copy(restartConfirmItemId = "medical-expense-reimbursement")

    val matrix: Map<String, ProceduresUiState> = linkedMapOf(
        "loading" to loading(),
        "error" to error(),
        "unsupported" to unsupported(),
        "empty-filter" to emptyFilter(),
        "untracked" to untracked(),
        "awaiting-question" to awaitingQuestion(),
        "in-progress-materials" to inProgress(),
        "emergency-branch" to emergencyBranch(),
        "scheduled-reminder" to scheduledReminder(),
        "completed" to completed(),
        "review-due" to reviewDue(),
        "definition-changed" to definitionChanged(),
        "busy" to busy(),
        "schedule-dialog" to scheduleDialog(),
        "invalid-schedule" to invalidSchedule(),
        "feedback-dialog" to feedbackDialog(),
        "link-open-failure" to linkOpenFailure(),
        "restart-confirmation" to restartConfirmation()
    )

    private fun ready(procedure: ProcedureItemUi) = ProceduresUiState(
        status = ProceduresStatus.READY,
        totalCount = 1,
        items = listOf(procedure),
        selectedItemId = procedure.id
    )

    /** 阶段 N 增量 10 态展示矩阵（含可重试/不可恢复双错态），绝不修改既有 [matrix] 18 键。 */
    val stageNViewStates: Map<String, CampusViewState> = linkedMapOf(
        "loading" to CampusViewState.Loading(
            title = "正在载入已验签办事目录",
            description = "正在读取本机公开流程数据包与个人进度，请稍候",
            progress = MotionTokens.ReducedMotionStaticLoadingProgress
        ),
        "empty" to CampusViewState.Empty(
            title = "暂无可展示的办事事项",
            description = "当前流程包没有可展示条目；应用不会编造办理流程",
            primaryAction = CampusStateAction("立即刷新", onClick = {})
        ),
        "content" to CampusViewState.Content,
        "partial" to CampusViewState.Partial(
            title = "部分办事步骤需回答分支后确定",
            description = "公开资料包含条件分支，未回答前仅展示已确定的前置步骤",
            provenanceKind = ProvenanceBadgeKind.UNVERIFIED,
            primaryAction = CampusStateAction("刷新状态", onClick = {})
        ),
        "stale" to CampusViewState.Stale(
            title = "部分办事条目已超过复核截止日期",
            description = "请优先前往公开来源页面核验后再按步骤准备材料",
            lastUpdatedText = "核验日期 2026-11-20 · 复核截止 2026-11-27",
            primaryAction = CampusStateAction("立即刷新", onClick = {})
        ),
        "error_retryable" to CampusViewState.Error(
            title = "办事目录读取暂时失败",
            description = "本机数据包校验或读取被中断，请稍后重试",
            retryable = true,
            primaryAction = CampusStateAction("重试", onClick = {}),
            secondaryAction = CampusStateAction("返回", onClick = {})
        ),
        "error_terminal" to CampusViewState.Error(
            title = "办事流程数据包签名校验失败",
            description = "数据包完整性校验未通过，为保护数据诚实性已停用目录",
            retryable = false,
            errorCode = "PACK_SIG_INVALID",
            secondaryAction = CampusStateAction("返回", onClick = {})
        ),
        "needs_permission" to CampusViewState.NeedsPermission(
            title = "需要提醒或日历权限以同步步骤提醒",
            description = "仅在当前账号范围内用于你显式登记的办事步骤提醒",
            permissionSummary = "未授权时仍可正常浏览流程与本地勾选材料",
            primaryAction = CampusStateAction("前往授权", onClick = {}),
            secondaryAction = CampusStateAction("暂不开启", onClick = {})
        ),
        "needs_login" to CampusViewState.NeedsLogin(
            title = "登录校园账号以隔离个人办事清单",
            description = "个人进度与备注按当前账号隔离保存在本机；无需登录也可浏览公开资料",
            primaryAction = CampusStateAction("前往登录", onClick = {}),
            secondaryAction = CampusStateAction("继续浏览公开目录", onClick = {})
        ),
        "offline" to CampusViewState.Offline(
            title = "当前处于离线状态",
            description = "已展示本机已验签办事流程包；前往外部来源链接需恢复网络",
            primaryAction = CampusStateAction("重试连接", onClick = {}),
            hasCachedContent = true
        ),
        "unsupported" to CampusViewState.Unsupported(
            title = "当前学校暂无办事流程数据包",
            description = "内置示例目录按学校作用域隔离，当前学校暂未提供已验签办事数据包",
            capabilityState = CapabilityState.UNSUPPORTED,
            secondaryAction = CampusStateAction("返回", onClick = {})
        )
    )
}

@Preview(showBackground = true, name = "loading")
@Composable
private fun ProceduresPreviewLoading() = ProceduresScreen(ProceduresPreviewFixtures.loading(), {}, {})

@Preview(showBackground = true, name = "error")
@Composable
private fun ProceduresPreviewError() = ProceduresScreen(ProceduresPreviewFixtures.error(), {}, {})

@Preview(showBackground = true, name = "unsupported")
@Composable
private fun ProceduresPreviewUnsupported() = ProceduresScreen(ProceduresPreviewFixtures.unsupported(), {}, {})

@Preview(showBackground = true, name = "empty-filter")
@Composable
private fun ProceduresPreviewEmpty() = ProceduresScreen(ProceduresPreviewFixtures.emptyFilter(), {}, {})

@Preview(showBackground = true, name = "untracked")
@Composable
private fun ProceduresPreviewUntracked() = ProceduresScreen(ProceduresPreviewFixtures.untracked(), {}, {})

@Preview(showBackground = true, name = "awaiting-question")
@Composable
private fun ProceduresPreviewAwaitingQuestion() = ProceduresScreen(ProceduresPreviewFixtures.awaitingQuestion(), {}, {})

@Preview(showBackground = true, name = "in-progress-materials")
@Composable
private fun ProceduresPreviewInProgress() = ProceduresScreen(ProceduresPreviewFixtures.inProgress(), {}, {})

@Preview(showBackground = true, name = "scheduled-reminder")
@Composable
private fun ProceduresPreviewScheduled() = ProceduresScreen(ProceduresPreviewFixtures.scheduledReminder(), {}, {})

@Preview(showBackground = true, name = "completed")
@Composable
private fun ProceduresPreviewCompleted() = ProceduresScreen(ProceduresPreviewFixtures.completed(), {}, {})

@Preview(showBackground = true, name = "review-due")
@Composable
private fun ProceduresPreviewReviewDue() = ProceduresScreen(ProceduresPreviewFixtures.reviewDue(), {}, {})

@Preview(showBackground = true, name = "definition-changed")
@Composable
private fun ProceduresPreviewDefinitionChanged() = ProceduresScreen(ProceduresPreviewFixtures.definitionChanged(), {}, {})

@Preview(showBackground = true, name = "schedule-dialog")
@Composable
private fun ProceduresPreviewScheduleDialog() = ProceduresScreen(ProceduresPreviewFixtures.scheduleDialog(), {}, {})

@Preview(showBackground = true, name = "feedback-dialog")
@Composable
private fun ProceduresPreviewFeedbackDialog() = ProceduresScreen(ProceduresPreviewFixtures.feedbackDialog(), {}, {})

@Preview(showBackground = true, name = "stage-n-in-progress-dark")
@Composable
private fun ProceduresStageNInProgressDarkPreview() {
    CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
        ProceduresScreen(ProceduresPreviewFixtures.inProgress(), {}, {})
    }
}

@Preview(showBackground = true, fontScale = 2f, name = "stage-n-in-progress-font200")
@Composable
private fun ProceduresStageNInProgressFont200Preview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
        ProceduresScreen(ProceduresPreviewFixtures.inProgress(), {}, {})
    }
}

@Preview(showBackground = true, name = "stage-n-liquid-glass-dark")
@Composable
private fun ProceduresStageNLiquidGlassDarkPreview() {
    CampusPreviewHarness(
        darkTheme = true,
        reduceMotion = true,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    ) {
        ProceduresScreen(ProceduresPreviewFixtures.inProgress(), {}, {})
    }
}

@Preview(showBackground = true, name = "stage-n-state-offline")
@Composable
private fun ProceduresStageNOfflinePreview() {
    CampusPreviewHarness(reduceMotion = true) {
        ProceduresScreen(
            state = ProceduresPreviewFixtures.inProgress(),
            onAction = {},
            onBack = {},
            stateOverride = ProceduresPreviewFixtures.stageNViewStates.getValue("offline")
        )
    }
}

@Preview(showBackground = true, name = "stage-n-state-needs-permission")
@Composable
private fun ProceduresStageNNeedsPermissionPreview() {
    CampusPreviewHarness(reduceMotion = true) {
        ProceduresScreen(
            state = ProceduresPreviewFixtures.inProgress(),
            onAction = {},
            onBack = {},
            stateOverride = ProceduresPreviewFixtures.stageNViewStates.getValue("needs_permission")
        )
    }
}

@Preview(showBackground = true, name = "stage-n-state-needs-login")
@Composable
private fun ProceduresStageNNeedsLoginPreview() {
    CampusPreviewHarness(reduceMotion = true) {
        ProceduresScreen(
            state = ProceduresPreviewFixtures.inProgress(),
            onAction = {},
            onBack = {},
            stateOverride = ProceduresPreviewFixtures.stageNViewStates.getValue("needs_login")
        )
    }
}

@Preview(showBackground = true, name = "旧办事清单")
@Composable
private fun ProceduresHistoryPreview() = ProceduresScreen(ProceduresPreviewFixtures.unavailableCatalog(), {}, {})
