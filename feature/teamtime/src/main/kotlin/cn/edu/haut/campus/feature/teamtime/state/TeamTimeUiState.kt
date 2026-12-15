package cn.edu.haut.campus.feature.teamtime.state

import androidx.compose.runtime.Immutable
import cn.edu.haut.campus.feature.teamtime.TeamTimePollStatus
import cn.edu.haut.campus.feature.teamtime.TeamTimeScheduleState

/** 阶段 S 统一 11 态矩阵。 */
enum class TeamTimeStatus {
    LOADING,
    EMPTY,
    CONTENT,
    PARTIAL,
    STALE,
    ERROR_RETRYABLE,
    ERROR_TERMINAL,
    NEEDS_PERMISSION,
    NEEDS_LOGIN,
    OFFLINE,
    UNSUPPORTED,
}

enum class TeamTimeRange { NEXT_DAY, NEXT_SEVEN_DAYS, NEXT_WEEK }

@Immutable
data class TeamTimeGroupUi(
    val id: String,
    val name: String,
    val typeLabel: String,
    val memberCount: Int,
    val roleLabel: String,
    val type: String = "study",
)

@Immutable
data class TeamTimeShareUi(
    val shared: Boolean = false,
    val statusLabel: String = "未共享忙闲",
    val detailLabel: String = "只有点按共享后，才会上传忙闲情况。时间精度为 30 分钟。",
    val blockCount: Int = 0,
    val expiresLabel: String? = null,
    val canWithdraw: Boolean = shared,
)

@Immutable
data class TeamTimeCandidateUi(
    val key: String,
    val timeLabel: String,
    val quorumLabel: String,
    val unknownLabel: String?,
    val personalLabel: String,
    val personalConflicts: Boolean,
    val selected: Boolean,
)

@Immutable
data class TeamTimePollOptionUi(
    val optionId: String,
    val timeLabel: String,
    val voteLabel: String,
    val mine: Boolean,
    val confirmed: Boolean,
)

@Immutable
data class TeamTimePollUi(
    val pollId: String,
    val title: String,
    val status: TeamTimePollStatus,
    val statusLabel: String,
    val deadlineLabel: String,
    val options: List<TeamTimePollOptionUi>,
    val confirmedEventId: String?,
    val lastConflictDetectedLabel: String? = null,
    val canVote: Boolean = false,
    val canConfirm: Boolean = false,
    val schedule: TeamTimeScheduleState? = null,
    val canAddToSchedule: Boolean = false,
)

@Immutable
data class TeamTimePollSummaryUi(
    val pollId: String,
    val title: String,
    val statusLabel: String,
    val hasConflict: Boolean,
    val schedule: TeamTimeScheduleState? = null,
)

/** 组队找时间不可变渲染快照；只包含聚合计数与个人本机对照，不包含他人原始忙闲块。 */
@Immutable
data class TeamTimeUiState(
    val status: TeamTimeStatus,
    val groups: List<TeamTimeGroupUi> = emptyList(),
    val selectedGroupId: String? = null,
    val groupNameInput: String = "",
    val groupTypeInput: String = "study",
    val pollTitleInput: String = "",
    val durationMinutes: Int = 60,
    val minAttendees: Int = 1,
    val activeMemberCount: Int = 0,
    val sharingMemberCount: Int = 0,
    val share: TeamTimeShareUi = TeamTimeShareUi(),
    val localBusyBlockCount: Int = 0,
    val localComparisonAvailable: Boolean = true,
    val range: TeamTimeRange = TeamTimeRange.NEXT_SEVEN_DAYS,
    val queryWindowLabel: String = "",
    val shareWindowLabel: String = "",
    val candidatePage: Int = 0,
    val candidates: List<TeamTimeCandidateUi> = emptyList(),
    val poll: TeamTimePollUi? = null,
    val working: Boolean = false,
    val errorMessage: String? = null,
    val notice: String? = null,
    val polls: List<TeamTimePollSummaryUi> = emptyList(),
    val hasMorePolls: Boolean = false,
    val pollReadError: String? = null,
) {
    val pageCount: Int get() = (candidates.size + PAGE_SIZE - 1) / PAGE_SIZE
    val visibleCandidates: List<TeamTimeCandidateUi> get() = candidates.drop(candidatePage * PAGE_SIZE).take(PAGE_SIZE)
    val selectedCandidateCount: Int get() = candidates.count { it.selected }
    val canCreatePoll: Boolean get() = selectedCandidateCount in 2..10 && pollTitleInput.isNotBlank() && !working

    private companion object {
        const val PAGE_SIZE = 8
    }
}
