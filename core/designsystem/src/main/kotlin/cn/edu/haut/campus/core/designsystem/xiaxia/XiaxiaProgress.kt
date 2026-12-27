package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.LayoutDirection
import cn.edu.haut.campus.core.model.XiaxiaEffect
import kotlin.math.*

/** 第 27 期。填充端点和读屏同步，只有边缘、齿轮和高光播放过渡，回退不会停在旧的 100%。 */
internal fun DrawScope.drawProgressScene(fx: XiaxiaEffect, fraction: Float, phase: Float, colors: ColorScheme) {
    val w = size.width
    val h = size.height
    if (w <= 0f || h <= 0f) return
    val p = fraction.coerceIn(0f,1f)
    val x = p*w
    val wave = if (phase < 1f) sin(phase*TAU/2) else 0f
    val accent = colors.primary
    val tone = fx.tint(accent)
    val paper = colors.surface
    val ink = colors.onSurface
    val light = colors.onPrimary
    val n = (w/h).roundToInt().coerceIn(6,40)
    val unit = w/n
    fun at(u: Float, v: Float) = Offset(u,h*v)
    fun bar(left: Float, right: Float, top: Float, bottom: Float, c: Color) =
        drawRect(c,at(left,top),Size(right-left,(bottom-top)*h))
    fun segment(a: Offset,b: Offset,c: Color,stroke: Float) =
        drawLine(c,a,b,h*stroke,StrokeCap.Round)
    scale(if (layoutDirection == LayoutDirection.Rtl) -1f else 1f,1f) {
        val rounded = fx.number == 1 || fx.number == 9
        val radius = CornerRadius(h*if (rounded) .5f else .14f)
        drawRoundRect(lerp(paper,ink,.16f),cornerRadius = radius)
        if (p <= 0f) return@scale
        clipRect(right = x) {
            drawRoundRect(accent,cornerRadius = radius)
            when (fx.id) {
                "27-progress-liquid" -> {
                    val water = lerp(Color(0xFF008F99),accent,.38f)
                    drawRoundRect(Brush.verticalGradient(listOf(water,Color(0xFF34D6D6),water)),cornerRadius = radius)
                    val edge = x-h*(.16f+.09f*wave)
                    drawOval(Color.White.copy(.55f),at(edge-h*.14f,.05f),Size(.28f*h,h*.9f))
                    repeat(n) { i ->
                        val y = .53f+.22f*sin(2.3f*i+TAU*phase)
                        drawCircle(Color.White.copy(.72f),h*(.04f+.03f*(i%3)),at(unit*(i+.5f),y))
                    }
                    segment(at(.48f*h,.18f),at(max(.48f*h,x-h*.4f),.18f),Color.White.copy(.7f),.09f)
                }
                "27-progress-fuse", "27-progress-laser" -> {
                    val laser = fx.number == 6
                    val heat = if (laser) Color(0xFF5EECFF) else Color(0xFFFFA22C)
                    drawRoundRect(Color(0xFF322E36),cornerRadius = radius)
                    if (laser) {
                        bar(0f,x,.28f,.72f,heat.copy(.38f))
                        bar(0f,x,.45f,.55f,heat)
                        segment(at(x-h*.67f,.03f),at(x-h*.28f,.51f),Color.White,.16f)
                    } else {
                        bar(0f,x,.3f,.7f,Color(0xFFAC7248))
                        repeat(n*2) { i ->
                            val pos = unit*i*.5f
                            segment(at(pos,.33f),at(pos+h*.24f,.67f),heat,.1f)
                        }
                    }
                    val core = at(x-h*.29f,.5f)
                    repeat(12) { i ->
                        val end = core+Offset(-h*(.25f+i*.12f)*(.56f+wave),h*.47f*sin(i*2.1f+phase*TAU))
                        segment(core,end,heat.copy(.67f),.056f)
                    }
                    drawCircle(heat,h*(.25f+.08f*wave),core)
                    drawCircle(Color.White,h*.14f,core)
                }
                "27-progress-zipper" -> {
                    val brass = Color(0xFFFFC16B)
                    drawRoundRect(Color(0xFF354769),cornerRadius = radius)
                    repeat(n*2) { i ->
                        val pos = i*unit*.5f
                        val y = if (i%2==0) .12f else .42f
                        bar(pos,pos+unit*.38f,y,y+.46f,brass)
                    }
                    val tab = x-.5f*h
                    drawRoundRect(brass,at(tab-.48f*h,.03f),Size(.94f*h,.94f*h),CornerRadius(.16f*h))
                    rotate(-24f*wave,at(tab,.5f)) {
                        segment(at(tab-h,.5f),at(tab,.5f),Color(0xFF7F4629),.37f)
                        drawCircle(Color.White,.11f*h,at(tab,.5f))
                    }
                }
                "27-progress-ink" -> {
                    drawRoundRect(ink,cornerRadius = radius)
                    repeat(11) { i ->
                        val y = (i+.5f)/11
                        val bristle = h*(.12f+.58f*abs(sin(i*1.7f+wave)))
                        bar(x-bristle,x,y-.045f,y+.045f,paper.copy(.52f))
                        val start = w*(.05f+.7f*abs(cos(i*.84f)))
                        segment(at(start,y),at(start+w*.12f,y+.025f),paper.copy(.32f),.03f)
                    }
                }
                "27-progress-lego" -> {
                    val brick = w/(n/2)
                    repeat(n/2) { i ->
                        val c = when (i%4) {
                            0 -> Color(0xFFD7473C)
                            1 -> Color(0xFF237CC1)
                            2 -> Color(0xFFF6B231)
                            else -> Color(0xFF008966)
                        }
                        val left = i*brick
                        val top = if (left+brick>=x) .24f-.17f*wave else .24f
                        bar(left,left+brick,.0f,1f,paper)
                        bar(left,left+brick*.95f,top,1f,c)
                        bar(left,left+brick*.95f,.83f,1f,Color.Black.copy(.23f))
                        repeat(2) { j ->
                            val stud = left+(j*.45f+.13f)*brick
                            bar(stud,stud+.23f*brick,0f,top,c)
                        }
                    }
                }
                "27-progress-flap" -> {
                    val width = w/10
                    repeat(10) { i ->
                        val left = width*i
                        val gap = if (left+width>=x) .04f+.36f*wave else .04f
                        bar(left,left+width,.0f,1f,ink)
                        bar(left+width*.035f,left+width*.965f,gap,1f-gap,tone)
                        bar(left,left+width,.46f,.54f,ink)
                        bar(left+width*.44f,left+width*.56f,.17f,.39f,light)
                        bar(left+width*.44f,left+width*.56f,.61f,.83f,light)
                    }
                }
                "27-progress-magma" -> {
                    drawRoundRect(Color(0xFF9D3231),cornerRadius = radius)
                    repeat(n*3) { i ->
                        val y = .4f+.23f*sin(i*.56f+p*TAU+phase*TAU)
                        bar(unit*i/3,unit*(i+1)/3,y,1f,Color(0xFFFF8A37))
                        bar(unit*i/3,unit*(i+1)/3,y+.18f,1f,Color(0xFFFFD260))
                    }
                    repeat(n) { i ->
                        val left = unit*i
                        segment(at(left,0f),at(left+h*.35f,1f),Color.Black.copy(.39f),.15f)
                    }
                }
                "27-progress-jelly" -> {
                    drawRoundRect(Brush.horizontalGradient(listOf(Color(0xFFC9347B),Color(0xFFFF875B)),endX = w),
                        cornerRadius = radius)
                    repeat(n) { i ->
                        val pos = at((i+.5f)*unit,.53f+.17f*cos(i+phase*TAU))
                        if (i%3==1) {
                            rotate(45f*wave,pos) {
                                drawRect(Color.White.copy(.52f),pos-Offset(.14f*h,.14f*h),Size(.28f*h,.28f*h))
                            }
                        } else drawCircle(Color.White.copy(.42f),h*.09f,pos)
                    }
                    drawRoundRect(Color.White.copy(.62f),cornerRadius = radius,style = Stroke(.17f*h))
                }
                "27-progress-cyber" -> {
                    drawRoundRect(Color(0xFF192839),cornerRadius = radius)
                    repeat(n*2) { i ->
                        val left = i*unit/2
                        val top = .03f+.31f*abs(sin(i*.83f+phase*TAU))
                        val c = lerp(Color(0xFF2DF0DA),Color(0xFFF774FC),left/w)
                        bar(left,left+unit*.39f,top,1f-top,c)
                    }
                    bar(0f,x,.46f,.54f,Color.White.copy(.85f))
                }
            }
        }
    }
}
