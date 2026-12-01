package cn.edu.haut.campus.feature.settings.root.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.model.CourseSource
import cn.edu.haut.campus.core.model.ImportAudit
import cn.edu.haut.campus.feature.settings.R
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val SYNC_AUDIT_TIME_FMT = DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(ZoneId.of("Asia/Shanghai"))

/** 将课表/教务同步来源诚实映射为设计系统 [ProvenanceBadgeKind]。 */
internal fun CourseSource.toSyncProvenanceKind(): ProvenanceBadgeKind = when (this) {
    CourseSource.OFFICIAL_JW -> ProvenanceBadgeKind.OFFICIAL
    CourseSource.MANUAL -> ProvenanceBadgeKind.USER_REPORTED
    CourseSource.CSV_ICS -> ProvenanceBadgeKind.USER_REPORTED
    CourseSource.OCR -> ProvenanceBadgeKind.UNVERIFIED
}

/** 根壳与首页分区共用的教务/课表同步记录弹窗；走 dialogSurfaceColor、自适应滚动与 ProvenanceBadge。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SyncHistoryDialog(
    importAudits: List<ImportAudit>,
    onDismiss: () -> Unit
) {
    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        containerColor = XPeachTheme.dialogSurfaceColor,
        modifier = Modifier
            .testTag("sync_history_dialog")
            .semantics { isTraversalGroup = true },
        title = {
            Text(
                text = stringResource(R.string.settings_home_sync_history_title),
                modifier = Modifier.semantics { heading() }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .testTag("sync_history_dialog_content"),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                if (importAudits.isEmpty()) {
                    CampusStateView(
                        state = CampusViewState.Empty(
                            title = stringResource(R.string.settings_home_sync_history_empty_title),
                            description = stringResource(R.string.settings_home_sync_history_empty_desc)
                        ),
                        compact = true
                    )
                } else {
                    val audits = importAudits.take(8)
                    audits.forEach { audit ->
                        SyncHistoryAuditRow(audit = audit)
                    }
                }
            }
        },
        confirmButton = {
            CampusTextButton(
                label = stringResource(R.string.settings_home_dialog_close),
                onClick = onDismiss,
                modifier = Modifier.testTag("sync_history_dialog_close")
            )
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SyncHistoryAuditRow(audit: ImportAudit) {
    val provenanceKind = audit.importSource.toSyncProvenanceKind()
    val sourceDetail = stringResource(
        when (audit.importSource) {
            CourseSource.OFFICIAL_JW -> R.string.settings_home_sync_source_official
            CourseSource.MANUAL -> R.string.settings_home_sync_source_manual
            CourseSource.CSV_ICS -> R.string.settings_home_sync_source_csv_ics
            CourseSource.OCR -> R.string.settings_home_sync_source_ocr
        }
    )
    XPeachWell(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("sync_history_item_${audit.id}")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = stringResource(
                        R.string.settings_home_sync_history_header_fmt,
                        SYNC_AUDIT_TIME_FMT.format(audit.importedAt),
                        audit.termId
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
                ProvenanceBadge(
                    kind = provenanceKind,
                    compact = true,
                    detailHint = sourceDetail,
                    modifier = Modifier
                        .align(Alignment.CenterVertically)
                        .testTag("sync_history_badge_${audit.id}")
                )
            }
            Text(
                text = audit.outcome,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (audit.rowCount > 0 || audit.conflictCount > 0) {
                Text(
                    text = stringResource(
                        R.string.settings_home_sync_history_stats_fmt,
                        audit.rowCount,
                        audit.conflictCount
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
