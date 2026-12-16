package cn.edu.haut.campus.core.inbox.android

import androidx.room.InvalidationTracker
import androidx.room.withTransaction
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.database.InboxItemEntity
import cn.edu.haut.campus.core.database.InboxProposalEntity
import cn.edu.haut.campus.core.inbox.InboxActionJsonCodec
import cn.edu.haut.campus.core.inbox.InboxIngestDecisions
import cn.edu.haut.campus.core.inbox.InboxItemStatus
import cn.edu.haut.campus.core.inbox.InboxProposalStatus
import cn.edu.haut.campus.core.inbox.ProposalGeneration
import cn.edu.haut.campus.core.inbox.ProposedAction
import cn.edu.haut.campus.core.inbox.Confidence
import cn.edu.haut.campus.core.inbox.TextSpan
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import java.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn

/** 解码后的候选视图：entity 承载状态与持久化元数据，action 是完整往返重建的提案。 */
data class InboxProposalView(
    val entity: InboxProposalEntity,
    val action: ProposedAction,
    val confidence: Map<String, Confidence>,
    val sourceSpans: List<TextSpan>
) {
    val status: InboxProposalStatus get() = InboxProposalStatus.valueOf(entity.status)
}

/** inbox_items/inbox_proposals 的 Room 适配。scope 过滤是硬边界：跨 Profile 行对本 store 不可见。 */
class RoomInboxStore(
    private val database: HautDatabase,
    private val scope: SchoolAccountScope
) {
    private val dao = database.inboxDao()

    internal fun observeItemChanges(): Flow<Unit> = observeChanges("inbox_items")

    internal fun observeProposalChanges(): Flow<Unit> = observeChanges("inbox_proposals")

    // Room 仅发失效信号；订阅和重发都不会在授权之外执行条目或候选查询。
    private fun observeChanges(table: String): Flow<Unit> = callbackFlow {
        val tracker = database.invalidationTracker
        val observer = object : InvalidationTracker.Observer(table) {
            override fun onInvalidated(tables: Set<String>) {
                trySend(Unit)
            }
        }
        tracker.addObserver(observer)
        trySend(Unit)
        awaitClose { tracker.removeObserver(observer) }
    }.conflate().flowOn(Dispatchers.IO)

    internal suspend fun getItemsSnapshot(): List<InboxItemEntity> =
        dao.getItemsSnapshot().filter { it.inScope() }

    suspend fun getItem(itemId: String): InboxItemEntity? = dao.getItem(itemId)?.takeIf { it.inScope() }

    suspend fun getItemByContentHash(contentHash: String): InboxItemEntity? =
        dao.getItemByContentHash(contentHash)?.takeIf { it.inScope() }

    suspend fun insertItem(entity: InboxItemEntity) {
        require(entity.scopeMatches()) { "只能写入本 scope 的收件箱条目" }
        dao.insertItemOrAbort(entity)
    }

    suspend fun updateItemStatus(itemId: String, status: InboxItemStatus, parserError: String?, now: Instant) {
        dao.updateItemStatus(itemId, status.name, parserError, now.toEpochMilli())
    }

    suspend fun updateItemExtraction(itemId: String, extractionBlobId: String?, preview: String?, now: Instant) {
        dao.updateItemExtraction(itemId, extractionBlobId, preview, now.toEpochMilli())
    }

    suspend fun updateItemReferenceDate(itemId: String, referenceDateIso: String?, now: Instant) {
        dao.updateItemReferenceDate(itemId, referenceDateIso, now.toEpochMilli())
    }

    suspend fun getProposals(itemId: String): List<InboxProposalView> =
        dao.getProposalsForItem(itemId).filter { it.inScope() }.mapNotNull { decodeProposal(it) }

    suspend fun insertProposal(entity: InboxProposalEntity) {
        require(entity.scopeMatches()) { "只能写入本 scope 的收件箱候选" }
        dao.insertProposalOrIgnore(entity)
    }

    /** 调用者持有事务。只允许撤销当前通知尚未确认的模型候选。 */
    internal suspend fun withdrawModelProposal(itemId: String, proposalId: String, now: Instant): Boolean {
        val item = getItem(itemId) ?: return false
        val view = getProposal(proposalId) ?: return false
        if (view.entity.inboxItemId != itemId || view.status != InboxProposalStatus.PENDING ||
            view.action.generation != ProposalGeneration.MODEL_GENERATED
        ) return false
        if (dao.deleteProposalById(proposalId) != 1) return false
        if (getProposals(itemId).isEmpty()) {
            updateItemStatus(itemId, InboxItemStatus.PARSE_FAILED, item.parserError, now)
        } else {
            recomputeItemStatus(itemId, now)
        }
        return true
    }

    suspend fun deletePendingProposals(itemId: String) {
        val pending = dao.getProposalsForItem(itemId).filter { it.inScope() && it.status == InboxProposalStatus.PENDING.name }
        pending.forEach { dao.deleteProposalById(it.id) }
    }

    internal suspend fun <T> transaction(block: suspend () -> T): T = database.withTransaction(block)

    internal suspend fun getProposal(proposalId: String): InboxProposalView? =
        dao.getProposal(proposalId)?.takeIf { it.inScope() }?.let(::decodeProposal)

    /** 已应用指纹放在回执中，保留原解析指纹与同一条目内的唯一索引。 */
    internal suspend fun getAppliedRefsByFingerprint(
        fingerprint: String,
        matchIntent: Boolean = false,
        allowLegacy: Boolean = true
    ): List<EntityRef> {
        val key = if (matchIntent) "intentFingerprint" else "fingerprint"
        val marker = "\"$key\":\"$fingerprint\""
        return dao.getAppliedByFingerprint(scope.profileId.value, fingerprint, marker)
            .filter { it.inScope() }
            .flatMap { row ->
                val receipt = row.appliedRefsJson?.let { Json.parse(it) }
                val storedFingerprint = receipt?.str(key)
                if (storedFingerprint == fingerprint ||
                    (allowLegacy && receipt?.asArrOrNull != null && row.fingerprint == fingerprint)
                ) {
                    decodeAppliedRefs(row.appliedRefsJson)
                } else {
                    emptyList()
                }
            }
            .filter { it.scope == scope }
            .distinct()
    }

    internal suspend fun appliedSources(): List<Pair<InboxItemEntity, List<EntityRef>>> =
        dao.getAppliedProposalsForProfile(scope.profileId.value)
            .filter { it.inScope() }
            .groupBy { it.inboxItemId }
            .mapNotNull { (itemId, proposals) ->
                val item = getItem(itemId) ?: return@mapNotNull null
                val refs = proposals.flatMap { decodeAppliedRefs(it.appliedRefsJson) }.filter { it.scope == scope }.distinct()
                item to refs
            }

    internal suspend fun markApplied(
        proposalId: String,
        fingerprint: String,
        intentFingerprint: String,
        refs: List<EntityRef>,
        now: Instant
    ) {
        require(refs.isNotEmpty() && refs.all { it.scope == scope }) { "应用回执必须指向本身份的记录" }
        val receipt = Json.canonical(JsonValue.Obj(mapOf(
            "fingerprint" to JsonValue.Str(fingerprint),
            "intentFingerprint" to JsonValue.Str(intentFingerprint),
            "refs" to JsonValue.Arr(refs.map(InboxActionJsonCodec::encodeEntityRef))
        )))
        check(dao.updateProposalOutcome(
            proposalId, InboxProposalStatus.APPLIED.name, receipt, now.toEpochMilli(), now.toEpochMilli()
        ) == 1) { "候选已发生变化" }
    }

    suspend fun ignoreProposal(itemId: String, proposalId: String, now: Instant) = transaction {
        val proposal = getProposal(proposalId)
        if (proposal?.entity?.inboxItemId != itemId) return@transaction
        dao.updateProposalOutcome(proposalId, InboxProposalStatus.IGNORED.name, null, null, now.toEpochMilli())
        recomputeItemStatus(itemId, now)
    }

    suspend fun ignoreItem(itemId: String, now: Instant) = transaction {
        val item = getItem(itemId) ?: return@transaction
        val proposals = getProposals(itemId)
        proposals.filter { it.status == InboxProposalStatus.PENDING }.forEach {
            dao.updateProposalOutcome(it.entity.id, InboxProposalStatus.IGNORED.name, null, null, now.toEpochMilli())
        }
        if (proposals.any { it.status == InboxProposalStatus.APPLIED }) {
            recomputeItemStatus(itemId, now)
        } else {
            updateItemStatus(itemId, InboxItemStatus.IGNORED, item.parserError, now)
        }
    }

    /** 按全部候选当前状态归约条目稳定态；APPLIED/IGNORED 终态条目可因剩余候选继续推进。 */
    suspend fun recomputeItemStatus(itemId: String, now: Instant) {
        val item = dao.getItem(itemId)?.takeIf { it.inScope() } ?: return
        val statuses = dao.getProposalsForItem(itemId).filter { it.inScope() }.map { InboxProposalStatus.valueOf(it.status) }
        val reduced = InboxIngestDecisions.reduceItemStatus(statuses, InboxItemStatus.valueOf(item.status))
        if (reduced.name != item.status) {
            dao.updateItemStatus(itemId, reduced.name, item.parserError, now.toEpochMilli())
        }
    }

    private fun decodeProposal(entity: InboxProposalEntity): InboxProposalView? {
        return runCatching {
            val actionJson = Json.parse(entity.actionJson)
            val decoded = InboxActionJsonCodec.decodeAction(actionJson)
            val confidence = InboxActionJsonCodec.decodeConfidence(Json.parse(entity.confidenceJson))
            val spans = InboxActionJsonCodec.decodeSpans(Json.parse(entity.sourceSpansJson))
            val action = InboxActionJsonCodec.withMetadata(decoded, confidence, spans)
            InboxProposalView(entity = entity, action = action, confidence = confidence, sourceSpans = spans)
        }.getOrNull()
    }

    private fun InboxItemEntity.inScope(): Boolean = scopeMatches()

    private fun InboxItemEntity.scopeMatches(): Boolean =
        scopeSchoolId == scope.schoolId.value &&
            scopeAccountId == scope.accountId.value &&
            scopeProfileId == scope.profileId.value &&
            scopeCampusId == scope.campusId?.value

    private fun InboxProposalEntity.inScope(): Boolean = scopeMatches()

    private fun InboxProposalEntity.scopeMatches(): Boolean =
        scopeSchoolId == scope.schoolId.value &&
            scopeAccountId == scope.accountId.value &&
            scopeProfileId == scope.profileId.value &&
            scopeCampusId == scope.campusId?.value

    companion object {
        fun decodeAppliedRefs(json: String?): List<EntityRef> {
            if (json.isNullOrBlank()) return emptyList()
            return runCatching {
                val value = Json.parse(json)
                val refs = value.asArrOrNull ?: value.asObjOrNull?.fields?.get("refs")?.asArrOrNull
                refs?.items?.map(InboxActionJsonCodec::decodeEntityRef).orEmpty()
            }.getOrDefault(emptyList())
        }
    }
}
