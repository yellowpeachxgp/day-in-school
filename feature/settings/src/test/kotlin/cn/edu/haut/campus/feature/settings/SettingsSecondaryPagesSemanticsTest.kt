package cn.edu.haut.campus.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.feature.settings.cloud.preview.XPeachCloudPreviewFixtures
import cn.edu.haut.campus.feature.settings.cloud.ui.XPeachCloudAccountScreenContent
import cn.edu.haut.campus.feature.settings.contentpack.ContentPackCatalogScreen
import cn.edu.haut.campus.feature.settings.contentpack.preview.ContentPackCatalogPreviewFixtures
import cn.edu.haut.campus.feature.settings.focus.preview.StudyFocusPreviewFixtures
import cn.edu.haut.campus.feature.settings.focus.ui.StudyFocusScreenContent
import cn.edu.haut.campus.feature.settings.parcel.preview.ParcelHubPreviewFixtures
import cn.edu.haut.campus.feature.settings.parcel.ui.ParcelHubScreenContent
import cn.edu.haut.campus.feature.settings.root.data.preview.SettingsDataPreviewFixtures
import cn.edu.haut.campus.feature.settings.root.data.ui.SettingsDataSectionContent
import cn.edu.haut.campus.feature.settings.root.network.preview.SettingsNetworkPreviewFixtures
import cn.edu.haut.campus.feature.settings.root.theme.preview.SettingsThemePreviewFixtures
import cn.edu.haut.campus.feature.settings.root.ui.NetworkProxyAndCloudConfigSection
import cn.edu.haut.campus.feature.settings.root.ui.ThemePaletteAndCardLayoutSection
import cn.edu.haut.campus.feature.settings.root.update.preview.SettingsUpdatePreviewFixtures
import cn.edu.haut.campus.feature.settings.root.update.ui.SettingsUpdateSectionContent
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N-02e 设置二级页全集 Compose 无障碍语义与状态矩阵验证：
 * 1. 验证全部 7 份既有 PreviewFixtures 保留原 11 态符号且不破坏既有约束；
 * 2. 验证 ContentPackCatalogScreen 彻底移除裸英文枚举名、接入 ProvenanceBadge 与 UCR-003 Unsupported 态；
 * 3. 验证原固定小高度按钮（24dp/48dp）升级为 >= 48dp 无障碍触控热区且在 200% 字号下完整可见；
 * 4. 验证全部二级页接入 CampusStateContainer，10 态矩阵真实区分且 Loading 在 ReducedMotion 下收敛。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-440dpi")
class SettingsSecondaryPagesSemanticsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun existingPreviewFixtureMatricesStayIntactWithElevenStates() {
        assertEquals(11, SettingsDataPreviewFixtures.matrixStates.size)
        assertEquals(11, SettingsNetworkPreviewFixtures.matrixStates.size)
        assertEquals(11, SettingsThemePreviewFixtures.matrixStates.size)
        assertEquals(11, SettingsUpdatePreviewFixtures.matrixStates.size)
        assertEquals(11, XPeachCloudPreviewFixtures.matrixStates.size)
        assertEquals(11, ParcelHubPreviewFixtures.matrixStates.size)
        assertEquals(11, StudyFocusPreviewFixtures.matrixStates.size)
        assertEquals(11, ContentPackCatalogPreviewFixtures.stageNViewStates.size)
        assertTrue(XPeachCloudPreviewFixtures.offline.cloudUnlinkNeedsVerification)
    }

    @Test
    fun contentPackCatalogEliminatesRawEnumNamesAndRendersProvenanceBadgeAndUnsupportedState() {
        val mockVerifiedContent = ContentPackCatalogPreviewFixtures.signedContent.copy(
            provenance = ContentPackCatalogPreviewFixtures.signedContent.provenance.copy(
                trust = VerificationLevel.MOCK_TESTED
            )
        )
        var showUnsupported by mutableStateOf(true)
        var showMockDetail by mutableStateOf(false)

        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                if (showUnsupported) {
                    ContentPackCatalogScreen(
                        model = ContentPackCatalogPreviewFixtures.unsupportedSnapshot,
                        content = null,
                        busy = false,
                        notice = null,
                        installsEnabled = true,
                        onBack = {},
                        onRefresh = {},
                        onNext = {},
                        onInstall = {},
                        onOpen = {}
                    )
                } else {
                    ContentPackCatalogScreen(
                        model = ContentPackCatalogPreviewFixtures.onlineSnapshot,
                        content = if (showMockDetail) mockVerifiedContent else ContentPackCatalogPreviewFixtures.signedContent,
                        busy = false,
                        notice = null,
                        installsEnabled = true,
                        onBack = {},
                        onRefresh = {},
                        onNext = {},
                        onInstall = {},
                        onOpen = {}
                    )
                }
            }
        }

        // UCR-003 Unsupported 态呈现 CampusStateView + 中文提示 + >= 48dp 返回键
        composeRule.onNodeWithTag("campus_state_unsupported").assertIsDisplayed()
        composeRule.onNodeWithText("当前云端暂未启用内容包目录").assertIsDisplayed()
        composeRule.onNodeWithText("返回")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinTouchTarget)
            .assertWidthIsAtLeast(TouchTargetTokens.MinTouchTarget)

        // 切到 UNVERIFIED 签名内容详情：ProvenanceBadge 与精确「内容未核验」并存，无裸英文枚举名
        showUnsupported = false
        composeRule.waitForIdle()
        composeRule.onNodeWithText("未经核验").assertIsDisplayed()
        composeRule.onNodeWithText("内容未核验").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("UNVERIFIED", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("内容证据", substring = true).fetchSemanticsNodes().isEmpty())

        // 切到 MOCK_TESTED：渲染 ProvenanceBadge("模拟演练")，绝不出现裸 MOCK_TESTED
        showMockDetail = true
        composeRule.waitForIdle()
        composeRule.onNodeWithText("模拟演练").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("MOCK_TESTED", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("内容证据", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun updateAndNetworkActionButtonsEnforce48dpTouchTargetsAt200PercentFontScale() {
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(SpacingTokens.PageHorizontal)
                ) {
                    SettingsUpdateSectionContent(
                        state = SettingsUpdatePreviewFixtures.richContent,
                        onAction = {}
                    )
                    NetworkProxyAndCloudConfigSection(
                        proxyConfig = SettingsNetworkPreviewFixtures.richCustomProxy.prefs.networkProxyConfig,
                        onSaveProxyConfig = {},
                        onResetProxyConfig = {},
                        matrix = SettingsUiMatrix.Content
                    )
                }
            }
        }

        // 原 24.dp 固定高度的「查看更新日志」与更新主次按钮在 200% 字号下均 >= 48dp
        composeRule.onNodeWithText("查看更新日志")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinTouchTarget)
        composeRule.onNodeWithText("检查更新")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinTouchTarget)
        composeRule.onNodeWithText("下载新版本")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinTouchTarget)

        // 原 48.dp 固定高度的「保存」与网络底部按钮在 200% 字号下均 >= 48dp 且完整显示
        composeRule.onNodeWithText("保存")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinTouchTarget)
        composeRule.onNodeWithText("测试连接")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinTouchTarget)
        composeRule.onNodeWithText("恢复默认")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinTouchTarget)
    }

    @Test
    fun themeAndDataSectionsSupport200PercentFontScaleAnd48dpControls() {
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(SpacingTokens.PageHorizontal)
                ) {
                    ThemePaletteAndCardLayoutSection(
                        prefs = SettingsThemePreviewFixtures.richHautBlue.prefs,
                        onSelectThemeMode = {},
                        onSelectUiDesignStyle = {},
                        onApplyCuratedPreset = { _, _, _ -> },
                        onToggleDynamicColor = {},
                        onSelectPalette = { _, _ -> },
                        onSyncDesktopWallpaper = {},
                        onExtractDesktopColors = {},
                        onPickWallpaperImage = {},
                        onUpdateWallpaperParams = { _, _, _ -> },
                        onResetWallpaperParams = {},
                        onClearWallpaper = {},
                        onUpdateCardLayout = { _, _, _ -> },
                        onResetCardLayout = {}
                    )
                    SettingsDataSectionContent(
                        state = SettingsDataPreviewFixtures.richContent,
                        actions = SettingsDataPreviewFixtures.previewNoOpActions,
                        onBack = null,
                        isHautCampus = true,
                        onFeedback = {},
                        onRefreshWidgets = {}
                    )
                }
            }
        }

        // 展开调色盘验证「应用配色」按钮 >= 48dp
        composeRule.onNodeWithText("调色盘")
            .performScrollTo()
            .assertHeightIsAtLeast(TouchTargetTokens.MinTouchTarget)
            .performClick()
        composeRule.onNodeWithText("应用配色")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinTouchTarget)

        // 数据分区底部双按钮在 200% 字号下 >= 48dp 且完整展示
        composeRule.onNodeWithText("重新进入引导页")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinTouchTarget)
        composeRule.onNodeWithText("清除个人数据")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(TouchTargetTokens.MinTouchTarget)
    }

    @Test
    fun fullScreenSecondaryPagesExpose48dpBackButtonHeadingsAndStateMatrixDistinction() {
        var pageIndex by mutableStateOf(0)
        var matrix by mutableStateOf(SettingsUiMatrix.Loading)

        composeRule.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                when (pageIndex) {
                    0 -> StudyFocusScreenContent(
                        state = StudyFocusPreviewFixtures.richContent.copy(matrix = matrix),
                        onBack = {},
                        onAction = {}
                    )
                    1 -> XPeachCloudAccountScreenContent(
                        state = XPeachCloudPreviewFixtures.richBoundContent.copy(matrix = matrix),
                        actions = XPeachCloudPreviewFixtures.previewNoOpActions,
                        profileGeneration = 1L,
                        cloudGeneration = 1L,
                        onBack = {}
                    )
                    else -> ParcelHubScreenContent(
                        state = ParcelHubPreviewFixtures.richContent.copy(matrix = matrix),
                        actions = ParcelHubPreviewFixtures.previewNoOpActions,
                        onBack = {}
                    )
                }
            }
        }

        for (idx in 0..2) {
            pageIndex = idx
            matrix = SettingsUiMatrix.Loading
            composeRule.waitForIdle()

            // TopBar 始终保留且返回按钮 >= 48dp
            composeRule.onNodeWithContentDescription("返回")
                .assertIsDisplayed()
                .assertWidthIsAtLeast(TouchTargetTokens.MinTouchTarget)
                .assertHeightIsAtLeast(TouchTargetTokens.MinTouchTarget)
            // Loading 态真实呈现 CampusStateView 确定性进度，不挂起 looper
            composeRule.onNodeWithTag("campus_state_loading").assertIsDisplayed()
            composeRule.onNodeWithTag("campus_state_loading_determinate").assertIsDisplayed()

            // Offline 态在顶部叠横幅且保留业务内容可读
            matrix = SettingsUiMatrix.Offline
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("campus_state_offline").assertIsDisplayed()
            composeRule.onNodeWithTag("campus_state_content_container").assertIsDisplayed()

            // 切回 Content 态后存在语义 Heading
            matrix = SettingsUiMatrix.Content
            composeRule.waitForIdle()
            assertTrue(
                composeRule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading))
                    .fetchSemanticsNodes().isNotEmpty()
            )
        }
    }
}
