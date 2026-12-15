package cn.edu.haut.campus.feature.teamtime.shifts

import cn.edu.haut.campus.core.community.GroupMemberRoster
import cn.edu.haut.campus.core.community.ShiftAction
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

internal val beijing: ZoneId = ZoneId.of("Asia/Shanghai")
internal fun Instant.monday(): LocalDate =
    atZone(beijing).toLocalDate().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

internal data class ShiftRules(
    val days: List<Int>, val start: String, val end: String, val location: String,
    val capacity: Int, val waiting: Int, val limit: Int,
    val absenceCredit: Boolean, val leaveCredit: Boolean, val substituteCredit: Boolean, val exemptCredit: Boolean = true,
)

internal data class Term(val member: String, val role: String, val from: LocalDate, val until: LocalDate, val ended: Boolean) {
    fun covers(day: LocalDate) = !ended && day in from..until
}

internal data class Organization(
    val group: String, val me: String, val manager: Boolean, val version: Int,
    val ruleVersion: Int, val rules: ShiftRules, val terms: List<Term>, val weeks: Map<LocalDate, String>,
)

internal data class Slot(
    val id: String, val day: Int, val start: String, val end: String, val location: String,
    val capacity: Int, val waitCapacity: Int, val enrolled: Int, val waiting: Int,
    val conflicts: Set<String>, val leader: String?, val manage: Boolean, val today: List<String>,
) {
    fun date(monday: LocalDate): LocalDate = monday.plusDays(day - 1L)
    fun time(monday: LocalDate, at: String = start): Instant =
        date(monday).atTime(LocalTime.parse(at)).atZone(beijing).toInstant()
}

internal data class Registration(
    val id: String, val slot: String, val member: String, val status: String,
    val substitute: Boolean, val mark: String, val claim: String?, val verification: String?, val position: Int?,
    val reason: String?, val reportReason: String?, val verificationReason: String?,
)

internal data class ShiftRequest(
    val id: String, val registration: String, val slot: String, val member: String, val partner: String?,
    val target: String?, val kind: String, val status: String, val approved: Set<String>, val reason: String?,
) {
    val related get() = listOfNotNull(slot, target)
    val pending get() = status == "PENDING" || status == "OFFERED"
}

internal data class Totals(
    val member: String, val expected: Int, val present: Int, val late: Int, val leave: Int,
    val absent: Int, val exempt: Int, val pending: Int, val credited: Int, val records: List<String>,
)

internal data class Audit(
    val at: Instant, val actor: String?, val action: String, val resource: String,
    val before: String, val after: String, val reason: String?,
)

internal data class ShiftWeek(
    val version: Int, val ruleVersion: Int, val rules: ShiftRules, val status: String,
    val slots: List<Slot>, val records: List<Registration>, val requests: List<ShiftRequest>,
    val totals: List<Totals>, val history: List<Audit>,
)

internal data class ShiftBoard(
    val org: Organization, val monday: LocalDate, val week: ShiftWeek?,
    val roster: GroupMemberRoster, val localBusy: Set<String>?,
) {
    val me get() = org.me
    fun name(id: String?): String = when (id) {
        null -> "待交接"
        me -> "我"
        else -> roster.members.firstOrNull { it.memberId == id }?.label ?: "历史成员·" + id.takeLast(4)
    }

    fun memberOn(day: LocalDate): Boolean = org.terms.any { it.member == me && it.covers(day) }

    /** 普通成员只看得到本人任期，其他部长以云端复核后仍在班次上的群成员为准。 */
    fun leaderOnDuty(slot: Slot, today: LocalDate): Boolean {
        val id = slot.leader ?: return false
        if (roster.members.none { it.memberId == id }) return false
        val term = org.terms.singleOrNull { it.member == id } ?: return !org.manager && id != me
        return term.role == "LEADER" && term.covers(today) && term.covers(slot.date(monday))
    }

    fun canLead(slot: Slot, today: LocalDate): Boolean =
        slot.manage && slot.leader == me && leaderOnDuty(slot, today)

    /** 所有操作均由界面与提交前复核共用，管理员不自动获得当班部长的考勤权。 */
    fun options(now: Instant): List<ShiftOption> = buildList {
        val day = now.atZone(beijing).toLocalDate()
        val member = memberOn(day)
        val manager = org.manager && roster.canInvite
        if (manager) {
            add(ShiftOption(ShiftAction.CONFIGURE))
            if (org.ruleVersion > 0) {
                add(ShiftOption(ShiftAction.TERM))
                org.terms.filterNot { it.ended }.forEach { add(ShiftOption(ShiftAction.END_TERM, it.member)) }
            }
        }
        val schedule = week
        if (schedule == null) {
            if (manager && org.ruleVersion > 0 && monday.plusDays(6) >= day) add(ShiftOption(ShiftAction.PUBLISH))
            return@buildList
        }
        if (schedule.status == "CANCELLED") return@buildList
        val open = schedule.status == "OPEN"
        if (manager && open && schedule.slots.isNotEmpty()) {
            if (schedule.slots.all { it.time(monday) > now }) add(ShiftOption(ShiftAction.CANCEL_WEEK))
            if (schedule.slots.all { it.time(monday, it.end) <= now }) add(ShiftOption(ShiftAction.CLOSE))
        }
        for (slot in schedule.slots) {
            val before = slot.time(monday) > now
            val rows = schedule.records.filter { it.slot == slot.id }
            if (manager && open) {
                add(ShiftOption(ShiftAction.ASSIGN, slot.id))
                if (before) add(ShiftOption(ShiftAction.EDIT, slot.id))
            }
            val full = slot.enrolled >= slot.capacity && slot.waiting >= slot.waitCapacity
            val pendingPromotion = slot.waiting > 0 && slot.enrolled < slot.capacity
            if (member && open && before && !full && !pendingPromotion && leaderOnDuty(slot, day) &&
                memberOn(slot.date(monday)) &&
                slot.conflicts.all { it in setOf("BUSY", "NOT_SHARED") } &&
                rows.none { it.member == me && it.status in setOf("ENROLLED", "WAITLISTED") }
            ) add(ShiftOption(ShiftAction.JOIN, slot.id))
            for (row in rows) {
                val self = row.member == me
                if (open && before && self && member && row.status in setOf("ENROLLED", "WAITLISTED")) {
                    add(ShiftOption(ShiftAction.WITHDRAW, row.id))
                    if (row.status == "ENROLLED" && schedule.requests.none { it.registration == row.id && it.pending }) {
                        add(ShiftOption(ShiftAction.LEAVE, row.id))
                        add(ShiftOption(ShiftAction.SUBSTITUTE, row.id))
                        if (schedule.slots.any { it != slot && it.time(monday) > now }) add(ShiftOption(ShiftAction.SWAP, row.id))
                    }
                }
                if (before || row.status !in setOf("ENROLLED", "ON_LEAVE")) continue
                when {
                    self && member && open -> {
                        if (row.status == "ENROLLED") add(ShiftOption(ShiftAction.REPORT, row.id))
                        if (row.mark != "PENDING") add(ShiftOption(ShiftAction.VERIFY, row.id))
                    }
                    !self && open && canLead(slot, day) && row.status == "ENROLLED" ->
                        add(ShiftOption(ShiftAction.ATTENDANCE, row.id))
                    !self && manager && !open -> add(ShiftOption(ShiftAction.CORRECT, row.id))
                }
            }
            if (!open || !member) continue
            for (request in schedule.requests.filter { it.pending }) {
                if (request.slot == slot.id) {
                    if (request.member == me) add(ShiftOption(ShiftAction.WITHDRAW_REQUEST, request.id))
                    if (request.status == "OFFERED" && request.partner == me) add(ShiftOption(ShiftAction.RESPOND, request.id))
                }
                if (request.status == "PENDING" && slot.id in request.related && slot.id !in request.approved &&
                    request.member != me && request.partner != me && canLead(slot, day)
                ) add(ShiftOption(ShiftAction.REVIEW, request.id, slot.id))
            }
        }
    }
}

// 云端读取开放周时会按读取时刻重新计算过期与交接事件。只在比较时忽略这些系统事件的时刻。
private val reconciledActions = setOf("VOID", "VACATE", "RESET_REVIEW", "DEPART", "PROMOTE")

internal fun ShiftBoard.sameForAction(other: ShiftBoard): Boolean {
    val shown = week ?: return this == other
    val live = other.week ?: return false
    if (shown.status != "OPEN" || shown.history.size != live.history.size) return this == other
    if (copy(week = shown.copy(history = live.history)) != other) return false
    return shown.history.indices.all { index ->
        val a = shown.history[index]
        val b = live.history[index]
        if (a.actor == null && a.action in reconciledActions) a.copy(at = b.at) == b else a == b
    }
}

internal data class ShiftOption(val action: ShiftAction, val resource: String = "", val reviewSlot: String? = null)
