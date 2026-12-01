package cn.edu.haut.campus.core.database

import androidx.room.Room
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.packages.datapack.DIS_DATAPACK_FORMAT
import cn.edu.haut.campus.core.packages.datapack.DIS_DATAPACK_SIGNATURE_SCHEME
import cn.edu.haut.campus.core.packages.datapack.DataPackTrustRoot
import cn.edu.haut.campus.core.packages.datapack.DisDatapackSignature
import cn.edu.haut.campus.core.packages.datapack.catalog.CatalogException
import cn.edu.haut.campus.core.packages.datapack.catalog.CatalogFailure
import cn.edu.haut.campus.core.packages.datapack.catalog.DataPackCatalogGet
import cn.edu.haut.campus.core.packages.datapack.catalog.DataPackCatalogResponse
import cn.edu.haut.campus.core.packages.datapack.catalog.DataPackCatalogTransport
import cn.edu.haut.campus.core.packages.manifest.PackageVersion
import java.security.KeyPairGenerator
import java.security.Signature
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import java.util.Base64
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.SQLiteMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class ContentPackCatalogUnsupportedFallbackTest {
    private lateinit var database: HautDatabase
    private lateinit var cloud: SyntheticUnsupportedCatalog
    private val scope = SchoolAccountScope(SchoolId("study"), AccountId("local-a"), ProfileId("profile-a"))
    private val sessions = SyntheticSession(scope.profileId.value)
    private val version = PackageVersion("1.0.0")

    @Before
    fun open() {
        database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), HautDatabase::class.java).build()
        cloud = SyntheticUnsupportedCatalog()
    }

    @After
    fun close() = database.close()

    @Test
    fun installedTrustedPackRemainsReadableAsStaleWhenCloudReturns501OrLegacyRouteNotFound404() = runBlocking {
        val repository = repository()
        repository.install(PACK, version)
        val online = repository.readInstalled(PACK)
        assertFalse(online.stale)
        assertEquals("合成办事步骤", online.pack.items.single().title)

        val unsupportedModes = listOf(
            UnsupportedMode.HTTP_501,
            UnsupportedMode.LEGACY_ROUTE_NOT_FOUND_404
        )
        for (mode in unsupportedModes) {
            cloud.unsupportedMode = mode

            val snapshot = repository.refresh()
            assertEquals(CatalogFailure.UNSUPPORTED, snapshot.failure)
            assertNull(snapshot.directory)
            val installed = snapshot.installed.single()
            assertEquals(PACK, installed.packId)
            assertTrue("云端不支持目录接口时已安装包应标记 stale=true ($mode)", installed.stale)
            assertTrue(installed.publisherTrusted)
            assertFalse(installed.retired)

            val content = repository.readInstalled(PACK)
            assertTrue("云端返回 $mode 时已安装可信包仍应通过验签以 stale=true 打开", content.stale)
            assertEquals(PACK, content.pack.packId)
            assertEquals("1.0.0", content.pack.version)
            assertEquals("合成办事步骤", content.pack.items.single().title)

            assertFailure(CatalogFailure.UNSUPPORTED) {
                repository.install(PACK, PackageVersion("1.0.1"))
            }
        }
    }

    @Test
    fun unsupportedFallbackStillEnforcesTrustRootSignatureRetiredAndSessionFailClosed() = runBlocking {
        val repository = repository()
        repository.install(PACK, version)
        cloud.unsupportedMode = UnsupportedMode.HTTP_501

        assertFailure(CatalogFailure.UNTRUSTED_PUBLISHER) {
            repository(trustRoot = null).readInstalled(PACK)
        }

        val beforeSession = sessions.live
        sessions.live = beforeSession.copy(generation = beforeSession.generation + 1)
        assertFailure(CatalogFailure.SESSION_CHANGED) {
            repository.readInstalled(PACK)
        }
        sessions.live = beforeSession

        cloud.authDenied = true
        assertFailure(CatalogFailure.AUTH_REQUIRED) {
            repository.readInstalled(PACK)
        }
        cloud.authDenied = false

        // 模拟本地 artifact 被篡改：即便云端返回 UNSUPPORTED，仍必须执行摘要与 Ed25519 验签并 fail-closed。
        database.openHelper.writableDatabase.execSQL(
            "UPDATE installed_content_packs SET artifact = zeroblob(length(artifact)) WHERE pack_id = ?",
            arrayOf(PACK)
        )
        assertFailure(CatalogFailure.INVALID_ARTIFACT) {
            repository.readInstalled(PACK)
        }
    }

    @Test
    fun locallyRetiredPackRemainsFailClosedEvenWhenCloudReturns501OrLegacy404() = runBlocking {
        val repository = repository()
        repository.install(PACK, version)
        cloud.retired = true
        val refreshed = repository.refresh()
        assertTrue(refreshed.installed.single().retired)

        for (mode in listOf(UnsupportedMode.HTTP_501, UnsupportedMode.LEGACY_ROUTE_NOT_FOUND_404)) {
            cloud.unsupportedMode = mode
            assertFailure(CatalogFailure.RETIRED) {
                repository.readInstalled(PACK)
            }
        }
    }

    private fun repository(
        trustRoot: DataPackTrustRoot? = cloud.trustRoot
    ) = ContentPackCatalogRepository(
        database = database,
        scope = scope,
        sessions = sessions,
        boundIdentity = sessions.live,
        trustRoot = trustRoot,
        transportFor = { _, _ -> cloud },
        clock = Clock.fixed(Instant.parse("2026-04-01T00:00:00Z"), ZoneOffset.UTC)
    )

    private suspend fun assertFailure(expected: CatalogFailure, block: suspend () -> Unit) {
        val actual = try {
            block()
            null
        } catch (error: CatalogException) {
            error.failure
        }
        assertEquals(expected, actual)
    }

    private enum class UnsupportedMode {
        NONE,
        HTTP_501,
        LEGACY_ROUTE_NOT_FOUND_404
    }

    private class SyntheticSession(profile: String) : ContentPackSessionAccess {
        var live = CampusRepository.CloudIdentitySessionSnapshot(profile, "viewer-a", 1, "synthetic-origin", "subject-a")
        override suspend fun snapshot() = live
        override suspend fun token(snapshot: CampusRepository.CloudIdentitySessionSnapshot) = "synthetic"
        override suspend fun <T> withCurrent(
            snapshot: CampusRepository.CloudIdentitySessionSnapshot,
            block: suspend () -> T
        ): T {
            if (snapshot != live) throw CatalogException(CatalogFailure.SESSION_CHANGED)
            return block()
        }
    }

    private class SyntheticUnsupportedCatalog(
        private val schoolId: String = "study",
        val packId: String = PACK
    ) : DataPackCatalogTransport {
        private val keys = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
        val trustRoot = DataPackTrustRoot(listOf(Base64.getEncoder().encodeToString(keys.public.encoded)))
        var unsupportedMode: UnsupportedMode = UnsupportedMode.NONE
        var authDenied: Boolean = false
        var retired: Boolean = false
        private val version = "1.0.0"
        private val bytes: ByteArray = Json.canonical(
            Json.parse(
                """
                {"format":"dis-datapack/v1","packId":"$packId","schoolId":"$schoolId","kind":"procedure-guide","version":"$version",
                 "sources":[{"url":"https://example.invalid/campus","title":"合成来源","retrievedAt":"2026-03-01"}],
                 "verifiedAt":"2026-03-01","reviewBy":"2026-04-01","maintainers":["fixture:publisher"],
                 "items":[{"id":"fixture","title":"合成办事步骤","steps":[{"id":"read","title":"读说明","instruction":"合成操作"}]}]}
                """.trimIndent()
            )
        ).toByteArray(Charsets.UTF_8)

        override suspend fun get(request: DataPackCatalogGet): DataPackCatalogResponse {
            if (authDenied) {
                return DataPackCatalogResponse(401, emptyMap(), ByteArray(0))
            }
            when (unsupportedMode) {
                UnsupportedMode.HTTP_501 -> return DataPackCatalogResponse(
                    501,
                    mapOf("Content-Type" to "application/json"),
                    """{"ok":false,"code":"FEATURE_NOT_ENABLED","error":{"code":"FEATURE_NOT_ENABLED","message":"Feature not enabled"}}"""
                        .toByteArray(Charsets.UTF_8)
                )
                UnsupportedMode.LEGACY_ROUTE_NOT_FOUND_404 -> {
                    val pathOnly = request.pathAndQuery.substringBefore('?')
                    return DataPackCatalogResponse(
                        404,
                        mapOf("Content-Type" to "application/json"),
                        """{"ok":false,"code":"NOT_FOUND","error":{"code":"NOT_FOUND","message":"Route not found: GET $pathOnly"}}"""
                            .toByteArray(Charsets.UTF_8)
                    )
                }
                UnsupportedMode.NONE -> Unit
            }
            val path = "/api/v1/content-packs/$packId/versions/$version"
            val sha = Digests.sha256Hex(bytes)
            return when {
                request.pathAndQuery.startsWith("/api/v1/content-packs?school_id=$schoolId&") -> {
                    val items = if (retired) "[]" else
                        """[{"pack_id":"$packId","school_id":"$schoolId","kind":"procedure-guide","artifact_format":"$DIS_DATAPACK_FORMAT","latest_version":"$version","title":"合成目录","review_by":"2026-04-01"}]"""
                    json("CONTENT_PACKS_LISTED", items)
                }
                request.pathAndQuery == path -> json("CONTENT_PACK_VERSION_OK", details(path, sha))
                request.pathAndQuery == "$path/download" -> DataPackCatalogResponse(
                    200,
                    mapOf(
                        "Content-Type" to "application/octet-stream",
                        "X-Content-Pack-Artifact-Sha256" to sha,
                        "X-Content-Pack-Format" to DIS_DATAPACK_FORMAT,
                        "X-Content-Pack-Version" to version
                    ),
                    bytes.copyOf()
                )
                else -> DataPackCatalogResponse(404, emptyMap(), ByteArray(0))
            }
        }

        private fun details(path: String, sha: String): String {
            val payload = DisDatapackSignature.payloadForCanonicalBytes(bytes)
            val value = Signature.getInstance("Ed25519").run {
                initSign(keys.private)
                update(payload)
                Base64.getEncoder().encodeToString(sign())
            }
            val fingerprint = trustRoot.fingerprints.single()
            val payloadDigest = Digests.sha256Hex(payload)
            val lifecycle = if (retired) "RETIRED" else "PUBLISHED"
            return """
                {"pack_id":"$packId","school_id":"$schoolId","kind":"procedure-guide","artifact_format":"$DIS_DATAPACK_FORMAT",
                 "version":"$version","lifecycle_status":"$lifecycle","artifact_sha256":"$sha","artifact_size_bytes":${bytes.size},
                 "signature":{"algorithm":"Ed25519","scheme":"$DIS_DATAPACK_SIGNATURE_SCHEME","public_key_fingerprint":"$fingerprint",
                              "value":"$value","signed_payload_sha256":"$payloadDigest"},
                 "verification_level":"UNVERIFIED","verified_at":"2026-03-01","review_by":"2026-04-01",
                 "sources":[{"url":"https://example.invalid/campus","title":"合成来源","retrieved_at":"2026-03-01"}],
                 "maintainers":["fixture:publisher"],"download_path":"$path/download","min_host_api":null,"min_app_version_code":null}
            """.trimIndent()
        }

        private fun json(code: String, data: String) = DataPackCatalogResponse(
            200,
            mapOf("Content-Type" to "application/json"),
            """{"ok":true,"code":"$code","data":$data,"meta":{"next_cursor":null}}""".toByteArray(Charsets.UTF_8)
        )
    }

    private companion object {
        const val PACK = "study.procedures"
    }
}
