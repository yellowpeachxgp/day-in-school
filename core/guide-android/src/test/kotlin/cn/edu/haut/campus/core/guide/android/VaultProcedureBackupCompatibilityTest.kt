package cn.edu.haut.campus.core.guide.android

import androidx.room.Room
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.guide.EligibilityState
import cn.edu.haut.campus.core.guide.FlowRunner
import cn.edu.haut.campus.core.guide.GuidePersistenceException
import cn.edu.haut.campus.core.guide.GuidePersonalRecordCodec
import cn.edu.haut.campus.core.guide.GuideProgressCodec
import cn.edu.haut.campus.core.guide.GuideRestoreResult
import cn.edu.haut.campus.core.guide.MaterialRevision
import cn.edu.haut.campus.core.guide.OpportunityApplicationStatus
import cn.edu.haut.campus.core.guide.OpportunityArchive
import cn.edu.haut.campus.core.guide.OpportunityProgressTracker
import cn.edu.haut.campus.core.guide.OpportunityTask
import cn.edu.haut.campus.core.guide.ProcedureRunSnapshot
import cn.edu.haut.campus.core.guide.RequirementFactSource
import cn.edu.haut.campus.core.guide.RequirementSatisfaction
import cn.edu.haut.campus.core.guide.ScheduledStep
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.vault.BackupConflictResolution
import cn.edu.haut.campus.core.vault.BackupIdentityMismatchException
import cn.edu.haut.campus.core.vault.BackupSelection
import cn.edu.haut.campus.core.vault.BackupService
import cn.edu.haut.campus.core.vault.RestoreMode
import cn.edu.haut.campus.core.vault.RoomEventOutbox
import cn.edu.haut.campus.core.vault.RoomVaultJournal
import cn.edu.haut.campus.core.vault.VaultBackupService
import cn.edu.haut.campus.core.vault.VaultBlobStore
import java.io.ByteArrayOutputStream
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class VaultProcedureBackupCompatibilityTest {
    private val scope = SchoolAccountScope(SchoolId("haut"), AccountId("guide-backup-acct"), ProfileId("guide-backup-prof"))
    private val now = Instant.parse("2026-11-29T03:00:00Z")
    private val scheduled = ScheduledStep(Instant.parse("2026-12-01T01:00:00Z"), Duration.ofMinutes(30))
    private val itemId = "medical-expense-reimbursement"

    @Test
    fun newFullBackupPreservesLegacyGuideReaderAndKeepsBranchMaterialsForNewReader() = runBlocking {
        withProcedureTestDatabase { source ->
            withProcedureTestDatabase { destination ->
                val pack = EmbeddedHautProcedurePack.load(RuntimeEnvironment.getApplication(), LocalDate.of(2026, 11, 29))
                val store = VaultGuideProgressStore.forDatabase(source)
                val runner = FlowRunner(store, Clock.fixed(now, ZoneOffset.UTC))
                val index = requireNotNull(pack.procedureOrNull(itemId)).materials.indexOfFirst { "转诊证明" in it.name }
                assertTrue(index >= 0)

                runner.start(scope, pack, itemId)
                runner.answer(scope, pack, itemId, "reimbursement-kind", "regular-referral")
                runner.completeCurrentStep(scope, pack, itemId, "confirm-scope")
                runner.scheduleStep(scope, pack, itemId, "regular-referral", scheduled.startAt, scheduled.duration)
                runner.setMaterialCompleted(scope, pack, itemId, index, true)
                val snapshot = runner.setMaterialNote(scope, pack, itemId, index, "合成转诊备注").snapshot
                assertEquals(snapshot, store.loadProcedureRun(scope, pack.packId, itemId))

                val rows = source.vaultDao().getBlobsSnapshot()
                val base = rows.single { it.mimeType == LEGACY_PROGRESS_MIME }
                val materials = rows.single { it.mimeType == VaultGuideProgressStore.PROCEDURE_MATERIAL_MIME_TYPE }
                val materialJson = Json.parse(materials.content.toString(Charsets.UTF_8)) as JsonValue.Obj
                assertEquals(JsonValue.Str(base.sha256), materialJson.fields["baseSha256"])
                assertEquals(base.ownerEntityId, materials.ownerEntityId)
                assertEquals(base.scopeProfileId, materials.scopeProfileId)

                assertEquals(1, rows.count { it.mimeType == cn.edu.haut.campus.core.guide.GuidePersonalRecordCodec.MIME_TYPE })
                val archive = export(source, expectedBlobRows = 3)
                restore(destination, archive)
                val legacy = readLegacyProcedure(destination, snapshot)
                assertEquals(mapOf("reimbursement-kind" to "regular-referral"), legacy.answers)
                assertEquals(listOf("confirm-scope"), legacy.completedStepIds)
                assertEquals(mapOf("regular-referral" to scheduled), legacy.scheduledSteps)
                assertTrue(legacy.completedMaterials.isEmpty() && legacy.materialNotes.isEmpty())

                val destinationStore = VaultGuideProgressStore.forDatabase(destination)
                val recovered = FlowRunner(destinationStore).restore(scope, pack, itemId) as GuideRestoreResult.Restored
                assertEquals(snapshot, recovered.state.snapshot)
                assertEquals(mapOf(index to now), recovered.state.snapshot.completedMaterials)
                assertEquals(mapOf(index to "合成转诊备注"), recovered.state.snapshot.materialNotes)
            }
        }
    }

    @Test
    fun opportunityHistorySurvivesReopenAndFullRestoreWithoutGrantingEligibility() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val name = "guide-history-${UUID.randomUUID()}.db"
        val clock = Clock.fixed(now, ZoneOffset.UTC)
        val pack = EmbeddedHautOpportunityPack.load(context, LocalDate.of(2026, 12, 16))
        val id = "physics-cupt-school-selection"
        val next = pack.copy(version = "2026.12.17", artifactSha256 = "b".repeat(64))
        suspend fun <T> openDatabase(block: suspend (HautDatabase) -> T): T {
            val database = Room.databaseBuilder(context, HautDatabase::class.java, name).build()
            try {
                return block(database)
            } finally {
                database.close()
            }
        }

        try {
            val expected = openDatabase { source ->
                val tracker = OpportunityProgressTracker(VaultGuideProgressStore.forDatabase(source), clock)
                tracker.track(scope, pack, id)
                tracker.recordFact(scope, pack, id, "eligible-population", RequirementSatisfaction.SATISFIED,
                    RequirementFactSource.USER_ATTESTATION, "合成证书依据")
                tracker.confirmMaterial(scope, pack, id, 0, MaterialRevision("原材料版本", null))
                val old = tracker.setOverride(scope, pack, id, EligibilityState.ELIGIBLE, "原修正理由").snapshot
                tracker.reconfirm(scope, next, id, old.revision)
                // 普通续写不得删掉或重复写入上一版历史。
                tracker.setApplicationStatus(scope, next, id, OpportunityApplicationStatus.SUBMITTED).snapshot
            }
            val backup = openDatabase { reopened ->
                val store = VaultGuideProgressStore.forDatabase(reopened)
                assertEquals(expected, store.observeOpportunityProgress(scope).first().single())
                val rows = reopened.vaultDao().getBlobsSnapshot()
                val base = rows.single { it.mimeType == LEGACY_PROGRESS_MIME }
                val history = rows.single { it.mimeType == OpportunityArchive.MIME_TYPE }
                assertEquals(base.ownerEntityId, history.ownerEntityId)
                val legacy = GuideProgressCodec.decodeOpportunityProgress(base.content.toString(Charsets.UTF_8))
                assertTrue(legacy.facts.isEmpty() && legacy.archives.isEmpty())
                assertNull(legacy.eligibilityOverride)
                export(reopened, expectedBlobRows = 3)
            }
            withProcedureTestDatabase { destination ->
                restore(destination, backup)
                val store = VaultGuideProgressStore.forDatabase(destination)
                val restored = requireNotNull(OpportunityProgressTracker(store, clock).load(scope, next, id))
                assertEquals(expected, restored.snapshot)
                assertEquals(EligibilityState.NEEDS_VERIFICATION, restored.assessment.effectiveState)
                assertTrue(restored.materials.none { it.effectivelyCompleted })
                val text = restored.snapshot.archives.single().description(ZoneOffset.UTC)
                assertTrue("合成证书依据" in text && "原修正理由" in text && "原材料版本" in text)
                val other = scope.copy(profileId = ProfileId("other-profile"))
                assertTrue(store.observeOpportunityProgress(other).first().isEmpty())
                store.deleteOpportunityProgress(scope, next.packId, id)
                assertEquals(0, destination.vaultDao().countBlobStore())
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test
    fun opportunityRecordSurvivesFullBackupAndRestore() = runBlocking {
        withProcedureTestDatabase { source ->
            withProcedureTestDatabase { destination ->
                val pack = EmbeddedHautOpportunityPack.load(RuntimeEnvironment.getApplication(), LocalDate.of(2026, 12, 16))
                val id = "physics-cupt-school-selection"
                val store = VaultGuideProgressStore.forDatabase(source)
                val tracker = cn.edu.haut.campus.core.guide.OpportunityProgressTracker(store, Clock.fixed(now, ZoneOffset.UTC))
                tracker.track(scope, pack, id)
                val task = cn.edu.haut.campus.core.guide.OpportunityTask("demo", "核对答辩安排", scheduled.startAt, "示例凭证")
                tracker.replaceTasks(scope, pack, id, emptyList(), listOf(task))
                tracker.confirmMaterial(scope, pack, id, 0, cn.edu.haut.campus.core.guide.MaterialRevision("第二版", null))
                val original = requireNotNull(store.loadOpportunityProgress(scope, pack.packId, id))
                restore(destination, export(source, expectedBlobRows = 2))
                val recovered = VaultGuideProgressStore.forDatabase(destination).loadOpportunityProgress(scope, pack.packId, id)
                assertEquals(original, recovered)
                assertEquals(task, recovered?.personal?.tasks?.single())
                assertEquals("第二版", recovered?.personal?.versions?.get(0)?.version)
            }
        }
    }

    @Test
    fun timedCompletionStaysOutOfLegacyReaderAndSurvivesFullRestore() = runBlocking {
        verifyTimedMaterial(earlyCandidate = false)
    }

    @Test
    fun untouchedEarlyTimedCompletionIsSeparatedOnlyInFrozenBackup() = runBlocking {
        verifyTimedMaterial(earlyCandidate = true)
    }

    private suspend fun verifyTimedMaterial(earlyCandidate: Boolean) {
        withProcedureTestDatabase { source ->
            withProcedureTestDatabase { destination ->
                val pack = EmbeddedHautOpportunityPack.load(RuntimeEnvironment.getApplication(), LocalDate.of(2026, 12, 16))
                val id = "undergrad-national-scholarship"
                assertNull(requireNotNull(pack.opportunityOrNull(id)).materials[0].validDays)
                val store = VaultGuideProgressStore.forDatabase(source)
                val tracker = OpportunityProgressTracker(store, Clock.fixed(now, ZoneOffset.UTC))
                val expiry = now.plusSeconds(3600)
                tracker.track(scope, pack, id)
                tracker.confirmMaterial(scope, pack, id, 0, MaterialRevision("限时证明", expiry))
                val expected = tracker.setMaterialCompleted(scope, pack, id, 1, true).snapshot
                val owner = EntityRef(EntityType.OPPORTUNITY, VaultGuideProgressStore.ownerId("opportunity", scope, pack.packId, id), scope)
                if (earlyCandidate) {
                    // 复原返修前的两条 v1 记录，直接导出，不能依赖新版先执行一次保存。
                    store.deleteOpportunityProgress(scope, pack.packId, id)
                    val blobs = VaultBlobStore(source)
                    val base = blobs.put(GuideProgressCodec.encodeOpportunityProgress(expected).toByteArray(),
                        LEGACY_PROGRESS_MIME, scope, owner)
                    val extra = GuidePersonalRecordCodec.encode(requireNotNull(expected.personal), base.sha256)
                    blobs.put(extra.toByteArray(), GuidePersonalRecordCodec.MIME_TYPE, scope, owner)
                }
                assertEquals(expected, store.loadOpportunityProgress(scope, pack.packId, id))
                val before = source.vaultDao().getBlobsSnapshot()
                val original = before.single { it.mimeType == LEGACY_PROGRESS_MIME }
                val originalBase = GuideProgressCodec.decodeOpportunityProgress(original.content.toString(Charsets.UTF_8))
                assertEquals(earlyCandidate, 0 in originalBase.completedMaterials)
                val backup = export(source, expectedBlobRows = 2)
                assertEquals(before.map { it.blobId }, source.vaultDao().getBlobsSnapshot().map { it.blobId })
                restore(destination, backup)
                if (earlyCandidate) {
                    restore(source, backup, RestoreMode.MERGE)
                    assertEquals(expected, store.loadOpportunityProgress(scope, pack.packId, id))
                }

                val restored = VaultGuideProgressStore.forDatabase(destination)
                val atExpiry = OpportunityProgressTracker(restored, Clock.fixed(expiry, ZoneOffset.UTC))
                val current = requireNotNull(atExpiry.load(scope, pack, id))
                assertEquals(expected, current.snapshot)
                assertEquals(now, current.materials[0].completedAt)
                assertEquals(expiry, current.materials[0].expiresAt)
                assertTrue(current.materials[0].expired && !current.materials[0].effectivelyCompleted)
                assertTrue(current.materials[1].effectivelyCompleted)

                // 旧端按原 owner 和 MIME 只读取基础记录，续写申请状态时也不会复活限时勾选。
                val base = destination.vaultDao().getBlobMetadataForOwner(
                    scope.schoolId.value, scope.accountId.value, scope.profileId.value,
                    EntityType.OPPORTUNITY.name, owner.id, LEGACY_PROGRESS_MIME
                ).single()
                val blobs = VaultBlobStore(destination)
                val legacy = GuideProgressCodec.decodeOpportunityProgress(
                    requireNotNull(blobs.get(base.blobId, scope)).content().toString(Charsets.UTF_8)
                )
                assertEquals(mapOf(1 to now), legacy.completedMaterials)
                val edited = legacy.copy(revision = legacy.revision + 1, applicationStatus = OpportunityApplicationStatus.SUBMITTED)
                blobs.put(GuideProgressCodec.encodeOpportunityProgress(edited).toByteArray(), LEGACY_PROGRESS_MIME, scope, owner)
                blobs.delete(base.blobId, scope)
                assertEquals(edited, restored.loadOpportunityProgress(scope, pack.packId, id))
            }
        }
    }

    @Test
    fun mergeKeepsBothPlansWhenEqualRevisionsHaveDifferentBases() = runBlocking {
        verifyPlanConflict(sharedBase = false)
    }

    @Test
    fun mergeKeepsBothPlansWhenDifferentStepsShareOneBase() = runBlocking {
        verifyPlanConflict(sharedBase = true)
    }

    private suspend fun verifyPlanConflict(sharedBase: Boolean) {
        withProcedureTestDatabase { source ->
            withProcedureTestDatabase { destination ->
                val pack = EmbeddedHautOpportunityPack.load(RuntimeEnvironment.getApplication(), LocalDate.of(2026, 12, 16))
                val id = "physics-cupt-school-selection"
                val from = VaultGuideProgressStore.forDatabase(source)
                val to = VaultGuideProgressStore.forDatabase(destination)
                val left = OpportunityProgressTracker(from, Clock.fixed(now, ZoneOffset.UTC))
                val right = OpportunityProgressTracker(to, Clock.fixed(if (sharedBase) now else now.plusSeconds(1), ZoneOffset.UTC))
                left.track(scope, pack, id)
                restore(destination, export(source, expectedBlobRows = 2))
                left.replaceTasks(scope, pack, id, emptyList(), listOf(OpportunityTask("left", "核对材料", now, "")))
                right.replaceTasks(scope, pack, id, emptyList(), listOf(OpportunityTask("right", "确认答辩", now, "")))
                val local = requireNotNull(to.loadOpportunityProgress(scope, pack.packId, id))
                val incoming = source.vaultDao().getBlobsSnapshot()
                val expectedIds = (incoming + destination.vaultDao().getBlobsSnapshot()).map { it.blobId }.toSet()
                assertEquals(if (sharedBase) 3 else 4, expectedIds.size)
                val shared = incoming.single { it.mimeType == LEGACY_PROGRESS_MIME }.blobId.takeIf { sharedBase }
                restore(destination, export(source, expectedBlobRows = 2), RestoreMode.MERGE, shared)

                assertTrue(runCatching { to.loadOpportunityProgress(scope, pack.packId, id) }.exceptionOrNull() is GuidePersistenceException)
                val rejected = runCatching { to.saveOpportunityProgress(local.copy(revision = local.revision + 1)) }
                assertTrue(rejected.exceptionOrNull() is GuidePersistenceException)
                assertEquals(expectedIds, destination.vaultDao().getBlobsSnapshot().map { it.blobId }.toSet())
                val other = right.track(scope, pack, "undergrad-national-scholarship").snapshot
                assertEquals(listOf(other), to.observeOpportunityProgress(scope).first())
                export(destination, expectedBlobRows = expectedIds.size + 2)
            }
        }
    }

    @Test
    fun legacyGuideRowsRestoreIntoNewStoreAndRejectOtherProfile() = runBlocking {
        withProcedureTestDatabase { source ->
            withProcedureTestDatabase { destination ->
                val legacy = snapshot()
                writeLegacyProcedure(source, legacy)
                val archive = export(source, expectedBlobRows = 1)
                val other = scope.copy(profileId = ProfileId("guide-other-profile"))
                withBackupService(destination, other) { foreignReceiver ->
                    val phrase = testPhrase()
                    try {
                        foreignReceiver.inspect(archive.inputStream(), phrase)
                        fail("备份不得跨 Profile 恢复")
                    } catch (_: BackupIdentityMismatchException) {
                        assertEquals(0, destination.vaultDao().countBlobStore())
                    } finally {
                        phrase.fill('\u0000')
                    }
                }

                restore(destination, archive)
                val store = VaultGuideProgressStore.forDatabase(destination)
                assertEquals(legacy, store.loadProcedureRun(scope, legacy.packId, legacy.itemId))
                assertEquals(listOf(legacy), store.observeProcedureRuns(scope).first())
                assertNull(store.loadProcedureRun(other, legacy.packId, legacy.itemId))
                assertTrue(store.observeProcedureRuns(other).first().isEmpty())
            }
        }
    }

    @Test
    fun untouchedInlineProgressExportsDirectlyAndBothV14ReadersRecoverTheirFields() = runBlocking {
        withProcedureTestDatabase { source ->
            withProcedureTestDatabase { destination ->
                val pack = EmbeddedHautProcedurePack.load(RuntimeEnvironment.getApplication(), LocalDate.of(2026, 11, 29))
                val transfer = requireNotNull(pack.procedureOrNull(itemId)).materials.indexOfFirst { "转诊证明" in it.name }
                assertTrue(transfer >= 0)
                val expected = snapshot().copy(
                    packVersion = pack.version,
                    artifactSha256 = pack.artifactSha256,
                    completedMaterials = mapOf(transfer to now),
                    materialNotes = mapOf(transfer to "旧内联合成转诊备注")
                )
                val base = Json.parse(GuideProgressCodec.encodeProcedureRun(expected)) as JsonValue.Obj
                val index = transfer.toString()
                val inline = Json.canonical(JsonValue.Obj(base.fields + mapOf(
                    "completedMaterials" to JsonValue.Obj(mapOf(index to JsonValue.Str(now.toString()))),
                    "materialNotes" to JsonValue.Obj(mapOf(index to JsonValue.Str("旧内联合成转诊备注")))
                ))).toByteArray(Charsets.UTF_8)
                val ref = VaultBlobStore(source).put(
                    inline, LEGACY_PROGRESS_MIME, scope,
                    EntityRef(EntityType.PROCEDURE, legacyOwnerId(expected), scope)
                )

                // 升级后直接走正式全量导出，源库从未通过新版 Guide 保存。
                val archive = export(source, expectedBlobRows = 2)
                val original = source.vaultDao().getBlobsSnapshot().single()
                assertEquals(ref.blobId, original.blobId)
                assertEquals(ref.sha256, original.sha256)
                assertArrayEquals(inline, original.content)

                restore(destination, archive)
                val legacy = readLegacyProcedure(destination, expected)
                assertEquals(expected.copy(completedMaterials = emptyMap(), materialNotes = emptyMap()), legacy)
                val store = VaultGuideProgressStore.forDatabase(destination)
                val recovered = FlowRunner(store).restore(scope, pack, itemId) as GuideRestoreResult.Restored
                assertEquals(expected, recovered.state.snapshot)
            }
        }
    }

    @Test
    fun mergeRestoreKeepsOldMaterialsOffNewArtifactAndNextWriteRemovesStaleRows() = runBlocking {
        withProcedureTestDatabase { source ->
            withProcedureTestDatabase { destination ->
                val first = snapshot()
                val older = first.copy(completedMaterials = mapOf(0 to now), materialNotes = mapOf(0 to "旧版合成备注"))
                VaultGuideProgressStore.forDatabase(source).saveProcedureRun(older)
                val archive = export(source, expectedBlobRows = 2)

                val store = VaultGuideProgressStore.forDatabase(destination)
                writeLegacyProcedure(destination, first)
                val latest = first.copy(packVersion = "2026.11.30", artifactSha256 = "b".repeat(64), revision = 2)
                store.saveProcedureRun(latest)
                restore(destination, archive, mode = RestoreMode.MERGE)

                assertEquals(3, destination.vaultDao().countBlobStore())
                assertEquals(latest, store.loadProcedureRun(scope, latest.packId, latest.itemId))
                assertEquals(listOf(latest), store.observeProcedureRuns(scope).first())

                val next = latest.copy(revision = 3)
                store.saveProcedureRun(next)
                assertEquals(1, destination.vaultDao().countBlobStore())
                assertEquals(next, store.loadProcedureRun(scope, latest.packId, latest.itemId))
            }
        }
    }

    private fun snapshot() = ProcedureRunSnapshot(
        scope = scope,
        packId = "haut.procedures",
        itemId = itemId,
        packVersion = "2026.11.29",
        artifactSha256 = "a".repeat(64),
        answers = mapOf("reimbursement-kind" to "regular-referral"),
        completedStepIds = listOf("confirm-scope"),
        scheduledSteps = mapOf("regular-referral" to scheduled),
        createdAt = now,
        updatedAt = now,
        revision = 1
    )

    private suspend fun <T> withBackupService(
        database: HautDatabase,
        receiver: SchoolAccountScope = scope,
        block: suspend (BackupService) -> T
    ): T = RoomEventOutbox(database).use { outbox ->
        val journal = RoomVaultJournal(database, outbox, snapshotStores = emptyList(), clock = { now })
        block(VaultBackupService(database, receiver, journal, appVersion = "c20-synthetic", clock = { now }))
    }

    private suspend fun export(database: HautDatabase, expectedBlobRows: Int): ByteArray =
        withBackupService(database) { service ->
            val out = ByteArrayOutputStream()
            val phrase = testPhrase()
            try {
                val manifest = service.export(scope, BackupSelection.ALL, phrase, out)
                assertEquals(database.openHelper.readableDatabase.version, manifest.schemaVersion)
                assertEquals("dis-backup/v1", manifest.format)
                assertEquals(expectedBlobRows, manifest.tables.single { it.table == "blob_store" }.rowCount)
                out.toByteArray()
            } finally {
                phrase.fill('\u0000')
            }
        }

    private suspend fun restore(
        database: HautDatabase,
        archive: ByteArray,
        mode: RestoreMode = RestoreMode.REPLACE,
        sharedBaseId: String? = null
    ) {
        // 经正式恢复入口导入后，再以旧版 Guide v1 读法复核语义。冻结 v14 输入另由 Vault 测试覆盖。
        withBackupService(database) { service ->
            val phrase = testPhrase()
            val preview = try {
                service.inspect(archive.inputStream(), phrase)
            } finally {
                phrase.fill('\u0000')
            }
            try {
                assertEquals(database.openHelper.readableDatabase.version, preview.manifest.schemaVersion)
                // 同字节的基础行可能只有入库时间不同。个人步骤的 blobId 不同，不会进入逐行冲突表。
                val resolutions = preview.conflicts.associate { conflict ->
                    assertEquals(RestoreMode.MERGE, mode)
                    assertEquals("blob_store", conflict.key.table)
                    assertTrue(conflict.key.primaryKey.endsWith(requireNotNull(sharedBaseId)))
                    conflict.key to BackupConflictResolution.KEEP_EXISTING
                }
                assertTrue(service.restore(preview, mode, resolutions).insertedRows > 0)
            } finally {
                preview.discardSensitiveMaterial()
            }
        }
    }

    private suspend fun writeLegacyProcedure(database: HautDatabase, snapshot: ProcedureRunSnapshot) {
        // 仅走旧 v1 编码和既有 blob 写入口，构造未带独立材料记录的旧端备份。
        VaultBlobStore(database).put(
            GuideProgressCodec.encodeProcedureRun(snapshot).toByteArray(Charsets.UTF_8),
            LEGACY_PROGRESS_MIME,
            scope,
            EntityRef(EntityType.PROCEDURE, legacyOwnerId(snapshot), scope)
        )
    }

    private suspend fun readLegacyProcedure(database: HautDatabase, snapshot: ProcedureRunSnapshot): ProcedureRunSnapshot {
        // 和 32cc8e38 相同的 owner/MIME 查询与严格 GuideProgressCodec。旧读端按原键只看到基础记录。
        val dao = database.vaultDao()
        val row = dao.getBlobMetadataForOwner(
            scope.schoolId.value, scope.accountId.value, scope.profileId.value,
            EntityType.PROCEDURE.name, legacyOwnerId(snapshot), LEGACY_PROGRESS_MIME
        ).single()
        val blob = requireNotNull(VaultBlobStore(database).get(row.blobId, scope))
        return GuideProgressCodec.decodeProcedureRun(blob.content().toString(Charsets.UTF_8))
    }

    private fun legacyOwnerId(snapshot: ProcedureRunSnapshot): String =
        VaultGuideProgressStore.ownerId("procedure", snapshot.scope, snapshot.packId, snapshot.itemId)

    private fun testPhrase(): CharArray = "合成办事进度备份测试口令本地".toCharArray()

    private companion object {
        const val LEGACY_PROGRESS_MIME = "application/dis-guide-progress+json"
    }
}

internal suspend fun <T> withProcedureTestDatabase(block: suspend (HautDatabase) -> T): T {
    val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), HautDatabase::class.java).build()
    try {
        return block(database)
    } finally {
        database.close()
    }
}
