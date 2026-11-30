package cn.edu.haut.campus.feature.search.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachEmptyState
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackBanner
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackTone
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.XPeachSearchField
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.feature.search.state.EntityHistoryDrawerUi
import cn.edu.haut.campus.feature.search.state.EntityHistoryEntryUi
import cn.edu.haut.campus.feature.search.state.GlobalSearchHitUi
import cn.edu.haut.campus.feature.search.state.GlobalSearchStatus
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiAction
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiState
import cn.edu.haut.campus.feature.search.state.SearchTimeFilter
import cn.edu.haut.campus.feature.search.state.SearchTypeFilter

/** M3 骨架 UI：先保证 FTS、筛选、定位语义与 journal 时间线可见，不做阶段 N 视觉打磨。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalSearchScreen(
    state: GlobalSearchUiState,
    onAction: (GlobalSearchUiAction) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        XPeachTopBar(
            title = "全局搜索",
            subtitle = "Vault FTS · 本机索引 · 按 Profile 隔离",
            badgeText = "本地优先",
            navigationIcon = {
                XPeachIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "返回",
                    onClick = { onAction(GlobalSearchUiAction.BackClicked) },
                )
            },
            actions = {
                if (state.canBrowseDeleted) {
                    XPeachIconButton(
                        icon = Icons.Rounded.History,
                        contentDescription = "最近删除",
                        onClick = { onAction(GlobalSearchUiAction.ShowDeletedHistory) },
                    )
                }
            },
        )
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "query") {
                XPeachSearchField(
                    value = state.query,
                    onValueChange = { onAction(GlobalSearchUiAction.QueryChanged(it)) },
                    placeholder = "搜索课程、考试、资料、日程：高数 / 离散 / W111",
                    onSearch = { onAction(GlobalSearchUiAction.SearchSubmitted) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            item(key = "filters") { FilterSection(state, onAction) }
            val notice = state.notice
            if (state.status != GlobalSearchStatus.STALE && notice != null) {
                item { XPeachFeedbackBanner(message = notice, tone = XPeachFeedbackTone.INFO) }
            }
            when {
                state.status == GlobalSearchStatus.LOADING && state.results.isEmpty() -> item { LoadingBlock() }
                state.status == GlobalSearchStatus.EMPTY -> item { EmptyBlock(state.query) }
                state.status == GlobalSearchStatus.ERROR_RETRYABLE -> item {
                    StateMessageBlock(
                        title = "搜索暂时失败",
                        message = state.errorMessage ?: "本机索引暂时不可用，可以重试。",
                        actionLabel = "重试",
                        onClick = { onAction(GlobalSearchUiAction.RetryClicked) },
                    )
                }
                state.status == GlobalSearchStatus.ERROR_TERMINAL -> item {
                    StateMessageBlock(
                        title = "无法执行这次搜索",
                        message = state.errorMessage ?: "查询或索引状态不可恢复。",
                    )
                }
                state.status == GlobalSearchStatus.NEEDS_LOGIN -> item {
                    StateMessageBlock(
                        title = "需要选择学校身份",
                        message = state.errorMessage ?: "全局搜索按学校账号与 Profile 隔离；本地数据不会上传。",
                    )
                }
                state.status == GlobalSearchStatus.NEEDS_PERMISSION -> item {
                    StateMessageBlock(
                        title = "需要本机数据权限",
                        message = state.errorMessage ?: "没有授权时不会读取课程资料原文或系统文件。",
                    )
                }
                state.status == GlobalSearchStatus.UNSUPPORTED -> item {
                    StateMessageBlock(
                        title = "当前 Vault 不支持搜索",
                        message = state.errorMessage ?: "FTS 或 journal 尚未装配。",
                    )
                }
                else -> ResultsSection(state, onAction)
            }
            item {
                Text(
                    text = "搜索与历史都只读取本机 Vault；索引正文、快照和 journal 均随个人数据擦除链路清除。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 16.dp),
                )
            }
        }
    }

    val history = state.history
    val deletedHistory = state.deletedHistory
    if (history != null) {
        ModalBottomSheet(onDismissRequest = { onAction(GlobalSearchUiAction.HistoryDismissed) }) {
            EntityHistoryDrawer(history, onAction)
        }
    } else if (deletedHistory != null) {
        ModalBottomSheet(onDismissRequest = { onAction(GlobalSearchUiAction.DismissDeletedHistory) }) {
            DeletedSearchHistoryContent(deletedHistory, onAction)
        }
    }

    val pendingRevert = state.history?.pendingRevert
    if (pendingRevert != null) {
        AlertDialog(
            onDismissRequest = { onAction(GlobalSearchUiAction.RevertCancelled(pendingRevert)) },
            title = { Text("撤销这条变更？") },
            text = {
                Text(
                    "将按 journal 中保存的 before 快照恢复实体，并写入一条新的恢复记录。" +
                        "这不是删除历史；原变更与新恢复都会继续留档。课程/成绩/考试/日程之外的实体可能因暂无恢复快照而失败。",
                )
            },
            confirmButton = {
                TextButton(onClick = { onAction(GlobalSearchUiAction.RevertConfirmed(pendingRevert)) }) { Text("确认撤销") }
            },
            dismissButton = {
                TextButton(onClick = { onAction(GlobalSearchUiAction.RevertCancelled(pendingRevert)) }) { Text("取消") }
            },
        )
    }
}

@Composable
private fun FilterSection(
    state: GlobalSearchUiState,
    onAction: (GlobalSearchUiAction) -> Unit,
) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("筛选", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SearchTypeFilter.entries.forEach { filter ->
                    XPeachFilterPill(
                        label = filter.label,
                        selected = state.typeFilter == filter,
                        onClick = { onAction(GlobalSearchUiAction.TypeFilterSelected(filter)) },
                        compact = true,
                    )
                }
            }
            OutlinedTextField(
                value = state.termInput,
                onValueChange = { onAction(GlobalSearchUiAction.TermInputChanged(it)) },
                label = { Text("学期 ID（可选，例如 2025-2026-1）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SearchTimeFilter.entries.forEach { filter ->
                    XPeachFilterPill(
                        label = filter.label,
                        selected = state.timeFilter == filter,
                        onClick = { onAction(GlobalSearchUiAction.TimeFilterSelected(filter)) },
                        compact = true,
                    )
                }
            }
            Text(
                "时间筛选按 Vault 文档时间字段匹配；没有该字段的索引行不会被误认为命中。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun LazyListScope.ResultsSection(
    state: GlobalSearchUiState,
    onAction: (GlobalSearchUiAction) -> Unit,
) {
    if (state.status == GlobalSearchStatus.PARTIAL || state.status == GlobalSearchStatus.STALE) {
        item {
            XPeachFeedbackBanner(
                message = if (state.status == GlobalSearchStatus.PARTIAL) {
                    state.errorMessage ?: "部分 Vault 能力不可用，搜索结果可能不完整"
                } else {
                    state.notice ?: "索引可能不是最新；以实体原文和 journal 为准"
                },
                tone = XPeachFeedbackTone.WARNING,
            )
        }
    }
    if (state.results.isEmpty()) {
        item { if (state.searching) LoadingBlock() else EmptyBlock(state.query) }
        return
    }
    item(key = "result-count") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "结果 " + state.results.size + " / " + state.totalCount,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            if (state.searching) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator(modifier = Modifier.height(16.dp).width(16.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(6.dp))
                    Text("搜索中", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
    items(state.results, key = { it.key }) { hit -> SearchHitCard(hit, onAction) }
    if (state.nextOffset != null) {
        item(key = "load-more") {
            OutlinedButton(
                onClick = { onAction(GlobalSearchUiAction.LoadMoreClicked) },
                enabled = !state.loadingMore,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(if (state.loadingMore) "正在加载…" else "加载更多")
            }
        }
    }
}

@Composable
private fun SearchHitCard(
    hit: GlobalSearchHitUi,
    onAction: (GlobalSearchUiAction) -> Unit,
) {
    XPeachCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = { onAction(GlobalSearchUiAction.ResultHistoryClicked(hit)) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = hit.title,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                XPeachStatusBadge(hit.typeLabel)
            }
            Text(
                text = hit.snippet,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                XPeachStatusBadge(hit.channelLabel, containerColor = MaterialTheme.colorScheme.secondaryContainer)
                XPeachStatusBadge(hit.locationLabel, containerColor = MaterialTheme.colorScheme.tertiaryContainer)
            }
            Text(
                text = listOfNotNull(
                    hit.termLabel?.let { "学期 " + it },
                    hit.timeLabel,
                    hit.deeplink?.let { "deeplink 已登记" },
                ).joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = { onAction(GlobalSearchUiAction.ResultLocateClicked(hit)) },
                    enabled = hit.canNavigate,
                ) {
                    Text(hit.destination.label)
                }
                Text(
                    text = hit.navigationHint,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                TextButton(onClick = { onAction(GlobalSearchUiAction.ResultHistoryClicked(hit)) }) {
                    Text("历史")
                }
            }
        }
    }
}

@Composable
private fun EntityHistoryDrawer(
    drawer: EntityHistoryDrawerUi,
    onAction: (GlobalSearchUiAction) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 680.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.Icon(
                imageVector = Icons.Rounded.History,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Column(Modifier.weight(1f)) {
                Text("实体变更历史", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    drawer.hit.typeLabel + " · " + drawer.hit.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            "时间线按发生顺序展示谁、何时、创建/修改/删除/撤销恢复了什么；before/after 是本地 CanonicalJson 审计摘录。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (drawer.hit.ref.type == EntityType.COURSE_MATERIAL_PAGE) {
            XPeachFeedbackBanner(
                message = "页级结果只是资料正文索引投影；以下展示父资料实体的 journal 历史。",
                tone = XPeachFeedbackTone.INFO,
            )
        }
        when {
            drawer.loading -> Row(
                modifier = Modifier.fillMaxWidth().padding(18.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CircularProgressIndicator()
                Spacer(Modifier.width(12.dp))
                Text("正在读取 journal…")
            }
            drawer.errorMessage != null -> XPeachEmptyState(
                title = "变更历史不可用",
                subtitle = drawer.errorMessage,
            )
            drawer.entries.isEmpty() -> XPeachEmptyState(
                title = "暂无 journal 记录",
                subtitle = "该实体还没有可审计变更；后续同步、用户操作、自动化或恢复会出现在这里。",
            )
            else -> drawer.entries.forEach { entry ->
                HistoryEntryCard(entry, drawer.reverting) {
                    onAction(GlobalSearchUiAction.RevertRequested(entry.changeId, drawer.generation))
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun HistoryEntryCard(
    entry: EntityHistoryEntryUi,
    reverting: Boolean,
    onRevert: () -> Unit,
) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "#" + entry.changeId + " · " + entry.opLabel,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    XPeachStatusBadge(entry.actorLabel)
                    if (entry.reverted) {
                        XPeachStatusBadge("已撤销", containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                    }
                }
            }
            Text(entry.timeLabel + (entry.actorDetail?.let { " · " + it } ?: ""), style = MaterialTheme.typography.bodySmall)
            Text(
                "变更路径：" + entry.changedSummary,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SnapshotExcerpt("before", entry.beforeExcerpt)
            SnapshotExcerpt("after", entry.afterExcerpt)
            if (entry.canRevert) {
                OutlinedButton(
                    onClick = onRevert,
                    enabled = !reverting,
                ) {
                    Text(if (reverting) "正在撤销…" else "撤销此变更")
                }
            } else if (!entry.reverted) {
                Text(
                    "该实体类型暂未注册可恢复快照，骨架 UI 不提供写入按钮。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SnapshotExcerpt(label: String, excerpt: String?) {
    if (excerpt == null) return
    XPeachWell(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SelectionContainer {
                Text(
                    excerpt,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun LoadingBlock() {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CircularProgressIndicator()
            Spacer(Modifier.width(14.dp))
            Text("正在检索本机 Vault…")
        }
    }
}

@Composable
private fun EmptyBlock(query: String) {
    XPeachEmptyState(
        title = if (query.isBlank()) "输入关键词开始搜索" else "没有命中",
        subtitle = if (query.isBlank()) {
            "可搜索课程名、别名、课程/考试编码、教室、资料正文与个人日程。"
        } else {
            "试试「高数」「离散」「W111」，或放宽类型、学期与时间筛选。"
        },
        icon = Icons.Rounded.Search,
    )
}

@Composable
private fun StateMessageBlock(
    title: String,
    message: String,
    actionLabel: String? = null,
    onClick: (() -> Unit)? = null,
) {
    XPeachEmptyState(
        title = title,
        subtitle = message,
        actionLabel = actionLabel,
        onAction = onClick,
    )
}
