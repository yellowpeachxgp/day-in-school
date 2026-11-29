package cn.edu.haut.campus.core.vault

import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.model.Course
import cn.edu.haut.campus.core.model.CourseScheduleRule
import cn.edu.haut.campus.core.model.Term
import cn.edu.haut.campus.core.timeline.ScheduleOccurrenceExpander
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.flow.first

internal data class CourseSearchEvidence(val termId: String?, val at: Instant?)

/** 课程只对应一条全文索引。学期与课次在查询快照内读取，随排课及临时调整即时生效。 */
internal class CourseSearchSchedule private constructor(
    private val query: SearchQuery,
    private val termsByCourse: Map<String, Set<String>>,
    private val matchingOccurrences: Map<String, CourseSearchEvidence>,
) {
    fun match(courseId: String, indexedTerm: String?, indexedAt: Instant?): CourseSearchEvidence? {
        val terms = termsByCourse[courseId] ?: return CourseSearchEvidence(indexedTerm, indexedAt)
            .takeIf { (query.termId == null || indexedTerm == query.termId) && query.containsTime(indexedAt) }
        if (query.hasTimeRange) return matchingOccurrences[courseId]
        if (query.termId != null && query.termId !in terms) return null
        return CourseSearchEvidence(query.termId ?: terms.singleOrNull(), null)
    }

    companion object {
        suspend fun read(database: HautDatabase, query: SearchQuery, zone: ZoneId): CourseSearchSchedule {
            val dao = database.campusDao()
            val courses = dao.getCoursesSnapshot()
            val termsByCourse = courses.associate { it.id to linkedSetOf<String>() }
            val rules = dao.getRulesSnapshot()
            val rulesById = rules.associateBy { it.id }
            for (rule in rules) termsByCourse[rule.courseId]?.add(rule.termId)
            val overrides = dao.getOccurrenceOverridesSnapshot()
            for (override in overrides) {
                if (override.canceled) continue
                val courseId = override.courseId ?: rulesById[override.courseRuleId]?.courseId ?: continue
                termsByCourse[courseId]?.add(override.termId)
            }
            val matching = if (query.hasTimeRange) {
                matchingOccurrences(database, query, zone, courses.map { it.toDomain() }, termsByCourse)
            } else {
                emptyMap()
            }
            return CourseSearchSchedule(query, termsByCourse, matching)
        }

        private suspend fun matchingOccurrences(
            database: HautDatabase,
            query: SearchQuery,
            zone: ZoneId,
            courses: List<Course>,
            termsByCourse: Map<String, Set<String>>,
        ): Map<String, CourseSearchEvidence> {
            val dao = database.campusDao()
            val terms = dao.observeTerms().first().filter { query.termId == null || it.id == query.termId }
            if (terms.isEmpty()) return emptyMap()
            val rulesByTerm = dao.getRulesSnapshot().map { it.toDomain() }.groupBy { it.termId }
            val adjustments = dao.getCalendarOverridesSnapshot().map { it.toDomain() }.groupBy { it.termId }
            val overrides = dao.getOccurrenceOverridesSnapshot().map { it.toDomain() }.groupBy { it.termId }
            val periods = dao.getPeriodTimesSnapshot().map { it.toDomain() }
            val fromDate = query.atFrom?.atZone(zone)?.toLocalDate()
            val toDate = query.atToExclusive?.atZone(zone)?.toLocalDate()
            val matches = mutableMapOf<String, CourseSearchEvidence>()
            for (termRow in terms) {
                val term = termRow.toDomain()
                val termCourses = courses.filter { term.id in termsByCourse[it.id].orEmpty() }
                if (termCourses.isEmpty()) continue
                val rules = rulesByTerm[term.id].orEmpty()
                val termAdjustments = adjustments[term.id].orEmpty()
                val termOverrides = overrides[term.id].orEmpty()
                val dates = regularDates(term, rules) + termAdjustments.map { it.date } + termOverrides.map { it.date }
                for (date in dates) {
                    if (fromDate != null && date < fromDate || toDate != null && date > toDate) continue
                    val active = ScheduleOccurrenceExpander.expandDate(
                        date, term, termCourses, rules, periods, termAdjustments, termOverrides,
                    ).active
                    for (occurrence in active) {
                        if (!occurrence.timeEvidence.isBasisTrustworthy) continue
                        val at = date.atTime(occurrence.startTime).atZone(zone).toInstant()
                        if (!query.containsTime(at)) continue
                        val existing = matches[occurrence.courseId]?.at
                        if (existing == null || at < existing) {
                            matches[occurrence.courseId] = CourseSearchEvidence(term.id, at)
                        }
                    }
                }
            }
            return matches
        }

        private fun regularDates(term: Term, rules: List<CourseScheduleRule>): Set<LocalDate> = buildSet {
            val firstWeek = ScheduleOccurrenceExpander.alignToWeekStart(term.startDate, term.weekStartDay)
            for (rule in rules) {
                val day = (rule.weekday.value - term.weekStartDay.value + 7) % 7
                for (week in rule.weeks) {
                    if (week in 1..term.weekCount) add(firstWeek.plusWeeks(week - 1L).plusDays(day.toLong()))
                }
            }
        }
    }
}

private val SearchQuery.hasTimeRange: Boolean
    get() = atFrom != null || atToExclusive != null

internal fun SearchQuery.containsTime(at: Instant?): Boolean =
    !hasTimeRange || (at != null && (atFrom == null || at >= atFrom) && (atToExclusive == null || at < atToExclusive))
