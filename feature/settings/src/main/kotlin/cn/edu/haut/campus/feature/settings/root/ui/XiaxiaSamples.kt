package cn.edu.haut.campus.feature.settings.root.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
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
