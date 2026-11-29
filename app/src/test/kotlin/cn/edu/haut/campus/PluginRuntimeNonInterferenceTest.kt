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
import cn.edu.haut.campus.core.uiruntime.ExtensionUiContribution
import cn.edu.haut.campus.core.uiruntime.ExtensionUiPackageLoader
import cn.edu.haut.campus.core.uiruntime.FeatureUiNode
import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.util.Base64
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * W6-05 AC-35 runtime non-interference evidence (Android).
 *
 * Honest scope: this in-process test proves that executing the second-publisher
 * plugin lifecycle writes nothing into the host source tree — every plugin byte
 * stays inside the temporary profile partition handed to the installer. It is
 * NOT the zero-host-modification proof itself: comparing HEAD^{tree} or the
 * already-built APK inside the same commit carries no probative force and that
 * self-proof was retired after review. The strict proof is the cross-build
 * experiment in tools/plugin-w605/zero-host-proof.sh, which builds the Debug
 * APK from clean main with and without the plugin zips present and compares
 * the two independent --no-build-cache build products entry by entry.
 */
class PluginRuntimeNonInterferenceTest {
    @Test
    fun secondPublisherLifecycleWritesNothingIntoHostSourceTree() {
        val repoRoot = repoRoot()
        val beforeAudit = hostTreeAudit(repoRoot)

        val root = Files.createTempDirectory("w605-runtime-non-interference")
        try {
            val installer = newInstaller(root)
            val pluginId = UNOFFICIAL_PLUGIN
            installer.installArchive(zipBytes(repoRoot, pluginId, "1.0.0"), SCHOOL_ID)
            // Every file the installer materializes must live inside the temporary
            // store partition; the lifecycle really writes plugin data there.
            val storeFilesAfterInstall = root.toFile().walkTopDown().count { it.isFile }
            assertTrue("install must materialize plugin files inside the store partition", storeFilesAfterInstall > 0)
            val loader = ExtensionUiPackageLoader(installer, SCHOOL_ID)
            val contribution = loader.loadContributions().single { it.pluginId == pluginId }
            assertEquals(ExtensionContributionStatus.READY, contribution.status)
            val decision = resolveSignup(contribution)
            assertTrue(decision is DeclarativeCommandDecision.Allowed)
            assertEquals("open_url", (decision as DeclarativeCommandDecision.Allowed).command.type)

            val upgrade = installer.installArchive(zipBytes(repoRoot, pluginId, "1.1.0"), SCHOOL_ID)
            assertEquals("PENDING_PERMISSION_REVIEW", upgrade.installation.status)
            assertEquals("1.0.0", upgrade.installation.activeVersion)
            val confirmed = installer.confirmPendingPermissions(SCHOOL_ID, pluginId)
            assertEquals("ENABLED", confirmed.status)
            assertEquals("1.1.0", confirmed.activeVersion)
            assertEquals(listOf("ui.slot.render", "network.request", "storage.scoped"), confirmed.grantedPermissions)

            val beforeDisable = loader.loadContributions().single { it.pluginId == pluginId }
            assertEquals(ExtensionContributionStatus.READY, beforeDisable.status)
            assertEquals(UNOFFICIAL_PUBLISHER, beforeDisable.publisherId)
            assertEquals(confirmed.activeVersion, beforeDisable.activeVersion)
            val readyActions = requireNotNull(beforeDisable.card).nodes.filterIsInstance<FeatureUiNode.ActionButtonNode>()
            assertTrue(readyActions.any { it.command == "open-signup" })
            val activeDecision = resolveSignup(beforeDisable)
            assertTrue(activeDecision is DeclarativeCommandDecision.Allowed)
            val dataPath = "assets/service-data.json"
            val activeData = installer.verifiedStoredPackage(SCHOOL_ID, pluginId).artifactMap.getValue(dataPath)

            val disabled = installer.setEnabled(SCHOOL_ID, pluginId, enabled = false)
            assertEquals("DISABLED", disabled.status)
            val disabledContribution = loader.loadContributions().single { it.pluginId == pluginId }
            assertEquals(ExtensionContributionStatus.DISABLED, disabledContribution.status)
            val placeholder = requireNotNull(disabledContribution.card).nodes.single()
            assertTrue(placeholder is FeatureUiNode.ErrorStateNode)
            assertEquals("停用占位不能提供可触发的命令", null, placeholder.command)

            val reenabled = installer.setEnabled(SCHOOL_ID, pluginId, enabled = true)
            assertEquals("ENABLED", reenabled.status)
            assertEquals(confirmed.activeVersion, reenabled.activeVersion)
            assertEquals(confirmed.grantedPermissions, reenabled.grantedPermissions)
            val restored = loader.loadContributions().single { it.pluginId == pluginId }
            assertEquals(beforeDisable, restored)
            assertEquals(confirmed.grantedPermissions.toSet(), restored.grantedPermissions)
            assertEquals(activeDecision, resolveSignup(restored))
            assertArrayEquals(
                activeData,
                installer.verifiedStoredPackage(SCHOOL_ID, pluginId).artifactMap.getValue(dataPath)
            )

            val rollback = installer.rollback(SCHOOL_ID, pluginId)
            assertEquals("1.0.0", rollback.activeVersion)
            assertEquals(listOf("ui.slot.render", "network.request"), rollback.grantedPermissions)
            val cleanup = installer.uninstall(SCHOOL_ID, pluginId, "runtime non-interference evidence")
            assertEquals(1, cleanup.installationFiles)
            assertEquals(
                emptyList<cn.edu.haut.campus.core.packages.v2.ExtensionInstallation>(),
                installer.snapshot()
            )

        } finally {
            root.toFile().deleteRecursively()
        }

        val afterAudit = hostTreeAudit(repoRoot)
        assertEquals(
            "host source tree audit (untracked/modified, full coverage) must be unchanged by the plugin lifecycle",
            beforeAudit,
            afterAudit
        )
        println(
            "[W6-05 AC-35 Android runtime-non-interference] audit_lines=" + afterAudit.size +
                " plugin_id=" + UNOFFICIAL_PLUGIN +
                " publisher_id=" + UNOFFICIAL_PUBLISHER +
                " result=HOST_TREE_UNTOUCHED"
        )
    }

    private fun resolveSignup(contribution: ExtensionUiContribution): DeclarativeCommandDecision =
        DeclarativeCommandGate.resolve(
            pluginId = contribution.pluginId,
            commandName = "open-signup",
            declarations = contribution.commands,
            grantedPermissions = contribution.grantedPermissions,
            allowedOrigins = contribution.allowedOrigins,
            allowedHostRoutes = emptySet()
        )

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

    /**
     * Full-coverage audit of untracked/modified files in the host source tree.
     * This intentionally never inspects HEAD^{tree}: it measures working-tree
     * interference of the running lifecycle, nothing more. -uall expands
     * untracked directories so no file can hide inside a collapsed entry.
     */
    private fun hostTreeAudit(repoRoot: File): List<String> {
        val process = ProcessBuilder("git", "-C", repoRoot.absolutePath, "status", "--porcelain", "-uall")
            .redirectErrorStream(true)
            .start()
        val output = String(process.inputStream.readBytes(), StandardCharsets.UTF_8)
        val exit = process.waitFor()
        check(exit == 0) { "git status failed: " + output }
        return output.lines().filter { it.isNotBlank() }.sorted()
    }

    private companion object {
        const val SCHOOL_ID = "haut"
        const val UNOFFICIAL_PLUGIN = "org.thirdparty.study-room"
        const val UNOFFICIAL_PUBLISHER = "w605-third-party-example-publisher"
    }
}
