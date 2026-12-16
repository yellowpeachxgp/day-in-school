package cn.edu.haut.campus.feature.automation.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Science
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.automation.AutomationRun
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.automation.R
import cn.edu.haut.campus.feature.automation.state.AutomationEditorDraft
import cn.edu.haut.campus.feature.automation.state.AutomationTriggerChoice
import cn.edu.haut.campus.feature.automation.state.AutomationUiAction

/** 可视化规则编辑器：按“基础配置 → 触发器 → 条件 → 本地动作”清晰卡片流组织。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AutomationRuleEditorSection(
    draft: AutomationEditorDraft,
    onAction: (AutomationUiAction) -> Unit,
    recentRuns: List<AutomationRun> = emptyList(),
    modifier: Modifier = Modifier
) {
    fun update(transform: (AutomationEditorDraft) -> AutomationEditorDraft) {
        onAction(AutomationUiAction.UpdateDraft(transform))
    }

    val activeConditionCount = listOf(
        draft.hasClassToday,
        draft.onCampus,
        draft.focusPeriod,
        draft.commuteTime,
        draft.dataFreshness,
        draft.weatherPrecipitation,
        draft.utilityBalance,
        draft.courseCancellation
    ).count { it } + draft.preservedConditions.size

    val activeActionCount = listOf(
        draft.notify,
        draft.createTask,
        draft.createEvent,
        draft.refreshHome
    ).count { it } + draft.preservedActions.size

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Md)
            .navigationBarsPadding()
            .imePadding()
            .testTag("automation_rule_editor")
            .semantics { isTraversalGroup = true },
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
    ) {
        AutomationSafetyGuardrailCard()

        if (draft.commuteTime && draft.travelMinutesText.isBlank()) {
            Text(stringResource(R.string.cis_automation_need_travel_time), color = MaterialTheme.colorScheme.error)
        }
        if (draft.weatherPrecipitation && !draft.weatherTermsAccepted) {
            Text(stringResource(R.string.cis_automation_need_weather_consent), color = MaterialTheme.colorScheme.error)
        }
        if (recentRuns.isNotEmpty()) {
            XPeachWell(modifier = Modifier.fillMaxWidth().testTag("automation_editor_recent_runs")) {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                    Text(stringResource(R.string.cis_automation_editor_recent_runs), style = MaterialTheme.typography.titleSmall)
                    recentRuns.forEach { run ->
                        val status = resolveRunStatusVisual(run)
                        Text(stringResource(R.string.cis_automation_recent_run, formatAutomationInstant(run.firedAt), status.label))
                        run.evaluations.firstOrNull { !it.effectivePassed }?.reason?.let {
                            Text(text = it, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }

        draft.error?.let { validationError ->
            XPeachWell(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("automation_editor_error_box"),
                containerColor = XPeachTheme.dangerContainer,
                borderColor = XPeachTheme.onDangerContainer.copy(alpha = AlphaTokens.ContainerSoft)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ErrorOutline,
                        contentDescription = null,
                        tint = XPeachTheme.onDangerContainer,
                        modifier = Modifier.size(TouchTargetTokens.IconRegular)
                    )
                    Text(
                        text = validationError,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = XPeachTheme.onDangerContainer
                    )
                }
            }
        }

        // 基础信息卡片
        XPeachCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("automation_editor_basic_card"),
            contentPadding = PaddingValues(SpacingTokens.CardPadding)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                AutomationStepHeader(
                    stepBadge = stringResource(R.string.cis_automation_editor_basic_badge),
                    title = stringResource(R.string.cis_automation_editor_basic_title),
                    subtitle = stringResource(R.string.cis_automation_editor_basic_subtitle)
                )
                draft.templateId?.let { templateId ->
                    XPeachWell(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(
                                R.string.cis_automation_editor_template_notice,
                                displayTemplateTitle(templateId)
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (draft.preservedConditions.isNotEmpty() || draft.preservedActions.isNotEmpty()) {
                    XPeachWell(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = stringResource(
                                R.string.cis_automation_editor_preserved_notice,
                                draft.preservedConditions.size,
                                draft.preservedActions.size
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                AutomationEditorTextField(
                    value = draft.name,
                    label = stringResource(R.string.cis_automation_editor_name_label),
                    modifier = Modifier.testTag("automation_editor_name_field")
                ) { value ->
                    update { it.copy(name = value) }
                }
                EditorSwitchRow(
                    title = stringResource(R.string.cis_automation_editor_enable_title),
                    subtitle = stringResource(R.string.cis_automation_editor_enable_subtitle),
                    checked = draft.enabled,
                    testTag = "automation_switch_rule_enabled"
                ) { value ->
                    update { it.copy(enabled = value) }
                }
                EditorSwitchRow(
                    title = stringResource(R.string.cis_automation_quiet_title),
                    subtitle = stringResource(R.string.cis_automation_quiet_hint, draft.quietZone.id),
                    checked = draft.quietEnabled,
                    testTag = "automation_switch_quiet_hours"
                ) { value -> update { it.copy(quietEnabled = value) } }
                if (draft.quietEnabled) {
                    EditorAdaptivePair(
                        first = { field ->
                            AutomationEditorTextField(
                                value = draft.quietStartText,
                                label = stringResource(R.string.cis_automation_quiet_start),
                                modifier = field
                            ) { value -> update { it.copy(quietStartText = value.take(5)) } }
                        },
                        second = { field ->
                            AutomationEditorTextField(
                                value = draft.quietEndText,
                                label = stringResource(R.string.cis_automation_quiet_end),
                                modifier = field
                            ) { value -> update { it.copy(quietEndText = value.take(5)) } }
                        }
                    )
                }
            }
        }

        // 步骤 1：触发器卡片
        XPeachCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("automation_editor_trigger_card"),
            contentPadding = PaddingValues(SpacingTokens.CardPadding)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                AutomationStepHeader(
                    stepBadge = stringResource(R.string.cis_automation_editor_step_trigger_badge),
                    title = stringResource(R.string.cis_automation_editor_step_trigger_title),
                    subtitle = stringResource(R.string.cis_automation_editor_step_trigger_subtitle),
                    trailingBadge = draft.triggerChoice.label
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    AutomationTriggerChoice.entries.forEach { choice ->
                        val choiceDesc = stringResource(R.string.cis_automation_a11y_trigger_choice, choice.label)
                        XPeachFilterPill(
                            label = choice.label,
                            selected = draft.triggerChoice == choice,
                            onClick = { update { it.copy(triggerChoice = choice) } },
                            modifier = Modifier
                                .defaultMinSize(
                                    minWidth = TouchTargetTokens.MinInteractive,
                                    minHeight = TouchTargetTokens.MinInteractive
                                )
                                .testTag("automation_trigger_${choice.name.lowercase()}")
                                .semantics { contentDescription = choiceDesc }
                        )
                    }
                }
                AutomationTriggerFieldsWell(draft = draft, update = ::update)
            }
        }

        EditorPipelineConnector(
            caption = stringResource(R.string.cis_automation_editor_connector_to_condition)
        )

        // 步骤 2：条件卡片
        XPeachCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("automation_editor_condition_card"),
            contentPadding = PaddingValues(SpacingTokens.CardPadding)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                AutomationStepHeader(
                    stepBadge = stringResource(R.string.cis_automation_editor_step_condition_badge),
                    title = stringResource(R.string.cis_automation_editor_step_condition_title),
                    subtitle = stringResource(R.string.cis_automation_editor_step_condition_subtitle),
                    trailingBadge = stringResource(
                        R.string.cis_automation_editor_active_conditions,
                        activeConditionCount
                    )
                )
                AutomationConditionParamsSections(draft = draft, update = ::update)
            }
        }

        EditorPipelineConnector(
            caption = stringResource(R.string.cis_automation_editor_connector_to_action)
        )

        // 步骤 3：本地动作卡片
        XPeachCard(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("automation_editor_action_card"),
            contentPadding = PaddingValues(SpacingTokens.CardPadding)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                AutomationStepHeader(
                    stepBadge = stringResource(R.string.cis_automation_editor_step_action_badge),
                    title = stringResource(R.string.cis_automation_editor_step_action_title),
                    subtitle = stringResource(R.string.cis_automation_editor_step_action_subtitle),
                    trailingBadge = stringResource(R.string.cis_automation_editor_active_actions, activeActionCount)
                )
                AutomationActionFields(draft = draft, update = ::update)
            }
        }

        // 底部试运行与保存操作区
        EditorSubmitActionBar(
            onDryRun = { onAction(AutomationUiAction.DryRunDraft) },
            onSave = { onAction(AutomationUiAction.SaveDraft) }
        )

        Spacer(modifier = Modifier.height(SpacingTokens.Xl))
    }
}

@Composable
private fun EditorPipelineConnector(caption: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SpacingTokens.Md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
    ) {
        Icon(
            imageVector = Icons.Rounded.ArrowDownward,
            contentDescription = null,
            tint = XPeachTheme.readablePrimary,
            modifier = Modifier.size(TouchTargetTokens.IconRegular)
        )
        Text(
            text = caption,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun EditorSubmitActionBar(
    onDryRun: () -> Unit,
    onSave: () -> Unit
) {
    val stackVertically = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    XPeachCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(SpacingTokens.CardPadding)
    ) {
        if (stackVertically) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                CampusOutlinedButton(
                    label = stringResource(R.string.cis_automation_action_dry_run),
                    leadingIcon = Icons.Rounded.Science,
                    contentDescription = stringResource(R.string.cis_automation_a11y_dry_run_draft),
                    onClick = onDryRun,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("automation_editor_dry_run_button")
                )
                CampusPrimaryButton(
                    label = stringResource(R.string.cis_automation_action_save),
                    leadingIcon = Icons.Rounded.Save,
                    onClick = onSave,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("automation_editor_save_button")
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                CampusOutlinedButton(
                    label = stringResource(R.string.cis_automation_action_dry_run),
                    leadingIcon = Icons.Rounded.Science,
                    contentDescription = stringResource(R.string.cis_automation_a11y_dry_run_draft),
                    onClick = onDryRun,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("automation_editor_dry_run_button")
                )
                CampusPrimaryButton(
                    label = stringResource(R.string.cis_automation_action_save),
                    leadingIcon = Icons.Rounded.Save,
                    onClick = onSave,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("automation_editor_save_button")
                )
            }
        }
    }
}
