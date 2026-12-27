package cn.edu.haut.campus.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.xiaxia.LocalXiaxia
import cn.edu.haut.campus.core.model.MotionSlot
import cn.edu.haut.campus.core.model.XiaxiaMix
import cn.edu.haut.campus.feature.settings.root.theme.preview.SettingsThemePreviewFixtures
import cn.edu.haut.campus.feature.settings.root.ui.ThemePaletteAndCardLayoutSection
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-440dpi")
class SettingsThemeSliderTest {
    @get:Rule val compose = createComposeRule()

    @Test fun defaultSlidersKeepBusinessRangesAndCallbacks() = checkSettings(null)
    @Test fun illustratedSlidersKeepBusinessRangesAndCallbacks() = checkSettings("33-slider-snap")
    @Test fun dialSlidersKeepBusinessRangesAndCallbacks() = checkSettings("34-knob-jelly")

    private data class Control(
        val name: String,
        val range: ClosedFloatingPointRange<Float>,
        val initial: Float,
        val target: Float,
        val spokenValue: String
    )

    private fun checkSettings(effect: String?) {
        val mix = if (effect == null) XiaxiaMix() else XiaxiaMix(overrides = mapOf(MotionSlot.SLIDER to effect))
        val prefs = SettingsThemePreviewFixtures.richLiquidGlass.prefs.copy(
            themePaletteKey = "CUSTOM",
            customThemeSeedArgb = 0xFFFF0000L,
            xiaxia = mix
        )
        val wallpaper = mutableListOf<Triple<Float?, Float?, Float?>>()
        val palettes = mutableListOf<Pair<String, Long?>>()
        compose.setContent {
            CampusPreviewHarness(fontScale = if (effect == null) 1f else 2f, reduceMotion = true) {
                CompositionLocalProvider(LocalXiaxia provides mix) {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        ThemePaletteAndCardLayoutSection(
                            prefs = prefs,
                            onSelectThemeMode = { fail() },
                            onSelectUiDesignStyle = { fail() },
                            onApplyCuratedPreset = { _, _, _ -> fail() },
                            onToggleDynamicColor = { fail() },
                            onSelectPalette = { key, seed -> palettes += key to seed },
                            onSyncDesktopWallpaper = { fail() },
                            onExtractDesktopColors = { fail() },
                            onPickWallpaperImage = { fail() },
                            onUpdateWallpaperParams = { alpha, blur, card -> wallpaper += Triple(alpha, blur, card) },
                            onResetWallpaperParams = { fail() },
                            onClearWallpaper = { fail() },
                            onUpdateCardLayout = { _, _, _ -> fail() },
                            onResetCardLayout = { fail() }
                        )
                    }
                }
            }
        }

        val controls = listOf(
            Control("卡片不透明度", 0.18f..0.98f, .72f, .50f, "50%"),
            Control("背景模糊度", 0f..35f, 16f, 20f, "20 dp"),
            Control("背景不透明度", .05f..1f, .55f, .80f, "80%"),
            Control("色相", 0f..360f, 0f, 120f, "120°"),
            Control("饱和度", .05f..1f, 1f, .50f, "50%"),
            Control("明度", .20f..1f, 1f, .80f, "80%")
        )
        val adjustable = SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)
        val sliders = compose.onAllNodes(adjustable).assertCountEquals(6).fetchSemanticsNodes()
        assertEquals(
            controls.map { it.name }.sorted(),
            sliders.flatMap { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }.sorted()
        )
        fun node(item: Control) = compose.onNode(adjustable and hasContentDescription(item.name))
        fun checkValues(changed: Int) {
            controls.forEachIndexed { index, item ->
                val info = node(item).fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
                assertEquals(item.range, info.range)
                assertEquals(0, info.steps)
                assertEquals(if (index < changed) item.target else item.initial, info.current, .0001f)
            }
        }
        checkValues(0)
        val expected = listOf(
            Triple(null, null, .50f),
            Triple(null, 20f, null),
            Triple(.80f, null, null)
        )
        controls.forEachIndexed { index, item ->
            node(item).performScrollTo().assertIsDisplayed()
                .performSemanticsAction(SemanticsActions.SetProgress) { assertTrue(it(item.target)) }
            node(item).assert(hasStateDescription(item.spokenValue))
            checkValues(index + 1)
            compose.runOnIdle {
                assertEquals(expected.take(index + 1), wallpaper)
                assertTrue(palettes.isEmpty())
            }
        }

        // 三个配色分量只修改草稿，点应用时才提交一次最终颜色。
        compose.onNodeWithText("应用配色").performScrollTo().assertIsDisplayed().performClick()
        compose.runOnIdle {
            assertEquals(expected, wallpaper)
            assertEquals(listOf("CUSTOM" to 0xFF66CC66L), palettes)
        }
    }
}
