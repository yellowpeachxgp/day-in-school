package cn.edu.haut.campus.feature.settings.root.theme.preview

import cn.edu.haut.campus.core.model.MotionKit
import cn.edu.haut.campus.core.model.MotionSlot
import cn.edu.haut.campus.core.model.XiaxiaMix
import cn.edu.haut.campus.core.model.XiaxiaSkin
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.designsystem.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.settings.root.theme.state.SettingsThemeUiState
import cn.edu.haut.campus.feature.settings.root.ui.ThemePaletteAndCardLayoutSection
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

/**
 * W0-06c 状态矩阵 fixtures。
 *
 * 覆盖统一矩阵：Loading、Empty、Content、Partial、Stale、可重试/不可重试 Error、
 * NeedsPermission、NeedsLogin、Offline、Unsupported。拆分首阶段保留原渲染分支，
 * 状态标记用于截图与后续 neon 状态语义核对。
 */
object SettingsThemePreviewFixtures {
    val loading = SettingsThemeUiState(matrix = SettingsUiMatrix.Loading)
    val empty = SettingsThemeUiState(matrix = SettingsUiMatrix.Empty)
    val content = SettingsThemeUiState(matrix = SettingsUiMatrix.Content)
    val partial = SettingsThemeUiState(matrix = SettingsUiMatrix.Partial)
    val stale = SettingsThemeUiState(matrix = SettingsUiMatrix.Stale)
    val errorRetryable = SettingsThemeUiState(matrix = SettingsUiMatrix.error(retryable = true, message = "预览错误（可重试）"))
    val errorTerminal = SettingsThemeUiState(matrix = SettingsUiMatrix.error(retryable = false, message = "预览错误（不可重试）"))
    val needsPermission = SettingsThemeUiState(matrix = SettingsUiMatrix.NeedsPermission)
    val needsLogin = SettingsThemeUiState(matrix = SettingsUiMatrix.NeedsLogin)
    val offline = SettingsThemeUiState(matrix = SettingsUiMatrix.Offline)
    val unsupported = SettingsThemeUiState(matrix = SettingsUiMatrix.Unsupported)

    val matrixStates: Map<String, SettingsThemeUiState> = linkedMapOf(
        "loading" to loading,
        "empty" to empty,
        "content" to content,
        "partial" to partial,
        "stale" to stale,
        "error_retryable" to errorRetryable,
        "error_terminal" to errorTerminal,
        "needs_permission" to needsPermission,
        "needs_login" to needsLogin,
        "offline" to offline,
        "unsupported" to unsupported
    )

    // --- 阶段 N 增量富数据夹具（不改动原 W0-06c 符号与 matrixStates） ---
    val mixed = SettingsThemeUiState(prefs = AppPreferencesState(
        xiaxia = XiaxiaMix(XiaxiaSkin.INK, MotionKit.LIGHT, mapOf(MotionSlot.NAV to "37-nav-flip"))
    ))
    val quiet = mixed.copy(prefs = mixed.prefs.copy(xiaxia = mixed.prefs.xiaxia.copy(reduced = true)))

    val richHautBlue = SettingsThemeUiState(
        matrix = SettingsUiMatrix.Content,
        prefs = AppPreferencesState(
            themeMode = "LIGHT",
            uiDesignStyle = UiDesignStyle.FLUTTER_M3.key,
            themePaletteKey = PresetThemePalette.HAUT_BLUE.key,
            useDynamicColor = false
        )
    )

    val richLiquidGlass = SettingsThemeUiState(
        matrix = SettingsUiMatrix.Content,
        prefs = AppPreferencesState(
            themeMode = "DARK",
            uiDesignStyle = UiDesignStyle.LIQUID_GLASS.key,
            themePaletteKey = PresetThemePalette.LIQUID_GLASS.key,
            useDynamicColor = false,
            wallpaperCardAlpha = 0.72f,
            wallpaperBlurDp = 16f,
            wallpaperAlpha = 0.55f
        )
    )
}

@Preview(showBackground = true, name = "主题配色-工大蓝浅色")
@Composable
private fun SettingsThemeLightPreview() {
    CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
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
    }
}

@Preview(showBackground = true, name = "主题配色-LiquidGlass深色")
@Composable
private fun SettingsThemeDarkLiquidPreview() {
    CampusPreviewHarness(
        darkTheme = true,
        reduceMotion = true,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    ) {
        ThemePaletteAndCardLayoutSection(
            prefs = SettingsThemePreviewFixtures.richLiquidGlass.prefs,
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
    }
}

@Preview(showBackground = true, fontScale = 2f, name = "主题配色-200%字号")
@Composable
private fun SettingsThemeFont200Preview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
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
    }
}
