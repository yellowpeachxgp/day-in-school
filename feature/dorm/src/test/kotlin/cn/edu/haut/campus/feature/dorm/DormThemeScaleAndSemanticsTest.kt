package cn.edu.haut.campus.feature.dorm

import androidx.compose.ui.test.assertIsDisplayed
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
import cn.edu.haut.campus.feature.dorm.preview.DormPreviewFixtures
import cn.edu.haut.campus.feature.dorm.preview.DormStageNPreviewHarness
import cn.edu.haut.campus.feature.dorm.state.DormScreenStatus
import cn.edu.haut.campus.feature.dorm.state.DormUiAction
import cn.edu.haut.campus.feature.dorm.ui.DormScreen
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
 * 宿舍协作阶段 N 黄金图（账本/值日/报修 Tab + UCR-003 降级 + 浅/深/200%）与无障碍语义测试。
 * Golden 仅允许在 `<devbox>` Linux 录制。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class DormThemeScaleAndSemanticsTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun contentDarkGolden() {
        compose.setContent {
            DormStageNPreviewHarness(
                state = DormPreviewFixtures.stateFor(DormScreenStatus.CONTENT),
                darkTheme = true,
            )
        }
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun contentFontScale200Golden() {
        compose.setContent {
            DormStageNPreviewHarness(
                state = DormPreviewFixtures.stateFor(DormScreenStatus.CONTENT),
                fontScale = 2f,
            )
        }
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun dutyTabLightGolden() {
        compose.setContent {
            DormStageNPreviewHarness(state = DormPreviewFixtures.dutyTabContent, darkTheme = false)
        }
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun dutyTabDarkGolden() {
        compose.setContent {
            DormStageNPreviewHarness(state = DormPreviewFixtures.dutyTabContent, darkTheme = true)
        }
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun dutyTabFontScale200Golden() {
        compose.setContent {
            DormStageNPreviewHarness(state = DormPreviewFixtures.dutyTabContent, fontScale = 2f)
        }
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun repairsTabLightGolden() {
        compose.setContent {
            DormStageNPreviewHarness(state = DormPreviewFixtures.repairsTabContent, darkTheme = false)
        }
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun repairsTabDarkGolden() {
        compose.setContent {
            DormStageNPreviewHarness(state = DormPreviewFixtures.repairsTabContent, darkTheme = true)
        }
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun repairsTabFontScale200Golden() {
        compose.setContent {
            DormStageNPreviewHarness(state = DormPreviewFixtures.repairsTabContent, fontScale = 2f)
        }
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun ucr003CloudUnsupportedLightGolden() {
        compose.setContent {
            DormStageNPreviewHarness(
                state = DormPreviewFixtures.cloudGracefulDegradeUnsupported,
                darkTheme = false,
            )
        }
        compose.onNodeWithTag("campus_state_unsupported").assertIsDisplayed()
        compose.onNodeWithText("当前云端暂未启用宿舍协作能力").assertIsDisplayed()
        compose.onNodeWithText("Route not found", substring = true).assertDoesNotExist()
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun ucr003CloudUnsupportedDarkGolden() {
        compose.setContent {
            DormStageNPreviewHarness(
                state = DormPreviewFixtures.cloudGracefulDegradeUnsupported,
                darkTheme = true,
            )
        }
        compose.onNodeWithTag("campus_state_unsupported").assertIsDisplayed()
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun ledgerAmountRowsAndActionButtonsDoNotClipAt200PercentFontScale() {
        compose.setContent {
            DormStageNPreviewHarness(
                state = DormPreviewFixtures.stateFor(DormScreenStatus.CONTENT),
                fontScale = 2f,
            )
        }
        val submitBtn = compose.onNodeWithText("追加记账（不付款）").performScrollTo().assertIsDisplayed()
        assertTrue("追加记账按钮高度不足 48dp", submitBtn.getUnclippedBoundsInRoot().height >= 48.dp)

        compose.onNodeWithText("¥6.66").performScrollTo().assertIsDisplayed()
        val proposeBtn = compose.onNodeWithText("按当前余额提出结算").performScrollTo().assertIsDisplayed()
        assertTrue("提出结算按钮高度不足 48dp", proposeBtn.getUnclippedBoundsInRoot().height >= 48.dp)
    }

    @Test
    fun repairRatingButtonsWrapAndExposeSemanticsAt200PercentFontScale() {
        val actions = mutableListOf<DormUiAction>()
        compose.setContent {
            CampusPreviewHarness(fontScale = 2f, reduceMotion = true) {
                DormScreen(
                    state = DormPreviewFixtures.repairsTabContent,
                    onAction = { actions += it },
                )
            }
        }
        val rating5 = compose.onNodeWithContentDescription("给该报修协调打 5 分")
            .performScrollTo()
            .assertIsDisplayed()
        val bounds = rating5.getUnclippedBoundsInRoot()
        assertTrue("评分按钮高度不足 48dp: ${bounds.height}", bounds.height >= 48.dp)
        assertTrue("评分按钮宽度不足 48dp: ${bounds.width}", bounds.width >= 48.dp)

        rating5.performClick()
        assertEquals(
            listOf(DormUiAction.ReviewRepair("70000000-0000-4000-8000-000000000002", 5)),
            actions,
        )
    }

    @Test
    fun loadingStateUsesDeterminateProgressIndicator() {
        compose.setContent {
            DormStageNPreviewHarness(state = DormPreviewFixtures.stateFor(DormScreenStatus.LOADING))
        }
        compose.onNodeWithTag("campus_state_loading").assertIsDisplayed()
        compose.onNodeWithTag("campus_state_loading_determinate").assertIsDisplayed()
    }
}
