package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion
import cn.edu.haut.campus.core.model.XiaxiaEffect
import kotlin.math.*

internal val XiaxiaEffect.hasDial: Boolean
    get() = issue == 34 || when (id) {
        "04-rm23-01", "07-rm09-03", "10-aluminum-light", "10-soft-volume",
        "17-ice-knob", "19-neumorph-slider", "21-diffuse-dial" -> true
        else -> false
    }

private val dialSize = 64.dp
private const val SWEEP = TAU * .75f
private fun angle(offset: Offset) = atan2(offset.x, -offset.y)

// 沿最短方向跨过底部断点，避免从最大值突然跳到最小值。
internal fun dialDelta(from: Float, to: Float): Float {
    val delta = to - from
    return when {
        delta > TAU / 2 -> delta - TAU
        delta < -TAU / 2 -> delta + TAU
        else -> delta
    } / SWEEP
}

internal fun dialValue(fraction: Float, range: ClosedFloatingPointRange<Float>, steps: Int): Float {
    val p = fraction.coerceIn(0f, 1f)
    val resolved = if (steps == 0) p else (p * (steps + 1)).roundToInt().toFloat() / (steps + 1)
    return (range.start + (range.endInclusive - range.start) * resolved).coerceIn(range)
}

/** 旋钮位于滑杆起始侧的内边距。两种手势共享业务值，焦点、读屏与方向键仍归原滑杆。 */
@Composable
internal fun Modifier.withDial(
    fx: XiaxiaEffect, fraction: Float, range: ClosedFloatingPointRange<Float>, steps: Int,
    onChange: (Float) -> Unit, onFinish: (() -> Unit)?
): Modifier {
    val current by rememberUpdatedState(fraction)
    val update by rememberUpdatedState(onChange)
    val finish by rememberUpdatedState(onFinish)
    val scheme = MaterialTheme.colorScheme
    val quiet = LocalReducedMotion.current
    val direction = LocalLayoutDirection.current
    val trailing = animateFloatAsState(fraction, when {
        quiet -> snap()
        fx.id == "34-knob-jelly" -> spring(.36f, 380f)
        fx.id == "34-knob-flywheel" -> spring(.68f, 85f)
        else -> spring(.86f, 400f)
    }, label = "旋钮装饰回弹")
    return heightIn(min = dialSize).drawWithContent {
        drawContent()
        val half = min(dialSize.toPx(), size.minDimension) / 2
        val at = Offset(if (direction == LayoutDirection.Rtl) size.width - half else half, center.y)
        drawDial(fx, at, half * .94f, fraction, if (quiet) fraction else trailing.value,
            scheme.primary, scheme.onPrimary, scheme.surface, scheme.onSurface)
    }.pointerInput(fx.id, range, steps, direction) {
        awaitEachGesture {
            val down = awaitFirstDown()
            val half = min(dialSize.toPx(), min(size.width, size.height).toFloat()) / 2
            val at = Offset(if (direction == LayoutDirection.Rtl) size.width - half else half, size.height / 2f)
            val start = down.position - at
            if (start.getDistance() !in half * .23f..half) return@awaitEachGesture
            down.consume()
            var last: Float? = angle(start)
            var drag = false
            var progress = current
            var sent = dialValue(current, range, steps)
            fun send(p: Float) {
                val next = dialValue(p, range, steps)
                if (sent != next) {
                    sent = next
                    update(next)
                }
            }
            while (true) {
                val event = awaitPointerEvent()
                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                if (change.isConsumed || event.changes.size > 1) break
                val pos = change.position - at
                change.consume()
                if (!change.pressed) {
                    if (!drag) {
                        val target = angle(start) / SWEEP + .5f
                        if (target !in 0f..1f) break
                        send(target)
                    }
                    finish?.invoke()
                    break
                }
                if (!drag && (pos - start).getDistance() < viewConfiguration.touchSlop) continue
                drag = true
                // 穿过轴心时重新取角，避免一次拖动产生半圈跳变。
                val next = if (pos.getDistance() < half * .23f) null else angle(pos)
                val previous = last
                if (previous != null && next != null) {
                    progress = (progress + dialDelta(previous, next)).coerceIn(0f, 1f)
                    send(progress)
                }
                last = next
            }
        }
    }.padding(start = dialSize + 4.dp)
}

internal fun DrawScope.drawDial(
    fx: XiaxiaEffect, at: Offset, r: Float, p: Float, follow: Float,
    face: Color, pointer: Color, paper: Color, ink: Color
) {
    if (r <= 0f) return
    val a = TAU * .375f + p * SWEEP
    val phase = follow * TAU
    val accent = fx.tint(face)
    fun pin(angle: Float, dist: Float) = at + radial(angle, dist * r)
    val count = when (fx.id) {
        "34-knob-detent" -> 10
        "34-knob-gear" -> 16
        "34-knob-windup" -> 21
        else -> 30
    }
    val bounds = at - Offset(r * .82f, r * .82f)
    val arcSize = Size(r * 1.64f, r * 1.64f)
    drawArc(ink.copy(.18f), 135f, 270f, false, bounds, arcSize, style = Stroke(r * .06f))
    drawArc(face, 135f, 270f * p, false, bounds, arcSize, style = Stroke(r * .08f, cap = StrokeCap.Round))
    for (i in 0..count) {
        val t = i.toFloat() / count
        val alpha = TAU * .375f + t * SWEEP
        val active = abs(t - p) <= .5f / count
        drawLine(if (active || t <= p) face else ink.copy(.45f), pin(alpha, .9f),
            pin(alpha, if (active || i % 5 == 0) 1f else .95f), r * if (active) .072f else .035f)
    }
    val spring = (follow - p).coerceIn(-.15f, .15f)
    val jelly = if (fx.id == "34-knob-jelly") spring else 0f
    val rx = (.66f + jelly) * r
    val ry = (.66f - jelly) * r
    drawOval(face, at - Offset(rx, ry), Size(rx * 2, ry * 2))
    when (fx.id) {
        "34-knob-detent" -> drawCircle(pointer, r * .12f, pin(TAU * .375f + (p * count).roundToInt() * SWEEP / count, .45f))
        "34-knob-jelly" -> drawOval(pointer.copy(.58f), at - Offset(.42f * rx, .66f * ry), Size(rx * .54f, ry * .28f))
        "34-knob-aperture" -> {
            val open = .08f + p * .32f
            repeat(8) {
                val t = it * TAU / 8 + phase
                drawLine(pointer.copy(.64f), pin(t, open), pin(t + .86f, .64f), r * .055f)
            }
            drawCircle(paper, r * open, at)
        }
        "34-knob-gear" -> repeat(12) {
            val t = it * TAU / 12 - phase
            drawLine(face, pin(t, .59f), pin(t, .75f), r * .14f)
            if (it % 3 == 0) drawCircle(pointer, r * .06f, pin(t, .34f))
        }
        "34-knob-capsule" -> repeat(7) {
            val t = it * TAU / 7 + phase
            val ball = pin(t, .42f) + Offset(0f, .1f * r * (1f - p))
            drawCircle(pointer, .135f * r, ball)
            drawCircle(accent, .078f * r, ball - Offset(0f, r * .045f))
        }
        "34-knob-temperature" -> {
            drawCircle(Color(0xFF3487E6), r * .11f, pin(TAU * .34f, .95f))
            drawCircle(Color(0xFFF37047), r * .11f, pin(TAU * .16f, .95f))
            drawCircle(pointer, r * .34f, at)
            drawCircle(androidx.compose.ui.graphics.lerp(Color(0xFF3487E6), Color(0xFFF37047), p), r * .27f, at)
        }
        "34-knob-amplifier" -> {
            repeat(34) {
                val t = it * TAU / 34 + phase
                drawLine(pointer.copy(.54f), pin(t, .5f), pin(t, .61f), r * .035f)
            }
            drawLine(pointer, at, pin(a, .49f), r * .085f, StrokeCap.Round)
        }
        "34-knob-flywheel" -> repeat(5) {
            val t = it * TAU / 5 + phase * 2
            drawLine(pointer.copy(.65f), pin(t, .13f), pin(t + .38f, .52f), r * .09f, StrokeCap.Round)
        }
        "34-knob-vinyl" -> {
            repeat(4) { drawCircle(pointer.copy(.35f), (.31f + it * .09f) * r, at, style = Stroke(r * .03f)) }
            drawCircle(pointer, r * .23f, at)
            drawCircle(face, r * .058f, pin(phase * 2, .12f))
        }
        "34-knob-windup" -> {
            var last = at
            repeat(54) { i ->
                val end = pin(i * (.24f + .17f * follow), .56f * (i + 1) / 54)
                drawLine(pointer, last, end, r * .049f, StrokeCap.Round)
                last = end
            }
        }
        else -> drawMark(fx, at, r * .44f, p, pointer)
    }
    drawLine(pointer, pin(a, .48f), pin(a, .63f), r * .09f, StrokeCap.Round)
    drawCircle(face, r * .075f, pin(a, .83f))
}
