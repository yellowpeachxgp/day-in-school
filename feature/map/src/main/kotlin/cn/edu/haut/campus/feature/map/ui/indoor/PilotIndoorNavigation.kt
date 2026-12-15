package cn.edu.haut.campus.feature.map.ui.indoor

import android.content.Context
import cn.edu.haut.campus.core.campusgraph.IndoorGraphDatapackDecoder
import cn.edu.haut.campus.core.campusgraph.IndoorGraphNode
import cn.edu.haut.campus.core.campusgraph.IndoorRoute
import cn.edu.haut.campus.core.campusgraph.IndoorRouteGraph
import cn.edu.haut.campus.core.campusgraph.IndoorRoutePlanner
import cn.edu.haut.campus.core.campusgraph.IndoorRouteStep
import cn.edu.haut.campus.core.location.GisIndoorRoom
import cn.edu.haut.campus.core.model.Building
import cn.edu.haut.campus.core.packages.datapack.DisDatapackLoader
import cn.edu.haut.campus.core.packages.datapack.IndoorGraphNodeKind
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 打包后的室内路网加载结果；失败时必须让 UI 显式降级，不能静默伪造路线。 */
internal data class PilotIndoorGraphLoad(
    val loading: Boolean,
    val graph: IndoorRouteGraph?,
    val error: String?
)

/** 用户本次找教室手动指定的限制，不代表现场开放情况。 */
internal data class PilotRouteOptions(
    val closedEntrances: Set<String> = emptySet(),
    val skipElevators: Boolean = false,
    val skipStairs: Boolean = false
) {
    fun applyTo(graph: IndoorRouteGraph): IndoorRouteGraph? {
        if (closedEntrances.isEmpty() && !skipElevators && !skipStairs) return graph
        val blocked = graph.nodes.filter {
            (it.kind == IndoorGraphNodeKind.ENTRANCE && it.id in closedEntrances) ||
                (skipElevators && it.kind == IndoorGraphNodeKind.ELEVATOR) ||
                (skipStairs && it.kind == IndoorGraphNodeKind.STAIRS)
        }.map { it.id }.toSet()
        val edges = graph.edges.filterNot { it.fromNodeId in blocked || it.toNodeId in blocked }
        if (edges.isEmpty()) return null
        return graph.copy(nodes = graph.nodes.filterNot { it.id in blocked }, edges = edges)
    }
}

/** 室内试点路线的 UI 表达；统一室内手动起点与室外到入口衔接两种来源。 */
internal data class PilotRoutePresentation(
    val startLabel: String,
    val totalDistanceMeters: Int,
    val estimatedWalkMinutes: Int,
    val floorSwitches: Int,
    val steps: List<IndoorRouteStep>,
    val outdoorApproach: Boolean,
    val entranceTitle: String?,
    val entranceId: String? = null
)

/**
 * W6-03 5号楼试点室内路网加载、GIS 房间映射与路线计算。
 *
 * artifact 是 data/haut/packs canonical 文件的字节级 Android assets 副本；单元测试防止漂移，
 * 运行时仍用 DisDatapackLoader 做 exact-canonical 与 schema fail-closed 校验。
 */
internal object PilotIndoorNavigation {
    const val PILOT_BUILDING_ID = "b_t5"
    private const val ASSET_PATH = "datapacks/haut.indoor.b-t5.json"
    private const val PILOT_BUILDING_REF = "haut/lianhuajie/building/b_t5"
    private const val PILOT_POLYGON_ID = "1067001020"

    @Volatile
    private var cachedGraph: IndoorRouteGraph? = null

    @Volatile
    private var cachedError: String? = null

    fun isPilotGraph(graph: IndoorRouteGraph) = graph.buildingRef == PILOT_BUILDING_REF

    fun supports(building: Building): Boolean = building.id == PILOT_BUILDING_ID &&
        building.campusId in setOf("", "lianhuajie", "haut-lianhuajie")

    suspend fun load(context: Context): PilotIndoorGraphLoad = withContext(Dispatchers.IO) {
        cachedGraph?.let { return@withContext PilotIndoorGraphLoad(loading = false, graph = it, error = null) }
        cachedError?.let { return@withContext PilotIndoorGraphLoad(loading = false, graph = null, error = it) }
        val appContext = context.applicationContext
        val result = runCatching {
            appContext.assets.open(ASSET_PATH).use { input ->
                val decoded = DisDatapackLoader.decode(input.readBytes())
                IndoorGraphDatapackDecoder.decode(decoded.pack)
            }
        }
        result.fold(
            onSuccess = { graph ->
                cachedGraph = graph
                PilotIndoorGraphLoad(loading = false, graph = graph, error = null)
            },
            onFailure = { error ->
                val message = "室内路网数据包校验失败：" + (error.message ?: error.javaClass.simpleName)
                cachedError = message
                PilotIndoorGraphLoad(loading = false, graph = null, error = message)
            }
        )
    }

    /** 把官方 GIS 房间几何/名称映射到试点图节点；坐标距离是防误匹配门槛，绝不跨楼猜测。 */
    fun resolveRoomNode(graph: IndoorRouteGraph, room: GisIndoorRoom): IndoorGraphNode? {
        if (graph.buildingRef != PILOT_BUILDING_REF) return null
        if (room.parentPolygonId != null && room.parentPolygonId != PILOT_POLYGON_ID) return null
        // GIS 的 0 层是路网的 1F。同坐标的上下楼层及冲突房号不能靠距离消歧。
        if (room.levelIndex < 0 || !room.centerLat.isFinite() || !room.centerLon.isFinite()) return null
        val level = graph.levels.singleOrNull { it.floorIndex == room.levelIndex + 1 } ?: return null
        val code = roomCode(room.name)
        val candidates = graph.roomNodes().filter { node ->
            node.levelId == level.id && when {
                code != null -> roomCode(node.title) == code
                else -> room.name.isNotBlank() && node.title.equals(room.name.trim(), ignoreCase = true)
            }
        }
        val match = candidates.singleOrNull() ?: return null
        val distance = IndoorRoutePlanner.distanceMeters(room.centerLat, room.centerLon, match.latitude, match.longitude)
        val limit = if (code == null) 6.0 else 24.0
        return match.takeIf { distance <= limit }
    }

    fun planRoute(
        graph: IndoorRouteGraph,
        target: IndoorGraphNode,
        manualStartNodeId: String?,
        outdoorLatitude: Double?,
        outdoorLongitude: Double?,
        outdoorStartLabel: String = "当前位置（室外）",
        options: PilotRouteOptions = PilotRouteOptions()
    ): PilotRoutePresentation? {
        val available = options.applyTo(graph) ?: return null
        if (available.node(target.id) != target) return null
        if (manualStartNodeId != null) {
            val start = available.node(manualStartNodeId) ?: return null
            val route = IndoorRoutePlanner.plan(available, start.id, target.id) ?: return null
            return indoorPresentation("手动起点：" + start.title, route)
        }
        // 没有可信定位时，请用户点选入口，不能替用户假设到达了某扇门。
        val lat = outdoorLatitude ?: return null
        val lon = outdoorLongitude ?: return null
        val outdoor = available.entrances().mapNotNull { entrance ->
            IndoorRoutePlanner.planOutdoorToNode(available, lat, lon, target.id, preferredEntranceId = entrance.id)
        }.minByOrNull { it.totalDistanceMeters } ?: return null
        return PilotRoutePresentation(
            startLabel = outdoorStartLabel,
            totalDistanceMeters = outdoor.totalDistanceMeters.toInt(),
            estimatedWalkMinutes = outdoor.estimatedWalkMinutes,
            floorSwitches = outdoor.indoorRoute.floorSwitches,
            steps = outdoor.steps,
            outdoorApproach = true,
            entranceTitle = outdoor.entrance.title,
            entranceId = outdoor.entrance.id
        )
    }

    private fun indoorPresentation(startLabel: String, route: IndoorRoute): PilotRoutePresentation =
        PilotRoutePresentation(
            startLabel = startLabel,
            totalDistanceMeters = route.totalDistanceMeters.toInt(),
            estimatedWalkMinutes = route.estimatedWalkMinutes,
            floorSwitches = route.floorSwitches,
            steps = route.steps,
            outdoorApproach = false,
            entranceTitle = null
        )

    private fun roomCode(raw: String): String? {
        val token = Regex("[A-Za-z]?\\d{3,5}[A-Za-z]?").find(raw)?.value
        return token?.uppercase()?.takeIf { it.isNotBlank() }
    }
}
