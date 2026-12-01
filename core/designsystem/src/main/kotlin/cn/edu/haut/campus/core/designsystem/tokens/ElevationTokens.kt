package cn.edu.haut.campus.core.designsystem.tokens

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 全局阴影与高度层级 Token。
 */
object ElevationTokens {
    val None: Dp = 0.dp
    val Level0: Dp = 0.dp
    val Level1: Dp = 1.dp
    val Level2: Dp = 2.dp
    val Level3: Dp = 4.dp
    val Level4: Dp = 6.dp
    val Level5: Dp = 8.dp

    val Card: Dp = Level0
    val Well: Dp = Level0
    val HudSurface: Dp = Level2
    val SegmentedThumb: Dp = Level2
    val SwitchThumb: Dp = Level2
    val Dialog: Dp = Level4
}
