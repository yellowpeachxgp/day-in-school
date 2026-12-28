package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.model.XiaxiaEffect
import kotlin.math.*

/** 第 29 期按压与释放。只在绘制期间变换内容，外层布局、点击范围与无障碍节点固定。 */
internal fun ContentDrawScope.drawButtonResponse(
    fx: XiaxiaEffect, t: Float, down: Offset, streak: Int, colors: ColorScheme
) {
    if (t <= 0f || t >= 1f || size.minDimension <= 0f) {
        drawContent()
        return
    }
    val hit = sin(t*TAU/2)
    val spring = sin(TAU*t)*hit
    val delta = (down.x/size.width-.5f).coerceIn(-.5f,.5f)
    val travel = min(size.width*.22f,22.dp.toPx())
    val x = when (fx.id) {
        "29-button-dodge" -> (if (delta>=0f) -1 else 1)*travel*.56f*hit
        "29-button-magnet" -> delta*travel*1.6f*spring
        else -> 0f
    }
    val y = when (fx.id) {
        "29-button-slam" -> size.height*.14f*spring
        "29-button-plane", "29-button-balloon" -> -size.height*.08f*hit
        else -> 0f
    }
    val sx = when (fx.id) {
        "29-button-blackhole" -> 1f-.16f*hit
        "29-button-mercury" -> 1f+.09f*spring
        "29-button-glass" -> 1f+.03f*hit
        else -> 1f-.03f*hit
    }
    val sy = when (fx.id) {
        "29-button-daynight" -> 1f-.21f*hit
        "29-button-slam", "29-button-mercury" -> 1f-.15f*spring
        else -> sx
    }
    translate(x,y) {
        scale(sx,sy) { this@drawButtonResponse.drawContent() }
    }
    clipRect { drawButtonScene(fx,t,down,streak,colors) }
}

internal fun DrawScope.drawButtonScene(fx: XiaxiaEffect, t: Float, down: Offset, streak: Int, colors: ColorScheme) {
    val r = min(12.dp.toPx(),size.minDimension*.23f)
    if (r <= 0f || t <= 0f || t >= 1f) return
    val hit = sin(t*TAU/2)
    val launch = ((t-.28f)/.72f).coerceIn(0f,1f)
    val fade = min(1f,hit*2)
    val w = size.width
    val h = size.height
    val accent = fx.tint(colors.primary).copy(fade)
    val ink = colors.onSurface.copy(fade)
    val paper = Color.White.copy(fade)
    val warm = Color(0xFFFFBD45).copy(fade)
    val x = down.x.coerceIn(r,w-r)
    val side = if (x<center.x) -1 else 1
    val edge = if (side<0) r*1.38f else w-r*1.38f
    val at = Offset(edge,h*.5f)
    fun line(a: Offset,b: Offset,c: Color,width: Float = .12f) = drawLine(c,a,b,r*width,StrokeCap.Round)
    fun pos(dx: Float,dy: Float) = at+Offset(dx*r,dy*r)
    when (fx.id) {
        "29-button-plane" -> {
            val u = 1f-(1f-launch).pow(2)
            val tip = Offset(x+(w-x)*u-r*.22f*hit, h*.69f-(h*.77f)*u)
            repeat(3) { i ->
                val p = tip+Offset(-r,r*(.1f+i*.24f))
                line(p-Offset((.4f+launch*2)*r,0f),p,paper,.08f)
            }
            drawMark(fx,tip,r,t,warm)
            line(tip-Offset(.52f*r,-.25f*r),tip+Offset(.76f*r,-.36f*r),ink,.09f)
        }
        "29-button-dodge" -> {
            val cat = pos(-side*.38f*hit,.23f*cos(t*TAU))
            for (s in intArrayOf(-1,1)) {
                line(cat+Offset(.47f*s*r,0f),cat+Offset(.63f*s*r,-.7f*r),warm,.4f)
            }
            drawOval(warm,cat-Offset(.87f*r,.58f*r),Size(1.74f*r,1.31f*r))
            for (s in intArrayOf(-1,1)) drawCircle(Color.Black.copy(fade),.1f*r,
                cat+Offset((s*.36f+side*.12f)*r,0f))
            drawMark(fx,pos(-side*.19f,1.05f-.3f*hit),r*.45f,t,paper)
        }
        "29-button-glass" -> {
            val lens = Offset(x,(down.y.coerceIn(r,h-r)))
            val radius = r*(.68f+hit*.72f)
            drawCircle(Brush.radialGradient(listOf(Color.Transparent,paper.copy(.44f*fade)),lens,radius),radius,lens)
            drawCircle(accent,radius,lens,style = Stroke(.072f*r))
            drawArc(paper,180f+180*t,116f,false,lens-Offset(radius,radius),Size(2*radius,2*radius),style = Stroke(.13f*r))
            drawCircle(accent,.15f*r,lens+radial(t*TAU,.79f*radius))
        }
        "29-button-shred" -> {
            val shift = launch*r*1.43f
            val top = pos(-.68f,-1.24f)+Offset(0f,shift)
            clipRect(bottom = center.y) {
                drawRect(paper,top,Size(1.36f*r,1.49f*r))
                repeat(3) { i ->
                    val start = top+Offset(.23f*r,(.31f+.3f*i)*r)
                    line(start,start+Offset(.82f*r,0f),Color.Black.copy(fade),.075f)
                }
            }
            line(pos(-.91f,0f),pos(.91f,0f),warm,.24f)
            repeat(5) { i ->
                val dx = (i-2)*.29f
                line(pos(dx,.15f),pos(dx*(1f+launch*.43f),.15f+launch*(1.15f+.32f*cos(i*3f))),paper,.16f)
            }
        }
        "29-button-mercury" -> {
            val axis = Offset(x,center.y)
            repeat(5) { i ->
                val center = axis+radial(TAU*i/5+t*.74f,r*hit*1.38f)
                line(axis,center,accent,.29f*(1f-.74f*hit))
                drawCircle(paper,r*(.21f+.19f*hit),center)
                drawCircle(accent.copy(.9f*fade),r*.15f,center+Offset(0f,r*.1f))
            }
            drawCircle(paper,r*(.89f-.46f*hit),axis)
        }
        "29-button-balloon" -> {
            val n = streak.coerceIn(1,4)
            repeat(n) { i ->
                val start = Offset((x+(i-(n-1)*.5f)*r*1.21f).coerceIn(.6f*r,w-.6f*r),h*.78f)
                val balloon = start+Offset(.35f*r*sin(t*TAU+i),-(.17f+launch*.81f)*h+i*.14f*r)
                line(balloon,start,paper,.053f)
                drawOval(when (i%3) { 0 -> warm; 1 -> Color(0xFFEE5467).copy(fade); else -> accent },
                    balloon-Offset(.53f*r,.7f*r),Size(1.06f*r,1.4f*r))
                drawCircle(Color.White.copy(.74f*fade),.13f*r,balloon-Offset(.16f*r,.25f*r))
            }
        }
        "29-button-daynight" -> {
            val sun = pos(0f,-.38f*hit)
            repeat(8) { i ->
                val a = i*TAU/8+t
                line(sun+radial(a,.78f*r),sun+radial(a,1.02f*r),warm.copy(fade*(1f-launch)))
            }
            drawCircle(warm,.64f*r,sun)
            drawCircle(colors.primaryContainer.copy(fade),.53f*r*launch,sun+Offset(.24f*r,-.19f*r))
            repeat(3) { i -> drawCircle(paper,r*.1f*launch,pos((i-1)*.63f,.91f+.12f*sin(t*TAU+i))) }
        }
        "29-button-slam" -> {
            val y = h-r*.44f
            repeat(9) { i ->
                val dir = i*TAU/16
                val end = Offset(x,y)-radial(dir,r*launch*1.8f)
                drawRect(if (i%2==0) warm else paper,end,Size(.2f*r,.2f*r))
            }
            val span = min(w*.44f,r*(1f+hit*3))
            line(Offset(x-span,y),Offset(x+span,y),warm,.11f)
        }
        "29-button-magnet" -> {
            val magnet = pos(0f,.28f*cos(t*TAU))
            drawArc(warm,0f,180f,false,magnet-Offset(.64f*r,.64f*r),Size(1.28f*r,1.28f*r),style = Stroke(.38f*r))
            for (s in intArrayOf(-1,1)) {
                val tip = magnet+Offset(.64f*r*s,-.62f*r)
                line(tip,tip+Offset(0f,.65f*r),warm,.36f)
                drawCircle(paper,.19f*r,tip)
                drawCircle(paper,.14f*r,tip-Offset(0f,(.23f+(1f-hit)*.92f)*r))
            }
        }
        "29-button-blackhole" -> {
            drawCircle(ink,.59f*r*hit,at)
            repeat(24) { i ->
                val u = (i/24f+t)%1f
                val dot = at+radial(u*TAU*2+t*TAU,r*(.36f+1.31f*u))
                drawCircle(if (i%2==0) warm else paper,.095f*r,dot)
            }
        }
    }
}
