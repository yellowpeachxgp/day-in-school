package cn.edu.haut.campus.feature.teamtime

import cn.edu.haut.campus.core.community.CommunityClient
import cn.edu.haut.campus.core.community.CommunityError
import cn.edu.haut.campus.core.community.CommunityErrorKind
import cn.edu.haut.campus.core.community.CommunityFeatureGate
import cn.edu.haut.campus.core.community.CommunityHttpRequest
import cn.edu.haut.campus.core.community.CommunityHttpResponse
import cn.edu.haut.campus.core.community.CommunityResult
import cn.edu.haut.campus.core.community.CommunitySessionSnapshot
import cn.edu.haut.campus.core.community.CommunityTransport
import cn.edu.haut.campus.core.timeline.FreeSlot
import cn.edu.haut.campus.core.timeline.SlotConstraints
import cn.edu.haut.campus.core.timeline.TimelineEvent
import cn.edu.haut.campus.core.timeline.TimelineFilter
import cn.edu.haut.campus.core.timeline.TimelineService
import java.time.Duration
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.SnapshotCompleteness
import cn.edu.haut.campus.core.model.Staleness
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.timeline.BusyBlock
import cn.edu.haut.campus.core.timeline.BusyLevel
import cn.edu.haut.campus.core.timeline.TimeWindow
import cn.edu.haut.campus.feature.teamtime.state.TeamTimeRange
import cn.edu.haut.campus.feature.teamtime.state.TeamTimeStatus
import cn.edu.haut.campus.feature.teamtime.state.TeamTimeUiAction
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TeamTimeViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val zone: ZoneId = ZoneOffset.UTC
    private val scope = SchoolAccountScope(
        schoolId = SchoolId("haut"),
        accountId = AccountId("acct-teamtime-test"),
        profileId = ProfileId("prof-teamtime-test"),
        campusId = CampusId("lianhuajie"),
    )
    private val clock: Clock = Clock.fixed(Instant.parse("2026-11-28T12:00:00Z"), ZoneOffset.UTC)

    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialLoadShowsGroupsMemberCountsAndPersonalBusyCountWithoutRawBlocks() = runTest {
        val fake = FakeTeamTimeRepository()
        val viewModel = TeamTimeViewModel(repositoryFactory = { fake }, clock = clock)

        advanceUntilIdle()
        val state = viewModel.uiState.value

        assertEquals(TeamTimeStatus.CONTENT, state.status)
        assertEquals("group-a", state.selectedGroupId)
        assertEquals(2, state.activeMemberCount)
        assertEquals(1, state.sharingMemberCount)
        assertEquals(2, state.localBusyBlockCount)
        assertTrue(state.queryWindowLabel.isNotBlank())
    }

    @Test
    fun leavingSelectedGroupClearsOnlyItsProjection() = runTest {
        val fake = FakeTeamTimeRepository()
        val other = fake.currentGroups.single().copy(groupId = "group-other", name = "另一个群组")
        fake.currentGroups = fake.currentGroups + other
        val viewModel = TeamTimeViewModel(repositoryFactory = { fake }, clock = clock)
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.share.shared)

        fake.currentGroups = listOf(other)
        viewModel.onGroupLeft("group-a")
        val cleared = viewModel.uiState.value
        assertEquals(null, cleared.selectedGroupId)
        assertEquals(listOf("group-other"), cleared.groups.map { it.id })
        assertFalse(cleared.share.shared)
        assertTrue(cleared.candidates.isEmpty())
        assertEquals(2, cleared.localBusyBlockCount)
        advanceUntilIdle()
        assertEquals("group-other", viewModel.uiState.value.selectedGroupId)
    }

    @Test
    fun notEnabledRendersUnsupportedHonestState() = runTest {
        val fake = FakeTeamTimeRepository().apply { listGroupsNotEnabled = true }
        val viewModel = TeamTimeViewModel(repositoryFactory = { fake }, clock = clock)

        advanceUntilIdle()
        val state = viewModel.uiState.value

        assertEquals(TeamTimeStatus.UNSUPPORTED, state.status)
        assertEquals("社区协作能力尚未启用；组队找时间不可用", state.errorMessage)
        assertTrue(state.groups.isEmpty())
    }

    @Test
    fun legacyCloud404RouteNotFoundAnd501RenderChineseUnsupportedWithoutEnglishLeak() = runTest {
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
        val emptyTimeline = object : TimelineService {
            override fun observe(scope: SchoolAccountScope, window: TimeWindow, filter: TimelineFilter): Flow<List<TimelineEvent>> = flowOf(emptyList())
            override suspend fun busyBlocks(scope: SchoolAccountScope, window: TimeWindow, granularity: Duration): List<BusyBlock> = emptyList()
            override suspend fun freeSlots(scope: SchoolAccountScope, window: TimeWindow, minLength: Duration, constraints: SlotConstraints): List<FreeSlot> = emptyList()
        }
        for (response in responses) {
            val client = CommunityClient(
                baseUrl = "https://cloud.example.test",
                scope = scope,
                sessionSnapshotProvider = { CommunitySessionSnapshot("synthetic-token", null) },
                featureGate = CommunityFeatureGate.ENABLED,
                transport = object : CommunityTransport {
                    override suspend fun execute(request: CommunityHttpRequest): CommunityHttpResponse = response
                },
                clock = clock,
            )
            val repository = CommunityTeamTimeRepository(
                client = client,
                cloudUserIdProvider = { "cloud-a" },
                timelineService = emptyTimeline,
                personalEventStore = null,
                readPersonalEvent = { null },
                scope = scope,
                zone = zone,
                clock = clock,
            )
            val viewModel = TeamTimeViewModel(repositoryFactory = { repository }, clock = clock)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertEquals(TeamTimeStatus.UNSUPPORTED, state.status)
            assertEquals("社区协作能力尚未启用；组队找时间不可用", state.errorMessage)
            assertFalse(state.errorMessage.orEmpty().contains("Route not found"))
        }
    }

    @Test
    fun explicitShareTtlEndsAtQueryWindowEndAndUsesThirtyMinuteBusyBlocks() = runTest {
        val fake = FakeTeamTimeRepository()
        val viewModel = TeamTimeViewModel(repositoryFactory = { fake }, clock = clock)
        advanceUntilIdle()

        viewModel.dispatch(TeamTimeUiAction.ShareBusyBlocksClicked)
        advanceUntilIdle()
        val state = viewModel.uiState.value

        assertEquals(7 * 24 * 3600 + 1800, fake.lastShareTtlSeconds)
        assertEquals(fake.lastShareWindowEnd?.epochSecond?.minus(clock.instant().epochSecond)?.toInt(), fake.lastShareTtlSeconds)
        assertEquals(2, fake.lastSharedBlocks.size)
        assertTrue(fake.lastSharedBlocks.all { (it.end.epochSecond - it.start.epochSecond) % 1800L == 0L })
        assertTrue(state.share.shared)
        assertTrue(state.notice?.contains("未上传课程标题") == true)
    }

    @Test
    fun expiredShareAppearsAsUnknownAndIsNotProjectedShared() = runTest {
        val fake = FakeTeamTimeRepository()
        val viewModel = TeamTimeViewModel(repositoryFactory = { fake }, clock = clock)
        advanceUntilIdle()
        assertTrue("初始成员共享级别未过期时是共享投影", viewModel.uiState.value.share.shared)

        viewModel.dispatch(TeamTimeUiAction.QueryAvailabilityClicked)
        advanceUntilIdle()
        val state = viewModel.uiState.value

        assertFalse("云端把过期/不足共享标成 UNKNOWN 后不得继续投影为已共享", state.share.shared)
        assertEquals("未共享或已过期", state.share.statusLabel)
        assertTrue(state.share.detailLabel.contains("暂不计入可参加人数"))
    }

    @Test
    fun expiredShareSummaryNeverProjectsAsShared() = runTest {
        val fake = FakeTeamTimeRepository().apply {
            shareExpiresAt = clock.instant().minusSeconds(1)
        }
        val viewModel = TeamTimeViewModel(repositoryFactory = { fake }, clock = clock)
        advanceUntilIdle()

        viewModel.dispatch(TeamTimeUiAction.ShareBusyBlocksClicked)
        advanceUntilIdle()
        val state = viewModel.uiState.value

        assertFalse(state.share.shared)
        assertEquals("共享已过期", state.share.statusLabel)
        assertTrue(state.share.detailLabel.contains("暂不计入可参加人数"))
    }

    @Test
    fun querySelectionAndCreatePollRequireExplicitUserActions() = runTest {
        val fake = FakeTeamTimeRepository()
        val viewModel = TeamTimeViewModel(repositoryFactory = { fake }, clock = clock)
        advanceUntilIdle()

        viewModel.dispatch(TeamTimeUiAction.QueryAvailabilityClicked)
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.candidates.size)
        assertTrue(viewModel.uiState.value.candidates.any { it.unknownLabel?.contains("未知") == true })
        assertTrue(viewModel.uiState.value.candidates.none { it.selected })

        viewModel.dispatch(TeamTimeUiAction.CandidateToggled(fake.candidates[0].key))
        viewModel.dispatch(TeamTimeUiAction.CandidateToggled(fake.candidates[1].key))
        viewModel.dispatch(TeamTimeUiAction.PollTitleChanged("期末复习碰头"))
        viewModel.dispatch(TeamTimeUiAction.CreatePollClicked)
        advanceUntilIdle()

        val poll = viewModel.uiState.value.poll
        assertNotNull(poll)
        assertEquals("期末复习碰头", poll?.title)
        assertEquals(TeamTimePollStatus.OPEN, poll?.status)
        assertEquals(2, fake.createdPollCandidates)
    }

    @Test
    fun nextWeekFiveOfSixForTwoHoursRechecksWithdrawalsBeforeCreation() = runTest {
        val fake = FakeTeamTimeRepository()
        fake.memberList = fake.memberList + (3..6).map {
            TeamTimeMember("member-$it", "group-a", "cloud-$it", null, "MEMBER", "BUSY_BLOCKS_30MIN", "ACTIVE")
        }
        fake.candidates = (0..8).map { index ->
            val start = Instant.parse("2026-12-01T10:00:00Z").plusSeconds(index * 1800L)
            TeamTimeCandidate(
                start, start.plusSeconds(7200), 5, 0, 1, 6,
                fake.memberList.map {
                    val status = if (it.sharesBusyBlocks) TeamTimeAvailabilityStatus.AVAILABLE else TeamTimeAvailabilityStatus.UNKNOWN
                    TeamTimeMemberAvailability(it.memberId, status, it.sharingLevel)
                },
            )
        }
        val model = TeamTimeViewModel({ fake }, clock)
        advanceUntilIdle()
        model.dispatch(TeamTimeUiAction.RangeSelected(TeamTimeRange.NEXT_WEEK))
        advanceUntilIdle()
        assertTrue(fake.lastSharedBlocks.isEmpty())
        model.dispatch(TeamTimeUiAction.DurationSelected(120))
        model.dispatch(TeamTimeUiAction.MinAttendeesChanged(7))
        assertEquals(6, model.uiState.value.minAttendees)
        model.dispatch(TeamTimeUiAction.MinAttendeesChanged(5))
        model.dispatch(TeamTimeUiAction.QueryAvailabilityClicked)
        advanceUntilIdle()
        assertEquals(Instant.parse("2026-11-30T00:00:00Z"), fake.lastQueryWindow?.start)
        assertEquals(Instant.parse("2026-12-07T00:00:00Z"), fake.lastQueryWindow?.end)
        assertEquals(120, fake.lastQueryDuration)
        assertEquals(5, fake.lastQueryMinimum)
        assertEquals(2, model.uiState.value.pageCount)
        assertTrue(model.uiState.value.visibleCandidates.all { it.quorumLabel.contains("5/6") })
        model.dispatch(TeamTimeUiAction.CandidateToggled(fake.candidates.first().key))
        model.dispatch(TeamTimeUiAction.CandidatePageChanged(1))
        val last = model.uiState.value.visibleCandidates.single()
        model.dispatch(TeamTimeUiAction.CandidateToggled(last.key))
        model.dispatch(TeamTimeUiAction.PollTitleChanged("课程项目讨论"))
        assertTrue(model.uiState.value.canCreatePoll)

        // 另一位成员撤回，当前只有四人共享，原查询的两项都不再满足。
        fake.candidates = emptyList()
        model.dispatch(TeamTimeUiAction.CreatePollClicked)
        advanceUntilIdle()
        assertEquals(0, fake.createdPollCandidates)
        assertEquals(2, fake.queryCount)
        assertTrue(model.uiState.value.candidates.isEmpty())
        assertTrue(model.uiState.value.notice.orEmpty().contains("重新查询"))
    }

    @Test
    fun uncertainWithdrawalChecksCurrentMemberWithoutRepeatingDelete() = runTest {
        val fake = FakeTeamTimeRepository().apply { loseWithdrawalReceipt = true }
        val model = TeamTimeViewModel({ fake }, clock)
        advanceUntilIdle()
        assertTrue(model.uiState.value.share.shared)
        model.dispatch(TeamTimeUiAction.WithdrawSharingClicked)
        advanceUntilIdle()
        assertFalse(model.uiState.value.share.shared)
        assertFalse(model.uiState.value.share.canWithdraw)
        assertTrue(model.uiState.value.notice.orEmpty().contains("已核对"))
        assertEquals(1, fake.withdrawals)
    }

    @Test
    fun withdrawalInvalidatesSelectedCandidatesEvenIfMemberReadLags() = runTest {
        val fake = FakeTeamTimeRepository()
        fake.candidates = fake.candidates.map { it.copy(memberResults = emptyList()) }
        val model = TeamTimeViewModel({ fake }, clock)
        advanceUntilIdle()
        model.dispatch(TeamTimeUiAction.QueryAvailabilityClicked)
        advanceUntilIdle()
        model.dispatch(TeamTimeUiAction.PollTitleChanged("复习碰头"))
        fake.candidates.forEach { model.dispatch(TeamTimeUiAction.CandidateToggled(it.key)) }
        assertTrue(model.uiState.value.canCreatePoll)
        model.dispatch(TeamTimeUiAction.WithdrawSharingClicked)
        model.dispatch(TeamTimeUiAction.WithdrawSharingClicked)
        advanceUntilIdle()
        val state = model.uiState.value
        assertEquals(1, fake.withdrawals)
        assertFalse(state.share.shared)
        assertEquals(0, state.sharingMemberCount)
        assertTrue(state.candidates.isEmpty())
        assertFalse(state.canCreatePoll)
        assertTrue(state.share.detailLabel.contains("未知"))
        model.dispatch(TeamTimeUiAction.CreatePollClicked)
        advanceUntilIdle()
        assertEquals(0, fake.createdPollCandidates)
    }

    private inner class FakeTeamTimeRepository : TeamTimeRepository {
        override val scope: SchoolAccountScope = this@TeamTimeViewModelTest.scope
        override val zone: ZoneId = this@TeamTimeViewModelTest.zone
        private val group = TeamTimeGroup(
            groupId = "group-a",
            schoolId = "haut",
            type = "study",
            name = "期末互助小组",
            status = "ACTIVE",
            memberCount = 2,
            myRole = "OWNER",
        )
        var memberList = listOf(
            TeamTimeMember("member-a", "group-a", "cloud-a", "我", "OWNER", "BUSY_BLOCKS_30MIN", "ACTIVE"),
            TeamTimeMember("member-b", "group-a", "cloud-b", "同学", "MEMBER", "NONE", "ACTIVE"),
        )
        private val busy = listOf(
            BusyBlock(Instant.parse("2026-12-01T10:00:00Z"), Instant.parse("2026-12-01T10:30:00Z"), BusyLevel.BUSY),
            BusyBlock(Instant.parse("2026-12-02T12:00:00Z"), Instant.parse("2026-12-02T13:00:00Z"), BusyLevel.BUSY),
        )
        var candidates = listOf(
            TeamTimeCandidate(
                startAt = Instant.parse("2026-12-01T14:00:00Z"),
                endAt = Instant.parse("2026-12-01T15:00:00Z"),
                availableMemberCount = 2,
                busyMemberCount = 0,
                unknownMemberCount = 0,
                totalMemberCount = 2,
                memberResults = emptyList(),
            ),
            TeamTimeCandidate(
                startAt = Instant.parse("2026-12-02T14:00:00Z"),
                endAt = Instant.parse("2026-12-02T15:00:00Z"),
                availableMemberCount = 1,
                busyMemberCount = 0,
                unknownMemberCount = 1,
                totalMemberCount = 2,
                memberResults = listOf(
                    TeamTimeMemberAvailability(
                        memberId = "member-a",
                        status = TeamTimeAvailabilityStatus.UNKNOWN,
                        sharingLevel = "BUSY_BLOCKS_30MIN",
                    ),
                ),
            ),
        )
        var lastShareTtlSeconds: Int? = null
        var lastShareWindowEnd: Instant? = null
        var shareExpiresAt: Instant = Instant.parse("2026-12-08T12:30:00Z")
        var lastSharedBlocks: List<BusyBlock> = emptyList()
        var queryCount = 0
        var withdrawals = 0
        var loseWithdrawalReceipt = false
        var lastQueryWindow: TimeWindow? = null
        var lastQueryDuration = 0
        var lastQueryMinimum = 0
        var createdPollCandidates: Int = 0
        var listGroupsNotEnabled: Boolean = false
        var currentGroups = listOf(group)
        private var createdPoll: TeamTimePoll? = null

        override suspend fun currentCloudUserId(): String? = "cloud-a"
        override suspend fun listGroups(): CommunityResult<List<TeamTimeGroup>> =
            if (listGroupsNotEnabled) CommunityResult.NotEnabled else success(currentGroups)
        override suspend fun createGroup(name: String, type: String): CommunityResult<TeamTimeGroup> = success(group.copy(name = name, type = type))
        override suspend fun listMembers(groupId: String): CommunityResult<List<TeamTimeMember>> = success(memberList)
        override suspend fun myBusyBlocks(window: TimeWindow): List<BusyBlock> = busy

        override suspend fun shareMyBusyBlocks(groupId: String, window: TimeWindow, ttlSeconds: Int): CommunityResult<TeamTimeShareSummary> {
            lastShareTtlSeconds = ttlSeconds
            lastShareWindowEnd = window.end
            lastSharedBlocks = busy
            return success(
                TeamTimeShareSummary(
                    memberId = "member-a",
                    sharingLevel = "BUSY_BLOCKS_30MIN",
                    blockCount = busy.size,
                    ttlSeconds = ttlSeconds,
                    expiresAt = shareExpiresAt,
                    updatedAt = clock.instant(),
                ),
            )
        }

        override suspend fun withdrawMyBusyBlocks(groupId: String): CommunityResult<Unit> {
            withdrawals++
            if (loseWithdrawalReceipt) {
                memberList = memberList.map { it.copy(sharingLevel = "NONE") }
                return CommunityResult.Failure(
                    CommunityError(CommunityErrorKind.NETWORK, "NETWORK_UNAVAILABLE", "回执丢失"),
                )
            }
            return success(Unit)
        }

        override suspend fun queryAvailability(
            groupId: String,
            window: TimeWindow,
            durationMinutes: Int,
            minAttendees: Int,
        ): CommunityResult<List<TeamTimeCandidate>> {
            queryCount++
            lastQueryWindow = window
            lastQueryDuration = durationMinutes
            lastQueryMinimum = minAttendees
            return success(candidates)
        }

        override suspend fun listPolls(groupId: String, cursor: String?) = success(
            TeamTimePollPage(listOfNotNull(createdPoll?.takeIf { it.groupId == groupId }?.summary()), null),
        )

        override suspend fun getPoll(groupId: String, pollId: String): CommunityResult<TeamTimePoll> =
            createdPoll?.takeIf { it.groupId == groupId && it.pollId == pollId }?.let { success(it) }
                ?: CommunityResult.NotEnabled

        override suspend fun createPoll(
            groupId: String,
            title: String,
            candidates: List<TeamTimeCandidate>,
            votingDeadlineAt: Instant,
        ): CommunityResult<TeamTimePoll> {
            createdPollCandidates = candidates.size
            val poll = TeamTimePoll(
                pollId = "poll-created",
                groupId = groupId,
                schoolId = "haut",
                title = title,
                status = TeamTimePollStatus.OPEN,
                options = candidates.mapIndexed { index, candidate ->
                    TeamTimePollOption(
                        optionId = "option-" + index,
                        startAt = candidate.startAt,
                        endAt = candidate.endAt,
                        voteCount = 0,
                        voterMemberIds = emptyList(),
                    )
                },
                votingDeadlineAt = votingDeadlineAt,
                createdByMemberId = "member-a",
                createdAt = clock.instant(),
                closedAt = null,
                confirmedAt = null,
                confirmedOptionId = null,
                confirmedEventId = null,
                myVoteOptionId = null,
            )
            createdPoll = poll
            return success(poll)
        }

        override suspend fun vote(pollId: String, optionId: String): CommunityResult<TeamTimePoll> =
            success(checkNotNull(createdPoll).copy(myVoteOptionId = optionId))

        override suspend fun addToSchedule(poll: TeamTimePoll): TeamTimeScheduleState =
            error("本测试不应补写")

        override suspend fun confirm(groupId: String, pollId: String, optionId: String): CommunityResult<TeamTimeConfirmation> =
            throw UnsupportedOperationException("本测试不覆盖 confirm")
    }

    private fun <T> success(value: T): CommunityResult<T> = CommunityResult.Success(
        value = value,
        provenance = DataProvenance(
            providerId = "test",
            schoolId = scope.schoolId,
            accountId = scope.accountId,
            sourceSystem = "fake",
            completeness = SnapshotCompleteness.COMPLETE,
            trust = VerificationLevel.SOURCE_CONFIRMED,
        ),
        staleness = Staleness.FRESH,
    )
}
