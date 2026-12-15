package cn.edu.haut.campus.feature.inbox.state

import androidx.compose.runtime.Immutable
import cn.edu.haut.campus.core.inbox.ApplyPreviewField
import cn.edu.haut.campus.core.inbox.ExtractedTextLine
import cn.edu.haut.campus.core.inbox.TextSpan
import cn.edu.haut.campus.core.inbox.android.InboxConfirmation
import cn.edu.haut.campus.core.vault.StoredBlob

/** MASTER_PLAN §10.2 的统一状态矩阵。 */
enum class InboxScreenStatus {
    LOADING,
    EMPTY,
    CONTENT,
    PARTIAL,
    STALE,
    ERROR_RETRYABLE,
    ERROR_NON_RETRYABLE,
    NEEDS_PERMISSION,
    NEEDS_LOGIN,
    OFFLINE,
    UNSUPPORTED
}

/** 收件箱三个分栏：待确认 / 已应用 / 已忽略（含解析失败，文案中明示）。 */
enum class InboxTab(val label: String) {
    PENDING("待确认"),
    APPLIED("已应用"),
    IGNORED("已忽略")
}

@Immutable
data class InboxItemUiModel(
    val id: String,
    val statusName: String,
    val previewText: String,
    val originLabel: String,
    val receivedAtLabel: String,
    val proposalCount: Int,
    val pendingCount: Int,
    val referenceDateMissing: Boolean,
    val parseFailed: Boolean,
    val parserErrorKind: String?
)

@Immutable
data class InboxProposalUiModel(
    val proposalId: String,
    val kindLabel: String,
    val title: String,
    val statusName: String,
    val fields: List<ApplyPreviewField>,
    val warnings: List<String>,
    val blockingIssues: List<String>,
    val duplicateNotice: Boolean,
    val editValues: Map<String, String>,
    val applying: Boolean = false,
    val applyError: String? = null,
    val confirmation: InboxConfirmation? = null,
    val previewUpdating: Boolean = false,
    val sourceSpans: List<TextSpan> = emptyList(),
    val modelGenerated: Boolean = false
) {
    val applicable: Boolean get() = blockingIssues.isEmpty()
    val pending: Boolean get() = statusName == "PENDING"
}

@Immutable
data class InboxOriginalUiModel(val blobId: String, val label: String)

/** 仅在本次预览期间展示。使用对象身份校验确认动作，不进入保存状态。 */
class InboxAiPreviewUi(val host: String, val model: String, val messages: List<String>)

enum class InboxAiProgress { PREPARING, SENDING }

@Immutable
data class InboxDetailUiModel(
    val itemId: String,
    val extractedText: String,
    val originals: List<InboxOriginalUiModel>,
    val referenceDateIso: String?,
    val referenceDateEdit: String,
    val parseIssueKinds: List<String>,
    val proposals: List<InboxProposalUiModel>,
    val loading: Boolean = false,
    val reparseInFlight: Boolean = false,
    val openOriginal: StoredBlob? = null,
    val sourceLines: List<ExtractedTextLine> = emptyList(),
    val canRetryOriginal: Boolean = false,
    val retryingOriginal: Boolean = false,
    val offerAi: Boolean = false,
    val aiProgress: InboxAiProgress? = null,
    val aiPreview: InboxAiPreviewUi? = null,
    val aiFeedback: String? = null
) {
    val canPreviewAi: Boolean get() = offerAi && aiProgress == null && aiPreview == null &&
        !retryingOriginal && !reparseInFlight && proposals.none { it.applying || it.statusName == "APPLIED" }
}

@Immutable
data class InboxUiState(
    val loading: Boolean = true,
    val status: InboxScreenStatus = InboxScreenStatus.LOADING,
    val statusDetail: String? = null,
    val statusRetryable: Boolean = false,
    val tab: InboxTab = InboxTab.PENDING,
    val items: List<InboxItemUiModel> = emptyList(),
    val detail: InboxDetailUiModel? = null,
    val message: String? = null,
    val error: String? = null
) {
    val visibleItems: List<InboxItemUiModel>
        get() = when (tab) {
            InboxTab.PENDING -> items.filter { it.statusName == "PENDING" || it.statusName == "PROCESSING" || it.statusName == "PARSE_FAILED" }
            InboxTab.APPLIED -> items.filter { it.statusName == "APPLIED" }
            InboxTab.IGNORED -> items.filter { it.statusName == "IGNORED" }
        }
}

sealed interface InboxUiAction {
    data object Back : InboxUiAction
    data object BackToList : InboxUiAction
    data object Retry : InboxUiAction
    data object ClearMessage : InboxUiAction
    data class SelectTab(val tab: InboxTab) : InboxUiAction
    data class OpenItem(val itemId: String) : InboxUiAction
    data class OpenOriginal(val blobId: String) : InboxUiAction
    data object PreviewAi : InboxUiAction
    data class CancelAi(val preview: InboxAiPreviewUi) : InboxUiAction
    data class SendAi(val preview: InboxAiPreviewUi) : InboxUiAction
    data class WithdrawAi(val proposalId: String) : InboxUiAction
    data object RetryOriginal : InboxUiAction
    data object CloseOriginal : InboxUiAction
    data class UpdateReferenceDateEdit(val text: String) : InboxUiAction
    data object ReparseWithReferenceDate : InboxUiAction
    data class UpdateEdit(val proposalId: String, val fieldKey: String, val value: String) : InboxUiAction
    data class ConfirmProposal(val proposalId: String, val confirmation: InboxConfirmation?) : InboxUiAction
    data class IgnoreProposal(val proposalId: String) : InboxUiAction
    data object IgnoreItem : InboxUiAction
}

sealed interface InboxUiEffect {
    data object NavigateBack : InboxUiEffect
    data class ShowMessage(val text: String) : InboxUiEffect
}
