package cn.edu.haut.campus.core.campusgraph

import cn.edu.haut.campus.core.packages.datapack.IndoorGraphNodeKind
import java.util.PriorityQueue
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

enum class IndoorRouteStepKind {
    OUTDOOR_APPROACH,
    WALK,
    STAIRS,
    ELEVATOR,
    ARRIVAL
}

data class IndoorRouteStep(
    val stepIndex: Int,
    val kind: IndoorRouteStepKind,
    val title: String,
    val detail: String,
    val distanceMeters: Int,
    val levelId: String? = null,
    val fromNodeId: String? = null,
    val toNodeId: String? = null
)

data class IndoorRoute(
    val startNode: IndoorGraphNode,
    val endNode: IndoorGraphNode,
    val nodeIds: List<String>,
    val edgeIds: List<String>,
    val totalDistanceMeters: Double,
    val estimatedWalkMinutes: Int,
    val floorSwitches: Int,
    val steps: List<IndoorRouteStep>
)

data class OutdoorToIndoorRoute(
    val outdoorLatitude: Double,
    val outdoorLongitude: Double,
    val entrance: IndoorGraphNode,
    val outdoorToEntranceMeters: Int,
    val indoorRoute: IndoorRoute,
    val totalDistanceMeters: Double,
    val estimatedWalkMinutes: Int,
    val steps: List<IndoorRouteStep>
)

/** W6-03 室内路网 Dijkstra 规划器；支持手动起点、入口选择与楼梯/电梯跨楼层切换。 */
object IndoorRoutePlanner {

    fun plan(
        graph: IndoorRouteGraph,
        startNodeId: String,
        endNodeId: String,
        requireAccessible: Boolean = false
    ): IndoorRoute? {
        val start = requireNotNull(graph.node(startNodeId)) { "室内路线起点不存在：" + startNodeId }
        val end = requireNotNull(graph.node(endNodeId)) { "室内路线终点不存在：" + endNodeId }
        if (start.id == end.id) {
            return IndoorRoute(
                startNode = start,
                endNode = end,
                nodeIds = listOf(start.id),
                edgeIds = emptyList(),
                totalDistanceMeters = 0.0,
                estimatedWalkMinutes = 0,
                floorSwitches = 0,
                steps = listOf(
                    IndoorRouteStep(
                        stepIndex = 1,
                        kind = IndoorRouteStepKind.ARRIVAL,
                        title = "已在 " + end.title,
                        detail = "起点与终点相同",
                        distanceMeters = 0,
                        levelId = end.levelId,
                        fromNodeId = end.id,
                        toNodeId = end.id
                    )
                )
            )
        }

        val adjacency = mutableMapOf<String, MutableList<IndoorGraphEdge>>()
        for (edge in graph.edges) {
            if (requireAccessible && edge.accessible != true) continue
            if (requireAccessible) {
                val from = graph.node(edge.fromNodeId)
                val to = graph.node(edge.toNodeId)
                if (from?.accessible != true || to?.accessible != true) continue
            }
            adjacency.getOrPut(edge.fromNodeId) { mutableListOf() }.add(edge)
            adjacency.getOrPut(edge.toNodeId) { mutableListOf() }.add(edge)
        }

        val dist = mutableMapOf<String, Double>().withDefault { Double.POSITIVE_INFINITY }
        val prevNode = mutableMapOf<String, String>()
        val prevEdge = mutableMapOf<String, String>()
        val pq = PriorityQueue<Pair<String, Double>>(compareBy { it.second })
        dist[start.id] = 0.0
        pq.add(start.id to 0.0)
        while (pq.isNotEmpty()) {
            val (nodeId, base) = pq.poll()
            if (base > dist.getValue(nodeId) + 1e-9) continue
            if (nodeId == end.id) break
            for (edge in adjacency[nodeId].orEmpty()) {
                val next = if (edge.fromNodeId == nodeId) edge.toNodeId else edge.fromNodeId
                val nd = base + edge.distanceMeters
                if (nd + 1e-9 < dist.getValue(next)) {
                    dist[next] = nd
                    prevNode[next] = nodeId
                    prevEdge[next] = edge.id
                    pq.add(next to nd)
                }
            }
        }
        val endDistance = dist[end.id] ?: return null
        if (!endDistance.isFinite()) return null

        val nodeIds = mutableListOf<String>()
        val edgeIds = mutableListOf<String>()
        var cursor: String? = end.id
        while (cursor != null) {
            nodeIds.add(cursor)
            if (cursor == start.id) break
            val edgeId = prevEdge[cursor] ?: break
            edgeIds.add(edgeId)
            cursor = prevNode[cursor]
        }
        if (nodeIds.lastOrNull() != start.id) return null
        nodeIds.reverse()
        edgeIds.reverse()
        val total = edgeIds.sumOf { graph.edge(it)?.distanceMeters ?: 0.0 }
        val verticalCount = edgeIds.count { id -> graph.edge(id)?.let(graph::isVerticalEdge) == true }
        return IndoorRoute(
            startNode = start,
            endNode = end,
            nodeIds = nodeIds,
            edgeIds = edgeIds,
            totalDistanceMeters = total,
            estimatedWalkMinutes = ceil(total / 72.0).toInt().coerceAtLeast(1),
            floorSwitches = verticalCount,
            steps = buildSteps(graph, nodeIds, edgeIds)
        )
    }

    fun nearestEntrance(
        graph: IndoorRouteGraph,
        latitude: Double,
        longitude: Double,
        requireAccessible: Boolean = false
    ): IndoorGraphNode? = graph.entrances()
        .filter { !requireAccessible || it.accessible == true }
        .minByOrNull { distanceMeters(latitude, longitude, it.latitude, it.longitude) }

    fun nearestNode(
        graph: IndoorRouteGraph,
        latitude: Double,
        longitude: Double,
        levelId: String? = null,
        kinds: Set<IndoorGraphNodeKind>? = null
    ): IndoorGraphNode? = graph.nodes
        .filter { (levelId == null || it.levelId == levelId) && (kinds == null || it.kind in kinds) }
        .minByOrNull { distanceMeters(latitude, longitude, it.latitude, it.longitude) }

    /** 室外点先接到最近/指定入口，再进入室内图；入口选择结果显式返回，UI 不得静默假设。 */
    fun planOutdoorToNode(
        graph: IndoorRouteGraph,
        outdoorLatitude: Double,
        outdoorLongitude: Double,
        endNodeId: String,
        preferredEntranceId: String? = null,
        requireAccessible: Boolean = false
    ): OutdoorToIndoorRoute? {
        val entrance = preferredEntranceId?.let { id ->
            requireNotNull(graph.node(id)) { "指定室内入口不存在：" + id }.also { node ->
                require(node.kind == IndoorGraphNodeKind.ENTRANCE) { "指定起点不是入口节点：" + id }
            }
        } ?: nearestEntrance(graph, outdoorLatitude, outdoorLongitude, requireAccessible)
        ?: return null
        val indoor = plan(graph, entrance.id, endNodeId, requireAccessible) ?: return null
        val outdoorMeters = distanceMeters(
            outdoorLatitude,
            outdoorLongitude,
            entrance.latitude,
            entrance.longitude
        ).roundToInt().coerceAtLeast(1)
        val total = outdoorMeters + indoor.totalDistanceMeters
        val indoorSteps = indoor.steps.mapIndexed { index, step ->
            step.copy(stepIndex = index + 2)
        }
        val first = IndoorRouteStep(
            stepIndex = 1,
            kind = IndoorRouteStepKind.OUTDOOR_APPROACH,
            title = "室外前往 " + entrance.title,
            detail = "入口选择：" + entrance.title + "；室外直线衔接约 " + outdoorMeters + " 米（室内试点未现场核验）",
            distanceMeters = outdoorMeters,
            levelId = entrance.levelId,
            toNodeId = entrance.id
        )
        return OutdoorToIndoorRoute(
            outdoorLatitude = outdoorLatitude,
            outdoorLongitude = outdoorLongitude,
            entrance = entrance,
            outdoorToEntranceMeters = outdoorMeters,
            indoorRoute = indoor,
            totalDistanceMeters = total,
            estimatedWalkMinutes = ceil(total / 72.0).toInt().coerceAtLeast(1),
            steps = listOf(first) + indoorSteps
        )
    }

    private fun buildSteps(
        graph: IndoorRouteGraph,
        nodeIds: List<String>,
        edgeIds: List<String>
    ): List<IndoorRouteStep> {
        if (edgeIds.isEmpty()) return emptyList()
        data class Segment(
            val kind: IndoorRouteStepKind,
            val levelId: String?,
            val fromNodeId: String,
            var toNodeId: String,
            var distance: Double,
            var viaTitles: MutableList<String>
        )
        val segments = mutableListOf<Segment>()
        for ((index, edgeId) in edgeIds.withIndex()) {
            val edge = graph.edge(edgeId) ?: continue
            val fromId = nodeIds[index]
            val toId = nodeIds[index + 1]
            val from = graph.node(fromId) ?: continue
            val to = graph.node(toId) ?: continue
            val vertical = from.levelId != to.levelId
            val kind = when {
                vertical && (from.kind == IndoorGraphNodeKind.ELEVATOR || to.kind == IndoorGraphNodeKind.ELEVATOR) ->
                    IndoorRouteStepKind.ELEVATOR
                vertical -> IndoorRouteStepKind.STAIRS
                else -> IndoorRouteStepKind.WALK
            }
            val levelId = if (vertical) null else from.levelId
            val last = segments.lastOrNull()
            if (last != null && last.kind == kind && last.levelId == levelId && kind == IndoorRouteStepKind.WALK) {
                last.toNodeId = toId
                last.distance += edge.distanceMeters
                if (to.kind == IndoorGraphNodeKind.CORRIDOR || to.kind == IndoorGraphNodeKind.JUNCTION) {
                    last.viaTitles.add(to.title)
                }
            } else {
                segments.add(
                    Segment(
                        kind = kind,
                        levelId = levelId,
                        fromNodeId = fromId,
                        toNodeId = toId,
                        distance = edge.distanceMeters,
                        viaTitles = mutableListOf()
                    )
                )
            }
        }

        val steps = mutableListOf<IndoorRouteStep>()
        for (segment in segments) {
            val from = graph.node(segment.fromNodeId) ?: continue
            val to = graph.node(segment.toNodeId) ?: continue
            val distance = segment.distance.roundToInt().coerceAtLeast(1)
            val title: String
            val detail: String
            when (segment.kind) {
                IndoorRouteStepKind.WALK -> {
                    val floor = graph.floorLabel(from.levelId)
                    title = if (steps.isEmpty()) "从 " + from.title + " 出发" else "在 " + floor + " 继续步行"
                    val via = segment.viaTitles.distinct().take(4)
                    detail = if (via.isEmpty()) {
                        "沿走廊/连接边步行约 " + distance + " 米至 " + to.title
                    } else {
                        "经过 " + via.joinToString("、") + "，约 " + distance + " 米至 " + to.title
                    }
                }
                IndoorRouteStepKind.STAIRS -> {
                    title = "走楼梯：" + graph.floorLabel(from.levelId) + " → " + graph.floorLabel(to.levelId)
                    detail = "跨楼层连接约 " + distance + " 米；公开数据未核验轿厢/阶梯现场状态"
                }
                IndoorRouteStepKind.ELEVATOR -> {
                    title = "乘电梯：" + graph.floorLabel(from.levelId) + " → " + graph.floorLabel(to.levelId)
                    detail = "跨楼层连接约 " + distance + " 米；电梯可用性以现场为准"
                }
                else -> continue
            }
            steps.add(
                IndoorRouteStep(
                    stepIndex = steps.size + 1,
                    kind = segment.kind,
                    title = title,
                    detail = detail,
                    distanceMeters = distance,
                    levelId = segment.levelId,
                    fromNodeId = segment.fromNodeId,
                    toNodeId = segment.toNodeId
                )
            )
        }
        val end = graph.node(nodeIds.last()) ?: return steps
        steps.add(
            IndoorRouteStep(
                stepIndex = steps.size + 1,
                kind = IndoorRouteStepKind.ARRIVAL,
                title = "到达 " + end.title,
                detail = "目标楼层：" + graph.floorLabel(end.levelId) + "；数据为 UNVERIFIED 公开来源派生",
                distanceMeters = 0,
                levelId = end.levelId,
                fromNodeId = end.id,
                toNodeId = end.id
            )
        )
        return steps
    }

    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val radius = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLon / 2) * sin(dLon / 2)
        return radius * 2 * atan2(sqrt(a), sqrt(1 - a))
    }
}
