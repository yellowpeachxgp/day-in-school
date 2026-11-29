package cn.edu.haut.campus.core.vault

import androidx.room.Room
import cn.edu.haut.campus.core.database.CourseEntity
import cn.edu.haut.campus.core.database.ExamScheduleEntity
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.database.toEntity
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.Course
import cn.edu.haut.campus.core.model.CourseScheduleRule
import cn.edu.haut.campus.core.model.OccurrenceOverride
import cn.edu.haut.campus.core.model.Term
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
class RoomSearchIndexTest {
    private lateinit var database: HautDatabase
    private lateinit var index: RoomSearchIndex
    private var clockNow: Instant = Instant.parse("2026-01-02T03:04:05Z")
    private val scope = SchoolAccountScope(
        schoolId = SchoolId("haut"),
        accountId = AccountId("acct_search"),
        profileId = ProfileId("prof_search"),
        campusId = CampusId("lianhuajie")
    )

    @Before
    fun openDatabase() {
        database = Room.inMemoryDatabaseBuilder(
            RuntimeEnvironment.getApplication(),
            HautDatabase::class.java
        ).allowMainThreadQueries().build()
        clockNow = Instant.parse("2026-01-02T03:04:05Z")
        index = RoomSearchIndex(database, clock = { clockNow })
    }

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun acceptanceQueriesHitAliasDiscreteAndRoomCode() = runBlocking {
        index.upsert(document("course-1", EntityType.COURSE, "高等数学A（一）", "张老师", aliases = listOf("高数")))
        index.upsert(document("course-2", EntityType.COURSE, "离散数学", "李老师"))
        index.upsert(document("exam-1", EntityType.EXAM, "数据结构", "莲花街校区 学生宿舍F01 W111"))

        val advanced = index.query(scope, SearchQuery(scope, "高数"))
        assertEquals(listOf("course-1"), advanced.hits.map { it.document.ref.id })
        assertEquals(SearchHitChannel.ALIAS, advanced.hits[0].channel)

        val discrete = index.query(scope, SearchQuery(scope, "离散"))
        assertEquals(listOf("course-2"), discrete.hits.map { it.document.ref.id })

        val room = index.query(scope, SearchQuery(scope, "W111"))
        assertEquals(listOf("exam-1"), room.hits.map { it.document.ref.id })
        val roomPrefix = index.query(scope, SearchQuery(scope, "w11"))
        assertEquals(listOf("exam-1"), roomPrefix.hits.map { it.document.ref.id })

        val skippedBigram = index.query(scope, SearchQuery(scope, "离数"))
        assertFalse(skippedBigram.hits.any { it.document.ref.id == "course-2" })
    }

    @Test
    fun updateAndDeleteKeepExternalContentFtsSynchronized() = runBlocking {
        val ref = EntityRef(EntityType.COURSE, "course-sync", scope)
        index.upsert(document("course-sync", EntityType.COURSE, "高等数学A（一）", "原正文"))
        assertEquals(1, index.query(scope, SearchQuery(scope, "高等数学")).totalCount)

        index.upsert(document("course-sync", EntityType.COURSE, "线性代数", "新正文", aliases = listOf("线代")))
        assertEquals(0, index.query(scope, SearchQuery(scope, "高等数学")).totalCount)
        assertEquals(1, index.query(scope, SearchQuery(scope, "线代")).totalCount)

        assertEquals(1, index.delete(ref))
        assertEquals(0, index.query(scope, SearchQuery(scope, "线代")).totalCount)
        val integrity = index.verifyIntegrity()
        assertTrue(integrity.toString(), integrity.isConsistent)
    }

    @Test
    fun singleChineseCharacterUsesNormalizedTextFallbackAndOperatorsStayLiteral() = runBlocking {
        index.upsert(document("course-1", EntityType.COURSE, "离散数学", "李老师"))

        val single = index.query(scope, SearchQuery(scope, "数"))
        assertTrue(single.hits.any { it.document.ref.id == "course-1" })

        val operators = index.query(scope, SearchQuery(scope, "OR AND NOT NEAR * - " + 34.toChar()))
        assertEquals(0, operators.totalCount)
    }

    @Test
    fun contributorsRebuildAcceptanceCorpusAndVerifyIntegrity() = runBlocking {
        database.campusDao().upsertCourse(
            CourseEntity(
                id = "course-1",
                externalId = "MATH101",
                name = "高等数学A（一）",
                teacher = "张老师",
                colorArgb = 1L,
                creditPlain = "5.0",
                source = "OFFICIAL_JW",
                userModified = false,
                lastSyncEpochMilli = 1L
            )
        )
        database.campusDao().upsertExamSchedules(listOf(
            ExamScheduleEntity(
                id = "exam-1",
                termId = "2025-2026-1",
                courseCode = "DS201",
                courseName = "数据结构",
                examBatchName = "期末考试",
                examStageLabel = "期末",
                examFormat = "闭卷",
                rawTimeText = "2026-01-10 09:00-11:00",
                examDateIso = "2026-01-10",
                startTimeIso = "09:00",
                endTimeIso = "11:00",
                rawRoom = "莲花街校区 学生宿舍F01 W111",
                seatNumber = "01",
                campusName = "莲花街校区",
                isRetake = false,
                syncedAtEpochMilli = 1L,
                originTermId = "2025-2026-1"
            )
        ))

        val report = index.rebuild(
            scope,
            listOf(
                CourseSearchIndexContributor(database),
                ExamScheduleSearchIndexContributor(database),
                GradeAttemptSearchIndexContributor(database),
                PersonalEventSearchIndexContributor(database)
            )
        )

        assertEquals(2, report.indexedDocCount)
        assertTrue(report.integrity.isConsistent)
        assertEquals(listOf("course-1"), index.query(scope, SearchQuery(scope, "高数")).hits.map { it.document.ref.id })
        assertEquals(listOf("exam-1"), index.query(scope, SearchQuery(scope, "W111")).hits.map { it.document.ref.id })
    }

    @Test
    fun crossFieldTokenCombinationDoesNotCreateSyntheticHit() = runBlocking {
        index.upsert(document("cpu-course", EntityType.COURSE, "CPU 组成原理", "缓存一致性协议"))

        val compact = index.query(scope, SearchQuery(scope, "CPU缓存"))
        val separated = index.query(scope, SearchQuery(scope, "CPU 缓存"))

        assertEquals(0, compact.totalCount)
        assertTrue(compact.hits.isEmpty())
        assertEquals(0, separated.totalCount)
        assertTrue(separated.hits.isEmpty())
    }

    @Test
    fun singleCjkAndAsciiMixedQueryCannotCombineAcrossTitleAndBody() = runBlocking {
        index.upsert(document("mixed-negative", EntityType.COURSE, "数学分析", "CPU 组成原理"))

        val page = index.query(scope, SearchQuery(scope, "数 CPU"))

        assertEquals(0, page.totalCount)
        assertTrue(page.hits.isEmpty())
    }

    @Test
    fun singleCjkAndAsciiMixedQueryCanHitWithinSameField() = runBlocking {
        index.upsert(document("mixed-positive", EntityType.COURSE, "数学分析 CPU 讲义", "组成原理"))

        val page = index.query(scope, SearchQuery(scope, "数 CPU"))

        assertEquals(listOf("mixed-positive"), page.hits.map { it.document.ref.id })
        assertEquals(SearchHitChannel.TITLE, page.hits[0].channel)
    }

    @Test
    fun searchResultsAreScopeIsolated() = runBlocking {
        index.upsert(document("shared-id", EntityType.COURSE, "离散数学", "当前账号"))
        val otherScope = scope.copy(accountId = AccountId("acct_other"), profileId = ProfileId("prof_other"))
        index.upsert(
            SearchDocument(
                ref = EntityRef(EntityType.COURSE, "shared-id", otherScope),
                type = EntityType.COURSE,
                title = "离散数学",
                body = "另一个账号"
            )
        )

        val page = index.query(scope, SearchQuery(scope, "离散"))
        assertEquals(1, page.totalCount)
        assertEquals("当前账号", page.hits[0].document.body)
    }

    @Test
    fun upsertSameCanonicalDocumentSkipsRewriteAndTimestampRefresh() = runBlocking {
        index.upsert(document("course-idem", EntityType.COURSE, "离散数学", "李老师"))
        val first = index.query(scope, SearchQuery(scope, "离散")).hits.single().updatedAt

        clockNow = clockNow.plusSeconds(600L)
        index.upsert(document("course-idem", EntityType.COURSE, "离散数学", "李老师"))
        val second = index.query(scope, SearchQuery(scope, "离散")).hits.single().updatedAt
        assertEquals(first, second)

        index.upsert(document("course-idem", EntityType.COURSE, "离散数学", "王老师"))
        val third = index.query(scope, SearchQuery(scope, "离散")).hits.single().updatedAt
        assertTrue(third.isAfter(second))
    }

    @Test
    fun backfillIndexesExistingRowsWithoutDeletingUnregisteredMaterialDocs() = runBlocking {
        database.campusDao().upsertCourse(
            CourseEntity(
                id = "course-backfill",
                externalId = "MATH102",
                name = "离散数学",
                teacher = "李老师",
                colorArgb = 1L,
                creditPlain = "4.0",
                source = "OFFICIAL_JW",
                userModified = false,
                lastSyncEpochMilli = 1L
            )
        )
        index.upsert(document("material-keep", EntityType.COURSE_MATERIAL, "离散数学课件", "第三章"))

        val report = VaultSearchIndexBackfill(database = database, searchIndex = index).backfill(scope)

        assertEquals(1, report.contributorDocumentCount)
        assertTrue(report.integrity.isConsistent)
        assertTrue(index.query(scope, SearchQuery(scope, "离散", types = setOf(EntityType.COURSE))).hits.any { it.document.ref.id == "course-backfill" })
        assertTrue(index.query(scope, SearchQuery(scope, "离散", types = setOf(EntityType.COURSE_MATERIAL))).hits.any { it.document.ref.id == "material-keep" })
    }

    @Test
    fun mixedChannelsRankByEvidenceAndExposeAllMatchedChannels() = runBlocking {
        index.upsert(document("title-hit", EntityType.COURSE, "目标标题", "无"))
        index.upsert(document("alias-hit", EntityType.COURSE, "无关甲", "无", aliases = listOf("目标别名")))
        index.upsert(document("code-hit", EntityType.COURSE, "无关乙", "无", code = "目标-101"))
        index.upsert(document("body-hit", EntityType.COURSE, "无关丙", "正文目标"))
        index.upsert(document("multi-hit", EntityType.COURSE, "目标多证", "正文目标"))

        val page = index.query(scope, SearchQuery(scope, "目标", limit = 10))
        val ids = page.hits.map { it.document.ref.id }

        assertEquals(listOf("title-hit", "multi-hit", "alias-hit", "code-hit", "body-hit"), ids)
        val multi = page.hits.first { it.document.ref.id == "multi-hit" }
        assertEquals(SearchHitChannel.TITLE, multi.channel)
        assertTrue(multi.matchedChannels.contains(SearchHitChannel.TITLE))
        assertTrue(multi.matchedChannels.contains(SearchHitChannel.BODY))
    }

    @Test
    fun stablePaginationKeepsTitleHitBeyondFiveHundredAndNeverRepeatsOffset() = runBlocking {
        index.upsert(document("title-target", EntityType.COURSE, "目标课程", "无"))
        repeat(520) { bodyIndex ->
            clockNow = clockNow.plusMillis(1L)
            index.upsert(
                document(
                    id = "body-target-" + bodyIndex,
                    type = EntityType.COURSE,
                    title = "填充" + bodyIndex,
                    body = "正文 目标"
                )
            )
        }

        val firstPage = index.query(scope, SearchQuery(scope, "目标", limit = 100, offset = 0))
        assertEquals(521, firstPage.totalCount)
        assertEquals(100, firstPage.hits.size)
        assertEquals("title-target", firstPage.hits.first().document.ref.id)
        assertEquals(SearchHitChannel.TITLE, firstPage.hits.first().channel)

        val boundary = index.query(scope, SearchQuery(scope, "目标", limit = 2, offset = 499))
        assertEquals(listOf("body-target-21", "body-target-20"), boundary.hits.map { it.document.ref.id })
        assertEquals(501, boundary.nextOffset)

        val tail = index.query(scope, SearchQuery(scope, "目标", limit = 100, offset = 500))
        assertEquals(21, tail.hits.size)
        assertNull(tail.nextOffset)

        val seen = linkedSetOf<String>()
        var offset = 0
        var pages = 0
        while (true) {
            val page = index.query(scope, SearchQuery(scope, "目标", limit = 100, offset = offset))
            page.hits.forEach { hit ->
                assertTrue("分页结果重复: " + hit.document.ref.id, seen.add(hit.document.ref.id))
            }
            pages++
            val next = page.nextOffset ?: break
            assertTrue("nextOffset 必须单调前进，防止死循环", next > offset)
            offset = next
            assertTrue(pages <= 10)
        }
        assertEquals(listOf("title-target") + (519 downTo 0).map { "body-target-" + it }, seen.toList())
    }

    @Test
    fun materialPagesRequireBodyEvidenceAndRetainTextWithoutPageIndex() = runBlocking {
        val parent = document(
            id = "mat-1",
            type = EntityType.COURSE_MATERIAL,
            title = "离散数学课件",
            body = "",
            code = "MATH201",
            aliases = listOf("离散课件")
        )
        index.upsert(parent)
        listOf(0, 1, 2).forEach { pageIndex ->
            index.upsert(
                document(
                    id = "mat-1/page-" + pageIndex + "-part-0",
                    type = EntityType.COURSE_MATERIAL_PAGE,
                    title = "离散数学课件",
                    body = "第 " + pageIndex + " 页没有目标词",
                    code = parent.code,
                    aliases = listOf("离散课件"),
                    facets = mapOf("materialId" to "mat-1", "pageIndex" to pageIndex.toString())
                )
            )
        }
        val dao = database.vaultDao()
        for (row in dao.getSearchDocsSnapshot().filter { it.entityType == EntityType.COURSE_MATERIAL_PAGE.name }) {
            // 按旧投影格式写入实际 FTS，验证升级前保存的页文档也不能靠元数据命中。
            val titleStream = SearchTextNormalizer.tokenStreamFor(row.title)
            val codeStream = SearchTextNormalizer.tokenStreamFor(row.code)
            val aliasStream = SearchTextNormalizer.tokenStreamFor("离散课件")
            dao.upsertSearchDoc(
                row.copy(
                    normalizedText = SearchTextNormalizer.normalizePlain(
                        listOfNotNull(row.title, row.body, row.code, "离散课件").joinToString(" ")
                    ),
                    tokenStream = listOf(titleStream, row.tokenStreamBody, codeStream, aliasStream).joinToString(" "),
                    tokenStreamTitle = titleStream,
                    tokenStreamCode = codeStream,
                    tokenStreamAlias = aliasStream,
                )
            )
        }
        dao.rebuildSearchFts()
        index.upsert(
            document(
                id = "mat-1/page-missing-part-0",
                type = EntityType.COURSE_MATERIAL_PAGE,
                title = "离散数学课件",
                body = "齐次方程 缺失页码",
                facets = mapOf("materialId" to "mat-1")
            )
        )
        index.upsert(
            document(
                id = "mat-1/page-3-part-0",
                type = EntityType.COURSE_MATERIAL_PAGE,
                title = "离散数学课件",
                body = "齐次方程 与线性变换",
                facets = mapOf("materialId" to "mat-1", "pageIndex" to "3")
            )
        )

        val types = setOf(EntityType.COURSE_MATERIAL, EntityType.COURSE_MATERIAL_PAGE)
        for (query in listOf("离散数学课件", "离散课件", "MATH201", "散")) {
            val metadataPage = index.query(scope, SearchQuery(scope, query, types = types))
            assertEquals(query, listOf("mat-1"), metadataPage.hits.map { it.document.ref.id })
            assertEquals(query, 1, metadataPage.totalCount)
        }

        val bodyPage = index.query(scope, SearchQuery(scope, "齐次方程", types = types))
        assertEquals(
            listOf("mat-1/page-missing-part-0", "mat-1/page-3-part-0"),
            bodyPage.hits.map { it.document.ref.id }
        )
        assertEquals(2, bodyPage.totalCount)
        assertEquals(listOf(null, "3"), bodyPage.hits.map { it.document.facets["pageIndex"] })
        assertTrue(bodyPage.hits.all { it.matchedChannels == setOf(SearchHitChannel.BODY) })
    }

    @Test
    fun pageDocumentsAreIndexedBodyOnlyEvenWhenDisplayMetadataExists() = runBlocking {
        index.upsert(
            document(
                id = "mat-2/page-0-part-0",
                type = EntityType.COURSE_MATERIAL_PAGE,
                title = "离散数学课件",
                body = "正文 特征值",
                code = "MATH",
                aliases = listOf("离散课件"),
                facets = mapOf("materialId" to "mat-2", "pageIndex" to "0")
            )
        )

        val row = database.vaultDao().getSearchDoc(
            entityType = EntityType.COURSE_MATERIAL_PAGE.name,
            entityId = "mat-2/page-0-part-0",
            schoolId = scope.schoolId.value,
            accountId = scope.accountId.value,
            profileId = scope.profileId.value
        )
        assertTrue(row != null)
        val persistedRow = row!!
        assertEquals("", persistedRow.tokenStreamTitle)
        assertEquals("", persistedRow.tokenStreamCode)
        assertEquals("", persistedRow.tokenStreamAlias)
        assertTrue(persistedRow.tokenStreamBody.isNotBlank())
    }

    @Test
    fun backfillGuardKeepsConcurrentWritesAtOrAfterSnapshotStart() = runBlocking {
        for (deltaMs in listOf(0L, 1L)) {
            val snapshotStart = clockNow
            val stale = document("course-guard", EntityType.COURSE, "离散数学", "旧正文")
            val contributor = object : SearchIndexContributor {
                override val type: EntityType = EntityType.COURSE

                override suspend fun fullRebuild(scope: SchoolAccountScope): Sequence<SearchDocument> {
                    clockNow = snapshotStart.plusMillis(deltaMs)
                    index.upsert(stale.copy(body = "新正文 " + deltaMs))
                    return sequenceOf(stale)
                }
            }

            val report = VaultSearchIndexBackfill(
                database = database,
                searchIndex = index,
                contributors = listOf(contributor),
                clock = { snapshotStart }
            ).backfill(scope)

            assertEquals(1, report.skippedNewerIndexCount)
            assertEquals("新正文 " + deltaMs, index.query(scope, SearchQuery(scope, "离散")).hits.single().document.body)
        }
    }

    @Test
    fun typeTermAndEntityTimeFiltersUseExactIndexedColumns() = runBlocking {
        val at = Instant.parse("2026-01-10T09:00:00Z")
        index.upsert(document("course-term", EntityType.COURSE, "离散数学", "李老师", termId = "2025-2026-1", at = at))
        index.upsert(document("course-other-term", EntityType.COURSE, "离散数学", "王老师", termId = "2024-2025-2", at = at))
        database.campusDao().upsertExamSchedules(listOf(
            examRow("exam-term", "2026-01-10", "17:00", term = "2025-2026-1")
        ))
        index.upsert(document("exam-term", EntityType.EXAM, "离散数学考试", "W111", termId = "2025-2026-1", at = at))
        index.upsert(document("event-no-time", EntityType.PERSONAL_EVENT, "离散数学复习", "个人日程", termId = "2025-2026-1", at = null))

        val typed = index.query(scope, SearchQuery(scope, "离散", types = setOf(EntityType.EXAM)))
        assertEquals(listOf("exam-term"), typed.hits.map { it.document.ref.id })

        val termed = index.query(scope, SearchQuery(scope, "离散", termId = "2025-2026-1"))
        assertEquals(listOf("course-term", "exam-term", "event-no-time").sorted(), termed.hits.map { it.document.ref.id }.sorted())

        val timed = index.query(
            scope,
            SearchQuery(
                scope,
                "离散",
                termId = "2025-2026-1",
                atFrom = Instant.parse("2026-01-10T00:00:00Z"),
                atToExclusive = Instant.parse("2026-01-11T00:00:00Z")
            )
        )
        assertEquals(listOf("course-term", "exam-term").sorted(), timed.hits.map { it.document.ref.id }.sorted())
        assertEquals(2, timed.totalCount)
    }

    @Test
    fun examSearchUsesScheduledStartRatherThanLegacySyncTimestamp() = runBlocking {
        val synced = clockNow
        val nextWeek = examRow("scheduled-exam", "2026-01-09", "14:30")
        val dateOnly = examRow("date-only-exam", "2026-01-10", null)
        val unknown = examRow("unknown-exam", null, "14:30")
        val rows = listOf(nextWeek, dateOnly, unknown)
        database.campusDao().upsertExamSchedules(rows)
        rows.forEach { row ->
            // 旧索引尚未回填，共用的同步时间不能变成考试日期。
            index.upsert(document(row.id, EntityType.EXAM, row.courseName, row.rawRoom, termId = row.termId, at = synced))
        }
        val examQuery = SearchQuery(scope, "离散", types = setOf(EntityType.EXAM))
        val syncDay = examQuery.copy(
            atFrom = Instant.parse("2026-01-02T00:00:00Z"),
            atToExclusive = Instant.parse("2026-01-03T00:00:00Z"),
        )
        assertEquals(0, index.query(scope, syncDay).totalCount)
        val upcoming = index.query(scope, examQuery.copy(atFrom = synced)).hits.associateBy { it.document.ref.id }
        assertEquals(setOf(nextWeek.id, dateOnly.id), upcoming.keys)
        assertEquals(Instant.parse("2026-01-09T06:30:00Z"), upcoming.getValue(nextWeek.id).document.at)
        assertFalse(upcoming.getValue(nextWeek.id).examDateOnly)
        assertEquals(Instant.parse("2026-01-09T16:00:00Z"), upcoming.getValue(dateOnly.id).document.at)
        assertTrue(upcoming.getValue(dateOnly.id).examDateOnly)
        assertNull(index.query(scope, examQuery).hits.single { it.document.ref.id == unknown.id }.document.at)
    }

    @Test
    fun cursorResumesAfterDeletedRowsIncludingThePreviousPageBoundary() = runBlocking {
        val refs = (1..5).map { sequence ->
            document("cursor-" + sequence, EntityType.COURSE, "离散课程 " + sequence, "").also {
                index.upsert(it)
            }.ref
        }
        val query = SearchQuery(scope, "离散", limit = 2)
        val first = index.query(scope, query)
        assertEquals(refs.take(2), first.hits.map { it.document.ref })
        val cursor = checkNotNull(first.nextCursor)

        index.delete(refs[0])
        index.delete(refs[1])

        val next = index.query(scope, query.copy(offset = checkNotNull(first.nextOffset), after = cursor))
        assertEquals(3, next.totalCount)
        assertEquals(refs.subList(2, 4), next.hits.map { it.document.ref })
        val tail = index.query(scope, query.copy(after = checkNotNull(next.nextCursor)))
        assertEquals(listOf(refs.last()), tail.hits.map { it.document.ref })
        assertNull(tail.nextCursor)
    }

    @Test
    fun examDeletedByJournalAfterSnapshotIsNotRestoredByBackfill() = runBlocking {
        val dao = database.campusDao()
        val ref = EntityRef(EntityType.EXAM, "synthetic-exam-delete", scope)
        val row = ExamScheduleEntity(
            id = ref.id, termId = "synthetic-term", courseCode = "TEST101", courseName = "离散演练",
            examBatchName = "期末", examStageLabel = "", examFormat = "", rawTimeText = "",
            examDateIso = null, startTimeIso = null, endTimeIso = null, rawRoom = "W111",
            seatNumber = null, campusName = "合成校区", isRetake = false,
            syncedAtEpochMilli = clockNow.toEpochMilli(), originTermId = null,
        )
        val outbox = RoomEventOutbox(database)
        try {
            val journal = RoomVaultJournal(
                database = database, outbox = outbox,
                snapshotStores = listOf(ExamScheduleSnapshotStore(database)), searchIndex = index,
            )
            journal.write(ref, Actor.SYNC) { dao.upsertExamSchedules(listOf(row)) }
            assertEquals(1, index.query(scope, SearchQuery(scope, "W111")).totalCount)
            val contributor = object : SearchIndexContributor {
                override val type = EntityType.EXAM

                override suspend fun fullRebuild(scope: SchoolAccountScope): Sequence<SearchDocument> {
                    val captured = ExamScheduleSearchIndexContributor(database).fullRebuild(scope).toList()
                    journal.write(ref, Actor.SYNC) { dao.deleteExamScheduleById(ref.id) }
                    return captured.asSequence()
                }
            }

            val report = VaultSearchIndexBackfill(database, index, listOf(contributor)).backfill(scope)

            assertEquals(1, report.skippedMissingSourceCount)
            assertNull(dao.getExamScheduleById(ref.id))
            assertEquals(0, index.query(scope, SearchQuery(scope, "W111")).totalCount)
            assertTrue(report.integrity.isConsistent)
        } finally {
            outbox.close()
        }
    }

    @Test
    fun courseSearchUsesBothTermsAndOnlyMatchingEffectiveLessonTime() = runBlocking {
        val dao = database.campusDao()
        val spring = Term("synthetic-spring", "2025-2026", 2, LocalDate.parse("2026-04-06"), weekCount = 2)
        val autumn = Term("synthetic-autumn", "2026-2027", 1, LocalDate.parse("2026-09-07"), weekCount = 2)
        dao.upsertTerms(listOf(spring.toEntity(), autumn.toEntity()))
        val scheduled = Course(id = "scheduled", name = "离散数学", colorArgb = 1)
        val other = Course(id = "other", name = "离散研讨", colorArgb = 1)
        dao.upsertCourses(listOf(scheduled.toEntity(), other.toEntity()))
        fun rule(id: String, courseId: String, term: Term, day: DayOfWeek) = CourseScheduleRule(
            id = id, courseId = courseId, termId = term.id, weekday = day,
            startPeriod = 1, endPeriod = 2, weeks = setOf(1), rawRoom = "合成教室",
            customStartTime = LocalTime.of(9, 0), customEndTime = LocalTime.of(10, 0),
        )
        dao.upsertRules(
            listOf(
                rule("spring-rule", scheduled.id, spring, DayOfWeek.MONDAY),
                rule("autumn-rule", scheduled.id, autumn, DayOfWeek.MONDAY),
                rule("other-rule", other.id, spring, DayOfWeek.WEDNESDAY),
            ).map { it.toEntity() }
        )
        val query = SearchQuery(scope, "离散", types = setOf(EntityType.COURSE))
        VaultSearchIndexBackfill(database, index).backfill(scope)
        assertEquals(2, index.query(scope, query).totalCount)
        val autumnHit = index.query(scope, query.copy(termId = autumn.id)).hits.single().document
        assertEquals(scheduled.id, autumnHit.ref.id)
        assertEquals(autumn.id, autumnHit.termId)

        val morning = query.copy(
            termId = spring.id,
            atFrom = Instant.parse("2026-04-06T01:00:00Z"),
            atToExclusive = Instant.parse("2026-04-06T01:01:00Z"),
        )
        val morningHit = index.query(scope, morning).hits.single().document
        assertEquals(scheduled.id, morningHit.ref.id)
        assertEquals(morning.atFrom, morningHit.at)
        assertEquals(spring.id, morningHit.termId)
        assertEquals(0, index.query(scope, morning.copy(
            atFrom = Instant.parse("2026-04-06T00:59:00Z"),
            atToExclusive = morning.atFrom,
        )).totalCount)

        dao.upsertOccurrenceOverride(
            OccurrenceOverride(
                id = "cancel-spring", date = spring.startDate, termId = spring.id,
                courseRuleId = "spring-rule", canceled = true,
            ).toEntity()
        )
        assertEquals(0, index.query(scope, morning).totalCount)
    }

    @Test
    fun gradeShieldIgnoresScoreEvidenceAndReturnsSanitizedGradeDocument() = runBlocking {
        index.upsert(document("score-test", EntityType.GRADE_ATTEMPT, "离散数学", "合成分数 93"))
        val score = SearchQuery(scope, "93")

        assertEquals(1, index.query(scope, score).totalCount)
        assertEquals(0, index.query(scope, score.copy(hideGradeScores = true)).totalCount)
        val masked = index.query(scope, score.copy(text = "离散", hideGradeScores = true)).hits.single()
        assertEquals("离散数学", masked.document.title)
        assertEquals("", masked.document.body)
        assertFalse(masked.snippet.contains("93"))
    }

    private fun examRow(id: String, date: String?, start: String?, term: String = "fixture-term") = ExamScheduleEntity(
        id = id, termId = term, courseCode = "TEST101", courseName = "离散数学考试",
        examBatchName = "期末", examStageLabel = "", examFormat = "", rawTimeText = "",
        examDateIso = date, startTimeIso = start, endTimeIso = null, rawRoom = "W111",
        seatNumber = null, campusName = "合成校区", isRetake = false,
        syncedAtEpochMilli = clockNow.toEpochMilli(), originTermId = null,
    )

    private fun document(
        id: String,
        type: EntityType,
        title: String,
        body: String,
        aliases: List<String> = emptyList(),
        termId: String? = null,
        at: Instant? = null,
        code: String? = null,
        facets: Map<String, String> = emptyMap(),
        metadataSearchable: Boolean = true
    ): SearchDocument = SearchDocument(
        ref = EntityRef(type, id, scope),
        type = type,
        title = title,
        body = body,
        code = code,
        aliases = aliases,
        termId = termId,
        at = at,
        deeplink = "dayinschool://test/" + id,
        facets = facets,
        metadataSearchable = metadataSearchable
    )
}
