package cn.edu.haut.campus.feature.map

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.theme.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
import cn.edu.haut.campus.feature.map.preview.IndoorNavigationPreviewFixtures
import cn.edu.haut.campus.feature.map.preview.IndoorNavigationStageNPreviewHarness
import cn.edu.haut.campus.feature.map.preview.PilotIndoorSectionStageNPreviewHarness
import cn.edu.haut.campus.feature.map.ui.indoor.PilotIndoorGraphLoad
import cn.edu.haut.campus.feature.map.ui.indoor.PilotIndoorRoutePreviewFixtures
import cn.edu.haut.campus.feature.map.ui.indoor.PilotRoutePresentation
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 阶段 N 室内平面图与试点室内路网（N-11）深色 / 200% 字号 / Liquid Glass / 10 态矩阵 Roborazzi 基线；
 * golden 只允许在 <devbox> Linux 经 `tools/roborazzi/devbox-record` 录制。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class IndoorNavigationThemeScaleRoborazziTest {

    @get:Rule
    val composeRule = createComposeRule()

    companion object {
        private const val FONT_200_QUALIFIERS = "w393dp-h1600dp-440dpi"
    }

    @Test
    fun indoorFloorPlan_dark() = captureIndoor(darkTheme = true)

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun indoorFloorPlan_font200() = captureIndoor(fontScale = 2f)

    @Test
    fun indoorFloorPlan_liquidGlass_dark() = captureIndoor(
        darkTheme = true,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    )

    @Test
    fun pilotRouteReady_light() = capturePilotSection(
        load = PilotIndoorRoutePreviewFixtures.ready,
        route = PilotIndoorRoutePreviewFixtures.route
    )

    @Test
    fun pilotRouteReady_dark() = capturePilotSection(
        load = PilotIndoorRoutePreviewFixtures.ready,
        route = PilotIndoorRoutePreviewFixtures.route,
        darkTheme = true
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun pilotRouteReady_font200() = capturePilotSection(
        load = PilotIndoorRoutePreviewFixtures.ready,
        route = PilotIndoorRoutePreviewFixtures.route,
        fontScale = 2f
    )

    @Test
    fun pilotRouteNoRoute_light() = capturePilotSection(
        load = PilotIndoorRoutePreviewFixtures.ready,
        route = null
    )

    @Test
    fun indoorState_loading_light() = captureIndoor(
        stateOverride = IndoorNavigationPreviewFixtures.stageNViewStates.getValue("loading")
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun indoorState_partial_font200() = captureIndoor(
        stateOverride = IndoorNavigationPreviewFixtures.stageNViewStates.getValue("partial"),
        fontScale = 2f
    )

    @Test
    fun indoorState_errorRetryable_light() = captureIndoor(
        stateOverride = IndoorNavigationPreviewFixtures.stageNViewStates.getValue("error_retryable")
    )

    @Test
    fun indoorState_errorTerminal_dark() = captureIndoor(
        stateOverride = IndoorNavigationPreviewFixtures.stageNViewStates.getValue("error_terminal"),
        darkTheme = true
    )

    @Test
    fun indoorState_offline_dark() = captureIndoor(
        stateOverride = IndoorNavigationPreviewFixtures.stageNViewStates.getValue("offline"),
        darkTheme = true
    )

    private fun captureIndoor(
        stateOverride: CampusViewState? = null,
        darkTheme: Boolean = false,
        fontScale: Float = 1f,
        uiDesignStyleKey: String = UiDesignStyle.FLUTTER_M3.key,
        themePaletteKey: String = PresetThemePalette.HAUT_BLUE.key
    ) {
        composeRule.setContent {
            IndoorNavigationStageNPreviewHarness(
                stateOverride = stateOverride,
                darkTheme = darkTheme,
                fontScale = fontScale,
                reduceMotion = true,
                uiDesignStyleKey = uiDesignStyleKey,
                themePaletteKey = themePaletteKey
            )
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage()
    }

    private fun capturePilotSection(
        load: PilotIndoorGraphLoad,
        route: PilotRoutePresentation?,
        darkTheme: Boolean = false,
        fontScale: Float = 1f
    ) {
        composeRule.setContent {
            PilotIndoorSectionStageNPreviewHarness(
                load = load,
                route = route,
                darkTheme = darkTheme,
                fontScale = fontScale,
                reduceMotion = true
            )
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage()
    }
}
