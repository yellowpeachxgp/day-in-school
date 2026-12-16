package cn.edu.haut.campus.core.database

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class ParcelSyncSource(val label: String) {
    XIAOMI("小米快递"), CLOUD("校园云快递");

    internal val lastSuccessKey = longPreferencesKey("parcel_last_success_ms_${name.lowercase()}")
}

enum class ParcelSyncStatus { IDLE, SUCCESS, UNBOUND, FAILED }

data class ParcelSyncResult(
    val source: ParcelSyncSource,
    val status: ParcelSyncStatus,
    val addedCount: Int?,
    val lastSuccessEpochMillis: Long?
) {
    val canRetry: Boolean get() = status == ParcelSyncStatus.FAILED

    fun summary(zone: ZoneId = ZoneId.systemDefault()): String {
        val result = when (status) {
            ParcelSyncStatus.IDLE -> if (lastSuccessEpochMillis == null) "尚未更新" else "上次记录"
            ParcelSyncStatus.SUCCESS -> "新增 $addedCount 件"
            ParcelSyncStatus.UNBOUND -> if (source == ParcelSyncSource.XIAOMI) "未登录或未绑定收件手机号" else "未绑定通行证"
            ParcelSyncStatus.FAILED -> "更新失败，可在快递中心重试"
        }
        val last = lastSuccessEpochMillis?.let {
            Instant.ofEpochMilli(it).atZone(zone).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm"))
        } ?: "暂无记录"
        return "${source.label} · $result · 上次成功 $last"
    }
}

internal class ParcelSourceUnbound(message: String) : IllegalStateException(message)

/** 结果随当前仓库隔离。只在本档案的偏好中保存两路成功时间，不保存异常原文。 */
internal class ParcelRefresh(private val preferences: DataStore<Preferences>) {
    private val mutex = Mutex()
    private val results = MutableStateFlow<Map<ParcelSyncSource, ParcelSyncResult>>(emptyMap())
    val history = combine(results, preferences.data.catch { emit(emptyPreferences()) }) { latest, prefs ->
        ParcelSyncSource.entries.map { source ->
            latest[source] ?: ParcelSyncResult(source, ParcelSyncStatus.IDLE, null, prefs[source.lastSuccessKey])
        }
    }

    suspend fun run(
        only: ParcelSyncSource?,
        checkSession: () -> Unit,
        xiaomi: suspend () -> Result<Int>,
        cloud: suspend () -> Result<Int>
    ): List<ParcelSyncResult> = mutex.withLock {
        ParcelSyncSource.entries.filter { only == null || only == it }.map { source ->
            currentCoroutineContext().ensureActive()
            checkSession()
            val attempt = try {
                val count = (if (source == ParcelSyncSource.XIAOMI) xiaomi() else cloud()).getOrThrow()
                checkSession()
                val completedAt = System.currentTimeMillis()
                preferences.edit {
                    checkSession()
                    it[source.lastSuccessKey] = completedAt
                }
                ParcelSyncResult(source, ParcelSyncStatus.SUCCESS, count, completedAt)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: Exception) {
                val status = if (failure is ParcelSourceUnbound) ParcelSyncStatus.UNBOUND else ParcelSyncStatus.FAILED
                val last = results.value[source]?.lastSuccessEpochMillis ?: try {
                    preferences.data.first()[source.lastSuccessKey]
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    null
                }
                ParcelSyncResult(source, status, null, last)
            }
            currentCoroutineContext().ensureActive()
            checkSession()
            results.value = results.value + (source to attempt)
            attempt
        }
    }

    fun clear() { results.value = emptyMap() }
}

/** 两路依次写入同一份快递表。单路重试不会顺带请求另一路。 */
suspend fun CampusRepository.refreshParcels(only: ParcelSyncSource? = null): List<ParcelSyncResult> {
    val generation = sessionGeneration
    val wipe = profileDataWiper.wipeState.value
    fun checkSession() {
        if (generation == null || sessionGeneration != generation || !wipe.allowsAccess || profileDataWiper.wipeState.value != wipe) {
            throw CancellationException("快递所属档案已切换或清除")
        }
    }
    return parcelHubRepository.refresh.run(
        only = only,
        checkSession = ::checkSession,
        xiaomi = {
            parcelHubRepository.syncXiaomiParcels(::checkSession).map { it.addedParcelCount }
        },
        cloud = {
            syncOrchestrator.syncWithParcelSession(::checkSession).mapCatching {
                check(it.parcelSnapshotComplete) { "云端快递清单不完整" }
                it.addedParcelCount
            }
        }
    )
}
