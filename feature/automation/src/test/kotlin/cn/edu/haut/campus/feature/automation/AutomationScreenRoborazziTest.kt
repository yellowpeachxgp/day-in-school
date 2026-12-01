package cn.edu.haut.campus.feature.automation

import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.automation.preview.AutomationPreviewFixtures
import cn.edu.haut.campus.feature.automation.state.AutomationUiState
import cn.edu.haut.campus.feature.automation.ui.AutomationScreen
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 阶段 N 卡 N-05 自动化模块 Roborazzi 截图测试矩阵（18 张基线）：
 * 完整覆盖 11 态状态矩阵、规则列表、4 模板画廊、可视化规则编辑器、
 * UCR-001 结构化试运行结果面板与运行记录时间线，涵盖浅色 / 深色 / 200% 字号。
 *
 * 所有黄金基线只在 `<devbox>` Linux 经 `tools/roborazzi/devbox-record` 录制。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class AutomationScreenRoborazziTest {

    @get:Rule
    val composeRule = createComposeRule()

    // --- 1. 规则列表主场景（浅色 / 深色 / 200% 字号） ---

    @Test
    @Config(sdk = [36], qualifiers = TALL_STANDARD_QUALIFIERS)
    fun content_light() = captureState(
        state = AutomationPreviewFixtures.richContentState,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = TALL_STANDARD_QUALIFIERS)
    fun content_dark() = captureState(
        state = AutomationPreviewFixtures.richContentState,
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun content_font200() = captureState(
        state = AutomationPreviewFixtures.richContentState,
        darkTheme = false,
        fontScale = 2f
    )

    // --- 2. 其余 10 态完整矩阵（含空态+模板库与深浅混合） ---

    @Test
    fun loading_light() = captureState(
        state = AutomationPreviewFixtures.loadingState,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = TALL_STANDARD_QUALIFIERS)
    fun empty_templateGallery_light() = captureState(
        state = AutomationPreviewFixtures.emptyState,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = TALL_STANDARD_QUALIFIERS)
    fun partial_light() = captureState(
        state = AutomationPreviewFixtures.partialState,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = TALL_STANDARD_QUALIFIERS)
    fun stale_dark() = captureState(
        state = AutomationPreviewFixtures.staleState,
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = TALL_STANDARD_QUALIFIERS)
    fun offline_light() = captureState(
        state = AutomationPreviewFixtures.offlineState,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    fun errorRetryable_light() = captureState(
        state = AutomationPreviewFixtures.retryableErrorState,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    fun errorNonRetryable_dark() = captureState(
        state = AutomationPreviewFixtures.nonRetryableErrorState,
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    fun needsPermission_light() = captureState(
        state = AutomationPreviewFixtures.needsPermissionState,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    fun needsLogin_light() = captureState(
        state = AutomationPreviewFixtures.needsLoginState,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    fun unsupported_dark() = captureState(
        state = AutomationPreviewFixtures.unsupportedState,
        darkTheme = true,
        fontScale = 1f
    )

    // --- 3. 可视化规则编辑器（浅色 / 200% 字号） ---

    @Test
    @Config(sdk = [36], qualifiers = TALL_EDITOR_QUALIFIERS)
    fun editor_light() = captureState(
        state = AutomationPreviewFixtures.editorState,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun editor_font200() = captureState(
        state = AutomationPreviewFixtures.editorState,
        darkTheme = false,
        fontScale = 2f
    )

    // --- 4. UCR-001 试运行结构化结果面板（Dialog 窗口：命中浅色 / 未知陈旧深色） ---

    @Test
    @Config(sdk = [36], qualifiers = TALL_STANDARD_QUALIFIERS)
    fun dryRunHit_light() = captureDialogState(
        state = AutomationPreviewFixtures.dryRunResultState,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = TALL_STANDARD_QUALIFIERS)
    fun dryRunUncertain_dark() = captureDialogState(
        state = AutomationPreviewFixtures.dryRunUncertainState,
        darkTheme = true,
        fontScale = 1f
    )

    // --- 5. 运行记录时间线（浅色） ---

    @Test
    @Config(sdk = [36], qualifiers = TALL_EDITOR_QUALIFIERS)
    fun runHistory_light() = captureState(
        state = AutomationPreviewFixtures.richRunsState,
        darkTheme = false,
        fontScale = 1f
    )

    private fun captureState(
        state: AutomationUiState,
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
                AutomationScreen(state = state, onAction = {})
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onRoot().captureRoboImage()
    }

    private fun captureDialogState(
        state: AutomationUiState,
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
                AutomationScreen(state = state, onAction = {})
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onNode(isDialog()).captureRoboImage()
    }

    private companion object {
        const val TALL_STANDARD_QUALIFIERS = "w393dp-h1150dp-440dpi"
        const val TALL_EDITOR_QUALIFIERS = "w393dp-h1400dp-440dpi"
        const val FONT_200_QUALIFIERS = "w393dp-h1600dp-440dpi"
    }
}
