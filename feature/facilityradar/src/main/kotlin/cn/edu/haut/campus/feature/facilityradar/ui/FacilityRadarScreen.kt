package cn.edu.haut.campus.feature.facilityradar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.facility.FacilityStatusMetric
import cn.edu.haut.campus.core.facility.FacilityObservationState
import cn.edu.haut.campus.feature.facilityradar.FacilityReminderAvailability
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarItemUi
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarStatus
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarUiAction
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarUiState
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarViewMode
import cn.edu.haut.campus.feature.facilityradar.state.FacilityTimerDraft

/** 阶段 S 骨架屏：信息架构与状态完整，视觉打磨归 N-09。 */
@Composable
fun FacilityRadarScreen(
    state: FacilityRadarUiState,
    onAction: (FacilityRadarUiAction) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { onAction(FacilityRadarUiAction.BackClicked) }) { Text("返回") }
            Column(modifier = Modifier.weight(1f)) {
                Text("设施雷达", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("用户上报聚合 · 非官方实时状态", style = MaterialTheme.typography.bodySmall)
            }
            TextButton(onClick = { onAction(FacilityRadarUiAction.RetryClicked) }) { Text("刷新") }
        }
        if (state.working) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        StatusBanner(state, onAction)
        FilterSection(state, onAction)
        ViewModeSection(state, onAction)
        when (state.viewMode) {
            FacilityRadarViewMode.LIST -> FacilityList(state, onAction)
            FacilityRadarViewMode.MAP -> FacilityMap(state, onAction)
        }
        state.selectedEntry?.let { entry -> DetailSection(entry, state, onAction) }
        TimerSection(state, onAction)
    }
    state.timerDraft?.let { TimerEditor(it, state.working, onAction) }
}

@Composable
private fun StatusBanner(state: FacilityRadarUiState, onAction: (FacilityRadarUiAction) -> Unit) {
    val message = state.errorMessage ?: state.notice ?: when (state.status) {
        FacilityRadarStatus.LOADING -> "正在加载设施目录与状态…"
        FacilityRadarStatus.EMPTY -> "当前筛选下没有设施"
        FacilityRadarStatus.CONTENT -> null
        FacilityRadarStatus.PARTIAL -> "部分状态不可用，已保留可核验内容"
        FacilityRadarStatus.STALE -> "状态快照可能陈旧；TTL 过期仍显示未知"
        FacilityRadarStatus.ERROR_RETRYABLE -> "加载失败，可重试"
        FacilityRadarStatus.ERROR_TERMINAL -> "响应不符合契约，已停止展示该云端数据"
        FacilityRadarStatus.NEEDS_PERMISSION -> "当前账号没有设施状态权限"
        FacilityRadarStatus.NEEDS_LOGIN -> "需要登录校园云账号后查看或上报状态"
        FacilityRadarStatus.OFFLINE -> "网络不可用；本地目录可见，云端状态需重试"
        FacilityRadarStatus.UNSUPPORTED -> "当前学校或开关不支持设施雷达"
    } ?: return
    Card {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(message, style = MaterialTheme.typography.bodyMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.status == FacilityRadarStatus.NEEDS_LOGIN) Button(onClick = { onAction(FacilityRadarUiAction.LoginRequested) }) { Text("去登录") }
                if (state.status == FacilityRadarStatus.NEEDS_PERMISSION) OutlinedButton(onClick = { onAction(FacilityRadarUiAction.PermissionRequested) }) { Text("了解权限") }
                if (state.status in setOf(FacilityRadarStatus.OFFLINE, FacilityRadarStatus.ERROR_RETRYABLE)) OutlinedButton(onClick = { onAction(FacilityRadarUiAction.RetryClicked) }) { Text("重试") }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterSection(state: FacilityRadarUiState, onAction: (FacilityRadarUiAction) -> Unit) {
    OutlinedTextField(
        value = state.query,
        onValueChange = { onAction(FacilityRadarUiAction.QueryChanged(it)) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text("搜索设施、位置或类型") },
        singleLine = true,
    )
    if (state.availableTypes.isNotEmpty()) {
        Text("设施类型", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SmallChoice("全部", state.selectedType == null) { onAction(FacilityRadarUiAction.TypeFilterSelected(null)) }
            state.availableTypes.forEach { (key, label) ->
                SmallChoice(label, state.selectedType == key) { onAction(FacilityRadarUiAction.TypeFilterSelected(key)) }
            }
        }
    }
    if (state.availableCapabilities.isNotEmpty()) {
        Text("能力筛选", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            SmallChoice("不限", state.selectedCapability == null) { onAction(FacilityRadarUiAction.CapabilityFilterSelected(null)) }
            state.availableCapabilities.take(10).forEach { (key, label) ->
                SmallChoice(label, state.selectedCapability == key) { onAction(FacilityRadarUiAction.CapabilityFilterSelected(key)) }
            }
        }
    }
}

@Composable
private fun SmallChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    val colors = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant
    Text(
        text = label,
        modifier = Modifier
            .background(colors, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp),
        style = MaterialTheme.typography.labelMedium,
    )
}

@Composable
private fun ViewModeSection(state: FacilityRadarUiState, onAction: (FacilityRadarUiAction) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SmallChoice("列表", state.viewMode == FacilityRadarViewMode.LIST) { onAction(FacilityRadarUiAction.ViewModeSelected(FacilityRadarViewMode.LIST)) }
        SmallChoice("地图", state.viewMode == FacilityRadarViewMode.MAP) { onAction(FacilityRadarUiAction.ViewModeSelected(FacilityRadarViewMode.MAP)) }
    }
}

@Composable
private fun FacilityList(state: FacilityRadarUiState, onAction: (FacilityRadarUiAction) -> Unit) {
    if (state.status == FacilityRadarStatus.LOADING) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp)); Text("加载中…")
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        state.entries.forEach { entry -> FacilityCard(entry, entry.placeRef == state.selectedPlaceRef, onAction) }
    }
}

@Composable
private fun FacilityCard(entry: FacilityRadarItemUi, selected: Boolean, onAction: (FacilityRadarUiAction) -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onAction(FacilityRadarUiAction.FacilitySelected(entry.placeRef)) },
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(entry.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text(entry.typeLabel + " · " + entry.locationLabel, style = MaterialTheme.typography.bodySmall)
                }
                TextButton(onClick = { onAction(FacilityRadarUiAction.FavoriteToggled(entry.placeRef)) }) { Text(if (entry.favorite) "已收藏" else "收藏") }
            }
            Text(entry.primaryStatusLabel, color = statusColor(entry.primaryUnknown, entry.primaryContested), fontWeight = FontWeight.Medium)
            if (entry.capabilityLabels.isNotEmpty()) Text("能力：" + entry.capabilityLabels.joinToString("、"), style = MaterialTheme.typography.bodySmall)
            if (entry.subscribed) Text("已订阅状态变化", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            entry.activeTimer?.let { Text(it.label + " · " + it.dueLabel, style = MaterialTheme.typography.bodySmall) }
            if (selected) Text("已选中", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun FacilityMap(state: FacilityRadarUiState, onAction: (FacilityRadarUiAction) -> Unit) {
    Card {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("校园设施示意雷达图", fontWeight = FontWeight.SemiBold)
            Text("按设施坐标相对投影；用于状态发现，不作为精确导航。", style = MaterialTheme.typography.bodySmall)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(300.dp)
                    .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(16.dp)),
            ) {
                state.entries.forEach { entry ->
                    val x = entry.mapX
                    val y = entry.mapY
                    if (x != null && y != null) {
                        Box(
                            modifier = Modifier
                                .offset(x = maxWidth * x - 9.dp, y = maxHeight * y - 9.dp)
                                .size(18.dp)
                                .background(statusColor(entry.primaryUnknown, entry.primaryContested), CircleShape)
                                .clickable { onAction(FacilityRadarUiAction.FacilitySelected(entry.placeRef)) },
                        )
                    }
                }
            }
            state.entries.filter { it.mapX != null }.take(5).forEach { entry ->
                Text("● " + entry.name + " · " + entry.primaryStatusLabel, style = MaterialTheme.typography.bodySmall, color = statusColor(entry.primaryUnknown, entry.primaryContested))
            }
        }
    }
}

@Composable
private fun statusColor(unknown: Boolean, contested: Boolean): Color = when {
    contested -> Color(0xFFB26A00)
    unknown -> Color(0xFF687076)
    else -> Color(0xFF16794C)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailSection(entry: FacilityRadarItemUi, state: FacilityRadarUiState, onAction: (FacilityRadarUiAction) -> Unit) {
    Card {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("设施详情", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(entry.name + " · " + entry.locationLabel)
            Text(entry.provenanceLabel, style = MaterialTheme.typography.bodySmall)
            if (entry.cloudUnverifiable) {
                Text("云端未返回或未登记该设施，当前状态不可核验；这不等同于已登记但无近期上报。", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            }
            entry.openingHours?.let { Text("开放时间：$it", style = MaterialTheme.typography.bodySmall) }
            entry.priceLabel?.let { Text("价格：$it", style = MaterialTheme.typography.bodySmall) }
            entry.paymentLabel?.let { Text("支付：$it", style = MaterialTheme.typography.bodySmall) }
            entry.instructions?.let { Text("说明：$it", style = MaterialTheme.typography.bodySmall) }
            if (entry.statuses.isEmpty()) {
                Text("状态未知：无近期上报或上报已过期", color = MaterialTheme.colorScheme.outline)
            } else {
                entry.statuses.forEach { status ->
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(status.metricLabel + "：" + status.stateLabel, fontWeight = FontWeight.Medium, color = statusColor(status.unknown, status.contested))
                        Text(status.provenanceLabel + " · " + status.freshnessLabel + " · " + status.reportCountLabel + " · " + status.expiryLabel, style = MaterialTheme.typography.bodySmall)
                        status.divergenceLabel?.let { Text("分歧同时展示：$it", style = MaterialTheme.typography.bodySmall, color = Color(0xFFB26A00)) }
                        status.unknownReasonLabel?.let { Text("未知原因：$it", style = MaterialTheme.typography.bodySmall) }
                    }
                }
            }
            Text("上报状态", fontWeight = FontWeight.SemiBold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FacilityStatusMetric.entries.forEach { metric ->
                    SmallChoice(metric.label, state.reportMetric == metric.wireName) { onAction(FacilityRadarUiAction.ReportMetricSelected(metric.wireName)) }
                }
            }
            val metric = FacilityStatusMetric.fromWire(state.reportMetric)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FacilityObservationState.entries.filter { it.metric == metric }.forEach { item ->
                    SmallChoice(item.label, state.reportState == item.wireName) { onAction(FacilityRadarUiAction.ReportStateSelected(item.wireName)) }
                }
            }
            OutlinedTextField(
                value = state.reportNote,
                onValueChange = { onAction(FacilityRadarUiAction.ReportNoteChanged(it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("备注（可选，最多 280 字）") },
                minLines = 2,
            )
            Text("请勿填写姓名、学号、电话、宿舍床号、人脸/证件信息或他人隐私；备注会作为公开众包证据提交。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            state.detail?.correctionTargetReportId?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("正在追加纠错：$it", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = { onAction(FacilityRadarUiAction.CorrectionCleared) }) { Text("取消纠错") }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(enabled = !state.working, onClick = { onAction(FacilityRadarUiAction.SubmitReportClicked) }) { Text(if (state.detail?.correctionTargetReportId == null) "提交观测" else "追加纠错") }
                if (state.detail?.subscriptionId == null) {
                    OutlinedButton(enabled = !state.working, onClick = { onAction(FacilityRadarUiAction.SubscribeClicked) }) { Text("订阅") }
                } else {
                    OutlinedButton(enabled = !state.working, onClick = { onAction(FacilityRadarUiAction.UnsubscribeClicked) }) { Text("取消订阅") }
                }
                OutlinedButton(enabled = !state.working, onClick = { onAction(FacilityRadarUiAction.StartTimerClicked) }) { Text("手动计时") }
            }
            state.detail?.let { detail ->
                Text(detail.subscriptionLabel, style = MaterialTheme.typography.bodySmall)
                Text("上报历史（只追加纠错，不改写原记录）", fontWeight = FontWeight.SemiBold)
                if (detail.reports.isEmpty()) Text("暂无上报历史", style = MaterialTheme.typography.bodySmall)
                detail.reports.take(8).forEach { report ->
                    Column(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp)).padding(8.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(report.stateLabel + " · " + report.kindLabel, fontWeight = FontWeight.Medium)
                        Text(report.timeLabel + " · " + report.reporterLabel, style = MaterialTheme.typography.bodySmall)
                        Text(report.moderationLabel + (report.correctionLabel?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodySmall)
                        report.note?.let { Text("备注：$it", style = MaterialTheme.typography.bodySmall) }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (report.canCorrect) TextButton(onClick = { onAction(FacilityRadarUiAction.CorrectionStarted(report.reportId)) }) { Text("纠错追加") }
                            if (report.canFlag) TextButton(onClick = { onAction(FacilityRadarUiAction.FlagReportClicked(report.reportId)) }) { Text("举报") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimerEditor(draft: FacilityTimerDraft, working: Boolean, onAction: (FacilityRadarUiAction) -> Unit) {
    AlertDialog(
        onDismissRequest = { if (!working) onAction(FacilityRadarUiAction.DismissTimerEditor) },
        title = { Text(if (draft.timerId == null) "设置手动计时" else "修改手动计时") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(draft.facilityName)
                Text("从现在起算。到时使用本机通知，系统可能延后。", style = MaterialTheme.typography.bodySmall)
                OutlinedTextField(
                    value = draft.minutes,
                    onValueChange = { onAction(FacilityRadarUiAction.TimerMinutesChanged(it)) },
                    label = { Text("时长（分钟）") },
                    modifier = Modifier.testTag("facility-timer-minutes"),
                    supportingText = { Text("1 至 720 分钟") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    enabled = !working,
                    isError = draft.duration == null,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onAction(FacilityRadarUiAction.SaveTimerClicked) },
                enabled = draft.duration != null && !working,
            ) { Text("保存计时") }
        },
        dismissButton = {
            TextButton(
                enabled = !working,
                onClick = { onAction(FacilityRadarUiAction.DismissTimerEditor) },
            ) { Text("返回") }
        },
    )
}

@Composable
private fun TimerSection(state: FacilityRadarUiState, onAction: (FacilityRadarUiAction) -> Unit) {
    if (state.timers.isEmpty()) return
    Card {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("手动计时", fontWeight = FontWeight.SemiBold)
            when (state.reminderAvailability) {
                FacilityReminderAvailability.NOTIFICATIONS_DISABLED -> {
                    Text("通知未开启，计时仍保存在本机。", style = MaterialTheme.typography.bodySmall)
                    TextButton(
                        onClick = { onAction(FacilityRadarUiAction.TimerNotificationSettings) },
                    ) { Text("通知设置") }
                }
                FacilityReminderAvailability.SCHEDULING_FAILED ->
                    Text("提醒暂未安排。计时已保存，可返回页面重试。", style = MaterialTheme.typography.bodySmall)
                FacilityReminderAvailability.READY -> Unit
            }
            for (timer in state.timers) {
                Column {
                    Text(timer.label, style = MaterialTheme.typography.bodyMedium)
                    Text(timer.dueLabel, style = MaterialTheme.typography.bodySmall)
                    Row {
                        TextButton(
                            enabled = !state.working,
                            onClick = { onAction(FacilityRadarUiAction.EditTimerClicked(timer.timerId)) },
                        ) { Text("修改") }
                        TextButton(
                            enabled = !state.working,
                            onClick = { onAction(FacilityRadarUiAction.TimerCompleted(timer.timerId)) },
                        ) { Text("完成") }
                        TextButton(
                            enabled = !state.working,
                            onClick = { onAction(FacilityRadarUiAction.TimerCancelled(timer.timerId)) },
                        ) { Text("取消") }
                    }
                }
            }
        }
    }
}
