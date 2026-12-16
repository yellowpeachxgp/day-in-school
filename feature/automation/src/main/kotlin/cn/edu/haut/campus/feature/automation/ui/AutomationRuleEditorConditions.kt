package cn.edu.haut.campus.feature.automation.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import cn.edu.haut.campus.core.automation.BuiltinAutomationTemplates
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.automation.R
import cn.edu.haut.campus.feature.automation.state.AutomationEditorDraft
import cn.edu.haut.campus.feature.automation.state.AutomationTriggerChoice

@Composable
internal fun AutomationConditionParamsSections(
    draft: AutomationEditorDraft,
    update: ((AutomationEditorDraft) -> AutomationEditorDraft) -> Unit
) {
    EditorSwitchRow(
        title = stringResource(R.string.cis_automation_cond_has_class_title),
        subtitle = stringResource(R.string.cis_automation_cond_has_class_sub),
        checked = draft.hasClassToday,
        testTag = "automation_switch_has_class"
    ) { value -> update { it.copy(hasClassToday = value) } }

    EditorSwitchRow(
        title = stringResource(R.string.cis_automation_cond_on_campus_title),
        subtitle = stringResource(R.string.cis_automation_cond_on_campus_sub),
        checked = draft.onCampus,
        testTag = "automation_switch_on_campus"
    ) { value -> update { it.copy(onCampus = value) } }

    EditorSwitchRow(
        title = stringResource(R.string.cis_automation_cond_focus_title),
        subtitle = stringResource(R.string.cis_automation_cond_focus_sub),
        checked = draft.focusPeriod,
        testTag = "automation_switch_focus_period"
    ) { value -> update { it.copy(focusPeriod = value) } }

    EditorSwitchRow(
        title = stringResource(R.string.cis_automation_cond_commute_title),
        subtitle = stringResource(R.string.cis_automation_cond_commute_sub),
        checked = draft.commuteTime,
        testTag = "automation_switch_commute_time"
    ) { value -> update { it.copy(commuteTime = value) } }

    if (draft.commuteTime) {
        XPeachWell(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                AutomationEditorTextField(
                    value = draft.commuteFromCampusText,
                    label = stringResource(R.string.cis_automation_field_commute_from)
                ) { value ->
                    update {
                        it.copy(
                            commuteFromCampusText = value.filter { ch -> ch.isLetterOrDigit() || ch == '-' }.take(64)
                        )
                    }
                }
                AutomationEditorTextField(
                    value = draft.travelMinutesText,
                    label = stringResource(R.string.cis_automation_field_travel_minutes)
                ) { value -> update { it.copy(travelMinutesText = value.filter(Char::isDigit).take(4)) } }
                EditorAdaptivePair(
                    first = { fieldMod ->
                        AutomationEditorTextField(
                            value = draft.commuteMinMinutesText,
                            label = stringResource(R.string.cis_automation_field_commute_min),
                            modifier = fieldMod
                        ) { value -> update { it.copy(commuteMinMinutesText = value.filter(Char::isDigit).take(4)) } }
                    },
                    second = { fieldMod ->
                        AutomationEditorTextField(
                            value = draft.commuteMaxMinutesText,
                            label = stringResource(R.string.cis_automation_field_commute_max),
                            modifier = fieldMod
                        ) { value -> update { it.copy(commuteMaxMinutesText = value.filter(Char::isDigit).take(4)) } }
                    }
                )
                Text(
                    text = stringResource(R.string.cis_automation_commute_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    val needsDestination = draft.commuteTime && draft.triggerChoice != AutomationTriggerChoice.BEFORE_EVENT
    if ((draft.onCampus || needsDestination) && draft.triggerChoice != AutomationTriggerChoice.GEOFENCE) {
        AutomationEditorTextField(
            value = draft.campusIdText,
            label = stringResource(R.string.cis_automation_field_campus_id)
        ) { value ->
            update { it.copy(campusIdText = value.filter { ch -> ch.isLetterOrDigit() || ch == '-' }.take(64)) }
        }
    }

    EditorSwitchRow(
        title = stringResource(R.string.cis_automation_cond_freshness_title),
        subtitle = stringResource(R.string.cis_automation_cond_freshness_sub),
        checked = draft.dataFreshness,
        testTag = "automation_switch_data_freshness"
    ) { value -> update { it.copy(dataFreshness = value) } }

    if (draft.dataFreshness) {
        XPeachWell(modifier = Modifier.fillMaxWidth()) {
            AutomationEditorTextField(
                value = draft.freshnessMaxAgeHoursText,
                label = stringResource(R.string.cis_automation_field_freshness_hours)
            ) { value -> update { it.copy(freshnessMaxAgeHoursText = value.filter(Char::isDigit).take(3)) } }
        }
    }

    EditorSwitchRow(
        title = stringResource(R.string.cis_automation_cond_weather_title),
        subtitle = stringResource(R.string.cis_automation_cond_weather_sub),
        checked = draft.weatherPrecipitation,
        testTag = "automation_switch_weather"
    ) { value -> update { it.copy(weatherPrecipitation = value) } }

    if (draft.weatherPrecipitation) {
        XPeachWell(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                EditorAdaptivePair(
                    first = { fieldMod ->
                        AutomationEditorTextField(
                            value = draft.weatherHorizonMinutesText,
                            label = stringResource(R.string.cis_automation_field_weather_horizon),
                            modifier = fieldMod
                        ) { value -> update { it.copy(weatherHorizonMinutesText = value.filter(Char::isDigit).take(3)) } }
                    },
                    second = { fieldMod ->
                        AutomationEditorTextField(
                            value = draft.weatherMinProbabilityText,
                            label = stringResource(R.string.cis_automation_field_weather_prob),
                            modifier = fieldMod
                        ) { value -> update { it.copy(weatherMinProbabilityText = value.filter(Char::isDigit).take(3)) } }
                    }
                )
                EditorSwitchRow(
                    title = stringResource(R.string.cis_automation_field_weather_terms_title),
                    subtitle = stringResource(R.string.cis_automation_field_weather_terms_sub),
                    checked = draft.weatherTermsAccepted,
                    testTag = "automation_switch_weather_terms"
                ) { value -> update { it.copy(weatherTermsAccepted = value) } }
                Text(
                    text = stringResource(R.string.cis_automation_weather_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    EditorSwitchRow(
        title = stringResource(R.string.cis_automation_cond_utility_title),
        subtitle = stringResource(R.string.cis_automation_cond_utility_sub),
        checked = draft.utilityBalance,
        testTag = "automation_switch_utility_balance"
    ) { value -> update { it.copy(utilityBalance = value) } }

    if (draft.utilityBalance) {
        XPeachWell(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                AutomationEditorTextField(
                    value = draft.utilityBalanceValueText,
                    label = stringResource(R.string.cis_automation_field_utility_value)
                ) { value ->
                    update {
                        it.copy(utilityBalanceValueText = value.filter { ch -> ch.isDigit() || ch == '.' }.take(10))
                    }
                }
                EditorSwitchRow(
                    title = stringResource(R.string.cis_automation_field_water_meter),
                    subtitle = stringResource(R.string.cis_automation_field_water_meter_subtitle),
                    checked = draft.utilityBalanceWater,
                    testTag = "automation_switch_utility_water"
                ) { value -> update { it.copy(utilityBalanceWater = value) } }
            }
        }
    }

    EditorSwitchRow(
        title = stringResource(R.string.cis_automation_cond_cancel_title),
        subtitle = stringResource(R.string.cis_automation_cond_cancel_sub),
        checked = draft.courseCancellation,
        testTag = "automation_switch_course_cancel"
    ) { value -> update { it.copy(courseCancellation = value) } }

    if (draft.courseCancellation) {
        Text(
            text = stringResource(R.string.cis_automation_cancel_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun AutomationActionFields(
    draft: AutomationEditorDraft,
    update: ((AutomationEditorDraft) -> AutomationEditorDraft) -> Unit
) {
    EditorSwitchRow(
        title = stringResource(R.string.cis_automation_act_notify_title),
        subtitle = stringResource(R.string.cis_automation_act_notify_sub),
        checked = draft.notify,
        testTag = "automation_switch_act_notify"
    ) { value -> update { it.copy(notify = value) } }

    if (draft.notify) {
        XPeachWell(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                AutomationEditorTextField(
                    value = draft.notificationTitle,
                    label = stringResource(R.string.cis_automation_field_notify_title)
                ) { value -> update { it.copy(notificationTitle = value.take(80)) } }
                AutomationEditorTextField(
                    value = draft.notificationBody,
                    label = stringResource(R.string.cis_automation_field_notify_body)
                ) { value -> update { it.copy(notificationBody = value.take(240)) } }
            }
        }
    }

    if (draft.templateId == BuiltinAutomationTemplates.TEMPLATE_COURSE_CANCELLED_STUDY) return

    EditorSwitchRow(
        title = stringResource(R.string.cis_automation_act_task_title),
        subtitle = stringResource(R.string.cis_automation_act_task_sub),
        checked = draft.createTask,
        testTag = "automation_switch_act_task"
    ) { value -> update { it.copy(createTask = value) } }

    if (draft.createTask) {
        XPeachWell(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                AutomationEditorTextField(
                    value = draft.taskTitle,
                    label = stringResource(R.string.cis_automation_field_task_title)
                ) { value -> update { it.copy(taskTitle = value.take(120)) } }
                AutomationEditorTextField(
                    value = draft.taskDueMinutesText,
                    label = stringResource(R.string.cis_automation_field_task_due)
                ) { value -> update { it.copy(taskDueMinutesText = value.filter(Char::isDigit).take(5)) } }
            }
        }
    }

    EditorSwitchRow(
        title = stringResource(R.string.cis_automation_act_event_title),
        subtitle = stringResource(R.string.cis_automation_act_event_sub),
        checked = draft.createEvent,
        testTag = "automation_switch_act_event"
    ) { value -> update { it.copy(createEvent = value) } }

    if (draft.createEvent) {
        XPeachWell(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                AutomationEditorTextField(
                    value = draft.eventTitle,
                    label = stringResource(R.string.cis_automation_field_event_title)
                ) { value -> update { it.copy(eventTitle = value.take(120)) } }
                EditorAdaptivePair(
                    first = { fieldMod ->
                        AutomationEditorTextField(
                            value = draft.eventStartMinutesText,
                            label = stringResource(R.string.cis_automation_field_event_start),
                            modifier = fieldMod
                        ) { value -> update { it.copy(eventStartMinutesText = value.filter(Char::isDigit).take(5)) } }
                    },
                    second = { fieldMod ->
                        AutomationEditorTextField(
                            value = draft.eventDurationMinutesText,
                            label = stringResource(R.string.cis_automation_field_event_duration),
                            modifier = fieldMod
                        ) { value ->
                            update { it.copy(eventDurationMinutesText = value.filter(Char::isDigit).take(4)) }
                        }
                    }
                )
            }
        }
    }

    EditorSwitchRow(
        title = stringResource(R.string.cis_automation_act_refresh_title),
        subtitle = stringResource(R.string.cis_automation_act_refresh_sub),
        checked = draft.refreshHome,
        testTag = "automation_switch_act_refresh_home"
    ) { value -> update { it.copy(refreshHome = value) } }
}
