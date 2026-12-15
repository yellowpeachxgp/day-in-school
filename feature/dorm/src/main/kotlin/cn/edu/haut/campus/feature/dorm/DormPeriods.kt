package cn.edu.haut.campus.feature.dorm

import java.math.BigDecimal
import java.math.BigInteger
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit

internal data class DormMonthMember(
    val memberId: String,
    val paid: BigInteger,
    val cost: BigInteger,
)

internal data class DormMonth(
    val period: YearMonth,
    val entries: List<DormLedgerEntry>,
    val amount: BigInteger,
    val members: List<DormMonthMember>,
)

/** 账期取业务发生时间，按原成员期的实际分摊汇总。不得按当前在群名单重算历史。 */
internal fun dormMonths(entries: List<DormLedgerEntry>, zone: ZoneId): List<DormMonth> =
    entries.groupBy { YearMonth.from(Instant.parse(it.occurredAt).atZone(zone)) }
        .toSortedMap(reverseOrder()).map { (period, rows) ->
            val paid = linkedMapOf<String, BigInteger>()
            val cost = linkedMapOf<String, BigInteger>()
            for (entry in rows) {
                val payer = entry.paidByMemberId
                paid[payer] = (paid[payer] ?: BigInteger.ZERO) + entry.amountFen.toBigInteger()
                for (share in entry.shares) {
                    val id = share.participantMemberId
                    cost[id] = (cost[id] ?: BigInteger.ZERO) + share.amountFen.toBigInteger()
                }
            }
            val members = (paid.keys + cost.keys).sorted().map { id ->
                DormMonthMember(id, paid[id] ?: BigInteger.ZERO, cost[id] ?: BigInteger.ZERO)
            }
            DormMonth(period, rows, paid.values.fold(BigInteger.ZERO, BigInteger::add), members)
        }

internal fun BigInteger.yuan(): String = BigDecimal(this, 2).toPlainString() + " 元"

/** 入群日计入，离群日不计。入群日期不等于实际入住日期，这只是本人可修改的建议值。 */
internal fun DormMember.suggestedDays(period: YearMonth, zone: ZoneId, today: LocalDate): Long? {
    val joined = joinedAt?.let { Instant.parse(it).atZone(zone).toLocalDate() } ?: return null
    val left = leftAt?.let { Instant.parse(it).atZone(zone).toLocalDate() }
    if (!isActive && left == null) return null
    val first = maxOf(joined, period.atDay(1))
    val until = minOf(period.plusMonths(1).atDay(1), today.plusDays(1), left ?: LocalDate.MAX)
    return ChronoUnit.DAYS.between(first, until).coerceAtLeast(0)
}

internal fun receiptAmount(text: String): String? {
    val matches = Regex("""(?m)^\s*(?:实付金额|实付款|缴费金额|支付金额)\s*[:：]\s*[¥￥]?\s*([0-9]+(?:\.[0-9]{1,2})?)\s*元?\s*$""")
        .findAll(text).map { it.groupValues[1] }.toList()
    val amount = matches.singleOrNull() ?: return null
    return amount.takeIf { runCatching { parseYuanToFen(it, requirePositive = true) }.isSuccess }
}
