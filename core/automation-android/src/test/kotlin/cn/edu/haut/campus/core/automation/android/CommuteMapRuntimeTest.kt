package cn.edu.haut.campus.core.automation.android

import android.app.Application
import android.app.NotificationManager
import cn.edu.haut.campus.core.automation.ActionOutcomeStatus
import cn.edu.haut.campus.core.automation.BuiltinAutomationTemplates
import cn.edu.haut.campus.core.automation.BuiltinAutomationTypes
import cn.edu.haut.campus.core.automation.RunStatus
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.CourseEntity
import cn.edu.haut.campus.core.database.CourseScheduleRuleEntity
import cn.edu.haut.campus.core.database.ImportAuditEntity
import cn.edu.haut.campus.core.database.TermEntity
import cn.edu.haut.campus.core.database.automationDatabase
import cn.edu.haut.campus.core.database.automationScope
import cn.edu.haut.campus.core.model.json.JsonValue
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/** 实际课表、楼宇目录、闹钟唤醒入口和系统通知贯通。仅替换时钟，不提供路线或通勤时长桩。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class CommuteMapRuntimeTest {
    // 同一 SDK 的测试会复用类加载器。协调器持有上个应用的会话与数据库，不能沿用其模板运行记录。
    @Before
    @After
    fun detachApplicationSession() {
        ReflectionHelpers.setStaticField(AccountSessionCoordinator::class.java, "instance", null)
    }

    private class WakeClock(var value: Instant) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = Clock.fixed(value, zone)
        override fun instant(): Instant = value
    }

    @Test
    fun realBuildingAndConfiguredDurationTriggerExactlyOnceAcrossRepeatedWakes() = runBlocking(Dispatchers.IO) {
        val context: Application = RuntimeEnvironment.getApplication()
        val session = AccountSessionCoordinator.getInstance(context).initialize()
        val database = session.repository.automationDatabase
        val scope = session.repository.automationScope
        val dao = database.campusDao()
        val clock = WakeClock(Instant.parse("2026-03-01T22:55:00Z"))
        val term = "map-commute-term"
        dao.upsertTerms(listOf(TermEntity(term, "2025-2026", 2, "2026-03-02", 1, 16, "automation-times", true)))
        dao.setCurrentTerm(term)
        dao.insertImportAudit(ImportAuditEntity("map-commute-audit", term, "MANUAL", clock.millis(), 1, 0, "导入成功"))
        dao.upsertCourse(CourseEntity("map-commute-course", null, "通勤回归课", null, 0xFF053968, null, "MANUAL", true, null))
        val course = CourseScheduleRuleEntity(
            "map-commute-schedule", "map-commute-course", term, 1, 1, 2, "1,2", "教学楼", "b_ss_gate_east", "08:00", "09:30", true
        )
        val runtime = AutomationRuntime(context, session, null, clock)
        val template = requireNotNull(BuiltinAutomationTemplates.byId(BuiltinAutomationTemplates.TEMPLATE_CROSS_CAMPUS_COMMUTE))
        val initial = template.instantiate(scope).copy(enabled = true)
        val rule = initial.copy(conditions = initial.conditions.map { spec ->
            // 22:55 导入，23:05 失效。23:01 唤醒时可通知的窗口只剩 4 分钟，距上课仍有 59 分钟。
            val input = when (spec.type) {
                BuiltinAutomationTypes.CONDITION_COMMUTE_TIME -> "travelMinutes" to JsonValue.Num("35")
                BuiltinAutomationTypes.CONDITION_DATA_FRESHNESS -> "maxAgeSeconds" to JsonValue.Num("600")
                else -> return@map spec
            }
            spec.copy(config = JsonValue.Obj(spec.config.fields + input))
        })
        try {
            assertTrue("初始档案不应带入其他用例的运行记录", runtime.engine.runs(rule.id).first().isEmpty())
            val catalog = session.repository.timetableRepository.buildingsFlow.first()
            val same = catalog.first { it.campusId == "lianhuajie" || it.campusId == "haut-lianhuajie" }
            for (id in listOf(null, "unknown-building", same.id)) {
                dao.upsertRules(listOf(course.copy(buildingId = id)))
                assertEquals(RunStatus.CONDITIONS_NOT_MET, runtime.dryRun(rule).status)
            }
            dao.upsertRules(listOf(course))
            assertEquals(RunStatus.CONDITIONS_NOT_MET, runtime.dryRun(initial).status)
            assertEquals(RunStatus.WOULD_EXECUTE, runtime.dryRun(rule).status)

            runtime.upsertRule(rule)
            assertTrue(runtime.engine.runs(rule.id).first().isEmpty())
            clock.value = Instant.parse("2026-03-01T23:01:00Z")
            val manager = checkNotNull(context.getSystemService(NotificationManager::class.java))
            fun commuteNotifications() = manager.activeNotifications.filter {
                it.notification.extras.getCharSequence("android.title")?.toString() == "跨校区通勤提醒"
            }
            assertTrue(commuteNotifications().isEmpty())
            runtime.processWake("alarm")
            val first = runtime.engine.runs(rule.id).first().single()
            assertEquals(first.statusReason, RunStatus.EXECUTED, first.status)
            assertEquals(ActionOutcomeStatus.SUCCESS, first.outcomes.single().status)
            val firstNotice = commuteNotifications().single()

            runtime.processWake("repeat")
            val result = runtime.engine.runs(rule.id).first().single()
            assertEquals(first.runId, result.runId)
            assertEquals(first.triggerInstanceKey, result.triggerInstanceKey)
            assertEquals(result.statusReason, RunStatus.EXECUTED, result.status)
            assertTrue(result.evaluations.flatMap { it.evidence }.any {
                it.source == "commute-estimate" && "35 分钟" in it.detail
            })
            assertEquals(BuiltinAutomationTypes.ACTION_LOCAL_NOTIFICATION, result.outcomes.single().actionType)
            assertEquals(ActionOutcomeStatus.SUCCESS, result.outcomes.single().status)
            val notice = commuteNotifications().single()
            assertEquals(firstNotice.key, notice.key)
            val text = notice.notification.extras.getCharSequence("android.text").toString()
            assertTrue("距上课约 59 分钟" in text)
            assertTrue("跨校单程约 35 分钟" in text)
            assertTrue("24 分钟内出发" in text)
            clock.value = Instant.parse("2026-03-01T23:05:00Z")
            assertEquals(RunStatus.CONDITIONS_NOT_MET, runtime.dryRun(rule).status)
        } finally {
            runtime.close()
        }
    }
}
