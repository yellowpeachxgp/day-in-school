package cn.edu.haut.campus.core.campusgraph

import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.packages.datapack.DisDatapackLoader
import cn.edu.haut.campus.core.packages.datapack.IndoorGraphNodeKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** W6-03 真实试点楼公开来源数据包的端到端特征测试。 */
class PilotIndoorDatapackTest {

    @Test
    fun pilotArtifactIsExactCanonicalSchemaValidAndUnverified() {
        val decoded = DisDatapackLoader.decode(pilotArtifactBytes())

        assertEquals("haut.indoor.b-t5", decoded.pack.packId)
        assertEquals(VerificationLevel.UNVERIFIED, decoded.pack.verificationLevel)
        assertEquals(1083, decoded.pack.items.size)
        assertTrue(decoded.pack.sources.isNotEmpty())
        assertTrue(decoded.pack.sources.all { it.url.startsWith("https://gis.haut.edu.cn/") })
    }

    @Test
    fun pilotGraphHasFiveFloorsRoomsVerticalCirculationAndConnectedCrossFloorRoute() {
        val decoded = DisDatapackLoader.decode(pilotArtifactBytes())
        val projection = DisDatapackCampusGraphDecoder().decodeIndoorProjection(decoded.pack)
        val graph = projection.routeGraph

        assertEquals("haut/lianhuajie/building/b_t5", graph.buildingRef)
        assertEquals(5, graph.levels.size)
        assertEquals((1..5).toList(), graph.levels.map { it.floorIndex }.sorted())
        assertEquals(2, graph.entrances().size)
        assertTrue(graph.roomNodes().size >= 100)
        assertTrue(graph.verticalNodes().count { it.kind == IndoorGraphNodeKind.STAIRS } >= 20)
        assertTrue(graph.verticalNodes().count { it.kind == IndoorGraphNodeKind.ELEVATOR } >= 8)
        assertTrue(graph.edges.count { graph.isVerticalEdge(it) } >= 20)
        assertTrue(projection.entities.isNotEmpty())
        assertTrue(projection.entities.filterIsInstance<RoomNode>().any { it.roomKind == CampusGraphRoomKind.LABORATORY })
        assertTrue(projection.entities.filterIsInstance<EntranceNode>().any {
            it.ref.id == "haut/lianhuajie/entrance/b_t5-entrance-南门大厅"
        })

        val target = graph.findNodes("5501", kinds = setOf(IndoorGraphNodeKind.ROOM), limit = 1).singleOrNull()
        assertNotNull(target)
        val route = IndoorRoutePlanner.planOutdoorToNode(
            graph = graph,
            outdoorLatitude = 34.83052,
            outdoorLongitude = 113.54642,
            endNodeId = requireNotNull(target).id,
            preferredEntranceId = "node/entrance/south"
        )
        assertNotNull(route)
        requireNotNull(route).let {
            assertEquals("node/entrance/south", it.entrance.id)
            assertTrue(it.indoorRoute.floorSwitches >= 3)
            assertTrue(it.steps.first().detail.contains("UNVERIFIED") || it.steps.first().detail.contains("未现场核验"))
            assertTrue(it.indoorRoute.steps.any { step -> step.kind == IndoorRouteStepKind.ARRIVAL })
        }
    }

    private fun pilotArtifactBytes(): ByteArray {
        val candidates = listOf(
            File("data/haut/packs/haut.indoor.b-t5.json"),
            File("../../data/haut/packs/haut.indoor.b-t5.json")
        )
        val artifact = candidates.firstOrNull { it.isFile }
            ?: error("pilot indoor datapack artifact not found from " + File(".").absolutePath)
        return artifact.readBytes()
    }
}
