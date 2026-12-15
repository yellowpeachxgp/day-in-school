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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import java.security.MessageDigest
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
import cn.edu.haut.campus.core.vault.BackupRowConflict
import cn.edu.haut.campus.core.vault.BackupRowKey
import cn.edu.haut.campus.core.vault.RestoreMode
import cn.edu.haut.campus.feature.settings.R

/** 候选备份来源令牌：仅保存文件选择序号、URI 标识与口令不可逆摘要，绝不留存明文口令。 */
private data class RestoreSourceToken(
    val fileSelectionSeq: Int = 0,
    val uriIdentity: String? = null,
    val passphraseDigestHex: String = "",
)

private data class RestorePreviewSnapshot(
    val fileLabel: String?,
    val preview: RestorePreviewSummary,
)

private fun passphraseTokenDigest(passphrase: String): String {
    if (passphrase.isEmpty()) return ""
    val bytes = passphrase.toByteArray(Charsets.UTF_8)
    return try {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        digest.take(8).joinToString("") { "%02x".format(it) }
    } finally {
        bytes.fill(0)
    }
}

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
    var fileSelectionSeq by remember { mutableIntStateOf(0) }
    var inspectedSourceToken by remember { mutableStateOf(RestoreSourceToken()) }
    var pendingInspectToken by remember { mutableStateOf<RestoreSourceToken?>(null) }
    var previousPreviewSnapshot by remember { mutableStateOf<RestorePreviewSnapshot?>(null) }
    var sawInspectInFlight by remember { mutableStateOf(false) }

    val openLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            selectedUri = uri
            fileSelectionSeq += 1
        }
    }
    LaunchedEffect(state.restoreWizard.visible) {
        if (!state.restoreWizard.visible) {
            selectedUri = null
            passphrase = ""
            showPassphrase = false
            showSourceEditorInPreview = false
            fileSelectionSeq = 0
            inspectedSourceToken = RestoreSourceToken()
            pendingInspectToken = null
            previousPreviewSnapshot = null
            sawInspectInFlight = false
        }
    }

    val wizard = state.restoreWizard
    val preview = wizard.preview
    val selectedSourceToken = RestoreSourceToken(
        fileSelectionSeq = fileSelectionSeq,
        uriIdentity = selectedUri?.toString(),
        passphraseDigestHex = passphraseTokenDigest(passphrase),
    )

    LaunchedEffect(
        wizard.running,
        preview,
        wizard.fileLabel,
        wizard.errorMessage,
        pendingInspectToken,
    ) {
        val pending = pendingInspectToken ?: return@LaunchedEffect
        if (wizard.running || preview == null) {
            sawInspectInFlight = true
        }
        val currentSnapshot = preview?.let { RestorePreviewSnapshot(wizard.fileLabel, it) }
        val previewUpdated = currentSnapshot != null &&
            (sawInspectInFlight || currentSnapshot != previousPreviewSnapshot)
        when {
            !wizard.running && previewUpdated -> {
                inspectedSourceToken = pending
                pendingInspectToken = null
                previousPreviewSnapshot = null
                sawInspectInFlight = false
            }
            !wizard.running && preview == null && wizard.errorMessage != null -> {
                pendingInspectToken = null
                previousPreviewSnapshot = null
                sawInspectInFlight = false
            }
        }
    }

    val sourceRequiresRecheck = preview != null &&
        (selectedSourceToken != inspectedSourceToken || pendingInspectToken != null)
    val allConflictsResolved = preview?.conflicts?.all { it.key in wizard.resolutions } != false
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
    val canRunRestore = preview != null &&
        !wizard.running &&
        !sourceRequiresRecheck &&
        (wizard.mode == RestoreMode.REPLACE || allConflictsResolved)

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

                if (preview == null || showSourceEditorInPreview) {
                    RestoreSourcePickerBlock(
                        fileLabel = selectedUri?.lastPathSegment ?: wizard.fileLabel,
                        hasSelectedUri = selectedUri != null,
                        passphrase = passphrase,
                        showPassphrase = showPassphrase,
                        running = wizard.running,
                        inspecting = wizard.running && preview == null,
                        onPickFile = { openLauncher.launch(arrayOf("application/octet-stream", "application/zip")) },
                        onPassphraseChange = { passphrase = it },
                        onTogglePassphrase = { showPassphrase = !showPassphrase },
                        onInspect = {
                            val uri = selectedUri
                            if (uri != null) {
                                val targetToken = RestoreSourceToken(
                                    fileSelectionSeq = fileSelectionSeq,
                                    uriIdentity = uri.toString(),
                                    passphraseDigestHex = "",
                                )
                                previousPreviewSnapshot = preview?.let { RestorePreviewSnapshot(wizard.fileLabel, it) }
                                sawInspectInFlight = false
                                pendingInspectToken = targetToken
                                showSourceEditorInPreview = false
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
                }

                if (preview != null) {
                    RestorePreviewSummaryBlock(
                        fileLabel = wizard.fileLabel,
                        preview = preview,
                        showSourceToggle = !showSourceEditorInPreview,
                        onToggleSourceEditor = { showSourceEditorInPreview = !showSourceEditorInPreview },
                    )
                    Text("恢复目标 · " + state.identityLabel)
                    RestoreModeChoice(
                        selected = wizard.mode,
                        enabled = !wizard.running,
                        onSelect = actions::setRestoreMode,
                    )
                    if (preview.conflicts.isNotEmpty()) {
                        RestoreConflictsBlock(
                            preview = preview,
                            resolutions = wizard.resolutions,
                            allConflictsResolved = allConflictsResolved,
                            enabled = !wizard.running,
                            onSelect = actions::setConflictResolution,
                        )
                    }
                }
            }
        },
        confirmButton = {
            if (stackActions) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                ) {
                    CampusPrimaryButton(
                        label = runLabel,
                        onClick = actions::restoreBackup,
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
                    onClick = actions::restoreBackup,
                    enabled = canRunRestore,
                    modifier = Modifier.testTag("backup-restore-run"),
                )
            }
        },
        dismissButton = if (stackActions) null else {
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
            Text(
                text = stringResource(
                    R.string.settings_backup_restore_preview_counts,
                    preview.insertCount,
                    preview.unchangedCount,
                    preview.removableCount,
                    preview.conflicts.size,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RestoreConflictsBlock(
    preview: RestorePreviewSummary,
    resolutions: Map<BackupRowKey, BackupConflictResolution>,
    allConflictsResolved: Boolean,
    enabled: Boolean,
    onSelect: (BackupRowKey, BackupConflictResolution) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
        Text(
            text = stringResource(R.string.settings_backup_restore_conflicts_heading),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() },
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
        ) {
            CampusTextButton(
                label = stringResource(R.string.settings_backup_restore_batch_keep_local),
                onClick = { preview.conflicts.forEach { onSelect(it.key, BackupConflictResolution.KEEP_EXISTING) } },
                enabled = enabled,
            )
            CampusTextButton(
                label = stringResource(R.string.settings_backup_restore_batch_use_backup),
                onClick = { preview.conflicts.forEach { onSelect(it.key, BackupConflictResolution.USE_BACKUP) } },
                enabled = enabled,
            )
        }
        preview.conflicts.take(20).forEach { conflict ->
            ConflictChoiceRow(
                conflict = conflict,
                selected = resolutions[conflict.key],
                enabled = enabled,
                onSelect = { onSelect(conflict.key, it) },
            )
        }
        if (preview.conflicts.size > 20) {
            Text(
                text = stringResource(R.string.settings_backup_restore_conflicts_overflow, preview.conflicts.size - 20),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (!allConflictsResolved) {
            XPeachFeedbackBanner(
                message = stringResource(R.string.settings_backup_restore_conflicts_unresolved),
                tone = XPeachFeedbackTone.WARNING,
            )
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
    conflict: BackupRowConflict,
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
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
                Text(text = conflict.key.table, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Text(text = shortBackupRowKey(conflict.key.primaryKey), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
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
