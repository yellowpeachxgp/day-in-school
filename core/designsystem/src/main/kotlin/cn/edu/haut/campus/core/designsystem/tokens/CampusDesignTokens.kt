package cn.edu.haut.campus.core.designsystem.tokens

/**
 * 日在校园设计系统 Token 统一汇总入口。
 *
 * 供 `:app` 与 `:feature:*` 按语义引用，禁止在业务 UI 中散落硬编码颜色与尺寸。
 */
object CampusDesignTokens {
    val Colors: ColorTokens = ColorTokens
    val MapSurface: MapSurfaceTokens = MapSurfaceTokens
    val Categories: CategoryColorTokens = CategoryColorTokens
    val Spacing: SpacingTokens = SpacingTokens
    val Size: SizeTokens = SizeTokens
    val Radius: RadiusTokens = RadiusTokens
    val Border: BorderTokens = BorderTokens
    val Elevation: ElevationTokens = ElevationTokens
    val Typography: TypographyTokens = TypographyTokens
    val Motion: MotionTokens = MotionTokens
    val TouchTarget: TouchTargetTokens = TouchTargetTokens
    val Alpha: AlphaTokens = AlphaTokens
}
