package cn.edu.haut.campus.core.campusservices

import cn.edu.haut.campus.core.model.CampusContentAvailability
import cn.edu.haut.campus.core.model.CampusCommunityCloudCatalog
import org.json.JSONObject
import java.time.OffsetDateTime

/** 云端统一发出带偏移的时间。不能把无时区或损坏的截止时间解析为永久有效。 */
internal fun JSONObject.contentAvailability(): CampusContentAvailability {
    fun timestamp(name: String): Long? {
        if (isNull(name)) return null
        val value = get(name)
        require(value is String)
        return value.trim().takeIf { it.isNotEmpty() }?.let { OffsetDateTime.parse(it).toInstant().toEpochMilli() }
    }
    val campus = if (isNull("campus_name")) "" else get("campus_name")
    require(campus is String)
    return CampusContentAvailability(campus.trim(), timestamp("valid_from"), timestamp("valid_until"))
}

internal fun JSONObject.contentEnabled(): Boolean {
    if (!has("enabled")) return true
    return when (get("enabled")) {
        true, "true" -> true
        false, "false" -> false
        else -> error("目录展示状态无效")
    }
}

/** 运营可以清除旧网址、说明和合作信息。只有字段缺席的旧格式才沿用预置值。 */
internal fun JSONObject.contentText(key: String, alias: String? = null, fallback: String): String = when {
    has(key) -> optCleanString(key)
    alias != null && has(alias) -> optCleanString(alias)
    else -> fallback
}

/** 两条网络路径只接收完整的当前目录。缺少列表不能等同于运营明确发布空列表。 */
internal fun JSONObject.readCompleteCatalog(parse: (JSONObject) -> CampusCommunityCloudCatalog?): CampusCommunityCloudCatalog? {
    val bulletin = optJSONObject("bulletin") ?: return null
    if (optCleanString("school_id").isEmpty() ||
        listOf("channels", "clubs", "competitions").any { optJSONArray(it) == null }
    ) return null
    val catalog = parse(this) ?: return null
    if (catalog.bulletin.enabled && bulletin.optCleanString("title").isBlank()) return null
    return catalog
}
