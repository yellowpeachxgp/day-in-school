package cn.edu.haut.campus.feature.map.replay

import cn.edu.haut.campus.core.location.CampusMapNavigator
import cn.edu.haut.campus.core.model.Building
import cn.edu.haut.campus.core.solver.SolverLocation
import cn.edu.haut.campus.core.solver.TravelTimeEstimate
import cn.edu.haut.campus.core.solver.TravelTimeMatrix

/** 一段可步行衔接的估计结果；[waypoints] 为 WGS-84 折线（含起止）。 */
internal data class WalkingLegEstimate(
    val distanceMeters: Int,
    val minutes: Int,
    val waypoints: List<Pair<Double, Double>>
) {
    init {
        require(distanceMeters >= 0) { "步行距离不能为负" }
        require(minutes >= 0) { "步行分钟不能为负" }
    }
}

/** 楼宇间步行估计端口；生产实现复用校园路网导航，测试可注入确定性实现。 */
internal fun interface WalkingLegEstimator {
    fun estimate(from: Building, to: Building): WalkingLegEstimate?
}

/**
 * 基于 [CampusMapNavigator] 既有校内路网/直线折距估计的步行估计器。
 *
 * 复用与校内导航完全相同的距离与分钟口径（莲花街走路网、其余校区直线×1.18、72 米/分钟），
 * 不引入第二套步行速度假设。
 */
internal class NavigatorWalkingLegEstimator(
    private val allBuildings: List<Building>
) : WalkingLegEstimator {
    override fun estimate(from: Building, to: Building): WalkingLegEstimate? {
        if (from.id == to.id) {
            return WalkingLegEstimate(
                distanceMeters = 0,
                minutes = 0,
                waypoints = listOf(from.latitude to from.longitude)
            )
        }
        val plan = runCatching {
            CampusMapNavigator.buildInAppNavigationPlan(
                userLocation = null,
                fallbackOriginBuilding = from,
                destinationBuilding = to,
                allBuildings = allBuildings,
                rawClassroom = null
            )
        }.getOrNull() ?: return null
        val points = plan.routePoints.map { it.latitude to it.longitude }
        return WalkingLegEstimate(
            distanceMeters = plan.estimatedWalkDistanceMeters,
            minutes = plan.estimatedWalkMinutes,
            waypoints = if (points.size >= 2) {
                points
            } else {
                listOf(
                    from.latitude to from.longitude,
                    to.latitude to to.longitude
                )
            }
        )
    }
}

/** 楼宇校区键归一化：空白与 lianhuajie 视为同一主校区，与导航实现口径一致。 */
internal fun normalizedReplayCampusKey(campusId: String): String = when {
    campusId.isBlank() -> "lianhuajie"
    campusId.contains("lianhuajie", ignoreCase = true) -> "lianhuajie"
    campusId.contains("songshan", ignoreCase = true) -> "songshanlu"
    else -> campusId
}

internal fun sameReplayCampus(a: Building, b: Building): Boolean =
    normalizedReplayCampusKey(a.campusId) == normalizedReplayCampusKey(b.campusId)

/**
 * 一日回放通勤时间的 [TravelTimeMatrix] 桥接。
 *
 * 求解器语义保持保守：未知楼栋对返回 [TravelTimeEstimate.Unknown]，跨校区返回
 * [TravelTimeEstimate.NotWithinBreak]；只有同校区且步行估计成功才返回可达分钟。
 * 回放引擎累计通勤分钟时只使用本矩阵，保证「通勤时间对比」与求解器同一口径。
 */
internal class ReplayTravelTimeMatrix(
    private val buildingsById: Map<String, Building>,
    private val estimator: WalkingLegEstimator
) : TravelTimeMatrix {
    override fun estimate(from: SolverLocation, to: SolverLocation): TravelTimeEstimate {
        val fromBuilding = from.buildingId?.let(buildingsById::get) ?: return TravelTimeEstimate.Unknown
        val toBuilding = to.buildingId?.let(buildingsById::get) ?: return TravelTimeEstimate.Unknown
        if (fromBuilding.id == toBuilding.id) return TravelTimeEstimate.Reachable(0)
        if (!sameReplayCampus(fromBuilding, toBuilding)) return TravelTimeEstimate.NotWithinBreak
        val leg = estimator.estimate(fromBuilding, toBuilding) ?: return TravelTimeEstimate.Unknown
        return TravelTimeEstimate.Reachable(leg.minutes)
    }
}
