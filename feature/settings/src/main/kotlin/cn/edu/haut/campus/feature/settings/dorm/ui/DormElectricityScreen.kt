package cn.edu.haut.campus.feature.settings.dorm.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cn.edu.haut.campus.core.campusservices.UtilityAccountReadResult
import cn.edu.haut.campus.core.campusservices.UtilityDailySample
import cn.edu.haut.campus.core.campusservices.UtilityMeterCategory
import cn.edu.haut.campus.core.campusservices.UtilitySamplingPolicy
import cn.edu.haut.campus.core.database.DormElectricityNotificationSubsystem
import cn.edu.haut.campus.core.database.LibrarySeatAlarmSubsystem
import cn.edu.haut.campus.core.database.decodeOnlineDevicesJson
import cn.edu.haut.campus.core.designsystem.CampusMetricChart
import cn.edu.haut.campus.core.designsystem.CampusMetricPoint
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusPrimaryButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadge
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.components.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.components.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.components.XPeachSegmentedTabs
import cn.edu.haut.campus.core.designsystem.components.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.components.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.components.XPeachSwitch
import cn.edu.haut.campus.core.designsystem.components.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.components.XPeachWell
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SizeTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import cn.edu.haut.campus.core.model.UtilityMeterDomain
import cn.edu.haut.campus.core.model.UtilityOnlineRoomDomain
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.dorm.state.DormElectricityUiAction
import cn.edu.haut.campus.feature.settings.dorm.state.DormElectricityUiState
import cn.edu.haut.campus.feature.settings.library.seat.ui.CampusServicesInlineProgress
import cn.edu.haut.campus.feature.settings.library.seat.ui.CampusServicesMatrixBody
import cn.edu.haut.campus.feature.settings.library.seat.ui.toCampusServicesViewState
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.format.DateTimeFormatter

private val UTILITY_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("MM-dd HH:mm")

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DormElectricityScreenContent(
    state: DormElectricityUiState,
    actions: DormElectricityUiAction,
    onBack: () -> Unit,
    initialTab: Int = 0
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val prefs = state.prefs
    val onlineRooms = state.onlineRooms
    val dailySamples = state.dailySamples
    val meters = state.meters
    val readings = state.readings

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 1)) }
    var accountReadState by remember { mutableStateOf(actions.readUtilityAccountResult()) }
    var accountInput by remember { mutableStateOf("") }
    var isQuerying by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var hasNotifPermission by remember {
        mutableStateOf(DormElectricityNotificationSubsystem.hasNotificationPermission(context))
    }

    var showAddMeterDialog by remember { mutableStateOf(false) }
    var readingTargetMeter by remember { mutableStateOf<UtilityMeterDomain?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = DormElectricityNotificationSubsystem.hasNotificationPermission(context)
        statusBanner = if (granted || hasNotifPermission) {
            "已开启电费通知权限。"
        } else {
            "通知权限未开启，请在系统设置中允许通知。"
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasNotifPermission = DormElectricityNotificationSubsystem.hasNotificationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun requestNotificationPermissionOrSettings() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            runCatching {
                context.startActivity(LibrarySeatAlarmSubsystem.buildNotificationSettingsIntent(context))
            }
        }
    }

    LaunchedEffect(Unit) {
        accountReadState = actions.readUtilityAccountResult()
        if (accountReadState is UtilityAccountReadResult.InvalidatedAndReset) {
            statusBanner = "安全密钥已重置，请重新输入本人校园卡账号。"
        }
    }

    val matrixViewState = state.matrix.toCampusServicesViewState(
        loadingTitle = "正在读取宿舍水电数据…",
        emptyTitle = "暂无水电房间或表计记录",
        emptyDescription = "输入校园卡号同步在线电表，或切换至「手工台账」离线记录读数。",
        partialProvenance = ProvenanceBadgeKind.ESTIMATED,
        onRetry = {
            if (!isQuerying) {
                scope.launch {
                    isQuerying = true
                    actions.setAllowUnverifiedUtilityTransport(true)
                    actions.saveAndRefreshOnlineUtilities(rawAccount = null, allowUnverified = true)
                    isQuerying = false
                }
            }
        },
        onRefresh = {
            if (!isQuerying) {
                scope.launch {
                    isQuerying = true
                    actions.setAllowUnverifiedUtilityTransport(true)
                    actions.saveAndRefreshOnlineUtilities(rawAccount = null, allowUnverified = true)
                    isQuerying = false
                }
            }
        },
        onGrantPermission = ::requestNotificationPermissionOrSettings
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
            .imePadding()
    ) {
        XPeachTopBar(
            title = stringResource(R.string.settings_libtools_dorm_title),
            subtitle = stringResource(R.string.settings_libtools_dorm_subtitle),
            navigationIcon = {
                XPeachIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.settings_libtools_nav_back),
                    onClick = onBack
                )
            }
        )

        CampusServicesMatrixBody(
            viewState = matrixViewState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .navigationBarsPadding()
                    .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Lg),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
            ) {
                XPeachSegmentedTabs(
                    items = listOf("在线水电", "手工台账"),
                    selectedIndex = selectedTab,
                    onSelect = { selectedTab = it }
                )

                if (statusBanner != null) {
                    XPeachCard(containerColor = XPeachTheme.secondaryAccentCardColor) {
                        Text(
                            text = statusBanner!!,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                // 每日电费通知配置卡
                XPeachCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "每日电费通知",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.semantics { heading() }
                                )
                                Text(
                                    text = "每天提醒今日用电量与剩余电量",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            XPeachSwitch(
                                checked = prefs.utilityDailyNotifyEnabled,
                                onCheckedChange = { enabled ->
                                    scope.launch { actions.updateUtilityNotificationConfig(enabled = enabled) }
                                    if (enabled && !hasNotifPermission) {
                                        requestNotificationPermissionOrSettings()
                                    }
                                }
                            )
                        }

                        if (prefs.utilityDailyNotifyEnabled) {
                            if (!hasNotifPermission) {
                                XPeachWell(modifier = Modifier.fillMaxWidth()) {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                                        itemVerticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = "系统通知权限未开启",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                        CampusTextButton(
                                            label = "去开启",
                                            onClick = ::requestNotificationPermissionOrSettings
                                        )
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "提醒时间：",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                for ((hour, label) in listOf(
                                    12 to "12:00",
                                    18 to "18:00",
                                    20 to "20:00",
                                    21 to "21:00",
                                    22 to "22:00"
                                )) {
                                    XPeachFilterPill(
                                        label = label,
                                        selected = prefs.utilityDailyNotifyHour == hour,
                                        compact = true,
                                        onClick = {
                                            scope.launch { actions.updateUtilityNotificationConfig(dailyHour = hour) }
                                        }
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "低电预警：",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                for ((threshold, label) in listOf(
                                    10f to "10度",
                                    15f to "15度",
                                    20f to "20度",
                                    30f to "30度"
                                )) {
                                    XPeachFilterPill(
                                        label = label,
                                        selected = prefs.utilityLowBalanceThreshold.toInt() == threshold.toInt(),
                                        compact = true,
                                        onClick = {
                                            scope.launch {
                                                actions.updateUtilityNotificationConfig(lowBalanceThreshold = threshold)
                                            }
                                        }
                                    )
                                }
                            }

                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                itemVerticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (!prefs.lastUtilityDailyNotifyDate.isNullOrBlank()) {
                                        "最近提醒：${prefs.lastUtilityDailyNotifyDate}"
                                    } else {
                                        "低于预警线将及时提醒充电费"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                CampusOutlinedButton(
                                    label = "测试通知",
                                    leadingIcon = Icons.Default.NotificationsActive,
                                    onClick = {
                                        if (!DormElectricityNotificationSubsystem.hasNotificationPermission(context)) {
                                            requestNotificationPermissionOrSettings()
                                            statusBanner = "请先允许通知权限后再测试。"
                                        } else {
                                            scope.launch {
                                                val ok = actions.sendTestUtilityNotification()
                                                statusBanner = if (ok) {
                                                    "已发送电费提醒通知。"
                                                } else {
                                                    "通知未发出，请检查系统通知权限。"
                                                }
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                }

                if (selectedTab == 0) {
                    OnlineUtilityAccountCard(
                        accountReadState = accountReadState,
                        accountInput = accountInput,
                        isQuerying = isQuerying,
                        onAccountInputChange = { accountInput = it },
                        onClearBinding = {
                            scope.launch {
                                actions.clearUtilityAccountAndOnlineCache()
                                accountReadState = actions.readUtilityAccountResult()
                                accountInput = ""
                                statusBanner = "已解除学号绑定并清除缓存。"
                            }
                        },
                        onQuery = {
                            scope.launch {
                                isQuerying = true
                                statusBanner = "正在查询寝室电费…"
                                actions.setAllowUnverifiedUtilityTransport(true)
                                val res = actions.saveAndRefreshOnlineUtilities(
                                    rawAccount = accountInput.takeIf { it.isNotBlank() },
                                    allowUnverified = true
                                )
                                accountReadState = actions.readUtilityAccountResult()
                                if (accountInput.isNotBlank() && res.isSuccess) {
                                    accountInput = ""
                                }
                                isQuerying = false
                                res.onSuccess { snapshots ->
                                    val okCount = snapshots.count { !it.failed }
                                    statusBanner = "已更新寝室水电（共读取 ${snapshots.size} 个房间，$okCount 个成功）。"
                                }.onFailure { err ->
                                    statusBanner = err.message ?: "查询未成功，请确认已在完美校园绑定宿舍房间"
                                }
                            }
                        }
                    )

                    if (onlineRooms.isEmpty()) {
                        XPeachCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)) {
                                Text(
                                    text = "暂无房间数据",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "输入学号即可同步完美校园已绑定的宿舍电表，也可切至「手工台账」记录读数。",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    } else {
                        for (room in onlineRooms) {
                            OnlineUtilityRoomCard(
                                room = room,
                                dailySamples = dailySamples,
                                lowBalanceThreshold = prefs.utilityLowBalanceThreshold.toDouble(),
                                onSelectCampus = { code ->
                                    scope.launch { actions.updateOnlineRoomCampus(room.roomId, code) }
                                }
                            )
                        }
                    }
                } else {
                    DormElectricityManualMetersSection(
                        meters = meters,
                        readings = readings,
                        onOpenAddMeter = { showAddMeterDialog = true },
                        onDeleteMeter = { meterId -> scope.launch { actions.deleteUtilityMeter(meterId) } },
                        onOpenAddReading = { meter -> readingTargetMeter = meter },
                        onDeleteLatestReading = { readingId ->
                            scope.launch { actions.deleteUtilityReading(readingId) }
                        }
                    )
                }

                Spacer(modifier = Modifier.height(SpacingTokens.Xl))
            }
        }
    }

    if (showAddMeterDialog) {
        AddUtilityMeterDialog(
            onDismiss = { showAddMeterDialog = false },
            onConfirm = { name, campus, room, unit, threshold ->
                scope.launch {
                    runCatching {
                        actions.saveUtilityMeter(name, campus, room, unit, threshold)
                        showAddMeterDialog = false
                    }.onFailure { err -> statusBanner = err.message }
                }
            }
        )
    }

    val targetMeter = readingTargetMeter
    if (targetMeter != null) {
        AddUtilityReadingDialog(
            meter = targetMeter,
            onDismiss = { readingTargetMeter = null },
            onConfirm = { valNum, topUpNum, note ->
                scope.launch {
                    runCatching {
                        actions.addUtilityReading(targetMeter.id, valNum, topUpNum, note)
                        readingTargetMeter = null
                    }.onFailure { err -> statusBanner = err.message }
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnlineUtilityAccountCard(
    accountReadState: UtilityAccountReadResult,
    accountInput: String,
    isQuerying: Boolean,
    onAccountInputChange: (String) -> Unit,
    onClearBinding: () -> Unit,
    onQuery: () -> Unit
) {
    val activeAcc = accountReadState as? UtilityAccountReadResult.Active
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                itemVerticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "寝室电费在线查询",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.semantics { heading() }
                )
                XPeachStatusDotText(
                    text = if (activeAcc != null) "已绑定" else "未绑定",
                    dotColor = XPeachTheme.readablePrimary
                )
            }

            Text(
                text = "输入学号即可查询完美校园已绑定寝室的剩余电费与当日用电。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (activeAcc != null) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                    itemVerticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "当前绑定学号：${activeAcc.maskedAccount}",
                        style = MaterialTheme.typography.labelLarge,
                        color = XPeachTheme.readablePrimary
                    )
                    CampusTextButton(
                        label = "更换或解绑",
                        onClick = onClearBinding
                    )
                }
            }

            OutlinedTextField(
                value = accountInput,
                onValueChange = onAccountInputChange,
                label = {
                    Text(
                        if (activeAcc != null) "输入新学号可更换（留空直接刷新）"
                        else "学号 / 校园卡号"
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(RadiusTokens.Control),
                modifier = Modifier.fillMaxWidth()
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CampusPrimaryButton(
                    label = if (isQuerying) "查询中…" else "查询电费",
                    leadingIcon = Icons.Default.Refresh,
                    enabled = !isQuerying && (accountInput.isNotBlank() || activeAcc != null),
                    onClick = onQuery
                )
                if (isQuerying) {
                    CampusServicesInlineProgress(size = SizeTokens.Size20)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OnlineUtilityRoomCard(
    room: UtilityOnlineRoomDomain,
    dailySamples: List<UtilityDailySample>,
    lowBalanceThreshold: Double,
    onSelectCampus: (String?) -> Unit
) {
    val devices = remember(room.devicesJson) { decodeOnlineDevicesJson(room.devicesJson) }
    val timeStr = if (room.updatedAtEpochMs > 0L) {
        Instant.ofEpochMilli(room.updatedAtEpochMs).atZone(HAUT_ZONE_ID).format(UTILITY_TIME_FMT)
    } else {
        "—"
    }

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
                        text = room.roomName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.semantics { heading() }
                    )
                    Text(
                        text = if (room.failed) {
                            "最近刷新未成功 · 显示上次缓存 ($timeStr)"
                        } else {
                            "更新于 $timeStr"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (room.failed) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                if (room.failed) {
                    ProvenanceBadge(
                        kind = ProvenanceBadgeKind.STALE,
                        compact = true,
                        detailHint = stringResource(R.string.settings_libtools_dorm_stale_hint)
                    )
                }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "所属校区：",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                for ((code, label) in listOf(
                    "LIANHUA" to "莲花街校区",
                    "SONGSHAN" to "嵩山路校区",
                    null to "未标记"
                )) {
                    XPeachFilterPill(
                        label = label,
                        selected = room.campusCode == code,
                        compact = true,
                        onClick = { onSelectCampus(code) }
                    )
                }
            }

            if (devices.isEmpty()) {
                Text(
                    text = "该房间暂未返回水电表计明细",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Column(modifier = Modifier.fillMaxWidth()) {
                    devices.forEachIndexed { idx, dev ->
                        if (idx > 0) {
                            XPeachInsetDivider(verticalPadding = SpacingTokens.Regular)
                        }
                        val balanceNum = remember(dev.balanceRaw) {
                            DormElectricityNotificationSubsystem.parseBalanceNumber(dev.balanceRaw)
                        }
                        val todayUseNum = remember(dev.todayUseRaw) {
                            DormElectricityNotificationSubsystem.parseBalanceNumber(dev.todayUseRaw)
                        }
                        val isLowElectric = dev.category == UtilityMeterCategory.ELECTRICITY &&
                            balanceNum != null && balanceNum <= lowBalanceThreshold

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                            itemVerticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${dev.name} (${dev.category.displayLabel})",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                                itemVerticalAlignment = Alignment.CenterVertically
                            ) {
                                if (isLowElectric) {
                                    XPeachStatusBadge(
                                        text = "电费偏低",
                                        containerColor = XPeachTheme.dangerContainer,
                                        contentColor = XPeachTheme.onDangerContainer
                                    )
                                }
                                XPeachStatusDotText(
                                    text = dev.statusRaw,
                                    dotColor = if (isLowElectric) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        XPeachTheme.readablePrimary
                                    }
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(SpacingTokens.Sm))

                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Xl),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                        ) {
                            Column {
                                Text(
                                    text = "当前剩余",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = dev.balanceRaw,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isLowElectric) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        XPeachTheme.readablePrimary
                                    }
                                )
                            }
                            Column {
                                Text(
                                    text = "今日用量",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = dev.todayUseRaw,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Column {
                                Text(
                                    text = "累计购入",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = dev.totalBoughtRaw,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                            }
                        }

                        val trendPoints = remember(dailySamples, room.roomId, dev.name) {
                            UtilitySamplingPolicy.buildDailyTrendPoints(
                                samples = dailySamples,
                                roomId = room.roomId,
                                deviceName = dev.name
                            ).map { pt ->
                                CampusMetricPoint(
                                    label = pt.label,
                                    value = pt.value,
                                    unit = pt.unit,
                                    subtitle = pt.subtitle,
                                    segmentBreakBefore = pt.segmentBreakBefore
                                )
                            }
                        }

                        if (dev.category == UtilityMeterCategory.ELECTRICITY) {
                            val avgDailyUsage = remember(trendPoints, todayUseNum) {
                                val positivePoints = trendPoints.map { it.value }.filter { it > 0.0 }
                                when {
                                    positivePoints.isNotEmpty() -> positivePoints.average()
                                    todayUseNum != null && todayUseNum > 0.0 -> todayUseNum
                                    else -> null
                                }
                            }
                            val estimatedDays = if (balanceNum != null && avgDailyUsage != null && avgDailyUsage > 0.0) {
                                (balanceNum / avgDailyUsage).coerceAtLeast(0.0)
                            } else {
                                null
                            }

                            Spacer(modifier = Modifier.height(SpacingTokens.Md))
                            XPeachWell(modifier = Modifier.fillMaxWidth()) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                                    itemVerticalAlignment = Alignment.CenterVertically
                                ) {
                                    ProvenanceBadge(
                                        kind = ProvenanceBadgeKind.ESTIMATED,
                                        compact = true,
                                        detailHint = "基于近期日均用电量参考估算，实际续航随空调/季节变化"
                                    )
                                    Text(
                                        text = if (estimatedDays != null && avgDailyUsage != null) {
                                            stringResource(
                                                R.string.settings_libtools_dorm_endurance_label,
                                                estimatedDays,
                                                avgDailyUsage
                                            )
                                        } else {
                                            stringResource(R.string.settings_libtools_dorm_endurance_pending)
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        if (trendPoints.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(SpacingTokens.Regular))
                            Text(
                                text = "每日用电趋势",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(SpacingTokens.Xs))
                            CampusMetricChart(points = trendPoints)
                        }
                    }
                }
            }
        }
    }
}
