package cn.edu.haut.campus.core.database

import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SnapshotCompleteness
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.packages.PackageException
import cn.edu.haut.campus.core.packages.datapack.DIS_DATAPACK_SIGNATURE_SCHEME
import cn.edu.haut.campus.core.packages.datapack.DataPackFreshness
import cn.edu.haut.campus.core.packages.datapack.DataPackTrustRoot
import cn.edu.haut.campus.core.packages.datapack.DetachedDataPackSignature
import cn.edu.haut.campus.core.packages.datapack.DisDatapack
import cn.edu.haut.campus.core.packages.datapack.DisDatapackLoader
import cn.edu.haut.campus.core.packages.datapack.catalog.CatalogException
import cn.edu.haut.campus.core.packages.datapack.catalog.CatalogFailure
import cn.edu.haut.campus.core.packages.datapack.catalog.DataPackCatalogClient
import cn.edu.haut.campus.core.packages.datapack.catalog.DataPackCatalogPage
import cn.edu.haut.campus.core.packages.datapack.catalog.DataPackCatalogTransport
import cn.edu.haut.campus.core.packages.datapack.catalog.DataPackCatalogVersion
import cn.edu.haut.campus.core.packages.manifest.PackageVersion
import java.io.IOException
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class InstalledContentPack(
    val packId: String,
    val version: PackageVersion,
    val title: String,
    val reviewBy: LocalDate,
    val reviewDue: Boolean,
    val stale: Boolean,
    val retired: Boolean,
    val publisherTrusted: Boolean,
    val provenance: DataProvenance
)

data class ContentPackCatalogSnapshot(
    val installed: List<InstalledContentPack>,
    val directory: DataPackCatalogPage?,
    val failure: CatalogFailure?
)

data class InstalledContentPackContent(
    val pack: DisDatapack,
    val provenance: DataProvenance,
    val stale: Boolean,
    val reviewDue: Boolean
)

internal interface ContentPackSessionAccess {
    suspend fun snapshot(): CampusRepository.CloudIdentitySessionSnapshot?
    suspend fun token(snapshot: CampusRepository.CloudIdentitySessionSnapshot): String
    suspend fun <T> withCurrent(snapshot: CampusRepository.CloudIdentitySessionSnapshot, block: suspend () -> T): T
}

/** 每个实例仅绑定一个活跃 Profile。网络和验签均在屏障外，读写在复核身份后进入持久提交。 */
class ContentPackCatalogRepository internal constructor(
    private val database: HautDatabase,
    private val scope: SchoolAccountScope,
    private val sessions: ContentPackSessionAccess,
    private val boundIdentity: CampusRepository.CloudIdentitySessionSnapshot?,
    private val trustRoot: DataPackTrustRoot?,
    private val transportFor: (CampusRepository.CloudIdentitySessionSnapshot, String) -> DataPackCatalogTransport,
    private val clock: Clock
) {
    suspend fun refresh(cursor: String? = null): ContentPackCatalogSnapshot {
        val identity = snapshot()
        val store = store(identity)
        val installed = sessions.withCurrent(identity) { store.list() }
        val rechecked = mutableSetOf<Pair<String, String>>()
        val directory = try {
            val client = onlineClient(identity)
            for (record in installed.filterNot { it.retired }) {
                val version = PackageVersion(record.version)
                val remote = try {
                    network { client.detail(record.packId, version) }
                } catch (error: CatalogException) {
                    if (error.failure == CatalogFailure.NOT_FOUND) continue
                    throw error
                }
                sessions.withCurrent(identity) {
                    if (remote.retired) {
                        store.retire(record.packId, version, clock.millis())
                    } else {
                        store.recheck(remote, clock.millis())
                        rechecked += record.packId to record.version
                    }
                }
            }
            network { client.list(cursor) }
        } catch (error: CatalogException) {
            if (error.failure in setOf(
                    CatalogFailure.SESSION_CHANGED, CatalogFailure.ACCESS_DENIED, CatalogFailure.AUTH_REQUIRED
                )
            ) throw error
            return sessions.withCurrent(identity) {
                ContentPackCatalogSnapshot(store.list().map { it.present(stale = true) }, null, error.failure)
            }
        }
        return sessions.withCurrent(identity) {
            val rows = store.list().map { it.present(stale = (it.packId to it.version) !in rechecked) }
            ContentPackCatalogSnapshot(rows, directory, null)
        }
    }

    suspend fun install(packId: String, version: PackageVersion) {
        val identity = snapshot()
        val store = store(identity)
        val client = onlineClient(identity)
        val details = network { client.detail(packId, version) }
        if (details.retired) retire(identity, store, details)
        val root = details.requireTrusted(trustRoot)
        val bytes = try {
            network { client.download(details) }
        } catch (error: CatalogException) {
            if (error.failure == CatalogFailure.RETIRED) retire(identity, store, details)
            throw error
        }
        val verified = withContext(Dispatchers.Default) { details.verifyArtifact(bytes, root) }
        // 大文件验签期间可能下架。再次查精确版本并锁定不可变字段，再提交本地登记。
        val current = network { client.detail(packId, version) }
        if (current.retired) retire(identity, store, current)
        if (current != details) throw CatalogException(CatalogFailure.INVALID_ARTIFACT)
        sessions.withCurrent(identity) { store.install(details, verified, clock.millis()) }
    }

    suspend fun readInstalled(packId: String): InstalledContentPackContent {
        val identity = snapshot()
        val store = store(identity)
        val selected = sessions.withCurrent(identity) { store.metadata(packId) }
        if (selected.retired) throw CatalogException(CatalogFailure.RETIRED)
        val stale = try {
            val client = onlineClient(identity)
            val current = network { client.detail(packId, PackageVersion(selected.version)) }
            if (current.retired) retire(identity, store, current)
            sessions.withCurrent(identity) { store.recheck(current, clock.millis()) }
            false
        } catch (error: CatalogException) {
            if (error.failure !in setOf(
                    CatalogFailure.UNAVAILABLE,
                    CatalogFailure.NOT_FOUND,
                    CatalogFailure.UNSUPPORTED
                )
            ) {
                throw error
            }
            true
        }
        val (record, bytes) = sessions.withCurrent(identity) { store.load(packId) }
        if (record.version != selected.version) throw CatalogException(CatalogFailure.VERSION_CONFLICT)
        val root = trustRoot?.takeIf { record.publisherFingerprint in it.fingerprints }
            ?: throw CatalogException(CatalogFailure.UNTRUSTED_PUBLISHER)
        val pack = withContext(Dispatchers.Default) {
            if (Digests.sha256Hex(bytes) != record.artifactSha256) throw CatalogException(CatalogFailure.INVALID_ARTIFACT)
            val signature = DetachedDataPackSignature(
                "Ed25519", DIS_DATAPACK_SIGNATURE_SCHEME, record.publisherFingerprint,
                record.signatureBase64, record.signedPayloadSha256
            )
            val verified = try {
                DisDatapackLoader.verify(bytes, signature, root).pack
            } catch (_: PackageException) {
                throw CatalogException(CatalogFailure.INVALID_ARTIFACT)
            }
            if (verified.schoolId != scope.schoolId.value || verified.packId != packId ||
                verified.version != record.version || verified.kind.wireId != record.kind ||
                verified.reviewBy != record.reviewBy || verified.verificationLevel.name != record.verificationLevel
            ) throw CatalogException(CatalogFailure.INVALID_ARTIFACT)
            verified
        }
        return sessions.withCurrent(identity) {
            store.requireUsable(record)
            InstalledContentPackContent(
                pack, record.provenance(), stale,
                DisDatapackLoader.freshness(pack, LocalDate.now(clock)) == DataPackFreshness.REVIEW_DUE
            )
        }
    }

    private suspend fun snapshot(): CampusRepository.CloudIdentitySessionSnapshot {
        val session = boundIdentity ?: throw CatalogException(CatalogFailure.AUTH_REQUIRED)
        if (session != sessions.snapshot() || session.profileId != scope.profileId.value || session.cloudUserId.isBlank()) {
            throw CatalogException(CatalogFailure.SESSION_CHANGED)
        }
        return session
    }

    private suspend fun onlineClient(identity: CampusRepository.CloudIdentitySessionSnapshot): DataPackCatalogClient {
        sessions.withCurrent(identity) { Unit }
        val token = network { sessions.token(identity) }.takeIf { it.isNotBlank() }
            ?: throw CatalogException(CatalogFailure.UNAVAILABLE)
        val transport = transportFor(identity, token)
        return DataPackCatalogClient(scope.schoolId, DataPackCatalogTransport { request ->
            sessions.withCurrent(identity) { Unit }
            transport.get(request)
        })
    }

    private suspend fun retire(
        identity: CampusRepository.CloudIdentitySessionSnapshot,
        store: RoomContentPackStore,
        version: DataPackCatalogVersion
    ): Nothing {
        sessions.withCurrent(identity) { store.retire(version.packId, version.version, clock.millis()) }
        throw CatalogException(CatalogFailure.RETIRED)
    }

    private fun store(identity: CampusRepository.CloudIdentitySessionSnapshot): RoomContentPackStore {
        val authority = Digests.sha256Hex(identity.apiBaseUrl, identity.cloudUserId, identity.ssoSubject)
        return RoomContentPackStore(database, scope, authority)
    }

    private fun InstalledContentPackRecord.present(stale: Boolean): InstalledContentPack {
        val date = LocalDate.parse(reviewBy)
        return InstalledContentPack(
            packId, PackageVersion(version), title, date, LocalDate.now(clock).isAfter(date),
            stale = stale && !retired, retired = retired,
            publisherTrusted = trustRoot?.fingerprints?.contains(publisherFingerprint) == true,
            provenance = provenance()
        )
    }

    private fun InstalledContentPackRecord.provenance() = DataProvenance(
        providerId = "cloud-content-catalog",
        schoolId = scope.schoolId,
        accountId = scope.accountId,
        sourceSystem = "dis-datapack/v1",
        sourceRecordId = packId,
        fetchedAt = Instant.ofEpochMilli(installedAtMillis),
        completeness = SnapshotCompleteness.COMPLETE,
        trust = VerificationLevel.valueOf(verificationLevel),
        contentRevision = version
    )

    private suspend fun <T> network(block: suspend () -> T): T = try {
        block()
    } catch (_: IOException) {
        throw CatalogException(CatalogFailure.UNAVAILABLE)
    } catch (_: SecurityException) {
        throw CatalogException(CatalogFailure.ACCESS_DENIED)
    }
}
