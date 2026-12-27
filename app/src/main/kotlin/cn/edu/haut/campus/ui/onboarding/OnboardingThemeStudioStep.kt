package cn.edu.haut.campus.ui.onboarding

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
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaSlider as Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selectableGroup
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.R
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.designsystem.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachSegmentedTabs
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachSwitchRow
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.CategoryColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.ThemeVisualDefaults
import kotlin.math.roundToInt

/**
 * 新手引导第 2 步：界面风格选择、壁纸与液态毛玻璃参数、深浅模式、预设配色与实时课程预览。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun OnboardingVisualThemeStudioStep(
    prefs: AppPreferencesState,
    onSelectDesignStyle: (UiDesignStyle) -> Unit,
    onSyncDesktopWallpaper: () -> Unit,
    onExtractDesktopColors: () -> Unit,
    onPickGalleryWallpaper: () -> Unit,
    onClearWallpaper: () -> Unit,
    onSelectThemeMode: (String) -> Unit,
    onToggleDynamicColor: (Boolean) -> Unit,
    onSelectPalette: (String, Long?) -> Unit,
    onUpdateGlassParams: (Float?, Float?, Float?) -> Unit
) {
    val activeDesignStyle = XPeachTheme.uiDesignStyle
    val isLiquidGlass = XPeachTheme.isLiquidGlass
    val hasCustomWallpaper = !prefs.customWallpaperPath.isNullOrBlank()
    val isLargeFont = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    var cardAlphaDraft by remember(prefs.wallpaperCardAlpha) {
        mutableFloatStateOf(prefs.wallpaperCardAlpha)
    }
    var blurDraft by remember(prefs.wallpaperBlurDp) {
        mutableFloatStateOf(prefs.wallpaperBlurDp)
    }

    // 1. 界面风格选择卡
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
                Text(
                    text = stringResource(R.string.cis_onboarding_theme_style_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = stringResource(R.string.cis_onboarding_theme_style_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            XPeachStatusDotText(
                text = activeDesignStyle.label,
                dotColor = XPeachTheme.readablePrimary
            )
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Regular))

        val styleEntries = UiDesignStyle.entries
        if (isLargeFont) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { selectableGroup() },
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                styleEntries.forEach { style ->
                    DesignStyleOptionCard(
                        style = style,
                        isSelected = activeDesignStyle == style,
                        isLargeFont = true,
                        onSelect = { onSelectDesignStyle(style) },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        } else {
            val styleRows = remember { styleEntries.chunked(2) }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { selectableGroup() },
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                styleRows.forEach { rowStyles ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        rowStyles.forEach { style ->
                            DesignStyleOptionCard(
                                style = style,
                                isSelected = activeDesignStyle == style,
                                isLargeFont = false,
                                onSelect = { onSelectDesignStyle(style) },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Regular))

        // 背景图片与透明度
        XPeachWell(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.cis_onboarding_wallpaper_section_title),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(modifier = Modifier.height(SpacingTokens.Sm))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                XPeachFilterPill(
                    label = stringResource(R.string.cis_onboarding_wallpaper_sync_system),
                    selected = hasCustomWallpaper && isLiquidGlass,
                    compact = false,
                    onClick = onSyncDesktopWallpaper,
                    modifier = Modifier.defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                )
                XPeachFilterPill(
                    label = stringResource(R.string.cis_onboarding_wallpaper_extract_colors),
                    selected = false,
                    compact = false,
                    onClick = onExtractDesktopColors,
                    modifier = Modifier.defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                )
                XPeachFilterPill(
                    label = stringResource(
                        if (hasCustomWallpaper) {
                            R.string.cis_onboarding_wallpaper_change_photo
                        } else {
                            R.string.cis_onboarding_wallpaper_pick_photo
                        }
                    ),
                    selected = hasCustomWallpaper && !isLiquidGlass,
                    compact = false,
                    onClick = onPickGalleryWallpaper,
                    modifier = Modifier.defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                )
                if (hasCustomWallpaper) {
                    XPeachFilterPill(
                        label = stringResource(R.string.cis_onboarding_wallpaper_clear),
                        selected = false,
                        compact = false,
                        onClick = onClearWallpaper,
                        modifier = Modifier.defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                    )
                }
            }

            if (isLiquidGlass || hasCustomWallpaper) {
                val cardAlphaPercent = (cardAlphaDraft * 100f).roundToInt()
                val blurInt = blurDraft.roundToInt()
                val cardAlphaA11y = stringResource(R.string.cis_onboarding_wallpaper_card_alpha_a11y, cardAlphaPercent)
                val blurA11y = stringResource(R.string.cis_onboarding_wallpaper_blur_a11y, blurInt)

                XPeachInsetDivider(verticalPadding = SpacingTokens.Md)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.cis_onboarding_wallpaper_card_alpha_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.cis_onboarding_wallpaper_card_alpha_value, cardAlphaPercent),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = XPeachTheme.readablePrimary
                    )
                }
                Slider(
                    value = cardAlphaDraft,
                    onValueChange = {
                        cardAlphaDraft = it
                        onUpdateGlassParams(null, null, it)
                    },
                    valueRange = ThemeVisualDefaults.WALLPAPER_CARD_ALPHA_RANGE,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = cardAlphaA11y }
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.cis_onboarding_wallpaper_blur_label),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = stringResource(R.string.cis_onboarding_wallpaper_blur_value, blurInt),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = XPeachTheme.readablePrimary
                    )
                }
                Slider(
                    value = blurDraft,
                    onValueChange = {
                        blurDraft = it
                        onUpdateGlassParams(null, it, null)
                    },
                    valueRange = ThemeVisualDefaults.WALLPAPER_BLUR_DP_RANGE,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { contentDescription = blurA11y }
                )
            }
        }
    }

    // 2. 深浅模式与预设色板
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.cis_onboarding_theme_mode_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(modifier = Modifier.height(SpacingTokens.Md))

        val modePairs = listOf(
            "SYSTEM" to stringResource(R.string.cis_onboarding_theme_mode_system),
            "LIGHT" to stringResource(R.string.cis_onboarding_theme_mode_light),
            "DARK" to stringResource(R.string.cis_onboarding_theme_mode_dark)
        )
        val activeModePair = modePairs.firstOrNull { it.first == prefs.themeMode } ?: modePairs.first()
        if (isLargeFont) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { selectableGroup() },
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                modePairs.forEach { (key, label) ->
                    XPeachFilterPill(
                        label = label,
                        selected = activeModePair.first == key,
                        compact = false,
                        onClick = { onSelectThemeMode(key) },
                        modifier = Modifier.defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                    )
                }
            }
        } else {
            XPeachSegmentedTabs(
                options = modePairs,
                selectedOption = activeModePair,
                labelProvider = { it.second },
                onSelect = { onSelectThemeMode(it.first) }
            )
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Spacer(modifier = Modifier.height(SpacingTokens.Sm))
            XPeachSwitchRow(
                title = stringResource(R.string.cis_onboarding_dynamic_color_title),
                subtitle = stringResource(R.string.cis_onboarding_dynamic_color_subtitle),
                checked = prefs.useDynamicColor,
                onCheckedChange = onToggleDynamicColor
            )
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Md))

        if (isLargeFont) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { selectableGroup() },
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                PresetThemePalette.entries.forEach { palette ->
                    ThemePalettePill(
                        palette = palette,
                        isSelected = !prefs.useDynamicColor && prefs.themePaletteKey == palette.key,
                        onClick = { onSelectPalette(palette.key, null) }
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .semantics { selectableGroup() },
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PresetThemePalette.entries.forEach { palette ->
                    ThemePalettePill(
                        palette = palette,
                        isSelected = !prefs.useDynamicColor && prefs.themePaletteKey == palette.key,
                        onClick = { onSelectPalette(palette.key, null) }
                    )
                }
            }
        }
    }

    // 3. 实时课程预览卡
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = stringResource(R.string.cis_onboarding_course_preview_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                XPeachStatusBadge(
                    text = stringResource(R.string.cis_onboarding_course_preview_badge),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = XPeachTheme.readablePrimary
                )
            }
            Text(
                text = stringResource(R.string.cis_onboarding_course_preview_meta),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DesignStyleOptionCard(
    style: UiDesignStyle,
    isSelected: Boolean,
    isLargeFont: Boolean,
    onSelect: () -> Unit,
    modifier: Modifier = Modifier
) {
    val cardShape = RoundedCornerShape(RadiusTokens.Card)
    Column(
        modifier = modifier
            .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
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
            .testTag("onboarding_style_${style.key}")
            .semantics(mergeDescendants = true) {
                selected = isSelected
            }
            .clickable(role = Role.RadioButton, onClick = onSelect)
            .padding(SpacingTokens.Lg),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            Icon(
                imageVector = when (style) {
                    UiDesignStyle.FRESH_BREEZE -> Icons.Rounded.Explore
                    UiDesignStyle.CREAM_PASTEL -> Icons.Rounded.Palette
                    UiDesignStyle.LIQUID_GLASS -> Icons.Rounded.AutoAwesome
                    UiDesignStyle.FLUTTER_M3 -> Icons.Rounded.Widgets
                },
                contentDescription = null,
                tint = if (isSelected) XPeachTheme.readablePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(SizeTokens.IconMd)
            )
            XPeachStatusBadge(
                text = if (isSelected) {
                    stringResource(R.string.cis_onboarding_theme_style_current)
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
            text = style.label,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = if (isLargeFont) 2 else 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = style.subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = if (isSelected) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            maxLines = if (isLargeFont) 4 else 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ThemePalettePill(
    palette: PresetThemePalette,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val swatchColor = Color(palette.seedArgb)
    XPeachFilterPill(
        label = palette.label,
        selected = isSelected,
        compact = false,
        onClick = onClick,
        modifier = Modifier.defaultMinSize(minHeight = TouchTargetTokens.MinInteractive),
        leadingIcon = {
            val isDark = XPeachTheme.isDark
            val swatchBorderColor = MaterialTheme.colorScheme.outlineVariant
            Box(
                modifier = Modifier
                    .size(SizeTokens.Size12)
                    .clip(CircleShape)
                    .background(
                        if (palette.activatesLiquidGlass) {
                            Brush.linearGradient(CategoryColorTokens.LiquidPreviewStops)
                        } else {
                            Brush.linearGradient(listOf(swatchColor, swatchColor))
                        }
                    )
                    .then(
                        if (isDark) {
                            Modifier.border(
                                width = BorderTokens.Hairline,
                                color = swatchBorderColor,
                                shape = CircleShape
                            )
                        } else {
                            Modifier
                        }
                    )
            )
        }
    )
}
