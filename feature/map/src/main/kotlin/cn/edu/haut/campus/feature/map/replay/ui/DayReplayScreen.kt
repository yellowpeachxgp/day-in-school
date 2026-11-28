package cn.edu.haut.campus.feature.map.replay.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachTopBar
import cn.edu.haut.campus.core.location.CampusMapNavigator
import cn.edu.haut.campus.core.model.Building
import cn.edu.haut.campus.feature.map.replay.DayReplayAlternateQuick
import cn.edu.haut.campus.feature.map.replay.DayReplayLeg
import cn.edu.haut.campus.feature.map.replay.DayReplayLegStatus
import cn.edu.haut.campus.feature.map.replay.DayReplayPhase
import cn.edu.haut.campus.feature.map.replay.DayReplayPlan
import cn.edu.haut.campus.feature.map.replay.DayReplayPlaybackPosition
import cn.edu.haut.campus.feature.map.replay.DayReplayStop
import cn.edu.haut.campus.feature.map.replay.DayReplayUiAction
import cn.edu.haut.campus.feature.map.replay.DayReplayUiState
import cn.edu.haut.campus.feature.map.ui.map.RealCampusTileMap
import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min

/** 分钟-of-day → HH:mm 展示。 */
internal fun formatReplayMinute(minute: Int): String {
    val clamped = minute.coerceIn(0, 2879)
    val hour = (clamped / 60) % 24
    return "%02d:%02d".format(hour, clamped % 60)
}

internal fun formatReplayMinute(minute: Float): String = formatReplayMinute(minute.toInt())

/** 由回放计划推导初始地图视野（WGS-84 均值中心；无停靠点回落莲花街中心）。 */
internal fun initialReplayViewportWgs(plan: DayReplayPlan?): Pair<Double, Double> {
    val points = plan?.stops?.mapNotNull { it.building }.orEmpty()
    if (points.isEmpty()) {
        return CampusMapNavigator.CAMPUS_CENTER_LAT to CampusMapNavigator.CAMPUS_CENTER_LNG
    }
    val lat = points.map { it.latitude }.average()
    val lon = points.map { it.longitude }.average()
    return lat to lon
}

internal fun playbackStatusText(playback: DayReplayPlaybackPosition, plan: DayReplayPlan?): String {
    if (plan == null) return "时间流加载中…"
    fun stopAt(index: Int?): DayReplayStop? = index?.let { plan.stops.getOrNull(it) }
    return when (playback.phase) {
        DayReplayPhase.EMPTY -> "这一天没有可回放的事件"
        DayReplayPhase.BEFORE_FIRST -> {
            val first = plan.stops.firstOrNull()
            if (first == null) "这一天没有可回放的事件" else "尚未开始 · 首个事件 " + formatReplayMinute(first.startMinute) + " " + first.title
        }
        DayReplayPhase.IN_EVENT -> {
            val stop = stopAt(playback.stopIndex)
            if (stop == null) {
                "事件中"
            } else {
                val place = stop.building?.shortName ?: "地点未解析"
                "正在：" + stop.title + " · " + place
            }
        }
        DayReplayPhase.WALKING -> {
            val next = stopAt(playback.stopIndex)
            val target = next?.building?.shortName ?: next?.title ?: "下一站"
            "步行前往 " + target
        }
        DayReplayPhase.FREE_GAP -> {
            val next = stopAt(playback.stopIndex)
            if (next != null) "空闲 · 下一事件 " + formatReplayMinute(next.startMinute) + " " + next.title else "空闲"
        }
        DayReplayPhase.AFTER_LAST -> "今日回放结束"
    }
}

/**
 * 一日回放骨架屏：现有 2.5D 底图 + 路线覆盖层 + 播放控制 + 两套课表通勤对比。
 *
 * 骨架阶段不追求完美动画：游标按固定速度步进、可暂停/步进/拖动；
 * 状态矩阵（加载/空/未解析/跨校区/对比）由 PreviewFixtures 与截图基线覆盖。
 */
@Composable
internal fun DayReplayScreen(
    state: DayReplayUiState,
    onAction: (DayReplayUiAction) -> Unit,
    onClose: () -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        XPeachTopBar(
            title = "一日回放",
            subtitle = state.primaryDate.toString() + " · 2.5D 底图时间流",
            navigationIcon = {
                TextButton(onClick = onClose) {
                    Text("‹ 返回", color = XPeachTheme.readablePrimary, fontWeight = FontWeight.SemiBold)
                }
            }
        )
        if (state.loading) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("正在读取时间流…", style = MaterialTheme.typography.bodySmall)
                }
            }
            return@Column
        }

        // 1. 地图区：现有 2.5D 底图 + 透明回放覆盖层
        DayReplayMapArea(state = state, modifier = Modifier.fillMaxWidth().weight(1f))

        // 2. 控制与信息面板（可滚动）
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 380.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            DayReplayPlaybackControls(state = state, onAction = onAction)
            DayReplayDateSection(state = state, onAction = onAction)
            DayReplayStatsSection(state = state)
            DayReplayStopsSection(state = state)
            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun DayReplayMapArea(state: DayReplayUiState, modifier: Modifier = Modifier) {
    val initialWgs = remember(state.primaryDate) { initialReplayViewportWgs(state.primaryPlan) }
    val initialGcj = remember(initialWgs) { CampusMapNavigator.wgs84ToGcj02(initialWgs.first, initialWgs.second) }
    var centerLatGcj by remember(state.primaryDate) { mutableStateOf(initialGcj.first) }
    var centerLonGcj by remember(state.primaryDate) { mutableStateOf(initialGcj.second) }
    var zoom by remember(state.primaryDate) { mutableFloatStateOf(15.9f) }

    Box(modifier = modifier) {
        RealCampusTileMap(
            buildings = state.mapBuildings,
            selectedBuilding = null,
            userLocation = null,
            deviceHeadingDegrees = null,
            navigationPlan = null,
            centerLatGcj = centerLatGcj,
            centerLonGcj = centerLonGcj,
            zoom = zoom,
            gisDataset = null,
            onViewportChange = { lat, lon, z ->
                centerLatGcj = lat
                centerLonGcj = lon
                zoom = z
            },
            onSelectBuilding = {}
        )
        DayReplayRouteOverlay(
            data = DayReplayOverlayData(
                primaryPlan = state.primaryPlan,
                alternatePlan = state.alternatePlan,
                playback = state.playback
            ),
            centerLatGcj = centerLatGcj,
            centerLonGcj = centerLonGcj,
            zoom = zoom
        )
        // 顶部状态条：不遮挡手势，只读
        XPeachCard(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = playbackStatusText(state.playback, state.primaryPlan),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                XPeachStatusBadge(text = formatReplayMinute(state.cursorMinute))
            }
        }
    }
}

@Composable
private fun DayReplayPlaybackControls(state: DayReplayUiState, onAction: (DayReplayUiAction) -> Unit) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = { onAction(DayReplayUiAction.StepBackward) }) {
                    Text("‹ 上一站")
                }
                Button(
                    onClick = { onAction(DayReplayUiAction.TogglePlay) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (state.playing) "⏸ 暂停" else "▶ 播放")
                }
                OutlinedButton(onClick = { onAction(DayReplayUiAction.StepForward) }) {
                    Text("下一站 ›")
                }
                TextButton(onClick = { onAction(DayReplayUiAction.CycleSpeed) }) {
                    Text("×" + state.speedMinutesPerSecond.toInt())
                }
            }
            val start = state.timelineStartMinute.toFloat()
            val end = max(state.timelineEndMinute.toFloat(), start + 1f)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(formatReplayMinute(start.toInt()), style = MaterialTheme.typography.labelSmall)
                Slider(
                    value = state.cursorMinute.coerceIn(start, end),
                    onValueChange = { onAction(DayReplayUiAction.SeekTo(it)) },
                    valueRange = start..end,
                    modifier = Modifier.weight(1f)
                )
                Text(formatReplayMinute(end.toInt()), style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun DayReplayDateSection(state: DayReplayUiState, onAction: (DayReplayUiAction) -> Unit) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("回放日期", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onAction(DayReplayUiAction.ShiftPrimaryDay(-1)) }) { Text("‹") }
                    Text(state.primaryDate.toString(), style = MaterialTheme.typography.labelLarge)
                    TextButton(onClick = { onAction(DayReplayUiAction.ShiftPrimaryDay(1)) }) { Text("›") }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("课表对比", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                XPeachFilterPill(
                    label = if (state.alternateEnabled) "已开启" else "已关闭",
                    selected = state.alternateEnabled,
                    onClick = { onAction(DayReplayUiAction.ToggleAlternate) },
                    compact = true
                )
            }
            if (state.alternateEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("对比日期", style = MaterialTheme.typography.labelMedium)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = { onAction(DayReplayUiAction.ShiftAlternateDay(-1)) }) { Text("‹") }
                        Text(state.alternateDate.toString(), style = MaterialTheme.typography.labelLarge)
                        TextButton(onClick = { onAction(DayReplayUiAction.ShiftAlternateDay(1)) }) { Text("›") }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    DayReplayAlternateQuick.entries.forEach { quick ->
                        XPeachFilterPill(
                            label = quick.label,
                            selected = state.alternateDate == state.primaryDate.plusDays(quick.dayOffset),
                            onClick = { onAction(DayReplayUiAction.ApplyAlternateQuick(quick)) },
                            compact = true
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DayReplayStatsSection(state: DayReplayUiState) {
    val primary = state.primaryPlan ?: return
    val alternate = state.alternatePlan
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("通勤统计（估算）", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            DayReplayStatsRow(label = "", primary = "当前", alternate = if (alternate != null) "对比" else null)
            DayReplayStatsRow(
                label = "步行距离",
                primary = formatMeters(primary.stats.walkMeters),
                alternate = alternate?.let { formatMeters(it.stats.walkMeters) },
                delta = state.comparison?.let { formatSignedMeters(it.deltaMeters) }
            )
            DayReplayStatsRow(
                label = "通勤时间",
                primary = primary.stats.walkMinutes.toString() + " 分钟",
                alternate = alternate?.let { it.stats.walkMinutes.toString() + " 分钟" },
                delta = state.comparison?.let { formatSignedMinutes(it.deltaMinutes) }
            )
            DayReplayStatsRow(
                label = "跨楼次数",
                primary = primary.stats.buildingCrossings.toString() + " 次",
                alternate = alternate?.let { it.stats.buildingCrossings.toString() + " 次" },
                delta = state.comparison?.let { formatSignedCount(it.deltaCrossings) }
            )
            val caveats = buildList {
                if (primary.stats.crossCampusLegs > 0) add("含 " + primary.stats.crossCampusLegs + " 段跨校区衔接（不计入步行估计）")
                if (primary.stats.unresolvedLegs > 0) add(primary.stats.unresolvedLegs.toString() + " 段地点未解析")
                if (primary.unresolvedStopCount > 0) add(primary.unresolvedStopCount.toString() + " 个事件地点未解析")
            }
            caveats.forEach { hint ->
                Text(hint, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (alternate == null) {
                Text(
                    "开启「课表对比」后展示两套课表的步行距离、跨楼次数与通勤时间差异",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun DayReplayStatsRow(label: String, primary: String, alternate: String?, delta: String? = null) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1.2f))
        Text(primary, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
        if (alternate != null) {
            Text(alternate, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
        }
        if (delta != null) {
            Text(
                delta,
                style = MaterialTheme.typography.labelSmall,
                color = XPeachTheme.readablePrimary,
                modifier = Modifier.weight(0.8f)
            )
        }
    }
}

@Composable
private fun DayReplayStopsSection(state: DayReplayUiState) {
    val plan = state.primaryPlan ?: return
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("当日时间流", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            if (plan.stops.isEmpty()) {
                Text(
                    "这一天没有课程、考试或日程事件",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            plan.stops.forEachIndexed { index, stop ->
                DayReplayStopRow(stop = stop)
                plan.legs.firstOrNull { it.fromStopIndex == index }?.let { leg ->
                    DayReplayLegRow(leg = leg)
                }
            }
        }
    }
}

@Composable
private fun DayReplayStopRow(stop: DayReplayStop) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        val timeRange = if (stop.endMinute != null) {
            formatReplayMinute(stop.startMinute) + "–" + formatReplayMinute(stop.endMinute)
        } else {
            formatReplayMinute(stop.startMinute)
        }
        Text(
            timeRange,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(86.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                stop.title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val place = stop.building?.let { it.shortName + (stop.rawRoom?.let { room -> " · $room" } ?: "") }
            Text(
                place ?: (stop.rawRoom?.let { "地点未解析 · $it" } ?: "地点未解析"),
                style = MaterialTheme.typography.labelSmall,
                color = if (stop.building == null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (stop.building != null) {
            XPeachStatusDotText(text = stop.kind.name, dotColor = XPeachTheme.readablePrimary)
        }
    }
}

@Composable
private fun DayReplayLegRow(leg: DayReplayLeg) {
    val text = when (leg.status) {
        DayReplayLegStatus.WALK -> "↓ 步行约 " + (leg.minutes ?: 0) + " 分钟 · " + formatMeters(leg.distanceMeters ?: 0)
        DayReplayLegStatus.SAME_BUILDING -> "↓ 同楼换乘"
        DayReplayLegStatus.CROSS_CAMPUS -> "↓ 跨校区衔接（步行不可达，未计入估计）"
        DayReplayLegStatus.UNRESOLVED -> "↓ 地点未解析，无法估计通勤"
    }
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = if (leg.status == DayReplayLegStatus.WALK) XPeachTheme.readablePrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 86.dp, top = 1.dp, bottom = 3.dp)
    )
}

internal fun formatMeters(meters: Int): String = when {
    meters >= 1000 -> "%.1f".format(meters / 1000.0) + " 公里"
    else -> meters.toString() + " 米"
}

internal fun formatSignedMeters(delta: Int): String = when {
    delta == 0 -> "±0"
    delta > 0 -> "+" + formatMeters(delta)
    else -> "-" + formatMeters(-delta)
}

internal fun formatSignedMinutes(delta: Int): String = when {
    delta == 0 -> "±0"
    delta > 0 -> "+" + delta + " 分钟"
    else -> delta.toString() + " 分钟"
}

internal fun formatSignedCount(delta: Int): String = when {
    delta == 0 -> "±0"
    delta > 0 -> "+" + delta + " 次"
    else -> delta.toString() + " 次"
}

@Suppress("unused")
private fun viewportSpanZoom(plan: DayReplayPlan?, buildings: List<Building>): Float {
    val points = plan?.stops?.mapNotNull { it.building }.orEmpty().ifEmpty { buildings }
    if (points.size < 2) return 16.2f
    val latSpan = (points.maxOf { it.latitude } - points.minOf { it.latitude })
    val lonSpan = (points.maxOf { it.longitude } - points.minOf { it.longitude })
    val span = max(latSpan, lonSpan)
    return when {
        span > 0.01 -> 14.8f
        span > 0.005 -> 15.5f
        span > 0.002 -> 16.0f
        else -> 16.4f
    }.let { min(it, 16.5f) }
}
