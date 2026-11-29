package cn.edu.haut.campus.core.vault

import androidx.room.withTransaction
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.CourseEntity
import cn.edu.haut.campus.core.database.CourseScheduleRuleEntity
import cn.edu.haut.campus.core.database.OccurrenceOverrideEntity
import cn.edu.haut.campus.core.database.PracticalCourseKey
import cn.edu.haut.campus.core.database.PracticalCourseSchedulingConflictException
import cn.edu.haut.campus.core.database.UnscheduledAcademicCourseEntity
import cn.edu.haut.campus.core.database.automationEntityWritePort
import cn.edu.haut.campus.core.database.currentAccountDatabase
import cn.edu.haut.campus.core.database.currentAccountScope
import cn.edu.haut.campus.core.model.Actor
import cn.edu.haut.campus.core.model.ChangeKind
import cn.edu.haut.campus.core.model.CourseSource
import cn.edu.haut.campus.core.model.EntityRef
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.core.model.OccurrenceRule
import cn.edu.haut.campus.core.model.PeriodTime
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.SchoolProfile
import cn.edu.haut.campus.core.model.Term
import cn.edu.haut.campus.core.timeline.ScheduleOccurrenceExpander
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class PracticalCourseJournalUndoTest {
    private val date = LocalDate.of(2026, 9, 7)
    private val term = Term("2026-2027-1", "2026-2027", 1, date)
    private val otherTerm = Term("2026-2027-2", "2026-2027", 2, date)

    @Test
    fun recentDeletionRestoresOneOccurrenceAndRemovesGeneratedPendingIdempotently() = runSessionTest {
        val fixture = openProfile()
        val (course, rule) = fixture.schedule(pending())
        val before = fixture.occurrenceRules(term)
        assertEquals(listOf(rule.id), before)

        fixture.timetable.deleteCourseScheduleRules(listOf(rule.id))
        fixture.timetable.deleteCourseScheduleRules(listOf(rule.id))
        assertNull(fixture.dao.getCourseById(course.id))
        assertTrue(fixture.dao.getRulesSnapshot().isEmpty())
        assertTrue(fixture.occurrenceRules(term).isEmpty())
        val generated = fixture.dao.getUnscheduledCoursesSnapshot().single()
        val deletion = fixture.recentDeletion(course.id)
        val pendingRef = EntityRef(EntityType.UNSCHEDULED_ACADEMIC_COURSE, course.externalId!!, fixture.scope)
        val child = fixture.journal.history(pendingRef).first().single()
        assertEquals(ChangeKind.CREATED, child.op)
        assertEquals(deletion.ref, child.source?.entity)
        assertEquals(deletion.writeGroupId, child.writeGroupId)

        val result = fixture.journal.revert(deletion.changeId)
        assertEquals(RevertStatus.APPLIED, result.status)
        assertEquals(course, fixture.dao.getCourseById(course.id))
        assertEquals(listOf(rule), fixture.dao.getRulesSnapshot())
        assertTrue(fixture.timetable.unscheduledCoursesFlow.first().isEmpty())
        assertEquals(before, fixture.occurrenceRules(term))
        assertEquals(RevertStatus.ALREADY_REVERTED, fixture.journal.revert(deletion.changeId).status)
        assertEquals(2, fixture.journal.history(pendingRef).first().size)

        assertEquals(RevertStatus.APPLIED, fixture.journal.revert(checkNotNull(result.revertChangeId)).status)
        assertNull(fixture.dao.getCourseById(course.id))
        assertTrue(fixture.occurrenceRules(term).isEmpty())
        assertEquals(listOf(generated), fixture.dao.getUnscheduledCoursesSnapshot())
    }

    @Test
    fun undoRestoresOriginalPendingAndKeepsSameNameAndOtherTerms() = runSessionTest {
        val fixture = openProfile()
        val original = pending()
        val (course, rule) = fixture.schedule(original)
        val otherSource = original.copy(sourceKey = "fixture-other-source")
        val otherSemesterPending = original.copy(termId = otherTerm.id)
        val (_, otherRule) = fixture.schedule(otherSemesterPending)
        val previousRows = setOf(original, otherSource, otherSemesterPending)
        fixture.dao.upsertUnscheduledCourses(previousRows.toList())

        fixture.timetable.deleteCourseScheduleRules(listOf(rule.id))
        assertEquals(listOf(otherRule.id), fixture.occurrenceRules(otherTerm))
        assertEquals(
            setOf(otherSource, otherSemesterPending),
            fixture.dao.getUnscheduledCoursesSnapshot().filterNot { it.termId == term.id && it.sourceKey == original.sourceKey }.toSet()
        )

        assertEquals(RevertStatus.APPLIED, fixture.journal.revert(fixture.recentDeletion(course.id).changeId).status)
        assertEquals(previousRows, fixture.dao.getUnscheduledCoursesSnapshot().toSet())
        assertEquals(setOf(rule, otherRule), fixture.dao.getRulesSnapshot().toSet())
        assertEquals(listOf(rule.id), fixture.occurrenceRules(term))
        assertEquals(listOf(otherRule.id), fixture.occurrenceRules(otherTerm))
    }

    @Test
    fun undoOrdinaryCourseDeletionRestoresRuleWithoutTouchingPending() = runSessionTest {
        val fixture = openProfile()
        val unscheduled = pending()
        val (practice, practiceRule) = fixture.schedule(unscheduled.copy(sourceKey = "other-practice"))
        val course = practice.copy(id = "ordinary-course", externalId = null, source = CourseSource.MANUAL.name)
        val rule = practiceRule.copy(
            id = "ordinary-rule", courseId = course.id, startPeriod = 3, endPeriod = 4, rawRoom = "合成普通教室"
        )
        fixture.dao.upsertCourse(course)
        fixture.dao.upsertRule(rule)
        fixture.dao.upsertUnscheduledCourses(listOf(unscheduled))

        fixture.timetable.deleteCourseScheduleRules(listOf(rule.id))
        assertEquals(listOf(practiceRule.id), fixture.occurrenceRules(term))
        assertEquals(RevertStatus.APPLIED, fixture.journal.revert(fixture.recentDeletion(course.id).changeId).status)
        assertEquals(course, fixture.dao.getCourseById(course.id))
        assertEquals(setOf(practiceRule.id, rule.id), fixture.occurrenceRules(term).toSet())
        assertEquals(listOf(unscheduled), fixture.dao.getUnscheduledCoursesSnapshot())
    }

    @Test
    fun undoLeavesMatchingKeyInAnotherProfile() = runSessionTest {
        val first = openProfile("合成身份一")
        val original = pending()
        val (course, rule) = first.schedule(original)
        first.timetable.deleteCourseScheduleRules(listOf(rule.id))
        val deletion = first.recentDeletion(course.id)
        val formFromFirst = first.dao.getUnscheduledCoursesSnapshot().single()

        val second = openProfile("合成身份二")
        second.dao.upsertUnscheduledCourses(listOf(original))
        assertTrue(second.journal.recent(second.scope, setOf(EntityType.COURSE), 100).first().isEmpty())
        val beforeSecond = second.writeState()
        val failure = runCatching {
            second.timetable.scheduleUnscheduledPracticalCourseWithOccurrences(
                formFromFirst, listOf(OccurrenceRule(DayOfWeek.FRIDAY, 1, 2, setOf(1), "合成其他身份教室"))
            )
        }.exceptionOrNull()
        assertTrue(failure is PracticalCourseSchedulingConflictException)
        assertEquals(beforeSecond, second.writeState())
        sessions().switchProfile(first.session.profileId)
        assertEquals(RevertStatus.APPLIED, first.journal.revert(deletion.changeId).status)
        assertTrue(first.dao.getUnscheduledCoursesSnapshot().isEmpty())
        assertEquals(listOf(rule.id), first.occurrenceRules(term))
        sessions().switchProfile(second.session.profileId)
        assertEquals(listOf(original), second.dao.getUnscheduledCoursesSnapshot())
        assertTrue(second.occurrenceRules(term).isEmpty())
    }

    @Test
    fun undoPreservesNewerPendingAndDoesNotRestoreHalfOfTransaction() = runSessionTest {
        val fixture = openProfile()
        val (course, rule) = fixture.schedule(pending())
        fixture.timetable.deleteCourseScheduleRules(listOf(rule.id))
        val deletion = fixture.recentDeletion(course.id)
        val edited = fixture.dao.getUnscheduledCoursesSnapshot().single().copy(name = "合成同步更新")
        fixture.dao.upsertUnscheduledCourses(listOf(edited))

        assertTrue(runCatching { fixture.journal.revert(deletion.changeId) }.exceptionOrNull() is JournalRevertInvariantException)
        assertEquals(deletion, fixture.recentDeletion(course.id))
        assertNull(fixture.dao.getCourseById(course.id))
        assertTrue(fixture.dao.getRulesSnapshot().isEmpty())
        assertEquals(listOf(edited), fixture.dao.getUnscheduledCoursesSnapshot())
        assertTrue(fixture.occurrenceRules(term).isEmpty())
    }

    @Test
    fun undoWinsAgainstQueuedMatrixSaveAndKeepsRestoredSchedule() = runSessionTest {
        val fixture = openProfile()
        val original = pending()
        val submittedMatrix = listOf(
            OccurrenceRule(DayOfWeek.MONDAY, 1, 2, setOf(1), "合成周一教室"),
            OccurrenceRule(DayOfWeek.WEDNESDAY, 3, 4, setOf(1), "合成周三教室")
        )
        fixture.dao.upsertUnscheduledCourses(listOf(original))
        fixture.timetable.scheduleUnscheduledPracticalCourseWithOccurrences(original, submittedMatrix)
        val course = fixture.dao.getCoursesSnapshot().single()
        val rules = fixture.dao.getRulesSnapshot().toSet()
        fixture.timetable.deleteCourseScheduleRules(rules.map { it.id })
        val formSnapshot = fixture.timetable.unscheduledCoursesFlow.first().single()
        val deletion = fixture.recentDeletion(course.id)

        val (restored, failure) = fixture.commitFirstThenCompetingWrite(
            first = {
                assertEquals(RevertStatus.APPLIED, fixture.journal.revert(deletion.changeId).status)
                fixture.writeState()
            },
            competing = {
                runCatching {
                    fixture.timetable.scheduleUnscheduledPracticalCourseWithOccurrences(
                        formSnapshot, listOf(OccurrenceRule(DayOfWeek.FRIDAY, 1, 2, setOf(1), "合成过期教室"))
                    )
                }.exceptionOrNull()
            }
        )

        assertTrue(failure is PracticalCourseSchedulingConflictException)
        assertEquals(restored, fixture.writeState())
        assertEquals(setOf(course), restored.courses)
        assertEquals(rules, restored.rules)
        assertTrue(restored.pending.isEmpty())
        assertEquals(listOf(rules.single { it.weekdayIso == DayOfWeek.MONDAY.value }.id), fixture.occurrenceRules(term))
    }

    @Test
    fun undoCannotCreateASecondCourseAfterPendingWasScheduledAgain() = runSessionTest {
        val fixture = openProfile()
        val (course, rule) = fixture.schedule(pending())
        fixture.timetable.deleteCourseScheduleRules(listOf(rule.id))
        val deletion = fixture.recentDeletion(course.id)
        val formSnapshot = fixture.dao.getUnscheduledCoursesSnapshot().single()
        val (scheduled, failure) = fixture.commitFirstThenCompetingWrite(
            first = {
                fixture.timetable.scheduleUnscheduledPracticalCourseWithOccurrences(
                    formSnapshot, listOf(OccurrenceRule(DayOfWeek.MONDAY, 3, 4, setOf(1), "合成新教室"))
                )
                fixture.writeState()
            },
            competing = { runCatching { fixture.journal.revert(deletion.changeId) }.exceptionOrNull() }
        )
        val newCourse = scheduled.courses.single()
        val newRule = scheduled.rules.single()

        assertFalse(course.id == newCourse.id)
        assertTrue(failure is JournalRevertInvariantException)
        assertEquals(scheduled, fixture.writeState())
        assertEquals(deletion, fixture.recentDeletion(course.id))
        assertEquals(listOf(newCourse), fixture.dao.getCoursesSnapshot())
        assertEquals(listOf(newRule), fixture.dao.getRulesSnapshot())
        assertTrue(fixture.dao.getUnscheduledCoursesSnapshot().isEmpty())
        assertEquals(listOf(newRule.id), fixture.occurrenceRules(term))
    }

    @Test
    fun matrixSaveUsesCurrentPendingFieldsAndLeavesOtherSourcesAndTerms() = runSessionTest {
        val fixture = openProfile()
        val stale = pending()
        val (course, _) = fixture.schedule(stale)
        val refreshed = stale.copy(teacher = "合成更新教师")
        val otherTermRow = stale.copy(termId = otherTerm.id)
        val otherSource = stale.copy(sourceKey = "fixture-other-source")
        fixture.dao.upsertUnscheduledCourses(listOf(refreshed, otherTermRow, otherSource))
        val before = fixture.writeState()
        val matrix = listOf(OccurrenceRule(DayOfWeek.FRIDAY, 1, 2, setOf(1), "合成新教室"))

        val failure = runCatching {
            fixture.timetable.scheduleUnscheduledPracticalCourseWithOccurrences(stale, matrix)
        }.exceptionOrNull()
        assertTrue(failure is PracticalCourseSchedulingConflictException)
        assertEquals(before, fixture.writeState())

        fixture.timetable.scheduleUnscheduledPracticalCourseWithOccurrences(refreshed, matrix)
        assertEquals(refreshed.teacher, fixture.dao.getCourseById(course.id)?.teacher)
        assertEquals(DayOfWeek.FRIDAY.value, fixture.dao.getRulesSnapshot().single().weekdayIso)
        assertEquals(setOf(otherTermRow, otherSource), fixture.dao.getUnscheduledCoursesSnapshot().toSet())
    }

    @Test
    fun legacyCourseSnapshotStillRestoresWhenNoPendingConflicts() = runSessionTest {
        val fixture = openProfile()
        val (course, rule) = fixture.schedule(pending())
        val deletion = fixture.legacyDelete(course, rule)

        assertEquals(RevertStatus.APPLIED, fixture.journal.revert(deletion.changeId).status)
        assertEquals(course, fixture.dao.getCourseById(course.id))
        assertEquals(listOf(rule), fixture.dao.getRulesSnapshot())
        assertEquals(listOf(rule.id), fixture.occurrenceRules(term))
    }

    @Test
    fun legacyCourseSnapshotLeavesUnattributedPendingUntouched() = runSessionTest {
        val fixture = openProfile()
        val original = pending()
        val (course, rule) = fixture.schedule(original)
        val deletion = fixture.legacyDelete(course, rule)
        fixture.dao.upsertUnscheduledCourses(listOf(original))

        assertTrue(runCatching { fixture.journal.revert(deletion.changeId) }.exceptionOrNull() is JournalRevertInvariantException)
        assertEquals(deletion, fixture.recentDeletion(course.id))
        assertEquals(listOf(original), fixture.dao.getUnscheduledCoursesSnapshot())
        assertNull(fixture.dao.getCourseById(course.id))
        assertTrue(fixture.occurrenceRules(term).isEmpty())
    }

    private fun sessions() = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())

    private fun runSessionTest(block: suspend () -> Unit) {
        val finished = CountDownLatch(1)
        val failure = AtomicReference<Throwable?>()
        thread(name = "排课撤销回归", isDaemon = true) {
            try {
                runBlocking { withTimeout(45_000) { block() } }
            } catch (error: Throwable) {
                failure.set(error)
            } finally {
                finished.countDown()
            }
        }
        // 账号切换需要在主线程清理 WebView 会话。
        while (!finished.await(20, TimeUnit.MILLISECONDS)) {
            ShadowLooper.shadowMainLooper().idle()
        }
        failure.get()?.let { throw it }
    }

    private suspend fun openProfile(label: String = "合成排课身份"): Fixture {
        VaultRuntimeInstaller.install()
        val coordinator = sessions()
        coordinator.initialize()
        val school = SchoolProfile(id = SchoolId("fixture-school"), displayName = "合成排课学校")
        val profile = coordinator.createOfflineProfile(school, label)
        return Fixture(coordinator.switchProfile(profile.id))
    }

    private fun pending() = UnscheduledAcademicCourseEntity(
        termId = term.id,
        sourceKey = "fixture-practice-source",
        sourceId = "fixture-origin",
        name = "合成实践课",
        teacher = "合成教师",
        creditPlain = "2.0",
        rawWeeks = "1周",
        category = "原有待排",
        syncedAtEpochMilli = 1_000L
    )

    private data class WriteState(
        val courses: Set<CourseEntity>,
        val rules: Set<CourseScheduleRuleEntity>,
        val overrides: Set<OccurrenceOverrideEntity>,
        val pending: Set<UnscheduledAcademicCourseEntity>,
        val journalCount: Int,
        val outboxCount: Int,
        val searchCount: Int
    )

    private inner class Fixture(val session: ActiveSession) {
        private val repository = session.repository
        private val database = repository.currentAccountDatabase
        val scope = repository.currentAccountScope
        val journal = repository.automationEntityWritePort as RoomVaultJournal
        val timetable = repository.timetableRepository
        val dao = database.campusDao()

        suspend fun writeState() = WriteState(
            courses = dao.getCoursesSnapshot().toSet(),
            rules = dao.getRulesSnapshot().toSet(),
            overrides = dao.getOccurrenceOverridesSnapshot().toSet(),
            pending = dao.getUnscheduledCoursesSnapshot().toSet(),
            journalCount = database.vaultDao().countEntityJournal(),
            outboxCount = database.vaultDao().countDomainOutbox(),
            searchCount = database.vaultDao().countSearchDocs()
        )

        suspend fun <A, B> commitFirstThenCompetingWrite(
            first: suspend () -> A,
            competing: suspend () -> B
        ): Pair<A, B> = coroutineScope {
            val firstWrote = CompletableDeferred<Unit>()
            val allowCommit = CompletableDeferred<Unit>()
            val initialWriter = async {
                database.withTransaction {
                    val result = first()
                    firstWrote.complete(Unit)
                    allowCommit.await()
                    result
                }
            }
            firstWrote.await()
            val competingWriter = async(start = CoroutineStart.UNDISPATCHED) { competing() }
            allowCommit.complete(Unit)
            initialWriter.await() to competingWriter.await()
        }

        suspend fun schedule(row: UnscheduledAcademicCourseEntity): Pair<CourseEntity, CourseScheduleRuleEntity> {
            dao.upsertUnscheduledCourses(listOf(row))
            timetable.scheduleUnscheduledPracticalCourse(
                row, "合成实践教室", DayOfWeek.MONDAY, startPeriod = 1, endPeriod = 2, weeks = setOf(1)
            )
            val key = PracticalCourseKey(row.termId, row.sourceKey)
            val course = dao.getCoursesSnapshot().single { key.matches(it) }
            return course to dao.getRulesSnapshot().single { it.courseId == course.id }
        }

        suspend fun recentDeletion(courseId: String): EntityChange {
            val deletion = journal.recent(scope, setOf(EntityType.COURSE), 100).first().first { it.ref.id == courseId }
            assertEquals(ChangeKind.DELETED, deletion.op)
            assertNull(deletion.revertedByChangeId)
            return journal.history(deletion.ref).first().single { it.changeId == deletion.changeId }
        }

        suspend fun legacyDelete(course: CourseEntity, rule: CourseScheduleRuleEntity): EntityChange {
            val ref = EntityRef(EntityType.COURSE, course.id, scope)
            journal.write(ref, Actor.USER, actorDetail = "course-rule-delete") {
                database.withTransaction {
                    dao.deleteRuleById(rule.id)
                    dao.deleteCourseById(course.id)
                }
            }
            val deletion = recentDeletion(course.id)
            assertNotNull(deletion.before)
            assertEquals("course-aggregate/v1", parseCanonicalObject(checkNotNull(deletion.before)).requiredString("format"))
            return deletion
        }

        suspend fun occurrenceRules(forTerm: Term): List<String?> =
            ScheduleOccurrenceExpander.expandDate(
                date = date,
                term = forTerm,
                courses = timetable.coursesFlow.first(),
                rules = timetable.rulesFlow.first(),
                periodTimes = listOf(
                    PeriodTime("fixture-period-1", forTerm.timeTableId, 1, LocalTime.of(8, 0), LocalTime.of(8, 45)),
                    PeriodTime("fixture-period-2", forTerm.timeTableId, 2, LocalTime.of(8, 55), LocalTime.of(9, 40)),
                    PeriodTime("fixture-period-3", forTerm.timeTableId, 3, LocalTime.of(10, 0), LocalTime.of(10, 45)),
                    PeriodTime("fixture-period-4", forTerm.timeTableId, 4, LocalTime.of(10, 55), LocalTime.of(11, 40))
                ),
                calendarOverrides = emptyList(),
                occurrenceOverrides = timetable.occurrenceOverridesFlow.first()
            ).active.map { it.ruleId }
    }
}
