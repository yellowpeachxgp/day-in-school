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
        sessionGeneration: Long
    ) {
        val appContext = context.applicationContext
        // 云端托管计划的定时派发权威在服务端：公共入口对 CLOUD_HOSTED 一律仅撤销本机旧 pending
        // intent（含旧版本曾排好的 FIRE+9s、PRECHECK、FINAL_CHECK）后立即返回，绝不本地重排或续期。
        if (plan.executionMode.equals("CLOUD_HOSTED", ignoreCase = true)) {
            cancelPlanAlarms(appContext, plan.id, knownGeneration = plan.generation)
            return
        }
        if (plan.status !in setOf("ARMED", "PRECHECK_OK", "FINAL_CHECK_OK") ||
            profileId.isBlank() ||
            sessionGeneration <= 0L
        ) {
            cancelPlanAlarms(appContext, plan.id, knownGeneration = plan.generation)
            return
        }
        if (LibraryBookingTripleScheduleStrictSeam.factsOrNull(plan) == null) {
            cancelPlanAlarms(appContext, plan.id, knownGeneration = plan.generation)
            return
        }

        ensureNotificationChannel(appContext)
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val nowMs = System.currentTimeMillis()
        val fireGate = LibraryBookingTripleScheduleStrictSeam.evaluate(
            plan = plan,
            stage = TripleScheduleStage.FIRE,
            atEpochMillis = nowMs
        )
        if (fireGate == null || fireGate.decision in setOf(
                LibraryBookingStageGateDecision.TARGET_OUTSIDE_SCHOOL_WINDOW,
                LibraryBookingStageGateDecision.FIRE_WINDOW_CLOSED,
                LibraryBookingStageGateDecision.CLOUD_HOSTED_NOT_LOCAL
            )
        ) {
            cancelPlanAlarms(appContext, plan.id, knownGeneration = plan.generation)
            return
        }
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }

        val stages = listOf(
            TripleScheduleStage.PRECHECK to plan.precheckAtEpochMillis,
            TripleScheduleStage.FINAL_CHECK to plan.finalCheckAtEpochMillis,
            TripleScheduleStage.FIRE to plan.fireAtEpochMillis
        )

        for ((stage, persistedTriggerAtMs) in stages) {
            val gate = LibraryBookingTripleScheduleStrictSeam.evaluate(
                plan = plan,
                stage = stage,
                atEpochMillis = nowMs
            ) ?: continue
            if (gate.decision !in setOf(
                    LibraryBookingStageGateDecision.DUE,
                    LibraryBookingStageGateDecision.NOT_DUE
                )
            ) {
                continue
            }
            // 迟到但仍处于合法窗口内的闹钟立即补发；未到期的闹钟不得早于纯语义窗口 opensAt。
            val effectiveTriggerMs = if (gate.decision == LibraryBookingStageGateDecision.DUE) {
                nowMs + 1_500L
            } else {
                maxOf(persistedTriggerAtMs, gate.window.opensAtEpochMillis)
            }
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
            runCatching {
                if (canExact) {
                    if (stage == TripleScheduleStage.FIRE) {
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
            }
        }
    }

    fun cancelPlanAlarms(context: Context, planId: String, knownGeneration: Int? = null) {
        val appContext = context.applicationContext
        val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        for (stage in TripleScheduleStage.entries) {
            cancelPendingAlarmIfPresent(appContext, alarmManager, planId, stage, generation = null)
            // generation 化 requestCode 会让过期闹钟天然失效；这里按已知代次做最佳努力清理，
            // receiver 的严格 extras 校验保证来不及清理的旧闹钟也只唤醒、不执行写操作。
            val upperGeneration = knownGeneration?.plus(1) ?: 0
            for (generation in 1..upperGeneration) {
                cancelPendingAlarmIfPresent(appContext, alarmManager, planId, stage, generation)
            }
        }
    }

    private fun cancelPendingAlarmIfPresent(
        appContext: Context,
        alarmManager: AlarmManager,
        planId: String,
        stage: TripleScheduleStage,
        generation: Int?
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
            runCatching { alarmManager.cancel(pending) }
            pending.cancel()
        }
    }

    fun triggerTestWakeupNotification(context: Context): Boolean {
        val appContext = context.applicationContext
        ensureNotificationChannel(appContext)
        val snap = inspectPermissions(appContext)
        postNotification(
            context = appContext,
            notificationId = 880100,
            title = "本地自动抢座唤醒测试成功",
            body = buildString {
                append("精准闹钟：")
                append(if (snap.exactAlarmAllowed) "已激活" else "待开启")
                append(" · 省电白名单：")
                append(if (snap.ignoringBatteryOptimizations) "已加入" else "待加入")
                append("。到点将准时为您唤醒并执行选座。")
            }
        )
        return snap.notificationGranted
    }

    @SuppressLint("MissingPermission")
    internal fun postNotification(
        context: Context,
        notificationId: Int,
        title: String,
        body: String
    ) {
        ensureNotificationChannel(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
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
            .apply {
                if (contentIntent != null) setContentIntent(contentIntent)
            }
            .build()

        runCatching {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
        }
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
 * 再严格核对 plan generation / FIRE instant / executionMode，最后才进入 repository strict seam。
 * 任一证据不匹配都返回 null，表示闹钟只能唤醒、不得执行或通知。
 */
internal suspend fun executeStrictStageAlarm(
    command: LibrarySeatAlarmSubsystem.StrictStageAlarmCommand,
    nowEpochMillis: Long = System.currentTimeMillis(),
    withSession: suspend (
        String,
        Long,
        suspend (ActiveSession) -> StrictStageAlarmExecution?
    ) -> StrictStageAlarmExecution?
): StrictStageAlarmExecution? = withSession(command.profileId, command.sessionGeneration) { session ->
    val repo = session.repository
    val before = repo.peekLibraryBookingPlanForStrictAlarm(command.planId)
        ?: return@withSession null
    if (before.generation != command.planGeneration ||
        before.fireAtEpochMillis != command.fireAtEpochMillis ||
        before.executionMode != command.executionMode
    ) {
        return@withSession null
    }
    val updated = repo.advanceBookingPlanStage(
        planId = command.planId,
        stage = command.stage,
        nowEpochMillis = nowEpochMillis,
        expectedPlanGeneration = command.planGeneration,
        expectedFireAtEpochMillis = command.fireAtEpochMillis,
        expectedExecutionMode = command.executionMode
    ).getOrNull() ?: return@withSession null
    StrictStageAlarmExecution(before = before, updated = updated)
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
                val execution = executeStrictStageAlarm(command) { profileId, generation, block ->
                    AccountSessionCoordinator.getInstance(appContext).withActiveSession(
                        profileId = profileId,
                        generation = generation,
                        block = block
                    )
                } ?: return@launch

                val transitioned = execution.updated.stateVersion != execution.before.stateVersion ||
                    execution.updated.status != execution.before.status ||
                    execution.updated.precheckStatus != execution.before.precheckStatus ||
                    execution.updated.finalCheckStatus != execution.before.finalCheckStatus ||
                    execution.updated.fireStatus != execution.before.fireStatus
                val updated = execution.updated
                if (transitioned && updated.status != "CANCELLED" && updated.status != "EXPIRED") {
                    val areaName = updated.preferredAreaName
                    val seatLabel = updated.preferredSeatLabel
                    val (title, body) = when (command.stage) {
                        TripleScheduleStage.PRECHECK ->
                            "图书馆抢座 T-30m 预检完成" to (updated.lastDiagnosticMessage ?: "已验证登录态与选座会话")
                        TripleScheduleStage.FINAL_CHECK ->
                            "图书馆抢座 T-5m 临战就绪" to (updated.lastDiagnosticMessage ?: "距离准点抢座还有 5 分钟")
                        TripleScheduleStage.FIRE -> when (updated.status) {
                            "REMINDER_SENT" ->
                                "⏰ 图书馆抢座时间已到" to "目标座位：$areaName · $seatLabel，点击立即打开「日在校园」一键选座！"
                            "CONFIRMED" ->
                                "🎉 图书馆自动抢座成功" to (updated.lastDiagnosticMessage ?: "已成功锁定 $areaName · $seatLabel")
                            else ->
                                "⚠️ 图书馆抢座结果提醒" to (updated.lastDiagnosticMessage ?: "请打开 App 查看选座详情")
                        }
                    }
                    if (body.isNotBlank()) {
                        LibrarySeatAlarmSubsystem.postNotification(
                            context = appContext,
                            notificationId = ((command.planId + command.stage.wireName).hashCode() and 0x7FFFFFFF),
                            title = title,
                            body = body
                        )
                    }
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
                val repo = CampusRepository.getInstance(appContext)
                repo.rescheduleActiveLocalBookingPlans()
            } finally {
                pendingResult.finish()
            }
        }
    }
}
