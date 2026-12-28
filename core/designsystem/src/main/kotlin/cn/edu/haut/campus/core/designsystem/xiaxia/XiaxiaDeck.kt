package cn.edu.haut.campus.core.designsystem.xiaxia

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.DragInteraction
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
import androidx.compose.ui.draw.drawBehind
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
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first

/** 将可视卡片相对视口中心的距离归一化，保证不同宽度下的变形以中心为零点。 */
internal fun deckCardFocus(
    itemOffset: Int,
    itemSize: Int,
    viewportStart: Int,
    viewportEnd: Int
): Float {
    val viewportCenter = (viewportStart + viewportEnd) / 2f
    val viewportHalf = ((viewportEnd - viewportStart) / 2f).coerceAtLeast(1f)
    val itemCenter = itemOffset + itemSize / 2f
    return ((itemCenter - viewportCenter) / viewportHalf).coerceIn(-1.25f, 1.25f)
}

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
    var multiplePointers by remember { mutableStateOf(false) }
    LaunchedEffect(state, items, selected) {
        // 只有列表自己完成的拖动才能改变选择。新拖动会取消上一次等待，程序滚动不提交。
        state.interactionSource.interactions.collectLatest { interaction ->
            if (interaction !is DragInteraction.Stop || multiplePointers) return@collectLatest
            withFrameNanos { }
            snapshotFlow { state.isScrollInProgress }.first { !it }
            val layout = state.layoutInfo
            val center = (layout.viewportStartOffset + layout.viewportEndOffset) / 2f
            val nearest = layout.visibleItemsInfo.minByOrNull {
                abs(it.offset + it.size / 2f - center)
            }?.key as? String
            if (nearest != null && nearest != selected && nearest in items) action(nearest)
        }
    }
    LaunchedEffect(selected, items) {
        val index = items.indexOf(selected)
        // 滑到中央的卡片保持原位，点到边缘被裁掉的卡片时才滚动补齐。
        val layout = state.layoutInfo
        val visible = layout.visibleItemsInfo.any {
            it.key == selected && it.offset >= layout.viewportStartOffset &&
                it.offset + it.size <= layout.viewportEndOffset
        }
        if (index >= 0 && !visible) {
            if (quiet) state.scrollToItem(index) else state.animateScrollToItem(index)
        }
    }
    Text("横滑选择卡片，上拉或点按展开设置", style = MaterialTheme.typography.bodySmall)
    LazyRow(
        state = state,
        modifier = Modifier.fillMaxWidth().testTag("xiaxia_deck").pointerInput(items) {
            // 只记录多指手势，不抢占子项点按、上拉或列表的横滑事件。
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                multiplePointers = false
                do {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    if (event.changes.size > 1) multiplePointers = true
                } while (event.changes.any { it.pressed })
            }
        },
        contentPadding = PaddingValues(top = 32.dp, bottom = 8.dp, start = 4.dp, end = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        itemsIndexed(items, key = { _, id -> id }) { index, id ->
            val chosen = selected == id
            val scene = fx?.takeIf { it.issue == 23 }
            val phase = scene?.let { changePhase(it, chosen) }
            fun offset(): Float {
                val layout = state.layoutInfo
                val item = layout.visibleItemsInfo.firstOrNull { it.key == id } ?: return 0f
                return deckCardFocus(item.offset, item.size, layout.viewportStartOffset, layout.viewportEndOffset)
            }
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
                            if (scene != null) {
                                val x = offset()
                                when (scene.number) {
                                    1 -> { rotationZ = x*14; translationY += abs(x)*22.dp.toPx() }
                                    2 -> rotationY = -35*x
                                    3 -> alpha = 1f-(abs(x)*.32f).coerceAtMost(.28f)
                                    4 -> { rotationZ = x*5; scaleY = 1f-(abs(x)*.12f).coerceAtMost(.1f) }
                                    5 -> rotationY = 12*x
                                    6 -> rotationX = x*18
                                }
                            }
                        }
                        .clip(shape).background(Brush.linearGradient(colors))
                        .drawBehind {
                            if (scene != null && phase != null) drawDeckScene(scene, offset(), phase(), chosen)
                        }
                        .testTag("xiaxia_deck_$id")
                        .semantics { stateDescription = if (chosen) "已展开" else "已收起" }
                        .selectable(chosen, role = Role.Button) { action(if (chosen) null else id) }
                        .pointerInput(id, chosen) {
                            var distance = 0f
                            detectVerticalDragGestures(
                                onDragStart = { distance = 0f },
                                onDragEnd = {
                                    if (!multiplePointers && !chosen && distance < -20.dp.toPx()) action(id)
                                    if (!multiplePointers && chosen && distance > 20.dp.toPx()) action(null)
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
