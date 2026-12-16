package cn.edu.haut.campus.core.campusservices

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UtilityTrackingConsentTest {
    @Test
    fun previousTransportPermissionNeverEnrollsByItself() {
        assertFalse(UtilitySamplingPolicy.mayTrack(true, true, true, false))
        assertFalse(UtilitySamplingPolicy.mayTrack(false, true, true, true))
        assertFalse(UtilitySamplingPolicy.mayTrack(true, false, true, true))
        assertFalse(UtilitySamplingPolicy.mayTrack(true, true, false, true))
        assertTrue(UtilitySamplingPolicy.mayTrack(true, true, true, true))
    }

    @Test
    fun changedOrMissingRoomsRequireNewConfirmationButReorderingDoesNot() {
        val rooms = setOf("one", "two")
        fun matches(vararg ids: String) = UtilitySamplingPolicy.matchesTrackedRooms(
            rooms, ids.map { OnlineUtilityRoomSnapshot(it, "宿舍", emptyList(), 1L) }
        )
        assertTrue(matches("two", "one"))
        assertFalse(matches())
        assertFalse(matches("two"))
        assertFalse(matches("one", "one"))
        assertFalse(matches("one", "other"))
    }
}
