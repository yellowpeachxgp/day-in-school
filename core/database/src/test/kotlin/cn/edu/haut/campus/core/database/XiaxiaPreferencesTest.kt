package cn.edu.haut.campus.core.database

import android.os.Looper
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import cn.edu.haut.campus.core.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class XiaxiaPreferencesTest {
    // 合成档案使用独立会话锁，切档往返另走真实协调器。
    private val sessionMutex = Mutex()

    private suspend fun RepairTestFixture.freeze(session: ActiveSession): XiaxiaMixWriteToken =
        repository.campusServicesRepository.captureXiaxiaMixWriteToken(session, sessionMutex) {
            session.takeIf { repository.isSessionActive && repository.sessionGeneration == it.generation }
        }

    // 仅匹配本用例的拒绝原因，保留其它异常的原始堆栈。
    private val wrongOwner = "账号已切换，请重新打开自由搭配"
    private val sessionChanged = "账号会话已变更，请重新打开自由搭配"
    private val wipeUnavailable = "档案正在清除，请稍后重试"
    private val wipeRejected = "档案已清除或暂不可用，请重新打开自由搭配"

    private suspend fun assertRejected(expected: String, block: suspend () -> Unit) {
        try {
            block()
            fail("应拒绝请求，预期提示为「$expected」")
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (rejected: IllegalStateException) {
            if (rejected.message != expected) throw rejected
        }
    }

    @Test fun normalNewRequestSucceedsWithCurrentFrozenToken() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val fixture = RepairTestFixture.create(context, "prof_mix_normal_write")
        try {
            val services = fixture.repository.campusServicesRepository
            val mix = XiaxiaMix(XiaxiaSkin.INK, MotionKit.LIGHT)
            val token = fixture.freeze(fixture.initialSession)
            services.setXiaxiaMix(mix, token)
            assertEquals(mix, services.preferencesFlow.first().xiaxia)
        } finally {
            fixture.close()
        }
    }

    @Test fun sameProfileOlderSaveCannotReplaceNewerMix() = checkSameProfileConflict(reset = false)

    @Test fun sameProfileOlderResetCannotDeleteNewerMix() = checkSameProfileConflict(reset = true)

    private fun checkSameProfileConflict(reset: Boolean) = runBlocking {
        val fixture = RepairTestFixture.create(RuntimeEnvironment.getApplication(), "prof_mix_conflict_$reset")
        try {
            fixture.awaitInitialCleanup()
            val session = fixture.initialSession
            val services = fixture.repository.campusServicesRepository
            val initial = XiaxiaMix(XiaxiaSkin.INK, MotionKit.LIGHT)
            services.setXiaxiaMix(initial, fixture.freeze(session))
            val older = fixture.freeze(session)
            val newer = fixture.freeze(session)
            assertNotSame(older, newer)
            assertSame(older.session, newer.session)
            assertEquals(older.wipeGeneration, newer.wipeGeneration)
            assertEquals(initial, older.saved)
            assertEquals(initial, newer.saved)
            // 只改一个分类。原外观与套系仍相同，也不能用旧草稿覆盖新选择。
            val fresh = initial.copy(overrides = mapOf(MotionSlot.NAV to "37-nav-flip"))
            services.setXiaxiaMix(fresh, newer)
            assertEquals(fresh.encode(), fixture.reopenRawMix())
            val draft = if (reset) XiaxiaMix() else initial.copy(skin = XiaxiaSkin.Y2K)
            val expired = try {
                services.setXiaxiaMix(draft, older)
                false
            } catch (_: XiaxiaEditExpiredException) {
                true
            }
            assertEquals("旧编辑不能改写持久化搭配", fresh.encode(), fixture.reopenRawMix())
            assertTrue("拒绝旧编辑须通知弹窗重新打开", expired)
            val reopened = fixture.freeze(session)
            assertEquals(fresh, reopened.saved)
            services.setXiaxiaMix(draft, reopened)
            assertEquals(if (reset) null else draft.encode(), fixture.reopenRawMix())
        } finally {
            fixture.close()
        }
    }

    @Test fun sameProfileTransientFailureAndUnrelatedChangeAllowRetry() = runBlocking {
        val target = XiaxiaMix(XiaxiaSkin.INK, MotionKit.LIGHT)
        var failOnce = true
        val fixture = RepairTestFixture.create(
            RuntimeEnvironment.getApplication(), "prof_mix_retry",
            decoratePreferences = { persisted ->
                object : DataStore<Preferences> by persisted {
                    override suspend fun updateData(transform: suspend (Preferences) -> Preferences) =
                        persisted.updateData { before ->
                            val after = transform(before)
                            if (failOnce && after[CampusRepositoryPrefKeys.XIAXIA_MIX] == target.encode()) {
                                failOnce = false
                                throw IOException("模拟搭配落盘失败")
                            }
                            after
                        }
                }
            }
        )
        try {
            fixture.awaitInitialCleanup()
            val services = fixture.repository.campusServicesRepository
            val token = fixture.freeze(fixture.initialSession)
            try {
                services.setXiaxiaMix(target, token)
                fail("首次写入应失败")
            } catch (failure: IOException) {
                assertEquals("模拟搭配落盘失败", failure.message)
            }
            assertEquals(XiaxiaMix(), services.preferencesFlow.first().xiaxia)
            services.setUiDesignStyle("CREAM_PASTEL")
            services.setXiaxiaMix(target, token)
            assertEquals(target.encode(), fixture.reopenRawMix())
            assertEquals("CREAM_PASTEL", services.preferencesFlow.first().uiDesignStyle)
        } finally {
            fixture.close()
        }
    }

    @Test fun delayedOldResetAfterWipeCannotDeleteFreshMix() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val fixture = RepairTestFixture.create(context, "prof_mix_delayed_reset")
        val oldMix = XiaxiaMix(XiaxiaSkin.INK, MotionKit.LIGHT, mapOf(MotionSlot.NAV to "37-nav-flip"))
        val freshMix = XiaxiaMix(XiaxiaSkin.Y2K, MotionKit.SPRING, mapOf(MotionSlot.BUTTON to "14-wire-impact"))
        try {
            fixture.awaitInitialCleanup()
            val services = fixture.repository.campusServicesRepository
            val wiper = fixture.repository.profileDataWiper
            withTimeout(30_000L) {
                // 前后都已成功清除，档案和会话实例也相同，只能由擦除世代识别迟到请求。
                wiper.wipeAllPersonalData()
                val before = wiper.wipeState.value
                assertEquals(ProfileDataWipePhase.SUCCEEDED, before.phase)
                services.setXiaxiaMix(oldMix, fixture.freeze(fixture.initialSession))
                val oldToken = fixture.freeze(fixture.initialSession)
                assertEquals(oldMix, oldToken.saved)
                val releaseOldRequest = CompletableDeferred<Unit>()
                val delayed = async(start = CoroutineStart.UNDISPATCHED) {
                    releaseOldRequest.await()
                    assertRejected(wipeRejected) { services.setXiaxiaMix(XiaxiaMix(), oldToken) }
                    assertEquals(freshMix, services.preferencesFlow.first().xiaxia)
                    assertRejected(wipeRejected) { services.setXiaxiaMix(oldMix, oldToken) }
                }
                wiper.wipeAllPersonalData()
                assertEquals(before.copy(generation = before.generation + 1L), wiper.wipeState.value)
                val freshToken = fixture.freeze(fixture.initialSession)
                assertEquals(XiaxiaMix(), freshToken.saved)
                assertSame(oldToken.session, freshToken.session)
                services.setXiaxiaMix(freshMix, freshToken)
                assertEquals(freshMix, fixture.freeze(fixture.initialSession).saved)
                releaseOldRequest.complete(Unit)
                delayed.await()
                assertEquals(freshMix, services.preferencesFlow.first().xiaxia)
            }
        } finally {
            fixture.close()
        }
    }

    @Test fun wipeStatesRejectFrozenWriteToken() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val fixture = RepairTestFixture.create(context, "prof_mix_wipe_states")
        val release = CompletableDeferred<Unit>()
        try {
            val services = fixture.repository.campusServicesRepository
            val token = fixture.freeze(fixture.initialSession)
            val entered = CompletableDeferred<Unit>()
            fixture.repository.profileDataWiper.registerBeforeWipeHook("xiaxia_wiping_state") {
                entered.complete(Unit)
                release.await()
            }
            val wiping = async { fixture.repository.profileDataWiper.wipeAllPersonalData() }
            withTimeout(10_000L) { entered.await() }
            assertEquals(ProfileDataWipePhase.WIPING, fixture.repository.profileDataWiper.wipeState.value.phase)
            assertRejected(wipeUnavailable) { fixture.freeze(fixture.initialSession) }
            assertRejected(wipeRejected) { services.setXiaxiaMix(XiaxiaMix(XiaxiaSkin.INK), token) }
            release.complete(Unit)
            wiping.await()

            val failedFixture = RepairTestFixture.create(context, "prof_mix_failed_state")
            try {
                val failedServices = failedFixture.repository.campusServicesRepository
                val failedToken = failedFixture.freeze(failedFixture.initialSession)
                failedFixture.repository.profileDataWiper.registerBeforeWipeHook("xiaxia_failed_state") {
                    error("确定性失败注入")
                }
                assertTrue(runCatching { failedFixture.repository.profileDataWiper.wipeAllPersonalData() }.isFailure)
                assertEquals(ProfileDataWipePhase.FAILED, failedFixture.repository.profileDataWiper.wipeState.value.phase)
                assertRejected(wipeUnavailable) { failedFixture.freeze(failedFixture.initialSession) }
                assertRejected(wipeRejected) {
                    failedServices.setXiaxiaMix(XiaxiaMix(XiaxiaSkin.INK), failedToken)
                }
            } finally {
                failedFixture.close()
            }

            val cancelledFixture = RepairTestFixture.create(context, "prof_mix_cancelled_state")
            val cancelRelease = CompletableDeferred<Unit>()
            try {
                val cancelledServices = cancelledFixture.repository.campusServicesRepository
                val cancelledToken = cancelledFixture.freeze(cancelledFixture.initialSession)
                val cancelEntered = CompletableDeferred<Unit>()
                cancelledFixture.repository.profileDataWiper.registerBeforeWipeHook("xiaxia_cancelled_state") {
                    cancelEntered.complete(Unit)
                    cancelRelease.await()
                }
                val cancelled = launch { cancelledFixture.repository.profileDataWiper.wipeAllPersonalData() }
                withTimeout(10_000L) { cancelEntered.await() }
                cancelled.cancelAndJoin()
                assertEquals(ProfileDataWipePhase.CANCELLED, cancelledFixture.repository.profileDataWiper.wipeState.value.phase)
                assertRejected(wipeUnavailable) { cancelledFixture.freeze(cancelledFixture.initialSession) }
                assertRejected(wipeRejected) {
                    cancelledServices.setXiaxiaMix(XiaxiaMix(XiaxiaSkin.INK), cancelledToken)
                }
            } finally {
                cancelRelease.complete(Unit)
                cancelledFixture.close()
            }
        } finally {
            release.complete(Unit)
            fixture.close()
        }
    }

    @Test fun sameGenerationRebuiltActiveSessionRejectsOldWriteHandle() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val fixture = RepairTestFixture.create(context, "prof_mix_rebuilt_session")
        val services = fixture.repository.campusServicesRepository
        val saved = XiaxiaMix(XiaxiaSkin.INK, MotionKit.LIGHT)
        val replacement = XiaxiaMix(XiaxiaSkin.Y2K, MotionKit.SPRING)
        try {
            val first = fixture.initialSession
            val oldToken = fixture.freeze(first)
            services.setXiaxiaMix(saved, oldToken)
            val rebuilt = first.copy()
            assertEquals(first, rebuilt)
            assertNotSame(first, rebuilt)
            sessionMutex.withLock { fixture.repository.bindActiveSession(rebuilt) }

            assertRejected(wrongOwner) { fixture.freeze(first) }
            assertRejected(wrongOwner) { services.setXiaxiaMix(replacement, oldToken) }
            assertEquals(saved, services.preferencesFlow.first().xiaxia)
            services.setXiaxiaMix(replacement, fixture.freeze(rebuilt))
            assertEquals(replacement, services.preferencesFlow.first().xiaxia)
        } finally {
            fixture.close()
        }
    }

    @Test fun xiaxiaWriteRejectsInactiveSession() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val fixture = RepairTestFixture.create(context, "prof_mix_inactive")
        try {
            val services = fixture.repository.campusServicesRepository
            val token = fixture.freeze(fixture.initialSession)
            fixture.repository.deactivateSession()
            assertRejected(wrongOwner) { fixture.freeze(fixture.initialSession) }
            assertRejected(sessionChanged) { services.setXiaxiaMix(XiaxiaMix(XiaxiaSkin.INK), token) }
            // 只有数字世代而没有活动会话实例时同样不能授权。
            fixture.repository.activateSession(fixture.initialSession.generation)
            assertRejected(wrongOwner) { fixture.freeze(fixture.initialSession) }
            assertRejected(wrongOwner) {
                services.setXiaxiaMix(XiaxiaMix(XiaxiaSkin.INK), token)
            }
        } finally {
            fixture.close()
        }
    }

    @Test
    @Config(sdk = [36])
    fun returningToCachedProfileRejectsOldEntryAndAcceptsNewEntry() = runBlocking {
        val sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        val work = async(Dispatchers.IO) {
            val first = sessions.initialize()
            val otherProfile = sessions.createOfflineProfile(first.school, "搭配隔离测试")
            val services = first.repository.campusServicesRepository
            val oldToken = sessions.captureXiaxiaMixWriteToken(first)
            // 真实协调器持有切档锁期间，令牌的临界区必须排队，不能自行新建锁。
            val probe = sessions.withActiveSession(first.profileId, first.generation) {
                val queued = async(start = CoroutineStart.UNDISPATCHED) {
                    oldToken.withActiveSession { assertSame(first, sessions.currentSnapshot()) }
                }
                assertFalse(queued.isCompleted)
                queued
            }
            checkNotNull(probe).await()
            val saved = XiaxiaMix(XiaxiaSkin.INK)
            val replacement = XiaxiaMix(XiaxiaSkin.Y2K)
            services.setXiaxiaMix(saved, oldToken)
            val other = sessions.switchProfile(otherProfile.id)
            try {
                val otherServices = other.repository.campusServicesRepository
                assertRejected(wrongOwner) { sessions.captureXiaxiaMixWriteToken(first) }
                assertRejected(sessionChanged) { services.setXiaxiaMix(replacement, oldToken) }
                assertRejected(sessionChanged) { otherServices.setXiaxiaMix(replacement, oldToken) }
                assertEquals(XiaxiaMix(), otherServices.preferencesFlow.first().xiaxia)
                otherServices.setXiaxiaMix(replacement, sessions.captureXiaxiaMixWriteToken(other))
            } finally {
                sessions.switchProfile(first.profileId)
            }
            val back = checkNotNull(sessions.currentSnapshot())
            assertSame(first.repository, back.repository)
            assertNotSame(first, back)
            assertNotEquals(first.generation, back.generation)
            assertRejected(wrongOwner) { sessions.captureXiaxiaMixWriteToken(first) }
            assertRejected(sessionChanged) { services.setXiaxiaMix(XiaxiaMix(), oldToken) }
            assertEquals(saved, services.preferencesFlow.first().xiaxia)
            services.setXiaxiaMix(replacement, sessions.captureXiaxiaMixWriteToken(back))
            assertEquals(replacement, services.preferencesFlow.first().xiaxia)
        }
        // 仅为切档清理网页会话推进主循环。断言顺序由 switchProfile 返回值确定。
        withTimeout(30_000L) {
            while (!work.isCompleted) {
                shadowOf(Looper.getMainLooper()).idle()
                delay(1L)
            }
            work.await()
        }
    }

    @Test fun queuedOpenReadsAfterWipeAndRechecksRevocation() = runBlocking {
        val fixture = RepairTestFixture.create(RuntimeEnvironment.getApplication(), "prof_mix_queued_open")
        try {
            fixture.awaitInitialCleanup()
            val session = fixture.initialSession
            val services = fixture.repository.campusServicesRepository
            val wiper = fixture.repository.profileDataWiper
            services.setXiaxiaMix(XiaxiaMix(XiaxiaSkin.INK), fixture.freeze(session))
            withTimeout(30_000L) {
                val read = sessionMutex.withLock {
                    val queued = async(start = CoroutineStart.UNDISPATCHED) { fixture.freeze(session) }
                    assertFalse(queued.isCompleted)
                    wiper.wipeAllPersonalData()
                    queued
                }
                val snapshot = read.await()
                assertEquals(wiper.wipeState.value.generation, snapshot.wipeGeneration)
                assertEquals(XiaxiaMix(), snapshot.saved)
                val revoked = sessionMutex.withLock {
                    val queued = async(start = CoroutineStart.UNDISPATCHED) {
                        assertRejected(wrongOwner) { fixture.freeze(session) }
                    }
                    assertFalse(queued.isCompleted)
                    fixture.repository.deactivateSession()
                    queued
                }
                revoked.await()
            }
        } finally {
            fixture.close()
        }
    }

    @Test fun revocationBeforeLockAcquisitionRejectsQueuedWrite() = runBlocking {
        val fixture = RepairTestFixture.create(RuntimeEnvironment.getApplication(), "prof_mix_queued")
        try {
            val services = fixture.repository.campusServicesRepository
            val token = fixture.freeze(fixture.initialSession)
            val queued = sessionMutex.withLock {
                val pending = async(start = CoroutineStart.UNDISPATCHED) {
                    assertRejected(sessionChanged) { services.setXiaxiaMix(XiaxiaMix(XiaxiaSkin.INK), token) }
                }
                assertFalse(pending.isCompleted)
                fixture.repository.deactivateSession()
                pending
            }
            queued.await()
            assertNull(fixture.dataStore.data.first()[CampusRepositoryPrefKeys.XIAXIA_MIX])
        } finally {
            fixture.close()
        }
    }

    @Test fun revocationWaitsUntilEditReturnsEvenWhenCallerCancels() = runBlocking {
        val transformed = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val committed = CompletableDeferred<Unit>()
        val key = CampusRepositoryPrefKeys.XIAXIA_MIX
        val mix = XiaxiaMix(XiaxiaSkin.INK)
        val fixture = RepairTestFixture.create(
            RuntimeEnvironment.getApplication(), "prof_mix_committing",
            decoratePreferences = { persisted ->
                object : DataStore<Preferences> by persisted {
                    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                        var savingMix = false
                        val result = persisted.updateData { before ->
                            val after = transform(before)
                            if (before[key] != after[key] && after[key] == mix.encode()) {
                                // 已执行 edit 的最后一行，真实 DataStore 尚未接收转换结果。
                                savingMix = true
                                transformed.complete(Unit)
                                release.await()
                            }
                            after
                        }
                        if (savingMix) committed.complete(Unit)
                        return result
                    }
                }
            }
        )
        try {
            fixture.awaitInitialCleanup()
            val services = fixture.repository.campusServicesRepository
            val token = fixture.freeze(fixture.initialSession)
            var reportedSuccess = false
            withTimeout(30_000L) {
                val saving = launch {
                    services.setXiaxiaMix(mix, token)
                    reportedSuccess = true
                }
                val revoke = try {
                    transformed.await()
                    val pending = async(start = CoroutineStart.UNDISPATCHED) {
                        sessionMutex.withLock {
                            assertTrue("撤销必须排在实际写入返回之后", committed.isCompleted)
                            fixture.repository.deactivateSession()
                        }
                    }
                    assertFalse(pending.isCompleted)
                    saving.cancel()
                    yield()
                    assertTrue(fixture.repository.isSessionActive)
                    assertFalse(pending.isCompleted)
                    pending
                } finally {
                    release.complete(Unit)
                }
                saving.join()
                revoke.await()
                assertTrue(saving.isCancelled)
            }
            assertFalse(reportedSuccess)
            assertFalse(fixture.repository.isSessionActive)
            assertEquals(mix.encode(), fixture.dataStore.data.first()[key])
            assertRejected(sessionChanged) { services.setXiaxiaMix(XiaxiaMix(), token) }
        } finally {
            fixture.close()
        }
    }

    @Test fun wipeWaitsForEditReturnThenInvalidatesTheEntryToken() = runBlocking {
        val stored = CompletableDeferred<Unit>()
        val allowReturn = CompletableDeferred<Unit>()
        val key = CampusRepositoryPrefKeys.XIAXIA_MIX
        val mix = XiaxiaMix(XiaxiaSkin.INK)
        val fixture = RepairTestFixture.create(
            RuntimeEnvironment.getApplication(), "prof_mix_wipe_after_commit",
            decoratePreferences = { persisted ->
                object : DataStore<Preferences> by persisted {
                    override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                        val result = persisted.updateData(transform)
                        // 底层写队列已放行，外层 edit 尚未返回。只拦住首次搭配写入。
                        if (result[key] == mix.encode() && stored.complete(Unit)) allowReturn.await()
                        return result
                    }
                }
            }
        )
        try {
            fixture.awaitInitialCleanup()
            val services = fixture.repository.campusServicesRepository
            val wiper = fixture.repository.profileDataWiper
            val start = wiper.wipeState.value
            val entry = fixture.freeze(fixture.initialSession)
            withTimeout(30_000L) {
                val save = async { services.setXiaxiaMix(mix, entry) }
                val wipe = try {
                    stored.await()
                    assertEquals(mix.encode(), fixture.dataStore.data.first()[key])
                    assertFalse(save.isCompleted)
                    val pending = async(start = CoroutineStart.UNDISPATCHED) { wiper.wipeAllPersonalData() }
                    assertEquals("编辑返回前不可推进擦除世代", start, wiper.wipeState.value)
                    assertFalse(pending.isCompleted)
                    pending
                } finally {
                    // 即使断言失败，也释放不可取消的本地编辑，再由外层作用域收拢子任务。
                    allowReturn.complete(Unit)
                }
                save.await()
                wipe.await()
            }
            assertEquals(start.generation + 1L, wiper.wipeState.value.generation)
            assertEquals(ProfileDataWipePhase.SUCCEEDED, wiper.wipeState.value.phase)
            assertNull(fixture.dataStore.data.first()[key])
            assertRejected(wipeRejected) { services.setXiaxiaMix(mix, entry) }
            assertNull(fixture.dataStore.data.first()[key])
            val fresh = XiaxiaMix(XiaxiaSkin.Y2K)
            services.setXiaxiaMix(fresh, fixture.freeze(fixture.initialSession))
            assertEquals(fresh, services.preferencesFlow.first().xiaxia)
        } finally {
            fixture.close()
        }
    }

    // 从文件副本读取原始键，避免内存缓存或解码过滤掩盖实际写入。
    private suspend fun RepairTestFixture.reopenRawMix(): String? {
        val copy = File.createTempFile("cis_mix_", ".preferences_pb")
        val job = SupervisorJob()
        try {
            copyPreferencesForRestart(copy)
            val reopened = PreferenceDataStoreFactory.create(scope = CoroutineScope(job + Dispatchers.IO)) { copy }
            return reopened.data.first()[CampusRepositoryPrefKeys.XIAXIA_MIX]
        } finally {
            job.cancelAndJoin()
            copy.delete()
        }
    }

    @Test fun mixedOverridesPersistOnlyValidSelections() = runBlocking {
        val fixture = RepairTestFixture.create(RuntimeEnvironment.getApplication(), "prof_mix_filtered")
        try {
            val services = fixture.repository.campusServicesRepository
            val mix = XiaxiaMix(overrides = mapOf(
                MotionSlot.CARD to "37-nav-flip",
                MotionSlot.INPUT to "未知",
                MotionSlot.NAV to "37-nav-flip",
                MotionSlot.BUTTON to XiaxiaMix.ORIGINAL
            ))
            services.setXiaxiaMix(mix, fixture.freeze(fixture.initialSession))
            assertEquals("1;BASE;ORIGINAL;0;0;BUTTON=original;NAV=37-nav-flip", fixture.reopenRawMix())
        } finally {
            fixture.close()
        }
    }

    @Test fun invalidOverridesCannotPreventRemovalOfDefaultMix() = runBlocking {
        val fixture = RepairTestFixture.create(RuntimeEnvironment.getApplication(), "prof_mix_filtered_reset")
        try {
            val services = fixture.repository.campusServicesRepository
            val original = XiaxiaMix(overrides = mapOf(MotionSlot.BUTTON to XiaxiaMix.ORIGINAL))
            services.setXiaxiaMix(original, fixture.freeze(fixture.initialSession))
            assertEquals("1;BASE;ORIGINAL;0;0;BUTTON=original", fixture.reopenRawMix())
            val invalid = XiaxiaMix(overrides = mapOf(MotionSlot.BUTTON to "37-nav-flip", MotionSlot.NAV to "未知"))
            services.setXiaxiaMix(invalid, fixture.freeze(fixture.initialSession))
            assertNull(fixture.reopenRawMix())
            assertEquals(XiaxiaMix(), services.preferencesFlow.first().xiaxia)
        } finally {
            fixture.close()
        }
    }

    @Test fun profileStorageReopensWithoutMixingLegacySettings() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val first = RepairTestFixture.create(context, "prof_mix_first")
        val second = RepairTestFixture.create(context, "prof_mix_other")
        val source = first.repository.campusServicesRepository
        val other = second.repository.campusServicesRepository
        try {
            val mix = XiaxiaMix(XiaxiaSkin.INK, MotionKit.LIGHT, mapOf(MotionSlot.NAV to "37-nav-flip"), true)
            assertEquals(XiaxiaMix(), source.preferencesFlow.first().xiaxia)
            source.setUiDesignStyle("CREAM_PASTEL")
            source.setXiaxiaMix(mix, first.freeze(first.initialSession))
            assertEquals("CREAM_PASTEL", source.preferencesFlow.first().uiDesignStyle)
            source.applyCuratedThemePreset("FRESH_BREEZE", "MINT_BREEZE")
            assertEquals(mix, source.preferencesFlow.first().xiaxia)
            assertEquals(XiaxiaMix(), other.preferencesFlow.first().xiaxia)
            assertEquals(mix, XiaxiaMix.decode(first.reopenRawMix()))
            other.setXiaxiaMix(mix, second.freeze(second.initialSession))
            first.repository.profileDataWiper.wipeAllPersonalData()
            assertEquals(XiaxiaMix(), source.preferencesFlow.first().xiaxia)
            assertEquals(mix, other.preferencesFlow.first().xiaxia)
            other.setXiaxiaMix(XiaxiaMix(), second.freeze(second.initialSession))
            assertNull(second.dataStore.data.first()[CampusRepositoryPrefKeys.XIAXIA_MIX])
        } finally {
            first.close()
            second.close()
        }
    }
}
