package cn.edu.haut.campus.core.designsystem.tokens

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 全局间距设计 Token，消除跨组件与页面散落的 `.dp` 魔法值。
 */
object SpacingTokens {
    val None: Dp = 0.dp
    val Hairline: Dp = 1.dp
    val Xxs: Dp = 2.dp
    val Compact: Dp = 3.dp
    val Xs: Dp = 4.dp
    val Sm: Dp = 6.dp
    val Md: Dp = 8.dp
    val BadgeHorizontal: Dp = 9.dp
    val Regular: Dp = 10.dp
    val Lg: Dp = 12.dp
    val LgPlus: Dp = 14.dp
    val CardInnerHorizontal: Dp = LgPlus
    val Xl: Dp = 16.dp
    val XlPlus: Dp = 18.dp
    val DialogBottom: Dp = XlPlus
    val Xxl: Dp = 20.dp
    val XxlPlus: Dp = 22.dp
    val DialogContent: Dp = XxlPlus
    val Xxxl: Dp = 24.dp
    val SectionMd: Dp = 28.dp
    val SectionLg: Dp = 32.dp
    val SectionXl: Dp = 40.dp
    val SectionXxl: Dp = 48.dp

    // 语义布局间距
    val PageHorizontal: Dp = Xxl
    val SectionGap: Dp = Lg
    val CardPadding: Dp = Xl
    val WellPadding: Dp = Lg
    val StateCardPadding: Dp = Xxl
    val StateBannerHorizontal: Dp = Lg
    val StateBannerVertical: Dp = Regular
    val BadgeVertical: Dp = Compact
    val ButtonHorizontal: Dp = Xl
    val ButtonVertical: Dp = Regular
    val CompactButtonHorizontal: Dp = CardInnerHorizontal
    val CompactButtonVertical: Dp = Sm
    val LiquidInsetOffset: Dp = Xs
    /** 主 Tab 页面底部悬浮 Dock 避让留白（96dp）。 */
    val FloatingDockClearance: Dp = 96.dp
}
