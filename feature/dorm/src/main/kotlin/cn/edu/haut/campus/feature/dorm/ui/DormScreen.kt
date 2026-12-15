package cn.edu.haut.campus.feature.dorm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackBanner
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackTone
import cn.edu.haut.campus.core.designsystem.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.XPeachSegmentedTabs
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusStateBanner
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.dorm.R
import cn.edu.haut.campus.feature.dorm.DormPart
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.feature.dorm.state.DormScreenStatus
import cn.edu.haut.campus.feature.dorm.state.DormTab
import cn.edu.haut.campus.feature.dorm.state.DormUiAction
import cn.edu.haut.campus.feature.dorm.state.DormUiState

/** W4-08 宿舍协作：接入 N-01 设计系统、完整 11 态状态视图与 UCR-003 旧版云端降级展示。 */
@Composable
fun DormScreen(
    state: DormUiState,
    onAction: (DormUiAction) -> Unit,
    privateControls: @Composable () -> Unit = {},
    rotationControls: @Composable (Boolean) -> Unit = {},
    groupControls: @Composable () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground),
    ) {
        XPeachTopBar(
            title = stringResource(R.string.cis_dorm_title),
            subtitle = stringResource(R.string.cis_dorm_subtitle),
            badgeText = when (state.status) {
                DormScreenStatus.STALE -> stringResource(R.string.cis_dorm_badge_stale)
                DormScreenStatus.PARTIAL -> stringResource(R.string.cis_dorm_badge_partial)
                DormScreenStatus.OFFLINE -> stringResource(R.string.cis_dorm_badge_offline)
                else -> null
            },
            navigationIcon = {
                XPeachIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cis_dorm_action_back),
                    onClick = { onAction(DormUiAction.Back) },
                )
            },
            actions = {
                XPeachIconButton(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = stringResource(
                        if (state.loading) R.string.cis_dorm_action_loading else R.string.cis_dorm_action_refresh,
                    ),
                    onClick = { if (!state.loading && !state.actionInFlight) onAction(DormUiAction.Refresh) },
                )
            },
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Lg),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap),
        ) {
            XPeachFeedbackBanner(
                message = state.notice,
                tone = XPeachFeedbackTone.INFO,
                onDismiss = { onAction(DormUiAction.ConsumeNotice) },
            )
            if (state.actionInFlight) {
                XPeachWell(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    ) {
                        if (XPeachTheme.reducedMotion) {
                            CircularProgressIndicator(
                                progress = { MotionTokens.ReducedMotionStaticLoadingProgress },
                                modifier = Modifier.size(SizeTokens.Size18),
                                strokeWidth = BorderTokens.Medium,
                            )
                        } else {
                            CircularProgressIndicator(
                                modifier = Modifier.size(SizeTokens.Size18),
                                strokeWidth = BorderTokens.Medium,
                            )
                        }
                        Text(
                            text = stringResource(R.string.cis_dorm_submitting_notice),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            when (state.status) {
                DormScreenStatus.LOADING -> LoadingCard()
                DormScreenStatus.EMPTY -> {
                    EmptyDormContent(state, onAction)
                    groupControls()
                }
                DormScreenStatus.CONTENT,
                DormScreenStatus.PARTIAL,
                DormScreenStatus.STALE -> DormContent(state, onAction, groupControls, rotationControls, privateControls)
                DormScreenStatus.ERROR_RETRYABLE,
                DormScreenStatus.ERROR_NON_RETRYABLE,
                DormScreenStatus.NEEDS_PERMISSION,
                DormScreenStatus.NEEDS_LOGIN,
                DormScreenStatus.OFFLINE,
                DormScreenStatus.UNSUPPORTED -> StatusCard(state, onAction)
            }
            Spacer(modifier = Modifier.height(SpacingTokens.SectionLg))
        }
    }
}

@Composable
private fun EmptyDormContent(state: DormUiState, onAction: (DormUiAction) -> Unit) {
    CampusStateView(
        state = CampusViewState.Empty(
            title = stringResource(R.string.cis_dorm_state_empty_title),
            description = state.statusDetail ?: stringResource(R.string.cis_dorm_state_empty_desc),
        ),
        compact = true,
    )
    GroupCreateCard(state, onAction)
}

@Composable
private fun DormContent(
    state: DormUiState,
    onAction: (DormUiAction) -> Unit,
    groupControls: @Composable () -> Unit,
    rotationControls: @Composable (Boolean) -> Unit,
    privateControls: @Composable () -> Unit,
) {
    val snapshot = state.snapshot
    when (state.status) {
        DormScreenStatus.PARTIAL -> CampusStateBanner(
            state = CampusViewState.Partial(
                title = stringResource(R.string.cis_dorm_state_partial_title),
                description = state.statusDetail ?: stringResource(R.string.cis_dorm_state_partial_desc),
                provenanceKind = ProvenanceBadgeKind.DERIVED,
                primaryAction = CampusStateAction(
                    label = stringResource(R.string.cis_dorm_action_refresh_now),
                    onClick = { onAction(DormUiAction.Refresh) },
                ),
            ),
        )
        DormScreenStatus.STALE -> CampusStateBanner(
            state = CampusViewState.Stale(
                title = stringResource(R.string.cis_dorm_state_stale_title),
                description = state.statusDetail ?: stringResource(R.string.cis_dorm_state_stale_desc),
                primaryAction = CampusStateAction(
                    label = stringResource(R.string.cis_dorm_action_refresh_now),
                    onClick = { onAction(DormUiAction.Refresh) },
                ),
            ),
        )
        else -> Unit
    }
    GroupOverviewCard(state, snapshot, onAction)
    groupControls()
    UtilityReminderCard(state.utilityReminders, onAction)
    XPeachSegmentedTabs(
        items = DormTab.entries.map { it.label },
        selectedIndex = DormTab.entries.indexOf(state.selectedTab).coerceAtLeast(0),
        onSelect = { index -> onAction(DormUiAction.SelectTab(DormTab.entries[index])) },
    )
    val failures = snapshot?.failedParts.orEmpty()
    val related = when (state.selectedTab) {
        DormTab.LEDGER -> setOf(DormPart.ENTRIES, DormPart.BALANCES, DormPart.SETTLEMENTS)
        DormTab.DUTY -> setOf(DormPart.ROTAS, DormPart.TASKS, DormPart.SWAPS)
        DormTab.REPAIRS -> setOf(DormPart.REPAIRS)
    }
    for (part in DormPart.entries.filter { it in failures && (it == DormPart.MEMBERS || it in related) }) {
        CampusOutlinedButton(
            label = if (state.retrying == part) "正在重试${part.label}" else "重新加载${part.label}",
            enabled = !state.loading && !state.actionInFlight,
            onClick = { onAction(DormUiAction.RetryPart(part)) },
        )
    }
    if (state.selectedTab != DormTab.DUTY && DormPart.MEMBERS !in failures &&
        (state.selectedTab != DormTab.LEDGER || DormPart.ENTRIES !in failures) &&
        (state.selectedTab != DormTab.REPAIRS || DormPart.REPAIRS !in failures)) privateControls()
    val displayed = state.copy(actionInFlight = state.actionInFlight || state.loading || DormPart.MEMBERS in failures)
    when (state.selectedTab) {
        DormTab.LEDGER -> LedgerTab(displayed, snapshot, onAction)
        DormTab.DUTY -> {
            val locked = displayed.actionInFlight || related.any { it in failures }
            rotationControls(!locked)
            DutyTab(displayed.copy(actionInFlight = locked), snapshot, onAction)
        }
        DormTab.REPAIRS -> if (DormPart.REPAIRS !in failures) RepairTab(displayed, snapshot, onAction)
    }
}

@Composable
private fun GroupCreateCard(state: DormUiState, onAction: (DormUiAction) -> Unit) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        SectionTitle(
            title = stringResource(R.string.cis_dorm_create_group_title),
            subtitle = stringResource(R.string.cis_dorm_create_group_subtitle),
        )
        OutlinedTextField(
            value = state.newGroupName,
            onValueChange = { onAction(DormUiAction.UpdateNewGroupName(it)) },
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.cis_dorm_create_group_label)) },
            singleLine = true,
        )
        Spacer(Modifier.height(SpacingTokens.Md))
        Box(modifier = Modifier.fillMaxWidth()) {
            CampusPrimaryButton(
                label = stringResource(R.string.cis_dorm_create_group_action),
                onClick = { onAction(DormUiAction.CreateDormGroup) },
                enabled = !state.actionInFlight && state.newGroupName.isNotBlank(),
            )
        }
    }
}
