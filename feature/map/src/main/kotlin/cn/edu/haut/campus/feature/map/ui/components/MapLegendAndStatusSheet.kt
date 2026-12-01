package cn.edu.haut.campus.feature.map.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachGlassSurface
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.tokens.ElevationTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.GeoPoint
import cn.edu.haut.campus.feature.map.R
import cn.edu.haut.campus.feature.map.state.MapUiAction
import cn.edu.haut.campus.feature.map.state.MapUiState
import cn.edu.haut.campus.feature.map.ui.formatMapPinCoordinate

/**
 * 室外地图悬浮 HUD 图标控制按钮：
 * - 强制 >= 48dp × 48dp 无障碍触控热区；
 * - 表面采用 [XPeachTheme.hudSurfaceColor]（锁定不透明度下限 >= 0.62f）。
 */
@Composable
internal fun MapHudControlButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    XPeachGlassSurface(
        modifier = modifier
            .defaultMinSize(
                minWidth = TouchTargetTokens.MinInteractive,
                minHeight = TouchTargetTokens.MinInteractive
            )
            .semantics(mergeDescendants = true) {
                role = Role.Button
                this.contentDescription = contentDescription
            },
        shape = RoundedCornerShape(RadiusTokens.Control),
        containerColor = XPeachTheme.hudSurfaceColor,
        shadowElevation = ElevationTokens.HudSurface,
        onClick = onClick
    ) {
        Box(
            modifier = Modifier.defaultMinSize(
                minWidth = TouchTargetTokens.MinInteractive,
                minHeight = TouchTargetTokens.MinInteractive
            ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(SizeTokens.IconLg)
            )
        }
    }
}

/**
 * 将室外地图隐式状态与外部 [stateOverride] 统一归口为 [CampusViewState]，
 * 用于不改动 `MapUiState` 的前提下完整支持阶段 N 10 态矩阵展示。
 */
@Composable
internal fun resolveOutdoorMapBannerState(
    state: MapUiState,
    stateOverride: CampusViewState?,
    onAction: (MapUiAction) -> Unit
): CampusViewState? {
    if (stateOverride != null) return stateOverride
    if (state.isFullScreenMap && !state.hasLocationPermission) {
        return CampusViewState.NeedsPermission(
            title = stringResource(R.string.cis_map_needs_permission_title),
            description = stringResource(R.string.cis_map_needs_permission_desc),
            permissionSummary = stringResource(R.string.cis_map_needs_permission_summary),
            primaryAction = CampusStateAction(
                label = stringResource(R.string.cis_map_action_grant_location),
                onClick = { onAction(MapUiAction.FollowUser) }
            )
        )
    }
    return null
}

/**
 * 自定义校区 JSON 导入/分享弹窗。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MapZoneImportExportDialog(
    state: MapUiState,
    onAction: (MapUiAction) -> Unit
) {
    val currentExportJson = state.zoneAdaptationExportJson
    XPeachAlertDialog(
        onDismissRequest = { onAction(MapUiAction.SetZoneImportExportVisible(false)) },
        title = {
            Text(
                text = stringResource(R.string.cis_map_zone_import_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                Text(
                    text = stringResource(R.string.cis_map_zone_import_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = state.zoneAdaptationJsonInput.ifBlank { currentExportJson },
                    onValueChange = { onAction(MapUiAction.UpdateZoneAdaptationJsonInput(it)) },
                    label = { Text(stringResource(R.string.cis_map_zone_import_field_label)) },
                    minLines = 6,
                    maxLines = 10,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )
                state.zoneAdaptationFeedback?.let { feedback ->
                    Text(
                        text = feedback,
                        style = MaterialTheme.typography.labelSmall,
                        color = XPeachTheme.readablePrimary
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    CampusOutlinedButton(
                        label = stringResource(R.string.cis_map_action_copy_config),
                        onClick = { onAction(MapUiAction.CopyZoneAdaptationJson) }
                    )
                    if (state.customZones.isNotEmpty()) {
                        CampusTextButton(
                            label = stringResource(R.string.cis_map_action_clear),
                            onClick = { onAction(MapUiAction.ClearCustomZones) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            CampusPrimaryButton(
                label = stringResource(R.string.cis_map_action_import),
                onClick = { onAction(MapUiAction.ImportZoneAdaptationJson) }
            )
        },
        dismissButton = {
            CampusTextButton(
                label = stringResource(R.string.cis_map_action_close),
                onClick = { onAction(MapUiAction.SetZoneImportExportVisible(false)) }
            )
        }
    )
}

/**
 * 自定义校区地标/建筑落点命名弹窗。
 */
@Composable
internal fun MapPendingPinDialog(
    point: GeoPoint,
    pendingPinName: String,
    onAction: (MapUiAction) -> Unit
) {
    XPeachAlertDialog(
        onDismissRequest = { onAction(MapUiAction.SetPendingPinPoint(null)) },
        title = {
            Text(
                text = stringResource(R.string.cis_map_pin_dialog_title),
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                Text(
                    text = formatMapPinCoordinate(point),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = pendingPinName,
                    onValueChange = { onAction(MapUiAction.UpdatePendingPinName(it)) },
                    label = { Text(stringResource(R.string.cis_map_pin_dialog_field_label)) },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            CampusPrimaryButton(
                label = stringResource(R.string.cis_map_action_add),
                onClick = { onAction(MapUiAction.ConfirmPendingPin) }
            )
        },
        dismissButton = {
            CampusTextButton(
                label = stringResource(R.string.cis_map_action_cancel),
                onClick = { onAction(MapUiAction.SetPendingPinPoint(null)) }
            )
        }
    )
}
