package cn.edu.haut.campus.feature.dorm

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import cn.edu.haut.campus.core.community.GroupMemberRoster
import cn.edu.haut.campus.core.model.Staleness
import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.feature.dorm.state.DormScreenStatus
import cn.edu.haut.campus.feature.dorm.state.DormTab
import cn.edu.haut.campus.feature.dorm.state.DormUiAction
import cn.edu.haut.campus.feature.dorm.state.DormUiState
import cn.edu.haut.campus.feature.dorm.state.DutyLeaveKey
import cn.edu.haut.campus.feature.dorm.state.DutyRotaDraft
import cn.edu.haut.campus.feature.dorm.state.LedgerEntryDraft
import cn.edu.haut.campus.feature.dorm.state.RepairDraft
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** 宿舍协作状态 holder；只通过 DormCollaborationPort/DormUtilityStatusPort 读取当前 Profile 授权数据。 */
class DormViewModel(
    private val port: DormCollaborationPort,
    private val utilityStatusPort: DormUtilityStatusPort,
    private val schoolId: String,
    private val clock: Clock = Clock.systemUTC(),
    private val currentCloudUserId: suspend () -> String? = { null },
    initialGroupId: String? = null,
    private val ledgerJournal: (String?, String) -> DormLedgerJournal = inMemoryLedgerJournals(),
) : ViewModel() {
    private val mutableState = MutableStateFlow(DormUiState())
    val uiState: StateFlow<DormUiState> = mutableState.asStateFlow()
    internal var requestedGroupId: String? = initialGroupId
        private set
    private var refreshSequence = 0L
    private val deliberateMutationKeys = mutableMapOf<String, String>()

    init {
        viewModelScope.launch {
            utilityStatusPort.reminders().collect { reminders ->
                mutableState.update { it.copy(utilityReminders = reminders) }
            }
        }
        refresh()
    }

    fun dispatch(action: DormUiAction) {
        when (action) {
            DormUiAction.Refresh -> if (!mutableState.value.actionInFlight) refresh()
            DormUiAction.OpenLogin -> Unit
            is DormUiAction.RetryPart -> {
                val state = mutableState.value
                if (!state.loading && !state.actionInFlight && action.part in state.snapshot?.failedParts.orEmpty()) {
                    refresh(retry = action.part)
                }
            }
            DormUiAction.Back -> Unit // Route 消费返回；ViewModel 不持有导航。
            is DormUiAction.SelectTab -> mutableState.update { it.copy(selectedTab = action.tab) }
            is DormUiAction.SelectGroup -> {
                val state = mutableState.value
                if (!state.actionInFlight && state.snapshot?.groups?.any { it.groupId == action.groupId } == true &&
                    state.snapshot?.selectedGroupId != action.groupId) {
                    clearGroupDetails()
                    refresh(preferredGroupId = action.groupId)
                }
            }
            is DormUiAction.UpdateNewGroupName -> mutableState.update { it.copy(newGroupName = action.value.take(80)) }
            DormUiAction.CreateDormGroup -> createDormGroup()
            is DormUiAction.UpdateLedgerDraft -> updateLedgerDraft(action.draft)
            DormUiAction.ReviewEqualSplit -> updateLedgerDraft(mutableState.value.ledgerDraft, review = true)
            DormUiAction.SubmitLedgerEntry -> submitLedgerEntry()
            is DormUiAction.FinishLedgerReview -> finishLedgerReview(action.requestId)
            is DormUiAction.ReverseLedgerEntry -> reverseLedgerEntry(action.entryId)
            DormUiAction.ProposeSettlement -> proposeSettlement()
            is DormUiAction.ConfirmSettlement -> confirmSettlement(action.settlementId)
            is DormUiAction.CancelSettlement -> cancelSettlement(action.settlementId)
            is DormUiAction.UpdateDutyRotaDraft -> mutableState.update { it.copy(dutyRotaDraft = action.draft) }
            DormUiAction.CreateDutyRota -> createDutyRota()
            is DormUiAction.CompleteDutyTask -> completeDutyTask(action.taskId)
            is DormUiAction.ConfirmDutyTask -> confirmDutyTask(action.taskId)
            is DormUiAction.UpdateLeaveReason -> updateLeaveReason(action.key, action.reason)
            is DormUiAction.SkipDutyTask -> skipDutyTask(action.key)
            is DormUiAction.RequestDutySwap -> requestDutySwap(action.taskId, action.targetMemberId)
            is DormUiAction.ResolveDutySwap -> resolveDutySwap(action.swapId, action.action)
            is DormUiAction.UpdateRepairDraft -> mutableState.update { it.copy(repairDraft = action.draft) }
            DormUiAction.SubmitRepairTicket -> submitRepairTicket()
            is DormUiAction.TransitionRepair -> transitionRepair(action.repairId, action.toStatus)
            is DormUiAction.ReviewRepair -> reviewRepair(action.repairId, action.rating)
            DormUiAction.OpenElectricity -> Unit // Route 消费导航。
            DormUiAction.ConsumeNotice -> mutableState.update { it.copy(notice = null) }
        }
    }

    private fun refresh(preferredGroupId: String? = null, notice: String? = null, retry: DormPart? = null) {
        val requestSequence = ++refreshSequence
        val previous = mutableState.value.snapshot
        val selected = preferredGroupId ?: previous?.selectedGroupId ?: requestedGroupId
        requestedGroupId = selected
        mutableState.update {
            it.copy(
                loading = true,
                retrying = retry,
                status = if (retry != null) it.status else DormScreenStatus.LOADING,
                statusDetail = if (retry == null) null else it.statusDetail,
                statusRetryable = false,
                notice = notice ?: it.notice,
            )
        }
        viewModelScope.launch {
            try {
                val before = currentCloudUserId()
                val snapshot = if (retry != null && previous != null && before == mutableState.value.currentCloudUserId) {
                    port.retryPart(schoolId, previous, retry)
                } else port.loadSnapshot(schoolId, selected)
                val status = when {
                    snapshot.groups.isEmpty() -> DormScreenStatus.EMPTY
                    snapshot.staleness == Staleness.STALE -> DormScreenStatus.STALE
                    snapshot.partialWarnings.isNotEmpty() -> DormScreenStatus.PARTIAL
                    else -> DormScreenStatus.CONTENT
                }
                // 本机核账记录无法读取时只暂停手工记账，仍可查阅群账本。
                val review = runCatching {
                    snapshot.selectedGroupId?.let { ledgerJournal(before, it).pending() }
                }.onFailure { if (it is CancellationException) throw it }
                val userId = currentCloudUserId()
                if (requestSequence != refreshSequence) return@launch
                if (before != userId) throw DormCollaborationException(
                    DormErrorKind.AUTHENTICATION_REQUIRED, "账号已更换，请重新打开宿舍协作",
                )
                if (previous?.selectedGroupId != null && (snapshot.selectedGroupId != previous.selectedGroupId ||
                        userId != mutableState.value.currentCloudUserId)) clearGroupDetails()
                requestedGroupId = snapshot.selectedGroupId
                val groupIds = snapshot.groups.map { it.groupId }.toSet()
                mutableState.update {
                    val pending = review.getOrElse { _ -> it.ledgerReviewId }
                    it.copy(
                        loading = false,
                        status = status,
                        retrying = null,
                        statusDetail = when (status) {
                            DormScreenStatus.EMPTY -> "当前账号还没有宿舍群组。创建后邀请室友加入即可开始协作。"
                            DormScreenStatus.PARTIAL -> snapshot.partialWarnings.joinToString("；")
                            else -> null
                        },
                        snapshot = snapshot,
                        ledgerReviewId = pending,
                        ledgerReviewUnavailable = review.isFailure,
                        ledgerDraft = if (pending == it.ledgerReviewId) it.ledgerDraft else LedgerEntryDraft(),
                        currentCloudUserId = userId,
                        leaveReasons = if (userId == it.currentCloudUserId) {
                            it.leaveReasons.filterKeys { key -> key.groupId in groupIds }
                        } else {
                            emptyMap()
                        },
                        notice = notice,
                    )
                }
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                if (requestSequence == refreshSequence) applyError(error)
            }
        }
    }

    internal fun onLoginRequired() {
        refreshSequence++
        applyError(DormCollaborationException(DormErrorKind.AUTHENTICATION_REQUIRED, "请重新登录校园云"))
    }

    internal fun onCollaborationChanged(message: String) {
        if (!mutableState.value.actionInFlight) refresh(notice = message)
    }

    internal fun onGroupJoined(groupId: String) {
        clearGroupDetails()
        refresh(preferredGroupId = groupId, notice = "已加入宿舍群组")
    }

    internal fun onGroupLeft(groupId: String) {
        mutableState.update { state ->
            state.copy(leaveReasons = state.leaveReasons.filterKeys { it.groupId != groupId })
        }
        val snapshot = mutableState.value.snapshot ?: return
        if (snapshot.selectedGroupId != groupId) return
        requestedGroupId = null
        clearGroupDetails(snapshot.groups.filterNot { it.groupId == groupId })
        refresh(notice = "已退出此宿舍群组")
    }

    internal fun onGroupRosterChanged(groupId: String, roster: GroupMemberRoster?) {
        if (mutableState.value.snapshot?.selectedGroupId != groupId) return
        mutableState.update { state ->
            val snapshot = state.snapshot ?: return@update state
            val role = roster?.ownRole ?: return@update state
            state.copy(snapshot = snapshot.copy(groups = snapshot.groups.map { group ->
                if (group.groupId == groupId) group.copy(myRole = role.name, memberCount = roster.members.size) else group
            }))
        }
        refresh(preferredGroupId = groupId, notice = "已更新群组成员")
    }

    private fun clearGroupDetails(groups: List<DormGroupSummary>? = null) {
        mutableState.update { state ->
            state.copy(
                snapshot = DormSnapshot(groups = groups ?: state.snapshot?.groups.orEmpty(), selectedGroupId = null),
                ledgerDraft = LedgerEntryDraft(),
                ledgerReviewId = null,
                actionInFlight = false,
                dutyRotaDraft = DutyRotaDraft(),
                repairDraft = RepairDraft(),
            )
        }
    }

    private fun applyError(error: Throwable) {
        val dormError = error as? DormCollaborationException ?: DormCollaborationException(
            DormErrorKind.SERVER,
            error.message ?: "宿舍协作加载失败",
            retryable = true,
            cause = error,
        )
        val status = when (dormError.kind) {
            DormErrorKind.AUTHENTICATION_REQUIRED -> DormScreenStatus.NEEDS_LOGIN
            DormErrorKind.PERMISSION_DENIED -> DormScreenStatus.NEEDS_PERMISSION
            DormErrorKind.FEATURE_DISABLED, DormErrorKind.UNSUPPORTED -> DormScreenStatus.UNSUPPORTED
            DormErrorKind.NETWORK -> DormScreenStatus.OFFLINE
            DormErrorKind.SERVER -> if (dormError.retryable) DormScreenStatus.ERROR_RETRYABLE else DormScreenStatus.ERROR_NON_RETRYABLE
            DormErrorKind.CONTRACT, DormErrorKind.VALIDATION -> DormScreenStatus.ERROR_NON_RETRYABLE
        }
        val revoked = status == DormScreenStatus.NEEDS_LOGIN || status == DormScreenStatus.NEEDS_PERMISSION
        if (revoked) deliberateMutationKeys.clear()
        mutableState.update { old ->
            val safe = if (revoked) DormUiState(utilityReminders = old.utilityReminders) else old
            safe.copy(
                loading = false,
                retrying = null,
                status = status,
                statusDetail = when (status) {
                    DormScreenStatus.NEEDS_LOGIN -> "请登录校园云，回来后会重新核对宿舍成员身份。"
                    DormScreenStatus.NEEDS_PERMISSION -> "当前身份无权查看，请核对群组成员资格。"
                    DormScreenStatus.OFFLINE -> "连接中断，请联网后核对最新结果。"
                    else -> if (dormError.kind == DormErrorKind.UNSUPPORTED) dormError.message else "操作结果待核对，请刷新后再决定是否重试。"
                },
                statusRetryable = dormError.retryable,
            )
        }
    }

    private fun createDormGroup() {
        val name = mutableState.value.newGroupName.trim()
        if (name.isBlank()) {
            mutableState.update { it.copy(notice = "请先填写宿舍群组名称") }
            return
        }
        val retry = retryTokenForPayload("dorm-group", schoolId, name)
        runMutation("已创建宿舍群组", retry.payloadKey) {
            val group = port.createDormGroup(
                schoolId = schoolId,
                name = name,
                description = null,
                idempotencyKey = retry.idempotencyKey,
            )
            check(group.schoolId == schoolId)
            requestedGroupId = group.groupId
        }
    }

    private fun updateLedgerDraft(draft: LedgerEntryDraft, review: Boolean = false) {
        mutableState.update { state ->
            if (state.actionInFlight || state.loading || state.ledgerReviewUnavailable ||
                state.ledgerReviewId != null) return@update state
            val members = state.snapshot?.members.orEmpty()
            val equal = draft.splitType == DormSplitRuleType.EQUAL && draft.amountYuan.isNotBlank()
            val frozen = state.ledgerDraft.equalMemberIds
            val ids = when {
                !equal -> emptyList()
                review || frozen.isEmpty() -> members.activeLedgerIds()
                else -> frozen
            }
            val payer = if (equal && draft.paidByMemberId == null) {
                members.firstOrNull { it.isActive }?.memberId
            } else draft.paidByMemberId
            state.copy(
                ledgerDraft = draft.copy(equalMemberIds = ids, paidByMemberId = payer),
                notice = if (review) "已按当前名单重新预览，请核对垫付人和每人金额后再提交。" else state.notice,
            )
        }
    }

    private fun submitLedgerEntry() {
        val state = mutableState.value
        val snapshot = state.snapshot ?: return
        val groupId = snapshot.selectedGroupId ?: return
        if (!state.canWriteLedger()) return
        val pending = state.ledgerReviewId
        // 重进页面只恢复编号，没有原始草稿时只能人工核账。
        val rosterChanged = state.ledgerDraft.splitType == DormSplitRuleType.EQUAL &&
            state.ledgerDraft.equalMemberIds != snapshot.members.activeLedgerIds()
        if (pending != null && (state.ledgerDraft.occurredAtIso == null || rosterChanged)) {
            mutableState.update { it.copy(notice = LEDGER_UNKNOWN_NOTICE) }
            return
        }
        val preparedDraft = if (state.ledgerDraft.occurredAtIso == null) {
            val date = state.ledgerDraft.dateText.trim()
            val instant = if (date.isEmpty()) Instant.now(clock) else {
                val day = runCatching { LocalDate.parse(date) }.getOrNull()
                if (day == null || day > LocalDate.now(clock) || day.year < 1900) {
                    mutableState.update { it.copy(notice = "请填写有效的发生日期，不能晚于今天。") }
                    return
                }
                day.atStartOfDay(clock.zone).toInstant()
            }
            state.ledgerDraft.copy(occurredAtIso = instant.toString())
        } else state.ledgerDraft
        val input = try {
            buildLedgerInput(preparedDraft, snapshot.members)
        } catch (error: IllegalArgumentException) {
            mutableState.update { it.copy(notice = error.message) }
            return
        }
        val id = pending ?: UUID.randomUUID()
        val frozen = preparedDraft.copy(paidByMemberId = input.paidByMemberId)
        runLedgerAction(state, id, frozen) { journal ->
            if (pending == null) journal.begin(id) else check(journal.pending() == id)
            if (!sameLedgerScope(state)) return@runLedgerAction null
            mutableState.update { it.copy(ledgerReviewId = id) }
            try {
                port.createLedgerEntry(groupId, input, "ledger-entry-$id")
            } catch (_: DormLedgerRosterChanged) {
                // 本次未发出不能证明前次未入账。仅首次预检失败时允许改名单。
                if (pending != null) return@runLedgerAction LEDGER_UNKNOWN_NOTICE
                journal.finish(id)
                if (sameLedgerScope(state)) mutableState.update { it.copy(ledgerReviewId = null) }
                return@runLedgerAction ROSTER_REVIEW_NOTICE
            }
            journal.finish(id)
            if (sameLedgerScope(state)) {
                mutableState.update {
                    it.copy(ledgerReviewId = null, ledgerDraft = if (pending == null) frozen else LedgerEntryDraft())
                }
            }
            "已追加账本记录，历史不会被改写"
        }
    }

    private fun runLedgerAction(
        state: DormUiState,
        id: UUID,
        draft: LedgerEntryDraft,
        action: suspend (DormLedgerJournal) -> String?,
    ) {
        val group = state.snapshot?.selectedGroupId ?: return
        val locked = state.copy(ledgerDraft = draft, actionInFlight = true, notice = null)
        if (!mutableState.compareAndSet(state, locked)) return
        viewModelScope.launch {
            try {
                if (!sameLedgerScope(state)) return@launch
                val journal = ledgerJournal(state.currentCloudUserId, group)
                val notice = journal.exclusive(id) { action(journal) } ?: return@launch
                if (sameLedgerScope(state)) refresh(notice = notice)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                if (sameLedgerScope(state)) applyError(error)
            } finally {
                if (sameLedgerScope(state)) mutableState.update { it.copy(actionInFlight = false) }
            }
        }
    }

    private fun DormUiState.canWriteLedger() =
        !actionInFlight && !loading && !ledgerReviewUnavailable &&
            status in setOf(DormScreenStatus.CONTENT, DormScreenStatus.PARTIAL) &&
            snapshot?.let { it.staleness == Staleness.FRESH && DormPart.MEMBERS !in it.failedParts &&
                DormPart.ENTRIES !in it.failedParts } == true

    private fun sameLedgerScope(start: DormUiState): Boolean {
        val current = mutableState.value
        return current.currentCloudUserId == start.currentCloudUserId &&
            current.snapshot?.selectedGroupId == start.snapshot?.selectedGroupId
    }

    private fun finishLedgerReview(id: UUID) {
        val state = mutableState.value
        if (!state.canWriteLedger() || state.ledgerReviewId != id) return
        runLedgerAction(state, id, state.ledgerDraft) { journal ->
            journal.finish(id)
            if (sameLedgerScope(state)) {
                mutableState.update { it.copy(ledgerReviewId = null, ledgerDraft = LedgerEntryDraft()) }
            }
            "已结束核对并清空草稿，未新增账目"
        }
    }

    private fun reverseLedgerEntry(entryId: String) {
        val snapshot = mutableState.value.snapshot ?: return
        val groupId = snapshot.selectedGroupId ?: return
        val original = snapshot.ledgerEntries.firstOrNull { it.entryId == entryId } ?: return
        val reverseSplitRule = if (original.splitRule.type == DormSplitRuleType.EQUAL) {
            DormSplitRule(
                type = DormSplitRuleType.SELECTED,
                participantMemberIds = original.shares.map { it.participantMemberId }.sorted(),
            )
        } else {
            original.splitRule
        }
        val input = DormLedgerEntryInput(
            title = original.title,
            amountFen = -original.amountFen,
            paidByMemberId = original.paidByMemberId,
            occurredAt = original.occurredAt,
            splitRule = reverseSplitRule,
            entryKind = DormLedgerEntryKind.EXPENSE,
        )
        runMutation("已追加全额冲正；原记录仍可追溯") {
            port.amendLedgerEntry(
                groupId = groupId,
                entryId = original.entryId,
                reason = "用户确认全额冲正：" + original.title,
                input = input,
                idempotencyKey = stableKey("ledger-amend", groupId, original.entryId, input.amountFen.toString(), input.paidByMemberId, input.occurredAt, input.splitRule.toString()),
            )
        }
    }

    private fun proposeSettlement() {
        val snapshot = mutableState.value.snapshot ?: return
        val groupId = snapshot.selectedGroupId ?: return
        val balances = snapshot.balances ?: return
        val debtor = balances.members.filter { it.balanceFen < 0L }.minByOrNull { it.balanceFen }
        val creditor = balances.members.filter { it.balanceFen > 0L }.maxByOrNull { it.balanceFen }
        if (debtor == null || creditor == null) {
            mutableState.update { it.copy(notice = "当前余额无需结算") }
            return
        }
        val amount = minOf(-debtor.balanceFen, creditor.balanceFen)
        runMutation("已创建两方确认结算记录；这不执行任何支付") {
            port.proposeSettlement(
                groupId = groupId,
                input = DormSettlementInput(
                    debtorMemberId = debtor.memberId,
                    creditorMemberId = creditor.memberId,
                    amountFen = amount,
                    basisBalanceRevision = balances.balanceRevision,
                ),
                idempotencyKey = stableKey("settlement", groupId, balances.balanceRevision.toString(), debtor.memberId, creditor.memberId, amount.toString()),
            )
        }
    }

    private fun confirmSettlement(settlementId: String) {
        val snapshot = mutableState.value.snapshot ?: return
        val settlement = snapshot.settlements.firstOrNull { it.settlementId == settlementId } ?: return
        if (snapshot.balances?.balanceRevision != settlement.basisBalanceRevision) {
            mutableState.update { it.copy(notice = "账目已变化，请核对最新余额后重新发起结算。") }
            return
        }
        runMutation("已记录你的确认。双方确认只用于记账，不会付款。") {
            port.confirmSettlement(settlementId, settlement.basisBalanceRevision, stableKey("settlement-confirm", settlementId, settlement.basisBalanceRevision.toString()))
        }
    }

    private fun cancelSettlement(settlementId: String) {
        runMutation("已取消结算记录") {
            port.cancelSettlement(settlementId, reason = null, idempotencyKey = stableKey("settlement-cancel", settlementId))
        }
    }

    private fun createDutyRota() {
        val state = mutableState.value
        val snapshot = state.snapshot ?: return
        val groupId = snapshot.selectedGroupId ?: return
        val activeMembers = snapshot.members.filter { it.isActive }.map { it.memberId }
        if (activeMembers.size < 2) {
            mutableState.update { it.copy(notice = "至少需要 2 名在群成员才能创建值日轮班") }
            return
        }
        val today = LocalDate.now(clock)
        val retry = retryTokenForPayload("duty-rota", groupId, state.dutyRotaDraft.title, state.dutyRotaDraft.weekly.toString(), activeMembers.joinToString(","), today.toString())
        runMutation("已创建值日轮班并生成近期任务", retry.payloadKey) {
            port.createDutyRota(
                groupId = groupId,
                input = DormDutyRotaInput(
                    title = state.dutyRotaDraft.title.ifBlank { "宿舍值日" },
                    rotationMemberIds = activeMembers,
                    frequency = if (state.dutyRotaDraft.weekly) "WEEKLY" else "DAILY",
                    startDate = today.toString(),
                    timeZone = clock.zone.id,
                    daysOfWeek = if (state.dutyRotaDraft.weekly) listOf(today.dayOfWeek.value) else emptyList(),
                ),
                idempotencyKey = retry.idempotencyKey,
            )
        }
    }

    private fun completeDutyTask(taskId: String) = runMutation("已标记值日完成，等待确认") {
        port.completeDutyTask(taskId, note = null, idempotencyKey = stableKey("duty-complete", taskId))
    }

    private fun confirmDutyTask(taskId: String) = runMutation("已确认值日完成") {
        port.confirmDutyTask(taskId, note = null, idempotencyKey = stableKey("duty-confirm", taskId))
    }

    private fun DormUiState.canRequestLeave(key: DutyLeaveKey): Boolean {
        val current = snapshot ?: return false
        return !loading && current.selectedGroupId == key.groupId &&
            current.dutyTasks.any { it.taskId == key.taskId && it.status == DormDutyTaskStatus.PENDING } &&
            current.dutySwaps.none { it.dutyTaskId == key.taskId && it.status == "ACCEPTED" }
    }

    private fun updateLeaveReason(key: DutyLeaveKey, reason: String) {
        mutableState.update { state ->
            if (!state.canRequestLeave(key)) return@update state
            val reasons = if (reason.isEmpty()) state.leaveReasons - key else state.leaveReasons + (key to reason.take(240))
            state.copy(leaveReasons = reasons)
        }
    }

    private fun skipDutyTask(key: DutyLeaveKey) {
        val state = mutableState.value
        if (!state.canRequestLeave(key)) return
        val submitted = state.leaveReasons[key].orEmpty()
        val cleanReason = submitted.trim()
        if (cleanReason.isEmpty() || cleanReason.length > 240) {
            mutableState.update { it.copy(notice = "请填写请假原因，最多 240 字") }
            return
        }
        runMutation("已记录请假原因") {
            val result = port.skipDutyTask(key.taskId, cleanReason, stableKey("duty-skip", key.taskId, cleanReason))
            if (result.taskId != key.taskId || result.status != DormDutyTaskStatus.SKIPPED) {
                throw DormCollaborationException(DormErrorKind.CONTRACT, "未能确认本次请假结果，请刷新任务后核对。")
            }
            // 只清除已提交的草稿，保留请求发出后用户重新编辑的内容。
            mutableState.update { current ->
                if (current.leaveReasons[key] == submitted) current.copy(leaveReasons = current.leaveReasons - key)
                else current
            }
        }
    }

    private fun requestDutySwap(taskId: String, targetMemberId: String) {
        val snapshot = mutableState.value.snapshot ?: return
        val task = snapshot.dutyTasks.firstOrNull { it.taskId == taskId } ?: return
        val target = snapshot.members.firstOrNull { it.isActive && it.memberId == targetMemberId } ?: return
        if (target.memberId == task.assignedMemberId) return
        runMutation("已发起换班/代值请求；对方接受前不会改派") {
            port.requestDutySwap(
                rotaId = task.rotaId,
                taskId = task.taskId,
                type = "COVER",
                targetMemberId = target.memberId,
                reason = null,
                idempotencyKey = stableKey("duty-swap", task.taskId, target.memberId, snapshot.dutySwaps.count { it.dutyTaskId == task.taskId }.toString()),
            )
        }
    }

    private fun resolveDutySwap(swapId: String, action: String) = runMutation("已处理换班请求") {
        port.resolveDutySwap(swapId, action, note = null, idempotencyKey = stableKey("duty-swap-resolve", swapId, action))
    }

    private fun submitRepairTicket() {
        val state = mutableState.value
        val groupId = state.snapshot?.selectedGroupId ?: return
        val draft = state.repairDraft
        if (draft.title.isBlank() || draft.locationText.isBlank() || draft.description.isBlank()) {
            mutableState.update { it.copy(notice = "报修标题、位置和描述都不能为空") }
            return
        }
        val retry = retryTokenForPayload("repair", groupId, draft.title, draft.category, draft.locationText, draft.description)
        runMutation("已创建宿舍内部报修协调单", retry.payloadKey, repair = true) {
            val ticket = port.createRepairTicket(
                groupId = groupId,
                input = DormRepairInput(
                    title = draft.title.trim(),
                    category = draft.category,
                    locationText = draft.locationText.trim(),
                    description = draft.description.trim(),
                ),
                idempotencyKey = retry.idempotencyKey,
            )
            check(ticket.title == draft.title.trim() && ticket.locationText == draft.locationText.trim())
            mutableState.update { current ->
                if (current.repairDraft == draft) current.copy(repairDraft = RepairDraft()) else current
            }
        }
    }

    private fun transitionRepair(repairId: String, toStatus: String) = runMutation("已更新报修协调状态（不代表学校/物业系统状态）", repair = true) {
        port.transitionRepairStatus(
            repairId = repairId,
            toStatus = toStatus,
            note = null,
            assignedMemberId = null,
            idempotencyKey = stableKey("repair-transition", repairId, toStatus),
        )
    }

    private fun reviewRepair(repairId: String, rating: Int) = runMutation("已提交报修协调评价", repair = true) {
        require(rating in 1..5) { "报修评价必须在 1..5 分" }
        port.submitRepairReview(
            repairId = repairId,
            rating = rating,
            comment = null,
            idempotencyKey = stableKey("repair-review", repairId, rating.toString()),
        )
    }

    private fun buildLedgerInput(draft: LedgerEntryDraft, members: List<DormMember>): DormLedgerEntryInput {
        val activeIds = members.activeLedgerIds()
        val amountFen = parseYuanToFen(draft.amountYuan)
        if (draft.splitType == DormSplitRuleType.EQUAL) {
            require(draft.equalMemberIds == activeIds) { ROSTER_REVIEW_NOTICE }
        }
        require(activeIds.isNotEmpty()) { "当前宿舍群组没有可参与记账的成员" }
        val payer = draft.paidByMemberId ?: members.first { it.isActive }.memberId
        require(payer in activeIds) { "请选择仍在群内的垫付人" }
        val selected = when (draft.splitType) {
            DormSplitRuleType.SELECTED -> draft.selectedParticipantIds
            DormSplitRuleType.RATIOS -> draft.ratioWeightTexts.filterValues { it.isNotBlank() && it != "0" }.keys
            DormSplitRuleType.STAY_DAYS -> draft.stayDayTexts.filterValues { it.isNotBlank() && it != "0" }.keys
            else -> emptySet()
        }
        require(activeIds.containsAll(selected)) { "有分摊成员已离群，请重新核对参与人。" }
        val rule = buildDormSplitRule(
            draft.splitType, if (draft.splitType == DormSplitRuleType.EQUAL) draft.equalMemberIds else activeIds,
            draft.selectedParticipantIds, draft.ratioWeightTexts, draft.stayDayTexts,
        )
        require(draft.title.isNotBlank()) { "请填写账本标题" }
        return DormLedgerEntryInput(
            title = draft.title.trim(),
            amountFen = amountFen,
            paidByMemberId = payer,
            occurredAt = draft.occurredAtIso ?: Instant.now(clock).toString(),
            splitRule = rule,
            requireFullRoster = draft.splitType == DormSplitRuleType.EQUAL,
            entryKind = if (amountFen < 0L) DormLedgerEntryKind.REFUND else DormLedgerEntryKind.EXPENSE,
            note = draft.note.trim().takeIf { it.isNotEmpty() },
        )
    }

    private fun runMutation(
        successNotice: String,
        retryKey: String? = null,
        repair: Boolean = false,
        block: suspend () -> Unit,
    ) {
        val state = mutableState.value
        if (state.actionInFlight || state.loading || state.snapshot?.staleness == Staleness.STALE ||
            state.status !in setOf(DormScreenStatus.EMPTY, DormScreenStatus.CONTENT, DormScreenStatus.PARTIAL) ||
            DormPart.MEMBERS in state.snapshot?.failedParts.orEmpty()) return
        mutableState.update { it.copy(actionInFlight = true, notice = null) }
        viewModelScope.launch {
            try {
                block()
                if (retryKey != null) deliberateMutationKeys.remove(retryKey)
                mutableState.update { it.copy(actionInFlight = false) }
                refresh(notice = successNotice)
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                mutableState.update { it.copy(actionInFlight = false) }
                if (repair && error is Exception && (error as? DormCollaborationException)?.kind !in
                    setOf(DormErrorKind.AUTHENTICATION_REQUIRED, DormErrorKind.PERMISSION_DENIED)) {
                    mutableState.update {
                        it.copy(notice = "报修操作结果待核对，请刷新报修记录。原草稿保留，重试同一内容不会更换请求编号。")
                    }
                } else applyError(error)
            }
        }
    }

    private data class RetryToken(val payloadKey: String, val idempotencyKey: String)

    /** deliberate create 的 payload 级别重试键：成功后移除，用户再次明确创建会同 payload 也生成新键。 */
    private fun retryTokenForPayload(prefix: String, vararg parts: String): RetryToken {
        val payloadKey = prefix + "\u001f" + parts.joinToString("\u001f")
        val idempotencyKey = deliberateMutationKeys.getOrPut(payloadKey) {
            prefix + "-" + Digests.sha256Hex(payloadKey + "\u001f" + UUID.randomUUID().toString()).take(48)
        }
        return RetryToken(payloadKey, idempotencyKey)
    }

    /** 状态机/对象唯一写使用稳定键：网络结果未知后的用户重试必须命中同一 durable idempotency record。 */
    private fun stableKey(prefix: String, vararg parts: String): String =
        prefix + "-" + Digests.sha256Hex(parts.joinToString("\u001f")).take(40)

    companion object {
        fun factory(
            port: DormCollaborationPort,
            utilityStatusPort: DormUtilityStatusPort,
            schoolId: String,
            clock: Clock = Clock.systemUTC(),
            currentCloudUserId: suspend () -> String? = { null },
            initialGroupId: String? = null,
            ledgerJournal: (String?, String) -> DormLedgerJournal = inMemoryLedgerJournals(),
        ): ViewModelProvider.Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T {
                require(modelClass.isAssignableFrom(DormViewModel::class.java))
                return DormViewModel(port, utilityStatusPort, schoolId, clock, currentCloudUserId, initialGroupId, ledgerJournal) as T
            }
        }
    }
}
