package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion
import cn.edu.haut.campus.core.model.MotionSlot
import kotlin.math.abs

/** 墨晶卡槽用于挑选要编辑的真实首页卡片。拖动只改变选择，不触发排序或显隐。 */
@Composable
fun XiaxiaDeck(
    items: List<String>,
    title: (String) -> String,
    selected: String?,
    onSelect: (String?) -> Unit
) {
    val state = rememberLazyListState()
    val quiet = LocalReducedMotion.current
    val action by rememberUpdatedState(onSelect)
    val fx = activeEffect(MotionSlot.CARD)
    LaunchedEffect(selected, items) {
        val index = items.indexOf(selected)
        if (index >= 0) {
            if (quiet) state.scrollToItem(index) else state.animateScrollToItem(index)
        }
    }
    Text("横滑选择卡片，上拉或点按展开设置", style = MaterialTheme.typography.bodySmall)
    LazyRow(
        state = state,
        modifier = Modifier.fillMaxWidth().testTag("xiaxia_deck").pointerInput(items) {
            // LazyRow 负责真实滚动，松手后把视口中最接近中心的卡片设为选中项。
            // 观察使用 Initial pass，不消费事件，保留子项点按、上拉和无障碍操作。
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                var horizontal = false
                var vertical = false
                var cancelled = false
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.size != 1) {
                        cancelled = true
                        break
                    }
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    val delta = change.position - down.position
                    if (!change.pressed) {
                        if (horizontal && !cancelled) {
                            val viewportCenter = (state.layoutInfo.viewportStartOffset +
                                state.layoutInfo.viewportEndOffset) / 2
                            val centered = state.layoutInfo.visibleItemsInfo
                                .minByOrNull { item ->
                                    kotlin.math.abs(item.offset + item.size / 2 - viewportCenter)
                                }
                                ?.key as? String
                            centered?.let(action)
                        }
                        break
                    }
                    if (!horizontal && !vertical && delta.getDistance() > viewConfiguration.touchSlop) {
                        horizontal = kotlin.math.abs(delta.x) > kotlin.math.abs(delta.y)
                        vertical = !horizontal
                    }
                }
            }
        },
        contentPadding = PaddingValues(top = 32.dp, bottom = 8.dp, start = 4.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(items, key = { _, id -> id }) { index, id ->
            val chosen = selected == id
            val rise = animateDpAsState(
                if (chosen) 22.dp else 0.dp,
                if (quiet || fx == null) snap() else spring(.72f, 390f), label = "墨晶抽拉"
            )
            val shape = RoundedCornerShape(14.dp)
            val colors = if (chosen) listOf(Color(0xFF021D13), Color(0xFF006F38), Color(0xFF01341F))
                else listOf(Color(0xFFBFC2CB), Color(0xFFE4E3E8), Color(0xFFB8BAC1))
            val ink = if (chosen) Color.White else Color(0xFF14171B)
            Box(Modifier.width(128.dp), contentAlignment = Alignment.BottomCenter) {
                Box(Modifier.fillMaxWidth().height(50.dp).background(Color(0xFF048841), shape))
                Column(
                    Modifier.fillMaxWidth().heightIn(min = 116.dp)
                        .graphicsLayer {
                            translationY = -rise.value.toPx()
                            if (fx?.issue == 23 && !quiet) {
                                val layout = state.layoutInfo
                                val current = layout.visibleItemsInfo.firstOrNull { it.key == id }
                                if (current != null) {
                                    val x = (current.offset + current.size*.5f)/layout.viewportEndOffset.coerceAtLeast(1)-.5f
                                    when (fx.number) {
                                        1 -> { rotationZ = x*14; translationY += abs(x)*22.dp.toPx() }
                                        2 -> rotationY = -35*x
                                        3 -> alpha = 1f-(abs(x)*.32f).coerceAtMost(.28f)
                                        4 -> { rotationZ = x*5; scaleY = 1f-(abs(x)*.12f).coerceAtMost(.1f) }
                                        5 -> rotationY = 12*x
                                        6 -> rotationX = x*18
                                    }
                                }
                            }
                        }
                        .clip(shape).background(Brush.linearGradient(colors))
                        .testTag("xiaxia_deck_$id")
                        .semantics { stateDescription = if (chosen) "已展开" else "已收起" }
                        .selectable(chosen, role = Role.Button) { action(if (chosen) null else id) }
                        .pointerInput(id, chosen) {
                            var distance = 0f
                            detectVerticalDragGestures(
                                onDragStart = { distance = 0f },
                                onDragEnd = {
                                    if (distance < -20.dp.toPx()) action(id)
                                    if (chosen && distance > 20.dp.toPx()) action(null)
                                }
                            ) { _, amount -> distance += amount }
                        }.padding(12.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    XiaxiaNumber(index + 1, color = ink, style = MaterialTheme.typography.headlineMedium, minDigits = 2)
                    Text(title(id), color = ink, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}
