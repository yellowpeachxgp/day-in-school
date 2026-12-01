package cn.edu.haut.campus.feature.opportunities

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToKey
import androidx.compose.ui.unit.height
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.guide.EligibilityState
import cn.edu.haut.campus.core.guide.RequirementFactSource
import cn.edu.haut.campus.feature.opportunities.preview.OpportunitiesPreviewFixtures
import cn.edu.haut.campus.feature.opportunities.state.OpportunitiesStatus
import cn.edu.haut.campus.feature.opportunities.state.OpportunitiesUiAction
import cn.edu.haut.campus.feature.opportunities.state.OpportunitiesUiState
import cn.edu.haut.campus.feature.opportunities.ui.OpportunitiesScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val OPPORTUNITIES_SEMANTICS_TALL_QUALIFIERS = "w393dp-h2200dp-440dpi"
private const val OPPORTUNITIES_SEMANTICS_FONT_200_QUALIFIERS = "w393dp-h1800dp-440dpi"

/**
 * 阶段 N（N-10）机会中心无障碍、ProvenanceBadge(DERIVED/ESTIMATED) 与 200% 双按钮堆叠语义测试。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = OPPORTUNITIES_SEMANTICS_TALL_QUALIFIERS)
class OpportunitiesSemanticsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun eligibilityMatchDisplaysDerivedAndEstimatedProvenanceBadgesWithoutRawEnums() {
        val mixedItem = OpportunitiesPreviewFixtures.item(
            id = "mixed-opportunity",
            eligibility = EligibilityState.NEEDS_VERIFICATION,
            requirementSource = RequirementFactSource.COMPUTED
        )
        val fullyDerivedItem = OpportunitiesPreviewFixtures.item(
            id = "derived-opportunity",
            eligibility = EligibilityState.ELIGIBLE,
            requirementSource = RequirementFactSource.COMPUTED
        ).let { base ->
            base.copy(
                missingRequirementIds = emptyList(),
                requirements = listOf(base.requirements.first { it.id == "gpa-3" })
            )
        }
        val state = OpportunitiesUiState(
            status = OpportunitiesStatus.READY,
            totalCount = 2,
            items = listOf(fullyDerivedItem, mixedItem),
            selectedItemId = "mixed-opportunity"
        )

        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                OpportunitiesScreen(state = state, onAction = {}, onBack = {})
            }
        }

        // 全部条件均由本地成绩推导完成时，卡片顶层显示 DERIVED（本地推导）
        composeRule.onNodeWithTag("opportunities_catalog_list").performScrollToKey("derived-opportunity")
        val derivedBadgeDesc = composeRule.onNodeWithTag("opportunity_eligibility_provenance_derived-opportunity")
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("全量化本地计算项须显示本地推导徽章", derivedBadgeDesc.contains("本地推导"))

        // 含未核实条件时遵循弱者传染：整体资格匹配显示 ESTIMATED（估算参考）
        composeRule.onNodeWithTag("opportunities_catalog_list").performScrollToKey("mixed-opportunity")
        val mixedBadgeDesc = composeRule.onNodeWithTag("opportunity_eligibility_provenance_mixed-opportunity")
            .performScrollTo()
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("含待核实条件须显示估算参考徽章", mixedBadgeDesc.contains("估算参考"))

        // 可计算条件（GPA）单独显示 DERIVED（本地推导）
        val gpaReqBadgeDesc = composeRule.onNodeWithTag("opportunity_req_provenance_gpa-3")
            .performScrollTo()
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("成绩库计算条件须显示本地推导徽章", gpaReqBadgeDesc.contains("本地推导"))

        // 来源使用 UNVERIFIED 中文徽章，绝不渲染裸英文 UNVERIFIED（未核验）
        val sourceBadgeDesc = composeRule.onNodeWithTag("opportunity_source_provenance_mixed-opportunity")
            .performScrollTo()
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("来源徽章须显示未经核验", sourceBadgeDesc.contains("未经核验"))
        assertTrue(
            "UI 禁止渲染裸英文枚举名 UNVERIFIED",
            composeRule.onAllNodesWithText("UNVERIFIED", substring = true).fetchSemanticsNodes().isEmpty()
        )
    }

    @Test
    fun materialCheckboxAndActionButtonsMeet48dpTouchTargetAndDispatchActions() {
        val actions = mutableListOf<OpportunitiesUiAction>()
        var backClicked = false

        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                OpportunitiesScreen(
                    state = OpportunitiesPreviewFixtures.manualOverride(),
                    onAction = { actions += it },
                    onBack = { backClicked = true }
                )
            }
        }

        composeRule.onNodeWithTag("opportunities_back_button")
            .assertIsDisplayed()
            .performClick()
        assertTrue("返回键应触发 onBack", backClicked)

        val checkbox = composeRule.onNodeWithTag("opportunity_material_checkbox_0")
        checkbox.performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        checkbox.performClick()
        assertTrue(
            "点击材料勾选框应派发 SetMaterialCompleted",
            actions.any { it is OpportunitiesUiAction.SetMaterialCompleted && it.materialIndex == 0 }
        )

        val openOverride = composeRule.onNodeWithTag("opportunity_open_override_demo-scholarship")
        openOverride.performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()
        assertTrue("应派发 OpenOverride", actions.any { it is OpportunitiesUiAction.OpenOverride })

        val clearOverride = composeRule.onNodeWithTag("opportunity_clear_override_demo-scholarship")
        clearOverride.performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()
        assertTrue("应派发 ClearOverride", actions.any { it is OpportunitiesUiAction.ClearOverride })
    }

    @Test
    @Config(sdk = [36], qualifiers = OPPORTUNITIES_SEMANTICS_FONT_200_QUALIFIERS)
    fun fontScale200StacksDualButtonsVerticallyAndDeadlineReminderStaysVisible() {
        composeRule.setContent {
            CampusPreviewHarness(fontScale = 2f, reduceMotion = true) {
                OpportunitiesScreen(
                    state = OpportunitiesPreviewFixtures.needsVerification(),
                    onAction = {},
                    onBack = {}
                )
            }
        }

        // 截止提醒卡片清晰可见
        composeRule.onNodeWithTag("opportunity_deadline_well_demo-scholarship")
            .performScrollTo()
            .assertIsDisplayed()

        // 200% 字号下「加入跟踪」与「收起详情」双按钮纵向堆叠且高度 >= 48dp
        val trackBtn = composeRule.onNodeWithTag("opportunity_track_button_demo-scholarship")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        val toggleBtn = composeRule.onNodeWithTag("opportunity_toggle_button_demo-scholarship")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)

        val trackBounds = trackBtn.getUnclippedBoundsInRoot()
        val toggleBounds = toggleBtn.getUnclippedBoundsInRoot()
        assertTrue("200% 字号下双按钮须纵向堆叠无横向挤压", toggleBounds.top >= trackBounds.bottom)
        assertTrue("按钮高度须满足 48dp", trackBounds.height >= TouchTargetTokens.MinInteractive)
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
            OpportunitiesPreviewFixtures.stageNViewStates.keys == expectedTags.keys
        )

        val overrideHolder = mutableStateOf<CampusViewState?>(null)
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                OpportunitiesScreen(
                    state = OpportunitiesPreviewFixtures.computedButStillNeedsVerification(),
                    onAction = {},
                    onBack = {},
                    stateOverride = overrideHolder.value
                )
            }
        }
        expectedTags.forEach { (key, expectedTag) ->
            val targetState = OpportunitiesPreviewFixtures.stageNViewStates.getValue(key)
            composeRule.runOnIdle { overrideHolder.value = targetState }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(expectedTag).assertIsDisplayed()
        }
    }
}
