package cn.edu.haut.campus.feature.map.state

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.database.decodeOnlineDevicesJson
import cn.edu.haut.campus.core.domain.ClassroomBuildingResolver
import cn.edu.haut.campus.core.location.CampusMapNavigator
import cn.edu.haut.campus.core.location.CampusMapViewportMath
import cn.edu.haut.campus.core.location.GisBuildingFootprint
import cn.edu.haut.campus.core.location.GisCampusVectorDataset
import cn.edu.haut.campus.core.location.GisMapStyleMode
import cn.edu.haut.campus.core.location.GisSearchResultItem
import cn.edu.haut.campus.core.location.HautOfficialGisClient
import cn.edu.haut.campus.core.model.Building
import cn.edu.haut.campus.core.model.BuildingMatchStatus
import cn.edu.haut.campus.core.model.CampusCategory
import cn.edu.haut.campus.core.model.CustomCampusZone
import cn.edu.haut.campus.core.model.CustomCampusZoneCodec
import cn.edu.haut.campus.core.model.GeoPoint
import cn.edu.haut.campus.core.model.SchoolProfile
import cn.edu.haut.campus.feature.map.tiles.CampusTileCache
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.abs

/**
 * 校园地图 Compose 状态 holder。
 *
 * 该函数承接原巨型 Screen 顶部的全部 Flow 聚合、派生状态、防抖搜索、GIS/室内图/路线加载
 * 与 UiAction 处理；它不渲染任何 UI，也不打开 Intent、剪贴板或权限对话框。
 */
@Composable
internal fun rememberMapScreenAssembly(
    repository: CampusRepository,
    initialClassroomQuery: String?,
    activeSchool: SchoolProfile,
    resetTrigger: Int,
    context: Context
): MapScreenAssembly {
    val scope = rememberCoroutineScope()

    var pendingEffect by remember { mutableStateOf<MapUiEffect?>(null) }
    var nextEffectId by remember { mutableStateOf(0L) }
    fun emitEffect(factory: (Long) -> MapUiEffect) {
        nextEffectId += 1L
        pendingEffect = factory(nextEffectId)
    }

    val preferences by repository.campusServicesRepository.preferencesFlow.collectAsState(initial = AppPreferencesState())
    val rules by repository.timetableRepository.rulesFlow.collectAsState(initial = emptyList())
    val exams by repository.examRepository.examSchedulesFlow.collectAsState(initial = emptyList())
    val buildings by repository.timetableRepository.buildingsFlow.collectAsState(initial = emptyList())
    val aliases by repository.timetableRepository.buildingAliasesFlow.collectAsState(initial = emptyList())
    val onlineRooms by repository.campusServicesRepository.utilityOnlineRoomsFlow.collectAsState(initial = emptyList())
    val utilityMeters by repository.campusServicesRepository.utilityMetersFlow.collectAsState(initial = emptyList())
    val utilityReadings by repository.campusServicesRepository.utilityReadingsFlow.collectAsState(initial = emptyList())

    val campusScope = remember(activeSchool, preferences.customCampusZonesJson) {
        MapCampusScope(activeSchool, CustomCampusZoneCodec.decodeList(preferences.customCampusZonesJson))
    }
    val customZones = campusScope.zones

    val initialPlaceTarget = remember(initialClassroomQuery, activeSchool.id) {
        MapPlaceTargetResolver.resolve(initialClassroomQuery, activeSchool.id)
    }
    val initialRoomQuery = initialClassroomQuery.takeIf { initialPlaceTarget == null }
    var placeTarget by remember(initialClassroomQuery, activeSchool.id) { mutableStateOf(initialPlaceTarget) }
    var handledResetTrigger by remember { mutableIntStateOf(resetTrigger) }
    var isFullScreenMap by remember(initialClassroomQuery, activeSchool.id) {
        mutableStateOf(!initialClassroomQuery.isNullOrBlank())
    }
    val trips = remember(repository) { MapTripAccess(context, repository.currentAccountScope) }
    val tripsAvailable = campusScope.hasBuiltInMap && repository.currentAccountScope.schoolId == activeSchool.id
    LaunchedEffect(repository) {
        repository.profileDataWiper.registerBeforeWipeHook("map_day_replay") { trips.clear() }
    }
    var showOfficialWebGisDialog by remember { mutableStateOf(false) }
    var showMapHospitalPharmacyDialog by remember { mutableStateOf(false) }


    var searchQuery by remember(initialClassroomQuery, initialRoomQuery) {
        mutableStateOf(initialRoomQuery.orEmpty())
    }
    var selectedCategory by remember { mutableStateOf<CampusCategory?>(null) }
    // 河南工业大学官方 GIS (gis.haut.edu.cn) 深度集成状态
    var gisStyleMode by remember { mutableStateOf(GisMapStyleMode.OFFICIAL_VECTOR_HYBRID) }
    var gisDataset by remember { mutableStateOf<GisCampusVectorDataset?>(null) }
    // 电子区划自定义圈定校区与校区适配 JSON 导入导出状态
    var isDrawingZoneMode by remember { mutableStateOf(false) }
    var drawingZoneVertices by remember { mutableStateOf<List<GeoPoint>>(emptyList()) }
    var drawingZoneBuildings by remember { mutableStateOf<List<Building>>(emptyList()) }
    var drawingZoneName by remember { mutableStateOf("") }
    var drawingSchoolName by remember { mutableStateOf(activeSchool.displayName) }
    var showZoneImportExportDialog by remember { mutableStateOf(false) }
    var zoneAdaptationJsonInput by remember { mutableStateOf("") }
    var zoneAdaptationFeedback by remember { mutableStateOf<String?>(null) }
    var pendingPinPoint by remember { mutableStateOf<GeoPoint?>(null) }
    var pendingPinName by remember { mutableStateOf("") }

    var hasLocationPermission by remember {
        mutableStateOf(CampusMapNavigator.hasLocationPermission(context))
    }
    var locationRefreshEpoch by remember { mutableIntStateOf(0) }
    var isFollowingUser by remember(initialPlaceTarget) { mutableStateOf(initialClassroomQuery.isNullOrBlank()) }


    // 实时 GPS 定位流与电子罗盘朝向传感器流
    val userLocationFlow = remember(hasLocationPermission, context, locationRefreshEpoch) {
        CampusMapNavigator.observeUserLocation(context)
    }
    val userLocation by userLocationFlow.collectAsState(initial = null)

    val deviceHeadingFlow = remember(context) {
        CampusMapNavigator.observeDeviceHeadingDegrees(context)
    }
    val sensorHeadingDegrees by deviceHeadingFlow.collectAsState(initial = null)
    val effectiveHeadingDegrees = sensorHeadingDegrees ?: userLocation?.bearingDegrees

    // 融合 GPS 电子区划、莲花街/嵩山路围栏与课表教室文本的校区自动识别结果
    val classroomHints = remember(rules, exams, initialRoomQuery) {
        buildList {
            if (!initialRoomQuery.isNullOrBlank()) add(initialRoomQuery)
            rules.forEach { add(it.rawRoom) }
            exams.forEach {
                add(it.rawRoom)
                add(it.campusName)
            }
        }
    }
    val detectedCampus = remember(campusScope, placeTarget, userLocation, classroomHints, preferences.selectedCampusId) {
        campusScope.detect(placeTarget, userLocation, classroomHints, preferences.selectedCampusId)
    }
    val isLianhuajieActive = campusScope.isLianhuajie(detectedCampus)
    val inActiveCampus = userLocation?.let { fix ->
        detectedCampus.customZone?.containsWgs84Point(fix.latitude, fix.longitude)
            ?: (campusScope.hasBuiltInMap &&
                if (isLianhuajieActive) fix.isInsideLianhuajieCampus else fix.isInsideSongshanluCampus)
    } == true

    // 自动加载官方 GIS 莲花街校区室外矢量 GeoJSON 与 55 处校园服务点位
    LaunchedEffect(isLianhuajieActive) {
        if (isLianhuajieActive && gisDataset == null) {
            gisDataset = HautOfficialGisClient.loadCampusDataset(context.cacheDir)
        }
    }

    val activeCampusPolygon = campusScope.polygon(detectedCampus)
    val campusBuildings = remember(campusScope, buildings, detectedCampus) {
        campusScope.buildings(detectedCampus, buildings)
    }

    // 校区改变时同步撤下旧目标和起点，不等待外部请求完成。
    val campusId = detectedCampus.campusId
    val zone = detectedCampus.customZone
    var selectedBuilding by remember(campusId, zone) { mutableStateOf<Building?>(null) }
    var manualOriginBuilding by remember(campusId, zone) { mutableStateOf<Building?>(null) }
    var requestedFloor by remember(campusId, zone) { mutableStateOf<Int?>(null) }
    var inAppNavigationActive by remember(campusId, zone) { mutableStateOf(true) }
    var expandRouteSteps by remember(campusId, zone) { mutableStateOf(false) }
    var showIndoorSecondaryMap by remember(campusId, zone) { mutableStateOf(false) }

    var confirmedJourney by remember(campusId, zone) { mutableStateOf<IndoorJourney?>(null) }

    fun selectDestination(building: Building?, query: String = "", floor: Int? = null) {
        confirmedJourney = null
        selectedBuilding = building
        requestedFloor = floor
        searchQuery = query
        showIndoorSecondaryMap = false
        expandRouteSteps = false
        inAppNavigationActive = true
    }

    val resolution = remember(searchQuery, selectedBuilding, campusBuildings, aliases, detectedCampus.campusId) {
        if (selectedBuilding != null || searchQuery.isBlank() || campusBuildings.isEmpty()) null
        else ClassroomBuildingResolver.resolve(
            rawRoom = searchQuery,
            buildings = campusBuildings,
            aliases = if (detectedCampus.customZone == null) aliases else emptyList(),
            campusContext = detectedCampus.campusId
        )
    }

    // 真实地图视口中心（GCJ-02 坐标）与缩放级别
    val defaultCenterGcj = remember(detectedCampus.centerLatitude, detectedCampus.centerLongitude) {
        CampusMapNavigator.wgs84ToGcj02(detectedCampus.centerLatitude, detectedCampus.centerLongitude)
    }
    var mapCenterLatGcj by remember(detectedCampus.campusId) { mutableStateOf(defaultCenterGcj.first) }
    var mapCenterLonGcj by remember(detectedCampus.campusId) { mutableStateOf(defaultCenterGcj.second) }
    var mapZoom by remember(detectedCampus.campusId) { mutableFloatStateOf(16.3f) }

    val placeBuilding = remember(placeTarget, campusBuildings) { placeTarget?.buildingIn(campusBuildings) }
    LaunchedEffect(placeBuilding) {
        if (placeBuilding != null && selectedBuilding == null && searchQuery.isBlank()) {
            selectDestination(placeBuilding)
            isFollowingUser = false
            val (lat, lon) = CampusMapNavigator.wgs84ToGcj02(placeBuilding.latitude, placeBuilding.longitude)
            mapCenterLatGcj = lat
            mapCenterLonGcj = lon
            mapZoom = 17.4f
        }
    }

    LaunchedEffect(campusScope.available, isDrawingZoneMode, userLocation != null) {
        if (!campusScope.available && isDrawingZoneMode && userLocation != null) {
            mapCenterLatGcj = defaultCenterGcj.first
            mapCenterLonGcj = defaultCenterGcj.second
        }
    }

    // 当处于定位跟随模式时，用户坐标变化即实时同步更新地图视口中心
    LaunchedEffect(userLocation?.latitude, userLocation?.longitude, isFollowingUser) {
        val loc = userLocation
        if (isFollowingUser && loc != null && inActiveCampus) {
            val (glat, glon) = CampusMapNavigator.wgs84ToGcj02(loc.latitude, loc.longitude)
            mapCenterLatGcj = glat
            mapCenterLonGcj = glon
        }
    }

    LaunchedEffect(resetTrigger) {
        if (resetTrigger > 0 && resetTrigger != handledResetTrigger) {
            handledResetTrigger = resetTrigger
            placeTarget = null
            isFullScreenMap = false
            expandRouteSteps = false
            manualOriginBuilding = null
            selectDestination(null)
            trips.close()
            isFollowingUser = true
            locationRefreshEpoch++
            if (inActiveCampus) {
                val (glat, glon) = CampusMapNavigator.wgs84ToGcj02(
                    userLocation!!.latitude,
                    userLocation!!.longitude
                )
                mapCenterLatGcj = glat
                mapCenterLonGcj = glon
                mapZoom = 16.6f
            } else {
                mapCenterLatGcj = defaultCenterGcj.first
                mapCenterLonGcj = defaultCenterGcj.second
                mapZoom = 16.3f
            }
        }
    }

    // 用户已手选后不再接受先前搜索的自动匹配；模糊结果只供选择。
    val searchRequest = searchQuery.trim().takeIf {
        it.isNotBlank() && isLianhuajieActive && selectedBuilding == null
    }?.let { Triple(it, gisDataset, campusBuildings) }
    val officialSearchResults = rememberMapResult(searchRequest) { (query, dataset, pool) ->
        delay(180L)
        HautOfficialGisClient.searchOfficialGis(query, dataset, pool)
    }.orEmpty()
    val exactLocal = resolution?.takeIf { it.status == BuildingMatchStatus.EXACT_VERIFIED }?.building
    val exactOfficial = officialSearchResults.singleOrNull {
        (it.name.equals(searchQuery.trim(), ignoreCase = true) ||
            it.name == HautOfficialGisClient.extractCleanRoomCode(searchQuery)) &&
            (exactLocal == null || it.matchedBuildingId == exactLocal.id)
    }
    val matchedBuilding = exactLocal ?: campusBuildings.firstOrNull { it.id == exactOfficial?.matchedBuildingId }
    LaunchedEffect(matchedBuilding, searchQuery) {
        if (matchedBuilding != null && selectedBuilding == null) {
            isFollowingUser = false
            val (lat, lon) = CampusMapNavigator.wgs84ToGcj02(matchedBuilding.latitude, matchedBuilding.longitude)
            mapCenterLatGcj = lat
            mapCenterLonGcj = lon
            mapZoom = mapZoom.coerceAtLeast(17.4f)
        }
    }

    val filteredBuildings = remember(campusBuildings, selectedCategory, searchQuery, resolution) {
        campusBuildings.filter { b ->
            val catOk = selectedCategory == null || b.category == selectedCategory
            val textOk = searchQuery.isBlank() ||
                b.name.contains(searchQuery, ignoreCase = true) ||
                b.shortName.contains(searchQuery, ignoreCase = true) ||
                b.description.contains(searchQuery, ignoreCase = true) ||
                resolution?.building?.id == b.id
            catOk && textOk
        }
    }

    val targetBuilding = selectedBuilding ?: matchedBuilding

    // 当前选中楼宇对应的官方 GIS 建筑轮廓与楼层信息
    val activeBuildingFootprint: GisBuildingFootprint? = remember(targetBuilding, gisDataset, isLianhuajieActive) {
        if (targetBuilding == null || !isLianhuajieActive) null
        else {
            val resolved = HautOfficialGisClient.resolveFeatureIdForBuilding(targetBuilding, gisDataset)
            val fid = resolved?.first
            val fromDataset = gisDataset?.buildings?.firstOrNull {
                it.featureId == fid || it.matchedBuildingId == targetBuilding.id
            }
            fromDataset ?: if (fid != null) {
                GisBuildingFootprint(
                    featureId = fid,
                    polygonId = null,
                    name = targetBuilding.name,
                    alias = targetBuilding.shortName,
                    minLevelIndex = 0,
                    maxLevelIndex = resolved.second,
                    description = targetBuilding.description,
                    centerLat = targetBuilding.latitude,
                    centerLon = targetBuilding.longitude,
                    outerRing = emptyList(),
                    matchedBuildingId = targetBuilding.id
                )
            } else null
        }
    }

    val floorRequest = activeBuildingFootprint?.takeIf { it.hasIndoorFloors }?.let { fp ->
        val index = requestedFloor ?: exactOfficial?.levelIndex
            ?: HautOfficialGisClient.inferFloorIndexFromRoomQuery(searchQuery, fp.maxLevelIndex)
            ?: fp.minLevelIndex
        val levels = fp.floorOptions
        MapFloorRequest(fp.featureId, index.coerceIn(levels.first().first, levels.last().first))
    }
    val selectedIndoorFloorIndex = floorRequest?.levelIndex ?: 0
    val floorResult = rememberMapResult(floorRequest) { request ->
        val plan = HautOfficialGisClient.loadIndoorFloorPlan(context.cacheDir, request.featureId, request.levelIndex)
        MapFloorResult(request.validate(plan))
    }
    val isLoadingIndoorFloorPlan = floorRequest != null && floorResult == null
    val activeIndoorFloorPlan = floorResult?.plan
    var selectedIndoorRoom by remember(targetBuilding, floorRequest, activeIndoorFloorPlan, searchQuery) {
        mutableStateOf(confirmedJourney?.room?.takeIf {
            confirmedJourney?.floor == floorRequest && activeIndoorFloorPlan?.rooms?.contains(it) == true
        } ?: activeIndoorFloorPlan?.roomForQuery(searchQuery))
    }

    val routeRequest = targetBuilding?.let { destination ->
        MapRouteRequest(
            campusId = campusId,
            destination = destination,
            buildings = campusBuildings,
            location = userLocation?.takeIf { manualOriginBuilding == null && inActiveCampus && it.accuracyMeters <= 90f },
            manualOrigin = manualOriginBuilding,
            floor = floorRequest,
            room = selectedIndoorRoom,
            query = searchQuery,
            useOfficial = isLianhuajieActive && inAppNavigationActive && !isDrawingZoneMode,
            journey = confirmedJourney
        )
    }
    val (navigationPlan, isOfficialRouteActive) = rememberMapNavigation(routeRequest)

    // 统一处理用户点击某条官方 GIS 搜索结果（教室/实验室/楼宇/服务点位）
    fun handleSelectGisSearchResult(item: GisSearchResultItem, openSecondaryIndoorMap: Boolean = item.isIndoorRoom) {
        val matchedB = campusBuildings.firstOrNull { it.id == item.matchedBuildingId }
        if (item !in officialSearchResults) return
        val building = matchedB ?: Building(
            id = "gis_${item.id}",
            campusId = "lianhuajie",
            name = item.buildingName ?: item.name,
            shortName = item.name.take(8),
            latitude = item.latitude,
            longitude = item.longitude,
            category = CampusCategory.TEACHING_BUILDING,
            entrances = listOf("主入口"),
            description = item.subtitle,
            verifiedAt = LocalDate.now()
        )
        selectDestination(building, if (item.isIndoorRoom) item.name else "", item.levelIndex)
        isFollowingUser = false
        inAppNavigationActive = true
        val (glat, glon) = CampusMapNavigator.wgs84ToGcj02(item.latitude, item.longitude)
        mapCenterLatGcj = glat
        mapCenterLonGcj = glon
        mapZoom = 17.0f
        if (openSecondaryIndoorMap && item.isIndoorRoom) {
            showIndoorSecondaryMap = true
        }
    }

    val zoneAdaptationExportJson = remember(detectedCampus, campusBuildings, customZones, drawingZoneVertices, drawingZoneName, drawingZoneBuildings) {
        when {
            drawingZoneVertices.size >= 3 -> {
                val avgLat = drawingZoneVertices.map { it.latitude }.average()
                val avgLng = drawingZoneVertices.map { it.longitude }.average()
                CustomCampusZoneCodec.encodeZone(
                    CustomCampusZone(
                        campusId = "custom-${(drawingZoneName.ifBlank { "我的校区" }).hashCode().toUInt().toString(16)}",
                        campusName = drawingZoneName.ifBlank { "我的自定义校区" },
                        schoolName = drawingSchoolName.ifBlank { activeSchool.displayName },
                        centerLatitude = avgLat,
                        centerLongitude = avgLng,
                        polygonVertices = drawingZoneVertices,
                        buildings = drawingZoneBuildings
                    ),
                    pretty = true
                )
            }
            detectedCampus.customZone != null -> {
                CustomCampusZoneCodec.encodeZone(detectedCampus.customZone!!, pretty = true)
            }
            customZones.isNotEmpty() -> {
                CustomCampusZoneCodec.encodeList(customZones, pretty = true)
            }
            !campusScope.hasBuiltInMap -> ""
            else -> {
                val isSongshan = detectedCampus.campusId.contains("songshan", ignoreCase = true)
                CustomCampusZoneCodec.encodeZone(
                    CustomCampusZone(
                        campusId = detectedCampus.campusId,
                        campusName = detectedCampus.campusName,
                        schoolName = activeSchool.displayName,
                        centerLatitude = detectedCampus.centerLatitude,
                        centerLongitude = detectedCampus.centerLongitude,
                        polygonVertices = if (isSongshan) {
                            ClassroomBuildingResolver.HAUT_SONGSHANLU_POLYGON
                        } else {
                            ClassroomBuildingResolver.HAUT_LIANHUAJIE_POLYGON
                        },
                        buildings = campusBuildings.take(8)
                    ),
                    pretty = true
                )
            }
        }
    }

    val (elecBadge, elecSub) = remember(onlineRooms, utilityMeters, utilityReadings) {
        if (onlineRooms.isNotEmpty()) {
            val room = onlineRooms.first()
            val firstDev = decodeOnlineDevicesJson(room.devicesJson).firstOrNull()
            val b = firstDev?.balanceRaw?.takeIf { it.isNotBlank() } ?: "已绑定"
            b to room.roomName
        } else if (utilityMeters.isNotEmpty()) {
            val meter = utilityMeters.first()
            val latest = utilityReadings.filter { it.meterId == meter.id }
                .maxByOrNull { it.recordedAtEpochMs }
            val b = if (latest != null) "${latest.value}${meter.unit}" else "记录"
            b to "${meter.roomName} · ${meter.name}"
        } else {
            "电费" to "剩余电量与用电记录"
        }
    }

    val onAction: (MapUiAction) -> Unit = { action ->
        when (action) {
            is MapUiAction.SetFullScreenMap -> isFullScreenMap = action.enabled
            is MapUiAction.SetDayReplayEnabled -> if (tripsAvailable) trips.changeReplay(action.enabled)
            MapUiAction.OpenCommuteComparison -> if (tripsAvailable) trips.open(MapTripMode.COMPARE)
            MapUiAction.OpenDayReplay -> if (tripsAvailable) trips.open(MapTripMode.REPLAY)
            MapUiAction.CloseDayReplay -> trips.close()
            is MapUiAction.SetOfficialWebGisDialogVisible -> showOfficialWebGisDialog = action.visible
            is MapUiAction.SetHospitalPharmacyDialogVisible -> showMapHospitalPharmacyDialog = action.visible
            is MapUiAction.SetIndoorSecondaryMapVisible -> {
                showIndoorSecondaryMap = action.visible
                if (!action.visible) {
                    // 取消试算时回到上次确认的行程，不让草稿楼层或房间覆盖导航。
                    confirmedJourney?.let { trip ->
                        requestedFloor = trip.floor.levelIndex
                        searchQuery = if (trip.leg == null) "" else trip.room.name
                        selectedIndoorRoom = trip.room.takeIf { activeIndoorFloorPlan?.rooms?.contains(it) == true }
                    }
                }
            }
            is MapUiAction.UpdateSearchQuery -> selectDestination(null, action.value)
            MapUiAction.ClearSearchQuery -> selectDestination(null)
            is MapUiAction.SelectCategory -> selectedCategory = action.category
            is MapUiAction.SelectGisSearchResult -> handleSelectGisSearchResult(
                item = action.item,
                openSecondaryIndoorMap = action.openSecondaryIndoorMap
            )
            is MapUiAction.SetSelectedBuilding -> {
                if (confirmedJourney == null || action.building != targetBuilding) selectDestination(action.building)
            }
            is MapUiAction.SetManualOriginBuilding -> {
                manualOriginBuilding = action.building
                expandRouteSteps = false
            }
            is MapUiAction.SetInAppNavigationActive -> inAppNavigationActive = action.active
            is MapUiAction.SetExpandRouteSteps -> expandRouteSteps = action.expanded
            is MapUiAction.SetDrawingZoneMode -> isDrawingZoneMode = action.enabled
            is MapUiAction.UpdateDrawingZoneVertices -> drawingZoneVertices = action.vertices
            is MapUiAction.UpdateDrawingZoneBuildings -> drawingZoneBuildings = action.buildings
            is MapUiAction.SetZoneAdaptationFeedback -> zoneAdaptationFeedback = action.value
            is MapUiAction.SetPendingPinPoint -> pendingPinPoint = action.point
            is MapUiAction.SetHasLocationPermission -> hasLocationPermission = action.granted
            is MapUiAction.SetFollowingUser -> isFollowingUser = action.following
            is MapUiAction.UpdateLocationRefreshEpoch -> locationRefreshEpoch = action.value
            is MapUiAction.UpdateMapCenterLatGcj -> mapCenterLatGcj = action.value
            is MapUiAction.UpdateMapCenterLonGcj -> mapCenterLonGcj = action.value
            is MapUiAction.UpdateMapZoom -> mapZoom = action.value
            is MapUiAction.SelectBuilding -> {
                if (action.building != targetBuilding || (action.clearIndoorSelection && confirmedJourney == null)) {
                    selectDestination(action.building)
                }
                if (action.centerOnBuilding) {
                    val (glat, glon) = CampusMapNavigator.wgs84ToGcj02(action.building.latitude, action.building.longitude)
                    mapCenterLatGcj = glat
                    mapCenterLonGcj = glon
                }
                action.zoom?.let { mapZoom = it }
                action.fullScreenMap?.let { isFullScreenMap = it }
                action.followUser?.let { isFollowingUser = it }
                if (action.activateNavigation) inAppNavigationActive = true
                if (action.openIndoorSecondaryMap) showIndoorSecondaryMap = true
            }
            is MapUiAction.SelectCampus -> {
                placeTarget = null
                selectDestination(null)
                manualOriginBuilding = null
                showOfficialWebGisDialog = false
                scope.launch { repository.campusServicesRepository.setSelectedCampusId(action.campusId) }
            }
            is MapUiAction.SelectGisStyleMode -> {
                if (action.mode == GisMapStyleMode.OFFICIAL_25D_2026) {
                    CampusTileCache.clearFailureCooldowns()
                }
                gisStyleMode = action.mode
            }
            MapUiAction.StartCustomZoneDrawing -> {
                if (!campusScope.available && userLocation == null) {
                    if (!hasLocationPermission) emitEffect { id -> MapUiEffect.RequestLocationPermission(id) }
                    else locationRefreshEpoch++
                }
                isDrawingZoneMode = true
                drawingZoneVertices = emptyList()
                drawingZoneBuildings = emptyList()
                isFullScreenMap = true
            }
            MapUiAction.ToggleCustomZoneDrawing -> {
                isDrawingZoneMode = !isDrawingZoneMode
                if (isDrawingZoneMode && drawingZoneVertices.isEmpty()) {
                    drawingZoneName = ""
                    drawingZoneBuildings = emptyList()
                }
            }
            is MapUiAction.UpdateDrawingZoneName -> drawingZoneName = action.value
            is MapUiAction.AddDrawingZoneVertex -> {
                if (isDrawingZoneMode) {
                    drawingZoneVertices = drawingZoneVertices + action.point
                }
            }
            MapUiAction.UndoDrawingZoneVertex -> {
                drawingZoneVertices = drawingZoneVertices.dropLast(1)
            }
            MapUiAction.AddPendingPinAtCenter -> {
                val (wLat, wLon) = CampusMapNavigator.gcj02ToWgs84(mapCenterLatGcj, mapCenterLonGcj)
                pendingPinPoint = GeoPoint(wLat, wLon)
            }
            is MapUiAction.UpdatePendingPinName -> pendingPinName = action.value
            MapUiAction.ConfirmPendingPin -> {
                val pt = pendingPinPoint
                if (pt != null) {
                    val name = pendingPinName.trim().ifBlank { "自定义教学楼${drawingZoneBuildings.size + 1}" }
                    val newBuilding = Building(
                        id = "custom_b_${System.currentTimeMillis()}",
                        campusId = "custom",
                        name = name,
                        shortName = name.take(6),
                        latitude = pt.latitude,
                        longitude = pt.longitude,
                        category = CampusCategory.TEACHING_BUILDING,
                        entrances = listOf("正门"),
                        description = drawingZoneName.ifBlank { "自定义校区" },
                        verifiedAt = LocalDate.now()
                    )
                    drawingZoneBuildings = drawingZoneBuildings + newBuilding
                    pendingPinName = ""
                    pendingPinPoint = null
                }
            }
            MapUiAction.DismissPendingPin -> pendingPinPoint = null
            MapUiAction.SaveCustomZone -> {
                val name = drawingZoneName.trim().ifBlank { "自定义校区${customZones.size + 1}" }
                val id = "custom-${name.hashCode().toUInt().toString(16)}"
                val avgLat = drawingZoneVertices.map { it.latitude }.average()
                val avgLng = drawingZoneVertices.map { it.longitude }.average()
                val newZone = CustomCampusZone(
                    campusId = id,
                    campusName = name,
                    schoolName = activeSchool.displayName,
                    centerLatitude = avgLat,
                    centerLongitude = avgLng,
                    polygonVertices = drawingZoneVertices,
                    buildings = drawingZoneBuildings.map { it.copy(campusId = id) }
                )
                val merged = (listOf(newZone) + customZones).distinctBy { it.campusId }
                scope.launch {
                    repository.campusServicesRepository.saveCustomCampusZonesJson(
                        CustomCampusZoneCodec.encodeList(campusScope.replaceZones(merged), pretty = false)
                    )
                    repository.campusServicesRepository.setSelectedCampusId(id)
                    isDrawingZoneMode = false
                }
            }
            MapUiAction.PrepareZoneImportExport -> {
                zoneAdaptationFeedback = null
                zoneAdaptationJsonInput = ""
                showZoneImportExportDialog = true
            }
            is MapUiAction.SetZoneImportExportVisible -> showZoneImportExportDialog = action.visible
            is MapUiAction.UpdateZoneAdaptationJsonInput -> zoneAdaptationJsonInput = action.value
            MapUiAction.CopyZoneAdaptationJson -> {
                val textToCopy = zoneAdaptationJsonInput.ifBlank { zoneAdaptationExportJson }
                zoneAdaptationFeedback = "已复制到剪贴板"
                emitEffect { id ->
                    MapUiEffect.CopyText(
                        id = id,
                        label = "campus_zone_json",
                        text = textToCopy
                    )
                }
            }
            MapUiAction.ClearCustomZones -> {
                scope.launch {
                    repository.campusServicesRepository.saveCustomCampusZonesJson(
                        CustomCampusZoneCodec.encodeList(campusScope.replaceZones(emptyList()), pretty = false)
                    )
                    repository.campusServicesRepository.setSelectedCampusId("auto")
                    zoneAdaptationFeedback = "已清空自定义校区"
                }
            }
            MapUiAction.ImportZoneAdaptationJson -> {
                val raw = zoneAdaptationJsonInput.ifBlank { zoneAdaptationExportJson }
                val parsed = CustomCampusZoneCodec.decodeList(raw)
                if (parsed.any { !campusScope.belongsHere(it) }) {
                    zoneAdaptationFeedback = "请核对校区所属学校和校区编号，再导入当前学校的配置"
                } else if (parsed.isEmpty()) {
                    zoneAdaptationFeedback = "配置格式无效，请检查后重试"
                } else {
                    val merged = (parsed + customZones).distinctBy { it.campusId }
                    scope.launch {
                        repository.campusServicesRepository.saveCustomCampusZonesJson(
                            CustomCampusZoneCodec.encodeList(campusScope.replaceZones(merged), pretty = false)
                        )
                        repository.campusServicesRepository.setSelectedCampusId(parsed.first().campusId)
                        zoneAdaptationFeedback = "已导入「${parsed.first().campusName}」（${parsed.first().buildings.size} 处建筑）"
                        showZoneImportExportDialog = false
                    }
                }
            }
            is MapUiAction.ViewportChanged -> {
                if (action.fromFullScreenMap &&
                    (abs(action.centerLatGcj - mapCenterLatGcj) > 1e-5 || abs(action.centerLonGcj - mapCenterLonGcj) > 1e-5)
                ) {
                    isFollowingUser = false
                }
                mapCenterLatGcj = action.centerLatGcj
                mapCenterLonGcj = action.centerLonGcj
                mapZoom = if (action.fromFullScreenMap) action.zoom else CampusMapViewportMath.clampZoom(action.zoom)
                if (action.fromFullScreenMap && expandRouteSteps) {
                    expandRouteSteps = false
                }
            }
            MapUiAction.ZoomIn -> mapZoom = CampusMapViewportMath.zoomInByButton(mapZoom)
            MapUiAction.ZoomOut -> mapZoom = CampusMapViewportMath.zoomOutByButton(mapZoom)
            MapUiAction.ShowRouteOverview -> {
                isFollowingUser = false
                if (navigationPlan != null) {
                    val (origLat, origLon) = CampusMapNavigator.wgs84ToGcj02(
                        navigationPlan.originLatitude,
                        navigationPlan.originLongitude
                    )
                    val (destLat, destLon) = CampusMapNavigator.wgs84ToGcj02(
                        navigationPlan.destinationBuilding.latitude,
                        navigationPlan.destinationBuilding.longitude
                    )
                    mapCenterLatGcj = (origLat + destLat) / 2.0
                    mapCenterLonGcj = (origLon + destLon) / 2.0
                    mapZoom = 15.4f
                } else {
                    mapCenterLatGcj = defaultCenterGcj.first
                    mapCenterLonGcj = defaultCenterGcj.second
                    mapZoom = 15.6f
                }
            }
            MapUiAction.LocateUser -> {
                if (!hasLocationPermission) {
                    emitEffect { id -> MapUiEffect.RequestLocationPermission(id) }
                } else {
                    manualOriginBuilding = null
                    isFollowingUser = true
                    locationRefreshEpoch++
                    if (inActiveCampus
                    ) {
                        val (glat, glon) = CampusMapNavigator.wgs84ToGcj02(
                            userLocation!!.latitude,
                            userLocation!!.longitude
                        )
                        mapCenterLatGcj = glat
                        mapCenterLonGcj = glon
                        mapZoom = 16.9f
                    } else {
                        mapCenterLatGcj = defaultCenterGcj.first
                        mapCenterLonGcj = defaultCenterGcj.second
                        mapZoom = 16.3f
                    }
                }
            }
            MapUiAction.FollowUser -> {
                if (!hasLocationPermission) {
                    emitEffect { id -> MapUiEffect.RequestLocationPermission(id) }
                } else {
                    isFollowingUser = true
                    locationRefreshEpoch++
                }
            }
            is MapUiAction.LocationPermissionResult -> {
                hasLocationPermission = action.anyPermissionGranted || CampusMapNavigator.hasLocationPermission(context)
                isFollowingUser = true
                locationRefreshEpoch++
            }
            MapUiAction.RefreshLocationPermission -> {
                hasLocationPermission = CampusMapNavigator.hasLocationPermission(context)
                locationRefreshEpoch++
            }
            is MapUiAction.SelectIndoorFloor -> if (selectedIndoorFloorIndex != action.floorIndex) {
                selectedBuilding = targetBuilding
                searchQuery = ""
                requestedFloor = action.floorIndex
                selectedIndoorRoom = null
                expandRouteSteps = false
            }
            is MapUiAction.SelectIndoorRoom -> {
                val room = action.room
                if (room == null || activeIndoorFloorPlan?.rooms?.contains(room) == true) {
                    selectedIndoorRoom = room
                    expandRouteSteps = false
                }
            }
            is MapUiAction.ConfirmIndoorRoomForOutdoorRoute -> {
                if (showIndoorSecondaryMap && activeIndoorFloorPlan?.rooms?.contains(action.room) == true &&
                    targetBuilding != null && selectedIndoorRoom == action.room &&
                    action.matchesTarget(targetBuilding, floorRequest)
                ) {
                    selectDestination(targetBuilding, action.routeQuery, action.room.levelIndex)
                    confirmedJourney = action.journey
                    selectedIndoorRoom = action.room
                    isFullScreenMap = true
                }
            }
            is MapUiAction.ConfirmBuildingCandidate -> if (action.candidate in campusBuildings) {
                val rawRoom = searchQuery
                selectDestination(action.candidate, rawRoom)
                isFollowingUser = false
                val (lat, lon) = CampusMapNavigator.wgs84ToGcj02(action.candidate.latitude, action.candidate.longitude)
                mapCenterLatGcj = lat
                mapCenterLonGcj = lon
                // 保存别名的完成顺序不能重新选中旧目标。
                scope.launch {
                    repository.timetableRepository.confirmBuildingAliasForRoom(
                        rawRoom = rawRoom,
                        buildingId = action.candidate.id,
                        activeCampusId = campusId
                    )
                }
            }
            is MapUiAction.SelectOriginBuilding -> {
                manualOriginBuilding = action.building
                expandRouteSteps = false
                if (action.building == null) {
                    isFollowingUser = true
                    locationRefreshEpoch++
                } else {
                    isFollowingUser = false
                }
                inAppNavigationActive = true
            }
            MapUiAction.ToggleRouteSteps -> expandRouteSteps = !expandRouteSteps
            MapUiAction.ToggleInAppNavigation -> {
                inAppNavigationActive = !inAppNavigationActive
                expandRouteSteps = false
            }
            MapUiAction.OpenExternalMap -> {
                (navigationPlan?.destinationBuilding ?: targetBuilding)?.let { target ->
                    emitEffect { id -> MapUiEffect.OpenWalkingNavigation(id, target) }
                }
            }
            MapUiAction.OpenOfficialGisExternalBrowser -> emitEffect { id ->
                MapUiEffect.OpenUrl(id, HautOfficialGisClient.OFFICIAL_GIS_WEB_URL)
            }
            is MapUiAction.OpenUrl -> emitEffect { id -> MapUiEffect.OpenUrl(id, action.url) }
            MapUiAction.NavigateToElectricity -> emitEffect { id ->
                MapUiEffect.Navigate(id, MapNavigationDestination.ELECTRICITY)
            }
            MapUiAction.NavigateToEmptyClassrooms -> emitEffect { id ->
                MapUiEffect.Navigate(id, MapNavigationDestination.EMPTY_CLASSROOMS)
            }
            MapUiAction.NavigateToCommunity -> emitEffect { id ->
                MapUiEffect.Navigate(id, MapNavigationDestination.COMMUNITY)
            }
            MapUiAction.NavigateToCompetitions -> emitEffect { id ->
                MapUiEffect.Navigate(id, MapNavigationDestination.COMPETITIONS)
            }
            MapUiAction.NavigateToSchoolCenter -> emitEffect { id ->
                MapUiEffect.Navigate(id, MapNavigationDestination.SCHOOL_CENTER)
            }
            MapUiAction.NavigateToHospitalPharmacy -> emitEffect { id ->
                MapUiEffect.Navigate(id, MapNavigationDestination.HOSPITAL_PHARMACY)
            }
        }
    }

    val state = MapUiState(
        activeSchool = activeSchool,
        preferences = preferences,
        mapProviderAvailable = campusScope.hasBuiltInMap,
        selectedCampusPreferenceId = placeTarget?.campusId?.value ?: preferences.selectedCampusId,
        communityClubCount = preferences.campusCommunityCatalog.clubs.size,
        communityCompetitionCount = preferences.campusCommunityCatalog.competitions.size,
        electricityBadge = elecBadge,
        electricitySubtitle = elecSub,
        isFullScreenMap = isFullScreenMap && (campusScope.available || (isDrawingZoneMode && userLocation != null)),
        tripMode = trips.mode.takeIf { tripsAvailable },
        dayReplayEnabled = tripsAvailable && trips.replayEnabled,
        showOfficialWebGisDialog = isLianhuajieActive && showOfficialWebGisDialog,
        showMapHospitalPharmacyDialog = showMapHospitalPharmacyDialog,
        searchQuery = searchQuery,
        selectedCategory = selectedCategory,
        selectedBuilding = targetBuilding,
        manualOriginBuilding = manualOriginBuilding,
        inAppNavigationActive = inAppNavigationActive,
        expandRouteSteps = expandRouteSteps,
        gisStyleMode = gisStyleMode,
        gisDataset = gisDataset.takeIf { isLianhuajieActive },
        selectedIndoorFloorIndex = selectedIndoorFloorIndex,
        activeIndoorFloorPlan = activeIndoorFloorPlan,
        isLoadingIndoorFloorPlan = isLoadingIndoorFloorPlan,
        selectedIndoorRoom = selectedIndoorRoom,
        showIndoorSecondaryMap = showIndoorSecondaryMap,
        indoorJourney = routeRequest?.indoor,
        officialSearchResults = officialSearchResults,
        isOfficialRouteActive = isOfficialRouteActive,
        isDrawingZoneMode = isDrawingZoneMode,
        drawingZoneVertices = drawingZoneVertices,
        drawingZoneBuildings = drawingZoneBuildings,
        drawingZoneName = drawingZoneName,
        drawingSchoolName = drawingSchoolName,
        showZoneImportExportDialog = showZoneImportExportDialog,
        zoneAdaptationJsonInput = zoneAdaptationJsonInput,
        zoneAdaptationFeedback = zoneAdaptationFeedback,
        zoneAdaptationExportJson = zoneAdaptationExportJson,
        pendingPinPoint = pendingPinPoint,
        pendingPinName = pendingPinName,
        hasLocationPermission = hasLocationPermission,
        isFollowingUser = isFollowingUser,
        userLocation = userLocation,
        effectiveHeadingDegrees = effectiveHeadingDegrees,
        customZones = customZones,
        detectedCampus = detectedCampus,
        isLianhuajieActive = isLianhuajieActive,
        activeCampusPolygon = activeCampusPolygon,
        allBuildings = campusBuildings,
        campusBuildings = campusBuildings,
        filteredBuildings = filteredBuildings,
        targetBuilding = targetBuilding,
        resolution = resolution,
        activeBuildingFootprint = activeBuildingFootprint,
        navigationPlan = navigationPlan,
        mapCenterLatGcj = mapCenterLatGcj,
        mapCenterLonGcj = mapCenterLonGcj,
        mapZoom = mapZoom,
        defaultCenterLatGcj = defaultCenterGcj.first,
        defaultCenterLonGcj = defaultCenterGcj.second
    )

    return MapScreenAssembly(
        state = state,
        onAction = onAction,
        pendingEffect = pendingEffect,
        consumeEffect = { pendingEffect = null }
    )
}
