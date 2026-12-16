package cn.edu.haut.campus.core.campusservices

import org.json.JSONArray
import org.json.JSONObject

internal fun JSONObject.putParcelSnapshotChanges(localParcels: List<CloudSyncedParcelDto>) {
    val parcelUpserts = JSONArray()
    val parcelStatusUpdates = JSONArray()
    for (p in localParcels) {
        val cleanTracking = p.trackingNumber.cleanNullLiteral()
        // 无运单号的本机记录不能充当真实运单，也不随取件状态上传。
        if (cleanTracking.isBlank() || ParcelHubEngine.isLocalNumber(cleanTracking)) continue
        parcelUpserts.put(
            JSONObject()
                .put("tracking_number", cleanTracking)
                .put("carrier_code", p.carrierCode.cleanNullLiteral("cainiao"))
                .put("carrier_name", p.carrierName.cleanNullLiteral("校园快递"))
                .put("status", p.status.cleanNullLiteral("IN_TRANSIT"))
                .put("pickup_code", p.pickupCode.cleanNullLiteral(""))
                .put("station_name", p.stationName?.takeUnless { it == ParcelHubEngine.UNKNOWN_STATION }.cleanNullLiteral(""))
                .put("item_title", p.itemTitle.cleanNullLiteral(""))
                .put("raw_notification_text", p.rawNotificationText?.takeUnless { it == ParcelHubEngine.LEGACY_ESTIMATE }.cleanNullLiteral(""))
        )
        if (p.status == "PICKED_UP") {
            parcelStatusUpdates.put(
                JSONObject()
                    .put("tracking_number", cleanTracking)
                    .put("status", "PICKED_UP")
            )
        }
    }
    put("parcel_upserts", parcelUpserts)
    put("parcel_status_updates", parcelStatusUpdates)
}
