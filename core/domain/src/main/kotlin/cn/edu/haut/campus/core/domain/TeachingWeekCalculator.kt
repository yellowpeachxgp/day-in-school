package cn.edu.haut.campus.core.domain

import cn.edu.haut.campus.core.model.CalendarOverride
import cn.edu.haut.campus.core.model.Term
import cn.edu.haut.campus.core.model.TermDateStatus
import cn.edu.haut.campus.core.timeline.ScheduleOccurrenceExpander
import java.time.DayOfWeek
import java.time.LocalDate

data class EffectiveScheduleDate(
    val actualDate: LocalDate,
    val scheduleDateUsed: LocalDate,
    val teachingWeek: Int?,
    val weekdayUsed: DayOfWeek,
    val status: TermDateStatus,
    val calendarNotice: String? = null
)

object TeachingWeekCalculator {

    /**
     * 将实际日期映射为教学周与排课基准日期（支持节假日停课、调休补课按某天课表执行、特殊周次覆盖）。
     */
    fun resolveDate(
        date: LocalDate,
        term: Term,
        overrides: List<CalendarOverride> = emptyList()
    ): EffectiveScheduleDate {
        // W1-05 收敛：教学周对齐/调休解析的唯一实现是 core:timeline 的 ScheduleOccurrenceExpander；
        // 此处只做类型映射，保持 domain 公开类型与既有行为稳定。
        val resolved = ScheduleOccurrenceExpander.resolveDate(date, term, overrides)
        return EffectiveScheduleDate(
            actualDate = resolved.actualDate,
            scheduleDateUsed = resolved.scheduleDateUsed,
            teachingWeek = resolved.teachingWeek,
            weekdayUsed = resolved.weekdayUsed,
            status = resolved.status,
            calendarNotice = resolved.calendarNotice
        )
    }

    fun calculateRawTeachingWeek(date: LocalDate, term: Term): Int? =
        ScheduleOccurrenceExpander.calculateRawTeachingWeek(date, term)

    fun datesOfTeachingWeek(term: Term, teachingWeek: Int): List<LocalDate> {
        require(teachingWeek >= 1) { "teachingWeek must be >= 1" }
        val alignedStart = alignToWeekStart(term.startDate, term.weekStartDay)
        val weekMonday = alignedStart.plusWeeks((teachingWeek - 1).toLong())
        return (0L..6L).map { weekMonday.plusDays(it) }
    }

    private fun alignToWeekStart(startDate: LocalDate, weekStartDay: DayOfWeek): LocalDate =
        ScheduleOccurrenceExpander.alignToWeekStart(startDate, weekStartDay)
}

object WeeksSetParser {
    // 选课协议可表达 80 周，课表编辑和本校导入另按各自的上限校验。
    private const val MAX_WEEK = 80
    private val segmentPattern = Regex(
        """第?\s*(\d{1,2})(?:\s*[-~～至—]\s*(\d{1,2}))?\s*周?\s*(?:[单双]周?|\([单双]周?\)|（[单双]周?）)?"""
    )

    /**
     * 解析正方教务常见周次字符串（如 "1-16周", "1-15周(单)", "2-16周(双)", "1-4周,7-14周(双),16周"）为精确周集合。
     */
    fun parse(raw: String): Set<Int> {
        if (raw.isBlank()) return emptySet()
        val result = sortedSetOf<Int>()
        for (segment in raw.split(',', '，', ';', '；', '、')) {
            val match = segmentPattern.matchEntire(segment.trim()) ?: return emptySet()
            val first = match.groupValues[1].toInt()
            val last = match.groupValues[2].toIntOrNull() ?: first
            if (first !in 1..MAX_WEEK || last !in first..MAX_WEEK) return emptySet()
            val odd = '单' in segment
            val even = '双' in segment
            for (week in first..last) {
                if (odd && week % 2 == 0 || even && week % 2 == 1) continue
                result.add(week)
            }
        }
        return result
    }

    /**
     * 将周集合压缩为紧凑可读文本，如 "1-16周"、"1-15单周"、"2-16双周"。
     */
    fun format(weeks: Set<Int>): String {
        if (weeks.isEmpty()) return "未设置周次"
        val sorted = weeks.sorted()
        if (sorted.size == 1) return "第${sorted.first()}周"

        val min = sorted.first()
        val max = sorted.last()
        val gaps = sorted.zipWithNext { a, b -> b.toLong() - a }
        if (gaps.all { it == 1L }) return "${min}-${max}周"
        if (sorted.size >= 3 && gaps.all { it == 2L }) {
            return if (min % 2 == 1) "${min}-${max}单周" else "${min}-${max}双周"
        }

        val ranges = mutableListOf<String>()
        var rangeStart = sorted.first()
        var prev = rangeStart
        for (i in 1 until sorted.size) {
            val current = sorted[i]
            if (current == prev + 1) {
                prev = current
            } else {
                ranges.add(if (rangeStart == prev) "$rangeStart" else "$rangeStart-$prev")
                rangeStart = current
                prev = current
            }
        }
        ranges.add(if (rangeStart == prev) "$rangeStart" else "$rangeStart-$prev")
        return ranges.joinToString(",") + "周"
    }
}
