package cn.edu.haut.campus.feature.timetable.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusStateBanner
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.feature.timetable.R
import cn.edu.haut.campus.feature.timetable.state.TimetableScreenStatus
import cn.edu.haut.campus.feature.timetable.state.TimetableUiAction

@Composable
private fun timetableFullViewState(
    status: TimetableScreenStatus,
    onAction: (TimetableUiAction) -> Unit
): Pair<String, CampusViewState> = when (status) {
    TimetableScreenStatus.LOADING -> {
        val title = stringResource(R.string.cis_timetable_state_loading_title)
        title to CampusViewState.Loading(
            title = title,
            description = stringResource(R.string.cis_timetable_state_loading_desc),
            // 截图门禁与减少动画安全：Loading 骨架使用确定性进度，避免无限旋转阻塞主时钟。
            progress = MotionTokens.ReducedMotionStaticLoadingProgress
        )
    }
    TimetableScreenStatus.ERROR_RETRYABLE -> {
        val title = stringResource(R.string.cis_timetable_state_error_retryable_title)
        title to CampusViewState.Error(
            title = title,
            description = stringResource(R.string.cis_timetable_state_error_retryable_desc),
            retryable = true,
            primaryAction = CampusStateAction(
                label = stringResource(R.string.cis_timetable_state_action_sync),
                onClick = { onAction(TimetableUiAction.OpenImporter) }
            )
        )
    }
    TimetableScreenStatus.ERROR_TERMINAL -> {
        val title = stringResource(R.string.cis_timetable_state_error_terminal_title)
        title to CampusViewState.Error(
            title = title,
            description = stringResource(R.string.cis_timetable_state_error_terminal_desc),
            retryable = false,
            secondaryAction = CampusStateAction(
                label = stringResource(R.string.cis_timetable_state_action_sync),
                onClick = { onAction(TimetableUiAction.OpenImporter) }
            )
        )
    }
    TimetableScreenStatus.NEEDS_PERMISSION -> {
        val title = stringResource(R.string.cis_timetable_state_needs_permission_title)
        title to CampusViewState.NeedsPermission(
            title = title,
            description = stringResource(R.string.cis_timetable_state_needs_permission_desc),
            permissionSummary = stringResource(R.string.cis_timetable_state_needs_permission_summary),
            primaryAction = CampusStateAction(
                label = stringResource(R.string.cis_timetable_state_action_sync),
                onClick = { onAction(TimetableUiAction.OpenImporter) }
            )
        )
    }
    TimetableScreenStatus.NEEDS_LOGIN -> {
        val title = stringResource(R.string.cis_timetable_state_needs_login_title)
        title to CampusViewState.NeedsLogin(
            title = title,
            description = stringResource(R.string.cis_timetable_state_needs_login_desc),
            primaryAction = CampusStateAction(
                label = stringResource(R.string.cis_timetable_state_action_login),
                onClick = { onAction(TimetableUiAction.OpenImporter) }
            )
        )
    }
    TimetableScreenStatus.UNSUPPORTED -> {
        val title = stringResource(R.string.cis_timetable_state_unsupported_title)
        title to CampusViewState.Unsupported(
            title = title,
            description = stringResource(R.string.cis_timetable_state_unsupported_desc),
            capabilityState = CapabilityState.UNSUPPORTED,
            secondaryAction = CampusStateAction(
                label = stringResource(R.string.cis_timetable_state_action_sync),
                onClick = { onAction(TimetableUiAction.OpenImporter) }
            )
        )
    }
    else -> {
        val title = stringResource(R.string.cis_timetable_state_unknown_title)
        title to CampusViewState.Empty(
            title = title,
            description = stringResource(R.string.cis_timetable_state_unknown_desc)
        )
    }
}

/** 非内容态的统一骨架页；接入 N-01 CampusStateView、透明底幕透传与悬浮 Dock 安全区避让。 */
@Composable
internal fun TimetableStatusScaffold(
    status: TimetableScreenStatus,
    onAction: (TimetableUiAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val (subtitle, viewState) = timetableFullViewState(status = status, onAction = onAction)
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
    ) {
        XPeachTopBar(
            title = stringResource(R.string.cis_timetable_title),
            subtitle = subtitle
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Xxxl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            CampusStateView(state = viewState)
            Spacer(
                modifier = Modifier
                    .testTag("timetable_status_dock_clearance")
                    .navigationBarsPadding()
                    .height(SpacingTokens.FloatingDockClearance)
            )
        }
    }
}

/** PARTIAL / STALE / OFFLINE 的统一状态横幅；CONTENT 与 EMPTY 不输出任何节点。 */
@Composable
internal fun TimetableStatusBanner(
    status: TimetableScreenStatus,
    modifier: Modifier = Modifier,
    onAction: ((TimetableUiAction) -> Unit)? = null
) {
    val viewState: CampusViewState = when (status) {
        TimetableScreenStatus.PARTIAL -> CampusViewState.Partial(
            title = stringResource(R.string.cis_timetable_state_partial_title),
            description = stringResource(R.string.cis_timetable_state_partial_desc),
            provenanceKind = ProvenanceBadgeKind.ESTIMATED,
            primaryAction = onAction?.let { dispatch ->
                CampusStateAction(
                    label = stringResource(R.string.cis_timetable_state_action_sync),
                    onClick = { dispatch(TimetableUiAction.OpenImporter) }
                )
            }
        )
        TimetableScreenStatus.STALE -> CampusViewState.Stale(
            title = stringResource(R.string.cis_timetable_state_stale_title),
            description = stringResource(R.string.cis_timetable_state_stale_desc),
            primaryAction = onAction?.let { dispatch ->
                CampusStateAction(
                    label = stringResource(R.string.cis_timetable_state_action_refresh),
                    onClick = { dispatch(TimetableUiAction.OpenImporter) }
                )
            }
        )
        TimetableScreenStatus.OFFLINE -> CampusViewState.Offline(
            title = stringResource(R.string.cis_timetable_state_offline_title),
            description = stringResource(R.string.cis_timetable_state_offline_desc),
            hasCachedContent = true,
            primaryAction = onAction?.let { dispatch ->
                CampusStateAction(
                    label = stringResource(R.string.cis_timetable_state_action_sync),
                    onClick = { dispatch(TimetableUiAction.OpenImporter) }
                )
            }
        )
        else -> return
    }
    CampusStateBanner(
        state = viewState,
        modifier = modifier.fillMaxWidth()
    )
}
