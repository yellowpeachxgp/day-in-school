package cn.edu.haut.campus.core.database

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.sqlite.db.SupportSQLiteDatabase
import cn.edu.haut.campus.core.model.AttemptType
import cn.edu.haut.campus.core.model.CalendarOverrideType
import cn.edu.haut.campus.core.model.CampusCategory
import cn.edu.haut.campus.core.model.CourseCategory
import cn.edu.haut.campus.core.model.CourseSource
import cn.edu.haut.campus.core.model.FocusCompletionSource
import cn.edu.haut.campus.core.model.FocusSessionStatus
import cn.edu.haut.campus.core.model.ReminderAccuracyMode
import cn.edu.haut.campus.core.model.ReminderEventType
import cn.edu.haut.campus.core.model.ReminderKind
import cn.edu.haut.campus.core.model.ReminderSchedulerState
import cn.edu.haut.campus.core.model.ReminderTaskStatus
import cn.edu.haut.campus.core.model.WidgetThemeStyle
import cn.edu.haut.campus.core.model.WidgetType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import java.security.MessageDigest
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.HexFormat

internal const val V02023_RELEASE_TAG = "v0.20.23"
internal const val V02023_RELEASE_COMMIT = "0ca750f3"
internal const val V02023_HAUT_DB_IDENTITY_HASH = "8bb6e8b2b0ed90e63f5908e60c53577c"
internal const val V02023_HAUT_DB_SCHEMA_SHA256 =
    "ad4473859ae2f4ff676470941ccfafcff6d2b76265253c557a4f967557cff3ee"
internal const val V02023_REGISTRY_IDENTITY_HASH = "612e2995effe83f75dc15d51514be573"
internal const val V02023_REGISTRY_SCHEMA_SHA256 =
    "61b758038e8cbba3d5762946dc31f6d4520e3a4f18dee887050d4b25485128c5"

internal const val V02023_HAUT_SCHEMA_RESOURCE = "/room-migrations/v0.20.23/HautDatabase/10.json"
internal const val V02023_REGISTRY_SCHEMA_RESOURCE = "/room-migrations/v0.20.23/GlobalProfileRegistry/1.json"

internal val V10_TO_V15_NEW_TABLES = setOf(
    "period_time_schemes",
    "personal_events",
    "entity_journal",
    "domain_outbox",
    "search_docs",
    "search_fts",
    "blob_store",
    "automation_rules",
    "automation_runs",
    "automation_dedupe",
    "automation_action_checkpoints",
    "inbox_items",
    "inbox_proposals",
    "installed_content_packs"
)

internal val V11_PERIOD_TIMES_ADDED_COLUMNS = setOf(
    "schemeId",
    "termId",
    "validStartDateIso",
    "validEndDateIso",
    "userModified",
    "updatedAtEpochMillis"
)

internal fun sha256Hex(bytes: ByteArray): String =
    HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes))

internal fun v02023LegacyProfile(id: String = "v02023-legacy-profile"): AccountProfileEntity =
    AccountProfileEntity(
        id = id,
        accountId = "v02023-legacy-account",
        schoolId = "haut",
        schoolName = "河南工业大学",
        province = "河南省",
        city = "郑州市",
        campusId = "lianhuajie",
        campusName = "莲花街校区",
        timeZoneId = "Asia/Shanghai",
        label = "原有身份",
        isLegacy = true,
        databaseName = LEGACY_DATABASE_NAME,
        preferencesName = LEGACY_PREFERENCES_NAME,
        createdAtEpochMs = 1_760_000_000_000L
    )

internal fun v02023IsolatedProfile(id: String): AccountProfileEntity {
    val storage = isolatedAccountStoragePartition(id)
    return AccountProfileEntity(
        id = id,
        accountId = "acct-$id",
        schoolId = "haut",
        schoolName = "河南工业大学",
        province = "河南省",
        city = "郑州市",
        campusId = "lianhuajie",
        campusName = "莲花街校区",
        timeZoneId = "Asia/Shanghai",
        label = "合成多账号身份",
        isLegacy = false,
        databaseName = storage.databaseName,
        preferencesName = storage.preferencesName,
        createdAtEpochMs = 1_760_000_100_000L
    )
}

/**
 * 在 v0.20.23（Room v10）原样 schema 库中填充覆盖全部 28 张表的保真合成业务数据。
 * 所有数据均为脱敏合成夹具，严格覆盖课表/调课/待排课、成绩/绩点、考试/审计、账号/档案、
 * 提醒、学校默认与用户自定义节次、小组件配置、导入审计、楼宇、寝室水电、专注、抢座、快递与插件。
 */
internal fun seedV02023FullFidelityDatabase(
    db: SQLiteDatabase,
    schema: ExportedRoomSchema
): Map<String, Int> {
    assertEquals("仅支持在 Room v10 上灌入 v0.20.23 保真夹具", 10, schema.version)
    val insertedCounts = linkedMapOf<String, Int>()
    fun insertRow(table: String, build: ContentValues.() -> Unit) {
        val values = ContentValues().apply(build)
        assertTrue("向 $table 插入保真行失败", db.insertOrThrow(table, null, values) != -1L)
        insertedCounts[table] = (insertedCounts[table] ?: 0) + 1
    }

    // 1. 账号/学生档案
    insertRow("student_profile") {
        put("id", "stu_v02023_primary")
        put("schoolId", "20240001001")
        put("displayName", "合成同学")
        put("major", "计算机科学与技术")
        put("enrollmentYear", 2024)
    }

    // 2. 学期
    insertRow("terms") {
        put("id", "2026-2027-1")
        put("academicYear", "2026-2027")
        put("termNumber", 1)
        put("startDateIso", "2026-08-31")
        put("weekStartDayIso", 1)
        put("weekCount", 20)
        put("timeTableId", "haut_lianhuajie_default")
        put("current", 1)
    }
    insertRow("terms") {
        put("id", "2025-2026-2")
        put("academicYear", "2025-2026")
        put("termNumber", 2)
        put("startDateIso", "2026-03-02")
        put("weekStartDayIso", 1)
        put("weekCount", 20)
        put("timeTableId", "haut_lianhuajie_default")
        put("current", 0)
    }

    // 3. 节次（含默认节次、晚间节次及用户自定义调整过的第 3 节）
    insertRow("period_times") {
        put("id", "pt_lhj_1")
        put("timeTableId", "haut_lianhuajie_default")
        put("periodNo", 1)
        put("startLocalTimeIso", "08:30")
        put("endLocalTimeIso", "09:15")
        put("sectionLabel", "上午")
    }
    insertRow("period_times") {
        put("id", "pt_lhj_2")
        put("timeTableId", "haut_lianhuajie_default")
        put("periodNo", 2)
        put("startLocalTimeIso", "09:20")
        put("endLocalTimeIso", "10:05")
        put("sectionLabel", "上午")
    }
    insertRow("period_times") {
        put("id", "pt_lhj_3_custom")
        put("timeTableId", "haut_lianhuajie_default")
        put("periodNo", 3)
        put("startLocalTimeIso", "10:25")
        put("endLocalTimeIso", "11:10")
        put("sectionLabel", "上午自定义")
    }
    insertRow("period_times") {
        put("id", "pt_lhj_11")
        put("timeTableId", "haut_lianhuajie_default")
        put("periodNo", 11)
        put("startLocalTimeIso", "20:50")
        put("endLocalTimeIso", "21:35")
        put("sectionLabel", "晚上")
    }

    // 4. 校历覆盖
    insertRow("calendar_overrides") {
        put("id", "cal_ov_holiday")
        put("termId", "2026-2027-1")
        put("dateIso", "2026-10-01")
        put("overrideType", CalendarOverrideType.HOLIDAY_NO_CLASS.name)
        putNull("followDateIso")
        putNull("customTeachingWeek")
        put("title", "国庆放假")
    }
    insertRow("calendar_overrides") {
        put("id", "cal_ov_makeup")
        put("termId", "2026-2027-1")
        put("dateIso", "2026-10-10")
        put("overrideType", CalendarOverrideType.MAKEUP_FOLLOW_DATE.name)
        put("followDateIso", "2026-10-06")
        put("customTeachingWeek", 6)
        put("title", "调休补课")
    }

    // 5. 课程
    insertRow("courses") {
        put("id", "course_algo")
        put("externalId", "jw:CS301")
        put("name", "数据结构与算法")
        put("teacher", "合成教师甲")
        put("colorArgb", 0xFF1D4ED8L)
        put("creditPlain", "4.0")
        put("source", CourseSource.OFFICIAL_JW.name)
        put("userModified", 0)
        put("lastSyncEpochMilli", 1_762_000_000_000L)
    }
    insertRow("courses") {
        put("id", "course_manual_seminar")
        putNull("externalId")
        put("name", "合成手工研讨课")
        put("teacher", "合成教师乙")
        put("colorArgb", 0xFF0F766EL)
        put("creditPlain", "1.5")
        put("source", CourseSource.MANUAL.name)
        put("userModified", 1)
        putNull("lastSyncEpochMilli")
    }

    // 6. 排课规则
    insertRow("course_schedule_rules") {
        put("id", "rule_algo_mon")
        put("courseId", "course_algo")
        put("termId", "2026-2027-1")
        put("weekdayIso", DayOfWeek.MONDAY.value)
        put("startPeriod", 1)
        put("endPeriod", 2)
        put("weeksCsv", "1,2,3,4,5,6,7,8,9,10,11,12,13,14,15,16")
        put("rawRoom", "1号楼 1305")
        put("buildingId", "b_teach1")
        putNull("customStartTimeIso")
        putNull("customEndTimeIso")
        put("userModified", 0)
    }
    insertRow("course_schedule_rules") {
        put("id", "rule_seminar_thu")
        put("courseId", "course_manual_seminar")
        put("termId", "2026-2027-1")
        put("weekdayIso", DayOfWeek.THURSDAY.value)
        put("startPeriod", 3)
        put("endPeriod", 4)
        put("weeksCsv", "2,4,6,8,10,12")
        put("rawRoom", "实验楼 B402")
        put("buildingId", "b_teach1")
        put("customStartTimeIso", "10:25")
        put("customEndTimeIso", "12:00")
        put("userModified", 1)
    }

    // 7. 单次覆盖/调课（覆盖普通停课、跨日调课 SOURCE/TARGET 与旧版无 moveId 行）
    insertRow("occurrence_overrides") {
        put("id", "ov_cancel_plain")
        put("termId", "2026-2027-1")
        put("courseRuleId", "rule_algo_mon")
        put("courseId", "course_algo")
        put("dateIso", "2026-09-14")
        putNull("startPeriod")
        putNull("endPeriod")
        putNull("startAtIso")
        putNull("endAtIso")
        putNull("room")
        putNull("buildingId")
        put("canceled", 1)
        put("reason", "临时停课")
        putNull("moveId")
        putNull("moveRole")
        put("mutationToken", "11111111-1111-4111-8111-111111111111")
    }
    insertRow("occurrence_overrides") {
        put("id", "ov_move_src")
        put("termId", "2026-2027-1")
        put("courseRuleId", "rule_algo_mon")
        put("courseId", "course_algo")
        put("dateIso", "2026-09-21")
        putNull("startPeriod")
        putNull("endPeriod")
        putNull("startAtIso")
        putNull("endAtIso")
        putNull("room")
        putNull("buildingId")
        put("canceled", 1)
        put("reason", "已调至 2026-09-23")
        put("moveId", "mv_v02023_01")
        put("moveRole", "SOURCE")
        put("mutationToken", "22222222-2222-4222-8222-222222222222")
    }
    insertRow("occurrence_overrides") {
        put("id", "ov_move_tgt")
        put("termId", "2026-2027-1")
        putNull("courseRuleId")
        put("courseId", "course_algo")
        put("dateIso", "2026-09-23")
        put("startPeriod", 3)
        put("endPeriod", 4)
        putNull("startAtIso")
        putNull("endAtIso")
        put("room", "1号楼 1408")
        put("buildingId", "b_teach1")
        put("canceled", 0)
        put("reason", "由 2026-09-21 调入")
        put("moveId", "mv_v02023_01")
        put("moveRole", "TARGET")
        put("mutationToken", "33333333-3333-4333-8333-333333333333")
    }
    insertRow("occurrence_overrides") {
        put("id", "ov_legacy_unlinked")
        put("termId", "2026-2027-1")
        putNull("courseRuleId")
        put("courseId", "course_manual_seminar")
        put("dateIso", "2026-09-25")
        put("startPeriod", 5)
        put("endPeriod", 6)
        put("startAtIso", "14:30")
        put("endAtIso", "16:05")
        put("room", "实验楼 B402")
        put("buildingId", "b_teach1")
        put("canceled", 0)
        put("reason", "历史调入课程")
        putNull("moveId")
        putNull("moveRole")
        put("mutationToken", "44444444-4444-4444-8444-444444444444")
    }

    // 8. 成绩
    insertRow("grade_attempts") {
        put("id", "grade_os_2025_2")
        put("termId", "2025-2026-2")
        put("academicYear", "2025-2026")
        put("termNumber", 2)
        put("courseKey", "CS202")
        put("name", "操作系统")
        put("category", CourseCategory.COMPULSORY.name)
        put("creditsPlain", "3.5")
        put("rawGrade", "91")
        put("numericScorePlain", "91.0")
        put("gradePointPlain", "4.1")
        put("attemptType", AttemptType.NORMAL.name)
        put("passed", 1)
        put("isCourseReplacement", 0)
        put("source", CourseSource.OFFICIAL_JW.name)
        put("syncedAtEpochMilli", 1_762_000_010_000L)
    }
    insertRow("grade_attempts") {
        put("id", "grade_elec_2025_2")
        put("termId", "2025-2026-2")
        put("academicYear", "2025-2026")
        put("termNumber", 2)
        put("courseKey", "GE108")
        put("name", "科学史通识")
        put("category", CourseCategory.PUBLIC_ELECTIVE.name)
        put("creditsPlain", "2.0")
        put("rawGrade", "良好")
        putNull("numericScorePlain")
        put("gradePointPlain", "3.5")
        put("attemptType", AttemptType.FIVE_LEVEL.name)
        put("passed", 1)
        put("isCourseReplacement", 0)
        put("source", CourseSource.OFFICIAL_JW.name)
        put("syncedAtEpochMilli", 1_762_000_010_000L)
    }

    // 9. 绩点规则
    insertRow("gpa_policies") {
        put("id", "policy_haut_default")
        put("source", "OFFICIAL_PUBLIC")
        put("appliesTo", "haut")
        put("policyVersion", "2026.1")
        put("includeRulesJson", """{"includePublicElective":true}""")
        put("scoreToPointRulesJson", """{"scale":"5.0"}""")
    }

    // 10. 校园楼宇
    insertRow("buildings") {
        put("id", "b_teach1")
        put("campusId", "lianhuajie")
        put("name", "1号教学楼")
        put("shortName", "1号楼")
        put("latitude", 34.8321)
        put("longitude", 113.5512)
        put("category", CampusCategory.TEACHING_BUILDING.name)
        put("entrancesCsv", "南门|东门")
        put("description", "合成教学楼描述")
        put("verifiedAtIso", "2026-09-01")
    }
    insertRow("buildings") {
        put("id", "b_library")
        put("campusId", "lianhuajie")
        put("name", "莲花街图书馆")
        put("shortName", "图书馆")
        put("latitude", 34.8335)
        put("longitude", 113.5528)
        put("category", CampusCategory.LIBRARY.name)
        put("entrancesCsv", "正门")
        put("description", "合成图书馆描述")
        put("verifiedAtIso", "2026-09-01")
    }

    // 11. 楼宇别名
    insertRow("building_aliases") {
        put("id", "alias_teach1")
        put("buildingId", "b_teach1")
        put("rawNameOrPattern", "1号楼")
        put("confidence", 0.98f)
        put("verified", 1)
    }
    insertRow("building_aliases") {
        put("id", "alias_lib")
        put("buildingId", "b_library")
        put("rawNameOrPattern", "中心图书馆")
        put("confidence", 0.95f)
        put("verified", 1)
    }

    // 12. 桌面小组件配置
    insertRow("widget_instance_configs") {
        put("appWidgetId", 101)
        put("widgetType", WidgetType.TODAY_4X2.name)
        put("termId", "2026-2027-1")
        put("themeStyle", WidgetThemeStyle.DYNAMIC_SYSTEM.name)
        put("compact", 1)
        put("showTeacher", 1)
        put("showRoom", 1)
        put("privacyMode", 0)
    }
    insertRow("widget_instance_configs") {
        put("appWidgetId", 102)
        put("widgetType", WidgetType.NEXT_CLASS_2X2.name)
        putNull("termId")
        put("themeStyle", WidgetThemeStyle.WARM_PEACH.name)
        put("compact", 0)
        put("showTeacher", 0)
        put("showRoom", 1)
        put("privacyMode", 1)
    }

    // 13. 导入审计
    insertRow("import_audits") {
        put("id", "audit_jw_2026_1")
        put("termId", "2026-2027-1")
        put("importSource", CourseSource.OFFICIAL_JW.name)
        put("importedAtEpochMilli", 1_762_000_020_000L)
        put("rowCount", 12)
        put("conflictCount", 0)
        put("outcome", "SUCCESS")
    }

    // 14. 考试安排
    insertRow("exam_schedules") {
        put("id", "exam_algo_final")
        put("termId", "2026-2027-1")
        put("courseCode", "CS301")
        put("courseName", "数据结构与算法")
        put("examBatchName", "期末集中考试")
        put("examStageLabel", "期末")
        put("examFormat", "闭卷")
        put("rawTimeText", "2027-01-12 09:00-11:00")
        put("examDateIso", "2027-01-12")
        put("startTimeIso", "09:00")
        put("endTimeIso", "11:00")
        put("rawRoom", "1号楼 1305")
        put("seatNumber", "18")
        put("campusName", "莲花街校区")
        put("isRetake", 0)
        put("syncedAtEpochMilli", 1_762_000_030_000L)
        put("originTermId", "2026-2027-1")
    }
    insertRow("exam_schedules") {
        put("id", "exam_legacy_unproven")
        put("termId", "2025-2026-2")
        put("courseCode", "CS202")
        put("courseName", "操作系统")
        put("examBatchName", "期末集中考试")
        put("examStageLabel", "期末")
        put("examFormat", "闭卷")
        put("rawTimeText", "时间待定")
        putNull("examDateIso")
        putNull("startTimeIso")
        putNull("endTimeIso")
        put("rawRoom", "待定考场")
        putNull("seatNumber")
        put("campusName", "莲花街校区")
        put("isRetake", 0)
        put("syncedAtEpochMilli", 1_750_000_000_000L)
        putNull("originTermId")
    }

    // 15. 考试学期修复审计
    insertRow("exam_term_repair_audits") {
        put("id", "v2:exam_legacy_unproven")
        put("examRowId", "exam_legacy_unproven")
        put("previousTermId", "2025-2026-2")
        putNull("newTermId")
        put("evidenceRef", "legacy_missing_origin_term")
        put("ruleVersion", "v2")
        put("disposition", ExamTermRepairAuditEntity.DISPOSITION_REVIEW_REQUIRED)
        put("repairedAtEpochMilli", 1_762_000_040_000L)
    }

    // 16. 提醒任务
    insertRow("reminder_tasks") {
        put("id", "rem_class_01")
        put("taskKey", "CLASS:course_algo:2026-09-07:CLASS_BEFORE")
        put("eventKey", "CLASS:course_algo:2026-09-07")
        put("eventType", ReminderEventType.CLASS.name)
        put("reminderKind", ReminderKind.CLASS_BEFORE.code)
        put("eventRevision", "rev-class-1")
        put("policyRevision", "pol-v1")
        put("eventStartAtEpochMs", 1_788_741_000_000L)
        put("originalScheduledAtEpochMs", 1_788_739_800_000L)
        put("scheduledAtEpochMs", 1_788_739_800_000L)
        put("status", ReminderTaskStatus.PENDING.name)
        put("schedulerState", ReminderSchedulerState.SCHEDULED.name)
        put("generation", 1)
        put("snoozeCount", 0)
        put("maxSnoozes", 2)
        putNull("claimedAtEpochMs")
        putNull("deliveredAtEpochMs")
        putNull("lastActionAtEpochMs")
        put("scheduleMode", ReminderAccuracyMode.EXACT.name)
        putNull("lastErrorCode")
        put("createdAtEpochMs", 1_762_000_050_000L)
        put("updatedAtEpochMs", 1_762_000_050_000L)
    }
    insertRow("reminder_tasks") {
        put("id", "rem_exam_01")
        put("taskKey", "EXAM:exam_algo_final:EXAM_DAY_BEFORE")
        put("eventKey", "EXAM:exam_algo_final")
        put("eventType", ReminderEventType.EXAM.name)
        put("reminderKind", ReminderKind.EXAM_DAY_BEFORE.code)
        put("eventRevision", "rev-exam-1")
        put("policyRevision", "pol-v1")
        put("eventStartAtEpochMs", 1_799_715_600_000L)
        put("originalScheduledAtEpochMs", 1_799_629_200_000L)
        put("scheduledAtEpochMs", 1_799_630_100_000L)
        put("status", ReminderTaskStatus.SNOOZED.name)
        put("schedulerState", ReminderSchedulerState.SCHEDULED.name)
        put("generation", 2)
        put("snoozeCount", 1)
        put("maxSnoozes", 3)
        put("claimedAtEpochMs", 1_799_629_201_000L)
        put("deliveredAtEpochMs", 1_799_629_202_000L)
        put("lastActionAtEpochMs", 1_799_629_210_000L)
        put("scheduleMode", ReminderAccuracyMode.INEXACT.name)
        putNull("lastErrorCode")
        put("createdAtEpochMs", 1_762_000_051_000L)
        put("updatedAtEpochMs", 1_762_000_055_000L)
    }

    // 17. 单事件提醒偏好覆盖
    insertRow("reminder_event_prefs") {
        put("eventScopeKey", "course:course_algo")
        put("enabledOverride", 1)
        put("leadMinutesOverride", 25)
        put("maxSnoozesOverride", 2)
        put("updatedAtEpochMs", 1_762_000_060_000L)
    }
    insertRow("reminder_event_prefs") {
        put("eventScopeKey", "exam:exam_algo_final")
        put("enabledOverride", 1)
        putNull("leadMinutesOverride")
        putNull("maxSnoozesOverride")
        put("updatedAtEpochMs", 1_762_000_061_000L)
    }

    // 18. 寝室每日电表采样
    insertRow("utility_daily_samples") {
        put("id", "sample_dorm_01")
        put("roomId", "sha256_room_synthetic_01")
        put("roomName", "合成北苑1号楼401")
        put("deviceName", "照明插座")
        put("dateText", "2026-11-15")
        put("usedValue", 3.75)
        put("unit", "度")
        put("sampledAtEpochMs", 1_763_164_800_000L)
    }
    insertRow("utility_daily_samples") {
        put("id", "sample_dorm_02")
        put("roomId", "sha256_room_synthetic_01")
        put("roomName", "合成北苑1号楼401")
        put("deviceName", "照明插座")
        put("dateText", "2026-11-16")
        put("usedValue", 4.125)
        put("unit", "度")
        put("sampledAtEpochMs", 1_763_251_200_000L)
    }

    // 19. 在线寝室缓存
    insertRow("utility_online_rooms") {
        put("roomId", "sha256_room_synthetic_01")
        put("roomName", "合成北苑1号楼401")
        put("campusCode", "lianhuajie")
        put(
            "devicesJson",
            """[{"name":"照明插座","category":"0","balanceRaw":"48.50","todayUseRaw":"4.12","totalBoughtRaw":"200.00","statusRaw":"正常"}]"""
        )
        put("updatedAtEpochMs", 1_763_251_200_000L)
        put("failed", 0)
    }

    // 20. 手工水电表计
    insertRow("utility_meters") {
        put("id", "meter_dorm_ac")
        put("name", "空调电表")
        put("campusName", "莲花街校区")
        put("roomName", "合成北苑1号楼401")
        put("unit", "度")
        put("lowThreshold", 15.0)
        put("createdAtEpochMs", 1_760_000_000_000L)
    }

    // 21. 手工水电读数
    insertRow("utility_readings") {
        put("id", "reading_ac_01")
        put("meterId", "meter_dorm_ac")
        put("value", 62.5)
        put("topUpValue", 50.0)
        put("recordedAtEpochMs", 1_762_000_000_000L)
        put("note", "月初充值")
    }
    insertRow("utility_readings") {
        put("id", "reading_ac_02")
        put("meterId", "meter_dorm_ac")
        put("value", 48.25)
        put("topUpValue", 0.0)
        put("recordedAtEpochMs", 1_763_000_000_000L)
        put("note", "例行抄表")
    }

    // 22. 自习专注会话
    insertRow("focus_sessions") {
        put("id", "focus_completed_01")
        put("generation", 2)
        put("durationMinutes", 45)
        put("startedAtEpochMs", 1_763_000_000_000L)
        put("expectedEndAtEpochMs", 1_763_002_700_000L)
        put("status", FocusSessionStatus.COMPLETED.name)
        put("scheduleMode", ReminderAccuracyMode.EXACT.name)
        put("completedAtEpochMs", 1_763_002_700_000L)
        putNull("cancelledAtEpochMs")
        put("completionSource", FocusCompletionSource.FOREGROUND_TIMER.name)
        put("notified", 1)
        putNull("cancelReason")
        put("updatedAtEpochMs", 1_763_002_700_000L)
    }
    insertRow("focus_sessions") {
        put("id", "focus_cancelled_02")
        put("generation", 2)
        put("durationMinutes", 25)
        put("startedAtEpochMs", 1_763_100_000_000L)
        put("expectedEndAtEpochMs", 1_763_101_500_000L)
        put("status", FocusSessionStatus.CANCELLED.name)
        put("scheduleMode", ReminderAccuracyMode.INEXACT.name)
        putNull("completedAtEpochMs")
        put("cancelledAtEpochMs", 1_763_100_600_000L)
        putNull("completionSource")
        put("notified", 0)
        put("cancelReason", "提前下课")
        put("updatedAtEpochMs", 1_763_100_600_000L)
    }

    // 23. 待排实践课
    insertRow("unscheduled_academic_courses") {
        put("termId", "2026-2027-1")
        put("sourceKey", "sjk_hash_001")
        put("sourceId", "PRAC-101")
        put("name", "数据结构课程设计")
        put("teacher", "合成教师甲")
        put("creditPlain", "1.0")
        put("rawWeeks", "17-18周")
        put("category", "实践环节")
        put("syncedAtEpochMilli", 1_762_000_020_000L)
    }

    // 24. 云身份绑定
    insertRow("cloud_identity_binding") {
        put("profileId", "v02023-legacy-profile")
        put("cloudUserId", "cloud_user_synthetic_01")
        put("ssoIssuer", "https://sso.example.invalid")
        put("ssoSubject", "subject_synthetic_01")
        put("displayName", "合成云用户")
        put("peachBalanceMicropeach", 125_000L)
        put("holdSupported", 1)
        put("linkedAtEpochMillis", 1_760_100_000_000L)
        put("updatedAtEpochMillis", 1_763_200_000_000L)
    }

    // 25. 图书馆预约计划（云端连抢 + 本地已确认）
    insertRow("library_booking_plans") {
        put("id", "plan_cloud_armed")
        put("schoolId", "haut")
        put("executionMode", "CLOUD_HOSTED")
        put("targetLocalDate", "2026-11-20")
        put("targetLocalTime", "07:05:00")
        put("timezoneId", "Asia/Shanghai")
        put("precheckAtEpochMillis", 1_763_591_700_000L)
        put("finalCheckAtEpochMillis", 1_763_593_200_000L)
        put("fireAtEpochMillis", 1_763_593_500_000L)
        put("precheckStatus", "ARMED")
        put("finalCheckStatus", "ARMED")
        put("fireStatus", "ARMED")
        put("preferredAreaName", "五层中区")
        put("preferredSeatLabel", "05桌 A座")
        put("allowAlternativeSeat", 1)
        put("cloudJobId", "cloud_job_v02023_01")
        putNull("externalBookingId")
        putNull("evidenceSha256")
        put("priceMicropeach", 10_000L)
        put("paymentState", "DEBIT_PENDING")
        put("status", "ARMED")
        put("stateVersion", 1)
        put("generation", 1)
        put("lastDiagnosticMessage", "云端计划已就绪")
        put("createdAtEpochMillis", 1_763_200_000_000L)
        put("updatedAtEpochMillis", 1_763_200_000_000L)
        put("repeatDays", 3)
        put("remainingDays", 3)
        put("ownerCloudUserId", "cloud_user_synthetic_01")
        put("ownerStudentId", "20240001001")
    }
    insertRow("library_booking_plans") {
        put("id", "plan_local_confirmed")
        put("schoolId", "haut")
        put("executionMode", "LOCAL_DEVICE")
        put("targetLocalDate", "2026-11-16")
        put("targetLocalTime", "07:05:00")
        put("timezoneId", "Asia/Shanghai")
        put("precheckAtEpochMillis", 1_763_246_100_000L)
        put("finalCheckAtEpochMillis", 1_763_247_600_000L)
        put("fireAtEpochMillis", 1_763_247_900_000L)
        put("precheckStatus", "PRECHECK_OK")
        put("finalCheckStatus", "FINAL_CHECK_OK")
        put("fireStatus", "CONFIRMED")
        put("preferredAreaName", "四层东区")
        put("preferredSeatLabel", "12桌 B座")
        put("allowAlternativeSeat", 0)
        putNull("cloudJobId")
        put("externalBookingId", "booking_ext_20261116")
        put("evidenceSha256", "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef")
        put("priceMicropeach", 0L)
        put("paymentState", "NOT_REQUIRED")
        put("status", "CONFIRMED")
        put("stateVersion", 3)
        put("generation", 1)
        put("lastDiagnosticMessage", "已确认入座凭据")
        put("createdAtEpochMillis", 1_763_160_000_000L)
        put("updatedAtEpochMillis", 1_763_248_000_000L)
        put("repeatDays", 1)
        put("remainingDays", 0)
        putNull("ownerCloudUserId")
        put("ownerStudentId", "20240001001")
    }

    // 26. 快递包裹（避免 stationName 为 NULL 或含字面量 null，以免启动清洗改写）
    insertRow("parcel_items") {
        put("id", "parcel_ready_01")
        put("trackingNumber", "SF00002026111701")
        put("carrierCode", "SF")
        put("carrierName", "顺丰速运")
        put("status", "READY_FOR_PICKUP")
        put("pickupCode", "12-3-4501")
        put("stationName", "莲花街北苑菜鸟驿站")
        put("itemTitle", "合成教材包裹")
        put("estimatedDeliveryText", "已到达驿站，请凭取件码取件")
        put("sourcesJson", """["MANUAL"]""")
        put("fieldProvenanceJson", """{"pickupCode":"MANUAL"}""")
        put("checkpointsJson", """[{"time":"2026-11-17 09:00","desc":"已入库"}]""")
        put("createdAtEpochMillis", 1_763_200_000_000L)
        put("updatedAtEpochMillis", 1_763_300_000_000L)
    }
    insertRow("parcel_items") {
        put("id", "parcel_transit_02")
        put("trackingNumber", "YT00002026111702")
        put("carrierCode", "YTO")
        put("carrierName", "圆通速递")
        put("status", "IN_TRANSIT")
        putNull("pickupCode")
        put("stationName", "莲花街南苑菜鸟驿站")
        put("itemTitle", "合成实验耗材")
        put("estimatedDeliveryText", "运输中，预计明日送达")
        put("sourcesJson", """["MANUAL"]""")
        put("fieldProvenanceJson", """{}""")
        put("checkpointsJson", """[{"time":"2026-11-17 08:00","desc":"郑州转运中心发出"}]""")
        put("createdAtEpochMillis", 1_763_210_000_000L)
        put("updatedAtEpochMillis", 1_763_310_000_000L)
    }

    // 27. 快递来源连接
    insertRow("parcel_source_connections") {
        put("id", "parcel_conn_manual")
        put("providerId", "manual_sms_parser")
        put("accountAlias", "合成校园驿站")
        put("authorityStatus", "USER_LOCAL_ONLY")
        put("status", "ACTIVE")
        put("updatedAtEpochMillis", 1_763_200_000_000L)
    }

    insertRow("parcel_source_connections") {
        put("id", "parcel_conn_legacy")
        put("providerId", "parcel.xiaomi.personal-assistant")
        put("accountAlias", "合成旧连接")
        put("authorityStatus", "PRODUCTION_ENABLED")
        put("status", "ACTIVE")
        put("updatedAtEpochMillis", 1_763_200_000_000L)
    }

    // 28. 已安装扩展插件（避开启动清理的旧示例插件 ID）
    insertRow("installed_extension_plugins") {
        put("pluginId", "cn.edu.haut.plugin.schedule_helper")
        put("name", "合成课表扩展插件")
        put("activeVersion", "1.2.0")
        put("previousVersion", "1.1.0")
        put("schemaFormat", "dis-extension/v2")
        put("status", "ENABLED")
        put("grantedPermissionsJson", """["timetable.read"]""")
        put("uiSlotsJson", """["today.card"]""")
        put("updatedAtEpochMillis", 1_763_200_000_000L)
    }

    val allSchemaTables = schema.entities.map { it.getString("tableName") }.toSet()
    assertEquals("v0.20.23 全表保真夹具必须覆盖全部 28 张表", 28, allSchemaTables.size)
    assertEquals("v0.20.23 保真夹具覆盖表集合必须与 10.json 一致", allSchemaTables, insertedCounts.keys)
    return insertedCounts
}

/** 模拟 v0.20.23 进程写入典型用户设置后退出（释放 DataStore 文件锁，供升级进程冷打开）。 */
internal suspend fun seedV02023Preferences(context: Context, preferencesName: String) {
    val job = SupervisorJob()
    val seedScope = CoroutineScope(job + Dispatchers.IO)
    val store = PreferenceDataStoreFactory.create(
        scope = seedScope,
        produceFile = { context.preferencesDataStoreFile(preferencesName) }
    )
    store.edit { prefs ->
        prefs[CampusRepositoryPrefKeys.ONBOARDING_COMPLETED] = true
        prefs[CampusRepositoryPrefKeys.CLEAN_BASE_V2] = true
        prefs[CampusRepositoryPrefKeys.THEME_MODE] = "DARK"
        prefs[CampusRepositoryPrefKeys.UI_DESIGN_STYLE] = "FRESH_BREEZE"
        prefs[CampusRepositoryPrefKeys.THEME_PALETTE_KEY] = "CUSTOM"
        prefs[CampusRepositoryPrefKeys.CUSTOM_THEME_SEED_ARGB] = 0xFF2563EBL
        prefs[CampusRepositoryPrefKeys.DYNAMIC_COLOR] = false
        prefs[CampusRepositoryPrefKeys.GPA_PRIVACY] = true
        prefs[CampusRepositoryPrefKeys.TIMELINE_SCALE] = 2.4f
        prefs[CampusRepositoryPrefKeys.AUTO_SYNC_ENABLED] = false
        prefs[CampusRepositoryPrefKeys.AUTO_CHECK_UPDATE] = false
        prefs[CampusRepositoryPrefKeys.REMINDERS_ENABLED] = true
        prefs[CampusRepositoryPrefKeys.CLASS_LEAD_MINUTES] = 20
        prefs[CampusRepositoryPrefKeys.EXAM_DAY_BEFORE_ENABLED] = true
        prefs[CampusRepositoryPrefKeys.EXAM_HOUR_BEFORE_ENABLED] = false
        prefs[CampusRepositoryPrefKeys.WIDGET_DEFAULT_COMPACT] = true
        prefs[CampusRepositoryPrefKeys.WIDGET_DEFAULT_PRIVACY_MODE] = true
        prefs[CampusRepositoryPrefKeys.SELECTED_CAMPUS_ID] = "lianhuajie"
        prefs[CampusRepositoryPrefKeys.SELECTED_FOCUS_MINUTES] = 45
        prefs[CampusRepositoryPrefKeys.UTILITY_DAILY_NOTIFY_HOUR] = 21
        prefs[CampusRepositoryPrefKeys.UTILITY_LOW_BALANCE_THRESHOLD] = 25f
        prefs[CampusRepositoryPrefKeys.OFFICIAL_GPA] = "3.86"
        prefs[CampusRepositoryPrefKeys.OFFICIAL_GPA_NOTE] = "合成官方绩点备注"
    }
    job.cancel()
    job.join()
    delay(80)
}

internal fun assertV02023PreferencesPreserved(state: AppPreferencesState) {
    assertTrue("引导完成状态应保留", state.hasCompletedOnboarding)
    assertEquals("DARK", state.themeMode)
    assertEquals("FRESH_BREEZE", state.uiDesignStyle)
    assertEquals("CUSTOM", state.themePaletteKey)
    assertEquals(0xFF2563EBL, state.customThemeSeedArgb)
    assertFalse(state.useDynamicColor)
    assertTrue(state.gpaPrivacyShieldEnabled)
    assertEquals(2.4f, state.timelineZoomScale, 0.0001f)
    assertFalse(state.autoSyncEnabled)
    assertFalse(state.autoCheckUpdateEnabled)
    assertTrue(state.reminderConfig.enabled)
    assertEquals(20, state.reminderConfig.classLeadMinutes)
    assertTrue(state.reminderConfig.examDayBeforeEnabled)
    assertFalse(state.reminderConfig.examHourBeforeEnabled)
    assertTrue(state.widgetDefaultCompact)
    assertTrue(state.widgetDefaultPrivacyMode)
    assertEquals("lianhuajie", state.selectedCampusId)
    assertEquals(45, state.selectedFocusMinutes)
    assertEquals(21, state.utilityDailyNotifyHour)
    assertEquals(25f, state.utilityLowBalanceThreshold, 0.0001f)
    assertEquals("3.86", state.officialGpaValuePlain)
    assertEquals("合成官方绩点备注", state.officialGpaNote)
}

/** 通过生产 DAO 和域转换逐领域校验 v0.20.23 全表业务数据升级至 v15 后零丢失、零错乱。 */
internal suspend fun assertV02023DomainDataPreserved(database: HautDatabase) {
    val campusDao = database.campusDao()
    val reminderDao = database.reminderDao()
    val utilityDao = database.utilityAndFocusDao()
    val cloudDao = database.cloudAndParcelDao()

    // 账号/档案
    val student = campusDao.observeStudentProfile().first()?.toDomain()
    assertNotNull(student)
    assertEquals("20240001001", student!!.schoolId)
    assertEquals("合成同学", student.displayName)
    assertEquals(2024, student.enrollmentYear)
    val cloudBinding = cloudDao.getCloudIdentityBindingSnapshot()
    assertNotNull(cloudBinding)
    assertEquals("cloud_user_synthetic_01", cloudBinding!!.cloudUserId)
    assertEquals(125_000L, cloudBinding.peachBalanceMicropeach)

    // 学期与校历
    val currentTerm = campusDao.getCurrentTerm()?.toDomain()
    assertEquals("2026-2027-1", currentTerm?.id)
    assertEquals(2, campusDao.observeTerms().first().size)
    val calOverrides = campusDao.getCalendarOverridesSnapshot().map { it.toDomain() }
    assertEquals(2, calOverrides.size)

    // 自定义节次（v10 -> v11 追加 6 列必须保留全部旧语义字段，且 schemeId=null、userModified=false）
    val periods = campusDao.getPeriodTimesSnapshot().map { it.toDomain() }
    assertEquals(4, periods.size)
    val customPeriod = periods.single { it.id == "pt_lhj_3_custom" }
    assertEquals(3, customPeriod.periodNo)
    assertEquals(LocalTime.of(10, 25), customPeriod.startLocalTime)
    assertEquals(LocalTime.of(11, 10), customPeriod.endLocalTime)
    assertEquals("上午自定义", customPeriod.sectionLabel)
    assertNull(customPeriod.schemeId)
    assertNull(customPeriod.termId)
    assertNull(customPeriod.validStartDate)
    assertNull(customPeriod.validEndDate)
    assertFalse(customPeriod.userModified)
    assertEquals(0L, customPeriod.updatedAtEpochMillis)

    // 课表、调课与待排课
    val courses = campusDao.getCoursesSnapshot().map { it.toDomain() }
    assertEquals(setOf("course_algo", "course_manual_seminar"), courses.map { it.id }.toSet())
    val rules = campusDao.getRulesSnapshot().map { it.toDomain() }
    assertEquals(2, rules.size)
    assertEquals(LocalTime.of(10, 25), rules.single { it.id == "rule_seminar_thu" }.customStartTime)
    val overrides = campusDao.getOccurrenceOverridesSnapshot().map { it.toDomain() }
    assertEquals(4, overrides.size)
    val moveGroup = campusDao.getOccurrenceOverridesForMove("2026-2027-1", "mv_v02023_01")
    assertEquals(2, moveGroup.size)
    assertEquals("22222222-2222-4222-8222-222222222222", overrides.single { it.id == "ov_move_src" }.mutationToken)
    assertEquals(1, campusDao.getUnscheduledCoursesSnapshot().map { it.toDomain() }.size)

    // 成绩与考试
    val grades = campusDao.getGradeAttemptsSnapshot().map { it.toDomain() }
    assertEquals(2, grades.size)
    assertEquals("91", grades.single { it.id == "grade_os_2025_2" }.rawGrade)
    val exams = campusDao.getExamSchedulesSnapshot().map { it.toDomain() }
    assertEquals(2, exams.size)
    assertEquals(LocalDate.of(2027, 1, 12), exams.single { it.id == "exam_algo_final" }.examDate)
    assertEquals("2026-2027-1", exams.single { it.id == "exam_algo_final" }.originTermId)
    assertNull(exams.single { it.id == "exam_legacy_unproven" }.originTermId)
    assertEquals(1, campusDao.getExamTermRepairAuditsSnapshot().size)

    // 提醒
    val activeReminders = reminderDao.getAllActiveTasksSnapshot().map { it.toDomain() }
    assertEquals(2, activeReminders.size)
    assertEquals(ReminderTaskStatus.SNOOZED, activeReminders.single { it.id == "rem_exam_01" }.status)
    assertEquals(2, reminderDao.getEventPrefsSnapshot().map { it.toDomain() }.size)

    // 小组件、楼宇、水电、专注、抢座、快递、插件
    assertEquals(2, campusDao.observeWidgetConfigs().first().map { it.toDomain() }.size)
    assertEquals(2, campusDao.getBuildingsSnapshot().map { it.toDomain() }.size)
    assertEquals(2, campusDao.getBuildingAliasesSnapshot().map { it.toDomain() }.size)
    assertEquals(1, campusDao.observeImportAudits().first().map { it.toDomain() }.size)
    assertEquals(2, utilityDao.getDailySamplesSnapshot().map { it.toDomain() }.size)
    assertEquals(1, utilityDao.getOnlineRoomsSnapshot().map { it.toDomain() }.size)
    assertEquals(1, utilityDao.observeMeters().first().map { it.toDomain() }.size)
    assertEquals(2, utilityDao.observeReadings().first().map { it.toDomain() }.size)
    assertEquals(1, utilityDao.getCompletedFocusSessionsSnapshot().map { it.toDomain() }.size)
    val plans = cloudDao.getLibraryBookingPlansSnapshot()
    assertEquals(2, plans.size)
    assertEquals(3, plans.single { it.id == "plan_cloud_armed" }.remainingDays)
    assertEquals("booking_ext_20261116", plans.single { it.id == "plan_local_confirmed" }.externalBookingId)
    val parcels = cloudDao.getParcelItemsSnapshot().associateBy { it.id }
    assertEquals(2, parcels.size)
    val ready = parcels.getValue("parcel_ready_01")
    assertEquals("12-3-4501", ready.pickupCode)
    assertTrue(ready.isPendingPickup())
    assertTrue(parcels.getValue("parcel_transit_02").isInTransitUi())
    val sources = cloudDao.observeParcelSourceConnections()
    val effective = sources.withCurrentParcelPermissions().first().associateBy { it.id }
    assertEquals(2, effective.size)
    assertEquals("parcel.notification-parser", effective.getValue("parcel_conn_manual").providerId)
    assertEquals("MANUAL_IMPORT_ONLY", effective.getValue("parcel_conn_manual").authorityStatus)
    assertEquals("DISABLED", effective.getValue("parcel_conn_legacy").status)
    assertEquals("ACTIVE", sources.first().single { it.id == "parcel_conn_legacy" }.status)
    assertEquals(1, cloudDao.getInstalledExtensionPluginsSnapshot().size)
}

/**
 * 校验从 v0.20.23（v10）升级到 v15 之后，v11..v15 新增的全部 14 张表、索引、唯一约束、
 * FTS4 外部内容同步触发器与 BLOB 分块查询均可真实读写并正常工作。
 */
internal suspend fun assertV15NewTablesFullyUsable(
    database: HautDatabase,
    profile: AccountProfileEntity
) {
    val campusDao = database.campusDao()
    val vaultDao = database.vaultDao()
    val automationDao = database.automationDao()
    val inboxDao = database.inboxDao()
    val packDao = database.installedContentPackDao()

    // v11: period_time_schemes + period_times 扩展列
    campusDao.upsertPeriodTimeSchemes(
        listOf(
            PeriodTimeSchemeEntity(
                id = "scheme_winter_2026",
                termId = "2026-2027-1",
                timeTableId = "haut_lianhuajie_default",
                name = "冬季作息方案",
                startDateIso = "2026-10-01",
                endDateIso = "2027-04-30",
                userModified = true,
                createdAtEpochMilli = 1_764_000_000_000L,
                updatedAtEpochMilli = 1_764_000_000_000L
            )
        )
    )
    campusDao.upsertPeriodTimes(
        listOf(
            PeriodTimeEntity(
                id = "pt_scheme_winter_5",
                timeTableId = "haut_lianhuajie_default",
                periodNo = 5,
                startLocalTimeIso = "14:00",
                endLocalTimeIso = "14:45",
                sectionLabel = "下午冬令",
                schemeId = "scheme_winter_2026",
                termId = "2026-2027-1",
                validStartDateIso = "2026-10-01",
                validEndDateIso = "2027-04-30",
                userModified = true,
                updatedAtEpochMillis = 1_764_000_000_000L
            )
        )
    )
    assertEquals(1, campusDao.countPeriodTimeSchemes())
    assertEquals(1, campusDao.countSchemePeriodTimes())
    // 旧自定义节次未受影响
    assertNull(campusDao.getPeriodTimesSnapshot().single { it.id == "pt_lhj_3_custom" }.schemeId)

    // v12: personal_events, entity_journal, domain_outbox, search_docs + search_fts, blob_store
    vaultDao.upsertPersonalEvent(
        PersonalEventEntity(
            id = "pe_v15_01",
            scopeSchoolId = profile.schoolId,
            scopeAccountId = profile.accountId,
            scopeProfileId = profile.id,
            scopeCampusId = profile.campusId,
            kind = "TODO",
            title = "升级后新建复习块",
            note = "验证 v12 个人事件表可读写",
            startAtEpochMs = 1_764_100_000_000L,
            endAtEpochMs = 1_764_103_600_000L,
            timeSemantics = "FIXED_LOCAL",
            zoneId = profile.timeZoneId,
            placeText = "莲花街图书馆",
            placeRefId = "b_library",
            status = "ACTIVE",
            busy = "BUSY",
            termId = "2026-2027-1",
            revision = 1L,
            provenanceJson = """{"source":"USER_MANUAL"}""",
            sourceEntityType = null,
            sourceEntityId = null,
            linksJson = "[]",
            createdAtEpochMs = 1_764_000_000_000L,
            updatedAtEpochMs = 1_764_000_000_000L
        )
    )
    assertEquals("升级后新建复习块", vaultDao.getPersonalEvent("pe_v15_01")?.title)

    val journalId = vaultDao.upsertJournal(
        EntityJournalEntity(
            writeGroupId = "wg_v15_01",
            entityType = "PERSONAL_EVENT",
            entityId = "pe_v15_01",
            scopeSchoolId = profile.schoolId,
            scopeAccountId = profile.accountId,
            scopeProfileId = profile.id,
            scopeCampusId = profile.campusId,
            op = "CREATE",
            beforeJson = null,
            afterJson = """{"id":"pe_v15_01"}""",
            actor = "USER",
            actorDetail = null,
            occurredAtEpochMs = 1_764_000_000_000L,
            sourceJson = null,
            revertedByChangeId = null,
            eventId = "evt_v15_01"
        )
    )
    assertTrue(journalId > 0)
    assertEquals(1, vaultDao.countEntityJournal())

    val outboxEntry = DomainOutboxEntity(
        eventId = "evt_v15_01",
        eventType = "personal_event.created",
        schemaVersion = 1,
        occurredAtIso = "2026-11-20T08:00:00Z",
        scopeKey = "${profile.schoolId}:${profile.id}",
        envelopeJson = """{"eventId":"evt_v15_01"}""",
        ackedConsumerGroupsJson = "[]",
        createdAtEpochMs = 1_764_000_000_000L
    )
    assertTrue(vaultDao.insertOutbox(outboxEntry) > 0)
    assertTrue(
        "domain_outbox.eventId 唯一约束必须生效",
        runCatching { vaultDao.insertOutbox(outboxEntry) }.isFailure
    )

    val docRowId = vaultDao.upsertSearchDoc(
        SearchDocEntity(
            entityType = "PERSONAL_EVENT",
            entityId = "pe_v15_01",
            scopeSchoolId = profile.schoolId,
            scopeAccountId = profile.accountId,
            scopeProfileId = profile.id,
            scopeCampusId = profile.campusId,
            title = "升级后新建复习块",
            body = "数据结构复习",
            code = "CS301",
            aliasesJson = "[]",
            normalizedText = "v02023_upgrade_fts_hit",
            tokenStream = "v02023_upgrade_fts_hit",
            tokenStreamTitle = "v02023_upgrade_fts_hit",
            tokenStreamBody = "cs301",
            tokenStreamCode = "cs301",
            tokenStreamAlias = "",
            termId = "2026-2027-1",
            atEpochMs = 1_764_100_000_000L,
            deeplink = "campus://event/pe_v15_01",
            facetsJson = "{}",
            updatedAtEpochMs = 1_764_000_000_000L,
            deleted = false
        )
    )
    assertTrue(docRowId > 0)
    assertEquals(1, queryFtsMatchCount(database.openHelper.writableDatabase, "v02023_upgrade_fts_hit"))

    val blobPayload = byteArrayOf(1, 2, 3, 4, 5, 6, 7, 8)
    vaultDao.insertBlobOrAbort(
        BlobStoreEntity(
            blobId = "blob_v15_01",
            scopeSchoolId = profile.schoolId,
            scopeAccountId = profile.accountId,
            scopeProfileId = profile.id,
            scopeCampusId = profile.campusId,
            sha256 = sha256Hex(blobPayload),
            mimeType = "application/octet-stream",
            byteCount = blobPayload.size.toLong(),
            content = blobPayload,
            ownerEntityType = "INBOX_ITEM",
            ownerEntityId = "inbox_v15_01",
            createdAtEpochMs = 1_764_000_000_000L
        )
    )
    assertArrayEquals(byteArrayOf(2, 3, 4), vaultDao.readBlobContentChunk("blob_v15_01", 2L, 3))

    // v13: automation_rules, automation_runs, automation_dedupe, automation_action_checkpoints
    automationDao.upsertRule(
        AutomationRuleEntity(
            id = "auto_rule_v15_01",
            scopeSchoolId = profile.schoolId,
            scopeAccountId = profile.accountId,
            scopeProfileId = profile.id,
            scopeCampusId = profile.campusId,
            name = "课前静音提醒",
            enabled = true,
            triggerJson = """{"type":"CLASS_BEFORE"}""",
            conditionsJson = "[]",
            actionsJson = """[{"type":"NOTIFY"}]""",
            dedupe = "PER_OCCURRENCE",
            quietHoursJson = null,
            templateId = null,
            schemaVersion = 1,
            createdAtEpochMs = 1_764_000_000_000L,
            updatedAtEpochMs = 1_764_000_000_000L,
            activatedAtEpochMs = 1_764_000_000_000L
        )
    )
    val runEntity = AutomationRunEntity(
        runId = "auto_run_v15_01",
        ruleId = "auto_rule_v15_01",
        triggerInstanceKey = "trig_01",
        dedupeKey = "dedupe_v15_01",
        firedAtEpochMs = 1_764_000_100_000L,
        startedAtEpochMs = 1_764_000_100_000L,
        finishedAtEpochMs = 1_764_000_100_500L,
        status = "SUCCEEDED",
        dryRun = false,
        evaluationsJson = "[]",
        outcomesJson = "[]",
        statusReason = null,
        schemaVersion = 1
    )
    automationDao.insertRun(runEntity)
    assertTrue(
        "automation_runs.dedupeKey 唯一约束必须生效",
        runCatching { automationDao.insertRun(runEntity.copy(runId = "auto_run_v15_dup")) }.isFailure
    )
    automationDao.insertDedupe(
        AutomationDedupeEntity(
            dedupeKey = "dedupe_v15_01",
            ruleId = "auto_rule_v15_01",
            triggerInstanceKey = "trig_01",
            runId = "auto_run_v15_01",
            executionOwner = "owner_01",
            acquiredAtEpochMs = 1_764_000_100_000L,
            policyFingerprint = "fp_01",
            leaseExpiresAtEpochMs = 1_764_000_160_000L,
            state = "RUN_RECORDED",
            completedAtEpochMs = 1_764_000_100_500L
        )
    )
    val checkpoint = AutomationActionCheckpointEntity(
        checkpointKey = "cp_v15_01",
        dedupeKey = "dedupe_v15_01",
        runId = "auto_run_v15_01",
        ruleId = "auto_rule_v15_01",
        triggerInstanceKey = "trig_01",
        actionIndex = 0,
        actionType = "NOTIFY",
        configDigest = "digest_01",
        executionOwner = "owner_01",
        attempt = 1L,
        state = "COMPLETED",
        outcomeJson = """{"ok":true}""",
        confirmationJson = null,
        startedAtEpochMs = 1_764_000_100_100L,
        updatedAtEpochMs = 1_764_000_100_400L,
        completedAtEpochMs = 1_764_000_100_400L
    )
    automationDao.insertCheckpoint(checkpoint)
    assertTrue(
        "automation_action_checkpoints (runId, actionIndex) 唯一约束必须生效",
        runCatching { automationDao.insertCheckpoint(checkpoint.copy(checkpointKey = "cp_v15_dup")) }.isFailure
    )

    // v14: inbox_items, inbox_proposals
    val inboxItem = InboxItemEntity(
        id = "inbox_v15_01",
        scopeSchoolId = profile.schoolId,
        scopeAccountId = profile.accountId,
        scopeProfileId = profile.id,
        scopeCampusId = profile.campusId,
        receivedAtEpochMs = 1_764_000_200_000L,
        referenceDateIso = "2026-11-20",
        origin = "SHARE",
        status = "PARSED",
        contentHash = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
        originalBlobIdsJson = """["blob_v15_01"]""",
        extractionBlobId = null,
        extractedTextPreview = "合成调课通知文本",
        parserError = null,
        createdAtEpochMs = 1_764_000_200_000L,
        updatedAtEpochMs = 1_764_000_200_000L
    )
    inboxDao.insertItemOrAbort(inboxItem)
    assertTrue(
        "inbox_items.contentHash 唯一约束必须生效",
        runCatching { inboxDao.insertItemOrAbort(inboxItem.copy(id = "inbox_v15_dup")) }.isFailure
    )
    val proposal = InboxProposalEntity(
        id = "prop_v15_01",
        inboxItemId = "inbox_v15_01",
        scopeSchoolId = profile.schoolId,
        scopeAccountId = profile.accountId,
        scopeProfileId = profile.id,
        scopeCampusId = profile.campusId,
        parserId = "schedule_change_v1",
        actionType = "RESCHEDULE_COURSE",
        actionJson = """{"courseId":"course_algo"}""",
        fingerprint = "fp_proposal_v15_01",
        confidenceJson = """{"score":0.92}""",
        sourceSpansJson = "[]",
        status = "PENDING",
        appliedRefsJson = null,
        createdAtEpochMs = 1_764_000_200_100L,
        updatedAtEpochMs = 1_764_000_200_100L,
        appliedAtEpochMs = null
    )
    inboxDao.insertProposalOrAbort(proposal)
    assertTrue(
        "inbox_proposals (inboxItemId, parserId, fingerprint) 唯一约束必须生效",
        runCatching { inboxDao.insertProposalOrAbort(proposal.copy(id = "prop_v15_dup")) }.isFailure
    )

    // v15: installed_content_packs
    val packBytes = "v15-content-pack-payload".toByteArray(Charsets.UTF_8)
    val packDigest = sha256Hex(packBytes)
    packDao.save(
        InstalledContentPackEntity(
            profileId = profile.id,
            schoolId = profile.schoolId,
            authorityId = "authority_public_v1",
            packId = "campus_map_haut",
            version = "2026.11.1",
            kind = "MAP_PACK",
            title = "莲花街地图包",
            reviewBy = "2027-06-01",
            verificationLevel = "UNVERIFIED",
            artifactSha256 = packDigest,
            artifactSize = packBytes.size,
            publisherFingerprint = "pub_fp_01",
            signatureBase64 = "c2lnbmF0dXJlX3BsYWNlaG9sZGVy",
            signedPayloadSha256 = packDigest,
            installedAtMillis = 1_764_000_300_000L,
            checkedAtMillis = 1_764_000_300_000L,
            retired = false,
            artifact = packBytes
        )
    )
    assertEquals(packBytes.size, packDao.artifactLength(profile.id, profile.schoolId, "authority_public_v1", "campus_map_haut"))
    assertArrayEquals(
        "v15-cont".toByteArray(Charsets.UTF_8),
        packDao.readChunk(profile.id, profile.schoolId, "authority_public_v1", "campus_map_haut", 1, 8)
    )
    assertEquals(1, packDao.list(profile.id, profile.schoolId, "authority_public_v1").size)
}

internal fun queryFtsMatchCount(db: SupportSQLiteDatabase, query: String): Int =
    db.query(
        "SELECT COUNT(*) FROM search_docs JOIN search_fts ON search_fts.docid = search_docs.rowid WHERE search_fts MATCH ?",
        arrayOf(query)
    ).use { cursor ->
        assertTrue(cursor.moveToFirst())
        cursor.getInt(0)
    }

internal fun assertSqliteIntegrityOk(db: SupportSQLiteDatabase, label: String) {
    db.query("PRAGMA integrity_check").use { cursor ->
        assertTrue("$label PRAGMA integrity_check 必须有结果", cursor.moveToFirst())
        assertEquals("$label PRAGMA integrity_check 必须为 ok", "ok", cursor.getString(0))
    }
}

internal fun assertSqliteIntegrityOk(db: SQLiteDatabase, label: String) {
    db.rawQuery("PRAGMA integrity_check", null).use { cursor ->
        assertTrue("$label PRAGMA integrity_check 必须有结果", cursor.moveToFirst())
        assertEquals("$label PRAGMA integrity_check 必须为 ok", "ok", cursor.getString(0))
    }
}

/** 排空 CampusRepository 构造期投递的 repoScope 启动协程，避免与 database.close() 并发竞态。 */
@Suppress("DEPRECATION")
internal fun closeRepositorySafely(repository: CampusRepository) {
    runCatching {
        val field = CampusRepository::class.java.getDeclaredField("repoScope")
        field.isAccessible = true
        val scope = field.get(repository) as CoroutineScope
        val rootJob = scope.coroutineContext[Job]
        if (rootJob != null) {
            val children = rootJob.children.toList()
            runBlocking {
                withTimeoutOrNull(5_000L) {
                    children.forEach { it.join() }
                }
                children.filter { it.isActive }.forEach { job ->
                    job.cancel()
                    withTimeoutOrNull(1_000L) { job.join() }
                }
            }
            rootJob.cancel()
        }
    }
    repository.databaseForAdoption().close()
}
