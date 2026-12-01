package cn.edu.haut.campus.feature.settings.emptyclassroom.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.model.Course
import cn.edu.haut.campus.core.model.CourseScheduleRule
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import cn.edu.haut.campus.core.model.PeriodTime
import cn.edu.haut.campus.core.model.Term
import cn.edu.haut.campus.feature.settings.emptyclassroom.state.EmptyClassroomUiState
import cn.edu.haut.campus.feature.settings.emptyclassroom.ui.EmptyClassroomScreenContent
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * W0-06c 状态矩阵 fixtures。
 *
 * 覆盖统一矩阵：Loading、Empty、Content、Partial、Stale、可重试/不可重试 Error、
 * NeedsPermission、NeedsLogin、Offline、Unsupported。拆分首阶段保留原渲染分支，
 * 状态标记用于截图与后续 neon 状态语义核对。
 */
object EmptyClassroomPreviewFixtures {
    val loading = EmptyClassroomUiState(matrix = SettingsUiMatrix.Loading)
    val empty = EmptyClassroomUiState(matrix = SettingsUiMatrix.Empty)
    val content = EmptyClassroomUiState(matrix = SettingsUiMatrix.Content)
    val partial = EmptyClassroomUiState(matrix = SettingsUiMatrix.Partial)
    val stale = EmptyClassroomUiState(matrix = SettingsUiMatrix.Stale)
    val errorRetryable = EmptyClassroomUiState(matrix = SettingsUiMatrix.error(retryable = true, message = "预览错误（可重试）"))
    val errorTerminal = EmptyClassroomUiState(matrix = SettingsUiMatrix.error(retryable = false, message = "预览错误（不可重试）"))
    val needsPermission = EmptyClassroomUiState(matrix = SettingsUiMatrix.NeedsPermission)
    val needsLogin = EmptyClassroomUiState(matrix = SettingsUiMatrix.NeedsLogin)
    val offline = EmptyClassroomUiState(matrix = SettingsUiMatrix.Offline)
    val unsupported = EmptyClassroomUiState(matrix = SettingsUiMatrix.Unsupported)

    val matrixStates: Map<String, EmptyClassroomUiState> = linkedMapOf(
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

    val fixedNow: ZonedDateTime = ZonedDateTime.of(2026, 3, 18, 9, 10, 0, 0, HAUT_ZONE_ID)

    private val sampleTerm = Term(
        id = "preview-term-2026-2",
        academicYear = "2025-2026",
        termNumber = 2,
        startDate = LocalDate.of(2026, 3, 2),
        weekCount = 20,
        current = true
    )

    private fun samplePeriod(no: Int, start: LocalTime, end: LocalTime) = PeriodTime(
        id = "preview-p-$no",
        timeTableId = sampleTerm.timeTableId,
        periodNo = no,
        startLocalTime = start,
        endLocalTime = end
    )

    private val samplePeriods = listOf(
        samplePeriod(1, LocalTime.of(8, 30), LocalTime.of(9, 15)),
        samplePeriod(2, LocalTime.of(9, 20), LocalTime.of(10, 5)),
        samplePeriod(3, LocalTime.of(10, 25), LocalTime.of(11, 10)),
        samplePeriod(4, LocalTime.of(11, 15), LocalTime.of(12, 0)),
        samplePeriod(5, LocalTime.of(14, 0), LocalTime.of(14, 45)),
        samplePeriod(6, LocalTime.of(14, 50), LocalTime.of(15, 35))
    )

    private val sampleCourse = Course(
        id = "preview-course-1",
        name = "示例线性代数",
        teacher = "示例教师",
        colorArgb = 0xFF053968
    )

    private val sampleRule = CourseScheduleRule(
        id = "preview-rule-1",
        courseId = sampleCourse.id,
        termId = sampleTerm.id,
        weekday = DayOfWeek.WEDNESDAY,
        startPeriod = 1,
        endPeriod = 2,
        weeks = (1..16).toSet(),
        rawRoom = "1101"
    )

    val richContent: EmptyClassroomUiState = EmptyClassroomUiState(
        matrix = SettingsUiMatrix.Content,
        currentTerm = sampleTerm,
        courses = listOf(sampleCourse),
        rules = listOf(sampleRule),
        periodTimes = samplePeriods,
        prefs = AppPreferencesState(selectedCampusId = "lianhuajie")
    )

    val noBasisContent: EmptyClassroomUiState = EmptyClassroomUiState(
        matrix = SettingsUiMatrix.Content,
        prefs = AppPreferencesState(selectedCampusId = "lianhuajie")
    )

    val stageNMatrix: Map<String, EmptyClassroomUiState> = linkedMapOf(
        "loading" to loading,
        "empty" to empty,
        "content" to richContent,
        "partial" to richContent.copy(matrix = SettingsUiMatrix.Partial),
        "stale" to richContent.copy(matrix = SettingsUiMatrix.Stale),
        "error_retryable" to errorRetryable,
        "error_terminal" to errorTerminal,
        "needs_permission" to needsPermission,
        "needs_login" to needsLogin,
        "offline" to richContent.copy(matrix = SettingsUiMatrix.Offline),
        "unsupported" to unsupported
    )
}

@Preview(name = "EmptyClassroom Content Light", showBackground = true)
@Composable
private fun EmptyClassroomContentLightPreview() {
    CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
        EmptyClassroomScreenContent(
            state = EmptyClassroomPreviewFixtures.richContent,
            onNavigateToMapWithRoom = {},
            onBack = {},
            nowProvider = { EmptyClassroomPreviewFixtures.fixedNow }
        )
    }
}

@Preview(name = "EmptyClassroom Content Dark", showBackground = true)
@Composable
private fun EmptyClassroomContentDarkPreview() {
    CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
        EmptyClassroomScreenContent(
            state = EmptyClassroomPreviewFixtures.richContent,
            onNavigateToMapWithRoom = {},
            onBack = {},
            nowProvider = { EmptyClassroomPreviewFixtures.fixedNow }
        )
    }
}

@Preview(name = "EmptyClassroom Content 200%", showBackground = true)
@Composable
private fun EmptyClassroomContentFont200Preview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
        EmptyClassroomScreenContent(
            state = EmptyClassroomPreviewFixtures.richContent,
            onNavigateToMapWithRoom = {},
            onBack = {},
            nowProvider = { EmptyClassroomPreviewFixtures.fixedNow }
        )
    }
}
