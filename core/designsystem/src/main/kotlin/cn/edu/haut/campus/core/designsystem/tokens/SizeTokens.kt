package cn.edu.haut.campus.core.designsystem.tokens

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 全局通用尺寸与图标阶梯设计 Token：
 * 覆盖图标、指示条/进度条、Sheet 拖拽把手、头像/色块与高频容器尺寸，
 * 供 `:app` 与 `:feature:*` 无硬编码替代 `.dp` 魔法值。
 */
object SizeTokens {
    /** 片区场景的可视高度、选取半径与两层路线标记。 */
    val RefreshPreviewHeight: Dp = 184.dp
    val DistrictSceneHeight: Dp = 280.dp
    val DistrictHitRadius: Dp = 28.dp
    val MapTrailWidth: Dp = 3.dp
    val MapRouteWidth: Dp = 4.dp
    val MapMarkerOuterRadius: Dp = 8.dp
    val MapMarkerInnerRadius: Dp = 5.dp

    // --- 指示点、进度条与细条高度 ---
    val IndicatorThin: Dp = 4.dp
    val IndicatorSm: Dp = 6.dp
    val IndicatorMd: Dp = 8.dp
    val IndicatorLg: Dp = 10.dp

    // --- 通用高频尺寸阶梯（图标 / 头像 / 色块 / 紧凑容器） ---
    val Size12: Dp = 12.dp
    val Size14: Dp = 14.dp
    val Size16: Dp = 16.dp
    val Size18: Dp = 18.dp
    val Size20: Dp = 20.dp
    val Size22: Dp = 22.dp
    val Size24: Dp = 24.dp
    val Size28: Dp = 28.dp
    val Size32: Dp = 32.dp
    val Size36: Dp = 36.dp
    val Size40: Dp = 40.dp
    val Size44: Dp = 44.dp
    val Size48: Dp = 48.dp
    val Size56: Dp = 56.dp
    val Size64: Dp = 64.dp
    val Size72: Dp = 72.dp
    val Size80: Dp = 80.dp
    val Size96: Dp = 96.dp

    // --- 标准图标尺寸阶梯（含 Material 3 默认 24dp） ---
    val IconXxs: Dp = Size12
    val IconXs: Dp = Size14
    val IconSm: Dp = Size16
    val IconMd: Dp = Size18
    val IconLg: Dp = Size20
    val IconDefault: Dp = Size24
    val IconXl: Dp = Size28
    val IconXxl: Dp = Size32

    // --- 头像 / 徽章容器 / 色块尺寸 ---
    val SwatchSm: Dp = Size20
    val SwatchMd: Dp = Size28
    val SwatchLg: Dp = Size36
    val AvatarSm: Dp = Size32
    val AvatarMd: Dp = Size40
    val AvatarLg: Dp = Size48
    val AvatarXl: Dp = Size56
    val HeroGlyphContainer: Dp = Size64
    val IllustrationSm: Dp = Size72

    // --- 进度条与 Sheet 拖拽把手 ---
    val ProgressTrackThin: Dp = IndicatorThin
    val ProgressTrackDefault: Dp = IndicatorSm
    val ProgressTrackThick: Dp = IndicatorMd
    val SheetDragHandleWidth: Dp = Size36
    val SheetDragHandleHeight: Dp = IndicatorThin

    // --- 无障碍触控与底部悬浮 Dock 避让 ---
    val MinTouchTarget: Dp = TouchTargetTokens.MinInteractive
    val FloatingDockClearance: Dp = SpacingTokens.FloatingDockClearance
}
