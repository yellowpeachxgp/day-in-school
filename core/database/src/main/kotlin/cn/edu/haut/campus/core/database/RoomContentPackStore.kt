package cn.edu.haut.campus.core.database

import androidx.room.withTransaction
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.packages.datapack.VerifiedDataPack
import cn.edu.haut.campus.core.packages.datapack.catalog.CatalogException
import cn.edu.haut.campus.core.packages.datapack.catalog.CatalogFailure
import cn.edu.haut.campus.core.packages.datapack.catalog.DataPackCatalogVersion
import cn.edu.haut.campus.core.packages.datapack.catalog.MAX_CATALOG_ARTIFACT_BYTES
import cn.edu.haut.campus.core.packages.manifest.PackageVersion

internal class RoomContentPackStore(
    private val database: HautDatabase,
    scope: SchoolAccountScope,
    private val authority: String
) {
    private val dao = database.installedContentPackDao()
    private val profile = scope.profileId.value
    private val school = scope.schoolId.value

    suspend fun list(): List<InstalledContentPackRecord> = dao.list(profile, school, authority)

    suspend fun metadata(id: String): InstalledContentPackRecord =
        dao.read(profile, school, authority, id) ?: throw CatalogException(CatalogFailure.NOT_FOUND)

    suspend fun retire(id: String, version: PackageVersion, nowMillis: Long) =
        dao.retire(profile, school, authority, id, version.value, nowMillis)

    suspend fun recheck(version: DataPackCatalogVersion, nowMillis: Long) = database.withTransaction {
        val previous = dao.read(profile, school, authority, version.packId) ?: return@withTransaction
        if (previous.version != version.version.value || previous.retired) return@withTransaction
        if (!previous.matches(version)) throw CatalogException(CatalogFailure.INVALID_ARTIFACT)
        dao.markChecked(profile, school, authority, version.packId, version.version.value, nowMillis)
    }

    suspend fun install(version: DataPackCatalogVersion, verified: VerifiedDataPack, nowMillis: Long) =
        database.withTransaction {
            check(version.school.value == school && verified.pack.schoolId == school && !version.retired)
            val previous = dao.read(profile, school, authority, version.packId)
            if (previous != null) {
                val order = version.version.compareTo(PackageVersion(previous.version))
                if (order < 0 || order == 0 && (previous.retired || !previous.matches(version))) {
                    throw CatalogException(CatalogFailure.VERSION_CONFLICT)
                }
                if (order == 0) {
                    dao.markChecked(profile, school, authority, version.packId, version.version.value, nowMillis)
                    return@withTransaction
                }
            }
            dao.save(
                InstalledContentPackEntity(
                    profileId = profile,
                    schoolId = school,
                    authorityId = authority,
                    packId = version.packId,
                    version = version.version.value,
                    kind = version.kind.wireId,
                    title = verified.pack.items.first().title,
                    reviewBy = version.reviewBy.toString(),
                    verificationLevel = version.verificationLevel.name,
                    artifactSha256 = version.artifactSha256,
                    artifactSize = version.artifactSizeBytes,
                    publisherFingerprint = version.signature.publicKeyFingerprint,
                    signatureBase64 = version.signature.valueBase64,
                    signedPayloadSha256 = version.signature.signedPayloadSha256,
                    installedAtMillis = nowMillis,
                    checkedAtMillis = nowMillis,
                    retired = false,
                    artifact = verified.decoded.canonicalBytes
                )
            )
        }

    suspend fun load(id: String): Pair<InstalledContentPackRecord, ByteArray> = database.withTransaction {
        val record = metadata(id)
        if (record.retired) throw CatalogException(CatalogFailure.RETIRED)
        if (record.artifactSize !in 1..MAX_CATALOG_ARTIFACT_BYTES ||
            dao.artifactLength(profile, school, authority, id) != record.artifactSize
        ) throw CatalogException(CatalogFailure.INVALID_ARTIFACT)
        val bytes = ByteArray(record.artifactSize)
        var offset = 0
        while (offset < bytes.size) {
            val count = minOf(bytes.size - offset, ARTIFACT_CHUNK_BYTES)
            val chunk = dao.readChunk(profile, school, authority, id, offset + 1, count)
                ?.takeIf { it.size == count } ?: throw CatalogException(CatalogFailure.INVALID_ARTIFACT)
            chunk.copyInto(bytes, offset)
            offset += count
        }
        record to bytes
    }

    suspend fun requireUsable(record: InstalledContentPackRecord) {
        val live = dao.read(profile, school, authority, record.packId) ?: throw CatalogException(CatalogFailure.NOT_FOUND)
        if (live.retired) throw CatalogException(CatalogFailure.RETIRED)
        if (live.version != record.version || live.artifactSha256 != record.artifactSha256) {
            throw CatalogException(CatalogFailure.VERSION_CONFLICT)
        }
    }

    private fun InstalledContentPackRecord.matches(version: DataPackCatalogVersion): Boolean =
        kind == version.kind.wireId &&
            artifactSha256 == version.artifactSha256 && artifactSize == version.artifactSizeBytes &&
            publisherFingerprint == version.signature.publicKeyFingerprint && signatureBase64 == version.signature.valueBase64 &&
            signedPayloadSha256 == version.signature.signedPayloadSha256 && reviewBy == version.reviewBy.toString() &&
            verificationLevel == version.verificationLevel.name

    private companion object {
        const val ARTIFACT_CHUNK_BYTES = 256 * 1024
    }
}
