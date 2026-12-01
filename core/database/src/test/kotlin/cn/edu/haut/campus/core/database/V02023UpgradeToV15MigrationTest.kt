package cn.edu.haut.campus.core.database

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

/**
 * 发版门禁专项测试：验证线上已发布版 v0.20.23（commit 0ca750f3，Room v10，
 * identityHash 8bb6e8b2b0ed90e63f5908e60c53577c）无破坏性覆盖安装升级至当前 Room v15。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
@Suppress("DEPRECATION")
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class V02023UpgradeToV15MigrationTest {
    private val context get() = RuntimeEnvironment.getApplication()
    private val releasedV10Schema by lazy { ExportedRoomSchema(10, V02023_HAUT_SCHEMA_RESOURCE) }
    private val currentV10Schema by lazy { ExportedRoomSchema(10) }
    private val currentV15Schema by lazy { ExportedRoomSchema(15) }
    private val driver by lazy { RoomMigrationTestDriver(context) }

    private val fullProductionMigrations = listOf(
        CampusRepository.MIGRATION_1_2,
        CampusRepository.MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
        MIGRATION_5_6,
        MIGRATION_6_7,
        MIGRATION_7_8,
        MIGRATION_8_9,
        MIGRATION_9_10,
        MIGRATION_10_11,
        MIGRATION_11_12,
        MIGRATION_12_13,
        MIGRATION_13_14,
        MIGRATION_14_15
    )

    @Test
    fun currentV10SchemaMatchesReleasedV02023IdentityAndContent() {
        val releasedBytes = readResourceBytes(V02023_HAUT_SCHEMA_RESOURCE)
        val currentBytes = readResourceBytes("/cn.edu.haut.campus.core.database.HautDatabase/10.json")

        assertEquals(
            "$V02023_RELEASE_TAG ($V02023_RELEASE_COMMIT) 夹具 Room v10 identityHash 必须固定",
            V02023_HAUT_DB_IDENTITY_HASH,
            releasedV10Schema.identityHash
        )
        assertEquals(
            "当前导出 core/database/schemas/.../10.json identityHash 必须与 $V02023_RELEASE_TAG 完全一致",
            V02023_HAUT_DB_IDENTITY_HASH,
            currentV10Schema.identityHash
        )
        assertEquals(
            "$V02023_RELEASE_TAG 夹具 SHA-256 必须与 commit $V02023_RELEASE_COMMIT 原样导出一致",
            V02023_HAUT_DB_SCHEMA_SHA256,
            sha256Hex(releasedBytes)
        )
        assertEquals(
            "当前导出 10.json 必须与已发布 $V02023_RELEASE_TAG ($V02023_RELEASE_COMMIT) 字节完全一致",
            sha256Hex(releasedBytes),
            sha256Hex(currentBytes)
        )
        assertEquals(String(releasedBytes, Charsets.UTF_8), String(currentBytes, Charsets.UTF_8))
        assertEquals(28, currentV10Schema.entities.size)

        val setupQueries = JSONObject(String(currentBytes, Charsets.UTF_8))
            .getJSONObject("database")
            .getJSONArray("setupQueries")
        val masterInserts = (0 until setupQueries.length())
            .map { setupQueries.getString(it) }
            .filter { it.contains("room_master_table") && it.contains(V02023_HAUT_DB_IDENTITY_HASH) }
        assertEquals("10.json setupQueries 必须写入 $V02023_RELEASE_TAG 的 identityHash", 1, masterInserts.size)

        // 同步校验 GlobalProfileRegistry v1 在 v0.20.23 与当前版本间无任何漂移
        val releasedRegistryBytes = readResourceBytes(V02023_REGISTRY_SCHEMA_RESOURCE)
        val currentRegistryBytes = readResourceBytes("/cn.edu.haut.campus.core.database.GlobalProfileRegistry/1.json")
        val releasedRegistrySchema = ExportedRoomSchema(1, V02023_REGISTRY_SCHEMA_RESOURCE)
        val currentRegistrySchema = ExportedRoomSchema(1, "/cn.edu.haut.campus.core.database.GlobalProfileRegistry/1.json")
        assertEquals(V02023_REGISTRY_IDENTITY_HASH, releasedRegistrySchema.identityHash)
        assertEquals(V02023_REGISTRY_IDENTITY_HASH, currentRegistrySchema.identityHash)
        assertEquals(V02023_REGISTRY_SCHEMA_SHA256, sha256Hex(releasedRegistryBytes))
        assertEquals(sha256Hex(releasedRegistryBytes), sha256Hex(currentRegistryBytes))
    }

    @Test
    fun legacyV02023DatabaseAdoptionViaAccountDatabaseFactoryUpgradesToV15WithZeroDataLossAndUsableNewTables() =
        runBlocking {
            val profile = v02023LegacyProfile()
            val prefsFile = context.preferencesDataStoreFile(profile.preferencesName)
            try {
                val seededCounts = linkedMapOf<String, Int>()
                val before = releasedV10Schema.createDatabase(context, profile.databaseName) { db ->
                    seededCounts.putAll(seedV02023FullFidelityDatabase(db, releasedV10Schema))
                    readRoomMigrationSnapshot(releasedV10Schema) { db.rawQuery(it, null) }
                }
                seedV02023Preferences(context, profile.preferencesName)

                assertEquals(10, before.version)
                assertEquals(V02023_HAUT_DB_IDENTITY_HASH, before.identity)
                assertEquals(28, before.tables.size)
                for ((table, expectedRows) in seededCounts) {
                    assertEquals("v10 $table 预置行数", expectedRows, before.tables.getValue(table).size)
                }

                // (a) 通过生产 AccountDatabaseFactory 执行 legacy adoption（绝不使用破坏性迁移）
                val factory = AccountDatabaseFactory(context)
                val source = factory.inspectLegacy(profile)
                assertEquals(10, source.oldVersion)
                assertEquals(before.tables.keys, source.tableCounts.keys)
                for ((table, expectedRows) in seededCounts) {
                    assertEquals("inspectLegacy $table 行数", expectedRows.toLong(), source.tableCounts[table])
                }

                val evidence = factory.openAndVerifyLegacy(profile, source)
                assertEquals(10, evidence.oldVersion)
                assertEquals(15, evidence.newVersion)
                assertEquals(source.serializedTableCounts, evidence.serializedTableCounts)

                val repository = factory.open(profile)
                val upgraded: RoomMigrationSnapshot
                try {
                    val database = repository.databaseForAdoption()
                    val writable = database.openHelper.writableDatabase
                    assertEquals(15, writable.version)
                    assertSqliteIntegrityOk(writable, "legacy v10->v15 首次升级")

                    upgraded = readRoomMigrationSnapshot(currentV15Schema) { writable.query(it) }
                    assertRoomMigrationUpgrade("v0.20.23 legacy adoption -> v15", before, upgraded)
                    for (newTable in V10_TO_V15_NEW_TABLES) {
                        assertTrue("新增表 $newTable 升级后应存在且初始为空", upgraded.tables.getValue(newTable).isEmpty())
                    }

                    // 逐领域校验历史业务行与 DataStore 用户设置完整保留
                    assertV02023DomainDataPreserved(database)
                    assertV02023PreferencesPreserved(repository.campusServicesRepository.preferencesFlow.first())
                } finally {
                    closeRepositorySafely(repository)
                }

                // (c) 升级后先在未写入新数据时重复冷重开，确认 schema 校验通过且快照完全一致
                repeat(2) { attempt ->
                    val coldSnapshot = openViaFreshAccountFactoryAndReadSnapshot(profile, "legacy 干净冷重开 #${attempt + 1}")
                    upgraded.assertUnchanged("legacy 干净冷重开 #${attempt + 1}", coldSnapshot)
                }

                // 验证全部 14 张新增表（v11..v15）读写、唯一约束、FTS4 同步触发器与 BLOB 分块可用
                val writeFactory = AccountDatabaseFactory(context)
                val writeRepo = writeFactory.open(profile)
                try {
                    assertV15NewTablesFullyUsable(writeRepo.databaseForAdoption(), profile)
                    assertSqliteIntegrityOk(writeRepo.databaseForAdoption().openHelper.writableDatabase, "新表写入后")
                } finally {
                    closeRepositorySafely(writeRepo)
                }

                // 新表写入后再冷重开，确认历史数据与新表数据及 FTS 索引均持久有效
                val postWriteFactory = AccountDatabaseFactory(context)
                val postWriteRepo = postWriteFactory.open(profile)
                try {
                    val db = postWriteRepo.databaseForAdoption()
                    val writable = db.openHelper.writableDatabase
                    assertEquals(15, writable.version)
                    assertSqliteIntegrityOk(writable, "新表写入后冷重开")
                    assertEquals(1, db.campusDao().countPeriodTimeSchemes())
                    assertEquals(1, db.campusDao().countSchemePeriodTimes())
                    assertEquals(1, db.vaultDao().countPersonalEvents())
                    assertEquals(1, db.vaultDao().countEntityJournal())
                    assertEquals(1, db.vaultDao().countDomainOutbox())
                    assertEquals(1, db.vaultDao().countBlobStore())
                    assertEquals(1, queryFtsMatchCount(writable, "v02023_upgrade_fts_hit"))
                    assertEquals(1, db.automationDao().countRules())
                    assertEquals(1, db.automationDao().countRuns())
                    assertEquals(1, db.automationDao().countDedupe())
                    assertEquals(1, db.automationDao().countCheckpoints())
                    assertEquals(1, db.inboxDao().countItems())
                    assertEquals(1, db.inboxDao().countProposals())
                    assertEquals(
                        1,
                        db.installedContentPackDao().list(profile.id, profile.schoolId, "authority_public_v1").size
                    )
                    // 历史自定义节次与业务数据仍完好
                    assertEquals(
                        "10:25",
                        db.campusDao().getPeriodTimesSnapshot().single { it.id == "pt_lhj_3_custom" }.startLocalTimeIso
                    )
                    assertEquals("20240001001", db.campusDao().observeStudentProfile().first()?.schoolId)
                } finally {
                    closeRepositorySafely(postWriteRepo)
                }
            } finally {
                context.deleteDatabase(profile.databaseName)
                runCatching { prefsFile.delete() }
            }
        }

    @Test
    fun isolatedProfileV02023DatabaseUpgradesToV15ViaAccountDatabaseFactoryAndSurvivesRepeatedColdReopens() =
        runBlocking {
            val profile = v02023IsolatedProfile("v02023-isolated-profile")
            val prefsFile = context.preferencesDataStoreFile(profile.preferencesName)
            val registryDbName = "v02023_registry_compatibility_test.db"
            try {
                val before = releasedV10Schema.createDatabase(context, profile.databaseName) { db ->
                    seedV02023FullFidelityDatabase(db, releasedV10Schema)
                    readRoomMigrationSnapshot(releasedV10Schema) { db.rawQuery(it, null) }
                }
                seedV02023Preferences(context, profile.preferencesName)

                // 通过 AccountDatabaseFactory 直接覆盖打开多账号隔离库（v10 -> v15）
                val factory = AccountDatabaseFactory(context)
                val repository = factory.open(profile)
                val upgraded: RoomMigrationSnapshot
                try {
                    val database = repository.databaseForAdoption()
                    val writable = database.openHelper.writableDatabase
                    assertEquals(15, writable.version)
                    assertSqliteIntegrityOk(writable, "isolated v10->v15 首次升级")

                    upgraded = readRoomMigrationSnapshot(currentV15Schema) { writable.query(it) }
                    assertRoomMigrationUpgrade("v0.20.23 isolated profile -> v15", before, upgraded)
                    assertV02023DomainDataPreserved(database)
                    assertV02023PreferencesPreserved(repository.campusServicesRepository.preferencesFlow.first())
                } finally {
                    closeRepositorySafely(repository)
                }

                // 连续 3 次冷重开（交替全新 AccountDatabaseFactory 与直接 Room 打开）均无异常且快照不变
                repeat(3) { attempt ->
                    val viaFactory = openViaFreshAccountFactoryAndReadSnapshot(profile, "isolated 工厂冷重开 #${attempt + 1}")
                    upgraded.assertUnchanged("isolated 工厂冷重开 #${attempt + 1}", viaFactory)
                    val viaRoom = driver.snapshotCurrent(profile.databaseName)
                    upgraded.assertUnchanged("isolated Room 冷重开 #${attempt + 1}", viaRoom)
                }

                // 验证 v0.20.23 已完成 adoption（adoptedSchemaVersion=10）的 GlobalProfileRegistry 兼容当前代码
                val legacyProfile = v02023LegacyProfile("v02023-adopted-legacy")
                val registrySchema = ExportedRoomSchema(1, V02023_REGISTRY_SCHEMA_RESOURCE)
                registrySchema.createDatabase(context, registryDbName) { db ->
                    db.insertOrThrow(
                        "account_profiles",
                        null,
                        ContentValues().apply {
                            put("id", legacyProfile.id)
                            put("accountId", legacyProfile.accountId)
                            put("schoolId", legacyProfile.schoolId)
                            put("schoolName", legacyProfile.schoolName)
                            put("province", legacyProfile.province)
                            put("city", legacyProfile.city)
                            put("campusId", legacyProfile.campusId)
                            put("campusName", legacyProfile.campusName)
                            put("timeZoneId", legacyProfile.timeZoneId)
                            put("label", legacyProfile.label)
                            put("isLegacy", 1)
                            put("databaseName", legacyProfile.databaseName)
                            put("preferencesName", legacyProfile.preferencesName)
                            put("createdAtEpochMs", legacyProfile.createdAtEpochMs)
                        }
                    )
                    db.insertOrThrow(
                        "active_profile",
                        null,
                        ContentValues().apply {
                            put("id", 1)
                            put("profileId", legacyProfile.id)
                            put("generation", 3L)
                        }
                    )
                    db.insertOrThrow(
                        "profile_adoption_journal",
                        null,
                        ContentValues().apply {
                            put("id", LEGACY_ADOPTION_JOURNAL_ID)
                            put("profileId", legacyProfile.id)
                            put("sourceDatabase", LEGACY_DATABASE_NAME)
                            put("sourceSchemaVersion", 10)
                            put("adoptedSchemaVersion", 10)
                            put("originalTableCounts", "courses=2\nperiod_times=4")
                            put("status", ADOPTION_COMPLETE)
                            put("recordedAtEpochMs", 1_763_000_000_000L)
                        }
                    )
                }
                val registry = Room.databaseBuilder(context, GlobalProfileRegistry::class.java, registryDbName).build()
                try {
                    val dao = registry.profiles()
                    val journal = dao.journal(LEGACY_ADOPTION_JOURNAL_ID)
                    assertNotNull(journal)
                    assertEquals(ADOPTION_COMPLETE, journal!!.status)
                    assertEquals(10, journal.sourceSchemaVersion)
                    assertEquals(10, journal.adoptedSchemaVersion)
                    assertTrue("升级到 v15 后版本必须满足 currentVersion >= adoptedSchemaVersion", 15 >= journal.adoptedSchemaVersion)
                    assertEquals(legacyProfile.id, dao.active()?.profileId)
                } finally {
                    registry.close()
                }
            } finally {
                context.deleteDatabase(profile.databaseName)
                context.deleteDatabase(registryDbName)
                runCatching { prefsFile.delete() }
            }
        }

    @Test
    fun accountDatabaseFactoryNeverFallsBackToDestructiveMigration() {
        val profile = v02023IsolatedProfile("v02023-no-destructive-fallback")
        val prefsFile = context.preferencesDataStoreFile(profile.preferencesName)
        try {
            // 构造高于当前 v15 且无迁移路径的数据库，若误启用 fallbackToDestructiveMigration 则会删库重建
            currentV15Schema.createDatabase(context, profile.databaseName) { db ->
                db.insertOrThrow(
                    "student_profile",
                    null,
                    ContentValues().apply {
                        put("id", "stu_guard_no_wipe")
                        put("schoolId", "20249999999")
                        put("displayName", "防破坏迁移哨兵")
                        put("major", "软件工程")
                        put("enrollmentYear", 2024)
                    }
                )
                db.version = 16
            }

            val factory = AccountDatabaseFactory(context)
            val repository = factory.open(profile)
            try {
                val failure = runCatching { repository.databaseForAdoption().openHelper.writableDatabase }.exceptionOrNull()
                assertNotNull("无迁移路径时必须拒绝打开，严禁破坏性重建", failure)
                assertTrue(
                    "预期抛出 IllegalStateException，实际为 $failure",
                    failure is IllegalStateException
                )
            } finally {
                closeRepositorySafely(repository)
            }

            // 原数据库版本与业务行必须完好无损
            SQLiteDatabase.openDatabase(
                context.getDatabasePath(profile.databaseName).path,
                null,
                SQLiteDatabase.OPEN_READONLY
            ).use { db ->
                assertEquals(16, db.version)
                db.rawQuery("SELECT schoolId FROM student_profile WHERE id = 'stu_guard_no_wipe'", null).use { cursor ->
                    assertTrue("破坏性迁移哨兵行不得丢失", cursor.moveToFirst())
                    assertEquals("20249999999", cursor.getString(0))
                }
            }
        } finally {
            context.deleteDatabase(profile.databaseName)
            runCatching { prefsFile.delete() }
        }
    }

    @Test
    fun interruptedMigration10To11RollsBackCleanlyAndRecoversToV15() = runBlocking {
        verifyV02023SegmentInterruptionRollbackAndRecovery(
            profileId = "v02023-interrupt-10-11",
            target = MIGRATION_10_11,
            targetNewTables = setOf("period_time_schemes"),
            verifyTargetMutationsBeforeFault = { db ->
                assertTrue(
                    "MIGRATION_10_11 注入前必须已为 period_times 追加 6 列",
                    tableColumns(db, "period_times").containsAll(V11_PERIOD_TIMES_ADDED_COLUMNS)
                )
                assertTrue(
                    "MIGRATION_10_11 注入前必须已创建 4 个作息方案索引",
                    indexNames(db).containsAll(
                        setOf(
                            "index_period_times_schemeId",
                            "index_period_times_termId",
                            "index_period_time_schemes_termId",
                            "index_period_time_schemes_timeTableId"
                        )
                    )
                )
            }
        )
    }

    @Test
    fun interruptedMigration11To12RollsBackCleanlyAndRecoversToV15() = runBlocking {
        verifyV02023SegmentInterruptionRollbackAndRecovery(
            profileId = "v02023-interrupt-11-12",
            target = MIGRATION_11_12,
            targetNewTables = setOf(
                "personal_events",
                "entity_journal",
                "domain_outbox",
                "search_docs",
                "search_fts",
                "blob_store"
            ),
            verifyTargetMutationsBeforeFault = { db ->
                assertTrue(
                    "MIGRATION_11_12 注入前必须已创建 search_fts 的 4 个内容同步触发器",
                    triggerNames(db).containsAll(
                        setOf(
                            "room_fts_content_sync_search_fts_BEFORE_UPDATE",
                            "room_fts_content_sync_search_fts_BEFORE_DELETE",
                            "room_fts_content_sync_search_fts_AFTER_UPDATE",
                            "room_fts_content_sync_search_fts_AFTER_INSERT"
                        )
                    )
                )
            }
        )
    }

    @Test
    fun interruptedMigration12To13RollsBackCleanlyAndRecoversToV15() = runBlocking {
        verifyV02023SegmentInterruptionRollbackAndRecovery(
            profileId = "v02023-interrupt-12-13",
            target = MIGRATION_12_13,
            targetNewTables = setOf(
                "automation_rules",
                "automation_runs",
                "automation_dedupe",
                "automation_action_checkpoints"
            ),
            verifyTargetMutationsBeforeFault = { db ->
                assertTrue(
                    "MIGRATION_12_13 注入前必须已创建自动化索引",
                    indexNames(db).containsAll(
                        setOf(
                            "index_automation_rules_scopeSchoolId_scopeAccountId_scopeProfileId_enabled",
                            "index_automation_runs_dedupeKey",
                            "index_automation_dedupe_runId",
                            "index_automation_action_checkpoints_runId_actionIndex"
                        )
                    )
                )
            }
        )
    }

    @Test
    fun interruptedMigration13To14RollsBackCleanlyAndRecoversToV15() = runBlocking {
        verifyV02023SegmentInterruptionRollbackAndRecovery(
            profileId = "v02023-interrupt-13-14",
            target = MIGRATION_13_14,
            targetNewTables = setOf("inbox_items", "inbox_proposals"),
            verifyTargetMutationsBeforeFault = { db ->
                assertTrue(
                    "MIGRATION_13_14 注入前必须已创建 inbox 唯一索引",
                    indexNames(db).containsAll(
                        setOf(
                            "index_inbox_items_contentHash",
                            "index_inbox_proposals_inboxItemId_parserId_fingerprint"
                        )
                    )
                )
            }
        )
    }

    @Test
    fun interruptedMigration14To15RollsBackCleanlyAndRecoversToV15() = runBlocking {
        verifyV02023SegmentInterruptionRollbackAndRecovery(
            profileId = "v02023-interrupt-14-15",
            target = MIGRATION_14_15,
            targetNewTables = setOf("installed_content_packs"),
            verifyTargetMutationsBeforeFault = { db ->
                assertTrue(
                    "MIGRATION_14_15 注入前必须已创建 installed_content_packs 全部列",
                    tableColumns(db, "installed_content_packs").containsAll(
                        setOf("profileId", "schoolId", "authorityId", "packId", "artifactSha256", "retired", "artifact")
                    )
                )
            }
        )
    }

    @Test
    fun stepwiseSingleSegmentRollbackAcrossV10ToV15() {
        val segments = listOf(
            MIGRATION_10_11 to setOf("period_time_schemes"),
            MIGRATION_11_12 to setOf("personal_events", "entity_journal", "domain_outbox", "search_docs", "search_fts", "blob_store"),
            MIGRATION_12_13 to setOf("automation_rules", "automation_runs", "automation_dedupe", "automation_action_checkpoints"),
            MIGRATION_13_14 to setOf("inbox_items", "inbox_proposals"),
            MIGRATION_14_15 to setOf("installed_content_packs")
        )

        for ((target, newTables) in segments) {
            val profile = v02023IsolatedProfile("stepwise-rollback-${target.startVersion}-${target.endVersion}")
            val prefsFile = context.preferencesDataStoreFile(profile.preferencesName)
            val startSchema = if (target.startVersion == 10) releasedV10Schema else ExportedRoomSchema(target.startVersion)
            val label = "单段 v${target.startVersion}->v${target.endVersion}"
            try {
                val before = startSchema.createDatabase(context, profile.databaseName) { db ->
                    if (target.startVersion == 10) {
                        seedV02023FullFidelityDatabase(db, startSchema)
                    } else {
                        seedRoomMigrationSamples(db, startSchema)
                        // CampusRepository 启动清洗会规范化这两列的 NULL，预置为明确非空值以隔离迁移验证。
                        db.execSQL("UPDATE parcel_items SET stationName = '合成测试驿站' WHERE stationName IS NULL")
                        db.execSQL("UPDATE library_booking_plans SET lastDiagnosticMessage = '合成诊断信息' WHERE lastDiagnosticMessage IS NULL")
                    }
                    readRoomMigrationSnapshot(startSchema) { db.rawQuery(it, null) }
                }

                driver.interruptAfter(profile.databaseName, label, target, newTables)

                // 回滚后必须停留在起点版本且数据一字节不差
                val afterRollback = driver.snapshotOriginal(profile.databaseName, startSchema)
                before.assertUnchanged("$label 中断回滚后", afterRollback)

                // 通过生产 AccountDatabaseFactory 恢复重跑直至 v15
                val upgraded = openViaFreshAccountFactoryAndReadSnapshot(profile, "$label 恢复升级")
                assertRoomMigrationUpgrade("$label 恢复至 v15", before, upgraded)

                // 冷重开校验
                val reopened = openViaFreshAccountFactoryAndReadSnapshot(profile, "$label 冷重开")
                upgraded.assertUnchanged("$label 冷重开", reopened)
            } finally {
                context.deleteDatabase(profile.databaseName)
                runCatching { prefsFile.delete() }
            }
        }
    }

    private suspend fun verifyV02023SegmentInterruptionRollbackAndRecovery(
        profileId: String,
        target: Migration,
        targetNewTables: Set<String>,
        verifyTargetMutationsBeforeFault: (SupportSQLiteDatabase) -> Unit
    ) {
        val profile = v02023IsolatedProfile(profileId)
        val prefsFile = context.preferencesDataStoreFile(profile.preferencesName)
        val label = "v0.20.23->v15 在 v${target.startVersion}->v${target.endVersion} 中断"
        try {
            val before = releasedV10Schema.createDatabase(context, profile.databaseName) { db ->
                seedV02023FullFidelityDatabase(db, releasedV10Schema)
                readRoomMigrationSnapshot(releasedV10Schema) { db.rawQuery(it, null) }
            }

            // 1. 从 v0.20.23 全表保真库启动 10->15 迁移链，在目标段 DDL 落盘后、提交前注入故障
            val marker = IllegalStateException("$label 合成事务中断")
            val faultyTarget = object : Migration(target.startVersion, target.endVersion) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    assertTrue("$label 必须处于 SQLite 事务内", db.inTransaction())
                    assertEquals(
                        "$label 目标段执行前不得已有其新表",
                        emptySet<String>(),
                        tableNames(db).intersect(targetNewTables)
                    )
                    target.migrate(db)
                    assertEquals(
                        "$label 故障注入前目标段全部新表必须已创建",
                        targetNewTables,
                        tableNames(db).intersect(targetNewTables)
                    )
                    verifyTargetMutationsBeforeFault(db)
                    assertTrue("$label 故障注入瞬间仍须在事务内", db.inTransaction())
                    throw marker
                }
            }
            val faultyChain = fullProductionMigrations.map { step -> if (step === target) faultyTarget else step }
            val failingDb = Room.databaseBuilder(context, HautDatabase::class.java, profile.databaseName)
                .addMigrations(*faultyChain.toTypedArray())
                .build()
            try {
                val failure = runCatching { failingDb.openHelper.writableDatabase }.exceptionOrNull()
                assertTrue(
                    "$label 必须由目标段合成中断异常终止，实际为 $failure",
                    generateSequence(failure) { it.cause }.any { it === marker }
                )
            } finally {
                failingDb.close()
            }

            // 2. 校验整条 onUpgrade 事务完整回滚到 v0.20.23（v10），零残留新表/新列/新触发器
            SQLiteDatabase.openDatabase(
                context.getDatabasePath(profile.databaseName).path,
                null,
                SQLiteDatabase.OPEN_READONLY
            ).use { raw ->
                assertEquals("$label 回滚后版本必须仍为 10", 10, raw.version)
                assertSqliteIntegrityOk(raw, "$label 回滚后")
                val remainingTables = rawTableNames(raw)
                assertEquals(
                    "$label 回滚后不得残留任何 v11..v15 新表",
                    emptySet<String>(),
                    remainingTables.intersect(V10_TO_V15_NEW_TABLES)
                )
                val remainingPeriodCols = rawTableColumns(raw, "period_times")
                for (addedCol in V11_PERIOD_TIMES_ADDED_COLUMNS) {
                    assertFalse(
                        "$label 回滚后 period_times 不得残留新列 $addedCol",
                        addedCol in remainingPeriodCols
                    )
                }
                val afterRollback = readRoomMigrationSnapshot(releasedV10Schema) { raw.rawQuery(it, null) }
                before.assertUnchanged("$label 回滚后全库快照", afterRollback)
            }

            // 3. 使用生产 AccountDatabaseFactory 恢复重跑升级，完整到达 v15 且零数据丢失
            val recoveryFactory = AccountDatabaseFactory(context)
            val recoveredRepo = recoveryFactory.open(profile)
            val upgraded: RoomMigrationSnapshot
            try {
                val database = recoveredRepo.databaseForAdoption()
                val writable = database.openHelper.writableDatabase
                assertEquals("$label 恢复后版本必须为 15", 15, writable.version)
                assertSqliteIntegrityOk(writable, "$label 恢复后")

                upgraded = readRoomMigrationSnapshot(currentV15Schema) { writable.query(it) }
                assertRoomMigrationUpgrade("$label 恢复后全表对比", before, upgraded)
                assertV02023DomainDataPreserved(database)
            } finally {
                closeRepositorySafely(recoveredRepo)
            }

            // 4. 恢复到 v15 后重复冷重开均无异常且快照不变
            val coldReopenFactory = openViaFreshAccountFactoryAndReadSnapshot(profile, "$label 恢复后工厂冷重开")
            upgraded.assertUnchanged("$label 恢复后工厂冷重开", coldReopenFactory)
            val coldReopenRoom = driver.snapshotCurrent(profile.databaseName)
            upgraded.assertUnchanged("$label 恢复后 Room 冷重开", coldReopenRoom)
        } finally {
            context.deleteDatabase(profile.databaseName)
            runCatching { prefsFile.delete() }
        }
    }

    private fun openViaFreshAccountFactoryAndReadSnapshot(
        profile: AccountProfileEntity,
        label: String
    ): RoomMigrationSnapshot {
        val factory = AccountDatabaseFactory(context)
        val repository = factory.open(profile)
        return try {
            val writable = repository.databaseForAdoption().openHelper.writableDatabase
            assertEquals("$label 数据库版本必须为 15", 15, writable.version)
            assertSqliteIntegrityOk(writable, label)
            readRoomMigrationSnapshot(currentV15Schema) { writable.query(it) }
        } finally {
            closeRepositorySafely(repository)
        }
    }

    private fun readResourceBytes(path: String): ByteArray =
        checkNotNull(javaClass.getResourceAsStream(path)) { "缺少测试夹具资源: $path" }.use { it.readBytes() }

    private fun tableNames(db: SupportSQLiteDatabase): Set<String> =
        db.query("SELECT name FROM sqlite_master WHERE type='table'").use { cursor ->
            buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }

    private fun indexNames(db: SupportSQLiteDatabase): Set<String> =
        db.query("SELECT name FROM sqlite_master WHERE type='index'").use { cursor ->
            buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }

    private fun triggerNames(db: SupportSQLiteDatabase): Set<String> =
        db.query("SELECT name FROM sqlite_master WHERE type='trigger'").use { cursor ->
            buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }

    private fun tableColumns(db: SupportSQLiteDatabase, table: String): Set<String> =
        db.query("PRAGMA table_info(`$table`)").use { cursor ->
            val idx = cursor.getColumnIndex("name")
            buildSet { while (cursor.moveToNext()) add(cursor.getString(idx)) }
        }

    private fun rawTableNames(db: SQLiteDatabase): Set<String> =
        db.rawQuery("SELECT name FROM sqlite_master WHERE type='table'", null).use { cursor ->
            buildSet { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }

    private fun rawTableColumns(db: SQLiteDatabase, table: String): Set<String> =
        db.rawQuery("PRAGMA table_info(`$table`)", null).use { cursor ->
            val idx = cursor.getColumnIndex("name")
            buildSet { while (cursor.moveToNext()) add(cursor.getString(idx)) }
        }
}
