package cn.edu.haut.campus.feature.map

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.theme.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
import cn.edu.haut.campus.feature.map.preview.DayReplayPreviewFixtures
import cn.edu.haut.campus.feature.map.preview.DayReplayStageNPreviewHarness
import cn.edu.haut.campus.feature.map.replay.DayReplayUiState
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
 * 阶段 N 一日回放（N-11）深色 / 200% 字号 / Liquid Glass / 10 态矩阵 Roborazzi 基线；
 * golden 只允许在 <devbox> Linux 经 `tools/roborazzi/devbox-record` 录制。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class DayReplayThemeScaleRoborazziTest {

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
    fun content_dark() = capture(
        state = DayReplayPreviewFixtures.content,
        darkTheme = true
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun content_font200() = capture(
        state = DayReplayPreviewFixtures.content,
        fontScale = 2f
    )

    @Test
    fun content_liquidGlass_dark() = capture(
        state = DayReplayPreviewFixtures.content,
        darkTheme = true,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    )

    @Test
    fun walking_dark() = capture(
        state = DayReplayPreviewFixtures.walking,
        darkTheme = true
    )

    @Test
    fun comparison_dark() = capture(
        state = DayReplayPreviewFixtures.comparison,
        darkTheme = true
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun comparison_font200() = capture(
        state = DayReplayPreviewFixtures.comparison,
        fontScale = 2f
    )

    @Test
    fun emptyDay_dark() = capture(
        state = DayReplayPreviewFixtures.emptyDay,
        darkTheme = true
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun emptyDay_font200() = capture(
        state = DayReplayPreviewFixtures.emptyDay,
        fontScale = 2f
    )

    @Test
    fun state_loading_dark() = capture(
        state = DayReplayPreviewFixtures.content,
        stateOverride = DayReplayPreviewFixtures.stageNViewStates.getValue("loading"),
        darkTheme = true
    )

    @Test
    fun state_stale_light() = capture(
        state = DayReplayPreviewFixtures.content,
        stateOverride = DayReplayPreviewFixtures.stageNViewStates.getValue("stale")
    )

    @Test
    fun state_errorRetryable_light() = capture(
        state = DayReplayPreviewFixtures.content,
        stateOverride = DayReplayPreviewFixtures.stageNViewStates.getValue("error_retryable")
    )

    @Test
    fun state_unsupported_dark() = capture(
        state = DayReplayPreviewFixtures.content,
        stateOverride = DayReplayPreviewFixtures.stageNViewStates.getValue("unsupported"),
        darkTheme = true
    )

    private fun capture(
        state: DayReplayUiState,
        stateOverride: CampusViewState? = null,
        darkTheme: Boolean = false,
        fontScale: Float = 1f,
        uiDesignStyleKey: String = UiDesignStyle.FLUTTER_M3.key,
        themePaletteKey: String = PresetThemePalette.HAUT_BLUE.key
    ) {
        composeRule.setContent {
            DayReplayStageNPreviewHarness(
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
