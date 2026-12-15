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
import androidx.compose.ui.test.hasText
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
import cn.edu.haut.campus.core.inbox.ApplyPreviewField
import cn.edu.haut.campus.core.inbox.Confidence
import cn.edu.haut.campus.core.inbox.ExtractedText
import cn.edu.haut.campus.core.inbox.InboxActionEditor
import cn.edu.haut.campus.core.inbox.InboxApplyPlanner
import cn.edu.haut.campus.core.inbox.InboxCourseCandidate
import cn.edu.haut.campus.core.inbox.InboxOccurrenceSnapshot
import cn.edu.haut.campus.core.inbox.ParseContext
import cn.edu.haut.campus.core.inbox.RuleNoticeParser
import cn.edu.haut.campus.core.inbox.TermContext
import cn.edu.haut.campus.core.inbox.TextSpan
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.PeriodTime
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.feature.inbox.preview.InboxPreviewFixtures
import cn.edu.haut.campus.feature.inbox.state.InboxDetailUiModel
import cn.edu.haut.campus.feature.inbox.state.InboxProposalUiModel
import cn.edu.haut.campus.feature.inbox.state.InboxScreenStatus
import cn.edu.haut.campus.feature.inbox.state.InboxUiAction
import cn.edu.haut.campus.feature.inbox.state.InboxUiState
import cn.edu.haut.campus.feature.inbox.ui.InboxEvidenceRole
import cn.edu.haut.campus.feature.inbox.ui.InboxScreen
import cn.edu.haut.campus.feature.inbox.ui.buildHighlightedSourceText
import cn.edu.haut.campus.feature.inbox.ui.buildInboxHighlightSegments
import cn.edu.haut.campus.feature.inbox.ui.resolveLinkedSegmentsForField
import cn.edu.haut.campus.feature.inbox.ui.resolveSegmentEvidenceRole
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun aiEntryRequiresSeparateConsentAndOffersWithdrawalWithoutApplying() {
        var state by mutableStateOf(InboxPreviewFixtures.aiEntry)
        val actions = mutableListOf<InboxUiAction>()
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                InboxScreen(state = state, onAction = { actions += it })
            }
        }
        composeRule.onNodeWithTag("inbox_ai_preview").performScrollTo().performClick()
        assertEquals(InboxUiAction.PreviewAi, actions.single())
        state = InboxPreviewFixtures.aiReview
        val preview = checkNotNull(state.detail?.aiPreview)
        composeRule.onNodeWithText("示例通知原文").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("inbox_ai_cancel").performClick()
        assertEquals(InboxUiAction.CancelAi(preview), actions.last())
        assertTrue(actions.none { it is InboxUiAction.SendAi })
        state = InboxPreviewFixtures.aiEntry
        composeRule.waitForIdle()
        state = InboxPreviewFixtures.aiReview
        composeRule.onNodeWithTag("inbox_ai_send").performClick()
        assertEquals(InboxUiAction.SendAi(preview), actions.last())
        state = InboxPreviewFixtures.aiSuggestions
        composeRule.onNodeWithText("撤销 AI 候选").performScrollTo().performClick()
        assertEquals(InboxUiAction.WithdrawAi("ai-sample"), actions.last())
        assertTrue(actions.none { it is InboxUiAction.ConfirmProposal })
    }

    @Test
    fun emptyScanCanRetryAndRecoveredEvidenceOpensPhysicalPage() {
        var state by mutableStateOf(InboxPreviewFixtures.failedScan)
        val actions = mutableListOf<InboxUiAction>()
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                InboxScreen(state = state, onAction = { actions += it })
            }
        }
        composeRule.onNodeWithTag("inbox_retry_original").performScrollTo().performClick()
        assertEquals(InboxUiAction.RetryOriginal, actions.single())
        state = state.copy(detail = checkNotNull(state.detail).copy(retryingOriginal = true))
        composeRule.onNodeWithTag("inbox_retry_original").assertIsNotEnabled()
        state = InboxPreviewFixtures.scanEvidence
        composeRule.onNodeWithTag("inbox_highlight_chip_1").performScrollTo().performClick()
        composeRule.onNodeWithText("查看 PDF 原件第 3 页").performScrollTo().performClick()
        assertEquals(InboxUiAction.OpenOriginal("scan"), actions.last())
    }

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

        // 验证多态列表项无裁切呈现缺失日期提示及与详情页一致的 UNVERIFIED「待补齐日期」徽章
        composeRule.onAllNodesWithText("缺少原消息日期", substring = true).fetchSemanticsNodes().let {
            assertTrue("列表中应清晰提示缺失原消息日期的条目", it.isNotEmpty())
        }
        composeRule.onAllNodesWithText("待补齐日期").fetchSemanticsNodes().let {
            assertTrue("缺失原消息日期的列表项应展示与详情页一致的待补齐日期徽章", it.isNotEmpty())
        }
    }

    @Test
    fun absoluteDateNoticeWithoutReferenceDateDoesNotShowBlockingGuardAndAllowsConfirm() {
        val text = "学术讲座 2026-12-04 15:00 在 B202 举行"
        val dateStart = text.indexOf("2026-12-04")
        val timeStart = text.indexOf("15:00")
        val placeStart = text.indexOf("B202")
        val proposal = InboxProposalUiModel(
            proposalId = "p-abs-date-1",
            kindLabel = "新建日程",
            title = "学术讲座",
            statusName = "PENDING",
            fields = listOf(
                ApplyPreviewField("title", "标题", null, "学术讲座", Confidence.MEDIUM, editable = true),
                ApplyPreviewField("start", "开始", null, "2026-12-04 15:00", Confidence.HIGH, editable = true),
                ApplyPreviewField("place", "地点", null, "B202", Confidence.HIGH, editable = true)
            ),
            warnings = emptyList(),
            blockingIssues = emptyList(),
            duplicateNotice = false,
            editValues = emptyMap(),
            sourceSpans = listOf(
                TextSpan(dateStart, dateStart + "2026-12-04".length),
                TextSpan(timeStart, timeStart + "15:00".length),
                TextSpan(placeStart, placeStart + "B202".length)
            )
        )
        var state by mutableStateOf(
            InboxUiState(
                loading = false,
                status = InboxScreenStatus.CONTENT,
                detail = InboxDetailUiModel(
                    itemId = "item-abs-date",
                    extractedText = text,
                    originals = emptyList(),
                    referenceDateIso = null,
                    referenceDateEdit = "",
                    parseIssueKinds = emptyList(),
                    proposals = listOf(proposal)
                )
            )
        )
        val actions = mutableListOf<InboxUiAction>()

        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                InboxScreen(state = state, onAction = { actions += it })
            }
        }
        composeRule.waitForIdle()

        // 绝对日期通知即使 referenceDateIso == null，只要没有 MISSING_REFERENCE_DATE 就不应误报阻断
        composeRule.onNodeWithTag("inbox_ref_date_guard_banner").assertDoesNotExist()
        composeRule.onNodeWithTag("inbox_ref_date_unverified_badge").assertDoesNotExist()
        composeRule.onNodeWithText("需要补充原消息日期").assertDoesNotExist()
        composeRule.onNodeWithText("原消息日期").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("inbox_confirm_proposal_p-abs-date-1")
            .performScrollTo()
            .assertIsEnabled()
            .performClick()
        assertTrue(actions.any { it is InboxUiAction.ConfirmProposal && it.proposalId == "p-abs-date-1" })

        // 一旦存在真实 MISSING_REFERENCE_DATE 问题，则必须明确展示阻断警示并禁用确认应用
        state = state.copy(
            detail = state.detail?.copy(parseIssueKinds = listOf("MISSING_REFERENCE_DATE"))
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inbox_ref_date_guard_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("inbox_ref_date_unverified_badge").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("inbox_confirm_proposal_p-abs-date-1")
            .performScrollTo()
            .assertIsNotEnabled()
    }

    @Test
    fun focusingProposalRecoversAfterReparseReplacesProposalIdAndClearsSelectionOnUnfocus() {
        val initialState = InboxPreviewFixtures.sourceSpanHighlightDetailState
        val initialDetail = checkNotNull(initialState.detail)
        val oldProposal = initialDetail.proposals.single()
        var state by mutableStateOf(initialState)

        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                InboxScreen(state = state, onAction = {})
            }
        }
        composeRule.waitForIdle()

        // 1. 点击「聚焦原文高亮」聚焦旧候选并默认选中 #1
        composeRule.onNodeWithTag("inbox_focus_spans_${oldProposal.proposalId}")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inbox_highlight_chip_1")
            .performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))

        // 2. 二次点击「聚焦原文高亮」取消聚焦时，应同步清零 selectedSegmentNumber
        composeRule.onNodeWithTag("inbox_focus_spans_${oldProposal.proposalId}")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inbox_highlight_chip_1")
            .performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, false))

        // 3. 重新聚焦旧候选后，模拟同一 itemId 重解析生成新 proposalId
        composeRule.onNodeWithTag("inbox_focus_spans_${oldProposal.proposalId}")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inbox_highlight_chip_1")
            .performScrollTo()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))

        val reparsedProposal = oldProposal.copy(proposalId = "p-highlight-reparsed-2")
        state = state.copy(
            detail = initialDetail.copy(
                referenceDateIso = "2026-11-26",
                referenceDateEdit = "2026-11-26",
                proposals = listOf(reparsedProposal)
            )
        )
        composeRule.waitForIdle()

        // 重解析后不得残留死聚焦 ID 导致原文高亮消失，且旧的选中段编号应自动清理
        composeRule.onNodeWithText("本条暂无字符级原文锚点", substring = true).assertDoesNotExist()
        val highlightedAfterReparse = composeRule.onNodeWithTag("inbox_highlighted_source_text")
            .performScrollTo()
            .assertIsDisplayed()
        val sourceA11y = highlightedAfterReparse.fetchSemanticsNode()
            .config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue("重解析后原文高亮应保持 3 处证据", sourceA11y.contains("3 处高亮证据"))

        val chip1AfterReparse = composeRule.onNodeWithTag("inbox_highlight_chip_1")
        chip1AfterReparse.performScrollTo()
            .assertIsDisplayed()
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, false))
            .performClick()
        composeRule.waitForIdle()
        chip1AfterReparse.assert(SemanticsMatcher.expectValue(SemanticsProperties.Selected, true))
    }

    @Test
    fun rescheduleDualDatesShowAllRelatedEvidenceWithoutCitingOnlyOldDate() {
        val zone = ZoneId.of("Asia/Shanghai")
        val scope = SchoolAccountScope(
            schoolId = SchoolId("haut"),
            accountId = AccountId("acct-test"),
            profileId = ProfileId("prof-test")
        )
        val courseRef = EntityRef(EntityType.COURSE, "course-math-1", scope)
        val context = ParseContext(
            scope = scope,
            referenceDate = LocalDate.of(2026, 11, 25),
            term = TermContext(termId = "2026-fall", startDate = LocalDate.of(2026, 9, 7)),
            zone = zone,
            provenance = DataProvenance(
                providerId = "inbox-local",
                schoolId = scope.schoolId,
                accountId = scope.accountId,
                sourceSystem = "inbox"
            ),
            courses = listOf(InboxCourseCandidate(ref = courseRef, name = "高等数学"))
        )
        val occurrence = InboxOccurrenceSnapshot(
            occurrenceId = "occ-math-1",
            courseId = courseRef.id,
            courseName = "高等数学",
            teacher = "张老师",
            termId = "2026-fall",
            date = LocalDate.of(2026, 11, 27),
            teachingWeek = 12,
            startPeriod = 3,
            endPeriod = 4,
            startTime = LocalTime.of(10, 0),
            endTime = LocalTime.of(11, 40),
            room = "A101"
        )

        // (a) 真实解析相对双日期调课：「本周五」与「下周一」两个 span 均应保留，不得仅引用旧日期
        val relativeNotice = "高等数学本周五调至下周一，教室 A101。"
        val relativeAction = RuleNoticeParser()
            .parseReport(ExtractedText.fromPlainText(relativeNotice), context)
            .actions
            .single()
        val relativePreview = InboxApplyPlanner.buildItem(
            key = "p-reschedule-rel",
            action = relativeAction,
            occurrence = occurrence
        )
        val relativeProposal = InboxProposalUiModel(
            proposalId = "p-reschedule-rel",
            kindLabel = relativePreview.kindLabel,
            title = relativePreview.title,
            statusName = "PENDING",
            fields = relativePreview.fields,
            warnings = relativePreview.warnings,
            blockingIssues = relativePreview.blockingIssues,
            duplicateNotice = false,
            editValues = emptyMap(),
            sourceSpans = relativeAction.sourceSpans
        )
        val relativeSegments = buildInboxHighlightSegments(relativeNotice, listOf(relativeProposal))
        val relativeDateField = relativeProposal.fields.first { it.key == "date" }
        val relativeDateSegments = resolveLinkedSegmentsForField(
            field = relativeDateField,
            proposalId = relativeProposal.proposalId,
            proposalSegments = relativeSegments
        )
        assertEquals(listOf("本周五", "下周一"), relativeDateSegments.map { it.snippet })

        // (b) 真实解析绝对双日期调课：变更后目标日期应优先排序并标注「变更后 / 原值」角色
        val absoluteNotice = "高等数学 2026-11-27 调至 2026-11-30，教室 A101。"
        val absoluteAction = RuleNoticeParser()
            .parseReport(ExtractedText.fromPlainText(absoluteNotice), context)
            .actions
            .single()
        val absolutePreview = InboxApplyPlanner.buildItem(
            key = "p-reschedule-abs",
            action = absoluteAction,
            occurrence = occurrence
        )
        val absoluteProposal = InboxProposalUiModel(
            proposalId = "p-reschedule-abs",
            kindLabel = absolutePreview.kindLabel,
            title = absolutePreview.title,
            statusName = "PENDING",
            fields = absolutePreview.fields,
            warnings = absolutePreview.warnings,
            blockingIssues = absolutePreview.blockingIssues,
            duplicateNotice = false,
            editValues = emptyMap(),
            sourceSpans = absoluteAction.sourceSpans
        )
        val absoluteSegments = buildInboxHighlightSegments(absoluteNotice, listOf(absoluteProposal))
        val absoluteDateField = absoluteProposal.fields.first { it.key == "date" }
        val absoluteDateSegments = resolveLinkedSegmentsForField(
            field = absoluteDateField,
            proposalId = absoluteProposal.proposalId,
            proposalSegments = absoluteSegments
        )
        assertEquals(listOf("2026-11-30", "2026-11-27"), absoluteDateSegments.map { it.snippet })
        assertEquals(InboxEvidenceRole.TARGET_VALUE, resolveSegmentEvidenceRole(absoluteDateField, absoluteDateSegments[0]))
        assertEquals(InboxEvidenceRole.ORIGINAL_VALUE, resolveSegmentEvidenceRole(absoluteDateField, absoluteDateSegments[1]))

        // UI 对照修正弹窗同时展示两个日期证据与变更后修正提示
        var currentState by mutableStateOf(
            InboxUiState(
                loading = false,
                status = InboxScreenStatus.CONTENT,
                detail = InboxDetailUiModel(
                    itemId = "item-reschedule-dual",
                    extractedText = relativeNotice,
                    originals = emptyList(),
                    referenceDateIso = "2026-11-25",
                    referenceDateEdit = "2026-11-25",
                    parseIssueKinds = emptyList(),
                    proposals = listOf(relativeProposal)
                )
            )
        )
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                InboxScreen(state = currentState, onAction = {})
            }
        }
        composeRule.waitForIdle()

        // 相对日期双证据：两个关联片段芯片均存在，打开日期修正弹窗后同时展示「本周五」与「下周一」
        relativeDateSegments.forEach { seg ->
            composeRule.onNodeWithTag("inbox_field_span_link_${relativeProposal.proposalId}_date_${seg.number}")
                .performScrollTo()
                .assertIsDisplayed()
        }
        composeRule.onNodeWithTag("inbox_field_sheet_btn_${relativeProposal.proposalId}_date")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("inbox_field_editor_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("inbox_field_editor_source_item_${relativeDateSegments[0].number}")
            .assertIsDisplayed()
            .assert(hasText("本周五", substring = true))
        composeRule.onNodeWithTag("inbox_field_editor_source_item_${relativeDateSegments[1].number}")
            .assertIsDisplayed()
            .assert(hasText("下周一", substring = true))
        composeRule.onNodeWithTag("inbox_field_editor_multi_source_hint").assertIsDisplayed()
        composeRule.onNodeWithTag("inbox_field_editor_cancel_btn").performClick()
        composeRule.waitForIdle()

        // 切换为绝对日期双证据后，修正弹窗清晰标注变更后与原值
        currentState = currentState.copy(
            detail = currentState.detail?.copy(
                itemId = "item-reschedule-abs",
                extractedText = absoluteNotice,
                proposals = listOf(absoluteProposal)
            )
        )
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inbox_field_sheet_btn_${absoluteProposal.proposalId}_date")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inbox_field_editor_source_item_${absoluteDateSegments[0].number}")
            .assertIsDisplayed()
            .assert(hasText("变更后", substring = true))
            .assert(hasText("2026-11-30", substring = true))
        composeRule.onNodeWithTag("inbox_field_editor_source_item_${absoluteDateSegments[1].number}")
            .assertIsDisplayed()
            .assert(hasText("原值", substring = true))
            .assert(hasText("2026-11-27", substring = true))
    }

    @Test
    fun sharedSourceSpansAcrossMultipleProposalsPreserveLinksForEveryProposalInAllEvidenceView() {
        val zone = ZoneId.of("Asia/Shanghai")
        val scope = SchoolAccountScope(
            schoolId = SchoolId("haut"),
            accountId = AccountId("acct-test"),
            profileId = ProfileId("prof-test")
        )
        val context = ParseContext(
            scope = scope,
            referenceDate = LocalDate.of(2026, 12, 1),
            term = TermContext(termId = "2026-fall", startDate = LocalDate.of(2026, 9, 7)),
            zone = zone,
            provenance = DataProvenance(
                providerId = "inbox-local",
                schoolId = scope.schoolId,
                accountId = scope.accountId,
                sourceSystem = "inbox"
            )
        )
        val notice = "就业讲座 2026-12-04 15:00 举行，届时提交报名表。"
        val actions = RuleNoticeParser()
            .parseReport(ExtractedText.fromPlainText(notice), context)
            .actions
        assertEquals("应同时识别出讲座日程与提交待办两个候选", 2, actions.size)

        val proposals = actions.mapIndexed { idx, action ->
            val preview = InboxApplyPlanner.buildItem(key = "p-shared-${idx + 1}", action = action)
            InboxProposalUiModel(
                proposalId = "p-shared-${idx + 1}",
                kindLabel = preview.kindLabel,
                title = preview.title,
                statusName = "PENDING",
                fields = preview.fields,
                warnings = preview.warnings,
                blockingIssues = preview.blockingIssues,
                duplicateNotice = false,
                editValues = emptyMap(),
                sourceSpans = action.sourceSpans
            )
        }
        val eventProposal = proposals.first { it.kindLabel == "新建日程" }
        val taskProposal = proposals.first { it.kindLabel == "新建待办" }

        // 「全部证据」视图去重后同一原文区间只保留 1 个视觉锚点，但聚合全部贡献候选与各自匹配字段
        val allSegments = buildInboxHighlightSegments(notice, proposals, focusedProposalId = null)
        val dateSegments = allSegments.filter { it.snippet == "2026-12-04" }
        val timeSegments = allSegments.filter { it.snippet == "15:00" }
        assertEquals("共享日期区间在全部证据视图只应保留 1 个视觉锚点", 1, dateSegments.size)
        assertEquals("共享时刻区间在全部证据视图只应保留 1 个视觉锚点", 1, timeSegments.size)

        val sharedDateSeg = dateSegments.single()
        val sharedTimeSeg = timeSegments.single()
        assertEquals(setOf(eventProposal.proposalId, taskProposal.proposalId), sharedDateSeg.proposalIds)
        assertEquals(setOf(eventProposal.proposalId, taskProposal.proposalId), sharedTimeSeg.proposalIds)
        assertTrue(sharedDateSeg.matchesProposalField(eventProposal.proposalId, "start"))
        assertTrue(sharedDateSeg.matchesProposalField(taskProposal.proposalId, "due"))
        assertTrue(sharedTimeSeg.matchesProposalField(eventProposal.proposalId, "start"))
        assertTrue(sharedTimeSeg.matchesProposalField(taskProposal.proposalId, "due"))

        // UI 渲染全部证据视图时，第二个候选（新建待办）的截止时间字段仍完整展示共享的日期与时刻链接及弹窗参考
        val state = InboxUiState(
            loading = false,
            status = InboxScreenStatus.CONTENT,
            detail = InboxDetailUiModel(
                itemId = "item-shared-spans",
                extractedText = notice,
                originals = emptyList(),
                referenceDateIso = null,
                referenceDateEdit = "",
                parseIssueKinds = emptyList(),
                proposals = proposals
            )
        )
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                InboxScreen(state = state, onAction = {})
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("inbox_field_span_link_${eventProposal.proposalId}_start_${sharedTimeSeg.number}")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("inbox_field_span_link_${taskProposal.proposalId}_due_${sharedDateSeg.number}")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("inbox_field_span_link_${taskProposal.proposalId}_due_${sharedTimeSeg.number}")
            .performScrollTo()
            .assertIsDisplayed()

        composeRule.onNodeWithTag("inbox_field_sheet_btn_${taskProposal.proposalId}_due")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inbox_field_editor_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("inbox_field_editor_source_item_${sharedDateSeg.number}")
            .assertIsDisplayed()
            .assert(hasText("2026-12-04", substring = true))
        composeRule.onNodeWithTag("inbox_field_editor_source_item_${sharedTimeSeg.number}")
            .assertIsDisplayed()
            .assert(hasText("15:00", substring = true))
    }

    @Test
    fun highlightBuildersSafelyHandleOutOfBoundsOutOfOrderAndOverlappingSpans() {
        val text = "0123456789ABCDEF"
        val baseProposal = InboxProposalUiModel(
            proposalId = "p-edge",
            kindLabel = "单次调课",
            title = "边界测试",
            statusName = "PENDING",
            fields = emptyList(),
            warnings = emptyList(),
            blockingIssues = emptyList(),
            duplicateNotice = false,
            editValues = emptyMap(),
            sourceSpans = listOf(
                // 乱序 + endOffset > length（应裁剪到 text.length）
                TextSpan(startOffset = 12, endOffset = 999),
                // startOffset >= length（应安全丢弃）
                TextSpan(startOffset = text.length, endOffset = text.length + 5),
                TextSpan(startOffset = 50, endOffset = 60),
                // 嵌套重叠：0..8 包含 2..5
                TextSpan(startOffset = 2, endOffset = 5),
                TextSpan(startOffset = 0, endOffset = 8),
                // 部分重叠：6..11 与 0..8 部分重叠
                TextSpan(startOffset = 6, endOffset = 11)
            )
        )

        val segments = buildInboxHighlightSegments(text, listOf(baseProposal))
        // startOffset >= length 的两个 span 被丢弃，剩余 4 个按 (start, end) 递增排序且合法裁剪
        assertEquals(4, segments.size)
        assertEquals(listOf(0 to 8, 2 to 5, 6 to 11, 12 to text.length), segments.map { it.startOffset to it.endOffset })
        assertEquals(listOf(1, 2, 3, 4), segments.map { it.number })
        assertTrue(segments.all { it.startOffset in 0 until text.length && it.endOffset in 1..text.length })

        // 渲染浅色与深色高亮文本不崩溃、不重复拼接重叠字符且完整保留原文所有字符
        val lightRendered = buildHighlightedSourceText(text, segments, selectedSegmentNumber = 1, isDark = false)
        val darkRendered = buildHighlightedSourceText(text, segments, selectedSegmentNumber = 3, isDark = true)
        assertEquals("[1]01234567[3]89AB[4]CDEF", lightRendered.text)
        assertEquals("[1]01234567[3]89AB[4]CDEF", darkRendered.text)
        assertFalse(lightRendered.spanStyles.isEmpty())
        assertEquals(text, lightRendered.text.replace(Regex("\\[\\d+]"), ""))

        // 传入已失效的 focusedProposalId 时兜底展示全部候选证据而非空集
        val fallbackSegments = buildInboxHighlightSegments(
            extractedText = text,
            proposals = listOf(baseProposal),
            focusedProposalId = "p-deleted-stale"
        )
        assertEquals(segments.size, fallbackSegments.size)
    }

    @Test
    fun numericWeekdaysAndOcrSpacedTimeAndPeriodAlignWithRuleNoticeParser() {
        val zone = ZoneId.of("Asia/Shanghai")
        val scope = SchoolAccountScope(
            schoolId = SchoolId("haut"),
            accountId = AccountId("acct-test"),
            profileId = ProfileId("prof-test")
        )
        val courseRef = EntityRef(EntityType.COURSE, "course-math-1", scope)
        val context = ParseContext(
            scope = scope,
            referenceDate = LocalDate.of(2026, 11, 25),
            term = TermContext(termId = "2026-fall", startDate = LocalDate.of(2026, 9, 7)),
            zone = zone,
            provenance = DataProvenance(
                providerId = "inbox-local",
                schoolId = scope.schoolId,
                accountId = scope.accountId,
                sourceSystem = "inbox"
            ),
            courses = listOf(InboxCourseCandidate(ref = courseRef, name = "高等数学"))
        )
        val targetPeriods = mapOf(
            3 to PeriodTime("p3", "tt", 3, LocalTime.of(10, 0), LocalTime.of(10, 45)),
            4 to PeriodTime("p4", "tt", 4, LocalTime.of(10, 55), LocalTime.of(11, 40)),
            7 to PeriodTime("p7", "tt", 7, LocalTime.of(15, 0), LocalTime.of(15, 45)),
            8 to PeriodTime("p8", "tt", 8, LocalTime.of(15, 55), LocalTime.of(16, 40))
        )
        val occurrence = InboxOccurrenceSnapshot(
            occurrenceId = "occ-math-1",
            courseId = courseRef.id,
            courseName = "高等数学",
            teacher = "张老师",
            termId = "2026-fall",
            date = LocalDate.of(2026, 11, 27),
            teachingWeek = 12,
            startPeriod = 3,
            endPeriod = 4,
            startTime = LocalTime.of(10, 0),
            endTime = LocalTime.of(11, 40),
            room = "A101"
        )
        val parser = RuleNoticeParser()

        fun buildRescheduleProposal(
            id: String,
            notice: String,
            sourceOccurrence: InboxOccurrenceSnapshot = occurrence
        ): Pair<InboxProposalUiModel, List<cn.edu.haut.campus.feature.inbox.ui.InboxHighlightSegment>> {
            val action = parser.parseReport(ExtractedText.fromPlainText(notice), context).actions.single()
            val preview = InboxApplyPlanner.buildItem(
                key = id,
                action = action,
                occurrence = sourceOccurrence,
                targetPeriods = targetPeriods
            )
            val proposal = InboxProposalUiModel(
                proposalId = id,
                kindLabel = preview.kindLabel,
                title = preview.title,
                statusName = "PENDING",
                fields = preview.fields,
                warnings = preview.warnings,
                blockingIssues = preview.blockingIssues,
                duplicateNotice = false,
                editValues = emptyMap(),
                sourceSpans = action.sourceSpans
            )
            return proposal to buildInboxHighlightSegments(notice, listOf(proposal))
        }

        // 1. 真实解析：双日期数字星期「本周五调至下周1」不丢「下周1」，且 OCR 空格节次「第 7 - 8 节」与「计算中心405」准确落位
        val numericNotice = "高等数学本周五调至下周1，第 7 - 8 节，在计算中心405上课。"
        val (numericProposal, numericSegments) = buildRescheduleProposal("p-numeric-weekday", numericNotice)
        val dateField = numericProposal.fields.first { it.key == "date" }
        val periodField = numericProposal.fields.first { it.key == "period" }
        val roomField = numericProposal.fields.first { it.key == "room" }
        val numericDateSegments = resolveLinkedSegmentsForField(dateField, numericProposal.proposalId, numericSegments)
        assertEquals(listOf("本周五", "下周1"), numericDateSegments.map { it.snippet })
        assertEquals(
            listOf("第 7 - 8 节"),
            resolveLinkedSegmentsForField(periodField, numericProposal.proposalId, numericSegments).map { it.snippet }
        )
        assertEquals(
            listOf("计算中心405"),
            resolveLinkedSegmentsForField(roomField, numericProposal.proposalId, numericSegments).map { it.snippet }
        )

        // 2. 真实解析：教学周数字星期与带空格可选前缀「第12周 星期5」「下个周 1」「第12周1」「周5」均不丢链
        val weekPrefixNotice = "高等数学第12周 星期5调至下个周 1，教室北栋204。"
        val (weekPrefixProposal, weekPrefixSegments) = buildRescheduleProposal("p-week-prefix", weekPrefixNotice)
        assertEquals(
            listOf("第12周 星期5", "下个周 1"),
            resolveLinkedSegmentsForField(
                weekPrefixProposal.fields.first { it.key == "date" },
                weekPrefixProposal.proposalId,
                weekPrefixSegments
            ).map { it.snippet }
        )
        assertEquals(
            listOf("北栋204"),
            resolveLinkedSegmentsForField(
                weekPrefixProposal.fields.first { it.key == "room" },
                weekPrefixProposal.proposalId,
                weekPrefixSegments
            ).map { it.snippet }
        )

        val teachingWeekNotice = "高等数学第12周1调至周5，在机房202上课。"
        val (teachingWeekProposal, teachingWeekSegments) = buildRescheduleProposal(
            id = "p-teaching-week",
            notice = teachingWeekNotice,
            sourceOccurrence = occurrence.copy(date = LocalDate.of(2026, 11, 23))
        )
        assertEquals(
            listOf("第12周1", "周5"),
            resolveLinkedSegmentsForField(
                teachingWeekProposal.fields.first { it.key == "date" },
                teachingWeekProposal.proposalId,
                teachingWeekSegments
            ).map { it.snippet }
        )
        assertEquals(
            listOf("机房202"),
            resolveLinkedSegmentsForField(
                teachingWeekProposal.fields.first { it.key == "room" },
                teachingWeekProposal.proposalId,
                teachingWeekSegments
            ).map { it.snippet }
        )

        // 3. 真实解析：OCR 空格时刻「15 : 00」「9 ： 30」「下午 3 点 30 分」正确关联时间字段，且「讲座」不被座后缀误伤
        listOf(
            Triple("就业讲座 2026-12-04 15 : 00 在物理实验室301举行。", "15 : 00", "物理实验室301"),
            Triple("学术报告会 2026-12-04 9 ： 30 在体育馆101举行。", "9 ： 30", "体育馆101"),
            Triple("学院会议 2026-12-04 下午 3 点 30 分 在西区201举行。", "3 点 30 分", "西区201")
        ).forEachIndexed { idx, (eventNotice, expectedTimeSnippet, expectedPlaceSnippet) ->
            val eventAction = parser.parseReport(ExtractedText.fromPlainText(eventNotice), context).actions.single()
            val eventPreview = InboxApplyPlanner.buildItem(key = "p-ocr-time-$idx", action = eventAction)
            val eventProposal = InboxProposalUiModel(
                proposalId = "p-ocr-time-$idx",
                kindLabel = eventPreview.kindLabel,
                title = eventPreview.title,
                statusName = "PENDING",
                fields = eventPreview.fields,
                warnings = eventPreview.warnings,
                blockingIssues = eventPreview.blockingIssues,
                duplicateNotice = false,
                editValues = emptyMap(),
                sourceSpans = eventAction.sourceSpans
            )
            val eventSegments = buildInboxHighlightSegments(eventNotice, listOf(eventProposal))
            val startField = eventProposal.fields.first { it.key == "start" }
            val placeField = eventProposal.fields.first { it.key == "place" }
            assertEquals(
                listOf("2026-12-04", expectedTimeSnippet),
                resolveLinkedSegmentsForField(startField, eventProposal.proposalId, eventSegments).map { it.snippet }
            )
            assertEquals(
                listOf(expectedPlaceSnippet),
                resolveLinkedSegmentsForField(placeField, eventProposal.proposalId, eventSegments).map { it.snippet }
            )
            if (idx == 0) {
                val titleField = eventProposal.fields.first { it.key == "title" }
                assertEquals(
                    listOf("讲座"),
                    resolveLinkedSegmentsForField(titleField, eventProposal.proposalId, eventSegments).map { it.snippet }
                )
            }
        }

        // 4. UI 端回归：打开「高等数学本周五调至下周1」日期修正弹窗同时展示「本周五」与「下周1」
        val uiState = InboxUiState(
            loading = false,
            status = InboxScreenStatus.CONTENT,
            detail = InboxDetailUiModel(
                itemId = "item-numeric-weekday-ui",
                extractedText = numericNotice,
                originals = emptyList(),
                referenceDateIso = "2026-11-25",
                referenceDateEdit = "2026-11-25",
                parseIssueKinds = emptyList(),
                proposals = listOf(numericProposal)
            )
        )
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                InboxScreen(state = uiState, onAction = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inbox_field_sheet_btn_${numericProposal.proposalId}_date")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inbox_field_editor_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("inbox_field_editor_source_item_${numericDateSegments[0].number}")
            .assertIsDisplayed()
            .assert(hasText("本周五", substring = true))
        composeRule.onNodeWithTag("inbox_field_editor_source_item_${numericDateSegments[1].number}")
            .assertIsDisplayed()
            .assert(hasText("下周1", substring = true))
    }

    @Test
    fun endTimeOcrVariantsAndExtendedRoomSuffixesMatchExpectedFields() {
        // 1. CreateEvent 含结束时刻：开始与结束时刻（含普通与 OCR 空格格式）分别优先命中 start 与 end
        val eventText = "学术讲座 2026-12-04 15 : 00 至 17 : 00（备选 17:00）在主座302举行"
        fun spanIn(text: String, token: String): TextSpan {
            val start = text.indexOf(token)
            assertTrue("测试原文缺少片段: $token", start >= 0)
            return TextSpan(start, start + token.length)
        }
        val eventProposal = InboxProposalUiModel(
            proposalId = "p-event-end",
            kindLabel = "新建日程",
            title = "学术讲座",
            statusName = "PENDING",
            fields = listOf(
                ApplyPreviewField("title", "标题", null, "学术讲座", Confidence.MEDIUM, editable = true),
                ApplyPreviewField("start", "开始", null, "2026-12-04 15:00", Confidence.HIGH, editable = true),
                ApplyPreviewField("end", "结束", null, "2026-12-04 17:00", Confidence.HIGH, editable = true),
                ApplyPreviewField("place", "地点", null, "主座302", Confidence.HIGH, editable = true)
            ),
            warnings = emptyList(),
            blockingIssues = emptyList(),
            duplicateNotice = false,
            editValues = emptyMap(),
            sourceSpans = listOf(
                spanIn(eventText, "讲座"),
                spanIn(eventText, "2026-12-04"),
                spanIn(eventText, "15 : 00"),
                spanIn(eventText, "17 : 00"),
                spanIn(eventText, "17:00"),
                spanIn(eventText, "主座302")
            )
        )
        val eventSegments = buildInboxHighlightSegments(eventText, listOf(eventProposal))
        assertEquals(
            listOf("2026-12-04", "15 : 00"),
            resolveLinkedSegmentsForField(eventProposal.fields[1], eventProposal.proposalId, eventSegments).map { it.snippet }
        )
        assertEquals(
            listOf("17 : 00", "17:00"),
            resolveLinkedSegmentsForField(eventProposal.fields[2], eventProposal.proposalId, eventSegments).map { it.snippet }
        )
        assertEquals(
            listOf("主座302"),
            resolveLinkedSegmentsForField(eventProposal.fields[3], eventProposal.proposalId, eventSegments).map { it.snippet }
        )
        assertEquals(
            listOf("讲座"),
            resolveLinkedSegmentsForField(eventProposal.fields[0], eventProposal.proposalId, eventSegments).map { it.snippet }
        )

        // 2. OCR 空格变体：「星期 3」「3 ~ 4 节」「下午 3 点 30 分」正确命中日期、节次、时间字段
        val ocrVariantText = "高等数学调至星期 3，3 ~ 4 节，下午 3 点 30 分。"
        val ocrProposal = InboxProposalUiModel(
            proposalId = "p-ocr-variants",
            kindLabel = "单次调课",
            title = "高等数学调课",
            statusName = "PENDING",
            fields = listOf(
                ApplyPreviewField("date", "日期", "2026-11-27", "2026-12-02", Confidence.HIGH, editable = true),
                ApplyPreviewField("period", "节次", "第1-2节", "第3-4节", Confidence.HIGH, editable = true),
                ApplyPreviewField("time", "时间", "08:00–09:40", "15:30–17:10", Confidence.MEDIUM),
                ApplyPreviewField("room", "教室", "A101", "A101", Confidence.HIGH, editable = true)
            ),
            warnings = emptyList(),
            blockingIssues = emptyList(),
            duplicateNotice = false,
            editValues = emptyMap(),
            sourceSpans = listOf(
                spanIn(ocrVariantText, "星期 3"),
                spanIn(ocrVariantText, "3 ~ 4 节"),
                spanIn(ocrVariantText, "下午 3 点 30 分")
            )
        )
        val ocrSegments = buildInboxHighlightSegments(ocrVariantText, listOf(ocrProposal))
        assertEquals(listOf("星期 3"), resolveLinkedSegmentsForField(ocrProposal.fields[0], ocrProposal.proposalId, ocrSegments).map { it.snippet })
        assertEquals(listOf("3 ~ 4 节"), resolveLinkedSegmentsForField(ocrProposal.fields[1], ocrProposal.proposalId, ocrSegments).map { it.snippet })
        assertEquals(listOf("下午 3 点 30 分"), resolveLinkedSegmentsForField(ocrProposal.fields[2], ocrProposal.proposalId, ocrSegments).map { it.snippet })

        // 3. roomSnippetRegex 覆盖全部 栋/馆/区/座/中心/机房/实验室 后缀（即便标题含同词也必须优先命中 place 而非字面回落 title）
        val extendedRooms = listOf(
            "北栋204", "3栋",
            "体育馆101", "图书馆",
            "西区201", "东区",
            "主座302", "A座",
            "计算中心405", "计算中心",
            "机房202", "一号机房",
            "物理实验室301", "物理实验室"
        )
        extendedRooms.forEachIndexed { idx, roomToken ->
            val notice = "关于在${roomToken}开展的活动"
            val proposal = InboxProposalUiModel(
                proposalId = "p-room-suffix-$idx",
                kindLabel = "新建日程",
                title = notice,
                statusName = "PENDING",
                fields = listOf(
                    ApplyPreviewField("title", "标题", null, notice, Confidence.MEDIUM, editable = true),
                    ApplyPreviewField("place", "地点", null, "待确认", Confidence.LOW, editable = true)
                ),
                warnings = emptyList(),
                blockingIssues = emptyList(),
                duplicateNotice = false,
                editValues = emptyMap(),
                sourceSpans = listOf(spanIn(notice, roomToken))
            )
            val segments = buildInboxHighlightSegments(notice, listOf(proposal))
            assertEquals("房间后缀 $roomToken 应匹配地点字段", "place", segments.single().matchedFieldKey)
        }
    }

    @Test
    fun singleDigitClockTokensNeverFalseMatchTwoDigitHoursAndBoundariesHold() {
        val zone = ZoneId.of("Asia/Shanghai")
        val scope = SchoolAccountScope(
            schoolId = SchoolId("haut"),
            accountId = AccountId("acct-clock-boundary"),
            profileId = ProfileId("prof-clock-boundary")
        )
        val context = ParseContext(
            scope = scope,
            referenceDate = LocalDate.of(2026, 11, 25),
            term = TermContext(termId = "2026-fall", startDate = LocalDate.of(2026, 9, 7)),
            zone = zone,
            provenance = DataProvenance(
                providerId = "inbox-local",
                schoolId = scope.schoolId,
                accountId = scope.accountId,
                sourceSystem = "inbox"
            ),
            courses = emptyList()
        )
        val parser = RuleNoticeParser()

        fun buildEditedEventProposal(
            id: String,
            notice: String,
            edits: Map<String, String>
        ): Pair<InboxProposalUiModel, List<cn.edu.haut.campus.feature.inbox.ui.InboxHighlightSegment>> {
            val parsed = parser.parseReport(ExtractedText.fromPlainText(notice), context).actions.single()
            val edited = InboxActionEditor.applyEdits(parsed, edits, zone)
            val preview = InboxApplyPlanner.buildItem(key = id, action = edited, zone = zone)
            val proposal = InboxProposalUiModel(
                proposalId = id,
                kindLabel = preview.kindLabel,
                title = preview.title,
                statusName = "PENDING",
                fields = preview.fields,
                warnings = preview.warnings,
                blockingIssues = preview.blockingIssues,
                duplicateNotice = false,
                editValues = edits,
                sourceSpans = edited.sourceSpans
            )
            return proposal to buildInboxHighlightSegments(notice, listOf(proposal))
        }

        // 1. 真实链路：下午1：00（start=13:00）手动补充 end=21:00 后，1：00 必须归属 start 而非误命中 end
        val afternoonOneNotice = "学术报告会 2026-12-04 下午1：00 开始。"
        val (afternoonOneProposal, afternoonOneSegments) = buildEditedEventProposal(
            id = "p-pm-1-vs-21",
            notice = afternoonOneNotice,
            edits = mapOf("end" to "2026-12-04 21:00")
        )
        val pmStartField = afternoonOneProposal.fields.first { it.key == "start" }
        val pmEndField = afternoonOneProposal.fields.first { it.key == "end" }
        assertEquals("2026-12-04 13:00", pmStartField.after)
        assertEquals("2026-12-04 21:00", pmEndField.after)
        assertEquals(
            listOf("2026-12-04", "1：00"),
            resolveLinkedSegmentsForField(pmStartField, afternoonOneProposal.proposalId, afternoonOneSegments).map { it.snippet }
        )
        assertEquals(
            emptyList<String>(),
            resolveLinkedSegmentsForField(pmEndField, afternoonOneProposal.proposalId, afternoonOneSegments).map { it.snippet }
        )

        // 即使同步改动 start=14:00 且补充 end=21:00 或次日 01:00，原文「下午1：00」仍归属 start，end 绝不误引
        listOf("2026-12-04 21:00", "2026-12-05 01:00").forEachIndexed { idx, endValue ->
            val (proposal, segments) = buildEditedEventProposal(
                id = "p-pm-1-start-edited-$idx",
                notice = afternoonOneNotice,
                edits = mapOf("start" to "2026-12-04 14:00", "end" to endValue)
            )
            assertEquals(
                listOf("2026-12-04", "1：00"),
                resolveLinkedSegmentsForField(proposal.fields.first { it.key == "start" }, proposal.proposalId, segments)
                    .map { it.snippet }
            )
            assertEquals(
                emptyList<String>(),
                resolveLinkedSegmentsForField(proposal.fields.first { it.key == "end" }, proposal.proposalId, segments)
                    .map { it.snippet }
            )
        }

        // 2. 真实链路：9 ： 30 / 9:30（start=09:30）vs end=19:30，覆盖不改 start 与改 start=10:00 两种情况
        listOf(
            "学术报告会 2026-12-04 9 ： 30 开始。" to "9 ： 30",
            "学术报告会 2026-12-04 9:30 开始。" to "9:30"
        ).forEachIndexed { idx, (notice, expectedSnippet) ->
            val (proposal, segments) = buildEditedEventProposal(
                id = "p-930-vs-1930-$idx",
                notice = notice,
                edits = mapOf("end" to "2026-12-04 19:30")
            )
            assertEquals("2026-12-04 09:30", proposal.fields.first { it.key == "start" }.after)
            assertEquals("2026-12-04 19:30", proposal.fields.first { it.key == "end" }.after)
            assertEquals(
                listOf("2026-12-04", expectedSnippet),
                resolveLinkedSegmentsForField(proposal.fields.first { it.key == "start" }, proposal.proposalId, segments)
                    .map { it.snippet }
            )
            assertEquals(
                emptyList<String>(),
                resolveLinkedSegmentsForField(proposal.fields.first { it.key == "end" }, proposal.proposalId, segments)
                    .map { it.snippet }
            )

            val (editedStartProposal, editedStartSegments) = buildEditedEventProposal(
                id = "p-930-start-edited-vs-1930-$idx",
                notice = notice,
                edits = mapOf("start" to "2026-12-04 10:00", "end" to "2026-12-04 19:30")
            )
            assertEquals(
                listOf("2026-12-04", expectedSnippet),
                resolveLinkedSegmentsForField(
                    editedStartProposal.fields.first { it.key == "start" },
                    editedStartProposal.proposalId,
                    editedStartSegments
                ).map { it.snippet }
            )
            assertEquals(
                emptyList<String>(),
                resolveLinkedSegmentsForField(
                    editedStartProposal.fields.first { it.key == "end" },
                    editedStartProposal.proposalId,
                    editedStartSegments
                ).map { it.snippet }
            )
        }

        // 3. 真实链路：2:00 / 下午2:00 vs end=22:00，确认 start 不丢链、end 不误引开始时刻
        listOf(
            Triple("学术报告会 2026-12-04 2:00 开始。", "2026-12-04 02:00", "2026-12-04 03:00"),
            Triple("学术报告会 2026-12-04 下午2:00 开始。", "2026-12-04 14:00", "2026-12-04 15:00")
        ).forEachIndexed { idx, (notice, expectedStart, editedStart) ->
            val (proposal, segments) = buildEditedEventProposal(
                id = "p-200-vs-2200-$idx",
                notice = notice,
                edits = mapOf("end" to "2026-12-04 22:00")
            )
            assertEquals(expectedStart, proposal.fields.first { it.key == "start" }.after)
            assertEquals("2026-12-04 22:00", proposal.fields.first { it.key == "end" }.after)
            assertEquals(
                listOf("2026-12-04", "2:00"),
                resolveLinkedSegmentsForField(proposal.fields.first { it.key == "start" }, proposal.proposalId, segments)
                    .map { it.snippet }
            )
            assertEquals(
                emptyList<String>(),
                resolveLinkedSegmentsForField(proposal.fields.first { it.key == "end" }, proposal.proposalId, segments)
                    .map { it.snippet }
            )

            val (editedStartProposal, editedStartSegments) = buildEditedEventProposal(
                id = "p-200-edited-vs-2200-$idx",
                notice = notice,
                edits = mapOf("start" to editedStart, "end" to "2026-12-04 22:00")
            )
            assertEquals(
                listOf("2026-12-04", "2:00"),
                resolveLinkedSegmentsForField(
                    editedStartProposal.fields.first { it.key == "start" },
                    editedStartProposal.proposalId,
                    editedStartSegments
                ).map { it.snippet }
            )
            assertEquals(
                emptyList<String>(),
                resolveLinkedSegmentsForField(
                    editedStartProposal.fields.first { it.key == "end" },
                    editedStartProposal.proposalId,
                    editedStartSegments
                ).map { it.snippet }
            )
        }

        // 4. 12/24 小时制双时刻上下文对照，以及节次/日期数字边界（防 1 误命中 21 / 12-1 误命中 12-10 / 1月2日 误命中 11-02）
        fun spanIn(text: String, token: String): TextSpan {
            val start = text.indexOf(token)
            assertTrue("测试原文缺少片段: $token", start >= 0)
            return TextSpan(start, start + token.length)
        }
        val dualPmText = "学术报告会 2026-12-04 下午1：00 至 下午5：00 举行。"
        val dualPmProposal = InboxProposalUiModel(
            proposalId = "p-dual-pm-context",
            kindLabel = "新建日程",
            title = "学术报告会",
            statusName = "PENDING",
            fields = listOf(
                ApplyPreviewField("start", "开始", null, "2026-12-04 13:00", Confidence.HIGH, editable = true),
                ApplyPreviewField("end", "结束", null, "2026-12-04 17:00", Confidence.HIGH, editable = true)
            ),
            warnings = emptyList(),
            blockingIssues = emptyList(),
            duplicateNotice = false,
            editValues = emptyMap(),
            sourceSpans = listOf(spanIn(dualPmText, "1：00"), spanIn(dualPmText, "5：00"))
        )
        val dualPmSegments = buildInboxHighlightSegments(dualPmText, listOf(dualPmProposal))
        assertEquals(
            listOf("1：00"),
            resolveLinkedSegmentsForField(dualPmProposal.fields[0], dualPmProposal.proposalId, dualPmSegments).map { it.snippet }
        )
        assertEquals(
            listOf("5：00"),
            resolveLinkedSegmentsForField(dualPmProposal.fields[1], dualPmProposal.proposalId, dualPmSegments).map { it.snippet }
        )

        val periodBoundaryText = "调课至1节上课"
        val periodBoundaryProposal = InboxProposalUiModel(
            proposalId = "p-period-boundary",
            kindLabel = "单次调课",
            title = "节次边界测试",
            statusName = "PENDING",
            fields = listOf(
                ApplyPreviewField("period_old", "原节次", null, "第21节", Confidence.HIGH),
                ApplyPreviewField("period_new", "目标节次", null, "第1节", Confidence.HIGH)
            ),
            warnings = emptyList(),
            blockingIssues = emptyList(),
            duplicateNotice = false,
            editValues = emptyMap(),
            sourceSpans = listOf(spanIn(periodBoundaryText, "1节"))
        )
        val periodBoundarySegments = buildInboxHighlightSegments(periodBoundaryText, listOf(periodBoundaryProposal))
        assertEquals("period_new", periodBoundarySegments.single().matchedFieldKey)

        val dateBoundaryText = "原定2026-12-1与1月2日安排"
        val dateBoundaryProposal = InboxProposalUiModel(
            proposalId = "p-date-boundary",
            kindLabel = "更新已有事项",
            title = "日期边界测试",
            statusName = "PENDING",
            fields = listOf(
                ApplyPreviewField("/start", "时间", "2026-11-02 09:00", "2026-12-10 15:00", Confidence.HIGH),
                ApplyPreviewField("/end", "结束时间", "2026-01-02 10:00", "2026-12-01 16:00", Confidence.HIGH)
            ),
            warnings = emptyList(),
            blockingIssues = emptyList(),
            duplicateNotice = false,
            editValues = emptyMap(),
            sourceSpans = listOf(spanIn(dateBoundaryText, "2026-12-1"), spanIn(dateBoundaryText, "1月2日"))
        )
        val dateBoundarySegments = buildInboxHighlightSegments(dateBoundaryText, listOf(dateBoundaryProposal))
        assertEquals(listOf("/end", "/end"), dateBoundarySegments.map { it.matchedFieldKey })

        // 5. UI 端回归：打开「下午1：00」+ 手动补充 end=21:00 的 start 与 end 弹窗，确认 start 展示 1：00、end 绝不展示 1：00
        val pmTimeSeg = afternoonOneSegments.first { it.snippet == "1：00" }
        val uiState = InboxUiState(
            loading = false,
            status = InboxScreenStatus.CONTENT,
            detail = InboxDetailUiModel(
                itemId = "item-pm-1-vs-21-ui",
                extractedText = afternoonOneNotice,
                originals = emptyList(),
                referenceDateIso = "2026-11-25",
                referenceDateEdit = "2026-11-25",
                parseIssueKinds = emptyList(),
                proposals = listOf(afternoonOneProposal)
            )
        )
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                InboxScreen(state = uiState, onAction = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inbox_field_span_link_${afternoonOneProposal.proposalId}_start_${pmTimeSeg.number}")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("inbox_field_span_link_${afternoonOneProposal.proposalId}_end_${pmTimeSeg.number}")
            .assertDoesNotExist()

        composeRule.onNodeWithTag("inbox_field_sheet_btn_${afternoonOneProposal.proposalId}_start")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inbox_field_editor_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("inbox_field_editor_source_item_${pmTimeSeg.number}")
            .assertIsDisplayed()
            .assert(hasText("1：00", substring = true))
        composeRule.onNodeWithTag("inbox_field_editor_cancel_btn").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("inbox_field_sheet_btn_${afternoonOneProposal.proposalId}_end")
            .performScrollTo()
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("inbox_field_editor_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("inbox_field_editor_source_item_${pmTimeSeg.number}")
            .assertDoesNotExist()
    }
}
