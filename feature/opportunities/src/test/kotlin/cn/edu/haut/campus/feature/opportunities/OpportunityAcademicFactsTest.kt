package cn.edu.haut.campus.feature.opportunities

import cn.edu.haut.campus.core.guide.EligibilityState
import cn.edu.haut.campus.core.guide.OpportunityEligibilityEvaluator
import cn.edu.haut.campus.core.guide.RequirementFactSource
import cn.edu.haut.campus.core.guide.RequirementSatisfaction
import cn.edu.haut.campus.core.model.AttemptType
import cn.edu.haut.campus.core.model.CourseCategory
import cn.edu.haut.campus.core.model.GradeAttempt
import cn.edu.haut.campus.core.packages.datapack.DisDatapackItem
import cn.edu.haut.campus.core.packages.datapack.OpportunityCategory
import cn.edu.haut.campus.core.packages.datapack.OpportunityRequirement
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class OpportunityAcademicFactsTest {
    private val clock = Clock.fixed(Instant.parse("2026-11-28T12:00:00Z"), ZoneOffset.UTC)

    @Test
    fun noFailedCourseUsesExpectedEvaluationAcademicYearAsComputedEvidence() {
        val item = itemWithRequirements(listOf(OpportunityRequirement("no-failed-course", "无不及格", computable = true)))
        val facts = OpportunityAcademicFactComputer.compute(
            item,
            attempts = listOf(grade("MATH", passed = true, academicYear = "2025-2026")),
            officialGpa = null,
            clock = clock
        )

        val fact = facts.getValue("no-failed-course")
        assertEquals(RequirementSatisfaction.SATISFIED, fact.satisfaction)
        assertEquals(RequirementFactSource.COMPUTED, fact.source)
    }

    @Test
    fun failedAttemptComputesNotSatisfiedButEmptyEvidenceStaysUnknown() {
        val item = itemWithRequirements(listOf(OpportunityRequirement("no-failed-course", "无不及格", computable = true)))
        val failedFacts = OpportunityAcademicFactComputer.compute(
            item,
            attempts = listOf(grade("MATH", passed = false, academicYear = "2025-2026")),
            officialGpa = null,
            clock = clock
        )
        assertEquals(RequirementSatisfaction.NOT_SATISFIED, failedFacts.getValue("no-failed-course").satisfaction)

        val emptyFacts = OpportunityAcademicFactComputer.compute(item, emptyList(), null, clock)
        assertFalse(emptyFacts.containsKey("no-failed-course"))
        val assessment = OpportunityEligibilityEvaluator.assess(item, emptyFacts)
        assertEquals(EligibilityState.NEEDS_VERIFICATION, assessment.baseState)
    }

    @Test
    fun olderAcademicYearDoesNotSubstituteForMissingEvaluationYear() {
        val item = itemWithRequirements(listOf(OpportunityRequirement("no-failed-course", "无不及格", computable = true)))
        val facts = OpportunityAcademicFactComputer.compute(
            item,
            attempts = listOf(grade("MATH", passed = true, academicYear = "2024-2025")),
            officialGpa = null,
            clock = clock
        )

        assertFalse(facts.containsKey("no-failed-course"))
        assertEquals(EligibilityState.NEEDS_VERIFICATION, OpportunityEligibilityEvaluator.assess(item, facts).baseState)
    }

    @Test
    fun gpaUsesOfficialSnapshotWhenPresentAndDoesNotGuessAcrossRetakes() {
        val item = itemWithRequirements(listOf(OpportunityRequirement("gpa-3", "GPA 3.0", computable = true)))
        val official = OpportunityAcademicFactComputer.compute(item, emptyList(), BigDecimal("3.10"), clock)
        assertEquals(RequirementSatisfaction.SATISFIED, official.getValue("gpa-3").satisfaction)
        assertFalse(official.getValue("gpa-3").note.orEmpty().contains("3.10"))

        val retakes = listOf(
            grade("MATH", academicYear = "2025-2026", gradePoint = "1.0"),
            grade("MATH", academicYear = "2025-2026", gradePoint = "4.0", attemptType = AttemptType.RETAKE)
        )
        val duplicated = OpportunityAcademicFactComputer.compute(item, retakes, null, clock)
        assertFalse(duplicated.containsKey("gpa-3"))
    }

    @Test
    fun nearThresholdDoesNotRoundIntoEligibility() {
        val item = itemWithRequirements(listOf(OpportunityRequirement("gpa-3", "绩点达到 3.0", computable = true)))
        for ((gradePoint, result) in listOf("2.99999" to RequirementSatisfaction.NOT_SATISFIED,
            "3.0" to RequirementSatisfaction.SATISFIED)) {
            val row = grade("MATH", academicYear = "2025-2026", gradePoint = gradePoint)
            val facts = OpportunityAcademicFactComputer.compute(item, listOf(row), null, clock)
            assertEquals(result, facts.getValue("gpa-3").satisfaction)
        }
    }

    @Test
    fun unknownComputableRequirementIdGetsNoComputedFact() {
        val item = itemWithRequirements(listOf(OpportunityRequirement("future-expression", "未来机器规则", computable = true)))
        val facts = OpportunityAcademicFactComputer.compute(
            item,
            attempts = listOf(grade("MATH", passed = true, academicYear = "2025-2026")),
            officialGpa = null,
            clock = clock
        )

        assertFalse(facts.containsKey("future-expression"))
        assertEquals(EligibilityState.NEEDS_VERIFICATION, OpportunityEligibilityEvaluator.assess(item, facts).baseState)
    }

    private fun itemWithRequirements(requirements: List<OpportunityRequirement>): DisDatapackItem.OpportunityCatalog =
        DisDatapackItem.OpportunityCatalog(
            id = "demo",
            title = "测试机会",
            category = OpportunityCategory.SCHOLARSHIP,
            requirements = requirements,
            materials = emptyList()
        )

    private fun grade(
        courseKey: String,
        passed: Boolean = true,
        academicYear: String,
        gradePoint: String = "3.5",
        attemptType: AttemptType = AttemptType.NORMAL
    ) = GradeAttempt(
        id = courseKey + "-" + attemptType.name,
        termId = academicYear + "-1",
        academicYear = academicYear,
        termNumber = 1,
        courseKey = courseKey,
        name = "课程" + courseKey,
        category = CourseCategory.COMPULSORY,
        credits = BigDecimal("3.0"),
        rawGrade = if (passed) "85" else "50",
        numericScore = BigDecimal(if (passed) "85" else "50"),
        gradePoint = BigDecimal(gradePoint),
        attemptType = attemptType,
        passed = passed,
        syncedAt = Instant.parse("2026-11-01T00:00:00Z")
    )
}
