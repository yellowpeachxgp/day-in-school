package cn.edu.haut.campus.core.guide.android

import android.database.sqlite.SQLiteConstraintException
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.currentAccountDatabase
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.domain.SchoolDirectory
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
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.vault.VaultBlobStore
import java.time.Duration
import java.time.Instant
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class VaultProcedureMaterialProgressTest {
    private val scope = SchoolAccountScope(SchoolId("haut"), AccountId("guide-material-acct"), ProfileId("guide-material-prof"))
    private val now = Instant.parse("2026-11-29T03:00:00Z")

    @Test
    fun failedMaterialInsertRollsBackBaseAndDeletionRemovesBothRows() = runBlocking {
        withProcedureTestDatabase { database ->
            val store = VaultGuideProgressStore.forDatabase(database)
            val first = snapshot()
            store.saveProcedureRun(first)
            val dao = database.vaultDao()
            val before = dao.getBlobsSnapshot().map { it.blobId }.toSet()
            assertEquals(2, before.size)
            database.openHelper.writableDatabase.execSQL(
                """
                CREATE TRIGGER fail_guide_material_write BEFORE INSERT ON blob_store
                WHEN NEW.mimeType = 'application/dis-guide-procedure-materials+json'
                BEGIN SELECT RAISE(ABORT, 'guide_material_fixture_abort'); END
                """.trimIndent()
            )
            try {
                store.saveProcedureRun(first.copy(revision = 2, materialNotes = mapOf(1 to "新备注")))
                fail("应触发合成材料写入故障")
            } catch (error: SQLiteConstraintException) {
                assertTrue(error.message.orEmpty().contains("guide_material_fixture_abort"))
            }
            assertEquals(before, dao.getBlobsSnapshot().map { it.blobId }.toSet())
            assertEquals(first, store.loadProcedureRun(scope, first.packId, first.itemId))
            assertEquals(listOf(first), store.observeProcedureRuns(scope).first())

            store.deleteProcedureRun(scope, first.packId, first.itemId)
            assertEquals(0, dao.countBlobStore())
            assertNull(store.loadProcedureRun(scope, first.packId, first.itemId))
        }
    }

    @Test
    fun olderCandidateInlineMaterialsAreReadAndSplitOnNextWrite() = runBlocking {
        withProcedureTestDatabase { database ->
            val first = snapshot()
            val baseJson = Json.parse(GuideProgressCodec.encodeProcedureRun(first)) as JsonValue.Obj
            val inline = JsonValue.Obj(baseJson.fields + mapOf(
                "completedMaterials" to JsonValue.Obj(mapOf("0" to JsonValue.Str(now.toString()))),
                "materialNotes" to JsonValue.Obj(mapOf("1" to JsonValue.Str("合成材料备注")))
            ))
            VaultBlobStore(database).put(
                Json.canonical(inline).toByteArray(Charsets.UTF_8),
                VaultGuideProgressStore.MIME_TYPE,
                scope,
                owner(first)
            )

            val store = VaultGuideProgressStore.forDatabase(database)
            assertEquals(first, store.loadProcedureRun(scope, first.packId, first.itemId))
            val next = first.copy(revision = 2)
            store.saveProcedureRun(next)
            val rows = database.vaultDao().getBlobsSnapshot()
            assertEquals(2, rows.size)
            val base = rows.single { it.mimeType == VaultGuideProgressStore.MIME_TYPE }
            assertEquals(withoutMaterials(next), GuideProgressCodec.decodeProcedureRun(base.content.toString(Charsets.UTF_8)))
            assertEquals(next, store.loadProcedureRun(scope, first.packId, first.itemId))

            val cleared = withoutMaterials(next).copy(revision = 3)
            store.saveProcedureRun(cleared)
            assertEquals(1, database.vaultDao().countBlobStore())
            assertEquals(cleared, store.loadProcedureRun(scope, first.packId, first.itemId))
        }
    }

    @Test
    fun damagedMaterialRecordDoesNotHideValidAnswersStepsOrReminder() = runBlocking {
        withProcedureTestDatabase { database ->
            val latest = withoutMaterials(snapshot())
            val store = VaultGuideProgressStore.forDatabase(database)
            store.saveProcedureRun(latest)
            val base = database.vaultDao().getBlobsSnapshot().single()
            val materials = Json.parse(ProcedureMaterialProgressCodec.encode(snapshot(), base.sha256)) as JsonValue.Obj
            val invalid = materials.fields + ("materialNotes" to JsonValue.Obj(mapOf("01" to JsonValue.Str("无效下标"))))
            VaultBlobStore(database).put(
                Json.canonical(JsonValue.Obj(invalid)).toByteArray(Charsets.UTF_8),
                VaultGuideProgressStore.PROCEDURE_MATERIAL_MIME_TYPE,
                scope,
                owner(latest)
            )
            assertEquals(latest, store.loadProcedureRun(scope, latest.packId, latest.itemId))
            assertEquals(listOf(latest), store.observeProcedureRuns(scope).first())
        }
    }

    @Test
    fun activeProfileEraseClearsBothRowsAndLeavesOtherOfflineProfileIntact() {
        val result = FutureTask<Unit> { runBlocking { withTimeout(30_000) { verifyProfileErase() } } }
        Thread(result, "合成 Profile 擦除验证").apply { isDaemon = true }.start()
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(35)
        try {
            // 账号切换会通知 Web 视图，驱动 Robolectric 主循环以等待本地清理完成。
            while (!result.isDone && System.nanoTime() < deadline) {
                ShadowLooper.shadowMainLooper().idle()
                Thread.sleep(10)
            }
            result.get(1, TimeUnit.SECONDS)
        } finally {
            if (!result.isDone) result.cancel(true)
        }
    }

    private suspend fun verifyProfileErase() {
        val sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        val initial = sessions.initialize()
        val school = SchoolDirectory.hautProfile()
        val first = sessions.createOfflineProfile(school, "合成办事擦除一")
        val second = sessions.createOfflineProfile(school, "合成办事擦除二")
        try {
            val firstRepo = sessions.switchProfile(first.id).repository
            val firstStore = VaultGuideProgressStore.forDatabase(firstRepo.currentAccountDatabase)
            val record = cn.edu.haut.campus.core.guide.GuidePersonalRecord(
                "示例清单", listOf("材料一", "材料二"), emptyMap(), emptyMap()
            )
            val firstRun = snapshot(firstRepo.currentAccountScope).copy(personal = record)
            firstStore.saveProcedureRun(firstRun)
            assertEquals(3, firstRepo.currentAccountDatabase.vaultDao().countBlobStore())

            val secondRepo = sessions.switchProfile(second.id).repository
            val otherDb = secondRepo.currentAccountDatabase
            val secondStore = VaultGuideProgressStore.forDatabase(otherDb)
            val secondRun = snapshot(secondRepo.currentAccountScope).copy(
                materialNotes = mapOf(1 to "另一合成身份"), personal = record
            )
            secondStore.saveProcedureRun(secondRun)
            assertNull(secondStore.loadProcedureRun(firstRun.scope, firstRun.packId, firstRun.itemId))

            val active = sessions.switchProfile(first.id).repository
            active.profileDataWiper.wipeAllPersonalData()
            assertEquals(0, active.currentAccountDatabase.vaultDao().countBlobStore())
            assertNull(firstStore.loadProcedureRun(firstRun.scope, firstRun.packId, firstRun.itemId))
            assertEquals(3, otherDb.vaultDao().countBlobStore())
            assertEquals(secondRun, secondStore.loadProcedureRun(secondRun.scope, secondRun.packId, secondRun.itemId))
        } finally {
            sessions.switchProfile(initial.profileId)
        }
    }

    private fun snapshot(identity: SchoolAccountScope = scope) = ProcedureRunSnapshot(
        scope = identity,
        packId = "haut.procedures",
        itemId = "synthetic-reimbursement",
        packVersion = "2026.11.29",
        artifactSha256 = "a".repeat(64),
        answers = mapOf("reimbursement-kind" to "regular-referral"),
        completedStepIds = listOf("confirm-scope"),
        scheduledSteps = mapOf("regular-referral" to ScheduledStep(now.plusSeconds(86_400L), Duration.ofMinutes(30))),
        completedMaterials = mapOf(0 to now),
        materialNotes = mapOf(1 to "合成材料备注"),
        createdAt = now,
        updatedAt = now,
        revision = 1
    )

    private fun owner(snapshot: ProcedureRunSnapshot) = EntityRef(
        EntityType.PROCEDURE,
        VaultGuideProgressStore.ownerId("procedure", snapshot.scope, snapshot.packId, snapshot.itemId),
        snapshot.scope
    )

    private fun withoutMaterials(snapshot: ProcedureRunSnapshot) =
        snapshot.copy(completedMaterials = emptyMap(), materialNotes = emptyMap())
}
