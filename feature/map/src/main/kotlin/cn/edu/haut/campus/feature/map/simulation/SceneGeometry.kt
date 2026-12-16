package cn.edu.haut.campus.feature.map.simulation

import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** 片区局部米制坐标，北向为正。立体柱只是入口标记，不推算建筑轮廓、高度或室内通道。 */
internal data class Vertex(val x: Double, val y: Double, val z: Double = 0.0)
internal data class Projected(val x: Float, val y: Float, val depth: Double)

internal class DistrictCamera(
    width: Float,
    height: Float,
    yawDegrees: Float,
    tiltDegrees: Float,
    zoom: Float,
    focus: Junction? = null,
) {
    private val yaw = Math.toRadians(yawDegrees.toDouble())
    private val tilt = Math.toRadians(tiltDegrees.toDouble())
    private val centreX = width / 2f
    private val centreY = height * 0.55f
    private val points = TeachingDistrict.points.values
    private val lon = focus?.lon ?: (points.minOf { it.lon } + points.maxOf { it.lon }) / 2
    private val lat = focus?.lat ?: (points.minOf { it.lat } + points.maxOf { it.lat }) / 2
    private val scale = min(width / 1320.0, height / 1240.0) * zoom.coerceIn(1f, 3f)

    fun ground(point: Junction) = Vertex((point.lon - lon) * 111_320 * cos(Math.toRadians(lat)), (point.lat - lat) * 111_320)

    fun project(v: Vertex): Projected {
        val across = v.x * cos(yaw) - v.y * sin(yaw)
        val away = v.x * sin(yaw) + v.y * cos(yaw)
        val depth = away * cos(tilt) - v.z * sin(tilt)
        val up = away * sin(tilt) + v.z * cos(tilt)
        val perspective = scale * 3200.0 / (3200.0 + depth)
        return Projected(centreX + (across * perspective).toFloat(), centreY - (up * perspective).toFloat(), depth)
    }

    fun marker(point: Junction, tall: Boolean): List<List<Projected>> {
        val centre = ground(point)
        val roof = if (tall) 94.0 else 56.0
        val ring = (0..5).map { i ->
            val angle = Math.PI * i / 3
            Vertex(centre.x + 21 * cos(angle), centre.y + 21 * sin(angle))
        }
        val walls = ring.indices.map { i ->
            val a = ring[i]
            val b = ring[(i + 1) % ring.size]
            listOf(a, b, b.copy(z = roof), a.copy(z = roof)).map(::project)
        }
        return walls.sortedByDescending { face -> face.sumOf { it.depth } } +
            listOf(ring.map { project(it.copy(z = roof)) })
    }
}

/** 只沿用地图已加载的外环。垂直比例是分层示意，不把楼层索引解释为实测高度。 */
internal data class DistrictShell(
    val building: String?,
    val ring: List<Junction>,
    val levels: IntRange?,
)

internal fun districtShells(dataset: cn.edu.haut.campus.core.location.GisCampusVectorDataset?): List<DistrictShell> {
    val points = TeachingDistrict.points.values
    val latitude = points.minOf { it.lat }..points.maxOf { it.lat }
    val longitude = points.minOf { it.lon }..points.maxOf { it.lon }
    return dataset?.buildings.orEmpty().mapNotNull { footprint ->
        if (footprint.centerLat !in latitude || footprint.centerLon !in longitude ||
            footprint.outerRing.size !in 3..2048 ||
            footprint.outerRing.any { it.latitude !in latitude || it.longitude !in longitude }
        ) return@mapNotNull null
        val ring = footprint.outerRing.map { Junction("", "", it.latitude, it.longitude) }
            .let { if (it.first() == it.last()) it.dropLast(1) else it }
        if (ring.distinct().size < 3) return@mapNotNull null
        val levels = (footprint.minLevelIndex..footprint.maxLevelIndex)
            .takeIf { it.first >= 0 && it.last in 1..19 && !it.isEmpty() }
        DistrictShell(footprint.matchedBuildingId, ring, levels)
    }
}

internal fun DistrictCamera.shellFaces(shell: DistrictShell, cut: Int?): List<List<Projected>> {
    val base = shell.ring.map(::ground)
    val top = (cut?.takeIf { shell.levels?.contains(it) == true } ?: shell.levels?.last)
    val relief = if (top == null) 10.0 else 10.0 + top * 4.0
    val roof = base.map { project(it.copy(z = relief)) }
    val ground = base.map(::project)
    val walls = ground.indices.map { i ->
        val j = (i + 1) % ground.size
        listOf(ground[i], ground[j], roof[j], roof[i])
    }
    return walls.sortedByDescending { face -> face.sumOf { it.depth } } + listOf(roof)
}
