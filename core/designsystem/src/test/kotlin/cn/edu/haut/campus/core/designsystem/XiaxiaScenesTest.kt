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
}
