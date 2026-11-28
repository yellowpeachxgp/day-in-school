package cn.edu.haut.campus.core.inbox.android

import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.inboxEntityWritePort
import cn.edu.haut.campus.core.inbox.ApplyPreview
import cn.edu.haut.campus.core.inbox.ApplyPreviewItem
import cn.edu.haut.campus.core.inbox.InboxApplyPlanner
import cn.edu.haut.campus.core.inbox.InboxProposalStatus
import cn.edu.haut.campus.core.inbox.NoticeFingerprintFactory
import cn.edu.haut.campus.core.inbox.OccurrenceChange
import cn.edu.haut.campus.core.inbox.ProposalApplier
import cn.edu.haut.campus.core.inbox.ProposedAction
import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.timeline.BusyLevel
import cn.edu.haut.campus.core.timeline.PersonalEventDraft
import cn.edu.haut.campus.core.timeline.TimelineEventId
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.core.vault.RoomPersonalEventStore
import java.time.Instant

/** 单条候选应用结果；失败不抛出中断整批，错误文本只含类别不含通知内容。 */
data class InboxApplyItemResult(
    val key: String,
    val applied: Boolean,
    val refs: List<EntityRef>,
    val errorKind: String? = null
)

/**
 * 改课/日程/待办的应用执行器。硬性规则的执行侧：preview 的 diff 与 apply 的写入共用
 * 同一 InboxApplyPlanner 参数求解；写入全部走 Actor.INBOX 与 EntityWriter 审计链；
 * 指纹幂等收敛——相同提案此前已应用时引用既有目标，绝不重复创建。
 */
class InboxProposalApplier(
    private val repository: CampusRepository,
    private val store: RoomInboxStore,
    private val occurrenceResolver: InboxOccurrenceResolver,
    private val personalEventStore: RoomPersonalEventStore?,
    private val scope: SchoolAccountScope,
    private val clock: () -> Instant = Instant::now
) : ProposalApplier {

    private val fingerprintLookup = object : cn.edu.haut.campus.core.inbox.InboxAppliedFingerprintLookup {
        override suspend fun findAppliedRefs(fingerprint: String, excludeProposalId: String?): List<EntityRef> =
            store.getAppliedRefsByFingerprint(fingerprint, excludeProposalId)
    }
    private val planner = InboxApplyPlanner(
        occurrenceLookup = occurrenceResolver,
        appliedFingerprintLookup = fingerprintLookup,
        fingerprintOf = { action -> NoticeFingerprintFactory.fingerprint(scope, action) }
    )

    override suspend fun preview(p: List<ProposedAction>): ApplyPreview = planner.buildPreview(p)

    /** 确认页按候选 id 键控构建预览；UI 逐项展示/编辑后用同一 key 回写应用。 */
    suspend fun previewForProposal(proposalId: String, action: ProposedAction): ApplyPreviewItem =
        planner.buildItem(proposalId, action)

    /** MASTER_PLAN 接口形状的动作级应用；生产路径应走 applyProposals 以同步候选状态。 */
    override suspend fun apply(confirmed: ApplyPreview): List<EntityRef> {
        val results = applyItems(confirmed.items, proposalIdByKey = emptyMap(), itemRef = null)
        return results.flatMap { it.refs }
    }

    /**
     * 候选级应用：逐条复核阻断条件 → 执行写入 → 更新候选状态与条目状态归约。
     * 单条失败不影响其他候选；失败候选保持 PENDING 并在返回值标注 errorKind。
     */
    /**
     * 候选级应用。调用方必须把 ApplyPreviewItem.key 设为候选 id（view.entity.id），
     * 结果按同一 key 回写候选状态；单条失败不影响其他候选。
     */
    suspend fun applyProposals(
        itemId: String,
        selections: List<Pair<InboxProposalView, ApplyPreviewItem>>
    ): List<InboxApplyItemResult> {
        val itemRef = EntityRef(EntityType.INBOX_ITEM, itemId, scope)
        selections.forEach { (view, item) ->
            require(item.key == view.entity.id) { "预览项 key 必须是候选 id，否则无法回写状态" }
        }
        val results = applyItems(selections.map { it.second }, emptyMap(), itemRef)
        val now = clock()
        results.forEach { result ->
            if (result.applied) {
                store.markProposalOutcome(result.key, InboxProposalStatus.APPLIED, result.refs, now)
            }
        }
        store.recomputeItemStatus(itemId, now)
        return results
    }

    private suspend fun applyItems(
        items: List<ApplyPreviewItem>,
        proposalIdByKey: Map<String, String>,
        itemRef: EntityRef?
    ): List<InboxApplyItemResult> {
        return items.map { item ->
            if (!item.applicable) {
                return@map InboxApplyItemResult(item.key, applied = false, refs = emptyList(), errorKind = "blocking-issues")
            }
            runCatching {
                applyOne(item, proposalIdByKey[item.key], itemRef)
            }.getOrElse { error ->
                if (error is kotlinx.coroutines.CancellationException) throw error
                InboxApplyItemResult(item.key, applied = false, refs = emptyList(), errorKind = error.javaClass.simpleName)
            }
        }
    }

    private suspend fun applyOne(item: ApplyPreviewItem, proposalId: String?, itemRef: EntityRef?): InboxApplyItemResult {
        val action = item.action
        val fingerprint = NoticeFingerprintFactory.fingerprint(scope, action)
        // 指纹幂等收敛：相同提案此前已应用（含其他条目），直接引用既有目标，不重复创建。
        val existing = store.getAppliedRefsByFingerprint(fingerprint, excludeProposalId = proposalId)
        if (existing.isNotEmpty()) {
            return InboxApplyItemResult(item.key, applied = true, refs = existing)
        }
        val refs = when (action) {
            is ProposedAction.ModifyCourseOccurrence -> applyCourseChange(action)
            is ProposedAction.CreateEvent -> listOf(applyCreateEvent(action, itemRef))
            is ProposedAction.CreateTask -> listOf(applyCreateTask(action, itemRef, fingerprint))
            is ProposedAction.UpdateExisting -> listOf(applyUpdateExisting(action))
        }
        return InboxApplyItemResult(item.key, applied = refs.isNotEmpty(), refs = refs)
    }

    private suspend fun applyCourseChange(action: ProposedAction.ModifyCourseOccurrence): List<EntityRef> {
        val resolved = occurrenceResolver.resolveClassOccurrence(action.courseRef.id, action.date)
            ?: throw IllegalStateException("occurrence-missing")
        val (occurrence, termId) = resolved
        when (val change = action.change) {
            is OccurrenceChange.Cancel -> {
                repository.timetableRepository.cancelClassOccurrenceOnDate(
                    occ = occurrence,
                    termId = termId,
                    reason = change.reason ?: "单次停课",
                    actor = Actor.INBOX,
                    actorDetail = "inbox-notice-cancel"
                )
            }
            is OccurrenceChange.Reschedule -> {
                val snapshot = occurrenceResolver.findOccurrence(action.courseRef, action.date)
                    ?: throw IllegalStateException("occurrence-missing")
                val effective = InboxApplyPlanner.resolveRescheduleParams(change, snapshot)
                repository.timetableRepository.rescheduleSingleOccurrenceCrossDate(
                    occ = occurrence,
                    termId = termId,
                    targetDate = effective.targetDate,
                    newStartPeriod = effective.startPeriod,
                    newEndPeriod = effective.endPeriod,
                    newRoom = effective.room,
                    reason = null,
                    actor = Actor.INBOX,
                    actorDetail = "inbox-notice-reschedule"
                )
            }
            is OccurrenceChange.ChangeRoom -> {
                repository.timetableRepository.saveSingleDayOccurrenceEdit(
                    occ = occurrence,
                    termId = termId,
                    newStartPeriod = occurrence.startPeriod,
                    newEndPeriod = occurrence.endPeriod,
                    newRoom = change.room,
                    reason = "单次换教室",
                    actor = Actor.INBOX,
                    actorDetail = "inbox-notice-change-room"
                )
            }
        }
        return listOf(EntityRef(EntityType.COURSE_OCCURRENCE, occurrence.occurrenceId, scope))
    }

    private suspend fun applyCreateEvent(action: ProposedAction.CreateEvent, itemRef: EntityRef?): EntityRef {
        val store = personalEventStore ?: throw IllegalStateException("personal-event-store-missing")
        val fingerprint = NoticeFingerprintFactory.fingerprint(scope, action)
        val stableId = TimelineEventId(PersonalEventDraft.PERSONAL_TIMELINE_SOURCE + ":inbox-" + fingerprint.substring(0, 32))
        val draft = action.draft.copy(
            id = action.draft.id ?: stableId,
            sourceEntity = action.draft.sourceEntity ?: itemRef,
            links = (action.draft.links + listOfNotNull(itemRef)).distinct()
        )
        val written = store.upsert(draft, Actor.INBOX)
        return EntityRef(EntityType.PERSONAL_EVENT, written.value, scope)
    }

    private suspend fun applyCreateTask(action: ProposedAction.CreateTask, itemRef: EntityRef?, fingerprint: String): EntityRef {
        val store = personalEventStore ?: throw IllegalStateException("personal-event-store-missing")
        val zone = repository.timeZone
        val start = action.due ?: clock()
        val stableId = TimelineEventId(PersonalEventDraft.PERSONAL_TIMELINE_SOURCE + ":inbox-" + fingerprint.substring(0, 32))
        val provenance = cn.edu.haut.campus.core.model.DataProvenance(
            providerId = "core.inbox",
            schoolId = scope.schoolId,
            accountId = scope.accountId,
            sourceSystem = "user-shared-notice",
            sourceRecordId = itemRef?.id,
            fetchedAt = clock(),
            completeness = cn.edu.haut.campus.core.model.SnapshotCompleteness.COMPLETE,
            trust = cn.edu.haut.campus.core.model.VerificationLevel.UNVERIFIED,
            schemaVersion = 1
        )
        val note = if (action.checklist.isEmpty()) {
            null
        } else {
            action.checklist.joinToString("\n") { "- " + it }
        }
        val draft = PersonalEventDraft(
            id = stableId,
            scope = scope,
            kind = TimelineKind.TASK_DUE,
            title = action.title,
            note = note,
            start = start,
            end = null,
            timeSemantics = cn.edu.haut.campus.core.timeline.TimelineTimeSemantics.DEADLINE,
            zone = zone,
            status = cn.edu.haut.campus.core.timeline.EventStatus.SCHEDULED,
            busy = BusyLevel.FREE,
            provenance = provenance,
            sourceEntity = itemRef,
            links = listOfNotNull(itemRef)
        )
        val written = store.upsert(draft, Actor.INBOX)
        return EntityRef(EntityType.PERSONAL_EVENT, written.value, scope)
    }

    /**
     * 切片二没有任何解析器会产生 UpdateExisting；预览层已将其标记为不可应用。
     * 即使上层绕过预览直接调用，也在这里 fail-closed，绝不静默改写已有事项。
     */
    private suspend fun applyUpdateExisting(action: ProposedAction.UpdateExisting): EntityRef {
        throw IllegalStateException("update-existing-unsupported")
    }
}
