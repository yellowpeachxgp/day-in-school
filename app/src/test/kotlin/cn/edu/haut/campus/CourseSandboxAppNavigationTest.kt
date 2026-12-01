package cn.edu.haut.campus

import android.app.Application
import android.os.Looper
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextReplacement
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = Application::class, shadows = [OfflineSandboxStartupContent::class])
class CourseSandboxAppNavigationTest {
    @get:Rule
    val compose = createEmptyComposeRule()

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

            ActivityScenario.launch(MainActivity::class.java).use {
                openFromTimetable()
                awaitText("草稿 0 门")
                editText("候选课次", "离线候选课|无效班|3|8|1|1|1")
                clickText("保存本地候选")
                awaitText("第 1 行：星期须在 1 到 7 之间")
                awaitText("已保存 0 个本地候选教学班")
                editText("候选课次", "离线候选课|冲突班|3|1|1|1|1\n离线候选课|可行班甲|3|2|2|2|1\n离线候选课|可行班乙|3|3|2|2|1")
                clickText("保存本地候选")
                awaitText("已保存 3 个本地候选教学班")
                awaitText("冲突班：与已有课表《离线导航固定课》")

                editText("学分下限", "4")
                clickText("求解可行性并生成方案")
                awaitText("当前约束无解")
                awaitText("总学分下限")

                editText("学分下限", "1")
                clickText("求解可行性并生成方案")
                awaitText("求解方案 1")
                awaitText("求解方案 2")
                awaitText("离线候选课 / 可行班甲")
                awaitText("离线候选课 / 可行班乙")
                compose.onAllNodesWithText("离线候选课 / 冲突班 /", substring = true).assertCountEquals(0)

                val saveButtons = compose.onAllNodesWithText("保存为本地候选方案")
                saveButtons[0].performScrollTo().performClick()
                awaitText("候选方案 1")
                clickText("导出为草稿")
                awaitText("已导出为本地选课草稿")
                awaitText("草稿 1 门")

                compose.onNodeWithText("返回").performClick()
                awaitNoText("草稿 1 门")
                clickSandboxEntryFromTimetable()
                awaitText("草稿 1 门")
                awaitText("已保存 3 个本地候选教学班")
                awaitText("候选方案 1")
                compose.onNodeWithText("候选课次").assertTextContains("可行班甲", substring = true)

                local {
                    val other = sessions.createOfflineProfile(first.school, "离线沙盘隔离档案")
                    prepareProfile(sessions.switchProfile(other.id))
                }
                awaitNoText("候选方案 1")
                awaitNoText("草稿 1 门")
                openFromTimetable()
                awaitText("草稿 0 门")
                awaitText("已保存 0 个本地候选教学班")
                compose.onAllNodesWithText("候选方案 1", substring = true).assertCountEquals(0)
            }
        } finally {
            ProxySelector.setDefault(previousProxy)
        }
    }

    private suspend fun prepareProfile(active: ActiveSession) {
        active.repository.campusServicesRepository.setAutoCheckUpdateEnabled(false)
        active.repository.campusServicesRepository.completeOnboarding()
    }

    private fun openFromTimetable() {
        val todayTab = hasTestTag(PrimaryBottomTab.TODAY.dockTestTag)
        val timetableTab = hasTestTag(PrimaryBottomTab.TIMETABLE.dockTestTag)
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodes(timetableTab and hasClickAction()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(todayTab).assertIsSelected()
        compose.onNode(timetableTab)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
            .assertIsNotSelected()
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodes(hasText("选课沙盘") and hasClickAction()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(timetableTab).assertIsSelected()
        clickSandboxEntryFromTimetable()
    }

    private fun clickSandboxEntryFromTimetable() {
        val sandboxEntry = hasText("选课沙盘") and hasClickAction()
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodes(sandboxEntry).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(sandboxEntry).performClick()
    }

    private fun editText(label: String, value: String) {
        compose.onNodeWithText(label).performScrollTo().performTextReplacement(value)
    }

    private fun clickText(label: String) {
        compose.onNodeWithText(label).performScrollTo().performClick()
    }

    private fun awaitText(label: String, substring: Boolean = true) {
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithText(label, substring = substring).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun awaitNoText(label: String, substring: Boolean = true) {
        compose.waitUntil(timeoutMillis = 15_000) {
            compose.onAllNodesWithText(label, substring = substring).fetchSemanticsNodes().isEmpty()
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
