package cn.edu.haut.campus.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.model.*
import cn.edu.haut.campus.feature.settings.root.ui.StudioSample
import cn.edu.haut.campus.feature.settings.root.ui.XiaxiaStudio
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-440dpi")
class XiaxiaSliderTest {
    @get:Rule val compose = createComposeRule()
    private val chrome = "33-slider-range"
    private val mono = "18-mono-slider"
    private fun mix(id: String) = XiaxiaMix(overrides = mapOf(MotionSlot.SLIDER to id))
    private val handles get() = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
    private fun adjust(which: Int, to: Float): Boolean {
        var changed: Boolean? = null
        handles[which].performSemanticsAction(SemanticsActions.SetProgress) { changed = it(to) }
        return checkNotNull(changed)
    }
    private fun state(which: Int) = handles[which].fetchSemanticsNode()
        .config[SemanticsProperties.ProgressBarRangeInfo].current

    private fun showRange(id: String, layout: LayoutDirection = LayoutDirection.Ltr) {
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                CompositionLocalProvider(LocalLayoutDirection provides layout) {
                    StudioSample(mix(id), MotionSlot.SLIDER)
                }
            }
        }
        handles.assertCountEquals(2)
    }

    private fun checkNames(low: String, high: String) {
        for ((index, name) in listOf("下限", "上限").withIndex()) {
            val config = handles[index].fetchSemanticsNode().config
            assertEquals(listOf(name), config[SemanticsProperties.ContentDescription])
            assertEquals(if (index == 0) low else high, config[SemanticsProperties.StateDescription])
        }
    }

    private fun checkRange(index: Int, current: Int, allowed: IntRange) {
        val info = handles[index].fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(current.toFloat(), info.current, 0f)
        assertEquals(allowed.first.toFloat()..allowed.last.toFloat(), info.range)
        assertEquals((allowed.last - allowed.first - 1).coerceAtLeast(0), info.steps)
    }

    @Test fun priceHandlesAnnounceNamesAndAmounts() {
        showRange(chrome)
        checkNames("260 元", "740 元")
        assertTrue(adjust(1, 71f))
        checkNames("260 元", "810 元")
    }

    @Test fun percentHandlesAnnounceNamesAndValuesInRtl() {
        showRange(mono, LayoutDirection.Rtl)
        checkNames("20%", "80%")
        assertTrue(adjust(0, 47f))
        checkNames("47%", "80%")
    }

    @Test fun priceLimitsTrackTheOtherHandleWithThirteenStepsOfSeparation() {
        showRange(chrome, LayoutDirection.Rtl)
        checkRange(0, 16, 0..51)
        checkRange(1, 64, 29..80)
        assertTrue(adjust(0, 51f))
        checkRange(1, 64, 64..80)
        assertTrue(adjust(1, 80f))
        checkRange(0, 51, 0..67)
        assertTrue(adjust(0, 67f))
        checkRange(1, 80, 80..80)
        assertFalse(adjust(1, 0f))
        checkNames("770 元", "900 元")
    }

    @Test fun percentageLimitsTrackTheOtherHandleDownToASinglePosition() {
        showRange(mono)
        checkRange(0, 20, 0..79)
        checkRange(1, 80, 21..100)
        assertTrue(adjust(1, 21f))
        checkRange(0, 20, 0..20)
        assertTrue(adjust(0, 0f))
        checkRange(1, 21, 1..100)
        assertTrue(adjust(1, 1f))
        checkRange(0, 0, 0..0)
        assertFalse(adjust(0, 100f))
        checkNames("0%", "1%")
    }

    @Test fun priceLowerHandleReportsOnlyActualChanges() {
        showRange(chrome)
        assertTrue(adjust(0, 63f))
        assertEquals(51f, state(0), 0f)
        assertFalse(adjust(0, 63f))
        assertFalse(adjust(0, 51f))
        assertTrue(adjust(0, 50f))
        assertEquals(64f, state(1), 0f)
    }

    @Test fun percentUpperHandleReportsOnlyActualChangesInRtl() {
        showRange(mono, LayoutDirection.Rtl)
        assertTrue(adjust(1, 20f))
        assertEquals(21f, state(1), 0f)
        assertFalse(adjust(1, 20f))
        assertFalse(adjust(1, 21f))
        assertTrue(adjust(1, 22f))
        assertEquals(20f, state(0), 0f)
    }

    @OptIn(ExperimentalTestApi::class)
    @Test fun keyboardAdjustsOnlyTheFocusedEndpointInRtl() {
        showRange(chrome, LayoutDirection.Rtl)
        handles[0].performSemanticsAction(SemanticsActions.RequestFocus).assertIsFocused()
        handles[0].performKeyInput { pressKey(Key.DirectionLeft) }
        handles[0].assertIsFocused()
        assertEquals(17f, state(0), 0f)
        assertEquals(64f, state(1), 0f)
        handles[1].performSemanticsAction(SemanticsActions.RequestFocus).assertIsFocused()
        handles[1].performKeyInput { pressKey(Key.DirectionRight) }
        handles[1].assertIsFocused()
        assertEquals(17f, state(0), 0f)
        assertEquals(63f, state(1), 0f)
    }

    @Test fun trialKeepsIndependentEndpointsAndOnlySavesTheChoice() {
        val writes = mutableListOf<XiaxiaMix>()
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                XiaxiaStudio(XiaxiaMix(), false, false, {}) { writes.add(it) }
            }
        }
        fun tap(key: String) = compose.onNodeWithTag("xiaxia_$key").performClick()
        fun choose(id: String) {
            compose.onNodeWithTag("xiaxia_search").performTextReplacement(id)
            tap(id)
            handles.assertCountEquals(2)
        }
        tap("page_2")
        choose(chrome)
        compose.onNodeWithText("示例范围  260 元 至 740 元").assertIsDisplayed()
        adjust(0, 63f)
        compose.onNodeWithText("示例范围  610 元 至 740 元").assertExists()
        adjust(1, 80f)
        compose.onNodeWithText("示例范围  610 元 至 900 元").assertExists()
        choose(mono)
        adjust(0, 5f)
        adjust(1, 53f)
        compose.onNodeWithText("示例范围  5% 至 53%").assertExists()
        tap("page_1")
        tap("page_2")
        compose.onNodeWithText("示例范围  5% 至 53%").assertExists()
        choose(chrome)
        compose.onNodeWithText("示例范围  610 元 至 900 元").assertExists()
        compose.runOnIdle { assertTrue(writes.isEmpty()) }
        tap("apply")
        compose.runOnIdle { assertEquals(listOf(mix(chrome)), writes) }
    }

    @Test fun bothHandlesDragInEitherDirectionAndCannotPushTheOtherEndpoint() {
        var id by mutableStateOf(chrome)
        var direction by mutableStateOf(LayoutDirection.Ltr)
        compose.setContent {
            CampusPreviewHarness(reduceMotion = false) {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    key(id, direction) { StudioSample(mix(id), MotionSlot.SLIDER) }
                }
            }
        }
        for (effect in listOf(chrome, mono)) for (layout in LayoutDirection.entries) {
            compose.runOnIdle { id = effect; direction = layout }
            handles.assertCountEquals(2)
            val initialLow = state(0)
            val initialHigh = state(1)
            val gap = if (effect == chrome) 13f else 1f
            fun drag(index: Int, distance: Float) {
                val node = handles[index]
                val origin = node.fetchSemanticsNode().boundsInRoot.center
                val sign = if (layout == LayoutDirection.Ltr) 1 else -1
                compose.onRoot().performTouchInput {
                    swipe(origin, origin.copy(x = origin.x + sign * distance * width), 330)
                }
            }
            drag(0, .15f)
            val newLow = state(0)
            assertTrue("$effect $layout 下限 $newLow", newLow > initialLow)
            assertEquals(initialHigh, state(1), .001f)
            drag(1, -.15f)
            val newHigh = state(1)
            assertTrue("$effect $layout 上限 $newHigh", newHigh < initialHigh)
            assertEquals(newLow, state(0), .001f)
            adjust(1, newLow)
            assertEquals(newLow + gap, state(1), .001f)
            assertEquals(newLow, state(0), .001f)
        }
    }

    @Test fun sampleStopsFollowEachExampleAndDoNotLeakAcrossStyles() {
        var id by mutableStateOf("33-slider-snap")
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                key(id) { StudioSample(mix(id), MotionSlot.SLIDER) }
            }
        }
        for ((effect, steps, label) in listOf(
            Triple("33-slider-snap", 3, "2 倍"),
            Triple("33-slider-temperature", 11, "25 ℃"),
            Triple("33-slider-blocks", 7, "6 / 8 块"),
            Triple("33-slider-lens", 0, "75%")
        )) {
            compose.runOnIdle { id = effect }
            handles.assertCountEquals(1)
            adjust(0, .75f)
            compose.onNodeWithText("试调 $label", substring = true).assertIsDisplayed()
            assertEquals(steps, handles[0].fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo].steps)
        }
    }

    @Test fun lightRanges() = ranges(false, 1f)
    @Test fun darkRanges() = ranges(true, 1f)
    @Test fun largeRanges() = ranges(false, 2f)

    private fun ranges(dark: Boolean, fontScale: Float) {
        compose.setContent {
            CampusPreviewHarness(darkTheme = dark, fontScale = fontScale, reduceMotion = true) {
                Column(Modifier.padding(16.dp)) {
                    StudioSample(mix(chrome), MotionSlot.SLIDER)
                    StudioSample(mix(mono), MotionSlot.SLIDER)
                }
            }
        }
        compose.onNodeWithText("示例范围  20% 至 80%").assertIsDisplayed()
        compose.onRoot().captureRoboImage()
    }
}
