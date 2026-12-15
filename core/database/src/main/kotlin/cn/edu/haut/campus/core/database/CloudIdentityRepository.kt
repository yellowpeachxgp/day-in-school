package cn.edu.haut.campus.core.database

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.room.withTransaction
import cn.edu.haut.campus.core.campusservices.BookingExecutionMode
import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper
import cn.edu.haut.campus.core.campusservices.CloudLogoutClient
import cn.edu.haut.campus.core.campusservices.CloudLogoutException
import cn.edu.haut.campus.core.campusservices.CloudLogoutOutcome
import cn.edu.haut.campus.core.campusservices.CloudSyncSnapshotResult
import cn.edu.haut.campus.core.campusservices.CloudTokenSecureVault
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionOwner
import cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile
import cn.edu.haut.campus.core.model.NetworkProxyConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import java.io.IOException

/** W4-12 窄令牌端口：仅供 E2EE 同步 HTTPS client 当前请求使用；不得持久化、写日志或暴露给插件。 */
fun interface CloudIdentityE2eeAccessTokenProvider {
    suspend fun resolve(forceRefresh: Boolean, failedAccessToken: String?): String
}

/** 按 Profile 隔离的进程内令牌端口注册表；由 CloudIdentityRepository 构造时自注册，避免扩大 CampusRepository 外观。 */
object CloudIdentityE2eeAccessTokenProviderRegistry {
    private val providers = ConcurrentHashMap<String, CloudIdentityE2eeAccessTokenProvider>()

    internal fun register(profileId: String, provider: CloudIdentityE2eeAccessTokenProvider) {
        providers[profileId] = provider
    }

    fun forProfile(profileId: String): CloudIdentityE2eeAccessTokenProvider? = providers[profileId]
}

/**
 * CloudIdentity 拆分期运行时端口。
 * 云同步编排仍由兼容外观的 Sync 后续批次所有者提供；本批只保持原有触发与传输读取时序。
 */
internal interface CloudIdentityRuntimePort {
    val wiper: ProfileDataWiper
    /** 门面 preferencesFlow 惰性读取（与 MomentsRuntimePort 同一模式），避免构造期属性初始化环。 */
    val preferencesFlow: Flow<AppPreferencesState>
    val activeSessionGeneration: Long?

    /** 登录/换号完成后触发一次后台云同步（火后即忘），语义与门面原 repoScope.launch 一致。 */
    fun launchCloudSync()

    /** 钱包刷新优先消费的整量云同步；实现仍归门面 Sync 簇。 */
    suspend fun syncWithCampusCloud(): Result<CloudSyncSnapshotResult>

    /** 测试传输钩子逐次现读（生产恒 null），语义与门面 @Volatile var 一致。 */
    fun cloudHttpTransportForTest(): CloudHttpTransportForTest?

    /**
     * 云身份登录、切号、同号重登或解绑提交前清理 community 群组快照缓存。
     * 该钩子必须 fail-closed：清理抛错时身份变更不得继续生效。
     */
    suspend fun wipeCommunityCacheForCloudIdentityChange()
}

/**
 * 云身份会话、世代守卫、学籍锁定与绑定生命周期。
 * 预约与云身份共用提交锁。绑定变更的网络回包必须重新验证捕获的归属和调用令牌。
 */
class CloudIdentityRepository internal constructor(
    private val environment: CampusRepositoryEnvironment,
    private val appContext: Context,
    private val cloudTokenVault: CloudTokenSecureVault,
    private val academicCredentialVault: AcademicCredentialVault,
    private val academicCredentialMutex: Mutex,
    private val cloudIdentityMutex: Mutex,
    private val bookingPlanStateMutex: Mutex,
    private val cloudTokenMutex: Mutex,
    private val librarySeatRepository: LibrarySeatRepository,
    private val runtimePort: CloudIdentityRuntimePort
) {
    private val preferences = environment.preferences
    private val database = environment.database
    private val cloudAndParcelDao = database.cloudAndParcelDao()
    // 同一档案重建仓储时，核验也要等待本进程尚在返回途中的原请求。
    private val unlinkRequestMutex = cloudUnlinkRequestLocks.computeIfAbsent(environment.accountProfile.id) { Mutex() }

    val cloudUnlinkNeedsVerification: Flow<Boolean> = preferences.data.map {
        it.unlinkAttempt()?.phase?.let { phase -> phase != CloudUnlinkPhase.ENDED_UNVERIFIED } == true
    }.distinctUntilChanged()

    internal data class CloudBindingProjection(
        val binding: CloudIdentityBindingEntity?,
        val blocked: Boolean
    )

    /** Room 和偏好只作失效信号。发布前按身份锁读取同一份已提交快照。 */
    internal val cloudBindingProjection: Flow<CloudBindingProjection> = combine(
        preferences.data,
        cloudAndParcelDao.observeCloudIdentityBinding()
    ) { _, _ ->
        cloudIdentityMutex.withLock { committedBindingLocked() }
    }.distinctUntilChanged()

    private suspend fun committedBindingLocked(): CloudBindingProjection {
        val prefs = preferences.data.first()
        val generation = prefs[CampusRepositoryPrefKeys.CLOUD_IDENTITY_GENERATION] ?: 0L
        val raw = cloudAndParcelDao.getCloudIdentityBindingSnapshot()
        val binding = raw?.takeIf { hasCommittedCloudBinding(it, prefs, generation) }
        return CloudBindingProjection(binding, prefs.hasPendingCloudIdentityChange() || (raw != null && binding == null))
    }

    /** 与身份发布使用同一把锁，避免读取到仅写入 Room、尚未提交的绑定。 */
    internal suspend fun <T> parcelTransaction(block: suspend (CloudBindingProjection) -> T): T =
        cloudIdentityMutex.withLock {
            val projection = committedBindingLocked()
            database.withTransaction { block(projection) }
        }

    val cloudIdentityBindingFlow: Flow<CloudIdentityBindingEntity?> =
        cloudBindingProjection.map { it.binding }.distinctUntilChanged()

    /** 惰性读取门面 preferencesFlow（实例固定），避免构造期属性初始化环。 */
    private val preferencesFlow: Flow<AppPreferencesState>
        get() = runtimePort.preferencesFlow

    private val profileId: String
        get() = environment.accountProfile.id

    private val supportsHautServices: Boolean
        get() = environment.supportsHautServices

    private val schoolId: String
        get() = environment.accountProfile.schoolId

    /** 逐次现读门面测试传输钩子；生产恒 null。 */
    private val cloudHttpTransportForTest: CloudHttpTransportForTest?
        get() = runtimePort.cloudHttpTransportForTest()

    init {
        CloudIdentityE2eeAccessTokenProviderRegistry.register(profileId) { forceRefresh, failedAccessToken ->
            resolveValidCloudAccessToken(
                forceRefresh = forceRefresh,
                failedAccessToken = failedAccessToken
            )
        }
    }

    private fun academicCredentialScope(accountId: String) = AcademicCredentialScope(
        schoolId = schoolId,
        accountId = accountId,
        providerId = if (supportsHautServices) "haut-zf-modern" else "offline"
    )

    /** 保持原门面内联读取路径：图书馆座位会话仍归 c3 批次所有者。 */
    /** 保持原门面内联调用路径：云同步编排仍归 Sync 后续批次所有者。 */
    private suspend fun syncWithCampusCloud(): Result<CloudSyncSnapshotResult> =
        runtimePort.syncWithCampusCloud()

    /** 必须在 cloudTokenMutex 内调用：全量擦除路径清零内存令牌缓存，语义与搬迁前门面内联一致。 */
    internal suspend fun wipeCloudTokensLocked() {
        clearCachedCloudTokensLocked()
        val prefs = preferences.data.first()
        val hasSealedToken = listOf(
            prefs[CampusRepositoryPrefKeys.CLOUD_ACCESS_TOKEN], prefs[CampusRepositoryPrefKeys.CLOUD_REFRESH_TOKEN]
        ).any { it?.startsWith(CloudTokenSecureVault.SEALED_PREFIX) == true }
        if (hasSealedToken) check(cloudTokenVault.deleteSealingKey()) { "本档案云端密钥未清除" }
        cloudTokenVault.wipe()
    }

    internal fun clearCachedCloudTokensLocked() {
        cachedCloudAccessToken = ""
        cachedCloudRefreshToken = ""
        lastCloudTokenRefreshAtMs = 0L
    }

    private suspend fun readCloudIdentityGeneration(): Long =
        preferences.data.first()[CampusRepositoryPrefKeys.CLOUD_IDENTITY_GENERATION] ?: 0L

    private val librarySeatCloudGeneration = MutableStateFlow<Long?>(null)
    internal val publishedLibrarySeatCloudGeneration = librarySeatCloudGeneration.asStateFlow()

    /** 预约页监听绑定和世代变更，锁内现读已提交的身份。解绑也保留可比较的世代。 */
    internal val librarySeatPageCloudScopes: Flow<LibrarySeatCloudScope> = combine(
        preferences.data,
        cloudAndParcelDao.observeCloudIdentityBinding()
    ) { _, _ ->
        bookingPlanStateMutex.withLock {
            cloudIdentityMutex.withLock {
                val prefs = preferences.data.first()
                val generation = prefs[CampusRepositoryPrefKeys.CLOUD_IDENTITY_GENERATION] ?: 0L
                val session = snapshotCloudIdentitySessionLocked(generation, prefs)
                LibrarySeatCloudScope(profileId, generation, session).also {
                    librarySeatCloudGeneration.value = generation.takeUnless { prefs.hasPendingCloudIdentityChange() }
                }
            }
        }
    }.distinctUntilChanged()

    /** 必须在 cloudIdentityMutex 内调用：世代严格单调递增，同账号重新登录也推进世代。 */
    internal suspend fun bumpCloudIdentityGenerationLocked(
        cloudUserId: String?,
        markUnlinkTombstone: Boolean
    ): Long {
        if (markUnlinkTombstone) reconcileCloudBookingReminderCleanupLocked()
        val next = readCloudIdentityGeneration() + 1L
        preferences.edit {
            it.writeCloudGeneration(next, cloudUserId, markUnlinkTombstone)
            // 擦除沿用原有墓碑。新绑定不能继承这次接续提交。
            if (markUnlinkTombstone) {
                it.remove(CampusRepositoryPrefKeys.CLOUD_IDENTITY_COMMIT_PENDING)
                it.remove(CampusRepositoryPrefKeys.CLOUD_IDENTITY_UNLINK_ATTEMPT)
            }
        }
        librarySeatCloudGeneration.value = next.takeUnless { preferences.data.first().hasPendingCloudIdentityChange() }
        return next
    }

    private fun MutablePreferences.writeCloudGeneration(
        generation: Long,
        cloudUserId: String?,
        markUnlinkTombstone: Boolean
    ) {
        this[CampusRepositoryPrefKeys.CLOUD_IDENTITY_GENERATION] = generation
        if (markUnlinkTombstone || cloudUserId.isNullOrBlank()) remove(CampusRepositoryPrefKeys.CLOUD_IDENTITY_GENERATION_OWNER)
        else this[CampusRepositoryPrefKeys.CLOUD_IDENTITY_GENERATION_OWNER] = cloudUserId.trim()
        if (markUnlinkTombstone) {
            this[CampusRepositoryPrefKeys.CLOUD_IDENTITY_UNLINK_TOMBSTONE] =
                ":$generation:${System.currentTimeMillis()}"
        }
    }

    /** 旧墓碑末两段仍用于拒绝过期绑定。已重新登录时保留新世代的归属。 */
    internal suspend fun redactLegacyUnlinkOwner() = cloudIdentityMutex.withLock {
        val key = CampusRepositoryPrefKeys.CLOUD_IDENTITY_UNLINK_TOMBSTONE
        val previous = preferences.data.first()[key] ?: return@withLock
        val generation = previous.substringBeforeLast(':').substringAfterLast(':').toLongOrNull() ?: return@withLock
        val redacted = ":$generation:${previous.substringAfterLast(':')}"
        if (previous == redacted) return@withLock
        preferences.edit { prefs ->
            if (prefs[key] != previous) return@edit
            prefs[key] = redacted
            if (prefs[CampusRepositoryPrefKeys.CLOUD_IDENTITY_GENERATION] == generation) {
                prefs.remove(CampusRepositoryPrefKeys.CLOUD_IDENTITY_GENERATION_OWNER)
            }
        }
    }

    /** 统一快照读取入口：身份锁内原子读取 binding、世代和服务地址。 */
    suspend fun snapshotCloudIdentitySession(): CampusRepository.CloudIdentitySessionSnapshot? =
        cloudIdentityMutex.withLock {
            val prefs = preferences.data.first()
            snapshotCloudIdentitySessionLocked(prefs[CampusRepositoryPrefKeys.CLOUD_IDENTITY_GENERATION] ?: 0L, prefs)
        }

    private suspend fun snapshotCloudIdentitySessionLocked(
        generation: Long,
        prefs: Preferences
    ): CampusRepository.CloudIdentitySessionSnapshot? {
        val binding = cloudAndParcelDao.getCloudIdentityBindingSnapshot() ?: return null
        if (!hasCommittedCloudBinding(binding, prefs, generation)) return null
        return cloudSessionFor(binding, generation, prefs[CampusRepositoryPrefKeys.CLOUD_API_BASE_URL])
    }

    private fun Preferences.hasPendingCloudIdentityChange(): Boolean =
        this[CampusRepositoryPrefKeys.CLOUD_IDENTITY_COMMIT_PENDING] != null

    /** 调度恢复持有预约锁，与身份提交共享同一撤销边界。 */
    internal suspend fun recoverCloudBookingRemindersUnderBookingLock(): Boolean =
        cloudIdentityMutex.withLock {
            reconcileCloudBookingReminderCleanupLocked()
            preferences.data.first().hasPendingCloudIdentityChange()
        }

    private suspend fun reconcileCloudBookingReminderCleanupLocked() {
        val prefs = preferences.data.first()
        val raw = prefs[CampusRepositoryPrefKeys.CLOUD_BOOKING_REMINDER_CLEANUP] ?: return
        val cleanup = CloudBookingReminderCleanup.decode(raw)
        check(prefs[CampusRepositoryPrefKeys.CLOUD_IDENTITY_COMMIT_PENDING] == cleanup.generation)
        val live = cloudAndParcelDao.getCloudIdentityBindingSnapshot()
        check(live == null || live.profileId == profileId)
        val stamp = live.reminderBindingStamp()
        val committed = stamp == cleanup.committed
        check(committed || stamp == cleanup.previous) { "云绑定事务状态待核验" }
        if (committed) {
            for (target in cleanup.cancellations) {
                LibrarySeatAlarmSubsystem.cancelPlanAlarms(appContext, target.alarmPlanId, target.generation)
                target.notificationPlanId?.let {
                    LibrarySeatAlarmSubsystem.cancelPlanNotifications(appContext, profileId, it, target.generation)
                }
            }
        }
        val restore = !committed && cleanup.restoreOnRollback &&
            (prefs[CampusRepositoryPrefKeys.CLOUD_IDENTITY_GENERATION] ?: 0L) == cleanup.generation
        preferences.edit {
            check(it[CampusRepositoryPrefKeys.CLOUD_BOOKING_REMINDER_CLEANUP] == raw)
            it.remove(CampusRepositoryPrefKeys.CLOUD_BOOKING_REMINDER_CLEANUP)
            if (restore) it.remove(CampusRepositoryPrefKeys.CLOUD_IDENTITY_COMMIT_PENDING)
        }
        if (restore) librarySeatCloudGeneration.value = cleanup.generation
    }

    /** 已准备的提交从 Room 成功到凭据发布一直封闭。无标记的旧数据继续按旧归属验证。 */
    private fun hasCommittedCloudBinding(binding: CloudIdentityBindingEntity, prefs: Preferences, generation: Long): Boolean {
        val stampedOwner = prefs[CampusRepositoryPrefKeys.CLOUD_IDENTITY_GENERATION_OWNER]
        val unlinkGeneration = prefs[CampusRepositoryPrefKeys.CLOUD_IDENTITY_UNLINK_TOMBSTONE]
            ?.substringBeforeLast(':')?.substringAfterLast(':')?.toLongOrNull()
        return !prefs.hasPendingCloudIdentityChange() && binding.profileId == profileId && unlinkGeneration != generation &&
            (stampedOwner == null || stampedOwner == binding.cloudUserId.trim())
    }

    private fun cloudSessionFor(binding: CloudIdentityBindingEntity, generation: Long, cloudBase: String?) =
        CampusRepository.CloudIdentitySessionSnapshot(
            profileId = binding.profileId,
            cloudUserId = binding.cloudUserId,
            generation = generation,
            apiBaseUrl = NetworkProxyConfig.normalizeCloudApiBaseUrl(cloudBase),
            ssoSubject = binding.ssoSubject
        )

    /** 必须在 cloudIdentityMutex 内调用 */
    private suspend fun isCloudIdentitySnapshotCurrentLocked(
        snapshot: CampusRepository.CloudIdentitySessionSnapshot
    ): Boolean {
        val live = cloudAndParcelDao.getCloudIdentityBindingSnapshot() ?: return false
        val prefs = preferences.data.first()
        val generation = prefs[CampusRepositoryPrefKeys.CLOUD_IDENTITY_GENERATION] ?: 0L
        val liveBase = NetworkProxyConfig.normalizeCloudApiBaseUrl(prefs[CampusRepositoryPrefKeys.CLOUD_API_BASE_URL])
        return live.profileId == snapshot.profileId &&
            live.cloudUserId.trim() == snapshot.cloudUserId.trim() &&
            live.ssoSubject.trim() == snapshot.ssoSubject.trim() &&
            generation == snapshot.generation && hasCommittedCloudBinding(live, prefs, generation) &&
            liveBase == snapshot.apiBaseUrl
    }

    /** 提交云委托/写回前的即时复核：切号、解绑、同号重登、换 base-url 一律视为已失效。 */
    suspend fun isCloudIdentitySnapshotCurrent(snapshot: CampusRepository.CloudIdentitySessionSnapshot): Boolean =
        cloudIdentityMutex.withLock { isCloudIdentitySnapshotCurrentLocked(snapshot) }

    /** 云数据本地提交与登录、换址、擦除共用写屏障。block 只做本地读写。 */
    internal suspend fun <T> withCloudIdentityCommit(
        snapshot: CampusRepository.CloudIdentitySessionSnapshot,
        block: suspend () -> T
    ): T? = bookingPlanStateMutex.withLock {
        if (!isCloudIdentitySnapshotCurrent(snapshot)) return@withLock null
        block()
    }

    /** W4-07 community client 的窄令牌读取口；令牌只交给当前 feature 装配的请求闭包，不进入日志/缓存/备份。 */
    suspend fun resolveCommunityAccessToken(snapshot: CampusRepository.CloudIdentitySessionSnapshot): String =
        resolveValidCloudAccessToken(forceRefresh = false, expectedIdentity = snapshot)

    /**
     * 网络响应写回：身份锁内复核快照仍有效后执行条件 UPDATE（rows=0 即丢弃），
     * 绝不从网络响应 INSERT 过期绑定行。
     */
    internal suspend fun writeBackCloudBindingIfCurrent(
        snapshot: CampusRepository.CloudIdentitySessionSnapshot,
        newPeachBalanceMicropeach: Long? = null,
        newDisplayName: String? = null
    ): Boolean = cloudIdentityMutex.withLock {
        if (!isCloudIdentitySnapshotCurrentLocked(snapshot)) return@withLock false
        val live = cloudAndParcelDao.getCloudIdentityBindingSnapshot() ?: return@withLock false
        cloudAndParcelDao.updateCloudIdentityBindingMutableFieldsIfIdentityMatches(
            profileId = snapshot.profileId,
            cloudUserId = snapshot.cloudUserId,
            displayName = newDisplayName?.takeIf { it.isNotBlank() } ?: live.displayName,
            peachBalanceMicropeach = newPeachBalanceMicropeach ?: live.peachBalanceMicropeach,
            updatedAtEpochMillis = System.currentTimeMillis()
        ) > 0
    }

    @Volatile
    private var cachedCloudAccessToken: String = ""

    @Volatile
    private var cachedCloudRefreshToken: String = ""

    @Volatile
    private var lastCloudTokenRefreshAtMs: Long = 0L

    private fun isJwtNotExpired(token: String, nowMs: Long = System.currentTimeMillis()): Boolean {
        val parts = token.split(".")
        if (parts.size != 3) return false
        return runCatching {
            val payloadJson = String(
                java.util.Base64.getUrlDecoder().decode(parts[1]),
                Charsets.UTF_8
            )
            val expSec = org.json.JSONObject(payloadJson).optLong("exp", 0L)
            expSec <= 0L || expSec * 1000L > nowMs + 60_000L
        }.getOrDefault(false)
    }

    /**
     * 业务提交携带的期望身份（[expectedIdentity]=提交开始时的会话快照 {cloudUserId,
     * generation, base, ssoSubject}）与期望学号 [expectedStudentNo]：
     * 刷新发起前 / 网络返回后 / 凭据写回前三点复验——任一不符即返回 "" 并丢弃刷新结果，
     * 切号后旧提交绝不得携新 token 重试，旧 refresh 结果绝不写入当前凭据；
     * 刷新网络地址一律沿用快照中已验证的 apiBaseUrl。
     */
    internal suspend fun resolveValidCloudAccessToken(
        forceRefresh: Boolean = false,
        failedAccessToken: String? = null,
        expectedIdentity: CampusRepository.CloudIdentitySessionSnapshot? = null,
        expectedStudentNo: String? = null
    ): String =
        cloudTokenMutex.withLock {
            val nowMs = System.currentTimeMillis()
            // 自动同步、余额等旧调用同样使用当前身份和已配置地址，不能回到默认云端刷新。
            val identitySnapshot = expectedIdentity ?: snapshotCloudIdentitySession() ?: return@withLock ""

            suspend fun studentNoStillExpected(): Boolean {
                val expected = expectedStudentNo?.trim() ?: return true
                val live = (buildDelegatedCredentialBundle().first
                    ?: preferencesFlow.first().savedStudentId.orEmpty()).trim()
                return live == expected
            }

            // 复验①（刷新发起前/快路径前）：旧身份提交一律不再碰令牌体系
            if (!isCloudIdentitySnapshotCurrent(identitySnapshot)) {
                return@withLock ""
            }
            if (!studentNoStillExpected()) {
                return@withLock ""
            }
            val pendingUnlink = preferences.data.first().unlinkAttempt()
            if (pendingUnlink != null && pendingUnlink.generation == identitySnapshot.generation &&
                pendingUnlink.phase != CloudUnlinkPhase.ENDED_UNVERIFIED
            ) return@withLock ""
            if (!forceRefresh && cachedCloudAccessToken.isNotBlank() && isJwtNotExpired(cachedCloudAccessToken, nowMs)) {
                return@withLock cachedCloudAccessToken
            }
            if (forceRefresh &&
                !failedAccessToken.isNullOrBlank() &&
                cachedCloudAccessToken.isNotBlank() &&
                cachedCloudAccessToken != failedAccessToken &&
                isJwtNotExpired(cachedCloudAccessToken, nowMs)
            ) {
                return@withLock cachedCloudAccessToken
            }
            if (forceRefresh &&
                cachedCloudAccessToken.isNotBlank() &&
                isJwtNotExpired(cachedCloudAccessToken, nowMs) &&
                nowMs - lastCloudTokenRefreshAtMs < 10_000L
            ) {
                return@withLock cachedCloudAccessToken
            }
            var prefs = preferences.data.first()
            val legacyAt = prefs[CampusRepositoryPrefKeys.CLOUD_ACCESS_TOKEN].orEmpty()
            val legacyRt = prefs[CampusRepositoryPrefKeys.CLOUD_REFRESH_TOKEN].orEmpty()
            // v0.20.2 前所有档案都可能保存原文令牌。仅在原账号归属一致时一次性密封，
            // 不能把另一账号的旧凭据带入当前会话，也不能在加密失败时发送原文。
            if (legacyAt.isNotBlank() && legacyRt.isNotBlank() &&
                !legacyAt.startsWith(CloudTokenSecureVault.SEALED_PREFIX) &&
                !legacyRt.startsWith(CloudTokenSecureVault.SEALED_PREFIX)
            ) {
                val legacyOwner = runCatching {
                    val payload = java.util.Base64.getUrlDecoder().decode(legacyAt.split(".")[1])
                    org.json.JSONObject(String(payload, Charsets.UTF_8)).optString("sub")
                }.getOrNull()
                if (legacyOwner == identitySnapshot.cloudUserId) {
                    val sealedPair = runCatching {
                        cloudTokenVault.seal(legacyAt) to cloudTokenVault.seal(legacyRt)
                    }.getOrNull()
                    if (sealedPair != null) {
                        cloudIdentityMutex.withLock {
                            if (isCloudIdentitySnapshotCurrentLocked(identitySnapshot)) {
                                preferences.edit {
                                    if (it[CampusRepositoryPrefKeys.CLOUD_ACCESS_TOKEN] == legacyAt &&
                                        it[CampusRepositoryPrefKeys.CLOUD_REFRESH_TOKEN] == legacyRt
                                    ) {
                                        it[CampusRepositoryPrefKeys.CLOUD_ACCESS_TOKEN] = sealedPair.first
                                        it[CampusRepositoryPrefKeys.CLOUD_REFRESH_TOKEN] = sealedPair.second
                                    }
                                }
                            }
                        }
                        prefs = preferences.data.first()
                    }
                }
            }
            val storedAt = prefs[CampusRepositoryPrefKeys.CLOUD_ACCESS_TOKEN].orEmpty().let { cloudTokenVault.unseal(it) }
            val storedRt = cachedCloudRefreshToken.ifBlank {
                prefs[CampusRepositoryPrefKeys.CLOUD_REFRESH_TOKEN].orEmpty().let { cloudTokenVault.unseal(it) }
            }
            if (!forceRefresh && storedAt.isNotBlank() && isJwtNotExpired(storedAt, nowMs)) {
                cachedCloudAccessToken = storedAt
                cachedCloudRefreshToken = storedRt
                return@withLock storedAt
            }
            if (storedRt.isNotBlank()) {
                // 刷新发起前再做一次即时复验（持锁期间身份仍可能被世代推进失效）
                if (!isCloudIdentitySnapshotCurrent(identitySnapshot)) {
                    return@withLock ""
                }
                if (!studentNoStillExpected()) {
                    return@withLock ""
                }
                // 网络地址沿已验证 base：快照里的 apiBaseUrl 才是本次会话校验过的云端地址
                val verifiedBase = identitySnapshot.apiBaseUrl.takeIf { it.isNotBlank() }
                    ?: NetworkProxyConfig.normalizeCloudApiBaseUrl(prefs[CampusRepositoryPrefKeys.CLOUD_API_BASE_URL])
                val refreshed = withContext(kotlinx.coroutines.NonCancellable + Dispatchers.IO) {
                    val pair = CampusCloudOidcHelper.refreshCloudSession(
                        storedRt,
                        cloudBaseUrl = verifiedBase,
                        httpTransport = cloudHttpTransportForTest
                    )
                    if (pair != null) {
                        // 复验②（凭据写回前）：刷新往返期间切号/换址/换学号的，
                        // 旧会话 refresh 结果绝不写回当前凭据、绝不串 cache
                        val writeBackAllowed =
                            isCloudIdentitySnapshotCurrent(identitySnapshot) &&
                                studentNoStillExpected()
                        if (writeBackAllowed) {
                            cachedCloudAccessToken = pair.first
                            cachedCloudRefreshToken = pair.second
                            lastCloudTokenRefreshAtMs = System.currentTimeMillis()
                            val sealedAt = runCatching { cloudTokenVault.seal(pair.first) }.getOrNull()
                            val sealedRt = runCatching { cloudTokenVault.seal(pair.second) }.getOrNull()
                            if (sealedAt != null && sealedRt != null) {
                                preferences.edit {
                                    it[CampusRepositoryPrefKeys.CLOUD_ACCESS_TOKEN] = sealedAt
                                    it[CampusRepositoryPrefKeys.CLOUD_REFRESH_TOKEN] = sealedRt
                                }
                            }
                        }
                    }
                    pair
                }
                if (refreshed != null) {
                    // 复验③（返回后/重提前）：身份已变则令牌绝不交给旧会话调用方
                    if (!isCloudIdentitySnapshotCurrent(identitySnapshot)) {
                        return@withLock ""
                    }
                    if (!studentNoStillExpected()) {
                        return@withLock ""
                    }
                    return@withLock refreshed.first
                }
            }
            val candidate = cachedCloudAccessToken.ifBlank { storedAt }
            return@withLock if (candidate.isNotBlank() && isJwtNotExpired(candidate, nowMs)) candidate else ""
        }

    internal suspend fun isolateBookingPlansForStudentSwitch(previousStudentId: String, nowMs: Long) {
        val cleanPrevStu = previousStudentId.trim()
        bookingPlanStateMutex.withLock {
            database.withTransaction {
                val all = cloudAndParcelDao.getLibraryBookingPlansSnapshot()
                for (plan in all) {
                    if (plan.executionMode == BookingExecutionMode.CLOUD_HOSTED.wireName) {
                        if (plan.ownerStudentId?.trim() == cleanPrevStu) {
                            LibrarySeatAlarmSubsystem.cancelPlanAlarms(appContext, plan.id, plan.generation)
                            LibrarySeatAlarmSubsystem.cancelPlanNotifications(appContext, profileId, plan)
                        }
                        continue
                    }
                    val stampedOwner = plan.ownerStudentId?.trim()?.takeIf { it.isNotEmpty() }
                    if (stampedOwner.orEmpty() != cleanPrevStu) continue
                    LibrarySeatAlarmSubsystem.cancelPlanAlarms(appContext, plan.id, plan.generation)
                    LibrarySeatAlarmSubsystem.cancelPlanNotifications(appContext, profileId, plan)
                    when {
                        plan.status in setOf(
                            "CONFIRMED",
                            "DELEGATION_STOPPED_SCHOOL_CONFIRMED",
                            "SCHOOL_CANCELLED",
                            "CANCEL_RESULT_UNKNOWN",
                            "RESULT_UNKNOWN",
                            "DELEGATION_STOPPED_RESULT_UNKNOWN",
                            "FAILED",
                            "CANCELLED",
                            "EXPIRED",
                            "REMINDER_SENT"
                        ) -> {
                            if (plan.ownerStudentId != stampedOwner) {
                                cloudAndParcelDao.upsertLibraryBookingPlan(plan.copy(ownerStudentId = stampedOwner))
                            }
                        }
                        plan.status == "EXECUTING" || plan.fireStatus.startsWith("DISPATCH_INTENT") -> {
                            cloudAndParcelDao.upsertLibraryBookingPlan(
                                plan.copy(
                                    ownerStudentId = stampedOwner,
                                    status = "DELEGATION_STOPPED_RESULT_UNKNOWN",
                                    fireStatus = "DELEGATION_STOPPED_RESULT_UNKNOWN",
                                    generation = plan.generation + 1,
                                    stateVersion = plan.stateVersion + 1,
                                    remainingDays = 0,
                                    lastDiagnosticMessage = "已在任务派发期间切换学号（$stampedOwner），原任务已停止并保留待核对证据",
                                    updatedAtEpochMillis = nowMs
                                )
                            )
                        }
                        else -> {
                            cloudAndParcelDao.upsertLibraryBookingPlan(
                                plan.copy(
                                    ownerStudentId = stampedOwner,
                                    status = "CANCELLED",
                                    fireStatus = "CANCELLED",
                                    generation = plan.generation + 1,
                                    stateVersion = plan.stateVersion + 1,
                                    remainingDays = 0,
                                    lastDiagnosticMessage = "已切换学校学号，原学号（$stampedOwner）未派发的本机排队计划已安全停止",
                                    updatedAtEpochMillis = nowMs
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    /** 等待预约或令牌锁时不占另一把锁。网络调用发生在此屏障之外。 */
    private suspend fun <T> withCloudIdentityChangeLock(block: suspend () -> T): T {
        while (true) {
            bookingPlanStateMutex.withLock {
                if (cloudTokenMutex.tryLock()) {
                    try {
                        return cloudIdentityMutex.withLock { block() }
                    } finally {
                        cloudTokenMutex.unlock()
                    }
                }
            }
            cloudTokenMutex.withLock { }
        }
    }

    private suspend fun cloudIdentityChangeOwnerLocked(): CloudIdentityChangeOwner {
        val profileGeneration = checkNotNull(runtimePort.activeSessionGeneration) { "账号已切换，请在当前账号重新操作" }
        val binding = cloudAndParcelDao.getCloudIdentityBindingSnapshot()
        check(binding == null || binding.profileId == profileId) { "当前云端绑定不属于此档案" }
        val prefs = preferences.data.first()
        val generation = prefs[CampusRepositoryPrefKeys.CLOUD_IDENTITY_GENERATION] ?: 0L
        val session = binding?.let { cloudSessionFor(it, generation, prefs[CampusRepositoryPrefKeys.CLOUD_API_BASE_URL]) }
        val committed = binding != null && hasCommittedCloudBinding(binding, prefs, generation)
        val persistedAccess = prefs[CampusRepositoryPrefKeys.CLOUD_ACCESS_TOKEN].orEmpty()
        val currentAccessToken = cachedCloudAccessToken.ifBlank { cloudTokenVault.unseal(persistedAccess) }
        check(runtimePort.activeSessionGeneration == profileGeneration) { "账号已切换，请重新操作" }
        return CloudIdentityChangeOwner(
            profileGeneration,
            LibrarySeatCloudScope(profileId, generation, session),
            binding?.ssoIssuer,
            committed,
            currentAccessToken,
            persistedAccess
        )
    }

    private fun Preferences.unlinkAttempt(): CloudUnlinkAttempt? =
        this[CampusRepositoryPrefKeys.CLOUD_IDENTITY_UNLINK_ATTEMPT]?.let { CloudUnlinkAttempt.decode(it) }

    private fun logoutClient(session: CampusRepository.CloudIdentitySessionSnapshot): CloudLogoutClient =
        CampusCloudOidcHelper.logoutClient(session.apiBaseUrl, cloudHttpTransportForTest)

    private fun readCloudUnlinkPrecondition(owner: CloudIdentityChangeOwner): String {
        val session = owner.cloud.session
        if (session == null || !owner.bindingCommitted || !isJwtNotExpired(owner.accessToken)) {
            throw CloudLogoutException(CloudLogoutOutcome.AUTH_REQUIRED)
        }
        return logoutClient(session).readUnlinkPrecondition(
            owner.accessToken, session.cloudUserId, owner.issuer.orEmpty(), session.ssoSubject
        )
    }

    /** 捕获可供用户确认的原会话及服务端快照。准备操作只读取，不撤销授权。 */
    suspend fun prepareCloudUnlink(expectedCloudUserId: String): CloudUnlinkConfirmation = withContext(Dispatchers.IO) {
        val owner = withCloudIdentityChangeLock {
            val phase = preferences.data.first().unlinkAttempt()?.phase
            check(phase == null || phase == CloudUnlinkPhase.ENDED_UNVERIFIED) { "请先核验上次解绑结果" }
            cloudIdentityChangeOwnerLocked().also {
                check(it.cloud.session?.cloudUserId == expectedCloudUserId) { "云端账号已变化，请重新操作" }
            }
        }
        val precondition = readCloudUnlinkPrecondition(owner)
        withCloudIdentityChangeLock {
            check(cloudIdentityChangeOwnerLocked() == owner) { "云端会话已变化，请重新读取授权状态" }
        }
        CloudUnlinkConfirmation(owner, precondition)
    }

    // 登录发起、浏览器待办及绑定提交与擦除共用屏障。不能在锁内等待登录或退出的网络回包。
    private suspend fun <T : Any> withLoginAccess(
        start: ProfileDataWipeState = runtimePort.wiper.wipeState.value,
        block: suspend () -> T
    ): T {
        val wiper = runtimePort.wiper
        if (!start.allowsAccess) throw CloudLoginSupersededException()
        return wiper.withProfileDataAccess(start.generation, requireConfiguration = false, block = block)
            ?: throw CloudLoginSupersededException()
    }

    suspend fun captureCloudLoginScope(): CloudLoginScope = withLoginAccess {
        withCloudIdentityChangeLock {
            reconcileCloudBookingReminderCleanupLocked()
            cloudLoginScopeLocked() ?: throw CloudLoginSupersededException()
        }
    }

    /** 浏览器回跳在发布导航前核对世代。回调只提交同步的本机 UI 状态。 */
    suspend fun withCurrentCloudLoginScope(expected: CloudLoginScope, publish: () -> Unit): Boolean =
        try {
            withLoginAccess {
                cloudIdentityMutex.withLock {
                    val current = try {
                        cloudLoginScopeLocked()
                    } catch (_: IOException) {
                        return@withLock false
                    }
                    if (current != expected) return@withLock false
                    publish()
                    true
                }
            }
        } catch (_: CloudLoginSupersededException) {
            false
        }

    private suspend fun cloudLoginScopeLocked(): CloudLoginScope? {
        val session = runtimePort.activeSessionGeneration ?: return null
        val prefs = preferences.data.first()
        // Room 已换绑但发布尚未完成时，持久世代可能相同。只有从当前恢复状态发起的登录才仍有效。
        val recovery = prefs[CampusRepositoryPrefKeys.CLOUD_IDENTITY_COMMIT_PENDING]?.let { generation ->
            val binding = cloudAndParcelDao.getCloudIdentityBindingSnapshot()
            cloudUnlinkDigest(generation, binding?.cloudUserId, binding?.ssoSubject, binding?.updatedAtEpochMillis)
        }
        if (runtimePort.activeSessionGeneration != session) return null
        return CloudLoginScope(profileId, session, prefs[CampusRepositoryPrefKeys.CLOUD_IDENTITY_GENERATION] ?: 0L, recovery)
    }

    suspend fun saveVerifiedXpeachCloudAccount(
        profile: XpeachCloudAccountProfile,
        expectedLogin: CloudLoginScope? = null
    ): CloudIdentityBindingEntity {
        val start = runtimePort.wiper.wipeState.value
        return withContext(Dispatchers.IO) {
            val (before, saved) = withLoginAccess(start) {
                val owner = withCloudIdentityChangeLock {
                    reconcileCloudBookingReminderCleanupLocked()
                    if (expectedLogin != null && cloudLoginScopeLocked() != expectedLogin) throw CloudLoginSupersededException()
                    cloudIdentityChangeOwnerLocked()
                }
                owner to checkNotNull(commitCloudIdentityChange(owner, profile))
            }
            runtimePort.launchCloudSync()
            val previous = before.cloud.session
            if (previous != null && previous.cloudUserId != saved.cloudUserId && before.bindingCommitted &&
                before.accessToken.isNotBlank() && isJwtNotExpired(before.accessToken)
            ) {
                // 普通换号只释放离开的会话族。服务回包不参与新绑定提交，也无法确认旧云端任务已撤回。
                logoutClient(previous).logoutDevice(before.accessToken, previous.cloudUserId)
            }
            val installed = snapshotCloudIdentitySession()
            if (runtimePort.wiper.wipeState.value != start || runtimePort.activeSessionGeneration != before.profileSessionGeneration ||
                installed == null || installed.generation != before.cloud.generation + 1L || installed.cloudUserId != saved.cloudUserId ||
                installed.ssoSubject != saved.ssoSubject
            ) throw CloudLoginSupersededException()
            saved
        }
    }

    suspend fun unlinkXpeachCloudAccountAndRevokeCloudPlans(confirmation: CloudUnlinkConfirmation): CloudUnlinkResult =
        withContext(Dispatchers.IO) {
            unlinkRequestMutex.withLock {
                val before = confirmation.owner
                val session = checkNotNull(before.cloud.session)
                val attempt = CloudUnlinkAttempt(
                    session.generation, session.cloudUserId, before.unlinkOwnerDigest(),
                    cloudUnlinkDigest(confirmation.precondition), CloudUnlinkPhase.REQUESTED
                )
                val prepared = withCloudIdentityChangeLock {
                    if (cloudIdentityChangeOwnerLocked() != before || !confirmation.submitted.compareAndSet(false, true)) {
                        return@withCloudIdentityChangeLock CloudUnlinkResult.SESSION_CHANGED
                    }
                    if (!isJwtNotExpired(before.accessToken)) return@withCloudIdentityChangeLock CloudUnlinkResult.AUTH_REQUIRED
                    val phase = preferences.data.first().unlinkAttempt()?.phase
                    if (phase != null && phase != CloudUnlinkPhase.ENDED_UNVERIFIED) {
                        return@withCloudIdentityChangeLock CloudUnlinkResult.PENDING_VERIFICATION
                    }
                    preferences.edit { it[CampusRepositoryPrefKeys.CLOUD_IDENTITY_UNLINK_ATTEMPT] = attempt.encode() }
                    null
                }
                if (prepared != null) return@withLock prepared
                withContext(NonCancellable) {
                    val outcome = logoutClient(session).unlinkAll(before.accessToken, session.cloudUserId, confirmation.precondition)
                    if (outcome == CloudLogoutOutcome.CONFIRMED) {
                        val confirmed = attempt.copy(phase = CloudUnlinkPhase.ACKNOWLEDGED)
                        withCloudIdentityChangeLock { replaceUnlinkAttemptLocked(attempt, confirmed) }
                        finishConfirmedCloudUnlink(confirmed, before)
                    } else {
                        if (outcome != CloudLogoutOutcome.UNKNOWN) {
                            withCloudIdentityChangeLock { replaceUnlinkAttemptLocked(attempt, null) }
                        }
                        when (outcome) {
                            CloudLogoutOutcome.AUTH_REQUIRED -> CloudUnlinkResult.AUTH_REQUIRED
                            CloudLogoutOutcome.CONFLICT -> CloudUnlinkResult.NEEDS_CONFIRMATION
                            CloudLogoutOutcome.REJECTED -> CloudUnlinkResult.REJECTED
                            else -> CloudUnlinkResult.PENDING_VERIFICATION
                        }
                    }
                }
            }
        }

    /** 核验只以原会话读取。原会话失效时保留未知证据，新的解绑必须重新确认。 */
    suspend fun verifyPendingCloudUnlink(): CloudUnlinkResult = withContext(Dispatchers.IO) {
        unlinkRequestMutex.withLock {
            val attempt = preferences.data.first().unlinkAttempt()
            if (attempt == null || attempt.phase == CloudUnlinkPhase.ENDED_UNVERIFIED) {
                return@withLock CloudUnlinkResult.ENDED_UNVERIFIED
            }
            if (attempt.phase == CloudUnlinkPhase.ACKNOWLEDGED) return@withLock finishConfirmedCloudUnlink(attempt)
            val owner = withCloudIdentityChangeLock { cloudIdentityChangeOwnerLocked() }
            val observed = runCatching {
                check(owner.unlinkOwnerDigest() == attempt.ownerDigest)
                readCloudUnlinkPrecondition(owner)
            }
            if ((observed.exceptionOrNull() as? CloudLogoutException)?.outcome == CloudLogoutOutcome.UNKNOWN) {
                return@withLock CloudUnlinkResult.PENDING_VERIFICATION
            }
            withCloudIdentityChangeLock {
                val snapshot = observed.getOrNull()
                replaceUnlinkAttemptLocked(attempt, attempt.copy(phase = CloudUnlinkPhase.ENDED_UNVERIFIED))
                if (cloudIdentityChangeOwnerLocked() != owner) return@withCloudIdentityChangeLock CloudUnlinkResult.SESSION_CHANGED
                when {
                    snapshot == null -> CloudUnlinkResult.ENDED_UNVERIFIED
                    cloudUnlinkDigest(snapshot) == attempt.confirmationDigest -> CloudUnlinkResult.SESSION_STILL_ACTIVE
                    else -> CloudUnlinkResult.NEEDS_CONFIRMATION
                }
            }
        }
    }

    private suspend fun replaceUnlinkAttemptLocked(expected: CloudUnlinkAttempt, next: CloudUnlinkAttempt?) {
        preferences.edit {
            if (it.unlinkAttempt() != expected) return@edit
            if (next == null) it.remove(CampusRepositoryPrefKeys.CLOUD_IDENTITY_UNLINK_ATTEMPT)
            else it[CampusRepositoryPrefKeys.CLOUD_IDENTITY_UNLINK_ATTEMPT] = next.encode()
        }
    }

    private suspend fun finishConfirmedCloudUnlink(
        attempt: CloudUnlinkAttempt,
        originalOwner: CloudIdentityChangeOwner? = null
    ): CloudUnlinkResult {
        val owner = withCloudIdentityChangeLock {
            reconcileCloudBookingReminderCleanupLocked()
            val prefs = preferences.data.first()
            if (prefs.unlinkAttempt() != attempt || runtimePort.activeSessionGeneration == null) return@withCloudIdentityChangeLock null
            val current = cloudIdentityChangeOwnerLocked()
            val roomAlreadyCommitted = current.cloud.session == null && current.cloud.generation == attempt.generation &&
                prefs[CampusRepositoryPrefKeys.CLOUD_IDENTITY_COMMIT_PENDING] == attempt.generation
            if (!roomAlreadyCommitted && current.unlinkOwnerDigest() != attempt.ownerDigest) {
                replaceUnlinkAttemptLocked(attempt, null)
                return@withCloudIdentityChangeLock null
            }
            if (originalOwner != null && current != originalOwner) {
                return@withCloudIdentityChangeLock null
            }
            current
        } ?: return CloudUnlinkResult.SESSION_CHANGED
        commitCloudIdentityChange(owner, null, confirmedUnlink = attempt)
        return CloudUnlinkResult.COMPLETED
    }

    private companion object {
        val cloudUnlinkRequestLocks = ConcurrentHashMap<String, Mutex>()
    }

    private suspend fun commitCloudIdentityChange(
        expected: CloudIdentityChangeOwner,
        nextProfile: XpeachCloudAccountProfile?,
        confirmedUnlink: CloudUnlinkAttempt? = null
    ): CloudIdentityBindingEntity? = withCloudIdentityChangeLock {
        check(nextProfile != null || confirmedUnlink != null)
        val current = cloudIdentityChangeOwnerLocked()
        check(current == expected && runtimePort.activeSessionGeneration == expected.profileSessionGeneration) {
            "云端账号或会话已变化，请重新操作"
        }
        val oldPrefs = preferences.data.first()
        if (confirmedUnlink != null) {
            check(oldPrefs.unlinkAttempt() == confirmedUnlink) { "解绑回执已变化，请重新核验" }
        }
        val previousBinding = cloudAndParcelDao.getCloudIdentityBindingSnapshot()
        val now = maxOf(System.currentTimeMillis(), (previousBinding?.updatedAtEpochMillis ?: 0L) + 1L)
        val nextGeneration = current.cloud.generation + 1L
        val previousUser = current.cloud.session?.cloudUserId ?: confirmedUnlink?.cloudUserId
        val roomAlreadyCommitted = confirmedUnlink != null && current.cloud.session == null &&
            oldPrefs[CampusRepositoryPrefKeys.CLOUD_IDENTITY_COMMIT_PENDING] == current.cloud.generation
        val switching = nextProfile == null || previousUser != nextProfile.cloudUserId
        val resetCredentials = switching || !current.bindingCommitted
        val binding = nextProfile?.let { profile ->
            CloudIdentityBindingEntity(
                profileId = profileId, cloudUserId = profile.cloudUserId,
                ssoIssuer = profile.ssoIssuer, ssoSubject = profile.ssoSubject,
                displayName = profile.displayName.trim().ifBlank { profile.ssoSubject },
                peachBalanceMicropeach = profile.peachBalanceMicropeach, holdSupported = profile.holdSupported,
                linkedAtEpochMillis = profile.linkedAtEpochMillis, updatedAtEpochMillis = now
            )
        }
        val sealedAccess = nextProfile?.accessToken?.takeIf(String::isNotBlank)?.let { cloudTokenVault.seal(it) }
        val sealedRefresh = nextProfile?.refreshToken?.takeIf(String::isNotBlank)?.let { cloudTokenVault.seal(it) }
        runtimePort.wipeCommunityCacheForCloudIdentityChange()
        check(runtimePort.activeSessionGeneration == current.profileSessionGeneration) { "账号已切换，请重新操作" }

        // 先封闭读取，再提交预约行和绑定。只有 Room 提交成功才能发布新凭据和新世代。
        withContext(NonCancellable) {
            librarySeatCloudGeneration.value = null
            val rearm = try {
                if (roomAlreadyCommitted) emptyList() else commitCloudBookingRows(
                    current, previousBinding, binding, switching, confirmedUnlink == null && current.bindingCommitted, now
                )
            } catch (failure: Exception) {
                runCatching {
                    reconcileCloudBookingReminderCleanupLocked()
                    if (!preferences.data.first().hasPendingCloudIdentityChange()) {
                        librarySeatCloudGeneration.value = current.cloud.generation
                    }
                }.onFailure(failure::addSuppressed)
                throw failure
            }
            reconcileCloudBookingReminderCleanupLocked()
            preferences.edit { prefs ->
                check(prefs[CampusRepositoryPrefKeys.CLOUD_IDENTITY_COMMIT_PENDING] == current.cloud.generation)
                check(prefs[CampusRepositoryPrefKeys.CLOUD_BOOKING_REMINDER_CLEANUP] == null)
                if (resetCredentials) prefs.clearDepartedCloudPreferences()
                if (sealedAccess != null) prefs[CampusRepositoryPrefKeys.CLOUD_ACCESS_TOKEN] = sealedAccess
                if (sealedRefresh != null) prefs[CampusRepositoryPrefKeys.CLOUD_REFRESH_TOKEN] = sealedRefresh
                prefs.writeCloudGeneration(nextGeneration, binding?.cloudUserId ?: previousUser, binding == null)
                prefs.remove(CampusRepositoryPrefKeys.CLOUD_IDENTITY_COMMIT_PENDING)
                if (confirmedUnlink != null) prefs.remove(CampusRepositoryPrefKeys.CLOUD_IDENTITY_UNLINK_ATTEMPT)
            }
            if (resetCredentials) clearCachedCloudTokensLocked()
            if (sealedAccess != null) {
                cachedCloudAccessToken = checkNotNull(nextProfile).accessToken
                lastCloudTokenRefreshAtMs = now
            }
            if (sealedRefresh != null) cachedCloudRefreshToken = checkNotNull(nextProfile).refreshToken
            if (runtimePort.activeSessionGeneration == current.profileSessionGeneration) {
                for (plan in rearm) {
                    LibrarySeatAlarmSubsystem.schedulePlanAlarms(appContext, plan, profileId, current.profileSessionGeneration)
                }
            }
            librarySeatCloudGeneration.value = nextGeneration
            binding
        }
    }

    private suspend fun commitCloudBookingRows(
        current: CloudIdentityChangeOwner,
        previousBinding: CloudIdentityBindingEntity?,
        binding: CloudIdentityBindingEntity?,
        switching: Boolean,
        restoreOnRollback: Boolean,
        now: Long
    ): List<LibraryBookingPlanEntity> = database.withTransaction {
        val oldPlans = previousBinding?.let { previous ->
            cloudAndParcelDao.getLibraryBookingPlansSnapshot().filter { it.ownerCloudUserId?.trim() == previous.cloudUserId.trim() }
        }.orEmpty()
        val cancellations = mutableListOf<BookingReminderCancellation>()
        val rearm = mutableListOf<LibraryBookingPlanEntity>()
        for (original in oldPlans) {
            val ownedByCloud = original.executionMode == BookingExecutionMode.CLOUD_HOSTED.wireName
            if (!switching && (ownedByCloud || !original.isAwaitingBookingStage())) continue
            val alreadyPosted = !switching && original.isBookingReminderPending() &&
                LibraryBookingTripleScheduleStrictSeam.isFireWindowDue(original, original.updatedAtEpochMillis) &&
                LibrarySeatAlarmSubsystem.hasActiveFireReminder(appContext, profileId, original)
            cancellations += LibrarySeatAlarmSubsystem.reminderCancellation(original, keepNotification = alreadyPosted)
            when {
                alreadyPosted -> {
                    val acknowledged = cloudAndParcelDao.recordBookingReminderDelivery(original, now)
                    if (acknowledged.generation != original.generation) rearm += acknowledged
                }
                ownedByCloud -> persistDepartedCloudPlan(original, binding == null, now)
                original.isAwaitingBookingStage() -> {
                    val rotated = original.copy(generation = original.generation + 1, stateVersion = original.stateVersion + 1)
                    cloudAndParcelDao.upsertLibraryBookingPlan(rotated)
                    if (!switching) rearm += rotated
                }
            }
        }
        val cleanup = CloudBookingReminderCleanup(
            current.cloud.generation, previousBinding.reminderBindingStamp(), binding.reminderBindingStamp(),
            restoreOnRollback, cancellations
        )
        // 在数据库事务结束前保存待办，但只在核实 Room 落盘后触碰系统通知或闹钟。
        preferences.edit {
            it[CampusRepositoryPrefKeys.CLOUD_IDENTITY_COMMIT_PENDING] = current.cloud.generation
            it[CampusRepositoryPrefKeys.CLOUD_BOOKING_REMINDER_CLEANUP] = cleanup.encode()
        }
        if (binding == null) cloudAndParcelDao.clearCloudIdentityBinding()
        else cloudAndParcelDao.upsertCloudIdentityBinding(binding)
        rearm
    }

    private fun MutablePreferences.clearDepartedCloudPreferences() {
        remove(CampusRepositoryPrefKeys.CLOUD_ACCESS_TOKEN)
        remove(CampusRepositoryPrefKeys.CLOUD_REFRESH_TOKEN)
        remove(CampusRepositoryPrefKeys.MOMENTS_MY_POST_IDS)
        remove(CampusRepositoryPrefKeys.MOMENTS_MY_BOOK_IDS)
        remove(CampusRepositoryPrefKeys.MOMENTS_MY_TAG_CODES)
        remove(CampusRepositoryPrefKeys.MOMENTS_FAVORITE_POST_IDS)
        remove(CampusRepositoryPrefKeys.MOMENTS_FAVORITE_BOOK_IDS)
        val rawMoments = this[CampusRepositoryPrefKeys.CLOUD_MOMENTS_SNAPSHOT_JSON]
        if (rawMoments.isNullOrBlank()) return
        val parsed = CampusCloudOidcHelper.parseMomentsSnapshotJsonString(rawMoments) ?: return
        val scrubbed = CampusCloudOidcHelper.sanitizeMomentsSnapshotForViewerReset(parsed)
        this[CampusRepositoryPrefKeys.CLOUD_MOMENTS_SNAPSHOT_JSON] =
            CampusCloudOidcHelper.encodeMomentsSnapshotJsonString(scrubbed)
    }

    private suspend fun persistDepartedCloudPlan(
        plan: LibraryBookingPlanEntity,
        unlink: Boolean,
        now: Long
    ) {
        val owner = checkNotNull(plan.ownerCloudUserId).trim()
        if (plan.status in setOf(
                "CONFIRMED", "DELEGATION_STOPPED_SCHOOL_CONFIRMED", "SCHOOL_CANCELLED", "CANCEL_RESULT_UNKNOWN",
                "RESULT_UNKNOWN", "DELEGATION_STOPPED_RESULT_UNKNOWN", "FAILED", "CANCELLED", "EXPIRED"
            )
        ) {
            if (plan.ownerCloudUserId != owner) cloudAndParcelDao.upsertLibraryBookingPlan(plan.copy(ownerCloudUserId = owner))
            return
        }
        val (status, message) = when {
            plan.status == "EXECUTING" || plan.fireStatus.startsWith("DISPATCH_INTENT") ->
                "DELEGATION_STOPPED_RESULT_UNKNOWN" to if (unlink) {
                    "已在任务派发后退出云端账号，结果待核对（核实前禁止同日重复提交）"
                } else {
                    "切换云端账号时该任务正在派发或待核对，已保留原账号（$owner）证据供追溯"
                }
            !unlink && !plan.cloudJobId.isNullOrBlank() && !plan.cloudJobId.startsWith("cjob_") ->
                "DELEGATION_STOPPED_RESULT_UNKNOWN" to "已切换云端账号：原账号排队任务的停止情况尚未确认，已保留待核对记录"
            else -> "CANCELLED" to if (unlink) {
                "已解绑 XPEACH 账号并撤回未执行的云端托管授权"
            } else {
                "已切换云端账号，原账号未派发的排队计划已停止"
            }
        }
        cloudAndParcelDao.upsertLibraryBookingPlan(plan.copy(
            ownerCloudUserId = owner, status = status, fireStatus = status,
            generation = plan.generation + 1, stateVersion = plan.stateVersion + 1, remainingDays = 0,
            lastDiagnosticMessage = message, updatedAtEpochMillis = now
        ))
    }

    suspend fun refreshXpeachWalletBalance(): Double? = withContext(Dispatchers.IO) {
        val syncRes = syncWithCampusCloud().getOrNull()
        if (syncRes != null) {
            return@withContext syncRes.peachBalance
        }
        val identitySession = snapshotCloudIdentitySession() ?: return@withContext null
        val cloudBaseUrl = identitySession.apiBaseUrl
        var token = resolveValidCloudAccessToken(forceRefresh = false)
        if (token.isBlank()) return@withContext null
        var livePeach = CampusCloudOidcHelper.fetchLivePeachBalance(
            accessToken = token,
            cloudBaseUrl = cloudBaseUrl,
            httpTransport = cloudHttpTransportForTest
        )
        if (livePeach == null) {
            token = resolveValidCloudAccessToken(forceRefresh = true, failedAccessToken = token)
            if (token.isNotBlank()) {
                livePeach = CampusCloudOidcHelper.fetchLivePeachBalance(
                    accessToken = token,
                    cloudBaseUrl = cloudBaseUrl,
                    httpTransport = cloudHttpTransportForTest
                )
            }
        }
        if (livePeach == null) return@withContext null
        // 世代守卫写回：请求期间解绑/换号/同号重登/换 base-url 一律丢弃响应，
        // 绝不 upsert 旧 binding.copy 行（那会覆盖新账号绑定或复活已解绑账号）
        writeBackCloudBindingIfCurrent(
            snapshot = identitySession,
            newPeachBalanceMicropeach = kotlin.math.round(livePeach * 10_000.0).toLong()
        )
        livePeach
    }

    /** 调度只认当前 Profile 的学号绑定，失效凭据与离线无学号身份须分开处理。 */
    internal suspend fun <T> withBookingStudentId(block: suspend (String?) -> T): T =
        withBookingCredential { _, studentId -> block(studentId) }

    private suspend fun <T> withBookingCredential(block: suspend (String?, String?) -> T): T =
        academicCredentialMutex.withLock {
            val prefs = preferences.data.first()
            val accountId = prefs[CampusRepositoryPrefKeys.ACADEMIC_CREDENTIAL_ACCOUNT_ID]
            val studentId = if (accountId == null) {
                prefs[CampusRepositoryPrefKeys.LEGACY_SAVED_STUDENT_ID]?.trim().orEmpty()
            } else {
                (academicCredentialVault.read(academicCredentialScope(accountId)) as? AcademicCredentialReadResult.Available)
                    ?.credentials?.use { it.studentId.trim().takeIf(String::isNotEmpty) }
            }
            block(accountId, studentId)
        }

    /** 网络请求前后各取一次所有权。落库与学号变更、云身份变更及擦除共享锁。 */
    internal suspend fun <T> withBookingOperationOwner(
        sessionGeneration: () -> Long?,
        block: suspend (LibraryBookingOwner?) -> T
    ): T = withBookingCredential { accountId, studentId ->
        bookingPlanStateMutex.withLock {
            val session = sessionGeneration()
            val owner = if (studentId == null || session == null) null else cloudIdentityMutex.withLock {
                val prefs = preferences.data.first()
                val generation = prefs[CampusRepositoryPrefKeys.CLOUD_IDENTITY_GENERATION] ?: 0L
                val cloudSession = snapshotCloudIdentitySessionLocked(generation, prefs)
                if (cloudSession != null && cloudSession.profileId != profileId) null
                else LibraryBookingOwner(profileId, session, accountId, studentId, generation, cloudSession)
            }
            block(owner)
        }
    }

    /** 调用者持有预约所有权锁。仅已通过校方学号核验的凭据能读取预约页。 */
    internal fun isLibrarySeatPageSchoolOwnerConfirmed(owner: LibrarySeatSessionOwner): Boolean =
        librarySeatRepository.confirmedSessionOwners.value == owner

    internal suspend fun buildDelegatedCredentialBundle(): Pair<String?, String?> =
        academicCredentialMutex.withLock {
            val prefs = preferences.data.first()
            val accountId = prefs[CampusRepositoryPrefKeys.ACADEMIC_CREDENTIAL_ACCOUNT_ID]
            val credentials = accountId?.let { academicCredentialVault.read(academicCredentialScope(it)) }
                as? AcademicCredentialReadResult.Available
            if (credentials != null && accountId != null) {
                credentials.credentials.use { credential ->
                    val student = credential.studentId.trim()
                    val library = librarySeatRepository.readCachedSessionForCredentialLocked(accountId, student)
                        .takeUnless { prefs[CampusRepositoryPrefKeys.ACADEMIC_REAUTH_REQUIRED] == true }
                    student to org.json.JSONObject()
                        .put("student_no", student)
                        .put("password", credential.passwordPlain)
                        .put("raw_token", library?.rawToken.orEmpty())
                        .put("cas_tgc", library?.casTgcCookie.orEmpty())
                        .put("cas_jsessionid", library?.casJsessionId.orEmpty())
                        .toString()
                }
            } else {
                val legacyStudent = prefs[CampusRepositoryPrefKeys.LEGACY_SAVED_STUDENT_ID]
                    ?.trim()?.takeIf(String::isNotEmpty) ?: return@withLock null to null
                legacyStudent to org.json.JSONObject()
                    .put("student_no", legacyStudent).put("password", "")
                    .put("raw_token", "").put("cas_tgc", "").put("cas_jsessionid", "")
                    .toString()
            }
        }

    internal fun doesCloudPlanBelongToActiveAccount(
        plan: LibraryBookingPlanEntity,
        activeCloudUserId: String?,
        activeStudentNo: String?
    ): Boolean {
        val cleanActiveCloud = activeCloudUserId?.trim().orEmpty()
        if (cleanActiveCloud.isEmpty()) return false
        val planCloud = plan.ownerCloudUserId?.trim().orEmpty()
        if (planCloud.isEmpty() || planCloud != cleanActiveCloud) return false
        val cleanActiveStu = activeStudentNo?.trim().orEmpty()
        val planStu = plan.ownerStudentId?.trim().orEmpty()
        if (cleanActiveStu.isNotEmpty()) {
            // 当前已明确登录某学号 B：仅明确归属学号 B 的云任务属于当前活跃身份；A 的任务与未知学号归属任务一律隔离！
            return planStu.isNotEmpty() && planStu == cleanActiveStu
        }
        return planStu.isEmpty()
    }

    internal fun isUnattributedLegacyBookingPlan(plan: LibraryBookingPlanEntity): Boolean {
        return if (plan.executionMode == BookingExecutionMode.CLOUD_HOSTED.wireName) {
            plan.ownerCloudUserId.isNullOrBlank() || plan.ownerStudentId.isNullOrBlank()
        } else {
            plan.ownerStudentId.isNullOrBlank()
        }
    }

    internal fun isBookingPlanVisibleToIdentity(
        plan: LibraryBookingPlanEntity,
        activeCloudUserId: String?,
        activeStudentId: String?
    ): Boolean {
        val cleanActiveCloud = activeCloudUserId?.trim().orEmpty()
        val cleanActiveStudent = activeStudentId?.trim().orEmpty()
        if (plan.executionMode == BookingExecutionMode.CLOUD_HOSTED.wireName) {
            val planOwnerCloud = plan.ownerCloudUserId?.trim().orEmpty()
            val planOwnerStu = plan.ownerStudentId?.trim().orEmpty()
            return when {
                cleanActiveCloud.isNotEmpty() -> {
                    // 已登录当前云端账号：若同时已登录学号 B，严禁将未知学号归属（planOwnerStu 为空）或学号 A 的记录展示为 B 的计划！
                    planOwnerCloud.isNotEmpty() &&
                        planOwnerCloud == cleanActiveCloud &&
                        (cleanActiveStudent.isEmpty() || (planOwnerStu.isNotEmpty() && planOwnerStu == cleanActiveStudent))
                }
                // 未登录云端账号时：若已登录某学号则仅展示明确匹配该学号的证据记录；若完全未登录则保留展示本机待核对/已确认证据
                else -> {
                    val studentMatchesWhenLoggedOutOfCloud = if (cleanActiveStudent.isNotEmpty()) {
                        planOwnerStu.isNotEmpty() && planOwnerStu == cleanActiveStudent
                    } else {
                        true
                    }
                    studentMatchesWhenLoggedOutOfCloud && (
                        plan.status in setOf(
                            "CONFIRMED",
                            "DELEGATION_STOPPED_SCHOOL_CONFIRMED",
                            "RESULT_UNKNOWN",
                            "DELEGATION_STOPPED_RESULT_UNKNOWN",
                            "CANCEL_RESULT_UNKNOWN",
                            "SCHOOL_CANCELLED"
                        ) || !plan.externalBookingId.isNullOrBlank() || !plan.evidenceSha256.isNullOrBlank()
                    )
                }
            }
        }
        val planOwnerStu = plan.ownerStudentId?.trim().orEmpty()
        return if (cleanActiveStudent.isNotEmpty()) {
            // 已登录本地学号 B：严禁将未知归属（空 ownerStudentId）旧记录展示为 B 的计划！
            planOwnerStu.isNotEmpty() && planOwnerStu == cleanActiveStudent
        } else {
            planOwnerStu.isEmpty() ||
                plan.status in setOf(
                    "CONFIRMED",
                    "DELEGATION_STOPPED_SCHOOL_CONFIRMED",
                    "RESULT_UNKNOWN",
                    "DELEGATION_STOPPED_RESULT_UNKNOWN",
                    "CANCEL_RESULT_UNKNOWN",
                    "SCHOOL_CANCELLED"
                ) || !plan.externalBookingId.isNullOrBlank() || !plan.evidenceSha256.isNullOrBlank()
        }
    }

    internal fun isSamePersonBookingConflictCandidate(
        candidate: LibraryBookingPlanEntity,
        targetLocalDate: String,
        activeCloudUserId: String?,
        activeStudentNo: String?,
        excludePlanId: String? = null
    ): Boolean {
        if (excludePlanId != null && candidate.id == excludePlanId) return false
        if (candidate.targetLocalDate != targetLocalDate) return false
        if (candidate.status in setOf("CANCELLED", "FAILED", "EXPIRED", "SCHOOL_CANCELLED", "REMINDER_SENT")) {
            return false
        }
        val cleanActiveStu = activeStudentNo?.trim().orEmpty()
        val candStu = candidate.ownerStudentId?.trim().orEmpty()
        val cleanActiveCloud = activeCloudUserId?.trim().orEmpty()
        val candCloud = candidate.ownerCloudUserId?.trim().orEmpty()

        // 1. 两侧均有明确学号：同一学号（哪怕跨不同云账号）严格防重；不同学号严格隔离不误阻！
        if (cleanActiveStu.isNotEmpty() && candStu.isNotEmpty()) {
            return cleanActiveStu == candStu
        }
        // 2. 两侧均有明确云账号：同一云账号防重；不同云账号隔离不误阻！
        if (cleanActiveCloud.isNotEmpty() && candCloud.isNotEmpty()) {
            return cleanActiveCloud == candCloud
        }
        // 3. 当前与候选记录均未写入学号，且候选为本机非云端任务（同设备未绑学号时的在途/排队本机计划）：必须防重阻断！
        if (cleanActiveStu.isEmpty() &&
            candStu.isEmpty() &&
            candCloud.isEmpty() &&
            candidate.executionMode != BookingExecutionMode.CLOUD_HOSTED.wireName
        ) {
            return true
        }
        // 4. 完全退出云账号且未切换为其他学号时（例如仅解绑 XPeach 云账号后尝试同日改建本机抢座）：保留对本机可见已确认/待核对记录的同日防重！
        if (cleanActiveCloud.isEmpty() && cleanActiveStu.isEmpty()) {
            return isBookingPlanVisibleToIdentity(candidate, null, "")
        }
        return false
    }

}
