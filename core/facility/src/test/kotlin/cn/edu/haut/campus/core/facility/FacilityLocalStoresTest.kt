package cn.edu.haut.campus.core.facility

import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FacilityLocalStoresTest {
    @Test
    fun favoritesAndTimersRoundTripWithinProfileScopedDirectory() = runTest {
        val root = Files.createTempDirectory("facility-store-test").toFile()
        val stores = FacilityLocalStores.fileBacked(root, "profile-a")
        val placeRef = "haut/lianhuajie/facility/washer-1"
        stores.favorites.write(setOf(placeRef))
        val timer = FacilityTimer(
            timerId = "timer-1",
            placeRef = placeRef,
            facilityName = "洗衣房 1 号机",
            kind = FacilityTimerKind.WASHING,
            durationMinutes = 35,
            startedAtEpochMs = 1_000L,
            dueAtEpochMs = 2_101_000L,
            status = FacilityTimerStatus.ACTIVE,
        )
        stores.timers.write(listOf(timer))

        assertEquals(setOf(placeRef), stores.favorites.read())
        assertEquals(listOf(timer), stores.timers.read())
        val profileA = FacilityRadarLocalDirectories.rootForProfile(root, "profile-a").absolutePath
        val profileB = FacilityRadarLocalDirectories.rootForProfile(root, "profile-b").absolutePath
        assertTrue(profileA != profileB)
        assertTrue(!profileA.contains("profile-a") && !profileB.contains("profile-b"))
    }

    @Test
    fun legacyTimerDoesNotSubscribeOrReplayAnOldClaimOnUpgrade() = runTest {
        val root = Files.createTempDirectory("facility-legacy-timer").toFile()
        val storeRoot = FacilityRadarLocalDirectories.rootForProfile(root, "profile-a")
        assertTrue(storeRoot.mkdirs())
        val file = File(storeRoot, "timers.json")
        val legacy = """{"schema_version":1,"timers":[{"timer_id":"legacy","place_ref":"haut/lianhuajie/facility/washer-1",
               "facility_name":"合成洗衣机","kind":"WASHING","duration_minutes":1,"started_at_epoch_ms":1000,
               "due_at_epoch_ms":61000,"status":"ACTIVE","completed_at_epoch_ms":null,"cancelled_at_epoch_ms":null}]}"""
        file.writeText(legacy)
        val store = FacilityLocalStores.fileBacked(root, "profile-a").timers
        val timer = store.read().single()
        assertEquals(61_000L, timer.dueAtEpochMs)
        assertEquals(FacilityTimerReminder.NONE, timer.reminder)
        file.writeText(legacy.replace("\"status\":\"ACTIVE\"", "\"status\":\"ACTIVE\",\"reminder\":\"CLAIMED\""))
        assertEquals(timer.copy(reminder = FacilityTimerReminder.PUBLISHED), store.read().single())
    }

    @Test
    fun corruptOrUnsupportedLocalDataFailsClosed() = runTest {
        val root = Files.createTempDirectory("facility-store-corrupt").toFile()
        val storeRoot = FacilityRadarLocalDirectories.rootForProfile(root, "profile-a")
        assertTrue(storeRoot.mkdirs())
        File(storeRoot, "favorites.json").writeText("not-json")
        val stores = FacilityLocalStores.fileBacked(root, "profile-a")
        assertThrows(IOException::class.java) {
            kotlinx.coroutines.runBlocking { stores.favorites.read() }
        }

        File(storeRoot, "favorites.json").writeText("{\"schema_version\":2,\"favorites\":[]}")
        assertThrows(IOException::class.java) {
            kotlinx.coroutines.runBlocking { stores.favorites.read() }
        }
    }

    @Test
    fun malformedFavoriteRefsAreRejectedBeforeWrite() = runTest {
        val root = Files.createTempDirectory("facility-store-invalid").toFile()
        val stores = FacilityLocalStores.fileBacked(root, "profile-a")
        assertThrows(IllegalArgumentException::class.java) {
            kotlinx.coroutines.runBlocking { stores.favorites.write(setOf("not-a-place-ref")) }
        }
    }
}
