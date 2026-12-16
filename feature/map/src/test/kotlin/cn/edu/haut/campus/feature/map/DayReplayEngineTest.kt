package cn.edu.haut.campus.feature.map.replay

import cn.edu.haut.campus.core.model.Building
import cn.edu.haut.campus.core.model.CampusCategory
import cn.edu.haut.campus.core.solver.PrecomputedTravelTimeMatrix
import cn.edu.haut.campus.core.solver.SolverLocation
import cn.edu.haut.campus.core.solver.TravelPair
import cn.edu.haut.campus.core.solver.TravelTimeEstimate
import cn.edu.haut.campus.core.timeline.EventStatus
import cn.edu.haut.campus.core.timeline.TimelineKind
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DayReplayEngineTest {

    private val verifiedAt = LocalDate.of(2026, 1, 15)

    private fun building(id: String, campusId: String, lat: Double, lon: Double) = Building(
        id = id,
        campusId = campusId,
        name = "楼宇" + id,
        shortName = id,
        latitude = lat,
        longitude = lon,
        category = CampusCategory.TEACHING_BUILDING,
        entrances = listOf("正门"),
        description = "测试楼宇",
        verifiedAt = verifiedAt
    )

    private val bA = building("b_a", "lianhuajie", 34.83100, 113.54400)
    private val bB = building("b_b", "lianhuajie", 34.83200, 113.54500)
    private val bC = building("b_c", "songshanlu", 34.74060, 113.61855)

    private val straightLineEstimator = WalkingLegEstimator { from, to ->
        WalkingLegEstimate(
            distanceMeters = 120,
            minutes = 6,
            waypoints = listOf(
                from.latitude to from.longitude,
                to.latitude to to.longitude
            )
        )
    }

    private fun solverLocationOf(b: Building) = SolverLocation(buildingId = b.id)

    private fun matrixFor(pairs: Map<Pair<Building, Building>, TravelTimeEstimate>): PrecomputedTravelTimeMatrix =
        PrecomputedTravelTimeMatrix(
            entries = pairs.mapKeys { (key, _) -> TravelPair(solverLocationOf(key.first), solverLocationOf(key.second)) },
            missing = TravelTimeEstimate.Unknown
        )

    private fun input(
        id: String,
        start: Int,
        end: Int?,
        room: String? = "教室",
        buildingHint: String? = null,
        status: EventStatus = EventStatus.SCHEDULED,
        kind: TimelineKind = TimelineKind.COURSE
    ) = DayReplayStopInput(
        eventId = id,
        kind = kind,
        title = "事件" + id,
        startMinute = start,
        endMinute = end,
        rawRoom = room,
        buildingIdHint = buildingHint,
        status = status
    )

    private val date = LocalDate.of(2026, 11, 30)

    private fun resolverWith(map: Map<String, Building>): (DayReplayStopInput) -> Building? = { input ->
        input.buildingIdHint?.let(map::get)
    }

    @Test
    fun buildPlanSortsStopsAndExcludesCancelled() {
        val inputs = listOf(
            input("late", 600, 700, buildingHint = "b_b"),
            input("cancelled", 500, 540, buildingHint = "b_a", status = EventStatus.CANCELLED_TODAY),
            input("early", 480, 560, buildingHint = "b_a")
        )
        val plan = DayReplayEngine.buildPlan(
            label = "当前",
            date = date,
            inputs = inputs,
            resolveBuilding = resolverWith(mapOf("b_a" to bA, "b_b" to bB)),
            matrix = matrixFor(mapOf((bA to bB) to TravelTimeEstimate.Reachable(6))),
            estimator = straightLineEstimator
        )
        assertEquals(listOf("early", "late"), plan.stops.map { it.eventId })
        assertEquals(1, plan.legs.size)
        assertEquals(DayReplayLegStatus.WALK, plan.legs[0].status)
    }

    @Test
    fun walkLegUsesMatrixMinutesAndEstimatorDistance() {
        val inputs = listOf(
            input("one", 480, 560, buildingHint = "b_a"),
            input("two", 600, 700, buildingHint = "b_b")
        )
        val plan = DayReplayEngine.buildPlan(
            label = "当前",
            date = date,
            inputs = inputs,
            resolveBuilding = resolverWith(mapOf("b_a" to bA, "b_b" to bB)),
            matrix = matrixFor(mapOf((bA to bB) to TravelTimeEstimate.Reachable(9))),
            estimator = straightLineEstimator
        )
        val leg = plan.legs.single()
        assertEquals(DayReplayLegStatus.WALK, leg.status)
        assertEquals(9, leg.minutes)
        assertEquals(120, leg.distanceMeters)
        assertEquals(2, leg.waypoints.size)
        assertEquals(120, plan.stats.walkMeters)
        assertEquals(9, plan.stats.walkMinutes)
        assertEquals(1, plan.stats.buildingCrossings)
        assertEquals(1, plan.stats.walkLegs)
    }

    @Test
    fun sameBuildingLegProducesNoCommute() {
        val inputs = listOf(
            input("one", 480, 560, buildingHint = "b_a"),
            input("two", 600, 700, buildingHint = "b_a")
        )
        val plan = DayReplayEngine.buildPlan(
            label = "当前",
            date = date,
            inputs = inputs,
            resolveBuilding = resolverWith(mapOf("b_a" to bA)),
            matrix = matrixFor(emptyMap()),
            estimator = straightLineEstimator
        )
        assertEquals(DayReplayLegStatus.SAME_BUILDING, plan.legs.single().status)
        assertEquals(DayReplayCommuteStats.ZERO, plan.stats)
    }

    @Test
    fun crossCampusLegCountsCrossingButNoWalkMinutes() {
        val inputs = listOf(
            input("one", 480, 560, buildingHint = "b_a"),
            input("two", 600, 700, buildingHint = "b_c")
        )
        val plan = DayReplayEngine.buildPlan(
            label = "当前",
            date = date,
            inputs = inputs,
            resolveBuilding = resolverWith(mapOf("b_a" to bA, "b_c" to bC)),
            matrix = matrixFor(mapOf((bA to bC) to TravelTimeEstimate.NotWithinBreak)),
            estimator = straightLineEstimator
        )
        val leg = plan.legs.single()
        assertEquals(DayReplayLegStatus.CROSS_CAMPUS, leg.status)
        assertEquals(1, plan.stats.buildingCrossings)
        assertEquals(1, plan.stats.crossCampusLegs)
        assertEquals(0, plan.stats.walkMinutes)
        assertEquals(0, plan.stats.walkMeters)
    }

    @Test
    fun unresolvedBuildingLegIsCountedSeparately() {
        val inputs = listOf(
            input("one", 480, 560, buildingHint = "b_a"),
            input("two", 600, 700, buildingHint = null, room = null),
            input("three", 720, 800, buildingHint = "b_a")
        )
        val plan = DayReplayEngine.buildPlan(
            label = "当前",
            date = date,
            inputs = inputs,
            resolveBuilding = resolverWith(mapOf("b_a" to bA)),
            matrix = matrixFor(emptyMap()),
            estimator = straightLineEstimator
        )
        assertEquals(2, plan.legs.size)
        assertTrue(plan.legs.all { it.status == DayReplayLegStatus.UNRESOLVED })
        assertEquals(2, plan.stats.unresolvedLegs)
        assertEquals(0, plan.stats.walkMinutes)
        assertEquals(1, plan.unresolvedStopCount)
    }

    @Test
    fun matrixUnknownTreatsLegAsUnresolved() {
        val inputs = listOf(
            input("one", 480, 560, buildingHint = "b_a"),
            input("two", 600, 700, buildingHint = "b_b")
        )
        val plan = DayReplayEngine.buildPlan(
            label = "当前",
            date = date,
            inputs = inputs,
            resolveBuilding = resolverWith(mapOf("b_a" to bA, "b_b" to bB)),
            matrix = matrixFor(emptyMap()),
            estimator = straightLineEstimator
        )
        assertEquals(DayReplayLegStatus.UNRESOLVED, plan.legs.single().status)
    }

    @Test
    fun onlineDeadlineDoesNotCreateOrInterruptTheCommuteBetweenTwoLocations() {
        val visit = input("visit", 600, 620, buildingHint = "b_b", kind = TimelineKind.PROCEDURE_STEP)
        val deadline = input("online", 590, null, buildingHint = "b_c", kind = TimelineKind.OPPORTUNITY_MILESTONE)
        val lesson = input("lesson", 480, 560, buildingHint = "b_a")
        val plan = DayReplayEngine.buildPlan(
            "当天", date, listOf(deadline, lesson, visit),
            resolveBuilding = resolverWith(mapOf("b_a" to bA, "b_b" to bB, "b_c" to bC)),
            matrix = matrixFor(mapOf((bA to bB) to TravelTimeEstimate.Reachable(6))),
            estimator = straightLineEstimator
        )
        assertEquals(listOf(deadline), plan.reminders)
        assertEquals(listOf("lesson", "visit"), plan.stops.map { it.eventId })
        assertEquals(DayReplayLegStatus.WALK, plan.legs.single().status)
        assertEquals(120, plan.stats.walkMeters)
        assertEquals(0, plan.stats.unresolvedLegs)
        assertEquals(0, plan.stats.crossCampusLegs)
        assertEquals(DayReplayPhase.WALKING, DayReplayEngine.playbackPosition(plan, 597f).phase)
    }

    @Test
    fun comparisonComputesSignedDeltas() {
        fun plan(minutes: Int, meters: Int): DayReplayPlan =
            DayReplayEngine.buildPlan(
                label = "方案",
                date = date,
                inputs = listOf(
                    input("one", 480, 560, buildingHint = "b_a"),
                    input("two", 600, 700, buildingHint = "b_b")
                ),
                resolveBuilding = resolverWith(mapOf("b_a" to bA, "b_b" to bB)),
                matrix = matrixFor(mapOf((bA to bB) to TravelTimeEstimate.Reachable(minutes))),
                estimator = WalkingLegEstimator { _, _ ->
                    WalkingLegEstimate(meters, minutes, listOf(0.0 to 0.0, 1.0 to 1.0))
                }
            )
        val comparison = DayReplayEngine.compare(plan(6, 120), plan(15, 300))
        assertEquals(180, comparison.deltaMeters)
        assertEquals(9, comparison.deltaMinutes)
        assertEquals(0, comparison.deltaCrossings)
    }

    private fun simplePlan(): DayReplayPlan {
        // 8:00-9:40 在 b_a；10:00-11:40 在 b_b；步行 6 分钟，直线两折点
        val inputs = listOf(
            input("one", 480, 580, buildingHint = "b_a"),
            input("two", 600, 700, buildingHint = "b_b")
        )
        return DayReplayEngine.buildPlan(
            label = "当前",
            date = date,
            inputs = inputs,
            resolveBuilding = resolverWith(mapOf("b_a" to bA, "b_b" to bB)),
            matrix = matrixFor(mapOf((bA to bB) to TravelTimeEstimate.Reachable(6))),
            estimator = straightLineEstimator
        )
    }

    @Test
    fun playbackBeforeFirstStaysAtFirstBuilding() {
        val plan = simplePlan()
        val position = DayReplayEngine.playbackPosition(plan, 470f)
        assertEquals(DayReplayPhase.BEFORE_FIRST, position.phase)
        assertEquals(bA.latitude, position.latitude!!, 1e-9)
    }

    @Test
    fun playbackInEventStaysAtEventBuilding() {
        val plan = simplePlan()
        val position = DayReplayEngine.playbackPosition(plan, 500f)
        assertEquals(DayReplayPhase.IN_EVENT, position.phase)
        assertEquals(0, position.stopIndex)
        assertEquals(bA.latitude, position.latitude!!, 1e-9)
    }

    @Test
    fun playbackWalkingInterpolatesAlongLeg() {
        val plan = simplePlan()
        // 间隙 580..600，步行 6 分钟 → walkStart = 594，walkEnd = 600；中点 597 进度 0.5
        val position = DayReplayEngine.playbackPosition(plan, 597f)
        assertEquals(DayReplayPhase.WALKING, position.phase)
        assertEquals(0.5f, position.legProgress!!, 1e-3f)
        val midLat = (bA.latitude + bB.latitude) / 2.0
        assertEquals(midLat, position.latitude!!, 1e-4)
    }

    @Test
    fun playbackFreeGapBeforeWalkStaysAtPreviousBuilding() {
        val plan = simplePlan()
        val position = DayReplayEngine.playbackPosition(plan, 585f)
        assertEquals(DayReplayPhase.FREE_GAP, position.phase)
        assertEquals(bA.latitude, position.latitude!!, 1e-9)
    }

    @Test
    fun playbackAfterLastStaysAtLastBuilding() {
        val plan = simplePlan()
        val position = DayReplayEngine.playbackPosition(plan, 720f)
        assertEquals(DayReplayPhase.AFTER_LAST, position.phase)
        assertEquals(bB.latitude, position.latitude!!, 1e-9)
    }

    @Test
    fun playbackEmptyPlanHasNoPosition() {
        val plan = DayReplayEngine.buildPlan(
            label = "空",
            date = date,
            inputs = emptyList(),
            resolveBuilding = { null },
            matrix = matrixFor(emptyMap()),
            estimator = straightLineEstimator
        )
        val position = DayReplayEngine.playbackPosition(plan, 600f)
        assertEquals(DayReplayPhase.EMPTY, position.phase)
        assertNull(position.latitude)
    }

    @Test
    fun interpolatePolylineHandlesEdgeCases() {
        assertNull(DayReplayEngine.interpolatePolyline(emptyList(), 0.5f))
        assertEquals(1.0 to 2.0, DayReplayEngine.interpolatePolyline(listOf(1.0 to 2.0), 0.5f))
        val points = listOf(34.8310 to 113.5440, 34.8320 to 113.5440, 34.8320 to 113.5450)
        val start = DayReplayEngine.interpolatePolyline(points, 0f)!!
        assertEquals(34.8310, start.first, 1e-9)
        val end = DayReplayEngine.interpolatePolyline(points, 1f)!!
        assertEquals(34.8320, end.first, 1e-9)
        assertEquals(113.5450, end.second, 1e-9)
        val mid = DayReplayEngine.interpolatePolyline(points, 0.5f)!!
        // 两段近似等长（同纬度变化 vs 经度变化在该纬度缩放后接近），中点应接近拐角
        assertEquals(34.8320, mid.first, 3e-3)
    }

    @Test
    fun replayMatrixHonorsSolverSemantics() {
        val matrix = ReplayTravelTimeMatrix(
            buildingsById = mapOf("b_a" to bA, "b_b" to bB, "b_c" to bC),
            estimator = straightLineEstimator
        )
        assertEquals(
            TravelTimeEstimate.Reachable(0),
            matrix.estimate(solverLocationOf(bA), solverLocationOf(bA))
        )
        assertEquals(
            TravelTimeEstimate.Reachable(6),
            matrix.estimate(solverLocationOf(bA), solverLocationOf(bB))
        )
        assertEquals(
            TravelTimeEstimate.NotWithinBreak,
            matrix.estimate(solverLocationOf(bA), solverLocationOf(bC))
        )
        assertEquals(
            TravelTimeEstimate.Unknown,
            matrix.estimate(SolverLocation(buildingId = "missing"), solverLocationOf(bA))
        )
        assertEquals(
            TravelTimeEstimate.Unknown,
            matrix.estimate(SolverLocation(), solverLocationOf(bA))
        )
    }

    @Test
    fun blankCampusIsTreatedAsLianhuajie() {
        val legacyA = building("b_legacy", "", 34.83100, 113.54400)
        assertTrue(sameReplayCampus(legacyA, bA))
        assertTrue(!sameReplayCampus(legacyA, bC))
    }
}
