package cn.edu.haut.campus.feature.procedures.state

import cn.edu.haut.campus.core.guide.GuideRunStatus
import cn.edu.haut.campus.core.guide.GuideStepStatus
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.packages.datapack.DataPackContactKind
import cn.edu.haut.campus.core.packages.datapack.DataPackFreshness
import cn.edu.haut.campus.core.packages.datapack.DataPackSource
import java.time.Instant
import java.time.ZoneId

enum class ProceduresStatus {
    LOADING,
    READY,
    ERROR,
    UNSUPPORTED
}

enum class MapPrecision { CAMPUS, BUILDING, UNKNOWN }

data class ProcedureMapTargetUi(
    val placeRef: String,
    val label: String,
    val destinationRef: String?,
    val precision: MapPrecision = MapPrecision.UNKNOWN
)

data class ProcedureContactUi(
    val kind: DataPackContactKind,
    val value: String,
    val label: String?
)

data class ProcedureMaterialUi(
    val index: Int,
    val name: String,
    val required: Boolean,
    val validDays: Int?,
    val sourceNote: String?,
    val completedAt: Instant?,
    val userNote: String?,
    val awaitingBranch: Boolean = false
) {
    val completed: Boolean get() = completedAt != null
}

data class ProcedureStepUi(
    val id: String,
    val title: String,
    val instruction: String,
    val placeRef: String?,
    val mapTarget: ProcedureMapTargetUi?,
    val estimatedMinutes: Int?,
    val status: GuideStepStatus,
    val current: Boolean,
    val scheduledStartAt: Instant?,
    val scheduledDurationMinutes: Int?
)

data class ProcedureQuestionOptionUi(
    val value: String,
    val label: String
)

data class ProcedureQuestionUi(
    val id: String,
    val question: String,
    val options: List<ProcedureQuestionOptionUi>,
    val answeredValue: String?,
    val actionable: Boolean
)

data class ProcedureItemUi(
    val id: String,
    val title: String,
    val summary: String?,
    val officeHours: String?,
    val contacts: List<ProcedureContactUi>,
    val verificationLevel: VerificationLevel,
    val freshness: DataPackFreshness,
    val verifiedAt: String,
    val reviewBy: String,
    val sources: List<DataPackSource>,
    val packVersion: String,
    val artifactSha256Short: String,
    val tracked: Boolean,
    val definitionChanged: Boolean,
    val runStatus: GuideRunStatus?,
    val completedCount: Int,
    val resolvedStepCount: Int,
    val pathComplete: Boolean,
    val hasConditionalBranch: Boolean,
    val materials: List<ProcedureMaterialUi>,
    val steps: List<ProcedureStepUi>,
    val questions: List<ProcedureQuestionUi>,
    val currentStepId: String?,
    val itemMapTarget: ProcedureMapTargetUi?,
    val zone: ZoneId = HAUT_ZONE_ID,
    /** 目录搜索索引来自完整已验签 item 定义；不受当前未答分支导致的个人路径截断影响。 */
    val searchKeywords: List<String> = emptyList()
) {
    val requiredMaterialCount: Int get() = materials.count { it.required }
    val completedRequiredMaterialCount: Int get() = materials.count { it.required && it.completed }

    val progressLabel: String
        get() = when {
            definitionChanged -> "流程定义已变化，旧进度冻结"
            !tracked -> "未加入个人清单"
            runStatus == GuideRunStatus.COMPLETED -> "已完成步骤 " + completedCount + "/" + resolvedStepCount
            else -> "步骤 " + completedCount + "/" + resolvedStepCount + " · 必需材料 " + completedRequiredMaterialCount + "/" + requiredMaterialCount
        }
}

data class ProcedureScheduleDraft(
    val itemId: String,
    val stepId: String,
    val stepTitle: String,
    val dateTimeInput: String = "",
    val durationInput: String = "",
    val errorMessage: String? = null
)

data class ProcedureLinkOpenFailure(val url: String, val sourceItemId: String?)

enum class ProcedureFeedbackKind(val wireId: String, val label: String) {
    OFFICE_MOVED("office_moved", "窗口/地点搬迁"),
    MATERIAL_CHANGED("material_changed", "材料要求变化"),
    CONTACT_INVALID("contact_invalid", "联系电话或入口失效"),
    SOURCE_UNAVAILABLE("source_unavailable", "来源链接失效"),
    OTHER("other", "其他数据问题")
}

data class ProcedureFeedbackDraft(
    val itemId: String,
    val itemTitle: String,
    val kind: ProcedureFeedbackKind = ProcedureFeedbackKind.OFFICE_MOVED,
    val note: String = "",
    val generatedText: String? = null
)

data class ProceduresUiState(
    val history: List<String> = emptyList(),
    val status: ProceduresStatus = ProceduresStatus.LOADING,
    val errorMessage: String? = null,
    val query: String = "",
    val trackedOnly: Boolean = false,
    val branchOnly: Boolean = false,
    val totalCount: Int = 0,
    val items: List<ProcedureItemUi> = emptyList(),
    val selectedItemId: String? = null,
    val notice: String? = null,
    val busyItemId: String? = null,
    val scheduleDraft: ProcedureScheduleDraft? = null,
    val feedbackDraft: ProcedureFeedbackDraft? = null,
    val linkOpenFailure: ProcedureLinkOpenFailure? = null,
    val restartRevision: Long? = null,
    val restartConfirmItemId: String? = null,
    val outdatedProgressCount: Int = 0
)

/** 合并当前筛选内已排期的个人步骤。缺失地点只保留时间，不退回校区中心。 */
data class ProcedureVisit(val item: ProcedureItemUi, val step: ProcedureStepUi, val at: Instant)

fun ProceduresUiState.itinerary(): List<ProcedureVisit> = items
    .filter { it.tracked && !it.definitionChanged }
    .flatMap { item ->
        item.steps.mapNotNull { step ->
            if (step.status == GuideStepStatus.COMPLETED) null
            else step.scheduledStartAt?.let { at -> ProcedureVisit(item, step, at) }
        }
    }
    .sortedBy { it.at }
