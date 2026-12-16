package cn.edu.haut.campus.feature.map.simulation

import cn.edu.haut.campus.core.location.CampusMapNavigator
import cn.edu.haut.campus.core.model.Building
import java.util.PriorityQueue
import kotlin.math.ceil
import kotlin.math.hypot

internal data class Junction(val id: String, val name: String, val lat: Double, val lon: Double) {
    fun metresTo(other: Junction): Int =
        CampusMapNavigator.calculateDistanceMeters(lat, lon, other.lat, other.lon)
}

internal data class Street(val a: String, val b: String, val name: String)

/** 页面内的假设，不能写入地图实况、校舍档案或个人日程。 */
internal data class WalkScenario(
    val rain: Boolean = false,
    val closedRoad: String? = null,
    val closedEntry: String? = null,
    val reserve: Int = 0,
) {
    init {
        require(reserve in 0..60)
    }

    val speed: Int get() = if (rain) 54 else 72
    fun minutes(metres: Int): Int = ceil(metres.toDouble() / speed).toInt()
}

internal data class DistrictPath(
    val points: List<Junction>,
    val roads: List<String>,
    val metres: Int,
    val minutes: Int,
) {
    /** 按路段长度插值，不能从起点穿过封闭道路直接连到终点。 */
    fun position(fraction: Double): Junction {
        var left = metres * fraction.coerceIn(0.0, 1.0)
        for ((a, b) in points.zipWithNext()) {
            val length = a.metresTo(b)
            if (length > 0 && left < length) {
                val t = left / length
                return Junction("", "", a.lat + (b.lat - a.lat) * t, a.lon + (b.lon - a.lon) * t)
            }
            left -= length
        }
        return points.last()
    }
}

/** 需要同校区、明确入口和相符的目录坐标。不同校区复用楼号时不能套用这张图。 */
internal fun Building.districtEntry(): String? {
    if (campusId != "lianhuajie" || !latitude.isFinite() || !longitude.isFinite() ||
        latitude !in -90.0..90.0 || longitude !in -180.0..180.0
    ) return null
    val node = TeachingDistrict.entrances[id]?.let(TeachingDistrict.points::get) ?: return null
    // 目录楼宇中心与路网入口相距过大时不推断接驳。这里只检验已映射的楼号，不吸附到最近楼。
    val approximate = hypot((latitude - node.lat) * 111_320, (longitude - node.lon) * 91_500)
    return node.id.takeIf { approximate <= 120 }
}

internal class DistrictRouter(val scenario: WalkScenario) {
    private data class Edge(val to: String, val metres: Int, val road: String)
    private data class Visit(val node: String, val cost: Int)

    private val nodes = TeachingDistrict.points
    private val adjacency = buildMap<String, MutableList<Edge>> {
        for (street in TeachingDistrict.streets) {
            if (street.name == scenario.closedRoad ||
                street.a == scenario.closedEntry || street.b == scenario.closedEntry
            ) continue
            val distance = nodes.getValue(street.a).metresTo(nodes.getValue(street.b))
            getOrPut(street.a) { mutableListOf() }.add(Edge(street.b, distance, street.name))
            getOrPut(street.b) { mutableListOf() }.add(Edge(street.a, distance, street.name))
        }
    }

    /** 每种情景只使用剩余的双向边。孤立入口与片区外地点没有可展示的路径。 */
    fun route(from: String, to: String): DistrictPath? {
        if (from !in nodes || to !in nodes || from == scenario.closedEntry || to == scenario.closedEntry) return null
        val costs = mutableMapOf(from to 0)
        val previous = mutableMapOf<String, Pair<String, String>>()
        val queue = PriorityQueue(compareBy<Visit> { it.cost }.thenBy { it.node })
        queue.add(Visit(from, 0))
        while (queue.isNotEmpty()) {
            val (current, cost) = queue.remove()
            if (cost != costs[current]) continue
            if (current == to) break
            for (edge in adjacency[current].orEmpty()) {
                val next = cost + edge.metres
                if (next >= (costs[edge.to] ?: Int.MAX_VALUE)) continue
                costs[edge.to] = next
                previous[edge.to] = current to edge.road
                queue.add(Visit(edge.to, next))
            }
        }
        val total = costs[to] ?: return null
        val points = mutableListOf(nodes.getValue(to))
        val roads = mutableListOf<String>()
        var cursor = to
        while (cursor != from) {
            val (parent, name) = previous.getValue(cursor)
            points += nodes.getValue(parent)
            if (roads.lastOrNull() != name) roads += name
            cursor = parent
        }
        return DistrictPath(points.reversed(), roads.reversed(), total, scenario.minutes(total))
    }
}
