package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import cn.edu.haut.campus.core.model.MotionMark.*
import cn.edu.haut.campus.core.model.MotionPath
import cn.edu.haut.campus.core.model.XiaxiaEffect
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal const val TAU = (PI * 2).toFloat()
internal fun radial(angle: Float, radius: Float) = Offset(cos(angle), sin(angle)) * radius

internal fun XiaxiaEffect.tint(base: Color) = accent?.let { lerp(base, Color(it), .38f) } ?: base

/** 在任意控件边界内绘制可缩放的装饰层，不依赖字体、位图、脚本或原片声音。 */
internal fun DrawScope.drawMark(
    fx: XiaxiaEffect,
    origin: Offset,
    radius: Float,
    phase: Float,
    color: Color
) {
    if (radius <= 0f || color.alpha <= .001f) return
    val t = phase.coerceIn(0f, 1f)
    val a = t * TAU
    val r = radius
    val w = r * .13f
    val stroke = Stroke(w, cap = StrokeCap.Round)
    fun point(x: Float, y: Float) = origin + Offset(x * r, y * r)
    fun line(x: Float, y: Float, x2: Float, y2: Float) =
        drawLine(color, point(x, y), point(x2, y2), w, StrokeCap.Round)
    fun box(x: Float, y: Float, width: Float, height: Float, rounded: Float = .05f) =
        drawRoundRect(color, point(x, y), Size(width * r, height * r), CornerRadius(rounded * r))
    when (fx.mark) {
        EYE -> {
            drawOval(color, point(-1f, -.62f), Size(2*r, 1.24f*r), style = stroke)
            drawCircle(color, r * .34f, point(.46f*cos(a), .18f*sin(a)))
        }
        LINE -> {
            line(-1f, 0f, t*2-1, 0f)
            line(-1f, .35f, t-.5f, .35f)
        }
        LENS -> {
            drawCircle(Brush.radialGradient(listOf(Color.Transparent, color), origin, r), r, origin)
            drawCircle(color, r*.15f, origin + radial(a, r*.62f))
        }
        DOTS -> repeat(3) { i ->
            drawCircle(color, .22f*r, point((i-1)*.72f, -.35f*sin(a-i*1.4f)))
        }
        DUST, FLOWER, STAR -> {
            val petals = fx.mark == FLOWER
            val n = if (petals) 12 else if (fx.mark == STAR) 4 else 18
            repeat(n) { i ->
                val angle = i * TAU / n + a * .33f
                val distance = when (fx.path) {
                    MotionPath.GATHER -> 1f-t
                    MotionPath.BURST -> t
                    else -> .58f + .24f*sin(a + i)
                }
                val end = origin + radial(angle, r * distance)
                when (fx.mark) {
                    STAR -> drawLine(color, origin, end, w, StrokeCap.Round)
                    FLOWER -> drawLine(color, origin + radial(angle, r*.22f), end, w*1.45f, StrokeCap.Round)
                    else -> drawCircle(color, w * (.5f + (i % 3)*.24f), end)
                }
            }
        }
        CIRCUIT -> {
            line(-1f, .4f, -.4f, .4f)
            line(-.4f, .4f, .4f, -.4f)
            line(.4f, -.4f, 1f, -.4f)
            val x = 2*t-1
            drawCircle(color, r*.21f, point(x, -x.coerceIn(-.4f, .4f)))
        }
        RING, ARC -> drawArc(color, 360*t - 90, if (fx.mark == RING) 267f else 90f + 90*t,
            false, point(-.9f, -.9f), Size(1.8f*r, 1.8f*r), style = stroke)
        STACK, FRAME -> repeat(if (fx.mark == STACK) 3 else 1) { i ->
            val y = .35f*i - .68f + .12f*sin(a-i)
            drawRoundRect(color, point(-.85f, y), Size(r*1.7f, r), CornerRadius(w), stroke)
        }
        DIAL, SUN -> {
            val sun = fx.mark == SUN
            drawCircle(color, r*.53f, origin, style = stroke)
            repeat(if (sun) 8 else 12) { i ->
                val angle = TAU*i/(if (sun) 8 else 12) + if (sun) a else 0f
                drawLine(color, origin+radial(angle, .74f*r), origin+radial(angle, .93f*r), w*.7f)
            }
            if (!sun) drawLine(color, origin, origin+radial(a-TAU/4, .53f*r), w)
        }
        CHECK -> {
            line(-.8f, 0f, -.32f, .46f)
            line(-.32f, .46f, -.32f + 1.16f*t, .46f-1.1f*t)
        }
        WAVE, TICKS -> repeat(9) { i ->
            val h = if (fx.mark == WAVE) .48f + .35f*sin(a+i*1.5f) else if (i % 4 == 0) .58f else .25f
            line((i-4)*.22f, -h, (i-4)*.22f, h)
        }
        INK -> {
            drawCircle(color, r*(.46f+.25f*t), origin)
            repeat(5) { i -> drawCircle(color, r*.18f, origin+radial(i*1.26f, t*r)) }
        }
        CURSOR, PLANE -> rotate(if (fx.mark == PLANE) -25f else 110f, origin) {
            drawPath(Path().apply {
                moveTo(point(-1f,-.63f).x, point(-1f,-.63f).y)
                lineTo(origin.x+r, origin.y)
                lineTo(origin.x-r, origin.y+.63f*r)
                lineTo(origin.x-.5f*r, origin.y)
                close()
            }, color)
        }
        BLOCK, PIXEL -> {
            val n = if (fx.mark == BLOCK) 2 else 4
            val side = 1.9f/n
            repeat(n*n) { i ->
                val x = i % n
                val y = i / n
                if (i != (t*n*n).toInt()) box(x*side-.95f, y*side-.95f, side*.83f, side*.83f, 0f)
            }
        }
        HEART -> drawPath(Path().apply {
            moveTo(origin.x, origin.y + r*.85f)
            for (sign in listOf(1f, -1f)) {
                val dx = r*sign
                if (sign > 0) cubicTo(origin.x+2*dx, origin.y-r*.42f, origin.x+.48f*dx, origin.y-1.35f*r, origin.x, origin.y-.48f*r)
                else cubicTo(origin.x+.48f*dx, origin.y-1.35f*r, origin.x+2*dx, origin.y-r*.42f, origin.x, origin.y+r*.85f)
            }
        }, color)
        PAW -> {
            drawOval(color, point(-.56f, -.1f), Size(1.12f*r, .89f*r))
            repeat(4) { i -> drawCircle(color, .18f*r, origin+radial(3.53f+i*.78f, .79f*r)) }
        }
    }
}
