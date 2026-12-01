package cn.edu.haut.campus.core.vault.sync

import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class E2eeSyncClientLifecycleTest {
    @Test
    fun enableBindsCloudUserDisableWithdrawsBeforeRevokeAndReenableUsesFreshDeviceId() = runBlocking {
        val api = LifecycleApi()
        val keyStore = InMemoryE2eeSyncKeyStore()
        val stateStore = InMemoryE2eeSyncStateStore()
        val client = E2eeSyncClient(
            stateStore = stateStore,
            keyStore = keyStore,
            backupStore = EmptyBackupStore(),
            apiFactory = { api },
            cloudUserIdProvider = { "cloud-user-a" }
        )

        val enabled = client.enable(E2eeSyncEnableMode.CREATE_NEW_SYNC_SPACE, "测试 Android")
        assertNotNull(enabled.recoveryKeyForUserCopy)
        val stateAfterEnable = stateStore.load()
        assertTrue(stateAfterEnable.enabled)
        assertEquals("cloud-user-a", stateAfterEnable.cloudUserId)
        assertEquals(enabled.deviceId, stateAfterEnable.deviceId)

        val disableReport = client.disableAndWithdraw()
        assertTrue(disableReport.consentWithdrawn)
        assertTrue(disableReport.deviceRevoked)
        val withdrawIndex = api.events.indexOf("withdraw")
        val revokeIndex = api.events.indexOf("revoke")
        assertTrue(withdrawIndex >= 0)
        assertTrue(revokeIndex > withdrawIndex)
        val stateAfterDisable = stateStore.load()
        assertFalse(stateAfterDisable.enabled)
        assertNull(stateAfterDisable.deviceId)
        assertNull(stateAfterDisable.consentId)

        val reenabled = client.enable(
            E2eeSyncEnableMode.JOIN_EXISTING_SYNC_SPACE,
            "测试 Android",
            enabled.recoveryKeyForUserCopy
        )
        assertNotEquals(enabled.deviceId, reenabled.deviceId)
        assertEquals("cloud-user-a", stateStore.load().cloudUserId)
    }

    @Test
    fun joinWithDifferentKeyFailsClosedUntilExplicitLocalRekeyWipe() = runBlocking {
        val api = LifecycleApi()
        val keyStore = InMemoryE2eeSyncKeyStore()
        val stateStore = InMemoryE2eeSyncStateStore()
        val client = E2eeSyncClient(
            stateStore = stateStore,
            keyStore = keyStore,
            backupStore = EmptyBackupStore(),
            apiFactory = { api },
            cloudUserIdProvider = { "cloud-user-a" }
        )
        val first = client.enable(E2eeSyncEnableMode.CREATE_NEW_SYNC_SPACE, null)
        val firstKeyId = stateStore.load().keyId
        val otherKeys = InMemoryE2eeSyncKeyStore()
        val otherRecovery = otherKeys.createNew()

        try {
            client.enable(E2eeSyncEnableMode.JOIN_EXISTING_SYNC_SPACE, null, otherRecovery)
            org.junit.Assert.fail("不同 recovery key 不得覆盖本机密封 key")
        } catch (expected: E2eeSyncCryptoException) {
            // expected: fail-closed before overwrite
        }
        assertEquals(firstKeyId, stateStore.load().keyId)
        val retained = keyStore.load()
        assertEquals(firstKeyId, retained.keyId)
        retained.zero()

        client.wipeLocalOnly()
        val joined = client.enable(E2eeSyncEnableMode.JOIN_EXISTING_SYNC_SPACE, null, otherRecovery)
        assertTrue(stateStore.load().enabled)
        assertTrue(joined.syncSpaceId.isNotBlank())
        assertTrue(stateStore.load().keyId != firstKeyId)
    }

    @Test
    fun interruptedFirstRegistrationRetriesWithSameDeviceKeyAndIdempotencyIdentity() = runBlocking {
        val api = LifecycleApi()
        api.failNextRegisterWithIOException = true
        val keyStore = InMemoryE2eeSyncKeyStore()
        val stateStore = InMemoryE2eeSyncStateStore()
        val client = E2eeSyncClient(
            stateStore = stateStore,
            keyStore = keyStore,
            backupStore = EmptyBackupStore(),
            apiFactory = { api },
            cloudUserIdProvider = { "cloud-user-a" }
        )

        try {
            client.enable(E2eeSyncEnableMode.CREATE_NEW_SYNC_SPACE, "测试 Android")
            org.junit.Assert.fail("首次注册网络失败必须向上暴露")
        } catch (expected: IOException) {
            // expected: 密钥与 installation UUID 已在首个网络写前持久化
        }
        val failedDeviceId = stateStore.load().deviceId
        assertNotNull(failedDeviceId)

        val retry = client.enable(E2eeSyncEnableMode.CREATE_NEW_SYNC_SPACE, "测试 Android")
        assertEquals(failedDeviceId, retry.deviceId)
        assertNotNull("中断重试成功后仍必须给用户一次抄写恢复密钥的机会", retry.recoveryKeyForUserCopy)
    }

    @Test
    fun cloudIdentityMismatchFreezesEnableInsteadOfMixingAccounts() = runBlocking {
        val api = LifecycleApi()
        val client = E2eeSyncClient(
            stateStore = InMemoryE2eeSyncStateStore(),
            keyStore = InMemoryE2eeSyncKeyStore(),
            backupStore = EmptyBackupStore(),
            apiFactory = { api },
            cloudUserIdProvider = { null }
        )
        try {
            client.enable(E2eeSyncEnableMode.CREATE_NEW_SYNC_SPACE, null)
            org.junit.Assert.fail("未登录云账号不得启用")
        } catch (expected: E2eeSyncConsentException) {
            // expected
        }
        assertTrue(api.events.isEmpty())
    }

    @Test
    fun enableProbesDevicesFirstAndAbortsWithoutKeyStateOrConsentOnLegacy404And501() = runBlocking {
        val sampleRecoveryKey = InMemoryE2eeSyncKeyStore().createNew()
        val probeResponses = listOf(
            E2eeSyncHttpResponse(
                404,
                """{"ok":false,"code":"NOT_FOUND","request_id":"req-legacy-sync","error":{"code":"NOT_FOUND","message":"Route not found: GET /api/v1/sync/devices"}}"""
            ),
            E2eeSyncHttpResponse(
                501,
                """{"ok":false,"code":"FEATURE_NOT_ENABLED","request_id":"req-501-sync","error":{"code":"FEATURE_NOT_ENABLED","message":"Feature not enabled"}}"""
            )
        )
        for (response in probeResponses) {
            for (mode in E2eeSyncEnableMode.entries) {
                val requests = mutableListOf<Pair<String, String>>()
                val transport = object : E2eeSyncHttpTransport {
                    override suspend fun request(
                        method: String,
                        url: String,
                        body: String?,
                        headers: Map<String, String>
                    ): E2eeSyncHttpResponse {
                        requests += method to url
                        return response
                    }
                }
                val keyStore = InMemoryE2eeSyncKeyStore()
                val stateStore = InMemoryE2eeSyncStateStore()
                val client = E2eeSyncClient(
                    stateStore = stateStore,
                    keyStore = keyStore,
                    backupStore = EmptyBackupStore(),
                    apiFactory = { deviceProvider ->
                        HttpE2eeSyncApi(
                            cloudBaseUrl = "https://cloud.example.test",
                            tokenProvider = E2eeSyncAccessTokenProvider { _, _ -> "synthetic-token" },
                            syncDeviceIdProvider = deviceProvider,
                            transport = transport
                        )
                    },
                    cloudUserIdProvider = { "cloud-user-a" }
                )

                try {
                    client.enable(
                        mode = mode,
                        deviceLabel = "测试 Android",
                        recoveryKeyInput = if (mode == E2eeSyncEnableMode.JOIN_EXISTING_SYNC_SPACE) sampleRecoveryKey else null
                    )
                    org.junit.Assert.fail("旧版 404/501 探活失败必须立即中止启用")
                } catch (expected: E2eeSyncUnsupportedException) {
                    assertEquals("当前云端暂未启用端到端同步", expected.message)
                    assertFalse(expected.message.orEmpty().contains("Route not found"))
                }

                assertEquals("探活必须先且仅调用一次 GET /api/v1/sync/devices", 1, requests.size)
                assertEquals("GET", requests.single().first)
                assertEquals("https://cloud.example.test/api/v1/sync/devices", requests.single().second)
                assertEquals(
                    "探活失败时 POST /api/v1/me/consents 调用次数必须严格为 0",
                    0,
                    requests.count { (method, url) -> method == "POST" && url.contains("/api/v1/me/consents") }
                )
                assertFalse("探活失败时严禁生成或导入本地密钥", keyStore.exists())
                val persisted = stateStore.load()
                assertFalse("探活失败时不得标记 enabled", persisted.enabled)
                assertNull("探活失败时严禁持久化 deviceId", persisted.deviceId)
                assertNull("探活失败时严禁持久化 consentId", persisted.consentId)
            }
        }
    }

    @Test
    fun enableProbePropagates401And500AndIOExceptionWithoutUnsupportedKeyOrConsent() = runBlocking {
        data class ProbeCase(
            val name: String,
            val responder: () -> E2eeSyncHttpResponse,
            val assertError: (Throwable) -> Unit
        )

        val cases = listOf(
            ProbeCase(
                name = "401",
                responder = {
                    E2eeSyncHttpResponse(
                        401,
                        """{"ok":false,"code":"UNAUTHORIZED","error":{"code":"UNAUTHORIZED","message":"Token expired"}}"""
                    )
                },
                assertError = { error ->
                    assertFalse("401 不得误判为 E2eeSyncUnsupportedException", error is E2eeSyncUnsupportedException)
                    val apiError = error as E2eeSyncApiException
                    assertEquals(401, apiError.httpStatus)
                    assertEquals("UNAUTHORIZED", apiError.errorCode)
                    assertFalse(apiError.isFeatureUnsupported)
                    assertFalse(apiError.uncertainOutcome)
                }
            ),
            ProbeCase(
                name = "500",
                responder = {
                    E2eeSyncHttpResponse(
                        500,
                        """{"ok":false,"code":"INTERNAL_ERROR","error":{"code":"INTERNAL_ERROR","message":"Internal server error"}}"""
                    )
                },
                assertError = { error ->
                    assertFalse("500 不得误判为 E2eeSyncUnsupportedException", error is E2eeSyncUnsupportedException)
                    val apiError = error as E2eeSyncApiException
                    assertEquals(500, apiError.httpStatus)
                    assertEquals("INTERNAL_ERROR", apiError.errorCode)
                    assertFalse(apiError.isFeatureUnsupported)
                    assertTrue(apiError.uncertainOutcome)
                }
            ),
            ProbeCase(
                name = "IOException",
                responder = { throw IOException("connect timed out") },
                assertError = { error ->
                    assertFalse("IOException 不得误判为 E2eeSyncUnsupportedException", error is E2eeSyncUnsupportedException)
                    assertTrue("IOException 必须原样透传", error is IOException)
                }
            )
        )

        for (case in cases) {
            val requests = mutableListOf<Pair<String, String>>()
            val transport = object : E2eeSyncHttpTransport {
                override suspend fun request(
                    method: String,
                    url: String,
                    body: String?,
                    headers: Map<String, String>
                ): E2eeSyncHttpResponse {
                    requests += method to url
                    return case.responder()
                }
            }
            val keyStore = InMemoryE2eeSyncKeyStore()
            val stateStore = InMemoryE2eeSyncStateStore()
            val client = E2eeSyncClient(
                stateStore = stateStore,
                keyStore = keyStore,
                backupStore = EmptyBackupStore(),
                apiFactory = { deviceProvider ->
                    HttpE2eeSyncApi(
                        cloudBaseUrl = "https://cloud.example.test",
                        tokenProvider = E2eeSyncAccessTokenProvider { _, _ -> "synthetic-token" },
                        syncDeviceIdProvider = deviceProvider,
                        transport = transport
                    )
                },
                cloudUserIdProvider = { "cloud-user-a" }
            )

            val thrown = try {
                client.enable(E2eeSyncEnableMode.CREATE_NEW_SYNC_SPACE, "测试 Android")
                null
            } catch (error: Throwable) {
                error
            }
            assertNotNull("探活异常 ${case.name} 必须向上抛出", thrown)
            case.assertError(thrown!!)
            assertEquals("探活异常 ${case.name} 时必须仅发起 1 次 GET /api/v1/sync/devices", 1, requests.size)
            assertEquals("GET", requests.single().first)
            assertEquals("https://cloud.example.test/api/v1/sync/devices", requests.single().second)
            assertEquals(
                "探活异常 ${case.name} 时 POST /api/v1/me/consents 调用次数必须为 0",
                0,
                requests.count { (method, url) -> method == "POST" && url.contains("/api/v1/me/consents") }
            )
            assertFalse("探活异常 ${case.name} 时严禁生成本地密钥", keyStore.exists())
            val persisted = stateStore.load()
            assertFalse("探活异常 ${case.name} 时不得标记 enabled", persisted.enabled)
            assertNull("探活异常 ${case.name} 时严禁持久化 deviceId", persisted.deviceId)
            assertNull("探活异常 ${case.name} 时严禁持久化 consentId", persisted.consentId)
        }
    }

    private class EmptyBackupStore : SyncBackupStore {
        override val schemaVersion: Int = 13
        override suspend fun captureRows(): List<SyncBackupRowSnapshot> = emptyList()
        override suspend fun readRow(table: String, rowKey: String): SyncBackupRowSnapshot? = null
        override suspend fun applyUpserts(rows: List<SyncBackupRowSnapshot>) = Unit
        override suspend fun applyDeletes(deletes: List<Pair<String, String>>) = Unit
    }

    private class LifecycleApi : E2eeSyncApi {
        val events = mutableListOf<String>()
        private val consentId = UUID.randomUUID().toString()
        var failNextRegisterWithIOException = false

        override suspend fun grantConsent(): SyncConsentRecord {
            events += "grant"
            return SyncConsentRecord(
                id = consentId,
                purpose = E2eeSyncProtocol.CONSENT_PURPOSE,
                documentVersion = E2eeSyncProtocol.CONSENT_DOCUMENT_VERSION,
                documentSha256 = E2eeSyncProtocol.CONSENT_DOCUMENT_SHA256
            )
        }

        override suspend fun withdrawConsent(consentId: String) {
            events += "withdraw"
        }

        override suspend fun listDevices(): List<SyncDevice> = emptyList()

        override suspend fun registerDevice(deviceId: String, consentId: String, deviceLabel: String?, idempotencyKey: String): SyncDevice {
            if (failNextRegisterWithIOException) {
                failNextRegisterWithIOException = false
                throw IOException("simulated registration network loss")
            }
            events += "register"
            return SyncDevice(deviceId, "ACTIVE", deviceLabel, "ANDROID", 1, "2026-01-01T00:00:00Z", null, null, null)
        }

        override suspend fun revokeDevice(deviceId: String, reason: String, idempotencyKey: String): SyncDevice {
            events += "revoke"
            return SyncDevice(deviceId, "REVOKED", null, "ANDROID", 1, "2026-01-01T00:00:00Z", "2026-01-02T00:00:00Z", reason, null)
        }

        override suspend fun putBlob(blobId: String, request: SyncBlobPutInput): SyncBlobMetadata = unsupported()
        override suspend fun downloadBlob(blobId: String): Pair<SyncBlobMetadata, String> = unsupported()
        override suspend fun deleteBlob(blobId: String, request: SyncBlobDeleteInput): SyncBlobMetadata = unsupported()
        override suspend fun listChanges(cursor: String?, limit: Int): SyncChangePage = unsupported()

        private fun unsupported(): Nothing = throw UnsupportedOperationException("lifecycle test does not use blob APIs")
    }
}
