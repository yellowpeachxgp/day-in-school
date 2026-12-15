package cn.edu.haut.campus.feature.teamtime

import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.room.Room
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.community.CommunityCacheIdentity
import cn.edu.haut.campus.core.community.CommunityClient
import cn.edu.haut.campus.core.community.CommunityResult
import cn.edu.haut.campus.core.community.CommunityFeatureGate
import cn.edu.haut.campus.core.community.CommunityHttpRequest
import cn.edu.haut.campus.core.community.CommunityHttpResponse
import cn.edu.haut.campus.core.community.CommunitySessionSnapshot
import cn.edu.haut.campus.core.community.CommunityTransport
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.timeline.BusyBlock
import cn.edu.haut.campus.core.timeline.BusyLevel
import cn.edu.haut.campus.core.timeline.FreeSlot
import cn.edu.haut.campus.core.timeline.PersonalEventDraft
import cn.edu.haut.campus.core.timeline.PersonalEventStore
import cn.edu.haut.campus.core.timeline.SlotConstraints
import cn.edu.haut.campus.core.timeline.TimeWindow
import cn.edu.haut.campus.core.timeline.TimelineEvent
import cn.edu.haut.campus.core.timeline.TimelineEventId
import cn.edu.haut.campus.core.timeline.TimelineFilter
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.core.timeline.TimelineService
import cn.edu.haut.campus.core.vault.PersonalEventSnapshotStore
import cn.edu.haut.campus.core.vault.RoomEventOutbox
import cn.edu.haut.campus.core.vault.RoomPersonalEventStore
import cn.edu.haut.campus.core.vault.RoomSearchIndex
import cn.edu.haut.campus.core.vault.RoomVaultJournal
import cn.edu.haut.campus.feature.teamtime.ui.TeamTimeGroupControls
import cn.edu.haut.campus.feature.teamtime.ui.TeamTimeScreen
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import java.net.URI
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** 正常屏幕、会话 owner、ViewModel 和社区客户端，经合成传输与个人事件端口执行。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class TeamTimeConfirmedConflictTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun confirmedMeetingConflictGolden() {
        val cloud = PollFixture()
        val selected = mutableStateOf(cloud.organizer)
        render(cloud, selected)

        click(pollTitle)
        compose.onAllNodesWithText("确认此时段")[0].performScrollTo().performClick()
        compose.onNodeWithText(meetingLabel).performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("曾检测到时间冲突", substring = true).assertDoesNotExist()
        val written = cloud.organizer.events.writes.single()
        assertEquals(TimelineKind.GROUP_MEETING, written.kind)
        assertEquals(cloud.organizer.scope, written.scope)
        assertEquals(meetingStart, written.start)
        assertEquals(meetingEnd, written.end)

        compose.runOnIdle {
            cloud.member.timeline.blocks = listOf(BusyBlock(meetingStart, meetingStart.plusSeconds(1800), BusyLevel.BUSY))
            selected.value = cloud.member
        }
        click("显式共享")
        compose.onNodeWithText("已按 30 分钟共享忙闲情况").performScrollTo().assertIsDisplayed()

        compose.runOnIdle { selected.value = cloud.organizer }
        compose.onNodeWithText("已确认 · 曾检测到冲突").performScrollTo().assertIsDisplayed()
        click(pollTitle)
        click("刷新投票")
        compose.onNodeWithText("曾检测到时间冲突（2026-12-01 09:40），请核对成员安排。")
            .performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(meetingLabel).performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("teamtime-poll-detail").performScrollTo().captureRoboImage()
        assertEquals(listOf(written), cloud.organizer.events.writes)
        assertTrue(cloud.member.events.writes.isEmpty())

        compose.runOnIdle { selected.value = cloud.member }
        compose.onNodeWithText("已确认 · 曾检测到冲突").performScrollTo().assertIsDisplayed()
        compose.onNodeWithTag("teamtime-poll-detail").assertDoesNotExist()
        click("撤回共享")
        compose.onNodeWithText("未共享或已过期").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("已撤回本群忙闲共享。查询共同空闲时间时，你的状态将显示为“未知”，不计入空闲人数。").performScrollTo().assertIsDisplayed()
        click("成员与邀请")
        click("退出群组")
        click("确认")
        compose.onNodeWithText("还没有可用群组").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("曾检测到", substring = true).assertDoesNotExist()
        compose.onNodeWithTag("teamtime-poll-detail").assertDoesNotExist()
        assertEquals(listOf(written), cloud.organizer.events.writes)
        assertTrue(cloud.member.events.writes.isEmpty())
        assertEquals(listOf("POST", "PUT", "DELETE", "DELETE"), cloud.mutations)
    }

    @Test
    fun memberCanChangeVoteAndEachProfileAddsOnlyItsOwnConfirmedMeeting() {
        val cloud = PollFixture()
        val selected = mutableStateOf(cloud.member)
        render(cloud, selected)

        click(pollTitle)
        compose.onNodeWithText("确认此时段").assertDoesNotExist()
        compose.onAllNodesWithText("投此项")[0].performScrollTo().performClick()
        click("投此项")
        click("刷新投票")
        compose.onNodeWithText("1 票 · 我的选择").performScrollTo().assertIsDisplayed()
        assertEquals(otherOption, cloud.memberVote)

        compose.runOnIdle {
            cloud.organizer.events.failWrite = true
            selected.value = cloud.organizer
        }
        click(pollTitle)
        compose.onAllNodesWithText("确认此时段")[0].performScrollTo().performClick()
        compose.onNodeWithText("添加到日程").performScrollTo().assertIsDisplayed()
        click("添加到日程")
        assertTrue(cloud.organizer.events.writes.isEmpty())
        compose.onNodeWithText("确认此时段").assertDoesNotExist()
        compose.onNodeWithText("投此项").assertDoesNotExist()

        compose.runOnIdle { selected.value = cloud.member }
        click(pollTitle)
        click("添加到日程")
        compose.onNodeWithText("本机日程中已有这项活动。").performScrollTo().assertIsDisplayed()
        assertEquals(cloud.member.scope, cloud.member.events.writes.single().scope)
        assertEquals(meetingStart, cloud.member.events.writes.single().start)
        assertTrue(cloud.organizer.events.writes.isEmpty())

        compose.runOnIdle {
            cloud.organizer.events.failWrite = false
            selected.value = cloud.organizer
        }
        compose.onNodeWithText("待添加到我的日程").performScrollTo().assertIsDisplayed()
        click(pollTitle)
        click("添加到日程")
        click("刷新投票")
        compose.onNodeWithText("添加到日程").assertDoesNotExist()
        assertEquals(cloud.organizer.scope, cloud.organizer.events.writes.single().scope)
        assertEquals(cloud.member.events.writes.single().id, cloud.organizer.events.writes.single().id)
        assertEquals(listOf("POST", "POST", "POST"), cloud.mutations)
    }

    @Test
    fun roomReopenAfterFailedConfirmationAndRepeatedAddsKeepsOneJournalEntry() = runBlocking {
        val cloud = PollFixture()
        val person = cloud.organizer
        person.events.failWrite = true
        val result = cloud.repository(person).confirm(groupId, pollId, firstOption)
        assertEquals(TeamTimeScheduleState.PENDING, (result as CommunityResult.Success).value.poll.schedule)

        val context = RuntimeEnvironment.getApplication()
        val name = "teamtime-${java.util.UUID.randomUUID()}.db"
        try {
            repeat(2) { pass ->
                val database = Room.databaseBuilder(context, HautDatabase::class.java, name)
                    .allowMainThreadQueries().build()
                try {
                    val index = RoomSearchIndex(database)
                    val journal = RoomVaultJournal(
                        database = database,
                        outbox = RoomEventOutbox(database),
                        snapshotStores = listOf(PersonalEventSnapshotStore(database, index)),
                        searchIndex = index,
                    )
                    val store = RoomPersonalEventStore(database, person.scope, journal, index)
                    val repository = cloud.repository(person, store)
                    val poll = (repository.getPoll(groupId, pollId) as CommunityResult.Success).value
                    val expected = if (pass == 0) TeamTimeScheduleState.PENDING else TeamTimeScheduleState.ADDED
                    assertEquals(expected, poll.schedule)
                    val attempts = List(3) {
                        launch { assertEquals(TeamTimeScheduleState.ADDED, repository.addToSchedule(poll)) }
                    }
                    attempts.forEach { it.join() }

                    val dao = database.vaultDao()
                    val row = dao.getPersonalEventsSnapshot().single()
                    assertEquals("personal:group-meeting-$eventId", row.id)
                    assertEquals(meetingStart.toEpochMilli(), row.startAtEpochMs)
                    assertEquals(meetingEnd.toEpochMilli(), row.endAtEpochMs)
                    assertEquals(1L, row.revision)
                    assertEquals(1, dao.countEntityJournal())
                    assertEquals(1, dao.countDomainOutbox())
                    assertEquals(1, dao.countActiveSearchDocs())
                } finally {
                    database.close()
                }
            }
            assertEquals(listOf("POST"), cloud.mutations)
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun lostConfirmationReceiptReadsBackFinalTimeWithoutReconfirming() {
        val cloud = PollFixture().apply { loseConfirmationReceipt = true }
        render(cloud, mutableStateOf(cloud.organizer))
        click(pollTitle)
        compose.onAllNodesWithText("确认此时段")[0].performScrollTo().performClick()
        compose.onNodeWithText(meetingLabel).performScrollTo().assertIsDisplayed()
        assertTrue(cloud.organizer.events.writes.isEmpty())
        click("添加到日程")
        compose.onNodeWithText("添加到日程").assertDoesNotExist()
        assertEquals(meetingStart, cloud.organizer.events.writes.single().start)
        assertEquals(listOf("POST"), cloud.mutations)
    }

    private fun render(cloud: PollFixture, selected: androidx.compose.runtime.State<Person>) {
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                val person = selected.value
                val sessionKey = teamTimeSessionKey(person.scope.profileId.value, 1L)
                key(sessionKey) {
                    val owner = rememberTeamTimeViewModelStoreOwner(sessionKey)
                    val repository = remember { cloud.repository(person) }
                    val model: TeamTimeViewModel = viewModel(owner, key = sessionKey, factory = TeamTimeViewModel.factory({ repository }, clock))
                    val state by model.uiState.collectAsState()
                    TeamTimeScreen(
                        state = state,
                        onAction = model::dispatch,
                        groupControls = {
                            TeamTimeGroupControls(
                                port = requireNotNull(repository.groupMembership),
                                groupId = state.selectedGroupId,
                                enabled = !state.working,
                                onJoined = model::onGroupJoined,
                                onLeft = model::onGroupLeft,
                                onRosterChanged = model::onGroupRosterChanged,
                            )
                        },
                    )
                }
            }
        }
    }

    private fun click(text: String) = compose.onNodeWithText(text).performScrollTo().performClick()

    private class PollFixture {
        val organizer = Person("组织者", "source-a", "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa", organizerMembership, "OWNER")
        val member = Person("成员乙", "source-b", "bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb", memberMembership, "MEMBER")
        private var confirmed = false
        var memberVote: String? = null
        var loseConfirmationReceipt = false
        private var shared = false
        private var activeMember = true
        private var conflictTime: String? = null
        val mutations = mutableListOf<String>()

        fun repository(person: Person, roomStore: RoomPersonalEventStore? = null): CommunityTeamTimeRepository {
            val identity = CommunityCacheIdentity(person.cloudId, 1L)
            val credential = "synthetic-" + person.scope.profileId.value
            val client = CommunityClient(
                "https://cloud.example.test", person.scope,
                { CommunitySessionSnapshot(credential, identity) },
                CommunityFeatureGate.ENABLED,
                transport = object : CommunityTransport {
                    override suspend fun execute(request: CommunityHttpRequest): CommunityHttpResponse {
                        assertEquals("Bearer " + credential, request.headers["Authorization"])
                        if (request.method != "GET") mutations += request.method
                        return respond(person, request)
                    }
                },
            )
            return CommunityTeamTimeRepository(
                client, { person.cloudId }, person.timeline, roomStore ?: person.events, person.scope, ZoneOffset.UTC, clock,
                groupMembership = client.groupMembership(identity) { true },
                readPersonalEvent = { id ->
                    if (roomStore != null) roomStore.readDraft(id)?.draft
                    else person.events.writes.singleOrNull { it.id == id }
                },
            )
        }

        private fun respond(person: Person, request: CommunityHttpRequest): CommunityHttpResponse {
            val path = URI(request.url).path
            val canRead = person == organizer || activeMember
            if (!canRead && path != "/api/v1/groups") return CommunityHttpResponse(403, "{}")
            val data = when (request.method to path) {
                "GET" to "/api/v1/groups" ->
                    if (canRead) """[{"group_id":"$groupId","school_id":"haut","type":"study","name":"合成复习组","status":"ACTIVE","member_count":${if (activeMember) 2 else 1},"my_role":"${person.role}"}]"""
                    else "[]"
                "GET" to "/api/v1/groups/$groupId/members" ->
                    listOf(organizer, member).filter { it == organizer || activeMember }.joinToString(",", "[", "]") { memberData(it) }
                "GET" to "/api/v1/groups/$groupId/polls" -> "[${pollData(person)}]"
                "GET" to "/api/v1/polls/$pollId" -> pollData(person)
                "POST" to "/api/v1/polls/$pollId/votes" -> {
                    assertEquals(member, person)
                    assertTrue(!confirmed)
                    val body = requireNotNull(Json.parse(requireNotNull(request.body)).asObjOrNull)
                    assertEquals(setOf("option_id"), body.fields.keys)
                    memberVote = requireNotNull(body.str("option_id"))
                    """{"poll":${pollData(person)}}"""
                }
                "POST" to "/api/v1/polls/$pollId/confirm" -> {
                    assertEquals(organizer, person)
                    val body = Json.parse(requireNotNull(request.body)).asObjOrNull!!
                    assertEquals(setOf("option_id"), body.fields.keys)
                    assertEquals(firstOption, body.str("option_id"))
                    assertTrue(!confirmed)
                    confirmed = true
                    if (loseConfirmationReceipt) {
                        return CommunityHttpResponse(
                            503,
                            """{"ok":false,"code":"STORAGE_COMMIT_UNKNOWN","request_id":"synthetic-lost","error":{"code":"STORAGE_COMMIT_UNKNOWN","message":"结果待核对"}}""",
                        )
                    }
                    """{"poll":${pollData(person)},"confirmed_event":{"event_id":"$eventId","poll_id":"$pollId","option_id":"$firstOption","group_id":"$groupId","school_id":"haut","start_at":"$meetingStart","end_at":"$meetingEnd","status":"CONFIRMED","confirmed_by_member_id":"$organizerMembership","confirmed_at":"$confirmedAt"}}"""
                }
                "PUT" to "/api/v1/groups/$groupId/availability/me" -> {
                    assertEquals(member, person)
                    val body = Json.parse(requireNotNull(request.body)).asObjOrNull!!
                    assertEquals(setOf("blocks", "ttl_seconds"), body.fields.keys)
                    val blocks = requireNotNull(body.obj("blocks")?.asArrOrNull)
                    val first = requireNotNull(blocks.items.single().asObjOrNull)
                    assertEquals(setOf("start_at", "end_at"), first.fields.keys)
                    assertEquals(meetingStart.toString(), first.str("start_at"))
                    assertTrue(confirmed)
                    shared = true
                    conflictTime = "2026-12-01T09:40:00Z"
                    """{"member_id":"$memberMembership","sharing_level":"BUSY_BLOCKS_30MIN","blocks":${Json.canonical(blocks)},"block_count":1,"ttl_seconds":${body.obj("ttl_seconds")!!.intOrNull()},"expires_at":"2026-12-08T10:00:00Z","updated_at":"$conflictTime"}"""
                }
                "DELETE" to "/api/v1/groups/$groupId/availability/me" -> {
                    assertEquals(member, person)
                    shared = false
                    "{}"
                }
                "DELETE" to "/api/v1/groups/$groupId/members/$memberMembership" -> {
                    assertEquals(member, person)
                    activeMember = false
                    """{"group_id":"$groupId","member_id":"$memberMembership","ended":true}"""
                }
                else -> error("合成端口收到预期之外的请求")
            }
            return CommunityHttpResponse(200, """{"ok":true,"code":"OK","request_id":"synthetic-response","data":$data,"meta":{"request_id":"synthetic-response","api_version":"v1"}}""")
        }

        private fun memberData(person: Person): String {
            val sharing = if (person == member && shared) "BUSY_BLOCKS_30MIN" else "NONE"
            return """{"member_id":"${person.membershipId}","group_id":"$groupId","school_id":"haut","cloud_user_id":"${person.cloudId}","role":"${person.role}","display_name":"${person.label}","sharing_level":"$sharing","status":"ACTIVE"}"""
        }

        private fun pollData(person: Person): String {
            val mine = memberVote?.takeIf { person == member }?.let { ""","my_vote_option_id":"$it"""" }.orEmpty()
            val changed = memberVote == otherOption
            val firstVoters = if (changed) """["$organizerMembership"]""" else """["$organizerMembership","$memberMembership"]"""
            val otherVoters = if (changed) """["$memberMembership"]""" else "[]"
            val status = if (confirmed) "CONFIRMED" else "OPEN"
            val confirmation = if (confirmed) ""","confirmed_option_id":"$firstOption","confirmed_event_id":"$eventId","confirmed_at":"$confirmedAt"""" else ""
            val conflict = conflictTime?.let { ""","last_conflict_detected_at":"$it"""" }.orEmpty()
            return """{"poll_id":"$pollId","group_id":"$groupId","school_id":"haut","title":"$pollTitle","status":"$status","options":[
                {"option_id":"$firstOption","start_at":"$meetingStart","end_at":"$meetingEnd","vote_count":${if (changed) 1 else 2},"voter_member_ids":$firstVoters},
                {"option_id":"$otherOption","start_at":"2026-12-02T10:00:00Z","end_at":"2026-12-02T11:00:00Z","vote_count":${if (changed) 1 else 0},"voter_member_ids":$otherVoters}],
                "created_by_member_id":"$organizerMembership","created_at":"2026-11-29T10:00:00Z","voting_deadline_at":"2026-12-01T09:00:00Z"$confirmation$conflict$mine}"""
        }
    }

    private class Person(val label: String, profile: String, val cloudId: String, val membershipId: String, val role: String) {
        val scope = SchoolAccountScope(SchoolId("haut"), AccountId(profile), ProfileId(profile))
        val timeline = FixtureTimeline()
        val events = RecordingEvents()
    }

    private class FixtureTimeline : TimelineService {
        var blocks = emptyList<BusyBlock>()
        override fun observe(scope: SchoolAccountScope, window: TimeWindow, filter: TimelineFilter): Flow<List<TimelineEvent>> =
            flowOf(emptyList())
        override suspend fun busyBlocks(scope: SchoolAccountScope, window: TimeWindow, granularity: Duration) = blocks
        override suspend fun freeSlots(scope: SchoolAccountScope, window: TimeWindow, minLength: Duration, constraints: SlotConstraints): List<FreeSlot> =
            emptyList()
    }

    private class RecordingEvents : PersonalEventStore {
        var failWrite = false
        val writes = mutableListOf<PersonalEventDraft>()
        override suspend fun upsert(event: PersonalEventDraft, actor: Actor): TimelineEventId {
            check(!failWrite) { "模拟本机写入失败" }
            assertEquals(Actor.USER, actor)
            writes += event
            return requireNotNull(event.id)
        }
        override suspend fun delete(id: TimelineEventId, actor: Actor) = error("历史冲突提示不应删除个人事件")
    }

    private companion object {
        const val groupId = "11111111-1111-4111-8111-111111111111"
        const val pollId = "22222222-2222-4222-8222-222222222222"
        const val firstOption = "33333333-3333-4333-8333-333333333333"
        const val otherOption = "44444444-4444-4444-8444-444444444444"
        const val eventId = "55555555-5555-4555-8555-555555555555"
        const val organizerMembership = "66666666-6666-4666-8666-666666666666"
        const val memberMembership = "77777777-7777-4777-8777-777777777777"
        const val pollTitle = "合成组确认会期"
        const val confirmedAt = "2026-11-30T12:00:00Z"
        const val meetingLabel = "12-01 10:00–11:00 · 已确认"
        val meetingStart: Instant = Instant.parse("2026-12-01T10:00:00Z")
        val meetingEnd: Instant = Instant.parse("2026-12-01T11:00:00Z")
        val clock: Clock = Clock.fixed(Instant.parse(confirmedAt), ZoneOffset.UTC)
    }
}
