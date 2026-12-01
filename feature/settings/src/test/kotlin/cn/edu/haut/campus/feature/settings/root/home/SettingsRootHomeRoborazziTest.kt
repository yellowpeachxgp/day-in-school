package cn.edu.haut.campus.feature.settings.root.home

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.settings.root.home.preview.SettingsHomePreviewFixtures
import cn.edu.haut.campus.feature.settings.root.home.preview.SettingsRootHomePreviewHost
import cn.edu.haut.campus.feature.settings.root.home.state.SettingsHomeUiState
import cn.edu.haut.campus.feature.settings.root.ui.SyncHistoryDialog
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N-02s 设置根壳与我的主页 Roborazzi 截图测试矩阵（12 张基线）：
 * - `SettingsHome` 多态（content / empty / stale / needsLogin）× 浅色 / 深色 / 200% 字号；
 * - `SyncHistoryDialog`（含多来源 ProvenanceBadge）× 浅色 / 深色 / 200% 字号。
 *
 * 所有基线均在 `<devbox>` Linux 经 `tools/roborazzi/devbox-record` 录制。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class SettingsRootHomeRoborazziTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun settingsRootHome_content_light() = captureHome(
        state = SettingsHomePreviewFixtures.richContent,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    fun settingsRootHome_content_dark() = captureHome(
        state = SettingsHomePreviewFixtures.richContent,
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun settingsRootHome_content_font200() = captureHome(
        state = SettingsHomePreviewFixtures.richContent,
        darkTheme = false,
        fontScale = 2f
    )

    @Test
    fun settingsRootHome_empty_light() = captureHome(
        state = SettingsHomePreviewFixtures.richEmpty,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    fun settingsRootHome_empty_dark() = captureHome(
        state = SettingsHomePreviewFixtures.richEmpty,
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    fun settingsRootHome_stale_light() = captureHome(
        state = SettingsHomePreviewFixtures.richStale,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun settingsRootHome_stale_font200() = captureHome(
        state = SettingsHomePreviewFixtures.richStale,
        darkTheme = false,
        fontScale = 2f
    )

    @Test
    fun settingsRootHome_needsLogin_light() = captureHome(
        state = SettingsHomePreviewFixtures.richNeedsLogin,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    fun settingsRootHome_needsLogin_dark() = captureHome(
        state = SettingsHomePreviewFixtures.richNeedsLogin,
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    fun syncHistoryDialog_light() = captureSyncHistoryDialog(
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    fun syncHistoryDialog_dark() = captureSyncHistoryDialog(
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun syncHistoryDialog_font200() = captureSyncHistoryDialog(
        darkTheme = false,
        fontScale = 2f
    )

    private fun captureHome(
        state: SettingsHomeUiState,
        darkTheme: Boolean,
        fontScale: Float
    ) {
        captureRoot(darkTheme = darkTheme, fontScale = fontScale) {
            SettingsRootHomePreviewHost(
                state = state,
                darkTheme = darkTheme,
                fontScale = fontScale,
                reduceMotion = true
            )
        }
    }

    private fun captureSyncHistoryDialog(
        darkTheme: Boolean,
        fontScale: Float
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        try {
            composeRule.mainClock.autoAdvance = false
            composeRule.setContent {
                CampusPreviewHarness(
                    darkTheme = darkTheme,
                    fontScale = fontScale,
                    reduceMotion = true
                ) {
                    SyncHistoryDialog(
                        importAudits = SettingsHomePreviewFixtures.sampleSyncAudits,
                        onDismiss = {}
                    )
                }
            }
            composeRule.mainClock.advanceTimeByFrame()
            composeRule.onNode(isDialog()).captureRoboImage()
        } finally {
            RuntimeEnvironment.setFontScale(1f)
        }
    }

    private fun captureRoot(
        darkTheme: Boolean,
        fontScale: Float,
        content: @Composable () -> Unit
    ) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            content()
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onRoot().captureRoboImage()
    }

    private companion object {
        const val FONT_200_QUALIFIERS = "w393dp-h1600dp-440dpi"
    }
}
