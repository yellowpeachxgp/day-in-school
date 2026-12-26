package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.model.*
import kotlin.math.*

/** 真实按钮只提供原有交互源与已确认状态。按住可蓄力，松手、取消和绘制均没有写入回调。 */
@Composable
fun Modifier.xiaxiaReaction(source: InteractionSource, value: Any): Modifier {
    val fx = activeEffect(MotionSlot.LIKE) ?: return this
    if (fx.issue != 35) return xiaxiaChange(MotionSlot.LIKE, value)
    val phase = key(source) { changePhase(fx, value) }
    val pressed by source.collectIsPressedAsState()
    val hold = animateFloatAsState(if (pressed) 1f else 0f,
        tween(if (pressed) 480 else 110), label = "收藏蓄力")
    val ink = LocalContentColor.current
    val accent = fx.tint(MaterialTheme.colorScheme.primary)
    val level = when (value) {
        is Boolean -> if (value) 1f else 0f
        is Int -> ((value - 1).mod(3) + 1)/3f
        else -> 1f
    }
    return drawWithContent {
        val t = phase()
        val pressure = hold.value
        if (t >= 1f && pressure == 0f) {
            drawContent()
            return@drawWithContent
        }
        val pulse = if (t >= 1f) 0f else sin(t*TAU/2)
        val amplitude = max(pulse, pressure)
        val zoom = 1f - amplitude*.27f
        scale(zoom, zoom) { this@drawWithContent.drawContent() }
        drawReaction(fx, t, pressure, level, ink, accent)
    }
}

internal fun DrawScope.drawReaction(
    fx: XiaxiaEffect, t: Float, pressure: Float, level: Float, ink: Color, accent: Color
) {
    val r = size.minDimension * .68f
    if (r <= 0f) return
    val pulse = if (t >= 1f) 0f else sin(t*TAU/2)
    val alpha = max(pulse, pressure).coerceIn(0f,1f)
    val color = ink.copy(alpha)
    val tone = accent.copy(alpha)
    val u = if (t >= 1f) pressure * .25f else t
    fun pt(x: Float,y: Float) = center + Offset(x*r,y*r)
    fun line(a: Offset, b: Offset, width: Float = .1f, c: Color = color) =
        drawLine(c, a, b, r*width, StrokeCap.Round)
    fun sparks(n: Int, reach: Float) {
        repeat(n) { i ->
            val a = i*TAU/n + u*.6f
            line(center+radial(a,r*reach*.82f), center+radial(a,r*reach), .078f, if (i%2==0) tone else color)
        }
    }
    val heart = Path().apply {
        moveTo(center.x, center.y+r*.72f)
        cubicTo(center.x-1.64f*r,center.y-r*.27f,center.x-.56f*r,center.y-1.13f*r,center.x,center.y-.42f*r)
        cubicTo(center.x+.56f*r,center.y-1.13f*r,center.x+1.64f*r,center.y-r*.27f,center.x,center.y+r*.72f)
        close()
    }
    when (fx.id) {
        "35-like-jelly" -> {
            val spring = sin(TAU*u)*.24f
            scale(1f+spring,1f-spring) { drawPath(heart,tone) }
            sparks(9,.85f+.41f*u)
        }
        "35-like-pixel" -> {
            val rows = intArrayOf(54,127,127,127,62,28,8)
            for (y in rows.indices) for (x in 0..6) {
                if (rows[y] and (1 shl x) == 0) continue
                val shift = (1f-u)*(1f-u)
                val at = pt((x-3)*(.194f+.14f*shift), (y-3)*.19f-.35f*shift)
                drawRect(if (y >= 6*(1f-level)) color else tone, at-Offset(.08f*r,.08f*r), Size(.16f*r,.16f*r))
            }
        }
        "35-like-paw" -> {
            val at = pt(0f,-.74f*(1f-u).pow(3))
            rotate(-19f+28f*u,at) { drawMark(fx,at,r*(.66f+.26f*pulse),u,tone) }
            if (u > .4f) drawCircle(color,r*(.6f+.4f*u),style = Stroke(r*.04f))
        }
        "35-like-neon" -> {
            drawPath(heart,tone.copy(alpha*.35f),style = Stroke(r*.29f))
            drawPath(heart,color,style = Stroke(r*.095f))
            for (s in listOf(-1,1)) {
                line(pt(.74f*s,-.06f),pt(1.14f*s,-.06f),.075f,tone)
                drawCircle(color,.11f*r,pt(s*(.74f+.4f*u),-.06f))
            }
        }
        "35-like-flip" -> {
            scale(1f,max(.06f,abs(cos(u*TAU/2)))) {
                drawRoundRect(tone,pt(-.8f,-.84f),Size(1.6f*r,1.68f*r),CornerRadius(.14f*r), Stroke(.13f*r))
                line(pt(-.78f,0f),pt(.78f,0f),.065f)
            }
            sparks(6,.9f+.24f*pulse)
        }
        "35-like-water" -> {
            drawPath(heart,color,style = Stroke(r*.08f))
            val y = .72f - 1.42f*level*u
            clipRect(top = center.y + y*r, bottom = center.y + r) { drawPath(heart,tone) }
            drawCircle(tone,.15f*r,pt(sin(u*TAU)*.16f,-.97f+1.6f*u))
        }
        "35-like-spring" -> {
            val top = -.18f-.58f*pulse
            var last = pt(0f,.8f)
            repeat(10) { i ->
                val next = pt(if (i%2==0) .26f else -.26f,.8f+(top-.8f)*(i+1)/10f)
                line(last,next,.075f,tone)
                last = next
            }
            drawRoundRect(color,pt(-.34f,top-.06f),Size(r*.79f,r*.4f),CornerRadius(.14f*r))
            line(pt(-.21f,top),pt(.01f,top-.36f),.23f)
        }
        "35-like-arrow" -> {
            val start = if (pressure > 0f) -pressure*.64f else 0f
            val flight = if (t == 1f) 0f else t*1.8f-.68f
            val tip = pt(start+flight,-(start+flight)*.55f)
            drawPath(heart,tone,style = Stroke(.11f*r))
            line(tip-Offset(r*.94f,-r*.52f),tip,.098f)
            line(tip,tip-Offset(.31f*r,0f))
            line(tip,tip+Offset(-.12f*r,.29f*r))
        }
        "35-like-beads" -> repeat(24) { i ->
            val a = i*TAU/24
            val point = pt(.78f*sin(a).pow(3),-(13*cos(a)-5*cos(2*a)-2*cos(3*a)-cos(4*a))*.05f)
            val start = center+radial(a,r*1.27f)
            val f = 1f-(1f-u).pow(3)
            drawCircle(if (i%3==0) color else tone,r*.085f,start+(point-start)*f)
        }
        "35-like-hold" -> {
            val progress = if (pressure > 0f) pressure else u
            val width = r*.84f
            drawArc(tone,-90f,360f*progress,false, center-Offset(width,width), Size(2*width,2*width),
                style = Stroke(.13f*r,cap = StrokeCap.Round))
            drawCircle(color,r*.16f,center+radial(TAU*(progress-.25f),width))
            sparks(8,1f+.16f*pulse)
        }
    }
}

/** 试用数字始终位于局部组合内，接口不接收业务操作。 */
@Composable
fun XiaxiaReactionSample(fx: XiaxiaEffect?) {
    val continuous = fx?.id == "35-like-hold"
    val initial = when (fx?.id) {
        "35-like-flip" -> 9997
        "35-like-neon" -> 517
        "35-like-jelly" -> 997
        "35-like-hold" -> 201
        "35-like-spring" -> 0
        else -> 96
    }
    var count by rememberSaveable(fx?.id) { mutableIntStateOf(initial) }
    var saved by rememberSaveable { mutableStateOf(false) }
    val source = remember(fx) { MutableInteractionSource() }
    val bookmark = remember(fx) { MutableInteractionSource() }
    val localLike: () -> Unit = { count++ }
    val content = MaterialTheme.colorScheme.primary
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        TextButton(localLike, Modifier.testTag("xiaxia_like").repeatInDraft(continuous, localLike),
            interactionSource = source) {
            Canvas(Modifier.size(48.dp).xiaxiaReaction(source, count)) {
                val r = size.minDimension*.18f
                drawCircle(content, r, center-Offset(r*.72f,r*.4f))
                drawCircle(content, r, center+Offset(r*.72f,-r*.4f))
                rotate(45f) { drawRect(content, center-Offset(r,r), Size(r*2,r*2)) }
            }
            Text("喜欢 · $count", style = MaterialTheme.typography.titleMedium)
        }
        OutlinedButton({ saved = !saved }, Modifier.testTag("xiaxia_favorite").semantics {
            stateDescription = if (saved) "已收藏" else "未收藏"
        }, interactionSource = bookmark) {
            Text(if (saved) "★" else "☆", Modifier.xiaxiaReaction(bookmark, saved))
            Text(if (saved) " 已收藏" else " 收藏")
        }
        val hint = when (fx?.id) {
            "35-like-hold" -> "长按试用连赞。真实按钮松手只操作一次"
            "35-like-arrow" -> "按住蓄力，松手射出"
            else -> "点按试用，不会提交点赞或收藏"
        }
        Text(hint, style = MaterialTheme.typography.bodySmall)
    }
}
