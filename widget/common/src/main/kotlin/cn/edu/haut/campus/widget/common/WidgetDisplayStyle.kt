package cn.edu.haut.campus.widget.common

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils

/**
 * 桌面小组件纯展示辅助：深色模式对比度保护、大字号判定与无障碍朗读文本清洗。
 * 不承载任何业务数据拉取或刷新调度逻辑。
 */
object WidgetDisplayStyle {
    private const val DEFAULT_ACCENT_ARGB: Int = 0xFF053968.toInt()
    private const val DARK_SURFACE_REFERENCE_ARGB: Int = 0xFF1C3454.toInt()
    private const val MIN_DARK_CONTRAST_RATIO: Double = 4.5
    const val LARGE_FONT_SCALE_THRESHOLD: Float = 1.5f

    fun isNightMode(context: Context): Boolean =
        (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    fun isLargeFont(context: Context): Boolean =
        context.resources.configuration.fontScale >= LARGE_FONT_SCALE_THRESHOLD

    /**
     * 浅色模式保持原有主题强调色；深色模式下避免深蓝主题色直接叠加在深色卡片/胶囊背景上
     * 造成低对比度不可读，至少保证与深色胶囊底色对比度达到 WCAG AA（4.5:1）。
     */
    fun resolveAccentTextColor(
        context: Context,
        themeAccentArgb: Int,
        @ColorRes fallbackAccentColorRes: Int
    ): Int {
        if (!isNightMode(context)) return themeAccentArgb
        if (themeAccentArgb == DEFAULT_ACCENT_ARGB) {
            return ContextCompat.getColor(context, fallbackAccentColorRes)
        }
        if (ColorUtils.calculateContrast(themeAccentArgb, DARK_SURFACE_REFERENCE_ARGB) >= MIN_DARK_CONTRAST_RATIO) {
            return themeAccentArgb
        }
        val hsl = FloatArray(3)
        ColorUtils.colorToHSL(themeAccentArgb, hsl)
        var lightness = hsl[2].coerceAtLeast(0.55f)
        while (lightness <= 0.92f) {
            hsl[2] = lightness
            val candidate = ColorUtils.HSLToColor(hsl)
            if (ColorUtils.calculateContrast(candidate, DARK_SURFACE_REFERENCE_ARGB) >= MIN_DARK_CONTRAST_RATIO) {
                return candidate
            }
            lightness += 0.04f
        }
        return ContextCompat.getColor(context, fallbackAccentColorRes)
    }

    /** 清理视觉装饰箭头与圆点符号，使 TalkBack 朗读自然准确。 */
    fun cleanForTalkBack(text: String): String = text
        .replace("›", "")
        .replace("●", "")
        .replace(Regex("\\s+"), " ")
        .trim()
}
