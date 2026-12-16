package cn.edu.haut.campus

import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.work.Configuration
import androidx.work.WorkManager
import cn.edu.haut.campus.core.automation.ActionSpec
import cn.edu.haut.campus.core.automation.AutomationRule
import cn.edu.haut.campus.core.automation.BuiltinAutomationTypes
import cn.edu.haut.campus.core.automation.DomainEventTriggerSupport
import cn.edu.haut.campus.core.automation.RunStatus
import cn.edu.haut.campus.core.automation.TriggerSpec
import cn.edu.haut.campus.core.automation.android.AutomationRuntime
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.events.DomainEvent
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.reminder.AccountBackgroundScope
import cn.edu.haut.campus.core.reminder.ReminderCoordinator
import cn.edu.haut.campus.core.reminder.focus.FocusCoordinator
import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/** 从实际投递的 PendingIntent 进入宿主。只使用本地合成档案，屏蔽启动时的公共目录请求。 */
@OptIn(ExperimentalComposeUiApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], application = Application::class, shadows = [OfflineSandboxStartupContent::class])
class AutomationReminderEntryTest {
    @Test
    fun clickOpensExactRunOnColdLaunchAndWhileAlreadyShowingAnotherRun() {
        val app: Application = RuntimeEnvironment.getApplication()
        if (!WorkManager.isInitialized()) WorkManager.initialize(app, Configuration.Builder().build())
        ReflectionHelpers.setStaticField(AccountSessionCoordinator::class.java, "instance", null)
        val sessions = AccountSessionCoordinator.getInstance(app)
        try {
            val runtime = background {
                val active = sessions.initialize()
                active.repository.campusServicesRepository.setAutoCheckUpdateEnabled(false)
                ReminderCoordinator.bind(app, active)
                FocusCoordinator.bind(app, active)
                AutomationRuntime.bind(app, active)
            }
            fun post(id: String): Pair<Intent, String> = background {
                val rule = AutomationRule(
                    id = id, scope = runtime.scope, name = "本地通知回归", enabled = true,
                    trigger = TriggerSpec.OnEvent("exam.published"),
                    conditions = emptyList(),
                    actions = listOf(ActionSpec(
                        BuiltinAutomationTypes.ACTION_LOCAL_NOTIFICATION,
                        JsonValue.Obj(mapOf("title" to JsonValue.Str(id), "body" to JsonValue.Str("查看本次运行")))
                    ))
                )
                runtime.upsertRule(rule)
                // 规则生效后再产生同档案的考试发布事件，按正式事件键触发并核对落库记录。
                val event = DomainEvent.ExamPublished(
                    eventId = "exam-published-$id",
                    scope = runtime.scope,
                    occurredAt = Instant.now().truncatedTo(ChronoUnit.MILLIS),
                    examRef = EntityRef(EntityType.EXAM, "exam-$id", runtime.scope)
                )
                val trigger = DomainEventTriggerSupport.triggerInstance(rule.id, event)
                runtime.engine.executeTrigger(trigger)
                val run = runtime.engine.runs(id).first().single()
                assertEquals(RunStatus.EXECUTED, run.status)
                assertEquals(trigger.triggerInstanceKey, run.triggerInstanceKey)
                assertEquals(event.occurredAt, run.firedAt)
                val manager = checkNotNull(app.getSystemService(NotificationManager::class.java))
                val notice = manager.activeNotifications.single { it.notification.extras.getString("android.title") == id }
                Intent(shadowOf(checkNotNull(notice.notification.contentIntent)).savedIntent) to run.runId
            }
            val (cold, first) = post("first")
            val (warm, second) = post("second")
            val controller = Robolectric.buildActivity(MainActivity::class.java, cold).setup()
            try {
                awaitRun(controller.get(), first)
                controller.newIntent(Intent(warm).putExtra(AccountBackgroundScope.EXTRA_EPOCH, -1L))
                assertFalse(tags(controller.get()).contains("automation_run_card_$second"))
                controller.newIntent(warm)
                awaitRun(controller.get(), second)
                assertFalse(tags(controller.get()).contains("automation_run_card_$first"))
            } finally {
                controller.pause().stop().destroy()
            }
        } finally {
            try {
                background {
                    AutomationRuntime.deactivateCurrent(app)
                    FocusCoordinator.deactivateCurrent()
                    ReminderCoordinator.deactivateCurrent()
                }
            } finally {
                ReflectionHelpers.setStaticField(AccountSessionCoordinator::class.java, "instance", null)
            }
        }
    }

    private fun awaitRun(activity: MainActivity, id: String) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (System.nanoTime() < deadline) {
            if ("automation_run_card_$id" in tags(activity)) return
            Thread.sleep(20)
        }
        throw AssertionError("通知没有打开对应运行记录")
    }

    private fun tags(activity: MainActivity): List<String> {
        fun root(view: View): ViewRootForTest? {
            if (view is ViewRootForTest) return view
            if (view is ViewGroup) for (i in 0 until view.childCount) {
                root(view.getChildAt(i))?.let { return it }
            }
            return null
        }
        repeat(3) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)) }
        val layout = root(activity.window.decorView) ?: return emptyList()
        layout.measureAndLayoutForTest()
        return layout.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false, skipDeactivatedNodes = true)
            .mapNotNull { node ->
                if (node.config.contains(SemanticsProperties.TestTag)) node.config[SemanticsProperties.TestTag] else null
            }
    }

    private fun <T> background(block: suspend () -> T): T {
        val worker = CompletableFuture.supplyAsync { runBlocking { withTimeout(15_000) { block() } } }
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(16)
        while (!worker.isDone && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        return worker.get(100, TimeUnit.MILLISECONDS)
    }
}
