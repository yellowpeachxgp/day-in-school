package cn.edu.haut.campus.core.database

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

/** R0-2：分别打开每个实际发布结构的合成旧库，使用 Room 与 SQLite 的真实迁移事务。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class UniversalDatabaseMigrationChainTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val driver by lazy { RoomMigrationTestDriver(context) }
    private val currentSchema get() = driver.currentSchema

    @Test
    fun upgradeFromV4() = verifyUpgrade(4)

    @Test
    fun upgradeFromV5() = verifyUpgrade(5)

    @Test
    fun upgradeFromV6() = verifyUpgrade(6)

    @Test
    fun upgradeFromReleasedV6() {
        // 来自 v0.14.0（4c49b6d6e8469e0c0bf11eed40aada72229920b3）的 Room 原样导出。
        val schema = ExportedRoomSchema(6, "/room-migrations/v0.14.0/HautDatabase/6.json")
        assertEquals("v0.14.0 的 v6 Room 身份", "e43c5b3c29015be5d49f6208930d0c0e", schema.identityHash)
        val planFields = schema.entities.single { it.getString("tableName") == "library_booking_plans" }
            .getJSONArray("fields").jsonObjects().map { it.getString("columnName") }
        assertTrue("发版 v6 原有连抢天数列", planFields.containsAll(listOf("repeatDays", "remainingDays")))
        verifyUpgrade(schema)
    }

    @Test
    fun upgradeFromV7() = verifyUpgrade(7)

    @Test
    fun upgradeFromV8() = verifyUpgrade(8)

    @Test
    fun upgradeFromV9() = verifyUpgrade(9)

    @Test
    fun upgradeFromV10() = verifyUpgrade(10)

    @Test
    fun upgradeFromV11() = verifyUpgrade(11)

    @Test
    fun upgradeFromV12() = verifyUpgrade(12)

    @Test
    fun upgradeFromV13() = verifyUpgrade(13)

    @Test
    fun upgradeFromV14() = verifyUpgrade(14)

    @Test
    fun reopenCurrentV15() = verifyOpen(currentSchema, interruptUpgrade = false)

    private fun verifyUpgrade(start: Int) = verifyUpgrade(ExportedRoomSchema(start))

    private fun verifyUpgrade(schema: ExportedRoomSchema) {
        verifyOpen(schema, interruptUpgrade = false)
        verifyOpen(schema, interruptUpgrade = true)
    }

    private fun verifyOpen(schema: ExportedRoomSchema, interruptUpgrade: Boolean) {
        val path = if (interruptUpgrade) "回滚恢复" else "首次打开"
        val source = "v${schema.version}-${schema.identityHash.take(8)}"
        val label = "$source → v${currentSchema.version} $path"
        val name = "migration-chain-$source-$interruptUpgrade.db"
        try {
            val before = schema.createDatabase(context, name) { db ->
                seedRoomMigrationSamples(db, schema)
                readRoomMigrationSnapshot(schema) { db.rawQuery(it, null) }
            }
            for ((table, rows) in before.tables) {
                val seededCount = if (table == "library_booking_plans") 3 else 2
                assertEquals("$label $table 旧库代表行", seededCount, rows.size)
            }
            for ((sample, hits) in before.ftsHits) {
                assertEquals("$label 旧库 FTS 夹具已索引", listOf(mapOf("rowid" to 100L + sample)), hits)
            }

            if (interruptUpgrade) {
                if (schema.version == 14) {
                    driver.interruptAfter(name, label, MIGRATION_14_15, setOf("installed_content_packs"))
                } else {
                    driver.interruptAfter(name, label, MIGRATION_13_14, setOf("inbox_items", "inbox_proposals"))
                }
                before.assertUnchanged("$label 中断后", driver.snapshotOriginal(name, schema))
            }

            val upgraded = driver.snapshotCurrent(name)
            if (schema.version == currentSchema.version) {
                before.assertUnchanged(label, upgraded)
            } else {
                assertRoomMigrationUpgrade(label, before, upgraded)
                assertTrue("$label 新安装登记应为空", upgraded.tables.getValue("installed_content_packs").isEmpty())
            }
            repeat(2) { attempt ->
                upgraded.assertUnchanged("$label 第 ${attempt + 1} 次重开", driver.snapshotCurrent(name))
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
