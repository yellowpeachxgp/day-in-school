package cn.edu.haut.campus

import android.os.Looper
import android.view.Choreographer
import android.view.inspector.WindowInspector
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.platform.AndroidUiFrameClock
import androidx.compose.ui.platform.InfiniteAnimationPolicy
import androidx.compose.ui.platform.WindowRecomposerFactory
import androidx.compose.ui.platform.WindowRecomposerPolicy
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.HomeCardLayout
import cn.edu.haut.campus.core.model.HomeCardModule
import cn.edu.haut.campus.core.model.MotionKit
import cn.edu.haut.campus.core.model.MotionSlot
import cn.edu.haut.campus.core.model.NetworkProxyConfig
import cn.edu.haut.campus.core.model.XiaxiaMix
import cn.edu.haut.campus.core.model.XiaxiaSkin
import cn.edu.haut.campus.core.reminder.ReminderCoordinator
import cn.edu.haut.campus.core.reminder.focus.FocusCoordinator
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/** 真实宿主、设置弹窗和档案存储。只隔离启动时的公共目录网络读取。 */
@OptIn(ExperimentalComposeUiApi::class, InternalComposeUiApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [36], qualifiers = "w411dp-h1000dp-xhdpi",
    application = DegreeNavigationTestApplication::class,
    shadows = [OfflineSandboxStartupContent::class, OfflineWidgetRefresh::class]
)
class XiaxiaProfileHostTest {
    private lateinit var sessions: AccountSessionCoordinator
    private lateinit var first: ActiveSession
    private lateinit var otherId: String
    private val original = XiaxiaMix(
        reduced = true, keepPalette = true,
        overrides = mapOf(MotionSlot.SLIDER to "33-slider-range")
    )
    private val changed = original.copy(skin = XiaxiaSkin.INK)
    private val other = XiaxiaMix(XiaxiaSkin.GEOMETRY, MotionKit.LIGHT, reduced = true)
    private val receipt = "已保存当前档案的界面与动效搭配"

    @Before
    fun prepare() {
        sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        local {
            val school = sessions.initialize().school
            val firstId = sessions.createOfflineProfile(school, "搭配甲").id
            otherId = sessions.createOfflineProfile(school, "搭配乙").id
            seed(sessions.switchProfile(otherId), other)
            first = sessions.switchProfile(firstId)
            seed(first, original)
        }
    }

    private suspend fun seed(active: ActiveSession, mix: XiaxiaMix) {
        val services = active.repository.campusServicesRepository
        services.updateNetworkProxyConfig(NetworkProxyConfig(customCloudApiBaseUrl = "https://localhost:1"))
        services.setAutoCheckUpdateEnabled(false)
        services.completeOnboarding()
        services.setXiaxiaMix(mix, sessions.captureXiaxiaMixWriteToken(active))
    }

    @After
    fun finish() {
        try {
            local {
                try {
                    FocusCoordinator.deactivateCurrent()
                } finally {
                    ReminderCoordinator.deactivateCurrent()
                }
            }
        } finally {
            ReflectionHelpers.setStaticField(AccountSessionCoordinator::class.java, "instance", null)
        }
    }

    @Test
    fun sameProfileRepeatedOpenQueuesOnlyOneEditor() = host { _, app ->
        app.settings(original)
        val open = app.tag("xiaxia_open").config[SemanticsActions.OnClick].action!!
        holdingSession {
            val before = enqueued()
            open()
            open()
            app.requireText("正在读取搭配…")
            assertEquals(before + 1, enqueued())
            assertTrue(app.tag("xiaxia_open").config.contains(SemanticsProperties.Disabled))
        }
        app.requireTestTag("xiaxia_apply")
        open()
        app.checkSelection(original)
        assertTrue(app.tag("xiaxia_open").config.contains(SemanticsProperties.Disabled))
        app.clickExact("取消")
        app.checkPage(original)
        assertStored(first.profileId, original)
    }

    @Test fun sameProfileStaleSaveShowsConflictAndReopensLatestMix() = checkSameProfileEditor(reset = false)

    @Test fun sameProfileStaleResetShowsConflictAndReopensLatestMix() = checkSameProfileEditor(reset = true)

    // 强制同时挂载两个实例，仅验证宿主隔离，不推断系统任务栈的可达性。
    @Test
    fun dualHostHomeCannotSeeAnotherHostsEditor() = host { scenarioA, a ->
        val activityA = scenarioA.instance()
        a.settings(original)
        a.open(original)
        ActivityScenario.launch(MainActivity::class.java).use { scenarioB ->
            val activityB = scenarioB.instance()
            val b = ComposeSemanticsHarness.attach(scenarioB)
            assertNotSame(activityA, activityB)
            assertNotSame(activityA.window.decorView, activityB.window.decorView)
            b.requireTestTag(PrimaryBottomTab.TODAY.dockTestTag)
            a.checkSelection(original)
            // 只比对动作对象，绝不执行可能属于另一个窗口的动作。
            assertFalse(
                "乙宿主在首页查到了甲弹窗的同一个取消动作",
                b.hasTestTag("xiaxia_apply") && b.captureClick("取消") === a.captureClick("取消")
            )
            assertFalse(b.hasTestTag("xiaxia_apply"))
            assertFalse(b.hasTestTag("xiaxia_open"))
            assertStored(first.profileId, original)
        }
        a.clickExact("取消")
        a.checkPage(original)
    }

    private fun ActivityScenario<MainActivity>.instance(): MainActivity {
        lateinit var activity: MainActivity
        onActivity { activity = it }
        return activity
    }

    private fun MainActivity.ready(): AccountSessionState.Ready {
        val coordinator = AccountSessionCoordinator.getInstance(applicationContext)
        assertSame(sessions, coordinator)
        val ready = coordinator.states.value as AccountSessionState.Ready
        assertSame(first, ready.active)
        assertSame(first, coordinator.currentSnapshot())
        assertSame(first.repository, ready.active.repository)
        return ready
    }

    @Test
    fun dualHostDraftsAreIndependentAndSecondCanSaveAfterFirstIsDestroyed() = host { scenarioA, a ->
        val activityA = scenarioA.instance()
        val ready = activityA.ready()
        val rootA = activityA.window.decorView
        val geometry = original.copy(skin = XiaxiaSkin.GEOMETRY)
        fun windows() = WindowInspector.getGlobalWindowViews().toSet()

        ActivityScenario.launch(MainActivity::class.java).use { scenarioB ->
            val activityB = scenarioB.instance()
            val rootB = activityB.window.decorView
            val b = ComposeSemanticsHarness.attach(scenarioB)
            b.requireTestTag(PrimaryBottomTab.TODAY.dockTestTag)
            assertNotSame(activityA, activityB)
            assertNotSame(rootA, rootB)
            assertSame(ready, activityB.ready())
            assertSame(ready, activityA.ready())
            a.settings(original)
            assertFalse(b.hasTestTag("xiaxia_open"))
            b.settings(original)
            a.checkPage(original)

            // 用每次开关前后的窗口集合独立核对归属，不依赖窗口枚举顺序。
            val hosts = windows()
            assertTrue(rootA in hosts && rootB in hosts)
            a.open(original)
            val dialogA = (windows() - hosts).single()
            b.checkPage(original)
            b.open(original)
            val dialogB = (windows() - hosts - dialogA).single()
            assertEquals(hosts + dialogA + dialogB, windows())
            assertNotSame(a.captureClick("取消"), b.captureClick("取消"))
            assertNotSame(
                a.tag("xiaxia_apply").config[SemanticsActions.OnClick].action,
                b.tag("xiaxia_apply").config[SemanticsActions.OnClick].action
            )
            a.clickTestTag("xiaxia_skin_INK")
            a.checkSelection(changed)
            b.checkSelection(original)
            b.clickTestTag("xiaxia_skin_GEOMETRY")
            b.checkSelection(geometry)
            a.checkSelection(changed)
            assertStored(first.profileId, original)

            // 后开的弹窗先取消，再次打开须取存储初值，另一边的墨晶草稿仍保留。
            b.clickExact("取消")
            b.checkPage(original)
            a.checkSelection(changed)
            assertEquals(hosts + dialogA, windows())
            b.open(original)
            val reopenedB = (windows() - hosts - dialogA).single()
            b.clickTestTag("xiaxia_skin_GEOMETRY")
            b.checkSelection(geometry)
            a.checkSelection(changed)
            assertSame(ready, activityA.ready())
            assertSame(ready, activityB.ready())

            scenarioA.close()
            b.pump()
            assertEquals(Lifecycle.State.DESTROYED, activityA.lifecycle.currentState)
            assertTrue(a.currentNodes().isEmpty())
            assertEquals(hosts - rootA + reopenedB, windows())
            assertSame(activityB, scenarioB.instance())
            assertSame(ready, activityB.ready())
            b.checkSelection(geometry)
            assertStored(first.profileId, original)
            b.clickTestTag("xiaxia_apply")
            b.requireText(receipt, 10_000)
            b.checkPage(geometry, saved = true)
            assertEquals(hosts - rootA, windows())
            assertStored(first.profileId, geometry)
            b.open(geometry)
            b.clickExact("取消")
            assertStored(first.profileId, geometry)
        }
    }

    @Test fun todayRebindRetryDropsSave() = checkTodayRebind(retryScreen = true, reset = false)
    @Test fun todayRebindRetryDropsReset() = checkTodayRebind(retryScreen = true, reset = true)
    @Test fun todayRebindBetweenFramesDropsSave() = checkTodayRebind(retryScreen = false, reset = false)
    @Test fun todayRebindBetweenFramesDropsReset() = checkTodayRebind(retryScreen = false, reset = true)

    private fun checkTodayRebind(retryScreen: Boolean, reset: Boolean) {
        val services = first.repository.campusServicesRepository
        fun stored() = local { HomeCardLayout(services.preferencesFlow.first()) }
        val defaults = stored()
        val order = defaults.order.reversed()
        local { services.updateHomeCardLayout(order, emptySet(), emptySet()) }
        val initial = stored()
        fun card(index: Int) = checkNotNull(HomeCardModule.fromId(order[index])).title
        fun title(index: Int) = "1. " + card(index)
        sessions.registerLifecycleHook(
            "today_rebind", beforeSwitch = { if (it === first) error("模拟切换登记前失败") }, afterSwitch = {}
        )
        suspend fun failSwitch() {
            val failure = runCatching { sessions.switchProfile(otherId) }.exceptionOrNull()
            assertEquals("模拟切换登记前失败", generateSequence(failure) { it.cause }.lastOrNull()?.message)
            assertTrue(sessions.states.value is AccountSessionState.Failure)
        }
        host { _, app ->
            fun open() {
                app.requireTestTag(PrimaryBottomTab.TODAY.dockTestTag)
                app.scrollToText("常用功能")
                app.requireText("编辑")
                assertTrue(app.clickText("编辑"))
                app.requireText("卡片管理")
                app.requireText(title(0))
            }
            open()
            assertTrue(app.clickText("下移 " + card(0)))
            app.requireText(title(1))
            val old = app.captureClick(if (reset) "恢复默认" else "保存")
            if (retryScreen) {
                local { failSwitch() }
                app.requireText("账号切换未完成")
                app.requireNoText("卡片管理")
                app.clickExact("重试")
                app.requireTestTag(PrimaryBottomTab.TODAY.dockTestTag)
            } else {
                // 受控时序，后台完成恢复，主线程尚未交付切换帧就调用旧语义动作。
                background {
                    failSwitch()
                    sessions.initialize()
                }.get(20, TimeUnit.SECONDS)
            }
            val restored = checkNotNull(sessions.currentSnapshot())
            assertNotSame(first, restored)
            assertSame(first.repository, restored.repository)
            assertEquals(first.profileId, restored.profileId)
            assertEquals(first.generation, restored.generation)
            assertTrue(old())
            app.requireTestTag(PrimaryBottomTab.TODAY.dockTestTag)
            app.requireNoText("卡片管理")
            assertEquals(initial, stored())
            open()
            assertTrue(app.clickText("下移 " + card(0)))
            app.requireText(title(1))
            app.clickExact("保存")
            val expected = initial.copy(order = listOf(order[1], order[0]) + order.drop(2))
            local { services.preferencesFlow.first { HomeCardLayout(it) == expected } }
            app.requireNoText("卡片布局未保存")
            assertTrue(app.clickText("编辑"))
            app.requireText(title(1))
            app.clickExact("恢复默认")
            local { services.preferencesFlow.first { HomeCardLayout(it) == defaults } }
            app.requireNoText("卡片布局未保存")
            assertStored(first.profileId, original)
        }
    }

    // 旧稿走真实应用入口，第二份编辑直接使用协调器。这里不模拟系统创建第二个任务栈。
    private fun checkSameProfileEditor(reset: Boolean) = host { _, app ->
        app.edit()
        if (reset) app.clickExact("恢复原有")
        val fresh = original.copy(skin = XiaxiaSkin.GEOMETRY)
        local {
            val newer = sessions.captureXiaxiaMixWriteToken(first)
            assertEquals(original, newer.saved)
            first.repository.campusServicesRepository.setXiaxiaMix(fresh, newer)
        }
        assertSame(first, sessions.currentSnapshot())
        assertStored(first.profileId, fresh)
        app.checkSelection(if (reset) XiaxiaMix() else changed)
        app.clickTestTag("xiaxia_apply")
        waitFor { !app.hasTestTag("xiaxia_apply") || app.hasText("保存失败") }
        assertStored(first.profileId, fresh)
        app.requireNoText(receipt)
        app.requireNoText("保存失败")
        val expired = "档案已变更，原草稿已失效，请重新打开自由搭配。"
        app.requireText(expired)
        assertEquals(1, app.allTexts().count { it == expired })
        assertFalse(app.tag("xiaxia_open").config.contains(SemanticsProperties.Disabled))
        app.open(fresh)
        app.clickExact("取消")
        app.checkPage(fresh)
        assertStored(first.profileId, fresh)
    }

    @Test
    fun switchWhileEditingDropsDraftAndOldActionsEvenAfterReturning() = host { scenario, app ->
        val stale = app.edit()
        local { sessions.switchProfile(otherId) }
        app.verifyBoth(original, stale)
        scenario.rebind().settings(original)
    }

    @Test
    fun cancelledDraftCannotApplyOrCloseTheNextEditor() = host { _, app ->
        val stale = app.edit()
        app.clickExact("取消")
        app.checkPage(original)
        app.open(original)
        stale.applyClick()
        app.checkSelection(original)
        assertStored(first.profileId, original)
        stale.cancelClick()
        app.checkSelection(original)
        app.clickExact("取消")
        local { sessions.switchProfile(otherId) }
        app.verifyBoth(original)
    }

    @Test
    fun oldCancelCannotHideANewQueuedSave() = host { _, app ->
        val stale = app.edit()
        app.clickExact("取消")
        app.checkPage(original)
        app.open(original)
        app.clickTestTag("xiaxia_skin_INK")
        app.checkSelection(changed)
        holdingSession {
            app.queueSave(enqueued())
            stale.cancelClick()
            assertTrue("排队中的新搭配仍应显示", app.hasTestTag("xiaxia_apply"))
            app.requireText("保存中")
            assertStored(first.profileId, original)
        }
        app.requireText(receipt, 10_000)
        app.checkPage(changed, saved = true)
        local { sessions.switchProfile(otherId) }
        app.verifyBoth(changed, stale)
    }

    @Test
    fun recreationDiscardsUnsavedDraftAndRebindsToCurrentProfile() = host { scenario, app ->
        val stale = app.edit()
        val fresh = scenario.rebind()
        fresh.settings(original)
        fresh.open(original)
        stale()
        fresh.checkSelection(original)
        fresh.clickExact("取消")
        local { sessions.switchProfile(otherId) }
        fresh.verifyBoth(original)
    }

    @Test
    fun confirmedSaveHasOneCurrentReceiptAndSurvivesRecreation() = host { scenario, app ->
        val stale = app.edit()
        app.clickTestTag("xiaxia_apply")
        app.requireText(receipt, 10_000)
        app.checkPage(changed, saved = true)
        val fresh = scenario.rebind()
        fresh.settings(changed)
        local { sessions.switchProfile(otherId) }
        fresh.verifyBoth(changed, stale)
    }

    @Test
    fun switchQueuedBeforeSaveInvalidatesTheOldRequest() = queuedSwitch(saveFirst = false)

    @Test
    fun saveQueuedBeforeSwitchCommitsOnlyToTheOriginalProfile() = queuedSwitch(saveFirst = true)

    private fun queuedSwitch(saveFirst: Boolean) = host { scenario, app ->
        val stale = app.edit()
        val switch = holdingSession {
            val before = enqueued()
            val pending = if (saveFirst) {
                app.queueSave(before)
                queueSwitch(before + 1)
            } else {
                val switching = queueSwitch(before)
                app.queueSave(before + 1)
                switching
            }
            assertFalse(pending.isDone)
            assertSame(first, sessions.currentSnapshot())
            assertStored(first.profileId, original)
            assertEquals(before + 2, enqueued())
            pending
        }
        assertEquals(otherId, await(switch).profileId)
        val expected = if (saveFirst) changed else original
        app.verifyBoth(expected, stale)
        scenario.rebind().settings(expected)
    }

    @Test
    fun recreatingWhileSaveIsQueuedCancelsItBeforeAdmission() = host { scenario, app ->
        val stale = app.edit()
        val fresh = holdingSession {
            app.queueSave(enqueued())
            scenario.rebind()
        }
        fresh.settings(original)
        stale()
        fresh.checkPage(original)
        local { sessions.switchProfile(otherId) }
        fresh.verifyBoth(original)
    }

    // 只读核对项目当前协程库的等待队列。锁由真实 withActiveSession 持有，测试不替换锁，
    // 不修改计数。每个操作单独等到入队序号加一，不能用“保存中”或固定延时推断排队。
    private fun enqueued(): Long {
        val mutex = ReflectionHelpers.getField<Mutex>(sessions, "mutex")
        check(mutex.isLocked)
        return ReflectionHelpers.getField(mutex, "enqIdx\$volatile")
    }

    private fun queueSwitch(before: Long): CompletableFuture<ActiveSession> {
        val switching = background { sessions.switchProfile(otherId) }
        waitFor { enqueued() > before }
        assertEquals(before + 1, enqueued())
        assertFalse(switching.isDone)
        return switching
    }

    private fun ComposeSemanticsHarness.queueSave(before: Long) {
        clickTestTag("xiaxia_apply")
        requireText("保存中")
        assertTrue(tag("xiaxia_apply").config.contains(SemanticsProperties.Disabled))
        assertEquals(before + 1, enqueued())
        requireNoText(receipt)
    }

    private fun <T> holdingSession(block: () -> T): T {
        val entered = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val holder = background {
            checkNotNull(sessions.withActiveSession(first.profileId, first.generation) {
                entered.complete(Unit)
                release.await()
            })
        }
        try {
            waitFor { entered.isCompleted }
            return block()
        } finally {
            release.complete(Unit)
            await(holder)
        }
    }

    private class EditorActions(val applyClick: () -> Boolean, val cancelClick: () -> Boolean) {
        operator fun invoke() {
            applyClick()
            cancelClick()
        }
    }

    private fun ComposeSemanticsHarness.edit(): EditorActions {
        settings(original)
        open(original)
        clickTestTag("xiaxia_skin_INK")
        checkSelection(changed)
        val apply = tag("xiaxia_apply").config[SemanticsActions.OnClick].action!!
        val cancel = captureClick("取消")
        return EditorActions(apply, cancel)
    }

    private fun ComposeSemanticsHarness.verifyBoth(expected: XiaxiaMix, stale: EditorActions? = null) {
        assertStored(otherId, other)
        settings(other)
        open(other)
        stale?.invoke()
        checkSelection(other)
        clickExact("取消")
        checkPage(other)
        assertStored(otherId, other)
        val back = local { sessions.switchProfile(first.profileId) }
        assertNotSame(first, back)
        assertTrue(back.generation > first.generation)
        settings(expected)
        open(expected)
        stale?.invoke()
        checkSelection(expected)
        clickExact("取消")
        checkPage(expected)
        assertStored(first.profileId, expected)
    }

    private fun assertStored(profileId: String, expected: XiaxiaMix) {
        val active = checkNotNull(sessions.currentSnapshot())
        assertEquals(profileId, active.profileId)
        assertEquals(expected, local { active.repository.campusServicesRepository.preferencesFlow.first().xiaxia })
    }

    private fun ComposeSemanticsHarness.settings(mix: XiaxiaMix) {
        val profile = PrimaryBottomTab.PROFILE.dockTestTag
        requireTestTag(profile)
        assertFalse(hasTestTag("xiaxia_apply"))
        if (!hasTestTag("settings_root_settings_button")) clickTestTag(profile)
        requireTestTag("settings_root_settings_button")
        requireText(if (mix == other) "搭配乙" else "搭配甲")
        clickTestTag("settings_root_settings_button")
        requireTestTag("xiaxia_open")
        checkPage(mix)
        assertStored(if (mix == other) otherId else first.profileId, mix)
    }

    private fun ComposeSemanticsHarness.checkPage(mix: XiaxiaMix, saved: Boolean = false) {
        val summary = listOfNotNull(
            mix.skin.title, mix.kit.title, "单独搭配 1 项".takeIf { mix.overrides.isNotEmpty() }, "减少动态效果"
        ).joinToString(" · ")
        requireText(summary, 10_000)
        val texts = allTexts()
        assertEquals(1, texts.count { it == summary })
        assertEquals(if (saved) 1 else 0, texts.count { it == receipt })
        assertFalse(hasTestTag("xiaxia_apply"))
        assertFalse(tag("xiaxia_open").config.contains(SemanticsProperties.Disabled))
        noError()
    }

    private fun ComposeSemanticsHarness.noError() {
        val texts = allTexts()
        for (message in listOf("原草稿已失效", "保存失败，搭配仍保留", "档案暂不可用", "档案偏好读取失败")) {
            assertFalse(message, texts.any { it.contains(message) })
        }
    }

    private fun ComposeSemanticsHarness.open(mix: XiaxiaMix) {
        clickTestTag("xiaxia_open")
        requireTestTag("xiaxia_apply")
        checkSelection(mix)
    }

    private fun ComposeSemanticsHarness.checkSelection(mix: XiaxiaMix) {
        val skin = "xiaxia_skin_${mix.skin.name}"
        requireTestTag(skin)
        assertEquals(true, tag(skin).config.getOrNull(SemanticsProperties.Selected))
        assertFalse(tag("xiaxia_apply").config.contains(SemanticsProperties.Disabled))
        requireNoText(receipt)
        noError()
    }

    private fun ComposeSemanticsHarness.tag(name: String) =
        nodes().single { it.config.getOrNull(SemanticsProperties.TestTag) == name }

    private fun ActivityScenario<MainActivity>.rebind(): ComposeSemanticsHarness {
        lateinit var previous: MainActivity
        onActivity { previous = it }
        recreate()
        onActivity { assertNotSame(previous, it) }
        return ComposeSemanticsHarness.attach(this)
    }

    private fun host(block: (ActivityScenario<MainActivity>, ComposeSemanticsHarness) -> Unit) {
        val policy = object : InfiniteAnimationPolicy {
            override suspend fun <R> onInfiniteOperation(block: suspend () -> R): R = awaitCancellation()
        }
        val factory = WindowRecomposerFactory { view ->
            view.createLifecycleAwareWindowRecomposer(
                Dispatchers.Main + AndroidUiFrameClock(Choreographer.getInstance()) + policy
            )
        }
        WindowRecomposerPolicy.withFactory(factory) {
            ActivityScenario.launch(MainActivity::class.java).use { scenario ->
                block(scenario, ComposeSemanticsHarness.attach(scenario))
            }
        }
        shadowOf(Looper.getMainLooper()).idle()
    }

    private fun waitFor(ready: () -> Boolean) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(21)
        while (!ready() && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        check(ready()) { "等待档案操作超时" }
    }

    private fun <T> background(block: suspend () -> T): CompletableFuture<T> =
        CompletableFuture.supplyAsync { runBlocking { withTimeout(20_000) { block() } } }

    private fun <T> await(worker: CompletableFuture<T>): T {
        waitFor { worker.isDone }
        return worker.get(100, TimeUnit.MILLISECONDS)
    }

    private fun <T> local(block: suspend () -> T): T = await(background(block))
}
