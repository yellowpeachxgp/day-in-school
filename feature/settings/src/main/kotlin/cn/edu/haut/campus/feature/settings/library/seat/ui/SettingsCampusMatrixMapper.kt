package cn.edu.haut.campus.feature.settings.library.seat.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusStateBanner
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

/**
 * 将 W0-06c 的 [SettingsUiMatrix] 统一映射为 N-01 设计系统 [CampusViewState]，
 * 覆盖全部 10 态（含可重试/不可重试双错态），且不改动既有 `*UiState` 契约。
 */
@Composable
internal fun SettingsUiMatrix.toCampusServicesViewState(
    loadingTitle: String? = null,
    emptyTitle: String? = null,
    emptyDescription: String? = null,
    partialProvenance: ProvenanceBadgeKind = ProvenanceBadgeKind.ESTIMATED,
    onRetry: (() -> Unit)? = null,
    onRefresh: (() -> Unit)? = null,
    onLogin: (() -> Unit)? = null,
    onGrantPermission: (() -> Unit)? = null,
    onOpenOfficial: (() -> Unit)? = null
): CampusViewState {
    val detail = message?.takeIf { it.isNotBlank() }
    val retryLabel = stringResource(R.string.settings_libtools_action_retry)
    val refreshLabel = stringResource(R.string.settings_libtools_action_refresh)
    val loginLabel = stringResource(R.string.settings_libtools_action_login)
    val officialLabel = stringResource(R.string.settings_libtools_action_open_official)

    return when (status) {
        SettingsUiMatrix.Status.CONTENT -> CampusViewState.Content
        SettingsUiMatrix.Status.LOADING -> CampusViewState.Loading(
            title = loadingTitle ?: stringResource(R.string.settings_libtools_state_loading_title),
            description = detail ?: stringResource(R.string.settings_libtools_state_loading_desc),
            progress = if (XPeachTheme.reducedMotion) MotionTokens.ReducedMotionStaticLoadingProgress else null
        )
        SettingsUiMatrix.Status.EMPTY -> CampusViewState.Empty(
            title = emptyTitle ?: stringResource(R.string.settings_libtools_state_empty_title),
            description = detail ?: emptyDescription ?: stringResource(R.string.settings_libtools_state_empty_desc),
            primaryAction = onRefresh?.let { CampusStateAction(refreshLabel, it) }
        )
        SettingsUiMatrix.Status.PARTIAL -> CampusViewState.Partial(
            title = stringResource(R.string.settings_libtools_state_partial_title),
            description = detail ?: stringResource(R.string.settings_libtools_state_partial_desc),
            provenanceKind = partialProvenance,
            primaryAction = onRefresh?.let { CampusStateAction(refreshLabel, it) }
        )
        SettingsUiMatrix.Status.STALE -> CampusViewState.Stale(
            title = stringResource(R.string.settings_libtools_state_stale_title),
            description = detail ?: stringResource(R.string.settings_libtools_state_stale_desc),
            primaryAction = onRefresh?.let { CampusStateAction(refreshLabel, it) }
        )
        SettingsUiMatrix.Status.ERROR -> CampusViewState.Error(
            title = if (retryable) {
                stringResource(R.string.settings_libtools_state_error_retryable_title)
            } else {
                stringResource(R.string.settings_libtools_state_error_terminal_title)
            },
            description = detail ?: if (retryable) {
                stringResource(R.string.settings_libtools_state_error_retryable_desc)
            } else {
                stringResource(R.string.settings_libtools_state_error_terminal_desc)
            },
            retryable = retryable,
            primaryAction = if (retryable) {
                onRetry?.let { CampusStateAction(retryLabel, it) }
            } else {
                null
            },
            secondaryAction = onOpenOfficial?.let { CampusStateAction(officialLabel, it) }
        )
        SettingsUiMatrix.Status.NEEDS_PERMISSION -> CampusViewState.NeedsPermission(
            title = stringResource(R.string.settings_libtools_state_permission_title),
            description = detail ?: stringResource(R.string.settings_libtools_state_permission_desc),
            primaryAction = onGrantPermission?.let { CampusStateAction(retryLabel, it) }
        )
        SettingsUiMatrix.Status.NEEDS_LOGIN -> CampusViewState.NeedsLogin(
            title = stringResource(R.string.settings_libtools_state_login_title),
            description = detail ?: stringResource(R.string.settings_libtools_state_login_desc),
            primaryAction = onLogin?.let { CampusStateAction(loginLabel, it) }
        )
        SettingsUiMatrix.Status.OFFLINE -> CampusViewState.Offline(
            title = stringResource(R.string.settings_libtools_state_offline_title),
            description = detail ?: stringResource(R.string.settings_libtools_state_offline_desc),
            primaryAction = onRetry?.let { CampusStateAction(retryLabel, it) },
            hasCachedContent = true
        )
        SettingsUiMatrix.Status.UNSUPPORTED -> CampusViewState.Unsupported(
            title = stringResource(R.string.settings_libtools_state_unsupported_title),
            description = detail ?: stringResource(R.string.settings_libtools_state_unsupported_desc),
            capabilityState = CapabilityState.UNSUPPORTED,
            secondaryAction = onOpenOfficial?.let { CampusStateAction(officialLabel, it) }
        )
    }
}

/**
 * 校园生活服务统一状态容器壳：
 * - [CampusViewState.Content]：直通渲染业务内容；
 * - [CampusViewState.Partial] / [CampusViewState.Stale] / [CampusViewState.Offline]（有缓存）：
 *   顶部呈现带标准水平页边距的 [CampusStateBanner]，下方保留完整滚动内容；
 * - 其余 Tier 1 替换态：在可滚动容器内居中展示 [CampusStateContainer]（防 200% 字号裁切）。
 */
@Composable
internal fun CampusServicesMatrixBody(
    viewState: CampusViewState,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val isOverlayBannerState = viewState is CampusViewState.Partial ||
        viewState is CampusViewState.Stale ||
        (viewState is CampusViewState.Offline && viewState.hasCachedContent)

    when {
        viewState is CampusViewState.Content -> {
            CampusStateContainer(
                state = viewState,
                modifier = modifier.fillMaxSize(),
                content = content
            )
        }
        isOverlayBannerState -> {
            Column(modifier = modifier.fillMaxSize()) {
                CampusStateBanner(
                    state = viewState,
                    modifier = Modifier.padding(
                        horizontal = SpacingTokens.PageHorizontal,
                        vertical = SpacingTokens.Sm
                    )
                )
                CampusStateContainer(
                    state = CampusViewState.Content,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    content = content
                )
            }
        }
        else -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(
                        horizontal = SpacingTokens.PageHorizontal,
                        vertical = SpacingTokens.Xl
                    ),
                contentAlignment = Alignment.Center
            ) {
                CampusStateContainer(
                    state = viewState,
                    overlayContentOnPartialAndStale = true,
                    overlayContentOnOffline = true,
                    content = content
                )
            }
        }
    }
}

/**
 * 减少动画感知的行内加载指示器：Reduced Motion 下自动切换为静态确定进度，避免无休止旋转与测试挂死。
 */
@Composable
internal fun CampusServicesInlineProgress(
    modifier: Modifier = Modifier,
    size: Dp = SizeTokens.Size18,
    strokeWidth: Dp = BorderTokens.Medium
) {
    if (XPeachTheme.reducedMotion) {
        CircularProgressIndicator(
            progress = { MotionTokens.ReducedMotionStaticLoadingProgress },
            modifier = modifier.size(size),
            strokeWidth = strokeWidth
        )
    } else {
        CircularProgressIndicator(
            modifier = modifier.size(size),
            strokeWidth = strokeWidth
        )
    }
}

/**
 * 200% 大字号自适应双按钮/多操作排布：常规字号横向等宽排布，字号倍率 >= 1.5x 或仅单按钮时自动切纵向全宽堆叠。
 */
@Composable
internal fun CampusServicesAdaptiveActionPair(
    primary: @Composable (Modifier) -> Unit,
    secondary: (@Composable (Modifier) -> Unit)? = null,
    modifier: Modifier = Modifier,
    horizontalSpacing: Dp = SpacingTokens.Md,
    verticalSpacing: Dp = SpacingTokens.Md
) {
    val isStacked = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    if (isStacked || secondary == null) {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(verticalSpacing)
        ) {
            primary(Modifier.fillMaxWidth())
            secondary?.invoke(Modifier.fillMaxWidth())
        }
    } else {
        Row(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(horizontalSpacing),
            verticalAlignment = Alignment.CenterVertically
        ) {
            primary(Modifier.weight(1f))
            secondary(Modifier.weight(1f))
        }
    }
}
