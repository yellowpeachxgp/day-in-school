package cn.edu.haut.campus.feature.settings.library.seat.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.campusservices.BookingExecutionMode
import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper
import cn.edu.haut.campus.core.campusservices.ComputedTripleSchedule
import cn.edu.haut.campus.core.campusservices.DualEngineReservationPlanner
import cn.edu.haut.campus.core.campusservices.cleanNullLiteral
import cn.edu.haut.campus.core.campusservices.cleanNullableLiteral
import cn.edu.haut.campus.core.database.LibraryBookingPlanEntity
import cn.edu.haut.campus.core.database.LocalSeatPermissionSnapshot
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.components.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.components.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.settings.R
import java.time.LocalDate

/**
 * 预约提醒确认与三阶段时间线（T−30 初检 / T−5 复检 / T 到达）卡片。
 *
 * 严格遵守 AGENTS §6 与 SYSTEM_CONTRACT §I.1：
 * - 显式呈现 T−30 初检、T−5 复检与 T 到达三个独立持久节点；
 * - 明确声明通知仅用于到点提醒、不作为后台保活机制；
 * - 所有主/次恢复按钮均满足 >= 48dp 无障碍热区与 200% 自适应堆叠。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibrarySeatConfirmAndPermissionsCard(
    permissionSnapshot: LocalSeatPermissionSnapshot,
    isReferenceLayout: Boolean,
    computedScheduleResult: Result<ComputedTripleSchedule>,
    targetDate: LocalDate,
    targetTimeText: String,
    selectedRepeatDays: Int,
    roomLabel: String,
    selectedSeatNames: List<String>,
    canCreatePlan: Boolean,
    showPermissionActivationDialog: Boolean,
    onTestNotification: () -> Unit,
    onRequestExactAlarm: () -> Unit,
    onRequestIgnoreBattery: () -> Unit,
    onRequestNotification: () -> Unit,
    onTriggerCreatePlan: () -> Unit,
    onOpenOfficialSelection: () -> Unit,
    onConfirmPermissionDialogProceed: () -> Unit,
    onDismissPermissionDialog: () -> Unit,
    modifier: Modifier = Modifier
) {
    XPeachCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            Text(
                text = "确认到点提醒",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() }
            )
            XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = if (permissionSnapshot.allReady) {
                        "本机预约提醒权限已就绪"
                    } else {
                        "本机预约提醒权限（待开启 ${permissionSnapshot.missingCount} 项）"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (permissionSnapshot.allReady) {
                        XPeachTheme.readablePrimary
                    } else {
                        MaterialTheme.colorScheme.error
                    }
                )
                CampusTextButton(
                    label = "测试通知",
                    onClick = onTestNotification
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                XPeachFilterPill(
                    label = if (permissionSnapshot.exactAlarmAllowed) "✓ 精准闹钟" else "开启精准闹钟 →",
                    selected = permissionSnapshot.exactAlarmAllowed,
                    compact = true,
                    onClick = onRequestExactAlarm
                )
                XPeachFilterPill(
                    label = if (permissionSnapshot.ignoringBatteryOptimizations) "✓ 后台白名单" else "加入后台白名单 →",
                    selected = permissionSnapshot.ignoringBatteryOptimizations,
                    compact = true,
                    onClick = onRequestIgnoreBattery
                )
                XPeachFilterPill(
                    label = if (permissionSnapshot.notificationGranted) "✓ 结果通知" else "开启结果通知 →",
                    selected = permissionSnapshot.notificationGranted,
                    compact = true,
                    onClick = onRequestNotification
                )
            }

            Text(
                text = stringResource(R.string.settings_libtools_seat_notify_boundary_hint),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)

            if (isReferenceLayout) {
                Text(
                    text = "已选的是座位偏好，目标日可用性未知。到点请前往学校官方入口查询并预约。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            computedScheduleResult.fold(
                onSuccess = { calc ->
                    val repeatSummary = if (selectedRepeatDays > 1) " · 连续 $selectedRepeatDays 天" else ""
                    val precheckTime = DualEngineReservationPlanner.formatEpochToShanghaiHms(calc.precheckAtEpochMillis)
                    val finalCheckTime = DualEngineReservationPlanner.formatEpochToShanghaiHms(calc.finalCheckAtEpochMillis)
                    val targetHms = DualEngineReservationPlanner.formatLocalTimeHms(calc.targetLocalTime)

                    Text(
                        text = "已选：$targetDate $targetTimeText$repeatSummary · ${roomLabel.ifBlank { "未选自习室" }} · ${
                            if (selectedSeatNames.isEmpty()) "未选座位" else "${selectedSeatNames.joinToString("、")}号座"
                        }",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = XPeachTheme.readablePrimary
                    )

                    XPeachWell(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("library_seat_triple_timeline_preview")
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                            Text(
                                text = stringResource(R.string.settings_libtools_seat_timeline_title),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                            ) {
                                XPeachStatusBadge(
                                    text = "${stringResource(R.string.settings_libtools_seat_stage_precheck)} $precheckTime",
                                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                                XPeachStatusBadge(
                                    text = "${stringResource(R.string.settings_libtools_seat_stage_final_check)} $finalCheckTime",
                                    containerColor = XPeachTheme.warnContainer,
                                    contentColor = XPeachTheme.onWarnContainer
                                )
                                XPeachStatusBadge(
                                    text = "${stringResource(R.string.settings_libtools_seat_stage_fire)} $targetHms",
                                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                                    contentColor = XPeachTheme.readablePrimary
                                )
                            }
                            Text(
                                text = "将于 $precheckTime 执行 T−30 初检、$finalCheckTime 执行 T−5 复检，并在 $targetHms 发送到点提醒${
                                    if (selectedRepeatDays > 1) "（连续 $selectedRepeatDays 天）" else ""
                                }。",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                onFailure = { err ->
                    Text(
                        text = err.message ?: "所选时间已过，请切换为明天或选择更晚时间",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            )

            CampusServicesAdaptiveActionPair(
                primary = { btnMod ->
                    CampusPrimaryButton(
                        label = "开启到点提醒",
                        enabled = computedScheduleResult.isSuccess && canCreatePlan,
                        onClick = onTriggerCreatePlan,
                        modifier = btnMod
                    )
                },
                secondary = { btnMod ->
                    CampusTonalButton(
                        label = "前往学校选座",
                        onClick = onOpenOfficialSelection,
                        modifier = btnMod
                    )
                }
            )
        }
    }

    if (showPermissionActivationDialog) {
        XPeachAlertDialog(
            onDismissRequest = onDismissPermissionDialog,
            title = { Text("开启本机预约提醒权限") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    Text(
                        text = "开启以下权限可在息屏时按时收到 T−30 初检、T−5 复检与到点提醒（通知不替代后台保活）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (!permissionSnapshot.exactAlarmAllowed) {
                        CampusTonalButton(
                            label = "1. 开启精准闹钟权限",
                            onClick = onRequestExactAlarm,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (!permissionSnapshot.ignoringBatteryOptimizations) {
                        CampusTonalButton(
                            label = "2. 允许后台无限制运行",
                            onClick = onRequestIgnoreBattery,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    if (!permissionSnapshot.notificationGranted) {
                        CampusTonalButton(
                            label = "3. 开启预约提醒通知",
                            onClick = onRequestNotification,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                CampusPrimaryButton(
                    label = "继续开启定时提醒",
                    onClick = onConfirmPermissionDialogProceed
                )
            },
            dismissButton = {
                CampusTextButton(
                    label = "稍后",
                    onClick = onDismissPermissionDialog
                )
            }
        )
    }
}

/**
 * 已保存的定时选座/提醒任务列表卡片（展示每个任务的 T−30 初检 / T−5 复检状态与恢复操作）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibrarySeatScheduledPlansCard(
    bookingPlans: List<LibraryBookingPlanEntity>,
    onOpenOfficialManagement: () -> Unit,
    busyPlanIds: Set<String>,
    onStopPlan: (LibraryBookingPlanEntity) -> Unit,
    onVerifyUnknownPlan: (LibraryBookingPlanEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    XPeachCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            Text(
                text = "定时任务 (${bookingPlans.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() }
            )
            if (bookingPlans.isEmpty()) {
                Text(
                    text = "暂无定时任务",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    bookingPlans.forEachIndexed { idx, plan ->
                        if (idx > 0) {
                            XPeachInsetDivider(verticalPadding = SpacingTokens.Md)
                        }
                        LibrarySeatScheduledPlanItem(
                            plan = plan,
                            onOpenOfficialManagement = onOpenOfficialManagement,
                            busy = plan.id in busyPlanIds,
                            onStopPlan = onStopPlan,
                            onVerifyUnknownPlan = onVerifyUnknownPlan
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LibrarySeatScheduledPlanItem(
    plan: LibraryBookingPlanEntity,
    onOpenOfficialManagement: () -> Unit,
    busy: Boolean,
    onStopPlan: (LibraryBookingPlanEntity) -> Unit,
    onVerifyUnknownPlan: (LibraryBookingPlanEntity) -> Unit
) {
    val simulated = plan.externalBookingId?.startsWith("haut_mock_") == true
    val friendlyStatus = if (busy) "处理中" else when (plan.status) {
        "ARMED", "PRECHECK_OK", "FINAL_CHECK_OK" ->
            if (plan.executionMode == BookingExecutionMode.CLOUD_HOSTED.wireName) "云端排队" else "等待提醒"
        "EXECUTING" -> "正在执行"
        "CONFIRMED" -> "预约已确认"
        "DELEGATION_STOPPED_SCHOOL_CONFIRMED" -> "委托已停·预约已成"
        "SCHOOL_CANCELLED" -> "已退座释放"
        "CANCEL_RESULT_UNKNOWN" -> "退座待核对"
        "RESULT_UNKNOWN" -> if (plan.fireStatus == "STOP_PROCESSING") "云端处理中" else "结果待查"
        "DELEGATION_STOPPED_RESULT_UNKNOWN" -> "结果待查"
        "NEEDS_RECONFIRMATION" -> "待重确认授权"
        "REMINDER_SENT" -> "已发送提醒"
        "EXPIRED" -> "已过窗口"
        "FAILED" -> "未抢到"
        "CANCELLED" -> "已停止"
        else -> "状态待核实"
    }
    val friendlyMode = when (plan.executionMode) {
        "CLOUD_HOSTED" -> "既有云端计划"
        "NOTIFICATION_ONLY", "MANUAL_REMINDER" -> "到点提醒"
        else -> "本机预约提醒"
    }
    val cleanAreaName = plan.preferredAreaName.cleanNullLiteral("图书馆自习区")
    val cleanSeatLabel = plan.preferredSeatLabel.cleanNullLiteral("未指定")
    val cleanDiag = when {
        simulated -> "模拟记录，仅供演练"
        plan.status == "DELEGATION_STOPPED_RESULT_UNKNOWN" -> "委托结果待查，请核实学校和云端记录"
        else -> plan.lastDiagnosticMessage.cleanNullableLiteral() ?: "等待预约时间"
    }
    val repeatBadge = if (plan.repeatDays > 1 && plan.remainingDays > 0) {
        " · 连续${plan.repeatDays}天(剩${plan.remainingDays}天)"
    } else {
        ""
    }
    val actionPresentation = remember(plan.status, plan.fireStatus, plan.externalBookingId) {
        CampusCloudOidcHelper.resolveBookingPlanActions(
            status = plan.status,
            fireStatus = plan.fireStatus,
            hasExternalBookingId = !plan.externalBookingId.isNullOrBlank()
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            Text(
                text = "${plan.targetLocalDate} ${plan.targetLocalTime} · $cleanAreaName$repeatBadge",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold
            )
            XPeachStatusBadge(
                text = if (simulated) "模拟 · $friendlyStatus" else friendlyStatus,
                containerColor = when (plan.status) {
                    "CONFIRMED", "REMINDER_SENT" -> XPeachTheme.successContainer
                    "DELEGATION_STOPPED_SCHOOL_CONFIRMED", "NEEDS_RECONFIRMATION",
                    "RESULT_UNKNOWN", "DELEGATION_STOPPED_RESULT_UNKNOWN", "CANCEL_RESULT_UNKNOWN" ->
                        MaterialTheme.colorScheme.tertiaryContainer
                    "FAILED", "CANCELLED", "SCHOOL_CANCELLED", "EXPIRED" -> XPeachTheme.dangerContainer
                    else -> MaterialTheme.colorScheme.secondaryContainer
                },
                contentColor = when (plan.status) {
                    "CONFIRMED", "REMINDER_SENT" -> XPeachTheme.onSuccessContainer
                    "DELEGATION_STOPPED_SCHOOL_CONFIRMED", "NEEDS_RECONFIRMATION",
                    "RESULT_UNKNOWN", "DELEGATION_STOPPED_RESULT_UNKNOWN", "CANCEL_RESULT_UNKNOWN" ->
                        MaterialTheme.colorScheme.onTertiaryContainer
                    "FAILED", "CANCELLED", "SCHOOL_CANCELLED", "EXPIRED" -> XPeachTheme.onDangerContainer
                    else -> MaterialTheme.colorScheme.onSecondaryContainer
                }
            )
        }

        Text(
            text = "$friendlyMode · 已选座位：$cleanSeatLabel",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            val precheckLabel = formatStageStatusLabel("T−30初检", plan.precheckStatus)
            val finalCheckLabel = formatStageStatusLabel("T−5复检", plan.finalCheckStatus)
            XPeachStatusBadge(
                text = precheckLabel,
                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
            XPeachStatusBadge(
                text = finalCheckLabel,
                containerColor = XPeachTheme.warnContainer,
                contentColor = XPeachTheme.onWarnContainer
            )
        }

        Text(
            text = cleanDiag,
            style = MaterialTheme.typography.labelSmall,
            color = XPeachTheme.readablePrimary
        )

        val cautionText = if (simulated) null else when (plan.status) {
            "DELEGATION_STOPPED_SCHOOL_CONFIRMED" -> "如需退座，请在学校官方页面手动办理"
            "RESULT_UNKNOWN", "DELEGATION_STOPPED_RESULT_UNKNOWN" -> "请核实学校记录，核实前不要重复提交"
            else -> actionPresentation.cautionCaption
        }
        cautionText?.let { caution ->
            Text(
                text = caution,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        when {
            busy -> Text("正在核实任务状态…", style = MaterialTheme.typography.labelSmall)
            plan.status == "CANCEL_RESULT_UNKNOWN" -> {
                if (plan.needsReadOnlyVerification()) {
                    CampusOutlinedButton(label = "刷新核实状态", onClick = { onVerifyUnknownPlan(plan) })
                }
                if (!simulated) CampusTextButton(label = "前往学校管理座位", onClick = onOpenOfficialManagement)
            }
            plan.status in setOf("CONFIRMED", "DELEGATION_STOPPED_SCHOOL_CONFIRMED") && !simulated -> {
                CampusOutlinedButton(
                    label = "前往学校管理座位",
                    onClick = onOpenOfficialManagement
                )
            }
            plan.status in setOf("RESULT_UNKNOWN", "DELEGATION_STOPPED_RESULT_UNKNOWN") -> {
                CampusOutlinedButton(
                    label = "刷新核实状态",
                    onClick = { onVerifyUnknownPlan(plan) }
                )
            }
            plan.status == "EXECUTING" || plan.fireStatus.startsWith("DISPATCH_INTENT") -> {
                CampusOutlinedButton(
                    label = "停止委托",
                    onClick = { onStopPlan(plan) }
                )
            }
            plan.status in setOf("ARMED", "PRECHECK_OK", "FINAL_CHECK_OK", "NEEDS_RECONFIRMATION") -> {
                CampusTextButton(
                    label = actionPresentation.secondaryButtonLabel ?: "取消排队委托",
                    onClick = { onStopPlan(plan) }
                )
            }
        }
    }
}

internal fun LibraryBookingPlanEntity.needsReadOnlyVerification(): Boolean =
    executionMode == BookingExecutionMode.CLOUD_HOSTED.wireName &&
        status in setOf("RESULT_UNKNOWN", "DELEGATION_STOPPED_RESULT_UNKNOWN", "CANCEL_RESULT_UNKNOWN")

private fun formatStageStatusLabel(prefix: String, rawStatus: String): String {
    val label = when {
        rawStatus.contains("OK", ignoreCase = true) || rawStatus.contains("DONE", ignoreCase = true) -> "已通过"
        rawStatus.equals("ARMED", ignoreCase = true) -> "已排程"
        rawStatus.equals("PENDING", ignoreCase = true) -> "待触发"
        rawStatus.contains("FAIL", ignoreCase = true) -> "异常"
        rawStatus.equals("CANCELLED", ignoreCase = true) -> "已取消"
        else -> "待核对"
    }
    return "$prefix · $label"
}
