package cn.edu.haut.campus.feature.map.ui.map

import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import cn.edu.haut.campus.core.designsystem.tokens.CategoryColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.MapSurfaceTokens
import cn.edu.haut.campus.core.designsystem.tokens.TypographyTokens
import cn.edu.haut.campus.core.location.GisBuildingFootprint
import cn.edu.haut.campus.core.location.GisCampusVectorDataset
import cn.edu.haut.campus.core.location.GisIndoorRoom
import cn.edu.haut.campus.core.location.GisLanduseType
import cn.edu.haut.campus.core.location.GisMapStyleMode
import cn.edu.haut.campus.core.location.InAppNavigationPlan
import cn.edu.haut.campus.core.location.UserGeoLocation
import cn.edu.haut.campus.core.model.Building
import cn.edu.haut.campus.core.model.CampusCategory
import cn.edu.haut.campus.core.model.GeoPoint
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal fun CampusCategory.markerAccentColor(isDark: Boolean): Color = when (this) {
    CampusCategory.TEACHING_BUILDING -> CategoryColorTokens.teaching(isDark)
    CampusCategory.LIBRARY -> CategoryColorTokens.library(isDark)
    CampusCategory.CANTEEN -> CategoryColorTokens.dining(isDark)
    CampusCategory.GATE -> CategoryColorTokens.gate(isDark)
    CampusCategory.DORMITORY -> CategoryColorTokens.dormitory(isDark)
    CampusCategory.EXPRESS -> CategoryColorTokens.service(isDark)
    CampusCategory.LAB -> CategoryColorTokens.lab(isDark)
    CampusCategory.SPORTS -> CategoryColorTokens.sports(isDark)
}

internal fun DrawScope.drawOfficialVectorOverlay(
    styleMode: GisMapStyleMode,
    gisDataset: GisCampusVectorDataset?,
    campusPolygonVertices: List<GeoPoint>,
    activeBuildingFootprint: GisBuildingFootprint?,
    selectedBuilding: Building?,
    zoom: Float,
    isDarkMap: Boolean,
    wgsToScreen: (Double, Double) -> Offset
) {
    if (styleMode == GisMapStyleMode.OFFICIAL_VECTOR_HYBRID && gisDataset != null) {
        if (campusPolygonVertices.size >= 3 && campusPolygonVertices.first().latitude > 34.80) {
            val campusMaskPath = Path().apply {
                campusPolygonVertices.forEachIndexed { idx, v ->
                    val p = wgsToScreen(v.latitude, v.longitude)
                    if (idx == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
                }
                close()
            }
            drawPath(
                path = campusMaskPath,
                color = MapSurfaceTokens.campusGround(isDarkMap)
            )
        }

        // (a) 水系、绿地与运动场多边形
        for (land in gisDataset.landusePolygons) {
            if (zoom < 15.2f && land.type != GisLanduseType.WATER) continue
            val pts = land.outerRing.map { wgsToScreen(it.latitude, it.longitude) }
            if (pts.size < 3) continue
            val minX = pts.minOf { it.x }
            val maxX = pts.maxOf { it.x }
            val minY = pts.minOf { it.y }
            val maxY = pts.maxOf { it.y }
            if (maxX < -40f || minX > size.width + 40f || maxY < -40f || minY > size.height + 40f) continue

            val path = Path().apply {
                pts.forEachIndexed { idx, p ->
                    if (idx == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
                }
                close()
            }
            when (land.type) {
                GisLanduseType.WATER -> {
                    drawPath(path = path, color = MapSurfaceTokens.waterBody(isDarkMap))
                    drawPath(
                        path = path,
                        color = MapSurfaceTokens.waterStroke(isDarkMap),
                        style = Stroke(width = 2f)
                    )
                }
                GisLanduseType.GREENERY -> {
                    drawPath(path = path, color = MapSurfaceTokens.greenSpace(isDarkMap))
                }
                GisLanduseType.SPORTS_GROUND -> {
                    drawPath(path = path, color = MapSurfaceTokens.sportsField(isDarkMap))
                    drawPath(
                        path = path,
                        color = MapSurfaceTokens.sportsFieldStroke(isDarkMap),
                        style = Stroke(width = 1.6f)
                    )
                }
                GisLanduseType.PLAZA -> {
                    drawPath(path = path, color = MapSurfaceTokens.plaza(isDarkMap))
                }
            }
        }

        // (b) 官方校园步行与行车道路网
        if (zoom >= 15.3f) {
            for (road in gisDataset.roadLines) {
                val pts = road.points.map { wgsToScreen(it.latitude, it.longitude) }
                if (pts.size < 2) continue
                val path = Path().apply {
                    pts.forEachIndexed { idx, p ->
                        if (idx == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
                    }
                }
                val strokeW = if (road.highwayType == "footway") 3.5f else 6.5f
                drawPath(
                    path = path,
                    color = MapSurfaceTokens.roadCasing(isDarkMap),
                    style = Stroke(width = strokeW + 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = path,
                    color = MapSurfaceTokens.roadCore(isDarkMap),
                    style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }

        // (c) 官方实测建筑外轮廓多边形
        for (fp in gisDataset.buildings) {
            val pts = fp.outerRing.map { wgsToScreen(it.latitude, it.longitude) }
            if (pts.size < 3) continue
            val minX = pts.minOf { it.x }
            val maxX = pts.maxOf { it.x }
            val minY = pts.minOf { it.y }
            val maxY = pts.maxOf { it.y }
            if (maxX < -60f || minX > size.width + 60f || maxY < -60f || minY > size.height + 60f) continue

            val isSelectedFp = (activeBuildingFootprint?.featureId == fp.featureId) ||
                (selectedBuilding != null && fp.matchedBuildingId == selectedBuilding.id)

            val shadowPath = Path().apply {
                pts.forEachIndexed { idx, p ->
                    if (idx == 0) moveTo(p.x + 2.5f, p.y + 3.5f) else lineTo(p.x + 2.5f, p.y + 3.5f)
                }
                close()
            }
            val polyPath = Path().apply {
                pts.forEachIndexed { idx, p ->
                    if (idx == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
                }
                close()
            }
            drawPath(path = shadowPath, color = MapSurfaceTokens.buildingShadow(isDarkMap))
            drawPath(path = polyPath, color = MapSurfaceTokens.buildingFill(isDarkMap, selected = isSelectedFp))
            drawPath(
                path = polyPath,
                color = MapSurfaceTokens.buildingStroke(isDarkMap, selected = isSelectedFp),
                style = Stroke(width = if (isSelectedFp) 3.8f else 1.6f, join = StrokeJoin.Round)
            )
        }
    } else if (activeBuildingFootprint != null && activeBuildingFootprint.outerRing.size >= 3) {
        val pts = activeBuildingFootprint.outerRing.map { wgsToScreen(it.latitude, it.longitude) }
        val polyPath = Path().apply {
            pts.forEachIndexed { idx, p ->
                if (idx == 0) moveTo(p.x, p.y) else lineTo(p.x, p.y)
            }
            close()
        }
        drawPath(path = polyPath, color = MapSurfaceTokens.ZoneFill)
        drawPath(
            path = polyPath,
            color = MapSurfaceTokens.ZoneStroke,
            style = Stroke(width = 3.6f, join = StrokeJoin.Round)
        )
    }
}

internal fun DrawScope.drawCampusZonePolygon(
    campusPolygonVertices: List<GeoPoint>,
    drawingPolygonVertices: List<GeoPoint>,
    isDrawingZoneMode: Boolean,
    wgsToScreen: (Double, Double) -> Offset
) {
    val activePoly = if (isDrawingZoneMode && drawingPolygonVertices.isNotEmpty()) {
        drawingPolygonVertices
    } else {
        campusPolygonVertices
    }
    if (activePoly.size >= 2) {
        val polyPts = activePoly.map { v -> wgsToScreen(v.latitude, v.longitude) }
        val polyPath = Path().apply {
            polyPts.forEachIndexed { idx, offset ->
                if (idx == 0) moveTo(offset.x, offset.y) else lineTo(offset.x, offset.y)
            }
            if (polyPts.size >= 3) close()
        }
        if (polyPts.size >= 3 && isDrawingZoneMode) {
            drawPath(path = polyPath, color = MapSurfaceTokens.ZoneDraftFill)
        }
        drawPath(
            path = polyPath,
            color = if (isDrawingZoneMode) MapSurfaceTokens.ZoneStroke else MapSurfaceTokens.ZoneInactiveStroke,
            style = Stroke(
                width = if (isDrawingZoneMode) 5f else 2.2f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
            )
        )
        if (isDrawingZoneMode) {
            polyPts.forEach { pt ->
                drawCircle(color = ColorTokens.CardLight, radius = 9f, center = pt)
                drawCircle(color = MapSurfaceTokens.ZoneStroke, radius = 6f, center = pt)
            }
        }
    } else if (isDrawingZoneMode && drawingPolygonVertices.size == 1) {
        val v = drawingPolygonVertices.first()
        val pt = wgsToScreen(v.latitude, v.longitude)
        drawCircle(color = ColorTokens.CardLight, radius = 10f, center = pt)
        drawCircle(color = MapSurfaceTokens.ZoneStroke, radius = 7f, center = pt)
    }
}

internal fun DrawScope.drawWalkingNavigationRoute(
    navigationPlan: InAppNavigationPlan?,
    wgsToScreen: (Double, Double) -> Offset
) {
    if (navigationPlan == null || navigationPlan.routePoints.size < 2) return
    val screenPts = navigationPlan.routePoints.map { pt ->
        wgsToScreen(pt.latitude, pt.longitude)
    }

    if (screenPts.size >= 2) {
        drawLine(
            color = ColorTokens.BrandLight.copy(alpha = 0.65f),
            start = screenPts[0],
            end = screenPts[1],
            strokeWidth = 6f,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f), 0f)
        )
    }

    val routePath = Path().apply {
        screenPts.forEachIndexed { idx, offset ->
            if (idx == 0) moveTo(offset.x, offset.y) else lineTo(offset.x, offset.y)
        }
    }
    drawPath(
        path = routePath,
        color = MapSurfaceTokens.RouteCoreDeep,
        style = Stroke(width = 14f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = routePath,
        color = MapSurfaceTokens.RouteHighlight,
        style = Stroke(width = 9f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    for (i in 0 until screenPts.size - 1) {
        val p1 = screenPts[i]
        val p2 = screenPts[i + 1]
        val segLen = hypot((p2.x - p1.x).toDouble(), (p2.y - p1.y).toDouble()).toFloat()
        if (segLen >= 38f) {
            val angle = atan2((p2.y - p1.y).toDouble(), (p2.x - p1.x).toDouble())
            val count = (segLen / 75f).toInt().coerceAtLeast(1)
            for (k in 1..count) {
                val ratio = k.toFloat() / (count + 1).toFloat()
                val cx = p1.x + (p2.x - p1.x) * ratio
                val cy = p1.y + (p2.y - p1.y) * ratio
                val wing = 7.5f
                val lx = cx - (wing * cos(angle - PI / 4)).toFloat()
                val ly = cy - (wing * sin(angle - PI / 4)).toFloat()
                val rx = cx - (wing * cos(angle + PI / 4)).toFloat()
                val ry = cy - (wing * sin(angle + PI / 4)).toFloat()
                drawLine(
                    color = ColorTokens.CardLight,
                    start = Offset(lx, ly),
                    end = Offset(cx, cy),
                    strokeWidth = 2.8f,
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = ColorTokens.CardLight,
                    start = Offset(rx, ry),
                    end = Offset(cx, cy),
                    strokeWidth = 2.8f,
                    cap = StrokeCap.Round
                )
            }
        }
    }

    for (i in 1 until screenPts.size - 1) {
        drawCircle(color = ColorTokens.CardLight, radius = 5.5f, center = screenPts[i])
        drawCircle(color = MapSurfaceTokens.RouteCoreDeep, radius = 3.2f, center = screenPts[i])
    }
}

internal fun DrawScope.drawBuildingMarkersAndLabels(
    buildings: List<Building>,
    selectedBuilding: Building?,
    selectedIndoorRoom: GisIndoorRoom?,
    zoom: Float,
    isDarkMap: Boolean,
    labelBgPaint: Paint,
    targetBgPaint: Paint,
    labelBorderPaint: Paint,
    labelTextPaint: Paint,
    targetTextPaint: Paint,
    wgsToScreen: (Double, Double) -> Offset
) {
    val placedLabelRects = mutableListOf<RectF>()
    labelTextPaint.textSize = TypographyTokens.LabelSmallSize.toPx()
    targetTextPaint.textSize = TypographyTokens.LabelMediumSize.toPx()

    val orderedBuildings = buildList {
        selectedBuilding?.let { target ->
            buildings.firstOrNull { it.id == target.id }?.let { add(it) }
        }
        buildings.forEach { b ->
            if (b.id != selectedBuilding?.id) add(b)
        }
    }

    for (b in orderedBuildings) {
        val pt = wgsToScreen(b.latitude, b.longitude)
        if (pt.x < -80f || pt.x > size.width + 80f || pt.y < -80f || pt.y > size.height + 80f) {
            continue
        }
        val isTarget = b.id == selectedBuilding?.id
        val roomSuffix = if (isTarget && selectedIndoorRoom != null) {
            " · ${selectedIndoorRoom.name}(${selectedIndoorRoom.floorLabel})"
        } else ""
        val text = if (isTarget) "终 · ${b.shortName}$roomSuffix" else b.shortName
        val paintToUse = if (isTarget) targetTextPaint else labelTextPaint
        val textW = paintToUse.measureText(text)
        val rectLeft = pt.x - textW / 2f - 10f
        val rectTop = pt.y - 46f
        val rectRight = pt.x + textW / 2f + 10f
        val rectBottom = pt.y - 16f

        val collisionBox = RectF(
            rectLeft - 8f,
            rectTop - 6f,
            rectRight + 8f,
            rectBottom + 18f
        )
        val canDrawLabel = isTarget || (zoom >= 15.8f && placedLabelRects.none { RectF.intersects(it, collisionBox) })

        if (isTarget) {
            drawCircle(
                color = ColorTokens.BrandLight.copy(alpha = 0.24f),
                radius = 30f,
                center = pt
            )
        }
        drawCircle(
            color = ColorTokens.CardLight,
            radius = if (isTarget) 14f else if (canDrawLabel) 9.5f else 6.5f,
            center = pt
        )
        drawCircle(
            color = if (isTarget) ColorTokens.BrandLight else b.category.markerAccentColor(isDarkMap),
            radius = if (isTarget) 10f else if (canDrawLabel) 6.5f else 4.2f,
            center = pt
        )

        if (canDrawLabel) {
            placedLabelRects.add(collisionBox)
            if (isTarget) {
                drawContext.canvas.nativeCanvas.drawRoundRect(
                    rectLeft,
                    rectTop,
                    rectRight,
                    rectBottom,
                    12f,
                    12f,
                    targetBgPaint
                )
            } else {
                drawContext.canvas.nativeCanvas.drawRoundRect(
                    rectLeft,
                    rectTop,
                    rectRight,
                    rectBottom,
                    10f,
                    10f,
                    labelBgPaint
                )
                drawContext.canvas.nativeCanvas.drawRoundRect(
                    rectLeft,
                    rectTop,
                    rectRight,
                    rectBottom,
                    10f,
                    10f,
                    labelBorderPaint
                )
            }
            drawContext.canvas.nativeCanvas.drawText(
                text,
                pt.x - textW / 2f,
                pt.y - 24f,
                paintToUse
            )
        }
    }
}

internal fun DrawScope.drawUserLocationAndHeading(
    userLocation: UserGeoLocation?,
    deviceHeadingDegrees: Float?,
    navigationPlan: InAppNavigationPlan?,
    wgsToScreen: (Double, Double) -> Offset
) {
    val originLatWgs = userLocation?.latitude ?: navigationPlan?.originLatitude
    val originLonWgs = userLocation?.longitude ?: navigationPlan?.originLongitude
    if (originLatWgs == null || originLonWgs == null) return

    val userPt = wgsToScreen(originLatWgs, originLonWgs)
    val headingDeg = deviceHeadingDegrees ?: navigationPlan?.bearingDegrees?.toFloat()

    if (headingDeg != null) {
        val canvasCenterAngle = headingDeg - 90f
        val coneRadius = 68f
        drawArc(
            color = ColorTokens.BrandLight.copy(alpha = 0.26f),
            startAngle = canvasCenterAngle - 28f,
            sweepAngle = 56f,
            useCenter = true,
            topLeft = Offset(userPt.x - coneRadius, userPt.y - coneRadius),
            size = Size(coneRadius * 2f, coneRadius * 2f)
        )

        val rad = Math.toRadians(canvasCenterAngle.toDouble())
        val tip = Offset(
            userPt.x + (cos(rad) * 24.0).toFloat(),
            userPt.y + (sin(rad) * 24.0).toFloat()
        )
        val leftBase = Offset(
            userPt.x + (cos(rad - 0.5) * 12.0).toFloat(),
            userPt.y + (sin(rad - 0.5) * 12.0).toFloat()
        )
        val rightBase = Offset(
            userPt.x + (cos(rad + 0.5) * 12.0).toFloat(),
            userPt.y + (sin(rad + 0.5) * 12.0).toFloat()
        )
        val pointerPath = Path().apply {
            moveTo(tip.x, tip.y)
            lineTo(leftBase.x, leftBase.y)
            lineTo(rightBase.x, rightBase.y)
            close()
        }
        drawPath(path = pointerPath, color = ColorTokens.BrandLight)
    }

    drawCircle(
        color = ColorTokens.SuccessLight.copy(alpha = 0.22f),
        radius = 28f,
        center = userPt
    )
    drawCircle(
        color = ColorTokens.CardLight,
        radius = 13f,
        center = userPt
    )
    drawCircle(
        color = if (userLocation != null) ColorTokens.SuccessLight else ColorTokens.BrandLight,
        radius = 9.5f,
        center = userPt
    )
}
