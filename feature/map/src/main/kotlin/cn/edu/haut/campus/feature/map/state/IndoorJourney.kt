package cn.edu.haut.campus.feature.map.state

import cn.edu.haut.campus.core.campusgraph.IndoorGraphNode
import cn.edu.haut.campus.core.campusgraph.IndoorRoute
import cn.edu.haut.campus.core.campusgraph.IndoorRouteGraph
import cn.edu.haut.campus.core.campusgraph.IndoorRoutePlanner
import cn.edu.haut.campus.core.location.GisIndoorRoom
import cn.edu.haut.campus.core.location.InAppNavigationPlan
import cn.edu.haut.campus.core.location.InAppNavigationStep
import cn.edu.haut.campus.core.location.RouteGeoPoint
import cn.edu.haut.campus.core.model.Building
import cn.edu.haut.campus.feature.map.ui.indoor.PilotIndoorNavigation
import cn.edu.haut.campus.feature.map.ui.indoor.PilotRouteOptions

/** 只在当前行程内保留用户确认的入口、限制和已通过路网复核的室内段。 */
internal class IndoorJourney private constructor(
    val floor: MapFloorRequest,
    val room: GisIndoorRoom,
    val options: PilotRouteOptions,
    val entrance: IndoorGraphNode,
    val leg: IndoorRoute?
) {
    val entranceName get() = entrance.title.substringBefore("（")
    val guidance get() = if (leg == null) {
        "当前条件下无法确认室内连通性，仅引导至$entranceName。请现场核实或调整限制。"
    } else {
        "经$entranceName 衔接试点室内路线。室外导航止于入口，室内通行请现场核实。"
    }

    fun entranceTarget(building: Building): Building = building.copy(
        name = building.name + " · " + entranceName,
        shortName = building.shortName + " · " + entranceName,
        latitude = entrance.latitude,
        longitude = entrance.longitude,
        entrances = listOf(entranceName),
        description = guidance
    )

    /** 室外画线和外部地图都只到入口，跨层步骤单独衔接，不画穿楼直线。 */
    fun join(outdoor: InAppNavigationPlan): InAppNavigationPlan {
        val end = RouteGeoPoint(entrance.latitude, entrance.longitude, entranceName)
        val last = outdoor.routePoints.lastOrNull()
        val points = if (last != null && last.latitude == end.latitude && last.longitude == end.longitude) {
            outdoor.routePoints.dropLast(1) + end
        } else outdoor.routePoints + end
        val steps = outdoor.steps + leg?.steps.orEmpty().mapIndexed { index, step ->
            InAppNavigationStep(
                outdoor.steps.size + index + 1, step.title,
                step.detail.replace("UNVERIFIED", "未核验"), step.distanceMeters
            )
        }
        return outdoor.copy(
            rawClassroom = room.name.takeIf { leg != null },
            routePoints = points,
            steps = steps,
            estimatedWalkDistanceMeters = outdoor.estimatedWalkDistanceMeters + (leg?.totalDistanceMeters?.toInt() ?: 0),
            estimatedWalkMinutes = outdoor.estimatedWalkMinutes + (leg?.estimatedWalkMinutes ?: 0)
        )
    }

    fun forTarget(request: MapFloorRequest?, selectedRoom: GisIndoorRoom?): IndoorJourney =
        if (leg == null || (floor == request && selectedRoom == room)) this
        else IndoorJourney(floor, room, options, entrance, null)

    companion object {
        fun prepare(
            graph: IndoorRouteGraph,
            floor: MapFloorRequest,
            room: GisIndoorRoom,
            options: PilotRouteOptions,
            manualStart: String?,
            latitude: Double?,
            longitude: Double?
        ): IndoorJourney? {
            if (room.levelIndex != floor.levelIndex || !PilotIndoorNavigation.isPilotGraph(graph)) return null
            val entrances = graph.entrances().filterNot { it.id in options.closedEntrances }
            val start = manualStart?.let { id -> entrances.singleOrNull { it.id == id } ?: return null }
            if (start == null && (latitude == null || latitude !in -90.0..90.0 ||
                    longitude == null || longitude !in -180.0..180.0)
            ) return null
            val available = options.applyTo(graph)
            val target = PilotIndoorNavigation.resolveRoomNode(graph, room)
            val candidates = (start?.let { listOf(it) } ?: entrances).map { entry ->
                val leg = if (available != null && target != null && available.node(entry.id) != null &&
                    available.node(target.id) == target
                ) IndoorRoutePlanner.plan(available, entry.id, target.id) else null
                IndoorJourney(floor, room, options, entry, leg)
            }
            if (start != null) return candidates.single()
            return candidates.minWithOrNull(compareBy<IndoorJourney> { it.leg == null }.thenBy {
                IndoorRoutePlanner.distanceMeters(
                    checkNotNull(latitude), checkNotNull(longitude), it.entrance.latitude, it.entrance.longitude
                ) + (it.leg?.totalDistanceMeters ?: 0.0)
            })
        }
    }
}
