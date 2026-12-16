package cn.edu.haut.campus.feature.selectionsandbox

import androidx.room.withTransaction
import cn.edu.haut.campus.core.database.BlobStoreMetadataRow
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.events.CanonicalJson
import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.selectionsandbox.CourseSandboxScenario
import cn.edu.haut.campus.core.selectionsandbox.CourseSandboxScenarioCodec
import cn.edu.haut.campus.core.selectionsandbox.CourseSandboxScenarioStore
import cn.edu.haut.campus.core.vault.EntitySnapshotStore
import cn.edu.haut.campus.core.vault.EntityWriter
import cn.edu.haut.campus.core.vault.RoomEventOutbox
import cn.edu.haut.campus.core.vault.RoomVaultJournal
import cn.edu.haut.campus.core.vault.VaultBlobStore
import java.time.Instant
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/** core:selectionsandbox 的显式持久化组合入口；不新增 Room 表，复用既有 blob_store 并随 Profile 擦除。 */
object SelectionSandboxRuntimeFactory {
    fun create(
        database: HautDatabase,
        scope: SchoolAccountScope,
        clock: () -> Instant = Instant::now
    ): VaultCourseSandboxScenarioStore = createPersistence(database, scope, clock).scenarios

    internal fun createPersistence(
        database: HautDatabase,
        scope: SchoolAccountScope,
        clock: () -> Instant
    ): CourseSandboxPersistence {
        val blobStore = VaultBlobStore(database = database, clock = clock)
        val documents = VersionedSelectionScenarioDocumentStore(database, blobStore, scope, clock)
        val outbox = RoomEventOutbox(database)
        val journal = RoomVaultJournal(
            database = database,
            outbox = outbox,
            snapshotStores = listOf(SelectionScenarioSnapshotStore(documents, scope, clock)),
            clock = clock
        )
        return CourseSandboxPersistence(
            scenarios = VaultCourseSandboxScenarioStore(scope, documents, journal, clock, ownedCloseables = listOf(outbox)),
            drafts = VaultSandboxDrafts(scope, documents, journal),
            candidates = VaultSandboxCandidates(scope, documents, journal, clock)
        )
    }
}

internal data class CourseSandboxPersistence(
    val scenarios: VaultCourseSandboxScenarioStore,
    val drafts: VaultSandboxDrafts,
    val candidates: VaultSandboxCandidates
)

/** 多方案本地 Vault 存储；保存/删除进 journal，导出只读内容，绝不触发教务提交。 */
class VaultCourseSandboxScenarioStore internal constructor(
    private val scope: SchoolAccountScope,
    private val documents: VersionedSelectionScenarioDocumentStore,
    private val writer: EntityWriter,
    private val clock: () -> Instant,
    private val writeGroupIdGenerator: () -> String = { UUID.randomUUID().toString() },
    private val ownedCloseables: List<AutoCloseable> = emptyList()
) : CourseSandboxScenarioStore, AutoCloseable {
    private val closeOnce = AtomicBoolean(false)

    override suspend fun list(): List<CourseSandboxScenario> =
        documents.listDocuments().values.mapNotNull(::decodeScenarioDocument)
            .sortedWith(compareByDescending<CourseSandboxScenario> { it.updatedAt }.thenBy { it.id })

    override suspend fun load(id: String): CourseSandboxScenario? =
        documents.readDocument(id)?.let(::decodeScenarioDocument)

    override suspend fun save(scenario: CourseSandboxScenario) {
        require(scenario.scope == scope) { "选课方案 scope 与存储 scope 不一致" }
        val existing = load(scenario.id)
        if (existing != null && semanticContent(existing) == semanticContent(scenario)) return
        val ref = EntityRef(EntityType.SELECTION_SCENARIO, scenario.id, scope)
        writer.write(
            ref = ref,
            actor = Actor.USER,
            actorDetail = "selection-scenario-save",
            writeGroupId = "selection-scenario-" + writeGroupIdGenerator()
        ) {
            val current = documents.readDocument(scenario.id)
            val revision = current?.nullableLong("revision") ?: 0L
            documents.writeDocument(scenario.id, encodeScenarioDocument(scenario, revision + 1L))
        }
    }

    override suspend fun delete(id: String): Boolean {
        if (documents.readDocument(id) == null) return false
        val ref = EntityRef(EntityType.SELECTION_SCENARIO, id, scope)
        writer.write(
            ref = ref,
            actor = Actor.USER,
            actorDetail = "selection-scenario-delete",
            writeGroupId = "selection-scenario-delete-" + writeGroupIdGenerator()
        ) {
            val revision = documents.readDocument(id)?.nullableLong("revision") ?: 0L
            documents.writeDocument(id, deletedDocument(id, revision + 1L))
        }
        return true
    }

    override fun close() {
        if (closeOnce.compareAndSet(false, true)) ownedCloseables.forEach { it.close() }
    }

    private fun encodeScenarioDocument(scenario: CourseSandboxScenario, revision: Long): JsonValue.Obj {
        val base = CourseSandboxScenarioCodec.toJson(scenario)
        return base.copy(
            fields = base.fields + mapOf(
                "revision" to JsonValue.Num(revision.toString()),
                "storedAt" to JsonValue.Str(clock().toString())
            )
        )
    }

    private fun decodeScenarioDocument(document: JsonValue.Obj): CourseSandboxScenario? {
        if (document.str("format") != CourseSandboxScenarioCodec.FORMAT) return null
        if ((document.obj("deleted") as? JsonValue.Bool)?.value == true) return null
        return CourseSandboxScenarioCodec.fromCanonicalText(Json.canonical(document))
    }

    /** 更新时间/显示名不参与求解内容幂等；同一签名或同一组选择重复保存不产生 journal 噪声。 */
    private fun semanticContent(scenario: CourseSandboxScenario): List<Any?> = listOf(
        scenario.name,
        scenario.status,
        scenario.selections,
        scenario.metrics,
        scenario.requirementCoverages,
        scenario.solutionSignature
    )

    private fun deletedDocument(id: String, revision: Long): JsonValue.Obj = jsonObjectOf(
        "format" to JsonValue.Str(CourseSandboxScenarioCodec.FORMAT),
        "deleted" to JsonValue.Bool(true),
        "id" to JsonValue.Str(id),
        "scope" to encodeScope(scope),
        "revision" to JsonValue.Num(revision.toString()),
        "updatedAt" to JsonValue.Str(clock().toString())
    )
}

/**
 * selection_scenarios 的过渡 snapshot store；删除写 tombstone，journal 撤销按完整版本快照回放。
 *
 * revision 是存储内部的逻辑版本计数，不属于用户内容：快照读取时剥离它，撤销回放时按当前 head
 * 重铸为 head+1。这样版本顺序无论按 writeSequence 怎么选，撤销后的快照回读都与 journal before
 * 逐字节一致（RoomVaultJournal 撤销不变量），同时撤销本身作为新的逻辑版本获胜，而不是篡改历史版本。
 */
internal class SelectionScenarioSnapshotStore(
    private val documents: VersionedSelectionScenarioDocumentStore,
    private val scope: SchoolAccountScope,
    private val clock: () -> Instant
) : EntitySnapshotStore {
    override val type: EntityType = EntityType.SELECTION_SCENARIO

    override suspend fun read(ref: EntityRef): CanonicalJson? {
        requireValidRef(ref)
        val document = documents.readDocument(ref.id) ?: return null
        if ((document.obj("deleted") as? JsonValue.Bool)?.value == true) return null
        return CanonicalJson.of(Json.canonical(stripVolatileRevision(document)))
    }

    override suspend fun apply(ref: EntityRef, snapshot: CanonicalJson?) {
        requireValidRef(ref)
        if (snapshot == null) {
            val revision = documents.readDocument(ref.id)?.nullableLong("revision") ?: 0L
            documents.writeDocument(
                ownerId = ref.id,
                document = jsonObjectOf(
                    "format" to JsonValue.Str(CourseSandboxScenarioCodec.FORMAT),
                    "deleted" to JsonValue.Bool(true),
                    "id" to JsonValue.Str(ref.id),
                    "scope" to encodeScope(scope),
                    "revision" to JsonValue.Num((revision + 1L).toString()),
                    "updatedAt" to JsonValue.Str(clock().toString())
                )
            )
            return
        }
        val obj = Json.parse(snapshot.text).asObjOrNull ?: throw IllegalArgumentException("选课方案快照必须是 object")
        require(obj.requiredString("id") == ref.id) { "选课方案快照 id 与 EntityRef 不一致" }
        require(decodeScope(obj.requiredField("scope")) == ref.scope) { "选课方案快照 scope 与 EntityRef 不一致" }
        // 快照已被剥离 revision；回放不是篡改旧版本，而是把还原内容重铸为新的逻辑版本 head+1，
        // 使 writeSequence 顺序下本次撤销必然生效，且 journal before/after 逐字节可校验。
        val headRevision = documents.readDocument(ref.id)?.nullableLong("revision") ?: 0L
        val recast = obj.copy(fields = obj.fields + ("revision" to JsonValue.Num((headRevision + 1L).toString())))
        documents.writeDocument(ref.id, recast)
    }

    private fun requireValidRef(ref: EntityRef) {
        require(ref.type == type) { "SelectionScenarioSnapshotStore 只能处理 SELECTION_SCENARIO" }
        require(ref.scope == scope) { "SelectionScenarioSnapshotStore 只能处理本 profile scope" }
    }
}

/**
 * 不新增 Room 表的版本化文档存储（参照 DegreeDocuments v2 模式）。
 *
 * rowid/blobId 物理顺序在备份导出（按主键排序）与恢复重插后不再等于逻辑写入顺序，
 * 因此每个 envelope 携带显式 writeSequence 逻辑序号：文档自带 revision 时它就是逻辑版本
 * （本存储全部文档按构造都带递增 revision），head 永远按 writeSequence 最大者选取，
 * 与物理插入顺序无关。缺失 revision 的防御性兜底才退化为写入计数。
 */
internal class VersionedSelectionScenarioDocumentStore(
    private val database: HautDatabase,
    private val blobStore: VaultBlobStore,
    private val scope: SchoolAccountScope,
    private val clock: () -> Instant,
    private val nonceGenerator: () -> String = { UUID.randomUUID().toString() }
) {
    private val dao = database.vaultDao()

    suspend fun writeDocument(ownerId: String, document: JsonValue.Obj) {
        database.withTransaction {
            val rows = dao.getBlobMetadataForOwner(
                schoolId = scope.schoolId.value,
                accountId = scope.accountId.value,
                profileId = scope.profileId.value,
                ownerEntityType = EntityType.SELECTION_SCENARIO.name,
                ownerEntityId = ownerId,
                mimeType = SCENARIO_MIME
            )
            var maxSequence = 0L
            rows.filter { it.inScope() && it.mimeType == SCENARIO_MIME }.forEach { row ->
                val sequence = runCatching { decodeEnvelope(row).writeSequence }.getOrNull()
                if (sequence != null) maxSequence = maxOf(maxSequence, sequence)
            }
            // 逻辑序号优先取文档自身 revision：正常写入 revision 恒为 head+1 单调递增；
            // 即使物理顺序倒置（备份恢复最坏情况），高 revision 文档仍然是逻辑最新版本。
            val documentRevision = document.nullableLong("revision")
            val writeSequence = documentRevision ?: (maxSequence + 1L)
            val envelope = jsonObjectOf(
                "format" to JsonValue.Str(VERSIONED_DOCUMENT_FORMAT_V2),
                "ownerId" to JsonValue.Str(ownerId),
                "writeSequence" to JsonValue.Num(writeSequence.toString()),
                "writeAtEpochMs" to JsonValue.Num(clock().toEpochMilli().toString()),
                "writeNonce" to JsonValue.Str(nonceGenerator()),
                "document" to document
            )
            blobStore.put(
                content = Json.canonical(envelope).toByteArray(Charsets.UTF_8),
                mimeType = SCENARIO_MIME,
                scope = scope,
                owner = EntityRef(EntityType.SELECTION_SCENARIO, ownerId, scope)
            )
        }
    }

    suspend fun readDocument(ownerId: String): JsonValue.Obj? {
        val rows = dao.getBlobMetadataForOwner(
            schoolId = scope.schoolId.value,
            accountId = scope.accountId.value,
            profileId = scope.profileId.value,
            ownerEntityType = EntityType.SELECTION_SCENARIO.name,
            ownerEntityId = ownerId,
            mimeType = SCENARIO_MIME
        )
        return latestEnvelope(rows)?.document
    }

    suspend fun listDocuments(): Map<String, JsonValue.Obj> {
        val rows = dao.getBlobMetadataByOwnerType(
            schoolId = scope.schoolId.value,
            accountId = scope.accountId.value,
            profileId = scope.profileId.value,
            ownerEntityType = EntityType.SELECTION_SCENARIO.name,
            mimeType = SCENARIO_MIME
        )
        val result = LinkedHashMap<String, JsonValue.Obj>()
        rows.filter { it.ownerEntityId != null }.groupBy { it.ownerEntityId.orEmpty() }.forEach { (ownerId, versions) ->
            latestEnvelope(versions)?.let { result[ownerId] = it.document }
        }
        return result
    }

    /** head 只按逻辑序号选取：writeSequence 最大者获胜，与 rowid/blobId 物理顺序无关。 */
    private suspend fun latestEnvelope(rows: List<BlobStoreMetadataRow>): VersionedDocument? {
        val envelopes = ArrayList<VersionedDocument>()
        rows.filter { it.inScope() && it.mimeType == SCENARIO_MIME }.forEach { row -> envelopes += decodeEnvelope(row) }
        return envelopes.maxWithOrNull(
            compareBy<VersionedDocument> { it.writeSequence }
                .thenBy { it.writeAtEpochMs }
                .thenBy { it.writeNonce }
        )
    }

    private suspend fun decodeEnvelope(row: BlobStoreMetadataRow): VersionedDocument {
        val blob = blobStore.get(row.blobId, scope) ?: throw IllegalStateException("选课方案 envelope blob 不存在: " + row.blobId)
        val obj = Json.parse(blob.content().toString(Charsets.UTF_8)).asObjOrNull
            ?: throw IllegalArgumentException("选课方案 envelope 必须是 object")
        val format = obj.requiredString("format")
        require(format == VERSIONED_DOCUMENT_FORMAT_V2 || format == VERSIONED_DOCUMENT_FORMAT_V1) {
            "选课方案 envelope 格式不受支持"
        }
        val document = obj.requiredObject("document")
        // v2 显式携带 writeSequence；v1（恢复前的旧信封）退化为文档 revision，仍保逻辑顺序。
        val writeSequence = obj.nullableLong("writeSequence")
            ?: document.nullableLong("revision")
            ?: 0L
        return VersionedDocument(
            ownerId = obj.requiredString("ownerId"),
            writeSequence = writeSequence,
            writeAtEpochMs = obj.nullableLong("writeAtEpochMs") ?: 0L,
            writeNonce = obj.str("writeNonce").orEmpty(),
            document = document
        )
    }

    private fun BlobStoreMetadataRow.inScope(): Boolean =
        scopeSchoolId == scope.schoolId.value &&
            scopeAccountId == scope.accountId.value &&
            scopeProfileId == scope.profileId.value &&
            scopeCampusId == scope.campusId?.value

    private data class VersionedDocument(
        val ownerId: String,
        val writeSequence: Long,
        val writeAtEpochMs: Long,
        val writeNonce: String,
        val document: JsonValue.Obj
    )

    companion object {
        const val VERSIONED_DOCUMENT_FORMAT_V1 = "versioned-selection-scenario-document/v1"
        const val VERSIONED_DOCUMENT_FORMAT_V2 = "versioned-selection-scenario-document/v2"
        const val SCENARIO_MIME = "application/vnd.dis.selection-scenario+json"
    }
}

internal fun jsonObjectOf(vararg entries: Pair<String, JsonValue>): JsonValue.Obj =
    JsonValue.Obj(linkedMapOf(*entries))

/** 剥离存储内部逻辑版本计数；revision 不属于用户内容，不参与 journal 快照字节同一性。 */
internal fun stripVolatileRevision(document: JsonValue.Obj): JsonValue.Obj =
    document.copy(fields = document.fields - "revision")

internal fun encodeScope(scope: SchoolAccountScope): JsonValue.Obj {
    val fields = linkedMapOf<String, JsonValue>()
    fields["schoolId"] = JsonValue.Str(scope.schoolId.value)
    fields["accountId"] = JsonValue.Str(scope.accountId.value)
    fields["profileId"] = JsonValue.Str(scope.profileId.value)
    scope.campusId?.let { fields["campusId"] = JsonValue.Str(it.value) }
    return JsonValue.Obj(fields)
}

internal fun decodeScope(value: JsonValue): SchoolAccountScope {
    val obj = value.asObjOrNull ?: throw IllegalArgumentException("scope 必须是 object")
    return SchoolAccountScope(
        schoolId = cn.edu.haut.campus.core.model.SchoolId(obj.requiredString("schoolId")),
        accountId = cn.edu.haut.campus.core.model.AccountId(obj.requiredString("accountId")),
        profileId = cn.edu.haut.campus.core.model.ProfileId(obj.requiredString("profileId")),
        campusId = obj.str("campusId")?.let { cn.edu.haut.campus.core.model.CampusId(it) }
    )
}

internal fun JsonValue.Obj.requiredString(key: String): String =
    str(key) ?: throw IllegalArgumentException("文档缺少字符串字段 " + key)

internal fun JsonValue.Obj.requiredObject(key: String): JsonValue.Obj =
    obj(key)?.asObjOrNull ?: throw IllegalArgumentException("文档缺少 object 字段 " + key)

internal fun JsonValue.Obj.requiredField(key: String): JsonValue =
    obj(key) ?: throw IllegalArgumentException("文档缺少字段 " + key)

internal fun JsonValue.Obj.nullableLong(key: String): Long? =
    (obj(key) as? JsonValue.Num)?.literal?.toLongOrNull()
