package cn.edu.haut.campus.feature.inbox

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import cn.edu.haut.campus.core.inbox.InboxActionEditor
import cn.edu.haut.campus.core.inbox.InboxProposalStatus
import cn.edu.haut.campus.core.inbox.android.InboxIngestOutcome
import cn.edu.haut.campus.core.inbox.android.InboxIngestService
import cn.edu.haut.campus.core.inbox.android.InboxProposalView
import cn.edu.haut.campus.core.inbox.android.InboxRuntime
import cn.edu.haut.campus.core.inbox.android.RoomInboxStore
import cn.edu.haut.campus.feature.inbox.state.InboxDetailUiModel
import cn.edu.haut.campus.feature.inbox.state.InboxItemUiModel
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
                            referenceDateMissing = row.referenceDateIso == null,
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
            is InboxUiAction.UpdateReferenceDateEdit -> updateReferenceDateEdit(action.text)
            InboxUiAction.ReparseWithReferenceDate -> reparse()
            is InboxUiAction.UpdateEdit -> updateEdit(action.proposalId, action.fieldKey, action.value)
            is InboxUiAction.ConfirmProposal -> confirm(action.proposalId)
            is InboxUiAction.IgnoreProposal -> ignoreProposal(action.proposalId)
            InboxUiAction.IgnoreItem -> ignoreItem()
        }
    }

    private fun emit(effect: InboxUiEffect) {
        viewModelScope.launch { mutableEffects.emit(effect) }
    }

    private fun backToList() {
        detailJob?.cancel()
        proposalsJob?.cancel()
        mutableState.update { it.copy(detail = null) }
    }

    private fun openItem(itemId: String) {
        detailJob?.cancel()
        mutableState.update {
            it.copy(
                detail = InboxDetailUiModel(
                    itemId = itemId,
                    extractedText = "",
                    originalMimeLabels = emptyList(),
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
            val mimeLabels = runtime.originalMimeTypesForItem(itemId).map { mimeLabel(it) }
            val issueKinds = parseIssueKinds(item.parserError)
            mutableState.update { state ->
                state.detail?.let { detail ->
                    state.copy(
                        detail = detail.copy(
                            extractedText = extracted,
                            originalMimeLabels = mimeLabels,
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

    /** 候选流驱动详情页；PENDING 候选每次进入都重建预览 diff，保证 diff 反映最新课表。 */
    private fun observeProposals(itemId: String) {
        proposalsJob?.cancel()
        proposalsJob = viewModelScope.launch {
            store.observeProposals(itemId).collect { views ->
                val models = views.map { view -> toUiModel(view) }
                mutableState.update { state ->
                    state.detail?.takeIf { it.itemId == itemId }?.let { detail ->
                        // 保留用户正在输入的修正值，不能被流刷新冲掉。
                        val merged = models.map { model ->
                            val existing = detail.proposals.firstOrNull { it.proposalId == model.proposalId }
                            if (existing != null && existing.editValues.isNotEmpty() && model.pending) {
                                model.copy(editValues = existing.editValues)
                            } else {
                                model
                            }
                        }
                        state.copy(detail = detail.copy(proposals = merged))
                    } ?: state
                }
            }
        }
    }

    private suspend fun toUiModel(view: InboxProposalView): InboxProposalUiModel {
        if (view.status != InboxProposalStatus.PENDING) {
            return InboxProposalUiModel(
                proposalId = view.entity.id,
                kindLabel = kindLabelOf(view),
                title = titleOf(view),
                statusName = view.status.name,
                fields = emptyList(),
                warnings = emptyList(),
                blockingIssues = emptyList(),
                duplicateNotice = false,
                editValues = emptyMap()
            )
        }
        val preview = runCatching {
            runtime.applier.previewForProposal(view.entity.id, view.action)
        }.getOrNull()
        return InboxProposalUiModel(
            proposalId = view.entity.id,
            kindLabel = preview?.kindLabel ?: kindLabelOf(view),
            title = preview?.title ?: titleOf(view),
            statusName = view.status.name,
            fields = preview?.fields ?: emptyList(),
            warnings = preview?.warnings ?: emptyList(),
            blockingIssues = preview?.blockingIssues ?: listOf("预览构建失败，已阻止应用"),
            duplicateNotice = preview?.duplicateAppliedRefs?.isNotEmpty() == true,
            editValues = emptyMap()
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
        if (date == null) {
            mutableState.update { it.copy(message = "参考日期格式应为 yyyy-MM-dd") }
            return
        }
        mutableState.update { state ->
            state.detail?.let { state.copy(detail = it.copy(reparseInFlight = true)) } ?: state
        }
        viewModelScope.launch {
            val outcome = runCatching { runtime.ingest.reparse(detail.itemId, date) }
                .getOrElse { InboxIngestOutcome.Rejected("reparse-crash") }
            val message = when (outcome) {
                is InboxIngestOutcome.Created -> "已按新参考日期重新解析，生成 " + outcome.proposalCount + " 条候选"
                is InboxIngestOutcome.ParseFailed -> "重新解析未得到可执行候选；请核对原文或日期"
                is InboxIngestOutcome.Duplicate -> "内容重复"
                is InboxIngestOutcome.Rejected -> when (outcome.reasonKind) {
                    "already-applied" -> "已有候选应用，不能重解析"
                    else -> "无法重新解析：" + outcome.reasonKind
                }
            }
            mutableState.update { state ->
                state.detail?.let {
                    state.copy(
                        detail = it.copy(reparseInFlight = false, referenceDateIso = date.toString()),
                        message = message
                    )
                } ?: state.copy(message = message)
            }
        }
    }

    private fun updateEdit(proposalId: String, fieldKey: String, value: String) {
        mutableState.update { state ->
            state.detail?.let { detail ->
                val proposals = detail.proposals.map { model ->
                    if (model.proposalId == proposalId) {
                        model.copy(editValues = model.editValues + (fieldKey to value.take(200)))
                    } else {
                        model
                    }
                }
                state.copy(detail = detail.copy(proposals = proposals))
            } ?: state
        }
    }

    /** 硬性规则执行点：逐字段修正 → 重新校验预览 → 用户确认后才写入；阻断项绝不应用。 */
    private fun confirm(proposalId: String) {
        val detail = mutableState.value.detail ?: return
        val model = detail.proposals.firstOrNull { it.proposalId == proposalId } ?: return
        if (!model.pending || model.applying) return
        mutableState.update { state ->
            state.detail?.let { d ->
                state.copy(
                    detail = d.copy(
                        proposals = d.proposals.map {
                            if (it.proposalId == proposalId) it.copy(applying = true, applyError = null) else it
                        }
                    )
                )
            } ?: state
        }
        viewModelScope.launch {
            val view = store.getProposals(detail.itemId).firstOrNull { it.entity.id == proposalId }
            if (view == null) {
                finishApplying(proposalId, "候选不存在或状态已变化")
                return@launch
            }
            // 1) 逐字段修正重建动作
            val edited = try {
                InboxActionEditor.applyEdits(view.action, model.editValues, runtime.zone())
            } catch (error: IllegalArgumentException) {
                finishApplying(proposalId, error.message ?: "修正内容无法解析")
                return@launch
            }
            // 2) 用修正后动作重建预览并复核阻断条件
            val preview = runCatching {
                runtime.applier.previewForProposal(proposalId, edited)
            }.getOrNull()
            if (preview == null) {
                finishApplying(proposalId, "预览构建失败，已阻止应用")
                return@launch
            }
            if (!preview.applicable) {
                finishApplying(proposalId, preview.blockingIssues.firstOrNull() ?: "存在阻断问题")
                return@launch
            }
            // 3) 确认应用
            val results = runCatching {
                runtime.applier.applyProposals(detail.itemId, listOf(view to preview))
            }.getOrElse { error ->
                if (error is CancellationException) throw error
                finishApplying(proposalId, "应用失败：" + error.javaClass.simpleName)
                return@launch
            }
            val result = results.firstOrNull()
            if (result != null && result.applied) {
                mutableState.update { it.copy(message = "已应用到课表/日程") }
                finishApplying(proposalId, null)
            } else {
                finishApplying(proposalId, "应用未完成：" + (result?.errorKind ?: "未知原因"))
            }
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
            store.markProposalOutcome(proposalId, InboxProposalStatus.IGNORED, null, Instant.now())
            store.recomputeItemStatus(detail.itemId, Instant.now())
            mutableState.update { it.copy(message = "已忽略该候选") }
        }
    }

    private fun ignoreItem() {
        val detail = mutableState.value.detail ?: return
        viewModelScope.launch {
            val pending = store.getProposals(detail.itemId).filter { it.status == InboxProposalStatus.PENDING }
            val now = Instant.now()
            pending.forEach { store.markProposalOutcome(it.entity.id, InboxProposalStatus.IGNORED, null, now) }
            store.updateItemStatus(detail.itemId, cn.edu.haut.campus.core.inbox.InboxItemStatus.IGNORED, null, now)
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
        mime == "text/plain" -> "文本"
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
