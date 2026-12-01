package cn.edu.haut.campus.feature.opportunities

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.theme.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
import cn.edu.haut.campus.feature.opportunities.preview.OpportunitiesPreviewFixtures
import cn.edu.haut.campus.feature.opportunities.state.OpportunitiesUiState
import cn.edu.haut.campus.feature.opportunities.ui.OpportunitiesScreen
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private const val OPPORTUNITIES_STANDARD_QUALIFIERS = "w393dp-h1060dp-440dpi"
private const val OPPORTUNITIES_FONT_200_QUALIFIERS = "w393dp-h1600dp-440dpi"

/**
 * 阶段 N（N-10）机会中心完整 Roborazzi 截图基线（从 0 补齐至浅/深/200% + 10 态完整矩阵 + Liquid Glass）。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = OPPORTUNITIES_STANDARD_QUALIFIERS)
class OpportunitiesScreenRoborazziTest {

    @get:Rule
    val composeRule = createComposeRule()

    // --- 1. 核心业务场景 × 浅 / 深 / 200% / Liquid Glass ---

    @Test
    fun opportunities_computedEligibility_light() = capture(
        state = OpportunitiesPreviewFixtures.computedButStillNeedsVerification()
    )

    @Test
    fun opportunities_computedEligibility_dark() = capture(
        state = OpportunitiesPreviewFixtures.computedButStillNeedsVerification(),
        darkTheme = true
    )

    @Test
    @Config(sdk = [36], qualifiers = OPPORTUNITIES_FONT_200_QUALIFIERS)
    fun opportunities_computedEligibility_font200() = capture(
        state = OpportunitiesPreviewFixtures.computedButStillNeedsVerification(),
        fontScale = 2f
    )

    @Test
    fun opportunities_trackedExpiredMaterial_light() = capture(
        state = OpportunitiesPreviewFixtures.trackedProgressExpiredMaterial()
    )

    @Test
    @Config(sdk = [36], qualifiers = OPPORTUNITIES_FONT_200_QUALIFIERS)
    fun opportunities_trackedExpiredMaterial_font200() = capture(
        state = OpportunitiesPreviewFixtures.trackedProgressExpiredMaterial(),
        fontScale = 2f
    )

    @Test
    fun opportunities_manualOverride_dark() = capture(
        state = OpportunitiesPreviewFixtures.manualOverride(),
        darkTheme = true
    )

    @Test
    fun opportunities_liquidGlass_dark() = capture(
        state = OpportunitiesPreviewFixtures.computedButStillNeedsVerification(),
        darkTheme = true,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    )

    // --- 2. 10 态矩阵完整截图基线（通过纯 UI stateOverride + stageNViewStates） ---

    @Test
    fun opportunities_loading_light() = capture(
        state = OpportunitiesPreviewFixtures.computedButStillNeedsVerification(),
        stateOverride = OpportunitiesPreviewFixtures.stageNViewStates.getValue("loading")
    )

    @Test
    fun opportunities_empty_light() = capture(
        state = OpportunitiesPreviewFixtures.computedButStillNeedsVerification(),
        stateOverride = OpportunitiesPreviewFixtures.stageNViewStates.getValue("empty")
    )

    @Test
    fun opportunities_empty_dark() = capture(
        state = OpportunitiesPreviewFixtures.computedButStillNeedsVerification(),
        stateOverride = OpportunitiesPreviewFixtures.stageNViewStates.getValue("empty"),
        darkTheme = true
    )

    @Test
    fun opportunities_partial_light() = capture(
        state = OpportunitiesPreviewFixtures.computedButStillNeedsVerification(),
        stateOverride = OpportunitiesPreviewFixtures.stageNViewStates.getValue("partial")
    )

    @Test
    fun opportunities_stale_light() = capture(
        state = OpportunitiesPreviewFixtures.reviewDue()
    )

    @Test
    fun opportunities_errorRetryable_light() = capture(
        state = OpportunitiesPreviewFixtures.computedButStillNeedsVerification(),
        stateOverride = OpportunitiesPreviewFixtures.stageNViewStates.getValue("error_retryable")
    )

    @Test
    fun opportunities_errorTerminal_dark() = capture(
        state = OpportunitiesPreviewFixtures.computedButStillNeedsVerification(),
        stateOverride = OpportunitiesPreviewFixtures.stageNViewStates.getValue("error_terminal"),
        darkTheme = true
    )

    @Test
    fun opportunities_needsPermission_light() = capture(
        state = OpportunitiesPreviewFixtures.computedButStillNeedsVerification(),
        stateOverride = OpportunitiesPreviewFixtures.stageNViewStates.getValue("needs_permission")
    )

    @Test
    fun opportunities_needsLogin_light() = capture(
        state = OpportunitiesPreviewFixtures.computedButStillNeedsVerification(),
        stateOverride = OpportunitiesPreviewFixtures.stageNViewStates.getValue("needs_login")
    )

    @Test
    fun opportunities_offline_light() = capture(
        state = OpportunitiesPreviewFixtures.computedButStillNeedsVerification(),
        stateOverride = OpportunitiesPreviewFixtures.stageNViewStates.getValue("offline")
    )

    @Test
    fun opportunities_unsupported_light() = capture(
        state = OpportunitiesPreviewFixtures.computedButStillNeedsVerification(),
        stateOverride = OpportunitiesPreviewFixtures.stageNViewStates.getValue("unsupported")
    )

    @Test
    @Config(sdk = [36], qualifiers = OPPORTUNITIES_FONT_200_QUALIFIERS)
    fun opportunities_unsupported_font200() = capture(
        state = OpportunitiesPreviewFixtures.computedButStillNeedsVerification(),
        stateOverride = OpportunitiesPreviewFixtures.stageNViewStates.getValue("unsupported"),
        fontScale = 2f
    )

    private fun capture(
        state: OpportunitiesUiState,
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
                OpportunitiesScreen(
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
