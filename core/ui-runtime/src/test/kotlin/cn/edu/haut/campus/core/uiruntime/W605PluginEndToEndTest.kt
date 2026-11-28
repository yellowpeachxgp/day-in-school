package cn.edu.haut.campus.core.uiruntime

import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.packages.PackageError
import cn.edu.haut.campus.core.packages.PackageException
import cn.edu.haut.campus.core.packages.crypto.PublisherKeyRegistry
import cn.edu.haut.campus.core.packages.v2.ExtensionPackZip
import cn.edu.haut.campus.core.packages.v2.ExtensionPluginFileStore
import cn.edu.haut.campus.core.packages.v2.ExtensionPluginInstaller
import cn.edu.haut.campus.core.packages.v2.ExtensionPublicKeyCodec
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * W6-05 Android end-to-end acceptance for the official repair-club example and the
 * second-publisher unofficial example. The packs are real dis-plugin CLI ZIP output;
 * tests consume them only through the production strict ZIP + signature + digest chain.
 */
class W605PluginEndToEndTest {
    @Test
    fun ac34OfficialRepairClubCompletesLoadRenderOpenUrlUpgradeRollbackAndUninstall() {
        val root = Files.createTempDirectory("w605-official-android")
        try {
            val installer = newInstaller(root)
            val v1 = zipBytes(OFFICIAL_PLUGIN, "1.0.0")
            val v11 = zipBytes(OFFICIAL_PLUGIN, "1.1.0")

            val installed = installer.installArchive(v1, SCHOOL_ID)
            assertEquals("1.0.0", installed.installation.activeVersion)
            assertEquals("ENABLED", installed.installation.status)
            assertEquals(listOf("ui.slot.render", "network.request"), installed.installation.grantedPermissions)

            val loader = ExtensionUiPackageLoader(installer, SCHOOL_ID)
            val contribution = loader.loadContributions().single { it.pluginId == OFFICIAL_PLUGIN }
            assertEquals(ExtensionContributionStatus.READY, contribution.status)
            assertEquals("campus.services", contribution.slotId)
            assertEquals("计算机服务社维修预约", contribution.card?.title)
            assertTrue(contribution.card?.nodes.orEmpty().any { it is FeatureUiNode.KeyValueNode && it.value?.contains("W111") == true })
            assertTrue(contribution.card?.nodes.orEmpty().any { it is FeatureUiNode.MetricNode && it.value?.contains("3 人") == true })
            // 内容诚实性：卡片可见位置必须呈现 UNVERIFIED/SIMULATED 徽章；
            // 报名按钮明示「演示·非真实入口」，example.cn 或任何真实可解析域名都不得占位。
            assertTrue(contribution.card?.nodes.orEmpty().any { it is FeatureUiNode.BadgeNode && it.value == "UNVERIFIED" })
            assertTrue(contribution.card?.nodes.orEmpty().any { it is FeatureUiNode.BadgeNode && it.value == "SIMULATED" })
            val signupButton = contribution.card?.nodes.orEmpty().filterIsInstance<FeatureUiNode.ActionButtonNode>().single()
            assertTrue(signupButton.label.contains("非真实入口"))
            assertTrue(signupButton.value?.contains("SIMULATED") == true)

            val openDecision = resolveCommand(contribution, "open-signup")
            assertTrue(openDecision is DeclarativeCommandDecision.Allowed)
            val openCommand = (openDecision as DeclarativeCommandDecision.Allowed).command
            assertEquals("open_url", openCommand.type)
            assertEquals("https://repair-club.example/appointment", openCommand.target)

            val showDecision = resolveCommand(contribution, "show-service-data")
            assertTrue(showDecision is DeclarativeCommandDecision.Allowed)
            val data = VerifiedShowDataExecutor.readUtf8(
                installer,
                SCHOOL_ID,
                (showDecision as DeclarativeCommandDecision.Allowed).command,
                maxChars = 4000
            )
            assertNotNull(data)
            assertTrue(data.orEmpty().contains("清灰保养"))
            assertTrue(data.orEmpty().contains("20 元"))
            assertTrue(data.orEmpty().contains("UNVERIFIED"))
            assertTrue(data.orEmpty().contains("SIMULATED_DEMO_LINK_NOT_REAL_ENTRY"))
            assertTrue(data.orEmpty().contains("演示用示例链接（非真实入口）"))

            val upgrade = installer.installArchive(v11, SCHOOL_ID)
            assertEquals("PENDING_PERMISSION_REVIEW", upgrade.installation.status)
            assertEquals("1.0.0", upgrade.installation.activeVersion)
            assertEquals("1.1.0", upgrade.installation.pendingVersion)
            assertEquals(listOf("storage.scoped"), upgrade.installation.pendingPermissions)
            assertEquals(listOf("ui.slot.render", "network.request"), upgrade.installation.grantedPermissions)

            val pendingContribution = loader.loadContributions().single { it.pluginId == OFFICIAL_PLUGIN }
            assertEquals("1.0.0", pendingContribution.activeVersion)
            assertTrue(pendingContribution.card?.nodes.orEmpty().any { it is FeatureUiNode.TextNode && it.value?.contains("18:30–21:00") == true })

            val confirmed = installer.confirmPendingPermissions(SCHOOL_ID, OFFICIAL_PLUGIN)
            assertEquals("1.1.0", confirmed.activeVersion)
            assertEquals(listOf("ui.slot.render", "network.request", "storage.scoped"), confirmed.grantedPermissions)
            installer.putScopedStorageForTest(SCHOOL_ID, OFFICIAL_PLUGIN, "queue-preference", byteArrayOf(1), cache = false)
            installer.putScopedStorageForTest(SCHOOL_ID, OFFICIAL_PLUGIN, "card-cache", byteArrayOf(1), cache = true)
            assertEquals(1 to 1, installer.scopedStorageCounts(SCHOOL_ID, OFFICIAL_PLUGIN))

            val rollback = installer.rollback(SCHOOL_ID, OFFICIAL_PLUGIN)
            assertEquals("1.0.0", rollback.activeVersion)
            assertEquals(listOf("ui.slot.render", "network.request"), rollback.grantedPermissions)

            val cleanup = installer.uninstall(SCHOOL_ID, OFFICIAL_PLUGIN, "W6-05 AC-34 uninstall")
            assertEquals(1, cleanup.installationFiles)
            assertEquals(1, cleanup.storageFiles)
            assertEquals(1, cleanup.cacheFiles)
            assertTrue(cleanup.packageVersionFiles >= 2)
            assertEquals(null, installer.installation(SCHOOL_ID, OFFICIAL_PLUGIN))
            assertEquals(emptyList<cn.edu.haut.campus.core.packages.v2.ExtensionInstallation>(), installer.snapshot())
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun ac35UnofficialSecondPublisherCompletesSameLifecycleWithoutHostModificationHooks() {
        val root = Files.createTempDirectory("w605-unofficial-android")
        try {
            val installer = newInstaller(root)
            installer.installArchive(zipBytes(UNOFFICIAL_PLUGIN, "1.0.0"), SCHOOL_ID)
            val loader = ExtensionUiPackageLoader(installer, SCHOOL_ID)
            val contribution = loader.loadContributions().single { it.pluginId == UNOFFICIAL_PLUGIN }
            assertEquals(ExtensionContributionStatus.READY, contribution.status)
            assertEquals("第三方自习室互助卡片", contribution.card?.title)
            val decision = resolveCommand(contribution, "open-signup")
            assertTrue(decision is DeclarativeCommandDecision.Allowed)
            assertEquals("open_url", (decision as DeclarativeCommandDecision.Allowed).command.type)

            val upgrade = installer.installArchive(zipBytes(UNOFFICIAL_PLUGIN, "1.1.0"), SCHOOL_ID)
            assertEquals("PENDING_PERMISSION_REVIEW", upgrade.installation.status)
            installer.confirmPendingPermissions(SCHOOL_ID, UNOFFICIAL_PLUGIN)
            val rollback = installer.rollback(SCHOOL_ID, UNOFFICIAL_PLUGIN)
            assertEquals("1.0.0", rollback.activeVersion)
            assertEquals(listOf("ui.slot.render", "network.request"), rollback.grantedPermissions)
            val cleanup = installer.uninstall(SCHOOL_ID, UNOFFICIAL_PLUGIN, "W6-05 AC-35 uninstall")
            assertEquals(1, cleanup.installationFiles)
            assertEquals(emptyList<cn.edu.haut.campus.core.packages.v2.ExtensionInstallation>(), installer.snapshot())
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun ac36UnsupportedCommandInsufficientPermissionAndCrossScopeAccessFailClosed() {
        val root = Files.createTempDirectory("w605-android-fail-closed")
        val otherProfileRoot = Files.createTempDirectory("w605-android-other-profile")
        try {
            val maliciousZip = zipBytes(UNOFFICIAL_PLUGIN, "1.0.0").copyOf()
            maliciousZip[maliciousZip.size - 22] = (maliciousZip[maliciousZip.size - 22].toInt() xor 0x5A).toByte()
            assertPackageFailure { ExtensionPackZip.unpack(maliciousZip) }

            val installer = newInstaller(root)
            installer.installArchive(zipBytes(UNOFFICIAL_PLUGIN, "1.0.0"), SCHOOL_ID)
            val contribution = ExtensionUiPackageLoader(installer, SCHOOL_ID).loadContributions()
                .single { it.pluginId == UNOFFICIAL_PLUGIN }

            val unsupported = DeclarativeCommandGate.resolve(
                pluginId = UNOFFICIAL_PLUGIN,
                commandName = "unsupportedProbe",
                declarations = contribution.commands,
                grantedPermissions = contribution.grantedPermissions,
                allowedOrigins = contribution.allowedOrigins,
                allowedHostRoutes = emptySet()
            )
            assertTrue(unsupported is DeclarativeCommandDecision.Blocked)
            assertEquals(DeclarativeCommandGate.COMMAND_UNSUPPORTED, (unsupported as DeclarativeCommandDecision.Blocked).errorCode)

            val openDeclaration = contribution.commands.single { it.name == "open-signup" }
            val maliciousUrlWithUserInfo = "https://thirdparty.example/study-room#fragment"
                .replace("https://", "https://" + "u" + ":" + "p" + "@")
            val maliciousOpenUrl = openDeclaration.copy(url = maliciousUrlWithUserInfo)
            val maliciousDecision = DeclarativeCommandGate.resolve(
                pluginId = UNOFFICIAL_PLUGIN,
                commandName = "open-signup",
                declarations = listOf(maliciousOpenUrl),
                grantedPermissions = contribution.grantedPermissions,
                allowedOrigins = contribution.allowedOrigins,
                allowedHostRoutes = emptySet()
            )
            assertTrue(maliciousDecision is DeclarativeCommandDecision.Blocked)
            assertEquals(DeclarativeCommandGate.TARGET_INVALID, (maliciousDecision as DeclarativeCommandDecision.Blocked).errorCode)

            installer.revokePermission(SCHOOL_ID, UNOFFICIAL_PLUGIN, "network.request")
            val denied = DeclarativeCommandGate.resolve(
                pluginId = UNOFFICIAL_PLUGIN,
                commandName = "open-signup",
                declarations = contribution.commands,
                grantedPermissions = installer.installation(SCHOOL_ID, UNOFFICIAL_PLUGIN)?.grantedPermissions.orEmpty().toSet(),
                allowedOrigins = contribution.allowedOrigins,
                allowedHostRoutes = emptySet()
            )
            assertTrue(denied is DeclarativeCommandDecision.Blocked)
            assertEquals(DeclarativeCommandGate.PERMISSION_DENIED, (denied as DeclarativeCommandDecision.Blocked).errorCode)

            assertEquals(null, installer.installation("schooly", UNOFFICIAL_PLUGIN))
            assertEquals(emptyList<ExtensionUiContribution>(), ExtensionUiPackageLoader(installer, "schooly").loadContributions())
            val otherProfileInstaller = newInstaller(otherProfileRoot)
            assertEquals(emptyList<ExtensionUiContribution>(), ExtensionUiPackageLoader(otherProfileInstaller, SCHOOL_ID).loadContributions())
            assertEquals(null, otherProfileInstaller.installation(SCHOOL_ID, UNOFFICIAL_PLUGIN))
        } finally {
            root.toFile().deleteRecursively()
            otherProfileRoot.toFile().deleteRecursively()
        }
    }

    @Test
    fun ac36CrossEndOpenUrlAlignmentWeakPermissionFragmentAndUserInfoFailClosed() {
        val root = Files.createTempDirectory("w605-android-cross-end-alignment")
        try {
            val installer = newInstaller(root)

            // 跨端对齐负例 1：open_url 的 required_permission 弱化为 ui.slot.render
            // 且插件从未申请 network.request；即便声明权限已授予，两端都必须拒绝。
            val weakInstall = installer.installArchive(zipBytes(WEAK_PROBE_PLUGIN, "1.0.0"), SCHOOL_ID)
            assertEquals(listOf("ui.slot.render"), weakInstall.installation.grantedPermissions)
            val weakContribution = ExtensionUiPackageLoader(installer, SCHOOL_ID).loadContributions()
                .single { it.pluginId == WEAK_PROBE_PLUGIN }
            val weakDecision = resolveCommand(weakContribution, "open-signup")
            assertTrue(weakDecision is DeclarativeCommandDecision.Blocked)
            assertEquals(DeclarativeCommandGate.PERMISSION_DENIED, (weakDecision as DeclarativeCommandDecision.Blocked).errorCode)

            // 跨端对齐负例 2/3：与云端同一个签名夹具命令，open_url 携带 fragment
            // 或 userInfo 时两端都必须拒绝（最严端为准）。
            installer.installArchive(zipBytes(UNOFFICIAL_PLUGIN, "1.0.0"), SCHOOL_ID)
            val contribution = ExtensionUiPackageLoader(installer, SCHOOL_ID).loadContributions()
                .single { it.pluginId == UNOFFICIAL_PLUGIN }
            val fragmentDecision = resolveCommand(contribution, "probe-fragment-url")
            assertTrue(fragmentDecision is DeclarativeCommandDecision.Blocked)
            assertEquals(DeclarativeCommandGate.TARGET_INVALID, (fragmentDecision as DeclarativeCommandDecision.Blocked).errorCode)
            val userInfoDecision = resolveCommand(contribution, "probe-userinfo-url")
            assertTrue(userInfoDecision is DeclarativeCommandDecision.Blocked)
            assertEquals(DeclarativeCommandGate.TARGET_INVALID, (userInfoDecision as DeclarativeCommandDecision.Blocked).errorCode)
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    @Test
    fun ac36SignatureReplacementAndRollbackOrHostStorageTamperFailClosed() {
        val root = Files.createTempDirectory("w605-android-tamper")
        try {
            val keys = publisherKeys()
            val substituted = PublisherKeyRegistry(mapOf(
                OFFICIAL_PUBLISHER to ExtensionPublicKeyCodec.spkiBase64ToRaw(keys.getValue(UNOFFICIAL_PUBLISHER)),
                UNOFFICIAL_PUBLISHER to ExtensionPublicKeyCodec.spkiBase64ToRaw(keys.getValue(UNOFFICIAL_PUBLISHER))
            ))
            val substitutedInstaller = ExtensionPluginInstaller(ExtensionPluginFileStore(root.resolve("substituted")), substituted)
            val signatureFailure = assertPackageFailure {
                substitutedInstaller.installArchive(zipBytes(OFFICIAL_PLUGIN, "1.0.0"), SCHOOL_ID)
            }
            assertEquals(PackageError.SIGNATURE_INVALID, signatureFailure.error)
            assertEquals(null, substitutedInstaller.installation(SCHOOL_ID, OFFICIAL_PLUGIN))

            val installer = newInstaller(root.resolve("valid"))
            installer.installArchive(zipBytes(OFFICIAL_PLUGIN, "1.0.0"), SCHOOL_ID)
            installer.installArchive(zipBytes(OFFICIAL_PLUGIN, "1.1.0"), SCHOOL_ID)
            installer.confirmPendingPermissions(SCHOOL_ID, OFFICIAL_PLUGIN)

            val rollbackArtifact = versionArtifactPath(root.resolve("valid"), OFFICIAL_PLUGIN, "1.0.0", "assets/service-data.json")
            Files.write(rollbackArtifact, "tampered rollback target".toByteArray(StandardCharsets.UTF_8))
            val rollbackFailure = assertPackageFailure {
                installer.rollback(SCHOOL_ID, OFFICIAL_PLUGIN)
            }
            assertEquals(PackageError.FILE_HASH_MISMATCH, rollbackFailure.error)
            assertEquals("1.1.0", installer.installation(SCHOOL_ID, OFFICIAL_PLUGIN)?.activeVersion)
            assertEquals(listOf("ui.slot.render", "network.request", "storage.scoped"), installer.installation(SCHOOL_ID, OFFICIAL_PLUGIN)?.grantedPermissions)

            val activeArtifact = versionArtifactPath(root.resolve("valid"), OFFICIAL_PLUGIN, "1.1.0", "assets/service-data.json")
            Files.write(activeArtifact, "host storage corruption".toByteArray(StandardCharsets.UTF_8))
            val contribution = ExtensionUiPackageLoader(installer, SCHOOL_ID).loadContributions()
                .single { it.pluginId == OFFICIAL_PLUGIN }
            assertEquals(ExtensionContributionStatus.ERROR, contribution.status)
            val showDecision = resolveCommand(contribution, "show-service-data")
            if (showDecision is DeclarativeCommandDecision.Allowed) {
                assertEquals(null, VerifiedShowDataExecutor.readUtf8(installer, SCHOOL_ID, showDecision.command))
            }
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    private fun resolveCommand(
        contribution: ExtensionUiContribution,
        commandName: String
    ): DeclarativeCommandDecision = DeclarativeCommandGate.resolve(
        pluginId = contribution.pluginId,
        commandName = commandName,
        declarations = contribution.commands,
        grantedPermissions = contribution.grantedPermissions,
        allowedOrigins = contribution.allowedOrigins,
        allowedHostRoutes = emptySet()
    )

    private fun newInstaller(root: Path): ExtensionPluginInstaller {
        // CI models the host-side publisher pinning decision explicitly. The public key is
        // read from the repository test keyring fixture, never trusted merely because a zip embeds it.
        val keys = publisherKeys().mapValues { (_, spki) -> ExtensionPublicKeyCodec.spkiBase64ToRaw(spki) }
        return ExtensionPluginInstaller(
            store = ExtensionPluginFileStore(root),
            keys = PublisherKeyRegistry(keys)
        )
    }

    private fun publisherKeys(): Map<String, String> {
        val root = Json.parse(resourceText("publisher-keys.json")).asObjOrNull ?: error("publisher-keys.json must be an object")
        val publishers = root.fields["publishers"]?.asObjOrNull ?: error("publisher-keys.json missing publishers")
        return publishers.fields.mapValues { (_, value) -> value.stringOrNull() ?: error("publisher key must be string") }
    }

    private fun zipBytes(pluginId: String, version: String): ByteArray {
        val text = resourceText(pluginId + "-" + version + ".zip.base64").trim()
        val bytes = Base64.getDecoder().decode(text)
        // The test intentionally exercises the production unpacker before install, proving the
        // base64 resource is a closed-world dis-plugin pack rather than a hand-made shortcut.
        ExtensionPackZip.unpack(bytes)
        return bytes
    }

    private fun resourceText(name: String): String {
        val stream = javaClass.getResourceAsStream("/w605-plugin-fixtures/" + name)
            ?: error("missing test resource: " + name)
        return stream.use { String(it.readBytes(), StandardCharsets.UTF_8) }
    }

    private fun versionArtifactPath(root: Path, pluginId: String, version: String, artifactPath: String): Path {
        fun encode(value: String): String = Base64.getUrlEncoder().withoutPadding()
            .encodeToString(value.toByteArray(StandardCharsets.UTF_8))
        return root.resolve("versions").resolve(encode(pluginId)).resolve(encode(version))
            .resolve("artifacts").resolve(artifactPath)
    }

    private fun assertPackageFailure(block: () -> Unit): PackageException {
        try {
            block()
        } catch (error: PackageException) {
            return error
        }
        throw AssertionError("expected PackageException")
    }

    private companion object {
        const val SCHOOL_ID = "haut"
        const val OFFICIAL_PLUGIN = "cn.edu.haut.repair-club"
        const val UNOFFICIAL_PLUGIN = "org.thirdparty.study-room"
        const val WEAK_PROBE_PLUGIN = "org.thirdparty.weak-open-url-probe"
        const val OFFICIAL_PUBLISHER = "w605-official-repair-club-example"
        const val UNOFFICIAL_PUBLISHER = "w605-third-party-example-publisher"
    }
}
