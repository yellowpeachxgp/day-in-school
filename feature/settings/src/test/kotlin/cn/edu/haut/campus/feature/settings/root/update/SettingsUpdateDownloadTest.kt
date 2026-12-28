package cn.edu.haut.campus.feature.settings.root.update

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import cn.edu.haut.campus.core.academic.GitHubReleaseInfo
import cn.edu.haut.campus.core.database.AccountSessionCoordinator
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.settings.root.update.state.SettingsUpdateUiAction
import cn.edu.haut.campus.feature.settings.state.SettingsSessionViewModelStoreOwner
import cn.edu.haut.campus.feature.settings.state.SettingsTransientResetRegistry
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper
import org.robolectric.util.ReflectionHelpers

/** 只挂载更新分区。检查、下载、安装全部由内存替身接管，不创建安装包。 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w412dp-h915dp-440dpi")
class SettingsUpdateDownloadTest {
    @get:Rule val compose = createComposeRule()

    private enum class Invalidation { EXIT, READ_ERROR, READ_CANCEL, OWNER_ONLY, SESSION }

    private class Pending(val job: Job, val progress: ((Long, Long) -> Unit)? = null) {
        val gate = CompletableDeferred<Unit>()
        var returned = false

        suspend fun waitForResult(cooperative: Boolean) {
            if (cooperative) gate.await() else withContext(NonCancellable) { gate.await() }
            returned = true
        }
    }

    private val owner = SettingsSessionViewModelStoreOwner()
    private val registry = SettingsTransientResetRegistry()
    private val reads = mutableListOf<CompletableDeferred<Throwable>>()
    private val queries = mutableListOf<Pending>()
    private val downloads = mutableListOf<Pair<String, Pending>>()
    private val installs = mutableListOf<File>()
    private lateinit var model: SettingsUpdateViewModel
    private val state get() = model.uiState.value
    private var checks = 0
    private val old = release("旧版")
    private val fresh = release("新版")

    private fun release(tag: String) = GitHubReleaseInfo(
        tagName = tag, versionNormalized = "2", releaseTitle = tag, changelog = "",
        publishedAt = "", htmlUrl = "", apkDownloadUrl = null, apkFileName = "",
        apkSizeBytes = 0, hasNewerVersion = true, currentVersionNormalized = "1",
        resolvedViaRoute = "合成线路"
    )

    private fun switchOfflineProfile(label: String) = runBlocking {
        val sessions = AccountSessionCoordinator.getInstance(RuntimeEnvironment.getApplication())
        withTimeout(30_000L) {
            val work = async(Dispatchers.IO) {
                val school = sessions.initialize().school
                sessions.switchProfile(sessions.createOfflineProfile(school, label).id).repository
            }
            while (!work.isCompleted) {
                ShadowLooper.shadowMainLooper().idle()
                yield()
            }
            work.await()
        }
    }

    private fun mount(cooperative: Boolean = false) {
        val repository = switchOfflineProfile("离线更新")
        val prefs = AppPreferencesState()
        val controlled = flow {
            val end = CompletableDeferred<Throwable>()
            reads += end
            emit(prefs)
            throw end.await()
        }
        ReflectionHelpers.setField(repository.campusServicesRepository, "preferencesFlow", controlled)
        val factory = SettingsUpdateViewModel.factory(
            repository = repository,
            currentInstalledVersion = "1",
            releaseChecker = { _, _ ->
                checks++
                when {
                    reads.size > 1 -> Result.success(fresh)
                    checks == 1 -> Result.failure(IOException("合成自动检查失败"))
                    else -> {
                        val query = Pending(currentCoroutineContext().job)
                        queries += query
                        query.waitForResult(cooperative)
                        Result.success(old)
                    }
                }
            },
            apkDownloader = { info, _, progress ->
                val download = Pending(currentCoroutineContext().job, progress)
                downloads += info.tagName to download
                download.waitForResult(cooperative)
                Result.success(object : File(info.tagName) {
                    override fun exists() = true
                })
            },
            apkInstaller = { file ->
                installs += file
                Result.success(installs.size > 1)
            }
        )
        model = ViewModelProvider.create(owner, factory)[SettingsUpdateViewModel::class]
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    SettingsUpdateRouteSection(registry, model)
                }
            }
        }
        compose.waitForIdle()
        assertEquals(1, checks)
        assertFalse(state.isCheckingRelease)
        assertNull(state.releaseInfo)
        compose.onNodeWithText("下载安装包").performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
        compose.waitForIdle()
        assertTrue(state.isDownloadingApk)
        assertEquals(2, checks)
        assertTrue(queries.single().job.isActive)
        assertTrue(downloads.isEmpty())
    }

    @After
    fun finish() {
        owner.viewModelStore.clear()
        queries.forEach { it.gate.complete(Unit) }
        downloads.forEach { it.second.gate.complete(Unit) }
        ShadowLooper.shadowMainLooper().idle()
        ReflectionHelpers.setStaticField(AccountSessionCoordinator::class.java, "instance", null)
    }

    private fun startDownload(): Pending {
        queries.single().gate.complete(Unit)
        compose.waitForIdle()
        assertEquals(old, state.releaseInfo)
        val (tag, download) = downloads.single()
        assertEquals(old.tagName, tag)
        download.progress!!(1, 2)
        assertEquals(0.5f, state.apkDownloadProgress)
        return download
    }

    private fun invalidate(reason: Invalidation) {
        when (reason) {
            Invalidation.EXIT -> registry.resetAll()
            // 单独销毁持有者，核对未先收到根页重置的情况。
            Invalidation.OWNER_ONLY -> owner.viewModelStore.clear()
            // 会话已停用，刻意保留旧分区直到结果返回，核对卸载前的窗口。
            Invalidation.SESSION -> {
                assertTrue(model.preferences.accepts(state.matrix))
                switchOfflineProfile("离线更新乙")
                assertFalse(model.preferences.accepts(state.matrix))
            }
            Invalidation.READ_ERROR -> reads.single().complete(IOException("合成读取中断"))
            Invalidation.READ_CANCEL -> reads.single().complete(CancellationException("合成读取取消"))
        }
        compose.waitForIdle()
        if (reason == Invalidation.OWNER_ONLY || reason == Invalidation.SESSION) return
        assertFalse(state.isDownloadingApk)
        assertNull(state.releaseInfo)
        assertNull(state.downloadedApkFile)
        assertEquals(0f, state.apkDownloadProgress)
        when (reason) {
            Invalidation.READ_CANCEL -> assertEquals(SettingsUiMatrix.Status.LOADING, state.matrix.status)
            Invalidation.READ_ERROR -> {
                assertEquals(SettingsUiMatrix.Status.ERROR, state.matrix.status)
                model.preferences.retry(state.matrix)
                compose.waitForIdle()
                assertEquals(2, reads.size)
                assertEquals(fresh, state.releaseInfo)
                model.onAction(SettingsUpdateUiAction.DownloadOrInstall)
                assertEquals(fresh.tagName, downloads.last().first)
                downloads.last().second.progress!!(1, 4)
                assertEquals(0.25f, state.apkDownloadProgress)
            }
            else -> Unit
        }
    }

    private fun stale(reason: Invalidation, duringDownload: Boolean, cooperative: Boolean = false) {
        mount(cooperative)
        val pending = if (duringDownload) startDownload() else queries.single()
        invalidate(reason)
        if (reason == Invalidation.SESSION) assertTrue(pending.job.isActive)
        else assertTrue(pending.job.isCancelled)
        val before = state
        val entries = downloads.map { it.first }
        pending.progress?.invoke(3, 4)
        compose.waitForIdle()
        val afterProgress = state
        assertTrue(pending.gate.complete(Unit))
        compose.waitForIdle()
        assertEquals(!cooperative, pending.returned)
        assertEquals("旧查询不得进入下载器", entries, downloads.map { it.first })
        assertTrue(pending.job.isCompleted)
        assertTrue("旧下载不得进入安装器", installs.isEmpty())
        assertEquals("旧进度不得回写", before, afterProgress)
        assertEquals("旧结果不得回写", before, state)
        if (reason == Invalidation.READ_ERROR) {
            val next = downloads.last().second
            assertTrue(next.job.isActive)
            next.gate.complete(Unit)
            compose.waitForIdle()
            assertEquals(fresh.tagName, installs.single().name)
            assertEquals(installs.single(), state.downloadedApkFile)
            assertFalse(state.isDownloadingApk)
        }
    }

    @Test fun exitCancelsCooperativeLookup() = stale(Invalidation.EXIT, false, cooperative = true)
    @Test fun readFailureCancelsCooperativeDownload() = stale(Invalidation.READ_ERROR, true, cooperative = true)
    @Test fun exitRejectsLateLookup() = stale(Invalidation.EXIT, false)
    @Test fun readRetryRejectsLateLookup() = stale(Invalidation.READ_ERROR, false)
    @Test fun readCancellationRejectsLateLookup() = stale(Invalidation.READ_CANCEL, false)
    @Test fun ownerDisposalRejectsLateLookup() = stale(Invalidation.OWNER_ONLY, false)
    @Test fun retiredSessionRejectsLateLookup() = stale(Invalidation.SESSION, false)
    @Test fun exitRejectsLateDownload() = stale(Invalidation.EXIT, true)
    @Test fun readRetryRejectsLateDownload() = stale(Invalidation.READ_ERROR, true)
    @Test fun readCancellationRejectsLateDownload() = stale(Invalidation.READ_CANCEL, true)
    @Test fun ownerDisposalRejectsLateDownload() = stale(Invalidation.OWNER_ONLY, true)
    @Test fun retiredSessionRejectsLateDownload() = stale(Invalidation.SESSION, true)

    private fun lateProgress(reason: Invalidation) {
        mount()
        val pending = startDownload()
        invalidate(reason)
        val before = state
        // 下载器从后台线程上报进度，单独核对完成信号到达前的快照。
        runBlocking { withContext(Dispatchers.IO) { pending.progress!!(3, 4) } }
        compose.waitForIdle()
        assertEquals(before, state)
        assertTrue(installs.isEmpty())
    }

    @Test fun ownerDisposalRejectsLateProgress() = lateProgress(Invalidation.OWNER_ONLY)
    @Test fun retiredSessionRejectsLateProgress() = lateProgress(Invalidation.SESSION)

    @Test
    fun validDownloadAndInstallRetryUseSameFile() {
        mount()
        startDownload().gate.complete(Unit)
        compose.waitForIdle()
        assertFalse(state.isDownloadingApk)
        val file = installs.single()
        assertEquals(old.tagName, file.name)
        assertEquals(file, state.downloadedApkFile)
        assertTrue(state.releaseStatusMessage.orEmpty().contains("请允许"))
        val button = compose.onNodeWithText("安装更新").performScrollTo().assertIsEnabled()
        val replay = checkNotNull(button.fetchSemanticsNode().config[SemanticsActions.OnClick].action)
        button.performClick()
        compose.waitForIdle()
        assertEquals(listOf(file, file), installs)
        assertTrue(state.releaseStatusMessage.orEmpty().contains("已打开安装界面"))
        reads.single().complete(IOException("合成读取中断"))
        compose.waitForIdle()
        assertNull(state.downloadedApkFile)
        model.preferences.retry(state.matrix)
        compose.waitForIdle()
        assertEquals(fresh, state.releaseInfo)
        assertTrue(replay())
        compose.waitForIdle()
        assertEquals(listOf(file, file), installs)
        assertEquals(1, downloads.size)
        assertEquals(3, checks)
    }
}
