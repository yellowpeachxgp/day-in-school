package cn.edu.haut.campus.core.designsystem

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import android.graphics.Bitmap
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import cn.edu.haut.campus.core.designsystem.theme.DefaultDarkColorScheme
import cn.edu.haut.campus.core.designsystem.theme.DefaultLightColorScheme
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.theme.wcagContrastRatio
import cn.edu.haut.campus.core.designsystem.xiaxia.*
import cn.edu.haut.campus.core.model.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class XiaxiaRenderingTest {
    @get:Rule val compose = createComposeRule()

    @Test fun sampleColorsMatchAppliedLightTheme() = checkSampleColors(dark = false)

    @Test fun sampleColorsMatchAppliedDarkTheme() = checkSampleColors(dark = true)

    @Test fun sampleColorsMatchAppliedDynamicLightTheme() = checkSampleColors(dark = false, dynamic = true)

    @Test fun sampleColorsMatchAppliedDynamicDarkTheme() = checkSampleColors(dark = true, dynamic = true)

    private fun checkSampleColors(dark: Boolean, dynamic: Boolean = false) {
        val host = XiaxiaMix(XiaxiaSkin.MONO)
        var draft by mutableStateOf(XiaxiaMix())
        var glass by mutableStateOf(false)
        var opacity by mutableStateOf(0.52f)
        lateinit var applied: ColorScheme
        lateinit var preview: ColorScheme
        compose.setContent {
            val style = if (glass) UiDesignStyle.LIQUID_GLASS else UiDesignStyle.FLUTTER_M3
            // 分别走正式应用路径和另一套已保存外观内的局部试用，避免试用直接读到目标颜色。
            HautCampusTheme(
                darkTheme = dark, uiDesignStyleKey = style.key, wallpaperCardAlpha = opacity,
                dynamicColor = dynamic, userReducedMotion = true, xiaxia = draft
            ) { applied = MaterialTheme.colorScheme }
            HautCampusTheme(
                darkTheme = dark, uiDesignStyleKey = style.key, wallpaperCardAlpha = opacity,
                dynamicColor = dynamic, userReducedMotion = true, xiaxia = host
            ) {
                val original = MaterialTheme.colorScheme
                val bitmap = LocalLiquidGlassWallpaperBitmap.current
                XiaxiaSampleTheme(draft) {
                    preview = MaterialTheme.colorScheme
                    assertSame(bitmap, LocalLiquidGlassWallpaperBitmap.current)
                    assertEquals(draft, LocalXiaxia.current)
                    assertTrue(XPeachTheme.reducedMotion)
                }
                assertSame(original, MaterialTheme.colorScheme)
                assertEquals(host, LocalXiaxia.current)
            }
        }

        fun ColorScheme.colors() = listOf(
            background, surface, surfaceVariant, surfaceContainerLow, surfaceContainer,
            surfaceContainerHigh, surfaceContainerHighest, primaryContainer, secondaryContainer,
            tertiaryContainer, errorContainer, primary, onPrimary, onSurface, onBackground
        )

        val differences = mutableListOf<String>()
        val ink = XiaxiaMix(XiaxiaSkin.INK)
        for (mix in listOf(ink, ink.copy(keepPalette = true), XiaxiaMix())) {
            for ((enabled, alpha) in listOf(false to 0.52f, true to 0.52f, true to 0.84f, false to 0.84f)) {
                compose.runOnIdle {
                    draft = mix
                    glass = enabled
                    opacity = alpha
                }
                compose.runOnIdle {
                    val label = "${mix.skin} 沿用=${mix.keepPalette} 玻璃=$enabled 不透明度=$alpha"
                    assertEquals(label, if (enabled) alpha else 1f, applied.surface.alpha, 0.005f)
                    if (enabled) assertEquals(label, Color.Transparent, applied.background)
                    else assertEquals(label, 1f, applied.background.alpha, 0.005f)
                    if (applied.colors() != preview.colors()) differences += label
                }
            }
        }
        assertEquals("试用与正式配色不同", emptyList<String>(), differences)
    }

    @Test fun allSkinsKeepReadableTextAndCanRespectCurrentPalette() {
        for (dark in listOf(true, false)) {
            val base = if (dark) DefaultDarkColorScheme else DefaultLightColorScheme
            for (skin in XiaxiaSkin.entries) {
                val mix = XiaxiaMix(skin = skin)
                assertSame(base, mix.copy(keepPalette = true).scheme(base, dark))
                val palette = mix.scheme(base, dark)
                if (skin == XiaxiaSkin.BASE) {
                    // 旧主题有自己的基线，只验证未选择夏夏外观时原样返回。
                    assertSame(base, palette)
                    continue
                }
                listOf(
                    palette.primary to palette.surface,
                    palette.primary to palette.background,
                    palette.secondary to palette.surface,
                    palette.secondary to palette.background,
                    palette.onSurfaceVariant to palette.primaryContainer,
                    palette.onSurface to palette.surface,
                    palette.onBackground to palette.background,
                    palette.onSurfaceVariant to palette.surfaceVariant,
                    palette.onPrimary to palette.primary,
                    palette.onPrimaryContainer to palette.primaryContainer,
                    palette.onSecondary to palette.secondary,
                    palette.onSecondaryContainer to palette.secondaryContainer
                ).forEachIndexed { index, (fg, bg) ->
                    assertTrue("$skin $dark $index ${wcagContrastRatio(fg, bg)}", wcagContrastRatio(fg, bg) >= 4.5f)
                }
            }
        }
    }

    @Test fun systemAndProfileMotionLimitsOverrideCustomKit() {
        var systemOff by mutableStateOf(false)
        var profileOff by mutableStateOf(false)
        var resolved: List<String?> = emptyList()
        compose.setContent {
            HautCampusTheme(userReducedMotion = systemOff, xiaxia = XiaxiaMix(kit = MotionKit.SPACE, reduced = profileOff)) {
                resolved = MotionSlot.entries.map { activeEffect(it)?.id }
            }
        }
        compose.runOnIdle {
            assertTrue(resolved.all { it != null })
            systemOff = true
        }
        compose.runOnIdle {
            assertTrue(resolved.all { it == null })
            systemOff = false
            profileOff = true
        }
        compose.runOnIdle { assertTrue(resolved.all { it == null }) }
    }

    @Test fun buttonSwitchAndSliderKeepSingleActionAndCanChangeKits() {
        var kit by mutableStateOf(MotionKit.ORIGINAL)
        var clicks = 0
        var toggles = 0
        var enabled by mutableStateOf(false)
        var slider by mutableStateOf(.5f)
        compose.setContent {
            HautCampusTheme(userReducedMotion = false, xiaxia = XiaxiaMix(kit = kit)) {
                Column {
                    CampusPrimaryButton("加入计划", { clicks++ }, Modifier.testTag("button"))
                    XPeachSwitch(enabled, { toggles++; enabled = it }, Modifier.testTag("switch"))
                    XiaxiaSlider(slider, { slider = it }, Modifier.testTag("slider"))
                    XiaxiaLoader(Modifier.size(32.dp), MaterialTheme.colorScheme.primary) {}
                }
            }
        }
        compose.mainClock.autoAdvance = false
        for ((index, next) in MotionKit.entries.withIndex()) {
            compose.runOnIdle { kit = next; slider = .5f }
            compose.mainClock.advanceTimeByFrame()
            compose.onNodeWithTag("button").performTouchInput { down(center) }
            compose.mainClock.advanceTimeBy(80)
            compose.onNodeWithTag("button").performTouchInput { up() }
            compose.onNodeWithTag("switch").performClick()
            compose.onNodeWithTag("slider").performTouchInput { swipe(center, percentOffset(.94f, .5f), 300) }
            compose.mainClock.advanceTimeBy(800)
            compose.runOnIdle {
                assertEquals(index+1, clicks)
                assertEquals(index+1, toggles)
                assertTrue("$next 拖动结果 $slider", slider > .8f)
            }
        }
    }

    @Test fun tapsNearBothTrackEndsWorkWithEveryKit() {
        var kit by mutableStateOf(MotionKit.ORIGINAL)
        var value by mutableStateOf(.5f)
        var finishes = 0
        compose.setContent {
            HautCampusTheme(userReducedMotion = false, xiaxia = XiaxiaMix(kit = kit)) {
                Box(Modifier.padding(16.dp)) {
                    Box(Modifier.fillMaxWidth().testTag("trackArea")) {
                        XiaxiaSlider(value, { value = it }, Modifier.testTag("track"), onValueChangeFinished = { finishes++ })
                    }
                }
            }
        }
        for ((i, next) in MotionKit.entries.withIndex()) {
            compose.runOnIdle { kit = next }
            val hasDial = XiaxiaMix(kit = next).effect(MotionSlot.SLIDER)?.hasDial == true
            val node = compose.onNodeWithTag("trackArea")
            val bounds = node.fetchSemanticsNode().boundsInRoot
            val semantics = compose.onNodeWithTag("track").fetchSemanticsNode().boundsInRoot
            node.performTouchInput { click(Offset(width - 2f, centerY)) }
            compose.runOnIdle { assertTrue("$next 右端 $value 区域 $bounds 语义 $semantics 完成 $finishes", value >= .98f) }
            node.performTouchInput { click(Offset(if (hasDial) 68.dp.toPx() + 2f else 2f, centerY)) }
            compose.runOnIdle {
                assertTrue("$next 左端 $value 区域 $bounds 语义 $semantics", value <= .02f)
                assertEquals(next.name, (i + 1) * 2, finishes)
            }
        }
    }

    @Test fun everyIllustratedTrackAcceptsTapDragAndSingleFinish() {
        var id by mutableStateOf("28-volume-subwoofer")
        var value by mutableStateOf(.5f)
        var finishes = 0
        compose.setContent {
            HautCampusTheme(xiaxia = XiaxiaMix(overrides = mapOf(MotionSlot.SLIDER to id))) {
                Box(Modifier.padding(16.dp)) {
                    Box(Modifier.fillMaxWidth().testTag("linear")) {
                        XiaxiaSlider(value, { value = it }, onValueChangeFinished = { finishes++ })
                    }
                }
            }
        }
        val node = compose.onNodeWithTag("linear")
        val tracks = XiaxiaCatalog.bySlot.getValue(MotionSlot.SLIDER).filterNot { it.hasDial }
        for ((i, fx) in tracks.withIndex()) {
            compose.runOnIdle { id = fx.id }
            node.performTouchInput { click(Offset(2f, centerY)) }
            compose.runOnIdle { assertEquals(fx.id, 0f, value, .001f) }
            node.performTouchInput { swipe(percentOffset(.05f, .5f), percentOffset(.94f, .5f), 240) }
            compose.runOnIdle {
                assertTrue("${fx.id} 滑动后 $value", value > .8f)
                assertEquals(fx.id, 2 * (i + 1), finishes)
            }
        }
    }

    @Test fun rangeInspiredTracksKeepOneSliderAndOneBusinessValue() {
        var id by mutableStateOf("33-slider-range")
        var value by mutableStateOf(.5f)
        var finishes = 0
        compose.setContent {
            HautCampusTheme(xiaxia = XiaxiaMix(overrides = mapOf(MotionSlot.SLIDER to id))) {
                XiaxiaSlider(
                    value = value,
                    onValueChange = { value = it },
                    modifier = Modifier.testTag("singleRangeSlider"),
                    onValueChangeFinished = { finishes++ }
                )
            }
        }
        for ((index, effect) in listOf("33-slider-range", "18-mono-slider").withIndex()) {
            compose.runOnIdle { id = effect; value = .5f }
            compose.onAllNodes(
                SemanticsMatcher.keyIsDefined(androidx.compose.ui.semantics.SemanticsActions.SetProgress)
            ).assertCountEquals(1)
            compose.onNodeWithTag("singleRangeSlider").assertRangeInfoEquals(
                androidx.compose.ui.semantics.ProgressBarRangeInfo(.5f, 0f..1f)
            ).performTouchInput {
                swipe(percentOffset(.08f, .5f), percentOffset(.92f, .5f), 220)
            }
            compose.runOnIdle {
                assertTrue("$effect 仍应写入单值", value > .8f)
                assertEquals((index + 1), finishes)
            }
        }
    }

    @Test fun rotaryTapDragAndAccessibilityShareSteppedBusinessValues() {
        var id by mutableStateOf("34-knob-detent")
        var value by mutableStateOf(2f)
        var finishes = 0
        var enabled by mutableStateOf(true)
        compose.setContent {
            val mix = XiaxiaMix(overrides = mapOf(MotionSlot.SLIDER to id), reduced = true)
            HautCampusTheme(xiaxia = mix) {
                Box(Modifier.padding(16.dp)) {
                    Box(Modifier.fillMaxWidth().testTag("dialArea")) {
                        XiaxiaSlider(value, { value = it }, Modifier.testTag("dial"), enabled = enabled,
                            valueRange = -2f..6f, steps = 7, onValueChangeFinished = { finishes++ })
                    }
                }
            }
        }
        val node = compose.onNodeWithTag("dialArea")
        for (dial in XiaxiaCatalog.all.filter { it.hasDial }) {
            compose.runOnIdle { id = dial.id; value = -2f }
            node.performTouchInput { click(Offset(32.dp.toPx(), centerY - 24.dp.toPx())) }
            compose.runOnIdle { assertEquals(dial.id, 2f, value, .001f) }
            node.performTouchInput {
                down(Offset(32.dp.toPx(), centerY - 24.dp.toPx()))
                moveTo(Offset(49.dp.toPx(), centerY - 17.dp.toPx()))
                moveTo(Offset(56.dp.toPx(), centerY))
                up()
            }
            compose.runOnIdle { assertEquals(dial.id, 5f, value, .001f) }
        }
        compose.runOnIdle { assertEquals(XiaxiaCatalog.all.count { it.hasDial } * 2, finishes) }
        compose.onNodeWithTag("dial").performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(-1f) }
        compose.runOnIdle { assertEquals(-1f, value, .001f); enabled = false }
        compose.onNodeWithTag("dial").assertIsNotEnabled().performTouchInput { click(center) }
        compose.runOnIdle { assertEquals(-1f, value, .001f) }
        assertTrue(dialDelta(3.1f, -3.1f) in 0f..0.03f)
        assertTrue(dialDelta(-3.1f, 3.1f) in -.03f..0f)
    }

    @Test fun typingPreservesTheSearchActionAndNeverReplaysInput() {
        var id by mutableStateOf("22-keyboard-cat")
        var text by mutableStateOf("")
        var submitted = 0
        compose.setContent {
            HautCampusTheme(userReducedMotion = false, xiaxia = XiaxiaMix(overrides = mapOf(MotionSlot.INPUT to id))) {
                XPeachSearchField(text, { text = it }, "查找课程", onSearch = { submitted++ }, modifier = Modifier.testTag("query"))
            }
        }
        val field = compose.onNodeWithTag("query")
        val keys = XiaxiaCatalog.all.filter { it.issue == 22 }
        for ((i, fx) in keys.withIndex()) {
            compose.runOnIdle { id = fx.id }
            field.performTextInput("高数")
            field.assertTextContains("高数").performImeAction()
            field.performTextReplacement("数")
            field.performTextClearance()
            compose.runOnIdle { assertEquals("", text); assertEquals(i + 1, submitted) }
        }
    }

    @Test fun inkDeckSelectsTheActualItemAndCollapsesWithoutReordering() {
        var selected by mutableStateOf<String?>(null)
        val items = listOf("课表", "待办", "天气", "快递")
        compose.setContent {
            HautCampusTheme(userReducedMotion = true, xiaxia = XiaxiaMix(XiaxiaSkin.INK, MotionKit.INK)) {
                Column { XiaxiaDeck(items, { it }, selected) { selected = it } }
            }
        }
        compose.onNodeWithTag("xiaxia_deck_课表").performClick().assertIsSelected()
        compose.onNodeWithTag("xiaxia_deck_待办").performClick().assertIsSelected()
        compose.runOnIdle { assertEquals("待办", selected) }
        compose.onNodeWithTag("xiaxia_deck_待办").performClick()
        compose.runOnIdle { assertNull(selected) }
    }

    @Test fun inkDeckHorizontalScrollSelectsCenteredCardWithoutChangingOrder() {
        var selected by mutableStateOf<String?>(null)
        val items = listOf("课表", "待办", "天气", "快递")
        val actions = mutableListOf<String?>()
        compose.setContent {
            HautCampusTheme(userReducedMotion = true, xiaxia = XiaxiaMix(XiaxiaSkin.INK, MotionKit.INK)) {
                Column(Modifier.width(304.dp)) {
                    XiaxiaDeck(items, { it }, selected) { actions.add(it); selected = it }
                }
            }
        }
        val deck = compose.onNodeWithTag("xiaxia_deck")
        deck.performTouchInput { swipe(percentOffset(.96f, .5f), percentOffset(.04f, .5f), 220) }
        // 四张卡共 544 dp，滑到末端时视口中心落在第三张。
        compose.runOnIdle { assertEquals(listOf("天气"), actions) }
        compose.onNodeWithTag("xiaxia_deck_天气").assertIsSelected().assertIsDisplayed()
        deck.performTouchInput { swipe(percentOffset(.04f, .5f), percentOffset(.96f, .5f), 220) }
        compose.runOnIdle { assertEquals(listOf("天气", "待办"), actions) }
        compose.onNodeWithTag("xiaxia_deck_待办").assertIsSelected().assertIsDisplayed()
        items.forEachIndexed { index, id ->
            deck.performScrollToIndex(index)
            compose.onNodeWithTag("xiaxia_deck_$id").assertIsDisplayed()
                .assertTextContains((index + 1).toString().padStart(2, '0'))
        }
        compose.runOnIdle { assertEquals(listOf("天气", "待办"), actions) }
    }

    @Test fun inkDeckCardMotionUsesTheViewportCenterAsItsZeroPoint() {
        assertEquals(0f, deckCardFocus(88, 128, 0, 304), .001f)
        assertTrue(deckCardFocus(4, 128, 0, 304) < 0f)
        assertTrue(deckCardFocus(260, 128, 0, 304) > 0f)
        assertEquals(
            deckCardFocus(88, 128, 0, 304),
            deckCardFocus(112, 128, 24, 328),
            .001f
        )
    }

    @Test fun storyboardsDrawDistinctTimelinesAndRingRespondsToCamera() {
        val bitmap = Bitmap.createBitmap(192, 96, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap.asImageBitmap())
        val scope = CanvasDrawScope()
        val pixels = IntArray(bitmap.width * bitmap.height)
        fun frame(label: String, draw: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit): Int {
            bitmap.eraseColor(0)
            scope.draw(Density(1f), LayoutDirection.Ltr, canvas, Size(192f, 96f), draw)
            bitmap.getPixels(pixels, 0, 192, 0, 0, 192, 96)
            assertTrue(label, pixels.any { it != 0 })
            return pixels.contentHashCode()
        }
        try {
            val signatures = mutableMapOf<List<Int>, String>()
            val times = listOf(.13f, .43f, .78f)
            for (fx in XiaxiaCatalog.all.filterNot { it.upstreamInteractive }) {
                val hashes = times.map { t -> frame(fx.id) { drawStoryboard(fx, t, Color.Blue) } }
                assertTrue(fx.id, hashes.distinct().size > 1)
                val other = signatures.put(hashes, fx.id)
                assertNull("${fx.id} 与 $other 画面重复", other)
            }
            assertEquals(97, signatures.size)
            // 分开核对十个反馈，不能靠底层图标或原有点击波纹使空画布过关。
            val reactions = XiaxiaCatalog.all.filter { it.issue == 35 }
            val reactionFrames = reactions.map { fx ->
                val frames = times.map { t -> frame(fx.id) { drawReaction(fx, t, 0f, .67f, Color.Blue, Color.Red) } }
                assertEquals(fx.id, times.size, frames.distinct().size)
                frames
            }
            assertEquals(10, reactionFrames.distinct().size)
            val faces = XiaxiaCatalog.all.filter { it.issue == 31 && it.number !in listOf(2, 5, 6) }
            val clockFrames = faces.map { fx ->
                val frames = times.map { t ->
                    frame(fx.id) { drawClockFace(fx, 1499L, t, Color.Blue, Color.Black, Color.White) }
                }
                assertEquals(fx.id, times.size, frames.distinct().size)
                frames
            }
            assertEquals(7, clockFrames.distinct().size)
            assertEquals(3, times.map { t -> frame("点阵") { drawMatrix("24:59", t, Color.Blue) } }.distinct().size)
            val ring = GlassRing()
            assertEquals(3, times.map { t -> frame("玻璃环") { ring.draw(this, t*TAU, t, 1f, Color.Blue, Color.Cyan) } }.distinct().size)
        } finally {
            bitmap.recycle()
        }
    }

    @Test fun allDecorativeMarksDrawAtStartMiddleAndEnd() {
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap.asImageBitmap())
        val pixels = IntArray(64 * 64)
        val scope = CanvasDrawScope()
        try {
            for (effect in XiaxiaCatalog.all) {
                bitmap.eraseColor(0)
                for (frame in listOf(0f, .5f, 1f)) {
                    scope.draw(Density(1f), LayoutDirection.Ltr, canvas, Size(64f, 64f)) {
                        drawMark(effect, Offset(32f, 32f), 24f, frame, effect.tint(Color.Blue))
                    }
                }
                bitmap.getPixels(pixels, 0, 64, 0, 0, 64, 64)
                assertTrue(effect.id, pixels.any { it != 0 })
            }
        } finally {
            bitmap.recycle()
        }
    }
}
