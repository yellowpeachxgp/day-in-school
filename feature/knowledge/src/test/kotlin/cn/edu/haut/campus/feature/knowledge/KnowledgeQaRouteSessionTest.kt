package cn.edu.haut.campus.feature.knowledge

import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import cn.edu.haut.campus.core.ai.AiConsentCenter
import cn.edu.haut.campus.core.ai.AiConsentToken
import cn.edu.haut.campus.core.ai.AiConsentVerdict
import cn.edu.haut.campus.core.ai.AiEndpoint
import cn.edu.haut.campus.core.ai.AiKeyStatus
import cn.edu.haut.campus.core.ai.AiProviderPort
import cn.edu.haut.campus.core.ai.AiRequest
import cn.edu.haut.campus.core.ai.AiResult
import cn.edu.haut.campus.core.ai.AiSendPreview
import cn.edu.haut.campus.core.ai.AiSettings
import cn.edu.haut.campus.core.ai.HttpsUrl
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.currentAccountDatabase
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.knowledge.ArchiveMaterialRequest
import cn.edu.haut.campus.core.knowledge.CourseAssociation
import cn.edu.haut.campus.core.knowledge.CourseMaterialKind
import cn.edu.haut.campus.core.knowledge.KnowledgeQaService
import cn.edu.haut.campus.core.knowledge.KnowledgeRepository
import cn.edu.haut.campus.core.knowledge.KnowledgeRuntimeFactory
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.textextract.ImageExtractionRequest
import cn.edu.haut.campus.core.textextract.PdfExtractionRequest
import cn.edu.haut.campus.core.textextract.TextExtractPort
import cn.edu.haut.campus.core.textextract.pdf.PdfBoxTextExtractor
import cn.edu.haut.campus.feature.knowledge.ui.StudyAction
import cn.edu.haut.campus.feature.knowledge.ui.StudyForm
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class KnowledgeQaRouteSessionTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val endpoint = AiEndpoint(HttpsUrl("https://provider.example/v1"), "fixture-chat", supportsVision = false)
    private val settings = flowOf(AiSettings(endpoint, AiKeyStatus.CONFIGURED, enabled = true, configurationGeneration = 1))

    @Test
    fun localCoursePersistsAfterFirstNoteAndIsNotMergedWithAnotherClass() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val coordinator = AccountSessionCoordinator.getInstance(context)
        val active = coordinator.initialize()
        val scope = active.repository.currentAccountScope
        val first = CourseAssociation("local-fixture-a", "合成同名课程", "A", "fixture-term", 1)
        val other = first.copy(courseId = "local-fixture-b", courseCode = "B")
        val permit = CourseMaterialImportPermit(AccountKnowledgeQaSession(coordinator, scope, active),
            requireNotNull(currentCoroutineContext()[Job]))
        val registration = permit.register()
        try {
            CourseStudyRuntime(context, active).use { runtime ->
                runtime.open().use { store ->
                    for (item in listOf(first, other)) {
                        val commands = CourseStudyOperations(runtime, store,
                            StudyCourse(item, item.courseName, emptyList(), true), context.contentResolver)
                        commands.submit(StudyForm(StudyAction.NOTE, "7", title = "课堂笔记", text = "矩阵是按行列排列的数表。"), permit)
                    }
                }
            }
            CourseStudyRuntime(context, active).use { reopened ->
                val matches = reopened.catalog().filter { it.association.courseName == first.courseName }
                assertEquals(setOf(first.courseId, other.courseId), matches.map { it.association.courseId }.toSet())
                assertTrue(matches.all { it.ambiguous })
                reopened.open().use { store ->
                    val hit = store.searchWithinCourse(scope, "矩阵", first.courseId, first.termId, 7).single()
                    assertEquals(first.courseId, hit.course.courseId)
                    assertEquals(1, hit.lineIndex)
                }
            }
        } finally {
            registration.dispose()
        }
    }

    @Test
    fun disabledAiStillOpensLocalSpaceAndOriginalFromTheRealRoute() {
        val coordinator = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        val active = runBlocking { coordinator.initialize() }
        val ready = coordinator.states.value as AccountSessionState.Ready
        val scope = active.repository.currentAccountScope
        seedCourse(active, scope)
        val fixture = Fixture(scope, "不应调用")
        composeRule.setContent {
            KnowledgeQaRoute(
                serviceFactory = { fixture.createService(active) }, scope = scope,
                aiSettings = flowOf(AiSettings()), issueConsent = { _, _ -> error("不应授权") },
                coordinator = coordinator, readySession = ready, maxPhotoPixels = 12_000_000,
                onNavigateToLogin = {}, onBack = {}
            )
        }
        waitForText("合成课程")
        composeRule.onNodeWithText("合成课程").performScrollTo().performClick()
        composeRule.onNodeWithText("课程空间 · 资料与复习").performScrollTo().performClick()
        waitForText("合成课程资料")
        composeRule.onNodeWithText("写笔记").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("记作业").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("安排一周").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("合成课程资料").performScrollTo().performClick()
        waitForText("第 1 行  课程材料仅用于本机合成测试。")
        assertEquals(0, fixture.prepared.get())
        assertEquals(0, fixture.sent.get())
    }

    @Test
    fun originalOpensOnlyItsOwnClassAndTermThenRestoresTheSelectedParagraph() {
        val active = runBlocking { AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication()).initialize() }
        val scope = active.repository.currentAccountScope
        val course = CourseAssociation("fixture-class-a", "合成同名课", "甲班", "fixture-term", 4)
        val source = runBlocking {
            createRepository(active, scope).use { repository ->
                suspend fun note(owner: CourseAssociation, title: String) = repository.archiveMaterial(
                    ArchiveMaterialRequest(scope, owner, CourseMaterialKind.NOTE, title, null, "note.txt", "text/plain",
                        "第一处闭包\n\n第二处闭包".toByteArray())
                )
                note(course.copy(courseId = "fixture-class-b", courseCode = "乙班"), "另一教学班笔记")
                note(course.copy(termId = "older-term"), "另一学期笔记")
                note(course, "本期甲班笔记")
            }
        }
        composeRule.setContent {
            CourseOriginalRoute(active, source.id, 0, lineIndex = 0, courseId = course.courseId, termId = course.termId,
                revision = source.revision, searchText = "闭包", searchPartIndex = 0, onBack = {})
        }
        waitForText("下一处")
        composeRule.onNodeWithText("下一处").performClick()
        val selected = "第 1 页 · 第 2 段 · 第 3 行 · 第 2 / 2 处"
        waitForText(selected)
        composeRule.onNodeWithText("查看所属课程").performClick()
        waitForText("写笔记")
        composeRule.onNodeWithText("另一教学班笔记").assertDoesNotExist()
        composeRule.onNodeWithText("另一学期笔记").assertDoesNotExist()
        composeRule.onNodeWithTag("course_space_back").performClick()
        waitForText(selected)
        composeRule.onNodeWithText("第 3 行  第二处闭包").assertIsDisplayed()
    }

    @Test
    fun confirmedPdfQuoteCanVisitABlankPageAndReturnToItsExactSource() {
        val context = RuntimeEnvironment.getApplication()
        val active = runBlocking { AccountSessionCoordinator.getInstance(context).initialize() }
        val scope = active.repository.currentAccountScope
        val course = CourseAssociation("pdf-lookup", "课件核对", termId = "term", teachingWeek = 1)
        val pdf = PdfBoxTextExtractor { PDFBoxResourceLoader.init(context) }
        val extractor = object : TextExtractPort {
            override suspend fun extractImage(request: ImageExtractionRequest) = error("仅使用合成课件")
            override suspend fun extractPdf(request: PdfExtractionRequest) = pdf.extractPdf(request)
            override fun close() = Unit
        }
        val source = runBlocking {
            KnowledgeRuntimeFactory.create(active.repository.currentAccountDatabase, scope, extractor).use { store ->
                val archived = store.archiveMaterial(
                    ArchiveMaterialRequest(scope, course, CourseMaterialKind.PDF, "课件出处", null,
                        "lecture.pdf", "application/pdf", mixedCoursePdf(blank = true))
                )
                store.setExtractionConfirmed(scope, archived.id, true, expectedMaterial = archived)
                store.searchMaterials(scope, "Matrix", course.courseId).single()
            }
        }
        composeRule.setContent {
            CourseOriginalRoute(active, source.materialId, source.pageIndex, source.lineIndex, course.courseId,
                course.termId, source.materialRevision, "Matrix", onBack = {})
        }
        waitForText("定位文字")
        composeRule.onNodeWithText("下一页").performClick()
        waitForText("2 / 2")
        composeRule.onNodeWithText("定位文字").assertDoesNotExist()
        composeRule.onNodeWithText("回到出处").performScrollTo().performClick()
        waitForText("1 / 2")
        composeRule.onNodeWithText("定位文字").assertExists()
    }

    @Test
    fun replacesTheRouteOwnerWhenSameGenerationRecoverySkipsTheIntermediateStates() {
        val coordinator = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        val before = runBlocking { coordinator.initialize() }
        val scope = before.repository.currentAccountScope
        seedCourse(before, scope)
        val original = coordinator.states.value as AccountSessionState.Ready
        val attemptedProfile = runBlocking { coordinator.createOfflineProfile(before.school, "切换失败夹具") }
        val switchStarted = CompletableDeferred<Unit>()
        coordinator.registerLifecycleHook(
            key = "knowledge-qa-restore-fixture",
            beforeSwitch = {
                switchStarted.complete(Unit)
                error("合成切换失败")
            },
            afterSwitch = {}
        )

        val observed = CopyOnWriteArrayList<AccountSessionState>()
        val resumeHost = CompletableDeferred<Unit>()
        val hostStates = flow {
            coordinator.states.collect { state ->
                observed += state
                emit(state)
                // 模拟宿主来不及观察切换和失败，恢复后只读取状态流的当前值。
                if (state === original) resumeHost.await()
            }
        }
        val photoLimit = mutableLongStateOf(12_000_000L)
        val allowOldResponse = CompletableDeferred<Unit>()
        val previous = Fixture(scope, "旧会话的合成答案", allowOldResponse)
        val current = Fixture(scope, "新会话的合成答案")
        val renderedLimits = CopyOnWriteArrayList<Long>()

        composeRule.setContent {
            val state by hostStates.collectAsState(initial = original)
            val ready = state as? AccountSessionState.Ready
            if (ready != null) {
                val fixture = if (ready.active === before) previous else current
                val limit = photoLimit.longValue
                SideEffect { renderedLimits += limit }
                KnowledgeQaRoute(
                    serviceFactory = { fixture.createService(ready.active) },
                    scope = scope,
                    aiSettings = settings,
                    issueConsent = fixture::issueConsent,
                    coordinator = coordinator,
                    readySession = ready,
                    maxPhotoPixels = limit,
                    onNavigateToLogin = {},
                    onBack = {}
                )
            }
        }
        try {
            waitForText("生成发送预览")
            composeRule.waitUntil(5_000) { observed.singleOrNull() === original }
            enterQuestion("旧会话留下的问题")
            composeRule.runOnIdle { photoLimit.longValue = 11_000_000L }
            composeRule.waitUntil(5_000) { 11_000_000L in renderedLimits }
            composeRule.onNodeWithText("旧会话留下的问题").performScrollTo().assertIsDisplayed()
            assertEquals(1, previous.opened.get())
            assertEquals(0, previous.closed.get())
            previewAndSend()
            composeRule.waitUntil(5_000) { previous.sent.get() == 1 }

            val after = runBlocking {
                val failure = runCatching { coordinator.switchProfile(attemptedProfile.id) }
                assertTrue(switchStarted.isCompleted)
                assertTrue(failure.isFailure)
                assertTrue(coordinator.states.value is AccountSessionState.Failure)
                // 小组件从同一协调器调用 initialize 后返回当前档案会话。
                coordinator.initialize()
            }
            assertEquals(before, after)
            assertNotSame(before, after)
            assertEquals(listOf(original), observed.toList())
            resumeHost.complete(Unit)

            composeRule.waitUntil(5_000) { previous.closed.get() == 1 && current.opened.get() == 1 }
            assertEquals(listOf(original, coordinator.states.value), observed.toList())
            waitForText("生成发送预览")
            composeRule.onNodeWithText("旧会话留下的问题").assertDoesNotExist()
            composeRule.onNodeWithText("发送预览").assertDoesNotExist()
            enterQuestion("新会话现在的问题")
            previewAndSend()
            waitForText(current.answer)
            allowOldResponse.complete(Unit)
            composeRule.waitUntil(5_000) { previous.completed.isCompleted }

            composeRule.onNodeWithText(current.answer).performScrollTo().assertIsDisplayed()
            composeRule.onNodeWithText(previous.answer).assertDoesNotExist()
            assertEquals(1, current.prepared.get())
            assertEquals(1, current.sent.get())
            assertEquals(1, previous.closed.get())
        } finally {
            resumeHost.complete(Unit)
            allowOldResponse.complete(Unit)
        }
    }

    private fun enterQuestion(text: String) {
        composeRule.onNode(hasSetTextAction()).performScrollTo().performTextInput(text)
    }

    private fun previewAndSend() {
        composeRule.onNodeWithText("生成发送预览").performScrollTo().performClick()
        waitForText("同意并发送一次")
        composeRule.onNodeWithText("同意并发送一次").performScrollTo().performClick()
    }

    private fun waitForText(text: String) {
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun seedCourse(session: ActiveSession, scope: SchoolAccountScope) = runBlocking {
        createRepository(session, scope).use { repository ->
            repository.archiveMaterial(
                ArchiveMaterialRequest(
                    scope = scope,
                    course = CourseAssociation("fixture-course", "合成课程", null, "fixture-term", 1),
                    kind = CourseMaterialKind.NOTE,
                    title = "合成课程资料",
                    note = null,
                    fileName = "fixture.txt",
                    mimeType = "text/plain",
                    contentBytes = "课程材料仅用于本机合成测试。".toByteArray()
                )
            )
        }
    }

    private fun createRepository(session: ActiveSession, scope: SchoolAccountScope) =
        KnowledgeRuntimeFactory.create(
            database = session.repository.currentAccountDatabase,
            scope = scope,
            textExtractor = object : TextExtractPort {
                override suspend fun extractImage(request: ImageExtractionRequest) = error("本用例只归档合成文本")
                override suspend fun extractPdf(request: PdfExtractionRequest) = error("本用例只归档合成文本")
                override fun close() = Unit
            }
        )

    private inner class Fixture(
        private val scope: SchoolAccountScope,
        val answer: String,
        private val holdResponse: CompletableDeferred<Unit>? = null
    ) : AiProviderPort {
        private val consentCenter = AiConsentCenter()
        val opened = AtomicInteger()
        val closed = AtomicInteger()
        val prepared = AtomicInteger()
        val sent = AtomicInteger()
        val completed = CompletableDeferred<Unit>()

        fun createService(session: ActiveSession): KnowledgeQaService {
            val repository = createRepository(session, scope)
            opened.incrementAndGet()
            return KnowledgeQaService(object : KnowledgeRepository by repository {
                override fun close() {
                    repository.close()
                    closed.incrementAndGet()
                }
            }, this)
        }

        fun issueConsent(chosenEndpoint: AiEndpoint, preview: AiSendPreview): AiConsentToken =
            consentCenter.issue(scope, chosenEndpoint, preview)

        override suspend fun preview(scope: SchoolAccountScope, req: AiRequest): AiSendPreview {
            prepared.incrementAndGet()
            return buildPreview(req)
        }

        override suspend fun send(scope: SchoolAccountScope, req: AiRequest, consent: AiConsentToken): AiResult {
            check(consentCenter.consume(scope, endpoint, buildPreview(req), consent) == AiConsentVerdict.ACCEPTED)
            sent.incrementAndGet()
            // 保留一个晚到的合成结果，模拟调用取消后底层仍完成回调。
            checkNotNull(currentCoroutineContext()[Job]).invokeOnCompletion { completed.complete(Unit) }
            withContext(NonCancellable) { holdResponse?.await() }
            return AiResult.Success(text = answer, model = endpoint.model, finishReason = null, usage = null)
        }

        private fun buildPreview(req: AiRequest) = AiSendPreview(
            endpointHost = endpoint.host,
            model = endpoint.model,
            textChars = req.messages.sumOf { it.text.length },
            attachmentCount = 0,
            redactions = emptyList(),
            outboundMessages = req.messages,
            estimatedRequestBytes = req.messages.sumOf { it.text.length.toLong() },
            purpose = req.purpose,
            maxTokens = req.maxTokens,
            attachmentSha256 = emptyList(),
            configurationGeneration = 1
        )
    }
}
