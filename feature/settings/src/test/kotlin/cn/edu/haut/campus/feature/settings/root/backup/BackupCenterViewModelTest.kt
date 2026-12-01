package cn.edu.haut.campus.feature.settings.root.backup

import cn.edu.haut.campus.core.vault.sync.E2eeSyncAccessTokenProvider
import cn.edu.haut.campus.core.vault.sync.E2eeSyncClientFactory
import cn.edu.haut.campus.core.vault.sync.E2eeSyncHttpResponse
import cn.edu.haut.campus.core.vault.sync.E2eeSyncHttpTransport
import cn.edu.haut.campus.core.vault.sync.E2eeSyncKeyMaterial
import cn.edu.haut.campus.core.vault.sync.E2eeSyncKeyStore
import cn.edu.haut.campus.core.vault.sync.E2eeSyncRecoveryKeys
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix
import java.security.SecureRandom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupCenterViewModelTest {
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
    fun legacyCloud404And501RefreshToUnsupportedAndDisableConsentDialog() = runTest {
        val responses = listOf(
            E2eeSyncHttpResponse(
                404,
                """{"ok":false,"code":"NOT_FOUND","request_id":"req-legacy","error":{"code":"NOT_FOUND","message":"Route not found: GET /api/v1/sync/devices"}}"""
            ),
            E2eeSyncHttpResponse(
                501,
                """{"ok":false,"code":"FEATURE_NOT_ENABLED","request_id":"req-501","error":{"code":"FEATURE_NOT_ENABLED","message":"Feature not enabled"}}"""
            )
        )
        for (response in responses) {
            val transport = ScriptedSyncTransport { response }
            val keyStore = RecordingKeyStore()
            val client = E2eeSyncClientFactory.createForTesting(
                cloudBaseUrl = "https://cloud.example.test",
                cloudUserIdProvider = { "cloud-user-a" },
                tokenProvider = E2eeSyncAccessTokenProvider { _, _ -> "synthetic-token" },
                transport = transport,
                keyStore = keyStore
            )
            val viewModel = BackupCenterViewModel(
                appContext = RuntimeEnvironment.getApplication(),
                backupService = null,
                syncClient = client,
                cloudSessionProvider = { true }
            )
            advanceUntilIdle()

            val sync = viewModel.uiState.value.sync
            assertEquals(SettingsUiMatrix.Unsupported, sync.matrix)
            assertFalse(sync.serviceAvailable)
            assertEquals("当前云端暂未启用端到端同步", sync.lastErrorMessage)
            assertFalse(sync.lastErrorMessage.orEmpty().contains("Route not found"))

            viewModel.openSyncConsent()
            assertFalse("云端不支持同步时不得误开同意弹窗", viewModel.uiState.value.sync.consentDialog.visible)
            assertEquals(0, transport.consentPostCount)
            assertEquals(0, keyStore.writeCount)
        }
    }

    @Test
    fun enableSyncOnLegacyCloudProbesBeforeConsentAndMapsToUnsupportedWithZeroConsentCalls() = runTest {
        val responses = listOf(
            E2eeSyncHttpResponse(
                404,
                """{"ok":false,"code":"NOT_FOUND","request_id":"req-legacy","error":{"code":"NOT_FOUND","message":"Route not found: GET /api/v1/sync/devices"}}"""
            ),
            E2eeSyncHttpResponse(
                501,
                """{"ok":false,"code":"FEATURE_NOT_ENABLED","request_id":"req-501","error":{"code":"FEATURE_NOT_ENABLED","message":"Feature not enabled"}}"""
            )
        )
        val recoveryKey = sampleRecoveryKey()
        for (response in responses) {
            val transport = ScriptedSyncTransport { response }
            val keyStore = RecordingKeyStore()
            val client = E2eeSyncClientFactory.createForTesting(
                cloudBaseUrl = "https://cloud.example.test",
                cloudUserIdProvider = { "cloud-user-a" },
                tokenProvider = E2eeSyncAccessTokenProvider { _, _ -> "synthetic-token" },
                transport = transport,
                keyStore = keyStore
            )
            val viewModel = BackupCenterViewModel(
                appContext = RuntimeEnvironment.getApplication(),
                backupService = null,
                syncClient = client,
                cloudSessionProvider = { false }
            )
            advanceUntilIdle()
            assertTrue(viewModel.uiState.value.sync.serviceAvailable)

            viewModel.enableSyncWithNewKey("测试设备")
            advanceUntilIdle()

            val afterNew = viewModel.uiState.value.sync
            assertEquals(SettingsUiMatrix.Unsupported, afterNew.matrix)
            assertFalse(afterNew.serviceAvailable)
            assertEquals("当前云端暂未启用端到端同步", afterNew.consentDialog.errorMessage)
            assertEquals("当前云端暂未启用端到端同步", afterNew.lastErrorMessage)
            assertFalse(afterNew.consentDialog.errorMessage.orEmpty().contains("Route not found"))
            assertEquals(0, transport.consentPostCount)
            assertEquals(0, keyStore.writeCount)
            assertTrue(transport.requests.all { it.first == "GET" && it.second.endsWith("/api/v1/sync/devices") })

            viewModel.enableSyncWithRecoveryKey("第二台设备", recoveryKey)
            advanceUntilIdle()
            assertEquals(SettingsUiMatrix.Unsupported, viewModel.uiState.value.sync.matrix)
            assertEquals(0, transport.consentPostCount)
            assertEquals(0, keyStore.writeCount)
        }
    }

    @Test
    fun supportedCloudKeepsSyncPanelAvailableInEmptyState() = runTest {
        val transport = ScriptedSyncTransport {
            E2eeSyncHttpResponse(200, """{"ok":true,"code":"OK","request_id":"req-ok","data":[]}""")
        }
        val client = E2eeSyncClientFactory.createForTesting(
            cloudBaseUrl = "https://cloud.example.test",
            cloudUserIdProvider = { "cloud-user-a" },
            tokenProvider = E2eeSyncAccessTokenProvider { _, _ -> "synthetic-token" },
            transport = transport
        )
        val viewModel = BackupCenterViewModel(
            appContext = RuntimeEnvironment.getApplication(),
            backupService = null,
            syncClient = client,
            cloudSessionProvider = { true }
        )
        advanceUntilIdle()

        val sync = viewModel.uiState.value.sync
        assertEquals(SettingsUiMatrix.Empty, sync.matrix)
        assertTrue(sync.serviceAvailable)
        assertEquals(null, sync.lastErrorMessage)
    }

    private fun sampleRecoveryKey(): String {
        val random = SecureRandom()
        val master = ByteArray(32).also(random::nextBytes)
        val space = ByteArray(16).also(random::nextBytes)
        return E2eeSyncRecoveryKeys.encode(master, space)
    }

    private class ScriptedSyncTransport(
        private val responder: (Pair<String, String>) -> E2eeSyncHttpResponse
    ) : E2eeSyncHttpTransport {
        val requests = mutableListOf<Pair<String, String>>()
        val consentPostCount: Int
            get() = requests.count { (method, url) -> method == "POST" && url.contains("/api/v1/me/consents") }

        override suspend fun request(
            method: String,
            url: String,
            body: String?,
            headers: Map<String, String>
        ): E2eeSyncHttpResponse {
            val entry = method to url
            requests += entry
            return responder(entry)
        }
    }

    private class RecordingKeyStore : E2eeSyncKeyStore {
        var writeCount: Int = 0
        override suspend fun exists(): Boolean = false
        override suspend fun createNew(): String {
            writeCount++
            error("探活失败路径严禁生成同步密钥")
        }
        override suspend fun importRecoveryKey(recoveryKey: String) {
            writeCount++
            error("探活失败路径严禁导入同步密钥")
        }
        override suspend fun load(): E2eeSyncKeyMaterial = error("无可用密钥")
        override suspend fun wipe() = Unit
    }
}
