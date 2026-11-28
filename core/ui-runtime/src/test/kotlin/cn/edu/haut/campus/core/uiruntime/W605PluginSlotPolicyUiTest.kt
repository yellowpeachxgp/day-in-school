package cn.edu.haut.campus.core.uiruntime

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.packages.crypto.PublisherKeyRegistry
import cn.edu.haut.campus.core.packages.v2.ExtensionPackZip
import cn.edu.haut.campus.core.packages.v2.ExtensionPluginFileStore
import cn.edu.haut.campus.core.packages.v2.ExtensionPluginInstaller
import cn.edu.haut.campus.core.packages.v2.ExtensionPublicKeyCodec
import cn.edu.haut.campus.core.uiruntime.preview.ExtensionUiPreviewHarness
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * W6-05 slot-policy regression: the official card must not merely contain an
 * open_url ActionButton in its signed model; the button must survive the real
 * campus.services maxNodes policy and remain clickable in the rendered slot.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class W605PluginSlotPolicyUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun officialRepairClubOpenUrlButtonSurvivesCampusServicesPolicyAndIsClickable() {
        val root = Files.createTempDirectory("w605-slot-policy-ui")
        try {
            val installer = newInstaller(root)
            installer.installArchive(zipBytes(OFFICIAL_PLUGIN, "1.0.0"), SCHOOL_ID)
            val contribution = ExtensionUiPackageLoader(installer, SCHOOL_ID).loadContributions()
                .single { it.pluginId == OFFICIAL_PLUGIN }
            val policy = ExtensionSlotPolicies.policyFor("campus.services") ?: error("missing campus.services policy")
            val nodes = contribution.card?.nodes.orEmpty()
            val actionIndex = nodes.indexOfFirst { it is FeatureUiNode.ActionButtonNode }
            assertTrue("official card must fit campus.services maxNodes", nodes.size <= policy.maxNodes)
            assertTrue("open_url action must be inside the rendered node budget", actionIndex >= 0 && actionIndex < policy.maxNodes)

            val invoked = mutableListOf<ResolvedDeclarativeCommand>()
            composeRule.setContent {
                ExtensionUiPreviewHarness {
                    ExtensionSlotHost(
                        slotId = "campus.services",
                        contributions = listOf(contribution),
                        allowedHostRoutes = emptySet(),
                        onCommand = DeclarativeCommandHandler { command -> invoked += command }
                    )
                }
            }

            composeRule.onNodeWithText("打开报名页（演示·非真实入口）")
                .performScrollTo()
                .assertIsDisplayed()
                .assertIsEnabled()
                .performClick()
            composeRule.waitForIdle()

            val command = invoked.single()
            assertEquals("open_url", command.type)
            assertEquals("open-signup", command.declaration.name)
            assertEquals("https://repair-club.example/appointment", command.target)
        } finally {
            root.toFile().deleteRecursively()
        }
    }

    private fun newInstaller(root: Path): ExtensionPluginInstaller {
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
        ExtensionPackZip.unpack(bytes)
        return bytes
    }

    private fun resourceText(name: String): String {
        val stream = javaClass.getResourceAsStream("/w605-plugin-fixtures/" + name)
            ?: error("missing test resource: " + name)
        return stream.use { String(it.readBytes(), StandardCharsets.UTF_8) }
    }

    private companion object {
        const val SCHOOL_ID = "haut"
        const val OFFICIAL_PLUGIN = "cn.edu.haut.repair-club"
    }
}
