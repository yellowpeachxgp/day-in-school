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
        assertTrue(state.errorMessage?.contains("索引回填失败") == true)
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

        viewModel.dispatch(GlobalSearchUiAction.RevertRequested(7L))
        assertEquals(7L, viewModel.uiState.value.history?.pendingRevertChangeId)
        assertEquals(0, journal.revertCalls)

        viewModel.dispatch(GlobalSearchUiAction.RevertConfirmed)
        advanceUntilIdle()
        assertEquals(1, journal.revertCalls)
        assertEquals(7L, journal.revertedChangeId)
        assertNull(viewModel.uiState.value.history?.pendingRevertChangeId)
        assertTrue(viewModel.uiState.value.notice?.contains("已按 journal before 快照撤销") == true)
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
        assertTrue(state.errorMessage?.contains("journal 未装配") == true)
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
        assertTrue(viewModel.uiState.value.notice?.contains("资料查看器尚未接入") == true)

        viewModel.dispatch(GlobalSearchUiAction.ResultHistoryClicked(hit))
        advanceUntilIdle()
        assertEquals(1, journal.historyRefs.size)
        assertEquals(EntityType.COURSE_MATERIAL, journal.historyRefs.single().type)
        assertEquals("material-1", journal.historyRefs.single().id)
    }

    @Test
    fun onlyValidPageWithBodyEvidenceEnablesKnowledgeJump() = runTest {
        val pageHits = listOf(null, "-1", "2", "2").mapIndexed { index, pageIndex ->
            val hit = courseHit("material-1/page-$index-part-0", EntityType.COURSE_MATERIAL_PAGE)
            hit.copy(
                document = hit.document.copy(
                    facets = mapOf("materialId" to "material-1") +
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
        assertEquals(GlobalSearchUiEffect.NavigateToKnowledge("material-1", 2), effect.await())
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
        assertEquals(GlobalSearchUiEffect.NavigateToTimetable("course-1"), effectDeferred.getCompleted())
    }

    private fun newViewModel(
        search: CampusSearch,
        journal: ChangeJournal?,
        knowledgeNavigationAvailable: Boolean = true,
        backfillIndex: suspend () -> Unit = {},
        clock: Clock = this.clock,
    ): GlobalSearchViewModel = GlobalSearchViewModel(
        campusSearch = search,
        changeJournal = journal,
        scope = scope,
        zone = ZoneOffset.UTC,
        knowledgeNavigationAvailable = knowledgeNavigationAvailable,
        clock = clock,
        backfillIndex = backfillIndex,
        workDispatcher = dispatcher,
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
        var onQuery: (() -> Unit)? = null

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
        val historyRefs = mutableListOf<EntityRef>()
        var revertCalls = 0
        var revertedChangeId: Long? = null

        override fun history(ref: EntityRef): Flow<List<EntityChange>> {
            historyRefs += ref
            return changes
        }

        override fun recent(scope: SchoolAccountScope, types: Set<EntityType>, limit: Int): Flow<List<EntityChange>> =
            MutableStateFlow(emptyList())

        override suspend fun revert(changeId: Long, actor: Actor): RevertResult {
            revertCalls++
            revertedChangeId = changeId
            return RevertResult(RevertStatus.APPLIED, changeId, changeId + 1L)
        }
    }
}
