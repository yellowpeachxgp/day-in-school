package cn.edu.haut.campus.feature.settings.parcel.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.campusservices.cleanNullableLiteral
import cn.edu.haut.campus.core.database.ParcelItemEntity
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachSwitch
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.settings.R

@Composable
internal fun ParcelStationGroupCard(
    readyParcels: List<ParcelItemEntity>,
    inTransitCount: Int,
    pickedUpCount: Int,
    largeFont: Boolean,
    onMarkStationPickedUp: (String) -> Unit
) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.settings_sec_parcel_station_view_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(modifier = Modifier.height(SpacingTokens.Sm))
        val byStation = readyParcels.groupBy { it.stationName.cleanNullableLiteral() ?: "默认校园驿站" }
        if (byStation.isEmpty()) {
            Text(
                text = "当前没有待取快递，另有 $inTransitCount 件在途、$pickedUpCount 件已取件。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            byStation.entries.forEachIndexed { idx, (station, list) ->
                if (idx > 0) {
                    XPeachInsetDivider(verticalPadding = SpacingTokens.Md)
                }
                val codesSummary = list.mapNotNull { it.pickupCode.cleanNullableLiteral() }
                    .joinToString(" 、 ")
                    .ifBlank { "待驿站出码" }
                val stationInfo: @Composable (Modifier) -> Unit = { mod ->
                    Column(modifier = mod) {
                        Text(
                            text = "$station（共 ${list.size} 件待取）",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = stringResource(R.string.settings_sec_parcel_pickup_code, codesSummary),
                            style = MaterialTheme.typography.bodySmall,
                            color = XPeachTheme.readablePrimary
                        )
                    }
                }
                val canMarkAll = list.isNotEmpty() && list.first().stationName.cleanNullableLiteral() != null
                if (largeFont) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        stationInfo(Modifier.fillMaxWidth())
                        if (canMarkAll) {
                            FilledTonalButton(
                                onClick = { onMarkStationPickedUp(station) },
                                shape = RoundedCornerShape(RadiusTokens.Control),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                            ) {
                                Text(stringResource(R.string.settings_sec_parcel_station_all_picked))
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        stationInfo(
                            Modifier
                                .weight(1f)
                                .padding(end = SpacingTokens.Md)
                        )
                        if (canMarkAll) {
                            FilledTonalButton(
                                onClick = { onMarkStationPickedUp(station) },
                                shape = RoundedCornerShape(RadiusTokens.Control),
                                modifier = Modifier.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                            ) {
                                Text(stringResource(R.string.settings_sec_parcel_station_all_picked))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ParcelRouteReminderAndStationsSection(
    aiConsentGranted: Boolean,
    onToggleAiConsent: (Boolean) -> Unit
) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = SpacingTokens.Md)
            ) {
                Text(
                    text = stringResource(R.string.settings_sec_parcel_route_reminder_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = stringResource(R.string.settings_sec_parcel_route_reminder_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            XPeachSwitch(
                checked = aiConsentGranted,
                onCheckedChange = onToggleAiConsent
            )
        }
    }

    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.settings_sec_parcel_common_stations_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(modifier = Modifier.height(SpacingTokens.Sm))
        Text(
            text = "• 莲花街校区：北苑菜鸟驿站、南苑菜鸟驿站、西区快递中心（08:30–21:00）\n" +
                "• 嵩山路校区：校区菜鸟驿站与丰巢快递柜\n" +
                "• 桌面小组件：添加「4×2 快递取件码」小组件，可在桌面直接查看取件码。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
