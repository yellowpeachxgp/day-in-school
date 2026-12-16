package cn.edu.haut.campus.core.protocol.eams

import cn.edu.haut.campus.core.protocol.TeachingTimeParser
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime

/**
 * UNVERIFIED：EAMS 页面里常见的"星期/节次/周次/学分/时刻"文本解析。
 * 解析失败返回 null 或空集合，不填充默认值。
 */
internal object EamsParsers {

    fun weekday(raw: String?): Int? = TeachingTimeParser.weekday(raw)

    fun sections(raw: String?): IntRange? = TeachingTimeParser.sections(raw)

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

    fun clock(raw: String?): LocalTime? {
        val value = raw?.trim().orEmpty()
        val match = Regex("(\\d{1,2}):(\\d{2})").find(value) ?: return null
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
}
