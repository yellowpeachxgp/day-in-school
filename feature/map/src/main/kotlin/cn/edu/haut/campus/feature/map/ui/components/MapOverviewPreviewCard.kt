package cn.edu.haut.campus.feature.map.ui.components

import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.location.CampusMapNavigator
import cn.edu.haut.campus.core.location.CampusMapViewportMath
import cn.edu.haut.campus.core.location.GisMapStyleMode
import cn.edu.haut.campus.feature.map.R
import cn.edu.haut.campus.feature.map.state.MapUiAction
import cn.edu.haut.campus.feature.map.state.MapUiState
import cn.edu.haut.campus.feature.map.ui.formatMapNavigationSummary
import cn.edu.haut.campus.feature.map.ui.map.RealCampusTileMap

/**
 * 校园概览页内嵌的室外地图交互预览卡片（图层切换 + 缩放控件 + 热门地标快捷条）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MapOverviewPreviewMapCard(
    state: MapUiState,
    onAction: (MapUiAction) -> Unit,
    onTouchActiveChange: (Boolean) -> Unit
) {
    val targetBuilding = state.targetBuilding
    val isLianhuajieActive = state.isLianhuajieActive
    val provenanceKind = when {
        state.isOfficialRouteActive || state.gisDataset != null -> ProvenanceBadgeKind.OFFICIAL
        state.customZones.isNotEmpty() -> ProvenanceBadgeKind.USER_REPORTED
        else -> ProvenanceBadgeKind.ESTIMATED
    }

    XPeachCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(SpacingTokens.CardInnerHorizontal)
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                ) {
                    Text(
                        text = state.navigationPlan?.destinationBuilding?.name ?: targetBuilding?.name ?: stringResource(R.string.cis_map_title_default),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }
                    )
                    ProvenanceBadge(kind = provenanceKind, compact = true)
                }
                Text(
                    text = formatMapNavigationSummary(
                        targetBuildingName = state.navigationPlan?.destinationBuilding?.name ?: targetBuilding?.name,
                        navigationPlan = state.navigationPlan,
                        selectedIndoorRoom = state.routeRoom,
                        resolution = state.resolution
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                if (state.activeBuildingFootprint?.hasIndoorFloors == true) {
                    XPeachFilterPill(
                        label = stringResource(R.string.cis_map_action_indoor_plan),
                        selected = false,
                        compact = true,
                        onClick = { onAction(MapUiAction.SetIndoorSecondaryMapVisible(true)) }
                    )
                }
                XPeachFilterPill(
                    label = stringResource(R.string.cis_map_action_fullscreen),
                    selected = true,
                    compact = true,
                    onClick = { onAction(MapUiAction.SetFullScreenMap(true)) }
                )
            }
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Md))

        if (isLianhuajieActive) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                for (mode in GisMapStyleMode.entries) {
                    XPeachFilterPill(
                        label = mode.shortLabel,
                        selected = state.gisStyleMode == mode,
                        onClick = { onAction(MapUiAction.SelectGisStyleMode(mode)) }
                    )
                }
            }
            Spacer(modifier = Modifier.height(SpacingTokens.Md))
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(SizeTokens.Size96 * 2 + SizeTokens.Size72)
                .clip(RoundedCornerShape(RadiusTokens.LiquidWell))
                .border(
                    width = BorderTokens.Fresh,
                    color = MaterialTheme.colorScheme.outlineVariant,
                    shape = RoundedCornerShape(RadiusTokens.LiquidWell)
                )
        ) {
            RealCampusTileMap(
                buildings = state.campusBuildings,
                selectedBuilding = targetBuilding,
                userLocation = if (state.manualOriginBuilding == null) state.userLocation else null,
                deviceHeadingDegrees = state.effectiveHeadingDegrees,
                navigationPlan = if (state.inAppNavigationActive) state.navigationPlan else null,
                centerLatGcj = state.mapCenterLatGcj,
                centerLonGcj = state.mapCenterLonGcj,
                zoom = CampusMapViewportMath.clampZoom(state.mapZoom),
                styleMode = if (isLianhuajieActive) state.gisStyleMode else GisMapStyleMode.STREET_STANDARD,
                gisDataset = if (isLianhuajieActive) state.gisDataset else null,
                activeBuildingFootprint = state.activeBuildingFootprint,
                selectedIndoorRoom = state.routeRoom,
                campusPolygonVertices = state.activeCampusPolygon,
                onTouchActiveChange = onTouchActiveChange,
                onViewportChange = { newLat, newLon, newZoom ->
                    onAction(MapUiAction.ViewportChanged(newLat, newLon, newZoom, fromFullScreenMap = false))
                },
                onSelectBuilding = { clicked ->
                    onAction(MapUiAction.SetSelectedBuilding(clicked))
                    onAction(MapUiAction.SetInAppNavigationActive(true))
                    onAction(MapUiAction.SetFullScreenMap(true))
                }
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                MapHudControlButton(
                    icon = Icons.Default.Add,
                    contentDescription = stringResource(R.string.cis_map_action_zoom_in),
                    onClick = { onAction(MapUiAction.UpdateMapZoom(CampusMapViewportMath.zoomInByButton(state.mapZoom))) },
                    modifier = Modifier.testTag("map_preview_zoom_in")
                )
                MapHudControlButton(
                    icon = Icons.Default.Remove,
                    contentDescription = stringResource(R.string.cis_map_action_zoom_out),
                    onClick = { onAction(MapUiAction.UpdateMapZoom(CampusMapViewportMath.zoomOutByButton(state.mapZoom))) },
                    modifier = Modifier.testTag("map_preview_zoom_out")
                )
            }
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Regular))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.cis_map_popular_places_prefix),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                softWrap = false
            )
            for (b in state.campusBuildings.take(12)) {
                XPeachFilterPill(
                    label = b.shortName,
                    selected = state.selectedBuilding?.id == b.id,
                    onClick = {
                        onAction(MapUiAction.SetSelectedBuilding(b))
                        onAction(MapUiAction.SelectIndoorRoom(null))
                        val (glat, glon) = CampusMapNavigator.wgs84ToGcj02(b.latitude, b.longitude)
                        onAction(MapUiAction.UpdateMapCenterLatGcj(glat))
                        onAction(MapUiAction.UpdateMapCenterLonGcj(glon))
                        onAction(MapUiAction.SetInAppNavigationActive(true))
                    }
                )
            }
        }
    }
}
