package cn.edu.haut.campus.feature.search.state

import cn.edu.haut.campus.core.model.EntityRef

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
    data object ShowDeletedHistory : GlobalSearchUiAction
    data object DismissDeletedHistory : GlobalSearchUiAction
    data class DeletedHistoryClicked(val ref: EntityRef) : GlobalSearchUiAction
    data object HistoryDismissed : GlobalSearchUiAction
    data class RevertRequested(val changeId: Long, val drawerGeneration: Long) : GlobalSearchUiAction
    data class RevertCancelled(val confirmation: RevertConfirmation) : GlobalSearchUiAction
    data class RevertConfirmed(val confirmation: RevertConfirmation) : GlobalSearchUiAction
}
