package cn.edu.haut.campus.feature.importer

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.theme.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
import cn.edu.haut.campus.feature.importer.preview.ImporterPreviewFixtures
import cn.edu.haut.campus.feature.importer.preview.ImporterPreviewHarness
import cn.edu.haut.campus.feature.importer.ui.ImporterUiSnapshot
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N-04b 导入器 Roborazzi 黄金截图基线（15 张）：
 * - 3 大入口 Tab（账号登录 / 网页登录 / 文件导入+差异预览+审计）× 浅色 / 深色 / 200% 字号 = 9 张；
 * - 6 张核心状态矩阵与主题兼容截图（Loading 静态减动效、Empty、Error 深色、Partial 叠主内容、Offline 深色叠内容、Unsupported Liquid Glass 200%）。
 *
 * 所有基线仅在 `<devbox>` Linux 经 `tools/roborazzi/devbox-record` 录制。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class ImporterScreenRoborazziTest {

    @get:Rule
    val composeRule = createComposeRule()

    // --- 1. Tab 0：账号登录（浅色 / 深色 / 200% 字号） ---

    @Test
    @Config(sdk = [36], qualifiers = TALL_STANDARD_QUALIFIERS)
    fun accountLogin_light() = captureImporter(
        snapshot = ImporterPreviewFixtures.accountLoginContent,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = TALL_STANDARD_QUALIFIERS)
    fun accountLogin_dark() = captureImporter(
        snapshot = ImporterPreviewFixtures.accountLoginContent,
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun accountLogin_font200() = captureImporter(
        snapshot = ImporterPreviewFixtures.accountLoginContent,
        darkTheme = false,
        fontScale = 2f
    )

    // --- 2. Tab 1：网页登录（浅色 / 深色 / 200% 字号） ---

    @Test
    @Config(sdk = [36], qualifiers = WEB_STANDARD_QUALIFIERS)
    fun webLogin_light() = captureImporter(
        snapshot = ImporterPreviewFixtures.webLoginContent,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = WEB_STANDARD_QUALIFIERS)
    fun webLogin_dark() = captureImporter(
        snapshot = ImporterPreviewFixtures.webLoginContent,
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun webLogin_font200() = captureImporter(
        snapshot = ImporterPreviewFixtures.webLoginContent,
        darkTheme = false,
        fontScale = 2f
    )

    // --- 3. Tab 2：文件导入 + 差异预览与冲突确认 + 审计（浅色 / 深色 / 200% 字号） ---

    @Test
    @Config(sdk = [36], qualifiers = DIFF_STANDARD_QUALIFIERS)
    fun fileImportDiffPreview_light() = captureImporter(
        snapshot = ImporterPreviewFixtures.fileImportWithDiffPreview,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = DIFF_STANDARD_QUALIFIERS)
    fun fileImportDiffPreview_dark() = captureImporter(
        snapshot = ImporterPreviewFixtures.fileImportWithDiffPreview,
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = DIFF_FONT_200_QUALIFIERS)
    fun fileImportDiffPreview_font200() = captureImporter(
        snapshot = ImporterPreviewFixtures.fileImportWithDiffPreview,
        darkTheme = false,
        fontScale = 2f
    )

    // --- 4. 状态矩阵与主题兼容（Loading / Empty / Error / Partial / Offline / Unsupported Liquid Glass） ---

    @Test
    fun stateLoading_light() = captureImporter(
        snapshot = ImporterPreviewFixtures.accountLoginContent,
        viewState = ImporterPreviewFixtures.stageNViewStates.getValue("loading"),
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    fun stateEmpty_light() = captureImporter(
        snapshot = ImporterPreviewFixtures.accountLoginContent,
        viewState = ImporterPreviewFixtures.stageNViewStates.getValue("empty"),
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    fun stateErrorRetryable_dark() = captureImporter(
        snapshot = ImporterPreviewFixtures.accountLoginContent,
        viewState = ImporterPreviewFixtures.stageNViewStates.getValue("error_retryable"),
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = TALL_STANDARD_QUALIFIERS)
    fun statePartialBanner_light() = captureImporter(
        snapshot = ImporterPreviewFixtures.accountLoginContent,
        viewState = ImporterPreviewFixtures.stageNViewStates.getValue("partial"),
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = DIFF_STANDARD_QUALIFIERS)
    fun stateOfflineBanner_dark() = captureImporter(
        snapshot = ImporterPreviewFixtures.completedImportContent,
        viewState = ImporterPreviewFixtures.stageNViewStates.getValue("offline"),
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], qualifiers = STATE_FONT_200_QUALIFIERS)
    fun stateUnsupportedLiquidGlass_font200() = captureImporter(
        snapshot = ImporterPreviewFixtures.fileImportWithDiffPreview,
        viewState = ImporterPreviewFixtures.stageNViewStates.getValue("unsupported"),
        darkTheme = false,
        fontScale = 2f,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    )

    private fun captureImporter(
        snapshot: ImporterUiSnapshot,
        viewState: CampusViewState = CampusViewState.Content,
        darkTheme: Boolean,
        fontScale: Float,
        reduceMotion: Boolean = true,
        uiDesignStyleKey: String = UiDesignStyle.FLUTTER_M3.key,
        themePaletteKey: String = PresetThemePalette.HAUT_BLUE.key
    ) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            ImporterPreviewHarness(
                snapshot = snapshot,
                viewState = viewState,
                darkTheme = darkTheme,
                fontScale = fontScale,
                reduceMotion = reduceMotion,
                uiDesignStyleKey = uiDesignStyleKey,
                themePaletteKey = themePaletteKey
            )
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onRoot().captureRoboImage()
    }

    private companion object {
        const val WEB_STANDARD_QUALIFIERS = "w393dp-h980dp-440dpi"
        const val TALL_STANDARD_QUALIFIERS = "w393dp-h1220dp-440dpi"
        const val DIFF_STANDARD_QUALIFIERS = "w393dp-h1480dp-440dpi"
        const val STATE_FONT_200_QUALIFIERS = "w393dp-h1280dp-440dpi"
        const val FONT_200_QUALIFIERS = "w393dp-h1880dp-440dpi"
        const val DIFF_FONT_200_QUALIFIERS = "w393dp-h2400dp-440dpi"
    }
}
