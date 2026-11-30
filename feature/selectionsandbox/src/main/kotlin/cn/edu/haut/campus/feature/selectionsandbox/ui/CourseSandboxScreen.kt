package cn.edu.haut.campus.feature.selectionsandbox.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxStatus
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxUiAction
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxUiState
import cn.edu.haut.campus.feature.selectionsandbox.state.GeneratedPlanUi
import cn.edu.haut.campus.feature.selectionsandbox.state.LocalCandidatesUi
import cn.edu.haut.campus.feature.selectionsandbox.state.SavedScenarioUi

/** W3-03 选课沙盘骨架 UI：M3 默认组件、完整 11 态入口，不做视觉打磨。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CourseSandboxScreen(
    state: CourseSandboxUiState,
    onAction: (CourseSandboxUiAction) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("选课沙盘") },
                navigationIcon = {
                    TextButton(onClick = { onAction(CourseSandboxUiAction.BackClicked) }) { Text("返回") }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            state.notice?.let { NoticeCard(it, error = false, onDismiss = { onAction(CourseSandboxUiAction.DismissNotice) }) }
            state.errorMessage?.let { NoticeCard(it, error = true, onDismiss = null) }
            when (state.status) {
                CourseSandboxStatus.LOADING -> LoadingCard()
                CourseSandboxStatus.EMPTY,
                CourseSandboxStatus.CONTENT,
                CourseSandboxStatus.PARTIAL,
                CourseSandboxStatus.STALE -> SandboxContent(state, onAction)
                else -> StateCard(state, onAction)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SandboxContent(state: CourseSandboxUiState, onAction: (CourseSandboxUiAction) -> Unit) {
    if (state.status == CourseSandboxStatus.PARTIAL || state.status == CourseSandboxStatus.STALE) {
        Text(
            text = if (state.status == CourseSandboxStatus.PARTIAL) "部分数据缺失或失效；页面不会用猜测补齐。" else "目录或培养方案可能已过期，请重新同步后再决策。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    SummaryCard(state)
    if (state.status == CourseSandboxStatus.EMPTY) {
        Card {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("暂无可求解的选课目录", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (state.localCandidates != null) "请录入你想比较的教学班。已有课表用于检测冲突。"
                    else if (state.catalogAvailable) "导入或同步候选教学班后才能求解；已保存的本地草稿不会被自动提交。"
                    else "当前账号暂无已接入的只读候选教学班目录。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    state.localCandidates?.let { LocalCandidatesCard(it, state.working, onAction) }
    if (state.candidateConflictMessages.isNotEmpty()) {
        Card {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("候选与已有课表的冲突", style = MaterialTheme.typography.titleMedium)
                state.candidateConflictMessages.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
        }
    }
    ConstraintEditorCard(state, onAction)
    DraftEvidenceCard(state)
    if (state.generatedPlans.isNotEmpty()) GeneratedPlansCard(state, onAction)
    if (state.emptyOutcomeLabel != null) EmptyOutcomeCard(state.emptyOutcomeLabel)
    if (state.infeasibleStatusLabel != null) InfeasibleCard(state)
    SavedScenariosCard(state, onAction)
    if (state.comparisonScenarios.size >= 2) ComparisonCard(state)
}

@Composable
private fun LocalCandidatesCard(
    editor: LocalCandidatesUi,
    working: Boolean,
    onAction: (CourseSandboxUiAction) -> Unit
) {
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("本地候选教学班", style = MaterialTheme.typography.titleMedium)
            Text(
                "每行按下列顺序输入，用竖线分隔。同一教学班有多个上课时段时分行填写。",
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                "课程名 | 教学班 | 学分 | 星期（1 到 7）| 起节 | 止节 | 周次 | 课程号（可空）| 教室（可空）",
                style = MaterialTheme.typography.bodySmall
            )
            Text("周次可写 1-4,6。容量未知，候选只保存在当前档案和学期。", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(
                value = editor.text,
                onValueChange = { onAction(CourseSandboxUiAction.LocalCandidatesChanged(it)) },
                label = { Text("候选课次") },
                minLines = 2,
                maxLines = 6,
                enabled = !working,
                isError = editor.error != null,
                modifier = Modifier.fillMaxWidth()
            )
            editor.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Text("已保存 ${editor.teachingClassCount} 个本地候选教学班", style = MaterialTheme.typography.bodySmall)
            OutlinedButton(
                onClick = { onAction(CourseSandboxUiAction.SaveLocalCandidatesClicked) },
                enabled = editor.hasChanges && !working
            ) {
                Text("保存本地候选")
            }
        }
    }
}

@Composable
private fun SummaryCard(state: CourseSandboxUiState) {
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("本地选课沙盘", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            val degreeSummary = state.degreeGapCount?.let { count ->
                "培养方案缺口 $count 个 · 可匹配缺口课程 ${state.requirementMatchCount} 门"
            } ?: "培养方案缺口未知"
            Text(
                "学期：" + state.termLabel + " · 草稿 " + state.draftEntryCount + " 门 · " + degreeSummary,
                style = MaterialTheme.typography.bodyMedium
            )
            Text(
                "所有结果只是个人规划草稿：不会自动保存为正式选课、不会向学校系统提交，也不代表学校审核结论。容量、周次、地点或通勤证据不足时会显式标注。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ConstraintEditorCard(state: CourseSandboxUiState, onAction: (CourseSandboxUiAction) -> Unit) {
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("约束编辑", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = state.constraints.creditMinimumInput,
                    onValueChange = { onAction(CourseSandboxUiAction.CreditMinimumChanged(it)) },
                    label = { Text("学分下限") },
                    singleLine = true,
                    enabled = !state.working,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = state.constraints.creditMaximumInput,
                    onValueChange = { onAction(CourseSandboxUiAction.CreditMaximumChanged(it)) },
                    label = { Text("学分上限") },
                    singleLine = true,
                    enabled = !state.working,
                    modifier = Modifier.weight(1f)
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToggleChip("排除满员", state.constraints.excludeFullClasses, !state.working) { onAction(CourseSandboxUiAction.ToggleExcludeFullClasses) }
                ToggleChip("允许容量未知", state.constraints.allowUnknownCapacity, !state.working) { onAction(CourseSandboxUiAction.ToggleAllowUnknownCapacity) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ToggleChip("排除首节", state.constraints.excludeFirstSection, !state.working) { onAction(CourseSandboxUiAction.ToggleExcludeFirstSection) }
                ToggleChip("通勤未知降级", state.constraints.allowUnknownTravel, !state.working) { onAction(CourseSandboxUiAction.ToggleAllowUnknownTravel) }
            }
            ToggleChip("优先毕业所需课程", state.constraints.preferDegreeRequirements, !state.working) { onAction(CourseSandboxUiAction.TogglePreferDegreeRequirements) }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("每日负担阈值：" + state.constraints.maxSectionsPerDay + " 节")
                OutlinedButton(onClick = { onAction(CourseSandboxUiAction.MaxSectionsPerDayChanged(state.constraints.maxSectionsPerDay - 1)) }, enabled = !state.working) { Text("−") }
                OutlinedButton(onClick = { onAction(CourseSandboxUiAction.MaxSectionsPerDayChanged(state.constraints.maxSectionsPerDay + 1)) }, enabled = !state.working) { Text("+") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(2, 3, 5).forEach { count ->
                    FilterChip(
                        selected = state.constraints.maxSolutions == count,
                        onClick = { onAction(CourseSandboxUiAction.MaxSolutionsSelected(count)) },
                        label = { Text(count.toString() + " 个方案") },
                        enabled = !state.working
                    )
                }
            }
            Button(
                onClick = { onAction(CourseSandboxUiAction.SolveClicked) },
                enabled = state.canSolve && !state.working && state.localCandidates?.hasChanges != true
            ) {
                Text(if (state.working) "求解中…" else "求解可行性并生成方案")
            }
        }
    }
}

@Composable
private fun ToggleChip(label: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) }, enabled = enabled)
}

@Composable
private fun DraftEvidenceCard(state: CourseSandboxUiState) {
    if (state.draftConflictMessages.isEmpty() && state.unresolvedDraftMessages.isEmpty() && state.droppedDraftMessages.isEmpty()) return
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text("草稿冲突与失效证据", style = MaterialTheme.typography.titleMedium)
            state.draftConflictMessages.forEach { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            state.unresolvedDraftMessages.forEach { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
            state.droppedDraftMessages.forEach { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

/** 空结果诚实卡片：区分「已证明无非空方案」与「预算内未知」，绝不含糊为零方案。 */
@Composable
private fun EmptyOutcomeCard(label: String) {
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("求解结果说明", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(label, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun GeneratedPlansCard(state: CourseSandboxUiState, onAction: (CourseSandboxUiAction) -> Unit) {
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("本次求解方案", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            state.generatedPlans.forEach { plan -> GeneratedPlanRow(plan, state.working, onAction) }
        }
    }
}

@Composable
private fun GeneratedPlanRow(plan: GeneratedPlanUi, working: Boolean, onAction: (CourseSandboxUiAction) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        HorizontalDivider()
        Text(plan.title + " · " + plan.selectionCount + " 门 · " + plan.creditsLabel, fontWeight = FontWeight.SemiBold)
        Text(plan.early8Label + " · " + plan.gapLabel + " · " + plan.travelLabel + " · " + plan.dailyLoadLabel, style = MaterialTheme.typography.bodySmall)
        Text(plan.requirementLabel + " · " + plan.costLabel, style = MaterialTheme.typography.bodySmall)
        plan.coverages.forEach { Text("缺口覆盖：" + it, style = MaterialTheme.typography.bodySmall) }
        plan.warnings.forEach { Text("不确定证据：" + it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        plan.selections.take(4).forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        OutlinedButton(onClick = { onAction(CourseSandboxUiAction.SaveGeneratedPlanClicked(plan.index)) }, enabled = !working) {
            Text("保存为本地候选方案")
        }
    }
}

@Composable
private fun InfeasibleCard(state: CourseSandboxUiState) {
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("无解解释", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(state.infeasibleStatusLabel.orEmpty(), style = MaterialTheme.typography.bodyMedium)
            // conflictCoreLabels 仅在求解器验证最小冲突集后非空；未验证时 solver 返回空 core，此处自然不显示。
            state.conflictCoreLabels.forEach { Text("最小冲突集：" + it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            state.relaxationHints.forEach { Text("可放松：" + it, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun SavedScenariosCard(state: CourseSandboxUiState, onAction: (CourseSandboxUiAction) -> Unit) {
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("已保存候选方案", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (state.savedScenarios.isEmpty()) {
                Text("还没有保存的方案。求解后显式保存；保存仍只是本地草稿。", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            state.savedScenarios.forEach { scenario -> SavedScenarioRow(scenario, state.working, onAction) }
        }
    }
}

@Composable
private fun SavedScenarioRow(scenario: SavedScenarioUi, working: Boolean, onAction: (CourseSandboxUiAction) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = !working) { onAction(CourseSandboxUiAction.ScenarioCompareToggled(scenario.id)) }
            .padding(vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Text((if (scenario.selectedForCompare) "☑ " else "☐ ") + scenario.title + " · " + scenario.statusLabel, fontWeight = FontWeight.SemiBold)
        Text(scenario.creditsLabel + " · " + scenario.early8Label + " · " + scenario.gapLabel, style = MaterialTheme.typography.bodySmall)
        Text(scenario.travelLabel + " · " + scenario.dailyLoadLabel + " · " + scenario.requirementLabel, style = MaterialTheme.typography.bodySmall)
        Text(scenario.unknownLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("更新：" + scenario.updatedLabel, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { onAction(CourseSandboxUiAction.ExportScenarioClicked(scenario.id)) }, enabled = !working) { Text("导出为草稿") }
            TextButton(onClick = { onAction(CourseSandboxUiAction.DeleteScenarioClicked(scenario.id)) }, enabled = !working) { Text("删除") }
        }
    }
}

@Composable
private fun ComparisonCard(state: CourseSandboxUiState) {
    Card {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("方案对比", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            state.comparisonScenarios.forEach { scenario ->
                HorizontalDivider()
                Text(scenario.title, fontWeight = FontWeight.SemiBold)
                Text(scenario.creditsLabel + " / " + scenario.early8Label + " / " + scenario.gapLabel, style = MaterialTheme.typography.bodySmall)
                Text(scenario.travelLabel + " / " + scenario.dailyLoadLabel + " / " + scenario.requirementLabel, style = MaterialTheme.typography.bodySmall)
                Text(scenario.unknownLabel, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("指标按同一显式教学周网格展开；未知通勤与未知周次不会被当成零成本。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun StateCard(state: CourseSandboxUiState, onAction: (CourseSandboxUiAction) -> Unit) {
    val (title, body) = when (state.status) {
        CourseSandboxStatus.ERROR_RETRYABLE -> "暂时无法使用" to (state.errorMessage ?: "选课目录、求解器或本地存储暂时不可用，可以重试。")
        CourseSandboxStatus.ERROR_TERMINAL -> "无法使用选课沙盘" to (state.errorMessage ?: "本地数据不符合预期，已停止而不是猜测。")
        CourseSandboxStatus.NEEDS_PERMISSION -> "需要权限" to (state.errorMessage ?: "当前账号没有读取所需本地数据的权限。")
        CourseSandboxStatus.NEEDS_LOGIN -> "需要登录" to (state.errorMessage ?: "当前上下文需要登录学校或校园云账号；沙盘本身不提交选课。")
        CourseSandboxStatus.OFFLINE -> "当前离线" to (state.errorMessage ?: "课程目录不可用；已保存方案仍只按本地快照展示。")
        CourseSandboxStatus.UNSUPPORTED -> "暂不支持" to (state.errorMessage ?: "当前学校尚未提供可用的选课目录结构。")
        else -> "状态未知" to "无法确定当前状态。"
    }
    Card {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (state.status == CourseSandboxStatus.ERROR_RETRYABLE || state.status == CourseSandboxStatus.OFFLINE) {
                OutlinedButton(onClick = { onAction(CourseSandboxUiAction.RetryClicked) }) { Text("重试") }
            }
        }
    }
}

@Composable
private fun LoadingCard() {
    Card {
        Row(Modifier.fillMaxWidth().padding(18.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator()
            Spacer(Modifier.width(14.dp))
            Text("正在加载选课草稿、目录与培养方案缺口…")
        }
    }
}

@Composable
private fun NoticeCard(text: String, error: Boolean, onDismiss: (() -> Unit)?) {
    Card {
        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = text,
                modifier = Modifier.weight(1f),
                color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyMedium
            )
            onDismiss?.let { TextButton(onClick = it) { Text("知道了") } }
        }
    }
}
