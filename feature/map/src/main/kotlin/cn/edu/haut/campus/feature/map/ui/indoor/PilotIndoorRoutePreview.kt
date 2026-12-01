package cn.edu.haut.campus.feature.map.ui.indoor

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.campusgraph.IndoorGraphEdge
import cn.edu.haut.campus.core.campusgraph.IndoorGraphLevel
import cn.edu.haut.campus.core.campusgraph.IndoorGraphNode
import cn.edu.haut.campus.core.campusgraph.IndoorRouteGraph
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.packages.datapack.DataPackSource
import cn.edu.haut.campus.core.packages.datapack.IndoorGraphNodeKind

/** 室内路网骨架 UI 的 Preview 状态矩阵；只使用内存夹具，不读取 assets、网络或定位。 */
internal object PilotIndoorRoutePreviewFixtures {
    private val level1 = IndoorGraphLevel(
        id = "level/f1",
        title = "1F",
        buildingRef = "haut/lianhuajie/building/b_t5",
        levelRef = "haut/lianhuajie/floor/b_t5-f1",
        floorIndex = 1
    )
    private val level2 = level1.copy(
        id = "level/f2",
        title = "2F",
        levelRef = "haut/lianhuajie/floor/b_t5-f2",
        floorIndex = 2
    )
    private val entrance = IndoorGraphNode(
        id = "node/entrance/south",
        title = "南门大厅（坐标待核验）",
        kind = IndoorGraphNodeKind.ENTRANCE,
        buildingRef = level1.buildingRef,
        levelId = level1.id,
        levelRef = level1.levelRef,
        placeRef = null,
        latitude = 34.83096,
        longitude = 113.54655,
        accessible = null
    )
    private val corridor1 = entrance.copy(
        id = "node/corridor/f1/d001",
        title = "1F 走廊节点 001",
        kind = IndoorGraphNodeKind.CORRIDOR,
        latitude = 34.83100,
        longitude = 113.54656
    )
    private val stairs1 = entrance.copy(
        id = "node/stairs/preview-1",
        title = "楼梯 1F-A",
        kind = IndoorGraphNodeKind.STAIRS,
        latitude = 34.83107,
        longitude = 113.54653
    )
    private val stairs2 = stairs1.copy(
        id = "node/stairs/preview-2",
        title = "楼梯 2F-A",
        levelId = level2.id,
        levelRef = level2.levelRef
    )
    private val corridor2 = corridor1.copy(
        id = "node/corridor/f2/d001",
        title = "2F 走廊节点 001",
        levelId = level2.id,
        levelRef = level2.levelRef
    )
    val targetRoom = entrance.copy(
        id = "node/room/classroom/preview",
        title = "5201",
        kind = IndoorGraphNodeKind.ROOM,
        levelId = level2.id,
        levelRef = level2.levelRef,
        latitude = 34.83120,
        longitude = 113.54670
    )

    val graph = IndoorRouteGraph(
        packId = "haut.indoor.b-t5",
        packVersion = "2026.11.29",
        buildingRef = level1.buildingRef,
        levels = listOf(level1, level2),
        nodes = listOf(entrance, corridor1, stairs1, stairs2, corridor2, targetRoom),
        edges = listOf(
            IndoorGraphEdge("edge/e1", "入口接入", entrance.id, corridor1.id, 4.0, null),
            IndoorGraphEdge("edge/e2", "走廊到楼梯", corridor1.id, stairs1.id, 7.0, null),
            IndoorGraphEdge("edge/e3", "楼梯跨层", stairs1.id, stairs2.id, 6.0, null),
            IndoorGraphEdge("edge/e4", "楼梯到走廊", stairs2.id, corridor2.id, 2.0, null),
            IndoorGraphEdge("edge/e5", "走廊到教室", corridor2.id, targetRoom.id, 9.0, null)
        ),
        verificationLevel = VerificationLevel.UNVERIFIED,
        sources = listOf(DataPackSource("https://gis.haut.edu.cn/cmipsh5/#/", "河南工业大学官方校园 GIS", "2026-11-29")),
        verifiedAt = "2026-11-29",
        reviewBy = "2027-05-29"
    )

    val loading = PilotIndoorGraphLoad(loading = true, graph = null, error = null)
    val error = PilotIndoorGraphLoad(loading = false, graph = null, error = "室内路网数据包校验失败：preview")
    val ready = PilotIndoorGraphLoad(loading = false, graph = graph, error = null)
    val route = PilotIndoorNavigation.planRoute(
        graph = graph,
        target = targetRoom,
        manualStartNodeId = entrance.id,
        outdoorLatitude = null,
        outdoorLongitude = null
    )
}

@Composable
private fun PilotRoutePreviewScenario(
    load: PilotIndoorGraphLoad,
    route: PilotRoutePresentation?,
    darkTheme: Boolean = false,
    fontScale: Float = 1f
) {
    CampusPreviewHarness(
        darkTheme = darkTheme,
        fontScale = fontScale,
        reduceMotion = true
    ) {
        PilotIndoorRouteSection(
            load = load,
            selectedRoom = null,
            targetNode = PilotIndoorRoutePreviewFixtures.targetRoom,
            manualStartNode = route?.let { PilotIndoorRoutePreviewFixtures.graph.node("node/entrance/south") },
            route = route,
            onUseOutdoorStart = {},
            onUseEntranceStart = {},
            onSetSelectedRoomAsStart = {},
            modifier = Modifier.padding(SpacingTokens.Lg)
        )
    }
}

@Preview(name = "pilot-indoor-loading", widthDp = 412, showBackground = true)
@Composable
internal fun PilotIndoorRouteLoadingPreview() {
    PilotRoutePreviewScenario(PilotIndoorRoutePreviewFixtures.loading, null)
}

@Preview(name = "pilot-indoor-error", widthDp = 412, showBackground = true)
@Composable
internal fun PilotIndoorRouteErrorPreview() {
    PilotRoutePreviewScenario(PilotIndoorRoutePreviewFixtures.error, null)
}

@Preview(name = "pilot-indoor-ready", widthDp = 412, showBackground = true)
@Composable
internal fun PilotIndoorRouteReadyPreview() {
    PilotRoutePreviewScenario(PilotIndoorRoutePreviewFixtures.ready, PilotIndoorRoutePreviewFixtures.route)
}

@Preview(name = "pilot-indoor-no-route", widthDp = 412, showBackground = true)
@Composable
internal fun PilotIndoorRouteNoRoutePreview() {
    PilotRoutePreviewScenario(PilotIndoorRoutePreviewFixtures.ready, null)
}

@Preview(name = "pilot-indoor-ready-dark", widthDp = 412, showBackground = true)
@Composable
internal fun PilotIndoorRouteReadyDarkPreview() {
    PilotRoutePreviewScenario(
        load = PilotIndoorRoutePreviewFixtures.ready,
        route = PilotIndoorRoutePreviewFixtures.route,
        darkTheme = true
    )
}

@Preview(name = "pilot-indoor-ready-font200", widthDp = 412, showBackground = true)
@Composable
internal fun PilotIndoorRouteReadyFont200Preview() {
    PilotRoutePreviewScenario(
        load = PilotIndoorRoutePreviewFixtures.ready,
        route = PilotIndoorRoutePreviewFixtures.route,
        fontScale = 2f
    )
}
