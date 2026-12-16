package cn.edu.haut.campus.feature.map.replay

import cn.edu.haut.campus.core.model.Building
import cn.edu.haut.campus.core.timeline.EventStatus
import cn.edu.haut.campus.core.timeline.TimelineKind
import java.time.LocalDate

/**
 * 一日回放的输入事件：从 TimelineEvent 提取的最小时间/地点证据。
 *
 * 时间是校区本地「分钟-of-day」（0..1439+，跨午夜事件可超过 1440）；
 * [timeOnly] 只列入提醒。已定位的办事步骤即使没有结束时间，也保留到访锚点，不推测停留时长。
 */
internal data class DayReplayStopInput(
    val eventId: String,
    val kind: TimelineKind,
    val title: String,
    val startMinute: Int,
    val endMinute: Int?,
    val rawRoom: String?,
    val buildingIdHint: String?,
    val status: EventStatus,
    val campusIdHint: String? = null,
    val timeOnly: Boolean = kind == TimelineKind.OPPORTUNITY_MILESTONE || kind == TimelineKind.TASK_DUE
) {
    init {
        require(startMinute in 0..2879) { "事件开始分钟越界: " + startMinute }
        if (endMinute != null) {
            require(endMinute > startMinute) { "事件结束必须晚于开始" }
        }
    }
}

/** 一个按时间排序后的回放停靠点；[building] 为 null 表示地点证据不足，诚实降级。 */
internal data class DayReplayStop(
    val eventId: String,
    val kind: TimelineKind,
    val title: String,
    val startMinute: Int,
    val endMinute: Int?,
    val rawRoom: String?,
    val building: Building?,
    val status: EventStatus
) {
    val endOrFallback: Int get() = endMinute ?: startMinute
}

/** 相邻两个停靠点之间步行衔接的状态。 */
internal enum class DayReplayLegStatus {
    /** 同楼/同位置，不产生通勤。 */
    SAME_BUILDING,

    /** 同校区可步行，带距离与分钟估计。 */
    WALK,

    /** 跨校区：计入跨楼次数，但普通步行不可达，不累计步行分钟。 */
    CROSS_CAMPUS,

    /** 至少一端地点未解析，无法估计。 */
    UNRESOLVED
}

/**
 * 相邻停靠点之间的一段通勤。
 *
 * [waypoints] 是 WGS-84 折线（含起止点），供回放插值与地图绘制；
 * 只有 [DayReplayLegStatus.WALK] 才有可信的 [distanceMeters]/[minutes]/[waypoints]。
 */
internal data class DayReplayLeg(
    val fromStopIndex: Int,
    val toStopIndex: Int,
    val status: DayReplayLegStatus,
    val distanceMeters: Int?,
    val minutes: Int?,
    val waypoints: List<Pair<Double, Double>>
)

/** 一套课表一天的通勤统计；不可达与未解析的段分开计数，绝不静默并入步行估计。 */
internal data class DayReplayCommuteStats(
    val walkMeters: Int,
    val walkMinutes: Int,
    val buildingCrossings: Int,
    val walkLegs: Int,
    val crossCampusLegs: Int,
    val unresolvedLegs: Int
) {
    companion object {
        val ZERO = DayReplayCommuteStats(0, 0, 0, 0, 0, 0)
    }
}

/** 一套课表（或一个日期）的完整一日回放计划。 */
internal data class DayReplayPlan(
    val label: String,
    val date: LocalDate,
    val stops: List<DayReplayStop>,
    val legs: List<DayReplayLeg>,
    val stats: DayReplayCommuteStats,
    val reminders: List<DayReplayStopInput> = emptyList()
) {
    val unresolvedStopCount: Int get() = stops.count { it.building == null }

    /** 回放时间轴范围；没有事件时退化为 8:00–18:00 的展示窗口。 */
    val timelineStartMinute: Int get() = stops.minOfOrNull { it.startMinute } ?: 8 * 60
    val timelineEndMinute: Int get() = stops.maxOfOrNull { it.endOrFallback } ?: 18 * 60
}

/** 两套课表同一天/同星期模式的通勤对比结果。 */
internal data class DayReplayComparison(
    val primary: DayReplayPlan,
    val alternate: DayReplayPlan
) {
    val deltaMeters: Int get() = alternate.stats.walkMeters - primary.stats.walkMeters
    val deltaMinutes: Int get() = alternate.stats.walkMinutes - primary.stats.walkMinutes
    val deltaCrossings: Int get() = alternate.stats.buildingCrossings - primary.stats.buildingCrossings
}

/** 回放游标所处的阶段。 */
internal enum class DayReplayPhase {
    /** 当天没有可回放事件。 */
    EMPTY,

    /** 首个事件开始前。 */
    BEFORE_FIRST,

    /** 处于某个事件的时间窗内。 */
    IN_EVENT,

    /** 两段事件之间，正在沿步行路径移动。 */
    WALKING,

    /** 两段事件之间的空闲停留（等待下一事件或无需步行）。 */
    FREE_GAP,

    /** 最后一个事件结束之后。 */
    AFTER_LAST
}

/**
 * 某一分钟游标对应的回放位置快照。
 *
 * [latitude]/[longitude] 为 WGS-84；地点证据不足时为 null，UI 只更新文案不移动标记。
 * [stopIndex] 在 IN_EVENT 时是当前事件下标，WALKING/FREE_GAP 时是即将到达的下一事件下标。
 */
internal data class DayReplayPlaybackPosition(
    val phase: DayReplayPhase,
    val minute: Float,
    val latitude: Double?,
    val longitude: Double?,
    val stopIndex: Int?,
    val legIndex: Int?,
    val legProgress: Float?
)
