package cn.edu.haut.campus.core.reminder

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Looper
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.ProfileDataWipePhase
import cn.edu.haut.campus.core.model.Course
import cn.edu.haut.campus.core.model.CourseScheduleRule
import cn.edu.haut.campus.core.model.CourseSource
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.io.IOException
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [32])
class LiveCourseCoordinatorRobolectricTest {
    private val context: Context
        get() = RuntimeEnvironment.getApplication()

    @Test
    fun `in class reconcile schedules progress tick and end boundary`() = runBlocking {
        val fixture = createFixture(
            startLocal = LocalTime.of(10, 0),
            endLocal = LocalTime.of(11, 30),
            nowLocal = LocalTime.of(10, 20)
        )

        fixture.coordinator.reconcileNow(
            reason = "TEST_LIVE_START",
            forceRescheduleAlarms = true,
            now = fixture.now
        )

        val tick = requireLiveAlarm(ShadowLiveTask.TICK)
        val tickIntent = savedIntent(tick)
        assertEquals(fixture.now.plus(Duration.ofMinutes(5)).toEpochMilli(), tick.triggerAtTime)
        assertEquals(fixture.eventKey, tickIntent.getStringExtra(AndroidAlarmScheduler.EXTRA_EVENT_KEY))
        assertEquals(fixture.eventRevision, tickIntent.getStringExtra(AndroidAlarmScheduler.EXTRA_EVENT_REVISION))
        assertEquals("live-progress-frequency-5", tickIntent.getStringExtra(AndroidAlarmScheduler.EXTRA_POLICY_REVISION))
        assertEquals(fixture.session.profileId, tickIntent.getStringExtra(AccountBackgroundScope.EXTRA_PROFILE_ID))
        assertEquals(fixture.session.generation, tickIntent.getLongExtra(AccountBackgroundScope.EXTRA_EPOCH, -1L))

        val boundary = requireLiveAlarm(ShadowLiveTask.BOUNDARY)
        assertEquals(fixture.endAt.toEpochMilli(), boundary.triggerAtTime)
        assertEquals(fixture.eventRevision, savedIntent(boundary).getStringExtra(AndroidAlarmScheduler.EXTRA_EVENT_REVISION))

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val posted = requireNotNull(shadowOf(notificationManager).getNotification(LIVE_NOTIFICATION_ID))
        assertEquals(LiveProgressModel.PROGRESS_SCALE, posted.extras.getInt("android.progressMax"))
        assertTrue(posted.extras.getInt("android.progress") > 0)
        assertTrue((posted.flags and Notification.FLAG_ONLY_ALERT_ONCE) != 0)
    }

    @Test
    fun `tick fire republishes notification with advanced in class progress`() = runBlocking {
        val fixture = createFixture(
            startLocal = LocalTime.of(10, 0),
            endLocal = LocalTime.of(11, 30),
            nowLocal = LocalTime.of(10, 20)
        )
        fixture.coordinator.reconcileNow("TEST_PROGRESS_INITIAL", forceRescheduleAlarms = true, now = fixture.now)
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val initial = requireNotNull(shadowOf(notificationManager).getNotification(LIVE_NOTIFICATION_ID))
        val initialProgress = initial.extras.getInt("android.progress")
        val initialTick = requireLiveAlarm(ShadowLiveTask.TICK)
        val initialTickIntent = savedIntent(initialTick)

        val tickNow = fixture.now.plus(Duration.ofMinutes(5))
        fixture.coordinator.onAlarmFired(
            taskId = LiveCourseTicker.TASK_ID,
            expectedGeneration = LiveCourseTicker.GENERATION,
            now = tickNow,
            expectedEventKey = initialTickIntent.getStringExtra(AndroidAlarmScheduler.EXTRA_EVENT_KEY),
            expectedEventRevision = initialTickIntent.getStringExtra(AndroidAlarmScheduler.EXTRA_EVENT_REVISION),
            expectedPolicyRevision = initialTickIntent.getStringExtra(AndroidAlarmScheduler.EXTRA_POLICY_REVISION)
        )

        val updated = requireNotNull(shadowOf(notificationManager).getNotification(LIVE_NOTIFICATION_ID))
        assertTrue(updated.extras.getInt("android.progress") > initialProgress)
        val nextTick = requireLiveAlarm(ShadowLiveTask.TICK)
        assertEquals(tickNow.plus(Duration.ofMinutes(5)).toEpochMilli(), nextTick.triggerAtTime)
    }

    @Test
    fun `pre class live window start schedules tick and start boundary`() = runBlocking {
        val fixture = createFixture(
            startLocal = LocalTime.of(10, 0),
            endLocal = LocalTime.of(11, 30),
            nowLocal = LocalTime.of(9, 15)
        )

        fixture.coordinator.reconcileNow(
            reason = "TEST_LIVE_WINDOW_START",
            forceRescheduleAlarms = true,
            now = fixture.now
        )

        val tick = requireLiveAlarm(ShadowLiveTask.TICK)
        assertEquals(fixture.now.plus(Duration.ofMinutes(5)).toEpochMilli(), tick.triggerAtTime)
        val boundary = requireLiveAlarm(ShadowLiveTask.BOUNDARY)
        assertEquals(fixture.startAt.toEpochMilli(), boundary.triggerAtTime)
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val posted = requireNotNull(shadowOf(notificationManager).getNotification(LIVE_NOTIFICATION_ID))
        assertEquals(0, posted.extras.getInt("android.progress"))
    }

    @Test
    fun `tick scheduling failure keeps chronometer notification without progress`() = runBlocking {
        val fixture = createFixture(
            startLocal = LocalTime.of(10, 0),
            endLocal = LocalTime.of(11, 30),
            nowLocal = LocalTime.of(10, 20)
        )
        val scope = AccountBackgroundScope.from(fixture.session)
        val delegate = AndroidAlarmScheduler(context, scope) { fixture.repository.isSessionActive }
        val coordinator = createCoordinator(
            session = fixture.session,
            repository = fixture.repository,
            alarmScheduler = FailingTickAlarmScheduler(delegate)
        )

        coordinator.reconcileNow(
            reason = "TEST_TICK_SCHEDULE_FAILURE",
            forceRescheduleAlarms = true,
            now = fixture.now
        )

        assertNull(findLiveAlarm(ShadowLiveTask.TICK))
        assertNotNull(findLiveAlarm(ShadowLiveTask.BOUNDARY))
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val posted = requireNotNull(shadowOf(notificationManager).getNotification(LIVE_NOTIFICATION_ID))
        assertTrue(posted.extras.getBoolean("android.showChronometer"))
        // Android framework extras 可能始终携带默认 0 值；关键是未写入有效进度上限/进度。
        assertEquals(0, posted.extras.getInt("android.progressMax"))
        assertEquals(0, posted.extras.getInt("android.progress"))
    }

    @Test
    fun `crossing class end cancels progress tick boundary and notification`() = runBlocking {
        val fixture = createFixture(
            startLocal = LocalTime.of(10, 0),
            endLocal = LocalTime.of(11, 30),
            nowLocal = LocalTime.of(10, 20)
        )
        fixture.coordinator.reconcileNow("TEST_LIVE_START", forceRescheduleAlarms = true, now = fixture.now)
        assertNotNull(findLiveAlarm(ShadowLiveTask.TICK))

        fixture.coordinator.reconcileNow(
            reason = "TEST_AFTER_CLASS_END",
            forceRescheduleAlarms = true,
            now = fixture.endAt.plusMillis(1)
        )

        assertNull(findLiveAlarm(ShadowLiveTask.TICK))
        assertNull(findLiveAlarm(ShadowLiveTask.BOUNDARY))
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assertNull(shadowOf(notificationManager).getNotification(LIVE_NOTIFICATION_ID))
    }

    @Test
    fun `coordinator deactivation for identity switch cancels live alarms`() = runBlocking {
        val fixture = createFixture(
            startLocal = LocalTime.of(10, 0),
            endLocal = LocalTime.of(11, 30),
            nowLocal = LocalTime.of(10, 20)
        )
        fixture.coordinator.reconcileNow("TEST_LIVE_START", forceRescheduleAlarms = true, now = fixture.now)
        assertNotNull(findLiveAlarm(ShadowLiveTask.TICK))
        assertNotNull(findLiveAlarm(ShadowLiveTask.BOUNDARY))

        fixture.coordinator.deactivate()

        assertNull(findLiveAlarm(ShadowLiveTask.TICK))
        assertNull(findLiveAlarm(ShadowLiveTask.BOUNDARY))
    }

    @Test
    fun `user dismiss live notification cancels current tick boundary and card`() = runBlocking {
        val fixture = createFixture(
            startLocal = LocalTime.of(10, 0),
            endLocal = LocalTime.of(11, 30),
            nowLocal = LocalTime.of(10, 20)
        )
        fixture.coordinator.reconcileNow("TEST_BEFORE_DISMISS", forceRescheduleAlarms = true, now = fixture.now)
        assertNotNull(findLiveAlarm(ShadowLiveTask.TICK))

        fixture.coordinator.dismissLiveCourseNotification()

        assertNull(findLiveAlarm(ShadowLiveTask.TICK))
        assertNull(findLiveAlarm(ShadowLiveTask.BOUNDARY))
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assertNull(shadowOf(notificationManager).getNotification(LIVE_NOTIFICATION_ID))
    }

    @Test
    fun `event revision change replaces stale progress chain`() = runBlocking {
        val fixture = createFixture(
            startLocal = LocalTime.of(10, 0),
            endLocal = LocalTime.of(11, 30),
            nowLocal = LocalTime.of(10, 20)
        )
        fixture.coordinator.reconcileNow("TEST_REVISION_BEFORE", forceRescheduleAlarms = true, now = fixture.now)
        val oldRevision = savedIntent(requireLiveAlarm(ShadowLiveTask.TICK))
            .getStringExtra(AndroidAlarmScheduler.EXTRA_EVENT_REVISION)
        assertEquals(fixture.eventRevision, oldRevision)

        fixture.repository.timetableRepository.saveUserCourseEdit(
            fixture.course,
            fixture.rule.copy(rawRoom = "测试楼202")
        )
        fixture.coordinator.reconcileNow("TEST_REVISION_AFTER", forceRescheduleAlarms = true, now = fixture.now)

        val ticks = liveAlarms(ShadowLiveTask.TICK)
        assertEquals(1, ticks.size)
        val newRevision = savedIntent(ticks.single()).getStringExtra(AndroidAlarmScheduler.EXTRA_EVENT_REVISION)
        assertNotNull(newRevision)
        assertNotEquals(oldRevision, newRevision)
    }

    @Test
    fun `process restart boundary fire rereads state and restores progress chain`() = runBlocking {
        val fixture = createFixture(
            startLocal = LocalTime.of(10, 0),
            endLocal = LocalTime.of(11, 30),
            nowLocal = LocalTime.of(9, 50)
        )
        fixture.coordinator.reconcileNow("TEST_PRE_CLASS", forceRescheduleAlarms = true, now = fixture.now)
        val boundaryBefore = requireLiveAlarm(ShadowLiveTask.BOUNDARY)
        val boundaryIntent = savedIntent(boundaryBefore)
        assertEquals(fixture.startAt.toEpochMilli(), boundaryBefore.triggerAtTime)

        // 新建协调器模拟进程被杀后的接收路径；系统侧 boundary PendingIntent 不依赖进程内存。
        val restarted = createCoordinator(fixture.session, fixture.repository)
        restarted.onAlarmFired(
            taskId = ReminderCoordinator.LIVE_COURSE_BOUNDARY_TASK_ID,
            expectedGeneration = 1,
            now = fixture.startAt,
            expectedEventKey = boundaryIntent.getStringExtra(AndroidAlarmScheduler.EXTRA_EVENT_KEY),
            expectedEventRevision = boundaryIntent.getStringExtra(AndroidAlarmScheduler.EXTRA_EVENT_REVISION),
            expectedPolicyRevision = boundaryIntent.getStringExtra(AndroidAlarmScheduler.EXTRA_POLICY_REVISION)
        )

        val restoredTicks = liveAlarms(ShadowLiveTask.TICK)
        assertEquals(1, restoredTicks.size)
        assertEquals(fixture.startAt.plus(Duration.ofMinutes(5)).toEpochMilli(), restoredTicks.single().triggerAtTime)
        val endBoundary = requireLiveAlarm(ShadowLiveTask.BOUNDARY)
        assertEquals(fixture.endAt.toEpochMilli(), endBoundary.triggerAtTime)
    }

    @Test
    fun `frequency change replaces previous tick chain`() = runBlocking {
        val fixture = createFixture(
            startLocal = LocalTime.of(10, 0),
            endLocal = LocalTime.of(11, 30),
            nowLocal = LocalTime.of(10, 20)
        )
        fixture.coordinator.reconcileNow("TEST_FREQUENCY_5", forceRescheduleAlarms = true, now = fixture.now)
        assertEquals(
            fixture.now.plus(Duration.ofMinutes(5)).toEpochMilli(),
            requireLiveAlarm(ShadowLiveTask.TICK).triggerAtTime
        )

        fixture.repository.campusServicesRepository.updateReminderGlobalConfig {
            it.copy(liveProgressRefreshMinutes = 10)
        }
        fixture.coordinator.reconcileNow("TEST_FREQUENCY_10", forceRescheduleAlarms = true, now = fixture.now)

        val ticks = liveAlarms(ShadowLiveTask.TICK)
        assertEquals(1, ticks.size)
        assertEquals(fixture.now.plus(Duration.ofMinutes(10)).toEpochMilli(), ticks.single().triggerAtTime)
        assertEquals(
            "live-progress-frequency-10",
            savedIntent(ticks.single()).getStringExtra(AndroidAlarmScheduler.EXTRA_POLICY_REVISION)
        )
    }

    @Test
    fun wipeRetriesRejectedAlarmCancellationAndKeepsUnrelatedNotifications() = withWipeProfile { session ->
        val fixture = createFixture(LocalTime.of(10, 0), LocalTime.of(11, 30), LocalTime.of(10, 20))
        assertSame(session, fixture.session)
        fixture.coordinator.reconcileNow("TEST_WIPE", forceRescheduleAlarms = true, now = fixture.now)
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val live = checkNotNull(shadowOf(manager).getNotification(LIVE_NOTIFICATION_ID))
        manager.notify("other-profile", LIVE_NOTIFICATION_ID, live)
        val scheduler = AndroidAlarmScheduler(context, AccountBackgroundScope.from(fixture.session))
        var reject = true
        val coordinator = createCoordinator(fixture.session, fixture.repository, object : AlarmScheduler by scheduler {
            override fun cancelForWipe(taskId: String, generation: Int) {
                if (reject && taskId == LiveCourseTicker.TASK_ID) throw java.io.IOException("合成闹钟撤销失败")
                scheduler.cancelForWipe(taskId, generation)
            }
        })
        val wiper = fixture.repository.profileDataWiper
        wiper.onBeforeWipePersonalDataHook = { coordinator.cancelAllActiveAlarmsAndNotifications() }
        assertTrue(runCatching { wiper.wipeAllPersonalData() }.exceptionOrNull() is java.io.IOException)
        assertEquals(ProfileDataWipePhase.FAILED, wiper.wipeState.value.phase)
        assertNull(AccountBackgroundScope.current(context))
        assertTrue(liveAlarms(ShadowLiveTask.TICK).isNotEmpty())
        assertNotNull(shadowOf(manager).getNotification(LIVE_NOTIFICATION_ID))

        reject = false
        assertTrue(wiper.resumePendingWipe())
        assertEquals(ProfileDataWipePhase.SUCCEEDED, wiper.wipeState.value.phase)
        assertTrue(liveAlarms(ShadowLiveTask.TICK).isEmpty())
        assertTrue(liveAlarms(ShadowLiveTask.BOUNDARY).isEmpty())
        assertNull(shadowOf(manager).getNotification(LIVE_NOTIFICATION_ID))
        assertTrue(manager.activeNotifications.any { it.tag == "other-profile" && it.id == LIVE_NOTIFICATION_ID })
    }

    @Test
    fun failedWipeRestartsPeriodicRemindersOnlyAfterSuccessfulRetryAndOnboarding() = withWipeProfile { session ->
        val repo = session.repository
        val services = repo.campusServicesRepository
        services.completeOnboarding()
        val coordinator = createCoordinator(session, repo)
        val wiper = repo.profileDataWiper
        val first = CompletableDeferred<Unit>()
        val resumed = CompletableDeferred<Long>()
        val phases = java.util.concurrent.CopyOnWriteArrayList<ProfileDataWipePhase>()
        var reject = true
        coordinator.initializeWithWork(
            enqueue = {
                phases.add(wiper.wipeState.value.phase)
                if (phases.size == 1) first.complete(Unit) else resumed.complete(wiper.wipeState.value.generation)
            },
            cancel = { if (reject) throw java.io.IOException("合成周期任务取消失败") }
        )
        try {
            withTimeout(10_000L) { first.await() }
            assertTrue(runCatching { wiper.wipeAllPersonalData() }.exceptionOrNull() is java.io.IOException)
            assertEquals(ProfileDataWipePhase.FAILED, wiper.wipeState.value.phase)
            assertNull(AccountBackgroundScope.current(context))
            assertEquals(listOf(ProfileDataWipePhase.IDLE), phases)
            reject = false
            assertTrue(wiper.resumePendingWipe())
            assertEquals(ProfileDataWipePhase.SUCCEEDED, wiper.wipeState.value.phase)
            assertEquals(false, wiper.isConfiguredForShare(wiper.wipeState.value.generation))
            assertNull(services.preferencesFlow.first().lastReminderReconcileEpochMillis)
            assertEquals(1, phases.size)
            services.completeOnboarding()
            assertNotNull(afterRegistrationCommit(repo, resumed).lastReminderReconcileEpochMillis)
            assertEquals(listOf(ProfileDataWipePhase.IDLE, ProfileDataWipePhase.SUCCEEDED), phases)
        } finally {
            coordinator.deactivate()
        }
    }

    @Test
    fun periodicRegistrationRetriesInSameSessionWithoutRepeatingLocalReconciliation() = withWipeProfile { session ->
        val repo = session.repository
        val coordinator = createCoordinator(session, repo)
        val delays = java.util.concurrent.CopyOnWriteArrayList<Long>()
        val attempts = java.util.concurrent.atomic.AtomicInteger()
        val firstWait = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val registered = CompletableDeferred<Long>()
        coordinator.initializeWithWork(
            enqueue = {
                if (attempts.incrementAndGet() <= 2) throw java.io.IOException("合成周期登记失败")
                registered.complete(repo.profileDataWiper.wipeState.value.generation)
            },
            cancel = {},
            waitForRetry = { millis ->
                delays.add(millis)
                firstWait.complete(Unit)
                release.await()
            }
        )
        try {
            withTimeout(10_000L) { firstWait.await() }
            val before = repo.campusServicesRepository.preferencesFlow.first()
            assertNotNull(before.lastReminderReconcileEpochMillis)
            assertTrue(before.reminderDiagnosticLogs.any { "周期提醒登记失败" in it })
            assertEquals(1, attempts.get())
            release.complete(Unit)
            val after = afterRegistrationCommit(repo, registered)
            assertEquals(1, after.reminderDiagnosticLogs.count { "周期提醒已恢复登记" in it })
            assertEquals(listOf(1_000L, 2_000L), delays)
            assertEquals(3, attempts.get())
            assertEquals(before.lastReminderReconcileEpochMillis, after.lastReminderReconcileEpochMillis)
            assertEquals(1, after.reminderDiagnosticLogs.count { "周期提醒登记失败" in it })
            assertTrue(AccountBackgroundScope.from(session).isActive(context))
        } finally {
            coordinator.deactivate()
        }
    }

    @Test
    fun failedLocalReconciliationDoesNotAbortPeriodicRetry() = withWipeProfile { session ->
        val repo = session.repository
        val projections = AtomicInteger()
        val coordinator = coordinatorWithProjection(session) {
            projections.incrementAndGet()
            throw IOException("合成本地补排失败")
        }
        val attempts = AtomicInteger()
        val delays = CopyOnWriteArrayList<Long>()
        val registered = CompletableDeferred<Long>()
        coordinator.initializeWithWork(
            enqueue = {
                if (attempts.incrementAndGet() == 1) throw IOException("合成周期登记失败")
                registered.complete(repo.profileDataWiper.wipeState.value.generation)
            },
            cancel = {},
            waitForRetry = { delays.add(it) }
        )
        try {
            val after = afterRegistrationCommit(repo, registered)
            assertEquals(listOf(1_000L), delays)
            assertEquals(2, attempts.get())
            assertEquals(1, projections.get())
            assertNull(after.lastReminderReconcileEpochMillis)
            assertEquals(1, after.reminderDiagnosticLogs.count { "周期提醒登记失败" in it && "本地提醒补排未完成" in it })
            assertEquals(1, after.reminderDiagnosticLogs.count { "周期提醒已恢复登记" in it })
        } finally {
            coordinator.deactivate()
        }
    }

    @Test
    fun brokenDiagnosticsPreservePeriodicRetryAndNextGenerationRegistration() = withWipeProfile { session ->
        val repo = session.repository
        val wiper = repo.profileDataWiper
        val coordinator = createCoordinator(session, repo)
        val original = wiper.wipeState.value.generation
        val attempts = CopyOnWriteArrayList<Long>()
        val delays = CopyOnWriteArrayList<Long>()
        val messages = CopyOnWriteArrayList<String>()
        val registered = CompletableDeferred<Long>()
        val resumed = CompletableDeferred<Long>()
        coordinator.initializeWithWork(
            enqueue = {
                val generation = wiper.wipeState.value.generation
                attempts.add(generation)
                if (attempts.size == 1) throw IOException("合成周期登记失败")
                if (generation == original) registered.complete(generation) else resumed.complete(generation)
            },
            cancel = {},
            writeDiagnostic = {
                messages.add(it)
                throw IOException("合成诊断写入失败")
            },
            waitForRetry = { delays.add(it) }
        )
        try {
            assertNotNull(afterRegistrationCommit(repo, registered).lastReminderReconcileEpochMillis)
            assertEquals(listOf("周期提醒登记失败，正在自动重试", "周期提醒已恢复登记"), messages)
            // 恢复日志失败也不能结束档案监听，或把登记成功误判为需要继续重试。
            wiper.wipeAllPersonalData()
            val recovered = wiper.wipeState.value.generation
            assertNotEquals(original, recovered)
            repo.campusServicesRepository.completeOnboarding()
            assertNotNull(afterRegistrationCommit(repo, resumed).lastReminderReconcileEpochMillis)
            assertEquals(listOf(original, original, recovered), attempts)
            assertEquals(listOf(1_000L), delays)
            assertEquals(2, messages.size)
        } finally {
            coordinator.deactivate()
        }
    }

    @Test
    fun cancellationDuringEnqueueStopsRegistration() = assertRegistrationCancellation("登记")

    @Test
    fun cancellationDuringLocalReconciliationStopsRegistration() = assertRegistrationCancellation("补排")

    @Test
    fun cancellationDuringDiagnosticWriteStopsRegistration() = assertRegistrationCancellation("诊断")

    @Test
    fun deactivationDuringDiagnosticIoDoesNotStartBackoff() = withWipeProfile { session ->
        val coordinator = createCoordinator(session, session.repository)
        val writing = CompletableDeferred<Job>()
        val delays = CopyOnWriteArrayList<Long>()
        coordinator.initializeWithWork(
            enqueue = { throw IOException("合成周期登记失败") },
            cancel = {},
            writeDiagnostic = {
                writing.complete(currentCoroutineContext().job)
                try {
                    awaitCancellation()
                } catch (cancelled: CancellationException) {
                    throw IOException("模拟底层写入在取消时返回普通异常", cancelled)
                }
            },
            waitForRetry = { delays.add(it) }
        )
        val job = try {
            withTimeout(10_000L) { writing.await() }
        } finally {
            coordinator.deactivate()
        }
        withTimeout(10_000L) { job.join() }
        assertTrue(job.isCancelled)
        assertTrue(delays.isEmpty())
    }

    private fun assertRegistrationCancellation(cancelAt: String) = withWipeProfile { session ->
        val steps = CopyOnWriteArrayList<String>()
        val attempt = CompletableDeferred<Job>()
        fun step(name: String) {
            steps.add(name)
            if (name == cancelAt) throw CancellationException("合成取消")
        }
        val coordinator = coordinatorWithProjection(session) { step("补排") }
        coordinator.initializeWithWork(
            enqueue = {
                attempt.complete(currentCoroutineContext().job)
                step("登记")
                throw IOException("合成周期登记失败")
            },
            cancel = {},
            writeDiagnostic = { step("诊断") },
            waitForRetry = {
                steps.add("退避")
                throw CancellationException("意外进入退避")
            }
        )
        try {
            // 等待本次登记协程实际退出，避免靠短暂观察推断没有发生重试。
            withTimeout(10_000L) {
                val job = attempt.await()
                job.join()
                assertTrue(job.isCancelled)
            }
            val order = listOf("登记", "补排", "诊断")
            assertEquals(order.take(order.indexOf(cancelAt) + 1), steps)
        } finally {
            coordinator.deactivate()
        }
    }

    private fun coordinatorWithProjection(session: ActiveSession, project: () -> Unit): ReminderCoordinator {
        val scope = AccountBackgroundScope.from(session)
        val scheduler = AndroidAlarmScheduler(context, scope) { session.repository.isSessionActive }
        return ReminderCoordinator(context, session.repository, scheduler, scope) { _, _, _ ->
            project()
            emptyList()
        }
    }

    @Test
    fun wipeCancelsPendingRetryAndOnlyNewOnboardingRestartsRegistration() = withWipeProfile { session ->
        val repo = session.repository
        val wiper = repo.profileDataWiper
        val coordinator = createCoordinator(session, repo)
        val attempts = java.util.concurrent.CopyOnWriteArrayList<Long>()
        val waiting = CompletableDeferred<Unit>()
        val cancelled = CompletableDeferred<Unit>()
        val registered = CompletableDeferred<Long>()
        val original = wiper.wipeState.value.generation
        coordinator.initializeWithWork(
            enqueue = {
                val generation = wiper.wipeState.value.generation
                attempts.add(generation)
                if (generation == original || attempts.size == 2) throw java.io.IOException("合成周期登记失败")
                registered.complete(generation)
            },
            cancel = {},
            waitForRetry = {
                if (waiting.complete(Unit)) {
                    try {
                        awaitCancellation()
                    } finally {
                        cancelled.complete(Unit)
                    }
                }
            }
        )
        try {
            withTimeout(10_000L) {
                waiting.await()
                wiper.wipeAllPersonalData()
                cancelled.await()
            }
            val recovered = wiper.wipeState.value
            assertEquals(ProfileDataWipePhase.SUCCEEDED, recovered.phase)
            assertNotEquals(original, recovered.generation)
            assertEquals(listOf(original), attempts)
            assertNull(repo.campusServicesRepository.preferencesFlow.first().lastReminderReconcileEpochMillis)
            repo.campusServicesRepository.completeOnboarding()
            val after = afterRegistrationCommit(repo, registered)
            assertEquals(1, after.reminderDiagnosticLogs.count { "周期提醒已恢复登记" in it })
            assertEquals(listOf(original, recovered.generation, recovered.generation), attempts)
        } finally {
            coordinator.deactivate()
        }
    }

    // 登记回调在档案屏障内先于对账和诊断写入。先等确实发生的成功回调，再通过同世代屏障，
    // 最后取一次持久化快照，避免放行重试后才订阅日志流与写入竞争。保留原十秒总预算。
    private suspend fun afterRegistrationCommit(repo: CampusRepository, registered: CompletableDeferred<Long>) =
        withTimeout(10_000L) {
            val generation = registered.await()
            val wiper = repo.profileDataWiper
            val recovered = wiper.wipeState.value.phase == ProfileDataWipePhase.SUCCEEDED
            val completed = wiper.withProfileDataAccess(generation, requireConfiguration = recovered) { true }
            assertEquals("登记提交前档案已失效", true, completed)
            repo.campusServicesRepository.preferencesFlow.first()
        }

    // 同一进程会复用已绑定的仓库，擦除成功后也会保留成功状态。各擦除用例使用独立档案，
    // 即使中途断言失败，也不让待重试的档案阻断其他用例的通知提交。
    private fun withWipeProfile(block: suspend (ActiveSession) -> Unit) = runBlocking {
        val sessions = AccountSessionCoordinator.getInstance(context)
        val original = sessions.initialize()
        val originalWipe = original.repository.profileDataWiper.wipeState.value
        val profile = sessions.createOfflineProfile(original.school, "提醒擦除测试")
        val isolated = switchProfile(sessions, profile.id)
        try {
            assertNotEquals(original.profileId, isolated.profileId)
            assertSame(isolated, sessions.currentSnapshot())
            assertEquals(ProfileDataWipePhase.IDLE, isolated.repository.profileDataWiper.wipeState.value.phase)
            block(isolated)
        } finally {
            isolated.repository.profileDataWiper.onBeforeWipePersonalDataHook = null
            val restored = switchProfile(sessions, original.profileId)
            assertSame(original.repository, restored.repository)
            assertEquals(originalWipe, restored.repository.profileDataWiper.wipeState.value)
            assertEquals(AccountBackgroundScope.from(restored), AccountBackgroundScope.current(context))
            assertFalse(AccountBackgroundScope.from(isolated).isActive(context))
        }
    }

    // 切换在后台执行，学校网页清理会回到主线程。等待真实切换完成时驱动测试主队列。
    private suspend fun switchProfile(sessions: AccountSessionCoordinator, profileId: String): ActiveSession =
        withTimeout(15_000L) {
            val switching = async { sessions.switchProfile(profileId) }
            val main = shadowOf(Looper.getMainLooper())
            while (!switching.isCompleted) {
                main.idle()
                delay(1L)
            }
            switching.await()
        }

    private suspend fun createFixture(
        startLocal: LocalTime,
        endLocal: LocalTime,
        nowLocal: LocalTime
    ): LiveFixture {
        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        shadowOf(notificationManager).setNotificationsEnabled(true)
        val session = AccountSessionCoordinator.getInstance(context).initialize()
        val repository = session.repository
        repository.campusServicesRepository.updateReminderGlobalConfig {
            it.copy(
                enabled = true,
                classLeadMinutes = 20,
                preciseReminderPreferred = false,
                liveProgressRefreshMinutes = 5
            )
        }

        val startAt = zonedInstant(startLocal)
        val endAt = zonedInstant(endLocal)
        val now = zonedInstant(nowLocal)
        val termId = nextTermId()
        val termStart = TEST_DATE.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        repository.termRepository.ensureTermExistsAndUpdateCalendar(
            termId = termId,
            semesterStart = termStart,
            totalWeeks = 2,
            setCurrent = true
        )
        val course = Course(
            id = "course_live_" + termId,
            name = "实况进度回归课",
            teacher = "测试教师",
            colorArgb = 0xFF053968L,
            source = CourseSource.MANUAL,
            userModified = true
        )
        val rule = CourseScheduleRule(
            id = "rule_live_" + termId,
            courseId = course.id,
            termId = termId,
            weekday = TEST_DATE.dayOfWeek,
            startPeriod = 1,
            endPeriod = 1,
            weeks = setOf(1),
            rawRoom = "测试楼101",
            customStartTime = startLocal,
            customEndTime = endLocal,
            userModified = true
        )
        repository.timetableRepository.saveUserCourseEdit(course, rule)

        val snapshot = repository.timetableRepository.getDirectScheduleDataSnapshot()
        val projected = cn.edu.haut.campus.core.domain.ReminderPlanner.buildWindowEvents(
            now = now,
            term = snapshot.term,
            courses = snapshot.courses,
            rules = snapshot.rules,
            periodTimes = snapshot.periodTimes,
            calendarOverrides = snapshot.calendarOverrides,
            occurrenceOverrides = snapshot.occurrenceOverrides,
            buildings = snapshot.buildings,
            exams = emptyList()
        ).single { it.displayTitle == course.name }
        return LiveFixture(
            session = session,
            repository = repository,
            coordinator = createCoordinator(session, repository),
            now = now,
            startAt = startAt,
            endAt = endAt,
            eventKey = projected.eventKey,
            eventRevision = projected.revision,
            course = course,
            rule = rule
        )
    }

    private fun createCoordinator(
        session: ActiveSession,
        repository: CampusRepository,
        alarmScheduler: AlarmScheduler? = null
    ): ReminderCoordinator {
        val scope = AccountBackgroundScope.from(session)
        val scheduler = alarmScheduler ?: AndroidAlarmScheduler(context, scope) { repository.isSessionActive }
        return ReminderCoordinator(context, repository, scheduler, scope)
    }

    private class FailingTickAlarmScheduler(
        private val delegate: AlarmScheduler
    ) : AlarmScheduler {
        override fun schedule(task: cn.edu.haut.campus.core.model.ReminderTaskDomain, preferExact: Boolean): ScheduleOutcome =
            delegate.schedule(task, preferExact)

        override fun scheduleInexactWindow(
            task: cn.edu.haut.campus.core.model.ReminderTaskDomain,
            windowLengthMs: Long
        ): ScheduleOutcome = ScheduleOutcome.Failed("TEST_TICK_SCHEDULE_UNAVAILABLE")

        override fun cancel(taskId: String, generation: Int) {
            delegate.cancel(taskId, generation)
        }
    }

    private fun zonedInstant(time: LocalTime): Instant =
        ZonedDateTime.of(TEST_DATE, time, HAUT_ZONE_ID).toInstant()

    private enum class ShadowLiveTask(val taskId: String) {
        TICK(LiveCourseTicker.TASK_ID),
        BOUNDARY(ReminderCoordinator.LIVE_COURSE_BOUNDARY_TASK_ID)
    }

    private data class LiveFixture(
        val session: ActiveSession,
        val repository: CampusRepository,
        val coordinator: ReminderCoordinator,
        val now: Instant,
        val startAt: Instant,
        val endAt: Instant,
        val eventKey: String,
        val eventRevision: String,
        val course: Course,
        val rule: CourseScheduleRule
    )

    private fun liveAlarms(kind: ShadowLiveTask): List<ShadowAlarmManager.ScheduledAlarm> {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return shadowOf(alarmManager).scheduledAlarms.filter { alarm ->
            savedIntent(alarm).getStringExtra(AndroidAlarmScheduler.EXTRA_TASK_ID) == kind.taskId
        }
    }

    private fun findLiveAlarm(kind: ShadowLiveTask): ShadowAlarmManager.ScheduledAlarm? =
        liveAlarms(kind).singleOrNull()

    private fun requireLiveAlarm(kind: ShadowLiveTask): ShadowAlarmManager.ScheduledAlarm =
        requireNotNull(findLiveAlarm(kind)) { "missing scheduled alarm for " + kind.taskId }

    private fun savedIntent(alarm: ShadowAlarmManager.ScheduledAlarm) =
        shadowOf(alarm.operation).savedIntent

    companion object {
        private val TEST_DATE: LocalDate = LocalDate.of(2026, 11, 27)
        private const val LIVE_NOTIFICATION_ID = 990102
        private var nextTermYear = 2300

        private fun nextTermId(): String {
            val year = nextTermYear++
            return year.toString() + "-" + (year + 1).toString() + "-1"
        }
    }
}
