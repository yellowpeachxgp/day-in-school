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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaFilledTonalButton as FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.campusservices.cleanNullableLiteral
import cn.edu.haut.campus.core.database.ParcelItemEntity
import cn.edu.haut.campus.core.database.StationPickup
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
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
    onMarkStationPickedUp: (StationPickup) -> Unit
) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = stringResource(R.string.settings_sec_parcel_station_view_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(modifier = Modifier.height(SpacingTokens.Sm))
        val byStation = readyParcels.groupBy { it.stationName.cleanNullableLiteral() }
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
                            text = "${station ?: "站点待确认"}（共 ${list.size} 件待取）",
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
                val selection = StationPickup.fromVisible(station, list)
                if (largeFont) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                    ) {
                        stationInfo(Modifier.fillMaxWidth())
                        if (selection != null) {
                            FilledTonalButton(
                                onClick = { onMarkStationPickedUp(selection) },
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
                        if (selection != null) {
                            FilledTonalButton(
                                onClick = { onMarkStationPickedUp(selection) },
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
                onCheckedChange = onToggleAiConsent,
                enabled = false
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
            text = "按已保存的驿站分组。具体地点、营业时间和取件码有效期，请以驿站最新通知为准。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
internal fun StationPickupDialog(
    selection: StationPickup,
    onDismiss: () -> Unit,
    onConfirm: (StationPickup) -> Unit
) {
    var selected by remember(selection) { mutableStateOf(selection.items.map { it.id }.toSet()) }
    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("确认「${selection.station}」取件") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text("只标记勾选的待取件。状态或站点有变时会跳过。")
                selection.items.forEach { item ->
                    Row(
                        modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = TouchTargetTokens.MinTouchTarget),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val label = "${item.carrierName} · 运单尾号 ${item.trackingNumber.takeLast(6)}"
                        Text(label, modifier = Modifier.weight(1f))
                        XPeachSwitch(
                            checked = item.id in selected,
                            onCheckedChange = { checked ->
                                selected = if (checked) selected + item.id else selected - item.id
                            },
                            modifier = Modifier.semantics { contentDescription = label }
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = selected.isNotEmpty(), onClick = { onConfirm(selection.selected(selected)) }) {
                Text("确认已取 ${selected.size} 件")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
