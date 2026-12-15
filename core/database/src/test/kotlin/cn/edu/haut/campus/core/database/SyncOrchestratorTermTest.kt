package cn.edu.haut.campus.core.database

import androidx.datastore.preferences.core.edit
import cn.edu.haut.campus.core.academic.HautLiveSyncResult
import cn.edu.haut.campus.core.academic.HautZfsoftParser
import cn.edu.haut.campus.core.academic.UnscheduledAcademicCourse
import cn.edu.haut.campus.core.academic.syncSummaryText
import cn.edu.haut.campus.core.model.AcademicTermResolver
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class SyncOrchestratorTermTest {
    private lateinit var fixture: RepairTestFixture
    private val terms get() = fixture.repository.termRepository
    private val sync get() = fixture.repository.syncOrchestrator
    private val spring = "2025-2026-2"
    private val autumn = "2026-2027-1"
    private val opening = LocalDate.of(2026, 8, 31)

    @Before
    fun setUp() {
        fixture = RepairTestFixture.create(RuntimeEnvironment.getApplication())
    }

    @After
    fun tearDown() = fixture.close()

    private fun data() = HautLiveSyncResult(
        termId = spring,
        studentProfile = null,
        timetableCandidates = emptyList(),
        gradeAttempts = emptyList(),
        additionalTermTimetables = mapOf(
            autumn to HautZfsoftParser.parseTimetableJson(
                """{"kbList":[{"kcmc":"合成课程","xqj":"1","jcs":"1-2","zcd":"1-8周"}]}"""
            )
        )
    )

    private suspend fun assertViewing(expected: String, result: HautLiveSyncResult, today: LocalDate) {
        assertEquals(expected, fixture.dao.getCurrentTerm()?.id)
        assertEquals(expected, terms.currentTermFlow.first()?.id)
        assertEquals(expected, terms.currentTermContext(today).viewingTermId)
        assertEquals(expected, terms.termContextFlow.first().viewingTermId)
        assertEquals(expected, result.viewingTermId)
        assertTrue(result.syncSummaryText().contains("当前查看 $expected"))
    }

    @Test
    fun summerBreakKeepsNaturalEmptyTermAndOpeningSelectsNewerTerm() = runBlocking {
        val summer = LocalDate.of(2026, 7, 31)
        val source = data()
        assertFalse(source.syncSummaryText().contains("切换"))
        assertFalse(source.syncSummaryText().contains(autumn))
        assertViewing(spring, sync.applyLiveSyncDataForDate(source, summer), summer)
        val applied = sync.applyLiveSyncDataForDate(source, opening)
        assertViewing(autumn, applied, opening)
        assertEquals(spring, applied.termId)
        assertEquals(1, fixture.dao.getRulesSnapshot().size)
        val prefs = fixture.dataStore.data.first()
        assertEquals("2025", prefs[CampusRepositoryPrefKeys.SAVED_SYNC_XNM])
        assertEquals("12", prefs[CampusRepositoryPrefKeys.SAVED_SYNC_XQM])
        assertEquals(autumn, prefs[CampusRepositoryPrefKeys.LAST_ACADEMIC_DATA_SYNC_TERM_ID])
    }

    @Test
    fun examOnlyPracticeOnlyOrBothTimetablesKeepTarget() = runBlocking {
        val source = data()
        val exam = HautZfsoftParser.parseExamsJson(
            """{"items":[{"kcmc":"合成考试","xnm":"2025","xqm":"12"}]}"""
        )
        val cases = listOf(
            source.copy(examItems = exam, targetTermExamsComplete = true),
            source.copy(unscheduledCourses = listOf(UnscheduledAcademicCourse("实践", "实训", null, null, "第8周", "集中"))),
            source.copy(timetableCandidates = source.additionalTermTimetables.getValue(autumn)),
            source.copy(additionalTermTimetables = emptyMap()),
            source.copy(additionalTermTimetables = mapOf("2025-2026-1" to source.additionalTermTimetables.getValue(autumn)))
        )
        for (row in cases) {
            val applied = sync.applyLiveSyncDataForDate(row, opening)
            assertViewing(spring, applied, opening)
            assertFalse(applied.syncSummaryText().contains(autumn))
        }
    }

    @Test
    fun lockedViewSurvivesSyncAndDoesNotRedirectBackgroundRequests() = runBlocking {
        val history = "2024-2025-1"
        fixture.dataStore.edit {
            it[CampusRepositoryPrefKeys.SAVED_SYNC_XNM] = "2026"
            it[CampusRepositoryPrefKeys.SAVED_SYNC_XQM] = "3"
        }
        terms.selectCurrentTermForDate(history, opening)
        val before = fixture.dataStore.data.first()
        assertEquals("2026", before[CampusRepositoryPrefKeys.SAVED_SYNC_XNM])
        terms.ensureSeasonalTermRolloverIfNeeded(opening)
        val applied = sync.applyLiveSyncDataForDate(data(), opening)
        assertViewing(history, applied, opening)
        assertTrue(terms.currentTermContext(opening).isLockedByUser)
        terms.selectCurrentTermForDate(autumn, opening)
        assertFalse(terms.currentTermContext(opening).isLockedByUser)
        val after = fixture.dataStore.data.first()
        assertEquals("2026", after[CampusRepositoryPrefKeys.SAVED_SYNC_XNM])
        assertEquals("3", after[CampusRepositoryPrefKeys.SAVED_SYNC_XQM])
    }

    @Test
    fun webAndOneOffQueriesKeepBackgroundTermAndRespectManualView() = runBlocking {
        val today = LocalDate.now(fixture.repository.timeZone)
        val year = AcademicTermResolver.defaultAcademicYearCode(today)
        val semester = AcademicTermResolver.defaultSemesterCode(today)
        val history = "2010-2011-1"
        terms.ensureSeasonalTermRolloverIfNeeded(today)
        terms.selectCurrentTermForDate(history, today)
        val applied = sync.applyLiveSyncDataForDate(data(), today, rememberTarget = false)
        assertViewing(history, applied, today)
        val empty = WebAcademicRows.Complete<Nothing>(emptyList())
        val web = sync.applyWebAcademicSync(WebAcademicSnapshot(spring, empty, empty, empty, empty, empty))
        assertEquals(history, web.viewingTermId)
        assertEquals(history, fixture.dao.getCurrentTerm()?.id)
        val prefs = fixture.dataStore.data.first()
        assertEquals(year, prefs[CampusRepositoryPrefKeys.SAVED_SYNC_XNM])
        assertEquals(semester, prefs[CampusRepositoryPrefKeys.SAVED_SYNC_XQM])
    }
}
