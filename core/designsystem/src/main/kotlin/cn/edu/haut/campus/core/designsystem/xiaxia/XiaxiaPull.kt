package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.pulltorefresh.pullToRefresh
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion
import cn.edu.haut.campus.core.model.MotionSlot
import kotlin.math.sin

/** 只给公开目录的手动刷新提供手势入口，原页面负责并发保护和错误提示。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun XiaxiaRefreshColumn(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier,
    verticalArrangement: Arrangement.Vertical,
    content: @Composable ColumnScope.() -> Unit
) {
    val fx = LocalXiaxia.current.effect(MotionSlot.REFRESH)
    if (fx == null) {
        Column(modifier, verticalArrangement, content = content)
        return
    }
    val state = rememberPullToRefreshState()
    val reduced = LocalReducedMotion.current
    val surface = MaterialTheme.colorScheme.surface
    val primary = MaterialTheme.colorScheme.primary
    Box(Modifier.fillMaxSize().pullToRefresh(refreshing, state, onRefresh = { if (!refreshing) onRefresh() })) {
        Column(modifier, verticalArrangement, content = content)
        if (state.distanceFraction > 0f || refreshing) {
            Canvas(Modifier.align(Alignment.TopCenter).size(56.dp)
                .semantics { contentDescription = if (refreshing) "正在刷新" else "下拉刷新" }
                .graphicsLayer {
                    translationY = if (reduced) 0f else size.height * (state.distanceFraction.coerceIn(0f,1.4f) - 1f)
                }) {
                val t = if (reduced) 1f else state.distanceFraction.coerceIn(0f,1f)
                val r = size.minDimension*.42f
                val ink = fx.tint(primary)
                drawCircle(surface, r)
                drawArc(ink, -90f, 360f*t, false, style = Stroke(2.dp.toPx()))
                when (fx.id) {
                    "36-pull-duck" -> {
                        drawCircle(ink, r*.29f, center+Offset(0f,-r*.4f*t))
                        drawCircle(primary, r*.07f, center+Offset(r*.1f,-r*.43f*t))
                        drawCircle(primary, r*.12f, center+Offset(r*.32f,-r*.3f*t))
                    }
                    "36-pull-lamp", "36-pull-cat" -> drawLine(primary, Offset(center.x,0f), center, 1.dp.toPx())
                    "36-pull-rainbow" -> repeat(3) {
                        drawArc(ink.copy(.25f + it*.18f), 180f, t*180f, false,
                            Offset(it*3.dp.toPx(),it*3.dp.toPx()), size*.8f, style = Stroke(2.dp.toPx()))
                    }
                }
                val offset = if (fx.id == "36-pull-duck") r*.3f else sin(t*TAU)*r*.18f
                drawMark(fx, center+Offset(0f,offset), r*.65f, t, ink)
            }
        }
    }
}
