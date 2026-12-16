package cn.edu.haut.campus.feature.dorm

import cn.edu.haut.campus.feature.dorm.preview.DormPreviewFixtures
import cn.edu.haut.campus.feature.dorm.data.usageChange
import java.math.BigInteger
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DormPeriodsTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val sample = DormPreviewFixtures.contentSnapshot
    private val entry = sample.ledgerEntries.first { it.amountFen == 1000L }

    @Test
    fun 跨月三人分百元保留旧人且更正只计原账期() {
        val original = entry.copy(
            amountFen = 10000L, occurredAt = "2026-12-31T15:59:59Z",
            shares = calculateDormShares(10000L, DormSplitRule(DormSplitRuleType.EQUAL), sample.members.map { it.memberId }),
        )
        val moved = sample.members.drop(1)
        val next = entry.copy(
            entryId = "next", paidByMemberId = moved.first().memberId, occurredAt = "2026-12-31T16:00:00Z",
            shares = calculateDormShares(1000L, DormSplitRule(DormSplitRuleType.EQUAL), moved.map { it.memberId }),
        )
        val months = dormMonths(listOf(original, next), zone)
        assertEquals(listOf(YearMonth.of(2027, 1), YearMonth.of(2026, 12)), months.map { it.period })
        assertEquals(2, months.first().members.size)
        assertEquals(listOf(3334L, 3333L, 3333L), months.last().members.map { it.cost.toLong() })
        assertEquals(BigInteger.valueOf(10000L), months.last().amount)
        val correction = original.copy(
            entryId = "correction", kind = DormLedgerEntryKind.CORRECTION, correctsEntryId = original.entryId,
            correctionReason = "原始金额有误", amountFen = -10000L, createdAt = "2027-01-05T08:00:00Z",
            shares = original.shares.map { it.copy(amountFen = -it.amountFen) },
        )
        val corrected = dormMonths(listOf(original, next, correction), zone)
        assertEquals(months.first(), corrected.first())
        assertEquals(BigInteger.ZERO, corrected.last().amount)
        assertEquals(2, corrected.last().entries.size)
    }

    @Test
    fun 在群日数取月份交集且不补猜缺失日期() {
        val january = YearMonth.of(2027, 1)
        val today = LocalDate.of(2027, 1, 21)
        val member = sample.members.first().copy(joinedAt = "2027-01-09T16:00:00Z")
        assertEquals(12L, member.suggestedDays(january, zone, today))
        val departed = member.copy(status = "LEFT", leftAt = "2027-01-15T16:00:00Z")
        assertEquals(6L, departed.suggestedDays(january, zone, today))
        assertEquals(0L, departed.suggestedDays(january.plusMonths(1), zone, today))
        assertNull(departed.copy(leftAt = null).suggestedDays(january, zone, today))
        assertNull(member.copy(joinedAt = null).suggestedDays(january, zone, today))
    }

    @Test
    fun 用电突增仅在同单位足量有效采样时提示() {
        val values = listOf(6.0, 2.0, 3.0, 4.0).map { it to "度" }
        org.junit.Assert.assertTrue(usageChange(values).contains("前 3 次"))
        assertEquals("", usageChange(values.take(3)))
        assertEquals("", usageChange(values + (1.0 to "吨")))
    }

    @Test
    fun 缴费金额识别拒绝猜测和多笔歧义() {
        assertEquals("100.01", receiptAmount("宿舍缴费\n实付金额：￥100.01元\n订单号：123456"))
        assertNull(receiptAmount("余额：99.99元"))
        assertNull(receiptAmount("缴费金额：10.01元\n支付金额：20.02元"))
        assertNull(receiptAmount("实付金额：3.141元"))
    }
}
