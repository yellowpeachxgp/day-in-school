package cn.edu.haut.campus.feature.teamtime.shifts

import cn.edu.haut.campus.core.community.ShiftAction
import java.time.Clock
import java.time.LocalDate
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ShiftControllerTest {
    private val f = ShiftPreviewFixtures
    private val clock = Clock.fixed(f.before, beijing)
    private val initial = f.board()
    private val leave = ShiftDraft.open(initial, ShiftOption(ShiftAction.LEAVE, f.record.id)).copy(reason = "合成申请")

    private inner class Fake : ShiftGateway {
        var board = initial
        var writeFailure: ShiftFailure? = null
        var readFailure: ShiftFailure? = null
        var wait: CompletableDeferred<Unit>? = null
        val calls = mutableListOf<ShiftCall>()
        override suspend fun read(monday: LocalDate): ShiftBoard {
            wait?.await()
            readFailure?.let { throw ShiftException(it) }
            return board.copy(monday = monday)
        }
        override suspend fun submit(call: ShiftCall) {
            calls += call
            writeFailure?.let { throw ShiftException(it) }
        }
        override suspend fun export(board: ShiftBoard) = error("普通成员不能导出")
    }

    @Test
    fun 重复点击只提交一次且未知结果保留原键和原请求() = runTest {
        val api = Fake()
        val controller = ShiftController(this, { api }, clock)
        controller.refresh()
        advanceUntilIdle()
        api.writeFailure = ShiftFailure.UNKNOWN
        repeat(2) { controller.submit(leave, initial) }
        advanceUntilIdle()
        assertTrue(controller.state.value.unresolved)
        assertEquals(1, api.calls.size)
        controller.refresh(f.monday.plusWeeks(1))
        assertEquals(f.monday, controller.state.value.monday)
        api.writeFailure = null
        controller.retryOriginal()
        advanceUntilIdle()
        assertEquals(2, api.calls.size)
        assertTrue(api.calls.first() === api.calls.last())
        assertFalse(controller.state.value.unresolved)
    }

    @Test
    fun 交接或版本变化不提交且拒绝后清除明细() = runTest {
        val api = Fake()
        val controller = ShiftController(this, { api }, clock)
        controller.refresh()
        advanceUntilIdle()
        api.board = initial.copy(week = checkNotNull(initial.week).copy(version = 10))
        controller.submit(leave, initial)
        advanceUntilIdle()
        assertTrue(api.calls.isEmpty())
        assertEquals(10, controller.state.value.board?.week?.version)
        api.readFailure = ShiftFailure.DENIED
        controller.refresh()
        advanceUntilIdle()
        assertNull(controller.state.value.board)
        assertEquals(ShiftFailure.DENIED, controller.state.value.failure)
    }

    @Test
    fun 过期申请重复读取只改变系统时间仍可按所见版本周结() = runTest {
        val api = Fake()
        val admin = f.board(f.manager)
        val expired = Audit(f.after, null, "VOID", f.leave.id, "待核对", "已失效", null)
        val week = checkNotNull(admin.week).copy(
            requests = listOf(f.leave.copy(status = "VOID")), history = listOf(expired),
        )
        val shown = admin.copy(week = week)
        api.board = shown
        val controller = ShiftController(this, { api }, Clock.fixed(f.after, beijing))
        controller.refresh()
        advanceUntilIdle()
        val draft = ShiftDraft.open(shown, ShiftOption(ShiftAction.CLOSE)).copy(reason = "已核实")
        api.board = shown.copy(week = week.copy(history = listOf(expired.copy(at = f.after.plusSeconds(1)))))
        controller.recheck()
        advanceUntilIdle()
        assertEquals(shown, controller.state.value.board)
        controller.submit(draft, shown)
        advanceUntilIdle()
        assertEquals(ShiftAction.CLOSE, api.calls.single().option.action)
        assertEquals(week.version, api.calls.single().version)
    }

    @Test
    fun 周结仍拒绝同版本业务变化和人工审计变化() = runTest {
        val admin = f.board(f.manager)
        val expired = Audit(f.after, null, "VOID", f.leave.id, "待核对", "已失效", null)
        val manual = expired.copy(action = "ATTENDANCE", actor = f.leader)
        val week = checkNotNull(admin.week).copy(history = listOf(expired, manual))
        val shown = admin.copy(week = week)
        val draft = ShiftDraft.open(shown, ShiftOption(ShiftAction.CLOSE)).copy(reason = "已核实")
        for (changed in listOf(
            week.copy(version = week.version + 1),
            week.copy(totals = listOf(f.totals.copy(pending = 0))),
            week.copy(records = listOf(f.record.copy(mark = "EXEMPT"))),
            week.copy(history = listOf(expired.copy(after = "已通过"), manual)),
            week.copy(history = listOf(expired, manual.copy(at = f.after.plusSeconds(1)))),
        )) {
            val api = Fake().apply { board = shown }
            val controller = ShiftController(this, { api }, Clock.fixed(f.after, beijing))
            controller.refresh()
            advanceUntilIdle()
            api.board = shown.copy(week = changed)
            controller.submit(draft, shown)
            advanceUntilIdle()
            assertTrue(api.calls.isEmpty())
            assertEquals(changed, controller.state.value.board?.week)
        }
    }

    @Test
    fun 发生版本冲突后先回读且不自动再写() = runTest {
        val api = Fake()
        val controller = ShiftController(this, { api }, clock)
        controller.refresh()
        advanceUntilIdle()
        api.writeFailure = ShiftFailure.CHANGED
        controller.submit(leave, initial)
        advanceUntilIdle()
        assertFalse(controller.state.value.unresolved)
        assertEquals(initial, controller.state.value.board)
        assertTrue(controller.state.value.message.orEmpty().contains("冲突"))
        controller.retryOriginal()
        advanceUntilIdle()
        assertEquals(1, api.calls.size)
    }

    @Test
    fun 离开页面撤销在途请求且切周无旧记录() = runTest {
        val api = Fake()
        val controller = ShiftController(this, { api }, clock)
        api.wait = CompletableDeferred()
        controller.refresh()
        runCurrent()
        controller.hide()
        api.wait?.complete(Unit)
        advanceUntilIdle()
        assertNull(controller.state.value.board)
        api.board = initial.copy(week = null)
        controller.refresh(f.monday.plusWeeks(1))
        advanceUntilIdle()
        assertEquals(f.monday.plusWeeks(1), controller.state.value.monday)
        assertNull(controller.state.value.board?.week)
    }
}
