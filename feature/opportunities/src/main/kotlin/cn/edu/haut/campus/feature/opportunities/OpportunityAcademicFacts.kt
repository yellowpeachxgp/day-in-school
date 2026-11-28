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
        val academicYear = expectedCompletedAcademicYear(today)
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
            return satisfaction(satisfied) to "教务官方累计 GPA " + (if (satisfied) "已达到" else "未达到") + " 3.0 阈值；未计算排名条件，数值不在机会中心展示"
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
        val satisfied = weighted >= BigDecimal("3.0")
        return satisfaction(satisfied) to
            "按成绩库全部带教务课程绩点记录加权判断，GPA " + (if (satisfied) "已达到" else "未达到") + " 3.0 阈值；不是教务官方汇总，数值不在机会中心展示"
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
        val satisfied = average >= BigDecimal("80")
        return satisfaction(satisfied) to
            "按成绩库学分加权判断，平均分 " + (if (satisfied) "已达到" else "未达到") + " 80 阈值且单科均不低于 70；科研与表现条件仍需核实，数值不在机会中心展示"
    }

    private fun satisfaction(value: Boolean): RequirementSatisfaction =
        if (value) RequirementSatisfaction.SATISFIED else RequirementSatisfaction.NOT_SATISFIED

    /**
     * 奖助类“参评/评选年度”按当前日期前一个已结束学年解释。若成绩库没有该学年，
     * 只能算缺证据；不得倒退到更旧学年冒充当前资格证据。
     */
    private fun expectedCompletedAcademicYear(today: LocalDate): String {
        val endYear = if (today.isBefore(LocalDate.of(today.year, 8, 1))) today.year - 1 else today.year
        return (endYear - 1).toString() + "-" + endYear
    }
}
