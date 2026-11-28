package cn.edu.haut.campus.feature.knowledge.state

/** 课程问答用户意图；UI 不接触 Repository、AiProvider、Key 或网络类型。 */
sealed interface KnowledgeQaUiAction {
    data class QuestionChanged(val value: String) : KnowledgeQaUiAction
    data class CourseSelected(val courseId: String?) : KnowledgeQaUiAction
    data object PreparePreviewClicked : KnowledgeQaUiAction
    data object CancelPreviewClicked : KnowledgeQaUiAction
    data object SendWithConsentClicked : KnowledgeQaUiAction
    data class EvidenceOpened(val evidenceId: String) : KnowledgeQaUiAction
    data object RetryClicked : KnowledgeQaUiAction
    data object PermissionRequested : KnowledgeQaUiAction
    data object LoginRequested : KnowledgeQaUiAction
}
