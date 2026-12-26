package cn.edu.haut.campus.feature.map.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Navigation
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaButton as Button
import androidx.compose.material3.ButtonDefaults
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaFilledTonalButton as FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachGlassSurface
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.tokens.BorderTokens
import cn.edu.haut.campus.core.designsystem.tokens.ElevationTokens
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.location.GisBuildingFootprint
import cn.edu.haut.campus.core.location.GisIndoorRoom
import cn.edu.haut.campus.core.location.InAppNavigationPlan
import cn.edu.haut.campus.core.model.Building
import cn.edu.haut.campus.feature.map.R
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 全屏校园地图底部路线导航浮层面板。
 *
 * 严格使用 [XPeachGlassSurface] + [XPeachTheme.hudSurfaceColor]（锁定不透明度下限 >= 0.62f），
 * 修复旧版 `XPeachCard(surface.copy(0.97f))` 在低卡透明度壁纸下被误降至 `0.18f` 导致底图线条穿透文字的问题。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FloatingRouteBottomSheet(
    building: Building,
    plan: InAppNavigationPlan,
    isOfficialGisRoute: Boolean,
    activeFootprint: GisBuildingFootprint?,
    selectedIndoorRoom: GisIndoorRoom?,
    allBuildings: List<Building>,
    hasLiveGps: Boolean,
    deviceHeadingDegrees: Float?,
    manualOriginBuilding: Building?,
    inAppNavigationActive: Boolean,
    expandRouteSteps: Boolean,
    onToggleExpandSteps: () -> Unit,
    onOpenIndoorSecondaryMap: () -> Unit,
    onSelectOriginBuilding: (Building?) -> Unit,
    onToggleInAppNavigation: () -> Unit,
    onOpenOfficialWebGis: () -> Unit,
    onOpenExternalMap: () -> Unit,
    onOpenHospitalPharmacy: () -> Unit = {},
    indoorGuidance: String? = null,
    officialGisAvailable: Boolean = true
) {
    val stackActions = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val headingHint = remember(deviceHeadingDegrees, plan.bearingDegrees) {
        if (deviceHeadingDegrees == null) {
            "方向：${plan.compassDirectionLabel}"
        } else {
            var diff = (plan.bearingDegrees - deviceHeadingDegrees.roundToInt()) % 360
            if (diff > 180) diff -= 360
            if (diff < -180) diff += 360
            when {
                abs(diff) <= 22 -> "正对方向"
                diff > 22 -> "右转约 ${abs(diff)}°"
                else -> "左转约 ${abs(diff)}°"
            }
        }
    }

    val hasIndoorMap = activeFootprint?.hasIndoorFloors == true

    XPeachGlassSurface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("map_floating_route_sheet"),
        shape = RoundedCornerShape(RadiusTokens.Card),
        containerColor = XPeachTheme.hudSurfaceColor,
        shadowElevation = ElevationTokens.HudSurface,
        contentPadding = PaddingValues(SpacingTokens.CardInnerHorizontal)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 标题 + 元数据 FlowRow（含 ProvenanceBadge，不遮挡楼名与路线距离）
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    Text(
                        text = building.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .testTag("map_route_building_title")
                            .semantics { heading() }
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                    ) {
                        XPeachStatusDotText(
                            text = "${plan.estimatedWalkDistanceMeters}m · 约${plan.estimatedWalkMinutes}分钟",
                            dotColor = XPeachTheme.readablePrimary
                        )
                        ProvenanceBadge(
                            kind = if (isOfficialGisRoute) ProvenanceBadgeKind.OFFICIAL else ProvenanceBadgeKind.ESTIMATED,
                            compact = true,
                            modifier = Modifier.testTag("map_route_provenance_badge")
                        )
                    }
                    Text(
                        text = buildString {
                            append("${plan.originLabel} → ${building.shortName}")
                            if (selectedIndoorRoom != null) {
                                append(" (${selectedIndoorRoom.floorLabel} · ${selectedIndoorRoom.name})")
                            }
                            append(" · $headingHint")
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = XPeachTheme.readablePrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                XPeachFilterPill(
                    label = stringResource(
                        if (expandRouteSteps) R.string.cis_map_action_collapse else R.string.cis_map_action_details
                    ),
                    selected = expandRouteSteps,
                    compact = true,
                    onClick = onToggleExpandSteps
                )
            }

            if (indoorGuidance != null) {
                Text(
                    text = indoorGuidance, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("map_confirmed_indoor_guidance")
                )
            }

            // 二级室内地图入口条（>= 48dp 触控热区）
            if (hasIndoorMap) {
                Spacer(modifier = Modifier.height(SpacingTokens.Md))
                val indoorText = if (selectedIndoorRoom != null) {
                    stringResource(
                        R.string.cis_map_route_indoor_selected,
                        selectedIndoorRoom.floorLabel,
                        selectedIndoorRoom.name
                    )
                } else {
                    stringResource(
                        R.string.cis_map_route_indoor_available,
                        building.shortName,
                        activeFootprint!!.maxLevelIndex + 1
                    )
                }
                Surface(
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    color = XPeachTheme.primaryAccentCardColor,
                    border = BorderStroke(
                        BorderTokens.Fresh,
                        XPeachTheme.readablePrimary.copy(alpha = 0.36f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = TouchTargetTokens.MinInteractive)
                        .testTag("map_route_indoor_shortcut")
                        .semantics(mergeDescendants = true) { role = Role.Button }
                        .clickable(role = Role.Button, onClick = onOpenIndoorSecondaryMap)
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = SpacingTokens.Lg,
                            vertical = SpacingTokens.Regular
                        ),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Layers,
                                contentDescription = null,
                                tint = XPeachTheme.readablePrimary,
                                modifier = Modifier.size(SizeTokens.IconSm)
                            )
                            Text(
                                text = indoorText,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = XPeachTheme.readablePrimary,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = stringResource(R.string.cis_map_route_view_chevron),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = XPeachTheme.readablePrimary
                        )
                    }
                }
            }

            // 校医院药品价格公示快捷入口（>= 48dp 触控热区）
            if (officialGisAvailable && (building.id == "b_hospital" || building.name.contains("校医院"))) {
                Spacer(modifier = Modifier.height(SpacingTokens.Md))
                Surface(
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    color = XPeachTheme.primaryAccentCardColor,
                    border = BorderStroke(
                        BorderTokens.Fresh,
                        XPeachTheme.readablePrimary.copy(alpha = 0.36f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = TouchTargetTokens.MinInteractive)
                        .semantics(mergeDescendants = true) { role = Role.Button }
                        .clickable(role = Role.Button, onClick = onOpenHospitalPharmacy)
                ) {
                    Row(
                        modifier = Modifier.padding(
                            horizontal = SpacingTokens.Lg,
                            vertical = SpacingTokens.Regular
                        ),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = stringResource(R.string.cis_map_route_hospital_shortcut),
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = XPeachTheme.readablePrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = stringResource(R.string.cis_map_route_hospital_chevron),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = XPeachTheme.readablePrimary
                        )
                    }
                }
            }

            if (expandRouteSteps) {
                Spacer(modifier = Modifier.height(SpacingTokens.Regular))

                val officialDesc = activeFootprint?.description?.takeIf { it.isNotBlank() } ?: building.description
                if (officialDesc.isNotBlank()) {
                    Text(
                        text = officialDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(SpacingTokens.Md))
                }

                // 起点快速切换
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.cis_map_origin_prefix),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false
                    )
                    XPeachFilterPill(
                        label = stringResource(
                            if (hasLiveGps) R.string.cis_map_origin_my_location else R.string.cis_map_origin_south_gate
                        ),
                        selected = manualOriginBuilding == null,
                        compact = true,
                        onClick = { onSelectOriginBuilding(null) }
                    )
                    for (b in allBuildings.filter { it.id != building.id }) {
                        XPeachFilterPill(
                            label = b.shortName,
                            selected = manualOriginBuilding?.id == b.id,
                            compact = true,
                            onClick = { onSelectOriginBuilding(b) }
                        )
                    }
                }

                XPeachInsetDivider(verticalPadding = SpacingTokens.Sm)

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = TouchTargetTokens.MetricChartHeight)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    for (step in plan.steps) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(SizeTokens.Size20)
                                    .clip(CircleShape)
                                    .background(XPeachTheme.primaryAccentCardColor),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "${step.stepIndex}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = XPeachTheme.readablePrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(modifier = Modifier.width(SpacingTokens.Md))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = step.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = step.detail,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${step.distanceMeters}m",
                                style = MaterialTheme.typography.labelMedium,
                                color = XPeachTheme.readablePrimary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(SpacingTokens.Regular))

            // 底部 3 个主/次操作按钮：统一 >= 48dp，200% 字号自动纵向堆叠
            val routeToggleLabel = stringResource(
                if (inAppNavigationActive) R.string.cis_map_action_hide_route else R.string.cis_map_action_show_route
            )
            val secondaryLabel = stringResource(
                if (hasIndoorMap) R.string.cis_map_action_indoor_plan else R.string.cis_map_action_web_map
            )
            val secondaryIcon = if (hasIndoorMap) Icons.Default.Layers else Icons.Default.LocationOn
            val secondaryClick = if (hasIndoorMap) onOpenIndoorSecondaryMap else onOpenOfficialWebGis
            val externalLabel = stringResource(R.string.cis_map_action_amap_walk)

            if (stackActions) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                ) {
                    CampusPrimaryButton(
                        label = routeToggleLabel,
                        leadingIcon = Icons.Default.Navigation,
                        onClick = onToggleInAppNavigation,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (hasIndoorMap || officialGisAvailable) {
                        CampusTonalButton(
                            label = secondaryLabel,
                            leadingIcon = secondaryIcon,
                            onClick = secondaryClick,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    CampusTonalButton(
                        label = externalLabel,
                        leadingIcon = Icons.AutoMirrored.Filled.OpenInNew,
                        onClick = onOpenExternalMap,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else {
                val buttonShape = RoundedCornerShape(
                    if (XPeachTheme.isLiquidGlass) RadiusTokens.Pill else RadiusTokens.Control
                )
                val compactPadding = PaddingValues(
                    horizontal = SpacingTokens.Sm,
                    vertical = SpacingTokens.ButtonVertical
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Button(
                        onClick = onToggleInAppNavigation,
                        shape = buttonShape,
                        contentPadding = compactPadding,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = TouchTargetTokens.ActionButtonMinHeight)
                    ) {
                        Text(
                            text = routeToggleLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (hasIndoorMap || officialGisAvailable) {
                        FilledTonalButton(
                            onClick = secondaryClick,
                            shape = buttonShape,
                            contentPadding = compactPadding,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = TouchTargetTokens.ActionButtonMinHeight)
                        ) {
                            Text(
                                text = secondaryLabel,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    FilledTonalButton(
                        onClick = onOpenExternalMap,
                        shape = buttonShape,
                        contentPadding = compactPadding,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = TouchTargetTokens.ActionButtonMinHeight)
                    ) {
                        Text(
                            text = externalLabel,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}
