package cn.edu.haut.campus.core.selectionsandbox

import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.plan.AuditReport
import cn.edu.haut.campus.core.plan.PlanCourseRef
import cn.edu.haut.campus.core.plan.Provenance
import cn.edu.haut.campus.core.plan.RequirementGap
import cn.edu.haut.campus.core.plan.RequirementKind
import cn.edu.haut.campus.core.selection.ClassCapacity
import cn.edu.haut.campus.core.selection.ClassSlot
import cn.edu.haut.campus.core.selection.CourseOffering
import cn.edu.haut.campus.core.selection.DraftEntry
import cn.edu.haut.campus.core.selection.SelectionDraft
import cn.edu.haut.campus.core.selection.SelectionScope
import cn.edu.haut.campus.core.selection.TeachingClass
import cn.edu.haut.campus.core.selection.TeachingWeeks
import cn.edu.haut.campus.core.solver.PeriodTime
import cn.edu.haut.campus.core.solver.PrecomputedTravelTimeMatrix
import cn.edu.haut.campus.core.solver.SolveResult
import cn.edu.haut.campus.core.solver.SolverLocation
import cn.edu.haut.campus.core.solver.TeachingTimeGrid
import cn.edu.haut.campus.core.solver.TravelPair
import cn.edu.haut.campus.core.solver.TravelTimeEstimate
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** PR#169 独立审阅探针：指标展开与 DegreeAuditor 显式代码冲突语义。 */
class CourseSandboxReviewProbeTest {
    private val scope = SchoolAccountScope(SchoolId("probe-school"), AccountId("probe-acct"), ProfileId("probe-prof"))
    private val termId = "2026-spring"

    @Test
    fun explicitCodeConflictMustNotSatisfyDegreeGapEvenWhenNamesMatch() {
        val mismatch = courseOffering(
            id = "off-code-mismatch",
            classId = "code-mismatch-a",
            name = "程序设计基础",
            courseCode = "CS102",
            credits = "3",
            weeks = setOf(1),
            startSection = 1,
            endSection = 2,
            room = "A101"
        )
        val matches = CourseSandboxPlanner.matchRequirements(
            offerings = listOf(mismatch),
            auditReport = audit(PlanCourseRef("CS101", "程序设计基础"))
        )

        assertTrue(
            "DegreeAuditor 语义下同名不同显式代码是硬冲突，不得按名称补缺口；实际匹配=" + matches,
            matches.isEmpty()
        )
    }

    @Test
    fun sparseKnownWeeksExpandOnlyConcreteWeeksForMetrics() {
        val input = metricInput(weeksA = setOf(1, 3), weeksB = setOf(1, 3), weekCount = 4)
        val evaluation = CourseSandboxPlanner.evaluate(input)

        assertTrue("探针固定草稿应可行", evaluation.solveResult is SolveResult.Solutions)
        val metrics = evaluation.generatedPlans.single().metrics
        assertEquals("早八只应计第 1/3 周两次", 2, metrics.early8Count)
        assertEquals("空档每周 20 分钟，只展开两周", 40L, metrics.gapMinutes)
        assertEquals("通勤每周 8 分钟，只展开两周", 16L, metrics.travelMinutes)
        assertEquals("每日并集节次为 1-4 共 4 节", 4, metrics.maxDailySections)
        assertEquals(0, metrics.unknownTravelPairs)
    }

    @Test
    fun disjointWeeksDoNotCreateGapOrTravelPairs() {
        val input = metricInput(weeksA = setOf(1), weeksB = setOf(2), weekCount = 4)
        val evaluation = CourseSandboxPlanner.evaluate(input)

        assertTrue("不同周次同节段不冲突", evaluation.solveResult is SolveResult.Solutions)
        val metrics = evaluation.generatedPlans.single().metrics
        assertEquals(1, metrics.early8Count)
        assertEquals("两门课不在同一教学周，不能产生空档", 0L, metrics.gapMinutes)
        assertEquals("两门课不在同一教学周，不能产生通勤", 0L, metrics.travelMinutes)
        assertEquals(2, metrics.maxDailySections)
    }

    @Test
    fun emptyScheduleMustNotConsumeUserFacingSolutionBudget() {
        val base = metricInput(weeksA = setOf(1), weeksB = setOf(1), weekCount = 1)
        val input = base.copy(
            draft = SelectionDraft(
                scope = SelectionScope(scope.schoolId, scope.accountId, termId),
                revision = 0,
                entries = emptyList()
            ),
            constraints = base.constraints.copy(creditMinimum = BigDecimal.ZERO, maxSolutions = 3)
        )

        val evaluation = CourseSandboxPlanner.evaluate(input)
        val result = evaluation.solveResult

        assertTrue(result is SolveResult.Solutions)
        assertEquals(
            "用户选择 3 个方案时应看到 3 个非空候选；空表不得占用求解 top-k 名额，raw=" +
                (result as SolveResult.Solutions).ranked.map { it.selections.map { sel -> sel.option.offeringId + "/" + sel.option.id } },
            3,
            evaluation.generatedPlans.size
        )
    }

    @Test
    fun duplicateTeachingClassIdsAcrossOfferingsMustRemainSolvable() {
        val input = metricInput(weeksA = setOf(1), weeksB = setOf(1), weekCount = 1).copy(
            offerings = listOf(
                courseOffering("off-a", "01", "程序设计基础", "CS101", "3", setOf(1), 1, 2, "A101"),
                courseOffering("off-b", "01", "音乐欣赏", "MUS101", "1", setOf(1), 3, 4, "B201")
            ),
            draft = SelectionDraft(
                scope = SelectionScope(scope.schoolId, scope.accountId, termId),
                revision = 0,
                entries = listOf(
                    DraftEntry("off-a", "程序设计基础", "01", slots = listOf(ClassSlot(1, 1, 2, TeachingWeeks.of(setOf(1)), "A101"))),
                    DraftEntry("off-b", "音乐欣赏", "01", slots = listOf(ClassSlot(1, 3, 4, TeachingWeeks.of(setOf(1)), "B201")))
                )
            )
        )

        val evaluation = CourseSandboxPlanner.evaluate(input)

        assertTrue(
            "教学班 ID 只保证同一 offering 内唯一；跨课程重复时沙盘不得整单崩溃",
            evaluation.solveResult is SolveResult.Solutions
        )
    }

    @Test
    fun travelMetricUsesChronologicalDirection() {
        val input = metricInput(weeksA = setOf(1), weeksB = setOf(1), weekCount = 1)
        val evaluation = CourseSandboxPlanner.evaluate(input)

        assertTrue("A→B 8 分钟加 10 分钟缓冲仍小于 20 分钟空档", evaluation.solveResult is SolveResult.Solutions)
        val metrics = evaluation.generatedPlans.single().metrics
        assertEquals("应按时间先后取 A→B，而不是反向 B→A 的 30 分钟", 8L, metrics.travelMinutes)
        assertEquals(20L, metrics.gapMinutes)
    }

    private fun metricInput(weeksA: Set<Int>, weeksB: Set<Int>, weekCount: Int): CourseSandboxInput {
        val slotA = ClassSlot(1, 1, 2, TeachingWeeks.of(weeksA), "A101")
        val slotB = ClassSlot(1, 3, 4, TeachingWeeks.of(weeksB), "B201")
        val offeringA = courseOffering("off-a", "a-1", "程序设计基础", "CS101", "3", weeksA, 1, 2, "A101")
        val offeringB = courseOffering("off-b", "b-1", "音乐欣赏", "MUS101", "1", weeksB, 3, 4, "B201")
        val draft = SelectionDraft(
            scope = SelectionScope(scope.schoolId, scope.accountId, termId),
            revision = 0,
            entries = listOf(
                DraftEntry("off-a", "程序设计基础", "a-1", slots = listOf(slotA)),
                DraftEntry("off-b", "音乐欣赏", "b-1", slots = listOf(slotB))
            )
        )
        return CourseSandboxInput(
            scope = scope,
            termId = termId,
            offerings = listOf(offeringA, offeringB),
            draft = draft,
            auditReport = null,
            timeGrid = grid(weekCount),
            travel = travel(),
            constraints = SandboxConstraints(creditMinimum = BigDecimal.ZERO, creditMaximum = BigDecimal("30"), maxSolutions = 1),
            locationResolver = SandboxLocationResolver { raw ->
                when {
                    raw == null -> null
                    raw.startsWith("A") -> SolverLocation(CampusId("main"), "A", raw)
                    raw.startsWith("B") -> SolverLocation(CampusId("main"), "B", raw)
                    else -> null
                }
            }
        )
    }

    private fun courseOffering(
        id: String,
        classId: String,
        name: String,
        courseCode: String,
        credits: String,
        weeks: Set<Int>,
        startSection: Int,
        endSection: Int,
        room: String
    ): CourseOffering = CourseOffering(
        id = id,
        name = name,
        termId = termId,
        roundId = "round-1",
        courseCode = courseCode,
        credits = BigDecimal(credits),
        classes = listOf(
            TeachingClass(
                id = classId,
                offeringId = id,
                name = name + " 1 班",
                capacity = ClassCapacity.Known(total = 60, selected = 10),
                teachers = emptyList(),
                slots = listOf(ClassSlot(1, startSection, endSection, TeachingWeeks.of(weeks), room))
            )
        )
    )

    private fun audit(pending: PlanCourseRef): AuditReport = AuditReport(
        planId = "probe-plan",
        planVersion = "2026",
        generatedAt = LocalDate.of(2026, 3, 1),
        groups = emptyList(),
        gaps = listOf(RequirementGap("req", "学科基础", RequirementKind.REQUIRED, BigDecimal("3"), listOf(pending), null)),
        risks = emptyList(),
        trace = emptyList(),
        trust = Provenance.DERIVED,
        unclassified = emptyList(),
        totalRequiredCredits = BigDecimal("3"),
        totalEarnedCredits = BigDecimal.ZERO,
        totalRemainingCredits = BigDecimal("3"),
        notes = emptyList(),
        basis = "审阅探针"
    )

    private fun grid(weekCount: Int): TeachingTimeGrid = TeachingTimeGrid(
        weekCount = weekCount,
        sectionsPerDay = 4,
        firstWeekMonday = LocalDate.of(2026, 3, 2),
        zone = ZoneId.of("Asia/Shanghai"),
        periodTimes = mapOf(
            1 to PeriodTime(1, LocalTime.of(8, 0), LocalTime.of(8, 45)),
            2 to PeriodTime(2, LocalTime.of(8, 55), LocalTime.of(9, 40)),
            3 to PeriodTime(3, LocalTime.of(10, 0), LocalTime.of(10, 45)),
            4 to PeriodTime(4, LocalTime.of(11, 0), LocalTime.of(11, 45))
        )
    )

    private fun travel(): PrecomputedTravelTimeMatrix {
        val a = SolverLocation(CampusId("main"), "A", "A101")
        val b = SolverLocation(CampusId("main"), "B", "B201")
        return PrecomputedTravelTimeMatrix(
            entries = mapOf(
                TravelPair(a, b) to TravelTimeEstimate.Reachable(8),
                TravelPair(b, a) to TravelTimeEstimate.Reachable(30)
            ),
            missing = TravelTimeEstimate.Unknown
        )
    }
}
