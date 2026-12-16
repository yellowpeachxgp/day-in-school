package cn.edu.haut.campus.feature.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import cn.edu.haut.campus.core.inbox.ApplyPreviewField
import cn.edu.haut.campus.core.inbox.InboxProposalStatus
import cn.edu.haut.campus.core.inbox.ProposalGeneration
import cn.edu.haut.campus.core.inbox.android.InboxAiPreparation
import cn.edu.haut.campus.core.inbox.android.InboxConfirmation
import cn.edu.haut.campus.core.inbox.android.InboxIngestOutcome
import cn.edu.haut.campus.core.inbox.android.InboxIngestService
import cn.edu.haut.campus.core.inbox.android.InboxProposalView
import cn.edu.haut.campus.core.inbox.android.InboxRuntime
import cn.edu.haut.campus.core.inbox.android.RoomInboxStore
import cn.edu.haut.campus.core.vault.StoredBlob
import cn.edu.haut.campus.feature.inbox.state.InboxAiPreviewUi
import cn.edu.haut.campus.feature.inbox.state.InboxAiProgress
import cn.edu.haut.campus.feature.inbox.state.InboxDetailUiModel
import cn.edu.haut.campus.feature.inbox.state.InboxItemUiModel
import cn.edu.haut.campus.feature.inbox.state.InboxOriginalUiModel
import cn.edu.haut.campus.feature.inbox.state.InboxProposalUiModel
import cn.edu.haut.campus.feature.inbox.state.InboxScreenStatus
import cn.edu.haut.campus.feature.inbox.state.InboxUiAction
import cn.edu.haut.campus.feature.inbox.state.InboxUiEffect
import cn.edu.haut.campus.feature.inbox.state.InboxUiState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 收件箱骨架 UI 状态 holder；只操作当前账号已绑定的 InboxRuntime，不跨 Profile 读取。 */
class InboxViewModel(
    private val runtime: InboxRuntime
) : ViewModel() {
    private class Access(val generation: Long, val scope: CoroutineScope)

    private val store: RoomInboxStore = runtime.store
    private val mutableState = MutableStateFlow(InboxUiState())
    val uiState: StateFlow<InboxUiState> = mutableState.asStateFlow()
    private val mutableEffects = MutableSharedFlow<InboxUiEffect>(extraBufferCapacity = 16)
    val effects = mutableEffects.asSharedFlow()
    @Volatile private var access: Access? = null
    private var itemsJob: Job? = null
    private var detailJob: Job? = null
    private var proposalsJob: Job? = null
    private var originalJob: Job? = null
    private var aiJob: Job? = null
    private var review: InboxAiPreparation.Ready? = null
    private val edits = MutableStateFlow<Map<String, Map<String, String>>>(emptyMap())
    private val dateTimeLabel = DateTimeFormatter.ofPattern("MM-dd HH:mm")

    init {
        viewModelScope.launch {
            runtime.observeConfiguredAccess().catch { emit(null) }.collect { generation ->
                if (generation != null && runtime.isCurrent(generation)) {
                    revokeAccess(InboxUiState())
                    val parent = viewModelScope.coroutineContext
                    val grant = Access(generation, CoroutineScope(parent + SupervisorJob(parent[Job])))
                    access = grant
                    observeItems(grant)
                } else {
                    revokeAccess()
                }
            }
        }
    }

    private fun isCurrent(grant: Access): Boolean =
        access === grant && runtime.isCurrent(grant.generation)

    private fun revokeAccess(nextState: InboxUiState = unavailableState) {
        val previous = access
        access = null
        clearAi()
        previous?.scope?.cancel()
        itemsJob = null
        detailJob = null
        proposalsJob = null
        originalJob = null
        edits.value = emptyMap()
        mutableState.value = nextState
    }

    override fun onCleared() {
        revokeAccess()
        super.onCleared()
    }

    /** 避免 Compose 在撤权与收集新状态之间继续显示已物化的数据。 */
    internal fun stateForDisplay(state: InboxUiState, wipeGeneration: Long): InboxUiState =
        if (state === mutableState.value &&
            (state.loading || access?.let { it.generation == wipeGeneration && isCurrent(it) } == true)
        ) state else unavailableState

    internal fun canUseStudySource(generation: Long): Boolean =
        access?.let { it.generation == generation && isCurrent(it) } == true

    internal fun canReadOriginal(original: StoredBlob?): Boolean =
        original != null && original.ref.scope == runtime.scope &&
            access?.let(::isCurrent) == true && mutableState.value.detail?.openOriginal === original

    /** 同一授权内的重试与详情切换也会取消旧任务；迟到结果不能更新新页面。 */
    private suspend fun publish(grant: Access, transform: (InboxUiState) -> InboxUiState): Boolean {
        currentCoroutineContext().ensureActive()
        if (!isCurrent(grant)) return false
        return runtime.withCurrentSession(grant.generation) {
            currentCoroutineContext().ensureActive()
            if (!isCurrent(grant)) return@withCurrentSession false
            mutableState.update(transform)
            true
        } == true
    }

    private fun observeItems(grant: Access) {
        itemsJob?.cancel()
        itemsJob = grant.scope.launch {
            try {
                runtime.observeItems(grant.generation).collectLatest { rows ->
                    if (rows == null) return@collectLatest
                    val models = rows.map { row ->
                        val proposals = try {
                            runtime.readProposals(row.id, grant.generation)
                        } catch (error: CancellationException) {
                            throw error
                        } catch (_: Exception) {
                            emptyList()
                        } ?: return@collectLatest
                        val pending = proposals.count { it.status == InboxProposalStatus.PENDING }
                        InboxItemUiModel(
                            id = row.id,
                            statusName = row.status,
                            previewText = row.extractedTextPreview?.take(80) ?: "（无抽取文本）",
                            originLabel = originLabel(row.origin),
                            receivedAtLabel = Instant.ofEpochMilli(row.receivedAtEpochMs)
                                .atZone(ZoneId.systemDefault()).toLocalDateTime().format(dateTimeLabel),
                            proposalCount = proposals.size,
                            pendingCount = pending,
                            referenceDateMissing = "MISSING_REFERENCE_DATE" in parseIssueKinds(row.parserError),
                            parseFailed = row.status == "PARSE_FAILED",
                            parserErrorKind = row.parserError
                        )
                    }
                    publish(grant) {
                        it.copy(
                            loading = false,
                            status = if (models.isEmpty()) InboxScreenStatus.EMPTY else InboxScreenStatus.CONTENT,
                            statusDetail = null,
                            statusRetryable = false,
                            items = models,
                            error = null
                        )
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                publish(grant) {
                    it.copy(
                        loading = false,
                        status = InboxScreenStatus.ERROR_RETRYABLE,
                        statusDetail = "收件箱读取失败，可重试",
                        statusRetryable = true
                    )
                }
            }
        }
    }

    fun dispatch(action: InboxUiAction) {
        if (action == InboxUiAction.Back) {
            emit(InboxUiEffect.NavigateBack)
            return
        }
        val grant = access?.takeIf(::isCurrent) ?: return
        when (action) {
            InboxUiAction.Back -> Unit
            InboxUiAction.BackToList -> backToList()
            InboxUiAction.Retry -> observeItems(grant)
            InboxUiAction.ClearMessage -> mutableState.update { it.copy(message = null, error = null) }
            is InboxUiAction.SelectTab -> mutableState.update { it.copy(tab = action.tab) }
            is InboxUiAction.OpenItem -> openItem(grant, action.itemId)
            is InboxUiAction.OpenOriginal -> openOriginal(grant, action.blobId)
            InboxUiAction.PreviewAi -> previewAi(grant)
            is InboxUiAction.SendAi -> sendAi(grant, action.preview)
            is InboxUiAction.CancelAi -> cancelAi(action.preview)
            is InboxUiAction.WithdrawAi -> withdrawAi(grant, action.proposalId)
            InboxUiAction.RetryOriginal -> retryOriginal(grant)
            InboxUiAction.CloseOriginal -> closeOriginal()
            is InboxUiAction.UpdateReferenceDateEdit -> updateReferenceDateEdit(action.text)
            InboxUiAction.ReparseWithReferenceDate -> reparse(grant)
            is InboxUiAction.UpdateEdit -> updateEdit(action.proposalId, action.fieldKey, action.value)
            is InboxUiAction.ConfirmProposal -> confirm(grant, action.proposalId, action.confirmation)
            is InboxUiAction.IgnoreProposal -> ignoreProposal(grant, action.proposalId)
            InboxUiAction.IgnoreItem -> ignoreItem(grant)
        }
    }

    private fun emit(effect: InboxUiEffect) {
        viewModelScope.launch { mutableEffects.emit(effect) }
    }

    private fun backToList() {
        clearAi()
        originalJob?.cancel()
        detailJob?.cancel()
        proposalsJob?.cancel()
        mutableState.update { it.copy(detail = null) }
    }

    private fun openItem(grant: Access, itemId: String) {
        if (mutableState.value.items.none { it.id == itemId }) return
        clearAi()
        originalJob?.cancel()
        detailJob?.cancel()
        proposalsJob?.cancel()
        edits.value = emptyMap()
        mutableState.update {
            it.copy(
                detail = InboxDetailUiModel(
                    itemId = itemId,
                    extractedText = "",
                    originals = emptyList(),
                    referenceDateIso = null,
                    referenceDateEdit = "",
                    parseIssueKinds = emptyList(),
                    proposals = emptyList(),
                    loading = true
                )
            )
        }
        detailJob = grant.scope.launch {
            val item = runtime.readItem(itemId, grant.generation)
            if (item == null) {
                publish(grant) { it.copy(detail = null, message = "条目不存在或已被清理") }
                return@launch
            }
            val extracted = runtime.extractionForItem(itemId, grant.generation)
            val refs = runtime.originalsForItem(itemId, grant.generation)
            val originals = refs.map {
                InboxOriginalUiModel(it.blobId, mimeLabel(it.mimeType))
            }
            val issueKinds = parseIssueKinds(item.parserError)
            val published = publish(grant) { state ->
                state.detail?.takeIf { it.itemId == itemId }?.let { detail ->
                    state.copy(
                        detail = detail.copy(
                            extractedText = extracted?.plainText.orEmpty(),
                            sourceLines = extracted?.lines.orEmpty(),
                            offerAi = !extracted?.plainText.isNullOrBlank() &&
                                (item.status == "PENDING" || item.status == "PARSE_FAILED"),
                            canRetryOriginal = item.status == "PARSE_FAILED" && refs.any {
                                it.mimeType == "application/pdf" || it.mimeType.startsWith("image/")
                            },
                            originals = originals,
                            referenceDateIso = item.referenceDateIso,
                            referenceDateEdit = item.referenceDateIso ?: "",
                            parseIssueKinds = issueKinds,
                            loading = false
                        )
                    )
                } ?: state
            }
            if (published) observeProposals(grant, itemId)
        }
    }

    private fun clearAi() {
        aiJob?.cancel()
        aiJob = null
        review?.discard()
        review = null
    }

    private fun cancelAi(preview: InboxAiPreviewUi) {
        if (mutableState.value.detail?.aiPreview !== preview) return
        clearAi()
        mutableState.update { it.copy(detail = it.detail?.copy(aiPreview = null, aiFeedback = "已取消，未发送通知")) }
    }

    private fun previewAi(grant: Access) {
        val detail = mutableState.value.detail?.takeIf { it.canPreviewAi } ?: return
        if (detail.referenceDateEdit.trim() != detail.referenceDateIso.orEmpty()) {
            mutableState.update { it.copy(detail = detail.copy(aiFeedback = "日期已修改，请先按新日期重新解析")) }
            return
        }
        clearAi()
        mutableState.update { it.copy(detail = detail.copy(aiProgress = InboxAiProgress.PREPARING, aiFeedback = null)) }
        aiJob = grant.scope.launch {
            val result = try {
                runtime.noticeAi.preview(detail.itemId, grant.generation)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                InboxAiPreparation.Unavailable("无法生成 AI 预览，请检查服务设置。仍可手动核对本机候选。")
            }
            currentCoroutineContext().ensureActive()
            if (!isCurrent(grant) || mutableState.value.detail?.itemId != detail.itemId) return@launch
            val ready = result as? InboxAiPreparation.Ready
            val preview = ready?.let { InboxAiPreviewUi(it.host, it.model, it.messages) }
            review = ready
            publish(grant) { state ->
                val current = state.detail?.takeIf { it.itemId == detail.itemId } ?: return@publish state
                state.copy(
                    detail = current.copy(
                        aiPreview = preview,
                        aiProgress = null,
                        aiFeedback = (result as? InboxAiPreparation.Unavailable)?.explanation
                    )
                )
            }
        }
    }

    private fun sendAi(grant: Access, preview: InboxAiPreviewUi) {
        val detail = mutableState.value.detail?.takeIf { it.aiPreview === preview } ?: return
        val ready = review ?: return
        review = null
        mutableState.update {
            it.copy(detail = detail.copy(aiPreview = null, aiProgress = InboxAiProgress.SENDING))
        }
        aiJob = grant.scope.launch {
            val message = try {
                runtime.noticeAi.sendConfirmed(ready)
            } catch (_: CancellationException) {
                currentCoroutineContext().ensureActive()
                "本次解析已中断，请核对服务设置后重新预览。"
            } catch (_: Exception) {
                "AI 解析未完成，请手动核对原文和本机候选。"
            }
            publish(grant) { state ->
                val current = state.detail?.takeIf { it.itemId == detail.itemId } ?: return@publish state
                state.copy(detail = current.copy(aiProgress = null, aiFeedback = message))
            }
        }
    }

    private fun withdrawAi(grant: Access, proposalId: String) {
        val detail = mutableState.value.detail ?: return
        val model = detail.proposals.singleOrNull { it.proposalId == proposalId } ?: return
        if (!model.pending || !model.modelGenerated || model.applying) return
        grant.scope.launch {
            val removed = try {
                runtime.noticeAi.withdraw(detail.itemId, proposalId, grant.generation)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            publish(grant) { state ->
                val current = state.detail?.takeIf { it.itemId == detail.itemId } ?: return@publish state
                state.copy(detail = current.copy(
                    aiFeedback = if (removed) "已撤销 AI 候选" else "候选已变化，请重新核对"
                ))
            }
        }
    }

    private fun retryOriginal(grant: Access) {
        val detail = mutableState.value.detail ?: return
        if (detail.aiProgress != null || !detail.canRetryOriginal || detail.retryingOriginal || detail.reparseInFlight ||
            detail.proposals.isNotEmpty()
        ) return
        mutableState.update { it.copy(detail = detail.copy(retryingOriginal = true)) }
        detailJob?.cancel()
        detailJob = grant.scope.launch {
            val result = try {
                runtime.ingest.retryOriginal(detail.itemId, grant.generation)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                InboxIngestOutcome.Rejected("retry-failed")
            }
            val message = when (result) {
                is InboxIngestOutcome.Created -> "已重新识别，请核对候选"
                is InboxIngestOutcome.ParseFailed -> when (result.reasonKind) {
                    "date-basis-missing" -> "已识别文字，请补充原消息日期"
                    "extraction-empty" -> "未找到文字，请检查原件是否清晰"
                    "extraction-failed" -> "识别失败，请检查原件或稍后重试"
                    else -> "已识别文字，请核对原文和日期"
                }
                else -> "原件不可用或通知已变化，请重新核对"
            }
            val published = publish(grant) { it.copy(message = message) }
            if (published && mutableState.value.detail?.itemId == detail.itemId) openItem(grant, detail.itemId)
        }
    }

    private fun openOriginal(grant: Access, blobId: String) {
        val itemId = mutableState.value.detail?.itemId ?: return
        originalJob?.cancel()
        originalJob = grant.scope.launch {
            val original = try {
                runtime.openOriginal(itemId, blobId, grant.generation)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
            publish(grant) { state ->
                val detail = state.detail?.takeIf { it.itemId == itemId } ?: return@publish state
                if (original != null) {
                    state.copy(detail = detail.copy(openOriginal = original))
                } else {
                    state.copy(message = "无法读取此原件")
                }
            }
        }
    }

    private fun closeOriginal() {
        originalJob?.cancel()
        mutableState.update { state -> state.copy(detail = state.detail?.copy(openOriginal = null)) }
    }

    private fun observeProposals(grant: Access, itemId: String) {
        proposalsJob?.cancel()
        proposalsJob = grant.scope.launch {
            combine(runtime.observeProposals(itemId, grant.generation), edits) { views, edits -> views to edits }
                .collectLatest { (views, input) ->
                    if (views == null) return@collectLatest
                    val models = views.map {
                        runtime.withCurrentSession(grant.generation) { toUiModel(it, input[it.entity.id].orEmpty()) }
                            ?: return@collectLatest
                    }
                    if (edits.value != input) return@collectLatest
                    publish(grant) { state ->
                        val detail = state.detail?.takeIf { it.itemId == itemId } ?: return@publish state
                        val merged = models.map { model ->
                            val previous = detail.proposals.firstOrNull { it.proposalId == model.proposalId }
                            model.copy(applying = model.pending && previous?.applying == true)
                        }
                        state.copy(detail = detail.copy(proposals = merged))
                    }
                }
        }
    }

    private suspend fun toUiModel(view: InboxProposalView, editValues: Map<String, String>): InboxProposalUiModel =
        toInboxProposalUiModel(
            view = view,
            editValues = editValues,
            previousFields = mutableState.value.detail?.proposals
                ?.firstOrNull { it.proposalId == view.entity.id }
                ?.fields,
            previewForProposal = runtime.applier::previewForProposal
        )

    private fun updateReferenceDateEdit(text: String) {
        if (mutableState.value.detail?.aiProgress != null) return
        mutableState.update { state ->
            state.detail?.let { state.copy(detail = it.copy(referenceDateEdit = text.take(10), aiFeedback = null)) } ?: state
        }
    }

    private fun reparse(grant: Access) {
        val detail = mutableState.value.detail ?: return
        val raw = detail.referenceDateEdit.trim()
        val date = runCatching { LocalDate.parse(raw) }.getOrNull()
        if (detail.aiProgress != null || detail.retryingOriginal || detail.reparseInFlight || detail.proposals.any { it.applying }) return
        if (date == null) {
            mutableState.update { it.copy(message = "参考日期格式应为 yyyy-MM-dd") }
            return
        }
        mutableState.update { state ->
            state.detail?.let { state.copy(detail = it.copy(reparseInFlight = true)) } ?: state
        }
        grant.scope.launch {
            val outcome = try {
                runtime.ingest.reparse(detail.itemId, date, grant.generation)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                InboxIngestOutcome.Rejected("reparse-crash")
            }
            val item = runtime.readItem(detail.itemId, grant.generation)
            val message = when (outcome) {
                is InboxIngestOutcome.Created -> "已按新参考日期重新解析，生成 " + outcome.proposalCount + " 条候选"
                is InboxIngestOutcome.ParseFailed -> "重新解析未得到可执行候选；请核对原文或日期"
                is InboxIngestOutcome.Duplicate -> "内容重复"
                is InboxIngestOutcome.Rejected -> when (outcome.reasonKind) {
                    "item-final" -> "通知已经应用或忽略"
                    "session-changed" -> "身份已切换，本次重解析已取消"
                    else -> "无法重新解析，请检查原文是否可读"
                }
            }
            publish(grant) { state ->
                state.detail?.takeIf { it.itemId == detail.itemId }?.let {
                    state.copy(
                        detail = it.copy(
                            reparseInFlight = false,
                            referenceDateIso = item?.referenceDateIso,
                            parseIssueKinds = parseIssueKinds(item?.parserError)
                        ),
                        message = message
                    )
                } ?: state.copy(message = message)
            }
        }
    }

    private fun updateEdit(proposalId: String, fieldKey: String, value: String) {
        val detail = mutableState.value.detail ?: return
        val model = detail.proposals.firstOrNull { it.proposalId == proposalId } ?: return
        val input = value.take(200)
        if (model.applying || model.editValues[fieldKey] == input) return
        val updated = model.editValues + (fieldKey to input)
        updateProposal(proposalId) {
            it.copy(editValues = updated, confirmation = null, previewUpdating = true, applyError = null)
        }
        edits.value = edits.value + (proposalId to updated)
    }

    private fun confirm(grant: Access, proposalId: String, confirmation: InboxConfirmation?) {
        val detail = mutableState.value.detail ?: return
        val model = detail.proposals.firstOrNull { it.proposalId == proposalId } ?: return
        if (confirmation == null || model.confirmation !== confirmation ||
            !model.pending || !model.applicable || model.applying || detail.reparseInFlight
        ) return
        updateProposal(proposalId) { it.copy(applying = true, applyError = null) }
        grant.scope.launch {
            val result = runtime.applier.applyConfirmed(confirmation, grant.generation)
            if (result.applied) {
                publish(grant) { it.copy(message = "已应用到课表或日程") }
                finishApplying(grant, proposalId, null)
            } else {
                val message = when (result.errorKind) {
                    "preview-changed", "proposal-changed" -> "资料已变化，请核对重新生成的预览"
                    "session-changed" -> "身份已切换，本次确认已取消"
                    else -> "应用失败，请核对候选后重试"
                }
                val published = finishApplying(grant, proposalId, message)
                if (published && (result.errorKind == "preview-changed" || result.errorKind == "proposal-changed")) {
                    if (mutableState.value.detail?.itemId == detail.itemId) {
                        updateProposal(proposalId) { it.copy(confirmation = null, previewUpdating = true) }
                        observeProposals(grant, detail.itemId)
                    }
                }
            }
        }
    }

    private fun updateProposal(proposalId: String, transform: (InboxProposalUiModel) -> InboxProposalUiModel) {
        mutableState.update { state ->
            val detail = state.detail ?: return@update state
            val proposals = detail.proposals.map { if (it.proposalId == proposalId) transform(it) else it }
            state.copy(detail = detail.copy(proposals = proposals))
        }
    }

    private suspend fun finishApplying(grant: Access, proposalId: String, error: String?): Boolean =
        publish(grant) { state ->
            state.detail?.let { d ->
                state.copy(
                    detail = d.copy(
                        proposals = d.proposals.map {
                            if (it.proposalId == proposalId) it.copy(applying = false, applyError = error) else it
                        }
                    ),
                    message = if (error != null && state.message == null) error else state.message
                )
            } ?: state
        }

    private fun ignoreProposal(grant: Access, proposalId: String) {
        val detail = mutableState.value.detail ?: return
        grant.scope.launch {
            runtime.withCurrentSession(grant.generation) {
                store.ignoreProposal(detail.itemId, proposalId, Instant.now())
            } ?: return@launch
            publish(grant) { it.copy(message = "已忽略该候选") }
        }
    }

    private fun ignoreItem(grant: Access) {
        val detail = mutableState.value.detail ?: return
        grant.scope.launch {
            runtime.withCurrentSession(grant.generation) {
                store.ignoreItem(detail.itemId, Instant.now())
            } ?: return@launch
            val published = publish(grant) { it.copy(message = "整条通知已忽略") }
            if (published && mutableState.value.detail?.itemId == detail.itemId) backToList()
        }
    }

    private fun parseIssueKinds(parserError: String?): List<String> {
        if (parserError.isNullOrBlank()) return emptyList()
        return runCatching {
            InboxIngestService.decodeStringList(parserError.substringAfter(':', parserError))
        }.getOrDefault(emptyList())
    }

    private fun originLabel(origin: String): String = when (origin) {
        "SHARE_SHEET" -> "分享"
        "CLIPBOARD" -> "剪贴板"
        "URL" -> "链接"
        "PLUGIN" -> "插件"
        else -> origin
    }

    private fun mimeLabel(mime: String): String = when {
        mime == "application/pdf" -> "PDF 原件"
        mime.startsWith("image/") -> "图片原件"
        mime == "text/plain" -> "文本原件"
        else -> mime
    }

    companion object {
        private val unavailableState = InboxUiState(
            loading = false,
            status = InboxScreenStatus.ERROR_NON_RETRYABLE,
            statusDetail = "当前身份尚未就绪，暂时无法打开收件箱"
        )

        fun factory(runtime: InboxRuntime): ViewModelProvider.Factory {
            return object : ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    return InboxViewModel(runtime) as T
                }
            }
        }
    }
}

/** 将已解码候选视图与预览映射为只读 UI 模型，完整透传原文 sourceSpans。 */
internal suspend fun toInboxProposalUiModel(
    view: InboxProposalView,
    editValues: Map<String, String>,
    previousFields: List<ApplyPreviewField>? = null,
    previewForProposal: suspend (InboxProposalView, Map<String, String>) -> InboxConfirmation?
): InboxProposalUiModel {
    val pending = view.status == InboxProposalStatus.PENDING
    var issue: String? = null
    val confirmation = if (pending) try {
        previewForProposal(view, editValues)
    } catch (error: CancellationException) {
        throw error
    } catch (error: IllegalArgumentException) {
        issue = error.message ?: "请核对修正内容"
        null
    } catch (_: Exception) {
        issue = "预览已变化，请重新打开候选"
        null
    } else null
    val preview = confirmation?.preview
    val fields = preview?.fields ?: if (pending && editValues.isNotEmpty()) {
        previousFields?.map { it.copy(after = "（待修正）") }.orEmpty()
    } else {
        emptyList()
    }
    return InboxProposalUiModel(
        proposalId = view.entity.id,
        kindLabel = preview?.kindLabel ?: proposalKindLabel(view),
        title = preview?.title ?: proposalTitle(view),
        statusName = view.status.name,
        fields = fields,
        warnings = preview?.warnings.orEmpty(),
        blockingIssues = preview?.blockingIssues ?: listOfNotNull(issue),
        duplicateNotice = preview?.duplicateAppliedRefs?.isNotEmpty() == true,
        editValues = editValues,
        confirmation = confirmation,
        sourceSpans = view.sourceSpans,
        modelGenerated = view.action.generation == ProposalGeneration.MODEL_GENERATED
    )
}

private fun proposalKindLabel(view: InboxProposalView): String = when (view.action) {
    is cn.edu.haut.campus.core.inbox.ProposedAction.CreateEvent -> "新建日程"
    is cn.edu.haut.campus.core.inbox.ProposedAction.CreateTask -> "新建待办"
    is cn.edu.haut.campus.core.inbox.ProposedAction.ModifyCourseOccurrence -> "改课"
    is cn.edu.haut.campus.core.inbox.ProposedAction.UpdateExisting -> "更新已有事项"
}

private fun proposalTitle(view: InboxProposalView): String = when (val action = view.action) {
    is cn.edu.haut.campus.core.inbox.ProposedAction.CreateEvent -> action.draft.title
    is cn.edu.haut.campus.core.inbox.ProposedAction.CreateTask -> action.title
    is cn.edu.haut.campus.core.inbox.ProposedAction.ModifyCourseOccurrence -> action.courseRef.id + " " + action.date
    is cn.edu.haut.campus.core.inbox.ProposedAction.UpdateExisting -> "更新 " + action.target.id
}
