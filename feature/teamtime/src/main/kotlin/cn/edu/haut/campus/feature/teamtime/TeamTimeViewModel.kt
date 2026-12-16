package cn.edu.haut.campus.feature.teamtime

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import cn.edu.haut.campus.core.community.CommunityError
import cn.edu.haut.campus.core.community.CommunityErrorKind
import cn.edu.haut.campus.core.community.CommunityResult
import cn.edu.haut.campus.core.community.GroupMemberRoster
import cn.edu.haut.campus.core.community.GroupMembershipPort
import cn.edu.haut.campus.core.model.Staleness
import cn.edu.haut.campus.core.timeline.BusyBlock
import cn.edu.haut.campus.core.timeline.TimeWindow
import cn.edu.haut.campus.feature.teamtime.state.TeamTimeCandidateUi
import cn.edu.haut.campus.feature.teamtime.state.TeamTimeGroupUi
import cn.edu.haut.campus.feature.teamtime.state.TeamTimePollOptionUi
import cn.edu.haut.campus.feature.teamtime.state.TeamTimePollSummaryUi
import cn.edu.haut.campus.feature.teamtime.state.TeamTimePollUi
import cn.edu.haut.campus.feature.teamtime.state.TeamTimeRange
import cn.edu.haut.campus.feature.teamtime.state.TeamTimeShareUi
import cn.edu.haut.campus.feature.teamtime.state.TeamTimeStatus
import cn.edu.haut.campus.feature.teamtime.state.TeamTimeUiAction
import cn.edu.haut.campus.feature.teamtime.state.TeamTimeUiEffect
import cn.edu.haut.campus.feature.teamtime.state.TeamTimeUiState
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.temporal.TemporalAdjusters
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 组队找时间状态边界。只读取聚合忙闲状态；他人原始块既没有模型入口，也不会进入 UiState。 */
class TeamTimeViewModel(
    private val repositoryFactory: suspend () -> TeamTimeRepository,
    private val clock: Clock = Clock.systemUTC(),
) : ViewModel() {
    private val repositoryReady = CompletableDeferred<TeamTimeRepository>()
    private val mutableState = MutableStateFlow(TeamTimeUiState(status = TeamTimeStatus.LOADING))
    val uiState = mutableState.asStateFlow()
    private val mutableEffects = MutableSharedFlow<TeamTimeUiEffect>(extraBufferCapacity = 8)
    val effects = mutableEffects.asSharedFlow()

    private var refreshJob: Job? = null
    private var actionJob: Job? = null
    private var groups: List<TeamTimeGroup> = emptyList()
    private var members: List<TeamTimeMember> = emptyList()
    private var candidateDomain: List<TeamTimeCandidate> = emptyList()
    private var pollDomain: TeamTimePoll? = null
    private var pollSummaries: List<TeamTimePollSummary> = emptyList()
    private var nextPollCursor: String? = null
    private var pollReadError: String? = null
    private var personalBusyBlocks: List<BusyBlock> = emptyList()
    private var shareSummary: TeamTimeShareSummary? = null
    private var selfAvailabilityStatus: TeamTimeAvailabilityStatus? = null
    private var cloudUserId: String? = null
    private var repositoryZone: ZoneId? = null
    private var queryWindow: TimeWindow = computeWindow()
    private var localComparisonAvailable = true

    init {
        viewModelScope.launch {
            try {
                val repository = repositoryFactory()
                repositoryZone = repository.zone
                repositoryReady.complete(repository)
                refresh()
            } catch (error: CancellationException) {
                repositoryReady.completeExceptionally(error)
                throw error
            } catch (error: Throwable) {
                repositoryReady.completeExceptionally(error)
                mutableState.update {
                    it.copy(
                        status = TeamTimeStatus.ERROR_TERMINAL,
                        working = false,
                        errorMessage = "暂时无法打开组队找时间，请重新进入。",
                    )
                }
            }
        }
    }

    fun dispatch(action: TeamTimeUiAction) {
        when (action) {
            TeamTimeUiAction.BackClicked -> emit(TeamTimeUiEffect.NavigateBack)
            TeamTimeUiAction.RetryClicked -> if (!mutableState.value.working) refresh()
            TeamTimeUiAction.LoginRequested -> emit(TeamTimeUiEffect.NavigateToCloudLogin)
            TeamTimeUiAction.PermissionRequested -> mutableState.update {
                it.copy(notice = "查看忙闲和投票需要群组权限。请确认你仍是该群成员后重试。")
            }
            is TeamTimeUiAction.GroupSelected -> selectGroup(action.groupId)
            is TeamTimeUiAction.GroupNameChanged -> mutableState.update {
                it.copy(groupNameInput = action.value.take(80), errorMessage = null)
            }
            is TeamTimeUiAction.GroupTypeSelected -> mutableState.update {
                it.copy(groupTypeInput = action.type, errorMessage = null)
            }
            TeamTimeUiAction.CreateGroupClicked -> createGroup()
            TeamTimeUiAction.ShareBusyBlocksClicked -> shareBusyBlocks()
            TeamTimeUiAction.WithdrawSharingClicked -> withdrawSharing()
            is TeamTimeUiAction.RangeSelected -> selectRange(action.range)
            is TeamTimeUiAction.CandidatePageChanged -> mutableState.update {
                if (action.page in 0 until it.pageCount) it.copy(candidatePage = action.page) else it
            }
            is TeamTimeUiAction.DurationSelected -> if (!mutableState.value.working && action.minutes in 30..240 step 30) {
                clearCandidates()
                mutableState.update { it.copy(durationMinutes = action.minutes, errorMessage = null) }
            }
            is TeamTimeUiAction.MinAttendeesChanged -> if (!mutableState.value.working) {
                clearCandidates()
                mutableState.update {
                    it.copy(minAttendees = action.value.coerceIn(1, it.activeMemberCount.coerceAtLeast(1)), errorMessage = null)
                }
            }
            TeamTimeUiAction.QueryAvailabilityClicked -> queryAvailability()
            is TeamTimeUiAction.CandidateToggled -> toggleCandidate(action.key)
            is TeamTimeUiAction.PollTitleChanged -> mutableState.update {
                it.copy(pollTitleInput = action.value.take(120), errorMessage = null)
            }
            TeamTimeUiAction.CreatePollClicked -> createPoll()
            TeamTimeUiAction.RefreshPollsClicked -> refreshPolls()
            TeamTimeUiAction.MorePollsClicked -> nextPollCursor?.let { refreshPolls(it) }
            is TeamTimeUiAction.PollSelected -> selectPoll(action.pollId)
            is TeamTimeUiAction.VoteClicked -> vote(action.optionId)
            is TeamTimeUiAction.ConfirmClicked -> confirm(action.optionId)
            is TeamTimeUiAction.AddToScheduleClicked -> addToSchedule(action)
        }
    }

    /** 值班页只在本机判断相交区间，不触发上传或更改共享设置。 */
    internal suspend fun shiftBusyBlocks(window: TimeWindow): List<BusyBlock> = repository().myBusyBlocks(window)

    internal suspend fun membershipPort(): GroupMembershipPort? = try {
        repository().groupMembership
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    internal fun onGroupJoined(groupId: String) {
        clearSelectedGroup(groupId)
        refresh("已加入群组")
    }

    internal fun onGroupLeft(groupId: String) {
        if (mutableState.value.selectedGroupId != groupId) return
        groups = groups.filterNot { it.groupId == groupId }
        clearSelectedGroup(null)
        mutableState.update { it.copy(groups = groups.map(::toGroupUi)) }
        refresh("已退出群组，云端已撤回本组忙闲共享")
    }

    internal fun onGroupRosterChanged(groupId: String, roster: GroupMemberRoster?) {
        if (mutableState.value.selectedGroupId != groupId) return
        val role = roster?.ownRole
        if (roster == null || role == null) {
            members = emptyList()
            refresh("群组变更已确认，正在重新加载成员")
            return
        }
        groups = groups.map {
            if (it.groupId == groupId) it.copy(myRole = role.name, memberCount = roster.members.size) else it
        }
        val roles = roster.members.associate { it.memberId to it.role }
        members = members.mapNotNull { member ->
            roles[member.memberId]?.let { member.copy(role = it.name) }
        }
        publishContent(
            status = mutableState.value.status,
            selectedGroupId = groupId,
            notice = "已更新群组成员",
            clearCandidates = true,
        )
    }

    private fun clearSelectedGroup(groupId: String?) {
        actionJob?.cancel()
        members = emptyList()
        candidateDomain = emptyList()
        clearPolls()
        shareSummary = null
        selfAvailabilityStatus = null
        mutableState.update {
            it.copy(
                selectedGroupId = groupId,
                share = TeamTimeShareUi(),
                activeMemberCount = 0,
                sharingMemberCount = 0,
                minAttendees = 1,
                candidates = emptyList(),
                pollTitleInput = "",
            )
        }
    }

    private fun refresh(groupNotice: String? = null) {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            mutableState.update { it.copy(status = TeamTimeStatus.LOADING, working = true, errorMessage = null, notice = groupNotice) }
            try {
                val repository = repository()
                val activeCloudUserId = repository.currentCloudUserId()
                if (cloudUserId != null && cloudUserId != activeCloudUserId) clearSelectedGroup(null)
                cloudUserId = activeCloudUserId
                when (val groupsResult = repository.listGroups()) {
                    is CommunityResult.Success -> {
                        groups = groupsResult.value.filter { it.status == "ACTIVE" }
                        val selected = mutableState.value.selectedGroupId
                            ?.takeIf { id -> groups.any { it.groupId == id } }
                            ?: groups.firstOrNull()?.groupId
                        if (selected != mutableState.value.selectedGroupId) clearSelectedGroup(selected)
                        members = emptyList()
                        candidateDomain = emptyList()
                        shareSummary = null
                        selfAvailabilityStatus = null
                        var degraded = false
                        var degradedMessage: String? = null
                        if (selected != null) {
                            when (val membersResult = repository.listMembers(selected)) {
                                is CommunityResult.Success -> {
                                    members = membersResult.value
                                    if (groupsResult.staleness == Staleness.FRESH) {
                                        loadPolls(repository, selected)
                                    } else {
                                        clearPolls()
                                    }
                                }
                                else -> {
                                    clearPolls()
                                    degraded = true
                                    degradedMessage = resultMessage(membersResult, "成员状态不可用")
                                }
                            }
                        }
                        queryWindow = computeWindow()
                        updatePersonalBusyBlocks(repository)
                        if (!localComparisonAvailable) {
                            degraded = true
                            degradedMessage = "暂时无法读取你的课表和日程，请稍后刷新。"
                        }
                        val baseStatus = when {
                            groups.isEmpty() -> TeamTimeStatus.EMPTY
                            degraded -> TeamTimeStatus.PARTIAL
                            groupsResult.staleness == Staleness.STALE -> TeamTimeStatus.STALE
                            else -> TeamTimeStatus.CONTENT
                        }
                        publishContent(
                            status = baseStatus,
                            selectedGroupId = selected,
                            errorMessage = degradedMessage,
                            notice = groupNotice ?: if (groupsResult.staleness == Staleness.STALE) "群组列表来自本机，成员和忙闲情况需联网核对。" else null,
                            clearCandidates = true,
                        )
                    }
                    else -> {
                        clearPolls()
                        applyCloudFailure(groupsResult, "群组列表加载失败")
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                mutableState.update {
                    it.copy(
                        status = TeamTimeStatus.ERROR_RETRYABLE,
                        working = false,
                        errorMessage = "暂时无法加载组队信息，请稍后刷新。",
                    )
                }
            }
        }
    }

    private fun selectGroup(groupId: String) {
        if (mutableState.value.working || groupId == mutableState.value.selectedGroupId || groups.none { it.groupId == groupId }) return
        clearSelectedGroup(groupId)
        runCloudAction {
            val repository = repository()
            when (val result = repository.listMembers(groupId)) {
                is CommunityResult.Success -> {
                    members = result.value
                    loadPolls(repository, groupId)
                    publishContent(status = TeamTimeStatus.CONTENT, selectedGroupId = groupId, clearCandidates = true)
                }
                else -> {
                    publishContent(
                        status = TeamTimeStatus.PARTIAL,
                        selectedGroupId = groupId,
                        errorMessage = resultMessage(result, "成员状态加载失败"),
                        clearCandidates = true,
                    )
                }
            }
        }
    }

    private fun createGroup() {
        val name = mutableState.value.groupNameInput.trim()
        if (name.isEmpty()) {
            mutableState.update { it.copy(errorMessage = "请输入群组名称") }
            return
        }
        val type = mutableState.value.groupTypeInput
        runCloudAction {
            val repository = repository()
            when (val result = repository.createGroup(name, type)) {
                is CommunityResult.Success -> {
                    clearPolls()
                    mutableState.update { it.copy(groupNameInput = "", selectedGroupId = result.value.groupId) }
                    refresh()
                }
                else -> applyCloudFailure(result, "创建群组失败")
            }
        }
    }

    private fun clearCandidates() {
        candidateDomain = emptyList()
        mutableState.update { it.copy(candidates = emptyList(), candidatePage = 0) }
    }

    private fun selectRange(range: TeamTimeRange) {
        if (mutableState.value.working || range == mutableState.value.range) return
        clearCandidates()
        mutableState.update { it.copy(range = range) }
        runCloudAction {
            queryWindow = computeWindow()
            updatePersonalBusyBlocks(repository())
            publishContent(status = mutableState.value.status, notice = "已更改查询范围。需要同步忙闲时，请重新共享。")
        }
    }

    private suspend fun updatePersonalBusyBlocks(repository: TeamTimeRepository) {
        localComparisonAvailable = true
        personalBusyBlocks = try {
            repository.myBusyBlocks(shareWindow())
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            localComparisonAvailable = false
            emptyList()
        }
    }

    private fun shareBusyBlocks() {
        val groupId = mutableState.value.selectedGroupId ?: return
        runCloudAction {
            val repository = repository()
            clearCandidates()
            queryWindow = computeWindow()
            val window = shareWindow()
            val ttlSeconds = shareTtlSecondsFor(window)
            when (val result = repository.shareMyBusyBlocks(groupId, window, ttlSeconds)) {
                is CommunityResult.Success -> {
                    shareSummary = result.value
                    selfAvailabilityStatus = null
                    if (!reloadMembersBestEffort(repository, groupId)) return@runCloudAction
                    projectOwnSharingLevel(shared = true)
                    updatePersonalBusyBlocks(repository)
                    publishContent(
                        status = TeamTimeStatus.CONTENT,
                        selectedGroupId = groupId,
                        notice = "已共享 " + result.value.blockCount + " 个忙闲时段，时间精度为 30 分钟。未上传课程标题、地点或原因。",
                    )
                }
                else -> applyCloudFailure(result, "共享忙闲失败")
            }
        }
    }

    private fun withdrawSharing() {
        val groupId = mutableState.value.selectedGroupId ?: return
        runCloudAction {
            val repository = repository()
            clearCandidates()
            when (val result = repository.withdrawMyBusyBlocks(groupId)) {
                is CommunityResult.Success -> {
                    shareSummary = null
                    selfAvailabilityStatus = TeamTimeAvailabilityStatus.UNKNOWN
                    if (!reloadMembersBestEffort(repository, groupId)) return@runCloudAction
                    projectOwnSharingLevel(shared = false)
                    publishContent(
                        status = TeamTimeStatus.CONTENT,
                        selectedGroupId = groupId,
                        notice = "已撤回本群忙闲共享。你暂不计入可参加人数，请重新查询候选时段。",
                    )
                }
                is CommunityResult.Failure -> {
                    if (result.error.kind == CommunityErrorKind.NETWORK || result.error.retryable ||
                        result.error.code == "STORAGE_COMMIT_UNKNOWN"
                    ) {
                        val check = repository.listMembers(groupId)
                        if (check is CommunityResult.Success && check.staleness == Staleness.FRESH) {
                            members = check.value
                            val self = members.singleOrNull { it.isActive && it.cloudUserId == cloudUserId }
                            if (self?.sharingLevel == "NONE") {
                                shareSummary = null
                                selfAvailabilityStatus = TeamTimeAvailabilityStatus.UNKNOWN
                                publishContent(TeamTimeStatus.CONTENT, notice = "已核对，你当前未共享忙闲。")
                                return@runCloudAction
                            }
                        }
                        if (pollAccessLost(check)) {
                            applyCloudFailure(check, "请重新核对群组成员身份")
                            return@runCloudAction
                        }
                    }
                    applyCloudFailure(result, "未能确认撤回结果")
                }
                else -> applyCloudFailure(result, "撤回共享失败")
            }
        }
    }

    private fun queryAvailability() {
        val groupId = mutableState.value.selectedGroupId ?: return
        runCloudAction {
            val repository = repository()
            clearCandidates()
            queryWindow = computeWindow()
            updatePersonalBusyBlocks(repository)
            when (val result = repository.queryAvailability(
                groupId = groupId,
                window = queryWindow,
                durationMinutes = mutableState.value.durationMinutes,
                minAttendees = mutableState.value.minAttendees,
            )) {
                is CommunityResult.Success -> {
                    candidateDomain = result.value
                    val selfMemberId = members.firstOrNull { it.cloudUserId == cloudUserId }?.memberId
                    selfAvailabilityStatus = if (selfMemberId == null) {
                        null
                    } else {
                        result.value.firstNotNullOfOrNull { candidate ->
                            candidate.memberResults.firstOrNull { it.memberId == selfMemberId }?.status
                        }
                    }
                    publishContent(
                        status = TeamTimeStatus.CONTENT,
                        selectedGroupId = groupId,
                        notice = if (result.value.isEmpty()) {
                            "没有符合人数和时长要求的时段。忙闲状态未知的成员不计入空闲人数。"
                        } else {
                            "已找到 ${result.value.size} 个时段，未共享或已过期的成员不计入可参加人数。"
                        },
                    )
                }
                else -> applyCloudFailure(result, "共同空闲查询失败")
            }
        }
    }

    private fun toggleCandidate(key: String) {
        mutableState.update { state ->
            state.copy(
                candidates = state.candidates.map { candidate ->
                    if (candidate.key == key) candidate.copy(selected = !candidate.selected) else candidate
                },
            )
        }
    }

    private fun createPoll() {
        val groupId = mutableState.value.selectedGroupId ?: return
        val selectedKeys = mutableState.value.candidates.filter { it.selected }.map { it.key }.toSet()
        val selectedCandidates = candidateDomain.filter { it.key in selectedKeys }
        val title = mutableState.value.pollTitleInput.trim()
        when {
            title.isEmpty() -> {
                mutableState.update { it.copy(errorMessage = "请输入投票标题") }
                return
            }
            selectedCandidates.size !in 2..10 -> {
                mutableState.update { it.copy(errorMessage = "请选择 2–10 个候选时段") }
                return
            }
        }
        runCloudAction {
            val repository = repository()
            // 其他成员可能在选择候选后撤回共享。以原窗口和人数重查，失效时不发起投票。
            val check = repository.queryAvailability(
                groupId, queryWindow, mutableState.value.durationMinutes, mutableState.value.minAttendees,
            )
            if (check !is CommunityResult.Success) {
                clearCandidates()
                applyCloudFailure(check, "无法核对候选时段")
                return@runCloudAction
            }
            val valid = check.value.mapTo(mutableSetOf()) { it.key }
            if (selectedCandidates.any { it.key !in valid || it.startAt <= clock.instant() }) {
                clearCandidates()
                publishContent(TeamTimeStatus.CONTENT, notice = "成员忙闲或时段已变化，请重新查询后再投票。")
                return@runCloudAction
            }
            val deadline = votingDeadlineFor(selectedCandidates)
            when (val result = repository.createPoll(groupId, title, selectedCandidates, deadline)) {
                is CommunityResult.Success -> {
                    updatePoll(result.value)
                    publishContent(
                        status = TeamTimeStatus.CONTENT,
                        selectedGroupId = groupId,
                        notice = "投票已创建。确认前不会添加到日程。",
                        clearCandidates = true,
                    )
                }
                else -> applyCloudFailure(result, "创建投票失败")
            }
        }
    }

    private fun TeamTimePoll.activeSelf(): TeamTimeMember? {
        if (groupId != mutableState.value.selectedGroupId) return null
        return members.singleOrNull { it.groupId == groupId && it.isActive && it.cloudUserId == cloudUserId }
    }

    private fun TeamTimePoll.canVote() =
        status == TeamTimePollStatus.OPEN && clock.instant() < votingDeadlineAt && activeSelf() != null

    private fun TeamTimePoll.canConfirm(): Boolean {
        val self = activeSelf() ?: return false
        return status != TeamTimePollStatus.CONFIRMED &&
            (self.memberId == createdByMemberId || self.role == "OWNER" || self.role == "ADMIN")
    }

    private fun TeamTimePoll.canAddToSchedule() =
        status == TeamTimePollStatus.CONFIRMED && confirmedEventId != null && activeSelf() != null &&
            (schedule == TeamTimeScheduleState.PENDING || schedule == TeamTimeScheduleState.UNKNOWN)

    private fun vote(optionId: String) {
        val poll = pollDomain ?: return
        if (!poll.canVote() || poll.myVoteOptionId == optionId || poll.options.none { it.optionId == optionId }) return
        runCloudAction {
            val repository = repository()
            when (val result = repository.vote(poll.pollId, optionId)) {
                is CommunityResult.Success -> {
                    val updated = result.value
                    if (updated.pollId != poll.pollId || updated.groupId != poll.groupId ||
                        updated.schoolId != poll.schoolId || updated.myVoteOptionId != optionId
                    ) {
                        reconcilePoll(repository, poll)
                    } else {
                        updatePoll(updated)
                        publishContent(status = TeamTimeStatus.CONTENT, notice = "投票已更新")
                    }
                }
                else -> handlePollFailure(repository, poll, result, "投票失败")
            }
        }
    }

    private fun confirm(optionId: String) {
        val poll = pollDomain ?: return
        if (!poll.canConfirm() || poll.options.none { it.optionId == optionId }) return
        runCloudAction {
            val repository = repository()
            when (val result = repository.confirm(poll.groupId, poll.pollId, optionId)) {
                is CommunityResult.Success -> {
                    updatePoll(result.value.poll)
                    publishContent(
                        status = TeamTimeStatus.CONTENT,
                        notice = if (result.value.timelineEventId != null) "活动已确认并加入你的日程" else null,
                        errorMessage = result.value.timelineWriteError,
                    )
                }
                else -> handlePollFailure(repository, poll, result, "确认投票失败")
            }
        }
    }

    private suspend fun handlePollFailure(
        repository: TeamTimeRepository,
        poll: TeamTimePoll,
        result: CommunityResult<*>,
        message: String,
    ) {
        if (result is CommunityResult.Failure && !pollAccessLost(result) &&
            (result.error.retryable || result.error.kind == CommunityErrorKind.NETWORK ||
                result.error.kind == CommunityErrorKind.CONTRACT || result.error.code in setOf(
                    "POLL_ALREADY_CONFIRMED", "POLL_VOTING_CLOSED", "STORAGE_COMMIT_UNKNOWN",
                ))
        ) {
            reconcilePoll(repository, poll)
        } else {
            applyCloudFailure(result, message)
        }
    }

    /** 并发确认或回执丢失时只回读，绝不自动重投或用原选择覆盖实际会期。 */
    private suspend fun reconcilePoll(repository: TeamTimeRepository, poll: TeamTimePoll) {
        loadPollDetail(repository, poll.groupId, poll.pollId)
        publishContent(
            status = TeamTimeStatus.CONTENT,
            notice = when (pollDomain?.status) {
                TeamTimePollStatus.CONFIRMED -> "活动已确认，请核对最终时段和你的日程。"
                TeamTimePollStatus.CLOSED -> "投票已截止，请核对结果。"
                TeamTimePollStatus.OPEN -> "已刷新投票，请核对你的选择。"
                null -> "暂时无法核对提交结果，请联网后刷新投票。"
            },
        )
    }

    private fun addToSchedule(action: TeamTimeUiAction.AddToScheduleClicked) {
        val poll = pollDomain ?: return
        if (poll.pollId != action.pollId || poll.confirmedEventId != action.eventId || !poll.canAddToSchedule()) return
        runCloudAction {
            val repository = repository()
            if (repository.currentCloudUserId() != cloudUserId) {
                clearPolls()
                refresh()
                return@runCloudAction
            }
            val schedule = repository.addToSchedule(poll)
            updatePoll(poll.copy(schedule = schedule))
            publishContent(
                status = TeamTimeStatus.CONTENT,
                notice = when (schedule) {
                    TeamTimeScheduleState.ADDED -> "活动已加入你的日程"
                    TeamTimeScheduleState.PENDING -> "这次未能添加，请重试。"
                    TeamTimeScheduleState.UNKNOWN -> "暂时无法核对日程，请稍后重试。"
                    TeamTimeScheduleState.CONFLICT -> "已有日程与活动不符，请核对。"
                },
            )
        }
    }

    private fun refreshPolls(cursor: String? = null) {
        val groupId = mutableState.value.selectedGroupId ?: return
        runCloudAction {
            loadPolls(repository(), groupId, cursor)
            publishContent(status = mutableState.value.status)
        }
    }

    private fun selectPoll(pollId: String) {
        val groupId = mutableState.value.selectedGroupId ?: return
        if (pollSummaries.none { it.pollId == pollId }) return
        runCloudAction {
            loadPollDetail(repository(), groupId, pollId)
            publishContent(status = mutableState.value.status)
        }
    }

    private suspend fun loadPolls(repository: TeamTimeRepository, groupId: String, cursor: String? = null) {
        when (val result = repository.listPolls(groupId, cursor)) {
            is CommunityResult.Success -> {
                val previous = if (cursor == null) emptyList() else pollSummaries
                pollSummaries = (previous + result.value.polls).distinctBy { it.pollId }
                nextPollCursor = result.value.nextCursor
                pollReadError = null
                if (cursor == null) {
                    pollDomain = pollDomain?.takeIf { it.groupId == groupId }
                    pollDomain?.let { loadPollDetail(repository, groupId, it.pollId) }
                }
            }
            else -> {
                clearPolls()
                pollReadError = pollReadMessage(result)
            }
        }
    }

    private suspend fun loadPollDetail(repository: TeamTimeRepository, groupId: String, pollId: String) {
        when (val result = repository.getPoll(groupId, pollId)) {
            is CommunityResult.Success -> updatePoll(result.value)
            else -> {
                if (pollAccessLost(result)) clearPolls()
                pollDomain = null
                pollReadError = pollReadMessage(result)
            }
        }
    }

    private fun updatePoll(poll: TeamTimePoll) {
        pollDomain = poll
        val summary = poll.summary()
        pollSummaries = if (pollSummaries.any { it.pollId == summary.pollId }) {
            pollSummaries.map { if (it.pollId == summary.pollId) summary else it }
        } else {
            listOf(summary) + pollSummaries
        }
        pollReadError = null
    }

    private fun clearPolls() {
        pollDomain = null
        pollSummaries = emptyList()
        nextPollCursor = null
        pollReadError = null
        mutableState.update { it.copy(poll = null, polls = emptyList(), hasMorePolls = false, pollReadError = null) }
    }

    private fun pollAccessLost(result: CommunityResult<*>): Boolean =
        result == CommunityResult.AuthenticationRequired ||
            (result is CommunityResult.Failure && result.error.statusCode in setOf(403, 404))

    private fun pollReadMessage(result: CommunityResult<*>): String = when {
        result == CommunityResult.AuthenticationRequired -> "请登录校园云后刷新投票"
        result == CommunityResult.NotEnabled -> "当前云端暂未开启群组投票"
        pollAccessLost(result) -> "当前无法查看投票，请核对群组成员权限"
        else -> "暂时无法读取投票，请重试"
    }

    private fun runCloudAction(block: suspend () -> Unit) {
        if (mutableState.value.working) return
        actionJob?.cancel()
        mutableState.update { it.copy(working = true, errorMessage = null, notice = null) }
        actionJob = viewModelScope.launch {
            try {
                block()
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                mutableState.update {
                    it.copy(
                        status = TeamTimeStatus.ERROR_RETRYABLE,
                        working = false,
                        errorMessage = "暂时无法核对操作结果，请刷新后重试。",
                    )
                }
            }
        }
    }

    private suspend fun reloadMembersBestEffort(repository: TeamTimeRepository, groupId: String): Boolean {
        val result = repository.listMembers(groupId)
        if (result is CommunityResult.Success) members = result.value
        if (pollAccessLost(result)) {
            applyCloudFailure(result, "请重新核对群组成员身份")
            return false
        }
        return true
    }

    private fun projectOwnSharingLevel(shared: Boolean) {
        val selfId = cloudUserId ?: return
        members = members.map { member ->
            if (member.cloudUserId == selfId) {
                member.copy(sharingLevel = if (shared) "BUSY_BLOCKS_30MIN" else "NONE")
            } else {
                member
            }
        }
    }

    private fun publishContent(
        status: TeamTimeStatus,
        selectedGroupId: String? = mutableState.value.selectedGroupId,
        errorMessage: String? = null,
        notice: String? = null,
        clearCandidates: Boolean = false,
    ) {
        val repositoryZone = zoneOrDefault()
        if (clearCandidates) candidateDomain = emptyList()
        val self = members.firstOrNull { it.cloudUserId == cloudUserId }
        val activeMembers = members.filter { it.isActive }
        val otherSharingCount = activeMembers.count { it != self && it.sharesBusyBlocks }
        val summary = shareSummary
        val now = clock.instant()
        val summaryActive = summary != null && summary.expiresAt.isAfter(now)
        val summaryExpired = summary != null && !summaryActive
        val querySaysShared = when (selfAvailabilityStatus) {
            TeamTimeAvailabilityStatus.AVAILABLE,
            TeamTimeAvailabilityStatus.BUSY -> true
            TeamTimeAvailabilityStatus.UNKNOWN -> false
            null -> null
        }
        val shared = when {
            summaryExpired -> false
            querySaysShared != null -> querySaysShared
            summary != null -> summaryActive
            else -> self?.sharesBusyBlocks == true
        }
        val sharingCount = otherSharingCount + if (shared && self?.isActive == true) 1 else 0
        val shareStatusLabel = when {
            shared -> "已按 30 分钟共享忙闲情况"
            summaryExpired -> "共享已过期"
            selfAvailabilityStatus == TeamTimeAvailabilityStatus.UNKNOWN -> "未共享或已过期"
            else -> "未共享忙闲"
        }
        val shareDetailLabel = when {
            shared -> "群内 " + sharingCount + "/" + activeMembers.size + " 名成员已共享；查询只返回忙/闲/未知状态"
            summaryExpired -> "你的共享已过期，暂不计入可参加人数。可重新共享。"
            selfAvailabilityStatus == TeamTimeAvailabilityStatus.UNKNOWN -> "你的忙闲状态为未知，暂不计入可参加人数。可重新共享。"
            else -> "未共享时你在交集中显示为未知；绝不会被当成空闲"
        }
        val shareUi = TeamTimeShareUi(
            shared = shared,
            statusLabel = shareStatusLabel,
            detailLabel = shareDetailLabel,
            blockCount = summary?.blockCount ?: personalBusyBlocks.size,
            expiresLabel = summary?.expiresAt?.let { formatInstant(it, repositoryZone) },
            canWithdraw = shared || self?.sharesBusyBlocks == true,
        )
        mutableState.update { state ->
            val selectedKeys = state.candidates.filter { it.selected }.mapTo(mutableSetOf()) { it.key }
            state.copy(
                status = status,
                groups = groups.map(::toGroupUi),
                selectedGroupId = selectedGroupId,
                minAttendees = state.minAttendees.coerceIn(1, (activeMembers.size.takeIf { it > 0 } ?: 1)),
                activeMemberCount = activeMembers.size,
                sharingMemberCount = sharingCount,
                share = shareUi,
                localBusyBlockCount = personalBusyBlocks.size,
                localComparisonAvailable = localComparisonAvailable,
                queryWindowLabel = formatWindow(queryWindow, repositoryZone),
                shareWindowLabel = formatWindow(shareWindow(), repositoryZone),
                candidatePage = if (candidateDomain.isEmpty()) 0 else state.candidatePage,
                candidates = candidateDomain.map { candidate ->
                    toCandidateUi(candidate, repositoryZone, candidate.key in selectedKeys)
                },
                poll = pollDomain?.takeIf { it.groupId == selectedGroupId }?.let { toPollUi(it, repositoryZone) },
                polls = pollSummaries.map { poll ->
                    TeamTimePollSummaryUi(
                        poll.pollId, poll.title, poll.status.label(), poll.lastConflictDetectedAt != null, poll.schedule,
                    )
                },
                hasMorePolls = nextPollCursor != null,
                pollReadError = pollReadError,
                working = false,
                errorMessage = errorMessage,
                notice = notice,
            )
        }
    }

    private fun toGroupUi(group: TeamTimeGroup): TeamTimeGroupUi = TeamTimeGroupUi(
        id = group.groupId,
        name = group.name,
        typeLabel = when (group.type) {
            "study" -> "学习"
            "dorm" -> "宿舍"
            "club" -> "社团"
            "project" -> "项目"
            else -> group.type
        },
        memberCount = group.memberCount,
        type = group.type,
        roleLabel = when (group.myRole) {
            "OWNER" -> "群主"
            "ADMIN" -> "管理员"
            else -> "成员"
        },
    )

    private fun toCandidateUi(candidate: TeamTimeCandidate, zone: ZoneId, selected: Boolean): TeamTimeCandidateUi {
        val conflicts = personalBusyBlocks.any { it.start.isBefore(candidate.endAt) && it.end.isAfter(candidate.startAt) }
        return TeamTimeCandidateUi(
            key = candidate.key,
            timeLabel = formatRange(candidate.startAt, candidate.endAt, zone),
            quorumLabel = "可参加 " + candidate.availableMemberCount + "/" + candidate.totalMemberCount + " · 忙碌 " + candidate.busyMemberCount,
            unknownLabel = candidate.unknownMemberCount.takeIf { it > 0 }?.let { "未知 " + it + " 人（不计入可参加）" },
            personalLabel = when {
                !localComparisonAvailable -> "暂时无法核对本机课表和日程"
                conflicts -> "与本机课表或日程冲突"
                else -> "本机课表和日程无冲突"
            },
            personalConflicts = conflicts,
            selected = selected,
        )
    }

    private fun toPollUi(poll: TeamTimePoll, zone: ZoneId): TeamTimePollUi = TeamTimePollUi(
        pollId = poll.pollId,
        title = poll.title,
        status = poll.status,
        statusLabel = poll.status.label(),
        deadlineLabel = "截止 " + formatInstant(poll.votingDeadlineAt, zone),
        options = poll.options.map { option ->
            TeamTimePollOptionUi(
                optionId = option.optionId,
                timeLabel = formatRange(option.startAt, option.endAt, zone),
                voteLabel = option.voteCount.toString() + " 票",
                mine = poll.myVoteOptionId == option.optionId,
                confirmed = poll.confirmedOptionId == option.optionId,
            )
        },
        confirmedEventId = poll.confirmedEventId,
        canVote = poll.canVote(),
        canConfirm = poll.canConfirm(),
        schedule = poll.schedule,
        canAddToSchedule = poll.canAddToSchedule(),
        lastConflictDetectedLabel = poll.lastConflictDetectedAt?.let { conflictTimeFormatter.withZone(zone).format(it) },
    )

    private fun TeamTimePollStatus.label(): String = when (this) {
        TeamTimePollStatus.OPEN -> "投票中"
        TeamTimePollStatus.CLOSED -> "已截止待确认"
        TeamTimePollStatus.CONFIRMED -> "已确认"
    }

    private fun applyCloudFailure(result: CommunityResult<*>, prefix: String) {
        if (pollAccessLost(result)) clearPolls()
        val status = when (result) {
            CommunityResult.AuthenticationRequired -> TeamTimeStatus.NEEDS_LOGIN
            CommunityResult.NotEnabled -> TeamTimeStatus.UNSUPPORTED
            is CommunityResult.Disabled -> TeamTimeStatus.UNSUPPORTED
            is CommunityResult.Failure -> statusForError(result.error)
            is CommunityResult.Success -> TeamTimeStatus.ERROR_TERMINAL
        }
        mutableState.update {
            it.copy(
                status = status,
                working = false,
                errorMessage = resultMessage(result, prefix),
            )
        }
    }

    private fun statusForError(error: CommunityError): TeamTimeStatus = when {
        error.kind == CommunityErrorKind.NETWORK -> TeamTimeStatus.OFFLINE
        error.statusCode == 403 || error.code.contains("PERMISSION") -> TeamTimeStatus.NEEDS_PERMISSION
        error.retryable -> TeamTimeStatus.ERROR_RETRYABLE
        else -> TeamTimeStatus.ERROR_TERMINAL
    }

    private fun resultMessage(result: CommunityResult<*>, prefix: String): String = when (result) {
        CommunityResult.AuthenticationRequired -> "需要登录校园云账号后才能使用组队找时间"
        CommunityResult.NotEnabled -> "社区协作能力尚未启用；组队找时间不可用"
        is CommunityResult.Disabled -> "当前云端尚未开启群组功能"
        is CommunityResult.Failure -> when {
            result.error.statusCode == 403 -> "请核对你在群组中的身份和操作权限。"
            result.error.statusCode == 404 -> "找不到对应群组或投票，请刷新后核对。"
            result.error.kind == CommunityErrorKind.NETWORK -> "暂时无法连接校园云，请联网后刷新核对。"
            result.error.code == "STORAGE_COMMIT_UNKNOWN" -> "暂时无法确认是否已保存，请先刷新核对。"
            else -> "$prefix，请刷新后重试。"
        }
        is CommunityResult.Success -> prefix
    }

    private suspend fun repository(): TeamTimeRepository = repositoryReady.await()

    private fun emit(effect: TeamTimeUiEffect) {
        check(mutableEffects.tryEmit(effect)) { "组队找时间事件缓冲已满" }
    }

    private fun computeWindow(): TimeWindow {
        val step = 1_800L
        val now = clock.instant().epochSecond
        val aligned = Math.floorDiv(now, step) * step
        val start = Instant.ofEpochSecond(aligned + step)
        return when (mutableState.value.range) {
            TeamTimeRange.NEXT_DAY -> TimeWindow(start, start.plusSeconds(24L * 3600L))
            TeamTimeRange.NEXT_SEVEN_DAYS -> TimeWindow(start, start.plusSeconds(7L * 24L * 3600L))
            TeamTimeRange.NEXT_WEEK -> {
                val zone = zoneOrDefault()
                val monday = clock.instant().atZone(zone).toLocalDate().with(TemporalAdjusters.next(DayOfWeek.MONDAY))
                TimeWindow(monday.atStartOfDay(zone).toInstant(), monday.plusWeeks(1).atStartOfDay(zone).toInstant())
            }
        }
    }

    // 云端以到期时间控制整份共享。查询下周时也需覆盖到下周开始前的忙碌，避免本周被误报为空闲。
    private fun shareWindow(): TimeWindow {
        if (mutableState.value.range != TeamTimeRange.NEXT_WEEK) return queryWindow
        val start = Instant.ofEpochSecond((Math.floorDiv(clock.instant().epochSecond, 1800L) + 1) * 1800L)
        return TimeWindow(minOf(start, queryWindow.start), queryWindow.end)
    }

    /** TTL 以本次上传时刻到查询窗终点的真实秒数计算，保证窗口末端不越出分享生命周期。 */
    private fun shareTtlSecondsFor(window: TimeWindow): Int {
        val seconds = window.end.epochSecond - clock.instant().epochSecond
        require(seconds in 1_800L..7_776_000L) { "分享 TTL 必须在契约允许范围内" }
        return seconds.toInt()
    }

    private fun votingDeadlineFor(candidates: List<TeamTimeCandidate>): Instant {
        val earliest = candidates.minOf { it.startAt }
        val now = clock.instant()
        val preferred = earliest.minusSeconds(300)
        return when {
            preferred.isAfter(now.plusSeconds(30)) -> preferred
            earliest.isAfter(now.plusSeconds(60)) -> now.plusSeconds(30)
            else -> earliest
        }
    }

    private fun zoneOrDefault(): ZoneId = repositoryZone ?: ZoneId.of("Asia/Shanghai")

    private fun formatWindow(window: TimeWindow, zone: ZoneId): String =
        formatInstant(window.start, zone) + " 至 " + formatInstant(window.end, zone)

    private fun formatRange(start: Instant, end: Instant, zone: ZoneId): String =
        formatInstant(start, zone) + "–" + timeFormatter.withZone(zone).format(end)

    private fun formatInstant(instant: Instant, zone: ZoneId): String =
        dateTimeFormatter.withZone(zone).format(instant)

    companion object {
        private val dateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")
        private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
        private val conflictTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

        fun factory(
            repositoryFactory: suspend () -> TeamTimeRepository,
            clock: Clock = Clock.systemUTC(),
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(TeamTimeViewModel::class.java))
                return TeamTimeViewModel(repositoryFactory = repositoryFactory, clock = clock) as T
            }
        }
    }
}
