package cn.edu.haut.campus.feature.inbox.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.inbox.ApplyPreviewField
import cn.edu.haut.campus.core.inbox.Confidence
import cn.edu.haut.campus.feature.inbox.state.InboxDetailUiModel
import cn.edu.haut.campus.feature.inbox.state.InboxItemUiModel
import cn.edu.haut.campus.feature.inbox.state.InboxProposalUiModel
import cn.edu.haut.campus.feature.inbox.state.InboxScreenStatus
import cn.edu.haut.campus.feature.inbox.state.InboxTab
import cn.edu.haut.campus.feature.inbox.state.InboxUiAction
import cn.edu.haut.campus.feature.inbox.state.InboxUiState

/** 收件箱骨架屏：列表三栏（待确认/已应用/已忽略）+ 详情对照与确认页；11 态矩阵由 fixtures 驱动预览。 */
@Composable
fun InboxScreen(
    state: InboxUiState,
    onAction: (InboxUiAction) -> Unit
) {
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val detail = state.detail
        if (detail != null) {
            InboxDetailContent(detail, state.message, onAction)
        } else {
            InboxListContent(state, onAction)
        }
    }
}

@Composable
private fun InboxListContent(state: InboxUiState, onAction: (InboxUiAction) -> Unit) {
    Column(modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onAction(InboxUiAction.Back) }) { Text("← 返回") }
            Spacer(Modifier.weight(1f))
            Text("通知收件箱", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.widthIn(min = 64.dp))
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            InboxTab.entries.forEach { tab ->
                val selected = state.tab == tab
                val count = when (tab) {
                    InboxTab.PENDING -> state.items.count { it.statusName == "PENDING" || it.statusName == "PROCESSING" || it.statusName == "PARSE_FAILED" }
                    InboxTab.APPLIED -> state.items.count { it.statusName == "APPLIED" }
                    InboxTab.IGNORED -> state.items.count { it.statusName == "IGNORED" }
                }
                if (selected) {
                    Button(onClick = { onAction(InboxUiAction.SelectTab(tab)) }, shape = RoundedCornerShape(10.dp)) {
                        Text(tab.label + " " + count)
                    }
                } else {
                    OutlinedButton(onClick = { onAction(InboxUiAction.SelectTab(tab)) }, shape = RoundedCornerShape(10.dp)) {
                        Text(tab.label + " " + count)
                    }
                }
            }
        }
        state.message?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
        }
        Spacer(Modifier.height(8.dp))
        when {
            state.loading || state.status == InboxScreenStatus.LOADING -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            state.status == InboxScreenStatus.ERROR_RETRYABLE || state.status == InboxScreenStatus.ERROR_NON_RETRYABLE -> {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(state.statusDetail ?: "加载失败")
                    Spacer(Modifier.height(12.dp))
                    if (state.statusRetryable) {
                        Button(onClick = { onAction(InboxUiAction.Retry) }) { Text("重试") }
                    }
                }
            }
            state.visibleItems.isEmpty() -> {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        if (state.tab == InboxTab.PENDING) "暂无待确认通知\n从其他应用分享文本、截图或 PDF 即可导入" else "暂无记录",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            else -> {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.visibleItems, key = { it.id }) { item ->
                        InboxItemRow(item, onClick = { onAction(InboxUiAction.OpenItem(item.id)) })
                    }
                    item { Spacer(Modifier.height(80.dp)) }
                }
            }
        }
    }
}

@Composable
private fun InboxItemRow(item: InboxItemUiModel, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(item.originLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.weight(1f))
                Text(item.receivedAtLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(4.dp))
            Text(item.previewText, style = MaterialTheme.typography.bodyMedium, maxLines = 2)
            Spacer(Modifier.height(4.dp))
            val statusText = when {
                item.parseFailed -> "未识别出可执行内容 · 点按查看或忽略"
                item.statusName == "APPLIED" -> "已应用 " + item.proposalCount + " 项"
                item.statusName == "IGNORED" -> "已忽略"
                item.pendingCount > 0 -> "待确认 " + item.pendingCount + " 项"
                else -> "待确认"
            }
            Text(statusText, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun InboxDetailContent(
    detail: InboxDetailUiModel,
    message: String?,
    onAction: (InboxUiAction) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(12.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onAction(InboxUiAction.BackToList) }) { Text("← 列表") }
            Spacer(Modifier.weight(1f))
            Text("原文与候选对照", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Spacer(Modifier.widthIn(min = 64.dp))
        }
        message?.let {
            Text(it, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(4.dp))
        }
        if (detail.loading) {
            Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Column
        }

        detail.openOriginal?.let {
            InboxOriginalDialog(it, onClose = { onAction(InboxUiAction.CloseOriginal) })
        }
        // 原件与抽取结果对照
        Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text(
                    "抽取文本",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    detail.extractedText.ifBlank { "（无抽取文本）" },
                    style = MaterialTheme.typography.bodySmall
                )
                detail.originals.forEach { original ->
                    TextButton(onClick = { onAction(InboxUiAction.OpenOriginal(original.blobId)) }) {
                        Text("查看" + original.label)
                    }
                }
                if (detail.parseIssueKinds.isNotEmpty()) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        detail.parseIssueKinds.mapNotNull { kind ->
                            when (kind) {
                                "MISSING_REFERENCE_DATE" -> "缺少原消息日期，请补充后重解析"
                                "MISSING_DATE", "DATE_UNRESOLVED" -> "事项日期待核对"
                                "UPDATE_TARGET_UNRESOLVED" -> "无法确定原事项，请核对通知编号和原定时间"
                                "UPDATE_ALREADY_CURRENT" -> "已有事项的时间与地点已一致"
                                "COURSE_NOT_MATCHED" -> "课程指代待核对"
                                "TIME_NOT_FOUND" -> "事项钟点待核对"
                                else -> null
                            }
                        }.distinct().joinToString("、"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        // 参考日期修正（缺少日期依据时要求补充——C09）
        Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                Text("原消息日期（「明天」等相对日期的依据）", style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = detail.referenceDateEdit,
                        onValueChange = { onAction(InboxUiAction.UpdateReferenceDateEdit(it)) },
                        modifier = Modifier.weight(1f),
                        placeholder = { Text("yyyy-MM-dd") },
                        singleLine = true
                    )
                    Spacer(Modifier.widthIn(min = 8.dp))
                    OutlinedButton(
                        onClick = { onAction(InboxUiAction.ReparseWithReferenceDate) },
                        enabled = !detail.reparseInFlight && detail.proposals.none { it.applying }
                    ) {
                        Text(if (detail.reparseInFlight) "解析中…" else "重解析")
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        // 候选列表：预览 diff → 逐字段修正 → 确认/忽略
        if (detail.proposals.isEmpty()) {
            Text(
                "没有可执行候选。可以修正参考日期后重解析，或忽略本条通知。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        detail.proposals.forEach { proposal ->
            ProposalCard(proposal, detail.reparseInFlight, onAction)
            Spacer(Modifier.height(10.dp))
        }

        OutlinedButton(
            onClick = { onAction(InboxUiAction.IgnoreItem) },
            modifier = Modifier.fillMaxWidth()
        ) { Text("忽略整条通知") }
        Spacer(Modifier.height(80.dp))
    }
}

@Composable
private fun ProposalCard(
    proposal: InboxProposalUiModel,
    reparseInFlight: Boolean,
    onAction: (InboxUiAction) -> Unit
) {
    Card(shape = RoundedCornerShape(12.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(proposal.kindLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.weight(1f))
                when (proposal.statusName) {
                    "APPLIED" -> Text("已应用", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    "IGNORED" -> Text("已忽略", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(proposal.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)

            if (proposal.pending) {
                Spacer(Modifier.height(8.dp))
                HorizontalDivider()
                Spacer(Modifier.height(8.dp))
                // 预览 diff：before → after
                proposal.fields.forEach { field ->
                    PreviewFieldRow(
                        field = field,
                        editValue = proposal.editValues[field.key],
                        enabled = !proposal.applying,
                        onEdit = { value -> onAction(InboxUiAction.UpdateEdit(proposal.proposalId, field.key, value)) }
                    )
                    Spacer(Modifier.height(6.dp))
                }
                proposal.warnings.forEach { warning ->
                    Text("⚠ " + warning, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                    Spacer(Modifier.height(2.dp))
                }
                proposal.blockingIssues.forEach { issue ->
                    Text("✕ " + issue, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(2.dp))
                }
                proposal.applyError?.let {
                    Text("✕ " + it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                    Spacer(Modifier.height(2.dp))
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onAction(InboxUiAction.ConfirmProposal(proposal.proposalId, proposal.confirmation)) },
                        enabled = proposal.applicable && !proposal.applying && !proposal.previewUpdating && !reparseInFlight,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text(when {
                            proposal.applying -> "应用中…"
                            proposal.previewUpdating -> "更新预览中…"
                            else -> "确认应用"
                        })
                    }
                    OutlinedButton(
                        onClick = { onAction(InboxUiAction.IgnoreProposal(proposal.proposalId)) },
                        enabled = !proposal.applying,
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("忽略")
                    }
                }
                if (!proposal.applicable) {
                    Spacer(Modifier.height(4.dp))
                    Text("存在阻断问题，不能应用", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@Composable
private fun PreviewFieldRow(
    field: ApplyPreviewField,
    editValue: String?,
    enabled: Boolean,
    onEdit: (String) -> Unit
) {
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(field.label, style = MaterialTheme.typography.labelMedium, modifier = Modifier.widthIn(min = 56.dp))
            val confidenceMark = when (field.confidence) {
                Confidence.HIGH -> ""
                Confidence.MEDIUM -> "（较可信）"
                Confidence.LOW -> "（需核对）"
                null -> ""
            }
            if (field.changed) {
                Text(
                    (field.before ?: "（无）") + " → " + (field.after ?: "（无）") + confidenceMark,
                    style = MaterialTheme.typography.bodySmall
                )
            } else {
                Text((field.after ?: field.before ?: "（无）") + confidenceMark, style = MaterialTheme.typography.bodySmall)
            }
        }
        if (field.editable) {
            Spacer(Modifier.height(2.dp))
            OutlinedTextField(
                value = editValue ?: "",
                onValueChange = onEdit,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("修正「" + field.label + "」，留空保持预览值") },
                singleLine = true,
                textStyle = MaterialTheme.typography.bodySmall
            )
        }
    }
}
