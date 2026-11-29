package cn.edu.haut.campus.core.database

import android.content.Context
import androidx.room.withTransaction
import cn.edu.haut.campus.core.campusservices.BookingExecutionMode
import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper
import cn.edu.haut.campus.core.campusservices.DualEngineReservationPlanner
import cn.edu.haut.campus.core.campusservices.HautLibrarySeatAuthClient
import cn.edu.haut.campus.core.campusservices.LibraryBookingSchoolWindow
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionOwner
import cn.edu.haut.campus.core.model.NetworkProxyConfig
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 微桃 → 🍑 整数/小数自适应显示（1.0 显示为 "1"，0.5 显示为 "0.5"） */
private fun formatMicropeachAsPeach(micropeach: Long): String {
    val whole = micropeach / 10_000L
    val rem = micropeach % 10_000L
    return if (rem == 0L) whole.toString() else (micropeach / 10_000.0).toString()
}

/**
 * 云端预约计划报价漂移冲突（R3 §5 价格钉死诚实再确认）：
 * 客户端按创建时向用户展示的价格提交 expected_price_micropeach，云端调价后以 409 拒绝。
 * UI 必须如实向用户展示新旧价格并等待其重新发起创建——绝不自动按新价静默重试，
 * 否则会在用户不知情的情况下改签合同价格。
 */
class CloudPlanPriceDriftException(
    /** 创建时向用户展示/钉入请求的价格（微桃） */
    val expectedPriceMicropeach: Long,
    /** 云端错误 detail 中返回的现行价格（微桃），云端未提供时为 null */
    val currentPriceMicropeach: Long?,
    serverReason: String?,
    /** 预取报价短路时带回的完整新报价（quote_id/截止时间），409 路径为 null */
    val proposedQuote: cn.edu.haut.campus.core.campusservices.CloudReservationQuote? = null
) : IllegalStateException(
    buildString {
        append("云端抢座价格已调整")
        if (currentPriceMicropeach != null && currentPriceMicropeach != expectedPriceMicropeach) {
            append("：您创建时看到的价格为 ")
            append(formatMicropeachAsPeach(expectedPriceMicropeach))
            append(" 🍑，云端最新价格为 ")
            append(formatMicropeachAsPeach(currentPriceMicropeach))
            append(" 🍑")
        }
        serverReason?.takeIf { it.isNotBlank() }?.let { append("（").append(it).append("）") }
        append("。请核实最新价格后重新创建计划")
    }
)

/**
 * 图书馆预约计划创建、归属可见性与既有云端计划交接。
 */
class LibraryBookingPlanRepository internal constructor(
    private val environment: CampusRepositoryEnvironment,
    private val appContext: Context,
    private val cloudIdentityRepository: CloudIdentityRepository,
    private val runtimePort: LibraryBookingRuntimePort
) {
    private val database = environment.database
    private val cloudAndParcelDao = database.cloudAndParcelDao()

    private val preferencesFlow: Flow<AppPreferencesState>
        get() = runtimePort.preferencesFlow

    private val cloudHttpTransportForTest: CloudHttpTransportForTest?
        get() = runtimePort.cloudHttpTransportForTest()

    private val repoScope
        get() = runtimePort.repoScope

    private val profileId: String
        get() = environment.accountProfile.id

    private val schoolId: String
        get() = environment.accountProfile.schoolId

    private fun requireActiveSession() = runtimePort.requireActiveSession()

    private suspend fun syncWithCampusCloud() = runtimePort.syncWithCampusCloud()

    private suspend fun <T> withBookingOwner(block: suspend (LibraryBookingOwner?) -> T): T =
        cloudIdentityRepository.withBookingOperationOwner({ runtimePort.activeSessionGeneration }, block)

    private suspend fun <T> withCurrentBookingOwner(expected: LibraryBookingOwner, block: suspend () -> T): T =
        withBookingOwner { current ->
            check(current == expected) { "账号或会话已变化，请刷新预约记录" }
            block()
        }

    private suspend fun requireCurrentPlan(snapshot: LibraryBookingPlanEntity) {
        check(cloudAndParcelDao.getLibraryBookingPlanById(snapshot.id) == snapshot) {
            "预约计划已变化，请刷新后重试"
        }
    }

    /**
     * 仅测试用：云端计划"401→令牌刷新→重提交"窗口的确定性闩锁（生产恒为 null）。
     * 存储保留原 Volatile 语义，门面只做 get/set 委托。
     */
    @Volatile
    internal var cloudSubmitRetryBarrierHookForTest: (suspend () -> Unit)? = null

    val allLibraryBookingPlansForAuditFlow: Flow<List<LibraryBookingPlanEntity>> =
        cloudAndParcelDao.observeLibraryBookingPlans()

    /** 无法证明唯一归属的升级遗留记录（待认领/本地审计专用，普通登录账号页面与同步不可见） */
    val unattributedLegacyBookingPlansFlow: Flow<List<LibraryBookingPlanEntity>> =
        cloudAndParcelDao.observeLibraryBookingPlans().map { plans ->
            plans.filter(cloudIdentityRepository::isUnattributedLegacyBookingPlan)
        }


    val libraryBookingPlansFlow: Flow<List<LibraryBookingPlanEntity>> =
        combine(
            cloudAndParcelDao.observeLibraryBookingPlans(),
            cloudIdentityRepository.cloudBindingProjection,
            preferencesFlow
        ) { plans, cloud, prefs ->
            plans.filter { plan ->
                if (cloud.blocked && (plan.executionMode == BookingExecutionMode.CLOUD_HOSTED.wireName ||
                    !plan.ownerCloudUserId.isNullOrBlank())
                ) return@filter false
                cloudIdentityRepository.isBookingPlanVisibleToIdentity(
                    plan = plan,
                    activeCloudUserId = cloud.binding?.cloudUserId,
                    activeStudentId = prefs.savedStudentId
                )
            }
        }

    val librarySeatPageCloudScopes: Flow<LibrarySeatCloudScope>
        get() = cloudIdentityRepository.librarySeatPageCloudScopes

    val publishedLibrarySeatCloudGeneration
        get() = cloudIdentityRepository.publishedLibrarySeatCloudGeneration

    /** Room 的独立流只提供失效信号。 */
    val librarySeatPagePlanChanges: Flow<Unit> = combine(
        cloudAndParcelDao.observeLibraryBookingPlans(),
        cloudAndParcelDao.observeCloudIdentityBinding()
    ) { _, _ -> Unit }

    val cloudAccountBookingChanges: Flow<Unit> = combine(
        librarySeatPagePlanChanges, librarySeatPageCloudScopes, preferencesFlow.map { it.savedStudentId }.distinctUntilChanged()
    ) { _, _, _ -> Unit }

    /** 云账号卡片和历史行使用同一份锁内快照。独立的 Room/偏好流只负责触发重读。 */
    suspend fun publishCloudAccountBookings(publish: (CloudAccountBookings?) -> Unit) = withBookingOwner { owner ->
        if (owner == null || publishedLibrarySeatCloudGeneration.value != owner.cloudGeneration) {
            publish(null)
            return@withBookingOwner
        }
        val binding = cloudAndParcelDao.getCloudIdentityBindingSnapshot()
        val session = owner.cloudSession
        if (binding?.profileId != session?.profileId || binding?.cloudUserId != session?.cloudUserId ||
            binding?.ssoSubject != session?.ssoSubject
        ) {
            publish(null)
            return@withBookingOwner
        }
        val bookings = cloudAndParcelDao.getLibraryBookingPlansSnapshot().filter { plan ->
            plan.executionMode == BookingExecutionMode.CLOUD_HOSTED.wireName &&
                cloudIdentityRepository.isBookingPlanVisibleToIdentity(plan, session?.cloudUserId, owner.studentId)
        }
        publish(CloudAccountBookings(owner.profileId, owner.sessionGeneration, owner.cloudGeneration, binding, bookings))
    }

    fun observeLibrarySeatPagePlans(
        expectedOwner: LibrarySeatSessionOwner?,
        expectedCloud: LibrarySeatCloudScope
    ): Flow<LibrarySeatPagePlans?> = librarySeatPagePlanChanges.map {
        withBookingOwner { current -> readLibrarySeatPagePlansLocked(current, expectedOwner, expectedCloud) }
    }

    /** 最终 UI 发布和 Cloud 身份提交共用所有权锁。回调只更新状态，不能挂起。 */
    suspend fun publishLibrarySeatPagePlans(
        expectedOwner: LibrarySeatSessionOwner?,
        expectedCloud: LibrarySeatCloudScope,
        publish: (LibrarySeatPagePlans?) -> Unit
    ) = withBookingOwner { current ->
        publish(readLibrarySeatPagePlansLocked(current, expectedOwner, expectedCloud))
    }

    private suspend fun readLibrarySeatPagePlansLocked(
        current: LibraryBookingOwner?,
        expectedOwner: LibrarySeatSessionOwner?,
        expectedCloud: LibrarySeatCloudScope
    ): LibrarySeatPagePlans? {
        val studentId = expectedOwner?.studentNo.orEmpty()
        if (current == null || current.studentId != studentId ||
            current.credentialAccountId != expectedOwner?.credentialAccountId ||
            expectedCloud != LibrarySeatCloudScope(current.profileId, current.cloudGeneration, current.cloudSession) ||
            (expectedOwner != null && (expectedOwner.profileId != profileId ||
                expectedOwner.schoolId != schoolId || expectedOwner.sessionGeneration != current.sessionGeneration ||
                !cloudIdentityRepository.isLibrarySeatPageSchoolOwnerConfirmed(expectedOwner)))
        ) return null
        val binding = cloudAndParcelDao.getCloudIdentityBindingSnapshot()
        val session = current.cloudSession
        if (binding?.profileId != session?.profileId || binding?.cloudUserId != session?.cloudUserId ||
            binding?.ssoSubject != session?.ssoSubject
        ) return null
        val visible = cloudAndParcelDao.getLibraryBookingPlansSnapshot().filter { plan ->
            current.owns(plan, schoolId)
        }
        return LibrarySeatPagePlans(visible, binding)
    }

    suspend fun getAllLibraryBookingPlansForAuditSnapshot(): List<LibraryBookingPlanEntity> =
        cloudAndParcelDao.getLibraryBookingPlansSnapshot()

    suspend fun snapshotBookingSubmissionIdentity(): CampusRepository.BookingSubmissionIdentity =
        cloudIdentityRepository.withBookingStudentId { student ->
            snapshotBookingSubmissionIdentity(student.orEmpty())
        }

    private suspend fun snapshotBookingSubmissionIdentity(studentNo: String): CampusRepository.BookingSubmissionIdentity {
        val session = cloudIdentityRepository.snapshotCloudIdentitySession()
        val prefs = preferencesFlow.first()
        return CampusRepository.BookingSubmissionIdentity(
            profileId, session?.cloudUserId.orEmpty(), session?.generation ?: -1L,
            session?.apiBaseUrl ?: NetworkProxyConfig.normalizeCloudApiBaseUrl(prefs.networkProxyConfig.customCloudApiBaseUrl),
            studentNo
        )
    }

    suspend fun createDualEngineBookingPlan(
        executionMode: BookingExecutionMode,
        targetDate: LocalDate,
        targetTimeText: String,
        preferredAreaName: String,
        preferredSeatLabel: String,
        allowAlternativeSeat: Boolean = true,
        repeatDays: Int = 1,
        /**
         * 用户已重新确认的成交价（微桃）：云端调价 409 之后由 UI 诚实再确认路径传入。
         * 一旦存在用户确认的报价，本次创建钉入并持久化该价，绝不再回落覆盖为
         * executionMode 常量价；仅 CLOUD_HOSTED 模式消费该值（本机/提醒恒为 0），
         * 防止上一轮云端报价跨引擎/跨身份残留进入新的本机计划。
         */
        acceptedPriceMicropeach: Long? = null,
        nowEpochMillis: Long? = null,
        expectedIdentity: CampusRepository.BookingSubmissionIdentity? = null
    ): Result<LibraryBookingPlanEntity> = runCatching {
        requireActiveSession()
        val syntheticCloudTransport = cloudHttpTransportForTest
        check(executionMode != BookingExecutionMode.CLOUD_HOSTED || syntheticCloudTransport != null) {
            HautLibrarySeatAuthClient.OFFICIAL_MANUAL_ACTION_MESSAGE
        }
        val requestedAt = nowEpochMillis ?: System.currentTimeMillis()
        val planMode = if (executionMode == BookingExecutionMode.LOCAL_DEVICE) {
            BookingExecutionMode.MANUAL_REMINDER
        } else executionMode
        val schoolWindow = checkNotNull(LibraryBookingSchoolWindow.forSchool(schoolId)) { "当前学校没有已知的预约窗口" }
        CampusCloudOidcHelper.configurePersistentAuthStorageDir(
            java.io.File(appContext.filesDir, "cloud_auth_provenance")
        )
        val normalizedRepeatDays = repeatDays.coerceIn(1, 30)
        // 本次创建实际钉入/计费的单价：存在用户确认报价时一律用确认价，
        // 否则回退为该执行模式向用户展示过的常量价（绝不静默按云端新价改签）。
        val effectiveExpectedPriceMicropeach = if (planMode == BookingExecutionMode.CLOUD_HOSTED) {
            (acceptedPriceMicropeach ?: planMode.priceMicropeach).coerceAtLeast(0L)
        } else {
            planMode.priceMicropeach
        }
        val targetDateStr = targetDate.toString()
        val prefsSnap = preferencesFlow.first()
        val (ownerAtStart, activeBindingSnap, allPlansSnapshot) = withBookingOwner { owner ->
            Triple(
                checkNotNull(owner) { "请重新确认当前学校账号" },
                cloudAndParcelDao.getCloudIdentityBindingSnapshot(),
                cloudAndParcelDao.getLibraryBookingPlansSnapshot()
            )
        }
        val identitySessionAtStart = ownerAtStart.cloudSession
        val currentStudentNo = ownerAtStart.studentId
        val delegatedBundlePre = if (planMode == BookingExecutionMode.CLOUD_HOSTED) {
            cloudIdentityRepository.buildDelegatedCredentialBundle().second
        } else null
        if (expectedIdentity != null) {
            requireActiveSession()
            val actualIdentity = CampusRepository.BookingSubmissionIdentity(
                profileId, identitySessionAtStart?.cloudUserId.orEmpty(),
                identitySessionAtStart?.generation ?: -1L,
                identitySessionAtStart?.apiBaseUrl ?: NetworkProxyConfig.normalizeCloudApiBaseUrl(prefsSnap.networkProxyConfig.customCloudApiBaseUrl),
                currentStudentNo
            )
            check(actualIdentity == expectedIdentity) { "确认身份已变化，请刷新页面后重新确认创建" }
        }

        // 0) 跨引擎切换与同日同人防重协调：统一按真实学校身份（学号）与明确 owner 归属判重（不同人隔离不误伤，同一学号跨账号仍严格防重！）
        val existingForDate = allPlansSnapshot.filter { plan ->
            cloudIdentityRepository.isSamePersonBookingConflictCandidate(
                candidate = plan,
                targetLocalDate = targetDateStr,
                activeCloudUserId = activeBindingSnap?.cloudUserId,
                activeStudentNo = currentStudentNo
            )
        }

        val confirmedForDate = existingForDate.firstOrNull {
            it.status in setOf("CONFIRMED", "DELEGATION_STOPPED_SCHOOL_CONFIRMED")
        }
        if (confirmedForDate != null) {
            throw IllegalStateException(
                "该日期（$targetDateStr）已在学校端成功锁定座位（状态：${confirmedForDate.status}），无需切换引擎或重复提交，请先核实当前预约记录"
            )
        }

        val unknownOrInFlightForDate = existingForDate.firstOrNull {
            it.status in setOf(
                "RESULT_UNKNOWN",
                "DELEGATION_STOPPED_RESULT_UNKNOWN",
                "EXECUTING",
                "DISPATCH_INTENT",
                "CANCEL_RESULT_UNKNOWN"
            ) || it.fireStatus.startsWith("DISPATCH_INTENT")
        }
        if (unknownOrInFlightForDate != null) {
            throw IllegalStateException(
                "该日期（$targetDateStr）已有已发出或结果待核对的抢座请求（状态：${unknownOrInFlightForDate.status}），在核实学校端结果前禁止切换引擎或重复预约"
            )
        }

        val cloudBaseUrl = identitySessionAtStart?.apiBaseUrl
            ?: NetworkProxyConfig.normalizeCloudApiBaseUrl(prefsSnap.networkProxyConfig.customCloudApiBaseUrl)
        val parsedTime = DualEngineReservationPlanner.parseTargetLocalTime(targetTimeText)
        val planId = "plan_${UUID.randomUUID().toString().replace("-", "").take(14)}"
        val schedule = DualEngineReservationPlanner.computeSchedule(
            planId = planId,
            targetDate = targetDate,
            targetTime = parsedTime,
            generation = 1,
            nowEpochMillis = requestedAt,
            schoolWindow = schoolWindow
        )
        val initialStatus = when {
            planMode != BookingExecutionMode.CLOUD_HOSTED -> "ARMED"
            schedule.finalCheckInitialStatus == "FINAL_CHECK_LATE_OK" -> "FINAL_CHECK_OK"
            schedule.precheckInitialStatus == "PRECHECK_LATE_OK" -> "PRECHECK_OK"
            else -> "ARMED"
        }

        var remoteCloudJobId: String? = null
        var planOwnerCloudUserId: String? = null
        val stoppedLocalLeases = mutableListOf<Pair<LibraryBookingPlanEntity, LibraryBookingPlanEntity>>()

        // 若目标为本机抢座/提醒：必须按「父计划关联与续期可能性」选取全部相关云端计划（包括旧 FAILED/EXPIRED 子任务及跨日连续计划），
        // 先向云端执行权威核查与父计划停止，绝不因本地旧子任务已终态而跳过协调！
        if (planMode != BookingExecutionMode.CLOUD_HOSTED) {
            val cloudPlansRequiringCoordination = allPlansSnapshot.filter { plan ->
                if (plan.executionMode != BookingExecutionMode.CLOUD_HOSTED.wireName) return@filter false
                val belongsToSamePerson =
                    cloudIdentityRepository.doesCloudPlanBelongToActiveAccount(plan, activeBindingSnap?.cloudUserId, currentStudentNo) ||
                        (currentStudentNo.isNotEmpty() && plan.ownerStudentId?.trim() == currentStudentNo)
                if (!belongsToSamePerson) return@filter false
                // 仅排除已在本地完成过云端父计划协调停止且 remainingDays == 0 的 CANCELLED/SCHOOL_CANCELLED 记录；
                // FAILED / EXPIRED 以及跨日连续计划（repeatDays > 1 或 remainingDays > 0）必须纳入云端父计划权威核查！
                val alreadyCoordinatedStopped =
                    (plan.status == "CANCELLED" && plan.remainingDays <= 0 &&
                        plan.lastDiagnosticMessage?.contains("已与云端协调停止父计划") == true) ||
                        plan.status == "SCHOOL_CANCELLED"
                if (alreadyCoordinatedStopped) return@filter false

                val planStartDate = runCatching { LocalDate.parse(plan.targetLocalDate) }.getOrNull()
                val spanDays = plan.repeatDays.coerceAtLeast(1).toLong()
                val coversTargetDate = plan.targetLocalDate == targetDateStr ||
                    plan.remainingDays > 0 ||
                    (planStartDate != null &&
                        !targetDate.isBefore(planStartDate) &&
                        !targetDate.isAfter(planStartDate.plusDays(spanDays - 1)))
                if (!coversTargetDate) return@filter false

                plan.status != "CANCELLED" || !plan.cloudJobId.isNullOrBlank() || plan.repeatDays > 1
            }

            for (cloudPlan in cloudPlansRequiringCoordination) {
                check(ownerAtStart.owns(cloudPlan, schoolId)) {
                    "该学号已有其他账号的云端计划，请在原账号核实后再切换"
                }
                val cloudToken = cloudIdentityRepository.resolveValidCloudAccessToken(
                    forceRefresh = false,
                    expectedIdentity = identitySessionAtStart,
                    expectedStudentNo = currentStudentNo
                ).ifBlank {
                    cloudIdentityRepository.resolveValidCloudAccessToken(
                        forceRefresh = true,
                        expectedIdentity = identitySessionAtStart,
                        expectedStudentNo = currentStudentNo
                    )
                }
                withCurrentBookingOwner(ownerAtStart) { requireCurrentPlan(cloudPlan) }
                val checkRes = withContext(Dispatchers.IO) {
                    CampusCloudOidcHelper.coordinateStopCloudJobBeforeEngineSwitchDetailed(
                        accessToken = cloudToken,
                        cloudJobId = cloudPlan.cloudJobId,
                        planId = cloudPlan.id,
                        targetLocalDate = targetDateStr,
                        cloudBaseUrl = cloudBaseUrl,
                        httpTransport = syntheticCloudTransport
                    )
                }
                val safeToSwitch = checkRes.outcome == CampusCloudOidcHelper.EngineSwitchCloudCheckOutcome.SAFE_TO_SWITCH_STOPPED
                val isSameDay = cloudPlan.targetLocalDate == targetDateStr
                withCurrentBookingOwner(ownerAtStart) {
                    database.withTransaction {
                        requireCurrentPlan(cloudPlan)
                        val updated = when (checkRes.outcome) {
                            CampusCloudOidcHelper.EngineSwitchCloudCheckOutcome.SAFE_TO_SWITCH_STOPPED -> {
                                val nextStatus = when (cloudPlan.status) {
                                    "FAILED", "EXPIRED" -> cloudPlan.status
                                    "CONFIRMED" -> "DELEGATION_STOPPED_SCHOOL_CONFIRMED"
                                    "DELEGATION_STOPPED_SCHOOL_CONFIRMED" -> cloudPlan.status
                                    else -> "CANCELLED"
                                }
                                cloudPlan.copy(
                                    status = nextStatus,
                                    fireStatus = nextStatus,
                                    generation = cloudPlan.generation + 1,
                                    lastDiagnosticMessage = "已与云端协调停止父计划及排队子任务，安全切换为本机模式"
                                )
                            }
                            CampusCloudOidcHelper.EngineSwitchCloudCheckOutcome.BLOCKED_ALREADY_CONFIRMED,
                            CampusCloudOidcHelper.EngineSwitchCloudCheckOutcome.BLOCKED_ALREADY_DISPATCHED_OR_UNKNOWN -> {
                                if (!isSameDay) return@withTransaction
                                val confirmed = checkRes.outcome ==
                                    CampusCloudOidcHelper.EngineSwitchCloudCheckOutcome.BLOCKED_ALREADY_CONFIRMED
                                cloudPlan.copy(
                                    status = checkRes.resolvedStatus,
                                    fireStatus = checkRes.resolvedStatus,
                                    externalBookingId = if (confirmed) checkRes.externalBookingId ?: cloudPlan.externalBookingId else cloudPlan.externalBookingId,
                                    evidenceSha256 = if (confirmed) checkRes.evidenceSha256 ?: cloudPlan.evidenceSha256 else cloudPlan.evidenceSha256,
                                    preferredAreaName = checkRes.bookedRegionAlias?.takeIf { confirmed && it.isNotBlank() } ?: cloudPlan.preferredAreaName,
                                    preferredSeatLabel = checkRes.bookedSeatAlias?.takeIf { confirmed && it.isNotBlank() } ?: cloudPlan.preferredSeatLabel,
                                    lastDiagnosticMessage = checkRes.reason
                                )
                            }
                            CampusCloudOidcHelper.EngineSwitchCloudCheckOutcome.BLOCKED_OFFLINE_UNCOORDINATED -> return@withTransaction
                        }
                        cloudAndParcelDao.upsertLibraryBookingPlan(
                            updated.copy(
                                stateVersion = cloudPlan.stateVersion + 1,
                                remainingDays = 0,
                                updatedAtEpochMillis = System.currentTimeMillis()
                            )
                        )
                        LibrarySeatAlarmSubsystem.cancelPlanAlarms(appContext, cloudPlan.id, cloudPlan.generation)
                    }
                }
                check(safeToSwitch) { checkRes.reason }
            }
        } else {
            val binding = activeBindingSnap
                ?: throw IllegalStateException("使用云端抢座需先登录 XPeach 云账号；您也可随时切换为「本机抢座」（无需登录云账号）")
            val transport = checkNotNull(syntheticCloudTransport)
            var token = cloudIdentityRepository.resolveValidCloudAccessToken(
                forceRefresh = false,
                expectedIdentity = identitySessionAtStart,
                expectedStudentNo = currentStudentNo
            )
            if (token.isBlank()) {
                token = cloudIdentityRepository.resolveValidCloudAccessToken(
                    forceRefresh = true,
                    expectedIdentity = identitySessionAtStart,
                    expectedStudentNo = currentStudentNo
                )
            }
            if (token.isBlank()) {
                throw IllegalStateException("云端会话已过期或当前离线，无法创建云端抢座计划；原有的本机排队计划已为您保留")
            }
            var effectiveBalanceMicropeach = binding.peachBalanceMicropeach
            if (effectiveBalanceMicropeach < effectiveExpectedPriceMicropeach) {
                val livePeach = withContext(Dispatchers.IO) {
                    CampusCloudOidcHelper.fetchLivePeachBalance(
                        accessToken = token,
                        cloudBaseUrl = cloudBaseUrl,
                        httpTransport = transport
                    )
                }
                if (livePeach != null) {
                    effectiveBalanceMicropeach = kotlin.math.round(livePeach * 10_000.0).toLong()
                    // 世代守卫写回：等待云端响应期间解绑/换号/重登的，丢弃旧身份余额结果，
                    // 绝不 upsert binding.copy 覆盖新账号或复活已解绑绑定行
                    if (identitySessionAtStart != null) {
                        cloudIdentityRepository.writeBackCloudBindingIfCurrent(
                            snapshot = identitySessionAtStart,
                            newPeachBalanceMicropeach = effectiveBalanceMicropeach
                        )
                    }
                }
            }
            if (effectiveBalanceMicropeach < effectiveExpectedPriceMicropeach) {
                throw IllegalStateException(
                    "当前 XPeach 账户余额不足（云端抢座成功需 ${formatMicropeachAsPeach(effectiveExpectedPriceMicropeach)} 🍑，未抢中不扣费），请先前往 XPeach 账户补充余额，或改用「本机抢座」"
                )
            }
            planOwnerCloudUserId = binding.cloudUserId

            // 只有仍与原始快照完全相同的同日本机计划可以临时停排，已领取的提醒继续投递。
            val queuedLocalPlans = existingForDate.filter {
                it.executionMode != BookingExecutionMode.CLOUD_HOSTED.wireName && it.isAwaitingBookingStage()
            }
            val handoffDiagnostic = "云端交接暂时停止本机排队计划 [HANDOFF_TO_CLOUD:$planId]"

            suspend fun restoreStoppedLocalPlansSafely() {
                if (stoppedLocalLeases.isEmpty()) return
                withBookingOwner { currentOwner ->
                    if (currentOwner != ownerAtStart) return@withBookingOwner
                    val restoredForAlarm = database.withTransaction {
                        val restored = mutableListOf<LibraryBookingPlanEntity>()
                        for ((before, stopped) in stoppedLocalLeases) {
                            if (cloudAndParcelDao.getLibraryBookingPlanById(stopped.id) != stopped) continue
                            restored += before.copy(
                                generation = stopped.generation + 1,
                                stateVersion = stopped.stateVersion + 1
                            ).also { cloudAndParcelDao.upsertLibraryBookingPlan(it) }
                        }
                        restored
                    }
                    val now = nowEpochMillis ?: System.currentTimeMillis()
                    for (restored in restoredForAlarm) {
                        LibrarySeatAlarmSubsystem.schedulePlanAlarms(appContext, restored, profileId, ownerAtStart.sessionGeneration, now)
                    }
                }
            }

            withCurrentBookingOwner(ownerAtStart) {
                val stopped = database.withTransaction {
                    val currentLocalPlans = cloudAndParcelDao.getLibraryBookingPlansSnapshot().filter {
                        it.executionMode != BookingExecutionMode.CLOUD_HOSTED.wireName &&
                            it.isAwaitingBookingStage() &&
                            cloudIdentityRepository.isSamePersonBookingConflictCandidate(it, targetDateStr, binding.cloudUserId, currentStudentNo)
                    }
                    check(currentLocalPlans.toSet() == queuedLocalPlans.toSet()) {
                        "同日本机计划已推进，请刷新后再切换"
                    }
                    queuedLocalPlans.map { local ->
                        check(ownerAtStart.owns(local, schoolId) && !local.isBookingReminderPending()) {
                            "同日本机计划正在投递提醒或归属已变化，请刷新后再切换"
                        }
                        check(cloudAndParcelDao.cancelQueuedBookingPlanAtomically(local.id, handoffDiagnostic, requestedAt) == 1) {
                            "同日本机计划已变化，请刷新后再切换"
                        }
                        local to checkNotNull(cloudAndParcelDao.getLibraryBookingPlanById(local.id))
                    }
                }
                stoppedLocalLeases += stopped
                for ((local, _) in stopped) {
                    LibrarySeatAlarmSubsystem.cancelPlanAlarms(appContext, local.id, local.generation)
                }
            }

            val formattedTime = DualEngineReservationPlanner.formatLocalTimeHms(parsedTime)
            val cleanArea = preferredAreaName.trim().ifBlank { "五层中区" }
            val cleanSeat = preferredSeatLabel.trim().ifBlank { "01桌 B座" }
            var submitOutcome = withContext(Dispatchers.IO) {
                CampusCloudOidcHelper.submitCloudHostedReservationPlanDetailed(
                    accessToken = token,
                    studentNo = currentStudentNo,
                    delegatedSecret = delegatedBundlePre.orEmpty(),
                    targetDate = targetDateStr,
                    targetExecuteAtIso = formattedTime,
                    preferredAreaName = cleanArea,
                    preferredSeatLabel = cleanSeat,
                    planIdempotencyKey = planId,
                    cloudBaseUrl = cloudBaseUrl,
                    repeatDays = normalizedRepeatDays,
                    // 报价钉死：把创建时向用户展示/用户已重新确认的价格写入 expected_price_micropeach，
                    // 云端调价即 409 走诚实再确认（下同），绝不静默按新价改签；
                    // 存在用户确认报价时绝不再回落覆盖为 planMode 常量价
                    expectedPriceMicropeach = effectiveExpectedPriceMicropeach,
                    // 报价归属校验：服务端返回他人 quote 必须保守拒绝重新取价
                    expectedCloudUserId = identitySessionAtStart?.cloudUserId,
                    httpTransport = transport
                )
            }
            if (submitOutcome is CampusCloudOidcHelper.CloudPlanSubmissionOutcome.RejectedPrePersist && submitOutcome.isAuthExpired) {
                withCurrentBookingOwner(ownerAtStart) { }
                cloudSubmitRetryBarrierHookForTest?.invoke()
                withCurrentBookingOwner(ownerAtStart) { }
                token = cloudIdentityRepository.resolveValidCloudAccessToken(
                    forceRefresh = true,
                    failedAccessToken = token,
                    expectedIdentity = identitySessionAtStart,
                    expectedStudentNo = currentStudentNo
                )
                withCurrentBookingOwner(ownerAtStart) { }
                if (token.isNotBlank()) {
                    submitOutcome = withContext(Dispatchers.IO) {
                        CampusCloudOidcHelper.submitCloudHostedReservationPlanDetailed(
                            accessToken = token,
                            studentNo = currentStudentNo,
                            delegatedSecret = delegatedBundlePre.orEmpty(),
                            targetDate = targetDateStr,
                            targetExecuteAtIso = formattedTime,
                            preferredAreaName = cleanArea,
                            preferredSeatLabel = cleanSeat,
                            planIdempotencyKey = planId,
                            cloudBaseUrl = cloudBaseUrl,
                            repeatDays = normalizedRepeatDays,
                            expectedPriceMicropeach = effectiveExpectedPriceMicropeach,
                            expectedCloudUserId = identitySessionAtStart?.cloudUserId,
                            httpTransport = transport
                        )
                    }
                }
            }
            withCurrentBookingOwner(ownerAtStart) { }

            when (val finalOutcome = submitOutcome) {
                is CampusCloudOidcHelper.CloudPlanSubmissionOutcome.Accepted -> {
                    remoteCloudJobId = finalOutcome.remoteJobOrPlanId
                }
                is CampusCloudOidcHelper.CloudPlanSubmissionOutcome.RejectedPrePersist -> {
                    // 云端在持久化计划前明确拒绝（4xx 或前置授权失败），云端无半途任务，安全补偿恢复原有本机排队计划
                    restoreStoppedLocalPlansSafely()
                    throw IllegalStateException("云端未能受理该抢座计划（${finalOutcome.reason}）")
                }
                is CampusCloudOidcHelper.CloudPlanSubmissionOutcome.QuoteUnusable -> {
                    // 报价端点存在但返回坏数据/未知错误：提示重新获取报价，绝不静默降级
                    // 到仅 expected_price 的 legacy 钉价路径；此时计划与绑定写均未发生
                    restoreStoppedLocalPlansSafely()
                    throw IllegalStateException("云端报价获取异常（${finalOutcome.reason}），请重新获取报价后再创建")
                }
                is CampusCloudOidcHelper.CloudPlanSubmissionOutcome.PriceDriftConflict -> {
                    // 报价漂移 409：云端价格已变更——恢复本机计划后抛出专用异常，
                    // UI 必须向用户如实展示新旧价格并要求"重新确认创建"，绝不自动按新价重试
                    restoreStoppedLocalPlansSafely()
                    throw CloudPlanPriceDriftException(
                        expectedPriceMicropeach = finalOutcome.expectedPriceMicropeach
                            ?: effectiveExpectedPriceMicropeach,
                        currentPriceMicropeach = finalOutcome.currentPriceMicropeach,
                        serverReason = finalOutcome.reason,
                        proposedQuote = finalOutcome.quote
                    )
                }
                is CampusCloudOidcHelper.CloudPlanSubmissionOutcome.ResponseAmbiguous -> {
                    // 云端 POST /reservation-plans 已发出但响应丢失/超时：可能已在云端落库！
                    // 先尝试向云端查询并撤回该半途计划；仅当云端权威确认已撤回且无在途任务时才恢复本机，否则严格失败闭合为 RESULT_UNKNOWN（保持本机停止，绝不双端并跑！）
                    val reconcile = withContext(Dispatchers.IO) {
                        CampusCloudOidcHelper.coordinateStopCloudJobBeforeEngineSwitchDetailed(
                            accessToken = token,
                            cloudJobId = null,
                            planId = planId,
                            targetLocalDate = targetDateStr,
                            cloudBaseUrl = cloudBaseUrl,
                            httpTransport = transport
                        )
                    }
                    if (reconcile.outcome == CampusCloudOidcHelper.EngineSwitchCloudCheckOutcome.SAFE_TO_SWITCH_STOPPED) {
                        restoreStoppedLocalPlansSafely()
                        throw IllegalStateException("云端创建响应超时，已向云端核实并安全撤回未执行请求，已为您恢复原有本机计划")
                    }
                    val closedStatus = when (reconcile.outcome) {
                        CampusCloudOidcHelper.EngineSwitchCloudCheckOutcome.BLOCKED_ALREADY_CONFIRMED -> reconcile.resolvedStatus
                        CampusCloudOidcHelper.EngineSwitchCloudCheckOutcome.BLOCKED_ALREADY_DISPATCHED_OR_UNKNOWN -> reconcile.resolvedStatus
                        else -> "RESULT_UNKNOWN"
                    }
                    val ambiguousEntity = LibraryBookingPlanEntity(
                        id = planId,
                        schoolId = schoolId,
                        executionMode = BookingExecutionMode.CLOUD_HOSTED.wireName,
                        targetLocalDate = targetDateStr,
                        targetLocalTime = formattedTime,
                        timezoneId = schedule.zoneId.id,
                        precheckAtEpochMillis = schedule.precheckAtEpochMillis,
                        finalCheckAtEpochMillis = schedule.finalCheckAtEpochMillis,
                        fireAtEpochMillis = schedule.fireAtEpochMillis,
                        precheckStatus = schedule.precheckInitialStatus,
                        finalCheckStatus = schedule.finalCheckInitialStatus,
                        fireStatus = closedStatus,
                        preferredAreaName = reconcile.bookedRegionAlias?.takeIf { it.isNotBlank() } ?: cleanArea,
                        preferredSeatLabel = reconcile.bookedSeatAlias?.takeIf { it.isNotBlank() } ?: cleanSeat,
                        allowAlternativeSeat = allowAlternativeSeat,
                        cloudJobId = null,
                        externalBookingId = reconcile.externalBookingId,
                        evidenceSha256 = reconcile.evidenceSha256,
                        // 响应中断待核对单也必须记录本次钉入价，后续核对按原成交价对账
                        priceMicropeach = effectiveExpectedPriceMicropeach,
                        paymentState = "HELD_PENDING_REVIEW",
                        status = closedStatus,
                        stateVersion = 1,
                        generation = 1,
                        lastDiagnosticMessage = "云端创建响应中断（${finalOutcome.reason}），无法确认云端未受理；已保持本机计划停止并记录待核对状态以防双引擎重复预约",
                        createdAtEpochMillis = requestedAt,
                        updatedAtEpochMillis = requestedAt,
                        repeatDays = normalizedRepeatDays,
                        remainingDays = 0,
                        ownerCloudUserId = planOwnerCloudUserId,
                        ownerStudentId = currentStudentNo.ifBlank { null }
                    )
                    persistCloudBookingResult(ownerAtStart, ambiguousEntity, stoppedLocalLeases.map { it.second })
                    throw IllegalStateException(ambiguousEntity.lastDiagnosticMessage!!)
                }
            }
        }

        val repeatHint = if (normalizedRepeatDays > 1) {
            "（连续 $normalizedRepeatDays 天）"
        } else {
            ""
        }

        val entity = LibraryBookingPlanEntity(
            id = planId,
            schoolId = schoolId,
            executionMode = planMode.wireName,
            targetLocalDate = targetDateStr,
            targetLocalTime = DualEngineReservationPlanner.formatLocalTimeHms(parsedTime),
            timezoneId = schedule.zoneId.id,
            precheckAtEpochMillis = schedule.precheckAtEpochMillis,
            finalCheckAtEpochMillis = schedule.finalCheckAtEpochMillis,
            fireAtEpochMillis = schedule.fireAtEpochMillis,
            precheckStatus = if (planMode == BookingExecutionMode.CLOUD_HOSTED) schedule.precheckInitialStatus else "ARMED",
            finalCheckStatus = if (planMode == BookingExecutionMode.CLOUD_HOSTED) schedule.finalCheckInitialStatus else "ARMED",
            fireStatus = schedule.fireInitialStatus,
            preferredAreaName = preferredAreaName.trim().ifBlank { "五层中区" },
            preferredSeatLabel = preferredSeatLabel.trim().ifBlank { "01桌 B座" },
            allowAlternativeSeat = allowAlternativeSeat,
            cloudJobId = remoteCloudJobId,
            externalBookingId = null,
            evidenceSha256 = null,
            // 持久化本次钉入/用户确认的成交价：后续核对、续期与再分派一律以该原成交价为准，
            // 绝不因云端后续调价而改写历史计划行
            priceMicropeach = effectiveExpectedPriceMicropeach,
            paymentState = if (effectiveExpectedPriceMicropeach == 0L) "NOT_REQUIRED" else "DEBIT_PENDING",
            status = initialStatus,
            stateVersion = 1,
            generation = 1,
            lastDiagnosticMessage = when (planMode) {
                BookingExecutionMode.CLOUD_HOSTED ->
                    "已交由云端托管（任务号 ${remoteCloudJobId ?: planId.takeLast(8)}）：将在 ${targetDate} ${DualEngineReservationPlanner.formatLocalTimeHms(parsedTime)} 自动登录并准点抢座$repeatHint"
                BookingExecutionMode.MANUAL_REMINDER, BookingExecutionMode.LOCAL_DEVICE ->
                    "已开启到点提醒：将在 ${targetDate} ${DualEngineReservationPlanner.formatLocalTimeHms(parsedTime)} 提醒前往学校官方入口手动选座$repeatHint"
            },
            createdAtEpochMillis = requestedAt,
            updatedAtEpochMillis = requestedAt,
            repeatDays = normalizedRepeatDays,
            remainingDays = normalizedRepeatDays,
            ownerCloudUserId = planOwnerCloudUserId,
            ownerStudentId = currentStudentNo.ifBlank { null }
        )
        if (planMode == BookingExecutionMode.CLOUD_HOSTED) {
            persistCloudBookingResult(ownerAtStart, entity, stoppedLocalLeases.map { it.second })
            repoScope.launch { runCatching { syncWithCampusCloud() } }
            entity
        } else {
            withCurrentBookingOwner(ownerAtStart) {
                if (expectedIdentity != null) {
                    check(snapshotBookingSubmissionIdentity(currentStudentNo) == expectedIdentity) {
                        "确认身份已变化，请刷新页面后重新确认创建"
                    }
                }
                val now = nowEpochMillis ?: System.currentTimeMillis()
                val finalSchedule = DualEngineReservationPlanner.computeSchedule(
                    planId = planId,
                    targetDate = targetDate,
                    targetTime = parsedTime,
                    nowEpochMillis = now,
                    schoolWindow = schoolWindow
                )
                val armed = entity.copy(
                    precheckAtEpochMillis = finalSchedule.precheckAtEpochMillis,
                    finalCheckAtEpochMillis = finalSchedule.finalCheckAtEpochMillis,
                    fireAtEpochMillis = finalSchedule.fireAtEpochMillis,
                    createdAtEpochMillis = now,
                    updatedAtEpochMillis = now
                )
                cloudAndParcelDao.upsertLibraryBookingPlan(armed)
                LibrarySeatAlarmSubsystem.schedulePlanAlarms(appContext, armed, profileId, ownerAtStart.sessionGeneration, now)
                armed
            }
        }
    }

    private suspend fun persistCloudBookingResult(
        owner: LibraryBookingOwner,
        result: LibraryBookingPlanEntity,
        stoppedRows: List<LibraryBookingPlanEntity>
    ) = withCurrentBookingOwner(owner) {
        database.withTransaction {
            for (row in stoppedRows) requireCurrentPlan(row)
            check(cloudAndParcelDao.getLibraryBookingPlanById(result.id) == null) { "该云端预约记录已更新，请刷新后查看" }
            cloudAndParcelDao.upsertLibraryBookingPlan(result)
        }
    }

    @Volatile
    internal var liveSeatCancelObserverForTest: ((planId: String?, bookingId: String?) -> Unit)? = null

    /** 生产退座使用学校官方入口；合成回执仍覆盖旧记录的所有权校验。 */
    suspend fun cancelActiveLibrarySeatBooking(
        planId: String? = null,
        bookingId: String? = null
    ): Result<String> = withContext(Dispatchers.IO) {
        liveSeatCancelObserverForTest?.invoke(planId, bookingId)
        runCatching {
            val transport = checkNotNull(cloudHttpTransportForTest) { HautLibrarySeatAuthClient.OFFICIAL_MANUAL_ACTION_MESSAGE }
            val (owner, plan) = withBookingOwner { liveOwner ->
                val current = checkNotNull(liveOwner) { "请重新确认预约归属" }
                val row = checkNotNull(planId?.let { cloudAndParcelDao.getLibraryBookingPlanById(it) }) {
                    "未找到当前预约记录"
                }
                check(current.owns(row, schoolId) && (bookingId == null || bookingId == row.externalBookingId)) {
                    "预约归属已变化，请刷新后核实"
                }
                current to row
            }
            val session = checkNotNull(owner.cloudSession) { "请重新确认预约归属" }
            val jobId = checkNotNull(plan.cloudJobId?.takeUnless { it.isBlank() || it.startsWith("cjob_") }) {
                "未找到可核对的云端任务"
            }
            val token = cloudIdentityRepository.resolveValidCloudAccessToken(
                expectedIdentity = session,
                expectedStudentNo = owner.studentId
            )
            withCurrentBookingOwner(owner) { requireCurrentPlan(plan) }
            check(CampusCloudOidcHelper.cancelCloudHostedReservationSeat(token, jobId, session.apiBaseUrl, transport)) {
                "退座结果待核对"
            }
            val message = "云端已通过学校权威回查确认取消该笔座位预约"
            withCurrentBookingOwner(owner) {
                database.withTransaction {
                    requireCurrentPlan(plan)
                    cloudAndParcelDao.upsertLibraryBookingPlan(
                        plan.copy(
                            status = "SCHOOL_CANCELLED",
                            fireStatus = "SCHOOL_CANCELLED",
                            generation = plan.generation + 1,
                            stateVersion = plan.stateVersion + 1,
                            remainingDays = 0,
                            lastDiagnosticMessage = message,
                            updatedAtEpochMillis = System.currentTimeMillis()
                        )
                    )
                }
                LibrarySeatAlarmSubsystem.cancelPlanAlarms(appContext, plan.id, plan.generation)
                LibrarySeatAlarmSubsystem.cancelPlanNotifications(appContext, profileId, plan)
            }
            message
        }
    }
}

/** 预约页一次读取所使用的计划与云绑定。 */
class LibrarySeatPagePlans(
    val plans: List<LibraryBookingPlanEntity>,
    val cloudBinding: CloudIdentityBindingEntity?
)

/** 云端解绑后也携带世代，避免将两次未绑定状态混为一次会话。 */
data class LibrarySeatCloudScope(
    val profileId: String,
    val generation: Long,
    val session: CampusRepository.CloudIdentitySessionSnapshot?
) {
    override fun toString(): String = "LibrarySeatCloudScope(generation=$generation)"
}

data class CloudAccountBookings(
    val profileId: String,
    val profileGeneration: Long,
    val cloudGeneration: Long,
    val binding: CloudIdentityBindingEntity?,
    val plans: List<LibraryBookingPlanEntity>
)
