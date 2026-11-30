package cn.edu.haut.campus.core.vault

import androidx.room.Room
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.guide.GuidePersistenceException
import cn.edu.haut.campus.core.guide.GuideProgressCodec
import cn.edu.haut.campus.core.guide.ProcedureMaterialProgressCodec
import cn.edu.haut.campus.core.guide.ProcedureRunSnapshot
import cn.edu.haut.campus.core.guide.ScheduledStep
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import java.io.ByteArrayOutputStream
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class GuideBackupExportTest {
    private val scope = SchoolAccountScope(SchoolId("haut"), AccountId("guide-export-acct"), ProfileId("guide-export-prof"))
    private val now = Instant.parse("2026-11-29T03:00:00Z")

    @Test
    fun normalExportRepairsSilentLegacyRestoreAndPreservesOpaqueBlobsAndSource() = runBlocking {
        withVault { source ->
            withVault { receiver ->
                val snapshot = snapshot()
                val legacyId = source.seedInline(snapshot)
                val legacyRow = requireNotNull(source.database.vaultDao().getBlob(legacyId))
                // 同一份内容在无关记录仍被引用，转换后其原字节和引用都应保留。
                source.database.vaultDao().insertBlobOrAbort(legacyRow.copy(
                    blobId = "synthetic-opaque-copy",
                    mimeType = "application/octet-stream",
                    ownerEntityType = null,
                    ownerEntityId = null
                ))
                source.blobs.put(byteArrayOf(1, 0, 4, -1), "application/octet-stream", scope)
                val frozen = source.service.captureArchiveForSync()

                // 复用返修前导出所用的冻结行、v1 编码和加密，复现旧恢复完成却读不出进度。
                receiver.restore(encodeUnnormalizedBackup(frozen), expectedSchemaVersion = 14)
                val unreadable = requireNotNull(receiver.database.vaultDao().getBlob(legacyId))
                val failure = runCatching {
                    GuideProgressCodec.decodeProcedureRun(unreadable.content.toString(Charsets.UTF_8))
                }.exceptionOrNull()
                assertTrue(failure is GuidePersistenceException)
                assertTrue(failure?.message.orEmpty().contains("completedMaterials"))

                val first = source.export()
                val repeated = source.export()
                val after = source.service.captureArchiveForSync()
                assertEquals(frozen.tables.map { it.sha256() }, after.tables.map { it.sha256() })
                assertEquals(frozen.blobs.keys, after.blobs.keys)
                frozen.blobs.forEach { (digest, content) -> assertArrayEquals(content, after.blobs.getValue(digest)) }
                assertEquals(first.manifest.payloadSha256, repeated.manifest.payloadSha256)
                assertEquals(first.manifest.tables, repeated.manifest.tables)

                val exported = decodeExport(first.bytes)
                val untouched = frozen.blobRows().filterNot { it.id() == legacyId }
                val untouchedIds = untouched.map { it.id() }.toSet()
                assertEquals(untouched.map { it.sha256() }, exported.blobRows().filter { it.id() in untouchedIds }.map { it.sha256() })
                assertArrayEquals(legacyRow.content, exported.blobs.getValue(legacyRow.sha256))
                assertEquals(untouched.size + 2, exported.blobRows().size)

                receiver.restore(first.bytes, expectedSchemaVersion = source.database.openHelper.readableDatabase.version)
                val originalCompatible = receiver.database.vaultDao().getBlobsSnapshot().single {
                    it.mimeType == ProcedureMaterialProgressCodec.BASE_MIME_TYPE
                }
                val base = GuideProgressCodec.decodeProcedureRun(originalCompatible.content.toString(Charsets.UTF_8))
                assertEquals(snapshot.copy(completedMaterials = emptyMap(), materialNotes = emptyMap()), base)
                val material = receiver.database.vaultDao().getBlobsSnapshot().single {
                    it.mimeType == ProcedureMaterialProgressCodec.MIME_TYPE
                }
                assertEquals(snapshot, ProcedureMaterialProgressCodec.read(base, originalCompatible.sha256, material.content.toString(Charsets.UTF_8)))
                assertEquals(first.manifest.payloadSha256, receiver.export().manifest.payloadSha256)
            }
        }
    }

    @Test
    fun multipleArtifactsExportWithTheirOwnMaterialsAndReuseExistingExactRows() = runBlocking {
        withVault { source ->
            val first = snapshot()
            val second = first.copy(
                packVersion = "2026.11.30", artifactSha256 = "b".repeat(64), revision = 2,
                materialNotes = mapOf(0 to "第二版合成材料")
            )
            source.seedInline(first)
            source.seedInline(second)
            val existingBase = source.seedBase(second)
            source.seedMaterials(second, existingBase.sha256)
            val frozen = source.service.captureArchiveForSync()
            val originallySeparate = frozen.blobRows().filter { it.id() == existingBase.blobId ||
                it.text("mimeType") == ProcedureMaterialProgressCodec.MIME_TYPE
            }

            val result = decodeExport(source.export().bytes)
            val bases = result.blobRows().filter { it.text("mimeType") == ProcedureMaterialProgressCodec.BASE_MIME_TYPE }
            val materials = result.blobRows().filter { it.text("mimeType") == ProcedureMaterialProgressCodec.MIME_TYPE }
            assertEquals(2, bases.size)
            assertEquals(2, materials.size)
            originallySeparate.forEach { old ->
                assertEquals(old.sha256(), result.blobRows().single { it.id() == old.id() }.sha256())
            }
            val restored = bases.map { row ->
                val digest = requireNotNull(row.text("sha256"))
                val base = GuideProgressCodec.decodeProcedureRun(result.blobs.getValue(digest).toString(Charsets.UTF_8))
                materials.mapNotNull { attachment ->
                    val bytes = result.blobs.getValue(requireNotNull(attachment.text("sha256")))
                    ProcedureMaterialProgressCodec.read(base, digest, bytes.toString(Charsets.UTF_8))
                }.single()
            }
            assertEquals(setOf(first, second), restored.toSet())
            assertEquals(4, source.database.vaultDao().countBlobStore())
        }
    }

    @Test
    fun corruptInlineMaterialsAndCrossProfilePayloadFailBeforeWritingArchive() = runBlocking {
        val first = snapshot()
        val broken = inline(first, time = "非法时间")
        val foreign = inline(first.copy(scope = scope.copy(profileId = ProfileId("guide-foreign-backup-prof"))))
        val invalid = listOf(broken to "旧材料记录损坏", foreign to "身份或记录归属不匹配")
        for ((payload, expectedError) in invalid) {
            withVault { source ->
                source.blobs.put(payload, ProcedureMaterialProgressCodec.BASE_MIME_TYPE, scope, owner(first))
                assertExportFailsWithoutSourceChanges(source, expectedError)
            }
        }
    }

    @Test
    fun conflictingMaterialRecordsFailBeforeWritingArchive() = runBlocking {
        withVault { source ->
            val first = snapshot()
            source.seedInline(first)
            val base = source.seedBase(first)
            source.seedMaterials(first.copy(materialNotes = mapOf(0 to "另一份同修订备注")), base.sha256)
            assertExportFailsWithoutSourceChanges(source, "多份不一致的材料记录")
        }
    }

    private suspend fun assertExportFailsWithoutSourceChanges(source: Fixture, expectedError: String) {
        val before = source.service.captureArchiveForSync()
        val stream = ByteArrayOutputStream()
        val error = runCatching { source.service.export(scope, BackupSelection.ALL, testPhrase(), stream) }.exceptionOrNull()
        assertTrue(error is BackupValidationException)
        assertTrue(error?.message.orEmpty().contains(expectedError))
        assertEquals(0, stream.size())
        val after = source.service.captureArchiveForSync()
        assertEquals(before.tables.map { it.sha256() }, after.tables.map { it.sha256() })
        assertEquals(before.blobs.keys, after.blobs.keys)
    }

    private fun snapshot() = ProcedureRunSnapshot(
        scope = scope,
        packId = "haut.procedures",
        itemId = "synthetic-guide-export",
        packVersion = "2026.11.29",
        artifactSha256 = "a".repeat(64),
        answers = mapOf("visit" to "regular-referral"),
        completedStepIds = listOf("prepare"),
        scheduledSteps = mapOf("submit" to ScheduledStep(now.plusSeconds(3_600L), Duration.ofMinutes(10))),
        completedMaterials = mapOf(0 to now),
        materialNotes = mapOf(0 to "合成转诊材料"),
        createdAt = now,
        updatedAt = now,
        revision = 1
    )

    private fun inline(snapshot: ProcedureRunSnapshot, time: String = now.toString()): ByteArray {
        val base = Json.parse(GuideProgressCodec.encodeProcedureRun(snapshot)) as JsonValue.Obj
        val values = mapOf(
            "completedMaterials" to JsonValue.Obj(mapOf("0" to JsonValue.Str(time))),
            "materialNotes" to JsonValue.Obj(snapshot.materialNotes.mapKeys { it.key.toString() }
                .mapValues { JsonValue.Str(it.value) })
        )
        return Json.canonical(JsonValue.Obj(base.fields + values)).toByteArray(Charsets.UTF_8)
    }

    private fun owner(snapshot: ProcedureRunSnapshot) = EntityRef(
        EntityType.PROCEDURE, ProcedureMaterialProgressCodec.ownerId(scope, snapshot.packId, snapshot.itemId), scope
    )

    private suspend fun Fixture.seedInline(snapshot: ProcedureRunSnapshot): String =
        blobs.put(inline(snapshot), ProcedureMaterialProgressCodec.BASE_MIME_TYPE, scope, owner(snapshot)).blobId

    private suspend fun Fixture.seedBase(snapshot: ProcedureRunSnapshot): StoredBlobRef = blobs.put(
        GuideProgressCodec.encodeProcedureRun(snapshot).toByteArray(Charsets.UTF_8),
        ProcedureMaterialProgressCodec.BASE_MIME_TYPE, scope, owner(snapshot)
    )

    private suspend fun Fixture.seedMaterials(snapshot: ProcedureRunSnapshot, baseSha: String) {
        blobs.put(
            ProcedureMaterialProgressCodec.encode(snapshot, baseSha).toByteArray(Charsets.UTF_8),
            ProcedureMaterialProgressCodec.MIME_TYPE, scope, owner(snapshot)
        )
    }

    private fun encodeUnnormalizedBackup(archive: PreparedBackupArchive): ByteArray {
        val data = BackupWireCodec.encodeData(archive)
        val manifest = BackupWireCodec.encodeManifest(
            createdAt = now, appVersion = "synthetic-inline-v14", schemaVersion = 14,
            profileFingerprint = backupProfileFingerprint(scope), archive = archive,
            payloadSha256 = Digests.sha256Hex(data)
        )
        val zip = BackupZip.create(manifest, data, archive.blobs)
        return BackupEnvelopeCrypto.encrypt(zip, testPhrase(), BackupFormatConstants.MIN_PBKDF2_ITERATIONS)
    }

    private fun decodeExport(bytes: ByteArray): PreparedBackupArchive {
        val zip = BackupEnvelopeCrypto.decrypt(bytes, testPhrase())
        val files = BackupZip.read(zip)
        val (scope, tables, blobs) = BackupWireCodec.parseData(
            files.getValue(BackupFormatConstants.DATA_ENTRY).toString(Charsets.UTF_8)
        )
        return PreparedBackupArchive(scope, tables, blobs.associate { (sha, _, path) -> sha to files.getValue(path) })
    }

    private fun PreparedBackupArchive.blobRows(): List<BackupRow> =
        tables.single { it.policy.table == "blob_store" }.rows

    private fun BackupRow.text(key: String): String? = (cells[key] as? BackupCell.TextValue)?.value
    private fun BackupRow.id(): String = requireNotNull(text("blobId"))

    private suspend fun Fixture.export(): Export {
        val out = ByteArrayOutputStream()
        val manifest = service.export(scope, BackupSelection.ALL, testPhrase(), out)
        assertEquals(database.openHelper.readableDatabase.version, manifest.schemaVersion)
        return Export(out.toByteArray(), manifest)
    }

    private suspend fun Fixture.restore(bytes: ByteArray, expectedSchemaVersion: Int) {
        val preview = service.inspect(bytes.inputStream(), testPhrase())
        try {
            assertEquals(expectedSchemaVersion, preview.manifest.schemaVersion)
            assertTrue(service.restore(preview, RestoreMode.REPLACE, emptyMap()).insertedRows > 0)
        } finally {
            preview.discardSensitiveMaterial()
        }
    }

    private suspend fun <T> withVault(block: suspend (Fixture) -> T): T {
        val database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), HautDatabase::class.java).build()
        try {
            return RoomEventOutbox(database).use { outbox ->
                val journal = RoomVaultJournal(database, outbox, snapshotStores = emptyList(), clock = { now })
                block(Fixture(database, VaultBlobStore(database, clock = { now }),
                    VaultBackupService(database, scope, journal, "guide-export-synthetic", clock = { now })))
            }
        } finally {
            database.close()
        }
    }

    private fun testPhrase(): CharArray = "合成导出恢复测试口令仅限本地".toCharArray()

    private data class Fixture(val database: HautDatabase, val blobs: VaultBlobStore, val service: VaultBackupService)
    private data class Export(val bytes: ByteArray, val manifest: BackupManifest)
}
