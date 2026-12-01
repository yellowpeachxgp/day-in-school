package cn.edu.haut.campus.feature.search.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.RestoreFromTrash
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.search.R
import cn.edu.haut.campus.feature.search.state.DeletedSearchHistoryUi
import cn.edu.haut.campus.feature.search.state.GlobalSearchHitUi
import cn.edu.haut.campus.feature.search.state.GlobalSearchUiAction

/** 最近删除实体抽屉内容：提供 >=48dp 可恢复条目入口与统一 10 态加载/空/错表达。 */
@Composable
internal fun DeletedSearchHistoryContent(
    history: DeletedSearchHistoryUi,
    onAction: (GlobalSearchUiAction) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = TouchTargetTokens.DialogMaxWidth)
            .semantics { isTraversalGroup = true },
        contentPadding = PaddingValues(
            horizontal = SpacingTokens.PageHorizontal,
            vertical = SpacingTokens.Xl,
        ),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular),
    ) {
        item(key = "deleted-header") {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.RestoreFromTrash,
                        contentDescription = null,
                        tint = XPeachTheme.readablePrimary,
                        modifier = Modifier.size(SizeTokens.IconDefault),
                    )
                    Text(
                        text = stringResource(R.string.search_deleted_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() },
                    )
                }
                Text(
                    text = stringResource(R.string.search_deleted_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val error = history.errorMessage
        when {
            history.loading -> item(key = "deleted-loading") {
                CampusStateView(
                    state = CampusViewState.Loading(
                        title = stringResource(R.string.search_deleted_loading_title),
                        description = stringResource(R.string.search_deleted_loading_desc),
                        progress = MotionTokens.ReducedMotionStaticLoadingProgress,
                    ),
                    compact = true,
                )
            }
            error != null -> item(key = "deleted-error") {
                CampusStateView(
                    state = CampusViewState.Error(
                        title = stringResource(R.string.search_deleted_error_title),
                        description = error,
                        retryable = false,
                    ),
                    compact = true,
                )
            }
            history.entries.isEmpty() -> item(key = "deleted-empty") {
                CampusStateView(
                    state = CampusViewState.Empty(
                        title = stringResource(R.string.search_deleted_empty_title),
                        description = stringResource(R.string.search_deleted_empty_desc),
                    ),
                    compact = true,
                )
            }
            else -> items(history.entries, key = { it.key }) { entry ->
                DeletedHistoryItemCard(
                    entry = entry,
                    onClick = { onAction(GlobalSearchUiAction.DeletedHistoryClicked(entry.ref)) },
                )
            }
        }
        item(key = "deleted-nav-spacer") {
            Spacer(
                modifier = Modifier
                    .navigationBarsPadding()
                    .height(SpacingTokens.Md),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeletedHistoryItemCard(
    entry: GlobalSearchHitUi,
    onClick: () -> Unit,
) {
    val stackLayout = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val meta = listOfNotNull(entry.typeLabel, entry.timeLabel).joinToString(" · ")
    val itemCd = stringResource(
        R.string.search_deleted_item_cd,
        entry.typeLabel,
        entry.title,
        entry.timeLabel.orEmpty(),
    )

    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
            .testTag("search-deleted-entry-${entry.key}")
            .semantics { contentDescription = itemCd },
        onClick = onClick,
    ) {
        if (stackLayout) {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                    XPeachStatusBadge(
                        text = stringResource(R.string.search_deleted_open_history_badge),
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = XPeachTheme.readablePrimary,
                    )
                }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                ) {
                    Text(
                        text = entry.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                XPeachStatusBadge(
                    text = stringResource(R.string.search_deleted_open_history_badge),
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = XPeachTheme.readablePrimary,
                )
            }
        }
    }
}
