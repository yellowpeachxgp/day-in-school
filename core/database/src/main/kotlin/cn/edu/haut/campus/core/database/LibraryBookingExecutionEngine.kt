package cn.edu.haut.campus.core.database

import android.content.Context
import androidx.room.withTransaction
import cn.edu.haut.campus.core.campusservices.BookingExecutionMode
import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper
import cn.edu.haut.campus.core.campusservices.DualEngineReservationPlanner
import cn.edu.haut.campus.core.campusservices.LibraryBookingStageGateDecision
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionOwner
import cn.edu.haut.campus.core.campusservices.TripleScheduleStage
import cn.edu.haut.campus.core.campusservices.cleanNullableLiteral
import cn.edu.haut.campus.core.campusservices.readCampusCloudBytes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

enum class LibraryDelegationState { NOT_SENT, PROCESSING, STOPPED, RESULT_UNKNOWN }

data class LibraryDelegationResult(
    val state: LibraryDelegationState,
    val plan: LibraryBookingPlanEntity? = null
)

private fun delegationResult(plan: LibraryBookingPlanEntity?): LibraryDelegationResult {
    if (plan == null) return LibraryDelegationResult(LibraryDelegationState.RESULT_UNKNOWN)
    val state = when (plan.status) {
        "CANCELLED", "DELEGATION_STOPPED_SCHOOL_CONFIRMED", "SCHOOL_CANCELLED" -> LibraryDelegationState.STOPPED
        "RESULT_UNKNOWN" -> if (plan.fireStatus == "STOP_PROCESSING") {
            LibraryDelegationState.PROCESSING
        } else LibraryDelegationState.RESULT_UNKNOWN
        else -> LibraryDelegationState.RESULT_UNKNOWN
    }
    return LibraryDelegationResult(state, plan)
}

internal const val BOOKING_REMINDER_PENDING = "REMINDER_PENDING"

internal fun LibraryBookingPlanEntity.isAwaitingBookingStage(): Boolean =
    status in setOf("ARMED", "PRECHECK_OK", "FINAL_CHECK_OK")

internal fun LibraryBookingPlanEntity.isBookingReminderPending(): Boolean =
    fireStatus == BOOKING_REMINDER_PENDING && isAwaitingBookingStage()

/** 调用者持有预约锁和 Room 事务，只在已观察到提醒投递后写入回执。 */
internal suspend fun CloudAndParcelDao.recordBookingReminderDelivery(
    pending: LibraryBookingPlanEntity,
    now: Long
): LibraryBookingPlanEntity {
    val sent = pending.copy(
        status = "REMINDER_SENT",
        fireStatus = "REMINDER_SENT",
        remainingDays = 0,
        stateVersion = pending.stateVersion + 1,
        lastDiagnosticMessage = "已发送到点提醒，请前往学校官方入口手动选座",
        updatedAtEpochMillis = now
    )
    val facts = LibraryBookingTripleScheduleStrictSeam.factsOrNull(pending)
    val nextDate = facts?.targetLocalDate?.plusDays(1)
    val nextGeneration = pending.generation + 1
    val schedule = if (pending.remainingDays > 1 && facts != null && nextDate != null) {
        runCatching {
            DualEngineReservationPlanner.computeSchedule(
                planId = pending.id,
                targetDate = nextDate,
                targetTime = facts.targetLocalTime,
                generation = nextGeneration,
                nowEpochMillis = now,
                schoolWindow = facts.schoolWindow
            )
        }.getOrNull()
    } else null
    if (schedule == null) {
        upsertLibraryBookingPlan(sent)
        return sent
    }
    upsertLibraryBookingPlan(
        sent.copy(id = LibrarySeatAlarmSubsystem.reminderArchiveId(pending))
    )
    val next = pending.copy(
        targetLocalDate = schedule.targetLocalDate.toString(),
        precheckAtEpochMillis = schedule.precheckAtEpochMillis,
        finalCheckAtEpochMillis = schedule.finalCheckAtEpochMillis,
        fireAtEpochMillis = schedule.fireAtEpochMillis,
        precheckStatus = "ARMED",
        finalCheckStatus = "ARMED",
        fireStatus = "ARMED",
        status = "ARMED",
        remainingDays = pending.remainingDays - 1,
        generation = nextGeneration,
        stateVersion = sent.stateVersion + 1,
        lastDiagnosticMessage = "已发送本日手动提醒，次日提醒已就绪",
        updatedAtEpochMillis = now
    )
    upsertLibraryBookingPlan(next)
    return next
}

/**
 * 本机预约三阶段、官方手动选座提醒和遗留委托的结果恢复。
 */
class LibraryBookingExecutionEngine internal constructor(
    private val environment: CampusRepositoryEnvironment,
    private val appContext: Context,
    private val cloudIdentityRepository: CloudIdentityRepository,
    private val bookingPlanStateMutex: Mutex,
    private val runtimePort: LibraryBookingRuntimePort
) {
    private val database = environment.database
    private val cloudAndParcelDao = database.cloudAndParcelDao()

    private val cloudHttpTransportForTest: CloudHttpTransportForTest?
        get() = runtimePort.cloudHttpTransportForTest()

    private val profileId = environment.accountProfile.id

    /** 前台给出的时刻只用于界面倒计时，实际调用取锁后使用系统时钟。 */
    @Suppress("UNUSED_PARAMETER")
    suspend fun advanceBookingPlanStage(
        planId: String,
        stage: TripleScheduleStage,
        nowEpochMillis: Long = System.currentTimeMillis(),
        expectedCloud: LibrarySeatCloudScope? = null,
        expectedPlanGeneration: Int? = null
    ): Result<LibraryBookingPlanEntity> = runCatching {
        val generation = checkNotNull(runtimePort.activeSessionGeneration) { "账号已切换" }
        val result = AccountSessionCoordinator.getInstance(appContext)
            .withActiveSession(profileId, generation) { session ->
                check(session.repository.libraryBookingExecutionEngine === this)
                advanceStage(
                    planId, stage, generation, null, expectedCloud, expectedPlanGeneration, System::currentTimeMillis
                )
            }
        checkNotNull(result) { "预约计划或当前身份已变化" }.updated
    }

    internal suspend fun advanceBookingPlanStageAt(
        planId: String,
        stage: TripleScheduleStage,
        nowEpochMillis: Long = System.currentTimeMillis(),
        expectedCloud: LibrarySeatCloudScope? = null,
        expectedPlanGeneration: Int? = null
    ): Result<LibraryBookingPlanEntity> = runCatching {
        val generation = checkNotNull(runtimePort.activeSessionGeneration) { "账号已切换" }
        checkNotNull(advanceStage(planId, stage, generation, null, expectedCloud, expectedPlanGeneration) { nowEpochMillis }) {
            "预约计划或当前身份已变化"
        }.updated
    }

    internal suspend fun advanceScheduledBookingStage(
        command: LibrarySeatAlarmSubsystem.StrictStageAlarmCommand,
        clock: () -> Long
    ): StrictStageAlarmExecution? {
        if (command.profileId != profileId) return null
        return advanceStage(command.planId, command.stage, command.sessionGeneration, command, null, null, clock)
    }

    /** 当前客户端没有可验证的校方自动写入许可。云端任务的在途结果仍可同步和核对。 */
    @Suppress("UNUSED_PARAMETER")
    suspend fun executeCloudBookingPlanNow(
        planId: String,
        nowEpochMillis: Long = System.currentTimeMillis()
    ): Result<LibraryBookingPlanEntity> =
        Result.failure(IllegalStateException("当前客户端仅支持提醒，请前往学校官方入口手动选座"))

    private suspend fun advanceStage(
        planId: String,
        stage: TripleScheduleStage,
        sessionGeneration: Long,
        command: LibrarySeatAlarmSubsystem.StrictStageAlarmCommand?,
        expectedCloud: LibrarySeatCloudScope?,
        expectedPlanGeneration: Int?,
        clock: () -> Long
    ): StrictStageAlarmExecution? =
        cloudIdentityRepository.withBookingOperationOwner({ runtimePort.activeSessionGeneration }) { owner ->
            if (owner == null || owner.sessionGeneration != sessionGeneration ||
                (expectedCloud != null && expectedCloud != LibrarySeatCloudScope(owner.profileId, owner.cloudGeneration, owner.cloudSession))
            ) return@withBookingOperationOwner null
            val execution = database.withTransaction {
                val current = cloudAndParcelDao.getLibraryBookingPlanById(planId) ?: return@withTransaction null
                if (!owner.owns(current, environment.accountProfile.schoolId) ||
                    runtimePort.activeSessionGeneration != sessionGeneration ||
                    (expectedPlanGeneration != null && current.generation != expectedPlanGeneration) ||
                    (command != null && (current.generation != command.planGeneration ||
                        current.fireAtEpochMillis != command.fireAtEpochMillis ||
                        current.executionMode != command.executionMode))
                ) {
                    return@withTransaction null
                }
                if (current.executionMode == BookingExecutionMode.CLOUD_HOSTED.wireName) {
                    return@withTransaction StrictStageAlarmExecution(current, current)
                }
                val updated = advanceLocalStage(current, stage, sessionGeneration, clock())
                    ?: return@withTransaction null
                StrictStageAlarmExecution(current, updated)
            } ?: return@withBookingOperationOwner null

            if (stage == TripleScheduleStage.FIRE && execution.updated.isBookingReminderPending()) {
                val updated = deliverPendingReminder(execution.updated, owner, clock)
                return@withBookingOperationOwner execution.copy(updated = updated)
            }
            if (command != null && stage != TripleScheduleStage.FIRE &&
                execution.updated.hasCompletedBookingCheck(stage) &&
                !execution.before.hasCompletedBookingCheck(stage) &&
                sessionGeneration == runtimePort.activeSessionGeneration
            ) {
                val title = if (stage == TripleScheduleStage.PRECHECK) "图书馆预约初检完成" else "图书馆预约复检完成"
                LibrarySeatAlarmSubsystem.postNotification(
                    context = appContext,
                    notificationId = LibrarySeatAlarmSubsystem.requestCodeFor(planId, stage.wireName, execution.updated.generation),
                    title = title,
                    body = execution.updated.lastDiagnosticMessage.orEmpty(),
                    tag = LibrarySeatAlarmSubsystem.reminderNotificationTag(profileId, execution.updated)
                )
            }
            execution
        }

    private suspend fun ownsLocalStage(
        plan: LibraryBookingPlanEntity,
        sessionGeneration: Long,
        studentId: String?
    ): Boolean {
        if (plan.schoolId != environment.accountProfile.schoolId ||
            studentId == null || plan.ownerStudentId?.trim().orEmpty() != studentId
        ) return false
        val ownerCloudId = plan.ownerCloudUserId?.trim().orEmpty()
        if (ownerCloudId.isNotEmpty() || plan.executionMode == BookingExecutionMode.CLOUD_HOSTED.wireName) {
            val activeCloudId = cloudIdentityRepository.snapshotCloudIdentitySession()?.cloudUserId?.trim()
            if (ownerCloudId.isEmpty() || ownerCloudId != activeCloudId) return false
        }
        return sessionGeneration == runtimePort.activeSessionGeneration
    }

    private suspend fun advanceLocalStage(
        plan: LibraryBookingPlanEntity,
        stage: TripleScheduleStage,
        sessionGeneration: Long,
        now: Long
    ): LibraryBookingPlanEntity? {
        if (!plan.isAwaitingBookingStage() || plan.isBookingReminderPending() || plan.hasCompletedBookingCheck(stage)) return plan

        val gate = LibraryBookingTripleScheduleStrictSeam.evaluate(plan, stage, now) ?: return null
        when (gate.decision) {
            LibraryBookingStageGateDecision.NOT_DUE,
            LibraryBookingStageGateDecision.STAGE_WINDOW_CLOSED,
            LibraryBookingStageGateDecision.CLOUD_HOSTED_NOT_LOCAL -> return plan
            LibraryBookingStageGateDecision.FIRE_WINDOW_CLOSED,
            LibraryBookingStageGateDecision.TARGET_OUTSIDE_SCHOOL_WINDOW -> {
                val message = if (gate.decision == LibraryBookingStageGateDecision.FIRE_WINDOW_CLOSED) {
                    "已超过本日预约执行截止时刻，已停止迟到闹钟与后续自动续期"
                } else {
                    "预约目标时刻不在学校允许窗口内，已停止本地执行"
                }
                expireActivePlanIfStillCurrent(plan, now, message)
            }
            LibraryBookingStageGateDecision.DUE -> when (stage) {
                TripleScheduleStage.PRECHECK -> cloudAndParcelDao.completeBookingPrecheckIfStillPending(
                    plan.id, plan.executionMode, plan.generation, plan.fireAtEpochMillis,
                    "已检查到点提醒的预约时间配置", now
                )
                TripleScheduleStage.FINAL_CHECK -> cloudAndParcelDao.completeBookingFinalCheckIfStillPending(
                    plan.id, plan.executionMode, plan.generation, plan.fireAtEpochMillis,
                    "已复核到点提醒的预约时间配置", now
                )
                TripleScheduleStage.FIRE -> {
                    val pending = plan.copy(
                        fireStatus = BOOKING_REMINDER_PENDING,
                        stateVersion = plan.stateVersion + 1,
                        lastDiagnosticMessage = "等待发送学校官方入口的手动选座提醒",
                        updatedAtEpochMillis = now
                    )
                    // 先登记补偿唤醒。进程若在提交前退出，重投仍须重新通过截止门禁。
                    LibrarySeatAlarmSubsystem.schedulePlanAlarms(appContext, pending, profileId, sessionGeneration, now)
                    cloudAndParcelDao.upsertLibraryBookingPlan(pending)
                }
            }
        }
        return cloudAndParcelDao.getLibraryBookingPlanById(plan.id) ?: plan
    }

    private suspend fun deliverPendingReminder(
        pending: LibraryBookingPlanEntity,
        owner: LibraryBookingOwner,
        clock: () -> Long
    ): LibraryBookingPlanEntity {
        val sessionGeneration = owner.sessionGeneration
        if (!owner.owns(pending, environment.accountProfile.schoolId) ||
            runtimePort.activeSessionGeneration != sessionGeneration
        ) return pending
        if (!LibraryBookingTripleScheduleStrictSeam.isFireWindowDue(pending, pending.updatedAtEpochMillis)) return pending
        val tag = LibrarySeatAlarmSubsystem.reminderNotificationTag(profileId, pending)
        val posted = LibrarySeatAlarmSubsystem.postNotification(
            context = appContext,
            notificationId = LibrarySeatAlarmSubsystem.requestCodeFor(pending.id, TripleScheduleStage.FIRE.wireName, pending.generation),
            title = "图书馆预约时间已到",
            body = "请通过学校官方入口手动选座。目标座位：${pending.preferredAreaName} · ${pending.preferredSeatLabel}",
            tag = tag
        )
        if (!posted) return pending

        val acknowledged = database.withTransaction {
            val latest = cloudAndParcelDao.getLibraryBookingPlanById(pending.id)
            if (latest != pending || runtimePort.activeSessionGeneration != sessionGeneration) return@withTransaction null
            cloudAndParcelDao.recordBookingReminderDelivery(pending, clock())
        } ?: return pending

        LibrarySeatAlarmSubsystem.cancelPlanAlarms(appContext, pending.id, knownGeneration = pending.generation)
        if (acknowledged.generation != pending.generation) {
            LibrarySeatAlarmSubsystem.schedulePlanAlarms(appContext, acknowledged, profileId, sessionGeneration, clock())
        }
        return acknowledged
    }

    /**
     * 将仍与门禁读取快照完全一致（代次、执行模式、FIRE 毫秒、活跃状态）的计划原子标记为 EXPIRED。
     * 并发取消、派发或续期抢先完成时返回 false，由调用方决定是否读取最新行。
     */
    private suspend fun expireActivePlanIfStillCurrent(
        snapshot: LibraryBookingPlanEntity,
        nowEpochMillis: Long,
        diagnosticMessage: String,
        strict: Boolean = false
    ): Boolean {
        val rows = cloudAndParcelDao.expireBookingPlanIfStillActiveForGeneration(
            planId = snapshot.id,
            expectedExecutionMode = snapshot.executionMode,
            expectedGeneration = snapshot.generation,
            expectedFireAtEpochMillis = snapshot.fireAtEpochMillis,
            diagnosticMessage = diagnosticMessage,
            nowEpochMillis = nowEpochMillis
        )
        if (rows <= 0) return false
        LibrarySeatAlarmSubsystem.cancelPlanAlarms(
            appContext,
            snapshot.id,
            knownGeneration = snapshot.generation,
            strict = strict
        )
        return true
    }

    /** 兼容旧入口。页面另传点击时的计划与身份，避免同一编号续期后误停新任务。 */
    suspend fun stopInFlightOrQueuedDelegation(planId: String): LibraryBookingPlanEntity? =
        stopDelegation(planId).plan

    /** 今日页未建立选座页会话，按已显示行、当前档案、云账号和学号复核。 */
    suspend fun stopBookingDelegation(expected: LibraryBookingPlanEntity): LibraryDelegationResult =
        stopDelegation(expected.id, expected)

    suspend fun stopBookingDelegation(
        expected: LibraryBookingPlanEntity,
        cloud: LibrarySeatCloudScope,
        school: LibrarySeatSessionOwner?
    ): LibraryDelegationResult = stopDelegation(expected.id, expected, cloud, school)

    private suspend fun ownedPlan(
        planId: String,
        expected: LibraryBookingPlanEntity?,
        cloud: LibrarySeatCloudScope?,
        school: LibrarySeatSessionOwner?
    ): Pair<LibraryBookingOwner, LibraryBookingPlanEntity>? =
        cloudIdentityRepository.withBookingOperationOwner({ runtimePort.activeSessionGeneration }) { owner ->
            val plan = cloudAndParcelDao.getLibraryBookingPlanById(planId)
            if (owner == null || plan == null || !owner.owns(plan, environment.accountProfile.schoolId) ||
                (expected != null && expected != plan) ||
                (cloud != null && (cloud != LibrarySeatCloudScope(owner.profileId, owner.cloudGeneration, owner.cloudSession) ||
                    school?.studentNo.orEmpty() != owner.studentId || school?.credentialAccountId != owner.credentialAccountId)) ||
                (school != null && (school.sessionGeneration != owner.sessionGeneration || school.profileId != owner.profileId ||
                    school.schoolId != plan.schoolId || !cloudIdentityRepository.isLibrarySeatPageSchoolOwnerConfirmed(school)))
            ) null else owner to plan
        }

    private suspend fun stopDelegation(
        planId: String,
        expected: LibraryBookingPlanEntity? = null,
        cloud: LibrarySeatCloudScope? = null,
        school: LibrarySeatSessionOwner? = null
    ): LibraryDelegationResult {
        val notSent = LibraryDelegationResult(LibraryDelegationState.NOT_SENT)
        val (owner, current) = ownedPlan(planId, expected, cloud, school) ?: return notSent
        if (current.executionMode == BookingExecutionMode.CLOUD_HOSTED.wireName) {
            if (!current.isAwaitingBookingStage() && current.status !in setOf("EXECUTING", "NEEDS_RECONFIRMATION")) {
                return delegationResult(current)
            }
            val session = owner.cloudSession ?: return notSent
            val token = delegationToken(owner) ?: return notSent
            // 在发出请求前持久化不确定性。通用同步会重发撤回队列，不能把待查行写成已撤回。
            val pending = current.copy(
                status = "RESULT_UNKNOWN",
                fireStatus = "RESULT_UNKNOWN",
                stateVersion = current.stateVersion + 1,
                generation = current.generation + 1,
                remainingDays = 0,
                lastDiagnosticMessage = "停止委托结果待查，请核实云端任务和学校记录，请勿重复提交",
                updatedAtEpochMillis = System.currentTimeMillis()
            )
            if (replaceOwnedPlan(owner, current, pending, school) == null) return notSent
            withContext(Dispatchers.IO) {
                // 任务停止已覆盖父计划及未派发的子任务。仅在没有任务号时改用计划停止，每次只写一次。
                val jobId = current.cloudJobId?.trim()?.takeUnless { it.isEmpty() || it.startsWith("cjob_") }
                CampusCloudOidcHelper.stopCloudDelegationWithoutLiveSeatCancel(
                    accessToken = token,
                    cloudJobId = jobId,
                    planId = if (jobId == null) current.id else null,
                    cloudBaseUrl = session.apiBaseUrl,
                    httpTransport = cloudHttpTransportForTest
                )
            }
            return readDelegation(owner, pending, token)
        }

        val updated = cloudIdentityRepository.withBookingOperationOwner({ runtimePort.activeSessionGeneration }) { live ->
            if (live != owner) return@withBookingOperationOwner null
            database.withTransaction {
                val latest = cloudAndParcelDao.getLibraryBookingPlanById(planId) ?: return@withTransaction null
                if (latest != current) return@withTransaction null
                val nowMs = System.currentTimeMillis()
                LibrarySeatAlarmSubsystem.cancelPlanAlarms(appContext, planId, knownGeneration = latest.generation)
                LibrarySeatAlarmSubsystem.cancelPlanNotifications(appContext, profileId, latest)
                val cancelledQueued = cloudAndParcelDao.cancelQueuedBookingPlanAtomically(
                    planId = planId,
                    diagnosticMessage = "已停止委托并取消排队中的预约计划",
                    nowEpochMillis = nowMs
                )
                if (cancelledQueued > 0) return@withTransaction cloudAndParcelDao.getLibraryBookingPlanById(planId)

                when {
                    latest.status == "CONFIRMED" -> {
                        // 点击「停止委托」与在途 FIRE 成功返回发生交错竞态：仅停止后续委托与多日续期，严禁越权代调学校退座接口！
                        val stoppedConfirmed = latest.copy(
                            status = "DELEGATION_STOPPED_SCHOOL_CONFIRMED",
                            fireStatus = "DELEGATION_STOPPED_SCHOOL_CONFIRMED",
                            generation = latest.generation + 1,
                            stateVersion = latest.stateVersion + 1,
                            remainingDays = 0,
                            lastDiagnosticMessage = "已停止后续委托，学校已确认预约。如需退座，请前往学校官方页面",
                            updatedAtEpochMillis = nowMs
                        )
                        cloudAndParcelDao.upsertLibraryBookingPlan(stoppedConfirmed)
                        stoppedConfirmed
                    }
                    latest.status == "CANCEL_RESULT_UNKNOWN" -> {
                        // 已处于退座结果待核对状态：停止委托不得覆盖退座待核对证据
                        val preservedUnknownCancel = latest.copy(
                            remainingDays = 0,
                            stateVersion = latest.stateVersion + 1,
                            updatedAtEpochMillis = nowMs
                        )
                        cloudAndParcelDao.upsertLibraryBookingPlan(preservedUnknownCancel)
                        preservedUnknownCancel
                    }
                    latest.status in setOf("EXECUTING", "RESULT_UNKNOWN") ||
                        latest.fireStatus.startsWith("DISPATCH_INTENT") -> {
                        val stoppedUnknown = latest.copy(
                            status = "DELEGATION_STOPPED_RESULT_UNKNOWN",
                            fireStatus = "DELEGATION_STOPPED_RESULT_UNKNOWN",
                            generation = latest.generation + 1,
                            stateVersion = latest.stateVersion + 1,
                            remainingDays = 0,
                            lastDiagnosticMessage = "已停止后续尝试与多日续期；此前已发出的请求结果待核对（不代表学校已退座）",
                            updatedAtEpochMillis = nowMs
                        )
                        cloudAndParcelDao.upsertLibraryBookingPlan(stoppedUnknown)
                        stoppedUnknown
                    }
                    latest.status == "NEEDS_RECONFIRMATION" -> {
                        val stoppedReconfirm = latest.copy(
                            status = "CANCELLED",
                            fireStatus = "CANCELLED",
                            generation = latest.generation + 1,
                            stateVersion = latest.stateVersion + 1,
                            remainingDays = 0,
                            lastDiagnosticMessage = "已取消待确认授权的预约计划",
                            updatedAtEpochMillis = nowMs
                        )
                        cloudAndParcelDao.upsertLibraryBookingPlan(stoppedReconfirm)
                        stoppedReconfirm
                    }
                    else -> latest
                }
            }
        }
        return if (updated == null) notSent else delegationResult(updated)
    }

    private suspend fun delegationToken(owner: LibraryBookingOwner): String? = try {
        cloudIdentityRepository.resolveValidCloudAccessToken(
            expectedIdentity = owner.cloudSession,
            expectedStudentNo = owner.studentId
        ).takeIf { it.isNotBlank() }
    } catch (_: Exception) {
        currentCoroutineContext().ensureActive()
        null
    }

    /** 保留并发到达的确认、退座回执或新世代。只向调用方返回锁内重读的同一行。 */
    private suspend fun replaceOwnedPlan(
        owner: LibraryBookingOwner,
        expected: LibraryBookingPlanEntity,
        updated: LibraryBookingPlanEntity,
        school: LibrarySeatSessionOwner? = null
    ): LibraryBookingPlanEntity? =
        cloudIdentityRepository.withBookingOperationOwner({ runtimePort.activeSessionGeneration }) { live ->
            if (live != owner || (school != null && !cloudIdentityRepository.isLibrarySeatPageSchoolOwnerConfirmed(school))) {
                return@withBookingOperationOwner null
            }
            database.withTransaction {
                if (cloudAndParcelDao.getLibraryBookingPlanById(expected.id) != expected) return@withTransaction null
                if (updated != expected) cloudAndParcelDao.upsertLibraryBookingPlan(updated)
                cloudAndParcelDao.getLibraryBookingPlanById(expected.id)
            }
        }

    /** 用户重新核实只查询原任务，不重发停止、预约或退座。 */
    suspend fun verifyBookingDelegation(
        expected: LibraryBookingPlanEntity,
        cloud: LibrarySeatCloudScope,
        school: LibrarySeatSessionOwner?
    ): LibraryDelegationResult {
        val (owner, current) = ownedPlan(expected.id, expected, cloud, school) ?: return delegationResult(null)
        if (current.executionMode != BookingExecutionMode.CLOUD_HOSTED.wireName ||
            current.status !in setOf("RESULT_UNKNOWN", "DELEGATION_STOPPED_RESULT_UNKNOWN", "CANCEL_RESULT_UNKNOWN")
        ) return delegationResult(current)
        val token = delegationToken(owner) ?: return delegationResult(null)
        return readDelegation(owner, current, token)
    }

    private suspend fun readDelegation(
        owner: LibraryBookingOwner,
        pending: LibraryBookingPlanEntity,
        token: String
    ): LibraryDelegationResult {
        val session = owner.cloudSession ?: return delegationResult(null)
        if (replaceOwnedPlan(owner, pending, pending) == null) return delegationResult(null)
        val resolved = try {
            withContext(Dispatchers.IO) {
                val path = "/api/v1/sync/snapshot"
                val transport = cloudHttpTransportForTest
                val raw = if (transport != null) {
                    transport("GET", session.apiBaseUrl.trimEnd('/') + path, null, token, emptyMap())
                } else {
                    val response = readCampusCloudBytes(session.apiBaseUrl, path, token, "application/json", 4 * 1024 * 1024)
                    check(response.status == 200)
                    response.bytes.toString(Charsets.UTF_8)
                }
                pending.resolveDelegationSnapshot(JSONObject(raw))
            }
        } catch (_: Exception) {
            currentCoroutineContext().ensureActive()
            null
        }
        val next = resolved ?: if (pending.fireStatus == "STOP_PROCESSING") {
            pending.copy(
                fireStatus = "RESULT_UNKNOWN", stateVersion = pending.stateVersion + 1,
                lastDiagnosticMessage = "未能核实云端任务，停止结果待查，请勿重复提交"
            )
        } else pending
        val latest = replaceOwnedPlan(owner, pending, next)
        return delegationResult(latest)
    }

    /**
     * 仅执行「停止委托 / 取消排队计划」，绝不根据刷新后的最新状态暗中升级为真实学校退座！
     * 学校座位由用户在学校官方入口手动释放。
     */
    suspend fun cancelDualEngineBookingPlan(planId: String) {
        stopInFlightOrQueuedDelegation(planId)
    }

    /** Profile 切走时仍使用预约提交锁，正在投递的提醒完成后由旧 Profile 精确撤回。 */
    internal suspend fun revokeProfileBookingNotifications() {
        cloudIdentityRepository.withBookingStudentId {
            bookingPlanStateMutex.withLock {
                cloudIdentityRepository.recoverCloudBookingRemindersUnderBookingLock()
                for (plan in cloudAndParcelDao.getLibraryBookingPlansSnapshot()) {
                    LibrarySeatAlarmSubsystem.cancelPlanNotifications(appContext, profileId, plan)
                }
            }
        }
    }

    suspend fun rescheduleActiveLocalBookingPlans(nowEpochMillis: Long? = null) =
        rescheduleLocalReminders(nowEpochMillis, strict = false)

    /** 仅对账已提交的本机提醒。失败交给备份中心独立重试，不执行预约请求。 */
    suspend fun restoreBookingReminders(nowEpochMillis: Long? = null) =
        rescheduleLocalReminders(nowEpochMillis, strict = true)

    private suspend fun rescheduleLocalReminders(nowEpochMillis: Long?, strict: Boolean) {
        val sessionGeneration = checkNotNull(runtimePort.activeSessionGeneration) { "账号已切换" }
        cloudIdentityRepository.withBookingStudentId { studentId ->
            bookingPlanStateMutex.withLock {
                val cloudChangePending = cloudIdentityRepository.recoverCloudBookingRemindersUnderBookingLock()
                // 备份中心只在整项成功后清除待办。身份尚未提交时先退出，避免部分补排后误报成功。
                check(!strict || !cloudChangePending) { "云账号变更尚未完成，请核实账号后重试预约提醒恢复" }
                val now = nowEpochMillis ?: System.currentTimeMillis()
                for (plan in cloudAndParcelDao.getLibraryBookingPlansSnapshot()) {
                    if (cloudChangePending && !plan.ownerCloudUserId.isNullOrBlank()) continue
                    if (plan.executionMode == BookingExecutionMode.CLOUD_HOSTED.wireName ||
                        !ownsLocalStage(plan, sessionGeneration, studentId)
                    ) {
                        LibrarySeatAlarmSubsystem.cancelPlanAlarms(appContext, plan.id, plan.generation, strict)
                        continue
                    }
                    when {
                        plan.status == "EXECUTING" || plan.fireStatus.startsWith("DISPATCH_INTENT") -> {
                            LibrarySeatAlarmSubsystem.cancelPlanAlarms(appContext, plan.id, plan.generation, strict)
                            cloudAndParcelDao.upsertLibraryBookingPlan(
                                plan.copy(
                                    status = "RESULT_UNKNOWN",
                                    fireStatus = "RESULT_UNKNOWN",
                                    remainingDays = 0,
                                    stateVersion = plan.stateVersion + 1,
                                    lastDiagnosticMessage = "进程中断恢复：此前抢座请求可能已发出，已转入结果待核对状态（禁止重复提交）",
                                    updatedAtEpochMillis = now
                                )
                            )
                        }
                        plan.isBookingReminderPending() ->
                            LibrarySeatAlarmSubsystem.schedulePlanAlarms(appContext, plan, profileId, sessionGeneration, now, strict)
                        plan.isAwaitingBookingStage() -> restoreUnclaimedReminder(plan, sessionGeneration, now, strict)
                        else -> LibrarySeatAlarmSubsystem.cancelPlanAlarms(appContext, plan.id, plan.generation, strict)
                    }
                }
            }
        }
    }

    private suspend fun restoreUnclaimedReminder(plan: LibraryBookingPlanEntity, sessionGeneration: Long, now: Long, strict: Boolean) {
        val gate = LibraryBookingTripleScheduleStrictSeam.evaluate(plan, TripleScheduleStage.FIRE, now)
        when (gate?.decision) {
            null -> expireActivePlanIfStillCurrent(plan, now, "预约计划时间或模式不可验证，已停止补排", strict)
            LibraryBookingStageGateDecision.FIRE_WINDOW_CLOSED ->
                expireActivePlanIfStillCurrent(plan, now, "已超过本日预约提醒截止时刻", strict)
            LibraryBookingStageGateDecision.TARGET_OUTSIDE_SCHOOL_WINDOW ->
                expireActivePlanIfStillCurrent(plan, now, "目标时刻不在学校允许窗口内", strict)
            else -> LibrarySeatAlarmSubsystem.schedulePlanAlarms(appContext, plan, profileId, sessionGeneration, now, strict)
        }
    }
}

private fun JSONArray.rows(): List<JSONObject> = List(length()) { getJSONObject(it) }

private fun JSONObject.textValue(name: String): String? =
    (opt(name) as? String)?.trim()?.takeIf { it.cleanNullableLiteral() == it }

// 云端先修改内存，再严格落盘并删除标记。只有缺省或显式 false 可继续核实。
private fun JSONObject.hasUnpersistedStop(): Boolean =
    has("_stopPersistencePending") && opt("_stopPersistencePending") != false

// 兼容旧快照未携带的可选标识。已提供的标识必须能逐项对上，不能把畸形值当作缺省。
private fun JSONObject.matchesIfPresent(key: String, expected: String?): Boolean =
    isNull(key) || (expected != null && textValue(key) == expected)

private fun LibraryBookingPlanEntity.acceptsSnapshotRow(row: JSONObject): Boolean =
    !row.hasUnpersistedStop() &&
        (!row.has("cloud_user_id") || row.opt("cloud_user_id") == ownerCloudUserId) &&
        row.matchesIfPresent("student_no", ownerStudentId) && row.matchesIfPresent("school_id", schoolId)

private fun JSONObject.schoolReceipt(): JSONObject? =
    optJSONObject("school_reservation") ?: optJSONObject("schoolReservation")

/** 与普通同步一致，任何一处声称已退座，都须由同一笔已落盘的学校回执证实。 */
private fun LibraryBookingPlanEntity.acceptsSchoolReceipt(child: JSONObject, childId: String, parentId: String): Boolean {
    val snake = !child.isNull("school_reservation")
    val camel = !child.isNull("schoolReservation")
    val receipt = child.schoolReceipt()
    if ((snake && camel) || ((snake || camel) && receipt == null)) return false
    val evidence = receipt?.optJSONObject("confirmed_booking_evidence")
    for (row in listOfNotNull(receipt, evidence)) {
        if (!acceptsSnapshotRow(row) || !row.matchesIfPresent("job_id", childId) ||
            !row.matchesIfPresent("plan_id", parentId)
        ) return false
    }
    val booking = receipt?.textValue("external_booking_id")
    if (booking != null && (!child.matchesIfPresent("external_booking_id", booking) ||
            evidence?.matchesIfPresent("external_booking_id", booking) == false)
    ) return false
    val cancelled = "SCHOOL_CANCELLED"
    val claimsCancellation = child.textValue("state") == cancelled || child.textValue("display_status") == cancelled ||
        child.textValue("school_cancellation_state") == cancelled || receipt?.textValue("official_status") == cancelled ||
        receipt?.textValue("school_cancellation_state") == cancelled
    if (!claimsCancellation) return true
    return receipt != null && booking != null &&
        child.textValue("state") == cancelled && child.textValue("school_cancellation_state") == cancelled &&
        (!child.has("display_status") || child.textValue("display_status") == cancelled) &&
        child.textValue("external_execution_state") !in setOf("DISPATCH_INTENT", "RESULT_UNKNOWN") &&
        receipt.textValue("official_status") == cancelled &&
        receipt.matchesIfPresent("school_cancellation_state", cancelled)
}

/** 只认同一账号、同一子任务和禁用的父计划。缺行、同日别单或只返回受理均不能证明已经停止。 */
private fun LibraryBookingPlanEntity.resolveDelegationSnapshot(root: JSONObject): LibraryBookingPlanEntity? {
    if (root.opt("ok") != true) return null
    val data = root.getJSONObject("data")
    if (data.getJSONObject("user").textValue("cloud_user_id") != ownerCloudUserId) return null
    val jobs = data.getJSONArray("reservation_jobs").rows()
    val parents = data.getJSONArray("reservation_plans").rows()
    val jobId = cloudJobId?.trim()?.takeUnless { it.isBlank() || it.startsWith("cjob_") }
    val parent = if (jobId != null) {
        val job = jobs.singleOrNull { it.textValue("id") == jobId } ?: return null
        val parentId = job.textValue("plan_id") ?: return null
        parents.singleOrNull { it.textValue("id") == parentId }
    } else {
        parents.singleOrNull { it.textValue("id") == id || it.textValue("client_plan_id") == id }
    } ?: return null
    val parentId = parent.textValue("id") ?: return null
    if (parents.count { it.textValue("id") == parentId } != 1) return null
    val children = jobs.filter { it.textValue("plan_id") == parentId }
    val job = children.singleOrNull {
        it.textValue("booking_local_date") == targetLocalDate && (jobId == null || it.textValue("id") == jobId)
    } ?: return null
    val remoteId = job.textValue("id") ?: return null
    // 停止按整组计划提交。任一同计划任务仍待落盘时，不得把快照中的确认、退座或停止写成回执。
    val enabled = parent.opt("enabled") as? Boolean ?: return null
    val intent = parent.opt("user_intent_state")
    when (intent) {
        "STOP_REQUESTED", "REVOKED" -> if (enabled) return null
        "ACTIVE" -> if (!enabled) return null
        else -> return null
    }
    if (!acceptsSnapshotRow(parent)) return null
    val jobCounts = jobs.groupingBy { it.textValue("id") }.eachCount()
    // 按父计划检查同组全部任务及回执，未关联的其他计划不影响此次核实。
    for (child in children) {
        val childId = child.textValue("id") ?: return null
        if (jobCounts[childId] != 1 || !acceptsSnapshotRow(child) || child.opt("user_intent_state") != intent ||
            !acceptsSchoolReceipt(child, childId, parentId)
        ) return null
        if (child.has("parent_plan_enabled") && child.opt("parent_plan_enabled") != enabled) return null
        if (child.has("parent_plan_user_intent_state") && child.opt("parent_plan_user_intent_state") != intent) return null
    }
    val state = job.textValue("state") ?: return null
    val display = job.textValue("display_status") ?: state
    val execution = job.textValue("external_execution_state")
    val cancellation = job.textValue("school_cancellation_state")
    val inactive = !enabled && children.filterNot { it === job }.all {
        it.textValue("state") in setOf("CANCELLED", "EXPIRED", "FAILED", "SCHOOL_CANCELLED", "CONFIRMED") &&
            it.textValue("external_execution_state") !in setOf("DISPATCH_INTENT", "RESULT_UNKNOWN")
    }
    val updated = copy(
        cloudJobId = remoteId,
        remainingDays = 0,
        stateVersion = stateVersion + 1,
        updatedAtEpochMillis = System.currentTimeMillis()
    )
    val reservation = job.schoolReceipt()
    val receiptId = reservation?.textValue("external_booking_id")
    if (state == "SCHOOL_CANCELLED") {
        if (!inactive || receiptId == null || (externalBookingId != null && externalBookingId != receiptId)) return null
        return updated.copy(
            status = "SCHOOL_CANCELLED", fireStatus = "SCHOOL_CANCELLED", externalBookingId = receiptId,
            lastDiagnosticMessage = "已查到原预约的学校退座回执"
        )
    }
    // 未知退座必须等到同一预约的退座回执，旧确认或仅停止委托都不能覆盖它。
    if (status == "CANCEL_RESULT_UNKNOWN") return null
    if (state == "CANCEL_RESULT_UNKNOWN" || display == "CANCEL_RESULT_UNKNOWN" ||
        cancellation in setOf("CANCEL_IN_PROGRESS", "CANCEL_RESULT_UNKNOWN")
    ) return updated.copy(
        status = "CANCEL_RESULT_UNKNOWN", fireStatus = "CANCEL_RESULT_UNKNOWN",
        externalBookingId = externalBookingId ?: receiptId,
        lastDiagnosticMessage = "学校退座结果待查，请前往学校官方页面核实"
    )
    if (state in setOf("CONFIRMED", "DELEGATION_STOPPED_SCHOOL_CONFIRMED") && execution == "SCHOOL_CONFIRMED") {
        val evidence = reservation?.optJSONObject("confirmed_booking_evidence")
        fun confirmed(field: String) = reservation?.textValue(field) ?: evidence?.textValue(field)
        val booking = confirmed("external_booking_id") ?: return null
        val seat = confirmed("seat_alias") ?: return null
        val area = confirmed("region_alias") ?: return null
        val hash = confirmed("evidence_sha256") ?: return null
        val simulated = booking.startsWith("haut_mock_")
        if (booking == remoteId || booking == parentId || booking.startsWith("cjob_") ||
            booking.startsWith("plan_") || (booking.startsWith("haut_") && !simulated) ||
            (job.textValue("capability") == "MOCK_ONLY" && !simulated) ||
            (job.textValue("external_booking_id")?.let { it != booking } == true) ||
            cancellation == "SCHOOL_CANCELLED" ||
            display !in setOf("CONFIRMED", "SCHOOL_CONFIRMED", "DELEGATION_STOPPED_SCHOOL_CONFIRMED")
        ) return null
        val confirmedStatus = if (inactive) "DELEGATION_STOPPED_SCHOOL_CONFIRMED" else "CONFIRMED"
        return updated.copy(
            status = confirmedStatus, fireStatus = confirmedStatus, externalBookingId = booking, evidenceSha256 = hash,
            preferredSeatLabel = seat, preferredAreaName = area,
            lastDiagnosticMessage = when {
                simulated && inactive -> "模拟委托已停止，已取得模拟预约回执"
                simulated -> "已取得模拟预约回执，后续委托是否停止仍待核实"
                inactive -> "委托已停止，学校已确认预约，未发起退座"
                else -> "学校已确认预约，后续委托是否停止仍待核实"
            }
        )
    }
    if (state == "EXECUTING" || execution == "DISPATCH_INTENT") {
        return updated.copy(
            status = "RESULT_UNKNOWN", fireStatus = "STOP_PROCESSING",
            lastDiagnosticMessage = "云端任务处理中，停止结果待查，请勿重复提交"
        )
    }
    if (!inactive || state != "CANCELLED" || display !in setOf("CANCELLED", "DELEGATION_STOPPED") ||
        execution != "NOT_DISPATCHED" ||
        cancellation !in setOf(null, "NOT_REQUESTED") || reservation != null ||
        job.textValue("external_booking_id") != null || !externalBookingId.isNullOrBlank() || !evidenceSha256.isNullOrBlank()
    ) return null
    return updated.copy(
        status = "CANCELLED", fireStatus = "CANCELLED",
        lastDiagnosticMessage = "云端委托已停止，本次预约请求未发往学校"
    )
}
