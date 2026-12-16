package cn.edu.haut.campus.feature.selectionsandbox

import androidx.lifecycle.ViewModel
import cn.edu.haut.campus.core.selection.SelectionDraft
import cn.edu.haut.campus.core.selection.SelectionDraftStore
import cn.edu.haut.campus.core.selectionsandbox.CourseSandboxEvaluation
import cn.edu.haut.campus.core.selectionsandbox.CourseSandboxInput
import cn.edu.haut.campus.core.selectionsandbox.CourseSandboxPlanner
import cn.edu.haut.campus.core.selectionsandbox.CourseSandboxScenario
import cn.edu.haut.campus.core.selectionsandbox.CourseSandboxScenarioStore
import cn.edu.haut.campus.core.selectionsandbox.GeneratedCoursePlan
import cn.edu.haut.campus.core.selectionsandbox.replan
import cn.edu.haut.campus.core.selectionsandbox.toManualCsv
import cn.edu.haut.campus.core.selectionsandbox.SandboxConstraints
import cn.edu.haut.campus.core.solver.BranchAndBoundTimetableSolver
import cn.edu.haut.campus.core.solver.SolveResult
import cn.edu.haut.campus.core.solver.TimetableSolver
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxStatus
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxUiAction
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxUiEffect
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxUiState
import cn.edu.haut.campus.feature.selectionsandbox.state.GeneratedPlanUi
import cn.edu.haut.campus.feature.selectionsandbox.state.SandboxConstraintUi
import cn.edu.haut.campus.feature.selectionsandbox.state.SavedScenarioUi
import java.math.BigDecimal
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 上下文提供方可用该异常显式表达登录、离线、权限或不支持等骨架状态。 */
class CourseSandboxContextException(
    val status: CourseSandboxStatus,
    message: String,
    val termId: String? = null,
    val draftEntryCount: Int = 0
) : IllegalStateException(message)

internal fun legacyDraftExporter(store: SelectionDraftStore): suspend (CourseSandboxScenario) -> SelectionDraft =
    { scenario ->
        val current = store.load(scenario.exportDraft().scope)
        val draft = scenario.exportDraft(Math.addExact(current.revision, 1L))
        store.save(draft)
        draft
    }

/** 选课沙盘状态边界：求解在 Default 调度器执行；方案保存与草稿导出绝不触发教务提交。 */
class CourseSandboxViewModel internal constructor(
    private val contextProvider: suspend () -> CourseSandboxPageData,
    private val scenarioStore: CourseSandboxScenarioStore,
    private val exportDraft: suspend (CourseSandboxScenario) -> SelectionDraft,
    private val solver: TimetableSolver = BranchAndBoundTimetableSolver.create(),
    private val nowProvider: () -> Instant = Instant::now,
    private val saveCandidates: (suspend (String, String) -> Unit)? = null
) : ViewModel() {
    constructor(
        contextProvider: suspend () -> CourseSandboxInput,
        scenarioStore: CourseSandboxScenarioStore,
        draftStore: SelectionDraftStore,
        solver: TimetableSolver = BranchAndBoundTimetableSolver.create(),
        nowProvider: () -> Instant = Instant::now
    ) : this({ CourseSandboxPageData(contextProvider()) }, scenarioStore, legacyDraftExporter(draftStore), solver, nowProvider)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val mutableState = MutableStateFlow(CourseSandboxUiState())
    val uiState = mutableState.asStateFlow()

    private val mutableEffects = MutableSharedFlow<CourseSandboxUiEffect>(extraBufferCapacity = 4)
    val effects = mutableEffects.asSharedFlow()

    private var input: CourseSandboxInput? = null
    private var lastEvaluationInput: CourseSandboxInput? = null
    private var lastGeneratedPlans: List<GeneratedCoursePlan> = emptyList()

    init {
        refresh()
    }

    fun onAction(action: CourseSandboxUiAction) {
        when (action) {
            CourseSandboxUiAction.BackClicked -> mutableEffects.tryEmit(CourseSandboxUiEffect.NavigateBack)
            CourseSandboxUiAction.RetryClicked,
            CourseSandboxUiAction.RefreshClicked -> refresh()
            CourseSandboxUiAction.SolveClicked -> solve()
            is CourseSandboxUiAction.RecalculateSaved -> solve(action.scenarioId)
            is CourseSandboxUiAction.ToggleRequired -> updateConstraints { ui ->
                val id = action.offeringId
                ui.copy(required = if (id in ui.required) ui.required - id else ui.required + id)
            }
            is CourseSandboxUiAction.ToggleFull -> updateConstraints { ui ->
                val key = action.offeringId to action.teachingClassId
                ui.copy(manualFull = if (key in ui.manualFull) ui.manualFull - key else ui.manualFull + key)
            }
            CourseSandboxUiAction.ToggleFriday -> updateConstraints { it.copy(keepFridayAfternoonFree = !it.keepFridayAfternoonFree) }
            CourseSandboxUiAction.ToggleLunch -> updateConstraints { it.copy(preferLunchBreak = !it.preferLunchBreak) }
            CourseSandboxUiAction.ToggleDraft -> updateConstraints { it.copy(useDraft = !it.useDraft) }
            is CourseSandboxUiAction.LocalCandidatesChanged -> editLocalCandidates(action.value)
            CourseSandboxUiAction.SaveLocalCandidatesClicked -> saveLocalCandidates()
            is CourseSandboxUiAction.CreditMinimumChanged -> updateConstraints { it.copy(creditMinimumInput = action.value) }
            is CourseSandboxUiAction.CreditMaximumChanged -> updateConstraints { it.copy(creditMaximumInput = action.value) }
            CourseSandboxUiAction.ToggleExcludeFullClasses -> updateConstraints { it.copy(excludeFullClasses = !it.excludeFullClasses) }
            CourseSandboxUiAction.ToggleAllowUnknownCapacity -> updateConstraints { it.copy(allowUnknownCapacity = !it.allowUnknownCapacity) }
            CourseSandboxUiAction.ToggleExcludeFirstSection -> updateConstraints { it.copy(excludeFirstSection = !it.excludeFirstSection) }
            CourseSandboxUiAction.ToggleAllowUnknownTravel -> updateConstraints { it.copy(allowUnknownTravel = !it.allowUnknownTravel) }
            CourseSandboxUiAction.TogglePreferDegreeRequirements -> updateConstraints { it.copy(preferDegreeRequirements = !it.preferDegreeRequirements) }
            is CourseSandboxUiAction.MaxSectionsPerDayChanged -> updateConstraints {
                it.copy(maxSectionsPerDay = action.value.coerceIn(1, 12))
            }
            is CourseSandboxUiAction.MaxSolutionsSelected -> updateConstraints { it.copy(maxSolutions = action.value) }
            is CourseSandboxUiAction.SaveGeneratedPlanClicked -> saveGenerated(action.index)
            is CourseSandboxUiAction.ScenarioCompareToggled -> toggleCompare(action.scenarioId)
            is CourseSandboxUiAction.ExportScenarioClicked -> exportScenario(action.scenarioId)
            is CourseSandboxUiAction.DeleteScenarioClicked -> deleteScenario(action.scenarioId)
            CourseSandboxUiAction.DismissNotice -> mutableState.update { it.copy(notice = null) }
        }
    }

    private fun refresh() {
        if (!mutableState.value.working) scope.launch { reload() }
    }

    private suspend fun reload() {
        input = null
        lastGeneratedPlans = emptyList()
        lastEvaluationInput = null
        mutableState.update {
            it.copy(status = CourseSandboxStatus.LOADING, errorMessage = null, catalogAvailable = false, canSolve = false)
        }
        try {
            val page = contextProvider()
            val loaded = page.input
            val scenarios = scenarioStore.list()
            val candidateConflicts = if (page.localCandidates == null || loaded.offerings.isEmpty()) emptyList() else {
                CourseSandboxPlanner.analyzeCandidateTimetableConflicts(loaded).flatMap { report ->
                    report.details.map { detail ->
                        "${report.candidate.courseName} / ${report.candidate.teachingClassId}：${detail.message}"
                    }
                }.distinct()
            }
            input = loaded
            mutableState.update { state ->
                state.copy(
                    status = initialStatus(loaded),
                    termLabel = loaded.termId,
                    catalog = page.describe(nowProvider()),
                    constraints = state.constraints.copy(
                        required = if (state.termLabel == loaded.termId) state.constraints.required.intersect(
                            loaded.offerings.map { it.id }.toSet()
                        ) else emptySet(),
                        manualFull = emptySet()
                    ),
                    draftEntryCount = loaded.draft.entries.size,
                    degreeGapCount = loaded.auditReport?.gaps?.size,
                    catalogAvailable = loaded.catalogAvailable,
                    canSolve = loaded.offerings.isNotEmpty(),
                    localCandidates = page.localCandidates,
                    candidateConflictMessages = candidateConflicts,
                    requirementMatchCount = CourseSandboxPlanner.matchRequirements(loaded.offerings, loaded.auditReport).size,
                    generatedPlans = emptyList(),
                    savedScenarios = scenarios.map { it.toUi(state.compareScenarioIds) },
                    draftConflictMessages = emptyList(),
                    unresolvedDraftMessages = emptyList(),
                    droppedDraftMessages = emptyList(),
                    infeasibleStatusLabel = null,
                    conflictCoreLabels = emptyList(),
                    relaxationHints = emptyList(),
                    emptyOutcomeLabel = null,
                    working = false
                )
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: CourseSandboxContextException) {
            val scenarios = if (error.termId == null) emptyList() else try {
                scenarioStore.list()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                emptyList()
            }
            mutableState.update { state ->
                CourseSandboxUiState(
                    status = error.status,
                    termLabel = error.termId.orEmpty(),
                    constraints = state.constraints,
                    errorMessage = error.message,
                    draftEntryCount = error.draftEntryCount,
                    canSolve = false,
                    catalogAvailable = false,
                    savedScenarios = scenarios.map { it.toUi(emptySet()) }
                )
            }
        } catch (error: Exception) {
            mutableState.update {
                it.copy(status = CourseSandboxStatus.ERROR_RETRYABLE, working = false, errorMessage = error.message ?: "选课沙盘加载失败")
            }
        }
    }

    private fun editLocalCandidates(value: String) {
        mutableState.update { state ->
            val editor = state.localCandidates ?: return@update state
            if (state.working) return@update state
            val updated = if (value.length <= LocalSandboxCandidates.MAX_LENGTH) {
                editor.copy(text = value, error = null)
            } else {
                editor.copy(error = "候选文本过长，请减少候选行数")
            }
            state.copy(localCandidates = updated, generatedPlans = emptyList())
        }
    }

    private fun saveLocalCandidates() {
        val save = saveCandidates ?: return
        val term = input?.termId ?: return
        val state = mutableState.value
        val editor = state.localCandidates ?: return
        if (state.working || !editor.hasChanges) return
        mutableState.update { it.copy(working = true, notice = null) }
        scope.launch {
            try {
                save(term, editor.text)
                reload()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: CourseSandboxContextException) {
                reload()
                mutableState.update { it.copy(notice = error.message) }
            } catch (error: Exception) {
                val message = (error as? LocalCandidateInputException)?.message ?: "本地候选保存失败，请重试"
                mutableState.update { it.copy(working = false, localCandidates = editor.copy(error = message)) }
            }
        }
    }

    private fun solve(previousId: String? = null) {
        val state = mutableState.value
        if (state.status == CourseSandboxStatus.LOADING || state.working || state.localCandidates?.hasChanges == true) return
        val base = input ?: run {
            mutableState.update { it.copy(notice = "沙盘数据尚未加载完成") }
            return
        }
        if (base.offerings.isEmpty()) {
            mutableState.update { it.copy(notice = "暂无可求解的候选教学班") }
            return
        }
        val constraints = if (previousId != null) base.constraints else (parseConstraints() ?: return)
        mutableState.update { it.copy(working = true, generatedPlans = emptyList(), notice = null, errorMessage = null) }
        scope.launch {
            try {
                val previous = previousId?.let { requireNotNull(scenarioStore.load(it)) { "原方案已删除，请重新选择" } }
                val solvingInput = base.copy(
                    draft = if (state.constraints.useDraft) base.draft else base.draft.copy(entries = emptyList()),
                    constraints = constraints
                ).replan(state.constraints.manualFull, previous)
                val evaluation = withContext(Dispatchers.Default) { CourseSandboxPlanner.evaluate(solvingInput, solver) }
                val scenarios = scenarioStore.list()
                if (input !== base) return@launch
                lastEvaluationInput = solvingInput
                lastGeneratedPlans = evaluation.generatedPlans
                mutableState.update { state ->
                    state.copy(
                        status = contentStatus(solvingInput, evaluation),
                        constraints = if (previous == null) state.constraints else state.constraints.restore(solvingInput.constraints),
                        generatedPlans = evaluation.generatedPlans.mapIndexed { index, plan -> plan.toUi(index) },
                        savedScenarios = scenarios.map { it.toUi(state.compareScenarioIds) },
                        draftConflictMessages = evaluation.draftConflictReports.flatMap { report -> report.details.map { it.message } }.distinct(),
                        unresolvedDraftMessages = evaluation.unresolvedDraftEntries.map { "草稿课程《" + it.courseName + "》的教学班不在当前目录或缺少明确时间" },
                        droppedDraftMessages = evaluation.droppedDraftEntries.map { "草稿课程《" + it.courseName + "》已标记退课，按你的意图未参与本次求解" },
                        infeasibleStatusLabel = evaluation.infeasibleExplanation?.explanationStatusLabel,
                        conflictCoreLabels = evaluation.infeasibleExplanation?.conflictCoreLabels.orEmpty(),
                        relaxationHints = evaluation.infeasibleExplanation?.relaxationHints.orEmpty(),
                        emptyOutcomeLabel = when (evaluation.emptyOutcome) {
                            cn.edu.haut.campus.core.selectionsandbox.SandboxEmptyOutcome.PROVEN_NO_NONEMPTY_PLAN ->
                                "已完整搜索解空间：除「一门都不选」外不存在可行方案；请放松约束或调整草稿"
                            cn.edu.haut.campus.core.selectionsandbox.SandboxEmptyOutcome.UNKNOWN_WITHIN_BUDGET ->
                                "求解预算耗尽：既不能确认存在可行方案，也不能证明无解（预算内未知）；可放松约束后重试"
                            null -> null
                        },
                        working = false,
                        notice = when (val result = evaluation.solveResult) {
                            is SolveResult.Solutions -> {
                                if (evaluation.generatedPlans.isEmpty()) {
                                    // 空结果由 emptyOutcomeLabel 卡片显式声明，notice 不重复也不粉饰。
                                    null
                                } else {
                                    val base = "已生成 " + evaluation.generatedPlans.size + " 个本地候选方案；不会自动保存或提交"
                                    if (result.completion == cn.edu.haut.campus.core.solver.SolveCompletion.BEST_FOUND_BUDGET_EXHAUSTED) {
                                        base + "；求解预算耗尽，未验证已穷尽全部更优方案"
                                    } else {
                                        base
                                    }
                                }
                            }
                            is SolveResult.Infeasible -> {
                                val explanation = evaluation.infeasibleExplanation
                                if (explanation?.minimalVerified == true) {
                                    "当前约束无解；请查看最小冲突集与可放松条件"
                                } else {
                                    "当前约束无解（" + (explanation?.explanationStatusLabel ?: "解释状态未知") + "）；未验证最小冲突集，所列信息仅供参考"
                                }
                            }
                        }
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.update {
                    it.copy(status = CourseSandboxStatus.ERROR_RETRYABLE, working = false, errorMessage = error.message ?: "求解失败")
                }
            }
        }
    }

    private fun saveGenerated(index: Int) {
        if (mutableState.value.working || mutableState.value.localCandidates?.hasChanges == true) return
        val planInput = lastEvaluationInput
        val plan = lastGeneratedPlans.getOrNull(index)
        if (planInput == null || plan == null) {
            mutableState.update { it.copy(notice = "该求解结果已过期，请重新求解后再保存") }
            return
        }
        scope.launch {
            try {
                val existing = scenarioStore.list()
                val scenario = CourseSandboxPlanner.scenarioFromPlan(
                    input = planInput,
                    plan = plan,
                    name = "候选方案 " + (existing.size + 1),
                    now = nowProvider()
                )
                if (existing.any { it.id == scenario.id }) {
                    mutableState.update { it.copy(notice = "相同课次的方案已保存，原记录未改动") }
                    return@launch
                }
                scenarioStore.save(scenario)
                val scenarios = scenarioStore.list()
                mutableState.update { state ->
                    state.copy(savedScenarios = scenarios.map { it.toUi(state.compareScenarioIds) }, notice = "已保存本地候选方案；不会触发教务提交")
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.update { it.copy(notice = "保存失败：" + (error.message ?: "未知错误")) }
            }
        }
    }

    private fun toggleCompare(id: String) {
        mutableState.update { state ->
            val next = if (id in state.compareScenarioIds) {
                state.compareScenarioIds - id
            } else {
                if (state.compareScenarioIds.size >= 3) return@update state.copy(notice = "最多同时对比 3 个方案")
                state.compareScenarioIds + id
            }
            state.copy(compareScenarioIds = next, savedScenarios = state.savedScenarios.map { it.copy(selectedForCompare = it.id in next) })
        }
    }

    private fun exportScenario(id: String) {
        scope.launch {
            try {
                val scenario = scenarioStore.load(id) ?: run {
                    mutableState.update { it.copy(notice = "方案不存在或已删除") }
                    return@launch
                }
                val exported = exportDraft(scenario)
                input = input?.let { current ->
                    if (current.draft.scope == exported.scope) current.copy(draft = exported) else current
                }
                lastEvaluationInput = null
                lastGeneratedPlans = emptyList()
                mutableState.update { state ->
                    state.copy(
                        draftEntryCount = exported.entries.size,
                        catalog = state.catalog?.copy(draft = exported.entries.map {
                            it.courseName + " · " + it.teachingClassId + " · " + it.action.label
                        }),
                        generatedPlans = emptyList(),
                        draftConflictMessages = emptyList(),
                        unresolvedDraftMessages = emptyList(),
                        droppedDraftMessages = emptyList(),
                        infeasibleStatusLabel = null,
                        conflictCoreLabels = emptyList(),
                        relaxationHints = emptyList(),
                        emptyOutcomeLabel = null,
                        working = false,
                        notice = "已导出为本地选课草稿（版本 " + exported.revision + "）。仍需用户在学校系统自行提交。"
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.update { it.copy(notice = "导出失败：" + (error.message ?: "未知错误")) }
            }
        }
    }

    private fun deleteScenario(id: String) {
        scope.launch {
            try {
                scenarioStore.delete(id)
                val scenarios = scenarioStore.list()
                mutableState.update { state ->
                    val nextCompare = state.compareScenarioIds - id
                    state.copy(
                        compareScenarioIds = nextCompare,
                        savedScenarios = scenarios.map { it.toUi(nextCompare) },
                        notice = "已删除本地候选方案"
                    )
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                mutableState.update { it.copy(notice = "删除失败：" + (error.message ?: "未知错误")) }
            }
        }
    }

    // 将实际求解条件回填，用户可以在此基础上明确放宽后再求解。满员标记和草稿开关沿用本次选择。
    private fun SandboxConstraintUi.restore(saved: SandboxConstraints) = copy(
        creditMinimumInput = saved.creditMinimum.toPlainString(),
        creditMaximumInput = saved.creditMaximum.toPlainString(),
        required = saved.requiredOfferingIds,
        mutuallyExclusiveOfferingGroups = saved.mutuallyExclusiveOfferingGroups,
        excludeFullClasses = saved.excludeFullClasses,
        allowUnknownCapacity = saved.allowUnknownCapacity,
        excludeFirstSection = saved.excludeFirstSection,
        commuteBufferMinutes = saved.commuteBufferMinutes,
        allowUnknownTravel = saved.allowUnknownTravel,
        maxSectionsPerDay = saved.maxSectionsPerDay,
        preferDegreeRequirements = saved.preferDegreeRequirements,
        maxSolutions = saved.maxSolutions,
        keepFridayAfternoonFree = saved.keepFridayAfternoonFree,
        preferLunchBreak = saved.preferLunchBreak
    )

    private fun parseConstraints(): SandboxConstraints? {
        val ui = mutableState.value.constraints
        val minimum = ui.creditMinimumInput.toBigDecimalOrNull()
        val maximum = ui.creditMaximumInput.toBigDecimalOrNull()
        if (minimum == null || maximum == null || minimum.signum() < 0 || maximum.signum() < 0 || minimum > maximum) {
            mutableState.update { it.copy(notice = "学分范围无效：请输入非负数且下限不高于上限") }
            return null
        }
        return SandboxConstraints(
            requiredOfferingIds = ui.required,
            mutuallyExclusiveOfferingGroups = ui.mutuallyExclusiveOfferingGroups,
            commuteBufferMinutes = ui.commuteBufferMinutes,
            keepFridayAfternoonFree = ui.keepFridayAfternoonFree,
            preferLunchBreak = ui.preferLunchBreak,
            creditMinimum = minimum,
            creditMaximum = maximum,
            excludeFullClasses = ui.excludeFullClasses,
            allowUnknownCapacity = ui.allowUnknownCapacity,
            excludeFirstSection = ui.excludeFirstSection,
            allowUnknownTravel = ui.allowUnknownTravel,
            maxSectionsPerDay = ui.maxSectionsPerDay,
            preferDegreeRequirements = ui.preferDegreeRequirements,
            maxSolutions = ui.maxSolutions
        )
    }

    private fun updateConstraints(update: (SandboxConstraintUi) -> SandboxConstraintUi) {
        if (mutableState.value.working) return
        lastEvaluationInput = null
        lastGeneratedPlans = emptyList()
        mutableState.update {
            it.copy(constraints = update(it.constraints), generatedPlans = emptyList(), notice = null,
                infeasibleStatusLabel = null, conflictCoreLabels = emptyList(), relaxationHints = emptyList(),
                emptyOutcomeLabel = null)
        }
    }

    private fun initialStatus(input: CourseSandboxInput): CourseSandboxStatus = when {
        input.offerings.isEmpty() -> CourseSandboxStatus.EMPTY
        input.auditReport == null -> CourseSandboxStatus.PARTIAL
        else -> CourseSandboxStatus.CONTENT
    }

    private fun contentStatus(input: CourseSandboxInput, evaluation: CourseSandboxEvaluation): CourseSandboxStatus = when {
        evaluation.unresolvedDraftEntries.isNotEmpty() -> CourseSandboxStatus.PARTIAL
        evaluation.solveResult is SolveResult.Infeasible -> CourseSandboxStatus.CONTENT
        input.auditReport == null -> CourseSandboxStatus.PARTIAL
        else -> CourseSandboxStatus.CONTENT
    }

    private fun GeneratedCoursePlan.toUi(index: Int): GeneratedPlanUi {
        val metric = metrics
        return GeneratedPlanUi(
            index = index,
            title = "求解方案 " + (index + 1),
            selectionCount = solution.selections.size,
            creditsLabel = metric.totalCredits.stripTrailingZeros().toPlainString() + " 学分",
            early8Label = "早八 " + metric.early8Count + " 次",
            gapLabel = "空档 " + metric.gapMinutes + " 分钟",
            travelLabel = "通勤 " + metric.travelMinutes + " 分钟" + if (metric.unknownTravelPairs > 0) "（" + metric.unknownTravelPairs + " 段未知）" else "",
            dailyLoadLabel = "最高每日 " + metric.maxDailySections + " 节",
            requirementLabel = "覆盖 " + metric.coveredRequirementCount + " 个缺口 / 估算 " + metric.estimatedCoveredCredits.stripTrailingZeros().toPlainString() + " 学分",
            costLabel = "偏好成本 " + solution.totalCostMilli / 1000.0,
            warnings = solution.uncertainties.map { it.message } +
                solution.costBreakdown.filter { it.costMilli > 0 }.map { it.label + " · " + it.detail },
            coverages = requirementCoverages.map { it.courseName + " → " + it.groupTitle + "（" + it.estimatedCredits.stripTrailingZeros().toPlainString() + " 学分）" },
            selections = solution.selections.map { selected ->
                selected.option.courseName + " / " + selected.option.id + " / " + selected.option.slots.joinToString("；") { slot ->
                    slot.time.weekdayLabel + " " + slot.time.sectionText + " " + slot.time.weeks.displayText
                }
            }
        )
    }

    private fun CourseSandboxScenario.toUi(compareIds: Set<String>): SavedScenarioUi {
        val metric = metrics
        return SavedScenarioUi(
            id = id,
            title = name,
            statusLabel = status.label,
            selectionCount = selections.size,
            creditsLabel = metric?.totalCredits?.stripTrailingZeros()?.toPlainString()?.plus(" 学分") ?: "学分未知",
            early8Label = metric?.let { "早八 " + it.early8Count + " 次" } ?: "早八未知",
            gapLabel = metric?.let { "空档 " + it.gapMinutes + " 分钟" } ?: "空档未知",
            travelLabel = metric?.let { "通勤 " + it.travelMinutes + " 分钟" + if (it.unknownTravelPairs > 0) "（" + it.unknownTravelPairs + " 段未知）" else "" } ?: "通勤未知",
            dailyLoadLabel = metric?.let { "最高每日 " + it.maxDailySections + " 节" } ?: "每日负担未知",
            requirementLabel = metric?.let { "覆盖 " + it.coveredRequirementCount + " 个缺口 / 估算 " + it.estimatedCoveredCredits.stripTrailingZeros().toPlainString() + " 学分" } ?: "缺口未知",
            updatedLabel = updatedAt.toString().replace('T', ' ').take(16),
            unknownLabel = metric?.let {
                "未知证据：学分未知 " + it.unknownCreditsClassCount + " 门 / 容量未知 " + it.unknownCapacityClassCount + " 门 / 周次未知 " + it.unknownWeeksClassCount + " 门"
            } ?: "未知证据：指标缺失",
            checklist = toManualCsv(),
            courses = selections.map { it.courseName + " · " + it.teachingClassId },
            selectedForCompare = id in compareIds
        )
    }

    override fun onCleared() {
        scope.cancel()
        (scenarioStore as? AutoCloseable)?.close()
    }

    /** 会话结束（含组合 owner 测试）统一清理入口。 */
    internal fun closeForSessionEnd() {
        scope.cancel()
        (scenarioStore as? AutoCloseable)?.close()
    }
}
