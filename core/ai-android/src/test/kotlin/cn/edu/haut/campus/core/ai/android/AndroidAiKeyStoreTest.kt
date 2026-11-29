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
import cn.edu.haut.campus.core.ai.AiTransportCall
import cn.edu.haut.campus.core.ai.AiTransportKey
import cn.edu.haut.campus.core.ai.AiTransportResponse
import cn.edu.haut.campus.core.ai.HttpsUrl
import cn.edu.haut.campus.core.ai.OpenAiCompatibleProvider
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.yield
import java.io.File
import java.io.IOException
import java.net.InetAddress
import java.net.Proxy
import java.net.UnknownHostException
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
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
import okhttp3.Call
import okhttp3.Authenticator
import okhttp3.Callback
import okhttp3.Dispatcher
import okhttp3.Dns
import okhttp3.EventListener
import okhttp3.MediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.BufferedSource
import okio.Timeout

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
                val loading = CompletableDeferred<Unit>()
                val releaseLoad = CompletableDeferred<Unit>()
                val request = async<Unit>(caller, start = CoroutineStart.UNDISPATCHED) {
                    AndroidAiKeyStore.KeyMaterial.use(
                        load = {
                            loading.complete(Unit)
                            releaseLoad.await()
                            AndroidAiKeyStore.KeyMaterial(endpoint, synthetic, 7L)
                        },
                        block = { error("取消后不得执行密钥消费回调") }
                    )
                }
                val resumeCaller = try {
                    withTimeout(5_000) { loading.await() }
                    // 调用方已挂起，才允许 IO 完成并向暂停的调度器提交回切任务。
                    releaseLoad.complete(Unit)
                    caller.awaitReturn()
                } finally {
                    releaseLoad.complete(Unit)
                }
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
            val calls = SyntheticCalls()
            val reads = PausedReads(fakeKeys)
            val fixture = pendingSend("resume-$change", OkHttpAiTransport(calls), readerKeys = reads)
            PausedCallerDispatcher().use { caller ->
                val request = startPausedRequest(fixture, caller, reads)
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
                assertFalse(calls.prepared.isCompleted)
                assertEquals(0, calls.submissions.get())
            }
            fixture.writer.clear(scope)
        }
    }

    @Test
    fun clearAndReplacementAloneBlockPreparedCallsBeforeClientEnqueue(): Unit = runBlocking {
        for (change in ConfigurationChange.entries) {
            val calls = SyntheticCalls(pauseBeforeEnqueue = true)
            val fixture = pendingSend("enqueue-$change", OkHttpAiTransport(calls))
            val request = async(Dispatchers.Default) { fixture.send() }
            val call: SyntheticCall
            try {
                call = withTimeout(5_000) { calls.prepared.await() }
                assertFalse(call.isExecuted())
                assertTrue(withTimeout(5_000) { fixture.material.await() }.any { it != '\u0000' })
                changeConfiguration(fixture.writer, change)
                assertFalse(request.isCancelled)
            } finally {
                calls.resumePreparation.countDown()
            }

            assertRevoked(withTimeout(5_000) { request.await() }, fixture.material.await())
            assertFalse(call.isExecuted())
            assertTrue(call.isCanceled())
            assertEquals(0, calls.submissions.get())
            fixture.writer.clear(scope)
        }
    }

    @Test
    fun clearCancelsSubmittedCallWithoutWaitingAndDiscardsLateResponse(): Unit = runBlocking {
        val calls = SyntheticCalls(answerOnEnqueue = false)
        val fixture = pendingSend("response", OkHttpAiTransport(calls))
        val request = async { fixture.send() }
        val call = withTimeout(5_000) { calls.enqueued.await() }
        assertFalse(request.isCompleted)

        withTimeout(5_000) { fixture.writer.clear(scope) }

        assertRevoked(withTimeout(5_000) { request.await() }, fixture.material.await())
        assertTrue(call.isCanceled())
        assertEquals(1, calls.submissions.get())
        call.respond()
        assertRevoked(request.await(), fixture.material.await())
    }

    @Test
    fun clearCancelsARealQueuedClientCallBeforeAnyDnsLookup(): Unit = runBlocking {
        assertQueuedCallDoesNotReachDns(cancelCaller = false)
    }

    @Test
    fun cancellingOnlyThePausedCallerCancelsQueuedClientBeforeDispatch(): Unit = runBlocking {
        assertQueuedCallDoesNotReachDns(cancelCaller = true)
    }

    private suspend fun CoroutineScope.assertQueuedCallDoesNotReachDns(cancelCaller: Boolean) {
        val release = CountDownLatch(1)
        val executor = Executors.newSingleThreadExecutor()
        val submitted = CompletableDeferred<Call>()
        val finished = CompletableDeferred<Unit>()
        val dnsLookups = AtomicInteger()
        try {
            executor.execute { release.await(10, TimeUnit.SECONDS) }
            val client = OkHttpClient.Builder()
                .dispatcher(Dispatcher(executor))
                .proxy(Proxy.NO_PROXY)
                .dns(object : Dns {
                    override fun lookup(hostname: String): List<InetAddress> {
                        dnsLookups.incrementAndGet()
                        throw UnknownHostException("合成回归禁止解析")
                    }
                })
                .eventListener(object : EventListener() {
                    override fun callStart(call: Call) {
                        submitted.complete(call)
                    }

                    override fun callFailed(call: Call, ioe: IOException) {
                        finished.complete(Unit)
                    }
                })
                .build()
            val reads = PausedReads(fakeKeys)
            val fixture = pendingSend("queued-client", OkHttpAiTransport(client), readerKeys = reads)
            PausedCallerDispatcher().use { caller ->
                val request = startPausedRequest(fixture, caller, reads)
                caller.awaitReturn().run()
                val call = withTimeout(5_000) { submitted.await() }

                if (cancelCaller) request.cancel()
                else withTimeout(5_000) { fixture.writer.clear(scope) }

                assertTrue(call.isCanceled())
                assertFalse(request.isCompleted)
                release.countDown()
                withTimeout(5_000) { finished.await() }
                assertEquals(0, dnsLookups.get())
                caller.awaitReturn().run()
                if (cancelCaller) {
                    withTimeout(5_000) { request.join() }
                    assertTrue(request.isCancelled)
                    assertTrue(fixture.material.await().all { it == '\u0000' })
                    fixture.writer.clear(scope)
                } else {
                    assertRevoked(withTimeout(5_000) { request.await() }, fixture.material.await())
                }
            }
        } finally {
            release.countDown()
            executor.shutdownNow()
        }
    }

    @Test
    fun revocationWaitsForCallerCancellationToFinishCancellingTheRealCall(): Unit = runBlocking {
        for (change in ConfigurationChange.entries) {
            val calls = SyntheticCalls(answerOnEnqueue = false, pauseCancellation = true)
            val observeWrite = AtomicBoolean()
            val mutationReached = CompletableDeferred<Unit>()
            val writerKeys = object : AiAesKeyProvider by fakeKeys {
                override fun existing(scope: SchoolAccountScope): SecretKey? =
                    fakeKeys.existing(scope).also { if (observeWrite.get()) mutationReached.complete(Unit) }

                override fun delete(scope: SchoolAccountScope) {
                    fakeKeys.delete(scope)
                    if (observeWrite.get()) mutationReached.complete(Unit)
                }
            }
            val reads = PausedReads(fakeKeys)
            val fixture = pendingSend("cancel-and-$change", OkHttpAiTransport(calls), writerKeys, reads)
            PausedCallerDispatcher().use { caller ->
                val request = startPausedRequest(fixture, caller, reads)
                caller.awaitReturn().run()
                val call = withTimeout(5_000) { calls.enqueued.await() }
                val cancelling = async(Dispatchers.Default) { request.cancel() }
                val revoking = try {
                    withTimeout(5_000) { calls.cancellationEntered.await() }
                    observeWrite.set(true)
                    val mutation = async { changeConfiguration(fixture.writer, change) }
                    withTimeout(5_000) { mutationReached.await() }
                    assertFalse(call.isCanceled())
                    assertEquals(null, withTimeoutOrNull(300) { mutation.await(); true })
                    mutation
                } finally {
                    calls.finishCancellation.countDown()
                }

                withTimeout(5_000) { cancelling.await(); revoking.await() }
                caller.awaitReturn().run()
                withTimeout(5_000) { request.join() }
                assertTrue(request.isCancelled)
                assertEquals(1, call.cancellationCount)
                assertTrue(fixture.material.await().all { it == '\u0000' })
            }
            fixture.writer.clear(scope)
        }
    }

    @Test
    fun responseConversionExceptionCompletesTheRequestAndWipesItsCopy(): Unit = runBlocking {
        val calls = SyntheticCalls(answerOnEnqueue = false)
        val fixture = pendingSend("response-conversion", OkHttpAiTransport(calls))
        val request = async { fixture.send() }
        val call = withTimeout(5_000) { calls.enqueued.await() }
        call.respond(body = object : ResponseBody() {
            override fun contentType(): MediaType? = null
            override fun contentLength(): Long = -1L
            override fun source(): BufferedSource = error("合成响应转换异常")
        })

        val failure = withTimeout(5_000) { request.await() } as AiResult.Failure

        assertEquals(AiError.INVALID_RESPONSE, failure.error)
        assertEquals("AI 响应转换失败", failure.detail)
        assertTrue(fixture.material.await().all { it == '\u0000' })
        fixture.writer.clear(scope)
    }

    @Test
    fun validHttpErrorsKeepTheirStatusMapping(): Unit = runBlocking {
        for ((status, expected) in listOf(401 to AiError.AUTH_REJECTED, 429 to AiError.RATE_LIMITED)) {
            val calls = SyntheticCalls(answerOnEnqueue = false)
            val fixture = pendingSend("http-error-$status", OkHttpAiTransport(calls))
            val request = async { fixture.send() }
            withTimeout(5_000) { calls.enqueued.await() }.respond(code = status)
            assertEquals(expected, (withTimeout(5_000) { request.await() } as AiResult.Failure).error)
            assertTrue(fixture.material.await().all { it == '\u0000' })
            fixture.writer.clear(scope)
        }
    }

    @Test
    fun oneConsentCanSubmitOnlyOneNonReplayablePost(): Unit = runBlocking {
        val client = OkHttpAiTransport.newClient()
        assertFalse(client.retryOnConnectionFailure)
        assertFalse(client.followRedirects)
        assertFalse(client.followSslRedirects)
        assertSame(Authenticator.NONE, client.authenticator)
        assertSame(Authenticator.NONE, client.proxyAuthenticator)

        val calls = SyntheticCalls(answerOnEnqueue = false)
        val fixture = pendingSend("single-post", OkHttpAiTransport(calls))
        val request = async { fixture.send() }
        val call = withTimeout(5_000) { calls.enqueued.await() }
        assertEquals("POST", call.request().method)
        val body = checkNotNull(call.request().body)
        assertTrue(body.isOneShot())
        body.writeTo(Buffer())
        val replay = Buffer()
        assertThrows(IOException::class.java) { body.writeTo(replay) }
        assertEquals(0L, replay.size)
        call.respond(code = 503, retryAfter = "0")

        assertEquals(AiError.HTTP_ERROR, (withTimeout(5_000) { request.await() } as AiResult.Failure).error)
        assertEquals(AiError.CONSENT_CONSUMED, (fixture.send() as AiResult.Failure).error)
        assertEquals(1, calls.creations.get())
        assertEquals(1, calls.submissions.get())
        assertTrue(fixture.material.await().all { it == '\u0000' })
        fixture.writer.clear(scope)
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun profileSwitchRevokesRealClientSubmissionBeforeObserverCancelsTheCaller(): Unit = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        try {
            withTimeout(20_000) { assertProfileSwitchRevokesRealClientSubmission() }
        } finally {
            Dispatchers.resetMain()
        }
    }

    private suspend fun CoroutineScope.assertProfileSwitchRevokesRealClientSubmission() {
        val sessions = AccountSessionCoordinator.getInstance(context)
        val old = sessions.initialize()
        val next = sessions.createOfflineProfile(old.school, "合成 BYOK 身份")
        val oldScope = old.repository.currentAccountScope
        val copies = ConcurrentLinkedQueue<CharArray>()
        val store = AndroidAiKeyStore(context, testRoot("session-client"), fakeKeys) { size ->
            CharArray(size).also { copies.add(it) }
        }
        store.put(oldScope, endpoint, keyCanary().toCharArray())
        store.setEnabled(oldScope, true)
        val oldConfiguration = store.settings(oldScope)
        val request = AiRequest(
            purpose = AiPurpose.KNOWLEDGE_QA,
            messages = listOf(AiMessage(AiMessageRole.USER, "合成资料问题")),
            attachments = emptyList(),
            maxTokens = 32
        )
        val readyToSubmit = CompletableDeferred<Unit>()
        val resumeSubmission = CompletableDeferred<Unit>()
        val calls = SyntheticCalls()
        val client = OkHttpAiTransport(calls)
        val pausingTransport = object : AiTransport by client {
            override suspend fun postAuthorizedJson(url: String, body: String, key: AiTransportKey): AiTransportResponse =
                client.postAuthorizedJson(url, body, object : AiTransportKey by key {
                    override suspend fun execute(create: suspend (CharArray) -> AiTransportCall): AiTransportResponse =
                        key.execute { chars ->
                            val call = create(chars)
                            readyToSubmit.complete(Unit)
                            resumeSubmission.await()
                            call
                        }
                })
        }
        val service = AiAndroidService(store, AiConsentCenter(), attachmentReader = null, transport = pausingTransport)
        val provider = service.providerPortForSession(sessions, old)
        val token = service.issueConsent(oldScope, endpoint, provider.preview(oldScope, request))
        val pending = async { provider.send(oldScope, request, token) }
        readyToSubmit.await()
        val prepared = calls.prepared.await()

        val inFlightCalls = SyntheticCalls(answerOnEnqueue = false)
        val inFlightService = AiAndroidService(store, AiConsentCenter(), null, OkHttpAiTransport(inFlightCalls))
        val inFlightProvider = inFlightService.providerPortForSession(sessions, old)
        val inFlightToken = inFlightService.issueConsent(oldScope, endpoint, inFlightProvider.preview(oldScope, request))
        val inFlight = async { inFlightProvider.send(oldScope, request, inFlightToken) }
        val submitted = inFlightCalls.enqueued.await()

        val switchingStarted = CompletableDeferred<Unit>()
        val finishSwitch = CompletableDeferred<Unit>()
        sessions.registerLifecycleHook(
            key = "byok-session-fixture",
            beforeSwitch = {
                switchingStarted.complete(Unit)
                finishSwitch.await()
            },
            afterSwitch = {}
        )
        val cancellationQueued = CompletableDeferred<Unit>()
        val releaseObserver = CompletableDeferred<Unit>()
        val observer = launch(start = CoroutineStart.UNDISPATCHED) {
            sessions.states.first { it is AccountSessionState.Switching }
            cancellationQueued.complete(Unit)
            releaseObserver.await()
            pending.cancel()
            inFlight.cancel()
        }
        val switching = async { sessions.switchProfile(next.id) }
        try {
            switchingStarted.await()
            cancellationQueued.await()
            assertTrue(sessions.states.value is AccountSessionState.Switching)
            assertTrue(pending.isActive)
            assertFalse(releaseObserver.isCompleted)
            assertEquals(oldConfiguration, store.settings(oldScope))
            assertEquals(1, submitted.cancellationCount)
            submitted.respond()
            assertTrue(inFlight.await() is AiResult.Failure)

            // 切换 I/O 和旧观察者仍挂起，已准备的真实 ClientCall 必须在提交边界直接失败。
            resumeSubmission.complete(Unit)
            assertEquals(AiError.CONSENT_MISMATCH, (pending.await() as AiResult.Failure).error)
            assertFalse(prepared.isExecuted())
            assertEquals(0, calls.submissions.get())
            assertEquals(1, prepared.cancellationCount)
            assertEquals(2, copies.size)
            assertTrue(copies.all { chars -> chars.all { it == '\u0000' } })

            finishSwitch.complete(Unit)
            val active = switching.await()
            val newScope = active.repository.currentAccountScope
            assertNotEquals(oldScope, newScope)
            store.put(newScope, endpoint, keyCanary().toCharArray())
            store.setEnabled(newScope, true)
            val current = service.providerPortForSession(sessions, active)
            val consent = service.issueConsent(newScope, endpoint, current.preview(newScope, request))
            val result = current.send(newScope, request, consent) as AiResult.Success
            assertEquals("合成响应", result.text)
            assertEquals(1, calls.submissions.get())
            assertEquals(1, inFlightCalls.submissions.get())
            assertEquals(3, copies.size)
            assertTrue(copies.all { chars -> chars.all { it == '\u0000' } })
        } finally {
            resumeSubmission.complete(Unit)
            finishSwitch.complete(Unit)
            observer.cancelAndJoin()
        }
    }

    @Test
    fun clearingAnotherProfileDoesNotRevokeThisProfilesHandoff(): Unit = runBlocking {
        val calls = SyntheticCalls(pauseBeforeEnqueue = true)
        val fixture = pendingSend("other-profile-enqueue", OkHttpAiTransport(calls))
        fixture.writer.put(otherProfileScope, endpoint, charArrayOf('甲', '乙'))
        val request = async(Dispatchers.Default) { fixture.send() }
        try {
            withTimeout(5_000) { calls.prepared.await() }
            withTimeout(5_000) { fixture.writer.clear(otherProfileScope) }
        } finally {
            calls.resumePreparation.countDown()
        }

        assertTrue(withTimeout(5_000) { request.await() } is AiResult.Success)
        assertEquals(1, calls.submissions.get())
        assertTrue(fixture.material.await().all { it == '\u0000' })
        fixture.writer.clear(scope)
    }

    @Test
    fun legacyTransportDoesNotReceiveTheRevocableCopy(): Unit = runBlocking {
        var calls = 0
        val fixture = pendingSend("legacy-transport", object : AiTransport {
            override suspend fun postJson(url: String, bearerKey: CharArray, body: String): AiTransportResponse {
                calls += 1
                error("旧传输不得收到可撤回的密钥")
            }
        })

        val result = withTimeout(5_000) { fixture.send() } as AiResult.Failure

        assertEquals(AiError.INVALID_CONFIGURATION, result.error)
        assertEquals(0, calls)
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
        val service = AiAndroidService(store, consentCenter, attachmentReader = null, transport = transport)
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
        val service = AiAndroidService(store, consentCenter, attachmentReader = null, transport = transport)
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

    private suspend fun pendingSend(
        name: String,
        transport: AiTransport,
        writerKeys: AiAesKeyProvider = fakeKeys,
        readerKeys: AiAesKeyProvider = fakeKeys
    ): PendingSend {
        val root = testRoot(name)
        val observed = CompletableDeferred<CharArray>()
        val reader = AndroidAiKeyStore(context, root, readerKeys, allocateKeyChars = { size ->
            CharArray(size).also { observed.complete(it) }
        })
        val writer = AndroidAiKeyStore(context, root, writerKeys)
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

    private suspend fun CoroutineScope.startPausedRequest(
        fixture: PendingSend,
        caller: PausedCallerDispatcher,
        reads: PausedReads
    ): Deferred<AiResult> {
        reads.arm()
        try {
            val request = async(caller, start = CoroutineStart.UNDISPATCHED) { fixture.send() }
            reads.settings.resume()
            caller.awaitReturn().run()
            // 分别等待设置和密钥读取进入 IO，再释放其结果，避免同步完成绕过回切队列。
            reads.material.resume()
            return request
        } finally {
            reads.settings.release()
            reads.material.release()
        }
    }

    private class PausedReads(private val delegate: AiAesKeyProvider) : AiAesKeyProvider by delegate {
        val settings = ReadStage()
        val material = ReadStage()
        private val pending = ConcurrentLinkedQueue<ReadStage>()

        fun arm() {
            pending.add(settings)
            pending.add(material)
        }

        override fun existing(scope: SchoolAccountScope): SecretKey? {
            pending.poll()?.pause()
            return delegate.existing(scope)
        }
    }

    private class ReadStage {
        private val entered = CompletableDeferred<Unit>()
        private val released = CountDownLatch(1)

        fun pause() {
            entered.complete(Unit)
            check(released.await(10, TimeUnit.SECONDS)) { "合成读取门闩未释放" }
        }

        suspend fun resume() {
            withTimeout(5_000) { entered.await() }
            release()
        }

        fun release() = released.countDown()
    }

    private class SyntheticCalls(
        private val pauseBeforeEnqueue: Boolean = false,
        val answerOnEnqueue: Boolean = true,
        val pauseCancellation: Boolean = false
    ) : Call.Factory {
        val prepared = CompletableDeferred<SyntheticCall>()
        val enqueued = CompletableDeferred<SyntheticCall>()
        val resumePreparation = CountDownLatch(1)
        val cancellationEntered = CompletableDeferred<Unit>()
        val finishCancellation = CountDownLatch(1)
        val creations = AtomicInteger()
        val submissions = AtomicInteger()

        override fun newCall(request: Request): Call {
            creations.incrementAndGet()
            val call = SyntheticCall(request, this)
            prepared.complete(call)
            if (pauseBeforeEnqueue) check(resumePreparation.await(10, TimeUnit.SECONDS)) { "合成准备超时" }
            return call
        }
    }

    private class SyntheticCall(
        private val request: Request,
        private val factory: SyntheticCalls
    ) : Call {
        private val cancellations = AtomicInteger()
        val cancellationCount: Int get() = cancellations.get()
        private var callback: Callback? = null

        override fun request(): Request = request
        override fun execute(): Response = error("合成调用禁止同步执行")
        override fun enqueue(responseCallback: Callback) {
            factory.submissions.incrementAndGet()
            callback = responseCallback
            factory.enqueued.complete(this)
            if (factory.answerOnEnqueue) respond()
        }
        override fun cancel() {
            factory.cancellationEntered.complete(Unit)
            if (factory.pauseCancellation) {
                check(factory.finishCancellation.await(10, TimeUnit.SECONDS)) { "合成取消超时" }
            }
            cancellations.incrementAndGet()
        }
        override fun isExecuted(): Boolean = callback != null
        override fun isCanceled(): Boolean = cancellations.get() != 0
        override fun timeout(): Timeout = Timeout.NONE
        override fun clone(): Call = SyntheticCall(request, factory)

        fun respond(
            code: Int = 200,
            body: ResponseBody = """{"choices":[{"message":{"content":"合成响应"}}]}""".toResponseBody(),
            retryAfter: String? = null
        ) {
            val response = Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message("合成响应")
                .body(body)
                .apply { if (retryAfter != null) header("Retry-After", retryAfter) }
                .build()
            checkNotNull(callback).onResponse(this, response)
        }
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
