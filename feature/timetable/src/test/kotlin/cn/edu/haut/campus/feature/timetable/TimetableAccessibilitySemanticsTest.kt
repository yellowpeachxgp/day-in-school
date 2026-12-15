package cn.edu.haut.campus.feature.timetable

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.assertTextContains
import cn.edu.haut.campus.core.designsystem.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.timetable.preview.TimetablePreviewFixtures
import cn.edu.haut.campus.feature.timetable.preview.TimetableStageNPreviewHarness
import cn.edu.haut.campus.feature.timetable.state.TimetableScreenStatus
import cn.edu.haut.campus.feature.timetable.state.TimetableUiAction
import cn.edu.haut.campus.feature.timetable.ui.TimetableEditingDialogs
import cn.edu.haut.campus.feature.timetable.ui.formatLargeFontCompactGridRoom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N-02a1 课表主视图无障碍与自适应排版语义测试：
 * - 验证 5日/7日 切换按钮与上/下一周按钮 >= 48dp 触控区与 contentDescription；
 * - 验证编辑弹窗内配色色块 >= 48dp 触控区、RadioButton 语义与选中状态切换；
 * - 验证 10 态统一状态视图与横幅的 heading、>= 48dp 按钮与 ProvenanceBadge；
 * - 验证周网格/周清单/总课表在 200% 字号下可读、带悬浮 Dock 避让与来源徽章。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class TimetableAccessibilitySemanticsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun dayCountToggleAndWeekNavigationButtonsMeet48dpAndContentDescriptions() {
        composeRule.setContent {
            TimetableStageNPreviewHarness(
                state = TimetablePreviewFixtures.stateFor(TimetableScreenStatus.CONTENT),
                reduceMotion = true
            )
        }

        val dayToggle = composeRule.onNodeWithTag("timetable_day_count_toggle")
        dayToggle.assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
        val initialDesc = dayToggle.fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("初始 5 日模式应描述可切换为 7 日课表", initialDesc.contains("5日课表"))

        dayToggle.performClick()
        composeRule.waitForIdle()
        val toggledDesc = dayToggle.fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("点击后应切换为 7 日课表语义描述", toggledDesc.contains("7日课表"))

        for (tagAndLabel in listOf(
            "timetable_prev_week_button" to "上一周",
            "timetable_next_week_button" to "下一周"
        )) {
            val node = composeRule.onNodeWithTag(tagAndLabel.first)
            node.assertIsDisplayed()
                .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            val descriptions = node.fetchSemanticsNode().config[SemanticsProperties.ContentDescription]
            assertEquals("${tagAndLabel.first} 仅应播报一次 ${tagAndLabel.second}", listOf(tagAndLabel.second), descriptions)
        }

        // TopBar 与网格区域均具备清晰操作描述
        composeRule.onNodeWithContentDescription("添加课程").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("导入").assertIsDisplayed()
    }

    @Test
    fun editingDialogColorSwatchesMeet48dpAndExposeRadioSemantics() {
        val contentState = TimetablePreviewFixtures.stateFor(TimetableScreenStatus.CONTENT)
        val firstRule = contentState.scheduleRules.first()

        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                TimetableEditingDialogs(
                    editingOccurrence = null,
                    onEditingOccurrenceDismiss = {},
                    editingMasterRule = firstRule,
                    onEditingMasterRuleDismiss = {},
                    confirmDeleteMasterRule = null,
                    onConfirmDeleteMasterRuleChange = {},
                    schedulingPracticalCourse = null,
                    onSchedulingPracticalCourseDismiss = {},
                    showAddCourseDialog = false,
                    onAddCourseDialogDismiss = {},
                    showTermSwitcherDialog = false,
                    onTermSwitcherDialogDismiss = {},
                    term = contentState.currentTerm,
                    terms = contentState.terms,
                    courses = contentState.courses,
                    rules = contentState.scheduleRules,
                    today = TimetablePreviewFixtures.fixedDate,
                    writeCompletions = emptyMap(),
                    onAction = {},
                    onNavigateToImporter = {},
                    onNavigateToMapWithRoom = {}
                )
            }
        }

        // 先在外层纵向滚动容器中滚入配色行，再横向检查各色块 >= 48dp 与单选语义
        composeRule.onNodeWithTag("timetable_color_swatch_picker").performScrollTo()
        composeRule.waitForIdle()

        for (idx in 0..3) {
            val swatch = composeRule.onNodeWithTag("timetable_color_swatch_$idx")
            swatch.performScrollTo()
                .assertIsDisplayed()
                .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
            val desc = swatch.fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
            assertTrue("配色色块 $idx 需包含无障碍描述", desc.contains("课程配色选项 ${idx + 1}"))
        }

        // 点击色块 1 后切换选中态
        composeRule.onNodeWithTag("timetable_color_swatch_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("timetable_color_swatch_1")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))
    }

    @Test
    fun allNonContentStatesAndBannersExposeHeadings48dpActionsAndProvenance() {
        var currentStatus by mutableStateOf(TimetableScreenStatus.LOADING)
        val actions = mutableListOf<TimetableUiAction>()

        composeRule.setContent {
            TimetableStageNPreviewHarness(
                state = TimetablePreviewFixtures.stateFor(currentStatus),
                reduceMotion = true,
                onAction = { actions += it }
            )
        }

        // 1. LOADING：使用确定性进度 + 底部 Dock 避让
        composeRule.onNodeWithTag("campus_state_loading").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_loading_determinate").assertIsDisplayed()
        composeRule.onNodeWithTag("timetable_status_dock_clearance")
            .assertHeightIsAtLeast(SpacingTokens.FloatingDockClearance)

        // 2. ERROR_RETRYABLE：主恢复按钮 >= 48dp 且派发导入动作
        currentStatus = TimetableScreenStatus.ERROR_RETRYABLE
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_primary_action_error")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()
        assertTrue(actions.any { it is TimetableUiAction.OpenImporter })

        // 3. NEEDS_LOGIN / NEEDS_PERMISSION / UNSUPPORTED / ERROR_TERMINAL
        for (status in listOf(
            TimetableScreenStatus.NEEDS_LOGIN,
            TimetableScreenStatus.NEEDS_PERMISSION,
            TimetableScreenStatus.UNSUPPORTED,
            TimetableScreenStatus.ERROR_TERMINAL
        )) {
            currentStatus = status
            composeRule.waitForIdle()
            val headings = composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
                .fetchSemanticsNodes()
            assertTrue("$status 必须包含 heading 语义", headings.isNotEmpty())
        }

        // 4. STALE 横幅：展示 STALE ProvenanceBadge 且保留周网格
        currentStatus = TimetableScreenStatus.STALE
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_stale").assertIsDisplayed()
        composeRule.onNodeWithText("数据陈旧").assertIsDisplayed()

        // 5. PARTIAL 横幅：展示 ESTIMATED ProvenanceBadge
        currentStatus = TimetableScreenStatus.PARTIAL
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_partial").assertIsDisplayed()
        composeRule.onNodeWithText("估算参考").assertIsDisplayed()

        // 6. OFFLINE 横幅
        currentStatus = TimetableScreenStatus.OFFLINE
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_offline").assertIsDisplayed()
    }

    @Test
    fun gridWeekListAndMasterViewsSupport200PercentScaleHeadingsAndDockClearance() {
        composeRule.setContent {
            TimetableStageNPreviewHarness(
                state = TimetablePreviewFixtures.stateFor(TimetableScreenStatus.CONTENT),
                fontScale = 2f,
                reduceMotion = true,
                uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
                themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
            )
        }

        // 周网格视图：底部 Dock 避让 >= 96dp
        composeRule.onNodeWithTag("timetable_grid_dock_clearance")
            .performScrollTo()
            .assertHeightIsAtLeast(SpacingTokens.FloatingDockClearance)

        // 切换至周清单视图
        composeRule.onNodeWithContentDescription("周清单").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("timetable_weeklist_dock_clearance")
            .performScrollTo()
            .assertHeightIsAtLeast(SpacingTokens.FloatingDockClearance)

        // 切换至总课表视图：展示来源 ProvenanceBadge（教务同步）与底部 Dock 避让
        composeRule.onNodeWithContentDescription("总课表").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("教务同步").onFirst().performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("timetable_master_dock_clearance")
            .performScrollTo()
            .assertHeightIsAtLeast(SpacingTokens.FloatingDockClearance)
    }

    @Test
    fun largeFontCompactGridRoomNormalizesCampusBuildingBeforeSuffix() {
        assertEquals("3教4102", formatLargeFontCompactGridRoom("莲花街校区3号教学楼4102"))
        assertEquals("A101", formatLargeFontCompactGridRoom("示例教学楼 A101"))
        assertEquals("1教", formatLargeFontCompactGridRoom("河南工业大学莲花街校区1号教学楼 报告厅"))
        assertEquals("", formatLargeFontCompactGridRoom("   "))
    }

    @Test
    fun chooseLastWeekAndReturnToCurrentOnBlankGrid() {
        composeRule.setContent {
            TimetableStageNPreviewHarness(
                state = TimetablePreviewFixtures.weekSample(TimetablePreviewFixtures.WeekSample.BLANK)
            )
        }
        composeRule.onNodeWithTag("timetable_week_picker").performClick()
        composeRule.onNodeWithTag("timetable_week_20").performScrollTo().performClick()
        composeRule.onNodeWithText("第 20 周暂无排课", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("回本周").performClick()
        composeRule.onNodeWithText("第 1 周暂无排课", substring = true).assertIsDisplayed()
    }

    @Test
    fun overlappingClassPickerDoesNotHideSecondGroup() {
        composeRule.setContent {
            TimetableStageNPreviewHarness(
                state = TimetablePreviewFixtures.weekSample(TimetablePreviewFixtures.WeekSample.PARTIAL_OVERLAP),
                darkTheme = true
            )
        }
        composeRule.onNodeWithText("冲突2").performClick()
        composeRule.onNodeWithText("乙班教师", substring = true).performClick()
        composeRule.onNodeWithText("当日临时教室").fetchSemanticsNode()
    }

    @Test
    fun firstTapDefaultsToSingleRoomAndDoesNotCopyDraftToSemester() {
        val actions = mutableListOf<TimetableUiAction>()
        composeRule.setContent {
            TimetableStageNPreviewHarness(
                state = TimetablePreviewFixtures.stateFor(TimetableScreenStatus.CONTENT),
                onAction = { actions += it }
            )
        }
        composeRule.onNodeWithText("A101", substring = true).performClick()
        composeRule.onNodeWithTag("timetable_once_room").performTextReplacement("临时教室")
        composeRule.onNodeWithContentDescription("整学期").performClick()
        composeRule.onNodeWithText("示例教学楼 A101").fetchSemanticsNode()
        composeRule.onNodeWithContentDescription("只改这次").performClick()
        composeRule.onNodeWithTag("timetable_once_room").assertTextContains("示例教学楼 A101")
            .performTextReplacement("新教室")
        composeRule.onNodeWithText("保存本次").performClick()
        val edit = actions.filterIsInstance<TimetableUiAction.SaveSingleDayOccurrenceEdit>().single()
        assertEquals(TimetablePreviewFixtures.fixedDate, edit.targetDate)
        assertEquals("新教室", edit.newRoom)
        assertTrue(actions.none { it is TimetableUiAction.SaveMergedCourseRuleEdit })
    }

    @Test
    fun singleMoveOffersOneStepUndoWithBothMembers() {
        val actions = mutableListOf<TimetableUiAction>()
        composeRule.setContent {
            TimetableStageNPreviewHarness(
                state = TimetablePreviewFixtures.weekSample(TimetablePreviewFixtures.WeekSample.MOVED),
                onAction = { actions += it }
            )
        }
        composeRule.onNodeWithText("撤销本次调整").performClick()
        val undo = actions.filterIsInstance<TimetableUiAction.RestoreCanceledGroup>().single()
        assertEquals("move", undo.groupRows.single().moveId)
        assertEquals(setOf("in", "out"), undo.occurrenceOverrides.map { it.id }.toSet())
    }

    @Test
    fun addMakeupLeavesOriginalAndRequiresDifferentTime() {
        val actions = mutableListOf<TimetableUiAction>()
        composeRule.setContent {
            TimetableStageNPreviewHarness(
                state = TimetablePreviewFixtures.stateFor(TimetableScreenStatus.CONTENT),
                onAction = { actions += it }
            )
        }
        composeRule.onNodeWithText("A101", substring = true).performClick()
        composeRule.onNodeWithContentDescription("补课").performClick()
        composeRule.onNodeWithText("添加补课").performClick()
        assertTrue(actions.isEmpty())
        composeRule.onNodeWithTag("timetable_once_date").performScrollTo().performTextReplacement("2026-01-08")
        composeRule.onNodeWithText("添加补课").performClick()
        val added = actions.single() as TimetableUiAction.AddMakeup
        assertEquals(TimetablePreviewFixtures.fixedDate.plusDays(1), added.date)
        assertEquals("示例教学楼 A101", added.room)
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h851dp-440dpi")
    fun swipingFromGridAndListChangesWeekWithoutPassingFirstWeek() {
        composeRule.setContent {
            TimetableStageNPreviewHarness(
                state = TimetablePreviewFixtures.weekSample(TimetablePreviewFixtures.WeekSample.BLANK)
            )
        }
        val body = composeRule.onNodeWithTag("timetable_week_body")
        body.performTouchInput { swipeRight() }
        composeRule.onNodeWithText("第 1 周暂无排课", substring = true).assertIsDisplayed()
        body.performTouchInput { swipeLeft() }
        composeRule.onNodeWithText("第 2 周暂无排课", substring = true).assertIsDisplayed()
        composeRule.onNodeWithContentDescription("周清单").performClick()
        body.performTouchInput { swipeRight() }
        composeRule.onNodeWithText("第 1 周").assertIsDisplayed()
    }
}
