package cn.edu.haut.campus.feature.facilityradar.state

sealed interface FacilityRadarUiEffect {
    data object NavigateBack : FacilityRadarUiEffect
    data object NavigateToCloudLogin : FacilityRadarUiEffect
    data object OpenTimerNotificationSettings : FacilityRadarUiEffect
}
