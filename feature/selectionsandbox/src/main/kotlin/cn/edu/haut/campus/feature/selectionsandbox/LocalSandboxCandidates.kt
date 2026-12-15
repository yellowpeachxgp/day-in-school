package cn.edu.haut.campus.feature.selectionsandbox

import cn.edu.haut.campus.core.plan.PlanningSheets
import cn.edu.haut.campus.core.selection.ClassCapacity
import cn.edu.haut.campus.core.selection.ClassSlot
import cn.edu.haut.campus.core.selection.CourseOffering
import cn.edu.haut.campus.core.selection.TeachingClass
import cn.edu.haut.campus.core.selection.TeachingWeeks
import cn.edu.haut.campus.core.selectionsandbox.localOfferingIdForCode
import cn.edu.haut.campus.core.solver.TeachingTimeGrid
import java.math.BigDecimal

internal class LocalCandidateInputException(message: String) : IllegalArgumentException(message)

/** 文件和手填均以教学班归并课次。容量缺失保持未知，课程号优先用于匹配。 */
internal object LocalSandboxCandidates {
    const val MAX_LENGTH = 24_000
    private const val MAX_ROWS = 120
    private val weekRange = Regex("""([0-9]{1,2})(?:-([0-9]{1,2}))?""")
    private val creditFormat = Regex("""[0-9]{1,3}(?:\.[0-9]{1,3})?""")

    val headings = listOf("课程名", "教学班", "学分", "星期", "起节", "止节", "周次", "课程号", "教室", "容量", "已选", "先修课")

    fun fromSheet(text: String): String {
        val rows = PlanningSheets.rows(text)
        require(rows.size in 2..(MAX_ROWS + 1)) { "表格需要表头和 1 至 120 行课次" }
        val aliases = mapOf("课程名称" to "课程名", "班号" to "教学班", "上课地点" to "教室",
            "课程代码" to "课程号", "开始节" to "起节", "结束节" to "止节", "已选人数" to "已选")
        val header = rows.first().map { aliases[it] ?: it }
        val seen = mutableSetOf<String>()
        header.filter { it in headings }.forEach { name ->
            require(seen.add(name)) { "表格中的「$name」列重复，请只保留一列" }
        }
        headings.take(7).forEach { require(it in header) { "表格缺少「" + it + "」列" } }
        val columns = headings.map { header.indexOf(it) }
        return rows.drop(1).mapIndexed { index, row ->
            require(row.size == header.size) { "第 " + (index + 2) + " 行列数与表头不一致" }
            format(columns.map { row.getOrNull(it).orEmpty() })
        }.joinToString("\n").also { require(it.length <= MAX_LENGTH) { "候选文本过长，请拆分导入" } }
    }

    fun format(fields: List<String>): String {
        require(fields.size == headings.size && fields.none { field ->
            field.any { it == '|' || it == '｜' || it.isISOControl() }
        }) { "单元格不能包含竖线或换行" }
        return fields.joinToString("|") { it.trim() }.trimEnd('|')
    }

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
            if (fields.size !in 7..12) invalid("请按表头填写七列必填项，最多十二列")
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
            val id = if (code == null) "local-name:$name" else localOfferingIdForCode(code)
            val course = courses.getOrPut(id) { CandidateCourse(name, code, credits) }
            if (name != course.name || credits != course.credits) invalid("同一课程的名称和学分须一致")
            val total = fields.getOrNull(9).orEmpty()
            val selected = fields.getOrNull(10).orEmpty()
            if (total.isNotEmpty() || selected.isNotEmpty()) {
                val capacity = ClassCapacity.Known(
                    total.toIntOrNull()?.takeIf { it >= 0 } ?: invalid("容量和已选人数请成对填写非负整数"),
                    selected.toIntOrNull()?.takeIf { it >= 0 } ?: invalid("容量和已选人数请成对填写非负整数")
                )
                if (course.capacities.getOrPut(className) { capacity } != capacity) invalid("同班各课次的余量不一致")
            }
            val prerequisites = fields.getOrNull(11).orEmpty().split(';', '；').map(String::trim).filter(String::isNotBlank)
            if (prerequisites.isNotEmpty()) {
                if (course.prerequisites.isNotEmpty() && course.prerequisites != prerequisites) invalid("同一课程的先修要求不一致")
                course.prerequisites = prerequisites
            }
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
                prerequisites = course.prerequisites,
                classes = course.classes.map { (name, slots) ->
                    TeachingClass(name, id, name, capacity = course.capacities[name] ?: ClassCapacity.Unknown, slots = slots.toList())
                }
            )
        }
    }

    private class CandidateCourse(val name: String, val code: String?, val credits: BigDecimal) {
        val capacities = mutableMapOf<String, ClassCapacity>()
        var prerequisites: List<String> = emptyList()
        val classes = linkedMapOf<String, MutableList<ClassSlot>>()
    }
}
