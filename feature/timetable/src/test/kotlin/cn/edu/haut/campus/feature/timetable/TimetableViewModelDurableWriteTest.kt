package cn.edu.haut.campus.feature.timetable

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.ViewModel
import androidx.room.Room
import cn.edu.haut.campus.core.database.AccountProfileEntity
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.database.PracticalCourseSchedulingConflictException
import cn.edu.haut.campus.core.database.UnscheduledAcademicCourseEntity
import cn.edu.haut.campus.core.model.OccurrenceOverride
import cn.edu.haut.campus.core.model.OccurrenceRule
import cn.edu.haut.campus.feature.timetable.state.TimetableUiAction
import cn.edu.haut.campus.feature.timetable.state.TimetableWriteKind
import cn.edu.haut.campus.feature.timetable.state.UnscheduledPracticalCourseUiModel
import java.io.File
import java.time.DayOfWeek
import java.time.LocalTime
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 组装内存 Room/DataStore 与真实 CampusRepository；反射只用于跨模块测试装配，不进入生产路径。 */
private class DurableWriteViewModelFixture(
    val database: HautDatabase,
    val repository: CampusRepository,
    private val storeFile: File,
    private val dataStoreScope: CoroutineScope,
    val profile: AccountProfileEntity
) {
    val dao get() = database.campusDao()
    private val viewModels = mutableListOf<TimetableViewModel>()

    fun startViewModel(writeExecutor: TimetableWriteExecutor): TimetableViewModel =
        TimetableViewModel(repository, writeExecutor).also { viewModels += it }

    suspend fun close() {
        viewModels.forEach { clearViewModelForNavigationRace(it) }
        dataStoreScope.coroutineContext.job.cancelAndJoin()
        database.close()
        storeFile.delete()
    }

    companion object {
        fun create(context: Context, profileSeed: String): DurableWriteViewModelFixture {
            val database = Room.inMemoryDatabaseBuilder(context, HautDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            val storeFile = File.createTempFile("durable_write_vm_test_", ".preferences_pb")
            val dataStoreScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            val dataStore = PreferenceDataStoreFactory.create(
                scope = dataStoreScope,
                produceFile = { storeFile }
            )
            val profile = AccountProfileEntity(
                id = profileSeed,
                accountId = "acct_" + profileSeed,
                schoolId = "haut",
                schoolName = "河南工业大学",
                province = "河南省",
                city = "郑州市",
                campusId = "lianhuajie",
                campusName = "莲花街校区",
                timeZoneId = "Asia/Shanghai",
                label = "耐用写合成账号",
                isLegacy = false,
                databaseName = "durable_write_test.db",
                preferencesName = "durable_write_test_prefs",
                createdAtEpochMs = 1_000L
            )
            val repository = instantiateRepository(context, database, dataStore, profile)
            return DurableWriteViewModelFixture(database, repository, storeFile, dataStoreScope, profile)
        }

        private fun instantiateRepository(
            context: Context,
            database: HautDatabase,
            dataStore: DataStore<Preferences>,
            profile: AccountProfileEntity
        ): CampusRepository {
            val constructor = CampusRepository::class.java.declaredConstructors
                .single { it.parameterCount == 6 }
            constructor.isAccessible = true
            val repository = constructor.newInstance(context, database, dataStore, profile, null, null) as CampusRepository
            val sessionField = CampusRepository::class.java.getDeclaredField("activeSessionGeneration")
            sessionField.isAccessible = true
            sessionField.set(repository, 1L)
            return repository
        }
    }
}

private suspend fun clearViewModelForNavigationRace(viewModel: TimetableViewModel) {
    val method = ViewModel::class.java.getDeclaredMethod("onCleared")
    method.isAccessible = true
    method.invoke(viewModel)
    // 关闭测试数据库前等待读侧协程退出。耐用写入仍由单独的 writeScope 执行。
    val field = TimetableViewModel::class.java.getDeclaredField("scope")
    field.isAccessible = true
    val readScope = field.get(viewModel) as CoroutineScope
    readScope.coroutineContext.job.join()
}


/** 端到端级 JVM 竞态：ViewModel dispatch 后立刻清 owner，手动新增课仍落 Room。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TimetableViewModelDurableWriteTest {

    @Test
    fun addManualCourseSurvivesImmediateViewModelClearRace() = runBlocking {
        val fixture = DurableWriteViewModelFixture.create(
            RuntimeEnvironment.getApplication(),
            "prof_tt_durable_" + System.nanoTime()
        )
        val writeStarted = CompletableDeferred<Unit>()
        val releaseWrite = CompletableDeferred<Unit>()
        val writeFinished = CompletableDeferred<Unit>()
        val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val executor = TimetableWriteExecutor(
                writeScope = writeScope,
                runner = object : TimetableSessionWriteRunner {
                    override suspend fun <T : Any> withActiveSessionWrite(
                        profileId: String,
                        sessionGeneration: Long,
                        write: suspend () -> T
                    ): T? {
                        writeStarted.complete(Unit)
                        releaseWrite.await()
                        return write()
                    }
                },
                afterSuccessfulWrite = { writeFinished.complete(Unit) }
            )
            val viewModel = fixture.startViewModel(executor)
            val termId = "2026-2027-1"

            viewModel.onAction(
                TimetableUiAction.AddManualCourse(
                    termId = termId,
                    name = "离场竞态新增课",
                    teacher = null,
                    rawRoom = "竞态教室",
                    weekday = DayOfWeek.MONDAY.value,
                    startPeriod = 1,
                    endPeriod = 2,
                    weeks = setOf(1),
                    colorArgb = 0xFF0072BC
                )
            )
            withTimeout(10_000L) { writeStarted.await() }
            clearViewModelForNavigationRace(viewModel)
            releaseWrite.complete(Unit)

            withTimeout(10_000L) { writeFinished.await() }
            val writtenCourse = fixture.dao.getCoursesSnapshot().firstOrNull { it.name == "离场竞态新增课" }
            assertTrue("ViewModel owner 已清理后，新增课程仍必须写入 Room", writtenCourse != null)
            assertTrue(
                fixture.dao.getRulesSnapshot().any { it.courseId == writtenCourse?.id && it.termId == termId }
            )
        } finally {
            releaseWrite.complete(Unit)
            writeScope.coroutineContext.job.cancelAndJoin()
            fixture.close()
        }
    }

    @Test
    fun sameKindConcurrentCompletionsStayBoundToOwnOperationToken() = runBlocking {
        val fixture = DurableWriteViewModelFixture.create(
            RuntimeEnvironment.getApplication(),
            "prof_tt_token_" + System.nanoTime()
        )
        val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val firstGate = CompletableDeferred<Unit>()
        val secondGate = CompletableDeferred<Unit>()
        val firstStarted = CompletableDeferred<Unit>()
        val secondStarted = CompletableDeferred<Unit>()
        val starts = AtomicInteger(0)
        try {
            val executor = TimetableWriteExecutor(
                writeScope = writeScope,
                runner = object : TimetableSessionWriteRunner {
                    override suspend fun <T : Any> withActiveSessionWrite(
                        profileId: String,
                        sessionGeneration: Long,
                        write: suspend () -> T
                    ): T? {
                        val ordinal = starts.incrementAndGet()
                        if (ordinal == 1) {
                            firstStarted.complete(Unit)
                            firstGate.await()
                        } else {
                            secondStarted.complete(Unit)
                            secondGate.await()
                        }
                        return write()
                    }
                }
            )
            val viewModel = fixture.startViewModel(executor)
            val firstOperationKey = "operation-a"
            val secondOperationKey = "operation-b"

            viewModel.onAction(
                TimetableUiAction.AddManualCourse(
                    termId = "2026-2027-1",
                    name = "令牌并发课A",
                    teacher = null,
                    rawRoom = "A101",
                    weekday = DayOfWeek.MONDAY.value,
                    startPeriod = 1,
                    endPeriod = 2,
                    weeks = setOf(1),
                    colorArgb = 0xFF0072BC,
                    writeToken = firstOperationKey
                )
            )
            viewModel.onAction(
                TimetableUiAction.AddManualCourse(
                    termId = "2026-2027-1",
                    name = "令牌并发课B",
                    teacher = null,
                    rawRoom = "B101",
                    weekday = DayOfWeek.TUESDAY.value,
                    startPeriod = 3,
                    endPeriod = 4,
                    weeks = setOf(1),
                    colorArgb = 0xFF0072BC,
                    writeToken = secondOperationKey
                )
            )
            withTimeout(10_000L) { firstStarted.await() }
            withTimeout(10_000L) { secondStarted.await() }
            assertEquals(setOf(firstOperationKey, secondOperationKey), viewModel.uiState.value.pendingWrites.map { it.token }.toSet())

            secondGate.complete(Unit)
            withTimeout(10_000L) {
                viewModel.uiState.first { it.writeCompletions.containsKey(secondOperationKey) }
            }
            assertFalse("同 kind 的第二次完成不得被第一次操作误消费", viewModel.uiState.value.writeCompletions.containsKey(firstOperationKey))
            val completionB = viewModel.uiState.value.writeCompletions.getValue(secondOperationKey)
            assertEquals(secondOperationKey, completionB.token)
            assertTrue(completionB.isSuccess)
            assertTrue(viewModel.uiState.value.pendingWrites.any { it.token == firstOperationKey })

            viewModel.onAction(TimetableUiAction.ConsumeWriteCompletion(secondOperationKey))
            assertFalse(viewModel.uiState.value.writeCompletions.containsKey(secondOperationKey))

            firstGate.complete(Unit)
            withTimeout(10_000L) {
                viewModel.uiState.first { it.writeCompletions.containsKey(firstOperationKey) }
            }
            val completionA = viewModel.uiState.value.writeCompletions.getValue(firstOperationKey)
            assertEquals(firstOperationKey, completionA.token)
            assertTrue(completionA.isSuccess)
            assertTrue(viewModel.uiState.value.pendingWrites.isEmpty())
        } finally {
            firstGate.complete(Unit)
            secondGate.complete(Unit)
            writeScope.coroutineContext.job.cancelAndJoin()
            fixture.close()
        }
    }

    @Test
    fun practicalMatrixActionWritesUiModelThroughDurableRepositoryBoundary() = runBlocking {
        val fixture = DurableWriteViewModelFixture.create(
            RuntimeEnvironment.getApplication(),
            "prof_tt_matrix_" + System.nanoTime()
        )
        val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val executor = TimetableWriteExecutor(
                writeScope = writeScope,
                runner = object : TimetableSessionWriteRunner {
                    override suspend fun <T : Any> withActiveSessionWrite(
                        profileId: String,
                        sessionGeneration: Long,
                        write: suspend () -> T
                    ): T? = write()
                }
            )
            val viewModel = fixture.startViewModel(executor)
            val matrixOperationKey = "matrix-operation"
            val entity = UnscheduledAcademicCourseEntity(
                termId = "2026-2027-1",
                sourceKey = "matrix-source-key",
                sourceId = "matrix-source",
                name = "矩阵实践课",
                teacher = "合成教师",
                creditPlain = "2.0",
                rawWeeks = "14-16周",
                category = "集中实践",
                syncedAtEpochMilli = 1L
            )
            fixture.dao.upsertUnscheduledCourses(listOf(entity))
            val uiModel = UnscheduledPracticalCourseUiModel(
                termId = entity.termId,
                sourceKey = entity.sourceKey,
                sourceId = entity.sourceId,
                name = entity.name,
                teacher = entity.teacher,
                creditPlain = entity.creditPlain,
                rawWeeks = entity.rawWeeks,
                category = entity.category,
                syncedAtEpochMilli = entity.syncedAtEpochMilli
            )

            viewModel.onAction(
                TimetableUiAction.SchedulePracticalCourseMatrix(
                    unscheduled = uiModel,
                    occurrences = listOf(
                        OccurrenceRule(
                            weekday = DayOfWeek.WEDNESDAY,
                            startPeriod = 7,
                            endPeriod = 8,
                            weeks = setOf(14),
                            rawRoom = "工程中心B",
                            customStartTime = LocalTime.of(13, 30),
                            customEndTime = LocalTime.of(16, 30)
                        )
                    ),
                    writeToken = matrixOperationKey
                )
            )
            withTimeout(10_000L) {
                viewModel.uiState.first { it.writeCompletions.containsKey(matrixOperationKey) }
            }
            val completion = viewModel.uiState.value.writeCompletions.getValue(matrixOperationKey)
            assertEquals(TimetableWriteKind.SchedulePracticalCourseMatrix, completion.kind)
            assertTrue(completion.errorMessage, completion.isSuccess)
            assertTrue(fixture.dao.getUnscheduledCoursesSnapshot().isEmpty())
            val rule = fixture.dao.getRulesSnapshot().single()
            assertEquals(DayOfWeek.WEDNESDAY.value, rule.weekdayIso)
            assertEquals("13:30", rule.customStartTimeIso)
            assertEquals("16:30", rule.customEndTimeIso)

            val staleOperationKey = "stale-matrix-operation"
            viewModel.onAction(
                TimetableUiAction.SchedulePracticalCourseMatrix(
                    unscheduled = uiModel,
                    occurrences = listOf(OccurrenceRule(DayOfWeek.FRIDAY, 1, 2, setOf(14), "合成旧表单")),
                    writeToken = staleOperationKey
                )
            )
            withTimeout(10_000L) {
                viewModel.uiState.first {
                    it.writeCompletions.containsKey(staleOperationKey) && it.unscheduledCourses.isEmpty()
                }
            }
            assertEquals(
                PracticalCourseSchedulingConflictException.MESSAGE,
                viewModel.uiState.value.writeCompletions.getValue(staleOperationKey).errorMessage
            )
            assertEquals(listOf(rule), fixture.dao.getRulesSnapshot())
        } finally {
            writeScope.coroutineContext.job.cancelAndJoin()
            fixture.close()
        }
    }

    @Test
    fun viewingAnotherTermNeverWritesTheSyncTarget() = runBlocking {
        val fixture = DurableWriteViewModelFixture.create(
            RuntimeEnvironment.getApplication(), "view_term_" + System.nanoTime()
        )
        val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val repo = fixture.repository.termRepository
            val current = "2026-2027-1"
            val history = "2025-2026-2"
            repo.ensureTermExistsAndUpdateCalendar(history)
            repo.ensureTermExistsAndUpdateCalendar(current, setCurrent = true)
            val before = repo.currentTermContext()
            val executor = TimetableWriteExecutor(writeScope, object : TimetableSessionWriteRunner {
                override suspend fun <T : Any> withActiveSessionWrite(
                    profileId: String,
                    sessionGeneration: Long,
                    write: suspend () -> T
                ): T? = error("查看学期不应进入持久写入")
            })
            val vm = fixture.startViewModel(executor)
            withTimeout(10_000L) { vm.uiState.first { it.currentTerm?.id == current && it.terms.size == 2 } }
            vm.onAction(TimetableUiAction.SelectCurrentTerm(history, "history"))
            assertEquals(history, vm.uiState.value.currentTerm?.id)
            assertTrue(vm.uiState.value.writeCompletions.getValue("history").isSuccess)
            assertEquals(before, repo.currentTermContext())
            vm.onAction(TimetableUiAction.SelectCurrentTerm("missing", "stale"))
            assertFalse(vm.uiState.value.writeCompletions.getValue("stale").isSuccess)
            assertEquals(history, vm.uiState.value.currentTerm?.id)
            vm.onAction(TimetableUiAction.SelectCurrentTerm(current))
            assertEquals(current, vm.uiState.value.currentTerm?.id)
            assertEquals(before, repo.currentTermContext())
        } finally {
            writeScope.coroutineContext.job.cancelAndJoin()
            fixture.close()
        }
    }
    @Test
    fun removeOneOfThreeDaysKeepsOtherTimesAndLastRemovalReturnsToPending() = runBlocking {
        val fixture = DurableWriteViewModelFixture.create(
            RuntimeEnvironment.getApplication(),
            "prof_tt_matrix_" + System.nanoTime()
        )
        val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        try {
            val executor = TimetableWriteExecutor(
                writeScope = writeScope,
                runner = object : TimetableSessionWriteRunner {
                    override suspend fun <T : Any> withActiveSessionWrite(
                        profileId: String,
                        sessionGeneration: Long,
                        write: suspend () -> T
                    ): T? = write()
                }
            )
            val viewModel = fixture.startViewModel(executor)
            val matrixOperationKey = "matrix-operation"
            val entity = UnscheduledAcademicCourseEntity(
                termId = "2026-2027-1",
                sourceKey = "matrix-source-key",
                sourceId = "matrix-source",
                name = "矩阵实践课",
                teacher = "合成教师",
                creditPlain = "2.0",
                rawWeeks = "14-16周",
                category = "集中实践",
                syncedAtEpochMilli = 1L
            )
            fixture.dao.upsertUnscheduledCourses(listOf(entity))
            val uiModel = UnscheduledPracticalCourseUiModel(
                termId = entity.termId,
                sourceKey = entity.sourceKey,
                sourceId = entity.sourceId,
                name = entity.name,
                teacher = entity.teacher,
                creditPlain = entity.creditPlain,
                rawWeeks = entity.rawWeeks,
                category = entity.category,
                syncedAtEpochMilli = entity.syncedAtEpochMilli
            )

            val threeDays = listOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)
            viewModel.onAction(TimetableUiAction.SchedulePracticalCourseMatrix(
                uiModel, threeDays.map { day ->
                    OccurrenceRule(day, 4, 6, setOf(14, 15, 16), "实训楼", LocalTime.of(11, 25), LocalTime.of(15, 10))
                }, matrixOperationKey
            ))
            withTimeout(10_000L) { viewModel.uiState.first { it.writeCompletions[matrixOperationKey]?.isSuccess == true } }
            val before = fixture.dao.getRulesSnapshot()
            assertEquals(3, before.size)
            val middle = before.single { it.weekdayIso == 3 }
            suspend fun remove(id: String) {
                val completionId = "remove-$id"
                viewModel.onAction(TimetableUiAction.DeleteCourseScheduleRule(id, completionId))
                withTimeout(10_000L) { viewModel.uiState.first { it.writeCompletions[completionId]?.isSuccess == true } }
            }
            remove(middle.id)
            val remaining = fixture.dao.getRulesSnapshot()
            assertEquals(before.toSet() - middle, remaining.toSet())
            assertTrue(fixture.dao.getUnscheduledCoursesSnapshot().isEmpty())
            for (rule in remaining) remove(rule.id)
            assertTrue(fixture.dao.getRulesSnapshot().isEmpty())
            assertEquals(entity.sourceKey, fixture.dao.getUnscheduledCoursesSnapshot().single().sourceKey)
        } finally {
            writeScope.coroutineContext.job.cancelAndJoin()
            fixture.close()
        }
    }

    @Test
    fun makeupUsesEffectiveScheduleAndPreservesOtherRows() = runBlocking {
        val fixture = DurableWriteViewModelFixture.create(
            RuntimeEnvironment.getApplication(), "makeup_effective_" + System.nanoTime()
        )
        try {
            val termId = "2026-2027-1"
            val date = java.time.LocalDate.of(2026, 8, 31)
            fixture.repository.termRepository.ensureTermExistsAndUpdateCalendar(termId, date, setCurrent = true)
            val timetable = fixture.repository.timetableRepository
            for (name in listOf("原课", "其他课")) {
                timetable.addManualCourseWithRule(
                    termId, name, null, name, DayOfWeek.MONDAY, 1, 2, setOf(1, 2), 0xFF0072BC
                )
            }
            val rules = timetable.rulesFlow.first()
            val source = rules.single { it.rawRoom == "原课" }
            val adjusted = OccurrenceOverride(
                id = "adjusted", termId = termId, courseId = source.courseId, courseRuleId = source.id,
                date = date, startPeriod = 3, endPeriod = 4, room = "调整教室"
            )
            timetable.saveOccurrenceOverride(adjusted)
            timetable.saveOccurrenceOverride(adjusted.copy(
                id = "cancelled", date = date.plusWeeks(1), startPeriod = null, endPeriod = null, canceled = true
            ))
            val before = timetable.occurrenceOverridesFlow.first()
            val conflict = runCatching { timetable.addMakeup(source, date, 2, 3, "补课") }.exceptionOrNull()
            assertTrue(conflict is IllegalArgumentException && conflict.message.orEmpty().contains("重叠"))
            assertEquals(before, timetable.occurrenceOverridesFlow.first())

            // 原时段已移开或停课，另一门课仍在该时段，不应按原始规则或其他课程误拦。
            timetable.addMakeup(source, date, 1, 2, "补课")
            timetable.addMakeup(source, date.plusWeeks(1), 1, 2, "补课")
            val after = timetable.occurrenceOverridesFlow.first()
            assertEquals(before.size + 2, after.size)
            assertTrue(after.containsAll(before))
            assertEquals(rules, timetable.rulesFlow.first())
        } finally {
            fixture.close()
        }
    }

    @Test
    fun standaloneMakeupAndUndoLeaveOriginalRulesUntouched() = runBlocking {
        val fixture = DurableWriteViewModelFixture.create(
            RuntimeEnvironment.getApplication(), "makeup_" + System.nanoTime()
        )
        val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val executor = TimetableWriteExecutor(writeScope, object : TimetableSessionWriteRunner {
                override suspend fun <T : Any> withActiveSessionWrite(
                    profileId: String, sessionGeneration: Long, write: suspend () -> T
                ): T? = write()
            })
            val vm = fixture.startViewModel(executor)
            val termId = "2026-2027-1"
            val date = java.time.LocalDate.of(2026, 8, 31)
            fixture.repository.termRepository.ensureTermExistsAndUpdateCalendar(termId, date, setCurrent = true)
            val timetable = fixture.repository.timetableRepository
            timetable.addManualCourseWithRule(
                termId, "合成课程", null, "原教室", DayOfWeek.MONDAY, 1, 2, setOf(1, 2), 0xFF0072BC
            )
            val rule = timetable.rulesFlow.first().single()
            vm.onAction(TimetableUiAction.AddMakeup(rule, date.plusDays(1), 3, 4, "临时教室", "makeup"))
            withTimeout(10_000L) { vm.uiState.first { it.writeCompletions["makeup"]?.isSuccess == true } }
            val row = timetable.occurrenceOverridesFlow.first().single()
            assertEquals(rule.courseId, row.courseId)
            assertEquals(null, row.courseRuleId)
            assertEquals(date.plusDays(1), row.date)
            assertFalse(row.canceled)
            suspend fun rejectOverlap(days: Long, first: Int, last: Int, token: String) {
                vm.onAction(TimetableUiAction.AddMakeup(rule, date.plusDays(days), first, last, "另一教室", token))
                val state = withTimeout(10_000L) { vm.uiState.first { token in it.writeCompletions } }
                assertTrue(state.writeCompletions.getValue(token).errorMessage.orEmpty().contains("重叠"))
                assertEquals(listOf(rule), timetable.rulesFlow.first())
                assertEquals(listOf(row), timetable.occurrenceOverridesFlow.first())
            }
            rejectOverlap(7, 1, 2, "next-week")
            rejectOverlap(7, 2, 3, "partial-rule")
            rejectOverlap(1, 4, 5, "partial-makeup")
            vm.onAction(TimetableUiAction.DeleteMakeup(row.copy(mutationToken = "old"), "stale"))
            withTimeout(10_000L) { vm.uiState.first { it.writeCompletions["stale"]?.isSuccess == false } }
            assertEquals(row, timetable.occurrenceOverridesFlow.first().single())
            vm.onAction(TimetableUiAction.DeleteMakeup(row, "undo"))
            withTimeout(10_000L) { vm.uiState.first { it.writeCompletions["undo"]?.isSuccess == true } }
            assertTrue(timetable.occurrenceOverridesFlow.first().isEmpty())
            assertEquals(listOf(rule), timetable.rulesFlow.first())
        } finally {
            writeScope.coroutineContext.job.cancelAndJoin()
            fixture.close()
        }
    }
}
