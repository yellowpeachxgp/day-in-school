package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.abs
import kotlin.math.roundToInt

/** 底栏和分段控件都按视觉顺序命中。横拖仍逐项切换，松手不再重复提交已经划过的最后一项。 */
@Composable
fun Modifier.navigationGesture(
    count: Int,
    selectedIndex: Int,
    onPress: (Boolean) -> Unit,
    onPosition: (Float?) -> Unit,
    onSelect: (Int) -> Unit
): Modifier {
    if (count <= 0) return this
    val selected by rememberUpdatedState(selectedIndex)
    val press by rememberUpdatedState(onPress)
    val position by rememberUpdatedState(onPosition)
    val select by rememberUpdatedState(onSelect)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return pointerInput(count, rtl) {
        awaitEachGesture {
            val down = awaitFirstDown()
            val width = size.width.toFloat().coerceAtLeast(1f)
            fun slot(x: Float) = (if (rtl) width-x else x) * count / width
            val initial = slot(down.position.x).toInt().coerceIn(0, count-1)
            var hovered = initial
            var sent = selected
            var dragging = false
            press(true)
            try {
                while (true) {
                    val point = awaitPointerEvent().changes.singleOrNull() ?: break
                    if (point.id != down.id || point.isConsumed) break
                    val delta = point.position - down.position
                    if (!dragging) {
                        if (abs(delta.y) > viewConfiguration.touchSlop && abs(delta.y) > abs(delta.x)) break
                        dragging = abs(delta.x) > viewConfiguration.touchSlop * .45f && abs(delta.x) > abs(delta.y)
                    }
                    if (!point.pressed) {
                        if (point.changedToUp()) {
                            point.consume()
                            val final = if (dragging) (slot(point.position.x) - .5f).roundToInt()
                                .coerceIn(0, count-1) else initial
                            if (!dragging || final != sent) select(final)
                        }
                        break
                    }
                    if (dragging) {
                        point.consume()
                        val fraction = (slot(point.position.x) - .5f).coerceIn(0f, (count-1).toFloat())
                        position(fraction)
                        val next = fraction.roundToInt()
                        if (next != hovered) {
                            hovered = next
                            if (next != sent) {
                                sent = next
                                select(next)
                            }
                        }
                    }
                }
            } finally {
                press(false)
                position(null)
            }
        }
    }
}
