package cn.edu.haut.campus.feature.facilityradar

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import cn.edu.haut.campus.core.facility.FacilityLocalStores
import cn.edu.haut.campus.core.facility.FacilityTimer
import cn.edu.haut.campus.core.facility.FacilityTimerKind
import cn.edu.haut.campus.core.facility.FacilityTimerReminder
import cn.edu.haut.campus.core.facility.FacilityTimerStatus
import cn.edu.haut.campus.core.reminder.AccountBackgroundScope
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FacilityTimerRemindersTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val alarmManager get() = checkNotNull(app.getSystemService(AlarmManager::class.java))
    private val notificationManager get() = checkNotNull(app.getSystemService(NotificationManager::class.java))
    private val account = AccountBackgroundScope("facility-test-profile", 1L)
    private val clock = FacilityFixtureClock(Instant.parse("2026-11-30T01:00:00Z"))

    @Test
    fun editedAlarmIsReplacedAndPublishedStateSurvivesRuntimeRestart() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val reminders = FacilityTimerReminders(app, clock)
        val initial = timer()
        assertEquals(FacilityReminderAvailability.READY, reminders.sync(account) { listOf(initial) }.reminderAvailability)
        val old = alarms().single()
        assertEquals(account, old.owner)

        val changed = initial.copy(durationMinutes = 7, dueAtEpochMs = initial.startedAtEpochMs + 420_000L)
        reminders.sync(account) { listOf(changed) }
        val current = alarms().single()
        assertEquals(changed.dueAtEpochMs, current.dueAt)
        assertEquals(old.timerId, current.timerId)

        clock.now = Instant.ofEpochMilli(old.dueAt)
        reminders.fire(old)
        assertTrue(notificationManager.activeNotifications.isEmpty())
        assertEquals(listOf(current), alarms())

        val restarted = FacilityTimerReminders(app, clock)
        restarted.sync(account)
        assertEquals(listOf(current), alarms())
        clock.now = Instant.ofEpochMilli(current.dueAt)
        restarted.fire(current)
        assertEquals(1, notificationManager.activeNotifications.size)
        assertEquals(FacilityTimerReminder.PUBLISHED, restarted.sync(account).timers.single().reminder)

        // 已被用户清除的通知也不能在重启或同一广播再次到来时重放。
        notificationManager.cancelAll()
        val reopened = FacilityTimerReminders(app, clock)
        reopened.sync(account)
        reopened.fire(current)
        assertTrue(alarms().isEmpty())
        assertTrue(notificationManager.activeNotifications.isEmpty())
    }

    @Test
    fun restartRecoversInterruptedPublishEvenWhenTheOldSystemAlarmIsGone() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val interrupted = FacilityTimerReminders(app, clock) { _, _, _, _ -> throw InterruptedPublish() }
        val due = beginInterruptedPublish(interrupted)
        assertEquals(FacilityTimerReminder.PUBLISHING, savedTimer().reminder)
        assertTrue(notificationManager.activeNotifications.isEmpty())
        val retry = shadowOf(alarmManager).scheduledAlarms.single()
        assertTrue(retry.triggerAtTime > due.dueAt)
        alarmManager.cancel(checkNotNull(retry.operation))
        assertTrue(alarms().isEmpty())

        val restarted = FacilityTimerReminders(app, clock)
        restarted.sync(account)
        assertEquals(listOf(due), alarms())
        restarted.fire(alarms().single())
        assertEquals(FacilityTimerReminder.PUBLISHED, savedTimer().reminder)
        assertEquals(1, notificationManager.activeNotifications.size)
        assertTrue(alarms().isEmpty())
    }

    @Test
    fun restartAcknowledgesAnExistingSystemPostWithoutPostingAgain() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val interrupted = FacilityTimerReminders(app, clock) { manager, tag, id, notification ->
            manager.notify(tag, id, notification)
            throw InterruptedPublish()
        }
        val due = beginInterruptedPublish(interrupted)
        val posted = notificationManager.activeNotifications.single()
        assertEquals(FacilityTimerReminder.PUBLISHING, savedTimer().reminder)

        val restarted = FacilityTimerReminders(app, clock) { _, _, _, _ -> error("已投递的提醒不能重发") }
        assertEquals(FacilityTimerReminder.PUBLISHED, restarted.sync(account).timers.single().reminder)
        assertEquals(posted.key, notificationManager.activeNotifications.single().key)
        notificationManager.cancelAll()
        restarted.fire(due)
        assertTrue(notificationManager.activeNotifications.isEmpty())
        assertTrue(alarms().isEmpty())
    }

    @Test
    fun explicitPostFailureRetainsOneAutomaticRetryWithoutReopeningThePage() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        var attempts = 0
        val reminders = FacilityTimerReminders(app, clock) { manager, tag, id, notification ->
            if (++attempts == 1) throw SecurityException("合成系统投递失败")
            manager.notify(tag, id, notification)
        }
        reminders.sync(account) { listOf(timer()) }
        val initial = alarms().single()
        clock.now = Instant.ofEpochMilli(initial.dueAt)
        reminders.fire(initial)
        assertEquals(FacilityTimerReminder.PENDING, savedTimer().reminder)
        assertTrue(notificationManager.activeNotifications.isEmpty())
        assertEquals(listOf(initial), alarms())

        clock.now = Instant.ofEpochMilli(shadowOf(alarmManager).scheduledAlarms.single().triggerAtTime)
        reminders.fire(alarms().single())
        assertEquals(2, attempts)
        assertEquals(FacilityTimerReminder.PUBLISHED, savedTimer().reminder)
        assertEquals(1, notificationManager.activeNotifications.size)
        assertTrue(alarms().isEmpty())
    }

    @Test
    fun dismissalOfAnUnacknowledgedSystemPostCancelsTheRestartRetry() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val interrupted = FacilityTimerReminders(app, clock) { manager, tag, id, notification ->
            manager.notify(tag, id, notification)
            throw InterruptedPublish()
        }
        val due = beginInterruptedPublish(interrupted)
        val notification = notificationManager.activeNotifications.single().notification
        val event = shadowOf(checkNotNull(notification.deleteIntent)).savedIntent
        assertEquals(FacilityTimerAlarm.ACTION_DISMISSED, event.action)
        assertEquals(due, FacilityTimerAlarm.read(event))
        notificationManager.cancelAll()

        val restarted = FacilityTimerReminders(app, clock) { _, _, _, _ -> error("用户清除的提醒不能重发") }
        restarted.sync(account)
        restarted.dismissed(checkNotNull(FacilityTimerAlarm.read(event)))
        restarted.fire(due)
        assertEquals(FacilityTimerReminder.PUBLISHED, savedTimer().reminder)
        assertTrue(notificationManager.activeNotifications.isEmpty())
        assertTrue(alarms().isEmpty())
    }

    @Test
    fun canceledTimerCannotPublishFromAnInterruptedAttemptOrItsRetry() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val interrupted = FacilityTimerReminders(app, clock) { _, _, _, _ -> throw InterruptedPublish() }
        val due = beginInterruptedPublish(interrupted)
        val restarted = FacilityTimerReminders(app, clock) { _, _, _, _ -> error("用户取消的计时不能投递") }
        restarted.sync(account) { previous ->
            previous.map { it.copy(status = FacilityTimerStatus.CANCELLED, cancelledAtEpochMs = clock.millis()) }
        }
        restarted.fire(due)
        assertEquals(FacilityTimerStatus.CANCELLED, savedTimer().status)
        assertTrue(notificationManager.activeNotifications.isEmpty())
        assertTrue(alarms().isEmpty())
    }

    @Test
    fun restartClearsTheOldNotificationAfterAnEditCommittedBeforeCleanup() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val original = timer()
        val firstRuntime = FacilityTimerReminders(app, clock)
        firstRuntime.sync(account) { listOf(original) }
        clock.now = Instant.ofEpochMilli(original.dueAtEpochMs)
        firstRuntime.fire(alarms().single())
        assertEquals(1, notificationManager.activeNotifications.size)

        val edited = original.copy(
            startedAtEpochMs = clock.millis(),
            dueAtEpochMs = clock.millis() + 60_000L,
        )
        FacilityLocalStores.fileBacked(app.filesDir, account.profileId).timers.write(listOf(edited))
        FacilityTimerReminders(app, clock).sync(account)

        assertTrue(notificationManager.activeNotifications.isEmpty())
        assertEquals(edited.dueAtEpochMs, alarms().single().dueAt)
    }

    @Test
    fun deniedNotificationsKeepTheTimerAndDoNotClaimDelivery() = runBlocking {
        shadowOf(app).denyPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val reminders = FacilityTimerReminders(app, clock)
        val saved = timer()
        assertEquals(FacilityReminderAvailability.NOTIFICATIONS_DISABLED, reminders.sync(account) { listOf(saved) }.reminderAvailability)
        assertEquals(listOf(saved), reminders.sync(account).timers)
        assertTrue(alarms().isEmpty())
        clock.now = Instant.ofEpochMilli(saved.dueAtEpochMs)
        reminders.fire(FacilityTimerAlarm(account, saved.timerId, saved.dueAtEpochMs))
        assertEquals(FacilityTimerReminder.PENDING, reminders.sync(account).timers.single().reminder)
        assertTrue(notificationManager.activeNotifications.isEmpty())

        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        assertEquals(FacilityReminderAvailability.READY, reminders.sync(account).reminderAvailability)
        reminders.fire(alarms().single())
        assertEquals(1, notificationManager.activeNotifications.size)
    }

    @Test
    fun leavingAndFinishingRemoveOnlyTheOwningProfilesAlarmAndNotification() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val reminders = FacilityTimerReminders(app, clock)
        val other = AccountBackgroundScope("facility-other-profile", 2L)
        val saved = timer()
        reminders.sync(account) { listOf(saved) }
        reminders.deactivate(account)
        assertTrue(alarms().isEmpty())
        assertEquals(listOf(saved), FacilityLocalStores.fileBacked(app.filesDir, account.profileId).timers.read())

        reminders.sync(other) { listOf(saved) }
        val otherAlarm = alarms().single()
        assertEquals(other, otherAlarm.owner)
        clock.now = Instant.ofEpochMilli(saved.dueAtEpochMs)
        reminders.fire(otherAlarm)
        assertEquals(1, notificationManager.activeNotifications.size)
        reminders.deactivate(account)
        assertEquals(1, notificationManager.activeNotifications.size)

        reminders.sync(other) { previous ->
            previous.map { it.copy(status = FacilityTimerStatus.COMPLETED, completedAtEpochMs = clock.millis()) }
        }
        assertTrue(alarms().isEmpty())
        assertTrue(notificationManager.activeNotifications.isEmpty())
        assertEquals(FacilityTimerStatus.ACTIVE, FacilityLocalStores.fileBacked(app.filesDir, account.profileId).timers.read().single().status)
    }

    @Test
    fun completingBeforeDueCancelsAScheduledAlarmAcrossRestore() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val reminders = FacilityTimerReminders(app, clock)
        reminders.sync(account) { listOf(timer()) }
        val original = alarms().single()

        reminders.sync(account) { previous ->
            previous.map { it.copy(status = FacilityTimerStatus.COMPLETED, completedAtEpochMs = clock.millis()) }
        }
        assertTrue(alarms().isEmpty())
        val restarted = FacilityTimerReminders(app, clock)
        restarted.sync(account)
        clock.now = Instant.ofEpochMilli(original.dueAt)
        restarted.fire(original)
        assertTrue(alarms().isEmpty())
        assertTrue(notificationManager.activeNotifications.isEmpty())
    }

    @Test
    fun oldFileTimersRemainLocalWithoutSchedulingUntilExplicitlyEdited() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val old = timer().copy(reminder = FacilityTimerReminder.NONE)
        val reminders = FacilityTimerReminders(app, clock)
        assertEquals(listOf(old), reminders.sync(account) { listOf(old) }.timers)
        assertTrue(alarms().isEmpty())
    }

    private suspend fun beginInterruptedPublish(reminders: FacilityTimerReminders): FacilityTimerAlarm {
        reminders.sync(account) { listOf(timer()) }
        val alarm = alarms().single()
        clock.now = Instant.ofEpochMilli(alarm.dueAt)
        assertTrue(runCatching { reminders.fire(alarm) }.exceptionOrNull() is InterruptedPublish)
        return alarm
    }

    private suspend fun savedTimer(): FacilityTimer =
        FacilityLocalStores.fileBacked(app.filesDir, account.profileId).timers.read().single()

    private class InterruptedPublish : Error()

    private fun timer() = FacilityTimer(
        timerId = "timer-facility-fixture",
        placeRef = "haut/lianhuajie/facility/synthetic-washer",
        facilityName = "合成洗衣机",
        kind = FacilityTimerKind.WASHING,
        durationMinutes = 1,
        startedAtEpochMs = clock.millis(),
        dueAtEpochMs = clock.millis() + 60_000L,
        status = FacilityTimerStatus.ACTIVE,
        reminder = FacilityTimerReminder.PENDING,
    )

    private fun alarms(): List<FacilityTimerAlarm> =
        shadowOf(alarmManager).scheduledAlarms.mapNotNull { alarm ->
            FacilityTimerAlarm.read(shadowOf(alarm.operation).savedIntent)
        }
}

internal class FacilityFixtureClock(var now: Instant) : Clock() {
    override fun getZone(): ZoneId = ZoneOffset.UTC
    override fun withZone(zone: ZoneId): Clock = Clock.fixed(now, zone)
    override fun instant(): Instant = now
}
