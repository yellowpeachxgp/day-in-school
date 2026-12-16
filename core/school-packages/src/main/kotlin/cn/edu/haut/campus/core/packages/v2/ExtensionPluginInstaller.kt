package cn.edu.haut.campus.core.packages.v2

import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.packages.PackageError
import cn.edu.haut.campus.core.packages.PackageException
import cn.edu.haut.campus.core.packages.crypto.PublisherKeyRegistry
import cn.edu.haut.campus.core.packages.manifest.PackageVersion
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** 预览与实际安装共享同一份不可变解包结果，确认时仍按当前目录重新验签。 */
class ExtensionArchiveReview internal constructor(
    internal val owner: ExtensionPluginInstaller,
    internal val revision: Long,
    internal val unpacked: UnpackedExtensionPack,
    val schoolId: String,
    val publisher: ExtensionPublisherInfo?,
    val currentVersion: String?,
    val requiresAuthorization: Boolean,
    val manifestDigest: String
) {
    val manifest: ExtensionManifestV2 get() = unpacked.manifest
}

/** Result of installing or updating a declarative extension package. */
data class ExtensionInstallResult(
    val installation: ExtensionInstallation,
    val manifestDigest: String,
    val cleanup: ExtensionCleanupResult? = null
)

/**
 * Single Android v2 install path: signed manifest parse → trust-root signature check →
 * artifact digest validation → staged atomic file activation → scoped permission state.
 * There is deliberately no API that accepts a plugin name/id/version without the signed package.
 */
class ExtensionPluginInstaller(
    private val store: ExtensionPluginFileStore,
    private val keys: PublisherKeyRegistry,
    private val currentHostApi: Int = 2,
    directoryIssuers: PublisherKeyRegistry? = null,
    private val nowEpochMillis: () -> Long = { System.currentTimeMillis() }
) {
    private val directory = ExtensionPublisherDirectory(store, keys, directoryIssuers)
    val directoryConfigured: Boolean get() = directory.configured
    val builtInPublishers: Set<String> get() = keys.publishers

    @Synchronized
    fun publisherSnapshot(schoolId: String): ExtensionPublisherSnapshot = directory.list(schoolId)

    @Synchronized
    fun reviewPublisher(schoolId: String, document: ByteArray): ExtensionPublisherReview =
        directory.review(this, schoolId, document)

    @Synchronized
    fun approvePublisher(schoolId: String, review: ExtensionPublisherReview) {
        directory.approve(this, schoolId, review)
        bump()
    }

    @Synchronized
    fun revokePublisher(schoolId: String, reviewed: ExtensionPublisherInfo) {
        directory.revoke(schoolId, reviewed)
        bump()
    }

    private val revisionState = MutableStateFlow(0L)
    val revision: StateFlow<Long> = revisionState

    @Synchronized
    fun install(
        manifestBytes: ByteArray,
        artifactMap: Map<String, ByteArray>,
        schoolId: String
    ): ExtensionInstallResult {
        // 旧外观只能安装内置发布者。独立发布者必须经过签名包预览和显式确认。
        val verified = ExtensionPackageVerifier.verify(manifestBytes, artifactMap, keys, currentHostApi)
        return installVerified(verified, schoolId, null)
    }

    private fun installVerified(
        verified: VerifiedExtensionPackage,
        schoolId: String,
        grantId: String?
    ): ExtensionInstallResult {
        val manifest = verified.manifest
        val prior = store.loadInstallation(schoolId, manifest.pluginId)
        if (prior != null && prior.publisherId != verified.publisherId) {
            throw PackageException(PackageError.PACKAGE_ID_MISMATCH, "不能通过升级更换发布者")
        }
        if (prior != null && grantId != null && manifest.version < PackageVersion(prior.activeVersion)) {
            throw PackageException(PackageError.ROLLBACK_UNAVAILABLE, "降级请使用已验签的回滚版本")
        }
        val versionAlreadyPresent = store.versionExists(manifest.pluginId, manifest.version.value)
        if (versionAlreadyPresent) {
            val stored = loadVerifiedStoredPackage(schoolId, manifest.pluginId, manifest.version.value, verified.publisherId)
            val artifactsMatch = stored.artifactMap.size == verified.artifactMap.size &&
                verified.artifactMap.all { (path, bytes) -> stored.artifactMap[path]?.contentEquals(bytes) == true }
            if (stored.publisherId != verified.publisherId || stored.manifestDigest != verified.manifestDigest || !artifactsMatch) {
                throw PackageException(PackageError.PACKAGE_ID_MISMATCH, "相同插件版本的签名内容与已保存版本不一致")
            }
        }
        val now = nowEpochMillis()
        val existing = prior?.takeIf { it.publisherGrantId == grantId }
        val targetPermissions = manifest.permissions.toList()
        val uiSlotsJson = extractUiSlotsJson(verified.manifestBytes)

        val next = if (existing == null) {
            ExtensionInstallation(
                pluginId = manifest.pluginId,
                schoolId = schoolId,
                name = manifest.name,
                schemaFormat = manifest.schemaVersion,
                activeVersion = manifest.version.value,
                previousVersion = null,
                pendingVersion = null,
                pendingPermissions = emptyList(),
                status = "ENABLED",
                grantedPermissions = targetPermissions,
                uiSlotsJson = uiSlotsJson,
                publisherId = verified.publisherId,
                publisherGrantId = grantId,
                installedAtEpochMillis = now,
                updatedAtEpochMillis = now
            )
        } else {
            val currentGranted = existing.grantedPermissions.distinct()
            val added = targetPermissions.filter { it !in currentGranted }
            if (added.isNotEmpty()) {
                existing.copy(
                    activeVersion = existing.activeVersion,
                    previousVersion = existing.previousVersion,
                    pendingVersion = manifest.version.value,
                    pendingPermissions = added,
                    status = if (existing.status == "DISABLED") "DISABLED" else "PENDING_PERMISSION_REVIEW",
                    grantedPermissions = currentGranted,
                    publisherId = verified.publisherId,
                    updatedAtEpochMillis = now
                )
            } else {
                existing.copy(
                    name = manifest.name,
                    schemaFormat = manifest.schemaVersion,
                    activeVersion = manifest.version.value,
                    previousVersion = if (existing.activeVersion != manifest.version.value) existing.activeVersion else existing.previousVersion,
                    pendingVersion = null,
                    pendingPermissions = emptyList(),
                    status = if (existing.status == "DISABLED") "DISABLED" else "ENABLED",
                    grantedPermissions = targetPermissions.filter { it in currentGranted },
                    uiSlotsJson = uiSlotsJson,
                    publisherId = verified.publisherId,
                    updatedAtEpochMillis = now
                )
            }
        }

        if (!versionAlreadyPresent) store.saveVersion(verified)
        try {
            store.saveInstallation(next)
        } catch (error: Exception) {
            if (!versionAlreadyPresent) {
                store.deleteVersion(manifest.pluginId, manifest.version.value)
            }
            throw error
        }
        bump()
        return ExtensionInstallResult(next, verified.manifestDigest)
    }

    fun installArchive(zipBytes: ByteArray, schoolId: String): ExtensionInstallResult {
        val unpacked = ExtensionPackZip.unpack(zipBytes)
        return install(unpacked.copyOfManifestBytes(), unpacked.artifacts(), schoolId)
    }

    private fun UnpackedExtensionPack.artifacts(): Map<String, ByteArray> =
        artifactPaths().associateWith { path ->
            copyOfArtifact(path) ?: throw PackageException(PackageError.FILE_MISSING, "严格解包结果缺少产物")
        }

    @Synchronized
    fun reviewArchive(zipBytes: ByteArray, schoolId: String): ExtensionArchiveReview {
        val unpacked = ExtensionPackZip.unpack(zipBytes)
        val (verified, record) = verifyArchive(unpacked, schoolId)
        val prior = store.loadInstallation(schoolId, verified.manifest.pluginId)
        return ExtensionArchiveReview(
            this, revision.value, unpacked, schoolId, record?.info, prior?.activeVersion,
            prior == null || prior.publisherGrantId != record?.grantId, verified.manifestDigest
        )
    }

    @Synchronized
    fun installReviewedArchive(schoolId: String, review: ExtensionArchiveReview): ExtensionInstallResult {
        if (review.owner !== this || review.schoolId != schoolId || review.revision != revision.value) staleReview()
        val (verified, record) = verifyArchive(review.unpacked, schoolId)
        if (review.publisher != record?.info || review.manifestDigest != verified.manifestDigest) staleReview()
        return installVerified(verified, schoolId, record?.grantId)
    }

    private fun staleReview(): Nothing =
        throw PackageException(PackageError.PERMISSION_REAUTHORIZATION_REQUIRED, "发布者或插件已变化，请重新审核")

    private fun verifyArchive(unpacked: UnpackedExtensionPack, school: String): Pair<VerifiedExtensionPackage, PublisherRecord?> {
        var record: PublisherRecord? = null
        val verified = ExtensionPackageVerifier.verifyWith(
            unpacked.copyOfManifestBytes(), unpacked.artifacts(), currentHostApi
        ) { id, plugin ->
            keys.keyFor(id) ?: directory.find(school, id)?.takeIf { it.permits(plugin) }?.let { approved ->
                unpacked.embeddedPublicKeyBase64?.let { embedded ->
                    if (!ExtensionPublicKeyCodec.spkiBase64ToRaw(embedded).contentEquals(approved.key)) {
                        throw PackageException(PackageError.SIGNATURE_INVALID, "包内公钥与已审核的发布者不一致")
                    }
                }
                record = approved
                approved.key
            }
        }
        return verified to record
    }

    @Synchronized
    fun snapshot(): List<ExtensionInstallation> = store.listInstallations().map(::effectiveInstallation)

    @Synchronized
    fun snapshot(schoolId: String): List<ExtensionInstallation> =
        store.listInstallations().filter { it.schoolId == schoolId }.map(::effectiveInstallation)

    @Synchronized
    fun installation(schoolId: String, pluginId: String): ExtensionInstallation? =
        store.loadInstallation(schoolId, pluginId)?.let(::effectiveInstallation)

    private fun trusted(installation: ExtensionInstallation): Boolean {
        if (keys.keyFor(installation.publisherId) != null) return installation.publisherGrantId == null
        val grant = installation.publisherGrantId ?: return false
        return runCatching {
            val current = directory.find(installation.schoolId, installation.publisherId)
            current != null && current.grantId == grant && current.permits(installation.pluginId)
        }.getOrDefault(false)
    }

    private fun effectiveInstallation(value: ExtensionInstallation): ExtensionInstallation =
        if (trusted(value)) value else value.copy(
            status = "DISABLED", disabledReason = "发布者授权已失效，请重新审核签名包或卸载",
            grantedPermissions = emptyList(), pendingPermissions = emptyList(), pendingVersion = null,
            previousVersion = null, uiSlotsJson = "[]"
        )

    fun confirmPendingPermissions(schoolId: String, pluginId: String): ExtensionInstallation =
        activatePendingPermissions(schoolId, pluginId, reviewedVersion = null, reviewedManifestDigest = null)

    fun confirmPendingPermissions(
        schoolId: String,
        pluginId: String,
        reviewedVersion: String,
        reviewedManifestDigest: String
    ): ExtensionInstallation =
        activatePendingPermissions(schoolId, pluginId, reviewedVersion, reviewedManifestDigest)

    @Synchronized
    private fun activatePendingPermissions(
        schoolId: String,
        pluginId: String,
        reviewedVersion: String?,
        reviewedManifestDigest: String?
    ): ExtensionInstallation {
        val existing = requireInstallation(schoolId, pluginId)
        val pending = existing.pendingVersion
            ?: throw PackageException(PackageError.MANIFEST_INVALID, "插件没有待确认权限版本")
        if (existing.status != "PENDING_PERMISSION_REVIEW") {
            throw PackageException(PackageError.MANIFEST_INVALID, "插件不处于权限确认状态")
        }
        if (existing.publisherGrantId != null && reviewedVersion == null) staleReview()
        val target = loadVerifiedStoredPackage(schoolId, pluginId, pending, existing.publisherId)
        if (reviewedVersion != null && (pending != reviewedVersion || target.manifestDigest != reviewedManifestDigest)) {
            throw PackageException(PackageError.PERMISSION_REAUTHORIZATION_REQUIRED, "待审插件包已变化，请重新核对")
        }
        val next = existing.copy(
            previousVersion = if (existing.activeVersion != pending) existing.activeVersion else existing.previousVersion,
            activeVersion = pending,
            name = target.manifest.name,
            schemaFormat = target.manifest.schemaVersion,
            uiSlotsJson = extractUiSlotsJson(target.manifestBytes),
            pendingVersion = null,
            pendingPermissions = emptyList(),
            status = "ENABLED",
            grantedPermissions = target.manifest.permissions.toList(),
            updatedAtEpochMillis = nowEpochMillis()
        )
        store.saveInstallation(next)
        bump()
        return next
    }

    @Synchronized
    fun setEnabled(schoolId: String, pluginId: String, enabled: Boolean): ExtensionInstallation {
        val existing = requireInstallation(schoolId, pluginId)
        val next = if (enabled) {
            loadVerifiedStoredPackage(schoolId, pluginId, existing.activeVersion, existing.publisherId)
            // Enabling must never double as permission consent. A disabled upgrade enters
            // review here; only the explicit confirmPendingPermissions action may activate it.
            existing.copy(
                status = if (existing.pendingVersion != null) "PENDING_PERMISSION_REVIEW" else "ENABLED",
                disabledReason = null,
                updatedAtEpochMillis = nowEpochMillis()
            )
        } else {
            existing.copy(status = "DISABLED", updatedAtEpochMillis = nowEpochMillis())
        }
        store.saveInstallation(next)
        bump()
        return next
    }

    @Synchronized
    fun revokePermission(schoolId: String, pluginId: String, permission: String): ExtensionInstallation {
        val existing = requireInstallation(schoolId, pluginId)
        val activeManifest = loadVerifiedStoredPackage(schoolId, pluginId, existing.activeVersion, existing.publisherId).manifest
        if (permission !in activeManifest.permissions) {
            throw PackageException(PackageError.MANIFEST_INVALID, "权限不由当前插件版本声明：" + permission)
        }
        val next = existing.copy(
            grantedPermissions = existing.grantedPermissions.filter { it != permission }.distinct(),
            updatedAtEpochMillis = nowEpochMillis()
        )
        store.saveInstallation(next)
        bump()
        return next
    }

    @Synchronized
    fun rollback(schoolId: String, pluginId: String, targetVersion: String? = null): ExtensionInstallation {
        val existing = requireInstallation(schoolId, pluginId)
        val rollbackVersion = targetVersion ?: existing.previousVersion
            ?: throw PackageException(PackageError.ROLLBACK_UNAVAILABLE, "插件没有可回滚版本")
        if (existing.publisherGrantId != null && rollbackVersion != existing.previousVersion) {
            throw PackageException(PackageError.ROLLBACK_UNAVAILABLE, "只能回滚到本校已审核的上一版本")
        }
        val target = loadVerifiedStoredPackage(schoolId, pluginId, rollbackVersion, existing.publisherId)
        val targetManifest = target.manifest
        val next = existing.copy(
            previousVersion = existing.activeVersion,
            activeVersion = rollbackVersion,
            name = targetManifest.name,
            schemaFormat = targetManifest.schemaVersion,
            uiSlotsJson = extractUiSlotsJson(target.manifestBytes),
            pendingVersion = null,
            pendingPermissions = emptyList(),
            status = if (existing.status == "DISABLED") "DISABLED" else "ENABLED",
            grantedPermissions = targetManifest.permissions.filter { it in existing.grantedPermissions },
            updatedAtEpochMillis = nowEpochMillis()
        )
        store.saveInstallation(next)
        bump()
        return next
    }

    @Synchronized
    fun uninstall(schoolId: String, pluginId: String, reason: String = "USER_UNINSTALL"): ExtensionCleanupResult {
        val result = store.cleanupPlugin(schoolId, pluginId, reason)
        bump()
        return result
    }

    @Synchronized
    fun wipeAll(reason: String): ExtensionCleanupResult {
        val result = store.wipeAll(reason)
        bump()
        return result
    }

    fun scopedStorageCounts(schoolId: String, pluginId: String): Pair<Int, Int> =
        store.countScopedFiles("storage", schoolId, pluginId) to store.countScopedFiles("cache", schoolId, pluginId)

    fun scopedStorageUsage(schoolId: String, pluginId: String): Pair<ExtensionScopedStorageUsage, ExtensionScopedStorageUsage> =
        store.measureScopedFiles("storage", schoolId, pluginId) to store.measureScopedFiles("cache", schoolId, pluginId)

    fun putScopedStorageForTest(schoolId: String, pluginId: String, key: String, bytes: ByteArray, cache: Boolean = false) {
        store.putScopedBytes(if (cache) "cache" else "storage", schoolId, pluginId, key, bytes)
    }

    fun auditLines(): List<String> = store.auditLines()

    private fun requireInstallation(schoolId: String, pluginId: String): ExtensionInstallation =
        store.loadInstallation(schoolId, pluginId)?.also {
            if (!trusted(it)) throw PackageException(PackageError.SIGNATURE_UNTRUSTED_PUBLISHER, "发布者授权已失效")
        } ?: throw PackageException(PackageError.MANIFEST_INVALID, "插件未安装：" + pluginId)

    /**
     * Re-verify and expose a stored signed package for declarative UI/data consumers.
     * Persisted bytes remain evidence rather than trusted input: callers never receive
     * a manifest or artifact map unless the publisher signature and every digest pass.
     */
    @Synchronized
    fun verifiedStoredPackage(
        schoolId: String,
        pluginId: String,
        version: String? = null
    ): VerifiedExtensionPackage {
        val installation = requireInstallation(schoolId, pluginId)
        val targetVersion = version ?: installation.activeVersion
        if (installation.publisherGrantId != null && targetVersion !in listOf(
                installation.activeVersion, installation.previousVersion, installation.pendingVersion
            )
        ) throw PackageException(PackageError.ROLLBACK_UNAVAILABLE, "当前学校未审核此版本")
        return loadVerifiedStoredPackage(schoolId, pluginId, targetVersion, installation.publisherId)
    }

    private fun loadVerifiedStoredPackage(
        schoolId: String,
        pluginId: String,
        version: String,
        publisher: String
    ): VerifiedExtensionPackage {
        val bytes = store.readVersionManifestBytes(pluginId, version)
            ?: throw PackageException(PackageError.ROLLBACK_UNAVAILABLE, "目标插件版本不存在或已损坏：" + version)
        val verified = ExtensionPackageVerifier.verifyWith(
            bytes, store.readVersionArtifactMap(pluginId, version), currentHostApi
        ) { id, plugin ->
            if (id != publisher) null
            else keys.keyFor(id) ?: directory.find(schoolId, id)?.takeIf { it.permits(plugin) }?.key
        }
        if (verified.manifest.pluginId != pluginId || verified.manifest.version.value != version) {
            throw PackageException(PackageError.PACKAGE_ID_MISMATCH, "已保存清单的插件标识或版本不一致")
        }
        return verified
    }

    private fun extractUiSlotsJson(manifestBytes: ByteArray): String {
        val root = Json.parse(String(manifestBytes, Charsets.UTF_8)).asObjOrNull
        val slots = root?.fields?.get("ui_slots")
        return slots?.let(Json::canonical) ?: "[]"
    }

    private fun bump() {
        revisionState.value = revisionState.value + 1
    }
}
