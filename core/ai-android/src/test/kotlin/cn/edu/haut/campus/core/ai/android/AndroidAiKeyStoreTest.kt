package cn.edu.haut.campus.core.ai.android

import cn.edu.haut.campus.core.ai.AiConsentCenter
import cn.edu.haut.campus.core.ai.AiEndpoint
import cn.edu.haut.campus.core.ai.AiError
import cn.edu.haut.campus.core.ai.AiKeyAccessException
import cn.edu.haut.campus.core.ai.AiKeyStatus
import cn.edu.haut.campus.core.ai.AiMessage
import cn.edu.haut.campus.core.ai.AiMessageRole
import cn.edu.haut.campus.core.ai.AiPurpose
import cn.edu.haut.campus.core.ai.AiRequest
import cn.edu.haut.campus.core.ai.AiResult
import cn.edu.haut.campus.core.ai.AiTransport
import cn.edu.haut.campus.core.ai.AiTransportKey
import cn.edu.haut.campus.core.ai.AiTransportResponse
import cn.edu.haut.campus.core.ai.HttpsUrl
import cn.edu.haut.campus.core.ai.OpenAiCompatibleProvider
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import javax.crypto.SecretKey
import javax.crypto.spec.SecretKeySpec
import kotlin.coroutines.ContinuationInterceptor
import kotlin.coroutines.CoroutineContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AndroidAiKeyStoreTest {
    private val context = RuntimeEnvironment.getApplication()
    private val scope = SchoolAccountScope(
        schoolId = SchoolId("haut"),
        accountId = AccountId("acct-ai-test"),
        profileId = ProfileId("prof-ai-test"),
        campusId = CampusId("north")
    )
    private val otherScope = scope.copy(accountId = AccountId("acct-other"), profileId = ProfileId("prof-other"))
    private val otherProfileScope = scope.copy(profileId = ProfileId("prof-other-only"))
    private val endpoint = AiEndpoint(HttpsUrl("https://provider.example/v1"), "chat-vision-test", supportsVision = true)

    @Test
    fun storeUsesNoBackupPartitionEncryptsKeyAndNeverExposesPlaintextOnDisk() = runTest {
        val store = AndroidAiKeyStore(context, rootDir = testRoot("plain"), keys = fakeKeys)
        val canary = keyCanary()
        store.put(scope, endpoint, canary.toCharArray())

        assertTrue(store.rootDir.canonicalPath.startsWith(context.noBackupFilesDir.canonicalPath))
        assertEquals(AiKeyStatus.CONFIGURED, store.status(scope).first())
        assertEquals(AiKeyStatus.NONE, store.status(otherScope).first())
        val allBytes = store.rootDir.walkTopDown().filter { it.isFile }.flatMap { it.readBytes().toList() }.toList().toByteArray()
        assertFalse(allBytes.containsText(canary))
        assertFalse(allBytes.containsText(endpoint.baseUrl.withoutTrailingSlash))

        store.setEnabled(scope, true)
        val settings = store.settings(scope)
        assertEquals(endpoint, settings.endpoint)
        assertEquals(AiKeyStatus.CONFIGURED, settings.keyStatus)
        assertTrue(settings.enabled)

        store.wipeAll(scope)
    }

    @Test
    fun trailingSlashEndpointIsCanonicalizedBeforeEncryptedRoundTrip() = runTest {
        val store = AndroidAiKeyStore(context, rootDir = testRoot("trailing-slash"), keys = fakeKeys)
        val trailing = endpoint.copy(baseUrl = HttpsUrl("https://provider.example/v1/"))
        val canonical = endpoint.copy(baseUrl = HttpsUrl("https://provider.example/v1"))

        store.put(scope, trailing, keyCanary().toCharArray())

        assertEquals(canonical, store.settings(scope).endpoint)
        val loadedEndpoint = store.withKeyMaterial(scope) { storedEndpoint, _, _ -> storedEndpoint }
        assertEquals(canonical, loadedEndpoint)
        store.wipeAll(scope)
    }

    @Test
    fun profilePartitionsStayIsolatedAndWipingOneLeavesTheOtherConfigured() = runTest {
        val store = AndroidAiKeyStore(context, rootDir = testRoot("profile-isolation"), keys = fakeKeys)
        val otherEndpoint = endpoint.copy(model = "chat-other-profile")
        store.put(scope, endpoint, keyCanary().toCharArray())
        store.setEnabled(scope, true)

        assertEquals(AiKeyStatus.CONFIGURED, store.status(scope).first())
        assertEquals(AiKeyStatus.NONE, store.status(otherProfileScope).first())
        assertFalse(store.settings(otherProfileScope).enabled)
        assertThrows(AiKeyAccessException::class.java) {
            kotlinx.coroutines.runBlocking {
                store.withKeyMaterial(otherProfileScope) { _, _, _ -> Unit }
            }
        }

        store.put(otherProfileScope, otherEndpoint, "android-test-key-canary-other".toCharArray())
        store.setEnabled(otherProfileScope, true)
        assertEquals(endpoint, store.settings(scope).endpoint)
        assertEquals(otherEndpoint, store.settings(otherProfileScope).endpoint)

        store.wipeAll(scope)
        assertEquals(AiKeyStatus.NONE, store.status(scope).first())
        assertFalse(store.settings(scope).enabled)
        assertEquals(AiKeyStatus.CONFIGURED, store.status(otherProfileScope).first())
        assertEquals(otherEndpoint, store.settings(otherProfileScope).endpoint)
        assertTrue(store.settings(otherProfileScope).enabled)

        store.wipeAll(otherProfileScope)
        assertEquals(AiKeyStatus.NONE, store.status(otherProfileScope).first())
        assertTrue("擦除后安全存储文件必须为 0", store.rootDir.listFiles()?.isEmpty() != false)
    }

    @Test
    fun ciphertextCopiedIntoAnotherProfileCannotBeReplayed() = runTest {
        val store = AndroidAiKeyStore(context, rootDir = testRoot("copy-isolation"), keys = fakeKeys)
        store.put(scope, endpoint, keyCanary().toCharArray())
        store.put(otherProfileScope, endpoint.copy(model = "chat-other"), "android-test-key-canary-other".toCharArray())
        val sourceVault = File(store.rootDir, AiByokStorageFormat.scopeStorageKey(scope) + ".vault")
        val targetVault = File(store.rootDir, AiByokStorageFormat.scopeStorageKey(otherProfileScope) + ".vault")
        assertTrue(sourceVault.isFile)
        assertTrue(targetVault.isFile)

        targetVault.writeBytes(sourceVault.readBytes())

        assertEquals("跨 Profile 重放密文必须失败关闭", AiKeyStatus.INVALID, store.status(otherProfileScope).first())
        assertThrows(AiKeyAccessException::class.java) {
            kotlinx.coroutines.runBlocking {
                store.withKeyMaterial(otherProfileScope) { _, _, _ -> Unit }
            }
        }
        assertEquals("原 Profile 不受重放影响", AiKeyStatus.CONFIGURED, store.status(scope).first())
        store.wipeAll(scope)
        store.wipeAll(otherProfileScope)
    }

    @Test
    fun keyMaterialExistsOnlyInsideCallbackAndArrayIsWipedAfterwards() = runTest {
        val store = AndroidAiKeyStore(context, rootDir = testRoot("wipe"), keys = fakeKeys)
        val canary = keyCanary().toCharArray()
        store.put(scope, endpoint, canary)
        val callerDispatcher = currentCoroutineContext()[ContinuationInterceptor]
        var exposed: CharArray? = null

        val endpointInside = store.withKeyMaterial(scope) { loadedEndpoint, key, _ ->
            exposed = key
            assertSame(callerDispatcher, currentCoroutineContext()[ContinuationInterceptor])
            yield()
            assertSame(callerDispatcher, currentCoroutineContext()[ContinuationInterceptor])
            assertTrue(canary.contentEquals(key))
            loadedEndpoint
        }

        assertEquals(endpoint, endpointInside)
        assertTrue(checkNotNull(exposed).all { it == '\u0000' })
        store.wipeAll(scope)
    }

    @Test
    fun promptCancellationBeforeCallerResumesClearsEveryAcquiredCopy(): Unit = runBlocking {
        repeat(3) {
            PausedCallerDispatcher().use { caller ->
                val synthetic = charArrayOf('甲', '乙', '丙')
                val request = async<Unit>(caller, start = CoroutineStart.UNDISPATCHED) {
                    AndroidAiKeyStore.KeyMaterial.use(
                        load = { AndroidAiKeyStore.KeyMaterial(endpoint, synthetic, 7L) },
                        block = { error("取消后不得执行密钥消费回调") }
                    )
                }
                // 使用 IO 返回任务进入调用方队列作为屏障，确保已经分配副本且尚未恢复调用方。
                val resumeCaller = caller.awaitReturn()
                val revoke = CancellationException("撤回合成请求")
                try {
                    assertFalse(request.isCompleted)
                    assertTrue(synthetic.any { it != '\u0000' })
                    request.cancel(revoke)
                    request.cancel(CancellationException("重复取消"))
                    request.cancel()
                } finally {
                    resumeCaller.run()
                }
                val cancellation = withTimeout(5_000) { runCatching { request.await() }.exceptionOrNull() }
                assertTrue(cancellation is CancellationException)
                assertEquals(revoke.message, cancellation?.message)
                assertTrue(synthetic.all { it == '\u0000' })
            }
        }
    }

    @Test
    fun clearAndReplacementAloneRevokeTheCopyBeforeCallerResumes(): Unit = runBlocking {
        for (change in ConfigurationChange.entries) {
            val transport = PausedTransport()
            val fixture = pendingSend("resume-$change", transport)
            PausedCallerDispatcher().use { caller ->
                val request = async(caller, start = CoroutineStart.UNDISPATCHED) { fixture.send() }
                caller.awaitReturn().run() // 设置读取完成，接下来开始解密。
                val resumeKey = caller.awaitReturn()
                val copy = try {
                    val held = withTimeout(5_000) { fixture.material.await() }
                    assertFalse(request.isCompleted)
                    assertTrue(held.any { it != '\u0000' })
                    changeConfiguration(fixture.writer, change)
                    assertFalse(request.isCancelled)
                    held
                } finally {
                    resumeKey.run()
                }
                assertRevoked(withTimeout(5_000) { request.await() }, copy)
                assertFalse(transport.ready.isCompleted)
                assertEquals(0, transport.calls)
            }
            fixture.writer.clear(scope)
        }
    }

    @Test
    fun clearAndReplacementAloneRevokeTheCopyAtTransportHandoff(): Unit = runBlocking {
        for (change in ConfigurationChange.entries) {
            val transport = PausedTransport(pauseBeforeHandoff = true)
            val fixture = pendingSend("handoff-$change", transport)
            val request = async { fixture.send() }
            try {
                withTimeout(5_000) { transport.ready.await() }
                assertTrue(withTimeout(5_000) { fixture.material.await() }.any { it != '\u0000' })
                changeConfiguration(fixture.writer, change)
                assertFalse(request.isCancelled)
            } finally {
                transport.resumeHandoff.complete(Unit)
            }

            assertRevoked(withTimeout(5_000) { request.await() }, fixture.material.await())
            assertEquals(0, transport.calls)
            fixture.writer.clear(scope)
        }
    }

    @Test
    fun clearWhileTransportIsSuspendedDoesNotWaitForItAndDiscardsLateResponse(): Unit = runBlocking {
        val started = CompletableDeferred<Unit>()
        val finish = CompletableDeferred<Unit>()
        var calls = 0
        val fixture = pendingSend("response", object : AiTransport {
            override suspend fun postJson(url: String, bearerKey: CharArray, body: String): AiTransportResponse {
                calls += 1
                started.complete(Unit)
                finish.await()
                return fakeResponse()
            }
        })
        val request = async { fixture.send() }
        try {
            withTimeout(5_000) { started.await() }
            withTimeout(5_000) { fixture.writer.clear(scope) }
            assertFalse(request.isCompleted)
        } finally {
            finish.complete(Unit)
        }

        assertRevoked(withTimeout(5_000) { request.await() }, fixture.material.await())
        assertEquals(1, calls)
    }

    @Test
    fun clearingAnotherProfileDoesNotRevokeThisProfilesHandoff(): Unit = runBlocking {
        val transport = PausedTransport(pauseBeforeHandoff = true)
        val fixture = pendingSend("other-profile-handoff", transport)
        fixture.writer.put(otherProfileScope, endpoint, charArrayOf('甲', '乙'))
        val request = async { fixture.send() }
        try {
            withTimeout(5_000) { transport.ready.await() }
            withTimeout(5_000) { fixture.writer.clear(otherProfileScope) }
        } finally {
            transport.resumeHandoff.complete(Unit)
        }

        assertTrue(withTimeout(5_000) { request.await() } is AiResult.Success)
        assertEquals(1, transport.calls)
        assertTrue(fixture.material.await().all { it == '\u0000' })
        fixture.writer.clear(scope)
    }

    @Test
    fun cancellationDuringSuspendedCallbackClearsTheSameCopy() = runTest {
        val store = AndroidAiKeyStore(context, rootDir = testRoot("cancel-active-borrow"), keys = fakeKeys)
        store.put(scope, endpoint, keyCanary().toCharArray())
        val entered = CompletableDeferred<CharArray>()
        val request = async<Unit> {
            store.withKeyMaterial(scope) { _, material, _ ->
                entered.complete(material)
                awaitCancellation()
            }
        }

        val exposed = entered.await()
        assertTrue(exposed.any { it != '\u0000' })
        request.cancelAndJoin()
        assertTrue(request.isCancelled)
        assertTrue(exposed.all { it == '\u0000' })
        store.wipeAll(scope)
    }

    @Test
    fun throwingFromCallbackClearsTheSameCopyAndPropagatesFailure() = runTest {
        val store = AndroidAiKeyStore(context, rootDir = testRoot("failed-borrow"), keys = fakeKeys)
        store.put(scope, endpoint, keyCanary().toCharArray())
        val expected = IllegalStateException("合成消费失败")
        var exposed: CharArray? = null

        val result = runCatching {
            store.withKeyMaterial<Unit>(scope) { _, material, _ ->
                exposed = material
                throw expected
            }
        }

        assertSame(expected, result.exceptionOrNull())
        assertTrue(checkNotNull(exposed).all { it == '\u0000' })
        store.wipeAll(scope)
    }

    @Test
    fun corruptEnvelopeBecomesInvalidAndDoesNotThrowOrLeakMaterial() = runTest {
        val store = AndroidAiKeyStore(context, rootDir = testRoot("corrupt"), keys = fakeKeys)
        store.put(scope, endpoint, keyCanary().toCharArray())
        val vault = store.rootDir.listFiles()?.single { it.name.endsWith(".vault") }
        assertNotEquals(null, vault)
        vault?.writeBytes(byteArrayOf(1, 2, 3, 4))

        assertEquals(AiKeyStatus.INVALID, store.status(scope).first())
        assertEquals(AiKeyStatus.INVALID, store.settings(scope).keyStatus)
        assertThrows(AiKeyAccessException::class.java) {
            kotlinx.coroutines.runBlocking {
                store.withKeyMaterial(scope) { _, _, _ -> Unit }
            }
        }
        store.wipeAll(scope)
    }

    @Test
    fun wipeStillDeletesFilesWhenKeyStoreDeleteFailsAndThenReportsFailure() = runTest {
        val failingKeys = DeleteFailingAiAesKeyProvider()
        val store = AndroidAiKeyStore(context, rootDir = testRoot("best-effort-clear"), keys = failingKeys)
        store.put(scope, endpoint, keyCanary().toCharArray())
        store.setEnabled(scope, true)
        failingKeys.failDelete = true

        assertThrows(IllegalStateException::class.java) {
            kotlinx.coroutines.runBlocking { store.wipeAll(scope) }
        }

        assertTrue("KeyStore 删除失败时仍必须尝试删除密文和 enabled 标记", store.rootDir.listFiles()?.isEmpty() != false)
        assertEquals(AiKeyStatus.NONE, store.status(scope).first())
        failingKeys.failDelete = false
        store.wipeAll(scope)
    }

    @Test
    fun overwritingKeyThroughServiceRejectsPreviouslyIssuedConsent() = runTest {
        val store = AndroidAiKeyStore(context, rootDir = testRoot("service-key-rotation"), keys = fakeKeys)
        val consentCenter = AiConsentCenter()
        val transport = object : AiTransport {
            var calls = 0
            override suspend fun postJson(url: String, bearerKey: CharArray, body: String): AiTransportResponse {
                calls += 1
                return AiTransportResponse(200, """{"choices":[{"message":{"content":"ok"}}]}""")
            }
        }
        val service = AiAndroidService(
            store,
            consentCenter,
            OpenAiCompatibleProvider(
                settingsAccess = store,
                keyMaterialAccess = store,
                consentCenter = consentCenter,
                transport = transport
            )
        )
        service.saveEndpointAndKey(scope, endpoint, keyCanary().toCharArray())
        service.setEnabled(scope, true)
        val request = AiRequest(
            purpose = AiPurpose.INBOX_PARSE,
            messages = listOf(AiMessage(AiMessageRole.USER, "请总结这条通知")),
            attachments = emptyList(),
            maxTokens = 32
        )
        val preview = service.preview(scope, request)
        assertEquals(endpoint, service.settingsAccess().settings(scope).endpoint)
        assertEquals(preview.outboundMessages, service.providerPort().preview(scope, request).outboundMessages)
        val token = service.issueConsent(scope, endpoint, preview)

        service.saveEndpointAndKey(scope, endpoint, "rotated-android-test-key".toCharArray())
        val result = service.send(scope, request, token)

        assertTrue(result is AiResult.Failure)
        assertEquals("同 endpoint 换 Key 后旧 consent 必须失效", AiError.CONSENT_MISMATCH, (result as AiResult.Failure).error)
        assertEquals(0, transport.calls)
        service.clear(scope)
    }

    @Test
    fun overwritingKeyThroughAnotherStoreInstanceRejectsConsentWithoutServiceClear() = runTest {
        val root = testRoot("cross-instance-key-rotation")
        val store = AndroidAiKeyStore(context, rootDir = root, keys = fakeKeys)
        val rotatingStore = AndroidAiKeyStore(context, rootDir = root, keys = fakeKeys)
        val consentCenter = AiConsentCenter()
        val transport = object : AiTransport {
            var calls = 0
            override suspend fun postJson(url: String, bearerKey: CharArray, body: String): AiTransportResponse {
                calls += 1
                return AiTransportResponse(200, """{"choices":[{"message":{"content":"ok"}}]}""")
            }
        }
        val service = AiAndroidService(
            store,
            consentCenter,
            OpenAiCompatibleProvider(
                settingsAccess = store,
                keyMaterialAccess = store,
                consentCenter = consentCenter,
                transport = transport
            )
        )
        service.saveEndpointAndKey(scope, endpoint, keyCanary().toCharArray())
        service.setEnabled(scope, true)
        val request = AiRequest(
            purpose = AiPurpose.INBOX_PARSE,
            messages = listOf(AiMessage(AiMessageRole.USER, "请总结这条通知")),
            attachments = emptyList(),
            maxTokens = 32
        )
        val preview = service.preview(scope, request)
        val token = service.issueConsent(scope, endpoint, preview)

        rotatingStore.put(scope, endpoint, "rotated-cross-instance-key".toCharArray())
        val result = service.send(scope, request, token)

        assertTrue(result is AiResult.Failure)
        assertEquals("跨实例同 endpoint 换 Key 后旧 consent 必须失效", AiError.CONSENT_MISMATCH, (result as AiResult.Failure).error)
        assertEquals(0, transport.calls)
        service.clear(scope)
    }

    @Test
    fun crossInstancePutAndWipeAreSerializedByProfileLock() = runBlocking {
        val blockingKeys = BlockingAiAesKeyProvider()
        val root = testRoot("cross-instance-wipe")
        val writer = AndroidAiKeyStore(context, rootDir = root, keys = blockingKeys)
        val wiper = AndroidAiKeyStore(context, rootDir = root, keys = blockingKeys)

        val putJob = async(Dispatchers.IO) {
            writer.put(scope, endpoint, keyCanary().toCharArray())
        }
        assertTrue("写入必须先进入受控 key provider", blockingKeys.enteredCreate.await(2, TimeUnit.SECONDS))
        val wipeJob = async(Dispatchers.IO) {
            wiper.wipeAll(scope)
        }
        delay(250)

        assertFalse("另一个 store 实例的 wipe 必须等待进行中的 put", wipeJob.isCompleted)
        blockingKeys.releaseCreate.countDown()
        putJob.await()
        wipeJob.await()

        assertEquals(AiKeyStatus.NONE, writer.status(scope).first())
        assertTrue("串行化后擦除结束不得再由 put 重写密文", root.listFiles()?.isEmpty() != false)
    }

    @Test
    fun wipeDeletesCiphertextEnabledFlagAndProfileKeyMaterial() = runTest {
        val store = AndroidAiKeyStore(context, rootDir = testRoot("clear"), keys = fakeKeys)
        store.put(scope, endpoint, keyCanary().toCharArray())
        store.setEnabled(scope, true)
        assertTrue(store.rootDir.listFiles()?.isNotEmpty() == true)

        store.wipeAll(scope)

        assertEquals(AiKeyStatus.NONE, store.status(scope).first())
        assertFalse(store.settings(scope).enabled)
        assertTrue(store.rootDir.listFiles()?.isEmpty() != false)
    }

    private val fakeKeys = FakeAiAesKeyProvider()

    private enum class ConfigurationChange { CLEAR, REPLACE }

    private suspend fun changeConfiguration(store: AndroidAiKeyStore, change: ConfigurationChange) {
        withTimeout(5_000) {
            when (change) {
                ConfigurationChange.CLEAR -> store.clear(scope)
                ConfigurationChange.REPLACE -> store.put(scope, endpoint, charArrayOf('新', '配', '置'))
            }
        }
    }

    private fun assertRevoked(result: AiResult, copy: CharArray) {
        assertEquals(AiError.CONSENT_MISMATCH, (result as AiResult.Failure).error)
        assertTrue(copy.all { it == '\u0000' })
    }

    private suspend fun pendingSend(name: String, transport: AiTransport): PendingSend {
        val root = testRoot(name)
        val observed = CompletableDeferred<CharArray>()
        val reader = AndroidAiKeyStore(context, root, fakeKeys, allocateKeyChars = { size ->
            CharArray(size).also { observed.complete(it) }
        })
        val writer = AndroidAiKeyStore(context, root, fakeKeys)
        writer.put(scope, endpoint, keyCanary().toCharArray())
        writer.setEnabled(scope, true)
        val consent = AiConsentCenter()
        val provider = OpenAiCompatibleProvider(reader, reader, consent, transport = transport)
        val request = AiRequest(
            purpose = AiPurpose.INBOX_PARSE,
            messages = listOf(AiMessage(AiMessageRole.USER, "合成通知")),
            attachments = emptyList(),
            maxTokens = 32
        )
        val preview = provider.preview(scope, request)
        val token = consent.issue(scope, endpoint, preview)
        return PendingSend(writer, observed) { provider.send(scope, request, token) }
    }

    private class PendingSend(
        val writer: AndroidAiKeyStore,
        val material: CompletableDeferred<CharArray>,
        val send: suspend () -> AiResult
    )

    private class PausedTransport(private val pauseBeforeHandoff: Boolean = false) : AiTransport {
        val ready = CompletableDeferred<Unit>()
        val resumeHandoff = CompletableDeferred<Unit>()
        var calls = 0
            private set

        override suspend fun postAuthorizedJson(url: String, body: String, key: AiTransportKey): AiTransportResponse {
            ready.complete(Unit)
            if (pauseBeforeHandoff) resumeHandoff.await()
            key.handoff { calls += 1 }
            return fakeResponse()
        }

        override suspend fun postJson(url: String, bearerKey: CharArray, body: String): AiTransportResponse =
            error("合成传输必须先从持有者领用")
    }

    private companion object {
        fun fakeResponse() = AiTransportResponse(200, """{"choices":[{"message":{"content":"合成响应"}}]}""")
    }

    private class PausedCallerDispatcher : CoroutineDispatcher(), AutoCloseable {
        private val returns = Channel<Runnable>(Channel.UNLIMITED)

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            if (returns.trySend(block).isFailure) Dispatchers.Default.dispatch(context, block)
        }

        suspend fun awaitReturn(): Runnable = withTimeout(5_000) { returns.receive() }

        override fun close() {
            returns.close()
            while (true) {
                val task = returns.tryReceive().getOrNull() ?: return
                task.run()
            }
        }
    }

    private class BlockingAiAesKeyProvider : AiAesKeyProvider {
        private val delegate = FakeAiAesKeyProvider()
        val enteredCreate = CountDownLatch(1)
        val releaseCreate = CountDownLatch(1)
        private var shouldBlock = true

        override fun existing(scope: SchoolAccountScope): SecretKey? = delegate.existing(scope)

        override fun getOrCreate(scope: SchoolAccountScope): SecretKey {
            if (shouldBlock) {
                shouldBlock = false
                enteredCreate.countDown()
                check(releaseCreate.await(5, TimeUnit.SECONDS)) { "测试门闩超时" }
            }
            return delegate.getOrCreate(scope)
        }

        override fun delete(scope: SchoolAccountScope) = delegate.delete(scope)
    }

    private class DeleteFailingAiAesKeyProvider : AiAesKeyProvider {
        private val delegate = FakeAiAesKeyProvider()
        var failDelete = false

        override fun existing(scope: SchoolAccountScope): SecretKey? = delegate.existing(scope)
        override fun getOrCreate(scope: SchoolAccountScope): SecretKey = delegate.getOrCreate(scope)
        override fun delete(scope: SchoolAccountScope) {
            if (failDelete) throw IllegalStateException("synthetic keystore delete failure")
            delegate.delete(scope)
        }
    }

    private class FakeAiAesKeyProvider : AiAesKeyProvider {
        private val keys = mutableMapOf<String, SecretKey>()

        override fun existing(scope: SchoolAccountScope): SecretKey? = keys[storageKey(scope)]

        override fun getOrCreate(scope: SchoolAccountScope): SecretKey = keys.getOrPut(storageKey(scope)) {
            // 测试专用软件 AES key 只留在进程内；生产实现仍由 AndroidKeyStore 生成非导出 key。
            SecretKeySpec(ByteArray(32) { index -> (index * 17 + 11).toByte() }, "AES")
        }

        override fun delete(scope: SchoolAccountScope) {
            keys.remove(storageKey(scope))
        }

        private fun storageKey(scope: SchoolAccountScope): String = AiByokStorageFormat.scopeStorageKey(scope)
    }

    private fun testRoot(name: String): File {
        val root = java.io.File(context.noBackupFilesDir, "ai_byok_test_" + name)
        root.deleteRecursively()
        return root
    }

    private fun keyCanary(): String = listOf("android", "test", "key", "canary").joinToString("-")

    private fun ByteArray.containsText(text: String): Boolean {
        val needle = text.toByteArray(Charsets.UTF_8)
        if (needle.isEmpty() || size < needle.size) return false
        for (index in 0..size - needle.size) {
            var same = true
            for (offset in needle.indices) {
                if (this[index + offset] != needle[offset]) {
                    same = false
                    break
                }
            }
            if (same) return true
        }
        return false
    }
}
