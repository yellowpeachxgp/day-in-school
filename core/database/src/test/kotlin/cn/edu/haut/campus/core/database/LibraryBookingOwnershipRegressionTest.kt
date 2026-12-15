package cn.edu.haut.campus.core.database

import android.app.AlarmManager
import android.app.NotificationManager
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.room.Room
import cn.edu.haut.campus.core.campusservices.BookingExecutionMode
import cn.edu.haut.campus.core.campusservices.CloudTokenSecureVault
import cn.edu.haut.campus.core.campusservices.HautLibrarySeatAuthClient
import cn.edu.haut.campus.core.campusservices.LibrarySeatActionType
import cn.edu.haut.campus.core.campusservices.LibrarySeatRefreshSource
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionSnapshot
import cn.edu.haut.campus.core.campusservices.LibrarySeatUserInfo
import cn.edu.haut.campus.core.campusservices.OfficialServiceRoutePolicy
import cn.edu.haut.campus.core.campusservices.OfficialWebScripts
import cn.edu.haut.campus.core.campusservices.TripleScheduleStage
import cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile
import java.io.File
import java.io.IOException
import java.security.Provider
import java.security.Security
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.json.JSONObject
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class LibraryBookingOwnershipRegressionTest {
    private lateinit var fixture: RepairTestFixture
    private lateinit var credentials: AcademicCredentialVault
    // 擦除竞态和只读核实复用云端会话升级测试的内存密钥端口，密封与撤销仍走真实仓库。
    private val cloudKeyProvider = object : Provider("AndroidKeyStore", 1.0, "预约擦除隔离测试密钥端口") {
        init {
            put("KeyStore.AndroidKeyStore", CloudSessionUpgradeTest.TestKeyStore::class.java.name)
            put("KeyGenerator.AES", CloudSessionUpgradeTest.TestKeyGenerator::class.java.name)
        }
    }
    @Volatile private var interruptCloudPublication = false
    @Volatile private var interruptReminderCleanup = false
    private val context get() = RuntimeEnvironment.getApplication()
    private val repo get() = fixture.repository
    private val plans get() = repo.libraryBookingPlanRepository
    private val engine get() = repo.libraryBookingExecutionEngine
    private val dao get() = fixture.database.cloudAndParcelDao()
    private val notifications get() = context.getSystemService(NotificationManager::class.java)
    private val day = LocalDate.of(2099, 2, 3)
    private val beforeBooking = day.atTime(7, 0).atZone(ZoneId.of("Asia/Shanghai")).toInstant().toEpochMilli()
    private val notFound = """{"ok":false,"error":{"code":"NOT_FOUND"}}"""
    private val accepted = """{"ok":true,"data":{"plan_id":"synthetic-parent","job_id":"synthetic-task","status":"ARMED"}}"""
    private val rejected = """{"ok":false,"error":{"code":"STORAGE_PERSISTENCE_FAILED"}}"""
    private val cancelled = """{"ok":true,"data":{"job":{"school_cancellation_state":"SCHOOL_CANCELLED"}}}"""

    @Before
    fun setup() {
        val id = "prof_booking_owner_" + System.nanoTime()
        val partition = isolatedAccountStoragePartition(id)
        val profile = AccountProfileEntity(
            id = id, accountId = "acct_$id", schoolId = "haut", schoolName = "合成学校",
            province = null, city = null, campusId = null, campusName = null,
            timeZoneId = "Asia/Shanghai", label = "合成预约身份", isLegacy = false,
            databaseName = partition.databaseName, preferencesName = partition.preferencesName,
            createdAtEpochMs = 1_000L
        )
        val database = Room.inMemoryDatabaseBuilder(context, HautDatabase::class.java).allowMainThreadQueries().build()
        val file = File.createTempFile("booking_owner_", ".preferences_pb")
        val persistedPrefs = PreferenceDataStoreFactory.create(
            scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined),
            produceFile = { file }
        )
        val prefs = object : DataStore<Preferences> by persistedPrefs {
            override val data = persistedPrefs.data.map { stored ->
                if (interruptReminderCleanup && stored[CampusRepositoryPrefKeys.CLOUD_BOOKING_REMINDER_CLEANUP] != null) {
                    throw IOException("合成中断：Room 落盘后、系统撤销前")
                }
                stored
            }

            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences =
                persistedPrefs.updateData { previous ->
                    val next = transform(previous)
                    if (interruptCloudPublication && previous[CampusRepositoryPrefKeys.CLOUD_IDENTITY_COMMIT_PENDING] != null &&
                        next[CampusRepositoryPrefKeys.CLOUD_IDENTITY_COMMIT_PENDING] == null
                    ) throw IOException("合成中断：Room 完成后的偏好发布失败")
                    next
                }
        }
        credentials = fixtureVault()
        val repository = CampusRepository(
            context, database, prefs, profile, academicCredentialVaultOverride = credentials
        ).also { it.activateSession(1L) }
        fixture = RepairTestFixture(database, repository, prefs, profile, file)
    }

    @After
    fun teardown() {
        try {
            shadowOf(notifications).setNotificationsEnabled(true)
            fixture.close()
        } finally {
            if (Security.getProvider(cloudKeyProvider.name) === cloudKeyProvider) {
                Security.removeProvider(cloudKeyProvider.name)
                CloudSessionUpgradeTest.keys.clear()
            }
        }
    }

    @Test
    fun nativeAndCloudWriteEntrypointsRequireTheOfficialPageWithoutApproval() = runBlocking {
        val history = createPlan().getOrThrow().copy(
            status = "CONFIRMED", externalBookingId = "synthetic-booking", evidenceSha256 = "synthetic-evidence"
        )
        dao.upsertLibraryBookingPlan(history)
        val hint = HautLibrarySeatAuthClient.OFFICIAL_MANUAL_ACTION_MESSAGE
        for (action in LibrarySeatActionType.entries) {
            val native = repo.librarySeatRepository.executeLibrarySeatAction(action, 42L)
            val client = HautLibrarySeatAuthClient.performSeatAction("合成会话", action, 42L)
            assertEquals(hint, native.exceptionOrNull()?.message)
            assertEquals(hint, client.exceptionOrNull()?.message)
        }
        assertEquals(hint, HautLibrarySeatAuthClient.cancelActiveSeatBooking("合成会话", "42").exceptionOrNull()?.message)
        assertEquals(hint, plans.cancelActiveLibrarySeatBooking(history.id, history.externalBookingId).exceptionOrNull()?.message)
        assertEquals(hint, createPlan(BookingExecutionMode.CLOUD_HOSTED).exceptionOrNull()?.message)
        assertEquals(hint, repo.syncOrchestrator.reconfirmAndRestoreCloudBookingPlans().exceptionOrNull()?.message)
        val injectedScript = OfficialWebScripts.buildLibraryTokenSyncScript("合成会话", navigateToSelectRoom = false)
        assertFalse(injectedScript.contains("/seatbook/user/"))
        assertFalse(injectedScript.contains("XMLHttpRequest.prototype.send"))
        assertTrue(OfficialServiceRoutePolicy.isLibrarySeatOrigin(OfficialServiceRoutePolicy.buildAuthenticatedMySeatManageUrl(null)))
        assertEquals(listOf(history), dao.getLibraryBookingPlansSnapshot())
    }

    @Test
    fun handoffWaitingForCloudCannotStopAClaimedReminder() = runBlocking {
        assertHandoffKeepsProgress(notificationsEnabled = false)
    }

    @Test
    fun handoffWaitingForCloudCannotStopTomorrowAfterRollover() = runBlocking {
        assertHandoffKeepsProgress(notificationsEnabled = true)
    }

    private suspend fun assertHandoffKeepsProgress(notificationsEnabled: Boolean) = coroutineScope {
        val wallet = ResponseBarrier()
        val submitted = AtomicInteger()
        bindCloud(balance = 0L) { method, url ->
            when {
                method == "GET" && url.endsWith("/api/v1/me/wallet") ->
                    wallet.respond("""{"ok":true,"data":{"peach_balance":5.0,"micropeach_balance":50000}}""")
                url.endsWith("/api/v1/reservation-plans") -> {
                    submitted.incrementAndGet()
                    accepted
                }
                else -> notFound
            }
        }
        val plan = createPlan(repeatDays = 2).getOrThrow()
        shadowOf(notifications).setNotificationsEnabled(notificationsEnabled)
        val handoff = async(Dispatchers.IO) { createPlan(BookingExecutionMode.CLOUD_HOSTED) }
        try {
            wallet.awaitRequest()
            val progressed = fire(plan)
            if (notificationsEnabled) {
                assertEquals(day.plusDays(1).toString(), progressed.targetLocalDate)
                assertEquals(plan.generation + 1, progressed.generation)
                assertEquals("REMINDER_SENT", dao.getLibraryBookingPlanById(LibrarySeatAlarmSubsystem.reminderArchiveId(plan))?.status)
            } else {
                assertEquals(BOOKING_REMINDER_PENDING, progressed.fireStatus)
            }
            wallet.release()
            assertTrue(withTimeout(10_000L) { handoff.await() }.isFailure)
            assertEquals(0, submitted.get())
            assertEquals(progressed, dao.getLibraryBookingPlanById(plan.id))
            assertTrue(hasFireAlarm(progressed))
        } finally {
            wallet.release()
        }
    }

    @Test
    fun rejectedCloudSubmissionDoesNotRestoreAnObsoleteHandoffOverNewProgress() = runBlocking {
        val reply = ResponseBarrier()
        bindCloud { method, url ->
            if (method == "POST" && url.endsWith("/api/v1/reservation-plans")) reply.respond(rejected) else notFound
        }
        val original = createPlan(repeatDays = 2).getOrThrow()
        val handoff = async(Dispatchers.IO) { createPlan(BookingExecutionMode.CLOUD_HOSTED) }
        try {
            reply.awaitRequest()
            val stopped = checkNotNull(dao.getLibraryBookingPlanById(original.id))
            assertEquals("CANCELLED", stopped.status)
            assertFalse(hasFireAlarm(original))
            // 模拟并发恢复先完成，旧请求返回前新世代已经领取提醒。
            val resumed = original.copy(generation = stopped.generation + 1, stateVersion = stopped.stateVersion + 1)
            dao.upsertLibraryBookingPlan(resumed)
            shadowOf(notifications).setNotificationsEnabled(false)
            val pending = fire(resumed)
            assertEquals(BOOKING_REMINDER_PENDING, pending.fireStatus)
            reply.release()
            assertTrue(withTimeout(10_000L) { handoff.await() }.isFailure)
            assertEquals(pending, dao.getLibraryBookingPlanById(original.id))
            assertTrue(hasFireAlarm(pending))
        } finally {
            reply.release()
        }
    }

    @Test
    fun cloudStopReplyDoesNotReplaceAnAdvancedPlan() = runBlocking {
        val reply = ResponseBarrier()
        bindCloud { method, url ->
            if (method == "POST" && url.endsWith("/cancel")) reply.respond("""{"ok":true}""") else notFound
        }
        val original = createPlan().getOrThrow().copy(
            executionMode = BookingExecutionMode.CLOUD_HOSTED.wireName,
            cloudJobId = "synthetic-cloud-job",
            ownerCloudUserId = "fixture-cloud-owner"
        )
        dao.upsertLibraryBookingPlan(original)
        val stop = async(Dispatchers.IO) { engine.stopInFlightOrQueuedDelegation(original.id) }
        try {
            reply.awaitRequest()
            val latest = original.copy(
                status = "CONFIRMED", fireStatus = "CONFIRMED", stateVersion = original.stateVersion + 1,
                externalBookingId = "synthetic-new-booking", evidenceSha256 = "synthetic-new-evidence"
            )
            dao.upsertLibraryBookingPlan(latest)
            reply.release()
            assertNull(withTimeout(10_000L) { stop.await() })
            assertEquals(latest, dao.getLibraryBookingPlanById(original.id))
        } finally {
            reply.release()
        }
    }

    @Test
    fun cancellingTheCallerAfterDispatchLeavesAnUnknownResultWithoutAnotherWrite() = runBlocking {
        val barrier = ResponseBarrier()
        val writes = AtomicInteger()
        bindCloud { method, url ->
            if (url.endsWith("/cancel") || method == "DELETE") {
                writes.incrementAndGet()
                barrier.respond("""{"ok":true}""")
            } else notFound
        }
        val original = createPlan().getOrThrow().copy(
            executionMode = BookingExecutionMode.CLOUD_HOSTED.wireName,
            cloudJobId = "fixture-job", ownerCloudUserId = "fixture-cloud-owner"
        )
        dao.upsertLibraryBookingPlan(original)
        val stop = async(Dispatchers.IO) { engine.stopInFlightOrQueuedDelegation(original.id) }
        try {
            barrier.awaitRequest()
            assertEquals("RESULT_UNKNOWN", dao.getLibraryBookingPlanById(original.id)?.status)
            stop.cancel()
        } finally {
            barrier.release()
        }
        withTimeout(10_000L) { stop.join() }
        assertTrue(stop.isCancelled)
        assertEquals("RESULT_UNKNOWN", engine.stopInFlightOrQueuedDelegation(original.id)?.status)
        assertEquals(1, writes.get())
    }

    @Test
    fun syncPreservesUnknownStopsAgainstStaleQueuesWithoutSendingThemAgain() = runBlocking {
        bindCloud { _, _ -> notFound }
        val original = createPlan().getOrThrow()
        val pending = listOf("RESULT_UNKNOWN", "DELEGATION_STOPPED_RESULT_UNKNOWN", "CANCEL_RESULT_UNKNOWN")
            .mapIndexed { index, status ->
                original.copy(
                    id = "pending-$index", executionMode = BookingExecutionMode.CLOUD_HOSTED.wireName,
                    ownerCloudUserId = "fixture-cloud-owner", cloudJobId = "pending-job-$index",
                    status = status, fireStatus = if (index == 0) "STOP_PROCESSING" else status,
                    remainingDays = 0, stateVersion = 12, lastDiagnosticMessage = "保留待核回执"
                )
            }
        pending.forEach { dao.upsertLibraryBookingPlan(it) }
        val bodies = java.util.concurrent.CopyOnWriteArrayList<JSONObject>()
        val serverState = java.util.concurrent.atomic.AtomicReference("ARMED")
        repo.cloudHttpTransportForTest = { method, url, body, _, _ ->
            if (url.endsWith("/sync/snapshot")) {
                if (method == "POST") bodies.add(JSONObject(checkNotNull(body)))
                val jobs = pending.joinToString(",") { row ->
                    """{"id":"${row.cloudJobId}","plan_id":"${row.id}","booking_local_date":"$day",
                         "target_local_time":"08:30:00","state":"${serverState.get()}","student_no":"fixture-student-a"}"""
                }
                """{"ok":true,"data":{"auth_version":1,"user":{"cloud_user_id":"fixture-cloud-owner"},
                    "reservation_jobs":[$jobs],"reservation_plans":[],"orders":[],"parcels":[]}}"""
            } else notFound
        }
        for (state in listOf("ARMED", "PRECHECK_OK", "FINAL_CHECK_OK", "EXECUTING", "NEEDS_RECONFIRMATION")) {
            serverState.set(state)
            val snapshot = repo.syncOrchestrator.syncWithCampusCloud().getOrThrow()
            assertEquals(pending.size, snapshot.jobs.size)
            assertTrue(snapshot.needsReconfirmationPlanIds.isEmpty())
            pending.forEach { assertEquals(it, dao.getLibraryBookingPlanById(it.id)) }
        }
        assertTrue(bodies.isNotEmpty())
        bodies.forEach {
            assertFalse(it.has("reservation_cancellations"))
            assertFalse(it.has("reservation_plan_upserts"))
        }
        serverState.set("CANCELLED")
        repo.syncOrchestrator.syncWithCampusCloud().getOrThrow()
        pending.forEach { assertEquals(it, dao.getLibraryBookingPlanById(it.id)) }
        dao.upsertLibraryBookingPlan(pending.first().copy(status = "CANCELLED", fireStatus = "CANCELLED"))
        repo.syncOrchestrator.syncWithCampusCloud().getOrThrow()
        bodies.forEach { assertFalse(it.has("reservation_cancellations")) }
    }

    @Test
    fun lostStopReplySurvivesRestartAndCannotLaunchAnotherWrite() = runBlocking {
        val writes = AtomicInteger()
        bindCloud { method, url ->
            if (url.endsWith("/cancel") || url.endsWith("/cancel-seat") || method == "DELETE") {
                writes.incrementAndGet()
                throw java.net.SocketTimeoutException("合成停止回执超时")
            }
            notFound
        }
        val original = createPlan().getOrThrow().copy(
            executionMode = BookingExecutionMode.CLOUD_HOSTED.wireName,
            cloudJobId = "fixture-job", ownerCloudUserId = "fixture-cloud-owner"
        )
        dao.upsertLibraryBookingPlan(original)
        val pending = checkNotNull(engine.stopInFlightOrQueuedDelegation(original.id))
        assertEquals("RESULT_UNKNOWN", pending.status)
        assertEquals(1, writes.get())
        reopenRepository { method, _, _, _, _ ->
            if (method != "GET") writes.incrementAndGet()
            notFound
        }
        engine.rescheduleActiveLocalBookingPlans(beforeBooking)
        assertEquals(pending, engine.stopInFlightOrQueuedDelegation(original.id))
        assertEquals(pending, dao.getLibraryBookingPlanById(original.id))
        assertFalse(hasFireAlarm(pending))
        assertTrue(createPlan().isFailure)
        assertEquals(1, writes.get())
    }

    /** 对应云端 buildUserSyncSnapshot 的父行、目标任务和跨日续期任务。 */
    private fun stopSnapshot(
        intent: String = "STOP_REQUESTED",
        mutate: (JSONObject, JSONObject, JSONObject) -> Unit = { _, _, _ -> }
    ): String {
        val root = JSONObject("""
            {"ok":true,"data":{"user":{"cloud_user_id":"fixture-cloud-owner"},
             "reservation_plans":[{"id":"fixture-parent","enabled":false,"user_intent_state":"$intent"}],
             "reservation_jobs":[
              {"id":"fixture-job","plan_id":"fixture-parent","booking_local_date":"$day",
               "state":"CANCELLED","display_status":"DELEGATION_STOPPED","external_execution_state":"NOT_DISPATCHED",
               "school_cancellation_state":"NOT_REQUESTED","school_reservation":null,
               "parent_plan_enabled":false,"parent_plan_user_intent_state":"$intent","user_intent_state":"$intent"},
              {"id":"fixture-next","plan_id":"fixture-parent","booking_local_date":"${day.plusDays(1)}",
               "state":"CANCELLED","display_status":"DELEGATION_STOPPED","external_execution_state":"NOT_DISPATCHED",
               "parent_plan_enabled":false,"parent_plan_user_intent_state":"$intent","user_intent_state":"$intent"},
              {"id":"unrelated","plan_id":"other-plan","state":"ARMED","_stopPersistencePending":true}
             ]}}
        """.trimIndent())
        val data = root.getJSONObject("data")
        val jobs = data.getJSONArray("reservation_jobs")
        mutate(data.getJSONArray("reservation_plans").getJSONObject(0), jobs.getJSONObject(0), jobs.getJSONObject(1))
        return root.toString()
    }

    private suspend fun confirmReadOnlySeatOwner() {
        val seats = repo.librarySeatRepository
        seats.readTransportForTest = object : LibrarySeatReadTransport {
            override suspend fun login(studentNo: String, password: String) = Result.success(
                LibrarySeatSessionSnapshot(
                    "fixture-seat-$studentNo", null, null, LibrarySeatUserInfo(studentNo, "合成同学", "", "", "0"),
                    beforeBooking, LibrarySeatRefreshSource.BACKGROUND_PASSWORD_LOGIN
                )
            )
            override suspend fun validate(rawToken: String): Nothing = error("未预期的校验")
            override suspend fun exchange(tgc: String, session: String?): Nothing = error("未预期的换票")
            override suspend fun overview(rawToken: String): Nothing = error("不得查询学校预约")
            override suspend fun regions(rawToken: String, date: String): Nothing = error("不得查询学校区域")
            override suspend fun seats(rawToken: String, regionId: Long, date: String): Nothing = error("不得查询学校座位")
        }
        seats.ensureLibrarySeatSession(forceRefresh = true)
    }

    @Test
    fun stopRequiresDurableConsistentIntentForTheWholePlanBeforeReadOnlyRecovery() = runBlocking {
        val reply = java.util.concurrent.atomic.AtomicReference(stopSnapshot { parent, job, sibling ->
            // 严格落盘失败时，快照已经是 CANCELLED，但父计划及相关任务都还带标记。
            listOf(parent, job, sibling).forEach { it.put("_stopPersistencePending", true) }
        })
        val writes = java.util.concurrent.CopyOnWriteArrayList<String>()
        val reads = AtomicInteger()
        bindCloud(useSealedSession = true) { _, _ -> notFound }
        confirmReadOnlySeatOwner()
        val owner = checkNotNull(repo.librarySeatRepository.confirmedSessionOwners.value)
        val cloud = plans.librarySeatPageCloudScopes.first()
        val original = createPlan().getOrThrow().copy(
            executionMode = BookingExecutionMode.CLOUD_HOSTED.wireName,
            cloudJobId = "fixture-job", ownerCloudUserId = "fixture-cloud-owner"
        )
        dao.upsertLibraryBookingPlan(original)
        // 从用户发起停止的边界计数，登录和准备计划时的同步不属于本次操作。
        repo.cloudHttpTransportForTest = { method, url, _, _, _ ->
            when {
                method == "GET" && url.endsWith("/sync/snapshot") -> {
                    reads.incrementAndGet()
                    reply.get()
                }
                method != "GET" -> {
                    writes.add("$method ${url.substringAfter("/api/v1/")}")
                    rejected
                }
                else -> notFound
            }
        }
        val first = engine.stopBookingDelegation(original, cloud, owner)
        assertEquals(LibraryDelegationState.RESULT_UNKNOWN, first.state)
        val pending = checkNotNull(first.plan)
        assertEquals("RESULT_UNKNOWN", pending.status)
        assertEquals(pending, dao.getLibraryBookingPlanById(original.id))
        assertEquals(1, reads.get())

        suspend fun expectUnknown(label: String, snapshot: String, expected: LibraryBookingPlanEntity = pending) {
            reply.set(snapshot)
            val before = reads.get()
            val result = engine.verifyBookingDelegation(expected, cloud, owner)
            assertEquals(label, before + 1, reads.get())
            assertEquals(label, LibraryDelegationState.RESULT_UNKNOWN, result.state)
            assertEquals(label, expected, result.plan)
            assertEquals(label, expected, dao.getLibraryBookingPlanById(original.id))
        }
        for (index in 0..2) {
            fun change(update: (JSONObject) -> Unit) = stopSnapshot { parent, job, sibling ->
                update(listOf(parent, job, sibling)[index])
            }
            expectUnknown("待落盘 $index", change { it.put("_stopPersistencePending", true) })
            expectUnknown("异常标记 $index", change { it.put("_stopPersistencePending", "false") })
            expectUnknown("缺失意图 $index", change { it.remove("user_intent_state") })
            for (intent in listOf("ACTIVE", "NEEDS_RECONFIRMATION", "UNKNOWN", "REVOKED")) {
                expectUnknown("冲突意图 $index $intent", change { it.put("user_intent_state", intent) })
            }
        }
        expectUnknown("父计划仍启用", stopSnapshot { parent, _, _ -> parent.put("enabled", true) })
        expectUnknown("目标任务的父计划投影冲突", stopSnapshot { _, job, _ -> job.put("parent_plan_enabled", true) })
        expectUnknown("续期任务的父计划投影冲突", stopSnapshot { _, _, sibling ->
            sibling.put("parent_plan_user_intent_state", "ACTIVE")
        })
        expectUnknown("续期任务仍在派发", stopSnapshot { _, _, sibling ->
            sibling.put("external_execution_state", "DISPATCH_INTENT")
        })
        val booking = "fixture-reservation"
        fun cancelSnapshot(
            change: (JSONObject, JSONObject, JSONObject) -> Unit = { _, _, _ -> }
        ) = stopSnapshot("REVOKED") { _, job, sibling ->
            val receipt = JSONObject().put("job_id", "fixture-job").put("plan_id", "fixture-parent")
                .put("external_booking_id", booking).put("official_status", "SCHOOL_CANCELLED")
            job.put("state", "SCHOOL_CANCELLED").put("display_status", "SCHOOL_CANCELLED")
                .put("external_execution_state", "SCHOOL_CONFIRMED")
                .put("school_cancellation_state", "SCHOOL_CANCELLED").put("school_reservation", receipt)
            change(job, receipt, sibling)
        }
        val pendingSibling = cancelSnapshot { _, _, sibling -> sibling.put("_stopPersistencePending", true) }
        expectUnknown("续期任务未落盘时不得确认退座", pendingSibling)
        expectUnknown("同组其他回执尚未落盘", cancelSnapshot { _, _, sibling ->
            sibling.put("schoolReservation", JSONObject().put("_stopPersistencePending", true))
        })
        expectUnknown("嵌套回执不能把相互矛盾的状态写成已确认", cancelSnapshot { job, receipt, _ ->
            job.put("state", "CONFIRMED").put("display_status", "CONFIRMED")
                .put("school_cancellation_state", "NOT_REQUESTED")
            receipt.put("seat_alias", "合成座位").put("region_alias", "合成阅览区").put("evidence_sha256", "合成证据")
        })
        reply.set(stopSnapshot { _, job, _ ->
            job.put("state", "EXECUTING").put("display_status", "DELEGATION_STOPPED_RESULT_UNKNOWN")
                .put("external_execution_state", "DISPATCH_INTENT")
        })
        val processing = engine.verifyBookingDelegation(pending, cloud, owner)
        assertEquals(LibraryDelegationState.PROCESSING, processing.state)
        val inFlight = checkNotNull(processing.plan)
        reply.set(stopSnapshot { _, _, sibling -> sibling.put("_stopPersistencePending", true) })
        val unresolved = engine.verifyBookingDelegation(inFlight, cloud, owner)
        assertEquals(LibraryDelegationState.RESULT_UNKNOWN, unresolved.state)
        assertEquals(inFlight.updatedAtEpochMillis, unresolved.plan?.updatedAtEpochMillis)
        reply.set(stopSnapshot())
        val stopped = engine.verifyBookingDelegation(checkNotNull(unresolved.plan), cloud, owner)
        assertEquals(LibraryDelegationState.STOPPED, stopped.state)
        assertEquals("CANCELLED", stopped.plan?.status)
        assertEquals(stopped.plan, dao.getLibraryBookingPlanById(original.id))

        val unknownCancel = pending.copy(
            status = "CANCEL_RESULT_UNKNOWN", fireStatus = "CANCEL_RESULT_UNKNOWN", externalBookingId = booking
        )
        dao.upsertLibraryBookingPlan(unknownCancel)
        expectUnknown("续期任务仍待落盘", pendingSibling, unknownCancel)
        for (value in listOf(true, "false", 0, JSONObject.NULL)) {
            val snapshot = cancelSnapshot { _, receipt, _ -> receipt.put("_stopPersistencePending", value) }
            expectUnknown("学校回执待落盘或标记无效", snapshot, unknownCancel)
        }
        for ((key, value) in listOf(
            "cloud_user_id" to "foreign", "school_id" to "other-school", "student_no" to "other-student",
            "plan_id" to "another-parent", "job_id" to "another-task", "job_id" to 1,
            "school_cancellation_state" to "CANCEL_RESULT_UNKNOWN", "official_status" to "CONFIRMED",
            "external_booking_id" to "different", "external_booking_id" to JSONObject.NULL
        )) {
            val snapshot = cancelSnapshot { _, receipt, _ -> receipt.put(key, value) }
            expectUnknown("学校回执字段不一致：$key", snapshot, unknownCancel)
        }
        expectUnknown("不得在两份学校回执中择一", cancelSnapshot { job, _, _ ->
            job.put("schoolReservation", JSONObject().put("plan_id", "other-parent"))
        }, unknownCancel)
        expectUnknown("任务与学校预约号不一致", cancelSnapshot { job, _, _ ->
            job.put("external_booking_id", "other-booking")
        }, unknownCancel)
        expectUnknown("旧确认凭据不是同一笔预约", cancelSnapshot { _, receipt, _ ->
            receipt.put("confirmed_booking_evidence", JSONObject().put("external_booking_id", "other-booking"))
        }, unknownCancel)
        expectUnknown("目标任务还在派发", cancelSnapshot { job, _, _ ->
            job.put("external_execution_state", "DISPATCH_INTENT")
        }, unknownCancel)
        expectUnknown("续期任务误用目标任务回执", cancelSnapshot { _, receipt, sibling ->
            sibling.put("school_reservation", receipt)
        }, unknownCancel)
        expectUnknown("原确认凭据仍待落盘", cancelSnapshot { _, receipt, _ ->
            receipt.put("confirmed_booking_evidence", JSONObject().put("_stopPersistencePending", true))
        }, unknownCancel)
        expectUnknown("重复任务编号", cancelSnapshot { _, _, sibling ->
            sibling.put("id", "fixture-job")
        }, unknownCancel)
        expectUnknown("退座展示状态不明确", cancelSnapshot { job, _, _ ->
            job.put("display_status", JSONObject.NULL)
        }, unknownCancel)
        // 老版回执不含可选计划编号和持久化标记，仍能凭唯一任务及一致的原预约号核实。
        reply.set(cancelSnapshot { _, receipt, _ -> receipt.remove("plan_id") })
        val legacy = engine.verifyBookingDelegation(unknownCancel, cloud, owner)
        assertEquals("SCHOOL_CANCELLED", legacy.plan?.status)
        assertEquals(booking, legacy.plan?.externalBookingId)
        assertEquals(legacy.plan, dao.getLibraryBookingPlanById(original.id))
        dao.upsertLibraryBookingPlan(unknownCancel)
        reply.set(cancelSnapshot { job, receipt, _ ->
            job.remove("school_reservation")
            job.put("schoolReservation", receipt.put("_stopPersistencePending", false)
                .put("school_cancellation_state", "SCHOOL_CANCELLED").put("school_id", original.schoolId)
                .put("cloud_user_id", original.ownerCloudUserId).put("student_no", original.ownerStudentId))
        })
        val cancelled = engine.verifyBookingDelegation(unknownCancel, cloud, owner)
        assertEquals(LibraryDelegationState.STOPPED, cancelled.state)
        assertEquals("SCHOOL_CANCELLED", cancelled.plan?.status)
        assertEquals(booking, cancelled.plan?.externalBookingId)
        assertEquals(cancelled.plan, dao.getLibraryBookingPlanById(original.id))
        assertEquals(listOf("POST reservation-jobs/fixture-job/cancel"), writes)
    }

    @Test
    fun cloudReadbackKeepsTheSchoolReceiptWhenConfirmationWonTheRace() = runBlocking {
        val stopped = assertConfirmedStop("fixture-booking")
        assertTrue(stopped.lastDiagnosticMessage.orEmpty().contains("学校已确认"))
    }

    @Test
    fun mockCloudConfirmationIsExplicitlyMarkedAsSimulated() = runBlocking {
        val stopped = assertConfirmedStop("haut_mock_fixture")
        assertTrue(stopped.lastDiagnosticMessage.orEmpty().contains("模拟"))
        assertFalse(stopped.lastDiagnosticMessage.orEmpty().contains("学校已确认"))
    }

    private suspend fun assertConfirmedStop(bookingId: String): LibraryBookingPlanEntity {
        val seatWrites = AtomicInteger()
        bindCloud { method, url ->
            when {
                url.endsWith("/cancel-seat") || url.endsWith("/execute-now") -> {
                    seatWrites.incrementAndGet()
                    notFound
                }
                method == "GET" && url.endsWith("/sync/snapshot") -> """
                    {"ok":true,"data":{"user":{"cloud_user_id":"fixture-cloud-owner"},
                     "reservation_plans":[{"id":"fixture-parent","enabled":false,"user_intent_state":"REVOKED"}],
                     "reservation_jobs":[{"id":"fixture-job","plan_id":"fixture-parent",
                      "booking_local_date":"$day","state":"CONFIRMED","user_intent_state":"REVOKED",
                      "parent_plan_enabled":false,"parent_plan_user_intent_state":"REVOKED",
                      "display_status":"DELEGATION_STOPPED_SCHOOL_CONFIRMED","school_cancellation_state":"MANUAL_ACTION_REQUIRED",
                      "external_execution_state":"SCHOOL_CONFIRMED","school_reservation":{"job_id":"fixture-job",
                      "external_booking_id":"$bookingId","seat_alias":"合成座位","region_alias":"合成阅览区",
                      "evidence_sha256":"fixture-evidence"}}]}}
                """.trimIndent()
                else -> notFound
            }
        }
        val original = createPlan().getOrThrow().copy(
            executionMode = BookingExecutionMode.CLOUD_HOSTED.wireName,
            cloudJobId = "fixture-job", ownerCloudUserId = "fixture-cloud-owner",
            status = "EXECUTING", fireStatus = "DISPATCH_INTENT"
        )
        dao.upsertLibraryBookingPlan(original)
        val stopped = checkNotNull(engine.stopInFlightOrQueuedDelegation(original.id))
        assertEquals("DELEGATION_STOPPED_SCHOOL_CONFIRMED", stopped.status)
        assertEquals(bookingId, stopped.externalBookingId)
        assertEquals("fixture-evidence", stopped.evidenceSha256)
        assertEquals(stopped, dao.getLibraryBookingPlanById(original.id))
        assertEquals(0, seatWrites.get())
        return stopped
    }

    @Test
    fun acceptedCloudCreateAfterAcademicSwitchDoesNotInsertOldTask() = runBlocking {
        assertLateCreateIsDiscarded(erase = false)
    }

    @Test
    fun acceptedCloudCreateAfterEraseDoesNotInsertOldTask() = runBlocking {
        assertLateCreateIsDiscarded(erase = true)
    }

    private suspend fun assertLateCreateIsDiscarded(erase: Boolean) = coroutineScope {
        val reply = ResponseBarrier()
        bindCloud(useSealedSession = erase) { method, url ->
            if (method == "POST" && url.endsWith("/api/v1/reservation-plans")) reply.respond(accepted) else notFound
        }
        val pending = async(Dispatchers.IO) { createPlan(BookingExecutionMode.CLOUD_HOSTED) }
        try {
            reply.awaitRequest()
            if (erase) repo.profileDataWiper.wipeAllPersonalData()
            saveStudent("fixture-student-b")
            val kept = createPlan().getOrThrow()
            reply.release()
            assertTrue(withTimeout(10_000L) { pending.await() }.isFailure)
            assertEquals(listOf(kept), dao.getLibraryBookingPlansSnapshot())
        } finally {
            reply.release()
        }
    }

    @Test
    fun oldCancelReceiptAfterAcademicSwitchKeepsHistoryUnderOldOwner() = runBlocking {
        assertOldCancelIsDiscarded(erase = false)
    }

    @Test
    fun oldCancelReceiptAfterEraseDoesNotResurrectBookingAndEvidence() = runBlocking {
        assertOldCancelIsDiscarded(erase = true)
    }

    private suspend fun assertOldCancelIsDiscarded(erase: Boolean) = coroutineScope {
        val reply = ResponseBarrier()
        bindCloud(useSealedSession = erase) { method, url ->
            if (method == "POST" && url.endsWith("/cancel-seat")) reply.respond(cancelled) else notFound
        }
        val old = oldConfirmedPlan()
        val pending = async(Dispatchers.IO) { plans.cancelActiveLibrarySeatBooking(old.id, old.externalBookingId) }
        try {
            reply.awaitRequest()
            if (erase) repo.profileDataWiper.wipeAllPersonalData()
            saveStudent("fixture-student-b")
            val replacement = createPlan().getOrThrow()
            reply.release()
            assertTrue(withTimeout(10_000L) { pending.await() }.isFailure)
            assertEquals(if (erase) null else old, dao.getLibraryBookingPlanById(old.id))
            assertEquals(replacement, dao.getLibraryBookingPlanById(replacement.id))
            if (erase) assertEquals(listOf(replacement), dao.getLibraryBookingPlansSnapshot())
        } finally {
            reply.release()
        }
    }

    @Test
    fun currentSyntheticCancelReceiptPreservesBookingEvidence() = runBlocking {
        bindCloud { method, url ->
            if (method == "POST" && url.endsWith("/cancel-seat")) cancelled else notFound
        }
        val old = oldConfirmedPlan()
        assertTrue(plans.cancelActiveLibrarySeatBooking(old.id, old.externalBookingId).isSuccess)
        val recorded = checkNotNull(dao.getLibraryBookingPlanById(old.id))
        assertEquals("SCHOOL_CANCELLED", recorded.status)
        assertEquals(old.generation + 1, recorded.generation)
        assertEquals(old.externalBookingId, recorded.externalBookingId)
        assertEquals(old.evidenceSha256, recorded.evidenceSha256)
    }

    private suspend fun oldConfirmedPlan(): LibraryBookingPlanEntity {
        val old = createPlan().getOrThrow().copy(
            executionMode = BookingExecutionMode.CLOUD_HOSTED.wireName,
            status = "CONFIRMED",
            fireStatus = "CONFIRMED",
            cloudJobId = "synthetic-old-cloud-job",
            externalBookingId = "synthetic-old-booking",
            evidenceSha256 = "synthetic-old-evidence",
            ownerCloudUserId = "fixture-cloud-owner"
        )
        dao.upsertLibraryBookingPlan(old)
        return old
    }

    @Test
    fun cloudAccountSwitchCancelsOnlyExplicitlyOwnedReminders() = runBlocking {
        bindCloud { _, _ -> notFound }
        val old = createPlan().getOrThrow().copy(ownerCloudUserId = "fixture-cloud-owner")
        dao.upsertLibraryBookingPlan(old)
        val sent = fire(old)
        assertEquals("REMINDER_SENT", sent.fireStatus)
        val oldTag = LibrarySeatAlarmSubsystem.reminderNotificationTag(fixture.profile.id, old)
        val otherTag = LibrarySeatAlarmSubsystem.reminderNotificationTag("prof_fixture_other", old)
        postFixtureNotification(old, otherTag)
        assertTrue(notifications.activeNotifications.any { it.tag == oldTag })

        loginCloud("fixture-next-cloud-owner", 50_000L)

        assertFalse(notifications.activeNotifications.any { it.tag == oldTag })
        assertTrue(notifications.activeNotifications.any { it.tag == otherTag })
        assertEquals(sent, dao.getLibraryBookingPlanById(old.id))
    }

    @Test
    fun oldUnlinkReplyCannotClearReboundCloudAccountOrItsReminders() = runBlocking {
        assertStaleUnlinkRejected("fixture-next-cloud-owner")
    }

    @Test
    fun oldUnlinkReplyCannotClearSameCloudAccountAfterRelogin() = runBlocking {
        assertStaleUnlinkRejected("fixture-cloud-owner")
    }

    private suspend fun assertStaleUnlinkRejected(reboundUser: String) = coroutineScope {
        bindCloud { _, _ -> notFound }
        val oldGeneration = plans.librarySeatPageCloudScopes.first().generation
        val original = createPlan().getOrThrow().copy(ownerCloudUserId = "fixture-cloud-owner")
        dao.upsertLibraryBookingPlan(original)
        val barrier = ResponseBarrier()
        repo.cloudHttpTransportForTest = { _, url, body, bearer, _ ->
            if (url.endsWith("/auth/logout-all") && JSONObject(body.orEmpty()).optBoolean("unlink_xpeach")) {
                assertTrue(bearer == fixtureAccessToken())
                barrier.respond("""{"ok":true}""")
            } else notFound
        }
        val unlink = async(Dispatchers.IO) { repo.confirmCloudUnlinkForTest(throughExistingUnlinkTransport = true) }
        try {
            barrier.awaitRequest()
            withTimeout(8_000) { loginCloud(reboundUser, 60_000L) }
            val rebound = checkNotNull(repo.cloudIdentityRepository.snapshotCloudIdentitySession())
            assertEquals(reboundUser, rebound.cloudUserId)
            assertTrue(rebound.generation > oldGeneration)
            val newReminder = original.copy(id = "plan_fixture_rebound", ownerCloudUserId = reboundUser)
            dao.upsertLibraryBookingPlan(newReminder)
            val tag = LibrarySeatAlarmSubsystem.reminderNotificationTag(fixture.profile.id, newReminder)
            assertEquals("REMINDER_SENT", fire(newReminder).fireStatus)
            barrier.release()
            assertEquals(CloudUnlinkResult.SESSION_CHANGED, withTimeout(10_000) { unlink.await() })
            assertEquals(rebound, repo.cloudIdentityRepository.snapshotCloudIdentitySession())
            assertEquals("REMINDER_SENT", dao.getLibraryBookingPlanById(newReminder.id)?.fireStatus)
            assertTrue(notifications.activeNotifications.any { it.tag == tag })
        } finally {
            barrier.release()
        }
    }

    @Test
    fun oldSwitchReplyCannotReplaceBindingThatWonAnUnlinkAndRelogin() = runBlocking {
        bindCloud { _, _ -> notFound }
        val oldCloudPlan = createPlan().getOrThrow().copy(
            ownerCloudUserId = "fixture-cloud-owner",
            executionMode = BookingExecutionMode.CLOUD_HOSTED.wireName,
            cloudJobId = "synthetic-server-job"
        )
        dao.upsertLibraryBookingPlan(oldCloudPlan)
        val barrier = ResponseBarrier()
        val globalRequests = AtomicInteger()
        val deviceRequests = AtomicInteger()
        repo.cloudHttpTransportForTest = { method, url, body, bearer, _ ->
            when {
                url.endsWith("/auth/logout") -> {
                    assertEquals("POST", method)
                    assertEquals(fixtureCloudFamily, JSONObject(body.orEmpty()).optString("expected_family_id"))
                    assertFalse(JSONObject(body.orEmpty()).has("unlink_xpeach"))
                    assertTrue(bearer == fixtureAccessToken())
                    deviceRequests.incrementAndGet()
                    barrier.respond("""{"ok":true,"code":"LOGGED_OUT","data":{"revoked":true}}""")
                }
                url.endsWith("/auth/logout-all") -> {
                    assertTrue(JSONObject(body.orEmpty()).optBoolean("unlink_xpeach"))
                    assertTrue(bearer == fixtureAccessToken("fixture-losing-cloud"))
                    globalRequests.incrementAndGet()
                    """{"ok":true}"""
                }
                else -> notFound
            }
        }
        val switching = async(Dispatchers.IO) { runCatching { loginCloud("fixture-losing-cloud", 70_000L) } }
        try {
            barrier.awaitRequest()
            assertEquals(0, globalRequests.get())
            assertEquals("fixture-losing-cloud", repo.cloudIdentityRepository.snapshotCloudIdentitySession()?.cloudUserId)
            assertEquals("DELEGATION_STOPPED_RESULT_UNKNOWN", dao.getLibraryBookingPlanById(oldCloudPlan.id)?.status)
            assertEquals(CloudUnlinkResult.COMPLETED,
                withTimeout(8_000) { repo.confirmCloudUnlinkForTest(throughExistingUnlinkTransport = true) })
            assertEquals(1, globalRequests.get())
            assertNull(repo.cloudIdentityRepository.snapshotCloudIdentitySession())
            loginCloud("fixture-cloud-owner", 60_000L, revision = "fresh")
            val restored = checkNotNull(repo.cloudIdentityRepository.snapshotCloudIdentitySession())
            assertTrue(createPlan().isFailure)
            val reminder = createPlan(date = day.plusDays(1)).getOrThrow().copy(ownerCloudUserId = restored.cloudUserId)
            dao.upsertLibraryBookingPlan(reminder)
            val tag = LibrarySeatAlarmSubsystem.reminderNotificationTag(fixture.profile.id, reminder)
            assertEquals("REMINDER_SENT", fire(reminder).fireStatus)
            barrier.release()
            assertTrue(withTimeout(10_000) { switching.await() }.isFailure)
            assertEquals(1, deviceRequests.get())
            assertEquals(1, globalRequests.get())
            assertEquals(restored, repo.cloudIdentityRepository.snapshotCloudIdentitySession())
            assertTrue(repo.cloudIdentityRepository.resolveValidCloudAccessToken() == fixtureAccessToken(revision = "fresh"))
            assertTrue(notifications.activeNotifications.any { it.tag == tag })
        } finally {
            barrier.release()
        }
    }

    @Test
    fun protectedUnlinkClosesRejectedConfirmationsWithoutRetryOrLocalMutation() = runBlocking {
        bindCloud { _, _ -> notFound }
        val identity = repo.cloudIdentityRepository
        val binding = checkNotNull(dao.getCloudIdentityBindingSnapshot())
        val current = identity.snapshotCloudIdentitySession()
        val reminder = createPlan().getOrThrow().copy(ownerCloudUserId = binding.cloudUserId)
        dao.upsertLibraryBookingPlan(reminder)
        assertEquals("REMINDER_SENT", fire(reminder).fireStatus)
        val tag = LibrarySeatAlarmSubsystem.reminderNotificationTag(fixture.profile.id, reminder)
        val writes = AtomicInteger()
        for ((code, result) in listOf(
            "CLOUD_AUTH_REQUIRED" to CloudUnlinkResult.AUTH_REQUIRED,
            "CONFLICT" to CloudUnlinkResult.NEEDS_CONFIRMATION
        )) {
            repo.cloudHttpTransportForTest = { method, url, body, bearer, _ ->
                when {
                    url.endsWith(fixtureCloudUnlinkPreviewPath) -> {
                        check(method == "GET" && bearer == fixtureAccessToken())
                        fixtureUnlinkPreview(binding)
                    }
                    url.endsWith(fixtureCloudUnlinkPath) -> {
                        check(method == "POST" && bearer == fixtureAccessToken())
                        val payload = JSONObject(body.orEmpty())
                        check(payload.opt("unlink_xpeach") == true &&
                            payload.optString("logout_all_precondition") == fixtureLogoutPrecondition)
                        writes.incrementAndGet()
                        """{"ok":false,"error":{"code":"$code"}}"""
                    }
                    else -> notFound
                }
            }
            val before = writes.get()
            val confirmation = identity.prepareCloudUnlink(binding.cloudUserId)
            assertEquals(before, writes.get())
            assertEquals(result, identity.unlinkXpeachCloudAccountAndRevokeCloudPlans(confirmation))
            assertEquals(CloudUnlinkResult.SESSION_CHANGED, identity.unlinkXpeachCloudAccountAndRevokeCloudPlans(confirmation))
            assertEquals(before + 1, writes.get())
            assertFalse(identity.cloudUnlinkNeedsVerification.first())
            assertEquals(current, identity.snapshotCloudIdentitySession())
            assertTrue(notifications.activeNotifications.any { it.tag == tag })
        }
    }

    @Test
    fun staleLocalConfirmationAndLegacyPreviewCannotSendGlobalUnlink() = runBlocking {
        bindCloud { _, _ -> notFound }
        val identity = repo.cloudIdentityRepository
        val binding = checkNotNull(dao.getCloudIdentityBindingSnapshot())
        val writes = AtomicInteger()
        var includeProof = true
        repo.cloudHttpTransportForTest = { _, url, _, _, _ ->
            when {
                url.endsWith(fixtureCloudUnlinkPreviewPath) ->
                    fixtureUnlinkPreview(binding, if (includeProof) fixtureLogoutPrecondition else "")
                url.endsWith(fixtureCloudUnlinkPath) -> {
                    writes.incrementAndGet()
                    fixtureUnlinkAck(binding.cloudUserId)
                }
                else -> notFound
            }
        }
        val oldConfirmation = identity.prepareCloudUnlink(binding.cloudUserId)
        loginCloud(binding.cloudUserId, 61_000L, revision = "fresh")
        assertEquals(CloudUnlinkResult.SESSION_CHANGED, identity.unlinkXpeachCloudAccountAndRevokeCloudPlans(oldConfirmation))
        includeProof = false
        assertTrue(runCatching { identity.prepareCloudUnlink(binding.cloudUserId) }.isFailure)
        assertEquals(0, writes.get())
        assertFalse(identity.cloudUnlinkNeedsVerification.first())
        assertEquals(61_000L, dao.getCloudIdentityBindingSnapshot()?.peachBalanceMicropeach)
    }

    @Test
    fun unknownServerCommitRequiresReadThenNewExplicitConfirmation() = runBlocking {
        bindCloud { _, _ -> notFound }
        val binding = checkNotNull(dao.getCloudIdentityBindingSnapshot())
        val writes = AtomicInteger()
        val reads = AtomicInteger()
        repo.cloudHttpTransportForTest = { method, url, body, _, _ ->
            when {
                url.endsWith(fixtureCloudUnlinkPreviewPath) -> {
                    check(method == "GET")
                    reads.incrementAndGet()
                    fixtureUnlinkPreview(binding)
                }
                url.endsWith(fixtureCloudUnlinkPath) -> {
                    check(method == "POST" && JSONObject(body.orEmpty()).optString("logout_all_precondition") == fixtureLogoutPrecondition)
                    if (writes.incrementAndGet() == 1) """{"ok":false,"error":{"code":"STORAGE_COMMIT_UNKNOWN"}}"""
                    else fixtureUnlinkAck(binding.cloudUserId)
                }
                else -> notFound
            }
        }
        val identity = repo.cloudIdentityRepository
        val first = identity.prepareCloudUnlink(binding.cloudUserId)
        assertEquals(CloudUnlinkResult.PENDING_VERIFICATION, identity.unlinkXpeachCloudAccountAndRevokeCloudPlans(first))
        assertEquals(CloudUnlinkResult.SESSION_STILL_ACTIVE, identity.verifyPendingCloudUnlink())
        assertEquals(2, reads.get())
        assertEquals(1, writes.get())
        assertEquals(CloudUnlinkResult.SESSION_CHANGED, identity.unlinkXpeachCloudAccountAndRevokeCloudPlans(first))
        val newConfirmation = identity.prepareCloudUnlink(binding.cloudUserId)
        assertEquals(3, reads.get())
        assertEquals(1, writes.get())
        assertEquals(CloudUnlinkResult.COMPLETED, identity.unlinkXpeachCloudAccountAndRevokeCloudPlans(newConfirmation))
        assertEquals(2, writes.get())
        assertNull(identity.snapshotCloudIdentitySession())
    }

    @Test
    fun acknowledgedGlobalUnlinkRecoversAfterRoomCommitWithoutAnotherRemoteRequest() = runBlocking {
        bindCloud { _, _ -> notFound }
        val cloud = checkNotNull(repo.cloudIdentityRepository.snapshotCloudIdentitySession())
        val previous = createPlan().getOrThrow().copy(ownerCloudUserId = cloud.cloudUserId)
        dao.upsertLibraryBookingPlan(previous)
        interruptCloudPublication = true
        try {
            assertTrue(runCatching { repo.confirmCloudUnlinkForTest() }.exceptionOrNull() is IOException)
        } finally {
            interruptCloudPublication = false
        }
        assertNull(dao.getCloudIdentityBindingSnapshot())
        val rotated = checkNotNull(dao.getLibraryBookingPlanById(previous.id))
        assertEquals(previous.generation + 1, rotated.generation)
        val requests = AtomicInteger()
        reopenRepository { _, _, _, _, _ ->
            requests.incrementAndGet()
            notFound
        }
        val identity = repo.cloudIdentityRepository
        assertTrue(identity.cloudUnlinkNeedsVerification.first())
        assertEquals(CloudUnlinkResult.COMPLETED, identity.verifyPendingCloudUnlink())
        assertFalse(identity.cloudUnlinkNeedsVerification.first())
        assertEquals(0, requests.get())
        assertEquals(rotated, dao.getLibraryBookingPlanById(previous.id))
        assertNull(fixture.dataStore.data.first()[CampusRepositoryPrefKeys.CLOUD_IDENTITY_COMMIT_PENDING])
        assertEquals(cloud.generation + 1L, plans.librarySeatPageCloudScopes.first().generation)
    }

    @Test
    fun sameCloudReloginRejectsOldAlarmAndPageBeforePostingNewGeneration() = runBlocking {
        bindCloud { _, _ -> notFound }
        val original = createPlan().getOrThrow().copy(ownerCloudUserId = "fixture-cloud-owner")
        dao.upsertLibraryBookingPlan(original)
        val oldCloud = plans.librarySeatPageCloudScopes.first()
        shadowOf(notifications).setNotificationsEnabled(false)
        val pending = fire(original)
        assertEquals(BOOKING_REMINDER_PENDING, pending.fireStatus)
        shadowOf(notifications).setNotificationsEnabled(true)
        loginCloud("fixture-cloud-owner", 51_000L)
        val currentCloud = plans.librarySeatPageCloudScopes.first()
        val rotated = checkNotNull(dao.getLibraryBookingPlanById(original.id))
        assertEquals(original.generation + 1, rotated.generation)
        assertEquals(BOOKING_REMINDER_PENDING, rotated.fireStatus)
        assertEquals(pending.updatedAtEpochMillis, rotated.updatedAtEpochMillis)
        val oldCommand = LibrarySeatAlarmSubsystem.StrictStageAlarmCommand(
            original.id, TripleScheduleStage.FIRE, fixture.profile.id, 1L,
            original.generation, original.fireAtEpochMillis, original.executionMode
        )
        assertNull(engine.advanceScheduledBookingStage(oldCommand) { original.fireAtEpochMillis })
        assertTrue(engine.advanceBookingPlanStageAt(
            original.id, TripleScheduleStage.FIRE, original.fireAtEpochMillis,
            expectedCloud = oldCloud, expectedPlanGeneration = rotated.generation
        ).isFailure)
        assertTrue(notifications.activeNotifications.isEmpty())

        val delivered = engine.advanceBookingPlanStageAt(
            rotated.id, TripleScheduleStage.FIRE, rotated.fireAtEpochMillis,
            expectedCloud = currentCloud, expectedPlanGeneration = rotated.generation
        ).getOrThrow()
        assertEquals("REMINDER_SENT", delivered.fireStatus)
        assertEquals(listOf(LibrarySeatAlarmSubsystem.reminderNotificationTag(fixture.profile.id, rotated)),
            notifications.activeNotifications.map { it.tag })
    }

    @Test
    fun cloudCommitMarkersWithoutMatchingRoomBindingCannotUseOldTokenOrPost() = runBlocking {
        bindCloud { _, _ -> notFound }
        val plan = createPlan().getOrThrow().copy(ownerCloudUserId = "fixture-cloud-owner")
        dao.upsertLibraryBookingPlan(plan)
        val initial = plans.librarySeatPageCloudScopes.first()
        fixture.dataStore.edit {
            it[CampusRepositoryPrefKeys.CLOUD_IDENTITY_GENERATION] = initial.generation + 1
            it[CampusRepositoryPrefKeys.CLOUD_IDENTITY_GENERATION_OWNER] = "fixture-other-cloud"
        }
        assertNull(repo.cloudIdentityRepository.snapshotCloudIdentitySession())
        assertTrue(repo.cloudIdentityRepository.resolveValidCloudAccessToken().isBlank())
        assertTrue(engine.advanceBookingPlanStageAt(plan.id, TripleScheduleStage.FIRE, plan.fireAtEpochMillis).isFailure)
        assertEquals(plan, dao.getLibraryBookingPlanById(plan.id))
        assertTrue(notifications.activeNotifications.isEmpty())
    }

    @Test
    fun sameCloudReloginInterruptedAfterRoomCommitStaysClosedUntilVerifiedAndRemindsOnce() = runBlocking {
        bindCloud { _, _ -> notFound }
        val oldCloud = plans.librarySeatPageCloudScopes.first()
        val original = createPlan().getOrThrow().copy(ownerCloudUserId = "fixture-cloud-owner")
        val alreadyPosted = createPlan(date = day.plusDays(2), repeatDays = 2).getOrThrow()
            .copy(ownerCloudUserId = "fixture-cloud-owner")
        dao.upsertLibraryBookingPlan(original)
        dao.upsertLibraryBookingPlan(alreadyPosted)
        shadowOf(notifications).setNotificationsEnabled(false)
        val pending = fire(original)
        assertEquals(BOOKING_REMINDER_PENDING, pending.fireStatus)
        assertEquals(BOOKING_REMINDER_PENDING, fire(alreadyPosted).fireStatus)
        shadowOf(notifications).setNotificationsEnabled(true)
        // 模拟系统收下准确的稳定 ID 后，旧进程尚未来得及更新 Room。
        val postedTag = LibrarySeatAlarmSubsystem.reminderNotificationTag(fixture.profile.id, alreadyPosted)
        postFixtureNotification(alreadyPosted, postedTag)
        val originalPrefs = fixture.dataStore.data.first()

        interruptCloudPublication = true
        try {
            val result = runCatching { loginCloud("fixture-cloud-owner", 60_000L, revision = "interrupted") }
            assertTrue(result.exceptionOrNull() is IOException)
        } finally {
            interruptCloudPublication = false
        }
        val prepared = fixture.dataStore.data.first()
        assertEquals(oldCloud.generation, prepared[CampusRepositoryPrefKeys.CLOUD_IDENTITY_COMMIT_PENDING])
        assertEquals(oldCloud.generation, prepared[CampusRepositoryPrefKeys.CLOUD_IDENTITY_GENERATION])
        assertTrue(originalPrefs[CampusRepositoryPrefKeys.CLOUD_ACCESS_TOKEN] ==
            prepared[CampusRepositoryPrefKeys.CLOUD_ACCESS_TOKEN])
        assertEquals(60_000L, dao.getCloudIdentityBindingSnapshot()?.peachBalanceMicropeach)
        val rotated = checkNotNull(dao.getLibraryBookingPlanById(original.id))
        assertEquals(original.generation + 1, rotated.generation)
        assertEquals(BOOKING_REMINDER_PENDING, rotated.fireStatus)
        val archiveId = LibrarySeatAlarmSubsystem.reminderArchiveId(alreadyPosted)
        assertEquals("REMINDER_SENT", dao.getLibraryBookingPlanById(archiveId)?.fireStatus)
        assertEquals(day.plusDays(3).toString(), dao.getLibraryBookingPlanById(alreadyPosted.id)?.targetLocalDate)

        reopenRepository { _, _, _, _, _ -> notFound }

        assertNull(repo.cloudIdentityRepository.snapshotCloudIdentitySession())
        assertNull(repo.cloudIdentityRepository.cloudIdentityBindingFlow.first())
        assertTrue(repo.cloudIdentityRepository.resolveValidCloudAccessToken().isBlank())
        assertFalse(plans.libraryBookingPlansFlow.first().any { it.id == original.id })
        assertNull(plans.librarySeatPageCloudScopes.first().session)
        assertNull(plans.publishedLibrarySeatCloudGeneration.value)
        assertTrue(engine.advanceBookingPlanStageAt(rotated.id, TripleScheduleStage.FIRE, rotated.fireAtEpochMillis).isFailure)
        assertEquals(listOf(postedTag), notifications.activeNotifications.map { it.tag })

        loginCloud("fixture-cloud-owner", 70_000L, revision = "verified")
        val recoveredCloud = plans.librarySeatPageCloudScopes.first()
        assertEquals(oldCloud.generation + 1L, recoveredCloud.generation)
        assertNull(fixture.dataStore.data.first()[CampusRepositoryPrefKeys.CLOUD_IDENTITY_COMMIT_PENDING])
        assertTrue(repo.cloudIdentityRepository.resolveValidCloudAccessToken() == fixtureAccessToken(revision = "verified"))
        val recovered = checkNotNull(dao.getLibraryBookingPlanById(original.id))
        assertEquals(rotated.generation + 1, recovered.generation)
        assertEquals(pending.updatedAtEpochMillis, recovered.updatedAtEpochMillis)
        assertTrue(engine.advanceBookingPlanStageAt(
            recovered.id, TripleScheduleStage.FIRE, recovered.fireAtEpochMillis, expectedPlanGeneration = rotated.generation
        ).isFailure)
        assertEquals("REMINDER_SENT", fire(recovered).fireStatus)
        assertEquals("REMINDER_SENT", fire(recovered).fireStatus)
        assertTrue(hasFireAlarm(checkNotNull(dao.getLibraryBookingPlanById(alreadyPosted.id))))
        assertEquals(
            listOf(postedTag, LibrarySeatAlarmSubsystem.reminderNotificationTag(fixture.profile.id, recovered)).sorted(),
            notifications.activeNotifications.map { it.tag }.sorted()
        )
    }

    @Test
    fun cloudSwitchRoomRollbackKeepsVisibleReminderAndArmedNextDayUntilRealCommit() = runBlocking {
        bindCloud { _, _ -> notFound }
        val identity = repo.cloudIdentityRepository
        val baseline = checkNotNull(identity.snapshotCloudIdentitySession())
        val plan = createPlan(repeatDays = 2).getOrThrow().copy(ownerCloudUserId = baseline.cloudUserId)
        dao.upsertLibraryBookingPlan(plan)
        val next = fire(plan)
        val history = checkNotNull(dao.getLibraryBookingPlanById(LibrarySeatAlarmSubsystem.reminderArchiveId(plan)))
        val tag = LibrarySeatAlarmSubsystem.reminderNotificationTag(fixture.profile.id, plan)
        val otherTag = LibrarySeatAlarmSubsystem.reminderNotificationTag("合成其他档案", plan)
        postFixtureNotification(plan, otherTag)
        assertTrue(hasFireAlarm(next))
        assertTrue(notifications.activeNotifications.any { it.tag == tag })
        val sql = fixture.database.openHelper.writableDatabase
        sql.execSQL("""
            CREATE TRIGGER reject_cloud_binding BEFORE INSERT ON cloud_identity_binding
            WHEN NEW.cloudUserId = 'fixture-rollback-target'
            BEGIN SELECT RAISE(ABORT, '合成 Room 绑定回滚'); END
        """.trimIndent())
        try {
            val failure = runCatching { loginCloud("fixture-rollback-target", 45_000L) }.exceptionOrNull()
            assertTrue(failure?.message.orEmpty().contains("合成 Room 绑定回滚"))
        } finally {
            sql.execSQL("DROP TRIGGER reject_cloud_binding")
        }
        assertEquals(baseline, identity.snapshotCloudIdentitySession())
        assertEquals(history, dao.getLibraryBookingPlanById(history.id))
        assertEquals(next, dao.getLibraryBookingPlanById(next.id))
        assertTrue(hasFireAlarm(next))
        assertTrue(notifications.activeNotifications.any { it.tag == tag })
        assertNull(fixture.dataStore.data.first()[CampusRepositoryPrefKeys.CLOUD_BOOKING_REMINDER_CLEANUP])

        loginCloud(baseline.cloudUserId, 46_000L, revision = "rollback-reverified")
        val rearmed = checkNotNull(dao.getLibraryBookingPlanById(next.id))
        assertEquals(next.generation + 1, rearmed.generation)
        assertFalse(hasFireAlarm(next))
        assertTrue(hasFireAlarm(rearmed))
        assertEquals(1, notifications.activeNotifications.count { it.tag == tag })
        assertEquals(history, dao.getLibraryBookingPlanById(history.id))

        loginCloud("fixture-rollback-target", 47_000L)
        assertFalse(hasFireAlarm(rearmed))
        assertEquals(listOf(otherTag), notifications.activeNotifications.map { it.tag })
        assertEquals(history, dao.getLibraryBookingPlanById(history.id))
    }

    @Test
    fun strictReminderRestoreKeepsWorkPendingUntilInterruptedIdentityCommitIsResolved() = runBlocking {
        bindCloud { _, _ -> notFound }
        val original = createPlan(repeatDays = 2).getOrThrow().copy(ownerCloudUserId = "fixture-cloud-owner")
        dao.upsertLibraryBookingPlan(original)
        interruptCloudPublication = true
        try {
            val failure = runCatching { loginCloud("fixture-cloud-owner", 51_000L, revision = "interrupted") }
            assertTrue(failure.exceptionOrNull() is IOException)
        } finally {
            interruptCloudPublication = false
        }
        val marker = CampusRepositoryPrefKeys.CLOUD_IDENTITY_COMMIT_PENDING
        val generation = checkNotNull(fixture.dataStore.data.first()[marker])
        val pending = checkNotNull(dao.getLibraryBookingPlanById(original.id))
        val writes = AtomicInteger()
        reopenRepository { method, url, _, _, _ ->
            if (method != "GET" && url.contains("/reservation-")) writes.incrementAndGet()
            notFound
        }

        // 普通启动只跳过不确定身份，备份中心必须收到异常才会保留提醒待办。
        engine.rescheduleActiveLocalBookingPlans(beforeBooking)
        val failure = runCatching { engine.restoreBookingReminders(beforeBooking) }.exceptionOrNull()
        assertTrue(failure is IllegalStateException)
        assertEquals(generation, fixture.dataStore.data.first()[marker])
        assertEquals(pending, dao.getLibraryBookingPlanById(original.id))
        assertFalse(hasFireAlarm(pending))

        loginCloud("fixture-cloud-owner", 52_000L, revision = "verified")
        assertNull(fixture.dataStore.data.first()[marker])
        val restored = checkNotNull(dao.getLibraryBookingPlanById(original.id))
        LibrarySeatAlarmSubsystem.cancelPlanAlarms(context, restored.id, restored.generation)
        assertFalse(hasFireAlarm(restored))
        repeat(2) { engine.restoreBookingReminders(beforeBooking) }
        assertTrue(hasFireAlarm(restored))
        assertFalse(hasFireAlarm(pending))
        assertEquals(listOf(restored), dao.getLibraryBookingPlansSnapshot())
        assertTrue(notifications.activeNotifications.isEmpty())
        assertEquals(0, writes.get())
    }

    @Test
    fun restartFinishesCommittedCloudReminderCleanupBeforeNewBindingCanPublish() = runBlocking {
        bindCloud { _, _ -> notFound }
        val baseline = checkNotNull(repo.cloudIdentityRepository.snapshotCloudIdentitySession())
        val plan = createPlan(repeatDays = 2).getOrThrow().copy(ownerCloudUserId = baseline.cloudUserId)
        dao.upsertLibraryBookingPlan(plan)
        val next = fire(plan)
        val tag = LibrarySeatAlarmSubsystem.reminderNotificationTag(fixture.profile.id, plan)
        interruptReminderCleanup = true
        try {
            assertTrue(runCatching { loginCloud("fixture-committed-target", 49_000L) }.exceptionOrNull() is IOException)
        } finally {
            interruptReminderCleanup = false
        }
        assertEquals("fixture-committed-target", dao.getCloudIdentityBindingSnapshot()?.cloudUserId)
        assertNull(repo.cloudIdentityRepository.snapshotCloudIdentitySession())
        assertTrue(hasFireAlarm(next))
        assertTrue(notifications.activeNotifications.any { it.tag == tag })
        assertTrue(fixture.dataStore.data.first()[CampusRepositoryPrefKeys.CLOUD_BOOKING_REMINDER_CLEANUP] != null)
        reopenRepository { _, _, _, _, _ -> notFound }
        engine.rescheduleActiveLocalBookingPlans(nowEpochMillis = beforeBooking)
        engine.rescheduleActiveLocalBookingPlans(nowEpochMillis = beforeBooking)
        assertFalse(hasFireAlarm(next))
        assertFalse(notifications.activeNotifications.any { it.tag == tag })
        assertNull(fixture.dataStore.data.first()[CampusRepositoryPrefKeys.CLOUD_BOOKING_REMINDER_CLEANUP])
        assertNull(repo.cloudIdentityRepository.snapshotCloudIdentitySession())

        loginCloud("fixture-committed-target", 50_000L, revision = "recovered")
        assertEquals("fixture-committed-target", repo.cloudIdentityRepository.snapshotCloudIdentitySession()?.cloudUserId)
        assertEquals("REMINDER_SENT", dao.getLibraryBookingPlanById(LibrarySeatAlarmSubsystem.reminderArchiveId(plan))?.status)
        assertTrue(notifications.activeNotifications.isEmpty())
    }

    @Test
    fun cloudAccountProjectionUsesOneBindingAndRejectsVerifiedLoginFromPreviousGeneration() = runBlocking {
        bindCloud { _, _ -> notFound }
        val identity = repo.cloudIdentityRepository
        val previous = identity.captureCloudLoginScope()
        val cloudA = checkNotNull(identity.snapshotCloudIdentitySession()).cloudUserId
        val cloudB = "fixture-projection-target"
        val planA = createPlan().getOrThrow().copy(
            executionMode = BookingExecutionMode.CLOUD_HOSTED.wireName, ownerCloudUserId = cloudA, status = "CONFIRMED"
        )
        val planB = planA.copy(id = "fixture-projection-plan", ownerCloudUserId = cloudB, preferredSeatLabel = "合成乙座")
        dao.upsertLibraryBookingPlan(planA)
        dao.upsertLibraryBookingPlan(planB)
        suspend fun account(): CloudAccountBookings {
            var published: CloudAccountBookings? = null
            plans.publishCloudAccountBookings { published = it }
            return checkNotNull(published)
        }
        assertEquals(listOf(planA.id), account().plans.map { it.id })
        loginCloud(cloudB, 55_000L)
        val active = account()
        assertEquals(cloudB, active.binding?.cloudUserId)
        assertEquals(previous.cloudGeneration + 1L, active.cloudGeneration)
        assertEquals(listOf(planB.id), active.plans.map { it.id })
        assertTrue(runCatching {
            loginCloud(cloudA, 56_000L, revision = "late", expected = previous)
        }.exceptionOrNull() is CloudLoginSupersededException)
        assertEquals(active, account())
        loginCloud(cloudA, 57_000L, revision = "verified-return")
        assertEquals(listOf(planA.id), account().plans.map { it.id })
    }

    @Test
    fun cloudBrowserNavigationScopeRejectsOlderBindingAndAcceptsItsCurrentRecovery() = runBlocking {
        bindCloud { _, _ -> notFound }
        val identity = repo.cloudIdentityRepository
        val older = identity.captureCloudLoginScope()
        val target = "fixture-browser-recovery"
        interruptCloudPublication = true
        try {
            assertTrue(runCatching { loginCloud(target, 55_000L) }.exceptionOrNull() is IOException)
        } finally {
            interruptCloudPublication = false
        }
        assertEquals(target, dao.getCloudIdentityBindingSnapshot()?.cloudUserId)
        val recovery = identity.captureCloudLoginScope()
        assertEquals(older.cloudGeneration, recovery.cloudGeneration)
        var navigations = 0
        assertFalse(identity.withCurrentCloudLoginScope(older) { navigations++ })
        assertTrue(identity.withCurrentCloudLoginScope(recovery) { navigations++ })
        assertEquals(1, navigations)
        loginCloud(target, 56_000L, revision = "fresh-recovery", expected = recovery)
        assertFalse(identity.withCurrentCloudLoginScope(recovery) { navigations++ })
        assertEquals(target, identity.snapshotCloudIdentitySession()?.cloudUserId)
        assertEquals(1, navigations)
    }

    @Test
    fun studentSwitchCancelsArchivedReminderAndPreservesOtherProfileAndStudent() = runBlocking {
        saveStudent("fixture-student-a")
        val original = createPlan(repeatDays = 2).getOrThrow()
        val next = fire(original)
        val firstTag = LibrarySeatAlarmSubsystem.reminderNotificationTag(fixture.profile.id, original)
        val otherProfileTag = LibrarySeatAlarmSubsystem.reminderNotificationTag("prof_fixture_other", original)
        val otherStudent = original.copy(id = "plan_fixture_other_student", ownerStudentId = "fixture-student-b")
        dao.upsertLibraryBookingPlan(otherStudent)
        val otherStudentTag = LibrarySeatAlarmSubsystem.reminderNotificationTag(fixture.profile.id, otherStudent)
        postFixtureNotification(original, otherProfileTag)
        postFixtureNotification(otherStudent, otherStudentTag)
        assertTrue(notifications.activeNotifications.any { it.tag == firstTag })

        saveStudent("fixture-student-b")

        assertFalse(notifications.activeNotifications.any { it.tag == firstTag })
        assertTrue(notifications.activeNotifications.any { it.tag == otherProfileTag })
        assertTrue(notifications.activeNotifications.any { it.tag == otherStudentTag })
        assertEquals("REMINDER_SENT", dao.getLibraryBookingPlanById(LibrarySeatAlarmSubsystem.reminderArchiveId(original))?.status)
        assertEquals("CANCELLED", dao.getLibraryBookingPlanById(next.id)?.status)
        assertEquals(otherStudent, dao.getLibraryBookingPlanById(otherStudent.id))
        assertTrue(engine.advanceBookingPlanStageAt(next.id, TripleScheduleStage.FIRE, next.fireAtEpochMillis).isFailure)
    }

    @Test
    fun wipeCleansAnonymousReminderDeliveredWhileWipeWasStarting() = runBlocking {
        val original = createPlan().getOrThrow()
        assertNull(original.ownerStudentId)
        shadowOf(notifications).setNotificationsEnabled(false)
        val pending = fire(original)
        assertEquals(BOOKING_REMINDER_PENDING, pending.fireStatus)
        shadowOf(notifications).setNotificationsEnabled(true)
        val tag = LibrarySeatAlarmSubsystem.reminderNotificationTag(fixture.profile.id, original)
        var statusDuringWipe: String? = null
        var postedDuringWipe = false
        // 在取得擦除所有权锁前安排补投。主线程继续执行真实的 WebView 清理。
        repo.profileDataWiper.registerBeforeWipeHook("booking_fixture_pending") {
            statusDuringWipe = engine.advanceBookingPlanStageAt(
                original.id, TripleScheduleStage.FIRE, original.fireAtEpochMillis + 3_600_000L
            ).getOrNull()?.fireStatus
            postedDuringWipe = notifications.activeNotifications.any { it.tag == tag }
        }
        repo.profileDataWiper.wipeAllPersonalData()
        assertEquals("REMINDER_SENT", statusDuringWipe)
        assertTrue(postedDuringWipe)
        assertNull(dao.getLibraryBookingPlanById(original.id))
        assertFalse(notifications.activeNotifications.any { it.tag == tag })
        assertFalse(hasFireAlarm(original))
        assertTrue(engine.advanceBookingPlanStageAt(original.id, TripleScheduleStage.FIRE, original.fireAtEpochMillis).isFailure)
    }

    private suspend fun createPlan(
        mode: BookingExecutionMode = BookingExecutionMode.MANUAL_REMINDER,
        repeatDays: Int = 1,
        date: LocalDate = day
    ): Result<LibraryBookingPlanEntity> = plans.createDualEngineBookingPlan(
        mode, date, "08:30", "合成阅览区", "合成座位", repeatDays = repeatDays, nowEpochMillis = beforeBooking
    )

    private suspend fun fire(plan: LibraryBookingPlanEntity): LibraryBookingPlanEntity =
        engine.advanceBookingPlanStageAt(plan.id, TripleScheduleStage.FIRE, plan.fireAtEpochMillis).getOrThrow()

    private suspend fun saveStudent(student: String) {
        repo.syncOrchestrator.saveAuthorizedSyncCredentials(student, "合成夹具", "2026", "1")
    }

    private suspend fun bindCloud(
        balance: Long = 50_000L,
        useSealedSession: Boolean = false,
        response: (String, String) -> String
    ) {
        saveStudent("fixture-student-a")
        repo.cloudHttpTransportForTest = { method, url, _, _, _ ->
            when {
                method == "POST" && url.endsWith("/api/v1/me/consents") -> """{"ok":true,"data":{"id":"synthetic-consent","auth_version":1}}"""
                method == "POST" && url.endsWith("/api/v1/school-bindings") -> """{"ok":true,"data":{"id":"synthetic-binding"}}"""
                method == "POST" && url.endsWith("/complete") -> """{"ok":true,"data":{"status":"DELEGATED_ACTIVE"}}"""
                else -> response(method, url)
            }
        }
        if (!useSealedSession) {
            loginCloud("fixture-cloud-owner", balance)
            return
        }
        check(Security.addProvider(cloudKeyProvider) != -1) { "预约擦除测试密钥端口未能独占注册" }
        CloudSessionUpgradeTest.keys.clear()
        // 通用合成值已带密文前缀，直接保存会跳过密封，擦除时就没有可撤销的档案密钥。
        val plain = fixtureAccessToken().removePrefix(CloudTokenSecureVault.SEALED_PREFIX)
        loginCloud("fixture-cloud-owner", balance, access = plain)
        val stored = checkNotNull(fixture.dataStore.data.first()[CampusRepositoryPrefKeys.CLOUD_ACCESS_TOKEN])
        val vault = CloudTokenSecureVault(context, scopeId = fixture.profile.id)
        assertTrue(stored.startsWith(CloudTokenSecureVault.SEALED_PREFIX))
        assertTrue(vault.unseal(stored) == plain)
    }

    private suspend fun loginCloud(
        account: String,
        balance: Long,
        revision: String = "initial",
        expected: CloudLoginScope? = null,
        access: String = fixtureAccessToken(account, revision)
    ) {
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(
            XpeachCloudAccountProfile(
                cloudUserId = account,
                ssoIssuer = "https://login.example.invalid",
                ssoSubject = "fixture-cloud-subject",
                displayName = "合成云账号",
                peachBalanceMicropeach = balance,
                holdSupported = false,
                accessToken = access,
                refreshToken = "",
                linkedAtEpochMillis = 1_000L
            ),
            expectedLogin = expected
        )
    }

    private fun reopenRepository(transport: CloudHttpTransportForTest) {
        repo.deactivateSession()
        val reopened = CampusRepository(
            context, fixture.database, fixture.dataStore, fixture.profile, academicCredentialVaultOverride = credentials
        )
        reopened.cloudHttpTransportForTest = transport
        reopened.activateSession(2L)
        fixture = fixture.copy(repository = reopened)
    }

    private fun fixtureVault(): AcademicCredentialVault {
        val keys = ConcurrentHashMap<String, SecretKey>()
        val envelopes = ConcurrentHashMap<String, ByteArray>()
        return AcademicCredentialVault(
            keys = object : AcademicCredentialKeyProvider {
                override fun existing(scope: AcademicCredentialScope): SecretKey? = keys[scope.storageKey]
                override fun getOrCreate(scope: AcademicCredentialScope): SecretKey = keys.getOrPut(scope.storageKey) {
                    KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
                }
                override fun delete(scope: AcademicCredentialScope) {
                    keys.remove(scope.storageKey)
                }
            },
            storage = object : AcademicCredentialStorage {
                override fun read(scope: AcademicCredentialScope): ByteArray? = envelopes[scope.storageKey]
                override fun write(scope: AcademicCredentialScope, envelope: ByteArray) {
                    envelopes[scope.storageKey] = envelope
                }
                override fun delete(scope: AcademicCredentialScope) {
                    envelopes.remove(scope.storageKey)
                }
            }
        )
    }

    private fun fixtureAccessToken(account: String = "fixture-cloud-owner", revision: String = "initial"): String =
        syntheticCloudBearer(account, revision)

    private fun hasFireAlarm(plan: LibraryBookingPlanEntity): Boolean =
        shadowOf(context.getSystemService(AlarmManager::class.java)).scheduledAlarms.any { alarm ->
            val intent = shadowOf(alarm.operation).savedIntent
            val command = LibrarySeatAlarmSubsystem.decodeStrictStageAlarmCommand(intent)
            command?.planId == plan.id && command.planGeneration == plan.generation && command.stage == TripleScheduleStage.FIRE
        }

    private fun postFixtureNotification(plan: LibraryBookingPlanEntity, tag: String) {
        val id = LibrarySeatAlarmSubsystem.requestCodeFor(plan.id, TripleScheduleStage.FIRE.wireName, plan.generation)
        assertTrue(LibrarySeatAlarmSubsystem.postNotification(context, id, "测试通知", "合成提醒", tag))
    }

    private class ResponseBarrier {
        private val entered = CompletableDeferred<Unit>()
        private val released = CountDownLatch(1)

        fun respond(body: String): String {
            entered.complete(Unit)
            check(released.await(10, TimeUnit.SECONDS)) { "合成回执等候超时" }
            return body
        }

        suspend fun awaitRequest() = withTimeout(10_000L) { entered.await() }

        fun release() = released.countDown()
    }
}
