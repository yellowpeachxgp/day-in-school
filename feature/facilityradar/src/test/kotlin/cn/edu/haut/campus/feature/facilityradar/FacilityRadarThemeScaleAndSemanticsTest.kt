package cn.edu.haut.campus.feature.facilityradar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.compose.ui.unit.width
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.facilityradar.preview.FacilityRadarPreviewFixtures
import cn.edu.haut.campus.feature.facilityradar.preview.FacilityRadarStageNPreviewHarness
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarStatus
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarUiAction
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarUiState
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarViewMode
import cn.edu.haut.campus.feature.facilityradar.ui.FacilityRadarScreen
import cn.edu.haut.campus.feature.facilityradar.ui.FacilityTimerDialogSlots
import cn.edu.haut.campus.feature.facilityradar.ui.LocalFacilityTimerDialogHost
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import kotlin.math.abs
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
        compose.setContent {
            CompositionLocalProvider(LocalFacilityTimerDialogHost provides { slots -> InlineTimerDialog(slots) }) {
                FacilityRadarStageNPreviewHarness(
                    state = FacilityRadarPreviewFixtures.timerDraftState,
                    darkTheme = false,
                )
            }
        }
        compose.onNodeWithTag("facility-timer-minutes").assertIsDisplayed()
        val saveBtn = compose.onNode(hasText("保存计时") and hasClickAction()).assertIsDisplayed()
        assertTrue("保存计时按钮高度不足 48dp", saveBtn.getUnclippedBoundsInRoot().height >= 48.dp)
        compose.onRoot().captureRoboImage()
    }

    @Test
    fun timerDialogDarkGolden() {
        compose.setContent {
            CompositionLocalProvider(LocalFacilityTimerDialogHost provides { slots -> InlineTimerDialog(slots) }) {
                FacilityRadarStageNPreviewHarness(
                    state = FacilityRadarPreviewFixtures.timerDraftState,
                    darkTheme = true,
                )
            }
        }
        compose.onNodeWithTag("facility-timer-minutes").assertIsDisplayed()
        compose.onRoot().captureRoboImage()
    }

    @Composable
    private fun InlineTimerDialog(slots: FacilityTimerDialogSlots) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.45f))
                .padding(SpacingTokens.Xxl),
            contentAlignment = Alignment.Center,
        ) {
            XPeachCard(
                modifier = Modifier.fillMaxWidth(),
                containerColor = XPeachTheme.dialogSurfaceColor,
                cornerRadius = RadiusTokens.Dialog,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)) {
                    ProvideTextStyle(MaterialTheme.typography.titleLarge) { slots.title() }
                    ProvideTextStyle(MaterialTheme.typography.bodyMedium) { slots.text() }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md, Alignment.End),
                    ) {
                        slots.dismissButton()
                        slots.confirmButton()
                    }
                }
            }
        }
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

    @Test
    fun offlineZeroMatchKeepsFilterSectionAndClearsViaButton() {
        val initial = FacilityRadarPreviewFixtures.stateFor(FacilityRadarStatus.OFFLINE)
        lateinit var currentState: FacilityRadarUiState
        compose.setContent {
            var state by remember { mutableStateOf(initial) }
            currentState = state
            CampusPreviewHarness(reduceMotion = true) {
                FacilityRadarScreen(
                    state = state,
                    onAction = { action -> state = reduceFilterAction(initial, state, action) },
                )
            }
        }

        compose.onNodeWithText("洗衣机").performScrollTo().performClick()
        compose.onNodeWithTag("facility-radar-search-input").performScrollTo().performTextInput("不存在的设施")
        compose.waitForIdle()

        assertTrue(currentState.entries.isEmpty())
        assertEquals(FacilityRadarStatus.OFFLINE, currentState.status)
        compose.onNodeWithTag("campus_state_offline").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("facility-radar-search-input").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("全部").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("facility-radar-filtered-empty").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("当前筛选下没有设施").performScrollTo().assertIsDisplayed()

        val clearBtn = compose.onNode(hasText("清除筛选条件") and hasClickAction())
            .performScrollTo()
            .assertIsDisplayed()
        assertTrue("清除筛选条件按钮高度不足 48dp", clearBtn.getUnclippedBoundsInRoot().height >= 48.dp)
        clearBtn.performClick()
        compose.waitForIdle()

        assertEquals("", currentState.query)
        assertEquals(null, currentState.selectedType)
        assertEquals(initial.entries.size, currentState.entries.size)
        compose.onNodeWithTag("campus_state_offline").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("洗衣房 1 号机").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("facility-radar-filtered-empty").assertDoesNotExist()
    }

    @Test
    fun ucr003UnsupportedWithLocalCatalogKeepsFilterSectionAndRecoversByClearingQuery() {
        val initial = FacilityRadarPreviewFixtures.cloudUnsupportedCatalogOnlyState
        lateinit var currentState: FacilityRadarUiState
        compose.setContent {
            var state by remember { mutableStateOf(initial) }
            currentState = state
            CampusPreviewHarness(reduceMotion = true) {
                FacilityRadarScreen(
                    state = state,
                    onAction = { action -> state = reduceFilterAction(initial, state, action) },
                )
            }
        }

        compose.onNodeWithTag("facility-radar-search-input").performScrollTo().performTextInput("不存在")
        compose.waitForIdle()

        assertTrue(currentState.entries.isEmpty())
        assertEquals(FacilityRadarStatus.UNSUPPORTED, currentState.status)
        compose.onNodeWithTag("campus_state_unsupported").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("facility-radar-search-input").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("全部").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("facility-radar-filtered-empty").performScrollTo().assertIsDisplayed()

        compose.onNodeWithTag("facility-radar-search-input").performScrollTo().performTextReplacement("")
        compose.waitForIdle()

        assertEquals("", currentState.query)
        assertEquals(initial.entries.size, currentState.entries.size)
        compose.onNodeWithText("洗衣房 1 号机").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("facility-radar-filtered-empty").assertDoesNotExist()
    }

    @Test
    fun needsLoginZeroMatchKeepsFilterSectionAndRecovers() {
        val initial = FacilityRadarPreviewFixtures.stateFor(FacilityRadarStatus.NEEDS_LOGIN)
        lateinit var currentState: FacilityRadarUiState
        compose.setContent {
            var state by remember { mutableStateOf(initial) }
            currentState = state
            CampusPreviewHarness(reduceMotion = true) {
                FacilityRadarScreen(
                    state = state,
                    onAction = { action -> state = reduceFilterAction(initial, state, action) },
                )
            }
        }

        compose.onNodeWithTag("facility-radar-search-input").performScrollTo().performTextInput("zzzz")
        compose.waitForIdle()

        assertTrue(currentState.entries.isEmpty())
        assertEquals(FacilityRadarStatus.NEEDS_LOGIN, currentState.status)
        compose.onNodeWithTag("campus_state_needs_login").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("facility-radar-search-input").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("facility-radar-filtered-empty").performScrollTo().assertIsDisplayed()

        compose.onNode(hasText("清除筛选条件") and hasClickAction()).performScrollTo().performClick()
        compose.waitForIdle()

        assertEquals(initial.entries.size, currentState.entries.size)
        compose.onNodeWithText("洗衣房 1 号机").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun nearbyMapMarkersResolveTapToNearestDotOnNarrow320dpScreen() {
        val base = FacilityRadarPreviewFixtures.mapModeContent
        val firstDot = base.entries[0].copy(
            placeRef = "haut/lianhuajie/facility/fourth-canteen",
            name = "四餐厅",
            mapX = 0.50f,
            mapY = 0.50f,
        )
        val secondDot = base.entries[1].copy(
            placeRef = "haut/lianhuajie/facility/small-canteen",
            name = "小餐厅",
            mapX = 0.54f,
            mapY = 0.50f,
        )
        val actions = mutableListOf<FacilityRadarUiAction>()
        compose.setContent {
            var selectedRef by remember { mutableStateOf<String?>(null) }
            CampusPreviewHarness(reduceMotion = true) {
                Box(modifier = Modifier.width(320.dp)) {
                    FacilityRadarScreen(
                        state = base.copy(
                            viewMode = FacilityRadarViewMode.MAP,
                            entries = listOf(firstDot, secondDot),
                            selectedPlaceRef = selectedRef,
                            detail = null,
                        ),
                        onAction = { action ->
                            actions += action
                            if (action is FacilityRadarUiAction.FacilitySelected) {
                                selectedRef = action.placeRef
                            }
                        },
                    )
                }
            }
        }

        val canvas = compose.onNodeWithTag("facility-radar-map-canvas").performScrollTo().assertIsDisplayed()
        val firstMarker = compose.onNodeWithTag("facility-radar-marker-${firstDot.placeRef}").assertIsDisplayed()
        val secondMarker = compose.onNodeWithTag("facility-radar-marker-${secondDot.placeRef}").assertIsDisplayed()

        val canvasBounds = canvas.getUnclippedBoundsInRoot()
        val firstBounds = firstMarker.getUnclippedBoundsInRoot()
        val secondBounds = secondMarker.getUnclippedBoundsInRoot()
        assertTrue("近邻雷达点宽度不足 48dp", firstBounds.width >= 48.dp && secondBounds.width >= 48.dp)
        assertTrue("近邻雷达点高度不足 48dp", firstBounds.height >= 48.dp && secondBounds.height >= 48.dp)
        val firstCenterX = firstBounds.left + firstBounds.width / 2
        val firstCenterY = firstBounds.top + firstBounds.height / 2
        val secondCenterX = secondBounds.left + secondBounds.width / 2
        val secondCenterY = secondBounds.top + secondBounds.height / 2
        assertTrue(
            "测试用例前提：两点在 320dp 屏上热区应有重叠（中心距 < 24dp），实际=${abs((secondCenterX - firstCenterX).value)}dp",
            abs((secondCenterX - firstCenterX).value) < 24f,
        )

        val firstLocalPx = with(compose.density) {
            Offset((firstCenterX - canvasBounds.left).toPx(), (firstCenterY - canvasBounds.top).toPx())
        }
        val secondLocalPx = with(compose.density) {
            Offset((secondCenterX - canvasBounds.left).toPx(), (secondCenterY - canvasBounds.top).toPx())
        }

        canvas.performTouchInput { click(firstLocalPx) }
        compose.waitForIdle()
        firstMarker.assertIsSelected()

        canvas.performTouchInput { click(secondLocalPx) }
        compose.waitForIdle()
        secondMarker.assertIsSelected()

        firstMarker.performSemanticsAction(SemanticsActions.OnClick)
        compose.waitForIdle()
        firstMarker.assertIsSelected()

        assertEquals(
            listOf(
                FacilityRadarUiAction.FacilitySelected(firstDot.placeRef),
                FacilityRadarUiAction.FacilitySelected(secondDot.placeRef),
                FacilityRadarUiAction.FacilitySelected(firstDot.placeRef),
            ),
            actions,
        )
    }

    private fun reduceFilterAction(
        catalogState: FacilityRadarUiState,
        current: FacilityRadarUiState,
        action: FacilityRadarUiAction,
    ): FacilityRadarUiState {
        val nextQuery = if (action is FacilityRadarUiAction.QueryChanged) action.value else current.query
        val nextType = if (action is FacilityRadarUiAction.TypeFilterSelected) action.typeKey else current.selectedType
        val nextCap = if (action is FacilityRadarUiAction.CapabilityFilterSelected) action.capability else current.selectedCapability
        val trimmed = nextQuery.trim()
        val typeLabel = nextType?.let { key -> catalogState.availableTypes.firstOrNull { it.first == key }?.second }
        val capLabel = nextCap?.let { key -> catalogState.availableCapabilities.firstOrNull { it.first == key }?.second }
        val filtered = catalogState.entries.filter { entry ->
            val queryMatches = trimmed.isEmpty() ||
                entry.name.contains(trimmed, ignoreCase = true) ||
                entry.locationLabel.contains(trimmed, ignoreCase = true) ||
                entry.typeLabel.contains(trimmed, ignoreCase = true)
            val typeMatches = typeLabel == null || entry.typeLabel == typeLabel
            val capMatches = capLabel == null || capLabel in entry.capabilityLabels
            queryMatches && typeMatches && capMatches
        }
        return current.copy(
            query = nextQuery,
            selectedType = nextType,
            selectedCapability = nextCap,
            entries = filtered,
            selectedPlaceRef = filtered.firstOrNull()?.placeRef,
            detail = if (filtered.isEmpty()) null else catalogState.detail,
        )
    }
}
