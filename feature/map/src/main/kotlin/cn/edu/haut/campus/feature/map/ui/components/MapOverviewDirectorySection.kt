package cn.edu.haut.campus.feature.map.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.domain.CampusHospitalPharmacyCatalog
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.location.CampusMapNavigator
import cn.edu.haut.campus.core.location.HautOfficialGisClient
import cn.edu.haut.campus.core.model.CampusCategory
import cn.edu.haut.campus.feature.map.R
import cn.edu.haut.campus.feature.map.state.MapUiAction
import cn.edu.haut.campus.feature.map.state.MapUiState
import cn.edu.haut.campus.feature.map.ui.map.markerAccentColor

/**
 * 校园概览页的 2×2 服务 Bento 矩阵、一日回放/校医院入口及校园地标目录。
 *
 * - 双列 Bento 在 `fontScale >= 1.5f` 下自动降为单列全宽卡片；
 * - 所有可点击行保证 `>= 48dp` 触控热区与清晰无障碍语义。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MapOverviewDirectorySection(
    state: MapUiState,
    onAction: (MapUiAction) -> Unit
) {
    val stackSingleColumn = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val isDark = XPeachTheme.isDark

    val elecCard: @Composable (Modifier) -> Unit = { mod ->
        MapBentoTileCard(
            title = stringResource(R.string.cis_map_bento_electricity_title),
            badge = state.electricityBadge,
            subtitle = state.electricitySubtitle,
            stackHeader = stackSingleColumn,
            onClick = { onAction(MapUiAction.NavigateToElectricity) },
            modifier = mod.testTag("map_bento_electricity")
        )
    }
    val emptyRoomCard: @Composable (Modifier) -> Unit = { mod ->
        MapBentoTileCard(
            title = stringResource(R.string.cis_map_bento_empty_classroom_title),
            badge = stringResource(R.string.cis_map_bento_empty_classroom_badge),
            subtitle = stringResource(R.string.cis_map_bento_empty_classroom_sub),
            stackHeader = stackSingleColumn,
            onClick = { onAction(MapUiAction.NavigateToEmptyClassrooms) },
            modifier = mod.testTag("map_bento_empty_classrooms")
        )
    }
    val clubsCard: @Composable (Modifier) -> Unit = { mod ->
        MapBentoTileCard(
            title = stringResource(R.string.cis_map_bento_clubs_title),
            badge = stringResource(
                R.string.cis_map_bento_clubs_badge,
                state.preferences.campusCommunityCatalog.clubs.size
            ),
            subtitle = stringResource(R.string.cis_map_bento_clubs_sub),
            stackHeader = stackSingleColumn,
            onClick = { onAction(MapUiAction.NavigateToCommunity) },
            modifier = mod.testTag("map_bento_clubs")
        )
    }
    val competitionsCard: @Composable (Modifier) -> Unit = { mod ->
        MapBentoTileCard(
            title = stringResource(R.string.cis_map_bento_competitions_title),
            badge = stringResource(
                R.string.cis_map_bento_competitions_badge,
                state.preferences.campusCommunityCatalog.competitions.size
            ),
            subtitle = stringResource(R.string.cis_map_bento_competitions_sub),
            stackHeader = stackSingleColumn,
            onClick = { onAction(MapUiAction.NavigateToCompetitions) },
            modifier = mod.testTag("map_bento_competitions")
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("map_bento_grid"),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
    ) {
        if (stackSingleColumn) {
            elecCard(Modifier.fillMaxWidth())
            emptyRoomCard(Modifier.fillMaxWidth())
            clubsCard(Modifier.fillMaxWidth())
            competitionsCard(Modifier.fillMaxWidth())
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
            ) {
                elecCard(Modifier.weight(1f))
                emptyRoomCard(Modifier.weight(1f))
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
            ) {
                clubsCard(Modifier.weight(1f))
                competitionsCard(Modifier.weight(1f))
            }
        }

        if (state.mapProviderAvailable) {
            MapTripTools(state.dayReplayEnabled, onAction)
        }

        // 校医院药品价格公示入口卡
        if (state.activeSchool.id == SchoolDirectory.HAUT_SCHOOL_ID) {
            MapFeatureBannerCard(
                title = stringResource(R.string.cis_map_entry_hospital_title),
                subtitle = stringResource(
                    R.string.cis_map_entry_hospital_sub,
                    CampusHospitalPharmacyCatalog.ITEMS.size,
                    CampusHospitalPharmacyCatalog.CONTRIBUTOR_HANDLE
                ),
                badge = stringResource(R.string.cis_map_entry_hospital_badge),
                stackContent = stackSingleColumn,
                onClick = { onAction(MapUiAction.SetHospitalPharmacyDialogVisible(true)) }
            )
        }

        if (!state.hasCampusMap) return@Column

        // 校园地点与建筑目录
        XPeachCard(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.cis_map_directory_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = stringResource(R.string.cis_map_directory_count, state.filteredBuildings.size),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(SpacingTokens.Md))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                XPeachFilterPill(
                    label = stringResource(R.string.cis_map_filter_all),
                    selected = state.selectedCategory == null,
                    compact = true,
                    onClick = { onAction(MapUiAction.SelectCategory(null)) }
                )
                for (category in CampusCategory.entries) {
                    XPeachFilterPill(
                        label = category.label,
                        selected = state.selectedCategory == category,
                        compact = true,
                        onClick = {
                            onAction(
                                MapUiAction.SelectCategory(
                                    if (state.selectedCategory == category) null else category
                                )
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(SpacingTokens.Md))

            if (state.filteredBuildings.isEmpty()) {
                CampusStateView(
                    state = CampusViewState.Empty(
                        title = stringResource(R.string.cis_map_search_empty_title),
                        description = stringResource(R.string.cis_map_search_empty_desc)
                    ),
                    compact = true
                )
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    state.filteredBuildings.forEachIndexed { idx, b ->
                        val gisInfo = if (state.isLianhuajieActive) HautOfficialGisClient.resolveFeatureIdForBuilding(b, state.gisDataset) else null
                        val hasIndoor = gisInfo != null && gisInfo.second >= 1
                        val accentColor = b.category.markerAccentColor(isDark)
                        if (idx > 0) {
                            XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)
                        }
                        val navigateToBuilding: (Float) -> Unit = { targetZoom ->
                            onAction(MapUiAction.SetSelectedBuilding(b))
                            onAction(MapUiAction.SelectIndoorRoom(null))
                            val (glat, glon) = CampusMapNavigator.wgs84ToGcj02(b.latitude, b.longitude)
                            onAction(MapUiAction.UpdateMapCenterLatGcj(glat))
                            onAction(MapUiAction.UpdateMapCenterLonGcj(glon))
                            onAction(MapUiAction.UpdateMapZoom(targetZoom))
                            onAction(MapUiAction.SetInAppNavigationActive(true))
                            onAction(MapUiAction.SetFullScreenMap(true))
                        }

                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = TouchTargetTokens.MinInteractive)
                                .clip(RoundedCornerShape(RadiusTokens.Md))
                                .testTag("map_directory_row_${b.id}")
                                .clickable(role = Role.Button) {
                                    navigateToBuilding(if (hasIndoor) 17.3f else 16.6f)
                                }
                                .padding(vertical = SpacingTokens.Sm),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                        ) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                            ) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                                ) {
                                    Text(
                                        text = b.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    XPeachStatusDotText(
                                        text = if (hasIndoor) "1-${gisInfo!!.second + 1}F" else b.category.label,
                                        dotColor = accentColor
                                    )
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                                ) {
                                    if (hasIndoor) {
                                        XPeachFilterPill(
                                            label = stringResource(R.string.cis_map_action_indoor_map_short),
                                            selected = false,
                                            compact = true,
                                            onClick = {
                                                onAction(MapUiAction.SetSelectedBuilding(b))
                                                onAction(MapUiAction.SelectIndoorRoom(null))
                                                onAction(MapUiAction.SetIndoorSecondaryMapVisible(true))
                                            }
                                        )
                                    }
                                    XPeachFilterPill(
                                        label = stringResource(R.string.cis_map_action_go_here),
                                        selected = state.selectedBuilding?.id == b.id,
                                        compact = true,
                                        onClick = { navigateToBuilding(16.8f) }
                                    )
                                }
                            }
                            if (b.description.isNotBlank()) {
                                Text(
                                    text = b.description,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MapBentoTileCard(
    title: String,
    badge: String,
    subtitle: String,
    stackHeader: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val a11y = stringResource(R.string.cis_map_a11y_bento_item, title, badge, subtitle)
    XPeachCard(
        modifier = modifier
            .heightIn(min = TouchTargetTokens.MinInteractive)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = a11y
            },
        contentPadding = PaddingValues(
            horizontal = SpacingTokens.CardInnerHorizontal,
            vertical = SpacingTokens.Lg
        ),
        onClick = onClick
    ) {
        if (stackHeader) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                XPeachStatusDotText(
                    text = badge,
                    dotColor = XPeachTheme.readablePrimary
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = SpacingTokens.Xs)
                )
                XPeachStatusDotText(
                    text = badge,
                    dotColor = XPeachTheme.readablePrimary
                )
            }
        }
        Spacer(modifier = Modifier.height(SpacingTokens.Xs))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MapFeatureBannerCard(
    title: String,
    subtitle: String,
    badge: String,
    stackContent: Boolean,
    onClick: () -> Unit
) {
    val a11y = stringResource(R.string.cis_map_a11y_bento_item, title, badge, subtitle)
    XPeachCard(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = TouchTargetTokens.MinInteractive)
            .semantics(mergeDescendants = true) {
                role = Role.Button
                contentDescription = a11y
            },
        contentPadding = PaddingValues(
            horizontal = SpacingTokens.CardInnerHorizontal,
            vertical = SpacingTokens.Lg
        ),
        onClick = onClick
    ) {
        if (stackContent) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                XPeachStatusDotText(text = badge, dotColor = XPeachTheme.readablePrimary)
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(end = SpacingTokens.Md)
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(SpacingTokens.Xxs))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                XPeachStatusDotText(text = badge, dotColor = XPeachTheme.readablePrimary)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MapTripTools(replayEnabled: Boolean, onAction: (MapUiAction) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    XPeachFilterPill(
        label = stringResource(if (expanded) R.string.cis_map_tools_collapse else R.string.cis_map_tools_expand),
        selected = expanded,
        onClick = { expanded = !expanded },
        modifier = Modifier.testTag("map_tools_toggle")
    )
    if (!expanded) return
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            CampusOutlinedButton(
                label = stringResource(R.string.cis_map_compare_commutes),
                onClick = { onAction(MapUiAction.OpenCommuteComparison) },
                modifier = Modifier.testTag("map_compare_commutes")
            )
            XPeachFilterPill(
                label = stringResource(if (replayEnabled) R.string.cis_map_disable_replay else R.string.cis_map_enable_replay),
                selected = replayEnabled,
                onClick = { onAction(MapUiAction.SetDayReplayEnabled(!replayEnabled)) },
                modifier = Modifier.testTag("map_replay_toggle")
            )
            if (replayEnabled) {
                CampusOutlinedButton(
                    label = stringResource(R.string.cis_map_entry_day_replay_title),
                    onClick = { onAction(MapUiAction.OpenDayReplay) },
                    modifier = Modifier.testTag("map_replay_open")
                )
            }
        }
        Spacer(Modifier.height(SpacingTokens.Sm))
        Text(
            text = stringResource(R.string.cis_map_replay_setting_detail),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
