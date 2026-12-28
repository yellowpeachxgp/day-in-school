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
import cn.edu.haut.campus.core.academic.GitHubReleaseUpdater
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.database.ProfileDataWipePhase
import cn.edu.haut.campus.core.database.ProfileDataWipeState
import cn.edu.haut.campus.core.designsystem.UiDesignStyle
import cn.edu.haut.campus.core.model.XiaxiaMix
import cn.edu.haut.campus.core.model.NetworkProxyConfig
import cn.edu.haut.campus.core.reminder.ReminderCoordinator
import cn.edu.haut.campus.core.reminder.focus.FocusCoordinator
import java.io.IOException
import java.net.HttpURLConnection
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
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
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.util.ReflectionHelpers

/** 启动真实宿主，仅对合成离线档案的前台偏好收集控制发射时序。 */
@OptIn(ExperimentalComposeUiApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [36], qualifiers = "w411dp-h1000dp-xhdpi",
    application = DegreeNavigationTestApplication::class,
    shadows = [OfflineSandboxStartupContent::class, OfflineSettingsReleaseCheck::class, OfflineWidgetRefresh::class]
)
class RootPreferencesRecoveryTest {
    private lateinit var sessions: AccountSessionCoordinator
    private lateinit var active: ActiveSession
    private val reads = mutableListOf<Channel<AppPreferencesState>>()
    private val readJobs = mutableListOf<Job>()
    private var collecting = 0
    private var bypassOtherReads = false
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
        OfflineWidgetRefresh.requests = 0
        sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        val school = local { sessions.initialize().school }
        sessions.registerLifecycleHook("root_preferences_fixture", beforeSwitch = {}, afterSwitch = { session ->
            val services = session.repository.campusServicesRepository
            val original = services.preferencesFlow
            val controlled = flow {
                if (Looper.myLooper() != Looper.getMainLooper() || bypassOtherReads) {
                    emitAll(original)
                    return@flow
                }
                val input = Channel<AppPreferencesState>(Channel.UNLIMITED)
                reads.add(input)
                readJobs.add(currentCoroutineContext().job)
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

    // 先让今日页正常读取，只在“我的”和系统设置实际挂载时接管新增的前台订阅。
    private val mounted = second.copy(hasCompletedOnboarding = true, autoSyncEnabled = false)
    private val settings = "settings_root_settings_button"
    private val sectionFailure = "偏好读取失败"
    private val profile = PrimaryBottomTab.PROFILE.dockTestTag

    private fun ComposeSemanticsHarness.openSettings(homeOnly: Boolean = false) {
        bypassOtherReads = true
        deliver(mounted)
        requireTestTag(profile)
        bypassOtherReads = false
        clickTestTag(profile)
        requireTestTag(settings)
        assertEquals("根、更新、首页", 3, reads.size)
        if (!homeOnly) {
            clickTestTag(settings)
            requireTestTag("settings_root_back_button")
            assertEquals("另有教务、数据、网络和主题", 7, reads.size)
        }
    }

    // 顺序来自 SettingsScreen 的挂载顺序。第四个子订阅属于已有独立恢复逻辑的主题。
    private enum class Section(val index: Int) { UPDATE(1), HOME(2), ACADEMIC(3), DATA(5), NETWORK(6) }

    private fun ComposeSemanticsHarness.contentVisible(section: Section) = when (section) {
        Section.UPDATE -> hasText("启动时自动检查更新")
        Section.HOME -> hasTestTag("settings_home_account_banner")
        Section.ACADEMIC -> hasTestTag("settings_academic_ready_body")
        Section.DATA -> hasText("清除个人数据")
        Section.NETWORK -> hasText("直连模式")
    }

    private fun checkSection(section: Section, initial: Boolean) = host {
        val services = active.repository.campusServicesRepository
        val proxy = mounted.networkProxyConfig.copy(autoFallbackMirror = false)
        local { services.updateNetworkProxyConfig(proxy) }
        openSettings(homeOnly = section == Section.HOME)
        val target = reads[section.index]
        val size = reads.size
        reads.drop(1).filterNot { initial && it === target }.forEach {
            assertTrue(it.trySend(mounted.copy(networkProxyConfig = proxy)).isSuccess)
        }
        pump()
        val stale = if (!initial && section == Section.NETWORK) {
            val label = nodes().single { node ->
                node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "直连模式" } == true
            }
            generateSequence(label) { it.parent }
                .firstNotNullOf { it.config.getOrNull(SemanticsActions.OnClick)?.action }
        } else null
        if (!initial) assertTrue("异常前分区应已可用", contentVisible(section))
        assertTrue(target.close(IOException("合成分区异常")))
        pump()
        stale?.invoke()
        pump()
        assertEquals(proxy, local { services.getNetworkProxyConfigSnapshot() })
        assertTrue("根保持可用", hasTestTag(profile))
        assertFalse(hasText("合成分区异常"))
        assertFalse("失效分区仍可编辑", contentVisible(section))
        assertTrue("没有分区重试入口", hasText(sectionFailure))
        assertEquals(size, reads.size)
        assertEquals(size - 1, collecting)
        val retry = captureClick("重试")
        retry()
        retry()
        pump()
        assertEquals(size + 1, reads.size)
        assertFalse(contentVisible(section))
        assertFalse(hasText(sectionFailure))
        reads.last().close(IOException())
        pump()
        retry()
        pump()
        assertEquals("旧重试不能影响新失败", size + 1, reads.size)
        clickExact("重试")
        assertEquals(size + 2, reads.size)
        deliver(mounted.copy(networkProxyConfig = proxy))
        assertTrue("重试收到相同值后应恢复", contentVisible(section))
        assertEquals(size, collecting)
        stale?.invoke()
        pump()
        assertEquals("重读后也不能执行旧点击", proxy, local { services.getNetworkProxyConfigSnapshot() })
    }

    @Test fun settingsUpdateFirstRead() = checkSection(Section.UPDATE, true)
    @Test fun settingsUpdateLaterRead() = checkSection(Section.UPDATE, false)
    @Test fun settingsHomeFirstRead() = checkSection(Section.HOME, true)
    @Test fun settingsHomeLaterRead() = checkSection(Section.HOME, false)
    @Test fun settingsAcademicFirstRead() = checkSection(Section.ACADEMIC, true)
    @Test fun settingsAcademicLaterRead() = checkSection(Section.ACADEMIC, false)
    @Test fun settingsDataFirstRead() = checkSection(Section.DATA, true)
    @Test fun settingsDataLaterRead() = checkSection(Section.DATA, false)
    @Test fun settingsNetworkFirstRead() = checkSection(Section.NETWORK, true)
    @Test fun settingsNetworkLaterRead() = checkSection(Section.NETWORK, false)

    private val shielded = mounted.copy(gpaPrivacyShieldEnabled = true)

    private fun storedShield() = local {
        active.repository.campusServicesRepository.preferencesFlow.first().gpaPrivacyShieldEnabled
    }

    private fun privacySession(block: ComposeSemanticsHarness.(SettingsPrivacyProbe) -> Unit) = host {
        val grades = active.repository.gradesRepository
        local { grades.setGpaPrivacyShield(true) }
        assertTrue(storedShield())
        openSettings()
        reads.drop(1).forEach { assertTrue(it.trySend(shielded).isSuccess) }
        scrollToPrivacy()
        privacyClick(checked = true)
        assertFalse(hasTestTag("settings_root_feedback_card"))
        SettingsPrivacyProbe(grades).use { block(it) }
    }

    private fun endSectionRead(section: Section, cancel: Boolean = false) {
        val index = section.index
        // 主线程关闭通道会同步唤醒分区读取。这里不能排空消息，否则窗口可能先卸载开关。
        assertEquals(Looper.getMainLooper(), Looper.myLooper())
        assertTrue(reads[index].close(if (cancel) CancellationException() else IOException("合成分区异常")))
        assertTrue("分区已处理终止事件", readJobs[index].isCompleted)
        assertEquals(cancel, readJobs[index].isCancelled)
        assertEquals(6, collecting)
    }

    private fun ComposeSemanticsHarness.checkDataUnmounted(cancel: Boolean = false) {
        pump()
        assertFalse(contentVisible(Section.DATA))
        assertFalse(hasText("隐藏成绩与学号"))
        assertEquals(!cancel, hasText("数据偏好读取失败"))
        assertEquals(cancel, hasText("正在读取数据偏好"))
        assertEquals(!cancel, hasText("重试"))
        assertTrue(hasTestTag("settings_root_back_button"))
        assertFalse(hasTestTag("settings_root_feedback_card"))
    }

    private fun clickBeforeFrame(cancel: Boolean) = privacySession { probe ->
        endSectionRead(Section.DATA, cancel)
        // 重新从尚未卸载的窗口取可见开关，动作没有跨帧保存。只排空当前主队列。
        assertTrue(privacyClick(checked = true).invoke())
        shadowOf(Looper.getMainLooper()).idle()
        local { probe.writes.toList().joinAll() }
        val stored = storedShield()
        checkDataUnmounted(cancel)
        assertTrue("旧点击不应关闭已存的隐私保护，写入次数 ${probe.writes.size}", stored)
        assertEquals(0, probe.writes.size)
        assertTrue(storedShield())
    }

    @Test fun settingsDataPrivacyFailureBeforeFrame() = clickBeforeFrame(cancel = false)
    @Test fun settingsDataPrivacyCancellationBeforeFrame() = clickBeforeFrame(cancel = true)

    @Test
    fun settingsDataPrivacyReplayAfterUnloadAndSameValueRetry() = privacySession { probe ->
        val stale = privacyClick(checked = true)
        endSectionRead(Section.DATA)
        checkDataUnmounted()
        // 以下两次调用是受控重放，失效的开关已经离开语义树。
        stale()
        checkDataUnmounted()
        assertTrue(storedShield())
        assertEquals(0, probe.writes.size)
        clickExact("重试")
        assertEquals(8, reads.size)
        deliver(shielded)
        assertEquals(7, collecting)
        scrollToPrivacy()
        stale()
        pump()
        assertTrue(storedShield())
        assertEquals(0, probe.writes.size)
        assertFalse(hasTestTag("settings_root_feedback_card"))

        assertTrue(privacyClick(checked = true).invoke())
        pump()
        val write = probe.writes.single()
        local { write.join() }
        assertFalse(write.isCancelled)
        val actual = storedShield()
        assertFalse(actual)
        deliver(shielded.copy(gpaPrivacyShieldEnabled = actual))
        privacyClick(checked = false)
        assertEquals(1, probe.writes.size)
        assertFalse(hasText(sectionFailure))
        assertFalse(hasTestTag("settings_root_feedback_card"))
    }

    @Test
    fun settingsDataPrivacyUnloadCancelsPendingClick() = privacySession { probe ->
        probe.holdFirstWrite = true
        assertTrue(privacyClick(checked = true).invoke())
        pump()
        val pending = probe.writes.single()
        assertTrue(pending.isActive)
        endSectionRead(Section.DATA)
        checkDataUnmounted()
        assertTrue(pending.isCancelled && pending.isCompleted)
        assertTrue(storedShield())
        assertEquals(1, probe.writes.size)
    }

    private val widgetPrefs = mounted.copy(widgetDefaultCompact = false, widgetDefaultPrivacyMode = true)

    private fun widgetSession(
        toggle: WidgetToggle,
        block: ComposeSemanticsHarness.(SettingsWidgetProbe) -> Unit
    ) = host {
        val services = active.repository.campusServicesRepository
        SettingsWidgetProbe(active.repository).use { seed ->
            // 初始化也拦截通知。正式观察从启动刷新已结束、开关已可见时开始。
            local {
                services.updateAllWidgetDefaults(compact = false, privacyMode = true)
                toggle.fixtures.forEach { services.saveWidgetConfig(it) }
            }
            assertEquals(1, seed.writes.size)
        }
        openSettings()
        reads.drop(1).forEach { assertTrue(it.trySend(widgetPrefs).isSuccess) }
        scrollToWidget(toggle)
        local { while (OfflineWidgetRefresh.requests == 0) delay(10) }
        assertEquals(1, OfflineWidgetRefresh.requests)
        widgetClick(toggle)
        SettingsWidgetProbe(active.repository).use { probe ->
            checkWidgetEffects(toggle, probe)
            block(probe)
        }
    }

    private fun ComposeSemanticsHarness.checkWidgetEffects(
        toggle: WidgetToggle, probe: SettingsWidgetProbe, committed: Boolean = false, entries: Int = 0
    ) {
        val feedback = hasTestTag("settings_root_feedback_card")
        local { probe.verify(toggle, committed, entries, feedback) }
        assertEquals(if (committed) 1 else 0, allTexts().count { it == toggle.feedback })
    }

    private fun ComposeSemanticsHarness.checkAcademicUnmounted(cancel: Boolean = false) {
        pump()
        assertFalse(contentVisible(Section.ACADEMIC))
        WidgetToggle.entries.forEach { assertFalse(hasTestTag(it.tag)) }
        assertEquals(!cancel, hasText("教务偏好读取失败"))
        assertEquals(cancel, hasText("正在读取教务偏好"))
        assertEquals(!cancel, hasText("重试"))
        assertTrue(hasTestTag("settings_root_back_button"))
    }

    private fun widgetBeforeFrame(toggle: WidgetToggle, cancel: Boolean) = widgetSession(toggle) { probe ->
        endSectionRead(Section.ACADEMIC, cancel)
        // 此处不能推进帧。读取作业已结束，再从当前窗口取得可见开关的动作。
        assertTrue(widgetClick(toggle).invoke())
        shadowOf(Looper.getMainLooper()).idle()
        local { probe.writes.toList().joinAll() }
        checkAcademicUnmounted(cancel)
        checkWidgetEffects(toggle, probe)
    }

    private fun widgetReplay(toggle: WidgetToggle) = widgetSession(toggle) { probe ->
        val stale = widgetClick(toggle)
        endSectionRead(Section.ACADEMIC)
        checkAcademicUnmounted()
        // 以下两次为受控重放，不代表卸载后仍有可点击节点。
        stale()
        checkAcademicUnmounted()
        checkWidgetEffects(toggle, probe)
        clickExact("重试")
        assertEquals(8, reads.size)
        deliver(widgetPrefs)
        assertEquals(7, collecting)
        scrollToWidget(toggle)
        widgetClick(toggle)
        stale()
        pump()
        checkWidgetEffects(toggle, probe)

        assertTrue(widgetClick(toggle).invoke())
        pump()
        val write = probe.writes.single()
        local { write.join() }
        assertFalse(write.isCancelled)
        checkWidgetEffects(toggle, probe, committed = true, entries = 1)
        val fresh = local { active.repository.campusServicesRepository.preferencesFlow.first() }
        deliver(widgetPrefs.copy(widgetDefaultCompact = fresh.widgetDefaultCompact,
            widgetDefaultPrivacyMode = fresh.widgetDefaultPrivacyMode))
        widgetClick(toggle, checked = !toggle.initial)
        checkWidgetEffects(toggle, probe, committed = true, entries = 1)
    }

    private fun pendingWidget(toggle: WidgetToggle) = widgetSession(toggle) { probe ->
        probe.holdBeforeTransaction = true
        assertTrue(widgetClick(toggle).invoke())
        pump()
        val pending = probe.writes.single()
        assertTrue(pending.isActive)
        endSectionRead(Section.ACADEMIC)
        checkAcademicUnmounted()
        assertTrue(pending.isCancelled && pending.isCompleted)
        checkWidgetEffects(toggle, probe, entries = 1)
    }

    @Test fun settingsWidgetCompactFailureBeforeFrame() = widgetBeforeFrame(WidgetToggle.COMPACT, false)
    @Test fun settingsWidgetCompactCancellationBeforeFrame() = widgetBeforeFrame(WidgetToggle.COMPACT, true)
    @Test fun settingsWidgetPrivacyFailureBeforeFrame() = widgetBeforeFrame(WidgetToggle.PRIVACY, false)
    @Test fun settingsWidgetPrivacyCancellationBeforeFrame() = widgetBeforeFrame(WidgetToggle.PRIVACY, true)
    @Test fun settingsWidgetCompactReplayAndFreshClick() = widgetReplay(WidgetToggle.COMPACT)
    @Test fun settingsWidgetPrivacyReplayAndFreshClick() = widgetReplay(WidgetToggle.PRIVACY)
    @Test fun settingsWidgetCompactUnloadCancelsPendingClick() = pendingWidget(WidgetToggle.COMPACT)
    @Test fun settingsWidgetPrivacyUnloadCancelsPendingClick() = pendingWidget(WidgetToggle.PRIVACY)

    @Test
    fun settingsPendingReadsDoNotExposeDefaultActions() = host {
        openSettings(homeOnly = true)
        assertFalse(contentVisible(Section.HOME))
        clickTestTag(settings)
        requireTestTag("settings_root_back_button")
        for (section in Section.entries) assertFalse(section.name, contentVisible(section))
    }

    private fun checkCommonFailure(initial: Boolean) = host {
        openSettings()
        if (!initial) {
            reads.drop(1).forEach { assertTrue(it.trySend(mounted).isSuccess) }
            requireTestTag("xiaxia_open")
        }
        // 根首读失败时子树不会挂载。这里同时中断根更新与分区首读或分区更新。
        reads.toList().asReversed().forEach { assertTrue(it.close(IOException())) }
        requireFailure()
        assertFalse(hasTestTag("settings_root_container"))
        assertFalse(hasText(sectionFailure))
        clickExact("重试")
        requireLoading()
        assertEquals(8, reads.size)
        bypassOtherReads = true
        deliver(mounted)
        requireTestTag(profile)
    }

    @Test fun settingsCommonFailureWhileStarting() = checkCommonFailure(true)
    @Test fun settingsCommonFailureAfterMount() = checkCommonFailure(false)

    @Test
    fun settingsSwitchInvalidatesAllSectionsAndRetry() = host {
        openSettings()
        val old = reads.toList()
        old[Section.UPDATE.index].close(IOException())
        pump()
        val retry = captureClick("重试")
        local { sessions.switchProfile(sessions.createOfflineProfile(active.school, "偏好乙").id) }
        requireLoading()
        retry()
        pump()
        assertEquals(8, reads.size)
        assertEquals(1, collecting)
        old.forEach { assertFalse(it.trySend(mounted).isSuccess) }
        openNewProfile()
    }

    private fun ComposeSemanticsHarness.openNewProfile() {
        bypassOtherReads = true
        deliver(mounted)
        requireTestTag(profile)
        clickTestTag(profile)
        requireText("偏好乙")
        assertFalse(hasText(sectionFailure))
    }

    @Test
    fun settingsCancellationNeverOffersRetry() = host {
        openSettings()
        reads.drop(1).forEach { assertTrue(it.trySend(mounted).isSuccess) }
        requireTestTag("xiaxia_open")
        reads.drop(1).forEach { it.close(CancellationException()) }
        pump()
        assertEquals(1, collecting)
        assertEquals(7, reads.size)
        assertFalse(contentVisible(Section.NETWORK))
        assertFalse(hasText(sectionFailure))
        assertFalse(hasText(failure))
        assertTrue(hasTestTag(profile))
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

/** 设置页自带线路检测，宿主测试不访问外网。 */
@Implements(GitHubReleaseUpdater::class)
class OfflineSettingsReleaseCheck {
    @Implementation
    @Suppress("UNUSED_PARAMETER")
    fun openProxiedConnection(
        targetUrl: String,
        proxyConfig: NetworkProxyConfig,
        connectTimeoutMs: Int,
        readTimeoutMs: Int
    ): HttpURLConnection = throw IOException("合成离线线路")
}
