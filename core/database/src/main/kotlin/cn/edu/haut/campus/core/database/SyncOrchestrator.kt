package cn.edu.haut.campus.core.database

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.room.withTransaction
import cn.edu.haut.campus.core.academic.AcademicReadException
import cn.edu.haut.campus.core.academic.HautAcademicEndpoints
import cn.edu.haut.campus.core.academic.HautLiveAcademicClient
import cn.edu.haut.campus.core.academic.HautLiveSyncResult
import cn.edu.haut.campus.core.campusservices.BookingExecutionMode
import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper
import cn.edu.haut.campus.core.campusservices.CloudSyncSnapshotResult
import cn.edu.haut.campus.core.campusservices.CloudSyncedParcelDto
import cn.edu.haut.campus.core.campusservices.DualEngineReservationPlanner
import cn.edu.haut.campus.core.campusservices.ParcelLifecycleStatus
import cn.edu.haut.campus.core.campusservices.cleanNullLiteral
import cn.edu.haut.campus.core.campusservices.cleanNullableLiteral
import cn.edu.haut.campus.core.model.AcademicTermResolver
import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.CourseSource
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.ImportCourseCandidate
import cn.edu.haut.campus.core.model.ImportDiffPreview
import cn.edu.haut.campus.core.model.NetworkProxyConfig
import cn.edu.haut.campus.core.model.StudentProfile
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Sync 拆分期运行时端口。
 * preferencesFlow、测试传输钩子和通知回调仍由兼容外观持有；
 * 编排器逐次现读同一实例，保持搬迁前触发与回连时序。
 */
internal interface SyncOrchestratorRuntimePort {
    val wiper: ProfileDataWiper
    val preferencesFlow: Flow<AppPreferencesState>

    fun cloudHttpTransportForTest(): CloudHttpTransportForTest?

    suspend fun notifyScheduleOrPolicyChanged(reason: String)

    fun requireActiveSession()

    fun revokeLibrarySeatSessionLocked()
}

/**
 * 云同步编排器：双向快照同步与学校绑定/云端计划重新确认。
 * 实现从 CampusRepository 兼容门面逐字迁入；cloudSyncMutex 与 bookingPlanStateMutex
 * 仍是门面同一锁实例，身份快照复核、提交屏障锁序与网络/落库时序保持不变。
 */
class SyncOrchestrator internal constructor(
    private val environment: CampusRepositoryEnvironment,
    private val appContext: Context,
    private val cloudIdentityRepository: CloudIdentityRepository,
    private val termRepository: TermRepository,
    private val gradesRepository: GradesRepository,
    private val examRepository: ExamRepository,
    private val timetableRepository: TimetableRepository,
    private val academicCredentialVault: AcademicCredentialVault,
    private val academicCredentialMutex: Mutex,
    private val cloudSyncMutex: Mutex,
    private val bookingPlanStateMutex: Mutex,
    private val runtimePort: SyncOrchestratorRuntimePort
) {
    private val database = environment.database
    private val preferences = environment.preferences
        .guardCampusCatalog(environment.accountProfile.schoolId, manualRefresh = false)
    private val dao = environment.dao
    private val cloudAndParcelDao = database.cloudAndParcelDao()

    private val schoolId: String
        get() = environment.accountProfile.schoolId

    private val supportsHautServices: Boolean
        get() = environment.supportsHautServices

    private val timeZone
        get() = environment.timeZone

    /** 待查状态只接受同单结果，不能重新建单、提交撤回或要求恢复授权。 */
    private fun LibraryBookingPlanEntity.hasUnresolvedBooking(): Boolean =
        status in setOf("RESULT_UNKNOWN", "DELEGATION_STOPPED_RESULT_UNKNOWN", "CANCEL_RESULT_UNKNOWN") ||
            fireStatus in setOf("RESULT_UNKNOWN", "DELEGATION_STOPPED_RESULT_UNKNOWN", "CANCEL_RESULT_UNKNOWN", "STOP_PROCESSING")

    /** 惰性读取门面 preferencesFlow（实例固定），保持原读取时点。 */
    private val preferencesFlow: Flow<AppPreferencesState>
        get() = runtimePort.preferencesFlow

    /** 逐次现读门面测试传输钩子；生产恒 null。 */
    private val cloudHttpTransportForTest: CloudHttpTransportForTest?
        get() = runtimePort.cloudHttpTransportForTest()

    /**
     * 仅测试用：同步提交屏障内的挂起闩锁，在身份复核通过之后、首个落库写之前调用。
     * 生产恒为 null（零开销）；存储仍带 Volatile 语义，门面只做 get/set 委托。
     */
    @Volatile
    internal var syncCommitBarrierHookForTest: (suspend () -> Unit)? = null

    /** 保持原门面内联调用路径：身份快照实现归 CloudIdentityRepository。 */
    private suspend fun snapshotCloudIdentitySession(): CampusRepository.CloudIdentitySessionSnapshot? =
        cloudIdentityRepository.snapshotCloudIdentitySession()

    /** 保持原门面内联调用路径：身份世代复核实现归 CloudIdentityRepository。 */
    private suspend fun isCloudIdentitySnapshotCurrent(snapshot: CampusRepository.CloudIdentitySessionSnapshot): Boolean =
        cloudIdentityRepository.isCloudIdentitySnapshotCurrent(snapshot)

    /** 保持原门面内联通知路径。 */
    private suspend fun notifyScheduleOrPolicyChanged(reason: String) =
        runtimePort.notifyScheduleOrPolicyChanged(reason)

    /** 与同 Profile 换号统一按教务凭据、预约状态的顺序取锁。 */
    private suspend fun <T> withBookingCommit(block: suspend (String?) -> T): T =
        cloudIdentityRepository.withBookingStudentId { studentId ->
            bookingPlanStateMutex.withLock { block(studentId) }
        }

    // 与登录和擦除保持同一锁序，网络请求不持有这些锁。
    private suspend fun withSnapshotCommit(
        start: ProfileDataWipeState,
        block: suspend (String?) -> CloudSyncSnapshotResult
    ) = runtimePort.wiper.withProfileDataAccess(start.generation, requireConfiguration = false) {
        withBookingCommit(block)
    } ?: error("已丢弃清除前的同步结果")

    /** 退座不能用同日相似座位猜配。锁内按原任务复核，冲突时连同父计划的其他任务和订单暂缓。 */
    private fun CloudSyncSnapshotResult.checkCancellationOwners(
        local: List<LibraryBookingPlanEntity>
    ): CloudSyncSnapshotResult {
        val rejected = jobs.filter { job ->
            job.state == "SCHOOL_CANCELLED" && local.any { row ->
                row.ownerCloudUserId?.trim() == cloudUserId.trim() &&
                    (row.cloudJobId == job.jobId || (row.cloudJobId.isNullOrBlank() && row.id == job.planId)) &&
                    (row.schoolId != schoolId || row.targetLocalDate != job.targetLocalDate ||
                        (row.externalBookingId != null && row.externalBookingId != job.externalBookingId) ||
                        (!row.ownerStudentId.isNullOrBlank() && job.studentNo != null && row.ownerStudentId != job.studentNo))
            }
        }.mapTo(mutableSetOf()) { it.planId }
        if (rejected.isEmpty()) return this
        val rejectedJobs = jobs.filter { it.planId in rejected }.mapTo(mutableSetOf()) { it.jobId }
        return copy(
            jobs = jobs.filterNot { it.planId in rejected },
            orders = orders.filterNot { it.jobId in rejectedJobs },
            bookingSnapshotComplete = false,
            syncStatus = if (syncStatus == "FULLY_SYNCED") "PARTIAL_BOOKINGS" else syncStatus,
            syncSummaryMessage = if (syncStatus == "PARTIAL_NEEDS_RECONFIRMATION") {
                "部分预约状态待核实，另有授权需要重新确认"
            } else "部分预约状态待核实，请稍后重新同步"
        )
    }

    /**
     * 与 https://campus.yellowpeachxgp.com 双向同步：
     * 1. 仅上推归属已核实的运单和已取件状态；普通同步不发起预约或停止请求
     * 2. 拉取 XPeach 最新 🍑 余额、网页端创建的占座预约计划与快递取件码并落库 Room
     */
    suspend fun syncWithCampusCloud(): Result<CloudSyncSnapshotResult> = syncWithParcelSession {}

    internal suspend fun syncWithParcelSession(checkSession: () -> Unit): Result<CloudSyncSnapshotResult> = withContext(Dispatchers.IO) {
        val start = runtimePort.wiper.wipeState.value
        fun requireCurrentSync() {
            requireActiveSession()
            check(start.allowsAccess && runtimePort.wiper.wipeState.value == start) { "已丢弃清除前的同步结果" }
        }
        cloudSyncMutex.withLock {
            runCatching {
                requireCurrentSync()
                CampusCloudOidcHelper.configurePersistentAuthStorageDir(
                    java.io.File(appContext.filesDir, "cloud_auth_provenance")
                )
                val identitySession = snapshotCloudIdentitySession()
                    ?: throw ParcelSourceUnbound("尚未连接 XPeach 通行证")
                val expectedCloudUserId = identitySession.cloudUserId.trim()
                if (expectedCloudUserId.isEmpty()) {
                    throw IllegalStateException("当前 XPeach 通行证标识异常，请重新登录")
                }
                var token = cloudIdentityRepository.resolveValidCloudAccessToken(forceRefresh = false, expectedIdentity = identitySession)
                if (token.isBlank()) {
                    throw IllegalStateException("云端会话已过期，请重新登录 XPeach 通行证")
                }

                val syntheticCloudTransport = cloudHttpTransportForTest
                val prefsBeforeSync = preferencesFlow.first()
                val (bundleStudentNo, localDelegatedSecret) = if (syntheticCloudTransport != null) {
                    cloudIdentityRepository.buildDelegatedCredentialBundle()
                } else null to null
                val localStudentNo = bundleStudentNo?.trim()?.takeIf { it.isNotEmpty() }
                    ?: prefsBeforeSync.savedStudentId?.trim()?.takeIf { it.isNotEmpty() }
                val expectedStudentNo = localStudentNo.orEmpty()

                val existingPlansSnapshot = cloudAndParcelDao.getLibraryBookingPlansSnapshot()
                val activeCloudPlans = existingPlansSnapshot.filter {
                    it.executionMode == BookingExecutionMode.CLOUD_HOSTED.wireName &&
                        cloudIdentityRepository.doesCloudPlanBelongToActiveAccount(it, expectedCloudUserId, expectedStudentNo) &&
                        !it.hasUnresolvedBooking() &&
                        it.status !in setOf(
                            "CANCELLED",
                            "FAILED",
                            "EXPIRED",
                            "CONFIRMED",
                            "DELEGATION_STOPPED_SCHOOL_CONFIRMED",
                            "SCHOOL_CANCELLED"
                        )
                }
                val hasActiveCloudBookingPlan = existingPlansSnapshot.any {
                    it.executionMode == BookingExecutionMode.CLOUD_HOSTED.wireName &&
                        cloudIdentityRepository.doesCloudPlanBelongToActiveAccount(it, expectedCloudUserId, expectedStudentNo) &&
                        !it.hasUnresolvedBooking() &&
                        it.status !in setOf("CANCELLED", "FAILED", "EXPIRED", "SCHOOL_CANCELLED")
                }
                val effectiveDelegatedSecret = if (hasActiveCloudBookingPlan) localDelegatedSecret else null
                val cloudBaseUrl = identitySession.apiBaseUrl

                // 正常同步可读取既有云端任务、同步快递。创建及重绑预约仅用于合成传输。
                val localPlanUpserts = activeCloudPlans.takeIf { syntheticCloudTransport != null }.orEmpty().map { plan ->
                    val seats = plan.preferredSeatLabel
                        .split(",", "，", "、", "/", "|", ";", "；")
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .ifEmpty { listOf(plan.preferredSeatLabel.trim().ifBlank { "01桌 B座" }) }
                    cn.edu.haut.campus.core.campusservices.CloudUnsyncedPlanUpsertDto(
                        planId = plan.id,
                        targetLocalDate = plan.targetLocalDate,
                        targetLocalTime = plan.targetLocalTime,
                        areaName = plan.preferredAreaName.trim().ifBlank { "五层中区" },
                        candidateSeats = seats,
                        repeatDays = plan.repeatDays.coerceIn(1, 30),
                        remainingDays = plan.remainingDays.coerceIn(1, 30),
                        allowAlternativeSeat = plan.allowAlternativeSeat,
                        studentNo = plan.ownerStudentId?.trim()?.takeIf { it.isNotEmpty() } ?: localStudentNo
                    )
                }

                val requestedParcels = cloudAndParcelDao.getParcelItemsSnapshot().associateBy { it.trackingNumber }
                val localParcels = requestedParcels.values.filter { it.belongsToParcelAccount(expectedCloudUserId) }.map { p ->
                    CloudSyncedParcelDto(
                        id = p.id,
                        trackingNumber = p.trackingNumber,
                        carrierCode = p.carrierCode,
                        carrierName = p.carrierName,
                        status = p.status,
                        pickupCode = p.pickupCode.takeIf { p.isPendingPickup() },
                        stationName = p.stationName,
                        itemTitle = p.itemTitle,
                        rawNotificationText = p.estimatedDeliveryText
                    )
                }
                // 停止委托只由显式操作发送。同步不能从本地终态推导新的撤回请求。
                requireCurrentSync()
                val authUpdate = CampusCloudOidcHelper.SnapshotAuthUpdate()
                fun requestSnapshot() = CampusCloudOidcHelper.syncCloudSnapshot(
                    accessToken = token,
                    studentNo = localStudentNo.takeIf { syntheticCloudTransport != null },
                    delegatedSecret = effectiveDelegatedSecret,
                    localParcels = localParcels,
                    cancelledJobOrPlanIds = emptyList(),
                    localActiveCloudPlans = localPlanUpserts,
                    cloudBaseUrl = cloudBaseUrl,
                    expectedCloudUserId = expectedCloudUserId,
                    expectedSchoolId = schoolId,
                    authUpdate = authUpdate,
                    httpTransport = syntheticCloudTransport
                )
                var snapshot = requestSnapshot()
                if (snapshot == null) {
                    token = cloudIdentityRepository.resolveValidCloudAccessToken(
                        forceRefresh = true, failedAccessToken = token, expectedIdentity = identitySession
                    )
                    if (token.isNotBlank()) {
                        requireCurrentSync()
                        snapshot = requestSnapshot()
                    }
                }
                requireCurrentSync()
                val received = snapshot ?: throw IllegalStateException("同步云端数据失败，请稍后重试")
                if (received.cloudUserId.trim() != expectedCloudUserId) {
                    throw IllegalStateException("云端同步返回账号与当前绑定账号不一致，已拒绝落库")
                }
                // 世代复核：同步期间解绑/换号/同号重登/换 base-url 一律丢弃整份旧会话响应
                if (!isCloudIdentitySnapshotCurrent(identitySession)) {
                    throw IllegalStateException("云端账号已切换或解绑，已忽略旧会话同步结果")
                }
                val liveStuAfterSync = (cloudIdentityRepository.buildDelegatedCredentialBundle().first ?: preferencesFlow.first().savedStudentId.orEmpty()).trim()
                if (expectedStudentNo.isNotEmpty() && liveStuAfterSync.isNotEmpty() && liveStuAfterSync != expectedStudentNo) {
                    throw IllegalStateException("同步期间学号已切换，已忽略旧学号会话同步结果")
                }
                val now = System.currentTimeMillis()

            var parcelChanged = false
            var addedParcelCount = 0
            var parcelConflict = false
            val committed = withSnapshotCommit(start) { liveStuLocked ->
                requireCurrentSync()
                val liveBindingLocked = cloudAndParcelDao.getCloudIdentityBindingSnapshot()
                if (liveBindingLocked == null || liveBindingLocked.cloudUserId.trim() != expectedCloudUserId) {
                    throw IllegalStateException("同步落库前云端账号已切换或解绑，已放弃写入旧会话同步结果")
                }
                // 世代复核（ABA 防护）：cloudUserId 相同也可能已经历"解绑→重绑"，世代不一致即放弃落库
                if (!isCloudIdentitySnapshotCurrent(identitySession)) {
                    throw IllegalStateException("同步落库前云端身份世代已变更，已放弃写入旧会话同步结果")
                }
                if (liveStuLocked == null || liveStuLocked != expectedStudentNo) {
                    throw IllegalStateException("同步落库前学号已切换，已放弃写入旧学号会话同步结果")
                }
                // 测试闩锁（生产为 null）：确定性覆盖"复核→首写"窗口的身份变更交错
                syncCommitBarrierHookForTest?.invoke()
                requireCurrentSync()
                checkSession()
                check(cloudIdentityRepository.writeBackCloudBindingIfCurrent(
                    snapshot = identitySession,
                    newPeachBalanceMicropeach = kotlin.math.round(received.peachBalance * 10_000.0).toLong(),
                    newDisplayName = received.displayName
                )) { "云端账号已切换或解绑，已忽略旧会话同步结果" }
                val allExistingInLock = cloudAndParcelDao.getLibraryBookingPlansSnapshot()
                val verifiedSnapshot = received.checkCancellationOwners(allExistingInLock)
                // 缺失或畸形清单不能当作空列表。只统计本次事务真正新增的运单。
                if (verifiedSnapshot.parcelSnapshotComplete) database.withTransaction {
                    checkSession()
                    for (rp in verifiedSnapshot.parcels) {
                        val cleanTracking = rp.trackingNumber.cleanNullLiteral()
                        if (cleanTracking.isBlank()) continue
                        val existing = cloudAndParcelDao.getParcelByTrackingNumber(cleanTracking)
                        if (existing != requestedParcels[cleanTracking]) continue
                        if (existing != null && !existing.belongsToParcelAccount(expectedCloudUserId)) {
                            parcelConflict = true
                            continue
                        }
                        // 云端标识不能覆盖另一张本地运单，也不能复活本次请求期间删除的行。
                        if (existing == null && rp.id.isNotBlank() && cloudAndParcelDao.getParcelById(rp.id) != null) continue
                        val cleanRemotePickup = rp.pickupCode.cleanNullableLiteral()
                        val cleanExistingPickup = existing?.pickupCode.cleanNullableLiteral()
                        val mergedPickup = cleanRemotePickup ?: cleanExistingPickup
                        val mergedStation = rp.stationName.cleanNullableLiteral()
                            ?: existing?.stationName.cleanNullableLiteral()
                        val mergedTitle = rp.itemTitle.cleanNullableLiteral()
                            ?: existing?.itemTitle.cleanNullableLiteral()
                        val mergedCarrier = rp.carrierName.cleanNullLiteral(
                            existing?.carrierName.cleanNullLiteral("校园快递")
                        )
                        val mergedStatus = existing.mergeParcelStatus(ParcelLifecycleStatus.fromWire(rp.status))
                        if (existing == null ||
                            existing.status != mergedStatus ||
                            existing.pickupCode != mergedPickup ||
                            existing.stationName != mergedStation ||
                            existing.itemTitle != mergedTitle
                        ) {
                            parcelChanged = true
                            if (existing == null) addedParcelCount++
                            cloudAndParcelDao.upsertParcelItem(
                                ParcelItemEntity(
                                    id = existing?.id ?: rp.id.cleanNullLiteral("prc_${UUID.randomUUID().toString().replace("-", "").take(12)}"),
                                    trackingNumber = cleanTracking,
                                    carrierCode = rp.carrierCode.cleanNullLiteral(existing?.carrierCode.cleanNullLiteral("CAINIAO")),
                                    carrierName = mergedCarrier,
                                    status = mergedStatus,
                                    pickupCode = mergedPickup,
                                    stationName = mergedStation,
                                    itemTitle = mergedTitle,
                                    estimatedDeliveryText = when (mergedStatus) {
                                        ParcelLifecycleStatus.PICKED_UP.wireName -> "本人已取件签收"
                                        ParcelLifecycleStatus.READY_FOR_PICKUP.wireName -> "已到达驿站/快递柜，请凭取件码取件"
                                        else -> ParcelLifecycleStatus.fromWire(mergedStatus).label
                                    },
                                    sourcesJson = existing?.sourcesJson ?: """[{"provider_id":"parcel.cloud-sync","priority":90}]""",
                                    fieldProvenanceJson = existing?.fieldProvenanceJson ?: org.json.JSONObject()
                                        .put("provider_id", "parcel.cloud-sync").put("updated_at", now)
                                        .withParcelOwner(null, expectedCloudUserId),
                                    checkpointsJson = existing?.checkpointsJson ?: "[]",
                                    createdAtEpochMillis = existing?.createdAtEpochMillis ?: now,
                                    updatedAtEpochMillis = now
                                )
                            )
                        }
                    }
                    checkSession()
                }

                val syncedCloudUserId = expectedCloudUserId
                val activeStuNo = expectedStudentNo.ifEmpty { liveStuLocked }.takeIf { it.isNotEmpty() }
                val mutableExistingById = allExistingInLock.associateBy { it.id }.toMutableMap()
                val claimedLocalPlanIds = HashSet<String>()
                val authoritativeServerMergedPlanIds = HashSet<String>()

                val incomingJobIds = verifiedSnapshot.jobs.mapNotNull { it.jobId.takeIf { id -> id.isNotBlank() } }.toSet()
                val incomingPlanIds = verifiedSnapshot.jobs.mapNotNull { it.planId.takeIf { id -> id.isNotBlank() } }.toSet()
                val preReservedExactLocalIds = allExistingInLock
                    .filter { row ->
                        row.ownerCloudUserId?.trim() == syncedCloudUserId && (
                            (!row.cloudJobId.isNullOrBlank() && row.cloudJobId in incomingJobIds) ||
                                (row.id in incomingPlanIds)
                            )
                    }
                    .map { it.id }
                    .toSet()

                val terminalRemoteStates = setOf("CANCELLED", "FAILED", "EXPIRED", "SCHOOL_CANCELLED")
                val orderedRemoteJobs = verifiedSnapshot.jobs.sortedWith(
                    compareBy<cn.edu.haut.campus.core.campusservices.CloudSyncedReservationJobDto> { rj ->
                        val hasExact = mutableExistingById.values.any { row ->
                            row.ownerCloudUserId?.trim() == syncedCloudUserId && (
                                (rj.jobId.isNotBlank() && row.cloudJobId == rj.jobId) ||
                                    (rj.planId.isNotBlank() && row.id == rj.planId)
                                )
                        }
                        when {
                            hasExact -> 0
                            rj.state !in terminalRemoteStates && rj.displayStatus !in terminalRemoteStates -> 1
                            else -> 2
                        }
                    }
                )

                val requestedPlans = existingPlansSnapshot.associateBy { it.id }
                for (rj in orderedRemoteJobs) {
                    // 3.1 先按稳定云端 jobId（次选精确 planId）在实时 mutableExistingById 中一对一查找（已认领行严禁二次复用！）
                    val existingByStableJob = mutableExistingById.values.firstOrNull {
                        it.id !in claimedLocalPlanIds &&
                            it.ownerCloudUserId?.trim() == syncedCloudUserId &&
                            rj.jobId.isNotBlank() &&
                            it.cloudJobId == rj.jobId
                    } ?: mutableExistingById.values.firstOrNull {
                        it.id !in claimedLocalPlanIds &&
                            it.ownerCloudUserId?.trim() == syncedCloudUserId &&
                            rj.planId.isNotBlank() &&
                            it.id == rj.planId &&
                            (it.cloudJobId.isNullOrBlank() || it.cloudJobId == rj.jobId)
                    }

                    // 3.2 核定不可变的学校学号归属（existingImmutableStu 优先且不可被新学号篡改；新返回任务仅认服务端/绑定/本机已核验来源，未知归属保持 null 隔离！）
                    val existingImmutableStu = existingByStableJob?.ownerStudentId?.trim()?.takeIf { it.isNotEmpty() }
                    val localProvenanceStu = listOfNotNull(
                        existingByStableJob?.id,
                        rj.planId.takeIf { it.isNotBlank() }
                    ).firstNotNullOfOrNull { pid ->
                        CampusCloudOidcHelper.resolveScopedPlanProvenanceStudentNo(
                            cloudBaseUrl = cloudBaseUrl,
                            accessToken = token,
                            planId = pid,
                            expectedBindingId = rj.schoolBindingId
                        )
                    }
                    val verifiedRemoteStu = rj.studentNo?.trim()?.takeIf { it.isNotEmpty() && !it.contains("***") }
                        ?: localProvenanceStu
                    if (existingImmutableStu != null &&
                        verifiedRemoteStu != null &&
                        verifiedRemoteStu != existingImmutableStu
                    ) {
                        // 同一 jobId 的学号归属发生矛盾：拒绝覆盖原有学校身份归属
                        continue
                    }
                    val resolvedJobStudentId: String? = existingImmutableStu ?: verifiedRemoteStu

                    // 3.3 退座只认精确匹配。其他任务可一对一认领同日未绑定（cloudJobId 为空）本地计划：
                    //     - 已被前序 job 认领或已被精确 jobId/planId 预留的本地行绝不重复匹配；
                    //     - 远端已取消/失败/过期的历史 job 绝不抢占本地排队中的 ARMED 待绑定行；
                    //     - 同日存在多个待绑定本地行时按目标时间、区域、座位相似度最佳一对一配对。
                    val rjIsTerminal = rj.state in terminalRemoteStates || rj.displayStatus in terminalRemoteStates
                    val matchingLocal = existingByStableJob ?: if (resolvedJobStudentId != null && rj.state != "SCHOOL_CANCELLED") {
                        val unboundCandidates = mutableExistingById.values.filter { cand ->
                            cand.id !in claimedLocalPlanIds &&
                                cand.id !in preReservedExactLocalIds &&
                                cand.executionMode == BookingExecutionMode.CLOUD_HOSTED.wireName &&
                                cand.ownerCloudUserId?.trim() == syncedCloudUserId &&
                                cand.ownerStudentId?.trim() == resolvedJobStudentId &&
                                cand.cloudJobId.isNullOrBlank() && !cand.hasUnresolvedBooking() &&
                                cand.targetLocalDate == rj.targetLocalDate &&
                                if (rjIsTerminal) {
                                    cand.status in terminalRemoteStates
                                } else {
                                    cand.status !in terminalRemoteStates
                                }
                        }
                        // 部分快照中，同日未绑定行可能属于被隔离的计划，不能借另一组任务认领或重复插入。
                        if (!verifiedSnapshot.bookingSnapshotComplete && unboundCandidates.isNotEmpty()) continue
                        unboundCandidates.maxWithOrNull(
                            compareBy<LibraryBookingPlanEntity> { cand ->
                                var score = 0
                                if (cand.targetLocalTime == rj.targetLocalTime) score += 8
                                if (cand.preferredAreaName.trim() == rj.areaName.trim()) score += 4
                                if (rj.candidateSeats.any { seat -> cand.preferredSeatLabel.contains(seat) }) score += 2
                                score
                            }.thenBy { -it.createdAtEpochMillis }
                        )
                    } else {
                        null
                    }
                    // 用提交锁内的最新行判断。停止可发生在快照请求发出后，旧排队和执行态不能重新激活它。
                    if (matchingLocal != null) {
                        // 普通同步的子任务投影缺少父计划与同组任务证据，待查结果只由专用回读处理。
                        if (matchingLocal.hasUnresolvedBooking() || requestedPlans[matchingLocal.id] != matchingLocal) continue
                        if (matchingLocal.status == "SCHOOL_CANCELLED") continue
                        if (matchingLocal.status == "CANCELLED" && rj.state != "SCHOOL_CANCELLED") continue
                        val keepLocalProgress = matchingLocal.fireStatus.startsWith("DISPATCH_INTENT") ||
                            matchingLocal.status in setOf(
                                "EXECUTING", "CANCELLED", "SCHOOL_CANCELLED", "CONFIRMED", "DELEGATION_STOPPED_SCHOOL_CONFIRMED"
                            )
                        val queued = rj.state in setOf(
                            "ARMED", "QUEUED", "PRECHECK_OK", "FINAL_CHECK_OK", "READY_TO_FIRE", "NEEDS_RECONFIRMATION"
                        ) || rj.displayStatus == "NEEDS_RECONFIRMATION"
                        if (keepLocalProgress && queued) continue
                    }
                    val matchingOrder = verifiedSnapshot.orders.firstOrNull { it.jobId == rj.jobId }
                    val cleanAreaName = (rj.bookedRegionAlias ?: rj.areaName).cleanNullLiteral(
                        matchingLocal?.preferredAreaName.cleanNullLiteral("五层中区")
                    )
                    val candidateSeatsLabel = rj.candidateSeats
                        .map { it.cleanNullLiteral() }
                        .filter { it.isNotEmpty() }
                        .joinToString(", ")
                        .ifBlank { matchingLocal?.preferredSeatLabel.cleanNullLiteral("01桌 B座") }
                    val primarySeat = rj.bookedSeatAlias?.cleanNullableLiteral()
                        ?: rj.candidateSeats.firstOrNull { it.cleanNullLiteral().isNotEmpty() }
                        ?: matchingLocal?.preferredSeatLabel.cleanNullableLiteral()
                        ?: "001"
                    val parsedDate = runCatching { LocalDate.parse(rj.targetLocalDate) }.getOrNull() ?: LocalDate.now().plusDays(1)
                    val parsedTime = runCatching { DualEngineReservationPlanner.parseTargetLocalTime(rj.targetLocalTime) }.getOrNull() ?: LocalTime.of(7, 0)
                    val fireEpochMs = parsedDate.atTime(parsedTime).atZone(DualEngineReservationPlanner.HAUT_ZONE).toInstant().toEpochMilli()
                    val effRepeatDays = rj.repeatDays.coerceAtLeast(matchingLocal?.repeatDays ?: 1)
                    val hasCompleteSchoolConfirmation =
                        !rj.externalBookingId.cleanNullableLiteral().isNullOrBlank() &&
                            !rj.bookedSeatAlias.cleanNullableLiteral().isNullOrBlank() &&
                            !rj.bookedRegionAlias.cleanNullableLiteral().isNullOrBlank() &&
                            !rj.evidenceSha256.cleanNullableLiteral().isNullOrBlank()
                    val rawEffectiveStatus = when {
                        rj.displayStatus == "DELEGATION_STOPPED_SCHOOL_CONFIRMED" ||
                            rj.state == "DELEGATION_STOPPED_SCHOOL_CONFIRMED" -> "DELEGATION_STOPPED_SCHOOL_CONFIRMED"
                        rj.displayStatus == "DELEGATION_STOPPED_RESULT_UNKNOWN" -> "DELEGATION_STOPPED_RESULT_UNKNOWN"
                        rj.displayStatus == "SCHOOL_CANCELLED" || rj.state == "SCHOOL_CANCELLED" -> "SCHOOL_CANCELLED"
                        rj.displayStatus == "CANCEL_RESULT_UNKNOWN" || rj.state == "CANCEL_RESULT_UNKNOWN" -> "CANCEL_RESULT_UNKNOWN"
                        rj.displayStatus == "NEEDS_RECONFIRMATION" -> "NEEDS_RECONFIRMATION"
                        else -> rj.state
                    }
                    val effectiveStatus = if (
                        rawEffectiveStatus in setOf("CONFIRMED", "DELEGATION_STOPPED_SCHOOL_CONFIRMED") &&
                        !hasCompleteSchoolConfirmation
                    ) {
                        if (rawEffectiveStatus == "DELEGATION_STOPPED_SCHOOL_CONFIRMED" ||
                            rj.userIntentState in setOf("REVOKED", "STOP_REQUESTED")
                        ) {
                            "DELEGATION_STOPPED_RESULT_UNKNOWN"
                        } else {
                            "RESULT_UNKNOWN"
                        }
                    } else {
                        rawEffectiveStatus
                    }
                    val effRemainingDays = if (effectiveStatus in setOf("ARMED", "PRECHECK_OK", "FINAL_CHECK_OK")) {
                        rj.remainingDays.coerceAtLeast(1)
                    } else {
                        0
                    }
                    val repeatDiagSuffix = if (effRepeatDays > 1 && effRemainingDays > 0) {
                        "（连续 $effRepeatDays 天 · 剩余 $effRemainingDays 天）"
                    } else {
                        ""
                    }
                    val diagText = when (effectiveStatus) {
                        "CONFIRMED" -> "云端抢座已成功为您锁定 $cleanAreaName $primarySeat，请按时到馆刷脸签到$repeatDiagSuffix"
                        "DELEGATION_STOPPED_SCHOOL_CONFIRMED" ->
                            "委托已停止，但学校预约已成功（座位：$cleanAreaName $primarySeat，预约号：${rj.externalBookingId ?: "已生成"}）。系统未扣费且已停止后续计划，请核对或按需退座"
                        "DELEGATION_STOPPED_RESULT_UNKNOWN" ->
                            "委托已停止，但此前已发出的学校预约请求结果待核对（禁止盲目重试）"
                        "RESULT_UNKNOWN" ->
                            "结果待核对：云端已发出选座请求，待回查核实学校端状态（核实前不重试、不扣费）"
                        "SCHOOL_CANCELLED" -> "学校端已确认取消该笔座位预约并释放座位"
                        "CANCEL_RESULT_UNKNOWN" -> "退座结果待核对：取消请求已发出，正在等待学校端确认"
                        "NEEDS_RECONFIRMATION" -> "需要重新确认授权：请点击「重新确认授权」以恢复云端同步"
                        "CANCELLED" -> "已停止委托（未发起学校预约写入，本次未扣费）"
                        "FAILED" -> "目标座位已被抢满，本次未扣费$repeatDiagSuffix"
                        "EXPIRED" -> "已过开抢有效期窗口（本次未扣费）"
                        else -> "云端抢座已就绪：将在 ${rj.targetLocalDate} ${rj.targetLocalTime} 准点自动抢座$repeatDiagSuffix"
                    }
                    val isConfirmedOnSchool =
                        effectiveStatus == "CONFIRMED" || effectiveStatus == "DELEGATION_STOPPED_SCHOOL_CONFIRMED"
                    val candidatePlanId = "plan_${rj.jobId.ifBlank { rj.planId }.replace("-", "").take(14)}"
                    val resolvedPlanId = if (matchingLocal != null) {
                        matchingLocal.id
                    } else {
                        val occupant = mutableExistingById[candidatePlanId]
                        val canReuseCandidateId = occupant == null && candidatePlanId !in claimedLocalPlanIds
                        if (canReuseCandidateId) {
                            candidatePlanId
                        } else if (
                            occupant != null &&
                            occupant.id !in claimedLocalPlanIds &&
                            occupant.ownerCloudUserId?.trim() == syncedCloudUserId &&
                            !resolvedJobStudentId.isNullOrBlank() &&
                            occupant.ownerStudentId?.trim() == resolvedJobStudentId &&
                            rj.jobId.isNotBlank() &&
                            occupant.cloudJobId == rj.jobId
                        ) {
                            candidatePlanId
                        } else {
                            val stuTag = (resolvedJobStudentId ?: "unscoped")
                                .replace(Regex("[^A-Za-z0-9]"), "")
                                .takeLast(6)
                                .ifEmpty { "unscoped" }
                            val rawKey = "${syncedCloudUserId}|${resolvedJobStudentId.orEmpty()}|${rj.jobId.ifBlank { rj.planId }}"
                            val shaHex = java.security.MessageDigest.getInstance("SHA-256")
                                .digest(rawKey.toByteArray(Charsets.UTF_8))
                                .joinToString("") { "%02x".format(it) }
                                .take(10)
                            "${candidatePlanId}_${stuTag}_$shaHex"
                        }
                    }
                    claimedLocalPlanIds += resolvedPlanId
                    if (effectiveStatus != "NEEDS_RECONFIRMATION") {
                        authoritativeServerMergedPlanIds += resolvedPlanId
                    }
                    val mergedPlan = LibraryBookingPlanEntity(
                        id = resolvedPlanId,
                        schoolId = schoolId,
                        executionMode = BookingExecutionMode.CLOUD_HOSTED.wireName,
                        targetLocalDate = rj.targetLocalDate,
                        targetLocalTime = rj.targetLocalTime,
                        timezoneId = DualEngineReservationPlanner.HAUT_ZONE.id,
                        precheckAtEpochMillis = fireEpochMs - 1800_000L,
                        finalCheckAtEpochMillis = fireEpochMs - 300_000L,
                        fireAtEpochMillis = fireEpochMs,
                        precheckStatus = if (isConfirmedOnSchool) "PRECHECK_OK" else (matchingLocal?.precheckStatus ?: "ARMED"),
                        finalCheckStatus = if (isConfirmedOnSchool) "FINAL_CHECK_OK" else (matchingLocal?.finalCheckStatus ?: "ARMED"),
                        fireStatus = if (isConfirmedOnSchool) effectiveStatus else effectiveStatus,
                        preferredAreaName = cleanAreaName,
                        preferredSeatLabel = rj.bookedSeatAlias?.cleanNullableLiteral() ?: candidateSeatsLabel,
                        allowAlternativeSeat = matchingLocal?.allowAlternativeSeat ?: (rj.candidateSeats.size > 1),
                        cloudJobId = rj.jobId.cleanNullableLiteral(),
                        externalBookingId = when {
                            isConfirmedOnSchool || effectiveStatus == "SCHOOL_CANCELLED" -> rj.externalBookingId.cleanNullableLiteral()
                            effectiveStatus == "CANCEL_RESULT_UNKNOWN" ->
                                rj.externalBookingId.cleanNullableLiteral() ?: matchingLocal?.externalBookingId.cleanNullableLiteral()
                            else -> null
                        },
                        evidenceSha256 = if (isConfirmedOnSchool) rj.evidenceSha256.cleanNullableLiteral() else null,
                        // 对账合并一律沿用本地记录的原成交价（用户创建时确认价）；
                        // 无本地行时回退服务端订单实价，绝不按今日全局价覆盖历史记录
                        priceMicropeach = matchingLocal?.priceMicropeach
                            ?: matchingOrder?.pricePeach?.let { kotlin.math.round(it * 10_000.0).toLong() }
                            ?: 10_000L,
                        paymentState = when {
                            effectiveStatus in setOf("DELEGATION_STOPPED_SCHOOL_CONFIRMED", "RESULT_UNKNOWN", "DELEGATION_STOPPED_RESULT_UNKNOWN") ->
                                "HELD_PENDING_REVIEW"
                            matchingOrder != null -> matchingOrder.paymentState
                            effectiveStatus == "CONFIRMED" -> "PAID"
                            else -> "DEBIT_PENDING"
                        },
                        status = effectiveStatus,
                        stateVersion = (matchingLocal?.stateVersion ?: 0) + 1,
                        generation = matchingLocal?.generation ?: 1,
                        lastDiagnosticMessage = diagText,
                        createdAtEpochMillis = matchingLocal?.createdAtEpochMillis ?: now,
                        updatedAtEpochMillis = now,
                        repeatDays = effRepeatDays,
                        remainingDays = effRemainingDays,
                        ownerCloudUserId = syncedCloudUserId,
                        ownerStudentId = resolvedJobStudentId
                    )
                    cloudAndParcelDao.upsertLibraryBookingPlan(mergedPlan)
                    mutableExistingById[mergedPlan.id] = mergedPlan
                    LibrarySeatAlarmSubsystem.cancelPlanAlarms(appContext, mergedPlan.id, knownGeneration = mergedPlan.generation)
                }

                // 4) 对因新授权世代未确认而被安全阻断上推的当前账号本地计划，显式标记为 NEEDS_RECONFIRMATION 并取消闹钟（绝不改动其他账号保留记录！）
                // 授权降级还可能按绑定批量改写并撤销闹钟。缺少完整计划组时，等下次完整同步再做兜底。
                if (verifiedSnapshot.bookingSnapshotComplete &&
                    (verifiedSnapshot.needsReconfirmationPlanIds.isNotEmpty() ||
                        verifiedSnapshot.needsReconfirmationBindingStudentNos.isNotEmpty())
                ) {
                    val reconfirmSet = verifiedSnapshot.needsReconfirmationPlanIds.toSet()
                    val latestLocalPlans = cloudAndParcelDao.getLibraryBookingPlansSnapshot()
                    for (lp in latestLocalPlans) {
                        if (lp.executionMode == BookingExecutionMode.CLOUD_HOSTED.wireName &&
                            lp.id !in authoritativeServerMergedPlanIds && !lp.hasUnresolvedBooking() &&
                            requestedPlans[lp.id] == lp && lp.status !in terminalRemoteStates &&
                            cloudIdentityRepository.doesCloudPlanBelongToActiveAccount(lp, syncedCloudUserId, activeStuNo.orEmpty()) &&
                            (lp.id in reconfirmSet ||
                                (verifiedSnapshot.needsReconfirmationBindingStudentNos.isNotEmpty() &&
                                    lp.status in setOf("ARMED", "PRECHECK_OK", "FINAL_CHECK_OK")))
                        ) {
                            LibrarySeatAlarmSubsystem.cancelPlanAlarms(appContext, lp.id, knownGeneration = lp.generation)
                            cloudAndParcelDao.upsertLibraryBookingPlan(
                                lp.copy(
                                    status = "NEEDS_RECONFIRMATION",
                                    stateVersion = lp.stateVersion + 1,
                                    lastDiagnosticMessage = "需要重新确认授权：云端授权世代已变更，请点击「重新确认授权并恢复同步」后继续云端托管抢座",
                                    updatedAtEpochMillis = now
                                )
                            )
                        }
                    }
                }
                // 上述本地写入和缓存发布共享擦除、学号及云身份屏障，失败或迟到的响应不留学号键。
                requireCurrentSync()
                checkSession()
                authUpdate.publish()
                verifiedSnapshot
            }

            val rawCampusContent = committed.campusContentRawJson
            if (!rawCampusContent.isNullOrBlank()) {
                runtimePort.wiper.withProfileDataAccess(start.generation, requireConfiguration = false) {
                    preferences.edit { prefs ->
                        prefs[CampusRepositoryPrefKeys.CLOUD_CAMPUS_CONTENT_JSON] = rawCampusContent
                        prefs[CampusRepositoryPrefKeys.CLOUD_CAMPUS_CONTENT_SYNCED_MS] = now
                    }
                } ?: error("档案清除期间已停止缓存写回")
            }

            requireCurrentSync()
            if (parcelChanged) {
                notifyScheduleOrPolicyChanged("PARCEL_CLOUD_SYNCED")
            }
            if (!committed.parcelSnapshotComplete || parcelConflict) {
                val message = if (parcelConflict) "部分运单归属无法核实，已保留本机记录" else "云端快递清单不完整，已保留本机记录"
                val other = committed.syncSummaryMessage.takeUnless { committed.syncStatus == "FULLY_SYNCED" }
                committed.copy(
                    parcelSnapshotComplete = false, addedParcelCount = addedParcelCount,
                    syncStatus = if (other == null) "PARTIAL_PARCELS" else committed.syncStatus,
                    syncSummaryMessage = listOfNotNull(other, message).joinToString("。")
                )
            } else committed.copy(addedParcelCount = addedParcelCount)
            }
        }
    }

    /**
     * 显式重新确认当前学校绑定与本地待确认的云端预约计划，在新授权世代下恢复同步
     */
    suspend fun reconfirmAndRestoreCloudBookingPlans(): Result<CloudSyncSnapshotResult> = withContext(Dispatchers.IO) {
        runCatching {
            requireActiveSession()
            val transport = checkNotNull(cloudHttpTransportForTest) {
                "请前往学校官方入口手动办理座位预约或管理座位"
            }
            CampusCloudOidcHelper.configurePersistentAuthStorageDir(
                java.io.File(appContext.filesDir, "cloud_auth_provenance")
            )
            val bindingAtStart = cloudAndParcelDao.getCloudIdentityBindingSnapshot()
                ?: throw IllegalStateException("尚未连接 XPeach 通行证")
            val expectedCloudUserId = bindingAtStart.cloudUserId.trim()
            if (expectedCloudUserId.isEmpty()) {
                throw IllegalStateException("当前 XPeach 通行证标识异常，请重新登录")
            }
            val token = cloudIdentityRepository.resolveValidCloudAccessToken(forceRefresh = false)
            if (token.isBlank()) {
                throw IllegalStateException("云端会话已过期，请重新登录 XPeach 通行证")
            }
            val (localStudentNo, localDelegatedSecret) = cloudIdentityRepository.buildDelegatedCredentialBundle()
            val prefsSnap = preferencesFlow.first()
            val studentNo = (localStudentNo ?: prefsSnap.savedStudentId.orEmpty()).trim()
            if (studentNo.isBlank()) {
                throw IllegalStateException("请先绑定并登录学校图书馆或教务账号")
            }
            val cloudBaseUrl = NetworkProxyConfig.normalizeCloudApiBaseUrl(
                prefsSnap.networkProxyConfig.customCloudApiBaseUrl
            )
            val plansSnapshot = cloudAndParcelDao.getLibraryBookingPlansSnapshot()
            val matchingPlans = plansSnapshot.filter {
                it.executionMode == BookingExecutionMode.CLOUD_HOSTED.wireName &&
                    cloudIdentityRepository.doesCloudPlanBelongToActiveAccount(it, expectedCloudUserId, studentNo) &&
                    it.status in setOf("NEEDS_RECONFIRMATION", "ARMED", "PRECHECK_OK", "FINAL_CHECK_OK")
            }
            val expectedStateVersionsById = matchingPlans.associate { it.id to it.stateVersion }
            val plansToReconfirm = matchingPlans.map { plan ->
                val seats = plan.preferredSeatLabel
                    .split(",", "，", "、", "/", "|", ";", "；")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .ifEmpty { listOf(plan.preferredSeatLabel.trim().ifBlank { "01桌 B座" }) }
                cn.edu.haut.campus.core.campusservices.CloudUnsyncedPlanUpsertDto(
                    planId = plan.id,
                    targetLocalDate = plan.targetLocalDate,
                    targetLocalTime = plan.targetLocalTime,
                    areaName = plan.preferredAreaName.trim().ifBlank { "五层中区" },
                    candidateSeats = seats,
                    repeatDays = plan.repeatDays.coerceIn(1, 30),
                    remainingDays = plan.remainingDays.coerceIn(1, 30),
                    allowAlternativeSeat = plan.allowAlternativeSeat,
                    studentNo = studentNo
                )
            }
            val reconfirmed = CampusCloudOidcHelper.reconfirmSchoolBindingAndPlans(
                accessToken = token,
                studentNo = studentNo,
                delegatedSecret = localDelegatedSecret.orEmpty(),
                plansToReconfirm = plansToReconfirm,
                cloudBaseUrl = cloudBaseUrl,
                httpTransport = transport
            )
            if (!reconfirmed) {
                throw IllegalStateException("重新确认学校授权失败，请检查网络连接后重试")
            }
            val now = System.currentTimeMillis()
            withBookingCommit { liveStu ->
                val liveBinding = cloudAndParcelDao.getCloudIdentityBindingSnapshot()
                if (liveBinding == null || liveBinding.cloudUserId.trim() != expectedCloudUserId || liveStu != studentNo) {
                    throw IllegalStateException("重新确认授权期间账号或学号已切换，已停止恢复旧会话计划")
                }
                database.withTransaction {
                    for ((planId, expectedVer) in expectedStateVersionsById) {
                        val currentRow = cloudAndParcelDao.getLibraryBookingPlanById(planId) ?: continue
                        if (currentRow.executionMode == BookingExecutionMode.CLOUD_HOSTED.wireName &&
                            cloudIdentityRepository.doesCloudPlanBelongToActiveAccount(currentRow, expectedCloudUserId, studentNo) &&
                            currentRow.status == "NEEDS_RECONFIRMATION" &&
                            currentRow.stateVersion == expectedVer
                        ) {
                            cloudAndParcelDao.upsertLibraryBookingPlan(
                                currentRow.copy(
                                    status = "ARMED",
                                    stateVersion = currentRow.stateVersion + 1,
                                    ownerCloudUserId = expectedCloudUserId,
                                    ownerStudentId = currentRow.ownerStudentId?.takeIf { it.isNotBlank() } ?: studentNo,
                                    lastDiagnosticMessage = "已重新确认云端授权，正在同步恢复云端托管抢座",
                                    updatedAtEpochMillis = now
                                )
                            )
                        }
                    }
                }
            }
            syncWithCampusCloud().getOrThrow()
        }
    }


    /** 教务同步编排仍使用 facade 同一会话门禁；由 runtimePort 原位回连。 */
    private fun requireActiveSession() = runtimePort.requireActiveSession()

    private suspend fun ensureSeasonalTermRolloverIfNeeded(today: LocalDate = LocalDate.now(timeZone)) =
        termRepository.ensureSeasonalTermRolloverIfNeeded(today)

    private suspend fun saveStudentProfile(profile: StudentProfile) =
        gradesRepository.saveStudentProfile(profile)

    private suspend fun ensureTermExistsAndUpdateCalendar(
        termId: String,
        semesterStart: LocalDate? = null,
        totalWeeks: Int? = null,
        setCurrent: Boolean = false
    ) = termRepository.ensureTermExistsAndUpdateCalendar(
        termId = termId,
        semesterStart = semesterStart,
        totalWeeks = totalWeeks,
        setCurrent = setCurrent
    )

    private suspend fun previewCourseImportDiff(
        termId: String,
        source: CourseSource,
        candidates: List<ImportCourseCandidate>
    ): ImportDiffPreview {
        // 常规排课与手动排好的实践课必须各自对账，缺少实践课分项时尤其不能随课表删除。
        check(source == CourseSource.OFFICIAL_JW)
        return environment.previewWebTimetable(termId, candidates).diff
    }

    private suspend fun commitCourseImportDiff(
        preview: ImportDiffPreview,
        overwriteUserConflicts: Boolean = false,
        setAsCurrentTerm: Boolean = true
    ) = timetableRepository.commitCourseImportDiff(
        preview = preview,
        overwriteUserConflicts = overwriteUserConflicts,
        setAsCurrentTerm = setAsCurrentTerm
    )

    /** 过渡兼容缝：Wiper 与 CampusServices runtimePort 在后续批次迁出前仍复用同一作用域构造。 */
    internal fun academicCredentialScopeForFacade(accountId: String): AcademicCredentialScope =
        academicCredentialScope(accountId)

    /** 过渡兼容缝：facade 初始化与既有 runtimePort 原位进入同一 legacy 迁移实现。 */
    internal suspend fun migrateLegacyAcademicCredentialsIfNeededForFacade() =
        migrateLegacyAcademicCredentialsIfNeeded()

    /** 先核实请求发起时的擦除世代，再依次取凭据锁和业务锁。网络等待不占擦除屏障。 */
    private suspend fun <T> withAcademicWrite(start: ProfileDataWipeState, block: suspend () -> T): T {
        requireActiveSession()
        check(start.allowsAccess) { "清除期间不能发起教务同步" }
        val written = runtimePort.wiper.withProfileDataAccess(start.generation, requireConfiguration = false) {
            requireActiveSession()
            Result.success(block())
        } ?: error("档案已清除，已丢弃此前的教务请求")
        return written.getOrThrow()
    }

    suspend fun fetchAcademicData(
        studentId: String,
        passwordPlain: String,
        xnm: String,
        xqm: String,
        start: ProfileDataWipeState,
        expectedAccountId: String? = null
    ): Result<HautLiveSyncResult> {
        requireActiveSession()
        check(start.allowsAccess && runtimePort.wiper.wipeState.value == start) { "档案已清除，请重新发起教务同步" }
        return HautLiveAcademicClient.fetchLiveAcademicData(studentId, passwordPlain, xnm, xqm) { publish ->
            withAcademicWrite(start) {
                academicCredentialMutex.withLock {
                    if (expectedAccountId != null) requireCurrentAcademicAccount(expectedAccountId)
                    publish()
                }
            }
        }
    }

    suspend fun setAutoSyncEnabled(enabled: Boolean, start: ProfileDataWipeState = runtimePort.wiper.wipeState.value) {
        withAcademicWrite(start) {
            preferences.edit { it[CampusRepositoryPrefKeys.AUTO_SYNC_ENABLED] = enabled }
        }
    }

    suspend fun saveAuthorizedSyncCredentials(
        studentId: String,
        passwordPlain: String,
        xnm: String,
        xqm: String,
        start: ProfileDataWipeState = runtimePort.wiper.wipeState.value
    ) = withContext(Dispatchers.IO) {
        withAcademicWrite(start) { saveCredentialsForCurrentRequest(studentId, passwordPlain, xnm, xqm) }
    }

    private suspend fun saveCredentialsForCurrentRequest(
        studentId: String, passwordPlain: String, xnm: String, xqm: String
    ): Result<Unit>? {
        check(supportsHautServices) { "当前学校教务登录尚未适配，可使用离线导入" }
        return academicCredentialMutex.withLock {
            val previousPrefs = preferences.data.first()
            val previousId = previousPrefs[CampusRepositoryPrefKeys.ACADEMIC_CREDENTIAL_ACCOUNT_ID]
            val accountId = UUID.randomUUID().toString()
            val scope = academicCredentialScope(accountId)
            try {
                val previousStudentId = previousId?.let { prevAccId ->
                    (academicCredentialVault.read(academicCredentialScope(prevAccId)) as? AcademicCredentialReadResult.Available)
                        ?.credentials?.use { it.studentId }
                }?.trim() ?: previousPrefs[CampusRepositoryPrefKeys.LEGACY_SAVED_STUDENT_ID]?.trim().orEmpty()
                academicCredentialVault.save(scope, studentId, passwordPlain)
                preferences.edit { prefs ->
                    prefs[CampusRepositoryPrefKeys.ACADEMIC_CREDENTIAL_ACCOUNT_ID] = accountId
                    prefs[CampusRepositoryPrefKeys.ACADEMIC_REAUTH_REQUIRED] = false
                    prefs.remove(CampusRepositoryPrefKeys.LEGACY_SAVED_STUDENT_ID)
                    prefs.remove(CampusRepositoryPrefKeys.LEGACY_SAVED_PASSWORD_BASE64)
                    prefs[CampusRepositoryPrefKeys.SAVED_SYNC_XNM] = xnm
                    prefs[CampusRepositoryPrefKeys.SAVED_SYNC_XQM] = xqm
                    // 凭据落盘不代表四个教务分项都成功。同步时间只由完整提交更新。
                }
                runtimePort.revokeLibrarySeatSessionLocked()
                val nextStudentId = studentId.trim()
                if (previousStudentId != nextStudentId) {
                    cloudIdentityRepository.isolateBookingPlansForStudentSwitch(previousStudentId, System.currentTimeMillis())
                }
            } catch (error: Exception) {
                runCatching { academicCredentialVault.delete(scope) }
                if (error is kotlinx.coroutines.CancellationException) throw error
                throw IllegalStateException("教务凭据无法安全保存，请重新登录；本地课表和成绩已保留")
            }
            previousId?.let { runCatching { academicCredentialVault.delete(academicCredentialScope(it)) } }
        }
    }

    private fun academicCredentialScope(accountId: String) = AcademicCredentialScope(
        schoolId = schoolId,
        accountId = accountId,
        providerId = if (supportsHautServices) "haut-zf-modern" else "offline"
    )

    /** 先保留稳定迁移引用；AES-GCM 密文回读成功后，在同一 DataStore 写入中删除旧学号和 Base64。 */
    private suspend fun migrateLegacyAcademicCredentialsIfNeeded() = withContext(Dispatchers.IO) {
        val current = preferences.data.first()
        if (current[CampusRepositoryPrefKeys.LEGACY_SAVED_PASSWORD_BASE64] == null &&
            current[CampusRepositoryPrefKeys.LEGACY_SAVED_STUDENT_ID] == null
        ) {
            return@withContext
        }
        academicCredentialMutex.withLock {
            val original = preferences.data.first()
            if (original[CampusRepositoryPrefKeys.LEGACY_SAVED_PASSWORD_BASE64] == null &&
                original[CampusRepositoryPrefKeys.LEGACY_SAVED_STUDENT_ID] == null
            ) {
                return@withLock
            }
            val accountId = original[CampusRepositoryPrefKeys.ACADEMIC_CREDENTIAL_ACCOUNT_ID] ?: UUID.randomUUID().toString()
            preferences.edit { prefs ->
                prefs[CampusRepositoryPrefKeys.ACADEMIC_CREDENTIAL_ACCOUNT_ID] = accountId
            }
            val migrated = migrateLegacyAcademicCredentials(
                vault = academicCredentialVault,
                scope = academicCredentialScope(accountId),
                studentId = original[CampusRepositoryPrefKeys.LEGACY_SAVED_STUDENT_ID],
                encodedPassword = original[CampusRepositoryPrefKeys.LEGACY_SAVED_PASSWORD_BASE64]
            )
            preferences.edit { prefs ->
                prefs.remove(CampusRepositoryPrefKeys.LEGACY_SAVED_STUDENT_ID)
                prefs.remove(CampusRepositoryPrefKeys.LEGACY_SAVED_PASSWORD_BASE64)
                prefs[CampusRepositoryPrefKeys.ACADEMIC_REAUTH_REQUIRED] = !migrated
                if (!migrated) prefs[CampusRepositoryPrefKeys.AUTO_SYNC_ENABLED] = false
            }
        }
    }

    /** 网页渠道只允许完整分项进入替换流程。文件导入的覆盖选择不适用于网页同步。 */
    suspend fun applyWebAcademicSync(
        snapshot: WebAcademicSnapshot,
        start: ProfileDataWipeState = runtimePort.wiper.wipeState.value
    ): WebAcademicSnapshot = withAcademicWrite(start) { applyCurrentWebSnapshot(snapshot) }

    private suspend fun applyCurrentWebSnapshot(snapshot: WebAcademicSnapshot): WebAcademicSnapshot {
        check(supportsHautServices) { "当前学校不接受工大教务同步数据" }
        require(snapshot.termId.isNotBlank())
        var result = snapshot
        snapshot.grades.rowsOrNull?.let { grades ->
            if (!gradesRepository.replaceOfficialGrades(grades, "web-grades-import")) {
                result = result.copy(grades = WebAcademicRows.Partial)
            }
        }
        snapshot.targetExams.rowsOrNull?.let { exams ->
            if (!examRepository.replaceOfficialExams(exams, setOf(snapshot.termId), "web-exams-import")) {
                result = result.copy(targetExams = WebAcademicRows.Partial)
            }
        }
        snapshot.otherExams.rowsOrNull?.let { exams ->
            val terms = exams.mapTo(mutableSetOf()) { it.termId }
            if (snapshot.termId in terms || !examRepository.replaceOfficialExams(exams, terms, "web-exams-import")) {
                result = result.copy(otherExams = WebAcademicRows.Partial)
            }
        }

        // 课表响应无效时，连同依附于该响应的待排课、校历、学籍、激活学期和刷新时间一起保留。
        val candidates = snapshot.timetable.rowsOrNull ?: return if (snapshot.practices.rowsOrNull != null) {
            result.copy(practices = WebAcademicRows.Partial)
        } else result
        val termId = snapshot.termId
        val pending = snapshot.practices.rowsOrNull?.let {
            try {
                it.toUnscheduledEntities(termId)
            } catch (_: IllegalArgumentException) {
                result = result.copy(practices = WebAcademicRows.Partial)
                null
            }
        }
        val preview = environment.previewWebTimetable(termId, candidates)
        try {
            timetableRepository.commitCourseImportSnapshot(
                preview = preview.diff,
                overwriteUserConflicts = false,
                setAsCurrentTerm = false,
                actor = Actor.SYNC
            ) {
                dao.requireCurrentWebTimetable(preview)
                snapshot.studentProfile?.let { saveStudentProfile(it) }
                ensureTermExistsAndUpdateCalendar(
                    termId = termId,
                    semesterStart = snapshot.calendar?.first,
                    totalWeeks = snapshot.calendar?.second,
                    setCurrent = false
                )
                if (pending != null) replacePracticalCourses(termId, pending, overwriteUserConflicts = false)
            }
        } catch (_: CourseImportConflictException) {
            return result.copy(
                timetable = WebAcademicRows.Partial,
                practices = if (pending == null) result.practices else WebAcademicRows.Partial
            )
        }
        val viewing = finishAcademicImport(
            targetTermId = termId,
            preferredTermId = termId,
            today = LocalDate.now(timeZone),
            rememberTarget = false,
            complete = result.complete
        )
        return result.copy(viewingTermId = viewing)
    }

    private suspend fun replacePracticalCourses(
        targetTermId: String,
        incomingUnscheduledEntities: List<UnscheduledAcademicCourseEntity>,
        overwriteUserConflicts: Boolean
    ) {
        environment.academicEntityWritePort.writeMany(
            refsProvider = {
                if (!overwriteUserConflicts) {
                    emptyList()
                } else {
                    dao.getCoursesSnapshot()
                        .filter {
                            it.source == CourseSource.OFFICIAL_JW.name &&
                                it.externalId?.startsWith("sjk:$targetTermId:") == true
                        }
                        .map { environment.academicRef(EntityType.COURSE, it.id) }
                }
            },
            actor = Actor.SYNC,
            actorDetail = "sync-practical-course-cleanup",
            writeGroupId = "sync-practical-course-cleanup:" + UUID.randomUUID().toString()
        ) {
            database.withTransaction {
            val allRules = dao.getRulesSnapshot()
            val allCourses = dao.getCoursesSnapshot()
            if (overwriteUserConflicts) {
                val oldPracticalCourses = allCourses.filter {
                    it.source == CourseSource.OFFICIAL_JW.name &&
                        it.externalId?.startsWith("sjk:$targetTermId:") == true
                }
                val oldPracticalCourseIds = oldPracticalCourses.map { it.id }.toSet()
                val oldPracticalRules = allRules.filter {
                    it.termId == targetTermId && (it.id.startsWith("r_prac_") || it.courseId in oldPracticalCourseIds)
                }
                oldPracticalRules.forEach { r ->
                    dao.deleteRuleById(r.id)
                    dao.deleteOccurrenceOverridesByRuleId(r.id)
                }
                oldPracticalCourses.forEach { c ->
                    dao.deleteCourseById(c.id)
                }
            }
            val scheduledUserCourseIds = dao.getRulesSnapshot()
                .filter { it.termId == targetTermId && it.userModified }
                .map { it.courseId }
                .toSet()
            val scheduledPracticalExternalIds = dao.getCoursesSnapshot()
                .filter {
                    it.id in scheduledUserCourseIds &&
                        it.source == CourseSource.OFFICIAL_JW.name &&
                        it.userModified &&
                        it.externalId?.startsWith("sjk:$targetTermId:") == true
                }
                .mapNotNull { it.externalId }
                .toSet()
            val remainingUnscheduledEntities = if (overwriteUserConflicts) {
                incomingUnscheduledEntities
            } else {
                incomingUnscheduledEntities.filter {
                    "sjk:$targetTermId:${it.sourceKey}" !in scheduledPracticalExternalIds
                }
            }
            dao.clearUnscheduledCoursesForTerm(targetTermId)
            dao.upsertUnscheduledCourses(remainingUnscheduledEntities)
            }
        }
    }

    /**
     * 应用全部实时教务同步数据（学籍名片 + 课表差异合并 + 成绩明细 + 期初/期中/期末全部考试安排）。
     */
    suspend fun applyLiveSyncData(
        syncData: HautLiveSyncResult,
        overwriteUserConflicts: Boolean = false,
        rememberTarget: Boolean = true,
        start: ProfileDataWipeState = runtimePort.wiper.wipeState.value
    ): HautLiveSyncResult = withAcademicWrite(start) {
        applyCurrentLiveSnapshot(syncData, LocalDate.now(timeZone), overwriteUserConflicts, rememberTarget)
    }

    internal suspend fun applyLiveSyncDataForDate(
        syncData: HautLiveSyncResult,
        today: LocalDate,
        overwriteUserConflicts: Boolean = false,
        rememberTarget: Boolean = true
    ): HautLiveSyncResult = withAcademicWrite(runtimePort.wiper.wipeState.value) {
        applyCurrentLiveSnapshot(syncData, today, overwriteUserConflicts, rememberTarget)
    }

    private suspend fun applyCurrentLiveSnapshot(
        syncData: HautLiveSyncResult, today: LocalDate, overwriteUserConflicts: Boolean, rememberTarget: Boolean
    ): HautLiveSyncResult {
        check(supportsHautServices) { "当前学校不接受工大教务同步数据" }
        syncData.studentProfile?.let { profile ->
            saveStudentProfile(profile)
        }
        val gradesRejected = syncData.gradesComplete &&
            !gradesRepository.replaceOfficialGrades(syncData.gradeAttempts, "grades-import")
        // 历年查询可能含目标学期的行，只有该学期的独立查询成功才允许替换它。
        val completedTerms = syncData.completedExamTermIds.toMutableSet()
        if (syncData.examsComplete && completedTerms.isEmpty()) {
            syncData.examItems.mapTo(completedTerms) { it.termId }
        }
        if (syncData.targetTermExamsComplete) {
            completedTerms.add(syncData.termId)
        } else {
            completedTerms.remove(syncData.termId)
        }
        val examsRejected = !examRepository.replaceOfficialExams(
            syncData.examItems.filter { it.termId in completedTerms }, completedTerms, "exams-import"
        )
        for ((sibTermId, sibCandidates) in syncData.additionalTermTimetables) {
            if (sibTermId == syncData.termId) continue
            val sibCal = syncData.additionalTermCalendars[sibTermId]
            ensureTermExistsAndUpdateCalendar(
                termId = sibTermId,
                semesterStart = sibCal?.first,
                totalWeeks = sibCal?.second,
                setCurrent = false
            )
            val sibDiff = previewCourseImportDiff(
                termId = sibTermId,
                source = CourseSource.OFFICIAL_JW,
                candidates = sibCandidates
            )
            commitCourseImportDiff(
                preview = sibDiff,
                overwriteUserConflicts = overwriteUserConflicts,
                setAsCurrentTerm = false
            )
        }
        val targetTermId = syncData.termId
        if (syncData.practicesComplete) {
            replacePracticalCourses(
                targetTermId,
                syncData.unscheduledCourses.toUnscheduledEntities(targetTermId),
                overwriteUserConflicts
            )
        }
        val keepTarget = targetTermId == AcademicTermResolver.defaultTermId(today) ||
            syncData.timetableCandidates.isNotEmpty() ||
            syncData.unscheduledCourses.isNotEmpty() ||
            syncData.examItems.any { it.termId == targetTermId }
        val preferredTermId = if (keepTarget) targetTermId else {
            syncData.additionalTermTimetables.entries
                .filter { (id, candidates) -> candidates.isNotEmpty() && termRepository.isTermOlderThan(targetTermId, id) }
                .minOfOrNull { it.key } ?: targetTermId
        }

        ensureTermExistsAndUpdateCalendar(
            termId = targetTermId,
            semesterStart = syncData.semesterStart,
            totalWeeks = syncData.totalWeeks,
            setCurrent = false
        )
        val diff = previewCourseImportDiff(
            termId = targetTermId,
            source = CourseSource.OFFICIAL_JW,
            candidates = syncData.timetableCandidates
        )
        commitCourseImportDiff(
            preview = diff,
            overwriteUserConflicts = overwriteUserConflicts,
            setAsCurrentTerm = false
        )
        val viewing = finishAcademicImport(
            targetTermId, preferredTermId, today, rememberTarget,
            complete = syncData.practicesComplete && syncData.syncWarnings.isEmpty() && !gradesRejected && !examsRejected
        )
        return syncData.copy(
            viewingTermId = viewing,
            gradesComplete = syncData.gradesComplete && !gradesRejected,
            examsComplete = syncData.examsComplete && !examsRejected,
            targetTermExamsComplete = syncData.targetTermExamsComplete && !examsRejected,
            completedExamTermIds = if (examsRejected) emptySet() else completedTerms,
            syncWarnings = syncData.syncWarnings + listOfNotNull(
                if (gradesRejected) "成绩与本机记录冲突，已保留原成绩" else null,
                if (examsRejected) "考试与本机记录冲突，已保留原考试" else null
            )
        )
    }

    /** 课表提交不顺带改写后台参数。提交完再检查手动锁定，最后回读与各页面共享的查看学期。 */
    private suspend fun finishAcademicImport(
        targetTermId: String,
        preferredTermId: String,
        today: LocalDate,
        rememberTarget: Boolean,
        complete: Boolean
    ): String {
        val context = termRepository.currentTermContext(today)
        val changeViewing = !context.isLockedByUser && dao.getCurrentTerm()?.id != preferredTermId
        if (changeViewing) dao.setCurrentTerm(preferredTermId)
        val (year, semester) = HautAcademicEndpoints.fromTermId(targetTermId)
        val now = System.currentTimeMillis()
        preferences.edit { prefs ->
            if (rememberTarget && !context.isLockedByUser) {
                prefs[CampusRepositoryPrefKeys.SAVED_SYNC_XNM] = year
                prefs[CampusRepositoryPrefKeys.SAVED_SYNC_XQM] = semester
            }
            if (complete) {
                prefs[CampusRepositoryPrefKeys.LAST_ACADEMIC_DATA_SYNC_MS] = now
                prefs[CampusRepositoryPrefKeys.LAST_ACADEMIC_DATA_SYNC_TERM_ID] = preferredTermId
                val backgroundYear = prefs[CampusRepositoryPrefKeys.SAVED_SYNC_XNM]
                val backgroundSemester = prefs[CampusRepositoryPrefKeys.SAVED_SYNC_XQM]
                val backgroundTerm = if (backgroundYear != null && backgroundSemester != null) {
                    HautAcademicEndpoints.toTermId(backgroundYear, backgroundSemester)
                } else context.naturalTermId
                if (targetTermId == backgroundTerm) prefs[CampusRepositoryPrefKeys.LAST_AUTO_SYNC_MS] = now
            }
        }
        if (changeViewing) runtimePort.notifyScheduleOrPolicyChanged("TERM_CHANGED")
        return termRepository.currentTermContext(today).viewingTermId
    }

    /**
     * 后台或一键动态刷新：使用本地已授权保存的教务凭据，从正方教务系统拉取最新课表、期初/期中/期末考试安排与成绩。
     * @param force 若为 false，则距离上次自动同步不足 15 分钟时跳过，避免频繁请求。
     */
    suspend fun performDynamicAcademicSync(
        force: Boolean = false,
        requestedTermId: String? = null,
        start: ProfileDataWipeState = runtimePort.wiper.wipeState.value
    ): Result<HautLiveSyncResult>? = performDynamicAcademicSyncWith(force, requestedTermId, start, ::fetchAcademicData)

    private val dynamicSyncMutex = Mutex()

    private class AcademicReadRequest(
        val accountId: String, val credentials: AcademicCredentials, val year: String, val semester: String
    )

    private suspend fun requireCurrentAcademicAccount(accountId: String) {
        check(preferences.data.first()[CampusRepositoryPrefKeys.ACADEMIC_CREDENTIAL_ACCOUNT_ID] == accountId) {
            "教务账号已变更，请重新同步"
        }
    }

    private suspend fun prepareAcademicRead(force: Boolean, requestedTermId: String?): AcademicReadRequest? {
        migrateLegacyAcademicCredentialsIfNeeded()
        ensureSeasonalTermRolloverIfNeeded()
        return academicCredentialMutex.withLock {
            val prefs = preferences.data.first()
            val lastSyncMs = prefs[CampusRepositoryPrefKeys.LAST_AUTO_SYNC_MS] ?: 0L
            if (!force && (prefs[CampusRepositoryPrefKeys.AUTO_SYNC_ENABLED] == false ||
                    System.currentTimeMillis() - lastSyncMs < 15 * 60 * 1000L)
            ) return@withLock null
            val accountId = prefs[CampusRepositoryPrefKeys.ACADEMIC_CREDENTIAL_ACCOUNT_ID] ?: return@withLock null
            val requested = requestedTermId?.let(HautAcademicEndpoints::fromTermId)
            val today = LocalDate.now(timeZone)
            val year = requested?.first ?: prefs[CampusRepositoryPrefKeys.SAVED_SYNC_XNM]
                ?: AcademicTermResolver.defaultAcademicYearCode(today)
            val semester = requested?.second ?: prefs[CampusRepositoryPrefKeys.SAVED_SYNC_XQM]
                ?: AcademicTermResolver.defaultSemesterCode(today)
            val read = academicCredentialVault.read(academicCredentialScope(accountId))
            if (read !is AcademicCredentialReadResult.Available) {
                requireAcademicReauthentication()
                throw AcademicReadException("SESSION_EXPIRED", "安全凭据已失效，请重新登录，本地课表和成绩已保留")
            }
            AcademicReadRequest(accountId, read.credentials, year, semester)
        }
    }

    private suspend fun requireAcademicReauthentication() {
        preferences.edit {
            it[CampusRepositoryPrefKeys.AUTO_SYNC_ENABLED] = false
            it[CampusRepositoryPrefKeys.ACADEMIC_REAUTH_REQUIRED] = true
        }
    }

    internal suspend fun performDynamicAcademicSyncWith(
        force: Boolean,
        requestedTermId: String?,
        start: ProfileDataWipeState,
        fetch: suspend (String, String, String, String, ProfileDataWipeState, String?) -> Result<HautLiveSyncResult>
    ): Result<HautLiveSyncResult>? = withContext(Dispatchers.IO) {
        requireActiveSession()
        if (!supportsHautServices) return@withContext Result.failure(IllegalStateException("当前学校教务登录尚未适配，可使用离线导入"))
        dynamicSyncMutex.withLock {
            try {
                val request = withAcademicWrite(start) { prepareAcademicRead(force, requestedTermId) }
                    ?: return@withLock null
                val result = request.credentials.use {
                    fetch(it.studentId, it.passwordPlain, request.year, request.semester, start, request.accountId)
                }
                withAcademicWrite(start) {
                    academicCredentialMutex.withLock {
                        requireCurrentAcademicAccount(request.accountId)
                        val failure = result.exceptionOrNull()
                        if (failure is kotlinx.coroutines.CancellationException) throw failure
                        if (failure is AcademicReadException && failure.code in setOf(
                                "AUTH_REJECTED", "CAPTCHA_REQUIRED", "SESSION_EXPIRED", "MANUAL_VERIFICATION"
                            )
                        ) requireAcademicReauthentication()
                        result.map { data ->
                            applyCurrentLiveSnapshot(data, LocalDate.now(timeZone), false, requestedTermId == null)
                        }
                    }
                }
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (failure: AcademicReadException) {
                Result.failure(failure)
            } catch (_: Exception) {
                Result.failure(IllegalStateException("教务同步未完成，请检查账号和档案后重试"))
            }
        }
    }
}
