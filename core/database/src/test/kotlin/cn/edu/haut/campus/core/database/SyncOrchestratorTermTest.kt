package cn.edu.haut.campus.core.database

import androidx.datastore.preferences.core.edit
import cn.edu.haut.campus.core.academic.HautLiveSyncResult
import cn.edu.haut.campus.core.academic.HautZfsoftParser
import cn.edu.haut.campus.core.academic.UnscheduledAcademicCourse
import cn.edu.haut.campus.core.academic.syncSummaryText
import cn.edu.haut.campus.core.academic.withVerifiedExams
import cn.edu.haut.campus.core.model.AcademicTermResolver
import cn.edu.haut.campus.core.model.CourseSource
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

    private fun directSnapshot() = HautLiveSyncResult(
        termId = spring,
        studentProfile = null,
        timetableCandidates = emptyList(),
        gradeAttempts = HautZfsoftParser.parseGradesJson(
            """{"items":[{"kcmc":"合成课","xnm":"2025","xqm":"12","cj":"86"}]}"""
        ),
        examItems = HautZfsoftParser.parseExamsJson(
            """{"items":[{"kcmc":"合成课","xnm":"2025","xqm":"12","kssj":"2026-06-20(09:00-11:00)"}]}"""
        ),
        gradesComplete = true,
        examsComplete = true,
        completedExamTermIds = setOf(spring)
    )

    @Test
    fun directSyncReplacesOnlyOfficialRowsEvenWhenConfirmedEmpty() = runBlocking {
        val dao = fixture.dao
        val source = directSnapshot()
        val grade = source.gradeAttempts.single().toEntity()
        val exam = source.examItems.single().toEntity().copy(originTermId = spring)
        val localGrades = setOf(
            grade.copy(id = "手填成绩", source = CourseSource.MANUAL.name),
            grade.copy(id = "文件成绩", source = CourseSource.CSV_ICS.name)
        )
        val localExams = setOf(
            exam.copy(id = "手填考试", originTermId = null),
            exam.copy(id = "其他学期", termId = autumn, originTermId = autumn),
            exam.copy(id = "跨学期同指纹手填考试", termId = autumn, originTermId = null),
            exam.copy(id = "待核对来源", originTermId = autumn)
        )
        dao.upsertGradeAttempts(localGrades.toList() + grade.copy(id = "旧教务成绩"))
        dao.upsertExamSchedules(localExams.toList() + exam.copy(id = "旧教务考试"))

        val applied = sync.applyLiveSyncData(source)
        assertTrue(applied.gradesComplete && applied.examsComplete)
        assertEquals(localGrades + grade, dao.getGradeAttemptsSnapshot().toSet())
        assertEquals(localExams + exam, dao.getExamSchedulesSnapshot().toSet())

        sync.applyLiveSyncData(source.copy(gradeAttempts = emptyList(), examItems = emptyList()))
        assertEquals(localGrades, dao.getGradeAttemptsSnapshot().toSet())
        assertEquals(localExams, dao.getExamSchedulesSnapshot().toSet())
    }

    @Test
    fun directSyncRejectsCollisionsBeforeRemovalAndKeepsPreviousGpa() = runBlocking {
        val dao = fixture.dao
        val source = directSnapshot()
        val grade = source.gradeAttempts.single().toEntity()
        val exam = source.examItems.single().toEntity()
        // 远端读取结束后才写入同键手填行。不能先删其他旧行，再发现冲突。
        val grades = listOf(grade.copy(source = CourseSource.MANUAL.name), grade.copy(id = "旧教务成绩"))
        val exams = listOf(exam.copy(originTermId = null), exam.copy(id = "旧教务考试", originTermId = spring))
        dao.upsertGradeAttempts(grades)
        dao.upsertExamSchedules(exams)
        fixture.dataStore.edit {
            it[CampusRepositoryPrefKeys.OFFICIAL_GPA] = "3.25"
            it[CampusRepositoryPrefKeys.LAST_AUTO_SYNC_MS] = 7L
        }
        val events = mutableListOf<String>()
        fixture.repository.onScheduleOrPolicyChangedListener = { events.add(it) }

        val result = sync.applyLiveSyncData(source, overwriteUserConflicts = true)
        assertFalse(result.gradesComplete)
        assertFalse(result.examsComplete)
        assertFalse(result.targetTermExamsComplete)
        assertTrue(result.completedExamTermIds.isEmpty())
        assertEquals(2, result.syncWarnings.size)
        assertFalse("EXAMS_IMPORTED" in events)
        assertEquals(grades.toSet(), dao.getGradeAttemptsSnapshot().toSet())
        assertEquals(exams.toSet(), dao.getExamSchedulesSnapshot().toSet())
        val prefs = fixture.dataStore.data.first()
        assertEquals("3.25", prefs[CampusRepositoryPrefKeys.OFFICIAL_GPA])
        assertEquals(7L, prefs[CampusRepositoryPrefKeys.LAST_AUTO_SYNC_MS])
    }

    @Test
    fun directSyncIncompleteTargetCannotBeReplacedByHistory() = runBlocking {
        val dao = fixture.dao
        val source = directSnapshot()
        val grade = source.gradeAttempts.single().toEntity().copy(id = "旧成绩")
        val target = source.examItems.single().toEntity().copy(id = "旧目标考试", originTermId = spring)
        val history = source.examItems.single().copy(id = "新历史考试", termId = autumn)
        val manual = history.toEntity().copy(id = "历史手填", originTermId = null)
        dao.upsertGradeAttempts(listOf(grade))
        dao.upsertExamSchedules(listOf(target, manual, manual.copy(id = "旧历史考试", originTermId = autumn)))

        val result = sync.applyLiveSyncData(
            source.copy(
                gradesComplete = false, examsComplete = false, targetTermExamsComplete = false,
                completedExamTermIds = setOf(spring, autumn), examItems = source.examItems + history
            )
        )
        assertEquals(setOf(autumn), result.completedExamTermIds)
        assertEquals(listOf(grade), dao.getGradeAttemptsSnapshot())
        assertEquals(
            setOf(target, manual, history.toEntity().copy(originTermId = autumn)),
            dao.getExamSchedulesSnapshot().toSet()
        )
    }

    @Test
    fun manualGradeMergeCannotOverwriteAnOfficialKey() = runBlocking {
        val source = directSnapshot()
        sync.applyLiveSyncData(source)
        val grade = source.gradeAttempts.single()
        val result = runCatching {
            fixture.repository.gradesRepository.saveImportedGrades(
                listOf(grade.copy(id = "新手填", source = CourseSource.MANUAL), grade.copy(source = CourseSource.MANUAL))
            )
        }
        assertTrue(result.exceptionOrNull() is IllegalStateException)
        assertEquals(listOf(grade.toEntity()), fixture.dao.getGradeAttemptsSnapshot())
    }

    @Test
    fun directSyncRejectsWrongSourceAndCrossTermKeysIndependently() = runBlocking {
        val dao = fixture.dao
        val source = directSnapshot()
        val grade = source.gradeAttempts.single()
        val exam = source.examItems.single()
        val oldGrade = grade.toEntity().copy(id = "旧成绩")
        val otherTerm = exam.toEntity().copy(termId = autumn, originTermId = autumn)
        dao.upsertGradeAttempts(listOf(oldGrade))
        dao.upsertExamSchedules(listOf(otherTerm))

        val rejected = sync.applyLiveSyncData(source.copy(gradeAttempts = listOf(grade.copy(source = CourseSource.MANUAL))))
        assertFalse(rejected.gradesComplete)
        assertFalse(rejected.examsComplete)
        assertEquals(listOf(oldGrade), dao.getGradeAttemptsSnapshot())
        assertEquals(listOf(otherTerm), dao.getExamSchedulesSnapshot())

        val partial = sync.applyLiveSyncData(source)
        assertTrue(partial.gradesComplete)
        assertFalse(partial.examsComplete)
        assertEquals(listOf(grade.toEntity()), dao.getGradeAttemptsSnapshot())
        assertEquals(listOf(otherTerm), dao.getExamSchedulesSnapshot())
    }

    @Test
    fun missingPracticesKeepPendingAndScheduledRowsEvenWithOverwrite() = runBlocking {
        val dao = fixture.dao
        val source = directSnapshot()
        val courses = listOf("校内实践", "集中实习").map {
            UnscheduledAcademicCourse(it, it, null, null, "第8周", "集中")
        }
        sync.applyLiveSyncData(source.copy(unscheduledCourses = courses))
        fixture.repository.timetableRepository.scheduleUnscheduledPracticalCourse(
            unscheduled = dao.getUnscheduledCoursesSnapshot().first(), rawRoom = "合成场地",
            weekday = java.time.DayOfWeek.WEDNESDAY, startPeriod = 3, endPeriod = 4, weeks = setOf(8)
        )
        val scheduled = dao.getRulesSnapshot().single()
        val pending = dao.getUnscheduledCoursesSnapshot().single()
        fixture.dataStore.edit { it[CampusRepositoryPrefKeys.LAST_ACADEMIC_DATA_SYNC_MS] = 12L }
        for (body in listOf("""{"kbList":[]}""", """{"kbList":[],"sjkList":null}""")) {
            val parsed = HautZfsoftParser.parseTimetableWithBreakdown(body)
            val applied = sync.applyLiveSyncData(
                source.copy(unscheduledCourses = parsed.unscheduledCourses, practicesComplete = parsed.practicesComplete),
                overwriteUserConflicts = true
            )
            assertFalse(applied.practicesComplete)
            assertTrue(applied.syncSummaryText().contains("实践课同步未完成"))
            assertEquals(listOf(scheduled), dao.getRulesSnapshot())
            assertEquals(listOf(pending), dao.getUnscheduledCoursesSnapshot())
            assertEquals(12L, fixture.dataStore.data.first()[CampusRepositoryPrefKeys.LAST_ACADEMIC_DATA_SYNC_MS])
        }
        val empty = HautZfsoftParser.parseTimetableWithBreakdown("""{"kbList":[],"sjkList":[]}""")
        sync.applyLiveSyncData(source.copy(practicesComplete = empty.practicesComplete))
        assertTrue(dao.getUnscheduledCoursesSnapshot().isEmpty())
        assertEquals(listOf(scheduled), dao.getRulesSnapshot())
    }

    @Test
    fun conflictingTargetExamsKeepLocalRowsAndOnlyReplaceVerifiedHistory() = runBlocking {
        val dao = fixture.dao
        val source = directSnapshot()
        val target = source.examItems.single()
        val old = target.toEntity().copy(rawRoom = "本机考场", originTermId = spring)
        val other = target.copy(id = "新历史考试", termId = autumn)
        dao.upsertExamSchedules(listOf(old))
        fixture.dataStore.edit { it[CampusRepositoryPrefKeys.LAST_ACADEMIC_DATA_SYNC_MS] = 123L }
        for (fromTarget in listOf(listOf(target), emptyList(), null)) {
            val snapshot = source.withVerifiedExams(fromTarget, listOf(target.copy(rawRoom = "不同考场"), other))
            val applied = sync.applyLiveSyncData(snapshot)
            assertFalse(applied.examsComplete)
            assertFalse(applied.targetTermExamsComplete)
            assertTrue(applied.syncWarnings.isNotEmpty())
            assertEquals(setOf(autumn), applied.completedExamTermIds)
            assertEquals(setOf(old, other.toEntity().copy(originTermId = autumn)), dao.getExamSchedulesSnapshot().toSet())
            assertEquals(123L, fixture.dataStore.data.first()[CampusRepositoryPrefKeys.LAST_ACADEMIC_DATA_SYNC_MS])
        }
        sync.applyLiveSyncData(source.withVerifiedExams(emptyList(), null))
        assertTrue(old in dao.getExamSchedulesSnapshot())
        val matching = source.withVerifiedExams(listOf(target), listOf(other, target.copy(syncedAt = java.time.Instant.EPOCH)))
        assertTrue(sync.applyLiveSyncData(matching).targetTermExamsComplete)
        assertTrue(target.toEntity().copy(originTermId = spring) in dao.getExamSchedulesSnapshot())
        sync.applyLiveSyncData(source.withVerifiedExams(emptyList(), listOf(other)))
        assertEquals(listOf(other.toEntity().copy(originTermId = autumn)), dao.getExamSchedulesSnapshot())
    }
}
