package cn.edu.haut.campus.feature.facilityradar

import cn.edu.haut.campus.feature.facilityradar.preview.FacilityRadarPreviewFixtures
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FacilityRadarPreviewFixturesTest {
    @Test
    fun previewFixturesCoverCompleteElevenStateMatrix() {
        assertEquals(11, FacilityRadarStatus.entries.size)
        assertEquals(FacilityRadarStatus.entries.size, FacilityRadarPreviewFixtures.states.size)
        FacilityRadarStatus.entries.forEach { status ->
            assertEquals(status, FacilityRadarPreviewFixtures.stateFor(status).status)
        }
    }

    @Test
    fun contentFixtureShowsContestedUnknownAndHonestNonRealtimeBoundary() {
        val content = FacilityRadarPreviewFixtures.stateFor(FacilityRadarStatus.CONTENT)
        assertTrue(content.entries.any { it.primaryContested })
        assertTrue(content.entries.flatMap { it.statuses }.any { it.unknown })
        assertTrue(content.entries.flatMap { it.statuses }.all { it.provenanceLabel.contains("非官方实时") })
        assertTrue(content.detail?.reports?.any { it.kindLabel == "追加纠错" } == true)
        assertFalse(content.entries.any { it.primaryStatusLabel.contains("官方实时") })
    }
}
