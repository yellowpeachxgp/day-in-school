package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.model.MotionSlot
import cn.edu.haut.campus.core.model.XiaxiaEffect
import kotlin.math.*

/** 装饰只接收编辑序号和方向，不接管输入法、选区、组合文本或搜索动作。 */
@Composable
fun Modifier.xiaxiaSearchInput(value: String): Modifier {
    val fx = activeEffect(MotionSlot.INPUT) ?: return this
    if (fx.issue != 22 && fx.id != "15-typewriter" && fx.id != "15-search-keys") {
        return xiaxiaChange(MotionSlot.INPUT, value)
    }
    val phase = remember(fx) { Animatable(1f) }
    var previous by remember(fx) { mutableIntStateOf(-1) }
    var stroke by remember(fx) { mutableIntStateOf(0) }
    var erasing by remember(fx) { mutableStateOf(false) }
    LaunchedEffect(fx, value) {
        val length = previous
        previous = value.length
        if (length < 0) return@LaunchedEffect
        erasing = value.length < length
        stroke = (stroke + 1) % 10
        phase.snapTo(0f)
        phase.animateTo(1f, tween(fx.duration, easing = LinearEasing))
    }
    val ink = MaterialTheme.colorScheme.primary
    return drawWithContent {
        drawContent()
        val t = phase.value
        if (t >= 1f || size.minDimension <= 0f) return@drawWithContent
        clipRect {
            scale(if (layoutDirection == LayoutDirection.Rtl) -1f else 1f, 1f) {
                drawTyping(fx, stroke, erasing, t, ink)
            }
        }
    }
}

internal fun DrawScope.drawTyping(fx: XiaxiaEffect, stroke: Int, erasing: Boolean, t: Float, ink: Color) {
    val r = min(7.dp.toPx(), size.minDimension * .125f)
    val alpha = ((1f-t)*3f).coerceIn(0f, 1f)
    val hit = sin(t * TAU * .5f)
    val c = ink.copy(alpha)
    val accent = fx.tint(ink).copy(.8f * alpha)
    val w = min(r*19, size.width*.72f)
    val bottom = size.height - r*.42f
    val start = center.x - w*.5f
    val key = if (erasing) 9 - stroke else stroke
    val x = start + w*(key+.5f)/10
    val span = w/10
    when (fx.id) {
        "22-keyboard-cat" -> {
            val side = if (key%2 == 0) -1 else 1
            val at = Offset(center.x+side*r*.4f, bottom-r*(.84f+.25f*hit))
            for (s in listOf(-1, 1)) {
                drawLine(c, at+Offset(s*r*.58f,0f), at+Offset(s*r*.76f,-r*.78f), .45f*r, StrokeCap.Round)
            }
            drawOval(c, at-Offset(r,r*.68f), Size(2*r,1.48f*r))
            for (s in listOf(-1, 1)) {
                drawCircle(if (ink.red > .5f) Color.Black.copy(alpha) else Color.White.copy(alpha),
                    r*.12f, at+Offset(s*r*.39f,0f))
                drawMark(fx, Offset(center.x+s*1.72f*r, bottom - r*(if (side == s) 1.05f-.69f*hit else .64f)),
                    r*.54f, t, accent)
            }
        }
        "22-keyboard-garden" -> repeat(3) { i ->
            val growth = ((if (erasing) 1f-t else t)*2.6f-i*.36f).coerceIn(0f,1f)
            val foot = Offset(x + (i-1)*r*1.55f, bottom)
            val head = foot + Offset(sin(t*TAU+i)*r*.28f, -growth*r*(1f+.36f*(i%2)))
            drawLine(c, foot, head, r*.12f, StrokeCap.Round)
            drawMark(fx, head, r*.68f*growth, t, accent)
        }
        "22-keyboard-melody" -> repeat(10) { i ->
            val distance = abs(key-i)
            val wave = max(0f, sin((t-distance*.09f)*TAU)) / (1f+distance*.38f)
            val height = r*(.42f+wave*1.42f)
            drawRoundRect(if (key == i) c else accent.copy(alpha*.48f),
                Offset(start+i*span,bottom-height), Size(span*.78f,height), CornerRadius(r*.18f))
        }
        "22-keyboard-laser" -> {
            val direction = if (erasing) -1 else 1
            val beam = center.x + direction*(t-.5f)*w
            repeat(9) { i ->
                val at = Offset(beam-direction*i*w*.035f, bottom-r*.25f)
                drawLine(c.copy(alpha*(1f-i*.1f)), at, at-Offset(direction*w*.035f,0f), .25f*r, StrokeCap.Round)
            }
            drawCircle(c,r*.38f,Offset(beam,bottom-r*.25f))
        }
        else -> {
            val keys = if (fx.id == "15-search-keys") 2 else 10
            for (i in 0 until keys) {
                val step = if (keys == 2) span*1.25f else span
                val pressed = key % keys == i
                val pos = Offset(center.x+(i-keys*.5f)*step,bottom-r*(if (pressed) 1.42f-.72f*hit else 1.05f))
                val cap = Size(step*.8f,r*.68f)
                drawRoundRect(if (pressed) c else accent.copy(alpha*.43f), pos, cap, CornerRadius(r*.17f))
                if (pressed) drawLine(c, pos+Offset(0f,r*.9f),pos+Offset(cap.width,r*.9f),r*.14f)
            }
        }
    }
}
