package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import cn.edu.haut.campus.core.model.XiaxiaEffect
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** 装饰位于卡面和文字之间。滚动读视口偏移，选中只走一次短过渡，不为静止卡片挂循环帧钟。 */
internal fun DrawScope.drawDeckScene(fx: XiaxiaEffect, offset: Float, phase: Float, chosen: Boolean) {
    val unit = size.minDimension
    if (unit <= 0f) return
    val x = offset.coerceIn(-1f,1f)
    val focus = 1f - abs(x)
    val beat = if (phase < 1f) sin(phase*TAU/2) else 0f
    val ink = if (chosen) Color.White else Color(0xFF142438)
    val accent = ink.copy(.11f + .13f*focus)
    val stroke = unit*.014f
    val w = size.width
    val h = size.height
    fun at(u: Float,v: Float) = Offset(u*w,v*h)
    fun line(a: Offset,b: Offset,c: Color = accent) = drawLine(c,a,b,stroke,StrokeCap.Round)
    when (fx.id) {
        "23-card-arc" -> {
            val angle = -TAU*.25f - x*.69f + beat*.2f
            val axis = at(.5f,1.08f)
            val radius = unit*.59f
            drawArc(accent,212f,116f,false,axis-Offset(radius,radius),Size(radius*2,radius*2),
                style = Stroke(stroke))
            repeat(7) { i ->
                val a = TAU*(.61f+i*.046f)
                line(axis+radial(a,radius*.88f),axis+radial(a,radius*.93f))
            }
            drawCircle(ink.copy(.74f),unit*.043f,axis+radial(angle,radius))
        }
        "23-card-ring" -> {
            val angle = x*TAU*.38f + beat*.64f
            val rx = unit*.37f
            val ry = unit*(.09f+.08f*focus)
            drawOval(accent,center-Offset(rx,ry),Size(2*rx,2*ry),style = Stroke(stroke))
            repeat(7) { i ->
                val a = angle + i*TAU/7
                val depth = (1f+sin(a))*.5f
                drawCircle(ink.copy(.11f+.39f*depth), unit*(.012f+.028f*depth),
                    center+Offset(cos(a)*rx,sin(a)*ry))
            }
        }
        "23-card-spotlight" -> {
            val spot = at(.5f-.3f*x,.46f-.08f*beat)
            val color = if (chosen) Color(0xFF77FFBC) else Color.White
            val r = unit*(.29f+.36f*focus+.08f*beat)
            drawCircle(Brush.radialGradient(listOf(color.copy(if (chosen) .2f else .73f), Color.Transparent),spot,r),r,spot)
            drawCircle(accent,unit*(.19f+.09f*focus),spot,style = Stroke(stroke*.62f))
        }
        "23-card-swap" -> {
            repeat(3) { i ->
                val shift = if (i == 2) beat else 0f
                val top = at(.42f-.05f*i-.23f*shift+x*.14f,.25f+.06f*i+.12f*shift)
                val card = Size(.43f*w,.32f*h)
                drawRoundRect(ink.copy(.045f),top,card,CornerRadius(unit*.05f))
                drawRoundRect(accent,top,card,CornerRadius(unit*.05f),Stroke(stroke))
            }
        }
        "23-card-pricing" -> {
            val centerX = w*(.5f-.42f*x+.16f*beat)
            val a = Offset(centerX-.3f*w,h*.33f)
            val b = Offset(centerX+.3f*w,h*.67f)
            val glint = Color.White.copy(if (chosen) .13f else .55f)
            drawRect(Brush.linearGradient(listOf(Color.Transparent,glint,Color.Transparent),a,b))
            line(at(.08f,.08f),at(.92f,.08f),glint)
            line(at(.08f,.08f),at(.08f,.92f),glint)
        }
        "23-card-tech" -> {
            val laser = if (chosen) Color(0xFFFFB06E) else Color(0xFFC74B12)
            for (u in 0..1) for (v in 0..1) {
                val corner = at(.08f+u*.84f,.08f+v*.84f)
                val length = unit*(.05f+.06f*focus)
                line(corner,corner+Offset((1-2*u)*length,0f),laser)
                line(corner,corner+Offset(0f,(1-2*v)*length),laser)
            }
            val y = .38f+.15f*x+.31f*beat
            line(at(.14f,y),at(.86f,y),laser.copy(.5f))
            drawCircle(laser,unit*.026f,at(.5f-.27f*x,y))
        }
    }
}
