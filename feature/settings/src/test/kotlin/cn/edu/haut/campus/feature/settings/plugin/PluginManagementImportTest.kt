package cn.edu.haut.campus.feature.settings.plugin

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.core.app.ActivityOptionsCompat
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.ExtensionPluginRuntimeRegistry
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.SchoolProfile
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.packages.crypto.PublisherKeyRegistry
import cn.edu.haut.campus.core.packages.v2.ExtensionPluginFileStore
import cn.edu.haut.campus.core.packages.v2.ExtensionPluginInstaller
import cn.edu.haut.campus.core.packages.v2.ExtensionPublicKeyCodec
import cn.edu.haut.campus.feature.settings.cloud.XPeachCloudRoute
import cn.edu.haut.campus.feature.settings.plugin.state.PluginManagementUiState
import cn.edu.haut.campus.feature.settings.plugin.ui.PluginManagementScreen
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.util.ReflectionHelpers
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import java.util.concurrent.CompletableFuture
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class PluginManagementImportTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val folder = TemporaryFolder()

    private val context get() = RuntimeEnvironment.getApplication()
    private val picker = DocumentPicker()
    private val viewModels = ViewModelStore()
    private lateinit var coordinator: AccountSessionCoordinator
    private lateinit var session: ActiveSession
    private var previousCoordinator: AccountSessionCoordinator? = null
    private val schoolId get() = session.repository.schoolId
    private val keyPair by lazy { KeyPairGenerator.getInstance("Ed25519").generateKeyPair() }
    private val installer by lazy {
        val key = ExtensionPublicKeyCodec.spkiBase64ToRaw(Base64.getEncoder().encodeToString(keyPair.public.encoded))
        ExtensionPluginInstaller(ExtensionPluginFileStore(folder.newFolder().toPath()), PublisherKeyRegistry(mapOf(PUBLISHER to key)))
    }

    @Before
    fun initializeOfflineProfile() {
        // Robolectric 同一 fork 复用静态字段，本用例的切档钩子仅在本次测试存活。
        val type = AccountSessionCoordinator::class.java
        previousCoordinator = ReflectionHelpers.getStaticField(type, "instance")
        ReflectionHelpers.setStaticField(type, "instance", null)
        coordinator = AccountSessionCoordinator.getInstance(context)
        session = runBlocking { coordinator.initialize() }
    }

    @After
    fun clearViewModels() {
        viewModels.clear()
        ReflectionHelpers.setStaticField(AccountSessionCoordinator::class.java, "instance", previousCoordinator)
    }

    @Test
    fun officialSignedReferenceInstallsThroughSettingsExtensionTab() {
        val reference = generateSequence(File("").absoluteFile) { it.parentFile }
            .map { it.resolve("core/school-packages/src/test/resources/reference-v2-plugin") }
            .first { it.isDirectory }
        val signed = zip(
            "manifest.json" to reference.resolve("manifest.json").readBytes(),
            "dist/index.mjs" to reference.resolve("index.mjs").readBytes()
        )
        val actualInstaller = ExtensionPluginRuntimeRegistry.installerForContext(context, session.profileId)
        assertNull(actualInstaller.installation(schoolId, "org.example.hello-campus"))
        compose.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
                XPeachCloudRoute(repository = session.repository, onBack = {})
            }
        }
        compose.onNodeWithText("扩展功能", substring = true).performClick()
        waitForText(IMPORT_LABEL)
        choose(document("official") { signed.inputStream() })
        waitForText("dis-official-examples-2026")
        assertEquals("1.0.0", actualInstaller.installation(schoolId, "org.example.hello-campus")?.activeVersion)
    }

    @Test
    fun cancelThenInstallUpgradeConfirmRevokeDisableRollbackAndUninstall() {
        showManager()
        waitForText("暂无已安装插件")
        choose(null)
        assertTrue(installer.snapshot().isEmpty())

        choose(document("v1") { signedZip("1.0.0", listOf("ui.slot.render")).inputStream() })
        waitForText(PUBLISHER)
        compose.onNodeWithText("本机签名包 · 签名已验证", substring = true).performScrollTo().assertIsDisplayed()
        assertEquals(setOf("ui.slot.render"), installationPermissions())

        choose(document("v2") { signedZip("1.1.0", listOf("ui.slot.render", "storage.scoped")).inputStream() })
        waitForText("新增权限：storage.scoped")
        val pending = checkNotNull(installer.installation(schoolId, PLUGIN))
        assertEquals("1.0.0", pending.activeVersion)
        assertEquals("1.1.0", pending.pendingVersion)
        assertEquals("PENDING_PERMISSION_REVIEW", pending.status)
        assertEquals(setOf("ui.slot.render"), installationPermissions())
        val reviewedDigest = installer.verifiedStoredPackage(schoolId, PLUGIN, "1.1.0").manifestDigest
        compose.onNodeWithText(reviewedDigest).performScrollTo().assertIsDisplayed()

        choose(document("another-signed-v2") { signedZip("1.1.0", listOf("ui.slot.render", "notification.send")).inputStream() })
        waitForText("插件包与已保存版本的签名内容不一致")
        assertEquals(pending, installer.installation(schoolId, PLUGIN))
        compose.onNodeWithText(reviewedDigest).performScrollTo().assertIsDisplayed()

        tapTag("confirm-upgrade")
        waitForText("已确认升级权限")
        assertEquals("1.1.0", installer.installation(schoolId, PLUGIN)?.activeVersion)
        assertEquals(setOf("ui.slot.render", "storage.scoped"), installationPermissions())
        tapTag("revoke-storage.scoped")
        waitForText("已撤销权限 storage.scoped")
        assertEquals(setOf("ui.slot.render"), installationPermissions())
        tapTag("toggle-plugin")
        waitForText("已停用插件")
        assertEquals("DISABLED", installer.installation(schoolId, PLUGIN)?.status)

        tapTag("rollback-plugin")
        waitForText("已回滚插件")
        assertEquals("1.0.0", installer.installation(schoolId, PLUGIN)?.activeVersion)
        assertEquals(setOf("ui.slot.render"), installationPermissions())
        installer.putScopedStorageForTest(schoolId, PLUGIN, "test-storage", byteArrayOf(1))
        installer.putScopedStorageForTest(schoolId, PLUGIN, "test-cache", byteArrayOf(1), cache = true)
        tapTag("uninstall-plugin")
        waitForText("暂无已安装插件")
        assertNull(installer.installation(schoolId, PLUGIN))
        assertEquals(0 to 0, installer.scopedStorageCounts(schoolId, PLUGIN))
    }

    @Test
    fun badSignatureOversizeAndResolverFailureLeaveInstallationEmpty() {
        showManager()
        waitForText(IMPORT_LABEL)
        choose(document("untrusted") { signedZip("1.0.0", listOf("ui.slot.render"), "untrusted-fixture").inputStream() })
        waitForText("插件签名未通过验证")
        assertTrue(installer.snapshot().isEmpty())

        val requested = AtomicInteger()
        val closed = AtomicBoolean()
        choose(document("oversize") {
            object : InputStream() {
                override fun read(): Int = 0
                override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
                    requested.addAndGet(length)
                    return length
                }
                override fun close() { closed.set(true) }
            }
        })
        waitForText("插件包超过大小限制")
        assertEquals(MAX_SIGNED_ZIP_BYTES + 1, requested.get())
        assertTrue(closed.get())
        assertTrue(installer.snapshot().isEmpty())

        val privateDetail = "内部文档位置标记"
        choose(document("unreadable") { throw IOException(privateDetail) })
        waitForText("无法读取或保存插件包，请重试")
        compose.onNodeWithText(privateDetail, substring = true).assertDoesNotExist()
        assertEquals(0L, installer.revision.value)
    }

    @Test
    fun latePickerResultIsDiscardedEvenIfProfileAndGenerationReturnUnchanged() {
        // 保留发起选档的 Compose 实例，模拟系统结果先于宿主清理抵达。
        showManager(keepPickerMounted = true)
        launchPicker()
        val target = runBlocking { coordinator.createOfflineProfile(SchoolDirectory.hautProfile(), "备用合成档案") }
        coordinator.registerLifecycleHook("test-plugin-import", { throw IOException("合成切档失败") }, {})
        val recovered = runBlocking {
            check(runCatching { coordinator.switchProfile(target.id) }.isFailure)
            coordinator.initialize()
        }
        assertNotSame(session, recovered)
        assertEquals(session.profileId, recovered.profileId)
        assertEquals(session.generation, recovered.generation)
        val opens = AtomicInteger()
        deliver(document("late") {
            opens.incrementAndGet()
            signedZip("1.0.0", listOf("ui.slot.render")).inputStream()
        })
        assertEquals(0, opens.get())
        assertEquals(0L, installer.revision.value)
    }

    @Test
    fun profileAndSchoolSwitchClosesReaderThatIgnoresThreadInterruption() {
        showManager()
        waitForText(IMPORT_LABEL)
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val closes = AtomicInteger()
        val data = signedZip("1.0.0", listOf("ui.slot.render"))
        choose(document("slow") {
            object : InputStream() {
                val source = data.inputStream()
                override fun read(): Int = error("必须分块读取")
                override fun read(bytes: ByteArray, offset: Int, length: Int): Int {
                    entered.countDown()
                    while (true) {
                        try {
                            check(release.await(20, TimeUnit.SECONDS))
                            break
                        } catch (_: InterruptedException) {
                            // 这个合成提供者必须等到主动关闭才结束挂起的读取。
                        }
                    }
                    return source.read(bytes, offset, length)
                }
                override fun close() {
                    closes.incrementAndGet()
                    release.countDown()
                }
            }
        })
        try {
            compose.waitUntil(10_000) { entered.count == 0L }
            val targetSchool = SchoolProfile(SchoolId("plugin-import-fixture-school"), "另一所合成学校")
            val target = runBlocking { coordinator.createOfflineProfile(targetSchool, "另一合成档案") }
            val next = CompletableFuture.supplyAsync { runBlocking { coordinator.switchProfile(target.id) } }
            compose.waitUntil(10_000) {
                ShadowLooper.shadowMainLooper().idle()
                next.isDone
            }
            val current = next.join()
            assertEquals(target.id, current.profileId)
            assertEquals(targetSchool.id.value, current.repository.schoolId)
            compose.waitUntil(10_000) { closes.get() != 0 }
            assertEquals(1, closes.get())
            val targetInstaller = ExtensionPluginRuntimeRegistry.installerForContext(context, target.id)
            assertTrue(targetInstaller.snapshot().isEmpty())
            assertEquals(0L, installer.revision.value)
        } finally {
            release.countDown()
        }
    }

    private fun showManager(keepPickerMounted: Boolean = false) {
        val factory = PluginManagementViewModel.factory(session.profileId, schoolId, session.generation, { session.repository.isSessionActive }, installer, coordinator.states)
        val model = ViewModelProvider.create(viewModels, factory)[PluginManagementViewModel::class]
        compose.setContent {
            val state by model.uiState.collectAsState()
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides picker) {
                Box(Modifier.verticalScroll(rememberScrollState())) {
                    PluginManagementScreen(
                        state = if (keepPickerMounted) PluginManagementUiState(matrix = SettingsUiMatrix.Empty) else state,
                        onAction = model::onAction
                    )
                }
            }
        }
    }

    private fun choose(uri: Uri?) {
        launchPicker()
        deliver(uri)
    }

    private fun launchPicker() {
        compose.onNodeWithText(IMPORT_LABEL).performScrollTo().performClick()
        val intent = checkNotNull(picker.launchIntent)
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, intent.action)
        assertTrue(intent.getBooleanExtra(Intent.EXTRA_LOCAL_ONLY, false))
        assertTrue(intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES).orEmpty().contains("application/zip"))
    }

    private fun deliver(uri: Uri?) = compose.runOnIdle {
        val request = checkNotNull(picker.requestCode)
        picker.launchIntent = null
        picker.requestCode = null
        assertTrue(
            if (uri == null) picker.activityResultRegistry.dispatchResult(request, Activity.RESULT_CANCELED, null)
            else picker.activityResultRegistry.dispatchResult(request, Activity.RESULT_OK, Intent().setData(uri))
        )
    }

    private fun tapTag(tag: String) = compose.onNodeWithTag(tag).performScrollTo().performClick()

    private fun waitForText(text: String) = compose.waitUntil(10_000) {
        compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
    }

    private fun document(name: String, open: () -> InputStream): Uri =
        Uri.Builder().scheme("content").authority("plugin-import-test").appendPath(name).build().also { uri ->
            shadowOf(context.contentResolver).registerInputStreamSupplier(uri) { open() }
        }

    private fun installationPermissions(): Set<String> =
        checkNotNull(installer.installation(schoolId, PLUGIN)).grantedPermissions.toSet()

    private fun signedZip(version: String, permissions: List<String>, publisher: String = PUBLISHER): ByteArray {
        val fields = mutableMapOf<String, JsonValue>(
            "schema_version" to JsonValue.Str("dis-extension/v2"),
            "plugin_id" to JsonValue.Str(PLUGIN),
            "name" to JsonValue.Str("合成签名插件"),
            "version" to JsonValue.Str(version),
            "min_host_api" to JsonValue.Num("2"),
            "max_host_api" to JsonValue.Num("2"),
            "permissions" to JsonValue.Arr(permissions.map { JsonValue.Str(it) }),
            "allowed_origins" to JsonValue.Arr(emptyList()),
            "ui_slots" to JsonValue.Arr(emptyList()),
            "commands" to JsonValue.Arr(emptyList()),
            "entry_artifacts" to JsonValue.Arr(emptyList())
        )
        val signature = Signature.getInstance("Ed25519").run {
            initSign(keyPair.private)
            update(Json.canonical(JsonValue.Obj(fields)).toByteArray())
            Base64.getEncoder().encodeToString(sign())
        }
        fields["signature"] = JsonValue.Obj(
            mapOf(
                "algorithm" to JsonValue.Str("Ed25519"),
                "key_id" to JsonValue.Str(publisher),
                "value_base64" to JsonValue.Str(signature)
            )
        )
        return zip("manifest.json" to Json.canonical(JsonValue.Obj(fields)).toByteArray())
    }

    private fun zip(vararg entries: Pair<String, ByteArray>): ByteArray {
        val buffer = ByteArrayOutputStream()
        ZipOutputStream(buffer).use { zip ->
            for ((name, bytes) in entries) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return buffer.toByteArray()
    }

    private class DocumentPicker : ActivityResultRegistryOwner {
        var launchIntent: Intent? = null
        var requestCode: Int? = null
        override val activityResultRegistry = object : ActivityResultRegistry() {
            override fun <I, O> onLaunch(code: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                requestCode = code
                launchIntent = contract.createIntent(RuntimeEnvironment.getApplication(), input)
            }
        }
    }

    private companion object {
        const val IMPORT_LABEL = "导入签名插件包"
        const val PLUGIN = "org.example.plugin-import-test"
        const val PUBLISHER = "fixture-plugin-import"
    }
}
