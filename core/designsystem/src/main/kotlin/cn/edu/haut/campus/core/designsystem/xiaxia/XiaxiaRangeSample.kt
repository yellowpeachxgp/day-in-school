package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.key.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.model.XiaxiaEffect
import kotlin.math.roundToInt

private val HandleSize = 48.dp

/** 两端仅存在于试用区。业务滑杆仍走 XiaxiaSlider，没有范围回调或持久化入口。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun XiaxiaRangeSample(effect: XiaxiaEffect) {
    val mono = effect.id == "18-mono-slider"
    val divisions = if (mono) 100 else 80
    val gap = if (mono) 1 else 13
    var low by rememberSaveable(effect.id) { mutableIntStateOf(divisions / 5) }
    var high by rememberSaveable(effect.id) { mutableIntStateOf(divisions * 4 / 5) }
    val start = remember { MutableInteractionSource() }
    val end = remember { MutableInteractionSource() }
    val colors = MaterialTheme.colorScheme
    val accent = if (mono) colors.onSurface else colors.primary
    fun label(index: Int) = if (mono) "$index%" else "${100 + index * 10} 元"
    fun limits(lower: Boolean) = if (lower) 0..(high - gap) else (low + gap)..divisions
    fun adjust(lower: Boolean, target: Float): Boolean {
        if (!target.isFinite()) return false
        val next = target.roundToInt().coerceIn(limits(lower))
        if (next == (if (lower) low else high)) return false
        if (lower) low = next else high = next
        return true
    }

    Text("示例范围  ${label(low)} 至 ${label(high)}", style = MaterialTheme.typography.titleMedium)
    Box(Modifier.fillMaxWidth().testTag("xiaxia_slider")) {
        // 原生滑块负责绘制与触摸。其默认端点不知道最小间距，由下方两个同位置的节点接管语义与焦点。
        RangeSlider(
            value = low.toFloat()..high.toFloat(),
            valueRange = 0f..divisions.toFloat(),
            steps = divisions - 1,
            onValueChange = { next ->
                if (next.start.roundToInt() != low) adjust(true, next.start)
                else adjust(false, next.endInclusive)
            },
            modifier = Modifier.fillMaxWidth().focusProperties { canFocus = false }.clearAndSetSemantics {},
            startInteractionSource = start,
            endInteractionSource = end,
            startThumb = { RangeHandle(start, mono) },
            endThumb = { RangeHandle(end, mono) },
            track = {
                Canvas(Modifier.fillMaxWidth().height(HandleSize)) {
                    if (size.width <= 0f) return@Canvas
                    val from = Offset(size.width * low / divisions, center.y)
                    val to = Offset(size.width * high / divisions, center.y)
                    val width = if (mono) 3.dp.toPx() else 9.dp.toPx()
                    scale(if (layoutDirection == LayoutDirection.Rtl) -1f else 1f, 1f) {
                        drawLine(colors.onSurface.copy(.28f), Offset(0f, center.y), Offset(size.width, center.y),
                            width * if (mono) .5f else 1f, StrokeCap.Round)
                        drawLine(accent, from, to, width, StrokeCap.Round)
                        if (!mono) {
                            val shift = Offset(0f, width * .19f)
                            drawLine(Brush.horizontalGradient(listOf(Color.Transparent, Color.White, Color.Transparent),
                                from.x, to.x), from - shift, to - shift, width * .32f)
                        }
                    }
                }
            }
        )
        RangeEndpoint(start, "下限", label(low), low, divisions, limits(true)) { adjust(true, it) }
        RangeEndpoint(end, "上限", label(high), high, divisions, limits(false)) { adjust(false, it) }
    }
    Text("拖动两端试用。应用后，单值滑杆仍只调一个数值。", style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant)
}

@Composable
private fun BoxScope.RangeEndpoint(
    source: MutableInteractionSource,
    name: String,
    value: String,
    current: Int,
    divisions: Int,
    limits: IntRange,
    adjust: (Float) -> Boolean
) {
    val right = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    Spacer(
        Modifier.align(BiasAlignment(2f * current / divisions - 1f, 0f)).size(HandleSize)
            .semantics(mergeDescendants = true) {
                contentDescription = name
                stateDescription = value
                progressBarRangeInfo = ProgressBarRangeInfo(
                    current.toFloat(), limits.first.toFloat()..limits.last.toFloat(),
                    (limits.last - limits.first - 1).coerceAtLeast(0)
                )
                setProgress(action = adjust)
            }
            .onKeyEvent { event ->
                val target = when (event.key) {
                    Key.DirectionRight -> current + right
                    Key.DirectionLeft -> current - right
                    Key.DirectionUp -> current + 1
                    Key.DirectionDown -> current - 1
                    Key.MoveHome -> limits.first
                    Key.MoveEnd -> limits.last
                    else -> return@onKeyEvent false
                }
                if (event.type == KeyEventType.KeyDown) adjust(target.toFloat())
                true
            }
            .focusable(interactionSource = source)
    )
}

@Composable
private fun RangeHandle(source: MutableInteractionSource, mono: Boolean) {
    val dragging by source.collectIsDraggedAsState()
    val focused by source.collectIsFocusedAsState()
    val pressed by source.collectIsPressedAsState()
    val colors = MaterialTheme.colorScheme
    val accent = if (mono) colors.onSurface else colors.primary
    Canvas(Modifier.size(HandleSize)) {
        val r = size.minDimension * if (mono) .22f else .29f
        if (dragging || focused || pressed) {
            drawCircle(accent.copy(.18f), r * 1.48f)
            drawCircle(accent, r * 1.48f, style = Stroke(r * .1f))
        }
        drawCircle(colors.surface, r)
        if (!mono) {
            drawCircle(Brush.linearGradient(listOf(Color.White, accent, colors.onPrimary, accent),
                center - Offset(r, r), center + Offset(r, r)), r)
            drawCircle(accent, r * .47f)
            drawCircle(colors.onPrimary, r * .25f)
        }
        drawCircle(accent, r, style = Stroke(r * .16f))
    }
}
