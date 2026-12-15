package cn.edu.haut.campus.core.reminder

import android.content.Context
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.DirectScheduleData
import cn.edu.haut.campus.core.database.ProfileDataWipePhase
import cn.edu.haut.campus.core.database.toDomain
import cn.edu.haut.campus.core.database.toEntity
import cn.edu.haut.campus.core.domain.CampusDiningRecommender
import cn.edu.haut.campus.core.domain.ClassroomBuildingResolver
import cn.edu.haut.campus.core.domain.ReminderPlanner
import cn.edu.haut.campus.core.domain.ReminderPolicyEngine
import cn.edu.haut.campus.core.model.EffectiveReminderPolicy
import cn.edu.haut.campus.core.model.ExamScheduleItem
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import cn.edu.haut.campus.core.model.ReminderAccuracyMode
import cn.edu.haut.campus.core.model.ReminderEvent
import cn.edu.haut.campus.core.model.ReminderEventType
import cn.edu.haut.campus.core.model.ReminderKind
import cn.edu.haut.campus.core.model.ReminderSchedulerState
import cn.edu.haut.campus.core.model.ReminderTaskDomain
import cn.edu.haut.campus.core.model.ReminderTaskStatus
import cn.edu.haut.campus.core.model.SnoozeChoice
import cn.edu.haut.campus.core.model.SnoozeOptionEvaluation
import cn.edu.haut.campus.core.model.SnoozeOutcome
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.UUID

data class ReconcileReport(
    val reason: String,
    val activeScheduledCount: Int,
    val exactScheduledCount: Int,
    val inexactScheduledCount: Int,
    val cancelledCount: Int,
    val nextTriggerEpochMs: Long?
)

class ReminderCoordinator internal constructor(
    private val appContext: Context,
    private val repository: CampusRepository,
    private val alarmScheduler: AlarmScheduler,
    private val accountScope: AccountBackgroundScope,
    private val buildCurrentWindowEvents: (Instant, DirectScheduleData, List<ExamScheduleItem>) -> List<ReminderEvent>
) {
    // 保留四参 JVM 构造器，供生产装配和今日页的反射夹具共用。
    internal constructor(
        appContext: Context,
        repository: CampusRepository,
        alarmScheduler: AlarmScheduler,
        accountScope: AccountBackgroundScope
    ) : this(appContext, repository, alarmScheduler, accountScope, ReminderWindow::project)

    @Volatile private var active = true
    private fun requireActive() {
        check(active && repository.isSessionActive) { "账号已切换，请返回当前账号重试" }
    }
    private val coordinatorScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val reconcileMutex = Mutex()
    private val liveCourseTicker = LiveCourseTicker(alarmScheduler)
    private val timeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

    fun initialize() = initializeWithWork(
        enqueue = { ReminderReconcileWorker.ensurePeriodic(appContext, accountScope) },
        cancel = { ReminderReconcileWorker.cancelForWipe(appContext, accountScope) }
    )

    internal fun initializeWithWork(
        enqueue: suspend () -> Unit,
        cancel: suspend () -> Unit,
        writeDiagnostic: suspend (String) -> Unit = { repository.campusServicesRepository.appendReminderDiagnosticLog(it) },
        waitForRetry: suspend (Long) -> Unit = { delay(it) }
    ) {
        ReminderNotificationFactory.ensureChannels(appContext)
        val wiper = repository.profileDataWiper
        repository.onScheduleOrPolicyChangedListener = { reason ->
            val state = wiper.wipeState.value
            if (state.allowsAccess) coordinatorScope.launch {
                wiper.withProfileDataAccess<Unit>(state.generation, state.phase == ProfileDataWipePhase.SUCCEEDED) {
                    if (active && repository.isSessionActive) reconcileNow(reason = reason, forceRescheduleAlarms = false)
                }
            }
        }

        wiper.onBeforeWipePersonalDataHook = {
            cancel()
            reconcileMutex.withLock { cancelAllActiveAlarmsAndNotifications() }
        }

        // 冷启动续清、手动重试和原会话内清除都不重新绑定协调器。重新完成引导后只按新档案内容补排。
        coordinatorScope.launch {
            combine(wiper.wipeState, wiper.configuredAccessChanges) { state, configured ->
                when (state.phase) {
                    ProfileDataWipePhase.IDLE -> state
                    ProfileDataWipePhase.SUCCEEDED -> state.takeIf { configured }
                    else -> null
                }
            }.distinctUntilChanged().collectLatest { state ->
                if (state == null) return@collectLatest
                val recovered = state.phase == ProfileDataWipePhase.SUCCEEDED
                var firstAttempt = true
                var backoffMs = 1_000L
                fun currentSession() = active && repository.sessionGeneration == accountScope.epoch
                while (currentSession()) {
                    val registered = wiper.withProfileDataAccess<Boolean?>(state.generation, requireConfiguration = recovered) {
                        if (!currentSession()) return@withProfileDataAccess null
                        val success = tryRegistrationStep(enqueue)
                        if (!currentSession()) return@withProfileDataAccess null

                        // 仅登记结果决定退避。补排可能已经写入部分闹钟，登记重试时不重复执行。
                        val localFailed = firstAttempt && !tryRegistrationStep {
                            reconcileNow(if (recovered) "重新配置档案" else "APP_STARTUP", forceRescheduleAlarms = true)
                        }
                        if (!currentSession()) return@withProfileDataAccess null
                        val message = when {
                            localFailed && !success -> "周期提醒登记失败，正在自动重试；本地提醒补排未完成"
                            localFailed -> "本地提醒补排未完成"
                            firstAttempt && !success -> "周期提醒登记失败，正在自动重试"
                            !firstAttempt && success -> "周期提醒已恢复登记"
                            else -> null
                        }
                        if (message != null) tryRegistrationStep { writeDiagnostic(message) }
                        success
                    } ?: return@collectLatest
                    if (registered) return@collectLatest
                    // 在擦除屏障外等待。新世代、配置撤回及协调器停用会取消旧重试。
                    firstAttempt = false
                    waitForRetry(backoffMs)
                    backoffMs = (backoffMs * 2).coerceAtMost(60_000L)
                }
            }
        }
    }

    // 只隔离单步的普通异常。档案屏障、退避和协程取消仍由外层管理。
    private suspend fun tryRegistrationStep(step: suspend () -> Unit): Boolean {
        val completed = try {
            step()
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            false
        }
        // 底层操作在取消时也可能返回普通的读写错误。
        currentCoroutineContext().ensureActive()
        return completed
    }

    suspend fun reconcileNow(
        reason: String,
        forceRescheduleAlarms: Boolean = false,
        now: Instant = Instant.now()
    ): ReconcileReport = reconcileMutex.withLock {
        requireActive()
        val nowMs = now.toEpochMilli()
        val reminderDao = repository.campusServicesRepository.reminderDao()

        // 1. 回收超过 60 秒未完成的 CLAIMED 孤儿任务
        reminderDao.recoverStaleClaimedTasks(
            staleBeforeMs = nowMs - 60_000L,
            nowMs = nowMs
        )

        // 2. 读取课表、考试、全局配置、单课程覆盖规则与已持久化任务
        val scheduleSnapshot = repository.timetableRepository.getDirectScheduleDataSnapshot()
        val exams = repository.examRepository.getExamSchedulesSnapshot()
        val globalConfig = repository.campusServicesRepository.getReminderConfigSnapshot()
        val overrides = repository.campusServicesRepository.getReminderEventOverridesSnapshot()
            .associateBy { it.eventScopeKey }

        val windowStartMs = now.minus(Duration.ofDays(1)).toEpochMilli()
        val windowEndMs = now.plus(Duration.ofDays(10)).toEpochMilli()
        val tasksInWindow = reminderDao.getTasksInEventWindow(windowStartMs, windowEndMs).map { it.toDomain() }
        val activeTasks = reminderDao.getAllActiveTasksSnapshot().map { it.toDomain() }
        val persistedTasks = (tasksInWindow + activeTasks).distinctBy { it.id }

        val currentEvents = buildCurrentWindowEvents(now, scheduleSnapshot, exams)
        val desiredPlans = ReminderPlanner.planAllEvents(
            events = currentEvents,
            globalConfig = globalConfig,
            overridesByScope = overrides,
            now = now
        )

        // 触发点过去后，规划器会把不再需要调度的任务改为过期。保留已被禁止的记录及原因，
        // 若事件发生调整又生成了计划，仍交给规划器按版本处理。
        val desiredKeys = desiredPlans.mapTo(hashSetOf()) { it.taskKey }
        val diff = ReminderPlanner.computeReconcileDiff(
            currentEvents = currentEvents,
            desiredPlans = desiredPlans,
            persistedTasks = persistedTasks.filterNot {
                it.status == ReminderTaskStatus.SUPPRESSED && it.taskKey !in desiredKeys
            },
            remindersEnabled = globalConfig.enabled,
            now = now
        )

        // 3. 取消已失效的旧代闹钟与旧通知
        for ((taskId, generation) in diff.alarmsToCancel) {
            alarmScheduler.cancel(taskId, generation)
        }
        for (taskId in diff.notificationsToCancelTaskIds) {
            ReminderNotificationFactory.cancelNotificationForTask(appContext, taskId)
        }

        // 4. 持久化对账状态变更
        if (diff.tasksToUpsert.isNotEmpty()) {
            reminderDao.upsertTasks(diff.tasksToUpsert.map { it.toEntity() })
        }

        // 5. 计算需要向 AlarmManager 注册的任务集合
        val tasksToScheduleMap = linkedMapOf<String, ReminderTaskDomain>()
        for (task in diff.tasksToSchedule) {
            if (task.scheduledAtEpochMs > nowMs) {
                tasksToScheduleMap[task.id] = task
            }
        }
        if (forceRescheduleAlarms && globalConfig.enabled) {
            val latestActive = reminderDao.getAllActiveTasksSnapshot().map { it.toDomain() }
            for (task in latestActive) {
                if (task.status in setOf(ReminderTaskStatus.PENDING, ReminderTaskStatus.SNOOZED) &&
                    task.scheduledAtEpochMs > nowMs
                ) {
                    tasksToScheduleMap[task.id] = task
                }
            }
        }

        var exactCount = 0
        var inexactCount = 0
        for (task in tasksToScheduleMap.values) {
            when (val outcome = alarmScheduler.schedule(task, preferExact = globalConfig.preciseReminderPreferred)) {
                is ScheduleOutcome.Scheduled -> {
                    if (outcome.mode == ReminderAccuracyMode.EXACT) exactCount++ else inexactCount++
                    reminderDao.markScheduleResultIfGenerationMatches(
                        taskId = task.id,
                        expectedGeneration = task.generation,
                        schedulerState = outcome.schedulerState.name,
                        scheduleMode = outcome.mode.name,
                        errorCode = outcome.fallbackNote,
                        nowMs = nowMs
                    )
                }
                is ScheduleOutcome.Failed -> {
                    reminderDao.markScheduleResultIfGenerationMatches(
                        taskId = task.id,
                        expectedGeneration = task.generation,
                        schedulerState = ReminderSchedulerState.ERROR.name,
                        scheduleMode = ReminderAccuracyMode.NONE.name,
                        errorCode = outcome.errorCode,
                        nowMs = nowMs
                    )
                }
            }
        }

        // 6. 清理 14 天前的历史终态记录
        reminderDao.pruneHistoricalTasks(
            olderThanEpochMs = now.minus(Duration.ofDays(14)).toEpochMilli()
        )

        val remainingActive = reminderDao.getAllActiveTasksSnapshot()
            .map { it.toDomain() }
            .filter { it.status in setOf(ReminderTaskStatus.PENDING, ReminderTaskStatus.SNOOZED) }
            .sortedBy { it.scheduledAtEpochMs }

        val nextTriggerMs = remainingActive.firstOrNull()?.scheduledAtEpochMs
        val nextTriggerText = nextTriggerMs?.let {
            Instant.ofEpochMilli(it).atZone(HAUT_ZONE_ID).format(timeFormatter)
        } ?: "暂无"

        // 摘要只存调度结果。渠道开关可能在两次对账间变化，设置页恢复时重新读取。
        val summary = "待提醒 ${remainingActive.size} 项 · 下次：$nextTriggerText"
        val warnings = if (globalConfig.enabled) {
            val permissions = ReminderPermissions.inspect(appContext)
            ReminderEventType.entries.mapNotNull(permissions::blockedReason).distinct().map { it.message }
        } else {
            listOf("提醒总开关已关闭")
        }
        repository.campusServicesRepository.appendReminderDiagnosticLog(
            message = "已更新提醒计划($reason)：待提醒 ${remainingActive.size} 项，变更 ${diff.tasksToUpsert.size} 项，取消 ${diff.alarmsToCancel.size} 项" +
                warnings.joinToString(separator = "") { " · $it" },
            reconcileSummary = summary
        )

        runCatching {
            syncLiveCourseNotification(
                now = now,
                currentEvents = currentEvents,
                globalConfig = globalConfig
            )
        }
        runCatching {
            syncMealRecommendationNotification(
                now = now,
                currentEvents = currentEvents,
                buildings = scheduleSnapshot.buildings,
                globalConfig = globalConfig
            )
        }

        ReconcileReport(
            reason = reason,
            activeScheduledCount = remainingActive.size,
            exactScheduledCount = exactCount,
            inexactScheduledCount = inexactCount,
            cancelledCount = diff.alarmsToCancel.size,
            nextTriggerEpochMs = nextTriggerMs
        )
    }

    suspend fun onAlarmFired(
        taskId: String,
        expectedGeneration: Int,
        now: Instant = Instant.now(),
        expectedEventKey: String? = null,
        expectedEventRevision: String? = null,
        expectedPolicyRevision: String? = null
    ) {
        if (taskId == LIVE_COURSE_BOUNDARY_TASK_ID || taskId == LiveCourseTicker.TASK_ID) {
            runCatching {
                val scheduleSnapshot = repository.timetableRepository.getDirectScheduleDataSnapshot()
                val exams = repository.examRepository.getExamSchedulesSnapshot()
                val globalConfig = repository.campusServicesRepository.getReminderConfigSnapshot()
                val currentEvents = buildCurrentWindowEvents(now, scheduleSnapshot, exams)
                syncLiveCourseNotification(
                    now = now,
                    currentEvents = currentEvents,
                    globalConfig = globalConfig,
                    expectedEventKey = expectedEventKey,
                    expectedEventRevision = expectedEventRevision,
                    expectedPolicyRevision = expectedPolicyRevision
                )
            }
            return
        }
        if (taskId == MEAL_RECOMMEND_BOUNDARY_TASK_ID) {
            runCatching {
                val scheduleSnapshot = repository.timetableRepository.getDirectScheduleDataSnapshot()
                val exams = repository.examRepository.getExamSchedulesSnapshot()
                val globalConfig = repository.campusServicesRepository.getReminderConfigSnapshot()
                val currentEvents = buildCurrentWindowEvents(now, scheduleSnapshot, exams)
                syncMealRecommendationNotification(
                    now = now,
                    currentEvents = currentEvents,
                    buildings = scheduleSnapshot.buildings,
                    globalConfig = globalConfig
                )
            }
            return
        }
        val nowMs = now.toEpochMilli()
        val reminderDao = repository.campusServicesRepository.reminderDao()

        // 1. 原子 CAS 认领（防重放、防旧代广播误响）
        val claimedRows = reminderDao.claimFire(
            taskId = taskId,
            expectedGeneration = expectedGeneration,
            nowMs = nowMs
        )
        if (claimedRows == 0) {
            repository.campusServicesRepository.appendReminderDiagnosticLog("忽略过期或重复广播：task=$taskId gen=$expectedGeneration")
            return
        }

        val task = reminderDao.getById(taskId)?.toDomain() ?: return
        val reminderName = when (task.reminderKind) {
            ReminderKind.CLASS_BEFORE -> "课前提醒"
            ReminderKind.EXAM_DAY_BEFORE -> "考前一天提醒"
            ReminderKind.EXAM_HOUR_BEFORE -> "考前一小时提醒"
        }
        val globalConfig = repository.campusServicesRepository.getReminderConfigSnapshot()
        if (!globalConfig.enabled) {
            reminderDao.markTerminal(
                taskId = taskId,
                terminalStatus = ReminderTaskStatus.CANCELLED.name,
                reason = "GLOBAL_REMINDERS_DISABLED",
                nowMs = nowMs
            )
            repository.campusServicesRepository.appendReminderDiagnosticLog("${reminderName}已取消，提醒总开关已关闭")
            return
        }

        val scheduleSnapshot = repository.timetableRepository.getDirectScheduleDataSnapshot()
        val exams = repository.examRepository.getExamSchedulesSnapshot()
        val currentEvents = buildCurrentWindowEvents(now, scheduleSnapshot, exams)
        val currentEvent = currentEvents.firstOrNull { it.eventKey == task.eventKey }

        if (currentEvent == null || currentEvent.isCancelled ||
            currentEvent.type != task.eventType || currentEvent.revision != task.eventRevision
        ) {
            reminderDao.markTerminal(
                taskId = taskId,
                terminalStatus = ReminderTaskStatus.CANCELLED.name,
                reason = "EVENT_CHANGED_OR_CANCELLED_AT_FIRE",
                nowMs = nowMs
            )
            ReminderNotificationFactory.cancelNotificationForTask(appContext, taskId)
            repository.campusServicesRepository.appendReminderDiagnosticLog("事件已变更或取消，跳过通知：${task.eventKey}")
            return
        }

        val eventEndInstant = currentEvent.endAt ?: currentEvent.startAt.plus(Duration.ofMinutes(95))
        val expiredReason = when {
            !now.isBefore(eventEndInstant) -> "EVENT_ALREADY_ENDED"
            task.snoozeCount == 0 && !now.isBefore(currentEvent.startAt) -> "MISSED_PAST_EVENT_START"
            else -> null
        }
        if (expiredReason != null) {
            reminderDao.markTerminal(
                taskId = taskId,
                terminalStatus = ReminderTaskStatus.EXPIRED.name,
                reason = expiredReason,
                nowMs = nowMs
            )
            repository.campusServicesRepository.appendReminderDiagnosticLog("${reminderName}已过期，未提交系统")
            return
        }

        val overrides = repository.campusServicesRepository.getReminderEventOverridesSnapshot().associateBy { it.eventScopeKey }
        val effectivePolicy = ReminderPolicyEngine.resolveEffectivePolicy(
            event = currentEvent,
            globalConfig = globalConfig,
            overridesByScope = overrides
        )
        if (!effectivePolicy.enabled) {
            reminderDao.markTerminal(
                taskId = taskId,
                terminalStatus = ReminderTaskStatus.CANCELLED.name,
                reason = "EVENT_POLICY_DISABLED",
                nowMs = nowMs
            )
            return
        }

        if (!active || !repository.isSessionActive) return
        val block = ReminderPermissions.inspect(appContext).blockedReason(task.eventType)
        val posted = block == null && ReminderNotificationFactory.postReminderNotification(
            context = appContext,
            accountScope = accountScope,
            task = task,
            event = currentEvent,
            policy = effectivePolicy,
            lockscreenPrivate = globalConfig.lockscreenPrivate,
            now = now
        )
        if (posted) {
            reminderDao.markFired(
                taskId = taskId,
                expectedGeneration = expectedGeneration,
                nowMs = nowMs
            )
            repository.campusServicesRepository.appendReminderDiagnosticLog(
                message = "${reminderName}已提交系统（第${task.snoozeCount + 1}次提醒）"
            )
            runCatching {
                syncLiveCourseNotification(
                    now = now,
                    currentEvents = currentEvents,
                    globalConfig = globalConfig
                )
            }
        } else {
            // 提交前权限可能刚被撤回，区分权限变化与系统提交异常。
            val cause = block ?: ReminderPermissions.inspect(appContext).blockedReason(task.eventType)
            reminderDao.markTerminal(
                taskId = taskId,
                terminalStatus = ReminderTaskStatus.SUPPRESSED.name,
                reason = cause?.name ?: "NOTIFICATION_POST_FAILED",
                nowMs = nowMs
            )
            val detail = cause?.let { "被禁止，${it.message}" } ?: "提交系统失败"
            repository.campusServicesRepository.appendReminderDiagnosticLog("$reminderName$detail")
        }
    }

    suspend fun snoozeTask(
        taskId: String,
        expectedGeneration: Int?,
        choice: SnoozeChoice,
        now: Instant = Instant.now()
    ): SnoozeOutcome {
        val nowMs = now.toEpochMilli()
        val reminderDao = repository.campusServicesRepository.reminderDao()
        val existing = reminderDao.getById(taskId)?.toDomain()
            ?: return SnoozeOutcome.NotFound

        if (expectedGeneration != null && existing.generation != expectedGeneration) {
            return SnoozeOutcome.ConcurrentlyHandled
        }

        val globalConfig = repository.campusServicesRepository.getReminderConfigSnapshot()
        val overrides = repository.campusServicesRepository.getReminderEventOverridesSnapshot().associateBy { it.eventScopeKey }
        val scheduleSnapshot = repository.timetableRepository.getDirectScheduleDataSnapshot()
        val exams = repository.examRepository.getExamSchedulesSnapshot()
        val currentEvents = buildCurrentWindowEvents(now, scheduleSnapshot, exams)
        val currentEvent = currentEvents.firstOrNull { it.eventKey == existing.eventKey }

        if (currentEvent != null &&
            (currentEvent.type != existing.eventType || currentEvent.revision != existing.eventRevision)
        ) {
            return SnoozeOutcome.EventChanged
        }

        val effectivePolicy = if (currentEvent != null) {
            ReminderPolicyEngine.resolveEffectivePolicy(currentEvent, globalConfig, overrides)
        } else {
            ReminderPolicyEngine.resolveEffectivePolicy(
                event = ReminderEvent(
                    eventKey = existing.eventKey,
                    type = existing.eventType,
                    displayTitle = existing.eventKey,
                    startAt = Instant.ofEpochMilli(existing.eventStartAtEpochMs),
                    endAt = null,
                    locationText = null,
                    buildingId = null,
                    revision = existing.eventRevision
                ),
                globalConfig = globalConfig,
                overridesByScope = overrides
            )
        }

        val block = ReminderPermissions.inspect(appContext).blockedReason(existing.eventType)
        val candidateTime = ReminderPolicyEngine.resolveRequestedTime(
            choice = choice,
            now = now,
            eventStartAt = currentEvent?.startAt ?: Instant.ofEpochMilli(existing.eventStartAtEpochMs)
        )

        val rejectReason = ReminderPolicyEngine.validateSnooze(
            task = existing,
            currentEvent = currentEvent,
            policy = effectivePolicy,
            candidateTime = candidateTime,
            now = now,
            notificationsAllowed = block == null
        )
        if (rejectReason != null) {
            if (block != null) {
                repository.campusServicesRepository.appendReminderDiagnosticLog("无法设置稍后提醒，${block.message}")
            }
            return SnoozeOutcome.Rejected(rejectReason)
        }

        val candidateMs = candidateTime.toEpochMilli()
        val updatedRows = reminderDao.compareAndSnooze(
            taskId = existing.id,
            expectedGeneration = existing.generation,
            expectedEventRevision = existing.eventRevision,
            newTriggerMs = candidateMs,
            nowMs = nowMs
        )
        if (updatedRows == 0) {
            return SnoozeOutcome.ConcurrentlyHandled
        }

        // 撤销旧代闹钟并收起当前通知
        alarmScheduler.cancel(existing.id, existing.generation)
        ReminderNotificationFactory.cancelNotificationForTask(appContext, existing.id)

        val updatedTask = reminderDao.getById(existing.id)?.toDomain()
            ?: return SnoozeOutcome.InternalError

        return when (val scheduleOutcome = alarmScheduler.schedule(updatedTask, preferExact = globalConfig.preciseReminderPreferred)) {
            is ScheduleOutcome.Scheduled -> {
                reminderDao.markScheduleResultIfGenerationMatches(
                    taskId = updatedTask.id,
                    expectedGeneration = updatedTask.generation,
                    schedulerState = scheduleOutcome.schedulerState.name,
                    scheduleMode = scheduleOutcome.mode.name,
                    errorCode = scheduleOutcome.fallbackNote,
                    nowMs = nowMs
                )
                val formattedTime = candidateTime.atZone(HAUT_ZONE_ID).toLocalTime().toString()
                repository.campusServicesRepository.appendReminderDiagnosticLog(
                    message = "稍后提醒已设定：${currentEvent?.displayTitle ?: existing.eventKey} -> $formattedTime (已延后 ${updatedTask.snoozeCount}/${updatedTask.maxSnoozes} 次)"
                )
                SnoozeOutcome.Accepted(
                    triggerAt = candidateTime,
                    exact = scheduleOutcome.mode == ReminderAccuracyMode.EXACT,
                    snoozeCount = updatedTask.snoozeCount,
                    remainingSnoozes = (updatedTask.maxSnoozes - updatedTask.snoozeCount).coerceAtLeast(0)
                )
            }
            is ScheduleOutcome.Failed -> {
                reminderDao.markScheduleResultIfGenerationMatches(
                    taskId = updatedTask.id,
                    expectedGeneration = updatedTask.generation,
                    schedulerState = ReminderSchedulerState.ERROR.name,
                    scheduleMode = ReminderAccuracyMode.NONE.name,
                    errorCode = scheduleOutcome.errorCode,
                    nowMs = nowMs
                )
                ReminderReconcileWorker.enqueueImmediate(
                    context = appContext,
                    accountScope = accountScope,
                    reason = "SNOOZE_SCHEDULE_REPAIR"
                )
                SnoozeOutcome.AcceptedPendingRepair(
                    triggerAt = candidateTime,
                    reason = scheduleOutcome.errorCode
                )
            }
        }
    }

    /**
     * 从 App 内（如「今天」页课程卡片）直接为某节课/某场考试设置「稍后提醒」：
     * 若数据库中尚无活跃任务（例如用户在首次提醒触发前或首次提醒被跳过后主动点按），自动创建或激活任务并执行延后。
     */
    suspend fun snoozeEventFromUi(
        event: ReminderEvent,
        kind: ReminderKind = defaultSnoozeKind(event.type),
        choice: SnoozeChoice,
        now: Instant = Instant.now()
    ): SnoozeOutcome {
        val globalConfig = repository.campusServicesRepository.getReminderConfigSnapshot()
        val overrides = repository.campusServicesRepository.getReminderEventOverridesSnapshot().associateBy { it.eventScopeKey }
        val policy = ReminderPolicyEngine.resolveEffectivePolicy(event, globalConfig.copy(enabled = true), overrides)
        val reminderDao = repository.campusServicesRepository.reminderDao()
        val existing = reminderDao.getByTaskKey("${event.eventKey}|${kind.code}")?.toDomain()
        val task = prepareSnoozeTask(existing, event, kind, policy, now)

        // 先验证渠道和延后时间，避免被拒绝的请求开启总开关或覆盖原有终态。
        val block = ReminderPermissions.inspect(appContext).blockedReason(event.type)
        val rejection = ReminderPolicyEngine.validateSnooze(
            task = task,
            currentEvent = event,
            policy = policy,
            candidateTime = ReminderPolicyEngine.resolveRequestedTime(choice = choice, now = now, eventStartAt = event.startAt),
            now = now,
            notificationsAllowed = block == null
        )
        if (rejection != null) {
            if (block != null) {
                repository.campusServicesRepository.appendReminderDiagnosticLog("无法设置稍后提醒，${block.message}")
            }
            return SnoozeOutcome.Rejected(rejection)
        }

        if (!globalConfig.enabled) {
            repository.campusServicesRepository.updateReminderGlobalConfig { it.copy(enabled = true) }
        }
        if (task.generation != existing?.generation) {
            reminderDao.upsertTask(task.toEntity())
        }
        return snoozeTask(task.id, task.generation, choice, now)
    }

    /** 为 UI 弹层评估指定事件的全部「稍后提醒」候选项状态。 */
    suspend fun evaluateSnoozeOptionsForEvent(
        event: ReminderEvent,
        kind: ReminderKind = defaultSnoozeKind(event.type),
        now: Instant = Instant.now()
    ): List<SnoozeOptionEvaluation> {
        val globalConfig = repository.campusServicesRepository.getReminderConfigSnapshot().copy(enabled = true)
        val overrides = repository.campusServicesRepository.getReminderEventOverridesSnapshot().associateBy { it.eventScopeKey }
        val policy = ReminderPolicyEngine.resolveEffectivePolicy(event, globalConfig, overrides)
        val reminderDao = repository.campusServicesRepository.reminderDao()
        val existing = reminderDao.getByTaskKey("${event.eventKey}|${kind.code}")?.toDomain()
        return ReminderPolicyEngine.evaluateSnoozeOptions(
            task = prepareSnoozeTask(existing, event, kind, policy, now),
            currentEvent = event,
            policy = policy,
            now = now,
            notificationsAllowed = ReminderPermissions.inspect(appContext).canPostNotifications(event.type)
        )
    }

    private fun defaultSnoozeKind(type: ReminderEventType) = when (type) {
        ReminderEventType.CLASS -> ReminderKind.CLASS_BEFORE
        ReminderEventType.EXAM -> ReminderKind.EXAM_HOUR_BEFORE
    }

    private fun prepareSnoozeTask(
        existing: ReminderTaskDomain?,
        event: ReminderEvent,
        kind: ReminderKind,
        policy: EffectiveReminderPolicy,
        now: Instant
    ): ReminderTaskDomain {
        if (existing != null && existing.eventType == event.type && existing.eventRevision == event.revision &&
            existing.status !in setOf(
                ReminderTaskStatus.CANCELLED,
                ReminderTaskStatus.DONE,
                ReminderTaskStatus.EXPIRED,
                ReminderTaskStatus.SUPPRESSED
            )
        ) return existing

        val nowMs = now.toEpochMilli()
        return ReminderTaskDomain(
            id = existing?.id ?: UUID.randomUUID().toString(),
            taskKey = "${event.eventKey}|${kind.code}",
            eventKey = event.eventKey,
            eventType = event.type,
            reminderKind = kind,
            eventRevision = event.revision,
            policyRevision = policy.revision,
            eventStartAtEpochMs = event.startAt.toEpochMilli(),
            originalScheduledAtEpochMs = nowMs,
            scheduledAtEpochMs = nowMs,
            status = ReminderTaskStatus.FIRED,
            schedulerState = ReminderSchedulerState.NONE,
            generation = (existing?.generation ?: 0) + 1,
            snoozeCount = 0,
            maxSnoozes = policy.maxSnoozes,
            createdAtEpochMs = existing?.createdAtEpochMs ?: nowMs,
            updatedAtEpochMs = nowMs
        )
    }

    suspend fun dismissTask(
        taskId: String,
        expectedGeneration: Int?,
        now: Instant = Instant.now()
    ) {
        val nowMs = now.toEpochMilli()
        val reminderDao = repository.campusServicesRepository.reminderDao()
        val existing = reminderDao.getById(taskId)?.toDomain() ?: return
        if (expectedGeneration != null && existing.generation != expectedGeneration) return
        if (existing.status == ReminderTaskStatus.FIRED) {
            reminderDao.markTerminal(
                taskId = taskId,
                terminalStatus = ReminderTaskStatus.DONE.name,
                reason = "USER_DISMISSED_NOTIFICATION",
                nowMs = nowMs
            )
        }
    }

    suspend fun triggerTestReminder(): Boolean {
        val config = repository.campusServicesRepository.getReminderConfigSnapshot()
        val ok = ReminderNotificationFactory.postTestNotification(
            context = appContext,
            accountScope = accountScope,
            lockscreenPrivate = config.lockscreenPrivate
        )
        val livePosted = ok && runCatching {
            val now = Instant.now()
            val scheduleSnapshot = repository.timetableRepository.getDirectScheduleDataSnapshot()
            val exams = repository.examRepository.getExamSchedulesSnapshot()
            val events = buildCurrentWindowEvents(now, scheduleSnapshot, exams)
                .filter { it.type == ReminderEventType.CLASS && !it.isCancelled }
                .sortedBy { it.startAt }
            val liveCandidate = events.firstOrNull { event ->
                val endAt = event.endAt ?: event.startAt.plus(Duration.ofMinutes(95))
                now.isBefore(endAt)
            } ?: ReminderEvent(
                eventKey = "demo_live_course",
                courseId = "demo_live_course",
                type = ReminderEventType.CLASS,
                displayTitle = "算法设计与分析（实况预览）",
                startAt = now.plus(Duration.ofMinutes(18)),
                endAt = now.plus(Duration.ofMinutes(113)),
                locationText = "莲花街校区 1号教学楼1104",
                buildingId = "b_t1",
                seatNumber = null,
                isCancelled = false,
                revision = "v1"
            )
            ReminderNotificationFactory.postOrUpdateLiveCourseNotification(
                context = appContext,
                accountScope = accountScope,
                event = liveCandidate,
                nextEventTitleAndRoom = "计算机网络 · 32号楼32302",
                lockscreenPrivate = config.lockscreenPrivate,
                now = now
            )
        }.getOrDefault(false)
        val result = if (ok) {
            "课程测试提醒已提交系统"
        } else {
            val block = ReminderPermissions.inspect(appContext).blockedReason(ReminderEventType.CLASS)
            block?.let { "课程测试提醒被禁止，${it.message}" } ?: "课程测试提醒提交系统失败"
        }
        val liveResult = if (livePosted) "课程实况已提交系统" else "课程实况未提交系统"
        repository.campusServicesRepository.appendReminderDiagnosticLog("$result · $liveResult")
        return ok
    }

    /**
     * 同步刷新「课程实时实况通知」。
     *
     * 每次唤醒都重新读取调用方传入的最新课程快照；extras 中的 eventKey/revision/frequency 仅用于
     * 识别并丢弃过期节拍，绝不作为课程内容信任来源。进度快照只有在下一次节拍注册成功后才传给通知，
     * 调度失败时通知只保留系统 Chronometer 倒计时。
     */
    private fun syncLiveCourseNotification(
        now: Instant,
        currentEvents: List<ReminderEvent>,
        globalConfig: cn.edu.haut.campus.core.model.ReminderGlobalConfig,
        expectedEventKey: String? = null,
        expectedEventRevision: String? = null,
        expectedPolicyRevision: String? = null
    ) {
        if (!globalConfig.enabled) {
            cancelLiveCourseAlarmsAndNotification()
            return
        }
        val leadWindowMinutes = maxOf(45L, globalConfig.classLeadMinutes.toLong())
        val leadWindow = Duration.ofMinutes(leadWindowMinutes)
        val activeOrUpcoming = currentEvents
            .filter { it.type == ReminderEventType.CLASS && !it.isCancelled }
            .sortedBy { it.startAt }
            .mapNotNull { event ->
                val endAt = event.endAt ?: event.startAt.plus(Duration.ofMinutes(95))
                LiveProgressModel.compute(
                    now = now,
                    startAt = event.startAt,
                    endAt = endAt,
                    leadWindow = leadWindow
                )?.let { progress -> event to progress }
            }
            .firstOrNull()

        if (activeOrUpcoming == null) {
            cancelLiveCourseAlarmsAndNotification()
            return
        }

        val (event, progressSnapshot) = activeOrUpcoming
        if (expectedEventKey != null) {
            val frequencyMatches = if (expectedPolicyRevision?.startsWith("live-progress-frequency-") == true) {
                expectedPolicyRevision == LiveCourseTicker.policyRevisionFor(globalConfig.liveProgressRefreshMinutes)
            } else {
                true
            }
            val bindingMatches = event.eventKey == expectedEventKey &&
                (expectedEventRevision == null || event.revision == expectedEventRevision) &&
                frequencyMatches
            if (!bindingMatches) {
                // 旧 revision 或旧频率的闹钟已经触发但不得续链；新 reconciliation 会以最新令牌重建节拍。
                return
            }
        }

        val nextCourse = currentEvents
            .filter { it.type == ReminderEventType.CLASS && !it.isCancelled && it.startAt.isAfter(event.startAt) }
            .minByOrNull { it.startAt }
            ?.let { nxt ->
                val t = nxt.startAt.atZone(HAUT_ZONE_ID).toLocalTime()
                val rm = nxt.locationText?.takeIf { it.isNotBlank() } ?: "教室待定"
                nxt.displayTitle + " (" + "%02d:%02d".format(t.hour, t.minute) + " · " + rm + ")"
            }

        // stable synthetic id 使 revision/frequency 变化后的重建天然覆盖旧 PendingIntent；
        // 每次同步仍显式取消一次，保证关闭、结束、切身份和频率变化路径没有第二条链。
        liveCourseTicker.cancel()
        val tickOutcome = liveCourseTicker.scheduleNext(
            event = event,
            now = now,
            requestedFrequencyMinutes = globalConfig.liveProgressRefreshMinutes
        )
        val progressForNotification = if (tickOutcome is ScheduleOutcome.Scheduled) {
            progressSnapshot
        } else {
            null
        }
        val posted = ReminderNotificationFactory.postOrUpdateLiveCourseNotification(
            context = appContext,
            accountScope = accountScope,
            event = event,
            nextEventTitleAndRoom = nextCourse,
            lockscreenPrivate = globalConfig.lockscreenPrivate,
            now = now,
            progressSnapshot = progressForNotification
        )
        if (!posted) {
            liveCourseTicker.cancel()
        }

        val endInstant = event.endAt ?: event.startAt.plus(Duration.ofMinutes(95))
        val nextBoundaryInstant = if (now.isBefore(event.startAt)) {
            event.startAt
        } else {
            endInstant
        }
        if (nextBoundaryInstant.isAfter(now)) {
            val boundaryTask = ReminderTaskDomain(
                id = LIVE_COURSE_BOUNDARY_TASK_ID,
                taskKey = LIVE_COURSE_BOUNDARY_TASK_ID,
                eventKey = event.eventKey,
                eventType = event.type,
                reminderKind = ReminderKind.CLASS_BEFORE,
                eventRevision = event.revision,
                policyRevision = "live-course-boundary-v1",
                eventStartAtEpochMs = event.startAt.toEpochMilli(),
                originalScheduledAtEpochMs = nextBoundaryInstant.toEpochMilli(),
                scheduledAtEpochMs = nextBoundaryInstant.toEpochMilli(),
                status = ReminderTaskStatus.PENDING,
                schedulerState = ReminderSchedulerState.NONE,
                generation = 1,
                snoozeCount = 0,
                maxSnoozes = 0,
                createdAtEpochMs = now.toEpochMilli(),
                updatedAtEpochMs = now.toEpochMilli()
            )
            alarmScheduler.schedule(boundaryTask, preferExact = globalConfig.preciseReminderPreferred)
        }
    }

    private fun cancelLiveCourseAlarmsAndNotification() {
        cancelLiveCourseAlarms()
        ReminderNotificationFactory.cancelLiveCourseNotification(appContext)
    }

    private fun cancelLiveCourseAlarms() {
        alarmScheduler.cancel(LIVE_COURSE_BOUNDARY_TASK_ID, 1)
        liveCourseTicker.cancel()
    }

    /** 用户从通知动作关闭当前实况卡片：同时停止边界与进度节拍链。 */
    fun dismissLiveCourseNotification() {
        cancelLiveCourseAlarmsAndNotification()
    }

    /**
     * 离下课 1 小时自动推荐就近食堂与餐品：
     * - 若当前已进入某连续课段下课前 60 分钟窗口（[recommendTriggerInstant, endInstant)），且该课段尚未提醒，自动弹出食堂推荐通知；
     * - 同时为下一个尚未到达的 `recommendTriggerInstant` 注册闹钟唤醒。
     */
    private suspend fun syncMealRecommendationNotification(
        now: Instant,
        currentEvents: List<ReminderEvent>,
        buildings: List<cn.edu.haut.campus.core.model.Building>,
        globalConfig: cn.edu.haut.campus.core.model.ReminderGlobalConfig
    ) {
        val mealEnabled = repository.campusServicesRepository.isMealRecommendEnabledSnapshot()
        if (!mealEnabled) {
            alarmScheduler.cancel(MEAL_RECOMMEND_BOUNDARY_TASK_ID, 1)
            return
        }

        val blocks = CampusDiningRecommender.resolveClassBlocksFromReminderEvents(
            events = currentEvents,
            buildings = buildings
        )
        val lastNotifiedKey = repository.campusServicesRepository.getLastMealRecommendBlockKeySnapshot()

        val dueBlock = blocks.firstOrNull { blk ->
            !now.isBefore(blk.recommendTriggerInstant) &&
                now.isBefore(blk.endInstant) &&
                blk.blockKey != lastNotifiedKey
        }
        if (dueBlock != null) {
            val userReviews = repository.campusServicesRepository.getCanteenDishReviewsSnapshot()
            val rec = CampusDiningRecommender.buildRecommendationForBlock(
                block = dueBlock,
                now = now,
                buildings = buildings,
                userReviews = userReviews
            )
            val posted = ReminderNotificationFactory.postMealRecommendationNotification(
                context = appContext,
                accountScope = accountScope,
                title = rec.notificationTitle,
                body = rec.notificationBody,
                canteenBuildingId = rec.primaryCandidate.profile.buildingId,
                canteenName = rec.primaryCandidate.profile.name
            )
            if (posted) {
                repository.campusServicesRepository.markMealRecommendNotified(dueBlock.blockKey)
            }
        }

        val nextTriggerBlock = blocks
            .filter { it.recommendTriggerInstant.isAfter(now) && it.blockKey != lastNotifiedKey }
            .minByOrNull { it.recommendTriggerInstant }
        if (nextTriggerBlock != null) {
            val mealTask = ReminderTaskDomain(
                id = MEAL_RECOMMEND_BOUNDARY_TASK_ID,
                taskKey = MEAL_RECOMMEND_BOUNDARY_TASK_ID,
                eventKey = nextTriggerBlock.blockKey,
                eventType = ReminderEventType.CLASS,
                reminderKind = ReminderKind.CLASS_BEFORE,
                eventRevision = "v1",
                policyRevision = "v1",
                eventStartAtEpochMs = nextTriggerBlock.startInstant.toEpochMilli(),
                originalScheduledAtEpochMs = nextTriggerBlock.recommendTriggerInstant.toEpochMilli(),
                scheduledAtEpochMs = nextTriggerBlock.recommendTriggerInstant.toEpochMilli(),
                status = ReminderTaskStatus.PENDING,
                schedulerState = ReminderSchedulerState.NONE,
                generation = 1,
                snoozeCount = 0,
                maxSnoozes = 0,
                createdAtEpochMs = now.toEpochMilli(),
                updatedAtEpochMs = now.toEpochMilli()
            )
            alarmScheduler.schedule(mealTask, preferExact = globalConfig.preciseReminderPreferred)
        } else {
            alarmScheduler.cancel(MEAL_RECOMMEND_BOUNDARY_TASK_ID, 1)
        }
    }

    suspend fun triggerTestMealRecommendation(shuffleOffset: Int = 0): Boolean {
        val now = Instant.now()
        val scheduleSnapshot = repository.timetableRepository.getDirectScheduleDataSnapshot()
        val exams = repository.examRepository.getExamSchedulesSnapshot()
        val currentEvents = buildCurrentWindowEvents(now, scheduleSnapshot, exams)
        val blocks = CampusDiningRecommender.resolveClassBlocksFromReminderEvents(
            events = currentEvents,
            buildings = scheduleSnapshot.buildings
        )
        val targetBlock = blocks.firstOrNull { now.isBefore(it.endInstant) }
        val userReviews = repository.campusServicesRepository.getCanteenDishReviewsSnapshot()
        val rec = if (targetBlock != null) {
            CampusDiningRecommender.buildRecommendationForBlock(
                block = targetBlock,
                now = now,
                buildings = scheduleSnapshot.buildings,
                shuffleOffset = shuffleOffset,
                userReviews = userReviews
            )
        } else {
            CampusDiningRecommender.buildRecommendation(
                date = now.atZone(HAUT_ZONE_ID).toLocalDate(),
                now = now,
                occurrences = emptyList(),
                buildings = scheduleSnapshot.buildings,
                shuffleOffset = shuffleOffset,
                userReviews = userReviews
            )
        }
        return ReminderNotificationFactory.postMealRecommendationNotification(
            context = appContext,
            accountScope = accountScope,
            title = rec.notificationTitle,
            body = rec.notificationBody,
            canteenBuildingId = rec.primaryCandidate.profile.buildingId,
            canteenName = rec.primaryCandidate.profile.name
        )
    }

    suspend fun cancelAllActiveAlarmsAndNotifications() {
        val reminderDao = repository.campusServicesRepository.reminderDao()
        requireActive()
        val activeTasks = reminderDao.getAllActiveTasksSnapshot()
        for (task in activeTasks) alarmScheduler.cancelForWipe(task.id, task.generation)
        alarmScheduler.cancelForWipe(LIVE_COURSE_BOUNDARY_TASK_ID, 1)
        alarmScheduler.cancelForWipe(LiveCourseTicker.TASK_ID, LiveCourseTicker.GENERATION)
        alarmScheduler.cancelForWipe(MEAL_RECOMMEND_BOUNDARY_TASK_ID, 1)
        ReminderNotificationFactory.cancelProfileNotifications(appContext, activeTasks.map { it.id })
        reminderDao.cancelAllActiveTasks(
            reason = "WIPED_OR_CANCELLED_ALL",
            nowMs = System.currentTimeMillis()
        )
    }

    suspend fun deactivate() {
        active = false
        repository.onScheduleOrPolicyChangedListener = null
        repository.profileDataWiper.onBeforeWipePersonalDataHook = null
        coordinatorScope.cancel()
        ReminderReconcileWorker.cancelPeriodicAndImmediate(appContext, accountScope)
        reconcileMutex.withLock {
            val tasks = repository.campusServicesRepository.reminderDao().getAllActiveTasksSnapshot()
            tasks.forEach { task -> alarmScheduler.cancel(task.id, task.generation) }
            cancelLiveCourseAlarms()
            alarmScheduler.cancel(MEAL_RECOMMEND_BOUNDARY_TASK_ID, 1)
            ReminderNotificationFactory.cancelProfileNotifications(appContext, tasks.map { it.id })
        }
    }

    companion object {
        const val LIVE_COURSE_BOUNDARY_TASK_ID = "__live_course_boundary__"
        const val MEAL_RECOMMEND_BOUNDARY_TASK_ID = "__meal_recommend_boundary__"
        @Volatile private var INSTANCE: ReminderCoordinator? = null

        fun bind(context: Context, session: ActiveSession): ReminderCoordinator = synchronized(this) {
            val scope = AccountBackgroundScope.from(session)
            val scheduler = AndroidAlarmScheduler(context.applicationContext, scope) { session.repository.isSessionActive }
            ReminderCoordinator(context.applicationContext, session.repository, scheduler, scope).also { INSTANCE = it }
        }

        suspend fun deactivateCurrent() {
            val old = synchronized(this) { INSTANCE.also { INSTANCE = null } }
            old?.deactivate()
        }

        fun getInstance(context: Context): ReminderCoordinator {
            val session = AccountSessionCoordinator.getInstance(context).currentSnapshot()
                ?: error("账号正在初始化或切换，请稍后重试")
            return INSTANCE?.takeIf { it.active && it.accountScope.matches(session) }
                ?: error("提醒尚未绑定当前账号")
        }
    }
}

private object ReminderWindow {
    fun project(
        now: Instant,
        scheduleSnapshot: DirectScheduleData,
        exams: List<ExamScheduleItem>
    ): List<ReminderEvent> {
        val baseEvents = ReminderPlanner.buildWindowEvents(
            now = now,
            horizonDays = ReminderPlanner.DEFAULT_PLANNING_HORIZON_DAYS,
            term = scheduleSnapshot.term,
            courses = scheduleSnapshot.courses,
            rules = scheduleSnapshot.rules,
            periodTimes = scheduleSnapshot.periodTimes,
            calendarOverrides = scheduleSnapshot.calendarOverrides,
            occurrenceOverrides = scheduleSnapshot.occurrenceOverrides,
            buildings = scheduleSnapshot.buildings,
            exams = emptyList()
        )
        val startDate = now.atZone(HAUT_ZONE_ID).toLocalDate()
        val maxExamDate = startDate.plusDays(ReminderPlanner.DEFAULT_PLANNING_HORIZON_DAYS + 2L)
        val examEvents = exams.mapNotNull { exam ->
            val examDate = exam.examDate ?: return@mapNotNull null
            if (examDate.isBefore(startDate) || examDate.isAfter(maxExamDate)) {
                return@mapNotNull null
            }
            val resolvedBuildingId = ClassroomBuildingResolver.resolve(
                rawRoom = exam.rawRoom,
                buildings = scheduleSnapshot.buildings,
                aliases = emptyList()
            ).building?.id
            ReminderPlanner.projectExamToEvent(exam, resolvedBuildingId)
        }
        return baseEvents + examEvents
    }
}
