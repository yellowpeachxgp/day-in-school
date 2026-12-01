package cn.edu.haut.campus.core.designsystem.theme

import androidx.compose.runtime.staticCompositionLocalOf
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.model.ThemeVisualDefaults

/**
 * 全局产品设计语言枚举：
 * - [FRESH_BREEZE]: 清新森系 · 氧气呼吸（晨雾薄荷留白、22dp 温润大圆角、水彩低饱和课表与柔和微光边）
 * - [CREAM_PASTEL]: 奶油手账 · 温柔马卡龙（暖调燕麦纸感底色、24dp 云朵圆角、奶霜白卡片与手账马卡龙色块）
 * - [LIQUID_GLASS]: 透明液态毛玻璃设计语言（全局半透明磨砂折射、斜向流光高光边、桌面背景/流光网格透传）
 * - [FLUTTER_M3]: 经典高对比度现代扁平卡片体系（Flutter Material 3 & Cupertino 规范）
 */
enum class UiDesignStyle(
    val key: String,
    val label: String,
    val subtitle: String,
    val badgeText: String
) {
    FRESH_BREEZE(
        key = "FRESH_BREEZE",
        label = "清新森系",
        subtitle = "浅色背景、大圆角卡片与柔和课表配色",
        badgeText = "推荐"
    ),
    CREAM_PASTEL(
        key = "CREAM_PASTEL",
        label = "奶油手账",
        subtitle = "暖白底色、大圆角卡片与低饱和配色",
        badgeText = "暖色"
    ),
    LIQUID_GLASS(
        key = "LIQUID_GLASS",
        label = "Liquid Glass",
        subtitle = "液态透镜折射与双材质高光",
        badgeText = "液态折射"
    ),
    FLUTTER_M3(
        key = "FLUTTER_M3",
        label = "经典现代",
        subtitle = "标准卡片与清晰边框",
        badgeText = "标准"
    );

    companion object {
        fun fromKey(key: String?): UiDesignStyle =
            entries.firstOrNull { it.key.equals(key, ignoreCase = true) } ?: FLUTTER_M3
    }
}

enum class PresetThemePalette(
    val key: String,
    val label: String,
    val subtitle: String,
    val seedArgb: Long,
    val activatesLiquidGlass: Boolean = false,
    val recommendedStyle: UiDesignStyle? = null
) {
    HAUT_BLUE(
        "HAUT_BLUE",
        "工大蓝",
        "工大校徽深蓝 (#053968)",
        ColorTokens.PaletteSeeds.HautBlue,
        recommendedStyle = UiDesignStyle.FLUTTER_M3
    ),
    MINT_BREEZE(
        "MINT_BREEZE",
        "薄荷晨风",
        "清新薄荷绿",
        ColorTokens.PaletteSeeds.MintBreeze,
        recommendedStyle = UiDesignStyle.FRESH_BREEZE
    ),
    SKY_SODA(
        "SKY_SODA",
        "晴空苏打",
        "清澈天蓝",
        ColorTokens.PaletteSeeds.SkySoda,
        recommendedStyle = UiDesignStyle.FRESH_BREEZE
    ),
    PEACH_OOLONG(
        "PEACH_OOLONG",
        "白桃乌龙",
        "柔和浅粉",
        ColorTokens.PaletteSeeds.PeachOolong,
        recommendedStyle = UiDesignStyle.CREAM_PASTEL
    ),
    MATCHA_CREAM(
        "MATCHA_CREAM",
        "抹茶奶盖",
        "柔和浅绿",
        ColorTokens.PaletteSeeds.MatchaCream,
        recommendedStyle = UiDesignStyle.FRESH_BREEZE
    ),
    LAVENDER_MIST(
        "LAVENDER_MIST",
        "海盐香芋",
        "淡雅浅紫",
        ColorTokens.PaletteSeeds.LavenderMist,
        recommendedStyle = UiDesignStyle.CREAM_PASTEL
    ),
    POMELO_SUN(
        "POMELO_SUN",
        "西柚暖阳",
        "温暖珊瑚橙",
        ColorTokens.PaletteSeeds.PomeloSun,
        recommendedStyle = UiDesignStyle.CREAM_PASTEL
    ),
    LIQUID_GLASS(
        "LIQUID_GLASS",
        "Liquid Glass",
        "液态透镜折射",
        ColorTokens.PaletteSeeds.LiquidGlass,
        activatesLiquidGlass = true,
        recommendedStyle = UiDesignStyle.LIQUID_GLASS
    ),
    PINE_TEAL("PINE_TEAL", "松石青", "沉稳青绿", ColorTokens.PaletteSeeds.PineTeal),
    JADE_GREEN("JADE_GREEN", "翡翠绿", "自然深绿", ColorTokens.PaletteSeeds.JadeGreen),
    AMBER_GOLD("AMBER_GOLD", "琥珀金", "温暖琥珀色", ColorTokens.PaletteSeeds.AmberGold),
    CORAL_RED("CORAL_RED", "朱砂红", "珊瑚红", ColorTokens.PaletteSeeds.CoralRed),
    IRIS_PURPLE("IRIS_PURPLE", "鸢尾紫", "沉稳深紫", ColorTokens.PaletteSeeds.IrisPurple),
    SAKURA_PINK("SAKURA_PINK", "樱花粉", "柔和浅粉", ColorTokens.PaletteSeeds.SakuraPink),
    SLATE_INK("SLATE_INK", "玄墨灰", "中性深灰", ColorTokens.PaletteSeeds.SlateInk);

    companion object {
        fun fromKey(key: String): PresetThemePalette? = entries.firstOrNull { it.key == key }
    }
}

val LocalIsDarkTheme = staticCompositionLocalOf { false }
val LocalUiDesignStyle = staticCompositionLocalOf { UiDesignStyle.FLUTTER_M3 }
val LocalHasActiveBackdrop = staticCompositionLocalOf { false }
val LocalGlassCardAlpha = staticCompositionLocalOf { ThemeVisualDefaults.DEFAULT_WALLPAPER_CARD_ALPHA }
val LocalGlassBlurDp = staticCompositionLocalOf { ThemeVisualDefaults.DEFAULT_WALLPAPER_BLUR_DP }
val LocalBackdropAlpha = staticCompositionLocalOf { ThemeVisualDefaults.DEFAULT_WALLPAPER_ALPHA }
