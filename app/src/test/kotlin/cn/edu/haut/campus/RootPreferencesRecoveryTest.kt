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
import cn.edu.haut.campus.core.academic.GitHubReleaseInfo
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
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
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
        OfflineWidgetRefresh.reset()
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
            // 初始化也拦截通知。正式观察从开关可见时开始。
            local {
                services.updateAllWidgetDefaults(compact = false, privacyMode = true)
                toggle.fixtures.forEach { services.saveWidgetConfig(it) }
            }
            assertEquals(1, seed.writes.size)
        }
        openSettings()
        reads.drop(1).forEach { assertTrue(it.trySend(widgetPrefs).isSuccess) }
        scrollToWidget(toggle)
        widgetClick(toggle)
        SettingsWidgetProbe(active.repository).use { probe ->
            checkWidgetEffects(toggle, probe)
            block(probe)
            with(OfflineWidgetRefresh) {
                println("合成刷新 启动=$startup 今日=$today 设置=$settings 其他=$unknown")
            }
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

    private fun updateSession(
        holdInitial: Boolean = false,
        block: ComposeSemanticsHarness.(SettingsUpdateProbe) -> Unit
    ) = host {
        val services = active.repository.campusServicesRepository
        local { services.setAutoCheckUpdateEnabled(false) }
        SettingsUpdateProbe(services).use { probe ->
            openSettings()
            assertEquals(0, probe.checks.size)
            reads.drop(1).forEach { assertTrue(it.trySend(mounted).isSuccess) }
            pump()
            // 根偏好关闭启动检查，更新分区首次得到有效线路仍会检查一次。
            val initial = runningCheck(probe, manual = false)
            if (!holdInitial) {
                finishCheck(initial, manual = false)
                scrollToUpdate()
                updateClick(UpdateControl.AUTO)
                updateClick(UpdateControl.MANUAL)
            }
            verifyUpdateEffects(probe, checks = 1)
            block(probe)
        }
    }

    private fun ComposeSemanticsHarness.verifyUpdateEffects(
        probe: SettingsUpdateProbe, checks: Int, enabled: Boolean = false
    ) {
        pump()
        val stored = local {
            probe.writes.toList().joinAll()
            active.repository.campusServicesRepository.preferencesFlow.first().autoCheckUpdateEnabled
        }
        assertEquals("检查总次数", checks, probe.checks.size)
        assertEquals("自动检查开关持久值", enabled, stored)
        assertEquals("自动检查开关写入口", if (enabled) 1 else 0, probe.writes.size)
        assertFalse(hasText("版本更新日志 合成标记"))
    }

    // 在每个入口各自的检查结果仍被挂起时核对文案，不能只按第几次调用推断自动或手动。
    private fun ComposeSemanticsHarness.runningCheck(probe: SettingsUpdateProbe, manual: Boolean): PendingRelease {
        assertTrue(hasText("正在检查..."))
        assertEquals("只有手动检查显示主动检查状态", manual, hasText("检查更新..."))
        return probe.checks.single { it.job.isActive }
    }

    private fun ComposeSemanticsHarness.finishCheck(check: PendingRelease, manual: Boolean) {
        assertTrue(check.release())
        pump()
        assertTrue(check.returned && check.job.isCompleted && !check.job.isCancelled)
        assertTrue(hasText(check.title))
        assertEquals(manual, hasText(check.dialog))
        assertFalse(hasText("正在检查..."))
    }

    private fun ComposeSemanticsHarness.updateUnmounted(cancel: Boolean = false) {
        pump()
        assertFalse(contentVisible(Section.UPDATE))
        assertFalse(allTexts().contains(UpdateControl.MANUAL.label))
        assertEquals(!cancel, hasText("版本更新偏好读取失败"))
        assertEquals(cancel, hasText("正在读取版本更新偏好"))
        assertEquals(!cancel, hasText("重试"))
        assertTrue(hasTestTag("settings_root_back_button"))
    }

    private fun updateBeforeFrame(control: UpdateControl, cancel: Boolean) = updateSession { probe ->
        endSectionRead(Section.UPDATE, cancel)
        // 读取作业已结束，此时重新定位仍在屏内的操作，不能提前推进帧。
        assertTrue(updateClick(control).invoke())
        shadowOf(Looper.getMainLooper()).idle()
        updateUnmounted(cancel)
        verifyUpdateEffects(probe, checks = 1)
    }

    private fun ComposeSemanticsHarness.reloadUpdate(probe: SettingsUpdateProbe): PendingRelease {
        val before = probe.checks.size
        clickExact("重试")
        assertEquals(8, reads.size)
        assertEquals(before, probe.checks.size)
        deliver(mounted)
        assertEquals(7, collecting)
        assertEquals("同值重读触发一次分区自动检查", before + 1, probe.checks.size)
        val next = runningCheck(probe, manual = false)
        finishCheck(next, manual = false)
        scrollToUpdate()
        return next
    }

    private fun updateReplay(control: UpdateControl) = updateSession { probe ->
        val stale = updateClick(control)
        endSectionRead(Section.UPDATE)
        updateUnmounted()
        // 卸载后及同值重读后的两次调用均为受控重放。
        stale()
        updateUnmounted()
        verifyUpdateEffects(probe, checks = 1)
        val auto = reloadUpdate(probe)
        updateClick(control)
        stale()
        verifyUpdateEffects(probe, checks = 2)
        assertTrue(hasText(auto.title))
        assertTrue(updateClick(control).invoke())
        if (control == UpdateControl.AUTO) {
            verifyUpdateEffects(probe, checks = 2, enabled = true)
            assertFalse(probe.writes.single().isCancelled)
            deliver(mounted.copy(autoCheckUpdateEnabled = true))
            updateClick(control, checked = true)
            verifyUpdateEffects(probe, checks = 2, enabled = true)
        } else {
            verifyUpdateEffects(probe, checks = 3)
            finishCheck(runningCheck(probe, manual = true), manual = true)
            assertFalse(hasText(auto.title))
        }
    }

    private fun lateUpdateCheck(manual: Boolean, cancel: Boolean) = updateSession(holdInitial = !manual) { probe ->
        if (manual) assertTrue(updateClick(UpdateControl.MANUAL).invoke())
        val late = runningCheck(probe, manual)
        endSectionRead(Section.UPDATE, cancel)
        updateUnmounted(cancel)
        assertTrue(late.job.isCancelled)
        val fresh = if (cancel) null else reloadUpdate(probe)
        assertTrue(late.release())
        pump()
        assertTrue(late.returned && late.job.isCompleted)
        val automaticChecks = if (cancel) 1 else 2
        verifyUpdateEffects(probe, checks = automaticChecks + if (manual) 1 else 0)
        assertFalse(hasText(late.title))
        if (fresh == null) {
            updateUnmounted(cancel = true)
        } else {
            assertTrue(hasText(fresh.title))
            updateClick(UpdateControl.MANUAL)
        }
    }

    @Test fun settingsReleaseAutoFailureBeforeFrame() = updateBeforeFrame(UpdateControl.AUTO, false)
    @Test fun settingsReleaseAutoCancellationBeforeFrame() = updateBeforeFrame(UpdateControl.AUTO, true)
    @Test fun settingsReleaseManualFailureBeforeFrame() = updateBeforeFrame(UpdateControl.MANUAL, false)
    @Test fun settingsReleaseManualCancellationBeforeFrame() = updateBeforeFrame(UpdateControl.MANUAL, true)
    @Test fun settingsReleaseAutoReplayAndFreshClick() = updateReplay(UpdateControl.AUTO)
    @Test fun settingsReleaseManualReplayAndFreshClick() = updateReplay(UpdateControl.MANUAL)
    @Test fun settingsReleaseLateAutomaticResult() = lateUpdateCheck(manual = false, cancel = false)
    @Test fun settingsReleaseLateManualResult() = lateUpdateCheck(manual = true, cancel = false)
    @Test fun settingsReleaseCancelledAutoResult() = lateUpdateCheck(manual = false, cancel = true)
    @Test fun settingsReleaseCancelledManualResult() = lateUpdateCheck(manual = true, cancel = true)

    @Test
    fun settingsReleaseOldDismissDoesNotCloseNewDialog() = updateSession { probe ->
        assertTrue(updateClick(UpdateControl.MANUAL).invoke())
        val firstDialog = runningCheck(probe, manual = true)
        finishCheck(firstDialog, manual = true)
        val dismiss = captureClick("知道了")
        endSectionRead(Section.UPDATE)
        updateUnmounted()
        verifyUpdateEffects(probe, checks = 2)
        reloadUpdate(probe)
        assertTrue(updateClick(UpdateControl.MANUAL).invoke())
        val secondDialog = runningCheck(probe, manual = true)
        finishCheck(secondDialog, manual = true)
        // 旧弹窗已被卸载，受控重放它的关闭动作。
        dismiss()
        pump()
        assertFalse(hasText(firstDialog.dialog))
        assertTrue(hasText(secondDialog.dialog))
        clickExact("知道了")
        verifyUpdateEffects(probe, checks = 4)
    }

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
    companion object {
        internal var probe: SettingsUpdateProbe? = null
        internal val connections = AtomicInteger()
    }

    @Implementation
    @Suppress("UNUSED_PARAMETER")
    suspend fun checkLatestRelease(
        currentVersionName: String,
        proxyConfig: NetworkProxyConfig
    ): Result<GitHubReleaseInfo> = probe?.check(currentVersionName)
        ?: Result.failure(IOException("合成离线线路"))

    @Implementation
    @Suppress("UNUSED_PARAMETER")
    fun openProxiedConnection(
        targetUrl: String,
        proxyConfig: NetworkProxyConfig,
        connectTimeoutMs: Int,
        readTimeoutMs: Int
    ): HttpURLConnection {
        connections.incrementAndGet()
        throw IOException("合成离线线路")
    }
}
