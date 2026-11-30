package cn.edu.haut.campus.core.database

import android.content.Context
import androidx.room.withTransaction
import cn.edu.haut.campus.core.campusservices.BookingExecutionMode
import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper
import cn.edu.haut.campus.core.campusservices.DualEngineReservationPlanner
import cn.edu.haut.campus.core.campusservices.LibraryBookingStageGateDecision
import cn.edu.haut.campus.core.campusservices.TripleScheduleStage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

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

    private val repoScope
        get() = runtimePort.repoScope

    private suspend fun syncWithCampusCloud() = runtimePort.syncWithCampusCloud()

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
        diagnosticMessage: String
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
            knownGeneration = snapshot.generation
        )
        return true
    }

    /**
     * 停止排队中或正在执行中的抢座委托（仅停止后续尝试与多日续期，绝不伪造学校已退座，也不自动取消已确认座位）：
     * - 若在未向学校发出外部写请求前停止，转入 CANCELLED；
     * - 若外部请求已发出或处于云端执行/未知状态，转入 DELEGATION_STOPPED_RESULT_UNKNOWN 保留待核对证据。
     */
    suspend fun stopInFlightOrQueuedDelegation(planId: String): LibraryBookingPlanEntity? {
        val start = cloudIdentityRepository.withBookingOperationOwner({ runtimePort.activeSessionGeneration }) { owner ->
            val plan = cloudAndParcelDao.getLibraryBookingPlanById(planId)
            if (owner == null || plan == null || !owner.owns(plan, environment.accountProfile.schoolId)) null else owner to plan
        } ?: return null
        val (owner, current) = start
        val cloudSession = owner.cloudSession
        val cloudStopSent = if (current.executionMode == BookingExecutionMode.CLOUD_HOSTED.wireName && cloudSession != null) {
            val token = cloudIdentityRepository.resolveValidCloudAccessToken(
                expectedIdentity = cloudSession,
                expectedStudentNo = owner.studentId
            )
            val stillCurrent = cloudIdentityRepository.withBookingOperationOwner({ runtimePort.activeSessionGeneration }) { live ->
                live == owner && cloudAndParcelDao.getLibraryBookingPlanById(planId) == current
            }
            if (!stillCurrent) return null
            token.isNotBlank() && withContext(Dispatchers.IO) {
                CampusCloudOidcHelper.stopCloudDelegationWithoutLiveSeatCancel(
                    accessToken = token,
                    cloudJobId = current.cloudJobId,
                    planId = current.id,
                    cloudBaseUrl = cloudSession.apiBaseUrl,
                    httpTransport = cloudHttpTransportForTest
                )
            }
        } else false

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
                if (cancelledQueued > 0) {
                    val latestAfterCancel = cloudAndParcelDao.getLibraryBookingPlanById(planId)
                    if (latestAfterCancel != null &&
                        latestAfterCancel.executionMode == BookingExecutionMode.CLOUD_HOSTED.wireName &&
                        !latestAfterCancel.cloudJobId.isNullOrBlank() &&
                        !latestAfterCancel.cloudJobId.startsWith("cjob_") &&
                        !cloudStopSent
                    ) {
                        // 离线停止已有云端真实 jobId 的排队任务：不能假定云端已停，转入 DELEGATION_STOPPED_RESULT_UNKNOWN
                        val guarded = latestAfterCancel.copy(
                            status = "DELEGATION_STOPPED_RESULT_UNKNOWN",
                            fireStatus = "DELEGATION_STOPPED_RESULT_UNKNOWN",
                            lastDiagnosticMessage = "本机已记录停止委托，但当前未联网确认云端任务已停止，结果待核对",
                            updatedAtEpochMillis = nowMs
                        )
                        cloudAndParcelDao.upsertLibraryBookingPlan(guarded)
                        return@withTransaction guarded
                    }
                    return@withTransaction latestAfterCancel
                }

                when {
                    latest.status in setOf("CONFIRMED", "DELEGATION_STOPPED_SCHOOL_CONFIRMED") -> {
                        // 点击「停止委托」与在途 FIRE 成功返回发生交错竞态：仅停止后续委托与多日续期，严禁越权代调学校退座接口！
                        val stoppedConfirmed = latest.copy(
                            status = "DELEGATION_STOPPED_SCHOOL_CONFIRMED",
                            fireStatus = "DELEGATION_STOPPED_SCHOOL_CONFIRMED",
                            generation = latest.generation + 1,
                            stateVersion = latest.stateVersion + 1,
                            remainingDays = 0,
                            lastDiagnosticMessage = "已停止后续委托与自动续期；本次在途抢座已在学校端成功锁定座位（未发起退座），如需释放请点击「学校退座」",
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
                    latest.status in setOf("EXECUTING", "RESULT_UNKNOWN", "DELEGATION_STOPPED_RESULT_UNKNOWN") ||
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
        if (updated != null) repoScope.launch { runCatching { syncWithCampusCloud() } }
        return updated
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

    suspend fun rescheduleActiveLocalBookingPlans(nowEpochMillis: Long? = null) {
        val sessionGeneration = checkNotNull(runtimePort.activeSessionGeneration) { "账号已切换" }
        cloudIdentityRepository.withBookingStudentId { studentId ->
            bookingPlanStateMutex.withLock {
                val cloudChangePending = cloudIdentityRepository.recoverCloudBookingRemindersUnderBookingLock()
                val now = nowEpochMillis ?: System.currentTimeMillis()
                for (plan in cloudAndParcelDao.getLibraryBookingPlansSnapshot()) {
                    if (cloudChangePending && !plan.ownerCloudUserId.isNullOrBlank()) continue
                    if (plan.executionMode == BookingExecutionMode.CLOUD_HOSTED.wireName ||
                        !ownsLocalStage(plan, sessionGeneration, studentId)
                    ) {
                        LibrarySeatAlarmSubsystem.cancelPlanAlarms(appContext, plan.id, plan.generation)
                        continue
                    }
                    when {
                        plan.status == "EXECUTING" || plan.fireStatus.startsWith("DISPATCH_INTENT") -> {
                            LibrarySeatAlarmSubsystem.cancelPlanAlarms(appContext, plan.id, plan.generation)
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
                            LibrarySeatAlarmSubsystem.schedulePlanAlarms(appContext, plan, profileId, sessionGeneration, now)
                        plan.isAwaitingBookingStage() -> restoreUnclaimedReminder(plan, sessionGeneration, now)
                        else -> LibrarySeatAlarmSubsystem.cancelPlanAlarms(appContext, plan.id, plan.generation)
                    }
                }
            }
        }
    }

    private suspend fun restoreUnclaimedReminder(plan: LibraryBookingPlanEntity, sessionGeneration: Long, now: Long) {
        val gate = LibraryBookingTripleScheduleStrictSeam.evaluate(plan, TripleScheduleStage.FIRE, now)
        when (gate?.decision) {
            null -> expireActivePlanIfStillCurrent(plan, now, "预约计划时间或模式不可验证，已停止补排")
            LibraryBookingStageGateDecision.FIRE_WINDOW_CLOSED ->
                expireActivePlanIfStillCurrent(plan, now, "已超过本日预约提醒截止时刻")
            LibraryBookingStageGateDecision.TARGET_OUTSIDE_SCHOOL_WINDOW ->
                expireActivePlanIfStillCurrent(plan, now, "目标时刻不在学校允许窗口内")
            else -> LibrarySeatAlarmSubsystem.schedulePlanAlarms(appContext, plan, profileId, sessionGeneration, now)
        }
    }
}
