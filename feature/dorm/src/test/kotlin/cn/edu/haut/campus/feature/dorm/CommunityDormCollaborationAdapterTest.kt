package cn.edu.haut.campus.feature.dorm

import cn.edu.haut.campus.core.community.CommunityCacheIdentity
import cn.edu.haut.campus.core.community.CommunityCacheKey
import cn.edu.haut.campus.core.community.CommunityCacheStore
import cn.edu.haut.campus.core.community.CommunityCachedEnvelope
import cn.edu.haut.campus.core.community.CommunityClient
import cn.edu.haut.campus.core.community.CommunityEnvelope
import cn.edu.haut.campus.core.community.listGroups
import cn.edu.haut.campus.core.community.CommunityFeatureGate
import cn.edu.haut.campus.core.community.CommunityHttpRequest
import cn.edu.haut.campus.core.community.CommunityHttpResponse
import cn.edu.haut.campus.core.community.CommunitySessionSnapshot
import cn.edu.haut.campus.core.community.CommunityTransport
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.Staleness
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.feature.dorm.data.CommunityDormCollaborationAdapter
import cn.edu.haut.campus.feature.dorm.data.validateBalanceInvariant
import cn.edu.haut.campus.feature.dorm.preview.DormPreviewFixtures
import cn.edu.haut.campus.feature.dorm.state.DormUiAction
import cn.edu.haut.campus.feature.dorm.state.LedgerEntryDraft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class CommunityDormCollaborationAdapterTest {
    private val groupId = "00000000-0000-4000-8000-000000000101"
    private val member1 = "00000000-0000-4000-8000-000000000001"
    private val member2 = "00000000-0000-4000-8000-000000000002"
    private val member3 = "00000000-0000-4000-8000-000000000003"

    @Test
    fun createLedgerEntryUsesCoreLedgerLargestRemainderAndValidatesCloudShares() = runTest {
        val transport = QueueTransport(
            CommunityHttpResponse(200, envelope(jsonMembers(listOf(member3, member1, member2)))),
            CommunityHttpResponse(200, envelope(jsonLedgerEntry(shares = listOf(334L, 333L, 333L), selected = true))),
        )
        val adapter = CommunityDormCollaborationAdapter(client(transport))
        val input = DormLedgerEntryInput(
            title = "公共洗衣液",
            amountFen = 1000L,
            paidByMemberId = member1,
            occurredAt = "2026-11-20T12:00:00Z",
            splitRule = DormSplitRule(DormSplitRuleType.SELECTED, listOf(member1, member2, member3)),
            requireFullRoster = true,
        )

        val entry = adapter.createLedgerEntry(groupId, input, "test-idempotency-key")

        assertEquals(1000L, entry.amountFen)
        assertEquals(listOf(member1, member2, member3), entry.shares.map { it.participantMemberId })
        assertEquals(listOf(334L, 333L, 333L), entry.shares.map { it.amountFen })
        assertEquals(2, transport.requests.size)
        val create = transport.requests[1]
        assertEquals("POST", create.method)
        assertTrue(create.url.contains("/api/v1/groups/" + groupId + "/ledger/entries"))
        assertEquals("test-idempotency-key", create.headers["Idempotency-Key"])
        val body = Json.parse(create.body.orEmpty()).asObjOrNull ?: error("request body must be object")
        assertEquals("1000", (body.fields.getValue("amount_fen") as JsonValue.Num).literal)
        val rule = checkNotNull(body.obj("split_rule"))
        assertEquals("SELECTED", rule.str("type"))
        assertEquals(JsonValue.Arr(listOf(member1, member2, member3).map { str(it) }),
            rule.obj("participant_member_ids"))
    }

    @Test
    fun 同额同垫付人同份额仍须核对原请求和记账人() = runTest {
        val input = DormLedgerEntryInput(
            " 公共洗衣液 ", 1000L, member1, "2026-11-20T20:00:00.123987654+08:00",
            DormSplitRule(DormSplitRuleType.SELECTED, listOf(member2, member1)), note = " 合购 ",
        )
        val base = checkNotNull(Json.parse(jsonLedgerEntry(listOf(500, 500), selected = true)).asObjOrNull)
        val fields = base.fields + mapOf(
            "occurred_at" to str("2026-11-20T12:00:00.123Z"),
            "created_by_member_id" to str(member2),
            "note" to str("合购"),
        )
        suspend fun submit(receipt: Map<String, JsonValue>): DormLedgerEntry {
            val transport = QueueTransport(
                CommunityHttpResponse(200, envelope(jsonMembers())),
                CommunityHttpResponse(201, envelope(Json.canonical(JsonValue.Obj(receipt)))),
            )
            val adapter = CommunityDormCollaborationAdapter(client(transport), DormPreviewFixtures.cloudUser2)
            return adapter.createLedgerEntry(groupId, input, "ledger-receipt")
        }
        assertEquals(member2, submit(fields).createdByMemberId)
        for (change in listOf(
            "school_id" to str("other"),
            "title" to str("另一笔账"),
            "entry_kind" to str("REFUND"),
            "note" to JsonValue.Null,
            "created_by_member_id" to str(member1),
            "occurred_at" to str("2026-11-20T12:00:00.124Z"),
            "occurred_at" to str("2026-11-20T12:00:00"),
            "split_rule" to obj(
                "type" to str("RATIOS"),
                "ratio_weights" to JsonValue.Arr(listOf(member1, member2).map {
                    obj("member_id" to str(it), "weight" to num(1L))
                }),
            ),
        )) {
            assertContractFailure { submit(fields + change) }
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun 错账回执保留核账编号且仅原键重放核对成功后解锁() = runTest {
        val receipt = jsonLedgerEntry(listOf(334, 333, 333), selected = true)
        val wrong = jsonLedgerEntry(listOf(334, 333, 333), selected = true, title = "另一笔账")
        val transport = QueueTransport(
            CommunityHttpResponse(200, envelope(jsonMembers())),
            CommunityHttpResponse(201, envelope(wrong)),
            CommunityHttpResponse(200, envelope(jsonMembers())),
            CommunityHttpResponse(200, envelope(receipt)),
        )
        val user = DormPreviewFixtures.cloudUser1
        val adapter = CommunityDormCollaborationAdapter(client(transport), user)
        val port = object : DormCollaborationPort by adapter {
            override suspend fun loadSnapshot(schoolId: String, preferredGroupId: String?) =
                DormPreviewFixtures.contentSnapshot
        }
        val journals = inMemoryLedgerJournals()
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        try {
            val vm = DormViewModel(
                port, DormUtilityStatusPort.EMPTY, "haut",
                clock = Clock.fixed(Instant.parse("2026-11-20T12:00:00Z"), ZoneOffset.UTC),
                currentCloudUserId = { user }, ledgerJournal = journals,
            )
            advanceUntilIdle()
            val draft = LedgerEntryDraft(title = "公共洗衣液", amountYuan = "10")
            vm.dispatch(DormUiAction.UpdateLedgerDraft(draft))
            vm.dispatch(DormUiAction.SubmitLedgerEntry)
            advanceUntilIdle()
            val id = checkNotNull(journals(user, groupId).pending())
            vm.dispatch(DormUiAction.Refresh)
            advanceUntilIdle()
            assertEquals(id, vm.uiState.value.ledgerReviewId)
            assertEquals(1, transport.requests.count { it.method == "POST" })
            vm.dispatch(DormUiAction.SubmitLedgerEntry)
            advanceUntilIdle()
            val posts = transport.requests.filter { it.method == "POST" }
            assertEquals(2, posts.size)
            assertEquals(setOf("ledger-entry-$id"), posts.map { it.headers["Idempotency-Key"] }.toSet())
            assertEquals(posts.first().body, posts.last().body)
            assertEquals(null, journals(user, groupId).pending())
            assertEquals(null, vm.uiState.value.ledgerReviewId)
        } finally {
            Dispatchers.resetMain()
        }
    }

    @Test
    fun 两人等额预览后第三人在末页加入或同人数换人都不发送记账请求() = runTest {
        val ids = listOf(member1, member2)
        val rule = buildDormSplitRule(DormSplitRuleType.EQUAL, ids, emptySet(), emptyMap(), emptyMap())
        assertEquals(listOf(500L, 500L), calculateDormShares(1000L, rule, ids).map { it.amountFen })
        val input = DormLedgerEntryInput("公共洗衣液", 1000L, member1, "2026-11-20T12:00:00Z", rule,
            requireFullRoster = true)
        for (pages in listOf(
            listOf(envelope(jsonMembers(ids), next = "more"), envelope(jsonMembers(listOf(member3)))),
            listOf(envelope(jsonMembers(listOf(member1, member3)))),
            listOf(envelope(jsonMembers(listOf(member1)))),
        )) {
            val transport = QueueTransport(*pages.map { CommunityHttpResponse(200, it) }.toTypedArray())
            val adapter = CommunityDormCollaborationAdapter(client(transport))
            val error = runCatching { adapter.createLedgerEntry(groupId, input, "preview-only") }.exceptionOrNull()
            assertTrue(error is DormLedgerRosterChanged)
            assertEquals(ROSTER_REVIEW_NOTICE, error?.message)
            assertEquals(List(pages.size) { "GET" }, transport.requests.map { it.method })
            assertTrue(transport.requests.all { "/members" in it.url })
        }
    }

    @Test
    fun 指定两人不受第三人加入影响且未冻结的全员规则禁止写入() = runTest {
        val transport = QueueTransport(
            CommunityHttpResponse(200, envelope(jsonMembers())),
            CommunityHttpResponse(200, envelope(jsonLedgerEntry(listOf(500, 500), selected = true))),
        )
        val adapter = CommunityDormCollaborationAdapter(client(transport))
        val input = DormLedgerEntryInput("公共洗衣液", 1000L, member1, "2026-11-20T12:00:00Z",
            DormSplitRule(DormSplitRuleType.EQUAL))
        assertTrue(runCatching { adapter.createLedgerEntry(groupId, input, "missing-roster") }.exceptionOrNull()
            is DormLedgerRosterChanged)
        assertTrue(transport.requests.isEmpty())
        val subset = input.copy(splitRule = DormSplitRule(DormSplitRuleType.SELECTED, listOf(member1, member2)))
        val receipt = adapter.createLedgerEntry(groupId, subset, "explicit-subset")
        assertEquals(listOf(member1, member2), receipt.shares.map { it.participantMemberId })
        assertEquals(listOf("GET", "POST"), transport.requests.map { it.method })
        assertFalse(transport.requests.last().body.orEmpty().contains(member3))
    }

    @Test
    fun createLedgerEntryFailsClosedWhenCloudShareSumDoesNotConserve() = runTest {
        val transport = QueueTransport(
            CommunityHttpResponse(200, envelope(jsonMembers())),
            CommunityHttpResponse(200, envelope(jsonLedgerEntry(shares = listOf(334L, 333L, 332L), selected = true))),
        )
        val adapter = CommunityDormCollaborationAdapter(client(transport))
        val input = DormLedgerEntryInput(
            title = "公共洗衣液",
            amountFen = 1000L,
            paidByMemberId = member1,
            occurredAt = "2026-11-20T12:00:00Z",
            splitRule = DormSplitRule(DormSplitRuleType.SELECTED, listOf(member1, member2, member3)),
            requireFullRoster = true,
        )

        try {
            adapter.createLedgerEntry(groupId, input, "test-idempotency-key-2")
            fail("cloud share sum violation must fail closed")
        } catch (expected: DormCollaborationException) {
            assertTrue(expected.message.orEmpty().contains("守恒") || expected.message.orEmpty().contains("不一致"))
        }
    }

    @Test
    fun staleGroupCacheDegradesWithoutInventingUncachedCollaborationDetails() = runTest {
        val cache = MemoryCommunityCacheStore()
        val onlineTransport = QueueTransport(CommunityHttpResponse(200, envelope(jsonGroups())))
        val onlineClient = client(onlineTransport, cache)
        val firstRead = onlineClient.listGroups("haut", type = "dorm", limit = 100)
        assertTrue(firstRead is cn.edu.haut.campus.core.community.CommunityResult.Success)

        val offlineTransport = object : CommunityTransport {
            override suspend fun execute(request: CommunityHttpRequest): CommunityHttpResponse =
                throw IOException("synthetic offline")
        }
        val adapter = CommunityDormCollaborationAdapter(client(offlineTransport, cache))
        val snapshot = adapter.loadSnapshot("haut", groupId)

        assertEquals(Staleness.STALE, snapshot.staleness)
        assertEquals(groupId, snapshot.selectedGroupId)
        assertEquals(1, snapshot.groups.size)
        assertTrue(snapshot.members.isEmpty())
        assertTrue(snapshot.ledgerEntries.isEmpty())
        assertEquals("仅显示本机保存的群组信息，成员、账本、值日和报修明细暂时无法查看。", snapshot.partialWarnings.single())
    }

    @Test
    fun legacyRouteNotFoundAnd501MapToChineseUnsupportedWhileGroupNotFoundRemainsServerError() = runTest {
        val unsupportedResponses = listOf(
            CommunityHttpResponse(
                404,
                """{"ok":false,"code":"NOT_FOUND","request_id":"req-legacy-dorm","error":{"code":"NOT_FOUND","message":"Route not found: GET /api/v1/groups"}}""",
            ),
            CommunityHttpResponse(
                501,
                """{"ok":false,"code":"FEATURE_NOT_ENABLED","request_id":"req-501-dorm","error":{"code":"FEATURE_NOT_ENABLED","message":"Feature not enabled"}}""",
            ),
        )
        for (response in unsupportedResponses) {
            val cache = MemoryCommunityCacheStore()
            val transport = QueueTransport(
                CommunityHttpResponse(200, envelope(jsonGroups())),
                response,
            )
            val communityClient = client(transport, cache)
            assertTrue(communityClient.listGroups("haut", type = "dorm", limit = 100) is cn.edu.haut.campus.core.community.CommunityResult.Success)
            assertEquals(1, cache.countEntries())

            val adapter = CommunityDormCollaborationAdapter(communityClient)
            try {
                adapter.loadSnapshot("haut", groupId)
                fail("旧版 404 Route not found 或 501 必须映射为 UNSUPPORTED")
            } catch (expected: DormCollaborationException) {
                assertEquals(DormErrorKind.UNSUPPORTED, expected.kind)
                assertFalse(expected.retryable)
                assertEquals("当前云端暂未启用宿舍协作能力", expected.message)
                assertFalse(expected.message.orEmpty().contains("Route not found"))
                assertFalse(expected.message.orEmpty().contains("listGroups"))
            }
            assertEquals(0, cache.countEntries())
        }

        val businessTransport = QueueTransport(
            CommunityHttpResponse(
                404,
                """{"ok":false,"code":"GROUP_NOT_FOUND","request_id":"req-biz-dorm","error":{"code":"GROUP_NOT_FOUND","message":"Group not found"}}""",
            ),
        )
        val businessAdapter = CommunityDormCollaborationAdapter(client(businessTransport))
        try {
            businessAdapter.loadSnapshot("haut", groupId)
            fail("业务级 GROUP_NOT_FOUND 必须保持失败")
        } catch (expected: DormCollaborationException) {
            assertEquals(DormErrorKind.SERVER, expected.kind)
        }
    }

    @Test
    fun balanceInvariantValidatesScopeNonNegativityAndRowFormula() = runTest {
        val valid = balances(
            DormMemberBalance(member1, 1000L, 334L, 2L, 2L, 666L),
            DormMemberBalance(member2, 0L, 333L, 0L, 0L, -333L),
            DormMemberBalance(member3, 0L, 333L, 0L, 0L, -333L),
        )
        validateBalanceInvariant(valid, groupId, "haut")

        assertContractFailure { validateBalanceInvariant(valid.copy(schoolId = "other"), groupId, "haut") }
        assertContractFailure {
            validateBalanceInvariant(
                balances(DormMemberBalance(member1, 0L, 0L, -1L, 0L, 0L)),
                groupId,
                "haut",
            )
        }
        assertContractFailure {
            validateBalanceInvariant(
                balances(DormMemberBalance(member1, 1L, 0L, 0L, 0L, 0L)),
                groupId,
                "haut",
            )
        }
    }

    @Test
    fun 报修失败保留跨页账本并单独补读() = runTest {
        var failRepair = true
        var ledgerRequests = 0
        val entry = jsonLedgerEntry(listOf(334, 333, 333))
        val transport = object : CommunityTransport {
            override suspend fun execute(request: CommunityHttpRequest): CommunityHttpResponse {
                val path = request.url.substringBefore('?')
                val body = when {
                    path.endsWith("/groups") -> envelope(jsonGroups())
                    path.endsWith("/members") -> envelope(jsonMembers())
                    path.endsWith("/ledger/entries") -> {
                        ledgerRequests++
                        val next = "cursor=next" in request.url
                        val rows = (if (next) 100..101 else 1..100).joinToString(",", "[", "]") {
                            entry.replace("20000000-0000-4000-8000-000000000001", "20000000-0000-4000-8000-" + it.toString().padStart(12, '0'))
                        }
                        if (next) envelope(rows) else envelope(rows, "next")
                    }
                    path.endsWith("/ledger/balances") -> envelope(
                        """{"group_id":"$groupId","school_id":"haut","balance_revision":1,"generated_at":"2026-12-01T00:00:00Z","zero_sum_check_fen":0,"members":[]}""",
                    )
                    path.endsWith("/repairs") && failRepair -> throw IOException("模拟报修暂不可用")
                    else -> envelope("[]")
                }
                return CommunityHttpResponse(200, body)
            }
        }
        val adapter = CommunityDormCollaborationAdapter(client(transport))
        val first = adapter.loadSnapshot("haut", groupId)
        assertEquals(setOf(DormPart.REPAIRS), first.failedParts)
        assertEquals(101, first.ledgerEntries.size)
        failRepair = false
        val second = adapter.retryPart("haut", first, DormPart.REPAIRS)
        assertTrue(second.failedParts.isEmpty())
        assertEquals(first.ledgerEntries, second.ledgerEntries)
        assertEquals(2, ledgerRequests)
    }

    @Test
    fun 重复游标和错群报修均不冒充正常空结果() = runTest {
        var pages = 0
        val transport = object : CommunityTransport {
            override suspend fun execute(request: CommunityHttpRequest): CommunityHttpResponse {
                val body = when {
                    "/members" in request.url -> envelope(jsonMembers())
                    "/groups?" in request.url -> envelope(jsonGroups())
                    "/duty-tasks" in request.url -> {
                        pages++
                        envelope("[]", "loop")
                    }
                    "/repairs" in request.url -> envelope("""[{"group_id":"$member1","school_id":"haut"}]""")
                    else -> envelope("[]")
                }
                return CommunityHttpResponse(200, body)
            }
        }
        val snapshot = CommunityDormCollaborationAdapter(client(transport)).loadSnapshot("haut", groupId)
        assertTrue(DormPart.TASKS in snapshot.failedParts)
        assertTrue(DormPart.REPAIRS in snapshot.failedParts)
        assertEquals(2, pages)
    }

    @Test
    fun 跨月第三周按轮班时区续排并重启复读且只改原窗口() = runTest {
        val rotaId = "40000000-0000-4000-8000-000000000001"
        val start = java.time.Instant.parse("2027-01-31T16:00:00Z")
        var through = "2027-01-31"
        val writes = mutableListOf<CommunityHttpRequest>()
        fun rota(): String = Json.canonical(obj(
            "rota_id" to str(rotaId), "group_id" to str(groupId), "school_id" to str("haut"),
            "title" to str("值日"), "description" to JsonValue.Null,
            "rotation_member_ids" to JsonValue.Arr(listOf(str(member1), str(member2), str(member3))),
            "frequency" to str("WEEKLY"), "days_of_week" to JsonValue.Arr(listOf(num(1))),
            "start_date" to str("2027-01-18"), "end_date" to JsonValue.Null,
            "time_zone" to str("Asia/Shanghai"), "status" to str("ACTIVE"),
            "generate_weeks_ahead" to num(2), "generated_through_date" to str(through),
            "updated_at" to str("2027-01-18T00:00:00Z"),
        ))
        val transport = object : CommunityTransport {
            override suspend fun execute(request: CommunityHttpRequest): CommunityHttpResponse {
                val data = when {
                    request.method == "PATCH" -> {
                        writes += request
                        through = "2027-02-14"
                        rota()
                    }
                    "/members" in request.url -> jsonMembers()
                    "/groups?" in request.url -> jsonGroups()
                    request.url.endsWith(rotaId) -> rota()
                    "/rotas?" in request.url -> "[" + rota() + "]"
                    else -> error("不应改写任务或换班记录")
                }
                return CommunityHttpResponse(200, envelope(data))
            }
        }
        suspend fun renew() = CommunityDormCollaborationAdapter(client(transport)).renew(
            "haut", dormGroupDigest(groupId), start, null, RotaChange.EXTEND,
        )
        assertEquals(DormRotationReport(1, 0, 0), renew())
        assertEquals(DormRotationReport(0, 0, 0), renew())
        assertEquals("""{"generate_weeks_ahead":2}""", writes.single().body)
        assertTrue(writes.single().headers["Idempotency-Key"].orEmpty().isNotBlank())
    }

    private fun balances(vararg members: DormMemberBalance): DormLedgerBalances = DormLedgerBalances(
        groupId = groupId,
        schoolId = "haut",
        balanceRevision = 1L,
        generatedAt = "2026-11-20T12:00:00Z",
        zeroSumCheckFen = members.sumOf { it.balanceFen },
        members = members.toList(),
    )

    private inline fun assertContractFailure(block: () -> Unit) {
        try {
            block()
            fail("违反账本契约的响应必须被拒绝")
        } catch (expected: DormCollaborationException) {
            assertEquals(DormErrorKind.CONTRACT, expected.kind)
        }
    }

    private fun client(
        transport: CommunityTransport,
        cacheStore: CommunityCacheStore? = null,
    ): CommunityClient = CommunityClient(
        baseUrl = "https://campus.example.test",
        scope = SchoolAccountScope(
            schoolId = SchoolId("haut"),
            accountId = AccountId("synthetic-account"),
            profileId = ProfileId("synthetic-profile"),
        ),
        sessionSnapshotProvider = {
            CommunitySessionSnapshot(
                "synthetic-token",
                CommunityCacheIdentity("10000000-0000-4000-8000-000000000001", 1L).takeIf { cacheStore != null },
            )
        },
        featureGate = CommunityFeatureGate.ENABLED,
        cacheStore = cacheStore,
        transport = transport,
    )

    private class MemoryCommunityCacheStore : CommunityCacheStore {
        private val values = mutableMapOf<CommunityCacheKey, CommunityCachedEnvelope>()
        private var generation = 0L
        override suspend fun read(key: CommunityCacheKey): CommunityCachedEnvelope? = values[key]
        override suspend fun write(key: CommunityCacheKey, envelope: CommunityEnvelope, cachedAtEpochMillis: Long) {
            values[key] = CommunityCachedEnvelope(envelope, cachedAtEpochMillis)
        }
        override suspend fun invalidationGeneration(): Long = generation
        override suspend fun writeIfCurrent(
            key: CommunityCacheKey,
            envelope: CommunityEnvelope,
            cachedAtEpochMillis: Long,
            expectedInvalidationGeneration: Long,
        ): Boolean {
            if (expectedInvalidationGeneration != generation) return false
            write(key, envelope, cachedAtEpochMillis)
            return true
        }
        override suspend fun invalidateAll() {
            generation += 1L
            values.clear()
        }
        override suspend fun wipe() {
            generation += 1L
            values.clear()
        }
        override suspend fun countEntries(): Int = values.size
    }

    private class QueueTransport(vararg responses: CommunityHttpResponse) : CommunityTransport {
        val requests = mutableListOf<CommunityHttpRequest>()
        private val queue = ArrayDeque(responses.toList())
        override suspend fun execute(request: CommunityHttpRequest): CommunityHttpResponse {
            requests += request
            return queue.removeFirstOrNull() ?: error("unexpected request: " + request.method + " " + request.url)
        }
    }

    private fun envelope(dataJson: String, next: String? = null): String {
        val data = Json.parse(dataJson)
        return Json.canonical(
            obj(
                "ok" to JsonValue.Bool(true),
                "code" to str("OK"),
                "request_id" to str("req"),
                "data" to data,
                "meta" to obj(
                    "request_id" to str("req"),
                    "api_version" to str("v1"),
                    "next_cursor" to (next?.let(::str) ?: JsonValue.Null),
                ),
            ),
        )
    }

    private fun jsonGroups(): String = Json.canonical(
        JsonValue.Arr(
            listOf(
                obj(
                    "group_id" to str(groupId),
                    "school_id" to str("haut"),
                    "type" to str("dorm"),
                    "name" to str("合成宿舍"),
                    "status" to str("ACTIVE"),
                    "created_by" to str(member1),
                    "created_at" to str("2026-11-01T00:00:00Z"),
                    "updated_at" to str("2026-11-01T00:00:00Z"),
                    "member_count" to num(3L),
                    "my_role" to str("OWNER"),
                ),
            ),
        ),
    )

    private fun jsonMembers(ids: List<String> = listOf(member1, member2, member3)): String = Json.canonical(
        JsonValue.Arr(
            ids.map { id ->
                obj(
                    "member_id" to str(id),
                    "group_id" to str(groupId),
                    "school_id" to str("haut"),
                    "cloud_user_id" to str(DormPreviewFixtures.members.single { it.memberId == id }.cloudUserId),
                    "display_name" to str("合成成员"),
                    "role" to str("MEMBER"),
                    "sharing_level" to str("NONE"),
                    "status" to str("ACTIVE"),
                    "joined_at" to str("2026-11-01T00:00:00Z"),
                    "left_at" to JsonValue.Null,
                )
            },
        ),
    )

    private fun jsonLedgerEntry(shares: List<Long>, selected: Boolean = false, title: String = "公共洗衣液"): String {
        val participants = listOf(member1, member2, member3).take(shares.size)
        val shareRows = participants.mapIndexed { index, id ->
            obj(
                "participant_member_id" to str(id),
                "amount_fen" to num(shares[index]),
            )
        }
        return Json.canonical(
            obj(
                "entry_id" to str("20000000-0000-4000-8000-000000000001"),
                "group_id" to str(groupId),
                "school_id" to str("haut"),
                "entry_kind" to str("EXPENSE"),
                "corrects_entry_id" to JsonValue.Null,
                "correction_reason" to JsonValue.Null,
                "title" to str(title),
                "note" to JsonValue.Null,
                "amount_fen" to num(1000L),
                "paid_by_member_id" to str(member1),
                "occurred_at" to str("2026-11-20T12:00:00Z"),
                "split_rule" to if (selected) obj(
                    "type" to str("SELECTED"),
                    "participant_member_ids" to JsonValue.Arr(participants.map { str(it) }),
                ) else obj("type" to str("EQUAL")),
                "shares" to JsonValue.Arr(shareRows),
                "created_by_member_id" to str(member1),
                "created_at" to str("2026-11-20T12:00:01Z"),
            ),
        )
    }

    private fun str(value: String): JsonValue.Str = JsonValue.Str(value)
    private fun num(value: Long): JsonValue.Num = JsonValue.Num(value.toString())
    private fun obj(vararg fields: Pair<String, JsonValue>): JsonValue.Obj = JsonValue.Obj(linkedMapOf(*fields))
}
