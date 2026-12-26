package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion
import cn.edu.haut.campus.core.model.*
import kotlin.math.*

/** 只在已有值变动时播放一次。恢复组合或切换款式不会伪造一次操作。 */
@Composable
internal fun changePhase(fx: XiaxiaEffect, value: Any?): () -> Float {
    val reduced = LocalReducedMotion.current
    val phase = remember(fx, reduced) { Animatable(1f) }
    var previous by remember(fx, reduced) { mutableStateOf(value) }
    LaunchedEffect(phase, value) {
        if (!reduced && previous != value) {
            previous = value
            phase.snapTo(0f)
            phase.animateTo(1f, tween(fx.duration, easing = LinearEasing))
        }
    }
    return { phase.value }
}

@Composable
fun XiaxiaNumber(
    value: Int, modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.titleLarge,
    color: Color = LocalContentColor.current, minDigits: Int = 1
) {
    val fx = LocalXiaxia.current.effect(MotionSlot.COUNT)
    val label = value.toString().padStart(minDigits, '0')
    if (fx?.issue != 38) {
        Text(label, modifier.xiaxiaChange(MotionSlot.COUNT, value), color, style = style)
        return
    }
    val phase = changePhase(fx, value)
    var previous by remember(fx) { mutableIntStateOf(value) }
    var direction by remember(fx) { mutableIntStateOf(1) }
    LaunchedEffect(fx, value) {
        direction = if (value < previous) -1 else 1
        previous = value
    }
    val digits = modifier.graphicsLayer {
        val t = phase()
        val p = if (t == 1f) 0f else sin(t * TAU / 2)
        when (fx.id) {
            "38-count-roll" -> translationY = direction * size.height * .45f * sin(TAU * t) * (1f - t)
            "38-count-drop" -> { scaleX = 1f + .12f*p; scaleY = 1f - .14f*p }
            "38-count-flip" -> { rotationX = direction * 84f*p; cameraDistance = 16*density }
            "38-count-rocker" -> rotationZ = direction * 12f*p
            "38-count-drag" -> translationX = direction * p * size.width * .15f
            "38-count-stack" -> translationY = -direction * p * size.height * .27f
            "38-count-capsule" -> scaleX = 1f + .19f*p
            else -> { scaleX = 1f + .1f*p; scaleY = scaleX }
        }
    }.drawWithContent {
        val t = phase()
        if (fx.id == "38-count-matrix" && value >= 0) {
            drawMatrix(label, t, color)
        } else {
            drawContent()
            if (fx.id == "38-count-flip") {
                drawLine(color.copy(.35f), Offset(0f,center.y), Offset(size.width,center.y), size.height*.035f)
            }
        }
    }
    Text(label, digits, color, style = style.copy(fontFamily = FontFamily.Monospace))
}

// 5×7 点阵。沿用原 Text 的布局、字号与语义，避免额外的读屏节点。
private val glyphs = arrayOf(
    intArrayOf(14,17,19,21,25,17,14), intArrayOf(4,12,4,4,4,4,14),
    intArrayOf(14,17,1,2,4,8,31), intArrayOf(30,1,1,14,1,1,30),
    intArrayOf(2,6,10,18,31,2,2), intArrayOf(31,16,16,30,1,1,30),
    intArrayOf(14,16,16,30,17,17,14), intArrayOf(31,1,2,4,8,8,8),
    intArrayOf(14,17,17,14,17,17,14), intArrayOf(14,17,17,15,1,1,14),
    intArrayOf(0,4,4,0,4,4,0)
)

internal fun DrawScope.drawMatrix(label: String, t: Float, ink: Color) {
    val cell = min(size.height / 9f, size.width / (6f * label.length))
    if (cell <= 0f) return
    val start = center - Offset((label.length * 3f - .5f) * cell, 3f * cell)
    label.forEachIndexed { i, char ->
        val glyph = glyphs[char.digitToIntOrNull() ?: 10]
        for (row in 0..6) {
            val beat = ((t * 1.9f - row * .14f).coerceIn(0f,1f))
            val jump = if (beat == 0f || beat == 1f) 0f else sin(beat*TAU/2)
            for (column in 0..4) {
                val lit = glyph[row] and (16 shr column) != 0
                val at = start + Offset((i * 6 + column) * cell, (row - jump * .72f) * cell)
                drawCircle(if (lit) ink else ink.copy(.1f), cell * .435f, at)
            }
        }
    }
}

/** 第 38 期附属图形。文字区域独立，读数不随装饰消失。 */
internal fun DrawScope.drawCounterFace(fx: XiaxiaEffect, value: Int, t: Float, accent: Color) {
    val r = size.minDimension / 2
    val p = if (t >= 1f) 0f else sin(t*TAU/2)
    if (r <= 0f) return
    when (fx.id) {
        "38-count-stack" -> repeat(value.coerceIn(1, 5)) { i ->
            val offset = Offset(0f, (i-2)*r*.12f)
            drawRoundRect(accent.copy(.24f+i*.08f), center+offset-Offset(.9f*r,.63f*r),
                Size(1.8f*r,1.26f*r), CornerRadius(.18f*r), style = Stroke(r*.042f))
        }
        "38-count-drop" -> {
            val at = center + Offset((1f-t)*size.width*.45f, -p*r*.78f)
            drawCircle(accent.copy(p), r*.19f, at)
            drawCircle(accent.copy(.6f*p), r*.1f, at+Offset(r*.22f,0f))
        }
        "38-count-hold" -> for (i in -2..2) {
            drawCircle(accent.copy(if (i == value % 5 - 2) 1f else .25f), .06f*r,
                center+Offset(i*r*.3f,r*.84f))
        }
        "38-count-roll", "38-count-flip" -> {
            for (s in listOf(-1, 1)) {
                val x = center.x + s*size.width*.41f
                drawLine(accent.copy(.5f), Offset(x,r*.5f), Offset(x,r*1.5f), r*.055f)
            }
        }
        else -> Unit
    }
}
