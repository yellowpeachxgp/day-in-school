package cn.edu.haut.campus.feature.teamtime

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.teamtime.preview.TeamTimePreviewFixtures
import cn.edu.haut.campus.feature.teamtime.preview.TeamTimeStageNPreviewHarness
import cn.edu.haut.campus.feature.teamtime.state.TeamTimeStatus
import cn.edu.haut.campus.feature.teamtime.state.TeamTimeUiAction
import cn.edu.haut.campus.feature.teamtime.ui.TeamTimeScreen
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 组队找时间阶段 N 整屏 11 态黄金图 + 浅/深/200% 字号 + 无障碍语义与 UCR-003 降级测试。
 * Golden 仅允许在 `<devbox>` Linux 录制。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class TeamTimeThemeScaleAndSemanticsTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun loadingGolden() = captureState(TeamTimeStatus.LOADING)

    @Test
    fun emptyGolden() = captureState(TeamTimeStatus.EMPTY)

    @Test
    fun contentGolden() = captureState(TeamTimeStatus.CONTENT)

    @Test
    fun partialGolden() = captureState(TeamTimeStatus.PARTIAL)

    @Test
    fun staleGolden() = captureState(TeamTimeStatus.STALE)

    @Test
    fun errorRetryableGolden() = captureState(TeamTimeStatus.ERROR_RETRYABLE)

    @Test
    fun errorTerminalGolden() = captureState(TeamTimeStatus.ERROR_TERMINAL)

    @Test
    fun needsPermissionGolden() = captureState(TeamTimeStatus.NEEDS_PERMISSION)

    @Test
    fun needsLoginGolden() = captureState(TeamTimeStatus.NEEDS_LOGIN)

    @Test
    fun offlineGolden() = captureState(TeamTimeStatus.OFFLINE)

    @Test
    fun unsupportedGolden() = captureState(TeamTimeStatus.UNSUPPORTED)

    @Test
    fun contentDarkGolden() {
        compose.setContent {
            TeamTimeStageNPreviewHarness(
                state = TeamTimePreviewFixtures.stateFor(TeamTimeStatus.CONTENT),
                darkTheme = true,
            )
        }
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun contentFontScale200Golden() {
        compose.setContent {
            TeamTimeStageNPreviewHarness(
                state = TeamTimePreviewFixtures.stateFor(TeamTimeStatus.CONTENT),
                fontScale = 2f,
            )
        }
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun ucr003CloudUnsupportedLightAndDarkGolden() {
        compose.setContent {
            TeamTimeStageNPreviewHarness(
                state = TeamTimePreviewFixtures.cloudGracefulDegradeUnsupported,
                darkTheme = false,
            )
        }
        compose.onNodeWithTag("campus_state_unsupported").assertIsDisplayed()
        compose.onNodeWithText("社区协作能力尚未启用；组队找时间不可用").assertIsDisplayed()
        compose.onNodeWithText("Route not found", substring = true).assertDoesNotExist()
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun ucr003CloudUnsupportedDarkGolden() {
        compose.setContent {
            TeamTimeStageNPreviewHarness(
                state = TeamTimePreviewFixtures.cloudGracefulDegradeUnsupported,
                darkTheme = true,
            )
        }
        compose.onNodeWithTag("campus_state_unsupported").assertIsDisplayed()
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun stepperButtonsExposeChineseSemanticsAndMeet48dpTouchTarget() {
        val actions = mutableListOf<TeamTimeUiAction>()
        compose.setContent {
            CampusPreviewHarness(fontScale = 2f, reduceMotion = true) {
                TeamTimeScreen(
                    state = TeamTimePreviewFixtures.stateFor(TeamTimeStatus.CONTENT),
                    onAction = { actions += it },
                )
            }
        }

        val decreaseNode = compose.onNodeWithContentDescription("减少至少可参加人数，当前 3 人")
        val increaseNode = compose.onNodeWithContentDescription("增加至少可参加人数，当前 3 人")
        decreaseNode.performScrollTo().assertIsDisplayed()
        increaseNode.performScrollTo().assertIsDisplayed()

        val decBounds = decreaseNode.getUnclippedBoundsInRoot()
        val incBounds = increaseNode.getUnclippedBoundsInRoot()
        assertTrue("减少按钮高度不足 48dp: ${decBounds.height}", decBounds.height >= 48.dp)
        assertTrue("减少按钮宽度不足 48dp: ${decBounds.width}", decBounds.width >= 48.dp)
        assertTrue("增加按钮高度不足 48dp: ${incBounds.height}", incBounds.height >= 48.dp)
        assertTrue("增加按钮宽度不足 48dp: ${incBounds.width}", incBounds.width >= 48.dp)

        // 确认不再使用裸符号按钮
        compose.onNodeWithText("−").assertDoesNotExist()
        compose.onNodeWithText("+").assertDoesNotExist()

        decreaseNode.performClick()
        increaseNode.performClick()
        assertEquals(
            listOf(TeamTimeUiAction.MinAttendeesChanged(2), TeamTimeUiAction.MinAttendeesChanged(4)),
            actions,
        )
    }

    @Test
    fun candidateSlotsKeepSelectionSemanticsAt200PercentFontScale() {
        compose.setContent {
            TeamTimeStageNPreviewHarness(
                state = TeamTimePreviewFixtures.stateFor(TeamTimeStatus.CONTENT),
                fontScale = 2f,
            )
        }
        compose.onNodeWithText("☑ 12-01 18:00–19:00", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsSelected()
        compose.onNodeWithText("☑ 12-02 19:30–20:30", substring = true)
            .performScrollTo()
            .assertIsDisplayed()
            .assertIsSelected()
    }

    @Test
    fun loadingStateUsesDeterminateProgressIndicator() {
        compose.setContent {
            TeamTimeStageNPreviewHarness(state = TeamTimePreviewFixtures.stateFor(TeamTimeStatus.LOADING))
        }
        compose.onNodeWithTag("campus_state_loading").assertIsDisplayed()
        compose.onNodeWithTag("campus_state_loading_determinate").assertIsDisplayed()
    }

    private fun captureState(status: TeamTimeStatus) {
        compose.setContent {
            TeamTimeStageNPreviewHarness(state = TeamTimePreviewFixtures.stateFor(status))
        }
        compose.onRoot().captureRoboImage()
    }
}
