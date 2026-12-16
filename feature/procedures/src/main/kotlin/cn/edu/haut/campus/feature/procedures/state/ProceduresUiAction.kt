package cn.edu.haut.campus.feature.procedures.state

/** 办事流程导航用户意图；所有写操作都必须显式触发。 */
sealed interface ProceduresUiAction {
    data class QueryChanged(val value: String) : ProceduresUiAction
    data object TrackedOnlyToggled : ProceduresUiAction
    data object BranchOnlyToggled : ProceduresUiAction
    data object RefreshFreshness : ProceduresUiAction
    data class SelectItem(val itemId: String?) : ProceduresUiAction
    data class Start(val itemId: String) : ProceduresUiAction
    data class Answer(val itemId: String, val questionId: String, val value: String) : ProceduresUiAction
    data class ClearAnswerFrom(val itemId: String, val questionId: String) : ProceduresUiAction
    data class CompleteCurrentStep(val itemId: String, val stepId: String) : ProceduresUiAction
    data class SetMaterialCompleted(val itemId: String, val materialIndex: Int, val completed: Boolean) : ProceduresUiAction
    data class SetMaterialNote(val itemId: String, val materialIndex: Int, val note: String?) : ProceduresUiAction
    data class RequestRestart(val itemId: String) : ProceduresUiAction
    data object CancelRestart : ProceduresUiAction
    data object ConfirmRestart : ProceduresUiAction

    data class OpenSchedule(val itemId: String, val stepId: String) : ProceduresUiAction
    data class ScheduleDateTimeChanged(val value: String) : ProceduresUiAction
    data class ScheduleDurationChanged(val value: String) : ProceduresUiAction
    data object SubmitSchedule : ProceduresUiAction
    data object CloseSchedule : ProceduresUiAction
    data class UnscheduleStep(val itemId: String, val stepId: String) : ProceduresUiAction

    data class OpenMap(val placeRef: String) : ProceduresUiAction
    data class OpenSource(val itemId: String, val url: String) : ProceduresUiAction
    data class CopySource(val itemId: String, val url: String) : ProceduresUiAction
    data class CopyResult(val copied: Boolean) : ProceduresUiAction
    data class LinkOpenFailed(val url: String, val sourceItemId: String?) : ProceduresUiAction
    data object DismissLinkFailure : ProceduresUiAction
    data object FeedbackOnLinkFailure : ProceduresUiAction

    data class OpenFeedback(val itemId: String) : ProceduresUiAction
    data class FeedbackKindSelected(val kind: ProcedureFeedbackKind) : ProceduresUiAction
    data class FeedbackNoteChanged(val value: String) : ProceduresUiAction
    data object GenerateFeedback : ProceduresUiAction
    data object CopyFeedback : ProceduresUiAction
    data object OpenContributionGuide : ProceduresUiAction
    data object CloseFeedback : ProceduresUiAction

    data object DismissNotice : ProceduresUiAction
}
