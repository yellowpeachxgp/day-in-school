package cn.edu.haut.campus.feature.procedures.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachSearchField
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusStateActions
import cn.edu.haut.campus.core.designsystem.components.CampusStateBanner
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.components.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.components.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.components.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.components.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.core.model.Staleness
import cn.edu.haut.campus.core.packages.datapack.DataPackFreshness
import cn.edu.haut.campus.feature.procedures.R
import cn.edu.haut.campus.feature.procedures.state.ProcedureItemUi
import cn.edu.haut.campus.feature.procedures.state.ProceduresStatus
import cn.edu.haut.campus.feature.procedures.state.ProceduresUiAction
import cn.edu.haut.campus.feature.procedures.state.ProceduresUiState
import cn.edu.haut.campus.feature.procedures.state.itinerary
import java.time.format.DateTimeFormatter

/**
 * 办事导航页面：严格遵守 D1 诚实边界（不冒充学校官方办事通道），
 * 接入 N-01 设计系统 Token、ProvenanceBadge、10 态 CampusStateContainer 与 200% 大字号自适应布局。
 */
@Composable
fun ProceduresScreen(
    state: ProceduresUiState,
    onAction: (ProceduresUiAction) -> Unit,
    onBack: () -> Unit,
    stateOverride: CampusViewState? = null
) {
    val resolvedState = stateOverride ?: state.toCampusViewState(onAction = onAction, onBack = onBack)
    val isBannerOverlay = resolvedState is CampusViewState.Partial ||
        resolvedState is CampusViewState.Stale ||
        (resolvedState is CampusViewState.Offline && resolvedState.hasCachedContent)
    val isContentMode = resolvedState is CampusViewState.Content || isBannerOverlay

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
            .semantics { isTraversalGroup = true }
    ) {
        XPeachTopBar(
            title = stringResource(R.string.cis_procedures_title),
            subtitle = stringResource(R.string.cis_procedures_subtitle),
            navigationIcon = {
                XPeachIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cis_procedures_action_back),
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("procedures_back_button")
                )
            }
        )

        if (isContentMode) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .semantics { isTraversalGroup = true }
            ) {
                if (isBannerOverlay) {
                    CampusStateBanner(
                        state = resolvedState,
                        modifier = Modifier
                            .padding(horizontal = SpacingTokens.PageHorizontal)
                            .padding(top = SpacingTokens.Lg)
                            .semantics { traversalIndex = 0f }
                    )
                }
                CampusStateContainer(
                    state = CampusViewState.Content,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .semantics { traversalIndex = 1f }
                ) {
                    ProcedureCatalogContent(
                        state = state,
                        onAction = onAction
                    )
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Xl),
                contentAlignment = Alignment.Center
            ) {
                CampusStateContainer(
                    state = resolvedState,
                    modifier = Modifier.fillMaxWidth()
                ) {}
            }
        }
    }

    state.scheduleDraft?.let { draft -> ProcedureScheduleDialog(draft, onAction) }
    state.feedbackDraft?.let { draft -> ProcedureFeedbackDialog(draft, onAction) }
    if (state.restartConfirmItemId != null) ProcedureRestartDialog(onAction)
    state.linkOpenFailure?.let { failure -> ProcedureLinkFailureDialog(failure, onAction) }
}

@Composable
internal fun ProceduresUiState.toCampusViewState(
    onAction: (ProceduresUiAction) -> Unit,
    onBack: () -> Unit
): CampusViewState = when (status) {
    ProceduresStatus.LOADING -> CampusViewState.Loading(
        title = stringResource(R.string.cis_procedures_state_loading_title),
        description = stringResource(R.string.cis_procedures_state_loading_desc),
        progress = MotionTokens.ReducedMotionStaticLoadingProgress
    )
    ProceduresStatus.ERROR -> CampusViewState.Error(
        title = stringResource(R.string.cis_procedures_state_error_title),
        description = errorMessage ?: stringResource(R.string.cis_procedures_state_error_desc),
        retryable = false,
        secondaryAction = CampusStateActions.back(onClick = onBack)
    )
    ProceduresStatus.UNSUPPORTED -> CampusViewState.Unsupported(
        title = stringResource(R.string.cis_procedures_state_unsupported_title),
        description = errorMessage ?: stringResource(R.string.cis_procedures_state_unsupported_desc),
        capabilityState = CapabilityState.UNSUPPORTED,
        secondaryAction = CampusStateActions.back(onClick = onBack)
    )
    ProceduresStatus.READY -> {
        val reviewDueItem = items.firstOrNull { it.freshness == DataPackFreshness.REVIEW_DUE }
        when {
            totalCount == 0 && items.isEmpty() && history.isEmpty() -> CampusViewState.Empty(
                title = stringResource(R.string.cis_procedures_state_empty_catalog_title),
                description = stringResource(R.string.cis_procedures_state_empty_catalog_desc),
                secondaryAction = CampusStateActions.back(onClick = onBack)
            )
            reviewDueItem != null -> CampusViewState.Stale(
                title = stringResource(R.string.cis_procedures_state_stale_title),
                description = stringResource(R.string.cis_procedures_state_stale_desc),
                lastUpdatedText = stringResource(
                    R.string.cis_procedures_state_stale_date_format,
                    reviewDueItem.verifiedAt,
                    reviewDueItem.reviewBy
                ),
                primaryAction = CampusStateActions.refresh(onClick = { onAction(ProceduresUiAction.RefreshFreshness) })
            )
            else -> CampusViewState.Content
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProcedureCatalogContent(
    state: ProceduresUiState,
    onAction: (ProceduresUiAction) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("procedures_catalog_list"),
        contentPadding = PaddingValues(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Lg),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
    ) {
        state.notice?.let { notice ->
            item(key = "notice") {
                ProcedureNoticeBanner(
                    message = notice,
                    actionLabel = stringResource(R.string.cis_procedures_action_got_it),
                    onAction = { onAction(ProceduresUiAction.DismissNotice) }
                )
            }
        }
        if (state.outdatedProgressCount > 0) {
            item(key = "outdated-progress") {
                ProcedureWarningWell(
                    title = stringResource(R.string.cis_procedures_outdated_title, state.outdatedProgressCount),
                    body = stringResource(R.string.cis_procedures_outdated_desc),
                    danger = true
                )
            }
        }
        state.history.forEachIndexed { index, text ->
            item(key = "history:$index") {
                XPeachWell(modifier = Modifier.fillMaxWidth(), containerColor = XPeachTheme.elevatedWellColor) {
                    Text(text, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        if (state.totalCount == 0 && state.history.isNotEmpty()) return@LazyColumn
        item(key = "search") {
            XPeachSearchField(
                value = state.query,
                onValueChange = { onAction(ProceduresUiAction.QueryChanged(it)) },
                placeholder = stringResource(R.string.cis_procedures_search_placeholder),
                onSearch = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                },
                modifier = Modifier.testTag("procedures_search_field")
            )
        }
        item(key = "filters") {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                XPeachFilterPill(
                    label = stringResource(R.string.cis_procedures_filter_tracked_only),
                    selected = state.trackedOnly,
                    onClick = { onAction(ProceduresUiAction.TrackedOnlyToggled) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                )
                XPeachFilterPill(
                    label = stringResource(R.string.cis_procedures_filter_branch_only),
                    selected = state.branchOnly,
                    onClick = { onAction(ProceduresUiAction.BranchOnlyToggled) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                )
                Text(
                    text = stringResource(R.string.cis_procedures_count_format, state.items.size, state.totalCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
            }
        }
        val visits = state.itinerary()
        if (visits.isNotEmpty()) {
            item(key = "itinerary") {
                XPeachWell(modifier = Modifier.fillMaxWidth(), containerColor = XPeachTheme.elevatedWellColor) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                        Text(stringResource(R.string.cis_procedures_itinerary), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.cis_procedures_itinerary_hint), style = MaterialTheme.typography.bodySmall)
                        visits.forEach { visit ->
                            val formatted = DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm")
                                .withZone(visit.item.zone).format(visit.at)
                            Text(listOf(formatted, visit.item.title, visit.step.title).joinToString(" · "))
                            val target = visit.step.mapTarget
                            if (target?.destinationRef != null) {
                                CampusTextButton(
                                    label = target.mapActionLabel() + " · " + target.label,
                                    onClick = { onAction(ProceduresUiAction.OpenMap(target.placeRef)) }
                                )
                            } else {
                                Text(stringResource(R.string.cis_procedures_time_only), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }
        }
        if (state.items.isEmpty() && state.history.isEmpty()) {
            item(key = "empty") {
                val hasActiveFilters = state.query.isNotBlank() || state.trackedOnly || state.branchOnly
                CampusStateView(
                    state = CampusViewState.Empty(
                        title = stringResource(R.string.cis_procedures_state_empty_filter_title),
                        description = stringResource(R.string.cis_procedures_state_empty_filter_desc),
                        primaryAction = if (hasActiveFilters) {
                            CampusStateAction(
                                label = stringResource(R.string.cis_procedures_filter_clear),
                                onClick = {
                                    if (state.query.isNotBlank()) onAction(ProceduresUiAction.QueryChanged(""))
                                    if (state.trackedOnly) onAction(ProceduresUiAction.TrackedOnlyToggled)
                                    if (state.branchOnly) onAction(ProceduresUiAction.BranchOnlyToggled)
                                }
                            )
                        } else {
                            null
                        }
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        } else {
            items(state.items, key = { it.id }) { procedure ->
                ProcedureCard(
                    item = procedure,
                    expanded = state.selectedItemId == procedure.id,
                    busy = state.busyItemId == procedure.id,
                    onAction = onAction
                )
            }
        }
        item(key = "bottom-safe-spacer") {
            Spacer(
                modifier = Modifier
                    .navigationBarsPadding()
                    .imePadding()
                    .height(SpacingTokens.Xl)
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProcedureCard(
    item: ProcedureItemUi,
    expanded: Boolean,
    busy: Boolean,
    onAction: (ProceduresUiAction) -> Unit
) {
    val toggleLabel = stringResource(
        if (expanded) R.string.cis_procedures_action_collapse else R.string.cis_procedures_action_expand
    )
    val toggleA11y = stringResource(R.string.cis_procedures_card_toggle_a11y, item.title, toggleLabel)

    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("procedure_card_${item.id}")
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                    .clip(RoundedCornerShape(RadiusTokens.Control))
                    .semantics { contentDescription = toggleA11y }
                    .clickable(role = Role.Button) { onAction(ProceduresUiAction.SelectItem(item.id)) }
                    .padding(vertical = SpacingTokens.Xs),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = item.progressLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (item.definitionChanged) {
                        XPeachTheme.onDangerContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                ProvenanceBadge(
                    verificationLevel = item.verificationLevel,
                    staleness = Staleness.FRESH,
                    compact = true,
                    detailHint = stringResource(R.string.cis_procedures_verified_date_short, item.verifiedAt),
                    modifier = Modifier.testTag("procedure_provenance_badge_${item.id}")
                )
                if (item.freshness == DataPackFreshness.REVIEW_DUE) {
                    ProvenanceBadge(
                        kind = ProvenanceBadgeKind.STALE,
                        compact = true,
                        detailHint = stringResource(R.string.cis_procedures_review_by_short, item.reviewBy),
                        modifier = Modifier.testTag("procedure_stale_badge_${item.id}")
                    )
                }
                if (item.hasConditionalBranch) {
                    XPeachStatusBadge(
                        text = stringResource(R.string.cis_procedures_badge_conditional_branch),
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            Text(
                text = stringResource(R.string.cis_procedures_verified_and_review_format, item.verifiedAt, item.reviewBy),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.testTag("procedure_verified_date_${item.id}")
            )

            item.summary?.let { summary ->
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            if (item.tracked) {
                Text(
                    text = stringResource(
                        if (item.pathComplete) R.string.cis_procedures_path_complete else R.string.cis_procedures_path_awaiting
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = XPeachTheme.readablePrimary
                )
            }

            ProceduresAdaptiveActions { actionMod ->
                if (!item.tracked) {
                    CampusPrimaryButton(
                        label = stringResource(
                            if (busy) R.string.cis_procedures_action_processing else R.string.cis_procedures_action_start
                        ),
                        enabled = !busy,
                        leadingIcon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        onClick = { onAction(ProceduresUiAction.Start(item.id)) },
                        modifier = actionMod.testTag("procedure_start_button_${item.id}")
                    )
                }
                item.itemMapTarget?.let { target ->
                    CampusOutlinedButton(
                        label = target.mapActionLabel(),
                        enabled = target.destinationRef != null,
                        leadingIcon = Icons.Rounded.Map,
                        onClick = { onAction(ProceduresUiAction.OpenMap(target.placeRef)) },
                        modifier = actionMod.testTag("procedure_map_button_${item.id}")
                    )
                }
                CampusTextButton(
                    label = toggleLabel,
                    leadingIcon = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    onClick = { onAction(ProceduresUiAction.SelectItem(item.id)) },
                    modifier = actionMod.testTag("procedure_toggle_button_${item.id}")
                )
            }

            if (expanded) {
                XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)
                ProcedureDetail(item = item, busy = busy, onAction = onAction)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ProceduresAdaptiveActions(
    modifier: Modifier = Modifier,
    content: @Composable (buttonModifier: Modifier) -> Unit
) {
    val stackVertically = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    if (stackVertically) {
        Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            content(Modifier.fillMaxWidth())
        }
    } else {
        FlowRow(
            modifier = modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            content(Modifier)
        }
    }
}
