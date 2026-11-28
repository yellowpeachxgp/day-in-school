package cn.edu.haut.campus.feature.selectionsandbox

import androidx.room.Room
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.vault.VaultBlobStore
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** PR#169 独立审阅探针：版本化 blob head 不得依赖物理 rowid/备份恢复顺序。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class VaultSelectionScenarioVersionProbeTest {
    private lateinit var database: HautDatabase
    private val scope = SchoolAccountScope(SchoolId("probe-school"), AccountId("probe-acct"), ProfileId("probe-prof"))
    private val now = Instant.parse("2026-03-01T08:00:00Z")

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), HautDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun logicalNewestDocumentMustSurviveOutOfOrderPhysicalRestoreRows() = runBlocking {
        val blobStore = VaultBlobStore(database = database, clock = { now })
        var nonce = 0
        val documents = VersionedSelectionScenarioDocumentStore(
            database = database,
            blobStore = blobStore,
            scope = scope,
            clock = { now },
            nonceGenerator = { "probe-nonce-" + (nonce++) }
        )

        // 备份按 blobId 主键排序导出/恢复后，物理插入顺序可能不同于原始写入顺序。
        // 这里直接模拟“新版本 rowid 在前、旧版本 rowid 在后”的最坏恢复顺序。
        documents.writeDocument("scenario-a", documentRevision(2))
        documents.writeDocument("scenario-a", documentRevision(1))

        assertEquals(
            "head 必须按逻辑版本选择，不能因物理 rowid/restore 顺序回退到旧文档",
            2L,
            documents.readDocument("scenario-a")?.nullableLong("revision")
        )
    }

    private fun documentRevision(revision: Long) = jsonObjectOf(
        "format" to JsonValue.Str("review-probe-document/v1"),
        "id" to JsonValue.Str("scenario-a"),
        "revision" to JsonValue.Num(revision.toString())
    )
}
