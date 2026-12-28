package cn.edu.haut.campus.core.designsystem.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion

/**
 * 深浅色与多设计语言（Flutter M3 / 清新森系 / 奶油手账 / 透明液态毛玻璃）自适应语义色彩与表面层级访问器：
 * 统一管控卡片透明度、折射流光边框、弹窗磨砂底色、课程色块对比度与减少动画模式。
 */
object XPeachTheme {
    val isDark: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalIsDarkTheme.current

    val uiDesignStyle: UiDesignStyle
        @Composable
        @ReadOnlyComposable
        get() = LocalUiDesignStyle.current

    val isLiquidGlass: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalUiDesignStyle.current == UiDesignStyle.LIQUID_GLASS

    val isFreshBreeze: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalUiDesignStyle.current == UiDesignStyle.FRESH_BREEZE

    val isCreamPastel: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalUiDesignStyle.current == UiDesignStyle.CREAM_PASTEL

    val isSoftFreshStyle: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalUiDesignStyle.current == UiDesignStyle.FRESH_BREEZE ||
            LocalUiDesignStyle.current == UiDesignStyle.CREAM_PASTEL

    val hasActiveBackdrop: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalHasActiveBackdrop.current

    val glassCardAlpha: Float
        @Composable
        @ReadOnlyComposable
        get() = LocalGlassCardAlpha.current

    val glassBlurDp: Float
        @Composable
        @ReadOnlyComposable
        get() = LocalGlassBlurDp.current

    val backdropAlpha: Float
        @Composable
        @ReadOnlyComposable
        get() = LocalBackdropAlpha.current

    val reducedMotion: Boolean
        @Composable
        @ReadOnlyComposable
        get() = LocalReducedMotion.current

    /**
     * 页面根容器背景色：
     * 在 Liquid Glass、自定义壁纸底幕以及清新森系 / 奶油手账柔光底幕下返回 [Color.Transparent]，
     * 避免不透明背景遮挡顶部与底层柔光底幕；其余模式返回 [MaterialTheme.colorScheme.background]。
     */
    val pageContainerBackground: Color
        @Composable
        @ReadOnlyComposable
        get() = if (hasActiveBackdrop || isSoftFreshStyle) {
            Color.Transparent
        } else {
            MaterialTheme.colorScheme.background
        }

    /**
     * 主色调高亮卡片底色（如待取快递提醒卡、高亮模块卡）：
     * 在液态毛玻璃模式下自动跟随用户调节的毛玻璃透明度 `glassCardAlpha`。
     */
    val primaryAccentCardColor: Color
        @Composable get() {
            val base = if (isDark) {
                lerp(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.primaryContainer, 0.52f)
            } else {
                lerp(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.primaryContainer, 0.65f)
            }
            return if (hasActiveBackdrop) {
                base.copy(alpha = (glassCardAlpha * 1.02f).coerceIn(0.18f, 0.98f))
            } else {
                base
            }
        }

    /** 引导和设置的选中风格卡使用强调底色，小字需保留正文对比度。 */
    @Composable
    @ReadOnlyComposable
    fun styleCardSubtitleColor(isSelected: Boolean): Color =
        if (isSelected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant

    val secondaryAccentCardColor: Color
        @Composable get() {
            val base = if (isDark) {
                lerp(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.secondaryContainer, 0.52f)
            } else {
                lerp(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.secondaryContainer, 0.65f)
            }
            return if (hasActiveBackdrop) {
                base.copy(alpha = (glassCardAlpha * 1.02f).coerceIn(0.18f, 0.98f))
            } else {
                base
            }
        }

    val tertiaryAccentCardColor: Color
        @Composable get() {
            val base = if (isDark) {
                lerp(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.tertiaryContainer, 0.55f)
            } else {
                lerp(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.tertiaryContainer, 0.72f)
            }
            return if (hasActiveBackdrop) {
                base.copy(alpha = (glassCardAlpha * 1.02f).coerceIn(0.18f, 0.98f))
            } else {
                base
            }
        }

    val errorAccentCardColor: Color
        @Composable get() {
            val base = if (isDark) {
                lerp(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.errorContainer, 0.58f)
            } else {
                lerp(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.errorContainer, 0.75f)
            }
            return if (hasActiveBackdrop) {
                base.copy(alpha = (glassCardAlpha * 1.04f).coerceIn(0.22f, 0.98f))
            } else {
                base
            }
        }

    /**
     * 卡片内部二级内嵌容器表面色（在深色模式下始终比一级卡片更亮一级，避免内嵌框显得凹陷发黑）。
     */
    val elevatedWellColor: Color
        @Composable get() = if (isDark) {
            if (hasActiveBackdrop) {
                MaterialTheme.colorScheme.surfaceVariant.copy(
                    alpha = (glassCardAlpha * 0.86f).coerceIn(0.16f, 0.94f)
                )
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
        } else {
            if (hasActiveBackdrop) {
                MaterialTheme.colorScheme.surface.copy(
                    alpha = (glassCardAlpha * 0.88f).coerceIn(0.18f, 0.95f)
                )
            } else {
                MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
            }
        }

    /**
     * 内嵌容器内部的三级条目表面色（如驿站分组内的单个快递条目）。
     */
    val nestedItemColor: Color
        @Composable get() = if (isDark) {
            if (hasActiveBackdrop) {
                MaterialTheme.colorScheme.surfaceContainerHighest.copy(
                    alpha = (glassCardAlpha * 0.88f).coerceIn(0.20f, 0.95f)
                )
            } else {
                MaterialTheme.colorScheme.surfaceContainerHighest
            }
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(
                alpha = if (hasActiveBackdrop) (glassCardAlpha * 0.78f).coerceIn(0.16f, 0.90f) else 0.68f
            )
        }

    /**
     * 悬浮地图 HUD / 室内平面图工具栏表面色：
     * 在液态毛玻璃或自定义壁纸模式下呈现带折射质感的半透明磨砂底色，同时锁定不透明度下限 `>= 0.62f`
     * 防止地图底图线条穿透干扰文字。
     */
    val hudSurfaceColor: Color
        @Composable get() = if (isLiquidGlass || hasActiveBackdrop) {
            MaterialTheme.colorScheme.surface.copy(
                alpha = glassCardAlpha.coerceIn(
                    AlphaTokens.HudSurfaceMinAlpha,
                    AlphaTokens.HudSurfaceMaxAlpha
                )
            )
        } else {
            MaterialTheme.colorScheme.surface.copy(alpha = AlphaTokens.HudSurfaceDefaultAlpha)
        }

    val glassChipColor: Color
        @Composable get() = if (isLiquidGlass || hasActiveBackdrop) {
            val base = if (isDark) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface
            base.copy(alpha = (glassCardAlpha * 0.78f).coerceIn(0.22f, 0.90f))
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
        }

    val glassBorderColor: Color
        @Composable get() = if (isDark) {
            Color.White.copy(alpha = AlphaTokens.GlassBorderDark)
        } else {
            Color.White.copy(alpha = AlphaTokens.GlassBorderLight)
        }

    /**
     * 弹窗 (`XPeachAlertDialog` / 模态面板) 表面色：
     * 在液态毛玻璃模式下呈现晶莹磨砂质感，同时保障弹窗表单与正文的对比度。
     */
    val dialogSurfaceColor: Color
        @Composable get() = if (isLiquidGlass || hasActiveBackdrop) {
            val base = if (isDark) ColorTokens.LiquidDialogBaseDark else ColorTokens.LiquidDialogBaseLight
            val tinted = lerp(base, MaterialTheme.colorScheme.primaryContainer, if (isDark) 0.14f else 0.10f)
            tinted.copy(alpha = (glassCardAlpha * 1.08f).coerceIn(0.56f, 0.96f))
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        }

    val successContainer: Color
        @Composable get() = if (isDark) ColorTokens.SuccessSoftDark else ColorTokens.SuccessContainerLight

    val onSuccessContainer: Color
        @Composable get() = if (isDark) ColorTokens.OnSuccessContainerDark else ColorTokens.OnSuccessContainerLight

    val warnContainer: Color
        @Composable get() = if (isDark) ColorTokens.WarnSoftDark else ColorTokens.WarnSoftLight

    val onWarnContainer: Color
        @Composable get() = if (isDark) ColorTokens.WarnDark else ColorTokens.OnWarnContainerLight

    val dangerContainer: Color
        @Composable get() = if (isDark) ColorTokens.DangerSoftDark else ColorTokens.DangerSoftLight

    val onDangerContainer: Color
        @Composable get() = if (isDark) ColorTokens.OnDangerContainerDark else ColorTokens.OnDangerContainerLight

    /**
     * 在深色卡片或徽章背景上具有高对比度的主题主色文字。
     */
    val readablePrimary: Color
        @Composable get() = readableAccent(MaterialTheme.colorScheme.primary)

    /**
     * 对齐 Glass-HQ/liquid-glass (`maps.wgsl` Plane 1) 的各向异性顶底镜面高光与左右暗边折射画刷。
     */
    @Composable
    fun specularRimBrush(
        accentTint: Color? = null,
        intensity: Float = 1f
    ): Brush {
        val dark = isDark
        val primary = MaterialTheme.colorScheme.primary
        val effectiveTint = accentTint?.takeIf { it != Color.Transparent } ?: primary
        val safeIntensity = intensity.coerceIn(0.25f, 1.6f)
        return remember(dark, effectiveTint, safeIntensity) {
            val topHighlight = Color.White.copy(
                alpha = ((if (dark) 0.72f else 0.94f) * safeIntensity).coerceIn(0f, 1f)
            )
            val upperDiffuse = lerp(Color.White, effectiveTint, 0.24f).copy(
                alpha = ((if (dark) 0.32f else 0.48f) * safeIntensity).coerceIn(0f, 1f)
            )
            val sideRimShade = lerp(
                if (dark) ColorTokens.LiquidRimSideShadeDark else ColorTokens.LiquidRimSideShadeLight,
                effectiveTint,
                0.35f
            ).copy(
                alpha = ((if (dark) 0.44f else 0.24f) * safeIntensity).coerceIn(0f, 1f)
            )
            val bottomHighlight = lerp(Color.White, effectiveTint, 0.16f).copy(
                alpha = ((if (dark) 0.54f else 0.76f) * safeIntensity).coerceIn(0f, 1f)
            )
            Brush.verticalGradient(
                0.0f to topHighlight,
                0.18f to upperDiffuse,
                0.50f to sideRimShade,
                0.82f to upperDiffuse,
                1.0f to bottomHighlight,
                startY = 0f,
                endY = 360f
            )
        }
    }

    /**
     * 将任意颜色（如课程色、主题预设种子色、自定义色）转换为当前深/浅色背景上高对比度可读的强调色。
     */
    @Composable
    fun readableAccent(rawColor: Color): Color {
        val dark = isDark
        return remember(rawColor, dark) {
            adjustColorForReadability(rawColor, dark)
        }
    }

    @Composable
    fun courseAccent(rawArgb: Long): Color {
        val dark = isDark
        return remember(rawArgb, dark) {
            adjustColorForReadability(Color(rawArgb), dark)
        }
    }

    @Composable
    fun courseContainer(rawArgb: Long, active: Boolean = false): Color {
        val dark = isDark
        val liquid = isLiquidGlass
        val freshBreeze = isFreshBreeze
        val creamPastel = isCreamPastel
        val hasBackdrop = hasActiveBackdrop
        val cardAlpha = glassCardAlpha
        val baseWell = MaterialTheme.colorScheme.surfaceVariant
        return remember(rawArgb, dark, active, liquid, freshBreeze, creamPastel, hasBackdrop, cardAlpha, baseWell) {
            val raw = Color(rawArgb)
            if (!dark) {
                when {
                    liquid || hasBackdrop -> {
                        val frostedTint = lerp(Color.White, raw, if (active) 0.28f else 0.19f)
                        val targetAlpha = (cardAlpha * (if (active) 0.94f else 0.84f)).coerceIn(0.20f, 0.96f)
                        frostedTint.copy(alpha = targetAlpha)
                    }
                    creamPastel -> {
                        lerp(ColorTokens.CreamCourseBaseLight, raw, if (active) 0.24f else 0.16f)
                    }
                    freshBreeze -> {
                        lerp(ColorTokens.FreshCourseBaseLight, raw, if (active) 0.23f else 0.15f)
                    }
                    else -> {
                        raw.copy(alpha = if (active) 0.14f else 0.10f)
                    }
                }
            } else {
                val accent = adjustColorForReadability(raw, darkTheme = true)
                val blended = lerp(baseWell.copy(alpha = 1f), accent, if (active) 0.28f else 0.19f)
                if (liquid || hasBackdrop) {
                    blended.copy(alpha = (cardAlpha * (if (active) 0.95f else 0.86f)).coerceIn(0.20f, 0.96f))
                } else {
                    blended
                }
            }
        }
    }

    @Composable
    fun courseBorder(rawArgb: Long, active: Boolean = false): Color {
        val dark = isDark
        val liquid = isLiquidGlass
        return remember(rawArgb, dark, active, liquid) {
            val accent = adjustColorForReadability(Color(rawArgb), dark)
            accent.copy(
                alpha = if (dark) {
                    if (active) 0.62f else if (liquid) 0.44f else 0.32f
                } else {
                    if (active) 0.55f else if (liquid) 0.38f else 0.24f
                }
            )
        }
    }

    fun adjustColorForReadability(color: Color, darkTheme: Boolean): Color {
        val hsv = FloatArray(3)
        android.graphics.Color.colorToHSV(color.toArgb(), hsv)
        val h = hsv[0]
        val s = hsv[1]
        val v = hsv[2]
        return if (darkTheme) {
            val targetSat = if (s < 0.08f) s else (s * 0.66f).coerceIn(0.30f, 0.64f)
            val targetVal = v.coerceIn(0.82f, 0.95f)
            Color(android.graphics.Color.HSVToColor(floatArrayOf(h, targetSat, targetVal)))
        } else {
            val targetSat = if (s < 0.08f) s else s.coerceIn(0.45f, 0.92f)
            val targetVal = v.coerceIn(0.32f, 0.72f)
            Color(android.graphics.Color.HSVToColor(floatArrayOf(h, targetSat, targetVal)))
        }
    }
}
