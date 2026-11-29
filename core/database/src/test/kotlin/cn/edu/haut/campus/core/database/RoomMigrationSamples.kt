package cn.edu.haut.campus.core.database

import android.database.sqlite.SQLiteDatabase
import org.json.JSONObject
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
