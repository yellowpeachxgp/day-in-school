package cn.edu.haut.campus.core.database

import androidx.room.Room
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/**
 * A2 身份世代守卫 + A3 云端 FIRE 仅同步 + A4 私信幂等键回归：
 * 全部使用可控假传输（可挂起闩锁），零真实网络。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class CloudIdentityPrivacyRegressionTest {
    private lateinit var database: HautDatabase
    private lateinit var dao: CloudAndParcelDao

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            HautDatabase::class.java
        ).allowMainThreadQueries().build()
        dao = database.cloudAndParcelDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private fun buildInMemoryTestRepo(profileSeed: String): CampusRepository {
        val context = RuntimeEnvironment.getApplication()
        val dataStoreFile = java.io.File.createTempFile("idguard_test_${profileSeed}_", ".preferences_pb")
        dataStoreFile.deleteOnExit()
        val testDataStore = androidx.datastore.preferences.core.PreferenceDataStoreFactory.create(
            scope = kotlinx.coroutines.CoroutineScope(
                kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Unconfined
            ),
            produceFile = { dataStoreFile }
        )
        val keysMap = java.util.concurrent.ConcurrentHashMap<String, javax.crypto.SecretKey>()
        val storageMap = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()
        val vault = AcademicCredentialVault(
            keys = object : AcademicCredentialKeyProvider {
                override fun existing(scope: AcademicCredentialScope) = keysMap[scope.storageKey]
                override fun getOrCreate(scope: AcademicCredentialScope) = keysMap.getOrPut(scope.storageKey) {
                    val kg = javax.crypto.KeyGenerator.getInstance("AES")
                    kg.init(256)
                    kg.generateKey()
                }
                override fun delete(scope: AcademicCredentialScope) { keysMap.remove(scope.storageKey) }
            },
            storage = object : AcademicCredentialStorage {
                override fun read(scope: AcademicCredentialScope) = storageMap[scope.storageKey]
                override fun write(scope: AcademicCredentialScope, envelope: ByteArray) { storageMap[scope.storageKey] = envelope }
                override fun delete(scope: AcademicCredentialScope) { storageMap.remove(scope.storageKey) }
            }
        )
        val storage = isolatedAccountStoragePartition("prof_$profileSeed")
        return CampusRepository(
            appContext = context,
            database = database,
            preferences = testDataStore,
            accountProfile = AccountProfileEntity(
                id = "prof_$profileSeed",
                accountId = "acct_$profileSeed",
                schoolId = "haut",
                schoolName = "河南工业大学",
                province = "河南省",
                city = "郑州市",
                campusId = "lianhuajie",
                campusName = "莲花街校区",
                timeZoneId = "Asia/Shanghai",
                label = "测试身份_$profileSeed",
                isLegacy = false,
                databaseName = storage.databaseName,
                preferencesName = storage.preferencesName,
                createdAtEpochMs = 1_000L
            ),
            academicCredentialVaultOverride = vault
        ).also { it.activateSession(1L) }
    }

    private fun testCloudJwt(sub: String): String {
        val header = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"alg":"HS256","typ":"JWT"}""".toByteArray())
        val payload = java.util.Base64.getUrlEncoder().withoutPadding()
            .encodeToString("""{"sub":"$sub","exp":4102444800}""".toByteArray())
        return "ctseal1:$header.$payload.sig"
    }

    private fun loginProfile(
        cloudUserId: String,
        jwt: String,
        peach: Long = 50_000L,
        displayName: String = "用户"
    ) = cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile(
        cloudUserId = cloudUserId,
        ssoIssuer = "https://auth.yellowpeachxgp.com",
        ssoSubject = "sub_$cloudUserId",
        displayName = displayName,
        peachBalanceMicropeach = peach,
        holdSupported = false,
        accessToken = jwt,
        refreshToken = "ctseal1:ref_$cloudUserId",
        linkedAtEpochMillis = 3_000L
    )

    private fun syncPayloadFor(cloudUserId: String, displayName: String, peach: Double): String = """
        {"ok":true,"data":{"auth_version":1,
          "user":{"cloud_user_id":"$cloudUserId","display_name":"$displayName"},
          "wallet":{"peach_balance":$peach},
          "school_bindings":[],"reservation_jobs":[],"orders":[],"parcels":[]}}
    """.trimIndent()

    // ---------- A2: 世代守卫 ----------

    @Test
    fun `identity snapshot currency detects switch unlink relogin and base url change`() = runBlocking {
        val repo = buildInMemoryTestRepo("snap_currency")
        val jwtA = testCloudJwt("cloud_user_A")
        repo.cloudHttpTransportForTest = { _, _, _, _, _ -> """{"ok":true,"data":{}}""" }

        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile("cloud_user_A", jwtA, displayName = "User A"))
        val s1 = repo.cloudIdentityRepository.snapshotCloudIdentitySession()!!
        assertTrue(repo.cloudIdentityRepository.isCloudIdentitySnapshotCurrent(s1))

        // 同账号重新登录也推进世代 -> 旧快照失效（ABA 防护核心）
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile("cloud_user_A", jwtA, peach = 60_000L, displayName = "User A"))
        assertFalse(repo.cloudIdentityRepository.isCloudIdentitySnapshotCurrent(s1))
        val s2 = repo.cloudIdentityRepository.snapshotCloudIdentitySession()!!
        assertTrue(repo.cloudIdentityRepository.isCloudIdentitySnapshotCurrent(s2))

        // 换 base-url -> 旧快照失效
        repo.campusServicesRepository.updateNetworkProxyConfig(
            cn.edu.haut.campus.core.model.NetworkProxyConfig(
                customCloudApiBaseUrl = "https://mirror.example.com"
            )
        )
        assertFalse(repo.cloudIdentityRepository.isCloudIdentitySnapshotCurrent(s2))
        val s3 = repo.cloudIdentityRepository.snapshotCloudIdentitySession()!!
        assertTrue(repo.cloudIdentityRepository.isCloudIdentitySnapshotCurrent(s3))

        // 解绑 -> 快照失效且绑定消失
        assertEquals(CloudUnlinkResult.COMPLETED, repo.confirmCloudUnlinkForTest())
        assertFalse(repo.cloudIdentityRepository.isCloudIdentitySnapshotCurrent(s3))
        assertNull(repo.cloudIdentityRepository.snapshotCloudIdentitySession())
        assertNull(dao.getCloudIdentityBindingSnapshot())

        // ABA 重绑同账号 -> 全新世代，此前任何快照都失效
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile("cloud_user_A", jwtA, displayName = "User A"))
        assertFalse(repo.cloudIdentityRepository.isCloudIdentitySnapshotCurrent(s1))
        assertFalse(repo.cloudIdentityRepository.isCloudIdentitySnapshotCurrent(s2))
        assertFalse(repo.cloudIdentityRepository.isCloudIdentitySnapshotCurrent(s3))
        val s4 = repo.cloudIdentityRepository.snapshotCloudIdentitySession()!!
        assertTrue(repo.cloudIdentityRepository.isCloudIdentitySnapshotCurrent(s4))
        repo.cloudHttpTransportForTest = null
    }

    @Test
    fun `mid-sync account switch drops stale write and never overwrites new binding`() = runBlocking {
        val repo = buildInMemoryTestRepo("mid_sync_ab")
        val jwtA = testCloudJwt("cloud_user_A")
        val jwtB = testCloudJwt("cloud_user_B")
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val gateOnce = AtomicBoolean(true)
        repo.cloudHttpTransportForTest = { method, url, _, token, _ ->
            if (method == "POST" && url.endsWith("/api/v1/sync/snapshot") &&
                token == jwtA && gateOnce.compareAndSet(true, false)
            ) {
                entered.countDown()
                release.await(30, TimeUnit.SECONDS)
            }
            when {
                method == "POST" && url.endsWith("/api/v1/sync/snapshot") ->
                    if (token == jwtA) syncPayloadFor("cloud_user_A", "User A", 33.0)
                    else syncPayloadFor("cloud_user_B", "User B", 9.0)
                else -> """{"ok":true,"data":{}}"""
            }
        }
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile("cloud_user_A", jwtA, displayName = "User A"))
        val inFlight = async(Dispatchers.IO) { repo.syncOrchestrator.syncWithCampusCloud() }
        assertTrue("A 同步应在传输层挂起", entered.await(10, TimeUnit.SECONDS))

        // 同步响应在途期间 A -> B：登录 B 推进世代
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile("cloud_user_B", jwtB, peach = 40_000L, displayName = "User B"))
        release.countDown()
        inFlight.await()

        // A 的迟到响应必须被丢弃；最终绑定为 B 且余额来自 B 自己的响应/登录值
        withTimeout(10_000) {
            while (dao.getCloudIdentityBindingSnapshot()?.peachBalanceMicropeach != 90_000L &&
                dao.getCloudIdentityBindingSnapshot()?.peachBalanceMicropeach != 40_000L
            ) {
                delay(30)
            }
        }
        val finalBinding = dao.getCloudIdentityBindingSnapshot()!!
        assertEquals("cloud_user_B", finalBinding.cloudUserId)
        assertEquals("User B", finalBinding.displayName)
        assertNotEquals(330_000L, finalBinding.peachBalanceMicropeach)
        repo.cloudHttpTransportForTest = null
    }

    @Test
    fun `mid-sync unlink drops stale write without resurrecting binding row`() = runBlocking {
        val repo = buildInMemoryTestRepo("mid_sync_unlink")
        val jwtA = testCloudJwt("cloud_user_A")
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val gateOnce = AtomicBoolean(true)
        repo.cloudHttpTransportForTest = { method, url, _, token, _ ->
            if (method == "POST" && url.endsWith("/api/v1/sync/snapshot") &&
                token == jwtA && gateOnce.compareAndSet(true, false)
            ) {
                entered.countDown()
                release.await(30, TimeUnit.SECONDS)
            }
            when {
                method == "POST" && url.endsWith("/api/v1/sync/snapshot") ->
                    syncPayloadFor("cloud_user_A", "User A", 33.0)
                else -> """{"ok":true,"data":{}}"""
            }
        }
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile("cloud_user_A", jwtA, displayName = "User A"))
        val inFlight = async(Dispatchers.IO) { repo.syncOrchestrator.syncWithCampusCloud() }
        assertTrue(entered.await(10, TimeUnit.SECONDS))

        assertEquals(CloudUnlinkResult.COMPLETED, repo.confirmCloudUnlinkForTest())
        release.countDown()
        inFlight.await()

        // 迟到响应绝不可 INSERT 复活已解绑的绑定行
        delay(300)
        assertNull(dao.getCloudIdentityBindingSnapshot())
        repo.cloudHttpTransportForTest = null
    }

    @Test
    fun `wallet refresh write-back is generation guarded after mid-flight unlink and ABA relogin`() = runBlocking {
        val repo = buildInMemoryTestRepo("wallet_guard")
        val jwtA = testCloudJwt("cloud_user_A")
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val gateOnce = AtomicBoolean(true)
        repo.cloudHttpTransportForTest = { method, url, _, _, _ ->
            when {
                url.endsWith("/api/v1/sync/snapshot") -> """{"ok":false,"error":{"code":"OFFLINE"}}"""
                method == "GET" && url.endsWith("/api/v1/me/wallet") -> {
                    if (gateOnce.compareAndSet(true, false)) {
                        entered.countDown()
                        release.await(30, TimeUnit.SECONDS)
                    }
                    """{"ok":true,"data":{"peach_balance":77.0}}"""
                }
                else -> """{"ok":true,"data":{}}"""
            }
        }
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile("cloud_user_A", jwtA, displayName = "User A"))
        val refresh = async(Dispatchers.IO) { repo.cloudIdentityRepository.refreshXpeachWalletBalance() }
        assertTrue(entered.await(10, TimeUnit.SECONDS))

        // 响应在途期间解绑 -> 余额写回被丢弃，绑定行不可复活
        assertEquals(CloudUnlinkResult.COMPLETED, repo.confirmCloudUnlinkForTest())
        release.countDown()
        refresh.await()
        delay(300)
        assertNull(dao.getCloudIdentityBindingSnapshot())

        // ABA：重绑同账号 -> 旧世代响应同样不得写回
        gateOnce.set(true)
        val entered2 = CountDownLatch(1)
        val release2 = CountDownLatch(1)
        repo.cloudHttpTransportForTest = { method, url, _, _, _ ->
            when {
                url.endsWith("/api/v1/sync/snapshot") -> """{"ok":false}"""
                method == "GET" && url.endsWith("/api/v1/me/wallet") -> {
                    if (gateOnce.compareAndSet(true, false)) {
                        entered2.countDown()
                        release2.await(30, TimeUnit.SECONDS)
                    }
                    """{"ok":true,"data":{"peach_balance":88.0}}"""
                }
                else -> """{"ok":true,"data":{}}"""
            }
        }
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile("cloud_user_A", jwtA, peach = 11_000L, displayName = "User A"))
        val refresh2 = async(Dispatchers.IO) { repo.cloudIdentityRepository.refreshXpeachWalletBalance() }
        assertTrue(entered2.await(10, TimeUnit.SECONDS))
        assertEquals(CloudUnlinkResult.COMPLETED, repo.confirmCloudUnlinkForTest())
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile("cloud_user_A", jwtA, peach = 11_000L, displayName = "User A"))
        release2.countDown()
        refresh2.await()
        delay(300)
        // ABA 后旧世代 88.0 写回必须被丢弃，余额保持登录时 11_000
        val binding = dao.getCloudIdentityBindingSnapshot()!!
        assertEquals("cloud_user_A", binding.cloudUserId)
        assertEquals(11_000L, binding.peachBalanceMicropeach)
        repo.cloudHttpTransportForTest = null
    }

    // ---------- A3: 云端托管 FIRE 绝不本地派发 ----------

    private fun armedCloudPlan(id: String, owner: String, jobId: String = "job_srv_1") = LibraryBookingPlanEntity(
        id = id,
        schoolId = "haut",
        executionMode = "CLOUD_HOSTED",
        targetLocalDate = "2026-11-26",
        targetLocalTime = "07:00:00",
        timezoneId = "Asia/Shanghai",
        precheckAtEpochMillis = 1_000L,
        finalCheckAtEpochMillis = 2_000L,
        fireAtEpochMillis = 3_000L,
        precheckStatus = "PRECHECK_OK",
        finalCheckStatus = "FINAL_CHECK_OK",
        fireStatus = "ARMED",
        preferredAreaName = "五层中区",
        preferredSeatLabel = "05桌 A座",
        allowAlternativeSeat = true,
        cloudJobId = jobId,
        externalBookingId = null,
        evidenceSha256 = null,
        priceMicropeach = 10_000L,
        paymentState = "DEBIT_PENDING",
        status = "FINAL_CHECK_OK",
        stateVersion = 1,
        generation = 1,
        lastDiagnosticMessage = "云端托管中",
        createdAtEpochMillis = 500L,
        updatedAtEpochMillis = 2_000L,
        ownerCloudUserId = owner,
        ownerStudentId = null
    )

    @Test
    fun `scheduled cloud fire leaves server-owned plans read-only`() = runBlocking {
        val repo = buildInMemoryTestRepo("cloud_fire_sync_only")
        val jwtA = testCloudJwt("cloud_user_A")
        val calls = java.util.concurrent.CopyOnWriteArrayList<String>()
        repo.cloudHttpTransportForTest = { method, url, _, token, _ ->
            calls.add("$method $url")
            when {
                method == "POST" && url.endsWith("/api/v1/sync/snapshot") ->
                    syncPayloadFor("cloud_user_A", "User A", 5.0)
                else -> """{"ok":true,"data":{}}"""
            }
        }
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile("cloud_user_A", jwtA, displayName = "User A"))
        dao.upsertLibraryBookingPlan(armedCloudPlan("plan_cloud_1", "cloud_user_A"))
        delay(300)
        calls.clear()
        val updated = repo.libraryBookingExecutionEngine.advanceBookingPlanStageAt(
            planId = "plan_cloud_1",
            stage = cn.edu.haut.campus.core.campusservices.TripleScheduleStage.FIRE
        ).getOrThrow()

        assertTrue(calls.isEmpty())
        val latest = dao.getLibraryBookingPlanById("plan_cloud_1")!!
        assertFalse("cloud plan must not enter local DISPATCH_INTENT", latest.fireStatus.startsWith("DISPATCH_INTENT"))
        assertNotEquals("EXECUTING", latest.status)
        assertEquals(latest.status, updated.status)
        repo.cloudHttpTransportForTest = null
    }

    @Test
    fun `cloud fire for foreign-owned plan does not even sync`() = runBlocking {
        val repo = buildInMemoryTestRepo("cloud_fire_foreign")
        val jwtB = testCloudJwt("cloud_user_B")
        val calls = java.util.concurrent.CopyOnWriteArrayList<String>()
        repo.cloudHttpTransportForTest = { method, url, _, _, _ ->
            calls.add("$method $url")
            """{"ok":true,"data":{}}"""
        }
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile("cloud_user_B", jwtB, displayName = "User B"))
        dao.upsertLibraryBookingPlan(armedCloudPlan("plan_cloud_foreign", "cloud_user_A"))
        // 登录触发的后台同步不属于本次断言范围：清空后再走 FIRE 定时入口
        delay(300)
        calls.clear()

        repo.libraryBookingExecutionEngine.advanceBookingPlanStageAt(
            planId = "plan_cloud_foreign",
            stage = cn.edu.haut.campus.core.campusservices.TripleScheduleStage.FIRE
        )
        assertTrue(calls.none { it.contains("execute-now") })
        assertTrue(calls.none { it.contains("/api/v1/sync/snapshot") })
        val latest = dao.getLibraryBookingPlanById("plan_cloud_foreign")!!
        assertEquals("FINAL_CHECK_OK", latest.status)
        repo.cloudHttpTransportForTest = null
    }

    @Test
    fun `explicit cloud execute-now requires a trusted school permission`() = runBlocking {
        val repo = buildInMemoryTestRepo("execute_now_gate")
        dao.upsertLibraryBookingPlan(armedCloudPlan("plan_cloud_1", "cloud_user_A"))
        assertTrue(repo.libraryBookingExecutionEngine.executeCloudBookingPlanNow("plan_cloud_1").isFailure)
        assertEquals("FINAL_CHECK_OK", dao.getLibraryBookingPlanById("plan_cloud_1")?.status)
    }

    @Test
    fun momentsSameOwnerSeesRemoteDeletionAndFailedReceiptsKeepLocalState() = runBlocking {
        val repo = buildInMemoryTestRepo("moments_owner")
        val owner = "moments_owner"
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile(owner, testCloudJwt(owner)))
        val owned = """{"id":"p","title":"钥匙","is_owner":true,"viewer_role":"OWNER","status":"OPEN"}"""
        var remote = """{"ok":true,"data":{"posts":[$owned]}}"""
        var receipt = """{"ok":false,"code":"FORBIDDEN"}"""
        val sent = mutableListOf<String>()
        repo.cloudHttpTransportForTest = { method, url, body, _, _ ->
            when {
                method == "GET" && url.endsWith("/moments/snapshot") -> remote
                method == "POST" && url.endsWith("/moments/posts/p/action") -> {
                    sent.add(org.json.JSONObject(checkNotNull(body)).getString("action"))
                    receipt
                }
                else -> error("意外的互助请求")
            }
        }
        val moments = repo.momentsRepository
        suspend fun cached() = repo.campusServicesRepository.preferencesFlow.first().campusMomentsSnapshot
        assertEquals(setOf("p"), moments.refreshCampusMomentsSnapshot(true).getOrThrow().myPostIds)
        assertTrue(moments.toggleMomentsPostResolved("p", false).isFailure)
        assertFalse(cached().posts.single().isResolved)
        receipt = """{"ok":true,"data":{"id":"p","status":"RESOLVED"}}"""
        assertTrue(moments.toggleMomentsPostResolved("p", false).getOrThrow())
        assertTrue(cached().posts.single().isResolved)
        assertTrue(moments.toggleMomentsPostResolved("p", false).isFailure)
        receipt = """{"ok":true,"data":{"deleted_id":"elsewhere"}}"""
        assertTrue(moments.deleteMomentsPost("p").isFailure)
        assertEquals(listOf("RESOLVE", "RESOLVE", "DELETE"), sent)
        assertEquals("p", cached().posts.single().id)
        remote = """{"ok":false}"""
        assertTrue(moments.refreshCampusMomentsSnapshot(true).isFailure)
        assertTrue(cached().posts.single().isResolved)
        remote = """{"ok":true,"data":{"posts":[]}}"""
        assertTrue(moments.refreshCampusMomentsSnapshot(true).getOrThrow().posts.isEmpty())
        assertTrue(cached().posts.isEmpty())
        assertTrue(cached().myPostIds.isEmpty())
    }

    @Test
    fun momentsLateSameOwnerRefreshCannotRestoreDeletedPostOrItsViewerIds() = runBlocking {
        val repo = buildInMemoryTestRepo("moments_late_refresh")
        val owner = "moments_owner"
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile(owner, testCloudJwt(owner)))
        val moments = repo.momentsRepository
        val old = """{"ok":true,"data":{"posts":[
            {"id":"p","title":"钥匙","is_owner":true,"viewer_role":"OWNER"},
            {"id":"q","title":"雨伞","is_owner":true,"viewer_role":"OWNER"}],
            "book_listings":[{"id":"book","title":"合成教材"}],
            "anti_lost_tags":[{"id":"tag","tag_code":"HAUT-TAG-1234","item_name":"水杯"}]}}"""
        val entered = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val hold = AtomicBoolean(false)
        repo.cloudHttpTransportForTest = { method, url, body, _, _ ->
            when {
                method == "GET" && url.endsWith("/moments/snapshot") -> {
                    if (hold.getAndSet(false)) {
                        entered.complete(Unit)
                        check(release.await(10, TimeUnit.SECONDS))
                    }
                    old
                }
                method == "POST" && url.endsWith("/moments/posts/p/action") -> {
                    check(org.json.JSONObject(checkNotNull(body)).getString("action") == "DELETE")
                    """{"ok":true,"data":{"deleted_id":"p"}}"""
                }
                else -> error("意外的互助请求")
            }
        }
        suspend fun cached() = repo.campusServicesRepository.preferencesFlow.first().campusMomentsSnapshot
        moments.refreshCampusMomentsSnapshot(true).getOrThrow()
        moments.toggleMomentsPostFavorite("p")
        moments.toggleMomentsPostFavorite("q")
        moments.toggleMomentsBookFavorite("book")
        val before = cached()
        assertEquals(setOf("p", "q"), before.myPostIds)
        assertEquals(setOf("p", "q"), before.favoritePostIds)
        assertEquals("book", before.bookListings.single().id)
        assertEquals("HAUT-TAG-1234", before.antiLostTags.single().tagCode)
        hold.set(true)
        val late = async(Dispatchers.IO) { moments.refreshCampusMomentsSnapshot(true) }
        try {
            withTimeout(5_000) { entered.await() }
            assertTrue(moments.deleteMomentsPost("p").getOrThrow())
            assertEquals("q", cached().posts.single().id)
        } finally {
            release.countDown()
        }
        assertTrue(late.await().exceptionOrNull() is IllegalStateException)
        assertEquals(before.copy(
            posts = before.posts.filterNot { it.id == "p" },
            myPostIds = setOf("q"),
            favoritePostIds = setOf("q")
        ), cached())
    }

    @Test
    fun momentsDelayedDeleteAndLikePatchTheLatestSnapshotOnly() = runBlocking {
        val repo = buildInMemoryTestRepo("moments_late_delta")
        val owner = "moments_owner"
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile(owner, testCloudJwt(owner)))
        val moments = repo.momentsRepository
        val deleting = CompletableDeferred<Unit>()
        val liking = CompletableDeferred<Unit>()
        val releaseDelete = CountDownLatch(1)
        val releaseLike = CountDownLatch(1)
        repo.cloudHttpTransportForTest = { method, url, _, _, _ ->
            when {
                method == "GET" && url.endsWith("/moments/snapshot") -> {
                    val title = if (deleting.isCompleted) "新线索" else "旧线索"
                    """{"ok":true,"data":{"posts":[
                        {"id":"p","title":"钥匙","is_owner":true,"viewer_role":"OWNER"},
                        {"id":"q","title":"$title","is_owner":true,"viewer_role":"OWNER"}]}}"""
                }
                method == "POST" && url.endsWith("/moments/posts/p/action") -> {
                    deleting.complete(Unit)
                    check(releaseDelete.await(10, TimeUnit.SECONDS))
                    """{"ok":true,"data":{"deleted_id":"p"}}"""
                }
                method == "POST" && url.endsWith("/moments/posts/q/action") -> {
                    liking.complete(Unit)
                    check(releaseLike.await(10, TimeUnit.SECONDS))
                    """{"ok":true,"data":{"id":"q"}}"""
                }
                else -> error("意外的互助请求")
            }
        }
        moments.refreshCampusMomentsSnapshot(true).getOrThrow()
        val like = async(Dispatchers.IO) { moments.toggleMomentsPostLike("q") }
        val delete = async(Dispatchers.IO) { moments.deleteMomentsPost("p") }
        try {
            withTimeout(5_000) {
                deleting.await()
                liking.await()
            }
            moments.refreshCampusMomentsSnapshot(true).getOrThrow()
            releaseDelete.countDown()
            assertTrue(delete.await().getOrThrow())
        } finally {
            releaseDelete.countDown()
            releaseLike.countDown()
        }
        like.await()
        val cached = repo.campusServicesRepository.preferencesFlow.first().campusMomentsSnapshot
        assertEquals(setOf("q"), cached.myPostIds)
        assertEquals("新线索", cached.posts.single().title)
        assertEquals(1, cached.posts.single().likesCount)
    }

    @Test
    fun momentsLateOwnerSnapshotCannotReplaceAnotherAccountsPublicProjection() = runBlocking {
        val repo = buildInMemoryTestRepo("moments_switch")
        val a = "moments_a"
        val b = "moments_b"
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile(a, testCloudJwt(a)))
        val entered = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val first = AtomicBoolean(true)
        repo.cloudHttpTransportForTest = { _, url, _, _, _ ->
            check(url.endsWith("/moments/snapshot"))
            if (first.getAndSet(false)) {
                entered.complete(Unit)
                check(release.await(10, TimeUnit.SECONDS))
                """{"ok":true,"data":{"posts":[{"id":"p","title":"钥匙","is_owner":true,"viewer_role":"OWNER",
                    "contact_visibility":"ON_REQUEST","contact":"本人可见","pending_contact_requests_count":2}]}}"""
            } else {
                """{"ok":true,"data":{"posts":[{"id":"p","title":"钥匙","viewer_role":"AUTHENTICATED",
                    "contact_visibility":"ON_REQUEST","has_protected_contact":true}]}}"""
            }
        }
        val late = async(Dispatchers.IO) { repo.momentsRepository.refreshCampusMomentsSnapshot(true) }
        try {
            withTimeout(5_000) { entered.await() }
            repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile(b, testCloudJwt(b)))
            repo.momentsRepository.refreshCampusMomentsSnapshot(true).getOrThrow()
        } finally {
            release.countDown()
        }
        assertTrue(late.await().isFailure)
        val cached = repo.campusServicesRepository.preferencesFlow.first().campusMomentsSnapshot
        assertTrue(cached.myPostIds.isEmpty())
        val post = cached.posts.single()
        assertFalse(post.isOwner)
        assertFalse(post.canViewerReadRealContact)
        assertEquals(0, post.pendingContactRequestsCount)
    }

    // ---------- A4: 私信 clientMessageId 幂等键 ----------

    @Test
    fun `contact request sends carry stable client message id keys not body hashes`() = runBlocking {
        val repo = buildInMemoryTestRepo("chat_idem")
        val jwtA = testCloudJwt("cloud_user_A")
        val bodies = java.util.concurrent.CopyOnWriteArrayList<String>()
        repo.cloudHttpTransportForTest = { _, url, body, _, _ ->
            if (url.endsWith("/moments/snapshot")) {
                """{"ok":true,"data":{"posts":[]}}"""
            } else {
                bodies.add("$url :: ${body.orEmpty()}")
                """{"ok":true,"data":{"id":"req_srv_1","post_id":"post_x","status":"PENDING"}}"""
            }
        }
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile("cloud_user_A", jwtA, displayName = "User A"))

        // 同一条消息正文用户主动发送两次：幂等键必须不同（不能用正文 hash 去重）
        repo.momentsRepository.submitMomentsContactRequest("post_x", "同一段认领说明", "wx:user", clientMessageId = "uuid_send_1")
        repo.momentsRepository.submitMomentsContactRequest("post_x", "同一段认领说明", "wx:user", clientMessageId = "uuid_send_2")
        val submitBodies = bodies.filter { it.contains("/contact-requests") && !it.contains("/action") }
        assertEquals(2, submitBodies.size)
        assertTrue(submitBodies[0].contains("mcr_post_x_uuid_send_1"))
        assertTrue(submitBodies[1].contains("mcr_post_x_uuid_send_2"))

        // 不传 clientMessageId 时每次自动生成新键
        repo.momentsRepository.submitMomentsContactRequest("post_x", "同一段认领说明", "wx:user")
        repo.momentsRepository.submitMomentsContactRequest("post_x", "同一段认领说明", "wx:user")
        val allSubmits = bodies.filter { it.contains("/contact-requests") && !it.contains("/action") }
        assertEquals(4, allSubmits.size)
        val keys = allSubmits.map {
            org.json.JSONObject(it.substringAfter(" :: ")).optString("client_request_id")
        }
        assertEquals(4, keys.distinct().size)
        assertTrue(keys.all { it.startsWith("mcr_post_x_") })

        // REPLY 携带 client_message_id
        bodies.clear()
        repo.momentsRepository.handleMomentsContactRequestAction(
            postId = "post_x",
            requestId = "req_srv_1",
            action = "REPLY",
            replyMessage = "好的，明天见",
            clientMessageId = "uuid_reply_1"
        )
        assertTrue(bodies.single().contains("uuid_reply_1"))

        // 公开留言端点请求体只含公开字段：私密联系方式/幂等键结构上无法进入公开 API
        bodies.clear()
        repo.momentsRepository.addMomentsComment("post_x", "公开线索：在 3 教服务台", "")
        val commentCall = bodies.single()
        assertTrue(commentCall.contains("/comments"))
        val commentBody = org.json.JSONObject(commentCall.substringAfter(" :: "))
        assertEquals("公开线索：在 3 教服务台", commentBody.optString("content"))
        assertFalse(commentBody.has("contact_info"))
        assertFalse(commentBody.has("client_request_id"))
        assertFalse(commentBody.has("client_message_id"))
        repo.cloudHttpTransportForTest = null
    }

    // ---------- R2-A4: 提交屏障 —— 身份变更与同步"复核→写入"临界区互斥 ----------

    private fun syncPayloadWithParcel(
        cloudUserId: String,
        displayName: String,
        peach: Double,
        trackingNumber: String
    ): String = """
        {"ok":true,"data":{"auth_version":1,
          "user":{"cloud_user_id":"$cloudUserId","display_name":"$displayName"},
          "wallet":{"peach_balance":$peach},
          "school_bindings":[],"reservation_jobs":[],"orders":[],
          "parcels":[{"id":"prc_srv_$trackingNumber","tracking_number":"$trackingNumber",
            "carrier_code":"CAINIAO","carrier_name":"校园快递","status":"IN_TRANSIT",
            "pickup_code":null,"station_name":"莲花街北苑菜鸟驿站","item_title":"测试件",
            "raw_notification_text":null}]}}
    """.trimIndent()

    private class ArmedBarrier {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
    }

    /** 一次性提交屏障：只拦截首个进入"复核后、首写前"临界区的同步 */
    private fun armOneShotCommitBarrier(repo: CampusRepository, barrier: ArmedBarrier) {
        val armed = AtomicBoolean(true)
        repo.syncCommitBarrierHookForTest = {
            if (armed.compareAndSet(true, false)) {
                barrier.entered.complete(Unit)
                barrier.release.await()
            }
        }
    }

    @Test
    fun `commit barrier blocks mid-commit unlink until guarded sync writes finish`() = runBlocking {
        val repo = buildInMemoryTestRepo("barrier_unlink")
        val jwtA = testCloudJwt("cloud_user_A")
        repo.cloudHttpTransportForTest = { method, url, _, _, _ ->
            when {
                method == "POST" && url.endsWith("/api/v1/sync/snapshot") ->
                    syncPayloadWithParcel("cloud_user_A", "User A", 33.0, "trk_barrier_unlink")
                else -> """{"ok":true,"data":{}}"""
            }
        }
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile("cloud_user_A", jwtA, displayName = "User A"))
        val barrier = ArmedBarrier()
        armOneShotCommitBarrier(repo, barrier)

        val syncJob = async(Dispatchers.IO) { repo.syncOrchestrator.syncWithCampusCloud() }
        withTimeout(10_000) { barrier.entered.await() } // 同步已进入"复核后、首写前"临界区

        val mutation = async(Dispatchers.IO) { assertEquals(CloudUnlinkResult.COMPLETED, repo.confirmCloudUnlinkForTest()) }
        // 屏障持有期间解绑必须被阻塞：世代不得推进、绑定不得清除
        delay(800)
        assertFalse("解绑在提交屏障持有期间必须阻塞等待", mutation.isCompleted)
        assertEquals("cloud_user_A", dao.getCloudIdentityBindingSnapshot()?.cloudUserId)

        barrier.release.complete(Unit)
        withTimeout(10_000) { syncJob.await() }
        withTimeout(10_000) { mutation.await() }

        // 放行后：临界区内写入已合法提交（先于解绑生效），随后解绑才落地
        assertNull(dao.getCloudIdentityBindingSnapshot())
        assertNotNull("屏障内的包裹写入在解绑生效前已提交", dao.getParcelByTrackingNumber("trk_barrier_unlink"))

        // 变更生效后的新同步：身份复核必然失败，零过期写入
        assertTrue(repo.syncOrchestrator.syncWithCampusCloud().isFailure)
        repo.syncCommitBarrierHookForTest = null
        repo.cloudHttpTransportForTest = null
    }

    @Test
    fun `commit barrier blocks mid-commit A to B relogin until guarded sync writes finish`() = runBlocking {
        val repo = buildInMemoryTestRepo("barrier_ab")
        val jwtA = testCloudJwt("cloud_user_A")
        val jwtB = testCloudJwt("cloud_user_B")
        repo.cloudHttpTransportForTest = { method, url, _, token, _ ->
            when {
                method == "POST" && url.endsWith("/api/v1/sync/snapshot") ->
                    if (token == jwtA) syncPayloadWithParcel("cloud_user_A", "User A", 33.0, "trk_barrier_ab")
                    else syncPayloadFor("cloud_user_B", "User B", 9.0)
                else -> """{"ok":true,"data":{}}"""
            }
        }
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile("cloud_user_A", jwtA, displayName = "User A"))
        val barrier = ArmedBarrier()
        armOneShotCommitBarrier(repo, barrier)
        val originalSession = checkNotNull(repo.cloudIdentityRepository.snapshotCloudIdentitySession())
        val syncJob = async(Dispatchers.IO) { repo.syncOrchestrator.syncWithCampusCloud() }
        withTimeout(10_000) { barrier.entered.await() }

        val mutation = async(Dispatchers.IO) {
            repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile("cloud_user_B", jwtB, peach = 40_000L, displayName = "User B"))
        }
        try {
            delay(800)
            assertFalse("换号登录在提交屏障持有期间必须阻塞等待", mutation.isCompleted)
            assertEquals("cloud_user_A", dao.getCloudIdentityBindingSnapshot()?.cloudUserId)
            assertEquals(jwtA, withTimeout(5_000) { repo.cloudIdentityRepository.resolveValidCloudAccessToken(expectedIdentity = originalSession) })
        } finally { barrier.release.complete(Unit) }
        withTimeout(10_000) { syncJob.await() }
        withTimeout(10_000) { mutation.await() }

        val finalBinding = dao.getCloudIdentityBindingSnapshot()!!
        assertEquals("cloud_user_B", finalBinding.cloudUserId)
        assertNotNull(dao.getParcelByTrackingNumber("trk_barrier_ab"))
        repo.syncCommitBarrierHookForTest = null
        repo.cloudHttpTransportForTest = null
    }

    @Test
    fun `commit barrier blocks mid-commit ABA unlink and relogin sequence`() = runBlocking {
        val repo = buildInMemoryTestRepo("barrier_aba")
        val jwtA = testCloudJwt("cloud_user_A")
        repo.cloudHttpTransportForTest = { method, url, _, _, _ ->
            when {
                method == "POST" && url.endsWith("/api/v1/sync/snapshot") ->
                    syncPayloadFor("cloud_user_A", "User A", 33.0)
                else -> """{"ok":true,"data":{}}"""
            }
        }
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile("cloud_user_A", jwtA, displayName = "User A"))
        val generationBefore = repo.cloudIdentityRepository.snapshotCloudIdentitySession()!!.generation
        val barrier = ArmedBarrier()
        armOneShotCommitBarrier(repo, barrier)

        val syncJob = async(Dispatchers.IO) { repo.syncOrchestrator.syncWithCampusCloud() }
        withTimeout(10_000) { barrier.entered.await() }

        // A -> 解绑 -> 重绑 A：整段身份变更序列不得插入临界区
        val mutation = async(Dispatchers.IO) {
            assertEquals(CloudUnlinkResult.COMPLETED, repo.confirmCloudUnlinkForTest())
            repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile("cloud_user_A", jwtA, peach = 21_000L, displayName = "User A"))
        }
        delay(800)
        assertFalse("ABA 变更在提交屏障持有期间必须阻塞等待", mutation.isCompleted)
        assertEquals("cloud_user_A", dao.getCloudIdentityBindingSnapshot()?.cloudUserId)
        assertEquals(generationBefore, repo.cloudIdentityRepository.snapshotCloudIdentitySession()!!.generation)

        barrier.release.complete(Unit)
        withTimeout(10_000) { syncJob.await() }
        withTimeout(10_000) { mutation.await() }

        val after = repo.cloudIdentityRepository.snapshotCloudIdentitySession()!!
        assertEquals("cloud_user_A", after.cloudUserId)
        assertTrue("ABA 重绑必须产生全新世代", after.generation > generationBefore)
        repo.syncCommitBarrierHookForTest = null
        repo.cloudHttpTransportForTest = null
    }

    @Test
    fun `commit barrier blocks mid-commit cloud base-url change`() = runBlocking {
        val repo = buildInMemoryTestRepo("barrier_baseurl")
        val jwtA = testCloudJwt("cloud_user_A")
        repo.cloudHttpTransportForTest = { method, url, _, _, _ ->
            when {
                method == "POST" && url.endsWith("/api/v1/sync/snapshot") ->
                    syncPayloadFor("cloud_user_A", "User A", 33.0)
                else -> """{"ok":true,"data":{}}"""
            }
        }
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile("cloud_user_A", jwtA, displayName = "User A"))
        val baseBefore = repo.campusServicesRepository.getNetworkProxyConfigSnapshot().customCloudApiBaseUrl
        val barrier = ArmedBarrier()
        armOneShotCommitBarrier(repo, barrier)

        val syncJob = async(Dispatchers.IO) { repo.syncOrchestrator.syncWithCampusCloud() }
        withTimeout(10_000) { barrier.entered.await() }

        val newBase = "https://r2barrier.example.com"
        val mutation = async(Dispatchers.IO) {
            repo.campusServicesRepository.updateNetworkProxyConfig(
                cn.edu.haut.campus.core.model.NetworkProxyConfig(customCloudApiBaseUrl = newBase)
            )
        }
        // 屏障持有期间换址必须被阻塞：apiBaseUrl 是身份会话快照成分
        delay(800)
        assertFalse("base-url 变更在提交屏障持有期间必须阻塞等待", mutation.isCompleted)
        assertEquals(baseBefore, repo.campusServicesRepository.getNetworkProxyConfigSnapshot().customCloudApiBaseUrl)

        barrier.release.complete(Unit)
        withTimeout(10_000) { syncJob.await() }
        withTimeout(10_000) { mutation.await() }

        assertEquals(newBase, repo.campusServicesRepository.getNetworkProxyConfigSnapshot().customCloudApiBaseUrl)
        repo.syncCommitBarrierHookForTest = null
        repo.cloudHttpTransportForTest = null
    }

    @Test
    fun `sync commits parcels normally when no barrier hook is installed`() = runBlocking {
        val repo = buildInMemoryTestRepo("barrier_normal")
        val jwtA = testCloudJwt("cloud_user_A")
        repo.cloudHttpTransportForTest = { method, url, _, _, _ ->
            when {
                method == "POST" && url.endsWith("/api/v1/sync/snapshot") ->
                    syncPayloadWithParcel("cloud_user_A", "User A", 33.0, "trk_barrier_normal")
                else -> """{"ok":true,"data":{}}"""
            }
        }
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile("cloud_user_A", jwtA, displayName = "User A"))
        // 生产路径：hook 恒为 null，同步不得受闩锁影响
        val res = withTimeout(10_000) { repo.syncOrchestrator.syncWithCampusCloud() }
        assertTrue(res.isSuccess)
        assertNotNull(dao.getParcelByTrackingNumber("trk_barrier_normal"))
        repo.cloudHttpTransportForTest = null
    }

    // ---------- R3-A2：base-url A→B→A 真实换址必须推进世代 ----------

    @Test
    fun `in-flight sync on base A is rejected after A-B-A base url round trip`() = runBlocking {
        val repo = buildInMemoryTestRepo("aba_baseurl")
        val jwtA = testCloudJwt("cloud_user_A")
        val entered = CountDownLatch(1)
        val release = CountDownLatch(1)
        val gateOnce = AtomicBoolean(true)
        repo.cloudHttpTransportForTest = { method, url, _, _, _ ->
            when {
                method == "POST" && url.endsWith("/api/v1/sync/snapshot") -> {
                    if (gateOnce.compareAndSet(true, false)) {
                        entered.countDown()
                        release.await(30, TimeUnit.SECONDS)
                        // 被挂起请求的旧会话迟到响应：包裹 + 33.0 余额若写回即证明 ABA 穿透
                        syncPayloadWithParcel("cloud_user_A", "User A", 33.0, "trk_aba_base")
                    } else {
                        // ABA 之后新会话的同步响应：无包裹、余额 44.0，便于区分写回来源
                        syncPayloadFor("cloud_user_A", "User A", 44.0)
                    }
                }
                else -> """{"ok":true,"data":{}}"""
            }
        }
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile("cloud_user_A", jwtA, displayName = "User A"))
        val baseA = repo.campusServicesRepository.getNetworkProxyConfigSnapshot().customCloudApiBaseUrl
        val snapshotBefore = repo.cloudIdentityRepository.snapshotCloudIdentitySession()!!
        val inFlight = async(Dispatchers.IO) { repo.syncOrchestrator.syncWithCampusCloud() }
        assertTrue("首个同步应在传输层挂起", entered.await(10, TimeUnit.SECONDS))

        // A -> B -> A：base-url 复原，但两次真实换址已令世代 +2，旧会话永不可复活
        repo.campusServicesRepository.updateNetworkProxyConfig(
            cn.edu.haut.campus.core.model.NetworkProxyConfig(
                customCloudApiBaseUrl = "https://mirror-b.example.com"
            )
        )
        repo.campusServicesRepository.updateNetworkProxyConfig(
            cn.edu.haut.campus.core.model.NetworkProxyConfig(customCloudApiBaseUrl = baseA)
        )
        release.countDown()
        withTimeout(10_000) { inFlight.await() }

        // ABA 后的新会话同步落定：其响应余额为 44.0；迟到写回若被接受会出现包裹与 33.0
        val probe = withTimeout(10_000) { repo.syncOrchestrator.syncWithCampusCloud() }
        assertTrue(probe.isSuccess)
        withTimeout(10_000) {
            while (dao.getCloudIdentityBindingSnapshot()?.peachBalanceMicropeach != 440_000L) delay(30)
        }
        assertNull("A→B→A 后迟到响应绝不许写回包裹", dao.getParcelByTrackingNumber("trk_aba_base"))
        val binding = dao.getCloudIdentityBindingSnapshot()!!
        assertEquals("cloud_user_A", binding.cloudUserId)
        assertNotEquals("旧会话 33.0 余额绝不许写回", 330_000L, binding.peachBalanceMicropeach)
        assertFalse("A→B→A 复原后旧快照必须仍失效", repo.cloudIdentityRepository.isCloudIdentitySnapshotCurrent(snapshotBefore))
        repo.cloudHttpTransportForTest = null
    }

    @Test
    fun `same value base url and proxy only changes do not bump generation`() = runBlocking {
        val repo = buildInMemoryTestRepo("same_base")
        val jwtA = testCloudJwt("cloud_user_A")
        repo.cloudHttpTransportForTest = { _, _, _, _, _ -> """{"ok":true,"data":{}}""" }
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile("cloud_user_A", jwtA, displayName = "User A"))
        val s1 = repo.cloudIdentityRepository.snapshotCloudIdentitySession()!!

        // 同值保存（尾斜杠等规范化等价写法）：世代绝不推进，在途会话不受误伤
        repo.campusServicesRepository.updateNetworkProxyConfig(
            cn.edu.haut.campus.core.model.NetworkProxyConfig(
                customCloudApiBaseUrl = s1.apiBaseUrl + "/"
            )
        )
        assertTrue(repo.cloudIdentityRepository.isCloudIdentitySnapshotCurrent(s1))
        assertEquals(s1.generation, repo.cloudIdentityRepository.snapshotCloudIdentitySession()!!.generation)

        // 仅改代理选项（base-url 原值）：同样不得推进世代
        val cfg = repo.campusServicesRepository.getNetworkProxyConfigSnapshot()
        repo.campusServicesRepository.updateNetworkProxyConfig(cfg.copy(proxyHost = "test-proxy.invalid", proxyPort = 9999))
        assertTrue(repo.cloudIdentityRepository.isCloudIdentitySnapshotCurrent(s1))
        assertEquals(s1.generation, repo.cloudIdentityRepository.snapshotCloudIdentitySession()!!.generation)
        repo.cloudHttpTransportForTest = null
    }

    @Test
    fun `single base change and reset-then-restore each bump generation exactly once`() = runBlocking {
        val repo = buildInMemoryTestRepo("aba_reset")
        val jwtA = testCloudJwt("cloud_user_A")
        repo.cloudHttpTransportForTest = { _, _, _, _, _ -> """{"ok":true,"data":{}}""" }
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile("cloud_user_A", jwtA, displayName = "User A"))
        val gen0 = repo.cloudIdentityRepository.snapshotCloudIdentitySession()!!.generation
        val baseA = "https://mirror-a.example.com"
        val baseB = "https://mirror-b.example.com"

        // 单次 A->B（默认 -> B）：真实换址推进 +1
        repo.campusServicesRepository.updateNetworkProxyConfig(
            cn.edu.haut.campus.core.model.NetworkProxyConfig(customCloudApiBaseUrl = baseB)
        )
        assertEquals(gen0 + 1, repo.cloudIdentityRepository.snapshotCloudIdentitySession()!!.generation)

        // B -> A（自定义网关）：再 +1；此时快照 apiBaseUrl 应为 A
        repo.campusServicesRepository.updateNetworkProxyConfig(
            cn.edu.haut.campus.core.model.NetworkProxyConfig(customCloudApiBaseUrl = baseA)
        )
        val sA1 = repo.cloudIdentityRepository.snapshotCloudIdentitySession()!!
        assertEquals(gen0 + 2, sA1.generation)
        assertEquals(baseA, sA1.apiBaseUrl)

        // reset：A -> 默认（真实变化）+1，sA1 失效
        repo.campusServicesRepository.resetNetworkProxyConfig()
        assertEquals(gen0 + 3, repo.cloudIdentityRepository.snapshotCloudIdentitySession()!!.generation)
        assertFalse(repo.cloudIdentityRepository.isCloudIdentitySnapshotCurrent(sA1))

        // reset -> set 回到 A（ABA 等价序列）：base 复原但世代再 +1，绝不可复活 sA1
        repo.campusServicesRepository.updateNetworkProxyConfig(
            cn.edu.haut.campus.core.model.NetworkProxyConfig(customCloudApiBaseUrl = baseA)
        )
        val sA2 = repo.cloudIdentityRepository.snapshotCloudIdentitySession()!!
        assertEquals(gen0 + 4, sA2.generation)
        assertEquals(baseA, sA2.apiBaseUrl)
        assertFalse(repo.cloudIdentityRepository.isCloudIdentitySnapshotCurrent(sA1))

        // A -> B -> A 两次真实换址：共推进两代
        repo.campusServicesRepository.updateNetworkProxyConfig(
            cn.edu.haut.campus.core.model.NetworkProxyConfig(customCloudApiBaseUrl = baseB)
        )
        repo.campusServicesRepository.updateNetworkProxyConfig(
            cn.edu.haut.campus.core.model.NetworkProxyConfig(customCloudApiBaseUrl = baseA)
        )
        assertEquals(gen0 + 6, repo.cloudIdentityRepository.snapshotCloudIdentitySession()!!.generation)

        // 同值重复 set：世代不得推进
        repo.campusServicesRepository.updateNetworkProxyConfig(
            cn.edu.haut.campus.core.model.NetworkProxyConfig(customCloudApiBaseUrl = baseA)
        )
        assertEquals(gen0 + 6, repo.cloudIdentityRepository.snapshotCloudIdentitySession()!!.generation)

        // reset（A -> 默认）：+1；已在默认网关时再 reset：生效值不变，世代不推进
        repo.campusServicesRepository.resetNetworkProxyConfig()
        assertEquals(gen0 + 7, repo.cloudIdentityRepository.snapshotCloudIdentitySession()!!.generation)
        repo.campusServicesRepository.resetNetworkProxyConfig()
        assertEquals(gen0 + 7, repo.cloudIdentityRepository.snapshotCloudIdentitySession()!!.generation)
        repo.cloudHttpTransportForTest = null
    }

    @Test
    fun `commit barrier blocks base url ABA round trip until guarded sync commits`() = runBlocking {
        val repo = buildInMemoryTestRepo("barrier_aba_base")
        val jwtA = testCloudJwt("cloud_user_A")
        repo.cloudHttpTransportForTest = { method, url, _, _, _ ->
            when {
                method == "POST" && url.endsWith("/api/v1/sync/snapshot") ->
                    syncPayloadWithParcel("cloud_user_A", "User A", 33.0, "trk_aba_barrier")
                else -> """{"ok":true,"data":{}}"""
            }
        }
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile("cloud_user_A", jwtA, displayName = "User A"))
        val baseA = repo.campusServicesRepository.getNetworkProxyConfigSnapshot().customCloudApiBaseUrl
        val generationBefore = repo.cloudIdentityRepository.snapshotCloudIdentitySession()!!.generation
        val barrier = ArmedBarrier()
        armOneShotCommitBarrier(repo, barrier)

        val syncJob = async(Dispatchers.IO) { repo.syncOrchestrator.syncWithCampusCloud() }
        withTimeout(10_000) { barrier.entered.await() }

        // A->B->A 两次真实换址：整段序列不得插入"复核→写入"临界区
        val mutation = async(Dispatchers.IO) {
            repo.campusServicesRepository.updateNetworkProxyConfig(
                cn.edu.haut.campus.core.model.NetworkProxyConfig(
                    customCloudApiBaseUrl = "https://mirror-b2.example.com"
                )
            )
            repo.campusServicesRepository.updateNetworkProxyConfig(
                cn.edu.haut.campus.core.model.NetworkProxyConfig(customCloudApiBaseUrl = baseA)
            )
        }
        delay(800)
        assertFalse("base-url ABA 在提交屏障持有期间必须整体阻塞", mutation.isCompleted)
        assertEquals(generationBefore, repo.cloudIdentityRepository.snapshotCloudIdentitySession()!!.generation)
        assertEquals(baseA, repo.campusServicesRepository.getNetworkProxyConfigSnapshot().customCloudApiBaseUrl)

        barrier.release.complete(Unit)
        withTimeout(10_000) { syncJob.await() }
        withTimeout(10_000) { mutation.await() }

        // 临界区内同步按复核时身份合法提交；ABA 在其后落地并把世代推进 +2
        assertNotNull(dao.getParcelByTrackingNumber("trk_aba_barrier"))
        val after = repo.cloudIdentityRepository.snapshotCloudIdentitySession()!!
        assertEquals("A→B→A 两次真实换址必须恰好推进两代", generationBefore + 2, after.generation)
        assertEquals(baseA, after.apiBaseUrl)
        repo.syncCommitBarrierHookForTest = null
        repo.cloudHttpTransportForTest = null
    }

    // 以下 W4-05 新增回归集中放在文件尾部，并使用全限定名避免新增 import：
    // 既有 INF-01 合成夹具所在行号不因本卡漂移，秘密扫描 allowlist 不需要放宽或改写。
    @Test
    fun `cloud identity login switch and unlink wipe community cache through runtime port`() = runBlocking {
        val repo = buildInMemoryTestRepo("community_identity")
        val jwtA = testCloudJwt("cloud_user_A")
        val jwtB = testCloudJwt("cloud_user_B")
        repo.cloudHttpTransportForTest = { _, _, _, _, _ -> """{"ok":true,"data":{}}""" }
        val context = RuntimeEnvironment.getApplication()
        val root = CommunityCacheWipeRegistration.rootForProfile(context.filesDir, "prof_community_identity")
        try {
            writeCommunityCacheMarker(root, "before_login")
            repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile("cloud_user_A", jwtA, displayName = "User A"))
            assertFalse("首次登录前的旧 community 快照必须先清除", root.exists())

            writeCommunityCacheMarker(root, "after_login_a")
            repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(loginProfile("cloud_user_B", jwtB, displayName = "User B"))
            assertFalse("切换云账号必须经 runtimePort 清空上一账号 community 快照", root.exists())

            writeCommunityCacheMarker(root, "after_login_b")
            assertEquals(CloudUnlinkResult.COMPLETED, repo.confirmCloudUnlinkForTest())
            assertFalse("解绑必须经 runtimePort 清空 community 快照", root.exists())
        } finally {
            root.deleteRecursively()
            repo.cloudHttpTransportForTest = null
        }
    }

    private fun communityCacheKey(marker: String): cn.edu.haut.campus.core.community.CommunityCacheKey =
        cn.edu.haut.campus.core.community.CommunityCacheKey(
            cloudIdentity = cn.edu.haut.campus.core.community.CommunityCacheIdentity(
                cloudUserId = "aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa",
                identityGeneration = 1L,
            ),
            apiBaseUrl = "https://cloud.example.test",
            operationId = "listGroups",
            resolvedPath = "/api/v1/groups",
            queryParams = mapOf("school_id" to listOf(marker)),
        )

    private fun communityEnvelope(requestId: String): cn.edu.haut.campus.core.community.CommunityEnvelope {
        val meta = cn.edu.haut.campus.core.model.json.JsonValue.Obj(
            linkedMapOf(
                "request_id" to cn.edu.haut.campus.core.model.json.JsonValue.Str(requestId),
                "api_version" to cn.edu.haut.campus.core.model.json.JsonValue.Str("v1"),
            ),
        )
        val data = cn.edu.haut.campus.core.model.json.JsonValue.Arr(emptyList())
        val raw = cn.edu.haut.campus.core.model.json.JsonValue.Obj(
            linkedMapOf(
                "ok" to cn.edu.haut.campus.core.model.json.JsonValue.Bool(true),
                "code" to cn.edu.haut.campus.core.model.json.JsonValue.Str("OK"),
                "request_id" to cn.edu.haut.campus.core.model.json.JsonValue.Str(requestId),
                "data" to data,
                "meta" to meta,
            ),
        )
        return cn.edu.haut.campus.core.community.CommunityEnvelope(
            ok = true,
            code = "OK",
            requestId = requestId,
            data = data,
            meta = meta,
            raw = raw,
        )
    }

    private suspend fun writeCommunityCacheMarker(root: java.io.File, marker: String) {
        val store = cn.edu.haut.campus.core.community.FileCommunityCacheStore(root)
        store.write(communityCacheKey(marker), communityEnvelope("req-" + marker), cachedAtEpochMillis = 10L)
        assertEquals(1, store.countEntries())
    }

    @Test
    fun `booking sync and saved student change follow one lock order and cancel stale alarms`() = runBlocking {
        val repo = buildInMemoryTestRepo("booking_student_commit_order")
        val context = RuntimeEnvironment.getApplication()
        val alarmManager = context.getSystemService(android.app.AlarmManager::class.java)
        val profile = repo.repositoryEnvironment.accountProfile
        val prefs = repo.repositoryEnvironment.preferences
        val originalStudent = "stu-fixture-a"
        repo.syncOrchestrator.saveAuthorizedSyncCredentials(originalStudent, "fixture-a", "2026", "1")
        repo.cloudHttpTransportForTest = { _, _, _, _, _ ->
            syncPayloadFor("cloud_user_A", "User A", 5.0)
        }
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(
            loginProfile("cloud_user_A", testCloudJwt("cloud_user_A"), displayName = "User A")
        )
        val target = java.time.LocalDate.of(2099, 1, 8)
        val plan = repo.libraryBookingPlanRepository.createDualEngineBookingPlan(
            cn.edu.haut.campus.core.campusservices.BookingExecutionMode.MANUAL_REMINDER,
            target, "08:15", "合成阅览区", "模拟座位", nowEpochMillis = 1_000L
        ).getOrThrow()
        val alarmCount = {
            org.robolectric.Shadows.shadowOf(alarmManager).scheduledAlarms.count { alarm ->
                val intent = org.robolectric.Shadows.shadowOf(alarm.operation).savedIntent
                LibrarySeatAlarmSubsystem.decodeStrictStageAlarmCommand(intent)?.planId == plan.id
            }
        }
        assertEquals(3, alarmCount())
        val previousCredential = prefs.data.first()[CampusRepositoryPrefKeys.ACADEMIC_CREDENTIAL_ACCOUNT_ID]
        val barrier = ArmedBarrier()
        armOneShotCommitBarrier(repo, barrier)
        val sync = async(Dispatchers.IO) { repo.syncOrchestrator.syncWithCampusCloud() }
        withTimeout(10_000) { barrier.entered.await() }
        val switch = async(Dispatchers.IO) {
            repo.syncOrchestrator.saveAuthorizedSyncCredentials("stu-fixture-b", "fixture-b", "2026", "1")
        }
        try {
            delay(300)
            assertFalse(switch.isCompleted)
            assertEquals(previousCredential, prefs.data.first()[CampusRepositoryPrefKeys.ACADEMIC_CREDENTIAL_ACCOUNT_ID])
            assertEquals(3, alarmCount())
        } finally {
            barrier.release.complete(Unit)
        }
        withTimeout(10_000) {
            assertTrue(sync.await().isSuccess)
            switch.await()
        }
        val preserved = dao.getLibraryBookingPlanById(plan.id)!!
        assertEquals(originalStudent, preserved.ownerStudentId)
        assertEquals("CANCELLED", preserved.status)
        assertEquals(plan.generation + 1, preserved.generation)
        assertEquals(0, alarmCount())
        val stale = LibrarySeatAlarmSubsystem.StrictStageAlarmCommand(
            plan.id, cn.edu.haut.campus.core.campusservices.TripleScheduleStage.FIRE,
            profile.id, checkNotNull(repo.sessionGeneration), plan.generation, plan.fireAtEpochMillis, plan.executionMode
        )
        assertNull(repo.libraryBookingExecutionEngine.advanceScheduledBookingStage(stale) { plan.fireAtEpochMillis })
        repo.syncCommitBarrierHookForTest = null
        repo.cloudHttpTransportForTest = null
    }
}
