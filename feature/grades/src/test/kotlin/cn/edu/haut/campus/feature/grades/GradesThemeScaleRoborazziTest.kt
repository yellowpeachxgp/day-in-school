package cn.edu.haut.campus.feature.grades

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import cn.edu.haut.campus.core.designsystem.theme.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
import cn.edu.haut.campus.feature.grades.preview.GradesPreviewFixtures
import cn.edu.haut.campus.feature.grades.preview.GradesStageNPreviewHarness
import cn.edu.haut.campus.feature.grades.state.GradesScreenStatus
import cn.edu.haut.campus.feature.grades.state.GradesUiState
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 阶段 N 学业主页深色 / 200% 字号 / Liquid Glass 三套 Roborazzi 截图基线；
 * golden 只允许在 <devbox> Linux 经 `tools/roborazzi/devbox-record` 录制。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class GradesThemeScaleRoborazziTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun content_dark() = capture(
        state = GradesPreviewFixtures.stateFor(GradesScreenStatus.CONTENT),
        darkTheme = true
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun content_font200() = capture(
        state = GradesPreviewFixtures.stateFor(GradesScreenStatus.CONTENT),
        fontScale = 2f
    )

    @Test
    fun content_liquidGlass_light() = capture(
        state = GradesPreviewFixtures.stateFor(GradesScreenStatus.CONTENT),
        darkTheme = false,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    )

    @Test
    fun content_liquidGlass_dark() = capture(
        state = GradesPreviewFixtures.stateFor(GradesScreenStatus.CONTENT),
        darkTheme = true,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    )

    @Test
    fun termMismatch_dark() = capture(
        state = GradesPreviewFixtures.termMismatchContentState,
        darkTheme = true
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun termMismatch_font200() = capture(
        state = GradesPreviewFixtures.termMismatchContentState,
        fontScale = 2f
    )

    @Test
    fun stale_dark() = capture(
        state = GradesPreviewFixtures.stateFor(GradesScreenStatus.STALE),
        darkTheme = true
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun offline_font200() = capture(
        state = GradesPreviewFixtures.stateFor(GradesScreenStatus.OFFLINE),
        fontScale = 2f
    )

    @Test
    fun loading_dark() = capture(
        state = GradesPreviewFixtures.stateFor(GradesScreenStatus.LOADING),
        darkTheme = true
    )

    private fun capture(
        state: GradesUiState,
        darkTheme: Boolean = false,
        fontScale: Float = 1f,
        uiDesignStyleKey: String = UiDesignStyle.FLUTTER_M3.key,
        themePaletteKey: String = PresetThemePalette.HAUT_BLUE.key
    ) {
        composeRule.setContent {
            GradesStageNPreviewHarness(
                state = state,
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

    private companion object {
        const val FONT_200_QUALIFIERS = "w393dp-h1600dp-440dpi"
    }
}
