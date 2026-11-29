package cn.edu.haut.campus.feature.facilityradar

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.service.notification.StatusBarNotification
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.facility.FacilityLocalStores
import cn.edu.haut.campus.core.facility.FacilityTimer
import cn.edu.haut.campus.core.facility.FacilityTimerReminder
import cn.edu.haut.campus.core.facility.FacilityTimerStatus
import cn.edu.haut.campus.core.facility.FacilityTimerStore
import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.reminder.AccountBackgroundScope
import java.time.Clock
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

enum class FacilityReminderAvailability { READY, NOTIFICATIONS_DISABLED, SCHEDULING_FAILED }

data class FacilityTimerSnapshot(
    val timers: List<FacilityTimer>,
    val reminderAvailability: FacilityReminderAvailability,
)

internal data class FacilityTimerAlarm(
    val owner: AccountBackgroundScope,
    val timerId: String,
    val dueAt: Long,
    val startedAt: Long? = null,
) {
    fun matches(timer: FacilityTimer): Boolean =
        timerId == timer.timerId && dueAt == timer.dueAtEpochMs &&
            (startedAt == null || startedAt == timer.startedAtEpochMs)

    fun intent(context: Context, dismissal: Boolean = false): Intent = owner.attach(
        Intent(context, FacilityTimerReceiver::class.java).apply {
            action = if (dismissal) ACTION_DISMISSED else ACTION
            data = Uri.Builder().scheme("dayinschool").authority("facility-timer")
                .appendPath(timerId).apply {
                    if (dismissal) {
                        appendPath(checkNotNull(startedAt).toString())
                        appendPath(dueAt.toString())
                    }
                }.build()
            putExtra(EXTRA_TIMER, timerId)
            putExtra(EXTRA_DUE, dueAt)
            startedAt?.let { putExtra(EXTRA_STARTED, it) }
        },
    )

    companion object {
        private const val ACTION = "cn.edu.haut.campus.action.FACILITY_TIMER_DUE"
        const val ACTION_DISMISSED = "cn.edu.haut.campus.action.FACILITY_TIMER_DISMISSED"
        private const val EXTRA_TIMER = "facility_timer_id"
        const val EXTRA_DUE = "facility_timer_due_at"
        const val EXTRA_STARTED = "facility_timer_started_at"

        fun from(owner: AccountBackgroundScope, timer: FacilityTimer) =
            FacilityTimerAlarm(owner, timer.timerId, timer.dueAtEpochMs, timer.startedAtEpochMs)

        fun read(intent: Intent): FacilityTimerAlarm? {
            if (intent.action != ACTION && intent.action != ACTION_DISMISSED) return null
            val owner = AccountBackgroundScope.read(intent) ?: return null
            val timerId = intent.getStringExtra(EXTRA_TIMER)?.takeIf(String::isNotBlank) ?: return null
            val dueAt = intent.getLongExtra(EXTRA_DUE, -1L).takeIf { it > 0 } ?: return null
            val startedAt = intent.getLongExtra(EXTRA_STARTED, Long.MIN_VALUE).takeUnless { it == Long.MIN_VALUE }
            if (intent.action == ACTION_DISMISSED && startedAt == null) return null
            return FacilityTimerAlarm(owner, timerId, dueAt, startedAt)
        }
    }
}

private val FacilityTimer.needsReminder: Boolean
    get() = status == FacilityTimerStatus.ACTIVE &&
        (reminder == FacilityTimerReminder.PENDING || reminder == FacilityTimerReminder.PUBLISHING)

/** 调用方持有档案切换锁。文件提交、旧提醒清理与投递在模块内串行。 */
internal class FacilityTimerReminders(
    private val context: Context,
    private val clock: Clock = Clock.systemUTC(),
    private val publishNotification: ((NotificationManager, String, Int, Notification) -> Unit)? = null,
) {
    private val mutex = Mutex()
    private val scheduled = mutableSetOf<FacilityTimerAlarm>()
    private val alarms = checkNotNull(context.getSystemService(AlarmManager::class.java))
    private val notifications = checkNotNull(context.getSystemService(NotificationManager::class.java))

    private fun store(owner: AccountBackgroundScope) =
        FacilityLocalStores.fileBacked(context.filesDir, owner.profileId).timers

    suspend fun sync(
        owner: AccountBackgroundScope,
        edit: ((List<FacilityTimer>) -> List<FacilityTimer>)? = null,
    ): FacilityTimerSnapshot = mutex.withLock {
        val store = store(owner)
        val before = store.read()
        val current = edit?.invoke(before) ?: before
        withContext(NonCancellable + Dispatchers.IO) {
            if (current != before) {
                store.write(current)
                val byId = current.associateBy { it.timerId }
                for (old in before) {
                    if (byId[old.timerId] != old) cancelReminder(owner, old)
                }
            }
            val active = notifications.activeNotifications
            val recovered = store.confirmVisiblePosts(owner, current, active)
            FacilityTimerSnapshot(recovered, reconcile(owner, recovered, active))
        }
    }

    suspend fun deactivate(owner: AccountBackgroundScope, wiping: Boolean = false) = mutex.withLock {
        for (alarm in scheduled.filter { it.owner == owner }) cancelAlarm(alarm)
        val active = notifications.activeNotifications
        var timers = emptyList<FacilityTimer>()
        try {
            val store = store(owner)
            timers = store.read()
            if (wiping) {
                // 现有擦除先删除社区分区。若在途计时写入越过删除，再清空计时。
                if (timers.isNotEmpty()) store.write(emptyList())
            } else {
                store.confirmVisiblePosts(owner, timers, active)
            }
        } finally {
            // 按已知标识撤销，覆盖系统刚接受但尚未出现在通知列表中的投递。
            for (timer in timers) cancelReminder(owner, timer)
            clearNotifications(owner, active)
        }
    }

    suspend fun fire(alarm: FacilityTimerAlarm): Unit = mutex.withLock {
        val store = store(alarm.owner)
        val timers = store.read()
        val timer = timers.firstOrNull(alarm::matches) ?: return@withLock
        val currentAlarm = FacilityTimerAlarm.from(alarm.owner, timer)
        withContext(NonCancellable + Dispatchers.IO) {
            if (!timer.needsReminder) {
                cancelAlarm(currentAlarm)
                return@withContext
            }
            if (timer.reminder == FacilityTimerReminder.PUBLISHING && notifications.activeNotifications.any {
                matchesPublishedPost(alarm.owner, timer, it)
            }) {
                store.write(timers.withReminder(timer, FacilityTimerReminder.PUBLISHED))
                cancelAlarm(currentAlarm)
                return@withContext
            }
            if (!canNotify()) {
                cancelAlarm(currentAlarm)
                return@withContext
            }
            if (!timer.isDue(clock.millis())) {
                schedule(currentAlarm)
                return@withContext
            }
            // 同一闹钟先接续恢复，进程终止或系统明确拒绝时仍有后续触发。
            schedule(currentAlarm, clock.millis() + RETRY_INTERVAL_MS)
            if (timer.reminder == FacilityTimerReminder.PENDING) {
                store.write(timers.withReminder(timer, FacilityTimerReminder.PUBLISHING))
            }
            val posted = post(currentAlarm, timer)
            val state = if (posted) FacilityTimerReminder.PUBLISHED else FacilityTimerReminder.PENDING
            store.write(timers.withReminder(timer, state))
            if (posted) cancelAlarm(currentAlarm)
        }
    }

    suspend fun dismissed(alarm: FacilityTimerAlarm): Unit = mutex.withLock {
        val store = store(alarm.owner)
        val timers = store.read()
        val timer = timers.firstOrNull { alarm.matches(it) && it.needsReminder } ?: return@withLock
        withContext(NonCancellable + Dispatchers.IO) {
            store.write(timers.withReminder(timer, FacilityTimerReminder.PUBLISHED))
            cancelAlarm(FacilityTimerAlarm.from(alarm.owner, timer))
        }
    }

    private fun List<FacilityTimer>.withReminder(timer: FacilityTimer, reminder: FacilityTimerReminder): List<FacilityTimer> =
        map { if (it.timerId == timer.timerId) it.copy(reminder = reminder) else it }

    private suspend fun FacilityTimerStore.confirmVisiblePosts(
        owner: AccountBackgroundScope,
        timers: List<FacilityTimer>,
        active: Array<StatusBarNotification>,
    ): List<FacilityTimer> {
        val observed = timers.map { timer ->
            if (timer.needsReminder && timer.reminder == FacilityTimerReminder.PUBLISHING &&
                active.any { matchesPublishedPost(owner, timer, it) }
            ) timer.copy(reminder = FacilityTimerReminder.PUBLISHED) else timer
        }
        if (observed != timers) write(observed)
        return observed
    }

    private fun matchesPublishedPost(
        owner: AccountBackgroundScope,
        timer: FacilityTimer,
        notice: StatusBarNotification,
    ): Boolean {
        if (notice.id != NOTIFICATION_ID || notice.tag != notificationTag(owner, timer)) return false
        val extras = notice.notification.extras ?: return false
        return extras.getLong(FacilityTimerAlarm.EXTRA_STARTED, Long.MIN_VALUE) == timer.startedAtEpochMs &&
            extras.getLong(FacilityTimerAlarm.EXTRA_DUE, Long.MIN_VALUE) == timer.dueAtEpochMs
    }

    private fun reconcile(
        owner: AccountBackgroundScope,
        timers: List<FacilityTimer>,
        active: Array<StatusBarNotification>,
    ): FacilityReminderAvailability {
        val permitted = canNotify()
        val desired = if (permitted) {
            timers.filter { it.needsReminder }.mapTo(mutableSetOf()) { FacilityTimerAlarm.from(owner, it) }
        } else {
            emptySet()
        }
        for (alarm in scheduled.filter { it.owner == owner && it !in desired }) cancelAlarm(alarm)
        for (timer in timers) {
            val alarm = FacilityTimerAlarm.from(owner, timer)
            if (alarm !in desired) cancelAlarm(alarm)
        }
        val delivered = timers.filter {
            it.status == FacilityTimerStatus.ACTIVE && it.reminder == FacilityTimerReminder.PUBLISHED
        }.mapTo(mutableSetOf()) { notificationTag(owner, it) }
        clearNotifications(owner, active, delivered)
        if (!permitted) return FacilityReminderAvailability.NOTIFICATIONS_DISABLED
        var complete = true
        for (alarm in desired) {
            if (alarm !in scheduled && !schedule(alarm)) complete = false
        }
        return if (complete) FacilityReminderAvailability.READY else FacilityReminderAvailability.SCHEDULING_FAILED
    }

    private fun schedule(alarm: FacilityTimerAlarm, triggerAt: Long = maxOf(clock.millis(), alarm.dueAt)): Boolean {
        val token = pendingIntent(alarm, PendingIntent.FLAG_UPDATE_CURRENT) ?: return false
        return try {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, token)
            scheduled.add(alarm)
            true
        } catch (_: SecurityException) {
            scheduled.remove(alarm)
            token.cancel()
            false
        }
    }

    private fun cancelReminder(owner: AccountBackgroundScope, timer: FacilityTimer) {
        cancelAlarm(FacilityTimerAlarm.from(owner, timer))
        notifications.cancel(notificationTag(owner, timer), NOTIFICATION_ID)
    }

    private fun cancelAlarm(alarm: FacilityTimerAlarm) {
        pendingIntent(alarm, PendingIntent.FLAG_NO_CREATE)?.let { token ->
            alarms.cancel(token)
            token.cancel()
        }
        scheduled.remove(alarm)
    }

    private fun pendingIntent(alarm: FacilityTimerAlarm, flag: Int): PendingIntent? =
        PendingIntent.getBroadcast(context, 0, alarm.intent(context), flag or PendingIntent.FLAG_IMMUTABLE)

    private fun canNotify(): Boolean =
        (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) &&
            notifications.areNotificationsEnabled() &&
            notifications.getNotificationChannel(CHANNEL_ID)?.importance != NotificationManager.IMPORTANCE_NONE

    @SuppressLint("MissingPermission")
    private fun post(alarm: FacilityTimerAlarm, timer: FacilityTimer): Boolean {
        if (!canNotify()) return false
        return try {
            notifications.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "设施计时", NotificationManager.IMPORTANCE_DEFAULT),
            )
            val dismissal = PendingIntent.getBroadcast(
                context, 0, alarm.intent(context, dismissal = true),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT,
            )
            val notification = Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("设施计时已到")
                .setContentText(timer.facilityName + " · " + timer.kind.label)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setOnlyAlertOnce(true)
                .setDeleteIntent(dismissal)
                .setExtras(Bundle().apply {
                    putLong(FacilityTimerAlarm.EXTRA_STARTED, timer.startedAtEpochMs)
                    putLong(FacilityTimerAlarm.EXTRA_DUE, timer.dueAtEpochMs)
                })
                .build()
            val tag = notificationTag(alarm.owner, timer)
            if (publishNotification == null) notifications.notify(tag, NOTIFICATION_ID, notification)
            else publishNotification.invoke(notifications, tag, NOTIFICATION_ID, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    private fun clearNotifications(
        owner: AccountBackgroundScope,
        active: Array<StatusBarNotification>,
        retained: Set<String> = emptySet(),
    ) {
        val prefix = notificationPrefix(owner)
        for (notice in active) {
            val tag = notice.tag ?: continue
            if (tag.startsWith(prefix) && tag !in retained) notifications.cancel(tag, notice.id)
        }
    }

    private fun notificationTag(owner: AccountBackgroundScope, timer: FacilityTimer): String =
        notificationPrefix(owner) + timer.timerId

    private fun notificationPrefix(owner: AccountBackgroundScope): String =
        "facility-timer/" + Digests.sha256Hex(owner.profileId) + "/"

    companion object {
        internal const val CHANNEL_ID = "facility_timer"
        private const val NOTIFICATION_ID = 1
        private const val HOOK = "facility_timer_reminders"
        private const val RETRY_INTERVAL_MS = 60_000L

        @Volatile private var instance: FacilityTimerReminders? = null

        fun get(context: Context): FacilityTimerReminders = instance ?: synchronized(this) {
            instance ?: FacilityTimerReminders(context.applicationContext).also { reminders ->
                AccountSessionCoordinator.getInstance(context).registerLifecycleHook(
                    key = HOOK,
                    beforeSwitch = { old ->
                        if (old != null) runFacilityReminderWork {
                            reminders.deactivate(AccountBackgroundScope.from(old))
                        }
                    },
                    afterSwitch = { active ->
                        val owner = AccountBackgroundScope.from(active)
                        active.repository.profileDataWiper.registerBeforeWipeHook(HOOK) {
                            reminders.deactivate(owner, wiping = true)
                        }
                        runFacilityReminderWork { reminders.sync(owner) }
                    },
                )
                instance = reminders
            }
        }
    }
}

internal suspend fun runFacilityReminderWork(block: suspend () -> Unit) {
    try {
        block()
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        // 计时存储或系统服务故障留给页面重试，不能阻断档案启动或切换。
    }
}
