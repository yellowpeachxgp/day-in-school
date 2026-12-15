package cn.edu.haut.campus.core.plan

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanningSheetsTest {
    private val header = "课程名,类别,要求组,组要求学分,课程号,替代课程,原课程,先修课,开课季"
    private val text = header + "\n算法,必修,专业基础,5,A,B:高级算法,C:算法旧称,数学,秋季\n数学,必修,专业基础,5,M,,,,春季"

    @Test fun reorderedColumnsKeepRulesAndSeparateMajors() {
        val rows = PlanningSheets.rows("\uFEFF" + text)
        fun make(major: String) = PlanningSheets.preview(rows, PlanningSheets.mapping(rows.first()), major, "2025", "一版")
        val plan = make("计算机")
        assertNotEquals(plan.id, make("数学").id)
        val restored = TrainingPlanCodec.fromJson(TrainingPlanCodec.toCanonicalText(plan))
        assertEquals("B", restored.substitutions.single().course.code)
        assertEquals("C", restored.renames.single().was.code)
        val report = DegreeAuditor.audit(restored, emptyList(), emptyList(), LocalDate.of(2026, 12, 16))
        assertEquals(5, report.totalRemainingCredits.toInt())
        assertTrue(report.gaps.any { gap -> gap.pendingCourses.any { it.name == "算法" } })
        assertTrue(report.toPlanningCsv().contains("算法"))
    }

    @Test fun conflictingGroupStopsBeforeSavingAndLocatesRow() {
        val rows = PlanningSheets.rows(text.replace("5,M", "6,M"))
        val error = runCatching {
            PlanningSheets.preview(rows, PlanningSheets.mapping(rows.first()), "计算机", "2025", "一版")
        }.exceptionOrNull()
        assertTrue(error?.message.orEmpty().contains("第 3 行"))
        assertEquals("\"'=A1\",\"a,b\"", PlanningSheets.exportRow("=A1", "a,b"))
    }
}
