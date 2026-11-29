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
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.facility.FacilityLocalStores
import cn.edu.haut.campus.core.facility.FacilityTimer
import cn.edu.haut.campus.core.facility.FacilityTimerReminder
import cn.edu.haut.campus.core.facility.FacilityTimerStatus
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
) {
    fun intent(context: Context): Intent = owner.attach(
        Intent(context, FacilityTimerReceiver::class.java).apply {
            action = ACTION
            data = Uri.Builder().scheme("dayinschool").authority("facility-timer")
                .appendPath(timerId).build()
            putExtra(EXTRA_TIMER, timerId)
            putExtra(EXTRA_DUE, dueAt)
        },
    )

    companion object {
        private const val ACTION = "cn.edu.haut.campus.action.FACILITY_TIMER_DUE"
        private const val EXTRA_TIMER = "facility_timer_id"
        private const val EXTRA_DUE = "facility_timer_due_at"

        fun read(intent: Intent): FacilityTimerAlarm? {
            if (intent.action != ACTION) return null
            val owner = AccountBackgroundScope.read(intent) ?: return null
            val timerId = intent.getStringExtra(EXTRA_TIMER)?.takeIf(String::isNotBlank) ?: return null
            val dueAt = intent.getLongExtra(EXTRA_DUE, -1L).takeIf { it > 0 } ?: return null
            return FacilityTimerAlarm(owner, timerId, dueAt)
        }
    }
}

/** 调用方持有档案切换锁。文件提交、旧提醒清理与投递在模块内串行。 */
internal class FacilityTimerReminders(
    private val context: Context,
    private val clock: Clock = Clock.systemUTC(),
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
            FacilityTimerSnapshot(current, reconcile(owner, current))
        }
    }

    suspend fun deactivate(owner: AccountBackgroundScope, wiping: Boolean = false) = mutex.withLock {
        for (alarm in scheduled.filter { it.owner == owner }) cancelAlarm(alarm)
        clearNotifications(owner)
        if (wiping) {
            // 现有擦除先删除社区分区。若在途计时写入刚好越过删除，再清空该档案的计时。
            val store = store(owner)
            if (store.read().isNotEmpty()) store.write(emptyList())
        }
    }

    suspend fun fire(alarm: FacilityTimerAlarm) = mutex.withLock {
        val store = store(alarm.owner)
        val timers = store.read()
        val timer = timers.firstOrNull {
            it.timerId == alarm.timerId && it.dueAtEpochMs == alarm.dueAt &&
                it.status == FacilityTimerStatus.ACTIVE && it.reminder == FacilityTimerReminder.PENDING
        } ?: return@withLock
        cancelAlarm(alarm)
        if (!canNotify()) return@withLock
        if (!timer.isDue(clock.millis())) {
            schedule(alarm)
            return@withLock
        }
        // 先持久认领，防止进程重启或重复广播再次发声。明确投递失败时保留待提醒。
        withContext(NonCancellable + Dispatchers.IO) {
            store.write(timers.map { if (it == timer) it.copy(reminder = FacilityTimerReminder.CLAIMED) else it })
            if (!post(alarm.owner, timer)) store.write(timers)
        }
    }

    private fun reconcile(owner: AccountBackgroundScope, timers: List<FacilityTimer>): FacilityReminderAvailability {
        val permitted = canNotify()
        val desired = if (permitted) {
            timers.filter { it.status == FacilityTimerStatus.ACTIVE && it.reminder == FacilityTimerReminder.PENDING }
                .mapTo(mutableSetOf()) { FacilityTimerAlarm(owner, it.timerId, it.dueAtEpochMs) }
        } else {
            emptySet()
        }
        for (alarm in scheduled.filter { it.owner == owner && it !in desired }) cancelAlarm(alarm)
        for (timer in timers) {
            val alarm = FacilityTimerAlarm(owner, timer.timerId, timer.dueAtEpochMs)
            if (alarm !in desired) cancelAlarm(alarm)
        }
        val delivered = timers.filter {
            it.status == FacilityTimerStatus.ACTIVE && it.reminder == FacilityTimerReminder.CLAIMED
        }.mapTo(mutableSetOf()) { notificationTag(owner, it) }
        clearNotifications(owner, delivered)
        if (!permitted) return FacilityReminderAvailability.NOTIFICATIONS_DISABLED
        var complete = true
        for (alarm in desired) {
            if (alarm !in scheduled && !schedule(alarm)) complete = false
        }
        return if (complete) FacilityReminderAvailability.READY else FacilityReminderAvailability.SCHEDULING_FAILED
    }

    private fun schedule(alarm: FacilityTimerAlarm): Boolean {
        val token = pendingIntent(alarm, PendingIntent.FLAG_UPDATE_CURRENT) ?: return false
        return try {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, maxOf(clock.millis(), alarm.dueAt), token)
            scheduled.add(alarm)
            true
        } catch (_: SecurityException) {
            token.cancel()
            false
        }
    }

    private fun cancelReminder(owner: AccountBackgroundScope, timer: FacilityTimer) {
        cancelAlarm(FacilityTimerAlarm(owner, timer.timerId, timer.dueAtEpochMs))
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
    private fun post(owner: AccountBackgroundScope, timer: FacilityTimer): Boolean {
        if (!canNotify()) return false
        return try {
            notifications.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "设施计时", NotificationManager.IMPORTANCE_DEFAULT),
            )
            val notification = Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("设施计时已到")
                .setContentText(timer.facilityName + " · " + timer.kind.label)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setOnlyAlertOnce(true)
                .build()
            notifications.notify(notificationTag(owner, timer), NOTIFICATION_ID, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    private fun clearNotifications(owner: AccountBackgroundScope, retained: Set<String> = emptySet()) {
        val prefix = notificationPrefix(owner)
        for (notice in notifications.activeNotifications) {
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
