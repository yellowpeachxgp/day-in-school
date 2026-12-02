package cn.edu.haut.campus.feature.timetable

import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.timetable.preview.TimetablePeriodMatrixPreviewFixtures
import cn.edu.haut.campus.feature.timetable.ui.PeriodScheduleSchemeEditorDialogCard
import cn.edu.haut.campus.feature.timetable.ui.PracticeCourseScheduleMatrixDialogCard
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * N-03 `#22` 节次方案编辑器与实践课排课矩阵 Roborazzi 截图测试矩阵（7 张基线）：
 * - 节次与作息方案编辑器 × 浅色 / 深色（日期方案）/ 200% 字号 / 重叠冲突态；
 * - 实践课多日排课矩阵 × 浅色（多组批量平移）/ 深色（冲突高亮态）/ 200% 字号。
 *
 * 通过与生产 `XPeachAlertDialog` 共享 100% 正文 Composable 的弹窗卡片壳 + `mainClock.autoAdvance = false`
 * 录制（完整原生弹窗交互由 `TimetablePeriodAndPracticeMatrixSemanticsTest` 实测），避免 Robolectric SDK 36
 * 在录制原生 `Dialog` + `OutlinedTextField` 时进入焦点空闲循环挂死。
 * 所有基线仅允许在 `<devbox>` Linux 经 `tools/roborazzi/devbox-record` 录制。
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class TimetablePeriodAndPracticeMatrixRoborazziTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun periodSchemeEditor_light() = captureDialogCard(darkTheme = false, fontScale = 1f) {
        PeriodScheduleSchemeEditorDialogCard(
            term = TimetablePeriodMatrixPreviewFixtures.sampleTerm,
            periodTimes = TimetablePeriodMatrixPreviewFixtures.allSamplePeriods,
            schemes = TimetablePeriodMatrixPreviewFixtures.sampleSchemes,
            writeCompletions = emptyMap(),
            onDismiss = {},
            onAction = {}
        )
    }

    @Test
    fun periodSchemeEditor_dark() = captureDialogCard(darkTheme = true, fontScale = 1f) {
        PeriodScheduleSchemeEditorDialogCard(
            term = TimetablePeriodMatrixPreviewFixtures.sampleTerm,
            periodTimes = TimetablePeriodMatrixPreviewFixtures.allSamplePeriods,
            schemes = TimetablePeriodMatrixPreviewFixtures.sampleSchemes,
            writeCompletions = emptyMap(),
            onDismiss = {},
            onAction = {},
            initialTarget = TimetablePeriodMatrixPreviewFixtures.summerScheme.id
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun periodSchemeEditor_font200() = captureDialogCard(darkTheme = false, fontScale = 2f) {
        PeriodScheduleSchemeEditorDialogCard(
            term = TimetablePeriodMatrixPreviewFixtures.sampleTerm,
            periodTimes = TimetablePeriodMatrixPreviewFixtures.allSamplePeriods,
            schemes = TimetablePeriodMatrixPreviewFixtures.sampleSchemes,
            writeCompletions = emptyMap(),
            onDismiss = {},
            onAction = {}
        )
    }

    @Test
    fun periodSchemeEditor_conflict_light() = captureDialogCard(darkTheme = false, fontScale = 1f) {
        PeriodScheduleSchemeEditorDialogCard(
            term = TimetablePeriodMatrixPreviewFixtures.sampleTerm,
            periodTimes = TimetablePeriodMatrixPreviewFixtures.conflictedBasePeriods,
            schemes = emptyList(),
            writeCompletions = emptyMap(),
            onDismiss = {},
            onAction = {}
        )
    }

    @Test
    fun practiceMatrix_light() = captureDialogCard(darkTheme = false, fontScale = 1f) {
        PracticeCourseScheduleMatrixDialogCard(
            unscheduled = TimetablePeriodMatrixPreviewFixtures.sampleUnscheduledPractice,
            writeCompletions = emptyMap(),
            onDismiss = {},
            onAction = {},
            initialSeeds = TimetablePeriodMatrixPreviewFixtures.multiGroupReadySeeds
        )
    }

    @Test
    fun practiceMatrix_dark_conflict() = captureDialogCard(darkTheme = true, fontScale = 1f) {
        PracticeCourseScheduleMatrixDialogCard(
            unscheduled = TimetablePeriodMatrixPreviewFixtures.sampleUnscheduledPractice,
            writeCompletions = emptyMap(),
            onDismiss = {},
            onAction = {},
            initialSeeds = TimetablePeriodMatrixPreviewFixtures.overlappingConflictSeeds
        )
    }

    @Test
    @Config(sdk = [36], qualifiers = FONT_200_QUALIFIERS)
    fun practiceMatrix_font200() = captureDialogCard(darkTheme = false, fontScale = 2f) {
        PracticeCourseScheduleMatrixDialogCard(
            unscheduled = TimetablePeriodMatrixPreviewFixtures.sampleUnscheduledPractice,
            writeCompletions = emptyMap(),
            onDismiss = {},
            onAction = {},
            initialSeeds = TimetablePeriodMatrixPreviewFixtures.multiGroupReadySeeds
        )
    }

    private fun captureDialogCard(
        darkTheme: Boolean,
        fontScale: Float,
        content: @Composable () -> Unit
    ) {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CampusPreviewHarness(
                darkTheme = darkTheme,
                fontScale = fontScale,
                reduceMotion = true
            ) {
                content()
            }
        }
        composeRule.mainClock.advanceTimeByFrame()
        composeRule.onRoot().captureRoboImage()
    }

    private companion object {
        const val FONT_200_QUALIFIERS = "w393dp-h1600dp-440dpi"
    }
}
