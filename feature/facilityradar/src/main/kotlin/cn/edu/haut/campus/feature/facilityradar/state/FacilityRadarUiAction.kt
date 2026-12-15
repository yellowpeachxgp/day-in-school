package cn.edu.haut.campus.feature.facilityradar.state

/** 设施雷达用户意图；上报、纠错、订阅、举报、收藏与计时全部必须显式触发。 */
sealed interface FacilityRadarUiAction {
    data object BackClicked : FacilityRadarUiAction
    data object RetryClicked : FacilityRadarUiAction
    data object LoginRequested : FacilityRadarUiAction
    data object PermissionRequested : FacilityRadarUiAction
    data class ViewModeSelected(val mode: FacilityRadarViewMode) : FacilityRadarUiAction
    data class CampusSelected(val id: String?) : FacilityRadarUiAction
    data object VerifiedOnlyToggled : FacilityRadarUiAction
    data object FavoritesOnlyToggled : FacilityRadarUiAction
    data object ShowMore : FacilityRadarUiAction
    data class IndoorRoomChanged(val room: String) : FacilityRadarUiAction
    data object PlanIndoor : FacilityRadarUiAction
    data class QueryChanged(val value: String) : FacilityRadarUiAction
    data class TypeFilterSelected(val typeKey: String?) : FacilityRadarUiAction
    data class CapabilityFilterSelected(val capability: String?) : FacilityRadarUiAction
    data class FacilitySelected(val placeRef: String) : FacilityRadarUiAction
    data class FavoriteToggled(val placeRef: String) : FacilityRadarUiAction
    data class ReportMetricSelected(val metric: String) : FacilityRadarUiAction
    data class ReportStateSelected(val state: String) : FacilityRadarUiAction
    data class ReportNoteChanged(val value: String) : FacilityRadarUiAction
    data object SubmitReportClicked : FacilityRadarUiAction
    data class CorrectionStarted(val reportId: String) : FacilityRadarUiAction
    data object CorrectionCleared : FacilityRadarUiAction
    data object SubscribeClicked : FacilityRadarUiAction
    data class CancelMissingSubscription(val subscriptionId: String) : FacilityRadarUiAction
    data object UnsubscribeClicked : FacilityRadarUiAction
    data class FlagReportClicked(val reportId: String) : FacilityRadarUiAction
    data object StartTimerClicked : FacilityRadarUiAction
    data class EditTimerClicked(val timerId: String) : FacilityRadarUiAction
    data class TimerMinutesChanged(val value: String) : FacilityRadarUiAction
    data object SaveTimerClicked : FacilityRadarUiAction
    data object DismissTimerEditor : FacilityRadarUiAction
    data object TimerNotificationSettings : FacilityRadarUiAction
    data object TimersResumed : FacilityRadarUiAction
    data class TimerCompleted(val timerId: String) : FacilityRadarUiAction
    data class TimerCancelled(val timerId: String) : FacilityRadarUiAction
}
