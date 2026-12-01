package cn.edu.haut.campus.feature.settings.schoolcenter.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.model.CampusId
import cn.edu.haut.campus.core.model.CampusProfile
import cn.edu.haut.campus.core.model.CapabilityEvidence
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.SchoolProfile
import cn.edu.haut.campus.core.model.VerificationLevel
import cn.edu.haut.campus.feature.settings.schoolcenter.state.SchoolCenterUiState
import cn.edu.haut.campus.feature.settings.schoolcenter.ui.SchoolCenterScreenContent
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix
import java.time.ZoneId

/**
 * W0-06c 状态矩阵 fixtures。
 *
 * 覆盖统一矩阵：Loading、Empty、Content、Partial、Stale、可重试/不可重试 Error、
 * NeedsPermission、NeedsLogin、Offline、Unsupported。拆分首阶段保留原渲染分支，
 * 状态标记用于截图与后续 neon 状态语义核对。
 */
object SchoolCenterPreviewFixtures {
    val loading = SchoolCenterUiState(matrix = SettingsUiMatrix.Loading)
    val empty = SchoolCenterUiState(matrix = SettingsUiMatrix.Empty)
    val content = SchoolCenterUiState(matrix = SettingsUiMatrix.Content)
    val partial = SchoolCenterUiState(matrix = SettingsUiMatrix.Partial)
    val stale = SchoolCenterUiState(matrix = SettingsUiMatrix.Stale)
    val errorRetryable = SchoolCenterUiState(matrix = SettingsUiMatrix.error(retryable = true, message = "预览错误（可重试）"))
    val errorTerminal = SchoolCenterUiState(matrix = SettingsUiMatrix.error(retryable = false, message = "预览错误（不可重试）"))
    val needsPermission = SchoolCenterUiState(matrix = SettingsUiMatrix.NeedsPermission)
    val needsLogin = SchoolCenterUiState(matrix = SettingsUiMatrix.NeedsLogin)
    val offline = SchoolCenterUiState(matrix = SettingsUiMatrix.Offline)
    val unsupported = SchoolCenterUiState(matrix = SettingsUiMatrix.Unsupported)

    val matrixStates: Map<String, SchoolCenterUiState> = linkedMapOf(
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

    val previewUnverifiedSchool: SchoolProfile = SchoolProfile(
        id = SchoolId("preview-demo-univ"),
        displayName = "示例理工大学（公开资料包）",
        aliases = listOf("示例理工", "DemoTech"),
        province = "河南省",
        city = "郑州市",
        campuses = listOf(
            CampusProfile(
                id = CampusId("preview-demo-main"),
                name = "示例主校区",
                timeZone = ZoneId.of("Asia/Shanghai"),
                isPrimary = true
            )
        ),
        verification = CapabilityEvidence(
            level = VerificationLevel.UNVERIFIED,
            note = "仅依据公开网页资料整理，尚未经过真实学校账号与设备核验。",
            sourceReference = "https://campus.example/public-guide"
        ),
        officialWebsite = "https://campus.example"
    )

    val previewDirectory: SchoolDirectory = SchoolDirectory.builtIn(
        localOverrides = listOf(previewUnverifiedSchool)
    )

    val richDirectoryContent: SchoolCenterUiState = SchoolCenterUiState(
        matrix = SettingsUiMatrix.Content,
        query = "",
        selectedSchoolId = null
    )

    val richDetailUnverifiedContent: SchoolCenterUiState = SchoolCenterUiState(
        matrix = SettingsUiMatrix.Content,
        selectedSchoolId = SchoolDirectory.HAUT_SCHOOL_ID.value
    )

    val stageNMatrix: Map<String, SchoolCenterUiState> = linkedMapOf(
        "loading" to loading,
        "empty" to empty,
        "content" to richDirectoryContent,
        "partial" to richDirectoryContent.copy(matrix = SettingsUiMatrix.Partial),
        "stale" to richDirectoryContent.copy(matrix = SettingsUiMatrix.Stale),
        "error_retryable" to errorRetryable,
        "error_terminal" to errorTerminal,
        "needs_permission" to needsPermission,
        "needs_login" to needsLogin,
        "offline" to richDirectoryContent.copy(matrix = SettingsUiMatrix.Offline),
        "unsupported" to unsupported
    )
}

@Preview(name = "SchoolCenter Directory Light", showBackground = true)
@Composable
private fun SchoolCenterDirectoryLightPreview() {
    CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
        SchoolCenterScreenContent(
            state = SchoolCenterPreviewFixtures.richDirectoryContent,
            directory = SchoolCenterPreviewFixtures.previewDirectory,
            onBack = {}
        )
    }
}

@Preview(name = "SchoolCenter Directory Dark", showBackground = true)
@Composable
private fun SchoolCenterDirectoryDarkPreview() {
    CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
        SchoolCenterScreenContent(
            state = SchoolCenterPreviewFixtures.richDirectoryContent,
            directory = SchoolCenterPreviewFixtures.previewDirectory,
            onBack = {}
        )
    }
}

@Preview(name = "SchoolCenter Detail 200%", showBackground = true)
@Composable
private fun SchoolCenterDetailFont200Preview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
        SchoolCenterScreenContent(
            state = SchoolCenterPreviewFixtures.richDetailUnverifiedContent,
            directory = SchoolCenterPreviewFixtures.previewDirectory,
            onBack = {}
        )
    }
}
