package cn.edu.haut.campus.feature.search

import cn.edu.haut.campus.core.events.CanonicalJson
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.ChangeKind
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.vault.CampusSearch
import cn.edu.haut.campus.core.vault.ChangeJournal
import cn.edu.haut.campus.core.vault.EntityChange
import cn.edu.haut.campus.core.vault.RevertResult
import cn.edu.haut.campus.core.vault.RevertStatus
import cn.edu.haut.campus.core.vault.SearchDocument
import cn.edu.haut.campus.core.vault.SearchHit
import cn.edu.haut.campus.core.vault.SearchHitChannel
import cn.edu.haut.campus.core.vault.SearchPage
import cn.edu.haut.campus.core.vault.SearchQuery
import cn.edu.haut.campus.feature.search.state.GlobalSearchInputs
import cn.edu.haut.campus.feature.search.state.GlobalSearchStatus
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiAction
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiEffect
import cn.edu.haut.campus.feature.search.state.SearchHitDestination
import cn.edu.haut.campus.feature.search.state.SearchTimeFilter
import cn.edu.haut.campus.feature.search.state.SearchTypeFilter
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class GlobalSearchViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val scope = SchoolAccountScope(
        schoolId = SchoolId("haut"),
        accountId = AccountId("acct-search-test"),
        profileId = ProfileId("prof-search-test"),
        campusId = CampusId("lianhuajie"),
    )
    private val fixedInstant = Instant.parse("2026-01-10T12:00:00Z")
    private val clock = Clock.fixed(fixedInstant, ZoneOffset.UTC)

    @Before
    fun setMainDispatcher() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun resetMainDispatcher() {
        Dispatchers.resetMain()
    }

    @Test
    fun initialIndexBackfillCompletesBeforeFirstVaultQuery() = runTest {
        val events = mutableListOf<String>()
        val search = FakeCampusSearch(listOf(courseHit("course-1")))
        search.onQuery = { events += "query" }
        val viewModel = newViewModel(
            search = search,
            journal = FakeChangeJournal(),
            backfillIndex = { events += "backfill" },
        )

        viewModel.dispatch(GlobalSearchUiAction.QueryChanged("高数"))
        advanceUntilIdle()

        assertEquals(listOf("backfill", "query"), events)
        assertEquals(GlobalSearchStatus.CONTENT, viewModel.uiState.value.status)
    }

    @Test
    fun backfillFailureDegradesButDoesNotBlockExistingIndexSearch() = runTest {
        val search = FakeCampusSearch(listOf(courseHit("course-1")))
        val viewModel = newViewModel(
            search = search,
            journal = FakeChangeJournal(),
            backfillIndex = { throw IllegalStateException("backfill failed") },
        )

        viewModel.dispatch(GlobalSearchUiAction.QueryChanged("高数"))
        advanceUntilIdle()
        val state = viewModel.uiState.value

        assertEquals(GlobalSearchStatus.PARTIAL, state.status)
        assertEquals(1, state.results.size)
        assertEquals("本机搜索索引未能更新，结果可能缺少旧记录。", state.errorMessage)
    }

    @Test
    fun queryUsesVaultSearchApiAndMapsResultPositioning() = runTest {
        val search = FakeCampusSearch(listOf(courseHit("course-1")))
        val journal = FakeChangeJournal()
        val viewModel = newViewModel(search, journal)

        viewModel.dispatch(GlobalSearchUiAction.QueryChanged("高数"))
        advanceUntilIdle()
        val state = viewModel.uiState.value

        assertEquals(GlobalSearchStatus.CONTENT, state.status)
        assertEquals(1, search.queries.size)
        assertEquals("高数", search.queries.single().text)
        assertEquals(scope, search.queries.single().scope)
        val hit = state.results.single()
        assertEquals("高等数学A（一）", hit.title)
        assertEquals(SearchHitDestination.TIMETABLE, hit.destination)
        assertTrue(hit.canNavigate)
        assertEquals("课程表", hit.locationLabel)
    }

    @Test
    fun typeTermAndEntityTimeFiltersArePassedIntoVaultQuery() = runTest {
        val search = FakeCampusSearch(listOf(courseHit("course-1")))
        val viewModel = newViewModel(search, FakeChangeJournal())
        viewModel.dispatch(GlobalSearchUiAction.QueryChanged("离散"))
        advanceUntilIdle()

        viewModel.dispatch(GlobalSearchUiAction.TypeFilterSelected(SearchTypeFilter.COURSE))
        viewModel.dispatch(GlobalSearchUiAction.TimeFilterSelected(SearchTimeFilter.LAST_7_DAYS))
        viewModel.dispatch(GlobalSearchUiAction.TermInputChanged("2025-2026-1"))
        advanceUntilIdle()
        val query = search.queries.last()

        assertEquals(setOf(EntityType.COURSE), query.types)
        assertEquals("2025-2026-1", query.termId)
        assertEquals(fixedInstant.minusSeconds(7L * 24L * 3600L), query.atFrom)
        assertEquals(fixedInstant.plusMillis(1L), query.atToExclusive)
    }

    @Test
    fun paginationAppendsEveryHitBeyondFiveHundredInOrder() = runTest {
        val search = FakeCampusSearch(
            (1..521).map { index -> courseHit("course-" + index) },
            paging = true,
        )
        val viewModel = newViewModel(search, FakeChangeJournal())
        viewModel.dispatch(GlobalSearchUiAction.QueryChanged("数学"))
        advanceUntilIdle()
        assertEquals(20, viewModel.uiState.value.results.size)

        val offsets = 0..520 step 20
        for (offset in offsets.drop(1)) {
            assertEquals(offset, viewModel.uiState.value.nextOffset)
            viewModel.dispatch(GlobalSearchUiAction.LoadMoreClicked)
            advanceUntilIdle()
        }
        val state = viewModel.uiState.value

        assertEquals(offsets.toList(), search.queries.map { it.offset })
        assertEquals((1..521).map { index -> "COURSE:course-" + index }, state.results.map { it.key })
        assertNull(state.nextOffset)
        assertFalse(state.loadingMore)
    }

    @Test
    fun editingQueryInvalidatesPreviousOffsetDuringDebounce() = runTest {
        val search = FakeCampusSearch((1..21).map { courseHit("course-" + it) }, paging = true)
        val viewModel = newViewModel(search, FakeChangeJournal())
        viewModel.dispatch(GlobalSearchUiAction.QueryChanged("数学"))
        advanceUntilIdle()
        assertEquals(20, viewModel.uiState.value.nextOffset)

        viewModel.dispatch(GlobalSearchUiAction.QueryChanged("离散"))
        assertNull(viewModel.uiState.value.nextOffset)
        viewModel.dispatch(GlobalSearchUiAction.LoadMoreClicked)
        advanceUntilIdle()

        assertEquals(listOf("数学" to 0, "离散" to 0), search.queries.map { it.text to it.offset })
    }

    @Test
    fun pagingReusesTheFirstPagesRelativeTimeBoundaries() = runTest {
        var now = fixedInstant
        val advancingClock = object : Clock() {
            override fun instant(): Instant = now
            override fun getZone(): ZoneId = ZoneOffset.UTC
            override fun withZone(zone: ZoneId): Clock = Clock.fixed(now, zone)
        }
        val search = FakeCampusSearch((1..21).map { courseHit("course-" + it) }, paging = true)
        val viewModel = newViewModel(search, FakeChangeJournal(), clock = advancingClock)
        viewModel.dispatch(GlobalSearchUiAction.TimeFilterSelected(SearchTimeFilter.LAST_7_DAYS))
        viewModel.dispatch(GlobalSearchUiAction.QueryChanged("数学"))
        advanceUntilIdle()

        now = now.plusSeconds(60)
        viewModel.dispatch(GlobalSearchUiAction.LoadMoreClicked)
        advanceUntilIdle()

        val first = search.queries.first()
        assertEquals(fixedInstant.plusMillis(1), first.atToExclusive)
        assertEquals(listOf(first, first.copy(offset = 20)), search.queries)
    }

    @Test
    fun historyDrawerReadsJournalAndRevertRequiresExplicitConfirmation() = runTest {
        val entityRef = EntityRef(EntityType.COURSE, "course-1", scope)
        val change = EntityChange(
            changeId = 7L,
            writeGroupId = "group-1",
            ref = entityRef,
            op = ChangeKind.UPDATED,
            before = CanonicalJson.of("""{"room":"W110"}"""),
            after = CanonicalJson.of("""{"room":"W111"}"""),
            actor = Actor.SYNC,
            actorDetail = "jw-sync",
            at = fixedInstant,
            source = null,
            revertedByChangeId = null,
            eventId = "event-1",
        )
        val search = FakeCampusSearch(listOf(courseHit("course-1")))
        val journal = FakeChangeJournal()
        journal.changes.value = listOf(change)
        val viewModel = newViewModel(search, journal)
        viewModel.dispatch(GlobalSearchUiAction.QueryChanged("高数"))
        advanceUntilIdle()
        val hit = viewModel.uiState.value.results.single()

        viewModel.dispatch(GlobalSearchUiAction.ResultHistoryClicked(hit))
        advanceUntilIdle()
        val drawer = viewModel.uiState.value.history
        assertEquals(false, drawer!!.loading)
        assertEquals(1, drawer?.entries?.size)
        val entry = drawer!!.entries.single()
        assertEquals("修改", entry.opLabel)
        assertEquals("同步", entry.actorLabel)
        assertEquals("jw-sync", entry.actorDetail)
        assertTrue(entry.changedSummary.contains("/room"))
        assertTrue(entry.canRevert)

        viewModel.requestRevert(7L)
        assertEquals(7L, viewModel.uiState.value.history?.pendingRevert?.changeId)
        assertEquals(0, journal.revertCalls)

        viewModel.confirmPendingRevert()
        advanceUntilIdle()
        assertEquals(1, journal.revertCalls)
        assertEquals(7L, journal.revertedChangeId)
        assertNull(viewModel.uiState.value.history?.pendingRevert?.changeId)
        assertEquals("已恢复到第 7 号变更之前。原变更和本次恢复都已保留在历史中。", viewModel.uiState.value.notice)
    }

    @Test
    fun missingJournalDegradesToPartialButFtsSearchStillWorks() = runTest {
        val search = FakeCampusSearch(listOf(courseHit("course-1")))
        val viewModel = newViewModel(search, null)

        viewModel.dispatch(GlobalSearchUiAction.QueryChanged("高数"))
        advanceUntilIdle()
        val state = viewModel.uiState.value

        assertEquals(GlobalSearchStatus.PARTIAL, state.status)
        assertEquals(1, state.results.size)
        assertEquals("变更历史暂时不可用。仍可搜索，但无法查看历史或撤销修改。", state.errorMessage)
    }

    @Test
    fun searchFailureBecomesRetryableHonestState() = runTest {
        val search = FakeCampusSearch(listOf(courseHit("course-1"))).apply {
            failure = IllegalStateException("fts unavailable")
        }
        val viewModel = newViewModel(search, FakeChangeJournal())

        viewModel.dispatch(GlobalSearchUiAction.QueryChanged("高数"))
        advanceUntilIdle()
        val state = viewModel.uiState.value

        assertEquals(GlobalSearchStatus.ERROR_RETRYABLE, state.status)
        assertTrue(state.errorMessage?.contains("fts unavailable") == true)
    }

    @Test
    fun knowledgeHitWithoutHostNavigationShowsHonestPositionInsteadOfFakeJump() = runTest {
        val materialHit = courseHit("material-1/page-2-part-0", EntityType.COURSE_MATERIAL_PAGE).let { hit ->
            hit.copy(
                document = hit.document.copy(
                    ref = EntityRef(EntityType.COURSE_MATERIAL_PAGE, "material-1/page-2-part-0", scope),
                    type = EntityType.COURSE_MATERIAL_PAGE,
                    title = "离散数学课件",
                    facets = mapOf("materialId" to "material-1", "pageIndex" to "2"),
                ),
                channel = SearchHitChannel.BODY,
            )
        }
        val search = FakeCampusSearch(listOf(materialHit))
        val journal = FakeChangeJournal()
        val viewModel = newViewModel(search, journal, knowledgeNavigationAvailable = false)
        viewModel.dispatch(GlobalSearchUiAction.QueryChanged("离散"))
        advanceUntilIdle()
        val hit = viewModel.uiState.value.results.single()

        assertEquals(SearchHitDestination.KNOWLEDGE, hit.destination)
        assertFalse(hit.canNavigate)
        assertEquals(2, hit.pageIndex)
        viewModel.dispatch(GlobalSearchUiAction.ResultLocateClicked(hit))
        advanceUntilIdle()
        assertEquals("暂时无法从搜索结果打开资料，请按资料名称和页码查找原文。", viewModel.uiState.value.notice)

        viewModel.dispatch(GlobalSearchUiAction.ResultHistoryClicked(hit))
        advanceUntilIdle()
        assertEquals(1, journal.historyRefs.size)
        assertEquals(EntityType.COURSE_MATERIAL, journal.historyRefs.single().type)
        assertEquals("material-1", journal.historyRefs.single().id)
    }

    @Test
    fun onlyValidPageWithBodyEvidenceEnablesKnowledgeJump() = runTest {
        val pageHits = listOf(null, "-1", "2", "2").mapIndexed { index, pageIndex ->
            val hit = courseHit("material-1/page-2-part-$index", EntityType.COURSE_MATERIAL_PAGE)
            hit.copy(
                document = hit.document.copy(
                    facets = mapOf("materialId" to "material-1", "courseId" to "class-b") +
                        (pageIndex?.let { mapOf("pageIndex" to it) } ?: emptyMap()),
                ),
                channel = if (index == 2) SearchHitChannel.TITLE else SearchHitChannel.BODY,
            )
        }
        val search = FakeCampusSearch(pageHits)
        val viewModel = newViewModel(search, FakeChangeJournal(), knowledgeNavigationAvailable = true)

        viewModel.dispatch(GlobalSearchUiAction.QueryChanged("离散"))
        advanceUntilIdle()
        val results = viewModel.uiState.value.results
        assertEquals(4, results.size)

        val effect = backgroundScope.async { viewModel.effects.first() }
        runCurrent()
        for (hit in results.take(3)) {
            assertNull(hit.pageIndex)
            assertEquals("页码未知 · 不定位", hit.locationLabel)
            assertEquals("缺少有效页码，可查看资料历史", hit.navigationHint)
            assertNull(hit.deeplink)
            assertFalse(hit.canNavigate)
            viewModel.dispatch(GlobalSearchUiAction.ResultLocateClicked(hit))
        }
        runCurrent()
        assertFalse(effect.isCompleted)

        val located = results.last()
        assertEquals(2, located.pageIndex)
        assertEquals("第 3 页 · 资料正文", located.locationLabel)
        assertTrue(located.canNavigate)
        viewModel.dispatch(GlobalSearchUiAction.ResultLocateClicked(located))
        runCurrent()
        assertTrue(effect.isCompleted)
        assertEquals(GlobalSearchUiEffect.NavigateToKnowledge("material-1", 2, located.searchGeneration, located.termLabel, "class-b"), effect.await())
    }

    @Test
    fun materialLocationComesFromTheDisplayedVersionAndPartAndPreservesAllFilters() = runTest {
        val page = courseHit("folder/page-notes/page-4-part-2", EntityType.COURSE_MATERIAL_PAGE)
        val hit = page.copy(
            document = page.document.copy(facets = mapOf(
                "materialId" to "folder/page-notes", "courseId" to "class-b",
                "materialRevision" to "7", "pageIndex" to "4", "partIndex" to "2"
            )),
            channel = SearchHitChannel.BODY
        )
        val inputs = GlobalSearchInputs("线性 变换", SearchTypeFilter.MATERIAL, "2025-2026-1", SearchTimeFilter.LAST_30_DAYS)
        val model = newViewModel(FakeCampusSearch(listOf(hit)), FakeChangeJournal(), inputs = inputs)
        advanceUntilIdle()
        val row = model.uiState.value.results.single()
        val effect = backgroundScope.async { model.effects.first() }
        runCurrent()
        // 回调传来的位置可能已被下一次搜索替换，只能取当前列表中的材料身份。
        model.dispatch(GlobalSearchUiAction.ResultLocateClicked(row.copy(
            pageIndex = 0, partIndex = 0, materialCourseId = "class-a", materialRevision = 99
        )))
        runCurrent()
        assertEquals(GlobalSearchUiEffect.NavigateToKnowledge(
            "folder/page-notes", 4, row.searchGeneration, inputs.termInput, "class-b", 7L, 2
        ), effect.await())
        assertEquals(inputs, model.uiState.value.inputs())
        assertEquals(row, model.uiState.value.results.single())
    }

    @Test
    fun conflictingMaterialIdentityPagePartOrRevisionCannotOpenAnUnrelatedOriginal() = runTest {
        val mismatches = listOf(
            "pageIndex" to "0", "partIndex" to "40", "materialRevision" to "0",
            "materialRevision" to "invalid", "materialId" to "another", "courseId" to ""
        ).mapIndexed { index, wrong ->
            val source = courseHit("material-$index/page-1-part-0", EntityType.COURSE_MATERIAL_PAGE)
            source.copy(
                document = source.document.copy(facets = mapOf(
                    "materialId" to "material-$index", "pageIndex" to "1", "partIndex" to "0",
                    "materialRevision" to "3", "courseId" to "class-b", wrong
                )),
                channel = SearchHitChannel.BODY
            )
        }
        val model = newViewModel(FakeCampusSearch(mismatches), FakeChangeJournal())
        model.dispatch(GlobalSearchUiAction.QueryChanged("线性"))
        advanceUntilIdle()
        val effect = backgroundScope.async { model.effects.first() }
        runCurrent()
        val displayed = model.uiState.value.results
        assertEquals(mismatches.size, displayed.size)
        for (row in displayed) {
            assertFalse(row.canNavigate)
            assertNull(row.deeplink)
            model.dispatch(GlobalSearchUiAction.ResultLocateClicked(row))
        }
        runCurrent()
        assertFalse(effect.isCompleted)
        assertTrue(model.uiState.value.notice.orEmpty().contains("重新检索"))
    }

    @Test
    fun sameNamedCoursesKeepTheChosenClassAndTerm() = runTest {
        val a = courseHit("class-a")
        val b = courseHit("class-b")
        val model = newViewModel(FakeCampusSearch(listOf(a, b)), FakeChangeJournal())
        model.dispatch(GlobalSearchUiAction.QueryChanged("高等数学"))
        advanceUntilIdle()
        val rows = model.uiState.value.results
        assertEquals(rows[0].title, rows[1].title)
        assertTrue(rows[0].locationLabel != rows[1].locationLabel)
        val effect = backgroundScope.async { model.effects.first() }
        runCurrent()
        model.dispatch(GlobalSearchUiAction.ResultLocateClicked(rows[1]))
        runCurrent()
        assertEquals(GlobalSearchUiEffect.NavigateToTimetable("class-b", rows[1].searchGeneration, "2025-2026-1"), effect.await())
    }

    @Test
    fun courseLocateEmitsTimetableEffectWithStableCourseId() = runTest {
        val search = FakeCampusSearch(listOf(courseHit("course-1")))
        val viewModel = newViewModel(search, FakeChangeJournal())
        viewModel.dispatch(GlobalSearchUiAction.QueryChanged("高数"))
        advanceUntilIdle()
        val hit = viewModel.uiState.value.results.single()
        val effectDeferred = async { viewModel.effects.first() }

        viewModel.dispatch(GlobalSearchUiAction.ResultLocateClicked(hit))
        advanceUntilIdle()

        assertTrue(effectDeferred.isCompleted)
        assertEquals(GlobalSearchUiEffect.NavigateToTimetable("course-1", hit.searchGeneration, "2025-2026-1"), effectDeferred.getCompleted())
    }

    @Test
    fun deletedEntityCanBeRestoredWithoutSearchHitAndRejectsUnknownOrOtherProfile() = runTest {
        val valid = EntityRef(EntityType.COURSE, "deleted-course", scope)
        val other = valid.copy(scope = scope.copy(profileId = ProfileId("p-other")))
        val unlisted = valid.copy(id = "never-discovered")
        val removed = change(10, valid, ChangeKind.DELETED, """{"course":{"name":"已删除的合成课程"}}""")
        val journal = FakeChangeJournal().apply {
            changes.value = listOf(removed, change(11, other, ChangeKind.DELETED))
            recentChanges.value = changes.value
        }
        val model = newViewModel(FakeCampusSearch(emptyList()), journal)
        model.dispatch(GlobalSearchUiAction.ShowDeletedHistory)
        advanceUntilIdle()

        assertTrue(model.uiState.value.results.isEmpty())
        assertEquals("已删除的合成课程", model.uiState.value.deletedHistory?.entries?.single()?.title)
        model.dispatch(GlobalSearchUiAction.DeletedHistoryClicked(other))
        model.dispatch(GlobalSearchUiAction.DeletedHistoryClicked(unlisted))
        assertNull(model.uiState.value.history)

        model.dispatch(GlobalSearchUiAction.DeletedHistoryClicked(valid))
        advanceUntilIdle()
        assertEquals(valid, journal.historyRefs.single())
        assertEquals("删除", model.uiState.value.history?.entries?.single()?.opLabel)
        model.requestRevert(11)
        assertNull(model.uiState.value.history?.pendingRevert?.changeId)
        model.requestRevert(10)
        assertEquals(0, journal.revertCalls)
        model.confirmPendingRevert()
        advanceUntilIdle()
        assertEquals(10L, journal.revertedChangeId)
    }

    @Test
    fun lateRevertSuccessCannotClearTheNextDrawersPendingConfirmation() = runTest {
        val hitA = courseHit("history-a")
        val hitB = courseHit("history-b")
        val pendingA = CompletableDeferred<RevertResult>()
        val journal = FakeChangeJournal().apply {
            changes.value = listOf(change(1, hitA.document.ref), change(2, hitB.document.ref))
            onRevert = { id ->
                if (id == 1L) pendingA.await() else RevertResult(RevertStatus.APPLIED, id, id + 10)
            }
        }
        val model = newViewModel(FakeCampusSearch(listOf(hitA, hitB)), journal)
        model.dispatch(GlobalSearchUiAction.QueryChanged("高数"))
        advanceUntilIdle()
        val (first, second) = model.uiState.value.results

        model.dispatch(GlobalSearchUiAction.ResultHistoryClicked(first))
        runCurrent()
        model.requestRevert(1)
        model.confirmPendingRevert()
        runCurrent()
        assertTrue(model.uiState.value.history!!.reverting)

        model.dispatch(GlobalSearchUiAction.ResultHistoryClicked(second))
        runCurrent()
        model.requestRevert(2)
        pendingA.complete(RevertResult(RevertStatus.APPLIED, 1, 3))
        advanceUntilIdle()

        val drawer = checkNotNull(model.uiState.value.history)
        assertEquals(second.ref, drawer.hit.ref)
        assertEquals(2L, drawer.pendingRevert?.changeId)
        assertEquals(2L, drawer.entries.single().changeId)
        assertNull(model.uiState.value.notice)
    }

    @Test
    fun lateRevertFailureCannotReplaceTheNextDrawersEntries() = runTest {
        val hitA = courseHit("failure-a")
        val hitB = courseHit("failure-b")
        val pendingA = CompletableDeferred<RevertResult>()
        val journal = FakeChangeJournal().apply {
            changes.value = listOf(change(20, hitA.document.ref), change(21, hitB.document.ref))
            onRevert = { pendingA.await() }
        }
        val model = newViewModel(FakeCampusSearch(listOf(hitA, hitB)), journal)
        model.dispatch(GlobalSearchUiAction.QueryChanged("高数"))
        advanceUntilIdle()
        val (first, second) = model.uiState.value.results
        model.dispatch(GlobalSearchUiAction.ResultHistoryClicked(first))
        runCurrent()
        model.requestRevert(20)
        model.confirmPendingRevert()
        runCurrent()
        model.dispatch(GlobalSearchUiAction.ResultHistoryClicked(second))
        runCurrent()

        pendingA.completeExceptionally(IllegalStateException("过时的合成失败"))
        advanceUntilIdle()

        val drawer = checkNotNull(model.uiState.value.history)
        assertEquals(second.ref, drawer.hit.ref)
        assertEquals(21L, drawer.entries.single().changeId)
        assertNull(drawer.errorMessage)
    }

    @Test
    fun gradeShieldImmediatelyClearsOldResultAndHistoryThenRebuildsMaskedProjection() = runTest {
        val grade = courseHit("grade-privacy", EntityType.GRADE_ATTEMPT).copy(snippet = "合成原始分数 93")
        val course = courseHit("course-privacy")
        val search = FakeCampusSearch(listOf(grade, course))
        val journal = FakeChangeJournal().apply {
            changes.value = listOf(
                change(31, grade.document.ref, before = """{"row":{"rawGrade":"93","studentNumber":"fixture-id"}}"""),
                change(32, course.document.ref, before = """{"row":{"student_no":"fixture-id","name":"合成课程"}}"""),
            )
        }
        val model = newViewModel(search, journal)
        model.dispatch(GlobalSearchUiAction.QueryChanged("离散"))
        advanceUntilIdle()
        val original = model.uiState.value.results.first()
        assertTrue(original.snippet.contains("93"))
        model.dispatch(GlobalSearchUiAction.ResultHistoryClicked(original))
        advanceUntilIdle()
        assertTrue(model.uiState.value.history!!.entries.single().beforeExcerpt!!.contains("fixture-id"))

        model.setGradePrivacyEnabled(true)
        assertTrue(model.uiState.value.results.isEmpty())
        assertNull(model.uiState.value.history)
        advanceUntilIdle()

        assertTrue(search.queries.last().hideGradeScores)
        val (masked, currentCourse) = model.uiState.value.results
        assertEquals("∗∗", masked.snippet)
        assertTrue(masked.navigationHint.contains("隐藏分数"))
        assertNull(masked.materialRevision)
        assertNull(masked.partIndex)
        assertNull(masked.deeplink)
        model.dispatch(GlobalSearchUiAction.ResultHistoryClicked(masked))
        advanceUntilIdle()
        val gradeSnapshot = checkNotNull(model.uiState.value.history!!.entries.single().beforeExcerpt)
        assertTrue(gradeSnapshot.contains("∗∗"))
        assertFalse(gradeSnapshot.contains("93"))
        assertFalse(gradeSnapshot.contains("fixture-id"))

        model.dispatch(GlobalSearchUiAction.ResultHistoryClicked(currentCourse))
        advanceUntilIdle()
        val courseSnapshot = checkNotNull(model.uiState.value.history!!.entries.single().beforeExcerpt)
        assertTrue(courseSnapshot.contains("合成课程"))
        assertFalse(courseSnapshot.contains("fixture-id"))
    }

    @Test
    fun materialMetadataOpensTheOriginalMaterialWithNoSyntheticPage() = runTest {
        val material = courseHit("fixture-material", EntityType.COURSE_MATERIAL)
        val unknown = material.copy(document = material.document.copy(ref = material.document.ref.copy(id = "undiscovered")))
        val viewModel = newViewModel(FakeCampusSearch(listOf(material)), FakeChangeJournal())
        viewModel.dispatch(GlobalSearchUiAction.QueryChanged("离散"))
        advanceUntilIdle()
        val found = viewModel.uiState.value.results.single()
        val effects = backgroundScope.async { viewModel.effects.first() }
        runCurrent()
        viewModel.dispatch(GlobalSearchUiAction.ResultLocateClicked(found.copy(ref = unknown.document.ref, pageIndex = 9)))
        runCurrent()
        assertFalse(effects.isCompleted)

        viewModel.dispatch(GlobalSearchUiAction.ResultLocateClicked(found))
        runCurrent()
        assertEquals(GlobalSearchUiEffect.NavigateToKnowledge("fixture-material", null, found.searchGeneration, found.termLabel), effects.await())
    }

    @Test
    fun restoredSearchInputsRunTheOriginalFiltersAfterHostBack() = runTest {
        val inputs = GlobalSearchInputs("离散", SearchTypeFilter.COURSE, "fixture-term", SearchTimeFilter.UPCOMING)
        val search = FakeCampusSearch(listOf(courseHit("restored-course")))
        val model = newViewModel(search, FakeChangeJournal(), inputs = inputs)
        advanceUntilIdle()
        assertEquals(inputs, model.uiState.value.inputs())
        val query = search.queries.single()
        assertEquals(setOf(EntityType.COURSE), query.types)
        assertEquals("fixture-term", query.termId)
        assertEquals(fixedInstant, query.atFrom)
    }

    private fun change(
        id: Long,
        ref: EntityRef,
        kind: ChangeKind = ChangeKind.UPDATED,
        before: String = """{"room":"合成教室甲"}""",
    ): EntityChange = EntityChange(
        changeId = id,
        writeGroupId = "fixture-group",
        ref = ref,
        op = kind,
        before = CanonicalJson.of(before),
        after = if (kind == ChangeKind.DELETED) null else CanonicalJson.of("""{"room":"合成教室乙"}"""),
        actor = Actor.USER,
        actorDetail = "fixture-actor",
        at = fixedInstant,
        source = null,
        revertedByChangeId = null,
        eventId = null,
    )

    @Test
    fun searchChangesInvalidateOldCardsWhileQueuedAndAfterSameIdReturns() = runTest {
        val changes = listOf(
            GlobalSearchUiAction.QueryChanged("离散"),
            GlobalSearchUiAction.TypeFilterSelected(SearchTypeFilter.COURSE),
            GlobalSearchUiAction.TermInputChanged("synthetic-term"),
            GlobalSearchUiAction.TimeFilterSelected(SearchTimeFilter.UPCOMING),
        )
        for (action in changes) {
            val search = FakeCampusSearch(listOf(courseHit("same-course")))
            val journal = FakeChangeJournal()
            val model = newViewModel(search, journal)
            model.dispatch(GlobalSearchUiAction.QueryChanged("高数"))
            advanceUntilIdle()
            val expiredHit = model.uiState.value.results.single()
            val result = backgroundScope.async { model.effects.first() }
            runCurrent()

            val queued = CompletableDeferred<Unit>()
            val resume = CompletableDeferred<Unit>()
            search.onQuery = {
                queued.complete(Unit)
                resume.await()
            }
            // 变更条件前已发出的跳转仍在主线程队列中，不应在新世代消费。
            model.dispatch(GlobalSearchUiAction.ResultLocateClicked(expiredHit))
            model.dispatch(action)
            assertTrue(model.uiState.value.results.isEmpty())
            model.dispatch(GlobalSearchUiAction.ResultHistoryClicked(expiredHit))
            model.dispatch(GlobalSearchUiAction.ResultLocateClicked(expiredHit))
            advanceUntilIdle()
            assertTrue(queued.isCompleted)
            assertTrue(journal.historyRefs.isEmpty())
            assertFalse(result.isCompleted)

            resume.complete(Unit)
            advanceUntilIdle()
            val fresh = model.uiState.value.results.single()
            assertEquals(expiredHit.ref, fresh.ref)
            assertTrue(expiredHit.searchGeneration != fresh.searchGeneration)
            model.dispatch(GlobalSearchUiAction.ResultHistoryClicked(expiredHit))
            model.dispatch(GlobalSearchUiAction.ResultLocateClicked(expiredHit))
            runCurrent()
            assertTrue(journal.historyRefs.isEmpty())
            assertFalse(result.isCompleted)

            model.dispatch(GlobalSearchUiAction.ResultLocateClicked(fresh))
            runCurrent()
            assertEquals(GlobalSearchUiEffect.NavigateToTimetable(fresh.ref.id, fresh.searchGeneration, fresh.termLabel), result.await())
        }
    }

    @Test
    fun delayedConfirmOrCancelFromPreviousDrawerCannotConsumeCurrentConfirmation() = runTest {
        val first = courseHit("revert-first")
        val second = courseHit("revert-second")
        val journal = FakeChangeJournal().apply {
            changes.value = listOf(change(41, first.document.ref), change(42, second.document.ref))
        }
        val model = newViewModel(FakeCampusSearch(listOf(first, second)), journal)
        model.dispatch(GlobalSearchUiAction.QueryChanged("高数"))
        advanceUntilIdle()
        val (hitA, hitB) = model.uiState.value.results
        model.dispatch(GlobalSearchUiAction.ResultHistoryClicked(hitA))
        advanceUntilIdle()
        model.requestRevert(41)
        val confirmationA = checkNotNull(model.uiState.value.history?.pendingRevert)
        model.dispatch(GlobalSearchUiAction.ResultHistoryClicked(hitB))
        advanceUntilIdle()
        model.requestRevert(42)
        val confirmationB = checkNotNull(model.uiState.value.history?.pendingRevert)

        model.dispatch(GlobalSearchUiAction.RevertConfirmed(confirmationA))
        model.dispatch(GlobalSearchUiAction.RevertCancelled(confirmationA))
        runCurrent()
        assertEquals(0, journal.revertCalls)
        assertTrue(model.uiState.value.history?.pendingRevert === confirmationB)

        model.dispatch(GlobalSearchUiAction.RevertConfirmed(confirmationB))
        model.dispatch(GlobalSearchUiAction.RevertConfirmed(confirmationB))
        advanceUntilIdle()
        assertEquals(1, journal.revertCalls)
        assertEquals(42L, journal.revertedChangeId)
    }

    @Test
    fun reopeningSameChangeIssuesNewConfirmationWithinSameDrawer() = runTest {
        val first = courseHit("revert-reopen")
        val journal = FakeChangeJournal().apply { changes.value = listOf(change(51, first.document.ref)) }
        val model = newViewModel(FakeCampusSearch(listOf(first)), journal)
        model.dispatch(GlobalSearchUiAction.QueryChanged("高数"))
        advanceUntilIdle()
        model.dispatch(GlobalSearchUiAction.ResultHistoryClicked(model.uiState.value.results.single()))
        advanceUntilIdle()
        model.requestRevert(51)
        val old = checkNotNull(model.uiState.value.history?.pendingRevert)
        model.dispatch(GlobalSearchUiAction.RevertCancelled(old))
        assertNull(model.uiState.value.history?.pendingRevert)
        model.requestRevert(51)
        val fresh = checkNotNull(model.uiState.value.history?.pendingRevert)
        assertEquals(old.changeId, fresh.changeId)
        assertEquals(old.drawerGeneration, fresh.drawerGeneration)
        model.dispatch(GlobalSearchUiAction.RevertConfirmed(old))
        model.dispatch(GlobalSearchUiAction.RevertCancelled(old))
        runCurrent()
        assertEquals(0, journal.revertCalls)
        assertTrue(model.uiState.value.history?.pendingRevert === fresh)
        model.dispatch(GlobalSearchUiAction.RevertConfirmed(fresh))
        advanceUntilIdle()
        assertEquals(51L, journal.revertedChangeId)
    }

    private fun GlobalSearchViewModel.requestRevert(changeId: Long) {
        val drawer = checkNotNull(uiState.value.history)
        dispatch(GlobalSearchUiAction.RevertRequested(changeId, drawer.generation))
    }

    private fun GlobalSearchViewModel.confirmPendingRevert() {
        dispatch(GlobalSearchUiAction.RevertConfirmed(checkNotNull(uiState.value.history?.pendingRevert)))
    }

    private fun newViewModel(
        search: CampusSearch,
        journal: ChangeJournal?,
        knowledgeNavigationAvailable: Boolean = true,
        backfillIndex: suspend () -> Unit = {},
        clock: Clock = this.clock,
        inputs: GlobalSearchInputs = GlobalSearchInputs(),
    ): GlobalSearchViewModel = GlobalSearchViewModel(
        campusSearch = search,
        changeJournal = journal,
        scope = scope,
        zone = ZoneOffset.UTC,
        knowledgeNavigationAvailable = knowledgeNavigationAvailable,
        clock = clock,
        backfillIndex = backfillIndex,
        workDispatcher = dispatcher,
        initialInputs = inputs,
    )

    private fun courseHit(
        id: String,
        type: EntityType = EntityType.COURSE,
    ): SearchHit {
        val ref = EntityRef(type, id, scope)
        val document = SearchDocument(
            ref = ref,
            type = type,
            title = if (type == EntityType.COURSE) "高等数学A（一）" else "离散数学课件",
            body = "张老师 5.0 学分",
            termId = "2025-2026-1",
            at = fixedInstant.minusSeconds(3600L),
            deeplink = "dayinschool://test/" + id,
        )
        return SearchHit(
            document = document,
            snippet = "高等数学 张老师",
            channel = SearchHitChannel.TITLE,
            updatedAt = fixedInstant,
        )
    }

    private inner class FakeCampusSearch(
        private val allHits: List<SearchHit>,
        private val paging: Boolean = false,
    ) : CampusSearch {
        val queries = mutableListOf<SearchQuery>()
        var failure: Throwable? = null
        var onQuery: (suspend () -> Unit)? = null

        override suspend fun query(scope: SchoolAccountScope, q: SearchQuery): SearchPage {
            onQuery?.invoke()
            queries += q
            failure?.let { throw it }
            if (!paging) return SearchPage(hits = allHits, totalCount = allHits.size, nextOffset = null)
            val pageHits = allHits.drop(q.offset).take(q.limit).distinctBy { it.document.ref.id }
            val next = if (q.offset + pageHits.size < allHits.distinctBy { it.document.ref.id }.size) q.offset + pageHits.size else null
            return SearchPage(
                hits = pageHits,
                totalCount = allHits.distinctBy { it.document.ref.id }.size,
                nextOffset = next,
            )
        }
    }

    private inner class FakeChangeJournal : ChangeJournal {
        val changes = MutableStateFlow<List<EntityChange>>(emptyList())
        val recentChanges = MutableStateFlow<List<EntityChange>>(emptyList())
        var onRevert: (suspend (Long) -> RevertResult)? = null
        val historyRefs = mutableListOf<EntityRef>()
        var revertCalls = 0
        var revertedChangeId: Long? = null

        override fun history(ref: EntityRef): Flow<List<EntityChange>> {
            historyRefs += ref
            return changes
        }

        override fun recent(scope: SchoolAccountScope, types: Set<EntityType>, limit: Int): Flow<List<EntityChange>> =
            recentChanges

        override suspend fun revert(changeId: Long, actor: Actor): RevertResult {
            revertCalls++
            revertedChangeId = changeId
            return onRevert?.invoke(changeId) ?: RevertResult(RevertStatus.APPLIED, changeId, changeId + 1L)
        }
    }
}
