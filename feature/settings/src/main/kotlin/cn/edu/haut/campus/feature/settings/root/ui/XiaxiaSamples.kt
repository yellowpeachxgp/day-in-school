package cn.edu.haut.campus.feature.settings.root.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaSlider
import cn.edu.haut.campus.core.designsystem.xiaxia.xiaxiaProgress
import kotlin.math.roundToInt
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaCountdown
import kotlinx.coroutines.delay
import androidx.compose.runtime.saveable.rememberSaveable
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaStepper
import cn.edu.haut.campus.core.model.XiaxiaEffect

@Composable
internal fun CounterSample(effect: XiaxiaEffect?) {
    val range = when (effect?.id) {
        "38-count-stack", "38-count-glass" -> 1..5
        "38-count-capsule", "38-count-drop" -> 0..9
        else -> 0..99
    }
    val initial = when (effect?.id) {
        "38-count-stack" -> 3
        "38-count-glass", "38-count-rocker" -> 2
        "38-count-drop", "38-count-matrix" -> 4
        "38-count-flip" -> 7
        "38-count-drag" -> 10
        "38-count-hold" -> 9
        else -> 1
    }
    var number by rememberSaveable(effect?.id) { mutableIntStateOf(initial) }
    XiaxiaStepper(number, range, "项") { number = it }
}

@Composable
internal fun ClockSample() {
    val quiet = XPeachTheme.reducedMotion
    var seconds by rememberSaveable { mutableLongStateOf(1500L) }
    var playing by remember(quiet) { mutableStateOf(false) }
    fun advance() { seconds = if (seconds == 0L) 1500L else seconds - 1 }
    LaunchedEffect(playing) {
        while (playing) {
            delay(1000)
            advance()
            if (seconds == 0L) playing = false
        }
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        XiaxiaCountdown(seconds)
        Row {
            if (!quiet) TextButton({ playing = !playing }, Modifier.testTag("xiaxia_clock_play")) {
                Text(if (playing) "暂停" else "试走")
            }
            TextButton({ playing = false; advance() }, Modifier.testTag("xiaxia_clock_step")) {
                Text("下一秒")
            }
        }
    }
}

/** 档位、温度和积木数量只作用于示例。业务页面仍自行决定范围与步长。 */
@Composable
internal fun SliderSample(effect: XiaxiaEffect?, position: Float, onPosition: (Float) -> Unit) {
    val divisions = when (effect?.id) {
        "33-slider-snap" -> 4
        "33-slider-temperature" -> 12
        "33-slider-blocks" -> 8
        else -> 0
    }
    val index = (position * divisions).roundToInt()
    val fraction = if (divisions == 0) position else index.toFloat() / divisions
    val readout = when (effect?.id) {
        "33-slider-snap" -> listOf("0.5 倍", "1 倍", "1.5 倍", "2 倍", "3 倍")[index]
        "33-slider-temperature" -> "${16 + index} ℃"
        "33-slider-blocks" -> "$index / 8 块"
        else -> "${(fraction * 100).roundToInt()}%"
    }
    LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth()
        .xiaxiaProgress(fraction).height(SizeTokens.ProgressTrackDefault))
    XiaxiaSlider(fraction, onPosition, steps = (divisions - 1).coerceAtLeast(0),
        modifier = Modifier.semantics {
            contentDescription = "调整预览进度"
            stateDescription = readout
        }.testTag("xiaxia_slider"))
    Text("试调 $readout · 只改变示例数值", style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
}
