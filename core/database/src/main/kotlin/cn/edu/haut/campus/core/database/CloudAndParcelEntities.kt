package cn.edu.haut.campus.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "cloud_identity_binding")
data class CloudIdentityBindingEntity(
    @PrimaryKey val profileId: String,
    val cloudUserId: String,
    val ssoIssuer: String,
    val ssoSubject: String,
    val displayName: String,
    val peachBalanceMicropeach: Long,
    val holdSupported: Boolean = false,
    val linkedAtEpochMillis: Long,
    val updatedAtEpochMillis: Long
)

@Entity(
    tableName = "library_booking_plans",
    indices = [
        Index(value = ["targetLocalDate", "executionMode"]),
        Index(value = ["status"]),
        Index(value = ["ownerCloudUserId"])
    ]
)
data class LibraryBookingPlanEntity(
    @PrimaryKey val id: String,
    val schoolId: String,
    val executionMode: String, // LOCAL_DEVICE | CLOUD_HOSTED | MANUAL_REMINDER
    val targetLocalDate: String, // YYYY-MM-DD
    val targetLocalTime: String, // HH:mm:ss
    val timezoneId: String,
    val precheckAtEpochMillis: Long, // T - 30m
    val finalCheckAtEpochMillis: Long, // T - 5m
    val fireAtEpochMillis: Long, // T
    val precheckStatus: String,
    val finalCheckStatus: String,
    val fireStatus: String,
    val preferredAreaName: String,
    val preferredSeatLabel: String,
    val allowAlternativeSeat: Boolean,
    val cloudJobId: String?,
    val externalBookingId: String?,
    val evidenceSha256: String?,
    val priceMicropeach: Long,
    val paymentState: String, // NOT_REQUIRED | DEBIT_PENDING | PAID | PAYMENT_DUE | REFUNDED
    val status: String, // ARMED | PRECHECK_OK | FINAL_CHECK_OK | EXECUTING | CONFIRMED | RESULT_UNKNOWN | FAILED | CANCELLED
    val stateVersion: Int,
    val generation: Int,
    val lastDiagnosticMessage: String?,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long,
    val repeatDays: Int = 1,
    val remainingDays: Int = 1,
    val ownerCloudUserId: String? = null,
    val ownerStudentId: String? = null
)

@Entity(
    tableName = "parcel_items",
    indices = [
        Index(value = ["trackingNumber"], unique = true),
        Index(value = ["status"])
    ]
)
data class ParcelItemEntity(
    @PrimaryKey val id: String,
    val trackingNumber: String,
    val carrierCode: String,
    val carrierName: String,
    val status: String, // IN_TRANSIT | OUT_FOR_DELIVERY | READY_FOR_PICKUP | PICKED_UP | EXCEPTION
    val pickupCode: String?,
    val stationName: String?,
    val itemTitle: String?,
    val estimatedDeliveryText: String,
    val sourcesJson: String,
    val fieldProvenanceJson: String,
    val checkpointsJson: String,
    val createdAtEpochMillis: Long,
    val updatedAtEpochMillis: Long
)

private val PARCEL_ARRIVAL_CUE_REGEX = Regex("驿站|快递柜|取件|代收|自提")

private fun String?.cleanParcelFieldOrNull(): String? =
    this?.trim()?.takeUnless {
        it.isEmpty() || it.equals("null", ignoreCase = true) || it.equals("undefined", ignoreCase = true)
    }

/**
 * 判断包裹是否带有明确到站/取件线索（取件码、驿站名或投递摘要关键词）。
 */
fun ParcelItemEntity.hasArrivalCue(): Boolean {
    val cleanCode = pickupCode.cleanParcelFieldOrNull()
    val cleanStation = stationName.cleanParcelFieldOrNull()
    return cleanCode != null ||
        cleanStation != null ||
        estimatedDeliveryText.contains(PARCEL_ARRIVAL_CUE_REGEX)
}

/**
 * 统一「今日校园」、「我的主页」角标与「校园快递中心」的待取包裹判定规则，消除多处状态判断不一致。
 */
fun ParcelItemEntity.isPendingPickup(): Boolean {
    val cleanCode = pickupCode.cleanParcelFieldOrNull()
    val arrived = hasArrivalCue()
    return (status == "READY_FOR_PICKUP" && arrived) ||
        (cleanCode != null && status != "PICKED_UP")
}

/**
 * 判断包裹是否处于运输/派送途中。
 */
fun ParcelItemEntity.isInTransitUi(): Boolean {
    if (status == "PICKED_UP" || isPendingPickup()) return false
    return status == "IN_TRANSIT" ||
        status == "OUT_FOR_DELIVERY" ||
        status == "CREATED" ||
        status == "READY_FOR_PICKUP"
}

/**
 * 判断包裹是否已取件签收。
 */
fun ParcelItemEntity.isPickedUpUi(): Boolean = status == "PICKED_UP"

@Entity(
    tableName = "parcel_source_connections",
    indices = [Index(value = ["providerId"])]
)
data class ParcelSourceConnectionEntity(
    @PrimaryKey val id: String,
    val providerId: String,
    val accountAlias: String,
    val authorityStatus: String,
    val status: String, // ACTIVE | REVOKED
    val updatedAtEpochMillis: Long
)

@Entity(tableName = "installed_extension_plugins")
data class InstalledExtensionPluginEntity(
    @PrimaryKey val pluginId: String,
    val name: String,
    val activeVersion: String,
    val previousVersion: String?,
    val schemaFormat: String, // dis-extension/v2 | dis-plugin/v2 | dis-campus-plugin/v1
    val status: String, // ENABLED | DISABLED
    val grantedPermissionsJson: String,
    val uiSlotsJson: String,
    val updatedAtEpochMillis: Long
)

@Dao
interface CloudAndParcelDao {
    @Query("SELECT * FROM cloud_identity_binding LIMIT 1")
    fun observeCloudIdentityBinding(): Flow<CloudIdentityBindingEntity?>

    @Query("SELECT * FROM cloud_identity_binding LIMIT 1")
    suspend fun getCloudIdentityBindingSnapshot(): CloudIdentityBindingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCloudIdentityBinding(entity: CloudIdentityBindingEntity)

    /**
     * 条件 UPDATE：仅当 profileId 与 cloudUserId 仍匹配时写回可变字段（展示名/余额/时间戳）；
     * 返回受影响行数——0 行表示身份已切换或解绑，调用方必须丢弃响应（绝不 INSERT 过期绑定）。
     */
    @Query(
        """
        UPDATE cloud_identity_binding
        SET displayName = :displayName,
            peachBalanceMicropeach = :peachBalanceMicropeach,
            updatedAtEpochMillis = :updatedAtEpochMillis
        WHERE profileId = :profileId AND cloudUserId = :cloudUserId
        """
    )
    suspend fun updateCloudIdentityBindingMutableFieldsIfIdentityMatches(
        profileId: String,
        cloudUserId: String,
        displayName: String,
        peachBalanceMicropeach: Long,
        updatedAtEpochMillis: Long
    ): Int

    @Query("DELETE FROM cloud_identity_binding")
    suspend fun clearCloudIdentityBinding()

    @Query("SELECT * FROM library_booking_plans ORDER BY targetLocalDate DESC, targetLocalTime DESC")
    fun observeLibraryBookingPlans(): Flow<List<LibraryBookingPlanEntity>>

    @Query("SELECT * FROM library_booking_plans ORDER BY targetLocalDate DESC, targetLocalTime DESC")
    suspend fun getLibraryBookingPlansSnapshot(): List<LibraryBookingPlanEntity>

    @Query("SELECT * FROM library_booking_plans WHERE id = :id LIMIT 1")
    suspend fun getLibraryBookingPlanById(id: String): LibraryBookingPlanEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLibraryBookingPlan(plan: LibraryBookingPlanEntity)

    /**
     * null-literal 启动清洗的条件回写：只写清洗字段，并以读取快照的世代/状态版本/更新时间为守卫。
     * 返回 0 表示清洗快照与并发写入发生过交错，调用方必须放弃该行本轮清洗（安全优先）。
     */
    @Query(
        """
        UPDATE library_booking_plans
        SET preferredAreaName = :preferredAreaName,
            preferredSeatLabel = :preferredSeatLabel,
            externalBookingId = :externalBookingId,
            evidenceSha256 = :evidenceSha256,
            lastDiagnosticMessage = :lastDiagnosticMessage
        WHERE id = :id
          AND stateVersion = :expectedStateVersion
          AND generation = :expectedGeneration
          AND updatedAtEpochMillis = :expectedUpdatedAtEpochMillis
        """
    )
    suspend fun updateLibraryBookingPlanNullLiteralFieldsIfVersionUnchanged(
        id: String,
        expectedStateVersion: Int,
        expectedGeneration: Int,
        expectedUpdatedAtEpochMillis: Long,
        preferredAreaName: String,
        preferredSeatLabel: String,
        externalBookingId: String?,
        evidenceSha256: String?,
        lastDiagnosticMessage: String?
    ): Int

    @Query(
        """
        UPDATE library_booking_plans
        SET status = 'EXECUTING',
            fireStatus = 'DISPATCH_INTENT:' || :attemptId,
            stateVersion = stateVersion + 1,
            updatedAtEpochMillis = :nowEpochMillis
        WHERE id = :planId
          AND LENGTH(TRIM(:attemptId)) > 0
          AND executionMode = :expectedExecutionMode
          AND generation = :expectedGeneration
          AND fireAtEpochMillis = :expectedFireAtEpochMillis
          AND status IN ('ARMED', 'PRECHECK_OK', 'FINAL_CHECK_OK')
          AND fireStatus NOT LIKE 'DISPATCH_INTENT%'
        """
    )
    suspend fun claimBookingPlanForDispatch(
        planId: String,
        expectedExecutionMode: String,
        expectedGeneration: Int,
        expectedFireAtEpochMillis: Long,
        attemptId: String,
        nowEpochMillis: Long
    ): Int

    @Query(
        """
        UPDATE library_booking_plans
        SET stateVersion = stateVersion + 1,
            updatedAtEpochMillis = :nowEpochMillis
        WHERE id = :planId
          AND LENGTH(TRIM(:attemptId)) > 0
          AND executionMode = :expectedExecutionMode
          AND generation = :expectedGeneration
          AND fireAtEpochMillis = :expectedFireAtEpochMillis
          AND status = 'EXECUTING'
          AND fireStatus = 'DISPATCH_INTENT:' || :attemptId
        """
    )
    suspend fun retryBookingPlanDispatchForAttempt(
        planId: String,
        expectedExecutionMode: String,
        expectedGeneration: Int,
        expectedFireAtEpochMillis: Long,
        attemptId: String,
        nowEpochMillis: Long
    ): Int

    @Query(
        """
        SELECT COUNT(*) FROM library_booking_plans
        WHERE id = :planId
          AND LENGTH(TRIM(:attemptId)) > 0
          AND executionMode = :expectedExecutionMode
          AND generation = :expectedGeneration
          AND fireAtEpochMillis = :expectedFireAtEpochMillis
          AND status = 'EXECUTING'
          AND fireStatus = 'DISPATCH_INTENT:' || :attemptId
        """
    )
    suspend fun isBookingPlanOwnedByAttempt(
        planId: String,
        expectedExecutionMode: String,
        expectedGeneration: Int,
        expectedFireAtEpochMillis: Long,
        attemptId: String
    ): Int

    /**
     * PRECHECK 完成的单次胜者条件更新：只更新阶段字段，不用旧快照整行覆盖并发变更；
     * 返回 0 表示另一闹钟/恢复入口已抢先完成，或计划代次、执行模式、FIRE 毫秒已漂移。
     */
    @Query(
        """
        UPDATE library_booking_plans
        SET precheckStatus = 'PRECHECK_OK',
            status = CASE WHEN finalCheckStatus = 'FINAL_CHECK_OK' THEN status ELSE 'PRECHECK_OK' END,
            stateVersion = stateVersion + 1,
            lastDiagnosticMessage = CASE WHEN finalCheckStatus = 'FINAL_CHECK_OK' THEN lastDiagnosticMessage ELSE :diagnosticMessage END,
            updatedAtEpochMillis = MAX(updatedAtEpochMillis, :nowEpochMillis)
        WHERE id = :planId
          AND executionMode = :expectedExecutionMode
          AND generation = :expectedGeneration
          AND fireAtEpochMillis = :expectedFireAtEpochMillis
          AND status IN ('ARMED', 'PRECHECK_OK', 'FINAL_CHECK_OK')
          AND precheckStatus != 'PRECHECK_OK'
        """
    )
    suspend fun completeBookingPrecheckIfStillPending(
        planId: String,
        expectedExecutionMode: String,
        expectedGeneration: Int,
        expectedFireAtEpochMillis: Long,
        diagnosticMessage: String,
        nowEpochMillis: Long
    ): Int

    /** FINAL_CHECK 完成的单次胜者条件更新；语义与 [completeBookingPrecheckIfStillPending] 相同。 */
    @Query(
        """
        UPDATE library_booking_plans
        SET finalCheckStatus = 'FINAL_CHECK_OK',
            status = 'FINAL_CHECK_OK',
            stateVersion = stateVersion + 1,
            lastDiagnosticMessage = :diagnosticMessage,
            updatedAtEpochMillis = :nowEpochMillis
        WHERE id = :planId
          AND executionMode = :expectedExecutionMode
          AND generation = :expectedGeneration
          AND fireAtEpochMillis = :expectedFireAtEpochMillis
          AND status IN ('ARMED', 'PRECHECK_OK', 'FINAL_CHECK_OK')
          AND finalCheckStatus != 'FINAL_CHECK_OK'
        """
    )
    suspend fun completeBookingFinalCheckIfStillPending(
        planId: String,
        expectedExecutionMode: String,
        expectedGeneration: Int,
        expectedFireAtEpochMillis: Long,
        diagnosticMessage: String,
        nowEpochMillis: Long
    ): Int

    /**
     * 三阶段窗口 fail-closed 过期落库：只有计划代次、执行模式、FIRE 毫秒与活跃状态
     * 仍与门禁读取快照完全一致时才允许写入 EXPIRED；返回 0 表示并发状态已变化，
     * 调用方必须回读最新行且不得用旧快照覆盖。
     */
    @Query(
        """
        UPDATE library_booking_plans
        SET status = 'EXPIRED',
            fireStatus = 'EXPIRED',
            stateVersion = stateVersion + 1,
            remainingDays = 0,
            lastDiagnosticMessage = :diagnosticMessage,
            updatedAtEpochMillis = :nowEpochMillis
        WHERE id = :planId
          AND executionMode = :expectedExecutionMode
          AND generation = :expectedGeneration
          AND fireAtEpochMillis = :expectedFireAtEpochMillis
          AND status IN ('ARMED', 'PRECHECK_OK', 'FINAL_CHECK_OK')
          AND fireStatus NOT LIKE 'DISPATCH_INTENT%'
        """
    )
    suspend fun expireBookingPlanIfStillActiveForGeneration(
        planId: String,
        expectedExecutionMode: String,
        expectedGeneration: Int,
        expectedFireAtEpochMillis: Long,
        diagnosticMessage: String,
        nowEpochMillis: Long
    ): Int

    @Query(
        """
        UPDATE library_booking_plans
        SET status = 'CANCELLED',
            fireStatus = 'CANCELLED',
            generation = generation + 1,
            stateVersion = stateVersion + 1,
            remainingDays = 0,
            lastDiagnosticMessage = :diagnosticMessage,
            updatedAtEpochMillis = :nowEpochMillis
        WHERE id = :planId
          AND status IN ('ARMED', 'PRECHECK_OK', 'FINAL_CHECK_OK')
          AND fireStatus NOT LIKE 'DISPATCH_INTENT%'
        """
    )
    suspend fun cancelQueuedBookingPlanAtomically(
        planId: String,
        diagnosticMessage: String,
        nowEpochMillis: Long
    ): Int

    @Query("DELETE FROM library_booking_plans WHERE id = :id")
    suspend fun deleteLibraryBookingPlan(id: String)

    @Query("DELETE FROM library_booking_plans")
    suspend fun clearLibraryBookingPlans()

    @Query("SELECT * FROM parcel_items ORDER BY updatedAtEpochMillis DESC")
    fun observeParcelItems(): Flow<List<ParcelItemEntity>>

    @Query("SELECT * FROM parcel_items ORDER BY updatedAtEpochMillis DESC")
    suspend fun getParcelItemsSnapshot(): List<ParcelItemEntity>

    @Query("SELECT * FROM parcel_items WHERE trackingNumber = :trackingNumber LIMIT 1")
    suspend fun getParcelByTrackingNumber(trackingNumber: String): ParcelItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertParcelItem(item: ParcelItemEntity)

    @androidx.room.Transaction
    suspend fun upsertParcelItem(item: ParcelItemEntity) {
        val source = item.localInputProvider()
        if (source == null) {
            insertParcelItem(item)
            return
        }
        // 仅合并同一条运单的来源。标记、撤销和云端合并不按手录处理。
        val previous = getParcelByTrackingNumber(item.trackingNumber)
        check(previous == null || previous.id == item.id) { "该运单已变化，请重新核对" }
        insertParcelItem(item.withLocalInputSources(previous, source))
    }

    @Query("DELETE FROM parcel_items WHERE id = :id")
    suspend fun deleteParcelItemById(id: String)

    @Query("DELETE FROM parcel_items")
    suspend fun clearParcelItems()

    @Query("SELECT * FROM parcel_source_connections ORDER BY updatedAtEpochMillis DESC")
    fun observeParcelSourceConnections(): Flow<List<ParcelSourceConnectionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertParcelSourceConnection(conn: ParcelSourceConnectionEntity)

    @Query("DELETE FROM parcel_source_connections WHERE id = :id")
    suspend fun deleteParcelSourceConnection(id: String)

    @Query("DELETE FROM parcel_source_connections WHERE id = :id AND providerId = :providerId")
    suspend fun deleteParcelSourceConnectionForProvider(id: String, providerId: String)

    @Query("SELECT * FROM installed_extension_plugins ORDER BY pluginId ASC")
    fun observeInstalledExtensionPlugins(): Flow<List<InstalledExtensionPluginEntity>>

    @Query("SELECT * FROM installed_extension_plugins ORDER BY pluginId ASC")
    suspend fun getInstalledExtensionPluginsSnapshot(): List<InstalledExtensionPluginEntity>

    @Query("DELETE FROM installed_extension_plugins")
    suspend fun clearInstalledExtensionPlugins()

    @Query("DELETE FROM installed_extension_plugins WHERE pluginId = :pluginId")
    suspend fun deleteInstalledExtensionPlugin(pluginId: String)
}

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `cloud_identity_binding` (
                `profileId` TEXT NOT NULL,
                `cloudUserId` TEXT NOT NULL,
                `ssoIssuer` TEXT NOT NULL,
                `ssoSubject` TEXT NOT NULL,
                `displayName` TEXT NOT NULL,
                `peachBalanceMicropeach` INTEGER NOT NULL,
                `holdSupported` INTEGER NOT NULL,
                `linkedAtEpochMillis` INTEGER NOT NULL,
                `updatedAtEpochMillis` INTEGER NOT NULL,
                PRIMARY KEY(`profileId`)
            )
            """.trimIndent()
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `library_booking_plans` (
                `id` TEXT NOT NULL,
                `schoolId` TEXT NOT NULL,
                `executionMode` TEXT NOT NULL,
                `targetLocalDate` TEXT NOT NULL,
                `targetLocalTime` TEXT NOT NULL,
                `timezoneId` TEXT NOT NULL,
                `precheckAtEpochMillis` INTEGER NOT NULL,
                `finalCheckAtEpochMillis` INTEGER NOT NULL,
                `fireAtEpochMillis` INTEGER NOT NULL,
                `precheckStatus` TEXT NOT NULL,
                `finalCheckStatus` TEXT NOT NULL,
                `fireStatus` TEXT NOT NULL,
                `preferredAreaName` TEXT NOT NULL,
                `preferredSeatLabel` TEXT NOT NULL,
                `allowAlternativeSeat` INTEGER NOT NULL,
                `cloudJobId` TEXT,
                `externalBookingId` TEXT,
                `evidenceSha256` TEXT,
                `priceMicropeach` INTEGER NOT NULL,
                `paymentState` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `stateVersion` INTEGER NOT NULL,
                `generation` INTEGER NOT NULL,
                `lastDiagnosticMessage` TEXT,
                `createdAtEpochMillis` INTEGER NOT NULL,
                `updatedAtEpochMillis` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_library_booking_plans_targetLocalDate_executionMode` ON `library_booking_plans` (`targetLocalDate`, `executionMode`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_library_booking_plans_status` ON `library_booking_plans` (`status`)"
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `parcel_items` (
                `id` TEXT NOT NULL,
                `trackingNumber` TEXT NOT NULL,
                `carrierCode` TEXT NOT NULL,
                `carrierName` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `pickupCode` TEXT,
                `stationName` TEXT,
                `itemTitle` TEXT,
                `estimatedDeliveryText` TEXT NOT NULL,
                `sourcesJson` TEXT NOT NULL,
                `fieldProvenanceJson` TEXT NOT NULL,
                `checkpointsJson` TEXT NOT NULL,
                `createdAtEpochMillis` INTEGER NOT NULL,
                `updatedAtEpochMillis` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_parcel_items_trackingNumber` ON `parcel_items` (`trackingNumber`)"
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_parcel_items_status` ON `parcel_items` (`status`)"
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `parcel_source_connections` (
                `id` TEXT NOT NULL,
                `providerId` TEXT NOT NULL,
                `accountAlias` TEXT NOT NULL,
                `authorityStatus` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `updatedAtEpochMillis` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )
            """.trimIndent()
        )
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_parcel_source_connections_providerId` ON `parcel_source_connections` (`providerId`)"
        )
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS `installed_extension_plugins` (
                `pluginId` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `activeVersion` TEXT NOT NULL,
                `previousVersion` TEXT,
                `schemaFormat` TEXT NOT NULL,
                `status` TEXT NOT NULL,
                `grantedPermissionsJson` TEXT NOT NULL,
                `uiSlotsJson` TEXT NOT NULL,
                `updatedAtEpochMillis` INTEGER NOT NULL,
                PRIMARY KEY(`pluginId`)
            )
            """.trimIndent()
        )
    }
}

val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        val existingColumns = mutableSetOf<String>()
        db.query("PRAGMA table_info(`library_booking_plans`)").use { cursor ->
            val nameIndex = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (nameIndex >= 0) {
                    existingColumns += cursor.getString(nameIndex)
                }
            }
        }
        if ("repeatDays" !in existingColumns) {
            db.execSQL("ALTER TABLE `library_booking_plans` ADD COLUMN `repeatDays` INTEGER NOT NULL DEFAULT 1")
        }
        if ("remainingDays" !in existingColumns) {
            db.execSQL("ALTER TABLE `library_booking_plans` ADD COLUMN `remainingDays` INTEGER NOT NULL DEFAULT 1")
        }
        db.execSQL(
            """
            UPDATE `library_booking_plans`
            SET `remainingDays` = 0
            WHERE `status` NOT IN ('ARMED', 'PRECHECK_OK', 'FINAL_CHECK_OK')
            """.trimIndent()
        )
    }
}

val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        val existingColumns = mutableSetOf<String>()
        db.query("PRAGMA table_info(`library_booking_plans`)").use { cursor ->
            val nameIndex = cursor.getColumnIndex("name")
            while (cursor.moveToNext()) {
                if (nameIndex >= 0) {
                    existingColumns += cursor.getString(nameIndex)
                }
            }
        }
        if ("ownerCloudUserId" !in existingColumns) {
            db.execSQL("ALTER TABLE `library_booking_plans` ADD COLUMN `ownerCloudUserId` TEXT")
        }
        if ("ownerStudentId" !in existingColumns) {
            db.execSQL("ALTER TABLE `library_booking_plans` ADD COLUMN `ownerStudentId` TEXT")
        }
        db.execSQL(
            "CREATE INDEX IF NOT EXISTS `index_library_booking_plans_ownerCloudUserId` ON `library_booking_plans` (`ownerCloudUserId`)"
        )
        db.execSQL(
            """
            UPDATE `library_booking_plans`
            SET `ownerCloudUserId` = (
                SELECT TRIM(`cloudUserId`)
                FROM `cloud_identity_binding`
                WHERE TRIM(IFNULL(`cloudUserId`, '')) != ''
                LIMIT 1
            )
            WHERE `executionMode` = 'CLOUD_HOSTED'
              AND TRIM(IFNULL(`ownerCloudUserId`, '')) = ''
              AND (
                SELECT COUNT(DISTINCT TRIM(`cloudUserId`))
                FROM `cloud_identity_binding`
                WHERE TRIM(IFNULL(`cloudUserId`, '')) != ''
              ) = 1
            """.trimIndent()
        )
        db.execSQL(
            """
            UPDATE `library_booking_plans`
            SET `ownerStudentId` = (
                SELECT TRIM(`schoolId`)
                FROM `student_profile`
                WHERE TRIM(IFNULL(`schoolId`, '')) != ''
                LIMIT 1
            )
            WHERE TRIM(IFNULL(`ownerStudentId`, '')) = ''
              AND (
                SELECT COUNT(DISTINCT TRIM(`schoolId`))
                FROM `student_profile`
                WHERE TRIM(IFNULL(`schoolId`, '')) != ''
              ) = 1
            """.trimIndent()
        )
        db.execSQL(
            """
            UPDATE `library_booking_plans`
            SET `status` = 'NEEDS_RECONFIRMATION',
                `remainingDays` = 0
            WHERE `executionMode` = 'CLOUD_HOSTED'
              AND TRIM(IFNULL(`ownerCloudUserId`, '')) = ''
              AND `status` IN ('ARMED', 'PRECHECK_OK', 'FINAL_CHECK_OK')
            """.trimIndent()
        )
    }
}
