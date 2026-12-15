package cn.edu.haut.campus.core.database

import androidx.datastore.preferences.core.edit
import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper
import cn.edu.haut.campus.core.model.NetworkProxyConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** 校园频道、社团群号与公共校园内容缓存服务；网络地址仍经 facade preferencesFlow 读取。 */
internal class CampusContentService(
    private val environment: CampusRepositoryEnvironment,
    private val runtimePort: CampusServicesRuntimePort
) {
    private val refreshLock = Mutex()
    private var latestRefresh = 0L
    private val preferences = environment.preferences
        .guardCampusCatalog(environment.accountProfile.schoolId, manualRefresh = true)
    private val schoolId: String get() = environment.accountProfile.schoolId
    private val preferencesFlow get() = runtimePort.preferencesFlow

    suspend fun saveCustomChannelUrl(channelId: String, inviteUrl: String) {
        preferences.edit { prefs ->
            val current = decodeKeyValueMap(prefs[CampusRepositoryPrefKeys.CUSTOM_CHANNEL_URLS]).toMutableMap()
            if (inviteUrl.isBlank()) {
                current.remove(channelId)
            } else {
                current[channelId] = inviteUrl.trim()
            }
            prefs[CampusRepositoryPrefKeys.CUSTOM_CHANNEL_URLS] = encodeKeyValueMap(current)
        }
    }

    suspend fun saveCustomClubGroupNumber(clubId: String, groupNumber: String) {
        preferences.edit { prefs ->
            val current = decodeKeyValueMap(prefs[CampusRepositoryPrefKeys.CUSTOM_CLUB_GROUPS]).toMutableMap()
            if (groupNumber.isBlank()) {
                current.remove(clubId)
            } else {
                current[clubId] = groupNumber.trim()
            }
            prefs[CampusRepositoryPrefKeys.CUSTOM_CLUB_GROUPS] = encodeKeyValueMap(current)
        }
    }

    /**
     * 从云端控制平面 (`GET /api/v1/campus-content?school_id=haut`) 实时拉取最新的校园频道与学生社团名录，
     * 并持久化到本地 DataStore 供全端响应式渲染。
     */
    suspend fun refreshCampusCommunityContent(): Result<cn.edu.haut.campus.core.model.CampusCommunityCloudCatalog> =
        withContext(Dispatchers.IO) {
            runCatching {
                check(environment.supportsHautServices) { "当前学校未接入校园生活目录" }
                val generation = checkNotNull(runtimePort.activeSessionGeneration) { "当前档案尚未就绪" }
                val request = refreshLock.withLock { ++latestRefresh }
                val baseUrl = NetworkProxyConfig.normalizeCloudApiBaseUrl(
                    preferencesFlow.first().networkProxyConfig.customCloudApiBaseUrl
                )
                val (catalog, rawJson) = CampusCloudOidcHelper.fetchPublicCampusContent(
                    schoolId = schoolId,
                    cloudBaseUrl = baseUrl
                ) ?: throw IllegalStateException("无法连接云端获取最新校园频道与社团内容")
                currentCoroutineContext().ensureActive()
                check(catalog.schoolId == schoolId) { "目录与当前学校不匹配" }
                refreshLock.withLock {
                    check(request == latestRefresh) { "已有更新的目录请求" }
                    preferences.edit { prefs ->
                        check(runtimePort.activeSessionGeneration == generation) { "当前档案已切换" }
                        val currentBase = NetworkProxyConfig.normalizeCloudApiBaseUrl(prefs[CampusRepositoryPrefKeys.CLOUD_API_BASE_URL])
                        check(currentBase == baseUrl) { "目录来源已改变" }
                        prefs.remove(CampusRepositoryPrefKeys.CLOUD_CAMPUS_CONTENT_JSON_LEGACY_V1)
                        prefs[CampusRepositoryPrefKeys.CLOUD_CAMPUS_CONTENT_JSON] = rawJson
                        prefs[CampusRepositoryPrefKeys.CLOUD_CAMPUS_CONTENT_SYNCED_MS] = System.currentTimeMillis()
                    }
                }
                catalog
            }.onFailure { if (it is CancellationException) throw it }
        }

}
