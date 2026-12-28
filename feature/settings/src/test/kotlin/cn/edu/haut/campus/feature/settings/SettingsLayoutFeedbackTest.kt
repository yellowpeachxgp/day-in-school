package cn.edu.haut.campus.feature.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.CampusServicesRepository
import cn.edu.haut.campus.core.database.HomeCardLayout
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.HomeCardModule
import cn.edu.haut.campus.core.model.XiaxiaMix
import cn.edu.haut.campus.core.model.XiaxiaSkin
import cn.edu.haut.campus.feature.settings.SettingsLayoutDeliveryProbe.Mode
import cn.edu.haut.campus.feature.settings.SettingsLayoutDeliveryProbe.Pending
import cn.edu.haut.campus.feature.settings.root.theme.SettingsThemeRouteSection
import cn.edu.haut.campus.feature.settings.root.theme.SettingsThemeViewModel
import cn.edu.haut.campus.feature.settings.state.rememberSettingsSessionViewModelStoreOwner
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w320dp-h568dp-320dpi")
class SettingsLayoutFeedbackTest {
    @get:Rule val compose = createComposeRule()

    private enum class FirstWrite {
        CONFLICT, ERROR, DELAY_RECEIPT, SAVE,
        HOLD, HOLD_THEN_ERROR, BEFORE_TRANSFORM, AFTER_TRANSFORM
    }
    private lateinit var services: CampusServicesRepository
    private lateinit var model: SettingsThemeViewModel
    private lateinit var defaults: HomeCardLayout
    private lateinit var scroll: ScrollState
    private val jobs = mutableListOf<Job>()
    private val paused = CompletableDeferred<Unit>()
    private val release = CompletableDeferred<Unit>()
    private val firstResult = CompletableDeferred<Boolean>()
    private var feedback by mutableStateOf<String?>(null)
    private var mounted by mutableStateOf(true)
    private val receipts = mutableListOf<String>()

    private fun <T> storage(block: suspend () -> T): T = runBlocking {
        withTimeout(30_000L) {
            val work = async(Dispatchers.IO) { block() }
            while (!work.isCompleted) {
                ShadowLooper.shadowMainLooper().idle()
                yield()
            }
            work.await()
        }
    }

    private fun stored() = storage { services.preferencesFlow.first() }

    private suspend fun pauseWrite() {
        paused.complete(Unit)
        release.await()
    }

    // 只在测试中装饰当前档案的真实存储。两处暂停都在擦除屏障内，后者已转换但尚未落盘。
    private suspend fun holdTransform(after: Boolean, commit: suspend () -> Boolean): Boolean {
        val store = services.javaClass.getDeclaredField("appPreferencesStore").apply {
            isAccessible = true
        }.get(services)
        val field = store.javaClass.getDeclaredField("preferences").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val delegate = field.get(store) as DataStore<Preferences>
        val held = object : DataStore<Preferences> by delegate {
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                if (!after) pauseWrite()
                return delegate.updateData { prefs ->
                    transform(prefs).also { if (after) pauseWrite() }
                }
            }
        }
        field.set(store, held)
        return try {
            commit()
        } finally {
            field.set(store, delegate)
        }
    }

    private fun withEditor(
        first: FirstWrite,
        large: Boolean = true,
        initialLayout: (() -> HomeCardLayout)? = null,
        mix: XiaxiaMix = XiaxiaMix(),
        probe: SettingsLayoutDeliveryProbe? = null,
        check: () -> Unit
    ) {
        val sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        val active = storage { sessions.initialize() }
        services = active.repository.campusServicesRepository
        val before = stored()
        try {
            storage {
                services.resetHomeCardLayout()
                services.setXiaxiaMix(mix, sessions.captureXiaxiaMixWriteToken(active))
            }
            defaults = HomeCardLayout(stored())
            initialLayout?.invoke()?.let { layout ->
                storage { services.updateHomeCardLayout(layout.order, layout.hidden, layout.fullWidth) }
            }
            // 保留真实偏好订阅与路由，仅在布局写入口安排另一笔修改、I/O 故障或延后返回。
            val factory = viewModelFactory {
                initializer {
                    val source = probe?.observe(services.preferencesFlow, defaults.copy(order = movedOrder()))
                        ?: services.preferencesFlow
                    SettingsThemeViewModel(active, sessions, source) { wipe, expected, next, current ->
                        jobs += currentCoroutineContext().job
                        val initial = jobs.size == 1
                        if (initial && first == FirstWrite.CONFLICT) {
                            services.updateHomeCardLayout(defaults.order.reversed(), defaults.hidden, defaults.fullWidth)
                        }
                        if (initial && first == FirstWrite.ERROR) throw IOException("模拟布局写入失败")
                        if (!initial && first == FirstWrite.HOLD_THEN_ERROR) throw IOException("模拟后一次布局写入失败")
                        suspend fun commit() = services.commitHomeCardLayout(wipe, expected, next, current)
                        if (!initial) return@SettingsThemeViewModel commit()
                        val saved = when (first) {
                            FirstWrite.HOLD, FirstWrite.HOLD_THEN_ERROR -> {
                                pauseWrite()
                                commit()
                            }
                            FirstWrite.BEFORE_TRANSFORM -> holdTransform(after = false, ::commit)
                            FirstWrite.AFTER_TRANSFORM -> holdTransform(after = true, ::commit)
                            else -> commit()
                        }
                        firstResult.complete(saved)
                        if (first == FirstWrite.DELAY_RECEIPT) pauseWrite()
                        saved
                    }
                }
            }
            compose.setContent {
                if (!mounted) return@setContent
                CampusPreviewHarness(fontScale = if (large) 2f else 1f, reduceMotion = large) {
                    val key = SettingsThemeViewModel.key(active)
                    val owner = rememberSettingsSessionViewModelStoreOwner(key)
                    model = viewModel(viewModelStoreOwner = owner, key = key, factory = factory)
                    scroll = rememberScrollState()
                    SettingsRootScaffold(
                        showSystemSettingsMenu = true, hasExternalBack = false,
                        activeSchoolName = "示例学校", activeProfileLabel = "示例档案",
                        versionText = "测试版", teachingWeek = null,
                        feedbackText = feedback, scrollState = scroll,
                        onNavigateBack = {}, onOpenSystemSettings = {}, onNavigateToImporter = {},
                        onShowImportHistory = {}, onDismissFeedback = { feedback = null },
                        profileHomeContent = {},
                        systemSettingsContent = {
                            val section: @Composable () -> Unit = {
                                SettingsThemeRouteSection(active.repository, {
                                    if (it != null) receipts += it
                                    feedback = it
                                }, { feedback }, {}, owner)
                            }
                            if (probe == null) section() else probe.Screen(model, section)
                            Spacer(Modifier.height(900.dp))
                        }
                    )
                }
            }
            openEditor()
            check()
        } finally {
            release.complete(Unit)
            probe?.release?.complete(Unit)
            storage {
                jobs.toList().joinAll()
                services.updateHomeCardLayout(before.homeCardOrder, before.hiddenHomeCards, before.fullWidthHomeCards)
                services.setXiaxiaMix(before.xiaxia, sessions.captureXiaxiaMixWriteToken(active))
            }
        }
    }

    private fun openEditor() {
        compose.waitUntil(10_000L) { compose.onAllNodesWithText("调整卡片").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("调整卡片").assertIsNotDisplayed().performScrollTo().assertIsDisplayed().performClick()
    }

    private fun edit(reset: Boolean = false, wait: Boolean = true): Int {
        val index = jobs.size
        val target = if (reset) compose.onNodeWithText("恢复默认") else compose.onNodeWithContentDescription("下移 近期考试")
        target.performScrollTo().assertIsDisplayed().assertHasClickAction()
        val offset = compose.runOnIdle { scroll.value }
        assertTrue(offset > 0)
        target.performClick()
        compose.waitUntil(10_000L) { jobs.size > index && (!wait || jobs[index].isCompleted) }
        compose.waitForIdle()
        return offset
    }

    // 只滚动到编辑操作。回执必须自行进入视口，正文、关闭按钮都不能被裁掉。
    private fun verifyReceipt(message: String, offset: Int) {
        compose.runOnIdle {
            assertEquals(message, feedback)
            assertEquals(offset, scroll.value)
        }
        val body = compose.onNodeWithText(message).assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.LiveRegion, LiveRegionMode.Polite))
        val ack = compose.onNodeWithTag("settings_root_feedback_dismiss").assertIsDisplayed()
            .assertTextEquals("知道了").assertHasClickAction().assertHeightIsAtLeast(TouchTargetTokens.MinTouchTarget)
        val screen = compose.onNodeWithTag("settings_root_container").getUnclippedBoundsInRoot()
        val card = compose.onNodeWithTag("settings_root_feedback_card").getUnclippedBoundsInRoot()
        assertTrue(card.top >= screen.top && card.bottom <= screen.bottom)
        val label = compose.onNodeWithText("知道了", useUnmergedTree = true).assertIsDisplayed()
        for ((index, node) in listOf(body, label).withIndex()) {
            val rect = node.getUnclippedBoundsInRoot()
            assertTrue(rect.top >= card.top && rect.bottom <= card.bottom && rect.left >= card.left && rect.right <= card.right)
            val visible = node.fetchSemanticsNode().boundsInRoot
            val layouts = mutableListOf<TextLayoutResult>()
            node.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            with(layouts.single()) {
                // 语义排版的段落可能宽于按内容测量的节点，居中行的右端还包含行首空白。
                // 对照实际可见区域检查各行字宽、行底、省略和末字符，允许取整差一像素。
                val width = (0 until lineCount).maxOf { getLineRight(it) - getLineLeft(it) }
                val bottom = getLineBottom(lineCount - 1)
                val geometry = "排版 $index ${size.width} ${size.height} $lineCount $width $bottom " +
                    "${visible.width} ${visible.height}"
                assertTrue(geometry, width <= visible.width + 1 && bottom <= visible.height + 1)
                assertFalse(geometry, didOverflowHeight || (0 until lineCount).any { isLineEllipsized(it) })
                assertEquals(geometry, layoutInput.text.length, getLineEnd(lineCount - 1))
            }
        }
        val writes = jobs.size
        ack.performTouchInput { click() }
        compose.onNodeWithTag("settings_root_feedback_card").assertDoesNotExist()
        compose.runOnIdle {
            assertNull(feedback)
            assertEquals(offset, scroll.value)
            assertEquals(writes, jobs.size)
        }
    }

    @Test fun conflictKeepsOtherOrderAndCanBeDismissed() = withEditor(FirstWrite.CONFLICT) {
        val offset = edit()
        assertEquals(defaults.order.reversed(), stored().homeCardOrder)
        verifyReceipt("首页卡片布局已变化，本次操作未保存，请重新调整", offset)
    }

    @Test fun failedSaveIsVisibleAndCanBeDismissed() = withEditor(FirstWrite.ERROR) {
        val offset = edit()
        assertEquals(defaults, HomeCardLayout(stored()))
        verifyReceipt("卡片布局保存失败，请重试", offset)
    }

    @Test fun retryReplacesErrorWithSavedReceipt() = withEditor(FirstWrite.ERROR) {
        edit()
        assertEquals("卡片布局保存失败，请重试", feedback)
        assertEquals(defaults, HomeCardLayout(stored()))
        val offset = edit()
        assertEquals(defaults.order[1], stored().homeCardOrder.first())
        compose.onNodeWithText("卡片布局保存失败，请重试").assertDoesNotExist()
        verifyReceipt("已更新首页卡片布局", offset)
    }

    @Test fun restoreReplacesSuccessAndKeepsEditorOpen() = withEditor(FirstWrite.SAVE) {
        edit()
        assertEquals("已更新首页卡片布局", feedback)
        assertEquals(defaults.order[1], stored().homeCardOrder.first())
        compose.waitUntil(10_000L) { compose.onAllNodesWithText("2. 近期考试").fetchSemanticsNodes().isNotEmpty() }
        val offset = edit(reset = true)
        assertEquals(defaults, HomeCardLayout(stored()))
        verifyReceipt("已恢复默认首页卡片布局", offset)
        compose.onNodeWithText("恢复默认").assertIsDisplayed()
    }

    @Test
    @Config(qualifiers = "w412dp-h915dp-440dpi")
    fun regularScreenShowsSavedReceiptWithMotion() = withEditor(FirstWrite.SAVE, large = false) {
        verifyReceipt("已更新首页卡片布局", edit())
    }

    private fun movedOrder() = defaults.order.toMutableList().apply { add(1, removeAt(0)) }

    @Test fun layoutMoveListCommitsOnlyValidSteps() = checkMoveButtons(deck = false)
    @Test fun layoutMoveInkDeckKeepsTheMovedCardOpen() = checkMoveButtons(deck = true)

    private fun checkMoveButtons(deck: Boolean) = withEditor(
        FirstWrite.SAVE,
        mix = if (deck) XiaxiaMix(skin = XiaxiaSkin.INK) else XiaxiaMix()
    ) {
        val last = defaults.order.lastIndex
        val tail = requireNotNull(HomeCardModule.fromId(defaults.order.last())).title
        val penultimate = requireNotNull(HomeCardModule.fromId(defaults.order[last - 1])).title
        fun select(index: Int) {
            if (!deck) return
            compose.onNodeWithTag("xiaxia_deck").performScrollTo().performScrollToIndex(index)
            compose.onNodeWithTag("xiaxia_deck_${defaults.order[index]}")
                .performSemanticsAction(SemanticsActions.OnClick).assertIsSelected()
        }
        fun verify(order: List<String>, writes: Int) {
            compose.waitForIdle()
            assertEquals(writes, jobs.size)
            assertEquals(List(writes) { "已更新首页卡片布局" }, receipts)
            assertEquals(defaults.copy(order = order), HomeCardLayout(stored()))
        }
        fun awaitRow(row: String, writes: Int) {
            compose.waitUntil(10_000L) {
                jobs.size >= writes && jobs.all { it.isCompleted } &&
                    compose.onAllNodesWithText(row).fetchSemanticsNodes().isNotEmpty()
            }
        }
        // 卡槽的选择属于卡片本身，移动按钮不能继承选中或未选中状态。
        val issues = mutableListOf<String>()
        fun arrow(name: String, enabled: Boolean) = compose.onNodeWithContentDescription(name).apply {
            performScrollTo().assertIsDisplayed()
                .assertWidthIsAtLeast(TouchTargetTokens.MinTouchTarget)
                .assertHeightIsAtLeast(TouchTargetTokens.MinTouchTarget)
            val config = fetchSemanticsNode().config
            assertEquals(listOf(name), config[SemanticsProperties.ContentDescription])
            assertNull("按钮不应再朗读箭头字符", config.getOrNull(SemanticsProperties.Text))
            val role = config.getOrNull(SemanticsProperties.Role)
            if (role != Role.Button) issues += "$name 角色为 $role"
            if (config.getOrNull(SemanticsProperties.Selected) != null ||
                config.getOrNull(SemanticsProperties.StateDescription) != null
            ) issues += "$name 带选择态"
            if ((config.getOrNull(SemanticsProperties.Disabled) == null) != enabled) issues += "$name 可用性不符"
            if (enabled) assertHasClickAction()
            else {
                performTouchInput { click() }
                performSemanticsAction(SemanticsActions.OnClick)
            }
        }

        select(0)
        arrow("上移 近期考试", false)
        select(last)
        arrow("下移 $tail", false)
        verify(defaults.order, 0)

        select(1)
        arrow("下移 自习专注", true)
        arrow("上移 自习专注", true).performClick()
        awaitRow("1. 自习专注", 1)
        arrow("上移 自习专注", false)
        arrow("下移 自习专注", true)
        verify(movedOrder(), 1)

        select(last - 1)
        arrow("下移 $penultimate", true).performClick()
        awaitRow("${last + 1}. $penultimate", 2)
        arrow("下移 $penultimate", false)
        arrow("上移 $penultimate", true)
        verify(movedOrder().apply { add(last - 1, removeAt(last)) }, 2)
        assertTrue(issues.joinToString(), issues.isEmpty())
    }

    private fun assertLayout(moved: Boolean, message: String, probe: SettingsLayoutDeliveryProbe? = null) {
        val order = if (moved) movedOrder() else defaults.order
        val layout = HomeCardLayout(stored())
        val row = if (moved) "2. 近期考试" else "1. 近期考试"
        compose.waitForIdle()
        assertEquals(message, feedback)
        compose.onNodeWithText(message).assertIsDisplayed()
        val target = defaults.copy(order = order)
        assertEquals("提示对应的布局必须保留在存储中", target, layout)
        var found = false
        try {
            // 两个受控暂停点和最终行共用原有时限。原冲突用例只观察，不暂停。
            compose.waitUntil(10_000L) {
                if (probe != null && probe.mode != Mode.LIVE && !advanceDelivery(probe, target)) {
                    return@waitUntil false
                }
                found = compose.onAllNodesWithText(row).fetchSemanticsNodes().isNotEmpty()
                found
            }
        } catch (timeout: ComposeTimeoutException) {
            if (probe == null) throw timeout
            throw AssertionError(probe.diagnose(model, target, found).message, timeout)
        }
        compose.onNodeWithText(row).performScrollTo().assertIsDisplayed()
        if (probe != null) {
            val result = probe.diagnose(model, target, found)
            assertNull(result.message, result.pending)
            assertEquals(target, HomeCardLayout(model.uiState.value.prefs))
            assertEquals(listOf(message), receipts)
            assertEquals(2, jobs.size)
            compose.onNodeWithText("1. 近期考试").assertDoesNotExist()
        }
    }

    private fun advanceDelivery(probe: SettingsLayoutDeliveryProbe, target: HomeCardLayout): Boolean {
        fun assertOldRow(pending: Pending) {
            compose.onNodeWithText("1. 近期考试").assertExists()
            compose.onNodeWithText("2. 近期考试").assertDoesNotExist()
            val result = probe.diagnose(model, target, false)
            assertEquals(result.message, pending, result.pending)
            assertTrue(result.message, probe.pageShows(defaults))
        }
        if (!probe.release.isCompleted) {
            if (!probe.emitted) return false
            assertFalse(probe.forwarded)
            assertEquals(defaults, HomeCardLayout(model.uiState.value.prefs))
            assertOldRow(Pending.RELEASE)
            if (probe.mode == Mode.HOLD_AND_STOP) {
                compose.runOnIdle { probe.moveTo(Lifecycle.State.CREATED) }
                compose.waitForIdle()
                assertTrue(probe.stopped)
            }
            probe.release.complete(Unit)
            return false
        }
        if (probe.mode == Mode.HOLD_AND_STOP && probe.stopped) {
            val state = model.uiState.value
            if (!state.preferencesLoaded || HomeCardLayout(state.prefs) != target) return false
            assertTrue(probe.forwarded)
            // 视图模型已收到新顺序，暂停收集的页面必须仍显示原行。
            compose.waitForIdle()
            assertOldRow(Pending.LIFECYCLE)
            compose.runOnIdle { probe.moveTo(Lifecycle.State.RESUMED) }
            return false
        }
        return true
    }

    @Test fun layoutOrderResetBeatsHeldSave() = checkOvertake(resetFirst = false)
    @Test fun layoutOrderSaveBeatsHeldReset() = checkOvertake(resetFirst = true)
    @Test fun layoutOrderFailedResetDoesNotReviveSave() = checkOvertake(resetFirst = false, fail = true)
    @Test fun layoutOrderFailedSaveDoesNotReviveReset() = checkOvertake(resetFirst = true, fail = true)

    @Test fun layoutOrderOlderCoroutineStartsAfterReset() = withEditor(FirstWrite.SAVE) {
        // 单独控制协程启动顺序。旧操作只完成路由的同步登记，新操作经真实按钮先执行完。
        val startOld = compose.runOnIdle {
            val moved = defaults.copy(order = defaults.order.reversed())
            requireNotNull(model.prepareHomeCardLayout(model.uiState.value, moved))
        }
        assertTrue(jobs.isEmpty())
        edit(reset = true)
        val message = "已恢复默认首页卡片布局"
        assertLayout(false, message)
        assertFalse(storage { startOld() })
        assertEquals("迟启动的旧协程不应到达写入口", 1, jobs.size)
        assertLayout(false, message)
    }

    private fun checkOvertake(resetFirst: Boolean, fail: Boolean = false) =
        withEditor(
            if (fail) FirstWrite.HOLD_THEN_ERROR else FirstWrite.HOLD,
            initialLayout = if (resetFirst && fail) ({ defaults.copy(order = movedOrder()) }) else null
        ) {
            edit(reset = resetFirst, wait = false)
            storage { paused.await() }
            edit(reset = !resetFirst)
            val message = when {
                fail -> "卡片布局保存失败，请重试"
                resetFirst -> "已更新首页卡片布局"
                else -> "已恢复默认首页卡片布局"
            }
            assertFalse(jobs.first().isCompleted)
            assertLayout(resetFirst, message)
            release.complete(Unit)
            storage { jobs.first().join() }
            assertLayout(resetFirst, message)
            assertFalse(storage { firstResult.await() })
        }

    @Test fun layoutResetLeaveBeforeTransformKeepsCustomLayout() = checkResetOnLeave(approved = false)
    @Test fun layoutResetLeaveAfterTransformFinishesWithoutReceipt() = checkResetOnLeave(approved = true)

    private fun checkResetOnLeave(approved: Boolean) {
        fun custom() = HomeCardLayout(movedOrder(), setOf(defaults.order[2]), setOf(defaults.order[1]))
        withEditor(
            if (approved) FirstWrite.AFTER_TRANSFORM else FirstWrite.BEFORE_TRANSFORM,
            initialLayout = ::custom
        ) {
            assertEquals(custom(), HomeCardLayout(stored()))
            val previous = model
            edit(reset = true, wait = false)
            storage { paused.await() }
            // 真实按钮触发恢复，移出组合取消路由协程，放行存储后再重挂同档案。
            compose.runOnIdle { mounted = false }
            compose.waitForIdle()
            val reset = jobs.single()
            assertTrue(reset.isCancelled)
            assertFalse(reset.isCompleted)
            release.complete(Unit)
            storage { reset.join() }
            assertFalse("取消时写入口不能正常返回", firstResult.isCompleted)
            val expected = if (approved) defaults else custom()
            assertEquals(expected, HomeCardLayout(stored()))
            compose.runOnIdle { mounted = true }
            openEditor()
            assertNotSame(previous, model)
            assertEquals(expected, HomeCardLayout(model.uiState.value.prefs))
            val row = if (approved) "1. 近期考试" else "2. 近期考试"
            compose.onNodeWithText(row).performScrollTo().assertIsDisplayed()
            assertNull(feedback)
            assertTrue("离页提交不能发出成功或失败提示", receipts.isEmpty())
            edit(reset = true)
            assertLayout(false, "已恢复默认首页卡片布局")
            assertEquals(listOf("已恢复默认首页卡片布局"), receipts)
        }
    }

    @Test fun layoutOrderResetBeforeTransformRejectsSave() = checkTransform(approved = false)
    @Test fun layoutOrderResetAfterTransformConflicts() = checkTransform(approved = true)
    @Test fun layoutOrderResetAfterTransformConflictsBeforeDelivery() = checkTransform(true, Mode.HOLD)
    @Test fun layoutOrderResetAfterTransformConflictsWhileStopped() = checkTransform(true, Mode.HOLD_AND_STOP)

    private fun checkTransform(approved: Boolean, mode: Mode = Mode.LIVE) {
        val probe = if (approved) SettingsLayoutDeliveryProbe(mode) else null
        withEditor(if (approved) FirstWrite.AFTER_TRANSFORM else FirstWrite.BEFORE_TRANSFORM, probe = probe) {
            edit(wait = false)
            storage { paused.await() }
            edit(reset = true, wait = false)
            assertEquals(2, jobs.size)
            assertTrue(jobs.none { it.isCompleted })
            release.complete(Unit)
            storage { jobs.joinAll() }
            assertLayout(approved, if (approved) "首页卡片布局已变化，本次操作未保存，请重新调整" else "已恢复默认首页卡片布局", probe)
            assertEquals(approved, storage { firstResult.await() })
        }
    }

    @Test fun lateLayoutSuccessDoesNotReplaceNewerStudioReceipt() = checkStudio(FirstWrite.DELAY_RECEIPT)
    @Test fun layoutOrderStudioSuccessOnlySuppressesReceipt() = checkStudio(FirstWrite.HOLD)

    private fun checkStudio(first: FirstWrite) = withEditor(first) {
        edit(wait = false)
        storage { paused.await() }
        val position = if (first == FirstWrite.HOLD) 0 else 1
        assertEquals(defaults.order[position], stored().homeCardOrder.first())
        compose.onNodeWithTag("xiaxia_open").performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
        // 冻结搭配要异步读档案。推进主线程回调并区分读取错误与弹窗迟到，不重复点击。
        compose.waitUntil(10_000L) {
            ShadowLooper.shadowMainLooper().idle()
            compose.onNodeWithText("档案暂不可用，请稍后重试。").assertDoesNotExist()
            compose.onAllNodesWithTag("xiaxia_choices").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("xiaxia_choices").performScrollToNode(hasTestTag("xiaxia_skin_MONO"))
        compose.onNodeWithTag("xiaxia_skin_MONO").performClick()
        compose.onNodeWithTag("xiaxia_apply").assertIsDisplayed().performClick()
        val mixReceipt = "已保存当前档案的界面与动效搭配"
        compose.waitUntil(10_000L) {
            ShadowLooper.shadowMainLooper().idle()
            feedback == mixReceipt
        }
        compose.onNodeWithTag("xiaxia_choices").assertDoesNotExist()
        val offset = compose.runOnIdle { scroll.value }
        release.complete(Unit)
        storage { jobs.first().join() }
        verifyReceipt(mixReceipt, offset)
        assertTrue(storage { firstResult.await() })
        assertEquals(defaults.order[1], stored().homeCardOrder.first())
        compose.waitUntil(10_000L) { compose.onAllNodesWithText("2. 近期考试").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(XiaxiaSkin.MONO, stored().xiaxia.skin)
        val resetOffset = edit(reset = true)
        verifyReceipt("已恢复默认首页卡片布局", resetOffset)
        assertEquals(XiaxiaSkin.MONO, stored().xiaxia.skin)
        assertEquals(defaults, HomeCardLayout(stored()))
    }
}
