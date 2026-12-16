package cn.edu.haut.campus.feature.settings.root.backup

import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.vault.sync.E2eeSyncProtocol
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import org.json.JSONObject

private val localTime = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

private fun syncTime(epochMillis: Long): String =
    localTime.format(Instant.ofEpochMilli(epochMillis).atZone(ZoneId.systemDefault()))

/** 只展示同步引擎写入的已知统计项，未知内容不带回页面。 */
internal fun syncRunLabel(lastRunAt: Long, summary: String?): String? {
    val pieces = mutableListOf<String>()
    if (lastRunAt > 0) pieces += syncTime(lastRunAt)
    val labels = mapOf(
        "pulled" to "拉取", "applied" to "应用", "uploaded" to "上传",
        "deleted" to "删除", "conflicts" to "新增冲突", "oversized" to "超限未同步"
    )
    for (part in summary.orEmpty().split(',')) {
        val key = part.substringBefore('=')
        val value = part.substringAfter('=', "")
        if (key == "conflict-resolution") {
            when (value) {
                "KEEP_LOCAL" -> pieces += "保留本机版本"
                "USE_REMOTE" -> pieces += "使用远端版本"
            }
            continue
        }
        val label = labels[key] ?: continue
        val count = value.toIntOrNull()?.takeIf { it >= 0 } ?: continue
        pieces += "$label $count"
    }
    return pieces.takeIf { it.isNotEmpty() }?.joinToString("，")
}

internal fun conflictRowLabel(table: String, key: String): String =
    "记录 " + Digests.sha256Hex(table, key).take(8)

internal fun conflictTitle(kind: String): String = when (kind) {
    "CONCURRENT_UPDATE" -> "两端都有改动"
    "ROLLBACK_DETECTED" -> "检测到旧版本"
    "DIVERGENT_CLOCK" -> "版本进度不一致"
    "DELETE_VS_LOCAL" -> "删除与本机改动冲突"
    "DUPLICATE_IDENTITY" -> "存在重复记录"
    "CAS_CONFLICT" -> "提交期间远端已变更"
    else -> "版本冲突"
}

/** 只取可核对的业务字段。禁止展示整段同步报文、附件正文、取件码、成绩或账号标识。 */
internal fun conflictExcerpt(table: String, raw: String?): String? {
    if (raw == null) return null
    if (raw.length > 64 * 1024) return "记录较大，内容未展开"
    val fallback = "此版本没有可展示的摘要"
    return try {
        val payload = JSONObject(raw)
        if (payload.optString("format") != E2eeSyncProtocol.PAYLOAD_FORMAT ||
            payload.optString("table") != table
        ) return fallback
        val row = payload.getJSONObject("row")
        fun value(key: String): String? {
            val cell = row.optJSONObject(key) ?: return null
            if (cell.optString("type") !in setOf("text", "integer")) return null
            return cell.optString("value").trim().takeIf { it.isNotEmpty() }?.take(72)
        }
        val version = payload.optLong("logicalClock", 0L).takeIf { it > 0 }?.let { "版本 $it" }
        val details = when (table) {
            "courses", "buildings", "period_time_schemes" -> listOf(value("name"))
            "personal_events" -> listOf(value("title"), value("startAtEpochMs")?.toLongOrNull()?.let(::syncTime))
            "exam_schedules" -> listOf(value("courseName"), value("examDateIso"), value("startTimeIso"))
            "course_schedule_rules", "occurrence_overrides" -> listOf(
                value("dateIso"), value("weekdayIso")?.let { "周$it" },
                value("startPeriod")?.let { "第$it 节起" }
            )
            "blob_store" -> listOf(value("byteCount")?.toLongOrNull()?.let { "附件 $it 字节" })
            else -> emptyList()
        }
        (details + version).filterNotNull().joinToString(" · ").ifBlank { fallback }
    } catch (_: Exception) {
        fallback
    }
}
