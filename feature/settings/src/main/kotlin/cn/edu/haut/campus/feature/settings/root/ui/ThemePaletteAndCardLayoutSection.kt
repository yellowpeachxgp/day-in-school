package cn.edu.haut.campus.feature.settings.root.ui

import cn.edu.haut.campus.core.model.MotionSlot
import cn.edu.haut.campus.core.model.MotionKit
import cn.edu.haut.campus.core.model.XiaxiaSkin
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaDeck
import cn.edu.haut.campus.core.designsystem.xiaxia.paletteSkin
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaButton as Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaSlider as Slider
import androidx.compose.material3.Text
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.designsystem.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachSwitch
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.CategoryColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.ReducedAnimatedVisibility
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.HomeCardModule
import cn.edu.haut.campus.core.model.ThemeVisualDefaults
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.root.data.ui.isSecondaryLargeFontScale
import cn.edu.haut.campus.feature.settings.root.data.ui.toSecondaryCampusViewState
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix
import kotlin.math.abs

/** 名称和带单位的读数与屏幕文案共用，读屏调节继续使用原滑杆的实际范围。 */
@Composable
private fun ThemeSettingSlider(
    label: String,
    displayValue: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    labelModifier: Modifier = Modifier
) {
    Text(
        text = stringResource(R.string.settings_sec_theme_slider_label, label, displayValue),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = labelModifier
    )
    Slider(
        value = value,
        onValueChange = onValueChange,
        valueRange = valueRange,
        modifier = Modifier.semantics {
            contentDescription = label
            stateDescription = displayValue
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ThemePaletteAndCardLayoutSection(
    prefs: AppPreferencesState,
    onSelectThemeMode: (String) -> Unit,
    onSelectUiDesignStyle: (String) -> Unit,
    onApplyCuratedPreset: (String, String, String) -> Unit,
    onToggleDynamicColor: (Boolean) -> Unit,
    onSelectPalette: (String, Long?) -> Unit,
    onSyncDesktopWallpaper: () -> Unit,
    onExtractDesktopColors: () -> Unit,
    onPickWallpaperImage: () -> Unit,
    onUpdateWallpaperParams: (alpha: Float?, blurDp: Float?, cardAlpha: Float?) -> Unit,
    onResetWallpaperParams: () -> Unit,
    onClearWallpaper: () -> Unit,
    onUpdateCardLayout: (List<String>, Set<String>, Set<String>) -> Unit,
    onResetCardLayout: () -> Unit,
    openXiaxiaEdit: suspend () -> XiaxiaStudioEdit = { XiaxiaStudioEdit(prefs.xiaxia) {} },
    preferencesLoaded: Boolean = true,
    layoutWipeGeneration: Long? = null,
    retryPreferences: (() -> Unit)? = null,
    matrix: SettingsUiMatrix = SettingsUiMatrix.Content
) {
    val largeFont = isSecondaryLargeFontScale()
    var expandCustomPalette by remember { mutableStateOf(prefs.themePaletteKey == "CUSTOM") }
    var localWallpaperAlpha by remember(prefs.wallpaperAlpha) { mutableFloatStateOf(prefs.wallpaperAlpha) }
    var localWallpaperBlur by remember(prefs.wallpaperBlurDp) { mutableFloatStateOf(prefs.wallpaperBlurDp) }
    var localCardAlpha by remember(prefs.wallpaperCardAlpha) { mutableFloatStateOf(prefs.wallpaperCardAlpha) }

    val initialHsv = remember(prefs.customThemeSeedArgb) {
        val arr = FloatArray(3)
        android.graphics.Color.colorToHSV(prefs.customThemeSeedArgb.toInt(), arr)
        arr
    }
    var hue by remember(prefs.customThemeSeedArgb) { mutableFloatStateOf(initialHsv[0].coerceIn(0f, 360f)) }
    var saturation by remember(prefs.customThemeSeedArgb) { mutableFloatStateOf(initialHsv[1].coerceIn(0.05f, 1f)) }
    var brightness by remember(prefs.customThemeSeedArgb) { mutableFloatStateOf(initialHsv[2].coerceIn(0.20f, 1f)) }

    val customColorInt = remember(hue, saturation, brightness) {
        android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, brightness))
    }
    val customHexText = remember(customColorInt) {
        String.format("#%06X", 0xFFFFFF and customColorInt)
    }
    var hexInput by remember(prefs.customThemeSeedArgb) { mutableStateOf(customHexText) }

    val currentStyle = if (prefs.themePaletteKey == PresetThemePalette.LIQUID_GLASS.key) {
        UiDesignStyle.LIQUID_GLASS
    } else {
        UiDesignStyle.fromKey(prefs.uiDesignStyle)
    }
    val isLiquidGlassActive = currentStyle == UiDesignStyle.LIQUID_GLASS
    val hasCustomWallpaper = !prefs.customWallpaperPath.isNullOrBlank()
    val showGlassControls = isLiquidGlassActive || hasCustomWallpaper
    val paletteSkin = prefs.xiaxia.paletteSkin
    val activeColor = paletteSkin?.let { "当前使用「${it.title}」配色" }
    val dynamicColor = prefs.useDynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val savedPalette = when {
        dynamicColor -> "系统取色"
        prefs.themePaletteKey == "CUSTOM" -> String.format("#%06X", 0xFFFFFF and prefs.customThemeSeedArgb.toInt())
        else -> PresetThemePalette.fromKey(prefs.themePaletteKey)?.label ?: PresetThemePalette.HAUT_BLUE.label
    }
    val savedColorState = activeColor?.let { "已保存为基础配色，$it" }

    val viewState = matrix.toSecondaryCampusViewState(
        loadingTitle = stringResource(R.string.settings_sec_theme_loading_title),
        offlineHasCachedContent = true
    )

    CampusStateContainer(
        state = viewState,
        compact = true,
        overlayContentOnPartialAndStale = true,
        overlayContentOnOffline = true
    ) {
        XPeachCard(modifier = Modifier.fillMaxWidth()) {
            val currentPaletteLabel = when {
                paletteSkin != null -> "夏夏 · ${paletteSkin.title}配色"
                isLiquidGlassActive && hasCustomWallpaper -> "Liquid Glass · 桌面背景"
                isLiquidGlassActive -> "Liquid Glass"
                hasCustomWallpaper -> "${currentStyle.label} · 壁纸"
                else -> "${currentStyle.label} · $savedPalette"
            }

            if (largeFont) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    Text(
                        text = stringResource(R.string.settings_sec_theme_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = stringResource(R.string.settings_sec_theme_subtitle),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    XPeachStatusDotText(
                        text = currentPaletteLabel,
                        dotColor = XPeachTheme.readablePrimary
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = SpacingTokens.Md),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                    ) {
                        Text(
                            text = stringResource(R.string.settings_sec_theme_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = stringResource(R.string.settings_sec_theme_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    XPeachStatusDotText(
                        text = currentPaletteLabel,
                        dotColor = XPeachTheme.readablePrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(SpacingTokens.Regular))

            XiaxiaStudioEntry(
                prefs.xiaxia,
                enabled = preferencesLoaded,
                retryPreferences = retryPreferences,
                openEdit = openXiaxiaEdit
            )
            Spacer(modifier = Modifier.height(SpacingTokens.Regular))

            // 0. 界面风格选择
            val styleColumns = if (largeFont) 1 else 2
            val styleRows = remember(styleColumns) { UiDesignStyle.entries.chunked(styleColumns) }
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                styleRows.forEach { rowStyles ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        rowStyles.forEach { style ->
                            val isSelected = currentStyle == style
                            val cardShape = RoundedCornerShape(RadiusTokens.LiquidWell)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                                    .clip(cardShape)
                                    .background(
                                        if (isSelected) {
                                            XPeachTheme.primaryAccentCardColor
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
                                        }
                                    )
                                    .border(
                                        width = if (isSelected) BorderTokens.AccentRing else BorderTokens.Subtle,
                                        color = if (isSelected) XPeachTheme.readablePrimary else MaterialTheme.colorScheme.outlineVariant,
                                        shape = cardShape
                                    )
                                    .semantics(mergeDescendants = true) {
                                        selected = isSelected
                                    }
                                    .clickable(role = Role.RadioButton) { onSelectUiDesignStyle(style.key) }
                                    .padding(SpacingTokens.Regular),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                            ) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                                ) {
                                    Text(
                                        text = style.label,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = if (isSelected) XPeachTheme.readablePrimary else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    XPeachStatusBadge(
                                        text = if (isSelected) {
                                            stringResource(R.string.settings_sec_theme_in_use)
                                        } else {
                                            style.badgeText
                                        },
                                        containerColor = if (isSelected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surface.copy(alpha = 0.75f)
                                        },
                                        contentColor = if (isSelected) {
                                            XPeachTheme.readablePrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                                Text(
                                    text = style.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = XPeachTheme.styleCardSubtitleColor(isSelected),
                                    maxLines = 3,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(SpacingTokens.Regular))

            // 0.2 预设主题组合
            if (activeColor != null) {
                Text(
                    "$activeColor。已保存的基础配色为「$savedPalette」。在「自由搭配」中开启「沿用原配色」即可使用。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(SpacingTokens.Sm))
            }
            Text(
                text = stringResource(R.string.settings_sec_theme_curated_suites),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(SpacingTokens.Sm))
            val curatedSuites = remember {
                listOf(
                    Triple("FRESH_BREEZE", "MINT_BREEZE", "薄荷晨风"),
                    Triple("CREAM_PASTEL", "PEACH_OOLONG", "白桃乌龙"),
                    Triple("FRESH_BREEZE", "SKY_SODA", "晴空苏打"),
                    Triple("FRESH_BREEZE", "MATCHA_CREAM", "抹茶奶盖"),
                    Triple("CREAM_PASTEL", "LAVENDER_MIST", "海盐香芋"),
                    Triple("CREAM_PASTEL", "POMELO_SUN", "西柚暖阳"),
                    Triple("LIQUID_GLASS", "LIQUID_GLASS", "Liquid Glass"),
                    Triple("FLUTTER_M3", "HAUT_BLUE", "工大蓝")
                )
            }
            val suiteButtons: @Composable () -> Unit = {
                curatedSuites.forEach { (sKey, pKey, title) ->
                    val saved = !dynamicColor && currentStyle.key == sKey && prefs.themePaletteKey == pKey
                    XPeachFilterPill(
                        label = title,
                        selected = saved && activeColor == null,
                        compact = false,
                        onClick = { onApplyCuratedPreset(sKey, pKey, title) },
                        modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget).semantics {
                            if (saved && activeColor != null) stateDescription = "已保存套装，$activeColor"
                        }
                    )
                }
            }
            if (largeFont) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) { suiteButtons() }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalAlignment = Alignment.CenterVertically
                ) { suiteButtons() }
            }

            Spacer(modifier = Modifier.height(SpacingTokens.Md))

            // 0.5 背景图片与毛玻璃设置
            XPeachWell(
                modifier = Modifier.fillMaxWidth(),
                containerColor = if (isLiquidGlassActive) {
                    XPeachTheme.primaryAccentCardColor
                } else {
                    MaterialTheme.colorScheme.surfaceVariant
                }
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                    ) {
                        Text(
                            text = if (isLiquidGlassActive) {
                                stringResource(R.string.settings_sec_theme_liquid_enabled)
                            } else {
                                stringResource(R.string.settings_sec_theme_wallpaper_title)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (hasCustomWallpaper) {
                                stringResource(R.string.settings_sec_theme_wallpaper_set_desc)
                            } else {
                                stringResource(R.string.settings_sec_theme_wallpaper_unset_desc)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    XPeachStatusBadge(
                        text = if (isLiquidGlassActive) {
                            stringResource(R.string.settings_sec_theme_status_enabled)
                        } else {
                            stringResource(R.string.settings_sec_theme_status_standard)
                        },
                        containerColor = if (isLiquidGlassActive) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        contentColor = if (isLiquidGlassActive) {
                            XPeachTheme.readablePrimary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }

                Spacer(modifier = Modifier.height(SpacingTokens.Md))

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    XPeachFilterPill(
                        label = stringResource(R.string.settings_sec_theme_use_system_wallpaper),
                        selected = hasCustomWallpaper && isLiquidGlassActive,
                        compact = false,
                        onClick = onSyncDesktopWallpaper,
                        modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                    )
                    XPeachFilterPill(
                        label = stringResource(R.string.settings_sec_theme_extract_colors),
                        selected = false,
                        compact = false,
                        onClick = onExtractDesktopColors,
                        modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                    )
                    XPeachFilterPill(
                        label = if (hasCustomWallpaper) {
                            stringResource(R.string.settings_sec_theme_change_gallery)
                        } else {
                            stringResource(R.string.settings_sec_theme_pick_gallery)
                        },
                        selected = hasCustomWallpaper && !isLiquidGlassActive,
                        compact = false,
                        onClick = onPickWallpaperImage,
                        modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                    )
                    if (hasCustomWallpaper) {
                        XPeachFilterPill(
                            label = stringResource(R.string.settings_sec_theme_clear_wallpaper),
                            selected = false,
                            compact = false,
                            onClick = onClearWallpaper,
                            modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(SpacingTokens.Regular))

            // 1. 深浅色外观模式与系统动态取色
            val modeOptions = listOf(
                "SYSTEM" to stringResource(R.string.settings_sec_theme_mode_system),
                "LIGHT" to stringResource(R.string.settings_sec_theme_mode_light),
                "DARK" to stringResource(R.string.settings_sec_theme_mode_dark)
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Text(
                    text = stringResource(R.string.settings_sec_theme_appearance_mode),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    for ((modeKey, modeLabel) in modeOptions) {
                        XPeachFilterPill(
                            label = modeLabel,
                            selected = prefs.themeMode == modeKey,
                            compact = false,
                            onClick = { onSelectThemeMode(modeKey) },
                            modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                        )
                    }
                }
            }

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val dynamicTitle = stringResource(R.string.settings_sec_theme_dynamic_color_title)
                Spacer(modifier = Modifier.height(SpacingTokens.Md))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = SpacingTokens.Md)
                    ) {
                        Text(
                            text = dynamicTitle,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = activeColor?.let { "$it，系统取色需开启「沿用原配色」才会生效" }
                                ?: stringResource(R.string.settings_sec_theme_dynamic_color_desc),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    XPeachSwitch(
                        checked = prefs.useDynamicColor,
                        modifier = Modifier.semantics {
                            contentDescription = dynamicTitle
                            if (activeColor != null) {
                                stateDescription = if (dynamicColor) "已开启，$activeColor" else "已关闭，$activeColor"
                            }
                        },
                        onCheckedChange = onToggleDynamicColor
                    )
                }
            }

            val swatchBorderColor = if (XPeachTheme.isDark) {
                ColorTokens.CardLight.copy(alpha = 0.25f)
            } else {
                ColorTokens.TextLight.copy(alpha = 0.12f)
            }

            // 1.5 壁纸提取色板与毛玻璃透明度/模糊度控制面板
            if (prefs.extractedWallpaperColors.isNotEmpty() || showGlassControls) {
                XPeachInsetDivider(verticalPadding = SpacingTokens.Regular)
                Column(modifier = Modifier.fillMaxWidth()) {
                    if (prefs.extractedWallpaperColors.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.settings_sec_theme_extracted_colors),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(SpacingTokens.Sm))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Regular),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            for (swatchArgb in prefs.extractedWallpaperColors) {
                                val savedSwatch = !dynamicColor &&
                                    prefs.themePaletteKey == "CUSTOM" &&
                                    (prefs.customThemeSeedArgb and 0xFFFFFFL) == (swatchArgb and 0xFFFFFFL)
                                val isSelectedSwatch = savedSwatch && activeColor == null
                                val swatchHex = String.format("#%06X", 0xFFFFFF and swatchArgb.toInt())
                                val rawSwatchColor = Color(swatchArgb)
                                val readableSwatch = XPeachTheme.readableAccent(rawSwatchColor)
                                val swatchShape = RoundedCornerShape(RadiusTokens.Card)
                                Row(
                                    modifier = Modifier
                                        .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                                        .clip(swatchShape)
                                        .background(
                                            if (isSelectedSwatch) XPeachTheme.courseContainer(swatchArgb, active = true)
                                            else MaterialTheme.colorScheme.surface.copy(alpha = 0.78f)
                                        )
                                        .border(
                                            width = if (isSelectedSwatch) BorderTokens.AccentRing else BorderTokens.Subtle,
                                            color = if (isSelectedSwatch) readableSwatch else MaterialTheme.colorScheme.outlineVariant,
                                            shape = swatchShape
                                        )
                                        .semantics(mergeDescendants = true) {
                                            selected = isSelectedSwatch
                                            if (savedSwatch && savedColorState != null) stateDescription = savedColorState
                                        }
                                        .clickable(role = Role.RadioButton) { onSelectPalette("CUSTOM", swatchArgb) }
                                        .padding(horizontal = SpacingTokens.Md, vertical = SpacingTokens.Sm),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(SizeTokens.Size16)
                                            .clip(CircleShape)
                                            .background(rawSwatchColor)
                                            .border(BorderTokens.Default, swatchBorderColor, CircleShape)
                                    )
                                    Text(
                                        text = swatchHex,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = if (isSelectedSwatch) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelectedSwatch) readableSwatch else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(SpacingTokens.Regular))
                    }

                    if (showGlassControls) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_sec_theme_glass_controls),
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                            ) {
                                XPeachFilterPill(
                                    label = stringResource(R.string.settings_sec_theme_preset_translucent),
                                    selected = abs(localCardAlpha - 0.56f) < 0.04f,
                                    compact = false,
                                    onClick = {
                                        localCardAlpha = 0.56f
                                        localWallpaperBlur = 18f
                                        localWallpaperAlpha = 0.62f
                                        onUpdateWallpaperParams(0.62f, 18f, 0.56f)
                                    },
                                    modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                                )
                                XPeachFilterPill(
                                    label = stringResource(R.string.settings_sec_theme_preset_standard),
                                    selected = abs(localCardAlpha - 0.76f) < 0.04f,
                                    compact = false,
                                    onClick = {
                                        localCardAlpha = 0.76f
                                        localWallpaperBlur = 16f
                                        localWallpaperAlpha = 0.55f
                                        onUpdateWallpaperParams(0.55f, 16f, 0.76f)
                                    },
                                    modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                                )
                                XPeachFilterPill(
                                    label = stringResource(R.string.settings_sec_theme_reset),
                                    selected = false,
                                    compact = false,
                                    onClick = {
                                        localCardAlpha = 0.76f
                                        localWallpaperBlur = 16f
                                        localWallpaperAlpha = 0.55f
                                        onResetWallpaperParams()
                                    },
                                    modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(SpacingTokens.Sm))

                        ThemeSettingSlider(
                            label = stringResource(R.string.settings_sec_theme_card_opacity),
                            displayValue = stringResource(R.string.settings_sec_theme_value_percent, (localCardAlpha * 100).toInt()),
                            value = ThemeVisualDefaults.clampGlassOpacity(localCardAlpha),
                            onValueChange = {
                                localCardAlpha = it
                                onUpdateWallpaperParams(null, null, it)
                            },
                            valueRange = ThemeVisualDefaults.MIN_GLASS_OPACITY..ThemeVisualDefaults.MAX_GLASS_OPACITY
                        )

                        ThemeSettingSlider(
                            label = stringResource(R.string.settings_sec_theme_blur_radius),
                            displayValue = stringResource(R.string.settings_sec_theme_value_dp, localWallpaperBlur.toInt()),
                            value = ThemeVisualDefaults.clampBlurRadiusDp(localWallpaperBlur),
                            onValueChange = {
                                localWallpaperBlur = it
                                onUpdateWallpaperParams(null, it, null)
                            },
                            valueRange = ThemeVisualDefaults.MIN_BLUR_RADIUS_DP..ThemeVisualDefaults.MAX_BLUR_RADIUS_DP
                        )

                        ThemeSettingSlider(
                            label = stringResource(R.string.settings_sec_theme_bg_opacity),
                            displayValue = stringResource(R.string.settings_sec_theme_value_percent, (localWallpaperAlpha * 100).toInt()),
                            value = localWallpaperAlpha.coerceIn(0.05f, 1.0f),
                            onValueChange = {
                                localWallpaperAlpha = it
                                onUpdateWallpaperParams(it, null, null)
                            },
                            valueRange = 0.05f..1.0f
                        )
                    }
                }
            }

            XPeachInsetDivider(verticalPadding = SpacingTokens.Regular)

            // 2. 主题配色
            Text(
                text = if (activeColor != null) "基础配色 · $savedPalette（$activeColor）"
                    else stringResource(R.string.settings_sec_theme_palette_section),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(SpacingTokens.Sm))

            val paletteColumns = if (largeFont) 2 else 3
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                for (rowPalettes in PresetThemePalette.entries.chunked(paletteColumns)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        for (palette in rowPalettes) {
                            val saved = !dynamicColor && prefs.themePaletteKey == palette.key
                            val isSelected = saved && activeColor == null
                            val swatchColor = Color(palette.seedArgb)
                            val readableSwatch = XPeachTheme.readableAccent(swatchColor)
                            val paletteShape = RoundedCornerShape(RadiusTokens.Control)
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                                    .clip(paletteShape)
                                    .background(
                                        if (isSelected) {
                                            XPeachTheme.courseContainer(palette.seedArgb, active = true)
                                        } else {
                                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
                                        }
                                    )
                                    .border(
                                        width = if (isSelected) BorderTokens.AccentRing else BorderTokens.Subtle,
                                        color = if (isSelected) {
                                            readableSwatch
                                        } else if (XPeachTheme.isDark || XPeachTheme.isLiquidGlass) {
                                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
                                        } else {
                                            Color.Transparent
                                        },
                                        shape = paletteShape
                                    )
                                    .semantics(mergeDescendants = true) {
                                        selected = isSelected
                                        if (saved && savedColorState != null) stateDescription = savedColorState
                                    }
                                    .clickable(role = Role.RadioButton) { onSelectPalette(palette.key, null) }
                                    .padding(vertical = SpacingTokens.Md, horizontal = SpacingTokens.Sm),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(SizeTokens.Size22)
                                        .clip(CircleShape)
                                        .background(
                                            if (palette.activatesLiquidGlass) {
                                                Brush.linearGradient(colors = CategoryColorTokens.LiquidPreviewStops)
                                            } else {
                                                Brush.linearGradient(listOf(swatchColor, swatchColor))
                                            }
                                        )
                                        .border(BorderTokens.Fresh, swatchBorderColor, CircleShape)
                                )
                                Text(
                                    text = palette.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) readableSwatch else MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(SpacingTokens.Regular))

            // 3. 自由调色盘展开/收起
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    Box(
                        modifier = Modifier
                            .size(SizeTokens.SwatchSm)
                            .clip(CircleShape)
                            .background(Color(customColorInt))
                            .border(BorderTokens.Strong, MaterialTheme.colorScheme.outline, CircleShape)
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.settings_sec_theme_custom_palette_title, customHexText),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = stringResource(R.string.settings_sec_theme_custom_palette_desc),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                XPeachFilterPill(
                    label = if (expandCustomPalette) {
                        stringResource(R.string.settings_sec_action_collapse)
                    } else {
                        stringResource(R.string.settings_sec_theme_palette_toggle)
                    },
                    selected = prefs.themePaletteKey == "CUSTOM" && !dynamicColor && activeColor == null,
                    compact = false,
                    onClick = { expandCustomPalette = !expandCustomPalette },
                    modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget).semantics {
                        if (prefs.themePaletteKey == "CUSTOM" && !dynamicColor && savedColorState != null) {
                            stateDescription = savedColorState
                        }
                    }
                )
            }

            ReducedAnimatedVisibility(visible = expandCustomPalette) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = SpacingTokens.Md)
                ) {
                    XPeachInsetDivider(verticalPadding = SpacingTokens.Sm)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(SizeTokens.Size14)
                            .clip(CircleShape)
                            .background(Brush.horizontalGradient(CategoryColorTokens.HueSpectrumStops))
                    )
                    ThemeSettingSlider(
                        label = stringResource(R.string.settings_sec_theme_hue),
                        displayValue = stringResource(R.string.settings_sec_theme_value_degrees, hue.toInt()),
                        labelModifier = Modifier.padding(top = SpacingTokens.Sm),
                        value = hue.coerceIn(0f, 360f),
                        onValueChange = {
                            hue = it
                            val nextColor = android.graphics.Color.HSVToColor(floatArrayOf(it, saturation, brightness))
                            hexInput = String.format("#%06X", 0xFFFFFF and nextColor)
                        },
                        valueRange = 0f..360f
                    )

                    ThemeSettingSlider(
                        label = stringResource(R.string.settings_sec_theme_saturation),
                        displayValue = stringResource(R.string.settings_sec_theme_value_percent, (saturation * 100).toInt()),
                        value = saturation.coerceIn(0.05f, 1f),
                        onValueChange = {
                            saturation = it
                            val nextColor = android.graphics.Color.HSVToColor(floatArrayOf(hue, it, brightness))
                            hexInput = String.format("#%06X", 0xFFFFFF and nextColor)
                        },
                        valueRange = 0.05f..1f
                    )

                    ThemeSettingSlider(
                        label = stringResource(R.string.settings_sec_theme_brightness),
                        displayValue = stringResource(R.string.settings_sec_theme_value_percent, (brightness * 100).toInt()),
                        value = brightness.coerceIn(0.20f, 1f),
                        onValueChange = {
                            brightness = it
                            val nextColor = android.graphics.Color.HSVToColor(floatArrayOf(hue, saturation, it))
                            hexInput = String.format("#%06X", 0xFFFFFF and nextColor)
                        },
                        valueRange = 0.20f..1f
                    )

                    val customBtnBg = Color(customColorInt)
                    val customBtnFg = if (customBtnBg.luminance() > 0.45f) {
                        ColorTokens.TextLight
                    } else {
                        ColorTokens.CardLight
                    }
                    val hexField: @Composable (Modifier) -> Unit = { mod ->
                        OutlinedTextField(
                            value = hexInput,
                            onValueChange = { raw ->
                                hexInput = raw
                                val cleaned = raw.trim().removePrefix("#")
                                if (cleaned.length == 6) {
                                    cleaned.toLongOrNull(16)?.let { rgb ->
                                        val argb = (0xFF000000L or rgb).toInt()
                                        val arr = FloatArray(3)
                                        android.graphics.Color.colorToHSV(argb, arr)
                                        hue = arr[0].coerceIn(0f, 360f)
                                        saturation = arr[1].coerceIn(0.05f, 1f)
                                        brightness = arr[2].coerceIn(0.20f, 1f)
                                    }
                                }
                            },
                            label = { Text(stringResource(R.string.settings_sec_theme_hex_label)) },
                            singleLine = true,
                            shape = RoundedCornerShape(RadiusTokens.Control),
                            modifier = mod
                        )
                    }
                    val applyBtn: @Composable (Modifier) -> Unit = { mod ->
                        Button(
                            onClick = {
                                val seedLong = 0xFF000000L or (customColorInt.toLong() and 0xFFFFFFL)
                                onSelectPalette("CUSTOM", seedLong)
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = customBtnBg,
                                contentColor = customBtnFg
                            ),
                            shape = RoundedCornerShape(RadiusTokens.Control),
                            modifier = mod.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                        ) {
                            Text(
                                text = stringResource(R.string.settings_sec_theme_apply_palette),
                                color = customBtnFg,
                                maxLines = 2
                            )
                        }
                    }

                    if (largeFont) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                        ) {
                            hexField(Modifier.fillMaxWidth())
                            applyBtn(Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            hexField(Modifier.weight(1f))
                            applyBtn(Modifier)
                        }
                    }
                }
            }

            XPeachInsetDivider(verticalPadding = SpacingTokens.Regular)

            // 4. 整个编辑区随读取失效立即退出组合，清除已展开的卡片和退出动画中的旧操作。
            if (!preferencesLoaded) {
                if (retryPreferences != null) {
                    TextButton(onClick = retryPreferences) { Text("卡片布局读取失败，点此重试") }
                } else {
                    Text(stringResource(R.string.settings_sec_theme_loading_title))
                }
                return@XPeachCard
            }
            var expandCardManager by remember(layoutWipeGeneration) { mutableStateOf(false) }
            val totalCards = HomeCardModule.defaultOrderIds.size
            val visibleCount = (totalCards - prefs.hiddenHomeCards.size).coerceAtLeast(0)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Column(modifier = Modifier.padding(end = SpacingTokens.Md)) {
                    Text(
                        text = stringResource(R.string.settings_sec_theme_card_manager_title),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = stringResource(
                            R.string.settings_sec_theme_card_manager_summary,
                            visibleCount,
                            totalCards
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                XPeachFilterPill(
                    label = if (expandCardManager) {
                        stringResource(R.string.settings_sec_action_collapse)
                    } else {
                        stringResource(R.string.settings_sec_theme_adjust_cards)
                    },
                    selected = expandCardManager,
                    compact = false,
                    onClick = { expandCardManager = !expandCardManager },
                    modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                )
            }

            val cardManager: @Composable () -> Unit = {
                val currentOrder = remember(prefs.homeCardOrder) {
                    HomeCardModule.normalizeOrderIds(prefs.homeCardOrder)
                }
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = SpacingTokens.Md)
                ) {
                    XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)
                    val cardMotion = prefs.xiaxia.effect(MotionSlot.CARD)
                    val useDeck = prefs.xiaxia.skin == XiaxiaSkin.INK || cardMotion?.issue == 23 ||
                        (prefs.xiaxia.kit == MotionKit.INK && MotionSlot.CARD !in prefs.xiaxia.overrides)
                    var selectedCard by remember { mutableStateOf<String?>(null) }
                    if (useDeck) {
                        XiaxiaDeck(
                            items = currentOrder,
                            title = { HomeCardModule.fromId(it)?.title ?: it },
                            selected = selectedCard,
                            onSelect = { selectedCard = it }
                        )
                    }
                    currentOrder.forEachIndexed { index, cardId ->
                        if (useDeck && selectedCard != cardId) return@forEachIndexed
                        if (index > 0) {
                            XPeachInsetDivider(verticalPadding = SpacingTokens.Sm)
                        }
                        val title = HomeCardModule.fromId(cardId)?.title ?: cardId
                        val isVisible = cardId !in prefs.hiddenHomeCards
                        val isFull = cardId in prefs.fullWidthHomeCards
                        val moveUpDesc = stringResource(R.string.settings_sec_theme_move_up_a11y, title)
                        val moveDownDesc = stringResource(R.string.settings_sec_theme_move_down_a11y, title)

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = SpacingTokens.Compact),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                        ) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                            ) {
                                Text(
                                    text = "${index + 1}. $title",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isVisible) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(end = SpacingTokens.Sm)
                                )
                                XPeachStatusDotText(
                                    text = when {
                                        !isVisible -> stringResource(R.string.settings_sec_theme_card_hidden)
                                        isFull -> stringResource(R.string.settings_sec_theme_card_large)
                                        else -> stringResource(R.string.settings_sec_theme_card_small)
                                    },
                                    dotColor = if (isVisible) XPeachTheme.readablePrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                            ) {
                                XPeachFilterPill(
                                    label = if (isFull) {
                                        stringResource(R.string.settings_sec_theme_switch_small)
                                    } else {
                                        stringResource(R.string.settings_sec_theme_switch_large)
                                    },
                                    selected = isFull,
                                    compact = false,
                                    onClick = {
                                        val nextFull = if (isFull) prefs.fullWidthHomeCards - cardId else prefs.fullWidthHomeCards + cardId
                                        onUpdateCardLayout(currentOrder, prefs.hiddenHomeCards, nextFull)
                                    },
                                    modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                                )
                                XPeachFilterPill(
                                    label = if (isVisible) {
                                        stringResource(R.string.settings_sec_theme_visible)
                                    } else {
                                        stringResource(R.string.settings_sec_theme_card_hidden)
                                    },
                                    selected = isVisible,
                                    compact = false,
                                    onClick = {
                                        val nextHidden = if (isVisible) prefs.hiddenHomeCards + cardId else prefs.hiddenHomeCards - cardId
                                        onUpdateCardLayout(currentOrder, nextHidden, prefs.fullWidthHomeCards)
                                    },
                                    modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                                )
                                XPeachFilterPill(
                                    label = "↑",
                                    selected = false,
                                    compact = false,
                                    onClick = {
                                        if (index > 0) {
                                            val mut = currentOrder.toMutableList()
                                            val tmp = mut[index - 1]
                                            mut[index - 1] = mut[index]
                                            mut[index] = tmp
                                            onUpdateCardLayout(mut, prefs.hiddenHomeCards, prefs.fullWidthHomeCards)
                                        }
                                    },
                                    modifier = Modifier
                                        .defaultMinSize(
                                            minWidth = TouchTargetTokens.MinTouchTarget,
                                            minHeight = TouchTargetTokens.MinTouchTarget
                                        )
                                        .semantics { contentDescription = moveUpDesc }
                                )
                                XPeachFilterPill(
                                    label = "↓",
                                    selected = false,
                                    compact = false,
                                    onClick = {
                                        if (index < currentOrder.lastIndex) {
                                            val mut = currentOrder.toMutableList()
                                            val tmp = mut[index + 1]
                                            mut[index + 1] = mut[index]
                                            mut[index] = tmp
                                            onUpdateCardLayout(mut, prefs.hiddenHomeCards, prefs.fullWidthHomeCards)
                                        }
                                    },
                                    modifier = Modifier
                                        .defaultMinSize(
                                            minWidth = TouchTargetTokens.MinTouchTarget,
                                            minHeight = TouchTargetTokens.MinTouchTarget
                                        )
                                        .semantics { contentDescription = moveDownDesc }
                                )
                            }
                        }
                    }
                    TextButton(
                        onClick = onResetCardLayout,
                        modifier = Modifier
                            .align(Alignment.End)
                            .defaultMinSize(
                                minWidth = TouchTargetTokens.TextActionButtonMinWidth,
                                minHeight = TouchTargetTokens.ActionButtonMinHeight
                            )
                    ) {
                        Text(stringResource(R.string.settings_sec_action_reset_default))
                    }
                }
            }
            // 即使两帧之间已经清除完毕，也要丢弃旧编辑区及其退出动画中的点击。
            key(layoutWipeGeneration) {
                ReducedAnimatedVisibility(visible = expandCardManager) { cardManager() }
            }
        }
    }
}
