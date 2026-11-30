package cn.edu.haut.campus.core.database

import android.database.sqlite.SQLiteDatabase
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import java.security.MessageDigest
import java.util.HexFormat

internal fun seedRoomMigrationSamples(db: SQLiteDatabase, schema: ExportedRoomSchema) {
    for (entity in schema.entities) {
        // 外部内容 FTS 由 search_docs 的历史触发器维护。
        if (entity.has("ftsOptions")) continue

        val table = entity.getString("tableName")
        val fields = entity.getJSONArray("fields").jsonObjects()
        val columns = fields.map { it.getString("columnName") }
        val placeholders = columns.joinToString { "?" }
        val sql = "INSERT INTO \"$table\" (${columns.joinToString { "\"$it\"" }}) VALUES ($placeholders)"
        val sampleCount = if (table == "library_booking_plans") 3 else 2
        for (sample in 1..sampleCount) {
            val values = sampleValues(table, columns, schema.version, sample)
            check(columns.containsAll(values.keys)) { "v${schema.version} 的 $table 夹具列与导出不符" }
            val args = fields.map { field ->
                val column = field.getString("columnName")
                if (column in values) values[column] else defaultSample(table, field, sample)
            }
            db.execSQL(sql, args.toTypedArray())
        }
    }
}

private fun defaultSample(table: String, field: JSONObject, sample: Int): Any? {
    if (!field.getBoolean("notNull") && sample == 2) return null
    val column = field.getString("columnName")
    return when (field.getString("affinity")) {
        "INTEGER" -> if (sample == 1) 4_294_967_311L else 0L
        "REAL" -> if (sample == 1) -19.125 else 8.625
        "TEXT" -> if (column.endsWith("Json")) "[]" else sampleText(table, column, sample)
        else -> error("缺少 $table.$column 的夹具值")
    }
}

private fun sampleValues(table: String, columns: List<String>, version: Int, sample: Int): Map<String, Any?> = when (table) {
    "student_profile" -> mapOf("schoolId" to if (sample == 1) " 合成学号 " else "合成学号")
    "terms" -> mapOf("academicYear" to "2025-2026", "startDateIso" to "2025-09-01", "termNumber" to sample.toLong())
    "courses" -> mapOf("name" to "合成课程 $sample", "teacher" to if (sample == 1) "" else null)
    "course_schedule_rules" -> mapOf(
        "courseId" to sampleText("courses", "id", sample),
        "termId" to sampleText("terms", "id", sample),
        "weekdayIso" to sample.toLong(), "startPeriod" to 1L, "endPeriod" to 2L, "weeksCsv" to "1,2,4"
    )
    "unscheduled_academic_courses" -> mapOf(
        "termId" to sampleText("terms", "id", sample), "name" to "合成未排课程 $sample", "rawWeeks" to "3-5"
    )
    "cloud_identity_binding" -> mapOf(
        "cloudUserId" to if (version == 6) " 合成云身份-$sample " else " 合成云身份 "
    )
    "library_booking_plans" -> bookingValues(version, sample, hasRepeatColumns = "repeatDays" in columns)
    "occurrence_overrides" -> buildMap {
        put("termId", sampleText("terms", "id", 1))
        put("courseId", sampleText("courses", "id", 1))
        put("dateIso", "2025-09-0${sample + 1}")
        put("canceled", if (sample == 1) 1L else 0L)
        if (version >= 9) {
            put("moveId", "合成调课")
            put("moveRole", if (sample == 1) "SOURCE" else "TARGET")
        }
        if (version >= 10) put("mutationToken", "00000000-0000-0000-0000-00000000000$sample")
    }
    "exam_schedules" -> buildMap {
        put("termId", sampleText("terms", "id", sample))
        put("examDateIso", "2025-10-1$sample")
        put("rawTimeText", "09:00-11:00")
        if (version >= 9) put("originTermId", sampleText("terms", "id", 1))
    }
    "exam_term_repair_audits" -> mapOf(
        "examRowId" to sampleText("exam_schedules", "id", sample),
        "previousTermId" to sampleText("terms", "id", 1),
        "newTermId" to sampleText("terms", "id", sample)
    )
    "period_times" -> buildMap {
        put("periodNo", sample.toLong())
        put("startLocalTimeIso", "0${7 + sample}:00")
        put("endLocalTimeIso", "0${7 + sample}:45")
        if (version >= 11) {
            put("schemeId", sampleText("period_time_schemes", "id", sample))
            put("userModified", 1L)
        }
    }
    "personal_events" -> mapOf("title" to "合成日程 $sample", "startAtEpochMs" to 1_757_000_000_000L + sample)
    "domain_outbox" -> mapOf("eventId" to "fixture-event-$sample", "schemaVersion" to 1L)
    "entity_journal" -> mapOf("eventId" to "fixture-event-$sample", "entityId" to sampleText("personal_events", "id", sample))
    "search_docs" -> mapOf(
        "rowid" to 100L + sample,
        "entityId" to sampleText("personal_events", "id", sample),
        "title" to "合成日程 $sample",
        "tokenStream" to roomMigrationSearchTerm(sample)
    )
    "blob_store" -> {
        val bytes = if (sample == 1) byteArrayOf(0, 1, -1, 10, 0) else byteArrayOf(-128, 7, 0)
        mapOf(
            "content" to bytes, "byteCount" to bytes.size.toLong(), "mimeType" to "application/octet-stream",
            "sha256" to HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))
        )
    }
    "automation_runs", "automation_dedupe", "automation_action_checkpoints" -> mapOf(
        "ruleId" to sampleText("automation_rules", "id", sample),
        "runId" to "fixture-run-$sample", "dedupeKey" to "fixture-run-dedupe-$sample"
    )
    "inbox_proposals" -> mapOf("inboxItemId" to sampleText("inbox_items", "id", sample))
    "installed_content_packs" -> {
        val bytes = byteArrayOf(0, 9, -1, 24)
        mapOf(
            "artifact" to if (sample == 1) bytes else null,
            "artifactSize" to bytes.size.toLong(),
            "artifactSha256" to HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes)),
            "retired" to if (sample == 1) 0L else 1L
        )
    }
    else -> emptyMap()
}

private fun bookingValues(version: Int, sample: Int, hasRepeatColumns: Boolean): Map<String, Any?> = buildMap {
    val local = sample == 3
    val status = when (sample) {
        1 -> "ARMED"
        2 -> "CONFIRMED"
        else -> "FINAL_CHECK_OK"
    }
    put("executionMode", if (local) "LOCAL_DEVICE" else "CLOUD_HOSTED")
    put("status", status)
    put("targetLocalDate", "2025-09-0${sample + 1}")
    put("targetLocalTime", "08:15:00")
    put("timezoneId", "Asia/Shanghai")
    put("preferredSeatLabel", "合成座位 $sample")
    put("cloudJobId", if (local) null else "fixture-job-$sample")
    put("externalBookingId", if (sample == 2) "fixture-booking-confirmed" else null)
    if (hasRepeatColumns) {
        // 发版 v6 已持久化连抢天数。特意保留一笔已结束但尚有余量的旧记录。
        put("repeatDays", if (version == 6) 2L + sample else 3L)
        val remainingDays = when {
            sample != 2 -> 2L
            version == 6 -> 1L
            else -> 0L
        }
        put("remainingDays", remainingDays)
    }
    if (version >= 8) {
        put("ownerCloudUserId", if (local) null else "合成已保存云身份")
        put("ownerStudentId", "合成已保存学号")
    }
}

private fun sampleText(table: String, column: String, sample: Int) = "合成｜$table-$column-$sample"

internal fun roomMigrationSearchTerm(sample: Int) = "rzerofts$sample"

internal fun assertRoomMigrationUpgrade(
    label: String,
    before: RoomMigrationSnapshot,
    upgraded: RoomMigrationSnapshot
) {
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
