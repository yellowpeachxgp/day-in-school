package cn.edu.haut.campus.feature.inbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.CheckCircleOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Highlight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SemanticColorPair
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.inbox.ApplyPreviewField
import cn.edu.haut.campus.core.inbox.Confidence
import cn.edu.haut.campus.feature.inbox.R
import cn.edu.haut.campus.feature.inbox.state.InboxDetailUiModel
import cn.edu.haut.campus.feature.inbox.state.InboxProposalUiModel
import cn.edu.haut.campus.feature.inbox.state.InboxUiAction
import java.time.LocalDate

@Immutable
internal data class InboxFieldEditorTarget(
    val proposalId: String,
    val field: ApplyPreviewField,
    val initialEditValue: String,
    val relatedSegments: List<InboxHighlightSegment> = emptyList(),
    val fallbackSourceExcerpt: String
)

internal enum class InboxEvidenceRole {
    TARGET_VALUE,
    ORIGINAL_VALUE,
    GENERAL
}

internal fun resolveSegmentEvidenceRole(
    field: ApplyPreviewField,
    segment: InboxHighlightSegment
): InboxEvidenceRole {
    val before = field.before?.trim().orEmpty()
    val after = field.after?.trim().orEmpty()
    if (before.isEmpty() || after.isEmpty() || before == after) {
        return InboxEvidenceRole.GENERAL
    }
    val snippet = segment.snippet.trim()
    if (snippet.isEmpty()) return InboxEvidenceRole.GENERAL
    val matchesAfter = after.contains(snippet) || snippet.contains(after)
    val matchesBefore = before.contains(snippet) || snippet.contains(before)
    return when {
        matchesAfter && !matchesBefore -> InboxEvidenceRole.TARGET_VALUE
        matchesBefore && !matchesAfter -> InboxEvidenceRole.ORIGINAL_VALUE
        else -> InboxEvidenceRole.GENERAL
    }
}

internal fun resolveLinkedSegmentsForField(
    field: ApplyPreviewField,
    proposalId: String,
    proposalSegments: List<InboxHighlightSegment>
): List<InboxHighlightSegment> {
    val matched = proposalSegments.filter { it.matchesProposalField(proposalId, field.key) }
    if (matched.size <= 1) return matched
    val hasExplicitBeforeAfter = !field.before.isNullOrBlank() &&
        !field.after.isNullOrBlank() &&
        field.before != field.after
    if (!hasExplicitBeforeAfter) return matched
    return matched.sortedWith(
        compareBy<InboxHighlightSegment> { segment ->
            when (resolveSegmentEvidenceRole(field, segment)) {
                InboxEvidenceRole.TARGET_VALUE -> 0
                InboxEvidenceRole.GENERAL -> 1
                InboxEvidenceRole.ORIGINAL_VALUE -> 2
            }
        }.thenBy { it.number }
    )
}

internal fun isMissingReferenceDateBlocking(detail: InboxDetailUiModel): Boolean =
    "MISSING_REFERENCE_DATE" in detail.parseIssueKinds && detail.referenceDateIso.isNullOrBlank()

internal fun isValidIsoDateInput(raw: String): Boolean {
    val trimmed = raw.trim()
    if (trimmed.length != 10) return false
    return runCatching { LocalDate.parse(trimmed) }.isSuccess
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InboxReferenceDateCard(
    detail: InboxDetailUiModel,
    onAction: (InboxUiAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = XPeachTheme.isDark
    val fontScale = LocalDensity.current.fontScale
    val stackControls = fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val needsReferenceDate = isMissingReferenceDateBlocking(detail)
    val rawInput = detail.referenceDateEdit.trim()
    val isDateValid = isValidIsoDateInput(rawInput)
    val showFormatError = rawInput.isNotEmpty() && !isDateValid
    val canReparse = isDateValid && detail.aiProgress == null && !detail.retryingOriginal && !detail.reparseInFlight && detail.proposals.none { it.applying }
    val warnColors = if (isDark) ColorTokens.State.NeedsPermissionDark else ColorTokens.State.NeedsPermissionLight
    val cardBorder = if (needsReferenceDate) warnColors.border else MaterialTheme.colorScheme.outlineVariant

    XPeachCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("inbox_reference_date_card")
            .semantics { isTraversalGroup = true },
        borderColor = cardBorder
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CalendarMonth,
                        contentDescription = null,
                        tint = if (needsReferenceDate) warnColors.onContainer else XPeachTheme.readablePrimary,
                        modifier = Modifier.size(SizeTokens.IconMd)
                    )
                    Text(
                        text = stringResource(
                            if (needsReferenceDate) R.string.cis_inbox_ref_date_required_title
                            else R.string.cis_inbox_ref_date_title
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() }
                    )
                }
                if (needsReferenceDate) {
                    ProvenanceBadge(
                        kind = ProvenanceBadgeKind.UNVERIFIED,
                        compact = true,
                        customLabel = stringResource(R.string.cis_inbox_ref_date_required_badge),
                        detailHint = stringResource(R.string.cis_inbox_ref_date_required_banner),
                        modifier = Modifier.testTag("inbox_ref_date_unverified_badge")
                    )
                }
            }

            if (needsReferenceDate) {
                val noticeShape = RoundedCornerShape(RadiusTokens.Well)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(noticeShape)
                        .background(warnColors.container)
                        .border(BorderTokens.Subtle, warnColors.border, noticeShape)
                        .padding(SpacingTokens.WellPadding)
                        .testTag("inbox_ref_date_guard_banner"),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Block,
                        contentDescription = null,
                        tint = warnColors.onContainer,
                        modifier = Modifier.size(SizeTokens.IconMd)
                    )
                    Text(
                        text = stringResource(R.string.cis_inbox_ref_date_required_banner),
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = warnColors.onContainer
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.cis_inbox_ref_date_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            detail.referenceDateIso?.takeIf { it.isNotBlank() }?.let { currentIso ->
                Text(
                    text = stringResource(R.string.cis_inbox_ref_date_current_value, currentIso),
                    style = MaterialTheme.typography.labelMedium,
                    color = XPeachTheme.readablePrimary
                )
            }

            val reparseLabel = stringResource(
                if (detail.reparseInFlight) R.string.cis_inbox_ref_date_reparsing
                else R.string.cis_inbox_ref_date_reparse
            )
            val reparseA11y = stringResource(R.string.cis_inbox_ref_date_reparse_a11y)
            val dateInputField: @Composable (Modifier) -> Unit = { fieldModifier ->
                OutlinedTextField(
                    value = detail.referenceDateEdit,
                    enabled = detail.aiProgress == null && !detail.retryingOriginal && !detail.reparseInFlight,
                    onValueChange = { onAction(InboxUiAction.UpdateReferenceDateEdit(it)) },
                    modifier = fieldModifier.testTag("inbox_ref_date_input"),
                    label = { Text(stringResource(R.string.cis_inbox_ref_date_field_label)) },
                    placeholder = { Text(stringResource(R.string.cis_inbox_ref_date_placeholder)) },
                    isError = showFormatError,
                    supportingText = when {
                        showFormatError -> ({
                            Text(
                                text = stringResource(R.string.cis_inbox_ref_date_format_error),
                                color = MaterialTheme.colorScheme.error
                            )
                        })
                        needsReferenceDate && rawInput.isEmpty() -> ({
                            Text(
                                text = stringResource(R.string.cis_inbox_ref_date_empty_hint),
                                color = warnColors.onContainer
                            )
                        })
                        else -> null
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium
                )
            }
            val reparseActionButton: @Composable (Modifier) -> Unit = { btnModifier ->
                if (needsReferenceDate) {
                    CampusPrimaryButton(
                        label = reparseLabel,
                        leadingIcon = Icons.Rounded.Refresh,
                        enabled = canReparse,
                        contentDescription = reparseA11y,
                        onClick = { onAction(InboxUiAction.ReparseWithReferenceDate) },
                        modifier = btnModifier.testTag("inbox_ref_date_reparse_button")
                    )
                } else {
                    CampusOutlinedButton(
                        label = reparseLabel,
                        leadingIcon = Icons.Rounded.Refresh,
                        enabled = canReparse,
                        contentDescription = reparseA11y,
                        onClick = { onAction(InboxUiAction.ReparseWithReferenceDate) },
                        modifier = btnModifier.testTag("inbox_ref_date_reparse_button")
                    )
                }
            }

            if (stackControls) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    dateInputField(Modifier.fillMaxWidth())
                    reparseActionButton(Modifier.fillMaxWidth())
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    dateInputField(Modifier.weight(1f))
                    Box(modifier = Modifier.padding(top = SpacingTokens.Md)) {
                        reparseActionButton(Modifier)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InboxProposalCard(
    proposal: InboxProposalUiModel,
    segments: List<InboxHighlightSegment>,
    reparseInFlight: Boolean,
    referenceDateMissingBlocking: Boolean,
    onFocusProposalSpans: () -> Unit,
    onSelectSegment: (Int) -> Unit,
    onOpenFieldEditor: (ApplyPreviewField, List<InboxHighlightSegment>) -> Unit,
    onAction: (InboxUiAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val isDark = XPeachTheme.isDark
    val fontScale = LocalDensity.current.fontScale
    val stackActions = fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val hasManualEdits = proposal.editValues.values.any { it.isNotBlank() }
    val proposalSegments = remember(segments, proposal.proposalId) {
        segments.filter { it.linkForProposal(proposal.proposalId) != null }
    }
    val confirmEnabled = proposal.applicable &&
        !proposal.applying &&
        !proposal.previewUpdating &&
        !reparseInFlight &&
        !referenceDateMissingBlocking

    XPeachCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("inbox_proposal_card_${proposal.proposalId}")
            .semantics { isTraversalGroup = true }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
        ) {
            // 顶部元数据行：类型 + 来源徽章 + 状态
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                SemanticPill(
                    text = proposal.kindLabel,
                    colors = if (isDark) ColorTokens.Provenance.OfficialDark else ColorTokens.Provenance.OfficialLight
                )
                ProvenanceBadge(
                    kind = if (hasManualEdits) ProvenanceBadgeKind.USER_REPORTED else ProvenanceBadgeKind.PREDICTED,
                    compact = true,
                    detailHint = stringResource(
                        when {
                            hasManualEdits -> R.string.cis_inbox_proposal_provenance_edited_hint
                            proposal.modelGenerated -> R.string.cis_inbox_ai_hint
                            else -> R.string.cis_inbox_proposal_provenance_predicted_hint
                        }
                    ),
                    modifier = Modifier.testTag("inbox_proposal_provenance_${proposal.proposalId}")
                )
                if (proposal.modelGenerated) {
                    SemanticPill(
                        text = stringResource(R.string.cis_inbox_ai_source),
                        colors = if (isDark) ColorTokens.Provenance.PredictedDark else ColorTokens.Provenance.PredictedLight
                    )
                }
                val statusLabel = when (proposal.statusName) {
                    "APPLIED" -> stringResource(R.string.cis_inbox_proposal_status_applied)
                    "IGNORED" -> stringResource(R.string.cis_inbox_proposal_status_ignored)
                    else -> stringResource(R.string.cis_inbox_proposal_status_pending)
                }
                val statusColors = when (proposal.statusName) {
                    "APPLIED" -> if (isDark) ColorTokens.Provenance.UserReportedDark else ColorTokens.Provenance.UserReportedLight
                    "IGNORED" -> if (isDark) ColorTokens.State.OfflineDark else ColorTokens.State.OfflineLight
                    else -> if (isDark) ColorTokens.State.PartialDark else ColorTokens.State.PartialLight
                }
                SemanticPill(text = statusLabel, colors = statusColors)
            }

            Text(
                text = proposal.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }
            )

            // 关联原文证据提示与快捷聚焦
            if (proposal.sourceSpans.isNotEmpty()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    Text(
                        text = stringResource(R.string.cis_inbox_proposal_span_count, proposal.sourceSpans.size),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = SpacingTokens.Sm)
                    )
                    CampusTextButton(
                        label = stringResource(R.string.cis_inbox_proposal_focus_spans),
                        leadingIcon = Icons.Rounded.Highlight,
                        onClick = onFocusProposalSpans,
                        modifier = Modifier.testTag("inbox_focus_spans_${proposal.proposalId}")
                    )
                }
            }

            if (proposal.duplicateNotice) {
                val dupColors = if (isDark) ColorTokens.State.NeedsLoginDark else ColorTokens.State.NeedsLoginLight
                ProposalNoticeBox(
                    icon = Icons.Rounded.Info,
                    text = stringResource(R.string.cis_inbox_proposal_duplicate_notice),
                    colors = dupColors
                )
            }

            if (proposal.pending) {
                XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
                ) {
                    proposal.fields.forEach { field ->
                        val linkedSegments = resolveLinkedSegmentsForField(
                            field = field,
                            proposalId = proposal.proposalId,
                            proposalSegments = proposalSegments
                        )
                        InboxPreviewFieldRow(
                            proposalId = proposal.proposalId,
                            field = field,
                            editValue = proposal.editValues[field.key],
                            linkedSegments = linkedSegments,
                            enabled = !proposal.applying,
                            onSelectSegment = { segNum -> onSelectSegment(segNum) },
                            onEdit = { value ->
                                onAction(InboxUiAction.UpdateEdit(proposal.proposalId, field.key, value))
                            },
                            onOpenEditor = { onOpenFieldEditor(field, linkedSegments) }
                        )
                    }
                }

                if (proposal.warnings.isNotEmpty()) {
                    val warnColors = if (isDark) ColorTokens.State.PartialDark else ColorTokens.State.PartialLight
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                        proposal.warnings.forEach { warning ->
                            ProposalNoticeBox(
                                icon = Icons.Rounded.WarningAmber,
                                text = warning,
                                colors = warnColors
                            )
                        }
                    }
                }

                val effectiveBlocking = buildList {
                    if (referenceDateMissingBlocking) {
                        add(stringResource(R.string.cis_inbox_proposal_ref_date_blocking))
                    }
                    addAll(proposal.blockingIssues)
                    proposal.applyError?.takeIf { it.isNotBlank() }?.let { add(it) }
                }.distinct()

                if (effectiveBlocking.isNotEmpty()) {
                    val errorColors = if (isDark) ColorTokens.State.ErrorDark else ColorTokens.State.ErrorLight
                    Column(
                        modifier = Modifier.testTag("inbox_proposal_blocking_${proposal.proposalId}"),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        effectiveBlocking.forEach { issue ->
                            ProposalNoticeBox(
                                icon = Icons.Rounded.ErrorOutline,
                                text = issue,
                                colors = errorColors
                            )
                        }
                    }
                }

                val confirmLabel = stringResource(
                    when {
                        proposal.applying -> R.string.cis_inbox_proposal_applying
                        proposal.previewUpdating -> R.string.cis_inbox_proposal_updating
                        else -> R.string.cis_inbox_proposal_confirm
                    }
                )
                val confirmA11y = if (!confirmEnabled) {
                    stringResource(R.string.cis_inbox_proposal_confirm_blocked_a11y)
                } else {
                    confirmLabel
                }
                val ignoreLabel = stringResource(
                    if (proposal.modelGenerated) R.string.cis_inbox_ai_withdraw else R.string.cis_inbox_proposal_ignore
                )
                val dismissAction = if (proposal.modelGenerated) InboxUiAction.WithdrawAi(proposal.proposalId)
                    else InboxUiAction.IgnoreProposal(proposal.proposalId)

                if (stackActions) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        CampusPrimaryButton(
                            label = confirmLabel,
                            enabled = confirmEnabled,
                            contentDescription = confirmA11y,
                            onClick = {
                                onAction(InboxUiAction.ConfirmProposal(proposal.proposalId, proposal.confirmation))
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("inbox_confirm_proposal_${proposal.proposalId}")
                        )
                        CampusOutlinedButton(
                            label = ignoreLabel,
                            enabled = !proposal.applying,
                            onClick = { onAction(dismissAction) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("inbox_ignore_proposal_${proposal.proposalId}")
                        )
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CampusPrimaryButton(
                            label = confirmLabel,
                            enabled = confirmEnabled,
                            contentDescription = confirmA11y,
                            onClick = {
                                onAction(InboxUiAction.ConfirmProposal(proposal.proposalId, proposal.confirmation))
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("inbox_confirm_proposal_${proposal.proposalId}")
                        )
                        CampusOutlinedButton(
                            label = ignoreLabel,
                            enabled = !proposal.applying,
                            onClick = { onAction(dismissAction) },
                            modifier = Modifier.testTag("inbox_ignore_proposal_${proposal.proposalId}")
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InboxPreviewFieldRow(
    proposalId: String,
    field: ApplyPreviewField,
    editValue: String?,
    linkedSegments: List<InboxHighlightSegment>,
    enabled: Boolean,
    onSelectSegment: (Int) -> Unit,
    onEdit: (String) -> Unit,
    onOpenEditor: () -> Unit
) {
    val isDark = XPeachTheme.isDark
    val fontScale = LocalDensity.current.fontScale
    val emptyValueText = stringResource(R.string.cis_inbox_field_empty_value)
    val beforeDisplay = field.before ?: emptyValueText
    val afterDisplay = field.after ?: emptyValueText
    val confidenceInfo: Pair<String, SemanticColorPair>? = when (field.confidence) {
        Confidence.HIGH -> stringResource(R.string.cis_inbox_field_confidence_high) to
            (if (isDark) ColorTokens.Provenance.UserReportedDark else ColorTokens.Provenance.UserReportedLight)
        Confidence.MEDIUM -> stringResource(R.string.cis_inbox_field_confidence_medium) to
            (if (isDark) ColorTokens.Provenance.EstimatedDark else ColorTokens.Provenance.EstimatedLight)
        Confidence.LOW -> stringResource(R.string.cis_inbox_field_confidence_low) to
            (if (isDark) ColorTokens.State.ErrorDark else ColorTokens.State.ErrorLight)
        null -> null
    }
    val confidenceSuffix = confidenceInfo?.first?.let { "，$it" }.orEmpty()
    val fieldA11y = if (field.changed) {
        stringResource(
            R.string.cis_inbox_field_change_a11y,
            field.label,
            beforeDisplay,
            afterDisplay,
            confidenceSuffix
        )
    } else {
        stringResource(
            R.string.cis_inbox_field_value_a11y,
            field.label,
            field.after ?: field.before ?: emptyValueText,
            confidenceSuffix
        )
    }
    val hasManualValue = !editValue.isNullOrBlank()

    XPeachWell(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("inbox_field_row_${proposalId}_${field.key}")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) { contentDescription = fieldA11y },
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = field.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                confidenceInfo?.let { (label, colors) ->
                    SemanticPill(text = label, colors = colors)
                }
                if (hasManualValue) {
                    SemanticPill(
                        text = stringResource(R.string.cis_inbox_field_edited_tag),
                        colors = if (isDark) ColorTokens.Provenance.OfficialDark else ColorTokens.Provenance.OfficialLight
                    )
                }
            }

            if (linkedSegments.size == 1) {
                FieldEvidenceLinkChip(
                    proposalId = proposalId,
                    field = field,
                    segment = linkedSegments.single(),
                    showRolePrefix = false,
                    isDark = isDark,
                    onSelectSegment = onSelectSegment
                )
            } else if (linkedSegments.size > 1) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    linkedSegments.forEach { segment ->
                        FieldEvidenceLinkChip(
                            proposalId = proposalId,
                            field = field,
                            segment = segment,
                            showRolePrefix = true,
                            isDark = isDark,
                            onSelectSegment = onSelectSegment
                        )
                    }
                }
            }

            if (field.changed) {
                if (fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                        Text(
                            text = "${stringResource(R.string.cis_inbox_field_before_label)}：$beforeDisplay",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "${stringResource(R.string.cis_inbox_field_after_label)}：$afterDisplay",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = XPeachTheme.readablePrimary
                        )
                    }
                } else {
                    Text(
                        text = "$beforeDisplay → $afterDisplay",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            } else {
                Text(
                    text = field.after ?: field.before ?: emptyValueText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }

            if (field.editable) {
                OutlinedTextField(
                    value = editValue ?: "",
                    onValueChange = onEdit,
                    enabled = enabled,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("inbox_field_input_${proposalId}_${field.key}"),
                    placeholder = {
                        Text(
                            stringResource(
                                if (field.key == "period") R.string.cis_inbox_field_period_placeholder
                                else R.string.cis_inbox_field_default_placeholder
                            )
                        )
                    },
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    CampusTonalButton(
                        label = stringResource(R.string.cis_inbox_field_edit_button),
                        leadingIcon = Icons.Rounded.Edit,
                        enabled = enabled,
                        contentDescription = stringResource(R.string.cis_inbox_field_edit_button_a11y, field.label),
                        onClick = onOpenEditor,
                        modifier = Modifier.testTag("inbox_field_sheet_btn_${proposalId}_${field.key}")
                    )
                    if (hasManualValue) {
                        CampusTextButton(
                            label = stringResource(R.string.cis_inbox_field_clear_edit),
                            leadingIcon = Icons.Rounded.RestartAlt,
                            enabled = enabled,
                            onClick = { onEdit("") },
                            modifier = Modifier.testTag("inbox_field_clear_btn_${proposalId}_${field.key}")
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FieldEvidenceLinkChip(
    proposalId: String,
    field: ApplyPreviewField,
    segment: InboxHighlightSegment,
    showRolePrefix: Boolean,
    isDark: Boolean,
    onSelectSegment: (Int) -> Unit
) {
    val segPalette = inboxHighlightPalette(segment.paletteIndex, isDark)
    val segShape = RoundedCornerShape(RadiusTokens.Sm)
    val roleLabel = if (showRolePrefix) {
        when (resolveSegmentEvidenceRole(field, segment)) {
            InboxEvidenceRole.TARGET_VALUE -> stringResource(R.string.cis_inbox_field_after_label)
            InboxEvidenceRole.ORIGINAL_VALUE -> stringResource(R.string.cis_inbox_field_before_label)
            InboxEvidenceRole.GENERAL -> null
        }
    } else {
        null
    }
    val chipText = if (roleLabel != null) {
        stringResource(
            R.string.cis_inbox_source_chip_role_label,
            segment.number,
            roleLabel,
            segment.snippet
        )
    } else {
        stringResource(
            R.string.cis_inbox_source_chip_label,
            segment.number,
            segment.snippet
        )
    }
    Box(
        modifier = Modifier
            .defaultMinSize(
                minWidth = TouchTargetTokens.MinInteractive,
                minHeight = TouchTargetTokens.MinInteractive
            )
            .clip(segShape)
            .background(segPalette.container)
            .border(BorderTokens.Subtle, segPalette.border, segShape)
            .clickable(role = Role.Button) { onSelectSegment(segment.number) }
            .padding(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Sm)
            .testTag("inbox_field_span_link_${proposalId}_${field.key}_${segment.number}"),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = chipText,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = segPalette.onContainer,
            textDecoration = TextDecoration.Underline,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * 逐字段对照专注修正弹窗：并排参照关联原文片段与当前预览值，供用户核对与修改单个字段。
 */
@Composable
internal fun InboxFieldEditorSheet(
    target: InboxFieldEditorTarget,
    onApply: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember(target) { mutableStateOf(target.initialEditValue) }

    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("inbox_field_editor_dialog"),
        title = {
            Text(
                text = stringResource(R.string.cis_inbox_editor_title, target.field.label),
                modifier = Modifier.semantics { heading() }
            )
        },
        text = {
            InboxFieldEditorBody(
                target = target,
                draft = draft,
                onDraftChange = { draft = it }
            )
        },
        dismissButton = {
            CampusTextButton(
                label = stringResource(R.string.cis_inbox_editor_cancel),
                onClick = onDismiss,
                modifier = Modifier.testTag("inbox_field_editor_cancel_btn")
            )
        },
        confirmButton = {
            CampusPrimaryButton(
                label = stringResource(R.string.cis_inbox_editor_apply),
                leadingIcon = Icons.Rounded.CheckCircleOutline,
                onClick = { onApply(draft) },
                modifier = Modifier.testTag("inbox_field_editor_apply_btn")
            )
        }
    )
}

/**
 * 与 [InboxFieldEditorSheet] 共用正文与动作层的内联卡片壳（供预览与单窗口截图展示使用）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InboxFieldEditorPreviewCard(
    target: InboxFieldEditorTarget,
    onApply: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    var draft by remember(target) { mutableStateOf(target.initialEditValue) }
    XPeachCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("inbox_field_editor_dialog"),
        containerColor = XPeachTheme.dialogSurfaceColor,
        cornerRadius = RadiusTokens.Dialog
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
        ) {
            Text(
                text = stringResource(R.string.cis_inbox_editor_title, target.field.label),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() }
            )
            InboxFieldEditorBody(
                target = target,
                draft = draft,
                onDraftChange = { draft = it }
            )
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md, Alignment.End),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                CampusTextButton(
                    label = stringResource(R.string.cis_inbox_editor_cancel),
                    onClick = onDismiss,
                    modifier = Modifier.testTag("inbox_field_editor_cancel_btn")
                )
                CampusPrimaryButton(
                    label = stringResource(R.string.cis_inbox_editor_apply),
                    leadingIcon = Icons.Rounded.CheckCircleOutline,
                    onClick = { onApply(draft) },
                    modifier = Modifier.testTag("inbox_field_editor_apply_btn")
                )
            }
        }
    }
}

@Composable
private fun InboxFieldEditorBody(
    target: InboxFieldEditorTarget,
    draft: String,
    onDraftChange: (String) -> Unit
) {
    val emptyValue = stringResource(R.string.cis_inbox_field_empty_value)
    val previewSummary = if (target.field.changed) {
        "${target.field.before ?: emptyValue} → ${target.field.after ?: emptyValue}"
    } else {
        target.field.after ?: target.field.before ?: emptyValue
    }
    val relatedSegments = target.relatedSegments
    val singleSourceSnippet = when {
        relatedSegments.size == 1 -> relatedSegments.single().snippet
        relatedSegments.isEmpty() -> target.fallbackSourceExcerpt
        else -> ""
    }
    val hasExplicitBeforeAfter = !target.field.before.isNullOrBlank() &&
        !target.field.after.isNullOrBlank() &&
        target.field.changed

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
    ) {
        if (relatedSegments.size > 1) {
            XPeachWell(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("inbox_field_editor_source_well")
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    Text(
                        text = stringResource(R.string.cis_inbox_editor_source_header),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = XPeachTheme.readablePrimary
                    )
                    relatedSegments.forEach { segment ->
                        val roleLabel = when (resolveSegmentEvidenceRole(target.field, segment)) {
                            InboxEvidenceRole.TARGET_VALUE -> stringResource(R.string.cis_inbox_field_after_label)
                            InboxEvidenceRole.ORIGINAL_VALUE -> stringResource(R.string.cis_inbox_field_before_label)
                            InboxEvidenceRole.GENERAL -> null
                        }
                        val itemText = if (roleLabel != null) {
                            stringResource(
                                R.string.cis_inbox_editor_source_item_role_label,
                                segment.number,
                                roleLabel,
                                segment.snippet
                            )
                        } else {
                            stringResource(
                                R.string.cis_inbox_editor_source_item_label,
                                segment.number,
                                segment.snippet
                            )
                        }
                        Text(
                            text = itemText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.testTag("inbox_field_editor_source_item_${segment.number}")
                        )
                    }
                    if (hasExplicitBeforeAfter) {
                        Text(
                            text = stringResource(R.string.cis_inbox_editor_multi_source_change_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .padding(top = SpacingTokens.Xxs)
                                .testTag("inbox_field_editor_multi_source_hint")
                        )
                    }
                }
            }
        } else if (singleSourceSnippet.isNotBlank()) {
            XPeachWell(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("inbox_field_editor_source_well")
            ) {
                Text(
                    text = stringResource(R.string.cis_inbox_editor_source_header),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = XPeachTheme.readablePrimary
                )
                Text(
                    text = singleSourceSnippet,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = SpacingTokens.Xs)
                )
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
            Text(
                text = stringResource(R.string.cis_inbox_editor_preview_header),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = previewSummary,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        OutlinedTextField(
            value = draft,
            onValueChange = onDraftChange,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("inbox_field_editor_input"),
            label = { Text(stringResource(R.string.cis_inbox_editor_input_label)) },
            placeholder = {
                Text(
                    stringResource(
                        if (target.field.key == "period") R.string.cis_inbox_field_period_placeholder
                        else R.string.cis_inbox_field_default_placeholder
                    )
                )
            },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium
        )
        if (draft.isNotEmpty()) {
            CampusTextButton(
                label = stringResource(R.string.cis_inbox_editor_restore),
                leadingIcon = Icons.Rounded.RestartAlt,
                onClick = { onDraftChange("") },
                modifier = Modifier.testTag("inbox_field_editor_restore_btn")
            )
        }
    }
}

@Composable
private fun SemanticPill(
    text: String,
    colors: SemanticColorPair,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(RadiusTokens.Pill)
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = TouchTargetTokens.ProvenanceBadgeMinHeight)
            .clip(shape)
            .background(colors.container)
            .border(BorderTokens.Subtle, colors.border, shape)
            .padding(horizontal = SpacingTokens.Regular, vertical = SpacingTokens.Xxs),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = colors.onContainer
        )
    }
}

@Composable
private fun ProposalNoticeBox(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    text: String,
    colors: SemanticColorPair,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(RadiusTokens.Well)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.container)
            .border(BorderTokens.Subtle, colors.border, shape)
            .padding(SpacingTokens.WellPadding),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = colors.onContainer,
            modifier = Modifier.size(SizeTokens.IconSm)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onContainer
        )
    }
}
