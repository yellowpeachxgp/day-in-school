package cn.edu.haut.campus.feature.inbox.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.inbox.ApplyPreviewField
import cn.edu.haut.campus.core.inbox.Confidence
import cn.edu.haut.campus.feature.inbox.state.InboxDetailUiModel
import cn.edu.haut.campus.feature.inbox.state.InboxItemUiModel
import cn.edu.haut.campus.feature.inbox.state.InboxOriginalUiModel
import cn.edu.haut.campus.feature.inbox.state.InboxProposalUiModel
import cn.edu.haut.campus.feature.inbox.state.InboxScreenStatus
import cn.edu.haut.campus.feature.inbox.state.InboxUiState
import cn.edu.haut.campus.feature.inbox.ui.InboxScreen

/** MASTER_PLAN §10.2 的 11 态矩阵 fixtures；详情/确认页是额外骨架状态。 */
object InboxPreviewFixtures {
    private val sampleItem = InboxItemUiModel(
        id = "inbox-preview-1",
        statusName = "PENDING",
        previewText = "高等数学本周五第3-4节停课，请同学们留意后续安排",
        originLabel = "分享",
        receivedAtLabel = "11-25 10:00",
        proposalCount = 1,
        pendingCount = 1,
        referenceDateMissing = false,
        parseFailed = false,
        parserErrorKind = null
    )

    private val sampleFields = listOf(
        ApplyPreviewField("occurrence", "原节次", "2026-11-27 第3-4节 A101", "停课", Confidence.HIGH),
        ApplyPreviewField("reason", "原因", null, "教师出差", Confidence.MEDIUM, editable = true)
    )

    private val sampleProposal = InboxProposalUiModel(
        proposalId = "p1",
        kindLabel = "单次停课",
        title = "高等数学 2026-11-27 停课",
        statusName = "PENDING",
        fields = sampleFields,
        warnings = emptyList(),
        blockingIssues = emptyList(),
        duplicateNotice = false,
        editValues = emptyMap()
    )

    private val sampleDetail = InboxDetailUiModel(
        itemId = "inbox-preview-1",
        extractedText = "高等数学本周五第3-4节停课，请同学们留意后续安排",
        originals = listOf(InboxOriginalUiModel("text-preview", "文本原件")),
        referenceDateIso = "2026-11-25",
        referenceDateEdit = "2026-11-25",
        parseIssueKinds = emptyList(),
        proposals = listOf(sampleProposal),
        loading = false
    )

    val loadingState = InboxUiState(loading = true, status = InboxScreenStatus.LOADING)
    val emptyState = InboxUiState(loading = false, status = InboxScreenStatus.EMPTY)
    val contentState = InboxUiState(
        loading = false,
        status = InboxScreenStatus.CONTENT,
        items = listOf(sampleItem)
    )
    val partialState = contentState.copy(
        status = InboxScreenStatus.PARTIAL,
        statusDetail = "部分原件的文字抽取不完整；候选已按可用证据生成"
    )
    val staleState = contentState.copy(
        status = InboxScreenStatus.STALE,
        statusDetail = "课表证据可能已过期；确认前会按最新课表重新校验"
    )
    val retryableErrorState = contentState.copy(
        status = InboxScreenStatus.ERROR_RETRYABLE,
        statusDetail = "本地数据库暂时忙碌，可重试",
        statusRetryable = true
    )
    val nonRetryableErrorState = contentState.copy(
        status = InboxScreenStatus.ERROR_NON_RETRYABLE,
        statusDetail = "收件箱存储版本不兼容，需升级后重建"
    )
    val needsPermissionState = contentState.copy(
        status = InboxScreenStatus.NEEDS_PERMISSION,
        statusDetail = "读取分享文件需要存储授权；未授权时无法导入图片或 PDF"
    )
    val needsLoginState = contentState.copy(
        status = InboxScreenStatus.NEEDS_LOGIN,
        statusDetail = "需要选择或登录学校账号后才能使用收件箱"
    )
    val offlineState = contentState.copy(
        status = InboxScreenStatus.OFFLINE,
        statusDetail = "收件箱全部功能离线可用；本状态仅在外部证据不可用时展示"
    )
    val unsupportedState = contentState.copy(
        status = InboxScreenStatus.UNSUPPORTED,
        statusDetail = "该设备缺少 OCR 模型运行环境；图片导入不可用，文本导入仍可用"
    )

    val detailState = contentState.copy(detail = sampleDetail)
    val detailBlockedState = contentState.copy(
        detail = sampleDetail.copy(
            proposals = listOf(
                sampleProposal.copy(
                    blockingIssues = listOf("未能在当前课表找到 2026-11-27 的该课程节次；请核对通知日期或学期"),
                    warnings = emptyList()
                )
            )
        )
    )
    val editedRescheduleState = contentState.copy(
        detail = sampleDetail.copy(
            extractedText = "高等数学本周五调至下周一，教室 A101。",
            proposals = listOf(sampleProposal.copy(
                kindLabel = "单次调课",
                title = "高等数学 2026-11-27 调课",
                fields = listOf(
                    ApplyPreviewField("date", "日期", "2026-11-27", "2026-11-30", editable = true),
                    ApplyPreviewField("period", "节次", "第3-4节", "第7-8节", editable = true),
                    ApplyPreviewField("time", "时间", "10:00–11:40", "15:00–16:40"),
                    ApplyPreviewField("room", "教室", "A101", "A101", editable = true)
                ),
                warnings = listOf("调入沿用原教室"),
                editValues = mapOf("period" to "7-8")
            ))
        )
    )
    val missingDateState = contentState.copy(
        detail = sampleDetail.copy(
            extractedText = "高等数学明天第3-4节停课。",
            referenceDateIso = null,
            referenceDateEdit = "",
            parseIssueKinds = listOf("MISSING_REFERENCE_DATE"),
            proposals = emptyList()
        )
    )
    val revisedEventState = contentState.copy(
        detail = sampleDetail.copy(
            extractedText = "学术讲座原定 2026-12-03 14:00，现改至 2026-12-04 15:00 在 B202 举行。",
            proposals = listOf(sampleProposal.copy(
                kindLabel = "更新已有事项",
                title = "学术讲座",
                fields = listOf(
                    ApplyPreviewField("/start", "时间", "2026-12-03 14:00", "2026-12-04 15:00"),
                    ApplyPreviewField("/placeText", "地点", "A101", "B202")
                )
            ))
        )
    )

    val detailDuplicateState = contentState.copy(
        detail = sampleDetail.copy(
            proposals = listOf(
                sampleProposal.copy(
                    duplicateNotice = true,
                    warnings = listOf("相同内容的通知此前已应用过；确认后将收敛到已有记录，不重复创建")
                )
            )
        )
    )
}

@Preview(showBackground = true, name = "loading")
@Composable
private fun PreviewLoading() = InboxScreen(state = InboxPreviewFixtures.loadingState, onAction = {})

@Preview(showBackground = true, name = "empty")
@Composable
private fun PreviewEmpty() = InboxScreen(state = InboxPreviewFixtures.emptyState, onAction = {})

@Preview(showBackground = true, name = "content")
@Composable
private fun PreviewContent() = InboxScreen(state = InboxPreviewFixtures.contentState, onAction = {})

@Preview(showBackground = true, name = "partial")
@Composable
private fun PreviewPartial() = InboxScreen(state = InboxPreviewFixtures.partialState, onAction = {})

@Preview(showBackground = true, name = "stale")
@Composable
private fun PreviewStale() = InboxScreen(state = InboxPreviewFixtures.staleState, onAction = {})

@Preview(showBackground = true, name = "error-retryable")
@Composable
private fun PreviewRetryable() = InboxScreen(state = InboxPreviewFixtures.retryableErrorState, onAction = {})

@Preview(showBackground = true, name = "error-non-retryable")
@Composable
private fun PreviewNonRetryable() = InboxScreen(state = InboxPreviewFixtures.nonRetryableErrorState, onAction = {})

@Preview(showBackground = true, name = "needs-permission")
@Composable
private fun PreviewNeedsPermission() = InboxScreen(state = InboxPreviewFixtures.needsPermissionState, onAction = {})

@Preview(showBackground = true, name = "needs-login")
@Composable
private fun PreviewNeedsLogin() = InboxScreen(state = InboxPreviewFixtures.needsLoginState, onAction = {})

@Preview(showBackground = true, name = "offline")
@Composable
private fun PreviewOffline() = InboxScreen(state = InboxPreviewFixtures.offlineState, onAction = {})

@Preview(showBackground = true, name = "unsupported")
@Composable
private fun PreviewUnsupported() = InboxScreen(state = InboxPreviewFixtures.unsupportedState, onAction = {})

@Preview(showBackground = true, name = "detail-confirm")
@Composable
private fun PreviewDetail() = InboxScreen(state = InboxPreviewFixtures.detailState, onAction = {})

@Preview(showBackground = true, name = "detail-blocked")
@Composable
private fun PreviewDetailBlocked() = InboxScreen(state = InboxPreviewFixtures.detailBlockedState, onAction = {})

@Preview(showBackground = true, name = "detail-duplicate")
@Composable
private fun PreviewDetailDuplicate() = InboxScreen(state = InboxPreviewFixtures.detailDuplicateState, onAction = {})


@Preview(showBackground = true, name = "修正后的调课预览")
@Composable
private fun EditedReschedulePreview() = InboxScreen(InboxPreviewFixtures.editedRescheduleState) {}

@Preview(showBackground = true, name = "缺少原消息日期")
@Composable
private fun MissingDatePreview() = InboxScreen(InboxPreviewFixtures.missingDateState) {}

@Preview(showBackground = true, name = "更新已有事项")
@Composable
private fun RevisedEventPreview() = InboxScreen(InboxPreviewFixtures.revisedEventState) {}
