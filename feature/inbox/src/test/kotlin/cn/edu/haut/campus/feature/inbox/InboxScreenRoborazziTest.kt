package cn.edu.haut.campus.feature.inbox

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.inbox.preview.InboxPreviewFixtures
import cn.edu.haut.campus.feature.inbox.state.InboxUiState
import cn.edu.haut.campus.feature.inbox.ui.InboxFieldEditorPreviewCard
import cn.edu.haut.campus.feature.inbox.ui.InboxFieldEditorTarget
import cn.edu.haut.campus.feature.inbox.ui.InboxScreen
import cn.edu.haut.campus.feature.inbox.ui.buildInboxHighlightSegments
import cn.edu.haut.campus.feature.inbox.ui.resolveLinkedSegmentsForField
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N-06 收件箱 Roborazzi 截图测试矩阵（18 张）：
 * 1. 完整承接原 `:app` `InboxScreenScreenshotTest` 3 态（`editedReschedule`、`missingOriginalDate`、`existingEventUpdate`）；
 * 2. 覆盖 UCR-002 原文与抽取对照高亮、逐字段修正（含专注修正弹窗）、补充日期引导（防误落盘）；
 * 3. 覆盖列表内容态、部分结果态、加载态、空态、错误态，并全面覆盖 浅色 / 深色 / `fontScale = 2.0f`。
 *
 * 所有基线 PNG 仅在 `<devbox>` Linux 环境经 `tools/roborazzi/devbox-record` 录制。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class InboxScreenRoborazziTest {

    @get:Rule
    val composeRule = createComposeRule()

    // --- 1. 承接原 :app 三态（名称保持完全一致便于追溯） ---

    @Test
    @Config(sdk = [36], qualifiers = DETAIL_QUALIFIERS)
    fun editedReschedule() = captureScreen(
        state = InboxPreviewFixtures.editedRescheduleState,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = DETAIL_QUALIFIERS)
    fun missingOriginalDate() = captureScreen(
        state = InboxPreviewFixtures.missingDateState,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = DETAIL_QUALIFIERS)
    fun existingEventUpdate() = captureScreen(
        state = InboxPreviewFixtures.revisedEventState,
        darkTheme = false,
        fontScale = 1f
    )

    // --- 2. UCR-002 原文与抽取对照高亮 × 浅 / 深 / 200% ---

    @Test
    @Config(sdk = [36], qualifiers = DETAIL_QUALIFIERS)
    fun sourceSpanHighlight_light() = captureScreen(
        state = InboxPreviewFixtures.sourceSpanHighlightDetailState,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = DETAIL_QUALIFIERS)
    fun sourceSpanHighlight_dark() = captureScreen(
        state = InboxPreviewFixtures.sourceSpanHighlightDetailState,
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun sourceSpanHighlight_font200() = captureScreen(
        state = InboxPreviewFixtures.sourceSpanHighlightDetailState,
        darkTheme = false,
        fontScale = 2f
    )

    // --- 3. 逐字段修正（含对照编辑弹窗）× 浅 / 深 ---

    @Test
    @Config(sdk = [36], qualifiers = DETAIL_QUALIFIERS)
    fun fieldEditor_light() = captureFieldEditor(
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = DETAIL_QUALIFIERS)
    fun fieldEditor_dark() = captureFieldEditor(
        darkTheme = true,
        fontScale = 1f
    )

    // --- 4. 补充日期引导防误落盘 × 深 / 200% ---

    @Test
    @Config(sdk = [36], qualifiers = DETAIL_QUALIFIERS)
    fun missingOriginalDate_dark() = captureScreen(
        state = InboxPreviewFixtures.missingDateWithPendingProposalBlockedState,
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun missingOriginalDate_font200() = captureScreen(
        state = InboxPreviewFixtures.missingDateState,
        darkTheme = false,
        fontScale = 2f
    )

    // --- 5. 列表内容态与状态矩阵（Loading / Empty / Error / Partial）× 浅 / 深 / 200% ---

    @Test
    fun listContent_light() = captureScreen(
        state = InboxPreviewFixtures.multiTabContentState,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    fun listContent_dark() = captureScreen(
        state = InboxPreviewFixtures.multiTabContentState,
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun listContent_font200() = captureScreen(
        state = InboxPreviewFixtures.multiTabContentState,
        darkTheme = false,
        fontScale = 2f
    )

    @Test
    fun listLoading_light() = captureScreen(
        state = InboxPreviewFixtures.loadingState,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    fun listEmpty_light() = captureScreen(
        state = InboxPreviewFixtures.emptyState,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    fun listEmpty_dark() = captureScreen(
        state = InboxPreviewFixtures.emptyState,
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    fun listErrorRetryable_light() = captureScreen(
        state = InboxPreviewFixtures.retryableErrorState,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun listErrorRetryable_font200() = captureScreen(
        state = InboxPreviewFixtures.retryableErrorState,
        darkTheme = false,
        fontScale = 2f
    )

    private fun captureScreen(
        state: InboxUiState,
        darkTheme: Boolean,
        fontScale: Float
    ) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CampusPreviewHarness(
                darkTheme = darkTheme,
                fontScale = fontScale,
                reduceMotion = true
            ) {
                InboxScreen(state = state, onAction = {})
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onRoot().captureRoboImage()
    }

    private fun captureFieldEditor(
        darkTheme: Boolean,
        fontScale: Float
    ) {
        val state = InboxPreviewFixtures.fieldEditingDetailState
        val detail = checkNotNull(state.detail)
        val proposal = detail.proposals.first()
        val roomField = proposal.fields.first { it.key == "room" }
        val segments = buildInboxHighlightSegments(detail.extractedText, detail.proposals)
        val target = InboxFieldEditorTarget(
            proposalId = proposal.proposalId,
            field = roomField,
            initialEditValue = proposal.editValues[roomField.key].orEmpty(),
            relatedSegments = resolveLinkedSegmentsForField(
                field = roomField,
                proposalId = proposal.proposalId,
                proposalSegments = segments
            ),
            fallbackSourceExcerpt = detail.extractedText
        )
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CampusPreviewHarness(
                darkTheme = darkTheme,
                fontScale = fontScale,
                reduceMotion = true
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    InboxScreen(state = state, onAction = {})
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MaterialTheme.colorScheme.scrim.copy(alpha = AlphaTokens.ContainerSoft))
                            .padding(SpacingTokens.PageHorizontal),
                        contentAlignment = Alignment.Center
                    ) {
                        InboxFieldEditorPreviewCard(
                            target = target,
                            onApply = {},
                            onDismiss = {}
                        )
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onRoot().captureRoboImage()
    }

    private companion object {
        const val DETAIL_QUALIFIERS = "w393dp-h1150dp-440dpi"
        const val FONT_200_QUALIFIERS = "w393dp-h1750dp-440dpi"
    }
}
