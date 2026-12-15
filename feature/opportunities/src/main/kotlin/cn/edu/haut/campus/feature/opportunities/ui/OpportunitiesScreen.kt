package cn.edu.haut.campus.feature.opportunities.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.EventAvailable
import androidx.compose.material.icons.rounded.EventBusy
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material3.Icon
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
import cn.edu.haut.campus.core.designsystem.tokens.AlphaTokens
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.guide.OpportunityApplicationStatus
import cn.edu.haut.campus.feature.opportunities.state.OpportunityEditor
import cn.edu.haut.campus.feature.opportunities.state.EditorMode
import cn.edu.haut.campus.core.guide.EligibilityState
import cn.edu.haut.campus.core.guide.RequirementFactSource
import cn.edu.haut.campus.core.model.Staleness
import cn.edu.haut.campus.core.packages.datapack.DataPackFreshness
import cn.edu.haut.campus.core.packages.datapack.OpportunityCategory
import cn.edu.haut.campus.feature.opportunities.R
import cn.edu.haut.campus.feature.opportunities.state.OpportunitiesStatus
import cn.edu.haut.campus.feature.opportunities.state.OpportunitiesUiAction
import cn.edu.haut.campus.feature.opportunities.state.OpportunitiesUiState
import cn.edu.haut.campus.feature.opportunities.state.OpportunityItemUi
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter

/**
 * 机会中心页面：以 ProvenanceBadge(DERIVED/ESTIMATED/UNVERIFIED/STALE) 诚实标注本地资格核对依据，
 * 接入 N-01 设计系统 Token、10 态 CampusStateContainer 与 200% 大字号双按钮自适应堆叠布局。
 */
@Composable
fun OpportunitiesScreen(
    state: OpportunitiesUiState,
    onAction: (OpportunitiesUiAction) -> Unit,
    onBack: () -> Unit,
    stateOverride: CampusViewState? = null
) {
    val resolvedState = stateOverride ?: state.toCampusViewState(onBack = onBack)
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
            title = stringResource(R.string.cis_opportunities_title),
            subtitle = stringResource(R.string.cis_opportunities_subtitle),
            navigationIcon = {
                XPeachIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.cis_opportunities_action_back),
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("opportunities_back_button")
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
                    OpportunityCatalogContent(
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

    state.editor?.let { OpportunityEditorDialog(it, state.busyItemId != null, onAction) }
    state.linkFeedback?.let { LinkFeedbackDialog(it, onAction) }
    state.overrideDraft?.let { draft ->
        ManualOverrideDialog(draft = draft, onAction = onAction)
    }
}

@Composable
internal fun OpportunitiesUiState.toCampusViewState(
    onBack: () -> Unit
): CampusViewState = when (status) {
    OpportunitiesStatus.LOADING -> CampusViewState.Loading(
        title = stringResource(R.string.cis_opportunities_state_loading_title),
        description = stringResource(R.string.cis_opportunities_state_loading_desc),
        progress = MotionTokens.ReducedMotionStaticLoadingProgress
    )
    OpportunitiesStatus.ERROR -> CampusViewState.Error(
        title = stringResource(R.string.cis_opportunities_state_error_title),
        description = errorMessage ?: stringResource(R.string.cis_opportunities_state_error_desc),
        retryable = false,
        secondaryAction = CampusStateActions.back(onClick = onBack)
    )
    OpportunitiesStatus.READY -> {
        val reviewDueItem = items.firstOrNull { it.freshness == DataPackFreshness.REVIEW_DUE }
        when {
            totalCount == 0 && items.isEmpty() && history.isEmpty() -> CampusViewState.Empty(
                title = stringResource(R.string.cis_opportunities_state_empty_catalog_title),
                description = stringResource(R.string.cis_opportunities_state_empty_catalog_desc),
                secondaryAction = CampusStateActions.back(onClick = onBack)
            )
            reviewDueItem != null -> CampusViewState.Stale(
                title = stringResource(R.string.cis_opportunities_state_stale_title),
                description = stringResource(R.string.cis_opportunities_state_stale_desc),
                lastUpdatedText = reviewDueItem.verifiedAt ?: reviewDueItem.sources.firstOrNull()?.retrievedAt
            )
            else -> CampusViewState.Content
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OpportunityCatalogContent(
    state: OpportunitiesUiState,
    onAction: (OpportunitiesUiAction) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("opportunities_catalog_list"),
        contentPadding = PaddingValues(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Lg),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
    ) {
        state.notice?.let { notice ->
            item(key = "notice") {
                OpportunitiesNoticeBanner(
                    message = notice,
                    actionLabel = stringResource(R.string.cis_opportunities_action_got_it),
                    onAction = { onAction(OpportunitiesUiAction.DismissNotice) }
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
                onValueChange = { onAction(OpportunitiesUiAction.QueryChanged(it)) },
                placeholder = stringResource(R.string.cis_opportunities_search_placeholder),
                onSearch = {
                    focusManager.clearFocus()
                    keyboardController?.hide()
                },
                modifier = Modifier.testTag("opportunities_search_field")
            )
        }
        item(key = "category-filters") {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                XPeachFilterPill(
                    label = stringResource(R.string.cis_opportunities_filter_all),
                    selected = state.categoryFilter == null,
                    onClick = { onAction(OpportunitiesUiAction.CategoryFilterChanged(null)) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                )
                OpportunityCategory.entries.forEach { category ->
                    XPeachFilterPill(
                        label = categoryLabel(category),
                        selected = state.categoryFilter == category,
                        onClick = { onAction(OpportunitiesUiAction.CategoryFilterChanged(category)) },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    )
                }
            }
        }
        item(key = "audience") {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                Text(stringResource(R.string.cis_opportunities_audience), style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                    stringResource(R.string.cis_opportunities_audience_terms).split("、").forEach { phrase ->
                        XPeachFilterPill(
                            label = phrase,
                            selected = state.audience == phrase,
                            onClick = {
                                onAction(OpportunitiesUiAction.AudienceChanged(phrase.takeUnless { it == state.audience }))
                            },
                            modifier = Modifier.minimumInteractiveComponentSize()
                        )
                    }
                }
            }
        }
        item(key = "tracked-filter") {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                XPeachFilterPill(
                    label = stringResource(R.string.cis_opportunities_filter_tracked_only),
                    selected = state.trackedOnly,
                    onClick = { onAction(OpportunitiesUiAction.TrackedOnlyToggled) },
                    modifier = Modifier.minimumInteractiveComponentSize()
                )
                Text(
                    text = stringResource(R.string.cis_opportunities_count_format, state.items.size, state.totalCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
            }
        }
        if (state.items.isEmpty() && state.history.isEmpty()) {
            item(key = "empty") {
                val hasActiveFilters = state.query.isNotBlank() || state.categoryFilter != null || state.trackedOnly || state.audience != null
                CampusStateView(
                    state = CampusViewState.Empty(
                        title = stringResource(R.string.cis_opportunities_state_empty_filter_title),
                        description = stringResource(R.string.cis_opportunities_state_empty_filter_desc),
                        primaryAction = if (hasActiveFilters) {
                            CampusStateAction(
                                label = stringResource(R.string.cis_opportunities_filter_clear),
                                onClick = {
                                    if (state.query.isNotBlank()) onAction(OpportunitiesUiAction.QueryChanged(""))
                                    if (state.audience != null) onAction(OpportunitiesUiAction.AudienceChanged(null))
                                    if (state.categoryFilter != null) onAction(OpportunitiesUiAction.CategoryFilterChanged(null))
                                    if (state.trackedOnly) onAction(OpportunitiesUiAction.TrackedOnlyToggled)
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
            items(state.items, key = { it.id }) { item ->
                OpportunityCard(
                    item = item,
                    expanded = state.selectedItemId == item.id,
                    busy = state.busyItemId == item.id,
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
private fun OpportunityCard(
    item: OpportunityItemUi,
    expanded: Boolean,
    busy: Boolean,
    onAction: (OpportunitiesUiAction) -> Unit
) {
    val toggleLabel = stringResource(
        if (expanded) R.string.cis_opportunities_action_collapse else R.string.cis_opportunities_action_expand
    )
    val toggleA11y = stringResource(R.string.cis_opportunities_card_toggle_a11y, item.title, toggleLabel)
    val matchBadgeKind = item.eligibilityProvenanceKind()
    val matchBasisHint = stringResource(
        if (matchBadgeKind == ProvenanceBadgeKind.DERIVED) {
            R.string.cis_opportunities_eligibility_basis_derived
        } else {
            R.string.cis_opportunities_eligibility_basis_estimated
        }
    )

    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("opportunity_card_${item.id}")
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
                    .clickable(role = Role.Button) { onAction(OpportunitiesUiAction.SelectItem(item.id)) }
                    .padding(vertical = SpacingTokens.Xs),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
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
                val metaSubtitle = categoryLabel(item.category) + (item.organizer?.let { " · $it" } ?: "")
                Text(
                    text = metaSubtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                EligibilityBadge(
                    state = item.effectiveEligibility,
                    overridden = item.manuallyOverridden
                )
                ProvenanceBadge(
                    kind = matchBadgeKind,
                    compact = true,
                    detailHint = matchBasisHint,
                    modifier = Modifier.testTag("opportunity_eligibility_provenance_${item.id}")
                )
                ProvenanceBadge(
                    verificationLevel = item.verificationLevel,
                    staleness = Staleness.FRESH,
                    compact = true,
                    modifier = Modifier.testTag("opportunity_source_provenance_${item.id}")
                )
                if (item.freshness == DataPackFreshness.REVIEW_DUE) {
                    ProvenanceBadge(
                        kind = ProvenanceBadgeKind.STALE,
                        compact = true
                    )
                }
            }

            item.summary?.let { summary ->
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            OpportunityDeadlineWell(item = item)

            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                XPeachStatusBadge(
                    text = if (item.tracked) {
                        applicationStatusLabel(item.applicationStatus)
                    } else {
                        stringResource(R.string.cis_opportunities_status_untracked)
                    },
                    containerColor = if (item.tracked) {
                        MaterialTheme.colorScheme.secondaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    },
                    contentColor = if (item.tracked) {
                        MaterialTheme.colorScheme.onSecondaryContainer
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
                Text(
                    text = stringResource(
                        R.string.cis_opportunities_materials_count_format,
                        item.completedRequiredMaterialCount,
                        item.requiredMaterialCount
                    ),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.CenterVertically)
                )
            }

            OpportunitiesAdaptiveActions { actionMod ->
                if (item.definitionChanged) {
                    CampusOutlinedButton(
                        label = stringResource(R.string.cis_opportunities_reconfirm),
                        onClick = { onAction(OpportunitiesUiAction.Edit(OpportunityEditor(item, EditorMode.RECONFIRM))) },
                        modifier = actionMod,
                        enabled = !busy
                    )
                    Text(stringResource(R.string.cis_opportunities_review_changed))
                } else if (!item.tracked) {
                    CampusPrimaryButton(
                        label = stringResource(
                            if (busy) R.string.cis_opportunities_action_processing else R.string.cis_opportunities_action_track
                        ),
                        enabled = !busy,
                        leadingIcon = Icons.Rounded.BookmarkAdd,
                        onClick = { onAction(OpportunitiesUiAction.Track(item.id)) },
                        modifier = actionMod.testTag("opportunity_track_button_${item.id}")
                    )
                }
                CampusTextButton(
                    label = toggleLabel,
                    leadingIcon = if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    onClick = { onAction(OpportunitiesUiAction.SelectItem(item.id)) },
                    modifier = actionMod.testTag("opportunity_toggle_button_${item.id}")
                )
            }

            if (expanded) {
                XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)
                OpportunityDetail(item = item, busy = busy, onAction = onAction)
            }
        }
    }
}

@Composable
private fun OpportunityDeadlineWell(item: OpportunityItemUi) {
    val containerColor = when {
        item.deadlinePassed -> XPeachTheme.dangerContainer
        item.deadlineAt != null -> XPeachTheme.warnContainer
        else -> XPeachTheme.elevatedWellColor
    }
    val contentColor = when {
        item.deadlinePassed -> XPeachTheme.onDangerContainer
        item.deadlineAt != null -> XPeachTheme.onWarnContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val icon = when {
        item.deadlinePassed -> Icons.Rounded.EventBusy
        item.tracked && item.deadlineAt != null -> Icons.Rounded.EventAvailable
        else -> Icons.Rounded.Schedule
    }
    val reminderHint = when {
        item.definitionChanged || item.applicationStatus in setOf(
            OpportunityApplicationStatus.WITHDRAWN, OpportunityApplicationStatus.REJECTED, OpportunityApplicationStatus.ARCHIVED
        ) -> stringResource(R.string.cis_opportunities_paused)
        item.tracked && item.deadlineAt != null -> stringResource(R.string.cis_opportunities_deadline_synced_hint)
        item.tracked -> stringResource(R.string.cis_opportunities_deadline_tracked_no_time_hint)
        item.deadlineAt != null -> stringResource(R.string.cis_opportunities_deadline_untracked_hint)
        else -> null
    }

    XPeachWell(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("opportunity_deadline_well_${item.id}"),
        containerColor = containerColor,
        borderColor = contentColor.copy(alpha = AlphaTokens.ContainerSoft)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(SizeTokens.IconLg)
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
            ) {
                Text(
                    text = deadlineText(item),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = contentColor
                )
                if (reminderHint != null) {
                    Text(
                        text = reminderHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = contentColor
                    )
                }
            }
        }
    }
}

@Composable
private fun EligibilityBadge(state: EligibilityState, overridden: Boolean) {
    val baseLabel = eligibilityLabel(state)
    val label = if (overridden) {
        baseLabel + stringResource(R.string.cis_opportunities_eligibility_override_suffix)
    } else {
        baseLabel
    }
    val (container, content) = when (state) {
        EligibilityState.ELIGIBLE -> XPeachTheme.successContainer to XPeachTheme.onSuccessContainer
        EligibilityState.NOT_ELIGIBLE -> XPeachTheme.dangerContainer to XPeachTheme.onDangerContainer
        EligibilityState.NEEDS_VERIFICATION -> XPeachTheme.warnContainer to XPeachTheme.onWarnContainer
    }
    XPeachStatusBadge(
        text = label,
        containerColor = container,
        contentColor = content
    )
}

@Composable
private fun OpportunitiesNoticeBanner(
    message: String,
    actionLabel: String,
    onAction: () -> Unit
) {
    XPeachWell(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.primaryContainer,
        borderColor = XPeachTheme.readablePrimary.copy(alpha = AlphaTokens.ContainerSoft)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Info,
                    contentDescription = null,
                    tint = XPeachTheme.readablePrimary,
                    modifier = Modifier.size(SizeTokens.IconLg)
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f)
                )
            }
            OpportunitiesAdaptiveActions { actionMod ->
                CampusTextButton(
                    label = actionLabel,
                    onClick = onAction,
                    modifier = actionMod
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OpportunitiesAdaptiveActions(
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

internal fun OpportunityItemUi.eligibilityProvenanceKind(): ProvenanceBadgeKind =
    if (
        requirements.isNotEmpty() &&
        missingRequirementIds.isEmpty() &&
        !manuallyOverridden &&
        requirements.all { it.factSource == RequirementFactSource.COMPUTED }
    ) {
        ProvenanceBadgeKind.DERIVED
    } else {
        ProvenanceBadgeKind.ESTIMATED
    }

@Composable
private fun deadlineText(item: OpportunityItemUi): String {
    val raw = item.deadlineAt ?: return stringResource(R.string.cis_opportunities_deadline_missing)
    val formatted = runCatching {
        OffsetDateTime.parse(raw).format(DEADLINE_DISPLAY)
    }.getOrDefault(raw)
    return stringResource(
        if (item.deadlinePassed) R.string.cis_opportunities_deadline_passed_format
        else R.string.cis_opportunities_deadline_upcoming_format,
        formatted
    )
}

private val DEADLINE_DISPLAY: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm XXX")
