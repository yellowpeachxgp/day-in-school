package cn.edu.haut.campus.feature.automation.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.automation.ActionOutcome
import cn.edu.haut.campus.core.automation.AutomationRun
import cn.edu.haut.campus.core.automation.Certainty
import cn.edu.haut.campus.core.automation.ConditionResult
import cn.edu.haut.campus.core.automation.RunStatus
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.components.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.automation.R

/** 运行记录时间线：按时间顺序呈现命中、跳过、陈旧忽略、模拟试运行与异常记录，并附带 ProvenanceBadge。 */
@Composable
internal fun AutomationRunHistorySection(
    runs: List<AutomationRun>,
    onBackToList: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (runs.isEmpty()) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Xl)
                .navigationBarsPadding(),
            contentAlignment = Alignment.Center
        ) {
            CampusStateView(
                state = CampusViewState.Empty(
                    title = stringResource(R.string.cis_automation_runs_empty_title),
                    description = stringResource(R.string.cis_automation_runs_empty_desc),
                    primaryAction = CampusStateAction(
                        label = stringResource(R.string.cis_automation_action_back_list),
                        onClick = onBackToList
                    )
                )
            )
        }
        return
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Md)
            .navigationBarsPadding()
            .testTag("automation_run_history_list"),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
    ) {
        AutomationRunSummaryCard(runs = runs)
        runs.forEach { run ->
            AutomationRunTimelineCard(run = run)
        }
        Spacer(modifier = Modifier.height(SpacingTokens.Xl))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AutomationRunSummaryCard(runs: List<AutomationRun>) {
    val hitCount = runs.count { it.status == RunStatus.EXECUTED || it.status == RunStatus.WOULD_EXECUTE }
    val skippedCount = runs.count {
        it.status == RunStatus.CONDITIONS_NOT_MET ||
            it.status == RunStatus.SUPPRESSED ||
            it.status == RunStatus.DISABLED
    }
    val errorCount = runs.count {
        it.status == RunStatus.FAILED ||
            it.status == RunStatus.PARTIAL_FAILED ||
            it.status == RunStatus.INVALID_RULE ||
            it.status == RunStatus.INDETERMINATE
    }

    XPeachCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(SpacingTokens.CardPadding)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            Text(
                text = stringResource(R.string.cis_automation_runs_summary_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = stringResource(R.string.cis_automation_runs_summary_subtitle, runs.size),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                XPeachStatusBadge(
                    text = stringResource(R.string.cis_automation_runs_stat_hit, hitCount),
                    containerColor = XPeachTheme.successContainer,
                    contentColor = XPeachTheme.onSuccessContainer
                )
                XPeachStatusBadge(
                    text = stringResource(R.string.cis_automation_runs_stat_skipped, skippedCount),
                    containerColor = XPeachTheme.warnContainer,
                    contentColor = XPeachTheme.onWarnContainer
                )
                XPeachStatusBadge(
                    text = stringResource(R.string.cis_automation_runs_stat_error, errorCount),
                    containerColor = if (errorCount > 0) {
                        XPeachTheme.dangerContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    contentColor = if (errorCount > 0) {
                        XPeachTheme.onDangerContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AutomationRunTimelineCard(run: AutomationRun) {
    val visual = resolveRunStatusVisual(run)

    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("automation_run_card_${run.runId}")
            .semantics { isTraversalGroup = true },
        contentPadding = PaddingValues(SpacingTokens.CardPadding)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    Box(
                        modifier = Modifier
                            .size(SizeTokens.Size28)
                            .clip(CircleShape)
                            .background(visual.containerColor)
                            .clearAndSetSemantics {},
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = visual.icon,
                            contentDescription = null,
                            tint = visual.contentColor,
                            modifier = Modifier.size(TouchTargetTokens.IconMd)
                        )
                    }
                    Text(
                        text = visual.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                ProvenanceBadge(
                    kind = visual.provenanceKind,
                    compact = true
                )
            }

            Text(
                text = stringResource(
                    R.string.cis_automation_runs_time_range,
                    formatAutomationInstant(run.firedAt),
                    formatAutomationInstant(run.finishedAt)
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            run.statusReason?.let { reason ->
                Text(
                    text = reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (run.evaluations.isNotEmpty()) {
                XPeachWell(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(SpacingTokens.WellPadding)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        Text(
                            text = stringResource(R.string.cis_automation_runs_eval_section),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        run.evaluations.forEachIndexed { index, evaluation ->
                            if (index > 0) {
                                XPeachInsetDivider(verticalPadding = SpacingTokens.Xxs)
                            }
                            RunEvaluationRow(evaluation = evaluation)
                        }
                    }
                }
            }

            if (run.outcomes.isNotEmpty()) {
                XPeachWell(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(SpacingTokens.WellPadding)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        Text(
                            text = stringResource(R.string.cis_automation_runs_outcome_section),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        run.outcomes.forEachIndexed { index, outcome ->
                            if (index > 0) {
                                XPeachInsetDivider(verticalPadding = SpacingTokens.Xxs)
                            }
                            RunOutcomeRow(outcome = outcome)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RunEvaluationRow(evaluation: ConditionResult) {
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

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
        ) {
            Text(
                text = localizedConditionType(evaluation.conditionType),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            XPeachStatusBadge(
                text = statusLabel,
                containerColor = containerColor,
                contentColor = contentColor
            )
        }
        evaluation.reason?.let { reason ->
            Text(
                text = reason,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        evaluation.evidence.take(3).forEach { evidence ->
            Text(
                text = "${evidence.source}：${evidence.detail}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RunOutcomeRow(outcome: ActionOutcome) {
    val (statusLabel, colors) = localizedOutcomeStatus(outcome.status)

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
    ) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
        ) {
            Text(
                text = localizedActionType(outcome.actionType),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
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
    }
}
