package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.progressSemantics
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion
import cn.edu.haut.campus.core.model.*
import kotlin.math.*

/** 原控件保留手势和开关语义，替换可见轨道和滑钮。 */
@Composable
internal fun Modifier.xiaxiaSwitch(checked: Boolean, enabled: Boolean): Modifier {
    val fx = LocalXiaxia.current.effect(MotionSlot.SWITCH) ?: return this
    val reduced = LocalReducedMotion.current
    val scheme = MaterialTheme.colorScheme
    val target = if (checked) 1f else 0f
    val value = animateFloatAsState(target,
        if (reduced) snap() else if (fx.path == MotionPath.BOUNCE) spring(.48f, 480f) else tween(fx.duration),
        label = "开关位置"
    )
    return drawWithContent {
        val t = if (reduced) target else value.value
        val p = t.coerceIn(0f, 1f)
        val pos = if (layoutDirection == LayoutDirection.Rtl) 1f-t else t
        val width = min(size.width, 52.dp.toPx())
        val h = min(width*.56f, size.height)
        val left = center.x-width/2
        val y = center.y-h/2
        val dark = scheme.onSurface
        val opacity = if (enabled) 1f else .42f
        val accent = fx.tint(scheme.primary)
        val track = lerp(scheme.outlineVariant, accent, p).copy(alpha = opacity)
        val knob = if (checked) scheme.surface else dark
        val form = when (fx.mark) {
            MotionMark.BLOCK, MotionMark.PIXEL -> 0f
            MotionMark.FRAME, MotionMark.DIAL -> h*.15f
            else -> h/2
        }
        val at = Offset(left+h/2+(width-h)*pos, center.y)
        val bulge = sin(PI.toFloat()*p)
        val r = h*.385f
        drawRoundRect(track, Offset(left,y), Size(width,h), CornerRadius(form))
        if (fx.mark == MotionMark.LENS || fx.mark == MotionMark.DIAL) {
            drawRoundRect(Brush.verticalGradient(listOf(Color.White.copy(.48f), Color.Transparent, dark.copy(.22f)), y, y+h),
                Offset(left,y), Size(width,h), CornerRadius(form))
        }
        if (fx.id == "26-switch-lamp") {
            drawLine(dark.copy(opacity), at, at+Offset(0f, h*(.52f+.2f*bulge)), 1.dp.toPx())
            drawCircle(accent.copy(opacity), h*.09f, at+Offset(0f, h*(.52f+.2f*bulge)))
        }
        val rx = r * when (fx.path) {
            MotionPath.FLIP -> 1f-.65f*bulge
            MotionPath.BOUNCE, MotionPath.STRETCH -> 1f+.4f*bulge
            else -> 1f
        }
        val ry = r * if (fx.path == MotionPath.BOUNCE || fx.path == MotionPath.PRESS) 1f-.32f*bulge else 1f
        rotate(if (fx.path == MotionPath.ROCK) 36*bulge else 0f, at) {
            drawRoundRect(knob.copy(alpha = opacity), at-Offset(rx,ry), Size(2*rx,2*ry), CornerRadius(form))
            if (fx.id != "26-switch-apple") drawMark(fx, at, r*.78f, p, if (checked) track else scheme.surface.copy(opacity))
        }
    }
}

/** 进度来自真实业务值。绘制层不会把加载中标成完成。 */
@Composable
fun Modifier.xiaxiaProgress(fraction: Float): Modifier {
    val fx = LocalXiaxia.current.effect(MotionSlot.PROGRESS) ?: return this
    val scheme = MaterialTheme.colorScheme
    val target = fraction.coerceIn(0f,1f)
    val reduced = LocalReducedMotion.current
    val progress = animateFloatAsState(target, if (reduced) snap() else tween(fx.duration), label = "进度填充")
    return drawWithContent {
        val p = if (reduced) target else progress.value
        val w = size.width
        val h = size.height
        val x = w*p
        val ink = fx.tint(scheme.primary)
        val accent = scheme.primary
        if (w <= 0f || h <= 0f) return@drawWithContent
        scale(if (layoutDirection == LayoutDirection.Rtl) -1f else 1f, 1f) {
            drawRoundRect(scheme.surfaceVariant, cornerRadius = CornerRadius(h/2))
            clipRect(right = x) {
                val gradient = Brush.horizontalGradient(listOf(accent, ink, accent), endX = max(1f,x))
                drawRoundRect(gradient, size = Size(w,h), cornerRadius = CornerRadius(h/2))
                when (fx.mark) {
                    MotionMark.TICKS, MotionMark.BLOCK, MotionMark.STACK, MotionMark.PIXEL -> {
                        val count = if (fx.mark == MotionMark.TICKS) 36 else if (fx.mark == MotionMark.STACK) 10 else 18
                        repeat(count) { i ->
                            val left = i*w/count
                            val y = if (fx.id == "27-progress-zipper" && i%2==0) .5f*h else 0f
                            drawRect(scheme.surface, Offset(left,y), Size(min(w/count*.15f,2.dp.toPx()), h))
                        }
                    }
                    MotionMark.INK, MotionMark.WAVE -> repeat(25) { i ->
                        val left = w*i/25
                        drawCircle(scheme.surface.copy(.28f), h*.24f, Offset(left,h*(.4f+.3f*sin(i+p*TAU))))
                    }
                    MotionMark.DUST, MotionMark.CIRCUIT -> repeat(12) { i ->
                        drawCircle(scheme.surface.copy(.8f), h*.13f, Offset(x-h*i*.7f,h*(.5f+.35f*cos(i*3f))))
                    }
                    else -> drawLine(scheme.surface.copy(.45f), Offset(0f,h*.24f), Offset(x,h*.24f), h*.18f)
                }
                drawMark(fx, Offset(x-h*.55f,h*.5f), h*.49f, p, scheme.surface)
            }
        }
    }
}

/** 保持 Material 滑杆的步进、可访问操作和数值约束，附加随指针变化的刻度。 */
@Composable
fun XiaxiaSlider(
    value: Float, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier,
    enabled: Boolean = true, valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0, onValueChangeFinished: (() -> Unit)? = null
) {
    val fx = LocalXiaxia.current.effect(MotionSlot.SLIDER)
    val p = ((value-valueRange.start)/(valueRange.endInclusive-valueRange.start).coerceAtLeast(.0001f)).coerceIn(0f, 1f)
    if (fx == null || !enabled || fx.hasDial) {
        val control = if (fx != null && enabled && fx.hasDial) {
            modifier.withDial(fx, p, valueRange, steps, onValueChange, onValueChangeFinished)
        } else modifier
        Slider(value, onValueChange, control, enabled, valueRange, steps, onValueChangeFinished)
        return
    }
    val primary = MaterialTheme.colorScheme.primary
    val reduced = LocalReducedMotion.current
    val track = modifier.drawWithContent {
        drawContent()
        val margin = min(10.dp.toPx(), size.width/2)
        val w = size.width - margin*2
        val fraction = if (layoutDirection == LayoutDirection.Rtl) 1f-p else p
        val thumbX = margin + fraction*w
        val y = center.y
        val r = min(size.minDimension*.4f, 18.dp.toPx())
        val ink = fx.tint(primary)
        val t = if (reduced) 0f else p
        val n = if (fx.id == "33-slider-snap") 8 else 32
        repeat(n+1) { i ->
            val x = margin+w*i/n
            val distance = abs(thumbX-x)/size.width.coerceAtLeast(1f)
            val height = when (fx.mark) {
                MotionMark.WAVE -> .45f+.4f*cos(i*.88f+t*TAU)
                MotionMark.BLOCK -> .5f
                MotionMark.TICKS -> if (i%4==0) .52f else .24f
                else -> (.62f-distance*3).coerceAtLeast(.1f)
            }
            drawLine(ink.copy(alpha = .45f), Offset(x,y-r*.46f), Offset(x,y-r*(.46f+height*.58f)), r*.085f)
        }
        drawMark(fx, Offset(thumbX,y), r*.61f, t, Color.White)
    }
    Slider(value, onValueChange, track, enabled, valueRange, steps, onValueChangeFinished)
}

/** 只有处于加载状态的组件持续重绘，移出组合后帧钟自动停止。 */
@Composable
fun XiaxiaLoader(modifier: Modifier, color: Color, fallback: @Composable () -> Unit) {
    val fx = activeEffect(MotionSlot.LOADING)
    if (fx == null) {
        fallback()
        return
    }
    val clock = rememberInfiniteTransition(label = "加载反馈")
    val phase = clock.animateFloat(0f, 1f, infiniteRepeatable(
        tween(if (fx.issue == 30) 1406 else fx.sourceMillis.coerceIn(900, 2100), easing = LinearEasing)
    ), label = "循环相位")
    Canvas(modifier.progressSemantics()) {
        val t = phase.value
        val r = size.minDimension*.46f
        val tint = fx.tint(color)
        when (fx.id) {
            "30-loading-tape" -> {
                drawRoundRect(tint, Offset(0f, center.y-r*.68f), Size(size.width, r*1.36f), CornerRadius(r*.2f), Stroke(r*.1f))
                for (s in listOf(-1, 1)) {
                    val at = center+Offset(s*r*.48f,0f)
                    drawCircle(tint, r*.34f, at, style = Stroke(r*.13f))
                    drawCircle(tint, r*.1f, at+radial(t*TAU,r*.19f))
                }
            }
            "30-loading-radar" -> {
                drawCircle(tint, r, style = Stroke(r*.09f))
                drawArc(tint.copy(.25f), 360*t-65, 65f, true)
                drawLine(tint, center, center + radial(t*TAU, r), r*.12f)
                drawCircle(tint, r*.1f, center+Offset(-r*.32f, r*.5f))
            }
            "30-loading-water" -> {
                drawCircle(tint, r, style = Stroke(r*.09f))
                clipRect(top = size.height*(.5f+.5f*cos(t*TAU))) { drawCircle(tint, r) }
            }
            "30-loading-rocket" -> drawMark(fx, center+Offset(0f,r*cos(t*TAU)*.5f), r*.62f,t,tint)
            "30-loading-flip" -> scale(1f, max(.1f, abs(cos(t*TAU)))) { drawMark(fx,center,r,t,tint) }
            "30-loading-jelly" -> {
                drawCircle(tint, r*(.68f+.15f*sin(t*TAU)), center-Offset(r*.22f,0f))
                drawCircle(tint,r*.21f,center+Offset(r*.75f*cos(t*TAU),0f))
            }
            else -> drawMark(fx, center, r, t, tint)
        }
    }
}
