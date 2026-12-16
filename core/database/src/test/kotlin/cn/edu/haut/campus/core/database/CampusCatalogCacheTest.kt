package cn.edu.haut.campus.core.database

import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class CampusCatalogCacheTest {
    @Test
    fun damagedAndForeignCachesNeverReinstateBuiltInEntries() {
        assertTrue(cachedCampusCatalog(null, "haut").competitions.isNotEmpty())
        val malformed = """{"school_id":"haut","version":41,"competitions":[],"clubs":false}"""
        val foreign = """{"school_id":"other","version":42,"clubs":[{"id":"club","name":"其他学校"}]}"""
        val header = """{"school_id":"haut","version":52}"""
        val noTitle = """{"school_id":"haut","version":52,"bulletin":{"enabled":true}}"""
        for (cached in listOf(malformed, foreign, header, noTitle).map { cachedCampusCatalog(it, "haut") } +
            cachedCampusCatalog(null, "other")) {
            assertFalse(cached.bulletin.enabled)
            assertEquals("", cached.bulletin.title)
            assertEquals("", cached.bulletin.content)
            assertFalse(cached.isFromCloud)
            assertTrue(cached.clubs.isEmpty() && cached.competitions.isEmpty() && cached.channels.isEmpty())
        }
    }

    @Test
    fun offlineDirectoryMovesAcrossBothBoundariesWithoutRefreshOrPreferenceWrite() = runBlocking {
        val source = requireNotNull(CampusCloudOidcHelper.decodeCampusContentSource(
            """{"school_id":"haut","version":40,"updated_at":"2026-12-16T15:59:00Z",
                "bulletin":{"enabled":true,"title":"到期公告","valid_until":"2026-12-16T16:00:01Z"},
                "clubs":[{"id":"club","name":"限时社团","valid_until":"2026-12-16T16:00:01Z"}],
                "channels":[{"id":"foreign","title":"其他校区频道","campus_name":"嵩山路校区"}],
                "competitions":[{"id":"contest","title":"限时竞赛","campus_name":"莲花街校区",
                    "valid_from":"2026-12-17T00:00:00+08:00","valid_until":"2026-12-17T00:00:02+08:00",
                    "partner_club_id":"club","partner_club_name":"限时社团"}]}"""
        ))
        val state = AppPreferencesState(
            selectedCampusId = "lianhuajie", campusCommunityCatalog = source, lastCampusContentSyncEpochMillis = 1234L,
            customClubGroupNumbers = mapOf("club" to "用户自建")
        )
        var clock = Instant.parse("2026-12-16T15:59:59.999Z").toEpochMilli()
        val delays = mutableListOf<Long>()
        val values = flowOf(state).withCurrentCampusCatalog(
            now = { clock },
            waitForBoundary = { millis ->
                check(delays.size < 3)
                delays.add(millis)
                clock += millis
            }
        ).toList()
        assertEquals(listOf(1L, 1000L, 1000L), delays)
        val catalogs = values.map { it.campusCommunityCatalog }
        assertEquals(listOf(0, 1, 1, 0), catalogs.map { it.competitions.size })
        assertEquals(listOf(1, 1, 0, 0), catalogs.map { it.clubs.size })
        assertEquals(listOf(true, true, false, false), catalogs.map { it.bulletin.enabled })
        assertEquals("club", catalogs[1].competitions.single().partnerClubId)
        assertEquals("", catalogs[2].competitions.single().partnerClubId)
        assertTrue(catalogs.all { it.channels.isEmpty() && it.version == 40L && it.isFromCloud })
        assertTrue(values.all { it.lastCampusContentSyncEpochMillis == 1234L && it.customClubGroupNumbers == state.customClubGroupNumbers })
    }

    @Test
    fun changingCampusReprojectsTheSameCacheAndKeepsSchoolWideEntries() = runBlocking {
        val source = requireNotNull(CampusCloudOidcHelper.decodeCampusContentSource(
            """{"school_id":"haut","version":41,"bulletin":{"enabled":false},"clubs":[],"competitions":[],
                "channels":[{"id":"wide","title":"全校","campus_name":""},
                    {"id":"south","title":"校区频道","campus_name":"嵩山路校区"}]}"""
        ))
        val state = AppPreferencesState(campusCommunityCatalog = source)
        val catalogs = flowOf(state.copy(selectedCampusId = "songshanlu"), state.copy(selectedCampusId = "lianhuajie"))
            .withCurrentCampusCatalog().toList()
        assertEquals(listOf(listOf("wide", "south"), listOf("wide")),
            catalogs.map { entry -> entry.campusCommunityCatalog.channels.map { it.id } })
    }
}
