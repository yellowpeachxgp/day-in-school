package cn.edu.haut.campus.feature.map.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ZoomOutMap
import androidx.compose.material3.Icon
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusStateAction
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.domain.SchoolDirectory
import cn.edu.haut.campus.core.model.CapabilityState
import cn.edu.haut.campus.feature.map.R
import cn.edu.haut.campus.feature.map.state.MapUiAction
import cn.edu.haut.campus.feature.map.state.MapUiState
import kotlin.math.roundToInt

/**
 * 校园地图默认一体化概览页（校园生活 + 地图预览 + 建筑搜索与目录）。
 *
 * - 根容器使用 [XPeachTheme.pageContainerBackground]，不遮挡柔雾/液态底幕；
 * - 接入 [CampusStateContainer] 完整支持阶段 N 10 态矩阵预览；
 * - 底部统一预留 `navigationBarsPadding() + FloatingDockClearance`。
 */
@Composable
internal fun MapOverviewHubScreen(
    state: MapUiState,
    onAction: (MapUiAction) -> Unit,
    stateOverride: CampusViewState? = null
) {
    val activeSchool = state.activeSchool
    val detectedCampus = state.detectedCampus
    val isLianhuajieActive = state.isLianhuajieActive
    val isLargeFont = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
            .testTag("map_overview_root")
    ) {
        XPeachTopBar(
            title = stringResource(R.string.cis_map_overview_title),
            subtitle = if (state.hasCampusMap) "${activeSchool.displayName} · ${detectedCampus.campusName}"
                else activeSchool.displayName,
            badgeText = if (isLargeFont || !state.hasCampusMap) null else detectedCampus.source.label,
            actions = {
                if (isLianhuajieActive && !isLargeFont) {
                    XPeachFilterPill(
                        label = stringResource(R.string.cis_map_action_web_map),
                        selected = false,
                        onClick = { onAction(MapUiAction.SetOfficialWebGisDialogVisible(true)) }
                    )
                }
                if (state.hasCampusMap) {
                    XPeachIconButton(
                        icon = Icons.Default.ZoomOutMap,
                        contentDescription = stringResource(R.string.cis_map_action_expand_fullscreen),
                        onClick = { onAction(MapUiAction.SetFullScreenMap(true)) }
                    )
                }
            }
        )

        var isPreviewMapTouching by remember { mutableStateOf(false) }

        val resolvedState = stateOverride ?: CampusViewState.Content
        val isBlockingTier1 = resolvedState !is CampusViewState.Content &&
            resolvedState !is CampusViewState.Partial &&
            resolvedState !is CampusViewState.Stale &&
            !(resolvedState is CampusViewState.Offline && resolvedState.hasCachedContent)

        if (isBlockingTier1) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Xxxl),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    CampusStateView(state = resolvedState)
                    Spacer(
                        modifier = Modifier
                            .navigationBarsPadding()
                            .height(SpacingTokens.FloatingDockClearance)
                    )
                }
            }
            return@Column
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState(), enabled = !isPreviewMapTouching)
                .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
        ) {
            CampusStateContainer(
                state = resolvedState,
                overlayContentOnPartialAndStale = true,
                overlayContentOnOffline = true
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
                ) {
                    if (detectedCampus.isLowAccuracyGps) {
                        XPeachWell(
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(
                                horizontal = SpacingTokens.Lg,
                                vertical = SpacingTokens.Md
                            )
                        ) {
                            Text(
                                text = stringResource(
                                    R.string.cis_map_low_gps_notice,
                                    detectedCampus.gpsAccuracyMeters?.roundToInt() ?: 100
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // 0. 统一教室/实验室/楼宇搜索与校区切换卡片
                    MapOverviewSearchAndCampusCard(state = state, onAction = onAction)

                    if (!state.hasCampusMap) {
                        CampusStateView(
                            state = CampusViewState.Unsupported(
                                title = stringResource(R.string.cis_map_unsupported_title),
                                description = stringResource(R.string.cis_map_unsupported_desc),
                                capabilityState = CapabilityState.UNSUPPORTED,
                                primaryAction = CampusStateAction(
                                    label = stringResource(R.string.cis_map_action_switch_school),
                                    onClick = { onAction(MapUiAction.NavigateToSchoolCenter) }
                                )
                            ),
                            compact = true
                        )
                    }

                    if (state.hasCampusMap) {
                        // 1. 交互式校园室外地图预览卡片
                        MapOverviewPreviewMapCard(
                            state = state,
                            onAction = onAction,
                            onTouchActiveChange = { isPreviewMapTouching = it }
                        )

                    }
                    // 2 & 3. Bento 矩阵、快捷入口与校园地点目录
                    MapOverviewDirectorySection(state = state, onAction = onAction)
                }
            }

            Spacer(
                modifier = Modifier
                    .navigationBarsPadding()
                    .height(SpacingTokens.FloatingDockClearance)
                    .testTag("map_overview_dock_clearance")
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MapOverviewSearchAndCampusCard(
    state: MapUiState,
    onAction: (MapUiAction) -> Unit
) {
    XPeachCard(
        modifier = Modifier.fillMaxWidth(),
        contentPadding = PaddingValues(SpacingTokens.CardInnerHorizontal)
    ) {
        if (state.hasCampusMap) {
            OutlinedTextField(
                value = state.searchQuery,
                onValueChange = { onAction(MapUiAction.UpdateSearchQuery(it)) },
                placeholder = {
                    Text(
                        text = stringResource(R.string.cis_map_search_placeholder_overview),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        modifier = Modifier.size(SizeTokens.IconMd)
                    )
                },
                trailingIcon = {
                    if (state.searchQuery.isNotBlank()) {
                        IconButton(
                            onClick = {
                                onAction(MapUiAction.UpdateSearchQuery(""))
                                onAction(MapUiAction.SelectIndoorRoom(null))
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = stringResource(R.string.cis_map_action_clear),
                                modifier = Modifier.size(SizeTokens.IconSm)
                            )
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(RadiusTokens.LiquidWell),
                modifier = Modifier.fillMaxWidth()
            )

            if (state.searchQuery.isNotBlank() && state.officialSearchResults.isNotEmpty()) {
                Spacer(modifier = Modifier.height(SpacingTokens.Md))
                val displayedSearchResults = state.officialSearchResults.take(6)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = SizeTokens.Size96 * 2 + SpacingTokens.Lg)
                        .verticalScroll(rememberScrollState())
                ) {
                    displayedSearchResults.forEachIndexed { idx, item ->
                        if (idx > 0) {
                            XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = TouchTargetTokens.MinInteractive)
                                .clip(RoundedCornerShape(RadiusTokens.Md))
                                .clickable(role = Role.Button) {
                                    onAction(MapUiAction.SelectGisSearchResult(item, item.isIndoorRoom))
                                    if (!item.isIndoorRoom) {
                                        onAction(MapUiAction.SetFullScreenMap(true))
                                    }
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
                                        text = item.name,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    item.floorLabel?.let { floorLabel ->
                                        XPeachStatusDotText(
                                            text = floorLabel,
                                            dotColor = XPeachTheme.readablePrimary
                                        )
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                                ) {
                                    if (item.isIndoorRoom) {
                                        XPeachFilterPill(
                                            label = stringResource(R.string.cis_map_action_indoor_plan),
                                            selected = true,
                                            compact = true,
                                            onClick = { onAction(MapUiAction.SelectGisSearchResult(item, true)) }
                                        )
                                    }
                                    XPeachFilterPill(
                                        label = stringResource(
                                            if (item.isIndoorRoom) R.string.cis_map_action_outdoor_route
                                            else R.string.cis_map_action_view_location
                                        ),
                                        selected = !item.isIndoorRoom,
                                        compact = true,
                                        onClick = {
                                            onAction(MapUiAction.SelectGisSearchResult(item, false))
                                            onAction(MapUiAction.SetFullScreenMap(true))
                                        }
                                    )
                                }
                            }
                            Text(
                                text = item.subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(SpacingTokens.Regular))
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (state.hasCampusMap) {
                XPeachFilterPill(
                    label = stringResource(R.string.cis_map_action_auto_detect),
                    selected = state.selectedCampusPreferenceId == "auto",
                    onClick = { onAction(MapUiAction.SelectCampus("auto")) }
                )
            }
            if (state.mapProviderAvailable) {
                XPeachFilterPill(
                    label = stringResource(R.string.cis_map_campus_lianhuajie_full),
                    selected = state.selectedCampusPreferenceId == SchoolDirectory.HAUT_LIANHUAJIE_CAMPUS_ID.value,
                    onClick = { onAction(MapUiAction.SelectCampus(SchoolDirectory.HAUT_LIANHUAJIE_CAMPUS_ID.value)) }
                )
                XPeachFilterPill(
                    label = stringResource(R.string.cis_map_campus_songshanlu_full),
                    selected = state.selectedCampusPreferenceId == SchoolDirectory.HAUT_SONGSHANLU_CAMPUS_ID.value,
                    onClick = { onAction(MapUiAction.SelectCampus(SchoolDirectory.HAUT_SONGSHANLU_CAMPUS_ID.value)) }
                )
            }
            for (zone in state.customZones) {
                XPeachFilterPill(
                    label = zone.campusName,
                    selected = state.selectedCampusPreferenceId == zone.campusId,
                    onClick = { onAction(MapUiAction.SelectCampus(zone.campusId)) }
                )
            }
            XPeachFilterPill(
                label = stringResource(R.string.cis_map_action_add_custom_zone),
                selected = state.isDrawingZoneMode,
                onClick = { onAction(MapUiAction.StartCustomZoneDrawing) }
            )
            XPeachFilterPill(
                label = stringResource(R.string.cis_map_action_import_share),
                selected = false,
                onClick = {
                    onAction(MapUiAction.SetZoneAdaptationFeedback(null))
                    onAction(MapUiAction.UpdateZoneAdaptationJsonInput(""))
                    onAction(MapUiAction.SetZoneImportExportVisible(true))
                }
            )
        }
    }
}
