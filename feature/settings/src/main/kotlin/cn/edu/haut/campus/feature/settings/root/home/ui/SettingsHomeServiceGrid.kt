package cn.edu.haut.campus.feature.settings.root.home.ui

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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.EventSeat
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachSectionHeader
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.settings.R

internal data class SettingsHomeQuickTile(
    val id: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val badgeText: String? = null,
    val badgeHighlight: Boolean = false,
    val statusDotText: String? = null,
    val onClick: () -> Unit
)

internal data class SettingsHomeServiceEntry(
    val id: String,
    val title: String,
    val subtitle: String,
    val trailingActionLabel: String? = null,
    val badgeText: String? = null,
    val badgeHighlight: Boolean = false,
    val statusDotText: String? = null,
    val onClick: () -> Unit
)

internal data class SettingsHomeServiceGroup(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val entries: List<SettingsHomeServiceEntry>,
    val slotBeforeLastEntry: (@Composable () -> Unit)? = null
)

/**
 * 「我的」主页快捷服务网格（常规双列、`fontScale >= 1.5f` 自动降单列）与分组设置服务入口列表。
 *
 * 全部入口均强制满足 `>= 48dp` 触控热区、标题 `heading()` 语义与合并朗读 `contentDescription`。
 */
@Composable
internal fun SettingsHomeServiceGrid(
    quickTiles: List<SettingsHomeQuickTile>,
    serviceGroups: List<SettingsHomeServiceGroup>
) {
    val isSingleColumn = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { isTraversalGroup = true },
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
    ) {
        if (quickTiles.isNotEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("settings_home_quick_grid")
                    .semantics { isTraversalGroup = true },
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                XPeachSectionHeader(
                    title = stringResource(R.string.settings_home_quick_grid_title),
                    subtitle = stringResource(R.string.settings_home_quick_grid_subtitle)
                )

                if (isSingleColumn) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_home_quick_grid_single_column"),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        quickTiles.forEach { tile ->
                            SettingsHomeQuickTileCard(
                                tile = tile,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_home_quick_grid_two_column"),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        quickTiles.chunked(2).forEach { rowTiles ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                            ) {
                                rowTiles.forEach { tile ->
                                    SettingsHomeQuickTileCard(
                                        tile = tile,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (rowTiles.size == 1) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }

        serviceGroups.forEach { group ->
            SettingsHomeServiceGroupCard(
                group = group,
                isSingleColumn = isSingleColumn
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsHomeQuickTileCard(
    tile: SettingsHomeQuickTile,
    modifier: Modifier = Modifier
) {
    val stateLabel = tile.badgeText ?: tile.statusDotText
    val tileA11y = if (!stateLabel.isNullOrBlank()) {
        stringResource(R.string.settings_home_row_a11y_fmt, tile.title, tile.subtitle, stateLabel)
    } else {
        stringResource(R.string.settings_home_row_a11y_simple_fmt, tile.title, tile.subtitle)
    }

    XPeachCard(
        modifier = modifier
            .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
            .testTag("settings_home_quick_tile_${tile.id}")
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = tileA11y
            },
        contentPadding = PaddingValues(
            horizontal = SpacingTokens.CardInnerHorizontal,
            vertical = SpacingTokens.Lg
        ),
        onClick = tile.onClick
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(SizeTokens.Size36)
                        .clip(RoundedCornerShape(RadiusTokens.IconBox))
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = tile.icon,
                        contentDescription = null,
                        tint = XPeachTheme.readablePrimary,
                        modifier = Modifier.size(SizeTokens.IconLg)
                    )
                }
                Text(
                    text = tile.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Text(
                text = tile.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            if (!tile.badgeText.isNullOrBlank() || !tile.statusDotText.isNullOrBlank()) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    when {
                        !tile.badgeText.isNullOrBlank() -> {
                            XPeachStatusBadge(
                                text = tile.badgeText,
                                containerColor = if (tile.badgeHighlight) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                                contentColor = if (tile.badgeHighlight) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    XPeachTheme.readablePrimary
                                }
                            )
                        }
                        !tile.statusDotText.isNullOrBlank() -> {
                            XPeachStatusDotText(
                                text = tile.statusDotText,
                                dotColor = XPeachTheme.readablePrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsHomeServiceGroupCard(
    group: SettingsHomeServiceGroup,
    isSingleColumn: Boolean
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("settings_home_group_${group.id}")
            .semantics { isTraversalGroup = true },
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
    ) {
        XPeachSectionHeader(
            title = group.title,
            subtitle = group.subtitle
        )
        XPeachCard(modifier = Modifier.fillMaxWidth()) {
            val lastIndex = group.entries.lastIndex
            group.entries.forEachIndexed { index, entry ->
                if (index > 0) {
                    XPeachInsetDivider(verticalPadding = SpacingTokens.Sm)
                }
                if (group.slotBeforeLastEntry != null && index == lastIndex) {
                    group.slotBeforeLastEntry.invoke()
                    XPeachInsetDivider(verticalPadding = SpacingTokens.Sm)
                }
                SettingsHomeEntryRow(
                    entry = entry,
                    isSingleColumn = isSingleColumn
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsHomeEntryRow(
    entry: SettingsHomeServiceEntry,
    isSingleColumn: Boolean
) {
    val trailingSummary = entry.badgeText ?: entry.statusDotText ?: entry.trailingActionLabel
    val rowA11y = if (!trailingSummary.isNullOrBlank()) {
        stringResource(R.string.settings_home_row_a11y_fmt, entry.title, entry.subtitle, trailingSummary)
    } else {
        stringResource(R.string.settings_home_row_a11y_simple_fmt, entry.title, entry.subtitle)
    }

    val rowModifier = Modifier
        .fillMaxWidth()
        .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
        .clip(RoundedCornerShape(RadiusTokens.Md))
        .testTag("settings_home_entry_${entry.id}")
        .semantics(mergeDescendants = true) {
            role = Role.Button
            contentDescription = rowA11y
        }
        .clickable(role = Role.Button, onClick = entry.onClick)
        .padding(vertical = SpacingTokens.Sm, horizontal = SpacingTokens.Xs)

    if (isSingleColumn) {
        Column(
            modifier = rowModifier,
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            Text(
                text = entry.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = entry.subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                EntryTrailingContent(entry = entry)
            }
        }
    } else {
        Row(
            modifier = rowModifier,
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
            ) {
                Text(
                    text = entry.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = entry.subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
            EntryTrailingContent(entry = entry)
        }
    }
}

@Composable
private fun EntryTrailingContent(entry: SettingsHomeServiceEntry) {
    when {
        !entry.badgeText.isNullOrBlank() -> {
            XPeachStatusBadge(
                text = entry.badgeText,
                containerColor = if (entry.badgeHighlight) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.primaryContainer
                },
                contentColor = if (entry.badgeHighlight) {
                    MaterialTheme.colorScheme.onPrimary
                } else {
                    XPeachTheme.readablePrimary
                }
            )
        }
        !entry.statusDotText.isNullOrBlank() -> {
            XPeachStatusDotText(
                text = entry.statusDotText,
                dotColor = XPeachTheme.readablePrimary
            )
        }
        !entry.trailingActionLabel.isNullOrBlank() -> {
            Text(
                text = stringResource(R.string.settings_home_action_chevron_fmt, entry.trailingActionLabel),
                style = MaterialTheme.typography.labelMedium,
                color = XPeachTheme.readablePrimary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun buildSettingsHomeQuickTiles(
    isHautCampus: Boolean,
    waitingParcelCount: Int,
    totalParcelCount: Int,
    roomSummaryTitle: String,
    roomSummaryValue: String,
    activeBookingPlans: Int,
    activeFocusDurationMinutes: Int?,
    todayFocusMinutes: Int,
    totalFocusMinutes: Int,
    onNavigateToParcelHub: () -> Unit,
    onNavigateToElectricity: () -> Unit,
    onNavigateToDorm: () -> Unit,
    onNavigateToCloudSeatBooking: () -> Unit,
    onNavigateToFocus: () -> Unit
): List<SettingsHomeQuickTile> = buildList {
    add(
        SettingsHomeQuickTile(
            id = "parcel",
            title = stringResource(R.string.settings_home_service_parcel_title),
            subtitle = stringResource(R.string.settings_home_service_parcel_subtitle),
            icon = Icons.Rounded.LocalShipping,
            badgeText = if (waitingParcelCount > 0) {
                stringResource(R.string.settings_home_service_parcel_waiting_fmt, waitingParcelCount)
            } else {
                null
            },
            badgeHighlight = waitingParcelCount > 0,
            statusDotText = if (waitingParcelCount == 0) {
                stringResource(R.string.settings_home_service_parcel_total_fmt, totalParcelCount)
            } else {
                null
            },
            onClick = onNavigateToParcelHub
        )
    )
    if (isHautCampus) {
        add(
            SettingsHomeQuickTile(
                id = "utility",
                title = stringResource(R.string.settings_home_service_utility_title),
                subtitle = "$roomSummaryTitle · $roomSummaryValue",
                icon = Icons.Rounded.Bolt,
                statusDotText = stringResource(R.string.settings_home_service_utility_action),
                onClick = onNavigateToElectricity
            )
        )
    } else {
        add(
            SettingsHomeQuickTile(
                id = "dorm",
                title = stringResource(R.string.settings_home_service_dorm_title),
                subtitle = stringResource(R.string.settings_home_service_dorm_subtitle),
                icon = Icons.Rounded.Groups,
                statusDotText = stringResource(R.string.settings_home_service_dorm_action),
                onClick = onNavigateToDorm
            )
        )
    }
    add(
        SettingsHomeQuickTile(
            id = "library",
            title = stringResource(R.string.settings_home_service_library_title),
            subtitle = if (activeBookingPlans > 0) {
                stringResource(R.string.settings_home_service_library_pending_fmt, activeBookingPlans)
            } else {
                stringResource(R.string.settings_home_service_library_idle_desc)
            },
            icon = Icons.Rounded.EventSeat,
            badgeText = if (activeBookingPlans > 0) {
                stringResource(R.string.settings_home_service_library_badge_fmt, activeBookingPlans)
            } else {
                null
            },
            statusDotText = if (activeBookingPlans == 0) {
                stringResource(R.string.settings_home_service_library_action)
            } else {
                null
            },
            onClick = onNavigateToCloudSeatBooking
        )
    )
    add(
        SettingsHomeQuickTile(
            id = "focus",
            title = stringResource(R.string.settings_home_service_focus_title),
            subtitle = stringResource(R.string.settings_home_service_focus_summary_fmt, todayFocusMinutes, totalFocusMinutes),
            icon = Icons.Rounded.Timer,
            badgeText = activeFocusDurationMinutes?.let {
                stringResource(R.string.settings_home_service_focus_running_fmt, it)
            },
            statusDotText = if (activeFocusDurationMinutes == null) {
                stringResource(R.string.settings_home_service_focus_action)
            } else {
                null
            },
            onClick = onNavigateToFocus
        )
    )
}

@Composable
internal fun buildSettingsHomeCommunityGroup(
    momentsPostCount: Int,
    bookListingCount: Int,
    clubCount: Int,
    competitionCount: Int,
    onNavigateToMoments: () -> Unit,
    onNavigateToCommunity: () -> Unit,
    onNavigateToFeedbackChannels: () -> Unit,
    onNavigateToCompetitions: () -> Unit
): SettingsHomeServiceGroup = SettingsHomeServiceGroup(
    id = "community",
    title = stringResource(R.string.settings_home_group_community_title),
    subtitle = stringResource(R.string.settings_home_group_community_subtitle),
    entries = listOf(
        SettingsHomeServiceEntry(
            id = "moments",
            title = stringResource(R.string.settings_home_service_moments_title),
            subtitle = stringResource(
                R.string.settings_home_service_moments_subtitle_fmt,
                momentsPostCount,
                bookListingCount
            ),
            trailingActionLabel = stringResource(R.string.settings_home_service_moments_action),
            onClick = onNavigateToMoments
        ),
        SettingsHomeServiceEntry(
            id = "community",
            title = stringResource(R.string.settings_home_service_community_title),
            subtitle = stringResource(R.string.settings_home_service_community_subtitle_fmt, clubCount),
            trailingActionLabel = stringResource(R.string.settings_home_service_community_action),
            onClick = onNavigateToCommunity
        ),
        SettingsHomeServiceEntry(
            id = "feedback",
            title = stringResource(R.string.settings_home_service_feedback_title),
            subtitle = stringResource(R.string.settings_home_service_feedback_subtitle),
            trailingActionLabel = stringResource(R.string.settings_home_service_feedback_action),
            onClick = onNavigateToFeedbackChannels
        ),
        SettingsHomeServiceEntry(
            id = "competitions",
            title = stringResource(R.string.settings_home_service_competitions_title),
            subtitle = stringResource(R.string.settings_home_service_competitions_subtitle_fmt, competitionCount),
            trailingActionLabel = stringResource(R.string.settings_home_service_competitions_action),
            onClick = onNavigateToCompetitions
        )
    )
)
