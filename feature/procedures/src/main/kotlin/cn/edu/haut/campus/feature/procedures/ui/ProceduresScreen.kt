package cn.edu.haut.campus.feature.procedures.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.feature.procedures.state.ProcedureItemUi
import cn.edu.haut.campus.feature.procedures.state.ProceduresStatus
import cn.edu.haut.campus.feature.procedures.state.ProceduresUiAction
import cn.edu.haut.campus.feature.procedures.state.ProceduresUiState

/** M3 骨架 UI：优先完整暴露状态、来源、分支证据与个人进度，不做视觉打磨。 */
@Composable
fun ProceduresScreen(
    state: ProceduresUiState,
    onAction: (ProceduresUiAction) -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        ProceduresTopBar(onBack)
        when (state.status) {
            ProceduresStatus.LOADING -> CenteredProcedureStatus("正在载入已验签办事目录…", loading = true)
            ProceduresStatus.ERROR -> CenteredProcedureStatus(state.errorMessage ?: "办事目录载入失败", loading = false)
            ProceduresStatus.UNSUPPORTED -> CenteredProcedureStatus(state.errorMessage ?: "当前学校暂无办事流程数据包", loading = false)
            ProceduresStatus.READY -> ProcedureCatalogContent(state, onAction)
        }
    }
    state.scheduleDraft?.let { draft -> ProcedureScheduleDialog(draft, onAction) }
    state.feedbackDraft?.let { draft -> ProcedureFeedbackDialog(draft, onAction) }
    if (state.restartConfirmItemId != null) ProcedureRestartDialog(onAction)
    state.linkOpenFailure?.let { failure ->
        AlertDialog(
            onDismissRequest = { onAction(ProceduresUiAction.DismissLinkFailure) },
            title = { Text(if (failure.sourceItemId == null) "无法打开贡献指南" else "无法打开来源链接") },
            text = { Text("请检查设备是否有可以打开网页的应用。\n" + failure.url) },
            confirmButton = {
                if (failure.sourceItemId != null) {
                    TextButton(onClick = { onAction(ProceduresUiAction.FeedbackOnLinkFailure) }) { Text("填写反馈") }
                } else {
                    TextButton(onClick = { onAction(ProceduresUiAction.DismissLinkFailure) }) { Text("关闭") }
                }
            },
            dismissButton = {
                if (failure.sourceItemId != null) {
                    TextButton(onClick = { onAction(ProceduresUiAction.DismissLinkFailure) }) { Text("关闭") }
                }
            }
        )
    }
}

@Composable
private fun ProceduresTopBar(onBack: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("‹ 返回") }
            Column(modifier = Modifier.weight(1f)) {
                Text("办事导航", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    "公开来源草稿 · 均待人工核验 · 不替代部门办理要求",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CenteredProcedureStatus(message: String, loading: Boolean) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (loading) CircularProgressIndicator()
            if (loading) Spacer(Modifier.height(12.dp))
            Text(message, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun ProcedureCatalogContent(
    state: ProceduresUiState,
    onAction: (ProceduresUiAction) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        state.notice?.let { notice ->
            item(key = "notice") {
                Card {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(notice, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        TextButton(onClick = { onAction(ProceduresUiAction.DismissNotice) }) { Text("知道了") }
                    }
                }
            }
        }
        if (state.outdatedProgressCount > 0) {
            item(key = "outdated-progress") {
                Card {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("有 " + state.outdatedProgressCount + " 份历史进度因流程 artifact 变化被冻结", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "应用不会把旧答案、材料勾选或提醒静默套用到新流程定义；请人工核对后重新开始。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
        item(key = "search") {
            OutlinedTextField(
                value = state.query,
                onValueChange = { onAction(ProceduresUiAction.QueryChanged(it)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("搜索事项、部门、材料、地点或关键词") }
            )
        }
        item(key = "filters") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = state.trackedOnly,
                    onClick = { onAction(ProceduresUiAction.TrackedOnlyToggled) },
                    label = { Text("只看我的清单") }
                )
                FilterChip(
                    selected = state.branchOnly,
                    onClick = { onAction(ProceduresUiAction.BranchOnlyToggled) },
                    label = { Text("条件分支流程") }
                )
                Text(
                    "显示 " + state.items.size + " / " + state.totalCount + " 项",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (state.items.isEmpty()) {
            item(key = "empty") {
                Card {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("没有匹配的办事事项", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "请调整搜索或筛选；不会用推测结果填充目录。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(state.items, key = { it.id }) { procedure ->
                ProcedureCard(
                    item = procedure,
                    expanded = state.selectedItemId == procedure.id,
                    busy = state.busyItemId == procedure.id,
                    onAction = onAction
                )
            }
        }
    }
}

@Composable
private fun ProcedureCard(
    item: ProcedureItemUi,
    expanded: Boolean,
    busy: Boolean,
    onAction: (ProceduresUiAction) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onAction(ProceduresUiAction.SelectItem(item.id)) }
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(
                        item.progressLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (item.definitionChanged) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (item.hasConditionalBranch) {
                    ProcedurePill("条件分支", MaterialTheme.colorScheme.secondaryContainer)
                }
            }
            item.summary?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProcedurePill(
                    text = verificationLabel(item.verificationLevel),
                    container = MaterialTheme.colorScheme.surfaceVariant
                )
                Spacer(Modifier.width(6.dp))
                ProcedurePill(
                    text = freshnessLabel(item.freshness),
                    container = if (item.freshness == cn.edu.haut.campus.core.packages.datapack.DataPackFreshness.REVIEW_DUE) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!item.tracked) {
                    Button(
                        enabled = !busy,
                        onClick = { onAction(ProceduresUiAction.Start(item.id)) }
                    ) { Text(if (busy) "处理中…" else "加入个人清单") }
                } else {
                    Text(
                        if (item.pathComplete) "个人路径已确定" else "等待回答分支问题",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.weight(1f))
                item.itemMapTarget?.let { target ->
                    TextButton(onClick = { onAction(ProceduresUiAction.OpenMap(target.placeRef)) }) { Text("地图") }
                }
                TextButton(onClick = { onAction(ProceduresUiAction.SelectItem(item.id)) }) {
                    Text(if (expanded) "收起" else "详情")
                }
            }
            if (expanded) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant)
                )
                ProcedureDetail(item = item, busy = busy, onAction = onAction)
            }
        }
    }
}
