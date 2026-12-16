package cn.edu.haut.campus.feature.settings.root.backup

import cn.edu.haut.campus.core.vault.sync.E2eeSyncPendingWrite
import cn.edu.haut.campus.core.vault.sync.E2eeSyncState
import cn.edu.haut.campus.core.vault.sync.E2eeSyncStateStore
import cn.edu.haut.campus.core.vault.sync.E2eeSyncAccessTokenProvider
import cn.edu.haut.campus.core.vault.sync.E2eeSyncClientFactory
import cn.edu.haut.campus.core.vault.sync.E2eeSyncHttpResponse
import cn.edu.haut.campus.core.vault.sync.E2eeSyncHttpTransport
import cn.edu.haut.campus.core.vault.sync.E2eeSyncKeyMaterial
import cn.edu.haut.campus.core.vault.sync.E2eeSyncKeyStore
import cn.edu.haut.campus.core.vault.sync.E2eeSyncRecoveryKeys
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix
import java.io.IOException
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

    @Test
    fun openSyncConsentBeforeInitialRefreshClosesDialogWhenCloudReportsUnsupported() = runTest {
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
            // 首次刷新尚未落定前打开同意弹窗
            viewModel.openSyncConsent()
            assertTrue(viewModel.uiState.value.sync.consentDialog.visible)

            advanceUntilIdle()

            val sync = viewModel.uiState.value.sync
            assertEquals(SettingsUiMatrix.Unsupported, sync.matrix)
            assertFalse(sync.serviceAvailable)
            assertFalse("刷新确认云端不支持后必须同步收口已打开的同意弹窗", sync.consentDialog.visible)
            assertEquals("当前云端暂未启用端到端同步", sync.lastErrorMessage)
            assertEquals(0, transport.consentPostCount)
            assertEquals(0, keyStore.writeCount)
        }
    }

    @Test
    fun probe401And500AndIOExceptionKeepServiceAvailableAndDoNotMisreportUnsupported() = runTest {
        data class NegativeCase(
            val name: String,
            val responder: (Pair<String, String>) -> E2eeSyncHttpResponse,
            val expectedStatus: SettingsUiMatrix.Status,
            val expectRetryable: Boolean
        )

        val cases = listOf(
            NegativeCase(
                name = "401",
                responder = {
                    E2eeSyncHttpResponse(
                        401,
                        """{"ok":false,"code":"UNAUTHORIZED","error":{"code":"UNAUTHORIZED","message":"Token expired"}}"""
                    )
                },
                expectedStatus = SettingsUiMatrix.Status.NEEDS_LOGIN,
                expectRetryable = false
            ),
            NegativeCase(
                name = "500",
                responder = {
                    E2eeSyncHttpResponse(
                        500,
                        """{"ok":false,"code":"INTERNAL_ERROR","error":{"code":"INTERNAL_ERROR","message":"Internal server error"}}"""
                    )
                },
                expectedStatus = SettingsUiMatrix.Status.ERROR,
                expectRetryable = true
            ),
            NegativeCase(
                name = "IOException",
                responder = { throw IOException("connect timed out") },
                expectedStatus = SettingsUiMatrix.Status.OFFLINE,
                expectRetryable = false
            )
        )

        for (case in cases) {
            val transport = ScriptedSyncTransport(case.responder)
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

            val refreshed = viewModel.uiState.value.sync
            assertEquals("刷新遇 ${case.name} 必须落入 ${case.expectedStatus}", case.expectedStatus, refreshed.matrix.status)
            assertEquals("刷新遇 ${case.name} 的 retryable 必须准确", case.expectRetryable, refreshed.matrix.retryable)
            assertTrue("刷新遇 ${case.name} 不得置 serviceAvailable=false", refreshed.serviceAvailable)
            assertEquals(0, transport.consentPostCount)
            assertEquals(0, keyStore.writeCount)

            viewModel.enableSyncWithNewKey("测试设备")
            advanceUntilIdle()

            val afterEnable = viewModel.uiState.value.sync
            assertEquals("启用探活遇 ${case.name} 必须落入 ${case.expectedStatus}", case.expectedStatus, afterEnable.matrix.status)
            assertEquals("启用探活遇 ${case.name} 的 retryable 必须准确", case.expectRetryable, afterEnable.matrix.retryable)
            assertTrue("启用探活遇 ${case.name} 不得误判为 Unsupported 或禁用服务", afterEnable.serviceAvailable)
            assertEquals(0, transport.consentPostCount)
            assertEquals(0, keyStore.writeCount)
        }
    }

    @Test
    fun unavailableCloudStopsLocallyAndDoesNotReplayPendingChangesWhenNetworkReturns() = runTest {
        val database = StopStore()
        var offline = true
        val transport = ScriptedSyncTransport { (method, _) ->
            when {
                method == "GET" -> E2eeSyncHttpResponse(501, """{"ok":false,"code":"FEATURE_NOT_ENABLED"}""")
                offline -> throw IOException("模拟离线")
                else -> error("恢复网络后禁止自动重放")
            }
        }
        val client = E2eeSyncClientFactory.createForTesting(
            cloudBaseUrl = "https://cloud.example.test", cloudUserIdProvider = { "test-owner" },
            tokenProvider = E2eeSyncAccessTokenProvider { _, _ -> "fixture" }, transport = transport, stateStore = database
        )
        val vm = BackupCenterViewModel(RuntimeEnvironment.getApplication(), null, client, { true })
        advanceUntilIdle()
        assertTrue(vm.uiState.value.sync.enabled)
        assertFalse(vm.uiState.value.sync.serviceAvailable)
        vm.disableSync()
        vm.disableSync()
        assertTrue(vm.uiState.value.sync.stopping)
        advanceUntilIdle()
        val stopped = vm.uiState.value.sync
        assertFalse(stopped.enabled)
        assertFalse(stopped.stopping)
        assertEquals(SyncStopReceipt(true, false, false), stopped.stopReceipt)
        assertTrue(database.state.pendingWrites.isEmpty())
        assertTrue(database.state.cursor == null && database.state.deviceId == null && database.state.consentId == null)
        assertEquals(2, transport.requests.count { it.first == "DELETE" })
        offline = false
        val count = transport.requests.size
        vm.runSyncNow()
        advanceUntilIdle()
        assertEquals(count, transport.requests.size)
        assertFalse(client.status().enabled)
    }

    @Test
    fun stopTracksEachCloudAcknowledgementEvenAfterUnsupportedProbe() = runTest {
        for (consentOk in listOf(true, false)) for (deviceOk in listOf(true, false)) {
            val store = StopStore()
            val device = checkNotNull(store.state.deviceId)
            val transport = ScriptedSyncTransport { (method, url) ->
                when {
                    method == "GET" -> E2eeSyncHttpResponse(501, """{"ok":false,"code":"FEATURE_NOT_ENABLED"}""")
                    method == "DELETE" && url.contains("/me/consents/") && consentOk ->
                        E2eeSyncHttpResponse(200, """{"ok":true}""")
                    method == "DELETE" && url.endsWith("/devices/$device") && deviceOk ->
                        E2eeSyncHttpResponse(200, """{"ok":true,"data":{"device_id":"$device","status":"REVOKED",
                            "platform":"ANDROID","sync_protocol_version":1,"registered_at":"2026-01-01T00:00:00Z"}}""")
                    else -> throw IOException("撤回结果未知")
                }
            }
            val client = E2eeSyncClientFactory.createForTesting(
                cloudBaseUrl = "https://cloud.example.test", cloudUserIdProvider = { "test-owner" },
                tokenProvider = E2eeSyncAccessTokenProvider { _, _ -> "fixture" }, transport = transport, stateStore = store
            )
            val vm = BackupCenterViewModel(RuntimeEnvironment.getApplication(), null, client, { true })
            advanceUntilIdle()
            assertFalse(vm.uiState.value.sync.serviceAvailable)
            assertTrue(vm.uiState.value.sync.enabled)
            val priorWizard = vm.uiState.value.restoreWizard
            vm.disableSync()
            vm.disableSync()
            advanceUntilIdle()
            assertEquals(SyncStopReceipt(true, consentOk, deviceOk), vm.uiState.value.sync.stopReceipt)
            assertEquals(priorWizard, vm.uiState.value.restoreWizard)
            assertFalse(vm.uiState.value.sync.enabled)
            assertFalse(client.status().cursorPresent)
            assertTrue(store.state.pendingWrites.isEmpty())
            assertEquals(listOf("GET", "DELETE", "DELETE"), transport.requests.map { it.first })
            assertTrue(transport.requests[1].second.contains("/me/consents/"))
            assertTrue(transport.requests[2].second.endsWith("/devices/$device"))
        }
    }

    @Test
    fun localWriteFailureStaysUnconfirmedAndCanBeRetried() = runTest {
        val store = StopStore().also { it.rejectWrite = true }
        val client = E2eeSyncClientFactory.createForTesting(
            cloudBaseUrl = "https://cloud.example.test", cloudUserIdProvider = { null },
            tokenProvider = E2eeSyncAccessTokenProvider { _, _ -> "" },
            transport = ScriptedSyncTransport { error("未登录不应外发") }, stateStore = store
        )
        val vm = BackupCenterViewModel(RuntimeEnvironment.getApplication(), null, client)
        advanceUntilIdle()
        vm.disableSync()
        advanceUntilIdle()
        assertEquals(false, vm.uiState.value.sync.stopReceipt?.localStopped)
        assertTrue(store.state.enabled)
        assertFalse(vm.uiState.value.sync.running)
        store.rejectWrite = false
        vm.disableSync()
        advanceUntilIdle()
        assertEquals(true, vm.uiState.value.sync.stopReceipt?.localStopped)
    }

    @Test
    fun receiptCanBeReadAfterReopenButNotFromAnotherProfile() {
        val context = RuntimeEnvironment.getApplication()
        val owner = java.util.UUID.randomUUID().toString()
        val receipt = SyncStopReceipt(true, false, true)
        val store = SyncStopReceiptStore(context, owner)
        try {
            store.save(receipt)
            assertEquals(receipt, SyncStopReceiptStore(context, owner).read())
            assertTrue(SyncStopReceiptStore(context, owner + "-b").read() == null)
        } finally {
            store.clear()
        }
    }

    private class StopStore : E2eeSyncStateStore {
        override val lockKey = java.util.UUID.randomUUID().toString()
        var rejectWrite = false
        var state = E2eeSyncState(
            enabled = true, deviceId = java.util.UUID.randomUUID().toString(),
            consentId = "fixture-consent", cloudUserId = "test-owner", cursor = "position",
            pendingWrites = mutableMapOf("sample" to E2eeSyncPendingWrite(
                "sample", "DELETE", "blob", null, null, null, null, emptyList(), 1, "operation", 1, null
            ))
        )
        override suspend fun load() = state.copy(pendingWrites = state.pendingWrites.toMutableMap())
        override suspend fun save(state: E2eeSyncState) {
            if (rejectWrite) throw IOException("模拟本机存储不可写")
            this.state = state
        }
        override suspend fun wipe() = error("停用不能擦除密钥和同步状态")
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
