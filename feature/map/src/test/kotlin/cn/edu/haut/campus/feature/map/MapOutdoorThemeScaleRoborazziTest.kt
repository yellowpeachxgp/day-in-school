package cn.edu.haut.campus.feature.map

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.theme.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
import cn.edu.haut.campus.feature.map.preview.MapPreviewFixtures
import cn.edu.haut.campus.feature.map.preview.MapStageNPreviewHarness
import cn.edu.haut.campus.feature.map.state.MapUiState
import cn.edu.haut.campus.feature.map.tiles.CampusTileCache
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.AfterClass
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 阶段 N 校园地图户外主视图深色 / 200% 字号 / Liquid Glass / 10 态矩阵 Roborazzi 截图基线；
 * golden 只允许在 <devbox> Linux 经 `tools/roborazzi/devbox-record` 录制。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class MapOutdoorThemeScaleRoborazziTest {

    @get:Rule
    val composeRule = createComposeRule()

    companion object {
        private const val FONT_200_QUALIFIERS = "w393dp-h1600dp-440dpi"

        @BeforeClass
        @JvmStatic
        fun disableNondeterministicTileLoading() {
            CampusTileCache.tileLoadingEnabled = false
            CampusTileCache.clearAllForPreview()
        }

        @AfterClass
        @JvmStatic
        fun restoreTileLoading() {
            CampusTileCache.tileLoadingEnabled = true
        }
    }

    @Test
    fun overview_dark() = capture(
        state = MapPreviewFixtures.content,
        darkTheme = true
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun overview_font200() = capture(
        state = MapPreviewFixtures.content,
        fontScale = 2f
    )

    @Test
    fun overview_liquidGlass_light() = capture(
        state = MapPreviewFixtures.content,
        darkTheme = false,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    )

    @Test
    fun overview_liquidGlass_dark() = capture(
        state = MapPreviewFixtures.content,
        darkTheme = true,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    )

    @Test
    fun route_dark() = capture(
        state = MapPreviewFixtures.route,
        darkTheme = true
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun route_font200() = capture(
        state = MapPreviewFixtures.route,
        fontScale = 2f
    )

    @Test
    fun route_liquidGlass_dark() = capture(
        state = MapPreviewFixtures.route,
        darkTheme = true,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    )

    @Test
    fun state_loading_light() = capture(
        state = MapPreviewFixtures.content,
        stateOverride = MapPreviewFixtures.stageNViewStates.getValue("loading")
    )

    @Test
    fun state_stale_dark() = capture(
        state = MapPreviewFixtures.content,
        stateOverride = MapPreviewFixtures.stageNViewStates.getValue("stale"),
        darkTheme = true
    )

    @Test
    fun state_offline_light() = capture(
        state = MapPreviewFixtures.content,
        stateOverride = MapPreviewFixtures.stageNViewStates.getValue("offline")
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun state_partial_font200() = capture(
        state = MapPreviewFixtures.content,
        stateOverride = MapPreviewFixtures.stageNViewStates.getValue("partial"),
        fontScale = 2f
    )

    @Test
    fun state_errorRetryable_light() = capture(
        state = MapPreviewFixtures.content,
        stateOverride = MapPreviewFixtures.stageNViewStates.getValue("error_retryable")
    )

    @Test
    fun state_errorTerminal_dark() = capture(
        state = MapPreviewFixtures.content,
        stateOverride = MapPreviewFixtures.stageNViewStates.getValue("error_terminal"),
        darkTheme = true
    )

    @Test
    fun state_needsLogin_light() = capture(
        state = MapPreviewFixtures.content,
        stateOverride = MapPreviewFixtures.stageNViewStates.getValue("needs_login")
    )

    private fun capture(
        state: MapUiState,
        stateOverride: CampusViewState? = null,
        darkTheme: Boolean = false,
        fontScale: Float = 1f,
        uiDesignStyleKey: String = UiDesignStyle.FLUTTER_M3.key,
        themePaletteKey: String = PresetThemePalette.HAUT_BLUE.key
    ) {
        composeRule.setContent {
            MapStageNPreviewHarness(
                state = state,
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
}
