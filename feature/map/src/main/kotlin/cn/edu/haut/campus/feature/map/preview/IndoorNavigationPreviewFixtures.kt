package cn.edu.haut.campus.feature.map.preview

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.theme.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.theme.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.location.GisBuildingFootprint
import cn.edu.haut.campus.core.location.GisGeoPoint
import cn.edu.haut.campus.core.location.GisIndoorFloorPlan
import cn.edu.haut.campus.core.location.GisIndoorRoom
import cn.edu.haut.campus.core.location.GisIndoorRoomCategory
import cn.edu.haut.campus.core.model.Building
import cn.edu.haut.campus.core.model.CampusCategory
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.feature.map.ui.indoor.BuildingIndoorMapContent
import cn.edu.haut.campus.feature.map.ui.indoor.PilotIndoorGraphLoad
import cn.edu.haut.campus.feature.map.ui.indoor.PilotIndoorRoutePreviewFixtures
import cn.edu.haut.campus.feature.map.ui.indoor.PilotIndoorRouteSection
import cn.edu.haut.campus.feature.map.ui.indoor.PilotRoutePresentation
import java.time.LocalDate

/**
 * 阶段 N 室内平面图与试点室内导航（N-11）纯内存 Preview / Roborazzi 夹具集合。
 *
 * 完整保留既有 [PilotIndoorRoutePreviewFixtures] 符号不动，在本文件增量补充：
 * - 分区清晰的 5 号教学楼 2F 平面图夹具（教室 / 实验室 / 楼梯 / 卫生间 / 教研室）；
 * - 完整 10+1 态 [stageNViewStates]；
 * - 浅色 / 深色 / 200% 字号 / Liquid Glass 承载壳与 `@Preview`。
 */
internal object IndoorNavigationPreviewFixtures {
    private val verifiedAt = LocalDate.of(2026, 11, 29)

    val pilotBuilding = Building(
        id = "b_t5",
        campusId = "lianhuajie",
        name = "5号教学楼",
        shortName = "5教",
        latitude = 34.83112,
        longitude = 113.54662,
        category = CampusCategory.TEACHING_BUILDING,
        entrances = listOf("南门大厅", "东侧门"),
        description = "公共教学与试点室内路网建筑",
        verifiedAt = verifiedAt
    )

    private fun rectRing(minLat: Double, maxLat: Double, minLon: Double, maxLon: Double): List<GisGeoPoint> = listOf(
        GisGeoPoint(minLat, minLon),
        GisGeoPoint(maxLat, minLon),
        GisGeoPoint(maxLat, maxLon),
        GisGeoPoint(minLat, maxLon)
    )

    private val shellRing = rectRing(34.83094, 34.83132, 113.54642, 113.54684)

    val footprint = GisBuildingFootprint(
        featureId = "fp_b_t5_preview",
        polygonId = "poly_b_t5_preview",
        name = pilotBuilding.name,
        alias = pilotBuilding.shortName,
        minLevelIndex = 0,
        maxLevelIndex = 4,
        description = pilotBuilding.description,
        centerLat = pilotBuilding.latitude,
        centerLon = pilotBuilding.longitude,
        outerRing = shellRing,
        matchedBuildingId = pilotBuilding.id
    )

    val room5201 = GisIndoorRoom(
        id = "room_5201",
        name = "5201",
        rawCategory = "教室",
        category = GisIndoorRoomCategory.CLASSROOM,
        levelIndex = 1,
        floorLabel = "2F",
        parentPolygonId = footprint.polygonId,
        centerLat = 34.83121,
        centerLon = 113.54670,
        outerRing = rectRing(34.83114, 34.83130, 113.54660, 113.54682)
    )

    val room5204Lab = GisIndoorRoom(
        id = "room_5204",
        name = "5204实验",
        rawCategory = "实验室",
        category = GisIndoorRoomCategory.LABORATORY,
        levelIndex = 1,
        floorLabel = "2F",
        parentPolygonId = footprint.polygonId,
        centerLat = 34.83121,
        centerLon = 113.54650,
        outerRing = rectRing(34.83114, 34.83130, 113.54644, 113.54658)
    )

    val stair2FA = GisIndoorRoom(
        id = "room_stair_2fa",
        name = "楼梯2F-A",
        rawCategory = "楼梯",
        category = GisIndoorRoomCategory.STAIRS_ELEVATOR,
        levelIndex = 1,
        floorLabel = "2F",
        parentPolygonId = footprint.polygonId,
        centerLat = 34.83103,
        centerLon = 113.54653,
        outerRing = rectRing(34.83096, 34.83110, 113.54644, 113.54660)
    )

    val restroom2F = GisIndoorRoom(
        id = "room_restroom_2f",
        name = "卫生间",
        rawCategory = "卫生间",
        category = GisIndoorRoomCategory.RESTROOM,
        levelIndex = 1,
        floorLabel = "2F",
        parentPolygonId = footprint.polygonId,
        centerLat = 34.83103,
        centerLon = 113.54666,
        outerRing = rectRing(34.83096, 34.83110, 113.54662, 113.54672)
    )

    val office2F = GisIndoorRoom(
        id = "room_office_2f",
        name = "教研室",
        rawCategory = "办公",
        category = GisIndoorRoomCategory.OFFICE,
        levelIndex = 1,
        floorLabel = "2F",
        parentPolygonId = footprint.polygonId,
        centerLat = 34.83103,
        centerLon = 113.54677,
        outerRing = rectRing(34.83096, 34.83110, 113.54673, 113.54682)
    )

    val floorPlan2F = GisIndoorFloorPlan(
        buildingFeatureId = footprint.featureId,
        levelIndex = 1,
        floorLabel = "2F",
        outlineRings = listOf(shellRing),
        rooms = listOf(room5201, room5204Lab, stair2FA, restroom2F, office2F)
    )

    /** 完整 10+1 态预览字典（不改动任何 UiState 字段）。 */
    val stageNViewStates: Map<String, CampusViewState> = linkedMapOf(
        "loading" to CampusViewState.Loading(
            title = "正在加载 2F 室内平面图…",
            description = "正在读取本层教室、实验室与楼梯口轮廓数据。",
            progress = MotionTokens.ReducedMotionStaticLoadingProgress
        ),
        "empty" to CampusViewState.Empty(
            title = "当前楼层暂无室内房间数据",
            description = "该楼层尚未收录室内平面图，可切换其他楼层或返回室外地图。",
            primaryAction = CampusStateAction("返回室外地图", onClick = {})
        ),
        "content" to CampusViewState.Content,
        "partial" to CampusViewState.Partial(
            title = "部分室内连廊尚未核验",
            description = "楼层平面图来自公开 GIS，走廊连接与跨楼层路径为派生拓扑，请以现场指示牌为准。",
            provenanceKind = ProvenanceBadgeKind.UNVERIFIED,
            primaryAction = CampusStateAction("查看依据", onClick = {})
        ),
        "stale" to CampusViewState.Stale(
            title = "室内平面图缓存较旧",
            description = "房间调整或门牌变更后可能与现场存在差异，建议检查数据包更新。",
            lastUpdatedText = "2026-11-29",
            primaryAction = CampusStateAction("检查更新", onClick = {})
        ),
        "error_retryable" to CampusViewState.Error(
            title = "室内平面图加载超时",
            description = "当前楼层数据读取中断，可点击重试或先切换其他已缓存楼层。",
            retryable = true,
            primaryAction = CampusStateAction("重试", onClick = {}),
            secondaryAction = CampusStateAction("返回室外地图", onClick = {})
        ),
        "error_terminal" to CampusViewState.Error(
            title = "室内路网数据包校验失败",
            description = "检测到数据包摘要不匹配，已按安全策略停止室内路线规划。",
            retryable = false,
            secondaryAction = CampusStateAction("返回室外地图", onClick = {})
        ),
        "needs_permission" to CampusViewState.NeedsPermission(
            title = "开启定位可自动匹配室外入口",
            description = "不授予定位也可手动选择南门大厅等入口进行室内导航；定位信息不上传保存轨迹。",
            permissionSummary = "仅用于匹配最近楼宇入口，不上传轨迹",
            primaryAction = CampusStateAction("前往授权", onClick = {}),
            secondaryAction = CampusStateAction("手动选择入口", onClick = {})
        ),
        "needs_login" to CampusViewState.NeedsLogin(
            title = "登录后可一键直达课程所在教室",
            description = "无需登录亦可查看本栋楼室内平面图；登录后可从课表直接定位对应楼层房间。",
            primaryAction = CampusStateAction("去登录", onClick = {}),
            secondaryAction = CampusStateAction("继续查看平面图", onClick = {})
        ),
        "offline" to CampusViewState.Offline(
            title = "当前离线，正展示本地楼层缓存",
            description = "离线状态下可继续浏览已缓存平面图并使用本机试点室内路网。",
            hasCachedContent = true,
            primaryAction = CampusStateAction("重试连接", onClick = {})
        ),
        "unsupported" to CampusViewState.Unsupported(
            title = "该建筑暂未收录室内路网",
            description = "诚实提示：当前建筑尚未制作室内拓扑数据包，请先使用室外步行导航至建筑入口。",
            capabilityState = CapabilityState.UNSUPPORTED,
            primaryAction = CampusStateAction("返回室外地图", onClick = {})
        )
    )
}

@Composable
internal fun IndoorNavigationStageNPreviewHarness(
    selectedFloorIndex: Int = 1,
    selectedRoom: GisIndoorRoom? = IndoorNavigationPreviewFixtures.room5201,
    isLoadingFloorPlan: Boolean = false,
    pilotLoadOverride: PilotIndoorGraphLoad? = PilotIndoorRoutePreviewFixtures.ready,
    pilotRouteOverride: PilotRoutePresentation? = PilotIndoorRoutePreviewFixtures.route,
    stateOverride: CampusViewState? = null,
    darkTheme: Boolean = false,
    fontScale: Float = 1f,
    reduceMotion: Boolean = true,
    uiDesignStyleKey: String = UiDesignStyle.FLUTTER_M3.key,
    themePaletteKey: String = PresetThemePalette.HAUT_BLUE.key
) {
    CampusPreviewHarness(
        darkTheme = darkTheme,
        fontScale = fontScale,
        reduceMotion = reduceMotion,
        uiDesignStyleKey = uiDesignStyleKey,
        themePaletteKey = themePaletteKey
    ) {
        BuildingIndoorMapContent(
            building = IndoorNavigationPreviewFixtures.pilotBuilding,
            footprint = IndoorNavigationPreviewFixtures.footprint,
            floorPlan = if (isLoadingFloorPlan) null else IndoorNavigationPreviewFixtures.floorPlan2F,
            isLoadingFloorPlan = isLoadingFloorPlan,
            selectedFloorIndex = selectedFloorIndex,
            selectedRoom = selectedRoom,
            outdoorLatitude = null,
            outdoorLongitude = null,
            outdoorStartLabel = null,
            onSelectFloor = {},
            onSelectRoom = {},
            onConfirmRoomForOutdoorRoute = {},
            onDismiss = {},
            pilotLoadOverride = pilotLoadOverride,
            pilotRouteOverride = pilotRouteOverride,
            stateOverride = stateOverride
        )
    }
}

@Composable
internal fun PilotIndoorSectionStageNPreviewHarness(
    load: PilotIndoorGraphLoad = PilotIndoorRoutePreviewFixtures.ready,
    route: PilotRoutePresentation? = PilotIndoorRoutePreviewFixtures.route,
    selectedRoom: GisIndoorRoom? = IndoorNavigationPreviewFixtures.room5201,
    stateOverride: CampusViewState? = null,
    darkTheme: Boolean = false,
    fontScale: Float = 1f,
    reduceMotion: Boolean = true
) {
    CampusPreviewHarness(
        darkTheme = darkTheme,
        fontScale = fontScale,
        reduceMotion = reduceMotion
    ) {
        PilotIndoorRouteSection(
            load = load,
            selectedRoom = selectedRoom,
            targetNode = PilotIndoorRoutePreviewFixtures.targetRoom,
            manualStartNode = route?.let { PilotIndoorRoutePreviewFixtures.graph.node("node/entrance/south") },
            route = route,
            onUseOutdoorStart = {},
            onUseEntranceStart = {},
            onSetSelectedRoomAsStart = {},
            stateOverride = stateOverride,
            modifier = Modifier.padding(SpacingTokens.Xl)
        )
    }
}

@Preview(name = "indoor-floor-plan-light", widthDp = 412, heightDp = 892, showBackground = true)
@Composable
internal fun IndoorFloorPlanLightPreview() = IndoorNavigationStageNPreviewHarness()

@Preview(name = "indoor-floor-plan-dark", widthDp = 412, heightDp = 892, showBackground = true)
@Composable
internal fun IndoorFloorPlanDarkPreview() = IndoorNavigationStageNPreviewHarness(darkTheme = true)

@Preview(name = "indoor-floor-plan-font200", widthDp = 412, heightDp = 1400, showBackground = true)
@Composable
internal fun IndoorFloorPlanFont200Preview() = IndoorNavigationStageNPreviewHarness(fontScale = 2f)

@Preview(name = "indoor-floor-plan-liquid-glass-dark", widthDp = 412, heightDp = 892, showBackground = true)
@Composable
internal fun IndoorFloorPlanLiquidGlassDarkPreview() = IndoorNavigationStageNPreviewHarness(
    darkTheme = true,
    uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
    themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
)

@Preview(name = "indoor-state-partial-font200", widthDp = 412, heightDp = 1400, showBackground = true)
@Composable
internal fun IndoorStatePartialFont200Preview() = IndoorNavigationStageNPreviewHarness(
    stateOverride = IndoorNavigationPreviewFixtures.stageNViewStates.getValue("partial"),
    fontScale = 2f
)
