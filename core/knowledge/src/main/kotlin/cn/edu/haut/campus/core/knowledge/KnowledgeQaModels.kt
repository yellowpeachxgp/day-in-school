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
    val maxEvidence: Int = 6,
    val termId: String? = null,
    val exactTerm: Boolean = termId != null
) {
    init {
        require(question.isNotBlank() && question.length <= 2_000) { "问答问题为空或过长" }
        require(question.none { it.isISOControl() && it != '\n' && it != '\t' }) { "问答问题包含控制字符" }
        require(courseId == null || courseId.isNotBlank()) { "courseId 不能为空白" }
        require(!exactTerm || courseId != null) { "限定学期必须指定课程" }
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
    val retrievalTerms: List<String>,
    val materialRevision: Long? = null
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

    val canQuote: Boolean
        get() = confirmationState == ExtractionConfirmationState.USER_CONFIRMED && lineIndex != null

    /** 摘录和位置都来自同一条本地抽取行。返回匹配的原文，不拼接模型文字。 */
    internal fun verifiedQuote(text: String): String? {
        if (!canQuote || text.isBlank()) return null
        val start = excerpt.indexOf(text)
        return if (start >= 0) excerpt.substring(start, start + text.length) else null
    }

    companion object {
        const val MAX_EXCERPT_CHARS = 1_600
    }
}

data class KnowledgeQaCatalog(
    val courses: List<CourseAssociation>,
    val pendingExtractions: List<CourseMaterial>
)

/** 本机复核快照，确认时由 Vault 在同一事务中校验资料版本。 */
data class KnowledgeExtractionReview(
    val material: CourseMaterial,
    val pageCount: Int,
    val lines: List<KnowledgeTextLine>
) {
    init {
        require(pageCount > 0 && lines.all { it.pageIndex in 0 until pageCount })
    }
}

val CourseMaterial.isPdfOriginal: Boolean
    get() = kind == CourseMaterialKind.PDF || mimeType.equals("application/pdf", ignoreCase = true) ||
        fileName.endsWith(".pdf", ignoreCase = true)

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
        get() = evidence.any(KnowledgeQaEvidence::canQuote)
}

enum class KnowledgeQaSegmentKind {
    /** 单条已确认本地抽取行中的连续原文。 */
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
            KnowledgeQaSegmentKind.MATERIAL_BACKED -> require(citationIds.size == 1) { "资料原文必须对应单条出处" }
            KnowledgeQaSegmentKind.MODEL_SUPPLEMENT -> require(citationIds.isEmpty()) { "模型补充不得携带出处" }
        }
    }
}

data class KnowledgeQaAnswer(
    val question: String,
    val segments: List<KnowledgeQaAnswerSegment>,
    val evidence: List<KnowledgeQaEvidence>,
    val insufficientEvidence: Boolean,
    val usage: AiUsage?,
    /** true 表示未解析到结构化输出或有引用无法核实。 */
    val parseDegraded: Boolean,
    val invalidCitationCount: Int
) {
    init {
        require(question.isNotBlank()) { "问答答案缺少问题" }
        require(segments.isNotEmpty()) { "问答答案至少需要一个片段" }
        require(invalidCitationCount >= 0) { "无效出处计数不能为负" }
        val sources = evidence.associateBy { it.id }
        require(sources.size == evidence.size) { "问答答案出处 ID 重复" }
        require(segments.all { segment ->
            segment.citationIds.all { sources[it]?.verifiedQuote(segment.text) != null }
        }) { "问答答案仍包含未验证的原文引用" }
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
