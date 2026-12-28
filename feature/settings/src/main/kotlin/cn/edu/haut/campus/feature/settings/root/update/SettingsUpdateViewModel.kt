package cn.edu.haut.campus.feature.settings.root.update

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import cn.edu.haut.campus.core.academic.GitHubReleaseInfo
import cn.edu.haut.campus.core.academic.GitHubReleaseUpdater
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.model.NetworkProxyConfig
import cn.edu.haut.campus.core.model.ProxyMode
import cn.edu.haut.campus.feature.settings.root.update.state.SettingsUpdateUiAction
import cn.edu.haut.campus.feature.settings.root.update.state.SettingsUpdateUiState
import cn.edu.haut.campus.feature.settings.state.SettingsPreferencesReader
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix
import cn.edu.haut.campus.feature.settings.state.resetTransientForExit
import java.io.File
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** 版本更新分区状态 holder；只属于设置根页的更新卡片，不承担整页聚合。 */
class SettingsUpdateViewModel(
    private val repository: CampusRepository,
    private val currentInstalledVersion: String,
    private val apkDownloader: suspend (GitHubReleaseInfo, NetworkProxyConfig, (Long, Long) -> Unit) -> Result<File>,
    private val apkInstaller: (File) -> Result<Boolean>,
    private val releaseChecker: suspend (String, NetworkProxyConfig) -> Result<GitHubReleaseInfo> = { currentVersionName, proxyConfig ->
        GitHubReleaseUpdater.checkLatestRelease(
            currentVersionName = currentVersionName,
            proxyConfig = proxyConfig
        )
    }
) : ViewModel() {
    private val mutableUiState = MutableStateFlow(
        SettingsUpdateUiState(matrix = SettingsUiMatrix.Loading, currentInstalledVersion = currentInstalledVersion)
    )
    val uiState: StateFlow<SettingsUpdateUiState> = mutableUiState.asStateFlow()
    private var checkJob: Job? = null
    private var autoCheckJob: Job? = null
    private var downloadJob: Job? = null
    private var transientEpoch: Long = 0L
    private var lastAutoCheckKey: Pair<ProxyMode, String?>? = null

    internal val preferences = SettingsPreferencesReader(repository, viewModelScope) { matrix, prefs ->
        if (prefs == null) {
            lastAutoCheckKey = null
            resetTransientStateOnExit()
            mutableUiState.value = SettingsUpdateUiState(matrix = matrix, currentInstalledVersion = currentInstalledVersion)
        } else {
            val key = prefs.networkProxyConfig.releaseCheckKey()
            if (key == lastAutoCheckKey) {
                mutableUiState.update { it.copy(matrix = matrix, prefs = prefs) }
            } else {
                lastAutoCheckKey = key
                cancelReleaseChecks()
                // 新线路和检查状态一起发布，避免沿用旧版本、提示或弹窗。下载有独立的生命周期。
                mutableUiState.update {
                    it.copy(
                        matrix = matrix,
                        prefs = prefs,
                        isCheckingRelease = true,
                        releaseInfo = null,
                        releaseStatusMessage = if (it.isDownloadingApk) it.releaseStatusMessage else null,
                        showReleaseNotesDialog = false
                    )
                }
                autoCheckJob = viewModelScope.launch {
                    runReleaseCheck(manual = false, proxyConfig = prefs.networkProxyConfig)
                }
            }
        }
    }

    fun onAction(action: SettingsUpdateUiAction) {
        if (!preferences.accepts(uiState.value.matrix)) return
        when (action) {
            is SettingsUpdateUiAction.SetAutoCheckUpdateEnabled -> viewModelScope.launch {
                repository.campusServicesRepository.setAutoCheckUpdateEnabled(action.enabled)
            }
            SettingsUpdateUiAction.CheckNow -> checkLatestRelease(manual = true)
            SettingsUpdateUiAction.DownloadOrInstall -> downloadOrInstall()
            SettingsUpdateUiAction.ShowReleaseNotes -> mutableUiState.update { it.copy(showReleaseNotesDialog = true) }
            SettingsUpdateUiAction.HideReleaseNotes -> mutableUiState.update { it.copy(showReleaseNotesDialog = false) }
        }
    }

    private fun updateIfCurrent(
        epoch: Long,
        transform: (SettingsUpdateUiState) -> SettingsUpdateUiState
    ) {
        if (epoch == transientEpoch) {
            mutableUiState.update(transform)
        }
    }

    private fun cancelReleaseChecks() {
        checkJob?.cancel()
        autoCheckJob?.cancel()
        checkJob = null
        autoCheckJob = null
    }

    private fun checkLatestRelease(manual: Boolean) {
        if (mutableUiState.value.isCheckingRelease) return
        val proxyConfig = mutableUiState.value.prefs.networkProxyConfig
        checkJob = viewModelScope.launch {
            runReleaseCheck(manual = manual, proxyConfig = proxyConfig)
        }
    }

    private suspend fun runReleaseCheck(manual: Boolean, proxyConfig: NetworkProxyConfig) {
        val epoch = transientEpoch
        updateIfCurrent(epoch) {
            it.copy(
                isCheckingRelease = true,
                releaseStatusMessage = if (manual) {
                    "正在通过「" + proxyConfig.statusSummaryLabel() + "」检查更新..."
                } else {
                    it.releaseStatusMessage
                }
            )
        }
        val checkRes = releaseChecker(currentInstalledVersion, proxyConfig)
        // 检查器可能在取消后仍然返回。即使切回同一线路，旧作业也不能结束新检查。
        if (!currentCoroutineContext().isActive) return
        checkRes.onSuccess { info ->
            updateIfCurrent(epoch) {
                it.copy(
                    isCheckingRelease = false,
                    releaseInfo = info,
                    showReleaseNotesDialog = if (manual) true else it.showReleaseNotesDialog,
                    releaseStatusMessage = if (info.hasNewerVersion) {
                        if (manual) {
                            "发现新版本 " + info.tagName + "（" + info.resolvedViaRoute + "），点击右侧按钮下载安装。"
                        } else {
                            "发现新版本 " + info.tagName
                        }
                    } else if (manual) {
                        "当前 v" + currentInstalledVersion + " 已是最新版本（" + info.resolvedViaRoute + "）。"
                    } else {
                        "当前已是最新版本（v" + currentInstalledVersion + "）"
                    }
                )
            }
        }.onFailure { err ->
            updateIfCurrent(epoch) {
                it.copy(
                    isCheckingRelease = false,
                    releaseStatusMessage = if (manual) {
                        "检查失败：" + (err.message ?: "请尝试在上方切换加速镜像或代理")
                    } else it.releaseStatusMessage
                )
            }
        }
    }

    private fun downloadOrInstall() {
        val readyFile = mutableUiState.value.downloadedApkFile
        if (readyFile != null && readyFile.exists()) {
            val result = apkInstaller(readyFile)
            result.onSuccess { installed ->
                mutableUiState.update {
                    it.copy(
                        releaseStatusMessage = if (installed) {
                            "已打开安装界面，请确认安装。"
                        } else {
                            "请先允许「安装未知应用」后再点击安装。"
                        }
                    )
                }
            }.onFailure { err ->
                mutableUiState.update { it.copy(releaseStatusMessage = "无法打开安装器：" + err.message) }
            }
            return
        }
        if (mutableUiState.value.isDownloadingApk) return
        val epoch = transientEpoch
        val source = mutableUiState.value.matrix
        downloadJob = viewModelScope.launch {
            // 已取消的调用仍可能返回结果，切档也可能早于分区卸载。
            fun isCurrentDownload() = isActive && epoch == transientEpoch && preferences.accepts(source)

            val proxyConfig = mutableUiState.value.prefs.networkProxyConfig
            updateIfCurrent(epoch) {
                it.copy(
                    isDownloadingApk = true,
                    apkDownloadProgress = 0f,
                    releaseStatusMessage = "正在通过「" + proxyConfig.statusSummaryLabel() + "」获取下载地址..."
                )
            }
            val targetInfo = mutableUiState.value.releaseInfo
                ?: releaseChecker(currentInstalledVersion, proxyConfig).getOrNull()
            if (!isCurrentDownload()) return@launch
            if (targetInfo == null) {
                updateIfCurrent(epoch) {
                    it.copy(
                        isDownloadingApk = false,
                        releaseStatusMessage = "获取版本信息失败，请在上方切换代理线路后重试。"
                    )
                }
                return@launch
            }
            updateIfCurrent(epoch) { it.copy(releaseInfo = targetInfo) }
            val dlRes = apkDownloader(targetInfo, proxyConfig) { dl, total ->
                if (total > 0L) {
                    val progress = dl.toFloat() / total.toFloat()
                    val dlMb = String.format("%.1f", dl / (1024.0 * 1024.0))
                    val totalMb = String.format("%.1f", total / (1024.0 * 1024.0))
                    // 下载器从后台上报，回到本次下载的主线程协程再核对读取来源。
                    launch report@{
                        if (!isCurrentDownload() || !mutableUiState.value.isDownloadingApk) return@report
                        mutableUiState.update {
                            it.copy(
                                apkDownloadProgress = progress,
                                releaseStatusMessage = "正在加速下载 " + targetInfo.tagName + "：" + (progress * 100).toInt() + "% (" + dlMb + " / " + totalMb + " MB)"
                            )
                        }
                    }
                }
            }
            if (!isCurrentDownload()) return@launch
            updateIfCurrent(epoch) { it.copy(isDownloadingApk = false) }
            dlRes.onSuccess { apkFile ->
                updateIfCurrent(epoch) { it.copy(downloadedApkFile = apkFile) }
                if (!isCurrentDownload()) return@onSuccess
                apkInstaller(apkFile).onSuccess { installed ->
                    updateIfCurrent(epoch) {
                        it.copy(
                            releaseStatusMessage = if (installed) {
                                "下载完成，正在打开安装界面。"
                            } else {
                                "下载完成，请允许「安装未知应用」后点击安装。"
                            }
                        )
                    }
                }.onFailure { err ->
                    updateIfCurrent(epoch) { it.copy(releaseStatusMessage = "打开安装失败：" + err.message) }
                }
            }.onFailure { err ->
                updateIfCurrent(epoch) {
                    it.copy(releaseStatusMessage = "下载失败：" + (err.message ?: "请检查网络或切换代理线路"))
                }
            }
        }
    }

    /**
     * 根设置页随底栏离开时调用。拆分前下载协程由 rememberCoroutineScope 取消，
     * 没有任何 singleton service/coordinator 会让它跨组合存活；因此这里取消检查/下载并防止迟到回调复活旧状态。
     */
    fun resetTransientStateOnExit() {
        transientEpoch += 1L
        cancelReleaseChecks()
        downloadJob?.cancel()
        downloadJob = null
        mutableUiState.update { it.resetTransientForExit() }
    }

    override fun onCleared() {
        cancelReleaseChecks()
        downloadJob?.cancel()
        super.onCleared()
    }

    companion object {
        fun factory(
            repository: CampusRepository,
            currentInstalledVersion: String,
            apkDownloader: suspend (GitHubReleaseInfo, NetworkProxyConfig, (Long, Long) -> Unit) -> Result<File>,
            apkInstaller: (File) -> Result<Boolean>,
            releaseChecker: suspend (String, NetworkProxyConfig) -> Result<GitHubReleaseInfo> = { currentVersionName, proxyConfig ->
                GitHubReleaseUpdater.checkLatestRelease(
                    currentVersionName = currentVersionName,
                    proxyConfig = proxyConfig
                )
            }
        ): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                SettingsUpdateViewModel(repository, currentInstalledVersion, apkDownloader, apkInstaller, releaseChecker)
            }
        }
    }
}

/** 只比较版本检查正在使用的线路，忽略云端地址和未启用的代理选项。 */
private fun NetworkProxyConfig.releaseCheckKey() = mode to when (mode) {
    ProxyMode.PRESET_MIRROR -> presetMirrorKey
    ProxyMode.CUSTOM_REVERSE_PROXY -> activeReverseProxyPrefix()
    ProxyMode.HTTP_PROXY, ProxyMode.SOCKS_PROXY -> "${proxyHost.trim()}:$proxyPort"
    ProxyMode.DIRECT -> null
}
