package cn.edu.haut.campus.core.protocol.qz

import cn.edu.haut.campus.core.protocol.TeachingTimeParser

/**
 * UNVERIFIED（未验证）：课表里的周次/节次/星期文本是按公开页面常见写法推导的，
 * 没有针对任何学校校对过全部写法；解析不出来时一律返回空集合，绝不猜测。
 */
internal object QzScheduleText {

    fun parseWeeks(raw: String?): Set<Int> = TeachingTimeParser.weeks(raw)

    fun parseSections(raw: String?): IntRange? = TeachingTimeParser.sections(raw)

    /** "星期一" / "周一" / "礼拜天" / "1" → 1..7；无法解析时返回 null。 */
    fun parseWeekday(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val text = raw.replace(" ", "").replace('\u3000', ' ')
        if (text.isEmpty()) return null
        val chinese = text.firstOrNull { it in CHINESE_DAYS.keys }
        if (chinese != null && text.any { it == '周' || it == '期' || text.startsWith("礼拜") }) {
            return CHINESE_DAYS[chinese]
        }
        val digits = text.filter { it.isDigit() }
        if (digits.length == 1) return digits.toInt().takeIf { it in 1..7 }
        return null
    }

    /** "2026-01-12" / "2026年1月12日" / "2026/1/12" → 日期；解析失败返回 null。 */
    fun parseDate(raw: String?): java.time.LocalDate? {
        if (raw.isNullOrBlank()) return null
        val match = DATE.find(raw.trim()) ?: return null
        val year = match.groupValues[1].toIntOrNull() ?: return null
        val month = match.groupValues[2].toIntOrNull() ?: return null
        val day = match.groupValues[3].toIntOrNull() ?: return null
        return runCatching { java.time.LocalDate.of(year, month, day) }.getOrNull()
    }

    /** "09:00" / "9:00" → 时间；解析失败返回 null。 */
    fun parseTime(raw: String?): java.time.LocalTime? {
        if (raw.isNullOrBlank()) return null
        val match = TIME.find(raw.trim()) ?: return null
        val hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return java.time.LocalTime.of(hour, minute)
    }

    /** "09:00-11:00" / "09:00~11:00" → 起止时间；单值表示只有开始时间。 */
    fun parseTimeRange(raw: String?): Pair<java.time.LocalTime?, java.time.LocalTime?>? {
        if (raw.isNullOrBlank()) return null
        val parts = raw.split('-', '~', '～').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        val start = parseTime(parts[0]) ?: return null
        val end = if (parts.size > 1) parseTime(parts[1]) else null
        if (parts.size > 1 && end == null) return start to null
        return start to end
    }

    private val DATE = Regex("""(\d{4})\s*[-/.年]\s*(\d{1,2})\s*[-/.月]\s*(\d{1,2})""")
    private val TIME = Regex("""(\d{1,2}):(\d{2})""")

    private val CHINESE_DAYS: Map<Char, Int> = mapOf(
        '一' to 1, '二' to 2, '三' to 3, '四' to 4, '五' to 5, '六' to 6, '日' to 7, '天' to 7
    )
}
