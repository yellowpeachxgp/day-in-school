package cn.edu.haut.campus.feature.settings.dorm.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.designsystem.CampusMetricChart
import cn.edu.haut.campus.core.designsystem.CampusMetricPoint
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import cn.edu.haut.campus.core.model.UtilityMeterDomain
import cn.edu.haut.campus.core.model.UtilityReadingDomain
import cn.edu.haut.campus.feature.settings.R
import java.time.Instant
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DormElectricityManualMetersSection(
    meters: List<UtilityMeterDomain>,
    readings: List<UtilityReadingDomain>,
    onOpenAddMeter: () -> Unit,
    onDeleteMeter: (String) -> Unit,
    onOpenAddReading: (UtilityMeterDomain) -> Unit,
    onDeleteLatestReading: (String) -> Unit
) {
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
            itemVerticalAlignment = Alignment.CenterVertically
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "手工水电表计",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() }
                    )
                    ProvenanceBadge(
                        kind = ProvenanceBadgeKind.USER_REPORTED,
                        compact = true,
                        detailHint = stringResource(R.string.settings_libtools_dorm_manual_provenance_hint)
                    )
                }
                Text(
                    text = "离线记录剩余读数与充值金额，自动计算区间用量",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            CampusTonalButton(
                label = "添加表计",
                leadingIcon = Icons.Default.Add,
                onClick = onOpenAddMeter
            )
        }
    }

    if (meters.isEmpty()) {
        XPeachCard(modifier = Modifier.fillMaxWidth()) {
            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                Text(
                    text = "尚未添加表计",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "点击上方「添加表计」建立宿舍水电台账。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    } else {
        for (meter in meters) {
            val meterReadings = remember(readings, meter.id) {
                readings.filter { it.meterId == meter.id }.sortedBy { it.recordedAtEpochMs }
            }
            val latest = meterReadings.lastOrNull()
            val isLow = latest != null && latest.value <= meter.lowThreshold

            XPeachCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)) {
                            Text(
                                text = "${meter.name} · ${meter.roomName}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${meter.campusName} · 单位：${meter.unit} · 预警线：${meter.lowThreshold} ${meter.unit}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                        ) {
                            if (isLow) {
                                XPeachStatusBadge(
                                    text = "余额偏低",
                                    containerColor = XPeachTheme.dangerContainer,
                                    contentColor = XPeachTheme.onDangerContainer
                                )
                            }
                            IconButton(onClick = { onDeleteMeter(meter.id) }) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "删除表计 ${meter.name}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    if (latest != null) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "最新剩余：${"%.2f".format(latest.value)} ${meter.unit}",
                                style = MaterialTheme.typography.titleSmall,
                                color = if (isLow) MaterialTheme.colorScheme.error else XPeachTheme.readablePrimary,
                                fontWeight = FontWeight.Bold
                            )
                            ProvenanceBadge(
                                kind = ProvenanceBadgeKind.USER_REPORTED,
                                compact = true
                            )
                        }
                    }

                    val chartPoints = remember(meterReadings, meter.unit) {
                        buildManualMeterChartPoints(meterReadings, meter.unit)
                    }
                    if (chartPoints.size >= 2) {
                        CampusMetricChart(points = chartPoints)
                    }

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                        itemVerticalAlignment = Alignment.CenterVertically
                    ) {
                        CampusOutlinedButton(
                            label = "记录新读数",
                            onClick = { onOpenAddReading(meter) }
                        )
                        if (meterReadings.isNotEmpty()) {
                            CampusTextButton(
                                label = "撤销最近一条",
                                onClick = { onDeleteLatestReading(meterReadings.last().id) }
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun buildManualMeterChartPoints(
    readings: List<UtilityReadingDomain>,
    unit: String
): List<CampusMetricPoint> {
    var previousValue: Double? = null
    return readings.map { item ->
        val prev = previousValue
        val unrecordedTopUp = prev != null && item.value > prev + item.topUpValue + 1e-6
        previousValue = item.value
        val label = Instant.ofEpochMilli(item.recordedAtEpochMs)
            .atZone(HAUT_ZONE_ID)
            .format(DateTimeFormatter.ofPattern("MM-dd"))
        CampusMetricPoint(
            label = label,
            value = item.value,
            unit = unit,
            subtitle = "$label · 剩余 ${"%.2f".format(item.value)} $unit" +
                (if (item.topUpValue > 0.0) "（含购入 ${"%.2f".format(item.topUpValue)}）" else ""),
            segmentBreakBefore = unrecordedTopUp
        )
    }
}

@Composable
internal fun AddUtilityMeterDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, campus: String, room: String, unit: String, threshold: Double) -> Unit
) {
    var name by remember { mutableStateOf("宿舍电表") }
    var campus by remember { mutableStateOf("莲花街校区") }
    var room by remember { mutableStateOf("") }
    var unit by remember { mutableStateOf("度") }
    var thresholdText by remember { mutableStateOf("15") }
    val fieldShape = RoundedCornerShape(RadiusTokens.Control)
    val stackFields = LocalDensity.current.fontScale >= TouchTargetTokens.StackedActionsFontScaleThreshold

    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("添加水电表计") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("表计名称（如：照明电表 / 空调电表）") },
                    singleLine = true,
                    shape = fieldShape,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = campus,
                    onValueChange = { campus = it },
                    label = { Text("校区（如：莲花街校区 / 嵩山路校区）") },
                    singleLine = true,
                    shape = fieldShape,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = room,
                    onValueChange = { room = it },
                    label = { Text("宿舍楼栋与房间号") },
                    singleLine = true,
                    shape = fieldShape,
                    modifier = Modifier.fillMaxWidth()
                )
                if (stackFields) {
                    OutlinedTextField(
                        value = unit,
                        onValueChange = { unit = it },
                        label = { Text("单位(度/元/m³)") },
                        singleLine = true,
                        shape = fieldShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = thresholdText,
                        onValueChange = { thresholdText = it },
                        label = { Text("低量预警线") },
                        singleLine = true,
                        shape = fieldShape,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                        OutlinedTextField(
                            value = unit,
                            onValueChange = { unit = it },
                            label = { Text("单位(度/元/m³)") },
                            singleLine = true,
                            shape = fieldShape,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = thresholdText,
                            onValueChange = { thresholdText = it },
                            label = { Text("低量预警线") },
                            singleLine = true,
                            shape = fieldShape,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            CampusTextButton(
                label = "保存",
                onClick = {
                    val threshold = thresholdText.trim().toDoubleOrNull() ?: 10.0
                    if (name.isNotBlank() && room.isNotBlank()) {
                        onConfirm(name, campus, room, unit, threshold)
                    }
                }
            )
        },
        dismissButton = {
            CampusTextButton(label = "取消", onClick = onDismiss)
        }
    )
}

@Composable
internal fun AddUtilityReadingDialog(
    meter: UtilityMeterDomain,
    onDismiss: () -> Unit,
    onConfirm: (value: Double, topUp: Double, note: String) -> Unit
) {
    var valueText by remember { mutableStateOf("") }
    var topUpText by remember { mutableStateOf("0") }
    var noteText by remember { mutableStateOf("") }
    val fieldShape = RoundedCornerShape(RadiusTokens.Control)

    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("记录读数 · ${meter.name}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                OutlinedTextField(
                    value = valueText,
                    onValueChange = { valueText = it },
                    label = { Text("当前剩余读数 (${meter.unit})") },
                    singleLine = true,
                    shape = fieldShape,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = topUpText,
                    onValueChange = { topUpText = it },
                    label = { Text("本次新充值/购入量 (${meter.unit}，无则填 0)") },
                    singleLine = true,
                    shape = fieldShape,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = noteText,
                    onValueChange = { noteText = it },
                    label = { Text("备注（选填）") },
                    singleLine = true,
                    shape = fieldShape,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            CampusTextButton(
                label = "保存",
                onClick = {
                    val v = valueText.trim().toDoubleOrNull() ?: return@CampusTextButton
                    val topUp = topUpText.trim().toDoubleOrNull() ?: 0.0
                    onConfirm(v, topUp, noteText)
                }
            )
        },
        dismissButton = {
            CampusTextButton(label = "取消", onClick = onDismiss)
        }
    )
}
