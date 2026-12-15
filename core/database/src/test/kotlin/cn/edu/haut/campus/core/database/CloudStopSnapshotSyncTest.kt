package cn.edu.haut.campus.core.database

import cn.edu.haut.campus.core.campusservices.CloudSyncSnapshotResult
import cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile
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
    private val owner = "fixture-c03"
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

    @After
    fun close() = fixture.close()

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
}
