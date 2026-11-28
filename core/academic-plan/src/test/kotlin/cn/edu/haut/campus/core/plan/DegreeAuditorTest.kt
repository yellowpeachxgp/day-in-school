package cn.edu.haut.campus.core.plan

import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.AttemptType
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.SchoolAccountScope
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * DegreeAuditor 验收测试：重修、改名、替代课程、跨专业选课、人工认定与依据追踪。
 * 全部为合成数据（UNVERIFIED），不代表任何真实学校。
 */
class DegreeAuditorTest {

    private val scope = SchoolAccountScope(
        schoolId = SchoolId("demo-school"),
        accountId = AccountId("demo-account"),
        profileId = ProfileId("demo-profile"),
        campusId = CampusId("main")
    )

    private val now = LocalDate.of(2026, 3, 1)

    private fun planFixture(): TrainingPlan = TrainingPlan(
        id = "demo-plan",
        title = "示范培养方案",
        version = "2023.1",
        applicableGradeYears = setOf(1, 2, 3, 4),
        majors = setOf("计算机科学与技术"),
        source = PlanSource.OFFICIAL_IMPORT,
        confirmedForStudent = true,
        groups = listOf(
            RequirementGroup(
                id = "root",
                title = "全部要求",
                kind = RequirementKind.REQUIRED,
                requiredCredits = BigDecimal("20"),
                children = listOf(
                    RequirementGroup(
                        id = "basic",
                        title = "学科基础",
                        kind = RequirementKind.REQUIRED,
                        requiredCredits = BigDecimal("9"),
                        courses = listOf(
                            PlanCourseRef("MATH1", "高等数学A", CourseOffering.AUTUMN_ONLY),
                            PlanCourseRef("CS101", "程序设计基础", CourseOffering.SPRING_ONLY, listOf("高等数学A")),
                            PlanCourseRef("ETHIC1", "思想道德与法治")
                        )
                    ),
                    RequirementGroup(
                        id = "elective",
                        title = "专业选修",
                        kind = RequirementKind.ELECTIVE,
                        requiredCredits = BigDecimal("4"),
                        courses = listOf(PlanCourseRef("CS201", "数据结构"))
                    ),
                    RequirementGroup(
                        id = "open",
                        title = "开放选修",
                        kind = RequirementKind.GENERAL,
                        requiredCredits = BigDecimal("2"),
                        courses = emptyList()
                    )
                )
            )
        ),
        substitutions = listOf(
            SubstitutionRule(
                course = PlanCourseRef("CS202", "数据结构与算法"),
                replaces = PlanCourseRef("CS201", "数据结构"),
                note = "新版课程替代旧版"
            )
        ),
        renames = listOf(
            CourseRename(
                was = PlanCourseRef(null, "思想道德修养"),
                now = PlanCourseRef("ETHIC1", "思想道德与法治")
            )
        )
    )

    private fun makeOverride(
        id: String,
        attemptId: String,
        action: OverrideAction,
        mapTo: String?,
        reason: String,
        at: Instant = Instant.parse("2026-02-01T00:00:00Z")
    ) = AuditOverride(
        id = id,
        attemptRef = EntityRef(EntityType.GRADE_ATTEMPT, attemptId, scope),
        action = action,
        mapToGroupId = mapTo,
        reason = reason,
        actor = Actor.USER,
        at = at,
        planId = "demo-plan",
        planVersion = "2023.1"
    )

    @Test
    fun retakeAttemptsAreCreditedOnlyOnce() {
        val plan = planFixture()
        val attempts = listOf(
            PlanFixtures.attempt("MATH1", name = "高等数学A", credits = "5", passed = false, rawGrade = "45",
                academicYear = "2023-2024", termNumber = 1, id = "a1"),
            PlanFixtures.attempt("MATH1", name = "高等数学A", credits = "5", passed = true, rawGrade = "72",
                academicYear = "2024-2025", termNumber = 1, attemptType = AttemptType.RETAKE, id = "a2")
        )
        val report = DegreeAuditor.audit(plan, attempts, emptyList(), now)
        val basic = report.groupById("basic")!!
        PlanFixtures.assertAmount("5", basic.earnedCredits, "重修后学分只入账一次")
        assertEquals(1, basic.assignedCourses.size)
        val dedupeSteps = report.trace.filter { it.rule == "retake-dedupe" }
        assertEquals(1, dedupeSteps.size)
        assertTrue(dedupeSteps.first().basis.contains("重修") || dedupeSteps.first().decision.contains("RETAKE")
            || dedupeSteps.first().decision.contains("重修"))
    }

    @Test
    fun renamedCourseMatchesByPlanDeclaration() {
        val plan = planFixture()
        val attempts = listOf(
            PlanFixtures.attempt("ETHIC-OLD", name = "思想道德修养", credits = "3", id = "e1")
        )
        val report = DegreeAuditor.audit(plan, attempts, emptyList(), now)
        val basic = report.groupById("basic")!!
        PlanFixtures.assertAmount("3", basic.earnedCredits, "改名课程应归入方案组")
        val renameStep = report.trace.firstOrNull { it.rule == "rename" }
        assertNotNull(renameStep)
        assertTrue(renameStep!!.basis.contains("思想道德"))
        assertTrue(report.unclassified.isEmpty())
    }

    @Test
    fun substituteCourseFulfillsReplacedRequirement() {
        val plan = planFixture()
        val attempts = listOf(
            PlanFixtures.attempt("CS202", name = "数据结构与算法", credits = "4", id = "s1",
                numericScore = "85", gradePoint = "3.5")
        )
        val report = DegreeAuditor.audit(plan, attempts, emptyList(), now)
        val elective = report.groupById("elective")!!
        PlanFixtures.assertAmount("4", elective.earnedCredits, "替代课程应抵数据结构要求")
        val step = report.trace.firstOrNull { it.rule == "substitute" }
        assertNotNull(step)
        assertTrue(step!!.decision.contains("数据结构"))
    }

    @Test
    fun crossMajorCourseLandsInUnclassifiedWithoutCreditInflation() {
        val plan = planFixture()
        val attempts = listOf(
            PlanFixtures.attempt("ART101", name = "艺术鉴赏", credits = "2", id = "x1"),
            PlanFixtures.attempt("MATH1", name = "高等数学A", credits = "5", id = "x2")
        )
        val report = DegreeAuditor.audit(plan, attempts, emptyList(), now)
        assertEquals(1, report.unclassified.size)
        assertEquals("艺术鉴赏", report.unclassified.first().courseName)
        val totalInLeafGroups = report.groups.filter { it.groupId != "root" }.fold(BigDecimal.ZERO) { acc, group -> acc.add(group.earnedCredits) }
        PlanFixtures.assertAmount("5", totalInLeafGroups, "跨专业课程不得计入任何组")
        PlanFixtures.assertAmount("5", report.totalEarnedCredits, "汇总 root 不得导致总入学分重复计算")
        assertTrue(report.notes.any { it.contains("未归类") })
        assertTrue(report.trace.any { it.rule == "unclassified" && it.courseName == "艺术鉴赏" })
    }

    @Test
    fun overrideAssignMapsCourseToChosenGroup() {
        val plan = planFixture()
        val attempts = listOf(
            PlanFixtures.attempt("ART101", name = "艺术鉴赏", credits = "2", id = "ov1")
        )
        val report = DegreeAuditor.audit(
            plan, attempts,
            listOf(makeOverride("o1", "ov1", OverrideAction.ASSIGN, "open", "教务处认定可计入开放选修")),
            now
        )
        val open = report.groupById("open")!!
        PlanFixtures.assertAmount("2", open.earnedCredits)
        assertTrue(report.unclassified.isEmpty())
        val step = report.trace.first { it.rule == "override-assign" }
        assertTrue(step.basis.contains("教务处认定"))
        assertTrue(step.basis.contains("USER"))
    }

    @Test
    fun overrideExcludeRemovesCourseEverywhere() {
        val plan = planFixture()
        val attempts = listOf(
            PlanFixtures.attempt("MATH1", name = "高等数学A", credits = "5", id = "ov2")
        )
        val report = DegreeAuditor.audit(
            plan, attempts,
            listOf(makeOverride("o2", "ov2", OverrideAction.EXCLUDE, null, "该成绩系误判同步，不计入")),
            now
        )
        val basic = report.groupById("basic")!!
        PlanFixtures.assertAmount("0", basic.earnedCredits)
        assertTrue(report.unclassified.isEmpty())
        assertTrue(report.trace.any { it.rule == "override-exclude" })
    }

    @Test
    fun overrideRetreatRestoresAutomaticMatching() {
        val plan = planFixture()
        val attempts = listOf(
            PlanFixtures.attempt("MATH1", name = "高等数学A", credits = "5", id = "ov3")
        )
        val overrides = listOf(
            makeOverride("o3a", "ov3", OverrideAction.EXCLUDE, null, "先排除", Instant.parse("2026-01-01T00:00:00Z")),
            makeOverride("o3b", "ov3", OverrideAction.RETRACT, null, "撤销排除恢复自动归属", Instant.parse("2026-02-01T00:00:00Z"))
        )
        val report = DegreeAuditor.audit(plan, attempts, overrides, now)
        val basic = report.groupById("basic")!!
        PlanFixtures.assertAmount("5", basic.earnedCredits, "撤销认定后应回到自动匹配")
        assertTrue(report.trace.any { it.rule == "override-retract" })
    }

    @Test
    fun sameCourseNeverCountsTwiceAcrossGroups() {
        // 同一门课同时列在两个组：只能进先序第一组
        val plan = TrainingPlan(
            id = "dup-plan",
            title = "重复候选方案",
            version = "1",
            applicableGradeYears = setOf(1, 2, 3, 4),
            majors = emptySet(),
            source = PlanSource.OFFICIAL_IMPORT,
            confirmedForStudent = true,
            groups = listOf(
                RequirementGroup("g1", "组一", RequirementKind.REQUIRED, BigDecimal("3"),
                    courses = listOf(PlanCourseRef("MATH1", "高等数学A"))),
                RequirementGroup("g2", "组二", RequirementKind.ELECTIVE, BigDecimal("3"),
                    courses = listOf(PlanCourseRef("MATH1", "高等数学A")))
            )
        )
        val attempts = listOf(PlanFixtures.attempt("MATH1", name = "高等数学A", credits = "5", id = "d1"))
        val report = DegreeAuditor.audit(plan, attempts, emptyList(), now)
        val g1 = report.groupById("g1")!!
        val g2 = report.groupById("g2")!!
        PlanFixtures.assertAmount("5", g1.earnedCredits)
        PlanFixtures.assertAmount("0", g2.earnedCredits)
        PlanFixtures.assertAmount("5", report.totalEarnedCredits, "总学分不得重复计算")
    }

    @Test
    fun gapsAndRisksExposeSeasonalAndPrerequisite() {
        val plan = planFixture()
        // 只修高等数学：程序设计基础（春季+先修已修）与思想道德与法治未修
        val attempts = listOf(
            PlanFixtures.attempt("MATH1", name = "高等数学A", credits = "5", id = "g1")
        )
        val report = DegreeAuditor.audit(plan, attempts, emptyList(), now)
        assertTrue(report.gaps.any { it.groupId == "basic" })
        val seasonal = report.risks.filter { it.kind == PlanRiskKind.SEASONAL_OFFERING }
        assertTrue(seasonal.any { it.title.contains("程序设计基础") })
        // 先修已修完，不应出现 PREREQUISITE_UNMET for 程序设计基础
        assertFalse(report.risks.any { it.kind == PlanRiskKind.PREREQUISITE_UNMET && it.title.contains("程序设计基础") })
    }

    @Test
    fun prerequisiteRiskRaisedWhenPrereqMissing() {
        val plan = planFixture()
        // 什么都没修：程序设计基础的先修「高等数学A」未完成
        val report = DegreeAuditor.audit(plan, emptyList(), emptyList(), now)
        assertTrue(report.risks.any {
            it.kind == PlanRiskKind.PREREQUISITE_UNMET && it.title.contains("程序设计基础")
        })
    }

    @Test
    fun trustIsEstimatedWhenPlanNotConfirmed() {
        val plan = planFixture().copy(confirmedForStudent = false)
        val report = DegreeAuditor.audit(plan, emptyList(), emptyList(), now)
        assertEquals(Provenance.ESTIMATED, report.trust)
        val confirmed = DegreeAuditor.audit(planFixture(), emptyList(), emptyList(), now)
        assertEquals(Provenance.DERIVED, confirmed.trust)
        assertEquals("本报告是个人规划参考，不代表学校毕业审核结论", confirmed.personalPlanningDisclaimer)
    }

    @Test
    fun failedAttemptDoesNotCount() {
        val plan = planFixture()
        val attempts = listOf(
            PlanFixtures.attempt("MATH1", name = "高等数学A", credits = "5", passed = false, rawGrade = "40", id = "f1")
        )
        val report = DegreeAuditor.audit(plan, attempts, emptyList(), now)
        PlanFixtures.assertAmount("0", report.totalEarnedCredits)
        assertTrue(report.unclassified.isEmpty())
        assertTrue(report.trace.any { it.rule == "not-passed" })
    }

    @Test
    fun traceCoversEveryCreditedCourse() {
        val plan = planFixture()
        val attempts = listOf(
            PlanFixtures.attempt("MATH1", name = "高等数学A", credits = "5", id = "t1"),
            PlanFixtures.attempt("ART9", name = "方案外课程", credits = "1", id = "t2")
        )
        val report = DegreeAuditor.audit(plan, attempts, emptyList(), now)
        assertTrue(report.trace.any { it.courseName == "高等数学A" })
        assertTrue(report.trace.any { it.courseName == "方案外课程" })
        // 轨迹序列号连续
        report.trace.forEachIndexed { index, step -> assertEquals(index + 1, step.sequence) }
        assertTrue(report.basis.contains("示范培养方案"))
    }

    @Test
    fun renameOldAndNewCodesAreOneLogicalCourseAndCreditedOnce() {
        val plan = planFixture()
        val attempts = listOf(
            PlanFixtures.attempt("ETHIC-OLD", name = "思想道德修养", credits = "3", id = "old-pass", academicYear = "2023-2024"),
            PlanFixtures.attempt("ETHIC1", name = "思想道德与法治", credits = "3", id = "new-pass", academicYear = "2024-2025", attemptType = AttemptType.RETAKE)
        )
        val report = DegreeAuditor.audit(plan, attempts, emptyList(), now)
        val basic = report.groupById("basic")!!
        PlanFixtures.assertAmount("3", basic.earnedCredits, "旧码/新码各通过一次仍只能入账一次")
        assertEquals("逻辑课程只能产生一条入账记录", 1, basic.assignedCourses.size)
        PlanFixtures.assertAmount("3", report.totalEarnedCredits)
        assertTrue(report.trace.any { it.rule == "rename" && it.basis.contains("ETHIC-OLD/ETHIC1") })
        assertTrue(report.trace.any { it.rule == "retake-dedupe" })
        assertTrue(report.representativeAttemptIds.containsKey("ETHIC1"))
    }

    @Test
    fun mixedParentDirectCoursesAreAssignedInsteadOfSilentlyDropped() {
        val mixed = RequirementGroup(
            id = "mixed",
            title = "混合模块",
            kind = RequirementKind.REQUIRED,
            requiredCredits = BigDecimal("6"),
            courses = listOf(PlanCourseRef("DIRECT1", "直接课程")),
            children = listOf(
                RequirementGroup(
                    id = "mixed-child",
                    title = "子模块",
                    kind = RequirementKind.REQUIRED,
                    requiredCredits = BigDecimal("3"),
                    courses = listOf(PlanCourseRef("CHILD1", "子组课程"))
                )
            )
        )
        val plan = planFixture().copy(groups = listOf(mixed), substitutions = emptyList(), renames = emptyList())
        val attempts = listOf(
            PlanFixtures.attempt("DIRECT1", name = "直接课程", credits = "2", id = "direct-1"),
            PlanFixtures.attempt("CHILD1", name = "子组课程", credits = "3", id = "child-1")
        )
        val report = DegreeAuditor.audit(plan, attempts, emptyList(), now)
        assertTrue("直接课程不得落入未归类", report.unclassified.isEmpty())
        val parent = report.groupById("mixed")!!
        PlanFixtures.assertAmount("5", parent.earnedCredits, "父组应聚合直接课程与子组课程")
        assertTrue(parent.assignedCourses.any { it.course.courseKey == "DIRECT1" })
        assertTrue(report.trace.any { it.rule == "match-code" && it.basis.contains("混合组直接课程") })
    }

    @Test
    fun fulfilledSubstitutionDoesNotRemainPending() {
        val plan = planFixture()
        val attempts = listOf(
            PlanFixtures.attempt("CS202", name = "数据结构与算法", credits = "4", id = "s1")
        )
        val report = DegreeAuditor.audit(plan, attempts, emptyList(), now)
        val elective = report.groupById("elective")!!
        assertTrue("被替代课程不得继续留在待修清单", elective.pendingCourses.none { it.name == "数据结构" })
        assertTrue(report.gaps.none { gap -> gap.pendingCourses.any { it.name == "数据结构" } })
    }

    @Test
    fun overrideBoundToAnotherImportDoesNotApply() {
        val plan = planFixture()
        val attempts = listOf(PlanFixtures.attempt("ART101", name = "艺术鉴赏", credits = "2", id = "ov-bound"))
        val foreign = makeOverride(
            "o-foreign", "ov-bound", OverrideAction.ASSIGN, "open", "其他方案中的认定"
        ).copy(planImportId = "other-import", planId = plan.id, planVersion = plan.version)
        val report = DegreeAuditor.audit(plan, attempts, listOf(foreign), now, planImportId = "current-import")
        PlanFixtures.assertAmount("0", report.groupById("open")!!.earnedCredits)
        assertEquals(1, report.unclassified.size)
        assertTrue(report.trace.any { it.rule == "override-plan-mismatch" })

        val bound = foreign.copy(id = "o-bound", planImportId = "current-import")
        val applicable = DegreeAuditor.audit(plan, attempts, listOf(bound), now, planImportId = "current-import")
        PlanFixtures.assertAmount("2", applicable.groupById("open")!!.earnedCredits)
    }

    @Test
    fun auditTraceCarriesAttemptSemesterAndGradeSource() {
        val plan = planFixture()
        val attempts = listOf(PlanFixtures.attempt("MATH1", name = "高等数学A", credits = "5", id = "trace-attempt"))
        val report = DegreeAuditor.audit(plan, attempts, emptyList(), now)
        val match = report.trace.first { it.rule == "match-code" }
        assertEquals("trace-attempt", match.attemptId)
        assertEquals("2024-2025", match.academicYear)
        assertEquals(1, match.termNumber)
        assertEquals(cn.edu.haut.campus.core.model.CourseSource.OFFICIAL_JW, match.gradeSource)
    }


    @Test
    fun completelyUnboundOverrideIsInert() {
        val plan = planFixture()
        val attempts = listOf(PlanFixtures.attempt("ART101", name = "艺术鉴赏", credits = "2", id = "ov-unbound"))
        val unbound = makeOverride("o-unbound", "ov-unbound", OverrideAction.ASSIGN, "open", "缺少方案维度的历史对象")
            .copy(planImportId = null, planId = null, planVersion = null)
        val report = DegreeAuditor.audit(plan, attempts, listOf(unbound), now)
        PlanFixtures.assertAmount("0", report.groupById("open")!!.earnedCredits)
        assertEquals(1, report.unclassified.size)
        assertTrue(report.trace.any { it.rule == "override-plan-mismatch" })
    }

    @Test
    fun sameNameDifferentExplicitCodeIsNotMergedByRename() {
        val shared = PlanCourseRef("ART101", "Survey")
        val group = PlanFixtures.group(
            id = "g-explicit",
            credits = "6",
            courses = listOf(PlanCourseRef("HIST201", "Survey"), shared),
            title = "显式代码组"
        )
        val plan = PlanFixtures.plan(listOf(group)).copy(
            renames = listOf(
                CourseRename(
                    was = PlanCourseRef("HIST101", "Survey"),
                    now = PlanCourseRef("HIST201", "Survey")
                )
            )
        )
        val attempts = listOf(
            PlanFixtures.attempt("HIST101", name = "Survey", credits = "3", id = "hist-old"),
            PlanFixtures.attempt("ART101", name = "Survey", credits = "3", id = "art-same-name")
        )
        val report = DegreeAuditor.audit(plan, attempts, emptyList(), now)
        val progress = report.groupById("g-explicit")!!
        PlanFixtures.assertAmount("6", progress.earnedCredits, "同名不同码是两门课程，不得被改名规则误并为重修")
        assertEquals(2, progress.assignedCourses.size)
        PlanFixtures.assertAmount("6", report.totalEarnedCredits)
        assertEquals("只有 HIST101 可命中显式代码改名规则", 1, report.trace.count { it.rule == "rename" })
    }

    @Test
    fun exactCodedRenameRuleWinsOverEarlierNameOnlyRule() {
        val group = PlanFixtures.group(
            id = "g-rename-priority",
            credits = "3",
            courses = listOf(PlanCourseRef("HIST201", "Survey")),
            title = "改名优先组"
        )
        val plan = PlanFixtures.plan(listOf(group)).copy(
            renames = listOf(
                CourseRename(
                    was = PlanCourseRef(null, "Survey"),
                    now = PlanCourseRef("NAMEONLY", "Survey Renamed")
                ),
                CourseRename(
                    was = PlanCourseRef("HIST101", "Survey"),
                    now = PlanCourseRef("HIST201", "Survey")
                )
            )
        )
        val report = DegreeAuditor.audit(
            plan,
            listOf(PlanFixtures.attempt("HIST101", name = "Survey", credits = "3", id = "hist-exact")),
            emptyList(),
            now
        )
        PlanFixtures.assertAmount("3", report.groupById("g-rename-priority")!!.earnedCredits)
        assertTrue(report.representativeAttemptIds.containsKey("HIST201"))
    }

    @Test
    fun blankCourseKeyFailedAttemptDoesNotCrashWholeAudit() {
        val plan = planFixture()
        val attempts = listOf(
            PlanFixtures.attempt("  ", name = "缺码失败课", credits = "2", passed = false, rawGrade = "55", numericScore = "55", gradePoint = "0", id = "blank-failed"),
            PlanFixtures.attempt("MATH1", name = "高等数学A", credits = "5", id = "math-pass")
        )
        val report = DegreeAuditor.audit(plan, attempts, emptyList(), now)
        PlanFixtures.assertAmount("5", report.totalEarnedCredits, "一条缺码失败成绩不得拖垮整次审计")
        assertTrue(report.trace.any { it.rule == "not-passed" && it.courseName == "缺码失败课" })
    }

    @Test
    fun blankCourseKeyPassedAttemptIsConservativelyUnclassified() {
        val plan = planFixture()
        val attempts = listOf(
            PlanFixtures.attempt("", name = "高等数学A", credits = "5", id = "blank-passed")
        )
        val report = DegreeAuditor.audit(plan, attempts, emptyList(), now)
        assertEquals(1, report.unclassified.size)
        assertTrue(report.unclassified.first().courseKey.startsWith("blank-key:"))
        PlanFixtures.assertAmount("0", report.groupById("basic")!!.earnedCredits, "缺码课程不得仅凭名称自动入账")
        assertTrue(report.trace.any { it.rule == "blank-course-key" && it.attemptId == "blank-passed" })
    }

    @Test
    fun childGroupWinsWhenMixedParentAndChildBothListSameCourse() {
        val shared = PlanCourseRef("X", "共享课程")
        val child = PlanFixtures.group(
            id = "child",
            credits = "4",
            courses = listOf(shared),
            title = "子要求"
        )
        val parent = PlanFixtures.group(
            id = "parent",
            credits = "6",
            courses = listOf(shared),
            children = listOf(child),
            title = "父要求"
        )
        val plan = PlanFixtures.plan(listOf(parent))
        val report = DegreeAuditor.audit(
            plan,
            listOf(PlanFixtures.attempt("X", name = "共享课程", credits = "3", id = "x-pass")),
            emptyList(),
            now
        )
        val childProgress = report.groupById("child")!!
        val parentProgress = report.groupById("parent")!!
        PlanFixtures.assertAmount("3", childProgress.earnedCredits)
        PlanFixtures.assertAmount("1", childProgress.remainingCredits, "X 必须先抵扣更具体的 child 要求")
        PlanFixtures.assertAmount("3", parentProgress.earnedCredits, "父组只聚合子组入账")
        PlanFixtures.assertAmount("3", parentProgress.remainingCredits)
        assertTrue(parentProgress.assignedCourses.isEmpty())
        assertEquals(listOf("parent"), childProgress.assignedCourses.single().otherCandidateGroupIds)
        assertTrue("子组已承接的课程不得继续列为父组待修", parentProgress.pendingCourses.none { it.name == "共享课程" })
        assertTrue(
            "父组缺口详情也不得把子组已修课程列为 pending",
            report.gaps.none { gap -> gap.groupId == "parent" && gap.pendingCourses.any { it.name == "共享课程" } }
        )
        assertEquals("child", parentProgress.subtreeAssignedCourses.single().groupId)
        PlanFixtures.assertAmount("3", report.totalEarnedCredits)
    }

    @Test
    fun nameOnlyRenameKeepsSameRawCodeAsOneLogicalCourse() {
        val group = PlanFixtures.group(
            id = "g-rename-no-target-code",
            credits = "3",
            courses = listOf(PlanCourseRef("M101", "Engineering Math")),
            title = "缺目标码改名组"
        )
        val plan = PlanFixtures.plan(listOf(group)).copy(
            renames = listOf(
                CourseRename(
                    was = PlanCourseRef(null, "Applied Math"),
                    now = PlanCourseRef(null, "Engineering Math")
                )
            )
        )
        val attempts = listOf(
            PlanFixtures.attempt("M101", name = "Applied Math", credits = "3", id = "old-title", academicYear = "2023-2024"),
            PlanFixtures.attempt("M101", name = "Engineering Math", credits = "3", id = "new-title", academicYear = "2024-2025", attemptType = AttemptType.RETAKE)
        )
        val report = DegreeAuditor.audit(plan, attempts, emptyList(), now)
        val progress = report.groupById("g-rename-no-target-code")!!
        PlanFixtures.assertAmount("3", progress.earnedCredits, "目标 code 缺失时同一 raw code 仍是一门逻辑课程")
        assertEquals(1, progress.assignedCourses.size)
        PlanFixtures.assertAmount("3", report.totalEarnedCredits)
    }

    @Test
    fun explicitRequirementCodeDoesNotFallBackToSameName() {
        val group = PlanFixtures.group(
            id = "g-code-strict",
            credits = "3",
            courses = listOf(PlanCourseRef("HIST201", "Survey")),
            title = "显式代码禁配组"
        )
        val plan = PlanFixtures.plan(listOf(group))
        val report = DegreeAuditor.audit(
            plan,
            listOf(PlanFixtures.attempt("ART101", name = "Survey", credits = "3", id = "same-name-different-code")),
            emptyList(),
            now
        )
        PlanFixtures.assertAmount("0", report.totalEarnedCredits, "同名不同码不得凭名称入账")
        assertEquals(1, report.unclassified.size)
        assertEquals("ART101", report.unclassified.single().courseKey)
    }

    @Test
    fun multipleOldCodesMappedToSameNameOnlyTargetAreOneLogicalCourse() {
        val group = PlanFixtures.group(
            id = "g-rename-alias",
            credits = "3",
            courses = listOf(PlanCourseRef(null, "Engineering Math")),
            title = "改名别名组"
        )
        val target = PlanCourseRef(null, "Engineering Math")
        val plan = PlanFixtures.plan(listOf(group)).copy(
            renames = listOf(
                CourseRename(was = PlanCourseRef("M101", "Applied Math"), now = target),
                CourseRename(was = PlanCourseRef("M102", "Applied Math"), now = target)
            )
        )
        val report = DegreeAuditor.audit(
            plan,
            listOf(
                PlanFixtures.attempt("M101", name = "Applied Math", credits = "3", id = "old-code-a", academicYear = "2022-2023"),
                PlanFixtures.attempt("M102", name = "Applied Math", credits = "3", id = "old-code-b", academicYear = "2023-2024", attemptType = AttemptType.RETAKE),
                PlanFixtures.attempt("M201", name = "Engineering Math", credits = "3", id = "new-title-retake", academicYear = "2024-2025", attemptType = AttemptType.RETAKE)
            ),
            emptyList(),
            now
        )
        val progress = report.groupById("g-rename-alias")!!
        PlanFixtures.assertAmount("3", progress.earnedCredits, "同一 name-only 改名目标只能入账一次")
        assertEquals(1, progress.assignedCourses.size)
        PlanFixtures.assertAmount("3", report.totalEarnedCredits)
        assertTrue(report.trace.any { it.rule == "retake-dedupe" })
    }

    @Test
    fun nameOnlyRenameTargetUsesUniqueDeclaredRequirementCode() {
        val group = PlanFixtures.group(
            id = "g-rename-infer-code",
            credits = "3",
            courses = listOf(PlanCourseRef("M201", "Engineering Math")),
            title = "目标码推断组"
        )
        val plan = PlanFixtures.plan(listOf(group)).copy(
            renames = listOf(
                CourseRename(
                    was = PlanCourseRef(null, "Applied Math"),
                    now = PlanCourseRef(null, "Engineering Math")
                )
            )
        )
        val report = DegreeAuditor.audit(
            plan,
            listOf(
                PlanFixtures.attempt("M101", name = "Applied Math", credits = "3", id = "old-code", academicYear = "2023-2024"),
                PlanFixtures.attempt("M201", name = "Engineering Math", credits = "3", id = "new-code", academicYear = "2024-2025", attemptType = AttemptType.RETAKE)
            ),
            emptyList(),
            now
        )
        val progress = report.groupById("g-rename-infer-code")!!
        PlanFixtures.assertAmount("3", progress.earnedCredits, "唯一声明的目标 code 必须让旧码/新码合并入账一次")
        assertEquals(1, progress.assignedCourses.size)
        assertTrue(report.representativeAttemptIds.containsKey("M201"))
        PlanFixtures.assertAmount("3", report.totalEarnedCredits)
    }

    @Test
    fun conflictingCodeForInferredRenameTargetDoesNotMergeByName() {
        val group = PlanFixtures.group(
            id = "g-rename-infer-conflict",
            credits = "3",
            courses = listOf(PlanCourseRef("M201", "Engineering Math")),
            title = "目标码冲突组"
        )
        val plan = PlanFixtures.plan(listOf(group)).copy(
            renames = listOf(
                CourseRename(
                    was = PlanCourseRef(null, "Applied Math"),
                    now = PlanCourseRef(null, "Engineering Math")
                )
            )
        )
        val report = DegreeAuditor.audit(
            plan,
            listOf(PlanFixtures.attempt("ART999", name = "Engineering Math", credits = "3", id = "conflicting-target-code")),
            emptyList(),
            now
        )
        PlanFixtures.assertAmount("0", report.totalEarnedCredits, "可推断目标 code 后，同名不同码不得被吸附为改名课程")
        assertEquals(1, report.unclassified.size)
    }

    @Test
    fun blankKeyAttemptsStayOutsideRenameAggregationAndDoNotBlockCodedPass() {
        val group = PlanFixtures.group(
            id = "g-blank-rename-isolation",
            credits = "3",
            courses = listOf(PlanCourseRef("M201", "Engineering Math")),
            title = "缺码隔离组"
        )
        val plan = PlanFixtures.plan(listOf(group)).copy(
            renames = listOf(
                CourseRename(
                    was = PlanCourseRef(null, "Applied Math"),
                    now = PlanCourseRef(null, "Engineering Math")
                )
            )
        )
        val report = DegreeAuditor.audit(
            plan,
            listOf(
                PlanFixtures.attempt("", name = "Applied Math", credits = "3", passed = false, rawGrade = "45", numericScore = "45", gradePoint = "0", id = "blank-failed"),
                PlanFixtures.attempt(" ", name = "Applied Math", credits = "3", id = "blank-passed"),
                PlanFixtures.attempt("M201", name = "Engineering Math", credits = "3", id = "coded-pass")
            ),
            emptyList(),
            now
        )
        val progress = report.groupById("g-blank-rename-isolation")!!
        PlanFixtures.assertAmount("3", progress.earnedCredits, "缺码成绩不得污染有码通过记录的自动入账")
        PlanFixtures.assertAmount("3", report.totalEarnedCredits)
        assertEquals(1, report.unclassified.size)
        assertEquals("blank-key:applied math", report.unclassified.single().courseKey)
        assertTrue(report.trace.any { it.rule == "blank-course-key" && it.attemptId == "blank-passed" })
        assertTrue(report.trace.any { it.rule == "match-code" && it.attemptId == "coded-pass" })
    }

    @Test
    fun ambiguousNameOnlyRenameDoesNotEraseCodedTargetCredits() {
        val group = PlanFixtures.group(
            id = "g-ambiguous-rename",
            credits = "6",
            courses = listOf(
                PlanCourseRef("HIST201", "Survey"),
                PlanCourseRef("ART101", "Survey")
            ),
            title = "歧义改名组"
        )
        val plan = PlanFixtures.plan(listOf(group)).copy(
            renames = listOf(
                CourseRename(
                    was = PlanCourseRef(null, "Old Survey"),
                    now = PlanCourseRef(null, "Survey")
                )
            )
        )
        val report = DegreeAuditor.audit(
            plan,
            listOf(
                PlanFixtures.attempt("HIST201", name = "Survey", credits = "3", id = "survey-hist"),
                PlanFixtures.attempt("ART101", name = "Survey", credits = "3", id = "survey-art")
            ),
            emptyList(),
            now
        )
        val progress = report.groupById("g-ambiguous-rename")!!
        PlanFixtures.assertAmount("6", progress.earnedCredits, "目标 code 歧义时必须禁用 name-only 改名而不是吞掉已修学分")
        assertEquals(2, progress.assignedCourses.size)
        PlanFixtures.assertAmount("6", report.totalEarnedCredits)
    }

    @Test
    fun renamedSubstituteUsesSubstitutionDeclaredCode() {
        val group = PlanFixtures.group(
            id = "g-renamed-substitute",
            credits = "3",
            courses = listOf(PlanCourseRef("CORE101", "Core Math")),
            title = "改名替代组"
        )
        val plan = PlanFixtures.plan(listOf(group)).copy(
            substitutions = listOf(
                SubstitutionRule(
                    course = PlanCourseRef("SUB201", "Substitute Math"),
                    replaces = PlanCourseRef("CORE101", "Core Math"),
                    note = "合成替代规则"
                )
            ),
            renames = listOf(
                CourseRename(
                    was = PlanCourseRef(null, "Old Substitute Math"),
                    now = PlanCourseRef(null, "Substitute Math")
                )
            )
        )
        val report = DegreeAuditor.audit(
            plan,
            listOf(PlanFixtures.attempt("OLD1", name = "Old Substitute Math", credits = "3", id = "renamed-substitute-pass")),
            emptyList(),
            now
        )
        val progress = report.groupById("g-renamed-substitute")!!
        PlanFixtures.assertAmount("3", progress.earnedCredits, "改名后的替代课程必须仍能按替代声明入账")
        assertTrue(progress.pendingCourses.none { it.name == "Core Math" })
        assertTrue(report.trace.any { it.rule == "substitute" && it.attemptId == "renamed-substitute-pass" })
    }

    @Test
    fun chainedRenamesResolveToFinalTargetAndCreditOnce() {
        val group = PlanFixtures.group(
            id = "g-rename-chain",
            credits = "3",
            courses = listOf(PlanCourseRef("C301", "Final Name")),
            title = "链式改名组"
        )
        val plan = PlanFixtures.plan(listOf(group)).copy(
            renames = listOf(
                CourseRename(
                    was = PlanCourseRef("C101", "Original Name"),
                    now = PlanCourseRef("C201", "Intermediate Name")
                ),
                CourseRename(
                    was = PlanCourseRef(null, "Intermediate Name"),
                    now = PlanCourseRef("C301", "Final Name")
                )
            )
        )
        val report = DegreeAuditor.audit(
            plan,
            listOf(
                PlanFixtures.attempt("C101", name = "Original Name", credits = "3", id = "chain-original", academicYear = "2022-2023"),
                PlanFixtures.attempt("C201", name = "Intermediate Name", credits = "3", id = "chain-intermediate", academicYear = "2023-2024", attemptType = AttemptType.RETAKE),
                PlanFixtures.attempt("C301", name = "Final Name", credits = "3", id = "chain-final", academicYear = "2024-2025", attemptType = AttemptType.RETAKE)
            ),
            emptyList(),
            now
        )
        val progress = report.groupById("g-rename-chain")!!
        PlanFixtures.assertAmount("3", progress.earnedCredits, "链式改名必须解析到最终目标且只入账一次")
        assertEquals(1, progress.assignedCourses.size)
        assertTrue(report.representativeAttemptIds.containsKey("C301"))
        PlanFixtures.assertAmount("3", report.totalEarnedCredits)
    }

    @Test
    fun descendantSameNameDifferentCodeDoesNotClearParentPending() {
        val parentRef = PlanCourseRef("P1", "Shared")
        val childRef = PlanCourseRef("C1", "Shared")
        val child = PlanFixtures.group(
            id = "child-code-specific",
            credits = "3",
            courses = listOf(childRef),
            title = "子代码要求"
        )
        val parent = PlanFixtures.group(
            id = "parent-code-specific",
            credits = "6",
            courses = listOf(parentRef),
            children = listOf(child),
            title = "父代码要求"
        )
        val report = DegreeAuditor.audit(
            PlanFixtures.plan(listOf(parent)),
            listOf(PlanFixtures.attempt("C1", name = "Shared", credits = "3", id = "child-coded-pass")),
            emptyList(),
            now
        )
        val childProgress = report.groupById("child-code-specific")!!
        val parentProgress = report.groupById("parent-code-specific")!!
        PlanFixtures.assertAmount("3", childProgress.earnedCredits)
        PlanFixtures.assertAmount("3", parentProgress.earnedCredits, "子组学分仍可聚合进父组汇总约束")
        assertEquals("同名不同码不得抵扣父组显式 code 课程", listOf("P1"), parentProgress.pendingCourses.map { it.code })
    }

    @Test
    fun laterBroadNameOnlyRuleDoesNotOverrideSameTitleCodedRename() {
        val group = PlanFixtures.group(
            id = "g-broad-later-rename",
            credits = "3",
            courses = listOf(PlanCourseRef("HIST201", "Survey")),
            title = "后置宽泛改名组"
        )
        val plan = PlanFixtures.plan(listOf(group)).copy(
            renames = listOf(
                CourseRename(
                    was = PlanCourseRef("HIST101", "Survey"),
                    now = PlanCourseRef("HIST201", "Survey")
                ),
                CourseRename(
                    was = PlanCourseRef(null, "Survey"),
                    now = PlanCourseRef("NAMEONLY", "Survey Renamed")
                )
            )
        )
        val report = DegreeAuditor.audit(
            plan,
            listOf(PlanFixtures.attempt("HIST101", name = "Survey", credits = "3", id = "same-title-coded-pass")),
            emptyList(),
            now
        )
        PlanFixtures.assertAmount("3", report.groupById("g-broad-later-rename")!!.earnedCredits)
        assertTrue(report.representativeAttemptIds.containsKey("HIST201"))
        assertTrue(report.unclassified.isEmpty())
    }

    @Test
    fun renameChainUsesCodedSuccessorForUncodedIntermediate() {
        val group = PlanFixtures.group(
            id = "g-chain-uncoded-intermediate",
            credits = "3",
            courses = listOf(PlanCourseRef("C301", "Final Name")),
            title = "缺中间码链式组"
        )
        val plan = PlanFixtures.plan(listOf(group)).copy(
            renames = listOf(
                CourseRename(
                    was = PlanCourseRef("C101", "Original Name"),
                    now = PlanCourseRef(null, "Intermediate Name")
                ),
                CourseRename(
                    was = PlanCourseRef("C201", "Intermediate Name"),
                    now = PlanCourseRef("C301", "Final Name")
                )
            )
        )
        val report = DegreeAuditor.audit(
            plan,
            listOf(PlanFixtures.attempt("C101", name = "Original Name", credits = "3", id = "uncoded-chain-original")),
            emptyList(),
            now
        )
        PlanFixtures.assertAmount("3", report.groupById("g-chain-uncoded-intermediate")!!.earnedCredits)
        assertTrue(report.representativeAttemptIds.containsKey("C301"))
        assertTrue(report.unclassified.isEmpty())
    }

    @Test
    fun reciprocalRenameCycleIsDisabledAndBothCodedCoursesKeepCredit() {
        val group = PlanFixtures.group(
            id = "g-reciprocal-rename",
            credits = "6",
            courses = listOf(
                PlanCourseRef("A101", "Algebra"),
                PlanCourseRef("B101", "Biology")
            ),
            title = "循环改名组"
        )
        val plan = PlanFixtures.plan(listOf(group)).copy(
            renames = listOf(
                CourseRename(
                    was = PlanCourseRef("A101", "Algebra"),
                    now = PlanCourseRef("B101", "Biology")
                ),
                CourseRename(
                    was = PlanCourseRef("B101", "Biology"),
                    now = PlanCourseRef("A101", "Algebra")
                )
            )
        )
        val report = DegreeAuditor.audit(
            plan,
            listOf(
                PlanFixtures.attempt("A101", name = "Algebra", credits = "3", id = "algebra-pass"),
                PlanFixtures.attempt("B101", name = "Biology", credits = "3", id = "biology-pass")
            ),
            emptyList(),
            now
        )
        val progress = report.groupById("g-reciprocal-rename")!!
        PlanFixtures.assertAmount("6", progress.earnedCredits, "循环改名必须禁用而不是把两门课合并成一门")
        assertEquals(2, progress.assignedCourses.size)
        PlanFixtures.assertAmount("6", report.totalEarnedCredits)
    }

    @Test
    fun conflictingIntermediateCodeCannotRideRenameChain() {
        val group = PlanFixtures.group(
            id = "g-chain-target-revalidation",
            credits = "3",
            courses = listOf(PlanCourseRef("C301", "Final")),
            title = "链上目标复核组"
        )
        val plan = PlanFixtures.plan(listOf(group)).copy(
            renames = listOf(
                CourseRename(
                    was = PlanCourseRef("C101", "Old"),
                    now = PlanCourseRef(null, "Intermediate")
                ),
                CourseRename(
                    was = PlanCourseRef("C201", "Intermediate"),
                    now = PlanCourseRef("C301", "Final")
                )
            )
        )
        val report = DegreeAuditor.audit(
            plan,
            listOf(
                PlanFixtures.attempt("C101", name = "Old", credits = "3", id = "valid-chain-source"),
                PlanFixtures.attempt("X201", name = "Intermediate", credits = "3", id = "conflicting-chain-target")
            ),
            emptyList(),
            now
        )
        PlanFixtures.assertAmount("3", report.totalEarnedCredits, "只有原始来源课可沿链入账；不同码同名中间课不得搭链")
        assertEquals(1, report.unclassified.size)
        assertEquals("X201", report.unclassified.single().courseKey)
    }

    @Test
    fun codedRenameChainSurvivesIntermediateTitleVariant() {
        val group = PlanFixtures.group(
            id = "g-chain-title-variant",
            credits = "3",
            courses = listOf(PlanCourseRef("C301", "Final Math")),
            title = "中间标题变体组"
        )
        val plan = PlanFixtures.plan(listOf(group)).copy(
            renames = listOf(
                CourseRename(
                    was = PlanCourseRef("C101", "Old Math"),
                    now = PlanCourseRef("C201", "Applied Maths")
                ),
                CourseRename(
                    was = PlanCourseRef("C201", "Applied Mathematics"),
                    now = PlanCourseRef("C301", "Final Math")
                )
            )
        )
        val report = DegreeAuditor.audit(
            plan,
            listOf(PlanFixtures.attempt("C101", name = "Old Math", credits = "3", id = "title-variant-chain-source")),
            emptyList(),
            now
        )
        PlanFixtures.assertAmount("3", report.groupById("g-chain-title-variant")!!.earnedCredits)
        assertTrue(report.representativeAttemptIds.containsKey("C301"))
        assertTrue(report.unclassified.isEmpty())
    }

    @Test
    fun exactCodedSuccessorContinuesAfterNameOnlyCanonicalStart() {
        val group = PlanFixtures.group(
            id = "g-name-only-start-chain",
            credits = "3",
            courses = listOf(PlanCourseRef("HIST301", "Advanced Survey")),
            title = "name-only 起点链式组"
        )
        val plan = PlanFixtures.plan(listOf(group)).copy(
            renames = listOf(
                CourseRename(
                    was = PlanCourseRef(null, "Survey"),
                    now = PlanCourseRef("HIST201", "Survey")
                ),
                CourseRename(
                    was = PlanCourseRef("HIST201", "Survey"),
                    now = PlanCourseRef("HIST301", "Advanced Survey")
                )
            )
        )
        val report = DegreeAuditor.audit(
            plan,
            listOf(PlanFixtures.attempt("HIST101", name = "Survey", credits = "3", id = "name-only-start-pass")),
            emptyList(),
            now
        )
        PlanFixtures.assertAmount("3", report.groupById("g-name-only-start-chain")!!.earnedCredits)
        assertTrue(report.representativeAttemptIds.containsKey("HIST301"))
        assertTrue(report.unclassified.isEmpty())
    }

    @Test
    fun noncyclicEntryIntoEarlierClosingCycleIsRejected() {
        val group = PlanFixtures.group(
            id = "g-cycle-entry",
            credits = "3",
            courses = listOf(PlanCourseRef("C301", "Final")),
            title = "循环入口组"
        )
        val plan = PlanFixtures.plan(listOf(group)).copy(
            renames = listOf(
                CourseRename(
                    was = PlanCourseRef("C301", "Final"),
                    now = PlanCourseRef("C201", "Intermediate")
                ),
                CourseRename(
                    was = PlanCourseRef("C101", "Old"),
                    now = PlanCourseRef(null, "Intermediate")
                ),
                CourseRename(
                    was = PlanCourseRef("C201", "Intermediate"),
                    now = PlanCourseRef("C301", "Final")
                )
            )
        )
        val report = DegreeAuditor.audit(
            plan,
            listOf(PlanFixtures.attempt("C101", name = "Old", credits = "3", id = "acyclic-entry-pass")),
            emptyList(),
            now
        )
        PlanFixtures.assertAmount("0", report.totalEarnedCredits, "非循环入口不得借用已禁用的循环后继入账")
        assertEquals(1, report.unclassified.size)
        assertEquals("C101", report.unclassified.single().courseKey)
    }

    @Test
    fun sameCodeTitleTransitionDoesNotCreateFalseChainFork() {
        val group = PlanFixtures.group(
            id = "g-chain-title-transition",
            credits = "3",
            courses = listOf(PlanCourseRef("C301", "Advanced Math")),
            title = "同码标题演进链式组"
        )
        val plan = PlanFixtures.plan(listOf(group)).copy(
            renames = listOf(
                CourseRename(
                    was = PlanCourseRef("C101", "Old Math"),
                    now = PlanCourseRef("C201", "Applied Math")
                ),
                CourseRename(
                    was = PlanCourseRef("C201", "Applied Math"),
                    now = PlanCourseRef("C201", "Applied Mathematics")
                ),
                CourseRename(
                    was = PlanCourseRef("C201", "Applied Mathematics"),
                    now = PlanCourseRef("C301", "Advanced Math")
                )
            )
        )
        val report = DegreeAuditor.audit(
            plan,
            listOf(PlanFixtures.attempt("C101", name = "Old Math", credits = "3", id = "same-code-title-chain")),
            emptyList(),
            now
        )
        PlanFixtures.assertAmount("3", report.groupById("g-chain-title-transition")!!.earnedCredits)
        assertTrue(report.representativeAttemptIds.containsKey("C301"))
        assertTrue(report.unclassified.isEmpty())
    }

    @Test
    fun tiedSameCodeTitleAliasesPreferTranscriptTitleRegardlessOfRuleOrder() {
        val first = CourseRename(
            was = PlanCourseRef("A101", "Alias Source A"),
            now = PlanCourseRef("M201", "Applied Math")
        )
        val second = CourseRename(
            was = PlanCourseRef("B101", "Alias Source B"),
            now = PlanCourseRef("M201", "Applied Mathematics")
        )
        listOf(false, true).forEach { reversed ->
            val group = PlanFixtures.group(
                id = "g-title-alias" + if (reversed) "-reversed" else "",
                credits = "3",
                courses = listOf(PlanCourseRef(null, "Applied Mathematics")),
                title = "标题别名组"
            )
            val rules = if (reversed) listOf(second, first) else listOf(first, second)
            val report = DegreeAuditor.audit(
                PlanFixtures.plan(listOf(group)).copy(renames = rules),
                listOf(PlanFixtures.attempt("M201", name = "Applied Mathematics", credits = "3", id = "title-alias-pass")),
                emptyList(),
                now
            )
            val progress = report.groupById(group.id)!!
            PlanFixtures.assertAmount("3", progress.earnedCredits, "同码标题别名不得因规则顺序丢账")
            assertEquals("Applied Mathematics", progress.assignedCourses.single().course.courseName)
            PlanFixtures.assertAmount("3", report.totalEarnedCredits)
        }
    }

    @Test
    fun divergentSameCodeSuccessorsAreRejectedForOldAndIntermediateCourses() {
        val group = PlanFixtures.group(
            id = "g-split-chain",
            credits = "3",
            courses = listOf(PlanCourseRef("C301", "Advanced Math")),
            title = "分叉链式组"
        )
        val plan = PlanFixtures.plan(listOf(group)).copy(
            renames = listOf(
                CourseRename(
                    was = PlanCourseRef("A101", "Old Math"),
                    now = PlanCourseRef("B201", "Applied Math")
                ),
                CourseRename(
                    was = PlanCourseRef("B201", "Applied Math"),
                    now = PlanCourseRef("C301", "Advanced Math")
                ),
                CourseRename(
                    was = PlanCourseRef("B201", "Applied Mathematics"),
                    now = PlanCourseRef("D401", "Statistics")
                )
            )
        )
        val report = DegreeAuditor.audit(
            plan,
            listOf(
                PlanFixtures.attempt("A101", name = "Old Math", credits = "3", id = "split-old-pass"),
                PlanFixtures.attempt("B201", name = "Applied Math", credits = "3", id = "split-intermediate-pass")
            ),
            emptyList(),
            now
        )
        PlanFixtures.assertAmount("0", report.totalEarnedCredits, "同码分叉后继目的地不明时不得给任何一端默认入账")
        assertEquals(2, report.unclassified.size)
        assertTrue(report.unclassified.any { it.courseKey == "A101" })
        assertTrue(report.unclassified.any { it.courseKey == "B201" })
    }

    @Test
    fun ambiguousTopScoringChainPoisonsTiedFallbackWinner() {
        val group = PlanFixtures.group(
            id = "g-ambiguous-fallback",
            credits = "3",
            courses = listOf(PlanCourseRef("C301", "Final")),
            title = "歧义同分组"
        )
        val plan = PlanFixtures.plan(listOf(group)).copy(
            renames = listOf(
                CourseRename(
                    was = PlanCourseRef("A101", "Start"),
                    now = PlanCourseRef("B201", "Middle")
                ),
                CourseRename(
                    was = PlanCourseRef("A101", "Start"),
                    now = PlanCourseRef("C301", "Final")
                ),
                CourseRename(
                    was = PlanCourseRef("B201", "Middle"),
                    now = PlanCourseRef("D401", "Option D")
                ),
                CourseRename(
                    was = PlanCourseRef("B201", "Middle"),
                    now = PlanCourseRef("E501", "Option E")
                )
            )
        )
        val report = DegreeAuditor.audit(
            plan,
            listOf(PlanFixtures.attempt("A101", name = "Start", credits = "3", id = "ambiguous-fallback-pass")),
            emptyList(),
            now
        )
        PlanFixtures.assertAmount("0", report.totalEarnedCredits, "同分路径存在歧义时不得让另一条路径默认获胜")
        assertEquals(1, report.unclassified.size)
        assertEquals("A101", report.unclassified.single().courseKey)
    }

}
