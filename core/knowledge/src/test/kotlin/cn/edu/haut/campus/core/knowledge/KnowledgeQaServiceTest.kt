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
    fun prepareRetrievesLocatedEvidenceAndBuildsByokRequest() = runBlocking {
        val material = archiveNote()
        val provider = FakeAiProvider()
        val service = KnowledgeQaService(repository, provider, clock = { now }, closeRepositoryOnClose = false)

        val preparation = service.prepare(KnowledgeQaRequest(scope = scope, question = "矩阵的秩是什么"))

        assertEquals(1, preparation.evidence.size)
        val evidence = preparation.evidence.single()
        assertEquals("E1", evidence.id)
        assertEquals(material.id, evidence.materialId)
        assertEquals(0, evidence.pageIndex)
        assertEquals(1, evidence.lineIndex)
        assertTrue(evidence.excerpt.contains("矩阵的秩是行向量组的极大无关组个数"))
        assertEquals(ExtractionConfirmationState.USER_CONFIRMED, evidence.confirmationState)
        assertEquals(AiPurpose.KNOWLEDGE_QA, preparation.aiRequest.purpose)
        val outbound = preparation.aiRequest.messages.joinToString("\n") { it.text }
        assertTrue(outbound.contains("严格输出一个 JSON 对象"))
        assertTrue(outbound.contains("[E1]"))
        assertTrue(outbound.contains("第 1 页 第 2 行"))
        assertTrue(outbound.contains("用户已确认"))
        assertTrue(preparation.retrievalTerms.contains("矩阵的秩"))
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
    fun structuredAnswerKeepsOnlyVerifiedCitationsAndMarksUncitedAsSupplement() = runBlocking {
        archiveNote()
        val provider = FakeAiProvider()
        provider.result = AiResult.Success(
            text = """
                {"segments":[
                  {"text":"矩阵的秩是行向量组极大无关组的个数。","citations":["E1"]},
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
        assertEquals(KnowledgeQaSegmentKind.MATERIAL_BACKED, answer.segments[0].kind)
        assertEquals(listOf("E1"), answer.segments[0].citationIds)
        val supplement = answer.segments.last()
        assertEquals(KnowledgeQaSegmentKind.MODEL_SUPPLEMENT, supplement.kind)
        assertTrue(supplement.citationIds.isEmpty())
        assertTrue(supplement.text.contains("行阶梯形"))
        assertTrue(supplement.text.contains("建议结合"))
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
    fun inlineCitationFallbackStillDropsUnverifiedEvidenceIds() = runBlocking {
        archiveNote()
        val provider = FakeAiProvider()
        provider.result = AiResult.Success(
            text = "矩阵的秩是行向量组极大无关组的个数。[E1]\n这是记忆上的补充建议。[E99]",
            model = "fixture-model",
            finishReason = "stop",
            usage = null
        )
        val service = KnowledgeQaService(repository, provider, clock = { now }, closeRepositoryOnClose = false)
        val preparation = service.prepare(KnowledgeQaRequest(scope, "矩阵的秩是什么"))

        val result = service.answer(preparation, consentToken()) as KnowledgeQaResult.Success

        assertEquals(KnowledgeQaSegmentKind.MATERIAL_BACKED, result.answer.segments[0].kind)
        assertEquals(listOf("E1"), result.answer.segments[0].citationIds)
        assertEquals(KnowledgeQaSegmentKind.MODEL_SUPPLEMENT, result.answer.segments[1].kind)
        assertTrue(result.answer.segments[1].citationIds.isEmpty())
        assertEquals(1, result.answer.invalidCitationCount)
    }

    @Test
    fun hallucinatedNaturalLanguageLocatorDropsCitationButExactLocatorSurvives() = runBlocking {
        archiveNote()
        val provider = FakeAiProvider()
        val service = KnowledgeQaService(repository, provider, clock = { now }, closeRepositoryOnClose = false)
        val preparation = service.prepare(KnowledgeQaRequest(scope, "矩阵的秩是什么"))

        suspend fun answerWith(segmentText: String): KnowledgeQaAnswer {
            val escaped = segmentText.replace("\\", "\\\\").replace("\"", "\\\"")
            provider.result = AiResult.Success(
                text = """{"segments":[{"text":"$escaped","citations":["E1"]}],"insufficient_evidence":false}""",
                model = "fixture-model",
                finishReason = "stop",
                usage = null
            )
            return (service.answer(preparation, consentToken()) as KnowledgeQaResult.Success).answer
        }

        listOf(
            "第 99 页写着矩阵的秩定义。" to "wrong page",
            "第 0 页写着矩阵的秩定义。" to "zero page",
            "第 10000 页写着矩阵的秩定义。" to "out of range page",
            "第 1000000000000 页写着矩阵的秩定义。" to "long out of range page",
            "第 x 页写着矩阵的秩定义。" to "unparseable page",
            "第 99 頁写着矩阵的秩定义。" to "traditional wrong page",
            "p. 99 says the definition is here." to "English abbreviated page",
            "page x says the definition is here." to "English unparseable page",
            "第 1.5 页写着矩阵的秩定义。" to "malformed decimal page",
            "page number 99 says the definition is here." to "English long page",
            "99th page says the definition is here." to "English digit ordinal",
            "third page says the definition is here." to "English word ordinal",
            "line number 99 says the definition is here." to "English line"
        ).forEach { (segmentText, label) ->
            val answer = answerWith(segmentText)
            assertEquals(label, KnowledgeQaSegmentKind.MODEL_SUPPLEMENT, answer.segments.single().kind)
            assertTrue(label, answer.segments.single().citationIds.isEmpty())
            assertEquals(label, 1, answer.invalidCitationCount)
            assertTrue(label, answer.parseDegraded)
        }

        val exactChinese = answerWith("第一页第二行给出了矩阵的秩定义。")
        assertEquals(KnowledgeQaSegmentKind.MATERIAL_BACKED, exactChinese.segments.single().kind)
        assertEquals(listOf("E1"), exactChinese.segments.single().citationIds)

        val exactTraditional = answerWith("第一頁第二行给出了矩阵的秩定义。")
        assertEquals(KnowledgeQaSegmentKind.MATERIAL_BACKED, exactTraditional.segments.single().kind)
        assertEquals(listOf("E1"), exactTraditional.segments.single().citationIds)

        val exactEnglish = answerWith("page 1 line number 2 gives the definition.")
        assertEquals(KnowledgeQaSegmentKind.MATERIAL_BACKED, exactEnglish.segments.single().kind)
        assertEquals(listOf("E1"), exactEnglish.segments.single().citationIds)

        val exactOrdinal = answerWith("first page line number 2 gives the definition.")
        assertEquals(KnowledgeQaSegmentKind.MATERIAL_BACKED, exactOrdinal.segments.single().kind)
        assertEquals(listOf("E1"), exactOrdinal.segments.single().citationIds)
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
    fun unconfirmedPdfEvidenceKeepsConfirmationBoundaryInPrompt() = runBlocking {
        extractor.pdfLines = listOf(
            extractedLine(0, 2, "特征值与特征向量", 10f, 20f, 180f, 34f)
        )
        repository.archiveMaterial(
            ArchiveMaterialRequest(
                scope = scope,
                course = course,
                kind = CourseMaterialKind.PDF,
                title = "第五章课件",
                note = null,
                fileName = "chapter5.pdf",
                mimeType = "application/pdf",
                contentBytes = byteArrayOf(1, 2, 3, 4)
            )
        )
        val provider = FakeAiProvider()
        val service = KnowledgeQaService(repository, provider, clock = { now }, closeRepositoryOnClose = false)

        val preparation = service.prepare(KnowledgeQaRequest(scope, "特征值是什么"))

        assertEquals(1, preparation.evidence.size)
        assertEquals(2, preparation.evidence.single().pageIndex)
        assertEquals(ExtractionConfirmationState.UNCONFIRMED, preparation.evidence.single().confirmationState)
        assertTrue(preparation.aiRequest.messages[1].text.contains("待用户确认"))

        provider.result = AiResult.Success(
            text = """{"segments":[{"text":"特征值满足特征方程。","citations":["E1"]}],"insufficient_evidence":false}""",
            model = "fixture-model",
            finishReason = "stop",
            usage = null
        )
        val result = service.answer(preparation, consentToken()) as KnowledgeQaResult.Success
        assertEquals(KnowledgeQaSegmentKind.MODEL_SUPPLEMENT, result.answer.segments.single().kind)
        assertTrue(result.answer.segments.single().citationIds.isEmpty())
        assertEquals(1, result.answer.invalidCitationCount)
        assertTrue("没有已确认证据时必须由客户端强制标不足", result.answer.insufficientEvidence)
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

    private suspend fun archiveNote() = repository.archiveMaterial(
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
