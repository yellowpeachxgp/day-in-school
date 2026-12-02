package cn.edu.haut.campus.feature.settings.ai

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import cn.edu.haut.campus.core.ai.AiSendPreview
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.theme.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.settings.ai.preview.AiServicePreviewFixtures
import cn.edu.haut.campus.feature.settings.ai.state.AiServiceUiAction
import cn.edu.haut.campus.feature.settings.ai.state.AiServiceUiState
import cn.edu.haut.campus.feature.settings.ai.ui.AiConfigurationDialogCard
import cn.edu.haut.campus.feature.settings.ai.ui.AiServiceScreenContent
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N-07 AI 服务配置页与发送预览页三套主题/字号 Roborazzi 截图测试：
 * 覆盖 AI 默认关闭、已配加密 Key、非法 HTTP 拦截与完整外发预览 × 浅色 / 深色 / 200% 字号，
 * 以及 Liquid Glass 离线横幅叠层。
 *
 * 所有黄金基线仅在 `<devbox>` Linux 通过 `tools/roborazzi/devbox-record` 录制。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class AiServiceThemeScaleRoborazziTest {

    @get:Rule
    val composeRule = createComposeRule()

    // --- 1. AI 默认关闭（未配置 Empty & 已配但开关默认关闭） ---

    @Test
    fun aiDefaultDisabled_light() = captureScreen(
        state = AiServicePreviewFixtures.empty,
        darkTheme = false,
        fontScale = 1f
    ) {
        composeRule.onNodeWithTag("campus_state_empty").assertIsDisplayed()
    }

    @Test
    fun aiDefaultDisabled_dark() = captureScreen(
        state = AiServicePreviewFixtures.configuredDisabled,
        darkTheme = true,
        fontScale = 1f
    ) {
        composeRule.onNodeWithTag("ai-enabled-switch").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun aiDefaultDisabled_font200() = captureScreen(
        state = AiServicePreviewFixtures.configuredDisabled,
        darkTheme = false,
        fontScale = 2f
    ) {
        composeRule.onNodeWithTag("ai-enabled-switch").assertIsDisplayed()
    }

    // --- 2. 已配加密 Key（深色 / 200% 字号；浅色见 AiServiceScreenTest.aiServiceContentBaseline） ---

    @Test
    fun aiConfiguredKey_dark() = captureScreen(
        state = AiServicePreviewFixtures.content,
        darkTheme = true,
        fontScale = 1f
    ) {
        composeRule.onNodeWithText("AI 服务").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun aiConfiguredKey_font200() = captureScreen(
        state = AiServicePreviewFixtures.content,
        darkTheme = false,
        fontScale = 2f
    ) {
        composeRule.onNodeWithText("AI 服务").assertIsDisplayed()
    }

    @Test
    fun aiOfflineBannerLiquidGlass_dark() = captureScreen(
        state = AiServicePreviewFixtures.offline,
        darkTheme = true,
        fontScale = 1f,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    ) {
        composeRule.onNodeWithTag("campus_state_offline").assertIsDisplayed()
    }

    // --- 3. 非法 HTTP 拦截弹窗（浅 / 深 / 200%） ---

    @Test
    fun aiHttpBlockedEditor_light() = captureEditorCard(
        state = AiServicePreviewFixtures.editorHttpBlocked,
        darkTheme = false,
        fontScale = 1f
    ) {
        composeRule.onNodeWithTag("ai-https-error").assertIsDisplayed()
    }

    @Test
    fun aiHttpBlockedEditor_dark() = captureEditorCard(
        state = AiServicePreviewFixtures.editorHttpBlocked,
        darkTheme = true,
        fontScale = 1f
    ) {
        composeRule.onNodeWithTag("ai-https-error").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun aiHttpBlockedEditor_font200() = captureEditorCard(
        state = AiServicePreviewFixtures.editorHttpBlocked,
        darkTheme = false,
        fontScale = 2f
    ) {
        composeRule.onNodeWithTag("ai-https-error").assertIsDisplayed()
    }

    // --- 4. 完整外发预览弹窗（多脱敏、多消息 × 浅 / 深 / 200%） ---

    @Test
    fun aiFullSendPreview_light() = captureDialog(
        state = AiServicePreviewFixtures.fullPreviewReady,
        darkTheme = false,
        fontScale = 1f
    ) {
        composeRule.onNodeWithText("发送前预览").assertIsDisplayed()
    }

    @Test
    fun aiFullSendPreview_dark() = captureDialog(
        state = AiServicePreviewFixtures.fullPreviewReady,
        darkTheme = true,
        fontScale = 1f
    ) {
        composeRule.onNodeWithText("发送前预览").assertIsDisplayed()
    }

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun aiFullSendPreview_font200() = captureDialog(
        state = AiServicePreviewFixtures.fullPreviewReady,
        darkTheme = false,
        fontScale = 2f
    ) {
        composeRule.onNodeWithText("发送前预览").assertIsDisplayed()
    }

    private fun captureScreen(
        state: AiServiceUiState,
        darkTheme: Boolean,
        fontScale: Float,
        uiDesignStyleKey: String = UiDesignStyle.FLUTTER_M3.key,
        themePaletteKey: String = PresetThemePalette.HAUT_BLUE.key,
        verify: () -> Unit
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
                AiServiceScreenContent(
                    state = state,
                    onBack = {},
                    actions = NoOpAiActions
                )
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(160L)
        composeRule.mainClock.advanceTimeByFrame()
        verify()
        composeRule.onRoot().captureRoboImage()
    }

    private fun captureEditorCard(
        state: AiServiceUiState,
        darkTheme: Boolean,
        fontScale: Float,
        verify: () -> Unit
    ) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CampusPreviewHarness(
                darkTheme = darkTheme,
                fontScale = fontScale,
                reduceMotion = true
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(SpacingTokens.Xl),
                    contentAlignment = Alignment.Center
                ) {
                    AiConfigurationDialogCard(
                        state = state,
                        actions = NoOpAiActions
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(160L)
        composeRule.mainClock.advanceTimeByFrame()
        verify()
        composeRule.onRoot().captureRoboImage()
    }

    private fun captureDialog(
        state: AiServiceUiState,
        darkTheme: Boolean,
        fontScale: Float,
        verify: () -> Unit
    ) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CampusPreviewHarness(
                darkTheme = darkTheme,
                fontScale = fontScale,
                reduceMotion = true
            ) {
                AiServiceScreenContent(
                    state = state,
                    onBack = {},
                    actions = NoOpAiActions
                )
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.mainClock.advanceTimeBy(160L)
        composeRule.mainClock.advanceTimeByFrame()
        verify()
        composeRule.onNode(isDialog()).captureRoboImage()
    }

    private object NoOpAiActions : AiServiceUiAction {
        override fun openEditor() = Unit
        override fun closeEditor() = Unit
        override fun saveConfiguration(baseUrl: String, model: String, supportsVision: Boolean, key: CharArray) {
            key.fill('\u0000')
        }
        override fun setEnabled(enabled: Boolean) = Unit
        override fun openClearConfirmation() = Unit
        override fun closeClearConfirmation() = Unit
        override fun clearConfiguration() = Unit
        override fun startConnectivityTest() = Unit
        override fun cancelConnectivityTest() = Unit
        override fun confirmConnectivitySend(preview: AiSendPreview) = Unit
    }

    private companion object {
        const val FONT_200_QUALIFIERS = "w393dp-h1600dp-440dpi"
    }
}
