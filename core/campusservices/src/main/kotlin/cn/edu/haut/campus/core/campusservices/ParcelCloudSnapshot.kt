package cn.edu.haut.campus.core.campusservices

import org.json.JSONArray

/** 无效记录会使快递快照不完整，调用方须核对原始条数。 */
internal fun parseCloudParcels(parcelsArr: JSONArray): List<CloudSyncedParcelDto> = buildList {
    for (i in 0 until parcelsArr.length()) {
        val p = parcelsArr.optJSONObject(i) ?: continue
        val tn = p.optCleanString("tracking_number")
        if (tn.isBlank()) continue
        val rawStatus = p.optCleanString("status")
        val status = ParcelLifecycleStatus.entries.firstOrNull { it.wireName.equals(rawStatus, ignoreCase = true) }
            ?: continue
        add(
            CloudSyncedParcelDto(
                id = p.optCleanString("id"),
                trackingNumber = tn,
                carrierCode = p.optCleanString("carrier_code", "cainiao"),
                carrierName = p.optCleanString("carrier_name", "校园快递"),
                status = status.wireName,
                pickupCode = p.optNullableCleanString("pickup_code"),
                stationName = p.optNullableCleanString("station_name"),
                itemTitle = p.optNullableCleanString("item_title"),
                rawNotificationText = p.optNullableCleanString("raw_notification_text")
            )
        )
    }
}
