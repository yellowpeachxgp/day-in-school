package cn.edu.haut.campus.feature.settings

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.model.MotionKit
import cn.edu.haut.campus.core.model.MotionSlot
import cn.edu.haut.campus.core.model.XiaxiaMix
import cn.edu.haut.campus.core.model.XiaxiaSkin
import cn.edu.haut.campus.feature.settings.root.ui.StudioSample
import cn.edu.haut.campus.feature.settings.root.ui.XiaxiaStudio
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-320dpi")
class XiaxiaSampleStateTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var view: View
    private val writes = mutableListOf<XiaxiaMix>()
    private var open by mutableStateOf(true)

    private fun node(tag: String) = compose.onNodeWithTag("xiaxia_$tag")

    private fun choose(id: String) {
        node("search").performTextReplacement(id)
        node(id).performClick()
    }

    private fun show(id: String, reduced: Boolean = true) {
        compose.setContent {
            view = LocalView.current
            CampusPreviewHarness(reduceMotion = reduced) {
                if (open) XiaxiaStudio(XiaxiaMix(), false, false, { open = false }) { writes += it }
            }
        }
        node("page_2").performClick()
        choose(id)
    }

    private fun leaveAndReturn(tag: String) {
        node("page_1").performClick()
        node(tag).assertDoesNotExist()
        node("page_2").performClick()
        node(tag).assertIsDisplayed()
        compose.runOnIdle { assertTrue(writes.isEmpty()) }
    }

    @Test fun cardSampleIssue23UsesOnlyDeckActions() = checkCardDeck(
        XiaxiaMix(overrides = mapOf(MotionSlot.CARD to "23-card-arc"))
    )

    @Test fun cardSampleInkKitUsesOnlyDeckActions() = checkCardDeck(XiaxiaMix(kit = MotionKit.INK))

    @Test fun cardSampleInkSkinUsesOnlyDeckActions() = checkCardDeck(XiaxiaMix(skin = XiaxiaSkin.INK))

    private fun checkCardDeck(mix: XiaxiaMix) {
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) { StudioSample(mix, MotionSlot.CARD) }
        }
        node("deck").assertIsDisplayed()
        compose.onAllNodes(
            hasTestTag("xiaxia_deck") and hasAnyAncestor(hasClickAction()),
            useUnmergedTree = true
        ).assertCountEquals(0)
        val first = node("deck_课表")
        val next = node("deck_待办")
        first.assertIsNotSelected().assert(hasStateDescription("已收起")).performClick()
        first.assertIsSelected().assert(hasStateDescription("已展开"))
        next.performClick()
        first.assertIsNotSelected().assert(hasStateDescription("已收起"))
        next.assertIsSelected().assert(hasStateDescription("已展开")).performClick()
        next.assertIsNotSelected().assert(hasStateDescription("已收起"))
    }

    @Test fun cardSampleOriginalOverrideStillTogglesTheCard() {
        val mix = XiaxiaMix(kit = MotionKit.INK, overrides = mapOf(MotionSlot.CARD to XiaxiaMix.ORIGINAL))
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) { StudioSample(mix, MotionSlot.CARD) }
        }
        node("deck").assertDoesNotExist()
        compose.onNodeWithText("上午 · 高等数学").assertHasClickAction().performClick()
        compose.onNodeWithText("下午 · 图书馆复习").assertHasClickAction().performClick()
        compose.onNodeWithText("上午 · 高等数学").assertExists()
    }

    @Test fun reviewPlanSwitchInStudioOnlyUpdatesTheSample() {
        show("26-switch-jelly")
        checkReviewPlanSwitch()
        compose.runOnIdle { assertTrue(writes.isEmpty()) }
    }

    @Test fun reviewPlanSwitchInsideClickableCardTogglesOnce() {
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                StudioSample(XiaxiaMix(), null)
            }
        }
        checkReviewPlanSwitch()
    }

    private fun checkReviewPlanSwitch() {
        val toggle = compose.onNodeWithContentDescription("试用复习计划")
        toggle.assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
            .assertIsOff().assert(hasStateDescription("未加入")).assertHasClickAction()
        toggle.performClick()
        toggle.assertIsOn().assert(hasStateDescription("已加入"))
        compose.onNodeWithText("已加入复习计划").assertExists()
        node("try").assertTextContains("移除计划")
        toggle.performTouchInput { click() }
        toggle.assertIsOff().assert(hasStateDescription("未加入"))
        compose.onNodeWithText("今天的复习计划").assertExists()
        node("try").assertTextContains("加入计划").performClick()
        toggle.assertIsOn().assert(hasStateDescription("已加入"))
    }

    @Test fun onlyFinishedRefreshesSurviveAndClosingDiscardsThem() {
        show("36-pull-jelly")
        val refresh = node("refresh")
        refresh.performClick()
        compose.mainClock.advanceTimeBy(1300)
        refresh.assertTextContains("试用刷新 · 1").performClick()
        refresh.assertTextContains("正在刷新示例")
        leaveAndReturn("refresh")
        refresh.assertIsEnabled().assertTextContains("试用刷新 · 1")
        compose.mainClock.advanceTimeBy(1300)
        refresh.assertTextContains("试用刷新 · 1")
        choose("36-pull-duck")
        refresh.assertTextContains("试用刷新 · 0")
        choose("36-pull-jelly")
        refresh.assertTextContains("试用刷新 · 1")
        compose.onNodeWithText("取消").performClick()
        node("apply").assertDoesNotExist()
        compose.runOnIdle { open = true }
        node("page_2").performClick()
        choose("36-pull-jelly")
        refresh.assertTextContains("试用刷新 · 0")
        compose.runOnIdle { assertTrue(writes.isEmpty()) }
    }

    @Test fun ringRetainsMaterialScaleAndBothRotationAxes() {
        show("25-tool-spline")
        val ring = node("ring")
        fun adjust(label: String) {
            val actions = ring.fetchSemanticsNode().config[SemanticsActions.CustomActions]
            compose.runOnIdle { assertTrue(actions.single { it.label == label }.action()) }
        }
        // 只比较环的画布，角度没有读屏数值，不能只断言材质和缩放。
        fun image(): IntArray {
            val rect = ring.fetchSemanticsNode().boundsInRoot
            return compose.runOnIdle {
                val frame = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                view.draw(Canvas(frame))
                val width = rect.width.toInt()
                val height = rect.height.toInt()
                IntArray(width * height).also {
                    frame.getPixels(it, 0, width, rect.left.toInt(), rect.top.toInt(), width, height)
                }
            }
        }
        ring.performClick()
        adjust("放大")
        val initial = image()
        adjust("向右旋转")
        val turned = image()
        assertFalse(initial.contentEquals(turned))
        adjust("向上旋转")
        val tilted = image()
        assertFalse(turned.contentEquals(tilted))
        leaveAndReturn("ring")
        ring.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "鎏金 · 120%"))
        assertArrayEquals(tilted, image())
        node("apply").performClick()
        compose.runOnIdle {
            assertEquals(listOf(XiaxiaMix(overrides = mapOf(MotionSlot.LOADING to "25-tool-spline"))), writes)
        }
    }

    @Test fun reducedStoryboardsKeepIndependentManualPositions() {
        show("02-dust-to-mark")
        val seek = node("seek")
        seek.performSemanticsAction(SemanticsActions.SetProgress) { it(.25f) }
        leaveAndReturn("seek")
        node("play").assertDoesNotExist()
        seek.assertRangeInfoEquals(ProgressBarRangeInfo(.25f, 0f..1f))
        choose("02-nebula-vortex")
        seek.assertRangeInfoEquals(ProgressBarRangeInfo(.5f, 0f..1f))
        seek.performSemanticsAction(SemanticsActions.SetProgress) { it(.8f) }
        choose("02-dust-to-mark")
        seek.assertRangeInfoEquals(ProgressBarRangeInfo(.25f, 0f..1f))
        compose.runOnIdle { assertTrue(writes.isEmpty()) }
    }

    @Test fun leavingPlaybackStopsItAndReturningStaysPausedEvenAtZero() {
        show("02-dust-to-mark", reduced = false)
        val seek = node("seek")
        val play = node("play")
        seek.performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        leaveAndReturn("seek")
        play.assertTextContains("播放")
        seek.assertRangeInfoEquals(ProgressBarRangeInfo(0f, 0f..1f))
        compose.mainClock.autoAdvance = false
        play.performClick()
        compose.mainClock.advanceTimeBy(650)
        play.assertTextContains("暂停")
        node("page_0").performClick()
        compose.mainClock.advanceTimeBy(100)
        seek.assertDoesNotExist()
        node("page_2").performClick()
        compose.mainClock.advanceTimeBy(100)
        play.assertTextContains("播放")
        val paused = seek.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertTrue(paused.current in .05f.. .3f)
        compose.mainClock.advanceTimeBy(1500)
        seek.assertRangeInfoEquals(paused)
        compose.runOnIdle { assertTrue(writes.isEmpty()) }
    }
}
