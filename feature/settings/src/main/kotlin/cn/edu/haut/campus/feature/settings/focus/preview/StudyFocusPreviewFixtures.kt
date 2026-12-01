package cn.edu.haut.campus.feature.settings.focus.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.model.FocusSessionDomain
import cn.edu.haut.campus.core.model.FocusSessionStatus
import cn.edu.haut.campus.core.model.ReminderAccuracyMode
import cn.edu.haut.campus.feature.settings.focus.state.StudyFocusUiState
import cn.edu.haut.campus.feature.settings.focus.ui.StudyFocusScreenContent
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

/**
 * W0-06c 状态矩阵 fixtures。
 *
 * 覆盖统一矩阵：Loading、Empty、Content、Partial、Stale、可重试/不可重试 Error、
 * NeedsPermission、NeedsLogin、Offline、Unsupported。拆分首阶段保留原渲染分支，
 * 状态标记用于截图与后续 neon 状态语义核对。
 */
object StudyFocusPreviewFixtures {
    val loading = StudyFocusUiState(matrix = SettingsUiMatrix.Loading)
    val empty = StudyFocusUiState(matrix = SettingsUiMatrix.Empty)
    val content = StudyFocusUiState(matrix = SettingsUiMatrix.Content)
    val partial = StudyFocusUiState(matrix = SettingsUiMatrix.Partial)
    val stale = StudyFocusUiState(matrix = SettingsUiMatrix.Stale)
    val errorRetryable = StudyFocusUiState(matrix = SettingsUiMatrix.error(retryable = true, message = "预览错误（可重试）"))
    val errorTerminal = StudyFocusUiState(matrix = SettingsUiMatrix.error(retryable = false, message = "预览错误（不可重试）"))
    val needsPermission = StudyFocusUiState(matrix = SettingsUiMatrix.NeedsPermission)
    val needsLogin = StudyFocusUiState(matrix = SettingsUiMatrix.NeedsLogin)
    val offline = StudyFocusUiState(matrix = SettingsUiMatrix.Offline)
    val unsupported = StudyFocusUiState(matrix = SettingsUiMatrix.Unsupported)

    val matrixStates: Map<String, StudyFocusUiState> = linkedMapOf(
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

    // --- 阶段 N 增量富数据夹具（不改动原 W0-06c loading/content 与 matrixStates） ---
    private const val FIXED_NOW_MS: Long = 1_764_648_000_000L

    val richContent = StudyFocusUiState(
        matrix = SettingsUiMatrix.Content,
        nowMs = FIXED_NOW_MS,
        customMinutesInput = "25",
        diagnosticSummary = "精确闹钟通道就绪 · 最近一次 10 秒后台测试准时送达",
        completedSessions = listOf(
            FocusSessionDomain(
                id = "focus-preview-1",
                generation = 1,
                durationMinutes = 45,
                startedAtEpochMs = FIXED_NOW_MS - 3_600_000L,
                expectedEndAtEpochMs = FIXED_NOW_MS - 900_000L,
                completedAtEpochMs = FIXED_NOW_MS - 900_000L,
                status = FocusSessionStatus.COMPLETED,
                scheduleMode = ReminderAccuracyMode.EXACT
            ),
            FocusSessionDomain(
                id = "focus-preview-2",
                generation = 1,
                durationMinutes = 25,
                startedAtEpochMs = FIXED_NOW_MS - 7_200_000L,
                expectedEndAtEpochMs = FIXED_NOW_MS - 5_700_000L,
                completedAtEpochMs = FIXED_NOW_MS - 5_700_000L,
                status = FocusSessionStatus.COMPLETED,
                scheduleMode = ReminderAccuracyMode.EXACT
            )
        )
    )

    val richRunning = richContent.copy(
        activeSession = FocusSessionDomain(
            id = "focus-preview-active",
            generation = 1,
            durationMinutes = 25,
            startedAtEpochMs = FIXED_NOW_MS - 420_000L,
            expectedEndAtEpochMs = FIXED_NOW_MS + 1_080_000L,
            status = FocusSessionStatus.RUNNING,
            scheduleMode = ReminderAccuracyMode.EXACT
        )
    )
}

@Preview(showBackground = true, name = "自习专注-进行中浅色")
@Composable
private fun StudyFocusRunningLightPreview() {
    CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
        StudyFocusScreenContent(
            state = StudyFocusPreviewFixtures.richRunning,
            onBack = {}
        )
    }
}

@Preview(showBackground = true, name = "自习专注-记录深色")
@Composable
private fun StudyFocusDarkPreview() {
    CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
        StudyFocusScreenContent(
            state = StudyFocusPreviewFixtures.richContent,
            onBack = {}
        )
    }
}

@Preview(showBackground = true, fontScale = 2f, name = "自习专注-200%字号")
@Composable
private fun StudyFocusFont200Preview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
        StudyFocusScreenContent(
            state = StudyFocusPreviewFixtures.richContent,
            onBack = {}
        )
    }
}
