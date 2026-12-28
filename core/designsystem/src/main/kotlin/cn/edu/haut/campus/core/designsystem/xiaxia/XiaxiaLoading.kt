package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import cn.edu.haut.campus.core.model.XiaxiaEffect
import kotlin.math.*

/** 第 30 期均为不定进度。相位只控制循环，不输出虚构的完成百分比。 */
internal fun DrawScope.drawLoadingScene(fx: XiaxiaEffect, t: Float, color: Color) {
    val r = size.minDimension*.45f
    if (r <= 0f) return
    val tone = fx.tint(color)
    val a = TAU*t
    fun at(x: Float,y: Float) = center+Offset(x*r,y*r)
    fun dot(x: Float,y: Float,radius: Float,c: Color = color) = drawCircle(c,r*radius,at(x,y))
    fun line(from: Offset,to: Offset,width: Float = .1f,c: Color = color) =
        drawLine(c,from,to,width*r,StrokeCap.Round)
    when (fx.id) {
        "30-loading-dots" -> {
            line(at(-.85f,.37f),at(.85f,.37f),.085f,color.copy(.31f))
            repeat(3) { i ->
                val jump = max(0f,sin(a-i*1.17f))
                val x = (i-1)*.69f
                dot(x,.12f-.73f*jump,.22f+.045f*jump,if (i==1) tone else color)
            }
        }
        "30-loading-ring" -> {
            drawCircle(color.copy(.19f),r*.86f,style = Stroke(.15f*r))
            repeat(26) { i ->
                val u = a-i*.157f
                line(center+radial(u,r*.86f),center+radial(u-.165f,r*.86f),.19f-.004f*i,
                    color.copy(1f-i*.036f))
            }
            drawCircle(tone,r*.155f,center+radial(a,r*.86f))
        }
        "30-loading-jelly" -> {
            val x = .74f*cos(a)
            val squash = .2f*abs(sin(a))
            line(at(-.45f,0f),at(x,0f),.25f+squash,tone.copy(.54f))
            drawOval(color,at(-.94f,-.53f-squash*.5f),Size((1.13f+squash)*r,(1.06f+squash)*r))
            dot(x,0f,.24f,tone)
            dot(-.51f,-.22f,.094f,Color.White.copy(.82f))
        }
        "30-loading-tape" -> {
            drawRoundRect(color,at(-1f,-.71f),Size(2*r,1.42f*r),CornerRadius(r*.2f),Stroke(r*.115f))
            for (s in intArrayOf(-1,1)) {
                val hub = at(s*.48f,-.12f)
                drawCircle(tone,r*(.31f+s*.072f*sin(a)),hub,style = Stroke(r*.11f))
                repeat(3) { drawCircle(color,r*.053f,hub+radial(a+it*TAU/3,r*.15f)) }
            }
            line(at(-.54f,.48f),at(.54f,.48f))
        }
        "30-loading-flip" -> {
            repeat(2) { i ->
                val x = if (i==0) -.48f else .48f
                val p = (t+i*.38f)%1f
                val top = abs(cos(p*TAU/2))*.59f+.08f
                drawRoundRect(color.copy(.26f),at(x-.42f,-.68f),Size(.84f*r,1.36f*r),CornerRadius(.11f*r))
                drawRoundRect(tone,at(x-.42f,-top),Size(.84f*r,2*top*r),CornerRadius(.09f*r))
                line(at(x-.4f,0f),at(x+.4f,0f),.074f,color)
                dot(x,.47f*top,.078f,Color.White)
            }
        }
        "30-loading-water" -> {
            val fill = .68f*cos(a)
            val drop = Path().apply {
                moveTo(center.x,center.y-r)
                cubicTo(center.x+.38f*r,center.y-.42f*r,center.x+.75f*r,center.y-.16f*r,center.x+.75f*r,center.y+.24f*r)
                cubicTo(center.x+.75f*r,center.y+1.2f*r,center.x-.75f*r,center.y+1.2f*r,center.x-.75f*r,center.y+.24f*r)
                cubicTo(center.x-.75f*r,center.y-.16f*r,center.x-.38f*r,center.y-.42f*r,center.x,center.y-r)
            }
            drawPath(drop,color,style = Stroke(.106f*r))
            clipPath(drop) {
                repeat(16) { i ->
                    val y = fill+.1f*sin(i*.4f+a*2)
                    drawRect(tone,at(-.8f+i*.1f,y),Size(.11f*r,(1f-y)*r))
                }
            }
        }
        "30-loading-blocks" -> {
            repeat(3) { i ->
                val p = (t+1f-i*.22f)%1f
                val height = max(0f,cos(p*TAU))*.79f
                val x = (i-1)*.68f
                val y = .31f-height
                val c = when (i) { 0 -> Color(0xFFFF664C); 1 -> Color(0xFF8C6DFF); else -> Color(0xFF25B589) }
                rotate(28f*height*(i-1),at(x,y)) {
                    drawRoundRect(c,at(x-.31f,y-.31f),Size(.62f*r,.62f*r),CornerRadius(r*.08f))
                    for (u in intArrayOf(-1,1)) for (v in intArrayOf(-1,1)) dot(x+u*.13f,y+v*.13f,.072f,Color.White)
                }
            }
        }
        "30-loading-radar" -> {
            drawCircle(color,r,style = Stroke(r*.09f))
            drawCircle(color.copy(.35f),r*.52f,style = Stroke(.065f*r))
            drawArc(tone.copy(.28f),360*t-65,65f,true,at(-1f,-1f),Size(2*r,2*r))
            line(center,center+radial(a,r))
            repeat(3) { i ->
                val angle = i*TAU/3+.48f
                val fade = 1f-((a+TAU-angle)%TAU)/TAU
                drawCircle(color.copy(fade),r*.12f,center+radial(angle,(.31f+.22f*i)*r))
            }
        }
        "30-loading-petals" -> {
            repeat(8) { i ->
                val u = i*TAU/8
                val bloom = .5f+.5f*cos(a-u)
                line(center+radial(u,.28f*r),center+radial(u,r*(.46f+.38f*bloom)),
                    .19f+.08f*bloom,color.copy(.28f+.72f*bloom))
            }
            drawCircle(tone,r*.15f)
        }
        "30-loading-rocket" -> {
            val y = -.17f+.24f*cos(a)
            for (s in intArrayOf(-1,1)) {
                line(at(s*.13f,y),at(s*.42f,y+.4f),.18f,tone)
                repeat(2) { i ->
                    val scroll = (t+i*.5f+s*.09f+1f)%1f
                    dot(s*(.68f+.13f*i),scroll*1.6f-.8f,.055f,color.copy(sin(scroll*TAU/2)))
                }
            }
            line(at(0f,y+.34f),at(0f,y+.72f+.13f*cos(4*a)),.16f,Color(0xFFFF873E))
            drawOval(color,at(-.28f,y-.58f),Size(r*.56f,r*1.12f))
            dot(0f,y-.13f,.136f,Color.White)
        }
    }
}
