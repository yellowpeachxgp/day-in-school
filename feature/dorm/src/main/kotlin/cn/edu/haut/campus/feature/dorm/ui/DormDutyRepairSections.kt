package cn.edu.haut.campus.feature.dorm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.model.Staleness
import cn.edu.haut.campus.feature.dorm.DormDutySwap
import cn.edu.haut.campus.feature.dorm.DormDutyTask
import cn.edu.haut.campus.feature.dorm.DormDutyTaskStatus
import cn.edu.haut.campus.feature.dorm.DormMember
import cn.edu.haut.campus.feature.dorm.DormRepairTicket
import cn.edu.haut.campus.feature.dorm.DormSnapshot
import cn.edu.haut.campus.feature.dorm.R
import cn.edu.haut.campus.feature.dorm.state.DormUiAction
import cn.edu.haut.campus.feature.dorm.state.DormUiState
import cn.edu.haut.campus.feature.dorm.state.DutyLeaveKey

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DutyTab(state: DormUiState, snapshot: DormSnapshot?, onAction: (DormUiAction) -> Unit) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        SectionTitle(
            title = stringResource(R.string.cis_dorm_duty_create_title),
            subtitle = stringResource(R.string.cis_dorm_duty_create_subtitle),
        )
        OutlinedTextField(
            value = state.dutyRotaDraft.title,
            onValueChange = { onAction(DormUiAction.UpdateDutyRotaDraft(state.dutyRotaDraft.copy(title = it.take(80)))) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.cis_dorm_duty_title_label)) },
            singleLine = true,
        )
        Spacer(Modifier.height(SpacingTokens.Md))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
        ) {
            XPeachFilterPill(
                label = stringResource(R.string.cis_dorm_duty_freq_weekly),
                selected = state.dutyRotaDraft.weekly,
                compact = true,
                onClick = { onAction(DormUiAction.UpdateDutyRotaDraft(state.dutyRotaDraft.copy(weekly = true))) },
            )
            XPeachFilterPill(
                label = stringResource(R.string.cis_dorm_duty_freq_daily),
                selected = !state.dutyRotaDraft.weekly,
                compact = true,
                onClick = { onAction(DormUiAction.UpdateDutyRotaDraft(state.dutyRotaDraft.copy(weekly = false))) },
            )
        }
        Spacer(Modifier.height(SpacingTokens.Md))
        CampusPrimaryButton(
            label = stringResource(R.string.cis_dorm_duty_create_action),
            onClick = { onAction(DormUiAction.CreateDutyRota) },
            enabled = !state.actionInFlight && (snapshot?.members?.count { it.isActive } ?: 0) >= 2,
        )
    }

    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            SectionTitle(
                title = stringResource(R.string.cis_dorm_duty_tasks_title),
                subtitle = stringResource(R.string.cis_dorm_duty_tasks_subtitle),
            )
            val tasks = snapshot?.dutyTasks.orEmpty()
            if (cn.edu.haut.campus.feature.dorm.DormPart.TASKS in snapshot?.failedParts.orEmpty()) {
                Text("值日任务未能完整加载，请重试。")
            } else if (tasks.isEmpty()) {
                Text(
                    text = stringResource(R.string.cis_dorm_duty_tasks_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val currentMember = snapshot?.members?.firstOrNull { it.cloudUserId == state.currentCloudUserId && it.isActive }
            val swaps = snapshot?.dutySwaps.orEmpty()
            tasks.forEach { task ->
                val leaveKey = snapshot?.selectedGroupId?.let { DutyLeaveKey(it, task.taskId) }
                key(leaveKey) {
                    DutyTaskRow(
                        task = task,
                        members = snapshot?.members.orEmpty(),
                        currentMember = currentMember,
                        hasOpenSwap = swaps.any { it.dutyTaskId == task.taskId && it.status == "PENDING" },
                        hasAcceptedSwap = swaps.any { it.dutyTaskId == task.taskId && it.status == "ACCEPTED" },
                        leaveKey = leaveKey,
                        leaveReason = leaveKey?.let { state.leaveReasons[it] }.orEmpty(),
                        actionInFlight = state.actionInFlight,
                        onAction = onAction,
                    )
                }
            }
        }
    }

    val pendingSwaps = snapshot?.dutySwaps.orEmpty().filter { it.status == "PENDING" }
    if (pendingSwaps.isNotEmpty()) {
        XPeachCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                SectionTitle(
                    title = stringResource(R.string.cis_dorm_duty_swaps_title),
                    subtitle = stringResource(R.string.cis_dorm_duty_swaps_subtitle),
                )
                val currentMember = snapshot?.members?.firstOrNull { it.cloudUserId == state.currentCloudUserId && it.isActive }
                pendingSwaps.forEach { swap ->
                    DutySwapRow(swap, snapshot?.members.orEmpty(), currentMember, state.actionInFlight, onAction)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DutyTaskRow(
    task: DormDutyTask,
    members: List<DormMember>,
    currentMember: DormMember?,
    hasOpenSwap: Boolean,
    hasAcceptedSwap: Boolean,
    leaveKey: DutyLeaveKey?,
    leaveReason: String,
    actionInFlight: Boolean,
    onAction: (DormUiAction) -> Unit,
) {
    XPeachWell(
        modifier = Modifier.fillMaxWidth(),
        containerColor = XPeachTheme.elevatedWellColor,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
            ) {
                Text(
                    text = task.title + " · " + task.dueDate,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                XPeachStatusBadge(
                    text = dutyStatusLabel(task.status),
                    containerColor = when (task.status) {
                        DormDutyTaskStatus.CONFIRMED -> XPeachTheme.successContainer
                        DormDutyTaskStatus.SKIPPED -> XPeachTheme.warnContainer
                        else -> MaterialTheme.colorScheme.primaryContainer
                    },
                    contentColor = when (task.status) {
                        DormDutyTaskStatus.CONFIRMED -> XPeachTheme.onSuccessContainer
                        DormDutyTaskStatus.SKIPPED -> XPeachTheme.onWarnContainer
                        else -> XPeachTheme.readablePrimary
                    },
                )
            }
            Text("负责人：" + memberLabel(members, task.assignedMemberId), style = MaterialTheme.typography.labelSmall)
            HistoryNote(task.taskId, "完成说明", task.completionNote, legacyTemplate = "骨架 UI 确认完成")
            HistoryNote(task.taskId, "确认说明", task.confirmationNote, legacyTemplate = "骨架 UI 复核确认")
            HistoryNote(task.taskId, "请假原因", task.skipReason, legacyTemplate = "请假且暂无 accepted 代值")
            val canManage = currentMember != null && currentMember.role in setOf("OWNER", "ADMIN")
            val canRequestLeave = canManage && !hasAcceptedSwap && task.status == DormDutyTaskStatus.PENDING
            if (canRequestLeave && leaveKey != null) {
                OutlinedTextField(
                    value = leaveReason,
                    onValueChange = { onAction(DormUiAction.UpdateLeaveReason(leaveKey, it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.cis_dorm_duty_leave_reason_label)) },
                    minLines = 2,
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            ) {
                if (task.status == DormDutyTaskStatus.PENDING) {
                    val isAssignee = currentMember?.memberId == task.assignedMemberId
                    val targets = members.filter { it.isActive && it.memberId != task.assignedMemberId }
                    CampusOutlinedButton(
                        label = if (isAssignee) "完成" else "仅负责人完成",
                        enabled = !actionInFlight && isAssignee,
                        onClick = { onAction(DormUiAction.CompleteDutyTask(task.taskId)) },
                    )
                    for (target in if (hasOpenSwap || hasAcceptedSwap) targets.take(1) else targets) {
                        val canRequest = isAssignee || canManage
                        CampusTextButton(
                            label = if (hasOpenSwap || hasAcceptedSwap) "已有换班" else "请" + target.displayLabel + "代值",
                            enabled = !actionInFlight && canRequest && !hasOpenSwap && !hasAcceptedSwap,
                            onClick = { onAction(DormUiAction.RequestDutySwap(task.taskId, target.memberId)) },
                        )
                    }
                    if (canRequestLeave && leaveKey != null) {
                        CampusTextButton(
                            label = "请假",
                            enabled = !actionInFlight && leaveReason.isNotBlank(),
                            onClick = { onAction(DormUiAction.SkipDutyTask(leaveKey)) },
                        )
                    }
                } else if (task.status == DormDutyTaskStatus.COMPLETED) {
                    val canConfirm = currentMember != null && currentMember.memberId != task.assignedMemberId
                    CampusOutlinedButton(
                        label = if (canConfirm) "确认完成" else "需其他成员确认",
                        enabled = !actionInFlight && canConfirm,
                        onClick = { onAction(DormUiAction.ConfirmDutyTask(task.taskId)) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DutySwapRow(
    swap: DormDutySwap,
    members: List<DormMember>,
    currentMember: DormMember?,
    actionInFlight: Boolean,
    onAction: (DormUiAction) -> Unit,
) {
    XPeachWell(
        modifier = Modifier.fillMaxWidth(),
        containerColor = XPeachTheme.elevatedWellColor,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
            Text(
                text = memberLabel(members, swap.requestedByMemberId) + " 请求 " + memberLabel(members, swap.targetMemberId) +
                    (if (swap.type == "COVER") " 代值" else " 换班"),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            HistoryNote(
                swap.swapId,
                "原因",
                swap.reason,
                legacyTemplate = if (swap.type == "COVER") "骨架 UI 发起单次代值请求" else null,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            ) {
                val canAcceptOrReject = currentMember != null &&
                    (currentMember.memberId == swap.targetMemberId || currentMember.role in setOf("OWNER", "ADMIN"))
                val canCancel = currentMember?.memberId == swap.requestedByMemberId
                CampusPrimaryButton(
                    label = "接受",
                    enabled = !actionInFlight && canAcceptOrReject,
                    onClick = { onAction(DormUiAction.ResolveDutySwap(swap.swapId, "ACCEPT")) },
                )
                CampusOutlinedButton(
                    label = "拒绝",
                    enabled = !actionInFlight && canAcceptOrReject,
                    onClick = { onAction(DormUiAction.ResolveDutySwap(swap.swapId, "REJECT")) },
                )
                CampusTextButton(
                    label = "取消",
                    enabled = !actionInFlight && canCancel,
                    onClick = { onAction(DormUiAction.ResolveDutySwap(swap.swapId, "CANCEL")) },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RepairTab(state: DormUiState, snapshot: DormSnapshot?, onAction: (DormUiAction) -> Unit) {
    val draft = state.repairDraft
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        SectionTitle(
            title = stringResource(R.string.cis_dorm_repair_create_title),
            subtitle = stringResource(R.string.cis_dorm_repair_create_subtitle),
        )
        OutlinedTextField(
            value = draft.title,
            onValueChange = { onAction(DormUiAction.UpdateRepairDraft(draft.copy(title = it.take(120)))) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.cis_dorm_repair_title_label)) },
            singleLine = true,
        )
        Spacer(Modifier.height(SpacingTokens.Md))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
        ) {
            repairCategoryLabels.forEach { (category, label) ->
                XPeachFilterPill(
                    label = label,
                    selected = draft.category == category,
                    compact = true,
                    onClick = { onAction(DormUiAction.UpdateRepairDraft(draft.copy(category = category))) },
                )
            }
        }
        Spacer(Modifier.height(SpacingTokens.Md))
        OutlinedTextField(
            value = draft.locationText,
            onValueChange = { onAction(DormUiAction.UpdateRepairDraft(draft.copy(locationText = it.take(120)))) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.cis_dorm_repair_location_label)) },
            singleLine = true,
        )
        Spacer(Modifier.height(SpacingTokens.Md))
        OutlinedTextField(
            value = draft.description,
            onValueChange = { onAction(DormUiAction.UpdateRepairDraft(draft.copy(description = it.take(2000)))) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.cis_dorm_repair_desc_label)) },
            minLines = 3,
        )
        Spacer(Modifier.height(SpacingTokens.Md))
        CampusPrimaryButton(
            label = stringResource(R.string.cis_dorm_repair_create_action),
            onClick = { onAction(DormUiAction.SubmitRepairTicket) },
            enabled = !state.actionInFlight && snapshot?.staleness != Staleness.STALE,
        )
    }

    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            SectionTitle(
                title = stringResource(R.string.cis_dorm_repair_list_title),
                subtitle = stringResource(R.string.cis_dorm_repair_list_subtitle),
            )
            val repairs = snapshot?.repairs.orEmpty()
            if (repairs.isEmpty()) {
                Text(
                    text = stringResource(R.string.cis_dorm_repair_list_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val currentMember = snapshot?.members?.firstOrNull { it.cloudUserId == state.currentCloudUserId && it.isActive }
            repairs.forEach { repair ->
                RepairRow(repair, snapshot?.members.orEmpty(), currentMember, state.actionInFlight, onAction)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RepairRow(
    repair: DormRepairTicket,
    members: List<DormMember>,
    currentMember: DormMember?,
    actionInFlight: Boolean,
    onAction: (DormUiAction) -> Unit,
) {
    XPeachWell(
        modifier = Modifier.fillMaxWidth(),
        containerColor = XPeachTheme.elevatedWellColor,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
            ) {
                Text(
                    text = repair.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                XPeachStatusBadge(
                    text = repairStatusLabel(repair.status),
                    containerColor = when (repair.status) {
                        "RESOLVED", "CLOSED" -> XPeachTheme.successContainer
                        "REJECTED" -> XPeachTheme.dangerContainer
                        else -> MaterialTheme.colorScheme.primaryContainer
                    },
                    contentColor = when (repair.status) {
                        "RESOLVED", "CLOSED" -> XPeachTheme.onSuccessContainer
                        "REJECTED" -> XPeachTheme.onDangerContainer
                        else -> XPeachTheme.readablePrimary
                    },
                )
            }
            Text(
                text = repair.locationText + " · " + (repairCategoryLabels[repair.category] ?: repair.category),
                style = MaterialTheme.typography.labelSmall,
            )
            Text(text = repair.description, style = MaterialTheme.typography.bodySmall)
            Text("报修时间 " + repair.createdAt + "　最近更新 " + repair.updatedAt, style = MaterialTheme.typography.labelSmall)
            Text(
                text = "报告人 " + memberLabel(members, repair.reporterMemberId) +
                    (repair.assignedMemberId?.let { " · 协调人 " + memberLabel(members, it) } ?: ""),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HistoryNote(repair.repairId, "处理备注", repair.resolutionNote, legacyTemplate = "骨架 UI 状态流转")
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            ) {
                val canManage = (currentMember?.role ?: "") in setOf("OWNER", "ADMIN")
                val transitions = nextRepairTransitions(repair.status).filter { it != "CLOSED" || repair.reviewId != null }
                transitions.forEach { next ->
                    CampusOutlinedButton(
                        label = repairStatusLabel(next),
                        enabled = !actionInFlight && canManage,
                        onClick = { onAction(DormUiAction.TransitionRepair(repair.repairId, next)) },
                    )
                }
                if (repair.status == "RESOLVED" && repair.reviewId == null) {
                    val canReview = currentMember?.memberId == repair.reporterMemberId
                    if (canReview) {
                        (1..5).forEach { rating ->
                            CampusTextButton(
                                label = stringResource(R.string.cis_dorm_repair_rating_option, rating),
                                contentDescription = stringResource(R.string.cis_dorm_repair_a11y_rating, rating),
                                enabled = !actionInFlight,
                                onClick = { onAction(DormUiAction.ReviewRepair(repair.repairId, rating)) },
                            )
                        }
                    } else {
                        CampusTextButton(
                            label = stringResource(R.string.cis_dorm_repair_awaiting_review),
                            enabled = false,
                            onClick = {},
                        )
                    }
                }
            }
        }
    }
}
