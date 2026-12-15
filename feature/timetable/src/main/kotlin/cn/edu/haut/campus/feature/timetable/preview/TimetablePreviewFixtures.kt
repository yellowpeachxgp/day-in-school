package cn.edu.haut.campus.feature.timetable.preview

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
import cn.edu.haut.campus.core.model.OccurrenceOverride
import cn.edu.haut.campus.core.model.PeriodTime
import cn.edu.haut.campus.core.model.PeriodTimeScheme
import cn.edu.haut.campus.core.model.ProfileId
import cn.edu.haut.campus.core.model.SchoolAccountScope
import cn.edu.haut.campus.core.model.SchoolId
import cn.edu.haut.campus.core.model.Term
import cn.edu.haut.campus.core.timeline.CourseScheduleTimelineSnapshot
import cn.edu.haut.campus.core.timeline.CourseTimelineProjection
import cn.edu.haut.campus.feature.timetable.state.TimetableScreenStatus
import cn.edu.haut.campus.feature.timetable.state.TimetableUiAction
import cn.edu.haut.campus.feature.timetable.state.TimetableUiState
import cn.edu.haut.campus.feature.timetable.state.UnscheduledPracticalCourseUiModel
import cn.edu.haut.campus.feature.timetable.ui.LocalTimetableClock
import cn.edu.haut.campus.feature.timetable.ui.TimetableClock
import cn.edu.haut.campus.feature.timetable.timetableTimelineWindow
import cn.edu.haut.campus.feature.timetable.ui.TimetableScreen
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** 课表页完整状态矩阵 fixtures；不使用真实学生、课程代码或账号数据。 */
object TimetablePreviewFixtures {
    val fixedDate: LocalDate = LocalDate.of(2026, 1, 7)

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

    private val previewRules = listOf(
        CourseScheduleRule(
            id = "preview-rule-math-wed",
            courseId = previewCourse.id,
            termId = previewTerm.id,
            weekday = DayOfWeek.WEDNESDAY,
            startPeriod = 1,
            endPeriod = 2,
            weeks = (1..16).toSet(),
            rawRoom = "示例教学楼 A101"
        ),
        CourseScheduleRule(
            id = "preview-rule-math-fri",
            courseId = previewCourse.id,
            termId = previewTerm.id,
            weekday = DayOfWeek.FRIDAY,
            startPeriod = 3,
            endPeriod = 4,
            weeks = (1..16).toSet(),
            rawRoom = "示例教学楼 B202"
        )
    )

    private val previewScheme = PeriodTimeScheme(
        id = "preview-scheme-exam-week",
        termId = previewTerm.id,
        timeTableId = previewTerm.timeTableId,
        name = "示例考试周作息",
        startDate = LocalDate.of(2026, 1, 12),
        endDate = LocalDate.of(2026, 1, 18)
    )

    private val previewUnscheduledPractical = UnscheduledPracticalCourseUiModel(
        termId = previewTerm.id,
        sourceKey = "preview-practical-key",
        sourceId = "preview-practical-source",
        name = "示例实践训练",
        teacher = "示例教师",
        creditPlain = "2.0",
        rawWeeks = "14-16周",
        category = "集中实践",
        syncedAtEpochMilli = 0L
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
    private fun TimetableUiState.withPreviewTimelineEvents(): TimetableUiState {
        val activeTerm = currentTerm ?: return copy(timelineEvents = emptyList(), timelineEventsTerm = null)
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
            timelineEventsTerm = activeTerm,
            timelineEvents = CourseTimelineProjection.projectAll(
                snapshot = snapshot,
                scope = previewScope,
                window = timetableTimelineWindow(activeTerm, HAUT_ZONE_ID)
            )
        )
    }

    private val contentState = TimetableUiState(
        status = TimetableScreenStatus.CONTENT,
        terms = listOf(previewTerm),
        currentTerm = previewTerm,
        courses = listOf(previewCourse),
        scheduleRules = previewRules,
        periodTimes = previewPeriodTimes,
        periodTimeSchemes = listOf(previewScheme),
        unscheduledCourses = listOf(previewUnscheduledPractical)
    ).withPreviewTimelineEvents()

    private val emptyState = TimetableUiState(
        status = TimetableScreenStatus.EMPTY,
        terms = listOf(previewTerm),
        currentTerm = previewTerm
    )

    /** 统一矩阵：Loading/Empty/Content/Partial/Stale/Error×2/NeedsPermission/NeedsLogin/Offline/Unsupported。 */
    val states: Map<TimetableScreenStatus, TimetableUiState> = mapOf(
        TimetableScreenStatus.LOADING to emptyState.copy(status = TimetableScreenStatus.LOADING),
        TimetableScreenStatus.EMPTY to emptyState,
        TimetableScreenStatus.CONTENT to contentState,
        TimetableScreenStatus.PARTIAL to contentState.copy(
            status = TimetableScreenStatus.PARTIAL,
            periodTimes = emptyList()
        ).withPreviewTimelineEvents(),
        TimetableScreenStatus.STALE to contentState.copy(status = TimetableScreenStatus.STALE).withPreviewTimelineEvents(),
        TimetableScreenStatus.ERROR_RETRYABLE to emptyState.copy(status = TimetableScreenStatus.ERROR_RETRYABLE),
        TimetableScreenStatus.ERROR_TERMINAL to emptyState.copy(status = TimetableScreenStatus.ERROR_TERMINAL),
        TimetableScreenStatus.NEEDS_PERMISSION to emptyState.copy(status = TimetableScreenStatus.NEEDS_PERMISSION),
        TimetableScreenStatus.NEEDS_LOGIN to emptyState.copy(status = TimetableScreenStatus.NEEDS_LOGIN),
        TimetableScreenStatus.OFFLINE to contentState.copy(status = TimetableScreenStatus.OFFLINE).withPreviewTimelineEvents(),
        TimetableScreenStatus.UNSUPPORTED to emptyState.copy(status = TimetableScreenStatus.UNSUPPORTED)
    )

    enum class WeekSample { BLANK, FULL, PARITY, LUNCH, MOVED, PARTIAL_OVERLAP }

    /** 从正式时间流投影六份合成周表，周一至周日使用相同的规则与例外处理。 */
    fun weekSample(sample: WeekSample): TimetableUiState {
        val base = previewRules.first()
        val other = previewCourse.copy(id = "group-b", teacher = "乙班教师", colorArgb = 0xFF008577)
        val second = base.copy(id = "second", courseId = other.id, rawRoom = "B202")
        val rules = when (sample) {
            WeekSample.BLANK -> emptyList()
            WeekSample.FULL -> (1..7).flatMap { day ->
                (1..10 step 2).map { start ->
                    base.copy(
                        id = "full-$day-$start", courseId = "long-$start", weekday = DayOfWeek.of(day),
                        startPeriod = start, endPeriod = start + 1, rawRoom = "A$day$start"
                    )
                }
            }
            WeekSample.PARITY -> listOf(base, second.copy(weeks = (1..15 step 2).toSet()))
            WeekSample.LUNCH -> listOf(base.copy(
                startPeriod = 4, endPeriod = 6, customStartTime = LocalTime.of(11, 25),
                customEndTime = LocalTime.of(15, 10), rawRoom = "实践中心"
            ))
            WeekSample.MOVED -> listOf(base)
            WeekSample.PARTIAL_OVERLAP -> listOf(base, second.copy(startPeriod = 2, endPeriod = 4))
        }
        val rows = if (sample == WeekSample.MOVED) listOf(
            OccurrenceOverride(
                id = "out", termId = previewTerm.id, courseId = base.courseId, courseRuleId = base.id,
                date = fixedDate, canceled = true, moveId = "move", moveRole = OccurrenceOverride.MOVE_ROLE_SOURCE
            ),
            OccurrenceOverride(
                id = "in", termId = previewTerm.id, courseId = base.courseId, date = fixedDate.plusDays(1),
                startPeriod = 5, endPeriod = 6, room = "临时教室", moveId = "move",
                moveRole = OccurrenceOverride.MOVE_ROLE_TARGET
            )
        ) else emptyList()
        val courses = if (sample == WeekSample.FULL) {
            rules.distinctBy { it.courseId }.map {
                previewCourse.copy(id = it.courseId, name = "跨学科综合实验与工程设计基础训练${it.startPeriod}")
            }
        } else listOf(previewCourse, other).filter { course -> rules.any { it.courseId == course.id } }
        return contentState.copy(
            courses = courses, scheduleRules = rules, occurrenceOverrides = rows, unscheduledCourses = emptyList()
        ).withPreviewTimelineEvents()
    }

    fun stateFor(status: TimetableScreenStatus): TimetableUiState = states.getValue(status)
}

@Composable
internal fun TimetablePreviewHarness(state: TimetableUiState) {
    CompositionLocalProvider(
        LocalTimetableClock provides TimetableClock { TimetablePreviewFixtures.fixedDate }
    ) {
        HautCampusTheme(
            darkTheme = false,
            themeMode = "LIGHT",
            uiDesignStyleKey = "FLUTTER_M3",
            dynamicColor = false,
            themePaletteKey = "HAUT_BLUE"
        ) {
            TimetableScreen(state = state, onAction = {})
        }
    }
}

@Preview(name = "Timetable Content", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun TimetableContentPreview() {
    TimetablePreviewHarness(TimetablePreviewFixtures.stateFor(TimetableScreenStatus.CONTENT))
}

@Preview(name = "Timetable Empty", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun TimetableEmptyPreview() {
    TimetablePreviewHarness(TimetablePreviewFixtures.stateFor(TimetableScreenStatus.EMPTY))
}

@Preview(name = "Timetable Retryable Error", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun TimetableErrorPreview() {
    TimetablePreviewHarness(TimetablePreviewFixtures.stateFor(TimetableScreenStatus.ERROR_RETRYABLE))
}

/** 阶段 N 统一承载壳：支持深浅色、200% 字号、减少动画与 4 套设计风格（不改动既有 TimetablePreviewHarness）。 */
@Composable
internal fun TimetableStageNPreviewHarness(
    state: TimetableUiState,
    darkTheme: Boolean = false,
    fontScale: Float = 1f,
    reduceMotion: Boolean = true,
    uiDesignStyleKey: String = UiDesignStyle.FLUTTER_M3.key,
    themePaletteKey: String = PresetThemePalette.HAUT_BLUE.key,
    onAction: (TimetableUiAction) -> Unit = {}
) {
    CompositionLocalProvider(
        LocalTimetableClock provides TimetableClock { TimetablePreviewFixtures.fixedDate }
    ) {
        CampusPreviewHarness(
            darkTheme = darkTheme,
            fontScale = fontScale,
            reduceMotion = reduceMotion,
            uiDesignStyleKey = uiDesignStyleKey,
            themePaletteKey = themePaletteKey
        ) {
            TimetableScreen(state = state, onAction = onAction)
        }
    }
}

@Preview(name = "Timetable Content Dark", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun TimetableContentDarkPreview() {
    TimetableStageNPreviewHarness(
        state = TimetablePreviewFixtures.stateFor(TimetableScreenStatus.CONTENT),
        darkTheme = true
    )
}

@Preview(name = "Timetable Content 200%", showBackground = true, widthDp = 393, heightDp = 1200)
@Composable
private fun TimetableContentFont200Preview() {
    TimetableStageNPreviewHarness(
        state = TimetablePreviewFixtures.stateFor(TimetableScreenStatus.CONTENT),
        fontScale = 2f
    )
}

@Preview(name = "Timetable Liquid Glass Dark", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun TimetableLiquidGlassDarkPreview() {
    TimetableStageNPreviewHarness(
        state = TimetablePreviewFixtures.stateFor(TimetableScreenStatus.CONTENT),
        darkTheme = true,
        uiDesignStyleKey = UiDesignStyle.LIQUID_GLASS.key,
        themePaletteKey = PresetThemePalette.LIQUID_GLASS.key
    )
}

@Preview(name = "Timetable Stale", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun TimetableStalePreview() {
    TimetableStageNPreviewHarness(TimetablePreviewFixtures.stateFor(TimetableScreenStatus.STALE))
}

@Preview(name = "Timetable Offline", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun TimetableOfflinePreview() {
    TimetableStageNPreviewHarness(TimetablePreviewFixtures.stateFor(TimetableScreenStatus.OFFLINE))
}

@Preview(name = "Timetable Partial", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun TimetablePartialPreview() {
    TimetableStageNPreviewHarness(TimetablePreviewFixtures.stateFor(TimetableScreenStatus.PARTIAL))
}

@Preview(name = "Timetable Loading", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun TimetableLoadingPreview() {
    TimetableStageNPreviewHarness(TimetablePreviewFixtures.stateFor(TimetableScreenStatus.LOADING))
}

@Preview(name = "Timetable Needs Login", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun TimetableNeedsLoginPreview() {
    TimetableStageNPreviewHarness(TimetablePreviewFixtures.stateFor(TimetableScreenStatus.NEEDS_LOGIN))
}

@Preview(name = "Timetable Unsupported", showBackground = true, widthDp = 393, heightDp = 852)
@Composable
private fun TimetableUnsupportedPreview() {
    TimetableStageNPreviewHarness(TimetablePreviewFixtures.stateFor(TimetableScreenStatus.UNSUPPORTED))
}
