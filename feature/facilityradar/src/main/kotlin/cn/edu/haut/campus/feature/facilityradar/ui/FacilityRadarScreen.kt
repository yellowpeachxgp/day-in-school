package cn.edu.haut.campus.feature.facilityradar.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.zIndex
import kotlin.math.abs
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackBanner
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackTone
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.XPeachMapTokens
import cn.edu.haut.campus.core.designsystem.XPeachSectionHeader
import cn.edu.haut.campus.core.designsystem.XPeachSegmentedTabs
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
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.MapSurfaceTokens
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.facility.FacilityObservationState
import cn.edu.haut.campus.core.facility.FacilityStatusMetric
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.feature.facilityradar.FacilityReminderAvailability
import cn.edu.haut.campus.feature.facilityradar.R
import cn.edu.haut.campus.feature.facilityradar.state.FacilityMetricStatusUi
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarItemUi
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarStatus
import cn.edu.haut.campus.feature.facilityradar.state.FacilityMapTarget
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarUiAction
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarUiState
import cn.edu.haut.campus.feature.facilityradar.state.FacilityRadarViewMode
import cn.edu.haut.campus.feature.facilityradar.state.FacilityTimerDraft

/** W4-10 设施雷达：接入 N-01 设计系统、48dp 雷达点无障碍热区、分歧并列展示与 UCR-003 降级态。 */
@Composable
fun FacilityRadarScreen(
    state: FacilityRadarUiState,
    onAction: (FacilityRadarUiAction) -> Unit,
    onNavigateToMap: ((FacilityMapTarget) -> Unit)? = null,
) {
    val hasActiveFilter = state.query.isNotBlank() ||
        state.selectedType != null ||
        state.selectedCapability != null || state.selectedCampus != null || state.verifiedOnly || state.favoritesOnly
    val hasLocalCatalog = state.entries.isNotEmpty() ||
        (state.status != FacilityRadarStatus.LOADING &&
            (state.availableTypes.isNotEmpty() || state.availableCapabilities.isNotEmpty()))
    val fullScreenStateOnly = !hasLocalCatalog && !hasActiveFilter && state.status in setOf(
        FacilityRadarStatus.LOADING,
        FacilityRadarStatus.UNSUPPORTED,
        FacilityRadarStatus.ERROR_RETRYABLE,
        FacilityRadarStatus.ERROR_TERMINAL,
        FacilityRadarStatus.NEEDS_PERMISSION,
        FacilityRadarStatus.NEEDS_LOGIN,
        FacilityRadarStatus.OFFLINE,
    )
    val clearFilters = {
        if (state.selectedCampus != null) onAction(FacilityRadarUiAction.CampusSelected(null))
        if (state.verifiedOnly) onAction(FacilityRadarUiAction.VerifiedOnlyToggled)
        if (state.favoritesOnly) onAction(FacilityRadarUiAction.FavoritesOnlyToggled)
        if (state.query.isNotEmpty()) {
            onAction(FacilityRadarUiAction.QueryChanged(""))
        }
        if (state.selectedType != null) {
            onAction(FacilityRadarUiAction.TypeFilterSelected(null))
        }
        if (state.selectedCapability != null) {
            onAction(FacilityRadarUiAction.CapabilityFilterSelected(null))
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(XPeachTheme.pageContainerBackground),
        ) {
            XPeachTopBar(
                title = stringResource(R.string.cis_facilityradar_title),
                subtitle = stringResource(R.string.cis_facilityradar_subtitle),
                badgeText = when (state.status) {
                    FacilityRadarStatus.STALE -> stringResource(R.string.cis_facilityradar_badge_stale)
                    FacilityRadarStatus.PARTIAL -> stringResource(R.string.cis_facilityradar_badge_partial)
                    FacilityRadarStatus.OFFLINE -> stringResource(R.string.cis_facilityradar_badge_offline)
                    else -> null
                },
                navigationIcon = {
                    XPeachIconButton(
                        icon = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = stringResource(R.string.cis_facilityradar_action_back),
                        onClick = { onAction(FacilityRadarUiAction.BackClicked) },
                    )
                },
                actions = {
                    XPeachIconButton(
                        icon = Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.cis_facilityradar_action_refresh),
                        onClick = { if (!state.working) onAction(FacilityRadarUiAction.RetryClicked) },
                    )
                },
            )

            if (state.working && state.status != FacilityRadarStatus.LOADING) {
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
                if (state.status == FacilityRadarStatus.CONTENT && state.errorMessage != null) {
                    XPeachFeedbackBanner(
                        message = state.errorMessage,
                        tone = XPeachFeedbackTone.DANGER,
                    )
                }

                StatusSection(
                    state = state,
                    compact = !fullScreenStateOnly,
                    hasActiveFilter = hasActiveFilter,
                    hasLocalCatalog = hasLocalCatalog,
                    onClearFilters = clearFilters,
                    onAction = onAction,
                )

                if (!fullScreenStateOnly) {
                    FilterSection(state, onAction)
                    if (state.entries.isNotEmpty()) {
                        ViewModeSection(state, onAction)
                        when (state.viewMode) {
                            FacilityRadarViewMode.LIST -> FacilityList(state, onAction)
                            FacilityRadarViewMode.MAP -> FacilityMap(state, onAction)
                        }
                    } else if (state.status != FacilityRadarStatus.EMPTY && state.status != FacilityRadarStatus.LOADING) {
                        FilteredEmptyCard(
                            hasActiveFilter = hasActiveFilter,
                            onClearFilters = clearFilters,
                        )
                    }
                    state.selectedEntry?.let { entry ->
                        DetailSection(entry, state, onAction)
                        val destination = entry.mapTarget
                        if (onNavigateToMap != null && destination != null) {
                            CampusOutlinedButton(
                                label = stringResource(R.string.cis_facilityradar_open_map),
                                onClick = { onNavigateToMap(destination) }
                            )
                        }
                    }
                }
                state.missingSubscriptions.forEach { (id, ref) ->
                    Text(
                        stringResource(R.string.cis_facilityradar_missing_subscription, ref),
                        style = MaterialTheme.typography.bodySmall
                    )
                    CampusOutlinedButton(
                        label = stringResource(R.string.cis_facilityradar_action_unsubscribe),
                        enabled = state.subscriptionFresh && !state.working,
                        onClick = { onAction(FacilityRadarUiAction.CancelMissingSubscription(id)) }
                    )
                }
                TimerSection(state, onAction)
                Spacer(modifier = Modifier.height(SpacingTokens.SectionLg))
            }
        }
        state.timerDraft?.let { TimerEditor(it, state.working, onAction) }
    }
}

@Composable
private fun StatusSection(
    state: FacilityRadarUiState,
    compact: Boolean,
    hasActiveFilter: Boolean,
    hasLocalCatalog: Boolean,
    onClearFilters: () -> Unit,
    onAction: (FacilityRadarUiAction) -> Unit,
) {
    val viewState: CampusViewState = when (state.status) {
        FacilityRadarStatus.CONTENT -> return
        FacilityRadarStatus.LOADING -> CampusViewState.Loading(
            title = stringResource(R.string.cis_facilityradar_state_loading_title),
            description = state.errorMessage ?: stringResource(R.string.cis_facilityradar_state_loading_desc),
            progress = MotionTokens.ReducedMotionStaticLoadingProgress,
        )
        FacilityRadarStatus.EMPTY -> CampusViewState.Empty(
            title = stringResource(R.string.cis_facilityradar_state_empty_title),
            description = state.errorMessage ?: stringResource(R.string.cis_facilityradar_state_empty_desc),
            primaryAction = CampusStateAction(
                label = stringResource(R.string.cis_facilityradar_action_retry),
                onClick = { onAction(FacilityRadarUiAction.RetryClicked) },
            ),
            secondaryAction = if (hasActiveFilter) {
                CampusStateAction(
                    label = stringResource(R.string.cis_facilityradar_action_clear_filters),
                    onClick = onClearFilters,
                )
            } else {
                null
            },
        )
        FacilityRadarStatus.PARTIAL -> CampusViewState.Partial(
            title = stringResource(R.string.cis_facilityradar_state_partial_title),
            description = state.errorMessage ?: stringResource(R.string.cis_facilityradar_state_partial_desc),
            provenanceKind = ProvenanceBadgeKind.USER_REPORTED,
            primaryAction = CampusStateAction(
                label = stringResource(R.string.cis_facilityradar_action_retry),
                onClick = { onAction(FacilityRadarUiAction.RetryClicked) },
            ),
        )
        FacilityRadarStatus.STALE -> CampusViewState.Stale(
            title = stringResource(R.string.cis_facilityradar_state_stale_title),
            description = state.errorMessage ?: stringResource(R.string.cis_facilityradar_state_stale_desc),
            primaryAction = CampusStateAction(
                label = stringResource(R.string.cis_facilityradar_action_refresh_now),
                onClick = { onAction(FacilityRadarUiAction.RetryClicked) },
            ),
        )
        FacilityRadarStatus.ERROR_RETRYABLE -> CampusViewState.Error(
            title = stringResource(R.string.cis_facilityradar_state_error_retryable_title),
            description = state.errorMessage ?: stringResource(R.string.cis_facilityradar_state_error_retryable_desc),
            retryable = true,
            primaryAction = CampusStateAction(
                label = stringResource(R.string.cis_facilityradar_action_retry),
                onClick = { onAction(FacilityRadarUiAction.RetryClicked) },
            ),
        )
        FacilityRadarStatus.ERROR_TERMINAL -> CampusViewState.Error(
            title = stringResource(R.string.cis_facilityradar_state_error_terminal_title),
            description = state.errorMessage ?: stringResource(R.string.cis_facilityradar_state_error_terminal_desc),
            retryable = false,
            secondaryAction = CampusStateAction(
                label = stringResource(R.string.cis_facilityradar_action_back),
                onClick = { onAction(FacilityRadarUiAction.BackClicked) },
            ),
        )
        FacilityRadarStatus.NEEDS_PERMISSION -> CampusViewState.NeedsPermission(
            title = stringResource(R.string.cis_facilityradar_state_needs_permission_title),
            description = state.errorMessage ?: stringResource(R.string.cis_facilityradar_state_needs_permission_desc),
            primaryAction = CampusStateAction(
                label = stringResource(R.string.cis_facilityradar_action_permission),
                onClick = { onAction(FacilityRadarUiAction.PermissionRequested) },
            ),
        )
        FacilityRadarStatus.NEEDS_LOGIN -> CampusViewState.NeedsLogin(
            title = stringResource(R.string.cis_facilityradar_state_needs_login_title),
            description = state.errorMessage ?: stringResource(R.string.cis_facilityradar_state_needs_login_desc),
            primaryAction = CampusStateAction(
                label = stringResource(R.string.cis_facilityradar_action_login),
                onClick = { onAction(FacilityRadarUiAction.LoginRequested) },
            ),
        )
        FacilityRadarStatus.OFFLINE -> CampusViewState.Offline(
            title = stringResource(R.string.cis_facilityradar_state_offline_title),
            description = state.errorMessage ?: stringResource(R.string.cis_facilityradar_state_offline_desc),
            primaryAction = CampusStateAction(
                label = stringResource(R.string.cis_facilityradar_action_retry),
                onClick = { onAction(FacilityRadarUiAction.RetryClicked) },
            ),
            hasCachedContent = hasLocalCatalog,
        )
        FacilityRadarStatus.UNSUPPORTED -> CampusViewState.Unsupported(
            title = stringResource(R.string.cis_facilityradar_state_unsupported_title),
            description = state.errorMessage ?: stringResource(R.string.cis_facilityradar_state_unsupported_desc),
            capabilityState = CapabilityState.NOT_OPEN,
            secondaryAction = CampusStateAction(
                label = stringResource(R.string.cis_facilityradar_action_back),
                onClick = { onAction(FacilityRadarUiAction.BackClicked) },
            ),
        )
    }

    if (compact) {
        CampusStateBanner(state = viewState)
    } else {
        Box(
            modifier = Modifier.fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            CampusStateView(state = viewState)
        }
    }
}

@Composable
private fun FilteredEmptyCard(
    hasActiveFilter: Boolean,
    onClearFilters: () -> Unit,
) {
    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("facility-radar-filtered-empty"),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            Text(
                text = stringResource(R.string.cis_facilityradar_state_empty_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = stringResource(R.string.cis_facilityradar_state_empty_desc),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (hasActiveFilter) {
                CampusOutlinedButton(
                    label = stringResource(R.string.cis_facilityradar_action_clear_filters),
                    onClick = onClearFilters,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterSection(state: FacilityRadarUiState, onAction: (FacilityRadarUiAction) -> Unit) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            OutlinedTextField(
                value = state.query,
                onValueChange = { onAction(FacilityRadarUiAction.QueryChanged(it)) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("facility-radar-search-input"),
                label = { Text(stringResource(R.string.cis_facilityradar_search_label)) },
                singleLine = true,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                XPeachFilterPill(
                    label = stringResource(R.string.cis_facilityradar_filter_verified),
                    selected = state.verifiedOnly, compact = true,
                    onClick = { onAction(FacilityRadarUiAction.VerifiedOnlyToggled) }
                )
                XPeachFilterPill(
                    label = stringResource(R.string.cis_facilityradar_filter_favorites),
                    selected = state.favoritesOnly, compact = true,
                    onClick = { onAction(FacilityRadarUiAction.FavoritesOnlyToggled) }
                )
                state.campuses.forEach { (id, name) ->
                    XPeachFilterPill(
                        label = name, selected = id == state.selectedCampus, compact = true,
                        onClick = { onAction(FacilityRadarUiAction.CampusSelected(id.takeUnless { it == state.selectedCampus })) }
                    )
                }
            }
            if (state.availableTypes.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.cis_facilityradar_filter_type),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                ) {
                    XPeachFilterPill(
                        label = stringResource(R.string.cis_facilityradar_filter_all),
                        selected = state.selectedType == null,
                        compact = true,
                        onClick = { onAction(FacilityRadarUiAction.TypeFilterSelected(null)) },
                    )
                    state.availableTypes.forEach { (key, label) ->
                        XPeachFilterPill(
                            label = label,
                            selected = state.selectedType == key,
                            compact = true,
                            onClick = { onAction(FacilityRadarUiAction.TypeFilterSelected(key)) },
                        )
                    }
                }
            }
            if (state.availableCapabilities.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.cis_facilityradar_filter_capability),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                ) {
                    XPeachFilterPill(
                        label = stringResource(R.string.cis_facilityradar_filter_any),
                        selected = state.selectedCapability == null,
                        compact = true,
                        onClick = { onAction(FacilityRadarUiAction.CapabilityFilterSelected(null)) },
                    )
                    state.availableCapabilities.forEach { (key, label) ->
                        XPeachFilterPill(
                            label = label,
                            selected = state.selectedCapability == key,
                            compact = true,
                            onClick = { onAction(FacilityRadarUiAction.CapabilityFilterSelected(key)) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ViewModeSection(state: FacilityRadarUiState, onAction: (FacilityRadarUiAction) -> Unit) {
    val listLabel = stringResource(R.string.cis_facilityradar_view_list)
    val mapLabel = stringResource(R.string.cis_facilityradar_view_map)
    XPeachSegmentedTabs(
        options = listOf(FacilityRadarViewMode.LIST, FacilityRadarViewMode.MAP),
        selectedOption = state.viewMode,
        labelProvider = { mode ->
            when (mode) {
                FacilityRadarViewMode.LIST -> listLabel
                FacilityRadarViewMode.MAP -> mapLabel
            }
        },
        onSelect = { onAction(FacilityRadarUiAction.ViewModeSelected(it)) },
    )
}

@Composable
private fun FacilityList(state: FacilityRadarUiState, onAction: (FacilityRadarUiAction) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
        state.entries.take(state.visibleLimit).forEach { entry ->
            FacilityCard(
                entry = entry,
                isSelected = entry.placeRef == state.selectedPlaceRef,
                isStaleSnapshot = state.status == FacilityRadarStatus.STALE,
                onAction = onAction,
            )
        }
        if (state.entries.size > state.visibleLimit) {
            CampusOutlinedButton(
                label = stringResource(R.string.cis_facilityradar_show_more, state.entries.size - state.visibleLimit),
                onClick = { onAction(FacilityRadarUiAction.ShowMore) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FacilityCard(
    entry: FacilityRadarItemUi,
    isSelected: Boolean,
    isStaleSnapshot: Boolean,
    onAction: (FacilityRadarUiAction) -> Unit,
) {
    val selectedDesc = stringResource(
        if (isSelected) cn.edu.haut.campus.core.designsystem.R.string.cis_ds_a11y_selected
        else cn.edu.haut.campus.core.designsystem.R.string.cis_ds_a11y_unselected,
    )
    val badgeKind = when {
        entry.cloudUnverifiable -> ProvenanceBadgeKind.UNVERIFIED
        entry.primaryUnknown || isStaleSnapshot -> ProvenanceBadgeKind.STALE
        else -> ProvenanceBadgeKind.USER_REPORTED
    }
    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                selected = isSelected
                stateDescription = selectedDesc
            },
        borderColor = if (isSelected) XPeachTheme.readablePrimary else MaterialTheme.colorScheme.outlineVariant,
        onClick = { onAction(FacilityRadarUiAction.FacilitySelected(entry.placeRef)) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
                    Text(
                        text = entry.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = entry.typeLabel + " · " + entry.locationLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                CampusTextButton(
                    label = stringResource(
                        if (entry.favorite) R.string.cis_facilityradar_action_favorited
                        else R.string.cis_facilityradar_action_favorite,
                    ),
                    contentDescription = stringResource(
                        if (entry.favorite) R.string.cis_facilityradar_a11y_unfavorite
                        else R.string.cis_facilityradar_a11y_favorite,
                        entry.name,
                    ),
                    onClick = { onAction(FacilityRadarUiAction.FavoriteToggled(entry.placeRef)) },
                )
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
            ) {
                XPeachStatusBadge(
                    text = entry.primaryStatusLabel,
                    containerColor = statusContainerColor(entry.primaryUnknown, entry.primaryContested),
                    contentColor = statusTextColor(entry.primaryUnknown, entry.primaryContested),
                )
                ProvenanceBadge(kind = badgeKind, compact = true)
                if (entry.primaryContested) {
                    XPeachStatusBadge(
                        text = stringResource(R.string.cis_facilityradar_badge_contested),
                        containerColor = XPeachTheme.warnContainer,
                        contentColor = XPeachTheme.onWarnContainer,
                    )
                }
                if (isSelected) {
                    XPeachStatusBadge(
                        text = stringResource(R.string.cis_facilityradar_badge_selected),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = XPeachTheme.readablePrimary,
                    )
                }
            }
            if (entry.capabilityLabels.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.cis_facilityradar_capabilities_prefix, entry.capabilityLabels.joinToString("、")),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (entry.subscribed) {
                Text(
                    text = stringResource(R.string.cis_facilityradar_subscribed_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = XPeachTheme.readablePrimary,
                )
            }
            entry.activeTimer?.let { timer ->
                Text(
                    text = timer.label + " · " + timer.dueLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private data class MappedRadarMarker(
    val entry: FacilityRadarItemUi,
    val offsetX: Dp,
    val offsetY: Dp,
    val centerPx: Offset,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FacilityMap(state: FacilityRadarUiState, onAction: (FacilityRadarUiAction) -> Unit) {
    val isDark = XPeachTheme.isDark
    val canvasShape = RoundedCornerShape(RadiusTokens.Card)
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            XPeachSectionHeader(
                title = stringResource(R.string.cis_facilityradar_map_title),
                subtitle = stringResource(R.string.cis_facilityradar_map_subtitle),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
            ) {
                MapLegendChip(
                    color = statusMarkerColor(unknown = false, contested = false),
                    label = stringResource(R.string.cis_facilityradar_map_legend_available),
                )
                MapLegendChip(
                    color = statusMarkerColor(unknown = false, contested = true),
                    label = stringResource(R.string.cis_facilityradar_map_legend_contested),
                )
                MapLegendChip(
                    color = statusMarkerColor(unknown = true, contested = false),
                    label = stringResource(R.string.cis_facilityradar_map_legend_unknown),
                )
            }
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.25f)
                    .clip(canvasShape)
                    .background(XPeachMapTokens.canvasBackground(isDark))
                    .border(BorderTokens.Subtle, MaterialTheme.colorScheme.outlineVariant, canvasShape)
                    .testTag("facility-radar-map-canvas"),
            ) {
                val touchSize = TouchTargetTokens.MinTouchTarget
                val halfTouch = touchSize / 2
                val maxOffsetX = (maxWidth - touchSize).coerceAtLeast(SpacingTokens.None)
                val maxOffsetY = (maxHeight - touchSize).coerceAtLeast(SpacingTokens.None)
                val density = LocalDensity.current
                val currentOnAction by rememberUpdatedState(onAction)
                val halfTouchPx = with(density) { halfTouch.toPx() }
                val mappedMarkers = state.entries.mapNotNull { entry ->
                    val x = entry.mapX
                    val y = entry.mapY
                    if (x != null && y != null) {
                        val offsetX = (maxWidth * x - halfTouch).coerceIn(SpacingTokens.None, maxOffsetX)
                        val offsetY = (maxHeight * y - halfTouch).coerceIn(SpacingTokens.None, maxOffsetY)
                        MappedRadarMarker(
                            entry = entry,
                            offsetX = offsetX,
                            offsetY = offsetY,
                            centerPx = with(density) {
                                Offset((offsetX + halfTouch).toPx(), (offsetY + halfTouch).toPx())
                            },
                        )
                    } else {
                        null
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(mappedMarkers, state.selectedPlaceRef, halfTouchPx) {
                            detectTapGestures { tapOffset ->
                                val hitCandidates = mappedMarkers.filter { marker ->
                                    abs(tapOffset.x - marker.centerPx.x) <= halfTouchPx &&
                                        abs(tapOffset.y - marker.centerPx.y) <= halfTouchPx
                                }
                                if (hitCandidates.isEmpty()) return@detectTapGestures
                                val minDistSq = hitCandidates.minOf { marker ->
                                    val dx = tapOffset.x - marker.centerPx.x
                                    val dy = tapOffset.y - marker.centerPx.y
                                    dx * dx + dy * dy
                                }
                                val tiedNearest = hitCandidates.filter { marker ->
                                    val dx = tapOffset.x - marker.centerPx.x
                                    val dy = tapOffset.y - marker.centerPx.y
                                    (dx * dx + dy * dy) <= minDistSq + 1f
                                }
                                val winner = if (tiedNearest.size > 1) {
                                    val currentIndex = tiedNearest.indexOfFirst { it.entry.placeRef == state.selectedPlaceRef }
                                    if (currentIndex >= 0) {
                                        tiedNearest[(currentIndex + 1) % tiedNearest.size]
                                    } else {
                                        tiedNearest.first()
                                    }
                                } else {
                                    tiedNearest.first()
                                }
                                currentOnAction(FacilityRadarUiAction.FacilitySelected(winner.entry.placeRef))
                            }
                        },
                ) {
                    mappedMarkers.forEach { marker ->
                        val entry = marker.entry
                        val isSelected = entry.placeRef == state.selectedPlaceRef
                        val markerColor = statusMarkerColor(entry.primaryUnknown, entry.primaryContested)
                        val selectedDesc = stringResource(
                            if (isSelected) cn.edu.haut.campus.core.designsystem.R.string.cis_ds_a11y_selected
                            else cn.edu.haut.campus.core.designsystem.R.string.cis_ds_a11y_unselected,
                        )
                        val markerA11y = stringResource(
                            R.string.cis_facilityradar_a11y_map_marker,
                            entry.name,
                            entry.primaryStatusLabel,
                            selectedDesc,
                        )
                        Box(
                            modifier = Modifier
                                .offset(x = marker.offsetX, y = marker.offsetY)
                                .zIndex(if (isSelected) 1f else 0f)
                                .size(touchSize)
                                .testTag("facility-radar-marker-${entry.placeRef}")
                                .semantics(mergeDescendants = true) {
                                    role = Role.Button
                                    contentDescription = markerA11y
                                    selected = isSelected
                                    stateDescription = selectedDesc
                                    onClick(label = null) {
                                        currentOnAction(FacilityRadarUiAction.FacilitySelected(entry.placeRef))
                                        true
                                    }
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isSelected) {
                                Box(
                                    modifier = Modifier
                                        .size(SizeTokens.Size28)
                                        .clip(CircleShape)
                                        .background(markerColor.copy(alpha = 0.24f)),
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .size(SizeTokens.Size18)
                                    .clip(CircleShape)
                                    .background(markerColor)
                                    .border(BorderTokens.Medium, MaterialTheme.colorScheme.surface, CircleShape),
                            )
                        }
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                state.entries.filter { it.mapX != null }.take(5).forEach { entry ->
                    val isSelected = entry.placeRef == state.selectedPlaceRef
                    XPeachWell(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget)
                            .clickable(role = Role.Button) {
                                onAction(FacilityRadarUiAction.FacilitySelected(entry.placeRef))
                            },
                        borderColor = if (isSelected) XPeachTheme.readablePrimary else MaterialTheme.colorScheme.outlineVariant,
                        containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else XPeachTheme.elevatedWellColor,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(SizeTokens.IndicatorLg)
                                    .clip(CircleShape)
                                    .background(statusMarkerColor(entry.primaryUnknown, entry.primaryContested)),
                            )
                            Text(
                                text = entry.name + " · " + entry.primaryStatusLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MapLegendChip(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
    ) {
        Box(
            modifier = Modifier
                .size(SizeTokens.IndicatorMd)
                .clip(CircleShape)
                .background(color),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun statusMarkerColor(unknown: Boolean, contested: Boolean): Color {
    val isDark = XPeachTheme.isDark
    return when {
        contested -> MapSurfaceTokens.crowdMedium(isDark)
        unknown -> MapSurfaceTokens.scaleBar(isDark)
        else -> MapSurfaceTokens.crowdLow(isDark)
    }
}

@Composable
private fun statusContainerColor(unknown: Boolean, contested: Boolean): Color {
    val isDark = XPeachTheme.isDark
    return when {
        contested -> XPeachTheme.warnContainer
        unknown -> if (isDark) ColorTokens.State.StaleDark.container else ColorTokens.State.StaleLight.container
        else -> XPeachTheme.successContainer
    }
}

@Composable
private fun statusTextColor(unknown: Boolean, contested: Boolean): Color {
    val isDark = XPeachTheme.isDark
    return when {
        contested -> XPeachTheme.onWarnContainer
        unknown -> if (isDark) ColorTokens.State.StaleDark.onContainer else ColorTokens.State.StaleLight.onContainer
        else -> XPeachTheme.onSuccessContainer
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailSection(
    entry: FacilityRadarItemUi,
    state: FacilityRadarUiState,
    onAction: (FacilityRadarUiAction) -> Unit,
) {
    val catalogNote = if (entry.provenanceLabel.startsWith("DATA_PACKAGE")) {
        stringResource(R.string.cis_facilityradar_catalog_unverified_note)
    } else {
        entry.provenanceLabel
    }
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)) {
            XPeachSectionHeader(
                title = stringResource(R.string.cis_facilityradar_detail_title),
                subtitle = entry.name + " · " + entry.locationLabel,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
            ) {
                ProvenanceBadge(kind = ProvenanceBadgeKind.UNVERIFIED, compact = true)
                Text(
                    text = catalogNote,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (entry.cloudUnverifiable) {
                XPeachFeedbackBanner(
                    message = stringResource(R.string.cis_facilityradar_cloud_unverifiable),
                    tone = XPeachFeedbackTone.DANGER,
                )
            }
            entry.openingHours?.let {
                Text(stringResource(R.string.cis_facilityradar_detail_opening_hours, it), style = MaterialTheme.typography.bodySmall)
            }
            entry.priceLabel?.let {
                Text(stringResource(R.string.cis_facilityradar_detail_price, it), style = MaterialTheme.typography.bodySmall)
            }
            entry.paymentLabel?.let {
                Text(stringResource(R.string.cis_facilityradar_detail_payment, it), style = MaterialTheme.typography.bodySmall)
            }
            entry.instructions?.let {
                Text(stringResource(R.string.cis_facilityradar_detail_instructions, it), style = MaterialTheme.typography.bodySmall)
            }

            if (state.supportsIndoor) {
                OutlinedTextField(
                    value = state.indoorRoom,
                    onValueChange = { onAction(FacilityRadarUiAction.IndoorRoomChanged(it)) },
                    label = { Text(stringResource(R.string.cis_facilityradar_pilot_room)) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                CampusOutlinedButton(
                    label = stringResource(R.string.cis_facilityradar_plan_access),
                    enabled = !state.working && state.indoorRoom.isNotBlank(),
                    onClick = { onAction(FacilityRadarUiAction.PlanIndoor) }
                )
                state.indoorAdvice?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            }
            if (!state.writesEnabled) {
                XPeachFeedbackBanner(
                    message = stringResource(R.string.cis_facilityradar_unconfirmed_place),
                    tone = XPeachFeedbackTone.WARNING,
                )
            }
            if (entry.statuses.isEmpty()) {
                XPeachWell(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = XPeachTheme.elevatedWellColor,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                        ProvenanceBadge(kind = ProvenanceBadgeKind.STALE, compact = true)
                        Text(
                            text = stringResource(R.string.cis_facilityradar_status_unknown_empty),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            } else {
                entry.statuses.forEach { status ->
                    MetricStatusCard(
                        status = status,
                        isStaleSnapshot = state.status == FacilityRadarStatus.STALE || state.status == FacilityRadarStatus.OFFLINE,
                    )
                }
            }

            XPeachSectionHeader(
                title = stringResource(R.string.cis_facilityradar_report_title),
                subtitle = stringResource(R.string.cis_facilityradar_report_subtitle),
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            ) {
                FacilityStatusMetric.entries.forEach { metric ->
                    XPeachFilterPill(
                        label = metric.label,
                        selected = state.reportMetric == metric.wireName,
                        compact = true,
                        onClick = { onAction(FacilityRadarUiAction.ReportMetricSelected(metric.wireName)) },
                    )
                }
            }
            val metric = FacilityStatusMetric.fromWire(state.reportMetric)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            ) {
                FacilityObservationState.entries.filter { it.metric == metric }.forEach { item ->
                    XPeachFilterPill(
                        label = item.label,
                        selected = state.reportState == item.wireName,
                        compact = true,
                        onClick = { onAction(FacilityRadarUiAction.ReportStateSelected(item.wireName)) },
                    )
                }
            }
            val examples = when (metric) {
                FacilityStatusMetric.OPERATION -> listOf("缺纸" to "DEGRADED", "卡纸" to "OUT_OF_SERVICE",
                    "漏水" to "OUT_OF_SERVICE", "损坏" to "OUT_OF_SERVICE", "已修复" to "WORKING")
                FacilityStatusMetric.ACCESS -> listOf("入口封闭" to "CLOSED", "施工绕行" to "RESTRICTED")
                FacilityStatusMetric.OCCUPANCY -> listOf("排队较长" to "CROWDED")
                FacilityStatusMetric.SAFETY -> emptyList()
            }
            if (examples.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    examples.forEach { (text, value) ->
                        XPeachFilterPill(
                            label = text,
                            selected = state.reportNote == text && state.reportState == value,
                            compact = true,
                            onClick = {
                                onAction(FacilityRadarUiAction.ReportStateSelected(value))
                                onAction(FacilityRadarUiAction.ReportNoteChanged(text))
                            }
                        )
                    }
                }
            }
            OutlinedTextField(
                value = state.reportNote,
                onValueChange = { onAction(FacilityRadarUiAction.ReportNoteChanged(it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.cis_facilityradar_report_note_label)) },
                minLines = 2,
            )
            XPeachFeedbackBanner(
                message = stringResource(R.string.cis_facilityradar_report_privacy_warning),
                tone = XPeachFeedbackTone.WARNING,
            )
            state.detail?.correctionTargetReportId?.let { targetId ->
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                ) {
                    Text(
                        text = stringResource(R.string.cis_facilityradar_correction_active, targetId),
                        style = MaterialTheme.typography.bodySmall,
                        color = XPeachTheme.readablePrimary,
                    )
                    CampusTextButton(
                        label = stringResource(R.string.cis_facilityradar_action_clear_correction),
                        onClick = { onAction(FacilityRadarUiAction.CorrectionCleared) },
                    )
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            ) {
                CampusPrimaryButton(
                    label = stringResource(
                        if (state.detail?.correctionTargetReportId == null) R.string.cis_facilityradar_action_submit_report
                        else R.string.cis_facilityradar_action_submit_correction,
                    ),
                    enabled = !state.working && state.writesEnabled,
                    onClick = { onAction(FacilityRadarUiAction.SubmitReportClicked) },
                )
                if (state.detail?.subscriptionId == null) {
                    CampusOutlinedButton(
                        label = stringResource(R.string.cis_facilityradar_action_subscribe),
                        enabled = !state.working && state.writesEnabled && state.subscriptionFresh,
                        onClick = { onAction(FacilityRadarUiAction.SubscribeClicked) },
                    )
                } else {
                    CampusOutlinedButton(
                        label = stringResource(R.string.cis_facilityradar_action_unsubscribe),
                        enabled = !state.working && state.subscriptionFresh,
                        onClick = { onAction(FacilityRadarUiAction.UnsubscribeClicked) },
                    )
                }
                CampusOutlinedButton(
                    label = stringResource(R.string.cis_facilityradar_action_manual_timer),
                    enabled = !state.working,
                    onClick = { onAction(FacilityRadarUiAction.StartTimerClicked) },
                )
            }
            state.detail?.let { detail ->
                Text(
                    text = detail.subscriptionLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                XPeachSectionHeader(title = stringResource(R.string.cis_facilityradar_history_title))
                if (detail.reports.isEmpty()) {
                    Text(
                        text = stringResource(R.string.cis_facilityradar_history_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                detail.reports.take(8).forEach { report ->
                    XPeachWell(
                        modifier = Modifier.fillMaxWidth(),
                        containerColor = XPeachTheme.elevatedWellColor,
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Compact)) {
                            Text(
                                text = report.stateLabel + " · " + report.kindLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = report.timeLabel + " · " + report.reporterLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = report.moderationLabel + (report.correctionLabel?.let { " · $it" } ?: ""),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            report.note?.let {
                                Text(stringResource(R.string.cis_facilityradar_report_note_prefix, it), style = MaterialTheme.typography.bodySmall)
                            }
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                            ) {
                                if (report.canCorrect) {
                                    CampusTextButton(
                                        label = stringResource(R.string.cis_facilityradar_action_correct_report),
                                        onClick = { onAction(FacilityRadarUiAction.CorrectionStarted(report.reportId)) },
                                    )
                                }
                                if (report.canFlag) {
                                    CampusTextButton(
                                        label = stringResource(R.string.cis_facilityradar_action_flag_report),
                                        onClick = { onAction(FacilityRadarUiAction.FlagReportClicked(report.reportId)) },
                                    )
                                }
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
private fun MetricStatusCard(
    status: FacilityMetricStatusUi,
    isStaleSnapshot: Boolean,
) {
    val provenanceKind = if (status.unknown || status.freshnessLabel.contains("陈旧") || isStaleSnapshot) {
        ProvenanceBadgeKind.STALE
    } else {
        ProvenanceBadgeKind.USER_REPORTED
    }
    XPeachWell(
        modifier = Modifier.fillMaxWidth(),
        containerColor = if (status.contested) XPeachTheme.warnContainer else XPeachTheme.elevatedWellColor,
        borderColor = if (status.contested) XPeachTheme.onWarnContainer else MaterialTheme.colorScheme.outlineVariant,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
            ) {
                Text(
                    text = status.metricLabel + "：" + status.stateLabel,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = statusTextColor(status.unknown, status.contested),
                )
                ProvenanceBadge(kind = provenanceKind, compact = true)
            }
            Text(
                text = status.provenanceLabel + " · " + status.freshnessLabel + " · " + status.reportCountLabel + " · " + status.expiryLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            status.divergenceLabel?.let { divergence ->
                Text(
                    text = stringResource(R.string.cis_facilityradar_divergence_prefix, divergence),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = XPeachTheme.onWarnContainer,
                )
                Text(
                    text = stringResource(R.string.cis_facilityradar_divergence_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = XPeachTheme.onWarnContainer,
                )
            }
            status.unknownReasonLabel?.let { reason ->
                Text(
                    text = stringResource(R.string.cis_facilityradar_unknown_reason_prefix, reason),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

internal data class FacilityTimerDialogSlots(
    val onDismissRequest: () -> Unit,
    val title: @Composable () -> Unit,
    val text: @Composable () -> Unit,
    val confirmButton: @Composable () -> Unit,
    val dismissButton: @Composable () -> Unit,
)

/** 计时弹窗宿主：生产默认走 [XPeachAlertDialog]，仅测试可在同窗口内联挂载以避开 Robolectric 原生 Dialog 空闲挂起。 */
internal val LocalFacilityTimerDialogHost = staticCompositionLocalOf<@Composable (FacilityTimerDialogSlots) -> Unit> {
    { slots ->
        XPeachAlertDialog(
            onDismissRequest = slots.onDismissRequest,
            title = slots.title,
            text = slots.text,
            confirmButton = slots.confirmButton,
            dismissButton = slots.dismissButton,
        )
    }
}

@Composable
private fun TimerEditor(draft: FacilityTimerDraft, working: Boolean, onAction: (FacilityRadarUiAction) -> Unit) {
    LocalFacilityTimerDialogHost.current(
        FacilityTimerDialogSlots(
            onDismissRequest = { if (!working) onAction(FacilityRadarUiAction.DismissTimerEditor) },
            title = {
                Text(
                    text = stringResource(
                        if (draft.timerId == null) R.string.cis_facilityradar_timer_create_title
                        else R.string.cis_facilityradar_timer_edit_title,
                    ),
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                    Text(
                        text = draft.facilityName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = stringResource(R.string.cis_facilityradar_timer_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = draft.minutes,
                        onValueChange = { onAction(FacilityRadarUiAction.TimerMinutesChanged(it)) },
                        label = { Text(stringResource(R.string.cis_facilityradar_timer_minutes_label)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("facility-timer-minutes"),
                        supportingText = { Text(stringResource(R.string.cis_facilityradar_timer_minutes_support)) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        enabled = !working,
                        isError = draft.duration == null,
                    )
                }
            },
            confirmButton = {
                CampusTextButton(
                    label = stringResource(R.string.cis_facilityradar_action_save_timer),
                    onClick = { onAction(FacilityRadarUiAction.SaveTimerClicked) },
                    enabled = draft.duration != null && !working,
                )
            },
            dismissButton = {
                CampusTextButton(
                    label = stringResource(R.string.cis_facilityradar_action_back),
                    enabled = !working,
                    onClick = { onAction(FacilityRadarUiAction.DismissTimerEditor) },
                )
            },
        ),
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TimerSection(state: FacilityRadarUiState, onAction: (FacilityRadarUiAction) -> Unit) {
    if (state.timers.isEmpty()) return
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            XPeachSectionHeader(
                title = stringResource(R.string.cis_facilityradar_timer_section_title),
                subtitle = stringResource(R.string.cis_facilityradar_timer_section_subtitle),
            )
            when (state.reminderAvailability) {
                FacilityReminderAvailability.NOTIFICATIONS_DISABLED -> {
                    XPeachFeedbackBanner(
                        message = stringResource(R.string.cis_facilityradar_timer_notifications_disabled),
                        tone = XPeachFeedbackTone.WARNING,
                    )
                    CampusOutlinedButton(
                        label = stringResource(R.string.cis_facilityradar_action_notification_settings),
                        onClick = { onAction(FacilityRadarUiAction.TimerNotificationSettings) },
                    )
                }
                FacilityReminderAvailability.SCHEDULING_FAILED -> {
                    XPeachFeedbackBanner(
                        message = stringResource(R.string.cis_facilityradar_timer_scheduling_failed),
                        tone = XPeachFeedbackTone.WARNING,
                    )
                }
                FacilityReminderAvailability.READY -> Unit
            }
            for (timer in state.timers) {
                XPeachWell(
                    modifier = Modifier.fillMaxWidth(),
                    containerColor = XPeachTheme.elevatedWellColor,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                        Text(
                            text = timer.label,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = timer.dueLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                        ) {
                            CampusTextButton(
                                label = stringResource(R.string.cis_facilityradar_action_timer_edit),
                                enabled = !state.working,
                                onClick = { onAction(FacilityRadarUiAction.EditTimerClicked(timer.timerId)) },
                            )
                            CampusTextButton(
                                label = stringResource(R.string.cis_facilityradar_action_timer_complete),
                                enabled = !state.working,
                                onClick = { onAction(FacilityRadarUiAction.TimerCompleted(timer.timerId)) },
                            )
                            CampusTextButton(
                                label = stringResource(R.string.cis_facilityradar_action_timer_cancel),
                                enabled = !state.working,
                                onClick = { onAction(FacilityRadarUiAction.TimerCancelled(timer.timerId)) },
                            )
                        }
                    }
                }
            }
        }
    }
}
