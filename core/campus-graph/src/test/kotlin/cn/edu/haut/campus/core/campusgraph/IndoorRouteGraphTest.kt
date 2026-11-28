package cn.edu.haut.campus.core.campusgraph

import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.packages.datapack.DataPackSource
import cn.edu.haut.campus.core.packages.datapack.DisDatapack
import cn.edu.haut.campus.core.packages.datapack.DisDatapackItem
import cn.edu.haut.campus.core.packages.datapack.DisDatapackKind
import cn.edu.haut.campus.core.packages.datapack.IndoorGraphItemType
import cn.edu.haut.campus.core.packages.datapack.IndoorGraphNodeKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IndoorRouteGraphTest {

    @Test
    fun decoderBuildsLevelsNodesEdgesAndKeepsUnverifiedProvenance() {
        val graph = IndoorGraphDatapackDecoder.decode(samplePack())

        assertEquals("haut.indoor.b-t4", graph.packId)
        assertEquals("haut/lianhuajie/building/b_t4", graph.buildingRef)
        assertEquals(2, graph.levels.size)
        assertEquals(1, graph.levels.first { it.id == "level/1" }.floorIndex)
        assertEquals(2, graph.levels.first { it.id == "level/2" }.floorIndex)
        assertEquals(9, graph.nodes.size)
        assertEquals(8, graph.edges.size)
        assertEquals(VerificationLevel.UNVERIFIED, graph.verificationLevel)
        assertEquals(2, graph.entrances().size)
        assertTrue(graph.edges.any { graph.isVerticalEdge(it) })
    }

    @Test
    fun decoderFailsClosedForUnknownLevelMissingEndpointAndBadFloorRef() {
        val baseItems = sampleItems()
        val missingLevel = baseItems.map { item ->
            if (item.id == "node/room4101") item.copy(levelRef = "haut/lianhuajie/floor/b_t4-f9") else item
        }
        assertThrowsIllegalArgument { IndoorGraphDatapackDecoder.decode(samplePack(missingLevel)) }

        val unknownEndpoint = baseItems.map { item ->
            if (item.id == "edge/c2a-room4201") item.copy(toNodeId = "node/missing") else item
        }
        assertThrowsIllegalArgument { IndoorGraphDatapackDecoder.decode(samplePack(unknownEndpoint)) }

        val badFloorRef = baseItems.map { item ->
            if (item.id == "level/1") item.copy(levelRef = "haut/lianhuajie/floor/wrong-prefix-f1") else item
        }
        assertThrowsIllegalArgument { IndoorGraphDatapackDecoder.decode(samplePack(badFloorRef)) }

        val badRoomRef = baseItems.map { item ->
            if (item.id == "node/room4101") item.copy(placeRef = "haut/lianhuajie/building/b_t4") else item
        }
        assertThrowsIllegalArgument { IndoorGraphDatapackDecoder.decode(samplePack(badRoomRef)) }
    }

    @Test
    fun plannerFindsCrossFloorShortestRouteWithStairsStep() {
        val graph = IndoorGraphDatapackDecoder.decode(samplePack())

        val route = requireNotNull(IndoorRoutePlanner.plan(
            graph = graph,
            startNodeId = "node/entrance-west",
            endNodeId = "node/room4201"
        ))

        assertEquals(22.0, route.totalDistanceMeters, 0.001)
        assertEquals(1, route.floorSwitches)
        assertEquals(listOf(
            "node/entrance-west",
            "node/c1a",
            "node/stairs-1",
            "node/stairs-2",
            "node/c2a",
            "node/room4201"
        ), route.nodeIds)
        assertTrue(route.steps.any { it.kind == IndoorRouteStepKind.STAIRS && it.title.contains("1F → 2F") })
        assertEquals(IndoorRouteStepKind.ARRIVAL, route.steps.last().kind)
    }

    @Test
    fun accessibleModeRejectsUnknownOrInaccessibleVerticalEdge() {
        val graph = IndoorGraphDatapackDecoder.decode(samplePack())
        val inaccessibleVertical = graph.copy(
            edges = graph.edges.map { edge ->
                if (edge.id == "edge/stairs-1-2") edge.copy(accessible = false) else edge
            }
        )

        val route = IndoorRoutePlanner.plan(
            graph = inaccessibleVertical,
            startNodeId = "node/entrance-west",
            endNodeId = "node/room4201",
            requireAccessible = true
        )

        assertNull(route)
    }

    @Test
    fun outdoorLinkerSelectsNearestEntranceAndPreferredEntranceExplicitly() {
        val graph = IndoorGraphDatapackDecoder.decode(samplePack())

        val nearest = IndoorRoutePlanner.planOutdoorToNode(
            graph = graph,
            outdoorLatitude = 34.83010,
            outdoorLongitude = 113.54588,
            endNodeId = "node/room4101"
        )
        assertNotNull(nearest)
        assertEquals("node/entrance-west", requireNotNull(nearest).entrance.id)
        assertEquals(IndoorRouteStepKind.OUTDOOR_APPROACH, nearest.steps.first().kind)
        assertTrue(nearest.steps.first().detail.contains("入口选择"))

        val preferred = IndoorRoutePlanner.planOutdoorToNode(
            graph = graph,
            outdoorLatitude = 34.83010,
            outdoorLongitude = 113.54588,
            endNodeId = "node/room4101",
            preferredEntranceId = "node/entrance-east"
        )
        assertNotNull(preferred)
        assertEquals("node/entrance-east", requireNotNull(preferred).entrance.id)
    }

    @Test
    fun queryHelpersFindExactRoomAndVerticalNodesWithoutGuessing() {
        val graph = IndoorGraphDatapackDecoder.decode(samplePack())

        val exact = graph.findNodes("4201", kinds = setOf(IndoorGraphNodeKind.ROOM))
        assertEquals(listOf("node/room4201"), exact.map { it.id })
        assertEquals(2, graph.findNodes("楼梯").size)
        assertEquals(2, graph.roomNodes().size)
        assertEquals(2, graph.verticalNodes().size)
        assertTrue(graph.findNodes("不存在的房间").isEmpty())
    }

    @Test
    fun campusProjectionKeepsEntitiesAndCompleteRouteGraphTogether() {
        val pack = samplePack()
        val projection = DisDatapackCampusGraphDecoder().decodeIndoorProjection(pack)

        assertEquals(9 + 2 + 2 + 2, projection.entities.size)
        assertEquals(2, projection.entities.filterIsInstance<FloorNode>().size)
        assertEquals(2, projection.entities.filterIsInstance<RoomNode>().size)
        assertEquals(2, projection.entities.filterIsInstance<EntranceNode>().size)
        assertEquals(9, projection.entities.filterIsInstance<IndoorNode>().size)
        assertEquals(8, projection.routeGraph.edges.size)
        assertTrue(projection.entities.all {
            it.provenance.provenance.trust == VerificationLevel.UNVERIFIED &&
                it.provenance.sourceLevel == CampusGraphSourceLevel.DATA_PACKAGE
        })
        val room = projection.entities.filterIsInstance<RoomNode>().first { it.name == "4101" }
        assertEquals("4101", room.roomNumber)
        assertEquals(CampusGraphEntityType.FLOOR, CampusGraphIds.typeOf(room.floorRef!!))
        val indoorRoom = projection.entities.filterIsInstance<IndoorNode>().first { it.name == "4101" }
        assertEquals(CampusGraphIndoorNodeKind.ROOM_CENTER, indoorRoom.nodeKind)
        assertEquals(room.ref, indoorRoom.roomRef)

        assertThrowsIllegalArgument { DisDatapackCampusGraphDecoder().decode(pack) }
    }

    private fun samplePack(
        items: List<DisDatapackItem.IndoorGraph> = sampleItems()
    ): DisDatapack = DisDatapack(
        packId = "haut.indoor.b-t4",
        schoolId = "haut",
        kind = DisDatapackKind.INDOOR_GRAPH,
        version = "2026.11.28",
        sources = listOf(DataPackSource("https://gis.haut.edu.cn/cmipsh5/#/", "河南工业大学官方校园 GIS", "2026-11-28")),
        verifiedAt = "2026-11-28",
        reviewBy = "2027-05-28",
        maintainers = listOf("github:yellowpeachxgp"),
        verificationLevel = VerificationLevel.UNVERIFIED,
        items = items
    )

    private fun level(floor: Int): DisDatapackItem.IndoorGraph = DisDatapackItem.IndoorGraph(
        id = "level/" + floor,
        title = floor.toString() + "F",
        itemType = IndoorGraphItemType.LEVEL,
        placeRef = "haut/lianhuajie/building/b_t4",
        levelRef = "haut/lianhuajie/floor/b_t4-f" + floor
    )

    private fun node(
        id: String,
        title: String,
        kind: IndoorGraphNodeKind,
        floor: Int,
        lat: Double,
        lon: Double,
        accessible: Boolean? = true,
        placeRef: String? = null
    ): DisDatapackItem.IndoorGraph = DisDatapackItem.IndoorGraph(
        id = id,
        title = title,
        itemType = IndoorGraphItemType.NODE,
        placeRef = placeRef,
        levelRef = "haut/lianhuajie/floor/b_t4-f" + floor,
        nodeKind = kind,
        latitude = lat,
        longitude = lon,
        accessible = accessible
    )

    private fun edge(
        id: String,
        from: String,
        to: String,
        distance: Double,
        accessible: Boolean? = true
    ): DisDatapackItem.IndoorGraph = DisDatapackItem.IndoorGraph(
        id = id,
        title = id.substringAfterLast('/'),
        itemType = IndoorGraphItemType.EDGE,
        fromNodeId = from,
        toNodeId = to,
        distanceMeters = distance,
        accessible = accessible
    )

    private fun sampleItems(): List<DisDatapackItem.IndoorGraph> = listOf(
        level(1),
        level(2),
        node("node/entrance-west", "4号楼西门大厅", IndoorGraphNodeKind.ENTRANCE, 1, 34.83010, 113.54590, placeRef = "haut/lianhuajie/entrance/b-t4-west"),
        node("node/entrance-east", "4号楼南侧通道", IndoorGraphNodeKind.ENTRANCE, 1, 34.82972, 113.54696, placeRef = "haut/lianhuajie/entrance/b-t4-south"),
        node("node/c1a", "1F 西走廊节点", IndoorGraphNodeKind.CORRIDOR, 1, 34.83010, 113.54600),
        node("node/c1b", "1F 东走廊节点", IndoorGraphNodeKind.CORRIDOR, 1, 34.83010, 113.54660),
        node("node/stairs-1", "1F 楼梯", IndoorGraphNodeKind.STAIRS, 1, 34.83011, 113.54602),
        node("node/room4101", "4101", IndoorGraphNodeKind.ROOM, 1, 34.83023, 113.54585),
        node("node/stairs-2", "2F 楼梯", IndoorGraphNodeKind.STAIRS, 2, 34.83011, 113.54602),
        node("node/c2a", "2F 西走廊节点", IndoorGraphNodeKind.CORRIDOR, 2, 34.83010, 113.54600),
        node("node/room4201", "4201", IndoorGraphNodeKind.ROOM, 2, 34.83023, 113.54585),
        edge("edge/entrance-west-c1a", "node/entrance-west", "node/c1a", 5.0),
        edge("edge/entrance-east-c1b", "node/entrance-east", "node/c1b", 8.0),
        edge("edge/c1a-stairs1", "node/c1a", "node/stairs-1", 2.0),
        edge("edge/c1a-c1b", "node/c1a", "node/c1b", 30.0),
        edge("edge/c1b-room4101", "node/c1b", "node/room4101", 6.0),
        edge("edge/stairs-1-2", "node/stairs-1", "node/stairs-2", 8.0),
        edge("edge/stairs2-c2a", "node/stairs-2", "node/c2a", 2.0),
        edge("edge/c2a-room4201", "node/c2a", "node/room4201", 5.0)
    )

    private inline fun assertThrowsIllegalArgument(block: () -> Unit) {
        try {
            block()
        } catch (_: IllegalArgumentException) {
            return
        }
        throw AssertionError("expected IllegalArgumentException")
    }
}
