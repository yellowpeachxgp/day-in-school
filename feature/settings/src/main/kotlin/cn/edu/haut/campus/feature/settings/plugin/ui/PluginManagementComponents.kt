package cn.edu.haut.campus.feature.settings.plugin.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaOutlinedButton as OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.plugin.state.PluginManagementPluginUi
import cn.edu.haut.campus.feature.settings.plugin.state.PluginManagementUiAction
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val UPDATE_TIME_FMT = DateTimeFormatter.ofPattern("MM-dd HH:mm").withZone(ZoneId.of("Asia/Shanghai"))

@Composable
internal fun PluginCard(
    plugin: PluginManagementPluginUi,
    busy: Boolean,
    actionsEnabled: Boolean,
    onAction: (PluginManagementUiAction) -> Unit,
    onRequestRollback: () -> Unit,
    onRequestUninstall: () -> Unit
) {
    val stackLayout = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val cardBorderColor = when {
        !plugin.signatureVerified || plugin.recentErrors.isNotEmpty() ->
            MaterialTheme.colorScheme.error.copy(alpha = AlphaTokens.DefaultCardBorder)
        plugin.pendingVersion != null ->
            XPeachTheme.onWarnContainer.copy(alpha = AlphaTokens.DefaultCardBorder)
        else ->
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = AlphaTokens.DefaultCardBorder)
    }

    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("plugin-card-" + plugin.pluginId)
            .semantics { isTraversalGroup = true },
        borderColor = cardBorderColor,
        contentPadding = PaddingValues(SpacingTokens.CardPadding)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Lg)
        ) {
            PluginCardHeader(plugin = plugin, stackLayout = stackLayout)

            PluginMetadataSection(plugin = plugin, stackLayout = stackLayout)

            if (plugin.disabledReason != null || plugin.recentErrors.isNotEmpty()) {
                PluginErrorSection(
                    disabledReason = plugin.disabledReason,
                    recentErrors = plugin.recentErrors
                )
            }

            if (plugin.pendingVersion != null) {
                PendingUpgradeCard(
                    plugin = plugin,
                    actionsEnabled = actionsEnabled,
                    onAction = onAction
                )
            }

            XPeachInsetDivider(verticalPadding = SpacingTokens.None)

            PluginPermissionsSection(
                plugin = plugin,
                actionsEnabled = actionsEnabled,
                stackLayout = stackLayout,
                onAction = onAction
            )

            PluginLifecycleActions(
                plugin = plugin,
                actionsEnabled = actionsEnabled,
                stackLayout = stackLayout,
                onAction = onAction,
                onRequestRollback = onRequestRollback,
                onRequestUninstall = onRequestUninstall
            )

            if (busy) {
                Text(
                    text = stringResource(R.string.settings_plugin_busy_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PluginCardHeader(
    plugin: PluginManagementPluginUi,
    stackLayout: Boolean
) {
    val idVersion = stringResource(
        R.string.settings_plugin_id_version_format,
        plugin.pluginId,
        plugin.activeVersion
    )
    val signatureBadge: @Composable () -> Unit = {
        ProvenanceBadge(
            kind = if (plugin.signatureVerified) ProvenanceBadgeKind.USER_REPORTED else ProvenanceBadgeKind.UNVERIFIED,
            compact = true,
            customLabel = stringResource(
                if (plugin.signatureVerified) {
                    R.string.settings_plugin_signature_verified_badge
                } else {
                    R.string.settings_plugin_signature_unverified_badge
                }
            ),
            detailHint = stringResource(
                if (plugin.signatureVerified) {
                    R.string.settings_plugin_signature_verified_detail
                } else {
                    R.string.settings_plugin_signature_unverified_detail
                },
                plugin.publisherId
            )
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
    ) {
        if (stackLayout) {
            Text(
                text = plugin.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = idVersion,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                PluginStatusPill(status = plugin.status)
                signatureBadge()
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Regular),
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                ) {
                    Text(
                        text = plugin.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = idVersion,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                PluginStatusPill(status = plugin.status)
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                signatureBadge()
            }
        }
    }
}

@Composable
private fun PluginMetadataSection(
    plugin: PluginManagementPluginUi,
    stackLayout: Boolean
) {
    val sourceBase = stringResource(
        if (plugin.signatureVerified) {
            R.string.settings_plugin_source_verified
        } else {
            R.string.settings_plugin_source_unverified
        }
    )
    val sourceText = stringResource(
        R.string.settings_plugin_source_with_format,
        sourceBase,
        plugin.schemaFormat
    )
    val slotsText = stringResource(R.string.settings_plugin_value_slots, plugin.uiSlotCount)
    val storageText = stringResource(
        R.string.settings_plugin_value_storage,
        plugin.storageFiles,
        formatBytes(plugin.storageBytes),
        plugin.cacheFiles,
        formatBytes(plugin.cacheBytes)
    )
    val updatedAtText = UPDATE_TIME_FMT.format(Instant.ofEpochMilli(plugin.updatedAtEpochMillis))

    XPeachWell(
        modifier = Modifier.fillMaxWidth(),
        containerColor = XPeachTheme.elevatedWellColor,
        borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = AlphaTokens.DefaultCardBorder),
        contentPadding = PaddingValues(SpacingTokens.WellPadding)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            PluginInfoRow(
                label = stringResource(R.string.settings_plugin_label_publisher),
                value = plugin.publisherId,
                stackLayout = stackLayout
            )
            PluginInfoRow(
                label = stringResource(R.string.settings_plugin_label_source_signature),
                value = sourceText,
                stackLayout = stackLayout
            )
            PluginInfoRow(
                label = stringResource(R.string.settings_plugin_label_slots),
                value = slotsText,
                stackLayout = stackLayout
            )
            PluginInfoRow(
                label = stringResource(R.string.settings_plugin_label_storage),
                value = storageText,
                stackLayout = stackLayout
            )
            PluginInfoRow(
                label = stringResource(R.string.settings_plugin_label_updated_at),
                value = updatedAtText,
                stackLayout = stackLayout
            )
        }
    }
}

@Composable
private fun PluginErrorSection(
    disabledReason: String?,
    recentErrors: List<String>
) {
    XPeachWell(
        modifier = Modifier.fillMaxWidth(),
        containerColor = XPeachTheme.dangerContainer,
        borderColor = MaterialTheme.colorScheme.error.copy(alpha = AlphaTokens.DefaultCardBorder),
        contentPadding = PaddingValues(SpacingTokens.WellPadding)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = XPeachTheme.onDangerContainer,
                    modifier = Modifier.size(TouchTargetTokens.IconMd)
                )
                Text(
                    text = stringResource(R.string.settings_plugin_error_section_title),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = XPeachTheme.onDangerContainer
                )
            }
            disabledReason?.let { reason ->
                Text(
                    text = stringResource(R.string.settings_plugin_disabled_reason_format, reason),
                    style = MaterialTheme.typography.bodySmall,
                    color = XPeachTheme.onDangerContainer
                )
            }
            recentErrors.forEach { error ->
                Text(
                    text = stringResource(R.string.settings_plugin_recent_error_format, error),
                    style = MaterialTheme.typography.bodySmall,
                    color = XPeachTheme.onDangerContainer
                )
            }
        }
    }
}

@Composable
private fun PluginPermissionsSection(
    plugin: PluginManagementPluginUi,
    actionsEnabled: Boolean,
    stackLayout: Boolean,
    onAction: (PluginManagementUiAction) -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
    ) {
        Text(
            text = stringResource(R.string.settings_plugin_permissions_title),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.semantics { heading() }
        )
        if (plugin.declaredPermissions.isEmpty()) {
            Text(
                text = stringResource(R.string.settings_plugin_permissions_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        plugin.declaredPermissions.forEach { permission ->
            val granted = permission in plugin.grantedPermissions
            val revokeA11y = stringResource(
                R.string.settings_plugin_action_revoke_a11y,
                plugin.name,
                permission
            )
            if (stackLayout) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    Text(
                        text = permission,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(
                            if (granted) {
                                R.string.settings_plugin_permission_granted
                            } else {
                                R.string.settings_plugin_permission_revoked
                            }
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (granted) XPeachTheme.readablePrimary else MaterialTheme.colorScheme.error
                    )
                    if (granted) {
                        CampusOutlinedButton(
                            label = stringResource(R.string.settings_plugin_action_revoke),
                            onClick = {
                                onAction(PluginManagementUiAction.RevokePermission(plugin.pluginId, permission))
                            },
                            enabled = actionsEnabled,
                            contentDescription = revokeA11y,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("revoke-" + permission)
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                    ) {
                        Text(
                            text = permission,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(
                                if (granted) {
                                    R.string.settings_plugin_permission_granted
                                } else {
                                    R.string.settings_plugin_permission_revoked
                                }
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (granted) XPeachTheme.readablePrimary else MaterialTheme.colorScheme.error
                        )
                    }
                    if (granted) {
                        CampusOutlinedButton(
                            label = stringResource(R.string.settings_plugin_action_revoke),
                            onClick = {
                                onAction(PluginManagementUiAction.RevokePermission(plugin.pluginId, permission))
                            },
                            enabled = actionsEnabled,
                            contentDescription = revokeA11y,
                            modifier = Modifier.testTag("revoke-" + permission)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PluginLifecycleActions(
    plugin: PluginManagementPluginUi,
    actionsEnabled: Boolean,
    stackLayout: Boolean,
    onAction: (PluginManagementUiAction) -> Unit,
    onRequestRollback: () -> Unit,
    onRequestUninstall: () -> Unit
) {
    val oldVersionStillEffective = plugin.status == "ENABLED" || plugin.status == "PENDING_PERMISSION_REVIEW"
    val toggleLabel = stringResource(
        if (oldVersionStillEffective) {
            R.string.settings_plugin_action_disable
        } else {
            R.string.settings_plugin_action_enable
        }
    )
    val toggleEnabled = actionsEnabled &&
        plugin.status != "LEGACY_UNVERIFIED" &&
        (oldVersionStillEffective || plugin.signatureVerified)
    val rollbackEnabled = actionsEnabled && plugin.previousVersion != null
    val dangerShape = RoundedCornerShape(
        if (XPeachTheme.isLiquidGlass) RadiusTokens.Pill else RadiusTokens.Control
    )

    val uninstallButton: @Composable (Modifier) -> Unit = { btnModifier ->
        OutlinedButton(
            onClick = onRequestUninstall,
            enabled = actionsEnabled,
            shape = dangerShape,
            border = BorderStroke(BorderTokens.Strong, MaterialTheme.colorScheme.error),
            contentPadding = PaddingValues(
                horizontal = SpacingTokens.Lg,
                vertical = SpacingTokens.ButtonVertical
            ),
            colors = ButtonDefaults.outlinedButtonColors(
                contentColor = MaterialTheme.colorScheme.error
            ),
            modifier = btnModifier
                .defaultMinSize(
                    minWidth = TouchTargetTokens.ActionButtonMinWidth,
                    minHeight = TouchTargetTokens.ActionButtonMinHeight
                )
                .testTag("uninstall-plugin")
        ) {
            Text(
                text = stringResource(R.string.settings_plugin_action_uninstall),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
    }

    if (stackLayout) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            CampusTonalButton(
                label = toggleLabel,
                onClick = {
                    onAction(PluginManagementUiAction.SetEnabled(plugin.pluginId, !oldVersionStillEffective))
                },
                enabled = toggleEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("toggle-plugin")
            )
            CampusOutlinedButton(
                label = stringResource(R.string.settings_plugin_action_rollback),
                onClick = onRequestRollback,
                enabled = rollbackEnabled,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rollback-plugin")
            )
            uninstallButton(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            CampusTonalButton(
                label = toggleLabel,
                onClick = {
                    onAction(PluginManagementUiAction.SetEnabled(plugin.pluginId, !oldVersionStillEffective))
                },
                enabled = toggleEnabled,
                modifier = Modifier
                    .weight(1f)
                    .testTag("toggle-plugin")
            )
            CampusOutlinedButton(
                label = stringResource(R.string.settings_plugin_action_rollback),
                onClick = onRequestRollback,
                enabled = rollbackEnabled,
                modifier = Modifier
                    .weight(1f)
                    .testTag("rollback-plugin")
            )
            uninstallButton(Modifier.weight(1f))
        }
    }
}

@Composable
private fun PluginInfoRow(
    label: String,
    value: String,
    stackLayout: Boolean
) {
    if (stackLayout) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Regular),
            verticalAlignment = Alignment.Top
        ) {
            Text(
                text = label,
                modifier = Modifier.padding(end = SpacingTokens.Xs),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun PluginStatusPill(status: String) {
    val label = when (status) {
        "ENABLED" -> stringResource(R.string.settings_plugin_status_enabled)
        "PENDING_PERMISSION_REVIEW" -> stringResource(R.string.settings_plugin_status_pending)
        else -> stringResource(R.string.settings_plugin_status_disabled)
    }
    val containerColor = when (status) {
        "ENABLED" -> XPeachTheme.successContainer
        "PENDING_PERMISSION_REVIEW" -> XPeachTheme.warnContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val contentColor = when (status) {
        "ENABLED" -> XPeachTheme.onSuccessContainer
        "PENDING_PERMISSION_REVIEW" -> XPeachTheme.onWarnContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = Modifier.heightIn(min = TouchTargetTokens.BadgeMinHeight),
        shape = RoundedCornerShape(RadiusTokens.Pill),
        color = containerColor,
        border = BorderStroke(
            BorderTokens.Hairline,
            contentColor.copy(alpha = AlphaTokens.DividerLight)
        )
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(
                horizontal = SpacingTokens.Md,
                vertical = SpacingTokens.Xs
            ),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
