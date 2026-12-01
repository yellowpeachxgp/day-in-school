package cn.edu.haut.campus.feature.settings.root.data.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.feature.settings.state.SettingsUiMatrix

/**
 * 将 W0-06c 既有 [SettingsUiMatrix] 统一映射为 N-01 [CampusViewState]，
 * 供 N-02e 设置二级页全集在零改动 `*UiState`/`*ViewModel` 的前提下接入 [CampusStateContainer]。
 */
internal fun SettingsUiMatrix.toSecondaryCampusViewState(
    loadingTitle: String? = null,
    loadingDescription: String? = null,
    emptyTitle: String? = null,
    emptyDescription: String? = null,
    partialTitle: String? = null,
    partialDescription: String? = null,
    staleTitle: String? = null,
    staleDescription: String? = null,
    staleLastUpdatedText: String? = null,
    needsPermissionTitle: String? = null,
    needsPermissionDescription: String? = null,
    needsLoginTitle: String? = null,
    needsLoginDescription: String? = null,
    offlineTitle: String? = null,
    offlineDescription: String? = null,
    offlineHasCachedContent: Boolean = false,
    unsupportedTitle: String? = null,
    unsupportedDescription: String? = null,
    primaryAction: CampusStateAction? = null,
    secondaryAction: CampusStateAction? = null,
    provenanceKind: ProvenanceBadgeKind? = null,
    capabilityState: CapabilityState? = null
): CampusViewState = when (status) {
    SettingsUiMatrix.Status.CONTENT -> CampusViewState.Content
    SettingsUiMatrix.Status.LOADING -> CampusViewState.Loading(
        title = loadingTitle,
        description = message ?: loadingDescription,
        progress = MotionTokens.ReducedMotionStaticLoadingProgress
    )
    SettingsUiMatrix.Status.EMPTY -> CampusViewState.Empty(
        title = emptyTitle,
        description = message ?: emptyDescription,
        primaryAction = primaryAction,
        secondaryAction = secondaryAction
    )
    SettingsUiMatrix.Status.PARTIAL -> CampusViewState.Partial(
        title = partialTitle,
        description = message ?: partialDescription,
        provenanceKind = provenanceKind,
        primaryAction = primaryAction,
        secondaryAction = secondaryAction
    )
    SettingsUiMatrix.Status.STALE -> CampusViewState.Stale(
        title = staleTitle,
        description = message ?: staleDescription,
        lastUpdatedText = staleLastUpdatedText,
        primaryAction = primaryAction,
        secondaryAction = secondaryAction
    )
    SettingsUiMatrix.Status.ERROR -> CampusViewState.Error(
        description = message,
        retryable = retryable,
        primaryAction = if (retryable) primaryAction else null,
        secondaryAction = secondaryAction
    )
    SettingsUiMatrix.Status.NEEDS_PERMISSION -> CampusViewState.NeedsPermission(
        title = needsPermissionTitle,
        description = message ?: needsPermissionDescription,
        primaryAction = primaryAction,
        secondaryAction = secondaryAction
    )
    SettingsUiMatrix.Status.NEEDS_LOGIN -> CampusViewState.NeedsLogin(
        title = needsLoginTitle,
        description = message ?: needsLoginDescription,
        primaryAction = primaryAction,
        secondaryAction = secondaryAction
    )
    SettingsUiMatrix.Status.OFFLINE -> CampusViewState.Offline(
        title = offlineTitle,
        description = message ?: offlineDescription,
        primaryAction = primaryAction,
        secondaryAction = secondaryAction,
        hasCachedContent = offlineHasCachedContent
    )
    SettingsUiMatrix.Status.UNSUPPORTED -> CampusViewState.Unsupported(
        title = unsupportedTitle,
        description = message ?: unsupportedDescription,
        capabilityState = capabilityState,
        primaryAction = primaryAction,
        secondaryAction = secondaryAction
    )
}

@Composable
internal fun isSecondaryLargeFontScale(): Boolean =
    LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
