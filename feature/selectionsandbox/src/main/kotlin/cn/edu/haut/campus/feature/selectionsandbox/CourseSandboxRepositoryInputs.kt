package cn.edu.haut.campus.feature.selectionsandbox

import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.solver.PeriodTime
import cn.edu.haut.campus.core.solver.TeachingTimeGrid
import cn.edu.haut.campus.core.timeline.CourseScheduleTimelineSnapshot
import cn.edu.haut.campus.core.timeline.CourseTimelineProjection
import cn.edu.haut.campus.core.timeline.TimeWindow
import cn.edu.haut.campus.core.timeline.TimelineEvent
import java.time.DayOfWeek
import java.time.temporal.TemporalAdjusters
import kotlinx.coroutines.flow.first

internal data class CourseSandboxSchedule(val grid: TeachingTimeGrid, val events: List<TimelineEvent>)

/** 课表只产生固定占用，不能被当作学校的可选教学班。 */
internal suspend fun readCourseSandboxSchedule(
    repository: CampusRepository,
    scope: SchoolAccountScope,
    termId: String
): CourseSandboxSchedule? {
    val terms = repository.termRepository
    val term = terms.termsFlow.first().singleOrNull { it.id == termId } ?: return null
    if (term.weekStartDay != DayOfWeek.MONDAY) return null
    val periods = terms.periodTimesFlow.first()
    if (periods.any { it.termId == termId && it.schemeId != null }) return null
    val basePeriods = periods.filter { it.timeTableId == term.timeTableId && it.schemeId == null }
    if (basePeriods.isEmpty() || basePeriods.map { it.periodNo }.distinct().size != basePeriods.size) return null
    val zone = repository.timeZone
    val grid = try {
        TeachingTimeGrid(
            weekCount = term.weekCount,
            sectionsPerDay = basePeriods.size,
            firstWeekMonday = term.startDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)),
            zone = zone,
            periodTimes = basePeriods.associate { it.periodNo to PeriodTime(it.periodNo, it.startLocalTime, it.endLocalTime) }
        )
    } catch (_: IllegalArgumentException) {
        return null
    }
    val timetable = repository.timetableRepository
    val snapshot = CourseScheduleTimelineSnapshot(
        zone = zone,
        provenance = DataProvenance(
            providerId = "local.room",
            schoolId = scope.schoolId,
            accountId = scope.accountId,
            sourceSystem = "account-database"
        ),
        revision = 0L,
        terms = listOf(term),
        courses = timetable.coursesFlow.first(),
        rules = timetable.rulesFlow.first(),
        periodTimes = periods,
        calendarOverrides = terms.calendarOverridesFlow.first(),
        occurrenceOverrides = timetable.occurrenceOverridesFlow.first()
    )
    val window = TimeWindow(
        start = grid.firstWeekMonday.atStartOfDay(zone).toInstant(),
        end = grid.firstWeekMonday.plusWeeks(grid.weekCount.toLong()).atStartOfDay(zone).toInstant()
    )
    val events = CourseTimelineProjection.projectAll(snapshot, scope, window)
    if (events.any { it.end == null }) return null
    return CourseSandboxSchedule(grid, events)
}
