package cn.edu.haut.campus.feature.importer.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.ImportAudit
import cn.edu.haut.campus.core.model.ImportChangeType
import cn.edu.haut.campus.core.model.ImportDiffPreview
import cn.edu.haut.campus.feature.importer.R

/**
 * 合并无障碍语义的复选框行：
 * - 整行作为单一 `Role.Checkbox` 焦点节点，最小触控高度 >= 48dp；
 * - 内部 `Checkbox` 置 `onCheckedChange = null` 并清空子语义，避免 TalkBack 重复聚焦；
 * - 文案自然折行，兼容 200% 字号。
 */
@Composable
internal fun ImporterCheckboxRow(
    checked: Boolean,
    label: String,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    textStyle: TextStyle = MaterialTheme.typography.bodyMedium,
    textColor: Color = MaterialTheme.colorScheme.onSurface
) {
    val stateDesc = stringResource(
        if (checked) R.string.importer_a11y_checked else R.string.importer_a11y_unchecked
    )
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
            .clip(RoundedCornerShape(RadiusTokens.Control))
            .toggleable(
                value = checked,
                role = Role.Checkbox,
                onValueChange = onCheckedChange
            )
            .semantics(mergeDescendants = true) {
                stateDescription = stateDesc
            }
            .padding(horizontal = SpacingTokens.Xs, vertical = SpacingTokens.Sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
    ) {
        Checkbox(
            checked = checked,
            onCheckedChange = null,
            modifier = Modifier.clearAndSetSemantics {}
        )
        Text(
            text = label,
            style = textStyle,
            color = textColor,
            modifier = Modifier.weight(1f)
        )
    }
}

/**
 * 导入差异预览与写入确认卡片：
 * 诚实标示待写入数据的 `ProvenanceBadge`，展示逐条差异、冲突保护开关与 >= 48dp 确认/取消操作。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ImporterPreviewAndConfirmCard(
    preview: ImportDiffPreview,
    hasCalendarMetadata: Boolean,
    applyInterchangeCalendar: Boolean,
    overwriteUserEdits: Boolean,
    onApplyInterchangeCalendarChange: (Boolean) -> Unit,
    onKeepLocalEditsChange: (Boolean) -> Unit,
    onCommitImport: () -> Unit,
    onCancelPreview: () -> Unit,
    modifier: Modifier = Modifier
) {
    val stackActions = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val provenanceKind = preview.source.toProvenanceBadgeKind()
    val provenanceLabel = stringResource(preview.source.toProvenanceShortLabelRes())
    val provenanceDetail = stringResource(preview.source.toProvenanceDetailRes())

    XPeachCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("importer_diff_preview_card")
            .semantics { isTraversalGroup = true },
        borderColor = XPeachTheme.readablePrimary.copy(alpha = AlphaTokens.ContainerSoft)
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            Text(
                text = stringResource(R.string.importer_card_diff_preview),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .semantics { heading() }
            )
            ProvenanceBadge(
                kind = provenanceKind,
                compact = true,
                customLabel = provenanceLabel,
                detailHint = provenanceDetail,
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .testTag("importer_diff_provenance_badge")
            )
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Md))

        XPeachWell(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(
                    R.string.importer_diff_summary,
                    preview.addedCount,
                    preview.modifiedCount,
                    preview.conflictUserEditCount,
                    preview.unchangedCount
                ),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = XPeachTheme.readablePrimary
            )
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Md))

        Column(modifier = Modifier.fillMaxWidth()) {
            preview.entries.forEachIndexed { idx, entry ->
                if (idx > 0) {
                    XPeachInsetDivider(verticalPadding = SpacingTokens.Sm)
                }
                val entryColor = when (entry.changeType) {
                    ImportChangeType.CONFLICT_USER_MODIFIED -> XPeachTheme.onWarnContainer
                    ImportChangeType.REMOVED_FROM_REMOTE -> XPeachTheme.onDangerContainer
                    else -> MaterialTheme.colorScheme.onSurface
                }
                Text(
                    text = stringResource(
                        R.string.importer_diff_entry_format,
                        entry.changeType.label,
                        entry.summary
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = entryColor
                )
            }
        }

        if (hasCalendarMetadata) {
            Spacer(modifier = Modifier.height(SpacingTokens.Sm))
            ImporterCheckboxRow(
                checked = applyInterchangeCalendar,
                label = stringResource(R.string.importer_checkbox_apply_calendar),
                onCheckedChange = onApplyInterchangeCalendarChange,
                modifier = Modifier.testTag("importer_checkbox_apply_calendar")
            )
        }

        if (preview.conflictUserEditCount > 0) {
            Spacer(modifier = Modifier.height(SpacingTokens.Sm))
            ImporterCheckboxRow(
                checked = !overwriteUserEdits,
                label = stringResource(R.string.importer_checkbox_keep_local_edits),
                onCheckedChange = onKeepLocalEditsChange,
                modifier = Modifier.testTag("importer_checkbox_keep_local")
            )
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Regular))

        if (stackActions) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                CampusPrimaryButton(
                    label = stringResource(R.string.importer_action_save_timetable),
                    onClick = onCommitImport,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("importer_btn_commit_import")
                )
                CampusOutlinedButton(
                    label = stringResource(R.string.importer_action_cancel),
                    onClick = onCancelPreview,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("importer_btn_cancel_preview")
                )
            }
        } else {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                CampusPrimaryButton(
                    label = stringResource(R.string.importer_action_save_timetable),
                    onClick = onCommitImport,
                    modifier = Modifier.testTag("importer_btn_commit_import")
                )
                CampusOutlinedButton(
                    label = stringResource(R.string.importer_action_cancel),
                    onClick = onCancelPreview,
                    modifier = Modifier.testTag("importer_btn_cancel_preview")
                )
            }
        }
    }
}

/**
 * 最近导入记录审计卡片：展示最近 5 条导入审计并附真实来源 `ProvenanceBadge`。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ImporterAuditHistoryCard(
    audits: List<ImportAudit>,
    modifier: Modifier = Modifier
) {
    val visibleAudits = audits.take(5)
    XPeachCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("importer_audit_history_card")
            .semantics { isTraversalGroup = true }
    ) {
        Text(
            text = stringResource(R.string.importer_card_audit_history),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(modifier = Modifier.height(SpacingTokens.Md))

        visibleAudits.forEachIndexed { idx, audit ->
            if (idx > 0) {
                XPeachInsetDivider(verticalPadding = SpacingTokens.Sm)
            }
            val srcLabel = stringResource(audit.importSource.toAuditSourceLabelRes())
            val summaryText = if (audit.conflictCount > 0) {
                stringResource(
                    R.string.importer_audit_entry_summary_with_conflicts,
                    srcLabel,
                    audit.rowCount,
                    audit.conflictCount
                )
            } else {
                stringResource(
                    R.string.importer_audit_entry_summary,
                    srcLabel,
                    audit.rowCount
                )
            }
            FlowRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {},
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                ProvenanceBadge(
                    kind = audit.importSource.toProvenanceBadgeKind(),
                    compact = true,
                    customLabel = stringResource(audit.importSource.toProvenanceShortLabelRes()),
                    detailHint = stringResource(audit.importSource.toProvenanceDetailRes()),
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
                Text(
                    text = summaryText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
            }
        }
    }
}
