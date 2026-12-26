package cn.edu.haut.campus.feature.settings.root.ui

import androidx.compose.runtime.*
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
