package cn.edu.haut.campus.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue

internal class RoomMigrationTestDriver(private val context: Context) {
    val currentSchema by lazy { ExportedRoomSchema(15) }
    // 使用 AccountDatabaseFactory 注册的 v4 起完整生产链，故障路径只包装目标段。
    private val migrations = listOf(
        MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9,
        MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15
    )

    fun snapshotCurrent(name: String): RoomMigrationSnapshot = withRoom(name, migrations) { db ->
        readRoomMigrationSnapshot(currentSchema) { db.query(it) }
    }

    fun snapshotOriginal(name: String, schema: ExportedRoomSchema): RoomMigrationSnapshot =
        SQLiteDatabase.openDatabase(
            context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READONLY
        ).use { db -> readRoomMigrationSnapshot(schema) { db.rawQuery(it, null) } }

    fun interruptAfter(
        name: String,
        label: String,
        target: Migration,
        newTables: Set<String>
    ) {
        check(target in migrations) { "$label 缺少目标迁移段" }
        val marker = IllegalStateException("$label 合成事务中断")
        val interrupted = object : Migration(target.startVersion, target.endVersion) {
            override fun migrate(db: SupportSQLiteDatabase) {
                assertTrue("$label 已进入目标迁移事务", db.inTransaction())
                assertEquals("$label 目标段写入前的新表", emptySet<String>(), tableNames(db).intersect(newTables))
                target.migrate(db)
                assertEquals("$label 故障前已写入目标段全部新表", newTables, tableNames(db).intersect(newTables))
                assertTrue("$label 注入时当前事务仍在运行", db.inTransaction())
                throw marker
            }
        }
        val chain = migrations.map { step -> if (step === target) interrupted else step }
        val failure = runCatching { withRoom(name, chain) { it.version } }.exceptionOrNull()
        assertTrue(
            "$label 必须由目标段的注入异常终止，实际异常为 $failure",
            generateSequence(failure) { it.cause }.any { it === marker }
        )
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

    private fun tableNames(db: SupportSQLiteDatabase): Set<String> =
        db.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
            buildSet {
                while (cursor.moveToNext()) add(cursor.getString(0))
            }
        }
}
