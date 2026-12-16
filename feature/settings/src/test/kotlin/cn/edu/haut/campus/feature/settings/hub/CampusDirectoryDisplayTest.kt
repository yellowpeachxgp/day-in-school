package cn.edu.haut.campus.feature.settings.hub

import cn.edu.haut.campus.core.model.PresetCampusCommunityCatalog
import cn.edu.haut.campus.feature.settings.hub.state.directorySource
import cn.edu.haut.campus.feature.settings.hub.state.feedbackChannel
import cn.edu.haut.campus.feature.settings.hub.state.feedbackGroup
import cn.edu.haut.campus.feature.settings.hub.state.matchesDirectorySearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CampusDirectoryDisplayTest {
    @Test
    fun historicVenueIsSearchableWithoutReplacingCurrentLocation() {
        val club = PresetCampusCommunityCatalog.defaultCampusClubs.single { it.id == "club_partner_computer_service" }
        assertTrue(club.matchesDirectorySearch("8号教学楼", ""))
        assertTrue(club.matchesDirectorySearch("f01 W111", ""))
        assertTrue(club.activityVenue.contains("W111"))
        val relocated = club.copy(activityVenue = "合成地点", roomNumber = "A101")
        assertTrue(relocated.matchesDirectorySearch("w111", ""))
        assertEquals("合成地点", relocated.activityVenue)
        assertEquals("A101", relocated.roomNumber)
    }

    @Test
    fun absentFeedbackConfigNeverSubstitutesClubInvitation() {
        assertNull(feedbackGroup(" "))
        assertNull(feedbackGroup("未配置"))
        assertNull(feedbackGroup("000000"))
        assertNull(feedbackChannel(""))
        assertNull(feedbackChannel("https://github.com/example/project/issues"))
        assertNull(feedbackChannel("http://example.test/channel"))
        assertEquals("https://example.test/group", feedbackChannel(" https://example.test/group "))
    }

    @Test
    fun fallbackAndStaleDirectoryCannotLookLive() {
        assertTrue(directorySource(false, null, 1).contains("内置"))
        assertTrue(directorySource(true, null, 1).contains("待核实"))
        assertTrue(directorySource(true, 2, 1).contains("待核实"))
        assertTrue(directorySource(true, 1, 86_400_001).contains("历史缓存"))
        assertFalse(directorySource(true, 1, 1).contains("历史缓存"))
    }
}
