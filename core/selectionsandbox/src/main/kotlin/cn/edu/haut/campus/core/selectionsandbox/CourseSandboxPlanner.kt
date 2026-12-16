package cn.edu.haut.campus.core.selectionsandbox

import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.plan.AuditReport
import cn.edu.haut.campus.core.plan.DegreeAuditor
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
import cn.edu.haut.campus.core.solver.TimelineOccupancyProjector
import cn.edu.haut.campus.core.solver.TimetableSolver
import cn.edu.haut.campus.core.solver.TravelTimeEstimate
import cn.edu.haut.campus.core.solver.UnknownTravelPolicy
import cn.edu.haut.campus.core.solver.WeightedPreference
import java.math.BigDecimal
import java.time.Duration
import java.time.Instant
import java.time.LocalTime

/** 选课沙盘领域桥：选课草稿 → 求解器；培养方案缺口 → 候选优先级与覆盖解释。 */
object CourseSandboxPlanner {

    fun evaluate(
        input: CourseSandboxInput,
        solver: TimetableSolver = BranchAndBoundTimetableSolver.create(),
        budget: Duration = Duration.ofSeconds(2)
    ): CourseSandboxEvaluation {
        val matches = matchRequirements(input.offerings, input.auditReport)
        val problem = buildProblem(input, matches)
        // 空方案（一门都不选，成本恒为 0）在学分下限为 0 且无必选约束时永远可行且排名最前。
        // 若按用户请求的 k 求解，空方案会占用 top-k 名额，过滤后用户少看到一个非空方案；
        // 空方案在解空间中至多存在一个（签名去重），因此统一多取一名再过滤恰好补齐。
        val result = solver.solve(problem, maxSolutions = input.constraints.maxSolutions + 1, budget = budget)
        val draftReports = analyzeDraftConflicts(input)
        val unresolved = unresolvedDraftEntries(input)
        val dropped = droppedDraftEntries(input)
        val unknownCreditOfferingIds = input.offerings.filter { it.credits == null }.map { it.id }.toSet()
        val fixedProjected = input.fixedOccupancy + TimelineOccupancyProjector.project(input.fixedEvents, input.timeGrid)
        val plans = when (result) {
            is SolveResult.Solutions -> result.ranked
                .filter { it.selections.isNotEmpty() }
                .take(input.constraints.maxSolutions)
                .map { rawSolution ->
                    val solution = withCreditUncertainty(restoreOriginalClassIds(rawSolution), unknownCreditOfferingIds)
                    val coverages = requirementCoverages(solution, matches, input.auditReport)
                    GeneratedCoursePlan(
                        solution = solution,
                        completion = result.completion,
                        metrics = metricsFor(solution, input, coverages, fixedProjected, unknownCreditOfferingIds),
                        requirementCoverages = coverages
                    )
                }
            is SolveResult.Infeasible -> emptyList()
        }
        val emptyOutcome = when {
            result !is SolveResult.Solutions -> null
            plans.isNotEmpty() -> null
            // 空方案至多一个；generatedPlans 为空说明 ranked 至多含一个空方案、远未占满 top-k，
            // 成本剪枝与截断从未触发。此时若搜索完备，解空间已被完整枚举——空方案是唯一可行解。
            result.completion == cn.edu.haut.campus.core.solver.SolveCompletion.PROVEN_COST_TOP_K &&
                result.ranked.any { it.selections.isEmpty() } -> SandboxEmptyOutcome.PROVEN_NO_NONEMPTY_PLAN
            else -> SandboxEmptyOutcome.UNKNOWN_WITHIN_BUDGET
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
                draftConflictSummaries = draftReports.flatMap { report -> report.details.map { it.message } }.distinct(),
                explanationStatus = infeasible.explanationStatus
            )
        }
        return CourseSandboxEvaluation(
            solveResult = result,
            requirementMatches = matches,
            generatedPlans = plans,
            draftConflictReports = draftReports,
            unresolvedDraftEntries = unresolved,
            infeasibleExplanation = explanation,
            emptyOutcome = emptyOutcome,
            droppedDraftEntries = dropped
        )
    }

    /**
     * 求解器要求候选 ID 全局唯一，但教学班 ID 只保证同一 offering 内唯一。
     * 桥接层统一合成长度前缀复合键（"<offeringId 长度>:<offeringId>/<classId>"）：
     * 长度前缀保证即使 ID 含分隔符也不会跨课程碰撞；求解完成后全部还原为原始教学班 ID，
     * 复合键永不泄漏到界面、导出草稿或持久化方案（solutionSignature 除外——它只是
     * 求解内部身份的确定摘要，语义不透明）。
     */
    private fun solverClassKey(offeringId: String, classId: String): String =
        offeringId.length.toString() + ":" + offeringId + "/" + classId

    private fun originalClassId(option: cn.edu.haut.campus.core.solver.TeachingClassOption): String {
        val prefix = option.offeringId.length.toString() + ":" + option.offeringId + "/"
        return if (option.id.startsWith(prefix)) option.id.removePrefix(prefix) else option.id
    }

    private fun stripSolverClassKey(key: String): String {
        val colon = key.indexOf(':')
        if (colon <= 0) return key
        val length = key.substring(0, colon).toIntOrNull() ?: return key
        val start = colon + 1
        if (start + length >= key.length) return key
        if (key.getOrNull(start + length) != '/') return key
        val classId = key.substring(start + length + 1)
        return classId.ifEmpty { key }
    }

    private fun restoreOriginalClassIds(solution: ScheduleSolution): ScheduleSolution = solution.copy(
        selections = solution.selections.map { selected ->
            val option = selected.option
            val key = option.id
            val classId = stripSolverClassKey(key)
            if (classId == key) return@map selected
            val offeringId = key.substring(key.indexOf(':') + 1, key.length - classId.length - 1)
            selected.copy(option = option.copy(id = classId, offeringId = offeringId))
        },
        uncertainties = solution.uncertainties.map { uncertainty ->
            uncertainty.copy(candidateIds = uncertainty.candidateIds.map(::stripSolverClassKey))
        }
    )

    /** 学分未知的课程按 0 参与求解约束（求解器需要确定数值），但必须显式声明，不得静默。 */
    private fun withCreditUncertainty(solution: ScheduleSolution, unknownCreditOfferingIds: Set<String>): ScheduleSolution {
        if (unknownCreditOfferingIds.isEmpty()) return solution
        val affected = solution.selections
            .filter { it.option.offeringId in unknownCreditOfferingIds }
            .map { it.option.id }
        if (affected.isEmpty()) return solution
        if (solution.uncertainties.any { it.kind == cn.edu.haut.campus.core.solver.UncertaintyKind.CREDITS }) return solution
        return solution.copy(
            uncertainties = solution.uncertainties + cn.edu.haut.campus.core.solver.SolverUncertainty(
                kind = cn.edu.haut.campus.core.solver.UncertaintyKind.CREDITS,
                message = "学分未知，按 0 计入学分约束；实际总学分与学分下限判定以学校认定为准",
                candidateIds = affected
            )
        )
    }

    /**
     * 编译求解问题。草稿中已指定（ENROLL）的教学班是该 offering 的唯一候选，并作为必选约束验证可行性；
     * DROP 条目按用户退课意图既不固定也不作为候选参与求解。
     * 候选 ID 一律使用 [solverClassKey] 复合键，跨课程重复的教学班 ID 不会撞键。
     */
    fun buildProblem(
        input: CourseSandboxInput,
        requirementMatches: List<OfferingRequirementMatch> = matchRequirements(input.offerings, input.auditReport)
    ): SelectionProblem {
        val offeringById = input.offerings.associateBy { it.id }
        val resolvedByOffering = resolvedDraftClasses(input).associateBy { it.entry.offeringId }
        val droppedOfferingIds = input.draft.entries.filter { it.action == cn.edu.haut.campus.core.selection.SelectionAction.DROP }
            .map { it.offeringId }
            .toSet()
        val candidates = ArrayList<TeachingClassOption>()
        for (offering in input.offerings) {
            if (offering.id in droppedOfferingIds) continue
            val pinned = resolvedByOffering[offering.id]
            val classes = pinned?.let { listOf(it.teachingClass) } ?: offering.classes
            for (teachingClass in classes) {
                val effectiveSlots = pinned?.slots ?: teachingClass.slots
                if (effectiveSlots.isEmpty()) continue
                // 学分未知（null）按 0 传入求解器——求解数学需要确定数值；
                // 该静默降级在 evaluate 中以 CREDITS uncertainty 显式声明并计入指标。
                candidates += teachingClass.toSolverOption(offering.name, offering.credits ?: BigDecimal.ZERO, input.locationResolver, effectiveSlots)
            }
        }

        // 同课程的可替补班次共用一个求解变量。复合班次键始终保留真实开课编号，供保存和导出还原。
        val aliases = buildMap<String, String> {
            input.replacementGroups.forEach { (original, members) ->
                if (members.size > 1) members.forEach { put(it, original) }
            }
        }
        fun variable(id: String) = aliases[id] ?: id
        val inherited = aliases.values.toSet()
        val hard = ArrayList<HardConstraint>()
        val requiredOfferingIds = (resolvedByOffering.keys + input.constraints.requiredOfferingIds + inherited).toSortedSet()
        requiredOfferingIds.forEach { offeringId ->
            hard += HardConstraint.RequireOffering(offeringId, offeringById[offeringId]?.name)
        }
        if (input.constraints.excludeFullClasses || !input.constraints.allowUnknownCapacity) {
            hard += HardConstraint.CapacityPolicy(
                excludeFull = input.constraints.excludeFullClasses,
                allowUnknown = input.constraints.allowUnknownCapacity
            )
        }
        if (input.constraints.excludeFirstSection || input.constraints.keepFridayAfternoonFree) {
            val weeks = TeachingWeeks.of(1..input.timeGrid.weekCount)
            val excluded = buildList {
                if (input.constraints.excludeFirstSection) {
                    for (day in 1..7) add(SolverClassSlot(ClassSlot(day, 1, 1, weeks)))
                }
                if (input.constraints.keepFridayAfternoonFree) {
                    for (section in 1..input.timeGrid.sectionsPerDay) {
                        val period = input.timeGrid.period(section)
                        if (period.start < LocalTime.of(18, 0) && period.end > LocalTime.NOON) {
                            add(SolverClassSlot(ClassSlot(5, section, section, weeks)))
                        }
                    }
                }
            }
            if (excluded.isNotEmpty()) hard += HardConstraint.TimeExclusion(slots = excluded.distinct())
        }
        // 只读目录可能为同一门课程的不同班次分配独立编号，不能重复计分。
        val sameCourse = input.offerings.groupBy { DegreeAuditor.normalizedCourseCode(it.courseCode) }
            .filterKeys { it != null }.values.filter { it.size > 1 }
            .map { group -> group.map { it.id }.toSet() }
        val exclusions = (input.constraints.mutuallyExclusiveOfferingGroups + sameCourse)
            .map { group -> group.map(::variable).toSet() }.filter { it.size > 1 }
        exclusions.distinct().forEach { group ->
            // 默认 ref 全部同名，多组会触发硬约束 ID 唯一校验崩溃；按组内容派生确定唯一 ref。
            // 简单分隔符拼接非单射（{a+b,c} 与 {a,b+c} 碰撞），逐元素长度前缀编码保证单射；
            // 完全相同的重复组语义等价，distinct 去重后共享同一约束。
            val sortedIds = group.sorted()
            val groupKey = sortedIds.joinToString("+")
            val injectiveKey = sortedIds.joinToString("") { it.length.toString() + ":" + it }
            hard += HardConstraint.MutualExclusion(
                offeringIds = group,
                ref = cn.edu.haut.campus.core.solver.ConstraintRef(
                    id = "mutual-exclusion:" + injectiveKey,
                    kind = cn.edu.haut.campus.core.solver.ConstraintKind.MUTUAL_EXCLUSION,
                    label = "课程互斥（" + groupKey + "）"
                )
            )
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
        if (input.constraints.preferLunchBreak) {
            val midday = candidates.filter { option ->
                option.slots.any { slot ->
                    input.timeGrid.period(slot.startSection).start < LocalTime.of(13, 30) &&
                        input.timeGrid.period(slot.endSection).end > LocalTime.of(11, 45)
                }
            }.map { it.id }.toSet()
            if (midday.isNotEmpty()) soft += WeightedPreference.CandidatePenalty(
                midday, 80_000, id = "lunch", label = "午餐时段被占用"
            )
        }
        val changed = candidates.filter { option ->
            val original = variable(option.offeringId)
            input.preferredClassIds[original]?.let { original != option.offeringId || it != originalClassId(option) } == true
        }.map { it.id }.toSet()
        if (changed.isNotEmpty()) soft += WeightedPreference.CandidatePenalty(
            changed, 10_000_000, id = "replacement", label = "更换已选教学班"
        )
        if (input.constraints.preferDegreeRequirements) {
            val gapOfferingIds = requirementMatches.filter { it.helpsGraduationRequirement }.map { it.offeringId }.toSet()
            if (gapOfferingIds.isNotEmpty()) {
                val nonPriority = candidates
                    .filter { it.offeringId !in gapOfferingIds && it.offeringId !in resolvedByOffering }
                    .map { it.id }
                    .toSet()
                if (nonPriority.isNotEmpty()) {
                    soft += WeightedPreference.CandidatePenalty(nonPriority, costPerOccurrenceMilli = 200_000)
                }
            }
        }

        return SelectionProblem(
            candidates = candidates.map { option ->
                aliases[option.offeringId]?.let { option.copy(offeringId = it) } ?: option
            },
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

    /**
     * 培养方案缺口匹配：复用 [DegreeAuditor.matchesCourseRef]
     * 的唯一权威身份规则——两侧都有显式课程代码时同名不同码是硬冲突，不得按名称命中；
     * 跨专业/方案外课程不会被猜测归组。
     */
    fun matchRequirements(
        offerings: List<cn.edu.haut.campus.core.selection.CourseOffering>,
        auditReport: AuditReport?
    ): List<OfferingRequirementMatch> {
        if (auditReport == null) return emptyList()
        return offerings.map { offering ->
            val courseCode = DegreeAuditor.normalizedCourseCode(offering.courseCode)
            val matches = LinkedHashMap<String, RequirementGapMatch>()
            for (gap in auditReport.gaps) {
                for (pending in gap.pendingCourses) {
                    if (!DegreeAuditor.matchesCourseRef(pending, offering.courseCode.orEmpty(), offering.name)) continue
                    val codeMatch = courseCode != null && courseCode == DegreeAuditor.normalizedCourseCode(pending.code)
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

    /** 草稿逐条冲突分析，用已有固定占用（含 fixedEvents 投影）与其他草稿条目解释具体撞课来源。 */
    fun analyzeDraftConflicts(input: CourseSandboxInput): List<ConflictReport> {
        val resolved = resolvedDraftClasses(input)
        if (resolved.isEmpty()) return emptyList()
        val fixed = timetableOccupiedSlots(input)
        return resolved.map { current ->
            val otherDraft = resolved.filter { it.entry.offeringId != current.entry.offeringId }.flatMap { other ->
                other.slots.map { slot ->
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
                    slots = current.slots
                ),
                occupied = fixed + otherDraft
            )
        }
    }

    /** 在用户选中方案之前，显示各候选与同学期已有课表的时间冲突。 */
    fun analyzeCandidateTimetableConflicts(input: CourseSandboxInput): List<ConflictReport> {
        val fixed = timetableOccupiedSlots(input)
        if (fixed.isEmpty()) return emptyList()
        val resolvedByOffering = resolvedDraftClasses(input).associateBy { it.entry.offeringId }
        return input.offerings.flatMap { offering ->
            val pinned = resolvedByOffering[offering.id]
            offering.classes.mapNotNull { teachingClass ->
                val slots = pinned?.takeIf { it.teachingClass.id == teachingClass.id }?.slots ?: teachingClass.slots
                SelectionConflictAnalyzer.analyze(
                    candidate = SelectionCandidate(offering.id, offering.name, teachingClass.id, input.termId, slots),
                    occupied = fixed
                ).takeIf { it.hasConflict }
            }
        }
    }

    private fun timetableOccupiedSlots(input: CourseSandboxInput): List<OccupiedSlot> =
        (input.fixedOccupancy + TimelineOccupancyProjector.project(input.fixedEvents, input.timeGrid)).flatMap { occupancy ->
            occupancy.slots.map { slot ->
                OccupiedSlot(OccupiedSource.TIMETABLE, input.termId, occupancy.label, slot.time)
            }
        }

    /** 目录中已不存在或缺少明确时间的 ENROLL 草稿条目；这些条目不会被静默当成可排班。DROP 条目按退课意图不参与求解，无需判定。 */
    fun unresolvedDraftEntries(input: CourseSandboxInput): List<DraftEntry> {
        val offeringById = input.offerings.associateBy { it.id }
        return input.draft.entries.filter { entry ->
            if (entry.action == cn.edu.haut.campus.core.selection.SelectionAction.DROP) return@filter false
            val teachingClass = offeringById[entry.offeringId]?.classById(entry.teachingClassId)
            teachingClass == null || slotsFor(entry, teachingClass).isEmpty()
        }
    }

    /** 草稿中显式退课（DROP）的条目；求解与冲突分析按用户意图把它们排除在外。 */
    fun droppedDraftEntries(input: CourseSandboxInput): List<DraftEntry> =
        input.draft.entries.filter { it.action == cn.edu.haut.campus.core.selection.SelectionAction.DROP }

    private data class ResolvedDraftClass(val entry: DraftEntry, val teachingClass: TeachingClass, val slots: List<ClassSlot>)

    private fun resolvedDraftClasses(input: CourseSandboxInput): List<ResolvedDraftClass> {
        val offeringById = input.offerings.associateBy { it.id }
        return input.draft.entries.mapNotNull { entry ->
            if (entry.action == cn.edu.haut.campus.core.selection.SelectionAction.DROP) return@mapNotNull null
            val teachingClass = offeringById[entry.offeringId]?.classById(entry.teachingClassId) ?: return@mapNotNull null
            val slots = slotsFor(entry, teachingClass)
            if (slots.isEmpty()) return@mapNotNull null
            ResolvedDraftClass(entry, teachingClass, slots)
        }
    }

    private fun slotsFor(entry: DraftEntry, teachingClass: TeachingClass): List<ClassSlot> =
        if (entry.slotsAreSnapshot) teachingClass.slots else entry.slots.ifEmpty { teachingClass.slots }

    private fun TeachingClass.toSolverOption(
        courseName: String,
        credits: BigDecimal,
        locationResolver: SandboxLocationResolver,
        effectiveSlots: List<ClassSlot>
    ): TeachingClassOption = TeachingClassOption(
        id = solverClassKey(offeringId, id),
        offeringId = offeringId,
        courseName = courseName,
        credits = credits,
        slots = effectiveSlots.map { slot -> SolverClassSlot(slot, locationResolver.resolve(slot.location)) },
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
        coverages: List<SelectionRequirementCoverage>,
        fixedProjected: List<cn.edu.haut.campus.core.solver.FixedOccupancy> =
            input.fixedOccupancy + TimelineOccupancyProjector.project(input.fixedEvents, input.timeGrid),
        unknownCreditOfferingIds: Set<String> = input.offerings.filter { it.credits == null }.map { it.id }.toSet()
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
        fun expand(slot: SolverClassSlot) {
            val weeks = if (slot.weeks.isKnown) slot.weeks.weeks else (1..input.timeGrid.weekCount).toSet()
            for (week in weeks) {
                val start = minuteOf(input.timeGrid.period(slot.startSection).start)
                val end = minuteOf(input.timeGrid.period(slot.endSection).end)
                occurrences += Occurrence(week, slot.weekday, start, end, slot.startSection, slot.endSection, slot)
                if (slot.startSection == 1) early8Count++
            }
        }
        for (selected in solution.selections) {
            for (slot in selected.option.slots) expand(slot)
        }
        // 既有固定占用同样占据真实教学周：不计入方案学分，但必须计入早八/空档/通勤/每日负担，
        // 否则指标会把「加上既有课后的一周」粉饰成只有方案 selections 的轻负一周。
        for (fixed in fixedProjected) {
            for (slot in fixed.slots) expand(slot)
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
            // 区间并集活跃端点：嵌套/重叠占用（如固定占用 08:00-10:45 嵌套课程 08:55-09:40）下，
            // 空档与通勤必须从并集最晚结束起算，而不是机械取相邻上一条——后者会把仍被长占用
            // 覆盖的时间误算成空档。与 solver SolutionCostEvaluator.adjacentPairs 语义一致。
            var activeEnd: Long? = null
            var activeSlot: SolverClassSlot? = null
            for (current in sorted) {
                val end = activeEnd
                if (end != null && current.startMinute >= end) {
                    gapMinutes += current.startMinute - end
                    val from = activeSlot?.location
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
                if (end == null || current.endMinute > end) {
                    activeEnd = current.endMinute
                    activeSlot = current.slot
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
            estimatedCoveredCredits = coverages.fold(BigDecimal.ZERO) { acc, coverage -> acc.add(coverage.estimatedCredits) },
            unknownCreditsClassCount = solution.selections.count { it.option.offeringId in unknownCreditOfferingIds }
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
        val snapshot = CourseSandboxScenario(
            id = "pending",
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
            // 原方案带来的要求由新方案的实际选课承接，不把它固化成用户锁定的开课编号。
            constraints = input.constraints.copy(
                requiredOfferingIds = input.constraints.requiredOfferingIds - input.replacementGroups.keys
            ),
            sourceDraftRevision = input.draft.revision
        )
        // 求解签名只标识课程和班次。同班改时间、容量或认定时保留新旧两份，重按保存仍幂等。
        val identity = snapshot.copy(name = "方案", createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH)
        val digest = Digests.sha256Hex(CourseSandboxScenarioCodec.toCanonicalText(identity))
        return snapshot.copy(id = "scs-" + digest.take(24))
    }
}
