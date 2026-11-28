package cn.edu.haut.campus.feature.opportunities.ui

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.guide.EligibilityState
import cn.edu.haut.campus.core.guide.OpportunityApplicationStatus
import cn.edu.haut.campus.core.guide.RequirementFactSource
import cn.edu.haut.campus.core.guide.RequirementSatisfaction
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.packages.datapack.DataPackFreshness
import cn.edu.haut.campus.core.packages.datapack.OpportunityCategory
import cn.edu.haut.campus.feature.opportunities.state.ManualOverrideDraft
import cn.edu.haut.campus.feature.opportunities.state.OpportunitiesStatus
import cn.edu.haut.campus.feature.opportunities.state.OpportunitiesUiAction
import cn.edu.haut.campus.feature.opportunities.state.OpportunitiesUiState
import cn.edu.haut.campus.feature.opportunities.state.OpportunityItemUi
import cn.edu.haut.campus.feature.opportunities.state.OpportunityRequirementUi
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

/** M3 骨架 UI：先保证状态矩阵、来源与资格证据可见，不做视觉打磨。 */
@Composable
fun OpportunitiesScreen(
    state: OpportunitiesUiState,
    onAction: (OpportunitiesUiAction) -> Unit,
    onBack: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        OpportunitiesTopBar(onBack = onBack)
        when (state.status) {
            OpportunitiesStatus.LOADING -> CenteredStatus("正在载入已验签机会目录…", loading = true)
            OpportunitiesStatus.ERROR -> CenteredStatus(state.errorMessage ?: "机会目录载入失败", loading = false)
            OpportunitiesStatus.READY -> OpportunityCatalogContent(state, onAction)
        }
    }
    state.overrideDraft?.let { draft ->
        ManualOverrideDialog(draft = draft, onAction = onAction)
    }
}

@Composable
private fun OpportunitiesTopBar(onBack: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(onClick = onBack) { Text("‹ 返回") }
            Column(modifier = Modifier.weight(1f)) {
                Text("机会中心", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    "公开来源草稿 · 均待人工核验",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun CenteredStatus(message: String, loading: Boolean) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (loading) CircularProgressIndicator()
            if (loading) Spacer(Modifier.height(12.dp))
            Text(message, style = MaterialTheme.typography.bodyLarge)
        }
    }
}

@Composable
private fun OpportunityCatalogContent(
    state: OpportunitiesUiState,
    onAction: (OpportunitiesUiAction) -> Unit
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
                        TextButton(onClick = { onAction(OpportunitiesUiAction.DismissNotice) }) { Text("知道了") }
                    }
                }
            }
        }
        item(key = "search") {
            OutlinedTextField(
                value = state.query,
                onValueChange = { onAction(OpportunitiesUiAction.QueryChanged(it)) },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("搜索机会、主办方或关键词") }
            )
        }
        item(key = "category-filters") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = state.categoryFilter == null,
                    onClick = { onAction(OpportunitiesUiAction.CategoryFilterChanged(null)) },
                    label = { Text("全部") }
                )
                OpportunityCategory.entries.forEach { category ->
                    FilterChip(
                        selected = state.categoryFilter == category,
                        onClick = { onAction(OpportunitiesUiAction.CategoryFilterChanged(category)) },
                        label = { Text(categoryLabel(category)) }
                    )
                }
            }
        }
        item(key = "tracked-filter") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilterChip(
                    selected = state.trackedOnly,
                    onClick = { onAction(OpportunitiesUiAction.TrackedOnlyToggled) },
                    label = { Text("只看我跟踪的") }
                )
                Spacer(Modifier.width(10.dp))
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
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("没有匹配的机会", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "请调整搜索或筛选；不会用推测结果填充目录。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(state.items, key = { it.id }) { item ->
                OpportunityCard(
                    item = item,
                    expanded = state.selectedItemId == item.id,
                    busy = state.busyItemId == item.id,
                    onAction = onAction
                )
            }
        }
    }
}

@Composable
private fun OpportunityCard(
    item: OpportunityItemUi,
    expanded: Boolean,
    busy: Boolean,
    onAction: (OpportunitiesUiAction) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onAction(OpportunitiesUiAction.SelectItem(item.id)) }
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        item.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        categoryLabel(item.category) + (item.organizer?.let { " · " + it } ?: ""),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                EligibilityPill(item.effectiveEligibility, item.manuallyOverridden)
            }
            item.summary?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            }
            Text(
                text = deadlineText(item),
                style = MaterialTheme.typography.bodySmall,
                color = if (item.deadlinePassed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusPill(
                    text = if (item.tracked) applicationStatusLabel(item.applicationStatus) else "未跟踪",
                    container = if (item.tracked) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceVariant
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    "材料 " + item.completedRequiredMaterialCount + "/" + item.requiredMaterialCount,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (!item.tracked) {
                    Button(
                        enabled = !busy,
                        onClick = { onAction(OpportunitiesUiAction.Track(item.id)) }
                    ) { Text(if (busy) "处理中…" else "跟踪") }
                } else {
                    Text(
                        if (item.deadlineAt != null) "截止时间已进入今天时间流" else "已跟踪；来源未给出明确截止时间",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { onAction(OpportunitiesUiAction.SelectItem(item.id)) }) {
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
                OpportunityDetail(item, busy, onAction)
            }
        }
    }
}

@Composable
private fun OpportunityDetail(
    item: OpportunityItemUi,
    busy: Boolean,
    onAction: (OpportunitiesUiAction) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("资格检查", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(
            eligibilityExplanation(item),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        item.requirements.forEach { requirement ->
            RequirementRow(requirement, item.tracked, busy) { satisfaction ->
                onAction(OpportunitiesUiAction.RecordUserFact(item.id, requirement.id, satisfaction))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                enabled = !busy,
                onClick = { onAction(OpportunitiesUiAction.OpenOverride(item.id)) }
            ) { Text("人工修正资格") }
            if (item.manuallyOverridden) {
                TextButton(
                    enabled = !busy,
                    onClick = { onAction(OpportunitiesUiAction.ClearOverride(item.id)) }
                ) { Text("移除修正") }
            }
        }
        item.manualOverrideReason?.let {
            Text("修正依据：" + it, style = MaterialTheme.typography.bodySmall)
        }

        Text("材料库", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        if (item.materials.isEmpty()) {
            Text("公开来源未列出材料。", style = MaterialTheme.typography.bodySmall)
        } else {
            item.materials.forEach { material ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = material.effectivelyCompleted,
                        enabled = item.tracked && !busy,
                        onCheckedChange = { checked ->
                            onAction(OpportunitiesUiAction.SetMaterialCompleted(item.id, material.index, checked))
                        }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            material.name + if (material.required) "（必需）" else "（可选）",
                            style = MaterialTheme.typography.bodyMedium
                        )
                        val validity = buildList {
                            material.validDays?.let { add("有效期 " + it + " 天") }
                            material.expiresAt?.let { add("有效期至 " + it) }
                            if (material.expired) add("已过期")
                            material.note?.let { add(it) }
                        }.joinToString(" · ")
                        if (validity.isNotEmpty()) {
                            Text(
                                validity,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (material.expired) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        if (item.tracked) {
            Text("申请进度", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OpportunityApplicationStatus.entries.forEach { status ->
                    FilterChip(
                        selected = item.applicationStatus == status,
                        enabled = !busy,
                        onClick = { onAction(OpportunitiesUiAction.SetApplicationStatus(item.id, status)) },
                        label = { Text(applicationStatusLabel(status)) }
                    )
                }
            }
        }

        Text("来源与版本", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        Text(
            "可信级别 " + verificationLabel(item.verificationLevel) +
                " · 新鲜度 " + freshnessLabel(item.freshness) +
                " · 包版本 " + item.packVersion + " · artifact " + item.artifactSha256Short,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        item.sources.take(3).forEach { source ->
            Text(
                source.title + "（" + source.retrievedAt + " 获取）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item.applicationUrl?.let {
            Text("申请入口：" + it, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun RequirementRow(
    requirement: OpportunityRequirementUi,
    tracked: Boolean,
    busy: Boolean,
    onUserFact: (RequirementSatisfaction?) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.42f))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(requirement.text, style = MaterialTheme.typography.bodyMedium)
        Row(verticalAlignment = Alignment.CenterVertically) {
            StatusPill(
                text = if (requirement.computable) "可计算" else "需人工核实",
                container = MaterialTheme.colorScheme.surface
            )
            Spacer(Modifier.width(6.dp))
            StatusPill(
                text = satisfactionLabel(requirement.automaticSatisfaction),
                container = when (requirement.automaticSatisfaction) {
                    RequirementSatisfaction.SATISFIED -> MaterialTheme.colorScheme.tertiaryContainer
                    RequirementSatisfaction.NOT_SATISFIED -> MaterialTheme.colorScheme.errorContainer
                    RequirementSatisfaction.UNKNOWN -> MaterialTheme.colorScheme.surface
                }
            )
        }
        when (requirement.factSource) {
            RequirementFactSource.COMPUTED -> Text(
                "成绩计算证据：" + (requirement.factNote ?: "已计算"),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            RequirementFactSource.USER_ATTESTATION -> Text(
                "用户确认线索：不计入自动符合；" + (requirement.factNote ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            null -> Text(
                "缺少证据，按待核实处理。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (!requirement.computable) {
            if (tracked) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(enabled = !busy, onClick = { onUserFact(RequirementSatisfaction.SATISFIED) }) { Text("我确认符合") }
                    TextButton(enabled = !busy, onClick = { onUserFact(RequirementSatisfaction.NOT_SATISFIED) }) { Text("我确认不符合") }
                    if (requirement.factSource == RequirementFactSource.USER_ATTESTATION) {
                        TextButton(enabled = !busy, onClick = { onUserFact(null) }) { Text("清除") }
                    }
                }
            } else {
                Text("跟踪后可记录用户确认线索。", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun ManualOverrideDialog(
    draft: ManualOverrideDraft,
    onAction: (OpportunitiesUiAction) -> Unit
) {
    AlertDialog(
        onDismissRequest = { onAction(OpportunitiesUiAction.CloseOverride) },
        title = { Text("人工修正资格判断") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("基础判断会保留；此处只记录有依据的人工修正。")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EligibilityState.entries.forEach { state ->
                        FilterChip(
                            selected = draft.state == state,
                            onClick = { onAction(OpportunitiesUiAction.OverrideStateChanged(state)) },
                            label = { Text(eligibilityLabel(state)) }
                        )
                    }
                }
                OutlinedTextField(
                    value = draft.reason,
                    onValueChange = { onAction(OpportunitiesUiAction.OverrideReasonChanged(it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("修正依据（必填）") },
                    placeholder = { Text("例如：学院通知截图确认可申报") }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onAction(OpportunitiesUiAction.SubmitOverride) }) { Text("记录修正") }
        },
        dismissButton = {
            TextButton(onClick = { onAction(OpportunitiesUiAction.CloseOverride) }) { Text("取消") }
        }
    )
}

@Composable
private fun EligibilityPill(state: EligibilityState, overridden: Boolean) {
    StatusPill(
        text = eligibilityLabel(state) + if (overridden) "·人工" else "",
        container = when (state) {
            EligibilityState.ELIGIBLE -> MaterialTheme.colorScheme.tertiaryContainer
            EligibilityState.NOT_ELIGIBLE -> MaterialTheme.colorScheme.errorContainer
            EligibilityState.NEEDS_VERIFICATION -> MaterialTheme.colorScheme.secondaryContainer
        }
    )
}

@Composable
private fun StatusPill(text: String, container: androidx.compose.ui.graphics.Color) {
    Surface(
        color = container,
        shape = RoundedCornerShape(999.dp)
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            maxLines = 1,
            softWrap = false
        )
    }
}

private fun eligibilityExplanation(item: OpportunityItemUi): String {
    val base = "基础判断：" + eligibilityLabel(item.baseEligibility)
    val effective = "当前判断：" + eligibilityLabel(item.effectiveEligibility)
    val missing = if (item.missingRequirementIds.isEmpty()) {
        "没有缺失项"
    } else {
        "仍有 " + item.missingRequirementIds.size + " 项待核实"
    }
    return base + " · " + effective + " · " + missing + "。缺失信息不会被视为符合。"
}

private fun deadlineText(item: OpportunityItemUi): String {
    val raw = item.deadlineAt ?: return "来源未给出明确截止时间"
    val formatted = runCatching {
        OffsetDateTime.parse(raw).format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm XXX"))
    }.getOrDefault(raw)
    return (if (item.deadlinePassed) "已截止：" else "截止：") + formatted
}

private fun categoryLabel(category: OpportunityCategory): String = when (category) {
    OpportunityCategory.CERTIFICATION -> "考证"
    OpportunityCategory.COMPETITION -> "竞赛"
    OpportunityCategory.GRANT -> "助学金"
    OpportunityCategory.SCHOLARSHIP -> "奖学金"
    OpportunityCategory.PROGRAM -> "项目"
}

private fun eligibilityLabel(state: EligibilityState): String = when (state) {
    EligibilityState.ELIGIBLE -> "符合"
    EligibilityState.NEEDS_VERIFICATION -> "待核实"
    EligibilityState.NOT_ELIGIBLE -> "未满足"
}

private fun satisfactionLabel(state: RequirementSatisfaction): String = when (state) {
    RequirementSatisfaction.SATISFIED -> "满足"
    RequirementSatisfaction.UNKNOWN -> "待核实"
    RequirementSatisfaction.NOT_SATISFIED -> "不满足"
}

private fun applicationStatusLabel(status: OpportunityApplicationStatus?): String = when (status) {
    null, OpportunityApplicationStatus.TRACKING -> "跟踪中"
    OpportunityApplicationStatus.SUBMITTED -> "已提交"
    OpportunityApplicationStatus.ACCEPTED -> "已通过"
    OpportunityApplicationStatus.REJECTED -> "未通过"
    OpportunityApplicationStatus.WITHDRAWN -> "已撤回"
    OpportunityApplicationStatus.ARCHIVED -> "已归档"
}

private fun verificationLabel(level: VerificationLevel): String = when (level) {
    VerificationLevel.UNVERIFIED -> "UNVERIFIED（未核验）"
    else -> level.name
}

private fun freshnessLabel(freshness: DataPackFreshness): String = when (freshness) {
    DataPackFreshness.CURRENT -> "当前有效"
    DataPackFreshness.REVIEW_DUE -> "待重新核验"
}
