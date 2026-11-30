package cn.edu.haut.campus.feature.facilityradar

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.os.Looper
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import androidx.work.testing.WorkManagerTestInitHelper
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.facility.FacilityLocalStores
import cn.edu.haut.campus.core.facility.FacilityTimer
import cn.edu.haut.campus.core.facility.FacilityTimerKind
import cn.edu.haut.campus.core.facility.FacilityTimerReminder
import cn.edu.haut.campus.core.facility.FacilityTimerStatus
import cn.edu.haut.campus.core.reminder.AccountBackgroundScope
import java.time.Clock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class FacilityTimerRecoveryWorkerTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val alarms get() = checkNotNull(app.getSystemService(AlarmManager::class.java))
    private val notices get() = checkNotNull(app.getSystemService(NotificationManager::class.java))
    private val clock = Clock.systemUTC()
    private lateinit var manager: WorkManager
    private lateinit var owner: AccountBackgroundScope
    private var previousReminders: FacilityTimerReminders? = null
    private var previousSessions: AccountSessionCoordinator? = null

    @Before
    fun startScopedFixtures() = runBlocking {
        previousReminders = ReflectionHelpers.getStaticField(FacilityTimerReminders::class.java, "instance")
        previousSessions = ReflectionHelpers.getStaticField(AccountSessionCoordinator::class.java, "instance")
        recreateRuntime()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        manager = WorkManager.getInstance(app)
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        owner = AccountBackgroundScope.from(AccountSessionCoordinator.getInstance(app).initialize())
    }

    @After
    fun restoreScopedFixtures() {
        ReflectionHelpers.setStaticField(FacilityTimerReminders::class.java, "instance", previousReminders)
        ReflectionHelpers.setStaticField(AccountSessionCoordinator::class.java, "instance", previousSessions)
    }

    @Test
    fun rejectedRenewalPersistsUniqueWorkThatDeliversAfterRuntimeRecreation() = runBlocking {
        val timer = elapsedTimer("facility-recovery")
        val wake = FacilityTimerAlarm.from(owner, timer)
        val fixture = RejectingRenewal()
        fixture.reminders.sync(owner) { listOf(timer) }
        fixture.refuseRenewal = true
        fixture.interruptPublish = true
        assertTrue(runCatching { fixture.reminders.fire(wake) }.exceptionOrNull() is InterruptedPublish)
        assertEquals(FacilityTimerReminder.PUBLISHING, saved().single().reminder)
        assertTrue(notices.activeNotifications.isEmpty())
        val scheduled = pendingWork(wake)
        assertEquals(WorkInfo.State.ENQUEUED, scheduled.state)

        // 再次明确投递失败也只复用原有工作，保留前一次未确认的投递事实。
        fixture.interruptPublish = false
        assertEquals(FacilityTimerWakeOutcome.HANDLED, fixture.reminders.fire(wake))
        assertEquals(scheduled.id, pendingWork(wake).id)
        assertEquals(FacilityTimerReminder.PUBLISHING, saved().single().reminder)

        recreateRuntime()
        val completed = completeWhileAdvancingMainLooper {
            checkNotNull(WorkManagerTestInitHelper.getTestDriver(app)).setInitialDelayMet(scheduled.id)
            manager.getWorkInfoByIdFlow(scheduled.id).first { it?.state?.isFinished == true }
        }
        assertEquals(WorkInfo.State.SUCCEEDED, completed?.state)
        assertEquals(FacilityTimerReminder.PUBLISHED, saved().single().reminder)
        val delivered = notices.activeNotifications.single()
        assertEquals(ListenableWorker.Result.success(), worker(wake).doWork())
        assertEquals(delivered.key, notices.activeNotifications.single().key)
        notices.cancelAll()
        assertEquals(ListenableWorker.Result.success(), worker(wake).doWork())
        assertTrue(notices.activeNotifications.isEmpty())
    }

    @Test
    fun lateWorkCannotNotifyAfterUserCancellationOrProfileSwitch() = runBlocking {
        val canceled = elapsedTimer("facility-cancelled")
        val switched = elapsedTimer("facility-switched")
        val canceledWake = FacilityTimerAlarm.from(owner, canceled)
        val switchedWake = FacilityTimerAlarm.from(owner, switched)
        val fixture = RejectingRenewal()
        fixture.reminders.sync(owner) { listOf(canceled, switched) }
        fixture.refuseRenewal = true
        assertEquals(FacilityTimerWakeOutcome.HANDLED, fixture.reminders.fire(canceledWake))
        assertEquals(FacilityTimerWakeOutcome.HANDLED, fixture.reminders.fire(switchedWake))
        val canceledWork = pendingWork(canceledWake)
        val switchedWork = pendingWork(switchedWake)

        val runtime = FacilityTimerReminders.get(app)
        runtime.sync(owner) { timers ->
            timers.map {
                if (it.timerId == canceled.timerId) it.copy(
                    status = FacilityTimerStatus.CANCELLED,
                    cancelledAtEpochMs = clock.millis(),
                    reminder = FacilityTimerReminder.NONE,
                ) else it
            }
        }
        assertEquals(WorkInfo.State.CANCELLED, finishedState(canceledWork))
        assertEquals(ListenableWorker.Result.success(), worker(canceledWake).doWork())
        assertTrue(notices.activeNotifications.isEmpty())

        val sessions = AccountSessionCoordinator.getInstance(app)
        val other = sessions.createOfflineProfile(SchoolDirectory.hautProfile(), "合成备用档案")
        val active = completeWhileAdvancingMainLooper { sessions.switchProfile(other.id) }
        assertNotEquals(owner.profileId, active.profileId)
        assertEquals(WorkInfo.State.CANCELLED, finishedState(switchedWork))
        assertEquals(ListenableWorker.Result.success(), worker(switchedWake).doWork())
        assertTrue(notices.activeNotifications.isEmpty())
        assertTrue(FacilityLocalStores.fileBacked(app.filesDir, active.profileId).timers.read().isEmpty())
        assertEquals(FacilityTimerReminder.PENDING, saved().single { it.timerId == switched.timerId }.reminder)
    }

    @Test
    fun bothSchedulersFailHonestlyWithoutCancelingThePreexistingAlarm() = runBlocking {
        val timer = elapsedTimer("facility-rejected")
        val wake = FacilityTimerAlarm.from(owner, timer)
        val fixture = RejectingRenewal(FacilityTimerRecoveryWork(app) { error("合成工作队列不可用") })
        assertEquals(FacilityReminderAvailability.READY, fixture.reminders.sync(owner) { listOf(timer) }.reminderAvailability)
        val original = shadowOf(alarms).scheduledAlarms.single().operation
        fixture.refuseRenewal = true
        assertEquals(FacilityTimerWakeOutcome.SCHEDULING_FAILED, fixture.reminders.fire(wake))
        assertEquals(original, shadowOf(alarms).scheduledAlarms.single().operation)
        assertEquals(FacilityTimerReminder.PENDING, saved().single().reminder)
        assertTrue(notices.activeNotifications.isEmpty())
        assertEquals(FacilityReminderAvailability.SCHEDULING_FAILED, fixture.reminders.sync(owner).reminderAvailability)

        fixture.refuseRenewal = false
        fixture.allowPublish = true
        assertEquals(FacilityReminderAvailability.READY, fixture.reminders.sync(owner).reminderAvailability)
        fixture.reminders.fire(wake)
        assertEquals(FacilityTimerReminder.PUBLISHED, saved().single().reminder)
        assertEquals(1, notices.activeNotifications.size)
    }

    private inner class RejectingRenewal(work: FacilityTimerRecoveryWork = FacilityTimerRecoveryWork(app)) {
        var refuseRenewal = false
        var interruptPublish = false
        var allowPublish = false
        val reminders = FacilityTimerReminders(app, clock, work, setInexactAlarm = { manager, at, token ->
            if (refuseRenewal) throw SecurityException("合成闹钟续排被拒")
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, token)
        }) { manager, tag, id, notification ->
            if (interruptPublish) throw InterruptedPublish()
            if (!allowPublish) throw SecurityException("合成通知发布被拒")
            manager.notify(tag, id, notification)
        }
    }

    private fun recreateRuntime() {
        ReflectionHelpers.setStaticField(FacilityTimerReminders::class.java, "instance", null)
        ReflectionHelpers.setStaticField(AccountSessionCoordinator::class.java, "instance", null)
    }

    private suspend fun pendingWork(wake: FacilityTimerAlarm): WorkInfo = withTimeout(10_000) {
        manager.getWorkInfosForUniqueWorkFlow(FacilityTimerRecoveryWork.workName(wake))
            .first { it.any { work -> !work.state.isFinished } }.single { !it.state.isFinished }
    }

    private suspend fun finishedState(work: WorkInfo): WorkInfo.State? = withTimeout(10_000) {
        manager.getWorkInfoByIdFlow(work.id).first { it?.state?.isFinished == true }?.state
    }

    private suspend fun <T> completeWhileAdvancingMainLooper(action: suspend () -> T): T = coroutineScope {
        val result = async(Dispatchers.IO) { action() }
        withTimeout(10_000) {
            while (!result.isCompleted) {
                shadowOf(Looper.getMainLooper()).idle()
                yield()
            }
            result.await()
        }
    }

    private fun worker(wake: FacilityTimerAlarm): FacilityTimerRecoveryWorker =
        TestListenableWorkerBuilder<FacilityTimerRecoveryWorker>(app).setInputData(workAlarmData(wake)).build()

    private suspend fun saved(): List<FacilityTimer> =
        FacilityLocalStores.fileBacked(app.filesDir, owner.profileId).timers.read()

    private fun elapsedTimer(id: String): FacilityTimer {
        val now = clock.millis()
        return FacilityTimer(
            timerId = id,
            placeRef = "haut/lianhuajie/facility/synthetic-washer",
            facilityName = "合成洗衣机",
            kind = FacilityTimerKind.WASHING,
            durationMinutes = 1,
            startedAtEpochMs = now - 120_000L,
            dueAtEpochMs = now - 60_000L,
            status = FacilityTimerStatus.ACTIVE,
            reminder = FacilityTimerReminder.PENDING,
        )
    }

    private class InterruptedPublish : Error()
}
