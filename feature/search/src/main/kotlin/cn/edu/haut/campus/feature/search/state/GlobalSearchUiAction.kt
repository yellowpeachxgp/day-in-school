package cn.edu.haut.campus.feature.search.state

sealed interface GlobalSearchUiAction {
    data object BackClicked : GlobalSearchUiAction
    data object RetryClicked : GlobalSearchUiAction
    data class QueryChanged(val value: String) : GlobalSearchUiAction
    data object SearchSubmitted : GlobalSearchUiAction
    data class TypeFilterSelected(val filter: SearchTypeFilter) : GlobalSearchUiAction
    data class TermInputChanged(val value: String) : GlobalSearchUiAction
    data class TimeFilterSelected(val filter: SearchTimeFilter) : GlobalSearchUiAction
    data object LoadMoreClicked : GlobalSearchUiAction
    data class ResultHistoryClicked(val hit: GlobalSearchHitUi) : GlobalSearchUiAction
    data class ResultLocateClicked(val hit: GlobalSearchHitUi) : GlobalSearchUiAction
    data object HistoryDismissed : GlobalSearchUiAction
    data class RevertRequested(val changeId: Long) : GlobalSearchUiAction
    data object RevertCancelled : GlobalSearchUiAction
    data object RevertConfirmed : GlobalSearchUiAction
}
