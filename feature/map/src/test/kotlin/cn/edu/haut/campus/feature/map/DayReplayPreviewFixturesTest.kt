package cn.edu.haut.campus.feature.map

import cn.edu.haut.campus.feature.map.preview.DayReplayPreviewFixtures
import cn.edu.haut.campus.feature.map.replay.DayReplayLegStatus
import cn.edu.haut.campus.feature.map.replay.DayReplayPhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 回放夹具自检：状态矩阵完整、引擎派生统计与文案预期一致，防止夹具与实现漂移。 */
class DayReplayPreviewFixturesTest {

    @Test
    fun matrixCoversAllSixStates() {
        assertEquals(6, DayReplayPreviewFixtures.matrix.size)
        DayReplayPreviewFixtures.matrix.forEach { (key, state) ->
            if (key == "loading") {
                assertTrue(state.loading)
            } else {
                assertNotNull(key, state.primaryPlan)
            }
        }
    }

    @Test
    fun contentPlanHasTwoWalkLegsAndHonestStats() {
        val plan = DayReplayPreviewFixtures.contentPlan
        assertEquals(3, plan.stops.size)
        assertEquals(2, plan.legs.size)
        assertTrue(plan.legs.all { it.status == DayReplayLegStatus.WALK })
        assertEquals(2, plan.stats.buildingCrossings)
        assertEquals(520, plan.stats.walkMeters)
        assertEquals(8, plan.stats.walkMinutes)
        assertEquals(0, plan.unresolvedStopCount)
    }

    @Test
    fun comparisonFixtureShowsNegativeDeltas() {
        val comparison = DayReplayPreviewFixtures.comparison.comparison
        assertNotNull(comparison)
        val deltas = requireNotNull(comparison)
        assertEquals(-260, deltas.deltaMeters)
        assertEquals(-4, deltas.deltaMinutes)
        assertEquals(-1, deltas.deltaCrossings)
    }

    @Test
    fun unresolvedFixtureSeparatesCrossCampusAndUnresolvedLegs() {
        val plan = DayReplayPreviewFixtures.unresolvedPlan
        assertEquals(1, plan.stats.crossCampusLegs)
        assertEquals(1, plan.stats.unresolvedLegs)
        assertEquals(1, plan.stats.buildingCrossings)
        assertEquals(0, plan.stats.walkMinutes)
        assertEquals(1, plan.unresolvedStopCount)
    }

    @Test
    fun walkingFixtureIsMidLeg() {
        val state = DayReplayPreviewFixtures.walking
        assertEquals(DayReplayPhase.WALKING, state.playback.phase)
        assertNotNull(state.playback.latitude)
        val progress = state.playback.legProgress
        assertNotNull(progress)
        assertTrue(progress!! > 0f && progress < 1f)
    }

    @Test
    fun emptyDayFixtureHasNoStops() {
        val state = DayReplayPreviewFixtures.emptyDay
        assertEquals(0, state.primaryPlan!!.stops.size)
        assertEquals(DayReplayPhase.EMPTY, state.playback.phase)
    }
}
