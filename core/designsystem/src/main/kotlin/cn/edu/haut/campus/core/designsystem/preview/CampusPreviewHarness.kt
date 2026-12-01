package cn.edu.haut.campus.core.designsystem.preview

import android.content.res.Configuration
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import cn.edu.haut.campus.core.designsystem.theme.HautCampusTheme
import cn.edu.haut.campus.core.designsystem.theme.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion

/**
 * 全阶段 N 统一的 Compose Preview / Roborazzi 截图测试承载壳。
 *
 * 同时配置：
 * - [HautCampusTheme]（显式锁定 LIGHT / DARK 与风格、色板）；
 * - 同步覆写 [LocalDensity] 与 [LocalConfiguration] 的 `fontScale`（覆盖 100% / 200% 大字号）；
 * - 注入 [LocalReducedMotion]（支持测试常规动画与减少动画模式）；
 * - 外层包裹全屏背景 [Surface]（使用 [XPeachTheme.pageContainerBackground]），保证浅色、深色、
 *   清新森系 / 奶油手账柔光底幕与 Liquid Glass 渲染一致。
 *
 * **Roborazzi 截图提醒**：对包含 `CampusViewState.Loading()` 无限旋转指示器的界面做截图测试时，
 * 请显式开启 `reduceMotion = true`、传入确定 `progress`，或使用手动时钟推进单帧，避免 Robolectric looper 挂起。
 */
@Composable
fun CampusPreviewHarness(
    darkTheme: Boolean = false,
    fontScale: Float = 1f,
    reduceMotion: Boolean = false,
    uiDesignStyleKey: String = UiDesignStyle.FLUTTER_M3.key,
    themePaletteKey: String = PresetThemePalette.HAUT_BLUE.key,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val baseDensity = LocalDensity.current
    val baseConfiguration = LocalConfiguration.current
    val overriddenConfiguration = remember(baseConfiguration, fontScale) {
        Configuration(baseConfiguration).apply {
            this.fontScale = fontScale
        }
    }
    val overriddenDensity = remember(baseDensity.density, fontScale) {
        Density(density = baseDensity.density, fontScale = fontScale)
    }

    CompositionLocalProvider(
        LocalConfiguration provides overriddenConfiguration,
        LocalDensity provides overriddenDensity,
        LocalReducedMotion provides reduceMotion
    ) {
        HautCampusTheme(
            darkTheme = darkTheme,
            themeMode = if (darkTheme) "DARK" else "LIGHT",
            uiDesignStyleKey = uiDesignStyleKey,
            themePaletteKey = themePaletteKey,
            userReducedMotion = reduceMotion
        ) {
            Surface(
                modifier = modifier.fillMaxSize(),
                color = XPeachTheme.pageContainerBackground
            ) {
                content()
            }
        }
    }
}
