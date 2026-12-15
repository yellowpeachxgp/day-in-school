package cn.edu.haut.campus.core.campusservices

import org.json.JSONObject

/** 统一校验学校预约响应，区分明确的空记录、失效会话与无法核实的结果。 */
internal object LibrarySeatBookingParser {
    fun parseCurrentBookingResponse(rawJson: String): LibrarySeatBookingRecord? {
        val root = bookingResponse(rawJson)
        val data = root.optJSONObject("data") ?: root.optJSONObject("booking")
        if (data == null) {
            val keys = listOf("data", "booking").filter { root.has(it) }
            check(keys.isNotEmpty() && keys.all { root.isNull(it) }) { "当前预约响应缺失" }
            return null
        }
        // 学校空占位同时返回空编号与空状态，字段缺失或单个坏字段不能视为空预约。
        if (data.has("id") && data.isNull("id") && data.has("bookingStatus") && data.isNull("bookingStatus")) return null
        return checkNotNull(parseBookingRecordObject(data)) { "当前预约记录无法核实" }
    }

    private fun bookingResponse(rawJson: String): JSONObject {
        val root = try {
            JSONObject(rawJson.trim())
        } catch (_: org.json.JSONException) {
            throw IllegalStateException("学校预约响应无法解析")
        }
        val code = root.opt("code")?.toString()?.toIntOrNull()
        if (code == 401) throw LibrarySeatSessionExpiredException()
        check(code == 200) { "学校预约查询未成功" }
        return root
    }

    /** 当前页只展示最近记录。返回空页时，声明总数必须与空页一致。 */
    fun parseBookingListResponse(rawJson: String): List<LibrarySeatBookingRecord> {
        val root = bookingResponse(rawJson)
        val rows = checkNotNull(root.optJSONArray("rows")) { "预约列表缺失" }
        if (root.has("total")) {
            val total = checkNotNull(root.opt("total")?.toString()?.toLongOrNull()) { "预约记录总数无效" }
            check(total >= rows.length() && (total == 0L || rows.length() > 0)) { "预约列表与记录总数不符" }
        }
        return List(rows.length()) { index ->
            val item = checkNotNull(rows.optJSONObject(index)) { "预约列表行无效" }
            checkNotNull(parseBookingRecordObject(item)) { "预约记录无法核实" }
        }
    }

    private fun parseBookingRecordObject(obj: JSONObject): LibrarySeatBookingRecord? {
        if (obj.isNull("id")) return null
        val id = obj.opt("id")?.toString()?.toLongOrNull()?.takeIf { it > 0L } ?: return null
        val statusRaw = obj.optCleanString("bookingStatus")
        val status = LibrarySeatBookingStatus.fromCode(statusRaw)
        if (status == LibrarySeatBookingStatus.UNKNOWN) return null
        val startDate = obj.optCleanString("startDate")
        val endDate = obj.optCleanString("endDate")
        val seatName = obj.optCleanString("seatName")
        val regionName = obj.optCleanString("regionName")
        return LibrarySeatBookingRecord(
            bookingId = id,
            seatId = if (obj.isNull("seatId")) null else obj.optLong("seatId", -1L).takeIf { it > 0L },
            seatName = seatName,
            regionName = regionName,
            buildingLayerRegionId = if (obj.isNull("buildingLayerRegionId")) null else obj.optLong("buildingLayerRegionId", -1L).takeIf { it > 0L },
            startDate = startDate,
            endDate = endDate,
            status = status,
            createTime = obj.optNullableCleanString("createTime"),
            signInTime = obj.optNullableCleanString("signInTime"),
            signOutTime = obj.optNullableCleanString("signOutTime"),
            shotLeaveTime = obj.optNullableCleanString("shotLeaveTime"),
            longShortLeave = if (obj.isNull("longShortLeave")) null else obj.optInt("longShortLeave", 0).takeIf { it > 0 },
            description = obj.optNullableCleanString("descr")
        )
    }
}
