package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.model.MotionSlot
import cn.edu.haut.campus.core.model.XiaxiaEffect
import kotlin.math.*

/** 专注计时器是剩余时间的唯一来源。绘制只订阅秒数，暂停、重读和后台返回不累计误差。 */
@Composable
fun XiaxiaCountdown(
    seconds: Long, modifier: Modifier = Modifier,
    style: TextStyle = MaterialTheme.typography.headlineMedium,
    color: Color = MaterialTheme.colorScheme.primary
) {
    val remaining = seconds.coerceAtLeast(0)
    val label = "%02d:%02d".format(remaining / 60, remaining % 60)
    val fx = LocalXiaxia.current.effect(MotionSlot.CLOCK)
    if (fx == null || fx.issue != 31) {
        Text(label, modifier.xiaxiaChange(MotionSlot.CLOCK, remaining), color, style = style)
        return
    }
    val phase = changePhase(fx, remaining)
    val scheme = MaterialTheme.colorScheme
    Column(modifier.testTag("xiaxia_clock"), horizontalAlignment = Alignment.CenterHorizontally) {
        if (fx.number !in listOf(2, 5, 6)) {
            Canvas(Modifier.fillMaxWidth().height(76.dp)) {
                drawClockFace(fx, remaining, phase(), color, scheme.onSurface, scheme.surface)
            }
        }
        val readout = Modifier.graphicsLayer {
            if (fx.id == "31-clock-flip") {
                val t = phase()
                cameraDistance = density * 24
                rotationX = if (t == 1f) 0f else 76f * sin(TAU*t*.5f)
            }
        }.drawWithContent {
            val t = phase()
            val glow = if (t == 1f) 0f else sin(TAU*t*.5f)
            when (fx.id) {
                "31-clock-matrix" -> drawMatrix(label, t, color)
                "31-clock-flip", "31-clock-nixie" -> {
                    val tube = fx.id == "31-clock-nixie"
                    val w = size.width / label.length
                    val stroke = w * .04f
                    for (i in label.indices) {
                        if (label[i] == ':') continue
                        val x = w*(i+.5f)
                        val accent = fx.tint(color)
                        val corner = CornerRadius(if (tube) w*.5f else w*.12f)
                        val pos = Offset(x-w*.47f,size.height*.04f)
                        val box = Size(w*.94f,size.height*.92f)
                        drawRoundRect(accent.copy(.1f), pos, box, corner)
                        if (tube) {
                            drawRoundRect(accent.copy(.56f), pos, box, corner, Stroke(stroke))
                            drawCircle(accent.copy(.12f+.18f*glow), w*.46f, Offset(x,center.y))
                            drawLine(color, Offset(x-w*.18f,box.height), Offset(x+w*.18f,box.height), stroke*2)
                        }
                    }
                    drawContent()
                    if (!tube) drawLine(scheme.surface.copy(.6f), Offset(0f,center.y), Offset(size.width,center.y), stroke)
                }
                else -> drawContent()
            }
        }
        Text(label, readout, color, style = style.copy(fontFamily = FontFamily.Monospace))
    }
}

internal fun DrawScope.drawClockFace(
    fx: XiaxiaEffect, seconds: Long, t: Float, ink: Color, dark: Color, paper: Color
) {
    val r = size.minDimension * .43f
    if (r <= 0f) return
    val p = (seconds % 60) / 60f
    val beat = if (t == 1f) 0f else sin(t*TAU/2)
    val tick = (p + (1-t)/60f)*TAU - TAU/4
    val tone = fx.tint(ink)
    fun at(x: Float, y: Float) = center + Offset(x*r,y*r)
    fun line(a: Offset, b: Offset, width: Float = .065f, color: Color = ink) =
        drawLine(color, a, b, width*r, StrokeCap.Round)
    fun ring(radius: Float, opacity: Float = .4f) =
        drawCircle(ink.copy(opacity), r*radius, style = Stroke(r*.055f))
    fun hand(turn: Float, reach: Float, width: Float) =
        line(center, center + radial(turn*TAU-TAU/4, reach*r), width, dark)
    when (fx.id) {
        "31-clock-sunrise" -> {
            val angle = (1f-p)*TAU/2
            val horizon = at(0f,.53f)
            val sun = horizon + Offset(1.36f*r*cos(angle), -r*(sin(angle)+.16f*beat))
            val span = min(size.width*.48f,r*2.1f)
            clipRect(bottom = horizon.y) {
                drawCircle(tone.copy(.18f), .64f*r, sun)
                drawCircle(tone, .37f*r, sun)
                repeat(12) { i ->
                    val a = i*TAU/12 + tick
                    line(sun + radial(a,.49f*r), sun + radial(a,.62f*r),.043f)
                }
            }
            line(horizon-Offset(span,0f), horizon+Offset(span,0f))
            repeat(3) { i ->
                val start = at(0f,.65f+.14f*i)
                val v = Offset(r*(.74f-.2f*i),0f)
                line(start-v,start+v,.045f,tone)
            }
        }
        "31-clock-orbit" -> {
            drawCircle(ink, r*(.21f+.04f*beat))
            repeat(3) { i ->
                val radius = .46f+.26f*i
                val turn = tick*(i+1) + i*2.1f
                ring(radius,.24f)
                repeat(9) { j ->
                    drawCircle(tone.copy(1f-j*.11f), (.105f-j*.008f)*r,
                        center+radial(turn+.066f*j, radius*r))
                }
            }
        }
        "31-clock-hourglass" -> rotate(180f * beat) {
            for (sign in listOf(-1,1)) {
                line(at(-.64f,sign*.92f), at(.64f,sign*.92f), .13f)
                line(at(-.57f,sign*.8f),center,.05f,dark)
                line(center,at(.57f,sign*.8f),.05f,dark)
                val amount = if (sign < 0) p else 1f-p
                repeat(12) { i ->
                    val h = (i+1)/12f
                    if (h >= 1f-amount) line(at(-.44f*h,sign*.75f*h),at(.44f*h,sign*.75f*h),.06f,tone)
                }
            }
            repeat(3) { i -> drawCircle(tone,.044f*r,at(0f,((t+i/3f)%1f)*.7f)) }
        }
        "31-clock-cuckoo" -> {
            drawRoundRect(ink.copy(.12f), at(-.73f,-.32f), Size(1.46f*r,1.1f*r), CornerRadius(.12f*r))
            line(at(-.93f,-.26f), at(0f,-.97f), .12f)
            line(at(0f,-.97f), at(.93f,-.26f), .12f)
            drawCircle(dark,r*.31f,at(0f,-.12f))
            val bird = at(.59f*beat,-.12f-.16f*beat)
            drawCircle(tone,.24f*r,bird)
            drawCircle(paper,.06f*r,bird+Offset(r*.08f,-r*.06f))
            line(bird+Offset(.22f*r,0f),bird+Offset(.34f*r,0f),.08f)
            val end = at(cos(tick*30)*.35f,.89f)
            line(at(0f,.21f),end)
            drawCircle(ink,.14f*r,end)
        }
        else -> {
            val watch = fx.id == "31-clock-watch"
            val alarm = fx.id == "31-clock-alarm"
            rotate(if (alarm) beat*12f*sin(TAU*t*3) else 0f) {
                if (watch) {
                    drawRoundRect(tone.copy(.5f),at(-.5f,-1.12f), Size(r,2.24f*r), CornerRadius(.08f*r))
                    drawCircle(paper,.94f*r)
                    drawCircle(ink,.1f*r,at(1f,0f))
                }
                if (alarm) for (sign in listOf(-1,1)) {
                    drawCircle(if (sign < 0) ink else tone, .29f*r, at(.71f*sign,-.76f))
                    line(at(.42f*sign,.6f),at(.68f*sign,.96f),.12f)
                }
                drawCircle(if (alarm) lerp(paper,tone,.18f) else paper,.86f*r)
                ring(.9f,1f)
                val n = if (watch) 60 else 12
                repeat(n) { i ->
                    val a = i*TAU/n
                    line(center+radial(a,r*(if (watch && i%5!=0) .77f else .7f)),
                        center+radial(a,r*.82f), if (watch) .028f else .06f)
                }
                hand((seconds%43200)/43200f,.38f,.105f)
                hand((seconds%3600)/3600f,.58f,.074f)
                val tip = center + radial(tick + if (alarm || watch) 0f else .13f*beat*sin(t*TAU),r*.69f)
                line(center,tip,.045f,tone)
                drawCircle(tone,.08f*r,tip)
                drawCircle(ink,.11f*r)
            }
        }
    }
}
