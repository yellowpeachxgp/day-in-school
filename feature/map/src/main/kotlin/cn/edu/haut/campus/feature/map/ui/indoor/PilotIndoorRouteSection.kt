package cn.edu.haut.campus.feature.map.ui.indoor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.campusgraph.IndoorGraphNode
import cn.edu.haut.campus.core.campusgraph.IndoorRouteStep
import cn.edu.haut.campus.core.campusgraph.IndoorRouteStepKind
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.components.CampusStateView
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusViewState
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.toProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.location.GisIndoorRoom
import cn.edu.haut.campus.feature.map.R

/**
 * W6-03 / N-11 试点室内路网区块：
 * - D1 红线：始终使用 [ProvenanceBadge]（[ProvenanceBadgeKind.UNVERIFIED]）诚实标示未现场核验的室内拓扑，
 *   禁止裸显英文 `"UNVERIFIED"`；
 * - 完整适配浅色、深色、Liquid Glass、200% 大字号（`FlowRow` 自动折行）与 ReducedMotion 静态加载；
 * - 全部起点切换与操作控件触控热区 >= 48dp。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PilotIndoorRouteSection(
    load: PilotIndoorGraphLoad,
    selectedRoom: GisIndoorRoom?,
    targetNode: IndoorGraphNode?,
    manualStartNode: IndoorGraphNode?,
    route: PilotRoutePresentation?,
    onUseOutdoorStart: () -> Unit,
    onUseEntranceStart: (String) -> Unit,
    onSetSelectedRoomAsStart: () -> Unit,
    modifier: Modifier = Modifier,
    stateOverride: CampusViewState? = null,
    options: PilotRouteOptions = PilotRouteOptions(),
    onOptionsChanged: (PilotRouteOptions) -> Unit = {},
    needsStart: Boolean = false
) {
    val provenanceKind = load.graph?.verificationLevel?.toProvenanceBadgeKind()
        ?: ProvenanceBadgeKind.UNVERIFIED
    var expandAllSteps by remember(route) { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .testTag("pilot_indoor_route_section")
            .semantics { isTraversalGroup = true },
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
    ) {
        // 标题 + D1 未核验来源徽章（FlowRow 自动折行，200% 字号不重叠、不挤压）
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            Text(
                text = stringResource(R.string.cis_indoor_pilot_title),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .testTag("pilot_indoor_section_title")
                    .semantics { heading() }
            )
            ProvenanceBadge(
                kind = provenanceKind,
                compact = true,
                detailHint = stringResource(R.string.cis_indoor_pilot_unverified_detail),
                modifier = Modifier.testTag("pilot_indoor_provenance_badge")
            )
        }

        val resolvedState = stateOverride ?: when {
            load.loading -> CampusViewState.Loading(
                title = stringResource(R.string.cis_indoor_pilot_loading_title),
                description = stringResource(R.string.cis_indoor_pilot_loading_desc),
                progress = MotionTokens.ReducedMotionStaticLoadingProgress
            )
            load.error != null -> CampusViewState.Error(
                title = stringResource(R.string.cis_indoor_pilot_error_title),
                description = load.error,
                retryable = false
            )
            else -> CampusViewState.Content
        }

        CampusStateContainer(
            state = resolvedState,
            compact = true,
            overlayContentOnPartialAndStale = true,
            overlayContentOnOffline = (resolvedState as? CampusViewState.Offline)?.hasCachedContent == true
        ) {
            val graph = load.graph ?: return@CampusStateContainer
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                Text(
                    text = stringResource(R.string.cis_indoor_pilot_disclaimer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // 起点选择与设为起点操作区（FlowRow 支持 200% 字号换行，每项 >= 48dp 热区）
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    PilotStartPill(
                        label = stringResource(R.string.cis_indoor_pilot_start_outdoor),
                        selected = manualStartNode == null,
                        onClick = onUseOutdoorStart,
                        modifier = Modifier.testTag("pilot_start_outdoor")
                    )
                    graph.entrances().forEach { entrance ->
                        PilotStartPill(
                            label = entrance.title.substringBefore("（"),
                            selected = manualStartNode?.id == entrance.id,
                            onClick = { onUseEntranceStart(entrance.id) },
                            modifier = Modifier.testTag("pilot_start_${entrance.id}")
                        )
                    }
                    if (selectedRoom != null) {
                        CampusOutlinedButton(
                            label = stringResource(R.string.cis_indoor_pilot_action_set_start),
                            enabled = targetNode != null,
                            contentDescription = stringResource(R.string.cis_indoor_pilot_a11y_set_start),
                            onClick = onSetSelectedRoomAsStart,
                            modifier = Modifier.testTag("pilot_set_room_as_start_btn")
                        )
                    }
                }

                var showOptions by remember { mutableStateOf(false) }
                CampusTextButton(
                    label = stringResource(R.string.cis_indoor_route_options),
                    onClick = { showOptions = !showOptions },
                    modifier = Modifier.testTag("pilot_route_options")
                )
                if (showOptions) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        graph.entrances().forEach { entrance ->
                            val closed = entrance.id in options.closedEntrances
                            PilotStartPill(
                                label = stringResource(R.string.cis_indoor_skip_entrance, entrance.title.substringBefore("（")),
                                selected = closed,
                                modifier = Modifier.testTag("pilot_skip_${entrance.id}"),
                                onClick = {
                                    val ids = options.closedEntrances
                                    onOptionsChanged(options.copy(closedEntrances = if (closed) ids - entrance.id else ids + entrance.id))
                                }
                            )
                        }
                        PilotStartPill(
                            label = stringResource(R.string.cis_indoor_skip_elevators),
                            selected = options.skipElevators,
                            modifier = Modifier.testTag("pilot_skip_elevators"),
                            onClick = { onOptionsChanged(options.copy(skipElevators = !options.skipElevators)) }
                        )
                        PilotStartPill(
                            label = stringResource(R.string.cis_indoor_skip_stairs),
                            selected = options.skipStairs,
                            modifier = Modifier.testTag("pilot_skip_stairs"),
                            onClick = { onOptionsChanged(options.copy(skipStairs = !options.skipStairs)) }
                        )
                    }
                }

                if (selectedRoom != null && targetNode == null && route == null) {
                    CampusStateView(
                        state = CampusViewState.Partial(
                            title = stringResource(R.string.cis_indoor_pilot_unmapped_title),
                            description = stringResource(R.string.cis_indoor_pilot_unmapped_desc),
                            provenanceKind = ProvenanceBadgeKind.UNVERIFIED
                        ),
                        compact = true
                    )
                }

                if (route != null) {
                    val summaryText = buildString {
                        append(
                            stringResource(
                                R.string.cis_indoor_pilot_route_summary,
                                route.startLabel,
                                route.totalDistanceMeters,
                                route.estimatedWalkMinutes
                            )
                        )
                        if (route.floorSwitches > 0) {
                            append(stringResource(R.string.cis_indoor_pilot_route_floor_switches, route.floorSwitches))
                        }
                        route.entranceTitle?.let {
                            append(stringResource(R.string.cis_indoor_pilot_route_entrance, it))
                        }
                    }

                    XPeachWell(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pilot_indoor_route_card"),
                        contentPadding = PaddingValues(SpacingTokens.WellPadding)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                        ) {
                            Text(
                                text = summaryText,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis
                            )

                            val visibleSteps = if (expandAllSteps) route.steps else route.steps.take(4)
                            visibleSteps.forEachIndexed { index, step ->
                                PilotRouteStepRow(index = index + 1, step = step)
                            }

                            if (route.steps.size > 4) {
                                val hiddenCount = route.steps.size - 4
                                CampusTextButton(
                                    label = if (expandAllSteps) {
                                        stringResource(R.string.cis_indoor_pilot_more_steps_collapse)
                                    } else {
                                        stringResource(R.string.cis_indoor_pilot_more_steps_expand, hiddenCount)
                                    },
                                    onClick = { expandAllSteps = !expandAllSteps },
                                    modifier = Modifier.testTag("pilot_toggle_more_steps_btn")
                                )
                            }
                        }
                    }
                } else if (targetNode != null) {
                    CampusStateView(
                        state = CampusViewState.Error(
                            title = stringResource(
                                if (needsStart) R.string.cis_indoor_choose_start else R.string.cis_indoor_pilot_no_route_title
                            ),
                            description = stringResource(
                                if (needsStart) R.string.cis_indoor_choose_start_desc else R.string.cis_indoor_pilot_no_route_desc
                            ),
                            retryable = false
                        ),
                        compact = true
                    )
                }
            }
        }
    }
}

@Composable
private fun PilotStartPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    XPeachFilterPill(
        label = label,
        selected = selected,
        onClick = onClick,
        modifier = modifier.defaultMinSize(
            minWidth = TouchTargetTokens.MinInteractive,
            minHeight = TouchTargetTokens.MinInteractive
        )
    )
}

@Composable
private fun PilotRouteStepRow(
    index: Int,
    step: IndoorRouteStep
) {
    val badgeText = when (step.kind) {
        IndoorRouteStepKind.OUTDOOR_APPROACH -> stringResource(R.string.cis_indoor_pilot_step_badge_outdoor)
        IndoorRouteStepKind.WALK -> stringResource(R.string.cis_indoor_pilot_step_badge_walk)
        IndoorRouteStepKind.STAIRS -> stringResource(R.string.cis_indoor_pilot_step_badge_stairs)
        IndoorRouteStepKind.ELEVATOR -> stringResource(R.string.cis_indoor_pilot_step_badge_elevator)
        IndoorRouteStepKind.ARRIVAL -> stringResource(R.string.cis_indoor_pilot_step_badge_arrival)
    }
    val kindSpoken = when (step.kind) {
        IndoorRouteStepKind.OUTDOOR_APPROACH -> stringResource(R.string.cis_indoor_pilot_step_kind_outdoor)
        IndoorRouteStepKind.WALK -> stringResource(R.string.cis_indoor_pilot_step_kind_walk)
        IndoorRouteStepKind.STAIRS -> stringResource(R.string.cis_indoor_pilot_step_kind_stairs)
        IndoorRouteStepKind.ELEVATOR -> stringResource(R.string.cis_indoor_pilot_step_kind_elevator)
        IndoorRouteStepKind.ARRIVAL -> stringResource(R.string.cis_indoor_pilot_step_kind_arrival)
    }
    val unverifiedDisplayLabel = stringResource(cn.edu.haut.campus.core.designsystem.R.string.cis_ds_provenance_unverified_label)
    val localizedDetail = step.detail.replace("UNVERIFIED", unverifiedDisplayLabel)
    val stepA11y = stringResource(
        R.string.cis_indoor_pilot_a11y_step,
        index,
        kindSpoken,
        step.title,
        localizedDetail
    )
    val badgeBg = when (step.kind) {
        IndoorRouteStepKind.STAIRS,
        IndoorRouteStepKind.ELEVATOR -> XPeachTheme.warnContainer
        IndoorRouteStepKind.ARRIVAL -> XPeachTheme.successContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val badgeFg = when (step.kind) {
        IndoorRouteStepKind.STAIRS,
        IndoorRouteStepKind.ELEVATOR -> XPeachTheme.onWarnContainer
        IndoorRouteStepKind.ARRIVAL -> XPeachTheme.onSuccessContainer
        else -> XPeachTheme.readablePrimary
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = stepA11y
            },
        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .padding(top = SpacingTokens.Hairline)
                .defaultMinSize(minWidth = SizeTokens.Size24, minHeight = SizeTokens.Size24)
                .clip(RoundedCornerShape(RadiusTokens.Xs))
                .background(badgeBg)
                .padding(horizontal = SpacingTokens.Sm, vertical = SpacingTokens.Xxs),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = badgeText,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = badgeFg,
                maxLines = 1,
                softWrap = false
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
        ) {
            Text(
                text = step.title,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = localizedDetail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
