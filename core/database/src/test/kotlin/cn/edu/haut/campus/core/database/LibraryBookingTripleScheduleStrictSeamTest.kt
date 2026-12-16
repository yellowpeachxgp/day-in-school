package cn.edu.haut.campus.core.database

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.datastore.preferences.core.edit
import cn.edu.haut.campus.core.campusservices.BookingExecutionMode
import cn.edu.haut.campus.core.campusservices.LibraryBookingStageGateDecision
import cn.edu.haut.campus.core.campusservices.LibraryBookingTripleSchedulePolicy
import cn.edu.haut.campus.core.campusservices.TripleScheduleStage
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

/**
 * W0-11 剩余接缝验收：receiver/PendingIntent/repository strict seam。
 * 全部使用内存 Room、合成时间与合成计划，不访问真实学校账号或网络。
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class LibraryBookingTripleScheduleStrictSeamTest {
    private lateinit var fixture: RepairTestFixture
    private val repo get() = fixture.repository
    private val engine get() = repo.libraryBookingExecutionEngine
    private val bookingDao get() = fixture.database.cloudAndParcelDao()

    @Before
    fun setUp() {
        fixture = RepairTestFixture.create(
            RuntimeEnvironment.getApplication(),
            "prof_w011_strict_" + System.nanoTime()
        )
    }

    @After
    fun tearDown() {
        fixture.close()
    }

    private fun coherentPlan(
        id: String,
        fireZdt: ZonedDateTime = ZonedDateTime.of(2026, 11, 30, 8, 30, 0, 0, ZoneId.of("Asia/Shanghai")),
        executionMode: String = BookingExecutionMode.MANUAL_REMINDER.wireName,
        status: String = "ARMED",
        generation: Int = 1,
        remainingDays: Int = 1
    ): LibraryBookingPlanEntity {
        val fireAt = fireZdt.toInstant().toEpochMilli()
        return LibraryBookingPlanEntity(
            id = id,
            schoolId = "haut",
            executionMode = executionMode,
            targetLocalDate = fireZdt.toLocalDate().toString(),
            targetLocalTime = fireZdt.toLocalTime().format(DateTimeFormatter.ofPattern("HH:mm:ss")),
            timezoneId = fireZdt.zone.id,
            precheckAtEpochMillis = fireAt - 1_800_000L,
            finalCheckAtEpochMillis = fireAt - 300_000L,
            fireAtEpochMillis = fireAt,
            precheckStatus = "ARMED",
            finalCheckStatus = "ARMED",
            fireStatus = "ARMED",
            preferredAreaName = "五层中区",
            preferredSeatLabel = "05桌 A座",
            allowAlternativeSeat = true,
            cloudJobId = null,
            externalBookingId = null,
            evidenceSha256 = null,
            priceMicropeach = 0L,
            paymentState = "NOT_REQUIRED",
            status = status,
            stateVersion = 10,
            generation = generation,
            lastDiagnosticMessage = "合成计划",
            createdAtEpochMillis = fireAt - 3_600_000L,
            updatedAtEpochMillis = fireAt - 3_600_000L,
            repeatDays = remainingDays,
            remainingDays = remainingDays
        )
    }

    private suspend fun persisted(id: String): LibraryBookingPlanEntity =
        bookingDao.getLibraryBookingPlanById(id)!!

    private suspend fun executeCommandWithFixtureSession(
        command: LibrarySeatAlarmSubsystem.StrictStageAlarmCommand,
        nowEpochMillis: Long
    ): StrictStageAlarmExecution? = executeStrictStageAlarm(
        command = command,
        clock = { nowEpochMillis }
    ) { profileId, generation, block ->
        if (profileId != fixture.profile.id || generation != repo.sessionGeneration) {
            null
        } else {
            block(
                ActiveSession(
                    profileId = fixture.profile.id,
                    generation = generation,
                    repository = repo,
                    school = fixture.profile.school(),
                    label = fixture.profile.label
                )
            )
        }
    }

    @Test
    fun precheckBeforeWindowIsZeroSideEffect() = runBlocking {
        val plan = coherentPlan("plan_w011_precheck_not_due")
        bookingDao.upsertLibraryBookingPlan(plan)
        val before = persisted(plan.id)

        val result = engine.advanceBookingPlanStageAt(
            planId = plan.id,
            stage = TripleScheduleStage.PRECHECK,
            nowEpochMillis = plan.precheckAtEpochMillis - 1L
        ).getOrThrow()

        assertEquals(before, result)
        assertEquals(before, persisted(plan.id))
    }

    @Test
    fun closedPrecheckStageCannotBeBackfilledAfterFinalCheckOpens() = runBlocking {
        val plan = coherentPlan("plan_w011_precheck_closed")
        bookingDao.upsertLibraryBookingPlan(plan)
        val before = persisted(plan.id)

        val result = engine.advanceBookingPlanStageAt(
            planId = plan.id,
            stage = TripleScheduleStage.PRECHECK,
            nowEpochMillis = plan.finalCheckAtEpochMillis
        ).getOrThrow()

        assertEquals(before, result)
        assertEquals("ARMED", persisted(plan.id).precheckStatus)
        assertEquals(before.stateVersion, persisted(plan.id).stateVersion)
    }

    @Test
    fun precheckAtWindowOpenAdvancesExactlyOnce() = runBlocking {
        val plan = coherentPlan("plan_w011_precheck_due")
        bookingDao.upsertLibraryBookingPlan(plan)

        val result = engine.advanceBookingPlanStageAt(
            planId = plan.id,
            stage = TripleScheduleStage.PRECHECK,
            nowEpochMillis = plan.precheckAtEpochMillis
        ).getOrThrow()

        assertEquals("PRECHECK_OK", result.status)
        assertEquals("PRECHECK_OK", result.precheckStatus)
        assertEquals(plan.stateVersion + 1, result.stateVersion)

        val repeated = engine.advanceBookingPlanStageAt(
            planId = plan.id,
            stage = TripleScheduleStage.PRECHECK,
            nowEpochMillis = plan.precheckAtEpochMillis + 1L
        ).getOrThrow()
        assertEquals(result, repeated)
        assertEquals(result.stateVersion, persisted(plan.id).stateVersion)
    }

    @Test
    fun finalCheckAtWindowOpenAdvancesExactlyOnce() = runBlocking {
        val plan = coherentPlan("plan_w011_final_check_due")
        bookingDao.upsertLibraryBookingPlan(plan)

        val result = engine.advanceBookingPlanStageAt(
            planId = plan.id,
            stage = TripleScheduleStage.FINAL_CHECK,
            nowEpochMillis = plan.finalCheckAtEpochMillis
        ).getOrThrow()

        assertEquals("FINAL_CHECK_OK", result.status)
        assertEquals("FINAL_CHECK_OK", result.finalCheckStatus)
        assertEquals(plan.stateVersion + 1, result.stateVersion)

        val repeated = engine.advanceBookingPlanStageAt(
            planId = plan.id,
            stage = TripleScheduleStage.FINAL_CHECK,
            nowEpochMillis = plan.finalCheckAtEpochMillis + 1L
        ).getOrThrow()
        assertEquals(result, repeated)
        assertEquals(result.stateVersion, persisted(plan.id).stateVersion)
    }

    @Test
    fun fireBeforeTargetInstantDoesNotClaimDispatchOrMutatePlan() = runBlocking {
        val plan = coherentPlan("plan_w011_fire_not_due")
        bookingDao.upsertLibraryBookingPlan(plan)
        val before = persisted(plan.id)

        val result = engine.advanceBookingPlanStageAt(
            planId = plan.id,
            stage = TripleScheduleStage.FIRE,
            nowEpochMillis = plan.fireAtEpochMillis - 1L
        ).getOrThrow()

        assertEquals(before, result)
        assertEquals("ARMED", persisted(plan.id).fireStatus)
        assertEquals(before.stateVersion, persisted(plan.id).stateVersion)
    }

    @Test
    fun lateFireAfterExpiryAtomicallyExpiresAndDoesNotRetry() = runBlocking {
        val plan = coherentPlan("plan_w011_fire_expired")
        bookingDao.upsertLibraryBookingPlan(plan)
        val expiresAt = LibraryBookingTripleSchedulePolicy.expiresAtEpochMillis(
            targetLocalDate = LocalDate.parse(plan.targetLocalDate),
            timezoneId = ZoneId.of(plan.timezoneId),
            fireAtEpochMillis = plan.fireAtEpochMillis
        )

        val expired = engine.advanceBookingPlanStageAt(
            planId = plan.id,
            stage = TripleScheduleStage.FIRE,
            nowEpochMillis = expiresAt + 1L
        ).getOrThrow()

        assertEquals("EXPIRED", expired.status)
        assertEquals("EXPIRED", expired.fireStatus)
        assertEquals(0, expired.remainingDays)
        assertEquals(plan.stateVersion + 1, expired.stateVersion)
        assertEquals("已超过本日预约执行截止时刻，已停止迟到闹钟与后续自动续期", expired.lastDiagnosticMessage)

        val second = engine.advanceBookingPlanStageAt(
            planId = plan.id,
            stage = TripleScheduleStage.FIRE,
            nowEpochMillis = expiresAt + 2L
        ).getOrThrow()
        assertEquals(expired.stateVersion, second.stateVersion)
        assertEquals("EXPIRED", second.status)
    }

    @Test
    fun staleGenerationOrFireInstantIsRejectedEvenInsideWindow() = runBlocking {
        val plan = coherentPlan("plan_w011_stale_generation", generation = 3)
        bookingDao.upsertLibraryBookingPlan(plan)
        val alarm = LibrarySeatAlarmSubsystem.StrictStageAlarmCommand(
            planId = plan.id,
            stage = TripleScheduleStage.FIRE,
            profileId = fixture.profile.id,
            sessionGeneration = 1L,
            planGeneration = plan.generation,
            fireAtEpochMillis = plan.fireAtEpochMillis,
            executionMode = plan.executionMode
        )
        for (stale in listOf(
            alarm.copy(profileId = "另一个合成身份"),
            alarm.copy(sessionGeneration = alarm.sessionGeneration + 1),
            alarm.copy(planGeneration = plan.generation + 1),
            alarm.copy(fireAtEpochMillis = plan.fireAtEpochMillis + 1),
            alarm.copy(executionMode = BookingExecutionMode.CLOUD_HOSTED.wireName)
        )) {
            assertNull(engine.advanceScheduledBookingStage(stale) { plan.fireAtEpochMillis })
            assertEquals(plan, persisted(plan.id))
        }
        assertEquals("REMINDER_SENT", (engine.advanceScheduledBookingStage(alarm) { plan.fireAtEpochMillis })?.updated?.status)
    }

    @Test
    fun dispatchClaimRetryAndOwnershipRequireSameFireInstant() = runBlocking {
        val plan = coherentPlan(
            "plan_w011_dispatch_fire_cas",
            executionMode = BookingExecutionMode.LOCAL_DEVICE.wireName
        )
        bookingDao.upsertLibraryBookingPlan(plan)

        val wrongFireClaim = bookingDao.claimBookingPlanForDispatch(
            planId = plan.id,
            expectedExecutionMode = plan.executionMode,
            expectedGeneration = plan.generation,
            expectedFireAtEpochMillis = plan.fireAtEpochMillis + 1L,
            attemptId = "attempt_wrong_fire",
            nowEpochMillis = plan.fireAtEpochMillis
        )
        assertEquals(0, wrongFireClaim)
        assertEquals(plan, persisted(plan.id))

        val claim = bookingDao.claimBookingPlanForDispatch(
            planId = plan.id,
            expectedExecutionMode = plan.executionMode,
            expectedGeneration = plan.generation,
            expectedFireAtEpochMillis = plan.fireAtEpochMillis,
            attemptId = "attempt_correct_fire",
            nowEpochMillis = plan.fireAtEpochMillis
        )
        assertEquals(1, claim)
        assertEquals(
            0,
            bookingDao.retryBookingPlanDispatchForAttempt(
                planId = plan.id,
                expectedExecutionMode = plan.executionMode,
                expectedGeneration = plan.generation,
                expectedFireAtEpochMillis = plan.fireAtEpochMillis + 1L,
                attemptId = "attempt_correct_fire",
                nowEpochMillis = plan.fireAtEpochMillis + 1L
            )
        )
        assertEquals(
            0,
            bookingDao.isBookingPlanOwnedByAttempt(
                planId = plan.id,
                expectedExecutionMode = plan.executionMode,
                expectedGeneration = plan.generation,
                expectedFireAtEpochMillis = plan.fireAtEpochMillis + 1L,
                attemptId = "attempt_correct_fire"
            )
        )
        assertEquals(
            1,
            bookingDao.retryBookingPlanDispatchForAttempt(
                planId = plan.id,
                expectedExecutionMode = plan.executionMode,
                expectedGeneration = plan.generation,
                expectedFireAtEpochMillis = plan.fireAtEpochMillis,
                attemptId = "attempt_correct_fire",
                nowEpochMillis = plan.fireAtEpochMillis + 2L
            )
        )
        assertEquals(
            1,
            bookingDao.isBookingPlanOwnedByAttempt(
                planId = plan.id,
                expectedExecutionMode = plan.executionMode,
                expectedGeneration = plan.generation,
                expectedFireAtEpochMillis = plan.fireAtEpochMillis,
                attemptId = "attempt_correct_fire"
            )
        )
    }

    @Test
    fun targetOutsideSchoolWindowExpiresFailClosed() = runBlocking {
        val fireZdt = ZonedDateTime.of(2026, 11, 30, 21, 30, 0, 0, ZoneId.of("Asia/Shanghai"))
        val plan = coherentPlan("plan_w011_target_outside", fireZdt = fireZdt)
        bookingDao.upsertLibraryBookingPlan(plan)

        val result = engine.advanceBookingPlanStageAt(
            planId = plan.id,
            stage = TripleScheduleStage.FIRE,
            nowEpochMillis = plan.fireAtEpochMillis
        ).getOrThrow()

        assertEquals("EXPIRED", result.status)
        assertEquals("EXPIRED", result.fireStatus)
        assertEquals("预约目标时刻不在学校允许窗口内，已停止本地执行", result.lastDiagnosticMessage)
    }

    @Test
    fun deactivatedRepositorySessionCannotAdvanceAnyStage() = runBlocking {
        val plan = coherentPlan("plan_w011_deactivated_session")
        bookingDao.upsertLibraryBookingPlan(plan)
        repo.deactivateSession()

        val denied = engine.advanceBookingPlanStageAt(
            planId = plan.id,
            stage = TripleScheduleStage.FIRE,
            nowEpochMillis = plan.fireAtEpochMillis
        )

        assertTrue(denied.isFailure)
        assertEquals(plan, persisted(plan.id))
    }

    @Test
    fun unknownExecutionModeOrMalformedTimeFactsFailClosed() = runBlocking {
        val unknownMode = coherentPlan("plan_w011_unknown_mode", executionMode = "LOCAL_UNKNOWN")
        bookingDao.upsertLibraryBookingPlan(unknownMode)
        val denied = engine.advanceBookingPlanStageAt(
            planId = unknownMode.id,
            stage = TripleScheduleStage.FIRE,
            nowEpochMillis = unknownMode.fireAtEpochMillis
        )
        assertTrue(denied.isFailure)
        assertEquals(unknownMode, persisted(unknownMode.id))

        val malformedZone = coherentPlan("plan_w011_bad_zone").copy(timezoneId = "Not/AZone")
        bookingDao.upsertLibraryBookingPlan(malformedZone)
        val malformedDenied = engine.advanceBookingPlanStageAt(
            planId = malformedZone.id,
            stage = TripleScheduleStage.FIRE,
            nowEpochMillis = malformedZone.fireAtEpochMillis
        )
        assertTrue(malformedDenied.isFailure)
        assertEquals(malformedZone, persisted(malformedZone.id))

        val nonCanonicalCase = coherentPlan("plan_w011_lowercase_mode", executionMode = "local_device")
        bookingDao.upsertLibraryBookingPlan(nonCanonicalCase)
        val nonCanonicalDenied = engine.advanceBookingPlanStageAt(
            planId = nonCanonicalCase.id,
            stage = TripleScheduleStage.FIRE,
            nowEpochMillis = nonCanonicalCase.fireAtEpochMillis
        )
        assertTrue(nonCanonicalDenied.isFailure)
        assertEquals(nonCanonicalCase, persisted(nonCanonicalCase.id))
        assertNull(LibraryBookingTripleScheduleStrictSeam.factsOrNull(nonCanonicalCase))
    }

    @Test
    fun smallFireInstantDriftBeforeOriginalExpiryFailsClosed() = runBlocking {
        val drifted = coherentPlan("plan_w011_fire_instant_drift").copy(
            fireAtEpochMillis = coherentPlan("plan_w011_fire_instant_drift_reference").fireAtEpochMillis + 1L
        )
        bookingDao.upsertLibraryBookingPlan(drifted)

        assertNull(LibraryBookingTripleScheduleStrictSeam.factsOrNull(drifted))
        val denied = engine.advanceBookingPlanStageAt(
            planId = drifted.id,
            stage = TripleScheduleStage.FIRE,
            nowEpochMillis = drifted.fireAtEpochMillis
        )

        assertTrue(denied.isFailure)
        assertEquals(drifted, persisted(drifted.id))
    }

    @Test
    fun plannerLateRebuiltFireInstantRemainsAcceptedInsideSameSchoolWindow() {
        val base = coherentPlan("plan_w011_late_rebuild_reference")
        val originalExpiry = LibraryBookingTripleSchedulePolicy.expiresAtEpochMillis(
            targetLocalDate = LocalDate.parse(base.targetLocalDate),
            timezoneId = ZoneId.of(base.timezoneId),
            fireAtEpochMillis = base.fireAtEpochMillis
        )
        val lateFireAt = originalExpiry + 301_000L
        val lateRebuilt = base.copy(
            precheckAtEpochMillis = lateFireAt - 1_800_000L,
            finalCheckAtEpochMillis = lateFireAt - 300_000L,
            fireAtEpochMillis = lateFireAt
        )

        val facts = LibraryBookingTripleScheduleStrictSeam.factsOrNull(lateRebuilt)
        assertNotNull(facts)
        val evaluation = LibraryBookingTripleScheduleStrictSeam.evaluate(
            plan = lateRebuilt,
            stage = TripleScheduleStage.FIRE,
            atEpochMillis = lateRebuilt.fireAtEpochMillis
        )
        assertEquals(LibraryBookingStageGateDecision.DUE, evaluation?.decision)
    }

    @Test
    fun precheckAndFinalCheckConditionalUpdatesHaveSingleWinner() = runBlocking {
        val plan = coherentPlan("plan_w011_stage_cas")
        bookingDao.upsertLibraryBookingPlan(plan)

        val precheckWin = bookingDao.completeBookingPrecheckIfStillPending(
            planId = plan.id,
            expectedExecutionMode = plan.executionMode,
            expectedGeneration = plan.generation,
            expectedFireAtEpochMillis = plan.fireAtEpochMillis,
            diagnosticMessage = "预检完成",
            nowEpochMillis = plan.precheckAtEpochMillis
        )
        val precheckDuplicate = bookingDao.completeBookingPrecheckIfStillPending(
            planId = plan.id,
            expectedExecutionMode = plan.executionMode,
            expectedGeneration = plan.generation,
            expectedFireAtEpochMillis = plan.fireAtEpochMillis,
            diagnosticMessage = "不应覆盖",
            nowEpochMillis = plan.precheckAtEpochMillis + 1L
        )
        assertEquals(1, precheckWin)
        assertEquals(0, precheckDuplicate)
        assertEquals(plan.stateVersion + 1, persisted(plan.id).stateVersion)
        assertEquals("预检完成", persisted(plan.id).lastDiagnosticMessage)

        val finalWin = bookingDao.completeBookingFinalCheckIfStillPending(
            planId = plan.id,
            expectedExecutionMode = plan.executionMode,
            expectedGeneration = plan.generation,
            expectedFireAtEpochMillis = plan.fireAtEpochMillis,
            diagnosticMessage = "临检完成",
            nowEpochMillis = plan.finalCheckAtEpochMillis
        )
        val finalDuplicate = bookingDao.completeBookingFinalCheckIfStillPending(
            planId = plan.id,
            expectedExecutionMode = plan.executionMode,
            expectedGeneration = plan.generation,
            expectedFireAtEpochMillis = plan.fireAtEpochMillis,
            diagnosticMessage = "不应覆盖",
            nowEpochMillis = plan.finalCheckAtEpochMillis + 1L
        )
        assertEquals(1, finalWin)
        assertEquals(0, finalDuplicate)
        assertEquals(plan.stateVersion + 2, persisted(plan.id).stateVersion)
        assertEquals("临检完成", persisted(plan.id).lastDiagnosticMessage)
    }

    @Test
    fun expireConditionalUpdateNeverOverwritesConcurrentCancellationOrNewGeneration() = runBlocking {
        val original = coherentPlan("plan_w011_expire_cas", generation = 1)
        val concurrentlyCancelled = original.copy(
            status = "CANCELLED",
            fireStatus = "CANCELLED",
            generation = 2,
            stateVersion = original.stateVersion + 1,
            remainingDays = 0
        )
        bookingDao.upsertLibraryBookingPlan(concurrentlyCancelled)

        val rows = bookingDao.expireBookingPlanIfStillActiveForGeneration(
            planId = original.id,
            expectedExecutionMode = original.executionMode,
            expectedGeneration = original.generation,
            expectedFireAtEpochMillis = original.fireAtEpochMillis,
            diagnosticMessage = "不应覆盖并发取消",
            nowEpochMillis = original.fireAtEpochMillis + 1L
        )

        assertEquals(0, rows)
        assertEquals(concurrentlyCancelled, persisted(original.id))
    }

    @Test
    fun crashRecoveryUsesSameExpiryGateInsteadOfRearmingLateAlarm() = runBlocking {
        val plan = coherentPlan("plan_w011_restore_expired")
        bookingDao.upsertLibraryBookingPlan(plan)
        val expiresAt = LibraryBookingTripleSchedulePolicy.expiresAtEpochMillis(
            targetLocalDate = LocalDate.parse(plan.targetLocalDate),
            timezoneId = ZoneId.of(plan.timezoneId),
            fireAtEpochMillis = plan.fireAtEpochMillis
        )

        engine.rescheduleActiveLocalBookingPlans(nowEpochMillis = expiresAt + 1L)

        val restored = persisted(plan.id)
        assertEquals("EXPIRED", restored.status)
        assertEquals("EXPIRED", restored.fireStatus)
        assertEquals(0, restored.remainingDays)
        assertEquals(plan.stateVersion + 1, restored.stateVersion)
    }

    @Test
    fun processDeathDuringDispatchRecoversUnknownAndNeverRearmsLateAlarm() = runBlocking {
        val plan = coherentPlan("plan_w011_process_death").copy(
            status = "EXECUTING",
            fireStatus = "DISPATCH_INTENT:attempt_dead_process"
        )
        bookingDao.upsertLibraryBookingPlan(plan)
        val expiresAt = LibraryBookingTripleSchedulePolicy.expiresAtEpochMillis(
            targetLocalDate = LocalDate.parse(plan.targetLocalDate),
            timezoneId = ZoneId.of(plan.timezoneId),
            fireAtEpochMillis = plan.fireAtEpochMillis
        )
        val context = RuntimeEnvironment.getApplication()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        fun alarmsForPlan() = shadowOf(alarmManager).scheduledAlarms.count { alarm ->
            shadowOf(alarm.operation).savedIntent?.getStringExtra(LibrarySeatAlarmSubsystem.EXTRA_PLAN_ID) == plan.id
        }
        val beforeAlarmCount = alarmsForPlan()

        engine.rescheduleActiveLocalBookingPlans(nowEpochMillis = expiresAt + 1L)

        val restored = persisted(plan.id)
        assertEquals("RESULT_UNKNOWN", restored.status)
        assertEquals("RESULT_UNKNOWN", restored.fireStatus)
        assertEquals(0, restored.remainingDays)
        assertEquals(plan.stateVersion + 1, restored.stateVersion)
        assertTrue(restored.lastDiagnosticMessage.orEmpty().contains("禁止重复提交"))
        assertEquals(beforeAlarmCount, alarmsForPlan())
    }

    @Test
    fun pendingIntentCarriesProfileSessionPlanGenerationAndFireIdentity() {
        val context = RuntimeEnvironment.getApplication()
        val intent = LibrarySeatAlarmSubsystem.buildStageIntent(
            context = context,
            planId = "plan_w011_intent",
            stage = "FIRE",
            areaName = "五层中区",
            seatLabel = "05桌 A座",
            executionMode = "LOCAL_DEVICE",
            profileId = "profile_test",
            sessionGeneration = 7L,
            planGeneration = 3,
            fireAtEpochMillis = 123_456_789L
        )

        val decoded = LibrarySeatAlarmSubsystem.decodeStrictStageAlarmCommand(intent)
        assertEquals("plan_w011_intent", decoded?.planId)
        assertEquals(TripleScheduleStage.FIRE, decoded?.stage)
        assertEquals("profile_test", decoded?.profileId)
        assertEquals(7L, decoded?.sessionGeneration)
        assertEquals(3, decoded?.planGeneration)
        assertEquals(123_456_789L, decoded?.fireAtEpochMillis)
        assertNotEquals(
            LibrarySeatAlarmSubsystem.requestCodeFor("plan_w011_intent", "FIRE", 3),
            LibrarySeatAlarmSubsystem.requestCodeFor("plan_w011_intent", "FIRE", 4)
        )
    }

    @Test
    fun scheduledStageAlarmsCarryStrictIdentityExtras() {
        val context = RuntimeEnvironment.getApplication()
        val zone = ZoneId.of("Asia/Shanghai")
        val targetDate = ZonedDateTime.now(zone).toLocalDate().plusDays(1)
        val fireZdt = ZonedDateTime.of(targetDate, LocalTime.of(8, 30), zone)
        val plan = coherentPlan(
            "plan_w011_schedule_shadow",
            fireZdt = fireZdt,
            executionMode = BookingExecutionMode.LOCAL_DEVICE.wireName,
            generation = 5
        )
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

        LibrarySeatAlarmSubsystem.schedulePlanAlarms(
            context = context,
            plan = plan,
            profileId = fixture.profile.id,
            sessionGeneration = 11L
        )

        try {
            val stageIntents = shadowOf(alarmManager).scheduledAlarms.mapNotNull { alarm ->
                shadowOf(alarm.operation).savedIntent?.takeIf { intent ->
                    intent.getStringExtra(LibrarySeatAlarmSubsystem.EXTRA_PLAN_ID) == plan.id
                }
            }
            assertEquals(3, stageIntents.size)
            assertEquals(
                setOf(
                    TripleScheduleStage.PRECHECK,
                    TripleScheduleStage.FINAL_CHECK,
                    TripleScheduleStage.FIRE
                ),
                stageIntents.map {
                    TripleScheduleStage.valueOf(it.getStringExtra(LibrarySeatAlarmSubsystem.EXTRA_STAGE).orEmpty())
                }.toSet()
            )
            for (intent in stageIntents) {
                assertEquals(fixture.profile.id, intent.getStringExtra(LibrarySeatAlarmSubsystem.EXTRA_PROFILE_ID))
                assertEquals(11L, intent.getLongExtra(LibrarySeatAlarmSubsystem.EXTRA_SESSION_GENERATION, -1L))
                assertEquals(5, intent.getIntExtra(LibrarySeatAlarmSubsystem.EXTRA_PLAN_GENERATION, -1))
                assertEquals(plan.fireAtEpochMillis, intent.getLongExtra(LibrarySeatAlarmSubsystem.EXTRA_FIRE_AT_EPOCH_MILLIS, -1L))
                assertEquals(plan.executionMode, intent.getStringExtra(LibrarySeatAlarmSubsystem.EXTRA_EXECUTION_MODE))
                assertNotNull(LibrarySeatAlarmSubsystem.decodeStrictStageAlarmCommand(intent))
            }
        } finally {
            LibrarySeatAlarmSubsystem.cancelPlanAlarms(context, plan.id, knownGeneration = plan.generation)
        }
    }

    @Test
    fun receiverCoreExecutesOnlyMatchingProfileSessionAndPlanGeneration() = runBlocking {
        val plan = coherentPlan("plan_w011_receiver_core", generation = 3)
        bookingDao.upsertLibraryBookingPlan(plan)
        fun command(
            sessionGeneration: Long = 1L,
            planGeneration: Int = 3,
            fireAt: Long = plan.fireAtEpochMillis,
            executionMode: String = plan.executionMode
        ) = LibrarySeatAlarmSubsystem.StrictStageAlarmCommand(
            planId = plan.id,
            stage = TripleScheduleStage.FIRE,
            profileId = fixture.profile.id,
            sessionGeneration = sessionGeneration,
            planGeneration = planGeneration,
            fireAtEpochMillis = fireAt,
            executionMode = executionMode
        )

        assertNull(executeCommandWithFixtureSession(command().copy(profileId = "另一个合成身份"), plan.fireAtEpochMillis))
        assertNull(executeCommandWithFixtureSession(command(sessionGeneration = 2L), plan.fireAtEpochMillis))
        assertNull(executeCommandWithFixtureSession(command(planGeneration = 4), plan.fireAtEpochMillis))
        assertNull(executeCommandWithFixtureSession(command(fireAt = plan.fireAtEpochMillis + 1L), plan.fireAtEpochMillis))
        assertNull(executeCommandWithFixtureSession(command(executionMode = "CLOUD_HOSTED"), plan.fireAtEpochMillis))
        assertEquals(plan, persisted(plan.id))

        repo.deactivateSession()
        repo.activateSession(2L)
        assertNull(executeCommandWithFixtureSession(command(), plan.fireAtEpochMillis))
        assertEquals(plan, persisted(plan.id))
        val execution = executeCommandWithFixtureSession(command(sessionGeneration = 2L), plan.fireAtEpochMillis)
        assertNotNull(execution)
        assertEquals("REMINDER_SENT", execution?.updated?.status)
        assertEquals(plan.generation, execution?.updated?.generation)
    }

    @Test
    fun recoveryAndAlarmDeliveryAdvanceEachPersistedStageExactlyOnce() = runBlocking {
        val plan = coherentPlan("plan_w011_full_alarm_chain")
        val context = RuntimeEnvironment.getApplication()
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        bookingDao.upsertLibraryBookingPlan(plan)
        fun scheduledStages() = shadowOf(alarmManager).scheduledAlarms.mapNotNull { alarm ->
            val command = LibrarySeatAlarmSubsystem.decodeStrictStageAlarmCommand(
                shadowOf(alarm.operation).savedIntent
            )
            command?.takeIf { it.planId == plan.id }?.let { it.stage to (it to alarm.triggerAtTime) }
        }.toMap()

        try {
            engine.rescheduleActiveLocalBookingPlans(plan.precheckAtEpochMillis - 1)
            assertEquals(TripleScheduleStage.entries.toSet(), scheduledStages().keys)
            val steps = listOf(
                TripleScheduleStage.PRECHECK to ("PRECHECK_OK" to plan.precheckAtEpochMillis),
                TripleScheduleStage.FINAL_CHECK to ("FINAL_CHECK_OK" to plan.finalCheckAtEpochMillis),
                TripleScheduleStage.FIRE to ("REMINDER_SENT" to plan.fireAtEpochMillis)
            )
            for ((index, step) in steps.withIndex()) {
                val (stage, expected) = step
                val (status, triggerAt) = expected
                val (command, actualTriggerAt) = scheduledStages().getValue(stage)
                assertEquals(triggerAt, actualTriggerAt)
                assertEquals(status, executeCommandWithFixtureSession(command, triggerAt)?.updated?.status)
                val durablyAdvanced = persisted(plan.id)
                val transitions = if (stage == TripleScheduleStage.FIRE) 2 else 1
                assertEquals(plan.stateVersion + index + transitions, durablyAdvanced.stateVersion)
                executeCommandWithFixtureSession(command, triggerAt)
                assertEquals(durablyAdvanced, persisted(plan.id))
                engine.rescheduleActiveLocalBookingPlans(triggerAt)
                assertEquals(steps.drop(index + 1).map { it.first }.toSet(), scheduledStages().keys)
            }
            val completed = persisted(plan.id)
            assertEquals("PRECHECK_OK", completed.precheckStatus)
            assertEquals("FINAL_CHECK_OK", completed.finalCheckStatus)
            assertEquals("REMINDER_SENT", completed.fireStatus)
        } finally {
            LibrarySeatAlarmSubsystem.cancelPlanAlarms(context, plan.id, knownGeneration = plan.generation)
        }
    }

    @Test
    fun planCreatedAtFinalCheckBoundaryRecordsOnlyChecksActuallyRun() = runBlocking {
        val plan = coherentPlan("plan_w011_create_at_final")
        val created = repo.libraryBookingPlanRepository.createDualEngineBookingPlan(
            executionMode = BookingExecutionMode.MANUAL_REMINDER,
            targetDate = LocalDate.parse(plan.targetLocalDate),
            targetTimeText = plan.targetLocalTime,
            preferredAreaName = plan.preferredAreaName,
            preferredSeatLabel = plan.preferredSeatLabel,
            nowEpochMillis = plan.finalCheckAtEpochMillis
        ).getOrThrow()

        assertEquals("ARMED", created.precheckStatus)
        assertEquals("ARMED", created.finalCheckStatus)
        engine.advanceBookingPlanStageAt(created.id, TripleScheduleStage.FINAL_CHECK, created.finalCheckAtEpochMillis).getOrThrow()
        assertEquals("ARMED", persisted(created.id).precheckStatus)
        assertEquals("FINAL_CHECK_OK", persisted(created.id).finalCheckStatus)
        engine.advanceBookingPlanStageAt(created.id, TripleScheduleStage.FIRE, created.fireAtEpochMillis).getOrThrow()
        val finished = persisted(created.id)
        assertEquals("ARMED", finished.precheckStatus)
        assertEquals("FINAL_CHECK_OK", finished.finalCheckStatus)
        assertEquals("REMINDER_SENT", finished.status)
    }

    @Test
    fun legacyLocalModesRetainTheirRecordsAndOnlyDeliverOfficialManualReminders() = runBlocking {
        listOf("LOCAL_DEVICE", "LOCAL_ASSISTED").forEachIndexed { index, mode ->
            val plan = coherentPlan("plan_w011_manual_migration_$index", executionMode = mode)
            bookingDao.upsertLibraryBookingPlan(plan)
            val updated = engine.advanceBookingPlanStageAt(plan.id, TripleScheduleStage.FIRE, plan.fireAtEpochMillis)
                .getOrThrow()
            assertEquals(mode, updated.executionMode)
            assertEquals("REMINDER_SENT", updated.status)
            assertTrue(updated.lastDiagnosticMessage.orEmpty().contains("学校官方入口手动选座"))
            assertEquals(plan.targetLocalTime, updated.targetLocalTime)
            assertEquals(plan.preferredSeatLabel, updated.preferredSeatLabel)
            assertNull(updated.externalBookingId)
            assertNull(updated.evidenceSha256)
        }
    }

    @Test
    fun allStagesRejectDifferentStudentUnderTheSameProfileAndSession() = runBlocking {
        val plan = coherentPlan("plan_w011_old_binding").copy(ownerStudentId = "stu-a")
        bookingDao.upsertLibraryBookingPlan(plan)
        fixture.dataStore.edit { it[CampusRepositoryPrefKeys.LEGACY_SAVED_STUDENT_ID] = "stu-b" }
        for ((stage, now) in listOf(
            TripleScheduleStage.PRECHECK to plan.precheckAtEpochMillis,
            TripleScheduleStage.FINAL_CHECK to plan.finalCheckAtEpochMillis,
            TripleScheduleStage.FIRE to plan.fireAtEpochMillis
        )) {
            assertNull(executeCommandWithFixtureSession(stageCommand(plan, stage), now))
            assertTrue(engine.advanceBookingPlanStageAt(plan.id, stage, now).isFailure)
        }
        assertEquals(plan, persisted(plan.id))
    }

    @Test
    fun reminderClaimAndNotificationRecoverAfterDeadlineWithTheSameTag() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val manager = context.getSystemService(NotificationManager::class.java)
        val notifications = shadowOf(manager)
        val plan = coherentPlan("plan_w011_pending_receipt")
        bookingDao.upsertLibraryBookingPlan(plan)
        notifications.setNotificationsEnabled(false)
        try {
            val pending = engine.advanceBookingPlanStageAt(plan.id, TripleScheduleStage.FIRE, plan.fireAtEpochMillis)
                .getOrThrow()
            assertEquals(BOOKING_REMINDER_PENDING, pending.fireStatus)
            assertEquals(plan.stateVersion + 1, persisted(plan.id).stateVersion)

            notifications.setNotificationsEnabled(true)
            val tag = LibrarySeatAlarmSubsystem.reminderNotificationTag(fixture.profile.id, plan)
            val notificationId = LibrarySeatAlarmSubsystem.requestCodeFor(plan.id, "FIRE", plan.generation)
            // 模拟系统已收到提醒，进程在 Room 回执前退出。
            assertTrue(LibrarySeatAlarmSubsystem.postNotification(context, notificationId, "测试提醒", "合成提醒", tag))
            val afterCutoff = plan.fireAtEpochMillis + 1_800_001L
            engine.rescheduleActiveLocalBookingPlans(afterCutoff)
            assertEquals(BOOKING_REMINDER_PENDING, persisted(plan.id).fireStatus)
            val alarmManager = context.getSystemService(AlarmManager::class.java)
            val recovery = shadowOf(alarmManager).scheduledAlarms.single { alarm ->
                LibrarySeatAlarmSubsystem.decodeStrictStageAlarmCommand(shadowOf(alarm.operation).savedIntent)?.planId == plan.id
            }
            val command = checkNotNull(
                LibrarySeatAlarmSubsystem.decodeStrictStageAlarmCommand(shadowOf(recovery.operation).savedIntent)
            )
            executeCommandWithFixtureSession(command, recovery.triggerAtTime)
            executeCommandWithFixtureSession(command, recovery.triggerAtTime)
            assertEquals("REMINDER_SENT", persisted(plan.id).fireStatus)
            assertEquals(plan.stateVersion + 2, persisted(plan.id).stateVersion)
            assertEquals(1, manager.activeNotifications.count { it.tag == tag && it.id == notificationId })
        } finally {
            notifications.setNotificationsEnabled(true)
            LibrarySeatAlarmSubsystem.cancelPlanAlarms(context, plan.id, plan.generation)
        }
    }

    @Test
    fun fireReadsDeadlineAfterTheCredentialAndPlanLocks() = runBlocking {
        val plan = coherentPlan("plan_w011_lock_clock")
        bookingDao.upsertLibraryBookingPlan(plan)
        val expires = plan.fireAtEpochMillis + 1_800_000L
        val locked = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val held = async {
            repo.cloudIdentityRepository.withBookingStudentId {
                locked.complete(Unit)
                release.await()
            }
        }
        withTimeout(5_000) { locked.await() }
        var now = expires
        val observed = CompletableDeferred<Long>()
        val fired = async(start = CoroutineStart.UNDISPATCHED) {
            engine.advanceScheduledBookingStage(stageCommand(plan, TripleScheduleStage.FIRE)) {
                observed.complete(now)
                now
            }
        }
        try {
            assertTrue(!observed.isCompleted)
            now = expires + 1
        } finally {
            release.complete(Unit)
        }
        withTimeout(5_000) { held.await(); fired.await() }
        assertEquals(expires + 1, observed.await())
        assertEquals("EXPIRED", persisted(plan.id).status)
    }

    @Test
    fun receiptAfterInclusiveCutoffPreservesNextDayReminder() = runBlocking {
        val plan = coherentPlan("plan_w011_receipt_clock", remainingDays = 2)
        bookingDao.upsertLibraryBookingPlan(plan)
        val expires = plan.fireAtEpochMillis + 1_800_000L
        var clockCalls = 0
        val execution = engine.advanceScheduledBookingStage(stageCommand(plan, TripleScheduleStage.FIRE)) {
            if (clockCalls++ == 0) expires else expires + 1
        }!!
        assertEquals(plan.generation + 1, execution.updated.generation)
        assertEquals("ARMED", execution.updated.status)
        assertEquals(1, execution.updated.remainingDays)
        val archiveId = plan.id + "_d_" + plan.targetLocalDate.replace("-", "")
        assertEquals("REMINDER_SENT", persisted(archiveId).status)
    }

    @Test
    fun lateRebuildInLastSecondActuallySchedulesTheLastMillisecond() = runBlocking {
        val start = ZonedDateTime.of(2026, 11, 30, 20, 59, 59, 0, ZoneId.of("Asia/Shanghai"))
        val plan = coherentPlan("plan_w011_last_millisecond", fireZdt = start)
        val now = plan.fireAtEpochMillis + 1_800_001L
        val rebuilt = repo.libraryBookingPlanRepository.createDualEngineBookingPlan(
            executionMode = BookingExecutionMode.LOCAL_DEVICE,
            targetDate = start.toLocalDate(),
            targetTimeText = plan.targetLocalTime,
            preferredAreaName = plan.preferredAreaName,
            preferredSeatLabel = plan.preferredSeatLabel,
            nowEpochMillis = now
        ).getOrThrow()
        val cutoff = start.toLocalDate().atTime(21, 30).atZone(start.zone).toInstant().toEpochMilli()
        assertEquals(BookingExecutionMode.MANUAL_REMINDER.wireName, rebuilt.executionMode)
        assertEquals(cutoff - 1L, rebuilt.fireAtEpochMillis)
        assertEquals(LibraryBookingStageGateDecision.DUE,
            LibraryBookingTripleScheduleStrictSeam.evaluate(rebuilt, TripleScheduleStage.FIRE, cutoff)?.decision)
        val context = RuntimeEnvironment.getApplication()
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val scheduled = shadowOf(alarmManager).scheduledAlarms.single {
            val command = LibrarySeatAlarmSubsystem.decodeStrictStageAlarmCommand(shadowOf(it.operation).savedIntent)
            command?.planId == rebuilt.id && command.stage == TripleScheduleStage.FIRE
        }
        assertEquals(cutoff - 1L, scheduled.triggerAtTime)
    }

    @Test
    fun wipeCancelsOldAndCurrentAlarmGenerations() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val alarmManager = context.getSystemService(AlarmManager::class.java)
        val old = coherentPlan("plan_w011_wipe_alarm", generation = 1)
        val current = old.copy(generation = 2)
        bookingDao.upsertLibraryBookingPlan(current)
        for (plan in listOf(old, current)) {
            LibrarySeatAlarmSubsystem.schedulePlanAlarms(
                context, plan, fixture.profile.id, 1L, plan.precheckAtEpochMillis - 1
            )
        }
        assertEquals(6, shadowOf(alarmManager).scheduledAlarms.count {
            LibrarySeatAlarmSubsystem.decodeStrictStageAlarmCommand(shadowOf(it.operation).savedIntent)?.planId == old.id
        })
        repo.profileDataWiper.wipeAllPersonalData()
        assertNull(bookingDao.getLibraryBookingPlanById(old.id))
        assertTrue(shadowOf(alarmManager).scheduledAlarms.none {
            LibrarySeatAlarmSubsystem.decodeStrictStageAlarmCommand(shadowOf(it.operation).savedIntent)?.planId == old.id
        })
    }

    @Test
    @Config(sdk = [31], shadows = [RejectedBookingAlarmManager::class])
    fun restoreReportsAndroidAlarmRejectionWithoutAdvancingOrDuplicatingPlans() = runBlocking {
        val plan = coherentPlan("restore_alarm_failure")
        bookingDao.upsertLibraryBookingPlan(plan)
        val now = plan.precheckAtEpochMillis - 1_000L
        RejectedBookingAlarmManager.attempts = 0
        val failure = runCatching { engine.restoreBookingReminders(now) }.exceptionOrNull()
        assertTrue(failure is SecurityException)
        assertEquals(3, RejectedBookingAlarmManager.attempts)
        assertEquals(plan, persisted(plan.id))
        // 普通启动保留原来的尽力调度行为。
        engine.rescheduleActiveLocalBookingPlans(now)
        assertEquals(6, RejectedBookingAlarmManager.attempts)
        assertEquals(listOf(plan), bookingDao.getLibraryBookingPlansSnapshot())
    }

    private fun stageCommand(plan: LibraryBookingPlanEntity, stage: TripleScheduleStage) =
        LibrarySeatAlarmSubsystem.StrictStageAlarmCommand(
            plan.id, stage, fixture.profile.id, checkNotNull(repo.sessionGeneration),
            plan.generation, plan.fireAtEpochMillis, plan.executionMode
        )

    @Test
    fun legacyOrIncompletePendingIntentFailsClosed() {
        val context = RuntimeEnvironment.getApplication()
        val legacy = Intent(context, LibrarySeatAlarmReceiver::class.java).apply {
            action = LibrarySeatAlarmSubsystem.ACTION_EXECUTE_STAGE
            putExtra(LibrarySeatAlarmSubsystem.EXTRA_PLAN_ID, "plan_w011_legacy")
            putExtra(LibrarySeatAlarmSubsystem.EXTRA_STAGE, "FIRE")
        }

        assertNull(LibrarySeatAlarmSubsystem.decodeStrictStageAlarmCommand(legacy))
        assertNull(LibrarySeatAlarmSubsystem.decodeStrictStageAlarmCommand(Intent("cn.edu.haut.campus.action.WRONG")))
    }
}

/** 仅替换系统闹钟服务，让测试经过真实的预约归属、窗口和注册调用。 */
@Implements(AlarmManager::class)
class RejectedBookingAlarmManager {
    companion object {
        var attempts = 0
    }

    @Implementation
    fun canScheduleExactAlarms(): Boolean = false

    @Implementation
    @Suppress("UNUSED_PARAMETER")
    fun setAndAllowWhileIdle(type: Int, triggerAtMillis: Long, operation: PendingIntent) {
        attempts++
        throw SecurityException("合成闹钟注册失败")
    }
}
