package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.model.XiaxiaEffect
import kotlin.math.*

/** 第 33 期的单值轨道。使用 Material 实测滑程，余振只改变图形，指针横坐标始终对应实际值。 */
internal fun DrawScope.drawSliderScene(
    fx: XiaxiaEffect, p: Float, lag: Float, engaged: Boolean, steps: Int, colors: ColorScheme
) {
    val w = size.width
    val y = center.y
    val r = min(14.dp.toPx(), y * .64f)
    if (w <= 0f || r <= 0f) return
    val x = w * p
    val ink = colors.onSurface
    val paper = colors.surface
    val primary = colors.primary
    val tone = fx.tint(primary)
    val faint = lerp(paper, ink, .24f)
    val kick = (lag * 4f).coerceIn(-1f, 1f)
    val energy = abs(kick)
    val tilt = if (fx.id == "33-slider-gravity") -kick * r * .48f else 0f
    val lift = when (fx.id) {
        "33-slider-gravity" -> (2f * p - 1f) * tilt
        "33-slider-elastic" -> r * kick * .43f
        "33-slider-temperature" -> -r * (.12f + .34f * energy)
        else -> 0f
    }
    val at = Offset(x, y + lift)
    fun point(dx: Float, dy: Float) = at + Offset(dx * r, dy * r)
    fun line(a: Offset, b: Offset, color: Color, weight: Float) =
        drawLine(color, a, b, r * weight, StrokeCap.Round)
    fun rail(weight: Float = .3f) {
        line(Offset(0f,y), Offset(w,y), faint, weight)
        line(Offset(0f,y), at, primary, weight)
    }
    fun blend(a: Color, b: Color, c: Color): Color =
        if (p <= .5f) lerp(a,b,p*2) else lerp(b,c,p*2-1)
    val warm = Color(0xFFFD7747)
    val blue = Color(0xFF368AD8)
    val sunshine = Color(0xFFFFBD36)
    val face = when (fx.id) {
        "33-slider-mood" -> blend(Color(0xFFF26969), sunshine, Color(0xFF28C993))
        "33-slider-temperature" -> blend(blue, Color(0xFF935BDE), warm)
        else -> primary
    }
    val divisions = if (steps in 1..31) steps + 1 else 4
    val selected = (p * divisions).roundToInt()
    val ruler = (w / (r * .56f)).roundToInt().coerceIn(4, 48)
    when (fx.id) {
        "33-slider-wave" -> {
            val count = (w / (r * .43f)).roundToInt().coerceIn(6, 52)
            repeat(count) { i ->
                val u = (i + .5f) / count
                val amp = .22f + .8f * abs(sin(i * 1.23f + p * TAU)) + energy * .31f
                val h = r * if (u < p) amp else .24f
                val col = if (u < p) lerp(blue, Color(0xFFAE52CB), u) else faint
                drawLine(col, Offset(w*u,y-h), Offset(w*u,y+h), min(w/count*.6f,r*.28f), StrokeCap.Round)
            }
        }
        "33-slider-elastic" -> {
            for (i in 0..1) {
                val end = Offset(i*w,y)
                val color = if (i == 0) primary else faint
                val band = Path().apply {
                    moveTo(end.x,y)
                    quadraticTo((end.x+x)*.5f, y - r*kick, x, at.y)
                }
                drawPath(band, color, style = Stroke(r*(.37f-.16f*energy), cap = StrokeCap.Round))
                drawCircle(ink, r*.22f, end)
            }
        }
        "33-slider-lens" -> {
            rail(.16f)
            for (i in 0..ruler) {
                val tick = w*i/ruler
                val h = r * if (i % 5 == 0) .76f else .36f
                line(Offset(tick,y-h), Offset(tick,y+h), if (tick <= x) primary else ink.copy(.5f), .085f)
            }
        }
        "33-slider-mood" -> {
            rail()
            drawLine(face, Offset(0f,y), at, r*.48f, StrokeCap.Round)
        }
        "33-slider-snap" -> {
            rail(.24f)
            for (i in 0..divisions) {
                val stop = Offset(w*i/divisions,y)
                val color = if (i <= selected) tone else ink
                drawCircle(color, r*.31f, stop)
                drawCircle(paper, r*.15f, stop)
                if (i == selected) {
                    drawCircle(tone.copy(.45f), r*(1.12f+energy*.36f), stop, style = Stroke(r*.087f))
                }
            }
        }
        "33-slider-temperature" -> {
            drawLine(Brush.horizontalGradient(listOf(blue, Color(0xFF935BDE), warm)),
                Offset(0f,y), Offset(w,y), r*.42f, StrokeCap.Round)
            line(at, Offset(x,y), face, .69f)
            drawCircle(face, r*.18f*energy, point(-kick*1.25f,-.55f))
        }
        "33-slider-daylight" -> {
            val day = ((p-.23f)/.54f).coerceIn(0f,1f)
            val sky = lerp(Color(0xFF152449), Color(0xFF77BDF1), day)
            line(Offset(0f,y),Offset(w,y),sky,1.57f)
            repeat(13) { i ->
                drawCircle(Color.White.copy(1f-day),r*(.05f+i%3*.018f),Offset(w*i/12,y+r*.49f*sin(i*2.1f)))
            }
            repeat(3) { i ->
                val cloud = Offset((i+.5f)*w/3,y+r*.21f*cos(i*3f))
                line(cloud-Offset(.48f*r,0f),cloud+Offset(.48f*r,0f),Color.White.copy(.83f*day),.27f)
                drawCircle(Color.White.copy(.8f*day),r*.24f,cloud-Offset(0f,.1f*r))
            }
        }
        "33-slider-blocks" -> {
            val dx = w / 8
            repeat(8) { i ->
                val left = i*dx
                val bounce = max(0f,1f-abs(i+.5f-p*8)) * energy
                val corner = Offset(left, y-r*(.61f+.58f*bounce))
                val block = Size(dx*.92f,r*1.22f)
                drawRect(ink,corner+Offset(.08f*dx,.18f*r),block)
                drawRect(faint,corner,block)
                clipRect(right = x) { drawRect(tone,corner,block) }
            }
        }
        "33-slider-gravity" -> {
            val pivot = Offset(center.x,y)
            for (side in -1..1 step 2) line(pivot, pivot+Offset(side*.46f*r,1.11f*r),ink,.19f)
            line(pivot+Offset(-.53f*r,1.11f*r),pivot+Offset(.53f*r,1.11f*r),ink,.16f)
            val left = Offset(0f,y-tilt)
            line(left,Offset(w,y+tilt),faint,.56f)
            line(left,at,if (p >= 1f) Color(0xFF10B981) else primary,.36f)
        }
    }
    if (steps in 1..63 && fx.id != "33-slider-snap") {
        for (i in 0..steps+1) {
            val u = i.toFloat()/(steps+1)
            drawCircle(ink, .09f*r, Offset(w*u,y+(2*u-1)*tilt))
        }
    }
    if (engaged) drawCircle(primary, min(y-abs(lift)-r*.08f, r*1.32f), at, style = Stroke(r*.11f))
    when (fx.id) {
        "33-slider-lens" -> {
            drawCircle(paper,r,at)
            // 在透镜内按原轨道的相位重新采样，同一根刻线进镜后放大两倍。
            for (i in 0..ruler) {
                val distance = (w*i/ruler-x)*2
                if (abs(distance) >= r) continue
                val h = min(if (i%5 == 0) .9f*r else .59f*r, sqrt(r*r-distance*distance))
                line(Offset(x+distance,y-h),Offset(x+distance,y+h),primary,.14f)
            }
            drawCircle(tone.copy(.19f),r,at)
            drawCircle(primary,r,at,style = Stroke(.1f*r))
            line(point(-.35f,-.64f),point(.12f,-.72f),Color.White,.14f)
            drawCircle(ink,.14f*r,at)
        }
        "33-slider-blocks" -> {
            val box = Size(1.39f*r,1.95f*r)
            drawRoundRect(ink,point(-.64f,-.84f),box,CornerRadius(.17f*r))
            drawRoundRect(sunshine,point(-.76f,-1f),box,CornerRadius(.17f*r))
            for (i in -1..1) line(point(-.38f,i*.26f),point(.25f,i*.26f),Color.Black,.12f)
        }
        "33-slider-gravity" -> {
            drawCircle(Brush.radialGradient(listOf(Color(0xFF61738A),Color(0xFF101624)),point(-.35f,-.44f),r),r,at)
            drawCircle(ink,r,at,style = Stroke(.08f*r))
            drawCircle(Color.White,r*.17f,at+radial((p+lag)*TAU*2,.58f*r))
        }
        "33-slider-daylight" -> {
            val day = ((p-.23f)/.54f).coerceIn(0f,1f)
            drawCircle(lerp(Color.White,sunshine,day),.9f*r,at)
            drawCircle(Color(0xFF152449),.74f*r*(1f-day),point(.27f,-.25f))
            repeat(8) { i ->
                val angle = i*TAU/8+(p+lag)*TAU
                line(at+radial(angle,.99f*r),at+radial(angle,1.23f*r),sunshine.copy(day),.11f)
            }
        }
        "33-slider-temperature" -> {
            drawCircle(face,.93f*r,at)
            drawCircle(ink.copy(.55f),.93f*r,at,style = Stroke(.07f*r))
            drawCircle(Color.White,.21f*r,point(-.31f,-.31f))
            drawCircle(Color.White,.095f*r,point(.04f,-.54f))
        }
        "33-slider-elastic" -> {
            drawOval(primary,point(-1f+.21f*energy,-.9f-.11f*energy),
                Size(r*(2f-.42f*energy),r*(1.8f+.22f*energy)))
            drawCircle(colors.onPrimary,.28f*r,at)
        }
        "33-slider-snap" -> {
            drawCircle(primary,.91f*r,at)
            drawCircle(colors.onPrimary,.42f*r,at,style = Stroke(r*.11f))
            drawCircle(colors.onPrimary,.16f*r,at)
        }
        else -> {
            drawCircle(face,r,at)
            drawCircle(ink.copy(.62f),r,at,style = Stroke(.07f*r))
            translate(0f,lift) {
                translate(x-center.x,0f) {
                    drawSliderFace(fx,p,lag,if (fx.id == "33-slider-mood") Color.Black else colors.onPrimary,r)
                }
            }
        }
    }
}
