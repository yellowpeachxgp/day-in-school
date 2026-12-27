package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import cn.edu.haut.campus.core.model.XiaxiaEffect
import kotlin.math.*

/** 第 36 期。拖动只改变蓄力幅度，业务等待期间才走循环。回执来自实际操作。 */
internal fun DrawScope.drawPullScene(
    fx: XiaxiaEffect, amount: Float, busy: Boolean, phase: Float, colors: ColorScheme, result: Boolean? = null
) {
    val r = size.minDimension * .46f
    if (r <= 0f) return
    val ink = colors.onSurface
    val paper = colors.surface
    val accent = colors.primary
    val gold = Color(0xFFFFBC32)
    val sky = Color(0xFF418BEE)
    val p = amount.coerceIn(0f, 1f)
    val t = if (busy) phase else 0f
    val a = TAU*t
    val wave = sin(a)
    val lift = if (busy) .5f-.5f*cos(a) else 0f
    val ready = p >= 1f || busy
    val tone = if (ready) accent else colors.onSurfaceVariant
    fun pt(x: Float, y: Float) = center + Offset(x*r, y*r)
    fun dot(x: Float, y: Float, radius: Float, c: Color = ink) = drawCircle(c, radius*r, pt(x,y))
    fun line(x: Float, y: Float, x2: Float, y2: Float, c: Color = ink, width: Float = .065f) =
        drawLine(c, pt(x,y), pt(x2,y2), width*r, StrokeCap.Round)
    fun oval(x: Float, y: Float, w: Float, h: Float, c: Color) =
        drawOval(c, pt(x-w/2,y-h/2), Size(r*w,r*h))
    fun arc(x: Float, y: Float, radius: Float, start: Float, span: Float, c: Color, weight: Float) =
        drawArc(c, start, span, false, pt(x-radius,y-radius), Size(2*r*radius,2*r*radius),
            style = Stroke(weight*r, cap = StrokeCap.Round))
    fun rays(x: Float, y: Float, length: Float, color: Color) {
        val origin = pt(x,y)
        repeat(8) {
            val angle = it*TAU/8 + a
            drawLine(color, origin+radial(angle,r*length*.8f), origin+radial(angle,r*length),r*.065f,StrokeCap.Round)
        }
    }
    drawCircle(paper, r)
    drawCircle(colors.outlineVariant, r, style = Stroke(r*.052f))
    if (result != null) {
        val color = if (result) accent else colors.error
        arc(0f,0f,.96f,-90f,360f,color,.08f)
        if (result) {
            line(-.42f,0f,-.12f,.3f,color,.15f)
            line(-.12f,.3f,.45f,-.31f,color,.15f)
        } else {
            line(0f,-.42f,0f,.1f,color,.14f)
            dot(0f,.42f,.09f,color)
        }
        return
    }
    if (busy) arc(0f,0f,.98f,360*t-90,106f,tone,.08f)
    else arc(0f,0f,.98f,-90f,360*p,tone,if (ready) .09f else .055f)
    when (fx.id) {
        "36-pull-jelly" -> {
            val y = -.3f+.63f*p-.58f*lift
            val width = .12f+.13f*(1f-p)+.08f*lift
            line(-.48f,-.61f,.48f,-.61f,sky,.21f)
            for (i in -1..1) line(i*.34f,-.61f,i*width,y,sky,.29f)
            oval(0f,y,.94f+.16f*wave,.92f-.14f*wave,sky)
            arc(0f,y,.32f,204f,44f,Color.White.copy(.6f),.06f)
            if (busy) arc(0f,y,.22f,720*t,235f,Color.White,.08f)
            else rotate(if (ready) 180f else 0f,pt(0f,y)) {
                line(0f,y-.21f,0f,y+.18f,Color.White,.085f)
                for (s in intArrayOf(-1,1)) line(0f,y+.18f,.17f*s,y+.02f,Color.White,.085f)
            }
        }
        "36-pull-duck" -> {
            val water = .06f+p*.38f-.18f*lift
            val y = water-.15f-.37f*lift
            rotate(12f*wave-8f*p,pt(0f,y)) {
                oval(-.08f,y,.96f,.51f,gold)
                line(-.34f,y,-.56f,y-.2f,gold,.16f)
                dot(.2f,y-.28f,.29f,gold)
                oval(.49f,y-.21f,.31f,.14f,Color(0xFFEE6024))
                dot(.29f,y-.32f,.052f,Color.Black)
                oval(-.14f,y,.39f,.21f,Color(0xFFFFE387))
            }
            repeat(12) { i ->
                val x = (i-5.5f)*.12f
                dot(x,water+.065f*sin(i*.92f-a),.113f,sky)
            }
            if (busy) for (s in intArrayOf(-1,1)) dot(s*.64f,water-.48f*lift,.068f,sky)
        }
        "36-pull-cat" -> {
            val y = -.31f+.44f*p-.39f*lift
            for (s in intArrayOf(-1,1)) {
                val x = -.28f+s*.21f
                line(x,y,x+s*.065f,y-.29f,tone,.16f)
            }
            oval(-.28f,y,.79f,.61f,tone)
            for (s in intArrayOf(-1,1)) dot(-.28f+s*.16f,y-.035f,.055f,paper)
            dot(-.28f,y+.08f,.045f,gold)
            line(-.15f,y+.25f,.22f,y-.47f)
            line(.22f,y-.47f,.51f,y-.39f-.13f*lift)
            val hook = y+.51f-.44f*lift
            line(.51f,y-.39f-.13f*lift,.51f,hook,ink,.035f)
            oval(.4f,hook,.43f,.24f,sky)
            line(.57f,hook,.7f,hook-.09f,sky,.08f)
            line(.57f,hook,.7f,hook+.09f,sky,.08f)
            dot(.31f,hook-.02f,.032f,Color.White)
        }
        "36-pull-lamp" -> {
            val y = -.21f
            val bulb = if (busy) gold else lerp(colors.outlineVariant,gold,p*.58f)
            if (busy) rays(0f,y,.61f+.09f*wave,gold)
            dot(0f,y,.41f,bulb)
            arc(0f,y,.41f,0f,360f,ink,.05f)
            arc(0f,y,.28f,192f,53f,Color.White,.07f)
            for (i in 0..1) line(-.16f,.23f+i*.085f,.16f,.23f+i*.085f)
            val end = .42f+.35f*p-.25f*lift
            val x = .14f*wave
            repeat(5) { i -> dot(x*i/5,.33f+(end-.33f)*i/5,.034f) }
            dot(x,end,.095f,tone)
        }
        "36-pull-capsule" -> {
            val y = -.26f
            dot(0f,y,.52f,colors.primaryContainer)
            arc(0f,y,.52f,0f,360f,tone,.055f)
            repeat(6) { i ->
                val b = i*TAU/6+p*2f+a
                dot(.32f*cos(b),y+.32f*sin(b),.14f,when (i%3) { 0 -> gold; 1 -> sky; else -> colors.tertiary })
            }
            drawRoundRect(tone,pt(-.46f,.12f),Size(.92f*r,.48f*r),CornerRadius(.09f*r))
            rotate(150f*p+360f*t,pt(0f,.35f)) { line(-.19f,.35f,.19f,.35f,paper,.1f) }
            if (busy) {
                val at = pt(0f,.13f+.51f*min(1f,t*2))
                dot(0f,.13f+.51f*min(1f,t*2),.21f,gold)
                repeat(5) { drawLine(Color.Black,at,at+radial(it*TAU/5+a,.13f*r),.056f*r,StrokeCap.Round) }
            }
        }
        "36-pull-coffee" -> {
            val y = -.67f+.34f*p-.31f*lift
            val coffee = Color(0xFFAC6940)
            line(-.31f,y,.31f,y,tone,.22f)
            line(.28f,y,.62f,y,tone,.095f)
            if (busy) {
                line(0f,y,0f,.27f,coffee,.064f)
                dot(.11f,y+(.27f-y)*((t*3)%1),.05f,coffee)
            }
            arc(.41f,.34f,.2f,-90f,180f,ink,.076f)
            drawRoundRect(tone,pt(-.47f,.1f),Size(.92f*r,.54f*r),CornerRadius(.18f*r))
            oval(0f,.14f,.92f,.35f,coffee)
            if (busy) for (s in intArrayOf(-1,1)) line(s*(.08f+.06f*lift),.09f,0f,.21f,Color.White,.088f)
            line(-.58f,.69f,.58f,.69f,ink,.06f)
        }
        "36-pull-rocket" -> {
            val y = -.27f+.64f*p-1.04f*lift
            for (s in intArrayOf(-1,1)) {
                line(s*.57f,-.23f,s*.45f,.49f,tone,.13f)
                line(s*.57f,-.23f,s*.15f,if (busy) -.19f else y+.06f,ink,.05f)
                line(s*.14f,y+.09f,s*.29f,y+.28f,sky,.12f)
            }
            if (busy) line(0f,y+.24f,0f,y+.45f+.09f*sin(a*5),gold,.14f)
            oval(0f,y,.39f,.78f,Color(0xFFEC5150))
            dot(0f,y-.08f,.11f,Color.White)
            dot(0f,y-.08f,.074f,sky)
        }
        "36-pull-rainbow" -> {
            val y = -.04f+.46f*p-.16f*lift
            val shades = intArrayOf(0xFFEF5D54.toInt(),0xFFFFAE32.toInt(),0xFF28AD8D.toInt(),0xFF4486E0.toInt())
            repeat(4) { i ->
                val radius = .71f-.11f*i
                arc(0f,y,radius,180f,if (busy) 180f else 138f*p,Color(shades[i]),.11f)
            }
            for (s in intArrayOf(-1,1)) {
                val x = s*.49f
                val cloud = lerp(paper,sky,.32f)
                dot(x,y-.09f,.21f,cloud)
                oval(x,y,.64f,.29f,cloud)
                if (busy) dot(x,y+.18f+.29f*((t*2+if (s<0) 0f else .5f)%1),.045f,sky)
            }
        }
        "36-pull-vinyl" -> {
            dot(-.12f,.03f,.66f,ink)
            repeat(4) { arc(-.12f,.03f,.32f+.08f*it,360*t+it*12f,212f,paper.copy(.51f),.025f) }
            dot(-.12f,.03f,.24f,gold)
            dot(-.12f,.03f,.064f,ink)
            dot(-.12f+.15f*cos(a),.03f+.15f*wave,.044f,ink)
            val y = -.3f+.49f*p
            line(.48f,-.57f,.66f,y,tone,.1f)
            line(.66f,y,.33f,y+.19f,tone,.1f)
            dot(.48f,-.57f,.12f,tone)
            dot(.33f,y+.19f,.1f,sky)
        }
        "36-pull-frog" -> {
            val y = .03f+.38f*p-.58f*lift
            val green = Color(0xFF36BC78)
            if (lift < .8f) {
                dot(0f,-.58f,.2f,gold)
                line(0f,-.65f,0f,-.51f,Color.Black,.052f)
            }
            oval(0f,y,1.14f,.71f-.18f*p+.22f*lift,green)
            for (s in intArrayOf(-1,1)) {
                dot(.31f*s,y-.24f,.21f,green)
                dot(.31f*s,y-.24f,.15f,Color.White)
                dot(.29f*s,y-.3f,.075f,Color.Black)
            }
            oval(0f,y+.06f,.35f,.065f+.18f*lift,Color.Black)
            if (busy) line(0f,y+.06f,0f,y+.06f-.55f*lift,Color(0xFFE94E76),.085f)
        }
        else -> drawStoryboard(fx, if (busy) t else p*.5f, tone)
    }
}
