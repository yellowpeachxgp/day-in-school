package cn.edu.haut.campus.feature.map.replay.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.location.CampusMapNavigator
import cn.edu.haut.campus.core.location.CampusMapViewportMath
import cn.edu.haut.campus.core.location.GisMapStyleMode
import cn.edu.haut.campus.feature.map.replay.DayReplayLegStatus
import cn.edu.haut.campus.feature.map.replay.DayReplayPhase
import cn.edu.haut.campus.feature.map.replay.DayReplayPlan
import cn.edu.haut.campus.feature.map.replay.DayReplayPlaybackPosition
import kotlin.math.pow

/** 一日回放路线覆盖层的可视输入；全部坐标为 WGS-84。 */
internal data class DayReplayOverlayData(
    val primaryPlan: DayReplayPlan?,
    val alternatePlan: DayReplayPlan?,
    val playback: DayReplayPlaybackPosition
)

/**
 * 叠加在现有 2.5D 底图（RealCampusTileMap）之上的一日回放透明画布。
 *
 * 投影数学与底画布置口完全一致（瓦片坐标 + GCJ-02），保证缩放/平移手势下
 * 路线折线、停靠点编号与移动标记始终贴合底图。本画布不处理手势，事件穿透到底图。
 */
@Composable
internal fun DayReplayRouteOverlay(
    data: DayReplayOverlayData,
    centerLatGcj: Double,
    centerLonGcj: Double,
    zoom: Float,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current.density
    Canvas(modifier = modifier.fillMaxSize()) {
        val tileZ = CampusMapViewportMath.tileZoomFor(zoom = zoom, official25d = false)
        val scaleFactor = 2.0.pow((zoom - tileZ).toDouble()).toFloat()
        val baseTileRenderPx = 256f * density * 0.90f * scaleFactor
        val (centerTileX, centerTileY) = CampusMapViewportMath.latLonToTileXY(centerLatGcj, centerLonGcj, tileZ)

        fun wgsToScreen(latWgs: Double, lonWgs: Double): Offset {
            val (glat, glon) = CampusMapNavigator.wgs84ToGcj02(latWgs, lonWgs)
            val (tx, ty) = CampusMapViewportMath.latLonToTileXY(glat, glon, tileZ)
            return Offset(
                (size.width / 2f) + ((tx - centerTileX).toFloat() * baseTileRenderPx),
                (size.height / 2f) + ((ty - centerTileY).toFloat() * baseTileRenderPx)
            )
        }

        val primaryRouteColor = Color(0xFF0284C7)
        val alternateRouteColor = Color(0xFFD97706)
        val stopFill = Color(0xFF0284C7)
        val stopStroke = Color.White
        val alternateStopFill = Color(0xFFD97706)
        val playbackColor = Color(0xFFDC2626)

        // 1. 对比方案路线（先画在底层，虚线细分）
        data.alternatePlan?.legs?.forEach { leg ->
            if (leg.status != DayReplayLegStatus.WALK || leg.waypoints.size < 2) return@forEach
            val path = Path()
            leg.waypoints.forEachIndexed { index, point ->
                val offset = wgsToScreen(point.first, point.second)
                if (index == 0) path.moveTo(offset.x, offset.y) else path.lineTo(offset.x, offset.y)
            }
            drawPath(
                path = path,
                color = alternateRouteColor.copy(alpha = 0.55f),
                style = Stroke(
                    width = 2.5f.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f), 0f)
                )
            )
        }

        // 2. 当前方案步行路径折线
        data.primaryPlan?.legs?.forEach { leg ->
            if (leg.status != DayReplayLegStatus.WALK || leg.waypoints.size < 2) return@forEach
            val path = Path()
            leg.waypoints.forEachIndexed { index, point ->
                val offset = wgsToScreen(point.first, point.second)
                if (index == 0) path.moveTo(offset.x, offset.y) else path.lineTo(offset.x, offset.y)
            }
            drawPath(
                path = path,
                color = primaryRouteColor.copy(alpha = 0.45f),
                style = Stroke(width = 5f.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // 3. 停靠点编号标记（原生画布画数字，与底图标注同一绘制路径）
        val textPaint = Paint().apply {
            isAntiAlias = true
            color = android.graphics.Color.WHITE
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textSize = 9f.dp.toPx()
        }
        fun drawStopMarker(offset: Offset, index: Int, fill: Color, radius: Float) {
            drawCircle(color = stopStroke, radius = radius + 1.6f.dp.toPx(), center = offset)
            drawCircle(color = fill, radius = radius, center = offset)
            val baseline = offset.y - (textPaint.descent() + textPaint.ascent()) / 2f
            drawContext.canvas.nativeCanvas.drawText((index + 1).toString(), offset.x, baseline, textPaint)
        }
        data.primaryPlan?.stops?.forEachIndexed { index, stop ->
            val building = stop.building ?: return@forEachIndexed
            drawStopMarker(
                offset = wgsToScreen(building.latitude, building.longitude),
                index = index,
                fill = stopFill,
                radius = 8f.dp.toPx()
            )
        }
        data.alternatePlan?.stops?.forEachIndexed { index, stop ->
            val building = stop.building ?: return@forEachIndexed
            drawStopMarker(
                offset = wgsToScreen(building.latitude, building.longitude),
                index = index,
                fill = alternateStopFill.copy(alpha = 0.8f),
                radius = 5.5f.dp.toPx()
            )
        }

        // 4. 回放游标位置标记：空心环 + 实心点；位置未知（地点未解析）时不绘制
        val lat = data.playback.latitude
        val lon = data.playback.longitude
        if (lat != null && lon != null && data.playback.phase != DayReplayPhase.EMPTY) {
            val center = wgsToScreen(lat, lon)
            drawCircle(color = Color.White.copy(alpha = 0.9f), radius = 10f.dp.toPx(), center = center)
            drawCircle(color = playbackColor, radius = 8.5f.dp.toPx(), center = center)
            drawCircle(color = Color.White, radius = 3f.dp.toPx(), center = center)
        }
    }
}
