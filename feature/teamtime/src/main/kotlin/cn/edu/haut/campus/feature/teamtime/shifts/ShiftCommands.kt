package cn.edu.haut.campus.feature.teamtime.shifts

import cn.edu.haut.campus.core.community.GroupShiftCommand
import cn.edu.haut.campus.core.community.ShiftAction
import cn.edu.haut.campus.core.model.json.Digests
import cn.edu.haut.campus.core.model.json.Json
import cn.edu.haut.campus.core.model.json.JsonValue
import java.time.Instant
import java.time.LocalDate

internal val marks = listOf("PRESENT", "LATE", "ABSENT", "LEAVE", "EXEMPT", "PENDING")
internal fun shiftLabel(value: String): String = when (value) {
    "PRESENT" -> "出勤"
    "LATE" -> "迟到"
    "ABSENT" -> "缺勤"
    "LEAVE" -> "请假"
    "EXEMPT" -> "豁免"
    "PENDING" -> "待核对"
    "ENROLLED" -> "正选"
    "WAITLISTED" -> "候补"
    "ON_LEAVE" -> "已请假"
    "WITHDRAWN" -> "已撤回"
    "REPLACED" -> "已替换"
    "DEPARTED" -> "已离群或离任"
    "CANCELLED" -> "已停排"
    "OPEN" -> "报名周"
    "CLOSED" -> "已周结"
    "OFFERED" -> "等对方回应"
    "APPROVED" -> "已通过"
    "REJECTED" -> "已拒绝"
    "VOID" -> "已失效"
    "AGREED" -> "已核对"
    "DISPUTED" -> "有异议"
    "LEADER" -> "部长"
    "MEMBER" -> "成员"
    "PROMOTE" -> "候补转正"
    "VACATE" -> "部长离任"
    "DEPART" -> "成员离任"
    "RESET_REVIEW", "RESET_APPROVALS" -> "重新审核"
    else -> ShiftAction.entries.find { it.name == value }?.label() ?: "记录变动"
}

internal fun ShiftAction.label(): String = when (this) {
    ShiftAction.CONFIGURE -> "设置规则"
    ShiftAction.TERM -> "登记或调整任期"
    ShiftAction.END_TERM -> "结束任期"
    ShiftAction.PUBLISH -> "发布本周班次"
    ShiftAction.ASSIGN -> "交接部长"
    ShiftAction.EDIT -> "调整地点和容量"
    ShiftAction.CANCEL_WEEK -> "整周停排"
    ShiftAction.JOIN -> "报名"
    ShiftAction.WITHDRAW -> "退出本班"
    ShiftAction.LEAVE -> "请假"
    ShiftAction.SWAP -> "换班"
    ShiftAction.SUBSTITUTE -> "请人代班"
    ShiftAction.RESPOND -> "回应申请"
    ShiftAction.WITHDRAW_REQUEST -> "撤回申请"
    ShiftAction.REVIEW -> "审核申请"
    ShiftAction.REPORT -> "本人申报"
    ShiftAction.ATTENDANCE -> "手动考勤"
    ShiftAction.VERIFY -> "核对本人记录"
    ShiftAction.CLOSE -> "本周周结"
    ShiftAction.CORRECT -> "更正考勤"
}

internal class ShiftCall(
    val group: String,
    val me: String,
    val week: LocalDate?,
    val command: GroupShiftCommand,
    val option: ShiftOption,
    val version: Int,
) {
    val key = "shift-" + Digests.sha256Hex(group, me, week?.toString().orEmpty(), version.toString(), Json.canonical(command.body))
}

internal data class ShiftPlan(
    val day: Int, val start: String, val end: String, val location: String,
    val capacity: String, val waiting: String, val leader: String,
) {
    fun json() = JsonValue.Obj(mapOf(
        "day" to day.json(), "start" to start.json(), "end" to end.json(), "location" to location.trim().json(),
        "capacity" to capacity.toInt().json(), "waitlist_capacity" to waiting.toInt().json(), "leader_id" to leader.json(),
    ))
}

internal data class ShiftDraft(
    val option: ShiftOption,
    val person: String = "",
    val targetSlot: String = "",
    val role: String = "",
    val from: String = "",
    val until: String = "",
    val reason: String = "",
    val mark: String = "",
    val decision: Boolean? = null,
    val days: Set<Int>,
    val start: String,
    val end: String,
    val location: String,
    val capacity: String,
    val waiting: String,
    val limit: String,
    val creditAbsence: Boolean,
    val creditLeave: Boolean,
    val creditSubstitute: Boolean,
    val creditExempt: Boolean,
    val custom: Boolean = false,
    val plans: List<ShiftPlan> = emptyList(),
) {
    companion object {
        fun open(board: ShiftBoard, option: ShiftOption): ShiftDraft {
            val rules = board.org.rules
            val slot = board.week?.slots?.firstOrNull { it.id == option.resource }
            return ShiftDraft(
                option = option, days = rules.days.toSet(), start = rules.start, end = rules.end,
                location = slot?.location ?: rules.location, capacity = (slot?.capacity ?: rules.capacity).toString(),
                waiting = (slot?.waitCapacity ?: rules.waiting).toString(), limit = rules.limit.toString(),
                creditAbsence = rules.absenceCredit, creditLeave = rules.leaveCredit,
                creditSubstitute = rules.substituteCredit, creditExempt = rules.exemptCredit,
                plans = rules.days.map { day ->
                    ShiftPlan(day, rules.start, rules.end, rules.location, rules.capacity.toString(), rules.waiting.toString(), "")
                },
            )
        }
    }

    fun call(board: ShiftBoard, now: Instant): ShiftCall {
        require(option in board.options(now))
        val action = option.action
        val day = now.atZone(beijing).toLocalDate()
        val org = board.org
        val version = if (action.organization || action == ShiftAction.PUBLISH) org.version else checkNotNull(board.week).version
        fun available(id: String) = board.roster.members.any { it.memberId == id }
        fun checkLeader(id: String, date: LocalDate) {
            require(available(id) && org.terms.any {
                it.member == id && it.role == "LEADER" && it.covers(day) && it.covers(date)
            })
        }
        val values = buildMap<String, JsonValue> {
            if (action.versioned) put("expected_version", version.json())
            if (action != ShiftAction.JOIN) put("reason", reason.trim().json())
            if ("registration_id" in action.fields) put("registration_id", option.resource.json())
            if ("request_id" in action.fields) put("request_id", option.resource.json())
            if ("shift_id" in action.fields.split(" ")) put("shift_id", (option.reviewSlot ?: option.resource).json())
            when (action) {
                ShiftAction.CONFIGURE -> put("rules", JsonValue.Obj(mapOf(
                    "days" to JsonValue.Arr(days.sorted().map { it.json() }),
                    "start" to start.json(), "end" to end.json(), "location" to location.trim().json(),
                    "capacity" to capacity.toInt().json(), "waitlist_capacity" to waiting.toInt().json(),
                    "weekly_limit" to limit.toInt().json(), "credit_absence" to JsonValue.Bool(creditAbsence),
                    "credit_leave" to JsonValue.Bool(creditLeave), "credit_substitute" to JsonValue.Bool(creditSubstitute),
                    "credit_exempt" to JsonValue.Bool(creditExempt),
                )))
                ShiftAction.TERM -> {
                    require(available(person) && LocalDate.parse(until) >= day)
                    put("member_id", person.json())
                    put("role", role.json())
                    put("valid_from", from.json())
                    put("valid_until", until.json())
                }
                ShiftAction.END_TERM -> put("member_id", option.resource.json())
                ShiftAction.PUBLISH -> {
                    val proposed = if (custom) plans else plans.map { it.copy(leader = person) }
                    for (slot in proposed) {
                        val date = board.monday.plusDays(slot.day - 1L)
                        checkLeader(slot.leader, date)
                        require(date.atTime(java.time.LocalTime.parse(slot.start)).atZone(beijing).toInstant() > now)
                        require(proposed.count {
                            it.leader == slot.leader && it.day == slot.day && it.start < slot.end && it.end > slot.start
                        } == 1)
                    }
                    if (custom) put("shifts", JsonValue.Arr(proposed.map { it.json() }))
                    else put("leader_id", person.json())
                }
                ShiftAction.ASSIGN -> {
                    val slot = checkNotNull(board.week).slots.single { it.id == option.resource }
                    checkLeader(person, slot.date(board.monday))
                    put("leader_id", person.json())
                }
                ShiftAction.EDIT -> {
                    val slot = checkNotNull(board.week).slots.single { it.id == option.resource }
                    require(capacity.toInt() >= slot.enrolled && waiting.toInt() >= slot.waiting)
                    put("location", location.trim().json())
                    put("capacity", capacity.toInt().json())
                    put("waitlist_capacity", waiting.toInt().json())
                }
                ShiftAction.SUBSTITUTE, ShiftAction.SWAP -> {
                    require(person != board.me && available(person))
                    put("partner_id", person.json())
                    if (action == ShiftAction.SWAP) {
                        val schedule = checkNotNull(board.week)
                        val row = schedule.records.single { it.id == option.resource }
                        require(schedule.slots.any { it.id == targetSlot && it.id != row.slot && it.time(board.monday) > now })
                        put("target_shift_id", targetSlot.json())
                    }
                }
                ShiftAction.RESPOND -> put("accept", JsonValue.Bool(requireNotNull(decision)))
                ShiftAction.REVIEW -> put("approve", JsonValue.Bool(requireNotNull(decision)))
                ShiftAction.VERIFY -> put("agree", JsonValue.Bool(requireNotNull(decision)))
                ShiftAction.REPORT -> put("claim", mark.json())
                ShiftAction.ATTENDANCE, ShiftAction.CORRECT -> put("mark", mark.json())
                else -> Unit
            }
        }
        return ShiftCall(org.group, org.me, board.monday.takeUnless { action.organization }, GroupShiftCommand(action, values), option, version)
    }
}
