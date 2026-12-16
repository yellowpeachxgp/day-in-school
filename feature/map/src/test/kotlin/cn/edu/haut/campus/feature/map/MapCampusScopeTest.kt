package cn.edu.haut.campus.feature.map

import cn.edu.haut.campus.core.domain.ClassroomBuildingResolver
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.model.CustomCampusZone
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.SchoolProfile
import cn.edu.haut.campus.feature.map.state.MapCampusScope
import cn.edu.haut.campus.feature.map.state.MapPlaceTarget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MapCampusScopeTest {
    private val school = SchoolProfile(id = SchoolId("other-school"), displayName = "示例学校")
    private val pool = ClassroomBuildingResolver.HAUT_SONGSHANLU_BUILDINGS
    private val zone = CustomCampusZone("custom-a", "北校区", school.displayName, 31.0, 115.0)
    private val foreign = zone.copy(schoolName = "另一所学校")
    private val songshan = SchoolDirectory.HAUT_SONGSHANLU_CAMPUS_ID

    @Test
    fun foreignSchoolDoesNotUseBuiltInMapEvenWithOldPreferenceHintsAndPlaceRef() {
        val scope = MapCampusScope(school, listOf(foreign))
        val campus = scope.detect(MapPlaceTarget(songshan, pool.first().id), null, listOf("莲花街"), songshan.value)
        assertFalse(scope.available)
        assertFalse(scope.isLianhuajie(campus))
        assertTrue(campus.campusName.isEmpty())
        assertTrue(scope.polygon(campus).isEmpty())
        assertTrue(scope.buildings(campus, pool).isEmpty())
    }

    @Test
    fun customZoneNeverBorrowsBuildingsOrOverwritesOtherSchoolsWithTheSameZoneId() {
        val scope = MapCampusScope(school, listOf(foreign, zone))
        val campus = scope.detect(null, null, emptyList(), songshan.value)
        assertEquals(zone, campus.customZone)
        assertTrue(scope.buildings(campus, pool).isEmpty())
        assertEquals(listOf(foreign), scope.replaceZones(emptyList()))
        assertFalse(scope.belongsHere(zone.copy(campusId = "custom-lianhuajie")))
        val local = zone.copy(buildings = listOf(pool.first().copy(campusId = zone.campusId)))
        val updated = MapCampusScope(school, scope.replaceZones(listOf(local)))
        assertEquals(local.buildings, updated.buildings(updated.detect(null, null, emptyList(), "auto"), pool))
    }

    @Test
    fun builtInCampusesRetainTheirOwnPolygonsAndDirectories() {
        val scope = MapCampusScope(SchoolDirectory.hautProfile(), listOf(zone))
        val south = scope.detect(null, null, emptyList(), songshan.value)
        val north = scope.detect(null, null, emptyList(), "lianhuajie")
        assertTrue(scope.isLianhuajie(north))
        assertFalse(scope.isLianhuajie(south))
        assertEquals(pool, scope.buildings(south, pool))
        assertTrue(scope.buildings(north, pool).isEmpty())
        assertEquals(ClassroomBuildingResolver.HAUT_SONGSHANLU_POLYGON, scope.polygon(south))
    }
}
