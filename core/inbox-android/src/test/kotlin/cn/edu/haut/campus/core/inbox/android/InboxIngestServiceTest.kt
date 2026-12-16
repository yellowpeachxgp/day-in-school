package cn.edu.haut.campus.core.inbox.android

import androidx.room.Room
import cn.edu.haut.campus.core.ai.AiConsentCenter
import cn.edu.haut.campus.core.ai.AiConsentToken
import cn.edu.haut.campus.core.ai.AiEndpoint
import cn.edu.haut.campus.core.ai.AiKeyStatus
import cn.edu.haut.campus.core.ai.AiLocalRedactor
import cn.edu.haut.campus.core.ai.AiProviderPort
import cn.edu.haut.campus.core.ai.AiRequest
import cn.edu.haut.campus.core.ai.AiResult
import cn.edu.haut.campus.core.ai.AiSendPreview
import cn.edu.haut.campus.core.ai.AiSettings
import cn.edu.haut.campus.core.ai.AiSettingsAccess
import cn.edu.haut.campus.core.ai.HttpsUrl
import cn.edu.haut.campus.core.inbox.ProposalGeneration
import cn.edu.haut.campus.core.inbox.ai.AiNoticeParserFactory
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.inbox.InboxItemStatus
import cn.edu.haut.campus.core.inbox.InboxOrigin
import cn.edu.haut.campus.core.inbox.InboxProposalStatus
import cn.edu.haut.campus.core.inbox.ParseContext
import cn.edu.haut.campus.core.inbox.ProposedAction
import cn.edu.haut.campus.core.inbox.TermContext
import cn.edu.haut.campus.core.inbox.InboxCourseCandidate
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.textextract.ExtractedText
import cn.edu.haut.campus.core.textextract.ExtractedTextLine
import cn.edu.haut.campus.core.textextract.ExtractionEngineInfo
import cn.edu.haut.campus.core.textextract.ExtractionMetadata
import cn.edu.haut.campus.core.textextract.ExtractionSourceKind
import cn.edu.haut.campus.core.textextract.ImageExtractionRequest
import cn.edu.haut.campus.core.textextract.PdfExtractionRequest
import cn.edu.haut.campus.core.textextract.TextBoundingBox
import cn.edu.haut.campus.core.textextract.TextCoordinateSpace
import cn.edu.haut.campus.core.textextract.TextExtractPort
import cn.edu.haut.campus.core.vault.VaultBlobStore
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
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
class InboxIngestServiceTest {
    private lateinit var database: HautDatabase
    private val zone: ZoneId = ZoneId.of("Asia/Shanghai")
    private val scope = SchoolAccountScope(
        schoolId = SchoolId("haut"),
        accountId = AccountId("acct-inbox-test"),
        profileId = ProfileId("prof-inbox-test")
    )
    private val mathRef = EntityRef(EntityType.COURSE, "course-math", scope)
    private var sequence = 0
    private val now: Instant = Instant.parse("2026-11-25T02:00:00Z")

    @Before
    fun openDatabase() {
        database = Room.inMemoryDatabaseBuilder(RuntimeEnvironment.getApplication(), HautDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    private fun newService(adapter: InboxTextExtractionAdapter? = null): InboxIngestService {
        val store = RoomInboxStore(database, scope)
        return InboxIngestService(
            repository = null,
            store = store,
            blobStore = VaultBlobStore(database),
            extractionAdapter = adapter,
            scope = scope,
            clock = { now },
            idGenerator = { "test-" + (++sequence) },
            parseContextOverride = { referenceDate, _ ->
                ParseContext(
                    scope = scope,
                    referenceDate = referenceDate,
                    term = TermContext(
                        termId = "2026-2027-1",
                        startDate = LocalDate.of(2026, 9, 7),
                        weekStartDay = DayOfWeek.MONDAY,
                        weekCount = 20
                    ),
                    zone = zone,
                    provenance = DataProvenance(
                        providerId = "inbox-test",
                        schoolId = scope.schoolId,
                        accountId = scope.accountId,
                        sourceSystem = "synthetic",
                        trust = VerificationLevel.UNVERIFIED
                    ),
                    courses = listOf(InboxCourseCandidate(mathRef, "高等数学", aliases = listOf("高数")))
                )
            }
        )
    }

    @Test
    fun ingestCancellationTextCreatesPendingItemAndProposal() = runBlocking {
        val service = newService()
        val outcome = service.ingestText(
            "消息日期：2026-11-25\n高等数学本周五第3-4节停课，请同学们留意后续安排", InboxOrigin.SHARE_SHEET
        )
        assertTrue(outcome is InboxIngestOutcome.Created)
        val created = outcome as InboxIngestOutcome.Created
        assertEquals(1, created.proposalCount)

        val store = RoomInboxStore(database, scope)
        val item = store.getItem(created.itemId)
        assertNotNull(item)
        assertEquals(InboxItemStatus.PENDING.name, item!!.status)
        assertEquals(InboxOrigin.SHARE_SHEET.name, item.origin)

        val proposals = store.getProposals(created.itemId)
        assertEquals(1, proposals.size)
        val view = proposals.single()
        assertEquals(InboxProposalStatus.PENDING, view.status)
        val action = view.action as ProposedAction.ModifyCourseOccurrence
        assertEquals(mathRef, action.courseRef)
        assertEquals(LocalDate.of(2026, 11, 27), action.date)
        // 抽取文本与原件都已存证：预览非空、抽取 blob 已挂接
        assertNotNull(item.extractionBlobId)
        assertTrue(item.extractedTextPreview!!.contains("停课"))
        Unit
    }

    @Test
    fun identicalTextSharesCollapseIntoSingleItem() = runBlocking {
        val service = newService()
        val first = service.ingestText("高等数学2026-11-27第3-4节停课", InboxOrigin.SHARE_SHEET)
        val second = service.ingestText("高等数学2026-11-27第3-4节停课", InboxOrigin.CLIPBOARD)
        assertTrue(first is InboxIngestOutcome.Created)
        assertTrue(second is InboxIngestOutcome.Duplicate)
        assertEquals((first as InboxIngestOutcome.Created).itemId, (second as InboxIngestOutcome.Duplicate).itemId)
        assertEquals(1, database.inboxDao().countItems())
        Unit
    }

    @Test
    fun revocationAtCommitRollsBackOriginalAndProposals() = runBlocking {
        val service = newService()
        var permissionChecks = 0
        val result = service.ingestText(
            "学术讲座 2026-12-03 14:00 在 A101 举行",
            InboxOrigin.SHARE_SHEET,
            isAuthorized = { ++permissionChecks < 3 }
        )
        assertEquals(3, permissionChecks)
        assertEquals(InboxIngestOutcome.Rejected("share-authorization-revoked"), result)
        assertEquals(0, database.inboxDao().countItems())
        assertEquals(0, database.inboxDao().countProposals())
        assertEquals(0, database.vaultDao().countBlobStore())
    }

    @Test
    fun nonActionableTextBecomesParseFailedButKeepsOriginal() = runBlocking {
        val service = newService()
        val outcome = service.ingestText("食堂二楼的麻辣烫特别好吃", InboxOrigin.SHARE_SHEET)
        assertTrue(outcome is InboxIngestOutcome.ParseFailed)
        val failed = outcome as InboxIngestOutcome.ParseFailed
        val store = RoomInboxStore(database, scope)
        val item = store.getItem(failed.itemId)
        assertNotNull(item)
        assertEquals(InboxItemStatus.PARSE_FAILED.name, item!!.status)
        // parserError 只含类别码，不含原文
        assertTrue(item.parserError!!.contains("no-action"))
        assertTrue(!item.parserError!!.contains("麻辣烫"))
        Unit
    }

    @Test
    fun relativeDateRequiresOriginalMessageDateBeforeGeneratingCandidate() = runBlocking {
        val service = newService()
        val raw = "\uFEFF高等数学明天第3-4节停课"
        val missing = service.ingestText(raw, InboxOrigin.SHARE_SHEET) as InboxIngestOutcome.ParseFailed
        assertEquals("date-basis-missing", missing.reasonKind)
        val store = RoomInboxStore(database, scope)
        val item = checkNotNull(store.getItem(missing.itemId))
        assertEquals(null, item.referenceDateIso)
        assertTrue(item.parserError.orEmpty().contains("MISSING_REFERENCE_DATE"))
        assertTrue(store.getProposals(item.id).isEmpty())
        val originalId = InboxIngestService.decodeStringList(item.originalBlobIdsJson).single()
        assertEquals(raw, VaultBlobStore(database).get(originalId, scope)?.content()?.toString(Charsets.UTF_8))
        val result = service.reparse(item.id, LocalDate.of(2026, 11, 29))
        assertTrue(result is InboxIngestOutcome.Created)
        val action = store.getProposals(item.id).single().action as ProposedAction.ModifyCourseOccurrence
        assertEquals(LocalDate.of(2026, 11, 30), action.date)
    }

    @Test
    fun reparseWithCorrectedReferenceDateReplacesPendingProposals() = runBlocking {
        val service = newService()
        val outcome = service.ingestText(
            "高等数学明天第3-4节停课",
            InboxOrigin.SHARE_SHEET,
            referenceDate = LocalDate.of(2026, 11, 25)
        ) as InboxIngestOutcome.Created
        val store = RoomInboxStore(database, scope)
        val before = store.getProposals(outcome.itemId).single()
        assertEquals(LocalDate.of(2026, 11, 26), (before.action as ProposedAction.ModifyCourseOccurrence).date)

        val reparsed = service.reparse(outcome.itemId, LocalDate.of(2026, 12, 1))
        assertTrue(reparsed is InboxIngestOutcome.Created)
        val after = store.getProposals(outcome.itemId).single()
        assertEquals(LocalDate.of(2026, 12, 2), (after.action as ProposedAction.ModifyCourseOccurrence).date)
        val item = store.getItem(outcome.itemId)
        assertEquals("2026-12-01", item!!.referenceDateIso)
        Unit
    }

    @Test
    fun failedPdfExtractionLeavesTheDocumentAvailableInVault() = runBlocking {
        val service = newService()
        val bytes = "%PDF-1.7 通知原件".toByteArray()
        val outcome = service.ingestPdf(bytes, InboxOrigin.SHARE_SHEET) as InboxIngestOutcome.ParseFailed
        assertEquals("extraction-failed", outcome.reasonKind)
        val item = checkNotNull(RoomInboxStore(database, scope).getItem(outcome.itemId))
        val blobId = InboxIngestService.decodeStringList(item.originalBlobIdsJson).single()
        val original = checkNotNull(VaultBlobStore(database).get(blobId, scope))
        assertEquals("application/pdf", original.ref.mimeType)
        assertArrayEquals(bytes, original.content())
    }

    private fun pdfService(read: suspend (ByteArray) -> String): InboxIngestService {
        val adapter = InboxTextExtractionAdapter(VaultBlobStore(database), scope) {
            object : TextExtractPort {
                override fun close() = Unit
                override suspend fun extractImage(request: ImageExtractionRequest): Nothing = error("仅测试文档")
                override suspend fun extractPdf(request: PdfExtractionRequest): ExtractedText {
                    val text = read(request.pdfBytes)
                    val lines = if (text.isBlank()) emptyList() else listOf(
                        ExtractedTextLine(
                            0, 2, text, 0.9f, TextBoundingBox.axisAligned(12f, 25f, 220f, 36f),
                            TextCoordinateSpace.PDF_POINT_TOP_LEFT
                        )
                    )
                    return ExtractedText(
                        ExtractionSourceKind.PDF_WITH_PAGE_OCR,
                        checkNotNull(request.context.sourceRecordId), lines, text,
                        DataProvenance("测试", scope.schoolId, scope.accountId, "合成通知"),
                        ExtractionMetadata(ExtractionEngineInfo("测试", "1"), now, 1, pageCount = 3)
                    )
                }
            }
        }
        return newService(adapter)
    }

    @Test
    fun failedShareRetriesOneOriginalAndDateCorrectionPreservesEvidence() = runBlocking {
        val bytes = "合成多页扫描件".toByteArray()
        var attempts = 0
        val service = pdfService {
            assertArrayEquals(bytes, it)
            if (++attempts == 1) error("首次识别失败")
            "高等数学明天第3-4节停课"
        }
        val first = service.ingestPdf(bytes, InboxOrigin.SHARE_SHEET) as InboxIngestOutcome.ParseFailed
        val store = RoomInboxStore(database, scope)
        val id = first.itemId
        val originals = checkNotNull(store.getItem(id)).originalBlobIdsJson
        val second = service.ingestPdf(bytes, InboxOrigin.SHARE_SHEET)
        assertEquals(InboxIngestOutcome.ParseFailed(id, "date-basis-missing"), second)
        assertEquals(InboxIngestOutcome.Duplicate(id), service.ingestPdf(bytes, InboxOrigin.SHARE_SHEET))
        assertEquals(2, attempts)
        assertEquals(1, database.inboxDao().countItems())
        assertEquals(2, database.vaultDao().countBlobStore())
        val item = checkNotNull(store.getItem(id))
        assertEquals(originals, item.originalBlobIdsJson)
        val evidence = checkNotNull(loadExtraction(item, VaultBlobStore(database), scope))
        assertEquals(12f, checkNotNull(evidence.lines.single().bounds).left, 0.01f)
        assertTrue(newService().reparse(id, LocalDate.of(2026, 11, 25)) is InboxIngestOutcome.Created)
        val spans = store.getProposals(id).single().sourceSpans
        assertTrue(spans.isNotEmpty() && spans.all { it.pageIndex == 2 && it.lineIndex == 0 })
        assertTrue(newService().reparse(id, LocalDate.of(2026, 11, 26)) is InboxIngestOutcome.Created)
        assertEquals(spans, store.getProposals(id).single().sourceSpans)
        assertEquals(item.extractionBlobId, store.getItem(id)?.extractionBlobId)
        assertTrue(service.retryOriginal(id) is InboxIngestOutcome.Rejected)
        assertEquals(2, attempts)
    }

    @Test
    fun emptyDocumentCanRetryFromVaultAndRevocationRollsBack() = runBlocking {
        val bytes = "合成空白页".toByteArray()
        val empty = pdfService { "" }.ingestPdf(bytes, InboxOrigin.SHARE_SHEET) as InboxIngestOutcome.ParseFailed
        assertEquals("extraction-empty", empty.reasonKind)
        val service = pdfService {
            assertArrayEquals(bytes, it)
            "高等数学2026-11-27第3-4节停课"
        }
        var checks = 0
        val revoked = service.retryOriginal(empty.itemId) { ++checks < 3 }
        assertEquals(InboxIngestOutcome.Rejected("share-authorization-revoked"), revoked)
        assertEquals(1, database.vaultDao().countBlobStore())
        assertEquals(0, database.inboxDao().countProposals())
        assertTrue(service.retryOriginal(empty.itemId) is InboxIngestOutcome.Created)
        assertEquals(1, database.inboxDao().countItems())
        assertEquals(1, database.inboxDao().countProposals())
        assertEquals(2, database.vaultDao().countBlobStore())
    }

    @Test
    fun legacyExtractionReparsesWithoutInventingPageAndRejectsAnotherOwner() = runBlocking {
        val failed = newService().ingestPdf(byteArrayOf(4), InboxOrigin.SHARE_SHEET) as InboxIngestOutcome.ParseFailed
        val id = failed.itemId
        val store = RoomInboxStore(database, scope)
        val blobs = VaultBlobStore(database)
        val text = "高等数学明天第3-4节停课"
        val payload = """{"itemId":"$id","text":"$text"}""".toByteArray()
        val legacy = blobs.put(payload, EXTRACTION_MIME, scope, EntityRef(EntityType.INBOX_ITEM, id, scope))
        store.updateItemExtraction(id, legacy.blobId, text, now)
        val item = checkNotNull(store.getItem(id))
        assertEquals(text, loadExtractedText(item, blobs, scope))
        assertEquals(null, loadExtraction(item.copy(id = "another"), blobs, scope))
        assertTrue(newService().reparse(id, LocalDate.of(2026, 11, 25)) is InboxIngestOutcome.Created)
        assertTrue(store.getProposals(id).single().sourceSpans.all { it.pageIndex == null })
    }

    @Test
    fun ignoredDuringRetryCannotBeResurrected() = runBlocking {
        val first = newService().ingestPdf(byteArrayOf(1), InboxOrigin.SHARE_SHEET) as InboxIngestOutcome.ParseFailed
        val store = RoomInboxStore(database, scope)
        val outcome = pdfService {
            store.ignoreItem(first.itemId, now)
            "高等数学2026-11-27第3-4节停课"
        }.retryOriginal(first.itemId)
        assertTrue(outcome is InboxIngestOutcome.Rejected)
        assertEquals(InboxItemStatus.IGNORED.name, store.getItem(first.itemId)?.status)
        assertEquals(1, database.vaultDao().countBlobStore())
        assertEquals(0, database.inboxDao().countProposals())
    }

    private class LocalProvider : AiProviderPort, AiSettingsAccess {
        val endpoint = AiEndpoint(HttpsUrl("https://provider.example/v1"), "fixture", false)
        var settings = AiSettings(endpoint, AiKeyStatus.CONFIGURED, enabled = true, configurationGeneration = 1)
        var sends = 0
        var beforeResponse: suspend () -> Unit = {}
        var response = """
            {"actions":[
              {"type":"modify_course_occurrence","courseIndex":1,"sourceDate":"2026-11-27",
               "change":{"kind":"cancel","reason":null},
               "evidence":[{"lineIndex":0,"text":"高等数学本周五"}],
               "confidence":{"course":"high","date":"high","action":"high"}},
              {"type":"create_task","title":"交实验报告","dueDate":"2026-11-27","dueTime":null,"checklist":[],
               "evidence":[{"lineIndex":0,"text":"实验报告当日交齐"}],
               "confidence":{"title":"medium","date":"high","action":"medium"}}
            ]}
        """.trimIndent()

        override suspend fun settings(scope: SchoolAccountScope) = settings

        override suspend fun preview(scope: SchoolAccountScope, req: AiRequest): AiSendPreview {
            val redacted = AiLocalRedactor.redact(req.messages)
            return AiSendPreview(
                endpointHost = endpoint.host,
                model = endpoint.model,
                textChars = redacted.messages.sumOf { it.text.length },
                attachmentCount = 0,
                redactions = redacted.redactions,
                outboundMessages = redacted.messages,
                estimatedRequestBytes = 2048,
                purpose = req.purpose,
                maxTokens = req.maxTokens,
                attachmentSha256 = emptyList(),
                configurationGeneration = settings.configurationGeneration
            )
        }

        override suspend fun send(scope: SchoolAccountScope, req: AiRequest, consent: AiConsentToken): AiResult {
            sends++
            beforeResponse()
            return AiResult.Success(text = response, model = endpoint.model, finishReason = "stop", usage = null)
        }

        fun coordinator(service: InboxIngestService) =
            InboxAiCoordinator(service, AiNoticeParserFactory(this, this), AiConsentCenter()::issue)
    }

    private suspend fun ingestAiNotice(service: InboxIngestService): String {
        val result = service.ingestText(
            "高等数学本周五第3-4节停课，实验报告当日交齐",
            InboxOrigin.SHARE_SHEET, LocalDate.of(2026, 11, 25)
        ) as InboxIngestOutcome.Created
        assertEquals(1, result.proposalCount)
        return result.itemId
    }

    @Test
    fun disabledDiscardedChangedConfigurationAndReparsedPreviewsNeverSend() = runBlocking {
        val service = newService()
        val id = ingestAiNotice(service)
        val provider = LocalProvider()
        val ai = provider.coordinator(service)
        provider.settings = provider.settings.copy(enabled = false)
        assertTrue(ai.preview(id, 0) is InboxAiPreparation.Unavailable)
        provider.settings = provider.settings.copy(enabled = true)
        val refused = ai.preview(id, 0) as InboxAiPreparation.Ready
        assertTrue(refused.messages.any { it.contains("实验报告") })
        refused.discard()
        ai.sendConfirmed(refused)
        val stale = ai.preview(id, 0) as InboxAiPreparation.Ready
        provider.settings = provider.settings.copy(configurationGeneration = 2)
        ai.sendConfirmed(stale)
        val changed = ai.preview(id, 0) as InboxAiPreparation.Ready
        service.reparse(id, LocalDate.of(2026, 11, 26))
        ai.sendConfirmed(changed)
        assertEquals(0, provider.sends)
        assertEquals(1, database.inboxDao().countProposals())
    }

    @Test
    fun oneConsentAddsOnlyNovelPendingCandidatesAndWithdrawalPreservesRule() = runBlocking {
        val service = newService()
        val id = ingestAiNotice(service)
        val store = RoomInboxStore(database, scope)
        val rule = store.getProposals(id).single()
        val provider = LocalProvider()
        val ai = provider.coordinator(service)
        val review = ai.preview(id, 0) as InboxAiPreparation.Ready
        ai.sendConfirmed(review)
        ai.sendConfirmed(review)
        assertEquals(1, provider.sends)
        val proposals = store.getProposals(id)
        assertEquals(2, proposals.size)
        assertTrue(proposals.all { it.status == InboxProposalStatus.PENDING })
        val model = proposals.single { it.action.generation == ProposalGeneration.MODEL_GENERATED }
        assertTrue(model.sourceSpans.isNotEmpty())
        assertTrue(!ai.withdraw(id, rule.entity.id, 0))
        assertTrue(ai.withdraw(id, model.entity.id, 0))
        assertEquals(rule, store.getProposals(id).single())
        assertEquals(1, database.vaultDao().countBlobStore())
    }

    @Test
    fun failedAndLateResultsNeverOverwriteManualReview() = runBlocking {
        val service = newService()
        val id = ingestAiNotice(service)
        val store = RoomInboxStore(database, scope)
        val original = store.getProposals(id).single()
        val provider = LocalProvider()
        val ai = provider.coordinator(service)
        provider.beforeResponse = { error("合成服务失败") }
        ai.sendConfirmed(ai.preview(id, 0) as InboxAiPreparation.Ready)
        assertEquals(original, store.getProposals(id).single())
        provider.beforeResponse = { store.ignoreItem(id, now) }
        ai.sendConfirmed(ai.preview(id, 0) as InboxAiPreparation.Ready)
        assertEquals(2, provider.sends)
        assertEquals(InboxProposalStatus.IGNORED, store.getProposals(id).single().status)
        assertEquals(InboxItemStatus.IGNORED.name, store.getItem(id)?.status)
    }

    @Test
    fun observeItemsFiltersToScope() = runBlocking {
        val service = newService()
        service.ingestText("高等数学2026-11-27第3-4节停课", InboxOrigin.SHARE_SHEET)
        val store = RoomInboxStore(database, scope)
        val items = store.getItemsSnapshot()
        assertEquals(1, items.size)

        val otherScope = scope.copy(accountId = AccountId("someone-else"))
        val otherStore = RoomInboxStore(database, otherScope)
        assertEquals(0, otherStore.getItemsSnapshot().size)
        Unit
    }
}
