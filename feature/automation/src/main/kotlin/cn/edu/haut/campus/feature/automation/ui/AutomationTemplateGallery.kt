package cn.edu.haut.campus.feature.automation.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddTask
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.DirectionsTransit
import androidx.compose.material.icons.rounded.Umbrella
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.automation.BuiltinAutomationTemplates
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachSectionHeader
import cn.edu.haut.campus.core.designsystem.components.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.automation.R
import cn.edu.haut.campus.feature.automation.state.AutomationTemplateUiItem
import cn.edu.haut.campus.feature.automation.state.AutomationUiAction

private data class TemplatePipelineSummary(
    val icon: ImageVector,
    val triggerText: String,
    val conditionText: String,
    val actionText: String
)

/** 内置规则模板画廊：清晰呈现 4 个内置模板的触发/条件/动作摘要、所需证据与一键套用入口。 */
@Composable
internal fun AutomationTemplateGallery(
    templates: List<AutomationTemplateUiItem>,
    onAction: (AutomationUiAction) -> Unit,
    modifier: Modifier = Modifier
) {
    if (templates.isEmpty()) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("automation_template_gallery")
            .semantics { isTraversalGroup = true },
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
    ) {
        XPeachSectionHeader(
            title = stringResource(R.string.cis_automation_section_templates_title),
            subtitle = stringResource(R.string.cis_automation_section_templates_subtitle),
            trailing = {
                XPeachStatusBadge(
                    text = stringResource(R.string.cis_automation_templates_count_badge, templates.size),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = XPeachTheme.readablePrimary
                )
            }
        )
        templates.forEach { template ->
            AutomationTemplateCard(
                template = template,
                onApply = { onAction(AutomationUiAction.UseTemplate(template.id)) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AutomationTemplateCard(
    template: AutomationTemplateUiItem,
    onApply: () -> Unit
) {
    val summary = resolveTemplatePipelineSummary(template.id)

    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("automation_template_card_${template.id}")
            .semantics { isTraversalGroup = true },
        contentPadding = PaddingValues(SpacingTokens.CardPadding)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
                ) {
                    Box(
                        modifier = Modifier
                            .size(SizeTokens.Size40)
                            .clip(RoundedCornerShape(RadiusTokens.IconBox))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .clearAndSetSemantics {},
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = summary.icon,
                            contentDescription = null,
                            tint = XPeachTheme.readablePrimary,
                            modifier = Modifier.size(TouchTargetTokens.IconLg)
                        )
                    }
                    Text(
                        text = template.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                XPeachStatusBadge(
                    text = stringResource(R.string.cis_automation_template_default_off),
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = template.description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            XPeachWell(
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(SpacingTokens.WellPadding)
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    TemplatePipelineLine(
                        stageLabel = stringResource(R.string.cis_automation_pipeline_trigger),
                        detail = summary.triggerText
                    )
                    TemplatePipelineLine(
                        stageLabel = stringResource(R.string.cis_automation_pipeline_condition),
                        detail = summary.conditionText
                    )
                    TemplatePipelineLine(
                        stageLabel = stringResource(R.string.cis_automation_pipeline_action),
                        detail = summary.actionText
                    )
                }
            }

            if (template.requiredEvidence.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                    Text(
                        text = stringResource(R.string.cis_automation_template_evidence_label),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                    ) {
                        template.requiredEvidence.forEach { evidence ->
                            XPeachStatusBadge(
                                text = evidence,
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            CampusTonalButton(
                label = stringResource(R.string.cis_automation_action_apply_template),
                leadingIcon = Icons.Rounded.AddTask,
                contentDescription = stringResource(R.string.cis_automation_a11y_use_template, template.title),
                onClick = onApply,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("automation_use_template_${template.id}")
            )
        }
    }
}

@Composable
private fun TemplatePipelineLine(
    stageLabel: String,
    detail: String
) {
    val stackVertically = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    if (stackVertically) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
        ) {
            XPeachStatusBadge(
                text = stageLabel,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = XPeachTheme.readablePrimary
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
            verticalAlignment = Alignment.Top
        ) {
            XPeachStatusBadge(
                text = stageLabel,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = XPeachTheme.readablePrimary
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun resolveTemplatePipelineSummary(templateId: String): TemplatePipelineSummary = when (templateId) {
    BuiltinAutomationTemplates.TEMPLATE_EARLY_RAIN_UMBRELLA -> TemplatePipelineSummary(
        icon = Icons.Rounded.Umbrella,
        triggerText = stringResource(R.string.cis_automation_tpl_rain_trigger),
        conditionText = stringResource(R.string.cis_automation_tpl_rain_condition),
        actionText = stringResource(R.string.cis_automation_tpl_rain_action)
    )
    BuiltinAutomationTemplates.TEMPLATE_CROSS_CAMPUS_COMMUTE -> TemplatePipelineSummary(
        icon = Icons.Rounded.DirectionsTransit,
        triggerText = stringResource(R.string.cis_automation_tpl_commute_trigger),
        conditionText = stringResource(R.string.cis_automation_tpl_commute_condition),
        actionText = stringResource(R.string.cis_automation_tpl_commute_action)
    )
    BuiltinAutomationTemplates.TEMPLATE_FRIDAY_UTILITY_LOW_BALANCE -> TemplatePipelineSummary(
        icon = Icons.Rounded.Bolt,
        triggerText = stringResource(R.string.cis_automation_tpl_utility_trigger),
        conditionText = stringResource(R.string.cis_automation_tpl_utility_condition),
        actionText = stringResource(R.string.cis_automation_tpl_utility_action)
    )
    BuiltinAutomationTemplates.TEMPLATE_COURSE_CANCELLED_STUDY -> TemplatePipelineSummary(
        icon = Icons.Rounded.AutoStories,
        triggerText = stringResource(R.string.cis_automation_tpl_cancel_trigger),
        conditionText = stringResource(R.string.cis_automation_tpl_cancel_condition),
        actionText = stringResource(R.string.cis_automation_tpl_cancel_action)
    )
    else -> TemplatePipelineSummary(
        icon = Icons.Rounded.AutoAwesome,
        triggerText = stringResource(R.string.cis_automation_tpl_generic_trigger),
        conditionText = stringResource(R.string.cis_automation_tpl_generic_condition),
        actionText = stringResource(R.string.cis_automation_tpl_generic_action)
    )
}
