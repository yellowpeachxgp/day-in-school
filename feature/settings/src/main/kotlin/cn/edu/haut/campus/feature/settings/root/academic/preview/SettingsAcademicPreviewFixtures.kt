package cn.edu.haut.campus.feature.settings.root.academic.preview

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.database.AppPreferencesState
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.model.CalendarOverride
import cn.edu.haut.campus.core.model.CalendarOverrideType
import cn.edu.haut.campus.core.model.CourseScheduleRule
import cn.edu.haut.campus.core.model.PeriodTime
import cn.edu.haut.campus.core.model.ReminderAccuracyMode
import cn.edu.haut.campus.core.model.ReminderEventType
import cn.edu.haut.campus.core.model.ReminderGlobalConfig
import cn.edu.haut.campus.core.model.ReminderKind
import cn.edu.haut.campus.core.model.ReminderSchedulerState
import cn.edu.haut.campus.core.model.ReminderTaskDomain
import cn.edu.haut.campus.core.model.ReminderTaskStatus
import cn.edu.haut.campus.core.model.Term
import cn.edu.haut.campus.core.reminder.ReconcileReport
import cn.edu.haut.campus.feature.settings.root.academic.state.SettingsAcademicUiAction
import cn.edu.haut.campus.feature.settings.root.academic.state.SettingsAcademicUiState
import cn.edu.haut.campus.feature.settings.root.academic.ui.SettingsAcademicSectionContent
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * W0-06c 状态矩阵 fixtures。
 *
 * 覆盖统一矩阵：Loading、Empty、Content、Partial、Stale、可重试/不可重试 Error、
 * NeedsPermission、NeedsLogin、Offline、Unsupported。拆分首阶段保留原渲染分支，
 * 状态标记用于截图与后续 neon 状态语义核对。
 */
object SettingsAcademicPreviewFixtures {
    val loading = SettingsAcademicUiState(matrix = SettingsUiMatrix.Loading)
    val empty = SettingsAcademicUiState(matrix = SettingsUiMatrix.Empty)
    val content = SettingsAcademicUiState(matrix = SettingsUiMatrix.Content)
    val partial = SettingsAcademicUiState(matrix = SettingsUiMatrix.Partial)
    val stale = SettingsAcademicUiState(matrix = SettingsUiMatrix.Stale)
    val errorRetryable = SettingsAcademicUiState(matrix = SettingsUiMatrix.error(retryable = true, message = "预览错误（可重试）"))
    val errorTerminal = SettingsAcademicUiState(matrix = SettingsUiMatrix.error(retryable = false, message = "预览错误（不可重试）"))
    val needsPermission = SettingsAcademicUiState(matrix = SettingsUiMatrix.NeedsPermission)
    val needsLogin = SettingsAcademicUiState(matrix = SettingsUiMatrix.NeedsLogin)
    val offline = SettingsAcademicUiState(matrix = SettingsUiMatrix.Offline)
    val unsupported = SettingsAcademicUiState(matrix = SettingsUiMatrix.Unsupported)

    val matrixStates: Map<String, SettingsAcademicUiState> = linkedMapOf(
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

    // --- 阶段 N-03 增量富数据夹具（不改既有 11 态空壳符号） ---

    val fixedReferenceDate: LocalDate = LocalDate.of(2026, 3, 18)

    private val fixedNextTriggerMs: Long = Instant.parse("2026-03-19T01:40:00Z").toEpochMilli()

    val sampleTerms: List<Term> = listOf(
        Term(
            id = "2025-2026-2",
            academicYear = "2025-2026",
            termNumber = 2,
            startDate = LocalDate.of(2026, 3, 2),
            weekCount = 20,
            current = true
        ),
        Term(
            id = "2025-2026-1",
            academicYear = "2025-2026",
            termNumber = 1,
            startDate = LocalDate.of(2025, 9, 1),
            weekCount = 20,
            current = false
        )
    )

    val sampleRules: List<CourseScheduleRule> = listOf(
        CourseScheduleRule(
            id = "preview-rule-1",
            courseId = "preview-course-1",
            termId = "2025-2026-2",
            weekday = DayOfWeek.MONDAY,
            startPeriod = 1,
            endPeriod = 2,
            weeks = (1..16).toSet(),
            rawRoom = "示例教学楼 5204"
        ),
        CourseScheduleRule(
            id = "preview-rule-2",
            courseId = "preview-course-2",
            termId = "2025-2026-2",
            weekday = DayOfWeek.WEDNESDAY,
            startPeriod = 3,
            endPeriod = 4,
            weeks = (1..16).toSet(),
            rawRoom = "示例实验楼 B301"
        ),
        CourseScheduleRule(
            id = "preview-rule-3",
            courseId = "preview-course-3",
            termId = "2025-2026-1",
            weekday = DayOfWeek.FRIDAY,
            startPeriod = 5,
            endPeriod = 6,
            weeks = (1..16).toSet(),
            rawRoom = "示例教学楼 3102"
        )
    )

    val samplePeriodTimes: List<PeriodTime> = listOf(
        PeriodTime("pt-1", "haut_lianhuajie_default", 1, LocalTime.of(8, 0), LocalTime.of(8, 45), "上午"),
        PeriodTime("pt-2", "haut_lianhuajie_default", 2, LocalTime.of(8, 55), LocalTime.of(9, 40), "上午"),
        PeriodTime("pt-3", "haut_lianhuajie_default", 3, LocalTime.of(10, 10), LocalTime.of(10, 55), "上午"),
        PeriodTime("pt-4", "haut_lianhuajie_default", 4, LocalTime.of(11, 5), LocalTime.of(11, 50), "上午"),
        PeriodTime("pt-5", "haut_lianhuajie_default", 5, LocalTime.of(14, 30), LocalTime.of(15, 15), "下午"),
        PeriodTime("pt-6", "haut_lianhuajie_default", 6, LocalTime.of(15, 25), LocalTime.of(16, 10), "下午")
    )

    val sampleCalendarOverrides: List<CalendarOverride> = listOf(
        CalendarOverride(
            id = "ov-holiday-1",
            termId = "2025-2026-2",
            date = LocalDate.of(2026, 4, 4),
            overrideType = CalendarOverrideType.HOLIDAY_NO_CLASS,
            title = "清明节停课"
        ),
        CalendarOverride(
            id = "ov-makeup-2",
            termId = "2025-2026-2",
            date = LocalDate.of(2026, 5, 9),
            overrideType = CalendarOverrideType.MAKEUP_FOLLOW_DATE,
            followDate = LocalDate.of(2026, 5, 4),
            title = "五一调休补课"
        )
    )

    val sampleReminderTasks: List<ReminderTaskDomain> = listOf(
        ReminderTaskDomain(
            id = "preview-task-1",
            taskKey = "preview-task-key-1",
            eventKey = "preview-event-1",
            eventType = ReminderEventType.CLASS,
            reminderKind = ReminderKind.CLASS_BEFORE,
            eventRevision = "r1",
            policyRevision = "p1",
            eventStartAtEpochMs = fixedNextTriggerMs + 1_200_000L,
            originalScheduledAtEpochMs = fixedNextTriggerMs,
            scheduledAtEpochMs = fixedNextTriggerMs,
            status = ReminderTaskStatus.PENDING,
            schedulerState = ReminderSchedulerState.SCHEDULED,
            generation = 1,
            snoozeCount = 0,
            maxSnoozes = 2,
            scheduleMode = ReminderAccuracyMode.EXACT,
            createdAtEpochMs = fixedNextTriggerMs - 3_600_000L,
            updatedAtEpochMs = fixedNextTriggerMs - 3_600_000L
        )
    )

    val samplePrefs: AppPreferencesState = AppPreferencesState(
        timetableInterchangeEnabled = true,
        widgetDefaultCompact = false,
        widgetDefaultPrivacyMode = false,
        reminderConfig = ReminderGlobalConfig(
            enabled = true,
            classLeadMinutes = 20,
            classSnoozeMaxCount = 2,
            examDayBeforeEnabled = true,
            examHourBeforeEnabled = true,
            preciseReminderPreferred = true,
            lockscreenPrivate = true
        ),
        lastReminderReconcileSummary = "已安排 4 项本机课前提醒",
        reminderDiagnosticLogs = listOf(
            "03-18 07:30 重建提醒完成：精确闹钟 4 项",
            "03-17 21:00 同步校历后自动刷新提醒队列"
        )
    )

    val richContent = SettingsAcademicUiState(
        matrix = SettingsUiMatrix.Content,
        terms = sampleTerms,
        currentTerm = sampleTerms.first(),
        rules = sampleRules,
        periodTimes = samplePeriodTimes,
        calendarOverrides = sampleCalendarOverrides,
        prefs = samplePrefs,
        activeReminderTasks = sampleReminderTasks
    )

    val richLoading = richContent.copy(matrix = SettingsUiMatrix.Loading)
    val richEmpty = SettingsAcademicUiState(matrix = SettingsUiMatrix.Empty)
    val richPartial = richContent.copy(matrix = SettingsUiMatrix.Partial)
    val richStale = richContent.copy(matrix = SettingsUiMatrix.Stale)
    val richErrorRetryable = richContent.copy(matrix = SettingsUiMatrix.error(retryable = true, message = "本机提醒队列暂时读取失败，可重试刷新"))
    val richErrorTerminal = richContent.copy(matrix = SettingsUiMatrix.error(retryable = false, message = "本地作息配置损坏，请前往导入入口重建"))
    val richNeedsPermission = richContent.copy(matrix = SettingsUiMatrix.NeedsPermission)
    val richNeedsLogin = richContent.copy(matrix = SettingsUiMatrix.NeedsLogin)
    val richOfflineCached = richContent.copy(matrix = SettingsUiMatrix.Offline)
    val richOfflineEmpty = SettingsAcademicUiState(matrix = SettingsUiMatrix.Offline)
    val richUnsupported = richContent.copy(matrix = SettingsUiMatrix.Unsupported)

    val stageNRichMatrix: Map<String, SettingsAcademicUiState> = linkedMapOf(
        "loading" to richLoading,
        "empty" to richEmpty,
        "content" to richContent,
        "partial" to richPartial,
        "stale" to richStale,
        "error_retryable" to richErrorRetryable,
        "error_terminal" to richErrorTerminal,
        "needs_permission" to richNeedsPermission,
        "needs_login" to richNeedsLogin,
        "offline_cached" to richOfflineCached,
        "offline_empty" to richOfflineEmpty,
        "unsupported" to richUnsupported
    )
}

internal object NoOpSettingsAcademicActions : SettingsAcademicUiAction {
    override suspend fun selectCurrentTerm(termId: String) = Unit
    override suspend fun deleteCalendarOverride(overrideId: String) = Unit
    override suspend fun saveCalendarOverride(override: CalendarOverride) = Unit
    override suspend fun updatePeriodTime(periodTime: PeriodTime) = Unit
    override suspend fun updateAllWidgetDefaults(compact: Boolean?, privacyMode: Boolean?) = Unit
    override suspend fun updateReminderGlobalConfig(transform: (ReminderGlobalConfig) -> ReminderGlobalConfig) = Unit
    override suspend fun reconcileNow(
        reason: String,
        forceRescheduleAlarms: Boolean,
        now: Instant
    ): ReconcileReport = ReconcileReport(
        reason = reason,
        activeScheduledCount = 4,
        exactScheduledCount = 4,
        inexactScheduledCount = 0,
        cancelledCount = 0,
        nextTriggerEpochMs = null
    )
    override suspend fun triggerTestReminder(): Boolean = true
}

@Composable
internal fun SettingsAcademicPreviewHost(
    state: SettingsAcademicUiState,
    darkTheme: Boolean = false,
    fontScale: Float = 1f,
    reduceMotion: Boolean = true,
    actions: SettingsAcademicUiAction = NoOpSettingsAcademicActions
) {
    CampusPreviewHarness(
        darkTheme = darkTheme,
        fontScale = fontScale,
        reduceMotion = reduceMotion
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Lg)
        ) {
            SettingsAcademicSectionContent(
                state = state,
                actions = actions,
                onNavigateToImporter = {},
                onFeedback = {},
                onRefreshWidgets = {},
                referenceDate = SettingsAcademicPreviewFixtures.fixedReferenceDate
            )
        }
    }
}

@Preview(name = "Settings Academic Content Light", showBackground = true, widthDp = 393, heightDp = 1200)
@Composable
private fun SettingsAcademicContentLightPreview() {
    SettingsAcademicPreviewHost(state = SettingsAcademicPreviewFixtures.richContent, darkTheme = false)
}

@Preview(name = "Settings Academic Content Dark", showBackground = true, widthDp = 393, heightDp = 1200)
@Composable
private fun SettingsAcademicContentDarkPreview() {
    SettingsAcademicPreviewHost(state = SettingsAcademicPreviewFixtures.richContent, darkTheme = true)
}

@Preview(name = "Settings Academic Content 200% Font", showBackground = true, widthDp = 393, heightDp = 1600)
@Composable
private fun SettingsAcademicContentFont200Preview() {
    SettingsAcademicPreviewHost(state = SettingsAcademicPreviewFixtures.richContent, fontScale = 2f)
}

@Preview(name = "Settings Academic Loading Static", showBackground = true, widthDp = 393, heightDp = 600)
@Composable
private fun SettingsAcademicLoadingPreview() {
    SettingsAcademicPreviewHost(state = SettingsAcademicPreviewFixtures.richLoading)
}

@Preview(name = "Settings Academic Stale Dark", showBackground = true, widthDp = 393, heightDp = 1200)
@Composable
private fun SettingsAcademicStaleDarkPreview() {
    SettingsAcademicPreviewHost(state = SettingsAcademicPreviewFixtures.richStale, darkTheme = true)
}
