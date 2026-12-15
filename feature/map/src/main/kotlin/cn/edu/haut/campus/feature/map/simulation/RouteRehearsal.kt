package cn.edu.haut.campus.feature.map.simulation

import cn.edu.haut.campus.core.timeline.EventStatus
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.feature.map.replay.DayReplayStop
import java.time.LocalDate
import java.time.LocalDateTime

internal enum class GuidePurpose(val title: String) {
    ARRIVAL("新生报到"), EXAM("考试找楼"), PROCEDURE("办事"), LEAVING("离校")
}

internal data class GuideTarget(val title: String, val entry: String?, val deadline: Int? = null)

/** 未给出位置的考试和办事事项仍要保留。不得用另一个考场、校区中心或手选入口代填。 */
internal fun guideTargets(purpose: GuidePurpose, stops: List<DayReplayStop>): List<GuideTarget> {
    val district = TeachingDistrict
    val kind = when (purpose) {
        GuidePurpose.EXAM -> TimelineKind.EXAM
        GuidePurpose.PROCEDURE -> TimelineKind.PROCEDURE_STEP
        GuidePurpose.ARRIVAL -> return district.entrances.values.map { id ->
            GuideTarget(district.points.getValue(id).name, id)
        }
        GuidePurpose.LEAVING -> return listOf(district.south, district.west).map { id ->
            GuideTarget(district.points.getValue(id).name, id)
        }
    }
    return stops.filter { it.kind == kind && it.status != EventStatus.CANCELLED_TODAY }.sortedBy { it.startMinute }.map {
        GuideTarget(it.title, it.building?.districtEntry(), it.startMinute)
    }
}

/** 用户输入的单队列模型，只用于比较经过食堂或图书馆时的假设等待。 */
internal data class QueueAssumption(val people: Int, val secondsEach: Int) {
    init {
        require(people in 0..100 && secondsEach in 1..180)
    }
    val minutes: Int get() = (people * secondsEach + 59) / 60
}

internal data class Rehearsal(
    val legs: List<DistrictPath>,
    val queue: Int,
    val stay: Int,
    val reserve: Int,
    val latestDeparture: LocalDateTime?,
) {
    val metres = legs.sumOf { it.metres }
    val walking = legs.sumOf { it.minutes }
    val total = walking + queue + stay + reserve
}

internal fun DistrictRouter.rehearse(
    date: LocalDate,
    start: String,
    goal: GuideTarget,
    via: String? = null,
    queue: QueueAssumption = QueueAssumption(0, 30),
    stopMinutes: Int = 0,
): Rehearsal? {
    val end = goal.entry ?: return null
    if (start == end || via == start || via == end || stopMinutes !in 0..180) return null
    val legs = listOfNotNull(start, via, end).zipWithNext().map { (a, b) -> route(a, b) ?: return null }
    val wait = if (via == null) 0 else queue.minutes
    val stay = if (via == null) 0 else stopMinutes
    val total = legs.sumOf { it.minutes } + wait + stay + scenario.reserve
    val leaveBy = goal.deadline?.let { date.atStartOfDay().plusMinutes((it - total).toLong()) }
    return Rehearsal(legs, wait, stay, scenario.reserve, leaveBy)
}
