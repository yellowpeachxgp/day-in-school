package cn.edu.haut.campus.feature.settings.plugin.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Security
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaButton as Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.plugin.state.PluginManagementPluginUi
import cn.edu.haut.campus.feature.settings.plugin.state.PluginManagementUiAction

@Composable
internal fun PendingUpgradeCard(
    plugin: PluginManagementPluginUi,
    actionsEnabled: Boolean,
    onAction: (PluginManagementUiAction) -> Unit
) {
    val pendingVersion = plugin.pendingVersion ?: return
    val pendingDigest = plugin.pendingManifestDigest
    val noneText = stringResource(R.string.settings_plugin_diff_none)
    val addedText = plugin.pendingPermissionDiff.added.joinToString("、").ifBlank { noneText }
    val restoredText = plugin.pendingPermissionDiff.restored.joinToString("、").ifBlank { noneText }
    val removedText = plugin.pendingPermissionDiff.removed.joinToString("、").ifBlank { noneText }

    XPeachWell(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("permission-diff"),
        containerColor = XPeachTheme.warnContainer,
        borderColor = XPeachTheme.onWarnContainer.copy(alpha = AlphaTokens.DefaultCardBorder),
        contentPadding = PaddingValues(SpacingTokens.WellPadding)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.Security,
                    contentDescription = null,
                    tint = XPeachTheme.onWarnContainer,
                    modifier = Modifier.size(TouchTargetTokens.IconRegular)
                )
                Text(
                    text = stringResource(
                        R.string.settings_plugin_upgrade_title,
                        plugin.activeVersion,
                        pendingVersion
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = XPeachTheme.onWarnContainer,
                    modifier = Modifier.semantics { heading() }
                )
            }
            Text(
                text = stringResource(R.string.settings_plugin_upgrade_security_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.settings_plugin_diff_added, addedText),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (plugin.pendingPermissionDiff.added.isNotEmpty()) FontWeight.SemiBold else FontWeight.Normal,
                color = if (plugin.pendingPermissionDiff.added.isNotEmpty()) {
                    XPeachTheme.onDangerContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
            Text(
                text = stringResource(R.string.settings_plugin_diff_restored, restoredText),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (plugin.pendingPermissionDiff.restored.isNotEmpty()) FontWeight.SemiBold else FontWeight.Normal,
                color = if (plugin.pendingPermissionDiff.restored.isNotEmpty()) {
                    XPeachTheme.onWarnContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )
            Text(
                text = stringResource(R.string.settings_plugin_diff_removed, removedText),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (pendingDigest != null) {
                Text(
                    text = stringResource(R.string.settings_plugin_diff_digest_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = pendingDigest,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            if (plugin.status == "DISABLED") {
                Text(
                    text = stringResource(R.string.settings_plugin_upgrade_disabled_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            CampusPrimaryButton(
                label = stringResource(R.string.settings_plugin_action_confirm_upgrade),
                onClick = {
                    if (pendingDigest != null) {
                        onAction(
                            PluginManagementUiAction.ConfirmUpgrade(
                                plugin.pluginId,
                                pendingVersion,
                                pendingDigest
                            )
                        )
                    }
                },
                enabled = actionsEnabled && plugin.status == "PENDING_PERMISSION_REVIEW" && pendingDigest != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("confirm-upgrade")
            )
        }
    }
}

@Composable
internal fun PluginRollbackConfirmDialog(
    plugin: PluginManagementPluginUi,
    actionsEnabled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val previousVersion = plugin.previousVersion ?: return
    var confirmSubmitted by remember(plugin.pluginId, previousVersion) { mutableStateOf(false) }
    val confirmGuard = remember(plugin.pluginId, previousVersion) { BooleanArray(1) }
    val scrollState = rememberScrollState()
    XPeachAlertDialog(
        modifier = Modifier.testTag("rollback-confirm-dialog"),
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.History,
                contentDescription = null,
                tint = XPeachTheme.readablePrimary
            )
        },
        title = {
            Text(
                text = stringResource(R.string.settings_plugin_dialog_rollback_title),
                modifier = Modifier.semantics { heading() }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .testTag("rollback-dialog-message-scroll")
            ) {
                Text(
                    text = stringResource(
                        R.string.settings_plugin_dialog_rollback_message,
                        plugin.name,
                        plugin.activeVersion,
                        previousVersion
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        dismissButton = {
            CampusTextButton(
                label = stringResource(R.string.settings_plugin_action_cancel),
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel-rollback-dialog")
            )
        },
        confirmButton = {
            CampusPrimaryButton(
                label = stringResource(R.string.settings_plugin_dialog_rollback_confirm),
                onClick = {
                    if (actionsEnabled && !confirmGuard[0]) {
                        confirmGuard[0] = true
                        confirmSubmitted = true
                        onConfirm()
                    }
                },
                enabled = actionsEnabled && !confirmSubmitted,
                modifier = Modifier.testTag("confirm-rollback-dialog")
            )
        }
    )
}

@Composable
internal fun PluginUninstallConfirmDialog(
    plugin: PluginManagementPluginUi,
    actionsEnabled: Boolean,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    var confirmSubmitted by remember(plugin.pluginId) { mutableStateOf(false) }
    val confirmGuard = remember(plugin.pluginId) { BooleanArray(1) }
    val scrollState = rememberScrollState()
    val dangerShape = RoundedCornerShape(
        if (XPeachTheme.isLiquidGlass) RadiusTokens.Pill else RadiusTokens.Control
    )
    XPeachAlertDialog(
        modifier = Modifier.testTag("uninstall-confirm-dialog"),
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Rounded.DeleteOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error
            )
        },
        title = {
            Text(
                text = stringResource(R.string.settings_plugin_dialog_uninstall_title),
                modifier = Modifier.semantics { heading() }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .testTag("uninstall-dialog-message-scroll")
            ) {
                Text(
                    text = stringResource(
                        R.string.settings_plugin_dialog_uninstall_message,
                        plugin.name,
                        plugin.pluginId,
                        plugin.storageFiles,
                        formatBytes(plugin.storageBytes),
                        plugin.cacheFiles,
                        formatBytes(plugin.cacheBytes)
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        dismissButton = {
            CampusTextButton(
                label = stringResource(R.string.settings_plugin_action_cancel),
                onClick = onDismiss,
                modifier = Modifier.testTag("cancel-uninstall-dialog")
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    if (actionsEnabled && !confirmGuard[0]) {
                        confirmGuard[0] = true
                        confirmSubmitted = true
                        onConfirm()
                    }
                },
                enabled = actionsEnabled && !confirmSubmitted,
                shape = dangerShape,
                contentPadding = PaddingValues(
                    horizontal = SpacingTokens.ButtonHorizontal,
                    vertical = SpacingTokens.ButtonVertical
                ),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier
                    .defaultMinSize(
                        minWidth = TouchTargetTokens.ActionButtonMinWidth,
                        minHeight = TouchTargetTokens.ActionButtonMinHeight
                    )
                    .testTag("confirm-uninstall-dialog")
            ) {
                Text(
                    text = stringResource(R.string.settings_plugin_dialog_uninstall_confirm),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    )
}

internal fun formatBytes(bytes: Long): String = when {
    bytes >= 1024 * 1024 -> (bytes / (1024.0 * 1024.0)).let { "%.1f MB".format(it) }
    bytes >= 1024 -> (bytes / 1024.0).let { "%.1f KB".format(it) }
    else -> bytes.toString() + " B"
}
