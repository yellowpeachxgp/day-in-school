package cn.edu.haut.campus.core.designsystem

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import cn.edu.haut.campus.core.designsystem.theme.DefaultLightColorScheme
import cn.edu.haut.campus.core.designsystem.xiaxia.*
import cn.edu.haut.campus.core.model.XiaxiaCatalog
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.sin

/** 仅测开发机 JVM 的离屏画布，复用位图和网格。数据不包括页面布局、触摸和真机合成。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class XiaxiaDrawingCostTest {
    @Test fun reportNativeCanvasSamples() {
        val slides = XiaxiaCatalog.all.filter { it.issue == 33 && it.id != "33-slider-range" }
        val cards = XiaxiaCatalog.all.filter { it.issue == 23 }
        val preview = GlassRing(48,16)
        val icon = GlassRing()
        measure("九款滑杆轮换", 600,88) { i,t ->
            drawSliderScene(slides[i%slides.size], t, sin(t*TAU)*.13f, true, 0, DefaultLightColorScheme)
        }
        measure("六款卡面轮换",256,232) { i,t ->
            drawDeckScene(cards[i%cards.size], 2*t-1f,t,true)
        }
        measure("加载玻璃环",64,64) { _,t ->
            icon.draw(this,t*TAU,.55f,1f,Color.Blue,Color.Cyan)
        }
        measure("试用玻璃环",600,256) { _,t ->
            preview.draw(this,t*TAU,.55f,1f,Color.Blue,Color.Cyan)
        }
    }

    private fun measure(title: String, width: Int, height: Int, render: DrawScope.(Int,Float) -> Unit) {
        val bitmap = Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap.asImageBitmap())
        val scope = CanvasDrawScope()
        val density = Density(2f)
        val size = Size(width.toFloat(),height.toFloat())
        val samples = LongArray(180)
        try {
            repeat(36+samples.size) { i ->
                bitmap.eraseColor(0)
                val t = (i%60)/59f
                val start = System.nanoTime()
                scope.draw(density,LayoutDirection.Ltr,canvas,size) { render(i,t) }
                if (i >= 36) samples[i-36] = System.nanoTime() - start
            }
            samples.sort()
            assertTrue("$title 计时器没有前进", samples.last() > 0)
            println("夏夏离屏绘制 $title ${width}×$height 预热36 采样180 P50=${samples[89]/1000}微秒 P95=${samples[170]/1000}微秒")
        } finally {
            bitmap.recycle()
        }
    }
}
