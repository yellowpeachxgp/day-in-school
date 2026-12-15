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
            val indexedPageIndex = hit.document.facets["pageIndex"]?.toIntOrNull()
                ?.takeIf { hit.document.type == EntityType.COURSE_MATERIAL_PAGE }
            // 旧版可能留下待确认的正文页索引。知识空间查询按当前资料快照过滤。
            val awaitingConfirmation = material.extraction?.confirmationState == ExtractionConfirmationState.UNCONFIRMED
            if (awaitingConfirmation && hit.document.type == EntityType.COURSE_MATERIAL_PAGE) continue
            val extractionLines = material.extraction?.takeUnless { awaitingConfirmation }
                ?.let { readExtractionLines(it.blobId) }.orEmpty()
            val located = locateLine(extractionLines, text, indexedPageIndex)
            val bodyPageMatches = indexedPageIndex != null && pageMatchesLines(extractionLines, text, indexedPageIndex)
            // 页文档只有正文证据 verified 后才能作为页结果；title/alias/code 命中统一由材料级文档表达。
            if (hit.document.type == EntityType.COURSE_MATERIAL_PAGE && located == null && !bodyPageMatches) {
                continue
            }
            val pageSnippet = if (located == null && bodyPageMatches) {
                makePageSnippet(extractionLines, text, indexedPageIndex)
            } else {
                null
            }
            val snippet = located?.text?.let { makeSnippet(it, text) }
                ?: pageSnippet
                ?: if (bodyPageMatches || (hit.document.type == EntityType.COURSE_MATERIAL && hit.channel == SearchHitChannel.BODY)) {
                    hit.snippet
                } else {
                    listOfNotNull(material.title, material.fileName, material.course.courseName, material.note).joinToString(" · ").take(180)
                }
            results += KnowledgeSearchHit(
                materialId = material.id,
                title = material.title,
                course = material.course,
                kind = material.kind,
                pageIndex = when {
                    located != null -> located.pageIndex
                    bodyPageMatches -> indexedPageIndex
                    else -> null
                },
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
        return withoutRedundantMetadata.distinctBy { listOf(it.materialId, it.pageIndex, it.lineIndex).joinToString("/") }.take(limit)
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

    private fun pageMatchesLines(lines: List<KnowledgeTextLine>, query: String, pageIndex: Int?): Boolean {
        if (lines.isEmpty()) return false
        val units = queryUnits(query)
        if (units.isEmpty()) return false
        val normalizedPageText = lines
            .filter { pageIndex == null || it.pageIndex == pageIndex }
            .joinToString(" ") { it.text }
            .let(SearchTextNormalizer::normalizePlain)
        return normalizedPageText.isNotBlank() && units.mapIndexed { index, unit ->
            unitMatchesNormalizedText(normalizedPageText, unit, isQueryTail = index == units.lastIndex)
        }.all { it }
    }

    private fun locateLine(lines: List<KnowledgeTextLine>, query: String, pageIndex: Int?): KnowledgeTextLine? {
        if (lines.isEmpty()) return null
        val units = queryUnits(query)
        fun matches(line: KnowledgeTextLine): Boolean {
            val normalized = SearchTextNormalizer.normalizePlain(line.text)
            return units.mapIndexed { index, unit ->
                unitMatchesNormalizedText(normalized, unit, isQueryTail = index == units.lastIndex)
            }.all { it }
        }
        return lines.firstOrNull { (pageIndex == null || it.pageIndex == pageIndex) && matches(it) }
    }

    private fun makePageSnippet(lines: List<KnowledgeTextLine>, query: String, pageIndex: Int?): String? {
        val units = queryUnits(query)
        val pageLines = lines.filter { pageIndex == null || it.pageIndex == pageIndex }.sortedWith(
            compareBy<KnowledgeTextLine> { it.pageIndex }.thenBy { it.lineIndex }
        )
        if (pageLines.isEmpty() || units.isEmpty()) return null
        val matchingLines = mutableListOf<KnowledgeTextLine>()
        units.forEachIndexed { index, unit ->
            val matched = pageLines.firstOrNull { line ->
                unitMatchesNormalizedText(
                    SearchTextNormalizer.normalizePlain(line.text),
                    unit,
                    isQueryTail = index == units.lastIndex
                )
            }
            if (matched != null && matched !in matchingLines) matchingLines += matched
        }
        val selected = if (matchingLines.isNotEmpty()) matchingLines.take(3) else pageLines.take(2)
        return selected.joinToString(" … ") { makeSnippet(it.text, query) }.take(240).ifBlank { null }
    }

    private fun queryUnits(query: String): List<String> =
        SearchTextNormalizer.normalizePlain(query).split(' ').filter { it.isNotBlank() }

    private fun unitMatchesNormalizedText(normalizedText: String, unit: String, isQueryTail: Boolean): Boolean {
        // 含 CJK 的查询片必须保持原字符连续性。token 流只保留 token 顺序，无法区分
        // "CPU缓存" 与 "CPU、缓存"；这里用 normalized plain text 防止跨标点/行边界假命中。
        // 单字 CJK fallback 也按原文子串定位，因为索引层本来就用 normalizedText fallback。
        if (unit.any(::isCjkCharacter)) {
            if (unit.all(::isCjkCharacter)) return normalizedText.contains(unit)
            val startsWithNonCjkWord = !isCjkCharacter(unit.first())
            val endsWithNonCjkWord = !isCjkCharacter(unit.last())
            val tailPrefixRunLength = trailingNonCjkWordRunLength(unit)
            var mixedIndex = normalizedText.indexOf(unit)
            while (mixedIndex >= 0) {
                val mixedEnd = mixedIndex + unit.length
                // 只在匹配片自身以非 CJK 词开头/结尾时检查该侧嵌入；CJK 与非 CJK 相邻本来就是
                // Vault 混合脚本分词边界，不能把 CPU缓存RAM 误判成一个英文词。
                val leftEmbedded = startsWithNonCjkWord && mixedIndex > 0 &&
                    isNonCjkWordContinuationCharacter(normalizedText[mixedIndex - 1])
                val rightEmbedded = endsWithNonCjkWord && mixedEnd < normalizedText.length &&
                    isNonCjkWordContinuationCharacter(normalizedText[mixedEnd])
                val allowsTailPrefixContinuation = isQueryTail && tailPrefixRunLength >= 3
                if (!leftEmbedded && (!rightEmbedded || allowsTailPrefixContinuation)) return true
                mixedIndex = normalizedText.indexOf(unit, mixedIndex + 1)
            }
            return false
        }
        var index = normalizedText.indexOf(unit)
        while (index >= 0) {
            val end = index + unit.length
            val leftBoundary = index == 0 ||
                normalizedText[index - 1].isWhitespace() ||
                isCjkCharacter(normalizedText[index - 1])
            val rightBoundary = end == normalizedText.length ||
                normalizedText[end].isWhitespace() ||
                isCjkCharacter(normalizedText[end])
            val tailPrefixContinuation = isQueryTail &&
                unit.length >= 3 &&
                end < normalizedText.length &&
                isWordContinuationCharacter(normalizedText[end])
            if (leftBoundary && (rightBoundary || tailPrefixContinuation)) return true
            index = normalizedText.indexOf(unit, index + 1)
        }
        return false
    }

    private fun trailingNonCjkWordRunLength(unit: String): Int {
        var length = 0
        var index = unit.length
        while (index > 0) {
            val char = unit[index - 1]
            if (isCjkCharacter(char) || !isWordContinuationCharacter(char)) break
            length++
            index--
        }
        return length
    }

    private fun isWordContinuationCharacter(char: Char): Boolean {
        val type = Character.getType(char.code)
        return char.isLetterOrDigit() || char == '_' ||
            type == Character.NON_SPACING_MARK.toInt() ||
            type == Character.COMBINING_SPACING_MARK.toInt() ||
            type == Character.ENCLOSING_MARK.toInt()
    }

    private fun isNonCjkWordContinuationCharacter(char: Char): Boolean =
        !isCjkCharacter(char) && isWordContinuationCharacter(char)

    private fun isCjkCharacter(char: Char): Boolean = when (Character.UnicodeScript.of(char.code)) {
        Character.UnicodeScript.HAN,
        Character.UnicodeScript.HIRAGANA,
        Character.UnicodeScript.KATAKANA,
        Character.UnicodeScript.HANGUL -> true
        else -> false
    }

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
