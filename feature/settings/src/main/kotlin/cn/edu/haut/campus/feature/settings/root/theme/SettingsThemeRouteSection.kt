package cn.edu.haut.campus.feature.settings.root.theme

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.designsystem.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.WallpaperThemeEngine
import cn.edu.haut.campus.feature.settings.root.ui.ThemePaletteAndCardLayoutSection
import kotlinx.coroutines.launch

/** 设置「主题与外观」分区 Route：平台壁纸权限/图片选择在此装配，UI 保持纯渲染。 */
@Composable
fun SettingsThemeRouteSection(
    repository: CampusRepository,
    onFeedback: (String) -> Unit,
    onRefreshWidgets: () -> Unit,
    viewModelStoreOwner: ViewModelStoreOwner
) {
    val viewModel: SettingsThemeViewModel = viewModel(
        viewModelStoreOwner = viewModelStoreOwner,
        key = "settings-theme-" + repository.profileId + "-" + repository.sessionGeneration,
        factory = SettingsThemeViewModel.factory(repository)
    )
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val prefs = state.prefs
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

            // 7.5 主题、透明液态毛玻璃 UI、系统桌面背景同步、调色盘与模块化卡片布局
            val runDesktopWallpaperSync: () -> Unit = {
                scope.launch {
                    onFeedback("正在同步系统桌面背景与主题色...")
                    WallpaperThemeEngine.syncSystemDesktopWallpaper(context)
                        .onSuccess { result ->
                            viewModel.saveCustomWallpaperTheme(
                                localPath = result.localFilePath,
                                primarySeedArgb = result.primarySeedArgb,
                                extractedSwatches = result.extractedSwatches,
                                enableLiquidGlass = true
                            )
                            onRefreshWidgets()
                            val hexStr = String.format("#%06X", 0xFFFFFF and result.primarySeedArgb.toInt())
                            onFeedback("${result.statusMessage} ($hexStr)")
                        }
                        .onFailure { err ->
                            onFeedback("获取桌面背景失败：${err.message ?: "请稍后重试"}")
                        }
                }
            }

            val desktopWallpaperPermLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission()
            ) {
                runDesktopWallpaperSync()
            }

            val wallpaperPickerLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.GetContent()
            ) { uri: Uri? ->
                if (uri != null) {
                    scope.launch {
                        onFeedback("正在应用背景图片...")
                        WallpaperThemeEngine.importWallpaperAndExtractPalette(context, uri)
                            .onSuccess { result ->
                                viewModel.saveCustomWallpaperTheme(
                                    localPath = result.localFilePath,
                                    primarySeedArgb = result.primarySeedArgb,
                                    extractedSwatches = result.extractedSwatches
                                )
                                onRefreshWidgets()
                                val hexStr = String.format("#%06X", 0xFFFFFF and result.primarySeedArgb.toInt())
                                onFeedback("已应用自定义背景图 ($hexStr)")
                            }
                            .onFailure { err ->
                                onFeedback("导入背景图失败：${err.message ?: "请换一张图片重试"}")
                            }
                    }
                }
            }

            ThemePaletteAndCardLayoutSection(
                prefs = prefs,
                onSelectThemeMode = { mode ->
                    scope.launch { viewModel.setThemeMode(mode) }
                },
                onSelectUiDesignStyle = { styleKey ->
                    scope.launch {
                        viewModel.setUiDesignStyle(styleKey)
                        onRefreshWidgets()
                        val chosenStyle = UiDesignStyle.fromKey(styleKey)
                        onFeedback("已切换为「${chosenStyle.label}」视觉风格")
                    }
                },
                onApplyCuratedPreset = { styleKey, paletteKey, title ->
                    scope.launch {
                        viewModel.applyCuratedThemePreset(styleKey, paletteKey)
                        onRefreshWidgets()
                        onFeedback("已应用「$title」清新套装")
                    }
                },
                onToggleDynamicColor = { enabled ->
                    scope.launch { viewModel.setUseDynamicColor(enabled) }
                },
                onSelectPalette = { key, seedArgb ->
                    scope.launch {
                        viewModel.setThemePalette(key, seedArgb)
                        onRefreshWidgets()
                        onFeedback(
                            when (key) {
                                PresetThemePalette.LIQUID_GLASS.key -> "已启用 Liquid Glass 主题"
                                PresetThemePalette.HAUT_BLUE.key -> "已切换为工大校徽深蓝 (#053968)"
                                else -> "已更新主题配色"
                            }
                        )
                    }
                },
                onSyncDesktopWallpaper = {
                    if (WallpaperThemeEngine.hasSystemWallpaperPermission(context)) {
                        runDesktopWallpaperSync()
                    } else {
                        desktopWallpaperPermLauncher.launch(
                            WallpaperThemeEngine.requiredWallpaperPermissionName()
                        )
                    }
                },
                onExtractDesktopColors = {
                    scope.launch {
                        WallpaperThemeEngine.extractSystemDesktopColorsOnly(context)
                            .onSuccess { swatches ->
                                val primary = swatches.firstOrNull() ?: 0xFF0EA5E9L
                                viewModel.saveExtractedDesktopSwatches(
                                    primarySeedArgb = primary,
                                    extractedSwatches = swatches
                                )
                                onRefreshWidgets()
                                val hexStr = String.format("#%06X", 0xFFFFFF and primary.toInt())
                                onFeedback("已提取并应用系统桌面主题色 ($hexStr)")
                            }
                            .onFailure { err ->
                                onFeedback("提取桌面主题色失败：${err.message ?: "请重试"}")
                            }
                    }
                },
                onPickWallpaperImage = {
                    wallpaperPickerLauncher.launch("image/*")
                },
                onUpdateWallpaperParams = { alpha, blurDp, cardAlpha ->
                    scope.launch {
                        viewModel.updateWallpaperVisualParams(
                            alpha = alpha,
                            blurDp = blurDp,
                            cardAlpha = cardAlpha
                        )
                    }
                },
                onResetWallpaperParams = {
                    scope.launch {
                        viewModel.resetWallpaperVisualParams()
                        onFeedback("已恢复默认 Liquid Glass 参数")
                    }
                },
                onClearWallpaper = {
                    scope.launch {
                        viewModel.clearCustomWallpaperTheme()
                        onFeedback("已移除自定义背景图片")
                    }
                },
                onUpdateCardLayout = { order, hidden, fullWidth ->
                    scope.launch {
                        viewModel.updateHomeCardLayout(order, hidden, fullWidth)
                        onFeedback("已更新首页卡片布局")
                    }
                },
                onResetCardLayout = {
                    scope.launch {
                        viewModel.resetHomeCardLayout()
                        onFeedback("已恢复默认首页卡片布局")
                    }
                }
            )

}
