package cn.edu.haut.campus.feature.grades

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.grades.state.TermMismatchBanner
import cn.edu.haut.campus.feature.grades.ui.components.GradesTermMismatchBanner
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N-03 `#12` 学期不一致提示条独立组件 Roborazzi 截图基线与主次动作无障碍校验（4 张基线）：
 * 覆盖浅色、深色、200% 字号折行与非锁定态双操作引导。
 *
 * 所有基线仅允许在 `<devbox>` Linux 经 `tools/roborazzi/devbox-record` 录制。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class GradesTermMismatchBannerRoborazziTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val lockedBanner = TermMismatchBanner(
        viewingTermId = "2025-2026-1",
        naturalTermId = "2026-2027-1",
        isLockedByUser = true
    )

    private val autoBanner = TermMismatchBanner(
        viewingTermId = "2025-2026-2",
        naturalTermId = "2026-2027-1",
        isLockedByUser = false
    )

    @Test
    fun termMismatchBanner_light() = captureBanner(
        banner = lockedBanner,
        darkTheme = false,
        fontScale = 1f,
        withSyncAction = true
    )

    @Test
    fun termMismatchBanner_dark() = captureBanner(
        banner = lockedBanner,
        darkTheme = true,
        fontScale = 1f,
        withSyncAction = true
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun termMismatchBanner_font200() = captureBanner(
        banner = lockedBanner,
        darkTheme = false,
        fontScale = 2f,
        withSyncAction = true
    )

    @Test
    fun termMismatchBanner_unlockedWithSync_light() = captureBanner(
        banner = autoBanner,
        darkTheme = false,
        fontScale = 1f,
        withSyncAction = true
    )

    @Test
    fun dualActionBannerExposesProvenanceBadgeAnd48dpButtonsAt200Percent() {
        var switchClicks = 0
        var syncClicks = 0
        composeRule.setContent {
            CampusPreviewHarness(fontScale = 2f, reduceMotion = true) {
                Column(modifier = Modifier.fillMaxWidth().padding(SpacingTokens.PageHorizontal)) {
                    GradesTermMismatchBanner(
                        banner = lockedBanner,
                        onSwitchToNaturalTerm = { switchClicks += 1 },
                        onSyncTerm = { syncClicks += 1 }
                    )
                }
            }
        }

        composeRule.waitForIdle()
        composeRule.onNodeWithTag("grades_term_mismatch_provenance_badge").assertIsDisplayed()
        composeRule.onNodeWithTag("grades_term_mismatch_status_dot").assertIsDisplayed()
        composeRule.onNodeWithTag("grades_term_mismatch_actions_stacked").assertExists()

        composeRule.onNodeWithTag("grades_term_mismatch_switch_action")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()
        composeRule.onNodeWithTag("grades_term_mismatch_sync_action")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()

        assertEquals(1, switchClicks)
        assertEquals(1, syncClicks)
    }

    private fun captureBanner(
        banner: TermMismatchBanner,
        darkTheme: Boolean,
        fontScale: Float,
        withSyncAction: Boolean
    ) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CampusPreviewHarness(
                darkTheme = darkTheme,
                fontScale = fontScale,
                reduceMotion = true
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Xl)
                ) {
                    GradesTermMismatchBanner(
                        banner = banner,
                        onSwitchToNaturalTerm = {},
                        onSyncTerm = if (withSyncAction) ({}) else null
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onRoot().captureRoboImage()
    }

    private companion object {
        const val FONT_200_QUALIFIERS = "w393dp-h1600dp-440dpi"
    }
}
