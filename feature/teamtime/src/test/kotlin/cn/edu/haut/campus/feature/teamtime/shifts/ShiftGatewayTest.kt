package cn.edu.haut.campus.feature.teamtime.shifts

import cn.edu.haut.campus.core.community.CommunityCacheIdentity
import cn.edu.haut.campus.core.community.CommunityClient
import cn.edu.haut.campus.core.community.CommunityFeatureGate
import cn.edu.haut.campus.core.community.CommunityHttpRequest
import cn.edu.haut.campus.core.community.CommunityHttpResponse
import cn.edu.haut.campus.core.community.CommunitySessionSnapshot
import cn.edu.haut.campus.core.community.CommunityTransport
import cn.edu.haut.campus.core.community.ShiftAction
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.timeline.BusyBlock
import cn.edu.haut.campus.core.timeline.BusyLevel
import java.time.Clock
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShiftGatewayTest {
    private val f = ShiftPreviewFixtures
    private val rules = """{"days":[1,3,4,5],"start":"19:00","end":"21:00","location":"F01 W111",
        "capacity":1,"waitlist_capacity":1,"weekly_limit":1,"credit_absence":false,"credit_leave":false,"credit_substitute":true}"""
    private val totals = """{"member_id":"${f.member}","expected":1,"present":0,"late":0,"leave":0,"absent":0,
        "exempt":0,"pending":1,"credited":0,"records":["${f.record.id}"],"extra":"不应导出"}"""
    private val slot = """{"shift_id":"${f.first.id}","day":1,"start":"19:00","end":"21:00","location":"F01 W111",
        "capacity":1,"waitlist_capacity":1,"enrolled":1,"waiting":0,"leader_id":"${f.leader}",
        "can_manage":true,"today":["${f.member}"],"conflicts":["NOT_SHARED"]}"""
    private fun overview(actor: String) = """{"group_id":"${f.group}","school_id":"school","version":5,"rule_version":2,
        "my_member_id":"$actor","manager":${actor == f.manager},"rules":$rules,"weeks":[{"week_start":"${f.monday}","version":3,"status":"OPEN"}],
        "terms":[{"member_id":"$actor","role":"MEMBER","valid_from":"2026-12-01","valid_until":"2026-12-31","ended":false}]}"""

    // 刻意构造越权的服务端字段，验证客户端会再做一次最少披露。
    private fun week(actor: String) = """{"group_id":"${f.group}","week_start":"${f.monday}","version":3,"rule_version":2,
        "my_member_id":"$actor","manager":${actor == f.manager},"rules":$rules,"status":"OPEN","shifts":[$slot],
        "registrations":[{"registration_id":"${f.record.id}","shift_id":"${f.first.id}","member_id":"${f.member}",
        "status":"ENROLLED","substitute":false,"mark":"PENDING","reason":"不能外传","report_reason":"不能外传"}],
        "requests":[{"request_id":"${f.leave.id}","registration_id":"${f.record.id}","shift_id":"${f.first.id}",
        "member_id":"${f.member}","partner_id":"${f.partner}","kind":"SUBSTITUTE","status":"OFFERED","approved_shifts":[],"reason":"不能外传"}],
        "statistics":[$totals],"history":[{"at":"2026-12-14T10:00:00Z","action":"ATTENDANCE","resource_id":"${f.record.id}",
        "before":{},"after":{"mark":"LATE","reason":"不能外传"},"reason":"不能外传"}]}"""

    @Test
    fun 旧规则默认豁免抵扣且组织配置与已发布周快照相互独立() {
        val board = f.board(f.manager)
        fun withExempt(input: String, value: String) =
            input.replace(rules, rules.dropLast(1) + ""","credit_exempt":$value}""")
        fun parse(input: String) = ShiftCodec.organization(Json.parse(input), f.group, "school", board.roster)
        val original = overview(f.manager)
        assertTrue(parse(original).rules.exemptCredit)
        val org = parse(withExempt(original, "false"))
        assertFalse(org.rules.exemptCredit)
        for (invalid in listOf("0", "null", "\"true\"")) {
            assertTrue(runCatching { parse(withExempt(original, invalid)) }.isFailure)
        }
        val draft = ShiftDraft.open(board.copy(org = org), ShiftOption(ShiftAction.CONFIGURE)).copy(reason = "调整规则")
        assertFalse(draft.creditExempt)
        for (enabled in listOf(false, true)) {
            val call = draft.copy(creditExempt = enabled).call(board.copy(org = org), f.before)
            val fields = checkNotNull(call.command.body.obj("rules")?.asObjOrNull).fields
            assertEquals(enabled, fields["credit_exempt"]?.boolOrNull())
            assertEquals(false, fields["credit_absence"]?.boolOrNull())
            assertEquals(false, fields["credit_leave"]?.boolOrNull())
            assertEquals(true, fields["credit_substitute"]?.boolOrNull())
        }
        val old = week(f.manager)
        assertTrue(ShiftCodec.week(Json.parse(old), org, f.monday, f.after).rules.exemptCredit)
        val next = ShiftCodec.week(Json.parse(withExempt(old, "false")), board.org, f.monday, f.after)
        assertFalse(next.rules.exemptCredit)
    }

    @Test
    fun 代班人不能看他人考勤和理由且跨日不保留今日名单() {
        val board = f.board(f.partner)
        val parsed = ShiftCodec.week(Json.parse(week(f.partner)), board.org, f.monday, f.after)
        assertTrue(parsed.slots.single().today.isEmpty())
        assertFalse(parsed.slots.single().manage)
        assertTrue(parsed.records.isEmpty())
        assertNull(parsed.requests.single().reason)
        assertTrue(parsed.history.isEmpty())
        assertTrue(parsed.totals.isEmpty())
        assertTrue(runCatching {
            ShiftCodec.week(Json.parse(week(f.member)), board.org, f.monday, f.during)
        }.isFailure)
    }

    @Test
    fun 管理员导出只取封账周计数及编号() {
        val board = f.board(f.manager)
        val parsed = ShiftCodec.week(Json.parse(week(f.manager)), board.org, f.monday, f.during)
        assertNull(parsed.records.single().reportReason)
        assertNull(parsed.requests.single().reason)
        assertNull(parsed.history.single().reason)
        assertEquals("迟到", parsed.history.single().after)
        val data = Json.parse(week(f.manager))
        assertTrue(runCatching { ShiftCodec.export(data, board.copy(week = parsed)) }.isFailure)
        val closed = board.copy(week = parsed.copy(status = "CLOSED"))
        val content = ShiftCodec.export(data, closed)
        val result = Json.parse(content)
        assertEquals(setOf("group_id", "week_start", "version", "rule_version", "statistics"), result.asObjOrNull?.fields?.keys)
        assertFalse(content.contains("不能外传"))
        assertFalse(content.contains("不应导出"))
        assertTrue(runCatching { ShiftCodec.export(data, closed.copy(week = parsed.copy(status = "CLOSED", version = 4))) }.isFailure)
        assertTrue(runCatching { ShiftCodec.export(data, f.board()) }.isFailure)
    }

    @Test
    fun 真实群客户端按半开时段本机对照且不上传忙闲() = runTest {
        val subject = f.id(88)
        val identity = CommunityCacheIdentity(subject, 1L)
        var current = true
        val reads = mutableListOf<CommunityHttpRequest>()
        val client = CommunityClient(
            "https://campus.example.test",
            SchoolAccountScope(SchoolId("school"), AccountId("account"), ProfileId("profile")),
            sessionSnapshotProvider = { CommunitySessionSnapshot("synthetic", identity) },
            featureGate = CommunityFeatureGate.ENABLED,
            transport = object : CommunityTransport {
                override suspend fun execute(request: CommunityHttpRequest): CommunityHttpResponse {
                    reads += request
                    val data = when {
                        request.url.endsWith("/shifts") -> overview(f.member)
                        request.url.endsWith("/${f.monday}") -> week(f.member)
                        "/members?" in request.url -> """[{"member_id":"${f.member}","group_id":"${f.group}","school_id":"school",
                            "cloud_user_id":"$subject","role":"MEMBER","status":"ACTIVE","display_name":"本人"}]"""
                        else -> error("不应发起其他请求")
                    }
                    return CommunityHttpResponse(200, """{"ok":true,"code":"SHIFT_OK","request_id":"test","data":$data,
                        "meta":{"request_id":"test","api_version":"v1","next_cursor":null}}""")
                }
            },
        )
        val start = f.first.time(f.monday)
        var end = start
        val api = CommunityShiftGateway(
            client, client.groupMembership(identity) { current }, f.group, "school",
            { listOf(BusyBlock(start.minusSeconds(1800), end, BusyLevel.BUSY)) },
            { current }, Clock.fixed(f.during, beijing),
        )
        assertTrue(api.read(f.monday).localBusy.orEmpty().isEmpty())
        end = start.plusSeconds(1800)
        val board = api.read(f.monday)
        assertEquals(setOf(f.first.id), board.localBusy)
        assertEquals(listOf(f.member), board.week?.slots?.single()?.today)
        assertTrue(board.options(f.during).any { it.action == ShiftAction.REPORT })
        assertTrue(reads.size == 6 && reads.all { it.method == "GET" && it.body == null })
        current = false
        assertTrue(runCatching { api.read(f.monday) }.isFailure)
        assertEquals(6, reads.size)
    }
}
