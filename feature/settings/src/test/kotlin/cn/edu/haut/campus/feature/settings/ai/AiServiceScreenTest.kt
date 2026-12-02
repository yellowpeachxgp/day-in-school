package cn.edu.haut.campus.feature.settings.ai

import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import cn.edu.haut.campus.core.ai.AiSendPreview
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.settings.ai.preview.AiServicePreviewFixtures
import cn.edu.haut.campus.feature.settings.ai.state.AiServiceUiAction
import cn.edu.haut.campus.feature.settings.ai.ui.AiServiceScreenContent
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiServiceScreenTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun editorRequiresKeyAndPassesItOnlyAsTransientChars() {
        val actions = RecordingActions()
        composeRule.setContent {
            AiServiceScreenContent(state = AiServicePreviewFixtures.editor, onBack = {}, actions = actions)
        }

        composeRule.onNodeWithTag("ai-save-config").assertIsNotEnabled()
        composeRule.onNodeWithTag("ai-input-key").performTextInput("ui-test-key")
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai-save-config").assertIsEnabled().performClick()

        assertEquals(listOf("save:ui-test-key"), actions.events)
    }

    @Test
    fun keyInputNeverEchoesPlaintextIntoSemanticsTree() {
        composeRule.setContent {
            AiServiceScreenContent(state = AiServicePreviewFixtures.editor, onBack = {}, actions = RecordingActions())
        }
        composeRule.onNodeWithTag("ai-input-key").performTextInput("echo-canary-key")
        composeRule.waitForIdle()

        // 明文 Key 不得出现在语义树任何节点（不回显）；只有等长占位符。
        assertTrue(composeRule.onAllNodesWithText("echo-canary-key").fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("echo", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun connectivitySendIsUnreachableBeforePreviewAndConfirmedFromPreview() {
        val actions = RecordingActions()
        val state = androidx.compose.runtime.mutableStateOf(AiServicePreviewFixtures.content)
        composeRule.setContent {
            AiServiceScreenContent(state = state.value, onBack = {}, actions = actions)
        }

        composeRule.onNodeWithTag("ai-connectivity-start").performScrollTo().performClick()
        assertEquals(listOf("start-test"), actions.events)
        assertTrue(composeRule.onAllNodesWithText("发送前预览").fetchSemanticsNodes().isEmpty())

        state.value = AiServicePreviewFixtures.previewReady
        composeRule.waitForIdle()
        composeRule.onNodeWithText("发送前预览").assertIsDisplayed()
        composeRule.onNodeWithTag("ai-preview-send").performClick()

        assertEquals(listOf("start-test", "confirm-send"), actions.events)
    }

    @Test
    fun previewShowsFullOutboundMessagesAndRedactionCountsWithoutOriginalPii() {
        composeRule.setContent {
            AiServiceScreenContent(state = AiServicePreviewFixtures.previewReady, onBack = {}, actions = RecordingActions())
        }

        composeRule.onNodeWithText("· 手机号 × 1").assertIsDisplayed()
        composeRule.onNodeWithText("连通性测试：请只回复 ok。[已脱敏:手机号]").assertIsDisplayed()
        composeRule.onNodeWithText("目标：provider.example · 模型：chat-vision-test").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("13812345678").fetchSemanticsNodes().isEmpty())
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = RobolectricDeviceQualifiers.Pixel5)
    fun aiServiceContentBaseline() {
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, fontScale = 1f, reduceMotion = true) {
                AiServiceScreenContent(state = AiServicePreviewFixtures.content, onBack = {}, actions = RecordingActions())
            }
        }
        composeRule.onNodeWithText("AI 服务").assertIsDisplayed()
        composeRule.onRoot().captureRoboImage()
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    @Config(qualifiers = RobolectricDeviceQualifiers.Pixel5)
    fun aiSendPreviewBaseline() {
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, fontScale = 1f, reduceMotion = true) {
                AiServiceScreenContent(state = AiServicePreviewFixtures.previewReady, onBack = {}, actions = RecordingActions())
            }
        }
        composeRule.onNodeWithText("发送前预览").assertIsDisplayed()
        composeRule.onNode(isDialog()).captureRoboImage()
    }

    @Test
    fun usageAndErrorRenderAsNonSecretMetadata() {
        val state = androidx.compose.runtime.mutableStateOf(AiServicePreviewFixtures.connectivitySuccess)
        composeRule.setContent {
            AiServiceScreenContent(state = state.value, onBack = {}, actions = RecordingActions())
        }
        composeRule.onNodeWithTag("ai-connectivity-result").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("ai-connectivity-usage").performScrollTo().assertIsDisplayed()

        state.value = AiServicePreviewFixtures.connectivityFailed
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("ai-connectivity-error").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun previewFixturesCoverElevenRequiredStates() {
        assertEquals(
            setOf(
                "loading", "empty", "content", "partial", "stale", "error_retryable", "error_terminal",
                "needs_permission", "needs_login", "offline", "unsupported"
            ),
            AiServicePreviewFixtures.matrixStates.keys
        )
    }

    @Test
    fun matrixFixturesNeverExposeKeyLikeStrings() {
        val rendered = AiServicePreviewFixtures.matrixStates.values.joinToString("|") { it.toString() } +
            AiServicePreviewFixtures.interactionStates.values.joinToString("|") { it.toString() }
        assertTrue(Regex("sk-[A-Za-z0-9]").containsMatchIn(rendered).not())
        assertTrue(rendered.contains("consent-").not())
    }

    private class RecordingActions : AiServiceUiAction {
        val events = mutableListOf<String>()
        override fun openEditor() { events += "open-editor" }
        override fun closeEditor() { events += "close-editor" }
        override fun saveConfiguration(baseUrl: String, model: String, supportsVision: Boolean, key: CharArray) {
            events += "save:" + String(key)
        }
        override fun setEnabled(enabled: Boolean) { events += "enabled:" + enabled }
        override fun openClearConfirmation() { events += "open-clear" }
        override fun closeClearConfirmation() { events += "close-clear" }
        override fun clearConfiguration() { events += "clear" }
        override fun startConnectivityTest() { events += "start-test" }
        override fun cancelConnectivityTest() { events += "cancel-test" }
        override fun confirmConnectivitySend(preview: AiSendPreview) { events += "confirm-send" }
    }
}
