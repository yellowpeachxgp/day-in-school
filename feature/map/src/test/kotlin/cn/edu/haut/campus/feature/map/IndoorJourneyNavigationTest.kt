package cn.edu.haut.campus.feature.map

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.location.InAppNavigationPlan
import cn.edu.haut.campus.feature.map.preview.IndoorNavigationPreviewFixtures
import cn.edu.haut.campus.feature.map.preview.MapPreviewFixtures
import cn.edu.haut.campus.feature.map.state.IndoorJourney
import cn.edu.haut.campus.feature.map.state.MapFloorRequest
import cn.edu.haut.campus.feature.map.state.MapRouteRequest
import cn.edu.haut.campus.feature.map.state.MapUiAction
import cn.edu.haut.campus.feature.map.state.rememberMapNavigation
import cn.edu.haut.campus.feature.map.tiles.CampusTileCache
import cn.edu.haut.campus.feature.map.ui.CampusMapScreenContent
import cn.edu.haut.campus.feature.map.ui.indoor.PilotIndoorNavigation
import cn.edu.haut.campus.feature.map.ui.indoor.PilotRouteOptions
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class IndoorJourneyNavigationTest {
    @get:Rule val compose = createComposeRule()

    private val graph = requireNotNull(runBlocking { PilotIndoorNavigation.load(RuntimeEnvironment.getApplication()).graph })
    private val south = graph.entrances().single { it.id == "node/entrance/south" }
    private val west = graph.entrances().single { it.id != south.id }
    private val node = graph.roomNodes().single { it.title == "5501" }
    private val data = IndoorNavigationPreviewFixtures
    private val footprint = data.footprint.copy(featureId = "12868", polygonId = "1067001020")
    private val room = data.room5201.copy(
        name = node.title, levelIndex = 4, floorLabel = "5F", parentPolygonId = footprint.polygonId,
        centerLat = node.latitude, centerLon = node.longitude
    )
    private val floor = MapFloorRequest(footprint.featureId, room.levelIndex)
    private val origin = MapPreviewFixtures.gateBuilding
    private val request = MapRouteRequest(
        "haut-lianhuajie", data.pilotBuilding, listOf(origin, data.pilotBuilding), null, origin,
        floor, room, room.name, true
    )
    private val tilesEnabled = CampusTileCache.tileLoadingEnabled

    @After fun restoreTiles() {
        CampusTileCache.tileLoadingEnabled = tilesEnabled
    }

    @Test
    fun mapDialogRoundTripRetainsRestrictionsAndFallsBackOnlyToTheOpenEntrance() {
        CampusTileCache.tileLoadingEnabled = false
        val plan = data.floorPlan2F.copy(
            buildingFeatureId = floor.featureId, levelIndex = floor.levelIndex, floorLabel = room.floorLabel,
            rooms = listOf(room)
        )
        var visible by mutableStateOf(false)
        var trip by mutableStateOf<IndoorJourney?>(null)
        var current: InAppNavigationPlan? = null
        val state = MapPreviewFixtures.route.copy(
            targetBuilding = data.pilotBuilding, selectedBuilding = data.pilotBuilding,
            manualOriginBuilding = origin, activeBuildingFootprint = footprint, activeIndoorFloorPlan = plan,
            selectedIndoorFloorIndex = floor.levelIndex, selectedIndoorRoom = room,
            allBuildings = request.buildings, campusBuildings = request.buildings, filteredBuildings = listOf(data.pilotBuilding)
        )
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                val route = request.copy(journey = trip, useOfficial = trip != null)
                val (navigation, official) = rememberMapNavigation(route) { error("受限路线不能交给无避让条件的服务") }
                current = navigation
                CampusMapScreenContent(
                    state.copy(
                        navigationPlan = navigation, isOfficialRouteActive = official,
                        indoorJourney = route.indoor, showIndoorSecondaryMap = visible
                    ),
                    onAction = { action ->
                        when (action) {
                            is MapUiAction.SetIndoorSecondaryMapVisible -> visible = action.visible
                            is MapUiAction.ConfirmIndoorRoomForOutdoorRoute -> {
                                check(visible && action.matchesTarget(data.pilotBuilding, floor))
                                trip = requireNotNull(action.journey)
                                visible = false
                            }
                            else -> Unit
                        }
                    }
                )
            }
        }
        fun open() {
            compose.onNodeWithTag("map_route_indoor_shortcut").performClick()
            compose.waitUntil {
                compose.onAllNodesWithTag("pilot_route_options").fetchSemanticsNodes().isNotEmpty()
            }
            click("pilot_route_options")
        }

        open()
        click("pilot_skip_${south.id}")
        click("pilot_skip_stairs")
        click("indoor_confirm_room_btn")
        compose.onNodeWithTag("map_confirmed_indoor_guidance").assertIsDisplayed()
        val first = requireNotNull(current)
        assertEquals(west.id, trip?.entrance?.id)
        assertEquals(west.latitude, first.destinationBuilding.latitude, 0.0)
        assertEquals(west.longitude, first.routePoints.last().longitude, 0.0)
        assertEquals(room.name, first.rawClassroom)
        assertTrue(first.steps.any { it.title.startsWith("乘电梯") })
        assertTrue(first.steps.none { it.title.startsWith("走楼梯") || "UNVERIFIED" in it.detail })
        assertEquals("到达 ${room.name}", first.steps.last().title)

        // 返回后只多关闭电梯。若南门或楼梯选择丢失，这里不会正确降级。
        open()
        click("pilot_skip_elevators")
        compose.onNodeWithTag("pilot_entrance_only").performScrollTo().assertIsDisplayed()
        click("indoor_confirm_room_btn")
        compose.onNodeWithTag("map_confirmed_indoor_guidance").assertTextContains("仅引导至", substring = true)
        val fallback = requireNotNull(current)
        assertEquals(PilotRouteOptions(setOf(south.id), skipElevators = true, skipStairs = true), trip?.options)
        assertEquals(west.id, trip?.entrance?.id)
        assertNull(fallback.rawClassroom)
        assertNull(state.copy(indoorJourney = trip).routeRoom)
        assertTrue(fallback.steps.none { room.name in it.title || room.name in it.detail })

        open()
        click("pilot_skip_${west.id}")
        compose.onNodeWithTag("pilot_no_entrance").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("indoor_confirm_room_btn").performScrollTo().assertIsNotEnabled()
    }

    private fun click(tag: String) = compose.onNodeWithTag(tag).performScrollTo().performClick()

    @Test
    fun manualEntranceSurvivesOriginChangesAndUnconfirmedOrStaleRoomsCannotBypassIt() = runBlocking {
        val options = PilotRouteOptions(closedEntrances = setOf(south.id), skipElevators = true)
        fun prepare(start: String?) = IndoorJourney.prepare(graph, floor, room, options, start, null, null)
        assertNull(prepare(null))
        assertNull(prepare(south.id))
        assertNull(prepare(node.id))
        val trip = requireNotNull(prepare(west.id))
        val action = MapUiAction.ConfirmIndoorRoomForOutdoorRoute(room, trip)
        assertFalse(action.matchesTarget(data.pilotBuilding, floor.copy(featureId = "other")))
        assertFalse(action.matchesTarget(MapPreviewFixtures.teachingBuilding, floor))
        assertFalse(action.copy(journey = null).matchesTarget(data.pilotBuilding, floor))
        assertNull(request.localPlan().rawClassroom)
        val confirmed = request.copy(journey = trip, manualOrigin = MapPreviewFixtures.libraryBuilding)
        val (plan, official) = confirmed.officialPlan()
        assertFalse(official)
        assertEquals(west.longitude, plan.destinationBuilding.longitude, 0.0)
        assertTrue(plan.steps.any { it.title.startsWith("走楼梯") })
        assertTrue(plan.steps.none { it.title.startsWith("乘电梯") })
        val stale = confirmed.copy(room = room.copy(id = "other")).localPlan()
        assertNull(stale.rawClassroom)
        assertEquals(plan.destinationBuilding.latitude, stale.destinationBuilding.latitude, 0.0)
        assertNull(confirmed.copy(destination = MapPreviewFixtures.libraryBuilding).indoor)
    }
}
