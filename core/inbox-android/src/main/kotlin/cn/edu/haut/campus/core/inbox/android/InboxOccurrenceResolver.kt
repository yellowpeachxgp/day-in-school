package cn.edu.haut.campus.core.inbox.android

import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.inbox.InboxOccurrenceLookup
import cn.edu.haut.campus.core.inbox.InboxOccurrenceSnapshot
import cn.edu.haut.campus.core.model.ClassOccurrence
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.timeline.ScheduleOccurrenceExpander
import java.time.LocalDate

/**
 * 用当前课表投影解析「某课程在某日期的单次节次」。
 * 预览规划用纯快照；执行写入时需要真正的 ClassOccurrence，两者都来自同一次展开，
 * 不存在第二套课表语义。
 */
class InboxOccurrenceResolver(
    private val repository: CampusRepository
) : InboxOccurrenceLookup {

    /** 执行写入用的完整解析；返回展开后的真实节次与学期 id。 */
    suspend fun resolveClassOccurrence(courseId: String, date: LocalDate): Pair<ClassOccurrence, String>? {
        val data = repository.getDirectScheduleDataSnapshot()
        val term = data.term ?: return null
        val expansion = ScheduleOccurrenceExpander.expandDate(
            date = date,
            term = term,
            courses = data.courses,
            rules = data.rules,
            periodTimes = data.periodTimes,
            calendarOverrides = data.calendarOverrides,
            occurrenceOverrides = data.occurrenceOverrides
        )
        val occurrence = expansion.active.firstOrNull { it.courseId == courseId } ?: return null
        return occurrence to term.id
    }

    override suspend fun findOccurrence(courseRef: EntityRef, date: LocalDate): InboxOccurrenceSnapshot? {
        val resolved = resolveClassOccurrence(courseRef.id, date) ?: return null
        val (occurrence, termId) = resolved
        return InboxOccurrenceSnapshot(
            occurrenceId = occurrence.occurrenceId,
            courseId = occurrence.courseId,
            courseName = occurrence.courseName,
            teacher = occurrence.teacher,
            termId = termId,
            date = occurrence.date,
            teachingWeek = occurrence.teachingWeek,
            startPeriod = occurrence.startPeriod,
            endPeriod = occurrence.endPeriod,
            startTime = occurrence.startTime,
            endTime = occurrence.endTime,
            room = occurrence.rawRoom
        )
    }
}
