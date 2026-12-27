package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion
import cn.edu.haut.campus.core.model.MotionSlot
import cn.edu.haut.campus.core.model.MotionPath.*
import cn.edu.haut.campus.core.model.XiaxiaEffect
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterIsInstance
import kotlin.math.sin

@Composable
fun activeEffect(slot: MotionSlot): XiaxiaEffect? =
    if (LocalReducedMotion.current) null else LocalXiaxia.current.effect(slot)

/** 仅订阅原控件的交互源，不拦截触摸、读屏、键盘操作或延迟业务回调。 */
@Composable
fun Modifier.xiaxiaPress(source: InteractionSource, slot: MotionSlot = MotionSlot.BUTTON): Modifier {
    val effect = activeEffect(slot) ?: return this
    val phase = remember(effect, source) { Animatable(1f) }
    var streak by remember(effect, source) { mutableIntStateOf(0) }
    var anchor by remember(source) { mutableStateOf(Offset.Unspecified) }
    LaunchedEffect(source, effect) {
        source.interactions.filterIsInstance<PressInteraction>().collectLatest { event ->
            when (event) {
                is PressInteraction.Press -> {
                    if (effect.id == "29-button-balloon") {
                        streak = if (phase.value < 1f) (streak + 1).coerceAtMost(4) else 1
                    }
                    anchor = event.pressPosition
                    phase.snapTo(0f)
                    phase.animateTo(.28f, tween(105))
                }
                is PressInteraction.Release -> phase.animateTo(1f, tween(effect.duration, easing = LinearEasing))
                is PressInteraction.Cancel -> phase.snapTo(1f)
                else -> Unit
            }
        }
    }
    if (effect.issue == 29) {
        val colors = MaterialTheme.colorScheme
        return drawWithContent {
            drawButtonResponse(effect, phase.value, if (anchor.isSpecified) anchor else center, streak, colors)
        }
    }
    return feedback(effect, { phase.value }, { anchor })
}

/** 状态驱动，接到值变化才启动，初次装载与列表复用不模拟成功。 */
@Composable
fun Modifier.xiaxiaChange(slot: MotionSlot, value: Any?, onEnter: Boolean = false): Modifier {
    val effect = activeEffect(slot) ?: return this
    val phase = remember(effect) { Animatable(1f) }
    var first by remember(effect) { mutableStateOf(true) }
    LaunchedEffect(effect, value) {
        if (first && !onEnter) {
            first = false
        } else {
            phase.snapTo(0f)
            phase.animateTo(1f, tween(effect.duration, easing = LinearEasing))
        }
    }
    return feedback(effect, { phase.value }, { Offset.Unspecified })
}

@Composable
internal fun Modifier.feedback(
    fx: XiaxiaEffect,
    phase: () -> Float,
    anchor: () -> Offset
): Modifier {
    val tint = fx.tint(MaterialTheme.colorScheme.primary)
    val strong = fx.slot == MotionSlot.NAV || fx.slot == MotionSlot.COUNT || fx.slot == MotionSlot.CLOCK
    val amplitude = when (fx.slot) {
        MotionSlot.INPUT -> 0f
        MotionSlot.CARD, MotionSlot.BANNER -> .42f
        else -> 1f
    }
    return graphicsLayer {
        val t = phase()
        val p = if (t >= 1f) 0f else sin(t * TAU / 2) * amplitude
        val wobble = sin(t * TAU) * p
        val delta = anchor().let { if (it.isSpecified) it.x / size.width.coerceAtLeast(1f) - .5f else .35f }
        when (fx.path) {
            PRESS -> { scaleX = 1f-.05f*p; scaleY = 1f-.11f*p }
            TRACK -> { translationX = 12.dp.toPx()*delta*p; rotationZ = 3*wobble }
            ZOOM -> { scaleX = 1f+.056f*p; scaleY = scaleX }
            PULL -> { translationX = 18.dp.toPx()*delta*p; scaleX = 1f+.07f*p }
            GATHER -> { scaleX = 1f-.09f*p; scaleY = scaleX; rotationZ = -4*wobble }
            ORBIT -> { translationX = 5.dp.toPx()*wobble; translationY = -6.dp.toPx()*p }
            SLIDE -> translationX = 9.dp.toPx()*wobble
            LIFT -> translationY = -8.dp.toPx()*p
            REVEAL -> { alpha = 1f-.16f*p; translationX = 3.dp.toPx()*wobble }
            BOUNCE -> { scaleX = 1f+.065f*wobble; scaleY = 1f-.13f*wobble; translationY = 4.dp.toPx()*wobble }
            ROLL -> translationY = (if (strong) 10 else 4).dp.toPx()*wobble
            STRETCH -> { scaleX = 1f+.073f*p; scaleY = 1f-.08f*p }
            BURST -> { scaleX = 1f+.08f*wobble; scaleY = scaleX }
            FLIP -> { rotationX = (if (strong) 67 else 27)*wobble; cameraDistance = 24*density }
            ROCK -> rotationZ = (if (strong) 11 else 4)*wobble
        }
    }.drawWithContent {
        drawContent()
        val t = phase()
        if (t <= 0f || t >= 1f) return@drawWithContent
        val p = sin(t*TAU/2)
        val r = minOf(11.dp.toPx(), size.minDimension*.27f)
        val position = anchor().let { if (it.isSpecified) it else center }
        val centerX = when (fx.path) {
            SLIDE, REVEAL, ROLL -> t*size.width
            LIFT -> (t*.7f+.2f)*size.width
            else -> position.x
        }
        val y = when (fx.slot) {
            MotionSlot.INPUT, MotionSlot.NAV -> size.height-r
            MotionSlot.LIKE -> size.height*.34f
            else -> r + (1-t)*r*.5f
        }
        clipRect {
            val at = Offset(centerX.coerceIn(r, size.width-r), y)
            val paint = tint.copy(alpha = .72f*p)
            if (!fx.upstreamInteractive && size.minDimension > 0f) {
                val band = (r*2).coerceAtMost(size.height)
                val top = if (fx.slot == MotionSlot.INPUT) size.height-band else 0f
                inset(0f, top, 0f, size.height-top-band) { drawStoryboard(fx,t,paint) }
            } else if (fx.path == BURST || fx.path == GATHER) {
                repeat(7) { i ->
                    val distance = if (fx.path == BURST) t else 1f-t
                    drawMark(fx, position+radial(TAU*i/7, distance*size.minDimension*.65f), r*.42f, t, paint)
                }
            } else {
                drawMark(fx, at, r, t, paint)
            }
        }
    }
}
