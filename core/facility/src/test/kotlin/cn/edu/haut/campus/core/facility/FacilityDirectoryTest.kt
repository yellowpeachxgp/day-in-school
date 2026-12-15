package cn.edu.haut.campus.core.facility

import cn.edu.haut.campus.core.campusgraph.DisDatapackCampusGraphDecoder
import cn.edu.haut.campus.core.campusgraph.FacilityNode
import cn.edu.haut.campus.core.campusgraph.LegacyCampusGraphMigration
import cn.edu.haut.campus.core.packages.datapack.DisDatapackItem
import cn.edu.haut.campus.core.packages.datapack.DisDatapackLoader
import java.io.File
import java.time.LocalDate
import cn.edu.haut.campus.core.model.SchoolId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FacilityDirectoryTest {
    private val school = LegacyCampusGraphMigration.HAUT_SCHOOL_ID
    private val rows = FacilityDirectory.hautBaseline(LegacyCampusGraphMigration.migrateHautLegacySnapshot())

    @Test
    fun bothCampusesAreVisibleAndBuildingIsNotItsDevice() {
        val directory = FacilityDirectory(school, rows)
        assertTrue(directory.entries.any { it.campusId == "songshanlu" })
        assertTrue(directory.entries.any { it.typeKey == "entrance" })
        val building = directory.canonical("haut/lianhuajie/building/b_t5")
        assertEquals("haut/lianhuajie/building/5", building)
        assertTrue(directory.entries.any { it.placeRef == building && it.canQuery("haut") })
        val seats = directory.entries.single { it.placeRef.endsWith("/5-study-seats") }
        assertEquals("facility", seats.placeType)
        assertFalse(seats.matches("haut", "lianhuajie", "building"))
        assertFalse(seats.matches("haut", "songshanlu", "facility"))
    }

    @Test
    fun secondSchoolCannotInheritAnotherSchoolsStatusOrHistory() {
        val other = SchoolId("second")
        val seed = rows.first()
        val place = seed.copy(
            placeRef = "second/lianhuajie/facility/device",
            previousPlaceRefs = setOf(seed.placeRef, "second/another/facility/device"),
            provenance = seed.provenance.copy(provenance = seed.provenance.provenance.copy(schoolId = other))
        )
        val directory = FacilityDirectory(other, rows + place)
        assertEquals(listOf(place), directory.entries)
        assertEquals(seed.placeRef, directory.canonical(seed.placeRef))
        assertEquals("second/another/facility/device", directory.canonical("second/another/facility/device"))
        assertFalse(place.copy(catalogWarning = "过期").canQuery(other.value))
        assertFalse(FacilityDirectory(other, listOf(place, place.copy(name = "重复编号")))
            .entries.single().canQuery(other.value))
    }

    @Test
    fun packagedFacilityVersionsPreserveDeviceRefOnRenameAndRejectExpiredEntries() {
        val path = "data/haut/packs/haut.facilities.json"
        val bytes = listOf(File(path), File("../../$path")).first { it.isFile }.readBytes()
        val pack = DisDatapackLoader.decode(bytes).pack
        val decoder = DisDatapackCampusGraphDecoder()
        val graph = LegacyCampusGraphMigration.migrateHautLegacySnapshot()
        val projector = FacilityCatalogProjector()
        val current = decoder.decode(pack).map { projector.projectFacility(graph, it as FacilityNode) }
        assertEquals(setOf("lianhuajie", "songshanlu"), current.map { it.campusId }.toSet())
        val device = DisDatapackItem.FacilityCatalog(
            id = "printer/front", title = "彩色打印", facilityType = "printer",
            placeRef = "second/north/building/library", capabilities = listOf("color-printing", "duplex")
        )
        val fixture = pack.copy(schoolId = "second", packId = "second.facilities", items = listOf(device))
        val renamed = fixture.copy(version = "2026.12.01", items = listOf(device.copy(title = "北楼打印处")))
        val first = projector.projectFacility(null, decoder.decode(fixture).single() as FacilityNode)
        val updated = projector.projectFacility(null, decoder.decode(renamed).single() as FacilityNode)
        assertEquals(first.placeRef, updated.placeRef)
        assertEquals("北楼打印处", updated.name)
        assertEquals("second/north/building/library", updated.buildingRef)
        assertTrue(updated.canQuery("second"))
        assertTrue("color-printing" in updated.capabilities)
        assertFalse(updated.canQuery("haut"))
        val expired = projector.projectFacility(null, decoder.decode(renamed).single() as FacilityNode,
            LocalDate.parse(pack.reviewBy).plusDays(1))
        assertFalse(expired.canQuery("second"))
    }

    @Test
    fun renameAndRetirementKeepFavoriteAndTimerIdentityWithoutResettingDeadline() {
        val old = rows.first()
        val renamed = old.copy(
            placeRef = "haut/lianhuajie/facility/new-id", name = "新座位区",
            previousPlaceRefs = setOf(old.placeRef), catalogVersion = "2"
        )
        val timer = FacilityTimer("timer", old.placeRef, old.name, FacilityTimerKind.CUSTOM, 10, 1000, 601000, FacilityTimerStatus.ACTIVE)
        val directory = FacilityDirectory(school, listOf(renamed))
        assertEquals(setOf(renamed.placeRef), directory.favorites(setOf(old.placeRef)))
        val migrated = directory.timer(timer)
        assertEquals(timer.copy(placeRef = renamed.placeRef, facilityName = renamed.name), migrated)
        val retired = FacilityDirectory(school, emptyList())
        assertEquals(migrated, retired.timer(migrated))
        assertEquals(setOf(renamed.placeRef), retired.favorites(setOf(renamed.placeRef)))
    }
}
