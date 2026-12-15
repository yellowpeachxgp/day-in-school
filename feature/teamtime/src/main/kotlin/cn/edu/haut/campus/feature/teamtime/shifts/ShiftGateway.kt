package cn.edu.haut.campus.feature.teamtime.shifts

import cn.edu.haut.campus.core.community.CommunityClient
import cn.edu.haut.campus.core.community.CommunityErrorKind
import cn.edu.haut.campus.core.community.CommunityFeatureGate
import cn.edu.haut.campus.core.community.CommunityResult
import cn.edu.haut.campus.core.community.CommunitySessionSnapshot
import cn.edu.haut.campus.core.community.GroupMembershipPort
import cn.edu.haut.campus.core.community.exportGroupShiftWeek
import cn.edu.haut.campus.core.community.getGroupShiftWeek
import cn.edu.haut.campus.core.community.getGroupShifts
import cn.edu.haut.campus.core.community.submitGroupShift
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.model.Staleness
import cn.edu.haut.campus.core.timeline.BusyBlock
import cn.edu.haut.campus.core.timeline.TimeWindow
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.CancellationException

internal enum class ShiftFailure {
    LOGIN, DENIED, UNAVAILABLE, OFFLINE, CHANGED, INVALID, RETRY, UNKNOWN,
}

internal class ShiftException(val failure: ShiftFailure) : Exception()

internal interface ShiftGateway {
    suspend fun read(monday: LocalDate): ShiftBoard
    suspend fun submit(call: ShiftCall)
    suspend fun export(board: ShiftBoard): String
}

internal suspend fun createShiftGateway(
    active: ActiveSession,
    membership: GroupMembershipPort,
    group: String,
    busyBlocks: suspend (TimeWindow) -> List<BusyBlock>,
): ShiftGateway {
    val repository = active.repository
    val identity = repository.cloudIdentityRepository
    val expected = identity.snapshotCloudIdentitySession() ?: throw ShiftException(ShiftFailure.LOGIN)
    val wipe = repository.profileDataWiper
    val generation = wipe.wipeState.value.generation
    suspend fun current(): Boolean =
        expected.profileId == active.profileId && repository.isSessionActive &&
            repository.sessionGeneration == active.generation && wipe.isConfiguredForShare(generation) == true &&
            identity.isCloudIdentitySnapshotCurrent(expected)
    val client = CommunityClient(
        baseUrl = expected.apiBaseUrl,
        scope = repository.currentAccountScope,
        sessionSnapshotProvider = {
            val access = if (current()) identity.resolveCommunityAccessToken(expected) else null
            CommunitySessionSnapshot(access?.takeIf { it.isNotBlank() && current() }, null)
        },
        featureGate = CommunityFeatureGate.ENABLED,
    )
    return CommunityShiftGateway(client, membership, group, active.school.id.value, busyBlocks, ::current)
}

internal class CommunityShiftGateway(
    private val client: CommunityClient,
    private val membership: GroupMembershipPort,
    private val group: String,
    private val school: String,
    private val busyBlocks: suspend (TimeWindow) -> List<BusyBlock>,
    private val current: suspend () -> Boolean,
    private val clock: Clock = Clock.systemUTC(),
) : ShiftGateway {
    private suspend fun guard() {
        if (!current()) throw ShiftException(ShiftFailure.LOGIN)
    }

    override suspend fun read(monday: LocalDate): ShiftBoard {
        guard()
        val data = client.getGroupShifts(group).checked().data
        val roster = membership.roster(group).checked()
        val org = ShiftCodec.organization(requireNotNull(data), group, school, roster)
        val week = if (monday in org.weeks) {
            val raw = client.getGroupShiftWeek(group, monday).checked()
            ShiftCodec.week(requireNotNull(raw.data), org, monday, clock.instant())
        } else null
        val conflicts = if (week == null) emptySet() else try {
            val blocks = busyBlocks(TimeWindow(
                monday.atStartOfDay(beijing).toInstant(), monday.plusWeeks(1).atStartOfDay(beijing).toInstant(),
            ))
            week.slots.filter { slot ->
                blocks.any { it.start < slot.time(monday, slot.end) && it.end > slot.time(monday) }
            }.mapTo(mutableSetOf()) { it.id }
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            null
        }
        guard()
        return ShiftBoard(org, monday, week, roster, conflicts)
    }

    override suspend fun submit(call: ShiftCall) {
        guard()
        require(call.group == group)
        val receipt = client.submitGroupShift(group, call.week, call.command, call.key).checked(write = true)
        guard()
        try {
            ShiftCodec.receipt(requireNotNull(receipt.data), call)
        } catch (_: IllegalArgumentException) {
            throw ShiftException(ShiftFailure.UNKNOWN)
        }
    }

    override suspend fun export(board: ShiftBoard): String {
        guard()
        require(board.org.group == group && board.org.manager && board.week?.status == "CLOSED")
        val raw = client.exportGroupShiftWeek(group, board.monday).checked()
        val content = ShiftCodec.export(requireNotNull(raw.data), board)
        guard()
        return content
    }
}

internal fun <T> CommunityResult<T>.checked(write: Boolean = false): T = when (this) {
    is CommunityResult.Success -> {
        if (staleness != Staleness.FRESH) throw ShiftException(ShiftFailure.OFFLINE)
        value
    }
    is CommunityResult.Disabled, CommunityResult.NotEnabled -> throw ShiftException(ShiftFailure.UNAVAILABLE)
    CommunityResult.AuthenticationRequired -> throw ShiftException(ShiftFailure.LOGIN)
    is CommunityResult.Failure -> throw ShiftException(when {
        error.statusCode == 401 -> ShiftFailure.LOGIN
        error.statusCode == 403 -> ShiftFailure.DENIED
        error.statusCode == 409 -> ShiftFailure.CHANGED
        error.statusCode == 404 || error.statusCode == 501 -> ShiftFailure.UNAVAILABLE
        write && (error.statusCode == null || error.statusCode == 408 || (error.statusCode ?: 0) >= 500 ||
            error.code == "STORAGE_COMMIT_UNKNOWN" || error.kind == CommunityErrorKind.CONTRACT) -> ShiftFailure.UNKNOWN
        error.kind == CommunityErrorKind.NETWORK -> ShiftFailure.OFFLINE
        error.statusCode == 400 || error.kind == CommunityErrorKind.CONTRACT -> ShiftFailure.INVALID
        else -> ShiftFailure.RETRY
    })
}
