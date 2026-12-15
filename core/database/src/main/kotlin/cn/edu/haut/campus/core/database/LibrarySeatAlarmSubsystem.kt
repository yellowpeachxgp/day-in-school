package cn.edu.haut.campus.core.database

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import cn.edu.haut.campus.core.campusservices.DualEngineReservationPlanner
import cn.edu.haut.campus.core.campusservices.LibraryBookingStageGateDecision
import cn.edu.haut.campus.core.campusservices.TripleScheduleStage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

data class LocalSeatPermissionSnapshot(
    val exactAlarmAllowed: Boolean,
    val ignoringBatteryOptimizations: Boolean,
    val notificationGranted: Boolean
) {
    val allReady: Boolean
        get() = exactAlarmAllowed && ignoringBatteryOptimizations && notificationGranted

    val missingCount: Int
        get() = listOf(!exactAlarmAllowed, !ignoringBatteryOptimizations, !notificationGranted).count { it }
}

object LibrarySeatAlarmSubsystem {
    const val ACTION_EXECUTE_STAGE = "cn.edu.haut.campus.action.LIBRARY_SEAT_ALARM_STAGE"
    const val EXTRA_PLAN_ID = "extra_plan_id"
    const val EXTRA_STAGE = "extra_stage"
    const val EXTRA_AREA_NAME = "extra_area_name"
    const val EXTRA_SEAT_LABEL = "extra_seat_label"
    const val EXTRA_EXECUTION_MODE = "extra_execution_mode"
    const val EXTRA_PROFILE_ID = "extra_profile_id"
    const val EXTRA_SESSION_GENERATION = "extra_session_generation"
    const val EXTRA_PLAN_GENERATION = "extra_plan_generation"
    const val EXTRA_FIRE_AT_EPOCH_MILLIS = "extra_fire_at_epoch_millis"

    private const val CHANNEL_ID = "library_seat_booking_channel"
    private const val CHANNEL_NAME = "图书馆抢座准点唤醒与结果通知"

    fun inspectPermissions(context: Context): LocalSeatPermissionSnapshot {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        val exactAllowed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager?.canScheduleExactAlarms() == true
        } else {
            true
        }

        val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val ignoringBattery = powerManager?.isIgnoringBatteryOptimizations(appContext.packageName) == true

        val runtimeNotifGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        val notifEnabled = NotificationManagerCompat.from(appContext).areNotificationsEnabled()

        return LocalSeatPermissionSnapshot(
            exactAlarmAllowed = exactAllowed,
            ignoringBatteryOptimizations = ignoringBattery,
            notificationGranted = runtimeNotifGranted && notifEnabled
        )
    }

    fun buildExactAlarmSettingsIntent(context: Context): Intent {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:${context.packageName}")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }
    }

    fun buildIgnoreBatteryOptimizationsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:${context.packageName}")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildBatteryOptimizationListIntent(): Intent {
        return Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun buildNotificationSettingsIntent(context: Context): Intent {
        return Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun ensureNotificationChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                CHANNEL_NAME,
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "用于图书馆预约准点唤醒、T-30m 会话预检与选座结果实时通知"
                enableVibration(true)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun schedulePlanAlarms(
        context: Context,
        plan: LibraryBookingPlanEntity,
        profileId: String,
        sessionGeneration: Long,
        nowEpochMillis: Long = System.currentTimeMillis()
    ) = schedulePlanAlarms(context, plan, profileId, sessionGeneration, nowEpochMillis, strict = false)

    /** 备份恢复需要收到系统注册结果，任一阶段失败就保留本机刷新待办。 */
    internal fun schedulePlanAlarms(
        context: Context,
        plan: LibraryBookingPlanEntity,
        profileId: String,
        sessionGeneration: Long,
        nowEpochMillis: Long,
        strict: Boolean
    ) {
        val appContext = context.applicationContext
        // 云端托管计划的定时派发权威在服务端：公共入口对 CLOUD_HOSTED 一律仅撤销本机旧 pending
        // intent（含旧版本曾排好的 FIRE+9s、PRECHECK、FINAL_CHECK）后立即返回，绝不本地重排或续期。
        if (plan.executionMode.equals("CLOUD_HOSTED", ignoreCase = true)) {
            cancelPlanAlarms(appContext, plan.id, knownGeneration = plan.generation, strict = strict)
            return
        }
        if (!plan.isAwaitingBookingStage() ||
            profileId.isBlank() ||
            sessionGeneration <= 0L
        ) {
            cancelPlanAlarms(appContext, plan.id, knownGeneration = plan.generation, strict = strict)
            return
        }
        ensureNotificationChannel(appContext)
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        if (alarmManager == null) {
            check(!strict) { "预约闹钟服务不可用" }
            return
        }
        val pendingReminder = plan.isBookingReminderPending()
        val fireGate = LibraryBookingTripleScheduleStrictSeam.evaluate(
            plan = plan,
            stage = TripleScheduleStage.FIRE,
            atEpochMillis = nowEpochMillis
        )
        if (fireGate == null || fireGate.decision in setOf(
                LibraryBookingStageGateDecision.TARGET_OUTSIDE_SCHOOL_WINDOW,
                LibraryBookingStageGateDecision.CLOUD_HOSTED_NOT_LOCAL
            ) || (!pendingReminder && fireGate.decision == LibraryBookingStageGateDecision.FIRE_WINDOW_CLOSED)
        ) {
            cancelPlanAlarms(appContext, plan.id, knownGeneration = plan.generation, strict = strict)
            return
        }
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        var registrationFailure: RuntimeException? = null
        for (stage in TripleScheduleStage.entries) {
            val gate = LibraryBookingTripleScheduleStrictSeam.evaluate(
                plan = plan,
                stage = stage,
                atEpochMillis = nowEpochMillis
            ) ?: continue
            val scheduleStage = if (pendingReminder) {
                stage == TripleScheduleStage.FIRE
            } else {
                !plan.hasCompletedBookingCheck(stage) && gate.decision in setOf(
                    LibraryBookingStageGateDecision.DUE, LibraryBookingStageGateDecision.NOT_DUE
                )
            }
            if (!scheduleStage) {
                cancelPendingAlarmIfPresent(appContext, alarmManager, plan.id, stage, plan.generation, strict)
                continue
            }
            // 已先占的提醒可以补投。尚未开始的阶段按原窗口排定，避免错过截止毫秒。
            val effectiveTriggerMs = if (pendingReminder) nowEpochMillis + 60_000L
                else maxOf(nowEpochMillis, gate.window.opensAtEpochMillis)
            val pendingIntent = buildStagePendingIntent(
                context = appContext,
                planId = plan.id,
                stage = stage.wireName,
                areaName = plan.preferredAreaName,
                seatLabel = plan.preferredSeatLabel,
                executionMode = plan.executionMode,
                profileId = profileId,
                sessionGeneration = sessionGeneration,
                planGeneration = plan.generation,
                fireAtEpochMillis = plan.fireAtEpochMillis
            )
            try {
                if (canExact) {
                    if (stage == TripleScheduleStage.FIRE && !pendingReminder) {
                        val launchIntent = Intent(Intent.ACTION_MAIN).apply {
                            component = android.content.ComponentName(appContext.packageName, "cn.edu.haut.campus.MainActivity")
                            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        }
                        val showPending = PendingIntent.getActivity(
                            appContext,
                            requestCodeFor(plan.id, "SHOW", plan.generation),
                            launchIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                        alarmManager.setAlarmClock(
                            AlarmManager.AlarmClockInfo(effectiveTriggerMs, showPending),
                            pendingIntent
                        )
                    } else {
                        alarmManager.setExactAndAllowWhileIdle(
                            AlarmManager.RTC_WAKEUP,
                            effectiveTriggerMs,
                            pendingIntent
                        )
                    }
                } else {
                    alarmManager.setAndAllowWhileIdle(
                        AlarmManager.RTC_WAKEUP,
                        effectiveTriggerMs,
                        pendingIntent
                    )
                }
            } catch (failure: RuntimeException) {
                // 仍尝试其余阶段；重试时使用原计划、原世代的同一组系统闹钟。
                if (strict && registrationFailure == null) registrationFailure = failure
            }
        }
        registrationFailure?.let { throw it }
    }

    fun cancelPlanAlarms(context: Context, planId: String, knownGeneration: Int) {
        cancelPlanAlarms(context, planId, knownGeneration, strict = false)
    }

    internal fun cancelPlanAlarms(context: Context, planId: String, knownGeneration: Int, strict: Boolean) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        if (alarmManager == null) {
            check(!strict) { "预约闹钟服务不可用" }
            return
        }
        for (stage in TripleScheduleStage.entries) {
            cancelPendingAlarmIfPresent(appContext, alarmManager, planId, stage, generation = null, strict = strict)
            // 只撤销已知世代及遗留旧世代。续期后的新世代由持有新行的调用方负责。
            for (generation in 1..knownGeneration) {
                cancelPendingAlarmIfPresent(appContext, alarmManager, planId, stage, generation, strict)
            }
        }
    }

    private fun cancelPendingAlarmIfPresent(
        appContext: Context,
        alarmManager: AlarmManager,
        planId: String,
        stage: TripleScheduleStage,
        generation: Int?,
        strict: Boolean = false
    ) {
        val intent = Intent(appContext, LibrarySeatAlarmReceiver::class.java).apply {
            action = ACTION_EXECUTE_STAGE
        }
        val pending = PendingIntent.getBroadcast(
            appContext,
            requestCodeFor(planId, stage.wireName, generation),
            intent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pending != null) {
            if (strict) alarmManager.cancel(pending) else runCatching { alarmManager.cancel(pending) }
            pending.cancel()
        }
    }

    fun triggerTestWakeupNotification(context: Context): Boolean {
        val appContext = context.applicationContext
        ensureNotificationChannel(appContext)
        val snap = inspectPermissions(appContext)
        return postNotification(
            context = appContext,
            notificationId = 880100,
            title = "本地预约提醒唤醒测试",
            body = buildString {
                append("精准闹钟：")
                append(if (snap.exactAlarmAllowed) "已激活" else "待开启")
                append(" · 省电白名单：")
                append(if (snap.ignoringBatteryOptimizations) "已加入" else "待加入")
                append("。到点提醒您前往学校官方入口手动选座。")
            }
        )
    }

    private fun reminderArchiveSuffix(plan: LibraryBookingPlanEntity): String =
        "_d_${plan.targetLocalDate.replace("-", "")}"

    internal fun reminderArchiveId(plan: LibraryBookingPlanEntity): String = plan.id + reminderArchiveSuffix(plan)

    private fun originalReminderPlanId(plan: LibraryBookingPlanEntity): String =
        if (plan.status == "REMINDER_SENT") plan.id.removeSuffix(reminderArchiveSuffix(plan)) else plan.id

    internal fun reminderNotificationTag(profileId: String, plan: LibraryBookingPlanEntity): String =
        reminderNotificationTag(profileId, originalReminderPlanId(plan), plan.generation)

    private fun reminderNotificationTag(profileId: String, planId: String, generation: Int) =
        "booking-reminder/$profileId/$planId/$generation"

    internal fun hasActiveFireReminder(context: Context, profileId: String, plan: LibraryBookingPlanEntity): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        val tag = reminderNotificationTag(profileId, plan)
        val id = requestCodeFor(originalReminderPlanId(plan), TripleScheduleStage.FIRE.wireName, plan.generation)
        return manager.activeNotifications.any { it.tag == tag && it.id == id }
    }

    internal fun cancelPlanNotifications(context: Context, profileId: String, plan: LibraryBookingPlanEntity) {
        cancelPlanNotifications(context, profileId, originalReminderPlanId(plan), plan.generation)
    }

    internal fun reminderCancellation(plan: LibraryBookingPlanEntity, keepNotification: Boolean) =
        BookingReminderCancellation(plan.id, originalReminderPlanId(plan).takeUnless { keepNotification }, plan.generation)

    internal fun cancelPlanNotifications(context: Context, profileId: String, planId: String, generation: Int) {
        val manager = NotificationManagerCompat.from(context)
        val tag = reminderNotificationTag(profileId, planId, generation)
        for (stage in TripleScheduleStage.entries) {
            manager.cancel(tag, requestCodeFor(planId, stage.wireName, generation))
        }
    }

    @SuppressLint("MissingPermission")
    internal fun postNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String,
        tag: String? = null
    ): Boolean {
        ensureNotificationChannel(context)
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled() ||
            manager.getNotificationChannel(CHANNEL_ID)?.importance == NotificationManager.IMPORTANCE_NONE
        ) return false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return false
        }
        val launchIntent = Intent(Intent.ACTION_MAIN).apply {
            component = android.content.ComponentName(context.packageName, "cn.edu.haut.campus.MainActivity")
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            notificationId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .apply {
                if (contentIntent != null) setContentIntent(contentIntent)
            }
            .build()

        return runCatching { manager.notify(tag, notificationId, notification) }.isSuccess
    }

    internal data class StrictStageAlarmCommand(
        val planId: String,
        val stage: TripleScheduleStage,
        val profileId: String,
        val sessionGeneration: Long,
        val planGeneration: Int,
        val fireAtEpochMillis: Long,
        val executionMode: String
    )

    internal fun decodeStrictStageAlarmCommand(intent: Intent?): StrictStageAlarmCommand? {
        if (intent?.action != ACTION_EXECUTE_STAGE) return null
        val planId = intent.getStringExtra(EXTRA_PLAN_ID).orEmpty()
        val stageRaw = intent.getStringExtra(EXTRA_STAGE).orEmpty()
        val stage = runCatching { TripleScheduleStage.valueOf(stageRaw) }.getOrNull() ?: return null
        val profileId = intent.getStringExtra(EXTRA_PROFILE_ID).orEmpty()
        val sessionGeneration = intent.getLongExtra(EXTRA_SESSION_GENERATION, -1L)
        val planGeneration = intent.getIntExtra(EXTRA_PLAN_GENERATION, -1)
        val fireAtEpochMillis = intent.getLongExtra(EXTRA_FIRE_AT_EPOCH_MILLIS, -1L)
        val executionMode = intent.getStringExtra(EXTRA_EXECUTION_MODE).orEmpty()
        if (planId.isBlank() || profileId.isBlank() || executionMode.isBlank()) return null
        if (sessionGeneration <= 0L || planGeneration <= 0 || fireAtEpochMillis <= 0L) return null
        return StrictStageAlarmCommand(
            planId = planId,
            stage = stage,
            profileId = profileId,
            sessionGeneration = sessionGeneration,
            planGeneration = planGeneration,
            fireAtEpochMillis = fireAtEpochMillis,
            executionMode = executionMode
        )
    }

    private fun buildStagePendingIntent(
        context: Context,
        planId: String,
        stage: String,
        areaName: String,
        seatLabel: String,
        executionMode: String,
        profileId: String,
        sessionGeneration: Long,
        planGeneration: Int,
        fireAtEpochMillis: Long
    ): PendingIntent {
        val intent = buildStageIntent(
            context = context,
            planId = planId,
            stage = stage,
            areaName = areaName,
            seatLabel = seatLabel,
            executionMode = executionMode,
            profileId = profileId,
            sessionGeneration = sessionGeneration,
            planGeneration = planGeneration,
            fireAtEpochMillis = fireAtEpochMillis
        )
        return PendingIntent.getBroadcast(
            context,
            requestCodeFor(planId, stage, planGeneration),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    internal fun buildStageIntent(
        context: Context,
        planId: String,
        stage: String,
        areaName: String,
        seatLabel: String,
        executionMode: String,
        profileId: String,
        sessionGeneration: Long,
        planGeneration: Int,
        fireAtEpochMillis: Long
    ): Intent = Intent(context, LibrarySeatAlarmReceiver::class.java).apply {
        action = ACTION_EXECUTE_STAGE
        putExtra(EXTRA_PLAN_ID, planId)
        putExtra(EXTRA_STAGE, stage)
        putExtra(EXTRA_AREA_NAME, areaName)
        putExtra(EXTRA_SEAT_LABEL, seatLabel)
        putExtra(EXTRA_EXECUTION_MODE, executionMode)
        putExtra(EXTRA_PROFILE_ID, profileId)
        putExtra(EXTRA_SESSION_GENERATION, sessionGeneration)
        putExtra(EXTRA_PLAN_GENERATION, planGeneration)
        putExtra(EXTRA_FIRE_AT_EPOCH_MILLIS, fireAtEpochMillis)
    }

    internal fun requestCodeFor(planId: String, stage: String, generation: Int?): Int {
        if (generation == null) {
            return ("$planId|$stage").hashCode() and 0x7FFFFFFF
        }
        val parsedStage = runCatching { TripleScheduleStage.valueOf(stage) }.getOrNull()
            ?: return ("$planId|$stage").hashCode() and 0x7FFFFFFF
        return DualEngineReservationPlanner.computeDeterministicRequestCode(planId, parsedStage, generation)
    }
}

internal data class StrictStageAlarmExecution(
    val before: LibraryBookingPlanEntity,
    val updated: LibraryBookingPlanEntity
)

/**
 * receiver 的可测试核心：先由调用方在账号会话锁内提供当前 ActiveSession，
 * 再由同一个执行引擎严格核对计划代次、FIRE 时刻和执行模式。
 * 任一证据不匹配都返回 null，表示闹钟只能唤醒、不得执行或通知。
 */
internal suspend fun executeStrictStageAlarm(
    command: LibrarySeatAlarmSubsystem.StrictStageAlarmCommand,
    clock: () -> Long = System::currentTimeMillis,
    withSession: suspend (
        String,
        Long,
        suspend (ActiveSession) -> StrictStageAlarmExecution?
    ) -> StrictStageAlarmExecution?
): StrictStageAlarmExecution? = withSession(command.profileId, command.sessionGeneration) { session ->
    session.repository.libraryBookingExecutionEngine.advanceScheduledBookingStage(command, clock)
}

class LibrarySeatAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val command = LibrarySeatAlarmSubsystem.decodeStrictStageAlarmCommand(intent) ?: return

        val appContext = context.applicationContext
        val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        val wakeLock = powerManager?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "dayinschool:seat_booking_wakelock"
        )?.apply {
            setReferenceCounted(false)
            runCatching { acquire(25_000L) }
        }

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                // withActiveSession 与账号切换共享同一把锁：profile/session generation 任一不匹配，
                // 或校验后账号已开始切换，旧闹钟都不能跨入新会话执行。
                val sessions = AccountSessionCoordinator.getInstance(appContext)
                // 系统在冷进程中派发闹钟时，应用启动中的异步初始化可能尚未完成。
                sessions.initialize()
                executeStrictStageAlarm(command) { profileId, generation, block ->
                    sessions.withActiveSession(profileId, generation, block)
                }
            } finally {
                runCatching {
                    if (wakeLock?.isHeld == true) wakeLock.release()
                }
                pendingResult.finish()
            }
        }
    }
}

class LibrarySeatRestoreReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (
            action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED
        ) {
            return
        }
        val appContext = context.applicationContext
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val sessions = AccountSessionCoordinator.getInstance(appContext)
                val active = sessions.initialize()
                sessions.withActiveSession(active.profileId, active.generation) {
                    it.repository.libraryBookingExecutionEngine.rescheduleActiveLocalBookingPlans()
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
