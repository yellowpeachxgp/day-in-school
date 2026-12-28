package cn.edu.haut.campus.feature.settings

import androidx.compose.runtime.*
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.HomeCardLayout
import cn.edu.haut.campus.core.database.XiaxiaEditExpiredException
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.model.*
import cn.edu.haut.campus.feature.settings.root.theme.SettingsThemeRouteSection
import cn.edu.haut.campus.feature.settings.root.theme.SettingsThemeViewModel
import cn.edu.haut.campus.feature.settings.root.theme.freezeXiaxiaWithFeedback
import cn.edu.haut.campus.feature.settings.root.theme.preview.SettingsThemePreviewFixtures
import cn.edu.haut.campus.feature.settings.root.ui.StudioSample
import cn.edu.haut.campus.feature.settings.root.ui.XiaxiaStudio
import cn.edu.haut.campus.feature.settings.root.ui.XiaxiaStudioEdit
import cn.edu.haut.campus.feature.settings.root.ui.XiaxiaStudioEntry
import cn.edu.haut.campus.feature.settings.state.rememberSettingsSessionViewModelStoreOwner
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import java.io.IOException
import kotlin.math.roundToInt
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowLooper
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-440dpi")
class XiaxiaStudioTest {
    @get:Rule val compose = createComposeRule()
    private fun tap(name: String) {
        compose.onNodeWithTag("xiaxia_$name").performClick()
    }

    // 档案协调器和擦除钩子可能回到主线程。只按任务完成信号推进，不用延时制造交错。
    private fun <T> runStorage(block: suspend () -> T): T = runBlocking {
        withTimeout(30_000L) {
            val work = async(Dispatchers.IO) { block() }
            while (!work.isCompleted) {
                ShadowLooper.shadowMainLooper().idle()
                yield()
            }
            work.await()
        }
    }

    private fun showWithHeldSummary(
        sessions: AccountSessionCoordinator, active: ActiveSession, summary: XiaxiaMix
    ) {
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                XiaxiaStudioEntry(summary) {
                    val token = sessions.captureXiaxiaMixWriteToken(active)
                    XiaxiaStudioEdit(token.saved) { mix ->
                        active.repository.campusServicesRepository.setXiaxiaMix(mix, token)
                    }
                }
            }
        }
    }

    @Test fun heldSummaryCannotRestoreErasedMixOnOpen() {
        val sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        val active = runStorage { sessions.initialize() }
        val services = active.repository.campusServicesRepository
        val held = runStorage {
            val old = XiaxiaMix(XiaxiaSkin.INK)
            services.setXiaxiaMix(old, sessions.captureXiaxiaMixWriteToken(active))
            services.preferencesFlow.first().xiaxia.also { assertEquals(old, it) }
        }
        showWithHeldSummary(sessions, active, held)
        runStorage {
            active.repository.profileDataWiper.wipeAllPersonalData()
            assertSame(active, sessions.currentSnapshot())
            assertEquals(XiaxiaMix(), services.preferencesFlow.first().xiaxia)
        }
        tap("open")
        compose.waitUntil(10_000L) { compose.onAllNodesWithTag("xiaxia_apply").fetchSemanticsNodes().isNotEmpty() }
        tap("apply")
        compose.waitUntil(10_000L) { compose.onAllNodesWithTag("xiaxia_apply").fetchSemanticsNodes().isEmpty() }
        assertEquals("擦除后原样应用不能复活旧搭配", XiaxiaMix(), runStorage { services.preferencesFlow.first().xiaxia })
    }

    @Test fun immediateReopenUsesCommittedMixBeforeSummaryCatchesUp() {
        val sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        val active = runStorage { sessions.initialize() }
        val services = active.repository.campusServicesRepository
        val held = runStorage { services.preferencesFlow.first().xiaxia }
        assertEquals(XiaxiaMix(), held)
        showWithHeldSummary(sessions, active, held)
        tap("open")
        compose.waitUntil(10_000L) { compose.onAllNodesWithTag("xiaxia_apply").fetchSemanticsNodes().isNotEmpty() }
        tap("skin_INK")
        tap("apply")
        compose.waitUntil(10_000L) { compose.onAllNodesWithTag("xiaxia_apply").fetchSemanticsNodes().isEmpty() }
        assertEquals(XiaxiaSkin.INK, runStorage { services.preferencesFlow.first().xiaxia.skin })
        tap("open")
        compose.waitUntil(10_000L) { compose.onAllNodesWithTag("xiaxia_apply").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("xiaxia_skin_INK").assertIsSelected()
    }

    @Test fun studioEntryStaysClosedUntilPreferencesHaveLoaded() {
        var loaded by mutableStateOf(false)
        var captures = 0
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                val saved = if (loaded) XiaxiaMix(XiaxiaSkin.INK) else XiaxiaMix()
                XiaxiaStudioEntry(saved, enabled = loaded) {
                    captures++
                    XiaxiaStudioEdit(saved) {}
                }
            }
        }

        compose.onNodeWithTag("xiaxia_open").assertIsNotEnabled().performTouchInput { click() }
        compose.onNodeWithTag("xiaxia_choices").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(0, captures)
            loaded = true
        }
        tap("open")
        compose.onNodeWithTag("xiaxia_skin_INK").assertIsSelected()
        compose.runOnIdle { assertEquals(1, captures) }
    }

    private fun withInkThemeRoute(check: (ActiveSession, List<String>, () -> Int) -> Unit) {
        val sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        val active = runStorage { sessions.initialize() }
        val services = active.repository.campusServicesRepository
        val before = runStorage { services.preferencesFlow.first() }
        val messages = mutableListOf<String>()
        var refreshes = 0
        try {
            runStorage {
                services.applyCuratedThemePreset("FRESH_BREEZE", "MINT_BREEZE")
                services.setXiaxiaMix(XiaxiaMix(XiaxiaSkin.INK), sessions.captureXiaxiaMixWriteToken(active))
            }
            compose.setContent {
                CampusPreviewHarness(reduceMotion = true) {
                    val owner = rememberSettingsSessionViewModelStoreOwner(SettingsThemeViewModel.key(active))
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        SettingsThemeRouteSection(
                            active.repository, { if (it != null) messages += it }, { messages.lastOrNull() },
                            { refreshes++ }, owner
                        )
                    }
                }
            }
            awaitThemeText("墨晶 · ")
            check(active, messages) { refreshes }
        } finally {
            runStorage {
                services.applyCuratedThemePreset(before.uiDesignStyle, before.themePaletteKey)
                services.setUseDynamicColor(before.useDynamicColor)
                services.setXiaxiaMix(before.xiaxia, sessions.captureXiaxiaMixWriteToken(active))
            }
        }
    }

    private fun awaitThemeText(text: String) {
        compose.waitUntil(10_000L) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun themeOption(label: String, role: Role) =
        compose.onNode(hasText(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, role))

    @Test fun overriddenPaletteKeepsSavedSelectionSeparateFromActiveColor() = withInkThemeRoute { active, messages, refreshes ->
        val services = active.repository.campusServicesRepository
        val sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        val blue = themeOption("工大蓝", Role.RadioButton)
        blue.performScrollTo().performClick()
        compose.waitUntil(10_000L) { messages.isNotEmpty() }
        assertEquals("HAUT_BLUE", runStorage { services.preferencesFlow.first().themePaletteKey })
        assertEquals("已保存基础配色「工大蓝」，当前使用「墨晶」配色", messages.single())
        awaitThemeText("已保存的基础配色为「工大蓝」")
        blue.assertIsNotSelected().assert(hasStateDescription("已保存为基础配色，当前使用「墨晶」配色"))
        compose.onNodeWithText("夏夏 · 墨晶配色").assertExists()
        runStorage {
            services.setXiaxiaMix(XiaxiaMix(XiaxiaSkin.INK, keepPalette = true), sessions.captureXiaxiaMixWriteToken(active))
        }
        awaitThemeText("清新森系 · 工大蓝")
        blue.assertIsSelected()
        compose.onNodeWithText("夏夏 · 墨晶配色").assertDoesNotExist()
        runStorage { services.setXiaxiaMix(XiaxiaMix(), sessions.captureXiaxiaMixWriteToken(active)) }
        awaitThemeText("原有外观 · ")
        blue.assertIsSelected().performScrollTo().performClick()
        compose.waitUntil(10_000L) { messages.size == 2 }
        assertEquals("已切换为工大校徽深蓝 (#053968)", messages.last())
        assertEquals(2, refreshes())
    }

    @Test fun overriddenSuiteAndDynamicColorReportSavedChoiceAndRestoreIt() = withInkThemeRoute { active, messages, refreshes ->
        val services = active.repository.campusServicesRepository
        val suite = themeOption("白桃乌龙", Role.Tab)
        suite.performScrollTo().performClick()
        compose.waitUntil(10_000L) { messages.isNotEmpty() }
        val saved = runStorage { services.preferencesFlow.first() }
        assertEquals("PEACH_OOLONG", saved.themePaletteKey)
        assertEquals("CREAM_PASTEL", saved.uiDesignStyle)
        assertEquals("已保存「白桃乌龙」套装，当前使用「墨晶」配色", messages.single())
        awaitThemeText("已保存的基础配色为「白桃乌龙」")
        suite.assertIsNotSelected().assert(hasStateDescription("已保存套装，当前使用「墨晶」配色"))
        val dynamic = compose.onNodeWithContentDescription("系统动态取色")
        dynamic.performScrollTo().performClick()
        awaitThemeText("已保存的基础配色为「系统取色」")
        dynamic.assertIsOn().assert(hasStateDescription("已开启，当前使用「墨晶」配色"))
        assertTrue(runStorage { services.preferencesFlow.first().useDynamicColor })
        assertEquals("已开启系统取色，当前使用「墨晶」配色", messages.last())
        dynamic.performClick()
        awaitThemeText("已保存的基础配色为「白桃乌龙」")
        dynamic.assertIsOff()
        assertEquals("已关闭系统取色，当前使用「墨晶」配色", messages.last())
        val sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        runStorage { services.setXiaxiaMix(XiaxiaMix(), sessions.captureXiaxiaMixWriteToken(active)) }
        awaitThemeText("奶油手账 · 白桃乌龙")
        suite.assertIsSelected()
        themeOption("白桃乌龙", Role.RadioButton).assertIsSelected()
        assertEquals(1, refreshes())
    }

    @Test fun layoutFeedbackReplacesPreviousSuccessOnConflict() = checkLayoutFeedback(LayoutResult.CONFLICT)
    @Test fun layoutFeedbackIgnoresLateSuccessAfterConflict() = checkLayoutFeedback(LayoutResult.OVERLAP)
    @Test fun layoutFeedbackReportsCurrentWriteError() = checkLayoutFeedback(LayoutResult.ERROR)
    @Test fun layoutFeedbackDropsOldHostConflict() = checkLayoutFeedback(LayoutResult.HOST_CONFLICT)
    @Test fun layoutFeedbackDropsOldHostError() = checkLayoutFeedback(LayoutResult.HOST_ERROR)
    @Test fun layoutFeedbackDropsOldSessionConflict() = checkLayoutFeedback(LayoutResult.SESSION_CONFLICT)
    @Test fun layoutFeedbackDropsOldSessionError() = checkLayoutFeedback(LayoutResult.SESSION_ERROR)

    @Test fun layoutWipeRejectsOldSave() = checkLayoutWipe(reset = false, queued = false)
    @Test fun layoutWipeRejectsOldReset() = checkLayoutWipe(reset = true, queued = false)
    @Test fun layoutWipeRejectsQueuedSave() = checkLayoutWipe(reset = false, queued = true)
    @Test fun layoutWipeRejectsQueuedReset() = checkLayoutWipe(reset = true, queued = true)

    private fun checkLayoutWipe(reset: Boolean, queued: Boolean) {
        val sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        val active = runStorage { sessions.initialize() }
        val services = active.repository.campusServicesRepository
        val wiper = active.repository.profileDataWiper
        runStorage { wiper.wipeAllPersonalData() }
        val before = wiper.wipeState.value
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val factory = viewModelFactory {
            initializer {
                SettingsThemeViewModel(active, sessions, services.preferencesFlow) { wipe, expected, replacement, current ->
                    if (queued && entered.complete(Unit)) release.await()
                    services.commitHomeCardLayout(wipe, expected, replacement, current)
                }
            }
        }
        lateinit var model: SettingsThemeViewModel
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                val key = SettingsThemeViewModel.key(active)
                val owner = rememberSettingsSessionViewModelStoreOwner(key)
                model = viewModel(viewModelStoreOwner = owner, key = key, factory = factory)
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    SettingsThemeRouteSection(active.repository, {}, { null }, {}, owner)
                }
            }
        }
        awaitThemeText("调整卡片")
        compose.onNodeWithText("调整卡片").performScrollTo().performClick()
        compose.onNodeWithText("恢复默认").assertExists()
        val source = model.uiState.value
        val original = HomeCardLayout(source.prefs)
        val changed = original.copy(order = original.order.reversed())
        runStorage {
            coroutineScope {
                val pending = async(start = CoroutineStart.LAZY) {
                    model.commitHomeCardLayout(source, if (reset) null else changed)
                }
                try {
                    if (queued) {
                        pending.start()
                        entered.await()
                    }
                    wiper.wipeAllPersonalData()
                    assertSame(active, sessions.currentSnapshot())
                    assertEquals(before.copy(generation = before.generation + 1), wiper.wipeState.value)
                    assertEquals(original, HomeCardLayout(services.preferencesFlow.first()))
                } finally {
                    release.complete(Unit)
                }
                assertFalse("同值恢复默认也必须返回拒绝", pending.await())
                assertEquals(original, HomeCardLayout(services.preferencesFlow.first()))
                assertFalse(model.acceptsLayoutFeedback(source))
            }
        }
        awaitThemeText("调整卡片")
        compose.onNodeWithText("恢复默认").assertDoesNotExist()
        runStorage {
            assertTrue(model.commitHomeCardLayout(model.uiState.value, changed))
            assertEquals(changed, HomeCardLayout(services.preferencesFlow.first()))
            val saved = model.uiState.first { HomeCardLayout(it.prefs) == changed }
            assertTrue(model.commitHomeCardLayout(saved, null))
            assertEquals(original, HomeCardLayout(services.preferencesFlow.first()))
        }
    }

    private enum class LayoutResult { CONFLICT, OVERLAP, ERROR, HOST_CONFLICT, HOST_ERROR, SESSION_CONFLICT, SESSION_ERROR }

    private fun checkLayoutFeedback(result: LayoutResult) {
        val sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        val active = runStorage { sessions.initialize() }
        val services = active.repository.campusServicesRepository
        val before = runStorage { services.preferencesFlow.first() }
        val release = CompletableDeferred<Unit>()
        val entered = CompletableDeferred<Unit>()
        val jobs = mutableListOf<Job>()
        var host by mutableIntStateOf(0)
        val messages = mutableListOf<String?>()
        val conflict = result == LayoutResult.CONFLICT || result == LayoutResult.OVERLAP
        val switch = result == LayoutResult.SESSION_ERROR || result == LayoutResult.SESSION_CONFLICT
        try {
            val source = runStorage {
                services.resetHomeCardLayout()
                // 固定为普通列表，避免其他用例留下的卡槽搭配要求先选中子卡。
                services.preferencesFlow.first().copy(xiaxia = XiaxiaMix())
            }
            // 保持同一帧的摘要，第二次点击真实进入事务并因原值不符被拒绝。
            val factory = viewModelFactory {
                initializer {
                    SettingsThemeViewModel(active, sessions, flowOf(source)) { wipe, expected, replacement, current ->
                        jobs += currentCoroutineContext().job
                        val saved = conflict && services.commitHomeCardLayout(wipe, expected, replacement, current)
                        if (jobs.size == 1 && result != LayoutResult.CONFLICT) {
                            entered.complete(Unit)
                            // 模拟已经进入底层的写入，即使宿主离开，仍可能晚到异常或拒绝。
                            withContext(NonCancellable) { release.await() }
                        }
                        when (result) {
                            LayoutResult.ERROR, LayoutResult.HOST_ERROR, LayoutResult.SESSION_ERROR ->
                                throw IOException("模拟卡片布局保存失败")
                            else -> saved
                        }
                    }
                }
            }
            compose.setContent {
                CampusPreviewHarness(reduceMotion = true) {
                    val key = SettingsThemeViewModel.key(active)
                    val owner = rememberSettingsSessionViewModelStoreOwner("$key-$host")
                    viewModel<SettingsThemeViewModel>(viewModelStoreOwner = owner, key = key, factory = factory)
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        SettingsThemeRouteSection(active.repository, { messages += it }, { messages.lastOrNull() }, {}, owner)
                    }
                }
            }
            awaitThemeText("调整卡片")
            compose.onNodeWithText("调整卡片").performScrollTo().performClick()
            compose.onNodeWithContentDescription("下移 近期考试").performScrollTo().performClick()
            if (result == LayoutResult.CONFLICT) {
                compose.waitUntil(10_000L) { jobs.isNotEmpty() && jobs.first().isCompleted }
                assertEquals("已更新首页卡片布局", messages.lastOrNull())
            } else {
                runStorage { entered.await() }
            }
            when {
                conflict -> {
                    compose.onNodeWithText("恢复默认").performScrollTo().performClick()
                    compose.waitUntil(10_000L) { jobs.size == 2 && jobs.last().isCompleted }
                }
                switch -> runStorage {
                    val next = sessions.createOfflineProfile(SchoolDirectory.hautProfile(), "模拟布局切换")
                    sessions.switchProfile(next.id)
                }
                result != LayoutResult.ERROR -> compose.runOnIdle { host++ }
            }
            compose.waitForIdle()
            release.complete(Unit)
            runStorage { jobs.first().join() }
            compose.waitForIdle()
            when {
                conflict -> {
                    assertEquals("第二次恢复默认不能覆盖第一次修改", source.homeCardOrder[1],
                        runStorage { services.preferencesFlow.first().homeCardOrder.first() })
                    assertEquals("首页卡片布局已变化，本次操作未保存，请重新调整", messages.lastOrNull())
                }
                result == LayoutResult.ERROR -> assertEquals(listOf("卡片布局保存失败，请重试"), messages)
                else -> assertTrue("旧宿主或已失效会话不应出现任何回执", messages.isEmpty())
            }
        } finally {
            release.complete(Unit)
            runStorage {
                val current = if (switch) sessions.switchProfile(active.profileId) else active
                current.repository.campusServicesRepository.updateHomeCardLayout(
                    before.homeCardOrder, before.hiddenHomeCards, before.fullWidthHomeCards
                )
            }
        }
    }

    @Test fun cardLayoutWaitsForFirstRead() = checkCardLayoutRead(CardRead.WAITING)
    @Test fun cardLayoutSurvivesReadFailure() = checkCardLayoutRead(CardRead.FAILED)
    @Test fun cardLayoutWaitsForRetry() = checkCardLayoutRead(CardRead.RETRY)
    @Test fun cardLayoutRejectsOldEditorAfterFailure() = checkCardLayoutRead(CardRead.OPEN)

    private enum class CardRead { WAITING, FAILED, RETRY, OPEN }

    private fun checkCardLayoutRead(phase: CardRead) {
        val sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        val active = runStorage { sessions.initialize() }
        val services = active.repository.campusServicesRepository
        val before = runStorage { services.preferencesFlow.first() }
        val order = HomeCardModule.defaultOrderIds.reversed()
        val hidden = setOf(HomeCardModule.EXAM_SUMMARY.id)
        val wide = setOf(HomeCardModule.STUDY_FOCUS.id)
        val first = HomeCardModule.fromId(order.first())!!.title
        val failure = "档案偏好读取失败，点此重试"
        val feedback = mutableListOf<String>()
        val waiting = CompletableDeferred<Unit>()
        val retrying = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        var subscriptions = 0
        lateinit var model: SettingsThemeViewModel
        fun saveLayout() = runStorage { services.updateHomeCardLayout(order, hidden, wide) }
        fun assertStored(expected: List<String> = order) {
            val actual = runStorage { services.preferencesFlow.first() }
            assertEquals(expected, actual.homeCardOrder)
            assertEquals(hidden, actual.hiddenHomeCards)
            assertEquals(wide, actual.fullWidthHomeCards)
        }
        fun open() = compose.onNodeWithText("调整卡片").performScrollTo().performClick()
        fun down(title: String) = compose.onNodeWithContentDescription("下移 $title")
        try {
            // 明确建立普通列表和墨晶卡槽两种起点，不能依赖其他用例留下的搭配或顺序。
            runStorage {
                val mix = if (phase == CardRead.RETRY) XiaxiaMix(XiaxiaSkin.INK) else XiaxiaMix()
                services.setXiaxiaMix(mix, sessions.captureXiaxiaMixWriteToken(active))
                if (phase == CardRead.OPEN) services.resetHomeCardLayout()
            }
            if (phase != CardRead.OPEN) saveLayout()
            // 首读与重试分别挂起。已展开的场景则让下一次真实写入触发订阅错误。
            val source = services.preferencesFlow.onStart { subscriptions++ }.map { prefs ->
                if (subscriptions == 1) {
                    waiting.complete(Unit)
                    when {
                        phase == CardRead.WAITING -> release.await()
                        phase != CardRead.OPEN || prefs.homeCardOrder == order -> throw IOException("模拟读取失败")
                    }
                } else {
                    retrying.complete(Unit)
                    release.await()
                }
                prefs
            }
            val factory = viewModelFactory { initializer { SettingsThemeViewModel(active, sessions, source) } }
            compose.setContent {
                CampusPreviewHarness(reduceMotion = true) {
                    val key = SettingsThemeViewModel.key(active)
                    val owner = rememberSettingsSessionViewModelStoreOwner(key)
                    model = viewModel(viewModelStoreOwner = owner, key = key, factory = factory)
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        SettingsThemeRouteSection(
                            active.repository, { if (it != null) feedback += it }, { feedback.lastOrNull() }, {}, owner
                        )
                    }
                }
            }
            runStorage { waiting.await() }
            val oldAction = if (phase == CardRead.OPEN) {
                compose.waitUntil(10_000L) { model.uiState.value.preferencesLoaded }
                open()
                val click = down("近期考试").fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
                saveLayout()
                click
            } else null
            if (phase != CardRead.WAITING) awaitThemeText(failure)
            fun retry() {
                compose.onNodeWithText(failure).performScrollTo().performClick()
                runStorage { retrying.await() }
                compose.onNodeWithText(failure).assertDoesNotExist()
            }
            if (phase == CardRead.RETRY) retry()

            // 旧页面如仍允许操作，走真实点击并等保存回执，直接回读档案确认是否被覆盖。
            if (oldAction == null && compose.onAllNodesWithText("调整卡片").fetchSemanticsNodes().isNotEmpty()) {
                open()
                down("近期考试").performScrollTo().performClick()
                compose.waitUntil(10_000L) { feedback.isNotEmpty() }
            }
            assertStored()
            compose.onNodeWithText("调整卡片").assertDoesNotExist()
            compose.onNodeWithText("恢复默认").assertDoesNotExist()
            down("近期考试").assertDoesNotExist()
            if (oldAction != null) compose.runOnIdle { oldAction() }
            runStorage {
                val source = model.uiState.value
                assertFalse(model.commitHomeCardLayout(source, HomeCardLayout(emptyList(), emptySet(), emptySet())))
                assertFalse(model.commitHomeCardLayout(source, null))
            }
            compose.waitForIdle()
            assertStored()
            assertTrue(feedback.isEmpty())

            if (phase == CardRead.FAILED || phase == CardRead.OPEN) retry()
            release.complete(Unit)
            awaitThemeText("调整卡片")
            open()
            if (phase == CardRead.RETRY) {
                compose.onNodeWithTag("xiaxia_deck").performScrollTo().assertIsDisplayed()
                compose.onNodeWithTag("xiaxia_deck_${order.first()}")
                    .performSemanticsAction(SemanticsActions.OnClick)
                    .assertIsSelected()
            }
            compose.onNodeWithText("1. $first").assertExists()
            down(first).performScrollTo().performClick()
            compose.waitUntil(10_000L) { feedback.isNotEmpty() }
            assertEquals(listOf("已更新首页卡片布局"), feedback)
            val moved = order.toMutableList().apply { add(1, removeAt(0)) }
            assertStored(moved)
            // 另一入口已提交后，旧布局即使仍在排队也不能保存或重置。
            runStorage {
                val stale = HomeCardLayout(order, hidden, wide)
                val wipe = checkNotNull(model.uiState.value.layoutWipeState)
                assertFalse(services.commitHomeCardLayout(wipe, stale, stale) { true })
                assertFalse(services.commitHomeCardLayout(wipe, stale, null) { true })
            }
            assertStored(moved)
            compose.onNodeWithText("恢复默认").performScrollTo().performClick()
            compose.waitUntil(10_000L) { feedback.size == 2 }
            assertEquals("已恢复默认首页卡片布局", feedback.last())
            val defaults = HomeCardLayout(
                HomeCardModule.defaultOrderIds, HomeCardModule.defaultHiddenIds, HomeCardModule.defaultFullWidthIds
            )
            assertEquals(defaults, HomeCardLayout(runStorage { services.preferencesFlow.first() }))
        } finally {
            release.complete(Unit)
            runStorage {
                services.updateHomeCardLayout(before.homeCardOrder, before.hiddenHomeCards, before.fullWidthHomeCards)
                services.setXiaxiaMix(before.xiaxia, sessions.captureXiaxiaMixWriteToken(active))
            }
        }
    }

    @Test fun retryFirstReadResubscribesToProfileFlowAndRestoresStudio() {
        val sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        val active = runStorage { sessions.initialize() }
        val services = active.repository.campusServicesRepository
        val before = runStorage { services.preferencesFlow.first().xiaxia }
        val saved = XiaxiaMix(XiaxiaSkin.INK, MotionKit.LIGHT)

        var subscriptions = 0
        val retryStarted = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        try {
            runStorage { services.setXiaxiaMix(saved, sessions.captureXiaxiaMixWriteToken(active)) }
            // 只在真实档案流首份数据到达时抛错。第二次订阅暂停交付，区分重试中和已恢复。
            val source = services.preferencesFlow.onStart { subscriptions++ }.map { prefs ->
                if (subscriptions == 1) {
                    assertEquals(saved, prefs.xiaxia)
                    throw IOException("模拟档案偏好流首读失败")
                }
                retryStarted.complete(Unit)
                release.await()
                prefs
            }
            val factory = viewModelFactory { initializer { SettingsThemeViewModel(active, sessions, source) } }
            compose.setContent {
                CampusPreviewHarness(reduceMotion = true) {
                    val key = SettingsThemeViewModel.key(active)
                    val owner = rememberSettingsSessionViewModelStoreOwner(key)
                    // 在同一会话容器中预先装配故障流，错误提示、重试和打开动作全走正式路由。
                    viewModel<SettingsThemeViewModel>(viewModelStoreOwner = owner, key = key, factory = factory)
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                        SettingsThemeRouteSection(active.repository, {}, { null }, {}, owner)
                    }
                }
            }
            val failure = "档案偏好读取失败，点此重试"
            compose.waitUntil(10_000L) { compose.onAllNodesWithText(failure).fetchSemanticsNodes().isNotEmpty() }
            compose.runOnIdle { assertEquals(1, subscriptions) }
            compose.onNodeWithTag("xiaxia_open").assertIsNotEnabled()
            compose.onNodeWithText(failure).performScrollTo().performClick()
            runStorage { retryStarted.await() }
            compose.onNodeWithText(failure).assertDoesNotExist()
            compose.onNodeWithTag("xiaxia_open").assertIsNotEnabled()
            compose.onNodeWithTag("xiaxia_apply").assertDoesNotExist()
            release.complete(Unit)
            compose.waitUntil(10_000L) { compose.onAllNodesWithText("墨晶 · 流光玻璃").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("xiaxia_open").assertIsEnabled()

            // 恢复后仍持续收集同一档案，打开时从会话屏障取回最新搭配。
            val updated = saved.copy(skin = XiaxiaSkin.Y2K)
            runStorage { services.setXiaxiaMix(updated, sessions.captureXiaxiaMixWriteToken(active)) }
            compose.waitUntil(10_000L) { compose.onAllNodesWithText("千禧银光 · 流光玻璃").fetchSemanticsNodes().isNotEmpty() }
            compose.runOnIdle { assertEquals(2, subscriptions) }
            compose.onNodeWithTag("xiaxia_open").performScrollTo().performClick()
            compose.waitUntil(10_000L) { compose.onAllNodesWithTag("xiaxia_apply").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithTag("xiaxia_choices").performScrollToNode(hasTestTag("xiaxia_skin_Y2K"))
            compose.onNodeWithTag("xiaxia_skin_Y2K").assertIsSelected()
        } finally {
            release.complete(Unit)
            runStorage { services.setXiaxiaMix(before, sessions.captureXiaxiaMixWriteToken(active)) }
        }
    }

    @Test fun retryFirstReadThenIgnoreDuplicateOpenUntilSnapshotArrives() {
        var failed by mutableStateOf(true)
        var retries = 0
        var reads = 0
        val release = CompletableDeferred<Unit>()
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                XiaxiaStudioEntry(
                    saved = XiaxiaMix(),
                    enabled = !failed,
                    retryPreferences = if (failed) ({ retries++; failed = false }) else null
                ) {
                    reads++
                    release.await()
                    XiaxiaStudioEdit(XiaxiaMix(XiaxiaSkin.INK)) {}
                }
            }
        }
        compose.onNodeWithTag("xiaxia_open").assertIsNotEnabled()
        compose.onNodeWithText("档案偏好读取失败", substring = true).performClick()
        tap("open")
        compose.onNodeWithTag("xiaxia_open").assertIsNotEnabled().performTouchInput { click() }
        compose.onNodeWithTag("xiaxia_apply").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(1, retries)
            assertEquals(1, reads)
            release.complete(Unit)
        }
        compose.onNodeWithTag("xiaxia_skin_INK").assertIsSelected()
    }

    @Test fun cancelledOpenOrSaveNeverReportsSuccessOrFailure() {
        val messages = mutableListOf<String?>()
        var reads = 0
        val release = CompletableDeferred<Unit>()
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                XiaxiaStudioEntry(XiaxiaMix()) {
                    freezeXiaxiaWithFeedback({ null }, { messages += it }) {
                        if (++reads == 1) throw CancellationException()
                        XiaxiaStudioEdit(XiaxiaMix()) {
                            release.await()
                            throw CancellationException()
                        }
                    }
                }
            }
        }
        tap("open")
        compose.onNodeWithText("档案暂不可用", substring = true).assertDoesNotExist()
        compose.onNodeWithTag("xiaxia_open").assertIsEnabled()
        tap("open")
        tap("skin_INK")
        tap("apply")
        compose.onNodeWithTag("xiaxia_apply").assertIsNotEnabled()
        compose.runOnIdle { release.complete(Unit) }
        compose.onNodeWithText("保存失败", substring = true).assertDoesNotExist()
        compose.onNodeWithTag("xiaxia_skin_INK").assertIsEnabled().assertIsSelected()
        compose.onNodeWithTag("xiaxia_apply").assertIsEnabled()
        compose.runOnIdle {
            assertEquals(2, reads)
            assertTrue(messages.isEmpty())
        }
    }

    @Test fun expiredEntryDiscardsDraftAndRequiresExplicitReopen() {
        var generation by mutableIntStateOf(1)
        val release = CompletableDeferred<Unit>()
        val captures = mutableListOf<Int>()
        val attempts = mutableListOf<Int>()
        val writes = mutableListOf<XiaxiaMix>()
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                val displayed = generation
                XiaxiaStudioEntry(XiaxiaMix()) {
                    val frozen = displayed
                    captures += frozen
                    XiaxiaStudioEdit(XiaxiaMix()) { mix ->
                        attempts += frozen
                        release.await()
                        if (frozen != generation) throw XiaxiaEditExpiredException()
                        writes += mix
                    }
                }
            }
        }
        tap("open")
        compose.runOnIdle {
            assertEquals(listOf(1), captures)
            generation = 2
        }
        tap("skin_INK")
        tap("apply")
        compose.onNodeWithTag("xiaxia_apply").assertIsNotEnabled()
        compose.runOnIdle { release.complete(Unit) }
        compose.onNodeWithText("原草稿已失效", substring = true).assertExists()
        compose.onNodeWithTag("xiaxia_apply").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(listOf(1), captures)
            assertEquals(listOf(1), attempts)
            assertTrue(writes.isEmpty())
        }
        tap("open")
        compose.onNodeWithTag("xiaxia_skin_BASE").assertIsSelected()
        tap("skin_INK")
        tap("apply")
        compose.runOnIdle {
            assertEquals(listOf(1, 2), captures)
            assertEquals(listOf(1, 2), attempts)
            assertEquals(XiaxiaSkin.INK, writes.single().skin)
        }
    }

    @Test fun unavailableSessionDoesNotOpenDialogOrSave() {
        var available = false
        var writes = 0
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                XiaxiaStudioEntry(XiaxiaMix()) {
                    if (!available) error("当前档案尚未就绪")
                    XiaxiaStudioEdit(XiaxiaMix()) { writes++ }
                }
            }
        }
        tap("open")
        compose.onNodeWithText("档案暂不可用", substring = true).assertExists()
        compose.onNodeWithTag("xiaxia_choices").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(0, writes)
            available = true
        }
        tap("open")
        tap("skin_INK")
        tap("apply")
        compose.runOnIdle { assertEquals(1, writes) }
    }

    @Test fun previewCancelSearchOverrideApplyAndReset() {
        var current by mutableStateOf(XiaxiaMix())
        var writes = 0
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                XiaxiaStudioEntry(current) {
                    XiaxiaStudioEdit(current) { mix -> current = mix; writes++ }
                }
            }
        }
        tap("open")
        tap("skin_INK")
        tap("try")
        compose.onNodeWithText("已加入复习计划").assertExists()
        compose.onNodeWithText("取消").performClick()
        compose.runOnIdle { assertEquals(0, writes) }
        tap("open")
        compose.onNodeWithTag("xiaxia_skin_BASE").assertIsSelected()
        tap("skin_INK")
        tap("page_1")
        tap("kit_SPRING")
        tap("page_2")
        compose.onNodeWithTag("xiaxia_search").performTextInput("翻面选中")
        tap("37-nav-flip")
        tap("page_1")
        tap("kit_LIGHT")
        tap("apply")
        compose.runOnIdle {
            assertEquals(1, writes)
            assertEquals(SettingsThemePreviewFixtures.mixed.prefs.xiaxia, current)
        }
        tap("open")
        compose.onNodeWithText("恢复原有").performClick()
        tap("apply")
        compose.runOnIdle {
            assertEquals(2, writes)
            assertEquals(XiaxiaMix(), current)
        }
    }

    @Test fun failedSaveThenCloseDoesNotRestorePreviousSuccessBanner() {
        var feedback by mutableStateOf<String?>(null)
        var current by mutableStateOf(XiaxiaMix())
        var writes = 0
        var successes = 0
        var available = true
        val saved = "已保存当前档案的界面与动效搭配"
        val unrelated = "已恢复默认首页卡片布局"
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                SettingsRootScaffold(
                    showSystemSettingsMenu = true,
                    hasExternalBack = false,
                    activeSchoolName = "示例学校",
                    activeProfileLabel = "示例档案",
                    versionText = "测试版",
                    teachingWeek = null,
                    feedbackText = feedback,
                    onNavigateBack = {},
                    onOpenSystemSettings = {},
                    onNavigateToImporter = {},
                    onShowImportHistory = {},
                    onDismissFeedback = { feedback = null },
                    profileHomeContent = {},
                    systemSettingsContent = {
                        XiaxiaStudioEntry(current) {
                            freezeXiaxiaWithFeedback(
                                currentFeedback = { feedback },
                                onFeedback = { message ->
                                    feedback = message
                                    if (message != null) successes++
                                }
                            ) {
                                check(available) { "模拟档案不可用" }
                                XiaxiaStudioEdit(current) { mix ->
                                    if (++writes == 2) throw java.io.IOException("模拟保存失败")
                                    current = mix
                                }
                            }
                        }
                    }
                )
            }
        }
        tap("open")
        tap("skin_INK")
        tap("apply")
        compose.onNodeWithText(saved).assertExists()

        // 保留首次成功横幅，直接再打开、改动、保存失败并关闭。
        tap("open")
        compose.onNodeWithText("恢复原有").performClick()
        tap("apply")
        compose.onNodeWithText("保存失败", substring = true).assertExists()
        compose.onNodeWithText("取消").performClick()
        compose.onNodeWithTag("xiaxia_choices").assertDoesNotExist()
        compose.onNodeWithTag("settings_root_feedback_card").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(2, writes)
            assertEquals(1, successes)
            assertEquals(XiaxiaSkin.INK, current.skin)
            feedback = unrelated
        }

        tap("open")
        compose.onNodeWithText("取消").performClick()
        compose.onNodeWithText(unrelated).assertExists()
        tap("open")
        compose.onNodeWithText("恢复原有").performClick()
        tap("apply")
        compose.onNodeWithText(saved).assertExists()
        compose.runOnIdle {
            assertEquals(3, writes)
            assertEquals(2, successes)
            assertEquals(XiaxiaMix(), current)
            available = false
        }
        tap("open")
        compose.onNodeWithText("档案暂不可用", substring = true).assertExists()
        compose.onNodeWithTag("settings_root_feedback_card").assertDoesNotExist()
        compose.runOnIdle { assertEquals(3, writes) }
    }

    // 首次写入由测试释放，失败后用同一份编辑会话重试，记录每次提交的完整草稿。
    private fun checkHeldSave(
        whileSaving: () -> Unit,
        afterFailure: () -> Unit
    ) {
        val saved = XiaxiaMix(kit = MotionKit.SPRING, overrides = mapOf(MotionSlot.BUTTON to XiaxiaMix.ORIGINAL))
        val draft = saved.copy(skin = XiaxiaSkin.INK)
        val release = CompletableDeferred<Unit>()
        val attempts = mutableListOf<XiaxiaMix>()
        val writes = mutableListOf<XiaxiaMix>()
        var reads = 0
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                XiaxiaStudioEntry(saved) {
                    reads++
                    XiaxiaStudioEdit(saved) { mix ->
                        attempts += mix
                        if (attempts.size == 1) {
                            release.await()
                            throw IOException()
                        }
                        writes += mix
                    }
                }
            }
        }
        tap("open")
        compose.onNodeWithTag("xiaxia_choices").performScrollToNode(hasTestTag("xiaxia_skin_INK"))
        tap("skin_INK")
        tap("apply")
        val apply = compose.onNodeWithTag("xiaxia_apply")
        apply.assertIsNotEnabled().performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithText("取消").assertIsNotEnabled()
        compose.onNodeWithText("恢复原有").assertIsNotEnabled()
        whileSaving()
        compose.runOnIdle {
            assertEquals(listOf(draft), attempts)
            assertTrue(writes.isEmpty())
            release.complete(Unit)
        }
        compose.onNodeWithText("保存失败", substring = true).assertExists()
        compose.onNodeWithText("取消").assertIsEnabled()
        compose.onNodeWithText("恢复原有").assertIsEnabled()
        afterFailure()
        apply.assertIsEnabled().performClick()
        compose.onNodeWithTag("xiaxia_choices").assertDoesNotExist()
        compose.runOnIdle {
            assertEquals(1, reads)
            assertEquals(listOf(draft, draft), attempts)
            assertEquals(listOf(draft), writes)
        }
    }

    @Test fun savingLocksSkinAndPaletteButKeepsPreviewInteractive() = checkHeldSave(
        whileSaving = {
            compose.onNodeWithTag("xiaxia_skin_BASE").assertIsNotEnabled().performTouchInput { click() }
            compose.onNodeWithText("沿用原配色").assertIsNotEnabled().performSemanticsAction(SemanticsActions.OnClick)
            compose.onNodeWithTag("xiaxia_try").assertIsEnabled().performClick()
            compose.onNodeWithText("已加入复习计划").assertExists()
        },
        afterFailure = {
            compose.onNodeWithTag("xiaxia_skin_INK").assertIsEnabled().assertIsSelected()
            compose.onNodeWithText("沿用原配色").assertIsEnabled().assertIsOff().performClick().assertIsOn()
            compose.onNodeWithText("沿用原配色").performClick().assertIsOff()
        }
    )

    @Test fun savingLocksKitAndAllOverrideChoices() = checkHeldSave(
        whileSaving = {
            tap("page_1")
            compose.onNodeWithText("减少动态效果").assertIsNotEnabled()
            compose.onNodeWithText("让 1 项单独搭配重新跟随套系").assertIsNotEnabled().performSemanticsAction(SemanticsActions.OnClick)
            compose.onNodeWithTag("xiaxia_kit_ORIGINAL").assertIsNotEnabled().performTouchInput { click() }
            tap("page_2")
            compose.onNodeWithTag("xiaxia_inherit").assertIsNotEnabled().performSemanticsAction(SemanticsActions.OnClick)
            compose.onNodeWithTag("xiaxia_original").assertIsNotEnabled().assertIsSelected()
        },
        afterFailure = {
            compose.onNodeWithTag("xiaxia_inherit").assertIsEnabled().performClick().assertIsSelected()
            compose.onNodeWithTag("xiaxia_original").assertIsEnabled().performClick().assertIsSelected()
            tap("page_1")
            compose.onNodeWithTag("xiaxia_kit_SPRING").assertIsEnabled().assertIsSelected()
            compose.onNodeWithText("减少动态效果").assertIsEnabled().assertIsOff()
            compose.onNodeWithText("让 1 项单独搭配重新跟随套系").assertIsEnabled()
        }
    )

    @Test fun savingIgnoresCrossSlotResultWithoutLosingSearchOrFocus() = checkHeldSave(
        whileSaving = {
            tap("page_2")
            val search = compose.onNodeWithTag("xiaxia_search")
            search.performTextInput("22-keyboard-cat")
            val result = compose.onNodeWithTag("xiaxia_22-keyboard-cat")
            compose.onNodeWithTag("xiaxia_try").assertExists()
            search.assertIsFocused()
            result.performSemanticsAction(SemanticsActions.OnClick)
            compose.onNodeWithTag("xiaxia_try").assertExists()
            search.assertIsFocused()
            result.assertIsNotEnabled()
            compose.onNodeWithText("恢复原有").performSemanticsAction(SemanticsActions.OnClick)
            search.assertTextContains("22-keyboard-cat").assertIsFocused()
        },
        afterFailure = {
            compose.onNodeWithTag("xiaxia_22-keyboard-cat").assertIsEnabled().assertIsNotSelected()
            compose.onNodeWithText("清空").performClick()
            compose.onNodeWithTag("xiaxia_original").assertIsSelected()
        }
    )

    @Test fun savingDoesNotScrollCompactChoicesBackToPreview() {
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                // 外层承接预览宿主的全屏最小尺寸，内层才可缩短到紧凑布局。
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.height(500.dp)) {
                        XiaxiaStudio(XiaxiaMix(), saving = true, error = false, onClose = {}, onApply = {})
                    }
                }
            }
        }
        val list = compose.onNodeWithTag("xiaxia_choices")
        fun position() = list.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        compose.onNodeWithTag("xiaxia_try").assertExists()
        list.performScrollToNode(hasTestTag("xiaxia_skin_Y2K"))
        compose.onNodeWithTag("xiaxia_try").assertIsNotDisplayed()
        val before = position()
        assertTrue(before > 0f)
        compose.onNodeWithTag("xiaxia_skin_Y2K").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(before, position(), 0f)
    }

    @Test fun failedSaveKeepsDraftAndAllowsRetry() {
        var attempts = 0
        var reads = 0
        var applied = XiaxiaMix()
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                XiaxiaStudioEntry(XiaxiaMix()) {
                    reads++
                    XiaxiaStudioEdit(XiaxiaMix()) { mix ->
                        if (++attempts == 1) throw java.io.IOException()
                        applied = mix
                    }
                }
            }
        }
        tap("open")
        tap("skin_INK")
        tap("apply")
        compose.onNodeWithText("保存失败", substring = true).assertExists()
        compose.onNodeWithTag("xiaxia_skin_INK").assertIsSelected()
        tap("apply")
        compose.runOnIdle {
            assertEquals(XiaxiaSkin.INK, applied.skin)
            assertEquals(1, reads)
            assertEquals(2, attempts)
        }
    }

    @Test fun largeTypeCanSelectLastStyleAndSave() {
        var applied = XiaxiaMix()
        compose.setContent {
            CampusPreviewHarness(fontScale = 2f, reduceMotion = true) {
                XiaxiaStudio(XiaxiaMix(), false, false, {}) { applied = it }
            }
        }
        compose.onNodeWithTag("xiaxia_choices").performScrollToNode(hasTestTag("xiaxia_skin_Y2K"))
        tap("skin_Y2K")
        compose.onNodeWithTag("xiaxia_apply").assertIsDisplayed().assertHeightIsAtLeast(TouchTargetTokens.MinTouchTarget)
        tap("apply")
        compose.runOnIdle { assertEquals(XiaxiaSkin.Y2K, applied.skin) }
    }

    @Test fun pullPreviewRunsLocalRefreshAndSupportsAnAccessibleButton() {
        var writes = 0
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                XiaxiaStudio(XiaxiaMix(kit = MotionKit.SPRING), false, false, {}) { writes++ }
            }
        }
        tap("page_2")
        compose.onNodeWithTag("slot_REFRESH").performScrollTo().performClick()
        compose.onNodeWithTag("xiaxia_pull").performTouchInput {
            swipe(percentOffset(.8f, .01f), percentOffset(.8f, .99f), 500)
        }
        compose.mainClock.advanceTimeBy(1300)
        compose.onNodeWithText("试用刷新 · 1").assertExists()
        tap("refresh")
        compose.mainClock.advanceTimeBy(1300)
        compose.onNodeWithText("试用刷新 · 2").assertExists()
        compose.runOnIdle { assertEquals(0, writes) }
    }

    @Test fun glassRingSupportsRotationAndAccessibleMaterialAndScaleChanges() {
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                XiaxiaStudio(XiaxiaMix(), false, false, {}) {}
            }
        }
        tap("page_2")
        compose.onNodeWithTag("xiaxia_search").performTextInput("25-tool-spline")
        tap("25-tool-spline")
        val ring = compose.onNodeWithTag("xiaxia_ring")
        ring.assertContentDescriptionEquals("虹彩玻璃环").performTouchInput { swipeLeft() }
        ring.performClick().assert(SemanticsMatcher.expectValue(
            androidx.compose.ui.semantics.SemanticsProperties.StateDescription, "鎏金 · 100%"))
        val actions = ring.fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.CustomActions]
        compose.runOnIdle { actions.first { it.label == "放大" }.action() }
        ring.assert(SemanticsMatcher.expectValue(
            androidx.compose.ui.semantics.SemanticsProperties.StateDescription, "鎏金 · 120%"))
    }

    @Test fun reducedMotionAllowsManualStoryboardSeekingWithoutPlayback() {
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                XiaxiaStudio(XiaxiaMix(), false, false, {}) {}
            }
        }
        tap("page_2")
        compose.onNodeWithTag("xiaxia_search").performTextInput("14-flock-formations")
        tap("14-flock-formations")
        compose.onNodeWithTag("xiaxia_story").assertIsDisplayed()
        compose.onNodeWithTag("xiaxia_play").assertDoesNotExist()
        val seek = compose.onNodeWithTag("xiaxia_seek")
        seek.performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(.25f) }
        compose.mainClock.advanceTimeBy(2000)
        seek.assertRangeInfoEquals(androidx.compose.ui.semantics.ProgressBarRangeInfo(.25f, 0f..1f))
    }

    @Test fun everySavedChoiceMountsItsActualSample() {
        var item by mutableStateOf(XiaxiaCatalog.all.first())
        compose.setContent {
            CampusPreviewHarness(reduceMotion = false) {
                val selected = item
                key(selected.id) {
                    val mix = XiaxiaMix(overrides = mapOf(selected.slot to selected.id))
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        StudioSample(XiaxiaMix.decode(mix.encode()), selected.slot)
                    }
                }
            }
        }
        for (effect in XiaxiaCatalog.all) {
            compose.runOnIdle { item = effect }
            compose.waitForIdle()
            val title = compose.onNodeWithText("${effect.slot.title} · ${effect.title}", substring = true)
            try {
                title.assertIsDisplayed()
            } catch (failure: AssertionError) {
                throw AssertionError("${effect.id} 标题未显示，当前预览 ${compose.onRoot().printToString().take(450)}", failure)
            }
            if (!effect.upstreamInteractive) compose.onNodeWithTag("xiaxia_seek").assertExists()
            when (effect.slot) {
                MotionSlot.SLIDER -> compose.onNodeWithTag("xiaxia_slider").assertExists()
                MotionSlot.REFRESH -> compose.onNodeWithTag("xiaxia_refresh").assertHasClickAction()
                MotionSlot.INPUT -> compose.onNode(hasSetTextAction()).assertExists()
                MotionSlot.BUTTON -> compose.onNodeWithTag("xiaxia_try").assertHasClickAction()
                else -> Unit
            }
        }
    }

    @Test fun lightStudio() = capture(false, 1f)
    @Test fun darkMixedStudio() = capture(true, 1f)
    @Test fun largeQuietStudio() = capture(false, 2f)

    private fun capture(dark: Boolean, scale: Float) {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CampusPreviewHarness(darkTheme = dark, fontScale = scale, reduceMotion = true) {
                XiaxiaStudio(SettingsThemePreviewFixtures.quiet.prefs.xiaxia, false, false, {}) {}
            }
        }
        compose.mainClock.advanceTimeByFrame()
        compose.onRoot().captureRoboImage()
    }

    @Test fun restoreDraftSamplesAndSearchAcrossPageChanges() {
        var applied: XiaxiaMix? = null
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                XiaxiaStudio(XiaxiaMix(), false, false, {}) { applied = it }
            }
        }
        tap("page_2")
        val search = compose.onNodeWithTag("xiaxia_search")
        search.performTextInput("拉动加减")
        tap("38-count-drag")
        compose.onNodeWithTag("xiaxia_plus").performClick()
        compose.onNodeWithContentDescription("11项").assertExists()
        tap("page_1")
        tap("kit_LIGHT")
        tap("page_0")
        tap("skin_INK")
        tap("page_2")
        search.assertTextContains("拉动加减")
        compose.onNodeWithContentDescription("11项").assertExists()
        search.performTextReplacement("长按加速")
        tap("38-count-hold")
        compose.onNodeWithContentDescription("9项").assertExists()
        search.performTextReplacement("拉动加减")
        tap("38-count-drag")
        compose.onNodeWithContentDescription("11项").assertExists()
        compose.runOnIdle { assertNull(applied) }
        tap("apply")
        compose.runOnIdle {
            assertEquals(XiaxiaMix(XiaxiaSkin.INK, MotionKit.LIGHT,
                mapOf(MotionSlot.COUNT to "38-count-drag")), applied)
        }
    }

    @Test fun resizingWithKeyboardKeepsSearchAndPreviewInputReachable() {
        var height by mutableIntStateOf(810)
        var result: XiaxiaMix? = null
        var appliedCount = 0
        var density = 0f
        val measuredHeightsPx = mutableListOf<Int>()
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                density = androidx.compose.ui.platform.LocalDensity.current.density
                Box(Modifier.height(height.dp).onSizeChanged { measuredHeightsPx += it.height }) {
                    XiaxiaStudio(XiaxiaMix(), false, false, {}) {
                        appliedCount++
                        result = it
                    }
                }
            }
        }
        fun assertMeasuredHeight(expectedDp: Int) {
            compose.runOnIdle {
                val expectedPx = (expectedDp * density).roundToInt()
                val actualPx = measuredHeightsPx.lastOrNull() ?: -1
                assertEquals(
                    "定高容器请求 ${expectedDp}dp，实测 ${actualPx}px，按 ${density} density 应为 ${expectedPx}px",
                    expectedPx,
                    actualPx
                )
            }
        }

        assertMeasuredHeight(810)
        tap("page_2")
        val search = compose.onNodeWithTag("xiaxia_search")
        search.performTextInput("小猫")
        compose.runOnIdle { height = 275 }
        compose.waitForIdle()
        assertMeasuredHeight(275)
        search.assertIsFocused().performScrollTo().assertIsDisplayed().performTextInput("陪打字")
        search.assertTextContains("小猫陪打字").assertIsFocused()
        search.performImeAction()
        search.assertIsNotFocused()
        search.performTextReplacement("22-keyboard-cat").assertIsNotFocused()
        val list = compose.onNodeWithTag("xiaxia_choices")
        list.performScrollToNode(hasTestTag("xiaxia_22-keyboard-cat"))
        tap("22-keyboard-cat")
        compose.onNodeWithTag("xiaxia_22-keyboard-cat").assertIsSelected()
        compose.runOnIdle { height = 810 }
        compose.waitForIdle()
        assertMeasuredHeight(810)
        val input = compose.onNodeWithTag("xiaxia_input")
        input.performScrollTo().performTextInput("高等")
        compose.runOnIdle { height = 275 }
        compose.waitForIdle()
        assertMeasuredHeight(275)
        input.assertIsFocused().performScrollTo().assertIsDisplayed().performTextInput("数学")
        input.performImeAction()
        input.assertIsNotFocused().assertTextContains("高等数学")
        compose.onNodeWithTag("xiaxia_apply").assertIsDisplayed().assertIsEnabled()
        tap("apply")
        compose.runOnIdle {
            assertEquals(1, appliedCount)
            assertEquals("22-keyboard-cat", result?.effect(MotionSlot.INPUT)?.id)
        }
    }
}
