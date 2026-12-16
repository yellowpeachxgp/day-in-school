package cn.edu.haut.campus.core.database

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.SharedPreferences
import android.security.keystore.KeyGenParameterSpec
import android.webkit.CookieManager
import androidx.datastore.preferences.core.edit
import cn.edu.haut.campus.core.campusservices.BookingExecutionMode
import cn.edu.haut.campus.core.campusservices.LibraryRegionSeatsSnapshot
import cn.edu.haut.campus.core.campusservices.HautLibrarySeatAuthClient
import cn.edu.haut.campus.core.campusservices.LibrarySeatActionType
import cn.edu.haut.campus.core.campusservices.LibrarySeatAuthException
import cn.edu.haut.campus.core.campusservices.LibrarySeatOverviewSnapshot
import cn.edu.haut.campus.core.campusservices.LibrarySeatRefreshSource
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionSnapshot
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionState
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionVault
import cn.edu.haut.campus.core.campusservices.LibrarySeatUserInfo
import cn.edu.haut.campus.core.campusservices.LibraryStudyRegionItem
import cn.edu.haut.campus.core.campusservices.OfficialServiceRoutePolicy
import cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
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
import java.io.InputStream
import java.io.OutputStream
import java.security.Key
import java.security.KeyStoreSpi
import java.security.Provider
import java.security.SecureRandom
import java.security.Security
import java.security.cert.Certificate
import java.security.spec.AlgorithmParameterSpec
import java.util.Collections
import java.util.Date
import java.util.Enumeration
import javax.crypto.KeyGenerator
import javax.crypto.KeyGeneratorSpi
import javax.crypto.SecretKey
import org.json.JSONObject

/**
 * W0-05-c3 图书馆座位访问簇搬迁特征冻结。
 * 只覆盖无网络守卫、加密会话仓读写与失败消息快照；不访问真实学校账号或 wslib 网络。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class CampusRepositoryW005c3LibrarySeatCharacterizationTest {
    companion object {
        /** 内存 JCE 密钥端口：只替换 Robolectric 缺失的 AndroidKeyStore Provider，不冒充硬件隔离。 */
        val keys = mutableMapOf<String, Key>()
        var retainSeatKey = false
    }

    class TestKeyStore : KeyStoreSpi() {
        override fun engineGetKey(alias: String, password: CharArray?) = keys[alias]
        override fun engineGetCertificateChain(alias: String): Array<Certificate>? = null
        override fun engineGetCertificate(alias: String): Certificate? = null
        override fun engineGetCreationDate(alias: String) = Date(0)
        override fun engineSetKeyEntry(alias: String, key: Key, password: CharArray?, chain: Array<out Certificate>?) { keys[alias] = key }
        override fun engineSetKeyEntry(alias: String, key: ByteArray, chain: Array<out Certificate>?) { error("不支持字节密钥") }
        override fun engineSetCertificateEntry(alias: String, cert: Certificate) { error("不支持证书写入") }
        override fun engineDeleteEntry(alias: String) {
            if (retainSeatKey && alias.startsWith("cn.edu.haut.campus.library.seat.session.")) return
            keys.remove(alias)
        }
        override fun engineAliases(): Enumeration<String> = Collections.enumeration(keys.keys)
        override fun engineContainsAlias(alias: String) = keys.containsKey(alias)
        override fun engineSize() = keys.size
        override fun engineIsKeyEntry(alias: String) = keys.containsKey(alias)
        override fun engineIsCertificateEntry(alias: String) = false
        override fun engineGetCertificateAlias(cert: Certificate): String? = null
        override fun engineStore(stream: OutputStream?, password: CharArray?) = Unit
        override fun engineLoad(stream: InputStream?, password: CharArray?) = Unit
    }

    class TestKeyGenerator : KeyGeneratorSpi() {
        private var alias = ""
        override fun engineInit(random: SecureRandom?) = Unit
        override fun engineInit(size: Int, random: SecureRandom?) = Unit
        override fun engineInit(params: AlgorithmParameterSpec, random: SecureRandom?) {
            alias = (params as KeyGenParameterSpec).keystoreAlias
        }
        override fun engineGenerateKey(): SecretKey =
            KeyGenerator.getInstance("AES", "SunJCE").apply { init(256) }.generateKey().also { keys[alias] = it }
    }

    private val provider = object : Provider("AndroidKeyStore", 1.0, "隔离测试密钥端口") {
        init {
            put("KeyStore.AndroidKeyStore", TestKeyStore::class.java.name)
            put("KeyGenerator.AES", TestKeyGenerator::class.java.name)
        }
    }

    private lateinit var fixture: RepairTestFixture
    private val repo get() = fixture.repository

    @Before
    fun setUp() {
        keys.clear()
        Security.addProvider(provider)
        fixture = RepairTestFixture.create(
            RuntimeEnvironment.getApplication(),
            "prof_w005c3_library_" + System.nanoTime()
        )
        newVault().clear()
    }

    @After
    fun tearDown() {
        retainSeatKey = false
        newVault().clear()
        fixture.close()
        Security.removeProvider(provider.name)
        keys.clear()
    }

    private fun newVault() = LibrarySeatSessionVault(
        RuntimeEnvironment.getApplication(),
        scopeId = fixture.profile.id.takeUnless { fixture.profile.isLegacy }
    )

    private fun sessionSnapshot(token: String) = LibrarySeatSessionSnapshot(
        rawToken = token,
        casTgcCookie = "dummy",
        casJsessionId = "dummy",
        userInfo = LibrarySeatUserInfo(
            userNo = "20260001",
            userName = "测试同学",
            department = "测试学院",
            cardNo = "card-w005c3",
            breakNum = "0"
        ),
        updatedAtEpochMs = 1_760_000_000_000L,
        refreshSource = LibrarySeatRefreshSource.WEBVIEW_CAPTURE
    )

    @Test
    fun legacyBookingWithAuthenticatedSeatSnapshotStillOnlySendsManualReminder() = runBlocking {
        val unbound = sessionSnapshot("session-fixture-seat")
        bindStudent(unbound.userInfo.userNo)
        val snapshot = unbound.copy(owner = repo.librarySeatRepository.sessionOwners.filterNotNull().first())
        newVault().saveSnapshot(snapshot)
        assertEquals(snapshot, repo.librarySeatRepository.readCachedLibrarySeatSession())
        val plan = repo.libraryBookingPlanRepository.createDualEngineBookingPlan(
            executionMode = cn.edu.haut.campus.core.campusservices.BookingExecutionMode.LOCAL_DEVICE,
            targetDate = java.time.LocalDate.of(2099, 1, 7),
            targetTimeText = "08:30",
            preferredAreaName = "合成阅览区",
            preferredSeatLabel = "模拟座位",
            nowEpochMillis = 1_000L
        ).getOrThrow()
        assertEquals("MANUAL_REMINDER", plan.executionMode)
        fixture.database.cloudAndParcelDao().upsertLibraryBookingPlan(plan.copy(executionMode = "LOCAL_DEVICE"))
        val fired = repo.libraryBookingExecutionEngine.advanceBookingPlanStageAt(
            plan.id, cn.edu.haut.campus.core.campusservices.TripleScheduleStage.FIRE, plan.fireAtEpochMillis
        ).getOrThrow()
        assertEquals("REMINDER_SENT", fired.status)
        assertNull(fired.externalBookingId)
        assertEquals(snapshot, repo.librarySeatRepository.readCachedLibrarySeatSession())
    }

    @Test
    fun w005c3_library_session_vault_read_and_clear_snapshot() = runBlocking {
        val vault = newVault()
        val unbound = sessionSnapshot("token-w005c3-valid-16")
        assertNull(repo.librarySeatRepository.readCachedLibrarySeatSession())
        vault.saveSnapshot(unbound)
        assertEquals(unbound, vault.readSnapshot())
        assertNull(repo.librarySeatRepository.readCachedLibrarySeatSession())

        bindStudent(unbound.userInfo.userNo)
        val snapshot = unbound.copy(owner = repo.librarySeatRepository.sessionOwners.filterNotNull().first())
        vault.saveSnapshot(snapshot)
        assertEquals(snapshot, repo.librarySeatRepository.readCachedLibrarySeatSession())

        repo.librarySeatRepository.clearLibrarySeatSession()
        assertNull(repo.librarySeatRepository.readCachedLibrarySeatSession())
    }

    @Test
    fun wipeRejectsSilentLibraryKeyDeletionFailureThenRetries() = runBlocking {
        val vault = newVault()
        val saved = sessionSnapshot("synthetic-library-wipe")
        vault.saveSnapshot(saved)
        assertEquals(saved, vault.readSnapshot())
        val wiper = repo.profileDataWiper
        retainSeatKey = true
        assertTrue(runCatching { wiper.wipeAllPersonalData() }.exceptionOrNull() is java.io.IOException)
        assertEquals(ProfileDataWipePhase.FAILED, wiper.wipeState.value.phase)
        assertEquals(saved, vault.readSnapshot())
        retainSeatKey = false
        assertTrue(wiper.resumePendingWipe())
        assertNull(vault.readSnapshot())
        assertTrue(keys.keys.none { it.startsWith("cn.edu.haut.campus.library.seat.session.") })
    }

    @Test
    fun libraryClearRejectsFailedPreferenceCommitEvenWhenMemoryLooksEmpty() {
        val app = RuntimeEnvironment.getApplication()
        val backing = app.getSharedPreferences("library_clear_failure", Context.MODE_PRIVATE)
        var rejectCommit = true
        val wrapped = object : SharedPreferences by backing {
            override fun edit(): SharedPreferences.Editor {
                val editor = backing.edit()
                return object : SharedPreferences.Editor by editor {
                    override fun clear(): SharedPreferences.Editor {
                        editor.clear()
                        return this
                    }
                    override fun commit(): Boolean = editor.commit() && !rejectCommit
                }
            }
        }
        val context = object : ContextWrapper(app) {
            override fun getApplicationContext(): Context = this
            override fun getSharedPreferences(name: String, mode: Int): SharedPreferences = wrapped
        }
        val vault = LibrarySeatSessionVault(context, fixture.profile.id)
        assertTrue(backing.edit().putString("synthetic", "合成登记").commit())
        assertTrue(runCatching { vault.clear() }.isFailure)
        assertTrue(backing.all.isEmpty())
        assertTrue(runCatching { vault.clear() }.isFailure)
        rejectCommit = false
        vault.clear()
        assertTrue(backing.all.isEmpty())
    }

    @Test
    fun w005c3_missing_credentials_guard_messages_snapshot() = runBlocking {
        val state = repo.librarySeatRepository.ensureLibrarySeatSession(forceRefresh = false)

        assertTrue(state is LibrarySeatSessionState.CredentialsRequired)
        val requiredMessage = (state as LibrarySeatSessionState.CredentialsRequired).message
        assertEquals(
            "尚未保存统一身份认证凭据；绑定后将加密保存在本地数据库中，Cookie 失效时自动后台登录",
            requiredMessage
        )

        val overview = repo.librarySeatRepository.fetchLibrarySeatOverview()
        assertTrue(overview.isFailure)
        assertEquals(requiredMessage, overview.exceptionOrNull()?.message)

        val action = repo.librarySeatRepository.executeLibrarySeatAction(LibrarySeatActionType.SIGN_IN, bookingId = 123L)
        assertTrue(action.isFailure)
        assertEquals(HautLibrarySeatAuthClient.OFFICIAL_MANUAL_ACTION_MESSAGE, action.exceptionOrNull()?.message)
    }

    @Test
    fun w005c3_blank_credentials_fail_before_any_preference_write() = runBlocking {
        val before = fixture.dataStore.data.first()

        val state = repo.librarySeatRepository.saveLibrarySeatCredentialsAndLogin("  ", "")

        assertTrue(state is LibrarySeatSessionState.AuthError)
        assertEquals("请输入学号和统一身份认证密码", (state as LibrarySeatSessionState.AuthError).message)
        val after = fixture.dataStore.data.first()
        assertEquals(before.asMap(), after.asMap())
    }

    @Test
    fun w005c3_planning_queries_fail_closed_without_library_session() = runBlocking {
        val date = "2026-11-28"
        val region = LibraryStudyRegionItem(42L, "测试自习室")

        assertNull(repo.librarySeatRepository.captureLibrarySeatWebToken(""))

        val regions = repo.librarySeatRepository.fetchLibraryStudyRegions(date)
        assertTrue(regions.isFailure)
        assertEquals("请先登录图书馆账号", regions.exceptionOrNull()?.message)

        val seats = repo.librarySeatRepository.fetchLibraryRegionSeats(region.id, date)
        assertTrue(seats.isFailure)
        assertEquals("请先登录图书馆账号", seats.exceptionOrNull()?.message)

        val cachedRegions = repo.librarySeatRepository.loadLibraryPlanningRegions(date, refresh = false)
        assertTrue(cachedRegions.isFailure)
        assertEquals("请先登录图书馆账号", cachedRegions.exceptionOrNull()?.message)

        val cachedSeats = repo.librarySeatRepository.loadLibraryPlanningSeats(region, date, refresh = false)
        assertTrue(cachedSeats.isFailure)
        assertEquals("请先登录图书馆账号", cachedSeats.exceptionOrNull()?.message)
    }

    @Test
    fun seatPagePlansRejectPreviousBindingEvenWhenTheStudentIsTheSame() = runBlocking {
        val seats = repo.librarySeatRepository
        val plans = repo.libraryBookingPlanRepository
        val first = subjectSnapshot("fixture-student-a")
        val second = subjectSnapshot("fixture-student-b")
        val transport = SeatFixtureTransport(first, second)
        seats.readTransportForTest = transport
        val cloud = plans.librarySeatPageCloudScopes.first()
        val dao = fixture.database.cloudAndParcelDao()
        val planA = storedPagePlan("合成预约甲", first.userInfo.userNo)
        val planB = storedPagePlan("合成预约乙", second.userInfo.userNo)
        dao.upsertLibraryBookingPlan(planA)
        dao.upsertLibraryBookingPlan(planB)
        assertTrue(seats.saveLibrarySeatCredentialsAndLogin(first.userInfo.userNo, "合成读取夹具") is LibrarySeatSessionState.Authenticated)
        val originalOwner = checkNotNull(seats.sessionOwners.first())
        assertEquals(listOf(planA.id), plans.observeLibrarySeatPagePlans(originalOwner, cloud).first()?.plans?.map { it.id })

        transport.rejectNext = true
        assertTrue(seats.saveLibrarySeatCredentialsAndLogin(second.userInfo.userNo, "合成读取夹具") is LibrarySeatSessionState.AuthError)
        val pendingOwner = checkNotNull(seats.sessionOwners.first())
        assertEquals(second.userInfo.userNo, pendingOwner.studentNo)
        assertNull(seats.confirmedSessionOwners.value)
        assertNull(plans.observeLibrarySeatPagePlans(originalOwner, cloud).first())
        assertNull(plans.observeLibrarySeatPagePlans(pendingOwner, cloud).first())
        assertEquals(setOf(planA.id, planB.id), dao.getLibraryBookingPlansSnapshot().map { it.id }.toSet())

        transport.rejectNext = false
        assertTrue(seats.ensureLibrarySeatSession() is LibrarySeatSessionState.Authenticated)
        assertEquals(listOf(planB.id), plans.observeLibrarySeatPagePlans(pendingOwner, cloud).first()?.plans?.map { it.id })
        assertTrue(seats.saveLibrarySeatCredentialsAndLogin(first.userInfo.userNo, "合成读取夹具") is LibrarySeatSessionState.Authenticated)
        val restoredOwner = checkNotNull(seats.sessionOwners.first())
        assertEquals(originalOwner.studentNo, restoredOwner.studentNo)
        assertNull(plans.observeLibrarySeatPagePlans(originalOwner, cloud).first())
        val wrongGeneration = restoredOwner.copy(sessionGeneration = restoredOwner.sessionGeneration + 1)
        assertNull(plans.observeLibrarySeatPagePlans(wrongGeneration, cloud).first())
        assertEquals(listOf(planA.id), plans.observeLibrarySeatPagePlans(restoredOwner, cloud).first()?.plans?.map { it.id })
    }

    @Test
    fun seatPageCloudProjectionUsesLiveGenerationAndFiltersOldPlansAfterSwitchAndLogout() = runBlocking {
        val seats = repo.librarySeatRepository
        val plans = repo.libraryBookingPlanRepository
        val dao = fixture.database.cloudAndParcelDao()
        val school = subjectSnapshot("fixture-student-a")
        seats.readTransportForTest = SeatFixtureTransport(school, subjectSnapshot("fixture-student-b"))
        assertTrue(seats.saveLibrarySeatCredentialsAndLogin(school.userInfo.userNo, "合成读取夹具") is LibrarySeatSessionState.Authenticated)
        val owner = checkNotNull(seats.confirmedSessionOwners.value)
        val local = storedPagePlan("合成本地提醒", owner.studentNo)
        val cloudA = storedPagePlan("合成云端甲", owner.studentNo, "fixture-cloud-a")
        val cloudB = storedPagePlan("合成云端乙", owner.studentNo, "fixture-cloud-b")
        repo.cloudHttpTransportForTest = { _, _, _, _, _ -> error("合成场景不触发远端请求") }
        suspend fun bind(cloudUser: String) {
            repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(XpeachCloudAccountProfile(
                cloudUserId = cloudUser, ssoIssuer = "合成发行方", ssoSubject = "$cloudUser-合成主体",
                displayName = "合成云用户", peachBalanceMicropeach = 0, holdSupported = false,
                accessToken = syntheticCloudBearer(cloudUser), refreshToken = "", linkedAtEpochMillis = 0
            ))
        }
        suspend fun visible(scope: LibrarySeatCloudScope) =
            plans.observeLibrarySeatPagePlans(owner, scope).first()?.plans?.map { it.id }?.toSet()

        dao.upsertLibraryBookingPlan(local)
        dao.upsertLibraryBookingPlan(cloudA)
        bind(checkNotNull(cloudA.ownerCloudUserId))
        val oldCloud = plans.librarySeatPageCloudScopes.first()
        assertEquals(setOf(local.id, cloudA.id), visible(oldCloud))
        var published: LibrarySeatPagePlans? = null
        plans.publishLibrarySeatPagePlans(owner, oldCloud) { published = it }
        assertEquals(setOf(local.id, cloudA.id), published?.plans?.map { it.id }?.toSet())

        // 先提交计划行，旧会话看不到另一云主体的行。
        dao.upsertLibraryBookingPlan(cloudB)
        assertEquals(setOf(local.id, cloudA.id), visible(oldCloud))
        bind(checkNotNull(cloudB.ownerCloudUserId))
        val currentCloud = plans.librarySeatPageCloudScopes.first()
        assertNull(visible(oldCloud))
        // 已读取旧世代，身份先提交后才尝试向页面发布。
        plans.publishLibrarySeatPagePlans(owner, oldCloud) { published = it }
        assertNull(published)
        assertEquals(currentCloud.generation, plans.publishedLibrarySeatCloudGeneration.value)
        assertEquals(setOf(local.id, cloudB.id), visible(currentCloud))

        // 先推进同账号新会话世代，再读取仍带旧诊断的其他归属行。
        bind(checkNotNull(cloudB.ownerCloudUserId))
        val relogin = plans.librarySeatPageCloudScopes.first()
        assertTrue(relogin.generation > currentCloud.generation)
        assertNull(visible(currentCloud))
        assertEquals(setOf(local.id, cloudB.id), visible(relogin))

        val otherSubject = checkNotNull(relogin.session).copy(ssoSubject = "合成旧主体")
        assertNull(visible(relogin.copy(session = otherSubject)))
        assertEquals(CloudUnlinkResult.COMPLETED, repo.confirmCloudUnlinkForTest())
        val signedOut = plans.librarySeatPageCloudScopes.first()
        assertTrue(signedOut.generation > relogin.generation)
        assertNull(signedOut.session)
        assertNull(visible(relogin))
        assertEquals(setOf(local.id), visible(signedOut))
        plans.publishLibrarySeatPagePlans(owner, relogin) { published = it }
        assertNull(published)
        plans.publishLibrarySeatPagePlans(owner, signedOut) { published = it }
        assertEquals(setOf(local.id), published?.plans?.map { it.id }?.toSet())
        assertEquals(setOf(local.id, cloudA.id, cloudB.id), dao.getLibraryBookingPlansSnapshot().map { it.id }.toSet())
    }

    @Test
    fun stopUsesTheClickedGenerationThenOnlyReadsTheSameCloudTaskUntilProvenStopped() = runBlocking {
        val school = subjectSnapshot("fixture-student-a")
        val seats = repo.librarySeatRepository
        seats.readTransportForTest = SeatFixtureTransport(school, subjectSnapshot("fixture-student-b"))
        seats.saveLibrarySeatCredentialsAndLogin(school.userInfo.userNo, "合成读取夹具")
        val owner = checkNotNull(seats.confirmedSessionOwners.value)
        val dao = fixture.database.cloudAndParcelDao()
        val engine = repo.libraryBookingExecutionEngine
        val plan = storedPagePlan("fixture-plan", owner.studentNo, "fixture-cloud").copy(
            status = "ARMED", fireStatus = "ARMED", cloudJobId = "fixture-job", remainingDays = 3
        )
        val writes = java.util.concurrent.CopyOnWriteArrayList<String>()
        val response = java.util.concurrent.atomic.AtomicReference("")
        repo.cloudHttpTransportForTest = { method, url, _, _, _ ->
            when {
                url.endsWith("/cancel") || method == "DELETE" || url.endsWith("/cancel-seat") ||
                    url.endsWith("/execute-now") || url.endsWith("/reservation-plans") -> {
                    writes.add("$method ${url.substringAfter("/api/v1/")}")
                    """{"ok":true}"""
                }
                method == "GET" && url.endsWith("/sync/snapshot") -> response.get()
                else -> """{"ok":false}"""
            }
        }
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(XpeachCloudAccountProfile(
            cloudUserId = "fixture-cloud", ssoIssuer = "合成发行方", ssoSubject = "合成主体",
            displayName = "合成用户", peachBalanceMicropeach = 0, holdSupported = false,
            accessToken = syntheticCloudBearer("fixture-cloud"), refreshToken = "", linkedAtEpochMillis = 0
        ))
        val cloud = repo.libraryBookingPlanRepository.librarySeatPageCloudScopes.first()
        dao.upsertLibraryBookingPlan(plan)
        assertEquals(LibraryDelegationState.NOT_SENT, engine.stopBookingDelegation(
            plan.copy(generation = plan.generation + 1), cloud, owner
        ).state)
        assertEquals(LibraryDelegationState.NOT_SENT, engine.stopBookingDelegation(
            plan, cloud.copy(generation = cloud.generation + 1), owner
        ).state)
        assertTrue(writes.isEmpty())
        assertEquals(plan, dao.getLibraryBookingPlanById(plan.id))

        fun snapshot(job: String, state: String, execution: String, enabled: Boolean) = """
            {"ok":true,"data":{"user":{"cloud_user_id":"fixture-cloud"},
             "reservation_plans":[{"id":"fixture-plan","enabled":$enabled,"user_intent_state":"STOP_REQUESTED"}],
             "reservation_jobs":[{"id":"$job","plan_id":"fixture-plan","booking_local_date":"2041-07-01",
              "state":"$state","external_execution_state":"$execution","user_intent_state":"STOP_REQUESTED"}]}}
        """.trimIndent()
        response.set(snapshot("other-job", "CANCELLED", "NOT_DISPATCHED", false))
        val ambiguous = engine.stopBookingDelegation(plan, cloud, owner)
        assertEquals(LibraryDelegationState.RESULT_UNKNOWN, ambiguous.state)
        val pending = checkNotNull(ambiguous.plan)
        assertEquals("RESULT_UNKNOWN", pending.status)
        assertEquals(pending, dao.getLibraryBookingPlanById(plan.id))
        response.set(snapshot("fixture-job", "CANCELLED", "NOT_DISPATCHED", true))
        assertEquals(LibraryDelegationState.RESULT_UNKNOWN, engine.verifyBookingDelegation(pending, cloud, owner).state)
        val missingIntent = snapshot("fixture-job", "CANCELLED", "NOT_DISPATCHED", false)
            .replaceFirst(""","user_intent_state":"STOP_REQUESTED"""".trimIndent(), "")
        response.set(missingIntent)
        assertEquals(LibraryDelegationState.RESULT_UNKNOWN, engine.verifyBookingDelegation(pending, cloud, owner).state)
        response.set(snapshot("fixture-job", "EXECUTING", "DISPATCH_INTENT", false))
        val processing = engine.verifyBookingDelegation(pending, cloud, owner)
        assertEquals(LibraryDelegationState.PROCESSING, processing.state)
        response.set(snapshot("fixture-job", "CANCELLED", "NOT_DISPATCHED", false))
        val stopped = engine.verifyBookingDelegation(checkNotNull(processing.plan), cloud, owner)
        assertEquals(LibraryDelegationState.STOPPED, stopped.state)
        assertEquals("CANCELLED", stopped.plan?.status)
        assertEquals(0, stopped.plan?.remainingDays)
        assertEquals(stopped.plan, dao.getLibraryBookingPlanById(plan.id))
        val unknownCancel = pending.copy(
            status = "CANCEL_RESULT_UNKNOWN", fireStatus = "CANCEL_RESULT_UNKNOWN", externalBookingId = "fixture-seat"
        )
        dao.upsertLibraryBookingPlan(unknownCancel)
        assertEquals(unknownCancel, engine.verifyBookingDelegation(unknownCancel, cloud, owner).plan)
        response.set("""
            {"ok":true,"data":{"user":{"cloud_user_id":"fixture-cloud"},
             "reservation_plans":[{"id":"fixture-plan","enabled":false,"user_intent_state":"STOP_REQUESTED"}],
             "reservation_jobs":[{"id":"fixture-job","plan_id":"fixture-plan","booking_local_date":"2041-07-01",
              "state":"SCHOOL_CANCELLED","user_intent_state":"STOP_REQUESTED","school_cancellation_state":"SCHOOL_CANCELLED",
              "school_reservation":{"external_booking_id":"fixture-seat","official_status":"SCHOOL_CANCELLED"}}]}}
        """.trimIndent())
        assertEquals("SCHOOL_CANCELLED", engine.verifyBookingDelegation(unknownCancel, cloud, owner).plan?.status)
        assertEquals(listOf("POST reservation-jobs/fixture-job/cancel"), writes)
    }

    private fun storedPagePlan(id: String, student: String, cloud: String? = null) = LibraryBookingPlanEntity(
        id = id, schoolId = fixture.profile.schoolId,
        executionMode = if (cloud == null) BookingExecutionMode.MANUAL_REMINDER.wireName else BookingExecutionMode.CLOUD_HOSTED.wireName,
        targetLocalDate = "2041-07-01", targetLocalTime = "07:00", timezoneId = "Asia/Shanghai",
        precheckAtEpochMillis = 0, finalCheckAtEpochMillis = 0, fireAtEpochMillis = 0,
        precheckStatus = "PENDING", finalCheckStatus = "PENDING", fireStatus = "CONFIRMED",
        preferredAreaName = "合成阅览区", preferredSeatLabel = "合成座位", allowAlternativeSeat = false,
        cloudJobId = null, externalBookingId = null, evidenceSha256 = null, priceMicropeach = 0,
        paymentState = "NOT_REQUIRED", status = "CONFIRMED", stateVersion = 1, generation = 1,
        lastDiagnosticMessage = "合成历史诊断", createdAtEpochMillis = 0, updatedAtEpochMillis = 0,
        ownerCloudUserId = cloud, ownerStudentId = student
    )

    @Test
    fun failedStudentSwitchDropsOldNativeReadsAndOpensCredentialFreeOfficialPages() = runBlocking {
        val seats = repo.librarySeatRepository
        val old = subjectSnapshot("fixture-student-a")
        val next = subjectSnapshot("fixture-student-b")
        val transport = SeatFixtureTransport(old, next)
        seats.readTransportForTest = transport
        val loggedIn = seats.saveLibrarySeatCredentialsAndLogin(old.userInfo.userNo, "合成读取夹具")
        assertTrue(loggedIn is LibrarySeatSessionState.Authenticated)
        assertEquals(old.rawToken, seats.readCachedLibrarySeatSession()?.rawToken)

        // 模拟升级前共享 WebView 中已有的同源登录态和另一服务的授权。
        val cookieManager = CookieManager.getInstance()
        val appWebOrigin = OfficialServiceRoutePolicy.SEAT_BOOKING_ENTRY_URL.substringBefore('#')
        val unrelated = "https://unrelated.example.invalid/"
        cookieManager.setCookie(appWebOrigin, "fixture_web=dummy")
        cookieManager.setCookie(unrelated, "fixture_other=placeholder")

        transport.rejectNext = true
        assertTrue(seats.saveLibrarySeatCredentialsAndLogin(next.userInfo.userNo, "合成读取夹具") is LibrarySeatSessionState.AuthError)
        assertNull(seats.readCachedLibrarySeatSession())
        assertNull(newVault().readSnapshot())
        assertNull(seats.captureLibrarySeatWebToken(old.rawToken))
        assertTrue(seats.fetchLibrarySeatOverview().isFailure)
        assertTrue(seats.fetchLibraryStudyRegions("2099-01-09").isFailure)
        assertTrue(seats.fetchLibraryRegionSeats(21L, "2099-01-09").isFailure)
        assertTrue(seats.executeLibrarySeatAction(LibrarySeatActionType.SIGN_IN, 21L).isFailure)
        val (student, bundle) = repo.cloudIdentityRepository.buildDelegatedCredentialBundle()
        assertEquals(next.userInfo.userNo, student)
        val delegated = JSONObject(checkNotNull(bundle))
        for (key in listOf("raw_token", "cas_tgc", "cas_jsessionid")) assertEquals("", delegated.getString(key))

        val selection = OfficialServiceRoutePolicy.librarySeatManualIntent(false)
        val management = OfficialServiceRoutePolicy.librarySeatManualIntent(true)
        assertFalse(selection.data == management.data)
        for (intent in listOf(selection, management)) {
            assertEquals(Intent.ACTION_VIEW, intent.action)
            assertTrue(intent.categories.orEmpty().contains(Intent.CATEGORY_BROWSABLE))
            assertTrue(OfficialServiceRoutePolicy.isLibrarySeatOrigin(intent.dataString))
            assertNull(intent.data?.encodedQuery)
            assertNull(intent.data?.encodedUserInfo)
            assertNull(intent.extras)
            assertNull(intent.clipData)
            assertFalse(intent.dataString.orEmpty().contains(old.rawToken))
            assertFalse(intent.dataString.orEmpty().contains(old.casTgcCookie.orEmpty()))
        }
        assertTrue(cookieManager.getCookie(appWebOrigin).orEmpty().contains("fixture_web=dummy"))
        assertTrue(cookieManager.getCookie(unrelated).orEmpty().contains("fixture_other=placeholder"))
        assertTrue(transport.usedSeatTokens.isEmpty())

        transport.rejectNext = false
        val recovered = seats.ensureLibrarySeatSession() as LibrarySeatSessionState.Authenticated
        assertEquals(next.userInfo.userNo, recovered.snapshot.owner?.studentNo)
        assertEquals(next.rawToken, recovered.snapshot.rawToken)
        val oldOwner = (loggedIn as LibrarySeatSessionState.Authenticated).snapshot.owner
        assertTrue(seats.fetchLibrarySeatOverview(checkNotNull(oldOwner)).isFailure)
        assertTrue(seats.fetchLibrarySeatOverview(checkNotNull(recovered.snapshot.owner)).isSuccess)
        assertEquals(listOf(next.rawToken), transport.usedSeatTokens)
    }

    @Test
    fun lateCookieRefreshAfterStudentChangeCannotRefillTheVault() = runBlocking {
        val seats = repo.librarySeatRepository
        val old = subjectSnapshot("fixture-student-a")
        val next = subjectSnapshot("fixture-student-b")
        val transport = SeatFixtureTransport(old, next)
        seats.readTransportForTest = transport
        assertTrue(seats.saveLibrarySeatCredentialsAndLogin(old.userInfo.userNo, "合成读取夹具") is LibrarySeatSessionState.Authenticated)
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        transport.onExchange = {
            entered.complete(Unit)
            release.await()
            old
        }
        val inFlight = async(Dispatchers.IO) { seats.ensureLibrarySeatSession(forceRefresh = true) }
        try {
            withTimeout(5_000L) { entered.await() }
            bindStudent(next.userInfo.userNo)
            assertNull(seats.readCachedLibrarySeatSession())
            release.complete(Unit)
            assertTrue(withTimeout(5_000L) { inFlight.await() } is LibrarySeatSessionState.AuthError)
            assertNull(newVault().readSnapshot())
            val current = seats.ensureLibrarySeatSession() as LibrarySeatSessionState.Authenticated
            assertEquals(next.userInfo.userNo, current.snapshot.userInfo.userNo)
            assertEquals(next.rawToken, seats.readCachedLibrarySeatSession()?.rawToken)
        } finally {
            release.complete(Unit)
        }
    }

    @Test
    fun seatHistoryResponseDuringStudentSwitchIsDiscardedAndNotRetriedWithAnotherAccount() = runBlocking {
        val seats = repo.librarySeatRepository
        val old = subjectSnapshot("fixture-student-a")
        val next = subjectSnapshot("fixture-student-b")
        val transport = SeatFixtureTransport(old, next)
        seats.readTransportForTest = transport
        val oldSession = seats.saveLibrarySeatCredentialsAndLogin(old.userInfo.userNo, "合成读取夹具")
            as LibrarySeatSessionState.Authenticated
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        transport.beforeOverview = {
            entered.complete(Unit)
            release.await()
        }
        val inFlight = async(Dispatchers.IO) { seats.fetchLibrarySeatOverview(oldSession.snapshot.owner) }
        try {
            withTimeout(5_000L) { entered.await() }
            bindStudent(next.userInfo.userNo)
            release.complete(Unit)
            assertTrue(withTimeout(5_000L) { inFlight.await() }.isFailure)
            assertEquals(listOf(old.rawToken), transport.usedSeatTokens)
            transport.beforeOverview = {}
            assertTrue(seats.fetchLibrarySeatOverview(checkNotNull(oldSession.snapshot.owner)).isFailure)
            assertTrue(seats.fetchLibrarySeatOverview().isSuccess)
            assertEquals(listOf(old.rawToken, next.rawToken), transport.usedSeatTokens)
        } finally {
            release.complete(Unit)
        }
    }

    @Test
    fun wrongSchoolSubjectAndOldProfileGenerationCannotAuthorizeCachedReads() = runBlocking {
        val seats = repo.librarySeatRepository
        val old = subjectSnapshot("fixture-student-a")
        val next = subjectSnapshot("fixture-student-b")
        val transport = SeatFixtureTransport(old, next)
        seats.readTransportForTest = transport
        assertTrue(seats.saveLibrarySeatCredentialsAndLogin(old.userInfo.userNo, "合成读取夹具") is LibrarySeatSessionState.Authenticated)
        repo.deactivateSession()
        repo.activateSession(2L)
        assertNull(seats.readCachedLibrarySeatSession())
        transport.nextSubjectOverride = old
        assertTrue(seats.saveLibrarySeatCredentialsAndLogin(next.userInfo.userNo, "合成读取夹具") is LibrarySeatSessionState.AuthError)
        assertNull(newVault().readSnapshot())
        transport.nextSubjectOverride = next.copy(userInfo = next.userInfo.copy(userNo = ""))
        assertTrue(seats.ensureLibrarySeatSession() is LibrarySeatSessionState.AuthError)
        assertNull(seats.readCachedLibrarySeatSession())
        assertTrue(transport.usedSeatTokens.isEmpty())
    }

    private suspend fun bindStudent(student: String) {
        repo.syncOrchestrator.saveAuthorizedSyncCredentials(student, "合成读取夹具", "2026", "1")
    }

    private fun subjectSnapshot(student: String): LibrarySeatSessionSnapshot =
        sessionSnapshot("fixture-seat-$student").let { snapshot ->
            snapshot.copy(
                userInfo = snapshot.userInfo.copy(userNo = student),
                refreshSource = LibrarySeatRefreshSource.BACKGROUND_PASSWORD_LOGIN
            )
        }

    private class SeatFixtureTransport(
        private val old: LibrarySeatSessionSnapshot,
        private val next: LibrarySeatSessionSnapshot
    ) : LibrarySeatReadTransport {
        var rejectNext = false
        var nextSubjectOverride: LibrarySeatSessionSnapshot? = null
        var onExchange: (suspend () -> LibrarySeatSessionSnapshot?)? = null
        var beforeOverview: suspend () -> Unit = {}
        val usedSeatTokens = mutableListOf<String>()

        override suspend fun validate(rawToken: String): LibrarySeatUserInfo? =
            listOf(old, next).single { it.rawToken == rawToken }.userInfo

        override suspend fun exchange(tgc: String, session: String?): LibrarySeatSessionSnapshot? =
            checkNotNull(onExchange) { "不应使用旧 Cookie 刷新" }.invoke()

        override suspend fun login(studentNo: String, password: String): Result<LibrarySeatSessionSnapshot> = when (studentNo) {
            old.userInfo.userNo -> Result.success(old)
            next.userInfo.userNo -> if (rejectNext) {
                Result.failure(LibrarySeatAuthException("合成学校登录失败"))
            } else Result.success(nextSubjectOverride ?: next)
            else -> error("未知合成学号")
        }

        override suspend fun overview(rawToken: String): Result<LibrarySeatOverviewSnapshot> {
            usedSeatTokens.add(rawToken)
            beforeOverview()
            return Result.success(LibrarySeatOverviewSnapshot(null, emptyList(), emptyList()))
        }

        override suspend fun regions(rawToken: String, date: String): Result<List<LibraryStudyRegionItem>> =
            error("登录失败时不应读取区域")

        override suspend fun seats(rawToken: String, regionId: Long, date: String): Result<LibraryRegionSeatsSnapshot> =
            error("登录失败时不应读取座位")
    }
}
