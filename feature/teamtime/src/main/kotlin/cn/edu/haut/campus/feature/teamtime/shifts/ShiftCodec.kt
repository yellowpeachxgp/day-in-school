package cn.edu.haut.campus.feature.teamtime.shifts

import cn.edu.haut.campus.core.community.GroupMemberRoster
import cn.edu.haut.campus.core.community.GroupShiftCommand
import cn.edu.haut.campus.core.community.ShiftAction
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

internal fun String.json() = JsonValue.Str(this)
internal fun Int.json() = JsonValue.Num(toString())
private fun JsonValue.text(key: String) = requireNotNull(str(key)).also { require(it.isNotBlank()) }
private fun JsonValue.flag(key: String) = requireNotNull(obj(key)?.boolOrNull())
private fun JsonValue.rows(key: String) = requireNotNull(arr(key))
private fun JsonValue.int(key: String) = (obj(key) as JsonValue.Num).literal.toInt().also { require(it >= 0) }
private val idPattern = Regex("[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}")
private fun String.id() = also { require(idPattern.matches(it)) }
private fun JsonValue.id(key: String) = text(key).id()
private fun JsonValue.ids(key: String) = rows(key).map { requireNotNull(it.stringOrNull()).id() }
private fun JsonValue.date(key: String) = LocalDate.parse(text(key))
private fun JsonValue.weekStatus() = text("status").also { require(it in setOf("OPEN", "CANCELLED", "CLOSED")) }

internal object ShiftCodec {
    private fun rules(raw: JsonValue): ShiftRules {
        val rules = requireNotNull(raw.obj("rules"))
        GroupShiftCommand(ShiftAction.CONFIGURE, mapOf("rules" to rules, "reason" to "核对".json(), "expected_version" to 0.json()))
        return ShiftRules(
            rules.rows("days").map { (it as JsonValue.Num).literal.toInt() },
            rules.text("start"), rules.text("end"), rules.text("location"),
            rules.int("capacity"), rules.int("waitlist_capacity"), rules.int("weekly_limit"),
            rules.flag("credit_absence"), rules.flag("credit_leave"), rules.flag("credit_substitute"),
            rules.obj("credit_exempt")?.let { requireNotNull(it.boolOrNull()) } ?: true,
        )
    }

    fun organization(raw: JsonValue, group: String, school: String, roster: GroupMemberRoster): Organization {
        require(raw.id("group_id") == group && raw.text("school_id") == school)
        val me = raw.id("my_member_id")
        require(roster.members.single { it.isSelf }.memberId == me)
        val manager = raw.flag("manager")
        require(manager == roster.canInvite)
        val terms = raw.rows("terms").filter { manager || it.id("member_id") == me }.map {
            val role = it.text("role")
            require(role in setOf("MEMBER", "LEADER"))
            Term(it.id("member_id"), role, it.date("valid_from"), it.date("valid_until"), it.flag("ended"))
        }
        require(terms.distinctBy { it.member }.size == terms.size && terms.all { it.from <= it.until })
        val weeks = raw.rows("weeks").associate {
            val monday = it.date("week_start")
            require(monday.dayOfWeek == DayOfWeek.MONDAY)
            it.int("version")
            monday to it.weekStatus()
        }
        require(weeks.size == raw.rows("weeks").size)
        return Organization(group, me, manager, raw.int("version"), raw.int("rule_version"), rules(raw), terms, weeks)
    }

    fun week(raw: JsonValue, org: Organization, monday: LocalDate, now: Instant): ShiftWeek {
        require(raw.id("group_id") == org.group && raw.date("week_start") == monday)
        require(raw.id("my_member_id") == org.me && raw.flag("manager") == org.manager)
        val today = now.atZone(beijing).toLocalDate()
        val status = raw.weekStatus()
        val slots = raw.rows("shifts").map { row ->
            val day = row.int("day")
            val date = monday.plusDays(day - 1L)
            val leader = row.str("leader_id")?.id()
            val manage = row.flag("can_manage") && leader == org.me && org.terms.any {
                it.member == org.me && it.role == "LEADER" && it.covers(today) && it.covers(date)
            }
            val current = if (date == today && status != "CANCELLED" && row.obj("today") != null) row.ids("today") else emptyList()
            Slot(
                row.id("shift_id"), day, row.text("start"), row.text("end"), row.text("location"),
                row.int("capacity"), row.int("waitlist_capacity"), row.int("enrolled"), row.int("waiting"),
                row.rows("conflicts").map { requireNotNull(it.stringOrNull()) }.toSet(), leader, manage, current,
            ).also {
                require(it.day in 1..7 && it.capacity in 1..100 && it.waitCapacity <= 200 &&
                    it.enrolled <= it.capacity && it.waiting <= it.waitCapacity && it.today.size <= it.enrolled)
                require(it.time(monday) < it.time(monday, it.end))
            }
        }.sortedBy { it.time(monday) }
        val byId = slots.associateBy { it.id }
        require(slots.isNotEmpty() && byId.size == slots.size)
        val readable = mutableSetOf<String>()
        val records = raw.rows("registrations").mapNotNull { row ->
            val id = row.id("registration_id")
            val slot = byId.getValue(row.id("shift_id"))
            val member = row.id("member_id")
            val direct = member == org.me || slot.manage
            if (!direct && !org.manager) return@mapNotNull null
            if (direct) readable += id
            Registration(
                id, slot.id, member, row.text("status"), row.flag("substitute"), row.text("mark"),
                row.str("report"), row.str("verification"), row.obj("position")?.let { row.int("position") },
                row.str("reason").takeIf { direct }, row.str("report_reason").takeIf { direct },
                row.str("verification_reason").takeIf { direct },
            ).also {
                require(it.status in setOf("ENROLLED", "WAITLISTED", "WITHDRAWN", "ON_LEAVE", "REPLACED", "CANCELLED", "DEPARTED"))
                require(it.mark in marks)
            }
        }
        require(records.distinctBy { it.id }.size == records.size)
        val requests = raw.rows("requests").mapNotNull { row ->
            val id = row.id("request_id")
            val member = row.id("member_id")
            val partner = row.str("partner_id")?.id()
            val slot = byId.getValue(row.id("shift_id"))
            val target = row.str("target_shift_id")?.let { byId.getValue(it) }
            val direct = member == org.me || (partner != org.me && (slot.manage || target?.manage == true))
            if (!direct && !org.manager && partner != org.me) return@mapNotNull null
            if (member == org.me || (partner != org.me && slot.manage)) readable += id
            ShiftRequest(
                id, row.id("registration_id"), slot.id, member, partner, target?.id, row.text("kind"),
                row.text("status"), row.ids("approved_shifts").toSet(), row.str("reason").takeIf { direct },
            ).also {
                require(it.kind in setOf("LEAVE", "SWAP", "SUBSTITUTE"))
                require(it.status in setOf("OFFERED", "PENDING", "APPROVED", "REJECTED", "WITHDRAWN", "VOID"))
            }
        }
        val history = raw.rows("history").mapNotNull { event ->
            val resource = event.text("resource_id")
            if (resource !in readable && !org.manager) return@mapNotNull null
            Audit(
                Instant.parse(event.text("at")), event.str("actor_id")?.id(), event.text("action"), resource,
                auditValue(event.obj("before")), auditValue(event.obj("after")),
                event.str("reason").takeIf { resource in readable },
            )
        }
        val totals = raw.rows("statistics").filter { org.manager || it.id("member_id") == org.me }.map(::totals)
        return ShiftWeek(raw.int("version"), raw.int("rule_version"), rules(raw), status, slots, records, requests, totals, history)
    }

    // 审计对象可含嵌套登记及其未脱敏备注。只摘取状态变化，不渲染原始对象。
    private fun auditValue(raw: JsonValue?): String {
        val data = requireNotNull(raw?.asObjOrNull)
        return buildList {
            for (key in listOf("status", "mark", "verification", "report")) data.str(key)?.let { add(shiftLabel(it)) }
            data.str("leader_id")?.let { add("部长尾号 " + it.id().takeLast(8)) }
            data.str("location")?.let { add("地点 " + it.take(80)) }
            data.obj("capacity")?.let { add("正选 " + data.int("capacity")) }
            data.obj("waitlist_capacity")?.let { add("候补 " + data.int("waitlist_capacity")) }
            data.arr("approved_shifts")?.let { add("已审核 " + it.size + " 班") }
        }.joinToString(" · ").ifBlank { "—" }
    }

    private fun totals(row: JsonValue) = Totals(
        row.id("member_id"), row.int("expected"), row.int("present"), row.int("late"), row.int("leave"),
        row.int("absent"), row.int("exempt"), row.int("pending"), row.int("credited"), row.ids("records"),
    )

    fun receipt(data: JsonValue, call: ShiftCall) {
        require(data.id("group_id") == call.group && data.text("action") == call.command.action.name)
        require(data.str("week_start") == call.week?.toString())
        val id = data.text("resource_id")
        when (call.command.action) {
            ShiftAction.CONFIGURE -> require(id == call.group)
            ShiftAction.TERM -> require(id == call.command.body.str("member_id"))
            ShiftAction.PUBLISH, ShiftAction.CLOSE, ShiftAction.CANCEL_WEEK -> require(id == call.week.toString())
            ShiftAction.JOIN, ShiftAction.LEAVE, ShiftAction.SUBSTITUTE, ShiftAction.SWAP -> id.id()
            else -> require(id == call.option.resource)
        }
        data.text("status")
        val version = data.int("version")
        if (call.command.action.versioned && call.command.action != ShiftAction.PUBLISH) require(version > call.version)
    }

    /** 逐字段重建导出，绝不透传服务端原始对象。 */
    fun export(data: JsonValue, board: ShiftBoard): String {
        val week = requireNotNull(board.week)
        require(board.org.manager && board.roster.canInvite && week.status == "CLOSED")
        require(data.id("group_id") == board.org.group && data.date("week_start") == board.monday)
        require(data.int("version") == week.version && data.int("rule_version") == week.ruleVersion)
        val stats = data.rows("statistics").map(::totals)
        require(stats.sortedBy { it.member } == week.totals.sortedBy { it.member })
        return Json.canonical(JsonValue.Obj(mapOf(
            "group_id" to board.org.group.json(), "week_start" to board.monday.toString().json(),
            "version" to week.version.json(), "rule_version" to week.ruleVersion.json(),
            "statistics" to JsonValue.Arr(stats.map { row ->
                JsonValue.Obj(mapOf(
                    "member_id" to row.member.json(), "expected" to row.expected.json(), "present" to row.present.json(),
                    "late" to row.late.json(), "leave" to row.leave.json(), "absent" to row.absent.json(),
                    "exempt" to row.exempt.json(), "pending" to row.pending.json(), "credited" to row.credited.json(),
                    "records" to JsonValue.Arr(row.records.map { it.json() }),
                ))
            }),
        )))
    }
}
