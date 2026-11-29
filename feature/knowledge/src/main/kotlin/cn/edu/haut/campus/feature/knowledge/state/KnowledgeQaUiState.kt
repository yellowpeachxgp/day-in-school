package cn.edu.haut.campus.feature.knowledge.state

import androidx.compose.runtime.Immutable

/** 阶段 S 统一 11 态矩阵；课程问答把 BYOK 配置状态独立展示，不把它伪装成学校/权限状态。 */
enum class KnowledgeQaStatus {
    LOADING,
    EMPTY,
    CONTENT,
    PARTIAL,
    STALE,
    ERROR_RETRYABLE,
    ERROR_TERMINAL,
    NEEDS_PERMISSION,
    NEEDS_LOGIN,
    OFFLINE,
    UNSUPPORTED
}

@Immutable
data class KnowledgeQaCourseUi(
    val id: String,
    val name: String,
    val teachingWeekLabel: String
)

@Immutable
data class KnowledgeQaEvidenceUi(
    val id: String,
    val materialId: String,
    val title: String,
    val courseName: String,
    val locationLabel: String,
    val excerpt: String,
    val needsConfirmation: Boolean
)

@Immutable
data class KnowledgeQaPreviewMessageUi(
    val roleLabel: String,
    val text: String
)

@Immutable
data class KnowledgeQaPreviewUi(
    val id: Long,
    val endpointHost: String,
    val model: String,
    val textChars: Int,
    val redactionSummary: String?,
    val messages: List<KnowledgeQaPreviewMessageUi>
)

@Immutable
data class KnowledgeQaSegmentUi(
    val text: String,
    val kindLabel: String,
    val isModelSupplement: Boolean,
    val citationIds: List<String>
)

@Immutable
data class KnowledgeQaAnswerUi(
    val segments: List<KnowledgeQaSegmentUi>,
    val evidence: List<KnowledgeQaEvidenceUi>,
    val insufficientEvidence: Boolean,
    val parseDegraded: Boolean,
    val modelLabel: String
)

/** 课程问答不可变渲染快照；preview.messages 是用户发送前必须能看到的完整出站文本（本地脱敏后）。 */
@Immutable
data class KnowledgeQaUiState(
    val status: KnowledgeQaStatus,
    val question: String,
    val courses: List<KnowledgeQaCourseUi> = emptyList(),
    val selectedCourseId: String? = null,
    val byokConfigured: Boolean = false,
    val byokEnabled: Boolean = false,
    val endpointHost: String? = null,
    val preparing: Boolean = false,
    val sending: Boolean = false,
    val importing: Boolean = false,
    val preview: KnowledgeQaPreviewUi? = null,
    val previewEvidence: List<KnowledgeQaEvidenceUi> = emptyList(),
    val answer: KnowledgeQaAnswerUi? = null,
    val errorMessage: String? = null,
    val notice: String? = null
) {
    val canPrepare: Boolean
        get() = question.isNotBlank() && byokConfigured && byokEnabled && canImport

    val canImport: Boolean
        get() = !importing && !preparing && !sending && preview == null
}
