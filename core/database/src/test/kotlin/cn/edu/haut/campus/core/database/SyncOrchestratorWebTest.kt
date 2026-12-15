package cn.edu.haut.campus.core.database

import cn.edu.haut.campus.core.academic.HautZfsoftParser
import cn.edu.haut.campus.core.model.CourseSource
import kotlinx.coroutines.flow.first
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

/** 合成教务报文经真实编排器、Room、偏好和提醒回调写入，逐行检查部分失败的影响范围。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class SyncOrchestratorWebTest {
    private lateinit var fixture: RepairTestFixture
    private val dao get() = fixture.dao
    private val sync get() = fixture.repository.syncOrchestrator
    private val term = "2026-2027-1"
    private val missing = WebAcademicSnapshot(
        term, WebAcademicRows.Failed, WebAcademicRows.Failed, WebAcademicRows.Failed,
        WebAcademicRows.Failed, WebAcademicRows.Failed
    )
    private val empty = WebAcademicRows.Complete<Nothing>(emptyList())

    @Before
    fun setUp() {
        fixture = RepairTestFixture.create(RuntimeEnvironment.getApplication())
    }

    @After
    fun tearDown() = fixture.close()

    private fun grade() = HautZfsoftParser.parseGradesJson(
        """{"items":[{"kcmc":"高数","xnm":"2026","xqm":"3","cj":"88"}]}"""
    ).single()

    private fun exam() = HautZfsoftParser.parseExamsJson(
        """{"items":[{"kcmc":"高数","xnm":"2026","xqm":"3"}]}"""
    ).single()

    private suspend fun seedTimetable() {
        val parsed = HautZfsoftParser.parseTimetableWithBreakdown(
            """{"kbList":[{"kcmc":"高数","xqj":"1","jcs":"1-2","zcd":"1-8周"}],
                "sjkList":[{"kcmc":"实习","qsjsz":"第9周"}]}"""
        )
        sync.applyWebAcademicSync(
            missing.copy(
                timetable = WebAcademicRows.Complete(parsed.allCandidates),
                practices = WebAcademicRows.Complete(parsed.unscheduledCourses)
            )
        )
    }

    @Test
    fun failedTimetableWithSuccessfulGradesKeepsScheduleAndReminderRows() = runBlocking {
        seedTimetable()
        val courses = dao.getCoursesSnapshot()
        val rules = dao.getRulesSnapshot()
        val pending = dao.getUnscheduledCoursesSnapshot()
        val audits = dao.observeImportAudits().first()
        val terms = dao.observeTerms().first()
        val reminders = fixture.database.reminderDao()
        val task = ReminderTaskEntity(
            id = "提醒", taskKey = "任务", eventKey = rules.single().id, eventType = "CLASS",
            reminderKind = "START", eventRevision = "1", policyRevision = "1", eventStartAtEpochMs = 9000L,
            originalScheduledAtEpochMs = 8000L, scheduledAtEpochMs = 8000L, status = "PENDING",
            schedulerState = "SCHEDULED", generation = 3, snoozeCount = 0, maxSnoozes = 2,
            claimedAtEpochMs = null, deliveredAtEpochMs = null, lastActionAtEpochMs = null,
            scheduleMode = "EXACT", lastErrorCode = null, createdAtEpochMs = 1L, updatedAtEpochMs = 2L
        )
        reminders.upsertTask(task)
        val events = mutableListOf<String>()
        fixture.repository.onScheduleOrPolicyChangedListener = { events.add(it) }
        val incoming = grade()
        val saved = sync.applyWebAcademicSync(
            missing.copy(practices = empty, grades = WebAcademicRows.Complete(listOf(incoming)))
        )
        assertFalse(saved.complete)
        assertNull(saved.practices.rowsOrNull)
        assertEquals(listOf(incoming.toEntity()), dao.getGradeAttemptsSnapshot())
        assertEquals(courses, dao.getCoursesSnapshot())
        assertEquals(rules, dao.getRulesSnapshot())
        assertEquals("实习", pending.single().name)
        assertEquals(pending, dao.getUnscheduledCoursesSnapshot())
        assertEquals(terms, dao.observeTerms().first())
        assertEquals(audits, dao.observeImportAudits().first())
        assertEquals(listOf(task), reminders.getAllActiveTasksSnapshot())
        assertTrue(events.isEmpty())
        assertNull(fixture.dataStore.data.first()[CampusRepositoryPrefKeys.LAST_AUTO_SYNC_MS])
    }

    @Test
    fun confirmedEmptyOnlyRemovesUneditedOfficialRowsInItsScope() = runBlocking {
        seedTimetable()
        val course = dao.getCoursesSnapshot().single()
        val rule = dao.getRulesSnapshot().single()
        val kept = listOf(
            course.copy(id = "手调", userModified = true),
            course.copy(id = "手填", source = CourseSource.MANUAL.name),
            course.copy(id = "文件", source = CourseSource.CSV_ICS.name),
            course.copy(id = "实践", externalId = "sjk:$term:实践")
        ).map {
            dao.upsertCourse(it)
            rule.copy(id = it.id, courseId = it.id)
        } + rule.copy(id = "手调节次", userModified = true) + rule.copy(id = "另一学期", termId = "2025-2026-2")
        dao.upsertRules(kept)
        val pending = dao.getUnscheduledCoursesSnapshot()
        sync.applyWebAcademicSync(missing.copy(timetable = empty, practices = WebAcademicRows.Partial))
        assertEquals(kept.toSet(), dao.getRulesSnapshot().toSet())
        assertEquals(pending, dao.getUnscheduledCoursesSnapshot())
        sync.applyWebAcademicSync(missing.copy(timetable = empty, practices = empty))
        assertTrue(dao.getUnscheduledCoursesSnapshot().isEmpty())
        assertEquals(kept.toSet(), dao.getRulesSnapshot().toSet())
    }

    @Test
    fun incompletePagesAndManualKeyCollisionsLeaveOldRowsIntact() = runBlocking {
        val grade = grade()
        val exam = exam()
        val officialGrade = grade.toEntity()
        val manualGrade = officialGrade.copy(id = "手填成绩", source = CourseSource.MANUAL.name)
        val officialExam = exam.toEntity().copy(originTermId = term)
        val manualExam = officialExam.copy(id = "手填考试", originTermId = null)
        val otherTerm = "2025-2026-2"
        val olderExam = officialExam.copy(id = "历史考试", termId = otherTerm, originTermId = otherTerm)
        val grades = listOf(officialGrade, manualGrade)
        val exams = listOf(officialExam, manualExam, olderExam)
        dao.upsertGradeAttempts(grades)
        dao.upsertExamSchedules(exams)
        sync.applyWebAcademicSync(missing.copy(grades = WebAcademicRows.Partial, targetExams = WebAcademicRows.Partial))
        assertEquals(grades.toSet(), dao.getGradeAttemptsSnapshot().toSet())
        assertEquals(exams.toSet(), dao.getExamSchedulesSnapshot().toSet())
        val collision = sync.applyWebAcademicSync(
            missing.copy(
                grades = WebAcademicRows.Complete(listOf(grade.copy(id = manualGrade.id))),
                targetExams = WebAcademicRows.Complete(listOf(exam.copy(id = manualExam.id)))
            )
        )
        assertFalse(collision.hasUpdates)
        assertEquals(grades.toSet(), dao.getGradeAttemptsSnapshot().toSet())
        assertEquals(exams.toSet(), dao.getExamSchedulesSnapshot().toSet())
        sync.applyWebAcademicSync(missing.copy(grades = empty, targetExams = empty, otherExams = empty))
        assertEquals(listOf(manualGrade), dao.getGradeAttemptsSnapshot())
        assertEquals(setOf(manualExam, olderExam), dao.getExamSchedulesSnapshot().toSet())
    }

    @Test
    fun otherTermsNeverSupplyOrClearTheIncompleteTarget() = runBlocking {
        val target = exam()
        val original = target.toEntity().copy(originTermId = term)
        dao.upsertExamSchedules(listOf(original))
        val other = target.copy(id = "另一学期", termId = "2025-2026-2")
        val result = sync.applyWebAcademicSync(
            missing.copy(
                targetExams = WebAcademicRows.Complete(listOf(other)),
                otherExams = WebAcademicRows.Complete(listOf(other))
            )
        )
        assertEquals(WebAcademicRows.Partial, result.targetExams)
        assertEquals(setOf(original, other.toEntity().copy(originTermId = other.termId)), dao.getExamSchedulesSnapshot().toSet())
    }
}
