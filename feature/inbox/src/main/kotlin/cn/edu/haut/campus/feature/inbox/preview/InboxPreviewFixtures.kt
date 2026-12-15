package cn.edu.haut.campus.feature.inbox.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.inbox.ApplyPreviewField
import cn.edu.haut.campus.core.inbox.Confidence
import cn.edu.haut.campus.core.inbox.ExtractedTextLine
import cn.edu.haut.campus.core.inbox.TextSpan
import cn.edu.haut.campus.feature.inbox.state.InboxAiPreviewUi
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
        statusDetail = "可在本机识别并核对通知，AI 解析需要联网"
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

    // --- 阶段 N 增量夹具（UCR-002 原文高亮 / 逐字段修正 / 补日期防误落盘 / 11 态字典） ---

    private const val highlightNoticeText =
        "【调课通知】高等数学本周五第3-4节调至下周一第7-8节，教室调整为 3201 教室，请同学们相互转告。"

    private fun spanOf(text: String, keyword: String, lineIndex: Int = 0, pageIndex: Int? = 0): TextSpan {
        val start = text.indexOf(keyword)
        require(start >= 0) { "示例原文未找到关键词: $keyword" }
        return TextSpan(
            startOffset = start,
            endOffset = start + keyword.length,
            lineIndex = lineIndex,
            pageIndex = pageIndex
        )
    }

    private val highlightSourceSpans: List<TextSpan> = listOf(
        spanOf(highlightNoticeText, "下周一"),
        spanOf(highlightNoticeText, "第7-8节"),
        spanOf(highlightNoticeText, "3201 教室")
    )

    private val highlightRescheduleProposal = InboxProposalUiModel(
        proposalId = "p-highlight-1",
        kindLabel = "单次调课",
        title = "高等数学 2026-11-27 调课",
        statusName = "PENDING",
        fields = listOf(
            ApplyPreviewField("date", "日期", "2026-11-27", "2026-11-30", Confidence.HIGH, editable = true),
            ApplyPreviewField("period", "节次", "第3-4节", "第7-8节", Confidence.MEDIUM, editable = true),
            ApplyPreviewField("time", "时间", "10:00–11:40", "15:00–16:40", Confidence.HIGH, editable = false),
            ApplyPreviewField("room", "教室", "A101", "3201 教室", Confidence.LOW, editable = true)
        ),
        warnings = listOf("教室字段置信度较低，请对照原文高亮片段 #3 确认楼栋与室号"),
        blockingIssues = emptyList(),
        duplicateNotice = false,
        editValues = emptyMap(),
        sourceSpans = highlightSourceSpans
    )

    val sourceSpanHighlightDetailState = contentState.copy(
        detail = sampleDetail.copy(
            itemId = "inbox-preview-highlight",
            extractedText = highlightNoticeText,
            originals = listOf(
                InboxOriginalUiModel("text-highlight", "文本原件"),
                InboxOriginalUiModel("img-highlight", "图片原件")
            ),
            referenceDateIso = "2026-11-25",
            referenceDateEdit = "2026-11-25",
            parseIssueKinds = emptyList(),
            proposals = listOf(highlightRescheduleProposal)
        )
    )

    val failedScan = contentState.copy(
        detail = sampleDetail.copy(
            extractedText = "",
            originals = listOf(InboxOriginalUiModel("scan", "PDF 原件")),
            canRetryOriginal = true,
            proposals = emptyList()
        )
    )

    val scanEvidence = contentState.copy(
        detail = sampleDetail.copy(
            extractedText = highlightNoticeText,
            originals = listOf(InboxOriginalUiModel("scan", "PDF 原件")),
            sourceLines = listOf(ExtractedTextLine(0, 2, 0, highlightNoticeText.length, highlightNoticeText)),
            proposals = listOf(highlightRescheduleProposal.copy(
                sourceSpans = highlightSourceSpans.map { it.copy(pageIndex = 2) }
            ))
        )
    )

    val aiEntry = contentState.copy(detail = sampleDetail.copy(offerAi = true))
    val aiReview = contentState.copy(
        detail = sampleDetail.copy(
            offerAi = true,
            aiPreview = InboxAiPreviewUi("provider.example", "示例模型", listOf("仅提取通知中的事项", "示例通知原文"))
        )
    )
    val aiSuggestions = contentState.copy(
        detail = sampleDetail.copy(
            offerAi = true,
            proposals = listOf(sampleProposal.copy(proposalId = "ai-sample", modelGenerated = true))
        )
    )

    val fieldEditingDetailState = contentState.copy(
        detail = sourceSpanHighlightDetailState.detail!!.copy(
            itemId = "inbox-preview-editing",
            proposals = listOf(
                highlightRescheduleProposal.copy(
                    proposalId = "p-editing-1",
                    editValues = mapOf(
                        "period" to "7-8",
                        "room" to "莲花街 3201"
                    )
                )
            )
        )
    )

    val missingDateWithPendingProposalBlockedState = contentState.copy(
        detail = sampleDetail.copy(
            itemId = "inbox-preview-missing-date-blocked",
            extractedText = "高等数学明天第3-4节调至 3201 教室，请按时上课。",
            referenceDateIso = null,
            referenceDateEdit = "",
            parseIssueKinds = listOf("MISSING_REFERENCE_DATE"),
            proposals = listOf(
                highlightRescheduleProposal.copy(
                    proposalId = "p-missing-date-1",
                    sourceSpans = listOf(
                        spanOf("高等数学明天第3-4节调至 3201 教室，请按时上课。", "明天"),
                        spanOf("高等数学明天第3-4节调至 3201 教室，请按时上课。", "3201 教室")
                    )
                )
            )
        )
    )

    val multiTabContentState = InboxUiState(
        loading = false,
        status = InboxScreenStatus.CONTENT,
        items = listOf(
            sampleItem,
            InboxItemUiModel(
                id = "inbox-preview-2",
                statusName = "PENDING",
                previewText = "高等数学明天第3-4节停课，请留意原消息发送日期",
                originLabel = "截图",
                receivedAtLabel = "11-25 11:20",
                proposalCount = 0,
                pendingCount = 0,
                referenceDateMissing = true,
                parseFailed = false,
                parserErrorKind = "MISSING_REFERENCE_DATE"
            ),
            InboxItemUiModel(
                id = "inbox-preview-3",
                statusName = "PARSE_FAILED",
                previewText = "关于本学期实验课分组名单调整的补充说明（仅附件表格）",
                originLabel = "PDF",
                receivedAtLabel = "11-24 18:45",
                proposalCount = 0,
                pendingCount = 0,
                referenceDateMissing = false,
                parseFailed = true,
                parserErrorKind = "NO_ACTION"
            ),
            InboxItemUiModel(
                id = "inbox-preview-4",
                statusName = "APPLIED",
                previewText = "学术讲座 2026-12-04 15:00 在 B202 举行",
                originLabel = "分享",
                receivedAtLabel = "11-23 09:15",
                proposalCount = 1,
                pendingCount = 0,
                referenceDateMissing = false,
                parseFailed = false,
                parserErrorKind = null
            ),
            InboxItemUiModel(
                id = "inbox-preview-5",
                statusName = "IGNORED",
                previewText = "图书馆本周五闭馆盘点提示",
                originLabel = "剪贴板",
                receivedAtLabel = "11-22 20:05",
                proposalCount = 1,
                pendingCount = 0,
                referenceDateMissing = false,
                parseFailed = false,
                parserErrorKind = null
            )
        )
    )

    val stageNMatrixStates: Map<InboxScreenStatus, InboxUiState> = linkedMapOf(
        InboxScreenStatus.LOADING to loadingState,
        InboxScreenStatus.EMPTY to emptyState,
        InboxScreenStatus.CONTENT to contentState,
        InboxScreenStatus.PARTIAL to partialState,
        InboxScreenStatus.STALE to staleState,
        InboxScreenStatus.ERROR_RETRYABLE to retryableErrorState,
        InboxScreenStatus.ERROR_NON_RETRYABLE to nonRetryableErrorState,
        InboxScreenStatus.NEEDS_PERMISSION to needsPermissionState,
        InboxScreenStatus.NEEDS_LOGIN to needsLoginState,
        InboxScreenStatus.OFFLINE to offlineState,
        InboxScreenStatus.UNSUPPORTED to unsupportedState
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

@Preview(showBackground = true, name = "原文对照高亮-浅色")
@Composable
private fun SourceSpanHighlightLightPreview() = CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
    InboxScreen(state = InboxPreviewFixtures.sourceSpanHighlightDetailState, onAction = {})
}

@Preview(showBackground = true, name = "原文对照高亮-深色")
@Composable
private fun SourceSpanHighlightDarkPreview() = CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
    InboxScreen(state = InboxPreviewFixtures.sourceSpanHighlightDetailState, onAction = {})
}

@Preview(showBackground = true, name = "原文对照高亮-200%字号")
@Composable
private fun SourceSpanHighlightFont200Preview() = CampusPreviewHarness(
    darkTheme = false,
    fontScale = 2f,
    reduceMotion = true
) {
    InboxScreen(state = InboxPreviewFixtures.sourceSpanHighlightDetailState, onAction = {})
}

@Preview(showBackground = true, name = "逐字段修正-深色")
@Composable
private fun FieldEditingDarkPreview() = CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
    InboxScreen(state = InboxPreviewFixtures.fieldEditingDetailState, onAction = {})
}

@Preview(showBackground = true, name = "补充日期引导-200%字号")
@Composable
private fun MissingDateFont200Preview() = CampusPreviewHarness(
    darkTheme = false,
    fontScale = 2f,
    reduceMotion = true
) {
    InboxScreen(state = InboxPreviewFixtures.missingDateState, onAction = {})
}

@Preview(showBackground = true, name = "列表内容-深色")
@Composable
private fun MultiTabContentDarkPreview() = CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
    InboxScreen(state = InboxPreviewFixtures.multiTabContentState, onAction = {})
}

@Preview(showBackground = true, name = "从扫描件重试")
@Composable
private fun RetryScanPreview() = InboxScreen(InboxPreviewFixtures.failedScan) {}

@Preview(showBackground = true, name = "扫描件证据页")
@Composable
private fun ScanEvidencePreview() = InboxScreen(InboxPreviewFixtures.scanEvidence) {}

@Preview(showBackground = true, name = "通知发送预览")
@Composable
private fun AiReviewPreview() = InboxScreen(InboxPreviewFixtures.aiReview) {}

@Preview(showBackground = true, name = "撤销模型建议")
@Composable
private fun AiSuggestionsPreview() = InboxScreen(InboxPreviewFixtures.aiSuggestions) {}
