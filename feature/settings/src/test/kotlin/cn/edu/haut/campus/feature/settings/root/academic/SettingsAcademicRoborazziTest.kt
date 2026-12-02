package cn.edu.haut.campus.feature.settings.root.academic

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import cn.edu.haut.campus.feature.settings.root.academic.preview.SettingsAcademicPreviewFixtures
import cn.edu.haut.campus.feature.settings.root.academic.preview.SettingsAcademicPreviewHost
import cn.edu.haut.campus.feature.settings.root.academic.state.SettingsAcademicUiState
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N-03 `#24` 教务与课表设置项 Roborazzi 截图测试矩阵（6 张基线）：
 * - 富业务内容 × 浅色 / 深色 / 200% 字号；
 * - 静态确定进度 Loading / Stale 深色 / 可重试 Error 浅色。
 *
 * 所有基线仅允许在 `<devbox>` Linux 经 `tools/roborazzi/devbox-record` 录制。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class SettingsAcademicRoborazziTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun settingsAcademic_content_light() = capture(
        state = SettingsAcademicPreviewFixtures.richContent,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    fun settingsAcademic_content_dark() = capture(
        state = SettingsAcademicPreviewFixtures.richContent,
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun settingsAcademic_content_font200() = capture(
        state = SettingsAcademicPreviewFixtures.richContent,
        darkTheme = false,
        fontScale = 2f
    )

    @Test
    fun settingsAcademic_loading_light() = capture(
        state = SettingsAcademicPreviewFixtures.richLoading,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    fun settingsAcademic_stale_dark() = capture(
        state = SettingsAcademicPreviewFixtures.richStale,
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    fun settingsAcademic_errorRetryable_light() = capture(
        state = SettingsAcademicPreviewFixtures.richErrorRetryable,
        darkTheme = false,
        fontScale = 1f
    )

    private fun capture(
        state: SettingsAcademicUiState,
        darkTheme: Boolean,
        fontScale: Float
    ) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            SettingsAcademicPreviewHost(
                state = state,
                darkTheme = darkTheme,
                fontScale = fontScale,
                reduceMotion = true
            )
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onRoot().captureRoboImage()
    }

    private companion object {
        const val FONT_200_QUALIFIERS = "w393dp-h1600dp-440dpi"
    }
}
