package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlin.math.*

/** 第 25 期虹彩环。固定拓扑和缓冲区，逐帧投影、背面剔除、深度排序与双向照明。 */
internal class GlassRing(private val slices: Int = 24, private val sides: Int = 8) {
    private val count = slices * sides
    private val points = FloatArray(count * 6)
    private val screen = FloatArray(count * 5)
    private val order = IntArray(count)
    private val face = Path()

    init {
        require(count in 1..4095)
        repeat(count) { i ->
            val u = TAU * (i / sides) / slices
            val v = TAU * (i % sides) / sides
            val tube = .265f + sin(u*3)*.035f
            val radius = .69f + tube*cos(v)
            val k = i * 6
            points[k] = radius*cos(u)
            points[k+1] = tube*sin(v) + .09f*cos(u*3)
            points[k+2] = radius*sin(u)
            points[k+3] = cos(v)*cos(u)
            points[k+4] = sin(v)
            points[k+5] = cos(v)*sin(u)
        }
    }

    fun draw(scope: DrawScope, yaw: Float, pitch: Float, zoom: Float, base: Color, glint: Color) = with(scope) {
        val r = size.minDimension * .45f * zoom
        val cy = cos(yaw)
        val sy = sin(yaw)
        val cp = cos(pitch)
        val sp = sin(pitch)
        repeat(count) { i ->
            val k = i * 6
            val j = i * 5
            val z = points[k]*sy + points[k+2]*cy
            val depth = points[k+1]*sp + z*cp
            val scale = r / (1f + depth*.3f)
            screen[j] = center.x + (points[k]*cy - points[k+2]*sy)*scale
            screen[j+1] = center.y + (points[k+1]*cp - z*sp)*scale
            screen[j+2] = depth
            val nz = points[k+3]*sy + points[k+5]*cy
            val nx = points[k+3]*cy - points[k+5]*sy
            val ny = points[k+4]*cp - nz*sp
            val normal = points[k+4]*sp + nz*cp
            screen[j+3] = normal
            screen[j+4] = (-nx*.5f - ny*.6f - normal*.62f).coerceIn(0f,1f)
        }
        var visible = 0
        repeat(count) { i ->
            val next = (i+sides)%count
            val step = if (i%sides == sides-1) 1-sides else 1
            val a = i*5
            val b = next*5
            val c = (next+step)*5
            val d = (i+step)*5
            if (screen[a+3]+screen[b+3]+screen[c+3]+screen[d+3] < .3f) {
                val depth = screen[a+2]+screen[b+2]+screen[c+2]+screen[d+2]
                order[visible++] = ((depth*4096).toInt() shl 12) or i
            }
        }
        order.sort(0, visible)
        val shade = lerp(base, Color.Black, .42f)
        for (index in visible-1 downTo 0) {
            val i = order[index] and 4095
            val next = (i+sides)%count
            val step = if (i%sides == sides-1) 1-sides else 1
            val a = i*5
            val b = next*5
            val c = (next+step)*5
            val d = (i+step)*5
            val light = (screen[a+4]+screen[b+4]+screen[c+4]+screen[d+4])*.25f
            val sheen = (1f + screen[a+3]).coerceIn(0f,1f)
            val tone = lerp(shade, glint, (.12f + .68f*light + .38f*sheen).coerceAtMost(1f))
            val specular = light*light*light*light
            face.reset()
            face.moveTo(screen[a], screen[a+1])
            face.lineTo(screen[b], screen[b+1])
            face.lineTo(screen[c], screen[c+1])
            face.lineTo(screen[d], screen[d+1])
            face.close()
            drawPath(face, lerp(tone, Color.White, specular*specular*specular))
        }
    }
}

/** 大画布只用于试用，业务加载指示器使用低面数版本，不拦截手势。 */
@Composable
fun GlassRingSample() {
    val mesh = remember { GlassRing(48, 16) }
    var yaw by rememberSaveable { mutableFloatStateOf(.55f) }
    var pitch by rememberSaveable { mutableFloatStateOf(.45f) }
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    var material by rememberSaveable { mutableIntStateOf(0) }
    val palette = MaterialTheme.colorScheme
    val base = when (material) {
        0 -> Color(0xFF443BB6)
        1 -> Color(0xFF0D6D6B)
        else -> palette.primary
    }
    val sheen = when (material) {
        0 -> Color(0xFF89E9FF)
        1 -> Color(0xFFF6D591)
        else -> palette.onPrimary
    }
    val label = when (material) { 0 -> "冰蓝"; 1 -> "鎏金"; else -> "主题色" }
    Canvas(Modifier.fillMaxWidth().height(128.dp).testTag("xiaxia_ring")
        .semantics {
            contentDescription = "虹彩玻璃环"
            stateDescription = "$label · ${(zoom*100).roundToInt()}%"
            customActions = listOf(
                CustomAccessibilityAction("向右旋转") { yaw += TAU/8; true },
                CustomAccessibilityAction("向上旋转") { pitch -= TAU/8; true },
                CustomAccessibilityAction("放大") { zoom = min(1.6f, zoom+.2f); true },
                CustomAccessibilityAction("缩小") { zoom = max(.65f, zoom-.2f); true },
                CustomAccessibilityAction("还原视角") { yaw = .55f; pitch = .45f; zoom = 1f; true }
            )
        }
        .clickable(onClickLabel = "切换材质") { material = (material+1)%3 }
        .pointerInput(Unit) {
            detectTransformGestures { _, pan, factor, rotation ->
                yaw += pan.x * TAU / size.width.coerceAtLeast(1) + rotation * TAU / 360
                pitch += pan.y * TAU / size.height.coerceAtLeast(1)
                zoom = (zoom*factor).coerceIn(.65f,1.6f)
            }
        }) {
        clipRect { mesh.draw(this, yaw, pitch, zoom, base, sheen) }
    }
}
