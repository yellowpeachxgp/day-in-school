package cn.edu.haut.campus.feature.map.ui

import androidx.compose.runtime.Composable
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.feature.map.state.MapUiAction
import cn.edu.haut.campus.feature.map.state.MapUiState
import cn.edu.haut.campus.feature.map.ui.components.MapFullScreenOutdoorView
import cn.edu.haut.campus.feature.map.ui.components.MapHospitalPharmacyDialog
import cn.edu.haut.campus.feature.map.ui.components.MapOverviewHubScreen
import cn.edu.haut.campus.feature.map.ui.components.MapPendingPinDialog
import cn.edu.haut.campus.feature.map.ui.components.MapZoneImportExportDialog
import cn.edu.haut.campus.feature.map.ui.components.OfficialGisWebViewDialog
import cn.edu.haut.campus.feature.map.ui.indoor.BuildingIndoorMapDialog

/**
 * 校园地图纯渲染层外壳：只消费不可变 [MapUiState] 并发送 [MapUiAction]。
 *
 * 已按职责拆分为：
 * - [MapOverviewHubScreen] + `MapOverviewDirectorySection`（校园生活概览与建筑目录）
 * - [MapFullScreenOutdoorView]（全屏沉浸式地图与悬浮 HUD 控件）
 * - `MapLegendAndStatusSheet`（状态映射、HUD 按钮与自定义校区弹窗）
 * - 室内二级平面图由 Wave 2 N-11 独占的 `ui/indoor/` 承载。
 */
@Composable
internal fun CampusMapScreenContent(
    state: MapUiState,
    onAction: (MapUiAction) -> Unit,
    stateOverride: CampusViewState? = null
) {
    val targetBuilding = state.targetBuilding
    val activeBuildingFootprint = state.activeBuildingFootprint

    // 独立二级建筑室内平面图弹窗（与室外地图解耦）
    if (state.showIndoorSecondaryMap && targetBuilding != null && activeBuildingFootprint?.hasIndoorFloors == true) {
        BuildingIndoorMapDialog(
            building = targetBuilding,
            footprint = activeBuildingFootprint,
            floorPlan = state.activeIndoorFloorPlan,
            isLoadingFloorPlan = state.isLoadingIndoorFloorPlan,
            selectedFloorIndex = state.selectedIndoorFloorIndex,
            selectedRoom = state.selectedIndoorRoom,
            outdoorLatitude = state.manualOriginBuilding?.latitude
                ?: state.userLocation?.takeIf { state.navigationPlan?.originIsLiveGps == true }?.latitude,
            outdoorLongitude = state.manualOriginBuilding?.longitude
                ?: state.userLocation?.takeIf { state.navigationPlan?.originIsLiveGps == true }?.longitude,
            outdoorStartLabel = state.manualOriginBuilding?.let { "手动室外起点：" + it.name }
                ?: "当前位置（室外）".takeIf { state.navigationPlan?.originIsLiveGps == true },
            onSelectFloor = { floorIdx ->
                onAction(MapUiAction.SelectIndoorFloor(floorIdx))
            },
            onSelectRoom = { room ->
                onAction(MapUiAction.SelectIndoorRoom(room))
            },
            onConfirmRoomForOutdoorRoute = { room ->
                onAction(MapUiAction.ConfirmIndoorRoomForOutdoorRoute(room))
            },
            onDismiss = {
                onAction(MapUiAction.SetIndoorSecondaryMapVisible(false))
            }
        )
    }

    if (state.showOfficialWebGisDialog) {
        OfficialGisWebViewDialog(
            onDismiss = { onAction(MapUiAction.SetOfficialWebGisDialogVisible(false)) },
            onOpenExternalBrowser = { onAction(MapUiAction.OpenOfficialGisExternalBrowser) }
        )
    }

    if (state.showMapHospitalPharmacyDialog) {
        MapHospitalPharmacyDialog(
            onDismiss = { onAction(MapUiAction.SetHospitalPharmacyDialogVisible(false)) },
            onOpenUrl = { url -> onAction(MapUiAction.OpenUrl(url)) }
        )
    }

    if (state.showZoneImportExportDialog) {
        MapZoneImportExportDialog(
            state = state,
            onAction = onAction
        )
    }

    state.pendingPinPoint?.let { point ->
        MapPendingPinDialog(
            point = point,
            pendingPinName = state.pendingPinName,
            onAction = onAction
        )
    }

    if (!state.isFullScreenMap || !state.canShowCanvas) {
        MapOverviewHubScreen(
            state = state,
            onAction = onAction,
            stateOverride = stateOverride
        )
    } else {
        MapFullScreenOutdoorView(
            state = state,
            onAction = onAction,
            stateOverride = stateOverride
        )
    }
}
