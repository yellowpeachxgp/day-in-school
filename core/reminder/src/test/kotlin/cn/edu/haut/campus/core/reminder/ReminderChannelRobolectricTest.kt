package cn.edu.haut.campus.core.reminder

import org.robolectric.shadows.ShadowAlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.toDomain
import cn.edu.haut.campus.core.model.ReminderEvent
import cn.edu.haut.campus.core.model.ReminderEventType
import cn.edu.haut.campus.core.model.ReminderKind
import cn.edu.haut.campus.core.model.ReminderTaskDomain
import cn.edu.haut.campus.core.model.ReminderTaskStatus
import cn.edu.haut.campus.core.model.SnoozeChoice
import cn.edu.haut.campus.core.model.SnoozeOutcome
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.util.UUID

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32])
class ReminderChannelRobolectricTest {
    private val context: Context get() = RuntimeEnvironment.getApplication()
    private val manager get() = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val now = Instant.parse("2026-12-15T01:40:00Z")
    private val id = UUID.randomUUID().toString()
    private val course = ReminderEvent(
        eventKey = "CLASS:term:$id",
        courseId = id,
        type = ReminderEventType.CLASS,
        displayTitle = "课程测试名称",
        startAt = now.plusSeconds(1200),
        endAt = now.plusSeconds(6600),
        locationText = "测试教室101",
        buildingId = null,
        revision = "v1"
    )
    private val exam = ReminderEvent(
        eventKey = "EXAM:$id",
        type = ReminderEventType.EXAM,
        displayTitle = "考试测试名称",
        startAt = now.plusSeconds(3600),
        endAt = now.plusSeconds(9000),
        locationText = "测试考场202",
        buildingId = null,
        seatNumber = "A037",
        revision = "v1"
    )

    @Test
    fun bothEnabled() = checkChannels(classEnabled = true, examEnabled = true)

    @Test
    fun onlyExamEnabled() = checkChannels(classEnabled = false, examEnabled = true)

    @Test
    fun onlyClassEnabled() = checkChannels(classEnabled = true, examEnabled = false)

    @Test
    fun bothDisabled() = checkChannels(classEnabled = false, examEnabled = false)

    @Test
    fun systemDisabledAfterPlanning() = checkChannels(classEnabled = true, examEnabled = true, systemEnabled = false)

    private fun checkChannels(classEnabled: Boolean, examEnabled: Boolean, systemEnabled: Boolean = true) = runBlocking {
        val fixture = plan(classEnabled, examEnabled)
        shadowOf(manager).setNotificationsEnabled(systemEnabled)
        val permissions = ReminderPermissions.inspect(context)
        assertEquals(classEnabled, permissions.classChannelEnabled)
        assertEquals(examEnabled, permissions.examChannelEnabled)
        assertEquals(systemEnabled, permissions.systemNotificationsEnabled)
        assertFalse(permissions.exactAlarmAllowed)
        val classAllowed = classEnabled && systemEnabled
        val examAllowed = examEnabled && systemEnabled
        val classTask = fixture.task(course, ReminderKind.CLASS_BEFORE)
        val examTask = fixture.task(exam, ReminderKind.EXAM_HOUR_BEFORE)

        val cases = listOf(Triple(course, classTask, classAllowed), Triple(exam, examTask, examAllowed))
        for ((event, task, allowed) in cases) {
            fixture.coordinator.onAlarmFired(task.id, task.generation, now)
            val recorded = fixture.task(event, task.reminderKind)
            val options = fixture.coordinator.evaluateSnoozeOptionsForEvent(event, now = now)
            assertEquals(event.displayTitle, allowed, options.any { it.available })
            val notification = shadowOf(manager).getNotification(task.stableNotificationId)
            if (allowed) {
                assertEquals(ReminderTaskStatus.FIRED, recorded.status)
                val channel = if (event.type == ReminderEventType.CLASS) {
                    ReminderNotificationFactory.CHANNEL_CLASS_REMINDERS
                } else {
                    ReminderNotificationFactory.CHANNEL_EXAM_REMINDERS
                }
                assertPrivateNotification(requireNotNull(notification), channel, event)
            } else {
                assertEquals(ReminderTaskStatus.SUPPRESSED, recorded.status)
                assertNull(notification)
                val choice = if (event.type == ReminderEventType.CLASS) SnoozeChoice.Plus5Minutes else SnoozeChoice.ExamPlus15Minutes
                val outcome = fixture.coordinator.snoozeEventFromUi(event, choice = choice, now = now)
                assertTrue(outcome is SnoozeOutcome.Rejected)
                assertEquals(recorded, fixture.task(event, task.reminderKind))
            }
        }

        fixture.coordinator.reconcileNow("TEST_AFTER_FIRE", now = now.plusSeconds(60))
        for ((event, task, allowed) in cases) {
            if (!allowed) assertEquals(ReminderTaskStatus.SUPPRESSED, fixture.task(event, task.reminderKind).status)
        }
    }

    @Test
    fun expiredExamIsNotRecordedAsBlockedOrPostedAsLiveCourse() = runBlocking {
        val fixture = plan(classEnabled = true, examEnabled = false, events = listOf(exam))
        val task = fixture.task(exam, ReminderKind.EXAM_HOUR_BEFORE)
        fixture.coordinator.onAlarmFired(task.id, task.generation, exam.startAt)
        assertEquals(ReminderTaskStatus.EXPIRED, fixture.task(exam, task.reminderKind).status)
        fixture.coordinator.reconcileNow("TEST_EXAM_STARTED", now = exam.startAt)
        assertNull(shadowOf(manager).getNotification(task.stableNotificationId))
        assertFalse(manager.activeNotifications.any { it.notification.channelId == ReminderNotificationFactory.CHANNEL_LIVE_COURSE })
    }

    @Test
    fun examCanSnoozeAndFireAgainWithClassChannelOff() = runBlocking {
        val fixture = plan(classEnabled = false, examEnabled = true)
        val task = fixture.task(exam, ReminderKind.EXAM_HOUR_BEFORE)
        fixture.coordinator.onAlarmFired(task.id, task.generation, now)
        val outcome = fixture.coordinator.snoozeTask(task.id, task.generation, SnoozeChoice.ExamPlus15Minutes, now)
        assertTrue(outcome is SnoozeOutcome.Accepted)
        val snoozed = fixture.task(exam, task.reminderKind)
        assertEquals(ReminderTaskStatus.SNOOZED, snoozed.status)
        assertNull(shadowOf(manager).getNotification(task.stableNotificationId))
        fixture.coordinator.onAlarmFired(snoozed.id, snoozed.generation, Instant.ofEpochMilli(snoozed.scheduledAtEpochMs))
        assertEquals(ReminderTaskStatus.FIRED, fixture.task(exam, task.reminderKind).status)
        val posted = requireNotNull(shadowOf(manager).getNotification(snoozed.stableNotificationId))
        assertEquals(ReminderNotificationFactory.CHANNEL_EXAM_REMINDERS, posted.channelId)
    }

    private fun assertPrivateNotification(notification: Notification, channel: String, event: ReminderEvent) {
        assertEquals(channel, notification.channelId)
        assertEquals(Notification.VISIBILITY_PRIVATE, notification.visibility)
        assertTrue(notification.extras.getCharSequence(Notification.EXTRA_TITLE).toString().contains(event.displayTitle))
        val redacted = requireNotNull(notification.publicVersion)
        assertEquals(channel, redacted.channelId)
        assertEquals(Notification.VISIBILITY_PUBLIC, redacted.visibility)
        val text = listOf(Notification.EXTRA_TITLE, Notification.EXTRA_TEXT, Notification.EXTRA_SUB_TEXT, Notification.EXTRA_BIG_TEXT)
            .joinToString { redacted.extras.getCharSequence(it).toString() }
        for (value in listOfNotNull(event.displayTitle, event.locationText, event.seatNumber)) {
            assertFalse(text.contains(value))
        }
    }

    private suspend fun plan(
        classEnabled: Boolean,
        examEnabled: Boolean,
        events: List<ReminderEvent> = listOf(course, exam)
    ): Fixture {
        shadowOf(manager).setNotificationsEnabled(true)
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        val session = AccountSessionCoordinator.getInstance(context).initialize()
        val scope = AccountBackgroundScope.from(session)
        assertEquals("提醒渠道用例需要可提交通知的当前会话", scope, AccountBackgroundScope.current(context))
        val repository = session.repository
        repository.campusServicesRepository.updateReminderGlobalConfig {
            it.copy(enabled = true, classLeadMinutes = 20, preciseReminderPreferred = true, lockscreenPrivate = true)
        }
        if (!classEnabled) disable(ReminderNotificationFactory.CHANNEL_CLASS_REMINDERS)
        if (!examEnabled) disable(ReminderNotificationFactory.CHANNEL_EXAM_REMINDERS)
        ReminderNotificationFactory.ensureChannels(context)
        val scheduler = AndroidAlarmScheduler(context, scope) { repository.isSessionActive }
        // 仅用固定事件替换课表、考试投影。规划、调度、认领、通知提交和任务落库均走生产代码。
        val coordinator = ReminderCoordinator(context, repository, scheduler, scope) { _, _, _ -> events }
        val report = coordinator.reconcileNow("TEST_PLAN", forceRescheduleAlarms = true, now = now.minusSeconds(60))
        assertEquals(0, report.exactScheduledCount)
        assertEquals(events.size, report.inexactScheduledCount)
        return Fixture(repository, coordinator)
    }

    private fun disable(channel: String) {
        manager.createNotificationChannel(NotificationChannel(channel, "已关闭的测试渠道", NotificationManager.IMPORTANCE_NONE))
    }

    private class Fixture(val repository: CampusRepository, val coordinator: ReminderCoordinator) {
        suspend fun task(event: ReminderEvent, kind: ReminderKind): ReminderTaskDomain {
            val dao = repository.campusServicesRepository.reminderDao()
            return requireNotNull(dao.getByTaskKey("${event.eventKey}|${kind.code}")).toDomain()
        }
    }
}
