package cn.edu.haut.campus.feature.map

import cn.edu.haut.campus.core.domain.ClassroomBuildingResolver
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.feature.map.state.MapPlaceTargetResolver
import cn.edu.haut.campus.feature.map.state.verifiedMapBuildingRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MapPlaceTargetTest {
    private val schoolId = SchoolDirectory.HAUT_SCHOOL_ID

    @Test
    fun songshanCampusReferenceCentersThatCampusWithoutSelectingADifferentBuilding() {
        val campus = requireNotNull(MapPlaceTargetResolver.resolve("haut/songshanlu/campus/songshanlu", schoolId))

        assertEquals(SchoolDirectory.HAUT_SONGSHANLU_CAMPUS_ID.value, campus.detectCampus().campusId)
        assertNull(campus.buildingIn(ClassroomBuildingResolver.HAUT_SONGSHANLU_BUILDINGS))
    }

    @Test
    fun buildingReferenceSelectsByIdentityWithinTheDestinationCampus() {
        val target = requireNotNull(MapPlaceTargetResolver.resolve("haut/songshanlu/building/b_ss_lib", schoolId))
        val buildings = ClassroomBuildingResolver.HAUT_SONGSHANLU_BUILDINGS
        val library = buildings.single { it.id == "b_ss_lib" }
        val duplicateLabel = library.copy(id = "other-building")

        assertEquals(SchoolDirectory.HAUT_SONGSHANLU_CAMPUS_ID.value, target.detectCampus().campusId)
        assertEquals(library, target.buildingIn(listOf(duplicateLabel, library)))
        assertNull(target.buildingIn(listOf(duplicateLabel)))
    }

    @Test
    fun radarRequiresOneBuildingInTheDeclaredCampusEvenWhenNamesOrIdsCollide() {
        val school = SchoolDirectory.hautProfile()
        val library = ClassroomBuildingResolver.HAUT_SONGSHANLU_BUILDINGS.single { it.id == "b_ss_lib" }
        val ref = "haut/songshanlu/building/b_ss_lib"
        val otherCampus = library.copy(campusId = "lianhuajie")
        val canonical = library.copy(campusId = SchoolDirectory.HAUT_SONGSHANLU_CAMPUS_ID.value, name = "新楼名")
        val target = requireNotNull(MapPlaceTargetResolver.resolve(ref, school.id))
        assertEquals(canonical, target.buildingIn(listOf(otherCampus, canonical)))
        assertEquals(ref, verifiedMapBuildingRef(school, "songshanlu", ref, listOf(otherCampus, canonical)))
        assertNull(verifiedMapBuildingRef(school, "songshanlu", ref, listOf(otherCampus)))
        assertNull(verifiedMapBuildingRef(school, "songshanlu", ref, listOf(library, canonical)))
        assertNull(verifiedMapBuildingRef(school, "songshanlu", ref, listOf(library.copy(id = "other"))))
        assertNull(verifiedMapBuildingRef(school, "songshanlu", ref, listOf(library.copy(campusId = "songshanlu-east"))))
        assertNull(verifiedMapBuildingRef(school, "lianhuajie", ref, listOf(library)))
        assertNull(verifiedMapBuildingRef(school, "songshanlu", "haut/songshanlu/campus/songshanlu", listOf(library)))
        val withoutTarget = school.copy(campuses = school.campuses.filterNot { it.id == target.campusId })
        assertNull(verifiedMapBuildingRef(withoutTarget, "songshanlu", ref, listOf(library)))
    }

    @Test
    fun rawClassroomQueryAndForeignReferencesDoNotBecomePlaceTargets() {
        assertNull(MapPlaceTargetResolver.resolve("3201", schoolId))
        assertNull(MapPlaceTargetResolver.resolve("haut/songshanlu/building/b_lib", schoolId))
        assertNull(MapPlaceTargetResolver.resolve("haut/songshanlu/building/b_ss_lib", SchoolId("another-school")))
    }
}
