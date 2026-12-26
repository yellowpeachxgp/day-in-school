package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.animation.core.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion
import cn.edu.haut.campus.core.model.MotionSlot
import kotlin.math.abs
import kotlin.math.sin

/** 复用宿主的连续拖动坐标，手指未松开时也能显示选框的位移和方向。 */
@Composable
fun navigationTravel(default: AnimationSpec<Float>): AnimationSpec<Float> {
    val fx = activeEffect(MotionSlot.NAV) ?: return default
    return when (fx.id) {
        "37-nav-spring" -> spring(.49f, 390f)
        "37-nav-ink" -> spring(.68f, 280f)
        "37-nav-island" -> spring(.58f, 440f)
        "37-nav-lens", "37-nav-spotlight" -> tween(235, easing = LinearOutSlowInEasing)
        "37-nav-flip", "37-nav-bookmark" -> tween(275, easing = FastOutSlowInEasing)
        else -> tween(fx.duration.coerceAtMost(370))
    }
}

@Composable
fun Modifier.xiaxiaNav(index: Int, position: Float): Modifier {
    val fx = LocalXiaxia.current.effect(MotionSlot.NAV) ?: return this
    if (fx.issue != 37) return xiaxiaChange(MotionSlot.NAV, index)
    val reduced = LocalReducedMotion.current
    val color = fx.tint(MaterialTheme.colorScheme.primary)
    val delta = if (reduced) 0f else (index-position).coerceIn(-1f,1f)
    val travel = abs(delta)
    val pulse = if (reduced) 0f else abs(sin(position*TAU*.5f))
    return graphicsLayer {
        when (fx.id) {
            "37-nav-label" -> scaleX = 1f-.47f*pulse
            "37-nav-island" -> translationY = -size.height*.16f*pulse
            "37-nav-spring" -> { scaleX = 1f+.15f*pulse; scaleY = 1f-.22f*pulse }
            "37-nav-flip" -> { rotationY = 82*pulse; cameraDistance = 26*density }
            "37-nav-orbit" -> { rotationZ = -delta*7; translationY = -size.height*.18f*pulse }
            "37-nav-bookmark" -> { scaleY = 1f-.35f*pulse; translationY = size.height*.18f*pulse }
            "37-nav-split" -> scaleX = 1f-.34f*pulse
            "37-nav-ink" -> scaleX = 1f+travel*.24f
        }
    }.drawWithContent {
        val w = size.width
        val h = size.height
        if (w <= 0 || h <= 0) return@drawWithContent
        val haze = color.copy(.19f)
        when (fx.id) {
            "37-nav-split" -> {
                val gap = w*.2f*pulse
                for (sign in listOf(-1,1)) drawCircle(haze, size.minDimension*.4f, center+Offset(sign*gap,0f))
            }
            "37-nav-ink" -> {
                val end = center-Offset(delta*w*.66f,0f)
                drawLine(haze, end, center, h*.48f, StrokeCap.Round)
                drawCircle(haze, h*(.32f-.12f*travel), end)
            }
            "37-nav-island" -> drawRoundRect(haze, Offset(0f,h*.65f), Size(w,h*.35f), CornerRadius(h*.2f))
        }
        drawContent()
        val stroke = 2.dp.toPx()
        when (fx.id) {
            "37-nav-label" -> drawRoundRect(color, Offset(w*.3f,h-stroke*2), Size(w*.4f,stroke), CornerRadius(stroke))
            "37-nav-spring" -> {
                val end = Offset(center.x-w*delta*.4f,h-stroke*2)
                drawLine(color, Offset(center.x,h-stroke*2), end, stroke, StrokeCap.Round)
                drawCircle(color, stroke*1.35f,end)
            }
            "37-nav-lens" -> drawRoundRect(Brush.linearGradient(listOf(color.copy(.38f),color.copy(.04f),color.copy(.25f))),
                cornerRadius = CornerRadius(h/2), style = Stroke(stroke))
            "37-nav-orbit" -> {
                val angle = position*TAU
                drawCircle(color, stroke*1.3f, center + Offset(kotlin.math.cos(angle)*w*.42f, sin(angle)*h*.42f))
            }
            "37-nav-bookmark" -> drawRoundRect(color, Offset(w*.38f,0f), Size(w*.24f,stroke*2), CornerRadius(stroke))
            "37-nav-spotlight" -> drawCircle(Brush.radialGradient(listOf(color.copy(.32f),color.copy(0f)),
                center+Offset(w*delta*.35f,0f), w*.5f), w*.5f)
            else -> Unit
        }
    }
}
