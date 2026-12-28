package cn.edu.haut.campus.core.designsystem

import android.graphics.Bitmap
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.*
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.theme.DefaultDarkColorScheme
import cn.edu.haut.campus.core.designsystem.theme.DefaultLightColorScheme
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
class XiaxiaSliderScenesTest {
    @get:Rule val compose = createComposeRule()
    private val scenes = XiaxiaCatalog.all.filter { it.issue == 33 }
    private fun mix(effect: XiaxiaEffect) = XiaxiaMix(overrides = mapOf(MotionSlot.SLIDER to effect.id))

    @Test fun singleValueScenesHaveDistinctArtworkAtSamePositionAndSettleWithoutDrift() {
        val bitmap = Bitmap.createBitmap(236, 44, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap.asImageBitmap())
        val pixels = IntArray(236*44)
        val scope = CanvasDrawScope()
        try {
            for (scheme in listOf(DefaultLightColorScheme, DefaultDarkColorScheme)) {
                val series = scenes.filter { it.id != "33-slider-range" }.map { fx ->
                    fun frame(p: Float, lag: Float = 0f, engaged: Boolean = false): Int {
                        bitmap.eraseColor(0)
                        scope.draw(Density(1f), LayoutDirection.Ltr, canvas, Size(236f,44f)) {
                            drawSliderScene(fx,p,lag,engaged,0,scheme)
                        }
                        bitmap.getPixels(pixels,0,236,0,0,236,44)
                        assertTrue(fx.id, pixels.any { it != 0 })
                        return pixels.contentHashCode()
                    }
                    val rest = frame(.42f)
                    assertNotEquals(fx.id,rest,frame(.42f,engaged = true))
                    if (fx.id in listOf("33-slider-gravity","33-slider-snap","33-slider-elastic","33-slider-blocks")) {
                        assertNotEquals(fx.id,rest,frame(.42f,.2f))
                    }
                    assertEquals(fx.id,rest,frame(.42f))
                    listOf(frame(0f),rest,frame(1f)).also { assertEquals(fx.id,3,it.distinct().size) }
                }
                assertEquals(9,series.map { it[1] }.distinct().size)
            }
        } finally {
            bitmap.recycle()
        }
    }

    @Test fun actualStepsAndContinuousValuesWinOverDecorativeStops() {
        var effect by mutableStateOf(scenes.first())
        var value by mutableFloatStateOf(2f)
        var steps by mutableIntStateOf(0)
        var finished = 0
        compose.setContent {
            CampusPreviewHarness(reduceMotion = false) {
                XiaxiaSampleTheme(mix(effect)) {
                    XiaxiaSlider(value, { value = it }, Modifier.testTag("business"),
                        valueRange = -2f..6f, steps = steps, onValueChangeFinished = { finished++ })
                }
            }
        }
        val slider = compose.onNodeWithTag("business")
        for (fx in scenes) {
            compose.runOnIdle { effect = fx; value = 2f; steps = 0; finished = 0 }
            compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)).assertCountEquals(1)
            slider.performSemanticsAction(SemanticsActions.SetProgress) { it(3.17f) }
            slider.assertRangeInfoEquals(ProgressBarRangeInfo(3.17f,-2f..6f))
            compose.runOnIdle { assertEquals(fx.id,1,finished); steps = 7; value = 2f }
            slider.performSemanticsAction(SemanticsActions.SetProgress) { it(4.13f) }
            slider.assertRangeInfoEquals(ProgressBarRangeInfo(4f,-2f..6f,7))
            compose.runOnIdle { assertEquals(fx.id,2,finished) }
        }
    }

    @Test fun lightSliderSheet() = sheet(false)
    @Test fun darkSliderSheet() = sheet(true)
    private fun sheet(dark: Boolean) {
        compose.setContent {
            CampusPreviewHarness(darkTheme = dark, reduceMotion = true) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    scenes.forEach { fx ->
                        Text(fx.title, style = MaterialTheme.typography.labelMedium)
                        XiaxiaSampleTheme(mix(fx)) {
                            XiaxiaSlider(if (dark) .75f else .25f, {}, Modifier.fillMaxWidth())
                        }
                    }
                }
            }
        }
        compose.onRoot().captureRoboImage()
    }
}
