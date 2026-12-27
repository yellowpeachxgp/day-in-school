package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion
import cn.edu.haut.campus.core.model.*
import kotlin.math.*

/** 使用滑杆真正测得的轨道和滑块，不估算两端留白。音量类只映射到当前数值。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun IllustratedSlider(
    fx: XiaxiaEffect, modifier: Modifier, value: Float, p: Float,
    range: ClosedFloatingPointRange<Float>, steps: Int,
    change: (Float) -> Unit, finish: (() -> Unit)?
) {
    val source = remember { MutableInteractionSource() }
    val drag by source.collectIsDraggedAsState()
    val press by source.collectIsPressedAsState()
    val focus by source.collectIsFocusedAsState()
    val quiet = LocalReducedMotion.current
    val scheme = MaterialTheme.colorScheme
    val follow = animateFloatAsState(p, if (quiet) snap() else spring(.46f, 245f), label = "轨道余振")
    Slider(
        value = value, onValueChange = change, modifier = modifier, steps = steps, valueRange = range,
        onValueChangeFinished = finish, interactionSource = source,
        thumb = {
            Canvas(Modifier.size(32.dp)) {
                val r = size.minDimension * .45f
                val ink = scheme.onPrimary
                val face = scheme.primary
                if (focus || press || drag) drawCircle(face.copy(.24f), r * 1.3f)
                if (fx.id == "28-volume-fader" || fx.id == "33-slider-blocks") {
                    drawRoundRect(face, center - Offset(.63f*r, r), Size(1.26f*r, 2*r), CornerRadius(r*.18f))
                    for (i in -1..1) {
                        val at = center + Offset(0f, i * .25f * r)
                        drawLine(ink, at - Offset(.42f*r, 0f), at + Offset(.42f*r, 0f), r*.1f)
                    }
                } else {
                    drawCircle(face, r)
                    drawSliderFace(fx, p, if (quiet) 0f else (follow.value - p).coerceIn(-.25f, .25f), ink, r)
                }
            }
        },
        track = {
            Canvas(Modifier.fillMaxWidth().height(44.dp)) {
                if (size.width <= 0f) return@Canvas
                scale(if (layoutDirection == LayoutDirection.Rtl) -1f else 1f, 1f) {
                    drawSliderTrack(fx, p, if (quiet) 0f else (follow.value - p).coerceIn(-.25f, .25f),
                        scheme.primary, scheme.onSurface)
                    if (steps > 0) {
                        for (i in 0..steps + 1) {
                            val t = i.toFloat() / (steps + 1)
                            drawCircle(if (t <= p) scheme.onPrimary else scheme.onSurface, 1.dp.toPx(), Offset(size.width*t, center.y))
                        }
                    }
                }
            }
        }
    )
}

internal fun DrawScope.drawSliderFace(fx: XiaxiaEffect, p: Float, lag: Float, ink: Color, r: Float) {
    fun pos(x: Float, y: Float) = center + Offset(x*r, y*r)
    when (fx.id) {
        "28-volume-subwoofer" -> {
            drawCircle(ink, .71f*r, style = Stroke(r*.09f))
            drawCircle(ink, r*(.16f+.25f*p+abs(lag)))
        }
        "28-volume-braun" -> {
            drawLine(ink, pos(0f, -.7f), pos(0f, -.07f), .16f*r, StrokeCap.Round)
            drawArc(ink, -54f, 288f, false, pos(-.53f, -.48f), Size(1.06f*r, 1.06f*r), style = Stroke(.13f*r))
        }
        "28-volume-dbmeter" -> {
            drawArc(ink, 195f, 150f, false, pos(-.78f, -.51f), Size(1.56f*r, 1.56f*r), style = Stroke(.09f*r))
            val pivot = pos(0f, .27f)
            drawLine(ink, pivot, pivot + radial((.55f+.4f*(p+lag).coerceIn(0f,1f))*TAU, .74f*r), .12f*r)
            drawCircle(ink, .15f*r, pivot)
        }
        "28-volume-glass", "33-slider-temperature" -> {
            drawCircle(ink, r*.69f, style = Stroke(r*.07f))
            clipRect(top = center.y + r*(.69f - 1.38f*p)) { drawCircle(ink.copy(.8f), r*.66f) }
        }
        "28-volume-fork" -> {
            for (sign in listOf(-1, 1)) {
                drawLine(ink, pos(.34f*sign, .16f), pos((.34f+lag)*sign, -.6f), .14f*r, StrokeCap.Round)
            }
            drawLine(ink, pos(-.34f,.16f), pos(.34f,.16f), .14f*r)
            drawLine(ink, pos(0f,.16f), pos(0f,.72f), .14f*r)
        }
        "28-volume-brutal", "15-horn-slider" -> {
            drawPath(Path().apply {
                moveTo(pos(-.65f,0f).x, pos(0f,-.2f).y)
                lineTo(center.x, pos(0f,-.55f).y)
                lineTo(center.x, pos(0f,.55f).y)
                lineTo(pos(-.65f,0f).x, pos(0f,.2f).y)
                close()
            }, ink)
            repeat(1 + (p*2).roundToInt()) {
                val radius = (.25f + it*.22f)*r
                drawArc(ink, -48f, 96f, false, center - Offset(radius,radius), Size(radius*2,radius*2), style = Stroke(r*.1f))
            }
        }
        "33-slider-mood" -> {
            for (i in listOf(-1,1)) drawCircle(ink, r*.11f, pos(i*.34f,-.24f))
            drawPath(Path().apply {
                moveTo(center.x-.47f*r, center.y+.3f*r)
                quadraticTo(center.x, center.y + r*(p*1.25f - .32f), center.x+.47f*r, center.y+.3f*r)
            }, ink, style = Stroke(.11f*r, cap = StrokeCap.Round))
        }
        else -> drawMark(fx, center, .62f*r, p, ink)
    }
}

internal fun DrawScope.drawSliderTrack(
    fx: XiaxiaEffect, p: Float, lag: Float, active: Color, neutral: Color
) {
    val w = size.width
    val y = center.y
    val x = w*p
    val tone = fx.tint(active)
    val quiet = neutral.copy(.23f)
    val thick = y*.19f
    val n = min(42, max(4, (w / 7.dp.toPx()).toInt()))
    val dx = w / n
    val path = fx.id
    drawLine(quiet, Offset(0f,y), Offset(w,y), thick, StrokeCap.Round)
    drawLine(active, Offset(0f,y), Offset(x,y), thick, StrokeCap.Round)
    when (path) {
        // 当前校园控件没有双值范围业务。第 33 期保留原单值 Slider，双轨只表达视觉风格，
        // 两条轨道共用同一个业务值和同一个滑块，避免凭动效新增第二个写入通道。
        "33-slider-range" -> {
            val lane = y * .23f
            drawLine(quiet.copy(.72f), Offset(0f, y - lane), Offset(w, y - lane), thick * .62f, StrokeCap.Round)
            drawLine(quiet.copy(.72f), Offset(0f, y + lane), Offset(w, y + lane), thick * .62f, StrokeCap.Round)
            drawLine(tone, Offset(0f, y - lane), Offset(x, y - lane), thick * .62f, StrokeCap.Round)
            drawLine(tone, Offset(0f, y + lane), Offset(x, y + lane), thick * .62f, StrokeCap.Round)
            drawLine(tone.copy(.72f), Offset(x, y - lane), Offset(x, y + lane), thick * .48f, StrokeCap.Round)
            repeat(n) { i ->
                val tick = (i + .5f) / n
                val mark = if (tick <= p) tone else quiet.copy(.52f)
                drawLine(mark, Offset(w * tick, y - lane * 1.45f), Offset(w * tick, y + lane * 1.45f), thick * .3f)
            }
        }
        // 第 18 期的单色范围筛选在单值业务中只显示一个滑块。方形刻度是装饰，语义节点仍只有一个。
        "18-mono-slider" -> {
            val mono = neutral.copy(.72f)
            drawLine(mono, Offset(0f, y), Offset(w, y), thick * .72f, StrokeCap.Square)
            drawLine(active, Offset(0f, y), Offset(x, y), thick * .72f, StrokeCap.Square)
            repeat(n) { i ->
                val tick = (i + .5f) / n
                val mark = if (tick <= p) active else neutral.copy(.56f)
                drawRect(mark, Offset(w * tick - thick * .18f, y - y * .72f), Size(thick * .36f, y * 1.44f))
            }
        }
        "28-volume-string", "33-slider-elastic", "33-slider-gravity" -> {
            val deflect = if (path == "33-slider-gravity") sin(p*TAU*.5f)*.86f else -lag*3.8f
            var last = Offset(0f,y)
            repeat(48) { i ->
                val u = (i+1)/48f
                val d = if (u < p) u/p else (1-u)/(1-p).coerceAtLeast(.001f)
                val wave = if (path == "28-volume-string") sin(5*TAU*u+TAU*p) * (.18f+abs(lag)*2) else deflect
                val next = Offset(u*w, y*(1f+wave*d))
                drawLine(tone, last, next, thick*.51f, StrokeCap.Round)
                last = next
            }
        }
        "28-volume-louvers", "28-volume-brutal", "33-slider-blocks" -> repeat(n) { i ->
            val t = (i+.5f)/n
            val at = Offset(w*t,y)
            val blade = path == "28-volume-louvers"
            val lift = if (blade) 0f else max(0f,1f-abs(p-t)*6)*abs(lag)*y
            rotate(if (blade) (p-t).coerceIn(-.2f,.2f)*160 else 0f, at) {
                val height = if (blade) y*1.32f else if (t < p) y else y*.52f
                drawRect(if (t < p) tone else quiet, at-Offset(dx*.36f, height/2 + lift), Size(dx*.72f, height))
            }
        }
        "28-volume-subwoofer", "28-volume-fork" -> {
            val at = Offset(x,y)
            clipRect {
                repeat(3) { i ->
                    val radius = y*(.88f + i*.45f + abs(lag))
                    for (side in listOf(156f, -24f)) {
                        drawArc(tone.copy(.8f-i*.19f), side, 48f, false, at-Offset(radius,radius),
                            Size(2*radius,2*radius), style = Stroke(thick*.46f))
                    }
                }
            }
        }
        "28-volume-glass", "33-slider-daylight", "33-slider-temperature" -> {
            val cold = Color(0xFF3685D5)
            val warm = Color(0xFFFF794A)
            repeat(n) { i ->
                val t = (i+.5f)/n
                val shade = if (path == "28-volume-glass") tone else androidx.compose.ui.graphics.lerp(cold, warm, t)
                drawCircle(shade.copy(if (t < p) .84f else .32f), min(dx*.48f,y*.36f), Offset(w*t,y))
            }
        }
        "28-volume-fader", "28-volume-braun", "28-volume-dbmeter", "33-slider-snap",
        "07-rm09-01", "07-rm09-02", "10-industrial-tuner", "10-leather-radio" -> {
            val divisions = if (path == "33-slider-snap" || path == "28-volume-braun") 8 else 32
            for (i in 0..divisions) {
                val t = i.toFloat()/divisions
                val h = if (i%4==0) y*.74f else y*.45f
                val mark = if (t <= p) active else neutral.copy(.52f)
                drawLine(mark, Offset(t*w,y-thick), Offset(t*w,y-h), thick*.38f)
                if (path == "28-volume-fader") drawLine(mark, Offset(t*w,y+thick), Offset(t*w,y+h), thick*.38f)
            }
        }
        else -> repeat(n) { i ->
            val t = (i+.5f)/n
            val distance = abs(p-t)
            val h = when {
                path == "28-volume-spectrum" -> (.45f+.28f*sin(i*2.1f+p*TAU)+.14f*cos(i*.62f+p*TAU)) * (.5f+p*.5f)
                fx.mark == MotionMark.WAVE -> .42f+.32f*cos(i*.88f+p*TAU)
                else -> (.75f-distance*3).coerceAtLeast(.12f)
            } * y
            drawLine(if (t<=p) tone else quiet, Offset(w*t,y-h), Offset(w*t,y+h), min(thick, dx*.64f), StrokeCap.Round)
        }
    }
}
