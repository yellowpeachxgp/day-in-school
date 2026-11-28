package cn.edu.haut.campus.core.selectionsandbox

import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.plan.AuditReport
import cn.edu.haut.campus.core.selection.ClassCapacity
import cn.edu.haut.campus.core.selection.ClassSlot
import cn.edu.haut.campus.core.selection.ConflictReport
import cn.edu.haut.campus.core.selection.DraftEntry
import cn.edu.haut.campus.core.selection.OccupiedSlot
import cn.edu.haut.campus.core.selection.OccupiedSource
import cn.edu.haut.campus.core.selection.SelectionCandidate
import cn.edu.haut.campus.core.selection.SelectionConflictAnalyzer
import cn.edu.haut.campus.core.selection.TeachingClass
import cn.edu.haut.campus.core.selection.TeachingWeeks
import cn.edu.haut.campus.core.solver.BranchAndBoundTimetableSolver
import cn.edu.haut.campus.core.solver.HardConstraint
import cn.edu.haut.campus.core.solver.ScheduleSolution
import cn.edu.haut.campus.core.solver.SelectionProblem
import cn.edu.haut.campus.core.solver.SolveResult
import cn.edu.haut.campus.core.solver.SolverClassSlot
import cn.edu.haut.campus.core.solver.TeachingClassOption
import cn.edu.haut.campus.core.solver.TimetableSolver
import cn.edu.haut.campus.core.solver.TravelTimeEstimate
import cn.edu.haut.campus.core.solver.UnknownTravelPolicy
import cn.edu.haut.campus.core.solver.WeightedPreference
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.util.Locale

/** 选课沙盘领域桥：选课草稿 → 求解器；培养方案缺口 → 候选优先级与覆盖解释。 */
object CourseSandboxPlanner {

    fun evaluate(
        input: CourseSandboxInput,
        solver: TimetableSolver = BranchAndBoundTimetableSolver.create(),
        budget: Duration = Duration.ofSeconds(2)
    ): CourseSandboxEvaluation {
        val matches = matchRequirements(input.offerings, input.auditReport)
        val problem = buildProblem(input, matches)
        val result = solver.solve(problem, maxSolutions = input.constraints.maxSolutions, budget = budget)
        val draftReports = analyzeDraftConflicts(input)
        val unresolved = unresolvedDraftEntries(input)
        val plans = when (result) {
            is SolveResult.Solutions -> result.ranked.filter { it.selections.isNotEmpty() }.map { solution ->
                val coverages = requirementCoverages(solution, matches, input.auditReport)
                GeneratedCoursePlan(
                    solution = solution,
                    completion = result.completion,
                    metrics = metricsFor(solution, input, coverages),
                    requirementCoverages = coverages
                )
            }
            is SolveResult.Infeasible -> emptyList()
        }
        val explanation = (result as? SolveResult.Infeasible)?.let { infeasible ->
            SandboxInfeasibleExplanation(
                conflictCoreLabels = infeasible.conflictCore.map { it.label },
                relaxationHints = infeasible.relaxations.map { relaxation ->
                    relaxation.explanation.ifBlank { relaxation.constraint.label + "：" + relaxation.action.name }
                },
                explanationStatusLabel = when (infeasible.explanationStatus) {
                    cn.edu.haut.campus.core.solver.ExplanationStatus.MINIMAL_VERIFIED -> "已验证最小冲突集"
                    cn.edu.haut.campus.core.solver.ExplanationStatus.BACKGROUND_INFEASIBLE -> "背景约束本身不可行"
                    cn.edu.haut.campus.core.solver.ExplanationStatus.EXPLANATION_UNKNOWN -> "预算内无法确认最小解释"
                    cn.edu.haut.campus.core.solver.ExplanationStatus.VERIFICATION_FAILED -> "解释校验失败，按未知处理"
                },
                draftConflictSummaries = draftReports.flatMap { report -> report.details.map { it.message } }.distinct()
            )
        }
        return CourseSandboxEvaluation(
            solveResult = result,
            requirementMatches = matches,
            generatedPlans = plans,
            draftConflictReports = draftReports,
            unresolvedDraftEntries = unresolved,
            infeasibleExplanation = explanation
        )
    }

    /** 编译求解问题。草稿中已指定的教学班是该 offering 的唯一候选，并作为必选约束验证可行性。 */
    fun buildProblem(
        input: CourseSandboxInput,
        requirementMatches: List<OfferingRequirementMatch> = matchRequirements(input.offerings, input.auditReport)
    ): SelectionProblem {
        val offeringById = input.offerings.associateBy { it.id }
        val resolvedDraft = resolvedDraftClasses(input)
        val pinnedClassByOffering = resolvedDraft.associate { it.entry.offeringId to it.teachingClass.id }
        val resolvedByOffering = resolvedDraft.associateBy { it.entry.offeringId }
        val candidates = ArrayList<TeachingClassOption>()
        for (offering in input.offerings) {
            val pinnedClassId = pinnedClassByOffering[offering.id]
            val classes = if (pinnedClassId == null) {
                offering.classes
            } else {
                offering.classes.filter { it.id == pinnedClassId }
            }
            for (teachingClass in classes) {
                val draftSlots = resolvedByOffering[offering.id]?.let { resolved -> slotsFor(resolved.entry, teachingClass) }
                val effectiveSlots = draftSlots ?: teachingClass.slots
                if (effectiveSlots.isEmpty()) continue
                candidates += teachingClass.toSolverOption(offering.name, offering.credits ?: BigDecimal.ZERO, input.locationResolver, draftSlots)
            }
        }

        val hard = ArrayList<HardConstraint>()
        val requiredOfferingIds = (pinnedClassByOffering.keys + input.constraints.requiredOfferingIds).toSortedSet()
        requiredOfferingIds.forEach { offeringId ->
            hard += HardConstraint.RequireOffering(offeringId, offeringById[offeringId]?.name)
        }
        if (input.constraints.excludeFullClasses || !input.constraints.allowUnknownCapacity) {
            hard += HardConstraint.CapacityPolicy(
                excludeFull = input.constraints.excludeFullClasses,
                allowUnknown = input.constraints.allowUnknownCapacity
            )
        }
        if (input.constraints.excludeFirstSection) {
            val weeks = TeachingWeeks.of(1..input.timeGrid.weekCount)
            hard += HardConstraint.TimeExclusion(
                slots = (1..7).map { weekday ->
                    SolverClassSlot(ClassSlot(weekday = weekday, startSection = 1, endSection = 1, weeks = weeks))
                }
            )
        }
        input.constraints.mutuallyExclusiveOfferingGroups.forEach { group ->
            hard += HardConstraint.MutualExclusion(group)
        }
        hard += HardConstraint.CommutePolicy(
            bufferMinutes = input.constraints.commuteBufferMinutes,
            unknownTravel = if (input.constraints.allowUnknownTravel) {
                UnknownTravelPolicy.ALLOW_WITH_WARNING
            } else {
                UnknownTravelPolicy.REJECT
            }
        )

        val soft = ArrayList<WeightedPreference>()
        soft += WeightedPreference.EarlySection(latestEarlySection = 1, costPerOccurrenceMilli = 100_000)
        soft += WeightedPreference.GapTime(costPerHourMilli = 20_000)
        soft += WeightedPreference.TravelTime(costPerMinuteMilli = 5_000)
        soft += WeightedPreference.DailyLoad(
            maxSectionsPerDay = input.constraints.maxSectionsPerDay,
            costPerExtraSectionMilli = 30_000
        )
        soft += WeightedPreference.UnknownCapacityRisk(costPerClassMilli = 50_000)
        soft += WeightedPreference.UnknownWeeksRisk(costPerClassMilli = 80_000)
        if (input.constraints.preferDegreeRequirements) {
            val gapOfferingIds = requirementMatches.filter { it.helpsGraduationRequirement }.map { it.offeringId }.toSet()
            if (gapOfferingIds.isNotEmpty()) {
                val nonPriority = candidates
                    .filter { it.offeringId !in gapOfferingIds && it.offeringId !in pinnedClassByOffering.keys }
                    .map { it.id }
                    .toSet()
                if (nonPriority.isNotEmpty()) {
                    soft += WeightedPreference.CandidatePenalty(nonPriority, costPerOccurrenceMilli = 200_000)
                }
            }
        }

        return SelectionProblem(
            candidates = candidates,
            hard = hard,
            soft = soft,
            travel = input.travel,
            creditRange = input.constraints.creditMinimum..input.constraints.creditMaximum,
            scope = input.scope,
            timeGrid = input.timeGrid,
            fixedOccupancy = input.fixedOccupancy,
            fixedEvents = input.fixedEvents
        )
    }

    /** 培养方案缺口匹配：课程代码优先，名称必须精确一致；跨专业/方案外课程不会被猜测归组。 */
    fun matchRequirements(
        offerings: List<cn.edu.haut.campus.core.selection.CourseOffering>,
        auditReport: AuditReport?
    ): List<OfferingRequirementMatch> {
        if (auditReport == null) return emptyList()
        return offerings.map { offering ->
            val matches = LinkedHashMap<String, RequirementGapMatch>()
            for (gap in auditReport.gaps) {
                for (pending in gap.pendingCourses) {
                    val codeMatch = normalizeCode(offering.courseCode) != null &&
                        normalizeCode(offering.courseCode) == normalizeCode(pending.code)
                    val nameMatch = normalizeName(offering.name) == normalizeName(pending.name)
                    if (!codeMatch && !nameMatch) continue
                    val key = gap.groupId + "\u001f" + pending.name + "\u001f" + codeMatch
                    matches[key] = RequirementGapMatch(
                        groupId = gap.groupId,
                        groupTitle = gap.title,
                        kind = gap.kind,
                        missingCredits = gap.missingCredits,
                        pendingCourseName = pending.name,
                        matchedByCode = codeMatch
                    )
                }
            }
            OfferingRequirementMatch(
                offeringId = offering.id,
                courseName = offering.name,
                gaps = matches.values.toList()
            )
        }.filter { it.gaps.isNotEmpty() }
    }

    /** 草稿逐条冲突分析，用已有固定占用与其他草稿条目解释具体撞课来源。 */
    fun analyzeDraftConflicts(input: CourseSandboxInput): List<ConflictReport> {
        val resolved = resolvedDraftClasses(input)
        if (resolved.isEmpty()) return emptyList()
        val fixed = input.fixedOccupancy.flatMap { occupancy ->
            occupancy.slots.map { slot ->
                OccupiedSlot(
                    source = OccupiedSource.TIMETABLE,
                    termId = input.termId,
                    courseName = occupancy.label,
                    slot = slot.time,
                    teachingClassId = null
                )
            }
        }
        return resolved.map { current ->
            val otherDraft = resolved.filter { it.entry.offeringId != current.entry.offeringId }.flatMap { other ->
                slotsFor(other.entry, other.teachingClass).map { slot ->
                    OccupiedSlot(
                        source = OccupiedSource.DRAFT,
                        termId = input.termId,
                        courseName = other.entry.courseName,
                        slot = slot,
                        teachingClassId = other.entry.teachingClassId
                    )
                }
            }
            SelectionConflictAnalyzer.analyze(
                candidate = SelectionCandidate(
                    offeringId = current.entry.offeringId,
                    courseName = current.entry.courseName,
                    teachingClassId = current.entry.teachingClassId,
                    termId = input.termId,
                    slots = slotsFor(current.entry, current.teachingClass)
                ),
                occupied = fixed + otherDraft
            )
        }
    }

    /** 目录中已不存在或缺少明确时间的草稿条目；这些条目不会被静默当成可排班。 */
    fun unresolvedDraftEntries(input: CourseSandboxInput): List<DraftEntry> {
        val offeringById = input.offerings.associateBy { it.id }
        return input.draft.entries.filter { entry ->
            val teachingClass = offeringById[entry.offeringId]?.classById(entry.teachingClassId)
            teachingClass == null || slotsFor(entry, teachingClass).isEmpty()
        }
    }

    internal data class ResolvedDraftClass(val entry: DraftEntry, val teachingClass: TeachingClass)

    internal fun resolvedDraftClasses(input: CourseSandboxInput): List<ResolvedDraftClass> {
        val offeringById = input.offerings.associateBy { it.id }
        return input.draft.entries.mapNotNull { entry ->
            val teachingClass = offeringById[entry.offeringId]?.classById(entry.teachingClassId) ?: return@mapNotNull null
            if (slotsFor(entry, teachingClass).isEmpty()) return@mapNotNull null
            ResolvedDraftClass(entry, teachingClass)
        }
    }

    private fun slotsFor(entry: DraftEntry, teachingClass: TeachingClass): List<ClassSlot> =
        entry.slots.ifEmpty { teachingClass.slots }

    private fun TeachingClass.toSolverOption(
        courseName: String,
        credits: BigDecimal,
        locationResolver: SandboxLocationResolver,
        slotsOverride: List<ClassSlot>? = null
    ): TeachingClassOption = TeachingClassOption(
        id = id,
        offeringId = offeringId,
        courseName = courseName,
        credits = credits,
        slots = (slotsOverride ?: slots).map { slot -> SolverClassSlot(slot, locationResolver.resolve(slot.location)) },
        capacity = capacity,
        provenance = null
    )

    internal fun requirementCoverages(
        solution: ScheduleSolution,
        matches: List<OfferingRequirementMatch>,
        auditReport: AuditReport?
    ): List<SelectionRequirementCoverage> {
        if (auditReport == null) return emptyList()
        val matchByOffering = matches.associateBy { it.offeringId }
        val remainingByGroup = auditReport.gaps.associate { it.groupId to it.missingCredits }.toMutableMap()
        val result = ArrayList<SelectionRequirementCoverage>()
        for (selected in solution.selections) {
            val option = selected.option
            val match = matchByOffering[option.offeringId] ?: continue
            // 一门课只计入一个最直接缺口，避免同一学分在多个要求组重复估算；
            // 其他候选组仍保留在 selections.requirementGaps 作为人工核对线索。
            val gap = match.gaps.sortedWith(
                compareByDescending<RequirementGapMatch> { it.matchedByCode }
                    .thenByDescending { it.missingCredits }
                    .thenBy { it.groupId }
                    .thenBy { it.pendingCourseName }
            ).firstOrNull() ?: continue
            val remaining = remainingByGroup[gap.groupId] ?: BigDecimal.ZERO
            if (remaining.signum() <= 0) continue
            val estimated = minOf(option.credits, remaining)
            result += SelectionRequirementCoverage(
                offeringId = option.offeringId,
                teachingClassId = option.id,
                courseName = option.courseName,
                groupId = gap.groupId,
                groupTitle = gap.groupTitle,
                kind = gap.kind,
                estimatedCredits = estimated,
                matchedByCode = gap.matchedByCode
            )
            remainingByGroup[gap.groupId] = remaining.subtract(estimated).max(BigDecimal.ZERO)
        }
        return result
    }

    internal fun metricsFor(
        solution: ScheduleSolution,
        input: CourseSandboxInput,
        coverages: List<SelectionRequirementCoverage>
    ): ScenarioMetrics {
        data class Occurrence(
            val week: Int,
            val weekday: Int,
            val startMinute: Long,
            val endMinute: Long,
            val startSection: Int,
            val endSection: Int,
            val slot: SolverClassSlot
        )
        fun minuteOf(time: LocalTime): Long = Duration.between(LocalTime.MIDNIGHT, time).toMinutes()
        val occurrences = ArrayList<Occurrence>()
        var early8Count = 0
        for (selected in solution.selections) {
            for (slot in selected.option.slots) {
                val weeks = if (slot.weeks.isKnown) slot.weeks.weeks else (1..input.timeGrid.weekCount).toSet()
                for (week in weeks) {
                    val start = minuteOf(input.timeGrid.period(slot.startSection).start)
                    val end = minuteOf(input.timeGrid.period(slot.endSection).end)
                    occurrences += Occurrence(week, slot.weekday, start, end, slot.startSection, slot.endSection, slot)
                    if (slot.startSection == 1) early8Count++
                }
            }
        }
        var gapMinutes = 0L
        var travelMinutes = 0L
        var unknownTravelPairs = 0
        var maxDailySections = 0
        var overloadedDays = 0
        val byDay = occurrences.groupBy { it.week to it.weekday }
        for ((_, dayOccurrences) in byDay) {
            val sorted = dayOccurrences.sortedWith(compareBy<Occurrence> { it.startMinute }.thenBy { it.endMinute })
            val usedSections = BooleanArray(input.timeGrid.sectionsPerDay + 1)
            sorted.forEach { occurrence ->
                for (section in occurrence.startSection..occurrence.endSection) usedSections[section] = true
            }
            val daySectionCount = usedSections.count { it }
            maxDailySections = maxOf(maxDailySections, daySectionCount)
            if (daySectionCount > input.constraints.maxSectionsPerDay) overloadedDays++
            for (index in 1 until sorted.size) {
                val previous = sorted[index - 1]
                val current = sorted[index]
                if (current.startMinute < previous.endMinute) continue
                gapMinutes += current.startMinute - previous.endMinute
                val from = previous.slot.location
                val to = current.slot.location
                if (from == null || to == null) {
                    unknownTravelPairs++
                } else {
                    when (val estimate = input.travel.estimate(from, to)) {
                        is TravelTimeEstimate.Reachable -> travelMinutes += estimate.minutes.toLong()
                        TravelTimeEstimate.NotWithinBreak -> unknownTravelPairs++
                        TravelTimeEstimate.Unknown -> unknownTravelPairs++
                    }
                }
            }
        }
        return ScenarioMetrics(
            totalCredits = solution.creditTotal,
            early8Count = early8Count,
            gapMinutes = gapMinutes,
            travelMinutes = travelMinutes,
            unknownTravelPairs = unknownTravelPairs,
            maxDailySections = maxDailySections,
            overloadedDayCount = overloadedDays,
            unknownCapacityClassCount = solution.selections.count { it.option.capacity == ClassCapacity.Unknown },
            unknownWeeksClassCount = solution.selections.count { selected -> selected.option.slots.any { !it.weeks.isKnown } },
            coveredRequirementCount = coverages.map { it.groupId }.distinct().size,
            estimatedCoveredCredits = coverages.fold(BigDecimal.ZERO) { acc, coverage -> acc.add(coverage.estimatedCredits) }
        )
    }

    /** 把求解结果固化为可保存方案；ID 取方案签名与 scope 的确定摘要，重复保存天然幂等。 */
    fun scenarioFromPlan(
        input: CourseSandboxInput,
        plan: GeneratedCoursePlan,
        name: String,
        now: Instant
    ): CourseSandboxScenario {
        val matchByOffering = matchRequirements(input.offerings, input.auditReport).associateBy { it.offeringId }
        val selections = plan.solution.selections.map { selected ->
            val option = selected.option
            CourseSandboxScenarioSelection(
                offeringId = option.offeringId,
                teachingClassId = option.id,
                courseName = option.courseName,
                credits = option.credits,
                slots = option.slots.map { it.time },
                capacity = option.capacity,
                requirementGaps = matchByOffering[option.offeringId]?.gaps.orEmpty()
            )
        }
        val stable = listOf(
            input.scope.schoolId.value,
            input.scope.accountId.value,
            input.scope.profileId.value,
            input.termId,
            plan.solution.signature
        ).joinToString("\u001f")
        return CourseSandboxScenario(
            id = "scs-" + Digests.sha256Hex(stable).take(24),
            name = name,
            scope = input.scope,
            termId = input.termId,
            createdAt = now,
            updatedAt = now,
            status = CourseSandboxScenarioStatus.FEASIBLE,
            selections = selections,
            metrics = plan.metrics,
            requirementCoverages = plan.requirementCoverages,
            warnings = plan.solution.uncertainties.map { it.message },
            completion = plan.completion,
            solutionSignature = plan.solution.signature,
            constraints = input.constraints,
            sourceDraftRevision = input.draft.revision
        )
    }


    private fun normalizeCode(value: String?): String? =
        value?.trim()?.takeIf { it.isNotEmpty() }?.lowercase(Locale.ROOT)

    private fun normalizeName(value: String): String =
        value.trim().lowercase(Locale.ROOT)
}
