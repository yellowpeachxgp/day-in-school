package cn.edu.haut.campus.feature.inbox.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material3.Icon
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusStateActions
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachSectionHeader
import cn.edu.haut.campus.core.designsystem.components.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.ColorTokens
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.core.model.StoredBlobRef
import cn.edu.haut.campus.feature.inbox.R
import cn.edu.haut.campus.feature.inbox.state.InboxDetailUiModel
import cn.edu.haut.campus.feature.inbox.state.InboxItemUiModel
import cn.edu.haut.campus.feature.inbox.state.InboxScreenStatus
import cn.edu.haut.campus.feature.inbox.state.InboxTab
import cn.edu.haut.campus.feature.inbox.state.InboxUiAction
import cn.edu.haut.campus.feature.inbox.state.InboxUiState

/** 收件箱主页面：完整消费 11 态矩阵、三栏列表与 UCR-002 原文高亮对照确认页。 */
@Composable
fun InboxScreen(
    state: InboxUiState,
    canReadOriginal: (StoredBlobRef) -> Boolean = { false },
    onOpenStudy: ((String) -> Unit)? = null,
    onAction: (InboxUiAction) -> Unit
) {
    InboxScreenContent(
        state = state,
        canReadOriginal = canReadOriginal,
        onOpenStudy = onOpenStudy,
        onAction = onAction
    )
}

@Composable
internal fun InboxScreenContent(
    state: InboxUiState,
    canReadOriginal: (StoredBlobRef) -> Boolean = { false },
    onOpenStudy: ((String) -> Unit)? = null,
    onAction: (InboxUiAction) -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxSize()
            .testTag("inbox_screen_root"),
        color = XPeachTheme.pageContainerBackground
    ) {
        val detail = state.detail
        if (detail != null) {
            InboxDetailContent(
                detail = detail,
                message = state.message,
                canReadOriginal = canReadOriginal,
                onOpenStudy = onOpenStudy,
                onAction = onAction
            )
        } else {
            InboxListContent(state = state, onOpenStudy = onOpenStudy, onAction = onAction)
        }
    }
}

@Composable
internal fun InboxUiState.toCampusViewState(
    onAction: (InboxUiAction) -> Unit
): CampusViewState {
    val recheckAction = CampusStateAction(
        label = stringResource(R.string.cis_inbox_action_recheck),
        onClick = { onAction(InboxUiAction.Retry) }
    )
    return when {
        loading || status == InboxScreenStatus.LOADING -> CampusViewState.Loading(
            title = stringResource(R.string.cis_inbox_state_loading_title),
            description = stringResource(R.string.cis_inbox_state_loading_desc),
            progress = MotionTokens.ReducedMotionStaticLoadingProgress
        )
        status == InboxScreenStatus.ERROR_RETRYABLE -> CampusViewState.Error(
            title = stringResource(R.string.cis_inbox_state_error_title),
            description = statusDetail ?: stringResource(R.string.cis_inbox_state_error_fallback),
            retryable = true,
            primaryAction = if (statusRetryable) {
                CampusStateActions.retry(onClick = { onAction(InboxUiAction.Retry) })
            } else {
                null
            }
        )
        status == InboxScreenStatus.ERROR_NON_RETRYABLE -> CampusViewState.Error(
            title = stringResource(R.string.cis_inbox_state_error_terminal_title),
            description = statusDetail ?: stringResource(R.string.cis_inbox_state_error_fallback),
            retryable = false
        )
        status == InboxScreenStatus.NEEDS_PERMISSION -> CampusViewState.NeedsPermission(
            title = stringResource(R.string.cis_inbox_state_permission_title),
            description = statusDetail ?: stringResource(R.string.cis_inbox_state_permission_desc),
            permissionSummary = stringResource(R.string.cis_inbox_state_permission_summary),
            primaryAction = recheckAction
        )
        status == InboxScreenStatus.NEEDS_LOGIN -> CampusViewState.NeedsLogin(
            title = stringResource(R.string.cis_inbox_state_login_title),
            description = statusDetail ?: stringResource(R.string.cis_inbox_state_login_desc),
            primaryAction = recheckAction
        )
        status == InboxScreenStatus.UNSUPPORTED -> CampusViewState.Unsupported(
            title = stringResource(R.string.cis_inbox_state_unsupported_title),
            description = statusDetail ?: stringResource(R.string.cis_inbox_state_unsupported_desc),
            capabilityState = CapabilityState.UNSUPPORTED,
            primaryAction = recheckAction
        )
        status == InboxScreenStatus.PARTIAL -> CampusViewState.Partial(
            title = stringResource(R.string.cis_inbox_state_partial_title),
            description = statusDetail ?: stringResource(R.string.cis_inbox_state_partial_desc),
            provenanceKind = ProvenanceBadgeKind.ESTIMATED,
            primaryAction = CampusStateActions.refresh(onClick = { onAction(InboxUiAction.Retry) })
        )
        status == InboxScreenStatus.STALE -> CampusViewState.Stale(
            title = stringResource(R.string.cis_inbox_state_stale_title),
            description = statusDetail ?: stringResource(R.string.cis_inbox_state_stale_desc),
            lastUpdatedText = stringResource(R.string.cis_inbox_state_stale_hint),
            primaryAction = CampusStateActions.refresh(onClick = { onAction(InboxUiAction.Retry) })
        )
        status == InboxScreenStatus.OFFLINE -> CampusViewState.Offline(
            title = stringResource(R.string.cis_inbox_state_offline_title),
            description = statusDetail ?: stringResource(R.string.cis_inbox_state_offline_desc),
            hasCachedContent = visibleItems.isNotEmpty(),
            primaryAction = CampusStateActions.retry(onClick = { onAction(InboxUiAction.Retry) })
        )
        status == InboxScreenStatus.EMPTY || visibleItems.isEmpty() -> CampusViewState.Empty(
            title = stringResource(
                if (tab == InboxTab.PENDING) R.string.cis_inbox_state_empty_pending_title
                else R.string.cis_inbox_state_empty_other_title
            ),
            description = stringResource(
                if (tab == InboxTab.PENDING) R.string.cis_inbox_state_empty_pending_desc
                else R.string.cis_inbox_state_empty_other_desc
            )
        )
        else -> CampusViewState.Content
    }
}

@Composable
private fun InboxListContent(
    state: InboxUiState,
    onOpenStudy: ((String) -> Unit)?,
    onAction: (InboxUiAction) -> Unit
) {
    val viewState = state.toCampusViewState(onAction)
    val showsContentWithBanner = viewState is CampusViewState.Content ||
        viewState is CampusViewState.Partial ||
        viewState is CampusViewState.Stale ||
        (viewState is CampusViewState.Offline && viewState.hasCachedContent)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .semantics { isTraversalGroup = true }
    ) {
        XPeachTopBar(
            title = stringResource(R.string.cis_inbox_title),
            subtitle = stringResource(R.string.cis_inbox_subtitle),
            navigationIcon = {
                InboxBackIconButton(
                    contentDescription = stringResource(R.string.cis_inbox_nav_back),
                    onClick = { onAction(InboxUiAction.Back) },
                    testTag = "inbox_back_button"
                )
            },
            actions = {
                if (onOpenStudy != null) {
                    CampusOutlinedButton(
                        label = stringResource(R.string.study_entry),
                        onClick = { onOpenStudy("") },
                        modifier = Modifier.testTag("inbox_study_entry")
                    )
                }
            }
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SpacingTokens.PageHorizontal),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            InboxTabBar(
                state = state,
                onSelectTab = { onAction(InboxUiAction.SelectTab(it)) }
            )
            state.message?.takeIf { it.isNotBlank() }?.let { message ->
                InboxMessageBanner(
                    message = message,
                    onDismiss = { onAction(InboxUiAction.ClearMessage) }
                )
            }
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Md))

        if (showsContentWithBanner) {
            CampusStateContainer(
                state = viewState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = SpacingTokens.PageHorizontal),
                overlayContentOnPartialAndStale = true,
                overlayContentOnOffline = state.visibleItems.isNotEmpty()
            ) {
                if (state.visibleItems.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(vertical = SpacingTokens.Xl),
                        contentAlignment = Alignment.Center
                    ) {
                        CampusStateView(
                            state = CampusViewState.Empty(
                                title = stringResource(
                                    if (state.tab == InboxTab.PENDING) R.string.cis_inbox_state_empty_pending_title
                                    else R.string.cis_inbox_state_empty_other_title
                                ),
                                description = stringResource(
                                    if (state.tab == InboxTab.PENDING) R.string.cis_inbox_state_empty_pending_desc
                                    else R.string.cis_inbox_state_empty_other_desc
                                )
                            )
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .testTag("inbox_items_list"),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap),
                        contentPadding = PaddingValues(bottom = SpacingTokens.SectionLg)
                    ) {
                        items(state.visibleItems, key = { it.id }) { item ->
                            InboxItemCard(
                                item = item,
                                onClick = { onAction(InboxUiAction.OpenItem(item.id)) }
                            )
                        }
                        item {
                            Spacer(modifier = Modifier.navigationBarsPadding())
                        }
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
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
                    overlayContentOnPartialAndStale = false,
                    overlayContentOnOffline = false
                ) {}
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InboxTabBar(
    state: InboxUiState,
    onSelectTab: (InboxTab) -> Unit
) {
    val isDark = XPeachTheme.isDark
    val selectedState = stringResource(cn.edu.haut.campus.core.designsystem.R.string.cis_ds_a11y_selected)
    val unselectedState = stringResource(cn.edu.haut.campus.core.designsystem.R.string.cis_ds_a11y_unselected)

    FlowRow(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("inbox_tab_bar")
            .semantics { isTraversalGroup = true },
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
    ) {
        InboxTab.entries.forEach { tab ->
            val isSelected = state.tab == tab
            val count = when (tab) {
                InboxTab.PENDING -> state.items.count {
                    it.statusName == "PENDING" || it.statusName == "PROCESSING" || it.statusName == "PARSE_FAILED"
                }
                InboxTab.APPLIED -> state.items.count { it.statusName == "APPLIED" }
                InboxTab.IGNORED -> state.items.count { it.statusName == "IGNORED" }
            }
            val label = stringResource(R.string.cis_inbox_tab_with_count, tab.label, count)
            val tabA11y = stringResource(R.string.cis_inbox_tab_a11y, tab.label, count)
            val shape = RoundedCornerShape(
                if (XPeachTheme.isLiquidGlass) RadiusTokens.Pill else RadiusTokens.Control
            )
            val containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else if (isDark) {
                MaterialTheme.colorScheme.surfaceContainerHigh
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            }
            val contentColor = if (isSelected) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurface
            }
            val borderColor = if (isSelected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }

            Box(
                modifier = Modifier
                    .defaultMinSize(
                        minWidth = TouchTargetTokens.MinInteractive,
                        minHeight = TouchTargetTokens.MinInteractive
                    )
                    .clip(shape)
                    .background(containerColor)
                    .border(BorderTokens.Strong, borderColor, shape)
                    .testTag("inbox_tab_${tab.name.lowercase()}")
                    .semantics(mergeDescendants = true) {
                        selected = isSelected
                        stateDescription = if (isSelected) selectedState else unselectedState
                        contentDescription = tabA11y
                    }
                    .clickable(role = Role.Tab) { onSelectTab(tab) }
                    .padding(horizontal = SpacingTokens.Xl, vertical = SpacingTokens.Regular),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                    color = contentColor
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InboxItemCard(
    item: InboxItemUiModel,
    onClick: () -> Unit
) {
    val isDark = XPeachTheme.isDark
    val statusText = when {
        item.referenceDateMissing -> stringResource(R.string.cis_inbox_item_missing_date)
        item.parseFailed -> stringResource(R.string.cis_inbox_item_parse_failed)
        item.statusName == "APPLIED" -> stringResource(R.string.cis_inbox_item_applied, item.proposalCount)
        item.statusName == "IGNORED" -> stringResource(R.string.cis_inbox_item_ignored)
        item.pendingCount > 0 -> stringResource(R.string.cis_inbox_item_pending_count, item.pendingCount)
        else -> stringResource(R.string.cis_inbox_item_pending)
    }
    val provenanceKind = when {
        item.parseFailed || item.referenceDateMissing -> ProvenanceBadgeKind.UNVERIFIED
        item.statusName == "APPLIED" -> ProvenanceBadgeKind.USER_REPORTED
        else -> ProvenanceBadgeKind.PREDICTED
    }
    val cardA11y = stringResource(
        R.string.cis_inbox_item_a11y,
        item.originLabel,
        item.receivedAtLabel,
        statusText,
        item.previewText
    )
    val needsAttention = item.referenceDateMissing || item.parseFailed
    val attentionColors = if (isDark) ColorTokens.State.NeedsPermissionDark else ColorTokens.State.NeedsPermissionLight

    XPeachCard(
        onClick = onClick,
        borderColor = if (needsAttention) attentionColors.border else MaterialTheme.colorScheme.outlineVariant,
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
            .testTag("inbox_item_card_${item.id}")
            .semantics(mergeDescendants = true) {
                contentDescription = cardA11y
            }
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsNone,
                        contentDescription = null,
                        tint = XPeachTheme.readablePrimary,
                        modifier = Modifier.size(SizeTokens.IconSm)
                    )
                    Text(
                        text = item.originLabel,
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = XPeachTheme.readablePrimary
                    )
                }
                ProvenanceBadge(
                    kind = provenanceKind,
                    compact = true,
                    customLabel = if (item.referenceDateMissing) {
                        stringResource(R.string.cis_inbox_ref_date_required_badge)
                    } else {
                        null
                    }
                )
                Text(
                    text = item.receivedAtLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Text(
                text = item.previewText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            Text(
                text = statusText,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (needsAttention) FontWeight.SemiBold else FontWeight.Medium,
                color = if (needsAttention) attentionColors.onContainer else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun InboxDetailContent(
    detail: InboxDetailUiModel,
    message: String?,
    canReadOriginal: (StoredBlobRef) -> Boolean,
    onOpenStudy: ((String) -> Unit)?,
    onAction: (InboxUiAction) -> Unit
) {
    var focusedProposalId by remember(detail.itemId) { mutableStateOf<String?>(null) }
    var selectedSegmentNumber by remember(detail.itemId) { mutableStateOf<Int?>(null) }
    var editorTarget by remember(detail.itemId) { mutableStateOf<InboxFieldEditorTarget?>(null) }

    val activeFocusedProposalId = focusedProposalId?.takeIf { id ->
        detail.proposals.any { it.proposalId == id }
    }
    val focusInvalidated = focusedProposalId != activeFocusedProposalId
    val allSegments = remember(detail.extractedText, detail.proposals) {
        buildInboxHighlightSegments(
            extractedText = detail.extractedText,
            proposals = detail.proposals,
            focusedProposalId = null
        )
    }
    val segments = remember(detail.extractedText, detail.proposals, activeFocusedProposalId, allSegments) {
        if (activeFocusedProposalId == null) {
            allSegments
        } else {
            buildInboxHighlightSegments(
                extractedText = detail.extractedText,
                proposals = detail.proposals,
                focusedProposalId = activeFocusedProposalId
            )
        }
    }
    val activeSelectedSegmentNumber = if (focusInvalidated) {
        null
    } else {
        selectedSegmentNumber?.takeIf { segNum -> segments.any { it.number == segNum } }
    }
    val activeEditorTarget = editorTarget?.takeIf { target ->
        detail.proposals.any { it.proposalId == target.proposalId }
    }
    LaunchedEffect(detail.itemId, focusInvalidated, activeSelectedSegmentNumber, activeEditorTarget) {
        if (focusInvalidated) {
            focusedProposalId = null
            selectedSegmentNumber = null
        } else if (selectedSegmentNumber != activeSelectedSegmentNumber) {
            selectedSegmentNumber = activeSelectedSegmentNumber
        }
        if (editorTarget != activeEditorTarget) {
            editorTarget = activeEditorTarget
        }
    }
    val referenceDateMissingBlocking = isMissingReferenceDateBlocking(detail)

    detail.openOriginal?.let { originalBlob ->
        InboxOriginalDialog(
            original = originalBlob,
            evidence = detail.selectedSourceLine(segments, activeSelectedSegmentNumber),
            canRead = canReadOriginal,
            onClose = { onAction(InboxUiAction.CloseOriginal) }
        )
    }

    activeEditorTarget?.let { target ->
        InboxFieldEditorSheet(
            target = target,
            onApply = { updatedValue ->
                onAction(InboxUiAction.UpdateEdit(target.proposalId, target.field.key, updatedValue))
                editorTarget = null
            },
            onDismiss = { editorTarget = null }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .semantics { isTraversalGroup = true }
    ) {
        XPeachTopBar(
            title = stringResource(R.string.cis_inbox_detail_title),
            subtitle = stringResource(R.string.cis_inbox_detail_subtitle),
            navigationIcon = {
                InboxBackIconButton(
                    contentDescription = stringResource(R.string.cis_inbox_nav_back_to_list),
                    onClick = { onAction(InboxUiAction.BackToList) },
                    testTag = "inbox_detail_back_button"
                )
            }
        )

        if (detail.loading) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = SpacingTokens.PageHorizontal),
                contentAlignment = Alignment.Center
            ) {
                CampusStateView(
                    state = CampusViewState.Loading(
                        title = stringResource(R.string.cis_inbox_state_detail_loading_title),
                        description = stringResource(R.string.cis_inbox_state_detail_loading_desc),
                        progress = MotionTokens.ReducedMotionStaticLoadingProgress
                    )
                )
            }
            return@Column
        }

        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = SpacingTokens.PageHorizontal)
                .testTag("inbox_detail_scroll"),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
        ) {
            message?.takeIf { it.isNotBlank() }?.let { bannerMessage ->
                InboxMessageBanner(
                    message = bannerMessage,
                    onDismiss = { onAction(InboxUiAction.ClearMessage) }
                )
            }

            if (onOpenStudy != null && detail.extractedText.isNotBlank()) {
                CampusOutlinedButton(
                    label = stringResource(R.string.study_from_original),
                    onClick = { onOpenStudy(detail.extractedText) },
                    modifier = Modifier.testTag("inbox_study_original")
                )
            }

            InboxSourceHighlightCard(
                detail = detail,
                segments = segments,
                focusedProposalId = activeFocusedProposalId,
                selectedSegmentNumber = activeSelectedSegmentNumber,
                onSelectFocusedProposal = { proposalId ->
                    focusedProposalId = proposalId
                    selectedSegmentNumber = null
                },
                onSelectSegment = { segNum ->
                    if (focusedProposalId != activeFocusedProposalId) {
                        focusedProposalId = activeFocusedProposalId
                    }
                    selectedSegmentNumber = segNum
                },
                onOpenOriginal = { blobId -> onAction(InboxUiAction.OpenOriginal(blobId)) }
            )

            if (detail.canRetryOriginal && detail.proposals.isEmpty()) {
                CampusOutlinedButton(
                    label = stringResource(
                        if (detail.retryingOriginal) R.string.cis_inbox_retrying_original
                        else R.string.cis_inbox_retry_original
                    ),
                    enabled = detail.aiProgress == null && !detail.retryingOriginal && !detail.reparseInFlight,
                    onClick = { onAction(InboxUiAction.RetryOriginal) },
                    modifier = Modifier.fillMaxWidth().testTag("inbox_retry_original")
                )
            }

            if (detail.extractedText.isNotBlank()) {
                InboxReferenceDateCard(
                    detail = detail,
                    onAction = onAction
                )
            }

            if (detail.offerAi && detail.proposals.none { it.statusName == "APPLIED" }) {
                InboxAiReview(detail, onAction)
            }

            XPeachSectionHeader(
                title = stringResource(R.string.cis_inbox_proposals_section_title),
                modifier = Modifier.padding(top = SpacingTokens.Xs)
            )

            if (detail.proposals.isEmpty()) {
                CampusStateView(
                    state = CampusViewState.Empty(
                        title = stringResource(R.string.cis_inbox_proposals_empty_title),
                        description = stringResource(
                            if (detail.extractedText.isBlank()) R.string.cis_inbox_retry_desc
                            else R.string.cis_inbox_proposals_empty_desc
                        )
                    ),
                    compact = true,
                    modifier = Modifier.testTag("inbox_proposals_empty_view")
                )
            } else {
                detail.proposals.forEach { proposal ->
                    InboxProposalCard(
                        proposal = proposal,
                        segments = segments,
                        reparseInFlight = detail.reparseInFlight,
                        referenceDateMissingBlocking = referenceDateMissingBlocking,
                        onFocusProposalSpans = {
                            val nextFocusedId = if (activeFocusedProposalId == proposal.proposalId) null else proposal.proposalId
                            focusedProposalId = nextFocusedId
                            selectedSegmentNumber = if (nextFocusedId == null) {
                                null
                            } else {
                                buildInboxHighlightSegments(
                                    extractedText = detail.extractedText,
                                    proposals = detail.proposals,
                                    focusedProposalId = nextFocusedId
                                ).firstOrNull()?.number
                            }
                        },
                        onSelectSegment = { segNum ->
                            if (focusedProposalId != activeFocusedProposalId) {
                                focusedProposalId = activeFocusedProposalId
                            }
                            selectedSegmentNumber = segNum
                        },
                        onOpenFieldEditor = { field, linkedSegments ->
                            val resolvedSegments = if (linkedSegments.isNotEmpty()) {
                                linkedSegments
                            } else {
                                val proposalAllSegments = allSegments.filter { it.linkForProposal(proposal.proposalId) != null }
                                resolveLinkedSegmentsForField(
                                    field = field,
                                    proposalId = proposal.proposalId,
                                    proposalSegments = proposalAllSegments
                                )
                            }
                            editorTarget = InboxFieldEditorTarget(
                                proposalId = proposal.proposalId,
                                field = field,
                                initialEditValue = proposal.editValues[field.key].orEmpty(),
                                relatedSegments = resolvedSegments,
                                fallbackSourceExcerpt = detail.extractedText
                            )
                        },
                        onAction = onAction
                    )
                }
            }

            CampusOutlinedButton(
                label = stringResource(R.string.cis_inbox_item_ignore_all),
                leadingIcon = Icons.Rounded.DeleteOutline,
                onClick = { onAction(InboxUiAction.IgnoreItem) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("inbox_ignore_item_button")
            )

            Spacer(modifier = Modifier.height(SpacingTokens.SectionLg))
        }
    }
}

@Composable
private fun InboxMessageBanner(
    message: String,
    onDismiss: () -> Unit
) {
    XPeachWell(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("inbox_message_banner")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            Icon(
                imageVector = Icons.Rounded.Info,
                contentDescription = null,
                tint = XPeachTheme.readablePrimary,
                modifier = Modifier.size(SizeTokens.IconMd)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .defaultMinSize(
                        minWidth = TouchTargetTokens.MinInteractive,
                        minHeight = TouchTargetTokens.MinInteractive
                    )
                    .testTag("inbox_message_dismiss_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.cis_inbox_action_dismiss_message),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(SizeTokens.IconMd)
                )
            }
        }
    }
}

@Composable
internal fun InboxBackIconButton(
    contentDescription: String,
    onClick: () -> Unit,
    testTag: String
) {
    val isDark = XPeachTheme.isDark
    val isLiquid = XPeachTheme.isLiquidGlass
    val shape = if (isLiquid) CircleShape else RoundedCornerShape(RadiusTokens.IconButton)
    val bgColor = if (isDark) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.surface

    IconButton(
        onClick = onClick,
        modifier = Modifier
            .defaultMinSize(
                minWidth = TouchTargetTokens.MinInteractive,
                minHeight = TouchTargetTokens.MinInteractive
            )
            .testTag(testTag)
    ) {
        Box(
            modifier = Modifier
                .size(TouchTargetTokens.TopBarIconButtonSize)
                .clip(shape)
                .background(bgColor)
                .border(BorderTokens.Hairline, MaterialTheme.colorScheme.outlineVariant, shape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(TouchTargetTokens.IconRegular)
            )
        }
    }
}
