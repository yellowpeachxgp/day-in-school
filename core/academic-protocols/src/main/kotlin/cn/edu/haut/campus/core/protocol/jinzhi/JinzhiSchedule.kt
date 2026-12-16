package cn.edu.haut.campus.core.protocol.jinzhi

import cn.edu.haut.campus.core.protocol.TeachingTimeParser

/**
 * UNVERIFIED（未验证）：金智课表把"星期 + 节次 + 周次"写在同一列文本里
 * （例如 "星期一 第1-2节 1-16周"），这里按公开写法推导；
 * 任何一项解析不出来就返回 null，由调用方拒绝不完整的课表，绝不默认成"第 1 周第 1 节"。
 */
internal object JinzhiSchedule {

    class Meeting(val weekday: Int, val startSection: Int, val endSection: Int, val weeks: Set<Int>)

    fun parse(raw: String?): Meeting? {
        if (raw == null || '节' !in raw) return null
        val weekday = parseWeekday(raw) ?: return null
        val sections = parseSections(raw) ?: return null
        val weeks = parseWeeks(raw).ifEmpty { return null }
        return Meeting(weekday, sections.first, sections.last, weeks)
    }

    fun parseWeekday(text: String): Int? = TeachingTimeParser.weekday(text)

    fun parseSections(text: String): IntRange? = TeachingTimeParser.scheduleSections(text)

    fun parseWeeks(text: String): Set<Int> = TeachingTimeParser.scheduleWeeks(text)

    /** "2026-01-12" / "2026年1月12日" → 日期。 */
    fun parseDate(raw: String?): java.time.LocalDate? {
        if (raw.isNullOrBlank()) return null
        val match = Regex("""(\d{4})\s*[-/.年]\s*(\d{1,2})\s*[-/.月]\s*(\d{1,2})""").find(raw) ?: return null
        val year = match.groupValues[1].toIntOrNull() ?: return null
        val month = match.groupValues[2].toIntOrNull() ?: return null
        val day = match.groupValues[3].toIntOrNull() ?: return null
        return runCatching { java.time.LocalDate.of(year, month, day) }.getOrNull()
    }

    /** "09:00-11:00" → 起止时间。 */
    fun parseTimeRange(raw: String?): Pair<java.time.LocalTime?, java.time.LocalTime?>? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.split('-', '~', '～').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        val start = parseTime(parts[0]) ?: return null
        val end = if (parts.size > 1) parseTime(parts[1]) else null
        return start to end
    }

    fun parseTime(raw: String?): java.time.LocalTime? {
        if (raw.isNullOrBlank()) return null
        val match = Regex("""(\d{1,2}):(\d{2})""").find(raw) ?: return null
        val hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return java.time.LocalTime.of(hour, minute)
    }
}
