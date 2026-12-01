package cn.edu.haut.campus

import android.app.Application
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.test.core.app.ActivityScenario
import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.model.CampusCommunityCloudCatalog
import cn.edu.haut.campus.core.reminder.ReminderCoordinator
import cn.edu.haut.campus.core.reminder.focus.FocusCoordinator
import java.io.IOException
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.time.DayOfWeek
import java.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.util.ReflectionHelpers

/**
 * 通过真实 MainActivity 的课表入口端到端验证离线选课沙盘与按档案隔离。
 *
 * 与 DegreeAppNavigationTest 一致，直接基于原生 WindowRecomposer（AndroidUiDispatcher.CurrentThread）
 * 和 ViewRootForTest 语义树驱动，而不使用 createEmptyComposeRule()：Compose 1.7.8 的测试规则默认以
 * UnconfinedTestDispatcher 替换窗口 Recomposer，导致 Dispatchers.Default/IO 回调在工作线程直接重入
 * Compose 收集器与 Snapshot 通知并引发 SnapshotStateObserver 跨线程访问异常；改传 StandardTestDispatcher
 * 又会触发 ApplyingContinuationInterceptor 在 DataStore flowOn(Dispatchers.IO) 上的上下文键校验缺陷。
 */
@OptIn(ExperimentalComposeUiApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, shadows = [OfflineSandboxStartupContent::class])
class CourseSandboxAppNavigationTest {

    @After
    fun closeFixture() {
        try {
            local {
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
    fun timetableEntryRunsOfflineSandboxAndOnlyRestoresDraftInItsProfile() {
        val previousProxy = ProxySelector.getDefault()
        ProxySelector.setDefault(object : ProxySelector() {
            override fun select(uri: URI): List<Proxy> = throw SecurityException("沙盘导航测试禁用网络")
            override fun connectFailed(uri: URI, address: SocketAddress, error: IOException) = Unit
        })
        try {
            val context = RuntimeEnvironment.getApplication()
            val sessions = AccountSessionCoordinator.getInstance(context)
            // 保留真实导航依赖的本地绑定，同时避免运行无关的后台任务。
            sessions.registerLifecycleHook(
                key = "sandbox_navigation_test",
                beforeSwitch = {
                    ReminderCoordinator.deactivateCurrent()
                    FocusCoordinator.deactivateCurrent()
                },
                afterSwitch = { active ->
                    ReminderCoordinator.bind(context, active)
                    FocusCoordinator.bind(context, active)
                }
            )
            val first = local {
                val active = sessions.initialize()
                prepareProfile(active)
                val repository = active.repository
                repository.timetableRepository.addManualCourseWithRule(
                    termId = repository.termRepository.currentTermContext().viewingTermId,
                    name = "离线导航固定课",
                    teacher = null,
                    rawRoom = "",
                    weekday = DayOfWeek.MONDAY,
                    startPeriod = 1,
                    endPeriod = 1,
                    weeks = setOf(1),
                    colorArgb = 0xff454a5a
                )
                active
            }

            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                val ui = SandboxUiDriver(scenario)
                ui.openFromTimetable()
                ui.awaitText("草稿 0 门")
                ui.editText("候选课次", "离线候选课|无效班|3|8|1|1|1")
                ui.clickText("保存本地候选")
                ui.awaitText("第 1 行：星期须在 1 到 7 之间")
                ui.awaitText("已保存 0 个本地候选教学班")
                ui.editText("候选课次", "离线候选课|冲突班|3|1|1|1|1\n离线候选课|可行班甲|3|2|2|2|1\n离线候选课|可行班乙|3|3|2|2|1")
                ui.clickText("保存本地候选")
                ui.awaitText("已保存 3 个本地候选教学班")
                ui.awaitText("冲突班：与已有课表《离线导航固定课》")

                ui.editText("学分下限", "4")
                ui.clickText("求解可行性并生成方案")
                ui.awaitText("当前约束无解")
                ui.awaitText("总学分下限")

                ui.editText("学分下限", "1")
                ui.clickText("求解可行性并生成方案")
                ui.awaitText("求解方案 1")
                ui.awaitText("求解方案 2")
                ui.awaitText("离线候选课 / 可行班甲")
                ui.awaitText("离线候选课 / 可行班乙")
                ui.assertTextCount("离线候选课 / 冲突班 /", expected = 0)

                ui.clickFirstText("保存为本地候选方案")
                ui.awaitText("候选方案 1")
                ui.clickText("导出为草稿")
                ui.awaitText("已导出为本地选课草稿")
                ui.awaitText("草稿 1 门")

                ui.clickText("返回")
                ui.awaitNoText("草稿 1 门")
                ui.clickSandboxEntryFromTimetable()
                ui.awaitText("草稿 1 门")
                ui.awaitText("已保存 3 个本地候选教学班")
                ui.awaitText("候选方案 1")
                ui.assertNodeTextContains("候选课次", "可行班甲")

                local {
                    val other = sessions.createOfflineProfile(first.school, "离线沙盘隔离档案")
                    prepareProfile(sessions.switchProfile(other.id))
                }
                ui.awaitNoText("候选方案 1")
                ui.awaitNoText("草稿 1 门")
                ui.openFromTimetable()
                ui.awaitText("草稿 0 门")
                ui.awaitText("已保存 0 个本地候选教学班")
                ui.assertTextCount("候选方案 1", expected = 0)
            }
        } finally {
            ProxySelector.setDefault(previousProxy)
        }
    }

    private suspend fun prepareProfile(active: ActiveSession) {
        active.repository.campusServicesRepository.setAutoCheckUpdateEnabled(false)
        active.repository.campusServicesRepository.completeOnboarding()
    }

    private class SandboxUiDriver(
        scenario: ActivityScenario<MainActivity>
    ) {
        private val primaryRoot: RootForTest = run {
            var resolved: RootForTest? = null
            scenario.onActivity { activity -> resolved = findViewRootForTest(activity.window.decorView) }
            resolved ?: throw AssertionError("Compose ViewRootForTest 未创建")
        }

        private fun composeRoots(): List<RootForTest> = (
            listOf(primaryRoot) + WindowInspector.getGlobalWindowViews().mapNotNull(::findViewRootForTest)
            ).distinct()

        private fun pump() {
            val looper = Shadows.shadowOf(Looper.getMainLooper())
            repeat(3) {
                looper.idleFor(Duration.ofMillis(16))
                composeRoots().forEach { it.measureAndLayoutForTest() }
                looper.idle()
            }
        }

        private fun mergedNodes(): List<SemanticsNode> {
            pump()
            return composeRoots().flatMap { root ->
                root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true, skipDeactivatedNodes = true)
            }
        }

        private fun nodeTexts(node: SemanticsNode): List<String> = buildList {
            node.config.getOrNull(SemanticsProperties.Text)?.forEach { add(it.text) }
            node.config.getOrNull(SemanticsProperties.EditableText)?.let { add(it.text) }
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.forEach { add(it) }
        }

        private fun matchesText(node: SemanticsNode, label: String, substring: Boolean = true): Boolean =
            nodeTexts(node).any { text -> if (substring) text.contains(label) else text == label }

        private fun isEnabledClickable(node: SemanticsNode): Boolean =
            node.config.getOrNull(SemanticsActions.OnClick)?.action != null &&
                !node.config.contains(SemanticsProperties.Disabled)

        private fun waitUntil(timeoutMillis: Long = 15_000L, description: String, condition: () -> Boolean) {
            val deadline = System.nanoTime() + timeoutMillis * 1_000_000L
            while (System.nanoTime() < deadline) {
                if (condition()) return
                Thread.sleep(10L)
            }
            if (!condition()) {
                val dump = mergedNodes().flatMap(::nodeTexts).distinct().joinToString("\n") { "- $it" }
                throw AssertionError("等待超时（${timeoutMillis}ms）：$description\n当前语义文本：\n$dump")
            }
        }

        fun openFromTimetable() {
            val todayTag = PrimaryBottomTab.TODAY.dockTestTag
            val timetableTag = PrimaryBottomTab.TIMETABLE.dockTestTag
            waitUntil(description = "底部课表 Tab 可点击") {
                mergedNodes().any {
                    it.config.getOrNull(SemanticsProperties.TestTag) == timetableTag && isEnabledClickable(it)
                }
            }
            val todayNode = mergedNodes().single { it.config.getOrNull(SemanticsProperties.TestTag) == todayTag }
            assertTrue("切换前今日 Tab 应处于选中态", todayNode.config.getOrNull(SemanticsProperties.Selected) == true)

            val timetableNode = mergedNodes().single { it.config.getOrNull(SemanticsProperties.TestTag) == timetableTag }
            assertEquals(Role.Tab, timetableNode.config.getOrNull(SemanticsProperties.Role))
            assertFalse("切换前课表 Tab 不应处于选中态", timetableNode.config.getOrNull(SemanticsProperties.Selected) == true)
            assertTrue(
                "课表 Tab 语义点击应被消费",
                timetableNode.config[SemanticsActions.OnClick].action!!.invoke()
            )
            pump()

            waitUntil(description = "课表页出现可点击「选课沙盘」入口") {
                mergedNodes().any { matchesText(it, "选课沙盘") && isEnabledClickable(it) }
            }
            val selectedTimetable = mergedNodes().single { it.config.getOrNull(SemanticsProperties.TestTag) == timetableTag }
            assertTrue("切换后课表 Tab 应处于选中态", selectedTimetable.config.getOrNull(SemanticsProperties.Selected) == true)
            clickSandboxEntryFromTimetable()
        }

        fun clickSandboxEntryFromTimetable() {
            waitUntil(description = "可点击「选课沙盘」入口") {
                mergedNodes().any { matchesText(it, "选课沙盘") && isEnabledClickable(it) }
            }
            val entry = mergedNodes().single { matchesText(it, "选课沙盘") && isEnabledClickable(it) }
            assertTrue("点击「选课沙盘」应被消费", entry.config[SemanticsActions.OnClick].action!!.invoke())
            pump()
        }

        fun editText(label: String, value: String) {
            waitUntil(description = "可编辑输入框「$label」") {
                mergedNodes().any {
                    matchesText(it, label) &&
                        it.config.getOrNull(SemanticsActions.SetText)?.action != null &&
                        !it.config.contains(SemanticsProperties.Disabled)
                }
            }
            val editor = mergedNodes().single {
                matchesText(it, label) &&
                    it.config.getOrNull(SemanticsActions.SetText)?.action != null &&
                    !it.config.contains(SemanticsProperties.Disabled)
            }
            assertTrue(
                "输入框「$label」SetText 应生效",
                editor.config[SemanticsActions.SetText].action!!.invoke(AnnotatedString(value))
            )
            pump()
        }

        fun clickText(label: String) {
            waitUntil(description = "可点击文本「$label」") {
                mergedNodes().any { matchesText(it, label) && isEnabledClickable(it) }
            }
            val target = mergedNodes().single { matchesText(it, label) && isEnabledClickable(it) }
            assertTrue("点击「$label」应被消费", target.config[SemanticsActions.OnClick].action!!.invoke())
            pump()
        }

        fun clickFirstText(label: String) {
            waitUntil(description = "可点击文本「$label」") {
                mergedNodes().any { matchesText(it, label) && isEnabledClickable(it) }
            }
            val target = mergedNodes().first { matchesText(it, label) && isEnabledClickable(it) }
            assertTrue("点击首个「$label」应被消费", target.config[SemanticsActions.OnClick].action!!.invoke())
            pump()
        }

        fun awaitText(label: String, substring: Boolean = true) {
            waitUntil(description = "出现文本「$label」") {
                mergedNodes().any { matchesText(it, label, substring) }
            }
        }

        fun awaitNoText(label: String, substring: Boolean = true) {
            waitUntil(description = "文本「$label」消失") {
                mergedNodes().none { matchesText(it, label, substring) }
            }
        }

        fun assertTextCount(label: String, expected: Int, substring: Boolean = true) {
            val count = mergedNodes().count { matchesText(it, label, substring) }
            assertEquals("文本「$label」匹配节点数不符", expected, count)
        }

        fun assertNodeTextContains(label: String, expectedSubstring: String) {
            val node = mergedNodes().single { matchesText(it, label) }
            val texts = nodeTexts(node)
            assertTrue(
                "节点「$label」应包含「$expectedSubstring」，实际：$texts",
                texts.any { it.contains(expectedSubstring) }
            )
        }

        private fun findViewRootForTest(view: View): ViewRootForTest? {
            if (view is ViewRootForTest) return view
            if (view is ViewGroup) {
                for (index in 0 until view.childCount) {
                    findViewRootForTest(view.getChildAt(index))?.let { return it }
                }
            }
            return null
        }
    }

    private fun <T> local(block: suspend () -> T): T {
        val scope = CoroutineScope(Dispatchers.IO)
        val result = scope.async { block() }
        try {
            val looper = Shadows.shadowOf(Looper.getMainLooper())
            val deadline = System.nanoTime() + 30_000_000_000L
            while (!result.isCompleted && System.nanoTime() < deadline) {
                looper.idle()
                Thread.sleep(10)
            }
            check(result.isCompleted) { "本地档案准备超时" }
            return runBlocking { result.await() }
        } finally {
            scope.cancel()
        }
    }
}

/** 主界面无条件刷新公共目录，由测试替换该读取，沙盘数据仍走原本的账号库。 */
@Implements(CampusCloudOidcHelper::class)
class OfflineSandboxStartupContent {
    @Implementation
    @Suppress("UNUSED_PARAMETER")
    fun fetchPublicCampusContent(schoolId: String, cloudBaseUrl: String): Pair<CampusCommunityCloudCatalog, String>? = null
}
