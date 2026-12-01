package cn.edu.haut.campus.core.designsystem.tokens

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 全局圆角设计 Token，覆盖 M3、清新森系、奶油手账与 Liquid Glass 全部风格。
 */
object RadiusTokens {
    val None: Dp = 0.dp
    val Xxs: Dp = 4.dp
    val Xs: Dp = 6.dp
    val Sm: Dp = 8.dp
    val SegmentedThumb: Dp = 9.dp
    val Md: Dp = 10.dp
    val IconBox: Dp = 11.dp
    val Control: Dp = 12.dp
    val Well: Dp = 12.dp
    val IconButton: Dp = 12.dp
    val SegmentedContainer: Dp = 12.dp
    val LiquidWell: Dp = 14.dp
    val Card: Dp = 16.dp
    val SoftFreshWell: Dp = 16.dp
    val GlassSurface: Dp = 18.dp
    val LiquidCard: Dp = 20.dp
    val Dialog: Dp = 20.dp
    val FreshBreezeCard: Dp = 22.dp
    val CreamPastelCard: Dp = 24.dp
    val LiquidDialog: Dp = 24.dp
    val Sheet: Dp = 24.dp
    val Pill: Dp = 999.dp
}

/**
 * 全局描边与线条宽度 Token。
 */
object BorderTokens {
    val None: Dp = 0.dp
    val Hairline: Dp = 0.5.dp
    val Default: Dp = 0.6.dp
    val Subtle: Dp = 0.75.dp
    val Fresh: Dp = 0.8.dp
    val Cream: Dp = 0.85.dp
    val SpecularRim: Dp = 0.9.dp
    val LiquidCardRim: Dp = 0.95.dp
    val Strong: Dp = 1.dp
    val ChartGuide: Dp = 1.2.dp
    val AccentRing: Dp = 1.5.dp
    val Medium: Dp = 2.dp
    val ChartLine: Dp = 2.6.dp
    val Heavy: Dp = 3.dp
}

/**
 * 应用统一的 Material 3 形状体系。
 */
val CampusShapes = Shapes(
    extraSmall = RoundedCornerShape(RadiusTokens.Sm),
    small = RoundedCornerShape(RadiusTokens.Control),
    medium = RoundedCornerShape(RadiusTokens.Card),
    large = RoundedCornerShape(RadiusTokens.LiquidCard),
    extraLarge = RoundedCornerShape(RadiusTokens.Sheet)
)
