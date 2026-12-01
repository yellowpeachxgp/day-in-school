package cn.edu.haut.campus.feature.degree

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.model.CourseSource
import cn.edu.haut.campus.core.plan.CompletedCourse
import cn.edu.haut.campus.core.plan.Provenance
import cn.edu.haut.campus.feature.degree.preview.DegreePreviewFixtures
import cn.edu.haut.campus.feature.degree.state.DegreeUiAction
import cn.edu.haut.campus.feature.degree.state.DegreeUiState
import cn.edu.haut.campus.feature.degree.ui.DegreeScreen
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class DegreeThemeScaleAndSemanticsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun derivedReportShowsProvenanceBadgePlanningReferenceAndBasisInteraction() {
        val actions = mutableListOf<DegreeUiAction>()
        val base = DegreePreviewFixtures.readyDerived()
        val enrichedReport = requireNotNull(base.report).copy(
            trace = requireNotNull(base.report).trace.mapIndexed { idx, step ->
                if (idx == 0) step.copy(gradeSource = CourseSource.MANUAL) else step
            }
        )
        val state = base.copy(report = enrichedReport, expandedGroupIds = setOf("basic"))

        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
                DegreeScreen(state = state, onAction = { actions += it }, onBack = {})
            }
        }

        composeRule.onNodeWithText("个人规划参考").assertIsDisplayed()
        composeRule.onNodeWithText("本地推导").assertIsDisplayed()
        composeRule.onNodeWithTag("degree_summary_provenance_badge")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)

        // 核验成绩来源不会裸显英文枚举名
        composeRule.onNodeWithText("MANUAL", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("来源 手动录入", substring = true).assertExists()

        // 核验总览核算依据弹窗
        composeRule.onNodeWithTag("degree_view_summary_basis_button")
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        composeRule.onNode(isDialog()).assertIsDisplayed()
        composeRule.onNodeWithText("毕业进度核算依据").assertIsDisplayed()
        composeRule.onNodeWithText("关闭").performClick()
        composeRule.onNode(isDialog()).assertDoesNotExist()

        // 核验要求组查看/收起依据热区与动作
        composeRule.onNodeWithTag("degree_group_basis_toggle_basic")
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .performClick()
        assertEquals(listOf(DegreeUiAction.ToggleGroupTrace("basic")), actions)
    }

    @Test
    fun estimatedUnconfirmedReportShowsEstimatedAndUnverifiedBadges() {
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
                DegreeScreen(
                    state = DegreePreviewFixtures.readyEstimatedUnconfirmed(),
                    onAction = {},
                    onBack = {}
                )
            }
        }

        composeRule.onNodeWithTag("degree_summary_provenance_badge")
            .assertIsDisplayed()
            .assertTextContains("估算参考")
        composeRule.onAllNodesWithText("估算参考").assertCountEquals(2)
        composeRule.onNodeWithText("未经核验").assertIsDisplayed()
        composeRule.onNodeWithText("确认方案适用于本人")
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun largeFontScaleRendersSummaryAndBasisActionsCleanly() {
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
                DegreeScreen(state = DegreePreviewFixtures.readyDerived(), onAction = {}, onBack = {})
            }
        }

        composeRule.onNodeWithText("毕业进度").assertIsDisplayed()
        composeRule.onNodeWithText("个人规划参考").assertIsDisplayed()
        composeRule.onNodeWithTag("degree_view_summary_basis_button")
            .performScrollTo()
            .assertIsDisplayed()
            .assertHeightIsAtLeast(48.dp)
    }

    @Test
    fun lazyColumnKeyNamespacesPreventCollisionWithSectionKeysAndCrossLists() {
        val actions = mutableListOf<DegreeUiAction>()
        val base = DegreePreviewFixtures.readyWithUnclassified()
        val baseReport = requireNotNull(base.report)
        val baseGroups = baseReport.groups
        val baseOverride = baseReport.overrideApplications.single()
        val baseImport = base.imports.single()

        val collidingReport = baseReport.copy(
            trust = Provenance.ESTIMATED,
            groups = listOf(
                baseGroups[0].copy(groupId = "groups_header", title = "冲突键要求组甲"),
                baseGroups[1].copy(groupId = "summary", title = "冲突键要求组乙")
            ),
            unclassified = listOf(
                CompletedCourse(
                    courseKey = "groups_header",
                    courseName = "冲突键未归类课程甲",
                    credits = BigDecimal("2"),
                    representativeAttemptId = "at-collision-1"
                ),
                CompletedCourse(
                    courseKey = "summary",
                    courseName = "冲突键未归类课程乙",
                    credits = BigDecimal("1"),
                    representativeAttemptId = "at-collision-2"
                )
            ),
            overrideApplications = listOf(
                baseOverride.copy(
                    override = baseOverride.override.copy(
                        id = "groups_header",
                        mapToGroupId = "summary",
                        reason = "冲突键人工认定回归测试"
                    ),
                    courseKey = "groups_header",
                    courseName = "冲突键认定课程",
                    targetGroupId = "summary"
                )
            )
        )
        val collidingState = base.copy(
            report = collidingReport,
            activeImportId = "groups_header",
            imports = listOf(
                baseImport.copy(importId = "groups_header", title = "冲突键激活方案", active = true),
                baseImport.copy(importId = "summary", title = "冲突键历史方案", active = false)
            ),
            expandedGroupIds = emptySet()
        )

        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
                DegreeScreen(state = collidingState, onAction = { actions += it }, onBack = {})
            }
        }

        val list = composeRule.onNode(hasScrollAction())
        composeRule.onNodeWithText("总进度").assertIsDisplayed()

        list.performScrollToNode(hasText("冲突键要求组甲 · 必修"))
        composeRule.onNodeWithText("冲突键要求组甲 · 必修").assertIsDisplayed()
        list.performScrollToNode(hasTestTag("degree_group_basis_toggle_groups_header"))
        composeRule.onNodeWithTag("degree_group_basis_toggle_groups_header").performClick()

        list.performScrollToNode(hasText("冲突键要求组乙 · 通识"))
        composeRule.onNodeWithText("冲突键要求组乙 · 通识").assertIsDisplayed()

        list.performScrollToNode(hasText("冲突键未归类课程甲"))
        composeRule.onNodeWithText("冲突键未归类课程甲").assertIsDisplayed()
        list.performScrollToNode(hasText("冲突键未归类课程乙"))
        composeRule.onNodeWithText("冲突键未归类课程乙").assertIsDisplayed()

        list.performScrollToNode(hasText("冲突键认定课程"))
        composeRule.onNodeWithText("冲突键认定课程").assertIsDisplayed()

        list.performScrollToNode(hasText("审计说明"))
        composeRule.onNodeWithText("审计说明").assertIsDisplayed()

        list.performScrollToNode(hasText("冲突键激活方案"))
        composeRule.onNodeWithText("冲突键激活方案").assertIsDisplayed()
        list.performScrollToNode(hasText("冲突键历史方案"))
        composeRule.onNodeWithText("冲突键历史方案").assertIsDisplayed()
        list.performScrollToNode(hasText("使用"))
        composeRule.onNodeWithText("使用").performClick()

        assertEquals(
            listOf(
                DegreeUiAction.ToggleGroupTrace("groups_header"),
                DegreeUiAction.ActivateImport("summary")
            ),
            actions
        )
    }

    @Test
    fun loadingDelegatesToReducedMotionIndicatorWithoutHardcodedProgress() {
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
                DegreeScreen(state = DegreePreviewFixtures.loading(), onAction = {}, onBack = {})
            }
        }

        composeRule.onNodeWithTag("campus_state_loading_reduced_motion").assertIsDisplayed()
        composeRule.onNodeWithTag("campus_state_loading_determinate").assertDoesNotExist()
    }

    // --- 阶段 N 补全 10 态矩阵（通过 stateOverride，不改 DegreeUiState） ---

    @Test fun stageNPartialGolden() = captureOverride("partial", DegreePreviewFixtures.readyWithUnclassified())
    @Test fun stageNStaleGolden() = captureOverride("stale")
    @Test fun stageNErrorRetryableGolden() = captureOverride("error_retryable")
    @Test fun stageNErrorTerminalGolden() = captureOverride("error_terminal")
    @Test fun stageNNeedsPermissionGolden() = captureOverride("needs_permission")
    @Test fun stageNNeedsLoginGolden() = captureOverride("needs_login")
    @Test fun stageNOfflineGolden() = captureOverride("offline")
    @Test fun stageNUnsupportedGolden() = captureOverride("unsupported")

    // --- 阶段 N 深色 / 200% / 依据弹窗黄金基线 ---

    @Test
    fun readyDerivedDarkGolden() = captureState(
        state = DegreePreviewFixtures.readyDerived(),
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    fun readyDerivedLargeFontGolden() = captureState(
        state = DegreePreviewFixtures.readyDerived(),
        darkTheme = false,
        fontScale = 2f
    )

    @Test
    fun readyEstimatedDarkGolden() = captureState(
        state = DegreePreviewFixtures.readyEstimatedUnconfirmed(),
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    fun summaryBasisDialogLightGolden() = captureBasisDialog(darkTheme = false)

    @Test
    fun summaryBasisDialogDarkGolden() = captureBasisDialog(darkTheme = true)

    private fun captureOverride(
        key: String,
        baseState: DegreeUiState = DegreePreviewFixtures.readyDerived()
    ) {
        val overrideState: CampusViewState = DegreePreviewFixtures.stageNViewStates.getValue(key)
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
                DegreeScreen(
                    state = baseState,
                    onAction = {},
                    onBack = {},
                    stateOverride = overrideState
                )
            }
        }
        composeRule.onRoot().captureRoboImage()
    }

    private fun captureState(
        state: DegreeUiState,
        darkTheme: Boolean,
        fontScale: Float
    ) {
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = darkTheme, fontScale = fontScale, reduceMotion = true) {
                DegreeScreen(state = state, onAction = {}, onBack = {})
            }
        }
        composeRule.onRoot().captureRoboImage()
    }

    private fun captureBasisDialog(darkTheme: Boolean) {
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = darkTheme, reduceMotion = true) {
                DegreeScreen(state = DegreePreviewFixtures.readyDerived(), onAction = {}, onBack = {})
            }
        }
        composeRule.onNodeWithTag("degree_view_summary_basis_button").performClick()
        composeRule.onNode(isDialog()).captureRoboImage()
    }
}
