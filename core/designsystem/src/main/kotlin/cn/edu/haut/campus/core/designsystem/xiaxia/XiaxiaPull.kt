package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion
import cn.edu.haut.campus.core.model.MotionSlot
import cn.edu.haut.campus.core.model.XiaxiaEffect

/** 每次手动操作结束产生一个新回执。自动同步、触摸取消和离开页面都不会产生成功标记。 */
class XiaxiaRefreshResult(val success: Boolean)

/** 仅接收子列表到顶后未消耗的手指位移。回推时先收回指示器，再把其余位移交给列表。 */
private class PullConnection(val threshold: Float) : NestedScrollConnection {
    var tracking = false
    var pixels by mutableFloatStateOf(0f)
    val fraction get() = pixels / threshold

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (!tracking || source != NestedScrollSource.UserInput || available.y >= 0) return Offset.Zero
        val delta = maxOf(-pixels, available.y)
        pixels += delta
        return Offset(0f, delta)
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        if (!tracking || source != NestedScrollSource.UserInput || available.y <= 0) return Offset.Zero
        pixels += available.y
        return Offset(0f, available.y)
    }
}

@Composable
fun XiaxiaRefreshColumn(
    refreshing: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier,
    verticalArrangement: Arrangement.Vertical,
    result: XiaxiaRefreshResult? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val fx = LocalXiaxia.current.effect(MotionSlot.REFRESH)
    if (fx == null) {
        Column(modifier, verticalArrangement, content = content)
        return
    }
    val threshold = with(LocalDensity.current) { 128.dp.toPx() }
    val pull = remember(fx, threshold) { PullConnection(threshold) }
    val refresh by rememberUpdatedState(onRefresh)
    val gesture = Modifier.nestedScroll(pull).pointerInput(pull, refreshing) {
        if (refreshing) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            pull.tracking = true
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.singleOrNull() ?: break
                    if (change.id != down.id) break
                    if (!change.pressed) {
                        // 取消与多指切换不能当松手。惯性滚动也不负责提交。
                        if (change.changedToUp() && pull.fraction >= 1f) refresh()
                        break
                    }
                }
            } finally {
                pull.tracking = false
                pull.pixels = 0f
            }
        }
    }
    Box(Modifier.fillMaxSize().then(gesture)) {
        Column(modifier, verticalArrangement, content = content)
        PullIndicator(fx, pull, refreshing, result, Modifier.align(Alignment.TopCenter))
    }
}

@Composable
private fun PullIndicator(
    fx: XiaxiaEffect, pull: PullConnection, refreshing: Boolean, result: XiaxiaRefreshResult?, modifier: Modifier
) {
    val quiet = LocalReducedMotion.current
    val scheme = MaterialTheme.colorScheme
    val distance = pull.fraction.coerceIn(0f, 1.3f)
    val dragging = distance > 0f
    val home = animateFloatAsState(
        if (refreshing) 1f else distance,
        if (refreshing || dragging || quiet) snap() else tween(210), label = "下拉回位"
    )
    val finish = remember(pull, quiet) { Animatable(0f) }
    var previous by remember(pull, quiet) { mutableStateOf(result) }
    LaunchedEffect(result, refreshing, dragging, quiet) {
        val completed = previous !== result
        previous = result
        finish.snapTo(0f)
        if (completed && result != null && !quiet && !refreshing && !dragging) {
            finish.snapTo(1f)
            finish.animateTo(0f, tween(260, delayMillis = 240))
        }
    }
    val completed = !refreshing && !dragging && finish.value > 0f && result != null
    if (!refreshing && !dragging && !completed && (quiet || home.value <= 0f)) return
    val phase = if (refreshing && !quiet) {
        rememberInfiniteTransition(label = "刷新进行中").animateFloat(
            0f, 1f, infiniteRepeatable(tween(1200, easing = LinearEasing)), label = "刷新循环"
        )
    } else null
    val armed = distance >= 1f
    val label = when {
        refreshing -> "正在刷新"
        completed -> if (result?.success == true) "刷新完成" else "刷新失败"
        armed -> "松手刷新"
        dragging -> "继续下拉"
        else -> null
    }
    Canvas(modifier.size(68.dp).testTag("xiaxia_refresh_indicator")
        .semantics {
            if (label != null) {
                contentDescription = label
                liveRegion = LiveRegionMode.Polite
            }
        }.graphicsLayer {
            if (!quiet) {
                val show = when {
                    refreshing -> 1f
                    dragging -> distance
                    completed -> finish.value
                    else -> home.value
                }
                translationY = size.height * (show - 1f) * .72f
                alpha = (show*2f).coerceIn(0f,1f)
            }
        }) {
        val pullAmount = when {
            refreshing || completed || armed -> 1f
            quiet -> .42f
            dragging -> distance
            else -> home.value.coerceIn(0f,1f)
        }
        drawPullScene(fx, pullAmount, refreshing, phase?.value ?: .28f, scheme,
            if (completed) result?.success else null)
    }
}
