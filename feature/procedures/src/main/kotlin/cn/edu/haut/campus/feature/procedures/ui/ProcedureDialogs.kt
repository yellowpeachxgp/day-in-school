package cn.edu.haut.campus.feature.procedures.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.components.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.procedures.R
import cn.edu.haut.campus.feature.procedures.state.ProcedureFeedbackDraft
import cn.edu.haut.campus.feature.procedures.state.ProcedureFeedbackKind
import cn.edu.haut.campus.feature.procedures.state.ProcedureLinkOpenFailure
import cn.edu.haut.campus.feature.procedures.state.ProcedureScheduleDraft
import cn.edu.haut.campus.feature.procedures.state.ProceduresUiAction

@Composable
internal fun ProcedureNoticeBanner(
    message: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    XPeachWell(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        borderColor = XPeachTheme.readablePrimary.copy(alpha = AlphaTokens.ContainerSoft)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = XPeachTheme.readablePrimary,
                    modifier = Modifier.size(SizeTokens.IconLg)
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f)
                )
            }
            ProceduresAdaptiveActions { actionMod ->
                CampusTextButton(
                    label = actionLabel,
                    onClick = onAction,
                    modifier = actionMod
                )
            }
        }
    }
}

@Composable
internal fun ProcedureWarningWell(
    title: String,
    body: String,
    danger: Boolean
) {
    val container = if (danger) XPeachTheme.dangerContainer else XPeachTheme.warnContainer
    val contentColor = if (danger) XPeachTheme.onDangerContainer else XPeachTheme.onWarnContainer
    XPeachWell(
        modifier = Modifier.fillMaxWidth(),
        containerColor = container,
        borderColor = contentColor.copy(alpha = AlphaTokens.ContainerSoft)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            Icon(
                imageVector = Icons.Rounded.WarningAmber,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(SizeTokens.IconLg)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = contentColor
                )
            }
        }
    }
}

@Composable
internal fun ProcedureScheduleDialog(
    draft: ProcedureScheduleDraft,
    onAction: (ProceduresUiAction) -> Unit
) {
    XPeachAlertDialog(
        onDismissRequest = { onAction(ProceduresUiAction.CloseSchedule) },
        title = { Text(stringResource(R.string.cis_procedures_dialog_schedule_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
            ) {
                Text(
                    text = draft.stepTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.cis_procedures_dialog_schedule_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = draft.dateTimeInput,
                    onValueChange = { onAction(ProceduresUiAction.ScheduleDateTimeChanged(it)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.cis_procedures_dialog_schedule_time_label)) },
                    placeholder = { Text(stringResource(R.string.cis_procedures_dialog_schedule_time_placeholder)) }
                )
                OutlinedTextField(
                    value = draft.durationInput,
                    onValueChange = { onAction(ProceduresUiAction.ScheduleDurationChanged(it)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.cis_procedures_dialog_schedule_duration_label)) },
                    placeholder = { Text(stringResource(R.string.cis_procedures_dialog_schedule_duration_placeholder)) }
                )
                draft.errorMessage?.let { errorMsg ->
                    Text(
                        text = errorMsg,
                        color = XPeachTheme.onDangerContainer,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            CampusPrimaryButton(
                label = stringResource(R.string.cis_procedures_action_save_schedule),
                onClick = { onAction(ProceduresUiAction.SubmitSchedule) }
            )
        },
        dismissButton = {
            CampusTextButton(
                label = stringResource(R.string.cis_procedures_action_cancel),
                onClick = { onAction(ProceduresUiAction.CloseSchedule) }
            )
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProcedureFeedbackDialog(
    draft: ProcedureFeedbackDraft,
    onAction: (ProceduresUiAction) -> Unit
) {
    XPeachAlertDialog(
        onDismissRequest = { onAction(ProceduresUiAction.CloseFeedback) },
        title = { Text(stringResource(R.string.cis_procedures_dialog_feedback_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
            ) {
                Text(
                    text = draft.itemTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = stringResource(R.string.cis_procedures_dialog_feedback_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    ProcedureFeedbackKind.entries.forEach { kind ->
                        XPeachFilterPill(
                            label = kind.label,
                            selected = draft.kind == kind,
                            onClick = { onAction(ProceduresUiAction.FeedbackKindSelected(kind)) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                    }
                }
                OutlinedTextField(
                    value = draft.note,
                    onValueChange = { onAction(ProceduresUiAction.FeedbackNoteChanged(it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.cis_procedures_dialog_feedback_note_label)) },
                    placeholder = { Text(stringResource(R.string.cis_procedures_dialog_feedback_note_placeholder)) }
                )
                draft.generatedText?.let { generated ->
                    Text(
                        text = stringResource(R.string.cis_procedures_dialog_feedback_draft_title),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    XPeachWell(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = XPeachTheme.elevatedWellColor
                    ) {
                        SelectionContainer {
                            Text(
                                text = generated,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    ProceduresAdaptiveActions { actionMod ->
                        CampusTonalButton(
                            label = stringResource(R.string.cis_procedures_action_copy_draft),
                            onClick = { onAction(ProceduresUiAction.CopyFeedback) },
                            modifier = actionMod
                        )
                        CampusOutlinedButton(
                            label = stringResource(R.string.cis_procedures_action_contribution_guide),
                            onClick = { onAction(ProceduresUiAction.OpenContributionGuide) },
                            modifier = actionMod
                        )
                    }
                }
            }
        },
        confirmButton = {
            CampusPrimaryButton(
                label = stringResource(R.string.cis_procedures_action_generate_draft),
                onClick = { onAction(ProceduresUiAction.GenerateFeedback) }
            )
        },
        dismissButton = {
            CampusTextButton(
                label = stringResource(R.string.cis_procedures_action_close),
                onClick = { onAction(ProceduresUiAction.CloseFeedback) }
            )
        }
    )
}

@Composable
internal fun ProcedureRestartDialog(
    onAction: (ProceduresUiAction) -> Unit
) {
    XPeachAlertDialog(
        onDismissRequest = { onAction(ProceduresUiAction.CancelRestart) },
        title = { Text(stringResource(R.string.cis_procedures_dialog_restart_title)) },
        text = {
            Text(
                text = stringResource(R.string.cis_procedures_dialog_restart_body),
                style = MaterialTheme.typography.bodyMedium
            )
        },
        confirmButton = {
            CampusPrimaryButton(
                label = stringResource(R.string.cis_procedures_action_confirm_restart),
                onClick = { onAction(ProceduresUiAction.ConfirmRestart) }
            )
        },
        dismissButton = {
            CampusTextButton(
                label = stringResource(R.string.cis_procedures_action_cancel),
                onClick = { onAction(ProceduresUiAction.CancelRestart) }
            )
        }
    )
}

@Composable
internal fun ProcedureLinkFailureDialog(
    failure: ProcedureLinkOpenFailure,
    onAction: (ProceduresUiAction) -> Unit
) {
    XPeachAlertDialog(
        onDismissRequest = { onAction(ProceduresUiAction.DismissLinkFailure) },
        title = {
            Text(
                stringResource(
                    if (failure.sourceItemId == null) R.string.cis_procedures_dialog_link_guide_title
                    else R.string.cis_procedures_dialog_link_source_title
                )
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(
                    text = stringResource(R.string.cis_procedures_dialog_link_body, failure.url),
                    style = MaterialTheme.typography.bodyMedium
                )
                failure.sourceItemId?.let { id ->
                    CampusTextButton(
                        label = stringResource(R.string.cis_procedures_copy_url),
                        onClick = { onAction(ProceduresUiAction.CopySource(id, failure.url)) }
                    )
                }
            }
        },
        confirmButton = {
            if (failure.sourceItemId != null) {
                CampusPrimaryButton(
                    label = stringResource(R.string.cis_procedures_action_feedback_link),
                    onClick = { onAction(ProceduresUiAction.FeedbackOnLinkFailure) }
                )
            } else {
                CampusPrimaryButton(
                    label = stringResource(R.string.cis_procedures_action_close),
                    onClick = { onAction(ProceduresUiAction.DismissLinkFailure) }
                )
            }
        },
        dismissButton = if (failure.sourceItemId != null) {
            {
                CampusTextButton(
                    label = stringResource(R.string.cis_procedures_action_close),
                    onClick = { onAction(ProceduresUiAction.DismissLinkFailure) }
                )
            }
        } else {
            null
        }
    )
}
