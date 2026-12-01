package cn.edu.haut.campus.widget.common

import android.content.Context
import android.content.res.Configuration
import android.util.TypedValue
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import kotlin.math.roundToInt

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
     * 桌面小组件由 Launcher 固定外框高度，无法像应用内页面那样无限纵向滚动。
     * 在 200% 大字号下保留明显的无障碍放大效果，同时将最终渲染字号限制在单卡无裁切上限内，
     * 返回应传给 [android.widget.RemoteViews.setTextViewTextSize] 的 SP 值。
     */
    fun cappedLargeFontSp(context: Context, baseSp: Float, maxRenderedDp: Float): Float {
        val fontScale = context.resources.configuration.fontScale.coerceAtLeast(1.0f)
        if (baseSp * fontScale <= maxRenderedDp) return baseSp
        return maxRenderedDp / fontScale
    }

    /**
     * 按 XML `TypedArray.getDimensionPixelSize` 的整像素四舍五入语义换算 `sp` 字号，
     * 供常规态 `RemoteViews.setTextViewTextSize(..., COMPLEX_UNIT_PX, ...)` 对称恢复时
     * 与 XML 首次膨胀像素 100% 一致（避免 `.5sp` 在 mdpi 等密度下产生 0.5px 偏差）。
     */
    fun xmlTextSizePx(context: Context, baseSp: Float): Float =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            baseSp,
            context.resources.displayMetrics
        ).roundToInt().toFloat()

    /**
     * 按 XML `TypedArray.getDimensionPixelSize` 的整像素四舍五入语义换算 `dp` 尺寸，
     * 供 `RemoteViews.setViewLayoutMargin(..., COMPLEX_UNIT_PX)` 恢复小数 `dp` 边距时
     * 与 XML `MarginLayoutParams` 首次膨胀像素一致（避免 `COMPLEX_UNIT_DIP` 截断少 1px）。
     */
    fun xmlDimensionPx(context: Context, dp: Float): Float =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp,
            context.resources.displayMetrics
        ).roundToInt().toFloat()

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
