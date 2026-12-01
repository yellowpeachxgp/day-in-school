package cn.edu.haut.campus.feature.timetable

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import cn.edu.haut.campus.core.designsystem.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.UiDesignStyle
import cn.edu.haut.campus.feature.timetable.preview.TimetablePreviewFixtures
import cn.edu.haut.campus.feature.timetable.preview.TimetableStageNPreviewHarness
import cn.edu.haut.campus.feature.timetable.state.TimetableScreenStatus
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N-02a1 课表主页深色、200% 字号与 Liquid Glass 三套 Roborazzi 截图测试。
 * golden 基线仅在 devbox Linux 经 `tools/roborazzi/devbox-record` 录制。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class TimetableThemeScaleRoborazziTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun contentDarkGolden() = captureTimetable(
        status = TimetableScreenStatus.CONTENT,
        darkTheme = true
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun contentFont200Golden() = captureTimetable(
        status = TimetableScreenStatus.CONTENT,
        fontScale = 2f
    )

    @Test
    fun staleDarkGolden() = captureTimetable(
        status = TimetableScreenStatus.STALE,
        darkTheme = true
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun staleFont200Golden() = captureTimetable(
        status = TimetableScreenStatus.STALE,
        fontScale = 2f
    )

    @Test
    fun offlineDarkGolden() = captureTimetable(
        status = TimetableScreenStatus.OFFLINE,
        darkTheme = true
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun errorRetryableFont200Golden() = captureTimetable(
        status = TimetableScreenStatus.ERROR_RETRYABLE,
        fontScale = 2f
    )

    @Test
    fun liquidGlassLightGolden() = captureTimetable(
        status = TimetableScreenStatus.CONTENT,
        darkTheme = false,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    )

    @Test
    fun liquidGlassDarkGolden() = captureTimetable(
        status = TimetableScreenStatus.CONTENT,
        darkTheme = true,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    )

    private fun captureTimetable(
        status: TimetableScreenStatus,
        darkTheme: Boolean = false,
        fontScale: Float = 1f,
        uiDesignStyleKey: String = UiDesignStyle.FLUTTER_M3.key,
        themePaletteKey: String = PresetThemePalette.HAUT_BLUE.key
    ) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            TimetableStageNPreviewHarness(
                state = TimetablePreviewFixtures.stateFor(status),
                darkTheme = darkTheme,
                fontScale = fontScale,
                reduceMotion = true,
                uiDesignStyleKey = uiDesignStyleKey,
                themePaletteKey = themePaletteKey
            )
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onRoot().captureRoboImage()
    }

    private companion object {
        const val FONT_200_QUALIFIERS = "w393dp-h1600dp-440dpi"
    }
}
