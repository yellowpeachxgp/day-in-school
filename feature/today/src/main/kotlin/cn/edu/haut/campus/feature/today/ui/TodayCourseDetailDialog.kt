package cn.edu.haut.campus.feature.today.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Snooze
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaFilledTonalButton as FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaOutlinedButton as OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.platform.testTag
import cn.edu.haut.campus.core.model.OccurrenceOverride
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.domain.ReminderPlanner
import cn.edu.haut.campus.core.domain.ReminderPolicyEngine
import cn.edu.haut.campus.core.model.ClassStatus
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import cn.edu.haut.campus.core.model.ReminderEventOverride
import cn.edu.haut.campus.core.model.ReminderTaskDomain
import cn.edu.haut.campus.core.model.ReminderTaskStatus
import cn.edu.haut.campus.core.model.SnoozeOptionEvaluation
import cn.edu.haut.campus.core.model.TimelineOccurrenceState
import cn.edu.haut.campus.feature.today.state.TodayUiAction
import cn.edu.haut.campus.feature.today.state.TodayWriteCompletion
import cn.edu.haut.campus.feature.today.state.TodayWriteKind
import java.time.Instant

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CourseDetailAndSnoozeDialog(
    detailState: TimelineOccurrenceState,
    termId: String,
    snoozeOptions: List<SnoozeOptionEvaluation>,
    actionFeedback: String?,
    globalConfig: cn.edu.haut.campus.core.model.ReminderGlobalConfig,
    activeTask: ReminderTaskDomain?,
    overridesByScope: Map<String, ReminderEventOverride>,
    writeCompletions: Map<String, TodayWriteCompletion>,
    onAction: (TodayUiAction) -> Unit,
    onNavigateToMapWithRoom: (String) -> Unit,
    onNavigateToTimetable: () -> Unit = {},
    occurrenceOverrides: List<OccurrenceOverride> = emptyList(),
    onDismiss: () -> Unit
) {
    val occ = detailState.occurrence
    var room by remember(occ) { mutableStateOf(occ.rawRoom) }
    val adjustment = occurrenceOverrides.firstOrNull { it.id == occ.overrideId && it.termId == termId && it.date == occ.date }
    val event = remember(termId, occ) {
        ReminderPlanner.projectClassOccurrenceToEvent(termId, occ)
    }
    val courseScopeKey = "COURSE:" + occ.courseId
    val courseOverride = overridesByScope[courseScopeKey]
    val effectivePolicy = remember(event, globalConfig, overridesByScope) {
        ReminderPolicyEngine.resolveEffectivePolicy(event, globalConfig, overridesByScope)
    }

    val cancelWriteLifecycle = rememberTodayWriteLifecycle(
        key = detailState,
        writeCompletions = writeCompletions,
        onConsumeCompletion = { token ->
            onAction(TodayUiAction.ConsumeWriteCompletion(token))
        },
        onWriteSuccess = onDismiss
    )
    val cancelWritePending = cancelWriteLifecycle.pending

    var hasLoadedSnoozeOptions by remember(detailState) { mutableStateOf(false) }
    LaunchedEffect(event, activeTask, effectivePolicy) {
        onAction(
            TodayUiAction.LoadSnoozeOptions(
                detailState = detailState,
                termId = termId,
                freshDialogLoad = !hasLoadedSnoozeOptions
            )
        )
        hasLoadedSnoozeOptions = true
    }

    XPeachAlertDialog(
        onDismissRequest = { if (!cancelWritePending) onDismiss() },
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
                Text(occ.courseName, style = MaterialTheme.typography.titleLarge)
                Text(
                    text = "${occ.formatTimeOrPeriodRange(TIME_FMT)} · ${occ.periodRangeText}",
                    style = MaterialTheme.typography.labelMedium,
                    color = XPeachTheme.readablePrimary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                    Text(
                        text = "状态：${detailState.statusText}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "教室：${occ.rawRoom}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    if (!occ.teacher.isNullOrBlank()) {
                        Text(
                            text = "教师：${occ.teacher}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                    occ.internalBreaksSummary?.let { brkSummary ->
                        Text(
                            text = "课间：$brkSummary",
                            color = XPeachTheme.readablePrimary,
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }

                XPeachInsetDivider(verticalPadding = SpacingTokens.Xxs)

                if (occ.ruleId != null && occ.startPeriod in 1..12 && occ.endPeriod in occ.startPeriod..12) {
                    OutlinedTextField(
                        value = room,
                        onValueChange = { room = it },
                        label = { Text("只改这次的教室") },
                        enabled = !cancelWritePending,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("today_once_room")
                    )
                    if (room.trim() != occ.rawRoom && room.isNotBlank()) {
                        CampusTextButton(
                            label = "保存本次",
                            enabled = !cancelWritePending,
                            onClick = {
                                val token = cancelWriteLifecycle.begin(TodayWriteKind.ChangeRoomOnce)
                                onAction(TodayUiAction.ChangeRoomOnce(detailState, termId, room.trim(), token))
                            }
                        )
                    }
                }
                if (adjustment != null && (adjustment.courseRuleId != null || adjustment.moveId != null)) {
                    CampusTextButton(
                        label = if (adjustment.moveId == null) "撤销本次调整" else "撤销本次调课",
                        enabled = !cancelWritePending,
                        onClick = {
                            val token = cancelWriteLifecycle.begin(TodayWriteKind.RestoreCanceledOccurrence)
                            onAction(TodayUiAction.RestoreCanceledOccurrence(
                                termId, occ.date, occ.courseName, occ.overrideId, occ.mergedRuleIds,
                                occurrenceOverrides, token, undoAdjustment = true
                            ))
                        }
                    )
                }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    FilledTonalButton(
                        onClick = { onNavigateToMapWithRoom(occ.rawRoom) },
                        shape = RoundedCornerShape(RadiusTokens.Control),
                        modifier = Modifier.heightIn(min = TouchTargetTokens.MinInteractive)
                    ) {
                        Icon(
                            Icons.Default.Navigation,
                            contentDescription = null,
                            modifier = Modifier.size(TouchTargetTokens.IconSm)
                        )
                        Spacer(modifier = Modifier.width(SpacingTokens.Xs))
                        Text("路线导航", maxLines = 2)
                    }
                    OutlinedButton(
                        onClick = {
                            val writeToken = cancelWriteLifecycle.begin(TodayWriteKind.CancelClassOccurrence)
                            onAction(TodayUiAction.CancelClassOccurrence(detailState, termId, writeToken = writeToken))
                        },
                        enabled = !cancelWritePending,
                        shape = RoundedCornerShape(RadiusTokens.Control),
                        modifier = Modifier.heightIn(min = TouchTargetTokens.MinInteractive)
                    ) {
                        val isTodayOcc = occ.date == LocalTodayClock.current.now().toLocalDate()
                        Text(
                            text = if (cancelWritePending) {
                                "处理中…"
                            } else if (isTodayOcc) {
                                "今日停课"
                            } else {
                                "本节停课"
                            },
                            maxLines = 2
                        )
                    }
                    OutlinedButton(
                        onClick = onNavigateToTimetable,
                        shape = RoundedCornerShape(RadiusTokens.Control),
                        modifier = Modifier.heightIn(min = TouchTargetTokens.MinInteractive)
                    ) {
                        Text("更多调课", maxLines = 2)
                    }
                }

                // 智能提醒与「稍后提醒」控制区
                XPeachWell(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Regular)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                            ) {
                                Icon(
                                    imageVector = if (effectivePolicy.enabled) {
                                        Icons.Default.NotificationsActive
                                    } else {
                                        Icons.Default.NotificationsOff
                                    },
                                    contentDescription = null,
                                    tint = if (effectivePolicy.enabled) {
                                        XPeachTheme.readablePrimary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(SizeTokens.IconSm)
                                )
                                Text(
                                    text = "上课提醒",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            XPeachFilterPill(
                                label = if (effectivePolicy.enabled) "已开启" else "已关闭",
                                selected = effectivePolicy.enabled,
                                compact = true,
                                onClick = {
                                    val nextEnabled = !effectivePolicy.enabled
                                    onAction(
                                        TodayUiAction.ToggleCourseReminder(
                                            detailState = detailState,
                                            termId = termId,
                                            nextEnabled = nextEnabled,
                                            leadMinutesOverride = courseOverride?.leadMinutesOverride,
                                            maxSnoozesOverride = courseOverride?.maxSnoozesOverride
                                        )
                                    )
                                }
                            )
                        }

                        val statusSummary = when {
                            !effectivePolicy.enabled -> "已关闭提醒"
                            activeTask?.status == ReminderTaskStatus.SNOOZED -> {
                                val t = Instant.ofEpochMilli(activeTask.scheduledAtEpochMs)
                                    .atZone(HAUT_ZONE_ID).toLocalTime().format(TIME_FMT)
                                "将在 $t 再次提醒"
                            }
                            activeTask?.status == ReminderTaskStatus.FIRED -> {
                                "已提醒"
                            }
                            activeTask?.status == ReminderTaskStatus.PENDING -> {
                                val t = Instant.ofEpochMilli(activeTask.scheduledAtEpochMs)
                                    .atZone(HAUT_ZONE_ID).toLocalTime().format(TIME_FMT)
                                "将在 $t 提醒"
                            }
                            else -> "课前 ${effectivePolicy.classLeadMinutes} 分钟提醒"
                        }
                        Text(
                            text = statusSummary,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        // 本门课提前分钟数快捷切换
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "提前时间：",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                softWrap = false
                            )
                            for (lead in listOf(10, 15, 20, 30)) {
                                XPeachFilterPill(
                                    label = "${lead}分钟",
                                    selected = effectivePolicy.classLeadMinutes == lead,
                                    compact = true,
                                    onClick = {
                                        onAction(
                                            TodayUiAction.SetCourseReminderLead(
                                                detailState = detailState,
                                                termId = termId,
                                                leadMinutes = lead,
                                                maxSnoozesOverride = courseOverride?.maxSnoozesOverride
                                            )
                                        )
                                    }
                                )
                            }
                        }

                        if (detailState.status != ClassStatus.FINISHED && snoozeOptions.isNotEmpty()) {
                            Text(
                                text = "稍后提醒：",
                                style = MaterialTheme.typography.labelSmall,
                                color = XPeachTheme.readablePrimary,
                                fontWeight = FontWeight.Medium
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                                for (opt in snoozeOptions) {
                                    val targetText = opt.targetInstant.atZone(HAUT_ZONE_ID)
                                        .toLocalTime()
                                        .format(TIME_FMT)
                                    Surface(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                                            .clip(RoundedCornerShape(RadiusTokens.Control))
                                            .clickable(enabled = opt.available, role = Role.Button) {
                                                onAction(
                                                    TodayUiAction.SnoozeCourseReminder(
                                                        detailState = detailState,
                                                        termId = termId,
                                                        choice = opt.choice
                                                    )
                                                )
                                            },
                                        shape = RoundedCornerShape(RadiusTokens.Control),
                                        color = if (opt.available) {
                                            XPeachTheme.primaryAccentCardColor
                                        } else {
                                            MaterialTheme.colorScheme.surface
                                        }
                                    ) {
                                        FlowRow(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(
                                                    horizontal = SpacingTokens.Regular,
                                                    vertical = SpacingTokens.Md
                                                ),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Snooze,
                                                    contentDescription = null,
                                                    tint = if (opt.available) {
                                                        XPeachTheme.readablePrimary
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = AlphaTokens.MutedText)
                                                    },
                                                    modifier = Modifier.size(TouchTargetTokens.IconSm)
                                                )
                                                Text(
                                                    text = "${opt.label} ($targetText)",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = if (opt.available) {
                                                        MaterialTheme.colorScheme.onSurface
                                                    } else {
                                                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = AlphaTokens.MutedText)
                                                    }
                                                )
                                            }
                                            Text(
                                                text = if (opt.available) "选择" else (opt.disabledReason?.userMessage ?: "不可选"),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (opt.available) {
                                                    XPeachTheme.readablePrimary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = AlphaTokens.MutedText)
                                                }
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        actionFeedback?.let { feedback ->
                            Text(
                                text = feedback,
                                style = MaterialTheme.typography.labelMedium,
                                color = XPeachTheme.readablePrimary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        cancelWriteLifecycle.errorMessage?.let { message ->
                            Text(
                                text = message,
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

            }
        },
        confirmButton = {
            CampusTextButton(
                label = "关闭",
                onClick = onDismiss,
                enabled = !cancelWritePending
            )
        }
    )
}
