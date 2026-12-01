package cn.edu.haut.campus.feature.search.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.History
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackBanner
import cn.edu.haut.campus.core.designsystem.XPeachFeedbackTone
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.EntityType
import cn.edu.haut.campus.feature.search.R
import cn.edu.haut.campus.feature.search.state.EntityHistoryDrawerUi
import cn.edu.haut.campus.feature.search.state.EntityHistoryEntryUi
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiAction
import cn.edu.haut.campus.feature.search.state.RevertConfirmation

/** 实体变更历史时间线抽屉内容：展示局部审计轨迹并提供 >=48dp 撤销恢复入口。 */
@Composable
internal fun EntityHistoryDrawerContent(
    drawer: EntityHistoryDrawerUi,
    onAction: (GlobalSearchUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = TouchTargetTokens.DialogMaxWidth)
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = SpacingTokens.PageHorizontal,
                vertical = SpacingTokens.Md,
            )
            .semantics { isTraversalGroup = true },
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
        ) {
            Icon(
                imageVector = Icons.Rounded.History,
                contentDescription = null,
                tint = XPeachTheme.readablePrimary,
                modifier = Modifier.size(SizeTokens.IconDefault),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs),
            ) {
                Text(
                    text = stringResource(R.string.search_history_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    text = drawer.hit.typeLabel + " · " + drawer.hit.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        Text(
            text = stringResource(R.string.search_history_intro),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (drawer.hit.ref.type == EntityType.COURSE_MATERIAL_PAGE) {
            XPeachFeedbackBanner(
                message = stringResource(R.string.search_history_material_page_hint),
                tone = XPeachFeedbackTone.INFO,
            )
        }

        when {
            drawer.loading -> CampusStateView(
                state = CampusViewState.Loading(
                    title = stringResource(R.string.search_history_loading_title),
                    description = stringResource(R.string.search_history_loading_desc),
                    progress = MotionTokens.ReducedMotionStaticLoadingProgress,
                ),
                compact = true,
            )
            drawer.errorMessage != null -> CampusStateView(
                state = CampusViewState.Error(
                    title = stringResource(R.string.search_history_error_title),
                    description = drawer.errorMessage,
                    retryable = false,
                ),
                compact = true,
            )
            drawer.entries.isEmpty() -> CampusStateView(
                state = CampusViewState.Empty(
                    title = stringResource(R.string.search_history_empty_title),
                    description = stringResource(R.string.search_history_empty_desc),
                ),
                compact = true,
            )
            else -> drawer.entries.forEach { entry ->
                HistoryEntryCard(
                    entry = entry,
                    reverting = drawer.reverting,
                    onRevert = {
                        onAction(GlobalSearchUiAction.RevertRequested(entry.changeId, drawer.generation))
                    },
                )
            }
        }

        Spacer(
            modifier = Modifier
                .navigationBarsPadding()
                .height(SpacingTokens.Xl),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoryEntryCard(
    entry: EntityHistoryEntryUi,
    reverting: Boolean,
    onRevert: () -> Unit,
) {
    val stackLayout = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("search-history-entry-${entry.changeId}"),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
            ) {
                Text(
                    text = stringResource(R.string.search_history_entry_header, entry.changeId, entry.opLabel),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
                XPeachStatusBadge(
                    text = entry.actorLabel,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = XPeachTheme.readablePrimary,
                    modifier = Modifier.align(Alignment.CenterVertically),
                )
                if (entry.reverted) {
                    XPeachStatusBadge(
                        text = stringResource(R.string.search_history_reverted_badge),
                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                }
            }

            Text(
                text = entry.timeLabel + (entry.actorDetail?.let { " · " + it } ?: ""),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(R.string.search_history_changed_paths, entry.changedSummary),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            SnapshotExcerpt(
                label = stringResource(R.string.search_history_snapshot_before),
                excerpt = entry.beforeExcerpt,
            )
            SnapshotExcerpt(
                label = stringResource(R.string.search_history_snapshot_after),
                excerpt = entry.afterExcerpt,
            )

            if (entry.canRevert) {
                val revertLabel = if (reverting) {
                    stringResource(R.string.search_history_reverting_action)
                } else {
                    stringResource(R.string.search_history_revert_action)
                }
                val revertCd = stringResource(
                    R.string.search_history_revert_action_cd,
                    entry.changeId,
                    entry.opLabel,
                    entry.timeLabel,
                )
                CampusOutlinedButton(
                    label = revertLabel,
                    onClick = onRevert,
                    enabled = !reverting,
                    leadingIcon = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = revertCd,
                    modifier = if (stackLayout) {
                        Modifier
                            .fillMaxWidth()
                            .testTag("search-history-revert-${entry.changeId}")
                    } else {
                        Modifier.testTag("search-history-revert-${entry.changeId}")
                    },
                )
            } else if (!entry.reverted) {
                Text(
                    text = stringResource(R.string.search_history_revert_unsupported_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SnapshotExcerpt(label: String, excerpt: String?) {
    if (excerpt == null) return
    XPeachWell(
        modifier = Modifier.fillMaxWidth(),
        containerColor = XPeachTheme.elevatedWellColor,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            SelectionContainer {
                Text(
                    text = excerpt,
                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
internal fun RevertConfirmationDialog(
    pendingRevert: RevertConfirmation,
    onAction: (GlobalSearchUiAction) -> Unit,
) {
    val stackActions = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val confirmLabel = stringResource(R.string.search_history_revert_dialog_confirm)
    val cancelLabel = stringResource(R.string.search_history_revert_dialog_cancel)
    XPeachAlertDialog(
        onDismissRequest = { onAction(GlobalSearchUiAction.RevertCancelled(pendingRevert)) },
        title = {
            Text(
                text = stringResource(R.string.search_history_revert_dialog_title),
                modifier = Modifier.semantics { heading() },
            )
        },
        text = {
            Text(
                text = stringResource(R.string.search_history_revert_dialog_body),
                style = MaterialTheme.typography.bodyMedium,
            )
        },
        confirmButton = {
            if (stackActions) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                ) {
                    CampusPrimaryButton(
                        label = confirmLabel,
                        onClick = { onAction(GlobalSearchUiAction.RevertConfirmed(pendingRevert)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search-revert-confirm"),
                    )
                    CampusTextButton(
                        label = cancelLabel,
                        onClick = { onAction(GlobalSearchUiAction.RevertCancelled(pendingRevert)) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search-revert-cancel"),
                    )
                }
            } else {
                CampusPrimaryButton(
                    label = confirmLabel,
                    onClick = { onAction(GlobalSearchUiAction.RevertConfirmed(pendingRevert)) },
                    modifier = Modifier.testTag("search-revert-confirm"),
                )
            }
        },
        dismissButton = if (stackActions) {
            null
        } else {
            {
                CampusTextButton(
                    label = cancelLabel,
                    onClick = { onAction(GlobalSearchUiAction.RevertCancelled(pendingRevert)) },
                    modifier = Modifier.testTag("search-revert-cancel"),
                )
            }
        },
    )
}
