package cn.edu.haut.campus.core.campusservices

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/** 共享授权缓存的档案隔离、写入失败重试与损坏保护。 */
class CampusCloudAuthWipeTest {
    @get:Rule
    val authStorage = TemporaryFolder()

    @Before
    fun isolateAuthStorage() {
        CampusCloudOidcHelper.configurePersistentAuthStorageDir(authStorage.root)
    }

    @Test
    fun localWipePreservesOtherAccountsAndRetriesAfterWriteFailure() {
        val helper = CampusCloudOidcHelper
        helper.clearScopedAuthMetadataForTest()
        val base = "https://cloud.example.test"
        fun synthetic(subject: String): String {
            val payload = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString(JSONObject().put("sub", subject).toString().toByteArray())
            return "test.$payload.test"
        }
        val first = synthetic("first")
        val other = synthetic("first-other")
        for (account in listOf(first, other)) {
            helper.recordScopedAuthMetadata(base, account, "haut", "student", 2, "binding", "consent")
            helper.recordScopedPlanProvenance(base, account, "plan", "student", 2, "binding", "consent")
        }
        val blocker = authStorage.newFolder("haut_campus_cloud_auth_confirmations_v1.json.tmp")
        assertTrue(runCatching { helper.wipeLocalAuthForAccount(authStorage.root, base, "first") }.isFailure)
        assertNotNull(helper.resolveScopedPlanProvenance(base, first, "plan"))
        assertTrue(blocker.delete())
        helper.wipeLocalAuthForAccount(authStorage.root, base, "first")
        helper.wipeLocalAuthForAccount(authStorage.root, base, "first")
        repeat(2) {
            assertEquals(null, helper.resolveScopedAuthMetadata(base, first, "haut", "student"))
            assertEquals(null, helper.resolveScopedPlanProvenance(base, first, "plan"))
            assertNotNull(helper.resolveScopedAuthMetadata(base, other, "haut", "student"))
            assertNotNull(helper.resolveScopedPlanProvenance(base, other, "plan"))
            helper.simulateAppRestartKeepPersistedAuthForTest()
        }
    }

    @Test
    fun unreadableSharedAuthStoreCannotBeReportedAsWipedOrRewritten() {
        val helper = CampusCloudOidcHelper
        helper.clearScopedAuthMetadataForTest()
        val file = File(authStorage.root, "haut_campus_cloud_auth_confirmations_v1.json")
        val damaged = """{"confirmed_auth":{"other":{}},"confirmed_plans":{},"sha256":"damaged"}"""
        file.writeText(damaged)
        assertTrue(runCatching {
            helper.wipeLocalAuthForAccount(authStorage.root, "https://cloud.example.test", "first")
        }.isFailure)
        assertEquals(damaged, file.readText())
    }
}
