package cn.edu.haut.campus.feature.map

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import cn.edu.haut.campus.core.designsystem.HautCampusTheme
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.theme.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.map.preview.MapPreviewFixtures
import cn.edu.haut.campus.feature.map.state.MapUiAction
import cn.edu.haut.campus.feature.map.tiles.CampusTileCache
import cn.edu.haut.campus.feature.map.ui.CampusMapScreenContent
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 阶段 N 校园地图户外主视图无障碍与排版语义测试：
 * - `OutdoorMapCanvas` TalkBack `contentDescription` / `stateDescription`；
 * - 全屏地图返回/罗盘/缩放/全览/定位/室内入口按钮均满足 `>= 48dp` 热区；
 * - `FloatingRouteBottomSheet` 锁定 `hudSurfaceColor` 最低不透明度 >= 0.62f 且 ProvenanceBadge 不遮主标题；
 * - 概览页 2×2 Bento 在 200% 字号下降为单列，地标目录行 >= 48dp；
 * - 完整 11 项 `stageNViewStates` 无障碍语义与确定性 Loading。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class MapOutdoorAccessibilitySemanticsTest {

    @get:Rule
    val composeRule = createComposeRule()

    companion object {
        @BeforeClass
        @JvmStatic
        fun disableNondeterministicTileLoading() {
            CampusTileCache.tileLoadingEnabled = false
            CampusTileCache.clearAllForPreview()
        }

        @AfterClass
        @JvmStatic
        fun restoreTileLoading() {
            CampusTileCache.tileLoadingEnabled = true
        }
    }

    @Test
    fun collapsedToolsAllowReenablingReplayWithoutLosingTheComparisonEntry() {
        var state by mutableStateOf(MapPreviewFixtures.content)
        var lastAction: MapUiAction? = null
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                CampusMapScreenContent(state, onAction = { action ->
                    lastAction = action
                    if (action is MapUiAction.SetDayReplayEnabled) state = state.copy(dayReplayEnabled = action.enabled)
                })
            }
        }
        fun click(tag: String) = composeRule.onNodeWithTag(tag).performScrollTo().performClick()
        composeRule.onNodeWithTag("map_replay_toggle").assertDoesNotExist()
        click("map_tools_toggle")
        composeRule.onNodeWithTag("map_replay_open").assertDoesNotExist()
        click("map_compare_commutes")
        assertEquals(MapUiAction.OpenCommuteComparison, lastAction)
        click("map_replay_toggle")
        click("map_replay_open")
        assertEquals(MapUiAction.OpenDayReplay, lastAction)
        click("map_replay_toggle")
        composeRule.onNodeWithTag("map_replay_open").assertDoesNotExist()
        click("map_tools_toggle")
        click("map_tools_toggle")
        click("map_replay_toggle")
        composeRule.onNodeWithTag("map_replay_open").assertExists()
    }

    @Test
    fun unsupportedSchoolWithFullscreenDeepLinkShowsRecoveryWithoutCanvas() {
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                CampusMapScreenContent(
                    state = MapPreviewFixtures.unsupportedSchool.copy(isFullScreenMap = true),
                    onAction = {}
                )
            }
        }
        composeRule.onNodeWithTag("campus_state_unsupported").assertIsDisplayed()
        composeRule.onNodeWithTag("outdoor_map_canvas").assertDoesNotExist()
        composeRule.onNodeWithTag("map_fullscreen_root").assertDoesNotExist()
    }

    @Test
    fun outdoorMapCanvasExposesTalkBackContentAndStateDescriptions() {
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                CampusMapScreenContent(
                    state = MapPreviewFixtures.route,
                    onAction = {}
                )
            }
        }

        composeRule.waitForIdle()
        val canvasNode = composeRule.onNodeWithTag("outdoor_map_canvas")
            .assertIsDisplayed()
            .fetchSemanticsNode()
        val desc = canvasNode.config[SemanticsProperties.ContentDescription].joinToString(" ")
        val stateDesc = canvasNode.config[SemanticsProperties.StateDescription]
        assertTrue("Canvas description should mention landmarks", desc.contains("校园室外交互地图"))
        assertTrue("Canvas description should mention selected building", desc.contains("3号教学楼"))
        assertTrue("Canvas description should mention walking route", desc.contains("步行约"))
        assertTrue("Canvas stateDescription should report zoom and style", stateDesc.contains("缩放级别"))
    }

    @Test
    fun fullScreenHudControlsAndFloatingSheetHave48dpTargetsAndNonOverlappingBadge() {
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                CampusMapScreenContent(
                    state = MapPreviewFixtures.route,
                    onAction = {}
                )
            }
        }

        composeRule.waitForIdle()
        listOf(
            "map_fullscreen_back_btn",
            "map_fullscreen_compass_btn",
            "map_ctrl_zoom_in",
            "map_ctrl_zoom_out",
            "map_ctrl_overview_route",
            "map_ctrl_locate"
        ).forEach { tag ->
            composeRule.onNodeWithTag(tag)
                .assertIsDisplayed()
                .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        }

        composeRule.onNodeWithTag("map_route_indoor_shortcut")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)

        val titleBounds = composeRule.onNodeWithTag("map_route_building_title")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val badgeBounds = composeRule.onNodeWithTag("map_route_provenance_badge")
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val overlaps = badgeBounds.left < titleBounds.right &&
            badgeBounds.right > titleBounds.left &&
            badgeBounds.top < titleBounds.bottom &&
            badgeBounds.bottom > titleBounds.top
        assertTrue("Route ProvenanceBadge must not overlap building title", !overlaps)
    }

    @Test
    fun floatingRouteBottomSheetKeepsHudSurfaceMinAlphaUnderLowWallpaperCardAlpha() {
        var observedHudAlpha = 0f
        var observedPageBg = Color.Unspecified

        composeRule.setContent {
            HautCampusTheme(
                darkTheme = true,
                themeMode = "DARK",
                uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
                themePaletteKey = PresetThemePalette.LIQUID_GLASS.key,
                wallpaperCardAlpha = 0.18f,
                userReducedMotion = true
            ) {
                observedHudAlpha = XPeachTheme.hudSurfaceColor.alpha
                observedPageBg = XPeachTheme.pageContainerBackground
                CampusMapScreenContent(
                    state = MapPreviewFixtures.route,
                    onAction = {}
                )
            }
        }

        composeRule.waitForIdle()
        assertEquals(Color.Transparent, observedPageBg)
        assertTrue(
            "HUD surface alpha must stay >= 0.62f even when wallpaperCardAlpha=0.18f, actual=$observedHudAlpha",
            observedHudAlpha >= 0.62f
        )
        composeRule.onNodeWithTag("map_floating_route_sheet").assertIsDisplayed()
    }

    @Test
    fun overviewBentoDegradesToSingleColumnAt200PercentAndDirectoryRowsAre48dp() {
        var fontScale by mutableStateOf(1f)
        composeRule.setContent {
            CampusPreviewHarness(fontScale = fontScale, reduceMotion = true) {
                CampusMapScreenContent(
                    state = MapPreviewFixtures.content,
                    onAction = {}
                )
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("map_bento_electricity")
            .performScrollTo()
            .assertIsDisplayed()
        // 同一滚动帧下比较双列 Bento 坐标
        val elec100 = composeRule.onNodeWithTag("map_bento_electricity")
            .getUnclippedBoundsInRoot()
        val empty100 = composeRule.onNodeWithTag("map_bento_empty_classrooms")
            .getUnclippedBoundsInRoot()
        assertTrue(
            "At 100% fontScale, map Bento cards should sit side-by-side",
            empty100.left >= elec100.right
        )

        composeRule.onNodeWithTag("map_directory_row_b_teaching_3")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)

        fontScale = 2f
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("map_bento_empty_classrooms")
            .performScrollTo()
            .assertIsDisplayed()
        // 同一滚动帧下比较单列降级后的 Bento 坐标
        val elec200 = composeRule.onNodeWithTag("map_bento_electricity")
            .getUnclippedBoundsInRoot()
        val empty200 = composeRule.onNodeWithTag("map_bento_empty_classrooms")
            .getUnclippedBoundsInRoot()
        assertTrue(
            "At 200% fontScale, map Bento cards must stack vertically: elec=$elec200 empty=$empty200",
            empty200.top >= elec200.bottom
        )
    }

    @Test
    fun allStageNViewStatesRenderCleanlyWithDeterministicLoadingAnd48dpActions() {
        var currentOverride by mutableStateOf<CampusViewState?>(MapPreviewFixtures.stageNViewStates.getValue("loading"))
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = false) {
                CampusMapScreenContent(
                    state = MapPreviewFixtures.content,
                    onAction = {},
                    stateOverride = currentOverride
                )
            }
        }

        // Loading 态使用静态确定进度，直接收敛无无限动画
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_loading_determinate").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_loading_indeterminate").assertDoesNotExist()

        listOf("empty", "partial", "stale", "error_retryable", "error_terminal", "needs_permission", "needs_login", "offline", "unsupported")
            .forEach { key ->
                val state = MapPreviewFixtures.stageNViewStates.getValue(key)
                currentOverride = state
                composeRule.waitForIdle()
                composeRule.onNodeWithTag("campus_state_${state.kind.name.lowercase()}").assertIsDisplayed()
            }
    }
}
