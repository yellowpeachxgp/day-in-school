package cn.edu.haut.campus.feature.map

import android.content.Context
import cn.edu.haut.campus.core.campusgraph.IndoorRouteStepKind
import cn.edu.haut.campus.core.location.GisIndoorRoom
import cn.edu.haut.campus.core.location.GisIndoorRoomCategory
import cn.edu.haut.campus.core.packages.datapack.IndoorGraphNodeKind
import cn.edu.haut.campus.feature.map.ui.indoor.PilotIndoorNavigation
import cn.edu.haut.campus.feature.map.ui.indoor.PilotRouteOptions
import kotlinx.coroutines.runBlocking
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** W6-03 Android 打包链路特征测试：证明 canonical artifact 真被打进 assets 且可规划跨楼层路线。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PilotIndoorNavigationTest {

    private val context: Context = RuntimeEnvironment.getApplication()

    @Test
    fun packagedAssetIsByteIdenticalToRepositoryCanonicalArtifact() {
        val assetBytes = context.assets.open("datapacks/haut.indoor.b-t5.json").use { it.readBytes() }
        val repoFile = listOf(
            File("data/haut/packs/haut.indoor.b-t5.json"),
            File("../../data/haut/packs/haut.indoor.b-t5.json")
        ).firstOrNull { it.isFile }
            ?: error("repository canonical artifact not found")

        assertTrue(assetBytes.contentEquals(repoFile.readBytes()))
    }

    @Test
    fun bundledPilotArtifactLoadsThroughExactDatapackValidation() = runBlocking {
        val load = PilotIndoorNavigation.load(context)

        assertNull(load.error)
        assertNotNull(load.graph)
        val graph = requireNotNull(load.graph)
        assertEquals("haut.indoor.b-t5", graph.packId)
        assertEquals("haut/lianhuajie/building/b_t5", graph.buildingRef)
        assertEquals(5, graph.levels.size)
        assertEquals(2, graph.entrances().size)
    }

    @Test
    fun sameCoordinatesNeverOverrideFloorBuildingOrConflictingDoorplate() = runBlocking {
        val graph = requireNotNull(PilotIndoorNavigation.load(context).graph)
        val node = graph.roomNodes().single { it.title == "5501" }
        val room = GisIndoorRoom(
            "trial", "5501", "教室", GisIndoorRoomCategory.CLASSROOM, 4, "5F",
            "1067001020", node.latitude, node.longitude, emptyList()
        )
        assertEquals(node, PilotIndoorNavigation.resolveRoomNode(graph, room))
        assertNull(PilotIndoorNavigation.resolveRoomNode(graph, room.copy(levelIndex = 3, floorLabel = "4F")))
        assertNull(PilotIndoorNavigation.resolveRoomNode(graph, room.copy(parentPolygonId = "other")))
        assertNull(PilotIndoorNavigation.resolveRoomNode(graph, room.copy(name = "5599")))
        assertNull(PilotIndoorNavigation.resolveRoomNode(graph, room.copy(name = "")))
        assertNull(PilotIndoorNavigation.resolveRoomNode(graph, room.copy(centerLat = node.latitude + 0.01)))
        val duplicate = graph.copy(nodes = graph.nodes + node.copy(id = "node/room/duplicate"))
        assertNull(PilotIndoorNavigation.resolveRoomNode(duplicate, room))
    }

    @Test
    fun closedEntranceAndUnavailableElevatorsAreExcludedAndMissingStartNeedsSelection() = runBlocking {
        val graph = requireNotNull(PilotIndoorNavigation.load(context).graph)
        val target = graph.roomNodes().single { it.title == "5501" }
        val south = graph.entrances().single { it.id == "node/entrance/south" }
        val west = graph.entrances().single { it.id != south.id }
        val options = PilotRouteOptions(closedEntrances = setOf(south.id), skipElevators = true)
        assertNull(PilotIndoorNavigation.planRoute(graph, target, null, null, null))
        assertNull(PilotIndoorNavigation.planRoute(graph, target, "invalid", null, null))
        assertNull(PilotIndoorNavigation.planRoute(graph, target, south.id, null, null, options = options))
        val route = requireNotNull(
            PilotIndoorNavigation.planRoute(graph, target, null, south.latitude, south.longitude, options = options)
        )
        assertEquals(west.title, route.entranceTitle)
        assertTrue(route.steps.none { it.kind == IndoorRouteStepKind.ELEVATOR })
        assertTrue(route.steps.any { it.kind == IndoorRouteStepKind.STAIRS })
        assertNull(PilotIndoorNavigation.planRoute(
            graph, target, west.id, null, null, options = options.copy(skipStairs = true)
        ))
    }

    @Test
    fun gisRoomResolvesByNameAndCoordinateThenPlansManualCrossFloorRoute() = runBlocking {
        val load = PilotIndoorNavigation.load(context)
        val graph = requireNotNull(load.graph)
        val gisRoom = GisIndoorRoom(
            id = "preview-5501",
            name = "5501",
            rawCategory = "classroom",
            category = GisIndoorRoomCategory.CLASSROOM,
            levelIndex = 4,
            floorLabel = "5F",
            parentPolygonId = "1067001020",
            centerLat = 34.83137202,
            centerLon = 113.546096695,
            outerRing = emptyList()
        )

        val target = PilotIndoorNavigation.resolveRoomNode(graph, gisRoom)
        assertNotNull(target)
        assertEquals(IndoorGraphNodeKind.ROOM, requireNotNull(target).kind)

        val route = PilotIndoorNavigation.planRoute(
            graph = graph,
            target = requireNotNull(target),
            manualStartNodeId = "node/entrance/south",
            outdoorLatitude = null,
            outdoorLongitude = null
        )
        assertNotNull(route)
        requireNotNull(route).let {
            assertTrue(it.floorSwitches >= 3)
            assertTrue(it.steps.any { step -> step.kind == IndoorRouteStepKind.ARRIVAL })
            assertTrue(it.steps.any { step -> step.kind == IndoorRouteStepKind.STAIRS || step.kind == IndoorRouteStepKind.ELEVATOR })
        }
    }
}
