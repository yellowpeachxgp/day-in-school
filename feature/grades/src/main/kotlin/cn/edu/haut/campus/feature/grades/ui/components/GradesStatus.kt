package cn.edu.haut.campus.feature.grades.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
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
import cn.edu.haut.campus.feature.grades.R
import cn.edu.haut.campus.feature.grades.state.GradesScreenStatus
import cn.edu.haut.campus.feature.grades.state.GradesUiAction

@Composable
private fun toFullScreenViewState(
    status: GradesScreenStatus,
    onAction: (GradesUiAction) -> Unit
): Pair<String, CampusViewState> = when (status) {
    GradesScreenStatus.LOADING -> {
        val title = stringResource(R.string.cis_grades_state_loading_title)
        title to CampusViewState.Loading(
            title = title,
            description = stringResource(R.string.cis_grades_state_loading_desc),
            progress = MotionTokens.ReducedMotionStaticLoadingProgress
        )
    }
    GradesScreenStatus.ERROR_RETRYABLE -> {
        val title = stringResource(R.string.cis_grades_state_error_retryable_title)
        title to CampusViewState.Error(
            title = title,
            description = stringResource(R.string.cis_grades_state_error_retryable_desc),
            retryable = true,
            primaryAction = CampusStateAction(
                label = stringResource(R.string.cis_grades_action_go_sync),
                onClick = { onAction(GradesUiAction.OpenImporter) }
            )
        )
    }
    GradesScreenStatus.ERROR_TERMINAL -> {
        val title = stringResource(R.string.cis_grades_state_error_terminal_title)
        title to CampusViewState.Error(
            title = title,
            description = stringResource(R.string.cis_grades_state_error_terminal_desc),
            retryable = false
        )
    }
    GradesScreenStatus.NEEDS_PERMISSION -> {
        val title = stringResource(R.string.cis_grades_state_needs_permission_title)
        title to CampusViewState.NeedsPermission(
            title = title,
            description = stringResource(R.string.cis_grades_state_needs_permission_desc),
            permissionSummary = stringResource(R.string.cis_grades_state_needs_permission_summary)
        )
    }
    GradesScreenStatus.NEEDS_LOGIN -> {
        val title = stringResource(R.string.cis_grades_state_needs_login_title)
        title to CampusViewState.NeedsLogin(
            title = title,
            description = stringResource(R.string.cis_grades_state_needs_login_desc),
            primaryAction = CampusStateAction(
                label = stringResource(R.string.cis_grades_action_go_login),
                onClick = { onAction(GradesUiAction.OpenImporter) }
            )
        )
    }
    GradesScreenStatus.UNSUPPORTED -> {
        val title = stringResource(R.string.cis_grades_state_unsupported_title)
        title to CampusViewState.Unsupported(
            title = title,
            description = stringResource(R.string.cis_grades_state_unsupported_desc),
            capabilityState = CapabilityState.UNSUPPORTED
        )
    }
    else -> {
        val title = stringResource(R.string.cis_grades_empty_title)
        title to CampusViewState.Empty(
            title = title,
            description = stringResource(R.string.cis_grades_empty_desc)
        )
    }
}

/**
 * 非内容态的统一状态骨架页（接入 N-01 [CampusStateView]）。
 *
 * - 根背景透传 [XPeachTheme.pageContainerBackground]，避免遮挡柔雾/液态底幕；
 * - Loading 使用静态确定进度 [MotionTokens.ReducedMotionStaticLoadingProgress]，杜绝默认无限旋转动画；
 * - 底部统一预留 `navigationBarsPadding() + FloatingDockClearance`。
 */
@Composable
internal fun GradesStatusScaffold(
    status: GradesScreenStatus,
    onAction: (GradesUiAction) -> Unit,
    modifier: Modifier = Modifier
) {
    val (subtitle, viewState) = toFullScreenViewState(status = status, onAction = onAction)
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
    ) {
        XPeachTopBar(
            title = stringResource(R.string.cis_grades_title),
            subtitle = subtitle
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(
                    horizontal = SpacingTokens.PageHorizontal,
                    vertical = SpacingTokens.Xxxl
                ),
            contentAlignment = Alignment.Center
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                CampusStateView(state = viewState)
                Spacer(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .height(SpacingTokens.FloatingDockClearance)
                )
            }
        }
    }
}

/**
 * PARTIAL / STALE / OFFLINE 的统一状态横幅（接入 N-01 [CampusStateBanner]）；
 * CONTENT 与 EMPTY 不输出任何节点。
 */
@Composable
internal fun GradesStatusBanner(
    status: GradesScreenStatus,
    onAction: (GradesUiAction) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val viewState: CampusViewState = when (status) {
        GradesScreenStatus.PARTIAL -> CampusViewState.Partial(
            title = stringResource(R.string.cis_grades_state_partial_title),
            description = stringResource(R.string.cis_grades_state_partial_desc),
            provenanceKind = ProvenanceBadgeKind.ESTIMATED,
            primaryAction = CampusStateAction(
                label = stringResource(R.string.cis_grades_action_complete_sync),
                onClick = { onAction(GradesUiAction.OpenImporter) }
            )
        )
        GradesScreenStatus.STALE -> CampusViewState.Stale(
            title = stringResource(R.string.cis_grades_state_stale_title),
            description = stringResource(R.string.cis_grades_state_stale_desc),
            primaryAction = CampusStateAction(
                label = stringResource(R.string.cis_grades_action_refresh_now),
                onClick = { onAction(GradesUiAction.OpenImporter) }
            )
        )
        GradesScreenStatus.OFFLINE -> CampusViewState.Offline(
            title = stringResource(R.string.cis_grades_state_offline_title),
            description = stringResource(R.string.cis_grades_state_offline_desc),
            hasCachedContent = true
        )
        else -> return
    }
    CampusStateBanner(
        state = viewState,
        modifier = modifier.fillMaxWidth()
    )
}
