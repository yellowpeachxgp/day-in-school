package cn.edu.haut.campus.feature.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import cn.edu.haut.campus.core.inbox.InboxProposalStatus
import cn.edu.haut.campus.core.inbox.android.InboxConfirmation
import cn.edu.haut.campus.core.inbox.android.InboxIngestOutcome
import cn.edu.haut.campus.core.inbox.android.InboxIngestService
import cn.edu.haut.campus.core.inbox.android.InboxProposalView
import cn.edu.haut.campus.core.inbox.android.InboxRuntime
import cn.edu.haut.campus.core.inbox.android.RoomInboxStore
import cn.edu.haut.campus.feature.inbox.state.InboxDetailUiModel
import cn.edu.haut.campus.feature.inbox.state.InboxItemUiModel
import cn.edu.haut.campus.feature.inbox.state.InboxOriginalUiModel
import cn.edu.haut.campus.feature.inbox.state.InboxProposalUiModel
import cn.edu.haut.campus.feature.inbox.state.InboxScreenStatus
import cn.edu.haut.campus.feature.inbox.state.InboxTab
import cn.edu.haut.campus.feature.inbox.state.InboxUiAction
import cn.edu.haut.campus.feature.inbox.state.InboxUiEffect
import cn.edu.haut.campus.feature.inbox.state.InboxUiState
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 收件箱骨架 UI 状态 holder；只操作当前账号已绑定的 InboxRuntime，不跨 Profile 读取。 */
class InboxViewModel(
    private val runtime: InboxRuntime
) : ViewModel() {
    private val store: RoomInboxStore = runtime.store
    private val mutableState = MutableStateFlow(InboxUiState())
    val uiState: StateFlow<InboxUiState> = mutableState.asStateFlow()
    private val mutableEffects = MutableSharedFlow<InboxUiEffect>(extraBufferCapacity = 16)
    val effects = mutableEffects.asSharedFlow()
    private var itemsJob: Job? = null
    private var detailJob: Job? = null
    private var proposalsJob: Job? = null
    private var originalJob: Job? = null
    private val edits = MutableStateFlow<Map<String, Map<String, String>>>(emptyMap())
    private val dateTimeLabel = DateTimeFormatter.ofPattern("MM-dd HH:mm")

    init {
        observeItems()
    }

    private fun observeItems() {
        itemsJob?.cancel()
        itemsJob = viewModelScope.launch {
            runCatching {
                store.observeItems().collect { rows ->
                    val models = rows.map { row ->
                        val proposals = runCatching { store.getProposals(row.id) }.getOrDefault(emptyList())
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
                    mutableState.update {
                        it.copy(
                            loading = false,
                            status = if (models.isEmpty()) InboxScreenStatus.EMPTY else InboxScreenStatus.CONTENT,
                            statusDetail = null,
                            items = models,
                            error = null
                        )
                    }
                }
            }.onFailure { error ->
                if (error is CancellationException) throw error
                mutableState.update {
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
        when (action) {
            InboxUiAction.Back -> emit(InboxUiEffect.NavigateBack)
            InboxUiAction.BackToList -> backToList()
            InboxUiAction.Retry -> observeItems()
            InboxUiAction.ClearMessage -> mutableState.update { it.copy(message = null, error = null) }
            is InboxUiAction.SelectTab -> mutableState.update { it.copy(tab = action.tab) }
            is InboxUiAction.OpenItem -> openItem(action.itemId)
            is InboxUiAction.OpenOriginal -> openOriginal(action.blobId)
            InboxUiAction.CloseOriginal -> closeOriginal()
            is InboxUiAction.UpdateReferenceDateEdit -> updateReferenceDateEdit(action.text)
            InboxUiAction.ReparseWithReferenceDate -> reparse()
            is InboxUiAction.UpdateEdit -> updateEdit(action.proposalId, action.fieldKey, action.value)
            is InboxUiAction.ConfirmProposal -> confirm(action.proposalId, action.confirmation)
            is InboxUiAction.IgnoreProposal -> ignoreProposal(action.proposalId)
            InboxUiAction.IgnoreItem -> ignoreItem()
        }
    }

    private fun emit(effect: InboxUiEffect) {
        viewModelScope.launch { mutableEffects.emit(effect) }
    }

    private fun backToList() {
        originalJob?.cancel()
        detailJob?.cancel()
        proposalsJob?.cancel()
        mutableState.update { it.copy(detail = null) }
    }

    private fun openItem(itemId: String) {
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
        detailJob = viewModelScope.launch {
            val item = store.getItem(itemId)
            if (item == null) {
                mutableState.update { it.copy(detail = null, message = "条目不存在或已被清理") }
                return@launch
            }
            val extracted = runtime.extractedTextForItem(itemId) ?: ""
            val originals = runtime.originalsForItem(itemId).map {
                InboxOriginalUiModel(it.blobId, mimeLabel(it.mimeType))
            }
            val issueKinds = parseIssueKinds(item.parserError)
            mutableState.update { state ->
                state.detail?.let { detail ->
                    state.copy(
                        detail = detail.copy(
                            extractedText = extracted,
                            originals = originals,
                            referenceDateIso = item.referenceDateIso,
                            referenceDateEdit = item.referenceDateIso ?: "",
                            parseIssueKinds = issueKinds,
                            loading = false
                        )
                    )
                } ?: state
            }
            observeProposals(itemId)
        }
    }

    private fun openOriginal(blobId: String) {
        val itemId = mutableState.value.detail?.itemId ?: return
        originalJob?.cancel()
        originalJob = viewModelScope.launch {
            val original = try {
                runtime.openOriginal(itemId, blobId)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }
            mutableState.update { state ->
                val detail = state.detail?.takeIf { it.itemId == itemId } ?: return@update state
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

    private fun observeProposals(itemId: String) {
        proposalsJob?.cancel()
        proposalsJob = viewModelScope.launch {
            combine(store.observeProposals(itemId), edits) { views, edits -> views to edits }
                .collectLatest { (views, input) ->
                    val models = views.map { toUiModel(it, input[it.entity.id].orEmpty()) }
                    if (edits.value != input) return@collectLatest
                    mutableState.update { state ->
                        val detail = state.detail?.takeIf { it.itemId == itemId } ?: return@update state
                        val merged = models.map { model ->
                            val previous = detail.proposals.firstOrNull { it.proposalId == model.proposalId }
                            model.copy(applying = model.pending && previous?.applying == true)
                        }
                        state.copy(detail = detail.copy(proposals = merged))
                    }
                }
        }
    }

    private suspend fun toUiModel(view: InboxProposalView, editValues: Map<String, String>): InboxProposalUiModel {
        val pending = view.status == InboxProposalStatus.PENDING
        var issue: String? = null
        val confirmation = if (pending) try {
            runtime.applier.previewForProposal(view, editValues)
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
            mutableState.value.detail?.proposals?.firstOrNull { it.proposalId == view.entity.id }
                ?.fields?.map { it.copy(after = "（待修正）") }.orEmpty()
        } else {
            emptyList()
        }
        return InboxProposalUiModel(
            proposalId = view.entity.id,
            kindLabel = preview?.kindLabel ?: kindLabelOf(view),
            title = preview?.title ?: titleOf(view),
            statusName = view.status.name,
            fields = fields,
            warnings = preview?.warnings.orEmpty(),
            blockingIssues = preview?.blockingIssues ?: listOfNotNull(issue),
            duplicateNotice = preview?.duplicateAppliedRefs?.isNotEmpty() == true,
            editValues = editValues,
            confirmation = confirmation
        )
    }

    private fun updateReferenceDateEdit(text: String) {
        mutableState.update { state ->
            state.detail?.let { state.copy(detail = it.copy(referenceDateEdit = text.take(10))) } ?: state
        }
    }

    private fun reparse() {
        val detail = mutableState.value.detail ?: return
        val raw = detail.referenceDateEdit.trim()
        val date = runCatching { LocalDate.parse(raw) }.getOrNull()
        if (detail.reparseInFlight || detail.proposals.any { it.applying }) return
        if (date == null) {
            mutableState.update { it.copy(message = "参考日期格式应为 yyyy-MM-dd") }
            return
        }
        mutableState.update { state ->
            state.detail?.let { state.copy(detail = it.copy(reparseInFlight = true)) } ?: state
        }
        viewModelScope.launch {
            val outcome = try {
                runtime.ingest.reparse(detail.itemId, date)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                InboxIngestOutcome.Rejected("reparse-crash")
            }
            val item = store.getItem(detail.itemId)
            val message = when (outcome) {
                is InboxIngestOutcome.Created -> "已按新参考日期重新解析，生成 " + outcome.proposalCount + " 条候选"
                is InboxIngestOutcome.ParseFailed -> "重新解析未得到可执行候选；请核对原文或日期"
                is InboxIngestOutcome.Duplicate -> "内容重复"
                is InboxIngestOutcome.Rejected -> when (outcome.reasonKind) {
                    "item-final" -> "通知已经应用或忽略"
                    "session-changed" -> "身份已切换，本次重解析已取消"
                    else -> "无法重新解析：" + outcome.reasonKind
                }
            }
            mutableState.update { state ->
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

    private fun confirm(proposalId: String, confirmation: InboxConfirmation?) {
        val detail = mutableState.value.detail ?: return
        val model = detail.proposals.firstOrNull { it.proposalId == proposalId } ?: return
        if (confirmation == null || model.confirmation !== confirmation ||
            !model.pending || !model.applicable || model.applying || detail.reparseInFlight
        ) return
        updateProposal(proposalId) { it.copy(applying = true, applyError = null) }
        viewModelScope.launch {
            val result = runtime.applier.applyConfirmed(confirmation)
            if (result.applied) {
                mutableState.update { it.copy(message = "已应用到课表或日程") }
                finishApplying(proposalId, null)
            } else {
                val message = when (result.errorKind) {
                    "preview-changed", "proposal-changed" -> "资料已变化，请核对重新生成的预览"
                    "session-changed" -> "身份已切换，本次确认已取消"
                    else -> "应用失败，请核对候选后重试"
                }
                finishApplying(proposalId, message)
                if (result.errorKind == "preview-changed" || result.errorKind == "proposal-changed") {
                    if (mutableState.value.detail?.itemId == detail.itemId) {
                        updateProposal(proposalId) { it.copy(confirmation = null, previewUpdating = true) }
                        observeProposals(detail.itemId)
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

    private fun finishApplying(proposalId: String, error: String?) {
        mutableState.update { state ->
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
    }

    private fun ignoreProposal(proposalId: String) {
        val detail = mutableState.value.detail ?: return
        viewModelScope.launch {
            runtime.withCurrentSession { store.ignoreProposal(detail.itemId, proposalId, Instant.now()) } ?: return@launch
            mutableState.update { it.copy(message = "已忽略该候选") }
        }
    }

    private fun ignoreItem() {
        val detail = mutableState.value.detail ?: return
        viewModelScope.launch {
            runtime.withCurrentSession { store.ignoreItem(detail.itemId, Instant.now()) } ?: return@launch
            mutableState.update { it.copy(message = "整条通知已忽略") }
            backToList()
        }
    }

    private fun parseIssueKinds(parserError: String?): List<String> {
        if (parserError.isNullOrBlank()) return emptyList()
        return runCatching {
            InboxIngestService.decodeStringList(parserError.substringAfter(':', ""))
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

    private fun kindLabelOf(view: InboxProposalView): String = when (view.action) {
        is cn.edu.haut.campus.core.inbox.ProposedAction.CreateEvent -> "新建日程"
        is cn.edu.haut.campus.core.inbox.ProposedAction.CreateTask -> "新建待办"
        is cn.edu.haut.campus.core.inbox.ProposedAction.ModifyCourseOccurrence -> "改课"
        is cn.edu.haut.campus.core.inbox.ProposedAction.UpdateExisting -> "更新已有事项"
    }

    private fun titleOf(view: InboxProposalView): String = when (val action = view.action) {
        is cn.edu.haut.campus.core.inbox.ProposedAction.CreateEvent -> action.draft.title
        is cn.edu.haut.campus.core.inbox.ProposedAction.CreateTask -> action.title
        is cn.edu.haut.campus.core.inbox.ProposedAction.ModifyCourseOccurrence -> action.courseRef.id + " " + action.date
        is cn.edu.haut.campus.core.inbox.ProposedAction.UpdateExisting -> "更新 " + action.target.id
    }

    companion object {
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
