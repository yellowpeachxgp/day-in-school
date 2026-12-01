package cn.edu.haut.campus.feature.map.replay.ui

import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.MapSurfaceTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.location.CampusMapNavigator
import cn.edu.haut.campus.core.location.CampusMapViewportMath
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
 * 全部路线、标记与游标配色均走 [MapSurfaceTokens] 与 [ColorTokens]，自适应深浅色主题。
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
    val isDark = XPeachTheme.isDark
    val boldSansTypeface = remember { Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD) }
    val markerTextInk = if (isDark) ColorTokens.OnDarkAccentInk else ColorTokens.CardLight
    val textPaint = remember(markerTextInk, boldSansTypeface) {
        Paint().apply {
            isAntiAlias = true
            color = markerTextInk.toArgb()
            textAlign = Paint.Align.CENTER
            typeface = boldSansTypeface
        }
    }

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

        val primaryRouteColor = MapSurfaceTokens.routePrimary(isDark)
        val alternateRouteColor = if (isDark) ColorTokens.WarnDark else MapSurfaceTokens.RouteAlternate
        val stopFill = primaryRouteColor
        val stopStroke = ColorTokens.CardLight
        val alternateStopFill = alternateRouteColor
        val playbackColor = if (isDark) ColorTokens.DangerDark else MapSurfaceTokens.RoutePlayback

        val alternateStrokeWidthPx = TouchTargetTokens.CompactLoadingStrokeWidth.toPx()
        val primaryStrokeWidthPx = (BorderTokens.Heavy + BorderTokens.Medium).toPx()
        val stopRingExtraPx = BorderTokens.AccentRing.toPx()
        val primaryStopRadiusPx = SizeTokens.IndicatorMd.toPx()
        val alternateStopRadiusPx = TouchTargetTokens.MetricChartSelectedPointRadius.toPx()
        val playbackHaloRadiusPx = SizeTokens.IndicatorLg.toPx()
        val playbackCoreRadiusPx = SizeTokens.IndicatorMd.toPx()
        val playbackDotRadiusPx = SpacingTokens.Compact.toPx()
        textPaint.textSize = SpacingTokens.BadgeHorizontal.toPx()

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
                color = alternateRouteColor.copy(alpha = 0.62f),
                style = Stroke(
                    width = alternateStrokeWidthPx,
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
                color = primaryRouteColor.copy(alpha = 0.56f),
                style = Stroke(width = primaryStrokeWidthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // 3. 停靠点编号标记（原生画布画数字，与底图标注同一绘制路径）
        fun drawStopMarker(offset: Offset, index: Int, fill: Color, radius: Float) {
            drawCircle(color = stopStroke, radius = radius + stopRingExtraPx, center = offset)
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
                radius = primaryStopRadiusPx
            )
        }
        data.alternatePlan?.stops?.forEachIndexed { index, stop ->
            val building = stop.building ?: return@forEachIndexed
            drawStopMarker(
                offset = wgsToScreen(building.latitude, building.longitude),
                index = index,
                fill = alternateStopFill.copy(alpha = 0.85f),
                radius = alternateStopRadiusPx
            )
        }

        // 4. 回放游标位置标记：空心环 + 实心点；位置未知（地点未解析）时不绘制
        val lat = data.playback.latitude
        val lon = data.playback.longitude
        if (lat != null && lon != null && data.playback.phase != DayReplayPhase.EMPTY) {
            val center = wgsToScreen(lat, lon)
            drawCircle(color = stopStroke.copy(alpha = 0.92f), radius = playbackHaloRadiusPx, center = center)
            drawCircle(color = playbackColor, radius = playbackCoreRadiusPx, center = center)
            drawCircle(color = stopStroke, radius = playbackDotRadiusPx, center = center)
        }
    }
}
