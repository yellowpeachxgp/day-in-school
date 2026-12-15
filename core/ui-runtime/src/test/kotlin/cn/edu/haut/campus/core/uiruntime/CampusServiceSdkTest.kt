package cn.edu.haut.campus.core.uiruntime

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.packages.crypto.PublisherKeyRegistry
import cn.edu.haut.campus.core.packages.v2.ExtensionPluginFileStore
import cn.edu.haut.campus.core.packages.v2.ExtensionPluginInstaller
import cn.edu.haut.campus.core.uiruntime.preview.ExtensionUiPreviewHarness
import java.io.File
import java.nio.file.Files
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** 直接签名公开示例中的原始文件。临时发布者只存在本次测试的安装器中。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CampusServiceSdkTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun signedTemplateOpensLibraryAndShowsReadableDataUntilRevoked() {
        val root = Files.createTempDirectory("cis-sample")
        try {
            val sample = File("../../tools/plugin-sdk/campus-service")
            val draft = checkNotNull(Json.parse(File(sample, "manifest.json").readText()).asObjOrNull)
            val fields = draft.fields.toMutableMap()
            val artifacts = checkNotNull(draft.arr("entry_artifacts")).associate { entry ->
                val path = checkNotNull(entry.str("path"))
                path to File(sample, path).readBytes()
            }
            fields["entry_artifacts"] = JsonValue.Arr(artifacts.map { (path, bytes) ->
                JsonValue.Obj(mapOf(
                    "path" to JsonValue.Str(path),
                    "sha256" to JsonValue.Str(Digests.sha256Hex(bytes)),
                    "size_bytes" to JsonValue.Num(bytes.size.toString())
                ))
            })
            val pair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
            val signer = Signature.getInstance("Ed25519")
            signer.initSign(pair.private)
            signer.update(Json.canonical(JsonValue.Obj(fields)).toByteArray())
            fields["signature"] = JsonValue.Obj(mapOf(
                "algorithm" to JsonValue.Str("Ed25519"),
                "key_id" to JsonValue.Str("sample-publisher"),
                "value_base64" to JsonValue.Str(Base64.getEncoder().encodeToString(signer.sign()))
            ))
            val publicBytes = pair.public.encoded
            val keys = PublisherKeyRegistry(mapOf("sample-publisher" to publicBytes.copyOfRange(publicBytes.size - 32, publicBytes.size)))
            val installer = ExtensionPluginInstaller(ExtensionPluginFileStore(root), keys)
            val school = "schoolx"
            installer.install(Json.canonical(JsonValue.Obj(fields)).toByteArray(), artifacts, school)
            val cards = ExtensionUiPackageLoader(installer, school).loadContributions()
            val service = cards.single { it.slotId == "campus.services" }
            val click = ExtensionSlotSdk.simulate(service, "ping", emptySet()) as DeclarativeCommandDecision.Allowed
            val text = checkNotNull(VerifiedShowDataExecutor.readUtf8(installer, school, click.command))
            assertTrue(text.contains("模拟校区图书馆二楼咨询台") && text.contains("下一步"))
            val slot = mutableStateOf("home.cards")
            val navigated = mutableListOf<String>()
            compose.setContent {
                ExtensionUiPreviewHarness {
                    VerifiedExtensionSlot(
                        installer, school, 1L, slot.value, rememberExtensionUiContributions(installer, school),
                        allowedHostRoutes = setOf("library.catalog"),
                        onOpenHostRoute = { navigated.add(it) }
                    )
                }
            }
            fun visible(label: String) = compose.onAllNodesWithText(label, substring = true).fetchSemanticsNodes().isNotEmpty()
            compose.waitUntil(10_000L) { visible("查询馆藏") }
            compose.onNodeWithText("查询馆藏").performScrollTo().assertIsEnabled().performClick()
            compose.waitUntil(10_000L) { navigated.isNotEmpty() }
            assertEquals(listOf("library.catalog"), navigated)
            slot.value = "campus.services"
            compose.onNodeWithText("查看借阅指南").performScrollTo().assertIsEnabled().performClick()
            compose.waitUntil(10_000L) { visible("模拟校区图书馆二楼咨询台") }
            installer.revokePermission(school, service.pluginId, "ui.slot.render")
            compose.waitUntil(10_000L) { !visible("模拟校区图书馆二楼咨询台") && !visible("查看借阅指南") }
            assertNull(VerifiedShowDataExecutor.readUtf8(installer, school, click.command))
            val revoked = ExtensionUiPackageLoader(installer, school).loadContributions()
            assertTrue(revoked.isNotEmpty() && revoked.all { it.status == ExtensionContributionStatus.PERMISSION_DENIED })
        } finally {
            root.toFile().deleteRecursively()
        }
    }
}
