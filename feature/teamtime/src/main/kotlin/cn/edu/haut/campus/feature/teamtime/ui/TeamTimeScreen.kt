package cn.edu.haut.campus.feature.teamtime.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackBanner
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackTone
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachSectionHeader
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusStateBanner
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.feature.teamtime.R
import cn.edu.haut.campus.feature.teamtime.TeamTimeScheduleState
import cn.edu.haut.campus.feature.teamtime.state.TeamTimeCandidateUi
import cn.edu.haut.campus.feature.teamtime.state.TeamTimePollUi
import cn.edu.haut.campus.feature.teamtime.state.TeamTimeRange
import cn.edu.haut.campus.feature.teamtime.state.TeamTimeStatus
import cn.edu.haut.campus.feature.teamtime.state.TeamTimeUiAction
import cn.edu.haut.campus.feature.teamtime.state.TeamTimeUiState

/** W4-07 组队找时间：接入 N-01 设计系统、完整 11 态状态视图与 UCR-003 旧版云端降级展示。 */
@Composable
fun TeamTimeScreen(
    state: TeamTimeUiState,
    onAction: (TeamTimeUiAction) -> Unit,
    groupControls: @Composable () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground),
    ) {
        XPeachTopBar(
            title = stringResource(R.string.cis_teamtime_title),
            subtitle = stringResource(R.string.cis_teamtime_subtitle),
            badgeText = when (state.status) {
                TeamTimeStatus.STALE -> stringResource(R.string.cis_teamtime_badge_stale)
                TeamTimeStatus.PARTIAL -> stringResource(R.string.cis_teamtime_badge_partial)
                TeamTimeStatus.OFFLINE -> stringResource(R.string.cis_teamtime_badge_offline)
                else -> null
            },
            navigationIcon = {
                XPeachIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cis_teamtime_action_back),
                    onClick = { onAction(TeamTimeUiAction.BackClicked) },
                )
            },
            actions = {
                XPeachIconButton(
                    icon = Icons.Rounded.Refresh,
                    contentDescription = stringResource(R.string.cis_teamtime_action_refresh),
                    onClick = { if (!state.working) onAction(TeamTimeUiAction.RetryClicked) },
                )
            },
        )

        if (state.working && state.status != TeamTimeStatus.LOADING) {
            if (XPeachTheme.reducedMotion) {
                LinearProgressIndicator(
                    progress = { MotionTokens.ReducedMotionStaticLoadingProgress },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }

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
            )
            if (state.status in setOf(TeamTimeStatus.EMPTY, TeamTimeStatus.CONTENT, TeamTimeStatus.STALE)) {
                XPeachFeedbackBanner(
                    message = state.errorMessage,
                    tone = XPeachFeedbackTone.DANGER,
                )
            }

            when (state.status) {
                TeamTimeStatus.LOADING -> TeamTimeLoadingView()
                TeamTimeStatus.EMPTY,
                TeamTimeStatus.CONTENT,
                TeamTimeStatus.PARTIAL,
                TeamTimeStatus.STALE -> TeamTimeContent(state, onAction, groupControls)
                else -> TeamTimeFullStateView(state, onAction)
            }
            Spacer(modifier = Modifier.height(SpacingTokens.SectionLg))
        }
    }
}

@Composable
private fun TeamTimeLoadingView() {
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        CampusStateView(
            state = CampusViewState.Loading(
                title = stringResource(R.string.cis_teamtime_state_loading_title),
                description = stringResource(R.string.cis_teamtime_state_loading_desc),
                progress = MotionTokens.ReducedMotionStaticLoadingProgress,
            ),
        )
    }
}

@Composable
private fun TeamTimeFullStateView(
    state: TeamTimeUiState,
    onAction: (TeamTimeUiAction) -> Unit,
) {
    val viewState: CampusViewState = when (state.status) {
        TeamTimeStatus.ERROR_RETRYABLE -> CampusViewState.Error(
            title = stringResource(R.string.cis_teamtime_state_error_retryable_title),
            description = state.errorMessage ?: stringResource(R.string.cis_teamtime_state_error_retryable_desc),
            retryable = true,
            primaryAction = CampusStateAction(
                label = stringResource(R.string.cis_teamtime_action_retry),
                onClick = { onAction(TeamTimeUiAction.RetryClicked) },
            ),
        )
        TeamTimeStatus.ERROR_TERMINAL -> CampusViewState.Error(
            title = stringResource(R.string.cis_teamtime_state_error_terminal_title),
            description = state.errorMessage ?: stringResource(R.string.cis_teamtime_state_error_terminal_desc),
            retryable = false,
            secondaryAction = CampusStateAction(
                label = stringResource(R.string.cis_teamtime_action_back),
                onClick = { onAction(TeamTimeUiAction.BackClicked) },
            ),
        )
        TeamTimeStatus.NEEDS_PERMISSION -> CampusViewState.NeedsPermission(
            title = stringResource(R.string.cis_teamtime_state_needs_permission_title),
            description = state.errorMessage ?: stringResource(R.string.cis_teamtime_state_needs_permission_desc),
            primaryAction = CampusStateAction(
                label = stringResource(R.string.cis_teamtime_action_permission),
                onClick = { onAction(TeamTimeUiAction.PermissionRequested) },
            ),
            secondaryAction = CampusStateAction(
                label = stringResource(R.string.cis_teamtime_action_retry),
                onClick = { onAction(TeamTimeUiAction.RetryClicked) },
            ),
        )
        TeamTimeStatus.NEEDS_LOGIN -> CampusViewState.NeedsLogin(
            title = stringResource(R.string.cis_teamtime_state_needs_login_title),
            description = state.errorMessage ?: stringResource(R.string.cis_teamtime_state_needs_login_desc),
            primaryAction = CampusStateAction(
                label = stringResource(R.string.cis_teamtime_action_login),
                onClick = { onAction(TeamTimeUiAction.LoginRequested) },
            ),
        )
        TeamTimeStatus.OFFLINE -> CampusViewState.Offline(
            title = stringResource(R.string.cis_teamtime_state_offline_title),
            description = state.errorMessage ?: stringResource(R.string.cis_teamtime_state_offline_desc),
            primaryAction = CampusStateAction(
                label = stringResource(R.string.cis_teamtime_action_retry),
                onClick = { onAction(TeamTimeUiAction.RetryClicked) },
            ),
        )
        TeamTimeStatus.UNSUPPORTED -> CampusViewState.Unsupported(
            title = stringResource(R.string.cis_teamtime_state_unsupported_title),
            description = state.errorMessage ?: stringResource(R.string.cis_teamtime_state_unsupported_desc),
            capabilityState = CapabilityState.NOT_OPEN,
            secondaryAction = CampusStateAction(
                label = stringResource(R.string.cis_teamtime_action_back),
                onClick = { onAction(TeamTimeUiAction.BackClicked) },
            ),
        )
        else -> CampusViewState.Error(
            title = stringResource(R.string.cis_teamtime_state_error_terminal_title),
            description = state.errorMessage ?: stringResource(R.string.cis_teamtime_state_error_terminal_desc),
            retryable = false,
        )
    }
    Box(
        modifier = Modifier.fillMaxWidth(),
        contentAlignment = Alignment.Center,
    ) {
        CampusStateView(state = viewState)
    }
}

@Composable
private fun TeamTimeContent(
    state: TeamTimeUiState,
    onAction: (TeamTimeUiAction) -> Unit,
    groupControls: @Composable () -> Unit,
) {
    when (state.status) {
        TeamTimeStatus.PARTIAL -> CampusStateBanner(
            state = CampusViewState.Partial(
                title = stringResource(R.string.cis_teamtime_state_partial_title),
                description = state.errorMessage ?: stringResource(R.string.cis_teamtime_state_partial_desc),
                provenanceKind = ProvenanceBadgeKind.DERIVED,
                primaryAction = CampusStateAction(
                    label = stringResource(R.string.cis_teamtime_action_retry),
                    onClick = { onAction(TeamTimeUiAction.RetryClicked) },
                ),
            ),
        )
        TeamTimeStatus.STALE -> CampusStateBanner(
            state = CampusViewState.Stale(
                title = stringResource(R.string.cis_teamtime_state_stale_title),
                description = stringResource(R.string.cis_teamtime_state_stale_desc),
                primaryAction = CampusStateAction(
                    label = stringResource(R.string.cis_teamtime_action_refresh_now),
                    onClick = { onAction(TeamTimeUiAction.RetryClicked) },
                ),
            ),
        )
        else -> Unit
    }

    if (state.selectedGroupId == null) {
        CampusStateView(
            state = CampusViewState.Empty(
                title = stringResource(R.string.cis_teamtime_state_empty_title),
                description = stringResource(R.string.cis_teamtime_state_empty_desc),
            ),
            compact = true,
        )
    }

    GroupSection(state, onAction)
    groupControls()
    if (state.selectedGroupId != null) {
        ShareSection(state, onAction)
        QuerySection(state, onAction)
        CandidatesSection(state, onAction)
        PollSection(state, onAction)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupSection(
    state: TeamTimeUiState,
    onAction: (TeamTimeUiAction) -> Unit,
) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular),
        ) {
            XPeachSectionHeader(
                title = stringResource(R.string.cis_teamtime_section_groups),
                subtitle = stringResource(R.string.cis_teamtime_section_groups_subtitle),
            )
            state.groups.forEach { group ->
                val isSelected = group.id == state.selectedGroupId
                val stateDesc = stringResource(
                    if (isSelected) R.string.cis_teamtime_a11y_group_selected else R.string.cis_teamtime_a11y_group_unselected,
                )
                XPeachWell(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                        .semantics(mergeDescendants = true) {
                            selected = isSelected
                            stateDescription = stateDesc
                        }
                        .clickable(
                            enabled = !state.working,
                            role = Role.RadioButton,
                            onClick = { onAction(TeamTimeUiAction.GroupSelected(group.id)) },
                        ),
                    borderColor = if (isSelected) XPeachTheme.readablePrimary else MaterialTheme.colorScheme.outlineVariant,
                    containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else XPeachTheme.elevatedWellColor,
                ) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                    ) {
                        Text(
                            text = group.name,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        if (isSelected) {
                            XPeachStatusBadge(
                                text = stateDesc,
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = XPeachTheme.readablePrimary,
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(SpacingTokens.Xs))
                    Text(
                        text = stringResource(
                            R.string.cis_teamtime_group_meta,
                            group.typeLabel,
                            group.memberCount,
                            group.roleLabel,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (state.groups.isNotEmpty()) {
                XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)
            }
            Text(
                text = stringResource(R.string.cis_teamtime_create_group_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            OutlinedTextField(
                value = state.groupNameInput,
                onValueChange = { onAction(TeamTimeUiAction.GroupNameChanged(it)) },
                label = { Text(stringResource(R.string.cis_teamtime_group_name_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                enabled = !state.working,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            ) {
                GroupTypePill("study", stringResource(R.string.cis_teamtime_group_type_study), state, onAction)
                GroupTypePill("project", stringResource(R.string.cis_teamtime_group_type_project), state, onAction)
                GroupTypePill("club", stringResource(R.string.cis_teamtime_group_type_club), state, onAction)
            }
            CampusPrimaryButton(
                label = stringResource(R.string.cis_teamtime_action_create_and_select),
                onClick = { onAction(TeamTimeUiAction.CreateGroupClicked) },
                enabled = !state.working && state.groupNameInput.isNotBlank(),
            )
        }
    }
}

@Composable
private fun GroupTypePill(
    type: String,
    label: String,
    state: TeamTimeUiState,
    onAction: (TeamTimeUiAction) -> Unit,
) {
    XPeachFilterPill(
        label = label,
        selected = state.groupTypeInput == type,
        onClick = { if (!state.working) onAction(TeamTimeUiAction.GroupTypeSelected(type)) },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShareSection(
    state: TeamTimeUiState,
    onAction: (TeamTimeUiAction) -> Unit,
) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular),
        ) {
            XPeachSectionHeader(title = stringResource(R.string.cis_teamtime_section_share))
            Text(
                text = stringResource(R.string.cis_teamtime_range_title),
                style = MaterialTheme.typography.labelLarge,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
            ) {
                TeamTimeRange.entries.forEach { range ->
                    XPeachFilterPill(
                        label = stringResource(
                            when (range) {
                                TeamTimeRange.NEXT_DAY -> R.string.cis_teamtime_range_day
                                TeamTimeRange.NEXT_SEVEN_DAYS -> R.string.cis_teamtime_range_seven_days
                                TeamTimeRange.NEXT_WEEK -> R.string.cis_teamtime_range_next_week
                            },
                        ),
                        selected = state.range == range,
                        onClick = { if (!state.working) onAction(TeamTimeUiAction.RangeSelected(range)) },
                    )
                }
            }
            Text(
                text = stringResource(R.string.cis_teamtime_share_window, state.shareWindowLabel),
                style = MaterialTheme.typography.bodySmall,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
            ) {
                ProvenanceBadge(kind = ProvenanceBadgeKind.USER_REPORTED, compact = true)
                XPeachStatusBadge(
                    text = state.share.statusLabel,
                    containerColor = if (state.share.shared) XPeachTheme.successContainer else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (state.share.shared) XPeachTheme.onSuccessContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = stringResource(R.string.cis_teamtime_share_privacy_rule),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            XPeachWell(
                modifier = Modifier.fillMaxWidth(),
                containerColor = XPeachTheme.elevatedWellColor,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                    Text(
                        text = state.share.detailLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    state.share.expiresLabel?.let { expires ->
                        Text(
                            text = stringResource(R.string.cis_teamtime_share_expires, expires),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = if (state.localComparisonAvailable) {
                            stringResource(
                                R.string.cis_teamtime_share_counts,
                                state.localBusyBlockCount,
                                state.sharingMemberCount,
                                state.activeMemberCount,
                            )
                        } else {
                            stringResource(R.string.cis_teamtime_share_local_unavailable)
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            ) {
                CampusPrimaryButton(
                    label = stringResource(
                        if (state.share.shared) R.string.cis_teamtime_action_refresh_share
                        else R.string.cis_teamtime_action_explicit_share,
                    ),
                    onClick = { onAction(TeamTimeUiAction.ShareBusyBlocksClicked) },
                    enabled = !state.working,
                )
                CampusOutlinedButton(
                    label = stringResource(R.string.cis_teamtime_action_withdraw_share),
                    onClick = { onAction(TeamTimeUiAction.WithdrawSharingClicked) },
                    enabled = !state.working && state.share.canWithdraw,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun QuerySection(
    state: TeamTimeUiState,
    onAction: (TeamTimeUiAction) -> Unit,
) {
    val stackStepper = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular),
        ) {
            XPeachSectionHeader(
                title = stringResource(R.string.cis_teamtime_section_query),
                subtitle = stringResource(R.string.cis_teamtime_query_window, state.queryWindowLabel),
            )
            Text(
                text = stringResource(R.string.cis_teamtime_duration_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            ) {
                listOf(30, 60, 90, 120).forEach { minutes ->
                    XPeachFilterPill(
                        label = stringResource(R.string.cis_teamtime_duration_minutes, minutes),
                        selected = state.durationMinutes == minutes,
                        onClick = { if (!state.working) onAction(TeamTimeUiAction.DurationSelected(minutes)) },
                    )
                }
            }
            val decreaseA11y = stringResource(R.string.cis_teamtime_a11y_decrease_min_attendees, state.minAttendees)
            val increaseA11y = stringResource(R.string.cis_teamtime_a11y_increase_min_attendees, state.minAttendees)
            XPeachWell(
                modifier = Modifier.fillMaxWidth(),
                containerColor = XPeachTheme.elevatedWellColor,
            ) {
                if (stackStepper) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    ) {
                        Text(
                            text = stringResource(R.string.cis_teamtime_min_attendees_label, state.minAttendees),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                        ) {
                            CampusOutlinedButton(
                                label = stringResource(R.string.cis_teamtime_action_decrease),
                                leadingIcon = Icons.Rounded.Remove,
                                contentDescription = decreaseA11y,
                                enabled = !state.working && state.minAttendees > 1,
                                onClick = { onAction(TeamTimeUiAction.MinAttendeesChanged(state.minAttendees - 1)) },
                            )
                            CampusOutlinedButton(
                                label = stringResource(R.string.cis_teamtime_action_increase),
                                leadingIcon = Icons.Rounded.Add,
                                contentDescription = increaseA11y,
                                enabled = !state.working && state.minAttendees < state.activeMemberCount,
                                onClick = { onAction(TeamTimeUiAction.MinAttendeesChanged(state.minAttendees + 1)) },
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    ) {
                        Text(
                            text = stringResource(R.string.cis_teamtime_min_attendees_label, state.minAttendees),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        CampusOutlinedButton(
                            label = stringResource(R.string.cis_teamtime_action_decrease),
                            leadingIcon = Icons.Rounded.Remove,
                            contentDescription = decreaseA11y,
                            enabled = !state.working && state.minAttendees > 1,
                            onClick = { onAction(TeamTimeUiAction.MinAttendeesChanged(state.minAttendees - 1)) },
                        )
                        CampusOutlinedButton(
                            label = stringResource(R.string.cis_teamtime_action_increase),
                            leadingIcon = Icons.Rounded.Add,
                            contentDescription = increaseA11y,
                            enabled = !state.working && state.minAttendees < state.activeMemberCount,
                            onClick = { onAction(TeamTimeUiAction.MinAttendeesChanged(state.minAttendees + 1)) },
                        )
                    }
                }
            }
            CampusPrimaryButton(
                label = stringResource(R.string.cis_teamtime_action_query_availability),
                onClick = { onAction(TeamTimeUiAction.QueryAvailabilityClicked) },
                enabled = !state.working,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CandidatesSection(
    state: TeamTimeUiState,
    onAction: (TeamTimeUiAction) -> Unit,
) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular),
        ) {
            XPeachSectionHeader(title = stringResource(R.string.cis_teamtime_section_candidates))
            ProvenanceBadge(kind = ProvenanceBadgeKind.DERIVED, compact = true)
            if (state.candidates.isEmpty()) {
                Text(
                    text = stringResource(R.string.cis_teamtime_candidates_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (state.pageCount > 1) {
                Text(
                    text = stringResource(R.string.cis_teamtime_candidate_page, state.candidatePage + 1, state.pageCount),
                    style = MaterialTheme.typography.labelLarge,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                    CampusTextButton(
                        label = stringResource(R.string.cis_teamtime_candidate_previous),
                        enabled = !state.working && state.candidatePage > 0,
                        onClick = { onAction(TeamTimeUiAction.CandidatePageChanged(state.candidatePage - 1)) },
                    )
                    CampusTextButton(
                        label = stringResource(R.string.cis_teamtime_candidate_next),
                        enabled = !state.working && state.candidatePage + 1 < state.pageCount,
                        onClick = { onAction(TeamTimeUiAction.CandidatePageChanged(state.candidatePage + 1)) },
                    )
                }
            }
            state.visibleCandidates.forEach { candidate ->
                CandidateSlotCard(candidate = candidate, working = state.working, onAction = onAction)
            }
            if (state.candidates.isNotEmpty()) {
                XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)
                OutlinedTextField(
                    value = state.pollTitleInput,
                    onValueChange = { onAction(TeamTimeUiAction.PollTitleChanged(it)) },
                    label = { Text(stringResource(R.string.cis_teamtime_poll_title_label)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !state.working,
                )
                Text(
                    text = stringResource(R.string.cis_teamtime_selected_candidates_count, state.selectedCandidateCount),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                CampusPrimaryButton(
                    label = stringResource(R.string.cis_teamtime_action_create_poll),
                    onClick = { onAction(TeamTimeUiAction.CreatePollClicked) },
                    enabled = state.canCreatePoll,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CandidateSlotCard(
    candidate: TeamTimeCandidateUi,
    working: Boolean,
    onAction: (TeamTimeUiAction) -> Unit,
) {
    val stateDesc = stringResource(
        if (candidate.selected) R.string.cis_teamtime_candidate_selected else R.string.cis_teamtime_candidate_unselected,
    )
    val heatColor = when {
        candidate.personalConflicts -> XPeachTheme.onDangerContainer
        candidate.unknownLabel != null -> XPeachTheme.onWarnContainer
        else -> XPeachTheme.onSuccessContainer
    }
    val heatBg = when {
        candidate.personalConflicts -> XPeachTheme.dangerContainer
        candidate.unknownLabel != null -> XPeachTheme.warnContainer
        else -> XPeachTheme.successContainer
    }
    val shape = RoundedCornerShape(RadiusTokens.Well)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
            .clip(shape)
            .background(if (candidate.selected) MaterialTheme.colorScheme.primaryContainer else XPeachTheme.elevatedWellColor)
            .border(
                width = if (candidate.selected) BorderTokens.Strong else BorderTokens.Hairline,
                color = if (candidate.selected) XPeachTheme.readablePrimary else MaterialTheme.colorScheme.outlineVariant,
                shape = shape,
            )
            .semantics(mergeDescendants = true) {
                selected = candidate.selected
                stateDescription = stateDesc
            }
            .clickable(enabled = !working, role = Role.Checkbox) {
                onAction(TeamTimeUiAction.CandidateToggled(candidate.key))
            }
            .padding(SpacingTokens.WellPadding),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
    ) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
        ) {
            Text(
                text = (if (candidate.selected) "☑ " else "☐ ") + candidate.timeLabel,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            XPeachStatusBadge(
                text = stringResource(
                    if (candidate.personalConflicts) R.string.cis_teamtime_candidate_badge_conflict
                    else R.string.cis_teamtime_candidate_badge_free,
                ),
                containerColor = heatBg,
                contentColor = heatColor,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(SizeTokens.ProgressTrackThin)
                .clip(RoundedCornerShape(RadiusTokens.Pill))
                .background(heatColor),
        )
        Text(
            text = candidate.quorumLabel,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        candidate.unknownLabel?.let { unknown ->
            Text(
                text = unknown,
                style = MaterialTheme.typography.bodySmall,
                color = XPeachTheme.onWarnContainer,
            )
        }
        Text(
            text = candidate.personalLabel,
            style = MaterialTheme.typography.bodySmall,
            color = if (candidate.personalConflicts) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PollSection(
    state: TeamTimeUiState,
    onAction: (TeamTimeUiAction) -> Unit,
) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular),
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
            ) {
                XPeachSectionHeader(title = stringResource(R.string.cis_teamtime_section_polls))
                CampusTextButton(
                    label = stringResource(R.string.cis_teamtime_action_refresh_polls),
                    enabled = !state.working,
                    onClick = { onAction(TeamTimeUiAction.RefreshPollsClicked) },
                )
            }
            state.pollReadError?.let { readErr ->
                XPeachFeedbackBanner(message = readErr, tone = XPeachFeedbackTone.DANGER)
            }
            if (state.polls.isEmpty() && state.poll == null && state.pollReadError == null && !state.working) {
                Text(
                    text = stringResource(R.string.cis_teamtime_polls_empty),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            state.polls.forEach { item ->
                XPeachWell(
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                        .clickable(enabled = !state.working, role = Role.Button) {
                            onAction(TeamTimeUiAction.PollSelected(item.pollId))
                        },
                    containerColor = XPeachTheme.elevatedWellColor,
                ) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(modifier = Modifier.height(SpacingTokens.Xxs))
                    Text(
                        text = if (item.hasConflict) {
                            stringResource(R.string.cis_teamtime_poll_status_conflict, item.statusLabel)
                        } else {
                            item.statusLabel
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (item.hasConflict) XPeachTheme.onWarnContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    item.schedule?.let { schedule ->
                        Text(
                            text = stringResource(
                                when (schedule) {
                                    TeamTimeScheduleState.ADDED -> R.string.cis_teamtime_schedule_added
                                    TeamTimeScheduleState.PENDING -> R.string.cis_teamtime_schedule_pending
                                    TeamTimeScheduleState.UNKNOWN -> R.string.cis_teamtime_schedule_unknown
                                    TeamTimeScheduleState.CONFLICT -> R.string.cis_teamtime_schedule_conflict
                                },
                            ),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
            if (state.hasMorePolls) {
                CampusTextButton(
                    label = stringResource(R.string.cis_teamtime_action_more_polls),
                    enabled = !state.working,
                    onClick = { onAction(TeamTimeUiAction.MorePollsClicked) },
                )
            }
        }
    }
    val poll = state.poll ?: return
    PollDetailCard(poll = poll, working = state.working, onAction = onAction)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PollDetailCard(
    poll: TeamTimePollUi,
    working: Boolean,
    onAction: (TeamTimeUiAction) -> Unit,
) {
    XPeachCard(modifier = Modifier.fillMaxWidth().testTag("teamtime-poll-detail")) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular),
        ) {
            XPeachSectionHeader(
                title = stringResource(R.string.cis_teamtime_section_poll_detail),
                subtitle = poll.statusLabel + " · " + poll.deadlineLabel,
            )
            Text(
                text = poll.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            poll.lastConflictDetectedLabel?.let { detected ->
                XPeachFeedbackBanner(
                    message = stringResource(R.string.cis_teamtime_poll_conflict_banner, detected),
                    tone = XPeachFeedbackTone.WARNING,
                )
            }
            poll.options.forEach { option ->
                XPeachWell(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = if (option.confirmed) XPeachTheme.successContainer else XPeachTheme.elevatedWellColor,
                    borderColor = if (option.confirmed) XPeachTheme.onSuccessContainer else MaterialTheme.colorScheme.outlineVariant,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                        Text(
                            text = if (option.confirmed) {
                                stringResource(R.string.cis_teamtime_poll_option_confirmed, option.timeLabel)
                            } else {
                                option.timeLabel
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = if (option.mine) {
                                stringResource(R.string.cis_teamtime_poll_option_mine, option.voteLabel)
                            } else {
                                option.voteLabel
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                        ) {
                            if (poll.canVote) {
                                CampusOutlinedButton(
                                    label = stringResource(
                                        if (option.mine) R.string.cis_teamtime_action_voted else R.string.cis_teamtime_action_vote,
                                    ),
                                    onClick = { onAction(TeamTimeUiAction.VoteClicked(option.optionId)) },
                                    enabled = !working && !option.mine,
                                )
                            }
                            if (poll.canConfirm) {
                                CampusPrimaryButton(
                                    label = stringResource(R.string.cis_teamtime_action_confirm_slot),
                                    onClick = { onAction(TeamTimeUiAction.ConfirmClicked(option.optionId)) },
                                    enabled = !working,
                                )
                            }
                        }
                    }
                }
            }
            poll.confirmedEventId?.let { eventId ->
                Text(
                    text = stringResource(
                        when (poll.schedule) {
                            TeamTimeScheduleState.ADDED -> R.string.cis_teamtime_schedule_saved_detail
                            TeamTimeScheduleState.PENDING -> R.string.cis_teamtime_schedule_pending_detail
                            TeamTimeScheduleState.CONFLICT -> R.string.cis_teamtime_schedule_conflict
                            TeamTimeScheduleState.UNKNOWN, null -> R.string.cis_teamtime_schedule_unknown
                        },
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                if (poll.canAddToSchedule) {
                    CampusPrimaryButton(
                        label = stringResource(R.string.cis_teamtime_action_add_to_schedule),
                        onClick = { onAction(TeamTimeUiAction.AddToScheduleClicked(poll.pollId, eventId)) },
                        enabled = !working,
                    )
                }
            }
            Text(
                text = stringResource(R.string.cis_teamtime_poll_confirm_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
