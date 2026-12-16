package cn.edu.haut.campus.core.knowledge

import androidx.room.Room
import cn.edu.haut.campus.core.ai.AiConsentToken
import cn.edu.haut.campus.core.ai.AiError
import cn.edu.haut.campus.core.ai.AiProviderPort
import cn.edu.haut.campus.core.ai.AiPurpose
import cn.edu.haut.campus.core.ai.AiRequest
import cn.edu.haut.campus.core.ai.AiResult
import cn.edu.haut.campus.core.ai.AiSendPreview
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.SnapshotCompleteness
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.textextract.ExtractionConfirmationState
import cn.edu.haut.campus.core.textextract.ExtractionEngineInfo
import cn.edu.haut.campus.core.textextract.ExtractionMetadata
import cn.edu.haut.campus.core.textextract.ExtractionSourceKind
import cn.edu.haut.campus.core.textextract.ExtractedText
import cn.edu.haut.campus.core.textextract.ExtractedTextLine
import cn.edu.haut.campus.core.textextract.ImageExtractionRequest
import cn.edu.haut.campus.core.textextract.PdfExtractionRequest
import cn.edu.haut.campus.core.textextract.TextBoundingBox
import cn.edu.haut.campus.core.textextract.TextCoordinateSpace
import cn.edu.haut.campus.core.textextract.TextExtractPort
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class KnowledgeQaServiceTest {
    private lateinit var database: HautDatabase
    private lateinit var repository: KnowledgeRepository
    private lateinit var extractor: QaTextExtractPort
    private val now: Instant = Instant.parse("2026-03-01T08:00:00Z")

    private val scope = SchoolAccountScope(
        schoolId = SchoolId("haut"),
        accountId = AccountId("acct_qa"),
        profileId = ProfileId("prof_qa")
    )
    private val course = CourseAssociation(
        courseId = "linear-algebra",
        courseName = "线性代数",
        courseCode = "MATH201",
        termId = "2025-autumn",
        teachingWeek = 7
    )

    @Before
    fun setUp() {
        database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), HautDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        extractor = QaTextExtractPort(scope)
        repository = KnowledgeRuntimeFactory.create(database, scope, extractor, clock = { now })
    }

    @After
    fun tearDown() {
        repository.close()
        database.close()
    }

    @Test
    fun queryTermExtractorRemovesQuestionWordsAndKeepsContentPhrases() {
        val terms = KnowledgeQaQueryTerms.derive("请问，矩阵的秩是什么？")

        assertTrue(terms.contains("矩阵的秩"))
        assertTrue(terms.contains("矩阵秩"))
        assertFalse(terms.contains("是什么"))
        assertFalse(terms.contains("请问"))

        val parallelTerms = KnowledgeQaQueryTerms.derive("矩阵的秩和特征值有什么关系")
        assertTrue(parallelTerms.contains("矩阵"))
        assertTrue(parallelTerms.contains("特征值"))
    }

    @Test
    fun firstLocalImportCanBeSearchedAndUsedAsLocatedEvidence() = runBlocking {
        val provider = FakeAiProvider()
        val service = KnowledgeQaService(repository, provider, clock = { now }, closeRepositoryOnClose = false)
        assertTrue(service.listCourses(scope).isEmpty())

        val material = service.archiveMaterial(noteArchiveRequest())
        assertEquals(listOf(course), service.listCourses(scope))
        assertEquals(material.id, repository.getMaterial(scope, material.id)?.id)

        val preparation = service.prepare(KnowledgeQaRequest(scope = scope, question = "矩阵的秩是什么"))

        assertEquals(1, preparation.evidence.size)
        val evidence = preparation.evidence.single()
        assertEquals("E1", evidence.id)
        assertEquals(material.id, evidence.materialId)
        assertEquals(0, evidence.pageIndex)
        assertEquals(1, evidence.lineIndex)
        assertEquals("矩阵的秩是行向量组的极大无关组个数。", evidence.excerpt)
        assertTrue(evidence.canQuote)
        assertEquals(ExtractionConfirmationState.USER_CONFIRMED, evidence.confirmationState)
        assertEquals(AiPurpose.KNOWLEDGE_QA, preparation.aiRequest.purpose)
        val outbound = preparation.aiRequest.messages.joinToString("\n") { it.text }
        assertTrue(outbound.contains("严格输出一个 JSON 对象"))
        assertTrue(outbound.contains("[E1]"))
        assertTrue(outbound.contains("第 1 页 第 2 行"))
        assertTrue(outbound.contains("用户已确认"))
        assertTrue(preparation.retrievalTerms.contains("矩阵的秩"))
        assertTrue(provider.previewRequests.isEmpty())
        assertTrue(provider.sentRequests.isEmpty())
    }

    @Test
    fun selectedTermAndClassBindThePreviewAndTheOriginalWithoutSending() = runBlocking {
        val provider = FakeAiProvider()
        val service = KnowledgeQaService(repository, provider, clock = { now }, closeRepositoryOnClose = false)
        val wanted = archiveNote()
        for (other in listOf(course.copy(termId = "new-term"), course.copy(courseId = "other-class"))) {
            repository.archiveMaterial(ArchiveMaterialRequest(scope, other, CourseMaterialKind.NOTE,
                "同名线代课", null, "线代.txt", "text/plain", "矩阵的秩是另一教学班的内容。".toByteArray()))
        }
        assertEquals(3, service.listCourses(scope).size)
        val result = service.prepare(KnowledgeQaRequest(
            scope, "矩阵的秩是什么", courseId = course.courseId, termId = course.termId
        ))
        val source = result.evidence.single()
        assertEquals(wanted.id, source.materialId)
        assertEquals(wanted.revision, source.materialRevision)
        val reader = KnowledgeRuntimeFactory.createMaterialReader(database, scope)
        val text = reader.readOriginal(
            source.materialId, source.pageIndex, source.course.courseId, source.course.termId,
            source.materialRevision, source.lineIndex, source.excerpt
        ) { _, lines, _ -> lines.first { it.lineIndex == source.lineIndex }.text }
        assertEquals(source.excerpt, text)
        assertTrue(provider.sentRequests.isEmpty())
    }

    @Test
    fun answerWithoutAnActualVerifiedCitationCannotClaimLocalEvidence() = runBlocking {
        val service = KnowledgeQaService(repository, FakeAiProvider(), clock = { now }, closeRepositoryOnClose = false)
        archiveNote()
        val preparation = service.prepare(KnowledgeQaRequest(scope, "矩阵的秩是什么"))
        assertTrue(preparation.hasConfirmedEvidence)
        val answer = service.parseModelAnswer(
            question = preparation.question,
            responseText = """{"segments":[{"text":"自行解释","citations":[]}],"insufficient_evidence":false}""",
            evidence = preparation.evidence,
            usage = null
        )
        assertTrue(answer.insufficientEvidence)
        assertTrue(answer.segments.single().citationIds.isEmpty())
        assertEquals(KnowledgeQaSegmentKind.MODEL_SUPPLEMENT, answer.segments.single().kind)
    }

    @Test
    fun extractionLineReadbackIsPagedAndKeepsZeroBasedLocation() = runBlocking {
        val material = archiveNote()

        val allLines = repository.readExtractionLines(scope, material.id)
        val firstPage = repository.readExtractionLines(scope, material.id, pageIndex = 0)
        val missingPage = repository.readExtractionLines(scope, material.id, pageIndex = 1)

        assertEquals(3, allLines.size)
        assertEquals(allLines, firstPage)
        assertEquals(1, firstPage[1].lineIndex)
        assertEquals("矩阵的秩是行向量组的极大无关组个数。", firstPage[1].text)
        assertTrue(missingPage.isEmpty())
    }

    @Test
    fun exactQuoteKeepsItsLocalTitleAndLocation() = runBlocking {
        val material = archiveNote()
        val provider = FakeAiProvider()
        provider.result = AiResult.Success(
            text = """
                {"segments":[
                  {"text":"行向量组的极大无关组个数","citations":["E1"],"title":"虚构讲义","page":99,"line":99},
                  {"text":"也可以把它理解为行阶梯形的非零行数。","citations":["E99"]},
                  {"text":"建议结合课堂例题核对定义。","citations":[]}
                ],"insufficient_evidence":false}
            """.trimIndent(),
            model = "fixture-model",
            finishReason = "stop",
            usage = null
        )
        val service = KnowledgeQaService(repository, provider, clock = { now }, closeRepositoryOnClose = false)
        val preparation = service.prepare(KnowledgeQaRequest(scope, "矩阵的秩是什么"))

        val result = service.answer(preparation, consentToken())

        assertTrue(result is KnowledgeQaResult.Success)
        val answer = (result as KnowledgeQaResult.Success).answer
        val quote = answer.segments.first()
        assertEquals(KnowledgeQaSegmentKind.MATERIAL_BACKED, quote.kind)
        assertEquals("行向量组的极大无关组个数", quote.text)
        val source = answer.evidence.single { it.id == quote.citationIds.single() }
        assertEquals(material.id, source.materialId)
        assertEquals("线代第七周笔记", source.materialTitle)
        assertEquals(0, source.pageIndex)
        assertEquals(1, source.lineIndex)
        val supplements = answer.segments.drop(1)
        assertEquals(listOf("也可以把它理解为行阶梯形的非零行数。", "建议结合课堂例题核对定义。"), supplements.map { it.text })
        assertTrue(supplements.all { it.kind == KnowledgeQaSegmentKind.MODEL_SUPPLEMENT && it.citationIds.isEmpty() })
        assertEquals(1, answer.invalidCitationCount)
        assertTrue(answer.parseDegraded)
        assertEquals(1, provider.sentRequests.size)
        assertEquals(preparation.aiRequest, provider.sentRequests.single())
    }

    @Test
    fun invalidJsonAnswerIsConservativelyMarkedAsModelSupplement() = runBlocking {
        archiveNote()
        val provider = FakeAiProvider()
        provider.result = AiResult.Success(
            text = "矩阵的秩大概是一个比较重要的概念，但我无法按 JSON 回答。",
            model = "fixture-model",
            finishReason = "stop",
            usage = null
        )
        val service = KnowledgeQaService(repository, provider, clock = { now }, closeRepositoryOnClose = false)
        val preparation = service.prepare(KnowledgeQaRequest(scope, "矩阵的秩是什么"))

        val result = service.answer(preparation, consentToken()) as KnowledgeQaResult.Success

        assertEquals(1, result.answer.segments.size)
        assertEquals(KnowledgeQaSegmentKind.MODEL_SUPPLEMENT, result.answer.segments.single().kind)
        assertTrue(result.answer.segments.single().citationIds.isEmpty())
        assertTrue(result.answer.parseDegraded)
    }

    @Test
    fun plainTextWithInlineCitationNeverAttributesEitherSentence() = runBlocking {
        archiveNote()
        val provider = FakeAiProvider()
        val service = KnowledgeQaService(repository, provider, clock = { now }, closeRepositoryOnClose = false)
        val preparation = service.prepare(KnowledgeQaRequest(scope, "矩阵的秩是什么"))
        val literalQuote = preparation.evidence.single().excerpt
        val structuredQuote = """{"segments":[{"text":"$literalQuote","citations":["E1"]}]}"""

        listOf(
            "$literalQuote 后面这一句由模型编造。[E1]",
            "$literalQuote[E1]",
            "以下是模型说明。$structuredQuote"
        ).forEach { plainText ->
            provider.result = AiResult.Success(plainText, "fixture-model", "stop", null)
            val answer = (service.answer(preparation, consentToken()) as KnowledgeQaResult.Success).answer

            assertEquals(plainText, answer.segments.single().text)
            assertEquals(KnowledgeQaSegmentKind.MODEL_SUPPLEMENT, answer.segments.single().kind)
            assertTrue(answer.segments.single().citationIds.isEmpty())
            assertTrue(answer.parseDegraded)
        }
    }

    @Test
    fun structuredAttributionRequiresUnmodifiedTextFromExactlyOneLocatedSource() = runBlocking {
        archiveNote()
        val provider = FakeAiProvider()
        val service = KnowledgeQaService(repository, provider, clock = { now }, closeRepositoryOnClose = false)
        val preparation = service.prepare(KnowledgeQaRequest(scope, "矩阵的秩是什么"))
        val literalQuote = preparation.evidence.single().excerpt

        listOf(
            "$literalQuote page99/line99" to """["E1"]""",
            "《虚构讲义》记载：$literalQuote" to """["E1"]""",
            "《线代第七周笔记》第 1 页第 2 行：$literalQuote" to """["E1"]""",
            "矩阵的秩是极大无关组个数。" to """["E1"]""",
            "初等变换不改变矩阵的秩。" to """["E1"]""",
            "$literalQuote 后面这一句由模型编造。" to """["E1"]""",
            literalQuote to """["E99"]""",
            literalQuote to """["E1","E99"]""",
            literalQuote to """["E1",99]""",
            literalQuote to """"E1""""
        ).forEach { (text, citations) ->
            provider.result = AiResult.Success(
                text = """{"segments":[{"text":"$text","citations":$citations}],"insufficient_evidence":false}""",
                model = "fixture-model",
                finishReason = "stop",
                usage = null
            )
            val answer = (service.answer(preparation, consentToken()) as KnowledgeQaResult.Success).answer

            assertEquals(text, answer.segments.single().text)
            assertEquals(text, KnowledgeQaSegmentKind.MODEL_SUPPLEMENT, answer.segments.single().kind)
            assertTrue(text, answer.segments.single().citationIds.isEmpty())
            assertTrue(text, answer.invalidCitationCount > 0)
            assertTrue(text, answer.parseDegraded)
        }
    }

    @Test
    fun searchSnippetWithoutLocalLineCannotBeQuoted() = runBlocking {
        archiveNote()
        val searchOnlyRepository = object : KnowledgeRepository by repository {
            override suspend fun readExtractionLines(
                scope: SchoolAccountScope,
                materialId: String,
                pageIndex: Int?
            ): List<KnowledgeTextLine> = emptyList()
        }
        val provider = FakeAiProvider()
        val service = KnowledgeQaService(searchOnlyRepository, provider, clock = { now }, closeRepositoryOnClose = false)
        val preparation = service.prepare(KnowledgeQaRequest(scope, "矩阵的秩是什么"))
        val evidence = preparation.evidence.single()

        assertEquals(ExtractionConfirmationState.USER_CONFIRMED, evidence.confirmationState)
        assertEquals(null, evidence.lineIndex)
        assertFalse(preparation.hasConfirmedEvidence)
        assertTrue(preparation.aiRequest.messages[1].text.contains("仅供参考"))
        val answer = service.parseModelAnswer(
            question = preparation.question,
            responseText = """{"segments":[{"text":"${evidence.excerpt}","citations":["E1"]}]}""",
            evidence = preparation.evidence,
            usage = null
        )
        assertEquals(KnowledgeQaSegmentKind.MODEL_SUPPLEMENT, answer.segments.single().kind)
        assertTrue(answer.segments.single().citationIds.isEmpty())
        assertTrue(answer.insufficientEvidence)
    }

    @Test
    fun confirmationRevokedDuringLineReadCannotProduceAQuote() = runBlocking {
        val material = archiveNote()
        val changingRepository = object : KnowledgeRepository by repository {
            override suspend fun readExtractionLines(
                scope: SchoolAccountScope,
                materialId: String,
                pageIndex: Int?
            ): List<KnowledgeTextLine> {
                val lines = repository.readExtractionLines(scope, materialId, pageIndex)
                repository.setExtractionConfirmed(scope, materialId, confirmed = false)
                return lines
            }
        }
        val service = KnowledgeQaService(changingRepository, FakeAiProvider(), clock = { now }, closeRepositoryOnClose = false)

        val preparation = service.prepare(KnowledgeQaRequest(scope, "矩阵的秩是什么"))

        assertEquals(ExtractionConfirmationState.UNCONFIRMED, repository.getMaterial(scope, material.id)?.extraction?.confirmationState)
        assertTrue(preparation.evidence.isEmpty())
        assertFalse(preparation.hasConfirmedEvidence)
    }

    @Test
    fun preparationCannotReadAnotherProfilesEvidence() = runBlocking {
        archiveNote()
        val provider = FakeAiProvider()
        val service = KnowledgeQaService(repository, provider, clock = { now }, closeRepositoryOnClose = false)
        val otherProfile = scope.copy(profileId = ProfileId("prof_other"))

        val failure = runCatching { service.prepare(KnowledgeQaRequest(otherProfile, "矩阵的秩是什么")) }.exceptionOrNull()

        assertTrue(failure is IllegalArgumentException)
        assertTrue(provider.previewRequests.isEmpty())
        assertTrue(provider.sentRequests.isEmpty())
    }

    @Test
    fun noLocatedEvidenceIsExplicitInPreviewPayload() = runBlocking {
        archiveNote()
        val provider = FakeAiProvider()
        val service = KnowledgeQaService(repository, provider, clock = { now }, closeRepositoryOnClose = false)

        val preparation = service.prepare(KnowledgeQaRequest(scope, "傅里叶变换是什么意思"))

        assertTrue(preparation.evidence.isEmpty())
        assertTrue(preparation.aiRequest.messages[1].text.contains("没有找到可定位到页/行的资料证据"))
    }

    @Test
    fun pdfReviewWithholdsBodyUntilTheExactVaultRevisionIsConfirmed() = runBlocking {
        extractor.pdfLines = listOf(
            extractedLine(0, 2, "特征值与特征向量", 10f, 20f, 180f, 34f)
        )
        val bytes = byteArrayOf(1, 2, 3, 4)
        fun request(title: String) = ArchiveMaterialRequest(
                scope = scope,
                course = course,
                kind = CourseMaterialKind.PDF,
                title = title,
                note = null,
                fileName = "chapter5.pdf",
                mimeType = "application/pdf",
                contentBytes = bytes
        )
        val material = repository.archiveMaterial(request("第五章课件"))
        val provider = FakeAiProvider()
        val service = KnowledgeQaService(repository, provider, clock = { now }, closeRepositoryOnClose = false)

        val preparation = service.prepare(KnowledgeQaRequest(scope, "特征值是什么"))

        assertTrue(preparation.evidence.isEmpty())
        assertFalse(preparation.aiRequest.messages[1].text.contains("特征值与特征向量"))
        assertTrue(repository.searchMaterials(scope, "特征向量").isEmpty())
        assertEquals(listOf(material.id), service.catalog(scope).pendingExtractions.map { it.id })
        assertEquals(null, service.loadExtractionReview(scope, material.id, "另一门课") { 4 })
        assertEquals(null, service.loadExtractionReview(scope, material.id, course.courseId) { 2 })
        val review = checkNotNull(service.loadExtractionReview(scope, material.id, course.courseId) { 4 })
        assertEquals(4, review.pageCount)
        assertEquals(2, review.lines.single().pageIndex)
        assertArrayEquals(bytes, service.readReviewOriginal(review))
        assertTrue(provider.previewRequests.isEmpty() && provider.sentRequests.isEmpty())

        provider.result = AiResult.Success(
            text = """{"segments":[{"text":"特征值与特征向量","citations":["E1"]}],"insufficient_evidence":false}""",
            model = "fixture-model",
            finishReason = "stop",
            usage = null
        )
        val result = service.answer(preparation, consentToken()) as KnowledgeQaResult.Success
        assertEquals(KnowledgeQaSegmentKind.MODEL_SUPPLEMENT, result.answer.segments.single().kind)
        assertTrue(result.answer.segments.single().citationIds.isEmpty())
        assertEquals(1, result.answer.invalidCitationCount)
        assertTrue("没有已确认证据时必须由客户端强制标不足", result.answer.insufficientEvidence)

        repository.archiveMaterial(request("第五章课件修订"))
        assertTrue(runCatching { service.confirmExtraction(review) }.isFailure)
        assertEquals(null, service.readReviewOriginal(review))
        val current = checkNotNull(service.loadExtractionReview(scope, material.id, course.courseId) { 4 })
        service.confirmExtraction(current)

        assertTrue(service.catalog(scope).pendingExtractions.isEmpty())
        assertEquals(2, repository.searchMaterials(scope, "特征向量").single().pageIndex)
        val confirmed = service.prepare(KnowledgeQaRequest(scope, "特征值是什么", courseId = course.courseId))
        assertTrue(confirmed.evidence.single().canQuote)
        assertTrue(service.preview(confirmed).outboundMessages[1].text.contains("特征值与特征向量"))
        val answer = (service.answer(confirmed, consentToken()) as KnowledgeQaResult.Success).answer
        assertEquals(KnowledgeQaSegmentKind.MATERIAL_BACKED, answer.segments.single().kind)
        assertEquals("第五章课件修订", answer.evidence.single().materialTitle)
    }

    @Test
    fun unreadableOriginalCannotCreateIndexedPagesAfterReview() = runBlocking {
        extractor.pdfLines = listOf(extractedLine(0, 0, "特征值与特征向量", 10f, 20f, 180f, 34f))
        val material = repository.archiveMaterial(
            ArchiveMaterialRequest(
                scope = scope, course = course, kind = CourseMaterialKind.PDF,
                title = "合成原件", note = null, fileName = "fixture.pdf", mimeType = "application/pdf",
                contentBytes = byteArrayOf(1, 2, 3, 4)
            )
        )
        val service = KnowledgeQaService(repository, FakeAiProvider(), closeRepositoryOnClose = false)
        val review = checkNotNull(service.loadExtractionReview(scope, material.id, course.courseId) { 2 })
        assertEquals(1, database.vaultDao().deleteBlob(material.contentBlobId))

        assertEquals(null, service.readReviewOriginal(review))
        assertEquals(null, service.loadExtractionReview(scope, material.id, course.courseId) { 2 })
        assertTrue(runCatching { service.confirmExtraction(review) }.isFailure)
        assertEquals(listOf(material), service.catalog(scope).pendingExtractions)
        assertTrue(repository.searchMaterials(scope, "特征向量").isEmpty())
    }

    @Test
    fun providerFailureIsReturnedWithoutAnswerFabrication() = runBlocking {
        archiveNote()
        val provider = FakeAiProvider()
        provider.result = AiResult.Failure(AiError.RATE_LIMITED, retryable = true, detail = "HTTP 429")
        val service = KnowledgeQaService(repository, provider, clock = { now }, closeRepositoryOnClose = false)
        val preparation = service.prepare(KnowledgeQaRequest(scope, "矩阵的秩是什么"))

        val result = service.answer(preparation, consentToken())

        assertTrue(result is KnowledgeQaResult.Failure)
        assertEquals(AiError.RATE_LIMITED, (result as KnowledgeQaResult.Failure).error)
    }

    private suspend fun archiveNote() = repository.archiveMaterial(noteArchiveRequest())

    private fun noteArchiveRequest() =
        ArchiveMaterialRequest(
            scope = scope,
            course = course,
            kind = CourseMaterialKind.NOTE,
            title = "线代第七周笔记",
            note = null,
            fileName = "week7.txt",
            mimeType = "text/plain",
            contentBytes = "第一章 矩阵\n矩阵的秩是行向量组的极大无关组个数。\n初等变换不改变矩阵的秩。"
                .toByteArray(Charsets.UTF_8)
        )

    private fun consentToken(): AiConsentToken = AiConsentToken(
        tokenId = "consent-" + "0".repeat(64),
        scopeFingerprint = "1".repeat(64),
        requestFingerprint = "2".repeat(64),
        expiresAt = Instant.parse("2026-03-01T08:02:00Z")
    )

    private fun extractedLine(index: Int, page: Int, text: String, left: Float, top: Float, right: Float, bottom: Float): ExtractedTextLine =
        ExtractedTextLine(
            lineIndex = index,
            pageIndex = page,
            text = text,
            confidence = null,
            box = TextBoundingBox.axisAligned(left, top, right, bottom),
            coordinateSpace = TextCoordinateSpace.PDF_POINT_TOP_LEFT
        )

    private class FakeAiProvider : AiProviderPort {
        var result: AiResult = AiResult.Success(
            text = """{"segments":[{"text":"暂无。","citations":[]}],"insufficient_evidence":true}""",
            model = "fixture-model",
            finishReason = "stop",
            usage = null
        )
        val previewRequests = mutableListOf<AiRequest>()
        val sentRequests = mutableListOf<AiRequest>()

        override suspend fun preview(scope: SchoolAccountScope, req: AiRequest): AiSendPreview {
            previewRequests += req
            return AiSendPreview(
                endpointHost = "provider.invalid",
                model = "fixture-model",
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
            return result
        }
    }

    private class QaTextExtractPort(private val scope: SchoolAccountScope) : TextExtractPort {
        var pdfLines: List<ExtractedTextLine> = emptyList()

        override suspend fun extractImage(request: ImageExtractionRequest): ExtractedText {
            throw UnsupportedOperationException("image OCR is not used by these tests")
        }

        override suspend fun extractPdf(request: PdfExtractionRequest): ExtractedText {
            val plainText = pdfLines.joinToString("\n") { it.text }
            val provenance = DataProvenance(
                providerId = "fake-textextract",
                schoolId = scope.schoolId,
                accountId = scope.accountId,
                sourceSystem = "fake-pdf",
                sourceRecordId = "fixture",
                fetchedAt = Instant.parse("2026-03-01T08:00:00Z"),
                completeness = SnapshotCompleteness.COMPLETE,
                trust = VerificationLevel.MOCK_TESTED,
                schemaVersion = 1,
                contentRevision = "fixture"
            )
            return ExtractedText(
                sourceKind = ExtractionSourceKind.PDF_EMBEDDED_TEXT,
                sourceHashSha256 = "0".repeat(64),
                lines = pdfLines,
                plainText = plainText,
                provenance = provenance,
                metadata = ExtractionMetadata(
                    engine = ExtractionEngineInfo(engineName = "fake-pdf", engineVersion = "1"),
                    extractedAt = Instant.parse("2026-03-01T08:00:00Z"),
                    durationMs = 1,
                    pageCount = 3
                ),
                confirmationState = ExtractionConfirmationState.UNCONFIRMED
            )
        }

        override fun close() = Unit
    }
}
