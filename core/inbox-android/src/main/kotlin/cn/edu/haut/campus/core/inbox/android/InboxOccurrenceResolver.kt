package cn.edu.haut.campus.core.inbox.android

import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.DirectScheduleData
import cn.edu.haut.campus.core.inbox.InboxOccurrenceSnapshot
import cn.edu.haut.campus.core.inbox.OccurrenceChange
import cn.edu.haut.campus.core.inbox.ProposedAction
import cn.edu.haut.campus.core.model.ClassOccurrence
import cn.edu.haut.campus.core.model.PeriodTime
import cn.edu.haut.campus.core.model.TermDateStatus
import cn.edu.haut.campus.core.timeline.ScheduleOccurrenceExpander
import java.time.LocalDate

internal data class InboxCourseSelection(
    val occurrence: ClassOccurrence?,
    val termId: String?,
    val periods: Map<Int, PeriodTime> = emptyMap(),
    val otherTargetOccurrences: List<ClassOccurrence> = emptyList(),
    val issue: String? = null
) {
    fun snapshot(): InboxOccurrenceSnapshot? = occurrence?.let {
        InboxOccurrenceSnapshot(
            occurrenceId = it.occurrenceId,
            courseId = it.courseId,
            courseName = it.courseName,
            teacher = it.teacher,
            termId = checkNotNull(termId),
            date = it.date,
            teachingWeek = it.teachingWeek,
            startPeriod = it.startPeriod,
            endPeriod = it.endPeriod,
            startTime = it.startTime.takeIf { _ -> it.hasResolvedTime },
            endTime = it.endTime.takeIf { _ -> it.hasResolvedTime },
            room = it.rawRoom
        )
    }
}

/** 从同一份课表快照选取源实例并读取目标日作息，避免按课程名随意选择同日的某一节。 */
internal class InboxOccurrenceResolver(private val repository: CampusRepository) {
    suspend fun read(): DirectScheduleData = repository.timetableRepository.getDirectScheduleDataSnapshot()

    fun activeOn(data: DirectScheduleData, date: LocalDate): List<ClassOccurrence> {
        val term = data.term ?: return emptyList()
        return ScheduleOccurrenceExpander.expandDate(
            date, term, data.courses, data.rules, data.periodTimes, data.calendarOverrides, data.occurrenceOverrides
        ).active
    }

    suspend fun resolve(action: ProposedAction.ModifyCourseOccurrence): InboxCourseSelection {
        val data = read()
        val term = data.term ?: return InboxCourseSelection(null, null)
        val sources = activeOn(data, action.date).filter {
            it.courseId == action.courseRef.id &&
                (action.expectedOccurrenceId == null || it.occurrenceId == action.expectedOccurrenceId)
        }
        if (sources.size > 1) {
            return InboxCourseSelection(null, term.id, issue = "同日有多节该课程，请核对课表中的具体实例")
        }
        val source = sources.singleOrNull()
        val change = action.change as? OccurrenceChange.Reschedule
        if (change == null || source == null) return InboxCourseSelection(source, term.id)
        val target = ScheduleOccurrenceExpander.resolveDate(change.targetDate, term, data.calendarOverrides)
        val unavailable = target.teachingWeek == null || target.status == TermDateStatus.HOLIDAY_NO_CLASS
        return InboxCourseSelection(
            occurrence = source,
            termId = term.id,
            periods = ScheduleOccurrenceExpander.periodMapForDate(change.targetDate, term, data.periodTimes),
            otherTargetOccurrences = activeOn(data, change.targetDate).filter {
                it.courseId == source.courseId && it.occurrenceId != source.occurrenceId
            },
            issue = if (unavailable) "目标日期不在可排课范围，请修正日期" else null
        )
    }
}
