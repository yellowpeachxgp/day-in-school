package cn.edu.haut.campus.feature.opportunities.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.components.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.components.XPeachSectionHeader
import cn.edu.haut.campus.core.designsystem.components.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.guide.EligibilityState
import cn.edu.haut.campus.core.guide.OpportunityApplicationStatus
import cn.edu.haut.campus.core.guide.RequirementFactSource
import cn.edu.haut.campus.core.guide.RequirementSatisfaction
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import cn.edu.haut.campus.core.model.Staleness
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.packages.datapack.DataPackFreshness
import cn.edu.haut.campus.core.packages.datapack.OpportunityCategory
import cn.edu.haut.campus.feature.opportunities.R
import cn.edu.haut.campus.feature.opportunities.state.EditorMode
import cn.edu.haut.campus.feature.opportunities.state.LinkOperation
import cn.edu.haut.campus.feature.opportunities.state.ManualOverrideDraft
import cn.edu.haut.campus.feature.opportunities.state.OpportunitiesUiAction
import cn.edu.haut.campus.feature.opportunities.state.OpportunityEditor
import cn.edu.haut.campus.feature.opportunities.state.OpportunityItemUi
import cn.edu.haut.campus.feature.opportunities.state.OpportunityLinkFeedback
import cn.edu.haut.campus.feature.opportunities.state.OpportunityMaterialUi
import cn.edu.haut.campus.feature.opportunities.state.OpportunityRequirementUi
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OpportunityDetail(
    item: OpportunityItemUi,
    busy: Boolean,
    onAction: (OpportunitiesUiAction) -> Unit
) {
    val matchBadgeKind = item.eligibilityProvenanceKind()
    val matchBasisHint = stringResource(
        if (matchBadgeKind == ProvenanceBadgeKind.DERIVED) {
            R.string.cis_opportunities_eligibility_basis_derived
        } else {
            R.string.cis_opportunities_eligibility_basis_estimated
        }
    )

    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)) {
        // 1. 资格匹配与本地核对依据
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            XPeachSectionHeader(title = stringResource(R.string.cis_opportunities_section_eligibility))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                ProvenanceBadge(
                    kind = matchBadgeKind,
                    compact = true,
                    detailHint = matchBasisHint
                )
                if (item.manuallyOverridden) {
                    ProvenanceBadge(
                        kind = ProvenanceBadgeKind.USER_REPORTED,
                        compact = true,
                        detailHint = item.manualOverrideReason
                    )
                }
            }
            Text(
                text = eligibilityExplanation(item),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            item.requirements.forEach { requirement ->
                RequirementRow(
                    requirement = requirement,
                    tracked = item.tracked,
                    busy = busy,
                    onEvidence = {
                        val editor = OpportunityEditor(item, EditorMode.EVIDENCE,
                            requirement = requirement, note = requirement.factNote.orEmpty())
                        onAction(OpportunitiesUiAction.Edit(editor))
                    },
                    onUserFact = { satisfaction ->
                        onAction(OpportunitiesUiAction.RecordUserFact(item.id, requirement.id, satisfaction))
                    }
                )
            }
            OpportunitiesAdaptiveActions { actionMod ->
                CampusOutlinedButton(
                    label = stringResource(R.string.cis_opportunities_action_open_override),
                    enabled = item.tracked && !busy,
                    onClick = { onAction(OpportunitiesUiAction.OpenOverride(item.id)) },
                    modifier = actionMod.testTag("opportunity_open_override_${item.id}")
                )
                if (item.manuallyOverridden) {
                    CampusTextButton(
                        label = stringResource(R.string.cis_opportunities_action_clear_override),
                        enabled = !busy,
                        onClick = { onAction(OpportunitiesUiAction.ClearOverride(item.id)) },
                        modifier = actionMod.testTag("opportunity_clear_override_${item.id}")
                    )
                }
            }
            item.manualOverrideReason?.let { reason ->
                XPeachWell(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = XPeachTheme.elevatedWellColor
                ) {
                    Text(
                        text = stringResource(R.string.cis_opportunities_override_reason_format, reason),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        if (item.archivedRecords.isNotEmpty()) {
            var expanded by remember(item.id, item.archivedRecords) { mutableStateOf(false) }
            CampusTextButton(
                label = stringResource(
                    if (expanded) R.string.cis_opportunities_hide_history else R.string.cis_opportunities_show_history
                ),
                enabled = true,
                onClick = { expanded = !expanded },
                modifier = Modifier.testTag("opportunity_history_${item.id}")
            )
            if (expanded) {
                item.archivedRecords.forEach { record ->
                    XPeachWell(modifier = Modifier.fillMaxWidth(), containerColor = XPeachTheme.elevatedWellColor) {
                        Text(text = record, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }

        // 2. 申报材料库
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            XPeachSectionHeader(title = stringResource(R.string.cis_opportunities_section_materials))
            if (item.materials.isEmpty()) {
                Text(
                    text = stringResource(R.string.cis_opportunities_materials_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(stringResource(R.string.cis_opportunities_material_source, item.packVersion),
                    style = MaterialTheme.typography.bodySmall)
                item.materials.forEach { material ->
                    OpportunityMaterialRow(
                        material = material,
                        itemId = item.id,
                        enabled = item.tracked && !busy && (material.version == null || !material.expired),
                        onAction = onAction
                    )
                    if (item.tracked) MaterialVersionActions(item, material, busy, onAction)
                }
            }
        }

        // 3. 申请进度
        if (item.tracked) {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                XPeachSectionHeader(title = stringResource(R.string.cis_opportunities_section_application_status))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    OpportunityApplicationStatus.entries.forEach { status ->
                        XPeachFilterPill(
                            label = applicationStatusLabel(status),
                            selected = item.applicationStatus == status,
                            onClick = {
                                if (!busy) onAction(OpportunitiesUiAction.SetApplicationStatus(item.id, status))
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                    }
                }
                OpportunityPlan(item, busy, onAction)
            }
        }

        // 4. 来源与版本
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
            XPeachSectionHeader(title = stringResource(R.string.cis_opportunities_section_sources))
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                ProvenanceBadge(
                    verificationLevel = item.verificationLevel,
                    staleness = Staleness.FRESH,
                    compact = true
                )
                if (item.freshness == DataPackFreshness.REVIEW_DUE) {
                    ProvenanceBadge(kind = ProvenanceBadgeKind.STALE, compact = true)
                }
            }
            Text(
                text = stringResource(
                    R.string.cis_opportunities_sources_meta_format,
                    verificationLabel(item.verificationLevel),
                    freshnessLabel(item.freshness),
                    item.packVersion,
                    item.artifactSha256Short
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (item.verifiedAt != null && item.reviewBy != null) {
                Text(
                    text = stringResource(R.string.cis_opportunities_web_dates, item.verifiedAt, item.reviewBy),
                    style = MaterialTheme.typography.bodySmall
                )
            }
            Text(stringResource(R.string.cis_opportunities_local_record), style = MaterialTheme.typography.bodySmall)
            item.applicationUrl?.let { url ->
                OpportunityLink(item.id, url, "apply", true, onAction)
            } ?: Text(stringResource(R.string.cis_opportunities_no_apply), style = MaterialTheme.typography.bodySmall)
            item.sources.forEachIndexed { index, source ->
                Text(
                    text = stringResource(R.string.cis_opportunities_source_retrieved_format, source.title, source.retrievedAt),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OpportunityLink(item.id, source.url, "source_$index", false, onAction)
            }
            Text(
                text = stringResource(R.string.cis_opportunities_sources_d1_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun OpportunityLink(
    itemId: String,
    url: String,
    tag: String,
    application: Boolean,
    onAction: (OpportunitiesUiAction) -> Unit
) {
    Text(
        text = if (application) stringResource(R.string.cis_opportunities_application_url_format, url) else url,
        style = MaterialTheme.typography.bodySmall,
        color = XPeachTheme.readablePrimary
    )
    OpportunitiesAdaptiveActions { modifier ->
        CampusOutlinedButton(
            label = stringResource(
                if (application) R.string.cis_opportunities_open_apply else R.string.cis_opportunities_open_source
            ),
            onClick = { onAction(OpportunitiesUiAction.Link(itemId, url, LinkOperation.OPEN)) },
            modifier = modifier.testTag("opportunity_open_$tag")
        )
        CampusTextButton(
            label = stringResource(R.string.cis_opportunities_copy_url),
            onClick = { onAction(OpportunitiesUiAction.Link(itemId, url, LinkOperation.COPY)) },
            modifier = modifier.testTag("opportunity_copy_$tag")
        )
        CampusTextButton(
            label = stringResource(R.string.cis_opportunities_link_report),
            onClick = { onAction(OpportunitiesUiAction.Link(itemId, url, LinkOperation.REPORT)) },
            modifier = modifier.testTag("opportunity_report_$tag")
        )
    }
}

@Composable
internal fun LinkFeedbackDialog(feedback: OpportunityLinkFeedback, onAction: (OpportunitiesUiAction) -> Unit) {
    XPeachAlertDialog(
        onDismissRequest = { onAction(OpportunitiesUiAction.CloseLinkFeedback) },
        title = {
            Text(stringResource(
                if (feedback.openFailed) R.string.cis_opportunities_link_failure else R.string.cis_opportunities_link_report
            ))
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Text(stringResource(R.string.cis_opportunities_report_hint))
                Text(feedback.draft)
                feedback.message?.let { Text(it) }
                CampusOutlinedButton(
                    label = stringResource(R.string.cis_opportunities_copy_url),
                    onClick = { onAction(OpportunitiesUiAction.Link(feedback.itemId, feedback.url, LinkOperation.COPY)) }
                )
                CampusTextButton(
                    label = stringResource(R.string.cis_opportunities_contribute),
                    onClick = { onAction(OpportunitiesUiAction.OpenContributionGuide) }
                )
            }
        },
        confirmButton = {
            CampusPrimaryButton(
                label = stringResource(R.string.cis_opportunities_copy_report),
                onClick = { onAction(OpportunitiesUiAction.CopyLinkFeedback) }
            )
        },
        dismissButton = {
            CampusTextButton(
                label = stringResource(R.string.cis_opportunities_action_cancel),
                onClick = { onAction(OpportunitiesUiAction.CloseLinkFeedback) }
            )
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RequirementRow(
    requirement: OpportunityRequirementUi,
    tracked: Boolean,
    busy: Boolean,
    onEvidence: () -> Unit,
    onUserFact: (RequirementSatisfaction?) -> Unit
) {
    val factBadgeKind = when (requirement.factSource) {
        RequirementFactSource.COMPUTED -> ProvenanceBadgeKind.DERIVED
        RequirementFactSource.USER_ATTESTATION -> ProvenanceBadgeKind.USER_REPORTED
        null -> ProvenanceBadgeKind.ESTIMATED
    }
    val (satContainer, satContent) = when (requirement.automaticSatisfaction) {
        RequirementSatisfaction.SATISFIED -> XPeachTheme.successContainer to XPeachTheme.onSuccessContainer
        RequirementSatisfaction.NOT_SATISFIED -> XPeachTheme.dangerContainer to XPeachTheme.onDangerContainer
        RequirementSatisfaction.UNKNOWN -> MaterialTheme.colorScheme.surface to MaterialTheme.colorScheme.onSurfaceVariant
    }

    XPeachWell(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("opportunity_requirement_${requirement.id}"),
        containerColor = XPeachTheme.elevatedWellColor
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            Text(
                text = requirement.text,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                ProvenanceBadge(
                    kind = factBadgeKind,
                    compact = true,
                    detailHint = requirement.factNote,
                    modifier = Modifier.testTag("opportunity_req_provenance_${requirement.id}")
                )
                XPeachStatusBadge(
                    text = stringResource(
                        if (requirement.computable) R.string.cis_opportunities_req_computable
                        else R.string.cis_opportunities_req_manual
                    ),
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
                XPeachStatusBadge(
                    text = satisfactionLabel(requirement.automaticSatisfaction),
                    containerColor = satContainer,
                    contentColor = satContent
                )
            }
            val evidenceText = when (requirement.factSource) {
                RequirementFactSource.COMPUTED -> stringResource(
                    R.string.cis_opportunities_req_evidence_computed_format,
                    requirement.factNote ?: stringResource(R.string.cis_opportunities_req_evidence_computed_default)
                )
                RequirementFactSource.USER_ATTESTATION -> stringResource(
                    R.string.cis_opportunities_req_evidence_user_format,
                    requirement.factNote.orEmpty()
                )
                null -> stringResource(R.string.cis_opportunities_req_evidence_missing)
            }
            Text(
                text = evidenceText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!requirement.computable) {
                if (tracked) {
                    OpportunitiesAdaptiveActions { actionMod ->
                        CampusTonalButton(
                            label = stringResource(R.string.cis_opportunities_action_attest_satisfied),
                            enabled = !busy,
                            onClick = { onUserFact(RequirementSatisfaction.SATISFIED) },
                            modifier = actionMod
                        )
                        CampusOutlinedButton(
                            label = stringResource(R.string.cis_opportunities_action_attest_not_satisfied),
                            enabled = !busy,
                            onClick = { onUserFact(RequirementSatisfaction.NOT_SATISFIED) },
                            modifier = actionMod
                        )
                        CampusTextButton(
                            label = stringResource(R.string.cis_opportunities_evidence),
                            onClick = onEvidence,
                            enabled = !busy
                        )
                        if (requirement.factSource == RequirementFactSource.USER_ATTESTATION) {
                            CampusTextButton(
                                label = stringResource(R.string.cis_opportunities_action_attest_clear),
                                enabled = !busy,
                                onClick = { onUserFact(null) },
                                modifier = actionMod
                            )
                        }
                    }
                } else {
                    Text(
                        text = stringResource(R.string.cis_opportunities_req_track_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun OpportunityMaterialRow(
    material: OpportunityMaterialUi,
    itemId: String,
    enabled: Boolean,
    onAction: (OpportunitiesUiAction) -> Unit
) {
    val reqLabel = stringResource(
        if (material.required) R.string.cis_opportunities_material_required
        else R.string.cis_opportunities_material_optional
    )
    val stateLabel = stringResource(
        if (material.effectivelyCompleted) R.string.cis_opportunities_material_state_checked
        else R.string.cis_opportunities_material_state_unchecked
    )
    val checkboxA11y = stringResource(
        R.string.cis_opportunities_material_checkbox_a11y,
        material.name,
        reqLabel,
        stateLabel
    )

    XPeachWell(
        modifier = Modifier.fillMaxWidth(),
        containerColor = if (material.expired) XPeachTheme.dangerContainer else XPeachTheme.elevatedWellColor,
        borderColor = if (material.expired) {
            XPeachTheme.onDangerContainer.copy(alpha = AlphaTokens.ContainerSoft)
        } else {
            Color.Transparent
        },
        contentPadding = PaddingValues(SpacingTokens.Md)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            Checkbox(
                checked = material.effectivelyCompleted,
                enabled = enabled,
                onCheckedChange = { checked ->
                    onAction(OpportunitiesUiAction.SetMaterialCompleted(itemId, material.index, checked))
                },
                modifier = Modifier
                    .defaultMinSize(
                        minWidth = TouchTargetTokens.MinInteractive,
                        minHeight = TouchTargetTokens.MinInteractive
                    )
                    .testTag("opportunity_material_checkbox_${material.index}")
                    .semantics { contentDescription = checkboxA11y }
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = stringResource(R.string.cis_opportunities_material_name_format, material.name, reqLabel),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = if (material.expired) XPeachTheme.onDangerContainer else MaterialTheme.colorScheme.onSurface
                )
                val validityParts = listOfNotNull(
                    material.validDays?.let { stringResource(R.string.cis_opportunities_material_valid_days_format, it) },
                    material.expiresAt?.let {
                        stringResource(
                            R.string.cis_opportunities_material_expires_at_format,
                            MATERIAL_EXPIRES_DATE_DISPLAY.withZone(HAUT_ZONE_ID).format(it)
                        )
                    },
                    if (material.expired) stringResource(R.string.cis_opportunities_material_expired) else null,
                    material.note
                )
                if (validityParts.isNotEmpty()) {
                    Text(
                        text = validityParts.joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (material.expired) {
                            XPeachTheme.onDangerContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ManualOverrideDialog(
    draft: ManualOverrideDraft,
    onAction: (OpportunitiesUiAction) -> Unit
) {
    XPeachAlertDialog(
        onDismissRequest = { onAction(OpportunitiesUiAction.CloseOverride) },
        title = { Text(stringResource(R.string.cis_opportunities_dialog_override_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
            ) {
                Text(
                    text = stringResource(R.string.cis_opportunities_dialog_override_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    EligibilityState.entries.forEach { state ->
                        XPeachFilterPill(
                            label = eligibilityLabel(state),
                            selected = draft.state == state,
                            onClick = { onAction(OpportunitiesUiAction.OverrideStateChanged(state)) },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                    }
                }
                OutlinedTextField(
                    value = draft.reason,
                    onValueChange = { onAction(OpportunitiesUiAction.OverrideReasonChanged(it)) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.cis_opportunities_dialog_override_reason_label)) },
                    placeholder = { Text(stringResource(R.string.cis_opportunities_dialog_override_reason_placeholder)) }
                )
            }
        },
        confirmButton = {
            CampusPrimaryButton(
                label = stringResource(R.string.cis_opportunities_action_submit_override),
                onClick = { onAction(OpportunitiesUiAction.SubmitOverride) }
            )
        },
        dismissButton = {
            CampusTextButton(
                label = stringResource(R.string.cis_opportunities_action_cancel),
                onClick = { onAction(OpportunitiesUiAction.CloseOverride) }
            )
        }
    )
}

@Composable
private fun eligibilityExplanation(item: OpportunityItemUi): String {
    val missing = if (item.missingRequirementIds.isEmpty()) {
        stringResource(R.string.cis_opportunities_missing_none)
    } else {
        stringResource(R.string.cis_opportunities_missing_count_format, item.missingRequirementIds.size)
    }
    return stringResource(
        R.string.cis_opportunities_eligibility_summary_format,
        eligibilityLabel(item.baseEligibility),
        eligibilityLabel(item.effectiveEligibility),
        missing
    )
}

@Composable
internal fun categoryLabel(category: OpportunityCategory): String = stringResource(
    when (category) {
        OpportunityCategory.CERTIFICATION -> R.string.cis_opportunities_category_certification
        OpportunityCategory.COMPETITION -> R.string.cis_opportunities_category_competition
        OpportunityCategory.GRANT -> R.string.cis_opportunities_category_grant
        OpportunityCategory.SCHOLARSHIP -> R.string.cis_opportunities_category_scholarship
        OpportunityCategory.PROGRAM -> R.string.cis_opportunities_category_program
    }
)

@Composable
internal fun eligibilityLabel(state: EligibilityState): String = stringResource(
    when (state) {
        EligibilityState.ELIGIBLE -> R.string.cis_opportunities_eligibility_eligible
        EligibilityState.NEEDS_VERIFICATION -> R.string.cis_opportunities_eligibility_needs_verification
        EligibilityState.NOT_ELIGIBLE -> R.string.cis_opportunities_eligibility_not_eligible
    }
)

@Composable
internal fun satisfactionLabel(state: RequirementSatisfaction): String = stringResource(
    when (state) {
        RequirementSatisfaction.SATISFIED -> R.string.cis_opportunities_satisfaction_satisfied
        RequirementSatisfaction.UNKNOWN -> R.string.cis_opportunities_satisfaction_unknown
        RequirementSatisfaction.NOT_SATISFIED -> R.string.cis_opportunities_satisfaction_not_satisfied
    }
)

@Composable
internal fun applicationStatusLabel(status: OpportunityApplicationStatus?): String = stringResource(
    when (status) {
        null, OpportunityApplicationStatus.TRACKING -> R.string.cis_opportunities_app_status_tracking
        OpportunityApplicationStatus.SUBMITTED -> R.string.cis_opportunities_app_status_submitted
        OpportunityApplicationStatus.ACCEPTED -> R.string.cis_opportunities_app_status_accepted
        OpportunityApplicationStatus.REJECTED -> R.string.cis_opportunities_app_status_rejected
        OpportunityApplicationStatus.WITHDRAWN -> R.string.cis_opportunities_app_status_withdrawn
        OpportunityApplicationStatus.ARCHIVED -> R.string.cis_opportunities_app_status_archived
    }
)

@Composable
internal fun verificationLabel(level: VerificationLevel): String = stringResource(
    when (level) {
        VerificationLevel.UNVERIFIED -> R.string.cis_opportunities_verification_unverified
        VerificationLevel.SOURCE_CONFIRMED -> R.string.cis_opportunities_verification_source_confirmed
        VerificationLevel.MOCK_TESTED -> R.string.cis_opportunities_verification_mock_tested
        VerificationLevel.DEVICE_TESTED -> R.string.cis_opportunities_verification_device_tested
        VerificationLevel.SCHOOL_VERIFIED -> R.string.cis_opportunities_verification_school_verified
        VerificationLevel.DISTRIBUTION_READY -> R.string.cis_opportunities_verification_distribution_ready
    }
)

@Composable
internal fun freshnessLabel(freshness: DataPackFreshness): String = stringResource(
    when (freshness) {
        DataPackFreshness.CURRENT -> R.string.cis_opportunities_freshness_current
        DataPackFreshness.REVIEW_DUE -> R.string.cis_opportunities_freshness_review_due
    }
)

private val MATERIAL_EXPIRES_DATE_DISPLAY: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
