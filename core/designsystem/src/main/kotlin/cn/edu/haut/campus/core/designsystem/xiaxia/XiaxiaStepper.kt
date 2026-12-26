package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion
import cn.edu.haut.campus.core.model.*
import kotlin.math.*

/** 仅供本地草稿使用。短按和读屏点击交给原按钮，开始连调后吞掉抬手，避免再走一次点击。 */
@Composable
internal fun Modifier.repeatInDraft(active: Boolean, change: () -> Unit): Modifier {
    if (!active) return this
    val step by rememberUpdatedState(change)
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(pass = PointerEventPass.Initial)
            var delay = viewConfiguration.longPressTimeoutMillis
            var repeating = false
            while (true) {
                val stopped = withTimeoutOrNull(delay) {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val point = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!point.pressed || event.changes.size != 1 || point.isConsumed ||
                            (point.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                            if (repeating) point.consume()
                            break
                        }
                        if (awaitPointerEvent(PointerEventPass.Final).changes.any { it.isConsumed }) break
                    }
                    true
                }
                if (stopped == true) break
                step()
                delay = if (repeating) max(112L, delay - 24L) else 230L
                repeating = true
            }
        }
    }
}

/** 只接收合法的本地数值。横拖和游标仅在松手时提交一次，纵向手势留给页面滚动。 */
@Composable
fun XiaxiaStepper(value: Int, range: IntRange, unit: String, onDraft: (Int) -> Unit) {
    val fx = LocalXiaxia.current.effect(MotionSlot.COUNT)
    val drag = fx?.id == "38-count-drag"
    val glass = fx?.id == "38-count-glass"
    val rocker = fx?.id == "38-count-rocker"
    val capsule = fx?.id == "38-count-capsule"
    val scheme = MaterialTheme.colorScheme
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val quiet = LocalReducedMotion.current
    val current by rememberUpdatedState(value)
    val update by rememberUpdatedState(onDraft)
    var travelPx by remember(fx) { mutableFloatStateOf(0f) }
    var pull by remember(fx) { mutableFloatStateOf(0f) }
    var preview by remember(fx) { mutableStateOf<Int?>(null) }
    val shown = preview ?: value
    val phase = fx?.let { changePhase(it, shown) }
    val lift = animateFloatAsState(pull, if (quiet || pull != 0f) snap() else spring(.61f, 380f), label = "拉动回位")
    fun commit(next: Int) {
        if (next != current && next in range) update(next)
    }
    @Composable
    fun stepButton(direction: Int) {
        val plus = direction > 0
        val enabled = (value + direction) in range
        val action = { commit(current + direction) }
        FilledTonalIconButton(
            onClick = action, enabled = enabled,
            modifier = Modifier.size(48.dp).testTag(if (plus) "xiaxia_plus" else "xiaxia_minus")
                .semantics { contentDescription = if (plus) "增加一$unit" else "减少一$unit" }
                .repeatInDraft(enabled && fx?.id == "38-count-hold", action)
        ) { Text(if (plus) "+" else "−", style = MaterialTheme.typography.titleMedium) }
    }
    val handle = if (!drag && !glass) Modifier else Modifier.pointerInput(fx, range, rtl) {
        awaitEachGesture {
            val down = awaitFirstDown()
            val sign = if (rtl) -1f else 1f
            val half = (size.width * .5f - 20.dp.toPx()).coerceAtLeast(1f)
            travelPx = half
            fun read(x: Float) {
                val fraction = (.5f + sign*(x-size.width*.5f)/(2*half)).coerceIn(0f,1f)
                preview = range.first + ((range.last-range.first)*fraction).roundToInt()
            }
            var moving = false
            try {
                if (glass) read(down.position.x)
                while (true) {
                    val event = awaitPointerEvent()
                    val point = event.changes.singleOrNull() ?: break
                    if (point.isConsumed || point.id != down.id) break
                    val delta = point.position - down.position
                    if (!moving && abs(delta.y) > viewConfiguration.touchSlop && abs(delta.y) > abs(delta.x)) break
                    if (abs(delta.x) > viewConfiguration.touchSlop) moving = true
                    if (moving || (!point.pressed && glass)) {
                        point.consume()
                        if (glass) read(point.position.x) else pull = (delta.x / half).coerceIn(-1f,1f)
                    }
                    if (!point.pressed) {
                        if (glass) preview?.let(::commit)
                        else if (abs(pull) > .43f) commit(current + (pull*sign).sign.toInt())
                        break
                    }
                }
            } finally {
                pull = 0f
                preview = null
            }
        }
    }
    if (capsule && value == 0) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { stepButton(1) }
        return
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        if (!rocker) stepButton(-1)
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("xiaxia_count")
                .semantics(mergeDescendants = true) { contentDescription = "$shown$unit" }
                .then(if (drag) handle else Modifier)
                .background(scheme.primaryContainer.copy(.45f), if (capsule) CircleShape else MaterialTheme.shapes.medium)
                .drawBehind {
                    if (fx != null && phase != null) drawCounterFace(fx, shown, phase(), fx.tint(scheme.primary))
                    if (drag) {
                        val travel = (center.x-20.dp.toPx()).coerceAtLeast(1f)
                        for (i in listOf(-1,1)) {
                            val at = Offset(center.x + i*.43f*travel, center.y)
                            drawLine(scheme.primary.copy(if (pull*i>.43f) 1f else .42f),
                                at-Offset(0f, 17.dp.toPx()), at+Offset(0f, 17.dp.toPx()), 2.dp.toPx())
                        }
                    }
                }, contentAlignment = Alignment.Center) {
                val number = if (drag) Modifier.graphicsLayer {
                    translationX = lift.value * (travelPx + 20.dp.toPx() - size.width/2).coerceIn(0f, travelPx)
                }.background(scheme.primary, CircleShape).padding(horizontal = 8.dp, vertical = 3.dp) else Modifier
                XiaxiaNumber(shown, number, color = if (drag) scheme.onPrimary else scheme.onSurface,
                    minDigits = if (fx?.id == "38-count-flip") 2 else 1)
            }
            if (glass) {
                Canvas(Modifier.fillMaxWidth().height(48.dp).testTag("xiaxia_glass_rail").then(handle)) {
                    val half = (center.x-20.dp.toPx()).coerceAtLeast(1f)
                    val n = (range.last - range.first).coerceAtLeast(1)
                    val fraction = (shown - range.first).toFloat()/n
                    val glassX = center.x + (if (rtl) -1 else 1) * (fraction*2-1)*half
                    val ticks = n.coerceAtMost(20)
                    repeat(ticks+1) { i ->
                        val x = center.x + (2f*i/ticks - 1f)*half
                        val h = if (abs(x-glassX) < 12.dp.toPx()) 12.dp.toPx() else 6.dp.toPx()
                        drawLine(scheme.primary, Offset(x,center.y-h), Offset(x,center.y+h), 2.dp.toPx(), StrokeCap.Round)
                    }
                    val at = Offset(glassX,center.y)
                    drawCircle(scheme.primary.copy(.14f), 17.dp.toPx(), at)
                    drawCircle(scheme.primary, 17.dp.toPx(), at, style = Stroke(2.dp.toPx()))
                }
            }
        }
        if (rocker) Column { stepButton(1); stepButton(-1) } else stepButton(1)
    }
    val hint = when (fx?.id) {
        "38-count-drag" -> "左右拉过刻度，松手调整一$unit"
        "38-count-hold" -> "长按加减键可加速调整"
        "38-count-glass" -> "点按刻度或拖动游标，松手选定"
        else -> null
    }
    if (hint != null) Text(hint, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
}
