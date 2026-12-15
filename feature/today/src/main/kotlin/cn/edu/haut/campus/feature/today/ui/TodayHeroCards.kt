package cn.edu.haut.campus.feature.today.ui

import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TodayExpressPickupHeroCard(
    pendingPickups: List<cn.edu.haut.campus.core.database.ParcelItemEntity>,
    onMarkPickedUp: (String) -> Unit,
    onMarkStationAllPickedUp: (String) -> Unit,
    onSyncParcels: () -> Unit,
    onOpenParcelHub: () -> Unit
) {
    val isLargeFont = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    val groupedByStation = remember(pendingPickups) {
        pendingPickups.groupBy {
            it.stationName.cleanUiText() ?: "快递驿站"
        }
    }

    XPeachCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = XPeachTheme.primaryAccentCardColor,
        borderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.42f),
        contentPadding = PaddingValues(horizontal = SpacingTokens.CardInnerHorizontal, vertical = SpacingTokens.Lg)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    XPeachStatusBadge(
                        text = "待取 ${pendingPickups.size} 件",
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                    Text(
                        text = "待取快递",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                ) {
                    XPeachFilterPill(
                        label = "同步",
                        selected = false,
                        compact = true,
                        onClick = onSyncParcels
                    )
                    XPeachFilterPill(
                        label = "全部快递",
                        selected = true,
                        compact = true,
                        onClick = onOpenParcelHub
                    )
                }
            }

            groupedByStation.entries.forEachIndexed { stationIdx, (stationName, stationParcels) ->
                if (stationIdx > 0) {
                    XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)
                }
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                    ) {
                        Text(
                            text = "📍 $stationName (${stationParcels.size}件)",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = XPeachTheme.readablePrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (stationParcels.size > 1 && stationParcels.first().stationName.cleanUiText() != null) {
                            XPeachFilterPill(
                                label = "全部已取",
                                selected = false,
                                compact = true,
                                onClick = { onMarkStationAllPickedUp(stationName) }
                            )
                        }
                    }

                    stationParcels.take(4).forEachIndexed { parcelIdx, parcel ->
                        if (parcelIdx > 0) {
                            XPeachInsetDivider(verticalPadding = SpacingTokens.Xxs)
                        }
                        val carrier = parcel.carrierName.cleanUiText() ?: "快递"
                        val desc = parcel.itemTitle.cleanUiText()
                            ?: "尾号 ${parcel.trackingNumber.takeLast(6)}"
                        if (isLargeFont) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                                    .clip(RoundedCornerShape(RadiusTokens.Md))
                                    .clickable(role = Role.Button, onClick = onOpenParcelHub)
                                    .padding(vertical = SpacingTokens.Xs),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                            ) {
                                Text(
                                    text = parcel.pickupCode.cleanUiText() ?: "暂未出码",
                                    style = MaterialTheme.typography.headlineMedium.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = XPeachTheme.readablePrimary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "$carrier · $desc",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                XPeachFilterPill(
                                    label = "已取件",
                                    selected = true,
                                    compact = true,
                                    onClick = { onMarkPickedUp(parcel.id) }
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                                    .clip(RoundedCornerShape(RadiusTokens.Md))
                                    .clickable(role = Role.Button, onClick = onOpenParcelHub)
                                    .padding(vertical = SpacingTokens.Xs),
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
                                        text = parcel.pickupCode.cleanUiText() ?: "暂未出码",
                                        style = MaterialTheme.typography.headlineMedium.copy(
                                            fontFamily = FontFamily.Monospace,
                                            fontWeight = FontWeight.Bold
                                        ),
                                        color = XPeachTheme.readablePrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$carrier · $desc",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                XPeachFilterPill(
                                    label = "已取件",
                                    selected = true,
                                    compact = true,
                                    onClick = { onMarkPickedUp(parcel.id) }
                                )
                            }
                        }
                    }

                    if (stationParcels.size > 4) {
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = TouchTargetTokens.MinInteractive)
                                .clip(RoundedCornerShape(RadiusTokens.Sm))
                                .clickable(role = Role.Button, onClick = onOpenParcelHub),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Text(
                                text = "其余 ${stationParcels.size - 4} 件 ›",
                                style = MaterialTheme.typography.labelSmall,
                                color = XPeachTheme.readablePrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TodayLibrarySeatDynamicCard(
    activePlans: List<cn.edu.haut.campus.core.database.LibraryBookingPlanEntity>,
    onOpenLibrarySeats: () -> Unit,
    stoppingSeatPlanId: String?,
    onStopDelegation: (cn.edu.haut.campus.core.database.LibraryBookingPlanEntity) -> Unit
) {
    val isLargeFont = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold
    XPeachCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = XPeachTheme.secondaryAccentCardColor,
        borderColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.40f),
        contentPadding = PaddingValues(horizontal = SpacingTokens.CardInnerHorizontal, vertical = SpacingTokens.Lg)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    XPeachStatusBadge(
                        text = when {
                            stoppingSeatPlanId != null -> "停止处理中"
                            activePlans.any { it.externalBookingId?.startsWith("haut_mock_") == true } -> "含模拟记录"
                            activePlans.any { it.status in setOf("CONFIRMED", "DELEGATION_STOPPED_SCHOOL_CONFIRMED") } -> "已预约"
                            activePlans.any { it.status in setOf("RESULT_UNKNOWN", "DELEGATION_STOPPED_RESULT_UNKNOWN", "CANCEL_RESULT_UNKNOWN") } -> "待核实"
                            activePlans.any { it.status == "NEEDS_RECONFIRMATION" } -> "待确认授权"
                            else -> "待预约"
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary
                    )
                    Text(
                        text = "座位预约",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.semantics { heading() }
                    )
                }
                XPeachFilterPill(
                    label = "选座",
                    selected = false,
                    compact = true,
                    onClick = onOpenLibrarySeats
                )
            }

            activePlans.take(2).forEachIndexed { idx, plan ->
                XPeachInsetDivider(verticalPadding = if (idx == 0) SpacingTokens.Xs else SpacingTokens.Sm)
                val cleanArea = plan.preferredAreaName.cleanUiText() ?: "自习区"
                val firstSeat = plan.preferredSeatLabel.cleanUiText().orEmpty().split(",")
                    .map { it.trim() }
                    .firstOrNull { it.isNotEmpty() } ?: "自动选座"
                val statusLabel = if (stoppingSeatPlanId == plan.id || plan.fireStatus == "STOP_PROCESSING") {
                    "停止处理中"
                } else if (plan.externalBookingId?.startsWith("haut_mock_") == true) {
                    "模拟预约记录"
                } else when (plan.status) {
                    "CONFIRMED" -> "预约成功"
                    "DELEGATION_STOPPED_SCHOOL_CONFIRMED" -> "委托已停 · 学校预约已成功"
                    "RESULT_UNKNOWN", "DELEGATION_STOPPED_RESULT_UNKNOWN" -> "结果待核对"
                    "CANCEL_RESULT_UNKNOWN" -> "退座结果待核对"
                    "NEEDS_RECONFIRMATION" -> "需重新确认授权"
                    "EXECUTING" -> "正在执行"
                    "FINAL_CHECK_OK" -> "即将预约"
                    "PRECHECK_OK" -> "等待预约"
                    else -> "已设定时预约"
                }
                val engineLabel = if (plan.executionMode == "CLOUD_HOSTED") {
                    "云端预约"
                } else {
                    "本机预约"
                }
                val isExecutingInFlight = plan.status == "EXECUTING" || plan.fireStatus.startsWith("DISPATCH_INTENT")
                val canStopDelegationFromCard = stoppingSeatPlanId == null &&
                    plan.status in setOf("ARMED", "PRECHECK_OK", "FINAL_CHECK_OK", "EXECUTING", "NEEDS_RECONFIRMATION")

                if (isLargeFont) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        Text(
                            text = "$cleanArea · $firstSeat 号座",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${plan.targetLocalDate} ${plan.targetLocalTime} · $engineLabel",
                            style = MaterialTheme.typography.labelSmall,
                            color = XPeachTheme.readablePrimary
                        )
                        XPeachStatusDotText(
                            text = statusLabel,
                            dotColor = if (plan.status == "CONFIRMED") {
                                MaterialTheme.colorScheme.tertiary
                            } else {
                                XPeachTheme.readablePrimary
                            }
                        )
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                        ) {
                            XPeachFilterPill(
                                label = "查看",
                                selected = true,
                                compact = true,
                                onClick = onOpenLibrarySeats
                            )
                            if (canStopDelegationFromCard) {
                                XPeachFilterPill(
                                    label = if (isExecutingInFlight) "停止委托" else "取消委托",
                                    selected = false,
                                    compact = true,
                                    onClick = { onStopDelegation(plan) }
                                )
                            }
                        }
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
                                .padding(end = SpacingTokens.Md),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                        ) {
                            Text(
                                text = "$cleanArea · $firstSeat 号座",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${plan.targetLocalDate} ${plan.targetLocalTime} · $engineLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = XPeachTheme.readablePrimary
                            )
                            XPeachStatusDotText(
                                text = statusLabel,
                                dotColor = if (plan.status == "CONFIRMED") {
                                    MaterialTheme.colorScheme.tertiary
                                } else {
                                    XPeachTheme.readablePrimary
                                }
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)) {
                            XPeachFilterPill(
                                label = "查看",
                                selected = true,
                                compact = true,
                                onClick = onOpenLibrarySeats
                            )
                            if (canStopDelegationFromCard) {
                                XPeachFilterPill(
                                    label = if (isExecutingInFlight) "停止委托" else "取消委托",
                                    selected = false,
                                    compact = true,
                                    onClick = { onStopDelegation(plan) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
