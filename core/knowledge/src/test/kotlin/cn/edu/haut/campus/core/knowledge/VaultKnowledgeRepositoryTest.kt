package cn.edu.haut.campus.core.knowledge

import androidx.room.Room
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.Actor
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
import cn.edu.haut.campus.core.timeline.EventStatus
import cn.edu.haut.campus.core.timeline.PersonalTimelineSource
import cn.edu.haut.campus.core.timeline.TimeWindow
import cn.edu.haut.campus.core.timeline.TimelineKind
import cn.edu.haut.campus.core.timeline.TimelineTimeSemantics
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.ZoneId
import java.util.zip.ZipInputStream
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class VaultKnowledgeRepositoryTest {
    private lateinit var database: HautDatabase
    private lateinit var repository: KnowledgeRepository
    private lateinit var extractor: FakeTextExtractPort
    private var now: Instant = Instant.parse("2026-03-01T08:00:00Z")

    private val scope = SchoolAccountScope(
        schoolId = SchoolId("haut"),
        accountId = AccountId("acct_knowledge"),
        profileId = ProfileId("prof_knowledge")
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
        database = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            HautDatabase::class.java
        ).allowMainThreadQueries().build()
        extractor = FakeTextExtractPort(scope)
        repository = KnowledgeRuntimeFactory.create(database, scope, extractor, clock = { now })
    }

    @After
    fun tearDown() {
        repository.close()
        database.close()
    }

    @Test
    fun archiveNotePersistsVaultDocumentsIndexesChineseTextAndExportsZip() = runBlocking {
        val content = "第一章 矩阵\n矩阵的秩与初等变换\n作业：第 3 题".toByteArray(Charsets.UTF_8)
        val material = repository.archiveMaterial(
            ArchiveMaterialRequest(
                scope = scope,
                course = course,
                kind = CourseMaterialKind.NOTE,
                title = "线代第七周笔记",
                note = "课堂整理",
                fileName = "week7.txt",
                mimeType = "text/plain",
                contentBytes = content
            )
        )

        assertEquals(1L, material.revision)
        assertEquals(ExtractionConfirmationState.USER_CONFIRMED, material.extraction?.confirmationState)
        assertTrue(database.vaultDao().countBlobStore() >= 2)
        assertEquals(1, database.vaultDao().countEntityJournal())
        assertEquals(1, database.vaultDao().countDomainOutbox())

        val hits = repository.searchMaterials(scope, "矩阵")
        assertEquals(1, hits.size)
        assertEquals(material.id, hits[0].materialId)
        assertEquals(0, hits[0].pageIndex)
        assertEquals(KnowledgeCoordinateSpace.TEXT_LINE, hits[0].coordinateSpace)
        assertTrue(hits[0].snippet.contains("矩阵"))

        val output = ByteArrayOutputStream()
        val summary = repository.exportCoursePackage(scope, course.courseId, output)
        assertEquals(2, summary.fileCount)
        val entries = zipEntries(output.toByteArray())
        assertTrue(entries.contains("manifest.json"))
        assertTrue(entries.any { it.startsWith("materials/" + material.id + "/") })
        assertTrue(entries.contains("extractions/" + material.id + ".json"))
    }

    @Test
    fun selectedPackageKeepsOnlyChosenDocumentsInTheSameWeekAndTerm() = runBlocking {
        suspend fun save(title: String, owner: CourseAssociation) = repository.archiveMaterial(
            ArchiveMaterialRequest(scope, owner, CourseMaterialKind.NOTE, title, null,
                "$title.txt", "text/plain", title.toByteArray())
        )
        val chosen = save("矩阵", course)
        save("行列式", course)
        val other = save("矩阵", course.copy(termId = "next-term"))
        assertTrue(runCatching { repository.prepareTermPackage(scope, course, setOf(chosen.id, other.id)) }.isFailure)
        assertTrue(runCatching { repository.prepareTermPackage(scope, course, emptySet()) }.isFailure)
        val plan = repository.prepareTermPackage(scope, course, setOf(chosen.id))
        save("选址期间新增", course)
        val output = ByteArrayOutputStream()
        val result = plan.writeTo { output }
        assertEquals(1, result.materialCount)
        assertEquals(2, result.fileCount)
        CoursePackageImport.read(ByteArrayInputStream(output.toByteArray()), scope, course).use { restored ->
            assertEquals("矩阵", restored.documents.single().title)
            assertEquals(course, restored.documents.single().course)
        }
    }

    @Test
    fun sameCourseAcrossTermsKeepsSeparateOriginalsAndMovesOnlySelectedWeeks() = runBlocking {
        suspend fun save(inCourse: CourseAssociation) = repository.archiveMaterial(
            ArchiveMaterialRequest(scope, inCourse, CourseMaterialKind.NOTE, "复习笔记", null,
                "笔记.txt", "text/plain", "学期隔离".toByteArray())
        )
        val first = save(course)
        val second = save(course.copy(termId = "next-term"))
        assertTrue(first.id != second.id)
        assertEquals(first, repository.getMaterial(scope, first.id))
        assertEquals(2, repository.listMaterials(scope, course.courseId).size)
        val exact = repository.searchWithinCourse(scope, "学期隔离", course.courseId, "next-term", limit = 1)
        assertEquals(second.id, exact.single().materialId)
        val output = ByteArrayOutputStream()
        assertEquals(1, repository.exportTermPackage(scope, course, output).materialCount)
        val destination = course.copy(courseId = "other-class", teachingWeek = 1)
        val restored = CoursePackageImport.read(ByteArrayInputStream(output.toByteArray()), scope, destination)
        val request = restored.documents.single()
        try {
            assertEquals(course, restored.sourceCourse)
            assertEquals(destination.copy(teachingWeek = 7), request.course)
            repository.archiveMaterial(request)
            assertEquals(1, repository.searchMaterials(scope, "学期隔离", destination.courseId).size)
        } finally {
            restored.close()
        }
        assertTrue(request.contentBytes.all { it == 0.toByte() })
        val invalid = runCatching {
            CoursePackageImport.read(ByteArrayInputStream(output.toByteArray().copyOf(24)), scope, destination)
        }
        assertTrue(invalid.isFailure)
    }

    @Test
    fun selfTestUsesConfirmedSourceAndRetainsTheMistakeWhenCorrected() = runBlocking {
        val note = repository.archiveMaterial(ArchiveMaterialRequest(
            scope, course, CourseMaterialKind.NOTE, "先修关系", null, "关系.txt", "text/plain",
            "矩阵是按行列排列的数表。\n\n特征值依赖矩阵。".toByteArray()
        ))
        val guide = CourseStudyGuide(repository, scope, course) { now }
        assertTrue(CourseStudyGuide(repository, scope, course.copy(termId = "next")).points(null).isEmpty())
        assertTrue(guide.points(6).isEmpty())
        val point = guide.points(7).single { it.concept == "特征值" }
        assertEquals("矩阵", point.prerequisite)
        assertEquals("____依赖矩阵。", point.prompt)
        assertEquals(2, point.line.lineIndex)
        val wrong = guide.record(point, "行列式")
        assertEquals(1, wrong.quiz?.mistakes)
        assertTrue(runCatching { guide.record(point, "特征值") }.isFailure)
        val current = guide.points(7).single { it.taskId == wrong.id }
        val corrected = guide.record(current, "特征值")
        assertEquals(2, corrected.quiz?.attempts)
        assertEquals(1, corrected.quiz?.mistakes)
        assertTrue(corrected.masteryPercent > wrong.masteryPercent)
        val end = now.plusSeconds(7 * 86400L)
        assertTrue(SpacedRepetitionPolicy.targetInstants(wrong, now, end).size >
            SpacedRepetitionPolicy.targetInstants(corrected, now, end).size)
        assertEquals(note.id, repository.listReviewTasks(scope, course.courseId).single().materialId)
        repository.setExtractionConfirmed(scope, note.id, false)
        assertTrue(guide.points(null).isEmpty())
        assertTrue(runCatching { guide.record(current, "特征值") }.isFailure)
    }

    @Test
    fun pdfSearchHitKeepsZeroBasedPageAndBoundingBoxUntilUiProjection() = runBlocking {
        extractor.pdfLines = listOf(
            extractedLine(0, 2, "特征值与特征向量", 10f, 20f, 180f, 34f),
            extractedLine(1, 2, "矩阵可对角化的判定", 10f, 40f, 200f, 54f)
        )
        val material = repository.archiveMaterial(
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

        assertTrue(repository.searchMaterials(scope, "对角化").isEmpty())
        val confirmed = repository.setExtractionConfirmed(scope, material.id, confirmed = true, expectedMaterial = material)
        val hits = repository.searchMaterials(scope, "对角化")
        assertEquals(1, hits.size)
        assertEquals(material.id, hits[0].materialId)
        assertEquals(2, hits[0].pageIndex)
        assertEquals(1, hits[0].lineIndex)
        assertEquals(KnowledgeCoordinateSpace.PDF_POINT_TOP_LEFT, hits[0].coordinateSpace)
        assertEquals(10f, hits[0].bounds?.left)
        assertEquals(ExtractionConfirmationState.USER_CONFIRMED, hits[0].confirmationState)

        assertEquals(ExtractionConfirmationState.USER_CONFIRMED, confirmed.extraction?.confirmationState)
        val reader = KnowledgeRuntimeFactory.createMaterialReader(database, scope)
        suspend fun locate(page: Int = 2, id: String = course.courseId, term: String? = course.termId,
                           revision: Long = confirmed.revision, excerpt: String = "矩阵") =
            reader.readOriginal(material.id, page, id, term, revision, 1, excerpt) { _, lines, bytes ->
                assertTrue(bytes.contentEquals(byteArrayOf(1, 2, 3, 4)))
                lines.single { it.lineIndex == 1 }.text
            }
        assertEquals("矩阵可对角化的判定", locate())
        assertNull(locate(page = 1))
        assertNull(locate(id = "another-class"))
        assertNull(locate(term = "another-term"))
        assertNull(locate(revision = material.revision))
        assertNull(locate(excerpt = "另一个段落"))
        assertEquals(2L, confirmed.revision)
        assertEquals(2, database.vaultDao().countEntityJournal())
        repository.setExtractionConfirmed(scope, material.id, confirmed = false)
        assertTrue(repository.searchMaterials(scope, "对角化").isEmpty())
    }

    @Test
    fun assignmentDeadlineUsesTaskDuePersonalEventAndTimelineProjection() = runBlocking {
        val due = Instant.parse("2026-03-09T12:00:00Z")
        val material = repository.archiveMaterial(
            ArchiveMaterialRequest(
                scope = scope,
                course = course,
                kind = CourseMaterialKind.ASSIGNMENT,
                title = "第七周作业",
                note = "提交 PDF",
                fileName = "assignment.txt",
                mimeType = "text/plain",
                contentBytes = "作业要求".toByteArray(Charsets.UTF_8),
                assignmentDueAt = due,
                deadlineZone = ZoneId.of("Asia/Shanghai")
            )
        )

        val eventId = VaultKnowledgeRepository.assignmentEventId(material.id)
        val row = database.vaultDao().getPersonalEvent(eventId.value)
        assertNotNull(row)
        assertEquals(TimelineKind.TASK_DUE.name, row?.kind)
        assertEquals(TimelineTimeSemantics.DEADLINE.name, row?.timeSemantics)
        assertEquals(EventStatus.SCHEDULED.name, row?.status)
        assertEquals(due.toEpochMilli(), row?.startAtEpochMs)
        assertEquals(material.id, row?.sourceEntityId)

        val window = TimeWindow(Instant.parse("2026-03-09T00:00:00Z"), Instant.parse("2026-03-10T00:00:00Z"))
        val timelineEvents = PersonalTimelineSource(
            cn.edu.haut.campus.core.vault.RoomPersonalEventStore(
                database = database,
                scope = scope,
                writer = knowledgeJournalForTimeline(database),
                searchIndex = cn.edu.haut.campus.core.vault.RoomSearchIndex(database)
            )
        ).observe(scope, window).first()
        assertTrue(timelineEvents.any { it.id == eventId && it.kind == TimelineKind.TASK_DUE && it.isDeadline })
    }

    @Test
    fun reviewTasksRoundTripThroughVersionedVaultDocuments() = runBlocking {
        val created = ReviewTask(
            id = stableReviewTaskId("linear-algebra|chapter5"),
            scope = scope,
            course = course,
            materialId = null,
            title = "复习特征值",
            note = "先看课件第 3 页",
            state = ReviewTaskState.TODO,
            dueAt = Instant.parse("2026-03-11T12:00:00Z"),
            estimatedMinutes = 90,
            revision = 1,
            createdAt = now,
            updatedAt = now
        )
        repository.upsertReviewTask(created)
        val tasks = repository.listReviewTasks(scope, course.courseId, ReviewTaskState.TODO)
        assertEquals(listOf(created), tasks)
        assertEquals(1, database.vaultDao().countEntityJournal())
    }

    @Test
    fun revertMaterialCreationRemovesLogicalDocumentAndSearchProjection() = runBlocking {
        val material = repository.archiveMaterial(
            ArchiveMaterialRequest(
                scope = scope,
                course = course,
                kind = CourseMaterialKind.NOTE,
                title = "撤销测试笔记",
                note = null,
                fileName = "undo.txt",
                mimeType = "text/plain",
                contentBytes = "撤销搜索投影关键词".toByteArray(Charsets.UTF_8)
            )
        )
        assertEquals(1, repository.searchMaterials(scope, "撤销搜索").size)

        val journal = createKnowledgeJournal()
        val ref = cn.edu.haut.campus.core.model.EntityRef(
            cn.edu.haut.campus.core.model.EntityType.COURSE_MATERIAL,
            material.id,
            scope
        )
        val history = journal.history(ref).first()
        assertEquals(1, history.size)
        journal.revert(history[0].changeId, Actor.USER)

        assertNull(repository.getMaterial(scope, material.id))
        assertNull(KnowledgeRuntimeFactory.createMaterialReader(database, scope)
            .readOriginal(material.id, 0) { _, _, _ -> "已删除" })
        assertTrue(repository.searchMaterials(scope, "撤销搜索").isEmpty())
    }

    @Test
    fun revertAssignmentMaterialCreationRemovesDerivedDeadlineFromTimeline() = runBlocking {
        val due = Instant.parse("2026-03-09T12:00:00Z")
        val material = repository.archiveMaterial(
            ArchiveMaterialRequest(
                scope = scope,
                course = course,
                kind = CourseMaterialKind.ASSIGNMENT,
                title = "撤销作业截止",
                note = null,
                fileName = "undo-assignment.txt",
                mimeType = "text/plain",
                contentBytes = "撤销后不能留下时间流孤儿".toByteArray(Charsets.UTF_8),
                assignmentDueAt = due,
                deadlineZone = ZoneId.of("Asia/Shanghai")
            )
        )
        val eventId = VaultKnowledgeRepository.assignmentEventId(material.id)
        assertNotNull(database.vaultDao().getPersonalEvent(eventId.value))

        val journal = createKnowledgeJournal()
        val materialRef = cn.edu.haut.campus.core.model.EntityRef(
            cn.edu.haut.campus.core.model.EntityType.COURSE_MATERIAL,
            material.id,
            scope
        )
        val history = journal.history(materialRef).first()
        assertEquals(1, history.size)
        journal.revert(history[0].changeId, Actor.USER)

        assertNull(repository.getMaterial(scope, material.id))
        assertNull("撤销资料创建必须删除派生 personal_event", database.vaultDao().getPersonalEvent(eventId.value))
        val window = TimeWindow(Instant.parse("2026-03-09T00:00:00Z"), Instant.parse("2026-03-10T00:00:00Z"))
        val timelineEvents = PersonalTimelineSource(
            cn.edu.haut.campus.core.vault.RoomPersonalEventStore(
                database = database,
                scope = scope,
                writer = knowledgeJournalForTimeline(database),
                searchIndex = cn.edu.haut.campus.core.vault.RoomSearchIndex(database)
            )
        ).observe(scope, window).first()
        assertTrue("撤销后 Timeline 不得出现孤儿作业截止", timelineEvents.none { it.id == eventId })

        val groupRows = database.vaultDao().getJournalGroup(history[0].writeGroupId)
        assertTrue(groupRows.any { it.entityType == "PERSONAL_EVENT" && it.op == "CREATED" })
        assertTrue(groupRows.any { it.entityType == "PERSONAL_EVENT" && it.actorDetail?.startsWith("causal-revert:") == true })
    }

    @Test
    fun revertAssignmentDeadlineAdditionRemovesTimelineEvent() = runBlocking {
        val bytes = "先无截止后有截止".toByteArray(Charsets.UTF_8)
        val created = repository.archiveMaterial(assignmentArchiveRequest(bytes, "补交作业", null))
        assertNull(created.assignment)
        val due = Instant.parse("2026-03-09T12:00:00Z")
        now = now.plusSeconds(60)
        val updated = repository.archiveMaterial(assignmentArchiveRequest(bytes, "补交作业", due))
        assertEquals(2L, updated.revision)
        val eventId = VaultKnowledgeRepository.assignmentEventId(updated.id)
        assertNotNull(database.vaultDao().getPersonalEvent(eventId.value))

        val journal = createKnowledgeJournal()
        val materialRef = cn.edu.haut.campus.core.model.EntityRef(
            cn.edu.haut.campus.core.model.EntityType.COURSE_MATERIAL,
            updated.id,
            scope
        )
        val history = journal.history(materialRef).first()
        assertEquals(2, history.size)
        journal.revert(history.last().changeId, Actor.USER)

        val restored = repository.getMaterial(scope, updated.id)
        assertNull("撤销新增截止的更新后，资料必须回到无截止状态", restored?.assignment)
        assertNull("因果撤销必须删除新增 personal_event", database.vaultDao().getPersonalEvent(eventId.value))
    }

    @Test
    fun revertAssignmentDeadlineChangeRestoresPreviousTimelineEvent() = runBlocking {
        val bytes = "截止改期".toByteArray(Charsets.UTF_8)
        val firstDue = Instant.parse("2026-03-09T12:00:00Z")
        val secondDue = Instant.parse("2026-03-10T12:00:00Z")
        repository.archiveMaterial(assignmentArchiveRequest(bytes, "改期作业", firstDue))
        now = now.plusSeconds(60)
        val updated = repository.archiveMaterial(assignmentArchiveRequest(bytes, "改期作业", secondDue))
        val eventId = VaultKnowledgeRepository.assignmentEventId(updated.id)
        assertEquals(secondDue.toEpochMilli(), database.vaultDao().getPersonalEvent(eventId.value)?.startAtEpochMs)

        val journal = createKnowledgeJournal()
        val materialRef = cn.edu.haut.campus.core.model.EntityRef(
            cn.edu.haut.campus.core.model.EntityType.COURSE_MATERIAL,
            updated.id,
            scope
        )
        val history = journal.history(materialRef).first()
        assertEquals(2, history.size)
        journal.revert(history.last().changeId, Actor.USER)

        val restored = repository.getMaterial(scope, updated.id)
        assertEquals(firstDue, restored?.assignment?.dueAt)
        val row = database.vaultDao().getPersonalEvent(eventId.value)
        assertNotNull("因果撤销必须恢复改期前 personal_event", row)
        assertEquals(firstDue.toEpochMilli(), row?.startAtEpochMs)
    }

    @Test
    fun revertAssignmentDeadlineRemovalRestoresTimelineEvent() = runBlocking {
        val bytes = "截止被移除".toByteArray(Charsets.UTF_8)
        val due = Instant.parse("2026-03-09T12:00:00Z")
        repository.archiveMaterial(assignmentArchiveRequest(bytes, "移除截止作业", due))
        now = now.plusSeconds(60)
        val updated = repository.archiveMaterial(assignmentArchiveRequest(bytes, "移除截止作业", null))
        val eventId = VaultKnowledgeRepository.assignmentEventId(updated.id)
        assertNull(database.vaultDao().getPersonalEvent(eventId.value))

        val journal = createKnowledgeJournal()
        val materialRef = cn.edu.haut.campus.core.model.EntityRef(
            cn.edu.haut.campus.core.model.EntityType.COURSE_MATERIAL,
            updated.id,
            scope
        )
        val history = journal.history(materialRef).first()
        assertEquals(2, history.size)
        journal.revert(history.last().changeId, Actor.USER)

        val restored = repository.getMaterial(scope, updated.id)
        assertEquals(due, restored?.assignment?.dueAt)
        val row = database.vaultDao().getPersonalEvent(eventId.value)
        assertNotNull("因果撤销必须恢复被删除的 personal_event", row)
        assertEquals(due.toEpochMilli(), row?.startAtEpochMs)
    }

    @Test
    fun revertingAssignmentRevertRestoresMaterialAndDeadlineTogether() = runBlocking {
        val bytes = "撤销的撤销".toByteArray(Charsets.UTF_8)
        val due = Instant.parse("2026-03-09T12:00:00Z")
        val material = repository.archiveMaterial(assignmentArchiveRequest(bytes, "连续撤销作业", due))
        val eventId = VaultKnowledgeRepository.assignmentEventId(material.id)
        val journal = createKnowledgeJournal()
        val materialRef = cn.edu.haut.campus.core.model.EntityRef(
            cn.edu.haut.campus.core.model.EntityType.COURSE_MATERIAL,
            material.id,
            scope
        )
        val initialHistory = journal.history(materialRef).first()
        assertEquals(1, initialHistory.size)

        val firstRevert = journal.revert(initialHistory[0].changeId, Actor.USER)
        assertNull(repository.getMaterial(scope, material.id))
        assertNull(database.vaultDao().getPersonalEvent(eventId.value))

        val revertedHistory = journal.history(materialRef).first()
        val reversal = revertedHistory.single { it.changeId == firstRevert.revertChangeId }
        journal.revert(reversal.changeId, Actor.USER)

        val restored = repository.getMaterial(scope, material.id)
        assertNotNull("撤销一次撤销后资料必须恢复", restored)
        assertEquals("资料与其派生截止必须一起恢复", due, restored?.assignment?.dueAt)
        val row = database.vaultDao().getPersonalEvent(eventId.value)
        assertNotNull("撤销一次撤销后 personal_event 不得丢失", row)
        assertEquals(due.toEpochMilli(), row?.startAtEpochMs)
    }

    @Test
    fun materialsAndSearchAreInvisibleAcrossProfileScopes() = runBlocking {
        repository.archiveMaterial(
            ArchiveMaterialRequest(
                scope = scope,
                course = course,
                kind = CourseMaterialKind.NOTE,
                title = "隔离测试笔记",
                note = null,
                fileName = "isolation.txt",
                mimeType = "text/plain",
                contentBytes = "隔离关键词".toByteArray(Charsets.UTF_8)
            )
        )
        val otherScope = scope.copy(profileId = ProfileId("prof_other"))
        val otherRepository = KnowledgeRuntimeFactory.create(database, otherScope, extractor, clock = { now })
        assertTrue(otherRepository.listMaterials(otherScope).isEmpty())
        assertTrue(otherRepository.searchMaterials(otherScope, "隔离关键词").isEmpty())
        otherRepository.close()
    }

    private fun knowledgeJournalForTimeline(database: HautDatabase): cn.edu.haut.campus.core.vault.RoomVaultJournal {
        val searchIndex = cn.edu.haut.campus.core.vault.RoomSearchIndex(database)
        return cn.edu.haut.campus.core.vault.RoomVaultJournal(
            database = database,
            outbox = cn.edu.haut.campus.core.vault.RoomEventOutbox(database),
            snapshotStores = listOf(cn.edu.haut.campus.core.vault.PersonalEventSnapshotStore(database, searchIndex)),
            searchIndex = searchIndex
        )
    }

    private fun createKnowledgeJournal(): cn.edu.haut.campus.core.vault.RoomVaultJournal {
        val blobStore = cn.edu.haut.campus.core.vault.VaultBlobStore(database, clock = { now })
        val searchIndex = cn.edu.haut.campus.core.vault.RoomSearchIndex(database, clock = { now })
        val materialDocuments = VersionedBlobDocumentStore(
            database = database,
            blobStore = blobStore,
            scope = scope,
            ownerType = cn.edu.haut.campus.core.model.EntityType.COURSE_MATERIAL,
            mimeType = VersionedBlobDocumentStore.MATERIAL_MIME,
            clock = { now }
        )
        val reviewDocuments = VersionedBlobDocumentStore(
            database = database,
            blobStore = blobStore,
            scope = scope,
            ownerType = cn.edu.haut.campus.core.model.EntityType.REVIEW_ITEM,
            mimeType = VersionedBlobDocumentStore.REVIEW_TASK_MIME,
            clock = { now }
        )
        val projector = KnowledgeSearchProjector(scope, searchIndex, blobStore)
        return cn.edu.haut.campus.core.vault.RoomVaultJournal(
            database = database,
            outbox = cn.edu.haut.campus.core.vault.RoomEventOutbox(database),
            snapshotStores = listOf(
                CourseMaterialSnapshotStore(materialDocuments, scope, projector, { now }),
                ReviewTaskSnapshotStore(reviewDocuments, scope, { now }),
                cn.edu.haut.campus.core.vault.PersonalEventSnapshotStore(database, searchIndex)
            ),
            clock = { now },
            searchIndex = searchIndex
        )
    }

    private fun assignmentArchiveRequest(bytes: ByteArray, title: String, due: Instant?): ArchiveMaterialRequest =
        ArchiveMaterialRequest(
            scope = scope,
            course = course,
            kind = CourseMaterialKind.ASSIGNMENT,
            title = title,
            note = null,
            fileName = "assignment-revert.txt",
            mimeType = "text/plain",
            contentBytes = bytes,
            assignmentDueAt = due,
            deadlineZone = ZoneId.of("Asia/Shanghai")
        )

    private fun extractedLine(index: Int, page: Int, text: String, left: Float, top: Float, right: Float, bottom: Float): ExtractedTextLine {
        return ExtractedTextLine(
            lineIndex = index,
            pageIndex = page,
            text = text,
            confidence = null,
            box = TextBoundingBox.axisAligned(left, top, right, bottom),
            coordinateSpace = TextCoordinateSpace.PDF_POINT_TOP_LEFT
        )
    }

    private fun zipEntries(bytes: ByteArray): List<String> {
        val names = mutableListOf<String>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                names += entry.name
                zip.closeEntry()
            }
        }
        return names
    }

    private class FakeTextExtractPort(private val scope: SchoolAccountScope) : TextExtractPort {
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
