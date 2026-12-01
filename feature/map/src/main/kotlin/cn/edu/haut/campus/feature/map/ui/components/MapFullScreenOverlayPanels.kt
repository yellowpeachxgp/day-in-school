package cn.edu.haut.campus.feature.map.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachGlassSurface
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.ElevationTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.ReducedAnimatedVisibility
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.domain.ClassroomBuildingResolver
import cn.edu.haut.campus.core.model.BuildingMatchStatus
import cn.edu.haut.campus.core.model.CampusCategory
import cn.edu.haut.campus.feature.map.R
import cn.edu.haut.campus.feature.map.state.MapUiAction
import cn.edu.haut.campus.feature.map.state.MapUiState

/**
 * 全屏室外地图顶部悬浮子面板集合：搜索下拉面板、自定义校区绘制条、模糊/未知教室人工确认条。
 *
 * 全部采用 [XPeachGlassSurface] + [XPeachTheme.hudSurfaceColor]，保障在任意底图/壁纸下对比度稳定。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MapFullScreenOverlayPanels(
    state: MapUiState,
    onAction: (MapUiAction) -> Unit
) {
    // 1. 搜索结果下拉面板
    ReducedAnimatedVisibility(
        visible = state.searchQuery.isNotBlank() && state.officialSearchResults.isNotEmpty(),
        label = "mapSearchDropdownVisibility"
    ) {
        XPeachGlassSurface(
            shape = RoundedCornerShape(RadiusTokens.Card),
            containerColor = XPeachTheme.hudSurfaceColor,
            shadowElevation = ElevationTokens.HudSurface,
            contentPadding = PaddingValues(SpacingTokens.Regular),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.cis_map_search_results_title),
                        style = MaterialTheme.typography.labelSmall,
                        color = XPeachTheme.readablePrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(
                            R.string.cis_map_search_results_count,
                            state.officialSearchResults.size
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(SpacingTokens.Sm))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    for (item in state.officialSearchResults.take(10)) {
                        Surface(
                            shape = RoundedCornerShape(RadiusTokens.Control),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                            modifier = Modifier
                                .defaultMinSize(
                                    minWidth = TouchTargetTokens.MinInteractive,
                                    minHeight = TouchTargetTokens.MinInteractive
                                )
                                .clickable(role = Role.Button) {
                                    onAction(MapUiAction.SelectGisSearchResult(item, item.isIndoorRoom))
                                }
                        ) {
                            Column(
                                modifier = Modifier.padding(
                                    horizontal = SpacingTokens.Regular,
                                    vertical = SpacingTokens.Sm
                                ),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                                ) {
                                    Text(
                                        text = item.name,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        softWrap = false
                                    )
                                    item.floorLabel?.let { floorLabel ->
                                        Text(
                                            text = floorLabel,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = XPeachTheme.readablePrimary,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                                Text(
                                    text = item.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // 2. 自定义校区边界绘制控制条
    if (state.isDrawingZoneMode) {
        XPeachGlassSurface(
            shape = RoundedCornerShape(RadiusTokens.Card),
            containerColor = XPeachTheme.hudSurfaceColor,
            shadowElevation = ElevationTokens.HudSurface,
            contentPadding = PaddingValues(SpacingTokens.Lg),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = stringResource(
                        R.string.cis_map_zone_draw_title,
                        state.drawingZoneVertices.size,
                        state.drawingZoneBuildings.size
                    ),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = stringResource(R.string.cis_map_zone_draw_hint),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(SpacingTokens.Sm))
                OutlinedTextField(
                    value = state.drawingZoneName,
                    onValueChange = { onAction(MapUiAction.UpdateDrawingZoneName(it)) },
                    placeholder = { Text(stringResource(R.string.cis_map_zone_name_placeholder)) },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(SpacingTokens.Sm))
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    CampusOutlinedButton(
                        label = stringResource(R.string.cis_map_action_add_building),
                        onClick = { onAction(MapUiAction.AddPendingPinAtCenter) }
                    )
                    CampusOutlinedButton(
                        label = stringResource(R.string.cis_map_action_undo),
                        enabled = state.drawingZoneVertices.isNotEmpty(),
                        onClick = { onAction(MapUiAction.UndoDrawingZoneVertex) }
                    )
                    CampusPrimaryButton(
                        label = stringResource(R.string.cis_map_action_save),
                        enabled = state.drawingZoneVertices.size >= 3,
                        onClick = { onAction(MapUiAction.SaveCustomZone) }
                    )
                }
            }
        }
    }

    // 3. 模糊/未知教室人工纠正条
    val resolution = state.resolution
    if (resolution != null && resolution.status != BuildingMatchStatus.EXACT_VERIFIED) {
        val approxTarget = resolution.building
        val manualOptions = remember(resolution, state.campusBuildings, state.detectedCampus.campusId) {
            ClassroomBuildingResolver.buildManualConfirmationOptions(
                resolution = resolution,
                buildings = state.campusBuildings,
                campusContext = state.detectedCampus.campusId
            )
        }
        XPeachGlassSurface(
            shape = RoundedCornerShape(RadiusTokens.Card),
            containerColor = XPeachTheme.hudSurfaceColor,
            shadowElevation = ElevationTokens.HudSurface,
            contentPadding = PaddingValues(SpacingTokens.Regular),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    ProvenanceBadge(kind = ProvenanceBadgeKind.ESTIMATED, compact = true)
                    Text(
                        text = if (approxTarget != null) {
                            stringResource(R.string.cis_map_unresolved_with_target, approxTarget.name)
                        } else {
                            stringResource(R.string.cis_map_unresolved_no_target)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.cis_map_confirm_building_prefix),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                        softWrap = false
                    )
                    for (candidate in manualOptions.orderedChoices) {
                        val isDormZone = candidate.category == CampusCategory.DORMITORY
                        val isRecommended = candidate.id in manualOptions.recommendedIds
                        val pillLabel = when {
                            isDormZone -> "${candidate.shortName}(片区近似)"
                            isRecommended -> "推荐·${candidate.shortName}"
                            else -> candidate.shortName
                        }
                        XPeachFilterPill(
                            label = pillLabel,
                            selected = state.selectedBuilding?.id == candidate.id,
                            onClick = { onAction(MapUiAction.ConfirmBuildingCandidate(candidate)) }
                        )
                    }
                }
            }
        }
    }
}
