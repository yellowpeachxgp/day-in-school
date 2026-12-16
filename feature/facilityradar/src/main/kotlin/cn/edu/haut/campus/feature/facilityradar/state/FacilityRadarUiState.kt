package cn.edu.haut.campus.feature.facilityradar.state

import androidx.compose.runtime.Immutable
import cn.edu.haut.campus.core.facility.FacilityTimerKind
import cn.edu.haut.campus.feature.facilityradar.FacilityReminderAvailability

/** 阶段 S 统一 11 态矩阵。 */
enum class FacilityRadarStatus {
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
    UNSUPPORTED,
}

enum class FacilityRadarViewMode { LIST, MAP }

@Immutable
data class FacilityMetricStatusUi(
    val metric: String,
    val metricLabel: String,
    val stateLabel: String,
    val freshnessLabel: String,
    val reportCountLabel: String,
    val expiryLabel: String,
    val divergenceLabel: String?,
    val unknownReasonLabel: String?,
    val provenanceLabel: String,
    val contested: Boolean,
    val unknown: Boolean,
)

@Immutable
data class FacilityTimerUi(
    val timerId: String,
    val label: String,
    val dueLabel: String,
    val active: Boolean,
)

@Immutable
data class FacilityTimerDraft(
    val timerId: String?,
    val placeRef: String,
    val facilityName: String,
    val kind: FacilityTimerKind,
    val minutes: String,
) {
    val duration: Int? get() = minutes.toIntOrNull()?.takeIf { it in 1..720 }
}

@Immutable
data class FacilityReportUi(
    val reportId: String,
    val stateLabel: String,
    val timeLabel: String,
    val kindLabel: String,
    val moderationLabel: String,
    val reporterLabel: String,
    val correctionLabel: String?,
    val note: String?,
    val canCorrect: Boolean,
    val canFlag: Boolean,
)

/** 宿主地图使用稳定编号定向，楼名仅作为展示与搜索提示。 */
@Immutable
data class FacilityMapTarget(
    val schoolId: String,
    val campusId: String,
    val placeRef: String,
    val buildingRef: String,
    val query: String,
)

@Immutable
data class FacilityRadarItemUi(
    val placeRef: String,
    val name: String,
    val typeLabel: String,
    val locationLabel: String,
    val capabilityLabels: List<String>,
    val openingHours: String?,
    val priceLabel: String?,
    val paymentLabel: String?,
    val instructions: String?,
    val provenanceLabel: String,
    val favorite: Boolean,
    val subscribed: Boolean,
    val statuses: List<FacilityMetricStatusUi>,
    val primaryStatusLabel: String,
    val primaryContested: Boolean,
    val primaryUnknown: Boolean,
    val cloudUnverifiable: Boolean,
    val activeTimer: FacilityTimerUi?,
    val mapX: Float?,
    val mapY: Float?,
    val mapTarget: FacilityMapTarget? = null,
)

@Immutable
data class FacilityRadarDetailUi(
    val placeRef: String,
    val subscriptionId: String?,
    val subscriptionLabel: String,
    val reports: List<FacilityReportUi> = emptyList(),
    val correctionTargetReportId: String? = null,
)

/** 设施雷达不可变渲染快照。状态永远是用户上报聚合或 UNKNOWN，绝不声称官方实时。 */
@Immutable
data class FacilityRadarUiState(
    val status: FacilityRadarStatus,
    val viewMode: FacilityRadarViewMode = FacilityRadarViewMode.LIST,
    val query: String = "",
    val selectedType: String? = null,
    val selectedCapability: String? = null,
    val availableTypes: List<Pair<String, String>> = emptyList(),
    val availableCapabilities: List<Pair<String, String>> = emptyList(),
    val entries: List<FacilityRadarItemUi> = emptyList(),
    val selectedPlaceRef: String? = null,
    val detail: FacilityRadarDetailUi? = null,
    val reportMetric: String = "OPERATION",
    val reportState: String = "WORKING",
    val reportNote: String = "",
    val timers: List<FacilityTimerUi> = emptyList(),
    val timerDraft: FacilityTimerDraft? = null,
    val reminderAvailability: FacilityReminderAvailability = FacilityReminderAvailability.READY,
    val writesEnabled: Boolean = false,
    val verifiedOnly: Boolean = false,
    val favoritesOnly: Boolean = false,
    val selectedCampus: String? = null,
    val campuses: List<Pair<String, String>> = emptyList(),
    val visibleLimit: Int = 12,
    val supportsIndoor: Boolean = false,
    val indoorRoom: String = "",
    val indoorAdvice: String? = null,
    val subscriptionFresh: Boolean = false,
    val missingSubscriptions: List<Pair<String, String>> = emptyList(),
    val working: Boolean = false,
    val errorMessage: String? = null,
    val notice: String? = null,
) {
    val selectedEntry: FacilityRadarItemUi? get() = entries.firstOrNull { it.placeRef == selectedPlaceRef }
}
