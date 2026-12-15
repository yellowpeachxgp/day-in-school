package cn.edu.haut.campus.feature.procedures.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachSectionHeader
import cn.edu.haut.campus.core.designsystem.components.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.guide.GuideStepStatus
import cn.edu.haut.campus.core.model.Staleness
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.packages.datapack.DataPackContactKind
import cn.edu.haut.campus.core.packages.datapack.DataPackFreshness
import cn.edu.haut.campus.feature.procedures.R
import cn.edu.haut.campus.feature.procedures.state.ProcedureItemUi
import cn.edu.haut.campus.feature.procedures.state.ProcedureMaterialUi
import cn.edu.haut.campus.feature.procedures.state.ProcedureQuestionUi
import cn.edu.haut.campus.feature.procedures.state.ProcedureStepUi
import cn.edu.haut.campus.feature.procedures.state.ProceduresUiAction
import cn.edu.haut.campus.feature.procedures.state.MapPrecision
import cn.edu.haut.campus.feature.procedures.state.ProcedureMapTargetUi
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
internal fun ProcedureMapTargetUi.mapActionLabel() = stringResource(
    when (precision) {
        MapPrecision.CAMPUS -> R.string.cis_procedures_map_campus
        MapPrecision.BUILDING -> R.string.cis_procedures_map_building
        MapPrecision.UNKNOWN -> R.string.cis_procedures_map_unknown
    }
)

@Composable
private fun ProcedureMapTargetUi.placeDescription() = stringResource(
    when (precision) {
        MapPrecision.CAMPUS -> R.string.cis_procedures_campus_hint
        MapPrecision.BUILDING -> R.string.cis_procedures_building_hint
        MapPrecision.UNKNOWN -> R.string.cis_procedures_unknown_hint
    }, label
)

@Composable
internal fun ProcedureDetail(
    item: ProcedureItemUi,
    busy: Boolean,
    onAction: (ProceduresUiAction) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)) {
        if (item.definitionChanged) {
            ProcedureWarningWell(
                title = stringResource(R.string.cis_procedures_def_changed_title),
                body = stringResource(R.string.cis_procedures_def_changed_body),
                danger = true
            )
        }
        ProcedureFactSection(item)
        ProcedureBranchSection(item, busy, onAction)
        ProcedureMaterialsSection(item, busy, onAction)
        ProcedureStepsSection(item, busy, onAction)
        ProcedureContactsAndPlaceSection(item, onAction)
        ProcedureSourcesSection(item, onAction)
        ProcedureFeedbackAndDangerSection(item, busy, onAction)
    }
}

@Composable
private fun ProcedureFactSection(item: ProcedureItemUi) {
    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
        XPeachSectionHeader(title = stringResource(R.string.cis_procedures_section_facts))
        Text(
            text = item.officeHours?.let {
                stringResource(R.string.cis_procedures_office_hours_format, it)
            } ?: stringResource(R.string.cis_procedures_office_hours_missing),
            style = MaterialTheme.typography.bodySmall,
            color = if (item.officeHours != null) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
        Text(
            text = stringResource(
                R.string.cis_procedures_fact_draft_note_format,
                verificationLabel(item.verificationLevel)
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = stringResource(R.string.cis_procedures_d1_boundary_banner),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (item.freshness == DataPackFreshness.REVIEW_DUE) {
            ProcedureWarningWell(
                title = stringResource(R.string.cis_procedures_review_due_title),
                body = stringResource(R.string.cis_procedures_review_due_body),
                danger = false
            )
        } else {
            Text(
                text = stringResource(R.string.cis_procedures_source_liveness_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ProcedureBranchSection(
    item: ProcedureItemUi,
    busy: Boolean,
    onAction: (ProceduresUiAction) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
        XPeachSectionHeader(title = stringResource(R.string.cis_procedures_section_branches))
        if (item.questions.isEmpty()) {
            Text(
                text = stringResource(R.string.cis_procedures_branches_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            if (!item.tracked) {
                Text(
                    text = stringResource(R.string.cis_procedures_branches_untracked_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            item.questions.forEach { question ->
                QuestionCard(
                    question = question,
                    itemId = item.id,
                    interactive = item.tracked && !item.definitionChanged,
                    busy = busy,
                    onAction = onAction
                )
            }
        }
    }
}

@Composable
private fun QuestionCard(
    question: ProcedureQuestionUi,
    itemId: String,
    interactive: Boolean,
    busy: Boolean,
    onAction: (ProceduresUiAction) -> Unit
) {
    XPeachWell(
        modifier = Modifier.fillMaxWidth(),
        containerColor = XPeachTheme.elevatedWellColor
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            Text(
                text = question.question,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            val answeredLabel = question.options.firstOrNull { it.value == question.answeredValue }?.label
            if (answeredLabel != null) {
                Text(
                    text = stringResource(R.string.cis_procedures_branch_answered_format, answeredLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = XPeachTheme.readablePrimary
                )
                ProceduresAdaptiveActions { actionMod ->
                    CampusOutlinedButton(
                        label = stringResource(R.string.cis_procedures_action_reanswer),
                        enabled = interactive && !busy,
                        onClick = { onAction(ProceduresUiAction.ClearAnswerFrom(itemId, question.id)) },
                        modifier = actionMod
                    )
                }
            }
            if (question.actionable) {
                ProceduresAdaptiveActions { actionMod ->
                    question.options.forEach { option ->
                        CampusTonalButton(
                            label = option.label,
                            enabled = interactive && !busy,
                            onClick = { onAction(ProceduresUiAction.Answer(itemId, question.id, option.value)) },
                            modifier = actionMod.testTag("procedure_branch_option_${option.value}")
                        )
                    }
                }
            } else if (answeredLabel == null) {
                Text(
                    text = stringResource(
                        if (interactive) R.string.cis_procedures_branch_wait_order else R.string.cis_procedures_branch_need_track
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun ProcedureMaterialsSection(
    item: ProcedureItemUi,
    busy: Boolean,
    onAction: (ProceduresUiAction) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
        XPeachSectionHeader(
            title = stringResource(
                R.string.cis_procedures_section_materials_format,
                item.completedRequiredMaterialCount,
                item.requiredMaterialCount
            )
        )
        if (item.materials.isEmpty()) {
            Text(
                text = stringResource(R.string.cis_procedures_materials_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            Text(
                stringResource(R.string.cis_procedures_material_version, item.packVersion, item.verifiedAt),
                style = MaterialTheme.typography.bodySmall
            )
            item.materials.forEach { material ->
                MaterialRow(
                    material = material,
                    itemId = item.id,
                    zone = item.zone,
                    enabled = item.tracked && !item.definitionChanged && !busy && !material.awaitingBranch,
                    onAction = onAction
                )
            }
        }
    }
}

@Composable
private fun MaterialRow(
    material: ProcedureMaterialUi,
    itemId: String,
    zone: ZoneId,
    enabled: Boolean,
    onAction: (ProceduresUiAction) -> Unit
) {
    var editing by remember(itemId, material.index, material.userNote) { mutableStateOf(false) }
    var draft by remember(itemId, material.index, material.userNote) { mutableStateOf(material.userNote.orEmpty()) }
    val requirementLabel = when {
        material.awaitingBranch -> stringResource(R.string.cis_procedures_material_awaiting_branch)
        material.required -> stringResource(R.string.cis_procedures_material_required)
        else -> stringResource(R.string.cis_procedures_material_optional)
    }
    val stateLabel = stringResource(
        if (material.completed) R.string.cis_procedures_material_state_checked else R.string.cis_procedures_material_state_unchecked
    )
    val checkboxA11y = stringResource(
        R.string.cis_procedures_material_checkbox_a11y,
        material.name,
        requirementLabel,
        stateLabel
    )

    XPeachWell(
        modifier = Modifier.fillMaxWidth(),
        containerColor = XPeachTheme.elevatedWellColor,
        contentPadding = PaddingValues(SpacingTokens.Md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            Checkbox(
                checked = material.completed,
                enabled = enabled,
                onCheckedChange = { checked ->
                    onAction(ProceduresUiAction.SetMaterialCompleted(itemId, material.index, checked))
                },
                modifier = Modifier
                    .defaultMinSize(
                        minWidth = TouchTargetTokens.MinInteractive,
                        minHeight = TouchTargetTokens.MinInteractive
                    )
                    .testTag("procedure_material_checkbox_${material.index}")
                    .semantics { contentDescription = checkboxA11y }
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = stringResource(R.string.cis_procedures_material_name_format, material.name, requirementLabel),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                val validDaysText = material.validDays?.let {
                    stringResource(R.string.cis_procedures_material_valid_days_format, it)
                }
                val completedText = material.completedAt?.let {
                    stringResource(R.string.cis_procedures_material_completed_at_format, INSTANT_DISPLAY.withZone(zone).format(it))
                }
                val evidence = listOfNotNull(validDaysText, material.sourceNote, completedText).joinToString(" · ")
                if (evidence.isNotEmpty()) {
                    Text(
                        text = evidence,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                material.userNote?.let { note ->
                    Text(
                        text = stringResource(R.string.cis_procedures_material_user_note_format, note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (editing) {
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it.take(500) },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text(stringResource(R.string.cis_procedures_material_note_label)) }
                    )
                    ProceduresAdaptiveActions { actionMod ->
                        CampusTonalButton(
                            label = stringResource(R.string.cis_procedures_action_save_note),
                            enabled = enabled,
                            onClick = {
                                onAction(ProceduresUiAction.SetMaterialNote(itemId, material.index, draft))
                                editing = false
                            },
                            modifier = actionMod
                        )
                        CampusTextButton(
                            label = stringResource(R.string.cis_procedures_action_cancel),
                            onClick = {
                                draft = material.userNote.orEmpty()
                                editing = false
                            },
                            modifier = actionMod
                        )
                    }
                } else if (enabled) {
                    ProceduresAdaptiveActions { actionMod ->
                        CampusTextButton(
                            label = stringResource(
                                if (material.userNote == null) R.string.cis_procedures_action_add_note
                                else R.string.cis_procedures_action_edit_note
                            ),
                            onClick = {
                                draft = material.userNote.orEmpty()
                                editing = true
                            },
                            modifier = actionMod
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProcedureStepsSection(
    item: ProcedureItemUi,
    busy: Boolean,
    onAction: (ProceduresUiAction) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
        XPeachSectionHeader(
            title = stringResource(R.string.cis_procedures_section_steps_format, item.completedCount, item.resolvedStepCount)
        )
        if (!item.pathComplete) {
            Text(
                text = stringResource(R.string.cis_procedures_steps_branch_incomplete),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (item.steps.size > 1) {
            Text(
                stringResource(R.string.cis_procedures_path_order, item.steps.joinToString(" → ") { it.title }),
                style = MaterialTheme.typography.bodySmall
            )
        }
        item.steps.forEachIndexed { index, step ->
            StepRow(
                stepNumber = index + 1,
                step = step,
                item = item,
                busy = busy,
                onAction = onAction
            )
        }
        Text(
            text = stringResource(R.string.cis_procedures_steps_reminder_disclaimer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StepRow(
    stepNumber: Int,
    step: ProcedureStepUi,
    item: ProcedureItemUi,
    busy: Boolean,
    onAction: (ProceduresUiAction) -> Unit
) {
    val visual = when (step.status) {
        GuideStepStatus.COMPLETED -> StepVisualTokens(
            wellBg = XPeachTheme.successContainer,
            borderColor = XPeachTheme.onSuccessContainer.copy(alpha = AlphaTokens.ContainerSoft),
            badgeContainer = MaterialTheme.colorScheme.surface,
            badgeContent = XPeachTheme.onSuccessContainer,
            textColor = XPeachTheme.onSuccessContainer,
            metaColor = XPeachTheme.onSuccessContainer,
            statusLabel = stringResource(R.string.cis_procedures_step_status_completed)
        )
        GuideStepStatus.CURRENT -> StepVisualTokens(
            wellBg = XPeachTheme.primaryAccentCardColor,
            borderColor = XPeachTheme.readablePrimary.copy(alpha = AlphaTokens.ContainerSoft),
            badgeContainer = MaterialTheme.colorScheme.surface,
            badgeContent = XPeachTheme.readablePrimary,
            textColor = MaterialTheme.colorScheme.onPrimaryContainer,
            metaColor = MaterialTheme.colorScheme.onPrimaryContainer,
            statusLabel = stringResource(R.string.cis_procedures_step_status_current)
        )
        GuideStepStatus.UPCOMING -> StepVisualTokens(
            wellBg = XPeachTheme.elevatedWellColor,
            borderColor = Color.Transparent,
            badgeContainer = MaterialTheme.colorScheme.surface,
            badgeContent = MaterialTheme.colorScheme.onSurfaceVariant,
            textColor = MaterialTheme.colorScheme.onSurface,
            metaColor = MaterialTheme.colorScheme.onSurfaceVariant,
            statusLabel = stringResource(R.string.cis_procedures_step_status_upcoming)
        )
    }

    XPeachWell(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("procedure_step_${step.id}"),
        containerColor = visual.wellBg,
        borderColor = visual.borderColor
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    Box(
                        modifier = Modifier
                            .size(SizeTokens.Size28)
                            .clip(CircleShape)
                            .background(visual.badgeContainer)
                            .clearAndSetSemantics {},
                        contentAlignment = Alignment.Center
                    ) {
                        if (step.status == GuideStepStatus.COMPLETED) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = visual.badgeContent,
                                modifier = Modifier.size(SizeTokens.IconSm)
                            )
                        } else {
                            Text(
                                text = stepNumber.toString(),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = visual.badgeContent
                            )
                        }
                    }
                    Text(
                        text = step.title,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = visual.textColor
                    )
                }
                XPeachStatusBadge(
                    text = visual.statusLabel,
                    containerColor = visual.badgeContainer,
                    contentColor = visual.badgeContent
                )
            }

            Text(
                text = step.instruction,
                style = MaterialTheme.typography.bodySmall,
                color = visual.textColor
            )

            val estText = step.estimatedMinutes?.let {
                stringResource(R.string.cis_procedures_step_estimated_minutes_format, it)
            }
            val placeText = step.mapTarget?.let {
                it.placeDescription()
            }
            val reminderText = step.scheduledStartAt?.let { instant ->
                val formatted = INSTANT_DISPLAY.withZone(item.zone).format(instant)
                val minutes = step.scheduledDurationMinutes
                if (minutes != null) {
                    stringResource(R.string.cis_procedures_step_reminder_duration_format, formatted, minutes)
                } else {
                    stringResource(R.string.cis_procedures_step_reminder_format, formatted)
                }
            }
            val meta = listOfNotNull(estText, placeText, reminderText).joinToString(" · ")
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = visual.metaColor
                )
            }

            val hasActions = step.mapTarget != null || (item.tracked && !item.definitionChanged)
            if (hasActions) {
                ProceduresAdaptiveActions { actionMod ->
                    if (step.current && item.tracked && !item.definitionChanged) {
                        CampusPrimaryButton(
                            label = stringResource(R.string.cis_procedures_action_complete_step),
                            enabled = !busy,
                            leadingIcon = Icons.Rounded.Check,
                            onClick = { onAction(ProceduresUiAction.CompleteCurrentStep(item.id, step.id)) },
                            modifier = actionMod.testTag("procedure_complete_step_${step.id}")
                        )
                    }
                    if (item.tracked && !item.definitionChanged) {
                        val scheduleLabel = stringResource(
                            if (step.scheduledStartAt == null) R.string.cis_procedures_action_schedule
                            else R.string.cis_procedures_action_reschedule
                        )
                        if (step.status == GuideStepStatus.CURRENT) {
                            CampusOutlinedButton(
                                label = scheduleLabel,
                                enabled = !busy,
                                leadingIcon = Icons.Rounded.NotificationsActive,
                                onClick = { onAction(ProceduresUiAction.OpenSchedule(item.id, step.id)) },
                                modifier = actionMod.testTag("procedure_schedule_step_${step.id}")
                            )
                        } else {
                            CampusTonalButton(
                                label = scheduleLabel,
                                enabled = !busy,
                                leadingIcon = Icons.Rounded.NotificationsActive,
                                onClick = { onAction(ProceduresUiAction.OpenSchedule(item.id, step.id)) },
                                modifier = actionMod.testTag("procedure_schedule_step_${step.id}")
                            )
                        }
                        if (step.scheduledStartAt != null) {
                            CampusTextButton(
                                label = stringResource(R.string.cis_procedures_action_unschedule),
                                enabled = !busy,
                                leadingIcon = Icons.Rounded.NotificationsOff,
                                onClick = { onAction(ProceduresUiAction.UnscheduleStep(item.id, step.id)) },
                                modifier = actionMod
                            )
                        }
                    }
                    step.mapTarget?.let { target ->
                        CampusOutlinedButton(
                            label = target.mapActionLabel(),
                            enabled = target.destinationRef != null,
                            leadingIcon = Icons.Rounded.Map,
                            onClick = { onAction(ProceduresUiAction.OpenMap(target.placeRef)) },
                            modifier = actionMod
                        )
                    }
                }
            }
        }
    }
}

private data class StepVisualTokens(
    val wellBg: Color,
    val borderColor: Color,
    val badgeContainer: Color,
    val badgeContent: Color,
    val textColor: Color,
    val metaColor: Color,
    val statusLabel: String
)

@Composable
private fun ProcedureContactsAndPlaceSection(
    item: ProcedureItemUi,
    onAction: (ProceduresUiAction) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
        XPeachSectionHeader(title = stringResource(R.string.cis_procedures_section_contacts))
        item.itemMapTarget?.let { target ->
            XPeachWell(
                modifier = Modifier.fillMaxWidth(),
                containerColor = XPeachTheme.elevatedWellColor
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                    Text(
                        text = target.placeDescription(),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    ProceduresAdaptiveActions { actionMod ->
                        CampusOutlinedButton(
                            label = target.mapActionLabel(),
                            enabled = target.destinationRef != null,
                            leadingIcon = Icons.Rounded.Map,
                            onClick = { onAction(ProceduresUiAction.OpenMap(target.placeRef)) },
                            modifier = actionMod
                        )
                    }
                }
            }
        } ?: Text(
            text = stringResource(R.string.cis_procedures_place_missing),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (item.contacts.isEmpty()) {
            Text(
                text = stringResource(R.string.cis_procedures_contacts_missing),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            item.contacts.forEach { contact ->
                val labelPrefix = contact.label?.let { "$it：" } ?: ""
                Text(
                    text = "${contactKindLabel(contact.kind)} · $labelPrefix${contact.value}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProcedureSourcesSection(
    item: ProcedureItemUi,
    onAction: (ProceduresUiAction) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
        XPeachSectionHeader(title = stringResource(R.string.cis_procedures_section_sources))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            ProvenanceBadge(
                verificationLevel = item.verificationLevel,
                staleness = Staleness.FRESH,
                compact = true,
                detailHint = stringResource(R.string.cis_procedures_verified_date_short, item.verifiedAt)
            )
            if (item.freshness == DataPackFreshness.REVIEW_DUE) {
                ProvenanceBadge(
                    kind = ProvenanceBadgeKind.STALE,
                    compact = true,
                    detailHint = stringResource(R.string.cis_procedures_review_by_short, item.reviewBy)
                )
            }
        }
        Text(
            text = stringResource(
                R.string.cis_procedures_sources_meta_format,
                verificationLabel(item.verificationLevel),
                item.verifiedAt,
                item.reviewBy,
                freshnessLabel(item.freshness),
                item.packVersion,
                item.artifactSha256Short
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = stringResource(R.string.cis_procedures_sources_d1_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        item.sources.forEachIndexed { index, source ->
            val sourceA11y = stringResource(R.string.cis_procedures_source_link_a11y, source.title)
            XPeachWell(
                modifier = Modifier.fillMaxWidth(),
                containerColor = XPeachTheme.elevatedWellColor
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                    Text(
                        text = stringResource(R.string.cis_procedures_source_retrieved_format, source.title, source.retrievedAt),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = source.url,
                        style = MaterialTheme.typography.labelSmall,
                        color = XPeachTheme.readablePrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    ProceduresAdaptiveActions { actionMod ->
                        CampusTextButton(
                            label = stringResource(R.string.cis_procedures_copy_url),
                            onClick = { onAction(ProceduresUiAction.CopySource(item.id, source.url)) },
                            modifier = actionMod.testTag("procedure_copy_source_$index")
                        )
                        CampusOutlinedButton(
                            label = stringResource(R.string.cis_procedures_action_open_official_source),
                            leadingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
                            contentDescription = sourceA11y,
                            onClick = { onAction(ProceduresUiAction.OpenSource(item.id, source.url)) },
                            modifier = actionMod.testTag("procedure_source_link_$index")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ProcedureFeedbackAndDangerSection(
    item: ProcedureItemUi,
    busy: Boolean,
    onAction: (ProceduresUiAction) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
        XPeachSectionHeader(title = stringResource(R.string.cis_procedures_section_feedback))
        ProceduresAdaptiveActions { actionMod ->
            CampusOutlinedButton(
                label = stringResource(R.string.cis_procedures_action_feedback),
                onClick = { onAction(ProceduresUiAction.OpenFeedback(item.id)) },
                modifier = actionMod.testTag("procedure_feedback_button_${item.id}")
            )
            if (item.tracked) {
                CampusTextButton(
                    label = stringResource(R.string.cis_procedures_action_restart),
                    enabled = !busy,
                    onClick = { onAction(ProceduresUiAction.RequestRestart(item.id)) },
                    modifier = actionMod.testTag("procedure_restart_button_${item.id}")
                )
            }
        }
        Text(
            text = stringResource(R.string.cis_procedures_feedback_disclaimer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun verificationLabel(level: VerificationLevel): String = stringResource(
    when (level) {
        VerificationLevel.UNVERIFIED -> R.string.cis_procedures_verification_unverified
        VerificationLevel.SOURCE_CONFIRMED -> R.string.cis_procedures_verification_source_confirmed
        VerificationLevel.MOCK_TESTED -> R.string.cis_procedures_verification_mock_tested
        VerificationLevel.DEVICE_TESTED -> R.string.cis_procedures_verification_device_tested
        VerificationLevel.SCHOOL_VERIFIED -> R.string.cis_procedures_verification_school_verified
        VerificationLevel.DISTRIBUTION_READY -> R.string.cis_procedures_verification_distribution_ready
    }
)

@Composable
internal fun freshnessLabel(freshness: DataPackFreshness): String = stringResource(
    when (freshness) {
        DataPackFreshness.CURRENT -> R.string.cis_procedures_freshness_current
        DataPackFreshness.REVIEW_DUE -> R.string.cis_procedures_freshness_review_due
    }
)

@Composable
private fun contactKindLabel(kind: DataPackContactKind): String = stringResource(
    when (kind) {
        DataPackContactKind.OFFICE -> R.string.cis_procedures_contact_office
        DataPackContactKind.PHONE -> R.string.cis_procedures_contact_phone
        DataPackContactKind.EMAIL -> R.string.cis_procedures_contact_email
        DataPackContactKind.WEBSITE -> R.string.cis_procedures_contact_website
    }
)

private val INSTANT_DISPLAY: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
