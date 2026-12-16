package cn.edu.haut.campus.feature.teamtime

import cn.edu.haut.campus.core.community.CommunityClient
import cn.edu.haut.campus.core.community.CommunityEnvelope
import cn.edu.haut.campus.core.community.CommunityError
import cn.edu.haut.campus.core.community.CommunityErrorKind
import cn.edu.haut.campus.core.community.CommunityResult
import cn.edu.haut.campus.core.community.confirmGroupPoll
import cn.edu.haut.campus.core.community.createGroup
import cn.edu.haut.campus.core.community.createGroupPoll
import cn.edu.haut.campus.core.community.deleteMyGroupAvailability
import cn.edu.haut.campus.core.community.getGroupPoll
import cn.edu.haut.campus.core.community.listGroupMembers
import cn.edu.haut.campus.core.community.listGroupPolls
import cn.edu.haut.campus.core.community.listGroups
import cn.edu.haut.campus.core.community.queryGroupAvailability
import cn.edu.haut.campus.core.community.replaceMyGroupAvailability
import cn.edu.haut.campus.core.community.upsertGroupPollVote
import cn.edu.haut.campus.core.community.AvailabilityBlockInput
import cn.edu.haut.campus.core.community.ConfirmGroupPollRequest
import cn.edu.haut.campus.core.community.CreateGroupPollRequest
import cn.edu.haut.campus.core.community.CreateGroupRequest
import cn.edu.haut.campus.core.community.GroupAvailabilityQueryRequest
import cn.edu.haut.campus.core.community.GroupMembershipPort
import cn.edu.haut.campus.core.community.GroupPollOptionInput
import cn.edu.haut.campus.core.community.ReplaceGroupAvailabilityRequest
import cn.edu.haut.campus.core.community.UpsertGroupPollVoteRequest
import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SnapshotCompleteness
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.timeline.BusyBlock
import cn.edu.haut.campus.core.timeline.EventStatus
import cn.edu.haut.campus.core.timeline.PersonalEventDraft
import cn.edu.haut.campus.core.timeline.PersonalEventStore
import cn.edu.haut.campus.core.timeline.TimeWindow
import cn.edu.haut.campus.core.timeline.TimelineEventId
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.core.timeline.TimelineService
import cn.edu.haut.campus.core.timeline.TimelineTimeSemantics
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 组队找时间的应用边界。UI 不接触 CommunityClient、JsonValue、Room 或 Timeline 装配细节。 */
interface TeamTimeRepository {
    val scope: SchoolAccountScope
    val zone: ZoneId
    val groupMembership: GroupMembershipPort? get() = null

    suspend fun currentCloudUserId(): String?
    suspend fun listGroups(): CommunityResult<List<TeamTimeGroup>>
    suspend fun createGroup(name: String, type: String): CommunityResult<TeamTimeGroup>
    suspend fun listMembers(groupId: String): CommunityResult<List<TeamTimeMember>>
    suspend fun myBusyBlocks(window: TimeWindow): List<BusyBlock>
    suspend fun shareMyBusyBlocks(groupId: String, window: TimeWindow, ttlSeconds: Int): CommunityResult<TeamTimeShareSummary>
    suspend fun withdrawMyBusyBlocks(groupId: String): CommunityResult<Unit>
    suspend fun queryAvailability(
        groupId: String,
        window: TimeWindow,
        durationMinutes: Int,
        minAttendees: Int,
    ): CommunityResult<List<TeamTimeCandidate>>

    suspend fun listPolls(groupId: String, cursor: String? = null): CommunityResult<TeamTimePollPage>
    suspend fun getPoll(groupId: String, pollId: String): CommunityResult<TeamTimePoll>

    suspend fun createPoll(
        groupId: String,
        title: String,
        candidates: List<TeamTimeCandidate>,
        votingDeadlineAt: Instant,
    ): CommunityResult<TeamTimePoll>

    suspend fun vote(pollId: String, optionId: String): CommunityResult<TeamTimePoll>
    suspend fun confirm(groupId: String, pollId: String, optionId: String): CommunityResult<TeamTimeConfirmation>
    suspend fun addToSchedule(poll: TeamTimePoll): TeamTimeScheduleState
}

/** 云端 contract client + Timeline/PersonalEventStore 的生产适配器。 */
class CommunityTeamTimeRepository(
    private val client: CommunityClient,
    private val cloudUserIdProvider: suspend () -> String?,
    private val timelineService: TimelineService,
    private val personalEventStore: PersonalEventStore?,
    override val scope: SchoolAccountScope,
    override val zone: ZoneId,
    private val clock: Clock = Clock.systemUTC(),
    private val idempotencyKeyFactory: (String) -> String = { fingerprint ->
        "tt-" + Digests.sha256Hex(fingerprint).take(40)
    },
    override val groupMembership: GroupMembershipPort? = null,
    private val readPersonalEvent: suspend (TimelineEventId) -> PersonalEventDraft?,
) : TeamTimeRepository {
    private val scheduleLock = Mutex()

    override suspend fun currentCloudUserId(): String? = cloudUserIdProvider()

    override suspend fun listGroups(): CommunityResult<List<TeamTimeGroup>> =
        client.listGroups(schoolId = scope.schoolId.value)
            .mapEnvelopeData(TeamTimeJson::parseGroupList)

    override suspend fun createGroup(name: String, type: String): CommunityResult<TeamTimeGroup> =
        client.createGroup(
            request = CreateGroupRequest(schoolId = scope.schoolId.value, type = type, name = name),
            idempotencyKey = stableIdempotencyKey("create-group", scope.schoolId.value, type, name),
        ).mapEnvelopeData(TeamTimeJson::parseGroup)

    override suspend fun listMembers(groupId: String): CommunityResult<List<TeamTimeMember>> {
        val members = mutableListOf<TeamTimeMember>()
        val seen = mutableSetOf<String>()
        var cursor: String? = null
        do {
            val page = client.listGroupMembers(groupId, cursor = cursor, limit = 100).mapEnvelope { response ->
                val entries = TeamTimeJson.parseMemberList(response.data)
                require(entries.all { it.groupId == groupId })
                members += entries
                cursor = response.meta.str("next_cursor")?.takeIf { it.isNotBlank() }?.also { require(seen.add(it)) }
                members.distinctBy { it.memberId }
            }
            if (page !is CommunityResult.Success || cursor == null) return page
        } while (true)
    }

    override suspend fun myBusyBlocks(window: TimeWindow): List<BusyBlock> =
        timelineService.busyBlocks(scope, window, Duration.ofMinutes(30))

    override suspend fun shareMyBusyBlocks(
        groupId: String,
        window: TimeWindow,
        ttlSeconds: Int,
    ): CommunityResult<TeamTimeShareSummary> {
        val inputs = myBusyBlocks(window).toAvailabilityBlockInputs()
        return client.replaceMyGroupAvailability(
            groupId = groupId,
            request = ReplaceGroupAvailabilityRequest(blocks = inputs, ttlSeconds = ttlSeconds),
            idempotencyKey = newIdempotencyKey("tt-share-"),
        ).mapEnvelopeData { data ->
            val response = requireNotNull(data?.asObjOrNull)
            if ("group_id" in response.fields) require(response.str("group_id") == groupId)
            if ("school_id" in response.fields) require(response.str("school_id") == scope.schoolId.value)
            TeamTimeJson.parseShare(data).also { require(it.sharingLevel == "BUSY_BLOCKS_30MIN") }
        }
    }

    override suspend fun withdrawMyBusyBlocks(groupId: String): CommunityResult<Unit> =
        client.deleteMyGroupAvailability(
            groupId = groupId,
            idempotencyKey = newIdempotencyKey("tt-withdraw-"),
        ).mapEnvelopeData { data ->
            // 契约允许空确认对象。有明确回执字段时不能忽略矛盾的共享状态或群组。
            val ack = requireNotNull(data?.asObjOrNull)
            if ("group_id" in ack.fields) require(ack.str("group_id") == groupId)
            if ("withdrawn" in ack.fields) require(ack.obj("withdrawn")?.boolOrNull() == true)
            if ("sharing_level" in ack.fields) require(ack.str("sharing_level") == "NONE")
            Unit
        }

    override suspend fun queryAvailability(
        groupId: String,
        window: TimeWindow,
        durationMinutes: Int,
        minAttendees: Int,
    ): CommunityResult<List<TeamTimeCandidate>> =
        client.queryGroupAvailability(
            groupId = groupId,
            request = GroupAvailabilityQueryRequest(
                windowStartAt = formatTeamTimeInstant(window.start),
                windowEndAt = formatTeamTimeInstant(window.end),
                durationMinutes = durationMinutes,
                minAttendees = minAttendees,
            ),
            idempotencyKey = newIdempotencyKey("tt-query-"),
        ).mapEnvelopeData { data ->
            val response = requireNotNull(data?.asObjOrNull)
            require(response.str("group_id") == groupId && response.str("school_id") == scope.schoolId.value)
            TeamTimeJson.parseAvailabilityQuery(data).onEach { candidate ->
                val results = candidate.memberResults
                require(candidate.startAt >= window.start && candidate.endAt <= window.end)
                require(Duration.between(candidate.startAt, candidate.endAt) == Duration.ofMinutes(durationMinutes.toLong()))
                require(results.size == candidate.totalMemberCount && results.distinctBy { it.memberId }.size == results.size)
                require(results.count { it.status == TeamTimeAvailabilityStatus.AVAILABLE } == candidate.availableMemberCount)
                require(results.count { it.status == TeamTimeAvailabilityStatus.UNKNOWN } == candidate.unknownMemberCount)
                require(results.count { it.status == TeamTimeAvailabilityStatus.BUSY } == candidate.busyMemberCount)
                require(results.none { it.sharingLevel != "BUSY_BLOCKS_30MIN" && it.status != TeamTimeAvailabilityStatus.UNKNOWN })
                require(candidate.availableMemberCount >= minAttendees)
            }
        }

    override suspend fun listPolls(groupId: String, cursor: String?): CommunityResult<TeamTimePollPage> =
        client.listGroupPolls(groupId, cursor = cursor).mapEnvelope { response ->
            TeamTimePollPage(
                polls = TeamTimeJson.parsePollList(response.data, groupId, scope.schoolId.value).map { summary ->
                    if (summary.status != TeamTimePollStatus.CONFIRMED) summary
                    else summary.copy(schedule = scheduleState(groupId, summary))
                },
                nextCursor = response.meta.str("next_cursor")?.takeIf { it.isNotBlank() && it != cursor },
            )
        }

    override suspend fun getPoll(groupId: String, pollId: String): CommunityResult<TeamTimePoll> =
        client.getGroupPoll(pollId).mapEnvelope { response ->
            val poll = TeamTimeJson.parsePoll(response.data)
            require(poll.pollId == pollId && poll.groupId == groupId && poll.schoolId == scope.schoolId.value)
            if (poll.status != TeamTimePollStatus.CONFIRMED) poll
            else poll.copy(schedule = scheduleState(groupId, poll.summary()))
        }

    override suspend fun createPoll(
        groupId: String,
        title: String,
        candidates: List<TeamTimeCandidate>,
        votingDeadlineAt: Instant,
    ): CommunityResult<TeamTimePoll> =
        client.createGroupPoll(
            groupId = groupId,
            request = CreateGroupPollRequest(
                title = title,
                options = candidates.map { GroupPollOptionInput(formatTeamTimeInstant(it.startAt), formatTeamTimeInstant(it.endAt)) },
                votingDeadlineAt = formatTeamTimeInstant(votingDeadlineAt),
            ),
            idempotencyKey = stableIdempotencyKey(
                "create-poll",
                groupId,
                title,
                formatTeamTimeInstant(votingDeadlineAt),
                candidates.joinToString(";") { it.key },
            ),
        ).mapEnvelopeData { data ->
            TeamTimeJson.parsePoll(data).also {
                require(it.groupId == groupId && it.schoolId == scope.schoolId.value)
            }
        }

    override suspend fun vote(pollId: String, optionId: String): CommunityResult<TeamTimePoll> =
        client.upsertGroupPollVote(
            pollId = pollId,
            request = UpsertGroupPollVoteRequest(optionId),
            // 投票是单选 upsert，重复提交同一最终选项天然幂等；每次 deliberate change 必须换新键，
            // 避免 A→B→A 时命中旧 A 键而返回陈旧 replay。
            idempotencyKey = newIdempotencyKey("tt-vote-"),
        ).mapEnvelopeData(TeamTimeJson::parseVoteResult)

    override suspend fun confirm(
        groupId: String,
        pollId: String,
        optionId: String,
    ): CommunityResult<TeamTimeConfirmation> =
        client.confirmGroupPoll(
            pollId = pollId,
            request = ConfirmGroupPollRequest(optionId),
            idempotencyKey = stableIdempotencyKey("confirm", pollId, optionId),
        ).mapEnvelope { response ->
            val (poll, event) = TeamTimeJson.parseConfirmResult(response.data)
            val option = poll.confirmedOption()
            require(poll.pollId == pollId && poll.groupId == groupId && poll.schoolId == scope.schoolId.value)
            require(event.pollId == pollId && event.groupId == groupId && event.schoolId == poll.schoolId)
            require(event.status == "CONFIRMED" && event.eventId == poll.confirmedEventId)
            require(event.optionId == optionId && option.optionId == optionId && event.confirmedAt == poll.confirmedAt)
            require(event.startAt == option.startAt && event.endAt == option.endAt)
            val schedule = addToSchedule(poll)
            TeamTimeConfirmation(
                poll = poll.copy(schedule = schedule),
                confirmedEvent = event,
                timelineEventId = if (schedule == TeamTimeScheduleState.ADDED) meetingId(event.eventId) else null,
                timelineWriteError = when (schedule) {
                    TeamTimeScheduleState.ADDED -> null
                    TeamTimeScheduleState.PENDING -> "活动已确认，但还没加到你的日程。"
                    TeamTimeScheduleState.UNKNOWN -> "活动已确认，暂时无法核对你的日程。"
                    TeamTimeScheduleState.CONFLICT -> "活动已确认，已有日程与活动不符，请核对。"
                },
            )
        }

    private fun meetingId(eventId: String) =
        TimelineEventId(PersonalEventDraft.PERSONAL_TIMELINE_SOURCE + ":group-meeting-" + eventId)

    // confirmed_event_id 已随云端投票持久化。每次按个人日程主键核对，重启或写入回执丢失后
    // 仍可恢复待补写项，无需在设备上另存投票、成员或跨档案的完成标记。
    private suspend fun scheduleState(groupId: String, summary: TeamTimePollSummary): TeamTimeScheduleState {
        val eventId = summary.confirmedEventId ?: return TeamTimeScheduleState.CONFLICT
        if (personalEventStore == null) return TeamTimeScheduleState.UNKNOWN
        return try {
            val id = meetingId(eventId)
            val draft = readPersonalEvent(id) ?: return TeamTimeScheduleState.PENDING
            if (draft.id == id && draft.scope == scope && draft.kind == TimelineKind.GROUP_MEETING &&
                draft.sourceEntity == EntityRef(EntityType.GROUP_EVENT, eventId, scope) &&
                draft.provenance.contentRevision == summary.pollId &&
                EntityRef(EntityType.GROUP, groupId, scope) in draft.links
            ) TeamTimeScheduleState.ADDED else TeamTimeScheduleState.CONFLICT
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            TeamTimeScheduleState.UNKNOWN
        }
    }

    /** 只补当前成员的本机日程。先读后写，已存在的日程即使被本人编辑也不覆盖。 */
    override suspend fun addToSchedule(poll: TeamTimePoll): TeamTimeScheduleState = scheduleLock.withLock {
        if (poll.schoolId != scope.schoolId.value || poll.status != TeamTimePollStatus.CONFIRMED) {
            return@withLock TeamTimeScheduleState.CONFLICT
        }
        val option = try {
            poll.confirmedOption()
        } catch (_: IllegalArgumentException) {
            return@withLock TeamTimeScheduleState.CONFLICT
        }
        val summary = poll.summary()
        val before = scheduleState(poll.groupId, summary)
        if (before != TeamTimeScheduleState.PENDING) return@withLock before
        try {
            if (currentCloudUserId().isNullOrBlank()) return@withLock TeamTimeScheduleState.UNKNOWN
            writeConfirmedEventToTimeline(poll, option)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // 落库后也可能丢失回执，以同一档案的实际记录判定结果。
        }
        scheduleState(poll.groupId, summary)
    }

    private fun newIdempotencyKey(prefix: String): String = prefix + UUID.randomUUID().toString()

    private fun stableIdempotencyKey(kind: String, vararg parts: String): String {
        val fingerprint = listOf(
            scope.schoolId.value,
            scope.accountId.value,
            scope.profileId.value,
            kind,
            *parts,
        ).joinToString("\u001f")
        return idempotencyKeyFactory(fingerprint)
    }

    private suspend fun writeConfirmedEventToTimeline(
        poll: TeamTimePoll,
        option: TeamTimePollOption,
    ) {
        val store = requireNotNull(personalEventStore)
        val eventId = requireNotNull(poll.confirmedEventId)
        val groupRef = EntityRef(EntityType.GROUP, poll.groupId, scope)
        val eventRef = EntityRef(EntityType.GROUP_EVENT, eventId, scope)
        val provenance = DataProvenance(
            providerId = "cloud-in-school",
            schoolId = scope.schoolId,
            accountId = scope.accountId,
            sourceSystem = "campus-cloud-community/v1",
            sourceRecordId = eventId,
            fetchedAt = clock.instant(),
            completeness = SnapshotCompleteness.COMPLETE,
            trust = VerificationLevel.SOURCE_CONFIRMED,
            schemaVersion = 1,
            contentRevision = poll.pollId,
        )
        store.upsert(
            PersonalEventDraft(
                id = meetingId(eventId),
                scope = scope,
                kind = TimelineKind.GROUP_MEETING,
                title = poll.title.take(120),
                note = "由组队找时间投票确认",
                start = option.startAt,
                end = option.endAt,
                timeSemantics = TimelineTimeSemantics.TIMED,
                zone = zone,
                status = EventStatus.SCHEDULED,
                provenance = provenance,
                sourceEntity = eventRef,
                links = listOf(groupRef),
            ),
            actor = Actor.USER,
        )
    }
}

internal fun List<BusyBlock>.toAvailabilityBlockInputs(): List<AvailabilityBlockInput> =
    map { AvailabilityBlockInput(formatTeamTimeInstant(it.start), formatTeamTimeInstant(it.end)) }

private inline fun <T> CommunityResult<CommunityEnvelope>.mapEnvelopeData(
    crossinline parser: (cn.edu.haut.campus.core.model.json.JsonValue?) -> T,
): CommunityResult<T> = mapEnvelope { parser(it.data) }

private inline fun <T> CommunityResult<CommunityEnvelope>.mapEnvelope(
    parser: (CommunityEnvelope) -> T,
): CommunityResult<T> = when (this) {
    is CommunityResult.Success -> try {
        CommunityResult.Success(
            value = parser(value),
            provenance = provenance,
            staleness = staleness,
            cachedAtEpochMillis = cachedAtEpochMillis,
            cacheFallbackReason = cacheFallbackReason,
        )
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        CommunityResult.Failure(
            CommunityError(
                kind = CommunityErrorKind.CONTRACT,
                code = "CONTRACT_RESPONSE_INVALID",
                message = "未能核对云端返回的组队信息，请刷新后重试",
                retryable = false,
            ),
        )
    }
    is CommunityResult.Failure -> CommunityResult.Failure(error)
    is CommunityResult.Disabled -> CommunityResult.Disabled(feature, reason)
    CommunityResult.AuthenticationRequired -> CommunityResult.AuthenticationRequired
    CommunityResult.NotEnabled -> CommunityResult.NotEnabled
}
