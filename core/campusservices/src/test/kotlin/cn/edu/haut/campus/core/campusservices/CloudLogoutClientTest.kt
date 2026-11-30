package cn.edu.haut.campus.core.campusservices

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test

class CloudLogoutClientTest {
    @Test
    fun guardedGlobalUnlinkUsesHttpStatusWithoutRetryOrDowngrade() {
        val precondition = "c".repeat(64)
        for ((status, outcome) in listOf(
            401 to CloudLogoutOutcome.AUTH_REQUIRED,
            409 to CloudLogoutOutcome.CONFLICT,
            503 to CloudLogoutOutcome.UNKNOWN
        )) {
            var calls = 0
            var guarded = false
            val client = CloudLogoutClient("https://cloud.example.invalid") { method, url, body, _, _ ->
                calls++
                val payload = JSONObject(body.orEmpty())
                guarded = method == "POST" && url.endsWith("/api/v1/auth/logout-all") &&
                    payload.opt("unlink_xpeach") == true && payload.optString("logout_all_precondition") == precondition
                CloudLogoutHttpResponse(status, "")
            }
            assertEquals(outcome, client.unlinkAll("合成凭据", "合成账号", precondition))
            assertEquals(1, calls)
            assertEquals(true, guarded)
        }
    }
}
