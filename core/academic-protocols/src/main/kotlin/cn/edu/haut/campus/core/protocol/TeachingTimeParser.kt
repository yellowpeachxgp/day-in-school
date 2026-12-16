package cn.edu.haut.campus.core.protocol

/** 表格单列和合并时间列共用范围规则。合并列必须用“节”和“周”划清数字的含义。 */
internal object TeachingTimeParser {
    private const val MAX_FIELD_LENGTH = 512
    private val weekdayPrefix = Regex("""^(?:星期|礼拜|周)\s*([一二三四五六日天]|[1-7](?!\d))""")
    private val sectionRange = Regex("""第?\s*(\d{1,2})(?:\s*[-~～至—]\s*(\d{1,2}))?""")
    private val weekRange = Regex(
        """第?\s*(\d{1,2})(?:\s*[-~～至—]\s*(\d{1,2}))?\s*(周?)\s*([单双]周?|\([单双]周?\)|（[单双]周?）)?"""
    )

    fun weekday(raw: String?): Int? {
        if (raw == null || raw.length > MAX_FIELD_LENGTH) return null
        val value = raw.trim()
        if (value.length == 2 && value[0] == '0' && value[1] in '1'..'7') return value[1] - '0'
        val day = weekdayPrefix.find(value)?.groupValues?.get(1)?.single()
            ?: value.singleOrNull() ?: return null
        return when (day) {
            in '1'..'7' -> day - '0'
            '天' -> 7
            else -> "一二三四五六日".indexOf(day).takeIf { it >= 0 }?.plus(1)
        }
    }

    fun sections(raw: String?): IntRange? {
        if (raw == null || raw.length > MAX_FIELD_LENGTH) return null
        val field = raw.trim().removeSuffix("节").trim()
        val match = sectionRange.matchEntire(field) ?: return null
        val start = match.groupValues[1].toInt()
        val end = match.groupValues[2].toIntOrNull() ?: start
        return if (start in 1..60 && end in start..60) start..end else null
    }

    fun scheduleSections(raw: String?): IntRange? {
        if (raw == null || raw.length > MAX_FIELD_LENGTH) return null
        // 单节后面的周次区间不能充当节次区间。
        val label = raw.substringBefore('节').trim()
        return sections(label.replaceFirst(weekdayPrefix, ""))
    }

    fun scheduleWeeks(raw: String?): Set<Int> {
        if (raw == null || raw.length > MAX_FIELD_LENGTH) return emptySet()
        val clause = raw.substringAfter('节')
        return if ('周' in clause) weeks(clause) else emptySet()
    }

    /** “1-4,6周(双)”共用单双周标记，“1-4周,6-9周(双)”则分段计算。 */
    fun weeks(raw: String?): Set<Int> {
        if (raw == null || raw.length > MAX_FIELD_LENGTH) return emptySet()
        val weeks = sortedSetOf<Int>()
        val pending = mutableSetOf<Int>()
        for (part in raw.split(',', '，', '、', ';', '；')) {
            val match = weekRange.matchEntire(part.trim()) ?: return emptySet()
            val start = match.groupValues[1].toInt()
            val end = match.groupValues[2].toIntOrNull() ?: start
            if (start !in 1..80 || end !in start..80) return emptySet()
            pending.addAll(start..end)
            val parity = match.groupValues[4]
            if (match.groupValues[3].isEmpty() && parity.isEmpty()) continue
            if ('单' in parity) pending.removeAll { it % 2 == 0 }
            if ('双' in parity) pending.removeAll { it % 2 == 1 }
            if (pending.isEmpty()) return emptySet()
            weeks.addAll(pending)
            pending.clear()
        }
        weeks.addAll(pending)
        return weeks
    }
}
