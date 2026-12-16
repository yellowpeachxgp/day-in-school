package cn.edu.haut.campus.feature.map.replay

import cn.edu.haut.campus.core.model.Building
import cn.edu.haut.campus.core.solver.SolverLocation
import cn.edu.haut.campus.core.solver.TravelTimeEstimate
import cn.edu.haut.campus.core.solver.TravelTimeMatrix
import cn.edu.haut.campus.core.timeline.EventStatus
import java.time.LocalDate
import kotlin.math.cos

/**
 * 一日回放纯逻辑引擎：把当天事件流投影为停靠点序列，计算步行衔接、
 * 通勤统计与任意分钟游标对应的回放位置。不依赖 Android、Compose 或仓库。
 */
internal object DayReplayEngine {

    /**
     * 由一天的事件输入构建回放计划。
     *
     * 已取消（CANCELLED_TODAY）事件不参与路线；时间不确定事件保留锚点但停留时长为零。
     * 通勤分钟只来自 [matrix]（与求解器同口径），步行距离与折线来自 [estimator]。
     */
    fun buildPlan(
        label: String,
        date: LocalDate,
        inputs: List<DayReplayStopInput>,
        resolveBuilding: (DayReplayStopInput) -> Building?,
        matrix: TravelTimeMatrix,
        estimator: WalkingLegEstimator
    ): DayReplayPlan {
        val (reminders, trips) = inputs
            .filter { it.status != EventStatus.CANCELLED_TODAY }
            .sortedWith(
                compareBy<DayReplayStopInput> { it.startMinute }
                    .thenBy { it.endMinute ?: it.startMinute }
                    .thenBy { it.eventId }
            )
            .partition { it.timeOnly }
        val stops = trips.map { input ->
            DayReplayStop(
                eventId = input.eventId,
                kind = input.kind,
                title = input.title,
                startMinute = input.startMinute,
                endMinute = input.endMinute,
                rawRoom = input.rawRoom,
                building = resolveBuilding(input),
                status = input.status
            )
        }

        val legs = mutableListOf<DayReplayLeg>()
        for (index in 0 until (stops.size - 1).coerceAtLeast(0)) {
            val from = stops[index]
            val to = stops[index + 1]
            legs.add(buildLeg(index, index + 1, from, to, matrix, estimator))
        }
        return DayReplayPlan(
            label = label,
            date = date,
            stops = stops,
            legs = legs,
            stats = computeStats(legs),
            reminders = reminders
        )
    }

    private fun buildLeg(
        fromIndex: Int,
        toIndex: Int,
        from: DayReplayStop,
        to: DayReplayStop,
        matrix: TravelTimeMatrix,
        estimator: WalkingLegEstimator
    ): DayReplayLeg {
        val fromBuilding = from.building
        val toBuilding = to.building
        if (fromBuilding == null || toBuilding == null) {
            return DayReplayLeg(fromIndex, toIndex, DayReplayLegStatus.UNRESOLVED, null, null, emptyList())
        }
        if (fromBuilding.id == toBuilding.id) {
            return DayReplayLeg(
                fromIndex, toIndex, DayReplayLegStatus.SAME_BUILDING, 0, 0,
                listOf(fromBuilding.latitude to fromBuilding.longitude)
            )
        }
        val estimate = matrix.estimate(
            SolverLocation(buildingId = fromBuilding.id),
            SolverLocation(buildingId = toBuilding.id)
        )
        return when (estimate) {
            is TravelTimeEstimate.NotWithinBreak -> DayReplayLeg(
                fromIndex, toIndex, DayReplayLegStatus.CROSS_CAMPUS, null, null, emptyList()
            )
            is TravelTimeEstimate.Unknown -> DayReplayLeg(
                fromIndex, toIndex, DayReplayLegStatus.UNRESOLVED, null, null, emptyList()
            )
            is TravelTimeEstimate.Reachable -> {
                val walk = estimator.estimate(fromBuilding, toBuilding)
                if (walk == null) {
                    DayReplayLeg(fromIndex, toIndex, DayReplayLegStatus.UNRESOLVED, null, null, emptyList())
                } else {
                    DayReplayLeg(
                        fromStopIndex = fromIndex,
                        toStopIndex = toIndex,
                        status = DayReplayLegStatus.WALK,
                        distanceMeters = walk.distanceMeters,
                        minutes = estimate.minutes,
                        waypoints = walk.waypoints
                    )
                }
            }
        }
    }

    private fun computeStats(legs: List<DayReplayLeg>): DayReplayCommuteStats {
        var meters = 0
        var minutes = 0
        var crossings = 0
        var walkLegs = 0
        var crossCampus = 0
        var unresolved = 0
        legs.forEach { leg ->
            when (leg.status) {
                DayReplayLegStatus.WALK -> {
                    walkLegs += 1
                    crossings += 1
                    meters += leg.distanceMeters ?: 0
                    minutes += leg.minutes ?: 0
                }
                DayReplayLegStatus.CROSS_CAMPUS -> {
                    crossCampus += 1
                    crossings += 1
                }
                DayReplayLegStatus.UNRESOLVED -> unresolved += 1
                DayReplayLegStatus.SAME_BUILDING -> Unit
            }
        }
        return DayReplayCommuteStats(
            walkMeters = meters,
            walkMinutes = minutes,
            buildingCrossings = crossings,
            walkLegs = walkLegs,
            crossCampusLegs = crossCampus,
            unresolvedLegs = unresolved
        )
    }

    fun compare(primary: DayReplayPlan, alternate: DayReplayPlan): DayReplayComparison =
        DayReplayComparison(primary, alternate)

    /**
     * 计算 [minute] 游标对应的回放位置。
     *
     * 步行模型（轻量、确定性）：步行发生在间隙末尾、恰好赶在下一事件开始时到达；
     * 步行耗时超过间隙时整段间隙都在走（表示会迟到）。步行结束后到下一事件开始前
     * 视为已到达下一栋楼等待。
     */
    fun playbackPosition(plan: DayReplayPlan, minute: Float): DayReplayPlaybackPosition {
        val stops = plan.stops
        if (stops.isEmpty()) {
            return DayReplayPlaybackPosition(DayReplayPhase.EMPTY, minute, null, null, null, null, null)
        }
        val first = stops.first()
        if (minute < first.startMinute) {
            return DayReplayPlaybackPosition(
                DayReplayPhase.BEFORE_FIRST, minute,
                first.building?.latitude, first.building?.longitude,
                stopIndex = 0, legIndex = null, legProgress = null
            )
        }
        stops.forEachIndexed { index, stop ->
            val end = stop.endMinute
            if (end != null && minute >= stop.startMinute && minute < end) {
                return DayReplayPlaybackPosition(
                    DayReplayPhase.IN_EVENT, minute,
                    stop.building?.latitude, stop.building?.longitude,
                    stopIndex = index, legIndex = null, legProgress = null
                )
            }
        }
        for (index in 0 until stops.size - 1) {
            val prev = stops[index]
            val next = stops[index + 1]
            val gapStart = prev.endOrFallback
            val gapEnd = next.startMinute
            if (minute < gapStart || minute >= gapEnd) continue
            val leg = plan.legs.firstOrNull { it.fromStopIndex == index && it.toStopIndex == index + 1 }
            val walkMinutes = if (leg?.status == DayReplayLegStatus.WALK) leg.minutes ?: 0 else 0
            if (walkMinutes > 0 && leg != null) {
                val gapLength = (gapEnd - gapStart).coerceAtLeast(0)
                val walkDuration = walkMinutes.coerceAtMost(gapLength.coerceAtLeast(1))
                val walkStart = (gapEnd - walkDuration).coerceAtLeast(gapStart)
                val walkEnd = walkStart + walkDuration
                if (minute >= walkStart && minute < walkEnd) {
                    val progress = ((minute - walkStart) / walkDuration).coerceIn(0f, 1f)
                    val point = interpolatePolyline(leg.waypoints, progress)
                    return DayReplayPlaybackPosition(
                        DayReplayPhase.WALKING, minute,
                        point?.first, point?.second,
                        stopIndex = index + 1, legIndex = index, legProgress = progress
                    )
                }
                if (minute >= walkEnd) {
                    return DayReplayPlaybackPosition(
                        DayReplayPhase.FREE_GAP, minute,
                        next.building?.latitude, next.building?.longitude,
                        stopIndex = index + 1, legIndex = null, legProgress = null
                    )
                }
            }
            return DayReplayPlaybackPosition(
                DayReplayPhase.FREE_GAP, minute,
                prev.building?.latitude, prev.building?.longitude,
                stopIndex = index + 1, legIndex = null, legProgress = null
            )
        }
        val last = stops.last()
        return DayReplayPlaybackPosition(
            DayReplayPhase.AFTER_LAST, minute,
            last.building?.latitude, last.building?.longitude,
            stopIndex = stops.size - 1, legIndex = null, legProgress = null
        )
    }

    /**
     * 沿 WGS-84 折线按距离比例 [fraction] 插值；短距离用平面近似（经度按 cos 纬度缩放），
     * 对校园内 <1km 的步行段误差可忽略。空折线返回 null，单点折线恒返回该点。
     */
    fun interpolatePolyline(points: List<Pair<Double, Double>>, fraction: Float): Pair<Double, Double>? {
        if (points.isEmpty()) return null
        if (points.size == 1) return points.first()
        val clamped = fraction.coerceIn(0f, 1f)
        val lengths = ArrayList<Double>(points.size - 1)
        var total = 0.0
        for (i in 0 until points.size - 1) {
            val length = planarDistanceMeters(points[i], points[i + 1])
            lengths.add(length)
            total += length
        }
        if (total <= 0.0) return points.first()
        var target = total * clamped
        for (i in lengths.indices) {
            val length = lengths[i]
            if (target <= length && length > 0.0) {
                val ratio = target / length
                val a = points[i]
                val b = points[i + 1]
                return a.first + (b.first - a.first) * ratio to a.second + (b.second - a.second) * ratio
            }
            target -= length
        }
        return points.last()
    }

    private fun planarDistanceMeters(a: Pair<Double, Double>, b: Pair<Double, Double>): Double {
        val latScale = 111_320.0
        val lonScale = 111_320.0 * cos(Math.toRadians((a.first + b.first) / 2.0))
        val dLat = (b.first - a.first) * latScale
        val dLon = (b.second - a.second) * lonScale
        return kotlin.math.hypot(dLat, dLon)
    }
}
