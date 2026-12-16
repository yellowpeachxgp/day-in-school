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
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CourseSandboxPlannerTest {
    private val scope = SchoolAccountScope(SchoolId("demo-school"), AccountId("acct-1"), ProfileId("prof-1"))
    private val termId = "2026-spring"

    @Test
    fun draftSelectionsAreValidatedAndMappedToDegreeGapsWithCommuteMetrics() {
        val input = input(draftEntries = listOf(draftEntry("off-cs101", "cs101-a", "程序设计基础"), draftEntry("off-mus101", "mus101-a", "音乐欣赏", weekday = 1, start = 3, end = 4)))
        val evaluation = CourseSandboxPlanner.evaluate(input)

        assertTrue("固定草稿必须可行：" + evaluation.infeasibleExplanation, evaluation.solveResult is SolveResult.Solutions)
        assertEquals(1, evaluation.generatedPlans.size)
        val plan = evaluation.generatedPlans.single()
        assertCreditsEqual("4", plan.metrics.totalCredits)
        assertEquals(2, plan.metrics.coveredRequirementCount)
        assertCreditsEqual("4", plan.metrics.estimatedCoveredCredits)
        assertEquals(2, plan.metrics.early8Count)
        assertEquals(40L, plan.metrics.gapMinutes)
        assertEquals(16L, plan.metrics.travelMinutes)
        assertEquals(0, plan.metrics.unknownTravelPairs)
        assertTrue(evaluation.draftConflictReports.none { it.hasConflict })
    }

    @Test
    fun unpinnedCatalogGeneratesMultipleRankedAlternatives() {
        val input = input(draftEntries = emptyList())
        val evaluation = CourseSandboxPlanner.evaluate(input)

        assertTrue(evaluation.solveResult is SolveResult.Solutions)
        assertTrue("应生成多个候选方案，实际 " + evaluation.generatedPlans.size, evaluation.generatedPlans.size >= 2)
        assertTrue(evaluation.generatedPlans.all { it.requirementCoverages.isNotEmpty() })
        assertTrue(evaluation.generatedPlans.all { it.solution.selections.size == 2 })
    }

    @Test
    fun conflictingPinnedDraftIsInfeasibleAndExplainsExactDraftConflict() {
        val input = input(
            draftEntries = listOf(
                draftEntry("off-cs101", "cs101-a", "程序设计基础", weekday = 1, start = 1, end = 2),
                draftEntry("off-mus101", "mus101-a", "音乐欣赏", weekday = 1, start = 1, end = 2)
            )
        )
        val evaluation = CourseSandboxPlanner.evaluate(input)

        assertTrue(evaluation.solveResult is SolveResult.Infeasible)
        assertTrue(evaluation.infeasibleExplanation != null)
        assertTrue(evaluation.infeasibleExplanation!!.conflictCoreLabels.any { it.contains("程序设计基础") })
        assertTrue(evaluation.infeasibleExplanation!!.conflictCoreLabels.any { it.contains("音乐欣赏") })
        assertTrue(evaluation.infeasibleExplanation!!.draftConflictSummaries.any { it.contains("冲突") })
        assertTrue(evaluation.draftConflictReports.all { it.hasConflict })
    }

    @Test
    fun missingCatalogClassIsUnresolvedInsteadOfSilentlySchedulable() {
        val input = input(draftEntries = listOf(draftEntry("off-cs101", "not-in-catalog", "程序设计基础")))
        val evaluation = CourseSandboxPlanner.evaluate(input)

        assertEquals(1, evaluation.unresolvedDraftEntries.size)
        assertTrue(evaluation.draftConflictReports.isEmpty())
    }

    @Test
    fun missingCatalogTimeCanUseAnExplicitOverrideButNeverAnExportSnapshot() {
        val entry = draftEntry("off-cs101", "cs101-a", "程序设计基础")
        val base = input(draftEntries = listOf(entry))
        val course = base.offerings.first()
        val teachingClass = course.classes.first().copy(slots = emptyList())
        val manual = base.copy(offerings = listOf(course.copy(classes = listOf(teachingClass))) + base.offerings.drop(1))
        val exported = entry.copy(slotsAreSnapshot = true)
        val snapshot = manual.copy(draft = manual.draft.copy(entries = listOf(exported)))

        assertTrue(CourseSandboxPlanner.unresolvedDraftEntries(manual).isEmpty())
        val explicit = CourseSandboxPlanner.buildProblem(manual).candidates.single { it.offeringId == course.id }
        assertEquals(entry.slots, explicit.slots.map { it.time })
        assertEquals(listOf(exported), CourseSandboxPlanner.unresolvedDraftEntries(snapshot))
        assertTrue(CourseSandboxPlanner.buildProblem(snapshot).candidates.none { it.offeringId == course.id })
    }

    @Test
    fun degreeRequirementMatchingIsExactAndNotFuzzy() {
        val fuzzy = CourseOffering(
            id = "off-fuzzy",
            name = "程序设计基础提高班",
            termId = termId,
            roundId = "round-1",
            courseCode = "CS101X",
            credits = BigDecimal("2"),
            classes = emptyList()
        )
        val matches = CourseSandboxPlanner.matchRequirements(listOf(fuzzy), audit())

        assertTrue("相似名称或前缀课程代码不得猜测满足培养方案缺口", matches.isEmpty())
    }

    @Test
    fun scenarioCodecRoundTripsAndExportRemainsLocalDraftOnly() = runTest {
        val input = input(draftEntries = listOf(draftEntry("off-cs101", "cs101-a", "程序设计基础"), draftEntry("off-mus101", "mus101-a", "音乐欣赏", weekday = 1, start = 3, end = 4)))
        val evaluation = CourseSandboxPlanner.evaluate(input)
        val scenario = CourseSandboxPlanner.scenarioFromPlan(
            input = input,
            plan = evaluation.generatedPlans.single(),
            name = "方案 A",
            now = Instant.parse("2026-03-01T00:00:00Z")
        )
        val restored = CourseSandboxScenarioCodec.fromCanonicalText(CourseSandboxScenarioCodec.toCanonicalText(scenario))
        assertEquals(scenario, restored)

        val store = InMemoryCourseSandboxScenarioStore(scope)
        store.save(restored)
        assertEquals(restored, store.load(restored.id))
        val exported = restored.exportDraft(revision = 7)
        assertEquals(7L, exported.revision)
        assertEquals(2, exported.entries.size)
        assertEquals(termId, exported.scope.termId)
        assertTrue(exported.entries.all { it.action == cn.edu.haut.campus.core.selection.SelectionAction.ENROLL })
    }

    @Test
    fun replacementReleasesOnlyUnavailableClassAndKeepsOriginalSnapshot() {
        val source = input(listOf(draftEntry("off-cs101", "cs101-a", "程序设计基础"),
            draftEntry("off-mus101", "mus101-a", "音乐欣赏", 1, 3, 4)))
        val plan = CourseSandboxPlanner.evaluate(source).generatedPlans.single()
        val saved = CourseSandboxPlanner.scenarioFromPlan(source, plan, "原方案", java.time.Instant.EPOCH)
        val updated = source.replan(setOf("off-cs101" to "cs101-a"), saved)
        val alternative = CourseSandboxPlanner.evaluate(updated).generatedPlans.first()
        val selected = alternative.solution.selections.map { it.option.id }
        assertTrue("cs101-b" in selected && "mus101-a" in selected)
        assertTrue(saved.toManualCsv().contains("cs101-a"))
        assertTrue(saved.toManualCsv().contains("未提交"))
        val same = CourseSandboxPlanner.scenarioFromPlan(source, plan, "重复保存", java.time.Instant.EPOCH.plusSeconds(3))
        assertEquals(saved.id, same.id)
        assertEquals(2, source.draft.entries.size)
        assertEquals(2, source.offerings.first().classes.size)
    }

    @Test
    fun fullClassCanMoveToSameCodeWithoutReleasingOtherPinsOrExplicitRequirements() {
        val base = input(listOf(
            draftEntry("off-cs101", "cs101-a", "程序设计基础"),
            draftEntry("off-mus101", "mus101-a", "音乐欣赏", 1, 3, 4)
        ))
        val (course, music) = base.offerings
        val other = course.copy(id = "other", courseCode = " cs101 ",
            classes = listOf(course.classes.last().copy(offeringId = "other")))
        val source = base.copy(
            offerings = listOf(course.copy(classes = course.classes.take(1)), other, music),
            constraints = SandboxConstraints()
        )
        val original = CourseSandboxPlanner.evaluate(source).generatedPlans.single()
        val saved = CourseSandboxPlanner.scenarioFromPlan(source, original, "原班", Instant.EPOCH)
        val full = setOf(course.id to "cs101-a")
        val updated = source.replan(full, saved)
        assertEquals("mus101-a", updated.draft.entries.single().teachingClassId)
        val plan = CourseSandboxPlanner.evaluate(updated).generatedPlans.single()
        assertCreditsEqual("4", plan.metrics.totalCredits)
        val replacement = CourseSandboxPlanner.scenarioFromPlan(updated, plan, "替补", Instant.EPOCH)
        assertEquals(mapOf("other" to "cs101-b", music.id to "mus101-a"),
            replacement.exportDraft().entries.associate { it.offeringId to it.teachingClassId })
        assertTrue(replacement.requirementCoverages.any { it.offeringId == "other" })
        val pinned = saved.copy(constraints = saved.constraints.copy(requiredOfferingIds = setOf(course.id)))
        assertTrue(CourseSandboxPlanner.evaluate(source.replan(full, pinned)).solveResult is SolveResult.Infeasible)
    }

    @Test
    fun separateCatalogIdsForTheSameCodeCannotSupplySixCredits() {
        val base = input(emptyList())
        val course = base.offerings.first()
        val other = course.copy(id = "other", courseCode = "cs101",
            classes = listOf(course.classes.last().copy(offeringId = "other")))
        val six = base.copy(
            offerings = listOf(course.copy(classes = course.classes.take(1)), other),
            constraints = SandboxConstraints(creditMinimum = BigDecimal("6"))
        )
        assertTrue(CourseSandboxPlanner.evaluate(six).solveResult is SolveResult.Infeasible)
        val distinct = six.copy(offerings = listOf(six.offerings.first(), other.copy(courseCode = "CS102")))
        assertCreditsEqual("6", CourseSandboxPlanner.evaluate(distinct).generatedPlans.single().metrics.totalCredits)
    }

    @Test
    fun savedMixedCaseIdsResolveAgainstNewCatalogWithoutRewritingHistory() {
        val course = offerings().first()
        val oldId = "local-code:CS101"
        val currentId = localOfferingIdForCode("cs101")
        fun local(id: String) = course.copy(id = id, classes = course.classes.map { it.copy(offeringId = id) })
        val savedInput = input(listOf(draftEntry(oldId, "cs101-a", course.name))).copy(
            offerings = listOf(local(oldId)),
            constraints = SandboxConstraints(requiredOfferingIds = setOf(oldId), commuteBufferMinutes = 25)
        )
        val savedPlan = CourseSandboxPlanner.evaluate(savedInput).generatedPlans.single()
        val saved = CourseSandboxPlanner.scenarioFromPlan(savedInput, savedPlan, "历史方案", Instant.EPOCH)
        val text = CourseSandboxScenarioCodec.toCanonicalText(saved)
        val previous = CourseSandboxScenarioCodec.fromCanonicalText(text)
        val current = input(emptyList()).copy(
            offerings = listOf(local(currentId)), draft = previous.exportDraft(4), constraints = SandboxConstraints()
        )
        val locked = current.replan(emptySet())
        assertEquals(currentId, locked.draft.entries.single().offeringId)
        assertEquals("cs101-a", CourseSandboxPlanner.evaluate(locked).generatedPlans.single().solution.selections.single().option.id)
        val replacement = current.replan(setOf(oldId to "cs101-a"), previous)
        assertEquals(setOf(currentId), replacement.constraints.requiredOfferingIds)
        assertEquals(25, replacement.constraints.commuteBufferMinutes)
        assertEquals("cs101-b", CourseSandboxPlanner.evaluate(replacement).generatedPlans.single().solution.selections.single().option.id)
        assertEquals(oldId, current.draft.entries.single().offeringId)
        assertEquals(text, CourseSandboxScenarioCodec.toCanonicalText(previous))
    }

    private fun assertCreditsEqual(expected: String, actual: BigDecimal) {
        assertEquals("学分数值不等，expected=" + expected + " actual=" + actual.toPlainString(), 0, BigDecimal(expected).compareTo(actual))
    }

    private fun input(draftEntries: List<DraftEntry>): CourseSandboxInput {
        val draft = SelectionDraft(
            scope = SelectionScope(scope.schoolId, scope.accountId, termId),
            revision = 0,
            entries = draftEntries
        )
        return CourseSandboxInput(
            scope = scope,
            termId = termId,
            offerings = offerings(),
            draft = draft,
            auditReport = audit(),
            timeGrid = grid(),
            travel = travel(),
            constraints = SandboxConstraints(creditMinimum = BigDecimal("4"), creditMaximum = BigDecimal("30"), maxSolutions = 3),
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

    private fun draftEntry(offeringId: String, classId: String, courseName: String, weekday: Int = 1, start: Int = 1, end: Int = 2): DraftEntry =
        DraftEntry(
            offeringId = offeringId,
            courseName = courseName,
            teachingClassId = classId,
            slots = listOf(ClassSlot(weekday, start, end, TeachingWeeks.range(1, 2), if (classId.startsWith("cs")) "A101" else "B201"))
        )

    private fun offerings(): List<CourseOffering> {
        val weeks = TeachingWeeks.range(1, 2)
        return listOf(
            CourseOffering(
                id = "off-cs101",
                name = "程序设计基础",
                termId = termId,
                roundId = "round-1",
                courseCode = "CS101",
                credits = BigDecimal("3"),
                classes = listOf(
                    teachingClass("cs101-a", "off-cs101", "程序设计基础 1 班", 1, 1, 2, "A101", weeks),
                    teachingClass("cs101-b", "off-cs101", "程序设计基础 2 班", 2, 3, 4, "A102", weeks)
                )
            ),
            CourseOffering(
                id = "off-mus101",
                name = "音乐欣赏",
                termId = termId,
                roundId = "round-1",
                courseCode = "MUS101",
                credits = BigDecimal("1"),
                classes = listOf(
                    teachingClass("mus101-a", "off-mus101", "音乐欣赏 1 班", 1, 3, 4, "B201", weeks),
                    teachingClass("mus101-b", "off-mus101", "音乐欣赏 2 班", 3, 3, 4, "B202", weeks)
                )
            )
        )
    }

    private fun teachingClass(
        id: String,
        offeringId: String,
        name: String,
        weekday: Int,
        start: Int,
        end: Int,
        room: String,
        weeks: TeachingWeeks
    ) = TeachingClass(
        id = id,
        offeringId = offeringId,
        name = name,
        capacity = ClassCapacity.Known(total = 60, selected = 10),
        teachers = listOf("合成教师"),
        slots = listOf(ClassSlot(weekday, start, end, weeks, room))
    )

    private fun audit(): AuditReport = AuditReport(
        planId = "plan-demo",
        planVersion = "2026",
        generatedAt = LocalDate.of(2026, 3, 1),
        groups = emptyList(),
        gaps = listOf(
            RequirementGap("req-cs", "学科基础", RequirementKind.REQUIRED, BigDecimal("3"), listOf(PlanCourseRef("CS101", "程序设计基础")), null),
            RequirementGap("req-art", "通识选修", RequirementKind.GENERAL, BigDecimal("1"), listOf(PlanCourseRef("MUS101", "音乐欣赏")), null)
        ),
        risks = emptyList(),
        trace = emptyList(),
        trust = Provenance.DERIVED,
        unclassified = emptyList(),
        totalRequiredCredits = BigDecimal("4"),
        totalEarnedCredits = BigDecimal.ZERO,
        totalRemainingCredits = BigDecimal("4"),
        notes = emptyList(),
        basis = "合成培养方案缺口夹具"
    )

    private fun grid(): TeachingTimeGrid = TeachingTimeGrid(
        weekCount = 2,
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
        val a101 = SolverLocation(CampusId("main"), "A", "A101")
        val b201 = SolverLocation(CampusId("main"), "B", "B201")
        return PrecomputedTravelTimeMatrix(
            entries = mapOf(
                TravelPair(a101, b201) to TravelTimeEstimate.Reachable(8),
                TravelPair(b201, a101) to TravelTimeEstimate.Reachable(8)
            ),
            missing = TravelTimeEstimate.Unknown
        )
    }
}
