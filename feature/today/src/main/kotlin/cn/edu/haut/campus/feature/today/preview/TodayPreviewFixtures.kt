package cn.edu.haut.campus.feature.today.preview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.designsystem.HautCampusTheme
import cn.edu.haut.campus.core.designsystem.PresetThemePalette
import cn.edu.haut.campus.core.designsystem.UiDesignStyle
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.model.AccountId
import cn.edu.haut.campus.core.model.Course
import cn.edu.haut.campus.core.model.CourseScheduleRule
import cn.edu.haut.campus.core.model.DataProvenance
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import cn.edu.haut.campus.core.model.PeriodTime
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.Term
import cn.edu.haut.campus.core.timeline.CourseScheduleTimelineSnapshot
import cn.edu.haut.campus.core.timeline.CourseTimelineProjection
import cn.edu.haut.campus.core.timeline.TimeWindow
import cn.edu.haut.campus.feature.today.state.TodayScreenStatus
import cn.edu.haut.campus.feature.today.state.TodayUiAction
import cn.edu.haut.campus.feature.today.state.TodayUiState
import cn.edu.haut.campus.feature.today.ui.LocalTodayClock
import cn.edu.haut.campus.feature.today.ui.TodayClock
import cn.edu.haut.campus.feature.today.ui.TodayScreen
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/** 今日页完整状态矩阵 fixtures；不使用真实学生、课程代码或账号数据。 */
object TodayPreviewFixtures {
    val fixedNow: ZonedDateTime = ZonedDateTime.of(2026, 1, 7, 8, 0, 0, 0, HAUT_ZONE_ID)

    private val previewTerm = Term(
        id = "2025-2026-1",
        academicYear = "2025-2026",
        termNumber = 1,
        startDate = LocalDate.of(2026, 1, 5),
        weekCount = 20,
        current = true
    )

    private fun period(no: Int, start: LocalTime, end: LocalTime) = PeriodTime(
        id = "preview-period-" + no,
        timeTableId = previewTerm.timeTableId,
        periodNo = no,
        startLocalTime = start,
        endLocalTime = end
    )

    private val previewPeriodTimes = listOf(
        period(1, LocalTime.of(8, 30), LocalTime.of(9, 15)),
        period(2, LocalTime.of(9, 20), LocalTime.of(10, 5)),
        period(3, LocalTime.of(10, 25), LocalTime.of(11, 10)),
        period(4, LocalTime.of(11, 15), LocalTime.of(12, 0)),
        period(5, LocalTime.of(14, 0), LocalTime.of(14, 45)),
        period(6, LocalTime.of(14, 50), LocalTime.of(15, 35)),
        period(7, LocalTime.of(15, 55), LocalTime.of(16, 40)),
        period(8, LocalTime.of(16, 45), LocalTime.of(17, 30)),
        period(9, LocalTime.of(19, 0), LocalTime.of(19, 45)),
        period(10, LocalTime.of(19, 50), LocalTime.of(20, 35))
    )

    private val previewCourse = Course(
        id = "preview-course-math",
        name = "示例高等数学",
        teacher = "示例教师",
        colorArgb = 0xFF0072BC
    )

    private val previewRule = CourseScheduleRule(
        id = "preview-rule-math-wed",
        courseId = previewCourse.id,
        termId = previewTerm.id,
        weekday = DayOfWeek.WEDNESDAY,
        startPeriod = 1,
        endPeriod = 2,
        weeks = (1..16).toSet(),
        rawRoom = "示例教学楼 A101"
    )

    private val previewScope = SchoolAccountScope(
        schoolId = SchoolId("preview-school"),
        accountId = AccountId("preview-account"),
        profileId = ProfileId("preview-profile")
    )

    /**
     * 截图 fixture 与运行期同一路径：先投影 Timeline 事件，再由 UI 还原课程。
     * periodTimes 为空的状态必须重新投影为 UNCERTAIN，不能复用精确时间事件。
     */
    private fun TodayUiState.withPreviewTimelineEvents(): TodayUiState {
        val activeTerm = currentTerm ?: return copy(timelineEvents = emptyList())
        val window = TimeWindow(
            start = activeTerm.startDate.minusDays(7).atStartOfDay(HAUT_ZONE_ID).toInstant(),
            end = activeTerm.startDate.plusWeeks(activeTerm.weekCount.toLong()).plusDays(22)
                .atStartOfDay(HAUT_ZONE_ID).toInstant()
        )
        val snapshot = CourseScheduleTimelineSnapshot(
            zone = HAUT_ZONE_ID,
            provenance = DataProvenance(
                providerId = "preview.fixture",
                schoolId = previewScope.schoolId,
                accountId = previewScope.accountId,
                sourceSystem = "screenshot-fixture"
            ),
            revision = 1L,
            terms = listOf(activeTerm),
            courses = courses,
            rules = scheduleRules,
            periodTimes = periodTimes,
            calendarOverrides = calendarOverrides,
            occurrenceOverrides = occurrenceOverrides
        )
        return copy(
            timelineEvents = CourseTimelineProjection.projectAll(
                snapshot = snapshot,
                scope = previewScope,
                window = window
            )
        )
    }

    private val contentState = TodayUiState(
        preferencesLoaded = true,
        status = TodayScreenStatus.CONTENT,
        terms = listOf(previewTerm),
        currentTerm = previewTerm,
        courses = listOf(previewCourse),
        scheduleRules = listOf(previewRule),
        periodTimes = previewPeriodTimes
    ).withPreviewTimelineEvents()

    private val emptyState = TodayUiState(
        preferencesLoaded = true,
        status = TodayScreenStatus.EMPTY,
        terms = listOf(previewTerm),
        currentTerm = previewTerm
    )

    /** 统一矩阵：Loading/Empty/Content/Partial/Stale/Error×2/NeedsPermission/NeedsLogin/Offline/Unsupported。 */
    val states: Map<TodayScreenStatus, TodayUiState> = mapOf(
        TodayScreenStatus.LOADING to emptyState.copy(status = TodayScreenStatus.LOADING),
        TodayScreenStatus.EMPTY to emptyState,
        TodayScreenStatus.CONTENT to contentState,
        TodayScreenStatus.PARTIAL to contentState.copy(
            status = TodayScreenStatus.PARTIAL,
            periodTimes = emptyList()
        ).withPreviewTimelineEvents(),
        TodayScreenStatus.STALE to contentState.copy(status = TodayScreenStatus.STALE).withPreviewTimelineEvents(),
        TodayScreenStatus.ERROR_RETRYABLE to emptyState.copy(status = TodayScreenStatus.ERROR_RETRYABLE),
        TodayScreenStatus.ERROR_TERMINAL to emptyState.copy(status = TodayScreenStatus.ERROR_TERMINAL),
        TodayScreenStatus.NEEDS_PERMISSION to emptyState.copy(status = TodayScreenStatus.NEEDS_PERMISSION),
        TodayScreenStatus.NEEDS_LOGIN to emptyState.copy(status = TodayScreenStatus.NEEDS_LOGIN),
        TodayScreenStatus.OFFLINE to contentState.copy(status = TodayScreenStatus.OFFLINE).withPreviewTimelineEvents(),
        TodayScreenStatus.UNSUPPORTED to emptyState.copy(status = TodayScreenStatus.UNSUPPORTED)
    )

    fun stateFor(status: TodayScreenStatus): TodayUiState = states.getValue(status)
}

@Composable
internal fun TodayPreviewHarness(state: TodayUiState) {
    CompositionLocalProvider(
        LocalTodayClock provides TodayClock { TodayPreviewFixtures.fixedNow }
    ) {
        HautCampusTheme(
            darkTheme = false,
            themeMode = "LIGHT",
            uiDesignStyleKey = "FLUTTER_M3",
            dynamicColor = false,
            themePaletteKey = "HAUT_BLUE"
        ) {
            TodayScreen(state = state, onAction = {})
        }
    }
}

@Preview(name = "Today Content", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun TodayContentPreview() {
    TodayPreviewHarness(TodayPreviewFixtures.stateFor(TodayScreenStatus.CONTENT))
}

@Preview(name = "Today Empty", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun TodayEmptyPreview() {
    TodayPreviewHarness(TodayPreviewFixtures.stateFor(TodayScreenStatus.EMPTY))
}

@Preview(name = "Today Retryable Error", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun TodayErrorPreview() {
    TodayPreviewHarness(TodayPreviewFixtures.stateFor(TodayScreenStatus.ERROR_RETRYABLE))
}

/** 阶段 N 统一承载壳：支持深浅色、200% 字号、减少动画与 4 套设计风格（不改动既有 TodayPreviewHarness）。 */
@Composable
internal fun TodayStageNPreviewHarness(
    state: TodayUiState,
    darkTheme: Boolean = false,
    fontScale: Float = 1f,
    reduceMotion: Boolean = true,
    uiDesignStyleKey: String = UiDesignStyle.FLUTTER_M3.key,
    themePaletteKey: String = PresetThemePalette.HAUT_BLUE.key,
    onAction: (TodayUiAction) -> Unit = {}
) {
    CompositionLocalProvider(
        LocalTodayClock provides TodayClock { TodayPreviewFixtures.fixedNow }
    ) {
        CampusPreviewHarness(
            darkTheme = darkTheme,
            fontScale = fontScale,
            reduceMotion = reduceMotion,
            uiDesignStyleKey = uiDesignStyleKey,
            themePaletteKey = themePaletteKey
        ) {
            TodayScreen(state = state, onAction = onAction)
        }
    }
}

@Preview(name = "Today Content Dark", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun TodayContentDarkPreview() {
    TodayStageNPreviewHarness(
        state = TodayPreviewFixtures.stateFor(TodayScreenStatus.CONTENT),
        darkTheme = true
    )
}

@Preview(name = "Today Content 200%", showBackground = true, widthDp = 393, heightDp = 1200)
@Composable
private fun TodayContentFont200Preview() {
    TodayStageNPreviewHarness(
        state = TodayPreviewFixtures.stateFor(TodayScreenStatus.CONTENT),
        fontScale = 2f
    )
}

@Preview(name = "Today Liquid Glass Dark", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun TodayLiquidGlassDarkPreview() {
    TodayStageNPreviewHarness(
        state = TodayPreviewFixtures.stateFor(TodayScreenStatus.CONTENT),
        darkTheme = true,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    )
}

@Preview(name = "Today Stale", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun TodayStalePreview() {
    TodayStageNPreviewHarness(TodayPreviewFixtures.stateFor(TodayScreenStatus.STALE))
}

@Preview(name = "Today Offline", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun TodayOfflinePreview() {
    TodayStageNPreviewHarness(TodayPreviewFixtures.stateFor(TodayScreenStatus.OFFLINE))
}

@Preview(name = "Today Partial", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun TodayPartialPreview() {
    TodayStageNPreviewHarness(TodayPreviewFixtures.stateFor(TodayScreenStatus.PARTIAL))
}

@Preview(name = "Today Loading", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun TodayLoadingPreview() {
    TodayStageNPreviewHarness(TodayPreviewFixtures.stateFor(TodayScreenStatus.LOADING))
}

@Preview(name = "Today Needs Login", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun TodayNeedsLoginPreview() {
    TodayStageNPreviewHarness(TodayPreviewFixtures.stateFor(TodayScreenStatus.NEEDS_LOGIN))
}

@Preview(name = "Today Unsupported", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun TodayUnsupportedPreview() {
    TodayStageNPreviewHarness(TodayPreviewFixtures.stateFor(TodayScreenStatus.UNSUPPORTED))
}
