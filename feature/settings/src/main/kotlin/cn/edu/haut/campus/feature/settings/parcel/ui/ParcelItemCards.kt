package cn.edu.haut.campus.feature.settings.parcel.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaButton as Button
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaFilledTonalButton as FilledTonalButton
import androidx.compose.material3.MaterialTheme
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaOutlinedButton as OutlinedButton
import androidx.compose.material3.Text
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import cn.edu.haut.campus.core.campusservices.ParcelLifecycleStatus
import cn.edu.haut.campus.core.campusservices.ParcelHubEngine
import cn.edu.haut.campus.core.campusservices.XiaomiAccountCredential
import cn.edu.haut.campus.core.campusservices.cleanNullLiteral
import cn.edu.haut.campus.core.campusservices.cleanNullableLiteral
import cn.edu.haut.campus.core.database.ParcelItemEntity
import cn.edu.haut.campus.core.database.isPendingPickup
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.settings.R

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun XiaomiQuickConnectCard(
    xiaomiAccounts: List<XiaomiAccountCredential>,
    syncing: Boolean,
    onOpenLogin: () -> Unit,
    onManagePhones: (XiaomiAccountCredential) -> Unit,
    onSyncNow: () -> Unit
) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.settings_sec_parcel_quick_connect_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.semantics { heading() }
            )
            Spacer(modifier = Modifier.height(SpacingTokens.Xxs))
            if (xiaomiAccounts.isEmpty()) {
                Text(
                    text = stringResource(R.string.settings_sec_parcel_quick_connect_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                val first = xiaomiAccounts.first()
                Text(
                    text = stringResource(
                        R.string.settings_sec_parcel_quick_connected_summary,
                        xiaomiAccounts.size,
                        first.maskedPhonesSummary
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = XPeachTheme.readablePrimary
                )
            }
        }
        Spacer(modifier = Modifier.height(SpacingTokens.Regular))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            if (xiaomiAccounts.isEmpty()) {
                Button(
                    onClick = onOpenLogin,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                ) {
                    Text(stringResource(R.string.settings_sec_parcel_login_xiaomi))
                }
            } else {
                Button(
                    onClick = onSyncNow,
                    enabled = !syncing,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                ) {
                    Text(
                        text = if (syncing) {
                            stringResource(R.string.settings_sec_parcel_syncing)
                        } else {
                            stringResource(R.string.settings_sec_parcel_sync_btn)
                        }
                    )
                }
                FilledTonalButton(
                    onClick = { onManagePhones(xiaomiAccounts.first()) },
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                ) {
                    Text(stringResource(R.string.settings_sec_parcel_manage_phones))
                }
                OutlinedButton(
                    onClick = onOpenLogin,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                ) {
                    Text(stringResource(R.string.settings_sec_parcel_switch_account))
                }
            }
        }
    }
}

@Composable
internal fun ParcelSummaryActionCard(
    readyCount: Int,
    inTransitCount: Int,
    largeFont: Boolean,
    onAddClick: () -> Unit
) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        val summaryColumn: @Composable (Modifier) -> Unit = { mod ->
            Column(modifier = mod) {
                Text(
                    text = stringResource(R.string.settings_sec_parcel_summary_counts, readyCount, inTransitCount),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                Text(
                    text = stringResource(R.string.settings_sec_parcel_summary_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        val addBtn: @Composable (Modifier) -> Unit = { mod ->
            OutlinedButton(
                onClick = onAddClick,
                shape = RoundedCornerShape(RadiusTokens.Control),
                modifier = mod.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
            ) {
                Text(stringResource(R.string.settings_sec_parcel_add_btn))
            }
        }
        if (largeFont) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                summaryColumn(Modifier.fillMaxWidth())
                addBtn(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                summaryColumn(
                    Modifier
                        .weight(1f)
                        .padding(end = SpacingTokens.Md)
                )
                addBtn(Modifier)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ParcelItemCard(
    item: ParcelItemEntity,
    largeFont: Boolean,
    onMarkPickedUp: (String) -> Unit,
    onOpenTimeline: () -> Unit,
    onDelete: () -> Unit
) {
    val cleanPickupCode = item.pickupCode.cleanNullableLiteral()?.takeIf { item.isPendingPickup() }
    val cleanStationName = item.stationName.cleanNullableLiteral()
    val cleanItemTitle = item.itemTitle.cleanNullableLiteral()
    val cleanCarrierName = item.carrierName.cleanNullLiteral("校园快递")
    val cleanEstimatedText = item.parcelRecordSummary()
    val hasArrivalCue = cleanPickupCode != null || cleanStationName != null ||
        cleanEstimatedText?.contains(Regex("驿站|快递柜|取件|代收|自提")) == true
    val statusEnum = if (
        item.status == ParcelLifecycleStatus.READY_FOR_PICKUP.wireName && !hasArrivalCue
    ) {
        ParcelLifecycleStatus.IN_TRANSIT
    } else {
        ParcelLifecycleStatus.fromWire(item.status)
    }

    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
            ) {
                XPeachStatusDotText(
                    text = if (statusEnum == ParcelLifecycleStatus.IN_TRANSIT && cleanEstimatedText == null) "进度待核对" else statusEnum.label,
                    dotColor = when (statusEnum) {
                        ParcelLifecycleStatus.READY_FOR_PICKUP -> MaterialTheme.colorScheme.tertiary
                        ParcelLifecycleStatus.PICKED_UP -> MaterialTheme.colorScheme.outline
                        else -> XPeachTheme.readablePrimary
                    }
                )
                Text(
                    text = cleanItemTitle?.let { "$it · $cleanCarrierName" } ?: cleanCarrierName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = item.parcelSourceLabel(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (cleanPickupCode != null && statusEnum == ParcelLifecycleStatus.READY_FOR_PICKUP) {
            XPeachInsetDivider(verticalPadding = SpacingTokens.Md)
            val pickupInfo: @Composable (Modifier) -> Unit = { mod ->
                Column(modifier = mod) {
                    Text(
                        text = stringResource(R.string.settings_sec_parcel_pickup_code, cleanPickupCode),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = XPeachTheme.readablePrimary
                    )
                    Text(
                        text = stringResource(
                            R.string.settings_sec_parcel_station_label,
                            cleanStationName ?: "校园快递驿站"
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            val pickedBtn: @Composable (Modifier) -> Unit = { mod ->
                FilledTonalButton(
                    onClick = { onMarkPickedUp(cleanPickupCode) },
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = mod.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                ) {
                    Text(stringResource(R.string.settings_sec_parcel_mark_picked))
                }
            }
            if (largeFont) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                ) {
                    pickupInfo(Modifier.fillMaxWidth())
                    pickedBtn(Modifier.fillMaxWidth())
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    pickupInfo(
                        Modifier
                            .weight(1f)
                            .padding(end = SpacingTokens.Md)
                    )
                    pickedBtn(Modifier)
                }
            }
        }

        Spacer(modifier = Modifier.height(SpacingTokens.Sm))
        Text(
            text = stringResource(R.string.settings_sec_parcel_latest_status, cleanEstimatedText ?: "尚未核实物流进度"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(SpacingTokens.Xs))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            Text(
                text = if (ParcelHubEngine.isLocalNumber(item.trackingNumber)) "未填写运单号" else stringResource(R.string.settings_sec_parcel_tracking_number, item.trackingNumber),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterVertically)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                TextButton(
                    onClick = onOpenTimeline,
                    modifier = Modifier.defaultMinSize(
                        minWidth = TouchTargetTokens.TextActionButtonMinWidth,
                        minHeight = TouchTargetTokens.MinTouchTarget
                    )
                ) {
                    Text(stringResource(R.string.settings_sec_parcel_timeline_btn))
                }
                TextButton(
                    onClick = onDelete,
                    modifier = Modifier.defaultMinSize(
                        minWidth = TouchTargetTokens.TextActionButtonMinWidth,
                        minHeight = TouchTargetTokens.MinTouchTarget
                    )
                ) {
                    Text(
                        text = stringResource(R.string.settings_sec_action_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun XiaomiPhoneSyncIntroCard(
    hasAccounts: Boolean,
    syncing: Boolean,
    onOpenLogin: () -> Unit,
    onSyncAll: () -> Unit
) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "小米快递账号",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.semantics { heading() }
        )
        Spacer(modifier = Modifier.height(SpacingTokens.Sm))
        Text(
            text = "此来源需要独立许可，手机号只能用于核实本人控制权。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(SpacingTokens.Regular))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            Button(
                onClick = onOpenLogin,
                shape = RoundedCornerShape(RadiusTokens.Control),
                modifier = Modifier.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
            ) {
                Text(stringResource(R.string.settings_sec_parcel_login_xiaomi))
            }
            if (hasAccounts) {
                FilledTonalButton(
                    onClick = onSyncAll,
                    enabled = !syncing,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                ) {
                    Text(
                        text = if (syncing) {
                            stringResource(R.string.settings_sec_parcel_syncing)
                        } else {
                            stringResource(R.string.settings_sec_parcel_sync_all_btn)
                        }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun XiaomiAccountCard(
    account: XiaomiAccountCredential,
    syncing: Boolean,
    onManagePhones: () -> Unit,
    onSync: () -> Unit,
    onRemove: () -> Unit
) {
    if (!ParcelHubEngine.xiaomiSyncAvailable) {
        XPeachCard(modifier = Modifier.fillMaxWidth()) {
            Text("本机旧连接 · 小米快递已停用", style = MaterialTheme.typography.titleSmall)
            if (account.phones.isNotEmpty()) {
                Text(account.maskedPhonesSummary, style = MaterialTheme.typography.bodySmall)
            }
            Text("移除仅清理本机连接，不会删除包裹或变更平台账号。", style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = onRemove, modifier = Modifier.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)) {
                Text(stringResource(R.string.settings_sec_parcel_logout_account))
            }
        }
        return
    }
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            Column(modifier = Modifier.padding(end = SpacingTokens.Md)) {
                Text(
                    text = account.label,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = account.maskedPhonesSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            XPeachStatusDotText(
                text = if (account.phones.isNotEmpty()) "已绑 ${account.phones.size} 个号码" else "待绑手机号",
                dotColor = if (account.phones.isNotEmpty()) {
                    XPeachTheme.readablePrimary
                } else {
                    MaterialTheme.colorScheme.tertiary
                }
            )
        }
        Spacer(modifier = Modifier.height(SpacingTokens.Md))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            Button(
                onClick = onManagePhones,
                shape = RoundedCornerShape(RadiusTokens.Control),
                modifier = Modifier.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
            ) {
                Text(stringResource(R.string.settings_sec_parcel_manage_phones))
            }
            FilledTonalButton(
                onClick = onSync,
                enabled = !syncing,
                shape = RoundedCornerShape(RadiusTokens.Control),
                modifier = Modifier.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
            ) {
                Text(stringResource(R.string.settings_sec_parcel_sync_btn))
            }
            OutlinedButton(
                onClick = onRemove,
                shape = RoundedCornerShape(RadiusTokens.Control),
                modifier = Modifier.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
            ) {
                Text(
                    text = stringResource(R.string.settings_sec_parcel_logout_account),
                    color = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

