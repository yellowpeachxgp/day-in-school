package cn.edu.haut.campus.feature.teamtime.shifts

import cn.edu.haut.campus.core.community.GroupMemberInfo
import cn.edu.haut.campus.core.community.GroupMemberRole
import cn.edu.haut.campus.core.community.GroupMemberRoster
import java.time.Instant
import java.time.LocalDate

/** 仅用于预览和合成回归。实际班次、规则和角色均由云端提供。 */
internal object ShiftPreviewFixtures {
    val monday: LocalDate = LocalDate.parse("2026-12-14")
    val before: Instant = Instant.parse("2026-12-14T10:00:00Z")
    val during: Instant = Instant.parse("2026-12-14T11:30:00Z")
    val after: Instant = Instant.parse("2026-12-19T00:00:00Z")
    fun id(n: Int) = "00000000-0000-4000-8000-" + n.toString().padStart(12, '0')
    val group = id(1)
    val member = id(2)
    val partner = id(3)
    val leader = id(4)
    val manager = id(5)
    val rules = ShiftRules(listOf(1, 3, 4, 5), "19:00", "21:00", "F01 W111", 1, 1, 1, false, false, true)
    val first = Slot(
        id(6), 1, "19:00", "21:00", "F01 W111", 1, 1, 1, 0,
        setOf("NOT_SHARED"), leader, false, listOf(member),
    )
    val second = first.copy(id = id(7), day = 3, leader = partner, today = emptyList(), enrolled = 0)
    val record = Registration(
        id(8), first.id, member, "ENROLLED", false, "PENDING", null, null, null, null, null, null,
    )
    val leave = ShiftRequest(id(9), record.id, first.id, member, null, null, "LEAVE", "PENDING", emptySet(), "合成事由")
    val totals = Totals(member, 1, 0, 0, 0, 0, 0, 1, 0, listOf(record.id))

    fun board(actor: String = member): ShiftBoard {
        val admin = actor == manager
        val people = listOf(member, partner, leader, manager)
        val roster = GroupMemberRoster(people.mapIndexed { n, id ->
            GroupMemberInfo(id, "示例成员$n", if (id == manager) GroupMemberRole.OWNER else GroupMemberRole.MEMBER, id == actor)
        })
        val terms = people.filter { admin || actor == it }.map {
            Term(it, if (it in listOf(leader, partner)) "LEADER" else "MEMBER", monday, monday.plusWeeks(5), false)
        }
        val org = Organization(group, actor, admin, 5, 2, rules, terms, mapOf(monday to "OPEN"))
        val visible = if (actor in listOf(member, leader, manager)) listOf(record) else emptyList()
        return ShiftBoard(
            org, monday,
            ShiftWeek(
                3, 2, rules, "OPEN", listOf(first.copy(manage = actor == leader), second.copy(manage = actor == partner)),
                visible, emptyList(), if (admin || actor == member) listOf(totals) else emptyList(), emptyList(),
            ),
            roster, setOf(second.id),
        )
    }

    val loading = ShiftState(monday, working = true)
    val empty = ShiftState(monday, board().copy(week = null))
    val content = ShiftState(monday, board())
    val partial = content.copy(board = board().copy(localBusy = null))
    val uncertain = content.copy(unresolved = true)
    val failures = ShiftFailure.entries.map { ShiftState(monday, failure = it) }
}
