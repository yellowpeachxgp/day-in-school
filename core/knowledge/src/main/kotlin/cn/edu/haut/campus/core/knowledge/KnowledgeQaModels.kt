package cn.edu.haut.campus.core.knowledge

import cn.edu.haut.campus.core.ai.AiError
import cn.edu.haut.campus.core.ai.AiRequest
import cn.edu.haut.campus.core.ai.AiUsage
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.textextract.ExtractionConfirmationState
import java.time.Instant

/** 一次课程资料问答的本地输入。问答绝不自动发送：先 prepare/preview，再凭单次 consent 调 answer。 */
data class KnowledgeQaRequest(
    val scope: SchoolAccountScope,
    val question: String,
    val courseId: String? = null,
    val teachingWeek: Int? = null,
    val maxEvidence: Int = 6
) {
    init {
        require(question.isNotBlank() && question.length <= 2_000) { "问答问题为空或过长" }
        require(question.none { it.isISOControl() && it != '\n' && it != '\t' }) { "问答问题包含控制字符" }
        require(courseId == null || courseId.isNotBlank()) { "courseId 不能为空白" }
        require(teachingWeek == null || teachingWeek in 1..60) { "教学周必须在 1..60" }
        require(maxEvidence in 1..MAX_EVIDENCE) { "问答证据数量超出范围" }
    }

    companion object {
        const val MAX_EVIDENCE = 8
    }
}

/** 发送给模型的本地资料证据。pageIndex/lineIndex 保持零基；UI 展示时再转为一基页码/行号。 */
data class KnowledgeQaEvidence(
    val id: String,
    val materialId: String,
    val materialTitle: String,
    val course: CourseAssociation,
    val kind: CourseMaterialKind,
    val pageIndex: Int,
    val lineIndex: Int?,
    val excerpt: String,
    val bounds: KnowledgeTextBounds?,
    val coordinateSpace: KnowledgeCoordinateSpace?,
    val confirmationState: ExtractionConfirmationState?,
    val retrievalTerms: List<String>
) {
    init {
        require(id.matches(Regex("E[1-9][0-9]*"))) { "问答证据 ID 非法" }
        requireStableKnowledgeId(materialId, "material id")
        require(materialTitle.isNotBlank() && materialTitle.length <= 256) { "问答证据资料标题非法" }
        require(pageIndex >= 0) { "问答证据页索引不能为负" }
        require(lineIndex == null || lineIndex >= 0) { "问答证据行索引不能为负" }
        require(excerpt.isNotBlank() && excerpt.length <= MAX_EXCERPT_CHARS) { "问答证据摘录为空或过长" }
        require(retrievalTerms.isNotEmpty() && retrievalTerms.all { it.isNotBlank() && it.length <= 64 }) {
            "问答证据检索词非法"
        }
    }

    val extractionNeedsConfirmation: Boolean
        get() = confirmationState == ExtractionConfirmationState.UNCONFIRMED

    companion object {
        const val MAX_EXCERPT_CHARS = 1_600
    }
}

/** prepare 的不可变快照。之后预览/发送必须继续使用同一个 aiRequest，才能保证同意指纹与出站内容一致。 */
data class KnowledgeQaPreparation(
    val scope: SchoolAccountScope,
    val question: String,
    val courseId: String?,
    val teachingWeek: Int?,
    val evidence: List<KnowledgeQaEvidence>,
    val retrievalTerms: List<String>,
    val aiRequest: AiRequest,
    val createdAt: Instant
) {
    init {
        require(question.isNotBlank()) { "问答准备缺少问题" }
        require(evidence.map { it.id }.distinct().size == evidence.size) { "问答证据 ID 重复" }
        require(aiRequest.purpose == cn.edu.haut.campus.core.ai.AiPurpose.KNOWLEDGE_QA) { "问答 AI purpose 非法" }
    }

    val hasConfirmedEvidence: Boolean
        get() = evidence.any { it.confirmationState == ExtractionConfirmationState.USER_CONFIRMED }
}

enum class KnowledgeQaSegmentKind {
    /** 至少携带一个通过本地证据表验证的出处 ID。 */
    MATERIAL_BACKED,

    /** 无有效出处、出处被丢弃或模型输出不可解析；UI 必须明确标为模型补充。 */
    MODEL_SUPPLEMENT
}

data class KnowledgeQaAnswerSegment(
    val text: String,
    val kind: KnowledgeQaSegmentKind,
    val citationIds: List<String>
) {
    init {
        require(text.isNotBlank() && text.length <= 4_000) { "问答答案句为空或过长" }
        require(citationIds.distinct().size == citationIds.size) { "问答答案出处重复" }
        require(citationIds.all { it.matches(Regex("E[1-9][0-9]*")) }) { "问答答案出处 ID 非法" }
        when (kind) {
            KnowledgeQaSegmentKind.MATERIAL_BACKED -> require(citationIds.isNotEmpty()) { "资料依据句必须至少一个出处" }
            KnowledgeQaSegmentKind.MODEL_SUPPLEMENT -> require(citationIds.isEmpty()) { "模型补充不得携带出处" }
        }
    }
}

data class KnowledgeQaAnswer(
    val question: String,
    val segments: List<KnowledgeQaAnswerSegment>,
    val evidence: List<KnowledgeQaEvidence>,
    val insufficientEvidence: Boolean,
    val model: String,
    val finishReason: String?,
    val usage: AiUsage?,
    /** true 表示模型未遵守结构化输出或编造了 evidence id，客户端已降级为保守标注。 */
    val parseDegraded: Boolean,
    val invalidCitationCount: Int
) {
    init {
        require(question.isNotBlank()) { "问答答案缺少问题" }
        require(segments.isNotEmpty()) { "问答答案至少需要一个片段" }
        require(invalidCitationCount >= 0) { "无效出处计数不能为负" }
        val validIds = evidence.map { it.id }.toSet()
        require(segments.flatMap { it.citationIds }.all { it in validIds }) { "问答答案仍包含未验证出处" }
    }
}

sealed interface KnowledgeQaResult {
    data class Success(val answer: KnowledgeQaAnswer) : KnowledgeQaResult

    data class Failure(
        val error: AiError,
        val retryable: Boolean,
        val detail: String? = null
    ) : KnowledgeQaResult
}
