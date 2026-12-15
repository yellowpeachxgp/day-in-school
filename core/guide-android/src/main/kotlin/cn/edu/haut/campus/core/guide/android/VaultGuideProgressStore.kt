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
            requireNextRevision(loadProcedures(scope, id).maxOfOrNull { it.revision }, snapshot.revision)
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
        loadProcedures(scope, id).maxByOrNull { it.revision }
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
                loadProcedures(scope, null)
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
        val encoded = GuidePersonalRecordCodec.encodeOpportunityBase(snapshot).toByteArray(Charsets.UTF_8)
        val scope = snapshot.scope
        val id = ownerId(KIND_OPPORTUNITY, scope, snapshot.packId, snapshot.itemId)
        val owner = EntityRef(EntityType.OPPORTUNITY, id, scope)
        writeProgress {
            val previous = currentOpportunity(scope, id)
            requireNextRevision(previous?.snapshot?.revision, snapshot.revision)
            // 只有换版才追加上一修订。归档、新进度和旧进度清理必须一起提交或回滚。
            snapshot.archives.lastOrNull()?.takeIf { it.revision == snapshot.revision - 1 }?.let { archive ->
                blobStore.put(archive.encode().toByteArray(Charsets.UTF_8), OpportunityArchive.MIME_TYPE, scope, owner)
            }
            val base = blobStore.put(encoded, MIME_TYPE, scope, owner)
            GuidePersonalRecordCodec.encodeOpportunityPersonal(snapshot, base.sha256)?.let {
                blobStore.put(it.toByteArray(Charsets.UTF_8), GuidePersonalRecordCodec.MIME_TYPE, scope, owner)
            }
            // 合并恢复按 blobId 插入。只替换本次续写的那一对，保留其他分支和未匹配的原件。
            previous?.personalId?.let { blobStore.delete(it, scope) }
            previous?.let { blobStore.delete(it.baseId, scope) }
        }
    }

    override suspend fun loadOpportunityProgress(
        scope: SchoolAccountScope,
        packId: String,
        itemId: String
    ): OpportunityProgressSnapshot? = database.withTransaction {
        currentOpportunity(scope, ownerId(KIND_OPPORTUNITY, scope, packId, itemId))?.snapshot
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
                loadOpportunities(scope, null)
                    .groupBy { it.snapshot.packId to it.snapshot.itemId }
                    .mapNotNull { (_, versions) -> versions.uniqueLatest()?.snapshot }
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

    private suspend fun loadProcedures(scope: SchoolAccountScope, id: String?): List<ProcedureRunSnapshot> =
        ownedBlobs(scope, KIND_PROCEDURE, id, MIME_TYPE).mapNotNull { row ->
            val blob = blobStore.get(row.blobId, scope) ?: return@mapNotNull null
            readProcedure(scope, row.ownerEntityId, blob.ref.sha256, blob.content().toString(Charsets.UTF_8))
        }

    private data class StoredOpportunity(
        val snapshot: OpportunityProgressSnapshot,
        val baseId: String,
        val personalId: String? = null
    )

    // 同一修订可能有不同基础记录，也可能共享基础记录但有不同的个人步骤。
    // 观察时仅隔离有歧义的条目，单项读取和事务内续写均明确拒绝选边。
    private fun List<StoredOpportunity>.uniqueLatest(): StoredOpportunity? {
        val latest = maxOfOrNull { it.snapshot.revision } ?: return null
        // 候选库与其转换后的备份合并时，存储字节不同也可能还原为同一份完整快照。
        return filter { it.snapshot.revision == latest }.distinctBy { it.snapshot }.singleOrNull()
    }

    private suspend fun currentOpportunity(scope: SchoolAccountScope, id: String): StoredOpportunity? {
        val versions = loadOpportunities(scope, id)
        if (versions.isEmpty()) return null
        return versions.uniqueLatest()
            ?: throw GuidePersistenceException("合并后有多份同修订申请记录，已保留原件，请核对备份后再操作")
    }

    private suspend fun loadOpportunities(scope: SchoolAccountScope, owner: String?): List<StoredOpportunity> =
        ownedBlobs(scope, KIND_OPPORTUNITY, owner, MIME_TYPE).flatMap { row ->
            val blob = blobStore.get(row.blobId, scope) ?: return@flatMap emptyList()
            val base = GuideProgressCodec.decodeOpportunityProgress(blob.content().toString(Charsets.UTF_8))
            val id = ownerId(KIND_OPPORTUNITY, scope, base.packId, base.itemId)
            if (base.scope != scope || row.ownerEntityId != id) return@flatMap emptyList()
            val progress = base.copy(archives = readArchives(base, id))
            ownedBlobs(scope, KIND_OPPORTUNITY, id, GuidePersonalRecordCodec.MIME_TYPE).mapNotNull { extra ->
                val personal = blobStore.get(extra.blobId, scope) ?: return@mapNotNull null
                val restored = GuidePersonalRecordCodec.attachOpportunityPersonal(
                    progress, blob.ref.sha256, personal.content().toString(Charsets.UTF_8)
                ) ?: return@mapNotNull null
                StoredOpportunity(restored, row.blobId, extra.blobId)
            }.ifEmpty { listOf(StoredOpportunity(progress, row.blobId)) }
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

    private fun requireNextRevision(previous: Long?, revision: Long) {
        val expected = (previous ?: 0L) + 1L
        if (revision != expected) {
            throw GuidePersistenceException(
                "guide 进度 revision 不是当前最新值的递增续写：expected=" + expected + ", actual=" + revision
            )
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
            return GuidePersonalRecordCodec.opportunityOwnerId(scope, packId, itemId)
        }
    }
}
