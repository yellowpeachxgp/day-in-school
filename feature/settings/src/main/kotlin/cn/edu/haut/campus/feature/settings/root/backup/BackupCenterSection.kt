package cn.edu.haut.campus.feature.settings.root.backup

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackBanner
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackTone
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachSectionHeader
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateBanner
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

/** 备份中心区块：提供本地加密备份导出/恢复向导与 UCR-003 优雅降级的端到端同步面板。 */
@Composable
fun BackupCenterSection(
    state: BackupCenterUiState,
    actions: BackupCenterUiAction,
    modifier: Modifier = Modifier,
) {
    val stackActions = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val exportLabel = stringResource(R.string.settings_backup_action_export)
    val restoreLabel = stringResource(R.string.settings_backup_action_restore)
    val exportCd = stringResource(R.string.settings_backup_action_export_cd)
    val restoreCd = stringResource(R.string.settings_backup_action_restore_cd)

    XPeachCard(
        modifier = modifier.fillMaxWidth().semantics { isTraversalGroup = true },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            XPeachSectionHeader(
                title = stringResource(R.string.settings_backup_title),
                subtitle = stringResource(R.string.settings_backup_subtitle),
                trailing = {
                    XPeachStatusBadge(
                        text = stringResource(R.string.settings_backup_badge_encrypted),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = XPeachTheme.readablePrimary,
                    )
                },
            )
            BackupSecurityNoticeWell()
            BackupMatrixStatusView(state.matrix)
            if (!state.restoreWizard.visible) RestoreRefreshBlock(state.restoreRefresh, actions)

            if (stackActions) {
                Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                    CampusPrimaryButton(
                        label = exportLabel,
                        onClick = actions::openExportWizard,
                        enabled = state.serviceAvailable,
                        leadingIcon = Icons.Rounded.FileUpload,
                        contentDescription = exportCd,
                        modifier = Modifier.fillMaxWidth().testTag("backup-open-export"),
                    )
                    CampusOutlinedButton(
                        label = restoreLabel,
                        onClick = actions::openRestoreWizard,
                        enabled = state.serviceAvailable,
                        leadingIcon = Icons.Rounded.Restore,
                        contentDescription = restoreCd,
                        modifier = Modifier.fillMaxWidth().testTag("backup-open-restore"),
                    )
                }
            } else {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                    CampusPrimaryButton(
                        label = exportLabel,
                        onClick = actions::openExportWizard,
                        enabled = state.serviceAvailable,
                        leadingIcon = Icons.Rounded.FileUpload,
                        contentDescription = exportCd,
                        modifier = Modifier.weight(1f).testTag("backup-open-export"),
                    )
                    CampusOutlinedButton(
                        label = restoreLabel,
                        onClick = actions::openRestoreWizard,
                        enabled = state.serviceAvailable,
                        leadingIcon = Icons.Rounded.Restore,
                        contentDescription = restoreCd,
                        modifier = Modifier.weight(1f).testTag("backup-open-restore"),
                    )
                }
            }

            XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)

            E2eeSyncPanel(sync = state.sync, actions = actions, stackActions = stackActions)
        }
    }

    if (state.exportWizard.visible) {
        ExportWizardDialog(state = state, actions = actions)
    }
    if (state.restoreWizard.visible) {
        RestoreWizardDialog(state = state, actions = actions)
    }
}

@Composable
private fun BackupMatrixStatusView(matrix: SettingsUiMatrix) {
    val viewState = matrix.toBackupCampusViewState()
    if (viewState is CampusViewState.Content) return
    Box(modifier = Modifier.fillMaxWidth().testTag("backup-matrix-banner")) {
        CampusStateBanner(state = viewState)
    }
}

@Composable
private fun SettingsUiMatrix.toBackupCampusViewState(): CampusViewState = when (status) {
    SettingsUiMatrix.Status.LOADING -> CampusViewState.Loading(
        title = stringResource(R.string.settings_backup_matrix_loading_title),
        description = message ?: stringResource(R.string.settings_backup_matrix_loading_desc),
    )
    SettingsUiMatrix.Status.EMPTY -> CampusViewState.Empty(
        title = stringResource(R.string.settings_backup_matrix_empty_title),
        description = message ?: stringResource(R.string.settings_backup_matrix_empty_desc),
    )
    SettingsUiMatrix.Status.CONTENT -> CampusViewState.Content
    SettingsUiMatrix.Status.PARTIAL -> CampusViewState.Partial(
        title = stringResource(R.string.settings_backup_matrix_partial_title),
        description = message ?: stringResource(R.string.settings_backup_matrix_partial_desc),
        provenanceKind = ProvenanceBadgeKind.DERIVED,
    )
    SettingsUiMatrix.Status.STALE -> CampusViewState.Stale(
        title = stringResource(R.string.settings_backup_matrix_stale_title),
        description = message ?: stringResource(R.string.settings_backup_matrix_stale_desc),
    )
    SettingsUiMatrix.Status.ERROR -> CampusViewState.Error(
        title = stringResource(R.string.settings_backup_matrix_error_title),
        description = message ?: stringResource(R.string.settings_backup_matrix_error_desc),
        retryable = retryable,
    )
    SettingsUiMatrix.Status.NEEDS_PERMISSION -> CampusViewState.NeedsPermission(
        title = stringResource(R.string.settings_backup_matrix_permission_title),
        description = message ?: stringResource(R.string.settings_backup_matrix_permission_desc),
        permissionSummary = stringResource(R.string.settings_backup_matrix_permission_summary),
    )
    SettingsUiMatrix.Status.NEEDS_LOGIN -> CampusViewState.NeedsLogin(
        title = stringResource(R.string.settings_backup_matrix_login_title),
        description = message ?: stringResource(R.string.settings_backup_matrix_login_desc),
    )
    SettingsUiMatrix.Status.OFFLINE -> CampusViewState.Offline(
        title = stringResource(R.string.settings_backup_matrix_offline_title),
        description = message ?: stringResource(R.string.settings_backup_matrix_offline_desc),
        hasCachedContent = true,
    )
    SettingsUiMatrix.Status.UNSUPPORTED -> CampusViewState.Unsupported(
        title = stringResource(R.string.settings_backup_matrix_unsupported_title),
        description = message ?: stringResource(R.string.settings_backup_matrix_unsupported_desc),
        capabilityState = CapabilityState.UNSUPPORTED,
    )
}

@Composable
private fun E2eeSyncPanel(
    sync: E2eeSyncPanelUiState,
    actions: BackupCenterUiAction,
    stackActions: Boolean,
) {
    val isUnsupported = sync.matrix.status == SettingsUiMatrix.Status.UNSUPPORTED || !sync.serviceAvailable

    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
        XPeachSectionHeader(
            title = stringResource(R.string.settings_backup_sync_title),
            subtitle = stringResource(R.string.settings_backup_sync_subtitle),
        )

        if (sync.stopping) {
            Text("已请求取消本机同步任务，正在确认停用和云端撤回结果…", modifier = Modifier.testTag("sync-stop-progress"))
        } else {
            sync.stopReceipt?.let { receipt ->
                Text(receipt.description, modifier = Modifier.testTag("sync-stop-receipt"))
                if (!receipt.deviceRevoked || !receipt.consentWithdrawn) {
                    Text("联网后请在云账号核对授权与设备。本机状态不代表云端已删除数据。",
                        style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        val retryStop = sync.localStateUnknown || sync.stopReceipt?.localStopped == false
        if (isUnsupported) {
            val unsupportedTitle = stringResource(R.string.settings_backup_sync_unsupported_title)
            val unsupportedDescription = sync.lastErrorMessage
                ?.takeIf { it.isNotBlank() && it != unsupportedTitle }
                ?: stringResource(R.string.settings_backup_sync_unsupported_desc)
            Box(modifier = Modifier.fillMaxWidth().testTag("sync-matrix-banner")) {
                CampusStateView(
                    state = CampusViewState.Unsupported(
                        title = unsupportedTitle,
                        description = unsupportedDescription,
                        capabilityState = CapabilityState.UNSUPPORTED,
                    ),
                    compact = true,
                )
            }
            Text(
                text = stringResource(R.string.settings_backup_sync_status_unavailable),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("sync-status-text"),
            )
            if (sync.enabled || retryStop) StopSyncButton(sync, actions)
            return@Column
        }
        if (retryStop) {
            StopSyncButton(sync, actions)
            return@Column
        }

        if (sync.matrix.status != SettingsUiMatrix.Status.EMPTY || sync.enabled) {
            SyncMatrixStatusView(matrix = sync.matrix, lastErrorMessage = sync.lastErrorMessage)
        }

        val statusSummary = if (sync.enabled) {
            buildString {
                append(stringResource(R.string.settings_backup_sync_status_enabled))
                sync.deviceIdShort?.let { append(stringResource(R.string.settings_backup_sync_status_device_segment, it)) }
                sync.syncSpaceIdShort?.let { append(stringResource(R.string.settings_backup_sync_status_space_segment, it)) }
            }
        } else {
            stringResource(R.string.settings_backup_sync_status_disabled)
        }

        XPeachWell(
            modifier = Modifier.fillMaxWidth(),
            containerColor = XPeachTheme.elevatedWellColor,
            contentPadding = PaddingValues(horizontal = SpacingTokens.Lg, vertical = SpacingTokens.Md),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                Text(
                    text = statusSummary,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.testTag("sync-status-text"),
                )
                if (sync.enabled) {
                    sync.lastRunSummary?.let { summary ->
                        Text(
                            text = stringResource(R.string.settings_backup_sync_last_run, summary),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (sync.pendingWriteCount > 0) {
                    Text(
                        text = stringResource(R.string.settings_backup_sync_pending_writes, sync.pendingWriteCount),
                        style = MaterialTheme.typography.labelSmall,
                        color = XPeachTheme.onWarnContainer,
                    )
                }
            }
        }

        if (sync.lastErrorMessage != null && sync.matrix.status != SettingsUiMatrix.Status.ERROR) {
            XPeachFeedbackBanner(message = sync.lastErrorMessage, tone = XPeachFeedbackTone.DANGER)
        }

        SyncPanelActions(sync = sync, actions = actions, stackActions = stackActions)

        if (sync.devices.isNotEmpty()) {
            XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)
            Text(
                text = stringResource(R.string.settings_backup_sync_devices_heading),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            sync.devices.take(4).forEach { device ->
                SyncDeviceRow(device = device, actions = actions, enabled = !sync.running, stackActions = stackActions)
            }
            if (sync.devices.size > 4) {
                Text(
                    text = stringResource(R.string.settings_backup_sync_devices_overflow, sync.devices.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (sync.enabled && sync.conflicts.isNotEmpty()) {
            XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)
            Text(
                text = stringResource(R.string.settings_backup_sync_conflicts_heading),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.semantics { heading() },
            )
            sync.conflicts.take(3).forEach { conflict ->
                SyncConflictRow(conflict = conflict, actions = actions, enabled = !sync.running)
            }
            if (sync.conflicts.size > 3) {
                Text(
                    text = stringResource(R.string.settings_backup_sync_conflicts_overflow, sync.conflicts.size - 3),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (sync.consentDialog.visible && (!isUnsupported || sync.consentDialog.generatedRecoveryKey != null)) {
        E2eeSyncConsentDialog(sync = sync, actions = actions)
    }
}

@Composable
private fun StopSyncButton(sync: E2eeSyncPanelUiState, actions: BackupCenterUiAction) {
    CampusOutlinedButton(
        label = stringResource(R.string.settings_backup_sync_disable),
        onClick = actions::disableSync,
        enabled = !sync.stopping,
        modifier = Modifier.fillMaxWidth().testTag("sync-disable")
    )
}

@Composable
private fun SyncPanelActions(
    sync: E2eeSyncPanelUiState,
    actions: BackupCenterUiAction,
    stackActions: Boolean,
) {
    if (!sync.enabled) {
        CampusTonalButton(
            label = stringResource(R.string.settings_backup_sync_open_consent),
            onClick = actions::openSyncConsent,
            enabled = sync.serviceAvailable && !sync.running,
            leadingIcon = Icons.Rounded.CloudSync,
            modifier = Modifier.fillMaxWidth().testTag("sync-open-consent"),
        )
        return
    }
    val runNowLabel = stringResource(
        if (sync.running) R.string.settings_backup_sync_running_button else R.string.settings_backup_sync_run_now,
    )
    if (stackActions) {
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            CampusTonalButton(
                label = runNowLabel,
                onClick = actions::runSyncNow,
                enabled = !sync.running,
                leadingIcon = Icons.Rounded.CloudSync,
                modifier = Modifier.fillMaxWidth().testTag("sync-run-now"),
            )
            StopSyncButton(sync, actions)
        }
    } else {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            CampusTonalButton(
                label = runNowLabel,
                onClick = actions::runSyncNow,
                enabled = !sync.running,
                modifier = Modifier.weight(1f).testTag("sync-run-now"),
            )
            Box(Modifier.weight(1f)) { StopSyncButton(sync, actions) }
        }
    }
}

@Composable
private fun SyncMatrixStatusView(
    matrix: SettingsUiMatrix,
    lastErrorMessage: String?,
) {
    val viewState: CampusViewState = when (matrix.status) {
        SettingsUiMatrix.Status.LOADING -> CampusViewState.Loading(
            title = stringResource(R.string.settings_backup_sync_matrix_loading_title),
            description = stringResource(R.string.settings_backup_sync_matrix_loading_desc),
        )
        SettingsUiMatrix.Status.EMPTY -> CampusViewState.Empty(
            title = stringResource(R.string.settings_backup_sync_matrix_empty_title),
            description = stringResource(R.string.settings_backup_sync_matrix_empty_desc),
        )
        SettingsUiMatrix.Status.CONTENT -> CampusViewState.Content
        SettingsUiMatrix.Status.PARTIAL -> CampusViewState.Partial(
            title = stringResource(R.string.settings_backup_sync_matrix_partial_title),
            description = stringResource(R.string.settings_backup_sync_matrix_partial_desc),
            provenanceKind = ProvenanceBadgeKind.DERIVED,
        )
        SettingsUiMatrix.Status.STALE -> CampusViewState.Stale(
            title = stringResource(R.string.settings_backup_sync_matrix_stale_title),
            description = stringResource(R.string.settings_backup_sync_matrix_stale_desc),
        )
        SettingsUiMatrix.Status.ERROR -> CampusViewState.Error(
            title = stringResource(R.string.settings_backup_sync_matrix_error_title),
            description = matrix.message ?: lastErrorMessage ?: stringResource(R.string.settings_backup_sync_matrix_error_desc),
            retryable = matrix.retryable,
        )
        SettingsUiMatrix.Status.NEEDS_PERMISSION -> CampusViewState.NeedsPermission(
            title = stringResource(R.string.settings_backup_sync_matrix_permission_title),
            description = stringResource(R.string.settings_backup_sync_matrix_permission_desc),
        )
        SettingsUiMatrix.Status.NEEDS_LOGIN -> CampusViewState.NeedsLogin(
            title = stringResource(R.string.settings_backup_sync_matrix_login_title),
            description = stringResource(R.string.settings_backup_sync_matrix_login_desc),
        )
        SettingsUiMatrix.Status.OFFLINE -> CampusViewState.Offline(
            title = stringResource(R.string.settings_backup_sync_matrix_offline_title),
            description = stringResource(R.string.settings_backup_sync_matrix_offline_desc),
            hasCachedContent = true,
        )
        SettingsUiMatrix.Status.UNSUPPORTED -> {
            val unsupportedTitle = stringResource(R.string.settings_backup_sync_unsupported_title)
            CampusViewState.Unsupported(
                title = unsupportedTitle,
                description = lastErrorMessage
                    ?.takeIf { it.isNotBlank() && it != unsupportedTitle }
                    ?: stringResource(R.string.settings_backup_sync_unsupported_desc),
                capabilityState = CapabilityState.UNSUPPORTED,
            )
        }
    }
    if (viewState is CampusViewState.Content) return
    Box(modifier = Modifier.fillMaxWidth().testTag("sync-matrix-banner")) {
        CampusStateBanner(state = viewState)
    }
}
