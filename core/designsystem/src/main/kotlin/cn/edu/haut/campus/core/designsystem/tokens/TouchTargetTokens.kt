package cn.edu.haut.campus.core.designsystem.tokens

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 全局触控目标与组件尺度设计 Token。
 *
 * 无障碍规范要求交互控件最小可点击区域不少于 `48.dp`（[MinTouchTarget]）。
 */
object TouchTargetTokens {
    /** Android / WCAG 无障碍最小触控尺寸。 */
    val MinInteractive: Dp = 48.dp

    /** [MinInteractive] 的语义别名，保持与组件层引用一致。 */
    val MinTouchTarget: Dp = MinInteractive

    /** 新组件及状态矩阵主/次动作按钮最小高度（严格满足 >= 48dp）。 */
    val ActionButtonMinHeight: Dp = 48.dp
    val ActionButtonMinWidth: Dp = 88.dp
    val TextActionButtonMinWidth: Dp = 48.dp

    // 既有组件尺寸（与 FlutterM3Tokens 保持一致）
    val LegacyButtonMinHeight: Dp = 42.dp
    val CompactButtonMinHeight: Dp = 36.dp
    val TopBarIconButtonSize: Dp = 38.dp
    val FilterPillMinHeight: Dp = 32.dp
    val CompactFilterPillMinHeight: Dp = 28.dp
    val SegmentedControlMinHeight: Dp = 36.dp
    val BadgeMinHeight: Dp = 22.dp
    val ProvenanceBadgeMinHeight: Dp = 24.dp
    val ProvenanceBadgeCompactMinHeight: Dp = 20.dp
    val BannerActionButtonHeight: Dp = 28.dp
    val BannerDismissButtonSize: Dp = 24.dp
    val SearchClearButtonSize: Dp = 30.dp

    // 图标与图标容器尺寸
    val StatusDotSize: Dp = 6.dp
    val IconXxs: Dp = 12.dp
    val IconXs: Dp = 14.dp
    val IconSm: Dp = 15.dp
    val IconMd: Dp = 16.dp
    val IconRegular: Dp = 18.dp
    val IconLg: Dp = 20.dp
    val IconXl: Dp = 22.dp
    /** Material 3 默认标准图标尺寸（24dp）。 */
    val IconDefault: Dp = 24.dp
    val IconXxl: Dp = IconDefault
    val IconState: Dp = 26.dp
    val IconCompactState: Dp = 20.dp
    val SwitchLeadingIconBox: Dp = 34.dp
    val LeadingIconBox: Dp = 38.dp
    val EmptyIconContainer: Dp = 42.dp
    val StateIconContainer: Dp = 56.dp
    val CompactStateIconContainer: Dp = 40.dp
    val LoadingIndicatorSize: Dp = 32.dp
    val CompactLoadingIndicatorSize: Dp = 20.dp
    val LoadingStrokeWidth: Dp = BorderTokens.Heavy
    val CompactLoadingStrokeWidth: Dp = 2.5.dp

    /** 主 Tab 底部悬浮 Dock 避让留白（96dp）。 */
    val FloatingDockClearance: Dp = SpacingTokens.FloatingDockClearance

    // 弹窗与状态面板宽度边界
    val DialogMinWidth: Dp = 280.dp
    val DialogMaxWidth: Dp = 560.dp
    val StateCardMaxWidth: Dp = 440.dp

    // LiquidGlassSwitch 尺寸
    val LiquidSwitchWidth: Dp = 56.dp
    val LiquidSwitchHeight: Dp = 26.dp
    val LiquidSwitchThumbWidth: Dp = 32.dp
    val LiquidSwitchThumbHeight: Dp = 22.dp
    val LiquidSwitchTravel: Dp = 20.dp
    val LiquidSwitchSwellX: Dp = 6.dp
    val LiquidSwitchSwellY: Dp = 4.dp
    val LiquidBezelMaxDepth: Dp = 16.dp

    // MetricChart 尺寸
    val MetricChartHeight: Dp = 148.dp
    val MetricChartPadHorizontal: Dp = 6.dp
    val MetricChartPadVertical: Dp = 16.dp
    val MetricChartPointRadius: Dp = 3.8.dp
    val MetricChartSelectedPointRadius: Dp = 5.5.dp

    /** 触发按钮垂直堆叠布局的字号倍率阈值（保护 200% 字号下不挤压截断）。 */
    const val StackedActionsFontScaleThreshold: Float = 1.5f
}

/**
 * 全局透明度语义 Token。
 */
object AlphaTokens {
    const val SubtleFillLight: Float = 0.08f
    const val SubtleFillDark: Float = 0.16f
    const val ContainerSoft: Float = 0.45f
    const val MutedText: Float = 0.72f
    const val Disabled: Float = 0.38f
    const val DividerLight: Float = 0.42f
    const val DividerDark: Float = 0.34f
    const val DividerLiquidDark: Float = 0.14f
    const val DividerLiquidLight: Float = 0.55f
    const val DefaultCardBorder: Float = 0.65f
    const val GlassBorderLight: Float = 0.72f
    const val GlassBorderDark: Float = 0.20f
    const val ProvenanceLiquidBorderLight: Float = 0.58f
    const val ProvenanceLiquidBorderDark: Float = 0.48f
    /** 悬浮地图 HUD / 工具栏在自定义壁纸或毛玻璃下的最低不透明度下限（8-bit 量化后仍严格 >= 0.62f），防止底图线条穿透干扰文字。 */
    const val HudSurfaceMinAlpha: Float = 0.625f
    const val HudSurfaceMaxAlpha: Float = 0.94f
    const val HudSurfaceDefaultAlpha: Float = 0.96f
}

/**
 * 对齐 Flutter SDK 与既有 XPeach 组件规范的尺寸与圆角 Token 视图。
 * 保留全部既有属性名与精确数值以实现 100% 向后兼容。
 */
object FlutterM3Tokens {
    val PageHorizontalPadding: Dp = SpacingTokens.PageHorizontal
    val SectionSpacing: Dp = SpacingTokens.SectionGap
    val CardCornerRadius: Dp = RadiusTokens.Card
    val LiquidCardCornerRadius: Dp = RadiusTokens.LiquidCard
    val CardPadding: Dp = SpacingTokens.CardPadding
    val WellCornerRadius: Dp = RadiusTokens.Well
    val LiquidWellCornerRadius: Dp = RadiusTokens.LiquidWell
    val WellPadding: Dp = SpacingTokens.WellPadding
    val ControlCornerRadius: Dp = RadiusTokens.Control
    val ButtonMinHeight: Dp = TouchTargetTokens.LegacyButtonMinHeight
    val CompactButtonMinHeight: Dp = TouchTargetTokens.CompactButtonMinHeight
    val IconButtonSize: Dp = TouchTargetTokens.TopBarIconButtonSize
    val IconButtonCornerRadius: Dp = RadiusTokens.IconButton
    val FilterPillMinHeight: Dp = TouchTargetTokens.FilterPillMinHeight
    val CompactFilterPillMinHeight: Dp = TouchTargetTokens.CompactFilterPillMinHeight
    val SegmentedControlMinHeight: Dp = TouchTargetTokens.SegmentedControlMinHeight
    val SegmentedContainerRadius: Dp = RadiusTokens.SegmentedContainer
    val SegmentedThumbRadius: Dp = RadiusTokens.SegmentedThumb
    val BadgeMinHeight: Dp = TouchTargetTokens.BadgeMinHeight
}
