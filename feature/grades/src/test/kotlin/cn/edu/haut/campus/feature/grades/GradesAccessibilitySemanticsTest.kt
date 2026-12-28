package cn.edu.haut.campus.feature.grades

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertRangeInfoEquals
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.height
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.theme.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaSampleTheme
import cn.edu.haut.campus.core.model.MotionSlot
import cn.edu.haut.campus.core.model.XiaxiaMix
import cn.edu.haut.campus.feature.grades.preview.GradesPreviewFixtures
import cn.edu.haut.campus.feature.grades.state.GradesScreenStatus
import cn.edu.haut.campus.feature.grades.state.GradesUiAction
import cn.edu.haut.campus.feature.grades.ui.GradesScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 阶段 N 学业主页无障碍与自适应排版语义测试：
 * - Loading 静态确定进度无无限动画；
 * - GPA 卡 ProvenanceBadge 不遮挡主 KPI 数值；
 * - 趋势分段条取消 184dp 固定宽并在 200% 字号下自然撑高；
 * - 2×2 Bento 矩阵在 200% 字号下自动降级为单列；
 * - `#12` 独立学期错配提示条 >= 48dp 热区与正确动作派发；
 * - 页面背景透明透传与 ReducedMotion 即时切换。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class GradesAccessibilitySemanticsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun loadingStateUsesDeterministicProgressWithoutInfiniteSpinner() {
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = false) {
                GradesScreen(
                    state = GradesPreviewFixtures.stateFor(GradesScreenStatus.LOADING),
                    onAction = {}
                )
            }
        }

        // 无无限旋转动画，waitForIdle 直接收敛
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_loading").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_loading_determinate").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_loading_indeterminate").assertDoesNotExist()
    }

    @Test
    fun gpaProvenanceBadgeNeverOverlapsPrimaryValueAt100And200Percent() {
        var fontScale by mutableStateOf(1f)
        composeRule.setContent {
            CampusPreviewHarness(fontScale = fontScale, reduceMotion = true) {
                GradesScreen(
                    state = GradesPreviewFixtures.stateFor(GradesScreenStatus.CONTENT),
                    onAction = {}
                )
            }
        }

        listOf(1f, 2f).forEach { scale ->
            fontScale = scale
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("grades_gpa_primary_value")
                .performScrollTo()
                .assertIsDisplayed()
            // 同一滚动帧下读取两个兄弟节点坐标，避免两次 performScrollTo 导致坐标系偏移
            val badgeBounds = composeRule.onNodeWithTag("grades_gpa_provenance_badge")
                .getUnclippedBoundsInRoot()
            val primaryBounds = composeRule.onNodeWithTag("grades_gpa_primary_value")
                .getUnclippedBoundsInRoot()

            val overlaps = badgeBounds.left < primaryBounds.right &&
                badgeBounds.right > primaryBounds.left &&
                badgeBounds.top < primaryBounds.bottom &&
                badgeBounds.bottom > primaryBounds.top
            assertTrue(
                "ProvenanceBadge must not overlap primary GPA value at fontScale=$scale: badge=$badgeBounds primary=$primaryBounds",
                !overlaps
            )
            assertTrue(
                "ProvenanceBadge should sit strictly above primary GPA value at fontScale=$scale: badge=$badgeBounds primary=$primaryBounds",
                badgeBounds.bottom <= primaryBounds.top
            )
        }
    }

    @Test
    fun trendSegmentedTabsExpandWithoutFixedWidthClippingAt200Percent() {
        composeRule.setContent {
            CampusPreviewHarness(fontScale = 2f, reduceMotion = true) {
                GradesScreen(
                    state = GradesPreviewFixtures.stateFor(GradesScreenStatus.CONTENT),
                    onAction = {}
                )
            }
        }

        composeRule.onNodeWithTag("grades_toggle_trend")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        val tabsNode = composeRule.onNodeWithTag("grades_trend_metric_tabs")
            .performScrollTo()
            .assertIsDisplayed()
        val tabsBounds = tabsNode.getUnclippedBoundsInRoot()
        assertTrue(
            "Trend metric tabs should expand wider than legacy 184dp fixed width, actual=${tabsBounds.right - tabsBounds.left}",
            (tabsBounds.right - tabsBounds.left).value > 220f
        )
        assertTrue(
            "Trend metric tabs height should expand at 200% fontScale, actual=${tabsBounds.height}",
            tabsBounds.height.value > 36f
        )
        composeRule.onNodeWithText("GPA").assertIsDisplayed()
        composeRule.onNodeWithText("均分").assertIsDisplayed()
        composeRule.onNodeWithText("学分").assertIsDisplayed()
    }

    @Test
    fun bentoGridDegradesFromTwoColumnsToSingleColumnAt200PercentFontScale() {
        var fontScale by mutableStateOf(1f)
        composeRule.setContent {
            CampusPreviewHarness(fontScale = fontScale, reduceMotion = true) {
                GradesScreen(
                    state = GradesPreviewFixtures.stateFor(GradesScreenStatus.CONTENT),
                    onAction = {}
                )
            }
        }

        composeRule.waitForIdle()
        val seat100 = composeRule.onNodeWithTag("grades_bento_library_seats").getUnclippedBoundsInRoot()
        val catalog100 = composeRule.onNodeWithTag("grades_bento_library_catalog").getUnclippedBoundsInRoot()
        assertTrue(
            "At 100% fontScale, seat and catalog Bento cards should sit side-by-side",
            catalog100.left >= seat100.right
        )

        fontScale = 2f
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("grades_bento_library_catalog")
            .performScrollTo()
            .assertIsDisplayed()
        // 同一滚动帧下比较两个 Bento 卡片坐标
        val seat200 = composeRule.onNodeWithTag("grades_bento_library_seats")
            .getUnclippedBoundsInRoot()
        val catalog200 = composeRule.onNodeWithTag("grades_bento_library_catalog")
            .getUnclippedBoundsInRoot()
        assertTrue(
            "At 200% fontScale, Bento grid must degrade to single column vertical stack: seat=$seat200 catalog=$catalog200",
            catalog200.top >= seat200.bottom
        )
    }

    @Test
    fun termMismatchBannerHas48dpTouchTargetAndDispatchesNaturalTermSwitch() {
        val actions = mutableListOf<GradesUiAction>()
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                GradesScreen(
                    state = GradesPreviewFixtures.termMismatchContentState,
                    onAction = { actions += it }
                )
            }
        }

        val banner = composeRule.onNodeWithTag("grades_term_mismatch_banner")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        val desc = banner.fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("Term mismatch banner must expose TalkBack description", desc.contains("2025-2026-1"))

        banner.performClick()
        composeRule.waitForIdle()
        assertEquals(listOf(GradesUiAction.SwitchToNaturalTerm), actions)
    }

    @Test
    fun statusActionsAndPageContainerBackgroundComplyWithN01Rules() {
        var styleKey by mutableStateOf(UiDesignStyle.FRESH_BREEZE.key)
        var observedBg = Color.Unspecified
        val actions = mutableListOf<GradesUiAction>()

        composeRule.setContent {
            CampusPreviewHarness(
                reduceMotion = true,
                uiDesignStyleKey = styleKey,
                themePaletteKey = if (styleKey == UiDesignStyle.LIQUID_GLASS.key) {
                    PresetThemePalette.LIQUID_GLASS.key
                } else {
                    PresetThemePalette.HAUT_BLUE.key
                }
            ) {
                observedBg = XPeachTheme.pageContainerBackground
                GradesScreen(
                    state = GradesPreviewFixtures.stateFor(GradesScreenStatus.ERROR_RETRYABLE),
                    onAction = { actions += it }
                )
            }
        }

        composeRule.waitForIdle()
        assertEquals(Color.Transparent, observedBg)
        composeRule.onNodeWithTag("campus_state_primary_action_error")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()
        assertEquals(listOf(GradesUiAction.OpenImporter), actions)

        styleKey = UiDesignStyle.LIQUID_GLASS.key
        composeRule.waitForIdle()
        assertEquals(Color.Transparent, observedBg)
    }

    @Test
    fun simulatorSlidersOriginal() = checkSimulatorSliders(XiaxiaMix())

    @Test
    fun simulatorSlidersIllustrated() = checkSimulatorSliders(
        XiaxiaMix(overrides = mapOf(MotionSlot.SLIDER to "33-slider-gravity"))
    )

    @Test
    fun simulatorSlidersDial() = checkSimulatorSliders(
        XiaxiaMix(overrides = mapOf(MotionSlot.SLIDER to "34-knob-jelly"))
    )

    private fun checkSimulatorSliders(mix: XiaxiaMix) {
        assertEquals(mix.overrides[MotionSlot.SLIDER], mix.effect(MotionSlot.SLIDER)?.id)
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                XiaxiaSampleTheme(mix) {
                    GradesScreen(
                        state = GradesPreviewFixtures.stateFor(GradesScreenStatus.CONTENT),
                        onAction = {}
                    )
                }
            }
        }
        composeRule.onNodeWithTag("grades_toggle_simulator").performScrollTo().performClick()
        composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress))
            .assertCountEquals(2)
        val credits = composeRule.onNodeWithContentDescription("新增学分")
        val gpa = composeRule.onNodeWithContentDescription("预期绩点")
        credits.performScrollTo().assert(hasStateDescription("22 学分"))
            .assertRangeInfoEquals(ProgressBarRangeInfo(22f, 2f..60f))
            .performSemanticsAction(SemanticsActions.SetProgress) { it(23.5f) }
        credits.assert(hasStateDescription("23.5 学分"))
            .assertRangeInfoEquals(ProgressBarRangeInfo(23.5f, 2f..60f))
        gpa.performScrollTo().assert(hasStateDescription("3.80 绩点"))
            .assertRangeInfoEquals(ProgressBarRangeInfo(3.8f, 2f..4.5f))
            .performSemanticsAction(SemanticsActions.SetProgress) { it(3.25f) }
        gpa.assert(hasStateDescription("3.25 绩点"))
            .assertRangeInfoEquals(ProgressBarRangeInfo(3.25f, 2f..4.5f))
        credits.assert(hasStateDescription("23.5 学分"))
        composeRule.onNodeWithText("新增学分：23.5").assertExists()
        composeRule.onNodeWithText("预期绩点：3.25").assertExists()
    }

    @Test
    fun simulatorHidesOnPrivacyChangeOrMissingGpa() {
        val content = GradesPreviewFixtures.stateFor(GradesScreenStatus.CONTENT)
        var state by mutableStateOf(content)
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                GradesScreen(state = state, onAction = {})
            }
        }
        composeRule.onNodeWithTag("grades_toggle_simulator").performScrollTo().performClick()
        composeRule.onNodeWithTag("grades_simulator_section").assertExists()

        state = content.copy(prefs = content.prefs.copy(gpaPrivacyShieldEnabled = true))
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("grades_toggle_simulator").assertDoesNotExist()
        composeRule.onNodeWithTag("grades_simulator_section").assertDoesNotExist()

        state = content.copy(
            prefs = content.prefs.copy(officialGpaValuePlain = null, gpaPrivacyShieldEnabled = false),
            attempts = content.attempts.map { it.copy(gradePoint = null) }
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("grades_gpa_primary_value").assertExists()
        composeRule.onNodeWithTag("grades_toggle_simulator").assertDoesNotExist()
        composeRule.onNodeWithTag("grades_simulator_section").assertDoesNotExist()
    }

    @Test
    fun topBarActionsAndReducedMotionSimulatorToggleWorkCleanly() {
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                GradesScreen(
                    state = GradesPreviewFixtures.stateFor(GradesScreenStatus.CONTENT),
                    onAction = {}
                )
            }
        }

        composeRule.onNodeWithContentDescription("切换成绩可见性").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("导出CSV").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("同步成绩").assertIsDisplayed()

        composeRule.onNodeWithTag("grades_toggle_simulator")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("grades_simulator_section")
            .performScrollTo()
            .assertIsDisplayed()
    }
}
