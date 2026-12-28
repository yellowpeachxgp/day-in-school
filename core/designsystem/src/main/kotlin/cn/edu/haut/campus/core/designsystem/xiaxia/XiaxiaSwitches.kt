package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.model.XiaxiaEffect
import kotlin.math.*

/** 第 26 期。所有款式共用开关的逻辑方向和实际开闭值，装饰不参与命中测试。 */
internal fun DrawScope.drawSwitchScene(fx: XiaxiaEffect, position: Float, colors: ColorScheme) {
    val w = min(size.width,52.dp.toPx())
    val h = min(size.height,w*.58f)
    if (h <= 0f) return
    val r = h/2
    val p = position.coerceIn(0f,1f)
    val beat = sin(p*TAU/2).coerceAtLeast(0f)
    val dx = (w-h)*.5f
    val x = (2*p-1)*dx
    val ink = colors.onSurface
    val paper = colors.surface
    val active = colors.primary
    val track = lerp(lerp(paper,ink,.24f),active,p)
    val face = lerp(ink,colors.onPrimary,p)
    val tone = fx.tint(active)
    val yellow = Color(0xFFFFCC47)
    val at = center+Offset(x,0f)
    val start = center-Offset(w/2,r)
    val box = Size(w,h)
    fun pt(a: Float,b: Float) = center+Offset(a*r,b*r)
    fun bar(a: Offset, b: Offset, width: Float, color: Color) =
        drawLine(color,a,b,r*width,StrokeCap.Round)
    fun base(c: Color = track, radius: Float = 1f) =
        drawRoundRect(c,start,box,CornerRadius(radius*r))
    fun ring(c: Color, radius: Float, stroke: Float, origin: Offset = at) =
        drawCircle(c,r*radius,origin,style = Stroke(r*stroke))
    scale(if (layoutDirection == LayoutDirection.Rtl) -1f else 1f,1f) {
        when (fx.id) {
            "26-switch-apple" -> {
                base(lerp(lerp(ink,paper,.76f),Color(0xFF1C9957),p))
                val radius = r*.84f
                drawCircle(Color.Black.copy(.22f),radius,at+Offset(0f,.08f*r))
                drawRoundRect(Color.White,at-Offset(radius*(1f+.16f*beat),radius),
                    Size(2*radius*(1f+.16f*beat),2*radius),CornerRadius(radius))
            }
            "26-switch-jelly" -> {
                base()
                val squash = (position-p)*1.65f
                val rx = r*(.77f+.29f*beat-abs(squash))
                val ry = r*(.78f-.21f*beat+abs(squash)).coerceAtMost(.96f)
                val blob = at+Offset(r*squash*.42f,-.17f*r*beat)
                drawOval(face,blob-Offset(rx,ry),Size(2*rx,2*ry))
                for (side in intArrayOf(-1,1)) {
                    val eye = blob+Offset(side*rx*.33f,-ry*.12f)
                    drawCircle(track,r*.093f,eye)
                }
                drawArc(track,25f,130f,false,blob-Offset(rx*.32f,ry*.18f),Size(rx*.64f,ry*.64f),style = Stroke(.08f*r))
            }
            "26-switch-sky" -> {
                val sky = lerp(Color(0xFF172355), Color(0xFF3684CA), p)
                base(sky)
                repeat(7) { i ->
                    val star = pt(.12f+i*.19f,.49f*sin(i*4.2f))
                    drawCircle(Color.White.copy(1f-p),r*if (i%2==0) .072f else .045f,star)
                }
                repeat(4) { i -> drawCircle(Color.White.copy(.76f*p),.26f*r,pt(-1.21f+i*.29f,.34f-.11f*sin(i*2f))) }
                drawCircle(lerp(Color.White,yellow,p),.72f*r,at)
                if (p<1f) drawCircle(sky,.59f*r*(1f-p),at+Offset(.27f*r,-.2f*r))
            }
            "26-switch-glass" -> {
                base()
                val lens = Size(r*(1.74f+.54f*beat),r*1.74f)
                val top = at-Offset(lens.width/2,lens.height/2)
                drawRoundRect(Brush.linearGradient(listOf(face,face.copy(.24f),face.copy(.68f)),top,top+Offset(lens.width,lens.height)),
                    top,lens,CornerRadius(r))
                drawRoundRect(face,top,lens,CornerRadius(r),Stroke(r*.065f))
                val shaft = at+Offset((.41f-.82f*p)*r,0f)
                bar(shaft-Offset(.11f*r,.51f*r),shaft+Offset(.11f*r,.49f*r),.11f,Color.White.copy(.83f))
            }
            "26-switch-metal" -> {
                base(ink,.39f)
                bar(pt(-.81f,0f),pt(.81f,0f),.43f,paper.copy(.42f))
                val joint = pt(0f,.24f)
                val tip = at+Offset(0f,-r*(.16f+.31f*beat))
                bar(joint,tip,.57f,paper)
                drawCircle(Brush.radialGradient(listOf(Color.White,Color(0xFF8B909A),Color(0xFF4C5360)),
                    tip-Offset(.16f*r,.2f*r),.8f*r),.58f*r,tip)
                drawCircle(lerp(Color(0xFFC44625),Color(0xFF087A46),p),.22f*r,tip)
            }
            "26-switch-lamp" -> {
                base(lerp(Color(0xFF28273C),Color(0xFF62412D),p))
                val pivot = pt(-.49f,-.82f)
                rotate(13f*beat*cos(p*TAU),pivot) {
                    bar(pivot,pt(-.49f,-.49f),.08f,Color.White)
                    val cone = Path().apply {
                        moveTo(pivot.x,center.y-.32f*r)
                        lineTo(pt(-1.18f,.78f).x,center.y+.78f*r)
                        lineTo(pt(.2f,.78f).x,center.y+.78f*r)
                        close()
                    }
                    drawPath(cone,yellow.copy(.73f*p))
                    drawCircle(lerp(Color.LightGray,yellow,p),r*.23f,pt(-.49f,.1f))
                    drawArc(Color.White,180f,180f,true,pt(-1.04f,-.53f),Size(1.1f*r,1.1f*r))
                }
                val end = pt(.81f,.14f+.59f*beat)
                bar(pt(.81f,-.72f),end,.06f,Color.White)
                drawCircle(if (p>.5f) yellow else Color.White,r*.17f,end)
            }
            "26-switch-brutal" -> {
                base(ink,.13f)
                drawRoundRect(lerp(paper,yellow,p),start+Offset(.1f*r,.1f*r),Size(w-.28f*r,h-.3f*r),CornerRadius(.09f*r))
                val top = at-Offset(.68f*r,(.81f-.21f*beat)*r)
                drawRect(ink,top,Size(1.3f*r,1.34f*r))
                drawRect(lerp(paper,tone,p),top+Offset(.13f*r,.13f*r),Size(.94f*r,.94f*r))
                bar(top+Offset(.32f*r,.58f*r),top+Offset(.88f*r,.58f*r),.14f,ink)
            }
            "26-switch-pixel" -> {
                base(Color(0xFF223533),.08f)
                val block = .18f*r
                val pixel = Color(0xFFA7F070)
                val column = (p*7).roundToInt()
                val grid = start+Offset((w-14*block)/2,r-3.5f*block)
                for (i in 0..13) {
                    val pos = grid+Offset(i*block,3*block)
                    drawRect(pixel.copy(.44f),pos,Size(block*.78f,block))
                }
                val sprite = intArrayOf(34,20,62,107,127,34,65)
                for (row in sprite.indices) for (i in 0..6) {
                    if (sprite[row] and (1 shl i) != 0) {
                        drawRect(pixel,grid+Offset((column+i)*block,(row-beat)*block),Size(block,block))
                    }
                }
            }
            "26-switch-flap" -> {
                base(ink,.23f)
                val span = .67f*r
                val flap = max(.08f,abs(cos(p*TAU/2)))
                scale(1f,flap,at) {
                    drawRoundRect(if (p<.5f) paper else yellow,at-Offset(span,span),Size(2*span,2*span),CornerRadius(.08f*r))
                    if (p<.5f) ring(ink,.34f,.11f)
                    else bar(at-Offset(0f,.35f*r),at+Offset(0f,.35f*r),.13f,Color.Black)
                }
                bar(pt(-1.55f,0f),pt(1.55f,0f),.07f,ink.copy(.69f))
            }
            "26-switch-cyber" -> {
                base(Color(0xFF102338),.39f)
                val glow = lerp(Color(0xFFE473AD),Color(0xFF00F0FF),p)
                repeat(6) { i ->
                    val x0 = -1.34f+.49f*i
                    bar(pt(x0,-.49f),pt(x0+.21f,.49f),.068f,glow.copy(.43f))
                }
                ring(glow.copy(.24f),.74f+.14f*beat,.19f)
                drawCircle(Color(0xFF102338),r*.6f,at)
                ring(glow,.58f,.1f)
                drawCircle(glow,.21f*r,at)
            }
        }
    }
}
