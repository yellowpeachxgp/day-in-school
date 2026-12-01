package cn.edu.haut.campus.feature.automation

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
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import cn.edu.haut.campus.core.automation.BuiltinAutomationTemplates
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.theme.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.automation.preview.AutomationPreviewFixtures
import cn.edu.haut.campus.feature.automation.state.AutomationScreenStatus
import cn.edu.haut.campus.feature.automation.state.AutomationTriggerChoice
import cn.edu.haut.campus.feature.automation.state.AutomationUiAction
import cn.edu.haut.campus.feature.automation.state.AutomationUiState
import cn.edu.haut.campus.feature.automation.ui.AutomationScreen
import java.time.DayOfWeek
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 阶段 N 卡 N-05 自动化模块 Compose 语义与无障碍测试：
 * - 验证 UCR-001 试运行结构化结果面板消费 `latestDryRun`，呈现 evaluations/evidence/outcomes 与 `ProvenanceBadge(SIMULATED)`，关闭派发 `ClearDryRun`；
 * - 验证可视化规则编辑器全部切换/触发器/星期/提交按钮 >= 48dp 且具备 TalkBack 语义，并明示不调用 BYOK AI 与陈旧数据保护；
 * - 验证 4 个内置模板卡片、11 态完整矩阵（含确定性 Loading 与 Partial/Stale/Offline 内容保留）、200% 字号与运行记录时间线。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class AutomationAccessibilitySemanticsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun dryRunResultSheetRendersStructuredDetailsProvenanceAndDispatchesClearDryRun() {
        val actions = mutableListOf<AutomationUiAction>()
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                AutomationScreen(
                    state = AutomationPreviewFixtures.dryRunResultState,
                    onAction = { actions += it }
                )
            }
        }

        composeRule.onNodeWithTag("automation_dry_run_sheet").assertIsDisplayed()
        val badgeNode = composeRule.onNodeWithTag("automation_dry_run_provenance_badge")
            .assertIsDisplayed()
        val badgeDesc = badgeNode.fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("试运行结果必须携带 SIMULATED 徽章语义", badgeDesc.contains("模拟演练"))

        // 验证条件评估、命中证据与模拟动作结果在试运行结果面板内完整呈现
        val inDryRunSheet = hasAnyAncestor(hasTestTag("automation_dry_run_sheet"))
        composeRule.onNode(inDryRunSheet and hasText("试运行命中（将执行）")).assertIsDisplayed()
        composeRule.onNode(inDryRunSheet and hasText("条件评估（2/2 项通过）")).performScrollTo().assertIsDisplayed()
        composeRule.onNode(inDryRunSheet and hasText("timetable.today")).performScrollTo().assertIsDisplayed()
        composeRule.onNode(inDryRunSheet and hasText("met.norway.campus")).performScrollTo().assertIsDisplayed()
        composeRule.onNode(inDryRunSheet and hasText("模拟动作结果（2 项）")).performScrollTo().assertIsDisplayed()
        composeRule.onNode(inDryRunSheet and hasText("发送本地通知")).performScrollTo().assertIsDisplayed()
        composeRule.onNode(inDryRunSheet and hasText("刷新首页卡片与小组件")).performScrollTo().assertIsDisplayed()

        // 验证顶部关闭图标按钮与底部关闭按钮均满足 >= 48dp 并派发 ClearDryRun
        val closeIcon = composeRule.onNodeWithTag("automation_dry_run_close_icon")
        closeIcon.assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()

        val closeButton = composeRule.onNodeWithTag("automation_dry_run_close_button")
        closeButton.assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()

        assertEquals(
            listOf(AutomationUiAction.ClearDryRun, AutomationUiAction.ClearDryRun),
            actions
        )
    }

    @Test
    fun dryRunUncertainSheetExplainsUnknownAndStaleEvidenceWithoutExecutingActions() {
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
                AutomationScreen(
                    state = AutomationPreviewFixtures.dryRunUncertainState,
                    onAction = {}
                )
            }
        }

        composeRule.onNodeWithTag("automation_dry_run_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("automation_dry_run_provenance_badge").assertIsDisplayed()
        composeRule.onNodeWithText("陈旧/证据不足已忽略").assertIsDisplayed()
        composeRule.onNodeWithText("证据不足（未知）").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("weather.terms").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("由于条件未全部满足，本次试运行不会执行任何动作。")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun visualRuleEditorTargetsMeet48dpExposeClearSemanticsAndDeclareLocalBoundaries() {
        val actions = mutableListOf<AutomationUiAction>()
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                AutomationScreen(
                    state = AutomationPreviewFixtures.editorState,
                    onAction = { actions += it }
                )
            }
        }

        // 明示不调用 BYOK AI、陈旧数据不触发确定性结论
        composeRule.onAllNodesWithText("不调用 BYOK AI", substring = true).onFirst().assertIsDisplayed()
        composeRule.onAllNodesWithText("数据陈旧", substring = true).onFirst().assertIsDisplayed()

        // 顶部栏返回与快捷试运行按钮均 >= 48dp
        listOf("automation_top_back", "automation_top_dry_run").forEach { tag ->
            composeRule.onNodeWithTag(tag)
                .assertIsDisplayed()
                .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        }

        // 5 类触发器选择胶囊均 >= 48dp 且含明确 TalkBack 文案
        AutomationTriggerChoice.entries.forEach { choice ->
            val node = composeRule.onNodeWithTag("automation_trigger_${choice.name.lowercase()}")
            node.performScrollTo()
                .assertIsDisplayed()
                .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            val desc = node.fetchSemanticsNode()
                .config[SemanticsProperties.ContentDescription].joinToString(" ")
            assertTrue("触发器 ${choice.name} 需含中文语义说明", desc.contains(choice.label))
        }

        // 7 个重复星期胶囊均 >= 48dp 且带清晰语义
        DayOfWeek.entries.forEach { day ->
            val node = composeRule.onNodeWithTag("automation_weekday_${day.name.lowercase()}")
            node.performScrollTo()
                .assertIsDisplayed()
                .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            val desc = node.fetchSemanticsNode()
                .config[SemanticsProperties.ContentDescription].joinToString(" ")
            assertTrue("星期 ${day.name} 需带重复星期语义", desc.contains("重复星期：周"))
        }

        // 关键开关行满足 >= 48dp 与 Role.Switch
        listOf(
            "automation_switch_rule_enabled",
            "automation_switch_has_class",
            "automation_switch_weather",
            "automation_switch_weather_terms",
            "automation_switch_act_notify",
            "automation_switch_act_refresh_home"
        ).forEach { tag ->
            composeRule.onNodeWithTag(tag)
                .performScrollTo()
                .assertIsDisplayed()
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Switch))
        }

        // 底部试运行与保存按钮 >= 48dp 并正确派发动作
        composeRule.onNodeWithTag("automation_editor_dry_run_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()
        composeRule.onNodeWithTag("automation_editor_save_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()

        assertTrue(actions.contains(AutomationUiAction.DryRunDraft))
        assertTrue(actions.contains(AutomationUiAction.SaveDraft))
    }

    @Test
    fun editorAt200PercentFontScaleKeepsControlsReachableAnd48dpTall() {
        composeRule.setContent {
            CampusPreviewHarness(fontScale = 2f, reduceMotion = true) {
                AutomationScreen(
                    state = AutomationPreviewFixtures.editorState,
                    onAction = {}
                )
            }
        }

        listOf(
            "automation_editor_trigger_card",
            "automation_editor_condition_card",
            "automation_editor_action_card",
            "automation_editor_dry_run_button",
            "automation_editor_save_button"
        ).forEach { tag ->
            val node = composeRule.onNodeWithTag(tag)
            node.performScrollTo().assertIsDisplayed()
            if (tag.endsWith("_button")) {
                node.assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            }
        }
    }

    @Test
    fun templateGalleryShowsAllFourBuiltinTemplatesAndDispatchesUseTemplate() {
        val actions = mutableListOf<AutomationUiAction>()
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                AutomationScreen(
                    state = AutomationPreviewFixtures.emptyState,
                    onAction = { actions += it }
                )
            }
        }

        composeRule.onNodeWithTag("campus_state_empty").assertIsDisplayed()
        assertEquals(4, BuiltinAutomationTemplates.all.size)
        BuiltinAutomationTemplates.all.forEach { template ->
            composeRule.onNodeWithTag("automation_template_card_${template.id}")
                .performScrollTo()
                .assertIsDisplayed()
            composeRule.onNodeWithTag("automation_use_template_${template.id}")
                .performScrollTo()
                .assertIsDisplayed()
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        }

        composeRule.onNodeWithTag("automation_use_template_${BuiltinAutomationTemplates.TEMPLATE_EARLY_RAIN_UMBRELLA}")
            .performScrollTo()
            .performClick()

        assertEquals(
            listOf(AutomationUiAction.UseTemplate(BuiltinAutomationTemplates.TEMPLATE_EARLY_RAIN_UMBRELLA)),
            actions
        )
    }

    @Test
    fun elevenStateMatrixRendersDistinctCampusStateContainersAnd48dpRuleActions() {
        var currentState by mutableStateOf<AutomationUiState>(AutomationPreviewFixtures.loadingState)
        val actions = mutableListOf<AutomationUiAction>()

        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                AutomationScreen(
                    state = currentState,
                    onAction = { actions += it }
                )
            }
        }

        val expectedTags = mapOf(
            AutomationScreenStatus.LOADING to "campus_state_loading",
            AutomationScreenStatus.EMPTY to "campus_state_empty",
            AutomationScreenStatus.CONTENT to "campus_state_content_container",
            AutomationScreenStatus.PARTIAL to "campus_state_partial",
            AutomationScreenStatus.STALE to "campus_state_stale",
            AutomationScreenStatus.ERROR_RETRYABLE to "campus_state_error",
            AutomationScreenStatus.ERROR_NON_RETRYABLE to "campus_state_error",
            AutomationScreenStatus.NEEDS_PERMISSION to "campus_state_needs_permission",
            AutomationScreenStatus.NEEDS_LOGIN to "campus_state_needs_login",
            AutomationScreenStatus.OFFLINE to "campus_state_offline",
            AutomationScreenStatus.UNSUPPORTED to "campus_state_unsupported"
        )

        AutomationPreviewFixtures.stateMatrix.forEach { (status, fixtureState) ->
            currentState = fixtureState
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(expectedTags.getValue(status)).assertIsDisplayed()
            if (status == AutomationScreenStatus.LOADING) {
                composeRule.onNodeWithTag("campus_state_loading_determinate").assertIsDisplayed()
            }
            if (status in setOf(
                    AutomationScreenStatus.PARTIAL,
                    AutomationScreenStatus.STALE,
                    AutomationScreenStatus.OFFLINE
                )
            ) {
                composeRule.onNodeWithTag("campus_state_content_container").assertExists()
            }
        }

        // 验证内容态规则卡片操作按钮 >= 48dp 与动作派发
        currentState = AutomationPreviewFixtures.contentState
        composeRule.waitForIdle()
        val ruleId = AutomationPreviewFixtures.sampleRule.id
        listOf(
            "automation_rule_switch_$ruleId",
            "automation_rule_runs_$ruleId",
            "automation_rule_edit_$ruleId",
            "automation_rule_delete_$ruleId"
        ).forEach { tag ->
            composeRule.onNodeWithTag(tag)
                .performScrollTo()
                .assertIsDisplayed()
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        }
        composeRule.onNodeWithTag("automation_rule_runs_$ruleId").performScrollTo().performClick()
        composeRule.onNodeWithTag("automation_rule_edit_$ruleId").performScrollTo().performClick()
        composeRule.onNodeWithTag("automation_rule_delete_$ruleId").performScrollTo().performClick()

        assertTrue(actions.contains(AutomationUiAction.OpenRuns(AutomationPreviewFixtures.sampleRule)))
        assertTrue(actions.contains(AutomationUiAction.EditRule(AutomationPreviewFixtures.sampleRule)))
        assertTrue(actions.contains(AutomationUiAction.DeleteRule(AutomationPreviewFixtures.sampleRule)))
    }

    @Test
    fun runHistoryTimelineDisplaysAllOutcomeCategoriesAndProvenanceBadges() {
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                AutomationScreen(
                    state = AutomationPreviewFixtures.richRunsState,
                    onAction = {}
                )
            }
        }

        composeRule.onNodeWithTag("automation_run_history_list").assertIsDisplayed()
        AutomationPreviewFixtures.richRuns.forEach { run ->
            composeRule.onNodeWithTag("automation_run_card_${run.runId}")
                .performScrollTo()
                .assertIsDisplayed()
        }
        composeRule.onNodeWithText("已命中并执行").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("陈旧/证据不足已忽略").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("静默时段已跳过").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("试运行命中（将执行）").performScrollTo().assertIsDisplayed()
        composeRule.onAllNodesWithText("执行失败").onFirst().performScrollTo().assertIsDisplayed()
    }

    @Test
    fun screenRendersAcrossAllFourDesignStylesInLightAndDark() {
        var styleKey by mutableStateOf(UiDesignStyle.FLUTTER_M3.key)
        var dark by mutableStateOf(false)

        composeRule.setContent {
            CampusPreviewHarness(
                darkTheme = dark,
                reduceMotion = true,
                uiDesignStyleKey = styleKey,
                themePaletteKey = if (styleKey == UiDesignStyle.LIQUID_GLASS.key) {
                    PresetThemePalette.LIQUID_GLASS.key
                } else {
                    PresetThemePalette.HAUT_BLUE.key
                }
            ) {
                AutomationScreen(
                    state = AutomationPreviewFixtures.richContentState,
                    onAction = {}
                )
            }
        }

        UiDesignStyle.entries.forEach { style ->
            listOf(false, true).forEach { isDark ->
                styleKey = style.key
                dark = isDark
                composeRule.waitForIdle()
                composeRule.onNodeWithTag("automation_screen_root").assertIsDisplayed()
            }
        }
    }
}
