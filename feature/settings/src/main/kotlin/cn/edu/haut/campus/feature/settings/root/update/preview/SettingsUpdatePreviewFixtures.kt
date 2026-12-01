package cn.edu.haut.campus.feature.settings.root.update.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.academic.GitHubReleaseInfo
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.settings.root.update.state.SettingsUpdateUiState
import cn.edu.haut.campus.feature.settings.root.update.ui.SettingsUpdateSectionContent
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

/**
 * W0-06c 状态矩阵 fixtures。
 *
 * 覆盖统一矩阵：Loading、Empty、Content、Partial、Stale、可重试/不可重试 Error、
 * NeedsPermission、NeedsLogin、Offline、Unsupported。拆分首阶段保留原渲染分支，
 * 状态标记用于截图与后续 neon 状态语义核对。
 */
object SettingsUpdatePreviewFixtures {
    val loading = SettingsUpdateUiState(matrix = SettingsUiMatrix.Loading)
    val empty = SettingsUpdateUiState(matrix = SettingsUiMatrix.Empty)
    val content = SettingsUpdateUiState(matrix = SettingsUiMatrix.Content)
    val partial = SettingsUpdateUiState(matrix = SettingsUiMatrix.Partial)
    val stale = SettingsUpdateUiState(matrix = SettingsUiMatrix.Stale)
    val errorRetryable = SettingsUpdateUiState(matrix = SettingsUiMatrix.error(retryable = true, message = "预览错误（可重试）"))
    val errorTerminal = SettingsUpdateUiState(matrix = SettingsUiMatrix.error(retryable = false, message = "预览错误（不可重试）"))
    val needsPermission = SettingsUpdateUiState(matrix = SettingsUiMatrix.NeedsPermission)
    val needsLogin = SettingsUpdateUiState(matrix = SettingsUiMatrix.NeedsLogin)
    val offline = SettingsUpdateUiState(matrix = SettingsUiMatrix.Offline)
    val unsupported = SettingsUpdateUiState(matrix = SettingsUiMatrix.Unsupported)

    val matrixStates: Map<String, SettingsUpdateUiState> = linkedMapOf(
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
    val sampleRelease = GitHubReleaseInfo(
        tagName = "v0.21.0",
        versionNormalized = "0.21.0",
        releaseTitle = "阶段 N 视觉与无障碍升级",
        changelog = "• 全站接入工大蓝 #053968 设计系统 Token\n• 完善 200% 大字号自适应与 48dp 无障碍热区\n• 统一 10 态矩阵与来源可信徽章",
        publishedAt = "2026-12-01T10:00:00Z",
        htmlUrl = "https://releases.campus.example/v0.21.0",
        apkDownloadUrl = "https://releases.campus.example/v0.21.0/app-release.apk",
        apkFileName = "day-in-school-v0.21.0.apk",
        apkSizeBytes = 24_500_000L,
        hasNewerVersion = true,
        currentVersionNormalized = "0.20.23",
        resolvedViaRoute = "镜像加速线路"
    )

    val richContent = SettingsUpdateUiState(
        matrix = SettingsUiMatrix.Content,
        currentInstalledVersion = "0.20.23",
        releaseInfo = sampleRelease,
        releaseStatusMessage = "发现新版本 v0.21.0，可查看更新日志并下载"
    )

    val richDownloading = richContent.copy(
        isDownloadingApk = true,
        apkDownloadProgress = 0.64f,
        releaseStatusMessage = "正在下载安装包 (64%)..."
    )
}

@Preview(showBackground = true, name = "版本更新-新版本浅色")
@Composable
private fun SettingsUpdateRichLightPreview() {
    CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
        SettingsUpdateSectionContent(state = SettingsUpdatePreviewFixtures.richContent)
    }
}

@Preview(showBackground = true, name = "版本更新-下载中深色")
@Composable
private fun SettingsUpdateDownloadingDarkPreview() {
    CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
        SettingsUpdateSectionContent(state = SettingsUpdatePreviewFixtures.richDownloading)
    }
}

@Preview(showBackground = true, fontScale = 2f, name = "版本更新-200%字号")
@Composable
private fun SettingsUpdateFont200Preview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
        SettingsUpdateSectionContent(state = SettingsUpdatePreviewFixtures.richContent)
    }
}
