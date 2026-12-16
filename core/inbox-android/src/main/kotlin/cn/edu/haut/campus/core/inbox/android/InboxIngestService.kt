package cn.edu.haut.campus.core.inbox.android

import cn.edu.haut.campus.core.database.InboxItemEntity
import cn.edu.haut.campus.core.database.InboxProposalEntity
import cn.edu.haut.campus.core.inbox.ChineseRelativeDateResolver
import cn.edu.haut.campus.core.inbox.ExtractedText
import cn.edu.haut.campus.core.inbox.InboxActionJsonCodec
import cn.edu.haut.campus.core.inbox.InboxCourseCandidate
import cn.edu.haut.campus.core.inbox.InboxIngestDecisions
import cn.edu.haut.campus.core.inbox.InboxItemStatus
import cn.edu.haut.campus.core.inbox.InboxOrigin
import cn.edu.haut.campus.core.inbox.InboxProposalStatus
import cn.edu.haut.campus.core.inbox.NoticeFingerprintFactory
import cn.edu.haut.campus.core.inbox.ParseContext
import cn.edu.haut.campus.core.inbox.ParseIssueKind
import cn.edu.haut.campus.core.inbox.ProposalGeneration
import cn.edu.haut.campus.core.inbox.ProposedAction
import cn.edu.haut.campus.core.inbox.RuleNoticeParser
import cn.edu.haut.campus.core.inbox.TermContext
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SnapshotCompleteness
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.vault.VaultBlobStore
import java.time.Instant
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 摄取结果。Duplicate 命中内容散列去重：完全相同原件绝不重复建条目（C09 不重复创建的第一层）。 */
sealed interface InboxIngestOutcome {
    data class Created(val itemId: String, val proposalCount: Int, val issueCount: Int) : InboxIngestOutcome
    data class Duplicate(val itemId: String) : InboxIngestOutcome
    data class ParseFailed(val itemId: String, val reasonKind: String) : InboxIngestOutcome
    data class Rejected(val reasonKind: String) : InboxIngestOutcome
}

/** 抽取完成后在分享启动时的 Profile 内事务提交；抽取失败也保留原件。 */
class InboxIngestService internal constructor(
    private val repository: CampusRepository?,
    private val store: RoomInboxStore,
    private val blobStore: VaultBlobStore,
    private val extractionAdapter: InboxTextExtractionAdapter?,
    private val scope: SchoolAccountScope,
    private val sessionGuard: InboxSessionGuard? = null,
    private val updates: InboxNoticeUpdateResolver? = null,
    private val clock: () -> Instant = Instant::now,
    private val idGenerator: () -> String = { UUID.randomUUID().toString() },
    private val parser: RuleNoticeParser = RuleNoticeParser(),
    private val parseContextOverride: (suspend (referenceDate: LocalDate?, now: Instant) -> ParseContext?)? = null
) {
    suspend fun ingestText(
        rawText: String,
        origin: InboxOrigin,
        referenceDate: LocalDate? = null,
        isAuthorized: () -> Boolean = { true }
    ): InboxIngestOutcome {
        val text = InboxIngestDecisions.sanitizeSharedText(rawText)
        if (text.isBlank()) return InboxIngestOutcome.Rejected("empty-text")
        val bytes = rawText.toByteArray(Charsets.UTF_8)
        if (bytes.size > InboxIngestDecisions.MAX_ORIGINAL_BYTES) return InboxIngestOutcome.Rejected("text-size-invalid")
        return ingest(bytes, "text/plain", InboxIngestDecisions.contentHashForText(rawText), origin, referenceDate, isAuthorized) {
            ExtractedText.fromPlainText(text)
        }
    }

    suspend fun ingestImage(
        bytes: ByteArray,
        mimeType: String,
        origin: InboxOrigin,
        isAuthorized: () -> Boolean = { true }
    ): InboxIngestOutcome {
        if (!mimeType.startsWith("image/")) return InboxIngestOutcome.Rejected("mime-not-image")
        return ingestDocument(bytes, mimeType, origin, isAuthorized)
    }

    suspend fun ingestPdf(bytes: ByteArray, origin: InboxOrigin, isAuthorized: () -> Boolean = { true }) =
        ingestDocument(bytes, "application/pdf", origin, isAuthorized)

    private suspend fun ingestDocument(
        bytes: ByteArray,
        mime: String,
        origin: InboxOrigin,
        isAuthorized: () -> Boolean
    ): InboxIngestOutcome {
        if (bytes.isEmpty() || bytes.size > InboxIngestDecisions.MAX_ORIGINAL_BYTES) {
            return InboxIngestOutcome.Rejected("document-size-invalid")
        }
        val hash = InboxIngestDecisions.contentHashForBytes(bytes, mime)
        return ingest(bytes, mime, hash, origin, null, isAuthorized) {
            withContext(Dispatchers.IO) {
                checkNotNull(extractionAdapter).extractBytes(bytes, mime)
            }
        }
    }

    private suspend fun ingest(
        bytes: ByteArray,
        mime: String,
        hash: String,
        origin: InboxOrigin,
        referenceDate: LocalDate?,
        isAuthorized: () -> Boolean,
        extract: suspend () -> ExtractedText
    ): InboxIngestOutcome {
        val generation = currentWipeGeneration()
        if (sessionGuard?.isCurrent(generation) == false) return InboxIngestOutcome.Rejected("session-changed")
        if (!isAuthorized()) return InboxIngestOutcome.Rejected("share-authorization-revoked")
        val requireConfiguration = origin == InboxOrigin.SHARE_SHEET
        store.getItemByContentHash(hash)?.let {
            if (mime != "text/plain" && it.status == InboxItemStatus.PARSE_FAILED.name &&
                (it.extractionBlobId == null || it.extractedTextPreview.isNullOrBlank())
            ) {
                return retryOriginal(it.id, generation, isAuthorized)
            }
            return commit(generation, requireConfiguration) {
                if (!isAuthorized()) InboxIngestOutcome.Rejected("share-authorization-revoked")
                else InboxIngestOutcome.Duplicate(it.id)
            }
        }
        val extracted = try {
            extract()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }
        return try {
            commitShare(hash, generation, requireConfiguration, isAuthorized) {
                val now = clock()
                val itemId = "inbox-" + idGenerator()
                val itemRef = EntityRef(EntityType.INBOX_ITEM, itemId, scope)
                val original = blobStore.put(bytes, mime, scope, owner = itemRef)
                val reference = referenceDate ?: extracted?.let { ChineseRelativeDateResolver.messageDate(it.plainText) }
                val extractionId = if (extracted == null || extracted.plainText.isBlank()) {
                    null
                } else if (mime == "text/plain") {
                    original.blobId // 原文完全保留；阅读抽取文本时才做解析用清洗。
                } else {
                    blobStore.saveExtraction(itemRef, extracted)
                }
                val item = InboxItemEntity(
                    id = itemId,
                    scopeSchoolId = scope.schoolId.value,
                    scopeAccountId = scope.accountId.value,
                    scopeProfileId = scope.profileId.value,
                    scopeCampusId = scope.campusId?.value,
                    receivedAtEpochMs = now.toEpochMilli(),
                    referenceDateIso = reference?.toString(),
                    origin = origin.name,
                    status = InboxItemStatus.PROCESSING.name,
                    contentHash = hash,
                    originalBlobIdsJson = encodeStringList(listOf(original.blobId)),
                    extractionBlobId = extractionId,
                    extractedTextPreview = extracted?.plainText?.take(512),
                    parserError = null,
                    createdAtEpochMs = now.toEpochMilli(),
                    updatedAtEpochMs = now.toEpochMilli()
                )
                store.insertItem(item)
                when {
                    extracted == null -> failItem(itemId, "extraction-failed")
                    extracted.plainText.isBlank() -> failItem(itemId, "extraction-empty")
                    else -> parseAndPersist(item, extracted, reference)
                }
            }
        } catch (_: ShareAuthorizationRevoked) {
            InboxIngestOutcome.Rejected("share-authorization-revoked")
        }
    }

    private class ShareAuthorizationRevoked : RuntimeException()

    private suspend fun commitShare(
        hash: String,
        generation: Long,
        requireConfiguration: Boolean,
        isAuthorized: () -> Boolean,
        write: suspend () -> InboxIngestOutcome
    ): InboxIngestOutcome = commit(generation, requireConfiguration) {
        if (!isAuthorized()) throw ShareAuthorizationRevoked()
        val outcome = store.getItemByContentHash(hash)?.let { InboxIngestOutcome.Duplicate(it.id) } ?: write()
        if (!isAuthorized()) throw ShareAuthorizationRevoked()
        outcome
    }

    private fun currentWipeGeneration(): Long =
        sessionGuard?.wipeState?.value?.generation ?: InboxRuntime.INITIAL_WIPE_GENERATION

    private suspend fun commit(
        generation: Long,
        requireConfiguration: Boolean,
        block: suspend () -> InboxIngestOutcome
    ): InboxIngestOutcome =
        if (sessionGuard == null) {
            store.transaction(block)
        } else {
            sessionGuard.run(generation, requireConfiguration) { store.transaction(block) }
                ?: InboxIngestOutcome.Rejected("session-changed")
        }

    /** 只短暂持有读取许可。耗时识别在事务外完成，写回前再次核对条目和授权。 */
    suspend fun retryOriginal(
        itemId: String,
        generation: Long = currentWipeGeneration(),
        isAuthorized: () -> Boolean = { true }
    ): InboxIngestOutcome {
        if (!isAuthorized()) return InboxIngestOutcome.Rejected("share-authorization-revoked")
        val owner = EntityRef(EntityType.INBOX_ITEM, itemId, scope)
        val snapshot = guarded(generation) {
            val item = store.getItem(itemId) ?: return@guarded null
            if (item.status != InboxItemStatus.PARSE_FAILED.name || store.getProposals(itemId).isNotEmpty()) {
                return@guarded null
            }
            val id = decodeStringList(item.originalBlobIdsJson).singleOrNull() ?: return@guarded null
            val blob = blobStore.get(id, scope)?.takeIf { it.ref.owner == owner } ?: return@guarded null
            item to blob
        } ?: return InboxIngestOutcome.Rejected("original-unavailable")
        val (item, blob) = snapshot
        val mime = blob.ref.mimeType
        if (mime != "application/pdf" && !mime.startsWith("image/")) {
            return InboxIngestOutcome.Rejected("original-unavailable")
        }
        val extracted = try {
            withContext(Dispatchers.IO) {
                val bytes = blob.content()
                require(Digests.sha256Hex(bytes) == blob.ref.sha256)
                require(InboxIngestDecisions.contentHashForBytes(bytes, mime) == item.contentHash)
                checkNotNull(extractionAdapter).extractBytes(bytes, mime, blob.ref.sha256)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            null
        }
        return try {
            commit(generation, requireConfiguration = true) {
                if (!isAuthorized()) throw ShareAuthorizationRevoked()
                if (store.getItem(itemId) != item || store.getProposals(itemId).isNotEmpty() ||
                    blobStore.getRef(blob.ref.blobId, scope) != blob.ref
                ) return@commit InboxIngestOutcome.Rejected("original-changed")
                if (extracted == null || extracted.plainText.isBlank()) {
                    // 失败不覆盖上一次可读的文字和行框。
                    return@commit InboxIngestOutcome.ParseFailed(
                        itemId, if (extracted == null) "extraction-failed" else "extraction-empty"
                    )
                }
                val id = blobStore.saveExtraction(owner, extracted)
                val date = item.referenceDateIso?.let(LocalDate::parse)
                    ?: ChineseRelativeDateResolver.messageDate(extracted.plainText)
                store.updateItemExtraction(itemId, id, extracted.plainText.take(512), clock())
                store.updateItemReferenceDate(itemId, date?.toString(), clock())
                item.extractionBlobId?.takeIf { it != id }?.let { old ->
                    val ref = blobStore.getRef(old, scope)
                    if (ref?.owner == owner && ref.mimeType == EXTRACTION_MIME) blobStore.delete(old, scope)
                }
                val outcome = parseAndPersist(item, extracted, date)
                if (!isAuthorized()) throw ShareAuthorizationRevoked()
                outcome
            }
        } catch (_: ShareAuthorizationRevoked) {
            InboxIngestOutcome.Rejected("share-authorization-revoked")
        }
    }

    private suspend fun <T> guarded(generation: Long, block: suspend () -> T): T? =
        if (sessionGuard == null) store.transaction(block)
        else sessionGuard.run(generation, requireConfiguration = true) { store.transaction(block) }

    /** 参考日期、候选替换和条目状态一起提交，避免确认与重解析交错。 */
    suspend fun reparse(
        itemId: String,
        referenceDate: LocalDate?,
        generation: Long = currentWipeGeneration()
    ): InboxIngestOutcome = commit(generation, requireConfiguration = true) {
        val item = store.getItem(itemId) ?: return@commit InboxIngestOutcome.Rejected("item-missing")
        if (item.status == InboxItemStatus.IGNORED.name ||
            store.getProposals(itemId).any { it.status == InboxProposalStatus.APPLIED }
        ) return@commit InboxIngestOutcome.Rejected("item-final")
        val text = loadExtraction(item, blobStore, scope)
            ?: return@commit InboxIngestOutcome.Rejected("extraction-missing")
        val date = referenceDate ?: item.referenceDateIso?.let(LocalDate::parse)
        store.deletePendingProposals(itemId)
        if (date?.toString() != item.referenceDateIso) store.updateItemReferenceDate(itemId, date?.toString(), clock())
        parseAndPersist(item, text, date)
    }

    private suspend fun parseAndPersist(
        item: InboxItemEntity,
        extracted: ExtractedText,
        referenceDate: LocalDate?
    ): InboxIngestOutcome {
        val itemId = item.id
        val now = clock()
        val parseContext = buildParseContext(referenceDate, now) ?: return failItem(itemId, "term-context-missing")
        val report = try {
            val standard = parser.parseReport(extracted, parseContext)
            updates?.resolve(extracted, parseContext, parser, standard) ?: standard
        } catch (_: IllegalArgumentException) {
            return failItem(itemId, "parser-failed")
        }

        val issueSummary = report.issues.takeIf { it.isNotEmpty() }
            ?.let { encodeIssueSummary(it.map { issue -> issue.kind.name }) }
        if (report.actions.isEmpty()) {
            val reason = if (report.issues.any { it.kind == ParseIssueKind.MISSING_REFERENCE_DATE }) {
                "date-basis-missing"
            } else {
                "no-action"
            }
            return failItem(itemId, reason, issueSummary)
        }

        insertCandidates(itemId, parser.id, report.actions, now)
        store.updateItemStatus(itemId, InboxItemStatus.PENDING, issueSummary, now)
        store.recomputeItemStatus(itemId, now)
        val pending = store.getProposals(itemId).count { it.status == InboxProposalStatus.PENDING }
        return InboxIngestOutcome.Created(itemId, pending, report.issues.size)
    }

    private suspend fun insertCandidates(
        itemId: String,
        parserId: String,
        actions: List<ProposedAction>,
        now: Instant,
        known: MutableSet<String> = mutableSetOf()
    ) {
        actions.forEach { action ->
            val fingerprint = NoticeFingerprintFactory.fingerprint(scope, action)
            if (!known.add(fingerprint)) return@forEach
            store.insertProposal(InboxProposalEntity(
                id = "proposal-" + idGenerator(),
                inboxItemId = itemId,
                scopeSchoolId = scope.schoolId.value,
                scopeAccountId = scope.accountId.value,
                scopeProfileId = scope.profileId.value,
                scopeCampusId = scope.campusId?.value,
                parserId = parserId,
                actionType = actionTypeLabel(action),
                actionJson = Json.canonical(InboxActionJsonCodec.encodeAction(action)),
                fingerprint = fingerprint,
                confidenceJson = Json.canonical(InboxActionJsonCodec.encodeConfidence(action.confidence)),
                sourceSpansJson = Json.canonical(InboxActionJsonCodec.encodeSpans(action.sourceSpans)),
                status = InboxProposalStatus.PENDING.name,
                appliedRefsJson = null,
                createdAtEpochMs = now.toEpochMilli(),
                updatedAtEpochMs = now.toEpochMilli(),
                appliedAtEpochMs = null
            ))
        }
    }

    internal suspend fun aiSource(itemId: String, generation: Long): InboxAiSource? =
        guarded(generation) { readAiSource(itemId) }

    private suspend fun readAiSource(itemId: String): InboxAiSource? {
        val item = store.getItem(itemId) ?: return null
        if (item.status != InboxItemStatus.PENDING.name && item.status != InboxItemStatus.PARSE_FAILED.name) return null
        val proposals = store.getProposals(itemId)
        if (proposals.any { it.status == InboxProposalStatus.APPLIED }) return null
        val text = loadExtraction(item, blobStore, scope)?.takeIf { it.plainText.isNotBlank() } ?: return null
        val date = item.referenceDateIso?.let(LocalDate::parse)
        val context = buildParseContext(date, Instant.ofEpochMilli(item.receivedAtEpochMs)) ?: return null
        return InboxAiSource(item, text, context, proposals.map { it.entity })
    }

    internal suspend fun mergeAi(
        source: InboxAiSource,
        generation: Long,
        parserId: String,
        actions: List<ProposedAction>
    ): Int? = guarded(generation) {
        val item = source.item
        if (readAiSource(item.id) != source) return@guarded null
        require(actions.all { it.generation == ProposalGeneration.MODEL_GENERATED })
        val known = source.proposals.mapTo(mutableSetOf()) { it.fingerprint }
        val now = clock()
        insertCandidates(item.id, parserId, actions, now, known)
        val added = store.getProposals(item.id).size - source.proposals.size
        if (added > 0) store.updateItemStatus(item.id, InboxItemStatus.PENDING, item.parserError, now)
        added
    }

    internal suspend fun withdrawAi(itemId: String, proposalId: String, generation: Long): Boolean =
        guarded(generation) { store.withdrawModelProposal(itemId, proposalId, clock()) } == true

    private suspend fun buildParseContext(referenceDate: LocalDate?, now: Instant): ParseContext? {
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

    private suspend fun failItem(itemId: String, reasonKind: String, detailJson: String? = null): InboxIngestOutcome {
        val safe = if (detailJson != null) "$reasonKind:$detailJson" else reasonKind
        store.updateItemStatus(itemId, InboxItemStatus.PARSE_FAILED, safe, clock())
        return InboxIngestOutcome.ParseFailed(itemId, reasonKind)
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
