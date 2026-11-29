package cn.edu.haut.campus.core.database

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
    private val currentSchema by lazy { ExportedRoomSchema(14) }
    private val migrations = listOf(
        MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9,
        MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14
    )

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
    fun reopenCurrentV14() = verifyOpen(currentSchema, interruptUpgrade = false)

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
                interruptAfterLastMigration(name, label)
                val rolledBack = SQLiteDatabase.openDatabase(
                    context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READONLY
                ).use { db -> readRoomMigrationSnapshot(schema) { db.rawQuery(it, null) } }
                before.assertUnchanged("$label 中断后", rolledBack)
            }

            val upgraded = readWithRoom(name)
            if (schema.version == currentSchema.version) {
                before.assertUnchanged(label, upgraded)
            } else {
                assertUpgrade(label, before, upgraded)
            }
            repeat(2) { attempt ->
                upgraded.assertUnchanged("$label 第 ${attempt + 1} 次重开", readWithRoom(name))
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    private fun interruptAfterLastMigration(name: String, label: String) {
        val failureMarker = IllegalStateException("R0-2 合成事务中断")
        val last = migrations.last()
        val interrupted = object : Migration(last.startVersion, last.endVersion) {
            override fun migrate(db: SupportSQLiteDatabase) {
                assertTrue("$label 迁移必须处于事务中", db.inTransaction())
                last.migrate(db)
                db.query(
                    "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name IN ('inbox_items', 'inbox_proposals')"
                ).use { cursor ->
                    check(cursor.moveToFirst())
                    assertEquals("$label 故障前已写入最后一段迁移", 2, cursor.getInt(0))
                }
                throw failureMarker
            }
        }
        val failure = runCatching {
            withRoom(name, migrations.dropLast(1) + interrupted) { it.version }
        }.exceptionOrNull()
        assertTrue(
            "$label 应由注入异常终止迁移，实际异常为 $failure",
            generateSequence(failure) { it.cause }.any { it === failureMarker }
        )
    }

    private fun readWithRoom(name: String): RoomMigrationSnapshot = withRoom(name, migrations) { db ->
        readRoomMigrationSnapshot(currentSchema) { db.query(it) }
    }

    private fun <T> withRoom(name: String, chain: List<Migration>, read: (SupportSQLiteDatabase) -> T): T {
        val database = Room.databaseBuilder(context, HautDatabase::class.java, name)
            .addMigrations(*chain.toTypedArray())
            .build()
        try {
            return read(database.openHelper.writableDatabase)
        } finally {
            database.close()
        }
    }

    private fun assertUpgrade(label: String, before: RoomMigrationSnapshot, upgraded: RoomMigrationSnapshot) {
        val start = before.version
        assertTrue("$label 全部旧表保留", upgraded.tables.keys.containsAll(before.tables.keys))
        val generatedTokens = if (start < 10) validateNewMutationTokens(label, upgraded) else emptyMap()
        val expected = upgraded.tables.keys.associateWith { table ->
            before.tables[table].orEmpty().map { row ->
                when (table) {
                    "library_booking_plans" -> expectedBooking(start, row)
                    "occurrence_overrides" -> expectedOverride(start, row, generatedTokens)
                    "exam_schedules" -> if (start < 9) row + ("originTermId" to null) else row
                    "period_times" -> if (start < 11) row + legacyPeriodDefaults else row
                    else -> row
                }
            }
        }
        assertRoomTableSummaries(label, expected, upgraded.tables)
        assertEquals("$label 自增序列", before.sequences, upgraded.sequences)
        val expectedHits: Map<Int, List<RoomMigrationRow>> =
            if (start < 12) mapOf(1 to emptyList(), 2 to emptyList()) else before.ftsHits
        assertEquals("$label FTS 命中", expectedHits, upgraded.ftsHits)
    }

    private fun expectedBooking(start: Int, row: RoomMigrationRow): RoomMigrationRow {
        if (start >= 8) return row
        val cloud = row["executionMode"] == "CLOUD_HOSTED"
        // v6 有两个不同的合成云身份，v7 只有一个去空白后的身份。
        val unownedArmedPlan = start == 6 && cloud && row["status"] == "ARMED"
        return row + mapOf(
            "repeatDays" to row.getOrDefault("repeatDays", 1L),
            "remainingDays" to when {
                unownedArmedPlan || (start == 6 && row["status"] == "CONFIRMED") -> 0L
                else -> row.getOrDefault("remainingDays", 1L)
            },
            "status" to if (unownedArmedPlan) "NEEDS_RECONFIRMATION" else row.getValue("status"),
            "ownerCloudUserId" to if (start == 7 && cloud) "合成云身份" else null,
            "ownerStudentId" to "合成学号"
        )
    }

    private fun expectedOverride(
        start: Int,
        row: RoomMigrationRow,
        generatedTokens: Map<Any?, String>
    ): RoomMigrationRow {
        if (start >= 10) return row
        val moveColumns = if (start < 9) mapOf("moveId" to null, "moveRole" to null) else emptyMap()
        return row + moveColumns + ("mutationToken" to generatedTokens.getValue(row.getValue("id")))
    }

    private fun validateNewMutationTokens(label: String, upgraded: RoomMigrationSnapshot): Map<Any?, String> {
        val rows = upgraded.tables.getValue("occurrence_overrides")
        val uuidShape = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
        val tokens = rows.associate { row ->
            val value = row["mutationToken"]
            assertTrue("$label 每条旧调课记录必须获得 UUID 形态的令牌", value is String && uuidShape.matches(value))
            row.getValue("id") to value as String
        }
        assertEquals("$label 每条调课记录的令牌必须互异", rows.size, tokens.values.toSet().size)
        return tokens
    }

    private val legacyPeriodDefaults = mapOf(
        "schemeId" to null, "termId" to null, "validStartDateIso" to null, "validEndDateIso" to null,
        "userModified" to 0L, "updatedAtEpochMillis" to 0L
    )
}
