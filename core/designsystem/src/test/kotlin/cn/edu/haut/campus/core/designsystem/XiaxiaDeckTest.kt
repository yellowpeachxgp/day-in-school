package cn.edu.haut.campus.core.designsystem

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.*
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaDeck
import cn.edu.haut.campus.core.designsystem.xiaxia.drawDeckScene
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
class XiaxiaDeckTest {
    @get:Rule val compose = createComposeRule()
    private val styles = XiaxiaCatalog.all.filter { it.issue == 23 }

    @Test fun eachCardRespondsToViewportAndSelectionWithoutUsingTheLabel() {
        val bitmap = Bitmap.createBitmap(128,116,Bitmap.Config.ARGB_8888)
        val scope = CanvasDrawScope()
        val canvas = Canvas(bitmap.asImageBitmap())
        val pixels = IntArray(128*116)
        try {
            val frames = styles.map { fx ->
                fun frame(offset: Float, phase: Float): Int {
                    bitmap.eraseColor(0)
                    scope.draw(Density(1f),LayoutDirection.Ltr,canvas,Size(128f,116f)) {
                        drawDeckScene(fx,offset,phase,true)
                    }
                    bitmap.getPixels(pixels,0,128,0,0,128,116)
                    assertTrue(fx.id,pixels.any { it != 0 })
                    return pixels.contentHashCode()
                }
                val center = frame(0f,1f)
                assertNotEquals(fx.id,center,frame(.74f,1f))
                assertNotEquals(fx.id,center,frame(0f,.5f))
                center
            }
            assertEquals(6,frames.distinct().size)
        } finally {
            bitmap.recycle()
        }
    }

    @Test fun verticalGesturesCannotRepeatSelectionOrCommitAfterCancelOrSecondFinger() {
        var id by mutableStateOf(styles.first().id)
        var selected by mutableStateOf<String?>(null)
        val cards = listOf("课表", "待办", "天气", "快递")
        val changes = mutableListOf<String?>()
        compose.setContent {
            HautCampusTheme(xiaxia = XiaxiaMix(overrides = mapOf(MotionSlot.CARD to id))) {
                Column(Modifier.width(300.dp)) {
                    XiaxiaDeck(cards,{ it },selected) { selected = it; changes.add(it) }
                }
            }
        }
        val card = compose.onNodeWithTag("xiaxia_deck_课表")
        for (style in styles) {
            compose.runOnIdle { id = style.id; changes.clear() }
            card.performTouchInput { down(percentOffset(.5f,.85f)); moveTo(center); cancel() }
            card.performTouchInput {
                down(percentOffset(.5f,.85f))
                moveTo(center)
                down(1,percentOffset(.65f,.7f))
                moveTo(0,percentOffset(.5f,.1f))
                up(1)
                up(0)
            }
            compose.runOnIdle { assertTrue("$id 多指或取消 $changes",changes.isEmpty()) }
            repeat(2) {
                card.performTouchInput { swipe(percentOffset(.5f,.85f),percentOffset(.5f,.08f),300) }
                card.assertIsSelected()
            }
            card.performTouchInput { swipe(percentOffset(.5f,.1f),percentOffset(.5f,.85f),300) }
            card.assertIsNotSelected()
            compose.runOnIdle { assertEquals(id,listOf("课表",null),changes) }
        }
    }
}
