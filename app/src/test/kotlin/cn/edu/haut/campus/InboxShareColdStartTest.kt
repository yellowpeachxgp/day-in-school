package cn.edu.haut.campus

import android.app.Application
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.platform.InfiniteAnimationPolicy
import androidx.compose.ui.platform.WindowRecomposerFactory
import androidx.compose.ui.platform.WindowRecomposerPolicy
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.room.Room
import androidx.work.Configuration
import androidx.work.WorkManager
import androidx.work.impl.WorkManagerImpl
import cn.edu.haut.campus.core.automation.android.AutomationRuntime
import cn.edu.haut.campus.core.database.AccountProfileEntity
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.ActiveProfileEntity
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.GlobalProfileRegistry
import cn.edu.haut.campus.core.database.HautDatabase
import cn.edu.haut.campus.core.database.InboxItemEntity
import cn.edu.haut.campus.core.database.ProfileDataWipePhase
import cn.edu.haut.campus.core.database.inboxDatabase
import cn.edu.haut.campus.core.database.inboxScope
import cn.edu.haut.campus.core.designsystem.HautCampusTheme
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.inbox.InboxOrigin
import cn.edu.haut.campus.core.inbox.android.InboxIngestOutcome
import cn.edu.haut.campus.core.inbox.android.InboxProposalView
import cn.edu.haut.campus.core.inbox.android.InboxRuntime
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.SchoolProfile
import cn.edu.haut.campus.core.reminder.AccountBackgroundScope
import cn.edu.haut.campus.core.reminder.ReminderCoordinator
import cn.edu.haut.campus.core.reminder.focus.FocusCoordinator
import cn.edu.haut.campus.feature.inbox.InboxRoute
import cn.edu.haut.campus.feature.inbox.InboxShareReceiverActivity
import cn.edu.haut.campus.feature.inbox.InboxViewModel
import cn.edu.haut.campus.feature.inbox.state.InboxUiAction
import cn.edu.haut.campus.feature.inbox.ui.InboxScreen
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.robolectric.shadows.ShadowDialog
import org.robolectric.util.ReflectionHelpers
import org.robolectric.util.ReflectionHelpers.ClassParameter
import java.security.Provider
import java.security.Security
import java.time.DayOfWeek
import java.util.UUID
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executor
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.TimeUnit

/** 阻止清单中的 Application 在测试种入注册库之前启动。 */
class InboxColdStartHostApplication : Application(), Configuration.Provider {
    // 装配真实调度接口，合成回归中的后台 Worker 保持停用。
    override val workManagerConfiguration: Configuration =
        Configuration.Builder().setExecutor { }.build()
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], application = InboxColdStartHostApplication::class)
@LooperMode(LooperMode.Mode.PAUSED)
class InboxShareColdStartTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val sessions: AccountSessionCoordinator get() = AccountSessionCoordinator.getInstance(app)
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var reachedRestore = CompletableDeferred<ActiveSession>()
    private var finishRestore = CompletableDeferred<Unit>()
    private var share: ActivityController<InboxShareReceiverActivity>? = null
    private var campusApplication: HautCampusApplication? = null
    private var fixtureWorkManager: WorkManagerImpl? = null
    private var fixtureWorkExecutor: ExecutorService? = null
    private var previousWorkDelegate: WorkManagerImpl? = null
    private val savedProfile = "stored-inbox-profile-" + UUID.randomUUID()
    private val savedAccount = "stored-inbox-account-" + UUID.randomUUID()

    // 实际应用装配会清除 AI 和同步密钥。Robolectric 未提供设备密钥库，复用合成回跳测试的端口。
    private val wipeKeystore = object : Provider("AndroidKeyStore", 1.0, "合成擦除密钥库") {
        init { put("KeyStore.AndroidKeyStore", CloudCallbackKeyStore::class.java.name) }
    }
    private var installedKeystore = false

    @Before
    fun startInIsolatedProcessFixture() {
        assertTrue(app is InboxColdStartHostApplication)
        installedKeystore = Security.addProvider(wipeKeystore) != -1
        ReflectionHelpers.setStaticField(AccountSessionCoordinator::class.java, "instance", null)
        InboxRuntime.deactivateCurrent()
    }

    @After
    fun closeFixture() {
        try {
            stopProcessFixture()
        } finally {
            background.cancel()
            if (installedKeystore) Security.removeProvider(wipeKeystore.name)
        }
    }

    @Test
    fun configuredLegacyProfileKeepsItsDataAndDeduplicatesAfterRestart() {
        writeSavedProfile()
        val legacy = restoreWithoutShare()
        await(background.async {
            val repository = legacy.repository
            repository.campusServicesRepository.completeOnboarding()
            val term = repository.inboxDatabase.campusDao().observeTerms().first().first()
            repository.timetableRepository.addManualCourseWithRule(
                termId = term.id,
                name = LEGACY_COURSE,
                teacher = null,
                rawRoom = "合成教室",
                weekday = DayOfWeek.TUESDAY,
                startPeriod = 3,
                endPeriod = 4,
                weeks = setOf(1),
                colorArgb = 0xFF0072BC
            )
        })
        restartOnSameStorage()
        val waiting = startAppAndPauseRestore()
        assertEquals(savedProfile, waiting.profileId)
        assertEquals(0, inboxCount(waiting))
        assertTrue(await(background.async {
            waiting.repository.inboxDatabase.campusDao().getCoursesSnapshot().any {
                it.name == LEGACY_COURSE && it.userModified
            }
        }))

        val receiver = startShare()
        assertSame(AccountSessionState.Loading, sessions.states.value)
        assertFalse(receiver.get().isFinishing)
        val restored = recreateShare(receiver)

        finishRestore.complete(Unit)
        val active = readySession()
        waitUntil("导入完成并返回收件箱") { restored.get().isFinishing }
        val rows = await(background.async { active.repository.inboxDatabase.inboxDao().getItemsSnapshot() })
        assertEquals(1, rows.size)
        assertEquals(savedProfile, rows.single().scopeProfileId)
        assertEquals(savedAccount, rows.single().scopeAccountId)
        val launch = shadowOf(restored.get()).nextStartedActivity
        assertEquals("inbox", launch.getStringExtra("extra_overlay_route"))
        assertEquals(AccountBackgroundScope.from(active), AccountBackgroundScope.read(launch))
        assertNull(shadowOf(restored.get()).nextStartedActivity)

        restartOnSameStorage()
        val replaySession = startAppAndPauseRestore()
        val replay = startShare()
        finishRestore.complete(Unit)
        waitUntil("重复分享处理完成") { replay.get().isFinishing }
        assertEquals(active.profileId, replaySession.profileId)
        assertEquals(1, inboxCount(replaySession))
    }

    @Test
    fun autoCreatedPlaceholderStillRejectsColdShareAfterProcessRestart() {
        val first = assertColdShareRejected()
        assertFalse(first.hasSavedProfile)
        restartOnSameStorage()
        val second = assertColdShareRejected()

        // 第二次确实恢复了同一持久档，且该档仍停留在待配置状态。
        assertTrue(second.hasSavedProfile)
        assertEquals(first.active.repository.inboxScope, second.active.repository.inboxScope)
        assertEquals(first.active.generation, second.active.generation)
    }

    @Test
    fun explicitlyCreatedOfflineProfileAcceptsColdShareWithoutCredentials() {
        restoreWithoutShare()
        val school = SchoolProfile(SchoolId("synthetic-inbox-offline"), "合成离线学校")
        val profile = await(background.async { sessions.createOfflineProfile(school, "合成手动身份") })
        val manual = await(background.async { sessions.switchProfile(profile.id) })
        val preferences = await(background.async { manual.repository.campusServicesRepository.preferencesFlow.first() })
        assertTrue(preferences.hasCompletedOnboarding)
        assertFalse(preferences.hasSavedCredentials)

        restartOnSameStorage()
        val waiting = startAppAndPauseRestore()
        val receiver = startShare()
        finishRestore.complete(Unit)
        val active = readySession()
        assertSame(waiting, active)
        waitUntil("已配置离线档完成导入") { receiver.get().isFinishing }

        assertEquals(profile.id, active.profileId)
        val row = await(background.async { active.repository.inboxDatabase.inboxDao().getItemsSnapshot().single() })
        assertEquals(manual.repository.inboxScope.profileId.value, row.scopeProfileId)
        assertEquals(manual.repository.inboxScope.accountId.value, row.scopeAccountId)
    }

    @Test
    fun failedRestoreIsASeparateTerminalResult() {
        writeSavedProfile()
        val waiting = startAppAndPauseRestore(failRestore = true)
        val receiver = startShare()
        finishRestore.complete(Unit)

        waitForMessage(receiver, "身份恢复失败，请打开应用重试后重新分享")
        assertTrue(sessions.states.value is AccountSessionState.Failure)
        assertEquals(0, inboxCount(waiting))
    }

    @Test
    fun shareDeliveredDuringSwitchCannotAdoptItsDestination() {
        writeSavedProfile()
        val saved = startAppAndPauseRestore()
        finishRestore.complete(Unit)
        readySession()
        val target = await(background.async { sessions.createOfflineProfile(saved.school, "测试备用身份") })
        val beganSwitch = CompletableDeferred<Unit>()
        val allowSwitch = CompletableDeferred<Unit>()
        sessions.registerLifecycleHook("00_inbox_test_switch", beforeSwitch = {
            beganSwitch.complete(Unit)
            allowSwitch.await()
        }, afterSwitch = {})
        val switch = background.async { sessions.switchProfile(target.id) }

        try {
            await(beganSwitch)
            assertTrue(sessions.states.value is AccountSessionState.Switching)
            val receiver = startShare()
            waitForMessage(receiver, CANCELED)
            allowSwitch.complete(Unit)
            val active = await(switch)
            assertEquals(0, inboxCount(saved))
            assertEquals(0, inboxCount(active))
            assertNull(shadowOf(receiver.get()).nextStartedActivity)
        } finally {
            allowSwitch.complete(Unit)
        }
    }

    @Test
    fun coldShareDoesNotRebindWhenSwitchStartsBeforeItsContinuation() {
        writeSavedProfile()
        val saved = startAppAndPauseRestore()
        val receiver = startShare()
        val beganSwitch = CompletableDeferred<Unit>()
        val allowSwitch = CompletableDeferred<Unit>()
        sessions.registerLifecycleHook("00_inbox_test_switch", beforeSwitch = {
            beganSwitch.complete(Unit)
            allowSwitch.await()
        }, afterSwitch = {})
        val switch = background.async {
            sessions.awaitInitialRestore()
            val target = sessions.createOfflineProfile(saved.school, "恢复后切换的测试身份")
            sessions.switchProfile(target.id)
        }

        try {
            finishRestore.complete(Unit)
            // 让恢复和切换在 IO 上发生，不执行接收 Activity 在主线程排队的后续工作。
            runBlocking { withTimeout(20_000) { beganSwitch.await() } }
            waitForMessage(receiver, CANCELED)
            allowSwitch.complete(Unit)
            assertEquals(0, inboxCount(await(switch)))
            assertEquals(0, inboxCount(saved))
            assertNull(shadowOf(receiver.get()).nextStartedActivity)
        } finally {
            allowSwitch.complete(Unit)
        }
    }

    @Test
    fun canceledColdShareAndSavedInstanceCannotBeConsumedAgain() {
        writeSavedProfile()
        val saved = startAppAndPauseRestore()
        val receiver = startShare()
        receiver.get().finish()

        // 新实例没有前一 Activity 的 ViewModelStore，模拟系统用原 Intent 恢复任务。
        val restored = Robolectric.buildActivity(InboxShareReceiverActivity::class.java, notice())
        try {
            restored.create(Bundle()).start().resume()
            waitForMessage(restored, "上次导入已中断，请重新分享")
            finishRestore.complete(Unit)
            readySession()
            assertEquals(0, inboxCount(saved))
            assertNull(shadowOf(restored.get()).nextStartedActivity)
        } finally {
            restored.close()
        }
    }

    @Test
    fun sharesCannotWriteBetweenRoomWipeAndConfigurationReset() {
        val active = configuredOfflineSession()
        val runtime = checkNotNull(InboxRuntime.current(active))
        val wiper = active.repository.profileDataWiper
        val oldGeneration = wiper.wipeState.value.generation
        assertEquals(true, await(background.async { runtime.isConfiguredForShare(oldGeneration) }))
        seedShare(active)

        val resetLock = lockConfigurationReset(active)
        val wipe = background.async { wiper.wipeAllPersonalData() }
        try {
            awaitRoomCleared(active)
            val wiping = wiper.wipeState.value
            assertEquals(ProfileDataWipePhase.WIPING, wiping.phase)
            assertTrue(wiping.generation > oldGeneration)
            assertNull(await(background.async { runtime.isConfiguredForShare(wiping.generation) }))
            assertRejectedShare(active)
        } finally {
            resetLock.unlock()
        }

        await(wipe)
        assertEquals(ProfileDataWipePhase.SUCCEEDED, wiper.wipeState.value.phase)
        assertEquals(false, await(background.async { runtime.isConfiguredForShare(wiper.wipeState.value.generation) }))
        await(background.async { active.repository.campusServicesRepository.completeOnboarding() })
        assertEquals(InboxIngestOutcome.Rejected("share-authorization-revoked"), await(background.async {
            runtime.ingestText("合成的旧授权通知", InboxOrigin.SHARE_SHEET, isAuthorized = { runtime.isCurrent(oldGeneration) })
        }))
        assertEquals(0, inboxCount(active))
        assertEquals(0, originalCount(active))
        seedShare(active)
    }

    @Test
    fun canceledWipeKeepsItsProfileClosedAfterProcessRestart() {
        val active = configuredOfflineSession()
        val wiper = active.repository.profileDataWiper
        seedShare(active)

        val resetLock = lockConfigurationReset(active)
        val wipe = background.async { wiper.wipeAllPersonalData() }
        try {
            awaitRoomCleared(active)
            await(background.async { wipe.cancelAndJoin() })
            assertEquals(ProfileDataWipePhase.CANCELLED, wiper.wipeState.value.phase)
        } finally {
            resetLock.unlock()
        }
        assertTrue(hasCompletedOnboarding(active))
        assertRejectedShare(active)

        restartOnSameStorage()
        val waiting = startAppAndPauseRestore()
        val receiver = startShare()
        finishRestore.complete(Unit)
        val restored = readySession()
        assertSame(waiting, restored)
        assertEquals(active.profileId, restored.profileId)
        assertTrue(hasCompletedOnboarding(restored))
        waitForMessage(receiver, CANCELED)
        assertNull(shadowOf(receiver.get()).nextStartedActivity)
        assertEquals(0, inboxCount(restored))
        assertEquals(0, originalCount(restored))
        closeShare()

        // 上一轮的中断状态可由显式重试收尾；之后仍需重新确认身份配置。
        await(background.async { restored.repository.profileDataWiper.wipeAllPersonalData() })
        assertFalse(hasCompletedOnboarding(restored))
    }

    @Test
    fun failedRoomWipeClosesShareAdmissionWithoutClaimingSuccess() {
        val active = configuredOfflineSession()
        seedShare(active)
        val wiper = active.repository.profileDataWiper
        val database = active.repository.inboxDatabase
        await(background.async {
            val sql = database.openHelper.writableDatabase
            sql.execSQL("CREATE TRIGGER reject_test_wipe BEFORE DELETE ON inbox_items BEGIN SELECT RAISE(ABORT, '合成擦除失败'); END")
            try {
                assertTrue(runCatching { wiper.wipeAllPersonalData() }.isFailure)
            } finally {
                sql.execSQL("DROP TRIGGER reject_test_wipe")
            }
        })
        assertEquals(ProfileDataWipePhase.FAILED, wiper.wipeState.value.phase)
        assertTrue(hasCompletedOnboarding(active))
        val receiver = startShare()
        waitForMessage(receiver, CANCELED)
        assertNull(shadowOf(receiver.get()).nextStartedActivity)
        assertEquals(1, inboxCount(active))
        assertEquals(1, originalCount(active))
    }

    @Test
    fun failedRecoveryDeniesSessionAndSyncUntilUserRetriesFromRecoveryScreen() {
        val first = configuredOfflineSession()
        seedOrdinaryNotice(first, OLD_NOTICE)
        val failureKey = "a_synthetic_stopped_task"
        first.repository.profileDataWiper.registerBeforeWipeHook(failureKey) { error("合成任务尚未停止") }
        assertTrue(await(background.async { runCatching { first.repository.profileDataWiper.wipeAllPersonalData() }.isFailure }))
        restartOnSameStorage()
        // 重新装配缺少该钩子时仍应保留待办。普通会话与提交许可必须拒绝本档案。
        val restored = restoreWithoutShare()
        val wiper = restored.repository.profileDataWiper
        assertEquals(ProfileDataWipePhase.FAILED, wiper.wipeState.value.phase)
        assertNull(sessions.currentSnapshot())
        assertNull(await(background.async { sessions.withActiveSession(restored.profileId, restored.generation) { true } }))
        assertNull(sessions.submitWhileCurrent(restored, {}, { error("不得提交") }))
        assertEquals(1, inboxCount(restored))
        assertTrue(hasCompletedOnboarding(restored))
        assertEquals("当前档案清除未完成，已暂停同步", await(background.async {
            restored.repository.syncOrchestrator.syncWithCampusCloud().exceptionOrNull()?.message
        }))
        wiper.registerBeforeWipeHook(failureKey) {}
        var retry: Deferred<Boolean>? = null
        withInboxPage(content = {
            val state by wiper.wipeState.collectAsState()
            HautCampusTheme {
                if (!state.allowsAccess) ProfileWipeRecoveryScreen(state) { generation ->
                    retry = background.async { wiper.retryPendingWipe(generation) }
                }
            }
        }) { route ->
            route.requireText(app.getString(R.string.cis_profile_wipe_pending), 10_000)
            route.requireNoText(OLD_NOTICE)
            assertTrue(route.clickText(app.getString(R.string.cis_shell_retry)))
            assertTrue(await(checkNotNull(retry)))
        }
        assertSame(restored, sessions.currentSnapshot())
        assertFalse(hasCompletedOnboarding(restored))
        assertEquals(0, inboxCount(restored))
        assertEquals(0, originalCount(restored))
    }

    @Test
    fun ordinaryInboxClosesOpenPreviewBeforeRoomWipeAndAfterFailedRestart() {
        val recorder = InboxSelectRecorder()
        val active = configuredOfflineSession(recorder)
        seedOrdinaryNotice(active, OLD_NOTICE)
        val database = active.repository.inboxDatabase
        val item = await(background.async { database.inboxDao().getItemsSnapshot().single() })
        await(background.async {
            database.openHelper.writableDatabase.execSQL(
                "CREATE TRIGGER reject_ordinary_inbox_wipe BEFORE DELETE ON inbox_items " +
                    "BEGIN SELECT RAISE(ABORT, '合成收件箱擦除失败'); END"
            )
        })
        val wiper = active.repository.profileDataWiper
        try {
            withOrdinaryInbox({ active }) { route ->
                route.requireText(OLD_NOTICE, 10_000)
                assertTrue(route.clickText(OLD_NOTICE))
                route.requireText("原文与候选对照")
                route.requireText("新建日程", 10_000)
                route.requireText("查看文本原件")
                assertTrue(route.clickText("查看文本原件"))
                waitUntil("已打开普通收件箱原件") {
                    route.pump()
                    ShadowDialog.getLatestDialog()?.isShowing == true
                }
                val dialog = checkNotNull(ShadowDialog.getLatestDialog())
                assertTrue(failWipeWithRetainedCollectors(active, item, recorder) {
                    assertOrdinaryInboxClosed(route)
                    assertFalse(dialog.isShowing)
                    assertEquals(1, inboxCount(active))
                    assertEquals(1, originalCount(active))
                }.isFailure)
                assertEquals(ProfileDataWipePhase.FAILED, wiper.wipeState.value.phase)
                assertOrdinaryInboxClosed(route)
            }
        } finally {
            await(background.async {
                database.openHelper.writableDatabase.execSQL("DROP TRIGGER reject_ordinary_inbox_wipe")
            })
        }

        restartOnSameStorage()
        val restored = restoreWithoutShare()
        assertEquals(active.profileId, restored.profileId)
        // 故障已解除，真实 Application 在同一分区重启后应自动完成余项，仍需重新配置。
        assertEquals(ProfileDataWipePhase.SUCCEEDED, restored.repository.profileDataWiper.wipeState.value.phase)
        assertFalse(hasCompletedOnboarding(restored))
        assertEquals(0, inboxCount(restored))
        assertEquals(0, originalCount(restored))
        withOrdinaryInbox({ restored }) { route ->
            assertOrdinaryInboxClosed(route)
            await(background.async { restored.repository.campusServicesRepository.completeOnboarding() })
            route.requireText("暂无待确认通知", 10_000)
            seedOrdinaryNotice(restored, NEW_NOTICE)
            route.requireText(NEW_NOTICE, 10_000)
            route.requireNoText(OLD_NOTICE)
            route.requireNoText(LATE_NOTICE)
            assertTrue(route.clickText(NEW_NOTICE))
            route.requireText("新建日程", 10_000)
        }
    }

    private fun failWipeWithRetainedCollectors(
        active: ActiveSession,
        item: InboxItemEntity,
        recorder: InboxSelectRecorder,
        assertClosed: () -> Unit
    ): Result<Unit> {
        val runtime = checkNotNull(InboxRuntime.current(active))
        val wiper = active.repository.profileDataWiper
        val generation = wiper.wipeState.value.generation
        recorder.isWiping = { wiper.wipeState.value.phase == ProfileDataWipePhase.WIPING }
        val items = Channel<List<InboxItemEntity>?>(Channel.UNLIMITED)
        val proposals = Channel<List<InboxProposalView>?>(Channel.UNLIMITED)
        // 独立保留生产读取流，刻意不接收 ViewModel 的取消，以验证 SQL 边界本身。
        val listCollector = background.launch { runtime.observeItems(generation).collect { items.send(it) } }
        val proposalCollector = background.launch {
            runtime.observeProposals(item.id, generation).collect { proposals.send(it) }
        }
        try {
            assertEquals(item.id, checkNotNull(await(background.async { items.receive() })).single().id)
            val proposal = checkNotNull(await(background.async { proposals.receive() })).single()
            val confirmation = await(background.async { runtime.applier.previewForProposal(proposal, emptyMap()) })
            val before = recorder.counts(wiping = false)
            assertTrue(before.first > 0 && before.second > 0)

            val beforeRoom = CompletableDeferred<Unit>()
            val resumeWipe = CompletableDeferred<Unit>()
            // 生产擦除在 WIPING 持久化后才调用此钩子，Room 清理仍在钩子之后。
            wiper.registerBeforeWipeHook("test_inbox_before_room_wipe") {
                beforeRoom.complete(Unit)
                resumeWipe.await()
            }
            val wipe = background.async(start = CoroutineStart.UNDISPATCHED) {
                runCatching { wiper.wipeAllPersonalData() }
            }
            try {
                val configured = await(background.async {
                    try {
                        withTimeout(10_000) {
                            select<Unit> {
                                beforeRoom.onAwait { }
                                wipe.onAwait {
                                    throw AssertionError("擦除在持久化暂停点前结束", it.exceptionOrNull())
                                }
                            }
                            wiper.configuredAccessChanges.first()
                        }
                    } catch (timeout: TimeoutCancellationException) {
                        throw AssertionError(
                            "等待擦除暂停超时，阶段=${wiper.wipeState.value.phase}，已到达暂停点=${beforeRoom.isCompleted}",
                            timeout
                        )
                    }
                })
                assertFalse(configured)
                assertTrue(hasCompletedOnboarding(active))
                assertEquals(ProfileDataWipePhase.WIPING, wiper.wipeState.value.phase)
                assertEquals(generation + 1, wiper.wipeState.value.generation)
                val dao = active.repository.inboxDatabase.inboxDao()
                // 写入合成夹具，确定两张表都发出真实失效信号，而旧 Collector 仍在线。
                await(background.async {
                    assertEquals(1, dao.updateItemExtraction(item.id, item.extractionBlobId, LATE_NOTICE, 1))
                    dao.upsertProposal(proposal.entity.copy(updatedAtEpochMs = proposal.entity.updatedAtEpochMs + 1))
                    withTimeout(10_000) {
                        items.receiveAsFlow().first { it == null }
                        proposals.receiveAsFlow().first { it == null }
                    }
                })
                assertTrue(listCollector.isActive && proposalCollector.isActive)
                assertEquals("session-changed", await(background.async {
                    runtime.applier.applyConfirmed(confirmation, generation)
                }).errorKind)
                assertEquals(InboxIngestOutcome.Rejected("session-changed"), await(background.async {
                    runtime.ingestText("合成擦除前的旧分享", InboxOrigin.SHARE_SHEET) { runtime.isCurrent(generation) }
                }))
                assertClosed()
                assertEquals("WIPING 期间条目与候选取行 SELECT", 0 to 0, recorder.counts(wiping = true))
            } finally {
                resumeWipe.complete(Unit)
            }
            return await(wipe)
        } finally {
            await(background.async {
                listCollector.cancelAndJoin()
                proposalCollector.cancelAndJoin()
            })
        }
    }

    @Test
    fun admittedRoomSnapshotKeepsItsPermitUntilSelectReturnsAfterCollectorCancellation() {
        val recorder = InboxSelectRecorder()
        val active = configuredOfflineSession(recorder)
        seedOrdinaryNotice(active, OLD_NOTICE)
        val runtime = checkNotNull(InboxRuntime.current(active))
        val wiper = active.repository.profileDataWiper
        val generation = wiper.wipeState.value.generation
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val published = CompletableDeferred<Unit>()
        recorder.beforeItemSelect = {
            if (entered.complete(Unit)) runBlocking { withTimeout(15_000) { release.await() } }
        }
        val reader = background.launch(Dispatchers.Unconfined) {
            runtime.observeItems(generation).first()
            published.complete(Unit)
        }
        val wipe = try {
            await(entered)
            reader.cancel()
            // 立即尝试推进擦除世代；SQL 回调仍未放行，擦除必须等在屏障之外。
            background.async(start = CoroutineStart.UNDISPATCHED) { wiper.wipeAllPersonalData() }.also {
                assertFalse(reader.isCompleted)
                assertEquals(ProfileDataWipePhase.IDLE, wiper.wipeState.value.phase)
            }
        } finally {
            recorder.beforeItemSelect = null
            release.complete(Unit)
            reader.cancel()
        }
        await(background.async { reader.join() })
        assertFalse(published.isCompleted)
        await(wipe)
        assertEquals(ProfileDataWipePhase.SUCCEEDED, wiper.wipeState.value.phase)
        assertEquals(0, inboxCount(active))
        assertEquals(0, originalCount(active))
    }

    @Test
    fun canceledInboxDetailKeepsPermitUntilRoomSelectReturns() {
        val recorder = InboxSelectRecorder()
        val active = configuredOfflineSession(recorder)
        seedOrdinaryNotice(active, OLD_NOTICE)
        val wiper = active.repository.profileDataWiper
        val generation = wiper.wipeState.value.generation
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val beforeRoom = CompletableDeferred<Unit>()
        val resumeWipe = CompletableDeferred<Unit>()
        recorder.isWiping = { wiper.wipeState.value.phase == ProfileDataWipePhase.WIPING }
        wiper.registerBeforeWipeHook("test_inbox_canceled_detail_before_room") {
            beforeRoom.complete(Unit)
            resumeWipe.await()
        }

        val owner = object : ViewModelStoreOwner {
            override val viewModelStore = ViewModelStore()
        }
        val runtime = checkNotNull(InboxRuntime.current(active))
        val viewModel = ViewModelProvider(owner, InboxViewModel.factory(runtime))[InboxViewModel::class.java]
        try {
            waitUntil("普通收件箱读取合成条目") { viewModel.uiState.value.items.size == 1 }
            val itemId = viewModel.uiState.value.items.single().id
            recorder.beforeDetailSelect = {
                if (entered.complete(Unit)) runBlocking { withTimeout(15_000) { release.await() } }
            }
            viewModel.dispatch(InboxUiAction.OpenItem(itemId))
            await(entered)
            assertEquals(itemId, viewModel.uiState.value.detail?.itemId)
            assertTrue(viewModel.uiState.value.detail?.loading == true)
            viewModel.dispatch(InboxUiAction.BackToList)
            assertNull(viewModel.uiState.value.detail)
            shadowOf(Looper.getMainLooper()).idle()

            val wipe = background.async(start = CoroutineStart.UNDISPATCHED) { wiper.wipeAllPersonalData() }
            assertEquals(ProfileDataWipePhase.IDLE, wiper.wipeState.value.phase)
            assertEquals(generation, wiper.wipeState.value.generation)
            assertTrue(await(background.async { wiper.configuredAccessChanges.first() }))

            // 暂停读取阶段走真实 ViewModel 动作，返回列表后再安装同一状态驱动的页面。
            withInboxPage(content = {
                val state by viewModel.uiState.collectAsState()
                MaterialTheme { InboxScreen(state = state, onAction = viewModel::dispatch) }
            }) { route ->
                route.requireText(OLD_NOTICE, 10_000)
                route.requireNoText("原文与候选对照")
                assertFalse(beforeRoom.isCompleted)

                release.complete(Unit)
                val configured = await(background.async {
                    withTimeout(10_000) {
                        beforeRoom.await()
                        wiper.configuredAccessChanges.first()
                    }
                })
                assertFalse(configured)
                assertEquals(ProfileDataWipePhase.WIPING, wiper.wipeState.value.phase)
                assertEquals(generation + 1, wiper.wipeState.value.generation)
                assertNull(viewModel.uiState.value.detail)
                assertOrdinaryInboxClosed(route)
                assertEquals(0 to 0, recorder.counts(wiping = true))

                resumeWipe.complete(Unit)
                await(wipe)
                assertOrdinaryInboxClosed(route)
                assertEquals(0, inboxCount(active))
                assertEquals(0, originalCount(active))
            }
        } finally {
            recorder.beforeDetailSelect = null
            release.complete(Unit)
            resumeWipe.complete(Unit)
            owner.viewModelStore.clear()
        }
    }

    @Test
    fun canceledWipeHidesRetainedInboxAfterRestartWhileOtherProfileWorks() {
        val active = configuredOfflineSession()
        seedOrdinaryNotice(active, OLD_NOTICE)
        val wiper = active.repository.profileDataWiper
        withOrdinaryInbox({ active }) { route ->
            route.requireText(OLD_NOTICE, 10_000)
            val roomLock = lockWiper(active, "bookingPlanStateMutex")
            val wipe = background.async { wiper.wipeAllPersonalData() }
            try {
                assertOrdinaryInboxClosed(route)
                await(background.async { wipe.cancelAndJoin() })
                assertEquals(ProfileDataWipePhase.CANCELLED, wiper.wipeState.value.phase)
            } finally {
                roomLock.unlock()
            }
            assertOrdinaryInboxClosed(route)
            assertEquals(1, inboxCount(active))
            assertEquals(1, originalCount(active))
        }

        restartOnSameStorage()
        val restored = restoreWithoutShare()
        assertTrue(hasCompletedOnboarding(restored))
        assertEquals(1, inboxCount(restored))
        assertEquals(1, originalCount(restored))
        val shown = mutableStateOf(restored)
        withOrdinaryInbox({ shown.value }) { route ->
            assertOrdinaryInboxClosed(route)
            val other = await(background.async {
                val profile = sessions.createOfflineProfile(restored.school, "合成正常收件箱身份")
                sessions.switchProfile(profile.id)
            })
            shown.value = other
            seedOrdinaryNotice(other, NEW_NOTICE)
            route.requireText(NEW_NOTICE, 10_000)
            route.requireNoText(OLD_NOTICE)
        }
    }

    private fun withOrdinaryInbox(active: () -> ActiveSession, block: (ComposeSemanticsHarness) -> Unit) {
        withInboxPage({ MaterialTheme { InboxRoute(active(), onBack = {}) } }, block)
    }

    @OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
    private fun withInboxPage(content: @Composable () -> Unit, block: (ComposeSemanticsHarness) -> Unit) {
        // 语义断言保留真实页面及其状态变化。合成窗口只停住进度指示器等无限动画。
        val infiniteAnimationPolicy = object : InfiniteAnimationPolicy {
            override suspend fun <R> onInfiniteOperation(block: suspend () -> R): R = awaitCancellation()
        }
        var recomposer: Recomposer? = null
        val factory = WindowRecomposerFactory { root ->
            root.createLifecycleAwareWindowRecomposer(infiniteAnimationPolicy).also { recomposer = it }
        }
        try {
            WindowRecomposerPolicy.withFactory(factory) {
                ComposeSemanticsHarness.launch(content)
            }.use(block)
        } finally {
            recomposer?.let { window ->
                window.cancel()
                await(background.async { window.join() })
            }
        }
    }

    private fun assertOrdinaryInboxClosed(route: ComposeSemanticsHarness) {
        route.requireText("当前身份尚未就绪，暂时无法打开收件箱", 10_000)
        route.requireNoText(OLD_NOTICE)
        route.requireNoText(LATE_NOTICE)
        route.requireNoText("原文与候选对照")
        route.requireNoText("查看文本原件")
        route.requireNoText("新建日程")
    }

    private fun seedOrdinaryNotice(active: ActiveSession, title: String) {
        val runtime = checkNotNull(InboxRuntime.current(active))
        val result = await(background.async {
            runtime.ingestText("$title 2026-12-03 14:00 在 A101 举行", InboxOrigin.SHARE_SHEET)
        })
        assertTrue(result is InboxIngestOutcome.Created)
    }

    private fun configuredOfflineSession(recorder: InboxSelectRecorder? = null): ActiveSession {
        val initial = restoreWithoutShare()
        return await(background.async {
            val profile = sessions.createOfflineProfile(initial.school, "合成擦除测试身份")
            if (recorder != null) installRecordedRoom(profile.id, recorder)
            sessions.switchProfile(profile.id)
        }).also { assertTrue(hasCompletedOnboarding(it)) }
    }

    private suspend fun installRecordedRoom(profileId: String, recorder: InboxSelectRecorder) {
        val registry = ReflectionHelpers.getField<GlobalProfileRegistry>(sessions, "registry")
        val profile = checkNotNull(registry.profiles().profile(profileId))
        val database = Room.databaseBuilder(app, HautDatabase::class.java, profile.databaseName)
            .setQueryCallback({ sql, _ -> recorder.record(sql) }, Executor { it.run() })
            .build()
        val preferences = PreferenceDataStoreFactory.create(
            produceFile = { app.preferencesDataStoreFile(profile.preferencesName) }
        )
        // 只给尚未打开的合成 Profile 安装 Room 查询记录器；会话、擦除和重启走生产实现。
        val constructor = CampusRepository::class.java.declaredConstructors.single { it.parameterCount == 6 }
        val repository = constructor.newInstance(app, database, preferences, profile, null, null) as CampusRepository
        val factory = ReflectionHelpers.getField<Any>(sessions, "factory")
        val repositories = ReflectionHelpers.getField<MutableMap<String, CampusRepository>>(factory, "repositories")
        check(repositories.putIfAbsent(profileId, repository) == null)
    }

    private class InboxSelectRecorder {
        private val tables = Regex("""\bFROM\s+[`"]?(inbox_items|inbox_proposals)\b""", RegexOption.IGNORE_CASE)
        private val queries = ConcurrentLinkedQueue<Pair<String, Boolean>>()
        @Volatile var isWiping: () -> Boolean = { false }
        @Volatile var beforeItemSelect: (() -> Unit)? = null
        @Volatile var beforeDetailSelect: (() -> Unit)? = null

        fun record(sql: String) {
            val statement = sql.trimStart()
            // 残留数量由夹具另行断言，只记录应用读取条目或候选内容的 SELECT。
            if (!statement.startsWith("SELECT ", ignoreCase = true) ||
                statement.startsWith("SELECT COUNT(", ignoreCase = true)
            ) return
            val table = tables.find(statement)?.groupValues?.get(1)?.lowercase() ?: return
            if (table == "inbox_items") {
                beforeItemSelect?.invoke()
                if (statement.contains(" WHERE id = ?", ignoreCase = true)) beforeDetailSelect?.invoke()
            }
            queries.add(table to isWiping())
        }

        fun counts(wiping: Boolean): Pair<Int, Int> =
            queries.count { it == ("inbox_items" to wiping) } to
                queries.count { it == ("inbox_proposals" to wiping) }
    }

    private fun seedShare(active: ActiveSession) {
        val receiver = startShare()
        waitUntil("合成分享保存完成") { receiver.get().isFinishing }
        val launch = checkNotNull(shadowOf(receiver.get()).nextStartedActivity)
        assertEquals("inbox", launch.getStringExtra("extra_overlay_route"))
        assertEquals(AccountBackgroundScope.from(active), AccountBackgroundScope.read(launch))
        assertNull(shadowOf(receiver.get()).nextStartedActivity)
        assertEquals(1, inboxCount(active))
        assertEquals(1, originalCount(active))
        closeShare()
    }

    private fun assertRejectedShare(active: ActiveSession) {
        val receiver = startShare()
        waitForMessage(receiver, CANCELED)
        assertNull(shadowOf(receiver.get()).nextStartedActivity)
        assertEquals(0, inboxCount(active))
        assertEquals(0, originalCount(active))
        closeShare()
    }

    private fun closeShare() {
        val receiver = share.also { share = null }
        receiver?.close()
    }

    private fun lockConfigurationReset(active: ActiveSession): Mutex {
        // 阻塞生产擦除流程已有的末段锁，准确停在 Room 提交与 DataStore 重置之间。
        return lockWiper(active, "cloudTokenMutex")
    }

    private fun lockWiper(active: ActiveSession, field: String): Mutex {
        val mutex = ReflectionHelpers.getField<Mutex>(active.repository.profileDataWiper, field)
        await(background.async { mutex.lock() })
        return mutex
    }

    private fun awaitRoomCleared(active: ActiveSession) {
        waitUntil("Room 已完成清除") { inboxCount(active) == 0 }
        assertEquals(0, originalCount(active))
        assertTrue(hasCompletedOnboarding(active))
    }

    private fun hasCompletedOnboarding(active: ActiveSession): Boolean = await(background.async {
        active.repository.campusServicesRepository.preferencesFlow.first().hasCompletedOnboarding
    })

    private fun originalCount(active: ActiveSession): Int =
        await(background.async { active.repository.inboxDatabase.vaultDao().countBlobStore() })

    private fun assertColdShareRejected(): AccountSessionState.Ready {
        val waiting = startAppAndPauseRestore()
        val receiver = startShare()
        finishRestore.complete(Unit)
        val restored = await(background.async { sessions.awaitInitialRestore() as AccountSessionState.Ready })
        assertSame(waiting, restored.active)
        assertFalse(await(background.async {
            waiting.repository.campusServicesRepository.preferencesFlow.first().hasCompletedOnboarding
        }))
        waitForMessage(receiver, NOT_CONFIGURED)
        assertEquals(0, inboxCount(waiting))
        assertEquals(0, originalCount(waiting))
        assertNull(shadowOf(receiver.get()).nextStartedActivity)
        return restored
    }

    private fun restoreWithoutShare(): ActiveSession {
        startAppAndPauseRestore()
        finishRestore.complete(Unit)
        return readySession()
    }

    /**
     * 结束本轮 Application、Activity 和实际存储句柄，用原注册库、分区库及 DataStore 启动下一轮。
     * 反射仅释放 Robolectric 同 JVM 中的实例，磁盘状态由生产接口写入和恢复。
     */
    private fun restartOnSameStorage() {
        checkNotNull(campusApplication)
        stopProcessFixture()
        reachedRestore = CompletableDeferred()
        finishRestore = CompletableDeferred()
    }

    private fun stopProcessFixture() {
        val previousApp = campusApplication
        val previousSessions = ReflectionHelpers.getStaticField<AccountSessionCoordinator?>(
            AccountSessionCoordinator::class.java, "instance"
        )
        try {
            closeShare()
        } finally {
            val testJobs = background.coroutineContext.job.children.toList()
            try {
                await(background.async {
                    try {
                        testJobs.forEach { it.cancel() }
                        previousApp?.let { closeScope(it, "applicationScope") }
                        testJobs.joinAll()
                        ReminderCoordinator.deactivateCurrent()
                        FocusCoordinator.deactivateCurrent()
                        AutomationRuntime.deactivateCurrent(app)
                        InboxRuntime.deactivateCurrent()
                    } finally {
                        try {
                            closeFixtureWorkManager()
                        } finally {
                            previousSessions?.let { closeSessionStorage(it) }
                        }
                    }
                })
            } finally {
                campusApplication = null
                ReflectionHelpers.setStaticField(AccountSessionCoordinator::class.java, "instance", null)
            }
        }
    }

    private suspend fun closeSessionStorage(coordinator: AccountSessionCoordinator) {
        val registry = ReflectionHelpers.getField<GlobalProfileRegistry>(coordinator, "registry")
        val factory = ReflectionHelpers.getField<Any>(coordinator, "factory")
        val repositories = ReflectionHelpers.getField<Map<String, CampusRepository>>(factory, "repositories")
        try {
            for (repository in repositories.values) {
                try {
                    closeScope(repository, "repoScope")
                    var store = ReflectionHelpers.getField<Any>(repository, "preferences")
                    // Preferences 工厂在 Android 上有多层委托包装，关闭持有文件锁的 DataStore。
                    while (store.javaClass.name == "androidx.datastore.preferences.core.PreferenceDataStore") {
                        store = ReflectionHelpers.getField<Any>(store, "delegate")
                    }
                    closeScope(store, "scope")
                } finally {
                    repository.inboxDatabase.close()
                }
            }
        } finally {
            registry.close()
        }
    }

    private suspend fun closeScope(owner: Any, field: String) {
        ReflectionHelpers.getField<CoroutineScope>(owner, field).coroutineContext.job.cancelAndJoin()
    }

    private suspend fun startFixtureWorkManager() {
        check(fixtureWorkManager == null && fixtureWorkExecutor == null)
        val host = app as InboxColdStartHostApplication
        val executor = Executors.newSingleThreadExecutor().also { fixtureWorkExecutor = it }
        val configuration = Configuration.Builder(host.workManagerConfiguration)
            .setTaskExecutor { task ->
                try {
                    executor.execute(task)
                } catch (closed: RejectedExecutionException) {
                    // 合成进程结束后，排队晚到的重新调度回调不能重新打开已关闭的库。
                    if (!executor.isShutdown) throw closed
                }
            }
            .build()
        // 真实 Application 的调度必须使用本次合成进程，不能沿用 Robolectric 中别的应用实例。
        val manager = ReflectionHelpers.callStaticMethod<WorkManagerImpl>(
            workManagerFactory, "createWorkManager",
            ClassParameter.from(Context::class.java, host),
            ClassParameter.from(Configuration::class.java, configuration)
        )
        previousWorkDelegate = ReflectionHelpers.getStaticField(WorkManagerImpl::class.java, "sDelegatedInstance")
        fixtureWorkManager = manager
        WorkManagerImpl.setDelegate(manager)
        assertSame(manager, WorkManager.getInstance(host))
        awaitSchedulingQueue(manager)
    }

    private suspend fun closeFixtureWorkManager() {
        val manager = fixtureWorkManager
        try {
            manager?.let {
                val managerScope = ReflectionHelpers.callInstanceMethod<CoroutineScope>(it, "getWorkManagerScope")
                managerScope.coroutineContext.job.cancelAndJoin()
                awaitSchedulingQueue(it)
            }
        } finally {
            try {
                fixtureWorkExecutor?.let { executor ->
                    executor.shutdown()
                    runInterruptible { executor.awaitTermination(Long.MAX_VALUE, TimeUnit.NANOSECONDS) }
                }
                manager?.workDatabase?.close()
            } finally {
                if (manager != null) WorkManagerImpl.setDelegate(previousWorkDelegate)
                previousWorkDelegate = null
                fixtureWorkManager = null
                fixtureWorkExecutor = null
            }
        }
    }

    private suspend fun awaitSchedulingQueue(manager: WorkManagerImpl) {
        val queued = CompletableDeferred<Unit>()
        manager.workTaskExecutor.serialTaskExecutor.execute { queued.complete(Unit) }
        queued.await()
    }

    private fun startAppAndPauseRestore(failRestore: Boolean = false): ActiveSession {
        val coordinator = sessions
        assertSame(AccountSessionState.Loading, coordinator.states.value)
        await(background.async { startFixtureWorkManager() })
        coordinator.registerLifecycleHook("zz_inbox_test_restore", beforeSwitch = {}, afterSwitch = {
            reachedRestore.complete(it)
            finishRestore.await()
            check(!failRestore) { "合成恢复失败" }
        })
        // 在合成注册库和屏障就绪后才启动真实 Application.onCreate，保留其异步恢复与所有装配。
        val campusApp = HautCampusApplication().also { campusApplication = it }
        ReflectionHelpers.callInstanceMethod<Unit>(
            campusApp, "attachBaseContext", ClassParameter.from(Context::class.java, app.baseContext)
        )
        campusApp.onCreate()
        return await(background.async {
            val terminal = async { coordinator.awaitInitialRestore() }
            try {
                select {
                    reachedRestore.onAwait { it }
                    terminal.onAwait {
                        throw AssertionError("Application 在合成暂停点之前结束恢复：${it::class.simpleName}")
                    }
                }
            } finally {
                terminal.cancel()
            }
        })
    }

    private fun startShare(): ActivityController<InboxShareReceiverActivity> =
        Robolectric.buildActivity(InboxShareReceiverActivity::class.java, notice())
            .create().start().resume().also { share = it }

    private fun recreateShare(
        receiver: ActivityController<InboxShareReceiverActivity>
    ): ActivityController<InboxShareReceiverActivity> {
        val oldActivity = receiver.get()
        val pending = oldActivity.intent
        val state = Bundle()
        receiver.saveInstanceState(state)
        val retained = oldActivity.onRetainNonConfigurationInstance()
        ReflectionHelpers.setField(oldActivity, "mChangingConfigurations", true)
        receiver.close()
        val replacement = Robolectric.buildActivity(InboxShareReceiverActivity::class.java, pending)
        shadowOf(replacement.get()).setLastNonConfigurationInstance(retained)
        // 走实际的 ViewModel 保留与 Activity 生命周期。窗口渲染由单独的截图测试覆盖。
        return replacement.create(state).start().resume().also { share = it }
    }

    private fun notice() = Intent(app, InboxShareReceiverActivity::class.java).apply {
        action = Intent.ACTION_SEND
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, "合成讲座 2026-12-03 14:00 在 A101 举行")
    }

    private fun writeSavedProfile() = runBlocking {
        val registry = Room.databaseBuilder(app, GlobalProfileRegistry::class.java, "campus_profile_registry.db").build()
        try {
            val school = SchoolDirectory.hautProfile()
            registry.profiles().insertProfile(AccountProfileEntity(
                id = savedProfile, accountId = savedAccount, schoolId = school.id.value,
                schoolName = school.displayName, province = school.province, city = school.city,
                campusId = school.primaryCampus?.id?.value, campusName = school.primaryCampus?.name,
                timeZoneId = "Asia/Shanghai", label = "测试留存身份", isLegacy = true,
                databaseName = "haut_campus_assistant.db", preferencesName = "haut_campus_prefs", createdAtEpochMs = 1
            ))
            registry.profiles().saveActive(ActiveProfileEntity(profileId = savedProfile, generation = 7))
        } finally {
            registry.close()
        }
    }

    private fun readySession() = await(background.async {
        (sessions.awaitInitialRestore() as AccountSessionState.Ready).active
    })

    private fun inboxCount(active: ActiveSession): Int =
        await(background.async { active.repository.inboxDatabase.inboxDao().countItems() })

    private fun waitForMessage(receiver: ActivityController<InboxShareReceiverActivity>, expected: String) {
        val type = Class.forName("cn.edu.haut.campus.feature.inbox.InboxShareViewModel").asSubclass(ViewModel::class.java)
        val viewModel = ViewModelProvider(receiver.get())[type]
        val state = ReflectionHelpers.callInstanceMethod<StateFlow<Any>>(viewModel, "getState")
        waitUntil("分享入口产生预期结果") {
            ReflectionHelpers.callInstanceMethod<String>(state.value, "getMessage") == expected
        }
    }

    private fun <T> await(result: Deferred<T>): T {
        waitUntil("异步操作结束") { result.isCompleted }
        return runBlocking { result.await() }
    }

    private fun waitUntil(label: String, predicate: () -> Boolean) {
        repeat(2_000) {
            shadowOf(Looper.getMainLooper()).idle()
            if (predicate()) return
            Thread.sleep(10)
        }
        error("等待超时：$label")
    }

    private companion object {
        val workManagerFactory: Class<*> = Class.forName("androidx.work.impl.WorkManagerImplExtKt")
        const val CANCELED = "身份已切换或数据已清除，本次导入已取消"
        const val NOT_CONFIGURED = "请先打开应用设置身份，再重新分享"
        const val LEGACY_COURSE = "合成历史手动课"
        const val OLD_NOTICE = "合成旧讲座"
        const val LATE_NOTICE = "合成迟到摘要"
        const val NEW_NOTICE = "合成新讲座"
    }
}
