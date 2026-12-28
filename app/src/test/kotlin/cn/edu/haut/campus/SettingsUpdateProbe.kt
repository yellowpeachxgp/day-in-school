package cn.edu.haut.campus

import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import cn.edu.haut.campus.core.academic.GitHubReleaseInfo
import cn.edu.haut.campus.core.academic.GitHubReleaseUpdater
import cn.edu.haut.campus.core.database.CampusServicesRepository
import cn.edu.haut.campus.core.model.NetworkProxyConfig
import java.io.IOException
import java.util.concurrent.CopyOnWriteArrayList
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.robolectric.util.ReflectionHelpers

/** 每次检查在独立的屏障处等待。即使作业已被取消，也向原调用者返回成功，检验迟到回执。 */
internal class PendingRelease(val job: Job, val number: Int) {
    private val gate = CompletableDeferred<Unit>()
    val title = "合成版本第${number}次"
    val dialog = "版本更新日志 合成标记$number"
    var returned = false
        private set

    suspend fun result(version: String): Result<GitHubReleaseInfo> {
        withContext(NonCancellable) { gate.await() }
        returned = true
        return Result.success(GitHubReleaseInfo(
            tagName = "合成标记$number", versionNormalized = version, releaseTitle = title,
            changelog = "", publishedAt = "", htmlUrl = "", apkDownloadUrl = null,
            apkFileName = "", apkSizeBytes = 0, hasNewerVersion = false,
            currentVersionNormalized = version, resolvedViaRoute = "合成线路"
        ))
    }

    fun release() = gate.complete(Unit)
}

/** 只观察合成档案的自动更新开关写入口，读回另走后台的真实存储流。 */
internal class SettingsUpdateProbe(services: CampusServicesRepository) : AutoCloseable {
    private val owner = ReflectionHelpers.getField<Any>(services, "appPreferencesStore")
    private val store = ReflectionHelpers.getField<DataStore<Preferences>>(owner, "preferences")
    val writes = CopyOnWriteArrayList<Job>()
    val checks = mutableListOf<PendingRelease>()

    init {
        // 无协议的合成地址即使缺失替身也无法发起连接。先核验传输层拦截，再允许宿主读取偏好。
        val failure = runCatching {
            GitHubReleaseUpdater.openProxiedConnection("合成地址", NetworkProxyConfig())
        }.exceptionOrNull()
        assertTrue(failure is IOException && failure.message == "合成离线线路")
        OfflineSettingsReleaseCheck.connections.set(0)
        OfflineSettingsReleaseCheck.probe = this
        val observed = object : DataStore<Preferences> by store {
            override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
                if (Thread.currentThread().stackTrace.any {
                        it.fileName == "AppPreferencesStore.kt" && it.methodName == "setAutoCheckUpdateEnabled"
                    }) writes += currentCoroutineContext().job
                return store.updateData(transform)
            }
        }
        ReflectionHelpers.setField(owner, "preferences", observed)
    }

    suspend fun check(version: String): Result<GitHubReleaseInfo> {
        val pending = PendingRelease(currentCoroutineContext().job, checks.size + 1)
        checks.add(pending)
        return pending.result(version)
    }

    override fun close() {
        OfflineSettingsReleaseCheck.probe = null
        checks.forEach { it.release() }
        ReflectionHelpers.setField(owner, "preferences", store)
        assertEquals("检查替身应在建立连接前接管", 0, OfflineSettingsReleaseCheck.connections.get())
    }
}

internal enum class UpdateControl(val label: String) {
    AUTO("启动时自动检查更新"), MANUAL("检查更新")
}

@OptIn(ExperimentalComposeUiApi::class)
private fun List<SemanticsNode>.updateLabel(control: UpdateControl) = single { node ->
    node.config.getOrNull(SemanticsProperties.Text)?.any { it.text == control.label } == true
}

@OptIn(ExperimentalComposeUiApi::class)
internal fun ComposeSemanticsHarness.scrollToUpdate() {
    val title = nodes().updateLabel(UpdateControl.AUTO)
    val scroller = generateSequence(title.parent) { it.parent }
        .first { it.config.contains(SemanticsActions.ScrollBy) }
    val dy = title.positionInRoot.y - scroller.positionInRoot.y - scroller.size.height / 3f
    assertTrue(scroller.config[SemanticsActions.ScrollBy].action!!.invoke(0f, dy))
    repeat(10) { pump() }
}

/** 不推进帧，从此刻窗口中可见且启用的控件获取动作。 */
@OptIn(ExperimentalComposeUiApi::class)
internal fun ComposeSemanticsHarness.updateClick(control: UpdateControl, checked: Boolean = false): () -> Boolean {
    val tree = currentNodes()
    val label = tree.updateLabel(control)
    val title = label.boundsInWindow
    assertFalse("操作文字须在屏内", title.isEmpty)
    val target = when (control) {
        UpdateControl.MANUAL -> generateSequence(label) { it.parent }
            .first { it.config.contains(SemanticsActions.OnClick) }
        UpdateControl.AUTO -> tree.single { node ->
            val bounds = node.boundsInWindow
            node.config.contains(SemanticsProperties.ToggleableState) && !bounds.isEmpty &&
                title.center.y in bounds.top..bounds.bottom
        }.also {
            assertEquals(if (checked) ToggleableState.On else ToggleableState.Off,
                it.config[SemanticsProperties.ToggleableState])
        }
    }
    assertFalse(target.boundsInWindow.isEmpty)
    assertFalse(target.config.contains(SemanticsProperties.Disabled))
    return checkNotNull(target.config[SemanticsActions.OnClick].action)
}
