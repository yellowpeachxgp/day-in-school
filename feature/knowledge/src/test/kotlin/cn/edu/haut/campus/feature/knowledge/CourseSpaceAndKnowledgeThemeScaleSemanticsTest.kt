package cn.edu.haut.campus.feature.knowledge

import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.knowledge.preview.CourseSpacePreviewFixtures
import cn.edu.haut.campus.feature.knowledge.state.CourseSpaceUiAction
import cn.edu.haut.campus.feature.knowledge.preview.KnowledgeQaPreviewFixtures
import cn.edu.haut.campus.feature.knowledge.state.CourseSpaceStatus
import cn.edu.haut.campus.feature.knowledge.state.CourseSpaceUiState
import cn.edu.haut.campus.feature.knowledge.state.searchTarget
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaStatus
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaUiAction
import cn.edu.haut.campus.feature.knowledge.state.KnowledgeQaUiState
import cn.edu.haut.campus.feature.knowledge.ui.CourseSpaceScreen
import cn.edu.haut.campus.feature.knowledge.ui.KnowledgeQaScreen
import cn.edu.haut.campus.feature.knowledge.ui.QaAnswerBlock
import com.github.takahirom.roborazzi.RobolectricDeviceQualifiers
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = RobolectricDeviceQualifiers.Pixel5)
class CourseSpaceAndKnowledgeThemeScaleSemanticsTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun courseSpaceDisplaysReviewPlanProvenanceBadgesAndAccessibleTargets() {
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
                CourseSpaceScreen(
                    state = CourseSpacePreviewFixtures.materialsAndReviewPlan,
                    onAction = {}
                )
            }
        }

        composeRule.onNodeWithText("课程空间").assertIsDisplayed()
        composeRule.onNodeWithTag("course_space_export_button")
            .assertIsDisplayed()
            .assertWidthIsAtLeast(48.dp)
            .assertHeightIsAtLeast(48.dp)
        composeRule.onNodeWithTag("course_space_review_plan_card")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("复习特征值与特征向量")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("文本已确认")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithText("抽取待确认")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun searchAndRescheduleKeepTheSelectedLineAndTask() {
        val content = CourseSpacePreviewFixtures.stateFor(CourseSpaceStatus.CONTENT)
        val actions = mutableListOf<CourseSpaceUiAction>()
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
                CourseSpaceScreen(state = content, onAction = { actions += it })
            }
        }
        composeRule.onNodeWithText("重新安排").performScrollTo().performClick()
        val hit = content.searchHits.first()
        composeRule.onNodeWithText(hit.snippet).performScrollTo().performClick()
        assertEquals(CourseSpaceUiAction.Reschedule("review-1"), actions.first())
        assertEquals(CourseSpaceUiAction.MaterialOpened(hit.materialId, 2, 4, hit.id), actions.last())
    }

    @Test
    fun searchTargetPinsQueryAndRevisionAndRejectsResultsRemovedByFiltering() {
        val state = CourseSpacePreviewFixtures.stateFor(CourseSpaceStatus.CONTENT)
        val row = state.searchHits.first().copy(revision = 7L, partIndex = 1)
        val visible = state.copy(searchHits = listOf(row))
        val opened = requireNotNull(visible.searchTarget(row.id))
        assertEquals(state.query, opened.searchText)
        assertEquals(row.revision, opened.revision)
        assertEquals(row.partIndex, opened.partIndex)
        assertEquals(null, visible.copy(searchHits = emptyList()).searchTarget(row.id))
        val info = state.searchHits.last()
        assertEquals(null, requireNotNull(state.searchTarget(info.id)).searchText)
    }

    @Test
    fun knowledgeQaStrictlySeparatesLocalQuoteAndModelSupplementBadges() {
        val answer = requireNotNull(KnowledgeQaPreviewFixtures.stateFor(KnowledgeQaStatus.CONTENT).answer)
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, reduceMotion = true) {
                QaAnswerBlock(answer = answer)
            }
        }

        composeRule.onNodeWithTag("qa_segment_quote_0").assertIsDisplayed()
        composeRule.onNodeWithText("资料原文").assertIsDisplayed()
        composeRule.onNodeWithText("原文引证").assertIsDisplayed()

        composeRule.onNodeWithTag("qa_segment_supplement_1").assertIsDisplayed()
        composeRule.onNodeWithText("模型补充").assertIsDisplayed()
        composeRule.onNodeWithText("未经核验").assertIsDisplayed()
    }

    @Test
    fun knowledgeQaOutboundPreviewEnforcesExplicitSingleConsent() {
        val actions = mutableListOf<KnowledgeQaUiAction>()
        val state = KnowledgeQaPreviewFixtures.sendPreview
        val preview = requireNotNull(state.preview)

        composeRule.setContent {
            CampusPreviewHarness(darkTheme = false, fontScale = 2f, reduceMotion = true) {
                KnowledgeQaScreen(
                    state = state,
                    onAction = { actions += it },
                    onBack = {}
                )
            }
        }

        // 未点击「同意并发送一次」前不发生任何发送动作
        assertTrue(actions.isEmpty())
        composeRule.onNodeWithTag("knowledge_qa_send_preview_card")
            .performScrollTo()
            .assertIsDisplayed()
        val sendOnce = composeRule.onNodeWithTag("knowledge_qa_send_once_button")
        sendOnce
            .performScrollTo()
            .assertIsDisplayed()
            .assertHasClickAction()
            .assertHeightIsAtLeast(48.dp)
            .performClick()

        assertEquals(listOf(KnowledgeQaUiAction.SendWithConsentClicked(preview.id)), actions)
    }

    // --- CourseSpaceScreen 0 -> 14 张 Roborazzi 基线（完整 11 态 + 资料复习计划浅/深/200%） ---

    @Test fun courseSpaceLoadingGolden() = captureCourseSpace(CourseSpacePreviewFixtures.stateFor(CourseSpaceStatus.LOADING))
    @Test fun courseSpaceEmptyGolden() = captureCourseSpace(CourseSpacePreviewFixtures.stateFor(CourseSpaceStatus.EMPTY))
    @Test fun courseSpaceContentSearchGolden() = captureCourseSpace(CourseSpacePreviewFixtures.stateFor(CourseSpaceStatus.CONTENT))
    @Test fun courseSpacePartialGolden() = captureCourseSpace(CourseSpacePreviewFixtures.stateFor(CourseSpaceStatus.PARTIAL))
    @Test fun courseSpaceStaleGolden() = captureCourseSpace(CourseSpacePreviewFixtures.stateFor(CourseSpaceStatus.STALE))
    @Test fun courseSpaceErrorRetryableGolden() = captureCourseSpace(CourseSpacePreviewFixtures.stateFor(CourseSpaceStatus.ERROR_RETRYABLE))
    @Test fun courseSpaceErrorTerminalGolden() = captureCourseSpace(CourseSpacePreviewFixtures.stateFor(CourseSpaceStatus.ERROR_TERMINAL))
    @Test fun courseSpaceNeedsPermissionGolden() = captureCourseSpace(CourseSpacePreviewFixtures.stateFor(CourseSpaceStatus.NEEDS_PERMISSION))
    @Test fun courseSpaceNeedsLoginGolden() = captureCourseSpace(CourseSpacePreviewFixtures.stateFor(CourseSpaceStatus.NEEDS_LOGIN))
    @Test fun courseSpaceOfflineGolden() = captureCourseSpace(CourseSpacePreviewFixtures.stateFor(CourseSpaceStatus.OFFLINE))
    @Test fun courseSpaceUnsupportedGolden() = captureCourseSpace(CourseSpacePreviewFixtures.stateFor(CourseSpaceStatus.UNSUPPORTED))

    @Test
    fun courseSpaceMaterialsAndReviewLightGolden() = captureCourseSpace(
        state = CourseSpacePreviewFixtures.materialsAndReviewPlan,
        darkTheme = false,
        fontScale = 1f
    )

    @Test
    fun courseSpaceMaterialsAndReviewDarkGolden() = captureCourseSpace(
        state = CourseSpacePreviewFixtures.materialsAndReviewPlan,
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    fun courseSpaceMaterialsAndReviewLargeFontGolden() = captureCourseSpace(
        state = CourseSpacePreviewFixtures.materialsAndReviewPlan,
        darkTheme = false,
        fontScale = 2f
    )

    // --- KnowledgeQaScreen 补全缺失矩阵态 + 浅/深/200% 基线 ---

    @Test fun knowledgeQaLoadingGolden() = captureQa(KnowledgeQaPreviewFixtures.stateFor(KnowledgeQaStatus.LOADING))
    @Test fun knowledgeQaStaleGolden() = captureQa(KnowledgeQaPreviewFixtures.stateFor(KnowledgeQaStatus.STALE))
    @Test fun knowledgeQaErrorRetryableGolden() = captureQa(KnowledgeQaPreviewFixtures.stateFor(KnowledgeQaStatus.ERROR_RETRYABLE))
    @Test fun knowledgeQaErrorTerminalGolden() = captureQa(KnowledgeQaPreviewFixtures.stateFor(KnowledgeQaStatus.ERROR_TERMINAL))
    @Test fun knowledgeQaNeedsPermissionGolden() = captureQa(KnowledgeQaPreviewFixtures.stateFor(KnowledgeQaStatus.NEEDS_PERMISSION))
    @Test fun knowledgeQaNeedsLoginGolden() = captureQa(KnowledgeQaPreviewFixtures.stateFor(KnowledgeQaStatus.NEEDS_LOGIN))
    @Test fun knowledgeQaOfflineGolden() = captureQa(KnowledgeQaPreviewFixtures.stateFor(KnowledgeQaStatus.OFFLINE))
    @Test fun knowledgeQaUnsupportedGolden() = captureQa(KnowledgeQaPreviewFixtures.stateFor(KnowledgeQaStatus.UNSUPPORTED))

    @Test
    fun knowledgeQaContentDarkGolden() = captureQa(
        state = KnowledgeQaPreviewFixtures.stateFor(KnowledgeQaStatus.CONTENT),
        darkTheme = true,
        fontScale = 1f
    )

    @Test
    fun knowledgeQaContentLargeFontGolden() = captureQa(
        state = KnowledgeQaPreviewFixtures.stateFor(KnowledgeQaStatus.CONTENT),
        darkTheme = false,
        fontScale = 2f
    )

    @Test
    fun knowledgeQaSendPreviewDarkGolden() = captureQa(
        state = KnowledgeQaPreviewFixtures.sendPreview,
        darkTheme = true,
        fontScale = 1f,
        scrollToTag = "knowledge_qa_send_preview_card"
    )

    @Test
    fun knowledgeQaSendPreviewLargeFontGolden() = captureQa(
        state = KnowledgeQaPreviewFixtures.sendPreview,
        darkTheme = false,
        fontScale = 2f,
        scrollToTag = "knowledge_qa_send_preview_card"
    )

    private fun captureCourseSpace(
        state: CourseSpaceUiState,
        darkTheme: Boolean = false,
        fontScale: Float = 1f
    ) {
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = darkTheme, fontScale = fontScale, reduceMotion = true) {
                CourseSpaceScreen(state = state, onAction = {})
            }
        }
        composeRule.onRoot().captureRoboImage()
    }

    private fun captureQa(
        state: KnowledgeQaUiState,
        darkTheme: Boolean = false,
        fontScale: Float = 1f,
        scrollToTag: String? = null
    ) {
        composeRule.setContent {
            CampusPreviewHarness(darkTheme = darkTheme, fontScale = fontScale, reduceMotion = true) {
                KnowledgeQaScreen(state = state, onAction = {}, onBack = {})
            }
        }
        scrollToTag?.let { tag ->
            composeRule.onNodeWithTag(tag).performScrollTo()
        }
        composeRule.onRoot().captureRoboImage()
    }
}
