package cn.edu.haut.campus.feature.settings.root.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.height
import cn.edu.haut.campus.core.designsystem.HautCampusTheme
import cn.edu.haut.campus.core.designsystem.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.feature.settings.SettingsRootScaffold
import cn.edu.haut.campus.feature.settings.root.home.preview.SettingsHomePreviewFixtures
import cn.edu.haut.campus.feature.settings.root.home.state.SettingsHomeUiAction
import cn.edu.haut.campus.feature.settings.root.home.state.SettingsHomeUiState
import cn.edu.haut.campus.feature.settings.root.home.ui.SettingsHomeSectionContent
import cn.edu.haut.campus.feature.settings.root.ui.SyncHistoryDialog
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N-02s Compose 语义与无障碍测试：
 * 1. `SettingsRootScaffold` 根背景透传、底部悬浮 Dock 避让与 48dp TopBar 触控区；
 * 2. `SettingsHomeSectionContent` 完整消费 `state.matrix` 10 态（含 ReducedMotion 静态加载）；
 * 3. `fontScale >= 1.5f` 下档案切换卡、学业指标与快捷服务网格自动降单列；
 * 4. 全部服务入口行 `>= 48dp` 触控区、`heading()` 语义与合并 `contentDescription`；
 * 5. `SyncHistoryDialog` 与编辑资料弹窗的 `dialogSurfaceColor`、`ProvenanceBadge` 与空态语义。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class SettingsRootHomeSemanticsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun rootScaffoldUsesPageContainerBackgroundDockClearanceAnd48dpActions() {
        var styleKey by mutableStateOf(UiDesignStyle.FLUTTER_M3.key)
        var showSettings by mutableStateOf(false)
        var feedback by mutableStateOf<String?>("同步已完成，本机课表已更新")
        var observedPageBg = Color.Unspecified
        var observedSchemeBg = Color.Unspecified
        var historyClicks = 0
        var syncClicks = 0

        composeRule.setContent {
            HautCampusTheme(
                darkTheme = false,
                themeMode = "LIGHT",
                uiDesignStyleKey = styleKey,
                themePaletteKey = PresetThemePalette.HAUT_BLUE.key,
                userReducedMotion = true
            ) {
                observedPageBg = XPeachTheme.pageContainerBackground
                observedSchemeBg = MaterialTheme.colorScheme.background
                SettingsRootScaffold(
                    showSystemSettingsMenu = showSettings,
                    hasExternalBack = false,
                    activeSchoolName = "河南工业大学",
                    activeProfileLabel = "示例档案",
                    versionText = "0.21.0",
                    teachingWeek = 5,
                    feedbackText = feedback,
                    onNavigateBack = { showSettings = false },
                    onOpenSystemSettings = { showSettings = true },
                    onNavigateToImporter = { syncClicks += 1 },
                    onShowImportHistory = { historyClicks += 1 },
                    onDismissFeedback = { feedback = null },
                    profileHomeContent = { Text("主页占位内容") },
                    systemSettingsContent = { Text("系统设置占位内容") }
                )
            }
        }

        composeRule.waitForIdle()
        assertEquals(observedSchemeBg, observedPageBg)

        // 柔性底幕与液态风格下根背景必须透明，禁止遮盖外层柔光底幕
        styleKey = UiDesignStyle.FRESH_BREEZE.key
        composeRule.waitForIdle()
        assertEquals(Color.Transparent, observedPageBg)

        styleKey = UiDesignStyle.LIQUID_GLASS.key
        composeRule.waitForIdle()
        assertEquals(Color.Transparent, observedPageBg)

        // TopBar 按钮满足 >= 48dp 与 Role.Button
        composeRule.onNodeWithTag("settings_root_sync_button")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            .performClick()
        assertEquals(1, syncClicks)

        // 反馈横幅关闭按钮 >= 48dp 且可关闭
        composeRule.onNodeWithTag("settings_root_feedback_dismiss")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_root_feedback_card").assertDoesNotExist()

        // 底部悬浮 Dock 避让留白 >= FloatingDockClearance (96dp)
        val clearanceHeight = composeRule.onNodeWithTag("settings_root_bottom_clearance")
            .performScrollTo()
            .getUnclippedBoundsInRoot().height
        assertTrue(
            "Bottom clearance must be >= ${SpacingTokens.FloatingDockClearance}, actual=$clearanceHeight",
            clearanceHeight >= SpacingTokens.FloatingDockClearance
        )

        // 切换到「设置」二级页后返回与同步记录按钮均 >= 48dp
        composeRule.onNodeWithTag("settings_root_settings_button")
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("系统设置占位内容").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_root_back_button")
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        composeRule.onNodeWithTag("settings_root_history_button")
            .assertWidthIsAtLeast(TouchTargetTokens.MinInteractive)
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()
        assertEquals(1, historyClicks)
    }

    @Test
    fun settingsHomeConsumesAllTenMatrixStatesViaCampusStateContainer() {
        var currentState by mutableStateOf(SettingsHomePreviewFixtures.richLoading)
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(SpacingTokens.Xl)
                ) {
                    SettingsHomeSectionContent(
                        state = currentState,
                        activeSchool = SchoolDirectory.hautProfile(),
                        onAction = {},
                        onNavigateToImporter = {},
                        onNavigateToElectricity = {},
                        onNavigateToLibraryCatalog = {},
                        onNavigateToLibrarySeats = {},
                        onNavigateToCloudSeatBooking = {},
                        onNavigateToFocus = {},
                        onNavigateToEmptyClassrooms = {},
                        onNavigateToCommunity = {},
                        onNavigateToCompetitions = {},
                        onNavigateToFeedbackChannels = {},
                        onNavigateToMoments = {},
                        onNavigateToSchoolCenter = {},
                        onNavigateToParcelHub = {},
                        onNavigateToXpeachCloud = {},
                        onNavigateToAutomation = {},
                        onNavigateToAiService = {},
                        onNavigateToKnowledgeQa = {},
                        onNavigateToInbox = {},
                        onNavigateToGlobalSearch = {},
                        onNavigateToDorm = {},
                        onNavigateToTeamTime = {},
                        onNavigateToOpportunities = {},
                        onNavigateToProcedures = {},
                        onNavigateToFacilityRadar = {},
                        onShowImportHistory = {},
                        referenceDate = SettingsHomePreviewFixtures.fixedReferenceDate
                    )
                }
            }
        }

        // 1. Loading（ReducedMotion 静态加载，不卡死 Looper）
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_loading").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_loading_reduced_motion").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_home_account_banner").assertDoesNotExist()

        // 2. Content
        currentState = SettingsHomePreviewFixtures.richContent
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_content_container").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_home_account_banner").assertIsDisplayed()

        // 3. Partial / Stale / Offline(有缓存) 顶部叠横幅且保留主内容
        listOf(
            SettingsHomePreviewFixtures.richPartial to "campus_state_partial",
            SettingsHomePreviewFixtures.richStale to "campus_state_stale",
            SettingsHomePreviewFixtures.richOfflineCached to "campus_state_offline"
        ).forEach { (state, tag) ->
            currentState = state
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(tag).assertIsDisplayed()
            composeRule.onNodeWithTag("settings_home_account_banner").assertExists()
        }

        // 4. Empty / Error(可重试 & 不可重试) / NeedsPermission / NeedsLogin / Offline(无缓存) / Unsupported 完整替换态
        listOf(
            SettingsHomePreviewFixtures.richEmpty to "campus_state_empty",
            SettingsHomePreviewFixtures.richErrorRetryable to "campus_state_error",
            SettingsHomePreviewFixtures.richErrorTerminal to "campus_state_error",
            SettingsHomePreviewFixtures.richNeedsPermission to "campus_state_needs_permission",
            SettingsHomePreviewFixtures.richNeedsLogin to "campus_state_needs_login",
            SettingsHomePreviewFixtures.richOfflineEmpty to "campus_state_offline",
            SettingsHomePreviewFixtures.richUnsupported to "campus_state_unsupported"
        ).forEach { (state, tag) ->
            currentState = state
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(tag).assertIsDisplayed()
            composeRule.onNodeWithTag("settings_home_account_banner").assertDoesNotExist()
        }
    }

    @Test
    fun profileCardAndQuickGridCollapseToSingleColumnAtHighFontScale() {
        var fontScale by mutableStateOf(1f)
        composeRule.setContent {
            CampusPreviewHarness(fontScale = fontScale, reduceMotion = true) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(SpacingTokens.Xl)
                ) {
                    SettingsHomeSectionContent(
                        state = SettingsHomePreviewFixtures.richContent,
                        activeSchool = SchoolDirectory.hautProfile(),
                        onAction = {},
                        onNavigateToImporter = {},
                        onNavigateToElectricity = {},
                        onNavigateToLibraryCatalog = {},
                        onNavigateToLibrarySeats = {},
                        onNavigateToCloudSeatBooking = {},
                        onNavigateToFocus = {},
                        onNavigateToEmptyClassrooms = {},
                        onNavigateToCommunity = {},
                        onNavigateToCompetitions = {},
                        onNavigateToFeedbackChannels = {},
                        onNavigateToMoments = {},
                        onNavigateToSchoolCenter = {},
                        onNavigateToParcelHub = {},
                        onNavigateToXpeachCloud = {},
                        onNavigateToAutomation = {},
                        onNavigateToAiService = {},
                        onNavigateToKnowledgeQa = {},
                        onNavigateToInbox = {},
                        onNavigateToGlobalSearch = {},
                        onNavigateToDorm = {},
                        onNavigateToTeamTime = {},
                        onNavigateToOpportunities = {},
                        onNavigateToProcedures = {},
                        onNavigateToFacilityRadar = {},
                        onShowImportHistory = {},
                        referenceDate = SettingsHomePreviewFixtures.fixedReferenceDate
                    )
                }
            }
        }

        // 100% 字号：档案横向操作条 + 指标四列 + 快捷网格双列
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_home_profile_actions_row").assertExists()
        composeRule.onNodeWithTag("settings_home_metrics_row").assertExists()
        composeRule.onNodeWithTag("settings_home_quick_grid_two_column").assertExists()
        val parcelBounds100 = composeRule.onNodeWithTag("settings_home_quick_tile_parcel")
            .performScrollTo()
            .getUnclippedBoundsInRoot()
        val utilityBounds100 = composeRule.onNodeWithTag("settings_home_quick_tile_utility")
            .performScrollTo()
            .getUnclippedBoundsInRoot()
        assertTrue(
            "Expected 2-column quick grid at 100%, parcel=$parcelBounds100 utility=$utilityBounds100",
            parcelBounds100.right <= utilityBounds100.left
        )

        // 200% 字号（>= 1.5f）：档案切换卡、指标与快捷网格全部自动降为单列
        fontScale = 2f
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_home_profile_actions_stacked").assertExists()
        composeRule.onNodeWithTag("settings_home_metrics_single_column").assertExists()
        composeRule.onNodeWithTag("settings_home_quick_grid_single_column").assertExists()

        listOf(
            "settings_home_switch_school_button",
            "settings_home_edit_profile_button",
            "settings_home_sync_button"
        ).forEach { tag ->
            composeRule.onNodeWithTag(tag)
                .performScrollTo()
                .assertIsDisplayed()
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        }

        // 同一滚动位置下同时读取两张卡片的坐标，验证 200% 字号下严格单列纵向堆叠
        composeRule.onNodeWithTag("settings_home_quick_tile_utility")
            .performScrollTo()
            .assertIsDisplayed()
        val parcelBounds200 = composeRule.onNodeWithTag("settings_home_quick_tile_parcel")
            .getUnclippedBoundsInRoot()
        val utilityBounds200 = composeRule.onNodeWithTag("settings_home_quick_tile_utility")
            .getUnclippedBoundsInRoot()
        assertEquals(parcelBounds200.left, utilityBounds200.left)
        assertEquals(parcelBounds200.right, utilityBounds200.right)
        assertTrue(
            "Expected single-column stacked quick grid at 200%, parcel=$parcelBounds200 utility=$utilityBounds200",
            utilityBounds200.top >= parcelBounds200.bottom
        )
    }

    @Test
    fun allServiceRowsAndQuickTilesHave48dpTargetsHeadingsAndSemantics() {
        val clickedIds = mutableListOf<String>()
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(SpacingTokens.Xl)
                ) {
                    SettingsHomeSectionContent(
                        state = SettingsHomePreviewFixtures.richContent,
                        activeSchool = SchoolDirectory.hautProfile(),
                        onAction = {},
                        onNavigateToImporter = {},
                        onNavigateToElectricity = { clickedIds += "utility" },
                        onNavigateToLibraryCatalog = {},
                        onNavigateToLibrarySeats = {},
                        onNavigateToCloudSeatBooking = { clickedIds += "library" },
                        onNavigateToFocus = { clickedIds += "focus" },
                        onNavigateToEmptyClassrooms = {},
                        onNavigateToCommunity = { clickedIds += "community" },
                        onNavigateToCompetitions = { clickedIds += "competitions" },
                        onNavigateToFeedbackChannels = { clickedIds += "feedback" },
                        onNavigateToMoments = { clickedIds += "moments" },
                        onNavigateToSchoolCenter = { clickedIds += "school_center" },
                        onNavigateToParcelHub = { clickedIds += "parcel" },
                        onNavigateToXpeachCloud = { clickedIds += "cloud_account" },
                        onNavigateToAutomation = { clickedIds += "automation" },
                        onNavigateToAiService = { clickedIds += "ai_service" },
                        onNavigateToKnowledgeQa = { clickedIds += "knowledge_qa" },
                        onNavigateToInbox = { clickedIds += "inbox" },
                        onNavigateToGlobalSearch = { clickedIds += "global_search" },
                        onNavigateToDorm = { clickedIds += "dorm" },
                        onNavigateToTeamTime = { clickedIds += "teamtime" },
                        onNavigateToOpportunities = { clickedIds += "opportunities" },
                        onNavigateToProcedures = { clickedIds += "procedures" },
                        onNavigateToFacilityRadar = { clickedIds += "facility_radar" },
                        onShowImportHistory = { clickedIds += "sync_history" },
                        referenceDate = SettingsHomePreviewFixtures.fixedReferenceDate
                    )
                }
            }
        }

        // 确认存在多个区块标题 Heading（档案姓名、学业总览、常用服务、4 个服务分组、服务说明）
        val headings = composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
            .fetchSemanticsNodes()
        assertTrue("Expected at least 6 headings on SettingsHome, actual=${headings.size}", headings.size >= 6)

        // 确认学业总览 ProvenanceBadge 正确挂接
        val gpaBadgeDesc = composeRule.onNodeWithTag("settings_home_gpa_provenance_badge")
            .performScrollTo()
            .assertIsDisplayed()
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue(gpaBadgeDesc.contains("官方数据"))

        val expectedQuickTiles = listOf("parcel", "utility", "library", "focus")
        expectedQuickTiles.forEach { id ->
            val node = composeRule.onNodeWithTag("settings_home_quick_tile_$id")
            node.performScrollTo()
                .assertIsDisplayed()
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            val desc = node.fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
            assertTrue("Quick tile $id must provide non-blank contentDescription", desc.isNotBlank())
            node.performClick()
        }

        val expectedRows = listOf(
            "dorm",
            "teamtime",
            "facility_radar",
            "opportunities",
            "procedures",
            "automation",
            "ai_service",
            "knowledge_qa",
            "global_search",
            "inbox",
            "moments",
            "community",
            "feedback",
            "competitions",
            "cloud_account",
            "sync_history"
        )
        expectedRows.forEach { id ->
            val node = composeRule.onNodeWithTag("settings_home_entry_$id")
            node.performScrollTo()
                .assertIsDisplayed()
                .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
            val desc = node.fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
            assertTrue("Service row $id must provide non-blank contentDescription", desc.isNotBlank())
            node.performClick()
        }

        assertEquals(expectedQuickTiles + expectedRows, clickedIds)
    }

    @Test
    fun syncHistoryDialogUsesDialogSurfaceColorShowsProvenanceBadgesAndEmptyState() {
        var audits by mutableStateOf(SettingsHomePreviewFixtures.sampleSyncAudits)
        var dismissed = 0
        var observedDialogAlpha = 0f

        composeRule.setContent {
            HautCampusTheme(
                darkTheme = false,
                themeMode = "LIGHT",
                uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
                themePaletteKey = PresetThemePalette.LIQUID_GLASS.key,
                wallpaperCardAlpha = 0.25f,
                userReducedMotion = true
            ) {
                observedDialogAlpha = XPeachTheme.dialogSurfaceColor.alpha
                SyncHistoryDialog(
                    importAudits = audits,
                    onDismiss = { dismissed += 1 }
                )
            }
        }

        composeRule.waitForIdle()
        assertTrue(
            "dialogSurfaceColor alpha must stay >= 0.56f for readability, actual=$observedDialogAlpha",
            observedDialogAlpha >= 0.56f
        )
        composeRule.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)).assertIsDisplayed()

        // 验证三类来源 ProvenanceBadge（教务官方 / 用户文件导入 / OCR 未经核验）
        val officialDesc = composeRule.onNodeWithTag("sync_history_badge_audit_official_1")
            .performScrollTo()
            .assertIsDisplayed()
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue(officialDesc.contains("官方数据"))

        val csvDesc = composeRule.onNodeWithTag("sync_history_badge_audit_csv_2")
            .performScrollTo()
            .assertIsDisplayed()
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue(csvDesc.contains("用户上报"))

        val ocrDesc = composeRule.onNodeWithTag("sync_history_badge_audit_ocr_3")
            .performScrollTo()
            .assertIsDisplayed()
            .fetchSemanticsNode().config[SemanticsProperties.ContentDescription].joinToString(" ")
        assertTrue(ocrDesc.contains("未经核验"))

        composeRule.onNodeWithTag("sync_history_dialog_close")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()
        assertEquals(1, dismissed)

        // 空记录态走统一 CampusStateView(Empty)
        audits = emptyList()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("campus_state_empty").assertIsDisplayed()
    }

    @Test
    fun editProfileDialogProvides48dpButtonsAndDispatchesSaveAction() {
        val actions = mutableListOf<SettingsHomeUiAction>()
        // 弹窗内含 OutlinedTextField，手动推进帧避免 Robolectric 焦点光标闪烁导致 waitForIdle 超时
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(SpacingTokens.Xl)
                ) {
                    SettingsHomeSectionContent(
                        state = SettingsHomePreviewFixtures.editProfileDialogState,
                        activeSchool = SchoolDirectory.hautProfile(),
                        onAction = { actions += it },
                        onNavigateToImporter = {},
                        onNavigateToElectricity = {},
                        onNavigateToLibraryCatalog = {},
                        onNavigateToLibrarySeats = {},
                        onNavigateToCloudSeatBooking = {},
                        onNavigateToFocus = {},
                        onNavigateToEmptyClassrooms = {},
                        onNavigateToCommunity = {},
                        onNavigateToCompetitions = {},
                        onNavigateToFeedbackChannels = {},
                        onNavigateToMoments = {},
                        onNavigateToSchoolCenter = {},
                        onNavigateToParcelHub = {},
                        onNavigateToXpeachCloud = {},
                        onNavigateToAutomation = {},
                        onNavigateToAiService = {},
                        onNavigateToKnowledgeQa = {},
                        onNavigateToInbox = {},
                        onNavigateToGlobalSearch = {},
                        onNavigateToDorm = {},
                        onNavigateToTeamTime = {},
                        onNavigateToOpportunities = {},
                        onNavigateToProcedures = {},
                        onNavigateToFacilityRadar = {},
                        onShowImportHistory = {},
                        referenceDate = SettingsHomePreviewFixtures.fixedReferenceDate
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeByFrame()

        composeRule.onNodeWithTag("settings_home_edit_profile_dialog").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_home_edit_profile_cancel")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
        composeRule.onNodeWithTag("settings_home_edit_profile_save")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinInteractive)
            .performClick()
        composeRule.mainClock.advanceTimeByFrame()

        assertEquals(1, actions.size)
        assertTrue(actions.single() is SettingsHomeUiAction.SaveStudentProfile)
    }
}
