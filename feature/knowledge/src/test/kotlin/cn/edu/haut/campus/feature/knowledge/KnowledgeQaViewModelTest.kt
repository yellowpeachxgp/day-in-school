package cn.edu.haut.campus.feature.knowledge

import cn.edu.haut.campus.core.ai.AiConsentToken
import cn.edu.haut.campus.core.ai.AiEndpoint
import cn.edu.haut.campus.core.ai.AiKeyStatus
import cn.edu.haut.campus.core.ai.AiProviderPort
import cn.edu.haut.campus.core.ai.AiRequest
import cn.edu.haut.campus.core.ai.AiResult
import cn.edu.haut.campus.core.ai.AiSendPreview
import cn.edu.haut.campus.core.ai.AiSettings
import cn.edu.haut.campus.core.ai.HttpsUrl
import cn.edu.haut.campus.core.knowledge.ArchiveMaterialRequest
import cn.edu.haut.campus.core.knowledge.CourseAssociation
import cn.edu.haut.campus.core.knowledge.CourseMaterial
import cn.edu.haut.campus.core.knowledge.CourseMaterialKind
import cn.edu.haut.campus.core.knowledge.KnowledgeExportSummary
import cn.edu.haut.campus.core.knowledge.KnowledgeRepository
import cn.edu.haut.campus.core.knowledge.KnowledgeSearchHit
import cn.edu.haut.campus.core.knowledge.KnowledgeTextLine
import cn.edu.haut.campus.core.knowledge.KnowledgeCoordinateSpace
import cn.edu.haut.campus.core.knowledge.KnowledgeQaService
import cn.edu.haut.campus.core.knowledge.MaterialExtraction
import cn.edu.haut.campus.core.knowledge.ReviewTask
import cn.edu.haut.campus.core.knowledge.ReviewTaskState
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.SnapshotCompleteness
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.textextract.ExtractionConfirmationState
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaStatus
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaUiAction
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaUiState
import java.io.OutputStream
import java.time.Instant
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** ViewModel 级 BYOK 交互测试：预览前不能发送，未开启 BYOK 不产生任何 Provider 调用。 */
class KnowledgeQaViewModelTest {
    private val now: Instant = Instant.parse("2026-03-01T08:00:00Z")
    private val scope = SchoolAccountScope(
        schoolId = SchoolId("haut"),
        accountId = AccountId("acct_qa_vm"),
        profileId = ProfileId("prof_qa_vm")
    )
    private val course = CourseAssociation(
        courseId = "linear-algebra",
        courseName = "线性代数",
        courseCode = "MATH201",
        termId = "2025-autumn",
        teachingWeek = 7
    )
    private val endpoint = AiEndpoint(HttpsUrl("https://provider.example/v1"), "fixture-chat", supportsVision = false)

    @Test
    fun firstImportRefreshesEmptyProfileAndSelectsTheNewCourseWithoutByok() = runBlocking {
        val repository = FakeQaRepository(initiallyEmpty = true)
        val provider = FakeProvider()
        val viewModel = KnowledgeQaViewModel(
            serviceFactory = { KnowledgeQaService(repository, provider, closeRepositoryOnClose = false) },
            scope = scope,
            aiSettings = flowOf(AiSettings()),
            issueConsent = { _, _ -> error("本地导入不能签发 AI 发送同意") }
        )
        awaitState(viewModel) { it.status == KnowledgeQaStatus.EMPTY }

        viewModel.importMaterial("线性代数", 7) { course ->
            ArchiveMaterialRequest(
                scope = scope,
                course = course,
                kind = CourseMaterialKind.NOTE,
                title = "矩阵笔记",
                note = null,
                fileName = "矩阵笔记.txt",
                mimeType = "text/plain",
                contentBytes = "行向量组".toByteArray(Charsets.UTF_8)
            )
        }

        val imported = awaitState(viewModel) { it.status == KnowledgeQaStatus.CONTENT && !it.importing }
        val importedCourse = imported.courses.single()
        assertEquals("线性代数", importedCourse.name)
        assertEquals("第 7 周", importedCourse.teachingWeekLabel)
        assertEquals(importedCourse.id, imported.selectedCourseId)
        assertEquals("行向量组", repository.importedText)
        assertTrue(provider.previewRequests.isEmpty())
        assertTrue(provider.sentRequests.isEmpty())
    }

    @Test
    fun oversizedPhotoExplainsTheOcrLimitWithoutArchiving() = runBlocking {
        val repository = FakeQaRepository(initiallyEmpty = true)
        val viewModel = KnowledgeQaViewModel(
            serviceFactory = { KnowledgeQaService(repository, FakeProvider(), closeRepositoryOnClose = false) },
            scope = scope,
            aiSettings = flowOf(AiSettings()),
            issueConsent = { _, _ -> error("导入不签发 AI 同意") }
        )
        awaitState(viewModel) { it.status == KnowledgeQaStatus.EMPTY }

        viewModel.importMaterial("线性代数", 7) { throw CoursePhotoTooLarge(12_000_000L) }

        val rejected = awaitState(viewModel) { !it.importing && it.notice?.contains("请缩小照片后重试") == true }
        assertTrue(rejected.courses.isEmpty())
        assertTrue(repository.listMaterials(scope).isEmpty())
    }

    @Test
    fun previewThenSingleConsentProducesAnswerAndNoReplayPath() = runBlocking {
        val repository = FakeQaRepository()
        val provider = FakeProvider()
        val service = KnowledgeQaService(repository, provider, clock = { now }, closeRepositoryOnClose = false)
        var issueCount = 0
        val viewModel = KnowledgeQaViewModel(
            serviceFactory = { service },
            scope = scope,
            aiSettings = flowOf(settings(enabled = true)),
            issueConsent = { _, _ ->
                issueCount++
                consentToken()
            }
        )
        awaitState(viewModel) { it.status == KnowledgeQaStatus.CONTENT && it.byokEnabled }

        viewModel.onAction(KnowledgeQaUiAction.SendWithConsentClicked(-1L))
        assertEquals(0, provider.sentRequests.size)
        viewModel.onAction(KnowledgeQaUiAction.QuestionChanged("矩阵的秩是什么"))
        viewModel.onAction(KnowledgeQaUiAction.PreparePreviewClicked)
        val previewed = awaitState(viewModel) { it.preview != null }

        assertEquals(1, provider.previewRequests.size)
        assertTrue(previewed.previewEvidence.isNotEmpty())
        assertTrue(previewed.preview!!.messages.joinToString("\n") { it.text }.contains("[E1]"))

        val send = KnowledgeQaUiAction.SendWithConsentClicked(requireNotNull(previewed.preview).id)
        viewModel.onAction(send)
        val answered = awaitState(viewModel) { it.answer != null }

        assertEquals(1, issueCount)
        assertEquals(1, provider.sentRequests.size)
        assertNull(answered.preview)
        val answer = requireNotNull(answered.answer)
        assertEquals(endpoint.model, answer.modelLabel)
        assertTrue(answered.toString().contains("provider-echo-canary").not())
        val quote = answer.segments.first()
        assertEquals("资料原文", quote.kindLabel)
        assertEquals(listOf("E1"), quote.citationIds)
        assertEquals("线代第七周笔记", answer.evidence.single().title)
        assertEquals("第 1 页 第 1 行", answer.evidence.single().locationLabel)
        val supplement = answer.segments.last()
        assertEquals("模型补充", supplement.kindLabel)
        assertTrue(supplement.citationIds.isEmpty())

        viewModel.onAction(send)
        assertEquals(1, issueCount)
        assertEquals(1, provider.sentRequests.size)
    }

    @Test
    fun staleCallbacksCannotClaimOrDismissANewPreviewWithIdenticalContent() = runBlocking {
        val provider = FakeProvider()
        val issued = AtomicInteger()
        val viewModel = KnowledgeQaViewModel(
            serviceFactory = { KnowledgeQaService(FakeQaRepository(), provider, clock = { now }) },
            scope = scope,
            aiSettings = flowOf(settings(enabled = true)),
            issueConsent = { _, _ ->
                issued.incrementAndGet()
                consentToken()
            }
        )
        awaitState(viewModel) { it.status == KnowledgeQaStatus.CONTENT && it.byokEnabled }
        viewModel.onAction(KnowledgeQaUiAction.QuestionChanged("矩阵的秩是什么"))
        viewModel.onAction(KnowledgeQaUiAction.PreparePreviewClicked)
        val old = requireNotNull(awaitState(viewModel) { it.preview != null }.preview)
        viewModel.onAction(KnowledgeQaUiAction.CancelPreviewClicked(old.id))
        viewModel.onAction(KnowledgeQaUiAction.PreparePreviewClicked)
        val current = requireNotNull(awaitState(viewModel) { it.preview != null }.preview)
        assertNotEquals(old.id, current.id)
        assertEquals(old.messages, current.messages)

        viewModel.onAction(KnowledgeQaUiAction.SendWithConsentClicked(old.id))
        viewModel.onAction(KnowledgeQaUiAction.CancelPreviewClicked(old.id))

        assertEquals(0, issued.get())
        assertEquals(current, viewModel.uiState.value.preview)
        assertTrue(provider.sentRequests.isEmpty())
        viewModel.onAction(KnowledgeQaUiAction.SendWithConsentClicked(current.id))
        awaitState(viewModel) { it.answer != null }
        assertEquals(1, issued.get())
        assertEquals(provider.previewRequests.last(), provider.sentRequests.single())
    }

    @Test
    fun concurrentAndInFlightClicksIssueOneConsentForOnePreview() = runBlocking {
        val provider = FakeProvider()
        val gate = CompletableDeferred<Unit>()
        provider.sendGate = gate
        val issued = AtomicInteger()
        val viewModel = KnowledgeQaViewModel(
            serviceFactory = { KnowledgeQaService(FakeQaRepository(), provider, clock = { now }) },
            scope = scope,
            aiSettings = flowOf(settings(enabled = true)),
            issueConsent = { _, _ ->
                issued.incrementAndGet()
                consentToken()
            }
        )
        awaitState(viewModel) { it.status == KnowledgeQaStatus.CONTENT && it.byokEnabled }
        viewModel.onAction(KnowledgeQaUiAction.QuestionChanged("矩阵的秩是什么"))
        viewModel.onAction(KnowledgeQaUiAction.PreparePreviewClicked)
        val shown = requireNotNull(awaitState(viewModel) { it.preview != null }.preview)
        val send = KnowledgeQaUiAction.SendWithConsentClicked(shown.id)

        coroutineScope {
            repeat(8) { launch(Dispatchers.Default) { viewModel.onAction(send) } }
        }
        withTimeout(2_000) { provider.sendStarted.await() }
        assertTrue(viewModel.uiState.value.sending)
        viewModel.onAction(send)
        viewModel.onAction(KnowledgeQaUiAction.CancelPreviewClicked(shown.id))
        gate.complete(Unit)

        awaitState(viewModel) { it.answer != null }
        assertEquals(1, issued.get())
        assertEquals(provider.previewRequests.single(), provider.sentRequests.single())
    }

    @Test
    fun courseChangeDuringSendCancelsAndDiscardsLateAnswer() = runBlocking {
        val repository = FakeQaRepository()
        val provider = FakeProvider()
        val service = KnowledgeQaService(repository, provider, clock = { now }, closeRepositoryOnClose = false)
        val viewModel = KnowledgeQaViewModel(
            serviceFactory = { service },
            scope = scope,
            aiSettings = flowOf(settings(enabled = true)),
            issueConsent = { _, _ -> consentToken() }
        )
        awaitState(viewModel) { it.status == KnowledgeQaStatus.CONTENT && it.byokEnabled }
        viewModel.onAction(KnowledgeQaUiAction.QuestionChanged("矩阵的秩是什么"))
        viewModel.onAction(KnowledgeQaUiAction.PreparePreviewClicked)
        val preview = requireNotNull(awaitState(viewModel) { it.preview != null }.preview)

        val gate = CompletableDeferred<Unit>()
        provider.sendGate = gate
        viewModel.onAction(KnowledgeQaUiAction.SendWithConsentClicked(preview.id))
        withTimeout(2_000) {
            while (provider.sentRequests.isEmpty()) delay(10)
        }

        viewModel.onAction(KnowledgeQaUiAction.CourseSelected("linear-algebra"))
        gate.complete(Unit)
        delay(200)

        val state = viewModel.uiState.value
        assertEquals("linear-algebra", state.selectedCourseId)
        assertNull("旧课程筛选的迟到答案不得覆盖新状态", state.answer)
        assertEquals(1, provider.sentRequests.size)
    }

    @Test
    fun explicitReviewConfirmationRequiresCurrentCourseAndEveryOriginalPage() = runBlocking {
        val repository = FakeQaRepository(pendingPdf = true)
        val provider = FakeProvider()
        val viewModel = KnowledgeQaViewModel(
            serviceFactory = { KnowledgeQaService(repository, provider, closeRepositoryOnClose = false) },
            scope = scope,
            aiSettings = flowOf(AiSettings()),
            issueConsent = { _, _ -> error("确认本机原文不签发 AI 同意") }
        )
        val pending = awaitState(viewModel) { it.visiblePendingExtractions.isNotEmpty() }.visiblePendingExtractions.single()
        viewModel.onAction(KnowledgeQaUiAction.CourseSelected("另一门课程"))
        assertTrue(viewModel.uiState.value.visiblePendingExtractions.isEmpty())
        viewModel.onAction(KnowledgeQaUiAction.OpenExtractionReview(pending.id))
        assertNull(viewModel.uiState.value.extractionReview)

        viewModel.onAction(KnowledgeQaUiAction.CourseSelected(course.courseId))
        viewModel.onAction(KnowledgeQaUiAction.OpenExtractionReview(pending.id))
        val first = requireNotNull(awaitState(viewModel) { it.extractionReview != null }.extractionReview)
        val confirm = KnowledgeQaUiAction.ConfirmExtraction(first.id)
        viewModel.onAction(confirm)
        assertEquals(0, repository.confirmations.get())
        assertTrue(checkNotNull(viewModel.readReviewOriginal(first.id)).contentEquals(byteArrayOf(1, 2, 3)))
        viewModel.originalPageDisplayed(first.id, first.page.index)
        viewModel.onAction(confirm)
        assertEquals(0, repository.confirmations.get())

        viewModel.onAction(KnowledgeQaUiAction.ShowReviewPage(first.id, 1))
        val last = requireNotNull(viewModel.uiState.value.extractionReview)
        viewModel.originalPageDisplayed(last.id, last.page.index)
        assertTrue(requireNotNull(viewModel.uiState.value.extractionReview).canConfirm)
        assertEquals(0, repository.confirmations.get())
        viewModel.onAction(confirm)
        viewModel.onAction(confirm)

        awaitState(viewModel) { it.pendingExtractions.isEmpty() && it.notice?.contains("已确认原文") == true }
        assertEquals(1, repository.confirmations.get())
        assertNull(viewModel.uiState.value.extractionReview)
        assertTrue(provider.sentRequests.isEmpty() && provider.previewRequests.isEmpty())
    }

    @Test
    fun disabledByokKeepsQaUnavailableAndSkipsProvider() = runBlocking {
        val repository = FakeQaRepository()
        val provider = FakeProvider()
        val service = KnowledgeQaService(repository, provider, clock = { now }, closeRepositoryOnClose = false)
        val viewModel = KnowledgeQaViewModel(
            serviceFactory = { service },
            scope = scope,
            aiSettings = flowOf(settings(enabled = false)),
            issueConsent = { _, _ -> consentToken() }
        )
        awaitState(viewModel) { it.status == KnowledgeQaStatus.CONTENT && it.byokConfigured }

        viewModel.onAction(KnowledgeQaUiAction.QuestionChanged("矩阵的秩是什么"))
        viewModel.onAction(KnowledgeQaUiAction.PreparePreviewClicked)
        val noticed = awaitState(viewModel) { it.notice?.contains("BYOK") == true }

        assertTrue(provider.previewRequests.isEmpty())
        assertTrue(provider.sentRequests.isEmpty())
        assertNull(noticed.preview)
    }

    private suspend fun awaitState(
        viewModel: KnowledgeQaViewModel,
        timeoutMs: Long = 10_000,
        predicate: (KnowledgeQaUiState) -> Boolean
    ): KnowledgeQaUiState {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val state = viewModel.uiState.value
            if (predicate(state)) return state
            delay(20)
        }
        error("等待课程问答状态超时：" + viewModel.uiState.value)
    }

    private fun settings(enabled: Boolean) = AiSettings(
        endpoint = endpoint,
        keyStatus = AiKeyStatus.CONFIGURED,
        enabled = enabled,
        configurationGeneration = 1L
    )

    private fun consentToken() = AiConsentToken(
        tokenId = "consent-" + "0".repeat(64),
        scopeFingerprint = "1".repeat(64),
        requestFingerprint = "2".repeat(64),
        expiresAt = Instant.parse("2026-03-01T08:02:00Z")
    )

    private fun material(): CourseMaterial {
        val provenance = DataProvenance(
            providerId = "fixture",
            schoolId = scope.schoolId,
            accountId = scope.accountId,
            sourceSystem = "fixture",
            sourceRecordId = "mat-vm",
            fetchedAt = now,
            completeness = SnapshotCompleteness.COMPLETE,
            trust = VerificationLevel.MOCK_TESTED,
            schemaVersion = 1,
            contentRevision = "fixture"
        )
        return CourseMaterial(
            id = "mat-vm",
            scope = scope,
            course = course,
            kind = CourseMaterialKind.NOTE,
            title = "线代第七周笔记",
            note = null,
            fileName = "week7.txt",
            mimeType = "text/plain",
            contentBlobId = "blob-content",
            contentSha256 = "0".repeat(64),
            byteCount = 16,
            extraction = MaterialExtraction(
                blobId = "blob-extraction",
                sourceKind = null,
                plainTextSha256 = "0".repeat(64),
                lineCount = 1,
                pageCount = 1,
                confirmationState = ExtractionConfirmationState.USER_CONFIRMED,
                engineName = null
            ),
            assignment = null,
            provenance = provenance,
            revision = 1,
            createdAt = now,
            updatedAt = now
        )
    }

    private inner class FakeQaRepository(initiallyEmpty: Boolean = false, pendingPdf: Boolean = false) : KnowledgeRepository {
        private var storedMaterial = when {
            initiallyEmpty -> null
            pendingPdf -> material().let {
                it.copy(
                    kind = CourseMaterialKind.PDF,
                    fileName = "讲义.pdf",
                    mimeType = "application/pdf",
                    extraction = it.extraction?.copy(
                        lineCount = 2,
                        pageCount = 3,
                        confirmationState = ExtractionConfirmationState.UNCONFIRMED
                    )
                )
            }
            else -> material()
        }
        var importedText: String? = null
        val confirmations = AtomicInteger()

        override fun close() = Unit

        override suspend fun archiveMaterial(request: ArchiveMaterialRequest, actor: Actor): CourseMaterial {
            require(request.scope == scope)
            importedText = request.contentBytes.decodeToString()
            return material().copy(course = request.course, title = request.title, fileName = request.fileName)
                .also { storedMaterial = it }
        }

        override suspend fun getMaterial(scope: SchoolAccountScope, materialId: String): CourseMaterial? =
            storedMaterial?.takeIf { it.scope == scope && it.id == materialId }

        override suspend fun readMaterialContent(scope: SchoolAccountScope, materialId: String): ByteArray? =
            getMaterial(scope, materialId)?.let { byteArrayOf(1, 2, 3) }

        override suspend fun listMaterials(scope: SchoolAccountScope, courseId: String?, teachingWeek: Int?): List<CourseMaterial> =
            listOfNotNull(storedMaterial).filter { courseId == null || it.course.courseId == courseId }

        override suspend fun searchMaterials(
            scope: SchoolAccountScope,
            text: String,
            courseId: String?,
            teachingWeek: Int?,
            limit: Int
        ): List<KnowledgeSearchHit> {
            if (courseId != null && courseId != course.courseId) return emptyList()
            return listOf(
                KnowledgeSearchHit(
                    materialId = "mat-vm",
                    title = "线代第七周笔记",
                    course = course,
                    kind = CourseMaterialKind.NOTE,
                    pageIndex = 0,
                    lineIndex = 0,
                    snippet = "矩阵的秩是行向量组的极大无关组个数。",
                    bounds = null,
                    coordinateSpace = KnowledgeCoordinateSpace.TEXT_LINE,
                    confirmationState = ExtractionConfirmationState.USER_CONFIRMED,
                    updatedAt = now
                )
            )
        }

        override suspend fun readExtractionLines(
            scope: SchoolAccountScope,
            materialId: String,
            pageIndex: Int?
        ): List<KnowledgeTextLine> {
            val material = getMaterial(scope, materialId) ?: return emptyList()
            val first = KnowledgeTextLine(
                lineIndex = 0,
                pageIndex = 0,
                text = "矩阵的秩是行向量组的极大无关组个数。",
                confidence = null,
                bounds = null,
                coordinateSpace = KnowledgeCoordinateSpace.TEXT_LINE
            )
            val lines = if (material.kind == CourseMaterialKind.PDF) {
                listOf(first, first.copy(pageIndex = 2, text = "初等变换不改变矩阵的秩。"))
            } else {
                listOf(first)
            }
            return lines.filter { pageIndex == null || it.pageIndex == pageIndex }
        }

        override suspend fun setExtractionConfirmed(
            scope: SchoolAccountScope,
            materialId: String,
            confirmed: Boolean,
            actor: Actor,
            expectedMaterial: CourseMaterial?
        ): CourseMaterial {
            val current = checkNotNull(getMaterial(scope, materialId))
            check(expectedMaterial == current)
            confirmations.incrementAndGet()
            return current.copy(
                extraction = current.extraction?.copy(confirmationState = ExtractionConfirmationState.USER_CONFIRMED)
            ).also { storedMaterial = it }
        }

        override suspend fun upsertReviewTask(task: ReviewTask, actor: Actor): ReviewTask = task

        override suspend fun listReviewTasks(scope: SchoolAccountScope, courseId: String?, state: ReviewTaskState?): List<ReviewTask> =
            emptyList()

        override suspend fun exportCoursePackage(
            scope: SchoolAccountScope,
            courseId: String,
            output: OutputStream,
            teachingWeeks: Set<Int>
        ): KnowledgeExportSummary = KnowledgeExportSummary("fixture", 0, 0, courseId)
    }

    private class FakeProvider : AiProviderPort {
        val previewRequests = mutableListOf<AiRequest>()
        val sentRequests = CopyOnWriteArrayList<AiRequest>()
        val sendStarted = CompletableDeferred<Unit>()
        var sendGate: CompletableDeferred<Unit>? = null

        override suspend fun preview(scope: SchoolAccountScope, req: AiRequest): AiSendPreview {
            previewRequests += req
            return AiSendPreview(
                endpointHost = "provider.example",
                model = "fixture-chat",
                textChars = req.messages.sumOf { it.text.length },
                attachmentCount = 0,
                redactions = emptyList(),
                outboundMessages = req.messages,
                estimatedRequestBytes = req.messages.sumOf { it.text.length.toLong() },
                purpose = req.purpose,
                maxTokens = req.maxTokens,
                attachmentSha256 = emptyList(),
                configurationGeneration = 1L
            )
        }

        override suspend fun send(scope: SchoolAccountScope, req: AiRequest, consent: AiConsentToken): AiResult {
            sentRequests += req
            sendStarted.complete(Unit)
            sendGate?.await()
            return AiResult.Success(
                text = """
                    {"segments":[
                        {"text":"矩阵的秩是行向量组的极大无关组个数。","citations":["E1"]},
                        {"text":"复习时可结合行阶梯形理解。","citations":[]}
                    ],"insufficient_evidence":false}
                """.trimIndent(),
                model = "provider-echo-canary",
                finishReason = "provider-echo-canary",
                usage = null
            )
        }
    }
}
