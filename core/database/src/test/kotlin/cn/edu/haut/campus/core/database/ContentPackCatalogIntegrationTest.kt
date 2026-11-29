package cn.edu.haut.campus.core.database

import androidx.room.Room
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.VerificationLevel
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
import java.io.IOException
import java.security.KeyPairGenerator
import java.security.Signature
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Base64
import kotlinx.coroutines.runBlocking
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
import org.robolectric.annotation.SQLiteMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
@SQLiteMode(SQLiteMode.Mode.NATIVE)
class ContentPackCatalogIntegrationTest {
    private lateinit var database: HautDatabase
    private lateinit var cloud: SyntheticCatalog
    private val scope = SchoolAccountScope(SchoolId("study"), AccountId("local-a"), ProfileId("profile-a"))
    private val sessions = SyntheticSession(scope.profileId.value)
    private val version = PackageVersion("1.0.0")

    @Before
    fun open() {
        database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), HautDatabase::class.java).build()
        cloud = SyntheticCatalog()
    }

    @After
    fun close() = database.close()

    @Test
    fun installsSignedBytesAndSurvivesOfflineThenDisablesRetiredVersion() = runBlocking {
        val repository = repository()
        assertEquals(version, repository.refresh().directory!!.entries.single().latestVersion)
        repository.install(PACK, version)
        val online = repository.refresh().installed.single()
        assertFalse(online.stale)
        assertFalse(online.reviewDue)
        assertEquals(VerificationLevel.UNVERIFIED, online.provenance.trust)
        assertEquals(scope.accountId, online.provenance.accountId)
        assertEquals(scope.schoolId, online.provenance.schoolId)
        assertEquals("合成办事步骤", repository.readInstalled(PACK).pack.items.single().title)
        assertEquals(cloud.bytes.size, cloud.requests.single { it.pathAndQuery.endsWith("/download") }.maxBytes)

        cloud.denied = true
        assertFailure(CatalogFailure.AUTH_REQUIRED) { repository.refresh() }
        assertFailure(CatalogFailure.AUTH_REQUIRED) { repository.readInstalled(PACK) }
        cloud.denied = false
        cloud.offline = true
        val offline = repository(day = "2026-04-02").refresh()
        assertEquals(CatalogFailure.UNAVAILABLE, offline.failure)
        assertTrue(offline.installed.single().stale)
        assertTrue(offline.installed.single().reviewDue)
        assertEquals(LocalDate.parse("2026-04-01"), offline.installed.single().reviewBy)
        val cached = repository(day = "2026-04-02").readInstalled(PACK)
        assertTrue(cached.stale)
        assertTrue(cached.reviewDue)

        cloud.offline = false
        cloud.retired = true
        assertFailure(CatalogFailure.RETIRED) { repository.readInstalled(PACK) }
        val retired = repository.refresh().installed.single()
        assertTrue(retired.retired)
        assertFalse(retired.stale)
        assertFailure(CatalogFailure.RETIRED) { repository.readInstalled(PACK) }
        cloud.offline = true
        assertTrue(repository.refresh().installed.single().retired)
        cloud.offline = false
        cloud.retired = false
        assertFailure(CatalogFailure.VERSION_CONFLICT) { repository.install(PACK, version) }
        cloud.publish("1.0.1")
        repository.install(PACK, PackageVersion("1.0.1"))
        cloud.publish("1.0.0")
        assertFailure(CatalogFailure.VERSION_CONFLICT) { repository.install(PACK, version) }
        assertEquals("1.0.1", repository.readInstalled(PACK).pack.version)
    }

    @Test
    fun rejectsWrongSchoolUntrustedPublisherAndMismatchedDownloadBeforeRoomWrites() = runBlocking {
        val repository = repository()
        assertFailure(CatalogFailure.ACCESS_DENIED) { repository.install("other.procedures", version) }
        assertTrue(cloud.requests.isEmpty())

        cloud.replySchool = "other"
        assertFailure(CatalogFailure.INVALID_RESPONSE) { repository.install(PACK, version) }
        cloud.replySchool = "study"
        assertFailure(CatalogFailure.UNTRUSTED_PUBLISHER) { repository(trustRoot = null).install(PACK, version) }
        assertTrue(cloud.requests.none { it.pathAndQuery.endsWith("/download") })

        cloud.headerMatches = false
        assertFailure(CatalogFailure.INVALID_ARTIFACT) { repository.install(PACK, version) }
        cloud.headerMatches = true
        cloud.bodyMatches = false
        assertFailure(CatalogFailure.INVALID_ARTIFACT) { repository.install(PACK, version) }
        cloud.bodyMatches = true
        cloud.invalidSignature = true
        assertFailure(CatalogFailure.INVALID_ARTIFACT) { repository.install(PACK, version) }
        cloud.invalidSignature = false
        cloud.wireReviewBy = "2026-05-01"
        assertFailure(CatalogFailure.INVALID_ARTIFACT) { repository.install(PACK, version) }
        assertTrue(repository.refresh().installed.isEmpty())
    }

    @Test
    fun observesRetirementAtFinalCheckAndIgnoresOlderCloudGeneration() = runBlocking {
        val repository = repository()
        cloud.afterDownload = { cloud.retired = true }
        assertFailure(CatalogFailure.RETIRED) { repository.install(PACK, version) }
        assertTrue(repository.refresh().installed.isEmpty())

        cloud.retired = false
        val before = sessions.live
        cloud.afterDownload = { sessions.live = before.copy(generation = before.generation + 1) }
        assertFailure(CatalogFailure.SESSION_CHANGED) { repository.install(PACK, version) }
        assertFailure(CatalogFailure.SESSION_CHANGED) { repository.refresh() }
        cloud.afterDownload = {}
        val current = repository()
        assertTrue(current.refresh().installed.isEmpty())
        current.install(PACK, version)
        cloud.downloadRetired = true
        assertFailure(CatalogFailure.RETIRED) { current.install(PACK, version) }
        assertFailure(CatalogFailure.RETIRED) { current.readInstalled(PACK) }
    }

    @Test
    fun partitionsRoomByProfileAndCloudAuthorityAndErasesOnlyTheTargetProfile() = runBlocking {
        val repository = repository()
        repository.install(PACK, version)
        val cloudA = sessions.live
        sessions.live = cloudA.copy(cloudUserId = "viewer-b", generation = 2)
        assertTrue(repository().refresh().installed.isEmpty())
        assertFailure(CatalogFailure.SESSION_CHANGED) { repository.readInstalled(PACK) }

        val profileB = scope.copy(profileId = ProfileId("profile-b"), accountId = AccountId("local-b"))
        val other = repository(scope = profileB, sessions = SyntheticSession(profileB.profileId.value))
        other.install(PACK, version)
        sessions.live = cloudA.copy(generation = 3)
        assertEquals(version, repository().refresh().installed.single().version)
        assertEquals(1, database.installedContentPackDao().clearProfile(scope.profileId.value))
        assertTrue(repository().refresh().installed.isEmpty())
        assertEquals(version, other.refresh().installed.single().version)
    }

    @Test
    fun productionEraseClearsFirstProfileDuringDownloadAndKeepsSecondProfile() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val first = RepairTestFixture.create(context, "profile_pack_erase_a")
        val second = RepairTestFixture.create(context, "profile_pack_erase_b")
        try {
            val catalog = SyntheticCatalog("haut", "haut.synthetic-procedures")
            val firstRepository = connectFixture(first, catalog)
            val secondRepository = connectFixture(second, catalog)
            firstRepository.install(catalog.packId, version)
            secondRepository.install(catalog.packId, version)
            assertEquals(1, countInstalled(first))
            assertEquals(1, countInstalled(second))

            catalog.afterDownload = { first.repository.profileDataWiper.wipeAllPersonalData() }
            assertFailure(CatalogFailure.SESSION_CHANGED) { firstRepository.install(catalog.packId, version) }
            assertEquals(0, countInstalled(first))
            assertEquals(1, countInstalled(second))
            assertEquals(catalog.packId, secondRepository.readInstalled(catalog.packId).pack.packId)
        } finally {
            second.close()
            first.close()
        }
    }

    private suspend fun connectFixture(
        fixture: RepairTestFixture,
        catalog: SyntheticCatalog
    ): ContentPackCatalogRepository {
        val profile = fixture.profile.id
        fixture.database.cloudAndParcelDao().upsertCloudIdentityBinding(
            CloudIdentityBindingEntity(profile, "viewer-" + profile, "synthetic-issuer", "subject-" + profile,
                "合成账号", 0L, linkedAtEpochMillis = 1L, updatedAtEpochMillis = 1L)
        )
        val identity = fixture.repository.cloudIdentityRepository
        val access = object : ContentPackSessionAccess {
            override suspend fun snapshot() = identity.snapshotCloudIdentitySession()
            override suspend fun token(snapshot: CampusRepository.CloudIdentitySessionSnapshot) = "synthetic"
            override suspend fun <T> withCurrent(
                snapshot: CampusRepository.CloudIdentitySessionSnapshot,
                block: suspend () -> T
            ): T = identity.withCloudIdentityCommit(snapshot) { Result.success(block()) }?.getOrThrow()
                ?: throw CatalogException(CatalogFailure.SESSION_CHANGED)
        }
        return ContentPackCatalogRepository(
            fixture.database, fixture.repository.currentAccountScope, access,
            access.snapshot(), catalog.trustRoot, { _, _ -> catalog },
            Clock.fixed(Instant.parse("2026-04-01T00:00:00Z"), ZoneOffset.UTC)
        )
    }

    private fun countInstalled(fixture: RepairTestFixture): Int =
        fixture.database.openHelper.readableDatabase.query("SELECT COUNT(*) FROM installed_content_packs").use {
            check(it.moveToFirst())
            it.getInt(0)
        }

    private fun repository(
        day: String = "2026-04-01",
        scope: SchoolAccountScope = this.scope,
        sessions: SyntheticSession = this.sessions,
        trustRoot: DataPackTrustRoot? = cloud.trustRoot
    ) = ContentPackCatalogRepository(
        database, scope, sessions, sessions.live, trustRoot, { _, _ -> cloud },
        Clock.fixed(Instant.parse(day + "T00:00:00Z"), ZoneOffset.UTC)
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

    private class SyntheticCatalog(
        private val schoolId: String = "study",
        val packId: String = "study.procedures"
    ) : DataPackCatalogTransport {
        private val keys = KeyPairGenerator.getInstance("Ed25519").generateKeyPair()
        val trustRoot = DataPackTrustRoot(listOf(Base64.getEncoder().encodeToString(keys.public.encoded)))
        val requests = mutableListOf<DataPackCatalogGet>()
        var offline = false
        var denied = false
        var retired = false
        var downloadRetired = false
        var replySchool = schoolId
        var headerMatches = true
        var bodyMatches = true
        var invalidSignature = false
        var wireReviewBy = "2026-04-01"
        var afterDownload: suspend () -> Unit = {}
        private var version = "1.0.0"
        lateinit var bytes: ByteArray
            private set

        init {
            publish(version)
        }

        fun publish(next: String) {
            version = next
            bytes = Json.canonical(Json.parse(
                """
                {"format":"dis-datapack/v1","packId":"$packId","schoolId":"$schoolId","kind":"procedure-guide","version":"$version",
                 "sources":[{"url":"https://example.invalid/campus","title":"合成来源","retrievedAt":"2026-03-01"}],
                 "verifiedAt":"2026-03-01","reviewBy":"2026-04-01","maintainers":["fixture:publisher"],
                 "items":[{"id":"fixture","title":"合成办事步骤","steps":[{"id":"read","title":"读说明","instruction":"合成操作"}]}]}
                """.trimIndent()
            )).toByteArray(Charsets.UTF_8)
        }

        override suspend fun get(request: DataPackCatalogGet): DataPackCatalogResponse {
            if (offline) throw IOException("合成离线")
            if (denied) return DataPackCatalogResponse(401, emptyMap(), ByteArray(0))
            requests += request
            val path = "/api/v1/content-packs/$packId/versions/$version"
            val sha = Digests.sha256Hex(bytes)
            return when {
                request.pathAndQuery.startsWith("/api/v1/content-packs?school_id=$schoolId&") -> {
                    val items = if (retired) "[]" else
                        """[{"pack_id":"$packId","school_id":"$replySchool","kind":"procedure-guide","artifact_format":"$DIS_DATAPACK_FORMAT","latest_version":"$version","title":"合成目录","review_by":"$wireReviewBy"}]"""
                    json("CONTENT_PACKS_LISTED", items)
                }
                request.pathAndQuery == path -> json("CONTENT_PACK_VERSION_OK", details(path, sha))
                request.pathAndQuery == "$path/download" -> download(sha)
                else -> DataPackCatalogResponse(404, emptyMap(), ByteArray(0))
            }
        }

        private suspend fun download(sha: String): DataPackCatalogResponse {
            if (downloadRetired) return DataPackCatalogResponse(
                410, mapOf("Content-Type" to "application/json"),
                """{"ok":false,"code":"CONTENT_PACK_VERSION_RETIRED"}""".toByteArray(Charsets.UTF_8)
            )
            val responseBody = if (bodyMatches) bytes.copyOf() else bytes.copyOf().also { it[0] = 0 }
            afterDownload()
            return DataPackCatalogResponse(200, mapOf(
                "Content-Type" to "application/octet-stream",
                "X-Content-Pack-Artifact-Sha256" to if (headerMatches) sha else "0".repeat(64),
                "X-Content-Pack-Format" to DIS_DATAPACK_FORMAT,
                "X-Content-Pack-Version" to version
            ), responseBody)
        }

        private fun details(path: String, sha: String): String {
            val payload = DisDatapackSignature.payloadForCanonicalBytes(bytes)
            val value = Signature.getInstance("Ed25519").run {
                initSign(keys.private)
                update(if (invalidSignature) payload + byteArrayOf(0) else payload)
                Base64.getEncoder().encodeToString(sign())
            }
            val fingerprint = trustRoot.fingerprints.single()
            val payloadDigest = Digests.sha256Hex(payload)
            val size = bytes.size
            val lifecycle = if (retired) "RETIRED" else "PUBLISHED"
            return """
                {"pack_id":"$packId","school_id":"$replySchool","kind":"procedure-guide","artifact_format":"$DIS_DATAPACK_FORMAT",
                 "version":"$version","lifecycle_status":"$lifecycle","artifact_sha256":"$sha","artifact_size_bytes":$size,
                 "signature":{"algorithm":"Ed25519","scheme":"$DIS_DATAPACK_SIGNATURE_SCHEME","public_key_fingerprint":"$fingerprint",
                              "value":"$value","signed_payload_sha256":"$payloadDigest"},
                 "verification_level":"UNVERIFIED","verified_at":"2026-03-01","review_by":"$wireReviewBy",
                 "sources":[{"url":"https://example.invalid/campus","title":"合成来源","retrieved_at":"2026-03-01"}],
                 "maintainers":["fixture:publisher"],"download_path":"$path/download","min_host_api":null,"min_app_version_code":null}
            """.trimIndent()
        }

        private fun json(code: String, data: String) = DataPackCatalogResponse(
            200, mapOf("Content-Type" to "application/json"),
            """{"ok":true,"code":"$code","data":$data,"meta":{"next_cursor":null}}""".toByteArray(Charsets.UTF_8)
        )
    }

    private companion object {
        const val PACK = "study.procedures"
    }
}
