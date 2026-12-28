package cn.edu.haut.campus.feature.settings

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.CampusServicesRepository
import cn.edu.haut.campus.core.database.HomeCardLayout
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.XiaxiaMix
import cn.edu.haut.campus.core.model.XiaxiaSkin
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

    private enum class FirstWrite { CONFLICT, ERROR, DELAY_RECEIPT, SAVE }
    private lateinit var services: CampusServicesRepository
    private lateinit var defaults: HomeCardLayout
    private lateinit var scroll: ScrollState
    private val jobs = mutableListOf<Job>()
    private val committed = CompletableDeferred<Unit>()
    private val release = CompletableDeferred<Unit>()
    private var feedback by mutableStateOf<String?>(null)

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

    private fun withEditor(first: FirstWrite, large: Boolean = true, check: () -> Unit) {
        val sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        val active = storage { sessions.initialize() }
        services = active.repository.campusServicesRepository
        val before = stored()
        try {
            storage {
                services.resetHomeCardLayout()
                services.setXiaxiaMix(XiaxiaMix(), sessions.captureXiaxiaMixWriteToken(active))
            }
            defaults = HomeCardLayout(stored())
            // 保留真实偏好订阅与路由，仅在布局写入口安排另一笔修改、I/O 故障或延后返回。
            val factory = viewModelFactory {
                initializer {
                    SettingsThemeViewModel(active, sessions, services.preferencesFlow) { wipe, expected, next, current ->
                        jobs += currentCoroutineContext().job
                        val initial = jobs.size == 1
                        if (initial && first == FirstWrite.CONFLICT) {
                            services.updateHomeCardLayout(defaults.order.reversed(), defaults.hidden, defaults.fullWidth)
                        }
                        if (initial && first == FirstWrite.ERROR) throw IOException("模拟布局写入失败")
                        val saved = services.commitHomeCardLayout(wipe, expected, next, current)
                        if (initial && first == FirstWrite.DELAY_RECEIPT) {
                            committed.complete(Unit)
                            release.await()
                        }
                        saved
                    }
                }
            }
            compose.setContent {
                CampusPreviewHarness(fontScale = if (large) 2f else 1f, reduceMotion = large) {
                    val key = SettingsThemeViewModel.key(active)
                    val owner = rememberSettingsSessionViewModelStoreOwner(key)
                    viewModel<SettingsThemeViewModel>(viewModelStoreOwner = owner, key = key, factory = factory)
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
                            SettingsThemeRouteSection(active.repository, { feedback = it }, { feedback }, {}, owner)
                            Spacer(Modifier.height(900.dp))
                        }
                    )
                }
            }
            compose.waitUntil(10_000L) { compose.onAllNodesWithText("调整卡片").fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("调整卡片").assertIsNotDisplayed().performScrollTo().assertIsDisplayed().performClick()
            check()
        } finally {
            release.complete(Unit)
            storage {
                jobs.toList().joinAll()
                services.updateHomeCardLayout(before.homeCardOrder, before.hiddenHomeCards, before.fullWidthHomeCards)
                services.setXiaxiaMix(before.xiaxia, sessions.captureXiaxiaMixWriteToken(active))
            }
        }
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

    @Test fun lateLayoutSuccessDoesNotReplaceNewerStudioReceipt() = withEditor(FirstWrite.DELAY_RECEIPT) {
        edit(wait = false)
        storage { committed.await() }
        assertEquals(defaults.order[1], stored().homeCardOrder.first())
        compose.onNodeWithTag("xiaxia_open").performScrollTo().assertIsDisplayed().performClick()
        compose.waitUntil(10_000L) { compose.onAllNodesWithTag("xiaxia_choices").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("xiaxia_choices").performScrollToNode(hasTestTag("xiaxia_skin_MONO"))
        compose.onNodeWithTag("xiaxia_skin_MONO").performClick()
        compose.onNodeWithTag("xiaxia_apply").assertIsDisplayed().performClick()
        val mixReceipt = "已保存当前档案的界面与动效搭配"
        compose.waitUntil(10_000L) { feedback == mixReceipt }
        compose.onNodeWithTag("xiaxia_choices").assertDoesNotExist()
        val offset = compose.runOnIdle { scroll.value }
        release.complete(Unit)
        storage { jobs.first().join() }
        verifyReceipt(mixReceipt, offset)
        assertEquals(XiaxiaSkin.MONO, stored().xiaxia.skin)
        val resetOffset = edit(reset = true)
        verifyReceipt("已恢复默认首页卡片布局", resetOffset)
        assertEquals(XiaxiaSkin.MONO, stored().xiaxia.skin)
        assertEquals(defaults, HomeCardLayout(stored()))
    }
}
