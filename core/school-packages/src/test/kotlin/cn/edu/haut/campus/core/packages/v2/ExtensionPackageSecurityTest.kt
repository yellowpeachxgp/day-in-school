package cn.edu.haut.campus.core.packages.v2

import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.packages.PackageError
import cn.edu.haut.campus.core.packages.PackageException
import cn.edu.haut.campus.core.packages.SyntheticPackages
import cn.edu.haut.campus.core.packages.crypto.PublisherKeyRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.file.Files
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** AC-21/AC-22 fail-closed v2 signed package tests; all fixtures are synthetic. */
class ExtensionPackageSecurityTest {

    private val keyPair: KeyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
    private val registry = PublisherKeyRegistry(mapOf("test-publisher" to SyntheticPackages.rawPublic(keyPair)))

    @Test
    fun signedV2PackageInstallsAndCommandTypeParityFieldsSurvive() {
        val artifact = "declarative data".toByteArray()
        val manifest = signedManifest(artifacts = mapOf("dist/data.txt" to artifact))
        val verified = ExtensionPackageVerifier.verify(
            manifest.toByteArray(),
            mapOf("dist/data.txt" to artifact),
            registry
        )
        assertEquals("org.example.signed", verified.manifest.pluginId)
        assertEquals("show_data", verified.manifest.commands.single().type)
        assertEquals("dist/data.txt", verified.manifest.commands.single().artifactPath)
    }

    @Test
    fun installArchiveUsesStrictExtensionPackZipEvidenceChainEndToEnd() {
        val root = Files.createTempDirectory("w601a-strict-archive-install")
        try {
            val installer = ExtensionPluginInstaller(ExtensionPluginFileStore(root), registry)
            val artifact = "declarative data".toByteArray()
            val manifest = signedManifest(artifacts = mapOf("dist/data.txt" to artifact))
            val zip = zipOf(linkedMapOf(
                "manifest.json" to manifest.toByteArray(),
                "dist/data.txt" to artifact
            ))

            val installed = installer.installArchive(zip, "schoolx")
            assertEquals("org.example.signed", installed.installation.pluginId)
            assertEquals("1.0.0", installed.installation.activeVersion)

            val corrupted = zip.copyOf()
            val central = firstCentralHeaderOffset(corrupted)
            // Keep the local header name intact but corrupt the central-directory name.
            // ZipInputStream never compares the two; ExtensionPackZip must fail closed.
            corrupted[central + 46] = 'X'.code.toByte()
            val otherRoot = Files.createTempDirectory("w601a-strict-archive-negative")
            try {
                val negativeInstaller = ExtensionPluginInstaller(ExtensionPluginFileStore(otherRoot), registry)
                assertPackageError(PackageError.ARCHIVE_CORRUPT) {
                    negativeInstaller.installArchive(corrupted, "schoolx")
                }
                assertEquals(0, negativeInstaller.snapshot().size)
            } finally {
                otherRoot.toFile().deleteRecursively()
            }
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun cloudSignedReferencePluginVerifiesWithAndroidTrustRoot() {
        val manifestBytes = readResource("/reference-v2-plugin/manifest.json")
        val artifactBytes = readResource("/reference-v2-plugin/index.mjs")
        val verified = ExtensionPackageVerifier.verify(
            manifestBytes,
            mapOf("dist/index.mjs" to artifactBytes),
            ExtensionPublisherTrustRoots.officialExamplesRegistry()
        )
        assertEquals("org.example.hello-campus", verified.manifest.pluginId)
        assertEquals("dis-official-examples-2026", verified.publisherId)
    }

    @Test
    fun ac21RejectsTamperedManifestArtifactUnknownPublisherZipSlipHttpOriginAndHostApi() {
        val artifact = "declarative data".toByteArray()
        val valid = signedManifest(artifacts = mapOf("dist/data.txt" to artifact))
        val tamperedManifest = valid.replace("\"version\":\"1.0.0\"", "\"version\":\"1.0.1\"")
        assertPackageError(PackageError.SIGNATURE_INVALID) {
            ExtensionPackageVerifier.verify(tamperedManifest.toByteArray(), mapOf("dist/data.txt" to artifact), registry)
        }

        assertPackageError(PackageError.FILE_HASH_MISMATCH) {
            ExtensionPackageVerifier.verify(valid.toByteArray(), mapOf("dist/data.txt" to "tampered".toByteArray()), registry)
        }

        assertPackageError(PackageError.FILE_UNLISTED) {
            ExtensionPackageVerifier.verify(
                valid.toByteArray(),
                mapOf(
                    "dist/data.txt" to artifact,
                    "dist/undeclared.txt" to "not covered by the signed manifest".toByteArray()
                ),
                registry
            )
        }

        val otherKey = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
        val unknownRegistry = PublisherKeyRegistry(mapOf("other-publisher" to SyntheticPackages.rawPublic(otherKey)))
        assertPackageError(PackageError.SIGNATURE_UNTRUSTED_PUBLISHER) {
            ExtensionPackageVerifier.verify(valid.toByteArray(), mapOf("dist/data.txt" to artifact), unknownRegistry)
        }

        assertPackageError(PackageError.UNSAFE_PATH) {
            ExtensionZipPackageReader.read(zipOf(mapOf("../evil" to ByteArray(1))))
        }

        val httpManifest = signedManifest(
            artifacts = mapOf("dist/data.txt" to artifact),
            allowedOrigins = listOf("http://insecure.example.com")
        )
        assertPackageError(PackageError.MANIFEST_INVALID) {
            ExtensionPackageVerifier.verify(httpManifest.toByteArray(), mapOf("dist/data.txt" to artifact), registry)
        }

        val futureHostManifest = signedManifest(
            artifacts = mapOf("dist/data.txt" to artifact),
            minHostApi = 3,
            maxHostApi = 3
        )
        assertPackageError(PackageError.HOST_API_TOO_OLD) {
            ExtensionPackageVerifier.verify(futureHostManifest.toByteArray(), mapOf("dist/data.txt" to artifact), registry)
        }

        val root = Files.createTempDirectory("w601a-ac21")
        try {
            val installer = ExtensionPluginInstaller(ExtensionPluginFileStore(root), registry)
            for ((label, block) in listOf(
                "tampered-manifest" to { _: Unit -> ExtensionPackageVerifier.verify(tamperedManifest.toByteArray(), mapOf("dist/data.txt" to artifact), registry) },
                "tampered-artifact" to { _: Unit -> ExtensionPackageVerifier.verify(valid.toByteArray(), mapOf("dist/data.txt" to "tampered".toByteArray()), registry) }
            )) {
                runCatching { block(Unit) }
                assertEquals(label, 0, installer.snapshot().size)
            }
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun ac22MidWriteFailureLeavesOldVersionActiveAndNoStagedHalfProduct() {
        val root = Files.createTempDirectory("w601a-atomic")
        try {
            var failNextInstall = false
            val store = ExtensionPluginFileStore(root) { _, writeIndex ->
                if (failNextInstall && writeIndex == 1) throw java.io.IOException("injected write failure")
            }
            val installer = ExtensionPluginInstaller(store, registry)
            val v1Artifact = "v1".toByteArray()
            val v2Artifact = "v2".toByteArray()
            val v1 = signedManifest(version = "1.0.0", artifacts = mapOf("dist/data.txt" to v1Artifact))
            val v2 = signedManifest(version = "1.1.0", artifacts = mapOf("dist/data.txt" to v2Artifact))
            installer.install(v1.toByteArray(), mapOf("dist/data.txt" to v1Artifact), "schoolx")
            assertEquals("1.0.0", installer.installation("schoolx", "org.example.signed")?.activeVersion)

            failNextInstall = true
            assertPackageError(PackageError.STAGING_FAILED) {
                installer.install(v2.toByteArray(), mapOf("dist/data.txt" to v2Artifact), "schoolx")
            }
            val installation = installer.installation("schoolx", "org.example.signed")
            assertNotNull(installation)
            assertEquals("1.0.0", installation?.activeVersion)
            assertEquals(0, Files.list(root.resolve("staging")).use { it.count() })
            assertTrue(Files.list(root.resolve("versions")).use { it.count() } >= 1)
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun upgradeConfirmationRollbackShrinkAndIndividualRevocationAreFailClosed() {
        val root = Files.createTempDirectory("w601a-lifecycle")
        try {
            val installer = ExtensionPluginInstaller(ExtensionPluginFileStore(root), registry)
            val artifact = "same".toByteArray()
            val v1 = signedManifest(version = "1.0.0", permissions = listOf("ui.slot.render"), artifacts = mapOf("dist/data.txt" to artifact))
            val v2 = signedManifest(version = "1.1.0", permissions = listOf("ui.slot.render", "network.request"), artifacts = mapOf("dist/data.txt" to artifact))
            installer.install(v1.toByteArray(), mapOf("dist/data.txt" to artifact), "schoolx")
            installer.install(v2.toByteArray(), mapOf("dist/data.txt" to artifact), "schoolx")
            var inst = installer.installation("schoolx", "org.example.signed")!!
            assertEquals("PENDING_PERMISSION_REVIEW", inst.status)
            assertEquals("1.0.0", inst.activeVersion)
            assertEquals(listOf("ui.slot.render"), inst.grantedPermissions)

            installer.confirmPendingPermissions("schoolx", "org.example.signed")
            inst = installer.installation("schoolx", "org.example.signed")!!
            assertEquals("1.1.0", inst.activeVersion)
            assertEquals(setOf("ui.slot.render", "network.request"), inst.grantedPermissions.toSet())

            installer.revokePermission("schoolx", "org.example.signed", "network.request")
            inst = installer.installation("schoolx", "org.example.signed")!!
            assertEquals(listOf("ui.slot.render"), inst.grantedPermissions)

            installer.rollback("schoolx", "org.example.signed")
            inst = installer.installation("schoolx", "org.example.signed")!!
            assertEquals("1.0.0", inst.activeVersion)
            assertEquals(listOf("ui.slot.render"), inst.grantedPermissions)
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun sameVersionImportsOnlyMatchingVerifiedContentAndPreservesPendingFiles() {
        val root = Files.createTempDirectory("w602-immutable-version")
        try {
            val store = ExtensionPluginFileStore(root)
            val installer = ExtensionPluginInstaller(store, registry)
            val pluginId = "org.example.signed"
            val artifactPath = "dist/data.txt"
            val original = "合成资料".toByteArray()
            val basePermissions = listOf("ui.slot.render")
            val addedPermissions = basePermissions + "storage.scoped"
            fun archive(version: String, permissions: List<String>, bytes: ByteArray, name: String = "签名样包"): ByteArray {
                val manifest = signedManifest(
                    version = version, permissions = permissions, artifacts = mapOf(artifactPath to bytes), name = name
                )
                return zipOf(mapOf("manifest.json" to manifest.toByteArray(), artifactPath to bytes))
            }

            installer.installArchive(archive("1.0.0", basePermissions, original), "schoolx")
            val pendingVersion = "1.1.0"
            val pendingArchive = archive(pendingVersion, addedPermissions, original)
            val pending = installer.installArchive(pendingArchive, "schoolx")
            val replayed = installer.installArchive(pendingArchive, "schoolx")
            assertEquals(pending.manifestDigest, replayed.manifestDigest)
            assertEquals("1.0.0", replayed.installation.activeVersion)
            assertEquals(pendingVersion, replayed.installation.pendingVersion)
            assertEquals(basePermissions, replayed.installation.grantedPermissions)

            val revision = installer.revision.value
            val savedManifest = checkNotNull(store.readVersionManifestBytes(pluginId, pendingVersion))
            val changedManifest = archive(pendingVersion, addedPermissions, original, "同版本的另一份原件")
            val changedArtifact = archive(pendingVersion, addedPermissions, "另一份合成资料".toByteArray())
            assertPackageError(PackageError.PACKAGE_ID_MISMATCH) { installer.installArchive(changedManifest, "schoolx") }
            assertPackageError(PackageError.PACKAGE_ID_MISMATCH) { installer.installArchive(changedArtifact, "schoolx") }
            assertPackageError(PackageError.PACKAGE_ID_MISMATCH) { installer.installArchive(changedArtifact, "schooly") }

            assertEquals(revision, installer.revision.value)
            assertEquals(replayed.installation, installer.installation("schoolx", pluginId))
            assertEquals(null, installer.installation("schooly", pluginId))
            assertTrue(checkNotNull(store.readVersionManifestBytes(pluginId, pendingVersion)).contentEquals(savedManifest))
            assertTrue(store.readVersionArtifactMap(pluginId, pendingVersion).getValue(artifactPath).contentEquals(original))
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun reviewedUpgradeRequiresBothVersionAndVerifiedManifestDigest() {
        val root = Files.createTempDirectory("w602-reviewed-package")
        try {
            val installer = ExtensionPluginInstaller(ExtensionPluginFileStore(root), registry)
            val pluginId = "org.example.signed"
            val artifacts = mapOf("dist/data.txt" to "合成资料".toByteArray())
            val basePermissions = listOf("ui.slot.render")
            val addedPermissions = basePermissions + "storage.scoped"
            installer.install(signedManifest(version = "1.0.0", permissions = basePermissions, artifacts = artifacts).toByteArray(), artifacts, "schoolx")
            val first = installer.install(signedManifest(version = "1.1.0", permissions = addedPermissions, artifacts = artifacts).toByteArray(), artifacts, "schoolx")
            val second = installer.install(signedManifest(version = "1.2.0", permissions = addedPermissions, artifacts = artifacts).toByteArray(), artifacts, "schoolx")
            val revision = installer.revision.value

            assertPackageError(PackageError.PERMISSION_REAUTHORIZATION_REQUIRED) {
                installer.confirmPendingPermissions("schoolx", pluginId, "1.1.0", second.manifestDigest)
            }
            assertPackageError(PackageError.PERMISSION_REAUTHORIZATION_REQUIRED) {
                installer.confirmPendingPermissions("schoolx", pluginId, "1.2.0", first.manifestDigest)
            }
            assertEquals(revision, installer.revision.value)
            assertEquals(second.installation, installer.installation("schoolx", pluginId))
            assertEquals(basePermissions, second.installation.grantedPermissions)

            val confirmed = installer.confirmPendingPermissions("schoolx", pluginId, "1.2.0", second.manifestDigest)
            assertEquals("1.2.0", confirmed.activeVersion)
            assertEquals(addedPermissions, confirmed.grantedPermissions)
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun rollbackReverifiesStoredSignatureAndArtifactIntegrityFailClosed() {
        val root = Files.createTempDirectory("w601a-rollback-reverify")
        try {
            val installer = ExtensionPluginInstaller(ExtensionPluginFileStore(root), registry)
            val v1Artifact = "v1".toByteArray()
            val v2Artifact = "v2".toByteArray()
            val v1 = signedManifest(version = "1.0.0", artifacts = mapOf("dist/data.txt" to v1Artifact))
            val v2 = signedManifest(version = "1.1.0", artifacts = mapOf("dist/data.txt" to v2Artifact))
            installer.install(v1.toByteArray(), mapOf("dist/data.txt" to v1Artifact), "schoolx")
            installer.install(v2.toByteArray(), mapOf("dist/data.txt" to v2Artifact), "schoolx")
            assertEquals("1.1.0", installer.installation("schoolx", "org.example.signed")?.activeVersion)

            fun encoded(value: String): String =
                Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))
            val v1Dir = root.resolve("versions")
                .resolve(encoded("org.example.signed"))
                .resolve(encoded("1.0.0"))
            val artifactFile = v1Dir.resolve("artifacts").resolve("dist").resolve("data.txt")
            val originalArtifact = Files.readAllBytes(artifactFile)
            Files.write(artifactFile, "xx".toByteArray())
            assertPackageError(PackageError.FILE_HASH_MISMATCH) {
                installer.rollback("schoolx", "org.example.signed", "1.0.0")
            }
            assertEquals("1.1.0", installer.installation("schoolx", "org.example.signed")?.activeVersion)

            Files.write(artifactFile, originalArtifact)
            val manifestFile = v1Dir.resolve("manifest.json")
            val originalManifest = Files.readAllBytes(manifestFile)
            val tamperedManifest = String(originalManifest, Charsets.UTF_8)
                .replace("Signed Fixture", "Signed FixturX")
                .toByteArray(Charsets.UTF_8)
            Files.write(manifestFile, tamperedManifest)
            assertPackageError(PackageError.SIGNATURE_INVALID) {
                installer.rollback("schoolx", "org.example.signed", "1.0.0")
            }
            assertEquals("1.1.0", installer.installation("schoolx", "org.example.signed")?.activeVersion)

            Files.write(manifestFile, originalManifest)
            val rollback = installer.rollback("schoolx", "org.example.signed", "1.0.0")
            assertEquals("1.0.0", rollback.activeVersion)
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun uninstallingOneSchoolKeepsSharedVersionForOtherSchoolAndOnlyClearsOwnScope() {
        val root = Files.createTempDirectory("w602-cross-school-uninstall")
        try {
            val installer = ExtensionPluginInstaller(ExtensionPluginFileStore(root), registry)
            val artifact = "shared data".toByteArray()
            val manifest = signedManifest(artifacts = mapOf("dist/data.txt" to artifact))
            installer.install(manifest.toByteArray(), mapOf("dist/data.txt" to artifact), "schoolx")
            installer.install(manifest.toByteArray(), mapOf("dist/data.txt" to artifact), "schooly")
            installer.putScopedStorageForTest("schoolx", "org.example.signed", "x", ByteArray(1), cache = false)
            installer.putScopedStorageForTest("schoolx", "org.example.signed", "x-cache", ByteArray(1), cache = true)
            installer.putScopedStorageForTest("schooly", "org.example.signed", "y", ByteArray(1), cache = false)
            installer.putScopedStorageForTest("schooly", "org.example.signed", "y-cache", ByteArray(1), cache = true)

            val cleanup = installer.uninstall("schoolx", "org.example.signed", "cross school uninstall")

            assertEquals(1, cleanup.installationFiles)
            assertEquals(1, cleanup.storageFiles)
            assertEquals(1, cleanup.cacheFiles)
            assertEquals(0, cleanup.packageVersionFiles)
            assertEquals(null, installer.installation("schoolx", "org.example.signed"))
            assertEquals(0 to 0, installer.scopedStorageCounts("schoolx", "org.example.signed"))
            assertEquals("1.0.0", installer.installation("schooly", "org.example.signed")?.activeVersion)
            assertEquals(1 to 1, installer.scopedStorageCounts("schooly", "org.example.signed"))
            assertEquals(
                "org.example.signed",
                installer.verifiedStoredPackage("schooly", "org.example.signed").manifest.pluginId
            )
            assertTrue("shared signed package bytes must survive for schooly", countRegularFiles(root.resolve("versions")) >= 2)
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun uninstallDeletesOnlyVersionsNoRemainingSchoolInstallationReferences() {
        val root = Files.createTempDirectory("w602-version-refcounts")
        try {
            val installer = ExtensionPluginInstaller(ExtensionPluginFileStore(root), registry)
            val v1Artifact = "v1".toByteArray()
            val v2Artifact = "v2".toByteArray()
            val v1 = signedManifest(version = "1.0.0", artifacts = mapOf("dist/data.txt" to v1Artifact))
            val v2 = signedManifest(version = "1.1.0", artifacts = mapOf("dist/data.txt" to v2Artifact))
            installer.install(v1.toByteArray(), mapOf("dist/data.txt" to v1Artifact), "schoolx")
            installer.install(v1.toByteArray(), mapOf("dist/data.txt" to v1Artifact), "schooly")
            installer.install(v2.toByteArray(), mapOf("dist/data.txt" to v2Artifact), "schoolx")
            assertEquals("1.1.0", installer.installation("schoolx", "org.example.signed")?.activeVersion)

            val cleanup = installer.uninstall("schoolx", "org.example.signed", "selective version cleanup")

            assertEquals("only the exclusive v1.1 artifact files are removed", 2, cleanup.packageVersionFiles)
            assertEquals("schooly v1.0 artifact files remain", 2L, countRegularFiles(root.resolve("versions")))
            assertEquals("1.0.0", installer.verifiedStoredPackage("schooly", "org.example.signed").manifest.version.value)
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun pendingUpgradeCanDisableAndReenableOldVersionWithoutImplicitConfirmation() {
        val root = Files.createTempDirectory("w602-pending-toggle")
        try {
            val installer = ExtensionPluginInstaller(ExtensionPluginFileStore(root), registry)
            val artifact = "same".toByteArray()
            val v1 = signedManifest(version = "1.0.0", permissions = listOf("ui.slot.render"), artifacts = mapOf("dist/data.txt" to artifact))
            val v2 = signedManifest(version = "1.1.0", permissions = listOf("ui.slot.render", "network.request"), artifacts = mapOf("dist/data.txt" to artifact))
            installer.install(v1.toByteArray(), mapOf("dist/data.txt" to artifact), "schoolx")
            installer.install(v2.toByteArray(), mapOf("dist/data.txt" to artifact), "schoolx")
            assertEquals("PENDING_PERMISSION_REVIEW", installer.installation("schoolx", "org.example.signed")?.status)

            val disabled = installer.setEnabled("schoolx", "org.example.signed", false)
            assertEquals("DISABLED", disabled.status)
            assertEquals("1.0.0", disabled.activeVersion)
            assertEquals("1.1.0", disabled.pendingVersion)
            assertEquals(listOf("ui.slot.render"), disabled.grantedPermissions)

            val reenabled = installer.setEnabled("schoolx", "org.example.signed", true)
            assertEquals("PENDING_PERMISSION_REVIEW", reenabled.status)
            assertEquals("1.0.0", reenabled.activeVersion)
            assertEquals("1.1.0", reenabled.pendingVersion)
            assertEquals(listOf("ui.slot.render"), reenabled.grantedPermissions)
            assertFalse(reenabled.grantedPermissions.contains("network.request"))
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun uninstallAndWipeRemoveInstallationAuthorizationStorageCacheAndWriteAudit() {
        val root = Files.createTempDirectory("w601a-cleanup")
        try {
            val installer = ExtensionPluginInstaller(ExtensionPluginFileStore(root), registry)
            val artifact = "data".toByteArray()
            val manifest = signedManifest(artifacts = mapOf("dist/data.txt" to artifact))
            installer.install(manifest.toByteArray(), mapOf("dist/data.txt" to artifact), "schoolx")
            installer.putScopedStorageForTest("schoolx", "org.example.signed", "a", ByteArray(1), cache = false)
            installer.putScopedStorageForTest("schoolx", "org.example.signed", "b", ByteArray(1), cache = true)
            assertEquals(1 to 1, installer.scopedStorageCounts("schoolx", "org.example.signed"))

            val cleanup = installer.uninstall("schoolx", "org.example.signed", "test uninstall")
            assertEquals(1, cleanup.installationFiles)
            assertEquals(1, cleanup.storageFiles)
            assertEquals(1, cleanup.cacheFiles)
            assertTrue("signed package versions must be removed on uninstall", cleanup.packageVersionFiles >= 2)
            assertEquals(0L, countRegularFiles(root.resolve("versions")))
            assertEquals(null, installer.installation("schoolx", "org.example.signed"))
            assertEquals(0 to 0, installer.scopedStorageCounts("schoolx", "org.example.signed"))
            assertTrue(installer.auditLines().any { it.contains("UNINSTALL_PLUGIN") })

            installer.install(manifest.toByteArray(), mapOf("dist/data.txt" to artifact), "schoolx")
            installer.putScopedStorageForTest("schoolx", "org.example.signed", "a", ByteArray(1), cache = false)
            val wipe = installer.wipeAll("identity data wipe")
            assertTrue(wipe.installationFiles >= 1)
            assertEquals(emptyList<ExtensionInstallation>(), installer.snapshot())
            assertEquals(0 to 0, installer.scopedStorageCounts("schoolx", "org.example.signed"))
            assertTrue(wipe.packageVersionFiles >= 2)
            assertEquals(0L, countRegularFiles(root.resolve("versions")))
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    private fun signedManifest(
        pluginId: String = "org.example.signed",
        version: String = "1.0.0",
        permissions: List<String> = listOf("ui.slot.render"),
        allowedOrigins: List<String> = listOf("https://plugin.example.com"),
        artifacts: Map<String, ByteArray>,
        minHostApi: Int = 2,
        maxHostApi: Int = 2,
        name: String = "Signed Fixture"
    ): String {
        val artifactRows = artifacts.entries.sortedBy { it.key }.map { (path, bytes) ->
            JsonValue.Obj(mapOf(
                "path" to JsonValue.Str(path),
                "sha256" to JsonValue.Str(Digests.sha256Hex(bytes)),
                "size_bytes" to JsonValue.Num(bytes.size.toString())
            ))
        }
        val fields = linkedMapOf<String, JsonValue>(
            "schema_version" to JsonValue.Str("dis-extension/v2"),
            "plugin_id" to JsonValue.Str(pluginId),
            "name" to JsonValue.Str(name),
            "version" to JsonValue.Str(version),
            "min_host_api" to JsonValue.Num(minHostApi.toString()),
            "max_host_api" to JsonValue.Num(maxHostApi.toString()),
            "permissions" to JsonValue.Arr(permissions.map { JsonValue.Str(it) }),
            "allowed_origins" to JsonValue.Arr(allowedOrigins.map { JsonValue.Str(it) }),
            "ui_slots" to JsonValue.Arr(emptyList()),
            "commands" to JsonValue.Arr(listOf(JsonValue.Obj(mapOf(
                "name" to JsonValue.Str("show"),
                "description" to JsonValue.Str("show signed data"),
                "required_permission" to JsonValue.Str("ui.slot.render"),
                "type" to JsonValue.Str("show_data"),
                "artifact_path" to JsonValue.Str(artifacts.keys.sorted().first())
            )))),
            "entry_artifacts" to JsonValue.Arr(artifactRows)
        )
        val unsignedCanonical = Json.canonical(JsonValue.Obj(fields))
        val signer = Signature.getInstance("Ed25519")
        signer.initSign(keyPair.private)
        signer.update(unsignedCanonical.toByteArray())
        val signature = signer.sign()
        fields["signature"] = JsonValue.Obj(mapOf(
            "algorithm" to JsonValue.Str("Ed25519"),
            "key_id" to JsonValue.Str("test-publisher"),
            "value_base64" to JsonValue.Str(java.util.Base64.getEncoder().encodeToString(signature))
        ))
        return Json.canonical(JsonValue.Obj(fields))
    }

    private fun firstCentralHeaderOffset(bytes: ByteArray): Int {
        for (index in bytes.size - 22 downTo 0) {
            if (bytes[index] == 0x50.toByte() && bytes[index + 1] == 0x4b.toByte() &&
                bytes[index + 2] == 0x01.toByte() && bytes[index + 3] == 0x02.toByte()
            ) {
                return index
            }
        }
        error("test zip central header not found")
    }

    private fun countRegularFiles(root: java.nio.file.Path): Long {
        if (!Files.isDirectory(root)) return 0L
        return Files.walk(root).use { stream -> stream.filter { Files.isRegularFile(it) }.count() }
    }

    private fun zipOf(entries: Map<String, ByteArray>): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            for ((name, bytes) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return out.toByteArray()
    }

    private fun readResource(name: String): ByteArray =
        requireNotNull(javaClass.getResourceAsStream(name)) { "missing test resource: " + name }.use { it.readBytes() }

    private fun assertPackageError(expected: PackageError, block: () -> Unit) {
        try {
            block()
            fail("expected " + expected)
        } catch (error: PackageException) {
            assertEquals(expected, error.error)
        }
    }
}
