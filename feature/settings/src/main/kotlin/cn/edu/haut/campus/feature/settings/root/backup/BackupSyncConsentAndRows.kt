package cn.edu.haut.campus.feature.settings.root.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Checkbox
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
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
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.vault.sync.E2eeSyncConflictResolution
import cn.edu.haut.campus.core.vault.sync.E2eeSyncProtocol
import cn.edu.haut.campus.feature.settings.R

/** 端到端跨设备同步同意弹窗、设备行与冲突双版本决策行。 */
@Composable
internal fun E2eeSyncConsentDialog(
    sync: E2eeSyncPanelUiState,
    actions: BackupCenterUiAction,
) {
    var acknowledged by remember { mutableStateOf(false) }
    var deviceLabel by remember { mutableStateOf("") }
    var recoveryKey by remember { mutableStateOf("") }
    var showRecoveryKey by remember { mutableStateOf(false) }
    val dialog = sync.consentDialog

    XPeachAlertDialog(
        onDismissRequest = { if (!dialog.running) actions.closeSyncConsent() },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SpacingTokens.PageHorizontal),
        properties = DialogProperties(usePlatformDefaultWidth = false),
        title = {
            Text(
                text = stringResource(R.string.settings_backup_consent_title),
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
                Text(SYNC_SCOPE_NOTE, style = MaterialTheme.typography.bodySmall)
                XPeachWell(modifier = Modifier.fillMaxWidth(), containerColor = XPeachTheme.elevatedWellColor) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                        E2eeSyncProtocol.CONSENT_DOCUMENT_TEXT.split("\n").forEachIndexed { index, line ->
                            Text(
                                text = if (index == 0) line else "• " + line,
                                style = if (index == 0) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            if (index == 0) Spacer(modifier = Modifier.height(SpacingTokens.Xs))
                        }
                    }
                }

                XPeachFeedbackBanner(
                    message = stringResource(R.string.settings_backup_consent_key_warning),
                    tone = XPeachFeedbackTone.WARNING,
                )

                Row(
                    modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = TouchTargetTokens.MinInteractive),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                ) {
                    Checkbox(
                        checked = acknowledged,
                        onCheckedChange = { acknowledged = it },
                        enabled = !dialog.running,
                        modifier = Modifier.testTag("sync-consent-checkbox"),
                    )
                    Text(
                        text = stringResource(R.string.settings_backup_consent_ack_text),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                    Text(
                        text = stringResource(R.string.settings_backup_consent_device_label),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    OutlinedTextField(
                        value = deviceLabel,
                        onValueChange = { deviceLabel = it.take(80) },
                        placeholder = {
                            Text(
                                text = stringResource(R.string.settings_backup_consent_device_label),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        singleLine = true,
                        enabled = !dialog.running,
                        modifier = Modifier.fillMaxWidth().testTag("sync-device-label"),
                    )
                }

                dialog.errorMessage?.let { errorMsg ->
                    XPeachFeedbackBanner(message = errorMsg, tone = XPeachFeedbackTone.DANGER)
                }

                dialog.generatedRecoveryKey?.let { generated ->
                    XPeachWell(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = XPeachTheme.dangerContainer,
                        borderColor = XPeachTheme.onDangerContainer,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                            Text(
                                text = stringResource(R.string.settings_backup_consent_recovery_warning),
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = XPeachTheme.onDangerContainer,
                            )
                            SelectionContainer {
                                Text(
                                    text = generated,
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                    color = XPeachTheme.onDangerContainer,
                                    modifier = Modifier.fillMaxWidth().testTag("sync-generated-recovery-key"),
                                )
                            }
                        }
                    }
                }

                if (dialog.generatedRecoveryKey == null) {
                    CampusPrimaryButton(
                        label = stringResource(
                            if (dialog.running) R.string.settings_backup_consent_enabling else R.string.settings_backup_consent_create_space,
                        ),
                        onClick = { actions.enableSyncWithNewKey(deviceLabel) },
                        enabled = acknowledged && !dialog.running,
                        modifier = Modifier.fillMaxWidth().testTag("sync-enable-new-key"),
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                        Text(
                            text = stringResource(R.string.settings_backup_consent_existing_key_label),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        OutlinedTextField(
                            value = recoveryKey,
                            onValueChange = { recoveryKey = it.trim() },
                            placeholder = {
                                Text(
                                    text = stringResource(R.string.settings_backup_consent_existing_key_label),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            visualTransformation = if (showRecoveryKey) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            singleLine = true,
                            enabled = !dialog.running,
                            trailingIcon = {
                                PassphraseVisibilityButton(visible = showRecoveryKey, onToggle = { showRecoveryKey = !showRecoveryKey })
                            },
                            modifier = Modifier.fillMaxWidth().testTag("sync-recovery-key-input"),
                        )
                    }
                    CampusOutlinedButton(
                        label = stringResource(R.string.settings_backup_consent_join_space),
                        onClick = {
                            actions.enableSyncWithRecoveryKey(deviceLabel, recoveryKey)
                            recoveryKey = ""
                        },
                        enabled = acknowledged && recoveryKey.isNotBlank() && !dialog.running,
                        modifier = Modifier.fillMaxWidth().testTag("sync-enable-existing-key"),
                    )
                    Text(
                        text = stringResource(R.string.settings_backup_consent_rekey_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    CampusTextButton(
                        label = stringResource(R.string.settings_backup_consent_reset_rekey),
                        onClick = actions::resetSyncStateForRekey,
                        enabled = !dialog.running,
                        modifier = Modifier.fillMaxWidth().testTag("sync-reset-for-rekey"),
                    )
                }
            }
        },
        confirmButton = {
            CampusTextButton(
                label = stringResource(
                    if (dialog.generatedRecoveryKey == null) R.string.settings_backup_consent_cancel else R.string.settings_backup_consent_copied,
                ),
                onClick = actions::closeSyncConsent,
                enabled = !dialog.running,
            )
        },
        dismissButton = null,
    )
}

@Composable
internal fun SyncDeviceRow(
    device: E2eeSyncDeviceSummary,
    actions: BackupCenterUiAction,
    enabled: Boolean,
    stackActions: Boolean,
) {
    val displayName = (device.label ?: stringResource(R.string.settings_backup_sync_device_unnamed)) +
        if (device.currentDevice) stringResource(R.string.settings_backup_sync_device_current_suffix) else ""
    val statusLabel = when (device.status) {
        "ACTIVE" -> "有效"
        "REVOKED" -> "已撤销"
        else -> "状态待核实"
    }
    val meta = device.deviceIdShort + " · " + statusLabel + (device.lastSeenAt?.let { " · " + it } ?: "")
    val canRevoke = !device.currentDevice && device.status == "ACTIVE"

    XPeachWell(modifier = Modifier.fillMaxWidth(), containerColor = XPeachTheme.elevatedWellColor) {
        if (stackActions) {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
                    Text(text = displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                    Text(text = meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (canRevoke) {
                    CampusOutlinedButton(
                        label = stringResource(R.string.settings_backup_sync_device_revoke),
                        onClick = { actions.revokeSyncDevice(device.deviceId) },
                        enabled = enabled,
                        contentDescription = stringResource(R.string.settings_backup_sync_device_revoke_cd, displayName),
                        modifier = Modifier.fillMaxWidth().testTag("sync-revoke-device-" + device.deviceIdShort),
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
                    Text(text = displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                    Text(text = meta, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (canRevoke) {
                    CampusOutlinedButton(
                        label = stringResource(R.string.settings_backup_sync_device_revoke),
                        onClick = { actions.revokeSyncDevice(device.deviceId) },
                        enabled = enabled,
                        contentDescription = stringResource(R.string.settings_backup_sync_device_revoke_cd, displayName),
                        modifier = Modifier.testTag("sync-revoke-device-" + device.deviceIdShort),
                    )
                }
            }
        }
    }
}

@Composable
internal fun SyncConflictRow(
    conflict: E2eeSyncConflictSummary,
    actions: BackupCenterUiAction,
    enabled: Boolean,
) {
    val stackActions = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val keepLocalLabel = stringResource(R.string.settings_backup_sync_conflict_keep_local)
    val useRemoteLabel = stringResource(
        if (conflict.remoteDeletion) {
            R.string.settings_backup_sync_conflict_accept_remote_delete
        } else {
            R.string.settings_backup_sync_conflict_use_remote
        },
    )

    XPeachWell(
        modifier = Modifier.fillMaxWidth(),
        containerColor = XPeachTheme.elevatedWellColor,
        borderColor = MaterialTheme.colorScheme.outlineVariant,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
                Text(text = backupTableLabel(conflict.table) + " · " + shortBackupRowKey(conflict.rowKey), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurface)
                Text(text = conflict.reason, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                Text(text = stringResource(R.string.settings_backup_sync_conflict_local_label), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = XPeachTheme.readablePrimary)
                Text(
                    text = if (conflict.localDeletion) {
                        stringResource(R.string.settings_backup_sync_conflict_local_deleted)
                    } else {
                        conflict.localExcerpt ?: stringResource(R.string.settings_backup_sync_conflict_local_missing)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("sync-conflict-local"),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                Text(text = stringResource(R.string.settings_backup_sync_conflict_remote_label), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = XPeachTheme.readablePrimary)
                Text(
                    text = if (conflict.remoteDeletion) {
                        stringResource(R.string.settings_backup_sync_conflict_remote_deleted)
                    } else {
                        conflict.remoteExcerpt ?: stringResource(R.string.settings_backup_sync_conflict_remote_missing)
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("sync-conflict-remote"),
                )
            }
            if (stackActions) {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                    CampusOutlinedButton(
                        label = keepLocalLabel,
                        onClick = { actions.resolveSyncConflict(conflict.id, E2eeSyncConflictResolution.KEEP_LOCAL) },
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth().testTag("sync-conflict-keep-local"),
                    )
                    CampusOutlinedButton(
                        label = useRemoteLabel,
                        onClick = { actions.resolveSyncConflict(conflict.id, E2eeSyncConflictResolution.USE_REMOTE) },
                        enabled = enabled,
                        modifier = Modifier.fillMaxWidth().testTag("sync-conflict-use-remote"),
                    )
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                    CampusOutlinedButton(
                        label = keepLocalLabel,
                        onClick = { actions.resolveSyncConflict(conflict.id, E2eeSyncConflictResolution.KEEP_LOCAL) },
                        enabled = enabled,
                        modifier = Modifier.weight(1f).testTag("sync-conflict-keep-local"),
                    )
                    CampusOutlinedButton(
                        label = useRemoteLabel,
                        onClick = { actions.resolveSyncConflict(conflict.id, E2eeSyncConflictResolution.USE_REMOTE) },
                        enabled = enabled,
                        modifier = Modifier.weight(1f).testTag("sync-conflict-use-remote"),
                    )
                }
            }
        }
    }
}
