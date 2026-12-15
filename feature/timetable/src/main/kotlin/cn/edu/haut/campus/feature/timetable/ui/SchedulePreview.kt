package cn.edu.haut.campus.feature.timetable.ui

import cn.edu.haut.campus.core.domain.ScheduleEngine
import cn.edu.haut.campus.core.domain.TeachingWeekCalculator
import cn.edu.haut.campus.core.model.ClassOccurrence
import cn.edu.haut.campus.core.model.OccurrenceOverride
import cn.edu.haut.campus.core.model.OccurrenceRule
import cn.edu.haut.campus.core.model.TermDateStatus
import cn.edu.haut.campus.core.timeline.CourseOccurrenceTimelineMetadata
import cn.edu.haut.campus.core.timeline.EventStatus
import cn.edu.haut.campus.feature.timetable.state.TimetableUiState
import cn.edu.haut.campus.feature.timetable.state.timelineEventsForTerm
import java.time.LocalDate
import java.time.LocalTime

/** 只比较所选学期实际生效的课。未解析时刻的课程保留节次提示，不推断空闲。 */
internal class SchedulePreview(private val state: TimetableUiState) {
    private val term = state.currentTerm
    private val courses = state.timelineEventsForTerm(term)
        .filter { it.status != EventStatus.CANCELLED_TODAY }
        .map { CourseOccurrenceTimelineMetadata.decode(it) }
        .groupBy { it.date }

    data class Slot(
        val date: LocalDate,
        val start: LocalTime?,
        val end: LocalTime?,
        val startPeriod: Int,
        val endPeriod: Int,
        val conflicts: List<String>,
        val week: Int? = null
    ) {
        val time: String get() = if (start != null && end != null && start < end) {
            "${start.format(PERIOD_TIME_FMT)}–${end.format(PERIOD_TIME_FMT)}"
        } else "第 $startPeriod–$endPeriod 节，作息待确认"
        val summary: String get() = "${date.format(SHORT_DATE_FMT)} $time" +
            if (conflicts.isEmpty()) "" else " · 可能冲突：${conflicts.joinToString("、")}"
    }

    fun slot(
        date: LocalDate,
        first: Int,
        last: Int,
        start: LocalTime? = null,
        end: LocalTime? = null,
        exclude: ClassOccurrence? = null
    ): Slot {
        val periods = term?.let { ScheduleEngine.periodMapForDate(date, it, state.periodTimes) }.orEmpty()
        val from = start ?: periods[first]?.startLocalTime
        val to = end ?: periods[last]?.endLocalTime
        val conflicts = courses[date].orEmpty().filter { row ->
            if (exclude != null && row.occurrenceId == exclude.occurrenceId && row.date == exclude.date) return@filter false
            if (from != null && to != null && from < to && row.hasResolvedTime) {
                from < row.endTime && row.startTime < to
            } else first <= row.endPeriod && last >= row.startPeriod
        }
        return Slot(date, from, to, first, last, conflicts.map { "${it.courseName} ${it.rawRoom}" })
    }

    fun practice(rules: List<OccurrenceRule>): List<Slot> {
        val activeTerm = term ?: return emptyList()
        val first = TeachingWeekCalculator.datesOfTeachingWeek(activeTerm, 1).first()
        return (0 until activeTerm.weekCount * 7).flatMap { offset ->
            val date = first.plusDays(offset.toLong())
            val effective = TeachingWeekCalculator.resolveDate(date, activeTerm, state.calendarOverrides)
            val week = effective.teachingWeek
            if (week == null || effective.status == TermDateStatus.HOLIDAY_NO_CLASS) return@flatMap emptyList()
            rules.filter { it.weekday == effective.weekdayUsed && week in it.weeks }.map {
                slot(date, it.startPeriod, it.endPeriod, it.customStartTime, it.customEndTime).copy(week = week)
            }
        }.sortedWith(compareBy<Slot> { it.date }.thenBy { it.start })
    }
}

/** 以规则和日期锁定一次调整，连堂的抑制行必须与主行一起撤销。 */
internal fun List<OccurrenceOverride>.adjustmentRows(termId: String, occurrence: ClassOccurrence): List<OccurrenceOverride> {
    val row = firstOrNull { it.id == occurrence.overrideId && it.termId == termId && it.date == occurrence.date }
        ?: return emptyList()
    if (!row.moveId.isNullOrBlank()) return filter { it.termId == termId && it.moveId == row.moveId }
    if (row.courseRuleId == null || row.canceled) return emptyList()
    return listOf(row) + filter {
        it.termId == termId && it.date == row.date && it.canceled &&
            it.reason == "MERGED_INTO:${row.courseRuleId}" && it.courseRuleId != null
    }
}
