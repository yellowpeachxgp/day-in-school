package cn.edu.haut.campus.feature.settings.hub.state

import cn.edu.haut.campus.core.model.CampusClubItem
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import java.net.URI
import java.time.Instant
import java.time.format.DateTimeFormatter

internal fun CampusClubItem.matchesDirectorySearch(input: String, groupNumber: String): Boolean {
    val terms = input.trim().lowercase().split(Regex("\\s+")).filter { it.isNotBlank() }
    val fields = listOf(name, summary, affiliatedUnit, activityVenue, campusName, buildingName, roomNumber, groupNumber) +
        highlights + if (id == "club_partner_computer_service") {
            listOf("计算机服务社", "电脑服务社", "8号教学楼", "大学生活动中心", "F01", "W111")
        } else emptyList()
    return terms.all { term -> fields.any { it.contains(term, ignoreCase = true) } }
}

internal fun feedbackGroup(value: String?): String? =
    value?.trim()?.takeIf { it.matches(Regex("[1-9][0-9]*")) }

internal fun feedbackChannel(value: String?): String? {
    val text = value?.trim()?.takeIf { it.isNotBlank() } ?: return null
    val uri = runCatching { URI(text) }.getOrNull() ?: return null
    val host = uri.host?.lowercase() ?: return null
    return text.takeIf {
        uri.scheme.equals("https", ignoreCase = true) && uri.userInfo == null &&
            host != "github.com" && !host.endsWith(".github.com")
    }
}

internal fun directorySource(fromCloud: Boolean, updated: Long?, now: Long): String {
    if (!fromCloud) return "本机内置参考目录，更新时间未知。场地和招新状态请向社团核实。"
    if (updated == null || updated !in 1L..now) return "云端目录缓存，同步时间待核实。"
    val date = Instant.ofEpochMilli(updated).atZone(HAUT_ZONE_ID)
    val label = date.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
    val age = if (date.toLocalDate() < Instant.ofEpochMilli(now).atZone(HAUT_ZONE_ID).toLocalDate())
        "历史缓存，内容可能已有变化。" else "场地和招新状态请向社团核实。"
    return "云端目录 · 上次同步 $label · $age"
}
