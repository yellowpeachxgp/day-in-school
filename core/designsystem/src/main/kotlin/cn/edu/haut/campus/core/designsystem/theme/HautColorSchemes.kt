package cn.edu.haut.campus.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens

/**
 * 工大蓝默认浅色方案（主色精确锁定 `#053968`）。
 */
internal val DefaultLightColorScheme = lightColorScheme(
    primary = ColorTokens.BrandLight,
    onPrimary = Color.White,
    primaryContainer = ColorTokens.BrandSoftLight,
    onPrimaryContainer = ColorTokens.BrandOnContainerLight,
    secondary = ColorTokens.InfoLight,
    onSecondary = Color.White,
    secondaryContainer = ColorTokens.InfoContainerLight,
    onSecondaryContainer = ColorTokens.OnInfoContainerLight,
    tertiary = ColorTokens.SuccessLight,
    onTertiary = Color.White,
    tertiaryContainer = ColorTokens.SuccessSoftLight,
    onTertiaryContainer = ColorTokens.OnSuccessContainerLight,
    error = ColorTokens.DangerLight,
    onError = Color.White,
    errorContainer = ColorTokens.DangerSoftLight,
    onErrorContainer = ColorTokens.OnDangerContainerLight,
    background = ColorTokens.BgLight,
    onBackground = ColorTokens.TextLight,
    surface = ColorTokens.CardLight,
    onSurface = ColorTokens.TextLight,
    surfaceVariant = ColorTokens.WellLight,
    onSurfaceVariant = ColorTokens.MutedLight,
    surfaceContainerLow = ColorTokens.SidebarLight,
    surfaceContainer = ColorTokens.CardLight,
    surfaceContainerHigh = ColorTokens.SurfaceContainerHighLight,
    surfaceContainerHighest = ColorTokens.SurfaceContainerHighestLight,
    outline = ColorTokens.BorderStrongLight,
    outlineVariant = ColorTokens.BorderLight
)

/**
 * 工大蓝默认深色方案（四层递进深色表面体系；主按钮与错误按钮严格满足 WCAG AA >= 4.5:1）。
 */
internal val DefaultDarkColorScheme = darkColorScheme(
    primary = ColorTokens.BrandDark,
    onPrimary = ColorTokens.OnDarkAccentInk,
    primaryContainer = ColorTokens.BrandSoftDark,
    onPrimaryContainer = ColorTokens.BrandOnContainerDark,
    secondary = ColorTokens.InfoDark,
    onSecondary = ColorTokens.OnInfoDark,
    secondaryContainer = ColorTokens.InfoContainerDark,
    onSecondaryContainer = ColorTokens.OnInfoContainerDark,
    tertiary = ColorTokens.SuccessDark,
    onTertiary = ColorTokens.OnSuccessDark,
    tertiaryContainer = ColorTokens.SuccessSoftDark,
    onTertiaryContainer = ColorTokens.OnSuccessContainerSeedDark,
    error = ColorTokens.DangerDark,
    onError = ColorTokens.OnDangerDark,
    errorContainer = ColorTokens.DangerSoftDark,
    onErrorContainer = ColorTokens.OnDangerContainerSeedDark,
    background = ColorTokens.BgDark,
    onBackground = ColorTokens.TextDark,
    surface = ColorTokens.CardDark,
    onSurface = ColorTokens.TextDark,
    surfaceVariant = ColorTokens.WellDark,
    onSurfaceVariant = ColorTokens.MutedDark,
    surfaceContainerLow = ColorTokens.SidebarDark,
    surfaceContainer = ColorTokens.CardDark,
    surfaceContainerHigh = ColorTokens.SurfaceContainerHighDark,
    surfaceContainerHighest = ColorTokens.ElevatedPillDark,
    outline = ColorTokens.BorderStrongDark,
    outlineVariant = ColorTokens.BorderDark
)

/**
 * 计算前景与背景色的真实 WCAG 2.1 相对亮度对比度。
 */
internal fun wcagContrastRatio(foreground: Color, background: Color): Float {
    val l1 = foreground.luminance()
    val l2 = background.luminance()
    val lighter = maxOf(l1, l2)
    val darker = minOf(l1, l2)
    return (lighter + 0.05f) / (darker + 0.05f)
}

/**
 * 在深色墨水 [ColorTokens.OnDarkAccentInk] 与纯白 [Color.White] 间按真实 WCAG 对比度择优，
 * 确保任意预设及自定义种子生成的强调按钮文字对比度均满足 WCAG AA (>= 4.5:1)。
 */
internal fun pickHighestContrastOnColor(
    background: Color,
    darkInk: Color = ColorTokens.OnDarkAccentInk,
    lightInk: Color = Color.White
): Color {
    val darkRatio = wcagContrastRatio(darkInk, background)
    val lightRatio = wcagContrastRatio(lightInk, background)
    val preferred = if (darkRatio >= lightRatio) darkInk else lightInk
    if (maxOf(darkRatio, lightRatio) >= 4.5f) return preferred
    val blackRatio = wcagContrastRatio(Color.Black, background)
    return if (blackRatio > maxOf(darkRatio, lightRatio)) Color.Black else preferred
}

/**
 * 基于任意种子色、设计风格与背景透明配置生成 Material 3 `ColorScheme`。
 *
 * 当浅色模式且种子 RGB 精确等于工大蓝 `#053968` 时，精确锁定 `primary` 与 `onPrimaryContainer` 为 `#053968`。
 */
fun buildSeedColorScheme(
    seedArgb: Long,
    darkTheme: Boolean,
    hasCustomWallpaper: Boolean = false,
    cardTemplateAlpha: Float = 0.82f,
    uiDesignStyle: UiDesignStyle = UiDesignStyle.FLUTTER_M3
): ColorScheme {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(seedArgb.toInt(), hsv)
    val hue = hsv[0]
    val sat = hsv[1].coerceIn(0.10f, 0.94f)
    val value = hsv[2].coerceIn(0.24f, 0.94f)

    fun hsvColor(h: Float, s: Float, v: Float): Color {
        val normH = ((h % 360f) + 360f) % 360f
        return Color(android.graphics.Color.HSVToColor(floatArrayOf(normH, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))))
    }

    val safeCardAlpha = if (hasCustomWallpaper) cardTemplateAlpha.coerceIn(0.18f, 0.98f) else 1f
    val safeWellAlpha = if (hasCustomWallpaper) (cardTemplateAlpha * 0.86f).coerceIn(0.15f, 0.94f) else 1f
    val safeContainerAlpha = if (hasCustomWallpaper) (cardTemplateAlpha * 0.90f).coerceIn(0.20f, 0.96f) else 1f
    val safeHighContainerAlpha = if (hasCustomWallpaper) (cardTemplateAlpha * 1.05f).coerceIn(0.32f, 0.96f) else 1f

    return if (!darkTheme) {
        val isCream = uiDesignStyle == UiDesignStyle.CREAM_PASTEL
        val isFresh = uiDesignStyle == UiDesignStyle.FRESH_BREEZE
        val isExactHautBlue = (seedArgb and 0xFFFFFFL) == ColorTokens.HautBlueRgbMask
        val primary = if (isExactHautBlue) {
            ColorTokens.BrandLight
        } else {
            hsvColor(
                hue,
                if (isFresh || isCream) sat.coerceIn(0.28f, 0.78f) else sat.coerceAtLeast(0.22f),
                if (isFresh || isCream) value.coerceIn(0.48f, 0.80f) else value.coerceIn(0.38f, 0.82f)
            )
        }
        val primaryContainer = hsvColor(
            hue,
            if (isCream) (sat * 0.20f).coerceIn(0.07f, 0.22f) else (sat * 0.24f).coerceIn(0.08f, 0.26f),
            0.975f
        ).copy(alpha = safeContainerAlpha)
        val onPrimaryContainer = if (isExactHautBlue) {
            ColorTokens.BrandLight
        } else {
            hsvColor(hue, (sat * 0.92f).coerceIn(0.45f, 0.92f), 0.38f)
        }
        val secondary = hsvColor(hue + 20f, (sat * 0.72f).coerceIn(0.24f, 0.76f), 0.68f)
        val secondaryContainer = hsvColor(hue + 20f, (sat * 0.18f).coerceIn(0.06f, 0.18f), 0.965f)
            .copy(alpha = safeContainerAlpha)
        val onSecondaryContainer = hsvColor(hue + 20f, (sat * 0.82f).coerceIn(0.4f, 0.82f), 0.36f)

        val surfaceTint = when {
            hasCustomWallpaper -> hsvColor(hue, (sat * 0.08f).coerceIn(0.02f, 0.09f), 0.995f).copy(alpha = safeCardAlpha)
            isCream -> ColorTokens.CreamCardLight
            isFresh -> ColorTokens.CardLight
            else -> ColorTokens.CardLight
        }
        val wellTint = when {
            hasCustomWallpaper -> hsvColor(hue, (sat * 0.14f).coerceIn(0.04f, 0.14f), 0.96f).copy(alpha = safeWellAlpha)
            isCream -> lerp(ColorTokens.CreamWellLight, hsvColor(hue, 0.08f, 0.97f), 0.35f)
            isFresh -> hsvColor(hue, (sat * 0.10f).coerceIn(0.03f, 0.09f), 0.968f)
            else -> hsvColor(hue, (sat * 0.08f).coerceIn(0.02f, 0.07f), 0.96f).copy(alpha = safeWellAlpha)
        }
        val bgTint = when {
            hasCustomWallpaper -> Color.Transparent
            isCream -> lerp(ColorTokens.CreamBgLight, hsvColor(hue, 0.06f, 0.985f), 0.25f)
            isFresh -> hsvColor(hue, (sat * 0.07f).coerceIn(0.02f, 0.06f), 0.982f)
            else -> hsvColor(hue, (sat * 0.05f).coerceIn(0.01f, 0.045f), 0.975f)
        }
        val borderTint = when {
            isCream -> lerp(ColorTokens.CreamBorderLight, hsvColor(hue, 0.15f, 0.91f), 0.35f)
            isFresh -> hsvColor(hue, (sat * 0.18f).coerceIn(0.06f, 0.16f), 0.92f)
            else -> hsvColor(hue, (sat * 0.14f).coerceIn(0.04f, 0.12f), 0.90f)
        }
        val borderStrong = when {
            isCream -> lerp(ColorTokens.CreamBorderStrongLight, hsvColor(hue, 0.20f, 0.86f), 0.35f)
            isFresh -> hsvColor(hue, (sat * 0.22f).coerceIn(0.08f, 0.19f), 0.86f)
            else -> hsvColor(hue, (sat * 0.18f).coerceIn(0.05f, 0.15f), 0.84f)
        }

        lightColorScheme(
            primary = primary,
            onPrimary = Color.White,
            primaryContainer = primaryContainer,
            onPrimaryContainer = onPrimaryContainer,
            secondary = secondary,
            onSecondary = Color.White,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
            tertiary = ColorTokens.SuccessLight,
            onTertiary = Color.White,
            tertiaryContainer = ColorTokens.SuccessSoftLight.copy(alpha = safeContainerAlpha),
            onTertiaryContainer = ColorTokens.OnSuccessContainerLight,
            error = ColorTokens.DangerLight,
            onError = Color.White,
            errorContainer = ColorTokens.DangerSoftLight.copy(alpha = safeContainerAlpha),
            onErrorContainer = ColorTokens.OnDangerContainerLight,
            background = bgTint,
            onBackground = ColorTokens.TextLight,
            surface = surfaceTint,
            onSurface = ColorTokens.TextLight,
            surfaceVariant = wellTint,
            onSurfaceVariant = ColorTokens.MutedLight,
            surfaceContainerLow = ColorTokens.SidebarLight.copy(alpha = safeCardAlpha),
            surfaceContainer = surfaceTint,
            surfaceContainerHigh = hsvColor(hue, (sat * 0.06f).coerceIn(0.01f, 0.06f), 0.985f)
                .copy(alpha = safeHighContainerAlpha),
            surfaceContainerHighest = hsvColor(hue, (sat * 0.08f).coerceIn(0.02f, 0.08f), 0.965f)
                .copy(alpha = safeHighContainerAlpha),
            outline = borderStrong,
            outlineVariant = borderTint
        )
    } else {
        val primaryDark = hsvColor(hue, (sat * 0.72f).coerceIn(0.36f, 0.74f), 0.88f)
        val onPrimaryDark = pickHighestContrastOnColor(primaryDark)
        val primaryContainerDark = hsvColor(hue, (sat * 0.62f).coerceIn(0.24f, 0.66f), 0.25f)
            .copy(alpha = safeContainerAlpha)
        val onPrimaryContainerDark = hsvColor(hue, (sat * 0.25f).coerceIn(0.08f, 0.28f), 0.96f)
        val secondaryDark = hsvColor(hue + 18f, (sat * 0.60f).coerceIn(0.28f, 0.64f), 0.86f)
        val onSecondaryDark = pickHighestContrastOnColor(secondaryDark)
        val secondaryContainerDark = hsvColor(hue + 18f, (sat * 0.56f).coerceIn(0.22f, 0.58f), 0.24f)
            .copy(alpha = safeContainerAlpha)
        val onSecondaryContainerDark = hsvColor(hue + 18f, (sat * 0.22f).coerceIn(0.08f, 0.25f), 0.95f)

        val surfaceDarkTint = if (hasCustomWallpaper) {
            hsvColor(hue, (sat * 0.26f).coerceIn(0.08f, 0.26f), 0.145f).copy(alpha = safeCardAlpha)
        } else {
            ColorTokens.CardDark
        }
        val wellDarkTint = if (hasCustomWallpaper) {
            hsvColor(hue, (sat * 0.28f).coerceIn(0.10f, 0.28f), 0.205f).copy(alpha = safeWellAlpha)
        } else {
            ColorTokens.WellDark
        }
        val bgDarkTint = if (hasCustomWallpaper) Color.Transparent else ColorTokens.BgDark

        darkColorScheme(
            primary = primaryDark,
            onPrimary = onPrimaryDark,
            primaryContainer = primaryContainerDark,
            onPrimaryContainer = onPrimaryContainerDark,
            secondary = secondaryDark,
            onSecondary = onSecondaryDark,
            secondaryContainer = secondaryContainerDark,
            onSecondaryContainer = onSecondaryContainerDark,
            tertiary = ColorTokens.SuccessDark,
            onTertiary = ColorTokens.OnSuccessDark,
            tertiaryContainer = ColorTokens.SuccessContainerSeedDark.copy(alpha = safeContainerAlpha),
            onTertiaryContainer = ColorTokens.OnSuccessContainerSeedDark,
            error = ColorTokens.DangerDark,
            onError = ColorTokens.OnDangerDark,
            errorContainer = ColorTokens.DangerContainerSeedDark.copy(alpha = safeContainerAlpha),
            onErrorContainer = ColorTokens.OnDangerContainerSeedDark,
            background = bgDarkTint,
            onBackground = ColorTokens.TextDark,
            surface = surfaceDarkTint,
            onSurface = ColorTokens.TextDark,
            surfaceVariant = wellDarkTint,
            onSurfaceVariant = ColorTokens.MutedDark,
            surfaceContainerLow = ColorTokens.SidebarDark.copy(alpha = safeCardAlpha),
            surfaceContainer = surfaceDarkTint,
            surfaceContainerHigh = ColorTokens.SurfaceContainerHighDark.copy(alpha = safeHighContainerAlpha),
            surfaceContainerHighest = ColorTokens.ElevatedPillDark.copy(alpha = safeHighContainerAlpha),
            outline = ColorTokens.BorderStrongDark,
            outlineVariant = ColorTokens.BorderDark
        )
    }
}

internal fun applyGlassBackdropToScheme(
    scheme: ColorScheme,
    hasActiveBackdrop: Boolean,
    cardTemplateAlpha: Float
): ColorScheme {
    if (!hasActiveBackdrop) return scheme
    val safeCardAlpha = cardTemplateAlpha.coerceIn(0.18f, 0.98f)
    val safeWellAlpha = (cardTemplateAlpha * 0.86f).coerceIn(0.15f, 0.94f)
    val safeContainerAlpha = (cardTemplateAlpha * 0.90f).coerceIn(0.20f, 0.96f)
    val safeHighContainerAlpha = (cardTemplateAlpha * 1.05f).coerceIn(0.32f, 0.96f)
    return scheme.copy(
        background = Color.Transparent,
        surface = scheme.surface.copy(alpha = safeCardAlpha),
        surfaceVariant = scheme.surfaceVariant.copy(alpha = safeWellAlpha),
        surfaceContainerLow = scheme.surfaceContainerLow.copy(alpha = safeCardAlpha),
        surfaceContainer = scheme.surfaceContainer.copy(alpha = safeCardAlpha),
        surfaceContainerHigh = scheme.surfaceContainerHigh.copy(alpha = safeHighContainerAlpha),
        surfaceContainerHighest = scheme.surfaceContainerHighest.copy(alpha = safeHighContainerAlpha),
        primaryContainer = scheme.primaryContainer.copy(alpha = safeContainerAlpha),
        secondaryContainer = scheme.secondaryContainer.copy(alpha = safeContainerAlpha),
        tertiaryContainer = scheme.tertiaryContainer.copy(alpha = safeContainerAlpha),
        errorContainer = scheme.errorContainer.copy(alpha = safeContainerAlpha)
    )
}
