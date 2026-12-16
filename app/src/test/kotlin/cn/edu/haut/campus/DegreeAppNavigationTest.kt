package cn.edu.haut.campus

import android.app.Application
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.work.Configuration
import androidx.work.WorkManager
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.currentAccountDatabase
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.degree.DegreeRuntimeFactory
import cn.edu.haut.campus.core.model.AttemptType
import cn.edu.haut.campus.core.model.CourseSource
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.GradeAttempt
import cn.edu.haut.campus.core.model.NetworkProxyConfig
import cn.edu.haut.campus.core.plan.OverrideAction
import cn.edu.haut.campus.core.reminder.ReminderCoordinator
import cn.edu.haut.campus.core.reminder.focus.FocusCoordinator
import java.math.BigDecimal
import java.time.Instant
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/** 通过生产 Activity 的学业入口读写两个合成身份的磁盘库。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = DegreeNavigationTestApplication::class, qualifiers = "w393dp-h851dp-xhdpi")
class DegreeAppNavigationTest {
    @After
    fun closeFixture() {
        try {
            sessionTask {
                try {
                    FocusCoordinator.deactivateCurrent()
                } finally {
                    ReminderCoordinator.deactivateCurrent()
                }
            }
        } finally {
            ReflectionHelpers.setStaticField(AccountSessionCoordinator::class.java, "instance", null)
        }
    }

    @Test
    fun degreeAndGradesBothOpenSandboxWithTheActivePlanGap() {
        val sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        sessionTask {
            prepare(sessions.initialize(), listOf(grade("host-math", "MATH1", "高等数学A", "5")))
        }
        ComposeSemanticsHarness.launchMainActivity().use { app ->
            // 切换动画期间两个页面都有返回按钮，等离场页退出后再点下一次。
            fun awaitExit(label: String) {
                repeat(30) { if (!app.hasText(label)) return }
                app.requireNoText(label)
            }
            app.openDegreeFromGrades()
            app.importPlan(planJson)
            app.requireText("已修 5 / 11 学分，剩余缺口 6", timeoutMs = 10_000)
            app.scrollToText("带入选课沙盘")
            app.clickExact("带入选课沙盘")
            awaitExit("带入选课沙盘")
            app.requireText("从毕业缺口选课", timeoutMs = 10_000)
            app.requireText("2023.1 · 认定 5 / 11 学分，还差 6")
            app.clickExact("返回")
            awaitExit("从毕业缺口选课")
            app.requireText("已修 5 / 11 学分，剩余缺口 6", timeoutMs = 10_000)
            app.clickExact("返回")

            app.requireText("导出CSV", timeoutMs = 10_000)
            app.scrollToText("选课草稿")
            app.clickText("选课草稿")
            app.scrollToText("打开候选目录与选课草稿")
            app.clickExact("打开候选目录与选课草稿")
            awaitExit("打开候选目录与选课草稿")
            app.requireText("从毕业缺口选课", timeoutMs = 10_000)
            app.requireText("2023.1 · 认定 5 / 11 学分，还差 6")
            app.clickExact("返回")
            app.requireText("导出CSV", timeoutMs = 10_000)
        }
    }

    @Test
    fun gradesOpenPersistedDegreeAuditAndDiscardDepartedSession() {
        val sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        val (firstId, secondId) = sessionTask {
            val first = sessions.initialize()
            prepare(first, listOf(grade("host-math", "MATH1", "高等数学A", "5"), grade("host-art", "ART101", "艺术鉴赏", "2")))
            val second = sessions.createOfflineProfile(first.school, "合成身份乙")
            prepare(sessions.switchProfile(second.id), listOf(grade("host-second", "MUSIC2", "合成身份乙课程", "1")))
            sessions.switchProfile(first.profileId)
            first.profileId to second.id
        }
        ComposeSemanticsHarness.launchMainActivity().use { app ->
            app.openDegreeFromGrades()
            app.requireText("还没有培养方案")
            app.importPlan(planJson)
            app.requireText("个人规划参考")
            app.requireText("已修 5 / 11 学分，剩余缺口 6", timeoutMs = 10_000)
            app.clickExact("确认方案适用于本人")
            app.requireText("本地推导")
            app.scrollToText("学科基础 ·")
            app.clickText("查看依据")
            app.scrollToText("成绩 host-math")
            app.requireText("高等数学A 入账 5 学分")
            app.scrollToText("艺术鉴赏")
            app.clickExact("人工认定")
            app.clickExact("开放选修")
            app.enterText("合成课程可计入开放选修")
            app.clickExact("记录认定")
            app.requireText("人工认定已记录并写入变更历史")
            app.scrollToText("已修 7 / 11 学分，剩余缺口 4", forward = false)
            app.scrollToText("当前处理：开放选修；依据：合成课程可计入开放选修")
            app.clickExact("撤销认定")
            app.requireText("已撤销人工认定")
            app.scrollToText("已修 5 / 11 学分，剩余缺口 6", forward = false)

            app.clickExact("返回")
            app.requireText("导出CSV")
            app.clickExact("毕业进度")
            app.requireText("已修 5 / 11 学分")
            app.previewPlan(planJson.replace("degree-host-fixture", "degree-expired-fixture"))
            val staleSubmit = app.captureClick("确认导入")

            val second = sessionTask { sessions.switchProfile(secondId) }
            app.openDegreeFromGrades()
            app.requireText("还没有培养方案", timeoutMs = 10_000)
            staleSubmit()
            app.importPlan(planJson)
            app.requireText("已修 0 / 11 学分，剩余缺口 11", timeoutMs = 10_000)
            app.scrollToText("合成身份乙课程")
            app.requireNoText("艺术鉴赏")
            assertStoredAudit(second, expectedOverrideActions = emptySet())

            val first = sessionTask { sessions.switchProfile(firstId) }
            app.openDegreeFromGrades()
            app.requireText("已修 5 / 11 学分，剩余缺口 6", timeoutMs = 10_000)
            app.scrollToText("艺术鉴赏")
            app.requireNoText("合成身份乙课程")
            assertStoredAudit(first, setOf(OverrideAction.ASSIGN, OverrideAction.RETRACT))
        }
    }

    private fun ComposeSemanticsHarness.openDegreeFromGrades() {
        requireTestTag(PrimaryBottomTab.GRADES.dockTestTag, timeoutMs = 10_000)
        clickTestTag(PrimaryBottomTab.GRADES.dockTestTag)
        requireText("毕业进度", timeoutMs = 10_000)
        requireText("同步成绩", timeoutMs = 10_000)
        requireText("导出CSV", timeoutMs = 10_000)
        clickExact("毕业进度")
        requireText("导入方案", timeoutMs = 10_000)
    }

    private fun ComposeSemanticsHarness.importPlan(json: String) {
        previewPlan(json)
        clickExact("确认导入")
    }

    private fun ComposeSemanticsHarness.previewPlan(json: String) {
        clickExact("导入方案")
        val label = "粘贴或修改表格，也可粘贴旧版方案"
        requireText(label)
        // 向导同时有专业、年份、版本和表格输入框。只在对应标签的语义子树内定位。
        fun containsLabel(node: SemanticsNode): Boolean =
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == label } == true ||
                node.children.any(::containsLabel)
        val editor = nodes().single {
            it.config.getOrNull(SemanticsActions.SetText)?.action != null &&
                !it.config.contains(SemanticsProperties.Disabled) && containsLabel(it)
        }
        assertTrue("向导应接收合成方案", editor.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(json)))
        pump()
        clickExact("预览核对")
        requireText("核对后再保存 · 合成培养方案 · 2023.1")
        requireText("学科基础 · 必修 · 需 9 学分")
        requireText("开放选修 · 通识 · 需 2 学分")
        requireText("确认导入")
    }

    private suspend fun prepare(session: ActiveSession, grades: List<GradeAttempt>) {
        val repo = session.repository
        // 宿主已有的启动刷新仅指向本机，测试不配置学校凭据或云身份。
        repo.campusServicesRepository.updateNetworkProxyConfig(NetworkProxyConfig(customCloudApiBaseUrl = "https://localhost:1"))
        repo.campusServicesRepository.setAutoCheckUpdateEnabled(false)
        repo.gradesRepository.saveImportedGrades(grades)
    }

    private fun assertStoredAudit(session: ActiveSession, expectedOverrideActions: Set<OverrideAction>) = sessionTask {
        val campus = session.repository
        val database = campus.currentAccountDatabase
        val scope = campus.currentAccountScope
        val degree = DegreeRuntimeFactory.create(database, scope)
        try {
            assertEquals("degree-host-fixture", degree.listImports().single().planId)
            val overrides = degree.listOverrides()
            assertEquals(expectedOverrideActions, overrides.map { it.action }.toSet())
            assertEquals(expectedOverrideActions.size, overrides.size)
            for (override in overrides) {
                assertEquals(scope, override.attemptRef.scope)
                assertEquals("host-art", override.attemptRef.id)
                val journal = database.vaultDao().observeJournalForEntity(EntityType.AUDIT_OVERRIDE.name, override.id).first()
                assertTrue(journal.isNotEmpty())
            }
        } finally {
            degree.close()
        }
    }

    private fun <T> sessionTask(block: suspend () -> T): T {
        val worker = CompletableFuture.supplyAsync { runBlocking { withTimeout(15_000) { block() } } }
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(16)
        while (!worker.isDone && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        return worker.get(100, TimeUnit.MILLISECONDS)
    }

    private fun grade(id: String, code: String, name: String, credits: String) = GradeAttempt(
        id = id,
        termId = "2024-2025-1",
        academicYear = "2024-2025",
        termNumber = 1,
        courseKey = code,
        name = name,
        credits = BigDecimal(credits),
        rawGrade = "80",
        numericScore = BigDecimal("80"),
        gradePoint = BigDecimal("3.0"),
        attemptType = AttemptType.NORMAL,
        passed = true,
        source = CourseSource.MANUAL,
        syncedAt = Instant.parse("2026-01-01T00:00:00Z")
    )

    private val planJson = """
        {
          "format": "univ-training-plan/v1",
          "planId": "degree-host-fixture",
          "title": "合成培养方案",
          "version": "2023.1",
          "applicableGradeYears": [1, 2, 3, 4],
          "groups": [
            {
              "id": "basic", "title": "学科基础", "kind": "required", "requiredCredits": 9,
              "courses": [{"code": "MATH1", "name": "高等数学A"}]
            },
            {
              "id": "open", "title": "开放选修", "kind": "general", "requiredCredits": 2,
              "courses": []
            }
          ]
        }
    """.trimIndent()
}

class DegreeNavigationTestApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        if (!WorkManager.isInitialized()) {
            WorkManager.initialize(this, Configuration.Builder().build())
        }
        // 与 CloudCallbackTestApplication 一致：不依赖同沙箱前序测试残留的协调器实例与挂钩。
        ReflectionHelpers.setStaticField(AccountSessionCoordinator::class.java, "instance", null)
        AccountSessionCoordinator.getInstance(this).registerLifecycleHook(
            key = "degree_navigation_fixture",
            beforeSwitch = {
                FocusCoordinator.deactivateCurrent()
                ReminderCoordinator.deactivateCurrent()
            },
            afterSwitch = { active ->
                FocusCoordinator.bind(this, active)
                ReminderCoordinator.bind(this, active)
            }
        )
    }
}
