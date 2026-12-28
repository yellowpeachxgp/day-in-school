package cn.edu.haut.campus.feature.settings.state

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.feature.settings.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** 每个分区独立持有。仅捕获上游读取异常，成功与失效均一次更新矩阵和偏好。 */
internal class SettingsPreferencesReader(
    private val repository: CampusRepository,
    private val scope: CoroutineScope,
    private val sessionValid: () -> Boolean = { true },
    private val launchRead: (suspend () -> Unit) -> Unit = { read -> scope.launch { read() } },
    private val publish: (SettingsUiMatrix, AppPreferencesState?) -> Unit
) {
    private val generation = repository.sessionGeneration
    private val access = repository.profileDataWiper.wipeState.value
    private var matrix = SettingsUiMatrix.Loading

    init {
        observe()
    }

    // 清除期间不卸载正在执行清除的分区。根宿主在清除结束后重新挂载。
    private fun current() = scope.isActive && generation != null && repository.sessionGeneration == generation &&
        sessionValid() && access.allowsAccess && repository.profileDataWiper.wipeState.value === access

    fun accepts(source: SettingsUiMatrix) =
        source === matrix && source.status == SettingsUiMatrix.Status.CONTENT && current()

    fun retry(source: SettingsUiMatrix) {
        if (source !== matrix || !source.retryable || !current()) return
        matrix = SettingsUiMatrix.Loading.copy(preferenceAttempt = source.preferenceAttempt + 1)
        publish(matrix, null)
        observe()
    }

    private fun observe() {
        val attempt = matrix.preferenceAttempt
        val ready = SettingsUiMatrix.Content.copy(preferenceAttempt = attempt)
        launchRead {
            if (!current()) return@launchRead
            repository.campusServicesRepository.preferencesFlow.catch { failure ->
                if (failure !is Exception) throw failure
                val cancelled = failure is CancellationException
                if (current()) {
                    matrix = if (cancelled) SettingsUiMatrix.Loading.copy(preferenceAttempt = attempt)
                    else SettingsUiMatrix.error(retryable = true).copy(preferenceAttempt = attempt)
                    publish(matrix, null)
                }
                if (cancelled) throw failure
            }.collect { prefs ->
                if (current()) {
                    matrix = ready
                    publish(ready, prefs)
                }
            }
        }
    }
}

/** 分区的重试只重读偏好，不触发同步、重建提醒或检查版本。 */
@Composable
internal fun SettingsPreferencesReader.showStatus(matrix: SettingsUiMatrix, section: String): Boolean {
    if (matrix.status == SettingsUiMatrix.Status.CONTENT) return false
    if (matrix.retryable) {
        Text(
            text = "${section}偏好读取失败",
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
        CampusTextButton(label = stringResource(R.string.settings_sec_action_retry), onClick = { retry(matrix) })
    } else {
        Text("正在读取${section}偏好")
    }
    return true
}
