package cn.edu.haut.campus

import android.os.Looper
import android.view.Choreographer
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.platform.AndroidUiFrameClock
import androidx.compose.ui.platform.InfiniteAnimationPolicy
import androidx.compose.ui.platform.WindowRecomposerFactory
import androidx.compose.ui.platform.WindowRecomposerPolicy
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.test.core.app.ActivityScenario
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.database.ProfileDataWipePhase
import cn.edu.haut.campus.core.database.ProfileDataWipeState
import cn.edu.haut.campus.core.designsystem.UiDesignStyle
import cn.edu.haut.campus.core.model.XiaxiaMix
import cn.edu.haut.campus.core.reminder.ReminderCoordinator
import cn.edu.haut.campus.core.reminder.focus.FocusCoordinator
import java.io.IOException
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/** 启动真实宿主，仅对合成离线档案的前台偏好收集控制发射时序。 */
@OptIn(ExperimentalComposeUiApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [36], qualifiers = "w411dp-h1000dp-xhdpi",
    application = DegreeNavigationTestApplication::class,
    shadows = [OfflineSandboxStartupContent::class]
)
class RootPreferencesRecoveryTest {
    private lateinit var sessions: AccountSessionCoordinator
    private lateinit var active: ActiveSession
    private val reads = mutableListOf<Channel<AppPreferencesState>>()
    private var collecting = 0
    private val welcome = "onboarding_step_progress"
    private val failure = "无法读取当前档案的偏好设置"
    private val first = AppPreferencesState(
        uiDesignStyle = UiDesignStyle.CREAM_PASTEL.key,
        customWallpaperPath = "合成壁纸",
        autoCheckUpdateEnabled = false,
        xiaxia = XiaxiaMix(reduced = true)
    )
    private val second = first.copy(uiDesignStyle = UiDesignStyle.FRESH_BREEZE.key, customWallpaperPath = null)

    @Before
    fun prepare() {
        sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        val school = local { sessions.initialize().school }
        sessions.registerLifecycleHook("root_preferences_fixture", beforeSwitch = {}, afterSwitch = { session ->
            val services = session.repository.campusServicesRepository
            val original = services.preferencesFlow
            val controlled = flow {
                if (Looper.myLooper() != Looper.getMainLooper()) {
                    emitAll(original)
                    return@flow
                }
                val input = Channel<AppPreferencesState>(Channel.UNLIMITED)
                reads.add(input)
                collecting++
                try {
                    for (prefs in input) emit(prefs)
                } finally {
                    collecting--
                    input.cancel()
                }
            }
            ReflectionHelpers.setField(services, "preferencesFlow", controlled)
        })
        active = local { sessions.switchProfile(sessions.createOfflineProfile(school, "偏好甲").id) }
    }

    @After
    fun finish() {
        try {
            local {
                try {
                    FocusCoordinator.deactivateCurrent()
                } finally {
                    ReminderCoordinator.deactivateCurrent()
                }
            }
        } finally {
            ReflectionHelpers.setStaticField(AccountSessionCoordinator::class.java, "instance", null)
        }
    }

    @Test
    fun firstReadFailureWaitsForOneManualRetryAndRejectsStaleClicks() = host {
        reads.single().close(IOException("合成读异常"))
        requireFailure()
        val oldRetry = captureClick("重试")
        oldRetry()
        oldRetry()
        requireLoading()
        assertEquals(2, reads.size)
        reads.last().close(IOException())
        requireFailure()
        oldRetry()
        pump()
        assertEquals(2, reads.size)
        clickExact("重试")
        requireLoading()
        assertEquals(3, reads.size)
        deliver(second)
        checkTheme(second)
    }

    @Test
    fun updateFailureDropsMountedContentUntilFreshPreferencesArrive() = host {
        deliver(first)
        requireTestTag(welcome)
        reads.first().close(IOException("合成读异常"))
        requireFailure()
        clickExact("重试")
        requireLoading()
        deliver(second)
        checkTheme(second)
    }

    @Test
    fun onboardingUsesRootSnapshotAndItsUpdatesWithoutAnotherCollector() = host {
        deliver(first)
        checkTheme(first)
        assertEquals(1, reads.size)
        deliver(second)
        checkStyle(second)
        assertEquals(1, reads.size)
        assertEquals(1, collecting)
    }

    @Test
    fun cancelledReadDoesNotReportFailureOrRetry() = host {
        reads.single().close(CancellationException())
        requireLoading()
        assertEquals(0, collecting)
        assertEquals(1, reads.size)
    }

    @Test
    fun switchedProfileRejectsOldRetryDuringItsOwnFailure() = host {
        reads.single().close(IOException())
        requireFailure()
        val retryA = captureClick("重试")
        local { sessions.switchProfile(sessions.createOfflineProfile(active.school, "偏好乙").id) }
        requireLoading()
        reads.last().close(IOException())
        requireFailure()
        retryA()
        pump()
        assertEquals(2, reads.size)
        clickExact("重试")
        deliver(second)
        checkTheme(second)
    }

    @Test
    fun switchingWhileMountedCancelsOldReadBeforeNewProfileAppears() = host {
        deliver(first)
        requireTestTag(welcome)
        local { sessions.switchProfile(sessions.createOfflineProfile(active.school, "偏好乙").id) }
        requireLoading()
        assertFalse(reads.first().trySend(first).isSuccess)
        assertEquals(1, collecting)
        deliver(second)
        checkTheme(second)
    }

    @Test
    fun mountedWipeKeepsOwnerEvenWhenReadFailsThenRequiresFreshSnapshot() = host {
        deliver(first)
        requireTestTag(welcome)
        val wipe = wipeState()
        val next = wipe.value.generation + 1
        wipe.value = ProfileDataWipeState(next, ProfileDataWipePhase.WIPING)
        pump()
        reads.first().close(IOException())
        pump()
        assertTrue(hasTestTag(welcome))
        assertFalse(hasText(failure))
        wipe.value = ProfileDataWipeState(next, ProfileDataWipePhase.SUCCEEDED)
        requireLoading()
        assertEquals(2, reads.size)
        deliver(second)
        checkTheme(second)
    }

    @Test
    fun pendingWipeTakesPriorityOverPreferenceRetry() = host {
        reads.single().close(IOException())
        requireFailure()
        val oldRetry = captureClick("重试")
        val wipe = wipeState()
        wipe.value = ProfileDataWipeState(wipe.value.generation + 1, ProfileDataWipePhase.FAILED)
        oldRetry()
        requireText("本机数据清除未完成")
        oldRetry()
        pump()
        assertEquals(1, reads.size)
        assertFalse(hasText(failure))
        assertFalse(hasTestTag(welcome))
    }

    // 只驱动宿主读取的屏障状态，不执行实际清除。
    private fun wipeState(): MutableStateFlow<ProfileDataWipeState> =
        ReflectionHelpers.getField(active.repository.profileDataWiper, "mutableWipeState")

    @OptIn(InternalComposeUiApi::class)
    private fun host(block: ComposeSemanticsHarness.() -> Unit) {
        // 受控首读会停在加载页，只暂停无限动画，避免窗口启动被进度指示器占满。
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
            app.requireLoading()
            assertEquals(1, reads.size)
            app.block()
        }
        assertEquals(0, collecting)
    }

    private fun ComposeSemanticsHarness.requireLoading() {
        requireText("正在加载")
        assertFalse(hasText(failure))
        assertFalse(hasText("重试"))
        assertNoContent()
    }

    private fun ComposeSemanticsHarness.requireFailure() {
        requireText(failure)
        requireText("重试")
        assertFalse(hasText("合成读异常"))
        assertEquals(0, collecting)
        assertNoContent()
    }

    private fun ComposeSemanticsHarness.assertNoContent() {
        assertFalse(hasTestTag(welcome))
        assertFalse(hasTestTag(PrimaryBottomTab.TODAY.dockTestTag))
    }

    private fun ComposeSemanticsHarness.deliver(prefs: AppPreferencesState) {
        assertTrue(reads.last().trySend(prefs).isSuccess)
        pump()
    }

    private fun ComposeSemanticsHarness.checkTheme(prefs: AppPreferencesState) {
        requireTestTag("onboarding_next_button")
        clickTestTag("onboarding_next_button")
        checkStyle(prefs)
    }

    private fun ComposeSemanticsHarness.checkStyle(prefs: AppPreferencesState) {
        val tag = "onboarding_style_" + prefs.uiDesignStyle
        requireTestTag(tag)
        val selected = nodes().single { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
        assertEquals(true, selected.config.getOrNull(SemanticsProperties.Selected))
        // 外观来自根主题，壁纸滑杆取决于引导页实际拿到的偏好，二者应同步更新。
        assertEquals(if (prefs.customWallpaperPath == null) 0 else 2,
            nodes().count { it.config.contains(SemanticsActions.SetProgress) })
    }

    private fun <T> local(block: suspend () -> T): T {
        val worker = CompletableFuture.supplyAsync { runBlocking { withTimeout(20_000) { block() } } }
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(21)
        while (!worker.isDone && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        return worker.get(100, TimeUnit.MILLISECONDS)
    }
}
