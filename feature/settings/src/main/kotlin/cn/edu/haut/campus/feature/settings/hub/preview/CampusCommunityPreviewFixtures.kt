package cn.edu.haut.campus.feature.settings.hub.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.model.CampusCommunityCloudCatalog
import cn.edu.haut.campus.core.model.StudentProfile
import cn.edu.haut.campus.feature.settings.hub.state.CampusCommunityUiAction
import cn.edu.haut.campus.feature.settings.hub.state.CampusCommunityUiState
import cn.edu.haut.campus.feature.settings.hub.ui.CampusCommunityScreenContent
import cn.edu.haut.campus.feature.settings.hub.ui.CampusHospitalPharmacyDialog
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

/**
 * W0-06c 状态矩阵 fixtures。
 *
 * 覆盖统一矩阵：Loading、Empty、Content、Partial、Stale、可重试/不可重试 Error、
 * NeedsPermission、NeedsLogin、Offline、Unsupported。拆分首阶段保留原渲染分支，
 * 状态标记用于截图与后续 neon 状态语义核对。
 */
object CampusCommunityPreviewFixtures {
    val loading = CampusCommunityUiState(matrix = SettingsUiMatrix.Loading)
    val empty = CampusCommunityUiState(matrix = SettingsUiMatrix.Empty)
    val content = CampusCommunityUiState(matrix = SettingsUiMatrix.Content)
    val partial = CampusCommunityUiState(matrix = SettingsUiMatrix.Partial)
    val stale = CampusCommunityUiState(matrix = SettingsUiMatrix.Stale)
    val errorRetryable = CampusCommunityUiState(matrix = SettingsUiMatrix.error(retryable = true, message = "预览错误（可重试）"))
    val errorTerminal = CampusCommunityUiState(matrix = SettingsUiMatrix.error(retryable = false, message = "预览错误（不可重试）"))
    val needsPermission = CampusCommunityUiState(matrix = SettingsUiMatrix.NeedsPermission)
    val needsLogin = CampusCommunityUiState(matrix = SettingsUiMatrix.NeedsLogin)
    val offline = CampusCommunityUiState(matrix = SettingsUiMatrix.Offline)
    val unsupported = CampusCommunityUiState(matrix = SettingsUiMatrix.Unsupported)

    val matrixStates: Map<String, CampusCommunityUiState> = linkedMapOf(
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

    // --- 阶段 N 增量富数据夹具与三套预览（不改动上方既有符号） ---

    val sampleStudentProfile = StudentProfile(
        id = "preview_student_community",
        schoolId = "haut",
        displayName = "示例同学",
        major = "计算机科学与技术",
        enrollmentYear = 2024
    )

    val richCatalog = CampusCommunityCloudCatalog(
        updatedAtIso = "2026-09-01T08:00:00Z"
    )

    val richContent = CampusCommunityUiState(
        matrix = SettingsUiMatrix.Content,
        prefs = AppPreferencesState(
            campusCommunityCatalog = richCatalog
        ),
        studentProfile = sampleStudentProfile
    )

    val stageNMatrix: Map<String, CampusCommunityUiState> = linkedMapOf(
        "loading" to richContent.copy(matrix = SettingsUiMatrix.Loading),
        "empty" to CampusCommunityUiState(
            matrix = SettingsUiMatrix.Empty,
            prefs = AppPreferencesState(
                campusCommunityCatalog = richCatalog.copy(clubs = emptyList(), competitions = emptyList())
            ),
            studentProfile = sampleStudentProfile
        ),
        "content" to richContent,
        "partial" to richContent.copy(matrix = SettingsUiMatrix.Partial),
        "stale" to richContent.copy(matrix = SettingsUiMatrix.Stale),
        "error_retryable" to richContent.copy(
            matrix = SettingsUiMatrix.error(retryable = true, message = "网络波动导致目录同步失败，请点击重试")
        ),
        "error_terminal" to richContent.copy(
            matrix = SettingsUiMatrix.error(retryable = false, message = "本地目录格式异常，请稍后重新进入")
        ),
        "needs_permission" to richContent.copy(matrix = SettingsUiMatrix.NeedsPermission),
        "needs_login" to richContent.copy(matrix = SettingsUiMatrix.NeedsLogin),
        "offline" to richContent.copy(matrix = SettingsUiMatrix.Offline),
        "unsupported" to richContent.copy(matrix = SettingsUiMatrix.Unsupported)
    )

    val previewActions: CampusCommunityUiAction = object : CampusCommunityUiAction {
        override suspend fun refreshCampusCommunityContent(): Result<CampusCommunityCloudCatalog> =
            Result.success(richCatalog)

        override suspend fun saveCustomClubGroupNumber(clubId: String, groupNumber: String) = Unit

        override suspend fun saveCustomChannelUrl(channelId: String, inviteUrl: String) = Unit
    }
}

@Preview(name = "CampusCommunity Light")
@Composable
private fun CampusCommunityLightPreview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 1f, reduceMotion = true) {
        CampusCommunityScreenContent(
            state = CampusCommunityPreviewFixtures.richContent,
            actions = CampusCommunityPreviewFixtures.previewActions,
            onBack = {}
        )
    }
}

@Preview(name = "CampusCommunity Dark")
@Composable
private fun CampusCommunityDarkPreview() {
    CampusPreviewHarness(darkTheme = true, fontScale = 1f, reduceMotion = true) {
        CampusCommunityScreenContent(
            state = CampusCommunityPreviewFixtures.richContent,
            actions = CampusCommunityPreviewFixtures.previewActions,
            onBack = {}
        )
    }
}

@Preview(name = "CampusCommunity Font200")
@Composable
private fun CampusCommunityFont200Preview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 2.0f, reduceMotion = true) {
        CampusCommunityScreenContent(
            state = CampusCommunityPreviewFixtures.richContent,
            actions = CampusCommunityPreviewFixtures.previewActions,
            onBack = {}
        )
    }
}

@Preview(name = "HospitalPharmacyDialog Light")
@Composable
private fun HospitalPharmacyDialogLightPreview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 1f, reduceMotion = true) {
        CampusHospitalPharmacyDialog(
            onDismiss = {},
            onOpenUrl = { _, _ -> }
        )
    }
}
