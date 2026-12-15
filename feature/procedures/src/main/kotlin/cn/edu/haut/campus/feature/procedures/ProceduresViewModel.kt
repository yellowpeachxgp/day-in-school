package cn.edu.haut.campus.feature.procedures

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import cn.edu.haut.campus.core.guide.FlowRunner
import cn.edu.haut.campus.core.guide.GuideOperationException
import cn.edu.haut.campus.core.guide.GuidePackage
import cn.edu.haut.campus.core.guide.GuideProgressStore
import cn.edu.haut.campus.core.guide.GuideRunStatus
import cn.edu.haut.campus.core.guide.MaterialApplicability
import cn.edu.haut.campus.core.guide.ProcedurePathEvaluator
import cn.edu.haut.campus.core.guide.ProcedureRunSnapshot
import cn.edu.haut.campus.core.guide.history
import cn.edu.haut.campus.core.guide.materialApplicability
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.packages.datapack.DataPackFreshness
import cn.edu.haut.campus.core.packages.datapack.DisDatapackItem
import cn.edu.haut.campus.feature.procedures.state.ProcedureFeedbackDraft
import cn.edu.haut.campus.feature.procedures.state.ProcedureFeedbackKind
import cn.edu.haut.campus.feature.procedures.state.ProcedureItemUi
import cn.edu.haut.campus.feature.procedures.state.ProcedureLinkOpenFailure
import cn.edu.haut.campus.feature.procedures.state.ProcedureMaterialUi
import cn.edu.haut.campus.feature.procedures.state.ProcedureQuestionOptionUi
import cn.edu.haut.campus.feature.procedures.state.ProcedureQuestionUi
import cn.edu.haut.campus.feature.procedures.state.ProcedureScheduleDraft
import cn.edu.haut.campus.feature.procedures.state.ProcedureStepUi
import cn.edu.haut.campus.feature.procedures.state.ProceduresStatus
import cn.edu.haut.campus.feature.procedures.state.ProceduresUiAction
import cn.edu.haut.campus.feature.procedures.state.ProceduresUiEffect
import cn.edu.haut.campus.feature.procedures.state.ProceduresUiState
import java.time.Clock
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.ResolverStyle
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 办事导航状态机：目录投影、问答分支、个人进度、地图/提醒/反馈一次性效果。 */
class ProceduresViewModel internal constructor(
    private val accountScope: SchoolAccountScope,
    guidePackage: GuidePackage?,
    private val flowRunner: FlowRunner,
    private val progressStore: GuideProgressStore,
    private val zone: ZoneId,
    private val clock: Clock = Clock.systemUTC(),
    dispatcher: CoroutineDispatcher = Dispatchers.Default
) : ViewModel() {
    private val catalog: GuidePackage? = guidePackage
    private val guidePackage: GuidePackage get() = checkNotNull(catalog)
    private val scope = CoroutineScope(SupervisorJob() + dispatcher)
    private val _uiState = MutableStateFlow(ProceduresUiState())
    val uiState = _uiState.asStateFlow()
    private val _effects = MutableSharedFlow<ProceduresUiEffect>(extraBufferCapacity = 8)
    val effects = _effects.asSharedFlow()
    private val actionMutex = Mutex()

    @Volatile
    private var latestRuns: List<ProcedureRunSnapshot>? = null

    init {
        scope.launch {
            progressStore.observeProcedureRuns(accountScope)
                .combine(observeReviewDate()) { runs, _ -> runs }
                .catch { error ->
                    if (error is CancellationException || error !is Exception) throw error
                    latestRuns = null
                    _uiState.update {
                        it.copy(status = ProceduresStatus.ERROR, errorMessage = "无法读取个人办事清单。")
                    }
                }
                .collect { runs ->
                    latestRuns = runs
                    render(runs)
                }
        }
    }

    private fun observeReviewDate() = flow {
        while (true) {
            val now = clock.instant()
            val date = now.atZone(zone).toLocalDate()
            emit(date)
            val nextDay = date.plusDays(1).atStartOfDay(zone).toInstant()
            // 在校区日期跨日时刷新，定期重算以覆盖手动调整系统时间。
            delay(Duration.between(now, nextDay).toMillis().coerceIn(1L, 60_000L))
        }
    }.distinctUntilChanged()

    fun onAction(action: ProceduresUiAction) {
        when (action) {
            is ProceduresUiAction.QueryChanged -> {
                _uiState.update { it.copy(query = action.value.take(80)) }
                renderLatest()
            }
            ProceduresUiAction.TrackedOnlyToggled -> {
                _uiState.update { it.copy(trackedOnly = !it.trackedOnly) }
                renderLatest()
            }
            ProceduresUiAction.BranchOnlyToggled -> {
                _uiState.update { it.copy(branchOnly = !it.branchOnly) }
                renderLatest()
            }
            ProceduresUiAction.RefreshFreshness -> renderLatest()
            is ProceduresUiAction.SelectItem -> _uiState.update {
                it.copy(selectedItemId = if (it.selectedItemId == action.itemId) null else action.itemId)
            }
            is ProceduresUiAction.Start -> launchItemOperation(action.itemId) {
                flowRunner.start(accountScope, guidePackage, action.itemId)
                showNotice("已加入个人清单；按你的回答生成个人路径")
            }
            is ProceduresUiAction.Answer -> launchItemOperation(action.itemId) {
                flowRunner.answer(accountScope, guidePackage, action.itemId, action.questionId, action.value)
                showNotice("已记录分支回答，个人路径已更新")
            }
            is ProceduresUiAction.ClearAnswerFrom -> launchItemOperation(action.itemId) {
                flowRunner.clearAnswerFrom(accountScope, guidePackage, action.itemId, action.questionId)
                showNotice("已清除该分支及下游回答；请重新选择")
            }
            is ProceduresUiAction.CompleteCurrentStep -> launchItemOperation(action.itemId) {
                flowRunner.completeCurrentStep(accountScope, guidePackage, action.itemId, action.stepId)
                showNotice("步骤已标记完成")
            }
            is ProceduresUiAction.SetMaterialCompleted -> launchItemOperation(action.itemId) {
                flowRunner.setMaterialCompleted(accountScope, guidePackage, action.itemId, action.materialIndex, action.completed)
                showNotice(if (action.completed) "材料已标记完成" else "材料已恢复为未完成")
            }
            is ProceduresUiAction.SetMaterialNote -> launchItemOperation(action.itemId) {
                flowRunner.setMaterialNote(accountScope, guidePackage, action.itemId, action.materialIndex, action.note)
                showNotice("材料备注已保存；备注只属于本机个人进度")
            }
            is ProceduresUiAction.RequestRestart -> {
                val run = latestRuns?.singleOrNull {
                    it.scope == accountScope && it.packId == catalog?.packId && it.itemId == action.itemId
                } ?: return
                _uiState.update { it.copy(restartConfirmItemId = action.itemId, restartRevision = run.revision) }
            }
            ProceduresUiAction.CancelRestart -> _uiState.update { it.copy(restartConfirmItemId = null, restartRevision = null) }
            ProceduresUiAction.ConfirmRestart -> {
                val state = _uiState.value
                val itemId = state.restartConfirmItemId ?: return
                val revision = state.restartRevision ?: return
                _uiState.update { it.copy(restartConfirmItemId = null, restartRevision = null) }
                launchItemOperation(itemId) {
                    flowRunner.restart(accountScope, guidePackage, itemId, revision)
                    showNotice("已重新开始该事项；旧答案和进度已清除")
                }
            }

            is ProceduresUiAction.OpenSchedule -> openSchedule(action.itemId, action.stepId)
            is ProceduresUiAction.ScheduleDateTimeChanged -> _uiState.update {
                it.copy(scheduleDraft = it.scheduleDraft?.copy(dateTimeInput = action.value.take(32), errorMessage = null))
            }
            is ProceduresUiAction.ScheduleDurationChanged -> _uiState.update {
                it.copy(scheduleDraft = it.scheduleDraft?.copy(durationInput = action.value.filter { ch -> ch.isDigit() }.take(5), errorMessage = null))
            }
            ProceduresUiAction.SubmitSchedule -> submitSchedule()
            ProceduresUiAction.CloseSchedule -> _uiState.update { it.copy(scheduleDraft = null) }
            is ProceduresUiAction.UnscheduleStep -> launchItemOperation(action.itemId) {
                flowRunner.unscheduleStep(accountScope, guidePackage, action.itemId, action.stepId)
                showNotice("已取消该步骤的时间流提醒")
            }

            is ProceduresUiAction.OpenMap -> openMap(action.placeRef)
            is ProceduresUiAction.OpenSource -> {
                val sources = catalog?.itemMetadata?.get(action.itemId)?.sources.orEmpty()
                if (sources.any { it.url == action.url }) emit(ProceduresUiEffect.OpenUrl(action.url, action.itemId))
            }
            is ProceduresUiAction.CopySource -> {
                val sources = catalog?.itemMetadata?.get(action.itemId)?.sources.orEmpty()
                if (sources.any { it.url == action.url }) emit(ProceduresUiEffect.CopyText("办事指南来源", action.url))
            }
            is ProceduresUiAction.CopyResult -> showNotice(if (action.copied) "已复制到剪贴板" else "复制失败，请重试")
            is ProceduresUiAction.LinkOpenFailed -> _uiState.update {
                it.copy(linkOpenFailure = ProcedureLinkOpenFailure(action.url, action.sourceItemId))
            }
            ProceduresUiAction.DismissLinkFailure -> _uiState.update { it.copy(linkOpenFailure = null) }
            ProceduresUiAction.FeedbackOnLinkFailure -> feedbackOnLinkFailure()

            is ProceduresUiAction.OpenFeedback -> openFeedback(action.itemId)
            is ProceduresUiAction.FeedbackKindSelected -> _uiState.update {
                it.copy(feedbackDraft = it.feedbackDraft?.copy(kind = action.kind, generatedText = null))
            }
            is ProceduresUiAction.FeedbackNoteChanged -> _uiState.update {
                it.copy(feedbackDraft = it.feedbackDraft?.copy(note = action.value.take(500), generatedText = null))
            }
            ProceduresUiAction.GenerateFeedback -> generateFeedback()
            ProceduresUiAction.CopyFeedback -> copyFeedback()
            ProceduresUiAction.OpenContributionGuide -> emit(ProceduresUiEffect.OpenUrl(CONTRIBUTING_URL))
            ProceduresUiAction.CloseFeedback -> _uiState.update { it.copy(feedbackDraft = null) }
            ProceduresUiAction.DismissNotice -> _uiState.update { it.copy(notice = null) }
        }
    }

    private fun openSchedule(itemId: String, stepId: String) {
        val item = _uiState.value.items.firstOrNull { it.id == itemId } ?: return
        if (!item.tracked || item.definitionChanged) return
        val step = item.steps.firstOrNull { it.id == stepId } ?: return
        _uiState.update {
            it.copy(
                scheduleDraft = ProcedureScheduleDraft(
                    itemId = itemId,
                    stepId = stepId,
                    stepTitle = step.title,
                    dateTimeInput = step.scheduledStartAt?.let { instant -> INPUT_PARSER.withZone(zone).format(instant) }.orEmpty(),
                    durationInput = step.scheduledDurationMinutes?.toString().orEmpty()
                )
            )
        }
    }

    private fun submitSchedule() {
        val draft = _uiState.value.scheduleDraft ?: return
        val (startAt, duration) = try {
            parseDateTime(draft.dateTimeInput) to parseDuration(draft.durationInput)
        } catch (error: IllegalArgumentException) {
            _uiState.update { state ->
                state.copy(scheduleDraft = state.scheduleDraft?.copy(errorMessage = error.message ?: "提醒时间有误"))
            }
            return
        }
        launchItemOperation(draft.itemId) {
            flowRunner.scheduleStep(accountScope, guidePackage, draft.itemId, draft.stepId, startAt, duration)
            _uiState.update { it.copy(scheduleDraft = null) }
            showNotice("安排已保存，可在今日页选择对应日期查看")
        }
    }

    private fun parseDateTime(raw: String): java.time.Instant {
        val normalized = raw.trim().replace('T', ' ')
        if (!DATE_TIME_SHAPE.matches(normalized)) {
            throw IllegalArgumentException("请按 yyyy-MM-dd HH:mm 填写提醒时间")
        }
        val localTime = try {
            LocalDateTime.parse(normalized, INPUT_PARSER)
        } catch (error: DateTimeParseException) {
            throw IllegalArgumentException("提醒时间不是真实存在的日期时间")
        }
        val offset = zone.rules.getValidOffsets(localTime).firstOrNull()
        if (localTime.year < 1 || offset == null) {
            throw IllegalArgumentException("提醒时间不是真实存在的日期时间")
        }
        return localTime.toInstant(offset)
    }

    private fun parseDuration(raw: String): Duration? {
        if (raw.isBlank()) return null
        val minutes = raw.toIntOrNull()?.takeIf { it > 0 && it <= 10_080 }
            ?: throw IllegalArgumentException("可选时长必须是 1..10080 分钟；留空则使用数据包估计或不确定时间")
        return Duration.ofMinutes(minutes.toLong())
    }

    private fun openMap(placeRef: String) {
        val destinationRef = ProcedureMapTargetResolver.resolve(placeRef).destinationRef
        if (destinationRef == null) {
            showNotice("地图暂未收录这个地点，请核对来源或联系办理部门")
            return
        }
        emit(ProceduresUiEffect.OpenMap(destinationRef))
    }

    private fun openFeedback(itemId: String) {
        val item = _uiState.value.items.firstOrNull { it.id == itemId } ?: return
        _uiState.update {
            it.copy(feedbackDraft = ProcedureFeedbackDraft(itemId = item.id, itemTitle = item.title))
        }
    }

    private fun feedbackOnLinkFailure() {
        val failure = _uiState.value.linkOpenFailure ?: return
        val item = guidePackage.procedureOrNull(failure.sourceItemId ?: return) ?: return
        _uiState.update {
            it.copy(
                linkOpenFailure = null,
                feedbackDraft = ProcedureFeedbackDraft(
                    itemId = item.id,
                    itemTitle = item.title,
                    kind = ProcedureFeedbackKind.SOURCE_UNAVAILABLE,
                    note = ("设备未能打开此来源链接 " + failure.url).take(500)
                )
            )
        }
    }

    private fun generateFeedback() {
        val draft = _uiState.value.feedbackDraft ?: return
        if (draft.note.isBlank()) {
            showNotice("请先写明你观察到的问题；草稿不会自动上传")
            return
        }
        val item = _uiState.value.items.firstOrNull { it.id == draft.itemId } ?: return
        val generated = buildString {
            appendLine("# 办事流程数据纠错草稿")
            appendLine()
            appendLine("- 事项：" + item.title + "（" + item.id + "）")
            appendLine("- 问题类型：" + draft.kind.label + "（" + draft.kind.wireId + "）")
            appendLine("- 数据包：haut.procedures " + item.packVersion + " / artifact " + guidePackage.artifactSha256)
            appendLine("- 当前可信级别：" + item.verificationLevel.name + "（公开来源草稿，未由学校确认）")
            appendLine("- 观察时间：" + clock.instant().toString())
            appendLine()
            appendLine("## 用户观察")
            appendLine(draft.note.trim())
            appendLine()
            appendLine("## 条目来源")
            item.sources.forEach { source ->
                appendLine("- " + source.title + "：" + source.url + "（" + source.retrievedAt + " 获取）")
            }
            appendLine()
            appendLine("请按 CONTRIBUTING 数据贡献流程提交 PR；本应用没有自动上传该反馈。")
        }
        _uiState.update { it.copy(feedbackDraft = draft.copy(generatedText = generated)) }
    }

    private fun copyFeedback() {
        val generated = _uiState.value.feedbackDraft?.generatedText
        if (generated == null) {
            showNotice("请先生成反馈草稿")
            return
        }
        emit(ProceduresUiEffect.CopyText("办事流程数据纠错草稿", generated))
    }

    private fun launchItemOperation(itemId: String, block: suspend () -> Unit) {
        scope.launch {
            _uiState.update { it.copy(busyItemId = itemId) }
            try {
                actionMutex.withLock { block() }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                showNotice(error.userFacingMessage())
            } finally {
                _uiState.update { it.copy(busyItemId = null) }
            }
        }
    }

    private fun renderLatest() {
        latestRuns?.let(::render)
    }

    private fun render(runs: List<ProcedureRunSnapshot>) {
        try {
            val today = clock.instant().atZone(zone).toLocalDate()
            val relevantRuns = runs.filter { it.scope == accountScope }
            val projected = catalog?.items.orEmpty().filterIsInstance<DisDatapackItem.ProcedureGuide>().map { item ->
                projectItem(item, relevantRuns.firstOrNull { it.packId == guidePackage.packId && it.itemId == item.id }, today)
            }
            val history = relevantRuns.mapNotNull { run ->
                val current = catalog?.takeIf { it.packId == run.packId }
                if (current == null || projected.none { it.id == run.itemId && !it.definitionChanged }) {
                    run.history(current, zone)
                } else null
            }
            _uiState.update { state ->
                state.copy(
                    status = if (catalog == null && history.isEmpty()) ProceduresStatus.ERROR else ProceduresStatus.READY,
                    errorMessage = if (catalog == null) "暂时无法读取办事指南。" else null,
                    history = history,
                    totalCount = projected.size,
                    items = applyFilters(projected, state),
                    outdatedProgressCount = history.size
                )
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            _uiState.update {
                it.copy(status = ProceduresStatus.ERROR, errorMessage = error.userFacingMessage())
            }
        }
    }

    private fun projectItem(
        item: DisDatapackItem.ProcedureGuide,
        snapshot: ProcedureRunSnapshot?,
        today: LocalDate
    ): ProcedureItemUi {
        var definitionChanged = false
        val evaluation = try {
            if (snapshot == null) {
                ProcedurePathEvaluator.evaluate(item, emptyMap(), emptyList())
            } else {
                val state = flowRunner.evaluate(guidePackage, item.id, snapshot)
                cn.edu.haut.campus.core.guide.ProcedureEvaluation(
                    path = state.path,
                    stepStates = state.stepStates,
                    currentStep = state.currentStep,
                    pendingQuestion = state.pendingQuestion,
                    actionableQuestion = state.actionableQuestion,
                    status = state.status,
                    completedCount = state.completedCount,
                    resolvedStepCount = state.resolvedStepCount
                )
            }
        } catch (error: RuntimeException) {
            definitionChanged = snapshot != null
            ProcedurePathEvaluator.evaluate(item, emptyMap(), emptyList())
        }
        val metadata = guidePackage.metadataFor(item.id)
        // artifact 不匹配或快照损坏时只能展示“冻结”事实；旧答案、材料状态和提醒绝不能
        // 投影到新流程字段上，否则等同于把旧定义静默套进新定义。
        val scheduled = if (definitionChanged) emptyMap() else snapshot?.scheduledSteps.orEmpty()
        val answered = if (definitionChanged) emptyMap() else snapshot?.answers.orEmpty()
        val actionableId = if (definitionChanged) null else evaluation.actionableQuestion?.id
        return ProcedureItemUi(
            id = item.id,
            title = item.title,
            summary = item.summary,
            officeHours = item.officeHours,
            contacts = item.contacts.map { contact ->
                cn.edu.haut.campus.feature.procedures.state.ProcedureContactUi(contact.kind, contact.value, contact.label)
            },
            verificationLevel = metadata.verificationLevel,
            freshness = if (today.isAfter(metadata.reviewBy)) DataPackFreshness.REVIEW_DUE else DataPackFreshness.CURRENT,
            verifiedAt = metadata.verifiedAt.toString(),
            reviewBy = metadata.reviewBy.toString(),
            sources = metadata.sources,
            packVersion = guidePackage.version,
            artifactSha256Short = guidePackage.artifactSha256.take(12),
            tracked = snapshot != null,
            definitionChanged = definitionChanged,
            runStatus = if (definitionChanged) null else evaluation.status,
            completedCount = if (definitionChanged) 0 else evaluation.completedCount,
            resolvedStepCount = evaluation.resolvedStepCount,
            pathComplete = evaluation.path.complete,
            hasConditionalBranch = item.questions.isNotEmpty(),
            materials = projectMaterials(item, snapshot.takeUnless { definitionChanged }),
            steps = evaluation.stepStates.map { step ->
                val schedule = scheduled[step.id]
                ProcedureStepUi(
                    id = step.id,
                    title = step.title,
                    instruction = step.instruction,
                    placeRef = step.placeRef,
                    mapTarget = step.placeRef?.let(ProcedureMapTargetResolver::resolve),
                    estimatedMinutes = step.estimatedMinutes,
                    status = step.status,
                    current = evaluation.currentStep?.id == step.id && !definitionChanged,
                    scheduledStartAt = schedule?.startAt,
                    scheduledDurationMinutes = schedule?.duration?.toMinutes()?.toInt()
                )
            },
            questions = item.questions.map { question ->
                ProcedureQuestionUi(
                    id = question.id,
                    question = question.question,
                    options = question.options.map { ProcedureQuestionOptionUi(it.value, it.label) },
                    answeredValue = answered[question.id],
                    actionable = question.id == actionableId && snapshot != null && !definitionChanged
                )
            },
            currentStepId = evaluation.currentStep?.id,
            itemMapTarget = item.placeRef?.let(ProcedureMapTargetResolver::resolve),
            zone = zone,
            searchKeywords = procedureSearchKeywords(item)
        )
    }

    private fun projectMaterials(
        item: DisDatapackItem.ProcedureGuide,
        snapshot: ProcedureRunSnapshot?
    ): List<ProcedureMaterialUi> = item.materials.mapIndexedNotNull { index, material ->
        val applicability = guidePackage.materialApplicability(item, index, snapshot?.answers.orEmpty())
        if (applicability == MaterialApplicability.EXCLUDED) return@mapIndexedNotNull null
        val awaitingBranch = applicability == MaterialApplicability.PENDING
        ProcedureMaterialUi(
            index = index,
            name = material.name,
            required = applicability == MaterialApplicability.REQUIRED,
            validDays = material.validDays,
            sourceNote = material.note,
            completedAt = snapshot?.completedMaterials?.get(index).takeUnless { awaitingBranch },
            userNote = snapshot?.materialNotes?.get(index).takeUnless { awaitingBranch },
            awaitingBranch = awaitingBranch
        )
    }

    private fun applyFilters(items: List<ProcedureItemUi>, state: ProceduresUiState): List<ProcedureItemUi> {
        val query = state.query.trim()
        return items.filter { item ->
            val queryMatches = query.isEmpty() || searchableText(item).any { it.contains(query, ignoreCase = true) }
            val trackedMatches = !state.trackedOnly || item.tracked
            val branchMatches = !state.branchOnly || item.hasConditionalBranch
            queryMatches && trackedMatches && branchMatches
        }
    }

    private fun searchableText(item: ProcedureItemUi): List<String> =
        if (item.searchKeywords.isNotEmpty()) {
            item.searchKeywords
        } else {
            buildList {
                add(item.id)
                add(item.title)
                item.summary?.let(::add)
                item.officeHours?.let(::add)
                item.contacts.forEach { contact ->
                    add(contact.value)
                    contact.label?.let(::add)
                }
                item.materials.forEach { material ->
                    add(material.name)
                    material.sourceNote?.let(::add)
                }
                item.steps.forEach { step ->
                    add(step.title)
                    add(step.instruction)
                }
            }
        }

    private fun procedureSearchKeywords(item: DisDatapackItem.ProcedureGuide): List<String> = buildList {
        add(item.id)
        add(item.title)
        guidePackage.metadataFor(item.id).sources.forEach { add(it.title) }
        item.placeRef?.let { add(ProcedureMapTargetResolver.resolve(it).label) }
        item.summary?.let(::add)
        item.officeHours?.let(::add)
        item.contacts.forEach { contact ->
            add(contact.value)
            contact.label?.let(::add)
        }
        item.materials.forEach { material ->
            add(material.name)
            material.note?.let(::add)
        }
        item.steps.forEach { step ->
            add(step.title)
            add(step.instruction)
            step.placeRef?.let { add(ProcedureMapTargetResolver.resolve(it).label) }
            step.placeRef?.let(::add)
        }
        item.questions.forEach { question ->
            add(question.question)
            question.options.forEach { option ->
                add(option.label)
                add(option.value)
            }
        }
    }

    private fun emit(effect: ProceduresUiEffect) {
        scope.launch { _effects.emit(effect) }
    }

    private fun showNotice(message: String) {
        _uiState.update { it.copy(notice = message) }
    }

    private fun Throwable.userFacingMessage(): String = when (this) {
        is GuideOperationException -> message ?: "办事流程操作被拒绝"
        else -> message ?: "办事流程导航操作失败"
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
        private val DATE_TIME_SHAPE = Regex("^\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}$")
        private val INPUT_PARSER: DateTimeFormatter =
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm", Locale.ROOT).withResolverStyle(ResolverStyle.STRICT)

        fun factory(
            accountScope: SchoolAccountScope,
            guidePackage: GuidePackage?,
            flowRunner: FlowRunner,
            progressStore: GuideProgressStore,
            zone: ZoneId,
            clock: Clock = Clock.systemUTC()
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(ProceduresViewModel::class.java))
                return ProceduresViewModel(accountScope, guidePackage, flowRunner, progressStore, zone, clock) as T
            }
        }
    }
}
