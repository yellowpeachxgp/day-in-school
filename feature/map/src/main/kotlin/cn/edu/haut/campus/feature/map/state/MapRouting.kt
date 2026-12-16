package cn.edu.haut.campus.feature.map.state

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import cn.edu.haut.campus.core.location.CampusMapNavigator
import cn.edu.haut.campus.core.location.GisGeoPoint
import cn.edu.haut.campus.core.location.GisIndoorFloorPlan
import cn.edu.haut.campus.core.location.GisIndoorRoom
import cn.edu.haut.campus.core.location.HautOfficialGisClient
import cn.edu.haut.campus.core.location.InAppNavigationPlan
import cn.edu.haut.campus.core.location.UserGeoLocation
import cn.edu.haut.campus.core.model.Building
import cn.edu.haut.campus.core.model.CampusCategory
import cn.edu.haut.campus.feature.map.ui.indoor.PilotIndoorNavigation
import kotlinx.coroutines.isActive

/** 每次请求拥有独立的结果槽。即使切回相同参数，早先的协程也无法写入新槽。 */
@Composable
internal fun <K : Any, V : Any> rememberMapResult(request: K?, load: suspend (K) -> V): V? {
    var result by remember(request) { mutableStateOf<V?>(null) }
    LaunchedEffect(request) {
        if (request != null) {
            val loaded = load(request)
            if (isActive) result = loaded
        }
    }
    return result
}

internal data class MapFloorRequest(val featureId: String, val levelIndex: Int) {
    fun validate(plan: GisIndoorFloorPlan?): GisIndoorFloorPlan? {
        if (plan == null || plan.buildingFeatureId != featureId || plan.levelIndex != levelIndex) return null
        return plan.copy(rooms = plan.rooms.filter { it.levelIndex == levelIndex })
    }
}

internal data class MapFloorResult(val plan: GisIndoorFloorPlan?)

internal fun GisIndoorFloorPlan.roomForQuery(query: String): GisIndoorRoom? {
    val text = query.trim()
    if (text.isBlank()) return null
    val here = rooms.filter { it.levelIndex == levelIndex }
    val named = here.filter { it.name.equals(text, ignoreCase = true) }
    if (named.isNotEmpty()) return named.singleOrNull()
    val code = HautOfficialGisClient.extractCleanRoomCode(text) ?: return null
    return here.singleOrNull { it.name.equals(code, ignoreCase = true) }
}

internal data class MapRouteRequest(
    val campusId: String,
    val destination: Building,
    val buildings: List<Building>,
    val location: UserGeoLocation?,
    val manualOrigin: Building?,
    val floor: MapFloorRequest?,
    val room: GisIndoorRoom?,
    val query: String,
    val useOfficial: Boolean,
    val journey: IndoorJourney? = null
) {
    val indoor = journey?.takeIf {
        PilotIndoorNavigation.supports(destination)
    }?.forTarget(floor, room)
    private val origin = manualOrigin ?: buildings.firstOrNull { it.category == CampusCategory.GATE }
        ?: buildings.firstOrNull()
    private val gps = location.takeIf { manualOrigin == null }
    // 试点楼的点选只是试算。确认前不得把草稿房间送到不支持避让的路线服务。
    private val pilot = PilotIndoorNavigation.supports(destination)
    private val targetRoom = room?.takeIf { !pilot && it.levelIndex == floor?.levelIndex }
    private val label = targetRoom?.name?.takeIf { it.isNotBlank() }
        ?: query.takeIf { !pilot && it.isNotBlank() && floor == null }

    fun localPlan(): InAppNavigationPlan {
        val outdoor = CampusMapNavigator.buildInAppNavigationPlan(
            userLocation = gps,
            fallbackOriginBuilding = origin,
            destinationBuilding = indoor?.entranceTarget(destination) ?: destination,
            allBuildings = buildings,
            rawClassroom = label.takeIf { indoor == null }
        )
        return indoor?.join(outdoor) ?: outdoor
    }

    suspend fun officialPlan(): Pair<InAppNavigationPlan, Boolean> {
        if (indoor != null) return localPlan() to false
        return HautOfficialGisClient.buildOfficialOrFallbackNavigationPlan(
            userLocation = gps,
            fallbackOriginBuilding = origin,
            destinationBuilding = destination,
            allBuildings = buildings,
            rawClassroom = label,
            // 未核对到具体房间时只引导到楼栋，避免把楼栋中心当作室内终点。
            targetFloorIndex = targetRoom?.levelIndex,
            targetRoomCenter = targetRoom?.let { GisGeoPoint(it.centerLat, it.centerLon) }
        )
    }
}

@Composable
internal fun rememberMapNavigation(
    request: MapRouteRequest?,
    load: suspend (MapRouteRequest) -> Pair<InAppNavigationPlan, Boolean> = { it.officialPlan() }
): Pair<InAppNavigationPlan?, Boolean> {
    val local = remember(request) { request?.localPlan() }
    val remote = rememberMapResult(request?.takeIf { it.useOfficial && it.indoor == null }, load)
    val plan = remote?.first
    return if (remote?.second == true && plan != null && local != null &&
        plan.destinationBuilding == local.destinationBuilding && plan.rawClassroom == local.rawClassroom &&
        plan.originLatitude == local.originLatitude && plan.originLongitude == local.originLongitude
    ) plan to true else local to false
}
