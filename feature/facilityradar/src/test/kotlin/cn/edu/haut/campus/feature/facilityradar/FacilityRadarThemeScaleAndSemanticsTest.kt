package cn.edu.haut.campus.feature.facilityradar

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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
import cn.edu.haut.campus.feature.facilityradar.preview.FacilityRadarPreviewFixtures
import cn.edu.haut.campus.feature.facilityradar.preview.FacilityRadarStageNPreviewHarness
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarStatus
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarUiAction
import cn.edu.haut.campus.feature.facilityradar.ui.FacilityRadarScreen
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
 * 设施雷达阶段 N 黄金图（MAP 视图/分歧并列态/计时弹窗/UCR-003 降级 + 浅/深/200%）与无障碍语义测试。
 * Golden 仅允许在 `<devbox>` Linux 录制。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class FacilityRadarThemeScaleAndSemanticsTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun contentDarkGolden() {
        compose.setContent {
            FacilityRadarStageNPreviewHarness(
                state = FacilityRadarPreviewFixtures.stateFor(FacilityRadarStatus.CONTENT),
                darkTheme = true,
            )
        }
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun contentFontScale200Golden() {
        compose.setContent {
            FacilityRadarStageNPreviewHarness(
                state = FacilityRadarPreviewFixtures.stateFor(FacilityRadarStatus.CONTENT),
                fontScale = 2f,
            )
        }
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun mapViewLightGolden() {
        compose.setContent {
            FacilityRadarStageNPreviewHarness(
                state = FacilityRadarPreviewFixtures.mapModeContent,
                darkTheme = false,
            )
        }
        compose.onNodeWithTag("facility-radar-map-canvas").performScrollTo().assertIsDisplayed()
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun mapViewDarkGolden() {
        compose.setContent {
            FacilityRadarStageNPreviewHarness(
                state = FacilityRadarPreviewFixtures.mapModeContent,
                darkTheme = true,
            )
        }
        compose.onNodeWithTag("facility-radar-map-canvas").performScrollTo().assertIsDisplayed()
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun mapViewFontScale200Golden() {
        compose.setContent {
            FacilityRadarStageNPreviewHarness(
                state = FacilityRadarPreviewFixtures.mapModeContent,
                fontScale = 2f,
            )
        }
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun contestedDetailLightGolden() {
        compose.setContent {
            FacilityRadarStageNPreviewHarness(
                state = FacilityRadarPreviewFixtures.contestedDetailContent,
                darkTheme = false,
            )
        }
        compose.onNodeWithText("分歧同时展示：", substring = true).performScrollTo().assertIsDisplayed()
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun timerDialogLightGolden() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            FacilityRadarStageNPreviewHarness(
                state = FacilityRadarPreviewFixtures.timerDraftState,
                darkTheme = false,
            )
        }
        compose.mainClock.advanceTimeBy(100L)
        compose.onNodeWithTag("facility-timer-minutes").assertIsDisplayed()
        val saveBtn = compose.onNode(hasText("保存计时") and hasClickAction()).assertIsDisplayed()
        assertTrue("保存计时按钮高度不足 48dp", saveBtn.getUnclippedBoundsInRoot().height >= 48.dp)
        compose.onNode(isDialog()).captureRoboImage()
    }

    @Test
    fun timerDialogDarkGolden() {
        compose.mainClock.autoAdvance = false
        compose.setContent {
            FacilityRadarStageNPreviewHarness(
                state = FacilityRadarPreviewFixtures.timerDraftState,
                darkTheme = true,
            )
        }
        compose.mainClock.advanceTimeBy(100L)
        compose.onNodeWithTag("facility-timer-minutes").assertIsDisplayed()
        compose.onNode(isDialog()).captureRoboImage()
    }

    @Test
    fun ucr003CloudUnsupportedLightGolden() {
        compose.setContent {
            FacilityRadarStageNPreviewHarness(
                state = FacilityRadarPreviewFixtures.cloudUnsupportedState,
                darkTheme = false,
            )
        }
        compose.onNodeWithTag("campus_state_unsupported").assertIsDisplayed()
        compose.onNodeWithText("设施状态能力未开启").assertIsDisplayed()
        compose.onNodeWithText("Route not found", substring = true).assertDoesNotExist()
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun ucr003CloudUnsupportedDarkGolden() {
        compose.setContent {
            FacilityRadarStageNPreviewHarness(
                state = FacilityRadarPreviewFixtures.cloudUnsupportedState,
                darkTheme = true,
            )
        }
        compose.onNodeWithTag("campus_state_unsupported").assertIsDisplayed()
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun mapMarkersMeet48dpTouchTargetAndExposeChineseSemantics() {
        val actions = mutableListOf<FacilityRadarUiAction>()
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                FacilityRadarScreen(
                    state = FacilityRadarPreviewFixtures.mapModeContent,
                    onAction = { actions += it },
                )
            }
        }
        val washerMarker = compose.onNodeWithTag("facility-radar-marker-haut/lianhuajie/facility/washer-preview")
            .performScrollTo()
            .assertIsDisplayed()
        val studyMarker = compose.onNodeWithTag("facility-radar-marker-haut/lianhuajie/facility/study-preview")
            .performScrollTo()
            .assertIsDisplayed()

        val washerBounds = washerMarker.getUnclippedBoundsInRoot()
        val studyBounds = studyMarker.getUnclippedBoundsInRoot()
        assertTrue("洗衣机雷达点宽度不足 48dp: ${washerBounds.width}", washerBounds.width >= 48.dp)
        assertTrue("洗衣机雷达点高度不足 48dp: ${washerBounds.height}", washerBounds.height >= 48.dp)
        assertTrue("自习室雷达点宽度不足 48dp: ${studyBounds.width}", studyBounds.width >= 48.dp)
        assertTrue("自习室雷达点高度不足 48dp: ${studyBounds.height}", studyBounds.height >= 48.dp)

        compose.onNodeWithContentDescription("雷达点位：洗衣房 1 号机", substring = true).assertIsDisplayed()
        studyMarker.assertIsSelected()

        washerMarker.performClick()
        assertEquals(
            listOf(FacilityRadarUiAction.FacilitySelected("haut/lianhuajie/facility/washer-preview")),
            actions,
        )
    }

    @Test
    fun contestedStatusShowsAllDivergenceWithProvenanceBadgesAndSelectionSemantics() {
        compose.setContent {
            FacilityRadarStageNPreviewHarness(state = FacilityRadarPreviewFixtures.contestedDetailContent)
        }
        compose.onNodeWithText("全部").performScrollTo().assertIsSelected()
        compose.onNodeWithText("不限").performScrollTo().assertIsSelected()
        compose.onNodeWithText("分歧同时展示：空闲 1 条/1 人；拥挤 2 条/2 人")
            .performScrollTo()
            .assertIsDisplayed()
        assertTrue(compose.onAllNodesWithText("用户上报").fetchSemanticsNodes().isNotEmpty())
        assertTrue(compose.onAllNodesWithText("未经核验").fetchSemanticsNodes().isNotEmpty())
        compose.onNodeWithText("DATA_PACKAGE", substring = true).assertDoesNotExist()
    }

    @Test
    fun ucr003CatalogOnlyDegradeShowsUnsupportedBannerAndKeepsManualTimer() {
        compose.setContent {
            FacilityRadarStageNPreviewHarness(
                state = FacilityRadarPreviewFixtures.cloudUnsupportedCatalogOnlyState,
                fontScale = 2f,
            )
        }
        compose.onNodeWithTag("campus_state_unsupported").assertIsDisplayed()
        val timerBtn = compose.onNode(hasText("手动计时") and hasClickAction())
            .performScrollTo()
            .assertIsDisplayed()
        assertTrue("手动计时按钮高度不足 48dp", timerBtn.getUnclippedBoundsInRoot().height >= 48.dp)
    }

    @Test
    fun loadingStateUsesDeterminateProgressIndicator() {
        compose.setContent {
            FacilityRadarStageNPreviewHarness(state = FacilityRadarPreviewFixtures.stateFor(FacilityRadarStatus.LOADING))
        }
        compose.onNodeWithTag("campus_state_loading").assertIsDisplayed()
        compose.onNodeWithTag("campus_state_loading_determinate").assertIsDisplayed()
    }
}
