package cn.edu.haut.campus.feature.map.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.Icon
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachGlassSurface
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.components.CampusStateBanner
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.tokens.ElevationTokens
import cn.edu.haut.campus.core.designsystem.tokens.MapSurfaceTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.location.CampusMapNavigator
import cn.edu.haut.campus.core.location.CampusMapViewportMath
import cn.edu.haut.campus.core.location.GisMapStyleMode
import cn.edu.haut.campus.core.model.CampusCategory
import cn.edu.haut.campus.core.model.GeoPoint
import cn.edu.haut.campus.feature.map.R
import cn.edu.haut.campus.feature.map.state.MapUiAction
import cn.edu.haut.campus.feature.map.state.MapUiState
import cn.edu.haut.campus.feature.map.ui.map.RealCampusTileMap
import kotlin.math.roundToInt

/**
 * 全屏沉浸式室外地图与悬浮 HUD 控制覆盖层。
 *
 * - 画布背景走 [MapSurfaceTokens.warmPaperBg]；
 * - 全部悬浮 HUD 面板统一走 [XPeachGlassSurface] + [XPeachTheme.hudSurfaceColor]；
 * - 全部可点击控件保证 `>= 48dp` 无障碍触控热区，底部预留 `navigationBarsPadding() + FloatingDockClearance`。
 */
@Composable
internal fun MapFullScreenOutdoorView(
    state: MapUiState,
    onAction: (MapUiAction) -> Unit,
    stateOverride: CampusViewState? = null
) {
    val isDark = XPeachTheme.isDark
    val isLianhuajieActive = state.isLianhuajieActive
    val targetBuilding = state.targetBuilding
    val navigationPlan = state.navigationPlan
    val defaultCenterGcj = state.defaultCenterLatGcj to state.defaultCenterLonGcj
    val bannerState = resolveOutdoorMapBannerState(
        state = state,
        stateOverride = stateOverride,
        onAction = onAction
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MapSurfaceTokens.warmPaperBg(isDark))
            .testTag("map_fullscreen_root")
    ) {
        // 1. 底层全屏室外地图画布
        RealCampusTileMap(
            buildings = if (state.isDrawingZoneMode) {
                state.campusBuildings + state.drawingZoneBuildings
            } else {
                state.campusBuildings
            },
            selectedBuilding = targetBuilding,
            userLocation = if (state.manualOriginBuilding == null) state.userLocation else null,
            deviceHeadingDegrees = state.effectiveHeadingDegrees,
            navigationPlan = if (state.inAppNavigationActive && !state.isDrawingZoneMode) navigationPlan else null,
            centerLatGcj = state.mapCenterLatGcj,
            centerLonGcj = state.mapCenterLonGcj,
            zoom = state.mapZoom,
            styleMode = if (isLianhuajieActive) state.gisStyleMode else GisMapStyleMode.STREET_STANDARD,
            gisDataset = if (isLianhuajieActive) state.gisDataset else null,
            activeBuildingFootprint = state.activeBuildingFootprint,
            selectedIndoorRoom = state.routeRoom,
            campusPolygonVertices = state.activeCampusPolygon,
            drawingPolygonVertices = state.drawingZoneVertices,
            isDrawingZoneMode = state.isDrawingZoneMode,
            onTapMapWgs84 = { wgsLat, wgsLon ->
                onAction(MapUiAction.AddDrawingZoneVertex(GeoPoint(wgsLat, wgsLon)))
            },
            onViewportChange = { newLat, newLon, newZoom ->
                onAction(MapUiAction.ViewportChanged(newLat, newLon, newZoom, fromFullScreenMap = true))
            },
            onSelectBuilding = { clicked ->
                if (state.selectedBuilding?.id != clicked.id) {
                    onAction(MapUiAction.SelectIndoorRoom(null))
                }
                onAction(MapUiAction.SetSelectedBuilding(clicked))
                onAction(MapUiAction.SetInAppNavigationActive(true))
            }
        )

        // 2. 顶部一体化控制栏 + 搜索/绘制/纠偏悬浮面板
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(horizontal = SpacingTokens.CardInnerHorizontal, vertical = SpacingTokens.Regular),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            MapTopSearchAndCompassBar(state = state, onAction = onAction)
            MapLayerAndCategoryFilterStrip(state = state, onAction = onAction)

            if (bannerState != null && bannerState !is CampusViewState.Content) {
                CampusStateBanner(
                    state = bannerState,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            MapFullScreenOverlayPanels(state = state, onAction = onAction)
        }

        // 3. 右侧中部悬浮地图控制按钮组（全部 >= 48dp）
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(
                    end = SpacingTokens.CardInnerHorizontal,
                    bottom = SpacingTokens.FloatingDockClearance + SpacingTokens.Xxxl
                ),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            MapHudControlButton(
                icon = Icons.Default.Add,
                contentDescription = stringResource(R.string.cis_map_action_zoom_in),
                onClick = { onAction(MapUiAction.UpdateMapZoom(CampusMapViewportMath.zoomInByButton(state.mapZoom))) },
                modifier = Modifier.testTag("map_ctrl_zoom_in")
            )
            MapHudControlButton(
                icon = Icons.Default.Remove,
                contentDescription = stringResource(R.string.cis_map_action_zoom_out),
                onClick = { onAction(MapUiAction.UpdateMapZoom(CampusMapViewportMath.zoomOutByButton(state.mapZoom))) },
                modifier = Modifier.testTag("map_ctrl_zoom_out")
            )
            MapHudControlButton(
                icon = Icons.Default.ZoomOutMap,
                contentDescription = stringResource(R.string.cis_map_action_overview_route),
                onClick = {
                    onAction(MapUiAction.SetFollowingUser(false))
                    if (navigationPlan != null) {
                        val (origLat, origLon) = CampusMapNavigator.wgs84ToGcj02(
                            navigationPlan.originLatitude,
                            navigationPlan.originLongitude
                        )
                        val (destLat, destLon) = CampusMapNavigator.wgs84ToGcj02(
                            navigationPlan.destinationBuilding.latitude,
                            navigationPlan.destinationBuilding.longitude
                        )
                        onAction(MapUiAction.UpdateMapCenterLatGcj((origLat + destLat) / 2.0))
                        onAction(MapUiAction.UpdateMapCenterLonGcj((origLon + destLon) / 2.0))
                        onAction(MapUiAction.UpdateMapZoom(15.4f))
                    } else {
                        onAction(MapUiAction.UpdateMapCenterLatGcj(defaultCenterGcj.first))
                        onAction(MapUiAction.UpdateMapCenterLonGcj(defaultCenterGcj.second))
                        onAction(MapUiAction.UpdateMapZoom(15.6f))
                    }
                },
                modifier = Modifier.testTag("map_ctrl_overview_route")
            )
            MapHudControlButton(
                icon = Icons.Default.MyLocation,
                contentDescription = stringResource(R.string.cis_map_action_locate_user),
                onClick = { onAction(MapUiAction.LocateUser) },
                modifier = Modifier.testTag("map_ctrl_locate")
            )
        }

        // 4. 底部楼宇选择与路线导航面板（统一 Dock 避让）
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(
                    start = SpacingTokens.CardInnerHorizontal,
                    end = SpacingTokens.CardInnerHorizontal,
                    top = SpacingTokens.Md,
                    bottom = SpacingTokens.FloatingDockClearance
                ),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                for (b in state.filteredBuildings) {
                    val isSelected = b.id == targetBuilding?.id
                    XPeachFilterPill(
                        label = b.shortName,
                        selected = isSelected,
                        compact = true,
                        onClick = {
                            if (state.selectedBuilding?.id != b.id) {
                                onAction(MapUiAction.SelectIndoorRoom(null))
                            }
                            onAction(MapUiAction.SetSelectedBuilding(b))
                            onAction(MapUiAction.SetFollowingUser(false))
                            onAction(MapUiAction.SetInAppNavigationActive(true))
                            val (glat, glon) = CampusMapNavigator.wgs84ToGcj02(b.latitude, b.longitude)
                            onAction(MapUiAction.UpdateMapCenterLatGcj(glat))
                            onAction(MapUiAction.UpdateMapCenterLonGcj(glon))
                        }
                    )
                }
            }

            if (targetBuilding != null && navigationPlan != null) {
                FloatingRouteBottomSheet(
                    building = navigationPlan.destinationBuilding,
                    plan = navigationPlan,
                    indoorGuidance = state.indoorJourney?.guidance,
                    isOfficialGisRoute = state.isOfficialRouteActive,
                    activeFootprint = state.activeBuildingFootprint,
                    selectedIndoorRoom = state.routeRoom,
                    allBuildings = state.allBuildings,
                    hasLiveGps = navigationPlan.originIsLiveGps,
                    deviceHeadingDegrees = state.effectiveHeadingDegrees,
                    manualOriginBuilding = state.manualOriginBuilding,
                    inAppNavigationActive = state.inAppNavigationActive,
                    expandRouteSteps = state.expandRouteSteps,
                    onToggleExpandSteps = { onAction(MapUiAction.ToggleRouteSteps) },
                    onOpenIndoorSecondaryMap = { onAction(MapUiAction.SetIndoorSecondaryMapVisible(true)) },
                    onSelectOriginBuilding = { origin -> onAction(MapUiAction.SelectOriginBuilding(origin)) },
                    onToggleInAppNavigation = { onAction(MapUiAction.ToggleInAppNavigation) },
                    officialGisAvailable = isLianhuajieActive,
                    onOpenOfficialWebGis = { onAction(MapUiAction.SetOfficialWebGisDialogVisible(true)) },
                    onOpenExternalMap = { onAction(MapUiAction.OpenExternalMap) },
                    onOpenHospitalPharmacy = { onAction(MapUiAction.NavigateToHospitalPharmacy) }
                )
            }
        }
    }
}

@Composable
private fun MapTopSearchAndCompassBar(
    state: MapUiState,
    onAction: (MapUiAction) -> Unit
) {
    val headingInt = state.effectiveHeadingDegrees?.roundToInt()
    val compassLabel = when {
        headingInt != null -> "${CampusMapNavigator.bearingToCompassLabel(headingInt)} ${headingInt}°"
        !state.hasLocationPermission -> stringResource(R.string.cis_map_action_grant_location)
        else -> stringResource(R.string.cis_map_action_heading)
    }
    val backA11y = stringResource(R.string.cis_map_action_back_to_overview)
    val compassA11y = stringResource(R.string.cis_map_a11y_compass_action, compassLabel)
    val stackBar = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold

    val backButton: @Composable () -> Unit = {
        XPeachGlassSurface(
            shape = RoundedCornerShape(RadiusTokens.Card),
            containerColor = XPeachTheme.hudSurfaceColor,
            shadowElevation = ElevationTokens.HudSurface,
            onClick = { onAction(MapUiAction.SetFullScreenMap(false)) },
            modifier = Modifier
                .defaultMinSize(
                    minWidth = TouchTargetTokens.MinInteractive,
                    minHeight = TouchTargetTokens.MinInteractive
                )
                .testTag("map_fullscreen_back_btn")
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = backA11y
                }
        ) {
            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                    .padding(horizontal = SpacingTokens.Regular, vertical = SpacingTokens.Lg),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(SizeTokens.IconMd)
                )
                Text(
                    text = stringResource(R.string.cis_map_action_collapse),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }

    val searchField: @Composable (Modifier) -> Unit = { fieldModifier ->
        XPeachGlassSurface(
            modifier = fieldModifier,
            shape = RoundedCornerShape(RadiusTokens.Card),
            containerColor = XPeachTheme.hudSurfaceColor,
            shadowElevation = ElevationTokens.HudSurface
        ) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = { onAction(MapUiAction.UpdateSearchQuery(it)) },
                placeholder = {
                    Text(
                        text = stringResource(R.string.cis_map_search_placeholder_fullscreen),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        modifier = Modifier.size(SizeTokens.IconMd)
                    )
                },
                trailingIcon = {
                    if (state.searchQuery.isNotBlank()) {
                        IconButton(
                            onClick = {
                                onAction(MapUiAction.UpdateSearchQuery(""))
                                onAction(MapUiAction.SelectIndoorRoom(null))
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.cis_map_action_clear),
                                modifier = Modifier.size(SizeTokens.IconSm)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(RadiusTokens.Card),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedBorderColor = XPeachTheme.readablePrimary.copy(alpha = 0.45f),
                    unfocusedBorderColor = Color.Transparent
                ),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    val compassButton: @Composable () -> Unit = {
        XPeachGlassSurface(
            shape = RoundedCornerShape(RadiusTokens.Card),
            containerColor = XPeachTheme.hudSurfaceColor,
            shadowElevation = ElevationTokens.HudSurface,
            onClick = { onAction(MapUiAction.FollowUser) },
            modifier = Modifier
                .defaultMinSize(
                    minWidth = TouchTargetTokens.MinInteractive,
                    minHeight = TouchTargetTokens.MinInteractive
                )
                .testTag("map_fullscreen_compass_btn")
                .semantics(mergeDescendants = true) {
                    role = Role.Button
                    contentDescription = compassA11y
                }
        ) {
            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                    .padding(horizontal = SpacingTokens.Regular, vertical = SpacingTokens.Lg),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Icon(
                    imageVector = Icons.Default.Explore,
                    contentDescription = null,
                    tint = XPeachTheme.readablePrimary,
                    modifier = Modifier.size(SizeTokens.IconSm)
                )
                Text(
                    text = compassLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }

    if (stackBar) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                backButton()
                Spacer(modifier = Modifier.weight(1f))
                compassButton()
            }
            searchField(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
            verticalAlignment = Alignment.CenterVertically
        ) {
            backButton()
            searchField(Modifier.weight(1f))
            compassButton()
        }
    }
}

@Composable
private fun MapLayerAndCategoryFilterStrip(
    state: MapUiState,
    onAction: (MapUiAction) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (state.isLianhuajieActive) {
            for (mode in GisMapStyleMode.entries) {
                XPeachFilterPill(
                    label = mode.shortLabel,
                    selected = state.gisStyleMode == mode,
                    compact = true,
                    onClick = { onAction(MapUiAction.SelectGisStyleMode(mode)) }
                )
            }
            XPeachFilterPill(
                label = stringResource(R.string.cis_map_action_web_map),
                selected = false,
                compact = true,
                onClick = { onAction(MapUiAction.SetOfficialWebGisDialogVisible(true)) }
            )
        }
        if (state.mapProviderAvailable) {
            XPeachFilterPill(
                label = stringResource(R.string.cis_map_campus_lianhuajie_short),
                selected = state.detectedCampus.campusId == SchoolDirectory.HAUT_LIANHUAJIE_CAMPUS_ID.value,
                compact = true,
                onClick = { onAction(MapUiAction.SelectCampus(SchoolDirectory.HAUT_LIANHUAJIE_CAMPUS_ID.value)) }
            )
            XPeachFilterPill(
                label = stringResource(R.string.cis_map_campus_songshanlu_short),
                selected = state.detectedCampus.campusId == SchoolDirectory.HAUT_SONGSHANLU_CAMPUS_ID.value,
                compact = true,
                onClick = { onAction(MapUiAction.SelectCampus(SchoolDirectory.HAUT_SONGSHANLU_CAMPUS_ID.value)) }
            )
        }
        for (zone in state.customZones) {
            XPeachFilterPill(
                label = zone.campusName,
                selected = state.detectedCampus.campusId == zone.campusId,
                compact = true,
                onClick = { onAction(MapUiAction.SelectCampus(zone.campusId)) }
            )
        }
        XPeachFilterPill(
            label = stringResource(R.string.cis_map_filter_all_buildings),
            selected = state.selectedCategory == null,
            compact = true,
            onClick = { onAction(MapUiAction.SelectCategory(null)) }
        )
        for (category in CampusCategory.entries) {
            XPeachFilterPill(
                label = category.label,
                selected = state.selectedCategory == category,
                compact = true,
                onClick = {
                    onAction(
                        MapUiAction.SelectCategory(
                            if (state.selectedCategory == category) null else category
                        )
                    )
                }
            )
        }
        XPeachFilterPill(
            label = stringResource(
                if (state.isDrawingZoneMode) R.string.cis_map_action_exit_edit else R.string.cis_map_action_custom_zone
            ),
            selected = state.isDrawingZoneMode,
            compact = true,
            onClick = {
                val nextMode = !state.isDrawingZoneMode
                onAction(MapUiAction.SetDrawingZoneMode(nextMode))
                if (nextMode && state.drawingZoneVertices.isEmpty()) {
                    onAction(MapUiAction.UpdateDrawingZoneName(""))
                    onAction(MapUiAction.UpdateDrawingZoneBuildings(emptyList()))
                }
            }
        )
    }
}
