package cn.edu.haut.campus.feature.map

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import cn.edu.haut.campus.core.designsystem.HautCampusTheme
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.theme.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.timeline.EventStatus
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.feature.map.preview.DayReplayPreviewFixtures
import cn.edu.haut.campus.feature.map.preview.IndoorNavigationPreviewFixtures
import cn.edu.haut.campus.feature.map.preview.IndoorNavigationStageNPreviewHarness
import cn.edu.haut.campus.feature.map.preview.PilotIndoorSectionStageNPreviewHarness
import cn.edu.haut.campus.feature.map.replay.DayReplayStopInput
import cn.edu.haut.campus.feature.map.replay.ui.DayReplayScreen
import cn.edu.haut.campus.feature.map.tiles.CampusTileCache
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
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
 * 阶段 N 卡 N-11 室内导航与一日回放无障碍、D1 红线与 200% 排版语义测试：
 * - 室内画布 TalkBack `contentDescription` / `stateDescription` 与所有交互热区 `>= 48dp`（含原 42dp 楼层按钮整改）；
 * - D1 红线：`PilotIndoorRouteSection` 彻底消除裸英文 `"UNVERIFIED"`，改用中文 `ProvenanceBadge(未核验)` 且不遮标题；
 * - 室内与一日回放 HUD 在低壁纸透明度（`0.18f`）下锁定 `hudSurfaceColor.alpha >= 0.62f`，且一日回放根背景透传柔光底幕；
 * - 一日回放所有播放/日期/对比控件热区 `>= 48dp`，彻底消除裸英文 `TimelineKind` 枚举名；
 * - 室内导航与一日回放全部 11 项 `stageNViewStates`（含确定性静态 Loading）无障碍收敛。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class MapIndoorReplaySemanticsTest {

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
    fun reminderOnlyDayShowsOpportunityAndTimeWithoutAnEmptyDayMessage() {
        val empty = DayReplayPreviewFixtures.emptyDay
        val reminder = DayReplayStopInput(
            eventId = "guide:sample", kind = TimelineKind.OPPORTUNITY_MILESTONE, title = "合成项目个人提醒",
            startMinute = 570, endMinute = null, rawRoom = null, buildingIdHint = null, status = EventStatus.SCHEDULED
        )
        val plan = requireNotNull(empty.primaryPlan).copy(reminders = listOf(reminder))
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true, fontScale = 2f) {
                DayReplayScreen(state = empty.copy(primaryPlan = plan), onAction = {}, onClose = {})
            }
        }
        composeRule.onAllNodesWithText("这一天暂无可回放事件").assertCountEquals(0)
        composeRule.onAllNodesWithText("这一天只有时间提醒，没有通勤路线").assertCountEquals(1)
        composeRule.onAllNodesWithText("仅提醒，不计入通勤").assertCountEquals(1)
        val rows = composeRule.onAllNodesWithText("09:30 · 机会 · 合成项目个人提醒")
        rows.assertCountEquals(1)
        rows[0].performScrollTo().assertIsDisplayed()
    }

    @Test
    fun indoorFloorPlanCanvasAndControlsExposeTalkBackAnd48dpTouchTargets() {
        composeRule.setContent {
            IndoorNavigationStageNPreviewHarness(reduceMotion = true)
        }

        composeRule.waitForIdle()
        val canvasNode = composeRule.onNodeWithTag("indoor_floor_plan_canvas")
            .assertIsDisplayed()
            .fetchSemanticsNode()
        val desc = canvasNode.config[SemanticsProperties.ContentDescription].joinToString(" ")
        val stateDesc = canvasNode.config[SemanticsProperties.StateDescription]
        assertTrue("Indoor canvas description should mention building", desc.contains("5号教学楼"))
        assertTrue("Indoor canvas description should mention floor", desc.contains("2F"))
        assertTrue("Indoor canvas description should mention selected room", desc.contains("5201"))
        assertTrue("Indoor canvas stateDescription should mention zoom", stateDesc.contains("缩放"))

        // 顶部返回按钮与右侧缩放/复位按钮 >= 48dp × 48dp
        listOf(
            "indoor_back_to_outdoor_btn",
            "indoor_ctrl_zoom_in",
            "indoor_ctrl_zoom_out",
            "indoor_ctrl_reset_view"
        ).forEach { tag ->
            composeRule.onNodeWithTag(tag)
                .assertIsDisplayed()
                .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        }

        // 右侧楼层切换塔（原 BuildingIndoorMapDialog.kt:487 42dp 小热区整改）均 >= 48dp × 48dp 且带 Tab 选中语义
        listOf("indoor_floor_btn_1F", "indoor_floor_btn_2F", "indoor_floor_btn_3F").forEach { tag ->
            composeRule.onNodeWithTag(tag)
                .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        }
        val activeFloorState = composeRule.onNodeWithTag("indoor_floor_btn_2F")
            .fetchSemanticsNode()
            .config[SemanticsProperties.StateDescription]
        assertEquals("已选中", activeFloorState)

        // 图例筛选芯片 >= 48dp 热区
        composeRule.onNodeWithTag("indoor_legend_chip_all")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))

        // 底部确认导航主按钮 >= 48dp
        composeRule.onNodeWithTag("indoor_confirm_room_btn")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)

        // 顶部 HUD、右侧缩放按钮、楼层按钮与底部抽屉互不重叠
        assertNonOverlapping("indoor_top_hud_card", "indoor_ctrl_zoom_in")
        assertNonOverlapping("indoor_top_hud_card", "indoor_floor_btn_2F")
        assertNonOverlapping("indoor_ctrl_zoom_out", "indoor_bottom_room_sheet")
        assertNonOverlapping("indoor_floor_btn_2F", "indoor_bottom_room_sheet")
    }

    @Test
    fun pilotIndoorSectionReplacesRawUnverifiedWithChineseProvenanceBadgeAnd48dpControls() {
        var fontScale by mutableStateOf(1f)
        composeRule.setContent {
            PilotIndoorSectionStageNPreviewHarness(
                fontScale = fontScale,
                reduceMotion = true
            )
        }

        composeRule.waitForIdle()
        // D1 红线：绝不渲染裸英文 UNVERIFIED
        composeRule.onAllNodesWithText("UNVERIFIED", substring = true, ignoreCase = false)
            .assertCountEquals(0)

        val badgeNode = composeRule.onNodeWithTag("pilot_indoor_provenance_badge")
            .assertIsDisplayed()
            .fetchSemanticsNode()
        val badgeDesc = badgeNode.config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("ProvenanceBadge a11y must describe unverified data, actual=$badgeDesc", badgeDesc.contains("未经核验"))

        // 标题与未核验徽章不重叠（100% & 200%）
        assertNonOverlapping("pilot_indoor_section_title", "pilot_indoor_provenance_badge")

        // 起点选择按钮与「设为起点」按钮均 >= 48dp
        listOf("pilot_start_outdoor", "pilot_set_room_as_start_btn").forEach { tag ->
            composeRule.onNodeWithTag(tag)
                .assertIsDisplayed()
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        }

        fontScale = 2f
        composeRule.waitForIdle()
        assertNonOverlapping("pilot_indoor_section_title", "pilot_indoor_provenance_badge")
    }

    @Test
    fun comparisonWithoutReplayHasDateAndStatsButNoMapOrPlayer() {
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                DayReplayScreen(state = DayReplayPreviewFixtures.comparisonOnly, onAction = {}, onClose = {})
            }
        }
        composeRule.onNodeWithTag("day_replay_stats_title").assertExists()
        composeRule.onNodeWithTag("day_replay_next_alt_day_btn").assertExists()
        composeRule.onNodeWithTag("day_replay_map_canvas").assertDoesNotExist()
        composeRule.onNodeWithTag("day_replay_play_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("day_replay_timeline_slider").assertDoesNotExist()
    }

    @Test
    fun dayReplayExposesTalkBack48dpControlsChineseEventKindsAndTransparentBackdrop() {
        var observedHudAlpha = 0f
        var observedPageBg = Color.Unspecified
        var fontScale by mutableStateOf(1f)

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
                CampusPreviewHarness(
                    darkTheme = true,
                    fontScale = fontScale,
                    reduceMotion = true,
                    uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
                    themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
                ) {
                    DayReplayScreen(
                        state = DayReplayPreviewFixtures.comparison,
                        onAction = {},
                        onClose = {}
                    )
                }
            }
        }

        composeRule.waitForIdle()
        assertEquals(Color.Transparent, observedPageBg)
        assertTrue(
            "HUD surface alpha must stay >= 0.62f under wallpaperCardAlpha=0.18f, actual=$observedHudAlpha",
            observedHudAlpha >= 0.62f
        )

        // 严禁在 UI 中渲染裸英文 TimelineKind 枚举名
        composeRule.onAllNodesWithText("COURSE", substring = false, ignoreCase = false)
            .assertCountEquals(0)

        // 地图语义描述
        val mapNode = composeRule.onNodeWithTag("day_replay_map_canvas")
            .assertIsDisplayed()
            .fetchSemanticsNode()
        val mapDesc = mapNode.config[SemanticsProperties.ContentDescription].joinToString(" ")
        val mapState = mapNode.config[SemanticsProperties.StateDescription]
        assertTrue("DayReplay map description should mention date", mapDesc.contains("2026-11-30"))
        assertTrue("DayReplay map state should mention comparison mode", mapState.contains("对比"))

        // 返回键与播放控制全部 >= 48dp
        listOf(
            "day_replay_back_btn",
            "day_replay_step_back",
            "day_replay_play_toggle",
            "day_replay_step_forward",
            "day_replay_speed_btn"
        ).forEach { tag ->
            composeRule.onNodeWithTag(tag)
                .assertIsDisplayed()
                .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        }

        // 日期与对比控件 >= 48dp
        listOf(
            "day_replay_prev_day_btn",
            "day_replay_next_day_btn",
            "day_replay_compare_toggle"
        ).forEach { tag ->
            composeRule.onNodeWithTag(tag)
                .performScrollTo()
                .assertIsDisplayed()
                .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        }

        // 通勤统计标题与 ProvenanceBadge(参考估算) 不重叠（100% & 200%）
        composeRule.onNodeWithTag("day_replay_stats_title").performScrollTo().assertIsDisplayed()
        assertNonOverlapping("day_replay_stats_title", "day_replay_stats_provenance_badge")

        fontScale = 2f
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("day_replay_stats_title").performScrollTo().assertIsDisplayed()
        assertNonOverlapping("day_replay_stats_title", "day_replay_stats_provenance_badge")
    }

    @Test
    fun allIndoorStageNViewStatesRenderWithDeterministicLoading() {
        var currentOverride by mutableStateOf<CampusViewState?>(
            IndoorNavigationPreviewFixtures.stageNViewStates.getValue("loading")
        )
        composeRule.setContent {
            IndoorNavigationStageNPreviewHarness(
                stateOverride = currentOverride,
                reduceMotion = false
            )
        }

        // Loading 态必须使用静态确定进度，直接收敛无无限循环动画
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_loading_determinate").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_loading_indeterminate").assertDoesNotExist()

        listOf(
            "empty",
            "partial",
            "stale",
            "error_retryable",
            "error_terminal",
            "needs_permission",
            "needs_login",
            "offline",
            "unsupported"
        ).forEach { key ->
            val state = IndoorNavigationPreviewFixtures.stageNViewStates.getValue(key)
            currentOverride = state
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("campus_state_${state.kind.name.lowercase()}").assertIsDisplayed()
        }
    }

    @Test
    fun allDayReplayStageNViewStatesRenderWithDeterministicLoading() {
        var currentOverride by mutableStateOf<CampusViewState?>(
            DayReplayPreviewFixtures.stageNViewStates.getValue("loading")
        )
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = false) {
                DayReplayScreen(
                    state = DayReplayPreviewFixtures.content,
                    onAction = {},
                    onClose = {},
                    stateOverride = currentOverride
                )
            }
        }

        // Loading 态必须使用静态确定进度，直接收敛无无限循环动画
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_loading_determinate").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_loading_indeterminate").assertDoesNotExist()

        listOf(
            "empty",
            "partial",
            "stale",
            "error_retryable",
            "error_terminal",
            "needs_permission",
            "needs_login",
            "offline",
            "unsupported"
        ).forEach { key ->
            val state = DayReplayPreviewFixtures.stageNViewStates.getValue(key)
            currentOverride = state
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("campus_state_${state.kind.name.lowercase()}").assertIsDisplayed()
        }
    }

    private fun assertNonOverlapping(firstTag: String, secondTag: String) {
        val firstBounds = composeRule.onNodeWithTag(firstTag)
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val secondBounds = composeRule.onNodeWithTag(secondTag)
            .assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        val overlaps = secondBounds.left < firstBounds.right &&
            secondBounds.right > firstBounds.left &&
            secondBounds.top < firstBounds.bottom &&
            secondBounds.bottom > firstBounds.top
        assertTrue(
            "Nodes $firstTag ($firstBounds) and $secondTag ($secondBounds) must not overlap",
            !overlaps
        )
    }
}
