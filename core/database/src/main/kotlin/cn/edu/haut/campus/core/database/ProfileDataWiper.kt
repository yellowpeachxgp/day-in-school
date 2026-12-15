package cn.edu.haut.campus.core.database

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.room.withTransaction
import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper
import cn.edu.haut.campus.core.campusservices.ParcelLifecycleStatus
import cn.edu.haut.campus.core.campusservices.cleanNullLiteral
import cn.edu.haut.campus.core.campusservices.cleanNullableLiteral
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

enum class ProfileDataWipePhase { IDLE, WIPING, SUCCEEDED, FAILED, CANCELLED }

data class ProfileDataWipeState(val generation: Long, val phase: ProfileDataWipePhase) {
    val allowsAccess: Boolean
        get() = phase == ProfileDataWipePhase.IDLE || phase == ProfileDataWipePhase.SUCCEEDED
}

/**
 * W0-05 个人数据生命周期编排器。
 * 启动 null-literal 清洗从 CampusRepository 兼容门面逐字迁入；后续全量擦除继续归入本类。
 */
class ProfileDataWiper internal constructor(
    private val appContext: Context,
    private val accountProfileId: String,
    private val database: HautDatabase,
    private val preferences: DataStore<Preferences>,
    private val dao: CampusDao,
    private val reminderDao: ReminderDao,
    private val utilityAndFocusDao: UtilityAndFocusDao,
    private val cloudAndParcelDao: CloudAndParcelDao,
    private val academicCredentialVault: AcademicCredentialVault,
    private val academicCredentialMutex: Mutex,
    private val cloudIdentityMutex: Mutex,
    private val cloudTokenMutex: Mutex,
    private val bookingPlanStateMutex: Mutex,
    private val cloudIdentityRepository: CloudIdentityRepository,
    private val syncOrchestrator: SyncOrchestrator,
    private val librarySeatRepository: LibrarySeatRepository
) {
    private val vaultDao = database.vaultDao()
    private val automationDao = database.automationDao()
    private val inboxDao = database.inboxDao()
    private val beforeWipeHooks = ConcurrentHashMap<String, suspend () -> Unit>()
    private val profileDataAccessMutex = Mutex()
    private val mutableWipeState = MutableStateFlow(ProfileDataWipeState(0, ProfileDataWipePhase.IDLE))
    val wipeState = mutableWipeState.asStateFlow()

    /** 驱动当前 Profile 的页面授权刷新；真正接纳与操作仍须持有擦除屏障。 */
    val configuredAccessChanges = preferences.data.map { prefs ->
        allowsPersistedAccess(prefs) && prefs[CampusRepositoryPrefKeys.ONBOARDING_COMPLETED] == true
    }.distinctUntilChanged()

    /** 空值表示许可已撤销或擦除未完成；false 表示仍需用户确认配置。 */
    suspend fun isConfiguredForShare(generation: Long): Boolean? =
        withAvailableProfileData(generation) { it[CampusRepositoryPrefKeys.ONBOARDING_COMPLETED] == true }

    /** 由会话持有方调用，锁序为会话 → 擦除屏障 → Room 事务。 */
    suspend fun <T> withProfileDataAccess(
        generation: Long,
        requireConfiguration: Boolean,
        block: suspend () -> T
    ): T? = withAvailableProfileData(generation) {
        if (!requireConfiguration || it[CampusRepositoryPrefKeys.ONBOARDING_COMPLETED] == true) block() else null
    }

    private suspend fun <T> withAvailableProfileData(
        generation: Long,
        block: suspend (Preferences) -> T
    ): T? = profileDataAccessMutex.withLock {
        val state = wipeState.value
        if (!state.allowsAccess || state.generation != generation) return@withLock null
        val prefs = preferences.data.first()
        if (!allowsPersistedAccess(prefs)) return@withLock null
        block(prefs)
    }

    private fun allowsPersistedAccess(prefs: Preferences): Boolean {
        // 进程在擦除中退出后，仍拒绝使用上一次的配置标记，直到重试成功。
        val persistedPhase = prefs[WIPE_PHASE]
        return persistedPhase == null || persistedPhase == ProfileDataWipePhase.SUCCEEDED.name
    }

    var onBeforeWipePersonalDataHook: (suspend () -> Unit)?
        get() = beforeWipeHooks["reminder_coordinator_hook"]
        set(value) {
            if (value == null) {
                beforeWipeHooks.remove("reminder_coordinator_hook")
            } else {
                beforeWipeHooks["reminder_coordinator_hook"] = value
            }
        }

    fun registerBeforeWipeHook(key: String, hook: suspend () -> Unit) {
        beforeWipeHooks[key] = hook
    }

    internal suspend fun sanitizePersistedNullLiteralsForFacade(
        sanitizeBookingPlanWriteHookForTest: (suspend (String) -> Unit)? = null
    ) = sanitizePersistedNullLiterals(sanitizeBookingPlanWriteHookForTest)

    private suspend fun sanitizePersistedNullLiterals(sanitizeBookingPlanWriteHookForTest: (suspend (String) -> Unit)? = null) {
        val parcels = cloudAndParcelDao.getParcelItemsSnapshot()
        for (p in parcels) {
            val cleanPickup = p.pickupCode.cleanNullableLiteral()
            val cleanStation = p.stationName.cleanNullableLiteral()
            val cleanCarrier = p.carrierName.cleanNullLiteral("校园快递")
            val cleanTitle = p.itemTitle.cleanNullableLiteral()
            val nextStatus = if (p.pickupCode != null && cleanPickup == null && p.status == ParcelLifecycleStatus.READY_FOR_PICKUP.wireName) {
                ParcelLifecycleStatus.IN_TRANSIT.wireName
            } else {
                p.status.cleanNullLiteral(ParcelLifecycleStatus.IN_TRANSIT.wireName)
            }
            val cleanEstimated = p.estimatedDeliveryText.cleanNullLiteral(
                when (nextStatus) {
                    ParcelLifecycleStatus.PICKED_UP.wireName -> "本人已取件签收"
                    ParcelLifecycleStatus.READY_FOR_PICKUP.wireName -> "已到达驿站/快递柜，请凭取件码取件"
                    else -> "运输中，预计 1-2 日送达校园驿站"
                }
            )
            if (p.pickupCode != cleanPickup ||
                p.stationName != cleanStation ||
                p.carrierName != cleanCarrier ||
                p.itemTitle != cleanTitle ||
                p.status != nextStatus ||
                p.estimatedDeliveryText != cleanEstimated
            ) {
                database.withTransaction {
                    if (cloudAndParcelDao.getParcelById(p.id) != p) return@withTransaction
                    cloudAndParcelDao.upsertParcelItem(
                        p.copy(
                            carrierName = cleanCarrier,
                            status = nextStatus,
                            pickupCode = cleanPickup,
                            stationName = cleanStation,
                            itemTitle = cleanTitle,
                            estimatedDeliveryText = cleanEstimated
                        )
                    )
                }
            }
        }

        val plans = cloudAndParcelDao.getLibraryBookingPlansSnapshot()
        for (plan in plans) {
            val cleanArea = plan.preferredAreaName.cleanNullLiteral("五层中区")
            val cleanSeat = plan.preferredSeatLabel.cleanNullLiteral("001")
            val cleanExtId = plan.externalBookingId.cleanNullableLiteral()
            val cleanEvidence = plan.evidenceSha256.cleanNullableLiteral()
            val cleanDiag = plan.lastDiagnosticMessage.cleanNullLiteral()
            if (plan.preferredAreaName != cleanArea || plan.preferredSeatLabel != cleanSeat ||
                plan.externalBookingId != cleanExtId || plan.evidenceSha256 != cleanEvidence ||
                plan.lastDiagnosticMessage != cleanDiag
            ) {
                sanitizeBookingPlanWriteHookForTest?.invoke("before_write")
                cloudAndParcelDao.updateLibraryBookingPlanNullLiteralFieldsIfVersionUnchanged(
                    id = plan.id, expectedStateVersion = plan.stateVersion, expectedGeneration = plan.generation,
                    expectedUpdatedAtEpochMillis = plan.updatedAtEpochMillis,
                    preferredAreaName = cleanArea, preferredSeatLabel = cleanSeat, externalBookingId = cleanExtId,
                    evidenceSha256 = cleanEvidence, lastDiagnosticMessage = cleanDiag
                )
                sanitizeBookingPlanWriteHookForTest?.invoke("after_write")
            }
        }

        // Purge any legacy sample plugins or unapproved sample moments records
        runCatching {
            cloudAndParcelDao.deleteInstalledExtensionPlugin("org.example.hello-campus")
            cloudAndParcelDao.deleteInstalledExtensionPlugin("org.example.parcel-station")
        }
        val legacyMomentsSampleIds = setOf(
            "mp_found_card_01",
            "mp_lost_airpods_02",
            "mp_found_keys_03",
            "mp_lost_cup_04",
            "mb_math_01",
            "mb_ds_02",
            "mb_circuit_03",
            "mb_food_04",
            "tag_default_01"
        )
        preferences.edit { prefs ->
            val rawMoments = prefs[CampusRepositoryPrefKeys.CLOUD_MOMENTS_SNAPSHOT_JSON]
            if (!rawMoments.isNullOrBlank()) {
                val parsed = CampusCloudOidcHelper.parseMomentsSnapshotJsonString(rawMoments)
                if (parsed != null) {
                    val cleanedSnap = parsed.copy(
                        posts = parsed.posts.filterNot { it.id in legacyMomentsSampleIds },
                        bookListings = parsed.bookListings.filterNot { it.id in legacyMomentsSampleIds },
                        antiLostTags = parsed.antiLostTags.filterNot { it.id in legacyMomentsSampleIds || it.tagCode == "HAUT-TAG-7E2A9B" }
                    )
                    prefs[CampusRepositoryPrefKeys.CLOUD_MOMENTS_SNAPSHOT_JSON] =
                        CampusCloudOidcHelper.encodeMomentsSnapshotJsonString(cleanedSnap)
                }
            }
        }
    }

    suspend fun wipeAllPersonalData() {
        val wiping = profileDataAccessMutex.withLock {
            val current = wipeState.value
            check(current.phase != ProfileDataWipePhase.WIPING) { "本身份的数据正在清除" }
            ProfileDataWipeState(current.generation + 1, ProfileDataWipePhase.WIPING)
                .also { mutableWipeState.value = it }
        }
        // 仅在推进世代时持有屏障；后续擦除沿用现有锁序，接纳请求可立即拒绝。
        try {
            preferences.edit { it[WIPE_PHASE] = wiping.phase.name }
            erasePersonalData()
            currentCoroutineContext().ensureActive()
            mutableWipeState.value = wiping.copy(phase = ProfileDataWipePhase.SUCCEEDED)
        } catch (failure: Throwable) {
            val phase = if (failure is CancellationException) ProfileDataWipePhase.CANCELLED else ProfileDataWipePhase.FAILED
            // 保持 WIPING 到失败结果落盘，防止重试与上一轮写入交错。
            withContext(NonCancellable) {
                try {
                    preferences.edit { it[WIPE_PHASE] = phase.name }
                } catch (persistenceFailure: Throwable) {
                    if (persistenceFailure !== failure) failure.addSuppressed(persistenceFailure)
                } finally {
                    mutableWipeState.value = wiping.copy(phase = phase)
                }
            }
            throw failure
        }
    }

    private suspend fun erasePersonalData() {
        // community 文件缓存属于个人云快照：删除失败必须向外传播，绝不能在 runCatching 后宣称完成伪擦除。
        CommunityCacheWipeRegistration.wipeProfile(appContext.filesDir, accountProfileId)
        for (hook in beforeWipeHooks.values) {
            runCatching { hook.invoke() }
        }
        runCatching {
            java.io.File(appContext.filesDir, "cloud_auth_provenance").deleteRecursively()
        }
        // 先取教务凭据锁，再取预约锁。清凭据、撤通知及删计划之间，离线计划也不能补投。
        academicCredentialMutex.withLock {
            bookingPlanStateMutex.withLock {
                val prefs = preferences.data.first()
                prefs[CampusRepositoryPrefKeys.ACADEMIC_CREDENTIAL_ACCOUNT_ID]?.let { accountId ->
                    withContext(Dispatchers.IO) { academicCredentialVault.delete(syncOrchestrator.academicCredentialScopeForFacade(accountId)) }
                }
                preferences.edit {
                    it.remove(CampusRepositoryPrefKeys.ACADEMIC_CREDENTIAL_ACCOUNT_ID)
                    it.remove(CampusRepositoryPrefKeys.ACADEMIC_REAUTH_REQUIRED)
                    it.remove(CampusRepositoryPrefKeys.LEGACY_SAVED_STUDENT_ID)
                    it.remove(CampusRepositoryPrefKeys.LEGACY_SAVED_PASSWORD_BASE64)
                    it[CampusRepositoryPrefKeys.AUTO_SYNC_ENABLED] = false
                }
                librarySeatRepository.revokeLibrarySeatSessionLocked()
                cloudAndParcelDao.getLibraryBookingPlansSnapshot().forEach { plan ->
                    LibrarySeatAlarmSubsystem.cancelPlanAlarms(appContext, plan.id, plan.generation)
                    LibrarySeatAlarmSubsystem.cancelPlanNotifications(appContext, accountProfileId, plan)
                }
                cloudIdentityMutex.withLock {
                    cloudIdentityRepository.bumpCloudIdentityGenerationLocked(
                        cloudAndParcelDao.getCloudIdentityBindingSnapshot()?.cloudUserId,
                        markUnlinkTombstone = true
                    )
                    withContext(Dispatchers.IO) {
                        CloudBrowserPendingStore(appContext, accountProfileId).wipe()
                    }
                }
                database.withTransaction {
                    dao.clearStudentProfile()
                    dao.clearCourses()
                    dao.clearRules()
                    dao.clearOccurrenceOverrides()
                    dao.clearGradeAttempts()
                    dao.clearExamSchedules()
                    dao.clearExamTermRepairAudits()
                    dao.clearUnscheduledCourses()
                    dao.clearImportAudits()
                    dao.clearWidgetConfigs()
                    // W0-04：period_times 历来存在用户可写路径，无法把 v10 旧行可靠分成
                    // “纯 reference”与“用户覆盖”。擦除按更保守口径重置全部默认作息行；
                    // 对可识别的公开/离线参考表，在同一事务内恢复为干净的 reference 模板。
                    // 自定义 timeTableId 不伪造模板，用户后续重新导入/配置。
                    val basePeriodTables = dao.getPeriodTimesSnapshot()
                        .filter { it.schemeId == null }
                        .map { it.timeTableId }
                        .toSet()
                    dao.clearPeriodTimeSchemes()
                    dao.clearSchemePeriodTimes()
                    dao.clearBasePeriodTimes()
                    for (timeTableId in basePeriodTables) {
                        val referenceRows = ReferencePeriodTimes.forTimeTableId(timeTableId)
                        if (referenceRows.isNotEmpty()) {
                            dao.upsertPeriodTimes(referenceRows.map { it.toEntity() })
                        }
                    }
                    reminderDao.clearAllTasks()
                    reminderDao.clearAllEventPrefs()
                    utilityAndFocusDao.clearAllDailySamples()
                    utilityAndFocusDao.clearAllOnlineRooms()
                    utilityAndFocusDao.clearAllReadings()
                    utilityAndFocusDao.clearAllMeters()
                    utilityAndFocusDao.clearAllFocusSessions()
                    cloudAndParcelDao.clearCloudIdentityBinding()
                    cloudAndParcelDao.clearLibraryBookingPlans()
                    cloudAndParcelDao.clearParcelItems()
                    vaultDao.clearPersonalEvents()
                    vaultDao.clearEntityJournal()
                    vaultDao.clearDomainOutbox()
                    vaultDao.clearSearchDocs()
                    vaultDao.clearSearchFts()
                    vaultDao.clearBlobStore()
                    automationDao.clearCheckpoints()
                    automationDao.clearDedupe()
                    automationDao.clearRuns()
                    automationDao.clearRules()
                    inboxDao.clearProposals()
                    inboxDao.clearItems()
                    database.installedContentPackDao().clearProfile(accountProfileId)
                }
            }
        }
        cloudTokenMutex.withLock {
            cloudIdentityRepository.clearCachedCloudTokensLocked()
            preferences.edit { prefs ->
                prefs.remove(CampusRepositoryPrefKeys.OFFICIAL_GPA)
                prefs.remove(CampusRepositoryPrefKeys.OFFICIAL_GPA_NOTE)
                prefs.remove(CampusRepositoryPrefKeys.LEGACY_SAVED_STUDENT_ID)
                prefs.remove(CampusRepositoryPrefKeys.LEGACY_SAVED_PASSWORD_BASE64)
                prefs.remove(CampusRepositoryPrefKeys.SAVED_SYNC_XNM)
                prefs.remove(CampusRepositoryPrefKeys.SAVED_SYNC_XQM)
                prefs.remove(CampusRepositoryPrefKeys.USER_MANUAL_TERM_SEASON)
                prefs.remove(CampusRepositoryPrefKeys.LAST_SEASONAL_ROLLOVER_TERM_ID)
                prefs.remove(CampusRepositoryPrefKeys.LAST_AUTO_SYNC_MS)
                prefs.remove(CampusRepositoryPrefKeys.LAST_ACADEMIC_DATA_SYNC_MS)
                prefs.remove(CampusRepositoryPrefKeys.LAST_ACADEMIC_DATA_SYNC_TERM_ID)
                prefs.remove(CampusRepositoryPrefKeys.LAST_REMINDER_RECONCILE_MS)
                prefs.remove(CampusRepositoryPrefKeys.LAST_REMINDER_RECONCILE_SUMMARY)
                prefs.remove(CampusRepositoryPrefKeys.REMINDER_DIAGNOSTIC_LOGS)
                ParcelSyncSource.entries.forEach { prefs.remove(it.lastSuccessKey) }
                prefs.remove(CampusRepositoryPrefKeys.LAST_UTILITY_SAMPLE_MS)
                prefs.remove(CampusRepositoryPrefKeys.ALLOW_UNVERIFIED_UTILITY_TRANSPORT)
                prefs.remove(CampusRepositoryPrefKeys.CLOUD_ACCESS_TOKEN)
                prefs.remove(CampusRepositoryPrefKeys.CLOUD_REFRESH_TOKEN)
                prefs.remove(CampusRepositoryPrefKeys.CLOUD_MOMENTS_SNAPSHOT_JSON)
                prefs.remove(CampusRepositoryPrefKeys.MOMENTS_MY_POST_IDS)
                prefs.remove(CampusRepositoryPrefKeys.MOMENTS_MY_BOOK_IDS)
                prefs.remove(CampusRepositoryPrefKeys.MOMENTS_MY_TAG_CODES)
                prefs.remove(CampusRepositoryPrefKeys.MOMENTS_FAVORITE_POST_IDS)
                prefs.remove(CampusRepositoryPrefKeys.MOMENTS_FAVORITE_BOOK_IDS)
                prefs.remove(CampusRepositoryPrefKeys.LEGACY_RESTORE_REVIEW_JOURNAL_JSON)
                prefs[CampusRepositoryPrefKeys.SEEDED] = true
                prefs[CampusRepositoryPrefKeys.CLEAN_BASE_V2] = true
                prefs[CampusRepositoryPrefKeys.ONBOARDING_COMPLETED] = false
                prefs[WIPE_PHASE] = ProfileDataWipePhase.SUCCEEDED.name
            }
        }
    }

    private companion object {
        val WIPE_PHASE = stringPreferencesKey("profile_data_wipe_phase_v1")
    }
}
