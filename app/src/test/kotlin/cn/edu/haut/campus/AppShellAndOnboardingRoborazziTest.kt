package cn.edu.haut.campus

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.designsystem.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.theme.LocalGlassCardAlpha
import cn.edu.haut.campus.core.designsystem.theme.LocalHasActiveBackdrop
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.ui.TimetableCourseSandboxChip
import cn.edu.haut.campus.ui.onboarding.OnboardingAcademicSyncUiState
import cn.edu.haut.campus.ui.onboarding.OnboardingFlowContent
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N-02b App 宿主壳层与新手引导 Roborazzi 截图基线矩阵（共 18 张）：
 * - `XPeachBottomDock` 4 主题风格（工大蓝 #053968 / Liquid Glass / 清新森系 / 自定义背景）× 浅/深/200%（6 张）；
 * - `OnboardingFlowScreen` 4 步骤（欢迎概览 / 主题选择 / 学校包与隐私边界 / 课表导入完成）× 浅/深/200%（12 张）。
 *
 * 全部截图使用 [CampusPreviewHarness] + `reduceMotion = true` 确定性渲染，严禁引入无限循环动画。
 * 基线仅在 `<devbox>` Linux 经 `tools/roborazzi/devbox-record` 录制。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], application = Application::class, qualifiers = RobolectricDeviceQualifiers.Pixel5)
class AppShellAndOnboardingRoborazziTest {

    // --- Part A: XPeachBottomDock（6 张：4 主题风格 × 浅/深/200%） ---

    @Test
    @Config(sdk = [36], application = Application::class, qualifiers = DOCK_MATRIX_QUALIFIERS)
    fun bottomDock_allThemes_light() = captureRoboImage {
        BottomDockAllThemesShowcase(darkTheme = false, fontScale = 1f)
    }

    @Test
    @Config(sdk = [36], application = Application::class, qualifiers = DOCK_MATRIX_QUALIFIERS)
    fun bottomDock_allThemes_dark() = captureRoboImage {
        BottomDockAllThemesShowcase(darkTheme = true, fontScale = 1f)
    }

    @Test
    @Config(sdk = [36], application = Application::class, qualifiers = FONT_200_QUALIFIERS)
    fun bottomDock_allThemes_font200() = captureRoboImage {
        BottomDockAllThemesShowcase(darkTheme = false, fontScale = 2f)
    }

    @Test
    fun bottomDock_liquidGlass_light() = captureRoboImage {
        BottomDockLiquidShellShowcase(darkTheme = false, fontScale = 1f)
    }

    @Test
    fun bottomDock_liquidGlass_dark() = captureRoboImage {
        BottomDockLiquidShellShowcase(darkTheme = true, fontScale = 1f)
    }

    @Test
    @Config(sdk = [36], application = Application::class, qualifiers = RobolectricDeviceQualifiers.Pixel5)
    fun bottomDock_customBackdrop_font200() = captureRoboImage {
        BottomDockCustomBackdropShowcase(darkTheme = false, fontScale = 2f)
    }

    // --- Part B: OnboardingFlowScreen Step 1 欢迎与功能概览（3 张） ---

    @Test
    @Config(sdk = [36], application = Application::class, qualifiers = TALL_STANDARD_QUALIFIERS)
    fun onboarding_step1Welcome_light() = captureOnboarding(
        step = OnboardingWizardStep.WELCOME_FEATURES,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], application = Application::class, qualifiers = TALL_STANDARD_QUALIFIERS)
    fun onboarding_step1Welcome_dark() = captureOnboarding(
        step = OnboardingWizardStep.WELCOME_FEATURES,
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], application = Application::class, qualifiers = FONT_200_QUALIFIERS)
    fun onboarding_step1Welcome_font200() = captureOnboarding(
        step = OnboardingWizardStep.WELCOME_FEATURES,
        darkTheme = false,
        fontScale = 2f
    )

    // --- Part C: OnboardingFlowScreen Step 2 外观主题选择与预览（3 张） ---

    @Test
    @Config(sdk = [36], application = Application::class, qualifiers = TALL_STANDARD_QUALIFIERS)
    fun onboarding_step2ThemeStudio_light() = captureOnboarding(
        step = OnboardingWizardStep.VISUAL_THEME_STUDIO,
        darkTheme = false,
        fontScale = 1f,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    )

    @Test
    @Config(sdk = [36], application = Application::class, qualifiers = TALL_STANDARD_QUALIFIERS)
    fun onboarding_step2ThemeStudio_dark() = captureOnboarding(
        step = OnboardingWizardStep.VISUAL_THEME_STUDIO,
        darkTheme = true,
        fontScale = 1f,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    )

    @Test
    @Config(sdk = [36], application = Application::class, qualifiers = FONT_200_QUALIFIERS)
    fun onboarding_step2ThemeStudio_font200() = captureOnboarding(
        step = OnboardingWizardStep.VISUAL_THEME_STUDIO,
        darkTheme = false,
        fontScale = 2f,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    )

    // --- Part D: OnboardingFlowScreen Step 3 学校包、权限与隐私边界（3 张） ---

    @Test
    @Config(sdk = [36], application = Application::class, qualifiers = TALL_STANDARD_QUALIFIERS)
    fun onboarding_step3SchoolPrivacy_light() = captureOnboarding(
        step = OnboardingWizardStep.SCHOOL_AND_PERMISSIONS,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], application = Application::class, qualifiers = TALL_STANDARD_QUALIFIERS)
    fun onboarding_step3SchoolPrivacy_dark() = captureOnboarding(
        step = OnboardingWizardStep.SCHOOL_AND_PERMISSIONS,
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], application = Application::class, qualifiers = FONT_200_QUALIFIERS)
    fun onboarding_step3SchoolPrivacy_font200() = captureOnboarding(
        step = OnboardingWizardStep.SCHOOL_AND_PERMISSIONS,
        darkTheme = false,
        fontScale = 2f
    )

    // --- Part E: OnboardingFlowScreen Step 4 导入课表与完成引导（3 张） ---

    @Test
    @Config(sdk = [36], application = Application::class, qualifiers = TALL_STANDARD_QUALIFIERS)
    fun onboarding_step4AcademicComplete_light() = captureOnboarding(
        step = OnboardingWizardStep.ACADEMIC_DATA_SETUP,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], application = Application::class, qualifiers = TALL_STANDARD_QUALIFIERS)
    fun onboarding_step4AcademicComplete_dark() = captureOnboarding(
        step = OnboardingWizardStep.ACADEMIC_DATA_SETUP,
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    @Config(sdk = [36], application = Application::class, qualifiers = FONT_200_QUALIFIERS)
    fun onboarding_step4AcademicComplete_font200() = captureOnboarding(
        step = OnboardingWizardStep.ACADEMIC_DATA_SETUP,
        darkTheme = false,
        fontScale = 2f
    )

    private fun captureOnboarding(
        step: OnboardingWizardStep,
        darkTheme: Boolean,
        fontScale: Float,
        uiDesignStyleKey: String = UiDesignStyle.FLUTTER_M3.key,
        themePaletteKey: String = PresetThemePalette.HAUT_BLUE.key
    ) {
        val prefs = AppPreferencesState(
            themeMode = if (darkTheme) "DARK" else "LIGHT",
            uiDesignStyle = uiDesignStyleKey,
            themePaletteKey = themePaletteKey,
            selectedCampusId = "lianhuajie",
            syncXnm = "2025",
            syncXqm = "3"
        )
        captureRoboImage {
            CampusPreviewHarness(
                darkTheme = darkTheme,
                fontScale = fontScale,
                reduceMotion = true,
                uiDesignStyleKey = uiDesignStyleKey,
                themePaletteKey = themePaletteKey
            ) {
                OnboardingFlowContent(
                    activeStep = step,
                    activeSchool = SchoolDirectory.hautProfile(),
                    isHautSchool = true,
                    prefs = prefs,
                    hasLocationPermission = false,
                    canPostNotifications = true,
                    canScheduleExactAlarms = false,
                    academicSyncState = OnboardingAcademicSyncUiState()
                )
            }
        }
    }

    private companion object {
        const val DOCK_MATRIX_QUALIFIERS = "w393dp-h960dp-440dpi"
        const val TALL_STANDARD_QUALIFIERS = "w393dp-h1080dp-440dpi"
        const val FONT_200_QUALIFIERS = "w393dp-h1600dp-440dpi"
    }
}

@Composable
private fun BottomDockAllThemesShowcase(
    darkTheme: Boolean,
    fontScale: Float
) {
    Column(modifier = Modifier.fillMaxSize()) {
        DockThemeSlice(
            label = "工大蓝 #053968 · Flutter M3",
            darkTheme = darkTheme,
            fontScale = fontScale,
            uiDesignStyleKey = UiDesignStyle.FLUTTER_M3.key,
            themePaletteKey = PresetThemePalette.HAUT_BLUE.key,
            selectedTab = PrimaryBottomTab.TODAY,
            simulateCustomBackdrop = false,
            modifier = Modifier.weight(1f)
        )
        DockThemeSlice(
            label = "Liquid Glass 液态毛玻璃",
            darkTheme = darkTheme,
            fontScale = fontScale,
            uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
            themePaletteKey = PresetThemePalette.LIQUID_GLASS.key,
            selectedTab = PrimaryBottomTab.TIMETABLE,
            simulateCustomBackdrop = false,
            modifier = Modifier.weight(1f)
        )
        DockThemeSlice(
            label = "清新森系 · 动态语义色",
            darkTheme = darkTheme,
            fontScale = fontScale,
            uiDesignStyleKey = UiDesignStyle.FRESH_BREEZE.key,
            themePaletteKey = PresetThemePalette.MINT_BREEZE.key,
            selectedTab = PrimaryBottomTab.GRADES,
            simulateCustomBackdrop = false,
            modifier = Modifier.weight(1f)
        )
        DockThemeSlice(
            label = "自定义背景底幕 · 低透明度护眼",
            darkTheme = darkTheme,
            fontScale = fontScale,
            uiDesignStyleKey = UiDesignStyle.CREAM_PASTEL.key,
            themePaletteKey = PresetThemePalette.PEACH_OOLONG.key,
            selectedTab = PrimaryBottomTab.CAMPUS,
            simulateCustomBackdrop = true,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun DockThemeSlice(
    label: String,
    darkTheme: Boolean,
    fontScale: Float,
    uiDesignStyleKey: String,
    themePaletteKey: String,
    selectedTab: PrimaryBottomTab,
    simulateCustomBackdrop: Boolean,
    modifier: Modifier = Modifier
) {
    Box(modifier = modifier.fillMaxWidth()) {
        CampusPreviewHarness(
            darkTheme = darkTheme,
            fontScale = fontScale,
            reduceMotion = true,
            uiDesignStyleKey = uiDesignStyleKey,
            themePaletteKey = themePaletteKey
        ) {
            val content: @Composable () -> Unit = {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(top = SpacingTokens.Md),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(horizontal = SpacingTokens.PageHorizontal)
                    )
                    XPeachBottomDock(
                        currentTab = selectedTab,
                        onSelectTab = {}
                    )
                }
            }

            if (simulateCustomBackdrop) {
                CompositionLocalProvider(
                    LocalHasActiveBackdrop provides true,
                    LocalGlassCardAlpha provides 0.35f
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.primaryContainer,
                                        MaterialTheme.colorScheme.tertiaryContainer,
                                        MaterialTheme.colorScheme.secondaryContainer
                                    )
                                )
                            )
                    ) {
                        content()
                    }
                }
            } else {
                content()
            }
        }
    }
}

@Composable
private fun BottomDockLiquidShellShowcase(
    darkTheme: Boolean,
    fontScale: Float
) {
    CampusPreviewHarness(
        darkTheme = darkTheme,
        fontScale = fontScale,
        reduceMotion = true,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            TimetableCourseSandboxChip(
                onClick = {},
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(
                        end = SpacingTokens.PageHorizontal,
                        bottom = SpacingTokens.FloatingDockClearance + SpacingTokens.Md
                    )
            )
            XPeachBottomDock(
                currentTab = PrimaryBottomTab.TIMETABLE,
                onSelectTab = {},
                modifier = Modifier.align(Alignment.BottomCenter)
            )
        }
    }
}

@Composable
private fun BottomDockCustomBackdropShowcase(
    darkTheme: Boolean,
    fontScale: Float
) {
    CampusPreviewHarness(
        darkTheme = darkTheme,
        fontScale = fontScale,
        reduceMotion = true,
        uiDesignStyleKey = UiDesignStyle.FLUTTER_M3.key,
        themePaletteKey = PresetThemePalette.HAUT_BLUE.key
    ) {
        CompositionLocalProvider(
            LocalHasActiveBackdrop provides true,
            LocalGlassCardAlpha provides 0.35f
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                MaterialTheme.colorScheme.primary,
                                MaterialTheme.colorScheme.tertiaryContainer,
                                MaterialTheme.colorScheme.primaryContainer
                            )
                        )
                    )
            ) {
                TimetableCourseSandboxChip(
                    onClick = {},
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(
                            end = SpacingTokens.PageHorizontal,
                            bottom = SpacingTokens.FloatingDockClearance + SpacingTokens.Md
                        )
                )
                XPeachBottomDock(
                    currentTab = PrimaryBottomTab.PROFILE,
                    onSelectTab = {},
                    modifier = Modifier.align(Alignment.BottomCenter)
                )
            }
        }
    }
}
