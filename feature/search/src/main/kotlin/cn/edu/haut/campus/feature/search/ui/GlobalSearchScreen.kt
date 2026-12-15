package cn.edu.haut.campus.feature.search.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackBanner
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackTone
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachSearchField
import cn.edu.haut.campus.core.designsystem.XPeachSectionHeader
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateActions
import cn.edu.haut.campus.core.designsystem.components.CampusStateBanner
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.LocalReducedMotion
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.feature.search.R
import cn.edu.haut.campus.feature.search.state.GlobalSearchHitUi
import cn.edu.haut.campus.feature.search.state.GlobalSearchStatus
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiAction
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiState
import cn.edu.haut.campus.feature.search.state.SearchTimeFilter
import cn.edu.haut.campus.feature.search.state.SearchTypeFilter

/** 全局搜索与实体变更历史入口页：全面接入 N-01 设计 Token、10 态统一视图、深浅与 200% 字号适配。 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalSearchScreen(
    state: GlobalSearchUiState,
    onAction: (GlobalSearchUiAction) -> Unit,
) {
    GlobalSearchScreen(state, onAction, courseSpaceAvailable = false, listState = rememberLazyListState())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun GlobalSearchScreen(
    state: GlobalSearchUiState,
    onAction: (GlobalSearchUiAction) -> Unit,
    courseSpaceAvailable: Boolean,
    listState: LazyListState,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
            .semantics { isTraversalGroup = true },
    ) {
        XPeachTopBar(
            title = stringResource(R.string.search_title),
            subtitle = stringResource(R.string.search_subtitle),
            badgeText = stringResource(R.string.search_badge_local_first),
            navigationIcon = {
                XPeachIconButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.search_back_cd),
                    onClick = { onAction(GlobalSearchUiAction.BackClicked) },
                    modifier = Modifier
                        .sizeIn(
                            minWidth = TouchTargetTokens.MinInteractive,
                            minHeight = TouchTargetTokens.MinInteractive,
                        )
                        .testTag("search-back-button"),
                )
            },
            actions = {
                if (state.canBrowseDeleted) {
                    XPeachIconButton(
                        icon = Icons.Rounded.History,
                        contentDescription = stringResource(R.string.search_deleted_history_cd),
                        onClick = { onAction(GlobalSearchUiAction.ShowDeletedHistory) },
                        modifier = Modifier
                            .sizeIn(
                                minWidth = TouchTargetTokens.MinInteractive,
                                minHeight = TouchTargetTokens.MinInteractive,
                            )
                            .testTag("search-deleted-history-button"),
                    )
                }
            },
        )
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .navigationBarsPadding()
                .imePadding(),
            contentPadding = PaddingValues(
                horizontal = SpacingTokens.PageHorizontal,
                vertical = SpacingTokens.SectionGap,
            ),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap),
        ) {
            item(key = "query") {
                XPeachSearchField(
                    value = state.query,
                    onValueChange = { onAction(GlobalSearchUiAction.QueryChanged(it)) },
                    placeholder = stringResource(R.string.search_query_placeholder),
                    onSearch = { onAction(GlobalSearchUiAction.SearchSubmitted) },
                    modifier = Modifier.fillMaxWidth().testTag("search-query-input"),
                )
            }
            item(key = "filters") { FilterSection(state = state, onAction = onAction) }
            val notice = state.notice
            if (state.status != GlobalSearchStatus.STALE &&
                state.status != GlobalSearchStatus.OFFLINE &&
                notice != null
            ) {
                item(key = "notice") {
                    XPeachFeedbackBanner(message = notice, tone = XPeachFeedbackTone.INFO)
                }
            }
            when {
                state.status == GlobalSearchStatus.LOADING && state.results.isEmpty() -> item(key = "state-loading") {
                    LoadingBlock()
                }
                state.status == GlobalSearchStatus.EMPTY -> item(key = "state-empty") {
                    EmptyBlock(query = state.query)
                }
                state.status == GlobalSearchStatus.ERROR_RETRYABLE -> item(key = "state-error-retryable") {
                    CampusStateView(
                        state = CampusViewState.Error(
                            title = stringResource(R.string.search_error_retryable_title),
                            description = state.errorMessage
                                ?: stringResource(R.string.search_error_retryable_desc_default),
                            retryable = true,
                            primaryAction = CampusStateActions.retry(
                                onClick = { onAction(GlobalSearchUiAction.RetryClicked) },
                            ),
                        ),
                    )
                }
                state.status == GlobalSearchStatus.ERROR_TERMINAL -> item(key = "state-error-terminal") {
                    CampusStateView(
                        state = CampusViewState.Error(
                            title = stringResource(R.string.search_error_terminal_title),
                            description = state.errorMessage
                                ?: stringResource(R.string.search_error_terminal_desc_default),
                            retryable = false,
                        ),
                    )
                }
                state.status == GlobalSearchStatus.NEEDS_LOGIN -> item(key = "state-needs-login") {
                    CampusStateView(
                        state = CampusViewState.NeedsLogin(
                            title = stringResource(R.string.search_needs_login_title),
                            description = state.errorMessage
                                ?: stringResource(R.string.search_needs_login_desc_default),
                        ),
                    )
                }
                state.status == GlobalSearchStatus.NEEDS_PERMISSION -> item(key = "state-needs-permission") {
                    CampusStateView(
                        state = CampusViewState.NeedsPermission(
                            title = stringResource(R.string.search_needs_permission_title),
                            description = state.errorMessage
                                ?: stringResource(R.string.search_needs_permission_desc_default),
                            permissionSummary = stringResource(R.string.search_needs_permission_summary),
                        ),
                    )
                }
                state.status == GlobalSearchStatus.UNSUPPORTED -> item(key = "state-unsupported") {
                    CampusStateView(
                        state = CampusViewState.Unsupported(
                            title = stringResource(R.string.search_unsupported_title),
                            description = state.errorMessage
                                ?: stringResource(R.string.search_unsupported_desc_default),
                            capabilityState = CapabilityState.UNSUPPORTED,
                        ),
                    )
                }
                else -> resultsSection(state, onAction, courseSpaceAvailable)
            }
            item(key = "privacy-footer") {
                Text(
                    text = stringResource(R.string.search_footer_privacy_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = SpacingTokens.Xl),
                )
            }
        }
    }

    val history = state.history
    val deletedHistory = state.deletedHistory
    if (history != null) {
        ModalBottomSheet(
            onDismissRequest = { onAction(GlobalSearchUiAction.HistoryDismissed) },
            containerColor = XPeachTheme.dialogSurfaceColor,
        ) {
            EntityHistoryDrawerContent(drawer = history, onAction = onAction)
        }
    } else if (deletedHistory != null) {
        ModalBottomSheet(
            onDismissRequest = { onAction(GlobalSearchUiAction.DismissDeletedHistory) },
            containerColor = XPeachTheme.dialogSurfaceColor,
        ) {
            DeletedSearchHistoryContent(history = deletedHistory, onAction = onAction)
        }
    }

    val pendingRevert = state.history?.pendingRevert
    if (pendingRevert != null) {
        RevertConfirmationDialog(pendingRevert = pendingRevert, onAction = onAction)
    }
}

@Composable
private fun FilterSection(
    state: GlobalSearchUiState,
    onAction: (GlobalSearchUiAction) -> Unit,
) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)) {
            XPeachSectionHeader(
                title = stringResource(R.string.search_filter_title),
                subtitle = stringResource(R.string.search_filter_subtitle),
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
            ) {
                SearchTypeFilter.entries.forEach { filter ->
                    XPeachFilterPill(
                        label = filter.label,
                        selected = state.typeFilter == filter,
                        onClick = { onAction(GlobalSearchUiAction.TypeFilterSelected(filter)) },
                        modifier = Modifier.testTag("search-type-" + filter.name),
                        compact = false,
                    )
                }
            }
            OutlinedTextField(
                value = state.termInput,
                onValueChange = { onAction(GlobalSearchUiAction.TermInputChanged(it)) },
                label = { Text(stringResource(R.string.search_filter_term_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("search-term-input"),
            )
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
            ) {
                SearchTimeFilter.entries.forEach { filter ->
                    XPeachFilterPill(
                        label = filter.label,
                        selected = state.timeFilter == filter,
                        onClick = { onAction(GlobalSearchUiAction.TimeFilterSelected(filter)) },
                        compact = false,
                    )
                }
            }
            Text(
                text = stringResource(R.string.search_filter_time_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun LazyListScope.resultsSection(
    state: GlobalSearchUiState,
    onAction: (GlobalSearchUiAction) -> Unit,
    courseSpaceAvailable: Boolean,
) {
    when (state.status) {
        GlobalSearchStatus.PARTIAL -> item(key = "state-banner-partial") {
            CampusStateBanner(
                state = CampusViewState.Partial(
                    title = stringResource(R.string.search_partial_title),
                    description = state.errorMessage ?: stringResource(R.string.search_partial_desc_default),
                    provenanceKind = ProvenanceBadgeKind.DERIVED,
                ),
            )
        }
        GlobalSearchStatus.STALE -> item(key = "state-banner-stale") {
            CampusStateBanner(
                state = CampusViewState.Stale(
                    title = stringResource(R.string.search_stale_title),
                    description = state.notice ?: stringResource(R.string.search_stale_desc_default),
                ),
            )
        }
        GlobalSearchStatus.OFFLINE -> item(key = "state-banner-offline") {
            val offlineState = CampusViewState.Offline(
                title = stringResource(R.string.search_offline_title),
                description = state.notice ?: stringResource(R.string.search_offline_desc_default),
                hasCachedContent = state.results.isNotEmpty(),
            )
            if (state.results.isNotEmpty()) {
                CampusStateBanner(state = offlineState)
            } else {
                CampusStateView(state = offlineState)
            }
        }
        else -> Unit
    }

    if (state.results.isEmpty()) {
        if (state.status != GlobalSearchStatus.OFFLINE) {
            item(key = "results-empty") {
                if (state.searching) LoadingBlock() else EmptyBlock(query = state.query)
            }
        }
        return
    }

    item(key = "result-count") {
        ResultCountHeader(
            shownCount = state.results.size,
            totalCount = state.totalCount,
            searching = state.searching,
        )
    }

    items(state.results, key = { it.key }) { hit ->
        val label = if (courseSpaceAvailable && hit.ref.type == EntityType.COURSE) "打开课程空间" else hit.destination.label
        SearchHitCard(hit = hit, onAction = onAction, locateLabel = label)
    }

    if (state.nextOffset != null) {
        item(key = "load-more") {
            CampusOutlinedButton(
                label = if (state.loadingMore) {
                    stringResource(R.string.search_loading_more)
                } else {
                    stringResource(R.string.search_load_more)
                },
                onClick = { onAction(GlobalSearchUiAction.LoadMoreClicked) },
                enabled = !state.loadingMore,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search-load-more-button"),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ResultCountHeader(
    shownCount: Int,
    totalCount: Int,
    searching: Boolean,
) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
    ) {
        Text(
            text = stringResource(R.string.search_result_count, shownCount, totalCount),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .align(Alignment.CenterVertically)
                .semantics { heading() },
        )
        if (searching) {
            val reducedMotion = LocalReducedMotion.current
            Row(
                modifier = Modifier.align(Alignment.CenterVertically),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            ) {
                if (reducedMotion) {
                    CircularProgressIndicator(
                        progress = { MotionTokens.ReducedMotionStaticLoadingProgress },
                        modifier = Modifier
                            .size(SizeTokens.IconSm)
                            .testTag("search-inline-loading-reduced-motion"),
                        strokeWidth = BorderTokens.Medium,
                        color = XPeachTheme.readablePrimary,
                    )
                } else {
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(SizeTokens.IconSm)
                            .testTag("search-inline-loading-indeterminate"),
                        strokeWidth = BorderTokens.Medium,
                        color = XPeachTheme.readablePrimary,
                    )
                }
                Text(
                    text = stringResource(R.string.search_searching_inline),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SearchHitCard(
    hit: GlobalSearchHitUi,
    onAction: (GlobalSearchUiAction) -> Unit,
    locateLabel: String,
) {
    val stackActions = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val locateCd = stringResource(R.string.search_hit_locate_action_cd, locateLabel, hit.title)
    val historyLabel = stringResource(R.string.search_hit_history_action)
    val historyCd = stringResource(R.string.search_hit_history_action_cd, hit.title)

    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("search-hit-card-${hit.key}"),
        onClick = { onAction(GlobalSearchUiAction.ResultHistoryClicked(hit)) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            if (stackActions) {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                    Text(
                        text = hit.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    XPeachStatusBadge(
                        text = hit.typeLabel,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = XPeachTheme.readablePrimary,
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = hit.title,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    XPeachStatusBadge(
                        text = hit.typeLabel,
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = XPeachTheme.readablePrimary,
                    )
                }
            }

            Text(
                text = hit.snippet,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
            ) {
                XPeachStatusBadge(
                    text = hit.channelLabel,
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                )
                XPeachStatusBadge(
                    text = hit.locationLabel,
                    containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }

            val metaText = listOfNotNull(
                hit.termLabel?.let { stringResource(R.string.search_hit_term_prefix, it) },
                hit.timeLabel,
                hit.deeplink?.let { stringResource(R.string.search_hit_deeplink_registered) },
            ).joinToString(" · ")
            if (metaText.isNotBlank()) {
                Text(
                    text = metaText,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)

            if (stackActions) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                ) {
                    Text(
                        text = hit.navigationHint,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                    CampusTonalButton(
                        label = locateLabel,
                        onClick = { onAction(GlobalSearchUiAction.ResultLocateClicked(hit)) },
                        enabled = hit.canNavigate,
                        leadingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = locateCd,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    CampusTextButton(
                        label = historyLabel,
                        onClick = { onAction(GlobalSearchUiAction.ResultHistoryClicked(hit)) },
                        leadingIcon = Icons.Rounded.History,
                        contentDescription = historyCd,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CampusTonalButton(
                        label = locateLabel,
                        onClick = { onAction(GlobalSearchUiAction.ResultLocateClicked(hit)) },
                        enabled = hit.canNavigate,
                        contentDescription = locateCd,
                    )
                    Text(
                        text = hit.navigationHint,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    CampusTextButton(
                        label = historyLabel,
                        onClick = { onAction(GlobalSearchUiAction.ResultHistoryClicked(hit)) },
                        contentDescription = historyCd,
                    )
                }
            }
        }
    }
}

@Composable
private fun LoadingBlock() {
    CampusStateView(
        state = CampusViewState.Loading(
            title = stringResource(R.string.search_loading_title),
            description = stringResource(R.string.search_loading_desc),
        ),
    )
}

@Composable
private fun EmptyBlock(query: String) {
    CampusStateView(
        state = CampusViewState.Empty(
            title = stringResource(
                if (query.isBlank()) R.string.search_empty_idle_title else R.string.search_empty_no_hit_title,
            ),
            description = stringResource(
                if (query.isBlank()) R.string.search_empty_idle_desc else R.string.search_empty_no_hit_desc,
            ),
        ),
    )
}
