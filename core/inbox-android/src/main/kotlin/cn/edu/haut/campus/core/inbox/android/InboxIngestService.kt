package cn.edu.haut.campus.core.inbox.android

import androidx.room.withTransaction
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.database.InboxItemEntity
import cn.edu.haut.campus.core.database.InboxProposalEntity
import cn.edu.haut.campus.core.inbox.ExtractedText
import cn.edu.haut.campus.core.inbox.InboxActionJsonCodec
import cn.edu.haut.campus.core.inbox.InboxCourseCandidate
import cn.edu.haut.campus.core.inbox.InboxIngestDecisions
import cn.edu.haut.campus.core.inbox.InboxItemStatus
import cn.edu.haut.campus.core.inbox.InboxOrigin
import cn.edu.haut.campus.core.inbox.InboxProposalStatus
import cn.edu.haut.campus.core.inbox.NoticeFingerprintFactory
import cn.edu.haut.campus.core.inbox.ParseContext
import cn.edu.haut.campus.core.inbox.RuleNoticeParser
import cn.edu.haut.campus.core.inbox.TermContext
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SnapshotCompleteness
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.vault.VaultBlobStore
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** 摄取结果。Duplicate 命中内容散列去重：完全相同原件绝不重复建条目（C09 不重复创建的第一层）。 */
sealed interface InboxIngestOutcome {
    data class Created(val itemId: String, val proposalCount: Int, val issueCount: Int) : InboxIngestOutcome
    data class Duplicate(val itemId: String) : InboxIngestOutcome
    data class ParseFailed(val itemId: String, val reasonKind: String) : InboxIngestOutcome
    data class Rejected(val reasonKind: String) : InboxIngestOutcome
}

/**
 * 收件箱摄取管线：原件入 blob_store → 建条目 → 抽取（图片/PDF 走 W2-04）→ 规则解析 →
 * 指纹去重 → 候选落库。任何失败都把条目置入 PARSE_FAILED 并保留原件，不吞掉用户内容。
 */
class InboxIngestService(
    private val database: HautDatabase,
    private val repository: CampusRepository?,
    private val store: RoomInboxStore,
    private val blobStore: VaultBlobStore,
    private val extractionAdapter: InboxTextExtractionAdapter?,
    private val scope: SchoolAccountScope,
    private val clock: () -> Instant = Instant::now,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
    private val parser: RuleNoticeParser = RuleNoticeParser(),
    private val parseContextOverride: (suspend (referenceDate: LocalDate, now: Instant) -> ParseContext?)? = null
) {
    private val ingestMutex = Mutex()

    suspend fun ingestText(rawText: String, origin: InboxOrigin, referenceDate: LocalDate? = null): InboxIngestOutcome {
        val text = InboxIngestDecisions.sanitizeSharedText(rawText)
        if (text.isBlank()) return InboxIngestOutcome.Rejected("empty-text")
        val contentHash = InboxIngestDecisions.contentHashForText(text)
        return ingestSerialized(contentHash) {
            val extracted = ExtractedText.fromPlainText(text)
            ingestPrepared(
                originalBlobs = listOf(
                    BlobSeed(
                        bytes = text.toByteArray(Charsets.UTF_8),
                        mimeType = "text/plain"
                    )
                ),
                origin = origin,
                referenceDate = referenceDate,
                preExtracted = extracted,
                contentHash = contentHash
            )
        }
    }

    suspend fun ingestImage(bytes: ByteArray, mimeType: String, origin: InboxOrigin): InboxIngestOutcome {
        if (bytes.isEmpty() || bytes.size > InboxIngestDecisions.MAX_ORIGINAL_BYTES) {
            return InboxIngestOutcome.Rejected("image-size-invalid")
        }
        if (!mimeType.startsWith("image/")) return InboxIngestOutcome.Rejected("mime-not-image")
        if (extractionAdapter == null) return InboxIngestOutcome.Rejected("ocr-unavailable")
        val contentHash = InboxIngestDecisions.contentHashForBytes(bytes, mimeType)
        return ingestSerialized(contentHash) {
            ingestPrepared(
                originalBlobs = listOf(BlobSeed(bytes = bytes, mimeType = mimeType)),
                origin = origin,
                referenceDate = null,
                preExtracted = null,
                contentHash = contentHash
            )
        }
    }

    suspend fun ingestPdf(bytes: ByteArray, origin: InboxOrigin): InboxIngestOutcome {
        if (bytes.isEmpty() || bytes.size > InboxIngestDecisions.MAX_ORIGINAL_BYTES) {
            return InboxIngestOutcome.Rejected("pdf-size-invalid")
        }
        if (extractionAdapter == null) return InboxIngestOutcome.Rejected("pdf-extractor-unavailable")
        val contentHash = InboxIngestDecisions.contentHashForBytes(bytes, "application/pdf")
        return ingestSerialized(contentHash) {
            ingestPrepared(
                originalBlobs = listOf(BlobSeed(bytes = bytes, mimeType = "application/pdf")),
                origin = origin,
                referenceDate = null,
                preExtracted = null,
                contentHash = contentHash
            )
        }
    }

    /** 内容散列冲突即重复；串行化避免并发分享同一内容产生唯一索引竞争。 */
    private suspend fun ingestSerialized(
        contentHash: String,
        block: suspend () -> InboxIngestOutcome
    ): InboxIngestOutcome = ingestMutex.withLock {
        store.getItemByContentHash(contentHash)?.let { existing ->
            return@withLock InboxIngestOutcome.Duplicate(existing.id)
        }
        block()
    }

    private data class BlobSeed(val bytes: ByteArray, val mimeType: String)

    private suspend fun ingestPrepared(
        originalBlobs: List<BlobSeed>,
        origin: InboxOrigin,
        referenceDate: LocalDate?,
        preExtracted: ExtractedText?,
        contentHash: String
    ): InboxIngestOutcome {
        val now = clock()
        val itemId = "inbox-" + idGenerator()
        val itemRef = EntityRef(EntityType.INBOX_ITEM, itemId, scope)

        // 1) 原件进 blob_store（owner 指向条目）；OCR 前原件必须已持久化，保证任何失败都可回溯。
        val blobRefs = originalBlobs.map { seed ->
            blobStore.put(seed.bytes, seed.mimeType, scope, owner = itemRef)
        }

        val item = InboxItemEntity(
            id = itemId,
            scopeSchoolId = scope.schoolId.value,
            scopeAccountId = scope.accountId.value,
            scopeProfileId = scope.profileId.value,
            scopeCampusId = scope.campusId?.value,
            receivedAtEpochMs = now.toEpochMilli(),
            referenceDateIso = referenceDate?.toString(),
            origin = origin.name,
            status = InboxItemStatus.PROCESSING.name,
            contentHash = contentHash,
            originalBlobIdsJson = encodeStringList(blobRefs.map { it.blobId }),
            extractionBlobId = null,
            extractedTextPreview = null,
            parserError = null,
            createdAtEpochMs = now.toEpochMilli(),
            updatedAtEpochMs = now.toEpochMilli()
        )
        try {
            store.insertItem(item)
        } catch (constraint: Exception) {
            // 并发负者：唯一索引冲突说明胜者已建条目，按重复收敛。
            val winner = store.getItemByContentHash(contentHash)
            if (winner != null) return InboxIngestOutcome.Duplicate(winner.id)
            throw constraint
        }

        // 2) 抽取：文本直接可用；图片/PDF 走 W2-04 适配器。
        val extracted = try {
            preExtracted ?: run {
                val adapter = extractionAdapter ?: error("extraction adapter required")
                val results = blobRefs.map { adapter.extract(it) }
                mergeExtracted(results)
            }
        } catch (error: Exception) {
            failItem(itemId, "extraction-failed")
            return InboxIngestOutcome.ParseFailed(itemId, "extraction-failed")
        }

        // 3) 抽取文本存证 + 预览。
        val extractionBlob = blobStore.put(
            extracted.plainText.toByteArray(Charsets.UTF_8),
            "text/plain",
            scope,
            owner = itemRef
        )
        store.updateItemExtraction(
            itemId = itemId,
            extractionBlobId = extractionBlob.blobId,
            preview = extracted.plainText.take(512),
            now = clock()
        )

        // 4) 解析 + 候选落库。
        return parseAndPersist(itemId, extracted, referenceDate)
    }

    /** 用（可能被用户修正的）参考日期重解析：只替换 PENDING 候选，已应用/已忽略候选不动。 */
    suspend fun reparse(itemId: String, referenceDate: LocalDate?): InboxIngestOutcome {
        val item = store.getItem(itemId) ?: return InboxIngestOutcome.Rejected("item-missing")
        val extractionBlobId = item.extractionBlobId ?: return InboxIngestOutcome.Rejected("extraction-missing")
        val blob = blobStore.get(extractionBlobId, scope) ?: return InboxIngestOutcome.Rejected("extraction-blob-missing")
        val extracted = ExtractedText.fromPlainText(blob.content().toString(Charsets.UTF_8))
        val proposals = store.getProposals(itemId)
        if (proposals.any { it.status == InboxProposalStatus.APPLIED }) {
            return InboxIngestOutcome.Rejected("already-applied")
        }
        store.deletePendingProposals(itemId)
        val reference = referenceDate ?: item.referenceDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        return parseAndPersist(itemId, extracted, reference)
    }

    private suspend fun parseAndPersist(
        itemId: String,
        extracted: ExtractedText,
        referenceDate: LocalDate?
    ): InboxIngestOutcome {
        val now = clock()
        val item = store.getItem(itemId) ?: return InboxIngestOutcome.Rejected("item-missing")
        val fallbackZone = repository?.timeZone ?: java.time.ZoneId.systemDefault()
        val effectiveReferenceDate = referenceDate
            ?: item.referenceDateIso?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: Instant.ofEpochMilli(item.receivedAtEpochMs).atZone(fallbackZone).toLocalDate()
        if (referenceDate != null && item.referenceDateIso != referenceDate.toString()) {
            store.updateItemReferenceDate(itemId, referenceDate.toString(), now)
        }

        val parseContext = buildParseContext(effectiveReferenceDate, now)
        if (parseContext == null) {
            failItem(itemId, "term-context-missing")
            return InboxIngestOutcome.ParseFailed(itemId, "term-context-missing")
        }

        val report = try {
            parser.parseReport(extracted, parseContext)
        } catch (error: Exception) {
            failItem(itemId, "parser-crash")
            return InboxIngestOutcome.ParseFailed(itemId, "parser-crash")
        }

        if (report.actions.isEmpty()) {
            val issueSummary = encodeIssueSummary(report.issues.map { it.kind.name })
            failItem(itemId, "no-action", issueSummary)
            return InboxIngestOutcome.ParseFailed(itemId, "no-action")
        }

        val proposalNow = clock()
        report.actions.forEachIndexed { index, action ->
            val fingerprint = NoticeFingerprintFactory.fingerprint(scope, action)
            val entity = InboxProposalEntity(
                id = itemId + "-p" + index + "-" + fingerprint.substring(0, 12),
                inboxItemId = itemId,
                scopeSchoolId = scope.schoolId.value,
                scopeAccountId = scope.accountId.value,
                scopeProfileId = scope.profileId.value,
                scopeCampusId = scope.campusId?.value,
                parserId = parser.id,
                actionType = actionTypeLabel(action),
                actionJson = Json.canonical(InboxActionJsonCodec.encodeAction(action)),
                fingerprint = fingerprint,
                confidenceJson = Json.canonical(InboxActionJsonCodec.encodeConfidence(action.confidence)),
                sourceSpansJson = Json.canonical(InboxActionJsonCodec.encodeSpans(action.sourceSpans)),
                status = InboxProposalStatus.PENDING.name,
                appliedRefsJson = null,
                createdAtEpochMs = proposalNow.toEpochMilli(),
                updatedAtEpochMs = proposalNow.toEpochMilli(),
                appliedAtEpochMs = null
            )
            store.upsertProposal(entity)
        }
        val issueSummary = if (report.issues.isNotEmpty()) {
            encodeIssueSummary(report.issues.map { it.kind.name })
        } else {
            null
        }
        store.updateItemStatus(itemId, InboxItemStatus.PENDING, issueSummary, clock())
        return InboxIngestOutcome.Created(itemId, report.actions.size, report.issues.size)
    }

    private suspend fun buildParseContext(referenceDate: LocalDate, now: Instant): ParseContext? {
        parseContextOverride?.let { return it(referenceDate, now) }
        val data = repository?.timetableRepository?.getDirectScheduleDataSnapshot() ?: return null
        val term = data.term ?: return null
        val termContext = TermContext(
            termId = term.id,
            startDate = term.startDate,
            weekStartDay = term.weekStartDay,
            weekCount = term.weekCount
        )
        val courses = data.courses.map { course ->
            InboxCourseCandidate(
                ref = EntityRef(EntityType.COURSE, course.id, scope),
                name = course.name,
                teacher = course.teacher
            )
        }
        return ParseContext(
            scope = scope,
            referenceDate = referenceDate,
            term = termContext,
            zone = repository?.timeZone ?: java.time.ZoneId.systemDefault(),
            provenance = DataProvenance(
                providerId = "core.inbox",
                schoolId = scope.schoolId,
                accountId = scope.accountId,
                sourceSystem = "user-shared-notice",
                fetchedAt = now,
                completeness = SnapshotCompleteness.COMPLETE,
                trust = VerificationLevel.UNVERIFIED,
                schemaVersion = 1
            ),
            courses = courses
        )
    }

    private suspend fun failItem(itemId: String, reasonKind: String, detailJson: String? = null) {
        val safe = if (detailJson != null) reasonKind + ":" + detailJson else reasonKind
        store.updateItemStatus(itemId, InboxItemStatus.PARSE_FAILED, safe, clock())
    }

    private fun mergeExtracted(parts: List<ExtractedText>): ExtractedText {
        if (parts.size == 1) return parts.single()
        val merged = parts.joinToString("\n") { it.plainText }
        return ExtractedText.fromPlainText(merged)
    }

    private fun actionTypeLabel(action: cn.edu.haut.campus.core.inbox.ProposedAction): String = when (action) {
        is cn.edu.haut.campus.core.inbox.ProposedAction.CreateEvent -> "create-event"
        is cn.edu.haut.campus.core.inbox.ProposedAction.CreateTask -> "create-task"
        is cn.edu.haut.campus.core.inbox.ProposedAction.ModifyCourseOccurrence -> "modify-course-occurrence"
        is cn.edu.haut.campus.core.inbox.ProposedAction.UpdateExisting -> "update-existing"
    }

    companion object {
        fun encodeStringList(values: List<String>): String {
            return Json.canonical(JsonValue.Arr(values.map { JsonValue.Str(it) }))
        }

        fun decodeStringList(json: String): List<String> {
            return runCatching {
                Json.parse(json).asArrOrNull?.items?.mapNotNull { it.stringOrNull() } ?: emptyList()
            }.getOrDefault(emptyList())
        }

        /** parserError 列只放问题类别码，绝不复制通知原文，避免用户内容进入诊断通道。 */
        fun encodeIssueSummary(kinds: List<String>): String {
            return Json.canonical(JsonValue.Arr(kinds.distinct().sorted().map { JsonValue.Str(it) }))
        }
    }
}
