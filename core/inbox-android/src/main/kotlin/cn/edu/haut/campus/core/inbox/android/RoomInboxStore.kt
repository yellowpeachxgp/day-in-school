package cn.edu.haut.campus.core.inbox.android

import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.database.InboxItemEntity
import cn.edu.haut.campus.core.database.InboxProposalEntity
import cn.edu.haut.campus.core.inbox.InboxActionJsonCodec
import cn.edu.haut.campus.core.inbox.InboxIngestDecisions
import cn.edu.haut.campus.core.inbox.InboxItemStatus
import cn.edu.haut.campus.core.inbox.InboxProposalStatus
import cn.edu.haut.campus.core.inbox.ProposedAction
import cn.edu.haut.campus.core.inbox.Confidence
import cn.edu.haut.campus.core.inbox.TextSpan
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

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

    fun observeItems(): Flow<List<InboxItemEntity>> =
        dao.observeItems().map { rows -> rows.filter { it.inScope() } }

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

    fun observeProposals(itemId: String): Flow<List<InboxProposalView>> =
        dao.observeProposalsForItem(itemId).map { rows -> rows.filter { it.inScope() }.mapNotNull { decodeProposal(it) } }

    suspend fun upsertProposal(entity: InboxProposalEntity) {
        require(entity.scopeMatches()) { "只能写入本 scope 的收件箱候选" }
        dao.upsertProposal(entity)
    }

    suspend fun deletePendingProposals(itemId: String) {
        val pending = dao.getProposalsForItem(itemId).filter { it.inScope() && it.status == InboxProposalStatus.PENDING.name }
        pending.forEach { dao.deleteProposalById(it.id) }
    }

    suspend fun getAppliedRefsByFingerprint(fingerprint: String, excludeProposalId: String?): List<EntityRef> {
        val rows = dao.getProposalsByFingerprint(fingerprint)
            .filter { it.inScope() && it.status == InboxProposalStatus.APPLIED.name && it.id != excludeProposalId }
        return rows.flatMap { decodeAppliedRefs(it.appliedRefsJson) }
    }

    suspend fun markProposalOutcome(
        proposalId: String,
        status: InboxProposalStatus,
        appliedRefs: List<EntityRef>?,
        now: Instant
    ) {
        val refsJson = appliedRefs?.let { encodeAppliedRefs(it) }
        dao.updateProposalOutcome(
            proposalId = proposalId,
            status = status.name,
            appliedRefsJson = refsJson,
            appliedAtEpochMs = if (status == InboxProposalStatus.APPLIED) now.toEpochMilli() else null,
            updatedAtEpochMs = now.toEpochMilli()
        )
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
        fun encodeAppliedRefs(refs: List<EntityRef>): String {
            return Json.canonical(JsonValue.Arr(refs.map { InboxActionJsonCodec.encodeEntityRef(it) }))
        }

        fun decodeAppliedRefs(json: String?): List<EntityRef> {
            if (json.isNullOrBlank()) return emptyList()
            return runCatching {
                Json.parse(json).asArrOrNull?.items?.map { InboxActionJsonCodec.decodeEntityRef(it) } ?: emptyList()
            }.getOrDefault(emptyList())
        }
    }
}
