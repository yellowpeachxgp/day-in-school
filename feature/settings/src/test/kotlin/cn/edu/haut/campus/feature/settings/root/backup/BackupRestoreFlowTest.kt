package cn.edu.haut.campus.feature.settings.root.backup

import android.content.Context
import android.net.Uri
import androidx.room.Room
import cn.edu.haut.campus.core.database.CourseEntity
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.database.LibraryBookingPlanEntity
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.vault.BackupCategory
import cn.edu.haut.campus.core.vault.BackupConflictResolution
import cn.edu.haut.campus.core.vault.BackupRefreshCheckpoint
import cn.edu.haut.campus.core.vault.BackupRefreshStore
import cn.edu.haut.campus.core.vault.BackupRowKey
import cn.edu.haut.campus.core.vault.BackupSelection
import cn.edu.haut.campus.core.vault.BackupService
import cn.edu.haut.campus.core.vault.CourseEntitySnapshotStore
import cn.edu.haut.campus.core.vault.RestoreMode
import cn.edu.haut.campus.core.vault.RestorePreview
import cn.edu.haut.campus.core.vault.RestoreRefreshStep
import cn.edu.haut.campus.core.vault.RestoreReport
import cn.edu.haut.campus.core.vault.RoomEventOutbox
import cn.edu.haut.campus.core.vault.RoomSearchIndex
import cn.edu.haut.campus.core.vault.RoomVaultJournal
import cn.edu.haut.campus.core.vault.VaultBackupService
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** 真实文档流、加密容器、Room 写入和刷新进度文件，仅替换故障点和系统调度。 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupRestoreFlowTest {
    private val dispatcher = StandardTestDispatcher()
    private val scope = SchoolAccountScope(
        schoolId = SchoolId("haut"), profileId = ProfileId("backup-flow"),
        accountId = AccountId("backup-test"), campusId = null
    )
    private lateinit var context: Context
    private lateinit var db: HautDatabase
    private lateinit var vault: VaultBackupService
    private lateinit var file: File
    private val uri get() = Uri.fromFile(file)
    private val course = CourseEntity(
        id = "course-1", externalId = "ext-1", name = "数学", teacher = "测试教师",
        colorArgb = 123L, creditPlain = "1.0", source = "OFFICIAL_JW",
        userModified = false, lastSyncEpochMilli = 100L
    )

    @Before
    fun open() {
        Dispatchers.setMain(dispatcher)
        context = RuntimeEnvironment.getApplication()
        db = Room.inMemoryDatabaseBuilder(context, HautDatabase::class.java).allowMainThreadQueries().build()
        val journal = RoomVaultJournal(
            database = db, outbox = RoomEventOutbox(db),
            snapshotStores = listOf(CourseEntitySnapshotStore(db, scope)),
            searchIndex = RoomSearchIndex(db)
        )
        vault = VaultBackupService(db, scope, journal, "fixture")
        file = File(context.cacheDir, "same.disbackup")
        BackupRefreshStore(context, scope).clear()
    }

    @After
    fun close() {
        BackupRefreshStore(context, scope).clear()
        file.delete()
        db.close()
        Dispatchers.resetMain()
    }

    private fun phrase() = "restore-flow-test".toCharArray()

    private suspend fun archive(row: CourseEntity): ByteArray {
        db.campusDao().upsertCourse(row)
        val out = ByteArrayOutputStream()
        val categories = setOf(BackupCategory.ACADEMIC, BackupCategory.LIBRARY_AUTOMATION)
        vault.export(scope, BackupSelection(categories), phrase(), out)
        db.campusDao().deleteCourseById(row.id)
        return out.toByteArray()
    }

    private fun model(service: BackupService = vault, hook: suspend (RestoreRefreshStep) -> Unit = {}) =
        BackupCenterViewModel(context, service, restoreDispatcher = dispatcher, postRestoreHooks = hook)

    private val BackupCenterViewModel.wizard get() = uiState.value.restoreWizard

    private suspend fun BackupCenterViewModel.inspect(bytes: ByteArray): Long {
        file.writeBytes(bytes)
        val chars = phrase()
        inspectBackup(uri, chars)
        assertTrue(chars.all { it == '\u0000' })
        val result = uiState.first { !it.restoreWizard.running }.restoreWizard
        return checkNotNull(result.preview) { result.errorMessage.orEmpty() }.version
    }

    @Test
    fun modeChangesAndNewVersionsInvalidatePreviousChoicesAndConfirmations() = runTest {
        val a = archive(course)
        val b = archive(course.copy(name = "同键另一版"))
        val c = archive(course.copy(id = "course-2"))
        db.campusDao().upsertCourse(course.copy(name = "本机版本"))
        val vm = model()
        vm.openRestoreWizard()
        val first = vm.inspect(a)
        val key = vm.wizard.preview!!.conflicts.single().key
        vm.setConflictResolution(first, key, BackupConflictResolution.KEEP_EXISTING)
        val oldConfirmation = vm.wizard
        assertTrue(oldConfirmation.canConfirm)
        vm.setRestoreMode(first, RestoreMode.REPLACE)
        vm.setConflictResolution(first, key, BackupConflictResolution.KEEP_EXISTING)
        assertTrue(vm.wizard.resolutions.isEmpty())
        assertEquals(1, vm.wizard.plan!!.updated)
        vm.setRestoreMode(first, RestoreMode.MERGE)
        assertFalse(vm.wizard.canConfirm)
        vm.setConflictResolution(first, null, BackupConflictResolution.USE_BACKUP)
        val second = vm.inspect(b)
        assertNotEquals(first, second)
        assertEquals(key, vm.wizard.preview!!.conflicts.single().key)
        vm.setConflictResolution(first, key, BackupConflictResolution.USE_BACKUP)
        assertFalse(vm.wizard.canConfirm)
        assertTrue(vm.wizard.resolutions.isEmpty())
        vm.setConflictResolution(second, key, BackupConflictResolution.KEEP_EXISTING)
        vm.inspect(c)
        assertTrue(vm.wizard.resolutions.isEmpty())
        assertEquals(1, vm.wizard.plan!!.kept)
        assertEquals(1, vm.wizard.plan!!.inserted)
        vm.restoreBackup(oldConfirmation)
        advanceUntilIdle()
        assertEquals("本机版本", db.campusDao().getCoursesSnapshot().single().name)
        assertEquals(0, db.vaultDao().countEntityJournal())
        vm.invalidateRestoreSource()
        assertNull(vm.wizard.preview)
        assertFalse(vm.wizard.canConfirm)
    }

    @Test
    fun sameUriChangedAfterConfirmationAndConcurrentLocalEditEachRequireReinspection() = runTest {
        val a = archive(course)
        val b = archive(course.copy(name = "另一份"))
        val vm = model()
        vm.openRestoreWizard()
        vm.inspect(a)
        file.writeBytes(b)
        vm.restoreBackup(vm.wizard)
        vm.uiState.first { !it.restoreWizard.running }
        assertTrue(vm.wizard.errorMessage.orEmpty().contains("文件已变更"))
        assertNull(vm.wizard.preview)
        assertTrue(db.campusDao().getCoursesSnapshot().isEmpty())

        val next = vm.inspect(b)
        vm.setRestoreMode(next, RestoreMode.REPLACE)
        db.campusDao().upsertCourse(course.copy(name = "预览后编辑"))
        vm.restoreBackup(vm.wizard)
        vm.uiState.first { !it.restoreWizard.running }
        assertTrue(vm.wizard.errorMessage.orEmpty().contains("本地数据已变化"))
        assertFalse(vm.wizard.canConfirm)
        assertNull(vm.wizard.resultMessage)
        assertEquals("预览后编辑", db.campusDao().getCoursesSnapshot().single().name)
        assertEquals(0, db.vaultDao().countEntityJournal())
        assertTrue(BackupRefreshStore(context, scope).read().pending.isEmpty())
    }

    @Test
    fun changedProfileRefusesOldConfirmationBeforeWriting() = runTest {
        val original = vault.scope
        var active = original
        val switching = object : BackupService by vault {
            override val scope get() = active
        }
        val vm = model(switching)
        vm.openRestoreWizard()
        vm.inspect(archive(course))
        active = original.copy(profileId = ProfileId("different"))
        vm.restoreBackup(vm.wizard)
        vm.uiState.first { !it.restoreWizard.running }
        assertTrue(vm.wizard.errorMessage.orEmpty().contains("身份"))
        assertNull(vm.wizard.preview)
        assertEquals(0, db.vaultDao().countEntityJournal())
        assertTrue(db.campusDao().getCoursesSnapshot().isEmpty())
    }

    @Test
    fun lateInspectionAfterCloseCannotReplaceNewPreviewOrReuseResolutions() = runTest {
        val a = archive(course)
        val b = archive(course.copy(id = "course-2"))
        val started = CompletableDeferred<RestorePreview>()
        val release = CompletableDeferred<Unit>()
        val delayed = object : BackupService by vault {
            override suspend fun inspect(input: InputStream, passphrase: CharArray): RestorePreview {
                val result = vault.inspect(input, passphrase)
                if (started.complete(result)) release.await()
                return result
            }
        }
        val vm = model(delayed)
        vm.openRestoreWizard()
        file.writeBytes(a)
        vm.inspectBackup(uri, phrase())
        val stale = started.await()
        vm.closeRestoreWizard()
        vm.openRestoreWizard()
        vm.inspect(b)
        val latest = vm.wizard
        release.complete(Unit)
        advanceUntilIdle()
        assertEquals(latest, vm.wizard)
        assertTrue(latest.preview!!.rows.single().key.primaryKey.contains("course-2"))
        assertTrue(runCatching { stale.verifySource(a.inputStream()) }.isFailure)
    }

    @Test
    fun interruptedAfterRoomCommitBeforeReceiptRecoversWithoutImportingAgain() = runTest {
        checkInterruptedCommit(afterCommit = true)
    }

    @Test
    fun interruptedBeforeRoomCommitNeverReportsSuccessOrRestoresOnRestart() = runTest {
        checkInterruptedCommit(afterCommit = false)
    }

    private suspend fun checkInterruptedCommit(afterCommit: Boolean) {
        val bytes = archive(course)
        val store = BackupRefreshStore(context, scope)
        val interrupted = CompletableDeferred<BackupRefreshCheckpoint>()
        var imports = 0
        var searches = 0
        val service = object : BackupService by vault {
            override suspend fun restore(
                preview: RestorePreview,
                mode: RestoreMode,
                resolutions: Map<BackupRowKey, BackupConflictResolution>
            ): RestoreReport {
                imports++
                val before = store.read()
                if (afterCommit) vault.restore(preview, mode, resolutions)
                interrupted.complete(before)
                throw CancellationException("模拟进程在写入回执前中断")
            }

            override suspend fun refreshSearchIndex() {
                searches++
                vault.refreshSearchIndex()
            }
        }
        val calls = mutableListOf<RestoreRefreshStep>()
        val original = model(service) { calls += it }
        original.openRestoreWizard()
        original.inspect(bytes)
        original.restoreBackup(original.wizard)
        val staged = interrupted.await()
        assertTrue(staged.commitUncertain)
        assertEquals(setOf(RestoreRefreshStep.SEARCH, RestoreRefreshStep.REMINDERS, RestoreRefreshStep.WIDGETS), staged.pending)
        assertEquals(staged, BackupRefreshStore(context, scope).read())
        assertTrue(calls.isEmpty())
        assertNull(original.wizard.resultMessage)
        val journalCount = db.vaultDao().countEntityJournal()
        db.vaultDao().clearSearchDocs()
        file.delete()

        val recreated = model(service) { calls += it }
        recreated.uiState.first { it.restoreRefresh.commitUncertain && !it.restoreRefresh.running }
        assertNull(recreated.wizard.resultMessage)
        assertEquals(listOf(RestoreRefreshStep.REMINDERS, RestoreRefreshStep.WIDGETS), calls)
        assertEquals(1, searches)
        assertEquals(1, imports)
        assertEquals(if (afterCommit) 1 else 0, db.campusDao().getCoursesSnapshot().size)
        assertEquals(if (afterCommit) 1 else 0, db.vaultDao().countActiveSearchDocs())
        assertEquals(journalCount, db.vaultDao().countEntityJournal())
        assertTrue(store.read().pending.isEmpty())
    }

    @Test
    fun unreadableCheckpointPreventsAnyImport() = runTest {
        val bytes = archive(course)
        val vm = model()
        vm.openRestoreWizard()
        vm.inspect(bytes)
        val store = BackupRefreshStore(context, scope)
        store.save(BackupRefreshCheckpoint(setOf(RestoreRefreshStep.REMINDERS)))
        val marker = context.noBackupFilesDir.listFiles().orEmpty().single { it.name.startsWith("backup-refresh-") }
        marker.writeText("无法识别的刷新任务")
        vm.restoreBackup(vm.wizard)
        vm.uiState.first { !it.restoreWizard.running }
        assertTrue(vm.wizard.errorMessage.orEmpty().contains("未开始写入"))
        assertNull(vm.wizard.resultMessage)
        assertEquals(0, db.vaultDao().countEntityJournal())
        assertTrue(db.campusDao().getCoursesSnapshot().isEmpty())
    }

    private suspend fun archiveWithBooking(): ByteArray {
        db.cloudAndParcelDao().upsertLibraryBookingPlan(
            LibraryBookingPlanEntity(
                id = "plan-1", schoolId = scope.schoolId.value, executionMode = "LOCAL_DEVICE",
                targetLocalDate = "2026-01-05", targetLocalTime = "08:00:00", timezoneId = "Asia/Shanghai",
                precheckAtEpochMillis = 100L, finalCheckAtEpochMillis = 200L, fireAtEpochMillis = 300L,
                precheckStatus = "PENDING", finalCheckStatus = "PENDING", fireStatus = "PENDING",
                preferredAreaName = "二层", preferredSeatLabel = "A101", allowAlternativeSeat = false,
                cloudJobId = null, externalBookingId = null, evidenceSha256 = null, priceMicropeach = 0L,
                paymentState = "NOT_REQUIRED", status = "ARMED", stateVersion = 1, generation = 1,
                lastDiagnosticMessage = null, createdAtEpochMillis = 100L, updatedAtEpochMillis = 100L
            )
        )
        val bytes = archive(course)
        db.cloudAndParcelDao().clearLibraryBookingPlans()
        return bytes
    }

    @Test
    fun rejectedBookingAlarmSurvivesRestartAndRetriesOnlyLocalScheduling() = runTest {
        val bytes = archiveWithBooking()
        val calls = mutableListOf<RestoreRefreshStep>()
        val step = RestoreRefreshStep.BOOKING_REMINDERS
        val hook: suspend (RestoreRefreshStep) -> Unit = {
            calls += it
            if (it == step && calls.count { call -> call == step } == 1) {
                throw SecurityException("合成闹钟权限变化")
            }
        }
        val vm = model(hook = hook)
        vm.openRestoreWizard()
        vm.inspect(bytes)
        vm.restoreBackup(vm.wizard)
        vm.uiState.first { it.restoreWizard.resultMessage != null && !it.restoreRefresh.running }
        val store = BackupRefreshStore(context, scope)
        assertEquals(setOf(step), vm.uiState.value.restoreRefresh.pending)
        assertEquals(BackupRefreshCheckpoint(setOf(step)), store.read())
        val original = db.cloudAndParcelDao().getLibraryBookingPlansSnapshot().single()
        val journalCount = db.vaultDao().countEntityJournal()
        file.delete()
        calls.clear()
        val restarted = model(hook = { calls += it })
        advanceUntilIdle()
        assertEquals(listOf(step), calls)
        assertTrue(restarted.uiState.value.restoreRefresh.pending.isEmpty())
        assertTrue(store.read().pending.isEmpty())
        assertEquals(listOf(original), db.cloudAndParcelDao().getLibraryBookingPlansSnapshot())
        assertEquals(journalCount, db.vaultDao().countEntityJournal())
    }

    @Test
    fun oldBookingRefreshSurvivesMissingReceiptOfNextRestoreAndRetriesOnlyOnRequest() = runTest {
        val first = archiveWithBooking()
        val second = archive(course.copy(id = "course-2", externalId = "ext-2"))
        val booking = RestoreRefreshStep.BOOKING_REMINDERS
        val store = BackupRefreshStore(context, scope)
        val calls = mutableListOf<RestoreRefreshStep>()
        var imports = 0
        val service = object : BackupService by vault {
            override suspend fun restore(
                preview: RestorePreview,
                mode: RestoreMode,
                resolutions: Map<BackupRowKey, BackupConflictResolution>
            ): RestoreReport {
                imports++
                val report = vault.restore(preview, mode, resolutions)
                if (imports == 2) throw java.io.IOException("模拟第二次提交后回执丢失")
                return report
            }
        }
        val vm = model(service) { step ->
            calls += step
            if (step == booking) throw SecurityException("模拟闹钟暂不可用")
        }
        vm.openRestoreWizard()
        vm.inspect(first)
        vm.restoreBackup(vm.wizard)
        vm.uiState.first { it.restoreWizard.resultMessage != null && !it.restoreRefresh.running }
        assertEquals(BackupRefreshCheckpoint(setOf(booking)), store.read())
        val plan = db.cloudAndParcelDao().getLibraryBookingPlansSnapshot().single()
        vm.closeRestoreWizard()
        calls.clear()

        vm.openRestoreWizard()
        vm.inspect(second)
        assertTrue(vm.wizard.canConfirm)
        vm.restoreBackup(vm.wizard)
        val failed = vm.uiState.first {
            it.restoreRefresh.commitUncertain && !it.restoreWizard.running && !it.restoreRefresh.running
        }
        assertNull(failed.restoreWizard.resultMessage)
        assertTrue(failed.restoreWizard.errorMessage.orEmpty().contains("无法确认恢复结果"))
        assertEquals(listOf(RestoreRefreshStep.REMINDERS, RestoreRefreshStep.WIDGETS), calls)
        assertEquals(setOf(booking), failed.restoreRefresh.pending)
        val outstanding = BackupRefreshCheckpoint(setOf(booking), commitUncertain = true, priorBookingPending = true)
        assertEquals(outstanding, store.read())
        val journalCount = db.vaultDao().countEntityJournal()
        assertEquals(2, db.campusDao().getCoursesSnapshot().size)
        file.delete()

        calls.clear()
        val restarted = model(service) { step ->
            calls += step
            if (calls.size == 1) throw SecurityException("模拟闹钟仍不可用")
        }
        restarted.uiState.first { it.restoreRefresh.commitUncertain && !it.restoreRefresh.running }
        assertTrue(calls.isEmpty())
        assertEquals(setOf(booking), restarted.uiState.value.restoreRefresh.pending)
        restarted.retryRestoreRefresh()
        restarted.uiState.first { !it.restoreRefresh.running }
        assertEquals(listOf(booking), calls)
        assertEquals(outstanding, store.read())

        restarted.retryRestoreRefresh()
        restarted.retryRestoreRefresh()
        restarted.uiState.first { !it.restoreRefresh.running }
        assertEquals(listOf(booking, booking), calls)
        assertEquals(BackupRefreshCheckpoint(commitUncertain = true), store.read())
        val again = model(service) { calls += it }
        advanceUntilIdle()
        assertTrue(again.uiState.value.restoreRefresh.commitUncertain)
        assertTrue(again.uiState.value.restoreRefresh.pending.isEmpty())
        assertEquals(listOf(booking, booking), calls)
        assertEquals(2, imports)
        assertEquals(listOf(plan), db.cloudAndParcelDao().getLibraryBookingPlansSnapshot())
        assertEquals(journalCount, db.vaultDao().countEntityJournal())
    }

    @Test
    fun interruptedBookingRestoreKeepsOlderBookingStepEvenWhenBothNeedIt() = runTest {
        checkBookingInterruption(hasOlderStep = true)
    }

    @Test
    fun interruptedBookingRestoreDoesNotCreateRetryForUnconfirmedBookingAlone() = runTest {
        checkBookingInterruption(hasOlderStep = false)
    }

    private suspend fun checkBookingInterruption(hasOlderStep: Boolean) {
        val bytes = archiveWithBooking()
        val store = BackupRefreshStore(context, scope)
        val booking = RestoreRefreshStep.BOOKING_REMINDERS
        if (hasOlderStep) store.save(BackupRefreshCheckpoint(setOf(booking)))
        val staged = CompletableDeferred<BackupRefreshCheckpoint>()
        var imports = 0
        val service = object : BackupService by vault {
            override suspend fun restore(
                preview: RestorePreview,
                mode: RestoreMode,
                resolutions: Map<BackupRowKey, BackupConflictResolution>
            ): RestoreReport {
                imports++
                staged.complete(store.read())
                throw CancellationException("模拟写入待办后、事务提交前退出")
            }
        }
        val original = model(service) { step ->
            if (step == booking) throw SecurityException("旧预约提醒仍未补排")
        }
        if (hasOlderStep) {
            original.uiState.first { !it.restoreRefresh.running && it.restoreRefresh.pending == setOf(booking) }
        }
        original.openRestoreWizard()
        original.inspect(bytes)
        original.restoreBackup(original.wizard)
        val checkpoint = staged.await()
        assertEquals(checkpoint, BackupRefreshStore(context, scope).read())
        assertTrue(checkpoint.commitUncertain)
        assertTrue(booking in checkpoint.pending)
        assertEquals(hasOlderStep, checkpoint.priorBookingPending)
        file.delete()

        val calls = mutableListOf<RestoreRefreshStep>()
        val restarted = model(service) { calls += it }
        val recovered = restarted.uiState.first { it.restoreRefresh.commitUncertain && !it.restoreRefresh.running }
        val expected = if (hasOlderStep) setOf(booking) else emptySet()
        assertEquals(expected, recovered.restoreRefresh.pending)
        assertEquals(BackupRefreshCheckpoint(expected, commitUncertain = true, priorBookingPending = hasOlderStep), store.read())
        assertEquals(listOf(RestoreRefreshStep.REMINDERS, RestoreRefreshStep.WIDGETS), calls)
        calls.clear()
        restarted.retryRestoreRefresh()
        restarted.uiState.first { !it.restoreRefresh.running }
        assertEquals(expected.toList(), calls)
        assertEquals(BackupRefreshCheckpoint(commitUncertain = true), store.read())
        assertEquals(1, imports)
        assertTrue(db.cloudAndParcelDao().getLibraryBookingPlansSnapshot().isEmpty())
        assertEquals(0, db.vaultDao().countEntityJournal())
    }

    @Test
    fun partialRefreshRetriesOnlyFailedStepsAcrossRecreationWithoutReimportOrRebooking() = runTest {
        val bytes = archiveWithBooking()
        var imports = 0
        var indexAttempts = 0
        val service = object : BackupService by vault {
            override suspend fun restore(
                preview: RestorePreview,
                mode: RestoreMode,
                resolutions: Map<BackupRowKey, BackupConflictResolution>
            ): RestoreReport {
                imports++
                return vault.restore(preview, mode, resolutions)
            }

            override suspend fun refreshSearchIndex() {
                if (++indexAttempts == 1) {
                    db.vaultDao().clearSearchDocs()
                    error("模拟搜索回填中断")
                }
                vault.refreshSearchIndex()
            }
        }
        val calls = mutableListOf<RestoreRefreshStep>()
        val hook: suspend (RestoreRefreshStep) -> Unit = { step ->
            calls += step
            if (step == RestoreRefreshStep.REMINDERS && calls.count { it == step } < 3) error("模拟提醒异常")
        }
        val vm = model(service, hook)
        vm.openRestoreWizard()
        vm.inspect(bytes)
        val confirmed = vm.wizard
        vm.restoreBackup(confirmed)
        vm.restoreBackup(confirmed)
        vm.uiState.first { it.restoreWizard.resultMessage != null && !it.restoreRefresh.running }
        assertNull(vm.wizard.errorMessage)
        assertNull(vm.wizard.preview)
        assertTrue(vm.wizard.resultMessage.orEmpty().contains("数据已提交"))
        val missing = setOf(RestoreRefreshStep.SEARCH, RestoreRefreshStep.REMINDERS)
        assertEquals(missing, vm.uiState.value.restoreRefresh.pending)
        assertEquals(BackupRefreshCheckpoint(missing), BackupRefreshStore(context, scope).read())
        assertTrue(BackupRefreshStore(context, scope.copy(profileId = ProfileId("other"))).read().pending.isEmpty())
        val journalCount = db.vaultDao().countEntityJournal()
        assertTrue(journalCount > 0)
        assertEquals(0, db.vaultDao().countActiveSearchDocs())
        vm.closeRestoreWizard()
        file.delete()

        val restarted = model(service, hook)
        restarted.uiState.first { !it.restoreRefresh.running && it.restoreRefresh.pending == setOf(RestoreRefreshStep.REMINDERS) }
        assertEquals(1, db.vaultDao().countActiveSearchDocs())
        restarted.retryRestoreRefresh()
        restarted.retryRestoreRefresh()
        restarted.uiState.first { !it.restoreRefresh.running }
        assertTrue(restarted.uiState.value.restoreRefresh.pending.isEmpty())
        assertTrue(BackupRefreshStore(context, scope).read().pending.isEmpty())
        assertEquals(1, imports)
        assertEquals(2, indexAttempts)
        assertEquals(1, calls.count { it == RestoreRefreshStep.BOOKING_REMINDERS })
        assertEquals(1, calls.count { it == RestoreRefreshStep.WIDGETS })
        assertEquals(3, calls.count { it == RestoreRefreshStep.REMINDERS })
        assertEquals(1, db.campusDao().getCoursesSnapshot().size)
        assertEquals(1, db.cloudAndParcelDao().getLibraryBookingPlansSnapshot().size)
        assertEquals(journalCount, db.vaultDao().countEntityJournal())
    }
}
