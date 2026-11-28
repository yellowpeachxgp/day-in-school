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

/** 室内试点路线的 UI 表达；统一室内手动起点与室外到入口衔接两种来源。 */
internal data class PilotRoutePresentation(
    val startLabel: String,
    val totalDistanceMeters: Int,
    val estimatedWalkMinutes: Int,
    val floorSwitches: Int,
    val steps: List<IndoorRouteStep>,
    val outdoorApproach: Boolean,
    val entranceTitle: String?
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
    private const val DEFAULT_ENTRANCE_ID = "node/entrance/south"

    @Volatile
    private var cachedGraph: IndoorRouteGraph? = null

    @Volatile
    private var cachedError: String? = null

    fun supports(building: Building): Boolean = building.id == PILOT_BUILDING_ID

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
        val code = roomCode(room.name)
        val named = graph.roomNodes().filter { node ->
            val nodeCode = roomCode(node.title)
            nodeCode != null && code != null && nodeCode == code
        }
        val candidates = named.ifEmpty {
            if (!code.isNullOrBlank()) {
                graph.roomNodes().filter { it.title.contains(code, ignoreCase = true) }
            } else {
                emptyList()
            }
        }
        val nearestNamed = candidates
            .map { node -> node to IndoorRoutePlanner.distanceMeters(room.centerLat, room.centerLon, node.latitude, node.longitude) }
            .filter { it.second <= 24.0 }
            .minByOrNull { it.second }
        if (nearestNamed != null) return nearestNamed.first

        // 同名文本缺失或公开 GIS 使用别名时，只允许非常近的几何质心兜底；超过 6m 即视为未知。
        return graph.roomNodes()
            .map { node -> node to IndoorRoutePlanner.distanceMeters(room.centerLat, room.centerLon, node.latitude, node.longitude) }
            .filter { it.second <= 6.0 }
            .minByOrNull { it.second }
            ?.first
    }

    fun planRoute(
        graph: IndoorRouteGraph,
        target: IndoorGraphNode,
        manualStartNodeId: String?,
        outdoorLatitude: Double?,
        outdoorLongitude: Double?,
        outdoorStartLabel: String = "当前位置（室外）"
    ): PilotRoutePresentation? {
        val manualStart = manualStartNodeId?.let { graph.node(it) }
        if (manualStartNodeId != null && manualStart == null) return null
        if (manualStart != null) {
            val route = IndoorRoutePlanner.plan(graph, manualStart.id, target.id) ?: return null
            return indoorPresentation(
                startLabel = "手动起点：" + manualStart.title,
                route = route
            )
        }

        val lat = outdoorLatitude
        val lon = outdoorLongitude
        if (lat != null && lon != null) {
            val outdoor = IndoorRoutePlanner.planOutdoorToNode(
                graph = graph,
                outdoorLatitude = lat,
                outdoorLongitude = lon,
                endNodeId = target.id
            )
            if (outdoor != null) {
                return PilotRoutePresentation(
                    startLabel = outdoorStartLabel,
                    totalDistanceMeters = outdoor.totalDistanceMeters.toInt(),
                    estimatedWalkMinutes = outdoor.estimatedWalkMinutes,
                    floorSwitches = outdoor.indoorRoute.floorSwitches,
                    steps = outdoor.steps,
                    outdoorApproach = true,
                    entranceTitle = outdoor.entrance.title
                )
            }
        }

        val fallbackEntrance = graph.node(DEFAULT_ENTRANCE_ID)?.takeIf { it.kind == IndoorGraphNodeKind.ENTRANCE }
            ?: graph.entrances().firstOrNull()
            ?: return null
        val route = IndoorRoutePlanner.plan(graph, fallbackEntrance.id, target.id) ?: return null
        return indoorPresentation(
            startLabel = "默认入口：" + fallbackEntrance.title + "（无定位/手动起点）",
            route = route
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
