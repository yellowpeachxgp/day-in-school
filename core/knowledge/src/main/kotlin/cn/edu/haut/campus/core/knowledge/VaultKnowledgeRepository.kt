package cn.edu.haut.campus.core.knowledge

import androidx.room.withTransaction
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SnapshotCompleteness
import cn.edu.haut.campus.core.model.SourceRef
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.core.model.json.JsonValue
import cn.edu.haut.campus.core.textextract.ExtractionConfirmationState
import cn.edu.haut.campus.core.textextract.TextExtractionContext
import cn.edu.haut.campus.core.textextract.TextExtractPort
import cn.edu.haut.campus.core.timeline.BusyLevel
import cn.edu.haut.campus.core.timeline.EventStatus
import cn.edu.haut.campus.core.timeline.PersonalEventDraft
import cn.edu.haut.campus.core.timeline.TimelineEventId
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.core.timeline.TimelineTimeSemantics
import cn.edu.haut.campus.core.vault.EntityWriter
import cn.edu.haut.campus.core.vault.RoomPersonalEventStore
import cn.edu.haut.campus.core.vault.RoomSearchIndex
import cn.edu.haut.campus.core.vault.SearchHitChannel
import cn.edu.haut.campus.core.vault.SearchQuery
import cn.edu.haut.campus.core.vault.SearchTextNormalizer
import cn.edu.haut.campus.core.vault.VaultBlobStore
import java.io.BufferedOutputStream
import java.io.OutputStream
import java.time.Instant
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/** W3-04 Vault 实现：结构 metadata 走版本化 blob，原文走 blob_store，正文索引复用 search_docs/FTS。 */
class VaultKnowledgeRepository internal constructor(
    private val database: HautDatabase,
    private val scope: SchoolAccountScope,
    private val blobStore: VaultBlobStore,
    private val searchIndex: RoomSearchIndex,
    private val searchProjector: KnowledgeSearchProjector,
    private val writer: EntityWriter,
    private val materialDocuments: VersionedBlobDocumentStore,
    private val reviewDocuments: VersionedBlobDocumentStore,
    private val personalEventStore: RoomPersonalEventStore,
    private val textExtractor: TextExtractPort,
    private val clock: () -> Instant = Instant::now,
    private val writeGroupIdGenerator: () -> String = { UUID.randomUUID().toString() },
    private val ownedCloseables: List<AutoCloseable> = emptyList()
) : KnowledgeRepository {

    override fun close() {
        ownedCloseables.forEach { it.close() }
    }

    override suspend fun archiveMaterial(
        request: ArchiveMaterialRequest,
        actor: Actor,
        commitPermit: ArchiveCommitPermit?
    ): CourseMaterial {
        requireScope(request.scope)
        val extraction = prepareExtraction(
            request = request,
            extractor = textExtractor,
            context = TextExtractionContext(scope = scope, sourceRecordId = request.fileName, extractedAt = clock())
        )
        val contentSha256 = sha256Hex(request.contentBytes)
        if (commitPermit == null) return writeArchive(request, actor, extraction, contentSha256)

        // 内层 journal 的成功仍属暂存，资料、Blob、索引和 Outbox 一起等待外层事务。
        return database.withTransaction {
            val material = writeArchive(request, actor, extraction, contentSha256)
            val transaction = currentCoroutineContext()
            var approved: CourseMaterial? = null
            commitPermit.authorize {
                transaction.ensureActive()
                approved = material
            }
            // 撤权先于许可则不能成功返回。许可已发放后的 Room 提交 I/O 不占用会话锁。
            approved ?: throw CancellationException("课程资料归档提交许可未授予")
        }
    }

    private suspend fun writeArchive(
        request: ArchiveMaterialRequest,
        actor: Actor,
        extraction: PreparedExtraction?,
        contentSha256: String
    ): CourseMaterial {
        val previousId = stableMaterialId(
            listOf(
                scope.schoolId.value,
                scope.accountId.value,
                scope.profileId.value,
                request.course.courseId,
                request.course.teachingWeek.toString(),
                request.kind.name,
                contentSha256
            ).joinToString("|")
        )
        // 旧版未编码学期。原学期继续使用旧键，其他学期不得覆盖旧版的原件或截止事件。
        val term = request.course.termId
        val materialId = if (getMaterial(scope, previousId)?.course?.termId == term) {
            previousId
        } else {
            stableMaterialId("course-term-v2|$previousId|$term")
        }
        val existing = getMaterial(scope, materialId)
        require(existing == null || existing.course.termId == term)
        val now = clock()
        val eventId = request.assignmentDueAt?.let { assignmentEventId(materialId) }
        val ref = EntityRef(EntityType.COURSE_MATERIAL, materialId, scope)
        val writeGroupId = "knowledge-material-" + writeGroupIdGenerator()
        return writer.write(
            ref = ref,
            actor = actor,
            actorDetail = "knowledge-material-archive",
            writeGroupId = writeGroupId
        ) {
            val rawBytes = request.contentBytes.copyOf()
            val rawRef = try {
                blobStore.put(content = rawBytes, mimeType = RAW_CONTENT_MIME, scope = scope, owner = null)
            } finally {
                rawBytes.fill(0)
            }
            var extractionSummary: MaterialExtraction? = null
            if (extraction != null) {
                val extractionBytes = canonicalJson(encodeExtractionPayload(extraction.payload)).toByteArray(Charsets.UTF_8)
                val extractionRef = try {
                    require(extractionBytes.size <= MAX_EXTRACTION_PAYLOAD_BYTES) {
                        "抽取文本 payload 超过本地索引安全上限，请拆分资料后重试"
                    }
                    blobStore.put(
                        content = extractionBytes,
                        mimeType = EXTRACTION_MIME,
                        scope = scope,
                        owner = null
                    )
                } finally {
                    extractionBytes.fill(0)
                }
                extractionSummary = MaterialExtraction(
                    blobId = extractionRef.blobId,
                    sourceKind = extraction.sourceKind,
                    plainTextSha256 = extraction.plainTextSha256,
                    lineCount = extraction.payload.lines.size,
                    pageCount = extraction.pageCount,
                    confirmationState = extraction.confirmationState,
                    engineName = extraction.engineName,
                    warnings = extraction.warnings
                )
            }
            val provenance = DataProvenance(
                providerId = "local-knowledge",
                schoolId = scope.schoolId,
                accountId = scope.accountId,
                sourceSystem = "user-material-import",
                sourceRecordId = materialId,
                fetchedAt = now,
                completeness = SnapshotCompleteness.COMPLETE,
                trust = VerificationLevel.SOURCE_CONFIRMED,
                schemaVersion = 1,
                contentRevision = contentSha256
            )
            val material = CourseMaterial(
                id = materialId,
                scope = scope,
                course = request.course,
                kind = request.kind,
                title = request.title,
                note = request.note,
                fileName = request.fileName,
                mimeType = request.mimeType,
                contentBlobId = rawRef.blobId,
                contentSha256 = contentSha256,
                byteCount = request.contentBytes.size.toLong(),
                extraction = extractionSummary,
                assignment = request.assignmentDueAt?.let { dueAt ->
                    AssignmentDeadline(dueAt = dueAt, zone = request.deadlineZone, timelineEventId = eventId)
                },
                provenance = provenance,
                revision = (existing?.revision ?: 0L) + 1L,
                createdAt = existing?.createdAt ?: now,
                updatedAt = now
            )
            materialDocuments.writeDocument(materialId, encodeCourseMaterialDocument(material))
            searchProjector.replace(existing, material, extraction?.payload?.lines)
            reconcileDeadline(existing, material, actor, writeGroupId)
            material
        }
    }

    override suspend fun getMaterial(scope: SchoolAccountScope, materialId: String): CourseMaterial? {
        requireScope(scope)
        return materialDocuments.readScopedMaterial(materialId, scope)
    }

    override suspend fun readMaterialContent(scope: SchoolAccountScope, materialId: String): ByteArray? {
        val material = getMaterial(scope, materialId) ?: return null
        return readVerifiedOriginal(material)
    }

    private suspend fun readVerifiedOriginal(material: CourseMaterial): ByteArray? {
        val bytes = blobStore.get(material.contentBlobId, material.scope)
            ?.takeIf { it.ref.sha256 == material.contentSha256 }
            ?.content() ?: return null
        if (sha256Hex(bytes) == material.contentSha256) return bytes
        bytes.fill(0)
        return null
    }

    override suspend fun listMaterials(scope: SchoolAccountScope, courseId: String?, teachingWeek: Int?): List<CourseMaterial> {
        requireScope(scope)
        // 同档重开仍使用同一个 Room 实例。目录事务等前面的归档成功或回滚，再读一致快照。
        val documents = database.withTransaction { materialDocuments.listDocuments() }
        return documents.values.mapNotNull(::decodeCourseMaterialDocument)
            .filter { it.scope == scope }
            .filter { courseId == null || it.course.courseId == courseId }
            .filter { teachingWeek == null || it.course.teachingWeek == teachingWeek }
            .sortedWith(compareBy<CourseMaterial> { it.course.courseName }.thenBy { it.course.teachingWeek }.thenBy { it.title })
    }

    override suspend fun searchMaterials(
        scope: SchoolAccountScope,
        text: String,
        courseId: String?,
        teachingWeek: Int?,
        limit: Int
    ): List<KnowledgeSearchHit> = search(scope, text, courseId, teachingWeek, limit, null, false)

    override suspend fun searchWithinCourse(
        scope: SchoolAccountScope,
        text: String,
        courseId: String,
        termId: String?,
        teachingWeek: Int?,
        limit: Int
    ): List<KnowledgeSearchHit> = search(scope, text, courseId, teachingWeek, limit, termId, true)

    private suspend fun search(
        scope: SchoolAccountScope,
        text: String,
        courseId: String?,
        teachingWeek: Int?,
        limit: Int,
        termId: String?,
        exactTerm: Boolean
    ): List<KnowledgeSearchHit> {
        requireScope(scope)
        require(limit in 1..50) { "知识搜索 limit 必须在 1..50" }
        if (text.isBlank()) return emptyList()
        val facetFilters = buildMap {
            courseId?.let { put("courseId", it) }
            teachingWeek?.let { put("teachingWeek", it.toString()) }
        }
        val page = searchIndex.query(
            scope = scope,
            q = SearchQuery(
                scope = scope,
                text = text,
                types = setOf(EntityType.COURSE_MATERIAL, EntityType.COURSE_MATERIAL_PAGE),
                facetEquals = facetFilters,
                termId = termId,
                limit = (limit * 4).coerceAtMost(100)
            )
        )
        val results = mutableListOf<KnowledgeSearchHit>()
        for (hit in page.hits) {
            val materialId = hit.document.facets["materialId"] ?: continue
            val material = getMaterial(scope, materialId) ?: continue
            if (courseId != null && material.course.courseId != courseId) continue
            if (exactTerm && material.course.termId != termId) continue
            if (teachingWeek != null && material.course.teachingWeek != teachingWeek) continue
            val facets = hit.document.facets
            if (facets["materialRevision"]?.let { it.toLongOrNull() != material.revision } == true) continue
            val body = hit.document.type == EntityType.COURSE_MATERIAL_PAGE
            val indexedPageIndex = if (body) {
                facets["pageIndex"]?.toIntOrNull()?.takeIf { it >= 0 } ?: continue
            } else null
            val partIndex = if (body && "partIndex" in facets) {
                facets["partIndex"]?.toIntOrNull()?.takeIf { it >= 0 } ?: continue
            } else null
            // 元数据命中不能借用其他页的文字。正文只在这次命中的已确认页和分块内核对。
            val pageLines = if (body) {
                val extraction = material.extraction ?: continue
                if (extraction.confirmationState != ExtractionConfirmationState.USER_CONFIRMED) continue
                readExtractionLines(extraction.blobId).filter { it.pageIndex == indexedPageIndex }.sortedBy { it.lineIndex }
            } else emptyList()
            val passage = if (body) {
                locateKnowledgePassages(pageLines, text, partIndex).firstOrNull() ?: continue
            } else null
            val located = passage?.rows?.singleOrNull()?.let(pageLines::get)
            val snippet = when {
                passage != null -> passage.rows.take(3).joinToString(" … ") { makeSnippet(pageLines[it].text, text) }.take(240)
                hit.channel == SearchHitChannel.BODY -> hit.snippet
                else -> listOfNotNull(material.title, material.fileName, material.course.courseName, material.note)
                    .joinToString(" · ").take(180)
            }
            results += KnowledgeSearchHit(
                materialId = material.id,
                title = material.title,
                course = material.course,
                kind = material.kind,
                pageIndex = indexedPageIndex,
                partIndex = partIndex,
                materialRevision = material.revision,
                lineIndex = located?.lineIndex,
                snippet = snippet,
                bounds = located?.bounds,
                coordinateSpace = located?.coordinateSpace,
                confirmationState = material.extraction?.confirmationState,
                updatedAt = material.updatedAt
            )
        }
        val withoutRedundantMetadata = results.groupBy { it.materialId }.values.flatMap { materialHits ->
            if (materialHits.any { it.pageIndex != null }) materialHits.filter { it.pageIndex != null } else materialHits.take(1)
        }
        return withoutRedundantMetadata.distinctBy { listOf(it.materialId, it.pageIndex, it.partIndex, it.lineIndex) }.take(limit)
    }

    override suspend fun readExtractionLines(
        scope: SchoolAccountScope,
        materialId: String,
        pageIndex: Int?
    ): List<KnowledgeTextLine> {
        requireScope(scope)
        require(pageIndex == null || pageIndex >= 0) { "pageIndex 不能为负" }
        val material = getMaterial(scope, materialId) ?: return emptyList()
        val extraction = material.extraction ?: return emptyList()
        return readExtractionLines(extraction.blobId)
            .filter { pageIndex == null || it.pageIndex == pageIndex }
            .sortedWith(compareBy<KnowledgeTextLine> { it.pageIndex }.thenBy { it.lineIndex })
    }

    override suspend fun setExtractionConfirmed(
        scope: SchoolAccountScope,
        materialId: String,
        confirmed: Boolean,
        actor: Actor,
        expectedMaterial: CourseMaterial?
    ): CourseMaterial {
        requireScope(scope)
        val nextState = if (confirmed) ExtractionConfirmationState.USER_CONFIRMED else ExtractionConfirmationState.UNCONFIRMED
        val ref = EntityRef(EntityType.COURSE_MATERIAL, materialId, scope)
        return writer.write(ref = ref, actor = actor, actorDetail = "knowledge-extraction-confirmation") {
            val existing = requireNotNull(getMaterial(scope, materialId)) { "课程资料已不存在" }
            check(expectedMaterial == null || existing == expectedMaterial) { "课程资料已变更，请重新核对" }
            val extraction = requireNotNull(existing.extraction) { "课程资料没有可确认的抽取结果" }
            if (extraction.confirmationState == nextState) return@write existing
            val lines = readExtractionLines(extraction.blobId)
            if (confirmed) {
                check(lines.size == extraction.lineCount) { "资料抽取结果不完整" }
                check(lines.any { it.text.isNotBlank() } || (expectedMaterial != null && existing.isPdfOriginal)) {
                    "课程资料没有可确认的抽取行"
                }
                if (expectedMaterial != null) {
                    checkNotNull(readVerifiedOriginal(existing)) { "资料原件已变更或不可读" }.fill(0)
                }
            }
            val updated = existing.copy(
                extraction = extraction.copy(confirmationState = nextState),
                revision = existing.revision + 1L,
                updatedAt = clock()
            )
            materialDocuments.writeDocument(materialId, encodeCourseMaterialDocument(updated))
            searchProjector.replace(existing, updated, lines)
            updated
        }
    }

    override suspend fun upsertReviewTask(task: ReviewTask, actor: Actor): ReviewTask {
        requireScope(task.scope)
        val existingDocument = reviewDocuments.readDocument(task.id)
        val existing = existingDocument?.let(::decodeReviewTaskDocument)
        require(task.revision == (existing?.revision ?: 0L) + 1L) { "复习任务 revision 必须单调递增" }
        val writeGroupId = "knowledge-review-task-" + writeGroupIdGenerator()
        return writer.write(
            ref = task.ref,
            actor = actor,
            actorDetail = "knowledge-review-task-upsert",
            writeGroupId = writeGroupId
        ) {
            check(reviewDocuments.readDocument(task.id) == existingDocument) { "复习任务已变更，请刷新再试" }
            reviewDocuments.writeDocument(task.id, encodeReviewTaskDocument(task))
            reconcileReviewSchedule(existing, task, actor, writeGroupId)
            task
        }
    }

    override suspend fun listReviewTasks(scope: SchoolAccountScope, courseId: String?, state: ReviewTaskState?): List<ReviewTask> {
        requireScope(scope)
        return reviewDocuments.listDocuments().values.mapNotNull(::decodeReviewTaskDocument)
            .filter { courseId == null || it.course.courseId == courseId }
            .filter { state == null || it.state == state }
            .sortedWith(compareBy<ReviewTask> { it.dueAt ?: Instant.MAX }.thenBy { it.title })
    }

    override suspend fun exportCoursePackage(
        scope: SchoolAccountScope,
        courseId: String,
        output: OutputStream,
        teachingWeeks: Set<Int>
    ): KnowledgeExportSummary {
        requireScope(scope)
        val materials = listMaterials(scope, courseId).filter { teachingWeeks.isEmpty() || it.course.teachingWeek in teachingWeeks }
        return writePackage(courseId, output, teachingWeeks, materials)
    }

    override suspend fun exportTermPackage(
        scope: SchoolAccountScope,
        course: CourseAssociation,
        output: OutputStream
    ): KnowledgeExportSummary {
        val materials = listMaterials(scope, course.courseId).filter { it.course.termId == course.termId }
        return writePackage(course.courseId, output, emptySet(), materials)
    }

    private suspend fun writePackage(
        courseId: String,
        output: OutputStream,
        teachingWeeks: Set<Int>,
        materials: List<CourseMaterial>
    ): KnowledgeExportSummary {
        var fileCount = 0
        ZipOutputStream(BufferedOutputStream(output)).use { zip ->
            val manifest = jsonObjectOf(
                "format" to JsonValue.Str(EXPORT_FORMAT),
                "exportedAt" to JsonValue.Str(clock().toString()),
                "courseId" to JsonValue.Str(courseId),
                "teachingWeeks" to JsonValue.Arr(teachingWeeks.sorted().map { JsonValue.Num(it.toString()) }),
                "materials" to JsonValue.Arr(materials.map(::encodeCourseMaterialDocument))
            )
            zip.putNextEntry(ZipEntry("manifest.json"))
            zip.write(canonicalJson(manifest).toByteArray(Charsets.UTF_8))
            zip.closeEntry()
            materials.forEach { material ->
                currentCoroutineContext().ensureActive()
                val content = readVerifiedOriginal(material)
                    ?: throw IllegalStateException("导出中止：资料原文 blob 缺失: " + material.id)
                zip.putNextEntry(ZipEntry("materials/" + material.id + "/" + safeExportFileName(material.fileName, "material.bin")))
                try {
                    zip.write(content)
                } finally {
                    content.fill(0)
                }
                zip.closeEntry()
                fileCount++
                material.extraction?.let { extraction ->
                    val extracted = blobStore.get(extraction.blobId, scope)
                        ?: throw IllegalStateException("导出中止：抽取 payload blob 缺失: " + material.id)
                    zip.putNextEntry(ZipEntry("extractions/" + material.id + ".json"))
                    zip.write(extracted.content())
                    zip.closeEntry()
                    fileCount++
                }
            }
        }
        return KnowledgeExportSummary(
            format = EXPORT_FORMAT,
            materialCount = materials.size,
            fileCount = fileCount,
            courseId = courseId
        )
    }

    private suspend fun reconcileDeadline(oldMaterial: CourseMaterial?, material: CourseMaterial, actor: Actor, writeGroupId: String) {
        val assignment = material.assignment
        if (assignment == null) {
            val staleEventId = oldMaterial?.assignment?.timelineEventId
                ?: oldMaterial?.assignment?.let { assignmentEventId(material.id) }
            if (staleEventId != null) {
                personalEventStore.delete(
                    id = staleEventId,
                    actor = actor,
                    writeGroupId = writeGroupId,
                    source = SourceRef(material.ref, material.provenance)
                )
            }
            return
        }
        val materialRef = material.ref
        val courseRef = material.course.courseRef(scope)
        val eventId = assignment.timelineEventId ?: assignmentEventId(material.id)
        personalEventStore.upsert(
            PersonalEventDraft(
                id = eventId,
                scope = scope,
                kind = TimelineKind.TASK_DUE,
                title = ("作业截止：" + material.title).take(256),
                note = material.note,
                start = assignment.dueAt,
                end = null,
                timeSemantics = TimelineTimeSemantics.DEADLINE,
                zone = assignment.zone,
                status = EventStatus.SCHEDULED,
                busy = BusyLevel.FREE,
                termId = material.course.termId,
                provenance = material.provenance,
                sourceEntity = materialRef,
                links = listOf(materialRef, courseRef).distinct()
            ),
            actor = actor,
            writeGroupId = writeGroupId
        )
    }

    /** 复习任务文档是复习块的权威状态；personal_events 只是其 Timeline 投影，重排/撤销都按同一 writeGroup 因果联动。 */
    private suspend fun reconcileReviewSchedule(
        oldTask: ReviewTask?,
        task: ReviewTask,
        actor: Actor,
        writeGroupId: String
    ) {
        val oldBlocks = oldTask?.schedule?.blocks.orEmpty()
        val newBlocks = task.schedule?.blocks.orEmpty()
        val newEventIds = newBlocks.mapTo(linkedSetOf()) { it.timelineEventId }
        newBlocks.sortedWith(compareBy<ReviewBlock> { it.start }.thenBy { it.repetitionIndex }).forEach { block ->
            upsertReviewBlockEvent(task, block, actor, writeGroupId)
        }
        oldBlocks.forEach { oldBlock ->
            if (oldBlock.timelineEventId !in newEventIds) {
                personalEventStore.delete(
                    id = oldBlock.timelineEventId,
                    actor = actor,
                    writeGroupId = writeGroupId,
                    source = SourceRef(task.ref, reviewScheduleProvenance(task, oldBlock.id))
                )
            }
        }
    }

    private suspend fun upsertReviewBlockEvent(
        task: ReviewTask,
        block: ReviewBlock,
        actor: Actor,
        writeGroupId: String
    ) {
        val schedule = task.schedule ?: return
        val provenance = reviewScheduleProvenance(task, block.id)
        val courseRef = task.course.courseRef(scope)
        val materialRef = task.materialId?.let { EntityRef(EntityType.COURSE_MATERIAL, it, scope) }
        val titlePrefix = when (block.state) {
            ReviewBlockState.PLANNED -> "复习"
            ReviewBlockState.DONE -> "复习完成"
            ReviewBlockState.MISSED -> "漏复习"
        }
        val noteParts = listOfNotNull(
            task.note?.takeIf { it.isNotBlank() },
            "课程：" + task.course.courseName,
            "第 " + block.repetitionIndex + " 次间隔复习"
        )
        personalEventStore.upsert(
            PersonalEventDraft(
                id = block.timelineEventId,
                scope = scope,
                kind = TimelineKind.REVIEW_BLOCK,
                title = (titlePrefix + "：" + task.title).take(256),
                note = noteParts.joinToString("\n").takeIf { it.isNotBlank() },
                start = block.start,
                end = block.end,
                timeSemantics = TimelineTimeSemantics.TIMED,
                zone = schedule.zone,
                status = if (block.state == ReviewBlockState.DONE) EventStatus.DONE else EventStatus.SCHEDULED,
                busy = BusyLevel.BUSY,
                termId = task.course.termId,
                provenance = provenance,
                sourceEntity = task.ref,
                links = listOfNotNull(task.ref, courseRef, materialRef).distinct()
            ),
            actor = actor,
            writeGroupId = writeGroupId
        )
    }

    private fun reviewScheduleProvenance(task: ReviewTask, sourceRecordId: String): DataProvenance = DataProvenance(
        providerId = "local-review-scheduler",
        schoolId = scope.schoolId,
        accountId = scope.accountId,
        sourceSystem = "spaced-repetition-solver",
        sourceRecordId = sourceRecordId,
        fetchedAt = task.updatedAt,
        completeness = SnapshotCompleteness.COMPLETE,
        trust = VerificationLevel.UNVERIFIED,
        schemaVersion = 1,
        contentRevision = task.schedule?.let { "plan-" + it.planRevision }
    )

    private suspend fun readExtractionLines(blobId: String): List<KnowledgeTextLine> =
        searchProjector.readExtractionLines(blobId)

    private fun makeSnippet(text: String, query: String): String {
        val normalizedText = SearchTextNormalizer.normalizePlain(text)
        val firstUnit = SearchTextNormalizer.normalizePlain(query).split(' ').firstOrNull { it.isNotBlank() }.orEmpty()
        val index = if (firstUnit.isEmpty()) -1 else normalizedText.indexOf(firstUnit)
        if (text.length <= 180 || index < 0) return text.replace(Regex("""\s+"""), " ").take(180)
        val ratio = index.toDouble() / normalizedText.length.coerceAtLeast(1)
        val start = (text.length * ratio).toInt().coerceIn(0, (text.length - 120).coerceAtLeast(0))
        return text.substring(start, (start + 180).coerceAtMost(text.length)).replace(Regex("""\s+"""), " ")
    }

    private fun requireScope(candidate: SchoolAccountScope) {
        require(candidate == scope) { "KnowledgeRepository 只能访问本 profile scope" }
    }

    companion object {
        const val RAW_CONTENT_MIME = "application/octet-stream"
        const val EXTRACTION_MIME = "application/vnd.dis.knowledge-extraction+json"
        const val MAX_EXTRACTION_PAYLOAD_BYTES = 7 * 1024 * 1024
        const val EXPORT_FORMAT = "dis-course-knowledge/v1"
        fun assignmentEventId(materialId: String): TimelineEventId = TimelineEventId("personal:knowledge-assignment-" + materialId)
    }
}
