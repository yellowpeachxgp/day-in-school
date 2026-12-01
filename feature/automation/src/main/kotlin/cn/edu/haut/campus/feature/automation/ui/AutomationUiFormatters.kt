package cn.edu.haut.campus.feature.automation.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DoNotDisturbOn
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import cn.edu.haut.campus.core.automation.ActionOutcomeStatus
import cn.edu.haut.campus.core.automation.ActionRisk
import cn.edu.haut.campus.core.automation.AutomationRun
import cn.edu.haut.campus.core.automation.BuiltinAutomationTemplates
import cn.edu.haut.campus.core.automation.BuiltinAutomationTypes
import cn.edu.haut.campus.core.automation.Certainty
import cn.edu.haut.campus.core.automation.RunStatus
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.feature.automation.R
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val automationTimeFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MM-dd HH:mm:ss").withZone(ZoneId.of("Asia/Shanghai"))

internal fun formatAutomationInstant(instant: Instant): String = automationTimeFormatter.format(instant)

internal fun displayTemplateTitle(templateId: String): String =
    BuiltinAutomationTemplates.byId(templateId)?.title ?: templateId

internal data class RunStatusVisual(
    val label: String,
    val icon: ImageVector,
    val containerColor: Color,
    val contentColor: Color,
    val provenanceKind: ProvenanceBadgeKind
)

internal fun isStaleOrUnknownRun(run: AutomationRun): Boolean {
    val hasUnknown = run.evaluations.any { it.certainty == Certainty.UNKNOWN }
    val reasonMentionsStale = run.statusReason?.let { reason ->
        reason.contains("过期") || reason.contains("陈旧") || reason.contains("stale", ignoreCase = true)
    } == true
    return hasUnknown || reasonMentionsStale
}

@Composable
internal fun resolveRunStatusVisual(run: AutomationRun): RunStatusVisual {
    val staleOrUnknown = isStaleOrUnknownRun(run)
    val provenance = when {
        run.dryRun -> ProvenanceBadgeKind.SIMULATED
        staleOrUnknown -> ProvenanceBadgeKind.STALE
        else -> ProvenanceBadgeKind.DERIVED
    }
    return when (run.status) {
        RunStatus.WOULD_EXECUTE -> RunStatusVisual(
            label = stringResource(R.string.cis_automation_run_status_would_execute),
            icon = Icons.Rounded.Science,
            containerColor = XPeachTheme.successContainer,
            contentColor = XPeachTheme.onSuccessContainer,
            provenanceKind = provenance
        )
        RunStatus.EXECUTED -> RunStatusVisual(
            label = stringResource(R.string.cis_automation_run_status_executed),
            icon = Icons.Rounded.CheckCircle,
            containerColor = XPeachTheme.successContainer,
            contentColor = XPeachTheme.onSuccessContainer,
            provenanceKind = provenance
        )
        RunStatus.PARTIAL_FAILED -> RunStatusVisual(
            label = stringResource(R.string.cis_automation_run_status_partial_failed),
            icon = Icons.Rounded.WarningAmber,
            containerColor = XPeachTheme.warnContainer,
            contentColor = XPeachTheme.onWarnContainer,
            provenanceKind = provenance
        )
        RunStatus.FAILED -> RunStatusVisual(
            label = stringResource(R.string.cis_automation_run_status_failed),
            icon = Icons.Rounded.ErrorOutline,
            containerColor = XPeachTheme.dangerContainer,
            contentColor = XPeachTheme.onDangerContainer,
            provenanceKind = provenance
        )
        RunStatus.CONDITIONS_NOT_MET -> RunStatusVisual(
            label = stringResource(
                if (staleOrUnknown) {
                    R.string.cis_automation_run_status_stale_ignored
                } else {
                    R.string.cis_automation_run_status_conditions_not_met
                }
            ),
            icon = if (staleOrUnknown) Icons.Rounded.History else Icons.Rounded.DoNotDisturbOn,
            containerColor = XPeachTheme.warnContainer,
            contentColor = XPeachTheme.onWarnContainer,
            provenanceKind = provenance
        )
        RunStatus.DISABLED -> RunStatusVisual(
            label = stringResource(R.string.cis_automation_run_status_disabled),
            icon = Icons.Rounded.PauseCircleOutline,
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            provenanceKind = provenance
        )
        RunStatus.INVALID_RULE -> RunStatusVisual(
            label = stringResource(R.string.cis_automation_run_status_invalid_rule),
            icon = Icons.Rounded.Block,
            containerColor = XPeachTheme.dangerContainer,
            contentColor = XPeachTheme.onDangerContainer,
            provenanceKind = provenance
        )
        RunStatus.SUPPRESSED -> RunStatusVisual(
            label = stringResource(R.string.cis_automation_run_status_suppressed),
            icon = Icons.Rounded.NotificationsOff,
            containerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
            provenanceKind = provenance
        )
        RunStatus.INDETERMINATE -> RunStatusVisual(
            label = stringResource(R.string.cis_automation_run_status_indeterminate),
            icon = Icons.AutoMirrored.Rounded.HelpOutline,
            containerColor = XPeachTheme.warnContainer,
            contentColor = XPeachTheme.onWarnContainer,
            provenanceKind = provenance
        )
    }
}

@Composable
internal fun localizedConditionType(type: String): String = when (type) {
    BuiltinAutomationTypes.CONDITION_HAS_CLASS_TODAY -> stringResource(R.string.cis_automation_type_cond_has_class)
    BuiltinAutomationTypes.CONDITION_ON_CAMPUS -> stringResource(R.string.cis_automation_type_cond_on_campus)
    BuiltinAutomationTypes.CONDITION_FOCUS_PERIOD -> stringResource(R.string.cis_automation_type_cond_focus)
    BuiltinAutomationTypes.CONDITION_COMMUTE_TIME -> stringResource(R.string.cis_automation_type_cond_commute)
    BuiltinAutomationTypes.CONDITION_DATA_FRESHNESS -> stringResource(R.string.cis_automation_type_cond_freshness)
    BuiltinAutomationTypes.CONDITION_WEATHER_PRECIPITATION -> stringResource(R.string.cis_automation_type_cond_weather)
    BuiltinAutomationTypes.CONDITION_DAY_OF_WEEK -> stringResource(R.string.cis_automation_type_cond_day_of_week)
    BuiltinAutomationTypes.CONDITION_UTILITY_BALANCE -> stringResource(R.string.cis_automation_type_cond_utility)
    BuiltinAutomationTypes.CONDITION_COURSE_CANCELLATION -> stringResource(R.string.cis_automation_type_cond_cancellation)
    else -> stringResource(R.string.cis_automation_type_cond_custom, type)
}

@Composable
internal fun localizedActionType(type: String): String = when (type) {
    BuiltinAutomationTypes.ACTION_LOCAL_NOTIFICATION -> stringResource(R.string.cis_automation_type_act_notify)
    BuiltinAutomationTypes.ACTION_CREATE_PERSONAL_EVENT -> stringResource(R.string.cis_automation_type_act_personal_event)
    BuiltinAutomationTypes.ACTION_REFRESH_HOME -> stringResource(R.string.cis_automation_type_act_refresh_home)
    else -> stringResource(R.string.cis_automation_type_act_custom, type)
}

@Composable
internal fun localizedOutcomeStatus(status: ActionOutcomeStatus): Pair<String, Pair<Color, Color>> = when (status) {
    ActionOutcomeStatus.SUCCESS ->
        stringResource(R.string.cis_automation_outcome_success) to
            (XPeachTheme.successContainer to XPeachTheme.onSuccessContainer)
    ActionOutcomeStatus.FAILED ->
        stringResource(R.string.cis_automation_outcome_failed) to
            (XPeachTheme.dangerContainer to XPeachTheme.onDangerContainer)
    ActionOutcomeStatus.DRY_RUN_PREVIEW ->
        stringResource(R.string.cis_automation_outcome_dry_run_preview) to
            (MaterialTheme.colorScheme.primaryContainer to XPeachTheme.readablePrimary)
    ActionOutcomeStatus.BLOCKED_CONFIRMATION_REQUIRED ->
        stringResource(R.string.cis_automation_outcome_blocked_confirm) to
            (XPeachTheme.warnContainer to XPeachTheme.onWarnContainer)
    ActionOutcomeStatus.SKIPPED_QUIET_HOURS ->
        stringResource(R.string.cis_automation_outcome_skipped_quiet) to
            (MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant)
    ActionOutcomeStatus.INDETERMINATE ->
        stringResource(R.string.cis_automation_outcome_indeterminate) to
            (XPeachTheme.warnContainer to XPeachTheme.onWarnContainer)
}

@Composable
internal fun localizedActionRisk(risk: ActionRisk): String = when (risk) {
    ActionRisk.LOCAL_SILENT -> stringResource(R.string.cis_automation_risk_silent)
    ActionRisk.LOCAL_NOTIFY -> stringResource(R.string.cis_automation_risk_notify)
    ActionRisk.NEEDS_USER_CONFIRM -> stringResource(R.string.cis_automation_risk_confirm)
    ActionRisk.EXTERNAL_WRITE_FORBIDDEN -> stringResource(R.string.cis_automation_risk_forbidden)
}

@Composable
internal fun localizedDayShortLabel(day: DayOfWeek): String = when (day) {
    DayOfWeek.MONDAY -> stringResource(R.string.cis_automation_day_mon)
    DayOfWeek.TUESDAY -> stringResource(R.string.cis_automation_day_tue)
    DayOfWeek.WEDNESDAY -> stringResource(R.string.cis_automation_day_wed)
    DayOfWeek.THURSDAY -> stringResource(R.string.cis_automation_day_thu)
    DayOfWeek.FRIDAY -> stringResource(R.string.cis_automation_day_fri)
    DayOfWeek.SATURDAY -> stringResource(R.string.cis_automation_day_sat)
    DayOfWeek.SUNDAY -> stringResource(R.string.cis_automation_day_sun)
}
