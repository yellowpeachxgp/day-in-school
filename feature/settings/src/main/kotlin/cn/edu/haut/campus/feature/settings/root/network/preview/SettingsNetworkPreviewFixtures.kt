package cn.edu.haut.campus.feature.settings.root.network.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.model.NetworkProxyConfig
import cn.edu.haut.campus.core.model.ProxyMode
import cn.edu.haut.campus.feature.settings.root.network.state.SettingsNetworkUiState
import cn.edu.haut.campus.feature.settings.root.ui.NetworkProxyAndCloudConfigSection
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

/**
 * W0-06c 状态矩阵 fixtures。
 *
 * 覆盖统一矩阵：Loading、Empty、Content、Partial、Stale、可重试/不可重试 Error、
 * NeedsPermission、NeedsLogin、Offline、Unsupported。拆分首阶段保留原渲染分支，
 * 状态标记用于截图与后续 neon 状态语义核对。
 */
object SettingsNetworkPreviewFixtures {
    val loading = SettingsNetworkUiState(matrix = SettingsUiMatrix.Loading)
    val empty = SettingsNetworkUiState(matrix = SettingsUiMatrix.Empty)
    val content = SettingsNetworkUiState(matrix = SettingsUiMatrix.Content)
    val partial = SettingsNetworkUiState(matrix = SettingsUiMatrix.Partial)
    val stale = SettingsNetworkUiState(matrix = SettingsUiMatrix.Stale)
    val errorRetryable = SettingsNetworkUiState(matrix = SettingsUiMatrix.error(retryable = true, message = "预览错误（可重试）"))
    val errorTerminal = SettingsNetworkUiState(matrix = SettingsUiMatrix.error(retryable = false, message = "预览错误（不可重试）"))
    val needsPermission = SettingsNetworkUiState(matrix = SettingsUiMatrix.NeedsPermission)
    val needsLogin = SettingsNetworkUiState(matrix = SettingsUiMatrix.NeedsLogin)
    val offline = SettingsNetworkUiState(matrix = SettingsUiMatrix.Offline)
    val unsupported = SettingsNetworkUiState(matrix = SettingsUiMatrix.Unsupported)

    val matrixStates: Map<String, SettingsNetworkUiState> = linkedMapOf(
        "loading" to loading,
        "empty" to empty,
        "content" to content,
        "partial" to partial,
        "stale" to stale,
        "error_retryable" to errorRetryable,
        "error_terminal" to errorTerminal,
        "needs_permission" to needsPermission,
        "needs_login" to needsLogin,
        "offline" to offline,
        "unsupported" to unsupported
    )

    // --- 阶段 N 增量富数据夹具（不改动原 W0-06c 符号与 matrixStates） ---
    val richContent = SettingsNetworkUiState(
        matrix = SettingsUiMatrix.Content,
        prefs = AppPreferencesState(
            networkProxyConfig = NetworkProxyConfig(
                mode = ProxyMode.PRESET_MIRROR,
                autoFallbackMirror = true,
                customCloudApiBaseUrl = "https://cloud.campus.example"
            )
        )
    )

    val richCustomProxy = SettingsNetworkUiState(
        matrix = SettingsUiMatrix.Content,
        prefs = AppPreferencesState(
            networkProxyConfig = NetworkProxyConfig(
                mode = ProxyMode.CUSTOM_REVERSE_PROXY,
                customReverseProxyPrefix = "https://mirror.campus.example/",
                customCloudApiBaseUrl = "https://cloud.campus.example"
            )
        )
    )
}

@Preview(showBackground = true, name = "网络线路-浅色")
@Composable
private fun SettingsNetworkLightPreview() {
    CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
        NetworkProxyAndCloudConfigSection(
            proxyConfig = SettingsNetworkPreviewFixtures.richContent.prefs.networkProxyConfig,
            onSaveProxyConfig = {},
            onResetProxyConfig = {},
            matrix = SettingsNetworkPreviewFixtures.richContent.matrix
        )
    }
}

@Preview(showBackground = true, name = "网络线路-深色")
@Composable
private fun SettingsNetworkDarkPreview() {
    CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
        NetworkProxyAndCloudConfigSection(
            proxyConfig = SettingsNetworkPreviewFixtures.richContent.prefs.networkProxyConfig,
            onSaveProxyConfig = {},
            onResetProxyConfig = {},
            matrix = SettingsNetworkPreviewFixtures.richContent.matrix
        )
    }
}

@Preview(showBackground = true, fontScale = 2f, name = "网络线路-200%字号")
@Composable
private fun SettingsNetworkFont200Preview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
        NetworkProxyAndCloudConfigSection(
            proxyConfig = SettingsNetworkPreviewFixtures.richCustomProxy.prefs.networkProxyConfig,
            onSaveProxyConfig = {},
            onResetProxyConfig = {},
            matrix = SettingsNetworkPreviewFixtures.richCustomProxy.matrix
        )
    }
}
