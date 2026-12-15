package cn.edu.haut.campus.feature.facilityradar

import cn.edu.haut.campus.core.campusgraph.LegacyCampusGraphMigration
import cn.edu.haut.campus.core.community.CommunityClient
import cn.edu.haut.campus.core.community.CommunityFeatureGate
import cn.edu.haut.campus.core.community.CommunityHttpRequest
import cn.edu.haut.campus.core.community.CommunityHttpResponse
import cn.edu.haut.campus.core.community.CommunityResult
import cn.edu.haut.campus.core.community.CommunitySessionSnapshot
import cn.edu.haut.campus.core.community.CommunityTransport
import cn.edu.haut.campus.core.facility.FacilityStatusMetric
import cn.edu.haut.campus.core.facility.FacilityObservationState
import cn.edu.haut.campus.core.facility.FacilityCatalogEntry
import cn.edu.haut.campus.core.facility.FacilityEffectiveState
import cn.edu.haut.campus.core.facility.FacilityFavoritesStore
import cn.edu.haut.campus.core.facility.FacilityLocalStores
import cn.edu.haut.campus.core.facility.FacilityTimer
import cn.edu.haut.campus.core.facility.FacilityTimerStore
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.GeoPoint
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FacilityRadarRepositoryTest {
    private val scope = SchoolAccountScope(SchoolId("haut"), AccountId("acct-facility-repo-test"), ProfileId("prof-facility-repo-test"), CampusId("lianhuajie"))
    private val washerRef = "haut/lianhuajie/facility/washer-a"
    private val studyRef = "haut/lianhuajie/facility/study-a"

    @Test
    fun bboxFallbackIncludesExpiredAndSeparatesRegisteredExpiredFromUnverifiable() = runTest {
        val transport = ScriptedTransport(
            CommunityHttpResponse(404, errorBody("PLACE_NOT_FOUND")),
            CommunityHttpResponse(200, successBody("[" + unknownStatusJson(washerRef) + "]")),
        )
        val repository = repository(transport)

        val result = repository.queryStatuses(listOf(washerRef, studyRef))

        assertTrue(result is CommunityResult.Success)
        val value = (result as CommunityResult.Success).value
        assertEquals(1, value.statuses.size)
        assertEquals(FacilityEffectiveState.UNKNOWN, value.statuses.single().effectiveState)
        assertEquals(setOf(studyRef), value.unverifiablePlaceRefs)
        assertFalse(value.unverifiablePlaceRefs.contains(washerRef))
        assertEquals(2, transport.requests.size)
        assertTrue(transport.requests[1].url.contains("include_expired=true"))
        assertTrue(transport.requests[1].url.contains("bbox="))
        assertFalse(transport.requests[1].url.contains("place_refs="))
    }

    @Test
    fun statusQueryFollowsNextCursorUntilPageExhausted() = runTest {
        val first = "[" + unknownStatusJson(washerRef) + "]"
        val second = "[" + unknownStatusJson(studyRef) + "]"
        val transport = ScriptedTransport(
            CommunityHttpResponse(200, successBody(first, nextCursor = "cursor-2")),
            CommunityHttpResponse(200, successBody(second)),
        )
        val repository = repository(transport)

        val result = repository.queryStatuses(listOf(washerRef, studyRef))

        assertTrue(result is CommunityResult.Success)
        assertEquals(2, (result as CommunityResult.Success).value.statuses.size)
        assertEquals(2, transport.requests.size)
        assertFalse(transport.requests[0].url.contains("cursor="))
        assertTrue(transport.requests[1].url.contains("cursor=cursor-2"))
    }

    @Test
    fun legacyRouteNotFoundAnd501MapToNotEnabledWithoutTriggeringBboxFallback() = runTest {
        val responses = listOf(
            CommunityHttpResponse(
                404,
                """{"ok":false,"code":"NOT_FOUND","request_id":"req-legacy-place","error":{"code":"NOT_FOUND","message":"Route not found: GET /api/v1/places/status"}}""",
            ),
            CommunityHttpResponse(
                501,
                """{"ok":false,"code":"FEATURE_NOT_ENABLED","request_id":"req-501-place","error":{"code":"FEATURE_NOT_ENABLED","message":"Feature not enabled"}}""",
            ),
        )
        for (response in responses) {
            val transport = ScriptedTransport(response)
            val repository = repository(transport)

            val result = repository.queryStatuses(listOf(washerRef, studyRef))

            assertEquals(CommunityResult.NotEnabled, result)
            assertEquals("未启用或旧版 404 Route not found 不得再发起 bbox 回退请求", 1, transport.requests.size)
        }
    }

    @Test
    fun directResponseMissingRowsCannotAuthorizeSubscriptionOrReport() = runTest {
        val transport = ScriptedTransport(CommunityHttpResponse(200, successBody("[" + unknownStatusJson(washerRef) + "]")))
        val repository = repository(transport)
        val page = repository.queryStatuses(listOf(washerRef, studyRef)) as CommunityResult.Success
        assertEquals(setOf(studyRef), page.value.unverifiablePlaceRefs)
        assertTrue(repository.subscribe(studyRef, setOf(FacilityStatusMetric.OPERATION), "operation-1") is CommunityResult.Failure)
        assertTrue(repository.submitReport(
            studyRef, FacilityStatusMetric.OPERATION, FacilityObservationState.WORKING, Instant.EPOCH, null, null
        ) is CommunityResult.Failure)
        assertEquals(1, transport.requests.size)
    }

    @Test
    fun mismatchedCampusAndUnrelatedRefsDoNotAuthorizeWrites() = runTest {
        val forged = unknownStatusJson(washerRef).replace("\"campus_id\":\"lianhuajie\"", "\"campus_id\":\"other\"")
        val transport = ScriptedTransport(CommunityHttpResponse(200, successBody("[$forged]")))
        val repo = repository(transport)
        assertTrue(repo.queryStatuses(listOf(washerRef)) is CommunityResult.Failure)
        val foreign = "other/lianhuajie/facility/washer-a"
        val page = repo.queryStatuses(listOf(foreign)) as CommunityResult.Success
        assertTrue(foreign in page.value.unverifiablePlaceRefs)
        assertEquals(1, transport.requests.size)
    }

    private fun repository(transport: ScriptedTransport): CommunityFacilityRadarRepository {
        val client = CommunityClient(
            baseUrl = "https://cloud.example.test",
            scope = scope,
            sessionSnapshotProvider = { CommunitySessionSnapshot("synthetic-access-token", null) },
            featureGate = CommunityFeatureGate.ENABLED,
            transport = transport,
            clock = Clock.fixed(Instant.parse("2026-11-28T12:00:00Z"), ZoneOffset.UTC),
        )
        return CommunityFacilityRadarRepository(
            client = client,
            catalog = catalogEntries(),
            localStores = memoryStores(),
            scope = scope,
            zone = ZoneOffset.UTC,
            timerSync = { edit -> FacilityTimerSnapshot(edit?.invoke(emptyList()).orEmpty(), FacilityReminderAvailability.READY) },
        )
    }

    private fun catalogEntries(): List<FacilityCatalogEntry> {
        val provenance = LegacyCampusGraphMigration.migrateHautLegacySnapshot().facilities().first().provenance
        fun entry(ref: String, name: String, lat: Double, lng: Double) = FacilityCatalogEntry(
            placeRef = ref,
            name = name,
            typeKey = "washer",
            typeLabel = "洗衣机",
            campusId = "lianhuajie",
            campusName = "莲花街校区",
            buildingName = "测试楼",
            floorLabel = "1F",
            roomName = null,
            locationLabel = "莲花街校区 · 测试楼",
            location = GeoPoint(lat, lng),
            openingHours = null,
            capabilities = emptySet(),
            priceLabel = null,
            paymentLabel = null,
            instructions = null,
            catalogItemCount = 0,
            provenance = provenance,
        )
        return listOf(
            entry(washerRef, "洗衣房 A", 34.830, 113.540),
            entry(studyRef, "自习空间 A", 34.831, 113.541),
        )
    }

    private fun memoryStores(): FacilityLocalStores {
        val favorites = object : FacilityFavoritesStore {
            override suspend fun read(): Set<String> = emptySet()
            override suspend fun write(favorites: Set<String>) = Unit
        }
        val timers = object : FacilityTimerStore {
            override suspend fun read(): List<FacilityTimer> = emptyList()
            override suspend fun write(timers: List<FacilityTimer>) = Unit
        }
        return FacilityLocalStores(favorites, timers)
    }

    private fun unknownStatusJson(placeRef: String): String = """{
      "place_ref":"$placeRef","school_id":"haut","campus_id":"lianhuajie","place_type":"facility",
      "metric":"OPERATION","effective_state":"UNKNOWN","divergent_states":[],
      "active_report_count":0,"reporter_count":0,"latest_reported_at":null,"expires_at":null,
      "ttl_seconds":86400,"aggregation_revision":3,"aggregation_algorithm":"LATEST_PER_REPORTER_ANY_DIVERGENCE_CONTESTED_V1",
      "unknown_reason":"ALL_EXPIRED",
      "provenance":{"kind":"NO_DATA","freshness":"UNKNOWN","source_count":0,"latest_reported_at":null}
    }"""

    private fun successBody(dataJson: String, nextCursor: String? = null): String {
        val cursor = nextCursor?.let { ",\"next_cursor\":\"" + it + "\"" } ?: ""
        return """{"ok":true,"code":"OK","request_id":"req-test","data":$dataJson,"meta":{"request_id":"req-test","api_version":"v1"$cursor}}"""
    }

    private fun errorBody(code: String): String =
        """{"ok":false,"code":"$code","request_id":"req-error","error":{"code":"$code","message":"synthetic contract error","retryable":false,"user_action":"CHECK_PLACE_REFERENCE","detail":{}},"meta":{"request_id":"req-error"}}"""

    private class ScriptedTransport(vararg responses: CommunityHttpResponse) : CommunityTransport {
        private val pending = ArrayDeque(responses.toList())
        val requests = mutableListOf<CommunityHttpRequest>()
        override suspend fun execute(request: CommunityHttpRequest): CommunityHttpResponse {
            requests += request
            return pending.removeFirst()
        }
    }
}
