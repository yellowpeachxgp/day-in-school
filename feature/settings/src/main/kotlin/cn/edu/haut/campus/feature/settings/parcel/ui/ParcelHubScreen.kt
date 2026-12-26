package cn.edu.haut.campus.feature.settings.parcel.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import cn.edu.haut.campus.core.campusservices.ParcelHubEngine
import cn.edu.haut.campus.core.campusservices.XiaomiAccountCredential
import cn.edu.haut.campus.core.database.ParcelItemEntity
import cn.edu.haut.campus.core.database.ParcelPickupResult
import cn.edu.haut.campus.core.database.ParcelSyncSource
import cn.edu.haut.campus.core.database.ParcelSyncStatus
import cn.edu.haut.campus.core.database.StationPickup
import cn.edu.haut.campus.core.database.isInTransitUi
import cn.edu.haut.campus.core.database.isPendingPickup
import cn.edu.haut.campus.core.database.isPickedUpUi
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.XPeachSegmentedTabs
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.parcel.state.ParcelHubUiAction
import cn.edu.haut.campus.feature.settings.parcel.state.ParcelHubUiState
import cn.edu.haut.campus.feature.settings.root.data.ui.isSecondaryLargeFontScale
import cn.edu.haut.campus.feature.settings.root.data.ui.toSecondaryCampusViewState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ParcelHubScreenContent(
    state: ParcelHubUiState,
    actions: ParcelHubUiAction,
    onBack: () -> Unit,
    displayZone: java.time.ZoneId = java.time.ZoneId.systemDefault(),
    parcelCardsContent: @Composable () -> Unit = {},
    parcelProvidersContent: @Composable () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val largeFont = isSecondaryLargeFontScale()
    val parcels = state.parcels

    var xiaomiAccounts by remember { mutableStateOf(actions.getXiaomiAccounts()) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var showEntryForm by remember { mutableStateOf(false) }
    var showXiaomiLoginDialog by remember { mutableStateOf(false) }
    var phoneManageAccount by remember { mutableStateOf<XiaomiAccountCredential?>(null) }
    var detailParcel by remember { mutableStateOf<ParcelItemEntity?>(null) }
    var syncingParcels by remember { mutableStateOf(false) }
    var aiConsentGranted by remember { mutableStateOf(false) }
    var feedbackBanner by remember { mutableStateOf<String?>(null) }

    var pendingPickup by remember(actions) { mutableStateOf<StationPickup?>(null) }
    var pickupBusy by remember(actions) { mutableStateOf(false) }

    fun updatePickup(label: String, write: suspend () -> ParcelPickupResult) {
        if (pickupBusy) return
        pickupBusy = true
        scope.launch {
            try {
                val result = write()
                feedbackBanner = "$label ${result.updatedCount} 件，跳过 ${result.skippedCount} 件"
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                feedbackBanner = "未能确认取件结果，请核对列表后重试"
            } finally {
                pickupBusy = false
            }
        }
    }

    fun refreshSource(source: ParcelSyncSource, showList: Boolean = false) {
        if (syncingParcels) return
        syncingParcels = true
        feedbackBanner = "正在更新${source.label}…"
        scope.launch {
            try {
                val result = actions.refreshParcelSource(source)
                feedbackBanner = result.summary(displayZone)
                if (showList && result.status == ParcelSyncStatus.SUCCESS) selectedTab = 0
            } finally {
                syncingParcels = false
            }
        }
    }

    fun reloadXiaomiAccounts() {
        xiaomiAccounts = actions.getXiaomiAccounts()
    }

    LaunchedEffect(actions) {
        pendingPickup = actions.takePickupConfirmation()
        actions.ensureDefaultReferencePluginsInstalled()
        reloadXiaomiAccounts()
    }

    if (showEntryForm) {
        ParcelEntryForm(
            actions = actions,
            parcels = parcels,
            onDismiss = { showEntryForm = false },
            onSaved = {
                showEntryForm = false
                selectedTab = 0
                feedbackBanner = "快递记录已保存"
            }
        )
        return
    }

    val readyParcels = remember(parcels) { parcels.filter { it.isPendingPickup() } }
    val inTransitParcels = remember(parcels) { parcels.filter { it.isInTransitUi() } }
    val pickedUpParcels = remember(parcels) { parcels.filter { it.isPickedUpUi() } }

    val viewState = state.matrix.toSecondaryCampusViewState(
        loadingTitle = stringResource(R.string.settings_sec_parcel_loading_title),
        offlineHasCachedContent = true
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
    ) {
        XPeachTopBar(
            title = stringResource(R.string.settings_sec_parcel_title),
            subtitle = stringResource(R.string.settings_sec_parcel_subtitle),
            navigationIcon = {
                XPeachIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.settings_sec_nav_back),
                    onClick = onBack,
                    modifier = Modifier.sizeIn(
                        minWidth = TouchTargetTokens.MinTouchTarget,
                        minHeight = TouchTargetTokens.MinTouchTarget
                    )
                )
            }
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.SectionGap),
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
        ) {
            CampusStateContainer(
                state = viewState,
                overlayContentOnPartialAndStale = true,
                overlayContentOnOffline = true
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
                ) {
                    val tabLabels = listOf(
                        stringResource(R.string.settings_sec_parcel_tab_list, parcels.size),
                        stringResource(R.string.settings_sec_parcel_tab_phones),
                        stringResource(R.string.settings_sec_parcel_tab_stations)
                    )
                    if (largeFont) {
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Sm),
                            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                        ) {
                            tabLabels.forEachIndexed { index, label ->
                                XPeachFilterPill(
                                    label = label,
                                    selected = selectedTab == index,
                                    compact = false,
                                    onClick = { selectedTab = index },
                                    modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                                )
                            }
                        }
                    } else {
                        XPeachSegmentedTabs(
                            items = tabLabels,
                            selectedIndex = selectedTab,
                            onSelect = { selectedTab = it }
                        )
                    }

                    feedbackBanner?.let { msg ->
                        XPeachCard(containerColor = XPeachTheme.secondaryAccentCardColor) {
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                            ) {
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                )
                                TextButton(
                                    onClick = { feedbackBanner = null },
                                    modifier = Modifier.defaultMinSize(
                                        minWidth = TouchTargetTokens.TextActionButtonMinWidth,
                                        minHeight = TouchTargetTokens.MinTouchTarget
                                    )
                                ) {
                                    Text(stringResource(R.string.settings_sec_action_acknowledge))
                                }
                            }
                        }
                    }

                    if (state.syncHistory.isNotEmpty()) {
                        XPeachCard(modifier = Modifier.fillMaxWidth()) {
                            state.syncHistory.forEach { result ->
                                Text(result.summary(displayZone), style = MaterialTheme.typography.bodySmall)
                                TextButton(
                                    enabled = !syncingParcels,
                                    onClick = { refreshSource(result.source) },
                                    modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                                ) {
                                    val action = if (result.canRetry) "重试" else "更新"
                                    Text("$action${result.source.label}")
                                }
                            }
                        }
                    }

                    state.pickupUndo?.let { receipt ->
                        TextButton(
                            enabled = !pickupBusy,
                            onClick = { updatePickup("已撤销") { actions.undoParcelPickup(receipt) } },
                            modifier = Modifier.heightIn(min = TouchTargetTokens.MinTouchTarget)
                        ) {
                            Text("撤销上次本机取件标记（${receipt.count} 件）")
                        }
                    }

                    when (selectedTab) {
                        0 -> {
                            if (ParcelHubEngine.xiaomiSyncAvailable) XiaomiQuickConnectCard(
                                xiaomiAccounts = xiaomiAccounts,
                                syncing = syncingParcels,
                                onOpenLogin = { showXiaomiLoginDialog = true },
                                onManagePhones = { acc -> phoneManageAccount = acc },
                                onSyncNow = { refreshSource(ParcelSyncSource.XIAOMI) }
                            )

                            ParcelSummaryActionCard(
                                readyCount = readyParcels.size,
                                inTransitCount = inTransitParcels.size,
                                largeFont = largeFont,
                                onAddClick = { showEntryForm = true }
                            )

                            parcelCardsContent()

                            if (parcels.isEmpty()) {
                                XPeachCard(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = stringResource(R.string.settings_sec_parcel_empty_title),
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(modifier = Modifier.height(SpacingTokens.Xs))
                                    Text(
                                        text = stringResource(R.string.settings_sec_parcel_empty_desc),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            for (item in parcels) {
                                ParcelItemCard(
                                    item = item,
                                    largeFont = largeFont,
                                    onMarkPickedUp = {
                                        updatePickup("已标记取件") { actions.markParcelPickedUp(item.id) }
                                    },
                                    onOpenTimeline = { detailParcel = item },
                                    onDelete = {
                                        scope.launch {
                                            actions.deleteParcelById(item.id)
                                            feedbackBanner = "已删除运单 ${item.trackingNumber}"
                                        }
                                    }
                                )
                            }
                        }

                        1 -> {
                            ParcelSourceSection(onAdd = { showEntryForm = true })
                            if (ParcelHubEngine.xiaomiSyncAvailable) XiaomiPhoneSyncIntroCard(
                                hasAccounts = xiaomiAccounts.isNotEmpty(),
                                syncing = syncingParcels,
                                onOpenLogin = { showXiaomiLoginDialog = true },
                                onSyncAll = { refreshSource(ParcelSyncSource.XIAOMI) }
                            )

                            parcelProvidersContent()

                            if (ParcelHubEngine.xiaomiSyncAvailable && xiaomiAccounts.isEmpty()) {
                                XPeachCard(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = "尚未登录小米账号",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Spacer(modifier = Modifier.height(SpacingTokens.Xs))
                                    Text(
                                        text = "点击上方「登录小米账号」，使用手机号验证码登录并绑定收件号码。",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            for (acc in xiaomiAccounts) {
                                XiaomiAccountCard(
                                    account = acc,
                                    syncing = syncingParcels,
                                    onManagePhones = { phoneManageAccount = acc },
                                    onSync = { refreshSource(ParcelSyncSource.XIAOMI, showList = true) },
                                    onRemove = {
                                        scope.launch {
                                            actions.removeXiaomiAccount(acc.id)
                                            reloadXiaomiAccounts()
                                            feedbackBanner = "已从本机移除此来源，已保存的快递仍可查看"
                                        }
                                    }
                                )
                            }
                        }

                        else -> {
                            ParcelStationGroupCard(
                                readyParcels = readyParcels,
                                inTransitCount = inTransitParcels.size,
                                pickedUpCount = pickedUpParcels.size,
                                largeFont = largeFont,
                                onMarkStationPickedUp = { if (!pickupBusy) pendingPickup = it }
                            )

                            ParcelRouteReminderAndStationsSection(
                                aiConsentGranted = aiConsentGranted,
                                onToggleAiConsent = { aiConsentGranted = it }
                            )
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(SpacingTokens.SectionLg))
        }
    }

    pendingPickup?.let { selection ->
        StationPickupDialog(
            selection = selection,
            onDismiss = { pendingPickup = null },
            onConfirm = { confirmed ->
                pendingPickup = null
                updatePickup("已标记取件") { actions.markAllStationParcelsPickedUp(confirmed) }
            }
        )
    }

    if (showXiaomiLoginDialog) {
        XiaomiLoginWebViewDialog(
            onDismiss = { showXiaomiLoginDialog = false },
            onLoginSuccess = { token, cUserId, accountId, detectedPhones ->
                scope.launch {
                    actions.saveXiaomiAccountFromWebLogin(
                        token = token,
                        cUserId = cUserId,
                        accountId = accountId,
                        detectedPhones = detectedPhones
                    ).onSuccess { saved ->
                        reloadXiaomiAccounts()
                        showXiaomiLoginDialog = false
                        if (saved.phones.isNotEmpty()) {
                            refreshSource(ParcelSyncSource.XIAOMI)
                        } else {
                            feedbackBanner = "小米账号登录成功！请继续在弹出面板中绑定您的收件手机号。"
                            phoneManageAccount = saved
                        }
                    }.onFailure { err ->
                        feedbackBanner = "保存小米登录凭证失败：${err.message}"
                    }
                }
            }
        )
    }

    phoneManageAccount?.takeIf { ParcelHubEngine.xiaomiSyncAvailable }?.let { targetAcc ->
        XiaomiPhoneBindDialog(
            account = targetAcc,
            actions = actions,
            onDismiss = {
                reloadXiaomiAccounts()
                phoneManageAccount = null
            },
            onAccountUpdated = { updated ->
                reloadXiaomiAccounts()
                phoneManageAccount = updated
            },
            onMessage = { msg -> feedbackBanner = msg }
        )
    }

    detailParcel?.let { item ->
        ParcelTimelineDialog(
            parcel = item,
            actions = actions,
            onDismiss = { detailParcel = null },
            onMessage = { msg -> feedbackBanner = msg }
        )
    }
}
