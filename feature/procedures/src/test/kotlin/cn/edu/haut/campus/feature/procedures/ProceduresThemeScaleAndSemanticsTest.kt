package cn.edu.haut.campus.feature.procedures

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.theme.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.packages.datapack.DataPackFreshness
import cn.edu.haut.campus.feature.procedures.preview.ProceduresPreviewFixtures
import cn.edu.haut.campus.feature.procedures.state.ProceduresStatus
import cn.edu.haut.campus.feature.procedures.state.ProceduresUiAction
import cn.edu.haut.campus.feature.procedures.state.ProceduresUiState
import cn.edu.haut.campus.feature.procedures.ui.ProceduresScreen
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val PROCEDURES_STANDARD_QUALIFIERS = "w393dp-h1060dp-440dpi"
private const val PROCEDURES_FONT_200_QUALIFIERS = "w393dp-h1600dp-440dpi"
private const val PROCEDURES_SEMANTICS_TALL_QUALIFIERS = "w393dp-h2200dp-440dpi"

/**
 * 阶段 N（N-10）办事导航主题/字号/10 态截图基线与无障碍语义测试。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = PROCEDURES_STANDARD_QUALIFIERS)
class ProceduresThemeScaleAndSemanticsTest {

    @get:Rule
    val composeRule = createComposeRule()

    // --- 1. 浅/深/200% 与 Liquid Glass 截图基线 ---

    @Test
    fun procedures_inProgress_dark() = capture(
        state = ProceduresPreviewFixtures.inProgress(),
        darkTheme = true
    )

    @Test
    @Config(sdk = [36], qualifiers = PROCEDURES_FONT_200_QUALIFIERS)
    fun procedures_inProgress_font200() = capture(
        state = ProceduresPreviewFixtures.inProgress(),
        fontScale = 2f
    )

    @Test
    fun procedures_liquidGlass_dark() = capture(
        state = ProceduresPreviewFixtures.inProgress(),
        darkTheme = true,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    )

    // --- 2. 10 态矩阵完整截图基线（通过纯 UI stateOverride + stageNViewStates） ---

    @Test
    fun procedures_loading_light() = capture(
        state = ProceduresPreviewFixtures.inProgress(),
        stateOverride = ProceduresPreviewFixtures.stageNViewStates.getValue("loading")
    )

    @Test
    fun procedures_empty_light() = capture(
        state = ProceduresPreviewFixtures.inProgress(),
        stateOverride = ProceduresPreviewFixtures.stageNViewStates.getValue("empty")
    )

    @Test
    fun procedures_empty_dark() = capture(
        state = ProceduresPreviewFixtures.inProgress(),
        stateOverride = ProceduresPreviewFixtures.stageNViewStates.getValue("empty"),
        darkTheme = true
    )

    @Test
    fun procedures_partial_light() = capture(
        state = ProceduresPreviewFixtures.inProgress(),
        stateOverride = ProceduresPreviewFixtures.stageNViewStates.getValue("partial")
    )

    @Test
    fun procedures_stale_dark() = capture(
        state = ProceduresPreviewFixtures.inProgress(),
        stateOverride = ProceduresPreviewFixtures.stageNViewStates.getValue("stale"),
        darkTheme = true
    )

    @Test
    fun procedures_errorRetryable_light() = capture(
        state = ProceduresPreviewFixtures.inProgress(),
        stateOverride = ProceduresPreviewFixtures.stageNViewStates.getValue("error_retryable")
    )

    @Test
    fun procedures_errorTerminal_dark() = capture(
        state = ProceduresPreviewFixtures.inProgress(),
        stateOverride = ProceduresPreviewFixtures.stageNViewStates.getValue("error_terminal"),
        darkTheme = true
    )

    @Test
    fun procedures_needsPermission_light() = capture(
        state = ProceduresPreviewFixtures.inProgress(),
        stateOverride = ProceduresPreviewFixtures.stageNViewStates.getValue("needs_permission")
    )

    @Test
    fun procedures_needsLogin_light() = capture(
        state = ProceduresPreviewFixtures.inProgress(),
        stateOverride = ProceduresPreviewFixtures.stageNViewStates.getValue("needs_login")
    )

    @Test
    fun procedures_offline_light() = capture(
        state = ProceduresPreviewFixtures.inProgress(),
        stateOverride = ProceduresPreviewFixtures.stageNViewStates.getValue("offline")
    )

    @Test
    fun procedures_unsupported_light() = capture(
        state = ProceduresPreviewFixtures.inProgress(),
        stateOverride = ProceduresPreviewFixtures.stageNViewStates.getValue("unsupported")
    )

    @Test
    @Config(sdk = [36], qualifiers = PROCEDURES_FONT_200_QUALIFIERS)
    fun procedures_unsupported_font200() = capture(
        state = ProceduresPreviewFixtures.inProgress(),
        stateOverride = ProceduresPreviewFixtures.stageNViewStates.getValue("unsupported"),
        fontScale = 2f
    )

    // --- 3. 无障碍与 D1 语义断言 ---

    @Test
    @Config(sdk = [36], qualifiers = PROCEDURES_SEMANTICS_TALL_QUALIFIERS)
    fun materialCheckboxAndOfficialSourceButtonsMeet48dpTouchTargetAndD1Semantics() {
        val actions = mutableListOf<ProceduresUiAction>()
        var backClicked = false

        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                ProceduresScreen(
                    state = ProceduresPreviewFixtures.inProgress(),
                    onAction = { actions += it },
                    onBack = { backClicked = true }
                )
            }
        }

        // 返回键语义与响应
        val backNode = composeRule.onNodeWithTag("procedures_back_button")
        backNode.assertIsDisplayed().performClick()
        assertTrue("返回键应触发 onBack", backClicked)

        // 材料清单勾选框 >= 48dp 且语义完整
        val checkboxNode = composeRule.onNodeWithTag("procedure_material_checkbox_0")
        checkboxNode.performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        val checkboxDesc = checkboxNode.fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("材料勾选框需包含材料名与状态语义", checkboxDesc.contains("门诊收费票据"))
        checkboxNode.performClick()
        assertTrue(
            "点击材料勾选框应派发 SetMaterialCompleted",
            actions.any { it is ProceduresUiAction.SetMaterialCompleted && it.materialIndex == 0 }
        )

        // 公开来源入口按钮 >= 48dp 且明确声明非应用内官方通道（D1 红线）
        val sourceButton = composeRule.onNodeWithTag("procedure_source_link_0")
        sourceButton.performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        val sourceDesc = sourceButton.fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("公开来源按钮须标明外部页面与非官方通道边界", sourceDesc.contains("非应用内官方通道"))
        sourceButton.performClick()
        assertTrue(
            "点击公开来源按钮应派发 OpenSource",
            actions.any { it is ProceduresUiAction.OpenSource }
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = PROCEDURES_SEMANTICS_TALL_QUALIFIERS)
    fun provenanceBadgesDisplayUnverifiedOfficialStaleAndVerificationDates() {
        val unverifiedItem = ProceduresPreviewFixtures.item(id = "unverified-item")
        val officialItem = ProceduresPreviewFixtures.item(id = "official-item").copy(
            verificationLevel = VerificationLevel.SCHOOL_VERIFIED
        )
        val staleItem = ProceduresPreviewFixtures.item(
            id = "stale-item",
            freshness = DataPackFreshness.REVIEW_DUE
        )
        val state = ProceduresUiState(
            status = ProceduresStatus.READY,
            totalCount = 3,
            items = listOf(unverifiedItem, officialItem, staleItem),
            selectedItemId = null
        )

        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                ProceduresScreen(state = state, onAction = {}, onBack = {})
            }
        }

        composeRule.onNodeWithTag("procedures_catalog_list").performScrollToKey("unverified-item")
        val unverifiedDesc = composeRule.onNodeWithTag("procedure_provenance_badge_unverified-item")
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("UNVERIFIED 条目须显示未经核验徽章与核验日期", unverifiedDesc.contains("未经核验") && unverifiedDesc.contains("2026-11-20"))

        composeRule.onNodeWithTag("procedures_catalog_list").performScrollToKey("official-item")
        val officialDesc = composeRule.onNodeWithTag("procedure_provenance_badge_official-item")
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("SCHOOL_VERIFIED 条目须显示官方数据徽章与核验日期", officialDesc.contains("官方数据") && officialDesc.contains("2026-11-20"))

        composeRule.onNodeWithTag("procedures_catalog_list").performScrollToKey("stale-item")
        val staleDesc = composeRule.onNodeWithTag("procedure_stale_badge_stale-item")
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("REVIEW_DUE 条目须显示数据陈旧徽章与复核截止日期", staleDesc.contains("数据陈旧") && staleDesc.contains("2026-11-27"))

        // 顶部同时呈现 Stale 横幅
        composeRule.onNodeWithTag("campus_state_stale").assertIsDisplayed()
        assertTrue(
            "卡片须显式展示核验日期",
            composeRule.onAllNodesWithText("核验 2026-11-20", substring = true).fetchSemanticsNodes().isNotEmpty()
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = PROCEDURES_FONT_200_QUALIFIERS)
    fun fontScale200StacksCardAndStepButtonsVerticallyWith48dpTargets() {
        val state = ProceduresPreviewFixtures.untracked()
        composeRule.setContent {
            CampusPreviewHarness(fontScale = 2f, reduceMotion = true) {
                ProceduresScreen(state = state, onAction = {}, onBack = {})
            }
        }

        val startButton = composeRule.onNodeWithTag("procedure_start_button_medical-expense-reimbursement")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        val mapButton = composeRule.onNodeWithTag("procedure_map_button_medical-expense-reimbursement")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)

        val startBounds = startButton.getUnclippedBoundsInRoot()
        val mapBounds = mapButton.getUnclippedBoundsInRoot()
        assertTrue("200% 字号下双按钮须自适应纵向堆叠", mapBounds.top >= startBounds.bottom)
        assertTrue("按钮宽度须正常展开无裁切", startBounds.width.value > 0f && startBounds.height >= TouchTargetTokens.MinInteractive)
    }

    @Test
    fun allStageN10StatesRenderDistinctStateNodes() {
        val expectedTags = mapOf(
            "loading" to "campus_state_loading",
            "empty" to "campus_state_empty",
            "content" to "campus_state_content_container",
            "partial" to "campus_state_partial",
            "stale" to "campus_state_stale",
            "error_retryable" to "campus_state_error",
            "error_terminal" to "campus_state_error",
            "needs_permission" to "campus_state_needs_permission",
            "needs_login" to "campus_state_needs_login",
            "offline" to "campus_state_offline",
            "unsupported" to "campus_state_unsupported"
        )
        assertTrue(
            "stageNViewStates 必须覆盖全部 11 项状态键",
            ProceduresPreviewFixtures.stageNViewStates.keys == expectedTags.keys
        )

        val overrideHolder = mutableStateOf<CampusViewState?>(null)
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                ProceduresScreen(
                    state = ProceduresPreviewFixtures.inProgress(),
                    onAction = {},
                    onBack = {},
                    stateOverride = overrideHolder.value
                )
            }
        }
        expectedTags.forEach { (key, expectedTag) ->
            val targetState = ProceduresPreviewFixtures.stageNViewStates.getValue(key)
            composeRule.runOnIdle { overrideHolder.value = targetState }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(expectedTag).assertIsDisplayed()
        }
    }

    @Test
    fun errorStateIsNonRetryableWithBackActionOnly() {
        var backClicked = false
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                ProceduresScreen(
                    state = ProceduresPreviewFixtures.error(),
                    onAction = {},
                    onBack = { backClicked = true }
                )
            }
        }

        composeRule.onNodeWithTag("campus_state_error").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_primary_action_error").assertDoesNotExist()
        composeRule.onNodeWithTag("campus_state_secondary_action_error")
            .assertIsDisplayed()
            .performClick()
        assertTrue("错误态应保留返回按钮并触发 onBack", backClicked)
    }

    @Test
    fun searchFieldKeepsFocusWhenReviewDueBannerTogglesDuringFiltering() {
        val staleItem = ProceduresPreviewFixtures.item(
            id = "stale-medical",
            freshness = DataPackFreshness.REVIEW_DUE
        ).copy(title = "过期报销指南")
        val freshItem = ProceduresPreviewFixtures.item(
            id = "fresh-transcript",
            freshness = DataPackFreshness.CURRENT
        ).copy(title = "成绩单打印指南")
        val allItems = listOf(staleItem, freshItem)
        val stateHolder = mutableStateOf(
            ProceduresUiState(
                status = ProceduresStatus.READY,
                totalCount = allItems.size,
                items = allItems
            )
        )

        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                ProceduresScreen(
                    state = stateHolder.value,
                    onAction = { action ->
                        if (action is ProceduresUiAction.QueryChanged) {
                            val filtered = if (action.value.isBlank()) {
                                allItems
                            } else {
                                allItems.filter { it.title.contains(action.value) }
                            }
                            stateHolder.value = stateHolder.value.copy(
                                query = action.value,
                                items = filtered
                            )
                        }
                    },
                    onBack = {}
                )
            }
        }

        // 初始含 REVIEW_DUE 条目：展示 Stale 横幅并聚焦搜索框
        composeRule.onNodeWithTag("campus_state_stale").assertIsDisplayed()
        val searchField = composeRule.onNodeWithTag("procedures_search_field")
        searchField.performClick()
        composeRule.waitForIdle()
        searchField.assertIsFocused()

        // 过滤掉 REVIEW_DUE 条目（Stale -> Content）：横幅收起但搜索框绝不丢焦
        searchField.performTextInput("成绩单")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_stale").assertDoesNotExist()
        composeRule.onNodeWithTag("campus_state_content_container").assertIsDisplayed()
        searchField.assertIsFocused()

        // 继续输入无匹配关键词（过滤空态）：搜索框仍保持焦点
        searchField.performTextReplacement("不存在事项")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_stale").assertDoesNotExist()
        searchField.assertIsFocused()

        // 清空关键词重新命中 REVIEW_DUE 条目（Content -> Stale）：横幅恢复且搜索框仍不丢焦
        searchField.performTextReplacement("")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_stale").assertIsDisplayed()
        searchField.assertIsFocused()

        // 点击输入法「搜索」键：收起焦点并保留当前搜索词
        searchField.performTextInput("成绩单")
        composeRule.waitForIdle()
        searchField.performImeAction()
        composeRule.waitForIdle()
        searchField.assertIsNotFocused()
        assertEquals("成绩单", stateHolder.value.query)
    }

    private fun capture(
        state: ProceduresUiState,
        stateOverride: CampusViewState? = null,
        darkTheme: Boolean = false,
        fontScale: Float = 1f,
        uiDesignStyleKey: String = UiDesignStyle.FLUTTER_M3.key,
        themePaletteKey: String = PresetThemePalette.HAUT_BLUE.key
    ) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CampusPreviewHarness(
                darkTheme = darkTheme,
                fontScale = fontScale,
                reduceMotion = true,
                uiDesignStyleKey = uiDesignStyleKey,
                themePaletteKey = themePaletteKey
            ) {
                ProceduresScreen(
                    state = state,
                    onAction = {},
                    onBack = {},
                    stateOverride = stateOverride
                )
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onRoot().captureRoboImage()
    }
}
