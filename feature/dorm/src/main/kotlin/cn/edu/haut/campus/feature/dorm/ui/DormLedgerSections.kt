package cn.edu.haut.campus.feature.dorm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.Staleness
import cn.edu.haut.campus.feature.dorm.DormLedgerEntry
import cn.edu.haut.campus.feature.dorm.DormLedgerEntryKind
import cn.edu.haut.campus.feature.dorm.DormMember
import cn.edu.haut.campus.feature.dorm.DormSettlement
import cn.edu.haut.campus.feature.dorm.DormSettlementStatus
import cn.edu.haut.campus.feature.dorm.DormSnapshot
import cn.edu.haut.campus.feature.dorm.DormPart
import cn.edu.haut.campus.feature.dorm.DormSplitRuleType
import cn.edu.haut.campus.feature.dorm.LEDGER_UNKNOWN_NOTICE
import cn.edu.haut.campus.feature.dorm.R
import cn.edu.haut.campus.feature.dorm.ROSTER_REVIEW_NOTICE
import cn.edu.haut.campus.feature.dorm.activeLedgerIds
import cn.edu.haut.campus.feature.dorm.buildDormSplitRule
import cn.edu.haut.campus.feature.dorm.calculateDormShares
import cn.edu.haut.campus.feature.dorm.formatFenAsYuan
import cn.edu.haut.campus.feature.dorm.parseYuanToFen
import cn.edu.haut.campus.feature.dorm.state.DormUiAction
import cn.edu.haut.campus.feature.dorm.state.DormUiState
import cn.edu.haut.campus.feature.dorm.state.LedgerEntryDraft

@Composable
internal fun LedgerTab(state: DormUiState, snapshot: DormSnapshot?, onAction: (DormUiAction) -> Unit) {
    val failed = snapshot?.failedParts.orEmpty()
    if (DormPart.ENTRIES !in failed) {
        when {
            state.ledgerReviewUnavailable -> Text("无法读取本机核账记录，请刷新后再记账。")
            state.ledgerReviewId != null -> LedgerReview(state, snapshot, onAction)
            else -> {
                if (snapshot != null && state.zone != null) {
                    androidx.compose.runtime.key(snapshot.selectedGroupId) { DormPeriodsPanel(snapshot, state, state.zone, onAction) }
                }
                LedgerEntryEditor(state, snapshot, onAction)
            }
        }
    }
    SettlementSection(state.copy(actionInFlight = state.actionInFlight || DormPart.SETTLEMENTS in failed ||
        DormPart.BALANCES in failed), snapshot, onAction)
    if (DormPart.ENTRIES !in failed) LedgerHistorySection(snapshot, state, onAction)
}

@Composable
private fun LedgerReview(state: DormUiState, snapshot: DormSnapshot?, onAction: (DormUiAction) -> Unit) {
    val id = state.ledgerReviewId ?: return
    val draft = state.ledgerDraft
    val confirm = remember(id) { mutableStateOf(false) }
    val enabled = !state.actionInFlight && !state.loading && snapshot?.staleness == Staleness.FRESH
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        if (state.actionInFlight) {
            Text("正在处理账目，请稍候。")
            return@XPeachCard
        }
        SectionTitle("记账待核对", LEDGER_UNKNOWN_NOTICE)
        if (draft.occurredAtIso != null) {
            Text("${draft.title}　${draft.amountYuan} 元")
            val members = snapshot?.members.orEmpty()
            if (draft.splitType != DormSplitRuleType.EQUAL || draft.equalMemberIds == members.activeLedgerIds()) {
                CampusTonalButton("按原请求重试", { onAction(DormUiAction.SubmitLedgerEntry) }, enabled = enabled)
            }
        }
        CampusOutlinedButton("结束核对", { confirm.value = true }, enabled = enabled)
    }
    if (confirm.value) {
        XPeachAlertDialog(
            onDismissRequest = { confirm.value = false },
            title = { Text("已核对群账本中的原记账结果？") },
            text = { Text("确认后清空本次草稿和重试编号，不会新增或撤销账目。结果仍不明确时，请继续保留。") },
            dismissButton = { CampusTextButton("继续保留", { confirm.value = false }) },
            confirmButton = {
                CampusPrimaryButton("已核对，清空草稿", {
                    confirm.value = false
                    onAction(DormUiAction.FinishLedgerReview(id))
                }, enabled = enabled)
            },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LedgerEntryEditor(state: DormUiState, snapshot: DormSnapshot?, onAction: (DormUiAction) -> Unit) {
    val members = snapshot?.members?.filter { it.isActive }.orEmpty()
    val draft = state.ledgerDraft
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        SectionTitle(
            title = stringResource(R.string.cis_dorm_ledger_editor_title),
            subtitle = stringResource(R.string.cis_dorm_ledger_editor_subtitle),
        )
        OutlinedTextField(
            value = draft.title,
            onValueChange = { value -> updateLedgerDraft(onAction, draft) { copy(title = value.take(120)) } },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.cis_dorm_ledger_title_label)) },
            singleLine = true,
        )
        Spacer(Modifier.height(SpacingTokens.Md))
        OutlinedTextField(
            value = draft.amountYuan,
            onValueChange = { value -> updateLedgerDraft(onAction, draft) { copy(amountYuan = value.take(24)) } },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.cis_dorm_ledger_amount_label)) },
            singleLine = true,
        )
        Spacer(Modifier.height(SpacingTokens.Md))
        OutlinedTextField(
            value = draft.note,
            onValueChange = { value -> updateLedgerDraft(onAction, draft) { copy(note = value.take(500)) } },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.cis_dorm_ledger_note_label)) },
            minLines = 2,
        )
        Spacer(Modifier.height(SpacingTokens.Regular))
        Text(
            text = stringResource(R.string.cis_dorm_ledger_payer_label),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(SpacingTokens.Xs))
        MemberPillRow(members, draft.paidByMemberId) { memberId ->
            updateLedgerDraft(onAction, draft) { copy(paidByMemberId = memberId) }
        }
        Spacer(Modifier.height(SpacingTokens.Md))
        Text(
            text = stringResource(R.string.cis_dorm_ledger_split_label),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
        )
        Spacer(Modifier.height(SpacingTokens.Xs))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
        ) {
            splitTypeLabels.forEach { (type, label) ->
                XPeachFilterPill(
                    label = label,
                    selected = draft.splitType == type,
                    compact = true,
                    onClick = { updateLedgerDraft(onAction, draft) { copy(splitType = type) } },
                )
            }
        }
        when (draft.splitType) {
            DormSplitRuleType.SELECTED -> SelectedMemberEditor(members, draft, onAction)
            DormSplitRuleType.RATIOS -> WeightInputs(
                title = stringResource(R.string.cis_dorm_ledger_ratio_label),
                members = members,
                values = draft.ratioWeightTexts,
            ) { memberId, value ->
                updateLedgerDraft(onAction, draft) { copy(ratioWeightTexts = ratioWeightTexts + (memberId to value)) }
            }
            DormSplitRuleType.STAY_DAYS -> WeightInputs(
                title = stringResource(R.string.cis_dorm_ledger_stay_days_label),
                members = members,
                values = draft.stayDayTexts,
            ) { memberId, value ->
                updateLedgerDraft(onAction, draft) { copy(stayDayTexts = stayDayTexts + (memberId to value)) }
            }
            DormSplitRuleType.EQUAL -> Unit
        }
        val needsReview = draft.splitType == DormSplitRuleType.EQUAL && draft.amountYuan.isNotBlank() &&
            draft.equalMemberIds != members.activeLedgerIds()
        val canEdit = !state.actionInFlight && !state.loading && members.isNotEmpty() &&
            DormPart.MEMBERS !in snapshot?.failedParts.orEmpty()
        if (needsReview) {
            Text(ROSTER_REVIEW_NOTICE, color = MaterialTheme.colorScheme.error)
            CampusTonalButton(
                label = "按当前名单重新预览",
                onClick = { onAction(DormUiAction.ReviewEqualSplit) },
                enabled = canEdit,
            )
        } else {
            SplitPreview(draft, members)
            Spacer(Modifier.height(SpacingTokens.Regular))
            CampusPrimaryButton(
                label = stringResource(R.string.cis_dorm_ledger_submit_action),
                onClick = { onAction(DormUiAction.SubmitLedgerEntry) },
                enabled = canEdit,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectedMemberEditor(members: List<DormMember>, draft: LedgerEntryDraft, onAction: (DormUiAction) -> Unit) {
    Spacer(Modifier.height(SpacingTokens.Md))
    Text(stringResource(R.string.cis_dorm_ledger_select_participants), style = MaterialTheme.typography.labelSmall)
    Spacer(Modifier.height(SpacingTokens.Xs))
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
    ) {
        members.forEach { member ->
            val selected = member.memberId in draft.selectedParticipantIds
            XPeachFilterPill(
                label = member.displayLabel,
                selected = selected,
                compact = true,
                onClick = {
                    updateLedgerDraft(onAction, draft) {
                        copy(
                            selectedParticipantIds = if (selected) {
                                selectedParticipantIds - member.memberId
                            } else {
                                selectedParticipantIds + member.memberId
                            },
                        )
                    }
                },
            )
        }
    }
}

@Composable
private fun WeightInputs(title: String, members: List<DormMember>, values: Map<String, String>, onValue: (String, String) -> Unit) {
    Spacer(Modifier.height(SpacingTokens.Md))
    Text(title, style = MaterialTheme.typography.labelSmall)
    members.forEach { member ->
        OutlinedTextField(
            value = values[member.memberId].orEmpty(),
            onValueChange = { onValue(member.memberId, it.filter(Char::isDigit).take(7)) },
            modifier = Modifier.fillMaxWidth().padding(top = SpacingTokens.Sm),
            label = { Text(member.displayLabel) },
            singleLine = true,
        )
    }
}

@Composable
private fun SplitPreview(draft: LedgerEntryDraft, members: List<DormMember>) {
    val preview = remember(draft, members) {
        runCatching {
            val amount = parseYuanToFen(draft.amountYuan)
            val activeIds = if (draft.splitType == DormSplitRuleType.EQUAL) draft.equalMemberIds else members.activeLedgerIds()
            val rule = buildDormSplitRule(
                type = draft.splitType,
                activeMemberIds = activeIds.toSet(),
                selectedParticipantIds = draft.selectedParticipantIds,
                ratioWeightTexts = draft.ratioWeightTexts,
                stayDayTexts = draft.stayDayTexts,
            )
            calculateDormShares(amount, rule, activeIds)
        }.getOrNull()
    }
    if (preview != null && members.isNotEmpty()) {
        Spacer(Modifier.height(SpacingTokens.Md))
        val previewBody = preview.joinToString("；") { share ->
            memberLabel(members, share.participantMemberId) + " " + formatFenAsYuan(share.amountFen)
        }
        XPeachWell(
            modifier = Modifier.fillMaxWidth(),
            containerColor = XPeachTheme.elevatedWellColor,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                ProvenanceBadge(kind = ProvenanceBadgeKind.DERIVED, compact = true)
                Text(
                    text = stringResource(R.string.cis_dorm_ledger_split_preview, previewBody),
                    style = MaterialTheme.typography.labelSmall,
                    color = XPeachTheme.readablePrimary,
                )
            }
        }
    }
}

@Composable
private fun SettlementSection(state: DormUiState, snapshot: DormSnapshot?, onAction: (DormUiAction) -> Unit) {
    val members = snapshot?.members.orEmpty()
    val balances = snapshot?.balances
    val stackAmountRow = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            SectionTitle(
                title = stringResource(R.string.cis_dorm_settlement_title),
                subtitle = stringResource(R.string.cis_dorm_settlement_subtitle),
            )
            if (DormPart.BALANCES in snapshot?.failedParts.orEmpty()) {
                Text("暂时无法核对余额，结算已暂停。")
            } else if (balances == null || balances.members.isEmpty()) {
                Text(
                    text = stringResource(R.string.cis_dorm_settlement_empty_balances),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                    balances.members.forEach { balance ->
                        val amountText = formatFenAsYuan(balance.balanceFen)
                        val amountColor = if (balance.balanceFen < 0L) {
                            MaterialTheme.colorScheme.error
                        } else {
                            XPeachTheme.readablePrimary
                        }
                        XPeachWell(
                            modifier = Modifier.fillMaxWidth(),
                            containerColor = XPeachTheme.elevatedWellColor,
                        ) {
                            if (state.zone != null) {
                                Text("应摊 " + formatFenAsYuan(balance.shareCostFen) + "　已付 " +
                                    formatFenAsYuan(balance.postingCreditFen) + "　待结算净额")
                            }
                            if (stackAmountRow) {
                                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                                    Text(
                                        text = memberLabel(members, balance.memberId),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = amountText,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = amountColor,
                                    )
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = memberLabel(members, balance.memberId),
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = amountText,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = amountColor,
                                    )
                                }
                            }
                        }
                    }
                }
                CampusTonalButton(
                    label = stringResource(R.string.cis_dorm_settlement_propose_action),
                    onClick = { onAction(DormUiAction.ProposeSettlement) },
                    enabled = !state.actionInFlight,
                )
            }
            snapshot?.settlements.orEmpty().forEach { settlement ->
                SettlementRow(
                    settlement = settlement,
                    members = members,
                    currentCloudUserId = state.currentCloudUserId,
                    currentBalanceRevision = balances?.balanceRevision,
                    actionInFlight = state.actionInFlight,
                    onAction = onAction,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettlementRow(
    settlement: DormSettlement,
    members: List<DormMember>,
    currentCloudUserId: String?,
    currentBalanceRevision: Long?,
    actionInFlight: Boolean,
    onAction: (DormUiAction) -> Unit,
) {
    val currentMemberId = members.firstOrNull { it.cloudUserId == currentCloudUserId }?.memberId
    XPeachWell(
        modifier = Modifier.fillMaxWidth(),
        containerColor = XPeachTheme.elevatedWellColor,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
            ) {
                Text(
                    text = memberLabel(members, settlement.debtorMemberId) + " → " + memberLabel(members, settlement.creditorMemberId),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                XPeachStatusBadge(
                    text = settlementStatusLabel(settlement.status),
                    containerColor = if (settlement.status == DormSettlementStatus.CONFIRMED) {
                        XPeachTheme.successContainer
                    } else {
                        MaterialTheme.colorScheme.primaryContainer
                    },
                    contentColor = if (settlement.status == DormSettlementStatus.CONFIRMED) {
                        XPeachTheme.onSuccessContainer
                    } else {
                        XPeachTheme.readablePrimary
                    },
                )
            }
            Text(
                text = formatFenAsYuan(settlement.amountFen) + " · 账本版本 " + settlement.basisBalanceRevision + " · 只记账不付款",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "确认进度：债务方" + (if (settlement.debtorConfirmedAt != null) "已确认" else "待确认") +
                    " · 债权方" + (if (settlement.creditorConfirmedAt != null) "已确认" else "待确认"),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            HistoryNote(
                settlement.settlementId,
                "结算备注",
                settlement.note,
                legacyTemplate = "由宿舍协作骨架按当前余额生成；确认只记账，不付款",
            )
            val staleBasis = currentBalanceRevision != null && currentBalanceRevision != settlement.basisBalanceRevision
            if (staleBasis) {
                Text(
                    text = stringResource(R.string.cis_dorm_settlement_stale_basis),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            if (settlement.status != DormSettlementStatus.CONFIRMED && settlement.status != DormSettlementStatus.CANCELLED) {
                val currentPartyConfirmed = when (currentMemberId) {
                    settlement.debtorMemberId -> settlement.debtorConfirmedAt != null
                    settlement.creditorMemberId -> settlement.creditorConfirmedAt != null
                    else -> true
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                ) {
                    CampusOutlinedButton(
                        label = stringResource(
                            if (currentPartyConfirmed) R.string.cis_dorm_settlement_confirmed_self
                            else R.string.cis_dorm_settlement_confirm_action,
                        ),
                        onClick = { onAction(DormUiAction.ConfirmSettlement(settlement.settlementId)) },
                        enabled = !actionInFlight && !staleBasis && currentMemberId != null && !currentPartyConfirmed,
                    )
                    CampusTextButton(
                        label = stringResource(R.string.cis_dorm_settlement_cancel_action),
                        onClick = { onAction(DormUiAction.CancelSettlement(settlement.settlementId)) },
                        enabled = !actionInFlight,
                    )
                }
            }
        }
    }
}

@Composable
private fun LedgerHistorySection(snapshot: DormSnapshot?, state: DormUiState, onAction: (DormUiAction) -> Unit) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            SectionTitle(
                title = stringResource(R.string.cis_dorm_ledger_history_title),
                subtitle = stringResource(R.string.cis_dorm_ledger_history_subtitle),
            )
            val entries = snapshot?.ledgerEntries.orEmpty()
            if (entries.isEmpty()) {
                Text(
                    text = stringResource(R.string.cis_dorm_ledger_history_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            entries.forEach { entry ->
                LedgerEntryRow(entry, snapshot?.members.orEmpty(), state.zone, state.actionInFlight, onAction)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LedgerEntryRow(entry: DormLedgerEntry, members: List<DormMember>, zone: java.time.ZoneId?, busy: Boolean, onAction: (DormUiAction) -> Unit) {
    val isCorrection = entry.kind == DormLedgerEntryKind.CORRECTION
    XPeachWell(
        modifier = Modifier.fillMaxWidth(),
        containerColor = XPeachTheme.elevatedWellColor,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
            ) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                XPeachStatusBadge(
                    text = when (entry.kind) {
                        DormLedgerEntryKind.EXPENSE -> stringResource(R.string.cis_dorm_ledger_kind_expense)
                        DormLedgerEntryKind.REFUND -> stringResource(R.string.cis_dorm_ledger_kind_refund)
                        DormLedgerEntryKind.CORRECTION -> stringResource(R.string.cis_dorm_ledger_kind_correction)
                    },
                    containerColor = if (isCorrection) XPeachTheme.warnContainer else MaterialTheme.colorScheme.primaryContainer,
                    contentColor = if (isCorrection) XPeachTheme.onWarnContainer else XPeachTheme.readablePrimary,
                )
            }
            Text(
                text = formatFenAsYuan(entry.amountFen) + " · 垫付 " + memberLabel(members, entry.paidByMemberId) + " · " +
                    (zone?.let { runCatching { java.time.Instant.parse(entry.occurredAt).atZone(it).toLocalDate().toString() }.getOrNull() }
                        ?: entry.occurredAt.take(10)),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = "分摊：" + entry.shares.joinToString("；") { memberLabel(members, it.participantMemberId) + " " + formatFenAsYuan(it.amountFen) },
                style = MaterialTheme.typography.labelSmall,
            )
            HistoryNote(
                entry.entryId,
                "记账备注",
                entry.note,
                legacyTemplate = if (isCorrection) entry.correctsEntryId?.let { "全额冲正 $it" } else null,
            )
            entry.correctionReason?.let {
                Text("更正原因：" + it, style = MaterialTheme.typography.labelSmall, color = XPeachTheme.readablePrimary)
            }
            entry.correctsEntryId?.let {
                Text("更正链：" + it, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (entry.kind != DormLedgerEntryKind.CORRECTION) {
                CampusTextButton(
                    label = stringResource(R.string.cis_dorm_ledger_reverse_action),
                    enabled = !busy,
                    onClick = { onAction(DormUiAction.ReverseLedgerEntry(entry.entryId)) },
                )
            }
        }
    }
}
