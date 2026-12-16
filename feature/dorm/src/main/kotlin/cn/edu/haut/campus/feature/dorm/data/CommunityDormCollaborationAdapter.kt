package cn.edu.haut.campus.feature.dorm.data

import cn.edu.haut.campus.core.community.AmendLedgerEntryRequest
import cn.edu.haut.campus.core.community.CancelSettlementRequest
import cn.edu.haut.campus.core.community.CommunityClient
import cn.edu.haut.campus.core.community.CommunityEnvelope
import cn.edu.haut.campus.core.community.CommunityError
import cn.edu.haut.campus.core.community.CommunityErrorKind
import cn.edu.haut.campus.core.community.CommunityResult
import cn.edu.haut.campus.core.community.CompleteDutyTaskRequest
import cn.edu.haut.campus.core.community.ConfirmDutyTaskRequest
import cn.edu.haut.campus.core.community.ConfirmSettlementRequest
import cn.edu.haut.campus.core.community.CreateDutyRotaRequest
import cn.edu.haut.campus.core.community.CreateGroupRequest
import cn.edu.haut.campus.core.community.CreateLedgerEntryRequest
import cn.edu.haut.campus.core.community.CreateRepairTicketRequest
import cn.edu.haut.campus.core.community.CreateSettlementRequest
import cn.edu.haut.campus.core.community.RequestDutySwapRequest
import cn.edu.haut.campus.core.community.ResolveDutySwapRequest
import cn.edu.haut.campus.core.community.SkipDutyTaskRequest
import cn.edu.haut.campus.core.community.SubmitRepairReviewRequest
import cn.edu.haut.campus.core.community.TransitionRepairStatusRequest
import cn.edu.haut.campus.core.community.amendLedgerEntry
import cn.edu.haut.campus.core.community.cancelSettlement
import cn.edu.haut.campus.core.community.completeDutyTask
import cn.edu.haut.campus.core.community.confirmDutyTaskCompletion
import cn.edu.haut.campus.core.community.confirmSettlement
import cn.edu.haut.campus.core.community.createDutyRota
import cn.edu.haut.campus.core.community.createGroup
import cn.edu.haut.campus.core.community.createLedgerEntry
import cn.edu.haut.campus.core.community.createRepairTicket
import cn.edu.haut.campus.core.community.createSettlement
import cn.edu.haut.campus.core.community.getDutyRota
import cn.edu.haut.campus.core.community.UpdateDutyRotaRequest
import cn.edu.haut.campus.core.community.updateDutyRota
import cn.edu.haut.campus.feature.dorm.DormRotationReport
import cn.edu.haut.campus.feature.dorm.RotaChange
import cn.edu.haut.campus.feature.dorm.dormGroupDigest
import cn.edu.haut.campus.feature.dorm.plan
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.format.DateTimeParseException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import cn.edu.haut.campus.core.community.getLedgerBalances
import cn.edu.haut.campus.core.community.getRepairTicket
import cn.edu.haut.campus.core.community.getSettlement
import cn.edu.haut.campus.core.community.listDutyRotas
import cn.edu.haut.campus.core.community.listDutySwaps
import cn.edu.haut.campus.core.community.listDutyTasks
import cn.edu.haut.campus.core.community.listGroupMembers
import cn.edu.haut.campus.core.community.listGroups
import cn.edu.haut.campus.core.community.listLedgerEntries
import cn.edu.haut.campus.core.community.listRepairTickets
import cn.edu.haut.campus.core.community.listSettlements
import cn.edu.haut.campus.core.community.requestDutySwap
import cn.edu.haut.campus.core.community.resolveDutySwap
import cn.edu.haut.campus.core.community.skipDutyTask
import cn.edu.haut.campus.core.community.submitRepairReview
import cn.edu.haut.campus.core.community.transitionRepairStatus
import cn.edu.haut.campus.core.model.Staleness
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.feature.dorm.DormCollaborationException
import cn.edu.haut.campus.feature.dorm.DormCollaborationPort
import cn.edu.haut.campus.feature.dorm.DormDutyRota
import cn.edu.haut.campus.feature.dorm.DormDutyRotaInput
import cn.edu.haut.campus.feature.dorm.DormDutySwap
import cn.edu.haut.campus.feature.dorm.DormDutyTask
import cn.edu.haut.campus.feature.dorm.DormErrorKind
import cn.edu.haut.campus.feature.dorm.DormGroupSummary
import cn.edu.haut.campus.feature.dorm.DormLedgerBalances
import cn.edu.haut.campus.feature.dorm.DormLedgerEntry
import cn.edu.haut.campus.feature.dorm.DormLedgerEntryInput
import cn.edu.haut.campus.feature.dorm.DormLedgerEntryKind
import cn.edu.haut.campus.feature.dorm.DormLedgerRosterChanged
import cn.edu.haut.campus.feature.dorm.DormMember
import cn.edu.haut.campus.feature.dorm.DormMemberBalance
import cn.edu.haut.campus.feature.dorm.DormPart
import kotlinx.coroutines.CancellationException
import cn.edu.haut.campus.feature.dorm.DormRepairInput
import cn.edu.haut.campus.feature.dorm.DormRepairTicket
import cn.edu.haut.campus.feature.dorm.DormSettlement
import cn.edu.haut.campus.feature.dorm.DormSettlementInput
import cn.edu.haut.campus.feature.dorm.DormSnapshot
import cn.edu.haut.campus.feature.dorm.DormSplitRule
import cn.edu.haut.campus.feature.dorm.DormSplitRuleType
import cn.edu.haut.campus.feature.dorm.DormSplitShare
import cn.edu.haut.campus.feature.dorm.calculateDormShares
import cn.edu.haut.campus.feature.dorm.dormDutyTaskStatusFromWire
import cn.edu.haut.campus.feature.dorm.dormSettlementStatusFromWire
import cn.edu.haut.campus.feature.dorm.toCommunityInput
import cn.edu.haut.campus.feature.dorm.validateDormLedgerEntryInvariants
import cn.edu.haut.campus.feature.dorm.validateDormSettlementInvariants
import cn.edu.haut.campus.feature.dorm.validateSharesMatchCoreLedger
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** W4-05 envelope 客户端到 W4-08 宿舍领域模型的契约映射层；不新增传输、缓存或支付语义。 */
class CommunityDormCollaborationAdapter(
    private val client: CommunityClient,
    private val cloudUserId: String? = null,
) : DormCollaborationPort {

    override suspend fun loadSnapshot(schoolId: String, preferredGroupId: String?) =
        load(schoolId, preferredGroupId, null, null)

    override suspend fun retryPart(schoolId: String, previous: DormSnapshot, part: DormPart) =
        load(schoolId, previous.selectedGroupId, previous, part)

    /** 页游标仅在本次请求内使用。相同记录跨页重叠只保留一次，冲突或游标循环禁止当作完整历史。 */
    private suspend fun pages(
        id: String,
        first: Unwrapped? = null,
        group: DormGroupSummary? = null,
        fetch: suspend (String?) -> Unwrapped,
    ): List<JsonValue.Obj> {
        val rows = linkedMapOf<String, JsonValue.Obj>()
        val seen = hashSetOf<String>()
        var page = first ?: fetch(null)
        while (true) {
            check(page.staleness != Staleness.STALE)
            for (item in requireArray(page.value.data, "data")) {
                val row = item.requireObj(id)
                if (group != null) row.requireScope(group)
                val previous = rows.put(row.string(id), row)
                require(previous == null || previous == row)
            }
            val cursor = when (val value = page.value.meta.fields["next_cursor"]) {
                null, JsonValue.Null -> break
                is JsonValue.Str -> value.value
                else -> throw DormCollaborationException(DormErrorKind.CONTRACT, "分页标记无法识别")
            }
            if (cursor.isBlank() || !seen.add(cursor) || seen.size > 1000) {
                throw DormCollaborationException(DormErrorKind.CONTRACT, "分页中断，请刷新后重试")
            }
            page = fetch(cursor)
        }
        return rows.values.toList()
    }

    private fun JsonValue.Obj.requireScope(group: DormGroupSummary) {
        if (string("group_id") != group.groupId || string("school_id") != group.schoolId) {
            throw DormCollaborationException(DormErrorKind.CONTRACT, "明细不属于当前宿舍")
        }
    }

    private suspend fun load(
        schoolId: String,
        preferredGroupId: String?,
        previous: DormSnapshot?,
        retry: DormPart?,
    ): DormSnapshot = coroutineScope {
        suspend fun groupsPage(cursor: String?) =
            client.listGroups(schoolId, type = "dorm", cursor = cursor, limit = 100).unwrap("listGroups")
        val first = groupsPage(null)
        val stale = first.staleness == Staleness.STALE
        val rawGroups = if (stale) {
            requireArray(first.value.data, "data").map { it.requireObj("group") }
        } else pages("group_id", first, fetch = ::groupsPage)
        val groups = rawGroups.map {
            if (it.string("school_id") != schoolId || it.string("type") != "dorm") {
                throw DormCollaborationException(DormErrorKind.CONTRACT, "群组身份不匹配")
            }
            parseDormGroup(it)
        }
        val selected = groups.firstOrNull { it.groupId == preferredGroupId }
            ?: groups.firstOrNull().takeIf { preferredGroupId == null || !stale }
        val empty = DormSnapshot(
            groups, selected?.groupId, staleness = first.staleness, cachedAtEpochMillis = first.cachedAtEpochMillis,
        )
        if (groups.isEmpty()) return@coroutineScope empty
        if (stale) return@coroutineScope empty.copy(
            partialWarnings = listOf("仅显示本机保存的群组信息，成员、账本、值日和报修明细暂时无法查看。"),
        )
        val group = checkNotNull(selected)
        val id = group.groupId
        // 重试也重新核对群组和成员，成员期变化时所有明细重新读取。
        val members = try {
            pages("member_id", group = group) { cursor ->
                client.listGroupMembers(id, cursor, 100).unwrap("listGroupMembers")
            }.map(::parseDormMember)
        } catch (error: Exception) {
            error.rethrowAccessFailure()
            null
        }
        val reuse = previous?.takeIf {
            retry != null && retry != DormPart.MEMBERS && it.selectedGroupId == id &&
                it.staleness == Staleness.FRESH && members != null && it.members == members &&
                it.groups.firstOrNull { old -> old.groupId == id } == group
        }
        val failed = java.util.concurrent.ConcurrentHashMap.newKeySet<DormPart>().apply { addAll(reuse?.failedParts.orEmpty()) }
        if (members == null) failed += DormPart.MEMBERS
        fun <T> read(part: DormPart, old: T, fallback: T, block: suspend () -> T) = async {
            if (reuse != null && part != retry && !(part == DormPart.SWAPS && retry == DormPart.ROTAS)) {
                return@async old
            }
            try {
                block().also { failed.remove(part) }
            } catch (error: Exception) {
                error.rethrowAccessFailure()
                failed.add(part)
                fallback
            }
        }
        val entries = read(DormPart.ENTRIES, reuse?.ledgerEntries.orEmpty(), emptyList()) {
            pages("entry_id", group = group) { cursor ->
                client.listLedgerEntries(id, cursor = cursor, limit = 100).unwrap("listLedgerEntries")
            }.map { parseDormLedgerEntry(it).also(::validateCloudLedgerEntryInvariants) }.sortedByDescending { it.createdAt }
        }
        val balances = read(DormPart.BALANCES, reuse?.balances, null) {
            val data = client.getLedgerBalances(id).unwrap("getLedgerBalances").value.data
            parseDormLedgerBalances(data.requireObj("ledger balances")).also { validateBalanceInvariant(it, id, schoolId) }
        }
        val settlements = read(DormPart.SETTLEMENTS, reuse?.settlements.orEmpty(), emptyList()) {
            pages("settlement_id", group = group) { cursor ->
                client.listSettlements(id, cursor = cursor, limit = 100).unwrap("listSettlements")
            }.map(::parseDormSettlement).sortedByDescending { it.createdAt }
        }
        val rotas = read(DormPart.ROTAS, reuse?.rotas.orEmpty(), emptyList()) {
            pages("rota_id", group = group) { cursor ->
                client.listDutyRotas(id, cursor = cursor, limit = 100).unwrap("listDutyRotas")
            }.map(::parseDormDutyRota)
        }
        val tasks = read(DormPart.TASKS, reuse?.dutyTasks.orEmpty(), emptyList()) {
            pages("task_id", group = group) { cursor ->
                client.listDutyTasks(id, cursor = cursor, limit = 100).unwrap("listDutyTasks")
            }.map(::parseDormDutyTask).sortedBy { it.dueDate }
        }
        val repairs = read(DormPart.REPAIRS, reuse?.repairs.orEmpty(), emptyList()) {
            pages("repair_id", group = group) { cursor ->
                client.listRepairTickets(id, cursor = cursor, limit = 100).unwrap("listRepairTickets")
            }.map(::parseDormRepairTicket).sortedByDescending { it.updatedAt }
        }
        val swaps = read(DormPart.SWAPS, reuse?.dutySwaps.orEmpty(), emptyList()) {
            val schedules = rotas.await()
            check(DormPart.ROTAS !in failed)
            schedules.flatMap { rota ->
                pages("swap_id", group = group) { cursor ->
                    client.listDutySwaps(rota.rotaId, cursor = cursor, limit = 100).unwrap("listDutySwaps")
                }.map { parseDormDutySwap(it).also { swap -> require(swap.rotaId == rota.rotaId) } }
            }
        }
        empty.copy(
            members = members.orEmpty(), ledgerEntries = entries.await(), balances = balances.await(),
            settlements = settlements.await(), rotas = rotas.await(), dutyTasks = tasks.await(),
            dutySwaps = swaps.await(), repairs = repairs.await(),
            failedParts = failed.toSet(),
            partialWarnings = DormPart.entries.filter { it in failed }.map { it.label + "未能完整加载" },
        )
    }

    private fun Exception.rethrowAccessFailure() {
        if (this is CancellationException || (this is DormCollaborationException &&
                kind in setOf(DormErrorKind.AUTHENTICATION_REQUIRED, DormErrorKind.PERMISSION_DENIED))) throw this
    }

    override suspend fun createDormGroup(
        schoolId: String,
        name: String,
        description: String?,
        idempotencyKey: String,
    ): DormGroupSummary {
        val result = client.createGroup(
            request = CreateGroupRequest(schoolId = schoolId, type = "dorm", name = name, description = description),
            idempotencyKey = idempotencyKey,
        ).unwrap("createGroup")
        return parseDormGroup(result.value.data.requireObj("group"))
    }

    override suspend fun createLedgerEntry(
        groupId: String,
        input: DormLedgerEntryInput,
        idempotencyKey: String,
    ): DormLedgerEntry {
        // 禁止把未定名单的等额规则直接发给服务端。分页复核后即使有人加入，写入仍绑定原名单。
        if (input.splitRule.type == DormSplitRuleType.EQUAL) throw DormLedgerRosterChanged()
        val rule = if (input.requireFullRoster) {
            input.splitRule.copy(participantMemberIds = input.splitRule.participantMemberIds.sorted())
        } else input.splitRule
        val members = loadActiveMembers(groupId)
        val activeMemberIds = members.map { it.memberId }
        if (input.requireFullRoster && rule.participantMemberIds != activeMemberIds.sorted()) {
            throw DormLedgerRosterChanged()
        }
        val expectedShares = calculateDormShares(input.amountFen, rule, activeMemberIds)
        val result = client.createLedgerEntry(
            groupId = groupId,
            request = CreateLedgerEntryRequest(
                title = input.title,
                amountFen = input.amountFen,
                paidByMemberId = input.paidByMemberId,
                occurredAt = input.occurredAt,
                splitRule = rule.toCommunityInput(),
                entryKind = input.entryKind.name,
                note = input.note,
            ),
            idempotencyKey = idempotencyKey,
        ).unwrap("createLedgerEntry")
        val entry = parseDormLedgerEntry(result.value.data.requireObj("ledger entry"))
        // 创建和幂等重放都必须匹配原请求。记账人可以替另一名成员登记垫付。
        val creator = members.singleOrNull { it.memberId == entry.createdByMemberId }
        if (result.staleness != Staleness.FRESH || entry.schoolId != result.schoolId || entry.groupId != groupId ||
            creator == null || (cloudUserId != null && creator.cloudUserId != cloudUserId) ||
            entry.kind != input.entryKind || entry.title != input.title.trim() || entry.note != input.note?.trim() ||
            entry.amountFen != input.amountFen || entry.paidByMemberId != input.paidByMemberId ||
            !sameLedgerTime(input.occurredAt, entry.occurredAt)
        ) {
            throw DormCollaborationException(DormErrorKind.CONTRACT, "账本回执与提交不一致，请核对原记录")
        }
        validateCloudLedgerEntryInvariants(entry)
        if (entry.splitRule.copy(participantMemberIds = entry.splitRule.participantMemberIds.sorted()) !=
            rule.copy(participantMemberIds = rule.participantMemberIds.sorted())
        ) {
            throw DormCollaborationException(DormErrorKind.CONTRACT, "账本回执的分摊规则与提交不一致，请核对原记录")
        }
        validateCloudSharesMatchCoreLedger(input.amountFen, rule, activeMemberIds, entry.shares)
        if (entry.shares != expectedShares) {
            throw DormCollaborationException(DormErrorKind.CONTRACT, "云端分摊结果与本地预览不一致", retryable = false)
        }
        return entry
    }

    override suspend fun amendLedgerEntry(
        groupId: String,
        entryId: String,
        reason: String,
        input: DormLedgerEntryInput,
        idempotencyKey: String,
    ): DormLedgerEntry {
        val activeMemberIds = loadActiveMembers(groupId).map { it.memberId }
        // EQUAL 在更正时按当前 active 成员求值；显式 SELECTED/RATIOS/STAY_DAYS 可能合法地引用原账单的历史成员期。
        val correctionEvaluationIds = (activeMemberIds + splitRuleParticipantIds(input.splitRule)).distinct()
        val result = client.amendLedgerEntry(
            groupId = groupId,
            entryId = entryId,
            request = AmendLedgerEntryRequest(
                reason = reason,
                amountFen = input.amountFen,
                paidByMemberId = input.paidByMemberId,
                occurredAt = input.occurredAt,
                splitRule = input.splitRule.toCommunityInput(),
                title = input.title,
            ),
            idempotencyKey = idempotencyKey,
        ).unwrap("amendLedgerEntry")
        val entry = parseDormLedgerEntry(result.value.data.requireObj("ledger correction"))
        validateCloudLedgerEntryInvariants(entry)
        validateCloudSharesMatchCoreLedger(input.amountFen, input.splitRule, correctionEvaluationIds, entry.shares)
        if (entry.kind != DormLedgerEntryKind.CORRECTION || entry.correctsEntryId != entryId) {
            throw DormCollaborationException(DormErrorKind.CONTRACT, "云端更正记录缺少正确的 corrects_entry_id 链", retryable = false)
        }
        return entry
    }

    override suspend fun proposeSettlement(
        groupId: String,
        input: DormSettlementInput,
        idempotencyKey: String,
    ): DormSettlement {
        val result = client.createSettlement(
            groupId = groupId,
            request = CreateSettlementRequest(
                debtorMemberId = input.debtorMemberId,
                creditorMemberId = input.creditorMemberId,
                amountFen = input.amountFen,
                basisBalanceRevision = input.basisBalanceRevision,
                note = input.note,
            ),
            idempotencyKey = idempotencyKey,
        ).unwrap("createSettlement")
        return parseDormSettlement(result.value.data.requireObj("settlement"))
    }

    override suspend fun confirmSettlement(
        settlementId: String,
        basisBalanceRevision: Long,
        idempotencyKey: String,
    ): DormSettlement {
        val result = client.confirmSettlement(
            settlementId = settlementId,
            request = ConfirmSettlementRequest(basisBalanceRevision),
            idempotencyKey = idempotencyKey,
        ).unwrap("confirmSettlement")
        return parseDormSettlement(result.value.data.requireObj("settlement"))
    }

    override suspend fun cancelSettlement(settlementId: String, reason: String?, idempotencyKey: String): DormSettlement {
        val result = client.cancelSettlement(
            settlementId = settlementId,
            request = CancelSettlementRequest(reason),
            idempotencyKey = idempotencyKey,
        ).unwrap("cancelSettlement")
        return parseDormSettlement(result.value.data.requireObj("settlement"))
    }

    /** 重新授权并重读轮班详情，任何过期列表、已变更名单或无管理权的快照都不能发起续排。 */
    internal suspend fun renew(
        schoolId: String,
        target: String,
        now: Instant,
        expected: DormDutyRota?,
        change: RotaChange,
    ): DormRotationReport {
        val group = pages("group_id") { cursor ->
            client.listGroups(schoolId, type = "dorm", cursor = cursor, limit = 100).unwrap("listGroups")
        }.singleOrNull {
            it.string("school_id") == schoolId && it.string("type") == "dorm" && it.string("status") == "ACTIVE" &&
                dormGroupDigest(it.string("group_id")) == target
        }?.let(::parseDormGroup)
        if (group == null || group.myRole !in setOf("OWNER", "ADMIN")) {
            throw DormCollaborationException(DormErrorKind.PERMISSION_DENIED, "当前账号不能管理此群的轮班")
        }
        val active = pages("member_id", group = group) { cursor ->
            client.listGroupMembers(group.groupId, cursor, 100).unwrap("listGroupMembers")
        }.map(::parseDormMember).filter { it.isActive }.map { it.memberId }.toSet()
        val rotas = pages("rota_id", group = group) { cursor ->
            client.listDutyRotas(group.groupId, cursor = cursor, limit = 100).unwrap("listDutyRotas")
        }.map(::parseDormDutyRota)
        if (expected == null) require(change == RotaChange.EXTEND)
        else check(expected in rotas)
        var updated = 0
        var failed = 0
        var blocked = 0
        for (rota in expected?.let { listOf(it) } ?: rotas) {
            try {
                if (change == RotaChange.EXTEND && rota.status == "ACTIVE" && rota.rotationMemberIds.any { it !in active }) {
                    blocked++
                    continue
                }
                val patch = rota.plan(active, now, change) ?: continue
                val current = client.getDutyRota(rota.rotaId).unwrap("getDutyRota").value.data.requireObj("rota")
                current.requireScope(group)
                check(parseDormDutyRota(current) == rota)
                currentCoroutineContext().ensureActive()
                val result = client.updateDutyRota(
                    rota.rotaId,
                    UpdateDutyRotaRequest(
                        generateWeeksAhead = patch.weeks, rotationMemberIds = patch.members, status = patch.status,
                    ),
                    patch.key,
                ).unwrap("updateDutyRota").value.data.requireObj("rota")
                result.requireScope(group)
                val receipt = parseDormDutyRota(result)
                check(receipt.rotaId == rota.rotaId && receipt.status == (patch.status ?: rota.status))
                check(receipt.rotationMemberIds == (patch.members ?: rota.rotationMemberIds))
                patch.expectedThrough?.let { check(LocalDate.parse(checkNotNull(receipt.generatedThroughDate)) >= it) }
                updated++
            } catch (error: Exception) {
                error.rethrowAccessFailure()
                failed++
            }
        }
        return DormRotationReport(updated, blocked, failed)
    }

    override suspend fun createDutyRota(groupId: String, input: DormDutyRotaInput, idempotencyKey: String): DormDutyRota {
        val result = client.createDutyRota(
            groupId = groupId,
            request = CreateDutyRotaRequest(
                title = input.title,
                rotationMemberIds = input.rotationMemberIds,
                frequency = input.frequency,
                startDate = input.startDate,
                timeZone = input.timeZone,
                description = input.description,
                daysOfWeek = input.daysOfWeek,
                endDate = input.endDate,
                generateWeeksAhead = input.generateWeeksAhead,
            ),
            idempotencyKey = idempotencyKey,
        ).unwrap("createDutyRota")
        return parseDormDutyRota(result.value.data.requireObj("rota"))
    }

    override suspend fun completeDutyTask(taskId: String, note: String?, idempotencyKey: String): DormDutyTask {
        val result = client.completeDutyTask(taskId, CompleteDutyTaskRequest(note), idempotencyKey).unwrap("completeDutyTask")
        return parseDormDutyTask(result.value.data.requireObj("duty task"))
    }

    override suspend fun confirmDutyTask(taskId: String, note: String?, idempotencyKey: String): DormDutyTask {
        val result = client.confirmDutyTaskCompletion(taskId, ConfirmDutyTaskRequest(note), idempotencyKey).unwrap("confirmDutyTaskCompletion")
        return parseDormDutyTask(result.value.data.requireObj("duty task"))
    }

    override suspend fun skipDutyTask(taskId: String, reason: String, idempotencyKey: String): DormDutyTask {
        val result = client.skipDutyTask(taskId, SkipDutyTaskRequest(reason), idempotencyKey).unwrap("skipDutyTask")
        return parseDormDutyTask(result.value.data.requireObj("duty task"))
    }

    override suspend fun requestDutySwap(
        rotaId: String,
        taskId: String,
        type: String,
        targetMemberId: String,
        reason: String?,
        idempotencyKey: String,
    ): DormDutySwap {
        val result = client.requestDutySwap(
            rotaId = rotaId,
            request = RequestDutySwapRequest(dutyTaskId = taskId, type = type, targetMemberId = targetMemberId, reason = reason),
            idempotencyKey = idempotencyKey,
        ).unwrap("requestDutySwap")
        return parseDormDutySwap(result.value.data.requireObj("duty swap"))
    }

    override suspend fun resolveDutySwap(swapId: String, action: String, note: String?, idempotencyKey: String): DormDutySwap {
        val result = client.resolveDutySwap(swapId, ResolveDutySwapRequest(action, note), idempotencyKey).unwrap("resolveDutySwap")
        return parseDormDutySwap(result.value.data.requireObj("duty swap"))
    }

    override suspend fun createRepairTicket(groupId: String, input: DormRepairInput, idempotencyKey: String): DormRepairTicket {
        val result = client.createRepairTicket(
            groupId = groupId,
            request = CreateRepairTicketRequest(input.title, input.category, input.locationText, input.description),
            idempotencyKey = idempotencyKey,
        ).unwrap("createRepairTicket")
        val row = result.value.data.requireObj("repair")
        require(row.string("group_id") == groupId)
        return parseDormRepairTicket(row)
    }

    override suspend fun transitionRepairStatus(
        repairId: String,
        toStatus: String,
        note: String?,
        assignedMemberId: String?,
        idempotencyKey: String,
    ): DormRepairTicket {
        val result = client.transitionRepairStatus(
            repairId = repairId,
            request = TransitionRepairStatusRequest(toStatus = toStatus, note = note, assignedMemberId = assignedMemberId),
            idempotencyKey = idempotencyKey,
        ).unwrap("transitionRepairStatus")
        return parseDormRepairTicket(result.value.data.requireObj("repair"))
    }

    override suspend fun submitRepairReview(repairId: String, rating: Int, comment: String?, idempotencyKey: String) {
        client.submitRepairReview(repairId, SubmitRepairReviewRequest(rating, comment), idempotencyKey).unwrap("submitRepairReview")
    }

    private suspend fun loadActiveMembers(groupId: String): List<DormMember> {
        return pages("member_id") { cursor ->
            client.listGroupMembers(groupId, cursor, 100).unwrap("listGroupMembers")
        }.map {
            require(it.string("group_id") == groupId)
            parseDormMember(it)
        }
            .filter { it.isActive }
    }

    private data class Unwrapped(
        val value: CommunityEnvelope,
        val staleness: Staleness,
        val cachedAtEpochMillis: Long?,
        val schoolId: String,
    )

    private fun CommunityResult<CommunityEnvelope>.unwrap(operation: String): Unwrapped = when (this) {
        is CommunityResult.Success -> Unwrapped(value, staleness, cachedAtEpochMillis, provenance.schoolId.value)
        CommunityResult.AuthenticationRequired -> throw DormCollaborationException(
            DormErrorKind.AUTHENTICATION_REQUIRED,
            "需要登录 XPeach 校园云后才能使用宿舍协作",
            retryable = false,
            userAction = "请先登录云端账号",
        )
        is CommunityResult.Disabled -> throw DormCollaborationException(
            DormErrorKind.FEATURE_DISABLED,
            reason,
            retryable = false,
        )
        CommunityResult.NotEnabled -> throw DormCollaborationException(
            DormErrorKind.UNSUPPORTED,
            "当前云端暂未启用宿舍协作能力",
            retryable = false,
        )
        is CommunityResult.Failure -> throw error.toDormException(operation)
    }

    private fun CommunityError.toDormException(operation: String): DormCollaborationException {
        val unsupported = statusCode == 501 || code == "FEATURE_NOT_ENABLED"
        val kind = when {
            unsupported -> DormErrorKind.UNSUPPORTED
            statusCode == 401 -> DormErrorKind.AUTHENTICATION_REQUIRED
            statusCode == 403 && code !in setOf("REPAIR_PERMISSION_DENIED", "LEDGER_PERMISSION_DENIED", "DUTY_PERMISSION_DENIED") ->
                DormErrorKind.PERMISSION_DENIED
            this.kind == CommunityErrorKind.NETWORK -> DormErrorKind.NETWORK
            this.kind == CommunityErrorKind.CONTRACT -> DormErrorKind.CONTRACT
            else -> DormErrorKind.SERVER
        }
        return DormCollaborationException(
            kind = kind,
            message = if (unsupported) "当前云端暂未启用宿舍协作能力" else operation + "：" + message,
            retryable = if (unsupported) false else retryable,
            userAction = if (unsupported) null else userAction,
        )
    }
}

// 云端将带时区的发生时间转成 UTC 毫秒，端侧冻结的原始请求可能保留纳秒。
private fun sameLedgerTime(request: String, receipt: String): Boolean = try {
    OffsetDateTime.parse(request).toInstant().toEpochMilli() == OffsetDateTime.parse(receipt).toInstant().toEpochMilli()
} catch (_: DateTimeParseException) {
    false
}

private fun validateCloudLedgerEntryInvariants(entry: DormLedgerEntry) {
    try {
        validateDormLedgerEntryInvariants(entry)
    } catch (error: IllegalArgumentException) {
        throw DormCollaborationException(
            DormErrorKind.CONTRACT,
            "云端账本记录违反整数分/分摊守恒契约：" + error.message,
            retryable = false,
            cause = error,
        )
    }
}

private fun splitRuleParticipantIds(rule: DormSplitRule): Set<String> = when (rule.type) {
    DormSplitRuleType.EQUAL -> emptySet()
    DormSplitRuleType.SELECTED -> rule.participantMemberIds.toSet()
    DormSplitRuleType.RATIOS -> rule.ratioWeights.keys
    DormSplitRuleType.STAY_DAYS -> rule.stayDays.keys
}

private fun validateCloudSharesMatchCoreLedger(
    amountFen: Long,
    rule: DormSplitRule,
    activeMemberIds: Collection<String>,
    expectedShares: List<DormSplitShare>,
) {
    try {
        validateSharesMatchCoreLedger(amountFen, rule, activeMemberIds, expectedShares)
    } catch (error: IllegalArgumentException) {
        throw DormCollaborationException(
            DormErrorKind.CONTRACT,
            "云端分摊结果与 core:ledger largest-remainder 语义不一致",
            retryable = false,
            cause = error,
        )
    }
}

internal fun validateBalanceInvariant(
    balances: DormLedgerBalances,
    expectedGroupId: String,
    expectedSchoolId: String,
) {
    if (balances.groupId != expectedGroupId || balances.schoolId != expectedSchoolId) {
        throw DormCollaborationException(DormErrorKind.CONTRACT, "云端账本余额 group/school scope 不匹配", retryable = false)
    }
    if (balances.balanceRevision < 0L) {
        throw DormCollaborationException(DormErrorKind.CONTRACT, "云端账本 balance_revision 为负", retryable = false)
    }
    if (balances.members.distinctBy { it.memberId }.size != balances.members.size) {
        throw DormCollaborationException(DormErrorKind.CONTRACT, "云端账本余额成员行重复", retryable = false)
    }
    for (member in balances.members) {
        if (member.outboundSettlementFen < 0L || member.inboundSettlementFen < 0L) {
            throw DormCollaborationException(DormErrorKind.CONTRACT, "云端结算聚合金额为负", retryable = false)
        }
        val expected = java.math.BigInteger.valueOf(member.postingCreditFen)
            .subtract(java.math.BigInteger.valueOf(member.shareCostFen))
            .add(java.math.BigInteger.valueOf(member.outboundSettlementFen))
            .subtract(java.math.BigInteger.valueOf(member.inboundSettlementFen))
        if (expected != java.math.BigInteger.valueOf(member.balanceFen)) {
            throw DormCollaborationException(DormErrorKind.CONTRACT, "云端账本余额行公式不成立", retryable = false)
        }
    }
    val sum = balances.members.fold(java.math.BigInteger.ZERO) { acc, member -> acc.add(java.math.BigInteger.valueOf(member.balanceFen)) }
    if (sum != java.math.BigInteger.ZERO || balances.zeroSumCheckFen != 0L) {
        throw DormCollaborationException(DormErrorKind.CONTRACT, "云端账本余额 zero-sum 校验失败", retryable = false)
    }
}

private fun JsonValue?.requireObj(label: String) = this as? JsonValue.Obj
    ?: throw DormCollaborationException(DormErrorKind.CONTRACT, "契约响应缺少对象：$label", retryable = false)

private fun JsonValue.Obj.required(key: String): JsonValue = fields[key]
    ?: throw DormCollaborationException(DormErrorKind.CONTRACT, "契约响应缺少字段：$key", retryable = false)

private fun JsonValue.Obj.string(key: String): String = required(key).stringOrNull()
    ?: throw DormCollaborationException(DormErrorKind.CONTRACT, "契约字段不是字符串：$key", retryable = false)

private fun JsonValue.Obj.nullableString(key: String): String? {
    val value = required(key)
    if (value == JsonValue.Null) return null
    return value.stringOrNull() ?: throw DormCollaborationException(DormErrorKind.CONTRACT, "契约字段不是可空字符串：$key", retryable = false)
}

/** OpenAPI 中未列入 required 的可空字段：缺失与 JSON null 都按 null 处理；存在但类型错误仍 fail-closed。 */
private fun JsonValue.Obj.optionalNullableString(key: String): String? {
    val value = fields[key] ?: return null
    if (value == JsonValue.Null) return null
    return value.stringOrNull() ?: throw DormCollaborationException(DormErrorKind.CONTRACT, "契约可选字段不是字符串：$key", retryable = false)
}

private fun JsonValue.Obj.long(key: String): Long {
    val literal = (required(key) as? JsonValue.Num)?.literal
        ?: throw DormCollaborationException(DormErrorKind.CONTRACT, "契约字段不是整数：$key", retryable = false)
    return literal.toLongOrNull()
        ?: throw DormCollaborationException(DormErrorKind.CONTRACT, "契约整数超出 int64：$key", retryable = false)
}

private fun JsonValue.Obj.int(key: String): Int {
    val value = long(key)
    if (value < Int.MIN_VALUE || value > Int.MAX_VALUE) {
        throw DormCollaborationException(DormErrorKind.CONTRACT, "契约整数超出 int32：$key", retryable = false)
    }
    return value.toInt()
}

private fun JsonValue.Obj.array(key: String): List<JsonValue> = requireArray(required(key), key)

private fun requireArray(value: JsonValue?, label: String): List<JsonValue> = value?.asArrOrNull?.items
    ?: throw DormCollaborationException(DormErrorKind.CONTRACT, "契约字段不是数组：$label", retryable = false)

private fun requireWireValue(value: String, allowed: Set<String>, label: String): String {
    if (value !in allowed) {
        throw DormCollaborationException(DormErrorKind.CONTRACT, "未知 " + label + ": " + value, retryable = false)
    }
    return value
}

private fun parseDormGroup(obj: JsonValue.Obj): DormGroupSummary = DormGroupSummary(
    groupId = obj.string("group_id"),
    schoolId = obj.string("school_id"),
    name = obj.string("name"),
    description = obj.optionalNullableString("description"),
    memberCount = obj.int("member_count"),
    myRole = obj.string("my_role"),
)

private fun parseDormMember(obj: JsonValue.Obj): DormMember = DormMember(
    memberId = obj.string("member_id"),
    cloudUserId = obj.string("cloud_user_id"),
    displayName = obj.nullableString("display_name"),
    role = obj.string("role"),
    status = obj.string("status"),
    joinedAt = obj.optionalNullableString("joined_at"),
    leftAt = obj.optionalNullableString("left_at"),
)

private fun parseSplitRule(obj: JsonValue.Obj): DormSplitRule {
    val type = when (obj.string("type")) {
        "EQUAL" -> DormSplitRuleType.EQUAL
        "SELECTED" -> DormSplitRuleType.SELECTED
        "RATIOS" -> DormSplitRuleType.RATIOS
        "STAY_DAYS" -> DormSplitRuleType.STAY_DAYS
        else -> throw DormCollaborationException(DormErrorKind.CONTRACT, "未知 split_rule.type", retryable = false)
    }
    val participants = obj.fields["participant_member_ids"]?.asArrOrNull?.items?.map {
        it.stringOrNull() ?: throw DormCollaborationException(DormErrorKind.CONTRACT, "participant_member_ids 含非字符串", retryable = false)
    } ?: emptyList()
    val ratios = obj.fields["ratio_weights"]?.asArrOrNull?.items?.associate {
        val row = it.requireObj("ratio weight")
        row.string("member_id") to row.long("weight")
    } ?: emptyMap()
    val stayDays = obj.fields["stay_days"]?.asArrOrNull?.items?.associate {
        val row = it.requireObj("stay days")
        row.string("member_id") to row.long("days")
    } ?: emptyMap()
    return try {
        DormSplitRule(type, participants, ratios, stayDays)
    } catch (error: IllegalArgumentException) {
        throw DormCollaborationException(DormErrorKind.CONTRACT, "split_rule 违反契约: " + error.message, retryable = false, cause = error)
    }
}

private fun parseDormLedgerEntry(obj: JsonValue.Obj): DormLedgerEntry = DormLedgerEntry(
    entryId = obj.string("entry_id"),
    groupId = obj.string("group_id"),
    schoolId = obj.string("school_id"),
    kind = when (obj.string("entry_kind")) {
        "EXPENSE" -> DormLedgerEntryKind.EXPENSE
        "REFUND" -> DormLedgerEntryKind.REFUND
        "CORRECTION" -> DormLedgerEntryKind.CORRECTION
        else -> throw DormCollaborationException(DormErrorKind.CONTRACT, "未知 entry_kind", retryable = false)
    },
    correctsEntryId = obj.nullableString("corrects_entry_id"),
    correctionReason = obj.nullableString("correction_reason"),
    title = obj.string("title"),
    note = obj.nullableString("note"),
    amountFen = obj.long("amount_fen"),
    paidByMemberId = obj.string("paid_by_member_id"),
    occurredAt = obj.string("occurred_at"),
    splitRule = parseSplitRule(obj.required("split_rule").requireObj("split_rule")),
    shares = obj.array("shares").map {
        val row = it.requireObj("split share")
        DormSplitShare(row.string("participant_member_id"), row.long("amount_fen"))
    },
    createdByMemberId = obj.string("created_by_member_id"),
    createdAt = obj.string("created_at"),
)

private fun parseDormLedgerBalances(obj: JsonValue.Obj): DormLedgerBalances = DormLedgerBalances(
    groupId = obj.string("group_id"),
    schoolId = obj.string("school_id"),
    balanceRevision = obj.long("balance_revision"),
    generatedAt = obj.string("generated_at"),
    zeroSumCheckFen = obj.long("zero_sum_check_fen"),
    members = obj.array("members").map {
        val row = it.requireObj("member balance")
        DormMemberBalance(
            memberId = row.string("member_id"),
            postingCreditFen = row.long("posting_credit_fen"),
            shareCostFen = row.long("share_cost_fen"),
            outboundSettlementFen = row.long("outbound_settlement_fen"),
            inboundSettlementFen = row.long("inbound_settlement_fen"),
            balanceFen = row.long("balance_fen"),
        )
    },
)

private fun parseDormSettlement(obj: JsonValue.Obj): DormSettlement = try {
    DormSettlement(
        settlementId = obj.string("settlement_id"),
        debtorMemberId = obj.string("debtor_member_id"),
        creditorMemberId = obj.string("creditor_member_id"),
        amountFen = obj.long("amount_fen"),
        basisBalanceRevision = obj.long("basis_balance_revision"),
        status = dormSettlementStatusFromWire(obj.string("status")),
        note = obj.nullableString("note"),
        createdAt = obj.string("created_at"),
        debtorConfirmedAt = obj.nullableString("debtor_confirmed_at"),
        creditorConfirmedAt = obj.nullableString("creditor_confirmed_at"),
        confirmedAt = obj.nullableString("confirmed_at"),
        cancelledAt = obj.nullableString("cancelled_at"),
    ).also(::validateDormSettlementInvariants)
} catch (error: IllegalArgumentException) {
    throw DormCollaborationException(DormErrorKind.CONTRACT, "结算记录违反契约: " + error.message, retryable = false, cause = error)
}

private fun parseDormDutyRota(obj: JsonValue.Obj): DormDutyRota = DormDutyRota(
    rotaId = obj.string("rota_id"),
    title = obj.string("title"),
    description = obj.nullableString("description"),
    rotationMemberIds = obj.array("rotation_member_ids").map { it.stringOrNull() ?: throw DormCollaborationException(DormErrorKind.CONTRACT, "rotation_member_ids 含非字符串", retryable = false) },
    frequency = requireWireValue(obj.string("frequency"), setOf("DAILY", "WEEKLY"), "值日 frequency"),
    daysOfWeek = obj.array("days_of_week").map { (it as? JsonValue.Num)?.literal?.toIntOrNull() ?: throw DormCollaborationException(DormErrorKind.CONTRACT, "days_of_week 含非整数", retryable = false) },
    startDate = obj.string("start_date"),
    endDate = obj.nullableString("end_date"),
    timeZone = obj.string("time_zone"),
    status = requireWireValue(obj.string("status"), setOf("ACTIVE", "PAUSED", "ARCHIVED"), "值日轮班 status"),
    generatedThroughDate = obj.nullableString("generated_through_date"),
    generateWeeksAhead = obj.int("generate_weeks_ahead").also { require(it in 1..12) },
    updatedAt = obj.string("updated_at"),
)

private fun parseDormDutyTask(obj: JsonValue.Obj): DormDutyTask = try {
    DormDutyTask(
        taskId = obj.string("task_id"),
        rotaId = obj.string("rota_id"),
        title = obj.string("title"),
        assignedMemberId = obj.string("assigned_member_id"),
        dueDate = obj.string("due_date"),
        status = dormDutyTaskStatusFromWire(obj.string("status")),
        completionNote = obj.nullableString("completion_note"),
        confirmationNote = obj.nullableString("confirmation_note"),
        skipReason = obj.nullableString("skip_reason"),
    )
} catch (error: IllegalArgumentException) {
    throw DormCollaborationException(DormErrorKind.CONTRACT, "值日任务违反契约: " + error.message, retryable = false, cause = error)
}

private fun parseDormDutySwap(obj: JsonValue.Obj): DormDutySwap = DormDutySwap(
    swapId = obj.string("swap_id"),
    rotaId = obj.string("rota_id"),
    dutyTaskId = obj.string("duty_task_id"),
    type = requireWireValue(obj.string("type"), setOf("SWAP", "COVER"), "换班 type"),
    requestedByMemberId = obj.string("requested_by_member_id"),
    targetMemberId = obj.string("target_member_id"),
    reason = obj.nullableString("reason"),
    status = requireWireValue(obj.string("status"), setOf("PENDING", "ACCEPTED", "REJECTED", "CANCELLED"), "换班 status"),
    resolutionNote = obj.nullableString("resolution_note"),
)

private fun parseDormRepairTicket(obj: JsonValue.Obj): DormRepairTicket = DormRepairTicket(
    repairId = obj.string("repair_id"),
    title = obj.string("title"),
    category = requireWireValue(obj.string("category"), setOf("PLUMBING", "ELECTRICAL", "FURNITURE", "NETWORK", "CLEANING", "SAFETY", "OTHER"), "报修 category"),
    locationText = obj.string("location_text"),
    description = obj.string("description"),
    reporterMemberId = obj.string("reporter_member_id"),
    assignedMemberId = obj.nullableString("assigned_member_id"),
    status = requireWireValue(obj.string("status"), setOf("OPEN", "TRIAGED", "IN_PROGRESS", "RESOLVED", "REJECTED", "CLOSED"), "报修 status"),
    resolutionNote = obj.nullableString("resolution_note"),
    reviewId = obj.nullableString("review_id"),
    createdAt = obj.string("created_at"),
    updatedAt = obj.string("updated_at"),
)
