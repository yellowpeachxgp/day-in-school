package cn.edu.haut.campus.core.inbox.android

import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.InboxItemEntity
import cn.edu.haut.campus.core.inbox.ApplyPreviewItem
import cn.edu.haut.campus.core.inbox.InboxActionEditor
import cn.edu.haut.campus.core.inbox.InboxApplyPlanner
import cn.edu.haut.campus.core.inbox.InboxProposalStatus
import cn.edu.haut.campus.core.inbox.InboxItemStatus
import cn.edu.haut.campus.core.inbox.NoticeFingerprintFactory
import cn.edu.haut.campus.core.inbox.OccurrenceChange
import cn.edu.haut.campus.core.inbox.ProposedAction
import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.ClassOccurrence
import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.timeline.BusyLevel
import cn.edu.haut.campus.core.timeline.PersonalEventDraft
import cn.edu.haut.campus.core.timeline.TimelineEventId
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.core.timeline.TimelineTimeSemantics
import cn.edu.haut.campus.core.vault.RoomPersonalEventStore
import java.time.Instant
import kotlinx.coroutines.CancellationException

/** 单条候选应用结果；失败不抛出中断整批，错误文本只含类别不含通知内容。 */
data class InboxApplyItemResult(
    val key: String,
    val applied: Boolean,
    val refs: List<EntityRef>,
    val errorKind: String? = null
)

/** 只在详情页创建，绑定已持久化的候选版本、有效差异及选中的课程实例。 */
class InboxConfirmation internal constructor(
    internal val proposal: InboxProposalView,
    internal val plan: InboxApplicationPlan,
    internal val owner: Any
) {
    val preview: ApplyPreviewItem get() = plan.preview
}

internal data class InboxApplicationPlan(
    val preview: ApplyPreviewItem,
    val fingerprint: String,
    val intentFingerprint: String,
    val source: ClassOccurrence?,
    val termId: String?,
    val eventUpdate: InboxEventUpdate.Plan? = null
)

/** 将已展示的预览与当前 Profile、Room 事务及业务审计链绑定。 */
class InboxProposalApplier internal constructor(
    private val repository: CampusRepository,
    private val store: RoomInboxStore,
    private val occurrenceResolver: InboxOccurrenceResolver,
    private val personalEventStore: RoomPersonalEventStore?,
    private val scope: SchoolAccountScope,
    private val withCurrentSession: suspend (Long?, suspend () -> InboxApplyItemResult) -> InboxApplyItemResult?,
    private val missingDateBasis: suspend (InboxItemEntity) -> Boolean,
    private val clock: () -> Instant = Instant::now
) {
    private val confirmationOwner = Any()

    suspend fun previewForProposal(proposal: InboxProposalView, edits: Map<String, String>): InboxConfirmation {
        val action = InboxActionEditor.applyEdits(proposal.action, edits, repository.timeZone)
        return store.transaction {
            check(store.getProposal(proposal.entity.id) == proposal && proposal.status == InboxProposalStatus.PENDING) {
                "候选已变化，请查看最新预览"
            }
            val item = checkNotNull(store.getItem(proposal.entity.inboxItemId))
            val plan = prepare(proposal.entity.id, action, Instant.ofEpochMilli(item.receivedAtEpochMs))
            val previewedPlan = if (missingDateBasis(item)) {
                plan.copy(preview = plan.preview.copy(blockingIssues = plan.preview.blockingIssues +
                    "缺少原消息日期，请补充后重新解析"))
            } else {
                plan
            }
            InboxConfirmation(proposal, previewedPlan, confirmationOwner)
        }
    }

    suspend fun applyConfirmed(confirmed: InboxConfirmation, generation: Long? = null): InboxApplyItemResult {
        val id = confirmed.proposal.entity.id
        if (confirmed.owner !== confirmationOwner) return rejected(id, "session-changed")
        return try {
            withCurrentSession(generation) { store.transaction { applyOne(confirmed) } }
                ?: rejected(id, "session-changed")
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            rejected(id, error.javaClass.simpleName)
        }
    }

    private suspend fun applyOne(confirmed: InboxConfirmation): InboxApplyItemResult {
        val plan = confirmed.plan
        val id = plan.preview.key
        val proposal = store.getProposal(id)
        val itemId = confirmed.proposal.entity.inboxItemId
        val item = store.getItem(itemId)
        if (proposal == null || proposal != confirmed.proposal || proposal.status != InboxProposalStatus.PENDING ||
            item?.status != InboxItemStatus.PENDING.name
        ) return rejected(id, "proposal-changed")
        if (missingDateBasis(item) || !plan.preview.applicable) return rejected(id, "blocking-issues")

        // 同一业务结果的并发确认可以关联赢家的回执。发现回执后不会触发业务写入。
        val previewedRefs = plan.preview.duplicateAppliedRefs
        val existing = if (plan.source == null && plan.preview.action is ProposedAction.ModifyCourseOccurrence) {
            store.getAppliedRefsByFingerprint(plan.intentFingerprint, matchIntent = true)
        } else {
            store.getAppliedRefsByFingerprint(plan.fingerprint)
        }
        if (existing.any { it.type == EntityType.PERSONAL_EVENT && personalEventStore?.readDraft(TimelineEventId(it.id)) == null }) {
            return rejected(id, "preview-changed")
        }
        if (existing.size > 1 || (previewedRefs.isNotEmpty() && existing != previewedRefs)) {
            return rejected(id, "preview-changed")
        }
        val receivedAt = Instant.ofEpochMilli(item.receivedAtEpochMs)
        val refs = existing.ifEmpty {
            val current = prepare(id, plan.preview.action, receivedAt)
            if (current != plan) return rejected(id, "preview-changed")
            val itemRef = EntityRef(EntityType.INBOX_ITEM, itemId, scope)
            when (val action = plan.preview.action) {
                is ProposedAction.ModifyCourseOccurrence -> listOf(applyCourseChange(action, current))
                is ProposedAction.CreateEvent -> listOf(applyCreateEvent(action, itemRef, plan.fingerprint))
                is ProposedAction.CreateTask -> listOf(applyCreateTask(action, itemRef, plan.fingerprint, receivedAt))
                is ProposedAction.UpdateExisting -> {
                    val draft = checkNotNull(current.eventUpdate).draft
                    val events = checkNotNull(personalEventStore)
                    val updated = events.upsert(draft.copy(links = (draft.links + itemRef).distinct()), Actor.INBOX)
                    check(updated.value == action.target.id)
                    listOf(action.target)
                }
            }
        }
        val now = clock()
        store.markApplied(id, plan.fingerprint, plan.intentFingerprint, refs, now)
        store.recomputeItemStatus(itemId, now)
        return InboxApplyItemResult(id, applied = true, refs = refs)
    }

    private suspend fun prepare(id: String, action: ProposedAction, receivedAt: Instant): InboxApplicationPlan {
        val intent = NoticeFingerprintFactory.fingerprint(scope, action)
        val selection = (action as? ProposedAction.ModifyCourseOccurrence)?.let { occurrenceResolver.resolve(it) }
        val source = selection?.occurrence
        val target = (action as? ProposedAction.UpdateExisting)?.takeIf {
            it.target.type == EntityType.PERSONAL_EVENT && it.target.scope == scope
        }
        val previous = target?.let { personalEventStore?.readDraft(TimelineEventId(it.target.id)) }
        val eventUpdate = if (target != null && previous != null) InboxEventUpdate.plan(previous, target) else null
        val base = InboxApplyPlanner.buildItem(
            id, action, selection?.snapshot(), selection?.periods.orEmpty(), courseIssue = selection?.issue,
            existingTitle = eventUpdate?.original?.draft?.title,
            zone = previous?.draft?.zone ?: repository.timeZone, receivedAt = receivedAt
        )
        val effective = base.effectiveReschedule
        val normalized = if (action is ProposedAction.ModifyCourseOccurrence && effective != null) {
            action.copy(change = OccurrenceChange.Reschedule(
                effective.targetDate, startPeriod = effective.startPeriod, endPeriod = effective.endPeriod,
                room = effective.room.takeIf { it.isNotBlank() }
            ))
        } else {
            action
        }
        val fingerprint = if (source == null) intent else {
            val actionFingerprint = NoticeFingerprintFactory.fingerprint(scope, normalized)
            Digests.sha256Hex(actionFingerprint + "\n" + selection?.termId + "\n" + source.occurrenceId)
        }
        val duplicates = when {
            action !is ProposedAction.ModifyCourseOccurrence -> store.getAppliedRefsByFingerprint(fingerprint)
            source != null -> store.getAppliedRefsByFingerprint(fingerprint, allowLegacy = false)
            selection?.issue == null -> store.getAppliedRefsByFingerprint(intent, matchIntent = true)
            else -> emptyList()
        }
        val missingTarget = duplicates.any {
            it.type == EntityType.PERSONAL_EVENT && personalEventStore?.readDraft(TimelineEventId(it.id)) == null
        }
        val createAction = action is ProposedAction.CreateEvent || action is ProposedAction.CreateTask
        val createId = if (createAction) stableEventId(fingerprint) else null
        val suppliedId = (action as? ProposedAction.CreateEvent)?.draft?.id
        val preview = if (createId != null && suppliedId != null && suppliedId != createId) {
            base.copy(blockingIssues = base.blockingIssues + "新建候选指向已有标识，请重新解析通知")
        } else if (missingTarget) {
            base.copy(blockingIssues = base.blockingIssues + "此前应用的原事项已不存在")
        } else if (createId != null && duplicates.isEmpty() && personalEventStore?.readDraft(createId) != null) {
            base.copy(blockingIssues = base.blockingIssues + "本身份已有同一标识的日程，请核对原事项")
        } else if (duplicates.size == 1 && (base.applicable || source == null)) {
            InboxApplyPlanner.buildItem(
                id, action, selection?.snapshot(), selection?.periods.orEmpty(), duplicates,
                existingTitle = previous?.draft?.title, zone = previous?.draft?.zone ?: repository.timeZone, receivedAt = receivedAt
            )
        } else if (duplicates.size > 1) {
            base.copy(blockingIssues = base.blockingIssues + "重复通知对应多个原记录，请核对")
        } else if (effective != null && selection?.otherTargetOccurrences.orEmpty().any {
                it.startPeriod <= effective.endPeriod && it.endPeriod >= effective.startPeriod
            }
        ) {
            base.copy(blockingIssues = base.blockingIssues + "目标节次已有同一课程，请核对调入安排")
        } else {
            base
        }
        return InboxApplicationPlan(preview, fingerprint, intent, source, selection?.termId, eventUpdate)
    }

    private suspend fun applyCourseChange(
        action: ProposedAction.ModifyCourseOccurrence,
        plan: InboxApplicationPlan
    ): EntityRef {
        val occurrence = checkNotNull(plan.source)
        val termId = checkNotNull(plan.termId)
        val timetable = repository.timetableRepository
        val appliedId = when (val change = action.change) {
            is OccurrenceChange.Cancel -> {
                timetable.cancelClassOccurrenceOnDate(
                    occurrence, termId, change.reason ?: "单次停课", Actor.INBOX, "inbox-notice-cancel"
                )
                check(occurrenceResolver.activeOn(occurrenceResolver.read(), occurrence.date)
                    .none { it.occurrenceId == occurrence.occurrenceId }) { "课表未确认停课结果" }
                occurrence.occurrenceId
            }
            is OccurrenceChange.Reschedule -> {
                val effective = checkNotNull(plan.preview.effectiveReschedule)
                timetable.rescheduleSingleOccurrenceCrossDate(
                    occurrence, termId, effective.targetDate, effective.startPeriod, effective.endPeriod,
                    effective.room, actor = Actor.INBOX, actorDetail = "inbox-notice-reschedule"
                )
                val updated = occurrenceResolver.read()
                check(occurrenceResolver.activeOn(updated, occurrence.date)
                    .none { it.occurrenceId == occurrence.occurrenceId }) { "课表仍保留原实例" }
                occurrenceResolver.activeOn(updated, effective.targetDate).single {
                    it.courseId == occurrence.courseId && it.startPeriod == effective.startPeriod &&
                        it.endPeriod == effective.endPeriod && it.rawRoom == effective.room &&
                        it.startTime == effective.startTime && it.endTime == effective.endTime
                }.occurrenceId
            }
            is OccurrenceChange.ChangeRoom -> {
                timetable.saveSingleDayOccurrenceEdit(
                    occurrence, termId, occurrence.startPeriod, occurrence.endPeriod, change.room,
                    "单次换教室", Actor.INBOX, "inbox-notice-change-room"
                )
                occurrenceResolver.activeOn(occurrenceResolver.read(), occurrence.date).single {
                    it.occurrenceId == occurrence.occurrenceId && it.rawRoom == change.room
                }.occurrenceId
            }
        }
        return EntityRef(EntityType.COURSE_OCCURRENCE, appliedId, scope)
    }

    private fun rejected(id: String, kind: String) =
        InboxApplyItemResult(id, applied = false, refs = emptyList(), errorKind = kind)

    private fun stableEventId(fingerprint: String): TimelineEventId =
        TimelineEventId(PersonalEventDraft.PERSONAL_TIMELINE_SOURCE + ":inbox-" + fingerprint.take(32))

    private suspend fun applyCreateEvent(
        action: ProposedAction.CreateEvent,
        itemRef: EntityRef,
        fingerprint: String
    ): EntityRef {
        val store = checkNotNull(personalEventStore) { "个人日程存储未就绪" }
        val stableId = stableEventId(fingerprint)
        val draft = action.draft.copy(
            id = stableId,
            sourceEntity = action.draft.sourceEntity ?: itemRef,
            links = (action.draft.links + listOfNotNull(itemRef)).distinct()
        )
        val written = store.upsert(draft, Actor.INBOX)
        return EntityRef(EntityType.PERSONAL_EVENT, written.value, scope)
    }

    private suspend fun applyCreateTask(
        action: ProposedAction.CreateTask,
        itemRef: EntityRef,
        fingerprint: String,
        receivedAt: Instant
    ): EntityRef {
        val store = personalEventStore ?: throw IllegalStateException("personal-event-store-missing")
        val zone = repository.timeZone
        val start = action.due ?: receivedAt
        val stableId = stableEventId(fingerprint)
        val provenance = cn.edu.haut.campus.core.model.DataProvenance(
            providerId = "core.inbox",
            schoolId = scope.schoolId,
            accountId = scope.accountId,
            sourceSystem = "user-shared-notice",
            sourceRecordId = itemRef.id,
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
            timeSemantics = if (action.due == null) TimelineTimeSemantics.UNCERTAIN else TimelineTimeSemantics.DEADLINE,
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

}
