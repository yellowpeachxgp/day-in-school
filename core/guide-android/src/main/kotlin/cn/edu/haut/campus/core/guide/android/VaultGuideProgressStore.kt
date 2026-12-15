package cn.edu.haut.campus.core.guide.android

import androidx.room.InvalidationTracker
import androidx.room.withTransaction
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.guide.GuidePersonalRecord
import cn.edu.haut.campus.core.guide.GuidePersonalRecordCodec
import cn.edu.haut.campus.core.guide.GuidePersistenceException
import cn.edu.haut.campus.core.guide.GuideProgressCodec
import cn.edu.haut.campus.core.guide.GuideProgressStore
import cn.edu.haut.campus.core.guide.OpportunityArchive
import cn.edu.haut.campus.core.guide.OpportunityProgressSnapshot
import cn.edu.haut.campus.core.guide.ProcedureMaterialProgressCodec
import cn.edu.haut.campus.core.guide.ProcedureRunSnapshot
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.vault.VaultBlobStore
import java.util.WeakHashMap
import kotlinx.coroutines.CancellationException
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
 * 基础 dis-guide-progress/v1 记录沿用既有 MIME 和 owner。办事材料以不同 MIME
 * 按基础记录摘要绑定，和基础记录同事务写入及清理。载入按 revision 选择最新快照。
 */
class VaultGuideProgressStore private constructor(
    private val database: HautDatabase
) : GuideProgressStore {
    private val dao = database.vaultDao()
    private val blobStore = VaultBlobStore(database)
    private val writeMutex = Mutex()
    private val localRevision = MutableStateFlow(0L)

    override suspend fun saveProcedureRun(snapshot: ProcedureRunSnapshot) {
        val scope = snapshot.scope
        val id = ownerId(KIND_PROCEDURE, scope, snapshot.packId, snapshot.itemId)
        val owner = EntityRef(EntityType.PROCEDURE, id, scope)
        val encoded = GuideProgressCodec.encodeProcedureRun(snapshot).toByteArray(Charsets.UTF_8)
        writeProgress {
            requireNextRevision(KIND_PROCEDURE, scope, id, snapshot.revision)
            val base = blobStore.put(encoded, MIME_TYPE, scope, owner)
            writePersonal(KIND_PROCEDURE, scope, id, owner, base.sha256, snapshot.personal)
            val materials = if (snapshot.completedMaterials.isNotEmpty() || snapshot.materialNotes.isNotEmpty()) {
                val payload = ProcedureMaterialProgressCodec.encode(snapshot, base.sha256).toByteArray(Charsets.UTF_8)
                blobStore.put(payload, PROCEDURE_MATERIAL_MIME_TYPE, scope, owner)
            } else {
                null
            }
            removeOwnedBlobs(KIND_PROCEDURE, scope, id, MIME_TYPE, keepBlobId = base.blobId)
            removeOwnedBlobs(KIND_PROCEDURE, scope, id, PROCEDURE_MATERIAL_MIME_TYPE, keepBlobId = materials?.blobId)
        }
    }

    override suspend fun loadProcedureRun(
        scope: SchoolAccountScope,
        packId: String,
        itemId: String
    ): ProcedureRunSnapshot? = database.withTransaction {
        val id = ownerId(KIND_PROCEDURE, scope, packId, itemId)
        loadOwnedSnapshots<ProcedureRunSnapshot>(scope, KIND_PROCEDURE, id).maxByOrNull { it.revision }
    }

    override suspend fun deleteProcedureRun(scope: SchoolAccountScope, packId: String, itemId: String) {
        val id = ownerId(KIND_PROCEDURE, scope, packId, itemId)
        writeProgress {
            removeOwnedBlobs(KIND_PROCEDURE, scope, id, MIME_TYPE)
            removeOwnedBlobs(KIND_PROCEDURE, scope, id, PROCEDURE_MATERIAL_MIME_TYPE)
            removeOwnedBlobs(KIND_PROCEDURE, scope, id, GuidePersonalRecordCodec.MIME_TYPE)
        }
    }

    override fun observeProcedureRuns(scope: SchoolAccountScope): Flow<List<ProcedureRunSnapshot>> =
        observeChanges().map {
            database.withTransaction {
                loadOwnedSnapshots<ProcedureRunSnapshot>(scope, KIND_PROCEDURE, ownerIdPrefix = null)
                    .groupBy { it.packId to it.itemId }
                    .mapNotNull { (_, versions) -> versions.maxByOrNull { it.revision } }
                    .sortedWith(compareBy<ProcedureRunSnapshot> { it.packId }.thenBy { it.itemId })
            }
        }.distinctUntilChanged()

    private suspend fun writeProgress(block: suspend () -> Unit) {
        writeMutex.withLock {
            database.withTransaction(block)
            localRevision.value += 1L
        }
    }

    override suspend fun saveOpportunityProgress(snapshot: OpportunityProgressSnapshot) {
        val encoded = GuideProgressCodec.encodeOpportunityProgress(snapshot).toByteArray(Charsets.UTF_8)
        val scope = snapshot.scope
        val id = ownerId(KIND_OPPORTUNITY, scope, snapshot.packId, snapshot.itemId)
        val owner = EntityRef(EntityType.OPPORTUNITY, id, scope)
        writeProgress {
            requireNextRevision(KIND_OPPORTUNITY, scope, id, snapshot.revision)
            // 只有换版才追加上一修订。归档、新进度和旧进度清理必须一起提交或回滚。
            snapshot.archives.lastOrNull()?.takeIf { it.revision == snapshot.revision - 1 }?.let { archive ->
                blobStore.put(archive.encode().toByteArray(Charsets.UTF_8), OpportunityArchive.MIME_TYPE, scope, owner)
            }
            val base = blobStore.put(encoded, MIME_TYPE, scope, owner)
            writePersonal(KIND_OPPORTUNITY, scope, id, owner, base.sha256, snapshot.personal)
            removeOwnedBlobs(KIND_OPPORTUNITY, scope, id, MIME_TYPE, keepBlobId = base.blobId)
        }
    }

    override suspend fun loadOpportunityProgress(
        scope: SchoolAccountScope,
        packId: String,
        itemId: String
    ): OpportunityProgressSnapshot? = database.withTransaction {
        val snapshots = loadOwnedSnapshots<OpportunityProgressSnapshot>(scope, KIND_OPPORTUNITY, ownerId(KIND_OPPORTUNITY, scope, packId, itemId))
        snapshots.maxByOrNull { it.revision }
    }

    override suspend fun deleteOpportunityProgress(scope: SchoolAccountScope, packId: String, itemId: String) {
        val id = ownerId(KIND_OPPORTUNITY, scope, packId, itemId)
        writeProgress {
            removeOwnedBlobs(KIND_OPPORTUNITY, scope, id, MIME_TYPE)
            removeOwnedBlobs(KIND_OPPORTUNITY, scope, id, GuidePersonalRecordCodec.MIME_TYPE)
            removeOwnedBlobs(KIND_OPPORTUNITY, scope, id, OpportunityArchive.MIME_TYPE)
        }
    }

    override fun observeOpportunityProgress(scope: SchoolAccountScope): Flow<List<OpportunityProgressSnapshot>> =
        observeChanges().map {
            database.withTransaction {
                loadOwnedSnapshots<OpportunityProgressSnapshot>(scope, KIND_OPPORTUNITY, ownerIdPrefix = null)
                    .groupBy { it.packId to it.itemId }
                    .mapNotNull { (_, versions) -> versions.maxByOrNull { it.revision } }
                    .sortedWith(compareBy<OpportunityProgressSnapshot> { it.packId }.thenBy { it.itemId })
            }
        }.distinctUntilChanged()

    private suspend fun writePersonal(
        kind: String,
        scope: SchoolAccountScope,
        id: String,
        owner: EntityRef,
        baseSha256: String,
        record: GuidePersonalRecord?
    ) {
        val ref = record?.let {
            val bytes = GuidePersonalRecordCodec.encode(it, baseSha256).toByteArray(Charsets.UTF_8)
            blobStore.put(bytes, GuidePersonalRecordCodec.MIME_TYPE, scope, owner)
        }
        removeOwnedBlobs(kind, scope, id, GuidePersonalRecordCodec.MIME_TYPE, keepBlobId = ref?.blobId)
    }

    private suspend fun readPersonal(
        kind: String,
        scope: SchoolAccountScope,
        id: String,
        baseSha256: String
    ): GuidePersonalRecord? =
        ownedBlobs(scope, kind, id, GuidePersonalRecordCodec.MIME_TYPE).mapNotNull { row ->
            val blob = blobStore.get(row.blobId, scope) ?: return@mapNotNull null
            GuidePersonalRecordCodec.read(blob.content().toString(Charsets.UTF_8), baseSha256)
        }.singleOrNull()

    private suspend fun removeOwnedBlobs(
        kind: String,
        scope: SchoolAccountScope,
        id: String,
        mimeType: String,
        keepBlobId: String? = null
    ) {
        ownedBlobs(scope, kind, id, mimeType).forEach { row ->
            if (row.blobId != keepBlobId) blobStore.delete(row.blobId, scope)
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

    private suspend fun ownedBlobs(
        scope: SchoolAccountScope,
        kind: String,
        ownerId: String?,
        mimeType: String
    ) = if (ownerId != null) {
        dao.getBlobMetadataForOwner(
            schoolId = scope.schoolId.value,
            accountId = scope.accountId.value,
            profileId = scope.profileId.value,
            ownerEntityType = entityType(kind).name,
            ownerEntityId = ownerId,
            mimeType = mimeType
        )
    } else {
        dao.getBlobMetadataByOwnerType(
            schoolId = scope.schoolId.value,
            accountId = scope.accountId.value,
            profileId = scope.profileId.value,
            ownerEntityType = entityType(kind).name,
            mimeType = mimeType
        )
    }

    private suspend fun <T> loadOwnedSnapshots(
        scope: SchoolAccountScope,
        kind: String,
        ownerIdPrefix: String?
    ): List<T> =
        ownedBlobs(scope, kind, ownerIdPrefix, MIME_TYPE).mapNotNull { row ->
            val blob = blobStore.get(row.blobId, scope) ?: return@mapNotNull null
            val text = blob.content().toString(Charsets.UTF_8)
            @Suppress("UNCHECKED_CAST")
            when (kind) {
                KIND_PROCEDURE -> readProcedure(scope, row.ownerEntityId, blob.ref.sha256, text) as T?
                else -> {
                    val base = GuideProgressCodec.decodeOpportunityProgress(text)
                    val id = ownerId(kind, scope, base.packId, base.itemId)
                    if (base.scope != scope || row.ownerEntityId != id) return@mapNotNull null
                    base.copy(
                        personal = readPersonal(kind, scope, id, blob.ref.sha256),
                        archives = readArchives(base, id)
                    ) as T
                }
            }
        }

    private suspend fun readArchives(base: OpportunityProgressSnapshot, id: String): List<OpportunityArchive> =
        ownedBlobs(base.scope, KIND_OPPORTUNITY, id, OpportunityArchive.MIME_TYPE).mapNotNull { row ->
            // 隔离损坏或不属于本次申请的历史，不影响当前进度，也不在读取时删除原件。
            try {
                val blob = blobStore.get(row.blobId, base.scope) ?: return@mapNotNull null
                OpportunityArchive.decode(blob.content().toString(Charsets.UTF_8)).takeIf { it.belongsTo(base) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: IllegalArgumentException) {
                null
            } catch (_: IllegalStateException) {
                null
            }
        }.distinct().sortedBy { it.revision }

    private suspend fun readProcedure(
        scope: SchoolAccountScope,
        storedOwnerId: String?,
        baseSha256: String,
        text: String
    ): ProcedureRunSnapshot? {
        val base = ProcedureMaterialProgressCodec.readBase(text)
        val id = ownerId(KIND_PROCEDURE, scope, base.packId, base.itemId)
        if (base.scope != scope || storedOwnerId != id) return null
        val materials = ownedBlobs(scope, KIND_PROCEDURE, id, PROCEDURE_MATERIAL_MIME_TYPE).mapNotNull { row ->
            val payload = try {
                blobStore.get(row.blobId, scope)?.content()?.toString(Charsets.UTF_8)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: IllegalArgumentException) {
                null
            } catch (_: IllegalStateException) {
                null
            }
            payload?.let { ProcedureMaterialProgressCodec.read(base, baseSha256, it) }
        }
        // 恢复合并可能留下旧材料记录。只有唯一一份匹配当前基础摘要的记录可见。
        return (materials.singleOrNull() ?: base).copy(personal = readPersonal(KIND_PROCEDURE, scope, id, baseSha256))
    }

    private suspend fun requireNextRevision(kind: String, scope: SchoolAccountScope, id: String, revision: Long) {
        val expected = (latestStoredRevision(kind, scope, id) ?: 0L) + 1L
        if (revision != expected) {
            throw GuidePersistenceException(
                "guide 进度 revision 不是当前最新值的递增续写：expected=" + expected + ", actual=" + revision
            )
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
        internal const val MIME_TYPE = ProcedureMaterialProgressCodec.BASE_MIME_TYPE
        internal const val PROCEDURE_MATERIAL_MIME_TYPE = ProcedureMaterialProgressCodec.MIME_TYPE
        private val stores = WeakHashMap<HautDatabase, VaultGuideProgressStore>()

        fun forDatabase(database: HautDatabase): VaultGuideProgressStore = synchronized(stores) {
            stores.getOrPut(database) { VaultGuideProgressStore(database) }
        }

        internal fun ownerId(kind: String, scope: SchoolAccountScope, packId: String, itemId: String): String {
            if (kind == KIND_PROCEDURE) return ProcedureMaterialProgressCodec.ownerId(scope, packId, itemId)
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
