package cn.edu.haut.campus.feature.settings.root.academic.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.ReducedAnimatedVisibility
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import cn.edu.haut.campus.core.model.ReminderEventType
import cn.edu.haut.campus.core.model.ReminderGlobalConfig
import cn.edu.haut.campus.core.model.ReminderTaskDomain
import cn.edu.haut.campus.core.reminder.ReminderPermissionSnapshot
import cn.edu.haut.campus.core.reminder.ReminderPermissions
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.root.academic.state.SettingsAcademicUiAction
import cn.edu.haut.campus.feature.settings.root.academic.state.SettingsAcademicUiState
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix
import cn.edu.haut.campus.widget.common.WidgetRefreshCoordinator
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

private val AUDIT_TIME_FMT = DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(ZoneId.of("Asia/Shanghai"))
private val CLASS_LEAD_OPTIONS = listOf(5, 10, 15, 20, 30, 45, 60)
private val SNOOZE_COUNT_OPTIONS = listOf(1, 2, 3)

/**
 * #24 设置二级「学期 / 小组件 / 作息 / 提醒」主入口。
 *
 * 已同目录拆分为 [SettingsSemesterConfigCard] 与 [SettingsTimetablePrefsCard]，
 * 经 [CampusStateContainer] 完整消费 10 态矩阵，所有交互控件 >= 48dp 无障碍触控区。
 */
@Composable
internal fun SettingsAcademicSectionContent(
    state: SettingsAcademicUiState,
    actions: SettingsAcademicUiAction,
    onNavigateToImporter: () -> Unit,
    onFeedback: (String) -> Unit,
    onRefreshWidgets: () -> Unit,
    referenceDate: LocalDate? = null,
    acceptsWidgetChange: () -> Boolean = { true }
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val today = remember(referenceDate) { referenceDate ?: ZonedDateTime.now(HAUT_ZONE_ID).toLocalDate() }
    var permSnapshot by remember(context) { mutableStateOf(ReminderPermissions.inspect(context)) }

    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        permSnapshot = ReminderPermissions.inspect(context)
        if (granted) scope.launch { actions.reconcileNow("NOTIFICATION_PERMISSION_GRANTED", forceRescheduleAlarms = true) }
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) permSnapshot = ReminderPermissions.inspect(context)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val hasCached = state.terms.isNotEmpty() || state.currentTerm != null ||
        state.periodTimes.isNotEmpty() || state.calendarOverrides.isNotEmpty() || state.activeReminderTasks.isNotEmpty()
    val refreshedFmt = stringResource(R.string.cis_settings_academic_reminder_refreshed_fmt)
    val termSwitchedFmt = stringResource(R.string.cis_settings_academic_term_switched_fmt)
    val overrideSavedMsg = stringResource(R.string.cis_settings_academic_override_saved_feedback)
    val widgetRefreshedMsg = stringResource(R.string.cis_settings_academic_widget_refreshed_feedback)
    val widgetCompactMsg = stringResource(R.string.cis_settings_academic_widget_compact_feedback)
    val widgetPrivacyMsg = stringResource(R.string.cis_settings_academic_widget_privacy_feedback)
    val periodUpdatedFmt = stringResource(R.string.cis_settings_academic_period_updated_fmt)
    val periodOverlapFallback = stringResource(R.string.cis_settings_academic_period_error_overlap)

    fun changeWidgetDefaults(message: String, compact: Boolean? = null, privacyMode: Boolean? = null) {
        scope.launch {
            // 分区读取可能在开关卸载前失效。写入、刷新和成功反馈共用这次来源检查。
            if (!acceptsWidgetChange()) return@launch
            actions.updateAllWidgetDefaults(compact, privacyMode)
            onRefreshWidgets()
            onFeedback(message)
        }
    }

    val onRetryReconcile: () -> Unit = {
        scope.launch {
            val report = actions.reconcileNow("USER_MANUAL_REBUILD", forceRescheduleAlarms = true)
            onFeedback(refreshedFmt.format(report.activeScheduledCount))
        }
    }
    val onOpenNotifSettings: () -> Unit = {
        runCatching { context.startActivity(ReminderPermissions.buildNotificationSettingsIntent(context)) }
    }
    val viewState = state.matrix.toSettingsAcademicViewState(
        hasCachedContent = hasCached,
        onNavigateToImporter = onNavigateToImporter,
        onRetryReconcile = onRetryReconcile,
        onGrantNotificationPermission = onOpenNotifSettings
    )

    Box(modifier = Modifier.fillMaxWidth().testTag("settings_academic_state_container")) {
        CampusStateContainer(state = viewState, modifier = Modifier.fillMaxWidth(), overlayContentOnPartialAndStale = true) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_academic_ready_body")
                    .semantics { isTraversalGroup = true },
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
            ) {
                SettingsSemesterConfigCard(
                    terms = state.terms,
                    currentTerm = state.currentTerm,
                    rules = state.rules,
                    calendarOverrides = state.calendarOverrides,
                    timetableInterchangeEnabled = state.prefs.timetableInterchangeEnabled,
                    today = today,
                    onSelectTerm = { term, count ->
                        scope.launch {
                            actions.selectCurrentTerm(term.id)
                            onRefreshWidgets()
                            onFeedback(termSwitchedFmt.format(term.displayName, count))
                        }
                    },
                    onNavigateToImporter = onNavigateToImporter,
                    onDeleteOverride = { id -> scope.launch { actions.deleteCalendarOverride(id); onRefreshWidgets() } },
                    onSaveOverride = { created ->
                        scope.launch { actions.saveCalendarOverride(created); onRefreshWidgets(); onFeedback(overrideSavedMsg) }
                    }
                )

                SettingsTimetablePrefsCard(
                    prefs = state.prefs,
                    periodTimes = state.periodTimes,
                    onRequestPinWidget = { label, provider ->
                        val ok = WidgetRefreshCoordinator.requestPinAppWidget(context, provider)
                        onFeedback(
                            if (ok) context.getString(R.string.cis_settings_academic_widget_pin_ok_fmt, label)
                            else context.getString(R.string.cis_settings_academic_widget_pin_fallback)
                        )
                    },
                    onRefreshAllWidgets = { onRefreshWidgets(); onFeedback(widgetRefreshedMsg) },
                    onToggleWidgetCompact = { changeWidgetDefaults(widgetCompactMsg, compact = it) },
                    onToggleWidgetPrivacy = { changeWidgetDefaults(widgetPrivacyMsg, privacyMode = it) },
                    onUpdatePeriodTime = { updated, onSuccess, onError ->
                        scope.launch {
                            val res = runCatching { actions.updatePeriodTime(updated) }
                            if (res.isSuccess) {
                                onRefreshWidgets()
                                onFeedback(periodUpdatedFmt.format(updated.periodNo))
                                onSuccess()
                            } else {
                                onError(res.exceptionOrNull()?.message ?: periodOverlapFallback)
                            }
                        }
                    }
                )

                SettingsReminderConfigCard(
                    prefs = state.prefs,
                    activeReminderTasks = state.activeReminderTasks,
                    permSnapshot = permSnapshot,
                    onUpdateConfig = { transform ->
                        scope.launch { actions.updateReminderGlobalConfig(transform); permSnapshot = ReminderPermissions.inspect(context) }
                    },
                    onRequestNotifPerm = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                    onOpenNotifSettings = onOpenNotifSettings,
                    onOpenExactSettings = {
                        runCatching { context.startActivity(ReminderPermissions.buildExactAlarmSettingsIntent(context)) }
                    },
                    onReconcileNow = onRetryReconcile,
                    onTriggerTestReminder = {
                        val current = ReminderPermissions.inspect(context)
                        permSnapshot = current
                        when {
                            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !current.notificationPermissionGranted ->
                                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            !current.canPostNotifications(ReminderEventType.CLASS) ->
                                onFeedback(current.courseTestFailureMessage())
                            else -> scope.launch {
                                val submitted = actions.triggerTestReminder()
                                permSnapshot = ReminderPermissions.inspect(context)
                                onFeedback(if (submitted) "课程测试通知已提交系统" else permSnapshot.courseTestFailureMessage())
                            }
                        }
                    },
                    onFeedback = onFeedback
                )
            }
        }
    }
}

private fun ReminderPermissionSnapshot.courseTestFailureMessage(): String = when {
    !notificationPermissionGranted -> "未授予通知权限，无法测试课程提醒"
    !systemNotificationsEnabled -> "系统通知总开关已关闭，无法测试课程提醒"
    !classChannelEnabled -> "上课提醒渠道已关闭，无法测试课程提醒"
    else -> "课程测试通知提交系统失败"
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsReminderConfigCard(
    prefs: AppPreferencesState,
    activeReminderTasks: List<ReminderTaskDomain>,
    permSnapshot: ReminderPermissionSnapshot,
    onUpdateConfig: ((ReminderGlobalConfig) -> ReminderGlobalConfig) -> Unit,
    onRequestNotifPerm: () -> Unit,
    onOpenNotifSettings: () -> Unit,
    onOpenExactSettings: () -> Unit,
    onReconcileNow: () -> Unit,
    onTriggerTestReminder: () -> Unit,
    onFeedback: (String) -> Unit
) {
    val stackLayout = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val rCfg = prefs.reminderConfig
    var expandDiagnostics by remember { mutableStateOf(false) }

    val notificationWarning = when {
        !permSnapshot.notificationPermissionGranted -> stringResource(R.string.cis_settings_academic_reminder_perm_notif_warn)
        !permSnapshot.systemNotificationsEnabled -> "系统通知总开关已关闭，课程和考试均无法提醒"
        !permSnapshot.classChannelEnabled && !permSnapshot.examChannelEnabled -> "上课提醒和考试提醒渠道均已关闭"
        !permSnapshot.classChannelEnabled -> "上课提醒渠道已关闭，考试提醒渠道仍开启"
        !permSnapshot.examChannelEnabled -> "考试提醒渠道已关闭，上课提醒渠道仍开启"
        else -> null
    }
    val statusText = when {
        !rCfg.enabled -> stringResource(R.string.cis_settings_academic_reminder_status_off)
        !permSnapshot.notificationPermissionGranted -> stringResource(R.string.cis_settings_academic_reminder_status_no_perm)
        !permSnapshot.systemNotificationsEnabled -> "系统通知已关闭"
        !permSnapshot.classChannelEnabled && !permSnapshot.examChannelEnabled -> "渠道均已关闭"
        !permSnapshot.classChannelEnabled -> "上课渠道已关闭"
        !permSnapshot.examChannelEnabled -> "考试渠道已关闭"
        permSnapshot.exactAlarmAllowed && rCfg.preciseReminderPreferred -> stringResource(R.string.cis_settings_academic_reminder_status_exact)
        else -> stringResource(R.string.cis_settings_academic_reminder_status_inexact)
    }
    val statusDotColor = when {
        !rCfg.enabled -> MaterialTheme.colorScheme.outline
        notificationWarning != null -> MaterialTheme.colorScheme.error
        else -> XPeachTheme.readablePrimary
    }

    XPeachCard(modifier = Modifier.fillMaxWidth().testTag("settings_academic_reminder_card")) {
        AcademicAdaptiveHeader(
            title = stringResource(R.string.cis_settings_academic_reminder_title),
            subtitle = stringResource(R.string.cis_settings_academic_reminder_subtitle),
            stackVertically = stackLayout,
            trailing = { XPeachStatusDotText(text = statusText, dotColor = statusDotColor) }
        )
        Spacer(modifier = Modifier.height(SpacingTokens.Sm))

        AcademicSettingSwitchRow(
            title = stringResource(R.string.cis_settings_academic_reminder_enable_title),
            subtitle = stringResource(R.string.cis_settings_academic_reminder_enable_desc),
            checked = rCfg.enabled,
            onCheckedChange = { enabled ->
                if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !permSnapshot.notificationPermissionGranted) {
                    onRequestNotifPerm()
                }
                onUpdateConfig { it.copy(enabled = enabled) }
            },
            testTag = "settings_academic_switch_reminder_enabled"
        )

        if (rCfg.enabled && (notificationWarning != null || (!permSnapshot.exactAlarmAllowed && rCfg.preciseReminderPreferred))) {
            XPeachInsetDivider(verticalPadding = SpacingTokens.Sm)
            if (notificationWarning != null) {
                PermissionGuideRow(notificationWarning, MaterialTheme.colorScheme.error, onOpenNotifSettings)
            }
            if (!permSnapshot.exactAlarmAllowed && rCfg.preciseReminderPreferred) {
                PermissionGuideRow(stringResource(R.string.cis_settings_academic_reminder_perm_exact_warn), MaterialTheme.colorScheme.onSurfaceVariant, onOpenExactSettings)
            }
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Md))
        Text(stringResource(R.string.cis_settings_academic_reminder_lead_title_fmt, rCfg.classLeadMinutes), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
        Spacer(modifier = Modifier.height(SpacingTokens.Sm))
        val leadFeedbackFmt = stringResource(R.string.cis_settings_academic_reminder_lead_feedback_fmt)
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm), verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
            for (lead in CLASS_LEAD_OPTIONS) {
                XPeachFilterPill(
                    label = stringResource(R.string.cis_settings_academic_reminder_lead_pill_fmt, lead),
                    selected = rCfg.classLeadMinutes == lead,
                    onClick = { onUpdateConfig { it.copy(classLeadMinutes = lead) }; onFeedback(leadFeedbackFmt.format(lead)) },
                    modifier = Modifier.heightIn(min = TouchTargetTokens.MinInteractive).testTag("settings_academic_lead_$lead")
                )
            }
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Regular))
        Text(stringResource(R.string.cis_settings_academic_reminder_snooze_title), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Medium)
        Spacer(modifier = Modifier.height(SpacingTokens.Sm))
        FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm), verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
            for (maxCount in SNOOZE_COUNT_OPTIONS) {
                XPeachFilterPill(
                    label = stringResource(R.string.cis_settings_academic_reminder_snooze_pill_fmt, maxCount),
                    selected = rCfg.classSnoozeMaxCount == maxCount,
                    onClick = { onUpdateConfig { it.copy(classSnoozeMaxCount = maxCount, examSnoozeMaxCount = maxCount) } },
                    modifier = Modifier.heightIn(min = TouchTargetTokens.MinInteractive).testTag("settings_academic_snooze_$maxCount")
                )
            }
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Sm))
        AcademicSettingSwitchRow(
            title = stringResource(R.string.cis_settings_academic_reminder_exam_day_title),
            subtitle = stringResource(R.string.cis_settings_academic_reminder_exam_day_desc),
            checked = rCfg.examDayBeforeEnabled,
            onCheckedChange = { enabled -> onUpdateConfig { it.copy(examDayBeforeEnabled = enabled) } },
            testTag = "settings_academic_switch_exam_day"
        )
        AcademicSettingSwitchRow(
            title = stringResource(R.string.cis_settings_academic_reminder_exam_hour_title),
            subtitle = stringResource(R.string.cis_settings_academic_reminder_exam_hour_desc),
            checked = rCfg.examHourBeforeEnabled,
            onCheckedChange = { enabled -> onUpdateConfig { it.copy(examHourBeforeEnabled = enabled) } },
            testTag = "settings_academic_switch_exam_hour"
        )
        AcademicSettingSwitchRow(
            title = stringResource(R.string.cis_settings_academic_reminder_precise_title),
            subtitle = stringResource(R.string.cis_settings_academic_reminder_precise_desc),
            checked = rCfg.preciseReminderPreferred,
            onCheckedChange = { pref -> onUpdateConfig { it.copy(preciseReminderPreferred = pref) } },
            testTag = "settings_academic_switch_precise_alarm"
        )
        AcademicSettingSwitchRow(
            title = stringResource(R.string.cis_settings_academic_reminder_lockscreen_title),
            subtitle = stringResource(R.string.cis_settings_academic_reminder_lockscreen_desc),
            checked = rCfg.lockscreenPrivate,
            onCheckedChange = { priv -> onUpdateConfig { it.copy(lockscreenPrivate = priv) } },
            testTag = "settings_academic_switch_lockscreen_private"
        )

        XPeachInsetDivider(verticalPadding = SpacingTokens.Md)
        Text(
            text = prefs.lastReminderReconcileSummary
                ?: stringResource(R.string.cis_settings_academic_reminder_pending_fmt, activeReminderTasks.size),
            style = MaterialTheme.typography.labelMedium,
            color = XPeachTheme.readablePrimary,
            fontWeight = FontWeight.Medium
        )
        activeReminderTasks.firstOrNull()?.let { nextTask ->
            val nextTimeStr = Instant.ofEpochMilli(nextTask.scheduledAtEpochMs).atZone(HAUT_ZONE_ID).format(AUDIT_TIME_FMT)
            Text(
                text = stringResource(R.string.cis_settings_academic_reminder_next_fmt, nextTimeStr, nextTask.snoozeCount, nextTask.maxSnoozes),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = SpacingTokens.Xxs)
            )
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Md))
        AcademicAdaptiveActionPair(
            stackVertically = stackLayout,
            rowTag = "settings_academic_reminder_actions_row",
            stackedTag = "settings_academic_reminder_actions_stacked",
            first = { mod ->
                CampusOutlinedButton(
                    label = stringResource(R.string.cis_settings_academic_reminder_action_refresh),
                    onClick = onReconcileNow,
                    modifier = mod.testTag("settings_academic_refresh_reminders_button")
                )
            },
            second = { mod ->
                CampusTonalButton(
                    label = "测试课程通知",
                    onClick = onTriggerTestReminder,
                    modifier = mod.testTag("settings_academic_test_reminder_button")
                )
            }
        )

        if (prefs.reminderDiagnosticLogs.isNotEmpty()) {
            Spacer(modifier = Modifier.height(SpacingTokens.Xs))
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = TouchTargetTokens.MinInteractive),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.cis_settings_academic_reminder_logs_title_fmt, prefs.reminderDiagnosticLogs.size), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                CampusTextButton(
                    label = stringResource(if (expandDiagnostics) R.string.cis_settings_academic_action_collapse else R.string.cis_settings_academic_action_expand),
                    onClick = { expandDiagnostics = !expandDiagnostics },
                    modifier = Modifier.testTag("settings_academic_reminder_logs_toggle")
                )
            }
            ReducedAnimatedVisibility(visible = expandDiagnostics) {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SpacingTokens.Compact)) {
                    XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)
                    for (logLine in prefs.reminderDiagnosticLogs.take(8)) {
                        Text(text = logLine, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionGuideRow(text: String, textColor: Color, onOpen: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = TouchTargetTokens.MinInteractive),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = text, style = MaterialTheme.typography.labelSmall, color = textColor, modifier = Modifier.weight(1f).padding(end = SpacingTokens.Md))
        CampusTextButton(label = stringResource(R.string.cis_settings_academic_reminder_action_go_enable), onClick = onOpen)
    }
}

@Composable
internal fun SettingsUiMatrix.toSettingsAcademicViewState(
    hasCachedContent: Boolean,
    onNavigateToImporter: () -> Unit,
    onRetryReconcile: () -> Unit,
    onGrantNotificationPermission: () -> Unit
): CampusViewState {
    val openImporter = CampusStateAction(stringResource(R.string.cis_settings_academic_action_open_importer), onNavigateToImporter)
    val retryAction = CampusStateAction(stringResource(R.string.cis_settings_academic_action_retry_reconcile), onRetryReconcile)
    return when (status) {
        SettingsUiMatrix.Status.LOADING -> CampusViewState.Loading(
            title = stringResource(R.string.cis_settings_academic_state_loading_title),
            description = message ?: stringResource(R.string.cis_settings_academic_state_loading_desc),
            progress = MotionTokens.ReducedMotionStaticLoadingProgress
        )
        SettingsUiMatrix.Status.EMPTY -> CampusViewState.Empty(
            title = stringResource(R.string.cis_settings_academic_state_empty_title),
            description = message ?: stringResource(R.string.cis_settings_academic_state_empty_desc),
            primaryAction = openImporter
        )
        SettingsUiMatrix.Status.CONTENT -> CampusViewState.Content
        SettingsUiMatrix.Status.PARTIAL -> CampusViewState.Partial(
            title = stringResource(R.string.cis_settings_academic_state_partial_title),
            description = message ?: stringResource(R.string.cis_settings_academic_state_partial_desc),
            provenanceKind = ProvenanceBadgeKind.ESTIMATED,
            primaryAction = openImporter
        )
        SettingsUiMatrix.Status.STALE -> CampusViewState.Stale(
            title = stringResource(R.string.cis_settings_academic_state_stale_title),
            description = message ?: stringResource(R.string.cis_settings_academic_state_stale_desc),
            primaryAction = openImporter
        )
        SettingsUiMatrix.Status.ERROR -> CampusViewState.Error(
            title = stringResource(R.string.cis_settings_academic_state_error_title),
            description = message ?: stringResource(if (retryable) R.string.cis_settings_academic_state_error_retryable_desc else R.string.cis_settings_academic_state_error_terminal_desc),
            retryable = retryable,
            primaryAction = if (retryable) retryAction else null,
            secondaryAction = openImporter
        )
        SettingsUiMatrix.Status.NEEDS_PERMISSION -> CampusViewState.NeedsPermission(
            title = stringResource(R.string.cis_settings_academic_state_needs_permission_title),
            description = message ?: stringResource(R.string.cis_settings_academic_state_needs_permission_desc),
            permissionSummary = stringResource(R.string.cis_settings_academic_state_needs_permission_summary),
            primaryAction = CampusStateAction(stringResource(R.string.cis_settings_academic_action_grant_notification), onGrantNotificationPermission)
        )
        SettingsUiMatrix.Status.NEEDS_LOGIN -> CampusViewState.NeedsLogin(
            title = stringResource(R.string.cis_settings_academic_state_needs_login_title),
            description = message ?: stringResource(R.string.cis_settings_academic_state_needs_login_desc),
            primaryAction = openImporter
        )
        SettingsUiMatrix.Status.OFFLINE -> CampusViewState.Offline(
            title = stringResource(R.string.cis_settings_academic_state_offline_title),
            description = message ?: stringResource(R.string.cis_settings_academic_state_offline_desc),
            primaryAction = retryAction,
            hasCachedContent = hasCachedContent
        )
        SettingsUiMatrix.Status.UNSUPPORTED -> CampusViewState.Unsupported(
            title = stringResource(R.string.cis_settings_academic_state_unsupported_title),
            description = message ?: stringResource(R.string.cis_settings_academic_state_unsupported_desc),
            capabilityState = CapabilityState.UNSUPPORTED,
            primaryAction = openImporter
        )
    }
}
