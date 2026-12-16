package cn.edu.haut.campus.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import cn.edu.haut.campus.core.designsystem.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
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
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N-02e 设置二级页全集 Roborazzi 截图测试矩阵（21 张新增基线）：
 * 覆盖网络、主题、数据、更新、云账号、快递、专注、内容包（含 UCR-003 Unsupported 与签名详情）
 * 在浅色 / 深色 / 200% 字号 / Liquid Glass 下的视觉一致性。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class SettingsSecondaryPagesRoborazziTest {

    @get:Rule
    val composeRule = createComposeRule()

    // --- 1. 网络与更新线路 ---

    @Test
    fun network_light() = captureSection(darkTheme = false, fontScale = 1f) {
        NetworkProxyAndCloudConfigSection(
            proxyConfig = SettingsNetworkPreviewFixtures.richContent.prefs.networkProxyConfig,
            onSaveProxyConfig = {},
            onResetProxyConfig = {},
            matrix = SettingsNetworkPreviewFixtures.richContent.matrix
        )
    }

    @Test
    fun network_dark() = captureSection(darkTheme = true, fontScale = 1f) {
        NetworkProxyAndCloudConfigSection(
            proxyConfig = SettingsNetworkPreviewFixtures.richContent.prefs.networkProxyConfig,
            onSaveProxyConfig = {},
            onResetProxyConfig = {},
            matrix = SettingsNetworkPreviewFixtures.richContent.matrix
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun network_font200() = captureSection(darkTheme = false, fontScale = 2f) {
        NetworkProxyAndCloudConfigSection(
            proxyConfig = SettingsNetworkPreviewFixtures.richCustomProxy.prefs.networkProxyConfig,
            onSaveProxyConfig = {},
            onResetProxyConfig = {},
            matrix = SettingsNetworkPreviewFixtures.richCustomProxy.matrix
        )
    }

    // --- 2. 主题与外观 ---

    @Test
    fun theme_hautBlue_light() = captureSection(darkTheme = false, fontScale = 1f) {
        ThemePaletteSectionPreview(SettingsThemePreviewFixtures.richHautBlue)
    }

    @Test
    fun theme_liquidGlass_dark() = captureSection(
        darkTheme = true,
        fontScale = 1f,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    ) {
        ThemePaletteSectionPreview(SettingsThemePreviewFixtures.richLiquidGlass)
    }

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun theme_font200() = captureSection(darkTheme = false, fontScale = 2f) {
        ThemePaletteSectionPreview(SettingsThemePreviewFixtures.richHautBlue)
    }

    // --- 3. 外观、隐私与数据 ---

    @Test
    fun data_light() = captureSection(darkTheme = false, fontScale = 1f) {
        SettingsDataSectionContent(
            state = SettingsDataPreviewFixtures.richContent,
            actions = SettingsDataPreviewFixtures.previewNoOpActions,
            onBack = null,
            isHautCampus = true,
            onFeedback = {},
            onRefreshWidgets = {}
        )
    }

    @Test
    fun data_dark() = captureSection(darkTheme = true, fontScale = 1f) {
        SettingsDataSectionContent(
            state = SettingsDataPreviewFixtures.richContent,
            actions = SettingsDataPreviewFixtures.previewNoOpActions,
            onBack = null,
            isHautCampus = true,
            onFeedback = {},
            onRefreshWidgets = {}
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun data_font200() = captureSection(darkTheme = false, fontScale = 2f) {
        SettingsDataSectionContent(
            state = SettingsDataPreviewFixtures.richContent,
            actions = SettingsDataPreviewFixtures.previewNoOpActions,
            onBack = null,
            isHautCampus = true,
            onFeedback = {},
            onRefreshWidgets = {}
        )
    }

    // --- 4. 版本更新 ---

    @Test
    fun update_rich_dark() = captureSection(darkTheme = true, fontScale = 1f) {
        SettingsUpdateSectionContent(
            state = SettingsUpdatePreviewFixtures.richDownloading,
            onAction = {}
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun update_rich_font200() = captureSection(darkTheme = false, fontScale = 2f) {
        SettingsUpdateSectionContent(
            state = SettingsUpdatePreviewFixtures.richContent,
            onAction = {}
        )
    }

    // --- 5. 云账号与扩展 ---

    @Test
    fun cloud_bound_light() = captureFullScreen(darkTheme = false, fontScale = 1f) {
        XPeachCloudAccountScreenContent(
            state = XPeachCloudPreviewFixtures.richBoundContent,
            actions = XPeachCloudPreviewFixtures.previewNoOpActions,
            profileGeneration = 1L,
            cloudGeneration = 1L,
            onBack = {}
        )
    }

    @Test
    fun cloud_bound_dark() = captureFullScreen(darkTheme = true, fontScale = 1f) {
        XPeachCloudAccountScreenContent(
            state = XPeachCloudPreviewFixtures.richBoundContent,
            actions = XPeachCloudPreviewFixtures.previewNoOpActions,
            profileGeneration = 1L,
            cloudGeneration = 1L,
            onBack = {}
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun cloud_bound_font200() = captureFullScreen(darkTheme = false, fontScale = 2f) {
        XPeachCloudAccountScreenContent(
            state = XPeachCloudPreviewFixtures.richBoundContent,
            actions = XPeachCloudPreviewFixtures.previewNoOpActions,
            profileGeneration = 1L,
            cloudGeneration = 1L,
            onBack = {}
        )
    }

    // --- 6. 快递聚合页 ---

    @Test
    fun parcel_list_light() = captureFullScreen(darkTheme = false, fontScale = 1f) {
        ParcelHubScreenContent(
            state = ParcelHubPreviewFixtures.richContent,
            displayZone = java.time.ZoneId.of("Asia/Shanghai"),
            actions = ParcelHubPreviewFixtures.previewNoOpActions,
            onBack = {}
        )
    }

    @Test
    fun parcel_list_dark() = captureFullScreen(darkTheme = true, fontScale = 1f) {
        ParcelHubScreenContent(
            state = ParcelHubPreviewFixtures.richContent,
            displayZone = java.time.ZoneId.of("Asia/Shanghai"),
            actions = ParcelHubPreviewFixtures.previewNoOpActions,
            onBack = {}
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun parcel_list_font200() = captureFullScreen(darkTheme = false, fontScale = 2f) {
        ParcelHubScreenContent(
            state = ParcelHubPreviewFixtures.richContent,
            displayZone = java.time.ZoneId.of("Asia/Shanghai"),
            actions = ParcelHubPreviewFixtures.previewNoOpActions,
            onBack = {}
        )
    }

    // --- 7. 自习专注页 ---

    @Test
    fun focus_running_dark() = captureFullScreen(darkTheme = true, fontScale = 1f) {
        StudyFocusScreenContent(
            state = StudyFocusPreviewFixtures.richRunning,
            onBack = {},
            onAction = {}
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun focus_font200() = captureFullScreen(darkTheme = false, fontScale = 2f) {
        StudyFocusScreenContent(
            state = StudyFocusPreviewFixtures.richContent,
            onBack = {},
            onAction = {}
        )
    }

    // --- 8. 内容包目录（含 UCR-003 Unsupported 态与签名详情 ProvenanceBadge） ---

    @Test
    fun contentPack_unsupported_light() = captureFullScreen(darkTheme = false, fontScale = 1f) {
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
    }

    @Test
    fun contentPack_signedDetail_dark() = captureFullScreen(darkTheme = true, fontScale = 1f) {
        ContentPackCatalogScreen(
            model = ContentPackCatalogPreviewFixtures.onlineSnapshot,
            content = ContentPackCatalogPreviewFixtures.signedContent,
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

    private fun captureSection(
        darkTheme: Boolean,
        fontScale: Float,
        uiDesignStyleKey: String = UiDesignStyle.FLUTTER_M3.key,
        themePaletteKey: String = PresetThemePalette.HAUT_BLUE.key,
        content: @Composable () -> Unit
    ) {
        captureFullScreen(
            darkTheme = darkTheme,
            fontScale = fontScale,
            uiDesignStyleKey = uiDesignStyleKey,
            themePaletteKey = themePaletteKey
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.SectionGap)
            ) {
                content()
            }
        }
    }

    private fun captureFullScreen(
        darkTheme: Boolean,
        fontScale: Float,
        uiDesignStyleKey: String = UiDesignStyle.FLUTTER_M3.key,
        themePaletteKey: String = PresetThemePalette.HAUT_BLUE.key,
        content: @Composable () -> Unit
    ) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CampusPreviewHarness(
                darkTheme = darkTheme,
                fontScale = fontScale,
                reduceMotion = true,
                uiDesignStyleKey = uiDesignStyleKey,
                themePaletteKey = themePaletteKey
            ) {
                content()
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onRoot().captureRoboImage()
    }

    private companion object {
        const val FONT_200_QUALIFIERS = "w393dp-h1600dp-440dpi"
    }
}

@Composable
private fun ThemePaletteSectionPreview(
    state: cn.edu.haut.campus.feature.settings.root.theme.state.SettingsThemeUiState
) {
    ThemePaletteAndCardLayoutSection(
        prefs = state.prefs,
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
        onResetCardLayout = {},
        matrix = state.matrix
    )
}
