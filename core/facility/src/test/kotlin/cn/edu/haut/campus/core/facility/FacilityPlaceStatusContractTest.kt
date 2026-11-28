package cn.edu.haut.campus.core.facility

import cn.edu.haut.campus.core.community.CommunityEnvelope
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FacilityPlaceStatusContractTest {
    private fun envelope(data: JsonValue): CommunityEnvelope {
        val raw = Json.parse("""{"ok":true,"code":"OK","request_id":"req-1","data":DATA,"meta":{}}""".replace("DATA", Json.canonical(data))).asObjOrNull!!
        return CommunityEnvelope(
            ok = true,
            code = "OK",
            requestId = "req-1",
            data = raw.fields["data"],
            meta = raw.fields["meta"]!!.asObjOrNull!!,
            raw = raw,
        )
    }

    @Test
    fun parsesContestedStatusAndNeverClaimsOfficialRealtime() {
        val view = Json.parse("""{
          "place_ref":"haut/lianhuajie/facility/study-room-3101","school_id":"haut","campus_id":"lianhuajie","place_type":"facility",
          "metric":"OCCUPANCY","effective_state":"CONTESTED",
          "divergent_states":[
            {"state":"QUIET","report_count":1,"reporter_count":1,"latest_observed_at":"2026-11-28T10:00:00Z"},
            {"state":"CROWDED","report_count":2,"reporter_count":2,"latest_observed_at":"2026-11-28T10:03:00Z"}
          ],
          "active_report_count":3,"reporter_count":3,"latest_reported_at":"2026-11-28T10:04:00Z","expires_at":"2026-11-28T10:33:00Z",
          "ttl_seconds":1800,"aggregation_revision":9,"aggregation_algorithm":"LATEST_PER_REPORTER_ANY_DIVERGENCE_CONTESTED_V1",
          "unknown_reason":null,"provenance":{"kind":"USER_REPORTED","freshness":"FRESH","source_count":3,"latest_reported_at":"2026-11-28T10:04:00Z"}
        }""")
        val parsed = FacilityPlaceStatusContract.parseStatusViews(envelope(JsonValue.Arr(listOf(view)))).single()
        assertEquals(FacilityEffectiveState.CONTESTED, parsed.effectiveState)
        assertEquals(2, parsed.divergentStates.size)
        assertEquals(FacilityObservationState.QUIET, parsed.divergentStates[0].state)
        assertEquals(FacilityObservationState.CROWDED, parsed.divergentStates[1].state)
        assertEquals(false, parsed.officialRealtimeStatus)
    }

    @Test
    fun rejectsUnknownAggregationAlgorithmOrMissingProvenanceShape() {
        val valid = """{"place_ref":"haut/lianhuajie/facility/x","school_id":"haut","campus_id":"lianhuajie","place_type":"facility","metric":"ACCESS","effective_state":"OPEN","divergent_states":[],"active_report_count":1,"reporter_count":1,"latest_reported_at":"2026-11-28T10:00:00Z","expires_at":"2026-11-28T12:00:00Z","ttl_seconds":7200,"aggregation_revision":1,"aggregation_algorithm":"LATEST_PER_REPORTER_ANY_DIVERGENCE_CONTESTED_V1","unknown_reason":null,"provenance":{"kind":"USER_REPORTED","freshness":"FRESH","source_count":1,"latest_reported_at":"2026-11-28T10:00:00Z"}}"""
        val wrongAlgorithm = Json.parse(valid.replace("LATEST_PER_REPORTER_ANY_DIVERGENCE_CONTESTED_V1", "MAJORITY_WINS"))
        assertThrows(IllegalArgumentException::class.java) {
            FacilityPlaceStatusContract.parseStatusViews(envelope(JsonValue.Arr(listOf(wrongAlgorithm))))
        }
        val missingSourceCount = Json.parse(valid.replace("\"source_count\":1,", ""))
        assertThrows(IllegalArgumentException::class.java) {
            FacilityPlaceStatusContract.parseStatusViews(envelope(JsonValue.Arr(listOf(missingSourceCount))))
        }
        val missingRequiredNullable = Json.parse(valid.replace("\"unknown_reason\":null,", ""))
        assertThrows(IllegalArgumentException::class.java) {
            FacilityPlaceStatusContract.parseStatusViews(envelope(JsonValue.Arr(listOf(missingRequiredNullable))))
        }
    }

    @Test
    fun parsesAppendOnlyCorrectionReport() {
        val report = Json.parse("""{
          "report_id":"3fa85f64-5717-4562-b3fc-2c963f66afa6","place_ref":"haut/lianhuajie/facility/washer-1","school_id":"haut","campus_id":"lianhuajie","place_type":"facility",
          "metric":"OPERATION","state":"OUT_OF_SERVICE","observed_at":"2026-11-28T10:00:00Z","reported_at":"2026-11-28T10:01:00Z","expires_at":"2026-11-29T10:00:00Z","ttl_seconds":86400,
          "report_kind":"CORRECTION","corrects_report_id":"0f7b8b5c-6de9-4f5d-a94f-f27dff5d1111","corrected_by_report_ids":[],"reporter_alias":"校园同学A","is_own_report":true,"note":"更正前一条","moderation_state":"VISIBLE","aggregation_eligible":true
        }""")
        val parsed = FacilityPlaceStatusContract.parseReport(envelope(report))
        assertEquals(FacilityReportKind.CORRECTION, parsed.reportKind)
        assertEquals("0f7b8b5c-6de9-4f5d-a94f-f27dff5d1111", parsed.correctsReportId)
        assertEquals("facility", parsed.placeType)
    }

    @Test
    fun rejectsStateMetricMismatchAndUnknownSubscriptionChannel() {
        val report = Json.parse("""{"report_id":"3fa85f64-5717-4562-b3fc-2c963f66afa6","place_ref":"haut/lianhuajie/facility/washer-1","school_id":"haut","campus_id":"lianhuajie","place_type":"facility","metric":"OPERATION","state":"OPEN","observed_at":"2026-11-28T10:00:00Z","reported_at":"2026-11-28T10:01:00Z","expires_at":"2026-11-29T10:00:00Z","ttl_seconds":86400,"report_kind":"OBSERVATION","corrects_report_id":null,"corrected_by_report_ids":[],"reporter_alias":"校园同学A","is_own_report":true,"note":null,"moderation_state":"VISIBLE","aggregation_eligible":true}""")
        assertThrows(IllegalArgumentException::class.java) { FacilityPlaceStatusContract.parseReport(envelope(report)) }
        val subscription = Json.parse("""{"subscription_id":"7fa85f64-5717-4562-b3fc-2c963f66afa6","school_id":"haut","target":{"type":"PLACE","place_ref":"haut/lianhuajie/facility/washer-1"},"metrics":["OPERATION"],"delivery_channel":"PUSH_TO_UNKNOWN","status":"ACTIVE","created_at":"2026-11-28T10:00:00Z","updated_at":"2026-11-28T10:00:00Z","cancelled_at":null}""")
        assertThrows(IllegalArgumentException::class.java) { FacilityPlaceStatusContract.parseSubscription(envelope(subscription)) }
        val missingPlaceRef = Json.parse("""{"subscription_id":"7fa85f64-5717-4562-b3fc-2c963f66afa6","school_id":"haut","target":{"type":"PLACE"},"metrics":["OPERATION"],"delivery_channel":"IN_APP_NOTIFICATION","status":"ACTIVE","created_at":"2026-11-28T10:00:00Z","updated_at":"2026-11-28T10:00:00Z","cancelled_at":null}""")
        assertThrows(IllegalArgumentException::class.java) { FacilityPlaceStatusContract.parseSubscription(envelope(missingPlaceRef)) }
    }

    @Test
    fun parsesSubscriptionAndPreservesActiveState() {
        val subscription = Json.parse("""{"subscription_id":"7fa85f64-5717-4562-b3fc-2c963f66afa6","school_id":"haut","target":{"type":"PLACE","place_ref":"haut/lianhuajie/facility/washer-1"},"metrics":["OPERATION","ACCESS"],"delivery_channel":"IN_APP_NOTIFICATION","status":"ACTIVE","created_at":"2026-11-28T10:00:00Z","updated_at":"2026-11-28T10:00:00Z","cancelled_at":null}""")
        val parsed = FacilityPlaceStatusContract.parseSubscription(envelope(subscription))
        assertTrue(parsed.active)
        assertEquals(setOf(FacilityStatusMetric.OPERATION, FacilityStatusMetric.ACCESS), parsed.metrics)
        assertEquals("haut/lianhuajie/facility/washer-1", parsed.placeRef)
    }
}
