package cn.edu.haut.campus.core.database

import android.database.Cursor
import org.junit.Assert.assertEquals
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.security.MessageDigest
import java.util.HexFormat

internal typealias RoomMigrationRow = Map<String, Any?>

internal data class RoomMigrationSnapshot(
    val version: Int,
    val identity: String,
    val schemaObjects: List<RoomMigrationRow>,
    val sequences: List<RoomMigrationRow>,
    val ftsHits: Map<Int, List<RoomMigrationRow>>,
    val tables: Map<String, List<RoomMigrationRow>>
) {
    fun assertUnchanged(label: String, actual: RoomMigrationSnapshot) {
        assertEquals("$label 数据库版本", version, actual.version)
        assertEquals("$label Room 身份", identity, actual.identity)
        assertEquals("$label SQLite 表、索引与触发器", schemaObjects, actual.schemaObjects)
        assertEquals("$label 自增序列", sequences, actual.sequences)
        assertEquals("$label FTS 命中", ftsHits, actual.ftsHits)
        assertRoomTableSummaries(label, tables, actual.tables)
    }
}

internal fun readRoomMigrationSnapshot(
    schema: ExportedRoomSchema,
    query: (String) -> Cursor
): RoomMigrationSnapshot {
    val label = "v${schema.version}"
    val version = query("PRAGMA user_version").use { cursor ->
        check(cursor.moveToFirst())
        cursor.getInt(0)
    }
    assertEquals("$label 数据库版本", schema.version, version)
    val identity = query("SELECT identity_hash FROM room_master_table WHERE id = 42").use { cursor ->
        check(cursor.moveToFirst()) { "$label 缺少 Room 身份记录" }
        cursor.getString(0)
    }
    assertEquals("$label Room 身份", schema.identityHash, identity)
    val objects = query("SELECT type, name, tbl_name, sql FROM sqlite_master ORDER BY type, name")
        .use { it.rows() }
    val tableNames = objects.filter { it["type"] == "table" }.map { it.getValue("name") as String }
    val ftsShadowTables = schema.entities.filter { it.has("ftsOptions") }.flatMap { entity ->
        val table = entity.getString("tableName")
        listOf("content", "segments", "segdir", "docsize", "stat").map { "${table}_$it" }
    }
    val metadataTables = setOf("room_master_table", "android_metadata") + ftsShadowTables
    val roomTables = tableNames.filterNot { it.startsWith("sqlite_") || it in metadataTables }.toSet()
    val tables = schema.entities.associateBy { it.getString("tableName") }
    assertEquals("$label 全部业务表", tables.keys, roomTables)

    val rows = tables.mapValues { (table, entity) ->
        val fts = entity.has("ftsOptions")
        val fields = entity.getJSONArray("fields").jsonObjects().map { it.getString("columnName") }.toSet()
        val expectedColumns = if (fts) fields + "rowid" else fields
        val key = entity.getJSONObject("primaryKey").getJSONArray("columnNames")
        val orderBy = List(key.length()) { "\"${key.getString(it)}\"" }.joinToString()
        val columns = if (fts) "rowid, *" else "*"
        query("SELECT $columns FROM \"$table\" ORDER BY $orderBy").use { cursor ->
            assertEquals("$label $table 的列", expectedColumns, cursor.columnNames.toSet())
            cursor.rows()
        }
    }
    val sequences = if ("sqlite_sequence" in tableNames) {
        query("SELECT name, seq FROM sqlite_sequence ORDER BY name").use { it.rows() }
    } else {
        emptyList()
    }
    val hits = if ("search_fts" in tables) {
        (1..2).associateWith { sample ->
            val term = roomMigrationSearchTerm(sample)
            query("SELECT rowid FROM search_fts WHERE search_fts MATCH '$term' ORDER BY rowid")
                .use { it.rows() }
        }
    } else {
        emptyMap()
    }
    return RoomMigrationSnapshot(version, identity, objects, sequences, hits, rows)
}

private fun Cursor.rows(): List<RoomMigrationRow> {
    val columns = columnNames
    return buildList {
        while (moveToNext()) {
            add(columns.withIndex().associate { (index, column) ->
                column to when (getType(index)) {
                    Cursor.FIELD_TYPE_NULL -> null
                    Cursor.FIELD_TYPE_INTEGER -> getLong(index)
                    Cursor.FIELD_TYPE_FLOAT -> getDouble(index)
                    Cursor.FIELD_TYPE_STRING -> getString(index)
                    Cursor.FIELD_TYPE_BLOB -> getBlob(index)
                    else -> error("未知 SQLite 字段类型 $column")
                }
            })
        }
    }
}

internal fun assertRoomTableSummaries(
    label: String,
    expected: Map<String, List<RoomMigrationRow>>,
    actual: Map<String, List<RoomMigrationRow>>
) {
    assertEquals("$label 摘要的表集合", expected.keys, actual.keys)
    for ((table, rows) in expected) {
        assertEquals("$label $table 的行数和内容摘要", rows.summary(), actual.getValue(table).summary())
    }
}

private data class RoomTableSummary(val rowCount: Int, val sha256: String)

/** 按主键顺序取行，按字段名规范化并保留 SQLite 类型、空值和二进制内容。 */
private fun List<RoomMigrationRow>.summary(): RoomTableSummary {
    val bytes = ByteArrayOutputStream()
    DataOutputStream(bytes).use { out ->
        for (row in this) {
            out.writeInt(row.size)
            for ((column, value) in row.toSortedMap()) {
                out.writeUTF(column)
                when (value) {
                    null -> out.writeByte(Cursor.FIELD_TYPE_NULL)
                    is Long -> {
                        out.writeByte(Cursor.FIELD_TYPE_INTEGER)
                        out.writeLong(value)
                    }
                    is Double -> {
                        out.writeByte(Cursor.FIELD_TYPE_FLOAT)
                        out.writeDouble(value)
                    }
                    is String -> {
                        out.writeByte(Cursor.FIELD_TYPE_STRING)
                        out.writeSized(value.toByteArray(Charsets.UTF_8))
                    }
                    is ByteArray -> {
                        out.writeByte(Cursor.FIELD_TYPE_BLOB)
                        out.writeSized(value)
                    }
                    else -> error("无法摘要 $column")
                }
            }
        }
    }
    val sha = MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray())
    return RoomTableSummary(size, HexFormat.of().formatHex(sha))
}

private fun DataOutputStream.writeSized(bytes: ByteArray) {
    writeInt(bytes.size)
    write(bytes)
}
