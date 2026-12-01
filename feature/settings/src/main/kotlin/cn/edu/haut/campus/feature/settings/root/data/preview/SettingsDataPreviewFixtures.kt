package cn.edu.haut.campus.feature.settings.root.data.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.settings.root.data.state.SettingsDataUiAction
import cn.edu.haut.campus.feature.settings.root.data.state.SettingsDataUiState
import cn.edu.haut.campus.feature.settings.root.data.ui.SettingsDataSectionContent
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

/**
 * W0-06c 状态矩阵 fixtures。
 *
 * 覆盖统一矩阵：Loading、Empty、Content、Partial、Stale、可重试/不可重试 Error、
 * NeedsPermission、NeedsLogin、Offline、Unsupported。拆分首阶段保留原渲染分支，
 * 状态标记用于截图与后续 neon 状态语义核对。
 */
object SettingsDataPreviewFixtures {
    val loading = SettingsDataUiState(matrix = SettingsUiMatrix.Loading)
    val empty = SettingsDataUiState(matrix = SettingsUiMatrix.Empty)
    val content = SettingsDataUiState(matrix = SettingsUiMatrix.Content)
    val partial = SettingsDataUiState(matrix = SettingsUiMatrix.Partial)
    val stale = SettingsDataUiState(matrix = SettingsUiMatrix.Stale)
    val errorRetryable = SettingsDataUiState(matrix = SettingsUiMatrix.error(retryable = true, message = "预览错误（可重试）"))
    val errorTerminal = SettingsDataUiState(matrix = SettingsUiMatrix.error(retryable = false, message = "预览错误（不可重试）"))
    val needsPermission = SettingsDataUiState(matrix = SettingsUiMatrix.NeedsPermission)
    val needsLogin = SettingsDataUiState(matrix = SettingsUiMatrix.NeedsLogin)
    val offline = SettingsDataUiState(matrix = SettingsUiMatrix.Offline)
    val unsupported = SettingsDataUiState(matrix = SettingsUiMatrix.Unsupported)

    val matrixStates: Map<String, SettingsDataUiState> = linkedMapOf(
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
    val richContent = SettingsDataUiState(
        matrix = SettingsUiMatrix.Content,
        prefs = AppPreferencesState(
            utilitiesEnabled = true,
            libraryNativeEnabled = true,
            librarySeatEnabled = true,
            focusEnabled = true,
            showTodayFocusQuickPill = true,
            autoSyncEnabled = true,
            gpaPrivacyShieldEnabled = true
        )
    )

    val previewNoOpActions: SettingsDataUiAction = object : SettingsDataUiAction {
        override suspend fun setCampusServiceFeatureFlag(
            utilitiesEnabled: Boolean?,
            libraryNativeEnabled: Boolean?,
            librarySeatEnabled: Boolean?,
            focusEnabled: Boolean?,
            showTodayFocusQuickPill: Boolean?,
            timetableInterchangeEnabled: Boolean?
        ) = Unit

        override suspend fun setAutoSyncEnabled(enabled: Boolean) = Unit
        override suspend fun setGpaPrivacyShield(enabled: Boolean) = Unit
        override suspend fun resetOnboardingForGuide() = Unit
        override suspend fun wipeAllPersonalData() = Unit
    }
}

@Preview(showBackground = true, name = "数据隐私-浅色")
@Composable
private fun SettingsDataLightPreview() {
    CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
        SettingsDataSectionContent(
            state = SettingsDataPreviewFixtures.richContent,
            actions = SettingsDataPreviewFixtures.previewNoOpActions,
            onBack = null,
            isHautCampus = true,
            onFeedback = {},
            onRefreshWidgets = {}
        )
    }
}

@Preview(showBackground = true, name = "数据隐私-深色")
@Composable
private fun SettingsDataDarkPreview() {
    CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
        SettingsDataSectionContent(
            state = SettingsDataPreviewFixtures.richContent,
            actions = SettingsDataPreviewFixtures.previewNoOpActions,
            onBack = null,
            isHautCampus = true,
            onFeedback = {},
            onRefreshWidgets = {}
        )
    }
}

@Preview(showBackground = true, fontScale = 2f, name = "数据隐私-200%字号")
@Composable
private fun SettingsDataFont200Preview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
        SettingsDataSectionContent(
            state = SettingsDataPreviewFixtures.richContent,
            actions = SettingsDataPreviewFixtures.previewNoOpActions,
            onBack = null,
            isHautCampus = true,
            onFeedback = {},
            onRefreshWidgets = {}
        )
    }
}
