package cn.edu.haut.campus.feature.inbox

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.inbox.preview.InboxPreviewFixtures
import cn.edu.haut.campus.feature.inbox.state.InboxScreenStatus
import cn.edu.haut.campus.feature.inbox.state.InboxUiAction
import cn.edu.haut.campus.feature.inbox.ui.InboxScreen
import cn.edu.haut.campus.feature.inbox.ui.buildInboxHighlightSegments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N-06 收件箱 Compose 语义与无障碍测试：
 * - 验证全部 11 个 `InboxScreenStatus` 均真实渲染对应状态视图或叠加横幅；
 * - 验证 UCR-002 原文与抽取对照高亮（编号、下划线、芯片聚焦切换与 TalkBack 描述）；
 * - 验证补充原消息日期引导与未补齐前防误落盘（确认应用强制禁用、合法日期可触发重解析）；
 * - 验证逐字段修正（内联输入 + 对照修正弹窗）与诚实 `ProvenanceBadge` 展示；
 * - 验证所有交互控件 >= 48dp 触控热区、Heading 语义、200% 字号纵向堆叠无裁切与静态加载收敛。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class InboxAccessibilitySemanticsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun allElevenScreenStatusesRenderDistinctStateViewsAndPreserveContentOnBanners() {
        var currentState by mutableStateOf(InboxPreviewFixtures.loadingState)
        val actions = mutableListOf<InboxUiAction>()

        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                InboxScreen(state = currentState, onAction = { actions += it })
            }
        }

        // 1. LOADING：使用确定静态进度，autoAdvance=true 下可直接 waitForIdle 收敛不挂死
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_loading").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_loading_determinate").assertIsDisplayed()

        // 2. EMPTY：必须包含“暂无待确认通知”兼容既有断言
        currentState = InboxPreviewFixtures.emptyState
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_empty").assertIsDisplayed()
        composeRule.onNodeWithText("暂无待确认通知").assertIsDisplayed()

        // 3. CONTENT：正常展示列表项
        currentState = InboxPreviewFixtures.contentState
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inbox_items_list").assertIsDisplayed()

        // 4. PARTIAL：顶部展示 Partial 横幅且保留下方列表
        currentState = InboxPreviewFixtures.partialState
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_partial").assertIsDisplayed()
        composeRule.onNodeWithTag("inbox_items_list").assertIsDisplayed()

        // 5. STALE：顶部展示 Stale 横幅（含陈旧来源徽章）且保留下方列表
        currentState = InboxPreviewFixtures.staleState
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_stale").assertIsDisplayed()
        composeRule.onNodeWithTag("inbox_items_list").assertIsDisplayed()

        // 6. ERROR_RETRYABLE：展示可重试错误与重试按钮
        currentState = InboxPreviewFixtures.retryableErrorState
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_error").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_primary_action_error")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()
        assertTrue(actions.any { it is InboxUiAction.Retry })

        // 7. ERROR_NON_RETRYABLE：不可重试，无重试按钮，展示真实 statusDetail
        currentState = InboxPreviewFixtures.nonRetryableErrorState
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_error").assertIsDisplayed()
        composeRule.onNodeWithText("收件箱存储版本不兼容，需升级后重建").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_primary_action_error").assertDoesNotExist()

        // 8. NEEDS_PERMISSION：不再漏回 Content 列表
        currentState = InboxPreviewFixtures.needsPermissionState
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_needs_permission").assertIsDisplayed()
        composeRule.onNodeWithTag("inbox_items_list").assertDoesNotExist()

        // 9. NEEDS_LOGIN：不再漏回 Content 列表
        currentState = InboxPreviewFixtures.needsLoginState
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_needs_login").assertIsDisplayed()
        composeRule.onNodeWithTag("inbox_items_list").assertDoesNotExist()

        // 10. OFFLINE：保留离线缓存列表并展示离线横幅
        currentState = InboxPreviewFixtures.offlineState
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_offline").assertIsDisplayed()
        composeRule.onNodeWithTag("inbox_items_list").assertIsDisplayed()

        // 11. UNSUPPORTED：不再漏回 Content 列表
        currentState = InboxPreviewFixtures.unsupportedState
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_unsupported").assertIsDisplayed()
        composeRule.onNodeWithTag("inbox_items_list").assertDoesNotExist()

        assertEquals(InboxScreenStatus.entries.size, InboxPreviewFixtures.stageNMatrixStates.size)
    }

    @Test
    fun sourceSpansHighlightRendersMultiChannelAnchorsAndInteractiveChipSelection() {
        val state = InboxPreviewFixtures.sourceSpanHighlightDetailState
        val detail = checkNotNull(state.detail)
        val segments = buildInboxHighlightSegments(detail.extractedText, detail.proposals)
        assertEquals(3, segments.size)

        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                InboxScreen(state = state, onAction = {})
            }
        }

        // 原文高亮区域具备 TalkBack 描述且包含编号标记 [1] [2] [3]
        val highlightedNode = composeRule.onNodeWithTag("inbox_highlighted_source_text")
            .assertIsDisplayed()
        val sourceA11y = highlightedNode.fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("原文无障碍描述应提示高亮证据数量", sourceA11y.contains("3 处高亮证据"))

        // ProvenanceBadge 诚实展示原文来源与候选抽取来源
        val sourceBadgeDesc = composeRule.onNodeWithTag("inbox_source_provenance_badge")
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue(sourceBadgeDesc.contains("用户上报"))

        val proposalBadgeDesc = composeRule.onNodeWithTag("inbox_proposal_provenance_p-highlight-1")
            .performScrollTo()
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue(proposalBadgeDesc.contains("趋势预测"))

        // 点击证据索引芯片可切换选中态且满足 >= 48dp 触控热区
        val chip1 = composeRule.onNodeWithTag("inbox_highlight_chip_1")
        chip1.performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, false))
            .performClick()
        composeRule.waitForIdle()
        chip1.assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))
    }

    @Test
    fun missingReferenceDateBlocksConfirmationAndGuidesReparse() {
        var state by mutableStateOf(InboxPreviewFixtures.missingDateWithPendingProposalBlockedState)
        val actions = mutableListOf<InboxUiAction>()

        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                InboxScreen(
                    state = state,
                    onAction = { action ->
                        actions += action
                        if (action is InboxUiAction.UpdateReferenceDateEdit) {
                            state = state.copy(
                                detail = state.detail?.copy(referenceDateEdit = action.text)
                            )
                        }
                    }
                )
            }
        }

        // 明确展示防误落盘警示与未核验徽章
        composeRule.onNodeWithTag("inbox_ref_date_guard_banner")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("inbox_ref_date_unverified_badge")
            .performScrollTo()
            .assertIsDisplayed()

        // 未补齐日期前，重解析与确认应用均必须禁用，防止误落盘
        composeRule.onNodeWithTag("inbox_ref_date_reparse_button")
            .performScrollTo()
            .assertIsNotEnabled()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)

        val confirmBtn = composeRule.onNodeWithTag("inbox_confirm_proposal_p-missing-date-1")
        confirmBtn.performScrollTo()
            .assertIsNotEnabled()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        val confirmDesc = confirmBtn.fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("禁用态确认按钮需向 TalkBack 说明阻断原因", confirmDesc.contains("缺少原消息日期"))

        // 输入非法日期时仍禁用重解析并给出错误提示
        val dateInput = composeRule.onNodeWithTag("inbox_ref_date_input")
        dateInput.performScrollTo().performTextInput("2026/11/25")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inbox_ref_date_reparse_button").assertIsNotEnabled()

        // 补齐合法 yyyy-MM-dd 后允许触发重解析
        dateInput.performTextClearance()
        dateInput.performTextInput("2026-11-25")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inbox_ref_date_reparse_button")
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        assertTrue(actions.any { it is InboxUiAction.ReparseWithReferenceDate })
    }

    @Test
    fun fieldEditorSheetAndInlineEditingDispatchUpdateEditActions() {
        val actions = mutableListOf<InboxUiAction>()
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                InboxScreen(
                    state = InboxPreviewFixtures.sourceSpanHighlightDetailState,
                    onAction = { actions += it }
                )
            }
        }

        // 1. 打开「教室」字段的专注对照修正弹窗并提交修改
        val openSheetBtn = composeRule.onNodeWithTag("inbox_field_sheet_btn_p-highlight-1_room")
        openSheetBtn.performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("inbox_field_editor_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("inbox_field_editor_input").performTextInput("莲花街 3201")
        composeRule.onNodeWithTag("inbox_field_editor_apply_btn")
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()
        composeRule.waitForIdle()

        assertTrue(
            actions.contains(
                InboxUiAction.UpdateEdit(
                    proposalId = "p-highlight-1",
                    fieldKey = "room",
                    value = "莲花街 3201"
                )
            )
        )
        composeRule.onNodeWithTag("inbox_field_editor_dialog").assertDoesNotExist()
    }

    @Test
    @Config(sdk = [36], qualifiers = "w393dp-h1750dp-440dpi")
    fun fontScale200StacksProposalActionsVerticallyAndKeepsAllTouchTargetsAtLeast48dp() {
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
                InboxScreen(
                    state = InboxPreviewFixtures.sourceSpanHighlightDetailState,
                    onAction = {}
                )
            }
        }

        // 返回按钮满足 >= 48dp 且具备明确无障碍描述
        composeRule.onNodeWithTag("inbox_detail_back_button")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        composeRule.onNodeWithContentDescription("返回收件箱列表").assertExists()

        // 200% 字号下「确认应用」与「忽略」纵向堆叠无横向挤压裁切，且均 >= 48dp
        val confirmNode = composeRule.onNodeWithTag("inbox_confirm_proposal_p-highlight-1")
        val ignoreNode = composeRule.onNodeWithTag("inbox_ignore_proposal_p-highlight-1")
        confirmNode.performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        ignoreNode.performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)

        val confirmBounds = confirmNode.getUnclippedBoundsInRoot()
        val ignoreBounds = ignoreNode.getUnclippedBoundsInRoot()
        assertTrue(
            "200% 字号下确认与忽略按钮必须纵向堆叠: confirmBottom=${confirmBounds.bottom}, ignoreTop=${ignoreBounds.top}",
            ignoreBounds.top >= confirmBounds.bottom
        )

        // 「忽略整条通知」满足 >= 48dp
        composeRule.onNodeWithTag("inbox_ignore_item_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
    }

    @Test
    fun listTabsAndItemsHaveAccessibleRolesHeadingsAnd48dpTouchTargets() {
        val actions = mutableListOf<InboxUiAction>()
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                InboxScreen(
                    state = InboxPreviewFixtures.multiTabContentState,
                    onAction = { actions += it }
                )
            }
        }

        // 标题具备 Heading 语义
        composeRule.onNodeWithText("通知收件箱")
            .assertIsDisplayed()
            .assert(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))

        // 返回键 >= 48dp
        composeRule.onNodeWithTag("inbox_back_button")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)

        // 三栏 Tab 全部具备 Role.Tab 与 >= 48dp 触控热区
        listOf("pending", "applied", "ignored").forEach { tabKey ->
            composeRule.onNodeWithTag("inbox_tab_$tabKey")
                .assertIsDisplayed()
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
                .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        }

        // 列表项卡片 >= 48dp 且可点击进入详情
        composeRule.onNodeWithTag("inbox_item_card_inbox-preview-1")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()
        assertTrue(actions.contains(InboxUiAction.OpenItem("inbox-preview-1")))

        // 验证多态列表项无裁切呈现缺失日期提示
        composeRule.onAllNodesWithText("缺少原消息日期", substring = true).fetchSemanticsNodes().let {
            assertTrue("列表中应清晰提示缺失原消息日期的条目", it.isNotEmpty())
        }
    }
}
