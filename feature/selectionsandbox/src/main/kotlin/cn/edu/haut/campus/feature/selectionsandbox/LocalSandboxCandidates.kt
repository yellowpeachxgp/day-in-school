package cn.edu.haut.campus.feature.selectionsandbox

import cn.edu.haut.campus.core.selection.ClassSlot
import cn.edu.haut.campus.core.selection.CourseOffering
import cn.edu.haut.campus.core.selection.TeachingClass
import cn.edu.haut.campus.core.selection.TeachingWeeks
import cn.edu.haut.campus.core.solver.TeachingTimeGrid
import java.math.BigDecimal

internal class LocalCandidateInputException(message: String) : IllegalArgumentException(message)

/** 只解释用户显式填入的课次；容量保持未知，课程编号可用于精确匹配培养方案。 */
internal object LocalSandboxCandidates {
    const val MAX_LENGTH = 24_000
    private const val MAX_ROWS = 120
    private val weekRange = Regex("""([0-9]{1,2})(?:-([0-9]{1,2}))?""")
    private val creditFormat = Regex("""[0-9]{1,3}(?:\.[0-9]{1,3})?""")

    fun parse(text: String, termId: String, grid: TeachingTimeGrid): List<CourseOffering> {
        if (text.length > MAX_LENGTH) throw LocalCandidateInputException("候选文本过长")
        val courses = linkedMapOf<String, CandidateCourse>()
        var rows = 0
        text.lineSequence().forEachIndexed { index, line ->
            if (line.isBlank()) return@forEachIndexed
            fun invalid(reason: String): Nothing =
                throw LocalCandidateInputException("第 ${index + 1} 行：$reason")

            if (++rows > MAX_ROWS) invalid("最多输入 $MAX_ROWS 个上课时段")
            val fields = line.split('|', '｜').map(String::trim)
            if (fields.size !in 7..9) invalid("请填写七列必填项，课程号和教室可留空")
            if (fields.any { field -> field.length > 80 || field.any { it.isISOControl() } }) {
                invalid("每列须在 80 字以内，且不能含控制字符")
            }
            val (name, className, creditText, day, first) = fields
            if (name.isEmpty() || className.isEmpty()) invalid("需要课程名和教学班名称")
            if (!creditFormat.matches(creditText)) invalid("请填写非负学分，最多保留三位小数")
            val credits = BigDecimal(creditText).stripTrailingZeros()
            val weekday = day.toIntOrNull()?.takeIf { it in 1..7 } ?: invalid("星期须在 1 到 7 之间")
            val start = first.toIntOrNull()?.takeIf { it in 1..grid.sectionsPerDay } ?: invalid("起节超出当前学期作息")
            val end = fields[5].toIntOrNull()?.takeIf { it in start..grid.sectionsPerDay } ?: invalid("止节超出作息或早于起节")
            val weeks = fields[6].split(',', '，').flatMap { value ->
                val match = weekRange.matchEntire(value.trim()) ?: invalid("周次须用数字或范围，多个范围用逗号分隔")
                val from = match.groupValues[1].toInt()
                val through = match.groupValues[2].toIntOrNull() ?: from
                if (from !in 1..grid.weekCount || through !in from..grid.weekCount) invalid("周次超出当前学期")
                from..through
            }
            val code = fields.getOrNull(7)?.ifEmpty { null }
            val room = fields.getOrNull(8)?.ifEmpty { null }
            val id = if (code == null) "local-name:$name" else "local-code:$code"
            val course = courses.getOrPut(id) { CandidateCourse(name, code, credits) }
            if (name != course.name || credits != course.credits) invalid("同一课程的名称和学分须一致")
            val slots = course.classes.getOrPut(className) { mutableListOf() }
            val slot = ClassSlot(weekday, start, end, TeachingWeeks.of(weeks), room)
            if (slots.any { it.sharesSectionWith(slot) && it.weeks.intersects(slot.weeks) }) {
                invalid("同一教学班的上课时段重叠")
            }
            slots.add(slot)
        }
        return courses.map { (id, course) ->
            CourseOffering(
                id = id,
                name = course.name,
                termId = termId,
                roundId = "本地沙盘",
                courseCode = course.code,
                credits = course.credits,
                classes = course.classes.map { (name, slots) -> TeachingClass(name, id, name, slots = slots.toList()) }
            )
        }
    }

    private class CandidateCourse(val name: String, val code: String?, val credits: BigDecimal) {
        val classes = linkedMapOf<String, MutableList<ClassSlot>>()
    }
}
