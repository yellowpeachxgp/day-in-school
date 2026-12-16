package cn.edu.haut.campus.feature.map.simulation

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import java.time.LocalDate
import java.time.format.DateTimeFormatter

internal val guideOrigins = listOf(TeachingDistrict.south, TeachingDistrict.west) + TeachingDistrict.entrances.values
private val dateTimeFormat = DateTimeFormatter.ofPattern("MM-dd HH:mm")

@Composable
internal fun GuidePanel(
    date: LocalDate,
    day: SimulatedDay,
    router: DistrictRouter,
    scene: @Composable (Rehearsal?) -> Unit,
) {
    var purpose by remember { mutableStateOf(GuidePurpose.ARRIVAL) }
    Text("引导路线 · $date", style = MaterialTheme.typography.titleMedium)
    SimulationChoices {
        GuidePurpose.entries.forEach { option -> Option(option.title, purpose == option) { purpose = option } }
    }
    key(purpose) {
        val targets = remember(day.stops) { guideTargets(purpose, day.stops) }
        var start by remember { mutableStateOf<String?>(null) }
        var goal by remember { mutableStateOf<GuideTarget?>(null) }
        val points = TeachingDistrict.points
        Text(when (purpose) {
            GuidePurpose.ARRIVAL -> "按报到通知选择集合点附近的入口。此处未核实报到地点、时间或开放安排。"
            GuidePurpose.EXAM -> "请选择当日考试。依据个人考试日程预演到楼，请按准考证核对校区、入场时间和房间。"
            GuidePurpose.PROCEDURE -> "选择有日程记录的办事步骤，办理窗口与接待时间请另行核对。"
            GuidePurpose.LEAVING -> "按离校安排选择出发点和校门，请先核对通行情况。"
        })
        // 在同一个用途下只渲染一次场景，避免从内联的组合块中提前返回。
        if (targets.isNotEmpty()) {
            Text("从哪里出发")
            SimulationChoices {
                guideOrigins.forEach { id ->
                    Option(points.getValue(id).name, start == id, "guide_start_$id") { start = id }
                }
            }
            Text("选择目的地")
            SimulationChoices {
                targets.forEachIndexed { index, target ->
                    val time = target.deadline?.let { minuteLabel(it) + " " }.orEmpty()
                    Option(time + target.title, goal == target, "guide_target_$index") { goal = target }
                }
            }
        }
        val origin = start
        val selected = goal?.takeIf { it in targets }
        if (origin != null && selected?.entry != null && origin != selected.entry) {
            key(origin, selected) {
                RouteDetails(date, origin, selected, router, scene)
            }
        } else {
            Text(when {
                targets.isEmpty() -> "当天没有可引用的${purpose.title}行程，请核对日期和地点资料。"
                selected != null && selected.entry == null -> "缺少可核对的片区入口，保留日程，不绘制路线。"
                origin == null || selected == null -> "选好起点与目的地后计算。"
                else -> "起点和目的地相同，请检查选择。"
            })
            scene(null)
        }
    }
}

@Composable
private fun RouteDetails(
    date: LocalDate,
    start: String,
    goal: GuideTarget,
    router: DistrictRouter,
    scene: @Composable (Rehearsal?) -> Unit,
) {
    var via by remember { mutableStateOf<String?>(null) }
    var people by remember { mutableStateOf(0) }
    var seconds by remember { mutableStateOf(30) }
    var stay by remember { mutableStateOf(15) }
    val points = TeachingDistrict.points
    Text("途中停留")
    SimulationChoices {
        Option("直接前往", via == null) { via = null }
        for (id in listOf("r_cant_door", "r_lib_gate")) {
            if (id != start && id != goal.entry) Option(points.getValue(id).name, via == id) { via = id }
        }
    }
    if (via != null) {
        Text("假设单队依次处理，无新增排队者。人数和速度由你选择，无法据此判断现场人流。")
        SimulationChoices {
            for (n in listOf(0, 5, 15, 30)) Option("前方 $n 人", people == n) { people = n }
        }
        SimulationChoices {
            for (s in listOf(15, 30, 60)) Option("每人 $s 秒", seconds == s) { seconds = s }
        }
        SimulationChoices {
            for (n in listOf(0, 15, 30, 60)) Option("停留 $n 分钟", stay == n) { stay = n }
        }
    }
    val route = remember(router, via, people, seconds, stay) {
        router.rehearse(date, start, goal, via, QueueAssumption(people, seconds), stay)
    }
    scene(route)
    if (route == null) {
        Text("该情景下没有完整的片区通路，请检查封路、关闭入口和中途停留。", color = MaterialTheme.colorScheme.error)
        return
    }
    Text("步行 ${route.metres} 米 · 预计合计 ${route.total} 分钟", Modifier.testTag("guide_result"),
        style = MaterialTheme.typography.titleMedium)
    Text("步行 ${route.walking} 分钟，假设排队 ${route.queue} 分钟，停留 ${route.stay} 分钟，预留 ${route.reserve} 分钟。")
    route.legs.forEachIndexed { index, path ->
        Text("${index + 1} · ${path.points.first().name} → ${path.points.last().name} · ${path.minutes} 分钟")
        Text(path.roads.joinToString(" → "), style = MaterialTheme.typography.bodySmall)
    }
    route.latestDeparture?.let { at ->
        Text("按日程开始时间倒推，预计最晚 ${dateTimeFormat.format(at)} 出发到楼。请另计入场、找房间和楼内通行时间。")
    }
    key(route) {
        var departure by remember { mutableStateOf("") }
        OutlinedTextField(value = departure, onValueChange = { departure = it.take(5) },
            label = { Text("试算出发时间（例如 08:30）") }, singleLine = true)
        if (departure.isNotEmpty()) {
            val leave = departure.takeIf { it.matches(Regex("(?:[01][0-9]|2[0-3]):[0-5][0-9]")) }
            if (leave == null) Text("请填写有效的时和分。") else {
                val at = date.atTime(java.time.LocalTime.parse(leave)).plusMinutes(route.total.toLong())
                val warning = goal.deadline?.let { at > date.atStartOfDay().plusMinutes(it.toLong()) } == true
                Text("算上预留时间，预计 ${dateTimeFormat.format(at)} 到楼" + if (warning) "，晚于日程开始。" else "。")
            }
        }
        var observed by remember { mutableStateOf("") }
        OutlinedTextField(value = observed, onValueChange = { observed = it.filter { ch -> ch in '0'..'9' }.take(3) },
            label = { Text("本次实测步行分钟（选填）") }, singleLine = true)
        val actual = observed.toIntOrNull()
        if (actual != null && actual in 1..240 && route.walking > 0) {
            val calibration = WalkCalibration(route.walking, actual)
            Text("步行估计与本次实测相差 ${calibration.errorMinutes} 分钟，约为实测的 ${calibration.relativePercent}%。" +
                "单次样本仅用于此次核对，不替代其他路线的实测。")
        } else Text("没有有效实测样本，误差未知。仅在本页使用 1 至 240 分钟的步行记录。")
    }
}
