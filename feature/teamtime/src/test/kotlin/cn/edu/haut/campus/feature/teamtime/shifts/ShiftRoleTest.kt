package cn.edu.haut.campus.feature.teamtime.shifts

import cn.edu.haut.campus.core.community.ShiftAction
import cn.edu.haut.campus.feature.teamtime.shiftClub
import cn.edu.haut.campus.feature.teamtime.state.TeamTimeGroupUi
import cn.edu.haut.campus.feature.teamtime.state.TeamTimeStatus
import cn.edu.haut.campus.feature.teamtime.state.TeamTimeUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShiftRoleTest {
    private val f = ShiftPreviewFixtures

    @Test
    fun 正式入口仅限选中的可用社团群() {
        val club = TeamTimeGroupUi(f.group, "示例", "社团", 4, "成员", "club")
        val ui = TeamTimeUiState(TeamTimeStatus.CONTENT, listOf(club), club.id)
        assertEquals(club, ui.shiftClub())
        assertEquals(club, ui.copy(status = TeamTimeStatus.PARTIAL).shiftClub())
        assertTrue(ui.copy(status = TeamTimeStatus.STALE).shiftClub() == null)
        assertTrue(ui.copy(selectedGroupId = null).shiftClub() == null)
        for (type in listOf("dorm", "study", "project")) {
            assertTrue(ui.copy(groups = listOf(club.copy(type = type))).shiftClub() == null)
        }
    }

    @Test
    fun 部长空缺或任期无效时暂停报名且交接后先等候补递补() {
        val base = f.board()
        val schedule = checkNotNull(base.week)
        val join = ShiftOption(ShiftAction.JOIN, f.first.id)
        val opening = f.first.copy(enrolled = 0, today = emptyList())
        fun shown(slot: Slot) = base.copy(week = schedule.copy(slots = listOf(slot), records = emptyList()))
        val vacancy = shown(opening.copy(leader = null))
        assertFalse(join in vacancy.options(f.before))
        assertTrue(runCatching { ShiftDraft.open(vacancy, join).call(vacancy, f.before) }.isFailure)
        assertFalse(join in shown(opening.copy(leader = f.id(99))).options(f.before))
        assertFalse(join in shown(opening.copy(waiting = 1)).options(f.before))
        assertTrue(join in shown(opening.copy(leader = f.partner)).options(f.before))
        val admin = f.board(f.manager)
        val current = admin.org.terms.single { it.member == f.leader }
        for (invalid in listOf(
            current.copy(ended = true), current.copy(role = "MEMBER"),
            current.copy(from = f.monday.plusDays(1)), current.copy(until = f.monday.minusDays(1)),
        )) {
            val board = admin.copy(org = admin.org.copy(terms = listOf(invalid) + admin.org.terms.filterNot { it == current }))
            assertFalse(join in board.options(f.before))
        }
    }

    @Test
    fun 未共享本人可候补但超限重叠任期外及满员不可报名() {
        val base = f.board()
        val schedule = checkNotNull(base.week)
        fun board(slot: Slot) = base.copy(week = schedule.copy(slots = listOf(slot), records = emptyList()))
        val join = ShiftOption(ShiftAction.JOIN, f.first.id)
        for (reason in listOf("NOT_SHARED", "BUSY")) {
            val sample = board(f.first.copy(conflicts = setOf(reason)))
            assertTrue(join in sample.options(f.before))
            val call = ShiftDraft.open(sample, join).call(sample, f.before)
            assertEquals(setOf("action", "shift_id"), call.command.body.fields.keys)
        }
        for (reason in listOf("OVERLAP", "LIMIT", "OUTSIDE_TERM")) {
            assertFalse(join in board(f.first.copy(conflicts = setOf(reason))).options(f.before))
        }
        assertFalse(join in board(f.first.copy(waiting = 1)).options(f.before))
        assertFalse(join in board(f.first).options(f.during))
        assertFalse(join in base.options(f.before))
    }

    @Test
    fun 本人申报与部长手动记录分离且交接后旧部长失权() {
        val self = f.board()
        val leader = f.board(f.leader)
        val manager = f.board(f.manager)
        val record = ShiftOption(ShiftAction.ATTENDANCE, f.record.id)
        val report = ShiftOption(ShiftAction.REPORT, f.record.id)
        assertTrue(report in self.options(f.during))
        assertFalse(record in self.options(f.during))
        assertFalse(record in manager.options(f.during))
        assertFalse(record in leader.options(f.before))
        assertTrue(record in leader.options(f.during))
        val week = checkNotNull(leader.week)
        val transferred = leader.copy(week = week.copy(slots = listOf(f.first.copy(leader = f.partner, manage = true))))
        assertFalse(record in transferred.options(f.during))
        assertFalse(record in leader.copy(org = leader.org.copy(terms = emptyList())).options(f.during))
        val draft = ShiftDraft.open(leader, record).copy(mark = "LATE", reason = "现场补录")
        val cmd = draft.call(leader, f.during).command.body
        assertEquals("LATE", cmd.str("mark"))
        assertEquals(3, cmd.obj("expected_version")?.intOrNull())
        assertTrue(runCatching { draft.call(transferred, f.during) }.isFailure)
        assertTrue(runCatching { draft.copy(reason = "").call(leader, f.during) }.isFailure)
    }

    @Test
    fun 换班须涉及的部长分班审核且不能自审或重复审批() {
        val sample = f.board(f.leader)
        val week = checkNotNull(sample.week)
        val request = f.leave.copy(kind = "SWAP", partner = f.partner, target = f.second.id)
        val review = ShiftOption(ShiftAction.REVIEW, request.id, f.first.id)
        fun allowed(row: ShiftRequest) = sample.copy(week = week.copy(requests = listOf(row))).options(f.before)
        assertTrue(review in allowed(request))
        assertFalse(review.copy(reviewSlot = f.second.id) in allowed(request))
        assertFalse(review in allowed(request.copy(partner = f.leader)))
        assertFalse(review in allowed(request.copy(approved = setOf(f.first.id))))
        assertFalse(review in allowed(request.copy(status = "OFFERED")))
        assertFalse(review in allowed(request.copy(status = "REJECTED")))
    }

    @Test
    fun 发布用组织版本而周结和更正使用周版本() {
        val admin = f.board(f.manager)
        val week = checkNotNull(admin.week)
        val newWeek = admin.copy(week = null)
        val publish = ShiftDraft.open(newWeek, ShiftOption(ShiftAction.PUBLISH)).copy(person = f.leader, reason = "发布周表")
        val call = publish.call(newWeek, f.before)
        assertEquals(5, call.command.body.obj("expected_version")?.intOrNull())
        assertFalse("shifts" in call.command.body.fields)
        val custom = publish.copy(custom = true, plans = publish.plans.map { it.copy(leader = f.leader) }).call(newWeek, f.before)
        assertFalse("leader_id" in custom.command.body.fields)
        assertEquals(4, custom.command.body.arr("shifts")?.size)
        assertNotEquals(call.key, custom.key)
        val close = ShiftOption(ShiftAction.CLOSE)
        assertFalse(close in admin.options(f.during))
        assertTrue(close in admin.options(f.after))
        val correction = ShiftOption(ShiftAction.CORRECT, f.record.id)
        assertFalse(correction in admin.options(f.after))
        val closed = admin.copy(week = week.copy(status = "CLOSED"))
        assertTrue(correction in closed.options(f.after))
        assertFalse(correction in admin.copy(week = week.copy(status = "CANCELLED")).options(f.after))
    }
}
