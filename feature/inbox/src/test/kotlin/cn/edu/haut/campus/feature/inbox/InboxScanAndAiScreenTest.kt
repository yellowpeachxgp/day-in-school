package cn.edu.haut.campus.feature.inbox

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.inbox.preview.InboxPreviewFixtures
import cn.edu.haut.campus.feature.inbox.state.InboxUiAction
import cn.edu.haut.campus.feature.inbox.ui.InboxScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class InboxScanAndAiScreenTest {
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
}
