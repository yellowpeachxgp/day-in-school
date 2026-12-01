package cn.edu.haut.campus.feature.timetable.preview

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.model.PeriodTime
import cn.edu.haut.campus.core.model.PeriodTimeScheme
import cn.edu.haut.campus.core.model.Term
import cn.edu.haut.campus.feature.timetable.state.UnscheduledPracticalCourseUiModel
import cn.edu.haut.campus.feature.timetable.ui.PeriodScheduleSchemeEditorDialog
import cn.edu.haut.campus.feature.timetable.ui.PracticeCourseScheduleMatrixDialogWithSeeds
import cn.edu.haut.campus.feature.timetable.ui.PracticeMatrixGroupSeed
import java.time.LocalDate
import java.time.LocalTime

/**
 * N-03 独占夹具：`#22` 节次与作息方案编辑器、实践课多日排课矩阵（含批量平移/重叠冲突/快照冲突）。
 * 全合成数据，不触碰既有 `TimetablePreviewFixtures.kt`。
 */
object TimetablePeriodMatrixPreviewFixtures {
    val sampleTerm: Term = Term(
        id = "2025-2026-2",
        academicYear = "2025-2026",
        termNumber = 2,
        startDate = LocalDate.of(2026, 3, 2),
        weekCount = 20,
        current = true
    )

    val summerScheme: PeriodTimeScheme = PeriodTimeScheme(
        id = "scheme-summer-2026",
        termId = sampleTerm.id,
        timeTableId = sampleTerm.timeTableId,
        name = "夏季作息",
        startDate = LocalDate.of(2026, 5, 1),
        endDate = LocalDate.of(2026, 7, 15)
    )

    val sampleBasePeriods: List<PeriodTime> = listOf(
        PeriodTime("pt-1", sampleTerm.timeTableId, 1, LocalTime.of(8, 0), LocalTime.of(8, 45), "上午"),
        PeriodTime("pt-2", sampleTerm.timeTableId, 2, LocalTime.of(8, 55), LocalTime.of(9, 40), "上午"),
        PeriodTime("pt-3", sampleTerm.timeTableId, 3, LocalTime.of(10, 10), LocalTime.of(10, 55), "上午"),
        PeriodTime("pt-4", sampleTerm.timeTableId, 4, LocalTime.of(11, 5), LocalTime.of(11, 50), "上午"),
        PeriodTime("pt-5", sampleTerm.timeTableId, 5, LocalTime.of(14, 0), LocalTime.of(14, 45), "下午"),
        PeriodTime("pt-6", sampleTerm.timeTableId, 6, LocalTime.of(14, 55), LocalTime.of(15, 40), "下午")
    )

    val sampleSummerSchemePeriods: List<PeriodTime> = listOf(
        PeriodTime("pt-s1", sampleTerm.timeTableId, 1, LocalTime.of(8, 0), LocalTime.of(8, 45), "上午", schemeId = summerScheme.id, termId = sampleTerm.id),
        PeriodTime("pt-s2", sampleTerm.timeTableId, 2, LocalTime.of(8, 55), LocalTime.of(9, 40), "上午", schemeId = summerScheme.id, termId = sampleTerm.id),
        PeriodTime("pt-s5", sampleTerm.timeTableId, 5, LocalTime.of(14, 30), LocalTime.of(15, 15), "下午", schemeId = summerScheme.id, termId = sampleTerm.id),
        PeriodTime("pt-s6", sampleTerm.timeTableId, 6, LocalTime.of(15, 25), LocalTime.of(16, 10), "下午", schemeId = summerScheme.id, termId = sampleTerm.id)
    )

    val conflictedBasePeriods: List<PeriodTime> = listOf(
        PeriodTime("pt-c1", sampleTerm.timeTableId, 1, LocalTime.of(8, 0), LocalTime.of(9, 10), "上午"),
        PeriodTime("pt-c2", sampleTerm.timeTableId, 2, LocalTime.of(8, 55), LocalTime.of(9, 40), "上午"),
        PeriodTime("pt-c3", sampleTerm.timeTableId, 3, LocalTime.of(10, 10), LocalTime.of(10, 55), "上午")
    )

    val allSamplePeriods: List<PeriodTime> = sampleBasePeriods + sampleSummerSchemePeriods
    val sampleSchemes: List<PeriodTimeScheme> = listOf(summerScheme)

    val sampleUnscheduledPractice: UnscheduledPracticalCourseUiModel = UnscheduledPracticalCourseUiModel(
        termId = sampleTerm.id,
        sourceKey = "preview-practice-embedded-lab",
        sourceId = null,
        name = "嵌入式系统综合实训",
        teacher = "示例指导教师",
        creditPlain = "2.0",
        rawWeeks = "12-15周",
        category = "集中实践课",
        syncedAtEpochMilli = 1_773_820_800_000L
    )

    internal val multiGroupReadySeeds: List<PracticeMatrixGroupSeed> = listOf(
        PracticeMatrixGroupSeed(
            weekdays = setOf(1, 3),
            startPeriod = "1",
            endPeriod = "4",
            weeks = "12-15周",
            room = "工程训练中心 A201"
        ),
        PracticeMatrixGroupSeed(
            weekdays = setOf(5),
            startPeriod = "5",
            endPeriod = "8",
            weeks = "12-15周",
            room = "实验楼 B305",
            customStart = "14:30",
            customEnd = "17:45"
        )
    )

    internal val overlappingConflictSeeds: List<PracticeMatrixGroupSeed> = listOf(
        PracticeMatrixGroupSeed(
            weekdays = setOf(2, 4),
            startPeriod = "1",
            endPeriod = "4",
            weeks = "12-15周",
            room = "工程训练中心 A201"
        ),
        PracticeMatrixGroupSeed(
            weekdays = setOf(2),
            startPeriod = "3",
            endPeriod = "6",
            weeks = "13-16周",
            room = "工程训练中心 A203"
        )
    )
}

@Preview(name = "Period Editor Light", showBackground = true, widthDp = 393, heightDp = 900)
@Composable
private fun PeriodSchemeEditorLightPreview() {
    CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
        PeriodScheduleSchemeEditorDialog(
            term = TimetablePeriodMatrixPreviewFixtures.sampleTerm,
            periodTimes = TimetablePeriodMatrixPreviewFixtures.allSamplePeriods,
            schemes = TimetablePeriodMatrixPreviewFixtures.sampleSchemes,
            writeCompletions = emptyMap(),
            onDismiss = {},
            onAction = {}
        )
    }
}

@Preview(name = "Period Editor Conflict Dark", showBackground = true, widthDp = 393, heightDp = 900)
@Composable
private fun PeriodSchemeEditorConflictDarkPreview() {
    CampusPreviewHarness(darkTheme = true, reduceMotion = true) {
        PeriodScheduleSchemeEditorDialog(
            term = TimetablePeriodMatrixPreviewFixtures.sampleTerm,
            periodTimes = TimetablePeriodMatrixPreviewFixtures.conflictedBasePeriods,
            schemes = emptyList(),
            writeCompletions = emptyMap(),
            onDismiss = {},
            onAction = {}
        )
    }
}

@Preview(name = "Practice Matrix Light", showBackground = true, widthDp = 393, heightDp = 1000)
@Composable
private fun PracticeMatrixLightPreview() {
    CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
        PracticeCourseScheduleMatrixDialogWithSeeds(
            unscheduled = TimetablePeriodMatrixPreviewFixtures.sampleUnscheduledPractice,
            writeCompletions = emptyMap(),
            onDismiss = {},
            onAction = {},
            initialSeeds = TimetablePeriodMatrixPreviewFixtures.multiGroupReadySeeds
        )
    }
}

@Preview(name = "Practice Matrix Conflict 200%", showBackground = true, widthDp = 393, heightDp = 1400)
@Composable
private fun PracticeMatrixConflictFont200Preview() {
    CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
        PracticeCourseScheduleMatrixDialogWithSeeds(
            unscheduled = TimetablePeriodMatrixPreviewFixtures.sampleUnscheduledPractice,
            writeCompletions = emptyMap(),
            onDismiss = {},
            onAction = {},
            initialSeeds = TimetablePeriodMatrixPreviewFixtures.overlappingConflictSeeds
        )
    }
}
