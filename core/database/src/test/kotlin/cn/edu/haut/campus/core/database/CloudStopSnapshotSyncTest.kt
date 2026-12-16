package cn.edu.haut.campus.core.database

import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper
import cn.edu.haut.campus.core.campusservices.CloudSyncSnapshotResult
import cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile
import java.security.Provider
import java.security.Security
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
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

/** 另一台设备发出停止请求，本机仅通过普通同步观察快照。全部使用合成传输和内存数据库。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class CloudStopSnapshotSyncTest {
    private val owner = "fixture-c03-${java.util.UUID.randomUUID()}"
    private val marker = "_stopPersistencePending"
    private lateinit var fixture: RepairTestFixture
    private val repo get() = fixture.repository
    private val dao get() = fixture.database.cloudAndParcelDao()
    @Volatile private var response = ""
    private val writes = java.util.concurrent.ConcurrentLinkedQueue<String>()

    private fun job(id: String, plan: String, state: String = "CANCELLED") = JSONObject()
        .put("id", id).put("plan_id", plan).put("state", state)
        .put("cloud_user_id", owner).put("student_no", "fixture-student")
        .put("booking_local_date", "2099-01-02").put("target_local_time", "08:30:00")
        .put("user_intent_state", if (state == "CANCELLED") "STOP_REQUESTED" else "ACTIVE")
        .put("external_execution_state", "NOT_DISPATCHED")

    private fun parent() = JSONObject().put("id", "groupOne").put("cloud_user_id", owner)
        .put("enabled", false).put("user_intent_state", "STOP_REQUESTED")

    private fun snapshot(jobs: JSONArray, parents: JSONArray = JSONArray()): JSONObject =
        JSONObject().put("user", JSONObject().put("cloud_user_id", owner))
            .put("wallet", JSONObject().put("peach_balance", 12.5))
            .put("reservation_jobs", jobs).put("reservation_plans", parents)
            .put("orders", JSONArray()).put("parcels", JSONArray())

    private fun packet(data: JSONObject) = JSONObject().put("ok", true).put("data", data).toString()

    @Before
    fun setup() = runBlocking {
        fixture = RepairTestFixture.create(RuntimeEnvironment.getApplication(), "prof_c03_device")
        response = packet(snapshot(JSONArray().put(job("jobOne", "groupOne", "ARMED"))))
        repo.cloudHttpTransportForTest = { method, url, body, _, _ ->
            if (method == "POST" && url.endsWith("/sync/snapshot")) {
                if (JSONObject(body.orEmpty()).has("reservation_cancellations")) writes.add("重发撤销")
                response
            } else {
                if (method != "GET") writes.add("额外写入")
                """{"ok":false}"""
            }
        }
        repo.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(
            XpeachCloudAccountProfile(
                cloudUserId = owner, ssoIssuer = "https://auth.example.invalid", ssoSubject = "fixture-c03-sub",
                displayName = "合成用户", peachBalanceMicropeach = 0, linkedAtEpochMillis = 1_000L,
                accessToken = syntheticCloudBearer(owner)
            )
        )
        // 登录触发的首次同步先落库，再切换为另一端发起的停止快照。
        withTimeout(10_000L) {
            while (dao.getLibraryBookingPlanById("plan_jobOne") == null) delay(20)
        }
    }

    private val wipeKeys = object : Provider("AndroidKeyStore", 1.0, "同步擦除测试内存密钥端口") {
        init {
            put("KeyStore.AndroidKeyStore", CloudSessionUpgradeTest.TestKeyStore::class.java.name)
            put("KeyGenerator.AES", CloudSessionUpgradeTest.TestKeyGenerator::class.java.name)
        }
    }

    @After
    fun close() {
        try {
            fixture.close()
        } finally {
            if (Security.getProvider(wipeKeys.name) === wipeKeys) Security.removeProvider(wipeKeys.name)
        }
    }

    private suspend fun sync(data: JSONObject): CloudSyncSnapshotResult {
        response = packet(data)
        return repo.syncOrchestrator.syncWithCampusCloud().getOrThrow()
    }

    @Test
    fun pendingParentOrSiblingCannotFinalizeOrInsertEvenWhenSiblingComesLast() = runBlocking {
        val before = dao.getLibraryBookingPlansSnapshot().single()
        assertEquals("ARMED", before.status)
        for (source in listOf("父计划", "本任务", "后续任务")) {
            val plan = parent()
            val first = job("jobOne", "groupOne")
            val sibling = job("jobTwo", "groupOne").put("booking_local_date", "2099-01-03")
            when (source) {
                "父计划" -> plan.put(marker, true)
                "本任务" -> first.put(marker, true)
                else -> sibling.put(marker, true)
            }
            val result = sync(snapshot(JSONArray().put(first).put(sibling), JSONArray().put(plan)))
            assertEquals(source, listOf(before), dao.getLibraryBookingPlansSnapshot())
            assertTrue(result.jobs.isEmpty())
            assertFalse(result.bookingSnapshotComplete)
            assertEquals("PARTIAL_BOOKINGS", result.syncStatus)
            assertFalse(result.syncSummaryMessage.contains("fixture-student"))
        }
        // 后续快照明确提交后，普通同步可以接收已核实的结果，不重发停止。
        val saved = sync(snapshot(JSONArray().put(job("jobOne", "groupOne").put(marker, false)),
            JSONArray().put(parent().put(marker, false))))
        assertTrue(saved.bookingSnapshotComplete)
        assertEquals("CANCELLED", saved.jobs.single().state)
        assertEquals("CANCELLED", dao.getLibraryBookingPlansSnapshot().single().status)
        assertTrue(writes.isEmpty())
    }

    @Test
    fun malformedMarkerAndMissingParentCannotReplaceReceiptOrSuppressOtherGroups() = runBlocking {
        val original = dao.getLibraryBookingPlansSnapshot().single()
        val confirmed = original.copy(status = "CONFIRMED", fireStatus = "CONFIRMED",
            externalBookingId = "fixture-receipt", evidenceSha256 = "a".repeat(64), paymentState = "PAID")
        dao.upsertLibraryBookingPlan(confirmed)
        for (value in listOf(JSONObject.NULL, "false", 0, true)) {
            val pending = job("jobOne", "groupOne", "SCHOOL_CANCELLED").put(marker, value)
            val other = job("jobOther", "groupOther", "ARMED")
            val data = snapshot(JSONArray().put(pending).put(other))
                .put("orders", JSONArray().put(JSONObject().put("id", "orderOne").put("job_id", "jobOne")))
                .put("parcels", JSONArray().put(JSONObject().put("tracking_number", "TEST-C03").put("status", "IN_TRANSIT")))
            val result = sync(data)
            assertEquals(confirmed, dao.getLibraryBookingPlanById(confirmed.id))
            assertEquals(listOf("jobOther"), result.jobs.map { it.jobId })
            assertTrue(result.orders.isEmpty())
            assertEquals("ARMED", dao.getLibraryBookingPlanById("plan_jobOther")?.status)
            assertEquals("IN_TRANSIT", dao.getParcelByTrackingNumber("TEST-C03")?.status)
            assertEquals(12.5, result.peachBalance, 0.0)
        }
        assertTrue(writes.isEmpty())
    }

    @Test
    fun pendingStopDoesNotPermitDateMatchingOrBindingFallback() = runBlocking {
        val original = dao.getLibraryBookingPlansSnapshot().single()
        val unbound = original.copy(cloudJobId = null)
        dao.upsertLibraryBookingPlan(unbound)
        val day = JSONArray().put(job("jobOne", "groupOne")).put(job("differentJob", "differentGroup", "ARMED"))
        val data = snapshot(day, JSONArray().put(parent().put(marker, true)))
        val partial = sync(data)
        assertEquals(listOf("differentJob"), partial.jobs.map { it.jobId })
        assertEquals(listOf(unbound), dao.getLibraryBookingPlansSnapshot())

        // 该无学号云计划缺少上推授权来源，会产生重新确认建议。不能因此改写待核的原计划。
        val local = original.copy(ownerStudentId = null)
        dao.upsertLibraryBookingPlan(local)
        val result = sync(snapshot(JSONArray().put(job("jobOne", "groupOne").put(marker, true))))
        assertTrue(local.id in result.needsReconfirmationPlanIds)
        assertEquals("PARTIAL_NEEDS_RECONFIRMATION", result.syncStatus)
        assertTrue(result.syncSummaryMessage.contains("待核实"))
        assertEquals(listOf(local), dao.getLibraryBookingPlansSnapshot())
        assertTrue(writes.isEmpty())
    }

    @Test
    fun unidentifiedStopCannotBeGuessedAndAnotherAccountCannotPublishItsResult() = runBlocking {
        val before = dao.getLibraryBookingPlansSnapshot().single()
        val invalid = listOf(
            snapshot(JSONArray().put(job("jobOne", "groupOne")), JSONArray().put(JSONObject().put(marker, true))),
            snapshot(JSONArray().put(job("jobOne", "groupOne")).put(job("orphan", "").put(marker, true))),
            snapshot(JSONArray().put(job("jobOne", "groupOne").put("cloud_user_id", "foreign"))),
            snapshot(JSONArray().put(job("jobOne", "groupOne")), JSONArray().put(parent().put("cloud_user_id", "foreign")))
        )
        for (data in invalid) {
            val result = sync(data)
            assertFalse(result.bookingSnapshotComplete)
            assertTrue(result.jobs.isEmpty())
            assertEquals(listOf(before), dao.getLibraryBookingPlansSnapshot())
        }
        response = packet(snapshot(JSONArray().put(job("jobOne", "groupOne")))
            .put("user", JSONObject().put("cloud_user_id", "foreign")))
        assertTrue(repo.syncOrchestrator.syncWithCampusCloud().isFailure)
        assertEquals(listOf(before), dao.getLibraryBookingPlansSnapshot())
        assertTrue(writes.isEmpty())
    }

    @Test
    fun mixedSnapshotPreservesStudentAndAccountOwnership() = runBlocking {
        val current = dao.getLibraryBookingPlansSnapshot().single()
        val foreign = current.copy(id = "anotherLocalPlan", ownerCloudUserId = "foreign", cloudJobId = "jobOther")
        dao.upsertLibraryBookingPlan(foreign)
        val jobs = JSONArray()
            .put(job("jobOne", "groupOne").put("student_no", "other-student"))
            .put(job("jobOther", "groupOther").put("cloud_user_id", "foreign"))
        val snapshot = sync(snapshot(jobs).put("orders", JSONArray()
            .put(JSONObject().put("id", "foreignOrder").put("job_id", "jobOther").put("cloud_user_id", "foreign"))))
        assertEquals(current, dao.getLibraryBookingPlanById(current.id))
        assertEquals(foreign, dao.getLibraryBookingPlanById(foreign.id))
        assertEquals(2, dao.getLibraryBookingPlansSnapshot().size)
        assertFalse(snapshot.bookingSnapshotComplete)
        assertTrue(snapshot.orders.isEmpty())
        assertFalse(snapshot.jobs.any { it.jobId == "jobOther" })
        assertFalse(snapshot.syncSummaryMessage.contains("other-student"))
        assertTrue(writes.isEmpty())
    }

    // 只判定合成账号的键是否存在，不输出键、值或其他账号信息。
    private fun hasMetadata(student: String): Boolean {
        val field = CampusCloudOidcHelper::class.java.getDeclaredField("scopedAuthMetadataCache")
        field.isAccessible = true
        val cache = field.get(CampusCloudOidcHelper) as Map<*, *>
        return cache.keys.any { it is String && it.endsWith("|sub:$owner|haut|$student") }
    }

    private fun metadata(student: String) = packet(snapshot(JSONArray())
        .put("auth_version", 2).put("school_bindings", JSONArray().put(JSONObject()
            .put("id", "binding").put("school_id", "haut").put("student_no", student)
            .put("consent_id", "consent").put("cloud_user_id", owner))))

    private suspend fun enablePrefetch() {
        val plan = dao.getLibraryBookingPlansSnapshot().single()
        dao.upsertLibraryBookingPlan(plan.copy(ownerStudentId = null))
    }

    @Test
    fun metadataIsPrivateUntilTheCheckedCommit() = runBlocking {
        enablePrefetch()
        var prefetched = false
        repo.cloudHttpTransportForTest = { method, _, _, _, _ ->
            if (method == "GET") {
                prefetched = true
                metadata("prefetch")
            } else metadata("accepted")
        }
        var checked = false
        repo.syncCommitBarrierHookForTest = {
            checked = true
            assertFalse(hasMetadata("prefetch"))
            assertFalse(hasMetadata("accepted"))
            assertFalse(hasMetadata("*"))
        }
        repo.syncOrchestrator.syncWithCampusCloud().getOrThrow()
        assertTrue(checked && prefetched)
        assertTrue(hasMetadata("accepted"))
        assertTrue(hasMetadata("*"))
        assertFalse(hasMetadata("prefetch"))
    }

    private fun lateMetadata(pause: String, wipe: Boolean) = runBlocking {
        enablePrefetch()
        val entered = CompletableDeferred<Unit>()
        val resume = CountDownLatch(1)
        if (wipe) check(Security.addProvider(wipeKeys) != -1)
        repo.profileDataWiper.ownsAuthCacheExclusively = { it == owner }
        repo.cloudHttpTransportForTest = { method, _, _, _, _ ->
            if (method == pause) {
                entered.complete(Unit)
                check(resume.await(20, TimeUnit.SECONDS))
            }
            metadata(if (method == "GET") "prefetch" else "late")
        }
        val pending = async(Dispatchers.IO) { repo.syncOrchestrator.syncWithCampusCloud() }
        try {
            withTimeout(10_000L) {
                entered.await()
                if (wipe) repo.profileDataWiper.wipeAllPersonalData()
                else repo.campusServicesRepository.updateNetworkProxyConfig(
                    cn.edu.haut.campus.core.model.NetworkProxyConfig(customCloudApiBaseUrl = "https://mirror.example.invalid")
                )
            }
        } finally {
            resume.countDown()
        }
        assertTrue(pending.await().isFailure)
        assertFalse(hasMetadata("late"))
        assertFalse(hasMetadata("prefetch"))
        assertFalse(hasMetadata("*"))
        if (wipe) assertTrue(dao.getLibraryBookingPlansSnapshot().isEmpty())
    }

    @Test
    fun prefetchAfterWipeCannotRestoreMetadata() = lateMetadata("GET", true)

    @Test
    fun responseAfterWipeCannotRestoreMetadata() = lateMetadata("POST", true)

    @Test
    fun metadataCannotOutliveCloudIdentity() = lateMetadata("POST", false)

    @Test
    fun foreignBindingCannotPopulateMetadataOrIdentifyAJob() = runBlocking {
        val foreign = JSONObject().put("id", "binding").put("student_no", "other-student").put("cloud_user_id", "other-user")
        val remote = job("unscoped", "unscopedGroup", "ARMED").put("school_binding_id", "binding")
        remote.remove("student_no")
        val result = sync(snapshot(JSONArray().put(remote)).put("school_bindings", JSONArray().put(foreign)))
        assertFalse(hasMetadata("other-student"))
        assertEquals(null, result.boundStudentNo)
        assertEquals(null, result.jobs.single().studentNo)
        assertEquals(null, requireNotNull(dao.getLibraryBookingPlanById("plan_unscoped")).ownerStudentId)
    }

    private fun cancellation(booking: String = "receipt") =
        job("jobOne", "groupOne", "SCHOOL_CANCELLED")
            .put("user_intent_state", "STOP_REQUESTED").put("display_status", "SCHOOL_CANCELLED")
            .put("school_cancellation_state", "SCHOOL_CANCELLED").put("external_booking_id", booking)
            .put("external_execution_state", "SCHOOL_CONFIRMED")
            .put("school_reservation", JSONObject().put("official_status", "SCHOOL_CANCELLED")
                .put("job_id", "jobOne").put("external_booking_id", booking))

    @Test
    fun cancellationMustMatchTheOfficialReceiptAndOriginalBooking() = runBlocking {
        val before = dao.getLibraryBookingPlansSnapshot().single().copy(
            status = "CONFIRMED", fireStatus = "CONFIRMED", externalBookingId = "receipt", evidenceSha256 = "a".repeat(64))
        dao.upsertLibraryBookingPlan(before)
        val invalid = listOf(
            cancellation().apply { remove("school_reservation") },
            cancellation().apply { getJSONObject("school_reservation").remove("external_booking_id") },
            cancellation().apply { getJSONObject("school_reservation").put("official_status", "CONFIRMED") },
            cancellation().apply { getJSONObject("school_reservation").put("job_id", "other") },
            cancellation().apply { getJSONObject("school_reservation").put("cloud_user_id", "foreign") },
            cancellation().apply { getJSONObject("school_reservation").put("plan_id", "different") },
            cancellation().apply { getJSONObject("school_reservation").put("school_id", "different") },
            cancellation().apply { getJSONObject("school_reservation").put("school_cancellation_state", "CANCEL_IN_PROGRESS") },
            cancellation().put("schoolReservation", cancellation("different").getJSONObject("school_reservation")),
            cancellation().put("booking_local_date", "2099-01-03"),
            cancellation().put("external_booking_id", "different"),
            cancellation("different"),
            cancellation().put("display_status", "CONFIRMED"),
            cancellation().put("state", "ARMED"),
            cancellation().put("school_cancellation_state", "CANCEL_RESULT_UNKNOWN"),
            cancellation().put("parent_plan_enabled", true)
        )
        for (row in invalid) {
            val data = snapshot(JSONArray().put(row).put(job("other", "separate", "ARMED")), JSONArray().put(parent()))
                .put("orders", JSONArray().put(JSONObject().put("job_id", "jobOne")))
            val partial = sync(data)
            assertEquals(before, dao.getLibraryBookingPlanById(before.id))
            assertFalse(partial.bookingSnapshotComplete)
            assertEquals("PARTIAL_BOOKINGS", partial.syncStatus)
            assertEquals(listOf("other"), partial.jobs.map { it.jobId })
            assertTrue(partial.orders.isEmpty())
        }
        val valid = sync(snapshot(JSONArray().put(cancellation()), JSONArray().put(parent())))
        assertTrue(valid.bookingSnapshotComplete)
        assertEquals("receipt", valid.jobs.single().externalBookingId)
        val saved = requireNotNull(dao.getLibraryBookingPlanById(before.id))
        assertEquals("SCHOOL_CANCELLED", saved.status)
        assertEquals("receipt", saved.externalBookingId)
        assertTrue(writes.isEmpty())
    }

    @Test
    fun nestedReceiptConflictsDeferEveryJobAndOrderWithoutBusinessWrites() = runBlocking {
        val before = dao.getLibraryBookingPlansSnapshot().single().copy(
            status = "CONFIRMED", fireStatus = "CONFIRMED", externalBookingId = "receipt",
            paymentState = "PAID", evidenceSha256 = "b".repeat(64))
        val sibling = before.copy(id = "localNext", cloudJobId = "jobNext", targetLocalDate = "2099-01-03",
            externalBookingId = "next-receipt")
        dao.upsertLibraryBookingPlan(before)
        dao.upsertLibraryBookingPlan(sibling)
        val snapshots = java.util.concurrent.atomic.AtomicInteger()
        repo.cloudHttpTransportForTest = { method, url, body, _, _ ->
            if (method == "POST" && url.endsWith("/sync/snapshot")) {
                snapshots.incrementAndGet()
                val payload = JSONObject(body.orEmpty())
                // 普通同步沿用快照 POST，不能借回读补发任何业务变更。
                for (key in payload.keys()) {
                    if (key !in setOf("parcel_upserts", "parcel_status_updates") ||
                        payload.optJSONArray(key)?.length() != 0
                    ) writes.add("意外业务变更")
                }
                response
            } else {
                writes.add("额外请求")
                """{"ok":false}"""
            }
        }
        fun original() = JSONObject().put("external_booking_id", "receipt").put("job_id", "jobOne")
            .put("plan_id", "groupOne").put("cloud_user_id", owner).put("school_id", "haut")
            .put("student_no", "fixture-student").put(marker, false)
        fun withEvidence(value: Any) = cancellation().apply {
            getJSONObject("school_reservation").put("confirmed_booking_evidence", value)
        }
        val next = job("jobNext", "groupOne").put("booking_local_date", "2099-01-03")
        val cases = listOf(
            "external_booking_id" to "other-receipt", "external_booking_id" to 123,
            "cloud_user_id" to "foreign", "school_id" to "other-school", "student_no" to "other-student",
            "job_id" to "jobNext", "plan_id" to "other-group",
            marker to true, marker to "false", marker to JSONObject.NULL, marker to 0
        ).map { (key, value) -> withEvidence(original().put(key, value)) } + listOf(
            withEvidence("无效凭据"),
            withEvidence(original()).apply { getJSONObject("school_reservation").put(marker, true) },
            withEvidence(original()).apply { put("schoolReservation", remove("school_reservation"))
                .getJSONObject("schoolReservation").getJSONObject("confirmed_booking_evidence").put(marker, true) },
            withEvidence(original()).apply {
                put("state", "CONFIRMED").put("display_status", "CONFIRMED").put("school_cancellation_state", "NOT_REQUESTED")
                getJSONObject("school_reservation").put("seat_alias", "合成座位")
                    .put("region_alias", "合成区域").put("evidence_sha256", "c".repeat(64))
            },
            withEvidence(original()).apply {
                put("state", "CANCELLED").put("display_status", "DELEGATION_STOPPED")
                    .put("school_cancellation_state", "NOT_REQUESTED").put("external_execution_state", "NOT_DISPATCHED")
                getJSONObject("school_reservation").put("official_status", "CONFIRMED")
            }
        )
        for ((index, target) in cases.withIndex()) {
            // 先遇到正常的续期任务，最后才发现原任务回执矛盾，也必须暂缓整组。
            val rows = JSONArray().put(next).put(target)
            val orders = JSONArray().put(JSONObject().put("job_id", "jobOne")).put(JSONObject().put("job_id", "jobNext"))
            val result = sync(snapshot(rows, JSONArray().put(parent())).put("orders", orders))
            assertEquals(index + 1, snapshots.get())
            assertFalse(result.bookingSnapshotComplete)
            assertEquals("PARTIAL_BOOKINGS", result.syncStatus)
            assertTrue(result.jobs.isEmpty() && result.orders.isEmpty())
            assertEquals(setOf(before, sibling), dao.getLibraryBookingPlansSnapshot().toSet())
            assertTrue(writes.isEmpty())
        }
        val valid = sync(snapshot(JSONArray().put(withEvidence(original())), JSONArray().put(parent())))
        assertTrue(valid.bookingSnapshotComplete)
        assertEquals("SCHOOL_CANCELLED", dao.getLibraryBookingPlanById(before.id)?.status)
        assertEquals(sibling, dao.getLibraryBookingPlanById(sibling.id))
        assertTrue(writes.isEmpty())
    }

    @Test
    fun cancellationRequiresAnInactiveConsistentGroupEvenOnFirstSync() = runBlocking {
        val before = dao.getLibraryBookingPlansSnapshot().single()
        val late = job("sibling", "groupOne").put("booking_local_date", "2099-01-03")
        val receipt = cancellation()
        val invalid = listOf(
            snapshot(JSONArray().put(receipt)),
            snapshot(JSONArray().put(receipt), JSONArray().put(parent().put("enabled", true))),
            snapshot(JSONArray().put(receipt), JSONArray().put(parent()).put(parent())),
            snapshot(JSONArray().put(receipt).put(receipt), JSONArray().put(parent())),
            snapshot(JSONArray().put(receipt).put(late.put("external_execution_state", "DISPATCH_INTENT")), JSONArray().put(parent())),
            snapshot(JSONArray().put(receipt).put(job("another", "groupOne").put("user_intent_state", "ACTIVE")), JSONArray().put(parent()))
        )
        for (data in invalid) {
            val partial = sync(data)
            assertFalse(partial.bookingSnapshotComplete)
            assertTrue(partial.jobs.isEmpty())
            assertEquals(listOf(before), dao.getLibraryBookingPlansSnapshot())
        }
        val alias = cancellation().apply { put("schoolReservation", remove("school_reservation")) }
        val result = sync(snapshot(JSONArray().put(alias), JSONArray().put(parent())))
        assertTrue(result.bookingSnapshotComplete)
        assertEquals("SCHOOL_CANCELLED", dao.getLibraryBookingPlansSnapshot().single().status)
        assertTrue(writes.isEmpty())
    }
}
