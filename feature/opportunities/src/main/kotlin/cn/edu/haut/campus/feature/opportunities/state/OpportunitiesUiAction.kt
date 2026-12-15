package cn.edu.haut.campus.feature.opportunities.state

import cn.edu.haut.campus.core.guide.EligibilityState
import cn.edu.haut.campus.core.guide.OpportunityApplicationStatus
import cn.edu.haut.campus.core.guide.RequirementSatisfaction
import cn.edu.haut.campus.core.packages.datapack.OpportunityCategory

sealed interface OpportunitiesUiAction {
    data class QueryChanged(val value: String) : OpportunitiesUiAction
    data class AudienceChanged(val phrase: String?) : OpportunitiesUiAction
    data class CategoryFilterChanged(val category: OpportunityCategory?) : OpportunitiesUiAction
    data object TrackedOnlyToggled : OpportunitiesUiAction
    data class SelectItem(val itemId: String?) : OpportunitiesUiAction
    data class Track(val itemId: String) : OpportunitiesUiAction
    data class SetMaterialCompleted(val itemId: String, val materialIndex: Int, val completed: Boolean) : OpportunitiesUiAction
    data class RecordUserFact(val itemId: String, val requirementId: String, val satisfaction: RequirementSatisfaction?) : OpportunitiesUiAction
    data class OpenOverride(val itemId: String) : OpportunitiesUiAction
    data class OverrideStateChanged(val state: EligibilityState) : OpportunitiesUiAction
    data class OverrideReasonChanged(val reason: String) : OpportunitiesUiAction
    data object SubmitOverride : OpportunitiesUiAction
    data class ClearOverride(val itemId: String) : OpportunitiesUiAction
    data object CloseOverride : OpportunitiesUiAction
    data class SetApplicationStatus(val itemId: String, val status: OpportunityApplicationStatus) : OpportunitiesUiAction
    data class Edit(val draft: OpportunityEditor?) : OpportunitiesUiAction
    data object SaveEditor : OpportunitiesUiAction
    data class ToggleTask(val item: OpportunityItemUi, val taskId: String) : OpportunitiesUiAction
    data class Link(val itemId: String, val url: String, val operation: LinkOperation) : OpportunitiesUiAction
    data class LinkOpenFailed(val itemId: String, val url: String) : OpportunitiesUiAction
    data object CloseLinkFeedback : OpportunitiesUiAction
    data object CopyLinkFeedback : OpportunitiesUiAction
    data object OpenContributionGuide : OpportunitiesUiAction
    data class CopyResult(val copied: Boolean) : OpportunitiesUiAction
    data object DismissNotice : OpportunitiesUiAction
}

enum class LinkOperation { OPEN, COPY, REPORT }

sealed interface OpportunityLinkEffect {
    data class Open(val itemId: String, val url: String) : OpportunityLinkEffect
    data class Copy(val label: String, val text: String) : OpportunityLinkEffect
}
