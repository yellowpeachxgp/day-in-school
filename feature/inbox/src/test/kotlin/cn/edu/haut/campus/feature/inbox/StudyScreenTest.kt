package cn.edu.haut.campus.feature.inbox

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.core.inbox.StudyTextSource
import cn.edu.haut.campus.core.inbox.android.StudyBoard
import cn.edu.haut.campus.feature.inbox.preview.InboxPreviewFixtures
import cn.edu.haut.campus.feature.inbox.preview.StudyPreviewFixtures
import cn.edu.haut.campus.feature.inbox.state.InboxScreenStatus
import cn.edu.haut.campus.feature.inbox.ui.InboxScreen
import cn.edu.haut.campus.feature.inbox.ui.StudyAction
import cn.edu.haut.campus.feature.inbox.ui.StudyScreen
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
@Config(sdk = [36])
class StudyScreenTest {
    @get:Rule val compose = createComposeRule()
    private val fixtures = StudyPreviewFixtures
    private val actions = mutableListOf<StudyAction>()
    private var board by mutableStateOf(fixtures.empty)
    private var text by mutableStateOf<String?>(null)

    private fun render() {
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                StudyScreen(
                    board, false, null, fixtures.zone, fixtures.now, text,
                    onEdit = { text = it },
                    preview = { StudyTextSource.preview(it, fixtures.zone) },
                    onAction = { actions += it },
                    onBack = {}
                )
            }
        }
    }

    @Test
    fun 收件箱列表和原文都可进入且未授权时不出现() {
        var screen by mutableStateOf(InboxPreviewFixtures.emptyState)
        var allowed by mutableStateOf(false)
        val opened = mutableListOf<String>()
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                InboxScreen(
                    state = screen,
                    onOpenStudy = if (allowed) ({ value: String -> opened += value }) else null,
                    onAction = {}
                )
            }
        }
        compose.onNodeWithTag("inbox_study_entry").assertDoesNotExist()
        compose.runOnIdle { allowed = true }
        compose.onNodeWithTag("inbox_study_entry").assertIsDisplayed().performClick()
        val detail = checkNotNull(InboxPreviewFixtures.detailState.detail).copy(extractedText = fixtures.homework)
        compose.runOnIdle { screen = screen.copy(detail = detail) }
        compose.onNodeWithTag("inbox_study_original").performScrollTo().performClick()
        assertEquals(listOf("", fixtures.homework), opened)
    }

    @Test
    fun 核对前不保存且原文一改确认立即失效() {
        board = fixtures.content
        text = fixtures.homework.replace("待提交", "已提交")
        render()
        compose.onNodeWithTag("study_confirm").assertDoesNotExist()
        compose.onNodeWithTag("study_preview").performScrollTo().performClick()
        compose.onNodeWithText("上次记录").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("无需提醒 · 已提交").performScrollTo().assertIsDisplayed()
        assertTrue(actions.isEmpty())
        compose.runOnIdle { text = "课程：示例历史|截止：明晚" }
        compose.onNodeWithTag("study_confirm").assertDoesNotExist()
        compose.onNodeWithTag("study_preview").performScrollTo().performClick()
        compose.onNodeWithTag("study_confirm").assertDoesNotExist()
        compose.runOnIdle { text = fixtures.homework }
        compose.onNodeWithTag("study_preview").performScrollTo().performClick()
        compose.onNodeWithTag("study_confirm").performScrollTo().performClick()
        assertEquals(listOf(StudyAction.Confirm(board.records, fixtures.homework)), actions)
    }

    @Test
    fun 仅有明确未完成和截止依据才可选择提醒() {
        assertEquals(InboxScreenStatus.entries.toSet(), fixtures.states.keys)
        val row = fixtures.examples.first()
        fun single(index: Int): StudyBoard = fixtures.empty.copy(records = listOf(fixtures.examples[index]))
        board = single(0).copy(notificationsAllowed = false)
        render()
        compose.onNodeWithTag("study_list").performScrollToNode(hasText("提前 60 分钟提醒"))
        compose.onNodeWithText("提前 60 分钟提醒").assertIsNotEnabled()
        compose.runOnIdle { board = single(0) }
        compose.onNodeWithTag("study_list").performScrollToNode(hasText("提前 60 分钟提醒"))
        compose.onNodeWithText("提前 60 分钟提醒").performClick()
        compose.runOnIdle { board = single(0).copy(scheduled = mapOf(row.revision to 60)) }
        compose.onNodeWithTag("study_list").performScrollToNode(hasText("取消提醒"))
        compose.onNodeWithText("取消提醒").performClick()
        assertEquals(listOf(StudyAction.Remind(row.revision, 60), StudyAction.Remind(row.revision, null)), actions)
        for (index in 2..6) {
            compose.runOnIdle { board = single(index) }
            compose.onNodeWithText("提前 10 分钟提醒").assertDoesNotExist()
        }
    }
}
