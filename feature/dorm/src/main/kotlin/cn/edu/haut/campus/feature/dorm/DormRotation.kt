package cn.edu.haut.campus.feature.dorm

import cn.edu.haut.campus.core.model.json.Digests
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal enum class RotaChange { EXTEND, PAUSE, RESUME, REMOVE_DEPARTED }

internal data class RotaPatch(
    val weeks: Int?,
    val members: List<String>?,
    val status: String?,
    val expectedThrough: LocalDate?,
    val key: String,
)

/** 按轮班自己的时区和服务端原窗口续排。已有任务的状态、负责人和轮换游标永不由客户端重算。 */
internal fun DormDutyRota.plan(
    active: Set<String>,
    now: Instant,
    change: RotaChange = RotaChange.EXTEND,
): RotaPatch? {
    if (status == "ARCHIVED") return null
    val today = now.atZone(ZoneId.of(timeZone)).toLocalDate()
    val start = maxOf(today, LocalDate.parse(startDate))
    val end = endDate?.let(LocalDate::parse)
    if (end != null && end < start) return null
    val next = rotationMemberIds.filter { it in active }
    val rosterChanged = next != rotationMemberIds
    if (change != RotaChange.PAUSE && (next.size < 2 || next.distinct().size != next.size)) return null
    if (rosterChanged && change !in setOf(RotaChange.REMOVE_DEPARTED, RotaChange.PAUSE)) return null
    val ahead = generateWeeksAhead
    val until = minOf(start.plusWeeks(ahead.toLong()).minusDays(1), end ?: LocalDate.MAX)
    val through = generatedThroughDate?.let(LocalDate::parse)
    when (change) {
        RotaChange.EXTEND -> if (status != "ACTIVE" || (through != null && through >= until)) return null
        RotaChange.PAUSE -> if (status != "ACTIVE") return null
        RotaChange.RESUME -> if (status != "PAUSED") return null
        RotaChange.REMOVE_DEPARTED -> if (!rosterChanged) return null
    }
    val newStatus = when (change) {
        RotaChange.PAUSE -> "PAUSED"
        RotaChange.RESUME -> "ACTIVE"
        else -> null
    }
    return RotaPatch(
        weeks = ahead.takeIf { change == RotaChange.EXTEND },
        members = next.takeIf { change == RotaChange.REMOVE_DEPARTED },
        status = newStatus,
        expectedThrough = until.takeIf { (newStatus ?: status) == "ACTIVE" },
        key = "dorm-rota-" + Digests.sha256Hex(
            rotaId, updatedAt.orEmpty(), status, change.name, start.toString(), until.toString(),
            generatedThroughDate.orEmpty(), next.joinToString(","),
        ),
    )
}

internal data class DormRotationReport(val updated: Int, val blocked: Int, val failed: Int)

internal fun interface DormRotationPort {
    suspend fun renew(
        schoolId: String,
        target: String,
        now: Instant,
        expected: DormDutyRota?,
        change: RotaChange,
    ): DormRotationReport
}

internal fun dormGroupDigest(groupId: String) = Digests.sha256Hex("dorm-group", groupId)
