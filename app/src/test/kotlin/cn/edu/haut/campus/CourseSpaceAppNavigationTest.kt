package cn.edu.haut.campus

import android.os.Looper
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.currentAccountDatabase
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.knowledge.ArchiveMaterialRequest
import cn.edu.haut.campus.core.knowledge.CourseAssociation
import cn.edu.haut.campus.core.knowledge.CourseMaterialKind
import cn.edu.haut.campus.core.knowledge.KnowledgeRuntimeFactory
import cn.edu.haut.campus.core.model.AttemptType
import cn.edu.haut.campus.core.model.CourseSource
import cn.edu.haut.campus.core.model.GradeAttempt
import cn.edu.haut.campus.core.model.NetworkProxyConfig
import cn.edu.haut.campus.core.reminder.ReminderCoordinator
import cn.edu.haut.campus.core.reminder.focus.FocusCoordinator
import cn.edu.haut.campus.core.textextract.ImageExtractionRequest
import cn.edu.haut.campus.core.textextract.PdfExtractionRequest
import cn.edu.haut.campus.core.textextract.TextExtractPort
import java.io.IOException
import java.math.BigDecimal
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/** 只替换启动时的公共内容读取，导航、课表、搜索、课程归档和原件读取均走正式实现。 */
@OptIn(ExperimentalComposeUiApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [36], qualifiers = "w411dp-h1000dp-xhdpi",
    application = DegreeNavigationTestApplication::class,
    shadows = [OfflineSandboxStartupContent::class]
)
open class CourseSpaceAppNavigationTest {
    private val previousProxy = ProxySelector.getDefault()
    private lateinit var sessions: AccountSessionCoordinator
    private lateinit var termId: String

    @Before
    fun prepareLocalProfile() {
        ProxySelector.setDefault(object : ProxySelector() {
            override fun select(uri: URI): List<Proxy> = throw SecurityException("课程空间回归禁用网络")
            override fun connectFailed(uri: URI, address: SocketAddress, error: IOException) = Unit
        })
        sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        termId = local {
            // 用例会切换档案。不要沿用前一用例留在宿主中的活动档案或偏好流。
            val initial = sessions.initialize()
            val profile = sessions.createOfflineProfile(initial.school, "课程导航独立回归")
            val active = sessions.switchProfile(profile.id)
            prepare(active)
            val campus = active.repository
            campus.campusServicesRepository.preferencesFlow.first()
            assertEquals(profile.id, sessions.currentSnapshot()?.profileId)
            campus.termRepository.ensureInitialSeedIfNeeded()
            val term = campus.termRepository.currentTermContext().viewingTermId
            val monday = LocalDate.now(campus.timeZone).with(DayOfWeek.MONDAY)
            campus.termRepository.updateTermStartDate(term, monday)
            val current = campus.termRepository.termsFlow.first().single { it.id == term }
            campus.gradesRepository.setGpaPrivacyShield(true)
            campus.gradesRepository.saveImportedGrades(listOf(
                GradeAttempt(
                    id = "study-hidden", termId = term, academicYear = current.academicYear,
                    termNumber = current.termNumber, courseKey = "STUDY", name = "成绩隐私样例",
                    credits = BigDecimal("2"), rawGrade = "96.75", numericScore = BigDecimal("96.75"),
                    gradePoint = BigDecimal("4.0"), attemptType = AttemptType.NORMAL, passed = true,
                    source = CourseSource.MANUAL, syncedAt = Instant.now()
                )
            ))
            val timetable = campus.timetableRepository
            for ((index, group) in listOf("甲班", "乙班").withIndex()) {
                timetable.addManualCourseWithRule(
                    termId = term, name = "合成离散结构", teacher = group + "主讲", rawRoom = group + "教室",
                    weekday = DayOfWeek.MONDAY, startPeriod = index * 2 + 1, endPeriod = index * 2 + 2,
                    weeks = setOf(1, 2), colorArgb = 0xff454a5a
                )
            }
            val courses = timetable.coursesFlow.first()
            val scope = campus.currentAccountScope
            KnowledgeRuntimeFactory.create(campus.currentAccountDatabase, scope, NoExtraction).use { store ->
                suspend fun note(group: String, semester: String, title: String, text: String) {
                    val course = courses.single { it.teacher == group + "主讲" }
                    store.archiveMaterial(ArchiveMaterialRequest(
                        scope, CourseAssociation(course.id, course.name, termId = semester, teachingWeek = 1),
                        CourseMaterialKind.NOTE, title, null, "笔记.txt", "text/plain", text.toByteArray()
                    ))
                }
                note("甲班", term, "甲班本期笔记", "第一段\n\n关系闭包的合成例题")
                note("乙班", term, "乙班本期笔记", "乙班单独内容")
                note("甲班", "previous-term", "甲班旧期笔记", "甲班旧期内容")
            }
            term
        }
    }

    @After
    fun tearDown() {
        try {
            local {
                try {
                    FocusCoordinator.deactivateCurrent()
                } finally {
                    ReminderCoordinator.deactivateCurrent()
                }
            }
        } finally {
            ProxySelector.setDefault(previousProxy)
            ReflectionHelpers.setStaticField(AccountSessionCoordinator::class.java, "instance", null)
        }
    }

    @Test
    fun occurrenceAndMasterRuleOpenTheRightClassesAndKeepUnsavedRoom() {
        ComposeSemanticsHarness.launchMainActivity().use { app ->
            app.tab(PrimaryBottomTab.TIMETABLE)
            app.requireText("周清单", 10_000)
            app.clickText("周清单")
            app.requireText("甲班教室", 10_000)
            repeat(10) { app.pump() }
            app.clickText("甲班教室")
            app.requireText("当日临时教室")
            val room = app.nodes().single { it.config.getOrNull(SemanticsProperties.EditableText)?.text == "甲班教室" }
            assertTrue(room.config[SemanticsActions.SetText].action?.invoke(AnnotatedString("未提交教室")) == true)
            app.openSpace("甲班本期笔记", "乙班本期笔记")
            app.clickExact("返回")
            app.requireText("未提交教室")
            app.clickExact("取消")
            app.requireText("周清单")
            app.clickText("总课表")
            app.requireText("全学期课表")
            app.requireText("教师：乙班主讲")
            app.clickText("教师：乙班主讲")
            app.requireText("编辑排课规则")
            app.openSpace("乙班本期笔记", "甲班本期笔记")
            app.clickExact("返回")
            app.requireText("编辑排课规则")
            app.clickExact("取消")
            app.requireText("全学期课表")
            val rules = local { sessions.currentSnapshot()!!.repository.timetableRepository.rulesFlow.first() }
            assertTrue(rules.none { it.rawRoom == "未提交教室" })
        }
    }

    @Test
    fun searchOpensCourseAndLocatedOriginalAndForgetsTargetsOnSwitch() {
        ComposeSemanticsHarness.launchMainActivity().use { app ->
            app.tab(PrimaryBottomTab.PROFILE)
            app.requireTestTag("settings_home_entry_global_search")
            app.clickTestTag("settings_home_entry_global_search")
            app.requireTestTag("search-query-input")
            app.requireTestTag("search-type-GRADE")
            app.clickTestTag("search-type-GRADE")
            app.setSearchInput("search-term-input", termId)
            app.setSearchInput("search-query-input", "隐私样例")
            app.requireText("成绩隐私样例", 10_000)
            app.requireText("∗∗")
            app.requireNoText("96.75")
            app.clickTestTag("search-type-COURSE")
            app.setSearchInput("search-query-input", "甲班主讲")
            app.requireText("打开课程空间", 10_000)
            app.clickText("打开课程空间")
            app.requireText("甲班本期笔记", 10_000)
            app.requireNoText("甲班旧期笔记")
            app.requireNoText("乙班本期笔记")
            app.clickExact("返回")
            app.requireText("打开课程空间")
            app.assertSearchInputs("甲班主讲", "COURSE")
            app.clickTestTag("search-type-MATERIAL")
            app.setSearchInput("search-query-input", "关系闭包")
            app.requireText("查看资料", 10_000)
            app.clickText("查看资料")
            app.requireText("第 3 行  关系闭包的合成例题", 10_000)
            app.closeOriginal()
            app.requireText("查看资料")
            app.assertSearchInputs("关系闭包", "MATERIAL")
            app.clickText("查看资料")
            app.requireText("第 3 行  关系闭包的合成例题", 10_000)
            local {
                val other = sessions.createOfflineProfile(sessions.currentSnapshot()!!.school, "合成学习档案乙")
                prepare(sessions.switchProfile(other.id))
            }
            app.requireTestTag(PrimaryBottomTab.TODAY.dockTestTag)
            app.requireNoText("关系闭包")
            app.requireNoText("甲班本期笔记")
        }
    }

    @Test
    fun slideSearchOpensOwningCourseForBatchExportAndRechecksRevisionOnReturn() {
        // 相同原件改标题会产生新修订。课件只按文件名索引，不依赖正文抽取。
        fun archive(title: String) = local {
            val campus = checkNotNull(sessions.currentSnapshot()).repository
            val course = campus.timetableRepository.coursesFlow.first().single { it.teacher == "甲班主讲" }
            val scope = campus.currentAccountScope
            KnowledgeRuntimeFactory.create(campus.currentAccountDatabase, scope, NoExtraction).use { store ->
                store.archiveMaterial(ArchiveMaterialRequest(
                    scope, CourseAssociation(course.id, course.name, termId = termId, teachingWeek = 1),
                    CourseMaterialKind.SLIDES, title, null, "图论课件.pptx",
                    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                    "合成课件原件".toByteArray()
                ))
            }
        }
        val original = archive("甲班演示文稿")
        assertTrue(original.extraction == null)
        ComposeSemanticsHarness.launchMainActivity().use { app ->
            app.tab(PrimaryBottomTab.PROFILE)
            app.requireTestTag("settings_home_entry_global_search")
            app.clickTestTag("settings_home_entry_global_search")
            app.requireTestTag("search-type-MATERIAL")
            app.clickTestTag("search-type-MATERIAL")
            app.setSearchInput("search-term-input", termId)
            app.setSearchInput("search-query-input", "图论课件")
            app.requireText("查看资料", 10_000)
            app.clickText("查看资料")
            app.requireText("已归档 图论课件.pptx", 10_000)
            app.clickText("查看所属课程")
            app.requireText("甲班本期笔记", 10_000)
            app.requireNoText("乙班本期笔记")
            app.requireNoText("甲班旧期笔记")
            app.clickTestTag("course_space_export_button")
            app.requireText("分批选择")
            app.clickText("分批选择")
            val row = "第 1 周 · 甲班演示文稿 · 图论课件.pptx"
            app.requireText(row)
            app.clickText(row)
            app.requireText("已选 1 份")
            app.clickExact("取消")

            val updated = archive("甲班演示文稿修订版")
            assertEquals(original.id, updated.id)
            assertTrue(updated.revision > original.revision)
            app.clickTestTag("course_space_back")
            app.requireText("无法定位原文", 10_000)
            app.requireNoText("查看所属课程")
            app.requireNoText("已归档 图论课件.pptx")
            app.assertSearchInputs("图论课件", "MATERIAL")
        }
    }

    private fun ComposeSemanticsHarness.tab(tab: PrimaryBottomTab) {
        requireTestTag(tab.dockTestTag)
        clickTestTag(tab.dockTestTag)
    }

    private fun ComposeSemanticsHarness.openSpace(expected: String, excluded: String) {
        requireTestTag("timetable-course-space")
        clickTestTag("timetable-course-space")
        requireText("安排一周", 10_000)
        requireText(expected, 10_000)
        requireNoText(excluded)
        requireNoText("甲班旧期笔记")
    }

    private fun ComposeSemanticsHarness.setSearchInput(tag: String, value: String) {
        requireTestTag(tag)
        val field = nodes().single { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
        assertTrue(field.config[SemanticsActions.SetText].action?.invoke(AnnotatedString(value)) == true)
        pump()
    }

    private fun ComposeSemanticsHarness.assertSearchInputs(query: String, type: String) {
        val filter = nodes().single { it.config.getOrNull(SemanticsProperties.TestTag) == "search-type-$type" }
        assertTrue(filter.config.getOrNull(SemanticsProperties.Selected) == true)
        for ((tag, value) in listOf("search-query-input" to query, "search-term-input" to termId)) {
            val field = nodes().single { it.config.getOrNull(SemanticsProperties.TestTag) == tag }
            assertEquals(value, field.config[SemanticsProperties.EditableText].text)
        }
    }

    private fun ComposeSemanticsHarness.closeOriginal() {
        // 搜索页也有返回图标，只点击原件弹层里的文字按钮。
        fun hasBackText(node: SemanticsNode): Boolean =
            node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == "返回" } == true ||
                node.children.any(::hasBackText)
        val button = nodes().single { it.config.contains(SemanticsActions.OnClick) && hasBackText(it) }
        assertTrue(button.config[SemanticsActions.OnClick].action?.invoke() == true)
        pump()
        requireNoText("第 3 行  关系闭包的合成例题")
    }

    private suspend fun prepare(active: ActiveSession) {
        val prefs = active.repository.campusServicesRepository
        prefs.updateNetworkProxyConfig(NetworkProxyConfig(customCloudApiBaseUrl = "https://localhost:1"))
        prefs.setAutoCheckUpdateEnabled(false)
        prefs.completeOnboarding()
    }

    private fun <T> local(block: suspend () -> T): T {
        val worker = CompletableFuture.supplyAsync { runBlocking { withTimeout(20_000) { block() } } }
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(21)
        while (!worker.isDone && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        return worker.get(100, TimeUnit.MILLISECONDS)
    }

    private object NoExtraction : TextExtractPort {
        override suspend fun extractImage(request: ImageExtractionRequest) = error("纯文本不经过图片识别")
        override suspend fun extractPdf(request: PdfExtractionRequest) = error("纯文本不经过文档识别")
        override fun close() = Unit
    }
}

// 对照分支在同一测试进程重复完整类，每轮均走独立的沙箱和档案生命周期。
class CourseSpaceControl1Test : CourseSpaceAppNavigationTest()
class CourseSpaceControl2Test : CourseSpaceAppNavigationTest()
class CourseSpaceControl3Test : CourseSpaceAppNavigationTest()
class CourseSpaceControl4Test : CourseSpaceAppNavigationTest()
class CourseSpaceControl5Test : CourseSpaceAppNavigationTest()
class CourseSpaceControl6Test : CourseSpaceAppNavigationTest()
