package cn.edu.haut.campus.feature.dorm

import cn.edu.haut.campus.core.community.CommunityClient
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
import cn.edu.haut.campus.feature.dorm.data.CommunityDormCollaborationAdapter
import cn.edu.haut.campus.feature.dorm.preview.DormPreviewFixtures
import cn.edu.haut.campus.feature.dorm.state.DormScreenStatus
import cn.edu.haut.campus.feature.dorm.state.DormUiAction
import cn.edu.haut.campus.feature.dorm.state.LedgerEntryDraft
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DormViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialRefreshShowsContentAndCurrentCloudIdentity() = runTest {
        val port = FakeDormCollaborationPort(DormPreviewFixtures.contentSnapshot)
        val viewModel = DormViewModel(
            port = port,
            utilityStatusPort = FakeUtilityPort,
            schoolId = "haut",
            currentCloudUserId = { DormPreviewFixtures.cloudUser1 },
        )

        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(DormScreenStatus.CONTENT, state.status)
        assertEquals(DormPreviewFixtures.cloudUser1, state.currentCloudUserId)
        assertEquals(DormPreviewFixtures.groupId, state.snapshot?.selectedGroupId)
    }

    @Test
    fun staleGroupsUseTheScreenExplanationWithoutOverridingIt() = runTest {
        val snapshot = requireNotNull(DormPreviewFixtures.stateFor(DormScreenStatus.STALE).snapshot)
        val viewModel = DormViewModel(FakeDormCollaborationPort(snapshot), FakeUtilityPort, "haut")
        advanceUntilIdle()

        assertEquals(DormScreenStatus.STALE, viewModel.uiState.value.status)
        assertEquals(null, viewModel.uiState.value.statusDetail)
    }

    @Test
    fun leavingDormGroupDropsOnlyItsDetailsAndDraft() = runTest {
        val initial = DormPreviewFixtures.contentSnapshot
        val other = initial.groups.first().copy(groupId = "group-other", name = "另一宿舍群")
        val port = FakeDormCollaborationPort(initial.copy(groups = initial.groups + other))
        val viewModel = DormViewModel(port, FakeUtilityPort, "haut")
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.snapshot?.ledgerEntries.orEmpty().isNotEmpty())
        viewModel.dispatch(DormUiAction.UpdateLedgerDraft(LedgerEntryDraft(title = "本组草稿")))

        port.snapshot = DormSnapshot(groups = listOf(other), selectedGroupId = other.groupId)
        viewModel.onGroupLeft(DormPreviewFixtures.groupId)
        val cleared = viewModel.uiState.value
        assertEquals(listOf(other), cleared.snapshot?.groups)
        assertEquals(null, cleared.snapshot?.selectedGroupId)
        assertTrue(cleared.snapshot?.ledgerEntries.orEmpty().isEmpty())
        assertTrue(cleared.snapshot?.members.orEmpty().isEmpty())
        assertEquals("", cleared.ledgerDraft.title)
        advanceUntilIdle()
        assertEquals(other.groupId, viewModel.uiState.value.snapshot?.selectedGroupId)
    }

    @Test
    fun authenticationAndNetworkErrorsMapToNeedsLoginAndOffline() = runTest {
        val authPort = FakeDormCollaborationPort(
            DormPreviewFixtures.contentSnapshot,
            loadError = DormCollaborationException(DormErrorKind.AUTHENTICATION_REQUIRED, "auth"),
        )
        val authVm = DormViewModel(authPort, FakeUtilityPort, "haut")
        advanceUntilIdle()
        assertEquals(DormScreenStatus.NEEDS_LOGIN, authVm.uiState.value.status)

        val networkPort = FakeDormCollaborationPort(
            DormPreviewFixtures.contentSnapshot,
            loadError = DormCollaborationException(DormErrorKind.NETWORK, "network", retryable = true),
        )
        val networkVm = DormViewModel(networkPort, FakeUtilityPort, "haut")
        advanceUntilIdle()
        assertEquals(DormScreenStatus.OFFLINE, networkVm.uiState.value.status)

        val permissionPort = FakeDormCollaborationPort(
            DormPreviewFixtures.contentSnapshot,
            loadError = DormCollaborationException(DormErrorKind.PERMISSION_DENIED, "forbidden"),
        )
        val permissionVm = DormViewModel(permissionPort, FakeUtilityPort, "haut")
        advanceUntilIdle()
        assertEquals(DormScreenStatus.NEEDS_PERMISSION, permissionVm.uiState.value.status)
    }

    @Test
    fun legacyCloud404RouteNotFoundAnd501RenderChineseUnsupportedState() = runTest {
        val responses = listOf(
            CommunityHttpResponse(
                404,
                """{"ok":false,"code":"NOT_FOUND","request_id":"req-legacy","error":{"code":"NOT_FOUND","message":"Route not found: GET /api/v1/groups"}}""",
            ),
            CommunityHttpResponse(
                501,
                """{"ok":false,"code":"FEATURE_NOT_ENABLED","request_id":"req-501","error":{"code":"FEATURE_NOT_ENABLED","message":"Feature not enabled"}}""",
            ),
        )
        for (response in responses) {
            val client = CommunityClient(
                baseUrl = "https://cloud.example.test",
                scope = SchoolAccountScope(SchoolId("haut"), AccountId("acct-dorm-test"), ProfileId("prof-dorm-test")),
                sessionSnapshotProvider = { CommunitySessionSnapshot("synthetic-token", null) },
                featureGate = CommunityFeatureGate.ENABLED,
                transport = object : CommunityTransport {
                    override suspend fun execute(request: CommunityHttpRequest): CommunityHttpResponse = response
                },
            )
            val viewModel = DormViewModel(
                port = CommunityDormCollaborationAdapter(client),
                utilityStatusPort = FakeUtilityPort,
                schoolId = "haut",
            )
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(DormScreenStatus.UNSUPPORTED, state.status)
            assertEquals("当前云端暂未启用宿舍协作能力", state.statusDetail)
            assertFalse(state.statusRetryable)
            assertFalse(state.statusDetail.orEmpty().contains("Route not found"))
        }
    }

    @Test
    fun proposeSettlementUsesLargestDebtorCreditorAndPositiveMinAmount() = runTest {
        val port = FakeDormCollaborationPort(DormPreviewFixtures.contentSnapshot)
        val viewModel = DormViewModel(port, FakeUtilityPort, "haut")
        advanceUntilIdle()

        viewModel.dispatch(DormUiAction.ProposeSettlement)
        advanceUntilIdle()

        val input = port.settlementInputs.single()
        assertEquals(DormPreviewFixtures.member2, input.debtorMemberId)
        assertEquals(DormPreviewFixtures.member1, input.creditorMemberId)
        assertEquals(333L, input.amountFen)
        assertTrue(input.amountFen > 0L)
        assertEquals(7L, input.basisBalanceRevision)
        assertEquals(null, input.note)
    }

    @Test
    fun ledgerSubmissionFreezesOccurredAtInDraftForSamePayloadRetry() = runTest {
        val port = FakeDormCollaborationPort(DormPreviewFixtures.contentSnapshot)
        val viewModel = DormViewModel(port, FakeUtilityPort, "haut")
        advanceUntilIdle()
        viewModel.dispatch(
            DormUiAction.UpdateLedgerDraft(
                LedgerEntryDraft(title = "公共垃圾袋", amountYuan = "10.00"),
            ),
        )
        advanceUntilIdle()

        viewModel.dispatch(DormUiAction.SubmitLedgerEntry)
        advanceUntilIdle()

        val input = port.createLedgerInputs.single()
        assertEquals(1000L, input.amountFen)
        assertEquals(viewModel.uiState.value.ledgerDraft.occurredAtIso, input.occurredAt)
        assertTrue(input.occurredAt.isNotBlank())
    }

    @Test
    fun dormActionsSendOnlyBusinessFieldsAndKeepExplicitLeaveReason() = runTest {
        val snapshot = DormPreviewFixtures.contentSnapshot
        val task = snapshot.dutyTasks.single()
        val swapId = snapshot.dutySwaps.single().swapId
        val repairId = snapshot.repairs.single().repairId
        val settlementId = snapshot.settlements.single().settlementId
        val requests = mutableListOf<CommunityHttpRequest>()
        val client = CommunityClient(
            baseUrl = "https://cloud.example.test",
            scope = SchoolAccountScope(SchoolId("haut"), AccountId("acct-dorm-test"), ProfileId("prof-dorm-test")),
            sessionSnapshotProvider = { CommunitySessionSnapshot("synthetic-token", null) },
            featureGate = CommunityFeatureGate.ENABLED,
            transport = object : CommunityTransport {
                override suspend fun execute(request: CommunityHttpRequest): CommunityHttpResponse {
                    requests += request
                    // 在实际序列化之后截取请求，不伪造已落账的成功响应。
                    return CommunityHttpResponse(409, """{"ok":false,"code":"CONFLICT","request_id":"req-dorm"}""")
                }
            },
        )
        val port = object : DormCollaborationPort by CommunityDormCollaborationAdapter(client) {
            override suspend fun loadSnapshot(schoolId: String, preferredGroupId: String?) = snapshot
        }

        fun checkRequest(action: DormUiAction, path: String, expected: String = "{}") {
            requests.clear()
            val viewModel = DormViewModel(port, FakeUtilityPort, "haut")
            advanceUntilIdle()
            viewModel.dispatch(action)
            advanceUntilIdle()
            val request = requests.single()
            assertTrue(request.url.endsWith(path))
            assertEquals(Json.parse(expected), Json.parse(request.body.orEmpty()))
        }

        checkRequest(
            DormUiAction.ProposeSettlement,
            "/groups/${snapshot.selectedGroupId}/settlements",
            """{"debtor_member_id":"${DormPreviewFixtures.member2}","creditor_member_id":"${DormPreviewFixtures.member1}","amount_fen":333,"basis_balance_revision":7}""",
        )
        checkRequest(DormUiAction.CancelSettlement(settlementId), "/settlements/$settlementId/cancel")
        checkRequest(DormUiAction.CompleteDutyTask(task.taskId), "/duty-tasks/${task.taskId}/complete")
        checkRequest(DormUiAction.ConfirmDutyTask(task.taskId), "/duty-tasks/${task.taskId}/confirm")
        checkRequest(
            DormUiAction.RequestDutySwap(task.taskId, DormPreviewFixtures.member3),
            "/rotas/${task.rotaId}/swaps",
            """{"duty_task_id":"${task.taskId}","type":"COVER","target_member_id":"${DormPreviewFixtures.member3}"}""",
        )
        checkRequest(DormUiAction.ResolveDutySwap(swapId, "ACCEPT"), "/duty-swaps/$swapId/resolve", """{"action":"ACCEPT"}""")
        checkRequest(DormUiAction.TransitionRepair(repairId, "RESOLVED"), "/repairs/$repairId/status", """{"to_status":"RESOLVED"}""")
        checkRequest(DormUiAction.ReviewRepair(repairId, 4), "/repairs/$repairId/review", """{"rating":4}""")
        checkRequest(
            DormUiAction.SkipDutyTask(task.taskId, "请假且暂无 accepted 代值"),
            "/duty-tasks/${task.taskId}/skip",
            """{"skip_reason":"请假且暂无 accepted 代值"}""",
        )
    }

    @Test
    fun ledgerNoteIsOptionalAndUserTextMatchingALegacyTemplateSurvives() = runTest {
        val port = FakeDormCollaborationPort(DormPreviewFixtures.contentSnapshot)
        val viewModel = DormViewModel(port, FakeUtilityPort, "haut")
        advanceUntilIdle()
        val draft = LedgerEntryDraft(title = "公共垃圾袋", amountYuan = "10.00")
        for (text in listOf("  ", "骨架 UI 确认完成")) {
            viewModel.dispatch(DormUiAction.UpdateLedgerDraft(draft.copy(note = text)))
            viewModel.dispatch(DormUiAction.SubmitLedgerEntry)
            advanceUntilIdle()
        }
        assertEquals(listOf(null, "骨架 UI 确认完成"), port.createLedgerInputs.map { it.note })
    }

    @Test
    fun invalidSkipReasonStaysAsFormNoticeInsteadOfServerError() = runTest {
        val port = FakeDormCollaborationPort(DormPreviewFixtures.contentSnapshot)
        val viewModel = DormViewModel(port, FakeUtilityPort, "haut")
        advanceUntilIdle()

        viewModel.dispatch(DormUiAction.SkipDutyTask(DormPreviewFixtures.contentSnapshot.dutyTasks.first().taskId, " "))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(DormScreenStatus.CONTENT, state.status)
        assertEquals("", state.dutyRotaDraft.leaveReason)
        assertEquals("请填写请假原因，最多 240 字", state.notice)
    }

    @Test
    fun reverseEntryAppendsNegativeCorrectionAndSwapUsesExplicitTarget() = runTest {
        val port = FakeDormCollaborationPort(DormPreviewFixtures.contentSnapshot)
        val viewModel = DormViewModel(port, FakeUtilityPort, "haut")
        advanceUntilIdle()
        val original = DormPreviewFixtures.contentSnapshot.ledgerEntries.first { it.amountFen == 1000L }

        viewModel.dispatch(DormUiAction.ReverseLedgerEntry(original.entryId))
        advanceUntilIdle()
        val amendInput = port.amendInputs.single().input
        assertEquals(-1000L, amendInput.amountFen)
        assertEquals(null, amendInput.note)
        assertEquals(DormSplitRuleType.SELECTED, amendInput.splitRule.type)
        assertEquals(
            listOf(DormPreviewFixtures.member1, DormPreviewFixtures.member2, DormPreviewFixtures.member3),
            amendInput.splitRule.participantMemberIds,
        )

        viewModel.dispatch(DormUiAction.RequestDutySwap(DormPreviewFixtures.contentSnapshot.dutyTasks.first().taskId, DormPreviewFixtures.member3))
        advanceUntilIdle()
        assertEquals(DormPreviewFixtures.member3, port.swapRequests.single().second)
    }

    private object FakeUtilityPort : DormUtilityStatusPort {
        override fun reminders(): Flow<List<DormUtilityReminder>> = flowOf(emptyList())
    }

    private class FakeDormCollaborationPort(
        var snapshot: DormSnapshot,
        private val loadError: DormCollaborationException? = null,
    ) : DormCollaborationPort {
        val settlementInputs = mutableListOf<DormSettlementInput>()
        val amendInputs = mutableListOf<TupleAmendInput>()
        val swapRequests = mutableListOf<Pair<String, String>>()
        val createLedgerInputs = mutableListOf<DormLedgerEntryInput>()

        override suspend fun loadSnapshot(schoolId: String, preferredGroupId: String?): DormSnapshot {
            loadError?.let { throw it }
            return snapshot
        }

        override suspend fun createDormGroup(schoolId: String, name: String, description: String?, idempotencyKey: String): DormGroupSummary = unsupported()
        override suspend fun createLedgerEntry(groupId: String, input: DormLedgerEntryInput, idempotencyKey: String): DormLedgerEntry {
            createLedgerInputs += input
            return snapshot.ledgerEntries.first { it.amountFen == 1000L }
        }

        override suspend fun amendLedgerEntry(groupId: String, entryId: String, reason: String, input: DormLedgerEntryInput, idempotencyKey: String): DormLedgerEntry {
            amendInputs += TupleAmendInput(groupId, entryId, input)
            return snapshot.ledgerEntries.first()
        }

        override suspend fun proposeSettlement(groupId: String, input: DormSettlementInput, idempotencyKey: String): DormSettlement {
            settlementInputs += input
            return snapshot.settlements.first()
        }

        override suspend fun confirmSettlement(settlementId: String, basisBalanceRevision: Long, idempotencyKey: String): DormSettlement = unsupported()
        override suspend fun cancelSettlement(settlementId: String, reason: String?, idempotencyKey: String): DormSettlement = unsupported()
        override suspend fun createDutyRota(groupId: String, input: DormDutyRotaInput, idempotencyKey: String): DormDutyRota = unsupported()
        override suspend fun completeDutyTask(taskId: String, note: String?, idempotencyKey: String): DormDutyTask = unsupported()
        override suspend fun confirmDutyTask(taskId: String, note: String?, idempotencyKey: String): DormDutyTask = unsupported()
        override suspend fun skipDutyTask(taskId: String, reason: String, idempotencyKey: String): DormDutyTask = unsupported()

        override suspend fun requestDutySwap(rotaId: String, taskId: String, type: String, targetMemberId: String, reason: String?, idempotencyKey: String): DormDutySwap {
            swapRequests += taskId to targetMemberId
            return snapshot.dutySwaps.first()
        }

        override suspend fun resolveDutySwap(swapId: String, action: String, note: String?, idempotencyKey: String): DormDutySwap = unsupported()
        override suspend fun createRepairTicket(groupId: String, input: DormRepairInput, idempotencyKey: String): DormRepairTicket = unsupported()
        override suspend fun transitionRepairStatus(repairId: String, toStatus: String, note: String?, assignedMemberId: String?, idempotencyKey: String): DormRepairTicket = unsupported()
        override suspend fun submitRepairReview(repairId: String, rating: Int, comment: String?, idempotencyKey: String) = Unit

        private fun <T> unsupported(): T = error("not used by this test")
    }

    private data class TupleAmendInput(val groupId: String, val entryId: String, val input: DormLedgerEntryInput)
}
