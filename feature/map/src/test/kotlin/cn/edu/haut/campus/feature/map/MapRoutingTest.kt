package cn.edu.haut.campus.feature.map

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import cn.edu.haut.campus.core.location.InAppNavigationPlan
import cn.edu.haut.campus.feature.map.preview.MapPreviewFixtures
import cn.edu.haut.campus.feature.map.state.MapFloorRequest
import cn.edu.haut.campus.feature.map.state.MapRouteRequest
import cn.edu.haut.campus.feature.map.state.rememberMapNavigation
import cn.edu.haut.campus.feature.map.state.roomForQuery
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MapRoutingTest {
    @get:Rule val compose = createComposeRule()
    private val data = MapPreviewFixtures
    private val floor = MapFloorRequest(data.footprint.featureId, 1)
    private val first = MapRouteRequest(
        "haut-lianhuajie", data.teachingBuilding, data.campusBuildings, null, data.gateBuilding,
        floor, data.room201, "3201", true
    )

    @Test
    fun floorPlanRequiresFeatureAndLevelAndNeverSelectsAnAmbiguousRoom() {
        val plan = data.floorPlan
        assertNull(floor.validate(plan.copy(buildingFeatureId = "other")))
        assertNull(floor.validate(plan.copy(levelIndex = 2)))
        val mixed = plan.copy(rooms = plan.rooms + data.room201.copy(levelIndex = 2))
        assertEquals(plan, floor.validate(mixed))
        assertEquals(data.room201, plan.roomForQuery("3号楼3201"))
        assertNull(plan.roomForQuery("320"))
        assertNull(plan.copy(rooms = plan.rooms + data.room201.copy(id = "duplicate")).roomForQuery("3201"))
        assertNull(first.copy(floor = floor.copy(levelIndex = 2)).localPlan().rawClassroom)
    }

    @Test
    fun lateResponseCannotReplaceNewRouteEvenWhenDestinationChangesBack() {
        val gates = List(3) { CompletableDeferred<Unit>() }
        var next = 0
        var request by mutableStateOf<MapRouteRequest?>(first)
        var shown: Pair<InAppNavigationPlan?, Boolean> = null to false
        compose.setContent {
            shown = rememberMapNavigation(request) { current ->
                val id = next++
                // 模拟弱网下无法及时取消的请求。
                withContext(NonCancellable) { gates[id].await() }
                current.localPlan().copy(estimatedWalkMinutes = 100 + id) to true
            }
        }
        compose.waitForIdle()
        request = first.copy(destination = data.libraryBuilding, query = "", room = null, floor = null)
        compose.waitForIdle()
        gates[1].complete(Unit)
        compose.waitForIdle()
        assertEquals(data.libraryBuilding, shown.first?.destinationBuilding)
        assertTrue(shown.second)

        request = first
        compose.waitForIdle()
        assertFalse(shown.second)
        assertEquals(data.teachingBuilding, shown.first?.destinationBuilding)
        gates[2].complete(Unit)
        compose.waitForIdle()
        gates[0].complete(Unit)
        compose.waitForIdle()
        assertEquals(102, shown.first?.estimatedWalkMinutes)
        assertTrue(shown.second)

        request = first.copy(useOfficial = false, manualOrigin = data.libraryBuilding)
        compose.waitForIdle()
        assertFalse(shown.second)
        assertEquals(data.libraryBuilding.name, shown.first?.originLabel)
        request = null
        compose.waitForIdle()
        assertNull(shown.first)
        assertEquals(3, next)
    }
}
