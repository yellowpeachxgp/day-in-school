package cn.edu.haut.campus.core.guide.android

import androidx.room.InvalidationTracker
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.guide.GuidePersistenceException
import cn.edu.haut.campus.core.guide.GuideProgressCodec
import cn.edu.haut.campus.core.guide.GuideProgressStore
import cn.edu.haut.campus.core.guide.OpportunityProgressSnapshot
import cn.edu.haut.campus.core.guide.ProcedureRunSnapshot
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.vault.VaultBlobStore
import java.util.WeakHashMap
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 基于既有 blob_store 的 guide 进度持久化。
 *
 * 不新增 Room schema：每个进度快照编码为 dis-guide-progress/v1 canonical JSON，
 * ownerEntityType/ownerEntityId 指向稳定 procedure/opportunity 身份。内容寻址 blob
 * 天然不可变；修订时先写新 blob，再删除同 owner 旧 blob。若进程在两步之间崩溃，
 * 读取端按 revision 确定性选择最高版本，绝不把多份残留拼接成混合状态。
 */
class VaultGuideProgressStore private constructor(
    private val database: HautDatabase
) : GuideProgressStore {
    private val dao = database.vaultDao()
    private val blobStore = VaultBlobStore(database)
    private val writeMutex = Mutex()
    private val localRevision = MutableStateFlow(0L)

    override suspend fun saveProcedureRun(snapshot: ProcedureRunSnapshot) {
        val encoded = GuideProgressCodec.encodeProcedureRun(snapshot).toByteArray(Charsets.UTF_8)
        saveSnapshot(
            kind = KIND_PROCEDURE,
            scope = snapshot.scope,
            packId = snapshot.packId,
            itemId = snapshot.itemId,
            encoded = encoded,
            revision = snapshot.revision
        )
    }

    override suspend fun loadProcedureRun(
        scope: SchoolAccountScope,
        packId: String,
        itemId: String
    ): ProcedureRunSnapshot? {
        val snapshots = loadOwnedSnapshots<ProcedureRunSnapshot>(scope, KIND_PROCEDURE, ownerId(KIND_PROCEDURE, scope, packId, itemId))
        return snapshots.maxByOrNull { it.revision }
    }

    override suspend fun deleteProcedureRun(scope: SchoolAccountScope, packId: String, itemId: String) {
        deleteOwned(KIND_PROCEDURE, scope, ownerId(KIND_PROCEDURE, scope, packId, itemId))
    }

    override fun observeProcedureRuns(scope: SchoolAccountScope): Flow<List<ProcedureRunSnapshot>> =
        observeChanges().map {
            loadOwnedSnapshots<ProcedureRunSnapshot>(scope, KIND_PROCEDURE, ownerIdPrefix = null)
                .groupBy { it.packId to it.itemId }
                .mapNotNull { (_, versions) -> versions.maxByOrNull { it.revision } }
                .sortedWith(compareBy<ProcedureRunSnapshot> { it.packId }.thenBy { it.itemId })
        }.distinctUntilChanged()

    override suspend fun saveOpportunityProgress(snapshot: OpportunityProgressSnapshot) {
        val encoded = GuideProgressCodec.encodeOpportunityProgress(snapshot).toByteArray(Charsets.UTF_8)
        saveSnapshot(
            kind = KIND_OPPORTUNITY,
            scope = snapshot.scope,
            packId = snapshot.packId,
            itemId = snapshot.itemId,
            encoded = encoded,
            revision = snapshot.revision
        )
    }

    override suspend fun loadOpportunityProgress(
        scope: SchoolAccountScope,
        packId: String,
        itemId: String
    ): OpportunityProgressSnapshot? {
        val snapshots = loadOwnedSnapshots<OpportunityProgressSnapshot>(scope, KIND_OPPORTUNITY, ownerId(KIND_OPPORTUNITY, scope, packId, itemId))
        return snapshots.maxByOrNull { it.revision }
    }

    override suspend fun deleteOpportunityProgress(scope: SchoolAccountScope, packId: String, itemId: String) {
        deleteOwned(KIND_OPPORTUNITY, scope, ownerId(KIND_OPPORTUNITY, scope, packId, itemId))
    }

    override fun observeOpportunityProgress(scope: SchoolAccountScope): Flow<List<OpportunityProgressSnapshot>> =
        observeChanges().map {
            loadOwnedSnapshots<OpportunityProgressSnapshot>(scope, KIND_OPPORTUNITY, ownerIdPrefix = null)
                .groupBy { it.packId to it.itemId }
                .mapNotNull { (_, versions) -> versions.maxByOrNull { it.revision } }
                .sortedWith(compareBy<OpportunityProgressSnapshot> { it.packId }.thenBy { it.itemId })
        }.distinctUntilChanged()

    private suspend fun saveSnapshot(
        kind: String,
        scope: SchoolAccountScope,
        packId: String,
        itemId: String,
        encoded: ByteArray,
        revision: Long
    ) {
        val id = ownerId(kind, scope, packId, itemId)
        val owner = EntityRef(entityType(kind), id, scope)
        writeMutex.withLock {
            val latestRevision = latestStoredRevision(kind, scope, id)
            val expectedRevision = (latestRevision ?: 0L) + 1L
            if (revision != expectedRevision) {
                throw GuidePersistenceException(
                    "guide 进度 revision 不是当前最新值的递增续写：expected=" + expectedRevision + ", actual=" + revision
                )
            }
            val ref = blobStore.put(encoded, MIME_TYPE, scope, owner)
            dao.getBlobMetadataForOwner(
                schoolId = scope.schoolId.value,
                accountId = scope.accountId.value,
                profileId = scope.profileId.value,
                ownerEntityType = owner.type.name,
                ownerEntityId = owner.id,
                mimeType = MIME_TYPE
            ).filter { it.blobId != ref.blobId }.forEach { stale ->
                dao.deleteBlob(stale.blobId)
            }
            localRevision.value += 1L
        }
    }

    private suspend fun deleteOwned(kind: String, scope: SchoolAccountScope, ownerId: String) {
        writeMutex.withLock {
            dao.getBlobMetadataForOwner(
                schoolId = scope.schoolId.value,
                accountId = scope.accountId.value,
                profileId = scope.profileId.value,
                ownerEntityType = entityType(kind).name,
                ownerEntityId = ownerId,
                mimeType = MIME_TYPE
            ).forEach { row -> blobStore.delete(row.blobId, scope) }
            localRevision.value += 1L
        }
    }

    private fun observeChanges(): Flow<Unit> = merge(blobStoreInvalidations(), localRevision.map { })

    private fun blobStoreInvalidations(): Flow<Unit> = callbackFlow {
        val observer = object : InvalidationTracker.Observer("blob_store") {
            override fun onInvalidated(tables: Set<String>) {
                trySend(Unit)
            }
        }
        database.invalidationTracker.addObserver(observer)
        trySend(Unit)
        awaitClose { database.invalidationTracker.removeObserver(observer) }
    }

    private suspend fun <T> loadOwnedSnapshots(
        scope: SchoolAccountScope,
        kind: String,
        ownerIdPrefix: String?
    ): List<T> {
        val rows = if (ownerIdPrefix != null) {
            dao.getBlobMetadataForOwner(
                schoolId = scope.schoolId.value,
                accountId = scope.accountId.value,
                profileId = scope.profileId.value,
                ownerEntityType = entityType(kind).name,
                ownerEntityId = ownerIdPrefix,
                mimeType = MIME_TYPE
            )
        } else {
            dao.getBlobMetadataByOwnerType(
                schoolId = scope.schoolId.value,
                accountId = scope.accountId.value,
                profileId = scope.profileId.value,
                ownerEntityType = entityType(kind).name,
                mimeType = MIME_TYPE
            )
        }
        return rows.mapNotNull { row ->
            val blob = blobStore.get(row.blobId, scope) ?: return@mapNotNull null
            val text = blob.content().toString(Charsets.UTF_8)
            @Suppress("UNCHECKED_CAST")
            when (kind) {
                KIND_PROCEDURE -> GuideProgressCodec.decodeProcedureRun(text) as T
                else -> GuideProgressCodec.decodeOpportunityProgress(text) as T
            }
        }
    }

    private suspend fun latestStoredRevision(
        kind: String,
        scope: SchoolAccountScope,
        ownerId: String
    ): Long? = loadOwnedSnapshots<Any>(scope, kind, ownerId).maxOfOrNull { snapshot ->
        when (kind) {
            KIND_PROCEDURE -> (snapshot as ProcedureRunSnapshot).revision
            else -> (snapshot as OpportunityProgressSnapshot).revision
        }
    }

    private fun entityType(kind: String): EntityType = when (kind) {
        KIND_PROCEDURE -> EntityType.PROCEDURE
        else -> EntityType.OPPORTUNITY
    }

    companion object {
        private const val KIND_PROCEDURE = "procedure"
        private const val KIND_OPPORTUNITY = "opportunity"
        internal const val MIME_TYPE = "application/dis-guide-progress+json"
        private val stores = WeakHashMap<HautDatabase, VaultGuideProgressStore>()

        fun forDatabase(database: HautDatabase): VaultGuideProgressStore = synchronized(stores) {
            stores.getOrPut(database) { VaultGuideProgressStore(database) }
        }

        internal fun ownerId(kind: String, scope: SchoolAccountScope, packId: String, itemId: String): String {
            val digest = Digests.sha256Hex(
                kind,
                scope.schoolId.value,
                scope.accountId.value,
                scope.profileId.value,
                scope.campusId?.value ?: "",
                packId,
                itemId
            )
            return "guide-progress/" + kind + "/" + digest.take(48)
        }
    }
}
