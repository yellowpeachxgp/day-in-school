package cn.edu.haut.campus.feature.map.replay

import cn.edu.haut.campus.core.model.Building
import java.time.LocalDate

/**
 * 一日回放不可变渲染快照。
 *
 * 快照只含渲染所需字段：事件流未到达时 [loading] 为 true 且 plan 为 null；
 * [playback] 由装配层按 [cursorMinute] 预先算好，UI 不做时间插值逻辑。
 */
internal data class DayReplayUiState(
    val loading: Boolean,
    val primaryDate: LocalDate,
    val alternateEnabled: Boolean,
    val alternateDate: LocalDate,
    val primaryPlan: DayReplayPlan?,
    val alternatePlan: DayReplayPlan?,
    val comparison: DayReplayComparison?,
    val cursorMinute: Float,
    val playing: Boolean,
    val speedMinutesPerSecond: Float,
    val playback: DayReplayPlaybackPosition,
    val buildingPoolReady: Boolean,
    /** 底图渲染用楼宇池（含未参与的楼宇，保证地图上下文完整）；只读快照。 */
    val mapBuildings: List<Building> = emptyList(),
    val comparisonOnly: Boolean = false
) {
    val timelineStartMinute: Int get() = primaryPlan?.timelineStartMinute ?: 8 * 60
    val timelineEndMinute: Int get() = primaryPlan?.timelineEndMinute ?: 18 * 60
}

/** 对比日的快捷选择。 */
internal enum class DayReplayAlternateQuick(val label: String, val dayOffset: Long) {
    PREVIOUS_DAY("前一天", -1),
    NEXT_DAY("后一天", 1),
    PREVIOUS_WEEK("上周同星期", -7),
    NEXT_WEEK("下周同星期", 7)
}

/** 一日回放用户意图；UI 只发送动作，不直接写 Repository 或触碰平台 API。 */
internal sealed interface DayReplayUiAction {
    data object Close : DayReplayUiAction
    data object TogglePlay : DayReplayUiAction
    data object StepForward : DayReplayUiAction
    data object StepBackward : DayReplayUiAction
    data object CycleSpeed : DayReplayUiAction
    data class SeekTo(val minute: Float) : DayReplayUiAction
    data class ShiftPrimaryDay(val deltaDays: Long) : DayReplayUiAction
    data class ShiftAlternateDay(val deltaDays: Long) : DayReplayUiAction
    data object ToggleAlternate : DayReplayUiAction
    data class ApplyAlternateQuick(val quick: DayReplayAlternateQuick) : DayReplayUiAction
}

/** Route 使用的装配结果。 */
internal data class DayReplayAssembly(
    val state: DayReplayUiState,
    val onAction: (DayReplayUiAction) -> Unit
)
