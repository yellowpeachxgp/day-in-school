package cn.edu.haut.campus.core.database

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Entity(tableName = "installed_content_packs", primaryKeys = ["profileId", "schoolId", "authorityId", "packId"])
data class InstalledContentPackEntity(
    val profileId: String,
    val schoolId: String,
    val authorityId: String,
    val packId: String,
    val version: String,
    val kind: String,
    val title: String,
    val reviewBy: String,
    val verificationLevel: String,
    val artifactSha256: String,
    val artifactSize: Int,
    val publisherFingerprint: String,
    val signatureBase64: String,
    val signedPayloadSha256: String,
    val installedAtMillis: Long,
    val checkedAtMillis: Long,
    val retired: Boolean,
    val artifact: ByteArray?
)

data class InstalledContentPackRecord(
    val packId: String,
    val version: String,
    val kind: String,
    val title: String,
    val reviewBy: String,
    val verificationLevel: String,
    val artifactSha256: String,
    val artifactSize: Int,
    val publisherFingerprint: String,
    val signatureBase64: String,
    val signedPayloadSha256: String,
    val installedAtMillis: Long,
    val checkedAtMillis: Long,
    val retired: Boolean
)

private const val PACK_COLUMNS =
    "packId, version, kind, title, reviewBy, verificationLevel, artifactSha256, artifactSize, " +
        "publisherFingerprint, signatureBase64, signedPayloadSha256, installedAtMillis, checkedAtMillis, retired"
private const val PACK_OWNER = "profileId = :profile AND schoolId = :school AND authorityId = :authority"

@Dao
interface InstalledContentPackDao {
    @Query("SELECT " + PACK_COLUMNS + " FROM installed_content_packs WHERE " + PACK_OWNER + " ORDER BY packId")
    suspend fun list(profile: String, school: String, authority: String): List<InstalledContentPackRecord>

    @Query("SELECT " + PACK_COLUMNS + " FROM installed_content_packs WHERE " + PACK_OWNER + " AND packId = :id")
    suspend fun read(profile: String, school: String, authority: String, id: String): InstalledContentPackRecord?

    // 单个包可达 16MiB，读取时只投影小片段，不能把整个 BLOB 塞进 Android CursorWindow。
    @Query(
        "SELECT substr(artifact, :start, :size) FROM installed_content_packs WHERE " + PACK_OWNER +
            " AND packId = :id AND retired = 0"
    )
    suspend fun readChunk(profile: String, school: String, authority: String, id: String, start: Int, size: Int): ByteArray?

    @Query("SELECT length(artifact) FROM installed_content_packs WHERE " + PACK_OWNER + " AND packId = :id")
    suspend fun artifactLength(profile: String, school: String, authority: String, id: String): Int?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(row: InstalledContentPackEntity)

    @Query(
        "UPDATE installed_content_packs SET retired = 1, artifact = NULL, checkedAtMillis = :nowMillis WHERE " +
            PACK_OWNER + " AND packId = :id AND version = :version AND retired = 0"
    )
    suspend fun retire(profile: String, school: String, authority: String, id: String, version: String, nowMillis: Long): Int

    @Query(
        "UPDATE installed_content_packs SET checkedAtMillis = :nowMillis WHERE " + PACK_OWNER +
            " AND packId = :id AND version = :version AND retired = 0"
    )
    suspend fun markChecked(profile: String, school: String, authority: String, id: String, version: String, nowMillis: Long)

    @Query("DELETE FROM installed_content_packs WHERE profileId = :profileId")
    suspend fun clearProfile(profileId: String): Int
}

val MIGRATION_14_15 = object : Migration(14, 15) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS installed_content_packs (
                profileId TEXT NOT NULL,
                schoolId TEXT NOT NULL,
                authorityId TEXT NOT NULL,
                packId TEXT NOT NULL,
                version TEXT NOT NULL,
                kind TEXT NOT NULL,
                title TEXT NOT NULL,
                reviewBy TEXT NOT NULL,
                verificationLevel TEXT NOT NULL,
                artifactSha256 TEXT NOT NULL,
                artifactSize INTEGER NOT NULL,
                publisherFingerprint TEXT NOT NULL,
                signatureBase64 TEXT NOT NULL,
                signedPayloadSha256 TEXT NOT NULL,
                installedAtMillis INTEGER NOT NULL,
                checkedAtMillis INTEGER NOT NULL,
                retired INTEGER NOT NULL,
                artifact BLOB,
                PRIMARY KEY(profileId, schoolId, authorityId, packId)
            )
            """.trimIndent()
        )
    }
}
