package cn.edu.haut.campus.feature.map.ui.map

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.MapSurfaceTokens
import cn.edu.haut.campus.core.location.CampusMapNavigator
import cn.edu.haut.campus.core.location.CampusMapViewportMath
import cn.edu.haut.campus.core.location.GisBuildingFootprint
import cn.edu.haut.campus.core.location.GisCampusVectorDataset
import cn.edu.haut.campus.core.location.GisIndoorRoom
import cn.edu.haut.campus.core.location.GisMapStyleMode
import cn.edu.haut.campus.core.location.InAppNavigationPlan
import cn.edu.haut.campus.core.location.UserGeoLocation
import cn.edu.haut.campus.core.model.Building
import cn.edu.haut.campus.core.model.GeoPoint
import cn.edu.haut.campus.feature.map.R
import cn.edu.haut.campus.feature.map.tiles.CampusTileCache
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * 一级校园室外地图画布（纯粹聚焦室外导航、实测建筑轮廓与防重叠地标标注；室内平面图已独立至二级页面）。
 *
 * 公开/内部签名冻结以保持与 `DayReplayScreen` 等调用方 100% 兼容。
 */
@Composable
internal fun RealCampusTileMap(
    buildings: List<Building>,
    selectedBuilding: Building?,
    userLocation: UserGeoLocation?,
    deviceHeadingDegrees: Float?,
    navigationPlan: InAppNavigationPlan?,
    centerLatGcj: Double,
    centerLonGcj: Double,
    zoom: Float,
    styleMode: GisMapStyleMode = GisMapStyleMode.OFFICIAL_VECTOR_HYBRID,
    gisDataset: GisCampusVectorDataset? = null,
    activeBuildingFootprint: GisBuildingFootprint? = null,
    selectedIndoorRoom: GisIndoorRoom? = null,
    campusPolygonVertices: List<GeoPoint> = emptyList(),
    drawingPolygonVertices: List<GeoPoint> = emptyList(),
    isDrawingZoneMode: Boolean = false,
    onTouchActiveChange: (Boolean) -> Unit = {},
    onTapMapWgs84: ((Double, Double) -> Unit)? = null,
    onViewportChange: (Double, Double, Float) -> Unit,
    onSelectBuilding: (Building) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val hostView = LocalView.current
    val scope = rememberCoroutineScope()
    val isDarkMap = XPeachTheme.isDark
    var tileLoadGeneration by remember { mutableIntStateOf(0) }
    var cooldownScheduleEpoch by remember { mutableIntStateOf(0) }
    var canvasWidthPx by remember { mutableFloatStateOf(1080f) }
    var canvasHeightPx by remember { mutableFloatStateOf(1920f) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (CampusTileCache.onForegroundResume()) {
                    tileLoadGeneration++
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 有生命周期的最早冷却截止唤醒：静止视口下瓦片加载失败进入冷却后，到期自动唤醒重绘并重试
    LaunchedEffect(styleMode, tileLoadGeneration, cooldownScheduleEpoch) {
        if (CampusTileCache.awaitNextCooldownBatchExpiry { waitMs ->
                delay(waitMs + 16L)
            }
        ) {
            tileLoadGeneration++
        }
    }

    val tileZ = CampusMapViewportMath.tileZoomFor(
        zoom = zoom,
        official25d = styleMode == GisMapStyleMode.OFFICIAL_25D_2026
    )
    val scaleFactor = 2.0.pow((zoom - tileZ).toDouble()).toFloat()
    val baseTileRenderPx = 256f * context.resources.displayMetrics.density * 0.90f * scaleFactor

    fun latLonToTileXY(lat: Double, lon: Double, z: Int): Pair<Double, Double> =
        CampusMapViewportMath.latLonToTileXY(lat, lon, z)

    fun tileXYToLatLon(tx: Double, ty: Double, z: Int): Pair<Double, Double> =
        CampusMapViewportMath.tileXYToLatLon(tx, ty, z)

    val (centerTileX, centerTileY) = remember(centerLatGcj, centerLonGcj, tileZ) {
        latLonToTileXY(centerLatGcj, centerLonGcj, tileZ)
    }

    val currentCenterLat by rememberUpdatedState(centerLatGcj)
    val currentCenterLon by rememberUpdatedState(centerLonGcj)
    val currentZoom by rememberUpdatedState(zoom)
    val currentTileZ by rememberUpdatedState(tileZ)
    val currentBaseTilePx by rememberUpdatedState(baseTileRenderPx)
    val currentBuildings by rememberUpdatedState(buildings)
    val currentGisDataset by rememberUpdatedState(gisDataset)
    val currentIsDrawingMode by rememberUpdatedState(isDrawingZoneMode)
    val currentOnTapMapWgs84 by rememberUpdatedState(onTapMapWgs84)
    val currentOnTouchActiveChange by rememberUpdatedState(onTouchActiveChange)
    val currentOnViewportChange by rememberUpdatedState(onViewportChange)
    val currentOnSelectBuilding by rememberUpdatedState(onSelectBuilding)

    fun gcjToScreenDynamic(latGcj: Double, lonGcj: Double): Offset {
        val (cTx, cTy) = latLonToTileXY(currentCenterLat, currentCenterLon, currentTileZ)
        val (tx, ty) = latLonToTileXY(latGcj, lonGcj, currentTileZ)
        val sx = (canvasWidthPx / 2f) + ((tx - cTx).toFloat() * currentBaseTilePx)
        val sy = (canvasHeightPx / 2f) + ((ty - cTy).toFloat() * currentBaseTilePx)
        return Offset(sx, sy)
    }

    fun wgsToScreenDynamic(latWgs: Double, lonWgs: Double): Offset {
        val (glat, glon) = CampusMapNavigator.wgs84ToGcj02(latWgs, lonWgs)
        return gcjToScreenDynamic(glat, glon)
    }

    val boldSansTypeface = remember { Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
    val labelBgPaint = remember(isDarkMap) {
        Paint().apply {
            isAntiAlias = true
            color = if (isDarkMap) {
                ColorTokens.WellDark.copy(alpha = 0.95f).toArgb()
            } else {
                ColorTokens.CardLight.copy(alpha = 0.96f).toArgb()
            }
            style = Paint.Style.FILL
        }
    }
    val targetBgPaint = remember {
        Paint().apply {
            isAntiAlias = true
            color = MapSurfaceTokens.RoutePrimaryLight.toArgb()
            style = Paint.Style.FILL
        }
    }
    val labelBorderPaint = remember(isDarkMap) {
        Paint().apply {
            isAntiAlias = true
            color = if (isDarkMap) {
                MapSurfaceTokens.BuildingStrokeDark.copy(alpha = 0.71f).toArgb()
            } else {
                MapSurfaceTokens.BuildingStrokeLight.copy(alpha = 0.47f).toArgb()
            }
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
    }
    val labelTextPaint = remember(isDarkMap, boldSansTypeface) {
        Paint().apply {
            isAntiAlias = true
            typeface = boldSansTypeface
            color = if (isDarkMap) {
                ColorTokens.TextDark.toArgb()
            } else {
                ColorTokens.TextLight.toArgb()
            }
        }
    }
    val targetTextPaint = remember(boldSansTypeface) {
        Paint().apply {
            isAntiAlias = true
            typeface = boldSansTypeface
            color = ColorTokens.CardLight.toArgb()
        }
    }

    val baseA11y = stringResource(R.string.cis_map_a11y_canvas_base, buildings.size)
    val selectedA11y = selectedBuilding?.let { stringResource(R.string.cis_map_a11y_canvas_selected, it.name) }.orEmpty()
    val routeA11y = navigationPlan?.let {
        stringResource(R.string.cis_map_a11y_canvas_route, it.estimatedWalkMinutes, it.estimatedWalkDistanceMeters)
    }.orEmpty()
    val drawingA11y = if (isDrawingZoneMode) {
        stringResource(R.string.cis_map_a11y_canvas_drawing, drawingPolygonVertices.size)
    } else {
        ""
    }
    val canvasContentDesc = baseA11y + selectedA11y + routeA11y + drawingA11y
    val canvasStateDesc = stringResource(
        R.string.cis_map_a11y_canvas_state,
        String.format(Locale.US, "%.1f", zoom),
        styleMode.shortLabel
    )

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .testTag("outdoor_map_canvas")
            .semantics {
                contentDescription = canvasContentDesc
                stateDescription = canvasStateDesc
            }
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val anyPressed = event.changes.any { it.pressed }
                        hostView.parent?.requestDisallowInterceptTouchEvent(anyPressed)
                        currentOnTouchActiveChange(anyPressed)
                    }
                }
            }
            .pointerInput(Unit) {
                detectTapGestures { tapOffset ->
                    if (currentIsDrawingMode && currentOnTapMapWgs84 != null) {
                        val (cTx, cTy) = latLonToTileXY(currentCenterLat, currentCenterLon, currentTileZ)
                        val tapTx = cTx + (tapOffset.x - canvasWidthPx / 2f) / currentBaseTilePx
                        val tapTy = cTy + (tapOffset.y - canvasHeightPx / 2f) / currentBaseTilePx
                        val (tapGcjLat, tapGcjLon) = tileXYToLatLon(tapTx, tapTy, currentTileZ)
                        val (wgsLat, wgsLon) = CampusMapNavigator.gcj02ToWgs84(tapGcjLat, tapGcjLon)
                        currentOnTapMapWgs84?.invoke(wgsLat, wgsLon)
                        return@detectTapGestures
                    }

                    val dataset = currentGisDataset
                    if (dataset != null) {
                        val hitFootprint = dataset.buildings.firstOrNull { fp ->
                            val screenRing = fp.outerRing.map { wgsToScreenDynamic(it.latitude, it.longitude) }
                            isScreenPointInRing(tapOffset, screenRing)
                        }
                        if (hitFootprint != null) {
                            val matchedB = currentBuildings.firstOrNull { it.id == hitFootprint.matchedBuildingId }
                                ?: currentBuildings.minByOrNull {
                                    CampusMapNavigator.calculateDistanceMeters(
                                        hitFootprint.centerLat,
                                        hitFootprint.centerLon,
                                        it.latitude,
                                        it.longitude
                                    )
                                }
                            if (matchedB != null) {
                                currentOnSelectBuilding(matchedB)
                                return@detectTapGestures
                            }
                        }
                    }

                    val hit = currentBuildings.minByOrNull { b ->
                        val pt = wgsToScreenDynamic(b.latitude, b.longitude)
                        hypot((pt.x - tapOffset.x).toDouble(), (pt.y - tapOffset.y).toDouble())
                    }
                    if (hit != null) {
                        val pt = wgsToScreenDynamic(hit.latitude, hit.longitude)
                        if (hypot((pt.x - tapOffset.x).toDouble(), (pt.y - tapOffset.y).toDouble()) <= 96.0) {
                            currentOnSelectBuilding(hit)
                        }
                    }
                }
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var pastTouchSlop = false
                    var panAccum = Offset.Zero
                    val touchSlop = viewConfiguration.touchSlop
                    do {
                        val event = awaitPointerEvent()
                        val canceled = event.changes.any { it.isConsumed }
                        if (!canceled) {
                            val pressedCount = event.changes.count { it.pressed }
                            val gestureZoom = CampusMapViewportMath.sanitizeGestureZoom(event.calculateZoom())
                            val pan = event.calculatePan()
                            if (!pastTouchSlop) {
                                panAccum += pan
                                if (pressedCount >= 2 || panAccum.getDistance() > touchSlop) {
                                    pastTouchSlop = true
                                }
                            }
                            if (pastTouchSlop) {
                                val rawCentroid = event.calculateCentroid(useCurrent = false)
                                val centroid = if (rawCentroid != Offset.Unspecified) {
                                    rawCentroid
                                } else {
                                    Offset(canvasWidthPx / 2f, canvasHeightPx / 2f)
                                }
                                if (gestureZoom != 1f || pan != Offset.Zero) {
                                    val viewport = CampusMapViewportMath.viewportAfterGesture(
                                        centerLatGcj = currentCenterLat,
                                        centerLonGcj = currentCenterLon,
                                        currentZoom = currentZoom,
                                        tileZ = currentTileZ,
                                        baseTileRenderPx = currentBaseTilePx,
                                        canvasWidthPx = canvasWidthPx,
                                        canvasHeightPx = canvasHeightPx,
                                        centroidX = centroid.x,
                                        centroidY = centroid.y,
                                        panX = pan.x,
                                        panY = pan.y,
                                        rawGestureZoom = gestureZoom
                                    )
                                    currentOnViewportChange(
                                        viewport.centerLatGcj,
                                        viewport.centerLonGcj,
                                        viewport.zoom
                                    )
                                }
                                event.changes.forEach { change ->
                                    if (change.positionChanged()) {
                                        change.consume()
                                    }
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
    ) {
        val gen = tileLoadGeneration
        if (gen < 0) return@Canvas

        canvasWidthPx = size.width
        canvasHeightPx = size.height

        fun gcjToScreen(latGcj: Double, lonGcj: Double): Offset {
            val (tx, ty) = latLonToTileXY(latGcj, lonGcj, tileZ)
            val sx = (size.width / 2f) + ((tx - centerTileX).toFloat() * baseTileRenderPx)
            val sy = (size.height / 2f) + ((ty - centerTileY).toFloat() * baseTileRenderPx)
            return Offset(sx, sy)
        }

        fun wgsToScreen(latWgs: Double, lonWgs: Double): Offset {
            val (glat, glon) = CampusMapNavigator.wgs84ToGcj02(latWgs, lonWgs)
            return gcjToScreen(glat, glon)
        }

        // 1. 地图底色
        drawRect(color = MapSurfaceTokens.warmPaperBg(isDarkMap))

        // 2. 绘制覆盖视口的周边街道/校园瓦片
        val halfTilesW = (size.width / 2f) / baseTileRenderPx + 1f
        val halfTilesH = (size.height / 2f) / baseTileRenderPx + 1f
        val minTx = floor(centerTileX - halfTilesW).toInt()
        val maxTx = ceil(centerTileX + halfTilesW).toInt()
        val minTy = floor(centerTileY - halfTilesH).toInt()
        val maxTy = ceil(centerTileY + halfTilesH).toInt()

        for (tx in minTx..maxTx) {
            for (ty in minTy..maxTy) {
                val leftPx = (size.width / 2f) + ((tx - centerTileX).toFloat() * baseTileRenderPx)
                val topPx = (size.height / 2f) + ((ty - centerTileY).toFloat() * baseTileRenderPx)
                val lookup = CampusTileCache.lookupForRender(styleMode, tileZ, tx, ty)
                val bmp = lookup.tile
                if (bmp != null) {
                    drawImage(
                        image = bmp,
                        dstOffset = IntOffset(leftPx.roundToInt(), topPx.roundToInt()),
                        dstSize = IntSize(ceil(baseTileRenderPx).toInt(), ceil(baseTileRenderPx).toInt())
                    )
                }
                if (lookup.shouldTriggerTargetLoad) {
                    scope.launch {
                        CampusTileCache.loadTileIfNeeded(
                            cacheDir = context.cacheDir,
                            styleMode = styleMode,
                            z = tileZ,
                            x = tx,
                            y = ty,
                            onLoaded = { tileLoadGeneration++ },
                            onCooldownScheduled = { cooldownScheduleEpoch++ }
                        )
                    }
                }
            }
        }

        if (isDarkMap) {
            drawRect(color = MapSurfaceTokens.SatelliteOverlayScrim)
        }

        drawOfficialVectorOverlay(
            styleMode = styleMode,
            gisDataset = gisDataset,
            campusPolygonVertices = campusPolygonVertices,
            activeBuildingFootprint = activeBuildingFootprint,
            selectedBuilding = selectedBuilding,
            zoom = zoom,
            isDarkMap = isDarkMap,
            wgsToScreen = ::wgsToScreen
        )

        drawCampusZonePolygon(
            campusPolygonVertices = campusPolygonVertices,
            drawingPolygonVertices = drawingPolygonVertices,
            isDrawingZoneMode = isDrawingZoneMode,
            wgsToScreen = ::wgsToScreen
        )

        drawWalkingNavigationRoute(
            navigationPlan = navigationPlan,
            wgsToScreen = ::wgsToScreen
        )

        drawBuildingMarkersAndLabels(
            buildings = buildings,
            selectedBuilding = selectedBuilding,
            selectedIndoorRoom = selectedIndoorRoom,
            zoom = zoom,
            isDarkMap = isDarkMap,
            labelBgPaint = labelBgPaint,
            targetBgPaint = targetBgPaint,
            labelBorderPaint = labelBorderPaint,
            labelTextPaint = labelTextPaint,
            targetTextPaint = targetTextPaint,
            wgsToScreen = ::wgsToScreen
        )

        drawUserLocationAndHeading(
            userLocation = userLocation,
            deviceHeadingDegrees = deviceHeadingDegrees,
            navigationPlan = navigationPlan,
            wgsToScreen = ::wgsToScreen
        )
    }
}
