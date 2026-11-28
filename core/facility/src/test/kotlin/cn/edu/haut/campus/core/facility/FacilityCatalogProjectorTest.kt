package cn.edu.haut.campus.core.facility

import cn.edu.haut.campus.core.campusgraph.CampusGraphSourceLevel
import cn.edu.haut.campus.core.campusgraph.LegacyCampusGraphMigration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FacilityCatalogProjectorTest {
    @Test
    fun projectsEveryLegacyFacilityWithoutInventingRealtimeOrUnverifiedCapabilities() {
        val entries = FacilityCatalogProjector().project(LegacyCampusGraphMigration.migrateHautLegacySnapshot())
        assertEquals(7, entries.size)
        assertTrue(entries.all { it.placeRef.split('/').size == 4 })
        assertTrue(entries.all { it.name.isNotBlank() && it.locationLabel.isNotBlank() })
        assertTrue(entries.all { it.provenance.sourceLevel == CampusGraphSourceLevel.DATA_PACKAGE })
        assertTrue(entries.none { it.capabilities.contains("realtime") || it.capabilities.contains("official") })
        assertTrue(entries.all { it.typeLabel.isNotBlank() })
    }

    @Test
    fun graphTextUnescapeIsExplicitAndDoesNotMutatePlainText() {
        assertEquals("line\nnext\ttab", FacilityCatalogProjector.unescapeGraphText("line\\nnext\\ttab"))
        assertEquals("plain text", FacilityCatalogProjector.unescapeGraphText("plain text"))
        assertEquals("\\u0041", FacilityCatalogProjector.unescapeGraphText("\\\\u0041"))
    }

    @Test
    fun capabilityLabelsAreOnlyDisplayLabels() {
        assertEquals("彩色打印", FacilityCatalogProjector.capabilityLabel("color-printing"))
        assertEquals("unknown-custom", FacilityCatalogProjector.capabilityLabel("unknown-custom"))
        assertFalse(FacilityCatalogProjector.capabilityLabel("mobile-payment").contains("官方"))
    }
}
