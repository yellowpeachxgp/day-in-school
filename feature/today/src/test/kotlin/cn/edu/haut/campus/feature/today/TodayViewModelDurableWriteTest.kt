package cn.edu.haut.campus.feature.today

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.room.Room
import cn.edu.haut.campus.core.database.AccountProfileEntity
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.database.HomeCardLayout
import cn.edu.haut.campus.core.model.HomeCardModule
import cn.edu.haut.campus.core.database.ParcelItemEntity
import cn.edu.haut.campus.core.database.LibraryBookingPlanEntity
import cn.edu.haut.campus.core.database.toEntity
import cn.edu.haut.campus.core.model.ClassOccurrence
import cn.edu.haut.campus.core.model.ClassStatus
import cn.edu.haut.campus.core.model.OccurrenceOverride
import cn.edu.haut.campus.core.model.TimelineOccurrenceState
import cn.edu.haut.campus.core.reminder.AccountBackgroundScope
import cn.edu.haut.campus.core.reminder.AlarmScheduler
import cn.edu.haut.campus.core.reminder.ReminderCoordinator
import cn.edu.haut.campus.core.model.ReminderTaskDomain
import cn.edu.haut.campus.core.reminder.ScheduleOutcome
import cn.edu.haut.campus.feature.today.state.TodayUiAction
import cn.edu.haut.campus.feature.today.state.TodayCardEdit
import java.io.File
import java.io.IOException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlin.coroutines.CoroutineContext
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
    private val viewModels = mutableListOf<TodayViewModel>()
    val session = ActiveSession(profile.id, 1L, repository, repository.school, profile.label)

    init {
        bind(session)
    }

    fun bind(owner: ActiveSession) {
        CampusRepository::class.java.getDeclaredField("activeSessionOwner").apply {
            isAccessible = true
            set(repository, owner)
        }
    }

    fun storedBytes() = storeFile.readBytes()

    suspend fun awaitInitialCleanup() {
        val field = CampusRepository::class.java.getDeclaredField("repoScope").apply { isAccessible = true }
        val scope = field.get(repository) as CoroutineScope
        withTimeout(10_000L) { scope.coroutineContext.job.children.toList().forEach { it.join() } }
    }

    fun startViewModel(reminderCoordinator: ReminderCoordinator, writeExecutor: TodayWriteExecutor): TodayViewModel =
        TodayViewModel(repository, reminderCoordinator, writeExecutor).also { viewModels += it }

    suspend fun close() {
        viewModels.forEach { clearViewModelForNavigationRace(it) }
        dataStoreScope.coroutineContext.job.cancelAndJoin()
        database.close()
        storeFile.delete()
    }

    companion object {
        fun create(
            context: Context,
            profileSeed: String,
            wrapStore: (DataStore<Preferences>) -> DataStore<Preferences> = { it }
        ): DurableWriteViewModelFixture {
            val database = Room.inMemoryDatabaseBuilder(context, HautDatabase::class.java)
                .allowMainThreadQueries()
                .build()
            val storeFile = File.createTempFile("durable_write_vm_test_", ".preferences_pb")
            val dataStoreScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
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
            val repository = instantiateRepository(context, database, wrapStore(dataStore), profile)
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

private class LayoutTestStore(private val delegate: DataStore<Preferences>) : DataStore<Preferences> by delegate {
    val failRead = MutableStateFlow(false)
    @Volatile var beforeWrite: suspend () -> Unit = {}
    @Volatile var afterTransform: suspend () -> Unit = {}
    override val data = delegate.data.combine(failRead) { prefs, fail ->
        if (fail) throw IOException("模拟布局读取失败")
        prefs
    }

    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
        beforeWrite()
        return delegate.updateData { prefs -> transform(prefs).also { afterTransform() } }
    }
}

private fun TodayViewModel.readScope(): CoroutineScope {
    val field = TodayViewModel::class.java.getDeclaredField("scope")
    field.isAccessible = true
    return field.get(this) as CoroutineScope
}

// 仅等待这次点击新建的作业，避免靠延时猜测写入有没有完成。
private fun TodayViewModel.clickLayout(action: TodayUiAction) = readScope().coroutineContext.job.run {
    val existing = children.toSet()
    onAction(action)
    children.filterNot { it in existing }.toList()
}

// 只挂起第一次调度，已有订阅和随后重开编辑器的点击仍在原调度器执行。
private suspend fun TodayViewModel.withHeldLayout(action: TodayUiAction, whileHeld: suspend () -> Unit) {
    val held = CompletableDeferred<Runnable>()
    val scope = readScope()
    val field = TodayViewModel::class.java.getDeclaredField("scope").apply { isAccessible = true }
    val dispatcher = object : CoroutineDispatcher() {
        override fun dispatch(context: CoroutineContext, block: Runnable) {
            if (!held.complete(block)) Dispatchers.Default.dispatch(context, block)
        }
    }
    val pending = try {
        field.set(this, CoroutineScope(scope.coroutineContext + dispatcher))
        clickLayout(action).also { assertTrue(held.isCompleted && it.isNotEmpty()) }
    } finally {
        field.set(this, scope)
    }
    try {
        whileHeld()
    } finally {
        held.await().run()
        pending.forEach { it.join() }
    }
}

private suspend fun clearViewModelForNavigationRace(viewModel: TodayViewModel) {
    val method = ViewModel::class.java.getDeclaredMethod("onCleared")
    method.isAccessible = true
    method.invoke(viewModel)
    // 关闭测试数据库前等待读侧协程退出。耐用写入仍由单独的 writeScope 执行。
    viewModel.readScope().coroutineContext.job.join()
}


/** 端到端级 JVM 竞态：停课 dispatch 后立刻清 owner，覆盖行仍落 Room。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class TodayViewModelDurableWriteTest {

    private object NoopAlarmScheduler : AlarmScheduler {
        override fun schedule(task: ReminderTaskDomain, preferExact: Boolean): ScheduleOutcome =
            ScheduleOutcome.Failed("TEST_NOOP")

        override fun cancel(taskId: String, generation: Int) = Unit
    }

    @Test fun layoutRetryRejectsOldSave() = checkLayoutRetry(reset = false, queued = false)

    @Test fun layoutRetryRejectsOldReset() = checkLayoutRetry(reset = true, queued = false)

    @Test fun layoutRetryRejectsQueuedSave() = checkLayoutRetry(reset = false, queued = true)

    @Test fun layoutRetryRejectsQueuedReset() = checkLayoutRetry(reset = true, queued = true)

    @Test fun layoutRebindRejectsSave() = checkRebind(Rebind.OLD, reset = false)
    @Test fun layoutRebindRejectsReset() = checkRebind(Rebind.OLD, reset = true)
    @Test fun layoutRebindRejectsQueuedSave() = checkRebind(Rebind.QUEUED, reset = false)
    @Test fun layoutRebindRejectsQueuedReset() = checkRebind(Rebind.QUEUED, reset = true)
    @Test fun layoutRebindRejectsOldSourceOnNewPage() = checkRebind(Rebind.FORWARDED, reset = false)
    @Test fun layoutRebindRejectsOldResetOnNewPage() = checkRebind(Rebind.FORWARDED, reset = true)
    @Test fun layoutRebindAfterDisposalDropsOldActions() = checkRebind(Rebind.DISPOSED, reset = false)
    @Test fun layoutRebindBeforeTransformRejectsSave() = checkRebind(Rebind.BEFORE, reset = false)
    @Test fun layoutRebindAfterTransformKeepsSaveWithoutReceipt() = checkRebind(Rebind.APPROVED, reset = false)

    private enum class Rebind { OLD, QUEUED, FORWARDED, DISPOSED, BEFORE, APPROVED }

    // 直接替换等值实例，刻意保留旧页面和擦除快照。屏障内两例仅验证校验时点，不模拟真实账号切换。
    private fun checkRebind(stage: Rebind, reset: Boolean) = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        lateinit var store: LayoutTestStore
        val fixture = DurableWriteViewModelFixture.create(context, "layout_rebind") {
            LayoutTestStore(it).also { wrapped -> store = wrapped }
        }
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        try {
            val services = fixture.repository.campusServicesRepository
            val defaults = HomeCardLayout(services.preferencesFlow.first())
            services.updateHomeCardLayout(defaults.order.reversed(), emptySet(), emptySet())
            val bytes = fixture.storedBytes()
            fun page() = fixture.startViewModel(createReminderCoordinator(fixture), TodayWriteExecutor.android(context))
            withTimeout(15_000L) {
                val old = page()
                val source = old.uiState.first { it.preferencesLoaded }
                val original = HomeCardLayout(source.prefs)
                val changed = original.copy(hidden = setOf(original.order.first()))
                val action = TodayUiAction.CommitHomeCardLayout(TodayCardEdit(source), if (reset) null else changed)
                old.onAction(TodayUiAction.CardEditExpired)
                val previous = checkNotNull(old.uiState.value.cardLayoutFeedback)
                val rebuilt = fixture.session.copy()
                assertEquals(fixture.session, rebuilt)
                assertTrue(fixture.session !== rebuilt)
                fun rebind() = fixture.bind(rebuilt)
                when (stage) {
                    Rebind.QUEUED -> old.withHeldLayout(action) { rebind() }
                    Rebind.BEFORE, Rebind.APPROVED -> {
                        val pause: suspend () -> Unit = { entered.complete(Unit); release.await() }
                        if (stage == Rebind.BEFORE) store.beforeWrite = pause else store.afterTransform = pause
                        val pending = old.clickLayout(action)
                        entered.await()
                        rebind()
                        release.complete(Unit)
                        pending.forEach { it.join() }
                    }
                    else -> {
                        if (stage == Rebind.DISPOSED) clearViewModelForNavigationRace(old)
                        rebind()
                        if (stage != Rebind.FORWARDED) old.clickLayout(action).forEach { it.join() }
                    }
                }
                val fresh = page()
                val current = fresh.uiState.first { it.preferencesLoaded }
                assertTrue(source.layoutWipeState === current.layoutWipeState)
                if (stage == Rebind.FORWARDED) fresh.clickLayout(action).forEach { it.join() }
                val expected = if (stage == Rebind.APPROVED) changed else original
                assertEquals("同世代旧操作的存储结果", expected, HomeCardLayout(services.preferencesFlow.first()))
                assertEquals(stage != Rebind.APPROVED, bytes.contentEquals(fixture.storedBytes()))
                assertEquals("旧页面不可收到重建后的回执", previous, old.uiState.value.cardLayoutFeedback)
                assertEquals(null, fresh.uiState.value.cardLayoutFeedback)
                assertEquals(expected, HomeCardLayout(current.prefs))
                val next = original.copy(hidden = setOf(original.order.last()))
                fresh.clickLayout(TodayUiAction.CommitHomeCardLayout(TodayCardEdit(current), next)).forEach { it.join() }
                assertEquals(next, HomeCardLayout(services.preferencesFlow.first()))
                val saved = fresh.uiState.first { HomeCardLayout(it.prefs) == next }
                fresh.clickLayout(TodayUiAction.CommitHomeCardLayout(TodayCardEdit(saved), null)).forEach { it.join() }
                assertEquals(defaults, HomeCardLayout(services.preferencesFlow.first()))
                assertEquals(null, fresh.uiState.value.cardLayoutFeedback)
            }
        } finally {
            release.complete(Unit)
            fixture.close()
        }
    }

    @Test fun layoutResetLeaveBeforeTransformPreservesFile() = checkResetOnLeave(approved = false)
    @Test fun layoutResetLeaveAfterTransformRestoresDefaults() = checkResetOnLeave(approved = true)

    private fun checkResetOnLeave(approved: Boolean) = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val armed = CompletableDeferred<Unit>()
        val fixture = DurableWriteViewModelFixture.create(context, "layout_reset_leave") { store ->
            object : DataStore<Preferences> by store {
                override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                    if (!armed.isCompleted) return store.updateData(transform)
                    return store.updateData { prefs ->
                        if (!approved) { entered.complete(Unit); release.await() }
                        transform(prefs).also { result ->
                            // 只把实际删除三键的转换视作恢复默认，空编辑不算放行。
                            if (approved && (prefs.asMap().keys - result.asMap().keys).size == 3) {
                                entered.complete(Unit)
                                release.await()
                            }
                        }
                    }
                }
            }
        }
        val harness = TodayCompositionHarness()
        try {
            // 仓库启动清洗也会编辑偏好，不能用它的转换来触发离页。
            fixture.awaitInitialCleanup()
            val services = fixture.repository.campusServicesRepository
            val defaults = HomeCardLayout(services.preferencesFlow.first())
            val custom = HomeCardLayout(defaults.order.reversed(), setOf(defaults.order[1]), setOf(defaults.order[2]))
            services.updateHomeCardLayout(custom.order, custom.hidden, custom.fullWidth)
            val bytes = fixture.storedBytes()
            val key = todaySessionKey(fixture.profile.id, fixture.repository.sessionGeneration)
            val factory = viewModelFactory {
                initializer { fixture.startViewModel(createReminderCoordinator(fixture), TodayWriteExecutor.android(context)) }
            }
            fun page(): TodayViewModel {
                lateinit var current: TodayViewModel
                harness.compose {
                    val owner = rememberTodayViewModelStoreOwner(key)
                    current = viewModel(viewModelStoreOwner = owner, key = key, factory = factory)
                }
                return current
            }
            withTimeout(30_000L) {
                val old = page()
                val source = old.uiState.first { it.preferencesLoaded }
                assertEquals(custom, HomeCardLayout(source.prefs))
                // 成功会清空旧提示，冲突会改写它。取消必须让原提示保持不变。
                old.onAction(TodayUiAction.CardEditExpired)
                val previous = checkNotNull(old.uiState.value.cardLayoutFeedback)
                armed.complete(Unit)
                old.onAction(TodayUiAction.CommitHomeCardLayout(TodayCardEdit(source), null))
                entered.await()
                harness.dispose()
                val scope = old.readScope().coroutineContext.job
                assertTrue(scope.isCancelled)
                assertFalse(scope.isCompleted)
                release.complete(Unit)
                scope.join()
                assertEquals(previous, old.uiState.value.cardLayoutFeedback)
                assertEquals(!approved, bytes.contentEquals(fixture.storedBytes()))
                val expected = if (approved) defaults else custom
                assertEquals(expected, HomeCardLayout(services.preferencesFlow.first()))
                val fresh = page()
                assertTrue(old !== fresh)
                val reopened = fresh.uiState.first { it.preferencesLoaded }
                assertEquals(expected, HomeCardLayout(reopened.prefs))
                assertEquals(null, reopened.cardLayoutFeedback)
            }
        } finally {
            release.complete(Unit)
            harness.dispose()
            fixture.close()
        }
    }

    @Test fun layoutWipeRejectsOldSave() = checkLayoutWipe(reset = false, queued = false)
    @Test fun layoutWipeRejectsOldReset() = checkLayoutWipe(reset = true, queued = false)
    @Test fun layoutWipeRejectsQueuedSave() = checkLayoutWipe(reset = false, queued = true)
    @Test fun layoutWipeRejectsQueuedReset() = checkLayoutWipe(reset = true, queued = true)

    private fun checkLayoutWipe(reset: Boolean, queued: Boolean) = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val fixture = DurableWriteViewModelFixture.create(context, "layout_wipe")
        try {
            val wiper = fixture.repository.profileDataWiper
            val services = fixture.repository.campusServicesRepository
            withTimeout(30_000L) {
                wiper.wipeAllPersonalData()
                val before = wiper.wipeState.value
                val vm = fixture.startViewModel(createReminderCoordinator(fixture), TodayWriteExecutor.android(context))
                val source = vm.uiState.first { it.preferencesLoaded }
                val original = HomeCardLayout(source.prefs)
                val changed = original.copy(order = original.order.reversed())
                val old = TodayUiAction.CommitHomeCardLayout(TodayCardEdit(source), if (reset) null else changed)
                suspend fun wipe() {
                    wiper.wipeAllPersonalData()
                    assertEquals(before.copy(generation = before.generation + 1), wiper.wipeState.value)
                    assertEquals(original, HomeCardLayout(services.preferencesFlow.first()))
                }
                if (queued) vm.withHeldLayout(old) { wipe() } else {
                    wipe()
                    vm.clickLayout(old).forEach { it.join() }
                }
                assertEquals("旧编辑不得写回", original, HomeCardLayout(services.preferencesFlow.first()))
                assertTrue("同值恢复默认也必须明确拒绝", vm.uiState.value.cardLayoutFeedback.orEmpty().contains("未保存"))
                val fresh = vm.uiState.first { it.preferencesLoaded && !old.edit.matches(it) }
                vm.clickLayout(TodayUiAction.CommitHomeCardLayout(TodayCardEdit(fresh), changed)).forEach { it.join() }
                assertEquals(changed, HomeCardLayout(services.preferencesFlow.first()))
                assertEquals(null, vm.uiState.value.cardLayoutFeedback)
                val saved = vm.uiState.first { HomeCardLayout(it.prefs) == changed }
                vm.clickLayout(TodayUiAction.CommitHomeCardLayout(TodayCardEdit(saved), null)).forEach { it.join() }
                assertEquals(original, HomeCardLayout(services.preferencesFlow.first()))
            }
        } finally {
            fixture.close()
        }
    }

    @Test fun layoutOrderNewResetBeatsHeldSave() = checkLayoutOrder(LayoutOrder.RESET)
    @Test fun layoutOrderSameValueSaveBeatsHeldSave() = checkLayoutOrder(LayoutOrder.SAME_VALUE)
    @Test fun layoutOrderNewSaveBeatsHeldReset() = checkLayoutOrder(LayoutOrder.REVERSE)
    @Test fun layoutOrderNewFailureKeepsFeedback() = checkLayoutOrder(LayoutOrder.FAILURE)
    @Test fun layoutOrderSequentialSaveThenReset() = checkLayoutOrder(LayoutOrder.SEQUENTIAL)

    private enum class LayoutOrder { RESET, SAME_VALUE, REVERSE, FAILURE, SEQUENTIAL }

    private fun checkLayoutOrder(order: LayoutOrder) = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        lateinit var store: LayoutTestStore
        val fixture = DurableWriteViewModelFixture.create(context, "layout_order") {
            LayoutTestStore(it).also { wrapped -> store = wrapped }
        }
        try {
            val services = fixture.repository.campusServicesRepository
            val defaults = HomeCardLayout(services.preferencesFlow.first())
            val changed = defaults.copy(order = defaults.order.reversed())
            assertFalse(defaults == changed)
            val reverse = order == LayoutOrder.REVERSE
            if (reverse) services.updateHomeCardLayout(changed.order, changed.hidden, changed.fullWidth)
            val vm = fixture.startViewModel(createReminderCoordinator(fixture), TodayWriteExecutor.android(context))
            withTimeout(10_000L) {
                val first = vm.uiState.first { it.preferencesLoaded }
                val initial = if (reverse) changed else defaults
                assertEquals(initial, HomeCardLayout(first.prefs))
                val old = TodayUiAction.CommitHomeCardLayout(TodayCardEdit(first), if (reverse) null else changed)
                val writes = AtomicInteger()
                store.beforeWrite = {
                    if (writes.incrementAndGet() == 1 && order == LayoutOrder.FAILURE) throw IOException("模拟新操作失败")
                }
                suspend fun checkResult(expected: HomeCardLayout) {
                    val stored = HomeCardLayout(services.preferencesFlow.first())
                    val state = vm.uiState.first { it.preferencesLoaded && HomeCardLayout(it.prefs) == stored }
                    if (order == LayoutOrder.FAILURE) assertTrue(state.cardLayoutFeedback.orEmpty().contains("重试"))
                    else assertEquals(null, state.cardLayoutFeedback)
                    assertEquals("存储与今日页面均应保留最后一次操作的结果", expected, stored)
                }
                suspend fun reopenAndCommit() {
                    val edit = TodayCardEdit(vm.uiState.value)
                    val replacement = if (reverse || order == LayoutOrder.SAME_VALUE) initial else null
                    vm.clickLayout(TodayUiAction.CommitHomeCardLayout(edit, replacement)).forEach { it.join() }
                    checkResult(initial)
                }
                if (order == LayoutOrder.SEQUENTIAL) {
                    vm.clickLayout(old).forEach { it.join() }
                    checkResult(changed)
                    reopenAndCommit()
                    assertEquals(2, writes.get())
                } else {
                    vm.withHeldLayout(old) {
                        reopenAndCommit()
                        assertEquals("重开的操作应先完成", 1, writes.get())
                    }
                    checkResult(initial)
                    assertEquals("过时操作不应再发起存储更新", 1, writes.get())
                }
            }
        } finally {
            fixture.close()
        }
    }

    @Test fun layoutOrderSupersededBeforeTransformIsRejected() = checkLayoutApproval(approved = false)
    @Test fun layoutOrderApprovedTransformFinishesDespiteNewReset() = checkLayoutApproval(approved = true)

    private fun checkLayoutApproval(approved: Boolean) = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        lateinit var store: LayoutTestStore
        val fixture = DurableWriteViewModelFixture.create(context, "layout_approval") {
            LayoutTestStore(it).also { wrapped -> store = wrapped }
        }
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        try {
            val vm = fixture.startViewModel(createReminderCoordinator(fixture), TodayWriteExecutor.android(context))
            withTimeout(10_000L) {
                val first = vm.uiState.first { it.preferencesLoaded }
                val defaults = HomeCardLayout(first.prefs)
                val changed = defaults.copy(order = defaults.order.reversed())
                // 两处都已进入擦除屏障，只有转换完成的写入已经获准。
                val hold: suspend () -> Unit = { entered.complete(Unit); release.await() }
                if (approved) store.afterTransform = hold else store.beforeWrite = hold
                val save = vm.clickLayout(TodayUiAction.CommitHomeCardLayout(TodayCardEdit(first), changed))
                entered.await()
                val reset = vm.clickLayout(TodayUiAction.CommitHomeCardLayout(TodayCardEdit(vm.uiState.value), null))
                release.complete(Unit)
                (save + reset).forEach { it.join() }
                val stored = HomeCardLayout(fixture.repository.campusServicesRepository.preferencesFlow.first())
                val state = vm.uiState.first { HomeCardLayout(it.prefs) == stored }
                assertEquals(if (approved) changed else defaults, stored)
                if (approved) assertTrue(state.cardLayoutFeedback.orEmpty().contains("原布局已失效"))
                else assertEquals(null, state.cardLayoutFeedback)
            }
        } finally {
            release.complete(Unit)
            fixture.close()
        }
    }

    private fun checkLayoutRetry(reset: Boolean, queued: Boolean) = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        lateinit var store: LayoutTestStore
        val fixture = DurableWriteViewModelFixture.create(context, "layout_retry") {
            LayoutTestStore(it).also { wrapped -> store = wrapped }
        }
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        try {
            val services = fixture.repository.campusServicesRepository
            val defaults = HomeCardLayout(services.preferencesFlow.first())
            services.updateHomeCardLayout(HomeCardModule.defaultOrderIds.reversed(), emptySet(), emptySet())
            val vm = fixture.startViewModel(createReminderCoordinator(fixture), TodayWriteExecutor.android(context))
            withTimeout(10_000L) {
                val source = vm.uiState.first { it.preferencesLoaded }
                val original = HomeCardLayout(source.prefs)
                assertFalse(original == defaults)
                val changed = original.copy(hidden = setOf(original.order.first()))
                val replacement = if (reset) null else changed
                val old = TodayUiAction.CommitHomeCardLayout(TodayCardEdit(source), replacement)
                val pending = if (queued) {
                    store.beforeWrite = { entered.complete(Unit); release.await() }
                    vm.clickLayout(old).also { entered.await() }
                } else emptyList()
                store.failRead.value = true
                vm.uiState.first { it.preferencesReadFailed }
                store.failRead.value = false
                vm.onAction(TodayUiAction.RetryPreferences)
                val retry = vm.uiState.first { it.preferencesLoaded }
                assertEquals(original, HomeCardLayout(retry.prefs))
                release.complete(Unit)
                (if (queued) pending else vm.clickLayout(old)).forEach { it.join() }
                assertEquals("旧操作不得在同值重读后生效", original, HomeCardLayout(services.preferencesFlow.first()))
                vm.clickLayout(TodayUiAction.CommitHomeCardLayout(TodayCardEdit(retry), replacement)).forEach { it.join() }
                assertEquals("新编辑仍可提交", replacement ?: defaults, HomeCardLayout(services.preferencesFlow.first()))
            }
        } finally {
            release.complete(Unit)
            fixture.close()
        }
    }

    private enum class LayoutFailure { BEFORE, TRANSACTION, IO }

    @Test fun layoutFeedbackReportsPreflightConflict() = checkLayoutFeedback(LayoutFailure.BEFORE)
    @Test fun layoutFeedbackReportsTransactionConflict() = checkLayoutFeedback(LayoutFailure.TRANSACTION)
    @Test fun layoutFeedbackClearsOnlySaveFailureAfterRetry() = checkLayoutFeedback(LayoutFailure.IO)

    private fun checkLayoutFeedback(failure: LayoutFailure) = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        lateinit var store: LayoutTestStore
        val fixture = DurableWriteViewModelFixture.create(context, "layout_feedback") {
            LayoutTestStore(it).also { wrapped -> store = wrapped }
        }
        try {
            val services = fixture.repository.campusServicesRepository
            val vm = fixture.startViewModel(createReminderCoordinator(fixture), TodayWriteExecutor.android(context))
            withTimeout(10_000L) {
                val source = vm.uiState.first { it.preferencesLoaded }
                val original = HomeCardLayout(source.prefs)
                val other = original.copy(order = original.order.reversed())
                suspend fun changeElsewhere() {
                    services.updateHomeCardLayout(other.order, other.hidden, other.fullWidth)
                }
                when (failure) {
                    LayoutFailure.BEFORE -> {
                        changeElsewhere()
                        vm.uiState.first { HomeCardLayout(it.prefs) == other }
                    }
                    LayoutFailure.TRANSACTION -> store.beforeWrite = {
                        store.beforeWrite = {}
                        changeElsewhere()
                    }
                    LayoutFailure.IO -> store.beforeWrite = { throw IOException("模拟保存失败") }
                }
                val action = TodayUiAction.CommitHomeCardLayout(TodayCardEdit(source), null)
                vm.clickLayout(action).forEach { it.join() }
                store.beforeWrite = {}
                assertTrue("冲突或写入失败要能感知", vm.uiState.value.cardLayoutFeedback.orEmpty().contains("未保存"))
                val kept = if (failure == LayoutFailure.IO) original else other
                assertEquals(kept, HomeCardLayout(services.preferencesFlow.first()))
                val fresh = vm.uiState.first { HomeCardLayout(it.prefs) == kept }
                val replacement = kept.copy(hidden = setOf(kept.order.first()))
                vm.clickLayout(TodayUiAction.CommitHomeCardLayout(TodayCardEdit(fresh), replacement)).forEach { it.join() }
                assertEquals(replacement, HomeCardLayout(services.preferencesFlow.first()))
                assertEquals("成功后不能残留失败提示", null, vm.uiState.value.cardLayoutFeedback)
                vm.onAction(TodayUiAction.SyncParcels)
                val parcel = vm.uiState.first { it.dynamicSyncBanner?.contains("校园云快递") == true }.dynamicSyncBanner
                val latest = vm.uiState.first { HomeCardLayout(it.prefs) == replacement }
                vm.clickLayout(action).forEach { it.join() }
                assertTrue(vm.uiState.value.cardLayoutFeedback.orEmpty().contains("未保存"))
                assertEquals(parcel, vm.uiState.value.dynamicSyncBanner)
                vm.clickLayout(TodayUiAction.CommitHomeCardLayout(TodayCardEdit(latest), null)).forEach { it.join() }
                assertEquals("不能误清其他业务横幅", parcel, vm.uiState.value.dynamicSyncBanner)
                assertEquals(null, vm.uiState.value.cardLayoutFeedback)
            }
        } finally {
            fixture.close()
        }
    }

    @Test
    fun parcelActionsRequireVisibleConfirmationAndNeverReportUnboundSourcesAsUpdated() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val fixture = DurableWriteViewModelFixture.create(context, "prof_today_parcel_" + System.nanoTime())
        try {
            val dao = fixture.database.cloudAndParcelDao()
            val viewModel = fixture.startViewModel(createReminderCoordinator(fixture), TodayWriteExecutor.android(context))
            viewModel.onAction(TodayUiAction.SyncParcels)
            val result = withTimeout(10_000L) {
                viewModel.uiState.first { it.dynamicSyncBanner?.contains("校园云快递") == true }
            }
            val banner = requireNotNull(result.dynamicSyncBanner)
            assertTrue(banner.contains("未绑定收件手机号"))
            assertTrue(banner.contains("未绑定通行证"))
            assertFalse(banner.contains("快递已更新"))

            repeat(6) { n ->
                dao.upsertParcelItem(
                    ParcelItemEntity(
                        id = "test$n", trackingNumber = "SF1000000$n", carrierName = "快递", carrierCode = "SF",
                        status = "READY_FOR_PICKUP", pickupCode = null, stationName = "北苑驿站", itemTitle = null,
                        estimatedDeliveryText = "待取", sourcesJson = "[]", fieldProvenanceJson = "{}",
                        checkpointsJson = "[]", createdAtEpochMillis = 1L, updatedAtEpochMillis = n.toLong()
                    )
                )
            }
            val visible = withTimeout(10_000L) { viewModel.uiState.first { it.parcelItems.size == 6 } }.parcelItems
            viewModel.onAction(TodayUiAction.MarkStationParcelsPickedUp("北苑驿站"))
            val hub = fixture.repository.parcelHubRepository
            val selection = requireNotNull(hub.takePickupConfirmation())
            assertEquals(visible.take(4), selection.items)
            assertEquals(visible, dao.getParcelItemsSnapshot())
            assertTrue(hub.takePickupConfirmation() == null)
        } finally {
            fixture.close()
        }
    }

    @Test
    fun seatStopUsesClickedRowAndKeepsFeedbackAfterTheCardDisappears() = runBlocking {
        val fixture = DurableWriteViewModelFixture.create(
            RuntimeEnvironment.getApplication(), "prof_today_seat_" + System.nanoTime()
        )
        val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val dao = fixture.database.cloudAndParcelDao()
            val plan = LibraryBookingPlanEntity(
                id = "fixture-reminder", schoolId = fixture.profile.schoolId, executionMode = "MANUAL_REMINDER",
                targetLocalDate = "2099-12-16", targetLocalTime = "08:33", timezoneId = "Asia/Shanghai",
                precheckAtEpochMillis = 1, finalCheckAtEpochMillis = 2, fireAtEpochMillis = 3,
                precheckStatus = "ARMED", finalCheckStatus = "ARMED", fireStatus = "ARMED",
                preferredAreaName = "合成阅览室", preferredSeatLabel = "模拟座位", allowAlternativeSeat = false,
                cloudJobId = null, externalBookingId = null, evidenceSha256 = null, priceMicropeach = 0,
                paymentState = "NOT_REQUIRED", status = "ARMED", stateVersion = 1, generation = 1,
                lastDiagnosticMessage = "", createdAtEpochMillis = 1, updatedAtEpochMillis = 1
            )
            dao.upsertLibraryBookingPlan(plan)
            val executor = TodayWriteExecutor(writeScope, object : TodaySessionWriteRunner {
                override suspend fun <T : Any> withActiveSessionWrite(
                    profileId: String, sessionGeneration: Long, write: suspend () -> T
                ): T = write()
            })
            val vm = fixture.startViewModel(createReminderCoordinator(fixture), executor)
            withTimeout(10_000L) { vm.uiState.first { plan in it.bookingPlans } }
            vm.onAction(TodayUiAction.StopSeatDelegation(plan.copy(generation = 0)))
            assertTrue(vm.uiState.value.seatStopFeedback.orEmpty().contains("未发出"))
            assertEquals(plan, dao.getLibraryBookingPlanById(plan.id))
            vm.onAction(TodayUiAction.StopSeatDelegation(plan))
            val stopped = withTimeout(10_000L) {
                vm.uiState.first { it.seatStopFeedback.orEmpty().contains("委托已停止") }
            }
            assertEquals(null, stopped.stoppingSeatPlanId)
            assertEquals("CANCELLED", dao.getLibraryBookingPlanById(plan.id)?.status)
            vm.onAction(TodayUiAction.DismissSeatStopFeedback)
            assertEquals(null, vm.uiState.value.seatStopFeedback)

            val inFlight = plan.copy(status = "EXECUTING", fireStatus = "DISPATCH_INTENT", generation = 3)
            dao.upsertLibraryBookingPlan(inFlight)
            withTimeout(10_000L) { vm.uiState.first { inFlight in it.bookingPlans } }
            vm.onAction(TodayUiAction.StopSeatDelegation(inFlight))
            withTimeout(10_000L) { vm.uiState.first { it.seatStopFeedback.orEmpty().contains("停止结果待查") } }
            assertEquals("DELEGATION_STOPPED_RESULT_UNKNOWN", dao.getLibraryBookingPlanById(plan.id)?.status)
        } finally {
            writeScope.coroutineContext.job.cancelAndJoin()
            fixture.close()
        }
    }

    @Test
    fun cancelClassOccurrenceSurvivesImmediateViewModelClearRace() = runBlocking {
        val fixture = DurableWriteViewModelFixture.create(
            RuntimeEnvironment.getApplication(),
            "prof_today_durable_" + System.nanoTime()
        )
        val writeStarted = CompletableDeferred<Unit>()
        val releaseWrite = CompletableDeferred<Unit>()
        val writeFinished = CompletableDeferred<Unit>()
        val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val termId = "2026-2027-1"
            fixture.repository.timetableRepository.addManualCourseWithRule(
                termId = termId,
                name = "待停课合成课",
                teacher = null,
                rawRoom = "合成教室",
                weekday = DayOfWeek.MONDAY,
                startPeriod = 1,
                endPeriod = 2,
                weeks = setOf(1),
                colorArgb = 0xFF0072BC
            )
            val rule = fixture.dao.getRulesSnapshot().single { it.termId == termId }
            val course = fixture.dao.getCoursesSnapshot().single { it.id == rule.courseId }
            val occurrence = ClassOccurrence(
                occurrenceId = "occ_durable_cancel",
                courseId = course.id,
                ruleId = rule.id,
                courseName = course.name,
                colorArgb = course.colorArgb,
                date = LocalDate.of(2026, 10, 12),
                teachingWeek = 7,
                weekday = DayOfWeek.MONDAY,
                startPeriod = 1,
                endPeriod = 2,
                startTime = LocalTime.of(8, 0),
                endTime = LocalTime.of(9, 40),
                rawRoom = "合成教室"
            )
            val detailState = TimelineOccurrenceState(
                occurrence = occurrence,
                status = ClassStatus.UPCOMING,
                topPx = 0f,
                heightPx = 1f,
                statusText = "未开始"
            )
            val executor = TodayWriteExecutor(
                writeScope = writeScope,
                runner = object : TodaySessionWriteRunner {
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
            val viewModel = fixture.startViewModel(
                reminderCoordinator = createReminderCoordinator(fixture),
                writeExecutor = executor
            )

            viewModel.onAction(TodayUiAction.CancelClassOccurrence(detailState, termId))
            withTimeout(10_000L) { writeStarted.await() }
            clearViewModelForNavigationRace(viewModel)
            releaseWrite.complete(Unit)

            withTimeout(10_000L) { writeFinished.await() }
            assertTrue(
                "ViewModel owner 已清理后，停课覆盖仍必须写入 Room",
                fixture.dao.getOccurrenceOverridesSnapshot().any {
                    it.courseRuleId == rule.id && it.dateIso == occurrence.date.toString() && it.canceled
                }
            )
        } finally {
            releaseWrite.complete(Unit)
            writeScope.coroutineContext.job.cancelAndJoin()
            fixture.close()
        }
    }

    @Test
    fun legacyRestoreReviewSurvivesImmediateViewModelClearAndIsProfileIsolated(): Unit = runBlocking {
        val fixture = DurableWriteViewModelFixture.create(
            RuntimeEnvironment.getApplication(),
            "prof_today_legacy_review_" + System.nanoTime()
        )
        val otherProfileFixture = DurableWriteViewModelFixture.create(
            RuntimeEnvironment.getApplication(),
            "prof_today_legacy_other_" + System.nanoTime()
        )
        val writeStarted = CompletableDeferred<Unit>()
        val releaseWrite = CompletableDeferred<Unit>()
        val writeFinished = CompletableDeferred<Unit>()
        val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val termId = "2026-2027-1"
            fixture.repository.timetableRepository.addManualCourseWithRule(
                termId = termId,
                name = "旧版调课合成课",
                teacher = null,
                rawRoom = "旧版原教室",
                weekday = DayOfWeek.MONDAY,
                startPeriod = 1,
                endPeriod = 2,
                weeks = setOf(1),
                colorArgb = 0xFF0072BC
            )
            val rule = fixture.dao.getRulesSnapshot().single { it.termId == termId }
            val course = fixture.dao.getCoursesSnapshot().single { it.id == rule.courseId }
            val sourceDate = LocalDate.of(2026, 10, 12)
            val targetDate = LocalDate.of(2026, 10, 14)
            fixture.dao.upsertOccurrenceOverrides(
                listOf(
                    OccurrenceOverride(
                        id = "ov_legacy_src",
                        termId = termId,
                        courseId = course.id,
                        courseRuleId = rule.id,
                        date = sourceDate,
                        canceled = true,
                        reason = "已调至 2026-10-14"
                    ).toEntity(),
                    OccurrenceOverride(
                        id = "ov_legacy_tgt_a",
                        termId = termId,
                        courseId = course.id,
                        courseRuleId = null,
                        date = targetDate,
                        startPeriod = 1,
                        endPeriod = 2,
                        room = "旧教室A",
                        canceled = false,
                        reason = "由 2026-10-12 调入"
                    ).toEntity(),
                    OccurrenceOverride(
                        id = "ov_legacy_tgt_b",
                        termId = termId,
                        courseId = course.id,
                        courseRuleId = null,
                        date = targetDate,
                        startPeriod = 5,
                        endPeriod = 6,
                        room = "旧教室B",
                        canceled = false,
                        reason = "由 2026-10-12 调入"
                    ).toEntity()
                )
            )
            val actionSnapshot = fixture.dao.getOccurrenceOverridesSnapshot().map { it.toDomain() }
            val gatedExecutor = TodayWriteExecutor(
                writeScope = writeScope,
                runner = object : TodaySessionWriteRunner {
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
            val firstViewModel = fixture.startViewModel(
                reminderCoordinator = createReminderCoordinator(fixture),
                writeExecutor = gatedExecutor
            )

            val restoreOperationKey = "legacy-restore-owner-clear"
            firstViewModel.onAction(
                TodayUiAction.RestoreCanceledOccurrence(
                    termId = termId,
                    date = sourceDate,
                    courseName = course.name,
                    overrideId = null,
                    mergedRuleIds = listOf(rule.id),
                    occurrenceOverrides = actionSnapshot,
                    writeToken = restoreOperationKey
                )
            )
            withTimeout(10_000L) { writeStarted.await() }
            clearViewModelForNavigationRace(firstViewModel)
            releaseWrite.complete(Unit)
            withTimeout(10_000L) { writeFinished.await() }

            val rowsAfterRestore = fixture.dao.getOccurrenceOverridesSnapshot()
            assertTrue(rowsAfterRestore.none { it.id == "ov_legacy_src" })
            assertTrue(rowsAfterRestore.any { it.id == "ov_legacy_tgt_a" })
            assertTrue(rowsAfterRestore.any { it.id == "ov_legacy_tgt_b" })
            val expectedTargetIds = setOf("ov_legacy_tgt_a", "ov_legacy_tgt_b")
            assertEquals(
                expectedTargetIds,
                withTimeout(10_000L) {
                    fixture.repository.timetableRepository.legacyRestoreReviewTargetsFlow.first().map { it.id }.toSet()
                }
            )
            assertTrue(
                "另一 Profile 的 DataStore/journal 不得看到本 Profile 核对候选",
                withTimeout(10_000L) {
                    otherProfileFixture.repository.timetableRepository.legacyRestoreReviewTargetsFlow.first()
                }.isEmpty()
            )

            val passthroughWrites = Channel<Unit>(Channel.UNLIMITED)
            val passthroughExecutor = TodayWriteExecutor(
                writeScope = writeScope,
                runner = object : TodaySessionWriteRunner {
                    override suspend fun <T : Any> withActiveSessionWrite(
                        profileId: String,
                        sessionGeneration: Long,
                        write: suspend () -> T
                    ): T? = write()
                },
                afterSuccessfulWrite = { passthroughWrites.trySend(Unit) }
            )
            val restoredViewModel = fixture.startViewModel(
                reminderCoordinator = createReminderCoordinator(fixture),
                writeExecutor = passthroughExecutor
            )
            try {
                withTimeout(10_000L) {
                    restoredViewModel.uiState.first { state ->
                        state.pendingLegacyRestoreTargets.map { it.id }.toSet() == expectedTargetIds
                    }
                }

                val deleteOperationKey = "legacy-review-delete-a"
                restoredViewModel.onAction(
                    TodayUiAction.DeleteLegacyOccurrenceOverride(
                        overrideId = "ov_legacy_tgt_a",
                        writeToken = deleteOperationKey
                    )
                )
                withTimeout(10_000L) {
                    restoredViewModel.uiState.first { it.writeCompletions.containsKey(deleteOperationKey) }
                }
                assertTrue(restoredViewModel.uiState.value.writeCompletions.getValue(deleteOperationKey).isSuccess)
                withTimeout(10_000L) { passthroughWrites.receive() }
                assertTrue(fixture.dao.getOccurrenceOverridesSnapshot().none { it.id == "ov_legacy_tgt_a" })
                withTimeout(10_000L) {
                    restoredViewModel.uiState.first { state ->
                        state.pendingLegacyRestoreTargets.map { it.id } == listOf("ov_legacy_tgt_b")
                    }
                }
                assertEquals(
                    listOf("ov_legacy_tgt_b"),
                    withTimeout(10_000L) {
                        fixture.repository.timetableRepository.legacyRestoreReviewTargetsFlow.first().map { it.id }
                    }
                )

                restoredViewModel.onAction(TodayUiAction.ClearLegacyRestoreTargets)
                // 等待耐用写完成 DataStore 落盘与内存缓存更新后再冷订阅 journal Flow，
                // 避免并发写/非加锁冷读撞上 androidx.datastore 1.1.3 的版本号丢事件竞态（b/431787506）。
                withTimeout(10_000L) { passthroughWrites.receive() }
                assertTrue(
                    withTimeout(10_000L) {
                        fixture.repository.timetableRepository.legacyRestoreReviewTargetsFlow.first()
                    }.isEmpty()
                )
                withTimeout(10_000L) {
                    restoredViewModel.uiState.first { it.pendingLegacyRestoreTargets.isEmpty() }
                }
            } finally {
                clearViewModelForNavigationRace(restoredViewModel)
            }
        } finally {
            releaseWrite.complete(Unit)
            writeScope.coroutineContext.job.cancelAndJoin()
            fixture.close()
            otherProfileFixture.close()
        }
    }

    private fun createReminderCoordinator(fixture: DurableWriteViewModelFixture): ReminderCoordinator {
        val constructor = ReminderCoordinator::class.java.declaredConstructors
            .single { it.parameterCount == 4 }
        constructor.isAccessible = true
        return constructor.newInstance(
            RuntimeEnvironment.getApplication(),
            fixture.repository,
            NoopAlarmScheduler,
            AccountBackgroundScope(fixture.profile.id, 1L)
        ) as ReminderCoordinator
    }

    @Test
    fun sameKindConcurrentCompletionsStayBoundToOwnOperationToken() = runBlocking {
        val fixture = DurableWriteViewModelFixture.create(
            RuntimeEnvironment.getApplication(),
            "prof_today_token_" + System.nanoTime()
        )
        val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
        val firstGate = CompletableDeferred<Unit>()
        val secondGate = CompletableDeferred<Unit>()
        val firstStarted = CompletableDeferred<Unit>()
        val secondStarted = CompletableDeferred<Unit>()
        val starts = AtomicInteger(0)
        try {
            val executor = TodayWriteExecutor(
                writeScope = writeScope,
                runner = object : TodaySessionWriteRunner {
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
            val viewModel = fixture.startViewModel(
                reminderCoordinator = createReminderCoordinator(fixture),
                writeExecutor = executor
            )
            val firstOperationKey = "operation-a"
            val secondOperationKey = "operation-b"

            viewModel.onAction(TodayUiAction.DeleteLegacyOccurrenceOverride("legacy-operation-a", writeToken = firstOperationKey))
            viewModel.onAction(TodayUiAction.DeleteLegacyOccurrenceOverride("legacy-operation-b", writeToken = secondOperationKey))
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

            viewModel.onAction(TodayUiAction.ConsumeWriteCompletion(secondOperationKey))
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
            val executor = TodayWriteExecutor(writeScope, object : TodaySessionWriteRunner {
                override suspend fun <T : Any> withActiveSessionWrite(
                    profileId: String,
                    sessionGeneration: Long,
                    write: suspend () -> T
                ): T? = error("查看学期不应进入持久写入")
            })
            val vm = fixture.startViewModel(createReminderCoordinator(fixture), executor)
            withTimeout(10_000L) { vm.uiState.first { it.currentTerm?.id == current && it.terms.size == 2 } }
            vm.onAction(TodayUiAction.SelectCurrentTerm(history, "history"))
            assertEquals(history, vm.uiState.value.currentTerm?.id)
            assertTrue(vm.uiState.value.writeCompletions.getValue("history").isSuccess)
            assertEquals(before, repo.currentTermContext())
            vm.onAction(TodayUiAction.SelectCurrentTerm("missing", "stale"))
            assertFalse(vm.uiState.value.writeCompletions.getValue("stale").isSuccess)
            assertEquals(history, vm.uiState.value.currentTerm?.id)
            vm.onAction(TodayUiAction.SelectCurrentTerm(current))
            assertEquals(current, vm.uiState.value.currentTerm?.id)
            assertEquals(before, repo.currentTermContext())
        } finally {
            writeScope.coroutineContext.job.cancelAndJoin()
            fixture.close()
        }
    }

    @Test
    fun roomChangeAndUndoAfterReopeningOnlyTouchOneClassAndOneDate() = runBlocking {
        val fixture = DurableWriteViewModelFixture.create(
            RuntimeEnvironment.getApplication(), "today_room_" + System.nanoTime()
        )
        val writeScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            val term = "2026-2027-1"
            val date = LocalDate.of(2026, 8, 31)
            val timetable = fixture.repository.timetableRepository
            fixture.repository.termRepository.ensureTermExistsAndUpdateCalendar(term, date, setCurrent = true)
            for (room in listOf("甲班", "乙班")) {
                timetable.addManualCourseWithRule(
                    term, "同名课", room, room, DayOfWeek.MONDAY, 1, 2, setOf(1, 3), 0xFF0072BC
                )
            }
            val rules = timetable.rulesFlow.first()
            val rule = rules.single { it.rawRoom == "乙班" }
            val occ = ClassOccurrence(
                occurrenceId = "group-b", courseId = rule.courseId, ruleId = rule.id,
                courseName = "同名课", colorArgb = 0xFF0072BC, date = date, teachingWeek = 1,
                weekday = date.dayOfWeek, startPeriod = 1, endPeriod = 2,
                startTime = LocalTime.of(8, 0), endTime = LocalTime.of(9, 40), rawRoom = rule.rawRoom
            )
            val executor = TodayWriteExecutor(writeScope, object : TodaySessionWriteRunner {
                override suspend fun <T : Any> withActiveSessionWrite(
                    profileId: String, sessionGeneration: Long, write: suspend () -> T
                ): T? = write()
            })
            val first = fixture.startViewModel(createReminderCoordinator(fixture), executor)
            val detail = TimelineOccurrenceState(
                occurrence = occ, status = ClassStatus.UPCOMING, topPx = 0f, heightPx = 1f, statusText = "未开始"
            )
            first.onAction(TodayUiAction.ChangeRoomOnce(detail, term, "东楼", "save"))
            withTimeout(10_000L) { first.uiState.first { it.writeCompletions["save"]?.isSuccess == true } }
            val row = timetable.occurrenceOverridesFlow.first().single()
            assertEquals(rule.id, row.courseRuleId)
            assertEquals(date, row.date)
            assertEquals("东楼", row.room)
            assertEquals(rules, timetable.rulesFlow.first())
            val reopened = fixture.startViewModel(createReminderCoordinator(fixture), executor)
            val snapshot = withTimeout(10_000L) { reopened.uiState.first { it.occurrenceOverrides.isNotEmpty() } }
            reopened.onAction(TodayUiAction.RestoreCanceledOccurrence(
                term, date, occ.courseName, row.id, occ.mergedRuleIds, snapshot.occurrenceOverrides, "undo", true
            ))
            withTimeout(10_000L) { reopened.uiState.first { it.writeCompletions["undo"]?.isSuccess == true } }
            assertTrue(timetable.occurrenceOverridesFlow.first().isEmpty())
            assertEquals(rules, timetable.rulesFlow.first())
        } finally {
            writeScope.coroutineContext.job.cancelAndJoin()
            fixture.close()
        }
    }
}
