package cn.edu.haut.campus.feature.automation.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import cn.edu.haut.campus.core.designsystem.XPeachSwitch as Switch
import androidx.compose.material3.Text
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.automation.AutomationRule
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachSectionHeader
import cn.edu.haut.campus.core.designsystem.components.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.feature.automation.R
import cn.edu.haut.campus.feature.automation.state.AutomationScreenStatus
import cn.edu.haut.campus.feature.automation.state.AutomationUiAction
import cn.edu.haut.campus.feature.automation.state.AutomationUiState
import cn.edu.haut.campus.feature.automation.state.actionSummary
import cn.edu.haut.campus.feature.automation.state.triggerSummary

@Composable
internal fun AutomationSavedRulesSection(
    rules: List<AutomationRule>,
    onAction: (AutomationUiAction) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { isTraversalGroup = true },
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
    ) {
        XPeachSectionHeader(
            title = stringResource(R.string.cis_automation_section_rules_title),
            subtitle = stringResource(R.string.cis_automation_section_rules_subtitle),
            trailing = {
                XPeachStatusBadge(
                    text = stringResource(R.string.cis_automation_rules_count_badge, rules.size),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = XPeachTheme.readablePrimary
                )
            }
        )
        if (rules.isEmpty()) {
            XPeachWell(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(R.string.cis_automation_rules_empty_inline),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        } else {
            rules.forEach { rule ->
                AutomationRuleCard(rule = rule, onAction = onAction)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AutomationRuleCard(
    rule: AutomationRule,
    onAction: (AutomationUiAction) -> Unit
) {
    val toggleDescription = stringResource(R.string.cis_automation_a11y_toggle_rule, rule.name)
    val deleteShape = RoundedCornerShape(
        if (XPeachTheme.isLiquidGlass) RadiusTokens.Pill else RadiusTokens.Control
    )

    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("automation_rule_card_${rule.id}")
            .semantics { isTraversalGroup = true },
        contentPadding = PaddingValues(SpacingTokens.CardPadding)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    Text(
                        text = rule.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                    ) {
                        XPeachStatusBadge(
                            text = stringResource(
                                if (rule.enabled) {
                                    R.string.cis_automation_rule_enabled
                                } else {
                                    R.string.cis_automation_rule_paused
                                }
                            ),
                            containerColor = if (rule.enabled) {
                                XPeachTheme.successContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant
                            },
                            contentColor = if (rule.enabled) {
                                XPeachTheme.onSuccessContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                        XPeachStatusBadge(
                            text = stringResource(
                                R.string.cis_automation_rule_meta_counts,
                                rule.conditions.size,
                                rule.actions.size
                            ),
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .defaultMinSize(
                            minWidth = TouchTargetTokens.MinInteractive,
                            minHeight = TouchTargetTokens.MinInteractive
                        )
                        .clip(RoundedCornerShape(RadiusTokens.Pill))
                        .testTag("automation_rule_switch_${rule.id}")
                        .semantics(mergeDescendants = true) {
                            role = Role.Switch
                            toggleableState = ToggleableState(rule.enabled)
                            contentDescription = toggleDescription
                        }
                        .clickable(role = Role.Switch) {
                            onAction(AutomationUiAction.SetEnabled(rule, !rule.enabled))
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Switch(
                        checked = rule.enabled,
                        onCheckedChange = null,
                        modifier = Modifier.clearAndSetSemantics {}
                    )
                }
            }

            XPeachWell(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    Text(
                        text = "${stringResource(R.string.cis_automation_pipeline_trigger)}：${triggerSummary(rule)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "${stringResource(R.string.cis_automation_pipeline_action)}：${actionSummary(rule)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    rule.templateId?.let { templateId ->
                        Text(
                            text = stringResource(
                                R.string.cis_automation_rule_from_template,
                                displayTemplateTitle(templateId)
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                CampusTonalButton(
                    label = stringResource(R.string.cis_automation_action_runs),
                    leadingIcon = Icons.Rounded.History,
                    contentDescription = stringResource(R.string.cis_automation_a11y_open_runs, rule.name),
                    onClick = { onAction(AutomationUiAction.OpenRuns(rule)) },
                    modifier = Modifier.testTag("automation_rule_runs_${rule.id}")
                )
                CampusOutlinedButton(
                    label = stringResource(R.string.cis_automation_action_edit),
                    leadingIcon = Icons.Rounded.Edit,
                    contentDescription = stringResource(R.string.cis_automation_a11y_edit_rule, rule.name),
                    onClick = { onAction(AutomationUiAction.EditRule(rule)) },
                    modifier = Modifier.testTag("automation_rule_edit_${rule.id}")
                )
                val deleteA11y = stringResource(R.string.cis_automation_a11y_delete_rule, rule.name)
                TextButton(
                    onClick = { onAction(AutomationUiAction.DeleteRule(rule)) },
                    shape = deleteShape,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    contentPadding = PaddingValues(
                        horizontal = SpacingTokens.Lg,
                        vertical = SpacingTokens.ButtonVertical
                    ),
                    modifier = Modifier
                        .defaultMinSize(
                            minWidth = TouchTargetTokens.TextActionButtonMinWidth,
                            minHeight = TouchTargetTokens.ActionButtonMinHeight
                        )
                        .testTag("automation_rule_delete_${rule.id}")
                        .semantics { contentDescription = deleteA11y }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = null,
                            modifier = Modifier.size(TouchTargetTokens.IconRegular)
                        )
                        Text(
                            text = stringResource(R.string.cis_automation_action_delete),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun AutomationUiState.toCampusViewState(
    onAction: (AutomationUiAction) -> Unit
): CampusViewState = when (effectiveStatus) {
    AutomationScreenStatus.LOADING -> CampusViewState.Loading(
        title = stringResource(R.string.cis_automation_state_loading_title),
        description = statusDetail ?: stringResource(R.string.cis_automation_state_loading_desc),
        progress = MotionTokens.ReducedMotionStaticLoadingProgress
    )
    AutomationScreenStatus.EMPTY -> CampusViewState.Empty(
        title = stringResource(R.string.cis_automation_state_empty_title),
        description = statusDetail ?: stringResource(R.string.cis_automation_state_empty_desc),
        primaryAction = CampusStateAction(
            label = stringResource(R.string.cis_automation_action_create_first),
            onClick = { onAction(AutomationUiAction.NewRule) }
        )
    )
    AutomationScreenStatus.CONTENT -> CampusViewState.Content
    AutomationScreenStatus.PARTIAL -> CampusViewState.Partial(
        title = stringResource(R.string.cis_automation_state_partial_title),
        description = statusDetail ?: stringResource(R.string.cis_automation_state_partial_desc),
        provenanceKind = ProvenanceBadgeKind.ESTIMATED,
        primaryAction = CampusStateAction(
            label = stringResource(R.string.cis_automation_action_retry),
            onClick = { onAction(AutomationUiAction.Retry) }
        )
    )
    AutomationScreenStatus.STALE -> CampusViewState.Stale(
        title = stringResource(R.string.cis_automation_state_stale_title),
        description = statusDetail ?: stringResource(R.string.cis_automation_state_stale_desc),
        primaryAction = CampusStateAction(
            label = stringResource(R.string.cis_automation_action_retry),
            onClick = { onAction(AutomationUiAction.Retry) }
        )
    )
    AutomationScreenStatus.ERROR_RETRYABLE -> CampusViewState.Error(
        title = stringResource(R.string.cis_automation_state_error_retryable_title),
        description = statusDetail ?: stringResource(R.string.cis_automation_state_error_retryable_desc),
        retryable = true,
        primaryAction = CampusStateAction(
            label = stringResource(R.string.cis_automation_action_retry),
            onClick = { onAction(AutomationUiAction.Retry) }
        )
    )
    AutomationScreenStatus.ERROR_NON_RETRYABLE -> CampusViewState.Error(
        title = stringResource(R.string.cis_automation_state_error_terminal_title),
        description = statusDetail ?: stringResource(R.string.cis_automation_state_error_terminal_desc),
        retryable = statusRetryable,
        primaryAction = if (statusRetryable) {
            CampusStateAction(
                label = stringResource(R.string.cis_automation_action_retry),
                onClick = { onAction(AutomationUiAction.Retry) }
            )
        } else {
            null
        },
        secondaryAction = CampusStateAction(
            label = stringResource(R.string.cis_automation_action_back),
            onClick = { onAction(AutomationUiAction.Back) }
        )
    )
    AutomationScreenStatus.NEEDS_PERMISSION -> CampusViewState.NeedsPermission(
        title = stringResource(R.string.cis_automation_state_needs_permission_title),
        description = statusDetail ?: stringResource(R.string.cis_automation_state_needs_permission_desc),
        permissionSummary = stringResource(R.string.cis_automation_state_needs_permission_summary),
        primaryAction = CampusStateAction(
            label = stringResource(R.string.cis_automation_action_recheck),
            onClick = { onAction(AutomationUiAction.Retry) }
        ),
        secondaryAction = CampusStateAction(
            label = stringResource(R.string.cis_automation_action_back),
            onClick = { onAction(AutomationUiAction.Back) }
        )
    )
    AutomationScreenStatus.NEEDS_LOGIN -> CampusViewState.NeedsLogin(
        title = stringResource(R.string.cis_automation_state_needs_login_title),
        description = statusDetail ?: stringResource(R.string.cis_automation_state_needs_login_desc),
        primaryAction = CampusStateAction(
            label = stringResource(R.string.cis_automation_action_recheck),
            onClick = { onAction(AutomationUiAction.Retry) }
        ),
        secondaryAction = CampusStateAction(
            label = stringResource(R.string.cis_automation_action_back),
            onClick = { onAction(AutomationUiAction.Back) }
        )
    )
    AutomationScreenStatus.OFFLINE -> CampusViewState.Offline(
        title = stringResource(R.string.cis_automation_state_offline_title),
        description = statusDetail ?: stringResource(R.string.cis_automation_state_offline_desc),
        hasCachedContent = rules.isNotEmpty() || templates.isNotEmpty(),
        primaryAction = CampusStateAction(
            label = stringResource(R.string.cis_automation_action_retry),
            onClick = { onAction(AutomationUiAction.Retry) }
        )
    )
    AutomationScreenStatus.UNSUPPORTED -> CampusViewState.Unsupported(
        title = stringResource(R.string.cis_automation_state_unsupported_title),
        description = statusDetail ?: stringResource(R.string.cis_automation_state_unsupported_desc),
        capabilityState = CapabilityState.UNSUPPORTED,
        secondaryAction = CampusStateAction(
            label = stringResource(R.string.cis_automation_action_back),
            onClick = { onAction(AutomationUiAction.Back) }
        )
    )
}
