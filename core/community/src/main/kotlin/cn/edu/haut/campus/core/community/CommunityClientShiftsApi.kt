package cn.edu.haut.campus.core.community

import cn.edu.haut.campus.core.model.json.JsonValue
import java.time.DayOfWeek
import java.time.LocalDate

/** CT-J23 沿用群的成员期。不能传入云账号、定位或他人的忙闲明细。 */
enum class ShiftAction(val fields: String) {
    CONFIGURE("expected_version reason rules?"),
    TERM("expected_version member_id role valid_from valid_until reason"),
    END_TERM("expected_version member_id reason"),
    PUBLISH("expected_version reason leader_id? shifts?"),
    ASSIGN("expected_version shift_id leader_id reason"),
    EDIT("expected_version shift_id location capacity waitlist_capacity reason"),
    CANCEL_WEEK("expected_version reason"),
    JOIN("shift_id"),
    WITHDRAW("registration_id reason"),
    LEAVE("registration_id reason"),
    SWAP("registration_id partner_id target_shift_id reason"),
    SUBSTITUTE("registration_id partner_id reason"),
    RESPOND("request_id accept reason"),
    WITHDRAW_REQUEST("request_id reason"),
    REVIEW("expected_version request_id shift_id approve reason"),
    REPORT("registration_id claim reason"),
    ATTENDANCE("expected_version registration_id mark reason"),
    VERIFY("expected_version registration_id agree reason"),
    CLOSE("expected_version reason"),
    CORRECT("expected_version registration_id mark reason");

    val organization: Boolean get() = this == CONFIGURE || this == TERM || this == END_TERM
    val versioned: Boolean get() = "expected_version" in fields
}

/** 固化已确认的原始命令，未知结果重试时不重新计算版本、理由或名单。 */
class GroupShiftCommand(val action: ShiftAction, fields: Map<String, JsonValue>) {
    val body: JsonValue.Obj
    init {
        val data = JsonValue.Obj(fields)
        data.validate(action.fields)
        when (action) {
            ShiftAction.CONFIGURE -> data.obj("rules")?.let { raw ->
                val rules = requireNotNull(raw.asObjOrNull)
                rules.validate("days start end location capacity waitlist_capacity weekly_limit credit_absence credit_leave credit_substitute credit_exempt?")
                val days = requireNotNull(rules.arr("days")).map { it.integer(1..7) }
                require(days.size in 1..7 && days.distinct().size == days.size)
            }
            ShiftAction.TERM -> {
                require(data.str("role") in setOf("MEMBER", "LEADER"))
                val from = LocalDate.parse(requireNotNull(data.str("valid_from")))
                val until = LocalDate.parse(requireNotNull(data.str("valid_until")))
                require(from.year in 2000..2099 && until.year in 2000..2099 && from <= until)
            }
            ShiftAction.PUBLISH -> {
                require(("leader_id" in data.fields) xor ("shifts" in data.fields))
                if ("shifts" in data.fields) {
                    val shifts = requireNotNull(data.arr("shifts"))
                    require(shifts.size in 1..21)
                    shifts.forEach {
                        requireNotNull(it.asObjOrNull).validate("day start end location capacity waitlist_capacity leader_id")
                    }
                }
            }
            ShiftAction.REPORT -> require(data.str("claim") in setOf("PRESENT", "LATE", "ABSENT"))
            ShiftAction.ATTENDANCE, ShiftAction.CORRECT ->
                require(data.str("mark") in setOf("PRESENT", "LATE", "LEAVE", "ABSENT", "EXEMPT", "PENDING"))
            else -> Unit
        }
        body = JsonValue.Obj(data.fields + ("action" to JsonValue.Str(action.name)))
    }

    private fun JsonValue.integer(range: IntRange): Int {
        val raw = (this as JsonValue.Num).literal
        return raw.toInt().also { require(it in range && it.toString() == raw) }
    }

    private fun JsonValue.Obj.validate(spec: String) {
        val names = spec.split(' ')
        require(names.all { it.endsWith('?') || it in fields })
        for ((key, value) in fields) {
            require(key in names || "$key?" in names)
            when {
                key.endsWith("_id") -> {
                    val id = requireUuid(requireNotNull(value.stringOrNull()), key)
                    require(id == id.lowercase())
                }
                key == "location" || key == "reason" -> {
                    val text = requireNotNull(value.stringOrNull())
                    require(text.isNotBlank() && text == text.trim() && text.length <= (if (key == "reason") 200 else 80))
                    require(!Regex("""[\p{Cc}\p{Cf}\p{Cs}]""").containsMatchIn(text))
                }
                key == "day" || key == "weekly_limit" -> value.integer(1..7)
                key == "capacity" -> value.integer(1..100)
                key == "waitlist_capacity" -> value.integer(0..200)
                key == "expected_version" -> value.integer(0..Int.MAX_VALUE)
                key in setOf("accept", "approve", "agree") || key.startsWith("credit_") -> require(value is JsonValue.Bool)
                key in setOf("start", "end") -> require(Regex("(?:[01][0-9]|2[0-3]):[03]0").matches(value.stringOrNull().orEmpty()))
            }
        }
        if ("start" in fields) require(checkNotNull(str("start")) < checkNotNull(str("end")))
    }
}

private fun shiftPath(groupId: String, week: LocalDate? = null): Map<String, String> = buildMap {
    put("groupId", requireUuid(groupId, "groupId"))
    if (week != null) {
        require(week.dayOfWeek == DayOfWeek.MONDAY && week.year in 2000..2099)
        put("weekStart", week.toString())
    }
}

suspend fun CommunityClient.getGroupShifts(groupId: String) =
    execute(CommunityOperation.GET_GROUP_SHIFTS, pathParams = shiftPath(groupId))

suspend fun CommunityClient.getGroupShiftWeek(groupId: String, week: LocalDate) =
    execute(CommunityOperation.GET_GROUP_SHIFT_WEEK, pathParams = shiftPath(groupId, week))

suspend fun CommunityClient.exportGroupShiftWeek(groupId: String, week: LocalDate) =
    execute(CommunityOperation.EXPORT_GROUP_SHIFT_WEEK, pathParams = shiftPath(groupId, week))

suspend fun CommunityClient.submitGroupShift(
    groupId: String,
    week: LocalDate?,
    command: GroupShiftCommand,
    idempotencyKey: String,
): CommunityResult<CommunityEnvelope> {
    require(command.action.organization == (week == null))
    require(Regex("[A-Za-z0-9_.:-]{8,128}").matches(idempotencyKey))
    return execute(
        if (week == null) CommunityOperation.MANAGE_GROUP_SHIFTS else CommunityOperation.UPDATE_GROUP_SHIFT_WEEK,
        pathParams = shiftPath(groupId, week),
        body = command.body,
        idempotencyKey = idempotencyKey,
    )
}
