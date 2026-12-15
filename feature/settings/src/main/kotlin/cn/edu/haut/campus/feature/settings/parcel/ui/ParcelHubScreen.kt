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
import androidx.compose.material3.TextButton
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
import cn.edu.haut.campus.core.campusservices.XiaomiAccountCredential
import cn.edu.haut.campus.core.database.ParcelPickupResult
import cn.edu.haut.campus.core.database.StationPickup
import cn.edu.haut.campus.core.database.ParcelItemEntity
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
    parcelCardsContent: @Composable () -> Unit = {},
    parcelProvidersContent: @Composable () -> Unit = {}
) {
    val scope = rememberCoroutineScope()
    val largeFont = isSecondaryLargeFontScale()
    val parcels = state.parcels

    var xiaomiAccounts by remember { mutableStateOf(actions.getXiaomiAccounts()) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showXiaomiLoginDialog by remember { mutableStateOf(false) }
    var phoneManageAccount by remember { mutableStateOf<XiaomiAccountCredential?>(null) }
    var detailParcel by remember { mutableStateOf<ParcelItemEntity?>(null) }
    var syncingXiaomi by remember { mutableStateOf(false) }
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

    fun reloadXiaomiAccounts() {
        xiaomiAccounts = actions.getXiaomiAccounts()
    }

    LaunchedEffect(actions) {
        pendingPickup = actions.takePickupConfirmation()
        actions.ensureDefaultReferencePluginsInstalled()
        reloadXiaomiAccounts()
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
                        stringResource(R.string.settings_sec_parcel_tab_phones, xiaomiAccounts.size),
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
                            XiaomiQuickConnectCard(
                                xiaomiAccounts = xiaomiAccounts,
                                syncing = syncingXiaomi,
                                onOpenLogin = { showXiaomiLoginDialog = true },
                                onManagePhones = { acc -> phoneManageAccount = acc },
                                onSyncNow = {
                                    scope.launch {
                                        syncingXiaomi = true
                                        actions.syncXiaomiExpressPackages()
                                            .onSuccess { res -> feedbackBanner = res.message }
                                            .onFailure { err -> feedbackBanner = "小米快递同步失败：${err.message}" }
                                        syncingXiaomi = false
                                    }
                                }
                            )

                            ParcelSummaryActionCard(
                                readyCount = readyParcels.size,
                                inTransitCount = inTransitParcels.size,
                                largeFont = largeFont,
                                onAddClick = { showAddDialog = true }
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
                            XiaomiPhoneSyncIntroCard(
                                hasAccounts = xiaomiAccounts.isNotEmpty(),
                                syncing = syncingXiaomi,
                                onOpenLogin = { showXiaomiLoginDialog = true },
                                onSyncAll = {
                                    scope.launch {
                                        syncingXiaomi = true
                                        actions.syncXiaomiExpressPackages()
                                            .onSuccess { res -> feedbackBanner = res.message }
                                            .onFailure { err -> feedbackBanner = "同步失败：${err.message}" }
                                        syncingXiaomi = false
                                    }
                                }
                            )

                            parcelProvidersContent()

                            if (xiaomiAccounts.isEmpty()) {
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
                                    syncing = syncingXiaomi,
                                    onManagePhones = { phoneManageAccount = acc },
                                    onSync = {
                                        scope.launch {
                                            syncingXiaomi = true
                                            actions.syncXiaomiExpressPackages()
                                                .onSuccess { res ->
                                                    feedbackBanner = res.message
                                                    selectedTab = 0
                                                }
                                                .onFailure { err ->
                                                    feedbackBanner = "同步失败：${err.message}"
                                                }
                                            syncingXiaomi = false
                                        }
                                    },
                                    onRemove = {
                                        scope.launch {
                                            actions.removeXiaomiAccount(acc.id)
                                            reloadXiaomiAccounts()
                                            feedbackBanner = "已移除 ${acc.label}"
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
                            feedbackBanner = "已登录 ${saved.label} 并自动识别手机号 ${saved.maskedPhonesSummary}，正在同步快递…"
                            syncingXiaomi = true
                            actions.syncXiaomiExpressPackages()
                                .onSuccess { sum -> feedbackBanner = sum.message }
                                .onFailure { err -> feedbackBanner = "已登录 ${saved.label}，自动同步提示：${err.message}" }
                            syncingXiaomi = false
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

    phoneManageAccount?.let { targetAcc ->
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

    if (showAddDialog) {
        AddParcelDialog(
            actions = actions,
            onDismiss = { showAddDialog = false },
            onSaved = { msg ->
                showAddDialog = false
                feedbackBanner = msg
            },
            onError = { msg -> feedbackBanner = msg }
        )
    }
}
