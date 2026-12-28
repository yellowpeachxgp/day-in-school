package cn.edu.haut.campus.feature.settings.parcel.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaButton as Button
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaFilledTonalButton as FilledTonalButton
import androidx.compose.material3.MaterialTheme
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaOutlinedButton as OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.campusservices.ParcelHubEngine
import cn.edu.haut.campus.core.campusservices.XiaomiAccountCredential
import cn.edu.haut.campus.core.campusservices.XiaomiPassportClient
import cn.edu.haut.campus.core.campusservices.XiaomiTrackPoint
import cn.edu.haut.campus.core.campusservices.cleanNullLiteral
import cn.edu.haut.campus.core.campusservices.cleanNullableLiteral
import cn.edu.haut.campus.core.campusservices.optCleanString
import cn.edu.haut.campus.core.database.ParcelItemEntity
import cn.edu.haut.campus.core.database.isPendingPickup
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.parcel.state.ParcelHubUiAction
import cn.edu.haut.campus.feature.settings.root.data.ui.isSecondaryLargeFontScale
import kotlinx.coroutines.launch
import org.json.JSONArray

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ParcelEntryForm(
    actions: ParcelHubUiAction,
    parcels: List<ParcelItemEntity>,
    onDismiss: () -> Unit,
    onSaved: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var trackingInput by remember { mutableStateOf("") }
    var carrierInput by remember { mutableStateOf("") }
    var pickupInput by remember { mutableStateOf("") }
    var stationInput by remember { mutableStateOf("") }
    var saving by remember { mutableStateOf(false) }
    var saveFailure by remember { mutableStateOf<String?>(null) }
    var titleInput by remember { mutableStateOf("") }
    var smsInput by remember { mutableStateOf("") }

    val previewExtracted = remember(smsInput) {
        ParcelHubEngine.resolvePickupCodeFromText(smsInput)
    }

    // 六个输入项与识别结果共用一个滚动区。确认及取消始终在键盘上方。
    BackHandler { if (!saving) onDismiss() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
            .navigationBarsPadding()
            .imePadding()
            .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.SectionGap),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
    ) {
        Text("手动录入或粘贴取件通知", style = MaterialTheme.typography.titleMedium)
        Column(
            modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
        ) {
            OutlinedTextField(
                value = smsInput,
                enabled = !saving,
                onValueChange = { smsInput = it },
                label = { Text("粘贴取件通知（选填）") },
                shape = RoundedCornerShape(RadiusTokens.Control),
                modifier = Modifier.fillMaxWidth().testTag("parcel-notice")
            )
            if (smsInput.isNotBlank()) {
                XPeachWell(modifier = Modifier.fillMaxWidth()) {
                    if (previewExtracted != null) {
                        Text(
                            text = "已识别取件码：${previewExtracted.pickupCode} · 驿站：${previewExtracted.stationName ?: "待填写"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = XPeachTheme.readablePrimary
                        )
                    } else {
                        Text(
                            text = "未能安全识别取件码，请清空通知后手动填写",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            if (smsInput.isNotBlank()) {
                TextButton(onClick = { smsInput = "" }, enabled = !saving) { Text("清空通知") }
            }
            OutlinedTextField(
                value = trackingInput,
                enabled = !saving,
                onValueChange = { trackingInput = it },
                label = { Text("运单号（有取件码可留空）") },
                placeholder = { Text("如 SF1234567890") },
                singleLine = true,
                shape = RoundedCornerShape(RadiusTokens.Control),
                modifier = Modifier.fillMaxWidth().testTag("parcel-number")
            )
            Text(
                "相同运单号会合并。没有运单号时每次新建一件。手填内容优先于识别结果。",
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedTextField(
                value = pickupInput,
                enabled = !saving,
                onValueChange = { pickupInput = it },
                label = { Text("取件码（选填）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("parcel-pickup")
            )
            OutlinedTextField(
                value = stationInput,
                enabled = !saving,
                onValueChange = { stationInput = it },
                label = { Text("驿站或快递柜（选填）") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("parcel-station")
            )
            OutlinedTextField(
                value = carrierInput,
                enabled = !saving,
                onValueChange = { carrierInput = it },
                label = { Text("快递公司") },
                singleLine = true,
                shape = RoundedCornerShape(RadiusTokens.Control),
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = titleInput,
                enabled = !saving,
                onValueChange = { titleInput = it },
                label = { Text("物品备注（选填）") },
                singleLine = true,
                shape = RoundedCornerShape(RadiusTokens.Control),
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                if (trackingInput.isBlank()) "未填运单号，只在本机保存。通知原文不保存。" else "请核对后保存。已绑定校园云时，包裹信息可能随账号同步。通知原文不保存。",
                style = MaterialTheme.typography.bodySmall
            )
        }
        saveFailure?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
        ) {
            Button(
                enabled = !saving && (smsInput.isBlank() || previewExtracted != null) &&
                    (trackingInput.isNotBlank() || pickupInput.isNotBlank() || previewExtracted != null),
                shape = RoundedCornerShape(RadiusTokens.Control),
                modifier = Modifier.heightIn(min = TouchTargetTokens.ActionButtonMinHeight),
                onClick = {
                    if (saving) return@Button
                    val notice = smsInput.takeIf { previewExtracted != null }
                    val pickup = pickupInput.cleanNullableLiteral() ?: previewExtracted?.pickupCode
                    val station = stationInput.cleanNullableLiteral() ?: previewExtracted?.stationName
                    val resolvedTracking = runCatching { ParcelHubEngine.entryNumber(trackingInput, pickup) }
                        .getOrElse {
                            saveFailure = it.message
                            return@Button
                        }
                    // 未知地点不能套用旧版的默认校区。补录时保留已有运单的驿站。
                    val stationInputForSave = station ?: if (parcels.any { it.trackingNumber == resolvedTracking }) {
                        null
                    } else {
                        ParcelHubEngine.UNKNOWN_STATION
                    }
                    val carrier = carrierInput.trim()
                    val title = titleInput.trim()
                    saving = true
                    saveFailure = null
                    scope.launch {
                        actions.upsertParcelItemFromInput(
                            trackingNumberRaw = resolvedTracking,
                            carrierName = carrier,
                            providerId = if (notice == null) ParcelHubEngine.MANUAL else ParcelHubEngine.NOTIFICATION,
                            pickupCodeInput = pickup,
                            stationNameInput = stationInputForSave,
                            itemTitleInput = title,
                            rawNotificationText = notice
                        ).onSuccess { saved ->
                            onSaved(
                                "已保存快递" + (saved.pickupCode?.takeIf { saved.isPendingPickup() }?.let { " · 取件码 $it" } ?: " ${saved.trackingNumber}")
                            )
                        }.onFailure {
                            saving = false
                            val message = "保存失败，请核对运单和当前账号后重试"
                            saveFailure = message
                        }
                    }
                }
            ) {
                Text(if (saving) "正在保存…" else "保存快递")
            }
            TextButton(
                enabled = !saving,
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(
                    minWidth = TouchTargetTokens.TextActionButtonMinWidth,
                    minHeight = TouchTargetTokens.ActionButtonMinHeight
                )
            ) {
                Text(stringResource(R.string.settings_sec_action_cancel))
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun XiaomiPhoneBindDialog(
    account: XiaomiAccountCredential,
    actions: ParcelHubUiAction,
    onDismiss: () -> Unit,
    onAccountUpdated: (XiaomiAccountCredential) -> Unit,
    onMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val largeFont = isSecondaryLargeFontScale()
    var phoneInput by remember { mutableStateOf("") }
    var codeInput by remember { mutableStateOf("") }
    var working by remember { mutableStateOf(false) }
    var dialogHint by remember { mutableStateOf<String?>(null) }

    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("手机号管理 · ${account.label}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
            ) {
                Text(
                    text = "此来源的收件手机号（${account.phones.size} 个）",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (account.phones.isEmpty()) {
                    Text(
                        text = "当前暂未绑定手机号。请在下方输入 11 位收件手机号并发送验证码完成绑定。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column {
                        account.phones.forEachIndexed { idx, phone ->
                            if (idx > 0) {
                                XPeachInsetDivider(verticalPadding = SpacingTokens.Xs)
                            }
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = SpacingTokens.Xxs),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                            ) {
                                Text(
                                    text = "${XiaomiPassportClient.maskPhone(phone)} ($phone)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                                TextButton(
                                    onClick = {
                                        scope.launch {
                                            working = true
                                            actions.unbindXiaomiPhone(account.id, phone)
                                                .onSuccess { updated ->
                                                    onAccountUpdated(updated)
                                                    dialogHint = "已解绑手机号 ${XiaomiPassportClient.maskPhone(phone)}"
                                                }
                                                .onFailure { err ->
                                                    dialogHint = "解绑失败：${err.message}"
                                                }
                                            working = false
                                        }
                                    },
                                    enabled = !working,
                                    modifier = Modifier.defaultMinSize(
                                        minWidth = TouchTargetTokens.TextActionButtonMinWidth,
                                        minHeight = TouchTargetTokens.MinTouchTarget
                                    )
                                ) {
                                    Text("解绑", color = MaterialTheme.colorScheme.error)
                                }
                            }
                        }
                    }
                }

                XPeachInsetDivider(verticalPadding = SpacingTokens.Xxs)

                Text(
                    text = "新增收件手机号",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedTextField(
                    value = phoneInput,
                    onValueChange = { phoneInput = it.filter { ch -> ch.isDigit() }.take(11) },
                    label = { Text("11 位收件手机号") },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )
                val sendCodeBtn: @Composable (Modifier) -> Unit = { mod ->
                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                working = true
                                actions.sendXiaomiPhoneVerificationCode(account.id, phoneInput)
                                    .onSuccess { res ->
                                        dialogHint = if (res.ok) {
                                            "验证码已发送至 $phoneInput，请查收短信"
                                        } else {
                                            "发送提示：${res.message}"
                                        }
                                    }
                                    .onFailure { err ->
                                        dialogHint = "发送验证码失败：${err.message}"
                                    }
                                working = false
                            }
                        },
                        enabled = !working && phoneInput.length == 11,
                        shape = RoundedCornerShape(RadiusTokens.Control),
                        modifier = mod.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                    ) {
                        Text("发送验证码")
                    }
                }
                val directBindBtn: @Composable (Modifier) -> Unit = { mod ->
                    FilledTonalButton(
                        onClick = {
                            scope.launch {
                                working = true
                                actions.addXiaomiPhoneDirectly(account.id, phoneInput)
                                    .onSuccess { updated ->
                                        onAccountUpdated(updated)
                                        phoneInput = ""
                                        dialogHint = "已添加手机号，查询仍需平台许可"
                                        onMessage("已绑定手机号 ${updated.maskedPhonesSummary}")
                                    }
                                    .onFailure { err ->
                                        dialogHint = "添加失败：${err.message}"
                                    }
                                working = false
                            }
                        },
                        enabled = !working && phoneInput.length == 11,
                        shape = RoundedCornerShape(RadiusTokens.Control),
                        modifier = mod.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                    ) {
                        Text("本机号直绑", maxLines = 2)
                    }
                }
                if (largeFont) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        sendCodeBtn(Modifier.fillMaxWidth())
                        directBindBtn(Modifier.fillMaxWidth())
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                    ) {
                        sendCodeBtn(Modifier.weight(1f))
                        directBindBtn(Modifier.weight(1f))
                    }
                }
                OutlinedTextField(
                    value = codeInput,
                    onValueChange = { codeInput = it.trim() },
                    label = { Text("短信验证码") },
                    singleLine = true,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    onClick = {
                        scope.launch {
                            working = true
                            actions.verifyAndBindXiaomiPhone(account.id, phoneInput, codeInput)
                                .onSuccess { updated ->
                                    onAccountUpdated(updated)
                                    phoneInput = ""
                                    codeInput = ""
                                    dialogHint = "已验证并绑定手机号"
                                    onMessage("已绑定手机号 ${updated.maskedPhonesSummary}")
                                }
                                .onFailure { err ->
                                    dialogHint = "验证绑定失败：${err.message}"
                                }
                            working = false
                        }
                    },
                    enabled = !working && phoneInput.length == 11 && codeInput.isNotBlank(),
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                ) {
                    Text("验证并绑定")
                }

                dialogHint?.let { hint ->
                    XPeachWell(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = hint,
                            style = MaterialTheme.typography.bodySmall,
                            color = XPeachTheme.readablePrimary
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(
                    minWidth = TouchTargetTokens.TextActionButtonMinWidth,
                    minHeight = TouchTargetTokens.ActionButtonMinHeight
                )
            ) {
                Text(stringResource(R.string.settings_sec_action_done))
            }
        }
    )
}

@Composable
internal fun ParcelTimelineDialog(
    parcel: ParcelItemEntity,
    actions: ParcelHubUiAction,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit
) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var points by remember(parcel.checkpointsJson) {
        mutableStateOf(parseStoredCheckpoints(parcel.checkpointsJson))
    }

    val cleanPickup = parcel.pickupCode.cleanNullableLiteral()?.takeIf { parcel.isPendingPickup() }
    val cleanStation = parcel.stationName.cleanNullableLiteral() ?: "校园驿站"
    val cleanCarrier = parcel.carrierName.cleanNullLiteral("校园快递")
    XPeachAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (ParcelHubEngine.isLocalNumber(parcel.trackingNumber)) cleanCarrier else "$cleanCarrier · ${parcel.trackingNumber}") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = TouchTargetTokens.StateCardMaxWidth)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
            ) {
                if (cleanPickup != null && parcel.status == "READY_FOR_PICKUP") {
                    XPeachWell(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = "取件码：$cleanPickup · " + if (parcel.stationName.isNullOrBlank()) "驿站待核对" else cleanStation,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = XPeachTheme.readablePrimary
                        )
                    }
                }
                Text(parcel.parcelSourceLabel(), style = MaterialTheme.typography.titleSmall)
                Text(
                    "记录时间 " + java.text.DateFormat.getDateTimeInstance().format(java.util.Date(parcel.updatedAtEpochMillis)) +
                        "。这里显示已保存的记录，取件码有效期和物流进度请以最新通知为准。",
                    style = MaterialTheme.typography.bodySmall
                )
                if (ParcelHubEngine.xiaomiSyncAvailable && parcel.sourcesJson.contains(ParcelHubEngine.XIAOMI)) FilledTonalButton(
                    onClick = {
                        scope.launch {
                            refreshing = true
                            actions.fetchXiaomiParcelDetail(parcel.id)
                                .onSuccess { remotePoints ->
                                    points = remotePoints
                                    onMessage("已刷新 ${parcel.trackingNumber} 物流轨迹（共 ${remotePoints.size} 条）")
                                }
                                .onFailure { err ->
                                    onMessage("刷新提示：${err.message}")
                                }
                            refreshing = false
                        }
                    },
                    enabled = !refreshing,
                    shape = RoundedCornerShape(RadiusTokens.Control),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                ) {
                    Text(if (refreshing) "正在查询…" else "查询小米快递记录")
                }

                if (points.isEmpty()) {
                    Text(
                        text = "已保存的信息：${parcel.parcelRecordSummary() ?: "尚未核实物流进度"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Column {
                        points.forEachIndexed { idx, pt ->
                            if (idx > 0) {
                                XPeachInsetDivider(verticalPadding = SpacingTokens.Sm)
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = SpacingTokens.Xxs),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                            ) {
                                if (pt.time.isNotBlank()) {
                                    Text(
                                        text = pt.time,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = XPeachTheme.readablePrimary,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                Text(
                                    text = pt.desc,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(
                    minWidth = TouchTargetTokens.TextActionButtonMinWidth,
                    minHeight = TouchTargetTokens.ActionButtonMinHeight
                )
            ) {
                Text(stringResource(R.string.settings_sec_action_close))
            }
        }
    )
}

internal fun parseStoredCheckpoints(rawJson: String): List<XiaomiTrackPoint> {
    return runCatching {
        val arr = JSONArray(rawJson)
        val out = ArrayList<XiaomiTrackPoint>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val desc = o.optCleanString("desc")
            val time = o.optCleanString("time")
            if (desc.isNotEmpty()) {
                out.add(XiaomiTrackPoint(desc = desc, time = time))
            }
        }
        out
    }.getOrDefault(emptyList())
}
