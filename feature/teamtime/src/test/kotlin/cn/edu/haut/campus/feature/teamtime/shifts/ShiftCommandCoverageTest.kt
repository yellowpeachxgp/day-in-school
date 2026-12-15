package cn.edu.haut.campus.feature.teamtime.shifts

import cn.edu.haut.campus.core.community.ShiftAction
import cn.edu.haut.campus.core.model.json.Json
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShiftCommandCoverageTest {
    private val f = ShiftPreviewFixtures

    @Test
    fun 按角色和周状态实际构造全部命令且不夹带无关字段() {
        val seen = mutableSetOf<ShiftAction>()
        fun build(board: ShiftBoard, time: Instant, action: ShiftAction) {
            val option = board.options(time).first { it.action == action }
            val person = if (action in listOf(ShiftAction.PUBLISH, ShiftAction.ASSIGN)) f.leader else f.partner
            val draft = ShiftDraft.open(board, option).copy(
                person = person, targetSlot = f.second.id, mark = "LATE", decision = false,
                from = f.monday.toString(), until = f.monday.plusWeeks(4).toString(), role = "MEMBER",
                reason = "合成理由",
            )
            val call = draft.call(board, time)
            assertEquals(action.organization, call.week == null)
            val fields = call.command.body.fields
            assertEquals(action.versioned, "expected_version" in fields)
            assertEquals(action != ShiftAction.JOIN, "reason" in fields)
            assertEquals(action.name, call.command.body.str("action"))
            if (action == ShiftAction.RESPOND) assertEquals(false, fields["accept"]?.boolOrNull())
            if (action == ShiftAction.VERIFY) assertEquals(false, fields["agree"]?.boolOrNull())
            if (action == ShiftAction.REVIEW) assertEquals(false, fields["approve"]?.boolOrNull())
            seen += action
        }
        val admin = f.board(f.manager)
        val member = f.board()
        val leader = f.board(f.leader)
        val partner = f.board(f.partner)
        val registered = checkNotNull(member.week)
        val open = checkNotNull(admin.week)
        listOf(
            ShiftAction.CONFIGURE, ShiftAction.TERM, ShiftAction.END_TERM, ShiftAction.EDIT,
            ShiftAction.ASSIGN, ShiftAction.CANCEL_WEEK,
        ).forEach { build(admin, f.before, it) }
        build(admin.copy(week = null), f.before, ShiftAction.PUBLISH)
        build(member.copy(week = registered.copy(records = emptyList())), f.before, ShiftAction.JOIN)
        listOf(ShiftAction.WITHDRAW, ShiftAction.LEAVE, ShiftAction.SWAP, ShiftAction.SUBSTITUTE).forEach {
            build(member, f.before, it)
        }
        build(member.copy(week = registered.copy(requests = listOf(f.leave))), f.before, ShiftAction.WITHDRAW_REQUEST)
        val offer = f.leave.copy(kind = "SUBSTITUTE", partner = f.partner, status = "OFFERED")
        build(partner.copy(week = checkNotNull(partner.week).copy(requests = listOf(offer))), f.before, ShiftAction.RESPOND)
        build(leader.copy(week = checkNotNull(leader.week).copy(requests = listOf(f.leave))), f.before, ShiftAction.REVIEW)
        build(member, f.during, ShiftAction.REPORT)
        build(leader, f.during, ShiftAction.ATTENDANCE)
        build(member.copy(week = registered.copy(records = listOf(f.record.copy(mark = "LATE")))), f.during, ShiftAction.VERIFY)
        build(admin, f.after, ShiftAction.CLOSE)
        build(admin.copy(week = open.copy(status = "CLOSED")), f.after, ShiftAction.CORRECT)
        assertEquals(ShiftAction.entries.toSet(), seen)
    }

    @Test
    fun 不相干回执不得当成本次手动考勤已确认() {
        val board = f.board(f.leader)
        val option = ShiftOption(ShiftAction.ATTENDANCE, f.record.id)
        val call = ShiftDraft.open(board, option).copy(mark = "LATE", reason = "当班核对").call(board, f.during)
        val data = """{"action":"ATTENDANCE","resource_id":"${f.record.id}","version":4,"group_id":"${f.group}",
            "status":"LATE","week_start":"${f.monday}"}"""
        ShiftCodec.receipt(Json.parse(data), call)
        assertTrue(runCatching { ShiftCodec.receipt(Json.parse(data.replace(f.record.id, f.id(42))), call) }.isFailure)
        assertTrue(runCatching {
            ShiftCodec.receipt(Json.parse(data.replace(f.monday.toString(), f.monday.plusWeeks(1).toString())), call)
        }.isFailure)
    }
}
