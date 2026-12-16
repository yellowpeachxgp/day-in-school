package cn.edu.haut.campus.core.selectionsandbox

import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.selection.ClassCapacity
import cn.edu.haut.campus.core.selection.ClassSlot
import cn.edu.haut.campus.core.selection.CourseOffering
import cn.edu.haut.campus.core.selection.DraftEntry
import cn.edu.haut.campus.core.selection.SelectionAction
import cn.edu.haut.campus.core.selection.SelectionDraft
import cn.edu.haut.campus.core.selection.SelectionScope
import cn.edu.haut.campus.core.selection.TeachingClass
import cn.edu.haut.campus.core.selection.TeachingWeeks
import cn.edu.haut.campus.core.solver.FixedOccupancy
import cn.edu.haut.campus.core.solver.PeriodTime
import cn.edu.haut.campus.core.solver.PrecomputedTravelTimeMatrix
import cn.edu.haut.campus.core.solver.ScheduleVerifier
import cn.edu.haut.campus.core.solver.SolveResult
import cn.edu.haut.campus.core.solver.SolverClassSlot
import cn.edu.haut.campus.core.solver.SolverLocation
import cn.edu.haut.campus.core.solver.TeachingTimeGrid
import cn.edu.haut.campus.core.solver.TravelPair
import cn.edu.haut.campus.core.solver.TravelTimeEstimate
import cn.edu.haut.campus.core.solver.UncertaintyKind
import java.math.BigDecimal
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** PR#169 审阅修复回归：学分未知诚实化、固定占用计入指标、DROP 语义与空结果两态。 */
class CourseSandboxFixRegressionTest {
    private val scope = SchoolAccountScope(SchoolId("fix-school"), AccountId("fix-acct"), ProfileId("fix-prof"))
    private val termId = "2026-spring"

    @Test
    fun nullCreditsAreSolvedAsZeroButNeverSilently() {
        val input = input(
            offerings = listOf(courseOffering("off-a", "a-1", "程序设计基础", "CS101", null, setOf(1), 1, 2, "A101")),
            draftEntries = emptyList(),
            fixed = emptyList()
        )
        val evaluation = CourseSandboxPlanner.evaluate(input)

        assertTrue(evaluation.solveResult is SolveResult.Solutions)
        val plan = evaluation.generatedPlans.firstOrNull { it.solution.selections.isNotEmpty() }
            ?: error("应至少生成一个非空方案")
        assertEquals("学分未知教学班必须显式计数", 1, plan.metrics.unknownCreditsClassCount)
        assertTrue(
            "学分未知必须产生 CREDITS 不确定证据，不得静默当 0",
            plan.solution.uncertainties.any { it.kind == UncertaintyKind.CREDITS }
        )
        assertEquals("按 0 计入学分约束时总学分不伪装成真实学分", 0, plan.metrics.totalCredits.compareTo(BigDecimal.ZERO))
    }

    @Test
    fun fixedOccupancyCountsTowardsWeeklyMetricsButNotCredits() {
        val base = input(
            offerings = listOf(courseOffering("off-a", "a-1", "程序设计基础", "CS101", "3", setOf(1), 1, 2, "A101")),
            draftEntries = emptyList(),
            fixed = emptyList()
        )
        val withFixed = base.copy(
            fixedOccupancy = listOf(
                FixedOccupancy(
                    id = "fixed-1",
                    label = "既有课程",
                    slots = listOf(
                        SolverClassSlot(
                            ClassSlot(1, 3, 4, TeachingWeeks.of(setOf(1)), "B201"),
                            SolverLocation(CampusId("main"), "B", "B201")
                        )
                    )
                )
            )
        )
        val withoutFixedMetrics = CourseSandboxPlanner.evaluate(
            base.copy(constraints = base.constraints.copy(creditMinimum = BigDecimal("3"), maxSolutions = 1))
        ).generatedPlans.first().metrics
        val withFixedMetrics = CourseSandboxPlanner.evaluate(
            withFixed.copy(constraints = withFixed.constraints.copy(creditMinimum = BigDecimal("3"), maxSolutions = 1))
        ).generatedPlans.first().metrics

        assertEquals(0L, withoutFixedMetrics.gapMinutes)
        assertEquals("固定占用与选中课之间的空档必须计入", 20L, withFixedMetrics.gapMinutes)
        assertEquals("固定占用与选中课之间的通勤必须计入", 8L, withFixedMetrics.travelMinutes)
        assertEquals("每日负担必须含固定占用", 4, withFixedMetrics.maxDailySections)
        assertEquals("固定占用不得计入方案学分", withFixedMetrics.totalCredits, withoutFixedMetrics.totalCredits)
    }

    @Test
    fun dropDraftEntriesNeitherPinNorAppearAsCandidates() {
        val input = input(
            offerings = listOf(
                courseOffering("off-a", "a-1", "程序设计基础", "CS101", "3", setOf(1), 1, 2, "A101"),
                courseOffering("off-b", "b-1", "音乐欣赏", "MUS101", "1", setOf(1), 3, 4, "B201")
            ),
            draftEntries = listOf(
                DraftEntry("off-a", "程序设计基础", "a-1", action = SelectionAction.DROP, slots = emptyList())
            ),
            fixed = emptyList()
        )
        val evaluation = CourseSandboxPlanner.evaluate(input)

        assertEquals(1, evaluation.droppedDraftEntries.size)
        assertTrue(evaluation.solveResult is SolveResult.Solutions)
        assertTrue(
            "DROP 课程不得在生成的方案中复活",
            evaluation.generatedPlans.flatMap { it.solution.selections }.none { it.option.offeringId == "off-a" }
        )
        assertTrue("DROP 条目不参与草稿冲突分析", evaluation.draftConflictReports.isEmpty())
        assertTrue("DROP 条目不进入未解析草稿", evaluation.unresolvedDraftEntries.isEmpty())
    }

    @Test
    fun onlyEmptySelectionFeasibleIsSurfacedAsProvenNoNonemptyPlan() {
        // 目录只有满员教学班且排除满员：唯一可行解是一门都不选。
        val full = courseOffering("off-a", "a-1", "程序设计基础", "CS101", "3", setOf(1), 1, 2, "A101")
            .let { offering ->
                offering.copy(
                    classes = offering.classes.map { it.copy(capacity = ClassCapacity.Known(total = 60, selected = 60)) }
                )
            }
        val input = input(offerings = listOf(full), draftEntries = emptyList(), fixed = emptyList())
        val evaluation = CourseSandboxPlanner.evaluate(input)

        assertTrue(evaluation.generatedPlans.isEmpty())
        assertEquals(
            "完备搜索下只有空方案可行时必须显式声明，不得含糊",
            SandboxEmptyOutcome.PROVEN_NO_NONEMPTY_PLAN,
            evaluation.emptyOutcome
        )
    }

    @Test
    fun nestedOverlappingOccupancyMetricsUseUnionActiveEnd() {
        // 固定占用 A 08:00-10:45（节 1-3）嵌套占用 B 08:55-09:40（节 2），选课 11:00 开始：
        // 正确空档是并集最晚结束 10:45 → 15 分钟；朴素相邻算法会错算 80 分钟。
        val course = courseOffering("off-c", "c-1", "操作系统", "CS201", "3", setOf(1), 4, 4, "A201")
        val input = input(
            offerings = listOf(course),
            draftEntries = listOf(
                DraftEntry("off-c", "操作系统", "c-1", slots = listOf(ClassSlot(1, 4, 4, TeachingWeeks.of(setOf(1)), "A201")))
            ),
            fixed = listOf(
                FixedOccupancy(
                    id = "fixed-long",
                    label = "长占用",
                    slots = listOf(
                        SolverClassSlot(
                            ClassSlot(1, 1, 3, TeachingWeeks.of(setOf(1)), "A101"),
                            SolverLocation(CampusId("main"), "A", "A101")
                        )
                    )
                ),
                FixedOccupancy(
                    id = "fixed-nested",
                    label = "嵌套占用",
                    slots = listOf(
                        SolverClassSlot(
                            ClassSlot(1, 2, 2, TeachingWeeks.of(setOf(1)), "B201"),
                            SolverLocation(CampusId("main"), "B", "B201")
                        )
                    )
                )
            )
        )
        val evaluation = CourseSandboxPlanner.evaluate(input)

        assertTrue("嵌套占用下选课应可行：" + evaluation.infeasibleExplanation, evaluation.solveResult is SolveResult.Solutions)
        val metrics = evaluation.generatedPlans.single().metrics
        assertEquals("空档必须从占用并集最晚结束（10:45）起算", 15L, metrics.gapMinutes)
        assertEquals("通勤必须从并集活跃端点（长占用 A）而非嵌套占用出发", 3L, metrics.travelMinutes)
    }

    @Test
    fun replacementChecksExclusionsAgainstOriginalOfferingIds() {
        fun section(id: String, day: Int) =
            courseOffering(id, "班次", "程序设计", "CS101", "3", setOf(1), 1, 2, "A101", weekday = day)
        val locked = courseOffering("C", "固定班", "音乐", "MU101", "1", setOf(1), 1, 2, "B201", weekday = 3)
        val base = input(
            offerings = listOf(section("A", 1), section("B", 2), locked, section("D", 4)),
            draftEntries = listOf(DraftEntry("A", "程序设计", "班次"), DraftEntry("C", "音乐", "固定班")),
            fixed = emptyList()
        ).copy(constraints = SandboxConstraints(mutuallyExclusiveOfferingGroups = listOf(setOf("B", "C"))))
        val full = setOf("A" to "班次")
        val updated = base.replan(full)
        val evaluation = CourseSandboxPlanner.evaluate(updated)
        val selected = evaluation.generatedPlans.single().solution.selections
        assertEquals(setOf("C", "D"), selected.map { it.option.offeringId }.toSet())
        val raw = (evaluation.solveResult as SolveResult.Solutions).ranked.single()
        assertTrue(ScheduleVerifier.verify(CourseSandboxPlanner.buildProblem(updated), raw).isValid)

        // 再移除唯一合法的 D，不能退回与 C 互斥的 B，也不能丢掉必选课程。
        val blocked = base.replan(full + ("D" to "班次"))
        assertTrue(CourseSandboxPlanner.evaluate(blocked).solveResult is SolveResult.Infeasible)
    }

    @Test
    fun multipleMutualExclusionGroupsDoNotCrashAndStayExclusive() {
        val input = input(
            offerings = listOf(
                courseOffering("off-a", "a-1", "课程甲", "CA101", "2", setOf(1), 1, 2, "A101", weekday = 1),
                courseOffering("off-b", "b-1", "课程乙", "CB101", "2", setOf(1), 1, 2, "A101", weekday = 2),
                courseOffering("off-c", "c-1", "课程丙", "CC101", "2", setOf(1), 1, 2, "B201", weekday = 3),
                courseOffering("off-d", "d-1", "课程丁", "CD101", "2", setOf(1), 1, 2, "B201", weekday = 4)
            ),
            draftEntries = emptyList(),
            fixed = emptyList()
        ).let { base ->
            base.copy(
                constraints = base.constraints.copy(
                    mutuallyExclusiveOfferingGroups = listOf(setOf("off-a", "off-b"), setOf("off-c", "off-d")),
                    allowUnknownTravel = true
                )
            )
        }

        val evaluation = CourseSandboxPlanner.evaluate(input)

        assertTrue(
            "多个互斥组不得触发硬约束 ID 唯一校验崩溃",
            evaluation.solveResult is SolveResult.Solutions
        )
        evaluation.generatedPlans.forEach { plan ->
            val selected = plan.solution.selections.map { it.option.offeringId }.toSet()
            assertTrue("off-a/off-b 互斥不得同选", !(selected.contains("off-a") && selected.contains("off-b")))
            assertTrue("off-c/off-d 互斥不得同选", !(selected.contains("off-c") && selected.contains("off-d")))
        }
    }

    @Test
    fun mutualExclusionRefEncodingIsInjectiveForSeparatorCollidingIds() {
        // {a+b, c} 与 {a, b+c} 在 "+" 拼接下同为 "a+b+c"：长度前缀编码必须区分，
        // 否则两组派生出相同 ConstraintRef 触发硬约束 ID 唯一校验崩溃。
        val input = input(
            offerings = listOf(
                courseOffering("a+b", "x-1", "拼接课程甲", "CX101", "2", setOf(1), 1, 2, "A101", weekday = 1),
                courseOffering("c", "x-2", "拼接课程乙", "CX102", "2", setOf(1), 1, 2, "A101", weekday = 2),
                courseOffering("a", "x-3", "拼接课程丙", "CX103", "2", setOf(1), 1, 2, "B201", weekday = 3),
                courseOffering("b+c", "x-4", "拼接课程丁", "CX104", "2", setOf(1), 1, 2, "B201", weekday = 4)
            ),
            draftEntries = emptyList(),
            fixed = emptyList()
        ).let { base ->
            base.copy(
                constraints = base.constraints.copy(
                    mutuallyExclusiveOfferingGroups = listOf(setOf("a+b", "c"), setOf("a", "b+c")),
                    allowUnknownTravel = true
                )
            )
        }

        val evaluation = CourseSandboxPlanner.evaluate(input)

        assertTrue(
            "分隔符碰撞的互斥组不得因 ref 非单射而崩溃",
            evaluation.solveResult is SolveResult.Solutions
        )
    }

    private fun input(
        offerings: List<CourseOffering>,
        draftEntries: List<DraftEntry>,
        fixed: List<FixedOccupancy>
    ): CourseSandboxInput = CourseSandboxInput(
        scope = scope,
        termId = termId,
        offerings = offerings,
        draft = SelectionDraft(
            scope = SelectionScope(scope.schoolId, scope.accountId, termId),
            revision = 0,
            entries = draftEntries
        ),
        auditReport = null,
        timeGrid = grid(),
        travel = travel(),
        constraints = SandboxConstraints(creditMinimum = BigDecimal.ZERO, creditMaximum = BigDecimal("30"), maxSolutions = 3),
        locationResolver = SandboxLocationResolver { raw ->
            when {
                raw == null -> null
                raw.startsWith("A") -> SolverLocation(CampusId("main"), "A", raw)
                raw.startsWith("B") -> SolverLocation(CampusId("main"), "B", raw)
                else -> null
            }
        },
        fixedOccupancy = fixed
    )

    private fun courseOffering(
        id: String,
        classId: String,
        name: String,
        courseCode: String,
        credits: String?,
        weeks: Set<Int>,
        startSection: Int,
        endSection: Int,
        room: String,
        weekday: Int = 1
    ): CourseOffering = CourseOffering(
        id = id,
        name = name,
        termId = termId,
        roundId = "round-1",
        courseCode = courseCode,
        credits = credits?.let(::BigDecimal),
        classes = listOf(
            TeachingClass(
                id = classId,
                offeringId = id,
                name = name + " 1 班",
                capacity = ClassCapacity.Known(total = 60, selected = 10),
                teachers = emptyList(),
                slots = listOf(ClassSlot(weekday, startSection, endSection, TeachingWeeks.of(weeks), room))
            )
        )
    )

    private fun grid(): TeachingTimeGrid = TeachingTimeGrid(
        weekCount = 1,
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
        val a201 = SolverLocation(CampusId("main"), "A", "A201")
        return PrecomputedTravelTimeMatrix(
            entries = mapOf(
                TravelPair(a, b) to TravelTimeEstimate.Reachable(8),
                TravelPair(a, a201) to TravelTimeEstimate.Reachable(3),
                TravelPair(b, a201) to TravelTimeEstimate.Reachable(30)
            ),
            missing = TravelTimeEstimate.Unknown
        )
    }
}
