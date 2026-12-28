package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.theme.*
import cn.edu.haut.campus.core.designsystem.tokens.CampusShapes
import cn.edu.haut.campus.core.designsystem.tokens.CampusTypography
import cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion
import cn.edu.haut.campus.core.model.XiaxiaMix
import cn.edu.haut.campus.core.model.XiaxiaSkin
import cn.edu.haut.campus.core.model.XiaxiaSkin.*

val LocalXiaxia = staticCompositionLocalOf { XiaxiaMix() }

internal val LocalBaseScheme = staticCompositionLocalOf<ColorScheme?> { null }
internal val LocalSystemMotionOff = staticCompositionLocalOf<Boolean?> { null }

internal data class Finish(
    val seed: Long,
    val radius: Int,
    val edge: Float = 1f,
    val depth: Int = 0,
    val font: FontFamily = FontFamily.SansSerif
)

internal val XiaxiaSkin.finish: Finish
    get() = when (this) {
        BASE -> Finish(0xFF053968L, 16)
        INK -> Finish(0xFF087849L, 18, 1.2f)
        GEOMETRY -> Finish(0xFF2146BBL, 6, 1.5f, 2)
        ICE -> Finish(0xFF186BC4L, 20, 1.2f)
        MONO -> Finish(0xFF151515L, 4)
        SOFT -> Finish(0xFF526585L, 24, 0.6f, 3)
        BRUTAL -> Finish(0xFFFFC729L, 7, 2.5f, 4)
        HALO -> Finish(0xFF764BDEL, 24)
        GLOW -> Finish(0xFFAD5611L, 26)
        BAUHAUS -> Finish(0xFFC63C25L, 18, 1.5f)
        CLAY -> Finish(0xFFB84672L, 30, 2f, 3)
        CYBER -> Finish(0xFF6438D7L, 8, 1.5f)
        EDITORIAL -> Finish(0xFF963125L, 2, 0.7f, font = FontFamily.Serif)
        GLASS -> Finish(0xFF006988L, 22, 1.4f)
        PIXEL -> Finish(0xFF39743EL, 0, 2f, 3, FontFamily.Monospace)
        SKETCH -> Finish(0xFF763690L, 12, 1.4f)
        SWISS -> Finish(0xFFD42621L, 0, 0.5f)
        Y2K -> Finish(0xFF505CB7L, 28, 1.4f)
    }

/** 设置页和渲染共用配色来源。沿用原配色时，材质和动效仍可单独生效。 */
val XiaxiaMix.paletteSkin: XiaxiaSkin?
    get() = skin.takeUnless { it == BASE || keepPalette }

internal fun XiaxiaMix.scheme(base: ColorScheme, dark: Boolean): ColorScheme {
    if (paletteSkin == null) return base
    val scheme = buildSeedColorScheme(skin.finish.seed, dark)
    val primary = when (skin) {
        MONO -> if (dark) Color(0xFFF2F2F2) else Color(0xFF191919)
        INK -> if (dark) Color(0xFF82F3A4) else Color(0xFF09653E)
        BRUTAL -> if (dark) Color(0xFFFFD35E) else Color(0xFFFFC729)
        CYBER -> if (dark) Color(0xFF6AFBFF) else Color(0xFF5933CB)
        else -> scheme.primary
    }
    val paper = when (skin) {
        MONO -> if (dark) Color(0xFF101010) else Color(0xFFF6F6F6)
        INK -> if (dark) Color(0xFF080C0E) else Color(0xFFEAF0EE)
        EDITORIAL, SKETCH, BRUTAL -> if (dark) Color(0xFF1B1715) else Color(0xFFFFF9EB)
        else -> lerp(scheme.background, primary, if (dark) 0.045f else 0.025f)
    }
    val surface = if (skin == SOFT) paper else lerp(if (dark) Color(0xFF1A1A1A) else Color.White, primary, 0.018f)
    val container = lerp(surface, primary, if (dark) 0.22f else 0.17f)
    val ink = pickHighestContrastOnColor(container)
    // 主题色也用于纯文字按钮。保留卡片色调，按实际背景修正文字色。
    fun readable(color: Color, first: Color, second: Color): Color {
        val target = if (dark) Color.White else Color.Black
        for (step in 0..20) {
            val candidate = if (step == 0) color else lerp(color, target, step / 20f)
            if (wcagContrastRatio(candidate, first) >= 4.5f && wcagContrastRatio(candidate, second) >= 4.5f) return candidate
        }
        return target
    }
    val foreground = readable(primary, paper, surface)
    val secondaryInk = if (skin == MONO) foreground else readable(scheme.secondary, paper, surface)
    val variant = lerp(paper, primary, 0.08f)
    return scheme.copy(
        primary = foreground, onPrimary = pickHighestContrastOnColor(foreground),
        primaryContainer = container, onPrimaryContainer = ink,
        secondary = secondaryInk,
        onSecondary = pickHighestContrastOnColor(secondaryInk),
        secondaryContainer = if (skin == MONO) container else scheme.secondaryContainer,
        onSecondaryContainer = if (skin == MONO) ink else scheme.onSecondaryContainer,
        background = paper, surface = surface, surfaceContainer = surface,
        surfaceVariant = variant,
        onSurfaceVariant = readable(lerp(scheme.onSurfaceVariant, scheme.onSurface, .38f), variant, container),
        outlineVariant = lerp(surface, scheme.onSurface, if (skin == BRUTAL) 0.88f else 0.22f)
    )
}

internal fun XiaxiaSkin.shapes(): Shapes {
    if (this == BASE) return CampusShapes
    val r = finish.radius.dp
    return Shapes(
        extraSmall = RoundedCornerShape(r / 4), small = RoundedCornerShape(r / 2),
        medium = RoundedCornerShape(r), large = RoundedCornerShape(r), extraLarge = RoundedCornerShape(r)
    )
}

internal fun XiaxiaSkin.typography() = if (this == BASE) CampusTypography else CampusTypography.run {
    val font = finish.font
    val weight = if (this@typography in setOf(BRUTAL, SWISS, GEOMETRY, PIXEL)) FontWeight.Black else FontWeight.Bold
    copy(
        headlineLarge = headlineLarge.copy(fontFamily = font, fontWeight = weight),
        headlineMedium = headlineMedium.copy(fontFamily = font, fontWeight = weight),
        titleLarge = titleLarge.copy(fontFamily = font, fontWeight = weight),
        titleMedium = titleMedium.copy(fontFamily = font, fontWeight = weight),
        titleSmall = titleSmall.copy(fontFamily = font, fontWeight = weight),
        labelLarge = labelLarge.copy(fontFamily = font)
    )
}

/** 先确定配色来源，再叠加宿主的玻璃参数。只调透明度时无需重算整套夏夏配色。 */
@Composable
internal fun XiaxiaMix.rememberColorScheme(
    base: ColorScheme,
    dark: Boolean,
    hasActiveBackdrop: Boolean,
    cardTemplateAlpha: Float
): ColorScheme {
    val colors = remember(base, dark, skin, keepPalette) { scheme(base, dark) }
    return remember(colors, hasActiveBackdrop, cardTemplateAlpha) {
        applyGlassBackdropToScheme(colors, hasActiveBackdrop, cardTemplateAlpha)
    }
}

/** 只预览局部材质，不改变窗口、导航栏、壁纸缓存或档案。 */
@Composable
fun XiaxiaSampleTheme(mix: XiaxiaMix, content: @Composable () -> Unit) {
    val scheme = mix.rememberColorScheme(
        base = LocalBaseScheme.current ?: MaterialTheme.colorScheme,
        dark = LocalIsDarkTheme.current,
        hasActiveBackdrop = LocalHasActiveBackdrop.current,
        cardTemplateAlpha = LocalGlassCardAlpha.current
    )
    CompositionLocalProvider(
        LocalXiaxia provides mix,
        LocalReducedMotion provides ((LocalSystemMotionOff.current ?: LocalReducedMotion.current) || mix.reduced)
    ) {
        MaterialTheme(scheme, mix.skin.shapes(), mix.skin.typography(), content)
    }
}

@Composable
internal fun Modifier.finishCard(skin: XiaxiaSkin, cornerRadius: Dp): Modifier {
    if (skin == BASE) return this
    val color = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
    val finish = skin.finish
    return drawWithCache {
        val r = CornerRadius(finish.radius.dp.toPx())
        val delta = finish.depth.dp.toPx()
        val step = 4.dp.toPx()
        val shade = if (skin == SOFT || skin == CLAY) ink.copy(alpha = .14f) else ink
        // 实心投影只落在卡片外，避免低不透明度的卡片透出整块正文色。
        val hardShadowCutout = if (delta > 0 && shade == ink) {
            Path().apply {
                addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(cornerRadius.toPx())))
            }
        } else null
        val shine = Brush.linearGradient(
            listOf(color.copy(alpha = .18f), Color.Transparent, Color.White.copy(alpha = .12f)),
            end = Offset(size.width, size.height.coerceAtMost(size.width))
        )
        onDrawWithContent {
            if (hardShadowCutout != null) {
                clipPath(hardShadowCutout, ClipOp.Difference) {
                    drawRoundRect(shade, Offset(delta, delta), size, r)
                }
            } else if (delta > 0) {
                drawRoundRect(shade, Offset(delta, delta), size, r)
            }
            drawContent()
            when (skin) {
                INK -> drawRoundRect(color, Offset(size.width * .12f, 0f), Size(size.width * .18f, step), CornerRadius(step))
                GLOW, HALO, ICE, GLASS, Y2K -> drawRoundRect(shine, cornerRadius = r)
                CYBER, GEOMETRY, SWISS, EDITORIAL -> drawLine(
                    color, Offset(step * 2, step), Offset(size.width * .24f, step), step * .6f
                )
                BAUHAUS -> {
                    drawCircle(color, step, Offset(size.width - 5 * step, 2 * step))
                    drawRect(ink, Offset(size.width - 3 * step, step), Size(step * 2, step * 2))
                }
                SKETCH -> drawRoundRect(color.copy(alpha = .55f), Offset(step * .5f, -step * .5f), size, r, Stroke(step * .25f))
                PIXEL -> repeat(3) { drawRect(color, Offset(step * (it + 1), step), Size(step * .8f, step * .8f)) }
                else -> Unit
            }
        }
    }
}
