package cn.edu.haut.campus.feature.opportunities.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.guide.EligibilityState
import cn.edu.haut.campus.core.guide.OpportunityApplicationStatus
import cn.edu.haut.campus.core.guide.RequirementFactSource
import cn.edu.haut.campus.core.guide.RequirementSatisfaction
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

    fun overrideDialog() = manualOverride().copy(
        overrideDraft = ManualOverrideDraft(
            itemId = "demo-scholarship",
            state = EligibilityState.ELIGIBLE,
            reason = ""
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
