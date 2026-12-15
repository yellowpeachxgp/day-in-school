package cn.edu.haut.campus.feature.opportunities.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.theme.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.guide.EligibilityState
import cn.edu.haut.campus.core.guide.OpportunityApplicationStatus
import cn.edu.haut.campus.core.guide.RequirementFactSource
import cn.edu.haut.campus.core.guide.RequirementSatisfaction
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.packages.datapack.DataPackFreshness
import cn.edu.haut.campus.core.packages.datapack.DataPackSource
import cn.edu.haut.campus.core.packages.datapack.OpportunityCategory
import cn.edu.haut.campus.feature.opportunities.state.ManualOverrideDraft
import cn.edu.haut.campus.feature.opportunities.state.OpportunitiesStatus
import cn.edu.haut.campus.feature.opportunities.state.OpportunitiesUiState
import cn.edu.haut.campus.feature.opportunities.state.OpportunityItemUi
import cn.edu.haut.campus.feature.opportunities.state.OpportunityMaterialUi
import cn.edu.haut.campus.feature.opportunities.state.OpportunityRequirementUi
import cn.edu.haut.campus.feature.opportunities.ui.OpportunitiesScreen
import java.time.Instant

/** 机会中心状态矩阵夹具；全部为合成数据，不代表学校确认。 */
object OpportunitiesPreviewFixtures {
    private val source = DataPackSource(
        url = "https://example.com/public-notice",
        title = "公开通知示例",
        retrievedAt = "2026-11-28"
    )

    private fun requirement(
        id: String,
        computable: Boolean,
        satisfaction: RequirementSatisfaction,
        source: RequirementFactSource?
    ) = OpportunityRequirementUi(
        id = id,
        text = when (id) {
            "gpa-3" -> "学分平均绩点达到 3.0 及以上"
            "no-failed-course" -> "评选年度内无不及格科目"
            else -> "按公开通知要求提交真实有效材料"
        },
        computable = computable,
        satisfaction = if (source == null) RequirementSatisfaction.UNKNOWN else satisfaction,
        automaticSatisfaction = when {
            satisfaction == RequirementSatisfaction.NOT_SATISFIED -> RequirementSatisfaction.NOT_SATISFIED
            source == RequirementFactSource.COMPUTED -> satisfaction
            else -> RequirementSatisfaction.UNKNOWN
        },
        factSource = source,
        factNote = when (source) {
            RequirementFactSource.COMPUTED -> "按成绩库合成夹具计算"
            RequirementFactSource.USER_ATTESTATION -> "用户手动确认；不自动提升为符合"
            null -> null
        }
    )

    private fun material(expired: Boolean = false, completed: Boolean = false) = OpportunityMaterialUi(
        index = 0,
        name = "申请审批表",
        required = true,
        note = "需签字盖章",
        validDays = 30,
        completedAt = if (completed) Instant.parse("2026-10-01T00:00:00Z") else null,
        expiresAt = if (completed) Instant.parse("2026-10-31T00:00:00Z") else null,
        expired = expired,
        effectivelyCompleted = completed && !expired
    )

    fun item(
        id: String = "demo-scholarship",
        tracked: Boolean = false,
        eligibility: EligibilityState = EligibilityState.NEEDS_VERIFICATION,
        requirementSource: RequirementFactSource? = null,
        expiredMaterial: Boolean = false,
        overridden: Boolean = false,
        freshness: DataPackFreshness = DataPackFreshness.CURRENT,
        applicationStatus: OpportunityApplicationStatus? = if (tracked) OpportunityApplicationStatus.TRACKING else null
    ) = OpportunityItemUi(
        id = id,
        title = "本专科优秀学生奖学金（示例）",
        summary = "奖励学习成绩优秀、综合素质全面的学生；具体名额和条件以公开通知为准。",
        category = OpportunityCategory.SCHOLARSHIP,
        organizer = "学生资助管理中心（示例）",
        deadlineAt = "2026-12-05T17:00:00+08:00",
        deadlinePassed = false,
        applicationUrl = "https://example.com/apply",
        verificationLevel = VerificationLevel.UNVERIFIED,
        freshness = freshness,
        sources = listOf(source),
        packVersion = "2026.11.28",
        artifactSha256Short = "0123456789ab",
        tracked = tracked,
        applicationStatus = applicationStatus,
        baseEligibility = eligibility,
        effectiveEligibility = if (overridden) EligibilityState.ELIGIBLE else eligibility,
        manuallyOverridden = overridden,
        manualOverrideReason = if (overridden) "学院书面确认可申报（示例）" else null,
        missingRequirementIds = if (eligibility == EligibilityState.NEEDS_VERIFICATION) listOf("materials") else emptyList(),
        requirements = listOf(
            requirement("gpa-3", computable = true, satisfaction = RequirementSatisfaction.SATISFIED, source = requirementSource),
            requirement("materials", computable = false, satisfaction = RequirementSatisfaction.UNKNOWN, source = null)
        ),
        materials = listOf(material(expiredMaterial, completed = expiredMaterial))
    )

    fun planning() = manualOverride().let { state ->
        state.copy(editor = cn.edu.haut.campus.feature.opportunities.state.OpportunityEditor(
            item = state.items.single(),
            mode = cn.edu.haut.campus.feature.opportunities.state.EditorMode.PLAN,
            dateTime = "2027-05-01 09:00",
            interval = "60"
        ))
    }

    fun unavailableCatalog() = manualOverride().copy(
        items = emptyList(), totalCount = 0, selectedItemId = null,
        history = listOf("示例旧清单 · 来源暂不可用，请重新确认。")
    )

    fun loading() = OpportunitiesUiState(status = OpportunitiesStatus.LOADING)

    fun error() = OpportunitiesUiState(
        status = OpportunitiesStatus.ERROR,
        errorMessage = "嵌入式机会包验签失败（示例）"
    )

    fun emptyFilter() = OpportunitiesUiState(
        status = OpportunitiesStatus.READY,
        query = "不存在",
        totalCount = 2,
        items = emptyList()
    )

    fun needsVerification() = OpportunitiesUiState(
        status = OpportunitiesStatus.READY,
        totalCount = 1,
        items = listOf(item()),
        selectedItemId = "demo-scholarship"
    )

    fun computedButStillNeedsVerification() = OpportunitiesUiState(
        status = OpportunitiesStatus.READY,
        totalCount = 1,
        items = listOf(
            item(
                eligibility = EligibilityState.NEEDS_VERIFICATION,
                requirementSource = RequirementFactSource.COMPUTED
            )
        ),
        selectedItemId = "demo-scholarship"
    )

    fun trackedProgressExpiredMaterial() = OpportunitiesUiState(
        status = OpportunitiesStatus.READY,
        totalCount = 1,
        items = listOf(
            item(
                tracked = true,
                eligibility = EligibilityState.NEEDS_VERIFICATION,
                requirementSource = RequirementFactSource.COMPUTED,
                expiredMaterial = true
            )
        ),
        selectedItemId = "demo-scholarship"
    )

    fun readOnlyHistory(): OpportunitiesUiState {
        val current = item(tracked = true).copy(
            archivedRecords = listOf("只读历史 · 合成证书依据 · 不计入当前资格和材料")
        )
        return OpportunitiesUiState(
            status = OpportunitiesStatus.READY,
            totalCount = 1,
            items = listOf(current),
            selectedItemId = current.id
        )
    }

    fun userAttestationStillNeedsVerification(): OpportunitiesUiState {
        val base = item(tracked = true, eligibility = EligibilityState.NEEDS_VERIFICATION)
        val attested = base.copy(
            requirements = base.requirements.map { requirement ->
                if (requirement.id == "materials") {
                    requirement.copy(
                        satisfaction = RequirementSatisfaction.SATISFIED,
                        automaticSatisfaction = RequirementSatisfaction.UNKNOWN,
                        factSource = RequirementFactSource.USER_ATTESTATION,
                        factNote = "用户手动确认；不自动提升为符合"
                    )
                } else {
                    requirement
                }
            }
        )
        return OpportunitiesUiState(
            status = OpportunitiesStatus.READY,
            totalCount = 1,
            items = listOf(attested),
            selectedItemId = attested.id
        )
    }

    fun reviewDue() = OpportunitiesUiState(
        status = OpportunitiesStatus.READY,
        totalCount = 1,
        items = listOf(item(freshness = DataPackFreshness.REVIEW_DUE)),
        selectedItemId = "demo-scholarship"
    )

    fun submittedDeadline() = OpportunitiesUiState(
        status = OpportunitiesStatus.READY,
        totalCount = 1,
        items = listOf(
            item(
                tracked = true,
                eligibility = EligibilityState.NEEDS_VERIFICATION,
                requirementSource = RequirementFactSource.COMPUTED,
                applicationStatus = OpportunityApplicationStatus.SUBMITTED
            )
        ),
        selectedItemId = "demo-scholarship"
    )

    fun manualOverride() = OpportunitiesUiState(
        status = OpportunitiesStatus.READY,
        totalCount = 1,
        items = listOf(item(tracked = true, overridden = true)),
        selectedItemId = "demo-scholarship"
    )

    fun linkFailure() = manualOverride().copy(
        linkFeedback = cn.edu.haut.campus.feature.opportunities.state.OpportunityLinkFeedback(
            "demo-scholarship", "https://example.com/apply", "示例申请入口待复核", openFailed = true
        )
    )

    fun overrideDialog() = manualOverride().copy(
        overrideDraft = ManualOverrideDraft(
            itemId = "demo-scholarship",
            state = EligibilityState.ELIGIBLE,
            reason = ""
        )
    )

    /** 阶段 N 增量 10 态展示矩阵（含可重试/不可恢复双错态），不改动既有阶段 S 符号。 */
    val stageNViewStates: Map<String, CampusViewState> = linkedMapOf(
        "loading" to CampusViewState.Loading(
            title = "正在载入已验签机会目录",
            description = "正在读取本机机会数据包与本地成绩核对依据，请稍候",
            progress = MotionTokens.ReducedMotionStaticLoadingProgress
        ),
        "empty" to CampusViewState.Empty(
            title = "暂无可展示的校园机会",
            description = "当前条件下暂无可用奖助学金、竞赛或项目记录；应用不会编造机会信息",
            primaryAction = CampusStateAction("返回", onClick = {})
        ),
        "content" to CampusViewState.Content,
        "partial" to CampusViewState.Partial(
            title = "部分资格条件缺少本地成绩依据",
            description = "仅已完成可计算条件的本地推导，其余非量化条件仍需人工核实",
            provenanceKind = ProvenanceBadgeKind.ESTIMATED,
            primaryAction = CampusStateAction("查看依据", onClick = {})
        ),
        "stale" to CampusViewState.Stale(
            title = "部分机会条目已超过复核截止日期",
            description = "名额、条件与截止时间可能变化，请以主办方最新公开通知为准",
            lastUpdatedText = "2026-11-28",
            primaryAction = CampusStateAction("立即刷新", onClick = {})
        ),
        "error_retryable" to CampusViewState.Error(
            title = "机会目录读取暂时失败",
            description = "读取本地成绩库或机会数据包时发生临时错误，请重试",
            retryable = true,
            primaryAction = CampusStateAction("重试", onClick = {}),
            secondaryAction = CampusStateAction("返回", onClick = {})
        ),
        "error_terminal" to CampusViewState.Error(
            title = "机会数据包签名校验失败",
            description = "嵌入式机会包完整性未通过验证，目录已停用",
            retryable = false,
            errorCode = "OPPORTUNITY_PACK_INVALID",
            secondaryAction = CampusStateAction("返回", onClick = {})
        ),
        "needs_permission" to CampusViewState.NeedsPermission(
            title = "需要通知权限以提醒申报截止时间",
            description = "仅用于提醒你主动跟踪且公开来源给出明确截止时间的机会项目",
            permissionSummary = "未授权时仍可正常查看资格匹配与本地材料清单",
            primaryAction = CampusStateAction("前往授权", onClick = {}),
            secondaryAction = CampusStateAction("暂不开启", onClick = {})
        ),
        "needs_login" to CampusViewState.NeedsLogin(
            title = "请先登录校园账号以自动核对本地成绩",
            description = "登录后将仅在本机当前 Profile 同步成绩，用于本地推导可计算申报条件",
            primaryAction = CampusStateAction("前往登录", onClick = {}),
            secondaryAction = CampusStateAction("继续浏览机会列表", onClick = {})
        ),
        "offline" to CampusViewState.Offline(
            title = "当前处于离线状态",
            description = "正展示本机已缓存的机会数据包与资格核对记录，暂无法核查最新网页通知",
            primaryAction = CampusStateAction("重试连接", onClick = {}),
            hasCachedContent = true
        ),
        "unsupported" to CampusViewState.Unsupported(
            title = "当前学校暂未提供机会数据包",
            description = "内置机会目录按学校作用域隔离，当前学校暂不支持该功能",
            capabilityState = CapabilityState.UNSUPPORTED,
            secondaryAction = CampusStateAction("返回", onClick = {})
        )
    )
}

@Preview(showBackground = true, name = "loading")
@Composable
private fun OpportunitiesPreviewLoading() {
    OpportunitiesScreen(state = OpportunitiesPreviewFixtures.loading(), onAction = {}, onBack = {})
}

@Preview(showBackground = true, name = "error")
@Composable
private fun OpportunitiesPreviewError() {
    OpportunitiesScreen(state = OpportunitiesPreviewFixtures.error(), onAction = {}, onBack = {})
}

@Preview(showBackground = true, name = "empty-filter")
@Composable
private fun OpportunitiesPreviewEmptyFilter() {
    OpportunitiesScreen(state = OpportunitiesPreviewFixtures.emptyFilter(), onAction = {}, onBack = {})
}

@Preview(showBackground = true, name = "needs-verification")
@Composable
private fun OpportunitiesPreviewNeedsVerification() {
    OpportunitiesScreen(state = OpportunitiesPreviewFixtures.needsVerification(), onAction = {}, onBack = {})
}

@Preview(showBackground = true, name = "computed-evidence-still-needs-verification")
@Composable
private fun OpportunitiesPreviewComputedEvidence() {
    OpportunitiesScreen(state = OpportunitiesPreviewFixtures.computedButStillNeedsVerification(), onAction = {}, onBack = {})
}

@Preview(showBackground = true, name = "tracked-progress-expired-material")
@Composable
private fun OpportunitiesPreviewTrackedProgress() {
    OpportunitiesScreen(state = OpportunitiesPreviewFixtures.trackedProgressExpiredMaterial(), onAction = {}, onBack = {})
}

@Preview(showBackground = true, name = "换版后查看旧版个人记录")
@Composable
private fun OpportunitiesPreviewReadOnlyHistory() {
    OpportunitiesScreen(state = OpportunitiesPreviewFixtures.readOnlyHistory(), onAction = {}, onBack = {})
}

@Preview(showBackground = true, name = "user-attestation-still-needs-verification")
@Composable
private fun OpportunitiesPreviewUserAttestation() {
    OpportunitiesScreen(state = OpportunitiesPreviewFixtures.userAttestationStillNeedsVerification(), onAction = {}, onBack = {})
}

@Preview(showBackground = true, name = "review-due")
@Composable
private fun OpportunitiesPreviewReviewDue() {
    OpportunitiesScreen(state = OpportunitiesPreviewFixtures.reviewDue(), onAction = {}, onBack = {})
}

@Preview(showBackground = true, name = "submitted-deadline")
@Composable
private fun OpportunitiesPreviewSubmittedDeadline() {
    OpportunitiesScreen(state = OpportunitiesPreviewFixtures.submittedDeadline(), onAction = {}, onBack = {})
}

@Preview(showBackground = true, name = "manual-override")
@Composable
private fun OpportunitiesPreviewManualOverride() {
    OpportunitiesScreen(state = OpportunitiesPreviewFixtures.manualOverride(), onAction = {}, onBack = {})
}

@Preview(showBackground = true, name = "override-dialog")
@Composable
private fun OpportunitiesPreviewOverrideDialog() {
    OpportunitiesScreen(state = OpportunitiesPreviewFixtures.overrideDialog(), onAction = {}, onBack = {})
}

@Preview(showBackground = true, name = "stage-n-computed-dark")
@Composable
private fun OpportunitiesStageNComputedDarkPreview() {
    CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
        OpportunitiesScreen(
            state = OpportunitiesPreviewFixtures.computedButStillNeedsVerification(),
            onAction = {},
            onBack = {}
        )
    }
}

@Preview(showBackground = true, fontScale = 2f, name = "stage-n-computed-font200")
@Composable
private fun OpportunitiesStageNComputedFont200Preview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
        OpportunitiesScreen(
            state = OpportunitiesPreviewFixtures.computedButStillNeedsVerification(),
            onAction = {},
            onBack = {}
        )
    }
}

@Preview(showBackground = true, name = "stage-n-liquid-glass-dark")
@Composable
private fun OpportunitiesStageNLiquidGlassDarkPreview() {
    CampusPreviewHarness(
        darkTheme = true,
        reduceMotion = true,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    ) {
        OpportunitiesScreen(
            state = OpportunitiesPreviewFixtures.computedButStillNeedsVerification(),
            onAction = {},
            onBack = {}
        )
    }
}

@Preview(showBackground = true, name = "stage-n-state-offline")
@Composable
private fun OpportunitiesStageNOfflinePreview() {
    CampusPreviewHarness(reduceMotion = true) {
        OpportunitiesScreen(
            state = OpportunitiesPreviewFixtures.computedButStillNeedsVerification(),
            onAction = {},
            onBack = {},
            stateOverride = OpportunitiesPreviewFixtures.stageNViewStates.getValue("offline")
        )
    }
}

@Preview(showBackground = true, name = "stage-n-state-unsupported")
@Composable
private fun OpportunitiesStageNUnsupportedPreview() {
    CampusPreviewHarness(reduceMotion = true) {
        OpportunitiesScreen(
            state = OpportunitiesPreviewFixtures.computedButStillNeedsVerification(),
            onAction = {},
            onBack = {},
            stateOverride = OpportunitiesPreviewFixtures.stageNViewStates.getValue("unsupported")
        )
    }
}

@Preview(showBackground = true, name = "stage-n-state-needs-login")
@Composable
private fun OpportunitiesStageNNeedsLoginPreview() {
    CampusPreviewHarness(reduceMotion = true) {
        OpportunitiesScreen(
            state = OpportunitiesPreviewFixtures.computedButStillNeedsVerification(),
            onAction = {},
            onBack = {},
            stateOverride = OpportunitiesPreviewFixtures.stageNViewStates.getValue("needs_login")
        )
    }
}

@Preview(showBackground = true, name = "个人目标倒排")
@Composable
private fun OpportunitiesPlanningPreview() {
    OpportunitiesScreen(OpportunitiesPreviewFixtures.planning(), {}, {})
}

@Preview(showBackground = true, name = "链接纠错")
@Composable
private fun OpportunitiesLinkFailurePreview() {
    OpportunitiesScreen(OpportunitiesPreviewFixtures.linkFailure(), {}, {})
}

@Preview(showBackground = true, name = "旧申请清单")
@Composable
private fun OpportunitiesHistoryPreview() {
    OpportunitiesScreen(OpportunitiesPreviewFixtures.unavailableCatalog(), {}, {})
}
