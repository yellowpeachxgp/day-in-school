package cn.edu.haut.campus.feature.opportunities.state

import cn.edu.haut.campus.core.guide.EligibilityState
import cn.edu.haut.campus.core.guide.OpportunityApplicationStatus
import cn.edu.haut.campus.core.guide.OpportunityTask
import cn.edu.haut.campus.core.guide.RequirementFactSource
import cn.edu.haut.campus.core.guide.RequirementSatisfaction
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.packages.datapack.DataPackFreshness
import cn.edu.haut.campus.core.packages.datapack.DataPackSource
import cn.edu.haut.campus.core.packages.datapack.OpportunityCategory
import java.time.Instant
import java.time.ZoneId

enum class OpportunitiesStatus {
    LOADING,
    READY,
    ERROR
}

data class OpportunityRequirementUi(
    val id: String,
    val text: String,
    val computable: Boolean,
    val satisfaction: RequirementSatisfaction,
    val automaticSatisfaction: RequirementSatisfaction,
    val factSource: RequirementFactSource?,
    val factNote: String?
)

data class OpportunityMaterialUi(
    val index: Int,
    val name: String,
    val required: Boolean,
    val note: String?,
    val validDays: Int?,
    val completedAt: Instant?,
    val expiresAt: Instant?,
    val expired: Boolean,
    val effectivelyCompleted: Boolean,
    val version: String? = null,
    val reusable: List<ReusableMaterial> = emptyList()
)

data class OpportunityItemUi(
    val id: String,
    val title: String,
    val summary: String?,
    val category: OpportunityCategory,
    val organizer: String?,
    val deadlineAt: String?,
    val deadlinePassed: Boolean,
    val applicationUrl: String?,
    val verificationLevel: VerificationLevel,
    val freshness: DataPackFreshness,
    val sources: List<DataPackSource>,
    val packVersion: String,
    val artifactSha256Short: String,
    val tracked: Boolean,
    val applicationStatus: OpportunityApplicationStatus?,
    val baseEligibility: EligibilityState,
    val effectiveEligibility: EligibilityState,
    val manuallyOverridden: Boolean,
    val manualOverrideReason: String?,
    val missingRequirementIds: List<String>,
    val requirements: List<OpportunityRequirementUi>,
    val materials: List<OpportunityMaterialUi>,
    val definitionChanged: Boolean = false,
    val verifiedAt: String? = null,
    val reviewBy: String? = null,
    val zone: ZoneId = HAUT_ZONE_ID,
    val revision: Long? = null,
    val tasks: List<OpportunityTask> = emptyList(),
    val archivedRecords: List<String> = emptyList()
) {
    val requiredMaterialCount: Int get() = materials.count { it.required }
    val completedRequiredMaterialCount: Int get() = materials.count { it.required && it.effectivelyCompleted }
}

data class ManualOverrideDraft(
    val itemId: String,
    val state: EligibilityState,
    val reason: String = ""
)

data class OpportunitiesUiState(
    val history: List<String> = emptyList(),
    val status: OpportunitiesStatus = OpportunitiesStatus.LOADING,
    val errorMessage: String? = null,
    val query: String = "",
    val audience: String? = null,
    val categoryFilter: OpportunityCategory? = null,
    val trackedOnly: Boolean = false,
    val totalCount: Int = 0,
    val items: List<OpportunityItemUi> = emptyList(),
    val selectedItemId: String? = null,
    val notice: String? = null,
    val overrideDraft: ManualOverrideDraft? = null,
    val busyItemId: String? = null,
    val editor: OpportunityEditor? = null,
    val linkFeedback: OpportunityLinkFeedback? = null
)

data class OpportunityLinkFeedback(
    val itemId: String,
    val url: String,
    val draft: String,
    val openFailed: Boolean,
    val message: String? = null
)
