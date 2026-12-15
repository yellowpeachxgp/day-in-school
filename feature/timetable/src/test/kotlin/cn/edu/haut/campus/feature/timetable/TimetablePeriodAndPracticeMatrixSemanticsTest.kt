package cn.edu.haut.campus.feature.timetable

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextReplacement
import cn.edu.haut.campus.feature.timetable.preview.TimetablePreviewFixtures
import cn.edu.haut.campus.feature.timetable.preview.TimetableStageNPreviewHarness
import cn.edu.haut.campus.feature.timetable.state.TimetableScreenStatus
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.timetable.preview.TimetablePeriodMatrixPreviewFixtures
import cn.edu.haut.campus.feature.timetable.state.TimetableUiAction
import cn.edu.haut.campus.feature.timetable.ui.PeriodScheduleSchemeEditorDialog
import cn.edu.haut.campus.feature.timetable.ui.PracticeCourseScheduleMatrixDialogWithSeeds
import java.time.DayOfWeek
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N-03 `#22` 节次方案编辑器与实践课排课矩阵无障碍与交互语义测试：
 * 1. 验证两弹窗均提供 TalkBack 可操作的语义步进/批量平移按钮替代手势拖拽，且热区 >= 48dp；
 * 2. 验证批量平移、单节步进、上下调序、重叠冲突高亮横幅均真实工作；
 * 3. 验证保存动作精确派发至 `TimetableUiAction`。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class TimetablePeriodAndPracticeMatrixSemanticsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun periodEditorProvidesAccessibleBatchShiftStepAndReorderWithoutGestures() {
        val actions = mutableListOf<TimetableUiAction>()
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                PeriodScheduleSchemeEditorDialog(
                    term = TimetablePeriodMatrixPreviewFixtures.sampleTerm,
                    periodTimes = TimetablePeriodMatrixPreviewFixtures.allSamplePeriods,
                    schemes = TimetablePeriodMatrixPreviewFixtures.sampleSchemes,
                    writeCompletions = emptyMap(),
                    onDismiss = {},
                    onAction = { actions += it }
                )
            }
        }

        // 1. 仅下午/晚间批量平移 +30 分（夏令时场景）：无需任何手势拖拽
        composeRule.onNodeWithTag("period_scope_afternoon")
            .performScrollTo()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()

        val shiftPlus30 = composeRule.onNodeWithTag("period_batch_shift_30")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        val shiftDesc = shiftPlus30.fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("Batch shift button must expose Chinese TalkBack description, actual=$shiftDesc", shiftDesc.contains("平移"))
        shiftPlus30.performClick()
        composeRule.waitForIdle()

        // 第 1 节（上午）保持 08:00，第 5 节（下午）由 14:00 变为 14:30
        composeRule.onNodeWithTag("period_row_start_1").performScrollTo().assertTextContains("08:00")
        composeRule.onNodeWithTag("period_row_start_5").performScrollTo().assertTextContains("14:30")

        // 2. 单节步进 +5 分（>=48dp 热区 + 中文描述）
        val stepLater = composeRule.onNodeWithTag("period_row_later_1")
            .performScrollTo()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        val stepDesc = stepLater.fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("Single row step button must expose Chinese TalkBack description, actual=$stepDesc", stepDesc.contains("第 1 节"))
        stepLater.performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("period_row_start_1").performScrollTo().assertTextContains("08:05")

        // 3. 保存派发 SaveBasePeriodTimes，且包含准确平移后的时间
        composeRule.onNodeWithTag("period_scheme_save_button")
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()
        composeRule.waitForIdle()

        val saved = actions.filterIsInstance<TimetableUiAction.SaveBasePeriodTimes>().single()
        val p1 = saved.periods.first { it.periodNo == 1 }
        val p5 = saved.periods.first { it.periodNo == 5 }
        assertEquals(LocalTime.of(8, 5), p1.startLocalTime)
        assertEquals(LocalTime.of(14, 30), p5.startLocalTime)
    }

    @Test
    fun periodEditorDetectsOverlapConflictAndReorderFixesInvertedRows() {
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                PeriodScheduleSchemeEditorDialog(
                    term = TimetablePeriodMatrixPreviewFixtures.sampleTerm,
                    periodTimes = TimetablePeriodMatrixPreviewFixtures.conflictedBasePeriods,
                    schemes = emptyList(),
                    writeCompletions = emptyMap(),
                    onDismiss = {},
                    onAction = {}
                )
            }
        }

        // 重叠数据立即展示冲突横幅
        composeRule.onNodeWithTag("period_editor_conflict_banner")
            .performScrollTo()
            .assertIsDisplayed()

        // 单节上移/下移替代拖拽按钮热区 >= 48dp 且可交互
        composeRule.onNodeWithTag("period_row_up_2")
            .performScrollTo()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("period_row_start_1").performScrollTo().assertTextContains("08:55")
        composeRule.onNodeWithTag("period_row_start_2").performScrollTo().assertTextContains("08:00")
    }

    @Test
    fun practiceMatrixSupportsAccessibleBatchShiftStepAndDispatchesRules() {
        val actions = mutableListOf<TimetableUiAction>()
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                PracticeCourseScheduleMatrixDialogWithSeeds(
                    unscheduled = TimetablePeriodMatrixPreviewFixtures.sampleUnscheduledPractice,
                    writeCompletions = emptyMap(),
                    onDismiss = {},
                    onAction = { actions += it },
                    initialSeeds = TimetablePeriodMatrixPreviewFixtures.multiGroupReadySeeds
                )
            }
        }

        // 1. 批量平移：星期 +1天、节次 +2节、周次 +1周（全部 >= 48dp 且带中文 TalkBack 语义）
        listOf(
            "practice_batch_day_prev",
            "practice_batch_day_next",
            "practice_batch_period_prev",
            "practice_batch_period_next",
            "practice_batch_week_prev",
            "practice_batch_week_next"
        ).forEach { tag ->
            val node = composeRule.onNodeWithTag(tag)
                .performScrollTo()
                .assertIsDisplayed()
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            val desc = node.fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
            assertTrue("Batch button $tag must provide Chinese contentDescription", desc.isNotBlank())
        }

        composeRule.onNodeWithTag("practice_batch_day_next").performScrollTo().performClick()
        composeRule.onNodeWithTag("practice_batch_period_next").performScrollTo().performClick()
        composeRule.onNodeWithTag("practice_batch_week_next").performScrollTo().performClick()
        composeRule.waitForIdle()

        // 校验组 1 起始/结束节已由 1-4 平移至 3-6，周次由 12-15周 平移至 13-16周
        composeRule.onNodeWithTag("practice_group_1_start_field").performScrollTo().assertTextContains("3")
        composeRule.onNodeWithTag("practice_group_1_end_field").performScrollTo().assertTextContains("6")
        composeRule.onNodeWithTag("practice_group_1_weeks_field").performScrollTo().assertTextContains("13-16周")

        // 2. 单组步进替代按钮（起始 +1，热区 >= 48dp）
        composeRule.onNodeWithTag("practice_group_1_start_plus")
            .performScrollTo()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("practice_group_1_start_field").performScrollTo().assertTextContains("4")

        // 3. 确认排入课表，检查派发的排课规则精确反映批量平移和步进结果
        composeRule.onNodeWithTag("practice_matrix_confirm_button")
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()
        composeRule.waitForIdle()

        val scheduled = actions.filterIsInstance<TimetableUiAction.SchedulePracticalCourseMatrix>().single()
        assertEquals(3, scheduled.occurrences.size)
        // 原周一(1)/周三(3) +1天 → 周二(2)/周四(4)；原周五(5) +1天 → 周六(6)
        assertEquals(
            setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY, DayOfWeek.SATURDAY),
            scheduled.occurrences.map { it.weekday }.toSet()
        )
        assertTrue(scheduled.occurrences.all { it.weeks == setOf(13, 14, 15, 16) })
    }

    @Test
    fun practiceMatrixHighlightsOverlappingGroupsInRealTime() {
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                PracticeCourseScheduleMatrixDialogWithSeeds(
                    unscheduled = TimetablePeriodMatrixPreviewFixtures.sampleUnscheduledPractice,
                    writeCompletions = emptyMap(),
                    onDismiss = {},
                    onAction = {},
                    initialSeeds = TimetablePeriodMatrixPreviewFixtures.overlappingConflictSeeds
                )
            }
        }

        composeRule.onNodeWithTag("practice_matrix_conflict_banner")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun pendingBannerOpensFullEditorWithThreeDaysUndoAndConflictReview() {
        val actions = mutableListOf<TimetableUiAction>()
        composeRule.setContent {
            TimetableStageNPreviewHarness(
                state = TimetablePreviewFixtures.stateFor(TimetableScreenStatus.CONTENT),
                onAction = { actions += it }
            )
        }
        composeRule.onNodeWithText("全屏排课 ▸").performClick()
        composeRule.onNodeWithTag("practice_matrix_dialog").assertIsDisplayed()
        for (day in listOf(1, 3, 5)) {
            composeRule.onNodeWithTag("practice_group_1_day_$day").performScrollTo().performClick()
        }
        val summary = composeRule.onNodeWithTag("practice_schedule_summary")
        summary.performScrollTo().assertTextContains("共 9 次 · 9 天 · 3 次可能冲突")
        composeRule.onNodeWithTag("practice_undo_draft").performScrollTo().performClick()
        summary.assertTextContains("共 6 次 · 6 天 · 3 次可能冲突")
        composeRule.onNodeWithTag("practice_group_1_day_5").performScrollTo().performClick()
        composeRule.onNodeWithTag("practice_group_1_weeks_field").performScrollTo().performTextReplacement("14周")
        composeRule.onNodeWithTag("practice_missing_weeks").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("practice_matrix_confirm_button").performClick()
        assertTrue(actions.none { it is TimetableUiAction.SchedulePracticalCourseMatrix })
        composeRule.onNodeWithText("确认排入").performClick()
        val scheduled = actions.filterIsInstance<TimetableUiAction.SchedulePracticalCourseMatrix>().single()
        assertEquals(listOf(1, 3, 5), scheduled.occurrences.map { it.weekday.value })
        assertTrue(scheduled.occurrences.all { it.weeks == setOf(14) })
    }
}
