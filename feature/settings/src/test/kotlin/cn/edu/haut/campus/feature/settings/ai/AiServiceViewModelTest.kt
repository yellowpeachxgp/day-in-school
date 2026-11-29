package cn.edu.haut.campus.feature.settings.ai

import androidx.lifecycle.viewModelScope
import cn.edu.haut.campus.core.ai.AiConsentToken
import cn.edu.haut.campus.core.ai.AiEndpoint
import cn.edu.haut.campus.core.ai.AiKeyStatus
import cn.edu.haut.campus.core.ai.AiRequest
import cn.edu.haut.campus.core.ai.AiResult
import cn.edu.haut.campus.core.ai.AiSendPreview
import cn.edu.haut.campus.core.ai.AiSettings
import cn.edu.haut.campus.core.ai.AiUsage
import cn.edu.haut.campus.core.ai.HttpsUrl
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.feature.settings.ai.preview.AiServicePreviewFixtures
import cn.edu.haut.campus.feature.settings.ai.state.AiConnectivityStage
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AiServiceViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun saveConfigurationCopiesThenWipesCallerKeyAndNeverStoresItInState() = runTest {
        val gateway = FakeGateway()
        val viewModel = viewModel(gateway)
        advanceUntilIdle()
        val key = "viewmodel-key-canary".toCharArray()

        viewModel.saveConfiguration("https://provider.example/v1", "chat-vision-test", true, key)

        assertArrayEquals(CharArray(key.size), key)
        advanceUntilIdle()
        assertEquals("viewmodel-key-canary", gateway.savedKeyCopy)
        assertArrayEquals(CharArray(key.size), gateway.receivedKey)
        assertEquals(listOf("save"), gateway.events)
        assertTrue(viewModel.uiState.value.toString().contains("viewmodel-key-canary").not())
    }

    @Test
    fun queuedSaveWipesOwnedKeyWhenSessionIsCancelledBeforeBodyRuns() = runTest {
        val gateway = FakeGateway()
        val viewModel = viewModel(gateway)
        runCurrent()
        val ownedKey = "queued-key-canary".toCharArray()

        viewModel.saveConfigurationWithOwnedKey("https://provider.example/v1", "chat-vision-test", true, ownedKey)
        viewModel.viewModelScope.cancel()
        runCurrent()

        assertTrue(gateway.events.isEmpty())
        assertArrayEquals(CharArray(ownedKey.size), ownedKey)
    }

    @Test
    fun saveIntoClosedSessionWipesOwnedKeyWithoutCallingGateway() = runTest {
        val gateway = FakeGateway()
        val viewModel = viewModel(gateway)
        viewModel.viewModelScope.cancel()
        runCurrent()
        val ownedKey = "closed-session-key-canary".toCharArray()

        viewModel.saveConfigurationWithOwnedKey("https://provider.example/v1", "chat-vision-test", true, ownedKey)
        runCurrent()

        assertTrue(gateway.events.isEmpty())
        assertArrayEquals(CharArray(ownedKey.size), ownedKey)
    }

    @Test
    fun runningSaveWipesOwnedKeyWhenSessionIsCancelled() = runTest {
        val gateway = FakeGateway().apply { saveCompletion = CompletableDeferred() }
        val viewModel = viewModel(gateway)
        val ownedKey = "running-key-canary".toCharArray()

        viewModel.saveConfigurationWithOwnedKey("https://provider.example/v1", "chat-vision-test", true, ownedKey)
        runCurrent()
        assertEquals(listOf("save"), gateway.events)
        viewModel.viewModelScope.cancel()
        runCurrent()

        assertArrayEquals(CharArray(ownedKey.size), ownedKey)
    }

    @Test
    fun failedSaveWipesOwnedKeyAndShowsAnError() = runTest {
        val gateway = FakeGateway().apply { saveCompletion = CompletableDeferred() }
        val viewModel = viewModel(gateway)
        val ownedKey = "failed-key-canary".toCharArray()

        viewModel.saveConfigurationWithOwnedKey("https://provider.example/v1", "chat-vision-test", true, ownedKey)
        runCurrent()
        checkNotNull(gateway.saveCompletion).completeExceptionally(IllegalStateException("测试保存失败"))
        runCurrent()

        assertEquals(SettingsUiMatrix.Status.ERROR, viewModel.uiState.value.matrix.status)
        assertArrayEquals(CharArray(ownedKey.size), ownedKey)
    }

    @Test
    fun connectivityRequiresPreviewBeforeIssueAndSend() = runTest {
        val gateway = FakeGateway()
        val viewModel = viewModel(gateway)
        advanceUntilIdle()

        viewModel.startConnectivityTest()
        advanceUntilIdle()

        assertEquals(listOf("preview"), gateway.events)
        assertEquals(AiConnectivityStage.PREVIEW_READY, viewModel.uiState.value.connectivity.stage)

        viewModel.confirmConnectivitySend(checkNotNull(viewModel.uiState.value.connectivity.preview))
        advanceUntilIdle()

        assertEquals(listOf("preview", "issue", "send"), gateway.events)
        assertEquals(AiConnectivityStage.SUCCESS, viewModel.uiState.value.connectivity.stage)
    }

    @Test
    fun duplicateConfirmationEnqueuesOnlyOnceWhileSendIsPendingAndInFlight() = runTest {
        val response = CompletableDeferred<AiResult>()
        val gateway = FakeGateway().apply { sendCompletion = response }
        val viewModel = viewModel(gateway)
        runCurrent()
        viewModel.startConnectivityTest()
        runCurrent()
        val preview = checkNotNull(viewModel.uiState.value.connectivity.preview)

        viewModel.confirmConnectivitySend(preview)
        viewModel.confirmConnectivitySend(preview)
        runCurrent()

        assertEquals(AiConnectivityStage.SENDING, viewModel.uiState.value.connectivity.stage)
        assertEquals(listOf("preview", "issue", "send"), gateway.events)
        viewModel.confirmConnectivitySend(preview)
        runCurrent()
        assertEquals(listOf("preview", "issue", "send"), gateway.events)

        response.complete(gateway.sendResult)
        runCurrent()
        assertEquals(AiConnectivityStage.SUCCESS, viewModel.uiState.value.connectivity.stage)
    }

    @Test
    fun delayedConfirmationCannotSendANewerPreview() = runTest {
        val gateway = FakeGateway()
        val viewModel = viewModel(gateway)
        runCurrent()
        viewModel.startConnectivityTest()
        runCurrent()
        val oldPreview = checkNotNull(viewModel.uiState.value.connectivity.preview)
        viewModel.cancelConnectivityTest()
        viewModel.startConnectivityTest()
        runCurrent()
        val newPreview = checkNotNull(viewModel.uiState.value.connectivity.preview)

        viewModel.confirmConnectivitySend(oldPreview)
        runCurrent()
        assertEquals(listOf("preview", "preview"), gateway.events)
        assertEquals(AiConnectivityStage.PREVIEW_READY, viewModel.uiState.value.connectivity.stage)

        viewModel.confirmConnectivitySend(newPreview)
        runCurrent()
        assertEquals(listOf("preview", "preview", "issue", "send"), gateway.events)
    }

    @Test
    fun consentNeverEscapesIntoUiState() = runTest {
        val gateway = FakeGateway()
        val viewModel = viewModel(gateway)
        advanceUntilIdle()
        viewModel.startConnectivityTest()
        advanceUntilIdle()
        viewModel.confirmConnectivitySend(checkNotNull(viewModel.uiState.value.connectivity.preview))
        advanceUntilIdle()

        val stateText = viewModel.uiState.value.toString()
        assertTrue(stateText.contains("consent-").not())
        assertEquals(AiConnectivityStage.SUCCESS, viewModel.uiState.value.connectivity.stage)
    }

    @Test
    fun usageIsPresentedAsStructuredNonSecretMetadata() = runTest {
        val gateway = FakeGateway()
        val viewModel = viewModel(gateway)
        advanceUntilIdle()
        viewModel.startConnectivityTest()
        advanceUntilIdle()
        viewModel.confirmConnectivitySend(checkNotNull(viewModel.uiState.value.connectivity.preview))
        advanceUntilIdle()

        val usage = viewModel.uiState.value.connectivity.usage
        assertEquals(5, usage?.promptTokens)
        assertEquals(2, usage?.completionTokens)
        assertEquals(7, usage?.totalTokens)
        assertTrue(viewModel.uiState.value.connectivity.resultSummary?.contains("tokens 7") == true)
    }

    @Test
    fun providerEchoInSuccessModelNeverEntersUiState() = runTest {
        val echoedValue = "provider-echo-canary"
        val gateway = FakeGateway().apply {
            sendResult = AiResult.Success(
                text = echoedValue,
                model = echoedValue,
                finishReason = echoedValue,
                usage = AiUsage(promptTokens = 5, completionTokens = 2, totalTokens = 7)
            )
        }
        val viewModel = viewModel(gateway)
        advanceUntilIdle()
        viewModel.startConnectivityTest()
        advanceUntilIdle()
        viewModel.confirmConnectivitySend(checkNotNull(viewModel.uiState.value.connectivity.preview))
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(gateway.endpoint.model, state.model)
        assertEquals("连通性测试成功 · tokens 7", state.connectivity.resultSummary)
        assertTrue(state.toString().contains(echoedValue).not())
    }

    @Test
    fun failurePresentationCarriesNoKeyMaterialAndPropagatesRetryable() = runTest {
        val gateway = FakeGateway().apply { sendResult = failureWithDetail }
        val viewModel = viewModel(gateway)
        advanceUntilIdle()
        viewModel.startConnectivityTest()
        advanceUntilIdle()
        viewModel.confirmConnectivitySend(checkNotNull(viewModel.uiState.value.connectivity.preview))
        advanceUntilIdle()

        val connectivity = viewModel.uiState.value.connectivity
        assertEquals(AiConnectivityStage.FAILED, connectivity.stage)
        assertEquals(true, connectivity.errorRetryable)
        // 呈现精确等于固定枚举文案+core 脱敏 detail；除此之外没有任何额外内容可携带秘密。
        assertEquals("Provider 拒绝了 Key，请检查是否过期或填错（HTTP 401）", connectivity.errorMessage)
    }

    @Test
    fun endpointChangeResetsPendingPreviewSoConsentCannotBindStaleRequest() = runTest {
        val gateway = FakeGateway()
        val viewModel = viewModel(gateway)
        advanceUntilIdle()
        viewModel.startConnectivityTest()
        advanceUntilIdle()
        assertEquals(AiConnectivityStage.PREVIEW_READY, viewModel.uiState.value.connectivity.stage)

        gateway.settingsFlow.value = AiSettings(
            endpoint = AiEndpoint(HttpsUrl("https://other.example/v1"), "other-model", supportsVision = false),
            keyStatus = AiKeyStatus.CONFIGURED,
            enabled = true
        )
        advanceUntilIdle()

        assertEquals(AiConnectivityStage.IDLE, viewModel.uiState.value.connectivity.stage)
        assertNull(viewModel.uiState.value.connectivity.preview)
    }

    private fun viewModel(gateway: FakeGateway): AiServiceViewModel = AiServiceViewModel(
        gateway = gateway,
        profileId = "profile-test",
        sessionGeneration = 1L,
        isSessionActive = { true },
        sessionStates = MutableStateFlow<AccountSessionState>(AccountSessionState.Loading)
    )

    private class FakeGateway : AiServiceGateway {
        val endpoint = AiEndpoint(HttpsUrl("https://provider.example/v1"), "chat-vision-test", supportsVision = true)
        val settingsFlow = MutableStateFlow(
            AiSettings(endpoint = endpoint, keyStatus = AiKeyStatus.CONFIGURED, enabled = true)
        )
        override val settings: MutableStateFlow<AiSettings> get() = settingsFlow
        val events = mutableListOf<String>()
        var savedKeyCopy: String? = null
        var receivedKey: CharArray? = null
        var saveCompletion: CompletableDeferred<Unit>? = null
        var sendCompletion: CompletableDeferred<AiResult>? = null
        var sendResult: AiResult = AiResult.Success(
            text = "ok",
            model = "chat-vision-test",
            finishReason = "stop",
            usage = AiUsage(promptTokens = 5, completionTokens = 2, totalTokens = 7)
        )

        override suspend fun saveEndpointAndKey(endpoint: AiEndpoint, key: CharArray) {
            events += "save"
            savedKeyCopy = String(key.copyOf())
            receivedKey = key
            saveCompletion?.await()
        }

        override suspend fun setEnabled(enabled: Boolean) {
            events += "enabled:" + enabled
        }

        override suspend fun clear() {
            events += "clear"
        }

        override suspend fun preview(request: AiRequest): AiSendPreview {
            events += "preview"
            return AiServicePreviewFixtures.connectivityPreview.copy()
        }

        override fun issueConsent(endpoint: AiEndpoint, preview: AiSendPreview): AiConsentToken {
            events += "issue"
            return AiConsentToken(
                tokenId = "consent-" + "2".repeat(64),
                scopeFingerprint = "2".repeat(64),
                requestFingerprint = "2".repeat(64),
                expiresAt = Instant.now().plusSeconds(30)
            )
        }

        override suspend fun send(request: AiRequest, consent: AiConsentToken): AiResult {
            events += "send"
            return sendCompletion?.await() ?: sendResult
        }
    }

    companion object {
        // detail 只能出现 core 层固定格式 HTTP <status>；canary 校验 UI 不放大泄漏。
        private val failureWithDetail = AiResult.Failure(
            error = cn.edu.haut.campus.core.ai.AiError.AUTH_REJECTED,
            retryable = true,
            detail = "HTTP 401"
        )
    }
}
