package cn.edu.haut.campus.feature.dorm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.dorm.DormLedgerEntryKind
import cn.edu.haut.campus.feature.dorm.DormSnapshot
import cn.edu.haut.campus.feature.dorm.DormSplitRuleType
import cn.edu.haut.campus.feature.dorm.dormMonths
import cn.edu.haut.campus.feature.dorm.formatFenAsYuan
import cn.edu.haut.campus.feature.dorm.receiptAmount
import cn.edu.haut.campus.feature.dorm.state.DormUiAction
import cn.edu.haut.campus.feature.dorm.state.DormUiState
import cn.edu.haut.campus.feature.dorm.state.LedgerEntryDraft
import cn.edu.haut.campus.feature.dorm.suggestedDays
import cn.edu.haut.campus.feature.dorm.yuan
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DormPeriodsPanel(
    snapshot: DormSnapshot,
    state: DormUiState,
    zone: ZoneId,
    onAction: (DormUiAction) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    CampusTextButton(if (expanded) "收起账期" else "月度账单与分摊", { expanded = !expanded })
    if (!expanded) return
    val months = remember(snapshot.ledgerEntries, zone) { runCatching { dormMonths(snapshot.ledgerEntries, zone) }.getOrNull() }
    val draft = state.ledgerDraft
    var receipt by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    val today = LocalDate.now(zone)
    val day = runCatching { LocalDate.parse(draft.dateText) }.getOrNull()
    val period = YearMonth.from(day ?: today)
    fun edit(value: LedgerEntryDraft) = onAction(DormUiAction.UpdateLedgerDraft(value))
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
            SectionTitle("账期与凭证", "按发生日期归入月份，使用 ${zone.id} 时区。留空按记账时间。")
            OutlinedTextField(
                value = draft.dateText,
                onValueChange = { edit(draft.copy(dateText = it.take(10), occurredAtIso = null)) },
                label = { Text("发生日期（年-月-日）") },
                singleLine = true,
                isError = draft.dateText.isNotBlank() && (day == null || day > today),
                modifier = Modifier.fillMaxWidth(),
            )
            Text("可用本月在群天数预填入住天数。入群当天计入，只算到今天，请按实际入住情况修改。")
            val days = snapshot.members.filter { it.isActive }.mapNotNull { member ->
                runCatching { member.suggestedDays(period, zone, today) }.getOrNull()?.let { member.memberId to it.toString() }
            }.toMap()
            CampusOutlinedButton("预填 $period 在群天数", {
                edit(draft.copy(splitType = DormSplitRuleType.STAY_DAYS, stayDayTexts = days))
            }, enabled = days.isNotEmpty() && (draft.dateText.isBlank() || (day != null && day <= today)))
            OutlinedTextField(
                value = receipt, onValueChange = { receipt = it.take(4096); invalid = false },
                label = { Text("粘贴缴费凭证中的金额行") },
                supportingText = { Text("仅识别标明实付或缴费金额的一行。原文不保存，金额填入草稿后需核对。") },
                maxLines = 4, modifier = Modifier.fillMaxWidth(),
            )
            CampusOutlinedButton("识别并填入草稿", {
                val amount = receiptAmount(receipt)
                invalid = amount == null
                if (amount != null) {
                    edit(draft.copy(amountYuan = amount, occurredAtIso = null))
                    receipt = ""
                }
            })
            if (invalid) Text("没有唯一、明确的实付金额，请检查原文或手动填写。")
            CampusTextButton("清空账单草稿", { edit(LedgerEntryDraft()) }, enabled = !state.actionInFlight)
            SectionTitle("按月核对", "含退款和冲正，差额为垫付减应摊。结算按下方最新总余额另行确认。")
            if (months == null) Text("有记录缺少有效发生时间，请先核对历史。")
            if (months?.isEmpty() == true) Text("当前群组暂无账目。")
            months?.forEach { month ->
                var shown by remember(month.period) { mutableStateOf(false) }
                CampusTextButton("${month.period} · ${month.entries.size} 笔 · ${month.amount.yuan()}", { shown = !shown })
                if (shown) {
                    for (row in month.members) {
                        Text(memberLabel(snapshot.members, row.memberId) + "　已付 " + row.paid.yuan() +
                            "　应摊 " + row.cost.yuan() + "　差额 " + (row.paid - row.cost).yuan())
                    }
                    for (entry in month.entries) {
                        val date = Instant.parse(entry.occurredAt).atZone(zone).toLocalDate()
                        Text("$date　${entry.title}　${formatFenAsYuan(entry.amountFen)}")
                        if (entry.kind == DormLedgerEntryKind.EXPENSE) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                                CampusTextButton("按此笔填新账", {
                                    edit(LedgerEntryDraft(title = entry.title, amountYuan = java.math.BigDecimal.valueOf(entry.amountFen, 2).toPlainString()))
                                }, enabled = draft == LedgerEntryDraft())
                            }
                        }
                    }
                }
            }
        }
    }
}
