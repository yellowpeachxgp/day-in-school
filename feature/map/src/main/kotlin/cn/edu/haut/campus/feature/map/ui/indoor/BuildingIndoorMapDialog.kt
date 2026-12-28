package cn.edu.haut.campus.feature.map.ui.indoor

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.Icon
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import cn.edu.haut.campus.core.designsystem.R as DesignSystemR
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachGlassSurface
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateBanner
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.tokens.CategoryColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.ElevationTokens
import cn.edu.haut.campus.core.designsystem.tokens.MapSurfaceTokens
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.location.CampusMapNavigator
import cn.edu.haut.campus.core.location.GisBuildingFootprint
import cn.edu.haut.campus.core.location.GisIndoorFloorPlan
import cn.edu.haut.campus.core.location.GisIndoorRoom
import cn.edu.haut.campus.core.location.GisIndoorRoomCategory
import cn.edu.haut.campus.core.model.Building
import cn.edu.haut.campus.feature.map.R
import cn.edu.haut.campus.feature.map.ui.components.MapHudControlButton
import cn.edu.haut.campus.feature.map.state.IndoorJourney
import cn.edu.haut.campus.feature.map.state.MapFloorRequest
import cn.edu.haut.campus.feature.map.state.MapUiAction
import cn.edu.haut.campus.feature.map.state.rememberIndoorMapInteractionState

/**
 * 二级独立室内平面地图页（Dedicated Secondary Indoor Floor Plan Viewer）。
 *
 * 将楼宇室内分层平面图（1F ~ 11F）从室外大地图中彻底解耦出来：
 * - 采用以单栋建筑几何包络线为基准的独立米制正交投影画布，全量接入 [MapSurfaceTokens] 与设计 Token；
 * - 全部悬浮 HUD 面板采用 [XPeachGlassSurface] + [XPeachTheme.hudSurfaceColor]（锁定不透明度 >= 0.62f）；
 * - 全部交互控件（返回、筛选、楼层切换塔、缩放复位、底部按钮与房号胶囊）触控热区均 >= 48dp；
 * - 完整尊重 [XPeachTheme.reducedMotion] 与 200% 字号自适应布局。
 */
@Composable
internal fun BuildingIndoorMapDialog(
    building: Building,
    footprint: GisBuildingFootprint,
    floorPlan: GisIndoorFloorPlan?,
    isLoadingFloorPlan: Boolean,
    selectedFloorIndex: Int,
    selectedRoom: GisIndoorRoom?,
    outdoorLatitude: Double?,
    outdoorLongitude: Double?,
    outdoorStartLabel: String?,
    onSelectFloor: (Int) -> Unit,
    onSelectRoom: (GisIndoorRoom?) -> Unit,
    onConfirmRoomForOutdoorRoute: (MapUiAction.ConfirmIndoorRoomForOutdoorRoute) -> Unit,
    onDismiss: () -> Unit,
    pilotLoadOverride: PilotIndoorGraphLoad? = null,
    pilotRouteOverride: PilotRoutePresentation? = null,
    confirmedJourney: IndoorJourney? = null,
    stateOverride: CampusViewState? = null
) {
    BackHandler(onBack = onDismiss)
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        BuildingIndoorMapContent(
            building = building,
            footprint = footprint,
            floorPlan = floorPlan,
            isLoadingFloorPlan = isLoadingFloorPlan,
            selectedFloorIndex = selectedFloorIndex,
            selectedRoom = selectedRoom,
            outdoorLatitude = outdoorLatitude,
            outdoorLongitude = outdoorLongitude,
            outdoorStartLabel = outdoorStartLabel,
            onSelectFloor = onSelectFloor,
            onSelectRoom = onSelectRoom,
            onConfirmRoomForOutdoorRoute = onConfirmRoomForOutdoorRoute,
            onDismiss = onDismiss,
            pilotLoadOverride = pilotLoadOverride,
            pilotRouteOverride = pilotRouteOverride,
            confirmedJourney = confirmedJourney,
            stateOverride = stateOverride
        )
    }
}

/**
 * 二级室内平面图核心内容层，解耦 Dialog 窗口以支持全套 Preview / Roborazzi 与无障碍语义测试。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BuildingIndoorMapContent(
    building: Building,
    footprint: GisBuildingFootprint,
    floorPlan: GisIndoorFloorPlan?,
    isLoadingFloorPlan: Boolean,
    selectedFloorIndex: Int,
    selectedRoom: GisIndoorRoom?,
    outdoorLatitude: Double?,
    outdoorLongitude: Double?,
    outdoorStartLabel: String?,
    onSelectFloor: (Int) -> Unit,
    onSelectRoom: (GisIndoorRoom?) -> Unit,
    onConfirmRoomForOutdoorRoute: (MapUiAction.ConfirmIndoorRoomForOutdoorRoute) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    pilotLoadOverride: PilotIndoorGraphLoad? = null,
    pilotRouteOverride: PilotRoutePresentation? = null,
    confirmedJourney: IndoorJourney? = null,
    stateOverride: CampusViewState? = null
) {
    val interaction = rememberIndoorMapInteractionState(
        selectedFloorIndex = selectedFloorIndex,
        footprint = footprint,
        floorPlan = floorPlan,
        selectedRoom = selectedRoom,
        onSelectFloor = onSelectFloor,
        onSelectRoom = onSelectRoom
    )

    val defaultOutdoorStart = stringResource(R.string.cis_indoor_default_outdoor_start)
    val pilotSupported = remember(building.id, building.campusId, pilotLoadOverride) {
        pilotLoadOverride != null || PilotIndoorNavigation.supports(building)
    }
    val context = LocalContext.current
    val pilotLoadState = when {
        pilotLoadOverride != null -> remember(pilotLoadOverride) { mutableStateOf(pilotLoadOverride) }
        PilotIndoorNavigation.supports(building) -> produceState(
            initialValue = PilotIndoorGraphLoad(loading = true, graph = null, error = null),
            building.id
        ) {
            value = PilotIndoorNavigation.load(context)
        }
        else -> remember(building.id) {
            // 非试点楼不启动任何数据包协程；Preview/Roborazzi 中也不能引入额外 trampoline。
            mutableStateOf(PilotIndoorGraphLoad(loading = false, graph = null, error = "not-supported"))
        }
    }
    val pilotLoad by pilotLoadState
    var manualStartNodeId by remember(building.id, footprint.featureId) {
        mutableStateOf(confirmedJourney?.entrance?.id)
    }
    var options by remember(building.id, footprint.featureId) {
        mutableStateOf(confirmedJourney?.options ?: PilotRouteOptions())
    }
    val pilotTargetNode = remember(pilotLoad.graph, selectedRoom, floorPlan, selectedFloorIndex, footprint.featureId) {
        val graph = pilotLoad.graph
        val room = selectedRoom
        if (graph != null && room != null && room.levelIndex == selectedFloorIndex &&
            floorPlan != null && floorPlan.buildingFeatureId == footprint.featureId &&
            floorPlan.levelIndex == selectedFloorIndex && room in floorPlan.rooms
        ) {
            PilotIndoorNavigation.resolveRoomNode(graph, room)
        } else {
            null
        }
    }
    val pilotManualStartNode = remember(pilotLoad.graph, manualStartNodeId) {
        manualStartNodeId?.let { id -> pilotLoad.graph?.node(id) }
    }
    val pilotRoute = pilotRouteOverride ?: remember(
        pilotLoad.graph,
        pilotTargetNode,
        options,
        manualStartNodeId,
        outdoorLatitude,
        outdoorLongitude,
        outdoorStartLabel,
        defaultOutdoorStart
    ) {
        val graph = pilotLoad.graph
        val target = pilotTargetNode
        if (graph != null && target != null) {
            PilotIndoorNavigation.planRoute(
                graph = graph,
                target = target,
                manualStartNodeId = manualStartNodeId,
                outdoorLatitude = outdoorLatitude,
                outdoorLongitude = outdoorLongitude,
                outdoorStartLabel = outdoorStartLabel ?: defaultOutdoorStart,
                options = options
            )
        } else {
            null
        }
    }

    val journey = remember(
        pilotLoad.graph, footprint.featureId, selectedRoom, floorPlan, selectedFloorIndex,
        manualStartNodeId, options, outdoorLatitude, outdoorLongitude, pilotRoute?.entranceId
    ) {
        val graph = pilotLoad.graph
        if (graph != null && selectedRoom != null && floorPlan != null &&
            floorPlan.buildingFeatureId == footprint.featureId && floorPlan.levelIndex == selectedFloorIndex &&
            selectedRoom in floorPlan.rooms
        ) IndoorJourney.prepare(
            graph, MapFloorRequest(footprint.featureId, selectedFloorIndex), selectedRoom, options,
            manualStartNodeId ?: pilotRoute?.entranceId, outdoorLatitude, outdoorLongitude
        ) else null
    }

    val currentFloorRooms = remember(floorPlan, interaction.selectedCategoryFilter, interaction.searchQuery) {
        val all = floorPlan?.rooms.orEmpty()
        all.filter { room ->
            if (room.name.isBlank()) return@filter false
            val catOk = if (interaction.selectedCategoryFilter == null) {
                room.category != GisIndoorRoomCategory.CORRIDOR
            } else {
                room.category == interaction.selectedCategoryFilter
            }
            val q = interaction.searchQuery.trim()
            val textOk = q.isBlank() ||
                room.name.contains(q, ignoreCase = true) ||
                room.category.label.contains(q, ignoreCase = true)
            catOk && textOk
        }.sortedBy { it.name }
    }

    val nearestStairOrElevator = remember(floorPlan, selectedRoom) {
        val target = selectedRoom ?: return@remember null
        floorPlan?.rooms
            ?.filter { it.category == GisIndoorRoomCategory.STAIRS_ELEVATOR }
            ?.minByOrNull {
                CampusMapNavigator.calculateDistanceMeters(
                    target.centerLat,
                    target.centerLon,
                    it.centerLat,
                    it.centerLon
                )
            }
    }

    val indoorWalkMeters = remember(selectedRoom, nearestStairOrElevator) {
        if (selectedRoom != null && nearestStairOrElevator != null) {
            CampusMapNavigator.calculateDistanceMeters(
                selectedRoom.centerLat,
                selectedRoom.centerLon,
                nearestStairOrElevator.centerLat,
                nearestStairOrElevator.centerLon
            ).coerceAtLeast(3)
        } else {
            null
        }
    }

    val isDarkPlan = XPeachTheme.isDark
    val reducedMotion = XPeachTheme.reducedMotion
    val fontScale = LocalDensity.current.fontScale
    val isLargeFont = fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val currentFloorLabel = floorPlan?.floorLabel ?: "${selectedFloorIndex + 1}F"

    val isFullBodyState = stateOverride != null && when (stateOverride) {
        CampusViewState.Content -> false
        is CampusViewState.Partial,
        is CampusViewState.Stale -> false
        is CampusViewState.Offline -> !stateOverride.hasCachedContent
        else -> true
    }
    val bannerState = stateOverride?.takeIf { !isFullBodyState && it !is CampusViewState.Content }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(MapSurfaceTokens.indoorFloorBg(isDarkPlan))
            .testTag("indoor_map_root")
    ) {
        val screenMaxHeight = maxHeight

        // 1. 底层全屏独立建筑平面正交投影画布
        if (!isFullBodyState) {
            IndoorFloorPlanCanvas(
                footprint = footprint,
                floorPlan = floorPlan,
                selectedRoom = selectedRoom,
                nearestStairOrElevator = nearestStairOrElevator,
                highlightCategory = interaction.selectedCategoryFilter,
                zoom = interaction.zoom,
                panOffset = interaction.panOffset,
                onTransform = { newZoom, newPan ->
                    interaction.zoom = newZoom
                    interaction.panOffset = newPan
                },
                onSelectRoom = { room -> onSelectRoom(room) },
                buildingName = building.name,
                floorLabel = currentFloorLabel
            )
        }

        // 前景 HUD 采用严格分槽 Column（顶栏 / 中部视口控制区 / 底部抽屉），
        // 数学上消除楼层塔、缩放按钮、状态横幅与底部面板之间的任何相互遮挡。
        Column(modifier = Modifier.fillMaxSize()) {
            // 2. 顶部二级室内地图导航头（返回室外地图 + 楼名与当前楼层 + 搜索与图例筛选 + 可选状态横幅）
            IndoorTopNavigationHud(
                building = building,
                floorPlan = floorPlan,
                selectedFloorIndex = selectedFloorIndex,
                searchQuery = interaction.searchQuery,
                selectedCategoryFilter = interaction.selectedCategoryFilter,
                isDarkPlan = isDarkPlan,
                isLargeFont = isLargeFont,
                showSearchAndFilters = !isFullBodyState,
                bannerState = bannerState,
                onSearchQueryChange = {
                    interaction.searchQuery = it
                    onSelectRoom(null)
                },
                onSelectCategoryFilter = { interaction.selectedCategoryFilter = it },
                onDismiss = onDismiss,
                modifier = Modifier.fillMaxWidth()
            )

            // 3. 中部自由视口区：非内容全屏态居中呈现；平面图态承载加载浮层与右侧楼层塔/缩放组
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                val middleHeight = maxHeight
                val fullBodyState = stateOverride?.takeIf { isFullBodyState }
                if (fullBodyState != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Xl)
                            .navigationBarsPadding(),
                        contentAlignment = Alignment.Center
                    ) {
                        CampusStateView(state = fullBodyState)
                    }
                } else {
                    if (isLoadingFloorPlan) {
                        XPeachGlassSurface(
                            shape = RoundedCornerShape(RadiusTokens.Card),
                            containerColor = XPeachTheme.dialogSurfaceColor,
                            shadowElevation = ElevationTokens.Dialog,
                            contentPadding = PaddingValues(SpacingTokens.Md),
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(
                                    start = SpacingTokens.CardInnerHorizontal,
                                    end = TouchTargetTokens.MinInteractive + SpacingTokens.SectionLg
                                )
                                .testTag("indoor_loading_overlay")
                        ) {
                            CampusStateView(
                                state = CampusViewState.Loading(
                                    title = stringResource(R.string.cis_indoor_loading_floor, selectedFloorIndex + 1),
                                    description = stringResource(R.string.cis_indoor_loading_floor_desc),
                                    progress = MotionTokens.ReducedMotionStaticLoadingProgress
                                ),
                                compact = true
                            )
                        }
                    }

                    IndoorFloorTowerAndZoomControls(
                        floorOptions = footprint.floorOptions,
                        selectedFloorIndex = selectedFloorIndex,
                        reducedMotion = reducedMotion,
                        availableHeight = middleHeight,
                        onSelectFloor = onSelectFloor,
                        onZoomIn = { interaction.zoom = (interaction.zoom * 1.28f).coerceIn(0.75f, 6.0f) },
                        onZoomOut = { interaction.zoom = (interaction.zoom / 1.28f).coerceIn(0.75f, 6.0f) },
                        onResetView = {
                            interaction.zoom = 1.0f
                            interaction.panOffset = Offset.Zero
                        },
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .padding(
                                end = SpacingTokens.CardInnerHorizontal,
                                top = SpacingTokens.Xs,
                                bottom = SpacingTokens.Xs
                            )
                    )
                }
            }

            if (!isFullBodyState) {
                // 4. 底部房间详情、试点室内导航与本层房号快速点选抽屉
                IndoorBottomRoomDrawer(
                    building = building,
                    selectedFloorIndex = selectedFloorIndex,
                    selectedRoom = selectedRoom,
                    indoorWalkMeters = indoorWalkMeters,
                    currentFloorRooms = currentFloorRooms,
                    isLoadingFloorPlan = isLoadingFloorPlan,
                    pilotSupported = pilotSupported,
                    pilotLoad = pilotLoad,
                    pilotTargetNode = pilotTargetNode,
                    pilotManualStartNode = pilotManualStartNode,
                    pilotRoute = pilotRoute,
                    options = options,
                    journey = journey,
                    onOptionsChanged = {
                        options = it
                        if (manualStartNodeId?.let(it.closedEntrances::contains) == true) manualStartNodeId = null
                    },
                    needsStart = manualStartNodeId == null && (outdoorLatitude == null || outdoorLongitude == null),
                    isLargeFont = isLargeFont,
                    maxDrawerHeight = screenMaxHeight * if (isLargeFont) 0.42f else 0.36f,
                    onSelectRoom = onSelectRoom,
                    onConfirmRoomForOutdoorRoute = onConfirmRoomForOutdoorRoute,
                    onDismiss = onDismiss,
                    onUseOutdoorStart = { manualStartNodeId = null },
                    onUseEntranceStart = { manualStartNodeId = it },
                    onSetSelectedRoomAsStart = {
                        pilotTargetNode?.let { manualStartNodeId = it.id }
                    },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IndoorTopNavigationHud(
    building: Building,
    floorPlan: GisIndoorFloorPlan?,
    selectedFloorIndex: Int,
    searchQuery: String,
    selectedCategoryFilter: GisIndoorRoomCategory?,
    isDarkPlan: Boolean,
    isLargeFont: Boolean,
    showSearchAndFilters: Boolean,
    bannerState: CampusViewState?,
    onSearchQueryChange: (String) -> Unit,
    onSelectCategoryFilter: (GisIndoorRoomCategory?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val backA11y = stringResource(R.string.cis_indoor_a11y_back_outdoor)
    val roomCountSubtitle = if (floorPlan != null) {
        val count = floorPlan.rooms.count { it.name.isNotBlank() }
        stringResource(R.string.cis_indoor_floor_room_count, count)
    } else {
        stringResource(R.string.cis_indoor_floor_plan_fallback)
    }

    Column(
        modifier = modifier
            .statusBarsPadding()
            .padding(
                horizontal = SpacingTokens.CardInnerHorizontal,
                vertical = SpacingTokens.Regular
            )
            .semantics { isTraversalGroup = true },
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
    ) {
        XPeachGlassSurface(
            shape = RoundedCornerShape(RadiusTokens.GlassSurface),
            containerColor = XPeachTheme.hudSurfaceColor,
            shadowElevation = ElevationTokens.HudSurface,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("indoor_top_hud_card")
        ) {
            Column(
                modifier = Modifier.padding(
                    horizontal = SpacingTokens.Lg,
                    vertical = SpacingTokens.Regular
                ),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    Surface(
                        shape = RoundedCornerShape(RadiusTokens.Control),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                        modifier = Modifier
                            .defaultMinSize(
                                minWidth = TouchTargetTokens.MinInteractive,
                                minHeight = TouchTargetTokens.MinInteractive
                            )
                            .clip(RoundedCornerShape(RadiusTokens.Control))
                            .testTag("indoor_back_to_outdoor_btn")
                            .semantics(mergeDescendants = true) {
                                role = Role.Button
                                contentDescription = backA11y
                            }
                            .clickable(role = Role.Button, onClick = onDismiss)
                    ) {
                        Row(
                            modifier = Modifier.padding(
                                horizontal = SpacingTokens.Lg,
                                vertical = SpacingTokens.Regular
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.size(SizeTokens.IconSm)
                            )
                            Text(
                                text = stringResource(R.string.cis_indoor_action_back_outdoor),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Column(
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Hairline)
                    ) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                        ) {
                            Text(
                                text = building.name,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .testTag("indoor_building_title")
                                    .semantics { heading() }
                            )
                            XPeachStatusDotText(
                                text = "${selectedFloorIndex + 1}F",
                                dotColor = XPeachTheme.readablePrimary
                            )
                        }
                        Text(
                            text = roomCountSubtitle,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (isLargeFont) 2 else 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (showSearchAndFilters) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = {
                            Text(
                                text = stringResource(R.string.cis_indoor_search_placeholder),
                                style = MaterialTheme.typography.bodySmall,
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
                            if (searchQuery.isNotBlank()) {
                                IconButton(
                                    onClick = { onSearchQueryChange("") },
                                    modifier = Modifier.testTag("indoor_search_clear_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = stringResource(R.string.cis_indoor_action_clear_search),
                                        modifier = Modifier.size(SizeTokens.IconSm)
                                    )
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(RadiusTokens.Control),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f),
                            unfocusedBorderColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("indoor_search_field")
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IndoorLegendFilterChip(
                            label = stringResource(R.string.cis_indoor_legend_all),
                            dotColor = CategoryColorTokens.LegendClassroomBlue,
                            selected = selectedCategoryFilter == null,
                            onClick = { onSelectCategoryFilter(null) },
                            modifier = Modifier.testTag("indoor_legend_chip_all")
                        )
                        IndoorLegendFilterChip(
                            label = stringResource(R.string.cis_indoor_legend_classroom),
                            dotColor = if (isDarkPlan) {
                                MapSurfaceTokens.IndoorClassroomStrokeDark
                            } else {
                                MapSurfaceTokens.IndoorClassroomStrokeLight
                            },
                            selected = selectedCategoryFilter == GisIndoorRoomCategory.CLASSROOM,
                            onClick = {
                                onSelectCategoryFilter(
                                    if (selectedCategoryFilter == GisIndoorRoomCategory.CLASSROOM) null
                                    else GisIndoorRoomCategory.CLASSROOM
                                )
                            },
                            modifier = Modifier.testTag("indoor_legend_chip_classroom")
                        )
                        IndoorLegendFilterChip(
                            label = stringResource(R.string.cis_indoor_legend_lab),
                            dotColor = if (isDarkPlan) {
                                MapSurfaceTokens.IndoorLabStrokeDark
                            } else {
                                MapSurfaceTokens.IndoorLabStrokeLight
                            },
                            selected = selectedCategoryFilter == GisIndoorRoomCategory.LABORATORY,
                            onClick = {
                                onSelectCategoryFilter(
                                    if (selectedCategoryFilter == GisIndoorRoomCategory.LABORATORY) null
                                    else GisIndoorRoomCategory.LABORATORY
                                )
                            },
                            modifier = Modifier.testTag("indoor_legend_chip_lab")
                        )
                        IndoorLegendFilterChip(
                            label = stringResource(R.string.cis_indoor_legend_stairs_elevator),
                            dotColor = if (isDarkPlan) {
                                MapSurfaceTokens.IndoorStairsStrokeDark
                            } else {
                                MapSurfaceTokens.IndoorStairsStrokeLight
                            },
                            selected = selectedCategoryFilter == GisIndoorRoomCategory.STAIRS_ELEVATOR,
                            onClick = {
                                onSelectCategoryFilter(
                                    if (selectedCategoryFilter == GisIndoorRoomCategory.STAIRS_ELEVATOR) null
                                    else GisIndoorRoomCategory.STAIRS_ELEVATOR
                                )
                            },
                            modifier = Modifier.testTag("indoor_legend_chip_stairs")
                        )
                        IndoorLegendFilterChip(
                            label = stringResource(R.string.cis_indoor_legend_restroom),
                            dotColor = if (isDarkPlan) {
                                MapSurfaceTokens.IndoorRestroomStrokeDark
                            } else {
                                MapSurfaceTokens.IndoorRestroomStrokeLight
                            },
                            selected = selectedCategoryFilter == GisIndoorRoomCategory.RESTROOM,
                            onClick = {
                                onSelectCategoryFilter(
                                    if (selectedCategoryFilter == GisIndoorRoomCategory.RESTROOM) null
                                    else GisIndoorRoomCategory.RESTROOM
                                )
                            },
                            modifier = Modifier.testTag("indoor_legend_chip_restroom")
                        )
                        IndoorLegendFilterChip(
                            label = stringResource(R.string.cis_indoor_legend_office),
                            dotColor = if (isDarkPlan) {
                                MapSurfaceTokens.IndoorOfficeStrokeDark
                            } else {
                                MapSurfaceTokens.IndoorOfficeStrokeLight
                            },
                            selected = selectedCategoryFilter == GisIndoorRoomCategory.OFFICE,
                            onClick = {
                                onSelectCategoryFilter(
                                    if (selectedCategoryFilter == GisIndoorRoomCategory.OFFICE) null
                                    else GisIndoorRoomCategory.OFFICE
                                )
                            },
                            modifier = Modifier.testTag("indoor_legend_chip_office")
                        )
                    }
                }
            }
        }

        if (bannerState != null) {
            CampusStateBanner(
                state = bannerState,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun IndoorFloorTowerAndZoomControls(
    floorOptions: List<Pair<Int, String>>,
    selectedFloorIndex: Int,
    reducedMotion: Boolean,
    availableHeight: androidx.compose.ui.unit.Dp,
    onSelectFloor: (Int) -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onResetView: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedStateLabel = stringResource(DesignSystemR.string.cis_ds_a11y_selected)
    val unselectedStateLabel = stringResource(DesignSystemR.string.cis_ds_a11y_unselected)
    // 中部视口充裕时竖排（楼层塔在上、缩放组在下）；有顶部横幅或大底栏时自动改为并排（缩放组在左、楼层塔在右）；
    // 分屏等极低视口下缩放按钮横向排布，确保全部 48dp 按钮与楼层切换项零遮挡、零裁切。
    val stackVertically = availableHeight >= TouchTargetTokens.StateCardMaxWidth
    val horizontalZoomBar = availableHeight < (TouchTargetTokens.MinInteractive * 3) + SpacingTokens.Xxxl
    val floorTowerMaxHeight = if (stackVertically) {
        (availableHeight - (TouchTargetTokens.MinInteractive * 3) - SpacingTokens.SectionLg)
            .coerceAtLeast(TouchTargetTokens.MinInteractive * 2)
    } else {
        (availableHeight - SpacingTokens.Md)
            .coerceAtLeast(TouchTargetTokens.MinInteractive)
    }

    val floorTower: @Composable () -> Unit = {
        XPeachGlassSurface(
            shape = RoundedCornerShape(RadiusTokens.GlassSurface),
            containerColor = XPeachTheme.hudSurfaceColor,
            shadowElevation = ElevationTokens.HudSurface
        ) {
            Column(
                modifier = Modifier
                    .padding(vertical = SpacingTokens.Sm, horizontal = SpacingTokens.Xs)
                    .heightIn(max = floorTowerMaxHeight)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Icon(
                    imageVector = Icons.Default.Layers,
                    contentDescription = stringResource(R.string.cis_indoor_a11y_floor_tower),
                    tint = XPeachTheme.readablePrimary,
                    modifier = Modifier
                        .padding(bottom = SpacingTokens.Xxs)
                        .size(SizeTokens.IconSm)
                )
                for ((floorIdx, floorLabel) in floorOptions.reversed()) {
                    val isSelected = selectedFloorIndex == floorIdx
                    val floorChipBg by animateColorAsState(
                        targetValue = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                        animationSpec = MotionTokens.tweenOrSnap(MotionTokens.ToggleMs, reducedMotion),
                        label = "indoorFloorChipBg"
                    )
                    val floorChipFg by animateColorAsState(
                        targetValue = if (isSelected) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        animationSpec = MotionTokens.tweenOrSnap(MotionTokens.ToggleMs, reducedMotion),
                        label = "indoorFloorChipFg"
                    )
                    val floorActionDesc = stringResource(R.string.cis_indoor_a11y_select_floor, floorLabel)
                    val chipShape = RoundedCornerShape(RadiusTokens.Control)

                    Surface(
                        shape = chipShape,
                        color = floorChipBg,
                        modifier = Modifier
                            .defaultMinSize(
                                minWidth = TouchTargetTokens.MinInteractive,
                                minHeight = TouchTargetTokens.MinInteractive
                            )
                            .clip(chipShape)
                            .testTag("indoor_floor_btn_$floorLabel")
                            .semantics(mergeDescendants = true) {
                                role = Role.Tab
                                selected = isSelected
                                contentDescription = floorActionDesc
                                stateDescription = if (isSelected) selectedStateLabel else unselectedStateLabel
                            }
                            .clickable(role = Role.Tab) { onSelectFloor(floorIdx) }
                    ) {
                        Box(
                            modifier = Modifier.padding(
                                horizontal = SpacingTokens.Sm,
                                vertical = SpacingTokens.Md
                            ),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = floorLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = floorChipFg,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }
        }
    }

    val zoomControls: @Composable () -> Unit = {
        val zoomButtons: @Composable () -> Unit = {
            MapHudControlButton(
                icon = Icons.Default.Add,
                contentDescription = stringResource(R.string.cis_indoor_a11y_zoom_in),
                onClick = onZoomIn,
                modifier = Modifier.testTag("indoor_ctrl_zoom_in")
            )
            MapHudControlButton(
                icon = Icons.Default.Remove,
                contentDescription = stringResource(R.string.cis_indoor_a11y_zoom_out),
                onClick = onZoomOut,
                modifier = Modifier.testTag("indoor_ctrl_zoom_out")
            )
            MapHudControlButton(
                icon = Icons.Default.ZoomOutMap,
                contentDescription = stringResource(R.string.cis_indoor_a11y_reset_view),
                onClick = onResetView,
                modifier = Modifier.testTag("indoor_ctrl_reset_view")
            )
        }
        if (horizontalZoomBar) {
            Row(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                zoomButtons()
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                zoomButtons()
            }
        }
    }

    if (stackVertically) {
        Column(
            modifier = modifier.semantics { isTraversalGroup = true },
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
        ) {
            floorTower()
            zoomControls()
        }
    } else {
        Row(
            modifier = modifier.semantics { isTraversalGroup = true },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            zoomControls()
            floorTower()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IndoorBottomRoomDrawer(
    building: Building,
    selectedFloorIndex: Int,
    selectedRoom: GisIndoorRoom?,
    indoorWalkMeters: Int?,
    currentFloorRooms: List<GisIndoorRoom>,
    isLoadingFloorPlan: Boolean,
    pilotSupported: Boolean,
    pilotLoad: PilotIndoorGraphLoad,
    pilotTargetNode: cn.edu.haut.campus.core.campusgraph.IndoorGraphNode?,
    pilotManualStartNode: cn.edu.haut.campus.core.campusgraph.IndoorGraphNode?,
    pilotRoute: PilotRoutePresentation?,
    options: PilotRouteOptions,
    journey: IndoorJourney?,
    onOptionsChanged: (PilotRouteOptions) -> Unit,
    needsStart: Boolean,
    isLargeFont: Boolean,
    maxDrawerHeight: androidx.compose.ui.unit.Dp,
    onSelectRoom: (GisIndoorRoom?) -> Unit,
    onConfirmRoomForOutdoorRoute: (MapUiAction.ConfirmIndoorRoomForOutdoorRoute) -> Unit,
    onDismiss: () -> Unit,
    onUseOutdoorStart: () -> Unit,
    onUseEntranceStart: (String) -> Unit,
    onSetSelectedRoomAsStart: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .navigationBarsPadding()
            .padding(
                horizontal = SpacingTokens.CardInnerHorizontal,
                vertical = SpacingTokens.Lg
            )
            .semantics { isTraversalGroup = true }
    ) {
        XPeachGlassSurface(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("indoor_bottom_room_sheet"),
            shape = RoundedCornerShape(RadiusTokens.Card),
            containerColor = XPeachTheme.hudSurfaceColor,
            shadowElevation = ElevationTokens.HudSurface,
            contentPadding = PaddingValues(SpacingTokens.CardInnerHorizontal)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = maxDrawerHeight)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
            ) {
                if (selectedRoom != null) {
                    val distanceSuffix = indoorWalkMeters?.let {
                        stringResource(R.string.cis_indoor_room_meta_distance, it)
                    }.orEmpty()
                    val roomHeaderMeta: @Composable () -> Unit = {
                        Column(
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                            ) {
                                Text(
                                    text = selectedRoom.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .testTag("indoor_selected_room_title")
                                        .semantics { heading() }
                                )
                                XPeachStatusDotText(
                                    text = "${selectedRoom.floorLabel} · ${selectedRoom.category.label}",
                                    dotColor = XPeachTheme.readablePrimary
                                )
                            }
                            Text(
                                text = "${building.name} · ${selectedRoom.floorLabel}$distanceSuffix",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    val entranceOnly = pilotSupported && journey != null && journey.leg == null
                    val goHereButton: @Composable (Modifier) -> Unit = { btnModifier ->
                        CampusPrimaryButton(
                            label = if (entranceOnly) "仅到入口" else stringResource(R.string.cis_indoor_action_go_here),
                            leadingIcon = Icons.Default.Navigation,
                            contentDescription = if (entranceOnly) "仅到" + journey?.entranceName
                                else stringResource(R.string.cis_indoor_a11y_go_here, selectedRoom.name),
                            enabled = !isLoadingFloorPlan && (!pilotSupported || journey != null),
                            onClick = {
                                onConfirmRoomForOutdoorRoute(
                                    MapUiAction.ConfirmIndoorRoomForOutdoorRoute(selectedRoom, journey)
                                )
                            },
                            modifier = btnModifier.testTag("indoor_confirm_room_btn")
                        )
                    }

                    if (isLargeFont) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                        ) {
                            roomHeaderMeta()
                            goHereButton(Modifier.fillMaxWidth())
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = SpacingTokens.Md)
                            ) {
                                roomHeaderMeta()
                            }
                            goHereButton(Modifier)
                        }
                    }
                } else {
                    if (isLargeFont) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                        ) {
                            Text(
                                text = stringResource(R.string.cis_indoor_empty_selection_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            CampusOutlinedButton(
                                label = stringResource(R.string.cis_indoor_action_back_map),
                                onClick = onDismiss,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("indoor_bottom_back_btn")
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.cis_indoor_empty_selection_hint),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = SpacingTokens.Md)
                            )
                            CampusOutlinedButton(
                                label = stringResource(R.string.cis_indoor_action_back_map),
                                onClick = onDismiss,
                                modifier = Modifier.testTag("indoor_bottom_back_btn")
                            )
                        }
                    }
                }

                if (pilotSupported) {
                    if (selectedRoom != null && !pilotLoad.loading && !isLoadingFloorPlan &&
                        (pilotRoute == null || pilotManualStartNode != null)) {
                        if (journey == null) Text(
                            "没有可衔接的室外入口。请确认开放入口，或先选取可用入口作为起点。室内手动起点仅用于室内试算。",
                            modifier = Modifier.testTag("pilot_no_entrance")
                        ) else if (journey.leg == null) Text(
                            journey.guidance, modifier = Modifier.testTag("pilot_entrance_only")
                        )
                    }
                    PilotIndoorRouteSection(
                        load = pilotLoad,
                        selectedRoom = selectedRoom,
                        targetNode = pilotTargetNode,
                        manualStartNode = pilotManualStartNode,
                        route = pilotRoute,
                        options = options,
                        onOptionsChanged = onOptionsChanged,
                        needsStart = needsStart,
                        onUseOutdoorStart = onUseOutdoorStart,
                        onUseEntranceStart = onUseEntranceStart,
                        onSetSelectedRoomAsStart = onSetSelectedRoomAsStart
                    )
                }

                // 本层房间门牌快速点选条（全部 >= 48dp 热区）
                if (currentFloorRooms.isNotEmpty()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.cis_indoor_floor_rooms_prefix, selectedFloorIndex + 1),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            softWrap = false
                        )
                        for (room in currentFloorRooms) {
                            XPeachFilterPill(
                                label = room.name,
                                selected = selectedRoom?.id == room.id,
                                onClick = { onSelectRoom(room) },
                                modifier = Modifier
                                    .defaultMinSize(
                                        minWidth = TouchTargetTokens.MinInteractive,
                                        minHeight = TouchTargetTokens.MinInteractive
                                    )
                                    .testTag("indoor_room_pill_${room.id}")
                            )
                        }
                    }
                } else if (!isLoadingFloorPlan) {
                    Text(
                        text = stringResource(R.string.cis_indoor_floor_rooms_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.height(SpacingTokens.None))
            }
        }
    }
}
