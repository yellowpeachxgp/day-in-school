package cn.edu.haut.campus.core.inbox.android

import android.os.Looper
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.inboxDatabase
import cn.edu.haut.campus.core.inbox.StudyStatus
import cn.edu.haut.campus.core.reminder.AccountBackgroundScope
import cn.edu.haut.campus.core.vault.VaultRuntimeInstaller
import java.time.Instant
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = InboxWorkTestApplication::class)
class StudySubscriptionTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val sessions get() = AccountSessionCoordinator.getInstance(context)
    private val assignment = "课程：代数|作业：矩阵|状态：待提交|截止：2026-12-17 09:00"
    private val course = "课程：写作|进度：60%|截止：2026-12-17 10:00"
    private var time = Instant.parse("2026-12-16T00:00:00Z")
    private val jobs = Queue()

    private class Queue : StudyReminderPort {
        var permitted = true
        var count = 0
        var failCancel = false
        val active = mutableListOf<StudyAlarm>()
        override fun allowed() = permitted
        override fun pending() = active.toList()
        override fun enqueue(revision: UUID, minutes: Int, delayMs: Long) {
            check(delayMs > 0)
            cancel(revision)
            active += StudyAlarm(UUID.randomUUID(), revision, minutes)
        }
        override fun cancel(revision: UUID) {
            check(!failCancel)
            active.removeAll { it.revision == revision }
        }
        override suspend fun clear() = active.clear()
        override fun post(revision: UUID) {
            count++
        }
    }

    private suspend fun active(): ActiveSession {
        VaultRuntimeInstaller.install()
        InboxRuntime.deactivateCurrent()
        val initial = sessions.initialize()
        val profile = sessions.createOfflineProfile(initial.school, "学习通回归")
        val session = switch(profile.id)
        session.repository.campusServicesRepository.completeOnboarding()
        return session
    }

    private suspend fun switch(id: String): ActiveSession = coroutineScope {
        val switched = async(Dispatchers.IO) { sessions.switchProfile(id) }
        withTimeout(20_000) {
            while (!switched.isCompleted) {
                Shadows.shadowOf(Looper.getMainLooper()).idle()
                delay(10)
            }
            switched.await()
        }
    }

    private fun board(session: ActiveSession) = StudySubscription(
        InboxRuntime.bind(context, session), session.repository.inboxDatabase, jobs, { time }
    )

    @Test
    fun 本人确认前零写入且重开后重复不增项过期预览不能覆盖() = runBlocking {
        val session = active()
        val store = board(session)
        val count = session.repository.inboxDatabase.vaultDao().countBlobStore()
        assertEquals(2, store.preview("$assignment\n\n$course").size)
        assertEquals(count, session.repository.inboxDatabase.vaultDao().countBlobStore())
        store.confirm(0, emptyList(), "$assignment\n\n$course")
        val first = board(session).read(0)
        assertEquals(2, first.records.size)
        assertTrue(first.scheduled.isEmpty())
        store.confirm(0, first.records, course)
        assertEquals(first, store.read(0))
        assertEquals(count + 1, session.repository.inboxDatabase.vaultDao().countBlobStore())
        store.confirm(0, first.records, assignment.replace("待提交", "已提交"))
        assertTrue(runCatching { store.confirm(0, first.records, assignment) }.isFailure)
        val changed = store.read(0)
        assertEquals(StudyStatus.SUBMITTED, changed.records.first().task.status)
        assertEquals(first.records.last(), changed.records.last())
        store.unsubscribe(0, changed.records)
        assertTrue(store.read(0).records.isEmpty())
        assertEquals(count, session.repository.inboxDatabase.vaultDao().countBlobStore())
    }

    @Test
    fun 仅在有效窗口投递一次且重新安排会废弃旧任务() = runBlocking {
        val store = board(active())
        store.confirm(0, emptyList(), assignment)
        val record = store.read(0).records.single()
        jobs.permitted = false
        assertTrue(runCatching { store.setReminder(0, record.revision, 60) }.isFailure)
        jobs.permitted = true
        store.setReminder(0, record.revision, 60)
        val old = jobs.active.single()
        store.setReminder(0, record.revision, 10)
        val alarm = jobs.active.single()
        assertEquals(10, store.read(0).scheduled[record.revision])
        assertFalse(store.deliver(0, alarm.id))
        time = checkNotNull(record.task.deadline).minusSeconds(600)
        assertTrue(store.deliver(0, old.id))
        assertEquals(0, jobs.count)
        assertTrue(store.deliver(0, alarm.id))
        assertTrue(store.deliver(0, alarm.id))
        assertEquals(1, jobs.count)
    }

    @Test
    fun 过期撤权取消与改期后旧任务全部静默() = runBlocking {
        val store = board(active())
        store.confirm(0, emptyList(), course)
        val rows = store.read(0).records
        val record = rows.single()
        store.setReminder(0, record.revision, 10)
        val cancelled = jobs.active.single()
        store.setReminder(0, record.revision, null)
        assertTrue(jobs.active.isEmpty())
        store.setReminder(0, record.revision, 10)
        val current = jobs.active.single()
        val deadline = checkNotNull(record.task.deadline)
        time = deadline
        assertTrue(store.deliver(0, current.id))
        time = deadline.minusSeconds(300)
        assertTrue(store.deliver(0, cancelled.id))
        jobs.permitted = false
        assertTrue(store.deliver(0, current.id))
        jobs.permitted = true
        jobs.failCancel = true
        assertTrue(runCatching { store.confirm(0, rows, course.replace("10:00", "12:00")) }.isFailure)
        assertTrue(store.deliver(0, current.id))
        assertEquals(0, jobs.count)
        assertEquals(deadline.plusSeconds(7200), store.read(0).records.single().task.deadline)
    }

    @Test
    fun 真实队列切档与擦除完成后立即没有待执行提醒() = runBlocking {
        val original = active()
        InboxRuntime.bind(context, original)
        val beforeSwitch = AndroidStudyReminders(context, AccountBackgroundScope.from(original))
        suspend fun enqueue(queue: AndroidStudyReminders) = withContext(Dispatchers.IO) {
            queue.enqueue(UUID.randomUUID(), 60, 3_600_000L)
            assertEquals(1, queue.pending().size)
        }
        enqueue(beforeSwitch)
        val other = switch(sessions.createOfflineProfile(original.school, "队列隔离").id)
        withContext(Dispatchers.IO) { assertTrue(beforeSwitch.pending().isEmpty()) }
        val runtime = InboxRuntime.bind(context, other)
        other.repository.campusServicesRepository.completeOnboarding()
        val queue = AndroidStudyReminders(context, AccountBackgroundScope.from(other))
        val service = StudySubscription(runtime, other.repository.inboxDatabase, queue, { time })
        service.confirm(0, emptyList(), course)
        val revision = service.read(0).records.single().revision
        service.setReminder(0, revision, 60)
        assertEquals(mapOf(revision to 60), service.read(0).scheduled)
        other.repository.profileDataWiper.wipeAllPersonalData()
        withContext(Dispatchers.IO) { assertTrue(queue.pending().isEmpty()) }
        assertEquals(0, other.repository.inboxDatabase.vaultDao().countBlobStore())
    }

    @Test
    fun 切档隔离且擦除重配不能复活() = runBlocking {
        val session = active()
        val old = board(session)
        old.confirm(0, emptyList(), course)
        old.setReminder(0, old.read(0).records.single().revision, 60)
        val alarm = jobs.active.single()
        val other = switch(sessions.createOfflineProfile(session.school, "另一档案").id)
        other.repository.campusServicesRepository.completeOnboarding()
        assertTrue(board(other).read(0).records.isEmpty())
        assertTrue(runCatching { old.deliver(0, alarm.id) }.isFailure)
        val restored = switch(session.profileId)
        val store = board(restored)
        assertEquals(1, store.read(0).records.size)
        restored.repository.profileDataWiper.wipeAllPersonalData()
        assertEquals(0, restored.repository.inboxDatabase.vaultDao().countBlobStore())
        restored.repository.campusServicesRepository.completeOnboarding()
        assertTrue(runCatching { store.read(0) }.isFailure)
        val generation = restored.repository.profileDataWiper.wipeState.value.generation
        assertTrue(store.read(generation).records.isEmpty())
        assertTrue(store.deliver(generation, alarm.id))
        assertEquals(0, jobs.count)
    }
}
