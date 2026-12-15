package cn.edu.haut.campus.feature.selectionsandbox

import cn.edu.haut.campus.core.domain.ClassroomBuildingResolver
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.location.CampusMapProviderRegistry
import cn.edu.haut.campus.core.model.Building
import cn.edu.haut.campus.core.model.BuildingAlias
import cn.edu.haut.campus.core.model.BuildingMatchStatus
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.selectionsandbox.SandboxLocationResolver
import cn.edu.haut.campus.core.solver.SolverLocation
import cn.edu.haut.campus.core.solver.TravelTimeEstimate
import cn.edu.haut.campus.core.solver.TravelTimeMatrix
import java.util.concurrent.ConcurrentHashMap

/** 只采用当前学校可解析的楼宇和离线路网。未知位置不借用其他校区的坐标。 */
internal class CampusTravel(
    private val school: SchoolId,
    private val buildings: List<Building>,
    private val aliases: List<BuildingAlias>
) : SandboxLocationResolver, TravelTimeMatrix {
    private val maps = CampusMapProviderRegistry()
    private val cache = ConcurrentHashMap<Pair<String, String>, TravelTimeEstimate>()
    private fun campus(building: Building): CampusId = when {
        school == SchoolDirectory.HAUT_SCHOOL_ID && building.campusId == "lianhuajie" -> SchoolDirectory.HAUT_LIANHUAJIE_CAMPUS_ID
        school == SchoolDirectory.HAUT_SCHOOL_ID && building.campusId == "songshanlu" -> SchoolDirectory.HAUT_SONGSHANLU_CAMPUS_ID
        else -> CampusId(building.campusId)
    }

    override fun resolve(rawLocation: String?): SolverLocation? {
        val room = rawLocation?.trim()?.takeIf { it.isNotBlank() } ?: return null
        val exact = buildings.singleOrNull { room == it.name || room == it.shortName || room == it.id }
        val building = exact ?: ClassroomBuildingResolver.resolve(room, buildings, aliases)
            .takeIf { it.status == BuildingMatchStatus.EXACT_VERIFIED }?.building
        return if (building != null && building.campusId.isNotBlank()) {
            SolverLocation(campus(building), building.id, room)
        } else SolverLocation(room = room)
    }

    override fun estimate(from: SolverLocation, to: SolverLocation): TravelTimeEstimate {
        fun find(point: SolverLocation) = buildings.singleOrNull {
            it.id == point.buildingId && it.campusId.isNotBlank() &&
                (point.campusId == null || point.campusId == campus(it) || point.campusId?.value == it.campusId)
        }
        val origin = find(from) ?: return TravelTimeEstimate.Unknown
        val destination = find(to) ?: return TravelTimeEstimate.Unknown
        if (campus(origin) != campus(destination)) return TravelTimeEstimate.NotWithinBreak
        val map = maps.resolve(school, campus(origin)) ?: return TravelTimeEstimate.Unknown
        if (origin.id == destination.id) return TravelTimeEstimate.Reachable(0)
        return cache.getOrPut(origin.id to destination.id) {
            val route = map.buildWalkingRoute(null, origin, destination, buildings.filter {
                it.campusId.isNotBlank() && campus(it) == map.campusId
            })
            if (route.routePoints.size < 2 || route.estimatedWalkMinutes <= 0) TravelTimeEstimate.Unknown
            else TravelTimeEstimate.Reachable(route.estimatedWalkMinutes)
        }
    }
}
