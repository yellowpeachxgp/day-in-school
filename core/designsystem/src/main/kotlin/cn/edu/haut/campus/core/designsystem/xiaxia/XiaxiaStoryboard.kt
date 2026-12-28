package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion
import cn.edu.haut.campus.core.model.XiaxiaEffect
import kotlin.math.*

/** 每个分镜有一条可定位的静音时间线。手动定位始终可用，减少动画时不自动播放。 */
@Composable
fun StoryboardSample(fx: XiaxiaEffect) {
    val reduced = LocalReducedMotion.current
    var t by rememberSaveable(fx.id) { mutableFloatStateOf(if (reduced) .5f else 0f) }
    // 只在首次打开时自动播放。离页后停在最后一帧，手动拖回起点也不例外。
    var viewed by rememberSaveable(fx.id) { mutableStateOf(false) }
    var playing by remember(fx, reduced) { mutableStateOf(!reduced && !viewed) }
    val ink = MaterialTheme.colorScheme.primary
    LaunchedEffect(fx, playing, reduced) {
        viewed = true
        if (playing && !reduced) {
            val start = if (t >= 1f) 0f else t
            animate(start, 1f, animationSpec = tween((fx.sourceMillis * (1f-start)).roundToInt().coerceAtLeast(1), easing = LinearEasing)) { v, _ -> t = v }
            playing = false
        }
    }
    Canvas(Modifier.fillMaxWidth().height(72.dp).testTag("xiaxia_story")) {
        drawStoryboard(fx, t, ink)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        if (!reduced) {
            TextButton({ playing = !playing }, Modifier.testTag("xiaxia_play")) {
                Text(if (playing) "暂停" else if (t >= 1f) "重播" else "播放")
            }
        }
        Slider(t, { playing = false; t = it }, Modifier.weight(1f).testTag("xiaxia_seek")
            .semantics { contentDescription = "${fx.title}分镜进度" })
    }
}

// 画布以中心为原点，短边的一半为单位。大画布用于定位细节，小画布用于控件反馈。
internal fun DrawScope.drawStoryboard(fx: XiaxiaEffect, t: Float, color: Color) {
    val r = size.minDimension*.44f
    if (r <= 0f) return
    val a = t*TAU
    val beat = sin(a/2)
    val reach = min(2.6f, size.width*.43f/r)
    val tone = fx.tint(color).copy(color.alpha)
    val faint = color.copy(color.alpha*.38f)
    val s = Stroke(r*.065f, cap = StrokeCap.Round)
    val id = fx.id
    fun pt(x: Float, y: Float) = center + Offset(x*r, y*r)
    fun segment(p: Offset, q: Offset, c: Color = color, weight: Float = .065f) =
        drawLine(c, p, q, r*weight, StrokeCap.Round)
    fun tile(at: Offset, w: Float, h: Float, c: Color = color, solid: Boolean = false) {
        val box = Size(r*w, r*h)
        drawRoundRect(c, at - Offset(box.width/2,box.height/2), box, CornerRadius(.08f*r), if (solid) Fill else s)
    }
    fun badge(at: Offset, scale: Float, p: Float = t) = drawMark(fx, at, r * scale, p, tone)
    fun rays(n: Int, radius: Float, spread: Float = TAU) {
        repeat(n) { i ->
            val angle = a*.18f + i*spread/n
            val amount = (.48f+.5f*(i%3)/2)*radius
            segment(center + radial(angle, r*amount*.62f), center + radial(angle, r*amount), if (i%2==0) color else tone)
        }
    }
    fun panels(n: Int, step: (Int, Float) -> Unit) {
        repeat(n) { i -> step(i, (t * 1.45f - i*.45f/n).coerceIn(0f,1f)) }
    }
    fun bird(at: Offset, flap: Float) {
        for (sign in listOf(-1,1)) segment(at, at+Offset(sign*r*.115f, flap*r*.105f), tone, .042f)
    }
    when (id) {
        "02-dust-to-mark", "02-nebula-vortex", "13-embers-ring", "13-ribbon-ring", "13-seed-fireworks" -> {
            repeat(36) { i ->
                val u = i*TAU/36
                val angle = u + a + sin(u*5f)*beat
                val p = (t + (i%6)*.14f)%1f
                val at = when (id) {
                    "02-dust-to-mark" -> pt(lerpFloat(cos(u*7)*reach, ((i%6)-2.5f)*.22f,t),
                        lerpFloat(sin(u*7), abs(i%6-2.5f)*.28f-.3f,t))
                    "02-nebula-vortex" -> center+radial(angle+u*3, r*(.12f+.88f*p))
                    "13-embers-ring" -> center+radial(angle,r*(.7f+(1-t)*.3f*cos(u*9+a)))
                    "13-ribbon-ring" -> pt(cos(angle)*.83f, sin(angle)*.62f+.18f*cos(u*4+a))
                    else -> center+radial(u+a*.1f,r*(.04f+p*.92f))
                }
                drawCircle(if (i%3==0) color else tone, r*(.035f+.026f*(i%2)), at)
            }
        }
        "02-neural-signal" -> repeat(3) { i ->
            val y = (i-1)*.64f
            val p = (t+i*.23f)%1f
            segment(pt(-reach,y), pt(-.3f,y), faint)
            segment(pt(-.3f,y), pt(.3f,-y), faint)
            segment(pt(.3f,-y), pt(reach,-y), faint)
            val x = (p*2-1)*reach
            drawCircle(color,r*.1f,pt(x,-y*(x/.3f).coerceIn(-1f,1f)))
        }
        "02-spherical-pulse" -> repeat(4) { drawCircle(tone, r*(.04f+.94f*((t+it*.25f)%1f)), center, style = s) }
        "09-dialog" -> {
            tile(pt(0f,.36f*(1-beat)), 1.62f, 1.1f)
            badge(center,.44f,(t*2-1).coerceAtLeast(0f))
        }
        "09-draw", "09-snap" -> {
            val x = if (id == "09-snap") (t*6).roundToInt()/6f else t
            tile(center, .35f+1.5f*x, .36f+.92f*beat)
            for (i in listOf(-1,1)) {
                if (id == "09-snap") segment(pt(i*x,-1f),pt(i*x,1f),faint)
                else badge(pt(i*(.18f+.75f*x), i*(.18f+.46f*beat)), .22f)
            }
        }
        "09-regroup", "09-spark-cursors", "09-signature" -> {
            repeat(18) { i ->
                val angle = TAU*i/18 + a*.36f
                val dist = when (id) {
                    "09-regroup" -> .6f+.37f*(1f-t)*sin(i*4.1f)
                    "09-signature" -> beat*(.6f+.36f*cos(i*3f))
                    else -> .08f+t*.82f
                }
                val at = center+radial(angle,dist*r)
                if (id == "09-signature") drawCircle(color,.07f*r,at)
                else rotate(angle*360/TAU,at) { badge(at,.135f) }
            }
        }
        "09-scroll" -> {
            repeat(5) { i ->
                val y = ((i-t*2+5)%5)*.4f-.84f
                segment(pt(-reach,y),pt(-.26f,y),faint)
            }
            badge(pt(.5f,0f),.45f)
        }
        "10-aluminum-light", "10-soft-volume" ->
            drawDial(fx, center, r, t, t, color, Color.White, faint, tone)
        "10-industrial-tuner", "10-leather-radio", "10-frosted-switch", "15-horn-slider" -> {
            inset(horizontal = size.width*.11f, vertical = size.height*.14f) {
                drawSliderTrack(fx,t,0f,color,tone)
                val at = Offset(t*size.width,center.y)
                if (id == "10-leather-radio") {
                    drawCircle(color,r*.35f,at)
                    segment(at,at+radial(a,r*.25f),Color.White)
                } else if (id == "10-frosted-switch") badge(at,.44f)
                else tile(at, if (id == "15-horn-slider") .38f else .12f, 1.13f, color, true)
            }
        }
        "10-keycap-calculator", "15-typewriter", "15-search-keys" -> {
            val count = if (id == "15-search-keys") 2 else if (id == "15-typewriter") 4 else 6
            repeat(count) { i ->
                val hit = max(0f, 1f-abs(t*count-i-.5f))
                tile(pt(((i+.5f)/count*2-1)*reach,.36f*hit),reach*1.55f/count, .72f, if (hit>.4f) color else faint, hit>.4f)
            }
        }
        "10-mixed-focus", "10-soft-tone", "15-lamp-switch", "15-watch-list" -> {
            val dial = id == "10-mixed-focus"
            val slots = if (id == "10-soft-tone") 3 else 2
            repeat(slots) { i -> tile(pt(((i+.5f)/slots*2-1)*reach,0f),reach*1.77f/slots,1.1f,faint) }
            val at = pt((t*2-1)*reach*(1f-1f/slots),0f)
            if (dial) rotate(t*180,at) { badge(at,.45f) } else badge(at,.35f+beat*.16f)
        }
        "10-panel-join", "10-panel-split", "10-surface-morph" -> {
            val p = if (id == "10-panel-join") 1f-t else t
            if (id == "10-surface-morph") {
                drawRoundRect(tone,pt(-.93f,-.66f),Size(1.86f*r,1.32f*r),CornerRadius(r*(.02f+.62f*beat)),s)
                badge(pt((p*2-1)*.5f,0f),.31f)
            } else for (i in listOf(-1,1)) tile(pt(i*(.4f+reach*.42f*p),0f),.76f,1.2f)
        }
        "11-card-gallery-intro", "11-twelve-grid", "15-cinema-gallery", "15-six-controls-intro" -> {
            val n = when (id) { "11-card-gallery-intro" -> 3; "11-twelve-grid" -> 12; "15-cinema-gallery" -> 9; else -> 6 }
            val cols = if (n==12) 4 else 3
            panels(n) { i,p ->
                val x = ((i%cols+.5f)/cols*2-1)*reach
                val y = ((i/cols+.5f)/(n/cols)*2-1)*.96f
                val h = (1f-p)*if (i%2==0) -1f else 1f
                tile(pt(x+h*.35f,y+h),reach*1.62f/cols,1.48f/(n/cols),if (i%3==0) tone else color)
            }
        }
        "11-icon-morph" -> rotate(90f*t,center) {
            scale(.12f+.88f*abs(cos(a*.5f)),1f) { badge(center,.96f) }
        }
        "11-style-bauhaus", "11-style-br", "11-style-clay", "11-style-cyber", "11-style-ed", "11-style-gl",
        "11-style-minimal", "11-style-neumorph", "11-style-pixel", "11-style-sketch", "11-style-swiss", "11-style-y2k" ->
            rotate(9f*sin(a), center) {
                tile(center,1.83f,1.36f,faint)
                badge(center,.58f)
            }
        "12-elastic-stem", "12-seed-spin", "12-petal-fall", "12-petal-bursts", "13-wire-flower", "13-snow-to-seed" -> {
            val hub = when (id) {
                "12-elastic-stem" -> pt(.27f*sin(a),.48f-.96f*beat)
                "12-petal-fall" -> pt(.24f*sin(a),t*1.48f-.74f)
                else -> center
            }
            if (id == "12-elastic-stem") segment(pt(0f,1f),hub)
            repeat(12) { i ->
                val u = TAU*i/12
                val angle = u + if (id=="12-seed-spin") a*t else a*.12f
                val dist = when (id) {
                    "12-petal-bursts" -> .08f+.84f*((t+i/12f)%1f)
                    "13-snow-to-seed" -> .22f+.76f*(1f-t)
                    "13-wire-flower" -> .95f*beat
                    "12-petal-fall" -> .25f+.72f*t
                    else -> .28f+beat*.24f
                }
                val at = hub + radial(angle, r*dist)
                if (id != "12-petal-fall") segment(hub,at,if (i%2==0) tone else faint,.043f)
                if (id=="13-wire-flower") drawCircle(color,r*.18f,at,style=s)
                else rotate(angle*360/TAU,at) { drawOval(if (i%2==0) tone else color,at-Offset(.15f*r,.065f*r),Size(.3f*r,.13f*r)) }
            }
        }
        "13-birds-to-snow", "13-petals-to-birds", "14-flock-formations", "14-flower-to-flock" -> {
            repeat(25) { i ->
                val u = TAU*i/25
                val circle = center+radial(u+a*.3f,r*.77f)
                val row = pt((i%5-2)*reach*.36f,(i/5-2)*.37f)
                val wave = pt((i/12f-1)*reach,.56f*sin(a+u*2))
                val at = when (id) {
                    "13-birds-to-snow" -> wave+(circle-wave)*t
                    "13-petals-to-birds" -> circle+(row-circle)*t
                    "14-flower-to-flock" -> center+(wave-center)*t
                    else -> if (t<.5f) row+(circle-row)*(t*2) else circle+(wave-circle)*(t*2-1)
                }
                if (id=="13-birds-to-snow" && t>.52f) {
                    segment(at-Offset(.08f*r,0f),at+Offset(.08f*r,0f))
                    segment(at-Offset(0f,.08f*r),at+Offset(0f,.08f*r))
                } else if ((id=="13-petals-to-birds" || id=="14-flower-to-flock") && t<.42f) {
                    segment(center, at, faint,.04f)
                    drawCircle(color,.08f*r,at)
                } else bird(at,sin(3*a+i))
            }
        }
        "14-card-deal", "14-glyph-scatter", "14-wire-impact", "20-brut-deal", "20-brut-blast" -> {
            val n = when (id) { "14-wire-impact" -> 20; "14-card-deal" -> 8; "20-brut-deal" -> 10; "20-brut-blast" -> 4; else -> 12 }
            panels(n) { i,p ->
                val u = i*TAU/n + if (id == "20-brut-deal") 2*p else 0f
                val at = pt(reach*.85f*p*cos(u),.78f*p*sin(u))
                rotate(u*360/TAU, at) {
                    tile(at,if (n>10) .18f else .35f,if (n>10) .18f else .48f,if (i%2==0) color else tone)
                }
            }
            if (id=="14-wire-impact") drawCircle(color,r*.32f,pt(-reach*(1f-t),0f),style=s)
            if (id=="20-brut-blast") rays(12,beat)
        }
        "14-card-toss", "20-brut-flip", "20-brut-player", "20-brut-badge" -> {
            val toss = id=="14-card-toss"
            val at = pt(0f, if (toss) .54f-beat*1.12f else 0f)
            rotate(if (toss) 360f*t else 7f*sin(a), at) {
                val width = if (id == "20-brut-badge") 1f-.25f*beat else max(.06f,abs(cos(a/2)))
                scale(width,1f,at) {
                    tile(at,1.8f,if (id == "20-brut-flip") 1.18f-.48f*t else 1.14f)
                    if (id=="20-brut-player") badge(at,.48f) else segment(at-Offset(r*.54f,0f),at+Offset(r*.32f,0f),tone)
                }
            }
        }
        "14-cut-timeline", "14-layer-merge", "14-staff-to-layers", "20-brut-layers" -> {
            val n = if (id == "14-cut-timeline") 3 else 4
            panels(n) { i,p ->
                val j = i-(n-1)/2f
                val offset = if (id == "20-brut-layers") p else 1f-p
                val x = if (n == 3) j*reach*.62f else j*offset*.42f
                val y = j*offset*.45f
                val height = if (id == "14-staff-to-layers") .06f+p*.78f else .86f
                tile(pt(x,y),if (n == 3) reach*.58f else 1.27f,height,if (i==0) color else tone)
            }
        }
        "14-material-sweep" -> {
            drawCircle(tone,.88f*r,center,style=s)
            repeat(8) { i ->
                val x = ((t+i/8f)%1f-.5f)*1.68f
                val y = sqrt(.7744f-x*x)
                segment(pt(x,-y),pt(x,y),if (i%2==0) color else faint)
            }
        }
        "14-score-ball" -> {
            repeat(5) { i -> segment(pt(-reach,.18f+i*.14f),pt(reach,.18f+i*.14f),faint,.03f) }
            drawCircle(color,r*.14f,pt((t*2-1)*reach,.14f-abs(sin(a*6.5f))*.91f))
        }
        "14-toolkit-outro", "20-brut-wall-in", "20-brut-wall-out" -> {
            val width = when (id) { "14-toolkit-outro" -> 1f-.64f*t; "20-brut-wall-in" -> .3f+.67f*t; else -> .34f+.61f*beat }
            tile(center,reach*1.8f*width,1.62f*width)
            if (id=="20-brut-wall-out") segment(pt(0f,-t),pt(0f,t),tone)
            else badge(center,.61f*width)
        }
        "15-favorite", "15-stamp-check", "15-ticket", "15-star-rating" -> {
            when (id) {
                "15-ticket" -> {
                    tile(center,1.85f-.26f*beat,1f-.19f*beat)
                    repeat(4) { drawCircle(color,.051f*r,pt(.44f,-.3f+it*.2f)) }
                }
                "15-stamp-check" -> {
                    val at = pt(0f,-.7f*(1f-t))
                    drawCircle(color,.62f*r,at,style=s)
                    badge(at,.43f)
                }
                "15-star-rating" -> panels(5) { i,p ->
                    badge(pt((i-2)*reach*.38f,-.33f*sin(p*TAU*.5f)),.18f+.17f*p,p)
                }
                else -> badge(center,.58f+.28f*beat)
            }
        }
        "15-projector" -> {
            for (i in listOf(-1,1)) {
                val at = pt(i*.44f,-.32f)
                drawCircle(color,r*.39f,at,style=s)
                repeat(3) { drawCircle(tone,r*.08f,at+radial(a+it*TAU/3,r*.21f)) }
            }
            tile(pt(0f,.44f),1.56f,.52f,tone,true)
        }
        "15-pull-refresh" -> {
            val at = pt(0f,.82f*beat-.48f)
            segment(pt(0f,-.94f),at)
            tile(at,1.57f,.83f)
            badge(at,.39f)
        }
        "20-brut-poster", "20-brut-signal", "20-brut-words", "20-brut-scan", "20-brut-type", "20-brut-article" -> {
            val n = when (id) { "20-brut-words" -> 26; "20-brut-signal" -> 12; "20-brut-type" -> 7; else -> 5 }
            repeat(n) { i ->
                if (n >= 12) {
                    val x = ((i+.5f)/n*2-1)*reach
                    val h = .22f+.55f*abs(sin(i*.87f+a))
                    val y = if (n==26) sin(a+i)*.56f else 0f
                    tile(pt(x,y),reach*1.42f/n,h,if (i%2==0) color else tone,true)
                } else {
                    val y = when (id) {
                        "20-brut-poster" -> (((i+5-t*4)%5)-2f)*.33f
                        "20-brut-type" -> (i-3)*(.13f+.13f*t)
                        else -> (i-2)*.34f
                    }
                    val end = if (id=="20-brut-article") (t*2-1) else .82f-(i%3)*.17f
                    segment(pt(-.9f*reach,y),pt(end*reach,y),if (i%2==0) color else tone,if (i==0) .19f else .09f)
                }
            }
            if (id == "20-brut-scan") tile(pt(0f,1.8f*t-.9f),reach*2,.13f,color,true)
        }
        "20-brut-peel", "20-brut-triptych", "20-brut-facade", "20-brut-creative", "20-brut-services" -> {
            val n = when (id) { "20-brut-peel" -> 1; "20-brut-creative" -> 4; else -> 3 }
            panels(n) { i,p ->
                val x = ((i+.5f)/n*2-1)*reach
                val unfold = if (id=="20-brut-triptych") max(.06f,abs(cos(p*TAU/2))) else 1f
                val h = when (id) { "20-brut-services" -> .18f+p*1.35f; "20-brut-peel" -> 1.7f-1.46f*p; else -> 1.42f }
                val y = when (id) { "20-brut-creative" -> (1f-p)*.82f; "20-brut-facade" -> (1f-p)*if (i%2==0) .6f else -.6f; else -> .77f-h/2 }
                tile(pt(x,y),reach*1.7f/n*unfold,h,if (i%2==0) tone else color)
                if (id=="20-brut-peel") segment(pt(-reach,y-h/2),pt(reach,y-h/2),color,.17f)
            }
        }
        "20-brut-concrete", "20-brut-collision", "20-brut-press", "20-brut-table" -> {
            val n = if (id=="20-brut-concrete") 12 else 4
            val columns = if (n == 12) 4 else 2
            panels(n) { i,p ->
                val x = (i%columns-(columns-1)/2f)*.49f
                val y = .55f-i/columns*.5f
                val at = when (id) {
                    "20-brut-concrete" -> pt(x,y-1.46f*(1-p)*(1-p))
                    "20-brut-collision" -> pt(x+(1-p)*sign(x)*reach,y-.26f)
                    "20-brut-press" -> pt(x,y-.26f+.32f*sin(p*TAU))
                    else -> pt(x*(1+p*reach),y-.26f)
                }
                tile(at,.42f,.42f,if (i%2==0) color else tone,true)
                if (id=="20-brut-table") segment(at,at+Offset(r*p*.59f,0f),faint)
            }
        }
        "20-brut-window" -> {
            repeat(4) { i ->
                val k = (t+i*.25f)%1f
                tile(center,reach*k*2,1.92f*k,lerp(faint,color,k))
            }
            badge(center,.47f)
        }
        else -> badge(center,.8f)
    }
}

private fun lerpFloat(a: Float, b: Float, t: Float) = a + (b-a)*t
