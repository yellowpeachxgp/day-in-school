package cn.edu.haut.campus

import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.packages.crypto.PublisherKeyRegistry
import cn.edu.haut.campus.core.packages.v2.ExtensionPackZip
import cn.edu.haut.campus.core.packages.v2.ExtensionPluginFileStore
import cn.edu.haut.campus.core.packages.v2.ExtensionPluginInstaller
import cn.edu.haut.campus.core.packages.v2.ExtensionPublicKeyCodec
import cn.edu.haut.campus.core.uiruntime.DeclarativeCommandDecision
import cn.edu.haut.campus.core.uiruntime.DeclarativeCommandGate
import cn.edu.haut.campus.core.uiruntime.ExtensionContributionStatus
import cn.edu.haut.campus.core.uiruntime.ExtensionUiPackageLoader
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.security.MessageDigest
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AC-35 Android host-artifact proof. app testDebugUnitTest depends on assembleDebug,
 * so this test starts with the exact APK produced by the normal host build, executes
 * the second-publisher plugin lifecycle entirely in a temporary profile partition,
 * and then proves the APK and host source tree are bit-for-bit unchanged.
 */
class PluginZeroHostProofTest {
    @Test
    fun secondPublisherPluginLifecycleLeavesGitTreeAndDebugApkUnchanged() {
        val repoRoot = repoRoot()
        val apk = File(repoRoot, "app/build/outputs/apk/debug/app-debug.apk")
        assertTrue("Debug APK must exist before zero-host proof: " + apk, apk.isFile)
        val before = HostProof.capture(repoRoot, apk)

        val root = Files.createTempDirectory("w605-zero-host-proof")
        try {
            val installer = newInstaller(root)
            val pluginId = UNOFFICIAL_PLUGIN
            installer.installArchive(zipBytes(repoRoot, pluginId, "1.0.0"), SCHOOL_ID)
            val contribution = ExtensionUiPackageLoader(installer, SCHOOL_ID).loadContributions()
                .single { it.pluginId == pluginId }
            assertEquals(ExtensionContributionStatus.READY, contribution.status)
            val decision = DeclarativeCommandGate.resolve(
                pluginId = pluginId,
                commandName = "open-signup",
                declarations = contribution.commands,
                grantedPermissions = contribution.grantedPermissions,
                allowedOrigins = contribution.allowedOrigins,
                allowedHostRoutes = emptySet()
            )
            assertTrue(decision is DeclarativeCommandDecision.Allowed)
            assertEquals("open_url", (decision as DeclarativeCommandDecision.Allowed).command.type)

            val upgrade = installer.installArchive(zipBytes(repoRoot, pluginId, "1.1.0"), SCHOOL_ID)
            assertEquals("PENDING_PERMISSION_REVIEW", upgrade.installation.status)
            assertEquals("1.0.0", upgrade.installation.activeVersion)
            installer.confirmPendingPermissions(SCHOOL_ID, pluginId)
            val rollback = installer.rollback(SCHOOL_ID, pluginId)
            assertEquals("1.0.0", rollback.activeVersion)
            assertEquals(listOf("ui.slot.render", "network.request"), rollback.grantedPermissions)
            val cleanup = installer.uninstall(SCHOOL_ID, pluginId, "AC-35 zero-host proof")
            assertEquals(1, cleanup.installationFiles)
            assertEquals(emptyList<cn.edu.haut.campus.core.packages.v2.ExtensionInstallation>(), installer.snapshot())
        } finally {
            root.toFile().deleteRecursively()
        }

        val after = HostProof.capture(repoRoot, apk)
        assertEquals("git rev-parse HEAD^{tree} must be unchanged", before.gitTree, after.gitTree)
        assertEquals("tracked host diff must be unchanged", before.trackedDiff, after.trackedDiff)
        assertEquals("staged host diff must be unchanged", before.stagedDiff, after.stagedDiff)
        assertEquals("Debug APK SHA-256 must be unchanged", before.apkSha256, after.apkSha256)
        val proofLine = "[W6-05 AC-35 Android zero-host-proof] git_tree=" + after.gitTree +
            " apk_sha256=" + after.apkSha256 +
            " plugin_id=" + UNOFFICIAL_PLUGIN +
            " publisher_id=" + UNOFFICIAL_PUBLISHER +
            " result=UNCHANGED"
        println(proofLine)
        val proofOut = File(repoRoot, "app/build/outputs/plugin-zero-host-proof.txt")
        proofOut.parentFile?.mkdirs()
        proofOut.writeText(proofLine + "\n", Charsets.UTF_8)
    }

    private fun newInstaller(root: java.nio.file.Path): ExtensionPluginInstaller {
        val repoRoot = repoRoot()
        val keys = publisherKeys(repoRoot).mapValues { (_, spki) -> ExtensionPublicKeyCodec.spkiBase64ToRaw(spki) }
        return ExtensionPluginInstaller(ExtensionPluginFileStore(root), PublisherKeyRegistry(keys))
    }

    private fun publisherKeys(repoRoot: File): Map<String, String> {
        val text = File(repoRoot, "core/ui-runtime/src/test/resources/w605-plugin-fixtures/publisher-keys.json").readText(Charsets.UTF_8)
        val root = Json.parse(text).asObjOrNull ?: error("publisher-keys.json must be an object")
        val publishers = root.fields["publishers"]?.asObjOrNull ?: error("publisher-keys.json missing publishers")
        return publishers.fields.mapValues { (_, value) -> value.stringOrNull() ?: error("publisher key must be string") }
    }

    private fun zipBytes(repoRoot: File, pluginId: String, version: String): ByteArray {
        val file = File(repoRoot, "core/ui-runtime/src/test/resources/w605-plugin-fixtures/" + pluginId + "-" + version + ".zip.base64")
        val bytes = Base64.getDecoder().decode(file.readText(Charsets.UTF_8).trim())
        ExtensionPackZip.unpack(bytes)
        return bytes
    }

    private fun repoRoot(): File {
        val cwd = File("").canonicalFile
        return if (File(cwd, "settings.gradle.kts").isFile) cwd else cwd.parentFile
    }

    private data class HostProof(
        val gitTree: String,
        val trackedDiff: String,
        val stagedDiff: String,
        val apkSha256: String
    ) {
        companion object {
            fun capture(repoRoot: File, apk: File): HostProof = HostProof(
                gitTree = git(repoRoot, "rev-parse", "HEAD^{tree}"),
                trackedDiff = git(repoRoot, "diff", "--name-only"),
                stagedDiff = git(repoRoot, "diff", "--cached", "--name-only"),
                apkSha256 = sha256(apk)
            )

            private fun git(repoRoot: File, vararg args: String): String {
                val process = ProcessBuilder("git", *args)
                    .directory(repoRoot)
                    .redirectErrorStream(true)
                    .start()
                val output = String(process.inputStream.readBytes(), StandardCharsets.UTF_8)
                val exit = process.waitFor()
                check(exit == 0) { "git " + args.joinToString(" ") + " failed: " + output }
                return output.trim()
            }

            private fun sha256(file: File): String {
                val digest = MessageDigest.getInstance("SHA-256")
                file.inputStream().use { input ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        digest.update(buffer, 0, read)
                    }
                }
                return digest.digest().joinToString("") { byte -> "%02x".format(byte.toInt() and 0xff) }
            }
        }
    }

    private companion object {
        const val SCHOOL_ID = "haut"
        const val UNOFFICIAL_PLUGIN = "org.thirdparty.study-room"
        const val UNOFFICIAL_PUBLISHER = "w605-third-party-example-publisher"
    }
}
