package cn.edu.haut.campus.core.protocol.kingosoft

import cn.edu.haut.campus.core.protocol.TeachingTimeParser
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime

/**
 * UNVERIFIED：青果课表网格与学期下拉里常见的文本解析。
 * 认不出就返回 null / 空集合，绝不回填"1-16 周"这类默认值。
 */
internal object KingosoftParsers {

    fun weekday(raw: String?): Int? = TeachingTimeParser.weekday(raw)

    // 青果网格首列可能是“第一大节”加换行后的具体节次。
    fun sections(raw: String?): IntRange? = TeachingTimeParser.sections(raw?.trim()?.substringAfterLast('\n'))

    fun weeks(raw: String?): Set<Int> = TeachingTimeParser.weeks(raw)

    fun decimal(raw: String?): BigDecimal? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        return runCatching { BigDecimal(value) }.getOrNull()
    }

    fun date(raw: String?): LocalDate? {
        val value = raw?.trim().orEmpty()
        val match = Regex("(\\d{4})\\s*[-/年]\\s*(\\d{1,2})\\s*[-/月]\\s*(\\d{1,2})").find(value) ?: return null
        val year = match.groupValues[1].toIntOrNull() ?: return null
        val month = match.groupValues[2].toIntOrNull() ?: return null
        val day = match.groupValues[3].toIntOrNull() ?: return null
        return runCatching { LocalDate.of(year, month, day) }.getOrNull()
    }

    /** 取第 index 个 HH:mm 时刻（0=开始，1=结束）；缺失返回 null。 */
    fun clock(raw: String?, index: Int): LocalTime? {
        val value = raw?.trim().orEmpty()
        val match = Regex("(\\d{1,2}):(\\d{2})").findAll(value).elementAtOrNull(index) ?: return null
        val hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        return runCatching { LocalTime.of(hour, minute) }.getOrNull()
    }

    fun academicYear(raw: String?): Int? {
        val value = raw?.trim().orEmpty()
        val match = Regex("(\\d{4})\\s*[-—~至]\\s*(\\d{4})").find(value) ?: return null
        return match.groupValues[1].toIntOrNull()
    }

    fun termOrdinal(raw: String?): Int? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        val chinese = mapOf('一' to 1, '二' to 2, '三' to 3)
        val match = Regex("第\\s*([一二三123])\\s*学期").find(value)
        if (match != null) {
            val token = match.groupValues[1]
            return token.toIntOrNull() ?: chinese[token.firstOrNull()]
        }
        return value.trim().toIntOrNull()?.takeIf { it in 1..3 }
    }

    /** "2026-2027-1" → ("2026-2027", "1")；不是"学年-学期"形式时返回 null。 */
    fun splitTermId(sourceId: String): Pair<String, String>? {
        val year = sourceId.substringBeforeLast('-', "")
        val term = sourceId.substringAfterLast('-', "")
        if (!Regex("\\d{4}-\\d{4}").matches(year)) return null
        if (term.toIntOrNull()?.let { it in 1..3 } != true) return null
        return year to term
    }
}
