package cn.edu.haut.campus.feature.settings.root.backup

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.DialogProperties
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackBanner
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackTone
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateBanner
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.vault.BackupConflictResolution
import cn.edu.haut.campus.core.vault.BackupRestorePlan
import cn.edu.haut.campus.core.vault.BackupRowConflict
import cn.edu.haut.campus.core.vault.BackupRowKey
import cn.edu.haut.campus.core.vault.RestoreMode
import cn.edu.haut.campus.core.vault.RestoreRefreshStep
import cn.edu.haut.campus.core.vault.RestoreRowAction
import cn.edu.haut.campus.core.vault.RestoreRowDifference
import cn.edu.haut.campus.core.vault.RestoreRowPreview
import cn.edu.haut.campus.feature.settings.R

/** 加密备份三步恢复向导：1. 选择与解密 → 2. 恢复前摘要预览与冲突逐条决策 → 3. 单事务提交完成。 */
@Composable
internal fun RestoreWizardDialog(
    state: BackupCenterUiState,
    actions: BackupCenterUiAction,
) {
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var passphrase by remember { mutableStateOf("") }
    var showPassphrase by remember { mutableStateOf(false) }
    var showSourceEditorInPreview by remember { mutableStateOf(false) }
    val wizard = state.restoreWizard
    val preview = wizard.preview
    val plan = wizard.plan
    var sourceEdited by remember(preview?.version) { mutableStateOf(false) }
    var confirming by remember(wizard) { mutableStateOf(false) }
    val sourceRequiresRecheck = wizard.sourceChanged || sourceEdited
    val onSourceEdited = {
        if (preview != null && !sourceEdited) {
            sourceEdited = true
            actions.invalidateRestoreSource()
        }
    }
    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            selectedUri = uri
            onSourceEdited()
        }
    }
    val currentStep = when {
        wizard.resultMessage != null -> 2
        preview != null -> 1
        else -> 0
    }
    val stackActions = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val runLabel = stringResource(
        if (wizard.running) R.string.settings_backup_restore_running_button else R.string.settings_backup_restore_run,
    )
    val closeLabel = stringResource(R.string.settings_backup_action_close)
    val canRunRestore = wizard.canConfirm && !sourceRequiresRecheck && !state.restoreRefresh.running

    if (confirming && canRunRestore && plan != null) {
        XPeachAlertDialog(
            onDismissRequest = { confirming = false },
            title = { Text(stringResource(R.string.settings_backup_restore_confirm_title)) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                ) {
                    Text(stringResource(if (wizard.mode == RestoreMode.REPLACE) {
                        R.string.settings_backup_restore_mode_replace_title
                    } else R.string.settings_backup_restore_mode_merge_title))
                    wizard.fileLabel?.let { Text(stringResource(R.string.settings_backup_restore_file_label, it)) }
                    RestorePlanCounts(plan)
                    Text(stringResource(R.string.settings_backup_restore_confirm_check))
                }
            },
            confirmButton = {
                CampusPrimaryButton(
                    label = stringResource(R.string.settings_backup_restore_confirm_run),
                    onClick = {
                        confirming = false
                        actions.restoreBackup(wizard)
                    },
                    modifier = Modifier.testTag("backup-restore-confirm"),
                )
            },
            dismissButton = {
                CampusTextButton(
                    label = stringResource(R.string.settings_backup_restore_confirm_cancel),
                    onClick = { confirming = false },
                    modifier = Modifier.testTag("backup-restore-cancel"),
                )
            },
        )
        return
    }

    XPeachAlertDialog(
        onDismissRequest = { if (!wizard.running) actions.closeRestoreWizard() },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SpacingTokens.PageHorizontal),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = {
            Text(
                text = stringResource(R.string.settings_backup_restore_dialog_title),
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = TouchTargetTokens.DialogMaxWidth)
                    .verticalScroll(rememberScrollState())
                    .semantics { isTraversalGroup = true },
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular),
            ) {
                WizardStepIndicator(
                    steps = listOf(
                        stringResource(R.string.settings_backup_restore_step_1),
                        stringResource(R.string.settings_backup_restore_step_2),
                        stringResource(R.string.settings_backup_restore_step_3),
                    ),
                    activeIndex = currentStep,
                )
                BackupSecurityNoticeWell()
                if (preview == null) Text("恢复目标 · " + state.identityLabel)

                if (wizard.resultMessage == null && (preview == null || showSourceEditorInPreview)) {
                    RestoreSourcePickerBlock(
                        fileLabel = selectedUri?.lastPathSegment,
                        hasSelectedUri = selectedUri != null,
                        passphrase = passphrase,
                        showPassphrase = showPassphrase,
                        running = wizard.running,
                        inspecting = wizard.running && preview == null,
                        onPickFile = { openLauncher.launch(arrayOf("application/octet-stream", "application/zip")) },
                        onPassphraseChange = {
                            passphrase = it
                            onSourceEdited()
                        },
                        onTogglePassphrase = { showPassphrase = !showPassphrase },
                        onInspect = {
                            val uri = selectedUri
                            if (uri != null) {
                                sourceEdited = false
                                showSourceEditorInPreview = false
                                showPassphrase = false
                                actions.inspectBackup(uri, passphrase.toCharArray())
                                passphrase = ""
                            }
                        },
                    )
                }

                if (wizard.running) {
                    CampusStateBanner(
                        state = CampusViewState.Loading(
                            title = stringResource(R.string.settings_backup_restore_running_title),
                            description = stringResource(R.string.settings_backup_restore_running_desc),
                        ),
                    )
                }

                if (sourceRequiresRecheck && !wizard.running) {
                    wizard.fileLabel?.let {
                        Text(
                            text = stringResource(R.string.settings_backup_restore_file_label, it),
                            modifier = Modifier.testTag("backup-restore-preview-file-label"),
                        )
                    }
                    XPeachFeedbackBanner(
                        message = stringResource(R.string.settings_backup_restore_source_changed_recheck),
                        tone = XPeachFeedbackTone.WARNING,
                        modifier = Modifier.testTag("backup-restore-recheck-banner"),
                    )
                }

                wizard.errorMessage?.let { errorMsg ->
                    XPeachFeedbackBanner(message = errorMsg, tone = XPeachFeedbackTone.DANGER)
                }
                wizard.resultMessage?.let { resultMsg ->
                    XPeachFeedbackBanner(message = resultMsg, tone = XPeachFeedbackTone.SUCCESS)
                    RestoreRefreshBlock(state.restoreRefresh, actions, showCompleted = true)
                }

                if (preview != null && plan != null && !sourceRequiresRecheck) {
                    RestorePreviewSummaryBlock(
                        plan = plan,
                        fileLabel = wizard.fileLabel,
                        preview = preview,
                        showSourceToggle = !showSourceEditorInPreview && !wizard.running,
                        onToggleSourceEditor = { showSourceEditorInPreview = !showSourceEditorInPreview },
                    )
                    Text("恢复目标 · " + state.identityLabel)
                    RestoreModeChoice(
                        selected = wizard.mode,
                        enabled = !wizard.running,
                        onSelect = { actions.setRestoreMode(preview.version, it) },
                    )
                    RestoreRowsBlock(
                        preview = preview,
                        plan = plan,
                        resolutions = wizard.resolutions,
                        enabled = !wizard.running,
                        onSelect = { key, choice -> actions.setConflictResolution(preview.version, key, choice) },
                    )
                }
            }
        },
        confirmButton = {
            if (wizard.resultMessage != null) {
                CampusTextButton(label = closeLabel, onClick = actions::closeRestoreWizard)
            } else if (stackActions) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                ) {
                    CampusPrimaryButton(
                        label = runLabel,
                        onClick = { confirming = true },
                        enabled = canRunRestore,
                        leadingIcon = Icons.Rounded.Restore,
                        modifier = Modifier.fillMaxWidth().testTag("backup-restore-run"),
                    )
                    CampusTextButton(
                        label = closeLabel,
                        onClick = actions::closeRestoreWizard,
                        enabled = !wizard.running,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                CampusPrimaryButton(
                    label = runLabel,
                    onClick = { confirming = true },
                    enabled = canRunRestore,
                    modifier = Modifier.testTag("backup-restore-run"),
                )
            }
        },
        dismissButton = if (stackActions || wizard.resultMessage != null) null else {
            {
                CampusTextButton(
                    label = closeLabel,
                    onClick = actions::closeRestoreWizard,
                    enabled = !wizard.running,
                )
            }
        },
    )
}

@Composable
internal fun RestoreRefreshBlock(
    refresh: RestoreRefreshUiState,
    actions: BackupCenterUiAction,
    showCompleted: Boolean = false,
) {
    if (refresh.commitUncertain) {
        XPeachFeedbackBanner(
            message = stringResource(R.string.settings_backup_refresh_uncertain),
            tone = XPeachFeedbackTone.WARNING,
            modifier = Modifier.testTag("backup-refresh-uncertain"),
        )
    }
    if (refresh.pending.isNotEmpty()) {
        val names = refresh.pending.map { step ->
            stringResource(when (step) {
                RestoreRefreshStep.SEARCH -> R.string.settings_backup_refresh_search
                RestoreRefreshStep.REMINDERS -> R.string.settings_backup_refresh_reminders
                RestoreRefreshStep.BOOKING_REMINDERS -> R.string.settings_backup_refresh_booking
                RestoreRefreshStep.WIDGETS -> R.string.settings_backup_refresh_widgets
            })
        }.joinToString("、")
        XPeachFeedbackBanner(
            message = stringResource(
                when {
                    refresh.running -> R.string.settings_backup_refresh_running
                    refresh.commitUncertain -> R.string.settings_backup_refresh_retry_pending
                    else -> R.string.settings_backup_refresh_pending
                },
                names,
            ),
            tone = XPeachFeedbackTone.WARNING,
            modifier = Modifier.testTag("backup-refresh-status"),
        )
        if (!refresh.running) {
            CampusOutlinedButton(
                label = stringResource(R.string.settings_backup_refresh_retry),
                onClick = actions::retryRestoreRefresh,
                modifier = Modifier.fillMaxWidth().testTag("backup-refresh-retry"),
            )
        }
    } else if (showCompleted && !refresh.running) {
        Text(stringResource(R.string.settings_backup_refresh_done), style = MaterialTheme.typography.bodySmall)
    }
    if (!refresh.saved) {
        XPeachFeedbackBanner(
            message = stringResource(R.string.settings_backup_refresh_storage_error),
            tone = XPeachFeedbackTone.WARNING,
        )
    }
}

@Composable
private fun RestoreSourcePickerBlock(
    fileLabel: String?,
    hasSelectedUri: Boolean,
    passphrase: String,
    showPassphrase: Boolean,
    running: Boolean,
    inspecting: Boolean,
    onPickFile: () -> Unit,
    onPassphraseChange: (String) -> Unit,
    onTogglePassphrase: () -> Unit,
    onInspect: () -> Unit,
) {
    Text(
        text = stringResource(R.string.settings_backup_restore_intro),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    XPeachWell(
        modifier = Modifier.fillMaxWidth(),
        containerColor = XPeachTheme.elevatedWellColor,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            Text(
                text = stringResource(
                    R.string.settings_backup_restore_file_label,
                    fileLabel ?: stringResource(R.string.settings_backup_restore_file_unselected),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            CampusOutlinedButton(
                label = stringResource(
                    if (!hasSelectedUri) R.string.settings_backup_restore_choose_file else R.string.settings_backup_restore_rechoose_file,
                ),
                onClick = onPickFile,
                enabled = !running,
                leadingIcon = Icons.Rounded.FolderOpen,
                modifier = Modifier.fillMaxWidth().testTag("backup-restore-choose-file"),
            )
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                Text(
                    text = stringResource(R.string.settings_backup_restore_passphrase_label),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = onPassphraseChange,
                    placeholder = {
                        Text(
                            text = stringResource(R.string.settings_backup_restore_passphrase_label),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    enabled = !running,
                    visualTransformation = if (showPassphrase) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    singleLine = true,
                    trailingIcon = {
                        PassphraseVisibilityButton(visible = showPassphrase, onToggle = onTogglePassphrase)
                    },
                    modifier = Modifier.fillMaxWidth().testTag("backup-restore-passphrase"),
                )
            }
            CampusTonalButton(
                label = stringResource(
                    if (inspecting) R.string.settings_backup_restore_inspecting else R.string.settings_backup_restore_inspect,
                ),
                onClick = onInspect,
                enabled = hasSelectedUri && passphrase.isNotEmpty() && !running,
                modifier = Modifier.fillMaxWidth().testTag("backup-inspect"),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RestorePreviewSummaryBlock(
    plan: BackupRestorePlan,
    fileLabel: String?,
    preview: RestorePreviewSummary,
    showSourceToggle: Boolean,
    onToggleSourceEditor: () -> Unit,
) {
    XPeachWell(
        modifier = Modifier.fillMaxWidth().testTag("backup-restore-preview-summary"),
        containerColor = XPeachTheme.elevatedWellColor,
        borderColor = MaterialTheme.colorScheme.outlineVariant,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
            Text(
                text = stringResource(R.string.settings_backup_restore_preview_heading),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            if (!fileLabel.isNullOrBlank()) {
                Text(
                    text = stringResource(R.string.settings_backup_restore_file_label, fileLabel),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("backup-restore-preview-file-label"),
                )
            }
            Text(
                text = stringResource(
                    R.string.settings_backup_restore_preview_meta,
                    preview.formatVersion,
                    preview.schemaVersion,
                    preview.entryCount,
                ),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            RestorePlanCounts(plan)
            if (preview.tables.isNotEmpty()) {
                if (preview.tables.any { row ->
                        row.incomingRows > 0 && (row.table == "library_booking_plans" || row.table == "focus_sessions")
                    }) {
                    XPeachFeedbackBanner(
                        message = "备份含预约或专注运行记录。恢复会核对本机提醒。请先核对原设备的任务状态，避免在两台设备重复执行。",
                        tone = XPeachFeedbackTone.WARNING
                    )
                }
                PagedBackupRows(preview.tables, 6, "backup-tables") { table ->
                    Text(
                        text = stringResource(
                            R.string.settings_backup_restore_table_chip, backupTableLabel(table.table), table.incomingRows
                        ) + "，新增 " + table.newRows + "，不变 " + table.unchangedRows + "，冲突 " + table.conflictRows +
                            "，替换时移除 " + table.removableRowsInReplace,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            if (showSourceToggle) {
                CampusTextButton(
                    label = stringResource(R.string.settings_backup_restore_toggle_source),
                    onClick = onToggleSourceEditor,
                    modifier = Modifier.testTag("backup-restore-toggle-source"),
                )
            }
        }
    }
}

@Composable
private fun RestorePlanCounts(plan: BackupRestorePlan) {
    Text(
        text = stringResource(
            R.string.settings_backup_restore_preview_counts,
            plan.inserted, plan.updated, plan.unchanged, plan.kept, plan.removed, plan.pending, plan.resetOnly,
        ),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.testTag("backup-restore-counts"),
    )
    if (plan.resetColumns.isNotEmpty()) {
        XPeachFeedbackBanner(
            message = stringResource(R.string.settings_backup_restore_resets, localColumnLabels(plan.resetColumns)),
            tone = XPeachFeedbackTone.WARNING,
            modifier = Modifier.testTag("backup-restore-resets"),
        )
    }
    if (plan.mode == RestoreMode.REPLACE) {
        XPeachFeedbackBanner(
            message = stringResource(
                R.string.settings_backup_restore_remove_warning,
                plan.removed, plan.removedAttachments.size, plan.removedAttachments.sumOf { it.localAttachmentBytes ?: 0L },
            ),
            tone = XPeachFeedbackTone.WARNING,
            modifier = Modifier.testTag("backup-restore-removals"),
        )
    }
}

private const val ROWS_PER_PAGE = 10

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RestoreRowsBlock(
    preview: RestorePreviewSummary,
    plan: BackupRestorePlan,
    resolutions: Map<BackupRowKey, BackupConflictResolution>,
    enabled: Boolean,
    onSelect: (BackupRowKey?, BackupConflictResolution) -> Unit,
) {
    val merging = plan.mode == RestoreMode.MERGE
    val conflicts = remember(preview) { preview.conflicts.associateBy { it.key } }
    val rows = remember(preview, merging) {
        preview.rows.sortedBy {
            when (it.difference) {
                RestoreRowDifference.CONFLICT -> if (merging) 0 else 1
                RestoreRowDifference.LOCAL_ONLY -> if (merging) 1 else 0
                RestoreRowDifference.NEW -> 2
                RestoreRowDifference.SAME -> 3
            }
        }
    }
    var page by remember(preview, merging) { mutableIntStateOf(0) }
    val start = page * ROWS_PER_PAGE
    val end = minOf(start + ROWS_PER_PAGE, rows.size)
    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
        if (merging && conflicts.isNotEmpty()) {
            Text(
                text = stringResource(R.string.settings_backup_restore_conflicts_heading),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() },
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                CampusTextButton(
                    label = stringResource(R.string.settings_backup_restore_batch_keep_local),
                    onClick = { onSelect(null, BackupConflictResolution.KEEP_EXISTING) },
                    enabled = enabled,
                )
                CampusTextButton(
                    label = stringResource(R.string.settings_backup_restore_batch_use_backup),
                    onClick = { onSelect(null, BackupConflictResolution.USE_BACKUP) },
                    enabled = enabled,
                )
            }
            if (plan.pending != 0) {
                XPeachFeedbackBanner(
                    message = stringResource(R.string.settings_backup_restore_conflicts_unresolved),
                    tone = XPeachFeedbackTone.WARNING,
                )
            }
        }
        if (rows.isNotEmpty()) {
            Text(
                text = stringResource(R.string.settings_backup_restore_details, start + 1, end, rows.size),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() },
            )
        }
        if (rows.size > ROWS_PER_PAGE) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                CampusTextButton(
                    label = stringResource(R.string.settings_backup_restore_previous),
                    onClick = { page = (page - 1).coerceAtLeast(0) },
                    enabled = start > 0,
                    modifier = Modifier.testTag("backup-restore-prev"),
                )
                CampusTextButton(
                    label = stringResource(R.string.settings_backup_restore_next),
                    onClick = { page = (page + 1).coerceAtMost(rows.lastIndex / ROWS_PER_PAGE) },
                    enabled = end < rows.size,
                    modifier = Modifier.testTag("backup-restore-next"),
                )
            }
        }
        rows.subList(start, end).forEach { row ->
            val conflict = conflicts[row.key]
            RestoreRowDetails(row, plan.actions.getValue(row.key), conflict)
            if (merging && conflict != null) {
                ConflictChoiceRow(
                    selected = resolutions[row.key],
                    enabled = enabled,
                    onSelect = { onSelect(row.key, it) },
                )
            }
        }
    }
}

@Composable
private fun localColumnLabels(columns: Set<String>): String = columns.map { column ->
    stringResource(when (column) {
        "mutationToken" -> R.string.settings_backup_field_occurrence
        "lastDiagnosticMessage" -> R.string.settings_backup_field_diagnostic
        "sourcesJson" -> R.string.settings_backup_field_sources
        "fieldProvenanceJson" -> R.string.settings_backup_field_provenance
        "checkpointsJson" -> R.string.settings_backup_field_checkpoints
        "provenanceJson" -> R.string.settings_backup_field_event
        else -> R.string.settings_backup_field_generated
    })
}.distinct().joinToString("、")

@Composable
private fun RestoreRowDetails(row: RestoreRowPreview, action: RestoreRowAction, conflict: BackupRowConflict?) {
    val label = stringResource(when (action) {
        RestoreRowAction.INSERT -> R.string.settings_backup_restore_row_insert
        RestoreRowAction.UPDATE -> R.string.settings_backup_restore_row_update
        RestoreRowAction.KEEP -> R.string.settings_backup_restore_row_keep
        RestoreRowAction.PENDING -> R.string.settings_backup_restore_row_pending
        RestoreRowAction.REMOVE -> R.string.settings_backup_restore_row_remove
        RestoreRowAction.UNCHANGED -> R.string.settings_backup_restore_row_same
        RestoreRowAction.RESET_LOCAL_FIELDS -> R.string.settings_backup_restore_row_reset
    })
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.settings_backup_restore_row, label, row.key.table, shortBackupRowKey(row.key.primaryKey)),
            color = if (action == RestoreRowAction.REMOVE) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            style = MaterialTheme.typography.bodyMedium,
        )
        if (conflict != null) {
            Text(
                text = stringResource(
                    R.string.settings_backup_restore_row_conflict,
                    conflict.existingSha256.take(10), conflict.incomingSha256.take(10),
                ),
                style = MaterialTheme.typography.labelSmall,
            )
        }
        if (row.generatedColumns.isNotEmpty() &&
            (action == RestoreRowAction.UPDATE || action == RestoreRowAction.RESET_LOCAL_FIELDS)
        ) {
            Text(
                text = stringResource(R.string.settings_backup_restore_row_reset_detail, localColumnLabels(row.generatedColumns)),
                style = MaterialTheme.typography.labelSmall,
            )
        }
        row.localAttachmentBytes?.let {
            Text(stringResource(R.string.settings_backup_restore_local_attachment, it), style = MaterialTheme.typography.labelSmall)
        }
        row.incomingAttachmentBytes?.let {
            Text(stringResource(R.string.settings_backup_restore_incoming_attachment, it), style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun RestoreModeChoice(
    selected: RestoreMode,
    enabled: Boolean,
    onSelect: (RestoreMode) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
        Text(
            text = stringResource(R.string.settings_backup_restore_mode_heading),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        RestoreModeOptionRow(
            title = stringResource(R.string.settings_backup_restore_mode_merge_title),
            description = stringResource(R.string.settings_backup_restore_mode_merge_desc),
            selected = selected == RestoreMode.MERGE,
            enabled = enabled,
            onClick = { onSelect(RestoreMode.MERGE) },
            modifier = Modifier.testTag("backup-restore-mode-merge"),
        )
        RestoreModeOptionRow(
            title = stringResource(R.string.settings_backup_restore_mode_replace_title),
            description = stringResource(R.string.settings_backup_restore_mode_replace_desc),
            selected = selected == RestoreMode.REPLACE,
            enabled = enabled,
            onClick = { onSelect(RestoreMode.REPLACE) },
            modifier = Modifier.testTag("backup-restore-mode-replace"),
        )
    }
}

@Composable
private fun RestoreModeOptionRow(
    title: String,
    description: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(RadiusTokens.Well)
    val borderColor = if (selected) XPeachTheme.readablePrimary else MaterialTheme.colorScheme.outlineVariant
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
            .clip(shape)
            .background(XPeachTheme.elevatedWellColor)
            .border(BorderTokens.Subtle, borderColor, shape)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Regular),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
            Text(text = title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
            Text(text = description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ConflictChoiceRow(
    selected: BackupConflictResolution?,
    enabled: Boolean,
    onSelect: (BackupConflictResolution) -> Unit,
) {
    val stackActions = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val keepLabel = stringResource(
        if (selected == BackupConflictResolution.KEEP_EXISTING) {
            R.string.settings_backup_restore_keep_local_selected
        } else {
            R.string.settings_backup_restore_keep_local
        },
    )
    val useLabel = stringResource(
        if (selected == BackupConflictResolution.USE_BACKUP) {
            R.string.settings_backup_restore_use_backup_selected
        } else {
            R.string.settings_backup_restore_use_backup
        },
    )

    XPeachWell(modifier = Modifier.fillMaxWidth(), containerColor = XPeachTheme.elevatedWellColor) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            if (stackActions) {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                    CampusOutlinedButton(
                        label = keepLabel,
                        onClick = { onSelect(BackupConflictResolution.KEEP_EXISTING) },
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth().testTag("backup-conflict-keep"),
                    )
                    CampusOutlinedButton(
                        label = useLabel,
                        onClick = { onSelect(BackupConflictResolution.USE_BACKUP) },
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth().testTag("backup-conflict-use"),
                    )
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                    CampusOutlinedButton(
                        label = keepLabel,
                        onClick = { onSelect(BackupConflictResolution.KEEP_EXISTING) },
                        enabled = enabled,
                        modifier = Modifier.weight(1f).testTag("backup-conflict-keep"),
                    )
                    CampusOutlinedButton(
                        label = useLabel,
                        onClick = { onSelect(BackupConflictResolution.USE_BACKUP) },
                        enabled = enabled,
                        modifier = Modifier.weight(1f).testTag("backup-conflict-use"),
                    )
                }
            }
        }
    }
}

internal fun shortBackupRowKey(raw: String): String =
    if (raw.length <= 44) raw else raw.take(20) + "…" + raw.takeLast(20)
