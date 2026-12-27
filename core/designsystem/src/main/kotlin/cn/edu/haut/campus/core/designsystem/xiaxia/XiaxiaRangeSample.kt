package cn.edu.haut.campus.core.designsystem.xiaxia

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
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.model.XiaxiaEffect
import kotlin.math.roundToInt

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

    Text("示例范围  ${label(low)} 至 ${label(high)}", style = MaterialTheme.typography.titleMedium)
    RangeSlider(
        value = low.toFloat()..high.toFloat(),
        valueRange = 0f..divisions.toFloat(),
        steps = divisions - 1,
        onValueChange = { next ->
            // 按被操作的端点限幅。触摸、键盘和读屏操作均不能推移另一端。
            val from = next.start.roundToInt()
            val to = next.endInclusive.roundToInt()
            if (from != low) low = from.coerceIn(0, high - gap)
            else high = to.coerceIn(low + gap, divisions)
        },
        modifier = Modifier.fillMaxWidth().testTag("xiaxia_slider"),
        startThumbInteractionSource = start,
        endThumbInteractionSource = end,
        startThumb = { RangeHandle(start, mono, "下限 ${label(low)}") },
        endThumb = { RangeHandle(end, mono, "上限 ${label(high)}") },
        track = {
            Canvas(Modifier.fillMaxWidth().height(48.dp)) {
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
    Text("拖动两端试用。应用后，单值滑杆仍只调一个数值。", style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant)
}

@Composable
private fun RangeHandle(source: MutableInteractionSource, mono: Boolean, label: String) {
    val dragging by source.collectIsDraggedAsState()
    val focused by source.collectIsFocusedAsState()
    val pressed by source.collectIsPressedAsState()
    val colors = MaterialTheme.colorScheme
    val accent = if (mono) colors.onSurface else colors.primary
    Canvas(Modifier.size(48.dp).semantics { stateDescription = label }) {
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
