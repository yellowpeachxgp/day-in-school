package cn.edu.haut.campus

import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import cn.edu.haut.campus.core.campusservices.MobileAuthTransactionStart
import cn.edu.haut.campus.core.campusservices.PkcePair
import cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.model.NetworkProxyConfig
import cn.edu.haut.campus.core.reminder.ReminderCoordinator
import cn.edu.haut.campus.core.reminder.focus.FocusCoordinator
import cn.edu.haut.campus.feature.settings.cloud.ui.CloudBrowserLogin
import cn.edu.haut.campus.feature.settings.cloud.ui.CloudBrowserLoginTransport
import cn.edu.haut.campus.feature.settings.cloud.ui.OwnedBrowserLogin
import java.time.Duration
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

/** 真实 Activity 入口与真实 Profile 库。交换服务只接受本用例提供的合成事务。 */
@OptIn(ExperimentalComposeUiApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [36],
    application = CloudCallbackTestApplication::class,
    qualifiers = "w393dp-h851dp-xhdpi",
    instrumentedPackages = ["cn.edu.haut.campus.feature.settings.cloud"]
)
class CloudBrowserCallbackActivityTest {
    private val sessions get() = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())

    @After
    fun closeFixture() = sessionTask {
        FocusCoordinator.deactivateCurrent()
        ReminderCoordinator.deactivateCurrent()
    }

    @Test
    fun cancelledBrowserCallbackCannotOpenCloudPageOrBindAccount() {
        val owner = prepareActive()
        val browser = browserLogin(owner, "cancelled")
        withActivity {
            requireText(it.get(), "学业")
            it.newIntent(browser.intent())
            assertTrue(CloudBrowserLogin.discard(browser.login))
            requireNoCloudPage(it.get())
        }
        withActivity(browser.intent()) {
            requireText(it.get(), "学业")
            requireNoCloudPage(it.get())
        }
        assertEquals(0, browser.transport.exchanges.get())
        assertNull(sessionTask { owner.repository.cloudIdentityRepository.snapshotCloudIdentitySession() })
    }

    @Test
    fun previousProfileCallbackCannotNavigateAfterSwitchOrReturningToSameProfile() {
        val first = prepareActive()
        val browser = browserLogin(first, "profile")
        val second = sessionTask {
            val profile = sessions.createOfflineProfile(first.school, "合成回调档案乙")
            sessions.switchProfile(profile.id).also { prepare(it) }
        }
        try {
            withActivity {
                requireText(it.get(), "学业")
                it.newIntent(browser.intent())
                requireNoCloudPage(it.get())
                assertNull(sessionTask { second.repository.cloudIdentityRepository.snapshotCloudIdentitySession() })

                val returned = sessionTask { sessions.switchProfile(first.profileId) }
                assertTrue(returned.generation > first.generation)
                requireText(it.get(), "学业")
                it.newIntent(browser.intent())
                requireNoCloudPage(it.get())
                assertNull(sessionTask { returned.repository.cloudIdentityRepository.snapshotCloudIdentitySession() })
            }
            assertEquals(0, browser.transport.exchanges.get())
        } finally {
            CloudBrowserLogin.discard(browser.login)
        }
    }

    @Test
    fun previousCloudGenerationCallbackCannotNavigateOrOverwriteCurrentBinding() {
        val owner = prepareActive()
        val browser = browserLogin(owner, "cloud-generation")
        try {
            sessionTask {
                owner.repository.cloudIdentityRepository.saveVerifiedXpeachCloudAccount(profile("current"))
            }
            withActivity {
                requireText(it.get(), "学业")
                it.newIntent(browser.intent())
                requireNoCloudPage(it.get())
            }
            val actual = sessionTask { owner.repository.cloudIdentityRepository.snapshotCloudIdentitySession() }
            assertEquals(profile("current").cloudUserId, actual?.cloudUserId)
            assertEquals(0, browser.transport.exchanges.get())
        } finally {
            CloudBrowserLogin.discard(browser.login)
        }
    }

    @Test
    fun currentWarmCallbackOpensCloudPageAndExchangesOnce() {
        val owner = prepareActive()
        val superseded = browserLogin(owner, "superseded")
        val browser = browserLogin(owner, "warm")
        try {
            withActivity {
                requireText(it.get(), "学业")
                it.newIntent(browser.intent())
                it.newIntent(superseded.intent())
                requireText(it.get(), browser.transport.profile.displayName)
                it.get().onBackPressedDispatcher.onBackPressed()
                awaitCloudPageClosed(it.get())
                it.newIntent(browser.intent())
                requireNoCloudPage(it.get())
            }
            assertBound(owner, browser)
            assertEquals(0, superseded.transport.exchanges.get())
        } finally {
            CloudBrowserLogin.discard(browser.login)
        }
    }

    @Test
    fun currentColdActivityCallbackSurvivesDeferredNavigation() {
        val owner = prepareActive()
        val browser = browserLogin(owner, "cold")
        try {
            withActivity(browser.intent()) {
                requireText(it.get(), "云账号与扩展")
                requireText(it.get(), browser.transport.profile.displayName)
            }
            assertBound(owner, browser)
        } finally {
            CloudBrowserLogin.discard(browser.login)
        }
    }

    private fun prepareActive(): ActiveSession = sessionTask { sessions.initialize().also { prepare(it) } }

    private suspend fun prepare(active: ActiveSession) {
        active.repository.campusServicesRepository.updateNetworkProxyConfig(
            NetworkProxyConfig(customCloudApiBaseUrl = "https://localhost:1")
        )
        active.repository.campusServicesRepository.setAutoCheckUpdateEnabled(false)
        active.repository.campusServicesRepository.completeOnboarding()
    }

    private fun browserLogin(owner: ActiveSession, fixture: String): BrowserLoginFixture {
        val scope = sessionTask { owner.repository.cloudIdentityRepository.captureCloudLoginScope() }
        val transaction = MobileAuthTransactionStart(
            loginTxn = "txn_callback_fixture_$fixture",
            authorizeUrl = "https://localhost:1",
            pkce = PkcePair("合成验证器", "合成挑战"),
            expiresAtEpochMillis = System.currentTimeMillis() + 60_000L
        )
        val transport = SyntheticBrowserTransport(transaction, profile(fixture))
        val login = CloudBrowserLogin.register(transaction, scope, transport)
        return BrowserLoginFixture(transaction, transport, login)
    }

    private fun assertBound(owner: ActiveSession, browser: BrowserLoginFixture) {
        val actual = sessionTask { owner.repository.cloudIdentityRepository.snapshotCloudIdentitySession() }
        assertEquals(browser.transport.profile.cloudUserId, actual?.cloudUserId)
        assertEquals(1, browser.transport.exchanges.get())
    }

    private fun profile(fixture: String) = XpeachCloudAccountProfile(
        cloudUserId = "fixture-callback-$fixture",
        ssoIssuer = "合成发行方",
        ssoSubject = "合成主体-$fixture",
        displayName = "合成云回跳-$fixture",
        peachBalanceMicropeach = 0L,
        linkedAtEpochMillis = 1L
    )

    private class BrowserLoginFixture(
        private val transaction: MobileAuthTransactionStart,
        val transport: SyntheticBrowserTransport,
        val login: OwnedBrowserLogin
    ) {
        fun intent(): Intent = Intent(
            Intent.ACTION_VIEW, Uri.parse("dayinschool://auth/callback?ticket=$syntheticTicket&txn=${transaction.loginTxn}")
        )
    }

    private class SyntheticBrowserTransport(
        private val expected: MobileAuthTransactionStart, val profile: XpeachCloudAccountProfile
    ) : CloudBrowserLoginTransport {
        val exchanges = AtomicInteger()
        override suspend fun poll(transaction: MobileAuthTransactionStart): String? {
            assertEquals(expected, transaction)
            return null
        }
        override suspend fun exchange(transaction: MobileAuthTransactionStart, appTicket: String): XpeachCloudAccountProfile {
            assertEquals(expected, transaction)
            assertTrue(appTicket == syntheticTicket)
            exchanges.incrementAndGet()
            return profile
        }
    }

    private fun withActivity(intent: Intent? = null, test: (ActivityController<MainActivity>) -> Unit) {
        val controller = if (intent == null) Robolectric.buildActivity(MainActivity::class.java)
        else Robolectric.buildActivity(MainActivity::class.java, intent)
        controller.setup()
        try {
            test(controller)
        } finally {
            controller.pause().stop().destroy()
        }
    }

    private fun requireText(activity: MainActivity, text: String) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (System.nanoTime() < deadline) {
            if (screenTexts(activity).contains(text)) return
            Thread.sleep(20)
        }
        throw AssertionError("未显示预期测试文案：$text")
    }

    private fun requireNoCloudPage(activity: MainActivity) {
        val deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(650)
        do {
            assertFalse("迟到回调不应打开云账号页", screenTexts(activity).contains("云账号与扩展"))
            Thread.sleep(20)
        } while (System.nanoTime() < deadline)
    }

    private fun awaitCloudPageClosed(activity: MainActivity) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3)
        while (System.nanoTime() < deadline) {
            if (!screenTexts(activity).contains("云账号与扩展")) return
            Thread.sleep(20)
        }
        throw AssertionError("云账号页退出动画未结束")
    }

    private fun screenTexts(activity: MainActivity): List<String> {
        repeat(3) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(16)) }
        val layout = findComposeView(activity.window.decorView) ?: return emptyList()
        layout.measureAndLayoutForTest()
        return layout.semanticsOwner.getAllSemanticsNodes(mergingEnabled = false, skipDeactivatedNodes = true)
            .flatMap { node ->
                if (node.config.contains(SemanticsProperties.Text)) node.config[SemanticsProperties.Text] else emptyList()
            }
            .map { it.text }
    }

    private fun findComposeView(view: View): ViewRootForTest? {
        if (view is ViewRootForTest) return view
        if (view is ViewGroup) for (index in 0 until view.childCount) {
            findComposeView(view.getChildAt(index))?.let { return it }
        }
        return null
    }

    private fun <T> sessionTask(block: suspend () -> T): T {
        val worker = CompletableFuture.supplyAsync { runBlocking { withTimeout(15_000) { block() } } }
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(16)
        while (!worker.isDone && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        return worker.get(100, TimeUnit.MILLISECONDS)
    }

    private companion object {
        const val syntheticTicket = "tkt_callback_fixture"
    }
}

class CloudCallbackTestApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        // Robolectric 在同一沙箱复用静态字段，每个用例仍须打开自己的磁盘库。
        ReflectionHelpers.setStaticField(AccountSessionCoordinator::class.java, "instance", null)
        AccountSessionCoordinator.getInstance(this).registerLifecycleHook(
            key = "callback_fixture",
            beforeSwitch = {
                FocusCoordinator.deactivateCurrent()
                ReminderCoordinator.deactivateCurrent()
            },
            afterSwitch = { active ->
                FocusCoordinator.bind(this, active)
                ReminderCoordinator.bind(this, active)
            }
        )
    }
}
