package cn.edu.haut.campus

import android.app.Activity
import android.app.Application
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Looper
import android.security.keystore.KeyGenParameterSpec
import android.util.AtomicFile
import android.view.View
import android.view.ViewGroup
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import cn.edu.haut.campus.core.campusservices.CloudTokenSecureVault
import cn.edu.haut.campus.core.campusservices.MobileAuthTransactionStart
import cn.edu.haut.campus.core.campusservices.PkcePair
import cn.edu.haut.campus.core.campusservices.XpeachCloudAccountProfile
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.AccountSessionState
import cn.edu.haut.campus.core.database.ActiveSession
import cn.edu.haut.campus.core.database.CloudBrowserPendingStore
import cn.edu.haut.campus.core.database.CloudLoginSupersededException
import cn.edu.haut.campus.core.model.NetworkProxyConfig
import cn.edu.haut.campus.core.reminder.ReminderCoordinator
import cn.edu.haut.campus.core.reminder.focus.FocusCoordinator
import cn.edu.haut.campus.feature.settings.cloud.XPeachCloudRoute
import cn.edu.haut.campus.feature.settings.cloud.ui.CloudBrowserLogin
import cn.edu.haut.campus.feature.settings.cloud.ui.CloudBrowserLoginTransport
import cn.edu.haut.campus.feature.settings.cloud.ui.OwnedBrowserLogin
import cn.edu.haut.campus.feature.settings.root.data.SettingsDataRouteSection
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.Key
import java.security.KeyStoreException
import java.security.KeyStoreSpi
import java.security.MessageDigest
import java.security.Provider
import java.security.SecureRandom
import java.security.Security
import java.security.cert.Certificate
import java.security.spec.AlgorithmParameterSpec
import java.time.Duration
import java.util.Collections
import java.util.Date
import java.util.Enumeration
import javax.crypto.KeyGenerator
import javax.crypto.KeyGeneratorSpi
import javax.crypto.SecretKey
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Before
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
    private val app get() = RuntimeEnvironment.getApplication()
    private val sessions get() = AccountSessionCoordinator.getInstance(app)
    private fun pendingFile(profileId: String): File {
        val digest = MessageDigest.getInstance("SHA-256").digest(profileId.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return File(File(app.noBackupFilesDir, "cloud_browser_pending"), "account_$digest/pending.v1")
    }
    private val syntheticKeystore = object : Provider("AndroidKeyStore", 1.0, "合成回跳密钥库") {
        init {
            put("KeyStore.AndroidKeyStore", CloudCallbackKeyStore::class.java.name)
            put("KeyGenerator.AES", CloudCallbackKeyGenerator::class.java.name)
        }
    }
    private var previousKeystore: Provider? = null

    @Before
    fun createFixture() {
        previousKeystore = Security.getProvider(syntheticKeystore.name)
        Security.removeProvider(syntheticKeystore.name)
        Security.addProvider(syntheticKeystore)
        CloudCallbackKeyStore.keys.clear()
        CloudCallbackKeyStore.rejectBrowserDeletes = false
        forgetBrowserProcess()
    }

    @After
    fun closeFixture() {
        try {
            sessionTask {
                FocusCoordinator.deactivateCurrent()
                ReminderCoordinator.deactivateCurrent()
            }
        } finally {
            forgetBrowserProcess()
            Security.removeProvider(syntheticKeystore.name)
            CloudCallbackKeyStore.keys.clear()
            CloudCallbackKeyStore.rejectBrowserDeletes = false
            previousKeystore?.let(Security::addProvider)
        }
    }

    @Test
    fun cancelledBrowserCallbackCannotOpenCloudPageOrBindAccount() {
        val owner = prepareActive()
        val pendingFile = pendingFile(owner.profileId)
        val browser = browserLogin(owner, "cancelled")
        withActivity {
            requireText(it.get(), "学业")
            it.newIntent(browser.intent())
            assertTrue(CloudBrowserLogin.discard(browser.login))
            requireNoCloudPage(it.get())
        }
        assertFalse(pendingFile.exists())
        assertRefusedOnColdStart(browser)
        assertEquals(0, browser.transport.exchanges.get())
        assertNull(sessionTask { owner.repository.cloudIdentityRepository.snapshotCloudIdentitySession() })
    }

    @Test
    fun previousProfileCallbackCannotNavigateAfterSwitchOrReturningToSameProfile() {
        val first = prepareActive()
        val pendingFile = pendingFile(first.profileId)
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
            assertTrue(pendingFile.exists())
            assertRefusedOnColdStart(browser)
            assertNull(sessionTask { first.repository.cloudIdentityRepository.snapshotCloudIdentitySession() })
            assertEquals(0, browser.transport.exchanges.get())
        } finally {
            CloudBrowserLogin.discard(browser.login)
        }
    }

    private class MainHostProbe : Application.ActivityLifecycleCallbacks {
        var created = 0
        var resumed: MainActivity? = null
        override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
            if (activity is MainActivity) created++
        }
        override fun onActivityResumed(activity: Activity) {
            if (activity is MainActivity) resumed = activity
        }
        override fun onActivityPaused(activity: Activity) {
            if (activity === resumed) resumed = null
        }
        override fun onActivityStarted(activity: Activity) = Unit
        override fun onActivityStopped(activity: Activity) = Unit
        override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
        override fun onActivityDestroyed(activity: Activity) = Unit
    }

    @Test
    fun failureAfterRegisteringTargetAllowsReturningToPreviousProfileThroughAccountScreen() {
        val first = prepareActive()
        val next = sessionTask { sessions.createOfflineProfile(first.school, "合成失败目标") }
        val host = MainHostProbe()
        app.registerActivityLifecycleCallbacks(host)
        val attempts = AtomicInteger()
        val originalFocus = FocusCoordinator.getInstance(app)
        val originalReminder = ReminderCoordinator.getInstance(app)
        sessions.registerLifecycleHook(
            key = "profile-restore-after-switch",
            beforeSwitch = {},
            afterSwitch = {
                // 目标始终不可用。恢复时如果再挂载一次目标，不能偶然通过。
                if (it.profileId == next.id) {
                    attempts.incrementAndGet()
                    error("模拟登记后切换失败")
                }
            }
        )
        try {
            ComposeSemanticsHarness.launchMainActivity().use { ui ->
                ui.requireText("学业", 10_000)
                val originalActivity = checkNotNull(host.resumed)
                sessionTask { assertTrue(runCatching { sessions.switchProfile(next.id) }.isFailure) }
                val failure = sessions.states.value as AccountSessionState.Failure
                ui.requireText("合成失败目标", 10_000)
                ui.requireText("退出应用")
                assertTrue(ui.clickText(first.label))
                val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(12)
                while (sessions.currentSnapshot()?.profileId != first.profileId && System.nanoTime() < deadline) {
                    ui.pump()
                    Thread.sleep(10)
                }
                val restored = checkNotNull(sessions.currentSnapshot())
                assertEquals(first.profileId, restored.profileId)
                assertTrue(restored.generation > first.generation)
                assertTrue(restored !== first)
                assertEquals(1, attempts.get())
                assertEquals(1, host.created)
                assertTrue("恢复必须回到前台宿主", host.resumed === originalActivity)
                assertTrue("专注依赖必须重新绑定", FocusCoordinator.getInstance(app) !== originalFocus)
                assertTrue("提醒依赖必须重新绑定", ReminderCoordinator.getInstance(app) !== originalReminder)
                ui.requireText("学业", 10_000)
                assertTrue(ui.hasTestTag(PrimaryBottomTab.GRADES.dockTestTag))
                assertTrue(sessionTask { restored.repository.campusServicesRepository.preferencesFlow.first().hasCompletedOnboarding })
                assertNull(sessionTask { sessions.recoverProfile(failure, next.id) })
                assertTrue(sessions.currentSnapshot() === restored)
            }
        } finally {
            app.unregisterActivityLifecycleCallbacks(host)
            sessions.registerLifecycleHook("profile-restore-after-switch", beforeSwitch = {}, afterSwitch = {})
        }
    }

    @Test
    fun failedSwitchCannotReuseBrowserTicketInReopenedSessionOfSameGeneration() {
        val first = prepareActive()
        val browser = browserLogin(first, "same-generation")
        val next = sessionTask { sessions.createOfflineProfile(first.school, "合成回调恢复") }
        sessions.registerLifecycleHook(
            key = "account-recovery-failure",
            beforeSwitch = { error("模拟登记前切换失败") },
            afterSwitch = {}
        )
        try {
            val reopened = sessionTask {
                assertTrue(runCatching { sessions.switchProfile(next.id) }.isFailure)
                sessions.initialize()
            }
            assertTrue(first !== reopened)
            assertEquals(first.generation, reopened.generation)
            withActivity {
                requireText(it.get(), "学业")
                it.newIntent(browser.intent())
                requireNoCloudPage(it.get())
            }
            assertEquals(0, browser.transport.exchanges.get())
            assertNull(sessionTask { reopened.repository.cloudIdentityRepository.snapshotCloudIdentitySession() })
        } finally {
            sessions.registerLifecycleHook("account-recovery-failure", beforeSwitch = {}, afterSwitch = {})
            CloudBrowserLogin.discard(browser.login)
        }
    }

    @Test
    fun previousCloudGenerationCallbackCannotNavigateOrOverwriteCurrentBinding() {
        val owner = prepareActive()
        val pendingFile = pendingFile(owner.profileId)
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
            assertTrue(pendingFile.exists())
            assertRefusedOnColdStart(browser)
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
            assertBound(owner, browser.transport)
            assertEquals(0, superseded.transport.exchanges.get())
        } finally {
            CloudBrowserLogin.discard(browser.login)
        }
    }

    @Test
    fun browserCallbackReopensEncryptedPendingFromFreshProcessStateAndClaimsItOnce() {
        val owner = prepareActive()
        val pendingFile = pendingFile(owner.profileId)
        val browser = browserLogin(owner, "cold")
        val sealed = pendingFile.readText()
        assertTrue(sealed.startsWith(CloudTokenSecureVault.SEALED_PREFIX))
        assertFalse(sealed.contains(browser.transaction.pkce.codeVerifier))
        assertFalse(sealed.contains(browser.transaction.loginTxn))
        assertFalse(sealed.contains(owner.profileId))

        val resumed = browser.newTransport()
        forgetBrowserProcess(resumed)
        assertEquals(sealed, pendingFile.readText())
        val startup = ReflectionHelpers.getField<MutableStateFlow<AccountSessionState>>(sessions, "mutableStates")
        startup.value = AccountSessionState.Loading
        assertNull(sessions.currentSnapshot())
        withActivity(browser.intent()) {
            requireText(it.get(), "云账号与扩展")
            requireText(it.get(), resumed.profile.displayName)
        }
        assertBound(owner, resumed)
        assertEquals(0, browser.transport.exchanges.get())
        assertFalse(pendingFile.exists())
        assertRefusedOnColdStart(browser)
    }

    @Test
    fun expiredEncryptedPendingIsRemovedAndDoesNotNavigateAfterProcessRestart() {
        val owner = prepareActive()
        val pendingFile = pendingFile(owner.profileId)
        val browser = browserLogin(owner, "expired")
        val scope = sessionTask { owner.repository.cloudIdentityRepository.captureCloudLoginScope() }
        CloudBrowserPendingStore(app, owner.profileId).save(
            CloudBrowserPendingStore.Pending(
                browser.transaction.loginTxn,
                browser.transaction.pkce.codeVerifier,
                0L,
                scope
            )
        )
        assertTrue(pendingFile.exists())
        assertRefusedOnColdStart(browser)
        assertFalse(pendingFile.exists())
        assertNull(sessionTask { owner.repository.cloudIdentityRepository.snapshotCloudIdentitySession() })
    }

    @Test
    fun failedBrowserCancellationKeepsDialogRetryableAndRestoredCallbackCannotCrossProfiles() {
        val first = prepareActive()
        val pendingFile = pendingFile(first.profileId)
        val browser = browserLogin(first, "cancel-failure")
        val sealed = pendingFile.readBytes()
        val firstScope = sessionTask { first.repository.cloudIdentityRepository.captureCloudLoginScope() }
        val deniedSlot = object : AtomicFile(pendingFile) {
            var denyDelete = true
            override fun delete() {
                if (!denyDelete) super.delete()
            }
        }
        val revocationFile = File(pendingFile.parentFile, "revoked.v1")
        installBrowserSlot(first.profileId, deniedSlot)
        CloudCallbackKeyStore.rejectBrowserDeletes = true

        val revoked = ComposeSemanticsHarness.launch {
            XPeachCloudRoute(first.repository, onBack = {})
        }.use { page ->
            page.requireText("登录账号", timeoutMs = 10_000)
            page.clickExact("登录账号")
            page.requireText("登录密码")
            page.clickExact("关闭")
            page.requireText("未能撤销浏览器授权，请重试关闭")
            page.requireText("登录密码")
            assertTrue(sealed.contentEquals(pendingFile.readBytes()))
            assertEquals(0, browser.transport.exchanges.get())
            val recorded = revocationFile.readBytes()

            deniedSlot.denyDelete = false
            CloudCallbackKeyStore.rejectBrowserDeletes = false
            page.clickExact("关闭")
            page.requireNoText("登录密码")
            assertFalse(pendingFile.exists())
            recorded
        }

        // 模拟双重故障仍在、进程于重试前被系统回收。
        pendingFile.writeBytes(sealed)
        revocationFile.writeBytes(revoked)
        deniedSlot.denyDelete = true
        CloudCallbackKeyStore.rejectBrowserDeletes = true
        assertEquals(firstScope, sessionTask { first.repository.cloudIdentityRepository.captureCloudLoginScope() })
        assertRefusedOnColdStart(browser, deniedSlot)
        assertTrue(sealed.contentEquals(pendingFile.readBytes()))
        assertNull(sessionTask { first.repository.cloudIdentityRepository.snapshotCloudIdentitySession() })

        val second = sessionTask {
            val other = sessions.createOfflineProfile(first.school, "合成撤销档案乙")
            sessions.switchProfile(other.id).also { prepare(it) }
        }
        assertRefusedOnColdStart(browser, deniedSlot)
        assertTrue(sealed.contentEquals(pendingFile.readBytes()))
        assertNull(sessionTask { second.repository.cloudIdentityRepository.snapshotCloudIdentitySession() })
        assertEquals(0, browser.transport.exchanges.get())
    }

    @Test
    fun profileWipeRemovesItsRegisteredBrowserCredentialsAndRetriesFailedKeyDeletion() {
        val first = prepareActive()
        browserLogin(first, "wipe-first")
        val firstFile = pendingFile(first.profileId)
        val temporary = File(firstFile.path + ".new")
        val backup = File(firstFile.path + ".bak")
        val oldFirstKey = browserKeys().single()
        assertTrue(firstFile.delete())
        temporary.writeBytes(byteArrayOf())

        val second = sessionTask {
            val other = sessions.createOfflineProfile(first.school, "合成擦除档案乙")
            sessions.switchProfile(other.id).also { prepare(it) }
        }
        browserLogin(second, "wipe-other")
        val secondKey = (browserKeys() - oldFirstKey).single()
        val secondFile = pendingFile(second.profileId)
        val secondEnvelope = secondFile.readBytes()
        val secondTemp = File(secondFile.path + ".new").apply { writeBytes(secondEnvelope.copyOf(2)) }
        val secondBackup = File(secondFile.path + ".bak").apply { writeBytes(secondEnvelope) }
        val returned = sessionTask { sessions.switchProfile(first.profileId) }

        // 首次写在产生任何内容前中断，仍能回收目标分区与已登记的密钥。
        sessionTask { returned.repository.profileDataWiper.wipeAllPersonalData() }
        assertFalse(temporary.exists())
        assertFalse(firstFile.parentFile!!.exists())
        assertEquals(setOf(secondKey), browserKeys())
        assertTrue(secondEnvelope.contentEquals(secondFile.readBytes()))
        assertTrue(secondEnvelope.copyOf(2).contentEquals(secondTemp.readBytes()))
        assertTrue(secondEnvelope.contentEquals(secondBackup.readBytes()))

        val browser = browserLogin(returned, "wipe-current")
        val staged = firstFile.readBytes()
        assertTrue(firstFile.delete())
        temporary.writeBytes(staged.copyOf(3))
        assertFalse(backup.exists())
        val firstKey = (browserKeys() - secondKey).single()
        val previousScope = sessionTask { returned.repository.cloudIdentityRepository.captureCloudLoginScope() }
        CloudCallbackKeyStore.rejectBrowserDeletes = true
        val wipeError = sessionTask { runCatching { returned.repository.profileDataWiper.wipeAllPersonalData() }.exceptionOrNull() }
        assertTrue(wipeError is IOException)
        assertFalse(firstFile.exists())
        assertFalse(temporary.exists())
        assertTrue(firstKey in browserKeys())

        CloudCallbackKeyStore.rejectBrowserDeletes = false
        val staleSave = sessionTask {
            runCatching { CloudBrowserLogin.register(browser.transaction, previousScope, browser.transport) }.exceptionOrNull()
        }
        assertTrue(staleSave is CloudLoginSupersededException)
        assertFalse(firstFile.exists())
        backup.writeBytes(staged)
        sessionTask { returned.repository.profileDataWiper.wipeAllPersonalData() }
        assertFalse(backup.exists())
        val callback = checkNotNull(CloudBrowserLogin.parseCallback(browser.intent().dataString))
        var stagedAfterWipe = false
        sessionTask { CloudBrowserLogin.stageCallback(callback) { stagedAfterWipe = true } }
        assertFalse(stagedAfterWipe)
        assertFalse(firstFile.parentFile!!.exists())
        assertEquals(setOf(secondKey), browserKeys())
        assertTrue(secondEnvelope.contentEquals(secondFile.readBytes()))
        assertTrue(secondEnvelope.copyOf(2).contentEquals(secondTemp.readBytes()))
        assertTrue(secondEnvelope.contentEquals(secondBackup.readBytes()))
    }

    @Test
    fun settingsDataRouteKeepsWipeConfirmationAndReportsRecoverableFailure() {
        val owner = prepareActive()
        browserLogin(owner, "settings-wipe-failure")
        CloudCallbackKeyStore.rejectBrowserDeletes = true
        val feedback = mutableListOf<String>()
        val refreshes = AtomicInteger()
        val returned = mutableStateOf(false)

        ComposeSemanticsHarness.launch {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                SettingsDataRouteSection(
                    repository = owner.repository,
                    onBack = { returned.value = true },
                    isHautCampus = owner.repository.supportsHautServices,
                    onFeedback = { feedback += it },
                    onRefreshWidgets = { refreshes.incrementAndGet() },
                    viewModelStoreOwner = checkNotNull(LocalViewModelStoreOwner.current)
                )
                if (returned.value) Text("合成清除已返回")
            }
        }.use { page ->
            page.scrollToText("清除个人数据")
            page.clickExact("清除个人数据")
            page.requireText("确认清除")
            page.clickExact("确认清除")
            page.requireText("未能清除个人数据，请重试")
            page.requireText("重试清除")
            assertEquals(listOf("未能清除个人数据，请重试"), feedback)
            assertEquals(0, refreshes.get())
            assertFalse(returned.value)
            assertTrue(browserKeys().isNotEmpty())

            CloudCallbackKeyStore.rejectBrowserDeletes = false
            page.clickExact("重试清除")
            page.requireText("合成清除已返回")
            page.requireNoText("重试清除")
            assertEquals(1, refreshes.get())
            assertTrue(browserKeys().isEmpty())
        }
    }

    private fun browserKeys() = CloudCallbackKeyStore.keys.keys.filter {
        it.startsWith(CloudCallbackKeyStore.browserAlias)
    }.toSet()

    /** 持久文件和合成系统密钥保持原样，交易、票据流及存储对象都从新进程状态开始。 */
    private fun forgetBrowserProcess(transport: CloudBrowserLoginTransport = unexpectedTransport) {
        val type = CloudBrowserLogin::class.java
        ReflectionHelpers.setStaticField(type, "process", null)
        ReflectionHelpers.setStaticField(type, "resumedTransport", transport)
        ReflectionHelpers.getStaticField<MutableStateFlow<OwnedBrowserLogin?>>(type, "received").value = null
    }

    private fun installBrowserSlot(profileId: String, slot: AtomicFile) {
        CloudBrowserLogin.attach(app)
        val broker = ReflectionHelpers.getStaticField<Any>(CloudBrowserLogin::class.java, "process")
        val store = ReflectionHelpers.callInstanceMethod<CloudBrowserPendingStore>(
            broker, "storeFor", ReflectionHelpers.ClassParameter.from(String::class.java, profileId)
        )
        ReflectionHelpers.setField(store, "slot", slot)
    }

    private fun assertRefusedOnColdStart(browser: BrowserLoginFixture, slot: AtomicFile? = null) {
        val resumed = browser.newTransport()
        forgetBrowserProcess(resumed)
        slot?.let { installBrowserSlot(browser.profileId, it) }
        withActivity(browser.intent()) {
            requireText(it.get(), "学业", forbidden = "云账号与扩展")
            requireNoCloudPage(it.get())
        }
        assertEquals(0, resumed.polls.get())
        assertEquals(0, resumed.exchanges.get())
    }

    private fun prepareActive(): ActiveSession {
        CloudBrowserLogin.attach(app)
        return sessionTask { sessions.initialize().also { prepare(it) } }
    }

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
        val file = pendingFile(owner.profileId)
        val transport = SyntheticBrowserTransport(transaction, profile(fixture), file)
        val login = sessionTask { CloudBrowserLogin.register(transaction, scope, transport) }
        return BrowserLoginFixture(owner.profileId, file, transaction, transport, login)
    }

    private fun assertBound(owner: ActiveSession, transport: SyntheticBrowserTransport) {
        val actual = sessionTask { owner.repository.cloudIdentityRepository.snapshotCloudIdentitySession() }
        assertEquals(transport.profile.cloudUserId, actual?.cloudUserId)
        assertEquals(1, transport.exchanges.get())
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
        val profileId: String,
        private val pendingFile: File,
        val transaction: MobileAuthTransactionStart,
        val transport: SyntheticBrowserTransport,
        val login: OwnedBrowserLogin
    ) {
        fun newTransport() = SyntheticBrowserTransport(transaction, transport.profile, pendingFile)

        fun intent(): Intent = Intent(
            Intent.ACTION_VIEW, Uri.parse("dayinschool://auth/callback?ticket=$syntheticTicket&txn=${transaction.loginTxn}")
        )
    }

    private class SyntheticBrowserTransport(
        private val expected: MobileAuthTransactionStart,
        val profile: XpeachCloudAccountProfile,
        private val pendingFile: File
    ) : CloudBrowserLoginTransport {
        val polls = AtomicInteger()
        val exchanges = AtomicInteger()

        override suspend fun poll(transactionId: String): String? {
            assertEquals(expected.loginTxn, transactionId)
            polls.incrementAndGet()
            return null
        }

        override suspend fun exchange(transactionId: String, appTicket: String, verifier: String): XpeachCloudAccountProfile {
            assertEquals(expected.loginTxn, transactionId)
            assertTrue(appTicket == syntheticTicket)
            assertTrue(verifier == expected.pkce.codeVerifier)
            assertFalse("领取完成后才可调用交换", pendingFile.exists())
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

    private fun requireText(activity: MainActivity, text: String, forbidden: String? = null) {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10)
        while (System.nanoTime() < deadline) {
            val texts = screenTexts(activity)
            if (forbidden != null) assertFalse("冷启动不应出现被拒绝的页面", texts.contains(forbidden))
            if (texts.contains(text)) return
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
        val unexpectedTransport = object : CloudBrowserLoginTransport {
            override suspend fun poll(transactionId: String): String? = error("测试拒绝外部轮询")
            override suspend fun exchange(
                transactionId: String, appTicket: String, verifier: String
            ): XpeachCloudAccountProfile = error("测试拒绝外部兑换")
        }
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
                CloudBrowserLogin.registerWipe(active)
                FocusCoordinator.bind(this, active)
                ReminderCoordinator.bind(this, active)
            }
        )
    }
}

/** 合成密钥库保留别名及删除结果，实际加密继续走生产 AES-GCM。 */
class CloudCallbackKeyStore : KeyStoreSpi() {
    override fun engineGetKey(name: String, password: CharArray?): Key? = keys[name]
    override fun engineGetCertificateChain(name: String): Array<Certificate>? = null
    override fun engineGetCertificate(name: String): Certificate? = null
    override fun engineGetCreationDate(name: String): Date? = null
    override fun engineSetKeyEntry(name: String, value: Key, password: CharArray?, chain: Array<out Certificate>?) {
        keys[name] = value
    }
    override fun engineSetKeyEntry(name: String, value: ByteArray, chain: Array<out Certificate>?) {
        error("测试密钥库不支持字节密钥")
    }
    override fun engineSetCertificateEntry(name: String, cert: Certificate) {
        error("测试密钥库不保存证书")
    }
    override fun engineDeleteEntry(name: String) {
        if (rejectBrowserDeletes && name.startsWith(browserAlias)) throw KeyStoreException("合成密钥删除失败")
        keys.remove(name)
    }
    override fun engineAliases(): Enumeration<String> = Collections.enumeration(keys.keys)
    override fun engineContainsAlias(name: String) = keys.containsKey(name)
    override fun engineSize() = keys.size
    override fun engineIsKeyEntry(name: String) = engineContainsAlias(name)
    override fun engineIsCertificateEntry(name: String) = false
    override fun engineGetCertificateAlias(cert: Certificate): String? = null
    override fun engineStore(stream: OutputStream?, password: CharArray?) = Unit
    override fun engineLoad(stream: InputStream?, password: CharArray?) = Unit

    companion object {
        const val browserAlias = "cn.edu.haut.campus.cloud.browser.pending.v1"
        val keys = ConcurrentHashMap<String, Key>()
        @Volatile var rejectBrowserDeletes = false
    }
}

class CloudCallbackKeyGenerator : KeyGeneratorSpi() {
    private lateinit var alias: String

    override fun engineInit(params: AlgorithmParameterSpec, random: SecureRandom?) {
        alias = (params as KeyGenParameterSpec).keystoreAlias
    }
    override fun engineInit(random: SecureRandom?) = Unit
    override fun engineInit(size: Int, random: SecureRandom?) = Unit
    override fun engineGenerateKey(): SecretKey = KeyGenerator.getInstance("AES", "SunJCE").apply {
        init(256)
    }.generateKey().also { CloudCallbackKeyStore.keys[alias] = it }
}
