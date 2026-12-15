package cn.edu.haut.campus.feature.settings.plugin

import android.app.Activity
import android.app.Application
import android.content.ContentProvider
import android.content.ContentResolver
import android.content.ContentValues
import android.content.Intent
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.OperationCanceledException
import android.os.ParcelFileDescriptor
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
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.util.ReflectionHelpers
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.util.Base64
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = PluginManagementImportTest.FixtureApplication::class)
class PluginManagementImportTest {
    @get:Rule val compose = createComposeRule()
    @get:Rule val folder = TemporaryFolder()

    private val context get() = RuntimeEnvironment.getApplication() as FixtureApplication
    private val picker = DocumentPicker()
    private val viewModels = ViewModelStore()
    private lateinit var coordinator: AccountSessionCoordinator
    private lateinit var session: ActiveSession
    private var previousCoordinator: AccountSessionCoordinator? = null
    private val schoolId get() = session.repository.schoolId
    private val keyPair by lazy { KeyPairGenerator.getInstance("Ed25519").generateKeyPair() }
    private val directoryKey by lazy { KeyPairGenerator.getInstance("Ed25519").generateKeyPair() }
    private val contributor by lazy { KeyPairGenerator.getInstance("Ed25519").generateKeyPair() }
    private val installer by lazy {
        val key = ExtensionPublicKeyCodec.spkiBase64ToRaw(Base64.getEncoder().encodeToString(keyPair.public.encoded))
        val issuer = ExtensionPublicKeyCodec.spkiBase64ToRaw(Base64.getEncoder().encodeToString(directoryKey.public.encoded))
        ExtensionPluginInstaller(
            ExtensionPluginFileStore(folder.newFolder().toPath()),
            PublisherKeyRegistry(mapOf(PUBLISHER to key)),
            directoryIssuers = PublisherKeyRegistry(mapOf("host-directory" to issuer))
        )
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
        compose.onNodeWithTag("confirm-rollback-dialog").performClick()
        waitForText("已回滚插件")
        assertEquals("1.0.0", installer.installation(schoolId, PLUGIN)?.activeVersion)
        assertEquals(setOf("ui.slot.render"), installationPermissions())
        installer.putScopedStorageForTest(schoolId, PLUGIN, "test-storage", byteArrayOf(1))
        installer.putScopedStorageForTest(schoolId, PLUGIN, "test-cache", byteArrayOf(1), cache = true)
        tapTag("uninstall-plugin")
        compose.onNodeWithTag("confirm-uninstall-dialog").performClick()
        waitForText("暂无已安装插件")
        assertNull(installer.installation(schoolId, PLUGIN))
        assertEquals(0 to 0, installer.scopedStorageCounts(schoolId, PLUGIN))
    }

    @Test
    fun 签名目录与独立包分别确认后支持更新和撤销() {
        showManager()
        waitForText("可信发布者")
        tapTag("publisher-directory")
        waitForText("本校尚未接入独立发布者")
        choosePublisher(directoryDocument(1))
        waitForText("审核独立发布者")
        compose.onNodeWithTag("cancel-publisher-review").performClick()
        assertTrue(installer.publisherSnapshot(schoolId).records.isEmpty())
        choosePublisher(directoryDocument(1))
        waitForText("审核独立发布者")
        compose.onNodeWithTag("confirm-publisher-review").performClick()
        waitForText("已审核发布者，请另行导入签名插件包")
        assertEquals(1, installer.publisherSnapshot(schoolId).records.single().version)
        assertTrue(installer.snapshot().isEmpty())

        val zip = signedZip("1.0.0", listOf("ui.slot.render"), INDEPENDENT, contributor)
        choose(document("before-cancel") { zip.inputStream() })
        waitForText("审核插件安装")
        waitForText("声明权限　ui.slot.render")
        compose.onNodeWithTag("cancel-publisher-review").performClick()
        assertTrue(installer.snapshot().isEmpty())
        choose(document("reviewed") { zip.inputStream() })
        waitForText("审核插件安装")
        compose.onNodeWithTag("confirm-publisher-review").performClick()
        waitForText("已导入签名插件包")
        assertEquals(setOf("ui.slot.render"), installationPermissions())
        choosePublisher(directoryDocument(2))
        waitForText("审核发布者更新")
        waitForText("原目录第 1 版")
        compose.onNodeWithTag("confirm-publisher-review").performClick()
        waitForText("已审核发布者，请另行导入签名插件包")
        assertEquals(2, installer.publisherSnapshot(schoolId).records.single().version)
        tapTag("publisher-revoke-$INDEPENDENT")
        waitForText("撤销发布者信任")
        compose.onNodeWithTag("cancel-publisher-review").performClick()
        assertEquals("ENABLED", installer.snapshot().single().status)
        tapTag("publisher-revoke-$INDEPENDENT")
        compose.onNodeWithTag("confirm-publisher-review").performClick()
        waitForText("已撤销发布者，相关插件已停用")
        assertTrue(installationPermissions().isEmpty())
        assertEquals("DISABLED", installer.snapshot().single().status)
        choosePublisher(directoryDocument(2))
        waitForText("请选择更高版本的签名目录")
        assertTrue(installer.publisherSnapshot(schoolId).records.single().revoked)
    }

    @Test
    fun 自签过大和切档前未确认的目录均不得写入() {
        showManager()
        waitForText("可信发布者")
        tapTag("publisher-directory")
        choosePublisher(directoryDocument(1, contributor))
        waitForText("目录签名、发布者或授权状态未通过验证，请重新核对")
        choosePublisher(ByteArray(MAX_PUBLISHER_BYTES + 1))
        waitForText("目录文件超过 16 KiB，请选择单条签名记录")
        choosePublisher(directoryDocument(1))
        waitForText("审核独立发布者")
        val originalSchool = schoolId
        val target = switchToOtherSchool()
        compose.waitForIdle()
        compose.onNodeWithTag("confirm-publisher-review").assertDoesNotExist()
        assertTrue(installer.publisherSnapshot(originalSchool).records.isEmpty())
        assertNoInstallations(target)
    }

    private var publisherSequence = 0

    private fun choosePublisher(bytes: ByteArray) {
        tapTag("publisher-import")
        val intent = checkNotNull(picker.launchIntent)
        assertEquals(Intent.ACTION_OPEN_DOCUMENT, intent.action)
        assertTrue(intent.getBooleanExtra(Intent.EXTRA_LOCAL_ONLY, false))
        assertTrue(intent.getStringArrayExtra(Intent.EXTRA_MIME_TYPES).orEmpty().contains("application/json"))
        deliver(document("publisher-${publisherSequence++}") { bytes.inputStream() })
    }

    private fun directoryDocument(version: Int, signer: KeyPair = directoryKey): ByteArray {
        val fields = mutableMapOf<String, JsonValue>(
            "format" to JsonValue.Str("dis-extension-publisher/v1"),
            "issuer_id" to JsonValue.Str("host-directory"),
            "publisher_id" to JsonValue.Str(INDEPENDENT),
            "school_id" to JsonValue.Str(schoolId),
            "version" to JsonValue.Num(version.toString()),
            "plugin_ids" to JsonValue.Arr(listOf(JsonValue.Str(PLUGIN))),
            "public_key_spki_base64" to JsonValue.Str(Base64.getEncoder().encodeToString(contributor.public.encoded)),
            "status" to JsonValue.Str("ACTIVE")
        )
        val signature = Signature.getInstance("Ed25519").run {
            initSign(signer.private)
            update(("dis-extension-publisher/v1\n" + Json.canonical(JsonValue.Obj(fields))).toByteArray())
            Base64.getEncoder().encodeToString(sign())
        }
        fields["signature_base64"] = JsonValue.Str(signature)
        return Json.canonical(JsonValue.Obj(fields)).toByteArray()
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
    fun switchingProfileCancelsBlockedDescriptorOpen() {
        showManager()
        waitForText(IMPORT_LABEL)
        val entered = CountDownLatch(1)
        val canceled = CountDownLatch(1)
        val finished = CountDownLatch(1)
        choose(context.documents.register("blocked-open") { signal ->
            signal.setOnCancelListener { canceled.countDown() }
            entered.countDown()
            try {
                check(canceled.await(20, TimeUnit.SECONDS))
                signal.throwIfCanceled()
                error("解锁后应观察到取消")
            } catch (error: OperationCanceledException) {
                finished.countDown()
                throw error
            }
        })

        compose.waitUntil(10_000) { entered.count == 0L }
        val target = switchToOtherSchool()
        compose.waitUntil(10_000) { finished.count == 0L }
        assertNoInstallations(target)
    }

    @Test
    fun descriptorReturnedAfterCancellationIsClosedWithoutReadingOrInstalling() {
        showManager()
        waitForText(IMPORT_LABEL)
        val entered = CountDownLatch(1)
        val canceled = CountDownLatch(1)
        val release = CountDownLatch(1)
        val closed = CountDownLatch(1)
        val streamOpens = AtomicInteger()
        val file = folder.newFile().apply { writeBytes(signedZip("1.0.0", listOf("ui.slot.render"))) }
        choose(context.documents.register("late-open") { signal ->
            signal.setOnCancelListener { canceled.countDown() }
            entered.countDown()
            // 这个提供者收到取消后依然返回合成签名包的描述符。
            check(release.await(20, TimeUnit.SECONDS))
            object : AssetFileDescriptor(
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY), 0, AssetFileDescriptor.UNKNOWN_LENGTH
            ) {
                override fun createInputStream(): FileInputStream {
                    streamOpens.incrementAndGet()
                    return super.createInputStream()
                }

                override fun close() {
                    super.close()
                    closed.countDown()
                }
            }
        })
        try {
            compose.waitUntil(10_000) { entered.count == 0L }
            val target = switchToOtherSchool()
            compose.waitUntil(10_000) { canceled.count == 0L }
            release.countDown()
            compose.waitUntil(10_000) { closed.count == 0L }
            assertEquals(0, streamOpens.get())
            assertNoInstallations(target)
        } finally {
            release.countDown()
        }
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
            val target = switchToOtherSchool()
            compose.waitUntil(10_000) { closes.get() != 0 }
            assertEquals(1, closes.get())
            assertNoInstallations(target)
        } finally {
            release.countDown()
        }
    }

    private fun switchToOtherSchool(): ActiveSession {
        val school = SchoolProfile(SchoolId("plugin-import-fixture-school"), "另一所合成学校")
        val profile = runBlocking { coordinator.createOfflineProfile(school, "另一合成档案") }
        val next = CompletableFuture.supplyAsync { runBlocking { coordinator.switchProfile(profile.id) } }
        compose.waitUntil(10_000) {
            ShadowLooper.shadowMainLooper().idle()
            next.isDone
        }
        return next.join().also { current ->
            assertEquals(profile.id, current.profileId)
            assertEquals(school.id.value, current.repository.schoolId)
        }
    }

    private fun assertNoInstallations(target: ActiveSession) {
        assertTrue(installer.snapshot().isEmpty())
        assertEquals(0L, installer.revision.value)
        val targetInstaller = ExtensionPluginRuntimeRegistry.installerForContext(context, target.profileId)
        assertTrue(targetInstaller.snapshot().isEmpty())
        assertEquals(0L, targetInstaller.revision.value)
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

    private fun document(name: String, open: () -> InputStream): Uri = context.documents.register(name) {
        val source = open()
        val file = folder.newFile()
        object : AssetFileDescriptor(
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY), 0, AssetFileDescriptor.UNKNOWN_LENGTH
        ) {
            override fun createInputStream(): FileInputStream {
                val descriptor = this
                return object : FileInputStream(file) {
                    override fun read(bytes: ByteArray, offset: Int, length: Int): Int = source.read(bytes, offset, length)

                    override fun close() {
                        try {
                            super.close()
                        } finally {
                            descriptor.close()
                        }
                    }
                }
            }

            override fun close() {
                try {
                    source.close()
                } finally {
                    super.close()
                }
            }
        }
    }

    private fun installationPermissions(): Set<String> =
        checkNotNull(installer.installation(schoolId, PLUGIN)).grantedPermissions.toSet()

    private fun signedZip(
        version: String,
        permissions: List<String>,
        publisher: String = PUBLISHER,
        signingPair: KeyPair = keyPair
    ): ByteArray {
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
            initSign(signingPair.private)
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

    class FixtureApplication : Application() {
        val documents = FixtureDocuments()
        private val fixtureResolver by lazy { ContentResolver.wrap(documents) }

        override fun getContentResolver(): ContentResolver = fixtureResolver
    }

    class FixtureDocuments : ContentProvider() {
        private val openers = ConcurrentHashMap<Uri, (CancellationSignal) -> AssetFileDescriptor>()

        fun register(name: String, open: (CancellationSignal) -> AssetFileDescriptor): Uri =
            Uri.Builder().scheme("content").authority("plugin-import-test").appendPath(name).build().also { uri ->
                openers[uri] = open
            }

        override fun openAssetFile(uri: Uri, mode: String, signal: CancellationSignal?): AssetFileDescriptor {
            check(mode == "r")
            return openers.getValue(uri)(checkNotNull(signal))
        }

        override fun onCreate(): Boolean = true
        override fun getType(uri: Uri): String = "application/zip"
        override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor? = null
        override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException()
        override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()
        override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = throw UnsupportedOperationException()
    }

    private companion object {
        const val IMPORT_LABEL = "导入签名插件包"
        const val PLUGIN = "org.example.plugin-import-test"
        const val INDEPENDENT = "fixture-independent"
        const val PUBLISHER = "fixture-plugin-import"
    }
}
