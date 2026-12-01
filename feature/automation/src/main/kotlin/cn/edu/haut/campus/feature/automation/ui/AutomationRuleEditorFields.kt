package cn.edu.haut.campus.feature.automation.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import cn.edu.haut.campus.core.designsystem.XPeachSwitchRow
import cn.edu.haut.campus.core.designsystem.components.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.automation.R
import cn.edu.haut.campus.feature.automation.state.AutomationEditorDraft
import cn.edu.haut.campus.feature.automation.state.AutomationTriggerChoice
import java.time.DayOfWeek
import java.time.LocalTime

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AutomationTriggerFieldsWell(
    draft: AutomationEditorDraft,
    update: ((AutomationEditorDraft) -> AutomationEditorDraft) -> Unit
) {
    XPeachWell(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(SpacingTokens.WellPadding)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            when (draft.triggerChoice) {
                AutomationTriggerChoice.AT_TIME -> {
                    EditorAdaptivePair(
                        first = { fieldMod ->
                            AutomationEditorTextField(
                                value = draft.atTime.hour.toString().padStart(2, '0'),
                                label = stringResource(R.string.cis_automation_field_hour),
                                modifier = fieldMod
                            ) { text ->
                                val hour = (text.filter(Char::isDigit).take(2).toIntOrNull() ?: 0).coerceIn(0, 23)
                                update { it.copy(atTime = LocalTime.of(hour, it.atTime.minute)) }
                            }
                        },
                        second = { fieldMod ->
                            AutomationEditorTextField(
                                value = draft.atTime.minute.toString().padStart(2, '0'),
                                label = stringResource(R.string.cis_automation_field_minute),
                                modifier = fieldMod
                            ) { text ->
                                val minute = (text.filter(Char::isDigit).take(2).toIntOrNull() ?: 0).coerceIn(0, 59)
                                update { it.copy(atTime = LocalTime.of(it.atTime.hour, minute)) }
                            }
                        }
                    )
                    Text(
                        text = stringResource(R.string.cis_automation_field_repeat_days),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        DayOfWeek.entries.forEach { day ->
                            val dayShort = localizedDayShortLabel(day)
                            val dayA11y = stringResource(R.string.cis_automation_a11y_weekday_toggle, dayShort)
                            XPeachFilterPill(
                                label = dayShort,
                                selected = day in draft.days,
                                onClick = {
                                    update {
                                        val next = if (day in it.days) it.days - day else it.days + day
                                        it.copy(days = if (next.isEmpty()) setOf(day) else next)
                                    }
                                },
                                modifier = Modifier
                                    .defaultMinSize(
                                        minWidth = TouchTargetTokens.MinInteractive,
                                        minHeight = TouchTargetTokens.MinInteractive
                                    )
                                    .testTag("automation_weekday_${day.name.lowercase()}")
                                    .semantics { contentDescription = dayA11y }
                            )
                        }
                    }
                }

                AutomationTriggerChoice.BEFORE_EVENT -> {
                    AutomationEditorTextField(
                        value = draft.beforeMinutesText,
                        label = stringResource(R.string.cis_automation_field_before_minutes)
                    ) { value ->
                        update { it.copy(beforeMinutesText = value.filter(Char::isDigit).take(3)) }
                    }
                }

                AutomationTriggerChoice.ON_EVENT -> {
                    AutomationEditorTextField(
                        value = draft.eventTypeText,
                        label = stringResource(R.string.cis_automation_field_event_type)
                    ) { value ->
                        update { it.copy(eventTypeText = value.filter { ch -> !ch.isWhitespace() }.take(128)) }
                    }
                    if (draft.eventFilter != null) {
                        Text(
                            text = stringResource(R.string.cis_automation_field_event_filter_preserved),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                AutomationTriggerChoice.THRESHOLD -> {
                    AutomationEditorTextField(
                        value = draft.thresholdValueText,
                        label = stringResource(R.string.cis_automation_field_threshold_value)
                    ) { value ->
                        update {
                            it.copy(thresholdValueText = value.filter { ch -> ch.isDigit() || ch == '.' }.take(10))
                        }
                    }
                    EditorSwitchRow(
                        title = stringResource(R.string.cis_automation_field_water_meter),
                        subtitle = stringResource(R.string.cis_automation_field_water_meter_subtitle),
                        checked = draft.thresholdWater,
                        testTag = "automation_switch_threshold_water"
                    ) { value ->
                        update { it.copy(thresholdWater = value) }
                    }
                    EditorAdaptivePair(
                        first = { fieldMod ->
                            AutomationEditorTextField(
                                value = draft.thresholdHysteresisText,
                                label = stringResource(R.string.cis_automation_field_threshold_hysteresis),
                                modifier = fieldMod
                            ) { value ->
                                update {
                                    it.copy(
                                        thresholdHysteresisText = value.filter { ch -> ch.isDigit() || ch == '.' }.take(6)
                                    )
                                }
                            }
                        },
                        second = { fieldMod ->
                            AutomationEditorTextField(
                                value = draft.thresholdCooldownMinutesText,
                                label = stringResource(R.string.cis_automation_field_threshold_cooldown),
                                modifier = fieldMod
                            ) { value ->
                                update { it.copy(thresholdCooldownMinutesText = value.filter(Char::isDigit).take(5)) }
                            }
                        }
                    )
                }

                AutomationTriggerChoice.GEOFENCE -> {
                    EditorSwitchRow(
                        title = stringResource(R.string.cis_automation_field_geofence_enter),
                        subtitle = stringResource(R.string.cis_automation_field_geofence_enter_subtitle),
                        checked = draft.geofenceEnter,
                        testTag = "automation_switch_geofence_enter"
                    ) { value ->
                        update { it.copy(geofenceEnter = value) }
                    }
                    AutomationEditorTextField(
                        value = draft.campusIdText,
                        label = stringResource(R.string.cis_automation_field_campus_id)
                    ) { value ->
                        update {
                            it.copy(campusIdText = value.filter { ch -> ch.isLetterOrDigit() || ch == '-' }.take(64))
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun AutomationEditorTextField(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    onValueChange: (String) -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        shape = RoundedCornerShape(RadiusTokens.Control),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
internal fun EditorSwitchRow(
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    XPeachSwitchRow(
        title = title,
        subtitle = subtitle,
        checked = checked,
        onCheckedChange = onCheckedChange,
        modifier = Modifier
            .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
            .testTag(testTag)
    )
}

@Composable
internal fun EditorAdaptivePair(
    first: @Composable (Modifier) -> Unit,
    second: @Composable (Modifier) -> Unit
) {
    val stackVertically = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    if (stackVertically) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            first(Modifier.fillMaxWidth())
            second(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            first(Modifier.weight(1f))
            second(Modifier.weight(1f))
        }
    }
}
