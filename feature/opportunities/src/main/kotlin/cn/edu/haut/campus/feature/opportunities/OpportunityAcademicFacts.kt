package cn.edu.haut.campus.feature.opportunities

import cn.edu.haut.campus.core.guide.OpportunityRequirementFact
import cn.edu.haut.campus.core.guide.RequirementFactSource
import cn.edu.haut.campus.core.guide.RequirementSatisfaction
import cn.edu.haut.campus.core.model.AttemptType
import cn.edu.haut.campus.core.model.GradeAttempt
import cn.edu.haut.campus.core.packages.datapack.DisDatapackItem
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.Clock
import java.time.LocalDate

/**
 * 成绩库到机会资格事实的保守映射。
 *
 * datapack v1 只有 computable 布尔位，没有机器可执行的 expression。因此这里只接受
 * 当前 HAUT 草稿包中语义明确的三个 requirement id；未知 computable id 一律不给事实，
 * 让 evaluator 保持 NEEDS_VERIFICATION，绝不把猜测写成 COMPUTED。
 */
object OpportunityAcademicFactComputer {

    fun compute(
        item: DisDatapackItem.OpportunityCatalog,
        attempts: List<GradeAttempt>,
        officialGpa: BigDecimal?,
        clock: Clock
    ): Map<String, OpportunityRequirementFact> {
        val today = LocalDate.now(clock)
        val recordedAt = clock.instant()
        return item.requirements.filter { it.computable }.mapNotNull { requirement ->
            val evaluated = when (requirement.id) {
                "no-failed-course" -> evaluateNoFailedCourse(attempts, today)
                "gpa-3" -> evaluateGpaAtLeastThree(attempts, officialGpa)
                "academic-result" -> evaluateGraduateAcademicResult(attempts)
                else -> null
            } ?: return@mapNotNull null
            if (evaluated.first == RequirementSatisfaction.UNKNOWN) {
                // UNKNOWN 是缺证据，不是计算结论；绝不持久化/展示为 COMPUTED。
                return@mapNotNull null
            }
            requirement.id to OpportunityRequirementFact(
                satisfaction = evaluated.first,
                source = RequirementFactSource.COMPUTED,
                note = evaluated.second,
                recordedAt = recordedAt
            )
        }.toMap()
    }

    private fun evaluateNoFailedCourse(
        attempts: List<GradeAttempt>,
        today: LocalDate
    ): Pair<RequirementSatisfaction, String> {
        val academicYear = latestCompleteAcademicYear(attempts, today)
            ?: return RequirementSatisfaction.UNKNOWN to "成绩库没有已完成学年的成绩记录，无法计算“无不及格科目”"
        val rows = attempts.filter { it.academicYear == academicYear }
        if (rows.isEmpty()) {
            return RequirementSatisfaction.UNKNOWN to "成绩库没有 " + academicYear + " 学年记录，无法计算“无不及格科目”"
        }
        val failed = rows.filter { !it.passed }
        return if (failed.isNotEmpty()) {
            RequirementSatisfaction.NOT_SATISFIED to
                "成绩库 " + academicYear + " 学年存在未通过记录：" + failed.joinToString("、") { it.name }.take(120)
        } else {
            RequirementSatisfaction.SATISFIED to
                "成绩库 " + academicYear + " 学年 " + rows.size + " 条记录均未标记未通过；排名、处分等其他条件仍需核实"
        }
    }

    private fun evaluateGpaAtLeastThree(
        attempts: List<GradeAttempt>,
        officialGpa: BigDecimal?
    ): Pair<RequirementSatisfaction, String> {
        if (officialGpa != null) {
            val satisfied = officialGpa >= BigDecimal("3.0")
            return satisfaction(satisfied) to "教务官方累计 GPA=" + officialGpa.stripTrailingZeros().toPlainString() + "；未计算排名条件"
        }
        val relevant = attempts.filter {
            it.credits > BigDecimal.ZERO && it.attemptType != AttemptType.EXEMPT &&
                it.attemptType != AttemptType.DEFERRED && it.attemptType != AttemptType.PASS_FAIL
        }
        if (relevant.isEmpty()) {
            return RequirementSatisfaction.UNKNOWN to "没有可用于 GPA 判断的成绩记录"
        }
        if (relevant.any { it.gradePoint == null }) {
            return RequirementSatisfaction.UNKNOWN to "部分计入课程缺少教务课程绩点，不按未核验公式猜测 GPA"
        }
        if (relevant.groupBy { it.courseKey }.values.any { it.size > 1 }) {
            return RequirementSatisfaction.UNKNOWN to "存在重修/补考重复课程，数据包未声明取次规则，GPA 保持待核实"
        }
        val credits = relevant.fold(BigDecimal.ZERO) { acc, row -> acc + row.credits }
        if (credits <= BigDecimal.ZERO) {
            return RequirementSatisfaction.UNKNOWN to "计入 GPA 的学分为 0，无法计算"
        }
        val weighted = relevant.fold(BigDecimal.ZERO) { acc, row ->
            acc + row.credits.multiply(row.gradePoint!!)
        }.divide(credits, 4, RoundingMode.HALF_UP)
        return satisfaction(weighted >= BigDecimal("3.0")) to
            "按成绩库全部带教务课程绩点记录加权 GPA=" + weighted.stripTrailingZeros().toPlainString() + "；不是教务官方汇总"
    }

    private fun evaluateGraduateAcademicResult(
        attempts: List<GradeAttempt>
    ): Pair<RequirementSatisfaction, String> {
        if (attempts.isEmpty()) {
            return RequirementSatisfaction.UNKNOWN to "成绩库为空，无法计算研究生学业成绩条件"
        }
        if (attempts.any { !it.passed }) {
            return RequirementSatisfaction.NOT_SATISFIED to "成绩库存在未通过记录，不满足“无不合格记录”"
        }
        if (attempts.any { it.attemptType == AttemptType.RETAKE || it.attemptType == AttemptType.MAKEUP }) {
            return RequirementSatisfaction.NOT_SATISFIED to "成绩库存在补考或重修记录，不满足“无重修记录”"
        }
        val scored = attempts.filter { it.credits > BigDecimal.ZERO }
        if (scored.isEmpty() || scored.any { it.numericScore == null }) {
            return RequirementSatisfaction.UNKNOWN to "部分课程缺少数值成绩，无法计算平均分与单科下限"
        }
        val below70 = scored.filter { it.numericScore!! < BigDecimal("70") }
        if (below70.isNotEmpty()) {
            return RequirementSatisfaction.NOT_SATISFIED to
                "存在单科低于 70 分：" + below70.joinToString("、") { it.name }.take(120)
        }
        val credits = scored.fold(BigDecimal.ZERO) { acc, row -> acc + row.credits }
        val average = scored.fold(BigDecimal.ZERO) { acc, row ->
            acc + row.credits.multiply(row.numericScore!!)
        }.divide(credits, 4, RoundingMode.HALF_UP)
        return satisfaction(average >= BigDecimal("80")) to
            "按成绩库学分加权平均分=" + average.stripTrailingZeros().toPlainString() + "，单科均不低于 70；科研与表现条件仍需核实"
    }

    private fun satisfaction(value: Boolean): RequirementSatisfaction =
        if (value) RequirementSatisfaction.SATISFIED else RequirementSatisfaction.NOT_SATISFIED

    private fun latestCompleteAcademicYear(attempts: List<GradeAttempt>, today: LocalDate): String? {
        val years = attempts.mapNotNull { row ->
            ACADEMIC_YEAR.matchEntire(row.academicYear)?.let { match ->
                val start = match.groupValues[1].toInt()
                val end = match.groupValues[2].toInt()
                Triple(row.academicYear, start, end)
            }
        }
        return years.filter { !today.isBefore(LocalDate.of(it.third, 8, 1)) }
            .maxByOrNull { it.second }
            ?.first
    }

    private val ACADEMIC_YEAR = Regex("^(\\d{4})-(\\d{4})$")
}
