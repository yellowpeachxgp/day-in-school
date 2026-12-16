package cn.edu.haut.campus.feature.selectionsandbox

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertContentDescriptionEquals
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.selectionsandbox.preview.CourseSandboxPreviewFixtures
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxStatus
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxUiAction
import cn.edu.haut.campus.feature.selectionsandbox.state.CourseSandboxUiState
import cn.edu.haut.campus.feature.selectionsandbox.ui.CourseSandboxScreen
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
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
class CourseSandboxThemeScaleAndSemanticsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun simulatedBadgeNoSubmitNoticeAndDailyLimitStepperSemantics() {
        val actions = mutableListOf<CourseSandboxUiAction>()
        val state = CourseSandboxPreviewFixtures.stateFor(CourseSandboxStatus.CONTENT)

        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
                CourseSandboxScreen(state = state, onAction = { actions += it })
            }
        }

        composeRule.onNodeWithTag("sandbox_simulated_badge").assertIsDisplayed()
        composeRule.onNodeWithText("仅模拟试排 · 不提交教务").assertIsDisplayed()
        composeRule.onNodeWithText("不会向学校系统提交", substring = true).assertIsDisplayed()

        // 验证修复后的每日负担步进按钮具备单条清晰中文 TalkBack 语义（内层符号不重复播报）与 >= 48dp 热区
        val decreaseButton = composeRule.onNodeWithTag("sandbox_daily_limit_decrease")
        decreaseButton
            .performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .assertContentDescriptionEquals("减少每日最大负担节数，当前 8 节")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Text))
            .performClick()

        val increaseButton = composeRule.onNodeWithTag("sandbox_daily_limit_increase")
        increaseButton
            .performScrollTo()
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
            .assertContentDescriptionEquals("增加每日最大负担节数，当前 8 节")
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.Text))
            .performClick()

        composeRule.onAllNodesWithText("−", useUnmergedTree = true).assertCountEquals(0)
        composeRule.onAllNodesWithText("+", useUnmergedTree = true).assertCountEquals(0)

        assertEquals(
            listOf(
                CourseSandboxUiAction.MaxSectionsPerDayChanged(7),
                CourseSandboxUiAction.MaxSectionsPerDayChanged(9)
            ),
            actions
        )
    }

    @Test
    fun comparisonCardAndInfeasibleCardRenderCleanlyAt200PercentFontScale() {
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
                CourseSandboxScreen(
                    state = CourseSandboxPreviewFixtures.infeasible(),
                    onAction = {}
                )
            }
        }

        composeRule.onNodeWithTag("sandbox_infeasible_card")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("最小冲突集：必选课程《程序设计基础》")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("sandbox_comparison_card")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun contentDarkGolden() = capture(
        state = CourseSandboxPreviewFixtures.stateFor(CourseSandboxStatus.CONTENT),
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    fun contentLargeFontGolden() = capture(
        state = CourseSandboxPreviewFixtures.stateFor(CourseSandboxStatus.CONTENT),
        darkTheme = false,
        fontScale = 2f
    )

    @Test
    fun infeasibleLightGolden() = capture(
        state = CourseSandboxPreviewFixtures.infeasible(),
        darkTheme = false,
        fontScale = 1f,
        scrollToTag = "sandbox_infeasible_card"
    )

    @Test
    fun infeasibleDarkGolden() = capture(
        state = CourseSandboxPreviewFixtures.infeasible(),
        darkTheme = true,
        fontScale = 1f,
        scrollToTag = "sandbox_infeasible_card"
    )

    @Test
    fun infeasibleLargeFontGolden() = capture(
        state = CourseSandboxPreviewFixtures.infeasible(),
        darkTheme = false,
        fontScale = 2f,
        scrollToTag = "sandbox_infeasible_card"
    )

    @Test
    fun comparisonDarkGolden() = capture(
        state = CourseSandboxPreviewFixtures.stateFor(CourseSandboxStatus.CONTENT),
        darkTheme = true,
        fontScale = 1f,
        scrollToTag = "sandbox_comparison_card"
    )

    @Test
    fun comparisonLargeFontGolden() = capture(
        state = CourseSandboxPreviewFixtures.stateFor(CourseSandboxStatus.CONTENT),
        darkTheme = false,
        fontScale = 2f,
        scrollToTag = "sandbox_comparison_card"
    )

    @Test
    fun emptyHintOnlyAppearsWithoutPendingOrSavedClasses() {
        val saved = CourseSandboxPreviewFixtures.localCandidatesPreview
        val editor = requireNotNull(saved.localCandidates)
        val empty = CourseSandboxPreviewFixtures.stateFor(CourseSandboxStatus.EMPTY).copy(
            localCandidates = editor.copy(text = "", appliedText = "", teachingClassCount = 0)
        )
        val current = mutableStateOf(empty)
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
                CourseSandboxScreen(state = current.value, onAction = {})
            }
        }
        fun checkHints(emptyCount: Int, pendingCount: Int, savedCount: Int) {
            composeRule.onAllNodesWithText("暂无可求解的选课目录").assertCountEquals(emptyCount)
            composeRule.onAllNodesWithText("候选目录有未保存的修改", substring = true).assertCountEquals(pendingCount)
            composeRule.onAllNodesWithText("已保存 2 个本地候选教学班").assertCountEquals(savedCount)
        }
        checkHints(1, 0, 0)
        current.value = empty.copy(localCandidates = editor.copy(appliedText = "", teachingClassCount = 0))
        checkHints(0, 1, 0)
        // 复现旧预览把已保存的教学班和空目录标记放在同一帧的情况。
        current.value = saved.copy(status = CourseSandboxStatus.EMPTY)
        checkHints(0, 0, 1)
        current.value = empty
        checkHints(1, 0, 0)
    }

    @Test
    fun localCandidatesLightGolden() = capture(
        state = CourseSandboxPreviewFixtures.localCandidatesPreview,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    fun localCandidatesDarkGolden() = capture(
        state = CourseSandboxPreviewFixtures.localCandidatesPreview,
        darkTheme = true,
        fontScale = 1f
    )

    private fun capture(
        state: CourseSandboxUiState,
        darkTheme: Boolean,
        fontScale: Float,
        scrollToTag: String? = null
    ) {
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = darkTheme, fontScale = fontScale, reduceMotion = true) {
                CourseSandboxScreen(state = state, onAction = {})
            }
        }
        if (state.localCandidates != null) {
            assertEquals(CourseSandboxStatus.CONTENT, state.status)
            composeRule.onAllNodesWithText("暂无可求解的选课目录").assertCountEquals(0)
            composeRule.onAllNodesWithText("已保存 2 个本地候选教学班").assertCountEquals(1)
            composeRule.onAllNodesWithText("候选目录有未保存的修改", substring = true).assertCountEquals(0)
        }
        scrollToTag?.let { tag ->
            composeRule.onNodeWithTag(tag).performScrollTo()
        }
        composeRule.onRoot().captureRoboImage()
    }
}
