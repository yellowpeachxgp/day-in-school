package cn.edu.haut.campus.feature.map.simulation

import cn.edu.haut.campus.core.campusgraph.LegacyCampusGraphMigration
import cn.edu.haut.campus.core.timeline.EventStatus
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.feature.map.replay.DayReplayStop
import kotlin.math.abs

internal enum class TransferResult {
    ENOUGH, TIGHT, LATE, OVERLAP, MISSING_TIME, MISSING_PLACE, CROSS_CAMPUS, OUTSIDE, BLOCKED
}

internal data class Transfer(
    val from: DayReplayStop,
    val to: DayReplayStop,
    val result: TransferResult,
    val path: DistrictPath? = null,
    val margin: Int? = null,
    val climbed: Int? = null,
) {
    val gap: Int? get() = from.endMinute?.let { to.startMinute - it }
    val atRisk get() = result in setOf(TransferResult.OVERLAP, TransferResult.LATE, TransferResult.TIGHT,
        TransferResult.BLOCKED, TransferResult.CROSS_CAMPUS)
}

internal data class SimulatedDay(val stops: List<DayReplayStop>, val transfers: List<Transfer>) {
    val walkingMetres = transfers.sumOf { it.path?.metres ?: 0 }
    val walkingMinutes = transfers.sumOf { it.path?.minutes ?: 0 }
    val knownClimb = transfers.mapNotNull { it.climbed }.takeIf { it.isNotEmpty() }?.sum()
    val crossCampus = transfers.count { it.result == TransferResult.CROSS_CAMPUS }
    val risks = transfers.count { it.atRisk }
    val unknown = transfers.count { !it.atRisk && it.margin == null }

    /** 游标只沿可核对的路段移动。课程重叠、无定位与上课期间均不绘制虚构移动。 */
    fun traveller(minute: Float): Junction? {
        if (stops.any { minute >= it.startMinute && minute < it.endOrFallback }) return null
        for (leg in transfers) {
            val start = leg.from.endMinute ?: continue
            val route = leg.path ?: continue
            if (route.minutes > 0 && minute >= start && minute < minOf(start + route.minutes, leg.to.startMinute)) {
                return route.position((minute - start).toDouble() / route.minutes)
            }
        }
        return null
    }
}

/** 不拆分教室号猜层数。只认同楼、同校区、原文唯一命中的校园图房间。 */
internal class DistrictDirectory {
    private val graph = LegacyCampusGraphMigration.migrateHautLegacySnapshot()
    private val campus = LegacyCampusGraphMigration.LIANHUAJIE_CAMPUS_ID
    private val buildings = graph.buildings(campus).associateBy { it.legacyBuildingId }

    fun levels(id: String): List<String> = buildings[id]?.let { building ->
        graph.floors(building.ref).sortedBy { it.levelIndex }.map { it.floorLabel }
    }.orEmpty()

    fun facilities(id: String): List<String> = buildings[id]?.let { building ->
        graph.facilities(campusId = campus).filter { it.buildingRef == building.ref }.map { it.name }.distinct()
    }.orEmpty()

    fun level(stop: DayReplayStop): Int? {
        val raw = stop.rawRoom?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val building = stop.building?.takeIf { it.districtEntry() != null }?.let { buildings[it.id] } ?: return null
        val floor = graph.rooms(building.ref).singleOrNull { it.roomNumber == raw || it.name == raw }?.floorRef ?: return null
        return graph.floors(building.ref).singleOrNull { it.ref == floor }?.levelIndex
    }
}

internal fun DistrictRouter.simulate(
    stops: List<DayReplayStop>,
    level: (DayReplayStop) -> Int? = { null },
): SimulatedDay {
    val ordered = stops.filter { it.status != EventStatus.CANCELLED_TODAY &&
        it.kind != TimelineKind.OPPORTUNITY_MILESTONE && it.kind != TimelineKind.TASK_DUE }
        .sortedBy { it.startMinute }
    return SimulatedDay(ordered, ordered.zipWithNext { a, b ->
        val first = a.building
        val second = b.building
        val end = a.endMinute
        val origin = first?.districtEntry()
        val target = second?.districtEntry()
        when {
            end == null -> Transfer(a, b, TransferResult.MISSING_TIME)
            first == null || second == null -> Transfer(a, b, TransferResult.MISSING_PLACE)
            first.campusId.isNotBlank() && second.campusId.isNotBlank() && first.campusId != second.campusId ->
                Transfer(a, b, TransferResult.CROSS_CAMPUS)
            origin == null || target == null -> Transfer(a, b, TransferResult.OUTSIDE)
            else -> {
                val path = route(origin, target) ?: return@zipWithNext Transfer(a, b, TransferResult.BLOCKED)
                val margin = b.startMinute - end - path.minutes - scenario.reserve
                val risk = when {
                    b.startMinute < end -> TransferResult.OVERLAP
                    margin < 0 -> TransferResult.LATE
                    margin < 3 -> TransferResult.TIGHT
                    else -> TransferResult.ENOUGH
                }
                val climb = if (first.id == second.id) {
                    level(a)?.let { start -> level(b)?.let { (it - start).coerceAtLeast(0) } }
                } else null
                Transfer(a, b, risk, path, margin, climb)
            }
        }
    })
}

internal fun DayReplayStop.canShift(delta: Int): Boolean =
    kind in setOf(TimelineKind.COURSE, TimelineKind.PRACTICE) && status != EventStatus.CANCELLED_TODAY &&
        startMinute + delta in 0..1439 && endMinute != null && endMinute + delta in 1..1440

/** 第二方案可以取另一天，也可以手动试排其中一节课。只复制值，绝不写回课表。 */
internal fun trialTimetable(stops: List<DayReplayStop>, id: String?, delta: Int): List<DayReplayStop> {
    if (id == null || delta == 0) return stops
    require(delta in -120..120)
    val chosen = stops.single { it.eventId == id && it.canShift(delta) }
    return stops.map {
        if (it !== chosen) it else it.copy(startMinute = it.startMinute + delta, endMinute = it.endOrFallback + delta)
    }
}

internal data class WalkCalibration(val predicted: Int, val observed: Int) {
    init {
        require(predicted > 0 && observed in 1..240)
    }
    val errorMinutes = abs(predicted - observed)
    val relativePercent = 100 * errorMinutes / observed
}
