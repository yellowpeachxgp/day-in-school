package cn.edu.haut.campus.core.designsystem

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.*
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.theme.DefaultLightColorScheme
import cn.edu.haut.campus.core.designsystem.theme.DefaultDarkColorScheme
import cn.edu.haut.campus.core.designsystem.xiaxia.*
import cn.edu.haut.campus.core.model.*
import com.github.takahirom.roborazzi.captureRoboImage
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
class XiaxiaScenesTest {
    @get:Rule val compose = createComposeRule()

    private fun signature(width: Int = 120, height: Int = 120, crop: Int = 0, draw: DrawScope.() -> Unit): Int {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(bitmap.asImageBitmap())
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, canvas, Size(width.toFloat(),height.toFloat()), draw)
            val w = width-2*crop
            val h = height-2*crop
            val pixels = IntArray(w*h)
            bitmap.getPixels(pixels,0,w,crop,crop,w,h)
            assertTrue("场景为空", pixels.any { it != 0 })
            return pixels.contentHashCode()
        } finally {
            bitmap.recycle()
        }
    }

    private val times = listOf(.12f,.43f,.78f)

    @Test fun pullArtworkChangesWithoutCountingTheOuterSpinner() {
        for (colors in listOf(DefaultLightColorScheme,DefaultDarkColorScheme)) {
            val frames = XiaxiaCatalog.all.filter { it.issue == 36 }.map { fx ->
                fun frame(p: Float, busy: Boolean, t: Float, result: Boolean? = null) =
                    signature(crop = 24) { drawPullScene(fx,p,busy,t,colors,result) }
                assertNotEquals(fx.id,frame(.2f,false,0f),frame(1f,false,0f))
                assertEquals(fx.id,frame(.5f,false,0f),frame(.5f,false,.8f))
                assertNotEquals(fx.id,frame(1f,false,0f,true),frame(1f,false,0f,false))
                val running = times.map { frame(1f,true,it) }
                assertEquals(fx.id,3,running.distinct().size)
                running
            }
            assertEquals(10,frames.distinct().size)
        }
    }

    @Test fun switchFramesAreDistinctAndKeepOneActionOnRowsAndDirectSwitches() {
        val switches = XiaxiaCatalog.all.filter { it.issue == 26 }
        for (colors in listOf(DefaultLightColorScheme,DefaultDarkColorScheme)) {
            val frames = switches.map { fx ->
                val series = listOf(0f,.45f,1f).map { t -> signature(52,32) { drawSwitchScene(fx,t,colors) } }
                assertEquals(fx.id,3,series.distinct().size)
                series
            }
            assertEquals(10,frames.distinct().size)
        }
        var id by mutableStateOf(switches.first().id)
        var checked by mutableStateOf(false)
        var enabled by mutableStateOf(true)
        var quiet by mutableStateOf(false)
        var changes = 0
        val update: (Boolean) -> Unit = { changes++; checked = it }
        compose.setContent {
            CampusPreviewHarness(reduceMotion = quiet) {
                XiaxiaSampleTheme(XiaxiaMix(overrides = mapOf(MotionSlot.SWITCH to id))) {
                    Column {
                        XPeachSwitch(checked,update,Modifier.testTag("direct"),enabled)
                        XPeachSwitchRow("显示天气",checked,update,Modifier.testTag("row"),enabled = enabled)
                    }
                }
            }
        }
        val direct = compose.onNodeWithTag("direct")
        val row = compose.onNodeWithTag("row")
        for (fx in switches) for (reduced in listOf(false,true)) {
            compose.runOnIdle { id = fx.id; enabled = true; changes = 0; quiet = reduced }
            direct.assertIsOff().performTouchInput { down(center); cancel() }
            row.assertIsOff().performTouchInput { down(center); cancel() }
            compose.runOnIdle { assertEquals(fx.id,0,changes) }
            direct.performTouchInput { click(center) }
            row.assertIsOn().performClick()
            direct.assertIsOff()
            compose.runOnIdle { assertEquals(fx.id,2,changes); enabled = false }
            direct.assertIsNotEnabled().performTouchInput { click(center) }
            row.assertIsNotEnabled().performTouchInput { click(center) }
            compose.runOnIdle { assertEquals(fx.id,2,changes) }
        }
    }

    @Test fun progressNeverPaintsAheadAndKeepsExactSemanticsWhenRetreating() {
        val effects = XiaxiaCatalog.all.filter { it.issue == 27 }
        for (colors in listOf(DefaultLightColorScheme,DefaultDarkColorScheme)) {
            val frames = effects.map { fx ->
                val series = times.map { t -> signature(240,12) { drawProgressScene(fx,.56f,t,colors) } }
                assertEquals(fx.id,3,series.distinct().size)
                val empty = signature(240,12) { drawProgressScene(fx,0f,1f,colors) }
                for (dir in LayoutDirection.entries) {
                    val bitmap = Bitmap.createBitmap(240,12,Bitmap.Config.ARGB_8888)
                    try {
                        fun pixels(value: Float): IntArray {
                            bitmap.eraseColor(0)
                            CanvasDrawScope().draw(Density(1f),dir,Canvas(bitmap.asImageBitmap()),Size(240f,12f)) {
                                drawProgressScene(fx,value,.56f,colors)
                            }
                            return IntArray(240*12).also { bitmap.getPixels(it,0,240,0,0,240,12) }
                        }
                        val blank = pixels(0f)
                        val half = pixels(.5f)
                        val full = pixels(1f)
                        assertNotEquals(fx.id,empty,full.contentHashCode())
                        val future = blank.indices.filter { ((it%240)>=120) == (dir==LayoutDirection.Ltr) }
                        assertTrue(fx.id,future.all { half[it] == blank[it] })
                        assertTrue(fx.id,future.any { full[it] != half[it] })
                        assertTrue(fx.id,half.indices.any { half[it] != blank[it] })
                    } finally {
                        bitmap.recycle()
                    }
                }
                series
            }
            assertEquals(10,frames.distinct().size)
        }
        var id by mutableStateOf(effects.first().id)
        var value by mutableFloatStateOf(0f)
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                XiaxiaSampleTheme(XiaxiaMix(overrides = mapOf(MotionSlot.PROGRESS to id))) {
                    androidx.compose.material3.LinearProgressIndicator(progress = { value },
                        modifier = Modifier.testTag("progress").xiaxiaProgress(value).fillMaxWidth().height(4.dp))
                }
            }
        }
        for (fx in effects) for (p in listOf(0f,.37f,1f,.2f)) {
            compose.runOnIdle { id = fx.id; value = p }
            compose.onNodeWithTag("progress").assertRangeInfoEquals(
                androidx.compose.ui.semantics.ProgressBarRangeInfo(p,0f..1f))
        }
    }

    @Test fun buttonsAnimateAtThePressWithoutMovingTargetsOrAddingActions() {
        val effects = XiaxiaCatalog.all.filter { it.issue == 29 }
        val frames = effects.map { fx ->
            val series = times.map { t ->
                signature(156,48) {
                    drawButtonScene(fx,t,androidx.compose.ui.geometry.Offset(38f,21f),3,DefaultLightColorScheme)
                }
            }
            assertEquals(fx.id,3,series.distinct().size)
            series
        }
        assertEquals(10,frames.distinct().size)
        var id by mutableStateOf(effects.first().id)
        var enabled by mutableStateOf(true)
        var quiet by mutableStateOf(false)
        var clicks = 0
        compose.setContent {
            CampusPreviewHarness(reduceMotion = quiet) {
                XiaxiaSampleTheme(XiaxiaMix(overrides = mapOf(MotionSlot.BUTTON to id))) {
                    Column(Modifier.padding(12.dp)) {
                        cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton(
                            "试用", { clicks++ }, Modifier.fillMaxWidth().testTag("action"), enabled)
                    }
                }
            }
        }
        val button = compose.onNodeWithTag("action")
        val initial = button.fetchSemanticsNode().boundsInRoot
        for (fx in effects) for (reduced in listOf(false,true)) {
            compose.runOnIdle { id = fx.id; quiet = reduced; enabled = true; clicks = 0 }
            button.performTouchInput { down(percentOffset(.1f,.5f)) }
            compose.mainClock.advanceTimeBy(600)
            assertEquals(fx.id,initial,button.fetchSemanticsNode().boundsInRoot)
            button.performTouchInput { cancel() }
            compose.runOnIdle { assertEquals(fx.id,0,clicks) }
            button.performTouchInput {
                down(percentOffset(.9f,.5f))
                advanceEventTime(160)
                up()
                click(center)
            }
            button.performClick()
            compose.runOnIdle { assertEquals(fx.id,3,clicks); enabled = false }
            button.assertIsNotEnabled().performTouchInput { click(center) }
            compose.runOnIdle { assertEquals(fx.id,3,clicks) }
        }
    }

    @Test fun lightMotionSheet() = sheet(false)
    @Test fun darkMotionSheet() = sheet(true)

    private fun sheet(dark: Boolean) {
        fun issue(number: Int) = XiaxiaCatalog.all.filter { it.issue == number }
        val pulls = issue(36)
        val switches = issue(26)
        val tracks = issue(27)
        val buttons = issue(29)
        val loaders = issue(30)
        compose.setContent {
            CampusPreviewHarness(darkTheme = dark,reduceMotion = true) {
                val colors = MaterialTheme.colorScheme
                Column(Modifier.padding(16.dp),verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.Text(if (dark) "刷新中 · 开启 · 进度 · 松手 · 加载" else "下拉 · 关闭 · 进度 · 按下 · 加载",
                        style = MaterialTheme.typography.titleLarge)
                    repeat(10) { i ->
                        Row(Modifier.fillMaxWidth(),horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            Canvas(Modifier.size(68.dp)) {
                                drawPullScene(pulls[i],if (dark) 1f else .8f,dark,.39f,colors)
                            }
                            Canvas(Modifier.width(52.dp).height(32.dp)) {
                                drawSwitchScene(switches[i],if (dark) 1f else 0f,colors)
                            }
                            Canvas(Modifier.weight(1f).height(12.dp)) {
                                drawProgressScene(tracks[i],if (dark) .81f else .54f,.53f,colors)
                            }
                            Canvas(Modifier.width(76.dp).height(48.dp)) {
                                drawRoundRect(colors.primaryContainer,cornerRadius = androidx.compose.ui.geometry.CornerRadius(size.height*.3f))
                                drawButtonScene(buttons[i],if (dark) .63f else .26f,center,3,colors)
                            }
                            Canvas(Modifier.size(32.dp)) {
                                drawLoadingScene(loaders[i],if (dark) .71f else .22f,colors.primary)
                            }
                        }
                    }
                }
            }
        }
        compose.onRoot().captureRoboImage()
    }

    @Test fun loadingLoopsHaveDistinctFramesAndNeverExposeInventedProgress() {
        val effects = XiaxiaCatalog.all.filter { it.issue == 30 }
        val frames = effects.map { fx ->
            val series = times.map { t -> signature(48,48) { drawLoadingScene(fx,t,DefaultLightColorScheme.primary) } }
            assertEquals(fx.id,3,series.distinct().size)
            series
        }
        assertEquals(10,frames.distinct().size)
        var id by mutableStateOf(effects.first().id)
        var quiet by mutableStateOf(false)
        compose.setContent {
            CampusPreviewHarness(reduceMotion = quiet) {
                XiaxiaSampleTheme(XiaxiaMix(overrides = mapOf(MotionSlot.LOADING to id))) {
                    XiaxiaLoader(Modifier.size(32.dp).testTag("running"),MaterialTheme.colorScheme.primary) {
                        Box(Modifier.size(32.dp).testTag("静态"))
                    }
                }
            }
        }
        for (fx in effects) {
            compose.runOnIdle { id = fx.id; quiet = false }
            compose.onNodeWithTag("running").assertRangeInfoEquals(
                androidx.compose.ui.semantics.ProgressBarRangeInfo.Indeterminate)
            compose.runOnIdle { quiet = true }
            compose.onNodeWithTag("running").assertDoesNotExist()
            compose.onNodeWithTag("静态").assertExists()
        }
    }
}
