package cn.edu.haut.campus.core.automation.android

import android.app.Application
import android.app.NotificationManager
import cn.edu.haut.campus.core.automation.ActionOutcomeStatus
import cn.edu.haut.campus.core.automation.AutomationKeys
import cn.edu.haut.campus.core.automation.AutomationRule
import cn.edu.haut.campus.core.automation.AutomationRunLink
import cn.edu.haut.campus.core.automation.BuiltinAutomationTemplates
import cn.edu.haut.campus.core.automation.BuiltinAutomationTypes
import cn.edu.haut.campus.core.automation.HomeRefreshActionPort
import cn.edu.haut.campus.core.automation.RunStatus
import cn.edu.haut.campus.core.automation.WeatherHttpResponse
import cn.edu.haut.campus.core.automation.WeatherHttpTransport
import cn.edu.haut.campus.core.campusservices.OnlineUtilityDevice
import cn.edu.haut.campus.core.campusservices.UtilityMeterCategory
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.CourseEntity
import cn.edu.haut.campus.core.database.CourseScheduleRuleEntity
import cn.edu.haut.campus.core.database.ImportAuditEntity
import cn.edu.haut.campus.core.database.OccurrenceOverrideEntity
import cn.edu.haut.campus.core.database.TermEntity
import cn.edu.haut.campus.core.database.UtilityOnlineRoomEntity
import cn.edu.haut.campus.core.database.automationDatabase
import cn.edu.haut.campus.core.database.automationScope
import cn.edu.haut.campus.core.database.encodeOnlineDevicesJson
import cn.edu.haut.campus.core.events.DomainEvent
import cn.edu.haut.campus.core.events.DomainEventCodecRegistry
import cn.edu.haut.campus.core.model.ChangeKind
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.FieldChange
import cn.edu.haut.campus.core.model.FieldChangeKind
import cn.edu.haut.campus.core.model.FieldDiff
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.vault.RoomEventOutbox
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 使用隔离的应用账号、Room、正式时间线和通知适配器。只替换时钟、外部天气传输和宿主刷新回调。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class AutomationRuntimeEntryTest {
    private class WakeClock(var value: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = Clock.fixed(value, zone)
        override fun instant(): Instant = value
    }

    @Test
    fun committedDataDrivesFourTemplatesAcrossDuplicateWakePauseAndRestore() = runBlocking(Dispatchers.IO) {
        val context: Application = RuntimeEnvironment.getApplication()
        val session = AccountSessionCoordinator.getInstance(context).initialize()
        val database = session.repository.automationDatabase
        val scope = session.repository.automationScope
        val dao = database.campusDao()
        val clock = WakeClock(Instant.parse("2026-03-01T22:55:00Z"))
        val term = "automation-term"
        dao.upsertTerms(listOf(TermEntity(term, "2025-2026", 2, "2026-03-02", 1, 16, "automation-times", true)))
        dao.setCurrentTerm(term)
        dao.insertImportAudit(ImportAuditEntity("audit", term, "MANUAL", clock.millis(), 1, 0, "导入成功"))
        dao.upsertCourse(CourseEntity("course-1", null, "自动化回归课", null, 0xFF053968, null, "MANUAL", true, null))
        val course = CourseScheduleRuleEntity(
            "schedule-1", "course-1", term, 1, 1, 2, "1,2", "教学楼", "b_ss_gate_east", "08:00", "09:30", true
        )
        dao.upsertRules(listOf(course))
        var requests = 0
        val transport = object : WeatherHttpTransport {
            override suspend fun get(url: String, userAgent: String): WeatherHttpResponse {
                requests++
                return WeatherHttpResponse(
                    200,
                    """{"properties":{"meta":{"updated_at":"2026-03-01T23:00:00Z"},"timeseries":[{"time":"2026-03-01T23:00:00Z","data":{"next_1_hours":{"details":{"precipitation_amount":1.2}}}}]}}"""
                )
            }
        }
        val refresh = object : HomeRefreshActionPort {
            override suspend fun refresh(scope: SchoolAccountScope, reason: String): Boolean =
                error("四个默认模板都不应请求宿主额外同步")
        }
        fun runtime() = AutomationRuntime(context, session, refresh, clock, transport)
        fun template(id: String) = BuiltinAutomationTemplates.byId(id)!!.instantiate(scope).copy(enabled = true)
        val commute = template(BuiltinAutomationTemplates.TEMPLATE_CROSS_CAMPUS_COMMUTE)
            .withInput(BuiltinAutomationTypes.CONDITION_COMMUTE_TIME, "travelMinutes", JsonValue.Num("35"))
        val rain = template(BuiltinAutomationTemplates.TEMPLATE_EARLY_RAIN_UMBRELLA)
        val low = template(BuiltinAutomationTemplates.TEMPLATE_FRIDAY_UTILITY_LOW_BALANCE)
        val cancel = template(BuiltinAutomationTemplates.TEMPLATE_COURSE_CANCELLED_STUDY)
        var active = runtime()
        suspend fun assertSingleDelivery(rule: AutomationRule) {
            active.processWake("repeat")
            val run = active.engine.runs(rule.id).first().single()
            assertEquals(run.statusReason, RunStatus.EXECUTED, run.status)
            val notification = run.outcomes.single { it.actionType == BuiltinAutomationTypes.ACTION_LOCAL_NOTIFICATION }
            assertEquals(ActionOutcomeStatus.SUCCESS, notification.status)
            val link = AutomationRunLink(AutomationKeys.sha256Hex(rule.id), run.runId, clock.instant().plusSeconds(60))
            assertEquals(run, active.notificationRun(link))
            assertNull(active.notificationRun(link.copy(ruleDigest = "other")))
        }
        try {
            dao.upsertRules(listOf(course.copy(buildingId = null)))
            assertEquals(RunStatus.CONDITIONS_NOT_MET, active.dryRun(commute).status)
            val sameCampusBuilding = session.repository.timetableRepository.buildingsFlow.first()
                .first { it.campusId == "lianhuajie" || it.campusId == "haut-lianhuajie" }
            dao.upsertRules(listOf(course.copy(buildingId = sameCampusBuilding.id)))
            val sameCampus = active.dryRun(commute)
            assertEquals(RunStatus.CONDITIONS_NOT_MET, sameCampus.status)
            assertTrue(sameCampus.evaluations.any { it.reason?.contains("同一校区") == true })
            dao.upsertRules(listOf(course))
            assertEquals(RunStatus.WOULD_EXECUTE, active.dryRun(commute).status)
            active.upsertRule(commute)
            active.upsertRule(low)
            active.upsertRule(cancel)
            assertEquals(RunStatus.CONDITIONS_NOT_MET, active.dryRun(rain).status)
            assertEquals(0, requests)
            active.upsertRule(rain.withInput(
                BuiltinAutomationTypes.CONDITION_WEATHER_PRECIPITATION, "termsAccepted", JsonValue.Bool(true)
            ))
            clock.value = Instant.parse("2026-03-01T23:01:00Z")
            active.processWake("alarm")
            assertSingleDelivery(commute)
            val manager = checkNotNull(context.getSystemService(NotificationManager::class.java))
            val notice = manager.activeNotifications.single { it.tag?.startsWith("automation/") == true }
            assertTrue(notice.notification.extras.getCharSequence("android.text").toString().contains("35"))
            active.setRuleEnabled(commute.id, false)
            assertTrue(manager.activeNotifications.none { it.tag == notice.tag })
            active.close()
            active = runtime()
            active.processWake("restore")
            assertFalse(active.observeRules().first().single { it.id == commute.id }.enabled)
            active.setRuleEnabled(commute.id, true)
            clock.value = Instant.parse("2026-03-01T23:21:00Z")
            active.processWake("alarm")
            assertSingleDelivery(rain)
            assertEquals(1, requests)

            dao.upsertOccurrenceOverrides(listOf(OccurrenceOverrideEntity(
                id = "cancel-1", termId = term, courseRuleId = course.id, courseId = course.courseId,
                dateIso = "2026-03-02", startPeriod = 1, endPeriod = 2, startAtIso = null, endAtIso = null,
                room = null, buildingId = null, canceled = true, reason = "单次停课", moveId = null, moveRole = null
            )))
            val event = DomainEvent.CourseChanged(
                eventId = "cancel-event", scope = scope, occurredAt = clock.instant(),
                courseRef = EntityRef(EntityType.COURSE, course.courseId, scope), change = ChangeKind.UPDATED,
                diff = FieldDiff(listOf(FieldChange(
                    path = "/occurrenceOverrides/byId/cancel-1/canceled", kind = FieldChangeKind.ADDED,
                    before = null, after = JsonValue.Bool(true)
                )))
            )
            val outbox = RoomEventOutbox(database)
            try {
                outbox.append(DomainEventCodecRegistry.DEFAULT.encode(event))
                assertEquals(RunStatus.WOULD_EXECUTE, active.dryRun(cancel).status)
                assertFalse(outbox.isAcked(AutomationRuntime.CONSUMER_GROUP, event.eventId))
                active.processWake("event")
                assertSingleDelivery(cancel)
                assertTrue(outbox.isAcked(AutomationRuntime.CONSUMER_GROUP, event.eventId))
                assertEquals(1, active.engine.runs(cancel.id).first().single().outcomes.size)
                active.setRuleEnabled(cancel.id, false)
                val paused = event.copy(eventId = "during-pause", occurredAt = clock.instant().plusSeconds(1))
                outbox.append(DomainEventCodecRegistry.DEFAULT.encode(paused))
                clock.value = clock.value.plusSeconds(120)
                active.setRuleEnabled(cancel.id, true)
                active.processWake("resume")
                assertTrue(outbox.isAcked(AutomationRuntime.CONSUMER_GROUP, paused.eventId))
                assertEquals(1, active.engine.runs(cancel.id).first().size)
            } finally {
                outbox.close()
            }

            clock.value = Instant.parse("2026-03-06T09:31:00Z")
            val device = OnlineUtilityDevice(
                name = "电表", category = UtilityMeterCategory.ELECTRICITY, balanceRaw = "12.50 度",
                todayUseRaw = "0.5", totalBoughtRaw = "20", statusRaw = "正常"
            )
            database.utilityAndFocusDao().upsertOnlineRooms(listOf(UtilityOnlineRoomEntity(
                roomId = "room", roomName = "回归宿舍", campusCode = "haut-lianhuajie",
                devicesJson = encodeOnlineDevicesJson(listOf(device)), updatedAtEpochMs = clock.millis(), failed = false
            )))
            active.processWake("restore")
            assertSingleDelivery(low)
            clock.value = Instant.parse("2026-03-09T01:00:00Z")
            active.processWake("restore")
            assertEquals(1, active.engine.runs(commute.id).first().size)
            assertEquals(1, requests)
            active.deleteRule(low.id)
            assertTrue(active.engine.runs(low.id).first().isEmpty())
        } finally {
            active.close()
        }
    }

    private fun AutomationRule.withInput(type: String, field: String, value: JsonValue) =
        copy(conditions = conditions.map { spec ->
            if (spec.type != type) spec else spec.copy(config = JsonValue.Obj(spec.config.fields + (field to value)))
        })
}
