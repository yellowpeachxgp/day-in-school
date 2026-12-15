package cn.edu.haut.campus.feature.map.simulation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.location.GisCampusVectorDataset
import cn.edu.haut.campus.feature.map.replay.DayReplayUiAction
import cn.edu.haut.campus.feature.map.replay.DayReplayUiState
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SimulationChoices(content: @Composable () -> Unit) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) { content() }
}

@Composable
internal fun Option(text: String, selected: Boolean, tag: String? = null, choose: () -> Unit) {
    val modifier = Modifier.heightIn(min = TouchTargetTokens.MinInteractive)
    XPeachFilterPill(label = text, selected = selected, onClick = choose,
        modifier = tag?.let { modifier.testTag(it) } ?: modifier)
}

private val timeFormat = DateTimeFormatter.ofPattern("HH:mm")
internal fun minuteLabel(minute: Int): String =
    (if (minute >= 1440) "次日 " else "") + LocalTime.MIDNIGHT.plusMinutes(minute.toLong()).format(timeFormat)

/** 只在用户主动展开后建立情景。独立通勤不创建三维场景、播放任务或任何额外的数据订阅。 */
@Composable
internal fun SimulationPanel(
    state: DayReplayUiState,
    comparisonOnly: Boolean,
    onAction: (DayReplayUiAction) -> Unit,
    dataset: GisCampusVectorDataset? = null,
) {
    var expanded by remember(comparisonOnly) { mutableStateOf(false) }
    CampusOutlinedButton(
        label = when {
            expanded -> "收起并清除本次模拟"
            comparisonOnly -> "对比转场风险"
            else -> "试排课表与路线预演"
        },
        onClick = { expanded = !expanded },
        modifier = Modifier.fillMaxWidth().testTag("simulation_toggle")
    )
    if (!expanded) return
    val primary = state.primaryPlan
    if (primary == null) {
        Text("等待当天日程，暂不估算。")
        return
    }
    val district = remember { DistrictDirectory() }
    var scenario by remember { mutableStateOf(WalkScenario()) }
    var scene by remember { mutableStateOf(false) }
    var guiding by remember { mutableStateOf(false) }
    var showOptions by remember { mutableStateOf(false) }
    val router = remember(scenario) { DistrictRouter(scenario) }
    val day = remember(primary, router) { router.simulate(primary.stops, district::level) }
    Column(Modifier.fillMaxWidth().testTag("simulation_body"), verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)) {
        Text("模拟 · 莲花街南门至教学区、图书馆", style = MaterialTheme.typography.titleMedium)
        Text("校内步行路网节选 · 资料修订 ${TeachingDistrict.sourceDate} · 底本 ${TeachingDistrict.sourceRevision}。" +
            "仅估算已匹配的入口之间的步行，路况和开放情况未经现场核实。")
        SimulationChoices {
            Option("情景参数", showOptions) { showOptions = !showOptions }
            if (!comparisonOnly) {
                Option("三维片区", scene) { scene = !scene }
                Option("引导路线", guiding) { guiding = !guiding }
            }
        }
        Text("假设${if (scenario.rain) "雨天" else "常速"}每分钟 ${scenario.speed} 米，每次换场另留 ${scenario.reserve} 分钟。" +
            "未估算楼内行走、等车和实时人流。")
        scenario.closedRoad?.let { Text("模拟施工 · $it") }
        scenario.closedEntry?.let { Text("模拟关闭 · " + TeachingDistrict.points.getValue(it).name) }
        if (showOptions) ScenarioEditor(scenario) { scenario = it }
        if (!comparisonOnly) {
            if (guiding) {
                key(primary.date, primary.stops) {
                    GuidePanel(primary.date, day, router) { guide ->
                        if (scene) DistrictScene(day, state.cursorMinute, scenario, district, state.mapBuildings, guide, true, dataset)
                    }
                }
            } else if (scene) {
                if (day.stops.isNotEmpty()) {
                    SimulationChoices {
                        Option(if (state.playing) "暂停播放" else "按时间播放", state.playing) {
                            onAction(DayReplayUiAction.TogglePlay)
                        }
                        for (stop in day.stops) {
                            Option(minuteLabel(stop.startMinute) + " " + stop.title,
                                state.cursorMinute >= stop.startMinute && state.cursorMinute < stop.endOrFallback) {
                                onAction(DayReplayUiAction.SeekTo(stop.startMinute.toFloat()))
                            }
                        }
                    }
                }
                DistrictScene(day, state.cursorMinute, scenario, district, state.mapBuildings, null, false, dataset)
            }
        }
        val alternate = state.alternatePlan ?: primary
        key(primary.date, alternate.date, alternate.stops) {
            Text("课间转场", style = MaterialTheme.typography.titleMedium)
            Text("甲取 ${primary.date}。乙取" +
                (if (state.alternatePlan == null) "甲的副本，可试调一节课或在日期栏选择另一天。" else " ${alternate.date}。") +
                "试排只影响下方对比，原日程和通勤统计不变。")
            val adjustable = alternate.stops.filter { it.canShift(0) }
            var selected by remember { mutableStateOf<String?>(null) }
            var delta by remember { mutableStateOf(0) }
            if (adjustable.isNotEmpty()) {
                Text("为乙选择一节课试调")
                SimulationChoices {
                    Option("原时间", selected == null) { selected = null; delta = 0 }
                    adjustable.forEach { stop ->
                        Option(minuteLabel(stop.startMinute) + " " + stop.title, selected == stop.eventId) {
                            selected = stop.eventId
                            delta = 0
                        }
                    }
                }
                adjustable.singleOrNull { it.eventId == selected }?.let { stop ->
                    SimulationChoices {
                        listOf(-30, -15, -5, 0, 5, 15, 30).filter(stop::canShift).forEach { amount ->
                            Option(minuteLabel(stop.startMinute + amount), delta == amount) { delta = amount }
                        }
                    }
                }
            }
            val trial = remember(alternate, selected, delta, router) {
                router.simulate(trialTimetable(alternate.stops, selected, delta), district::level)
            }
            Text("余量扣除步行和预留时间，少于 3 分钟标为紧张。跨校区需另查交通，缺失段不计入步行总数。")
            PlanResult("甲", day)
            PlanResult("乙", trial)
            if (day.transfers.isNotEmpty() && trial.transfers.isNotEmpty()) {
                Text("乙比甲 · 风险 ${signed(trial.risks - day.risks)} 段，已知步行 ${signed(trial.walkingMinutes - day.walkingMinutes)} 分钟。" +
                    if (day.unknown + trial.unknown > 0) "有未估算转场，请勿只按合计选择。" else "")
            }
        }
    }
}

private fun signed(n: Int) = if (n > 0) "+$n" else n.toString()

@Composable
private fun ScenarioEditor(s: WalkScenario, update: (WalkScenario) -> Unit) {
    SimulationChoices {
        Option("常速", !s.rain) { update(s.copy(rain = false)) }
        Option("雨天慢行", s.rain) { update(s.copy(rain = true)) }
    }
    Text("每次换场预留")
    SimulationChoices {
        for (minutes in listOf(0, 3, 5, 10)) {
            Option("$minutes 分钟", s.reserve == minutes) { update(s.copy(reserve = minutes)) }
        }
    }
    Text("施工假设 · 双向避开同名路段")
    SimulationChoices {
        Option("不封路", s.closedRoad == null) { update(s.copy(closedRoad = null)) }
        TeachingDistrict.streets.map { it.name }.distinct().forEach { road ->
            Option(road, s.closedRoad == road) { update(s.copy(closedRoad = road)) }
        }
    }
    Text("入口假设 · 不经停所选节点")
    SimulationChoices {
        Option("不关闭入口", s.closedEntry == null) { update(s.copy(closedEntry = null)) }
        for (id in guideOrigins) {
            Option(TeachingDistrict.points.getValue(id).name, s.closedEntry == id) { update(s.copy(closedEntry = id)) }
        }
    }
    CampusOutlinedButton("重置情景", { update(WalkScenario()) })
}

@Composable
private fun PlanResult(label: String, plan: SimulatedDay) {
    Text("$label · 风险 ${plan.risks} 段 · 待核对 ${plan.unknown} 段", style = MaterialTheme.typography.titleSmall)
    if (plan.transfers.isEmpty()) {
        Text("当日少于两项可比较安排。")
        return
    }
    Text("已知步行 ${plan.walkingMetres} 米 · ${plan.walkingMinutes} 分钟 · 跨校区 ${plan.crossCampus} 次")
    Text(plan.knownClimb?.let { "同楼已知上行 $it 层，其余不推算。楼层线索须现场核对。" }
        ?: "没有可同时核对两端楼层的同楼行程。")
    plan.transfers.forEach { leg ->
        val description = when (leg.result) {
            TransferResult.ENOUGH -> "预计可达"
            TransferResult.TIGHT -> "转场紧张"
            TransferResult.LATE -> "预计赶不及"
            TransferResult.OVERLAP -> "时间重叠"
            TransferResult.MISSING_TIME -> "结束时间待核对"
            TransferResult.MISSING_PLACE -> "地点待核对"
            TransferResult.CROSS_CAMPUS -> "跨校区，需另查交通"
            TransferResult.OUTSIDE -> "片区外或缺少入口映射"
            TransferResult.BLOCKED -> "当前假设下未找到通路"
        }
        Text("${leg.from.title} → ${minuteLabel(leg.to.startMinute)} ${leg.to.title} · $description",
            color = if (leg.atRisk) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
        leg.path?.let { path ->
            val margin = requireNotNull(leg.margin)
            Text("间隔 ${leg.gap} 分钟 · ${path.metres} 米 / ${path.minutes} 分钟 · " +
                (if (margin < 0) "差 ${abs(margin)} 分钟" else "余 $margin 分钟"))
            if (path.roads.isNotEmpty()) Text(path.roads.joinToString(" → "), style = MaterialTheme.typography.bodySmall)
        }
    }
}
