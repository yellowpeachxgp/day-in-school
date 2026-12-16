package cn.edu.haut.campus.core.database

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper
import cn.edu.haut.campus.core.model.CampusCommunityBulletin
import cn.edu.haut.campus.core.model.CampusCommunityCloudCatalog
import cn.edu.haut.campus.core.model.nextAvailabilityChange
import cn.edu.haut.campus.core.model.selectedCatalogCampus
import cn.edu.haut.campus.core.model.visibleAt
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.transformLatest

/** 只有本校从未收到目录时使用本地预置。损坏的缓存或其他学校的快照不能恢复预置条目。 */
internal fun cachedCampusCatalog(raw: String?, schoolId: String): CampusCommunityCloudCatalog {
    if (raw == null && schoolId == "haut") return CampusCommunityCloudCatalog()
    return CampusCloudOidcHelper.decodeCampusContentSource(raw)?.takeIf { it.schoolId == schoolId }
        ?: CampusCommunityCloudCatalog(
            schoolId = schoolId,
            version = 0L,
            bulletin = CampusCommunityBulletin(enabled = false, title = "", content = "", tag = ""),
            channels = emptyList(),
            clubs = emptyList(),
            competitions = emptyList()
        )
}

// 发布、撤回和恢复都会递增版本。跨越生效或截止时间只改变可见条目，版本和更新时间均不变。
private fun CampusCommunityCloudCatalog.isOlderThan(previous: CampusCommunityCloudCatalog): Boolean {
    if (version != previous.version) return version < previous.version
    fun updatedAt(value: String) = try {
        OffsetDateTime.parse(value).toInstant()
    } catch (_: DateTimeParseException) {
        null
    }
    val last = updatedAt(previous.updatedAtIso) ?: return false
    return updatedAt(updatedAtIso)?.isBefore(last) ?: true
}

/**
 * 公开刷新与整站同步使用同一份目录。在各自原有的会话校验和 DataStore 事务内比较版本，
 * 避免另一通道的迟到回包覆盖已撤回内容。擦除与其他偏好写入不受版本限制。
 */
internal fun DataStore<Preferences>.guardCampusCatalog(
    schoolId: String,
    manualRefresh: Boolean
): DataStore<Preferences> {
    val delegate = this
    val key = CampusRepositoryPrefKeys.CLOUD_CAMPUS_CONTENT_JSON
    return object : DataStore<Preferences> by delegate {
        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
            delegate.updateData write@{ old ->
                val changed = transform(old)
                val raw = changed[key]
                if (raw == null || raw == old[key]) return@write changed
                val incoming = CampusCloudOidcHelper.decodeCampusContentSource(raw)
                val previous = CampusCloudOidcHelper.decodeCampusContentSource(old[key])
                if (incoming == null || incoming.schoolId != schoolId ||
                    (previous != null && previous.schoolId == schoolId && incoming.isOlderThan(previous))
                ) {
                    check(!manualRefresh) { "目录版本或学校不匹配，已保留原目录" }
                    // 同步快照中的目录单独提交，忽略旧目录不能影响已同步的其他业务。
                    old
                } else changed
            }
    }
}

/** 仅有未来边界时等待；换档、校区或新版目录会取消上一次等待。 */
@OptIn(ExperimentalCoroutinesApi::class)
internal fun Flow<AppPreferencesState>.withCurrentCampusCatalog(
    now: () -> Long = System::currentTimeMillis,
    waitForBoundary: suspend (Long) -> Unit = { delay(it) }
): Flow<AppPreferencesState> = transformLatest { prefs ->
    val source = prefs.campusCommunityCatalog
    val campus = selectedCatalogCampus(prefs.selectedCampusId)
    var previous: CampusCommunityCloudCatalog? = null
    while (true) {
        val instant = now()
        val visible = source.visibleAt(instant, campus)
        if (previous != visible) {
            emit(prefs.copy(campusCommunityCatalog = visible))
            previous = visible
        }
        val boundary = source.nextAvailabilityChange(instant) ?: break
        // 设备休眠或系统校时后重新按实际时钟计算，不能沿用旧的剩余时间。
        waitForBoundary((boundary - now()).coerceIn(1L, 60_000L))
    }
}
