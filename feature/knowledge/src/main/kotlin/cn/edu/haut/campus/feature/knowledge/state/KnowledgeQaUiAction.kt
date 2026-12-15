package cn.edu.haut.campus.feature.knowledge.state

/** 课程问答用户意图；UI 不接触 Repository、AiProvider、Key 或网络类型。 */
sealed interface KnowledgeQaUiAction {
    data class QuestionChanged(val value: String) : KnowledgeQaUiAction
    data class CourseSelected(val courseId: String?, val termId: String? = null) : KnowledgeQaUiAction
    data object PreparePreviewClicked : KnowledgeQaUiAction
    data class CancelPreviewClicked(val previewId: Long) : KnowledgeQaUiAction
    data class SendWithConsentClicked(val previewId: Long) : KnowledgeQaUiAction
    data object RetryClicked : KnowledgeQaUiAction
    data object ImportClicked : KnowledgeQaUiAction
    data class OpenExtractionReview(val materialId: String) : KnowledgeQaUiAction
    data class ShowReviewPage(val reviewId: Long, val position: Int) : KnowledgeQaUiAction
    data class AcknowledgeReviewPage(val reviewId: Long, val position: Int) : KnowledgeQaUiAction
    data class CloseExtractionReview(val reviewId: Long) : KnowledgeQaUiAction
    data class ConfirmExtraction(val reviewId: Long) : KnowledgeQaUiAction
    data object LoginRequested : KnowledgeQaUiAction
}
