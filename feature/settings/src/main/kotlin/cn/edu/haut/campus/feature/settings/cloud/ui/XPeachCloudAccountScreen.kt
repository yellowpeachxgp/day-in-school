package cn.edu.haut.campus.feature.settings.cloud.ui

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaButton as Button
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaFilledTonalButton as FilledTonalButton
import androidx.compose.material3.MaterialTheme
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaOutlinedButton as OutlinedButton
import androidx.compose.material3.Text
import cn.edu.haut.campus.core.designsystem.xiaxia.XiaxiaTextButton as TextButton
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cn.edu.haut.campus.core.campusservices.CloudLogoutException
import cn.edu.haut.campus.core.database.CloudUnlinkConfirmation
import cn.edu.haut.campus.core.database.CloudUnlinkResult
import cn.edu.haut.campus.core.database.LibraryBookingPlanEntity
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachSegmentedTabs
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.components.CampusStateContainer
import cn.edu.haut.campus.core.designsystem.tokens.RadiusTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.core.designsystem.tokens.TouchTargetTokens
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.cloud.state.XPeachCloudUiAction
import cn.edu.haut.campus.feature.settings.cloud.state.XPeachCloudUiState
import cn.edu.haut.campus.feature.settings.plugin.state.PluginManagementUiAction
import cn.edu.haut.campus.feature.settings.plugin.state.PluginManagementUiState
import cn.edu.haut.campus.feature.settings.plugin.ui.PluginManagementScreen
import cn.edu.haut.campus.feature.settings.root.data.ui.isSecondaryLargeFontScale
import cn.edu.haut.campus.feature.settings.root.data.ui.toSecondaryCampusViewState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun XPeachCloudAccountScreenContent(
    state: XPeachCloudUiState,
    actions: XPeachCloudUiAction,
    profileGeneration: Long,
    cloudGeneration: Long?,
    onBack: () -> Unit,
    onNavigateToCloudSeatBooking: () -> Unit = {},
    pluginManagementState: PluginManagementUiState = PluginManagementUiState(),
    onPluginManagementAction: (PluginManagementUiAction) -> Unit = {},
    login: NativeCloudLogin = nativeCloudLogin
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val largeFont = isSecondaryLargeFontScale()
    val cloudBinding = state.accountBookings?.binding
    val bookingPlans = state.accountBookings?.plans.orEmpty()
    val plugins = state.plugins

    var selectedTab by remember { mutableIntStateOf(0) }
    var showBindDialog by remember { mutableStateOf(false) }
    var isSyncingSnapshot by remember(cloudGeneration) { mutableStateOf(false) }
    var feedbackBanner by remember(cloudGeneration) { mutableStateOf<String?>(null) }
    var unlinkConfirmation by remember(actions) { mutableStateOf<CloudUnlinkConfirmation?>(null) }
    var isCheckingUnlink by remember(actions) { mutableStateOf(false) }
    var resumingBrowserLogin by remember(actions) { mutableStateOf(false) }
    val receivedBrowserLogin by CloudBrowserLogin.receivedCallbacks.collectAsStateWithLifecycle()

    fun reportUnlink(action: suspend () -> CloudUnlinkResult) {
        if (isCheckingUnlink) return
        isCheckingUnlink = true
        scope.launch {
            try {
                feedbackBanner = action().feedbackText()
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                feedbackBanner = "未能确认本机提交结果，请核验解绑状态。"
            } finally {
                isCheckingUnlink = false
            }
        }
    }

    fun resumeBrowserLogin() {
        if (showBindDialog || resumingBrowserLogin || !actions.isCurrentProfileSession()) return
        val pending = CloudBrowserLogin.current(actions.profileId, profileGeneration) ?: return
        resumingBrowserLogin = true
        scope.launch {
            try {
                val profile = CloudBrowserLogin.consume(pending, actions) ?: return@launch
                actions.saveVerifiedXpeachCloudAccount(profile, pending.owner)
            } catch (failure: Exception) {
                if (failure is CancellationException) throw failure
                if (actions.isCurrentProfileSession()) feedbackBanner = "浏览器登录未完成，请重新发起"
            } finally {
                resumingBrowserLogin = false
            }
        }
    }

    LaunchedEffect(receivedBrowserLogin, resumingBrowserLogin, showBindDialog) {
        val received = receivedBrowserLogin
        if (received != null && received === CloudBrowserLogin.current(actions.profileId, profileGeneration)) {
            resumeBrowserLogin()
        }
    }

    DisposableEffect(lifecycleOwner, actions, showBindDialog) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeBrowserLogin()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(actions) {
        actions.ensureDefaultReferencePluginsInstalled()
        runCatching { actions.syncWithCampusCloud() }
        actions.refreshXpeachWalletBalance()
    }

    val viewState = state.matrix.toSecondaryCampusViewState(
        loadingTitle = stringResource(R.string.settings_sec_cloud_loading_title),
        offlineHasCachedContent = true
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
    ) {
        XPeachTopBar(
            title = stringResource(R.string.settings_sec_cloud_title),
            subtitle = stringResource(R.string.settings_sec_cloud_subtitle),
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
                    XPeachSegmentedTabs(
                        items = listOf(
                            stringResource(R.string.settings_sec_cloud_tab_account),
                            stringResource(R.string.settings_sec_cloud_tab_extensions, plugins.size)
                        ),
                        selectedIndex = selectedTab,
                        onSelect = { selectedTab = it }
                    )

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

                    if (selectedTab == 0) {
                        if (state.cloudUnlinkNeedsVerification) {
                            XPeachCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = stringResource(R.string.settings_sec_cloud_unlink_pending_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    modifier = Modifier.semantics { heading() }
                                )
                                Text(
                                    text = stringResource(R.string.settings_sec_cloud_unlink_pending_desc),
                                    style = MaterialTheme.typography.bodySmall
                                )
                                TextButton(
                                    enabled = !isCheckingUnlink,
                                    onClick = { reportUnlink { actions.verifyPendingCloudUnlink() } },
                                    modifier = Modifier.defaultMinSize(
                                        minWidth = TouchTargetTokens.TextActionButtonMinWidth,
                                        minHeight = TouchTargetTokens.MinTouchTarget
                                    )
                                ) {
                                    Text(stringResource(R.string.settings_sec_cloud_unlink_verify_btn))
                                }
                            }
                        }

                        XPeachCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = stringResource(R.string.settings_sec_cloud_service_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.semantics { heading() }
                            )
                            Spacer(modifier = Modifier.height(SpacingTokens.Xs))
                            Text(
                                text = stringResource(R.string.settings_sec_cloud_service_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        val binding = cloudBinding
                        if (binding == null) {
                            XPeachCard(modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = stringResource(R.string.settings_sec_cloud_not_logged_in),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.semantics { heading() }
                                )
                                Spacer(modifier = Modifier.height(SpacingTokens.Xs))
                                Text(
                                    text = stringResource(R.string.settings_sec_cloud_not_logged_in_desc),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(SpacingTokens.Regular))
                                val loginBtn: @Composable (Modifier) -> Unit = { mod ->
                                    Button(
                                        enabled = !resumingBrowserLogin,
                                        onClick = { showBindDialog = true },
                                        shape = RoundedCornerShape(RadiusTokens.Control),
                                        contentPadding = PaddingValues(
                                            horizontal = SpacingTokens.Lg,
                                            vertical = SpacingTokens.Regular
                                        ),
                                        modifier = mod.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                                    ) {
                                        Text(stringResource(R.string.settings_sec_cloud_login_btn))
                                    }
                                }
                                val workbenchBtn: @Composable (Modifier) -> Unit = { mod ->
                                    FilledTonalButton(
                                        onClick = onNavigateToCloudSeatBooking,
                                        shape = RoundedCornerShape(RadiusTokens.Control),
                                        contentPadding = PaddingValues(
                                            horizontal = SpacingTokens.Lg,
                                            vertical = SpacingTokens.Regular
                                        ),
                                        modifier = mod.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                                    ) {
                                        Text(stringResource(R.string.settings_sec_cloud_workbench_btn))
                                    }
                                }
                                if (largeFont) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
                                    ) {
                                        loginBtn(Modifier.fillMaxWidth())
                                        workbenchBtn(Modifier.fillMaxWidth())
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Regular)
                                    ) {
                                        loginBtn(Modifier.weight(1f))
                                        workbenchBtn(Modifier.weight(1f))
                                    }
                                }
                                Spacer(modifier = Modifier.height(SpacingTokens.Md))
                                OutlinedButton(
                                    onClick = {
                                        runCatching {
                                            context.startActivity(
                                                Intent(
                                                    Intent.ACTION_VIEW,
                                                    Uri.parse("https://campus.yellowpeachxgp.com/reservations")
                                                ).apply {
                                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                }
                                            )
                                        }
                                    },
                                    shape = RoundedCornerShape(RadiusTokens.Control),
                                    contentPadding = PaddingValues(
                                        horizontal = SpacingTokens.Lg,
                                        vertical = SpacingTokens.Regular
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                                ) {
                                    Text(stringResource(R.string.settings_sec_cloud_open_web_btn))
                                }
                            }
                        } else {
                            XPeachCard(modifier = Modifier.fillMaxWidth()) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(end = SpacingTokens.Regular),
                                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                                    ) {
                                        Text(
                                            text = binding.displayName,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.semantics { heading() }
                                        )
                                        Text(
                                            text = "ID: ${binding.ssoSubject}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    XPeachStatusDotText(
                                        text = stringResource(R.string.settings_sec_cloud_logged_in_badge),
                                        dotColor = XPeachTheme.readablePrimary
                                    )
                                }

                                XPeachInsetDivider(verticalPadding = SpacingTokens.Regular)

                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
                                ) {
                                    Text(
                                        text = stringResource(R.string.settings_sec_cloud_balance_label),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.align(Alignment.CenterVertically)
                                    )
                                    Text(
                                        text = "%.2f 🍑".format(binding.peachBalanceMicropeach / 10_000.0),
                                        style = MaterialTheme.typography.titleLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = XPeachTheme.readablePrimary
                                    )
                                }
                                Spacer(modifier = Modifier.height(SpacingTokens.Xs))
                                Text(
                                    text = stringResource(R.string.settings_sec_cloud_balance_note),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Spacer(modifier = Modifier.height(SpacingTokens.Lg))
                                Button(
                                    onClick = onNavigateToCloudSeatBooking,
                                    shape = RoundedCornerShape(RadiusTokens.Control),
                                    contentPadding = PaddingValues(
                                        horizontal = SpacingTokens.Xl,
                                        vertical = SpacingTokens.Regular
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                                ) {
                                    Text(stringResource(R.string.settings_sec_cloud_enter_workbench))
                                }

                                TextButton(
                                    enabled = !isCheckingUnlink && !resumingBrowserLogin,
                                    onClick = { showBindDialog = true },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                                ) {
                                    Text(stringResource(R.string.settings_sec_cloud_switch_login))
                                }

                                Spacer(modifier = Modifier.height(SpacingTokens.Md))
                                FilledTonalButton(
                                    enabled = !isSyncingSnapshot,
                                    onClick = {
                                        scope.launch {
                                            isSyncingSnapshot = true
                                            val snap = actions.syncWithCampusCloud().getOrNull()
                                            val refreshed = actions.refreshXpeachWalletBalance()
                                            isSyncingSnapshot = false
                                            if (snap != null || refreshed != null) {
                                                val bal = snap?.peachBalance ?: refreshed
                                                    ?: (binding.peachBalanceMicropeach / 10_000.0)
                                                val summary = snap?.syncSummaryMessage?.takeIf { it.isNotBlank() }
                                                    ?: "已完成云端同步"
                                                feedbackBanner = "$summary（当前余额 %.2f 🍑）".format(bal)
                                            } else {
                                                feedbackBanner = "云端繁忙，已保留本地数据（当前余额 %.2f 🍑）".format(
                                                    binding.peachBalanceMicropeach / 10_000.0
                                                )
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(RadiusTokens.Control),
                                    contentPadding = PaddingValues(
                                        horizontal = SpacingTokens.Xl,
                                        vertical = SpacingTokens.Regular
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                                ) {
                                    Text(
                                        text = if (isSyncingSnapshot) {
                                            stringResource(R.string.settings_sec_cloud_syncing)
                                        } else {
                                            stringResource(R.string.settings_sec_cloud_sync_btn)
                                        }
                                    )
                                }

                                Spacer(modifier = Modifier.height(SpacingTokens.Md))
                                val refreshBalBtn: @Composable (Modifier) -> Unit = { mod ->
                                    FilledTonalButton(
                                        onClick = {
                                            scope.launch {
                                                val refreshed = actions.refreshXpeachWalletBalance()
                                                feedbackBanner = if (refreshed != null) {
                                                    "已同步最新余额：%.2f 🍑".format(refreshed)
                                                } else {
                                                    "当前余额：%.2f 🍑".format(binding.peachBalanceMicropeach / 10_000.0)
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(RadiusTokens.Control),
                                        contentPadding = PaddingValues(
                                            horizontal = SpacingTokens.Md,
                                            vertical = SpacingTokens.Md
                                        ),
                                        modifier = mod.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                                    ) {
                                        Text(stringResource(R.string.settings_sec_cloud_refresh_balance))
                                    }
                                }
                                val webBtn: @Composable (Modifier) -> Unit = { mod ->
                                    OutlinedButton(
                                        onClick = {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(
                                                        Intent.ACTION_VIEW,
                                                        Uri.parse("https://campus.yellowpeachxgp.com/reservations")
                                                    ).apply {
                                                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                    }
                                                )
                                            }
                                        },
                                        shape = RoundedCornerShape(RadiusTokens.Control),
                                        contentPadding = PaddingValues(
                                            horizontal = SpacingTokens.Md,
                                            vertical = SpacingTokens.Md
                                        ),
                                        modifier = mod.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                                    ) {
                                        Text(stringResource(R.string.settings_sec_cloud_web_short))
                                    }
                                }
                                val unlinkBtn: @Composable (Modifier) -> Unit = { mod ->
                                    OutlinedButton(
                                        enabled = !isCheckingUnlink && !state.cloudUnlinkNeedsVerification,
                                        onClick = {
                                            isCheckingUnlink = true
                                            scope.launch {
                                                try {
                                                    unlinkConfirmation = actions.prepareCloudUnlink(binding.cloudUserId)
                                                } catch (error: Exception) {
                                                    if (error is CancellationException) throw error
                                                    feedbackBanner = (error as? CloudLogoutException)?.message
                                                        ?: "无法读取当前授权状态，请重新打开解绑确认。"
                                                } finally {
                                                    isCheckingUnlink = false
                                                }
                                            }
                                        },
                                        shape = RoundedCornerShape(RadiusTokens.Control),
                                        contentPadding = PaddingValues(
                                            horizontal = SpacingTokens.Md,
                                            vertical = SpacingTokens.Md
                                        ),
                                        modifier = mod.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_sec_cloud_unlink_global),
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }

                                if (largeFont) {
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                                    ) {
                                        refreshBalBtn(Modifier.fillMaxWidth())
                                        webBtn(Modifier.fillMaxWidth())
                                        unlinkBtn(Modifier.fillMaxWidth())
                                    }
                                } else {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(SpacingTokens.Md)
                                    ) {
                                        refreshBalBtn(Modifier.weight(1f))
                                        webBtn(Modifier.weight(1f))
                                        unlinkBtn(Modifier.weight(1f))
                                    }
                                }
                            }
                        }

                        val cloudPlans = bookingPlans.filter { it.executionMode == "CLOUD_HOSTED" }
                        if (cloudPlans.isNotEmpty()) {
                            CloudBookingHistoryCard(
                                cloudPlans = cloudPlans,
                                isSyncingSnapshot = isSyncingSnapshot,
                                onNavigateToCloudSeatBooking = onNavigateToCloudSeatBooking,
                                onReconfirm = {
                                    scope.launch {
                                        isSyncingSnapshot = true
                                        val res = actions.reconfirmAndRestoreCloudBookingPlans()
                                        isSyncingSnapshot = false
                                        feedbackBanner = res.fold(
                                            onSuccess = { snap ->
                                                "已重新确认学校授权并恢复云端同步（当前余额 %.2f 🍑）".format(snap.peachBalance)
                                            },
                                            onFailure = { err ->
                                                err.message ?: "重新确认授权失败，请稍后重试"
                                            }
                                        )
                                    }
                                }
                            )
                        }
                    } else {
                        XPeachCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = stringResource(R.string.settings_sec_cloud_extensions_title),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.semantics { heading() }
                            )
                            Spacer(modifier = Modifier.height(SpacingTokens.Sm))
                            Text(
                                text = stringResource(R.string.settings_sec_cloud_extensions_desc),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        PluginManagementScreen(
                            state = pluginManagementState,
                            onAction = onPluginManagementAction
                        )

                        val legacyUnverifiedPlugins = plugins.filter { it.status == "LEGACY_UNVERIFIED" }
                        legacyUnverifiedPlugins.forEach { legacy ->
                            XPeachCard(modifier = Modifier.fillMaxWidth()) {
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Sm)
                                ) {
                                    Column(modifier = Modifier.padding(end = SpacingTokens.Regular)) {
                                        Text(
                                            text = legacy.name,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = stringResource(R.string.settings_sec_cloud_legacy_unverified_desc),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            scope.launch {
                                                actions.removeExtensionPlugin(legacy.pluginId)
                                                feedbackBanner = "已移除未验证遗留扩展"
                                            }
                                        },
                                        shape = RoundedCornerShape(RadiusTokens.Control),
                                        modifier = Modifier.heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
                                    ) {
                                        Text(
                                            text = stringResource(R.string.settings_sec_cloud_remove_btn),
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(SpacingTokens.SectionLg))
        }
    }

    unlinkConfirmation?.let { confirmation ->
        XPeachAlertDialog(
            onDismissRequest = { unlinkConfirmation = null },
            title = { Text(stringResource(R.string.settings_sec_cloud_unlink_confirm_title)) },
            text = { Text(stringResource(R.string.settings_sec_cloud_unlink_confirm_desc)) },
            dismissButton = {
                TextButton(
                    onClick = { unlinkConfirmation = null },
                    modifier = Modifier.defaultMinSize(
                        minWidth = TouchTargetTokens.TextActionButtonMinWidth,
                        minHeight = TouchTargetTokens.ActionButtonMinHeight
                    )
                ) {
                    Text(stringResource(R.string.settings_sec_action_cancel))
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        unlinkConfirmation = null
                        reportUnlink { actions.unlinkXpeachCloudAccountAndRevokeCloudPlans(confirmation) }
                    },
                    modifier = Modifier.defaultMinSize(
                        minWidth = TouchTargetTokens.TextActionButtonMinWidth,
                        minHeight = TouchTargetTokens.ActionButtonMinHeight
                    )
                ) {
                    Text(stringResource(R.string.settings_sec_cloud_unlink_confirm_btn))
                }
            }
        )
    }
    if (showBindDialog) {
        XpeachNativeOidcLoginDialog(
            actions = actions,
            profileGeneration = profileGeneration,
            login = login,
            onDismiss = { showBindDialog = false }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CloudBookingHistoryCard(
    cloudPlans: List<LibraryBookingPlanEntity>,
    isSyncingSnapshot: Boolean,
    onNavigateToCloudSeatBooking: () -> Unit,
    onReconfirm: () -> Unit
) {
    val hasNeedsReconfirmation = cloudPlans.any { it.status == "NEEDS_RECONFIRMATION" }
    XPeachCard(modifier = Modifier.fillMaxWidth()) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs)
        ) {
            Text(
                text = stringResource(R.string.settings_sec_cloud_records_title, cloudPlans.size),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .semantics { heading() }
            )
            TextButton(
                onClick = onNavigateToCloudSeatBooking,
                modifier = Modifier.defaultMinSize(
                    minWidth = TouchTargetTokens.TextActionButtonMinWidth,
                    minHeight = TouchTargetTokens.MinTouchTarget
                )
            ) {
                Text(stringResource(R.string.settings_sec_cloud_manage_booking))
            }
        }
        if (hasNeedsReconfirmation) {
            Spacer(modifier = Modifier.height(SpacingTokens.Md))
            FilledTonalButton(
                enabled = !isSyncingSnapshot,
                onClick = onReconfirm,
                shape = RoundedCornerShape(RadiusTokens.Control),
                contentPadding = PaddingValues(
                    horizontal = SpacingTokens.CardInnerHorizontal,
                    vertical = SpacingTokens.Md
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = TouchTargetTokens.ActionButtonMinHeight)
            ) {
                Text(stringResource(R.string.settings_sec_cloud_reconfirm_btn))
            }
        }
        Spacer(modifier = Modifier.height(SpacingTokens.Xs))
        cloudPlans.forEachIndexed { idx, plan ->
            if (idx > 0) {
                XPeachInsetDivider(verticalPadding = SpacingTokens.Md)
            } else {
                Spacer(modifier = Modifier.height(SpacingTokens.Xs))
            }
            val friendlyStatus = when (plan.status) {
                "CONFIRMED" -> "抢座成功"
                "DELEGATION_STOPPED_SCHOOL_CONFIRMED" -> "委托已停止，但学校预约已成功（请核对或按需退座）"
                "DELEGATION_STOPPED_RESULT_UNKNOWN" -> "委托已停止，结果待核对"
                "RESULT_UNKNOWN" -> "结果待核对（核实前不重试、不扣费）"
                "SCHOOL_CANCELLED" -> "学校端已确认取消预约"
                "CANCEL_RESULT_UNKNOWN" -> "退座结果待核对"
                "NEEDS_RECONFIRMATION" -> "需要重新确认授权（点击上方按钮恢复同步）"
                "FINAL_CHECK_OK" -> "就绪检查通过，等待准点抢座"
                "PRECHECK_OK" -> "已完成登录保活，等待开抢"
                "ARMED" -> "定时任务待命（未命中不消耗配额）"
                "CANCELLED" -> "已停止委托（未消耗配额）"
                else -> plan.lastDiagnosticMessage ?: "处理中"
            }
            val payLabel = when (plan.paymentState) {
                "PAID" -> "已结算 (${plan.priceMicropeach / 10_000.0} 🍑)"
                "HELD_PENDING_REVIEW" -> "未自动扣费（待核对）"
                "REFUNDED" -> "已退还 🍑"
                "DEBIT_PENDING" -> "成功后扣除 1 🍑"
                "PAYMENT_DUE" -> "余额不足待补齐"
                else -> "未扣费"
            }
            val areaText = plan.preferredAreaName.trim().takeIf {
                it.isNotEmpty() && !it.equals("null", ignoreCase = true)
            } ?: "图书馆自习区"
            val seatText = plan.preferredSeatLabel.trim().takeIf {
                it.isNotEmpty() && !it.equals("null", ignoreCase = true)
            } ?: "自动优选"
            val dotColor = when (plan.status) {
                "CONFIRMED" -> MaterialTheme.colorScheme.tertiary
                "DELEGATION_STOPPED_SCHOOL_CONFIRMED",
                "DELEGATION_STOPPED_RESULT_UNKNOWN",
                "RESULT_UNKNOWN",
                "CANCEL_RESULT_UNKNOWN",
                "NEEDS_RECONFIRMATION" -> MaterialTheme.colorScheme.error
                "CANCELLED", "SCHOOL_CANCELLED" -> MaterialTheme.colorScheme.outline
                else -> XPeachTheme.readablePrimary
            }

            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Compact)
            ) {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xxs)
                ) {
                    val repeatTag = if (plan.repeatDays > 1) {
                        " · 连续${plan.repeatDays}天(剩${plan.remainingDays}天)"
                    } else {
                        ""
                    }
                    Text(
                        text = "${plan.targetLocalDate} ${plan.targetLocalTime}$repeatTag",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(end = SpacingTokens.Md)
                    )
                    Text(
                        text = payLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = XPeachTheme.readablePrimary,
                        fontWeight = FontWeight.Medium
                    )
                }
                Text(
                    text = "$areaText · ${seatText}号座",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                XPeachStatusDotText(
                    text = friendlyStatus,
                    dotColor = dotColor
                )
            }
        }
    }
}

private fun CloudUnlinkResult.feedbackText(): String = when (this) {
    CloudUnlinkResult.COMPLETED -> "云端已确认解绑，并撤回未执行的云端预约授权。"
    CloudUnlinkResult.SESSION_CHANGED -> "当前会话已变化，原解绑动作已结束。"
    CloudUnlinkResult.AUTH_REQUIRED -> "原会话已失效，解绑动作已结束。请重新登录后按需确认。"
    CloudUnlinkResult.NEEDS_CONFIRMATION -> "云端授权状态已变化。若仍需解绑，请重新确认。"
    CloudUnlinkResult.SESSION_STILL_ACTIVE -> "原会话仍有效。若仍需解绑，请重新确认。"
    CloudUnlinkResult.REJECTED -> "云端拒绝了本次解绑。请重新读取授权状态。"
    CloudUnlinkResult.PENDING_VERIFICATION -> "解绑结果尚未确认，请联网后核验。"
    CloudUnlinkResult.ENDED_UNVERIFIED -> "原动作已结束，解绑结果仍未确认。请重新登录后查看当前状态。"
}
