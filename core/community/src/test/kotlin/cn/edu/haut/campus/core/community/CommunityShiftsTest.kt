package cn.edu.haut.campus.core.community

import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.json.JsonValue
import java.time.LocalDate
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CommunityShiftsTest {
    private val id = "00000000-0000-4000-8000-000000000123"
    private val monday = LocalDate.parse("2026-12-14")
    private val requests = mutableListOf<CommunityHttpRequest>()
    private val client = CommunityClient(
        baseUrl = "https://campus.example.test",
        scope = SchoolAccountScope(SchoolId("school"), AccountId("account"), ProfileId("profile")),
        sessionSnapshotProvider = { CommunitySessionSnapshot("synthetic", null) },
        featureGate = CommunityFeatureGate.ENABLED,
        transport = object : CommunityTransport {
            override suspend fun execute(request: CommunityHttpRequest): CommunityHttpResponse {
                requests += request
                return CommunityHttpResponse(503, """{"ok":false,"code":"STORAGE_COMMIT_UNKNOWN"}""")
            }
        },
    )

    @Test
    fun 五个操作均绑定群和周且不缓存() = runTest {
        val configure = GroupShiftCommand(ShiftAction.CONFIGURE, mapOf(
            "expected_version" to JsonValue.Num("0"), "reason" to JsonValue.Str("首次配置"),
        ))
        val join = GroupShiftCommand(ShiftAction.JOIN, mapOf("shift_id" to JsonValue.Str(id)))
        client.getGroupShifts(id)
        client.submitGroupShift(id, null, configure, "configure-test")
        client.getGroupShiftWeek(id, monday)
        client.submitGroupShift(id, monday, join, "same-key")
        client.exportGroupShiftWeek(id, monday)
        val root = "/api/v1/groups/$id/shifts"
        assertEquals(listOf(root, root, "$root/$monday", "$root/$monday", "$root/$monday/export"),
            requests.map { it.url.removePrefix("https://campus.example.test") })
        assertEquals(listOf("GET", "POST", "GET", "POST", "GET"), requests.map { it.method })
        assertEquals("same-key", requests[3].headers["Idempotency-Key"])
        assertEquals("""{"action":"JOIN","shift_id":"$id"}""", requests[3].body)
        assertEquals(5, CommunityOperation.all.count { it.feature == CommunityFeature.SHIFTS && !it.offlineCacheAllowed })
    }

    @Test
    fun 多余字段错误角色和无效日期均在发出前拒绝() = runTest {
        val row = mapOf("shift_id" to JsonValue.Str(id))
        val join = GroupShiftCommand(ShiftAction.JOIN, row)
        assertTrue(runCatching { GroupShiftCommand(ShiftAction.JOIN, row + ("member_id" to JsonValue.Str(id))) }.isFailure)
        assertTrue(runCatching { client.getGroupShiftWeek(id, monday.plusDays(1)) }.isFailure)
        assertTrue(runCatching { client.submitGroupShift(id, null, join, "same-key") }.isFailure)
        val report = mapOf(
            "registration_id" to JsonValue.Str(id), "reason" to JsonValue.Str("本人申报"),
            "claim" to JsonValue.Str("EXEMPT"),
        )
        assertTrue(runCatching { GroupShiftCommand(ShiftAction.REPORT, report) }.isFailure)
        assertTrue(requests.isEmpty())
    }
}
