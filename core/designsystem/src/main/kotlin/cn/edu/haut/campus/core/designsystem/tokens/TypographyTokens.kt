package cn.edu.haut.campus.core.designsystem.tokens

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * 全局字体排版 Token，所有字号与行高均以 `sp` 表达以天然支持 200% 系统字号缩放。
 */
object TypographyTokens {
    val DisplayLargeSize: TextUnit = 36.sp
    val DisplayLargeLineHeight: TextUnit = 44.sp
    val DisplayLargeLetterSpacing: TextUnit = (-0.25).sp

    val DisplayMediumSize: TextUnit = 32.sp
    val DisplayMediumLineHeight: TextUnit = 40.sp

    val DisplaySmallSize: TextUnit = 28.sp
    val DisplaySmallLineHeight: TextUnit = 34.sp

    val HeadlineLargeSize: TextUnit = 22.sp
    val HeadlineLargeLineHeight: TextUnit = 28.sp

    val HeadlineMediumSize: TextUnit = 20.sp
    val HeadlineMediumLineHeight: TextUnit = 26.sp

    val HeadlineSmallSize: TextUnit = 18.sp
    val HeadlineSmallLineHeight: TextUnit = 24.sp

    val TitleLargeSize: TextUnit = 17.sp
    val TitleLargeLineHeight: TextUnit = 23.sp

    val TitleMediumSize: TextUnit = 15.sp
    val TitleMediumLineHeight: TextUnit = 21.sp

    val TitleSmallSize: TextUnit = 14.sp
    val TitleSmallLineHeight: TextUnit = 19.sp

    val BodyLargeSize: TextUnit = 15.sp
    val BodyLargeLineHeight: TextUnit = 22.sp

    val BodyMediumSize: TextUnit = 14.sp
    val BodyMediumLineHeight: TextUnit = 20.sp

    val BodySmallSize: TextUnit = 12.sp
    val BodySmallLineHeight: TextUnit = 17.sp

    val LabelLargeSize: TextUnit = 13.sp
    val LabelLargeLineHeight: TextUnit = 18.sp

    val LabelMediumSize: TextUnit = 12.sp
    val LabelMediumLineHeight: TextUnit = 16.sp

    val LabelSmallSize: TextUnit = 11.sp
    val LabelSmallLineHeight: TextUnit = 15.sp

    /** 密集网格微字号档（供 7 列周课表与地图 Canvas 标注使用，替代硬编码 `.sp`）。 */
    val MicroSize: TextUnit = 10.sp
    val MicroLineHeight: TextUnit = 13.sp
    val MicroTightLineHeight: TextUnit = 12.sp
    val CompactLabelSize: TextUnit = 10.5.sp
    val CompactLabelLineHeight: TextUnit = 14.sp

    val LetterSpacingZero: TextUnit = 0.sp
    val LetterSpacingTight: TextUnit = 0.1.sp
    val LetterSpacingBody: TextUnit = 0.15.sp
    val LetterSpacingLabel: TextUnit = 0.2.sp
}

/**
 * 全应用统一的 Material 3 排版体系（与原 `HautTypography` 保持逐字段一致）。
 */
val CampusTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = TypographyTokens.DisplayLargeSize,
        lineHeight = TypographyTokens.DisplayLargeLineHeight,
        letterSpacing = TypographyTokens.DisplayLargeLetterSpacing
    ),
    displayMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = TypographyTokens.DisplayMediumSize,
        lineHeight = TypographyTokens.DisplayMediumLineHeight,
        letterSpacing = TypographyTokens.LetterSpacingZero
    ),
    displaySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = TypographyTokens.DisplaySmallSize,
        lineHeight = TypographyTokens.DisplaySmallLineHeight,
        letterSpacing = TypographyTokens.LetterSpacingZero
    ),
    headlineLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = TypographyTokens.HeadlineLargeSize,
        lineHeight = TypographyTokens.HeadlineLargeLineHeight,
        letterSpacing = TypographyTokens.LetterSpacingZero
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = TypographyTokens.HeadlineMediumSize,
        lineHeight = TypographyTokens.HeadlineMediumLineHeight,
        letterSpacing = TypographyTokens.LetterSpacingZero
    ),
    headlineSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = TypographyTokens.HeadlineSmallSize,
        lineHeight = TypographyTokens.HeadlineSmallLineHeight,
        letterSpacing = TypographyTokens.LetterSpacingZero
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = TypographyTokens.TitleLargeSize,
        lineHeight = TypographyTokens.TitleLargeLineHeight,
        letterSpacing = TypographyTokens.LetterSpacingZero
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = TypographyTokens.TitleMediumSize,
        lineHeight = TypographyTokens.TitleMediumLineHeight,
        letterSpacing = TypographyTokens.LetterSpacingTight
    ),
    titleSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = TypographyTokens.TitleSmallSize,
        lineHeight = TypographyTokens.TitleSmallLineHeight,
        letterSpacing = TypographyTokens.LetterSpacingTight
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = TypographyTokens.BodyLargeSize,
        lineHeight = TypographyTokens.BodyLargeLineHeight,
        letterSpacing = TypographyTokens.LetterSpacingBody
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = TypographyTokens.BodyMediumSize,
        lineHeight = TypographyTokens.BodyMediumLineHeight,
        letterSpacing = TypographyTokens.LetterSpacingBody
    ),
    bodySmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = TypographyTokens.BodySmallSize,
        lineHeight = TypographyTokens.BodySmallLineHeight,
        letterSpacing = TypographyTokens.LetterSpacingLabel
    ),
    labelLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = TypographyTokens.LabelLargeSize,
        lineHeight = TypographyTokens.LabelLargeLineHeight,
        letterSpacing = TypographyTokens.LetterSpacingTight
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = TypographyTokens.LabelMediumSize,
        lineHeight = TypographyTokens.LabelMediumLineHeight,
        letterSpacing = TypographyTokens.LetterSpacingLabel
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = TypographyTokens.LabelSmallSize,
        lineHeight = TypographyTokens.LabelSmallLineHeight,
        letterSpacing = TypographyTokens.LetterSpacingLabel
    )
)
