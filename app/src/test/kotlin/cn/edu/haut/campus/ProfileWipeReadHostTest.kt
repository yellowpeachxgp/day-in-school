package cn.edu.haut.campus

import android.os.Looper
import android.view.Choreographer
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.platform.AndroidUiFrameClock
import androidx.compose.ui.platform.InfiniteAnimationPolicy
import androidx.compose.ui.platform.WindowRecomposerFactory
import androidx.compose.ui.platform.WindowRecomposerPolicy
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.test.core.app.ActivityScenario
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.database.ProfileDataWipePhase
import cn.edu.haut.campus.core.model.XiaxiaMix
import cn.edu.haut.campus.core.reminder.ReminderCoordinator
import cn.edu.haut.campus.core.reminder.focus.FocusCoordinator
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/** 真实主窗口和设置分区。只从清除器或根恢复页发起，不进入会清会话的设置确认按钮。 */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [36], qualifiers = "w411dp-h1000dp-xhdpi",
    application = DegreeNavigationTestApplication::class,
    shadows = [
        OfflineWipeSteps::class, OfflineSchoolSwitch::class, OfflineSeatSwitch::class,
        OfflineBrowserRestore::class, OfflineParcelAccounts::class, OfflineCloudStartup::class,
        OfflineCampusStartup::class, OfflineSandboxStartupContent::class, OfflineSettingsReleaseCheck::class,
        OfflineWidgetRefresh::class, OfflineLauncherAlias::class, OfflineFocusChannel::class,
        OfflineFocusLifecycle::class, OfflineReminderLifecycle::class, OfflinePrivacyWrites::class
    ]
)
class ProfileWipeReadHostTest {
    private lateinit var sessions: AccountSessionCoordinator
    private lateinit var active: ActiveSession
    private lateinit var sandbox: OfflineProfileWipe
    private val wipe get() = sandbox.wiper.wipeState.value
    private val ready = AppPreferencesState(
        hasCompletedOnboarding = true, autoSyncEnabled = false, autoCheckUpdateEnabled = false,
        gpaPrivacyShieldEnabled = false, xiaxia = XiaxiaMix(reduced = true)
    )
    private val welcome = ready.copy(hasCompletedOnboarding = false)
    private val profile = PrimaryBottomTab.PROFILE.dockTestTag
    private val rootError = "无法读取当前档案的偏好设置"
    private val dataError = "数据偏好读取失败"
    private val pending = "本机数据清除未完成"
    private val busy = "正在清除本机数据"
    private val reads = mutableListOf<Read>()
    private var bypassToday = false

    private class Read {
        val input = Channel<AppPreferencesState>(Channel.UNLIMITED)
        var delivered = 0
        var finished = false

        fun send(prefs: AppPreferencesState) = assertTrue(input.trySend(prefs).isSuccess)
        fun end(error: Throwable) = assertTrue(input.close(error))
    }

    @Before
    fun prepare() {
        OfflineWidgetRefresh.reset()
        OfflinePrivacyWrites.requests.clear()
        sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        active = runBlocking {
            withTimeout(30_000) {
                val task = async(Dispatchers.IO) {
                    val initial = sessions.initialize()
                    val fresh = sessions.createOfflineProfile(initial.school, "合成清除读取")
                    check(fresh.id != initial.profileId)
                    sessions.switchProfile(fresh.id)
                }
                while (!task.isCompleted) {
                    shadowOf(Looper.getMainLooper()).idle()
                    yield()
                }
                task.await()
            }
        }
        sandbox = OfflineProfileWipe(active)
        val services = active.repository.campusServicesRepository
        val original = services.preferencesFlow
        val controlled = flow {
            if (Looper.myLooper() != Looper.getMainLooper() || bypassToday) {
                emitAll(original)
                return@flow
            }
            val read = Read()
            reads.add(read)
            try {
                for (prefs in read.input) {
                    emit(prefs)
                    read.delivered++
                }
            } finally {
                read.finished = true
                read.input.cancel()
            }
        }
        ReflectionHelpers.setField(services, "preferencesFlow", controlled)
    }

    @After
    fun finish() {
        if (::sandbox.isInitialized) sandbox.close()
        runBlocking {
            FocusCoordinator.deactivateCurrent()
            ReminderCoordinator.deactivateCurrent()
        }
        ReflectionHelpers.setStaticField(AccountSessionCoordinator::class.java, "instance", null)
    }

    private fun host(block: ComposeSemanticsHarness.() -> Unit) {
        val policy = object : InfiniteAnimationPolicy {
            override suspend fun <R> onInfiniteOperation(block: suspend () -> R): R = awaitCancellation()
        }
        val factory = WindowRecomposerFactory { view ->
            view.createLifecycleAwareWindowRecomposer(
                Dispatchers.Main + AndroidUiFrameClock(Choreographer.getInstance()) + policy
            )
        }
        WindowRecomposerPolicy.withFactory(factory) {
            ComposeSemanticsHarness.attach(ActivityScenario.launch(MainActivity::class.java))
        }.use { app ->
            app.requireText("正在加载")
            assertEquals(1, reads.size)
            app.block()
        }
        assertTrue(reads.all { it.finished })
        assertEquals(0, OfflineWidgetRefresh.settings)
        assertEquals(0, OfflineWidgetRefresh.unknown)
    }

    /** 初次清除由测试持有作业。未推进组合帧时就可以重放旧回调。 */
    private fun ComposeSemanticsHarness.interrupt(
        cancel: Boolean,
        whilePaused: ComposeSemanticsHarness.() -> Unit
    ) {
        val before = wipe.generation
        val pause = sandbox.next()
        var failure: IOException? = null
        val job = CoroutineScope(Dispatchers.Main.immediate).launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                sandbox.wiper.wipeAllPersonalData()
            } catch (error: IOException) {
                failure = error
            }
        }
        try {
            assertTrue(pause.reached.isCompleted && job.isActive)
            assertEquals(1, sandbox.cacheSteps)
            assertEquals(ProfileDataWipePhase.WIPING, wipe.phase)
            assertEquals(before + 1, wipe.generation)
            assertTrue(sessions.currentSnapshot() == null)
            whilePaused()
            assertTrue(job.isActive)
            if (cancel) job.cancel() else pause.release.completeExceptionally(IOException("合成钩子异常"))
            requireText(pending)
            assertTrue(job.isCompleted)
            assertEquals(cancel, job.isCancelled)
            assertEquals(!cancel, failure != null)
            assertEquals(if (cancel) ProfileDataWipePhase.CANCELLED else ProfileDataWipePhase.FAILED, wipe.phase)
            assertEquals(before + 1, wipe.generation)
            assertTrue(sessions.currentSnapshot() == null)
            assertTrue(reads.all { it.finished })
            assertFalse(hasText("合成钩子异常"))
            assertFalse(hasText(rootError))
            assertFalse(hasText(dataError))
            assertFalse(hasTestTag(profile))
            assertEquals(0, sandbox.journal.localSteps)
            assertEquals(0, sandbox.journal.resets)
        } finally {
            job.cancel()
        }
    }

    /** 第二次从真实根恢复页重试。成功由清除器发布，页面必须先等一份新快照。 */
    private fun ComposeSemanticsHarness.recover(stale: (() -> Boolean)? = null) {
        val previous = wipe.generation
        val count = reads.size
        stale?.invoke()
        val retry = captureClick("重试")
        val pause = sandbox.next()
        assertTrue(retry())
        requireText(busy)
        assertTrue(pause.reached.isCompleted)
        assertEquals(2, sandbox.cacheSteps)
        assertEquals(previous + 1, wipe.generation)
        assertFalse(hasText("重试"))
        stale?.invoke()
        pump()
        assertEquals(count, reads.size)
        assertTrue(pause.release.complete(Unit))
        requireText("正在加载")
        assertEquals(ProfileDataWipePhase.SUCCEEDED, wipe.phase)
        assertEquals(previous + 1, wipe.generation)
        assertSame(active, sessions.currentSnapshot())
        assertEquals(1, sandbox.journal.localSteps)
        assertEquals(1, sandbox.journal.resets)
        retry()
        stale?.invoke()
        pump()
        assertEquals(count + 1, reads.size)
        assertEquals(2, sandbox.cacheSteps)
        assertFalse(hasTestTag(profile))
        assertFalse(hasTestTag("onboarding_step_progress"))
        assertFalse(hasText(pending))
    }

    @Test
    fun rootRetryIsStaleBeforeFirstWipeFrameAndAfterRecovery() = host {
        reads.single().end(IOException())
        requireText(rootError)
        val oldRetry = captureClick("重试")
        interrupt(cancel = false) {
            oldRetry()
            requireText(busy)
            assertFalse(hasText(rootError))
            assertEquals(1, reads.size)
        }
        recover(oldRetry)
        reads.last().end(IOException())
        requireText(rootError)
        oldRetry()
        pump()
        assertEquals(2, reads.size)
        clickExact("重试")
        assertEquals(3, reads.size)
        reads.last().send(welcome)
        requireTestTag("onboarding_step_progress")
    }

    @Test
    fun cancellationWhileRootIsLoadingRejectsLateSnapshot() = host {
        val first = reads.single()
        interrupt(cancel = true) {
            first.send(ready)
            requireText(busy)
            assertEquals(1, first.delivered)
            assertFalse(hasTestTag(profile))
            assertTrue(first.finished)
        }
        recover()
        reads.last().send(welcome)
        requireTestTag("onboarding_step_progress")
    }

    /** 今日页使用合成档案自身的偏好。只控制根和设置的前台订阅。 */
    private fun ComposeSemanticsHarness.openData(fail: Boolean): Read {
        val start = reads.size
        bypassToday = true
        try {
            reads.last().send(ready)
            requireTestTag(profile)
        } finally {
            bypassToday = false
        }
        assertTrue(clickTestTag(profile))
        requireTestTag("settings_root_settings_button")
        assertTrue(clickTestTag("settings_root_settings_button"))
        requireTestTag("settings_root_back_button")
        val sections = reads.drop(start)
        assertEquals("更新、首页、教务、主题、数据、网络", 6, sections.size)
        val data = sections[4]
        sections.forEach {
            if (it === data && fail) it.end(IOException()) else it.send(ready)
        }
        requireText(if (fail) dataError else "清除个人数据")
        return data
    }

    @Test
    fun successfulWipeReplacesLiveReadersAndRejectsOldPrivacyClick() = host {
        val root = reads.single()
        val data = openData(fail = false)
        scrollToPrivacy()
        val stale = privacyClick(checked = false)
        val previous = wipe.generation
        val pause = sandbox.next()
        val job = CoroutineScope(Dispatchers.Main.immediate).launch(start = CoroutineStart.UNDISPATCHED) {
            sandbox.wiper.wipeAllPersonalData()
        }
        try {
            assertTrue(pause.reached.isCompleted)
            assertEquals(ProfileDataWipePhase.WIPING, wipe.phase)
            assertTrue(stale())
            pump()
            assertTrue(hasText("清除个人数据"))
            assertFalse(root.finished || data.finished)
            assertTrue(OfflinePrivacyWrites.requests.isEmpty())
            assertTrue(pause.release.complete(Unit))
            requireText("正在加载")
            assertTrue(job.isCompleted && !job.isCancelled)
            assertEquals(ProfileDataWipePhase.SUCCEEDED, wipe.phase)
            assertEquals(previous + 1, wipe.generation)
            assertEquals(1, sandbox.cacheSteps)
            assertEquals(1, sandbox.journal.localSteps)
            assertEquals(1, sandbox.journal.resets)
            assertSame(active, sessions.currentSnapshot())
            assertTrue(root.finished && data.finished)
            assertTrue(root.input.trySend(welcome).isFailure)
            assertTrue(data.input.trySend(ready).isFailure)
            assertFalse(hasTestTag(profile))
            // 主题可能在成功与卸载之间短暂重订阅。只允许根的那条新读取继续存活。
            assertSame(reads.last(), reads.single { !it.finished })
            openData(fail = false)
            scrollToPrivacy()
            stale()
            pump()
            assertTrue(OfflinePrivacyWrites.requests.isEmpty())
            assertTrue(privacyClick(checked = false).invoke())
            pump()
            assertEquals(listOf(true), OfflinePrivacyWrites.requests)
        } finally {
            job.cancel()
        }
    }

    @Test
    fun mountedReadersIgnoreLateValuesAndFailuresUntilWipeFails() = host {
        val root = reads.single()
        val data = openData(fail = false)
        scrollToPrivacy()
        privacyClick(checked = false)
        interrupt(cancel = false) {
            root.send(welcome)
            data.send(ready.copy(gpaPrivacyShieldEnabled = true))
            pump()
            assertEquals(2, root.delivered)
            assertEquals(2, data.delivered)
            privacyClick(checked = false)
            root.end(IOException())
            data.end(IOException())
            pump()
            assertTrue(root.finished && data.finished)
            assertTrue(hasTestTag("settings_root_back_button"))
            assertTrue(hasText("清除个人数据"))
            assertFalse(hasText(busy))
            assertFalse(hasText(rootError))
            assertFalse(hasText(dataError))
            assertEquals(7, reads.size)
        }
        recover()
        openData(fail = false)
        scrollToPrivacy()
        privacyClick(checked = false)
    }

    @Test
    fun cancelledWipeKeepsMountedDataErrorButInvalidatesItsRetry() = host {
        openData(fail = true)
        val oldRetry = captureClick("重试")
        interrupt(cancel = true) {
            oldRetry()
            pump()
            oldRetry()
            pump()
            assertTrue(hasTestTag("settings_root_back_button"))
            assertTrue(hasText(dataError))
            assertEquals(7, reads.size)
        }
        recover(oldRetry)
        openData(fail = true)
        val count = reads.size
        oldRetry()
        pump()
        assertEquals(count, reads.size)
        assertTrue(hasText(dataError))
        clickExact("重试")
        assertEquals(count + 1, reads.size)
        reads.last().send(ready)
        requireText("清除个人数据")
        assertFalse(hasText(dataError))
    }
}
