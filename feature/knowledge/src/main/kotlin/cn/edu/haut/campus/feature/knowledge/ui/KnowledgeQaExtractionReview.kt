package cn.edu.haut.campus.feature.knowledge.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaReviewUi
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaUiAction
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaUiState

@Composable
internal fun PendingExtractionsBlock(
    state: KnowledgeQaUiState,
    profileLabel: String,
    onAction: (KnowledgeQaUiAction) -> Unit
) {
    val entries = state.visiblePendingExtractions
    if (entries.isEmpty()) return
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("待确认的资料原文", style = MaterialTheme.typography.titleMedium)
            Text("$profileLabel · 核对原件后，抽取正文才会用于检索和问答。", style = MaterialTheme.typography.bodySmall)
            if (state.reviewLoading) Text("正在读取本机原件…", style = MaterialTheme.typography.bodySmall)
            entries.forEach { entry ->
                Column {
                    Text(entry.title, style = MaterialTheme.typography.titleSmall)
                    Text("${entry.courseName} · 第 ${entry.teachingWeek} 周", style = MaterialTheme.typography.bodySmall)
                    if (!entry.hasText) {
                        Text("未提取到可索引文字。", style = MaterialTheme.typography.bodySmall)
                    }
                    if (entry.pdf || entry.hasText) {
                        TextButton(
                            enabled = state.canImport,
                            onClick = { onAction(KnowledgeQaUiAction.OpenExtractionReview(entry.id)) }
                        ) { Text("核对原件") }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ExtractionReviewDialog(
    review: KnowledgeQaReviewUi,
    original: ImageBitmap?,
    loadingOriginal: Boolean,
    onAction: (KnowledgeQaUiAction) -> Unit
) {
    val close = { onAction(KnowledgeQaUiAction.CloseExtractionReview(review.id)) }
    AlertDialog(
        onDismissRequest = { if (!review.confirming) close() },
        title = { Text("核对资料原件") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(review.material.title, style = MaterialTheme.typography.titleSmall)
                Text("${review.material.courseName} · 第 ${review.material.teachingWeek} 周")
                Text("核对进度 ${review.checkedPageCount}/${review.pageCount} 页")
                if (review.pageCount > 1) {
                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                        TextButton(
                            enabled = review.canShowPrevious,
                            onClick = { onAction(KnowledgeQaUiAction.ShowReviewPage(review.id, review.position - 1)) }
                        ) { Text("上一页") }
                        TextButton(
                            enabled = review.canShowNext,
                            onClick = { onAction(KnowledgeQaUiAction.ShowReviewPage(review.id, review.position + 1)) }
                        ) { Text("下一页") }
                    }
                }
                key(review.position) {
                    Column(
                        modifier = Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("原件第 ${review.position + 1} 页", style = MaterialTheme.typography.titleSmall)
                        when {
                            original != null -> Image(original, contentDescription = "资料原件", modifier = Modifier.fillMaxWidth())
                            loadingOriginal -> Text("正在读取本机原件…")
                            else -> Text("无法显示本机原件，请重新打开核对。")
                        }
                        Text("抽取文本", style = MaterialTheme.typography.titleSmall)
                        if (review.lines.isEmpty()) {
                            Text("本页未提取到可索引文字。", style = MaterialTheme.typography.bodySmall)
                        } else {
                            review.lines.forEach { line ->
                                Text("${line.index + 1}  ${line.text}", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                if (review.position >= review.checkedPageCount) {
                    TextButton(
                        enabled = review.canCheckPage && original != null,
                        onClick = {
                            onAction(KnowledgeQaUiAction.AcknowledgeReviewPage(review.id, review.position))
                        }
                    ) { Text("本页已核对") }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = review.canConfirm && original != null,
                onClick = { onAction(KnowledgeQaUiAction.ConfirmExtraction(review.id)) }
            ) {
                Text(when {
                    review.confirming -> "正在确认…"
                    review.linesByPage.isEmpty() -> "完成原件核对"
                    else -> "确认并加入检索"
                })
            }
        },
        dismissButton = { TextButton(enabled = !review.confirming, onClick = close) { Text("稍后核对") } }
    )
}
