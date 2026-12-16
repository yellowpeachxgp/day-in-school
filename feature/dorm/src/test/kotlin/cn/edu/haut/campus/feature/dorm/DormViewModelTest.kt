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
import cn.edu.haut.campus.feature.dorm.state.DutyLeaveKey
import cn.edu.haut.campus.feature.dorm.state.LedgerEntryDraft
import kotlinx.coroutines.CompletableDeferred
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
    fun 两人预览后第三人加入只补读并保留草稿直到重新预览() = runTest {
        val sample = DormPreviewFixtures.contentSnapshot
        val pair = sample.members.take(2)
        val initial = sample.copy(members = pair)
        val delegate = FakeDormCollaborationPort(initial)
        val attempts = mutableListOf<DormLedgerEntryInput>()
        val keys = mutableListOf<String>()
        val port = object : DormCollaborationPort by delegate {
            override suspend fun createLedgerEntry(
                groupId: String, input: DormLedgerEntryInput, idempotencyKey: String,
            ): DormLedgerEntry {
                attempts += input
                keys += idempotencyKey
                if (attempts.size == 1) {
                    delegate.snapshot = sample
                    throw DormLedgerRosterChanged()
                }
                return sample.ledgerEntries.first()
            }
        }
        val vm = DormViewModel(port, FakeUtilityPort, "haut")
        advanceUntilIdle()
        val draft = LedgerEntryDraft(title = "公共洗衣液", amountYuan = "10.00", note = "保留备注")
        vm.dispatch(DormUiAction.UpdateLedgerDraft(draft))
        val two = pair.activeLedgerIds()
        assertEquals(two, vm.uiState.value.ledgerDraft.equalMemberIds)
        vm.dispatch(DormUiAction.SubmitLedgerEntry)
        advanceUntilIdle()
        val first = attempts.single()
        assertTrue(first.requireFullRoster)
        assertEquals(DormSplitRule(DormSplitRuleType.SELECTED, two), first.splitRule)
        assertEquals(listOf(500L, 500L), calculateDormShares(first.amountFen, first.splitRule, two).map { it.amountFen })
        val changed = vm.uiState.value
        assertEquals(ROSTER_REVIEW_NOTICE, changed.notice)
        assertEquals(3, changed.snapshot?.members?.size)
        assertEquals(two, changed.ledgerDraft.equalMemberIds)
        assertEquals(draft.note, changed.ledgerDraft.note)
        assertFalse(changed.actionInFlight)
        assertEquals(DormScreenStatus.CONTENT, changed.status)
        vm.dispatch(DormUiAction.UpdateLedgerDraft(changed.ledgerDraft.copy(title = "公共洗衣液 ")))
        vm.dispatch(DormUiAction.SubmitLedgerEntry)
        advanceUntilIdle()
        assertEquals(1, attempts.size)
        vm.dispatch(DormUiAction.ReviewEqualSplit)
        advanceUntilIdle()
        assertEquals(1, attempts.size)
        val three = sample.members.activeLedgerIds()
        assertEquals(three, vm.uiState.value.ledgerDraft.equalMemberIds)
        vm.dispatch(DormUiAction.SubmitLedgerEntry)
        advanceUntilIdle()
        assertEquals(2, attempts.size)
        assertEquals(three, attempts.last().splitRule.participantMemberIds)
        assertEquals(listOf(334L, 333L, 333L),
            calculateDormShares(first.amountFen, attempts.last().splitRule, three).map { it.amountFen })
        assertEquals(first.occurredAt, attempts.last().occurredAt)
        assertEquals(2, keys.distinct().size)
    }

    @Test
    fun 本机已刷新名单时提交旧等额预览不会调用记账端口() = runTest {
        val sample = DormPreviewFixtures.contentSnapshot
        val port = FakeDormCollaborationPort(sample.copy(members = sample.members.take(2)))
        val vm = DormViewModel(port, FakeUtilityPort, "haut")
        advanceUntilIdle()
        vm.dispatch(DormUiAction.UpdateLedgerDraft(LedgerEntryDraft(title = "公共洗衣液", amountYuan = "10")))
        port.snapshot = sample
        vm.dispatch(DormUiAction.Refresh)
        advanceUntilIdle()
        vm.dispatch(DormUiAction.SubmitLedgerEntry)
        advanceUntilIdle()
        assertTrue(port.createLedgerInputs.isEmpty())
        assertEquals(ROSTER_REVIEW_NOTICE, vm.uiState.value.notice)
        assertEquals(2, vm.uiState.value.ledgerDraft.equalMemberIds.size)
    }

    @Test
    fun 回执丢失后加人不能重算或清空原草稿且重进仍需核账() = runTest {
        val sample = DormPreviewFixtures.contentSnapshot
        val initial = sample.copy(members = sample.members.take(2))
        val delegate = FakeDormCollaborationPort(initial)
        val journals = inMemoryLedgerJournals()
        val port = object : DormCollaborationPort by delegate {
            override suspend fun createLedgerEntry(
                groupId: String, input: DormLedgerEntryInput, idempotencyKey: String,
            ): DormLedgerEntry {
                delegate.createLedgerEntry(groupId, input, idempotencyKey)
                throw DormCollaborationException(DormErrorKind.NETWORK, "回执丢失")
            }
        }
        fun open() = DormViewModel(port, FakeUtilityPort, "haut", ledgerJournal = journals)
        val vm = open()
        advanceUntilIdle()
        val draft = LedgerEntryDraft(title = "洗衣液", amountYuan = "10")
        vm.dispatch(DormUiAction.UpdateLedgerDraft(draft))
        vm.dispatch(DormUiAction.SubmitLedgerEntry)
        advanceUntilIdle()
        val frozen = vm.uiState.value.ledgerDraft
        val id = checkNotNull(vm.uiState.value.ledgerReviewId)
        delegate.snapshot = sample
        vm.dispatch(DormUiAction.Refresh)
        advanceUntilIdle()
        vm.dispatch(DormUiAction.ReviewEqualSplit)
        vm.dispatch(DormUiAction.UpdateLedgerDraft(LedgerEntryDraft()))
        vm.dispatch(DormUiAction.UpdateLedgerDraft(draft.copy(splitType = DormSplitRuleType.SELECTED)))
        vm.dispatch(DormUiAction.SubmitLedgerEntry)
        advanceUntilIdle()
        assertEquals(frozen, vm.uiState.value.ledgerDraft)
        assertEquals(id, vm.uiState.value.ledgerReviewId)
        assertEquals(LEDGER_UNKNOWN_NOTICE, vm.uiState.value.notice)

        val reopened = open()
        advanceUntilIdle()
        assertEquals(id, reopened.uiState.value.ledgerReviewId)
        assertEquals(LedgerEntryDraft(), reopened.uiState.value.ledgerDraft)
        reopened.dispatch(DormUiAction.UpdateLedgerDraft(draft))
        reopened.dispatch(DormUiAction.SubmitLedgerEntry)
        reopened.dispatch(DormUiAction.FinishLedgerReview(java.util.UUID.randomUUID()))
        advanceUntilIdle()
        assertEquals(id, reopened.uiState.value.ledgerReviewId)
        reopened.dispatch(DormUiAction.FinishLedgerReview(id))
        advanceUntilIdle()
        assertEquals(null, reopened.uiState.value.ledgerReviewId)
        assertEquals(LedgerEntryDraft(), reopened.uiState.value.ledgerDraft)
        assertEquals(1, delegate.createLedgerInputs.size)
    }

    @Test
    fun 结果未知重试遇到名单预检失败仍保留原编号直至原请求成功() = runTest {
        val sample = DormPreviewFixtures.contentSnapshot
        val delegate = FakeDormCollaborationPort(sample)
        val keys = mutableListOf<String>()
        val inputs = mutableListOf<DormLedgerEntryInput>()
        val port = object : DormCollaborationPort by delegate {
            override suspend fun createLedgerEntry(
                groupId: String, input: DormLedgerEntryInput, idempotencyKey: String,
            ): DormLedgerEntry {
                keys += idempotencyKey
                inputs += input
                when (keys.size) {
                    1 -> throw DormCollaborationException(DormErrorKind.CONTRACT, "回执不完整")
                    2 -> {
                        delegate.snapshot = sample.copy(members = sample.members.take(2))
                        throw DormLedgerRosterChanged()
                    }
                }
                return sample.ledgerEntries.first()
            }
        }
        val vm = DormViewModel(port, FakeUtilityPort, "haut")
        advanceUntilIdle()
        vm.dispatch(DormUiAction.UpdateLedgerDraft(LedgerEntryDraft(title = "垃圾袋", amountYuan = "10")))
        vm.dispatch(DormUiAction.SubmitLedgerEntry)
        advanceUntilIdle()
        val id = checkNotNull(vm.uiState.value.ledgerReviewId)
        vm.dispatch(DormUiAction.Refresh)
        advanceUntilIdle()
        vm.dispatch(DormUiAction.SubmitLedgerEntry)
        advanceUntilIdle()
        assertEquals(id, vm.uiState.value.ledgerReviewId)
        assertEquals(LEDGER_UNKNOWN_NOTICE, vm.uiState.value.notice)
        vm.dispatch(DormUiAction.ReviewEqualSplit)
        assertEquals(sample.members.activeLedgerIds(), vm.uiState.value.ledgerDraft.equalMemberIds)
        delegate.snapshot = sample
        vm.dispatch(DormUiAction.Refresh)
        advanceUntilIdle()
        vm.dispatch(DormUiAction.SubmitLedgerEntry)
        advanceUntilIdle()
        assertEquals(3, keys.size)
        assertEquals(1, keys.distinct().size)
        assertEquals(1, inputs.distinct().size)
        assertEquals(null, vm.uiState.value.ledgerReviewId)
    }

    @Test
    fun 同群两个页面竞争提交和在途重复点击只发一笔() = runTest {
        val delegate = FakeDormCollaborationPort(DormPreviewFixtures.contentSnapshot)
        val gate = CompletableDeferred<Unit>()
        val journals = inMemoryLedgerJournals()
        val port = object : DormCollaborationPort by delegate {
            override suspend fun createLedgerEntry(
                groupId: String, input: DormLedgerEntryInput, idempotencyKey: String,
            ): DormLedgerEntry {
                val result = delegate.createLedgerEntry(groupId, input, idempotencyKey)
                gate.await()
                return result
            }
        }
        val pages = List(2) { DormViewModel(port, FakeUtilityPort, "haut", ledgerJournal = journals) }
        advanceUntilIdle()
        val draft = LedgerEntryDraft(title = "洗衣液", amountYuan = "10")
        for (vm in pages) {
            vm.dispatch(DormUiAction.UpdateLedgerDraft(draft))
            vm.dispatch(DormUiAction.SubmitLedgerEntry)
            vm.dispatch(DormUiAction.SubmitLedgerEntry)
            vm.dispatch(DormUiAction.UpdateLedgerDraft(draft.copy(amountYuan = "20")))
        }
        advanceUntilIdle()
        val first = pages.first()
        assertTrue(first.uiState.value.actionInFlight)
        assertEquals("10", first.uiState.value.ledgerDraft.amountYuan)
        val id = checkNotNull(first.uiState.value.ledgerReviewId)
        first.dispatch(DormUiAction.FinishLedgerReview(id))
        val other = pages.last()
        other.dispatch(DormUiAction.Refresh)
        advanceUntilIdle()
        assertEquals(id, other.uiState.value.ledgerReviewId)
        other.dispatch(DormUiAction.FinishLedgerReview(id))
        advanceUntilIdle()
        assertEquals(id, journals(null, DormPreviewFixtures.groupId).pending())
        gate.complete(Unit)
        advanceUntilIdle()
        assertEquals(1, delegate.createLedgerInputs.size)
        assertFalse(first.uiState.value.actionInFlight)
        assertEquals(null, first.uiState.value.ledgerReviewId)
    }

    @Test
    fun 核账记录读取失败仍可查看账本但不能当成无待核对记录提交() = runTest {
        val sample = DormPreviewFixtures.contentSnapshot
        val port = FakeDormCollaborationPort(sample)
        val vm = DormViewModel(port, FakeUtilityPort, "haut", ledgerJournal = { _, _ ->
            DormLedgerJournal { _, _ -> error("资料库暂不可用") }
        })
        advanceUntilIdle()
        assertTrue(vm.uiState.value.ledgerReviewUnavailable)
        assertEquals(sample.ledgerEntries, vm.uiState.value.snapshot?.ledgerEntries)
        vm.dispatch(DormUiAction.UpdateLedgerDraft(LedgerEntryDraft(title = "洗衣液", amountYuan = "10")))
        vm.dispatch(DormUiAction.SubmitLedgerEntry)
        advanceUntilIdle()
        assertTrue(port.createLedgerInputs.isEmpty())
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

        fun checkRequest(action: DormUiAction, path: String, expected: String = "{}", edit: DormUiAction? = null) {
            requests.clear()
            val viewModel = DormViewModel(port, FakeUtilityPort, "haut")
            advanceUntilIdle()
            edit?.let(viewModel::dispatch)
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
        val leaveKey = DutyLeaveKey(DormPreviewFixtures.groupId, task.taskId)
        checkRequest(
            DormUiAction.SkipDutyTask(leaveKey),
            "/duty-tasks/${task.taskId}/skip",
            """{"skip_reason":"请假且暂无 accepted 代值"}""",
            edit = DormUiAction.UpdateLeaveReason(leaveKey, "请假且暂无 accepted 代值"),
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

        val key = DutyLeaveKey(DormPreviewFixtures.groupId, port.snapshot.dutyTasks.single().taskId)
        assertTrue(viewModel.uiState.value.leaveReasons.isEmpty())
        viewModel.dispatch(DormUiAction.UpdateLeaveReason(key, " "))
        viewModel.dispatch(DormUiAction.SkipDutyTask(key))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(DormScreenStatus.CONTENT, state.status)
        assertTrue(port.skips.isEmpty())
        assertEquals(" ", state.leaveReasons[key])
        assertEquals("请填写请假原因，最多 240 字", state.notice)
    }

    @Test
    fun leaveDraftBelongsToOneGroupAndTaskAndOnlySubmittedDraftClears() = runTest {
        val source = DormPreviewFixtures.contentSnapshot
        val task = source.dutyTasks.single()
        val other = source.groups.single().copy(groupId = "second-group")
        val port = FakeDormCollaborationPort(
            source.copy(groups = source.groups + other, dutyTasks = listOf(task, task.copy(taskId = "second-task"))),
        )
        val first = DutyLeaveKey(DormPreviewFixtures.groupId, task.taskId)
        val second = first.copy(taskId = "second-task")
        val otherGroup = first.copy(groupId = other.groupId)
        val vm = DormViewModel(port, FakeUtilityPort, "haut")
        advanceUntilIdle()
        vm.dispatch(DormUiAction.UpdateLeaveReason(first, "  校外实习  "))
        vm.dispatch(DormUiAction.SkipDutyTask(second))
        advanceUntilIdle()
        assertTrue(port.skips.isEmpty())
        vm.dispatch(DormUiAction.UpdateLeaveReason(second, "课程冲突"))

        port.snapshot = port.snapshot.copy(selectedGroupId = other.groupId)
        vm.dispatch(DormUiAction.SelectGroup(other.groupId))
        advanceUntilIdle()
        vm.dispatch(DormUiAction.SkipDutyTask(otherGroup))
        vm.dispatch(DormUiAction.UpdateLeaveReason(first, "切换前的迟到输入"))
        vm.dispatch(DormUiAction.SkipDutyTask(first))
        advanceUntilIdle()
        assertTrue(port.skips.isEmpty())
        vm.dispatch(DormUiAction.UpdateLeaveReason(otherGroup, "另一群的草稿"))

        port.snapshot = port.snapshot.copy(selectedGroupId = first.groupId)
        vm.dispatch(DormUiAction.SelectGroup(first.groupId))
        advanceUntilIdle()
        vm.dispatch(DormUiAction.SkipDutyTask(first))
        advanceUntilIdle()
        assertEquals(listOf(task.taskId to "校外实习"), port.skips)
        assertEquals(mapOf(second to "课程冲突", otherGroup to "另一群的草稿"), vm.uiState.value.leaveReasons)

        port.snapshot = DormSnapshot(groups = listOf(other), selectedGroupId = other.groupId)
        vm.onGroupLeft(first.groupId)
        advanceUntilIdle()
        assertEquals(mapOf(otherGroup to "另一群的草稿"), vm.uiState.value.leaveReasons)
    }

    @Test
    fun aDifferentTaskReceiptDoesNotClearTheDraft() = runTest {
        val source = DormPreviewFixtures.contentSnapshot
        val key = DutyLeaveKey(DormPreviewFixtures.groupId, source.dutyTasks.single().taskId)
        val port = object : DormCollaborationPort by FakeDormCollaborationPort(source) {
            override suspend fun skipDutyTask(taskId: String, reason: String, idempotencyKey: String) =
                source.dutyTasks.single().copy(taskId = "different", status = DormDutyTaskStatus.SKIPPED)
        }
        val vm = DormViewModel(port, FakeUtilityPort, "haut")
        advanceUntilIdle()
        vm.dispatch(DormUiAction.UpdateLeaveReason(key, "实习"))
        vm.dispatch(DormUiAction.SkipDutyTask(key))
        advanceUntilIdle()
        assertEquals(DormScreenStatus.ERROR_NON_RETRYABLE, vm.uiState.value.status)
        assertEquals("实习", vm.uiState.value.leaveReasons[key])
    }

    @Test
    fun failedLeaveRetainsInputAndLateSuccessKeepsNewEdits() = runTest {
        val port = FakeDormCollaborationPort(DormPreviewFixtures.contentSnapshot)
        val key = DutyLeaveKey(DormPreviewFixtures.groupId, port.snapshot.dutyTasks.single().taskId)
        val vm = DormViewModel(port, FakeUtilityPort, "haut")
        advanceUntilIdle()
        port.skipFailure = DormCollaborationException(DormErrorKind.NETWORK, "连接中断", retryable = true)
        vm.dispatch(DormUiAction.UpdateLeaveReason(key, "外出"))
        vm.dispatch(DormUiAction.SkipDutyTask(key))
        advanceUntilIdle()
        assertEquals(DormScreenStatus.OFFLINE, vm.uiState.value.status)
        assertEquals("外出", vm.uiState.value.leaveReasons[key])

        port.skipFailure = null
        vm.dispatch(DormUiAction.Refresh)
        advanceUntilIdle()
        vm.dispatch(DormUiAction.SkipDutyTask(key))
        assertTrue(vm.uiState.value.actionInFlight)
        vm.dispatch(DormUiAction.UpdateLeaveReason(key, "新的安排"))
        advanceUntilIdle()
        assertEquals(listOf(key.taskId to "外出", key.taskId to "外出"), port.skips)
        assertEquals("新的安排", vm.uiState.value.leaveReasons[key])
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

    @Test
    fun 切群立即清空明细和业务草稿且认证失败不保留旧缓存() = runTest {
        val original = DormPreviewFixtures.contentSnapshot
        val next = original.groups.single().copy(groupId = "new-group")
        val port = FakeDormCollaborationPort(original.copy(groups = original.groups + next))
        val vm = DormViewModel(port, FakeUtilityPort, "haut")
        advanceUntilIdle()
        vm.dispatch(DormUiAction.UpdateLedgerDraft(LedgerEntryDraft(title = "旧群")))
        port.loadError = DormCollaborationException(DormErrorKind.AUTHENTICATION_REQUIRED, "登录失效")
        vm.dispatch(DormUiAction.SelectGroup(next.groupId))
        assertTrue(vm.uiState.value.snapshot?.ledgerEntries.orEmpty().isEmpty())
        assertTrue(vm.uiState.value.ledgerDraft.title.isEmpty())
        advanceUntilIdle()
        assertEquals(DormScreenStatus.NEEDS_LOGIN, vm.uiState.value.status)
        assertEquals(null, vm.uiState.value.snapshot)
        assertEquals(next.groupId, vm.requestedGroupId)
    }

    @Test
    fun 报修提交结果未知保留账本和草稿且重试沿用原键() = runTest {
        val sample = DormPreviewFixtures.contentSnapshot
        val keys = mutableListOf<String>()
        val port = object : DormCollaborationPort by FakeDormCollaborationPort(sample) {
            override suspend fun createRepairTicket(
                groupId: String, input: DormRepairInput, idempotencyKey: String,
            ): DormRepairTicket {
                keys += idempotencyKey
                if (keys.size == 1) throw DormCollaborationException(DormErrorKind.NETWORK, "合成断网")
                return sample.repairs.single().copy(title = input.title, locationText = input.locationText)
            }
        }
        val vm = DormViewModel(port, FakeUtilityPort, "haut")
        advanceUntilIdle()
        val draft = cn.edu.haut.campus.feature.dorm.state.RepairDraft(title = "漏水", locationText = "洗手池", description = "接头漏水")
        vm.dispatch(DormUiAction.UpdateRepairDraft(draft))
        vm.dispatch(DormUiAction.SubmitRepairTicket)
        advanceUntilIdle()
        assertEquals(DormScreenStatus.CONTENT, vm.uiState.value.status)
        assertEquals(sample.ledgerEntries, vm.uiState.value.snapshot?.ledgerEntries)
        assertEquals(draft, vm.uiState.value.repairDraft)
        vm.dispatch(DormUiAction.SubmitRepairTicket)
        advanceUntilIdle()
        assertEquals(2, keys.size)
        assertEquals(keys.first(), keys.last())
        assertEquals("", vm.uiState.value.repairDraft.title)
    }

    @Test
    fun 离群后不静默删减指定人且过期结算不能确认() = runTest {
        val sample = DormPreviewFixtures.contentSnapshot
        val port = FakeDormCollaborationPort(sample.copy(
            members = sample.members.dropLast(1),
            balances = checkNotNull(sample.balances).copy(balanceRevision = 8),
        ))
        val vm = DormViewModel(port, FakeUtilityPort, "haut")
        advanceUntilIdle()
        val draft = LedgerEntryDraft(
            title = "公共用品", amountYuan = "10.00", splitType = DormSplitRuleType.SELECTED,
            selectedParticipantIds = sample.members.map { it.memberId }.toSet(),
        )
        vm.dispatch(DormUiAction.UpdateLedgerDraft(draft))
        vm.dispatch(DormUiAction.SubmitLedgerEntry)
        advanceUntilIdle()
        assertTrue(port.createLedgerInputs.isEmpty())
        vm.dispatch(DormUiAction.ConfirmSettlement(sample.settlements.single().settlementId))
        advanceUntilIdle()
        assertTrue(vm.uiState.value.notice.orEmpty().contains("账目已变化"))
    }

    private class FakeDormCollaborationPort(
        var snapshot: DormSnapshot,
        var loadError: DormCollaborationException? = null,
    ) : DormCollaborationPort {
        val settlementInputs = mutableListOf<DormSettlementInput>()
        val amendInputs = mutableListOf<TupleAmendInput>()
        val swapRequests = mutableListOf<Pair<String, String>>()
        val createLedgerInputs = mutableListOf<DormLedgerEntryInput>()
        val skips = mutableListOf<Pair<String, String>>()
        var skipFailure: DormCollaborationException? = null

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
        override suspend fun skipDutyTask(taskId: String, reason: String, idempotencyKey: String): DormDutyTask {
            skips += taskId to reason
            skipFailure?.let { throw it }
            return snapshot.dutyTasks.single { it.taskId == taskId }.copy(status = DormDutyTaskStatus.SKIPPED, skipReason = reason)
        }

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
