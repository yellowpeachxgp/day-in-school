package cn.edu.haut.campus.core.domain

import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CampusLifeDirectoryTest {
    @Test
    fun roomFloorHintsNeverCrossCampusOrInventAvailability() {
        val catalog = CampusStudyRoomCatalog
        assertEquals(1, catalog.estimatedFloor("lianhuajie", "31101"))
        assertEquals(2, catalog.estimatedFloor("songshanlu", "嵩山1教201"))
        assertNull(catalog.estimatedFloor("songshanlu", "31101"))
        assertNull(catalog.estimatedFloor("other", "31101"))
        assertTrue(catalog.isRoomFree("3101", listOf("教学楼 13101", "嵩山路校区 3101")))
        assertFalse(catalog.isRoomFree("3101", listOf("3号教学楼3101（单周）")))
        for (campus in listOf("lianhuajie", "songshanlu")) {
            val origin = catalog.catalogProvenanceForCampus(campus)
            assertEquals(campus, origin.campusKey)
            assertEquals(StudyRoomAvailabilityMeaning.PERSONAL_REFERENCE_NOT_REALTIME, origin.availabilityMeaning)
            assertNull(origin.verifiedAt)
        }
    }

    @Test
    fun noClassRecommendationKeepsSelectedCampusAndExcludesClosedVenues() {
        val dining = CampusDiningRecommender
        val oldReviews = dining.CLOSED_CANTEEN_BUILDING_IDS.map {
            CanteenDishReview(id = "history-$it", canteenBuildingId = it, dishName = "存档菜品", stars = 5)
        }
        for (campus in listOf("songshanlu", "lianhuajie")) {
            val result = dining.buildRecommendation(
                date = LocalDate.of(2026, 10, 1), now = Instant.parse("2026-10-01T04:00:00Z"),
                occurrences = emptyList(), buildings = emptyList(), preferredCampusId = campus, userReviews = oldReviews
            )
            assertEquals(campus, result.primaryCandidate.profile.campusId)
            assertTrue(result.allCandidates.all { it.profile.campusId == campus && it.profile.isOperating })
        }
        for (id in dining.CLOSED_CANTEEN_BUILDING_IDS) {
            assertTrue(dining.aggregateDishRatings(oldReviews, id).isEmpty())
        }
        assertFalse(dining.aggregateDishRatings(oldReviews).any { it.dishName == "存档菜品" })
    }

    @Test
    fun pharmacyRowsKeepTheirBatchAndHistoricalPriceContext() {
        val catalog = CampusHospitalPharmacyCatalog
        val today = LocalDate.of(2026, 12, 1)
        assertEquals(202, catalog.ITEMS.size)
        assertEquals(202, catalog.ITEMS.map { it.id }.distinct().size)
        for (item in catalog.ITEMS) {
            assertTrue(item.specification.isNotBlank() && item.unit.isNotBlank())
            assertTrue(item.sourcePage > 0 && item.contributorHandle.isNotBlank())
            assertTrue(catalog.sourceLabel(item, today).contains("历史公示价"))
            assertTrue(catalog.search(item.name + " " + item.specification).contains(item))
        }
        assertTrue(catalog.search("未收录的合成条目").isEmpty())
        assertTrue(catalog.sourceLabel(catalog.ITEMS.first().copy(capturedDateIso = ""), today).contains("待核实"))
    }
}
