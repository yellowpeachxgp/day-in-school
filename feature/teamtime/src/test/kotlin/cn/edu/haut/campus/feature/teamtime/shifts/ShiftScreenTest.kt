package cn.edu.haut.campus.feature.teamtime.shifts

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import cn.edu.haut.campus.core.community.ShiftAction
import cn.edu.haut.campus.core.designsystem.preview.CampusPreviewHarness
import cn.edu.haut.campus.feature.teamtime.shifts.ui.ShiftScreen
import java.time.Instant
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
class ShiftScreenTest {
    @get:Rule val compose = createComposeRule()
    private val f = ShiftPreviewFixtures
    private val calls = mutableListOf<ShiftCall>()
    private var exported = false

    private fun show(board: ShiftBoard, time: Instant = f.during, unresolved: Boolean = false) {
        compose.setContent {
            CampusPreviewHarness(reduceMotion = true) {
                ShiftScreen(
                    "示例社团", ShiftState(board.monday, board, unresolved = unresolved), time,
                    back = {}, login = {}, load = {}, submit = { draft, current -> calls += draft.call(current, time) },
                    retry = {}, exportError = false, export = { exported = true },
                )
            }
        }
    }

    @Test
    fun 空缺部长班次显示等待交接且不展示报名按钮() {
        val board = f.board()
        val open = checkNotNull(board.week).copy(
            slots = listOf(f.first.copy(leader = null, enrolled = 0, waiting = 1, today = emptyList())),
            records = emptyList(),
        )
        show(board.copy(week = open), f.before)
        val hint = "部长待交接，暂停报名和候补递补。"
        compose.onNodeWithTag("shifts_body").performScrollToNode(hasText(hint))
        compose.onNodeWithText(hint).assertIsDisplayed()
        compose.onNodeWithTag("shift_JOIN").assertDoesNotExist()
    }

    @Test
    fun 周结和确认页采用发布时的豁免规则() {
        val board = f.board(f.manager)
        val open = checkNotNull(board.week).copy(rules = f.rules.copy(exemptCredit = false))
        show(board.copy(week = open), f.after)
        compose.onNodeWithTag("shifts_body").performScrollToNode(hasText("周结"))
        compose.onNodeWithText("周结").performClick()
        compose.onNodeWithTag("shifts_body").performScrollToNode(hasTestTag("shift_CLOSE"))
        compose.onNodeWithText("豁免不抵", substring = true).assertIsDisplayed()
        compose.onNodeWithTag("shift_CLOSE").performClick()
        compose.onNodeWithText("豁免不抵", substring = true).performScrollTo().assertIsDisplayed()
        assertTrue(calls.isEmpty())
    }

    @Test
    fun 本人入口仅申报不能手动考勤() {
        show(f.board())
        compose.onNodeWithTag("shifts_body").performScrollToNode(hasTestTag("shift_REPORT"))
        compose.onNodeWithTag("shift_REPORT").assertIsDisplayed()
        compose.onNodeWithTag("shift_ATTENDANCE").assertDoesNotExist()
        compose.onNodeWithText("管理").assertDoesNotExist()
        assertTrue(calls.isEmpty())
    }

    @Test
    fun 部长选择考勤与理由后方可确认() {
        show(f.board(f.leader))
        compose.onNodeWithTag("shifts_body").performScrollToNode(hasTestTag("shift_ATTENDANCE"))
        compose.onNodeWithTag("shift_ATTENDANCE").performClick()
        compose.onNodeWithTag("shift_confirm").assertIsNotEnabled()
        compose.onNodeWithText("迟到").performScrollTo().performClick()
        compose.onNodeWithTag("shift_reason").performScrollTo().performTextInput("现场核实")
        compose.onNodeWithTag("shift_confirm").performScrollTo().performClick()
        assertEquals(ShiftAction.ATTENDANCE, calls.single().command.action)
        assertEquals("LATE", calls.single().command.body.str("mark"))
    }

    @Test
    fun 管理员只能在封账后导出() {
        val sample = f.board(f.manager)
        show(sample.copy(week = checkNotNull(sample.week).copy(status = "CLOSED")), f.after)
        compose.onNodeWithTag("shifts_body").performScrollToNode(hasText("周结"))
        compose.onNodeWithText("周结").performClick()
        compose.onNodeWithTag("shifts_body").performScrollToNode(hasTestTag("shift_export"))
        compose.onNodeWithTag("shift_export").performClick()
        assertTrue(exported)
    }

    @Test
    fun 未知提交态暂停新操作() {
        show(f.board(), unresolved = true)
        compose.onNodeWithTag("shift_retry_original").assertIsDisplayed()
        compose.onNodeWithTag("shift_REPORT").assertDoesNotExist()
    }
}
