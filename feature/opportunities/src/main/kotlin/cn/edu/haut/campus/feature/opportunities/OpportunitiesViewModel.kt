package cn.edu.haut.campus.feature.opportunities

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import cn.edu.haut.campus.core.guide.EligibilityState
import cn.edu.haut.campus.core.guide.GuideOperationException
import cn.edu.haut.campus.core.guide.GuidePackage
import cn.edu.haut.campus.core.guide.GuideProgressStore
import cn.edu.haut.campus.core.guide.MaterialRevision
import cn.edu.haut.campus.core.guide.MaterialSource
import cn.edu.haut.campus.core.guide.OpportunityApplicationStatus
import cn.edu.haut.campus.core.guide.OpportunityEligibilityEvaluator
import cn.edu.haut.campus.core.guide.OpportunityProgressSnapshot
import cn.edu.haut.campus.core.guide.OpportunityProgressTracker
import cn.edu.haut.campus.core.guide.OpportunityRequirementFact
import cn.edu.haut.campus.core.guide.OpportunityTask
import cn.edu.haut.campus.core.guide.RequirementFactSource
import cn.edu.haut.campus.core.guide.RequirementSatisfaction
import cn.edu.haut.campus.core.guide.history
import cn.edu.haut.campus.core.model.GradeAttempt
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.packages.datapack.DataPackMaterial
import cn.edu.haut.campus.core.packages.datapack.DisDatapackItem
import cn.edu.haut.campus.feature.opportunities.state.EditorMode
import cn.edu.haut.campus.feature.opportunities.state.LinkOperation
import cn.edu.haut.campus.feature.opportunities.state.ManualOverrideDraft
import cn.edu.haut.campus.feature.opportunities.state.OpportunitiesStatus
import cn.edu.haut.campus.feature.opportunities.state.OpportunitiesUiAction
import cn.edu.haut.campus.feature.opportunities.state.OpportunitiesUiState
import cn.edu.haut.campus.feature.opportunities.state.OpportunityItemUi
import cn.edu.haut.campus.feature.opportunities.state.OpportunityLinkEffect
import cn.edu.haut.campus.feature.opportunities.state.OpportunityLinkFeedback
import cn.edu.haut.campus.feature.opportunities.state.OpportunityMaterialUi
import cn.edu.haut.campus.feature.opportunities.state.OpportunityRequirementUi
import cn.edu.haut.campus.feature.opportunities.state.ReusableMaterial
import java.math.BigDecimal
import java.time.Clock
import java.time.Instant
import java.time.OffsetDateTime
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 机会中心状态机：目录投影、资格事实同步、材料与申请进度写操作。 */
class OpportunitiesViewModel internal constructor(
    private val accountScope: SchoolAccountScope,
    guidePackage: GuidePackage?,
    private val tracker: OpportunityProgressTracker,
    private val progressStore: GuideProgressStore,
    private val gradeAttemptsFlow: Flow<List<GradeAttempt>>,
    private val officialGpaFlow: Flow<BigDecimal?>,
    private val clock: Clock = Clock.systemUTC(),
    private val factComputer: OpportunityAcademicFactComputer = OpportunityAcademicFactComputer
) : ViewModel() {
    private data class Inputs(
        val progress: List<OpportunityProgressSnapshot>,
        val attempts: List<GradeAttempt>,
        val officialGpa: BigDecimal?
    )

    private val catalog: GuidePackage? = guidePackage
    private val guidePackage: GuidePackage get() = checkNotNull(catalog)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val linkEffects = MutableSharedFlow<OpportunityLinkEffect>(extraBufferCapacity = 8)
    val effects = linkEffects.asSharedFlow()
    private val _uiState = MutableStateFlow(OpportunitiesUiState())
    val uiState = _uiState.asStateFlow()

    @Volatile
    private var latestInputs: Inputs? = null

    init {
        scope.launch {
            while (true) {
                delay(60_000)
                renderLatest()
            }
        }
        scope.launch {
            combine(
                progressStore.observeOpportunityProgress(accountScope),
                gradeAttemptsFlow.catch { emit(emptyList()) },
                officialGpaFlow.catch { emit(null) }
            ) { progress, attempts, officialGpa ->
                Inputs(progress.filter { it.scope == accountScope }, attempts, officialGpa)
            }.catch { error ->
                if (error is CancellationException || error !is Exception) throw error
                latestInputs = null
                _uiState.update { it.copy(status = OpportunitiesStatus.ERROR, errorMessage = "无法读取个人申请记录。") }
            }.collect { inputs ->
                latestInputs = inputs
                val syncError = try {
                    syncComputedFacts(inputs)
                    null
                } catch (error: CancellationException) {
                    throw error
                } catch (error: Exception) {
                    error
                }
                render(inputs, syncError)
            }
        }
    }

    fun onAction(action: OpportunitiesUiAction) {
        when (action) {
            is OpportunitiesUiAction.QueryChanged -> {
                _uiState.update { it.copy(query = action.value) }
                renderLatest()
            }
            is OpportunitiesUiAction.AudienceChanged -> {
                _uiState.update { it.copy(audience = action.phrase) }
                renderLatest()
            }
            is OpportunitiesUiAction.CategoryFilterChanged -> {
                _uiState.update { it.copy(categoryFilter = action.category) }
                renderLatest()
            }
            OpportunitiesUiAction.TrackedOnlyToggled -> {
                _uiState.update { it.copy(trackedOnly = !it.trackedOnly) }
                renderLatest()
            }
            is OpportunitiesUiAction.SelectItem -> _uiState.update {
                it.copy(selectedItemId = if (it.selectedItemId == action.itemId) null else action.itemId)
            }
            is OpportunitiesUiAction.Track -> launchItemOperation(action.itemId) {
                val state = tracker.track(accountScope, guidePackage, action.itemId)
                val inputs = latestInputs ?: Inputs(emptyList(), emptyList(), null)
                syncFactsForSnapshot(state.snapshot, inputs)
                showNotice("已开始跟踪，可添加个人步骤与提醒")
            }
            is OpportunitiesUiAction.SetMaterialCompleted -> launchItemOperation(action.itemId) {
                tracker.setMaterialCompleted(
                    accountScope,
                    guidePackage,
                    action.itemId,
                    action.materialIndex,
                    action.completed
                )
                showNotice(if (action.completed) "材料已标记完成" else "材料已恢复为未完成")
            }
            is OpportunitiesUiAction.RecordUserFact -> launchItemOperation(action.itemId) {
                if (action.satisfaction == null) {
                    tracker.clearFact(accountScope, guidePackage, action.itemId, action.requirementId)
                    showNotice("已清除这条用户确认")
                } else {
                    tracker.recordFact(
                        accountScope,
                        guidePackage,
                        action.itemId,
                        action.requirementId,
                        action.satisfaction,
                        RequirementFactSource.USER_ATTESTATION,
                        latestInputs?.progress?.firstOrNull { isCurrent(it) && it.itemId == action.itemId }
                            ?.facts?.get(action.requirementId)?.takeIf { it.source == RequirementFactSource.USER_ATTESTATION }
                            ?.note ?: "个人确认，仍需核实"
                    )
                    showNotice("已记录用户确认；仍需人工核实")
                }
            }
            is OpportunitiesUiAction.OpenOverride -> _uiState.update { state ->
                val item = state.items.firstOrNull { it.id == action.itemId }
                state.copy(
                    overrideDraft = ManualOverrideDraft(
                        itemId = action.itemId,
                        state = item?.effectiveEligibility ?: EligibilityState.NEEDS_VERIFICATION
                    )
                )
            }
            is OpportunitiesUiAction.OverrideStateChanged -> _uiState.update { state ->
                state.copy(overrideDraft = state.overrideDraft?.copy(state = action.state))
            }
            is OpportunitiesUiAction.OverrideReasonChanged -> _uiState.update { state ->
                state.copy(overrideDraft = state.overrideDraft?.copy(reason = action.reason))
            }
            OpportunitiesUiAction.SubmitOverride -> {
                val draft = _uiState.value.overrideDraft ?: return
                if (draft.reason.isBlank()) {
                    showNotice("请先填写人工修正依据")
                    return
                }
                launchItemOperation(draft.itemId) {
                    tracker.setOverride(accountScope, guidePackage, draft.itemId, draft.state, draft.reason.trim())
                    _uiState.update { it.copy(overrideDraft = null) }
                    showNotice("已记录人工资格修正，基础判断仍保留")
                }
            }
            is OpportunitiesUiAction.ClearOverride -> launchItemOperation(action.itemId) {
                tracker.clearOverride(accountScope, guidePackage, action.itemId)
                showNotice("已移除人工资格修正")
            }
            OpportunitiesUiAction.CloseOverride -> _uiState.update { it.copy(overrideDraft = null) }
            is OpportunitiesUiAction.SetApplicationStatus -> launchItemOperation(action.itemId) {
                tracker.setApplicationStatus(accountScope, guidePackage, action.itemId, action.status)
                showNotice("个人进度已保存，受理情况请向主办方确认")
            }
            is OpportunitiesUiAction.Edit -> _uiState.update { it.copy(editor = action.draft?.copy(error = null)) }
            OpportunitiesUiAction.SaveEditor -> saveEditor()
            is OpportunitiesUiAction.ToggleTask -> launchItemOperation(action.item.id) {
                val tasks = action.item.tasks
                tracker.replaceTasks(accountScope, guidePackage, action.item.id, tasks, tasks.map {
                    if (it.id == action.taskId) it.copy(completed = !it.completed) else it
                })
            }
            is OpportunitiesUiAction.Link -> handleLink(action.itemId, action.url, action.operation)
            is OpportunitiesUiAction.LinkOpenFailed -> {
                if (action.url == CONTRIBUTING_URL) {
                    _uiState.update { it.copy(linkFeedback = it.linkFeedback?.copy(message = "未能打开贡献指南，请稍后重试")) }
                } else {
                    handleLink(action.itemId, action.url, LinkOperation.REPORT, openFailed = true)
                }
            }
            OpportunitiesUiAction.CloseLinkFeedback -> _uiState.update { it.copy(linkFeedback = null) }
            OpportunitiesUiAction.CopyLinkFeedback -> _uiState.value.linkFeedback?.let {
                linkEffects.tryEmit(OpportunityLinkEffect.Copy("机会链接纠错草稿", it.draft))
            }
            OpportunitiesUiAction.OpenContributionGuide -> _uiState.value.linkFeedback?.let {
                linkEffects.tryEmit(OpportunityLinkEffect.Open(it.itemId, CONTRIBUTING_URL))
            }
            is OpportunitiesUiAction.CopyResult -> {
                val message = if (action.copied) "已复制到剪贴板" else "复制失败，请重试"
                _uiState.update { it.copy(notice = message, linkFeedback = it.linkFeedback?.copy(message = message)) }
            }
            OpportunitiesUiAction.DismissNotice -> _uiState.update { it.copy(notice = null) }
        }
    }

    private fun reusableMaterials(inputs: Inputs, itemId: String, name: String): List<ReusableMaterial> =
        inputs.progress.filter { it.itemId != itemId && isCurrent(it) }.flatMap { other ->
            val source = guidePackage.opportunityOrNull(other.itemId) ?: return@flatMap emptyList()
            val rows = tracker.evaluate(guidePackage, other.itemId, other).materials
            other.personal?.versions.orEmpty().mapNotNull { (index, version) ->
                val row = rows.getOrNull(index)?.takeIf { it.effectivelyCompleted } ?: return@mapNotNull null
                ReusableMaterial(MaterialSource(other.itemId, index, other.revision), source.title, row.material.name,
                    version, row.expiresAt)
            }
        }.sortedByDescending { it.name == name }

    private fun saveEditor() {
        val draft = _uiState.value.editor ?: return
        val item = draft.item
        val time = draft.parsedTime()
        fun reject(message: String) {
            _uiState.update { if (it.editor == draft) it.copy(editor = draft.copy(error = message)) else it }
        }
        if (draft.dateTime.isNotBlank() && time == null) return reject("请按年-月-日 时:分填写有效时间")
        if (draft.mode in setOf(EditorMode.TASK, EditorMode.MATERIAL) && draft.title.isBlank()) {
            return reject("请填写步骤名称或材料版本")
        }
        if (draft.mode == EditorMode.EVIDENCE && draft.note.isBlank()) return reject("请填写证书或核对依据")
        val plan = if (draft.mode == EditorMode.PLAN) draft.previewPlan() else emptyList()
        if (draft.mode == EditorMode.PLAN && (plan.isEmpty() || plan.first().second <= clock.instant())) {
            return reject("请填写目标时间和 1 至 365 天的间距，并确保首个步骤在未来")
        }
        launchItemOperation(item.id) {
            try {
                when (draft.mode) {
                    EditorMode.EVIDENCE -> {
                        val requirement = requireNotNull(draft.requirement)
                        tracker.recordFact(accountScope, guidePackage, item.id, requirement.id,
                            requirement.satisfaction, RequirementFactSource.USER_ATTESTATION, draft.note.trim())
                    }
                    EditorMode.TASK, EditorMode.PLAN, EditorMode.DELETE -> {
                        val original = draft.task
                        val tasks = when {
                            draft.mode == EditorMode.DELETE -> item.tasks - requireNotNull(original)
                            draft.mode == EditorMode.PLAN -> item.tasks + plan.map { (name, at) ->
                                OpportunityTask(UUID.randomUUID().toString(), name, at, "")
                            }
                            original == null -> item.tasks + OpportunityTask(
                                UUID.randomUUID().toString(), draft.title.trim(), time, draft.note.trim()
                            )
                            else -> item.tasks.map { task ->
                                if (task.id == original.id) task.copy(title = draft.title.trim(), at = time, note = draft.note.trim())
                                else task
                            }
                        }
                        tracker.replaceTasks(accountScope, guidePackage, item.id, item.tasks, tasks)
                    }
                    EditorMode.MATERIAL, EditorMode.REUSE -> {
                        val reuse = draft.reuse
                        tracker.confirmMaterial(accountScope, guidePackage, item.id, requireNotNull(draft.material).index,
                            reuse?.version ?: MaterialRevision(draft.title.trim(), time), reuse?.source)
                    }
                    EditorMode.RECONFIRM -> tracker.reconfirm(accountScope, guidePackage, item.id, requireNotNull(item.revision))
                }
                _uiState.update { if (it.editor == draft) it.copy(editor = null) else it }
                showNotice("个人记录已更新")
            } catch (error: CancellationException) {
                throw error
            } catch (error: GuideOperationException) {
                reject(error.userFacingMessage())
            } catch (_: Exception) {
                reject("未能保存，请核对输入后重试")
            }
        }
    }

    private fun handleLink(itemId: String, url: String, operation: LinkOperation, openFailed: Boolean = false) {
        val pack = catalog ?: return
        val item = pack.opportunityOrNull(itemId) ?: return
        val metadata = pack.metadataFor(itemId)
        val label = when {
            item.applicationUrl == url -> "申请入口"
            metadata.sources.any { it.url == url } -> "资料来源"
            else -> return
        }
        when (operation) {
            LinkOperation.OPEN -> linkEffects.tryEmit(OpportunityLinkEffect.Open(itemId, url))
            LinkOperation.COPY -> linkEffects.tryEmit(OpportunityLinkEffect.Copy(label, url))
            LinkOperation.REPORT -> {
                val draft = buildString {
                    appendLine("请核对《${item.title}》的$label")
                    appendLine(url)
                    appendLine("资料版本 ${guidePackage.version} · 核验记录 ${metadata.verifiedAt}")
                    append("条目 $itemId")
                }
                _uiState.update { it.copy(linkFeedback = OpportunityLinkFeedback(itemId, url, draft, openFailed)) }
            }
        }
    }

    private fun launchItemOperation(itemId: String, block: suspend () -> Unit) {
        scope.launch {
            _uiState.update { it.copy(busyItemId = itemId) }
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                showNotice(error.userFacingMessage())
            } finally {
                _uiState.update { it.copy(busyItemId = null) }
            }
        }
    }

    private fun showNotice(message: String) {
        _uiState.update { it.copy(notice = message) }
    }

    private fun isCurrent(snapshot: OpportunityProgressSnapshot): Boolean {
        val pack = catalog ?: return false
        return snapshot.scope == accountScope && snapshot.packId == pack.packId &&
            snapshot.packVersion == pack.version && snapshot.artifactSha256 == pack.artifactSha256 &&
            pack.opportunityOrNull(snapshot.itemId) != null
    }

    private fun renderLatest() {
        latestInputs?.let { render(it, null) }
    }

    private fun render(inputs: Inputs, syncError: Throwable?) {
        try {
            val now = clock.instant()
            val history = inputs.progress.filter { it.scope == accountScope && !isCurrent(it) }.flatMap { snapshot ->
                val previous = snapshot.history(catalog?.takeIf { it.packId == snapshot.packId }, clock.zone)
                listOf(previous) + snapshot.archives.asReversed().map { it.description(clock.zone) }
            }
            val projected = catalog?.items.orEmpty().filterIsInstance<DisDatapackItem.OpportunityCatalog>().map { item ->
                projectItem(item, inputs, now)
            }
            _uiState.update { state ->
                state.copy(
                    status = if (catalog == null && history.isEmpty()) OpportunitiesStatus.ERROR else OpportunitiesStatus.READY,
                    errorMessage = if (catalog == null) "暂时无法读取机会目录。" else null,
                    history = history,
                    totalCount = projected.size,
                    items = applyFilters(projected, state),
                    notice = syncError?.let { current ->
                        "成绩资格事实同步失败：" + current.userFacingMessage()
                    } ?: state.notice
                )
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            _uiState.update {
                it.copy(
                    status = OpportunitiesStatus.ERROR,
                    errorMessage = error.userFacingMessage()
                )
            }
        }
    }

    private fun projectItem(
        item: DisDatapackItem.OpportunityCatalog,
        inputs: Inputs,
        now: Instant
    ): OpportunityItemUi {
        val stored = inputs.progress.firstOrNull {
            it.scope == accountScope && it.packId == guidePackage.packId && it.itemId == item.id
        }
        val snapshot = stored?.takeIf(::isCurrent)
        val progressState = snapshot?.let { tracker.evaluate(guidePackage, item.id, it) }
        val computedFacts = factComputer.compute(item, inputs.attempts, inputs.officialGpa, clock)
        // COMPUTED 必须从当前成绩输入重算。持久化里的旧 COMPUTED 只作审计，不在 UI 直接复用；
        // 成绩被擦除或算法变严时自动回落 NEEDS_VERIFICATION，而不是继续冒充新鲜计算结论。
        val userFacts = snapshot?.facts.orEmpty().filterValues { it.source == RequirementFactSource.USER_ATTESTATION }
        val effectiveFacts = userFacts + computedFacts
        val assessment = OpportunityEligibilityEvaluator.assess(
            item = item,
            facts = effectiveFacts,
            manualOverride = snapshot?.eligibilityOverride
        )
        val metadata = guidePackage.metadataFor(item.id)
        val deadline = item.deadlineAt?.let { OffsetDateTime.parse(it).toInstant() }
        val deadlinePassed = progressState?.deadlinePassed ?: (deadline != null && !now.isBefore(deadline))
        return OpportunityItemUi(
            id = item.id,
            title = item.title,
            summary = item.summary,
            category = item.category,
            organizer = item.organizer,
            deadlineAt = item.deadlineAt,
            deadlinePassed = deadlinePassed,
            applicationUrl = item.applicationUrl,
            verificationLevel = metadata.verificationLevel,
            freshness = if (now.atZone(clock.zone).toLocalDate().isAfter(metadata.reviewBy)) {
                cn.edu.haut.campus.core.packages.datapack.DataPackFreshness.REVIEW_DUE
            } else cn.edu.haut.campus.core.packages.datapack.DataPackFreshness.CURRENT,
            definitionChanged = stored != null && snapshot == null,
            zone = clock.zone,
            revision = stored?.revision,
            tasks = snapshot?.personal?.tasks.orEmpty(),
            archivedRecords = snapshot?.archives.orEmpty().asReversed().map { it.description(clock.zone) },
            verifiedAt = metadata.verifiedAt.toString(),
            reviewBy = metadata.reviewBy.toString(),
            sources = metadata.sources,
            packVersion = guidePackage.version,
            artifactSha256Short = guidePackage.artifactSha256.take(12),
            tracked = snapshot != null,
            applicationStatus = snapshot?.applicationStatus,
            baseEligibility = assessment.baseState,
            effectiveEligibility = assessment.effectiveState,
            manuallyOverridden = assessment.overridden,
            manualOverrideReason = snapshot?.eligibilityOverride?.reason,
            missingRequirementIds = assessment.missingRequirementIds,
            requirements = assessment.requirements.map { requirementAssessment ->
                val fact = requirementAssessment.fact
                OpportunityRequirementUi(
                    id = requirementAssessment.requirement.id,
                    text = requirementAssessment.requirement.text,
                    computable = requirementAssessment.requirement.computable,
                    satisfaction = requirementAssessment.satisfaction,
                    automaticSatisfaction = requirementAssessment.automaticSatisfaction,
                    factSource = fact?.source,
                    factNote = fact?.note
                )
            },
            materials = item.materials.mapIndexed { index, material ->
                val checklist = progressState?.materials?.firstOrNull { it.index == index }
                materialUi(index, material, checklist?.completedAt, checklist?.expiresAt, checklist?.expired ?: false).copy(
                    version = snapshot?.personal?.versions?.get(index)?.version,
                    reusable = if (snapshot == null || checklist?.effectivelyCompleted == true) emptyList()
                    else reusableMaterials(inputs, item.id, material.name)
                )
            }
        )
    }

    private fun materialUi(
        index: Int,
        material: DataPackMaterial,
        completedAt: Instant?,
        expiresAt: Instant?,
        expired: Boolean
    ) = OpportunityMaterialUi(
        index = index,
        name = material.name,
        required = material.required,
        note = material.note,
        validDays = material.validDays,
        completedAt = completedAt,
        expiresAt = expiresAt,
        expired = expired,
        effectivelyCompleted = completedAt != null && !expired
    )

    private fun applyFilters(items: List<OpportunityItemUi>, state: OpportunitiesUiState): List<OpportunityItemUi> {
        val query = state.query.trim()
        return items.filter { item ->
            val queryMatches = query.isEmpty() || (listOfNotNull(item.title, item.summary, item.organizer, item.id) +
                item.requirements.map { it.text } + item.materials.map { it.name }).any { it.contains(query, ignoreCase = true) }
            val categoryMatches = state.categoryFilter == null || item.category == state.categoryFilter
            val trackedMatches = !state.trackedOnly || item.tracked || item.definitionChanged
            val audienceMatches = state.audience?.let { phrase ->
                item.requirements.any { it.text.contains(phrase) } || item.summary?.contains(phrase) == true
            } ?: true
            queryMatches && categoryMatches && trackedMatches && audienceMatches
        }
    }

    private suspend fun syncComputedFacts(inputs: Inputs) {
        inputs.progress.forEach { snapshot -> syncFactsForSnapshot(snapshot, inputs) }
    }

    private suspend fun syncFactsForSnapshot(snapshot: OpportunityProgressSnapshot, inputs: Inputs) {
        if (!isCurrent(snapshot)) return
        val item = guidePackage.opportunityOrNull(snapshot.itemId) ?: return
        val desiredFacts = factComputer.compute(item, inputs.attempts, inputs.officialGpa, clock)
        val computableIds = item.requirements.filter { it.computable }.map { it.id }.toSet()

        snapshot.facts.forEach { (requirementId, fact) ->
            if (fact.source == RequirementFactSource.COMPUTED &&
                (requirementId !in computableIds || requirementId !in desiredFacts.keys)
            ) {
                tracker.clearFact(accountScope, guidePackage, snapshot.itemId, requirementId)
            }
        }
        desiredFacts.forEach { (requirementId, desired) ->
            val existing = snapshot.facts[requirementId]
            val upToDate = existing?.source == RequirementFactSource.COMPUTED &&
                existing.satisfaction == desired.satisfaction && existing.note == desired.note
            if (!upToDate) {
                tracker.recordFact(
                    accountScope,
                    guidePackage,
                    snapshot.itemId,
                    requirementId,
                    desired.satisfaction,
                    RequirementFactSource.COMPUTED,
                    desired.note
                )
            }
        }
    }

    private fun Throwable.userFacingMessage(): String = when (this) {
        is GuideOperationException -> message ?: "机会操作被拒绝"
        else -> message ?: "机会中心操作失败"
    }

    fun closeForSessionEnd() {
        scope.cancel()
    }

    override fun onCleared() {
        closeForSessionEnd()
        super.onCleared()
    }

    companion object {
        private const val CONTRIBUTING_URL = "https://github.com/yellowpeachxgp/day-in-school/blob/main/CONTRIBUTING.md"

        fun factory(
            accountScope: SchoolAccountScope,
            guidePackage: GuidePackage?,
            tracker: OpportunityProgressTracker,
            progressStore: GuideProgressStore,
            gradeAttemptsFlow: Flow<List<GradeAttempt>>,
            officialGpaFlow: Flow<BigDecimal?>,
            clock: Clock = Clock.systemUTC()
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(OpportunitiesViewModel::class.java))
                return OpportunitiesViewModel(
                    accountScope = accountScope,
                    guidePackage = guidePackage,
                    tracker = tracker,
                    progressStore = progressStore,
                    gradeAttemptsFlow = gradeAttemptsFlow,
                    officialGpaFlow = officialGpaFlow,
                    clock = clock
                ) as T
            }
        }
    }
}
