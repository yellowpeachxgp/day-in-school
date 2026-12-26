package cn.edu.haut.campus.core.designsystem

import cn.edu.haut.campus.core.model.XiaxiaMix
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.window.DialogProperties
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.CampusShapes
import cn.edu.haut.campus.core.designsystem.tokens.CampusTypography
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.ElevationTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.model.ThemeVisualDefaults

/**
 * 原包路径向后兼容别名与转发门面（N-01）。
 *
 * 真实实现已拆分到：
 * - `cn.edu.haut.campus.core.designsystem.tokens`（颜色、间距、圆角、描边、高度、排版、动效与触控 Token）
 * - `cn.edu.haut.campus.core.designsystem.theme`（主题方案、工大蓝 #053968、Liquid Glass、动态取色与自定义壁纸）
 * - `cn.edu.haut.campus.core.designsystem.components`（通用表面、导航、按钮、ProvenanceBadge 与状态矩阵组件）
 *
 * 本文件保持既有全部公开 API 100% 源码与参数签名向后兼容。
 */

typealias UiDesignStyle = cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
typealias PresetThemePalette = cn.edu.haut.campus.core.designsystem.theme.PresetThemePalette
typealias WallpaperImportResult = cn.edu.haut.campus.core.designsystem.theme.WallpaperImportResult
typealias WallpaperThemeEngine = cn.edu.haut.campus.core.designsystem.theme.WallpaperThemeEngine
typealias XPeachTheme = cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
typealias FlutterM3Tokens = cn.edu.haut.campus.core.designsystem.tokens.FlutterM3Tokens
typealias HautMotion = cn.edu.haut.campus.core.designsystem.tokens.HautMotion

val LocalIsDarkTheme = cn.edu.haut.campus.core.designsystem.theme.LocalIsDarkTheme
val LocalUiDesignStyle = cn.edu.haut.campus.core.designsystem.theme.LocalUiDesignStyle
val LocalHasActiveBackdrop = cn.edu.haut.campus.core.designsystem.theme.LocalHasActiveBackdrop
val LocalGlassCardAlpha = cn.edu.haut.campus.core.designsystem.theme.LocalGlassCardAlpha
val LocalGlassBlurDp = cn.edu.haut.campus.core.designsystem.theme.LocalGlassBlurDp
val LocalBackdropAlpha = cn.edu.haut.campus.core.designsystem.theme.LocalBackdropAlpha
val LocalReducedMotion = cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion

val XPeachBrandLight: Color = ColorTokens.BrandLight
val XPeachBrandHoverLight: Color = ColorTokens.BrandHoverLight
val XPeachBrandSoftLight: Color = ColorTokens.BrandSoftLight
val XPeachBrandBorderLight: Color = ColorTokens.BrandBorderLight

val XPeachBrandDark: Color = ColorTokens.BrandDark
val XPeachBrandSoftDark: Color = ColorTokens.BrandSoftDark
val XPeachBrandBorderDark: Color = ColorTokens.BrandBorderDark

val XPeachOk: Color = ColorTokens.SuccessLight
val XPeachOkSoft: Color = ColorTokens.SuccessSoftLight
val XPeachOkDark: Color = ColorTokens.SuccessDark
val XPeachOkSoftDark: Color = ColorTokens.SuccessSoftDark

val XPeachWarn: Color = ColorTokens.WarnLight
val XPeachWarnSoft: Color = ColorTokens.WarnSoftLight
val XPeachWarnDark: Color = ColorTokens.WarnDark
val XPeachWarnSoftDark: Color = ColorTokens.WarnSoftDark

val XPeachDanger: Color = ColorTokens.DangerLight
val XPeachDangerSoft: Color = ColorTokens.DangerSoftLight
val XPeachDangerDark: Color = ColorTokens.DangerDark
val XPeachDangerSoftDark: Color = ColorTokens.DangerSoftDark

val XPeachInfo: Color = ColorTokens.InfoLight

val XPeachBgLight: Color = ColorTokens.BgLight
val XPeachCardLight: Color = ColorTokens.CardLight
val XPeachWellLight: Color = ColorTokens.WellLight
val XPeachSidebarLight: Color = ColorTokens.SidebarLight
val XPeachBorderLight: Color = ColorTokens.BorderLight
val XPeachBorderStrongLight: Color = ColorTokens.BorderStrongLight
val XPeachTextLight: Color = ColorTokens.TextLight
val XPeachText2Light: Color = ColorTokens.Text2Light
val XPeachMutedLight: Color = ColorTokens.MutedLight

val XPeachBgDark: Color = ColorTokens.BgDark
val XPeachCardDark: Color = ColorTokens.CardDark
val XPeachWellDark: Color = ColorTokens.WellDark
val XPeachElevatedPillDark: Color = ColorTokens.ElevatedPillDark
val XPeachSidebarDark: Color = ColorTokens.SidebarDark
val XPeachBorderDark: Color = ColorTokens.BorderDark
val XPeachBorderStrongDark: Color = ColorTokens.BorderStrongDark
val XPeachTextDark: Color = ColorTokens.TextDark
val XPeachText2Dark: Color = ColorTokens.Text2Dark
val XPeachMutedDark: Color = ColorTokens.MutedDark

val HautShapes: Shapes = CampusShapes
val HautTypography: Typography = CampusTypography

fun buildSeedColorScheme(
    seedArgb: Long,
    darkTheme: Boolean,
    hasCustomWallpaper: Boolean = false,
    cardTemplateAlpha: Float = 0.82f,
    uiDesignStyle: UiDesignStyle = UiDesignStyle.FLUTTER_M3
): ColorScheme = cn.edu.haut.campus.core.designsystem.theme.buildSeedColorScheme(
    seedArgb = seedArgb,
    darkTheme = darkTheme,
    hasCustomWallpaper = hasCustomWallpaper,
    cardTemplateAlpha = cardTemplateAlpha,
    uiDesignStyle = uiDesignStyle
)

@Composable
fun HautCampusTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    themeMode: String = "SYSTEM",
    uiDesignStyleKey: String = "FLUTTER_M3",
    dynamicColor: Boolean = false,
    themePaletteKey: String = "HAUT_BLUE",
    customSeedArgb: Long = ColorTokens.HautBlueSeedArgb,
    customWallpaperPath: String? = null,
    wallpaperAlpha: Float = ThemeVisualDefaults.DEFAULT_WALLPAPER_ALPHA,
    wallpaperBlurDp: Float = ThemeVisualDefaults.DEFAULT_WALLPAPER_BLUR_DP,
    wallpaperCardAlpha: Float = ThemeVisualDefaults.DEFAULT_WALLPAPER_CARD_ALPHA,
    userReducedMotion: Boolean? = null,
    xiaxia: XiaxiaMix = XiaxiaMix(),
    content: @Composable () -> Unit
) = cn.edu.haut.campus.core.designsystem.theme.HautCampusTheme(
    darkTheme = darkTheme,
    themeMode = themeMode,
    uiDesignStyleKey = uiDesignStyleKey,
    dynamicColor = dynamicColor,
    themePaletteKey = themePaletteKey,
    customSeedArgb = customSeedArgb,
    customWallpaperPath = customWallpaperPath,
    wallpaperAlpha = wallpaperAlpha,
    wallpaperBlurDp = wallpaperBlurDp,
    wallpaperCardAlpha = wallpaperCardAlpha,
    userReducedMotion = userReducedMotion,
    xiaxia = xiaxia,
    content = content
)

@Composable
fun XPeachCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    borderColor: Color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = AlphaTokens.DefaultCardBorder),
    cornerRadius: Dp = FlutterM3Tokens.CardCornerRadius,
    contentPadding: PaddingValues = PaddingValues(FlutterM3Tokens.CardPadding),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) = cn.edu.haut.campus.core.designsystem.components.XPeachCard(
    modifier = modifier,
    containerColor = containerColor,
    borderColor = borderColor,
    cornerRadius = cornerRadius,
    contentPadding = contentPadding,
    onClick = onClick,
    content = content
)

@Composable
fun XPeachWell(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = FlutterM3Tokens.WellCornerRadius,
    borderColor: Color = Color.Transparent,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    contentPadding: PaddingValues = PaddingValues(FlutterM3Tokens.WellPadding),
    content: @Composable ColumnScope.() -> Unit
) = cn.edu.haut.campus.core.designsystem.components.XPeachWell(
    modifier = modifier,
    cornerRadius = cornerRadius,
    borderColor = borderColor,
    containerColor = containerColor,
    contentPadding = contentPadding,
    content = content
)

@Composable
fun XPeachGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = androidx.compose.foundation.shape.RoundedCornerShape(RadiusTokens.Card),
    containerColor: Color = XPeachTheme.hudSurfaceColor,
    accentTint: Color? = null,
    borderColor: Color = Color.Unspecified,
    borderWidth: Dp = BorderTokens.Default,
    shadowElevation: Dp = ElevationTokens.HudSurface,
    contentPadding: PaddingValues = PaddingValues(SpacingTokens.None),
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) = cn.edu.haut.campus.core.designsystem.components.XPeachGlassSurface(
    modifier = modifier,
    shape = shape,
    containerColor = containerColor,
    accentTint = accentTint,
    borderColor = borderColor,
    borderWidth = borderWidth,
    shadowElevation = shadowElevation,
    contentPadding = contentPadding,
    onClick = onClick,
    content = content
)

@Composable
fun XPeachAlertDialog(
    onDismissRequest: () -> Unit,
    confirmButton: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    dismissButton: (@Composable () -> Unit)? = null,
    icon: (@Composable () -> Unit)? = null,
    title: (@Composable () -> Unit)? = null,
    text: (@Composable () -> Unit)? = null,
    shape: Shape? = null,
    containerColor: Color = Color.Unspecified,
    iconContentColor: Color = MaterialTheme.colorScheme.secondary,
    titleContentColor: Color = MaterialTheme.colorScheme.onSurface,
    textContentColor: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    tonalElevation: Dp = ElevationTokens.None,
    properties: DialogProperties = DialogProperties()
) = cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog(
    onDismissRequest = onDismissRequest,
    confirmButton = confirmButton,
    modifier = modifier,
    dismissButton = dismissButton,
    icon = icon,
    title = title,
    text = text,
    shape = shape,
    containerColor = containerColor,
    iconContentColor = iconContentColor,
    titleContentColor = titleContentColor,
    textContentColor = textContentColor,
    tonalElevation = tonalElevation,
    properties = properties
)

@Composable
fun XPeachInsetDivider(
    modifier: Modifier = Modifier,
    startIndent: Dp = SpacingTokens.None,
    verticalPadding: Dp = SpacingTokens.Md
) = cn.edu.haut.campus.core.designsystem.components.XPeachInsetDivider(
    modifier = modifier,
    startIndent = startIndent,
    verticalPadding = verticalPadding
)

@Composable
fun XPeachSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: (@Composable RowScope.() -> Unit)? = null
) = cn.edu.haut.campus.core.designsystem.components.XPeachSectionHeader(
    title = title,
    modifier = modifier,
    subtitle = subtitle,
    trailing = trailing
)

@Composable
fun XPeachStatusDotText(
    text: String,
    modifier: Modifier = Modifier,
    dotColor: Color = XPeachTheme.readablePrimary,
    textColor: Color = MaterialTheme.colorScheme.onSurfaceVariant
) = cn.edu.haut.campus.core.designsystem.components.XPeachStatusDotText(
    text = text,
    modifier = modifier,
    dotColor = dotColor,
    textColor = textColor
)

@Composable
fun XPeachTopBar(
    title: String,
    subtitle: String? = null,
    badgeText: String? = null,
    onSubtitleClick: (() -> Unit)? = null,
    navigationIcon: (@Composable () -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) = cn.edu.haut.campus.core.designsystem.components.XPeachTopBar(
    title = title,
    subtitle = subtitle,
    badgeText = badgeText,
    onSubtitleClick = onSubtitleClick,
    navigationIcon = navigationIcon,
    actions = actions
)

@Composable
fun XPeachIconButton(
    icon: ImageVector,
    contentDescription: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) = cn.edu.haut.campus.core.designsystem.components.XPeachIconButton(
    icon = icon,
    contentDescription = contentDescription,
    onClick = onClick,
    modifier = modifier
)

@Composable
fun XPeachIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) = cn.edu.haut.campus.core.designsystem.components.XPeachIconButton(
    onClick = onClick,
    modifier = modifier,
    content = content
)

@Composable
fun XPeachFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    compact: Boolean = false
) = cn.edu.haut.campus.core.designsystem.components.XPeachFilterPill(
    label = label,
    selected = selected,
    onClick = onClick,
    modifier = modifier,
    leadingIcon = leadingIcon,
    compact = compact
)

@Composable
fun XPeachFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    leadingIcon: @Composable () -> Unit
) = cn.edu.haut.campus.core.designsystem.components.XPeachFilterPill(
    label = label,
    selected = selected,
    onClick = onClick,
    modifier = modifier,
    compact = compact,
    leadingIcon = leadingIcon
)

@Composable
fun <T> XPeachSegmentedTabs(
    options: List<T>,
    selectedOption: T,
    labelProvider: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier
) = cn.edu.haut.campus.core.designsystem.components.XPeachSegmentedTabs(
    options = options,
    selectedOption = selectedOption,
    labelProvider = labelProvider,
    onSelect = onSelect,
    modifier = modifier
)

@Composable
fun XPeachSegmentedTabs(
    items: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) = cn.edu.haut.campus.core.designsystem.components.XPeachSegmentedTabs(
    items = items,
    selectedIndex = selectedIndex,
    onSelect = onSelect,
    modifier = modifier
)

@Composable
fun XPeachStatusBadge(
    text: String,
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.primary,
    borderColor: Color = Color.Transparent
) = cn.edu.haut.campus.core.designsystem.components.XPeachStatusBadge(
    text = text,
    modifier = modifier,
    containerColor = containerColor,
    contentColor = contentColor,
    borderColor = borderColor
)
