package cn.edu.haut.campus.core.campusservices

/** 同步请求与回读共用的快递、预约和账单记录。 */
data class CloudSyncedParcelDto(
    val id: String,
    val trackingNumber: String,
    val carrierCode: String,
    val carrierName: String,
    val status: String,
    val pickupCode: String?,
    val stationName: String?,
    val itemTitle: String?,
    val rawNotificationText: String?
)

data class CloudSyncedReservationJobDto(
    val jobId: String,
    val planId: String,
    val areaCode: String,
    val areaName: String,
    val candidateSeats: List<String>,
    val slotWindow: String,
    val targetLocalDate: String,
    val targetLocalTime: String,
    val state: String,
    val externalBookingId: String?,
    val evidenceSha256: String?,
    val bookedSeatAlias: String? = null,
    val bookedRegionAlias: String? = null,
    val repeatDays: Int = 1,
    val remainingDays: Int = 1,
    val endLocalDate: String = targetLocalDate,
    val userIntentState: String = "ACTIVE",
    val externalExecutionState: String = "NOT_DISPATCHED",
    val schoolCancellationState: String = "NOT_REQUESTED",
    val displayStatus: String = state,
    val statusLabel: String = "",
    val billingState: String = "NOT_BILLED",
    val schoolBindingId: String? = null,
    val studentNo: String? = null
)

data class CloudSyncedOrderDto(
    val orderId: String,
    val jobId: String,
    val pricePeach: Double,
    val paymentState: String,
    val paidAtIso: String?,
    val createdAtIso: String
)

data class CloudUnsyncedPlanUpsertDto(
    val planId: String,
    val targetLocalDate: String,
    val targetLocalTime: String,
    val areaName: String,
    val candidateSeats: List<String>,
    val repeatDays: Int = 1,
    val remainingDays: Int = 1,
    val allowAlternativeSeat: Boolean = true,
    val studentNo: String? = null,
    val boundBindingId: String? = null,
    val boundConsentId: String? = null,
    val createdAuthVersion: Int = 0
)
