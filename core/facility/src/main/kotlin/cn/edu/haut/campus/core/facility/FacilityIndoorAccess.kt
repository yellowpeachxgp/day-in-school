package cn.edu.haut.campus.core.facility

import cn.edu.haut.campus.core.campusgraph.IndoorRoute
import cn.edu.haut.campus.core.campusgraph.IndoorRouteGraph
import cn.edu.haut.campus.core.campusgraph.IndoorRoutePlanner
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** 只用明确映射和未过期的结构化证据。分歧中的封闭报告按需避让，不宣称已经核实封门。 */
object FacilityIndoorAccess {
    const val PILOT_BUILDING = "haut/lianhuajie/building/b_t5"
    const val LEGACY_SOUTH = "haut/lianhuajie/entrance/b_t5-entrance-南门大厅"
    const val CLOUD_SOUTH = "haut/lianhuajie/entrance/5-south"

    fun avoid(status: FacilityPlaceStatus, now: Instant): Boolean {
        val current = status.projectedAt(now)
        val states = when (current.effectiveState) {
            FacilityEffectiveState.CONTESTED -> current.divergentStates.map { it.state }
            FacilityEffectiveState.UNKNOWN -> return false
            else -> listOf(FacilityObservationState.fromWire(current.effectiveState.wireName))
        }
        return states.any { it == FacilityObservationState.CLOSED || it == FacilityObservationState.RESTRICTED ||
            it == FacilityObservationState.HAZARD }
    }

    /** 只比较从入口到目标的室内段，不推断用户位置或入口开放情况。 */
    fun plan(
        graph: IndoorRouteGraph,
        directory: FacilityDirectory,
        room: String,
        statuses: List<FacilityPlaceStatus>,
        now: Instant,
        zone: ZoneId
    ): IndoorRoute? {
        if (LocalDate.parse(graph.reviewBy) < now.atZone(zone).toLocalDate()) return null
        val query = room.trim()
        if (query.isEmpty()) return null
        val target = graph.roomNodes().singleOrNull {
            it.title == query || it.title.substringBefore(' ') == query
        } ?: return null
        val known = directory.entries.associateBy { it.placeRef }
        val blocked = statuses.filter {
            known[it.placeRef]?.matches(it.schoolId, it.campusId, it.placeType) == true && avoid(it, now)
        }.mapTo(mutableSetOf()) { it.placeRef }
        if (directory.canonical(graph.buildingRef) in blocked) return null
        val excluded = graph.nodes.filter {
            it.placeRef?.let { ref -> directory.canonical(ref) in blocked } == true || directory.canonical(it.levelRef) in blocked
        }.mapTo(mutableSetOf()) { it.id }
        if (target.id in excluded) return null
        val edges = graph.edges.filterNot { it.fromNodeId in excluded || it.toNodeId in excluded }
        if (edges.isEmpty()) return null
        val available = if (excluded.isEmpty()) graph else graph.copy(
            nodes = graph.nodes.filterNot { it.id in excluded }, edges = edges
        )
        return available.entrances().mapNotNull { entrance ->
            IndoorRoutePlanner.plan(available, entrance.id, target.id)
        }.minByOrNull { it.totalDistanceMeters }
    }
}
