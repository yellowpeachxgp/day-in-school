package cn.edu.haut.campus.feature.settings.root.update

import androidx.lifecycle.ViewModelProvider
import cn.edu.haut.campus.core.academic.GitHubReleaseInfo
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.model.NetworkProxyConfig
import cn.edu.haut.campus.core.model.PresetMirrorNode
import cn.edu.haut.campus.core.model.ProxyMode
import cn.edu.haut.campus.feature.settings.root.update.state.SettingsUpdateUiAction
import cn.edu.haut.campus.feature.settings.state.SettingsSessionViewModelStoreOwner
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.util.ReflectionHelpers

/** 同一偏好订阅内切换线路。每次检查均有独立的完成信号，下载和安装不得执行。 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SettingsUpdateRouteCheckTest {
    private class Check(val route: NetworkProxyConfig, val job: Job) {
        val result = CompletableDeferred<Result<GitHubReleaseInfo>>()
        var returned = false

        suspend fun awaitResult(cooperative: Boolean): Result<GitHubReleaseInfo> {
            val answer = if (cooperative) result.await() else withContext(NonCancellable) { result.await() }
            returned = true
            return answer
        }

        fun finish(tag: String?) {
            val answer = if (tag == null) {
                Result.failure(IOException("合成失败"))
            } else {
                Result.success(
                    GitHubReleaseInfo(
                        tagName = tag, versionNormalized = "2", releaseTitle = tag, changelog = "",
                        publishedAt = "", htmlUrl = "", apkDownloadUrl = null, apkFileName = "",
                        apkSizeBytes = 0, hasNewerVersion = true, currentVersionNormalized = "1",
                        resolvedViaRoute = "合成线路"
                    )
                )
            }
            assertTrue(result.complete(answer))
            ShadowLooper.shadowMainLooper().idle()
            assertTrue(job.isCompleted)
        }
    }

    private val first = NetworkProxyConfig(presetMirrorKey = PresetMirrorNode.GHFAST_TOP.key)
    private val second = first.copy(presetMirrorKey = PresetMirrorNode.GH_PROXY_COM.key)
    private val prefs = MutableStateFlow(AppPreferencesState(networkProxyConfig = first))
    private val owner = SettingsSessionViewModelStoreOwner()
    private val calls = mutableListOf<Check>()
    private lateinit var model: SettingsUpdateViewModel
    private val state get() = model.uiState.value

    private fun start(route: NetworkProxyConfig = first, cooperative: Boolean = false): Check {
        val sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        val repository = runBlocking {
            withTimeout(30_000L) {
                val work = async(Dispatchers.IO) {
                    val school = sessions.initialize().school
                    sessions.switchProfile(sessions.createOfflineProfile(school, "离线线路").id).repository
                }
                while (!work.isCompleted) {
                    ShadowLooper.shadowMainLooper().idle()
                    yield()
                }
                work.await()
            }
        }
        prefs.value = prefs.value.copy(networkProxyConfig = route)
        ReflectionHelpers.setField(repository.campusServicesRepository, "preferencesFlow", prefs)
        val factory = SettingsUpdateViewModel.factory(
            repository = repository,
            currentInstalledVersion = "1",
            releaseChecker = { _, config ->
                val check = Check(config, currentCoroutineContext().job)
                calls += check
                check.awaitResult(cooperative)
            },
            apkDownloader = { _, _, _ -> error("线路检查不得下载") },
            apkInstaller = { error("线路检查不得安装") }
        )
        model = ViewModelProvider.create(owner, factory)[SettingsUpdateViewModel::class]
        ShadowLooper.shadowMainLooper().idle()
        assertTrue(state.isCheckingRelease)
        return calls.single().also { assertEquals(route, it.route) }
    }

    @After
    fun finish() {
        owner.viewModelStore.clear()
        calls.forEach { it.result.complete(Result.failure(IOException("结束测试"))) }
        ShadowLooper.shadowMainLooper().idle()
        ReflectionHelpers.setStaticField(AccountSessionCoordinator::class.java, "instance", null)
    }

    private fun switchTo(route: NetworkProxyConfig): Check {
        val matrix = state.matrix
        val count = calls.size
        prefs.value = prefs.value.copy(networkProxyConfig = route)
        ShadowLooper.shadowMainLooper().idle()
        assertSame(matrix, state.matrix)
        assertEquals(route, state.prefs.networkProxyConfig)
        assertEquals("新线路应自动检查一次", count + 1, calls.size)
        assertTrue(state.isCheckingRelease)
        return calls.last().also { assertEquals(route, it.route) }
    }

    private fun manual(): Check {
        val count = calls.size
        model.onAction(SettingsUpdateUiAction.CheckNow)
        assertEquals(count + 1, calls.size)
        assertTrue(state.isCheckingRelease)
        return calls.last().also { assertEquals(state.prefs.networkProxyConfig, it.route) }
    }

    private fun stale(manual: Boolean, busy: Boolean, success: Boolean) {
        val initial = start()
        val old = if (manual) {
            initial.finish(null)
            manual()
        } else initial
        val current = switchTo(second)
        if (!busy) current.finish("乙")
        val before = state
        old.finish(if (success) "旧甲" else null)
        assertTrue("旧检查必须确实返回", old.returned)
        assertEquals("旧检查不能结束新检查", busy, state.isCheckingRelease)
        assertEquals("旧版本不得覆盖", before.releaseInfo, state.releaseInfo)
        assertEquals("旧提示不得覆盖", before.releaseStatusMessage, state.releaseStatusMessage)
        assertFalse("旧手动检查不得打开弹窗", state.showReleaseNotesDialog)
        assertTrue("旧作业应收到取消", old.job.isCancelled)
        if (busy) {
            val count = calls.size
            model.onAction(SettingsUpdateUiAction.CheckNow)
            assertEquals("忙时不得多查", count, calls.size)
            current.finish("乙")
        }
        assertFalse(state.isCheckingRelease)
        assertEquals("乙", state.releaseInfo?.tagName)
        assertEquals("发现新版本 乙", state.releaseStatusMessage)
        assertFalse(state.showReleaseNotesDialog)
    }

    @Test fun lateAutoSuccessWhileBusy() = stale(manual = false, busy = true, success = true)
    @Test fun lateAutoFailureWhileBusy() = stale(manual = false, busy = true, success = false)
    @Test fun lateAutoSuccessAfterResult() = stale(manual = false, busy = false, success = true)
    @Test fun lateAutoFailureAfterResult() = stale(manual = false, busy = false, success = false)
    @Test fun lateManualSuccessWhileBusy() = stale(manual = true, busy = true, success = true)
    @Test fun lateManualFailureWhileBusy() = stale(manual = true, busy = true, success = false)
    @Test fun lateManualSuccessAfterResult() = stale(manual = true, busy = false, success = true)
    @Test fun lateManualFailureAfterResult() = stale(manual = true, busy = false, success = false)

    @Test
    fun cooperativeManualStopsBeforeReturning() {
        start(cooperative = true).finish(null)
        val old = manual()
        val current = switchTo(second)
        assertTrue(old.job.isCancelled)
        assertTrue(old.job.isCompleted)
        assertFalse(old.returned)
        current.finish("乙")
        assertEquals("乙", state.releaseInfo?.tagName)
    }

    @Test
    fun oldManualPromptClearsEvenIfNewAutomaticCheckFails() {
        start().finish(null)
        val old = manual()
        assertTrue(state.releaseStatusMessage.orEmpty().contains("正在通过"))
        val current = switchTo(second)
        assertNull("新线路应使用自己的检查中提示", state.releaseStatusMessage)
        current.finish(null)
        old.finish("旧甲")
        assertFalse(state.isCheckingRelease)
        assertNull(state.releaseStatusMessage)
        assertNull(state.releaseInfo)
        assertFalse(state.showReleaseNotesDialog)
    }

    @Test
    fun completedManualDialogDoesNotCarryOverToNewRoute() {
        start().finish(null)
        manual().finish("甲")
        assertTrue(state.showReleaseNotesDialog)
        val current = switchTo(second)
        assertNull(state.releaseInfo)
        assertNull(state.releaseStatusMessage)
        assertFalse(state.showReleaseNotesDialog)
        current.finish("乙")
        assertFalse(state.showReleaseNotesDialog)
        assertEquals("乙", state.releaseInfo?.tagName)
    }

    @Test
    fun returnToFirstRouteRejectsBothEarlierResults() {
        val old = start()
        val middle = switchTo(second)
        val current = switchTo(first)
        current.finish("新甲")
        val expected = state
        old.finish("旧甲")
        assertEquals(expected, state)
        middle.finish("乙")
        assertEquals(expected, state)
        assertEquals(listOf(first, second, first), calls.map { it.route })
    }

    @Test
    fun unrelatedPreferencesDoNotRestartChecksAndNewManualActionsWork() {
        start().finish(null)
        val current = switchTo(second)
        prefs.value = prefs.value.copy(autoCheckUpdateEnabled = !prefs.value.autoCheckUpdateEnabled)
        ShadowLooper.shadowMainLooper().idle()
        assertEquals(prefs.value, state.prefs)
        assertTrue(current.job.isActive)
        current.finish("乙")
        manual().finish(null)
        assertEquals("检查失败：合成失败", state.releaseStatusMessage)
        assertFalse(state.showReleaseNotesDialog)
        manual().finish("手动乙")
        assertEquals("手动乙", state.releaseInfo?.tagName)
        assertTrue(state.releaseStatusMessage.orEmpty().contains("手动乙"))
        assertTrue(state.showReleaseNotesDialog)
        model.onAction(SettingsUpdateUiAction.HideReleaseNotes)
        assertFalse(state.showReleaseNotesDialog)
        assertEquals(listOf(first, second, second, second), calls.map { it.route })
    }

    private fun changeEndpoint(from: NetworkProxyConfig, to: NetworkProxyConfig) {
        val old = start(from)
        val current = switchTo(to)
        old.finish("旧端点")
        assertTrue(state.isCheckingRelease)
        current.finish("新端点")
        assertEquals("新端点", state.releaseInfo?.tagName)
    }

    @Test
    fun proxyPortSwitchWithinSameMode() {
        val proxy = first.copy(mode = ProxyMode.HTTP_PROXY, proxyHost = "proxy.invalid", proxyPort = 8001)
        changeEndpoint(proxy, proxy.copy(proxyPort = 8002))
    }

    @Test
    fun reverseProxySwitchWithinSameMode() {
        val proxy = first.copy(mode = ProxyMode.CUSTOM_REVERSE_PROXY, customReverseProxyPrefix = "https://a.invalid/")
        changeEndpoint(proxy, proxy.copy(customReverseProxyPrefix = "https://b.invalid/"))
    }
}
