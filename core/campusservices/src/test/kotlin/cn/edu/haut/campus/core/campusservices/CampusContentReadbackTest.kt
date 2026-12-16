package cn.edu.haut.campus.core.campusservices

import cn.edu.haut.campus.core.model.PresetCampusCommunityCatalog
import cn.edu.haut.campus.core.model.visibleAt
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.UUID

class CampusContentReadbackTest {
    private val empty = """
        {"school_id":"haut","version":17,"updated_at":"2026-12-16T01:02:03Z",
         "bulletin":{"enabled":false,"title":"已撤回","content":"旧正文"},
         "clubs":[],"competitions":[],"channels":[]}
    """.trimIndent()

    private fun fetch(data: String) = CampusCloudOidcHelper.fetchPublicCampusContent(
        schoolId = "haut",
        cloudBaseUrl = "https://catalog.invalid",
        httpTransport = { method, url, body, _, _ ->
            assertEquals("GET", method)
            assertEquals("https://catalog.invalid/api/v1/campus-content?school_id=haut", url)
            assertNull(body)
            """{"ok":true,"data":$data}"""
        }
    )

    private fun sync(content: String) = requireNotNull(
        CampusCloudOidcHelper.syncCloudSnapshot(
            accessToken = UUID.randomUUID().toString(),
            studentNo = null,
            delegatedSecret = null,
            localParcels = emptyList(),
            cancelledJobOrPlanIds = emptyList(),
            cloudBaseUrl = "https://catalog.invalid",
            expectedCloudUserId = "catalog-reader",
            httpTransport = { method, url, _, _, _ ->
                assertEquals("POST", method)
                assertEquals("https://catalog.invalid/api/v1/sync/snapshot", url)
                """{"ok":true,"data":{"user":{"cloud_user_id":"catalog-reader"},
                    "school_bindings":[],"reservation_jobs":[],"orders":[],"parcels":[],
                    "campus_content":$content}}"""
            }
        )
    )

    @Test
    fun publicAndSnapshotKeepExplicitEmptyListsAndWithdrawnBulletin() {
        val (published, raw) = requireNotNull(fetch(empty))
        val snapshot = sync(empty)
        assertEquals(published, snapshot.campusContent)
        assertEquals(published, CampusCloudOidcHelper.parseCampusContentJsonString(requireNotNull(snapshot.campusContentRawJson)))
        assertEquals(published, CampusCloudOidcHelper.parseCampusContentJsonString(raw))
        assertTrue(published.isFromCloud)
        assertEquals(17L, published.version)
        assertEquals("2026-12-16T01:02:03Z", published.updatedAtIso)
        assertFalse(published.bulletin.enabled)
        assertEquals("", published.bulletin.title)
        assertEquals("", published.bulletin.content)
        assertTrue(published.clubs.isEmpty() && published.competitions.isEmpty() && published.channels.isEmpty())
    }

    @Test
    fun legacyMissingFieldDiffersFromDisabledOrBrokenNetworkList() {
        val legacy = JSONObject(empty).apply { remove("competitions") }
        val cached = requireNotNull(CampusCloudOidcHelper.parseCampusContentJson(legacy))
        assertEquals(PresetCampusCommunityCatalog.defaultCompetitions.map { it.id }, cached.competitions.map { it.id })
        assertNull(fetch(legacy.toString()))
        val incomplete = sync(legacy.toString())
        assertEquals("catalog-reader", incomplete.cloudUserId)
        assertNull(incomplete.campusContent)
        assertNull(incomplete.campusContentRawJson)
        assertNull(fetch(JSONObject(empty).put("clubs", "[]").toString()))
        assertNull(fetch(JSONObject(empty).put("bulletin", JSONObject()).toString()))
        assertNull(fetch(JSONObject(empty).put("school_id", "other").toString()))
        val hidden = empty.replace("\"competitions\":[]", """ "competitions":[{"id":"one","title":"已撤回","enabled":false}] """)
        assertTrue(requireNotNull(fetch(hidden)).first.competitions.isEmpty())
    }

    @Test
    fun allContentTypesRespectCampusAndExactTimeBoundsWithoutRestoringPresets() {
        val window = """ "campus_name":"嵩山路校区","valid_from":"2026-12-17T00:00:00+08:00","valid_until":"2026-12-16T17:00:00.001Z" """
        val body = """{"school_id":"haut","version":18,
            "bulletin":{"title":"限时公告","content":"活动说明",$window},
            "channels":[{"id":"all","title":"全校频道"},{"id":"local","title":"校区频道",$window}],
            "clubs":[{"id":"club_partner_computer_service","name":"社团","activity_venue":"8号楼新场地",$window}],
            "competitions":[{"id":"contest","title":"限时竞赛",$window}]}"""
        val raw = requireNotNull(CampusCloudOidcHelper.decodeCampusContentSource(body))
        val start = Instant.parse("2026-12-16T16:00:00Z").toEpochMilli()
        val end = Instant.parse("2026-12-16T17:00:00.001Z").toEpochMilli()
        for (at in listOf(start - 1, start, end - 1, end)) {
            val active = at in start until end
            val view = raw.visibleAt(at, "嵩山路校区")
            assertEquals(active, view.bulletin.enabled)
            assertEquals(active, view.clubs.isNotEmpty())
            assertEquals(active, view.competitions.isNotEmpty())
            assertEquals(if (active) 2 else 1, view.channels.size)
            assertEquals(18L, view.version)
            val elsewhere = raw.visibleAt(at, "莲花街校区")
            assertEquals("all", elsewhere.channels.single().id)
            assertTrue(elsewhere.clubs.isEmpty() && elsewhere.competitions.isEmpty() && !elsewhere.bulletin.enabled)
        }
        val current = raw.visibleAt(start)
        assertEquals("8号楼新场地", current.clubs.single().activityVenue)
        val windowRead = current.competitions.single().availability
        assertEquals("嵩山路校区", windowRead.campusName)
        assertEquals(start, requireNotNull(windowRead.validFromEpochMillis))
        assertEquals(end, requireNotNull(windowRead.validUntilEpochMillis))
        assertEquals(windowRead, current.bulletin.availability)
        assertEquals(windowRead, current.clubs.single().availability)
        assertEquals(windowRead, current.channels.single { it.id == "local" }.availability)
    }

    @Test
    fun clearingPublishedTagsAndLinksDoesNotBringBackOldPresetFields() {
        val previous = PresetCampusCommunityCatalog.defaultCompetitions.first { it.id == "comp_lanqiao" }
        assertTrue(previous.interestTags.isNotEmpty() && previous.officialWebsiteUrl.isNotEmpty())
        val data = JSONObject(empty).put("competitions", JSONArray(
            """[{"id":"comp_lanqiao","title":"更新后竞赛","interest_tags":[],"organizer":"",
                "summary":"","official_website_url":"","partner_club_name":"","partner_club_qq":""}]"""
        ))
        val item = requireNotNull(fetch(data.toString())).first.competitions.single()
        assertEquals("更新后竞赛", item.title)
        assertTrue(item.interestTags.isEmpty())
        assertEquals("", item.officialWebsiteUrl)
        assertEquals("", item.organizer)
        assertEquals("", item.summary)
        assertEquals("", item.partnerClubName)
        assertEquals("", item.partnerClubQq)
    }

    @Test
    fun invalidExpiryDoesNotBecomePermanentOrAnEmptyReplacement() {
        for (until in listOf("不可解析", "2026-12-32T00:00:00Z", "2026-12-18T12:00:00", "2026-12-17T00:00:00Z")) {
            val entry = JSONObject().put("id", "one").put("title", "竞赛")
                .put("valid_from", "2026-12-17T00:00:00Z").put("valid_until", until)
            val body = JSONObject(empty).put("competitions", JSONArray().put(entry))
            assertNull(CampusCloudOidcHelper.readPublishedCatalog(body))
            assertNull(fetch(body.toString()))
        }
    }
}
