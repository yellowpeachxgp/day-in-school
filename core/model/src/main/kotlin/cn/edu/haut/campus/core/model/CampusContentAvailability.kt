package cn.edu.haut.campus.core.model

/** 与云端目录相同，空校区表示全校，起点包含、终点不包含。时间统一为绝对时刻。 */
data class CampusContentAvailability(
    val campusName: String = "",
    val validFromEpochMillis: Long? = null,
    val validUntilEpochMillis: Long? = null
) {
    init {
        require(validFromEpochMillis == null || validUntilEpochMillis == null || validFromEpochMillis < validUntilEpochMillis) {
            "目录生效时间必须早于截止时间"
        }
    }

    fun visibleAt(nowMs: Long, selectedCampus: String = ""): Boolean =
        (selectedCampus.isBlank() || campusName.isBlank() || selectedCampus == campusName) &&
            (validFromEpochMillis == null || nowMs >= validFromEpochMillis) &&
            (validUntilEpochMillis == null || nowMs < validUntilEpochMillis)
}

private val hiddenBulletin = CampusCommunityBulletin(enabled = false, title = "", content = "", tag = "")

/** 从完整快照计算展示内容，不用内置条目补齐被撤回、过期或不在当前校区的数据。 */
fun CampusCommunityCloudCatalog.visibleAt(
    nowMs: Long,
    selectedCampus: String = ""
): CampusCommunityCloudCatalog {
    if (!isFromCloud) return this
    val visibleClubs = clubs.filter { it.enabled && it.availability.visibleAt(nowMs, selectedCampus) }
    val clubIds = visibleClubs.mapTo(mutableSetOf()) { it.id }
    return copy(
        bulletin = bulletin.takeIf { it.enabled && it.availability.visibleAt(nowMs, selectedCampus) } ?: hiddenBulletin,
        channels = channels.filter { it.enabled && it.availability.visibleAt(nowMs, selectedCampus) },
        clubs = visibleClubs,
        competitions = competitions.filter { it.enabled && it.availability.visibleAt(nowMs, selectedCampus) }.map {
            if (it.partnerClubId.isNotBlank() && it.partnerClubId !in clubIds) {
                it.copy(partnerClubId = "", partnerClubName = "", partnerClubQq = "")
            } else it
        }
    )
}

fun CampusCommunityCloudCatalog.nextAvailabilityChange(nowMs: Long): Long? {
    if (!isFromCloud) return null
    var next: Long? = null
    fun consider(at: Long?) {
        if (at != null && at > nowMs && at < (next ?: Long.MAX_VALUE)) next = at
    }
    fun checkWindow(window: CampusContentAvailability) {
        consider(window.validFromEpochMillis)
        consider(window.validUntilEpochMillis)
    }
    if (bulletin.enabled) checkWindow(bulletin.availability)
    channels.forEach { checkWindow(it.availability) }
    clubs.forEach { checkWindow(it.availability) }
    competitions.forEach { checkWindow(it.availability) }
    return next
}

fun selectedCatalogCampus(campusId: String): String = when (campusId) {
    "lianhuajie" -> "莲花街校区"
    "songshanlu" -> "嵩山路校区"
    "zhongyuanlu" -> "中原路校区"
    "auto", "" -> ""
    else -> campusId
}
