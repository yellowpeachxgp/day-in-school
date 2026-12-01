package cn.edu.haut.campus.feature.automation.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.edu.haut.campus.core.automation.ActionOutcome
import cn.edu.haut.campus.core.automation.AutomationRun
import cn.edu.haut.campus.core.automation.Certainty
import cn.edu.haut.campus.core.automation.ConditionResult
import cn.edu.haut.campus.core.automation.Evidence
import cn.edu.haut.campus.core.automation.RunStatus
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.components.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.ElevationTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.automation.R
import java.time.Duration

/**
 * UCR-001 试运行结构化结果面板：
 * 直接消费 `AutomationUiState.latestDryRun: AutomationRun`，清晰展示
 * 条件评估 `evaluations`、命中证据 `evidence`、模拟结果 `outcomes` 与 `ProvenanceBadge(SIMULATED)`；
 * 关闭入口派发 `AutomationUiAction.ClearDryRun`。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun AutomationDryRunResultSheet(
    run: AutomationRun,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val visual = resolveRunStatusVisual(run)
    val sheetShape = RoundedCornerShape(
        topStart = RadiusTokens.Sheet,
        topEnd = RadiusTokens.Sheet
    )
    val durationMs = Duration.between(run.startedAt, run.finishedAt).toMillis().coerceAtLeast(0L)
    val passedCount = run.evaluations.count { it.effectivePassed }
    val scrimDismissDescription = stringResource(R.string.cis_automation_a11y_dismiss_dry_run_scrim)
    val isEarlyAbortedStatus = run.status == RunStatus.DISABLED || run.status == RunStatus.INVALID_RULE
    val evaluationsHeaderText = if (run.evaluations.isEmpty() && isEarlyAbortedStatus) {
        stringResource(R.string.cis_automation_dry_run_eval_header_skipped)
    } else {
        stringResource(
            R.string.cis_automation_dry_run_eval_header,
            passedCount,
            run.evaluations.size
        )
    }
    val outcomesHeaderText = if (run.outcomes.isEmpty() && isEarlyAbortedStatus) {
        stringResource(R.string.cis_automation_dry_run_outcomes_header_skipped)
    } else {
        stringResource(R.string.cis_automation_dry_run_outcomes_header, run.outcomes.size)
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Column(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.scrim.copy(alpha = AlphaTokens.ContainerSoft))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.12f)
                    .defaultMinSize(
                        minWidth = TouchTargetTokens.MinInteractive,
                        minHeight = TouchTargetTokens.MinInteractive
                    )
                    .testTag("automation_dry_run_scrim")
                    .semantics { contentDescription = scrimDismissDescription }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = scrimDismissDescription,
                        onClick = onDismiss
                    )
            )
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(0.88f)
                    .clip(sheetShape)
                    .border(
                        width = BorderTokens.Subtle,
                        color = MaterialTheme.colorScheme.outlineVariant,
                        shape = sheetShape
                    )
                    .testTag("automation_dry_run_sheet")
                    .semantics { isTraversalGroup = true },
                shape = sheetShape,
                color = XPeachTheme.dialogSurfaceColor,
                contentColor = MaterialTheme.colorScheme.onSurface,
                tonalElevation = ElevationTokens.None,
                shadowElevation = ElevationTokens.HudSurface
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .navigationBarsPadding()
                        .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Lg),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .size(
                                width = SizeTokens.SheetDragHandleWidth,
                                height = SizeTokens.SheetDragHandleHeight
                            )
                            .clip(RoundedCornerShape(RadiusTokens.Pill))
                            .background(MaterialTheme.colorScheme.outlineVariant)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                            ) {
                                Text(
                                    text = stringResource(R.string.cis_automation_dry_run_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.semantics { heading() }
                                )
                                ProvenanceBadge(
                                    kind = ProvenanceBadgeKind.SIMULATED,
                                    modifier = Modifier.testTag("automation_dry_run_provenance_badge")
                                )
                            }
                            Text(
                                text = stringResource(
                                    R.string.cis_automation_dry_run_time,
                                    formatAutomationInstant(run.firedAt),
                                    durationMs
                                ),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .defaultMinSize(
                                    minWidth = TouchTargetTokens.MinInteractive,
                                    minHeight = TouchTargetTokens.MinInteractive
                                )
                                .testTag("automation_dry_run_close_icon")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = stringResource(R.string.cis_automation_a11y_close_dry_run),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(TouchTargetTokens.IconDefault)
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
                    ) {
                        XPeachWell(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = visual.containerColor,
                            borderColor = visual.contentColor.copy(alpha = AlphaTokens.ContainerSoft),
                            contentPadding = PaddingValues(SpacingTokens.CardPadding)
                        ) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                                ) {
                                    Icon(
                                        imageVector = visual.icon,
                                        contentDescription = null,
                                        tint = visual.contentColor,
                                        modifier = Modifier.size(TouchTargetTokens.IconLg)
                                    )
                                    Text(
                                        text = visual.label,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = visual.contentColor
                                    )
                                }
                                run.statusReason?.let { reason ->
                                    Text(
                                        text = reason,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = visual.contentColor
                                    )
                                }
                                Text(
                                    text = stringResource(R.string.cis_automation_dry_run_disclaimer),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = visual.contentColor
                                )
                            }
                        }

                        Text(
                            text = evaluationsHeaderText,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() }
                        )
                        if (run.evaluations.isEmpty()) {
                            Text(
                                text = resolveEmptyEvaluationsMessage(run.status),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            run.evaluations.forEach { evaluation ->
                                DryRunEvaluationCard(evaluation = evaluation)
                            }
                        }

                        XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)

                        Text(
                            text = outcomesHeaderText,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.semantics { heading() }
                        )
                        if (run.outcomes.isEmpty()) {
                            Text(
                                text = resolveEmptyOutcomesMessage(run.status),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            run.outcomes.forEach { outcome ->
                                DryRunOutcomeCard(outcome = outcome)
                            }
                        }

                        Spacer(modifier = Modifier.height(SpacingTokens.Md))
                    }

                    CampusOutlinedButton(
                        label = stringResource(R.string.cis_automation_action_close_dry_run),
                        contentDescription = stringResource(R.string.cis_automation_a11y_close_dry_run),
                        onClick = onDismiss,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("automation_dry_run_close_button")
                    )
                }
            }
        }
    }
}

@Composable
private fun resolveEmptyEvaluationsMessage(status: RunStatus): String = when (status) {
    RunStatus.DISABLED -> stringResource(R.string.cis_automation_dry_run_eval_empty_disabled)
    RunStatus.INVALID_RULE -> stringResource(R.string.cis_automation_dry_run_eval_empty_invalid_rule)
    RunStatus.CONDITIONS_NOT_MET -> stringResource(R.string.cis_automation_dry_run_eval_empty_not_met)
    RunStatus.WOULD_EXECUTE,
    RunStatus.EXECUTED,
    RunStatus.PARTIAL_FAILED,
    RunStatus.FAILED,
    RunStatus.SUPPRESSED,
    RunStatus.INDETERMINATE -> stringResource(R.string.cis_automation_dry_run_eval_empty)
}

@Composable
private fun resolveEmptyOutcomesMessage(status: RunStatus): String = when (status) {
    RunStatus.DISABLED -> stringResource(R.string.cis_automation_dry_run_outcomes_empty_disabled)
    RunStatus.INVALID_RULE -> stringResource(R.string.cis_automation_dry_run_outcomes_empty_invalid_rule)
    RunStatus.CONDITIONS_NOT_MET -> stringResource(R.string.cis_automation_dry_run_outcomes_empty)
    RunStatus.SUPPRESSED -> stringResource(R.string.cis_automation_dry_run_outcomes_empty_suppressed)
    RunStatus.WOULD_EXECUTE,
    RunStatus.EXECUTED,
    RunStatus.PARTIAL_FAILED,
    RunStatus.FAILED,
    RunStatus.INDETERMINATE -> stringResource(R.string.cis_automation_dry_run_outcomes_empty_generic)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DryRunEvaluationCard(evaluation: ConditionResult) {
    val (statusLabel, containerColor, contentColor) = when {
        evaluation.effectivePassed -> Triple(
            stringResource(R.string.cis_automation_eval_passed),
            XPeachTheme.successContainer,
            XPeachTheme.onSuccessContainer
        )
        evaluation.certainty == Certainty.UNKNOWN -> Triple(
            stringResource(R.string.cis_automation_eval_unknown),
            XPeachTheme.warnContainer,
            XPeachTheme.onWarnContainer
        )
        else -> Triple(
            stringResource(R.string.cis_automation_eval_failed),
            XPeachTheme.dangerContainer,
            XPeachTheme.onDangerContainer
        )
    }
    val reasonMentionsStale = evaluation.reason?.let {
        it.contains("过期") || it.contains("陈旧") || it.contains("stale", ignoreCase = true)
    } == true

    XPeachWell(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(SpacingTokens.WellPadding)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = localizedConditionType(evaluation.conditionType),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                XPeachStatusBadge(
                    text = statusLabel,
                    containerColor = containerColor,
                    contentColor = contentColor
                )
                if (reasonMentionsStale) {
                    ProvenanceBadge(kind = ProvenanceBadgeKind.STALE, compact = true)
                }
            }

            evaluation.reason?.let { reason ->
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (evaluation.evidence.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.cis_automation_dry_run_evidence_header),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                evaluation.evidence.forEach { evidence ->
                    DryRunEvidenceRow(evidence = evidence)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DryRunEvidenceRow(evidence: Evidence) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(RadiusTokens.Sm))
            .background(XPeachTheme.nestedItemColor)
            .padding(horizontal = SpacingTokens.Md, vertical = SpacingTokens.Sm),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
        ) {
            Text(
                text = evidence.source,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = XPeachTheme.readablePrimary
            )
            evidence.at?.let { sampledAt ->
                Text(
                    text = formatAutomationInstant(sampledAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Text(
            text = evidence.detail,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DryRunOutcomeCard(outcome: ActionOutcome) {
    val (statusLabel, colors) = localizedOutcomeStatus(outcome.status)

    XPeachWell(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(SpacingTokens.WellPadding)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = localizedActionType(outcome.actionType),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                XPeachStatusBadge(
                    text = statusLabel,
                    containerColor = colors.first,
                    contentColor = colors.second
                )
                XPeachStatusBadge(
                    text = localizedActionRisk(outcome.risk),
                    containerColor = MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            outcome.detail?.let { detail ->
                Text(
                    text = detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            outcome.evidence.forEach { evidence ->
                DryRunEvidenceRow(evidence = evidence)
            }
        }
    }
}
