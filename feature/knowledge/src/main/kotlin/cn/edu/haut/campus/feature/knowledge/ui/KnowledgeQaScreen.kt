package cn.edu.haut.campus.feature.knowledge.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachEmptyState
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachTopBar
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaAnswerUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaEvidenceUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaPreviewUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaStatus
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaUiAction
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaUiState

/** W3-06 课程资料问答骨架页：先完整预览出站内容，再凭用户当次点击发送。 */
@Composable
fun KnowledgeQaScreen(
    state: KnowledgeQaUiState,
    onAction: (KnowledgeQaUiAction) -> Unit,
    onBack: () -> Unit,
    profileLabel: String = "当前身份"
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        XPeachTopBar(
            title = "课程问答",
            subtitle = "资料证据 · BYOK 单次同意",
            badgeText = "本地优先",
            actions = {
                if (state.courses.isNotEmpty()) {
                    TextButton(
                        enabled = state.canImport,
                        onClick = { onAction(KnowledgeQaUiAction.ImportClicked) }
                    ) { Text("导入资料") }
                }
                TextButton(onClick = onBack) { Text("返回") }
            }
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (state.importing) QaNoticeCard("正在把资料归档到当前身份…")
            state.notice?.let { QaNoticeCard(it) }
            PendingExtractionsBlock(state, profileLabel, onAction)
            when (state.status) {
                KnowledgeQaStatus.LOADING -> QaLoadingBlock()
                KnowledgeQaStatus.EMPTY -> XPeachEmptyState(
                    title = "还没有课程资料",
                    subtitle = "可导入 PDF、照片或文本笔记。资料保存在当前身份的本地课程空间。",
                    actionLabel = "导入课程资料".takeIf { state.canImport },
                    onAction = { onAction(KnowledgeQaUiAction.ImportClicked) }
                )
                KnowledgeQaStatus.ERROR_RETRYABLE -> QaErrorBlock(
                    message = state.errorMessage ?: "课程问答暂时失败",
                    retryable = true,
                    onAction = onAction
                )
                KnowledgeQaStatus.ERROR_TERMINAL -> QaErrorBlock(
                    message = state.errorMessage ?: "课程问答不可用",
                    retryable = false,
                    onAction = onAction
                )
                KnowledgeQaStatus.NEEDS_PERMISSION -> XPeachEmptyState(
                    title = "需要文件访问授权",
                    subtitle = "只在用户选择资料后读取本机文件；不会自动上传。",
                    actionLabel = "继续授权",
                    onAction = { onAction(KnowledgeQaUiAction.ImportClicked) }
                )
                KnowledgeQaStatus.NEEDS_LOGIN -> XPeachEmptyState(
                    title = "需要先选择学校身份",
                    subtitle = "课程资料与 BYOK Key 都按 Profile 隔离。",
                    actionLabel = "去选择身份",
                    onAction = { onAction(KnowledgeQaUiAction.LoginRequested) }
                )
                KnowledgeQaStatus.UNSUPPORTED -> XPeachEmptyState(
                    title = "当前环境不支持课程问答",
                    subtitle = "缺少本地资料索引或文本抽取能力；不会改用云端代理。"
                )
                KnowledgeQaStatus.CONTENT,
                KnowledgeQaStatus.PARTIAL,
                KnowledgeQaStatus.STALE,
                KnowledgeQaStatus.OFFLINE -> KnowledgeQaContent(state, onAction)
            }
            Text(
                "隐私边界：AI 使用用户自带 Key，默认关闭；每次发送前展示完整出站文本，点击发送只对这一次生效。Key 与同意 token 不进入界面状态；出站文本只用于本次预览，不写入日志或备份。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 12.dp)
            )
        }
    }
}

@Composable
private fun KnowledgeQaContent(state: KnowledgeQaUiState, onAction: (KnowledgeQaUiAction) -> Unit) {
    when (state.status) {
        KnowledgeQaStatus.STALE -> QaNoticeCard("资料索引可能不是最新；发送前请核对原文。")
        KnowledgeQaStatus.OFFLINE -> QaNoticeCard(state.errorMessage ?: "网络不可用；未发送的请求不会产生费用。")
        else -> Unit
    }
    ByokStatusCard(state)
    CourseSelector(state, onAction)
    OutlinedTextField(
        value = state.question,
        onValueChange = { onAction(KnowledgeQaUiAction.QuestionChanged(it)) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("基于课程资料提问") },
        placeholder = { Text("例如：矩阵的秩是什么？") },
        minLines = 3,
        maxLines = 6,
        enabled = !state.preparing && !state.sending
    )
    Button(
        enabled = state.canPrepare,
        onClick = { onAction(KnowledgeQaUiAction.PreparePreviewClicked) },
        modifier = Modifier.fillMaxWidth()
    ) {
        if (state.preparing) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CircularProgressIndicator(strokeWidth = 2.dp, modifier = Modifier.padding(2.dp))
                Text("正在本地检索并生成预览…")
            }
        } else {
            Text("生成发送预览")
        }
    }
    if (!state.byokConfigured || !state.byokEnabled) {
        Text(
            "未配置或未开启 BYOK 时问答不可用；本页不会代替你保存或上传 Key。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.tertiary
        )
    }
    state.preview?.let { preview ->
        QaPreviewBlock(preview, state.previewEvidence, state.sending, onAction)
    }
    state.answer?.let { answer ->
        QaAnswerBlock(answer)
    }
}

@Composable
private fun ByokStatusCard(state: KnowledgeQaUiState) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("AI 服务", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                XPeachStatusBadge(
                    when {
                        state.byokConfigured && state.byokEnabled -> "BYOK 已开启"
                        state.byokConfigured -> "已配置但关闭"
                        else -> "未配置"
                    }
                )
            }
            Text(
                when {
                    state.byokConfigured && state.byokEnabled -> "将发送到：" + (state.endpointHost ?: "已配置端点") + "；每次仍需预览与单次同意。"
                    state.byokConfigured -> "BYOK 默认关闭。开启后仍需逐次预览，不会自动发送。"
                    else -> "尚未配置 endpoint / Key，问答入口保持不可用。"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CourseSelector(state: KnowledgeQaUiState, onAction: (KnowledgeQaUiAction) -> Unit) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        XPeachFilterPill(
            label = "全部课程",
            selected = state.selectedCourseId == null,
            onClick = { onAction(KnowledgeQaUiAction.CourseSelected(null)) },
            compact = true
        )
        state.courses.forEach { course ->
            XPeachFilterPill(
                label = course.name,
                selected = state.selectedCourseId == course.id,
                onClick = { onAction(KnowledgeQaUiAction.CourseSelected(course.id)) },
                compact = true
            )
        }
    }
}

@Composable
internal fun QaPreviewBlock(
    preview: KnowledgeQaPreviewUi,
    evidence: List<KnowledgeQaEvidenceUi>,
    sending: Boolean,
    onAction: (KnowledgeQaUiAction) -> Unit
) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("发送预览", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                XPeachStatusBadge("仅本次同意")
            }
            Text(
                "端点：" + preview.endpointHost + " · 模型：" + preview.model + " · 文本 " + preview.textChars + " 字符",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            preview.redactionSummary?.let {
                Text(
                    "本地脱敏：" + it + "（原文不会发送）",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.tertiary
                )
            }
            if (evidence.isNotEmpty()) {
                Text("将发送的资料证据", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                evidence.forEach { item -> EvidenceSummaryRow(item) }
            }
            Text("完整出站内容", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 340.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                preview.messages.forEach { message ->
                    XPeachCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(message.roleLabel, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                            Text(message.text, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    enabled = !sending,
                    onClick = { onAction(KnowledgeQaUiAction.CancelPreviewClicked(preview.id)) },
                    modifier = Modifier.weight(1f)
                ) { Text("取消") }
                Button(
                    enabled = !sending,
                    onClick = { onAction(KnowledgeQaUiAction.SendWithConsentClicked(preview.id)) },
                    modifier = Modifier.weight(1f)
                ) { Text(if (sending) "正在发送…" else "同意并发送一次") }
            }
        }
    }
}

@Composable
private fun EvidenceSummaryRow(item: KnowledgeQaEvidenceUi) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(item.id + " · " + item.title, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                XPeachStatusBadge(item.locationLabel)
            }
            Text(item.courseName, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (item.needsConfirmation) {
                Text("抽取待确认：不得当作事实原文", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
            }
        }
    }
}

@Composable
internal fun QaAnswerBlock(answer: KnowledgeQaAnswerUi) {
    var openedSource by remember(answer) { mutableStateOf<KnowledgeQaEvidenceUi?>(null) }
    val sources = answer.evidence.associateBy { it.id }
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("回答", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                XPeachStatusBadge(answer.modelLabel)
            }
            if (answer.insufficientEvidence) {
                Text("现有资料可能不足以回答这个问题。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
            }
            if (answer.parseDegraded) {
                Text("部分内容的出处无法核实。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.tertiary)
            }
            answer.segments.forEach { segment ->
                XPeachCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        XPeachStatusBadge(
                            text = segment.kindLabel,
                            containerColor = if (segment.isModelSupplement) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            }
                        )
                        Text(segment.text, style = MaterialTheme.typography.bodyMedium)
                        segment.citationIds.mapNotNull(sources::get).forEach { source ->
                            TextButton(onClick = { openedSource = source }) {
                                Text("${source.id} · ${source.title} · ${source.locationLabel}")
                            }
                        }
                    }
                }
            }
        }
    }
    openedSource?.let { source ->
        AlertDialog(
            onDismissRequest = { openedSource = null },
            title = { Text(source.title) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(source.locationLabel, style = MaterialTheme.typography.labelMedium)
                    Text(source.excerpt, style = MaterialTheme.typography.bodyMedium)
                }
            },
            confirmButton = { TextButton(onClick = { openedSource = null }) { Text("关闭") } }
        )
    }
}

@Composable
private fun QaLoadingBlock() {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CircularProgressIndicator(modifier = Modifier.padding(4.dp), strokeWidth = 2.dp)
            Text("正在读取本机课程索引…", style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun QaErrorBlock(message: String, retryable: Boolean, onAction: (KnowledgeQaUiAction) -> Unit) {
    XPeachEmptyState(
        title = if (retryable) "课程问答暂时失败" else "课程问答不可用",
        subtitle = message,
        actionLabel = if (retryable) "重试" else null,
        onAction = if (retryable) ({ onAction(KnowledgeQaUiAction.RetryClicked) }) else null
    )
}

@Composable
private fun QaNoticeCard(text: String) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
