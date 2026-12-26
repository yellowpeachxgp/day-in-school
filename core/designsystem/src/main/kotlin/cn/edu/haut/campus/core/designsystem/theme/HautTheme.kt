package cn.edu.haut.campus.core.designsystem.theme

import cn.edu.haut.campus.core.model.XiaxiaMix
import cn.edu.haut.campus.core.designsystem.xiaxia.*
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import cn.edu.haut.campus.core.designsystem.LiquidGlassOptics
import cn.edu.haut.campus.core.designsystem.LocalLiquidGlassWallpaperBitmap
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.model.ThemeVisualDefaults

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

/**
 * 「日在校园」统一主题容器：
 * 完整支持工大蓝 `#053968`、Liquid Glass、动态取色（Dynamic Color）、
 * 自定义背景（Custom Background）、清新森系、奶油手账与减少动画模式（Reduced Motion）。
 */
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
) {
    val context = LocalContext.current
    val view = LocalView.current
    var systemReducedMotion by remember(context) {
        mutableStateOf(MotionTokens.isSystemReducedMotion(context))
    }
    DisposableEffect(context, userReducedMotion, view) {
        if (userReducedMotion != null || view.isInEditMode) {
            return@DisposableEffect onDispose {}
        }
        systemReducedMotion = MotionTokens.isSystemReducedMotion(context)
        val contentResolver = context.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                systemReducedMotion = MotionTokens.isSystemReducedMotion(context)
            }
        }
        val registered = runCatching {
            val uri = Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE)
            if (uri != null) {
                contentResolver.registerContentObserver(uri, false, observer)
                true
            } else {
                false
            }
        }.getOrDefault(false)
        onDispose {
            if (registered) {
                runCatching { contentResolver.unregisterContentObserver(observer) }
            }
        }
    }
    val effectiveReducedMotion = xiaxia.reduced || (userReducedMotion ?: systemReducedMotion)
    val effectiveDark = when (themeMode) {
        "LIGHT" -> false
        "DARK" -> true
        else -> darkTheme
    }
    val effectiveDesignStyle = if (themePaletteKey == PresetThemePalette.LIQUID_GLASS.key) {
        UiDesignStyle.LIQUID_GLASS
    } else {
        UiDesignStyle.fromKey(uiDesignStyleKey)
    }
    val isLiquidGlass = effectiveDesignStyle == UiDesignStyle.LIQUID_GLASS
    val isFreshBreeze = effectiveDesignStyle == UiDesignStyle.FRESH_BREEZE
    val isCreamPastel = effectiveDesignStyle == UiDesignStyle.CREAM_PASTEL

    val resolvedSeedArgb = when (themePaletteKey) {
        "CUSTOM" -> customSeedArgb
        else -> PresetThemePalette.fromKey(themePaletteKey)?.seedArgb ?: ColorTokens.HautBlueSeedArgb
    }

    var wallpaperBitmap by remember(customWallpaperPath) {
        mutableStateOf(customWallpaperPath?.let { WallpaperThemeEngine.getCachedBitmap(it) })
    }
    LaunchedEffect(customWallpaperPath) {
        if (!customWallpaperPath.isNullOrBlank()) {
            wallpaperBitmap = WallpaperThemeEngine.loadOrDecodeBitmap(customWallpaperPath)
        } else {
            wallpaperBitmap = null
        }
    }

    val hasActiveWallpaper = wallpaperBitmap != null
    val hasActiveBackdrop = isLiquidGlass || hasActiveWallpaper
    val safeCardAlpha = ThemeVisualDefaults.clampWallpaperCardAlpha(wallpaperCardAlpha)
    val safeWallpaperAlpha = ThemeVisualDefaults.clampWallpaperAlpha(wallpaperAlpha)
    val safeBlurDp = ThemeVisualDefaults.clampWallpaperBlurDp(wallpaperBlurDp)

    val rawScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            if (effectiveDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        themePaletteKey == PresetThemePalette.HAUT_BLUE.key && !hasActiveBackdrop && !isFreshBreeze && !isCreamPastel -> {
            if (effectiveDark) DefaultDarkColorScheme else DefaultLightColorScheme
        }
        else -> buildSeedColorScheme(
            seedArgb = resolvedSeedArgb,
            darkTheme = effectiveDark,
            hasCustomWallpaper = hasActiveBackdrop,
            cardTemplateAlpha = safeCardAlpha,
            uiDesignStyle = effectiveDesignStyle
        )
    }
    val colorScheme = applyGlassBackdropToScheme(
        scheme = remember(rawScheme, effectiveDark, xiaxia.skin, xiaxia.keepPalette) {
            xiaxia.scheme(rawScheme, effectiveDark)
        },
        hasActiveBackdrop = hasActiveBackdrop,
        cardTemplateAlpha = safeCardAlpha
    )

    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            @Suppress("DEPRECATION")
            window.statusBarColor = android.graphics.Color.TRANSPARENT
            @Suppress("DEPRECATION")
            window.navigationBarColor = android.graphics.Color.TRANSPARENT
            window.isNavigationBarContrastEnforced = false
            @Suppress("DEPRECATION")
            window.isStatusBarContrastEnforced = false
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !effectiveDark
            insetsController.isAppearanceLightNavigationBars = !effectiveDark
        }
    }

    val frostedBackdropBitmap = remember(
        wallpaperBitmap,
        customWallpaperPath,
        effectiveDark,
        colorScheme.primary,
        colorScheme.secondary,
        safeWallpaperAlpha,
        safeBlurDp,
        isLiquidGlass
    ) {
        if (isLiquidGlass) {
            LiquidGlassOptics.getOrBuildFrostedBackdropBitmap(
                rawWallpaper = wallpaperBitmap,
                wallpaperKey = customWallpaperPath,
                isDark = effectiveDark,
                primaryColor = colorScheme.primary,
                secondaryColor = colorScheme.secondary,
                backdropAlpha = safeWallpaperAlpha,
                blurDp = safeBlurDp
            )
        } else {
            wallpaperBitmap
        }
    }

    CompositionLocalProvider(
        LocalXiaxia provides xiaxia,
        LocalBaseScheme provides rawScheme,
        LocalSystemMotionOff provides (userReducedMotion ?: systemReducedMotion),
        LocalIsDarkTheme provides effectiveDark,
        LocalUiDesignStyle provides effectiveDesignStyle,
        LocalHasActiveBackdrop provides hasActiveBackdrop,
        LocalGlassCardAlpha provides safeCardAlpha,
        LocalGlassBlurDp provides safeBlurDp,
        LocalBackdropAlpha provides safeWallpaperAlpha,
        LocalReducedMotion provides effectiveReducedMotion,
        LocalLiquidGlassWallpaperBitmap provides frostedBackdropBitmap
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = remember(xiaxia.skin) { xiaxia.skin.typography() },
            shapes = remember(xiaxia.skin) { xiaxia.skin.shapes() }
        ) {
            val activeBmp = wallpaperBitmap
            if (activeBmp != null) {
                val baseBackdrop = if (effectiveDark) {
                    ColorTokens.WallpaperBackdropDark
                } else {
                    ColorTokens.WallpaperBackdropLight
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(baseBackdrop)
                ) {
                    Image(
                        bitmap = activeBmp,
                        contentDescription = null, // decorative
                        contentScale = ContentScale.Crop,
                        alpha = safeWallpaperAlpha,
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (isLiquidGlass) {
                                    Modifier.graphicsLayer {
                                        renderEffect = LiquidGlassOptics.buildBackdropRenderEffect(
                                            blurPx = safeBlurDp.dp.toPx(),
                                            isDark = effectiveDark
                                        ).asComposeRenderEffect()
                                    }
                                } else if (safeBlurDp > 0.2f) {
                                    Modifier.blur(
                                        radius = safeBlurDp.dp,
                                        edgeTreatment = BlurredEdgeTreatment.Unbounded
                                    )
                                } else {
                                    Modifier
                                }
                            )
                    )
                    val veilAlpha = if (isLiquidGlass) {
                        ((1f - safeWallpaperAlpha) * 0.42f + 0.16f).coerceIn(0.16f, 0.58f)
                    } else {
                        ((1f - safeWallpaperAlpha) * 0.42f).coerceIn(0.06f, 0.50f)
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(baseBackdrop.copy(alpha = veilAlpha))
                    )
                    if (isLiquidGlass) {
                        LiquidGlassRefractiveVeil(
                            isDark = effectiveDark,
                            primaryColor = colorScheme.primary,
                            intensity = safeWallpaperAlpha
                        )
                    }
                    content()
                }
            } else if (isLiquidGlass) {
                Box(modifier = Modifier.fillMaxSize()) {
                    LiquidGlassAmbientBackdrop(isDark = effectiveDark)
                    content()
                }
            } else if (isFreshBreeze || isCreamPastel) {
                Box(modifier = Modifier.fillMaxSize()) {
                    FreshPastelAmbientBackdrop(
                        isDark = effectiveDark,
                        isCreamPastel = isCreamPastel,
                        backgroundColor = colorScheme.background,
                        primaryColor = colorScheme.primary,
                        secondaryColor = colorScheme.secondary,
                        tertiaryColor = colorScheme.tertiary
                    )
                    content()
                }
            } else {
                content()
            }
        }
    }
}

@Composable
private fun FreshPastelAmbientBackdrop(
    isDark: Boolean,
    isCreamPastel: Boolean,
    backgroundColor: Color,
    primaryColor: Color,
    secondaryColor: Color,
    tertiaryColor: Color
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor)
            .drawWithCache {
                val w = size.width.coerceAtLeast(1f)
                val h = size.height.coerceAtLeast(1f)
                val topAlpha = if (isDark) 0.16f else if (isCreamPastel) 0.13f else 0.15f
                val sideAlpha = if (isDark) 0.12f else if (isCreamPastel) 0.10f else 0.12f
                val warmOrFreshTint = if (isCreamPastel) ColorTokens.CreamAmbientWarmTint else tertiaryColor

                val topBloom = Brush.radialGradient(
                    colors = listOf(primaryColor.copy(alpha = topAlpha), Color.Transparent),
                    center = Offset(w * 0.18f, h * 0.06f),
                    radius = w * 0.88f
                )
                val rightBloom = Brush.radialGradient(
                    colors = listOf(secondaryColor.copy(alpha = sideAlpha), Color.Transparent),
                    center = Offset(w * 0.88f, h * 0.14f),
                    radius = w * 0.72f
                )
                val softSubtleBloom = Brush.radialGradient(
                    colors = listOf(warmOrFreshTint.copy(alpha = sideAlpha * 0.75f), Color.Transparent),
                    center = Offset(w * 0.50f, h * 0.42f),
                    radius = w * 0.90f
                )
                onDrawBehind {
                    drawRect(brush = topBloom)
                    drawRect(brush = rightBloom)
                    drawRect(brush = softSubtleBloom)
                }
            }
    )
}

@Composable
private fun LiquidGlassAmbientBackdrop(
    isDark: Boolean
) {
    val baseColor = if (isDark) ColorTokens.LiquidAmbientBaseDark else ColorTokens.LiquidAmbientBaseLight
    val sharedBmp = LocalLiquidGlassWallpaperBitmap.current
    if (sharedBmp != null) {
        Image(
            bitmap = sharedBmp,
            contentDescription = null, // decorative
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .fillMaxSize()
                .background(baseColor)
        )
    } else {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(baseColor)
        )
    }
}

@Composable
private fun LiquidGlassRefractiveVeil(
    isDark: Boolean,
    primaryColor: Color,
    intensity: Float
) {
    val alphaScale = (intensity * 0.10f).coerceIn(0.02f, 0.12f)
    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawWithCache {
                val w = size.width.coerceAtLeast(1f)
                val h = size.height.coerceAtLeast(1f)
                val topGlow = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = if (isDark) alphaScale else alphaScale * 0.75f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.16f, h * 0.10f),
                    radius = w * 0.95f
                )
                onDrawBehind {
                    drawRect(brush = topGlow)
                }
            }
    )
}
