package cn.edu.haut.campus.feature.dorm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.community.GroupMemberRole
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachSectionHeader
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.core.model.Staleness
import cn.edu.haut.campus.feature.dorm.DormMember
import cn.edu.haut.campus.feature.dorm.DormSnapshot
import cn.edu.haut.campus.feature.dorm.DormUtilityReminder
import cn.edu.haut.campus.feature.dorm.R
import cn.edu.haut.campus.feature.dorm.state.DormScreenStatus
import cn.edu.haut.campus.feature.dorm.state.DormUiAction
import cn.edu.haut.campus.feature.dorm.state.DormUiState

/** 旧记录没有备注来源。只折叠当前字段完整匹配的旧模板，同文的手填内容仍可展开核对。 */
@Composable
internal fun HistoryNote(
    recordId: String,
    label: String,
    value: String?,
    legacyTemplate: String?,
    color: Color = Color.Unspecified,
) {
    if (value.isNullOrBlank()) return
    if (value == legacyTemplate) {
        var expanded by remember(recordId, value) { mutableStateOf(false) }
        CampusTextButton(
            label = if (expanded) "收起原始$label" else "查看原始$label",
            onClick = { expanded = !expanded },
        )
        if (!expanded) return
    }
    Text("$label：$value", style = MaterialTheme.typography.labelSmall, color = color)
}

@Composable
internal fun SectionTitle(title: String, subtitle: String?) {
    XPeachSectionHeader(title = title, subtitle = subtitle)
    Spacer(Modifier.height(SpacingTokens.Md))
}

@Composable
internal fun LoadingCard() {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        CampusStateView(
            state = CampusViewState.Loading(
                title = stringResource(R.string.cis_dorm_state_loading_title),
                description = stringResource(R.string.cis_dorm_state_loading_desc),
                progress = MotionTokens.ReducedMotionStaticLoadingProgress,
            ),
        )
    }
}

@Composable
internal fun StatusCard(state: DormUiState, onAction: (DormUiAction) -> Unit) {
    val defaultDesc = stringResource(R.string.cis_dorm_state_default_desc)
    val viewState: CampusViewState = when (state.status) {
        DormScreenStatus.ERROR_RETRYABLE -> CampusViewState.Error(
            title = stringResource(R.string.cis_dorm_state_error_retryable_title),
            description = state.statusDetail ?: defaultDesc,
            retryable = true,
            primaryAction = CampusStateAction(
                label = stringResource(R.string.cis_dorm_action_retry),
                onClick = { onAction(DormUiAction.Refresh) },
            ),
        )
        DormScreenStatus.ERROR_NON_RETRYABLE -> CampusViewState.Error(
            title = stringResource(R.string.cis_dorm_state_error_non_retryable_title),
            description = state.statusDetail ?: defaultDesc,
            retryable = false,
            secondaryAction = CampusStateAction(
                label = stringResource(R.string.cis_dorm_action_back),
                onClick = { onAction(DormUiAction.Back) },
            ),
        )
        DormScreenStatus.NEEDS_PERMISSION -> CampusViewState.NeedsPermission(
            title = stringResource(R.string.cis_dorm_state_needs_permission_title),
            description = state.statusDetail ?: defaultDesc,
            primaryAction = if (state.statusRetryable) {
                CampusStateAction(
                    label = stringResource(R.string.cis_dorm_action_retry),
                    onClick = { onAction(DormUiAction.Refresh) },
                )
            } else {
                null
            },
            secondaryAction = CampusStateAction(
                label = stringResource(R.string.cis_dorm_action_back),
                onClick = { onAction(DormUiAction.Back) },
            ),
        )
        DormScreenStatus.NEEDS_LOGIN -> CampusViewState.NeedsLogin(
            title = stringResource(R.string.cis_dorm_state_needs_login_title),
            description = state.statusDetail ?: defaultDesc,
            primaryAction = CampusStateAction(
                label = if (state.loginAvailable) "登录校园云" else stringResource(R.string.cis_dorm_action_back),
                onClick = { onAction(if (state.loginAvailable) DormUiAction.OpenLogin else DormUiAction.Back) },
            ),
        )
        DormScreenStatus.OFFLINE -> CampusViewState.Offline(
            title = stringResource(R.string.cis_dorm_state_offline_title),
            description = state.statusDetail ?: defaultDesc,
            primaryAction = CampusStateAction(
                label = stringResource(R.string.cis_dorm_action_retry),
                onClick = { onAction(DormUiAction.Refresh) },
            ),
        )
        DormScreenStatus.UNSUPPORTED -> CampusViewState.Unsupported(
            title = stringResource(R.string.cis_dorm_state_unsupported_title),
            description = state.statusDetail ?: stringResource(R.string.cis_dorm_state_unsupported_desc),
            capabilityState = CapabilityState.NOT_OPEN,
            secondaryAction = CampusStateAction(
                label = stringResource(R.string.cis_dorm_action_back),
                onClick = { onAction(DormUiAction.Back) },
            ),
        )
        else -> CampusViewState.Error(
            title = stringResource(R.string.cis_dorm_state_error_retryable_title),
            description = state.statusDetail ?: defaultDesc,
            retryable = state.statusRetryable,
        )
    }

    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        CampusStateView(state = viewState)
    }

    if (state.status == DormScreenStatus.NEEDS_LOGIN) {
        XPeachWell(
            modifier = Modifier.fillMaxWidth(),
            containerColor = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Text(
                text = stringResource(R.string.cis_dorm_login_boundary_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GroupOverviewCard(state: DormUiState, snapshot: DormSnapshot?, onAction: (DormUiAction) -> Unit) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        val selected = snapshot?.groups?.firstOrNull { it.groupId == snapshot.selectedGroupId }
        val subtitle = if (selected == null) {
            stringResource(R.string.cis_dorm_group_unselected)
        } else {
            val role = GroupMemberRole.entries.firstOrNull { it.name == selected.myRole }?.label ?: "未知"
            val baseMeta = stringResource(R.string.cis_dorm_group_meta, selected.memberCount, role)
            if (snapshot.staleness == Staleness.STALE) {
                stringResource(R.string.cis_dorm_group_meta_stale, baseMeta)
            } else {
                baseMeta
            }
        }
        SectionTitle(selected?.name ?: stringResource(R.string.cis_dorm_group_default_title), subtitle)
        if (snapshot?.staleness == Staleness.STALE) {
            ProvenanceBadge(kind = ProvenanceBadgeKind.STALE, compact = true)
            Spacer(Modifier.height(SpacingTokens.Sm))
        }
        if ((snapshot?.groups?.size ?: 0) > 1) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            ) {
                snapshot?.groups?.forEach { group ->
                    XPeachFilterPill(
                        label = group.name,
                        selected = group.groupId == snapshot.selectedGroupId,
                        compact = true,
                        onClick = { if (!state.actionInFlight) onAction(DormUiAction.SelectGroup(group.groupId)) },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UtilityReminderCard(reminders: List<DormUtilityReminder>, onAction: (DormUiAction) -> Unit) {
    val stackRows = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
            ) {
                XPeachSectionHeader(
                    title = stringResource(R.string.cis_dorm_utility_title),
                    subtitle = stringResource(R.string.cis_dorm_utility_subtitle),
                )
                CampusTextButton(
                    label = stringResource(R.string.cis_dorm_utility_detail_action),
                    onClick = { onAction(DormUiAction.OpenElectricity) },
                )
            }
            ProvenanceBadge(kind = ProvenanceBadgeKind.ESTIMATED, compact = true)
            if (reminders.isEmpty()) {
                Text(
                    text = stringResource(R.string.cis_dorm_utility_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                reminders.forEach { reminder ->
                    val badgeText = if (reminder.lowBalance) {
                        stringResource(R.string.cis_dorm_utility_low_balance, reminder.balanceText)
                    } else {
                        stringResource(R.string.cis_dorm_utility_normal_balance, reminder.balanceText)
                    }
                    val badgeContainer = if (reminder.lowBalance) XPeachTheme.dangerContainer else XPeachTheme.successContainer
                    val badgeContent = if (reminder.lowBalance) XPeachTheme.onDangerContainer else XPeachTheme.onSuccessContainer
                    XPeachWell(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = XPeachTheme.elevatedWellColor,
                    ) {
                        if (stackRows) {
                            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                                Text(
                                    text = reminder.meterLabel,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                )
                                XPeachStatusBadge(
                                    text = badgeText,
                                    containerColor = badgeContainer,
                                    contentColor = badgeContent,
                                )
                                Text(
                                    text = reminder.detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs),
                                ) {
                                    Text(
                                        text = reminder.meterLabel,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = reminder.detail,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                XPeachStatusBadge(
                                    text = badgeText,
                                    containerColor = badgeContainer,
                                    contentColor = badgeContent,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MemberPillRow(members: List<DormMember>, selectedId: String?, onSelect: (String) -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
    ) {
        members.forEach { member ->
            XPeachFilterPill(
                label = member.displayLabel,
                selected = selectedId == member.memberId || (selectedId == null && members.firstOrNull()?.memberId == member.memberId),
                compact = true,
                onClick = { onSelect(member.memberId) },
            )
        }
    }
}
