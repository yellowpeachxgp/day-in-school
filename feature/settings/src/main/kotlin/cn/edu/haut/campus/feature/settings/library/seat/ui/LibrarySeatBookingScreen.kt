/*
 * Adapted in part from HAUTPocket (https://github.com/rainthink-vanilla/HAUTPocket)
 * Commit: aa83d6f7200ebde4a816e91191f19d9990563362
 * Copyright (c) 2026 HAUTPocket contributors
 * Licensed under the MIT License (see licenses/HAUTPocket-MIT.txt).
 */
package cn.edu.haut.campus.feature.settings.library.seat.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.net.http.SslError
import android.os.Build
import android.webkit.SslErrorHandler
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import cn.edu.haut.campus.core.database.LibrarySeatAlarmSubsystem
import cn.edu.haut.campus.core.database.LocalSeatPermissionSnapshot
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import cn.edu.haut.campus.core.campusservices.BookingExecutionMode
import cn.edu.haut.campus.core.campusservices.CampusCloudOidcHelper
import cn.edu.haut.campus.core.campusservices.DualEngineReservationPlanner
import cn.edu.haut.campus.core.campusservices.HautLibrarySeatAuthClient
import cn.edu.haut.campus.core.campusservices.LibraryRegionSeatsSnapshot
import cn.edu.haut.campus.core.campusservices.LibrarySeatBookingRecord
import cn.edu.haut.campus.core.campusservices.LibrarySeatBookingStatus
import cn.edu.haut.campus.core.campusservices.LibrarySeatItem
import cn.edu.haut.campus.core.campusservices.LibrarySeatOverviewSnapshot
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionState
import cn.edu.haut.campus.core.campusservices.LibraryStudyRegionItem
import cn.edu.haut.campus.core.campusservices.OfficialServiceRoutePolicy
import cn.edu.haut.campus.core.campusservices.OfficialWebScripts
import cn.edu.haut.campus.core.campusservices.SafeWebNavigationPolicy
import cn.edu.haut.campus.core.campusservices.SchoolWebSessionManager
import cn.edu.haut.campus.core.campusservices.cleanNullLiteral
import cn.edu.haut.campus.core.campusservices.cleanNullableLiteral
import androidx.compose.foundation.verticalScroll
import cn.edu.haut.campus.core.campusservices.TripleScheduleStage
import cn.edu.haut.campus.core.database.CloudIdentityBindingEntity
import cn.edu.haut.campus.feature.settings.library.seat.state.LibrarySeatUiAction
import cn.edu.haut.campus.feature.settings.library.seat.state.LibrarySeatUiState
import cn.edu.haut.campus.core.database.LibraryBookingPlanEntity
import cn.edu.haut.campus.core.designsystem.XPeachAlertDialog
import cn.edu.haut.campus.core.designsystem.XPeachCard
import cn.edu.haut.campus.core.designsystem.XPeachFilterPill
import cn.edu.haut.campus.core.designsystem.XPeachGlassSurface
import cn.edu.haut.campus.core.designsystem.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachSegmentedTabs
import cn.edu.haut.campus.core.designsystem.XPeachStatusBadge
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.XPeachWell
import cn.edu.haut.campus.feature.settings.library.state.BookingDraftParams
import cn.edu.haut.campus.feature.settings.library.state.BookingDraftSnapshot
import cn.edu.haut.campus.feature.settings.library.state.BookingIdentityContext
import cn.edu.haut.campus.feature.settings.library.state.BookingSubmitEvent
import cn.edu.haut.campus.feature.settings.library.state.BookingSubmitPhase
import cn.edu.haut.campus.feature.settings.library.state.LibraryBookingDateState
import cn.edu.haut.campus.feature.settings.library.state.LibraryBookingPlanSubmitter
import cn.edu.haut.campus.feature.settings.library.state.LibraryBookingSubmitStateMachine
import cn.edu.haut.campus.feature.settings.library.state.PendingPriceReconfirmation
import cn.edu.haut.campus.feature.settings.library.state.parseLibrarySeatPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId
import java.util.UUID

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun LibrarySeatBookingScreenContent(
    state: LibrarySeatUiState,
    actions: LibrarySeatUiAction?,
    onBack: () -> Unit,
    initialViewMode: Int = 1,
    onNavigateToXpeachCloud: (() -> Unit)? = null,
    extensionSlotContent: @Composable () -> Unit = {}
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val prefs = state.prefs

    val initialCachedSnapshot = remember(actions) {
        actions?.readCachedLibrarySeatSession()?.also { cached ->
            HautLibrarySeatAuthClient.syncCasCookiesToWebView(
                casTgcCookie = cached.casTgcCookie,
                casJsessionId = cached.casJsessionId
            )
        }
    }

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var activeToken by remember { mutableStateOf(initialCachedSnapshot?.rawToken) }
    var sessionState by remember {
        mutableStateOf<LibrarySeatSessionState>(
            if (initialCachedSnapshot != null) {
                LibrarySeatSessionState.Authenticated(initialCachedSnapshot)
            } else if (actions != null) {
                LibrarySeatSessionState.Refreshing("正在自动登录图书馆选座系统…")
            } else {
                LibrarySeatSessionState.Idle
            }
        )
    }
    var initialWebLoadReady by remember {
        mutableStateOf(actions == null || initialCachedSnapshot != null)
    }
    var currentUrl by remember {
        mutableStateOf(OfficialServiceRoutePolicy.buildAuthenticatedSeatBookingUrl(initialCachedSnapshot?.rawToken))
    }
    var pendingReturnToSeatSelection by remember { mutableStateOf(true) }
    var openOfficialManagement by remember { mutableStateOf(false) }
    var showClearSessionDialog by remember { mutableStateOf(false) }
    var showBindCredentialDialog by remember { mutableStateOf(false) }
    var showRecordsDialog by remember { mutableStateOf(false) }
    var selectedBookingViewMode by remember(initialViewMode) {
        mutableIntStateOf(initialViewMode.coerceIn(0, 1))
    }
    var lastSilentReloginAttemptMs by remember { mutableLongStateOf(0L) }
    val bookingPlans = state.bookingPlans
    val cloudBinding = state.cloudBinding

    // 原生座位预约概览与动作控制状态
    var seatOverview by remember { mutableStateOf<LibrarySeatOverviewSnapshot?>(null) }
    var isRefreshingOverview by remember { mutableStateOf(false) }
    var actionFeedbackBanner by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var nowEpochMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    var inputStudentId by remember(prefs?.savedStudentId) {
        mutableStateOf(prefs?.savedStudentId.orEmpty())
    }
    var inputPassword by remember { mutableStateOf("") }
    var showPasswordPlain by remember { mutableStateOf(false) }
    var isSavingCredentials by remember { mutableStateOf(false) }

    fun refreshSeatOverviewAsync() {
        val repo = actions ?: return
        scope.launch {
            isRefreshingOverview = true
            repo.fetchLibrarySeatOverview().onSuccess { snapshot ->
                seatOverview = snapshot
            }
            isRefreshingOverview = false
        }
    }

    fun officialSeatUrl(): String = if (openOfficialManagement) {
        OfficialServiceRoutePolicy.buildAuthenticatedMySeatManageUrl(activeToken)
    } else {
        OfficialServiceRoutePolicy.buildAuthenticatedSeatBookingUrl(activeToken)
    }

    fun openOfficialSeatPage(manageBookings: Boolean) {
        showRecordsDialog = false
        openOfficialManagement = manageBookings
        pendingReturnToSeatSelection = !manageBookings
        if (selectedBookingViewMode == 0) webViewRef?.loadUrl(officialSeatUrl())
        selectedBookingViewMode = 0
    }

    fun applyAuthenticatedTokenToWebView(rawToken: String, reloadEntryUrl: Boolean) {
        val clean = HautLibrarySeatAuthClient.normalizeRawToken(rawToken)
        if (clean.isBlank()) return
        activeToken = clean
        val wv = webViewRef ?: return
        val syncScript = OfficialWebScripts.buildLibraryTokenSyncScript(
            rawToken = clean,
            navigateToSelectRoom = !openOfficialManagement
        )
        wv.evaluateJavascript(syncScript, null)
        if (reloadEntryUrl) {
            pendingReturnToSeatSelection = !openOfficialManagement
            wv.loadUrl(officialSeatUrl())
        }
    }

    fun triggerSilentSessionEnsure(forceRefresh: Boolean, reasonHint: String) {
        val repo = actions ?: return
        scope.launch {
            sessionState = LibrarySeatSessionState.Refreshing(reasonHint)
            val previousToken = activeToken
            val resultState = repo.ensureLibrarySeatSession(forceRefresh = forceRefresh)
            sessionState = resultState
            when (resultState) {
                is LibrarySeatSessionState.Authenticated -> {
                    val freshToken = resultState.snapshot.rawToken
                    val shouldReload = !initialWebLoadReady ||
                        forceRefresh ||
                        previousToken != freshToken ||
                        OfficialServiceRoutePolicy.isSchoolCasAuthUrl(currentUrl)
                    initialWebLoadReady = true
                    applyAuthenticatedTokenToWebView(
                        rawToken = freshToken,
                        reloadEntryUrl = shouldReload
                    )
                    refreshSeatOverviewAsync()
                }
                else -> {
                    initialWebLoadReady = true
                }
            }
        }
    }

    // 自动收起顶部操作反馈提示条（成功提示 5 秒，详细规则说明 9 秒）
    LaunchedEffect(actionFeedbackBanner) {
        val current = actionFeedbackBanner ?: return@LaunchedEffect
        delay(if (current.first) 5_000L else 9_000L)
        actionFeedbackBanner = null
    }

    // 1 秒级实时倒计时与后台状态同步（确保选座后 5 分钟免入馆取消倒计时实时跳动，且自动触发 T-30m / T-5m / T 三阶段抢座计划）
    LaunchedEffect(actions, sessionState, bookingPlans) {
        if (actions == null) return@LaunchedEffect
        var tickCount = 0
        while (isActive) {
            delay(1_000L)
            val now = System.currentTimeMillis()
            nowEpochMs = now
            tickCount++
            if (sessionState is LibrarySeatSessionState.Authenticated && tickCount % 10 == 0 && !isRefreshingOverview) {
                refreshSeatOverviewAsync()
            }
            for (plan in bookingPlans) {
                if (plan.status in setOf("CANCELLED", "CONFIRMED", "FAILED", "EXPIRED")) continue
                val isCloudPlan = plan.executionMode.equals(BookingExecutionMode.CLOUD_HOSTED.wireName, ignoreCase = true)
                when {
                    now >= plan.fireAtEpochMillis && plan.status in setOf("ARMED", "PRECHECK_OK", "FINAL_CHECK_OK") -> {
                        if (isCloudPlan) {
                            if (tickCount % 3 == 0) {
                                actions.syncWithCampusCloud()
                            }
                        } else {
                            val updated = actions.advanceBookingPlanStage(plan.id, TripleScheduleStage.FIRE).getOrNull()
                            if (updated?.status == "CONFIRMED") {
                                actionFeedbackBanner = true to (updated.lastDiagnosticMessage ?: "自动抢座成功！")
                                refreshSeatOverviewAsync()
                            } else if (updated?.status == "FAILED") {
                                actionFeedbackBanner = false to (updated.lastDiagnosticMessage ?: "自动抢座未命中")
                            }
                        }
                    }
                    now >= plan.finalCheckAtEpochMillis && now < plan.fireAtEpochMillis && plan.status in setOf("ARMED", "PRECHECK_OK") -> {
                        if (isCloudPlan) {
                            actions.syncWithCampusCloud()
                        } else {
                            actions.advanceBookingPlanStage(plan.id, TripleScheduleStage.FINAL_CHECK)
                        }
                    }
                    now >= plan.precheckAtEpochMillis && now < plan.finalCheckAtEpochMillis && plan.status == "ARMED" -> {
                        if (isCloudPlan) {
                            actions.syncWithCampusCloud()
                        } else {
                            actions.advanceBookingPlanStage(plan.id, TripleScheduleStage.PRECHECK)
                        }
                    }
                }
            }
        }
    }

    // 进入页面时自动登录并拉取当前预约与暂离状态，同时同步云端预约任务状态
    LaunchedEffect(actions) {
        if (actions != null) {
            triggerSilentSessionEnsure(
                forceRefresh = false,
                reasonHint = "正在自动登录图书馆选座系统…"
            )
            runCatching { actions.syncWithCampusCloud() }
        }
    }

    // 轮询监控网页是否弹出「登录已失效请重新登录」提示，发现即自动重登
    LaunchedEffect(webViewRef, initialWebLoadReady, prefs?.hasSavedCredentials, sessionState) {
        while (isActive) {
            delay(1_400L)
            val wv = webViewRef ?: continue
            if (!initialWebLoadReady || isLoading) continue
            val urlNow = wv.url.orEmpty()
            if (!urlNow.startsWith("https://wslib.haut.edu.cn")) continue
            wv.evaluateJavascript(OfficialWebScripts.LIBRARY_DETECT_AND_DISMISS_EXPIRED_MODAL_SCRIPT) { rawResult ->
                val cleanResult = rawResult?.trim()?.removeSurrounding("\"") ?: return@evaluateJavascript
                if (cleanResult == "EXPIRED_MODAL") {
                    val now = System.currentTimeMillis()
                    if (actions != null &&
                        prefs?.hasSavedCredentials == true &&
                        now - lastSilentReloginAttemptMs > 15_000L
                    ) {
                        lastSilentReloginAttemptMs = now
                        triggerSilentSessionEnsure(
                            forceRefresh = true,
                            reasonHint = "登录已过期，正在自动重新登录…"
                        )
                    } else if (actions != null && prefs?.hasSavedCredentials != true) {
                        sessionState = LibrarySeatSessionState.CredentialsRequired(
                            "请先登录学号，以后打开会自动保持登录"
                        )
                        showBindCredentialDialog = true
                    }
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        val activePlanCount = bookingPlans.count {
            it.status !in setOf("CANCELLED", "CONFIRMED", "FAILED", "EXPIRED", "SCHOOL_CANCELLED")
        }
        XPeachTopBar(
            title = if (selectedBookingViewMode == 1) "图书馆预约提醒" else "图书馆官方选座",
            subtitle = if (selectedBookingViewMode == 1) {
                "到点提醒 · 学校官方手动选座"
            } else {
                "河南工业大学图书馆官方选座页"
            },
            badgeText = if (activePlanCount > 0) "待执行 $activePlanCount" else null,
            navigationIcon = {
                XPeachIconButton(
                    icon = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "返回",
                    onClick = onBack
                )
            }
        )

        if (actions != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .padding(horizontal = 20.dp, vertical = 6.dp)
            ) {
                XPeachSegmentedTabs(
                    items = listOf(
                        if (activePlanCount > 0) "预约提醒 ($activePlanCount)" else "预约提醒",
                        "学校官方选座"
                    ),
                    selectedIndex = if (selectedBookingViewMode == 1) 0 else 1,
                    onSelect = { tabIdx ->
                        if (tabIdx == 0) selectedBookingViewMode = 1
                        else if (selectedBookingViewMode != 0) openOfficialSeatPage(manageBookings = false)
                    }
                )
            }
        }

        Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
            extensionSlotContent()
        }

        if (actions != null) {
            AnimatedContent(
                targetState = sessionState,
                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(140)) },
                label = "seatSessionStatusBanner"
            ) { state ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    when (state) {
                        is LibrarySeatSessionState.Refreshing -> {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    text = state.hint,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        is LibrarySeatSessionState.Authenticated -> {
                            val userLabel = state.snapshot.userInfo.userName.cleanNullLiteral().ifBlank {
                                state.snapshot.userInfo.userNo.cleanNullLiteral("已登录同学")
                            }
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                XPeachStatusDotText(
                                    text = "已登录",
                                    dotColor = XPeachTheme.readablePrimary
                                )
                                Text(
                                    text = userLabel,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    onClick = {
                                        lastSilentReloginAttemptMs = System.currentTimeMillis()
                                        triggerSilentSessionEnsure(
                                            forceRefresh = true,
                                            reasonHint = "正在刷新登录状态…"
                                        )
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Text("刷新", style = MaterialTheme.typography.labelSmall)
                                }
                                TextButton(
                                    onClick = { showBindCredentialDialog = true },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Text("换账号", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }

                        is LibrarySeatSessionState.CredentialsRequired -> {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(
                                onClick = { showBindCredentialDialog = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                modifier = Modifier.height(28.dp)
                            ) {
                                Text(
                                    "登录学号",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }

                        is LibrarySeatSessionState.AuthError -> {
                            Text(
                                text = state.message,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.error,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                TextButton(
                                    onClick = {
                                        lastSilentReloginAttemptMs = System.currentTimeMillis()
                                        triggerSilentSessionEnsure(
                                            forceRefresh = true,
                                            reasonHint = "正在重新登录…"
                                        )
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Text("重试", style = MaterialTheme.typography.labelSmall)
                                }
                                TextButton(
                                    onClick = { showBindCredentialDialog = true },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Text("改密码", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }

                        LibrarySeatSessionState.Idle -> Unit
                    }
                }
            }
        }

        // 操作反馈提示条（如：取消预约成功 / 短暂离成功 / 暂离返回成功 / 签退成功）
        AnimatedVisibility(
            visible = actionFeedbackBanner != null,
            enter = expandVertically(tween(200)) + fadeIn(tween(180)),
            exit = shrinkVertically(tween(180)) + fadeOut(tween(140))
        ) {
            actionFeedbackBanner?.let { (ok, msg) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            if (ok) MaterialTheme.colorScheme.secondaryContainer
                            else MaterialTheme.colorScheme.errorContainer
                        )
                        .padding(horizontal = 20.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = msg,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (ok) MaterialTheme.colorScheme.onSecondaryContainer
                        else MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = { actionFeedbackBanner = null },
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                        modifier = Modifier.height(24.dp)
                    ) {
                        Text("知道了", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        // 原生座位概览保留当前状态与历史，学校操作从官方入口办理。
        if (actions != null && sessionState is LibrarySeatSessionState.Authenticated) {
            val activeBooking = seatOverview?.currentBooking?.takeIf { it.isActive }
            val historyCount = (seatOverview?.inProgressBookings?.size ?: 0) + (seatOverview?.recentHistory?.size ?: 0)

            XPeachGlassSurface(
                shape = RoundedCornerShape(0.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                if (activeBooking != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val badgeColor = when (activeBooking.status) {
                                    LibrarySeatBookingStatus.FULFILLED -> MaterialTheme.colorScheme.tertiaryContainer
                                    LibrarySeatBookingStatus.LEAVING -> MaterialTheme.colorScheme.errorContainer
                                    else -> MaterialTheme.colorScheme.primaryContainer
                                }
                                val badgeTextColor = when (activeBooking.status) {
                                    LibrarySeatBookingStatus.FULFILLED -> MaterialTheme.colorScheme.onTertiaryContainer
                                    LibrarySeatBookingStatus.LEAVING -> MaterialTheme.colorScheme.onErrorContainer
                                    else -> MaterialTheme.colorScheme.onPrimaryContainer
                                }
                                Box(
                                    modifier = Modifier
                                        .background(badgeColor, RoundedCornerShape(6.dp))
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                ) {
                                    Text(
                                        text = activeBooking.status.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = badgeTextColor
                                    )
                                }
                                Text(
                                    text = activeBooking.displaySeatTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            TextButton(
                                onClick = { showRecordsDialog = true },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.height(26.dp)
                            ) {
                                Text("预约记录", style = MaterialTheme.typography.labelSmall)
                            }
                        }

                        Text(
                            text = "预约时段：${activeBooking.timeWindowText}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        if (activeBooking.status == LibrarySeatBookingStatus.FULFILLED) {
                            val remainSec = activeBooking.remainingSecondsBeforeStart(nowEpochMs)
                            if (remainSec != null && remainSec > 0L) {
                                val mm = remainSec / 60L
                                val ss = remainSec % 60L
                                Text(
                                    text = "免入馆取消剩余 %d分%02d秒（生效后未刷脸入馆不可直接取消）".format(mm, ss),
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.tertiary
                                )
                            } else if (activeBooking.hasStarted(nowEpochMs)) {
                                val nextSync = LibrarySeatBookingRecord.computeNextGateSyncTimeText(nowEpochMs)
                                Text(
                                    text = "预约已生效：已刷脸入馆预计 $nextSync 同步签到后可签退释放；未入馆需先过闸机签到。",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }

                        FilledTonalButton(
                            onClick = { openOfficialSeatPage(manageBookings = true) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text("前往学校管理座位", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isRefreshingOverview) "正在同步预约状态…" else "当前无预约",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            TextButton(
                                onClick = { openOfficialSeatPage(manageBookings = true) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.height(26.dp)
                            ) {
                                Text("学校官方入口", style = MaterialTheme.typography.labelSmall)
                            }
                            TextButton(
                                onClick = {
                                    refreshSeatOverviewAsync()
                                    showRecordsDialog = true
                                },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                modifier = Modifier.height(26.dp)
                            ) {
                                Text(
                                    if (historyCount > 0) "预约记录 ($historyCount)" else "预约记录",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }

        if (selectedBookingViewMode == 1 && actions != null) {
            AutomatedLibrarySeatBookingWorkbench(
                actions = actions,
                sessionState = sessionState,
                seatOverview = seatOverview,
                bookingPlans = bookingPlans,
                cloudBinding = cloudBinding,
                onOpenOfficialSelection = { openOfficialSeatPage(manageBookings = false) },
                onOpenOfficialManagement = { openOfficialSeatPage(manageBookings = true) },
                onRequireLogin = { showBindCredentialDialog = true },
                onNavigateToXpeachCloud = onNavigateToXpeachCloud,
                onRefreshSeatOverview = { refreshSeatOverviewAsync() },
                onFeedback = { ok, msg -> actionFeedbackBanner = ok to msg },
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            )
        } else {
            if (isLoading || !initialWebLoadReady) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (initialWebLoadReady) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            SchoolWebSessionManager.configureHardenedSchoolWebView(this, supportZoom = true)
                            webViewClient = object : WebViewClient() {
                                override fun shouldOverrideUrlLoading(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): Boolean {
                                    val targetUrl = request?.url?.toString().orEmpty()
                                    if (OfficialServiceRoutePolicy.isLibrarySeatOrigin(targetUrl) &&
                                        targetUrl.contains("/stage-api/api/caslogin/ticketlogin")
                                    ) {
                                        val fallbackUrl = targetUrl.replace(
                                            "/stage-api/api/caslogin/ticketlogin",
                                            "/spacelink/api/caslogin/ticketlogin"
                                        )
                                        view?.loadUrl(fallbackUrl)
                                        return true
                                    }
                                    val tokenInTarget = HautLibrarySeatAuthClient.extractTokenFromUrl(targetUrl)
                                    if (!tokenInTarget.isNullOrBlank()) {
                                        activeToken = tokenInTarget
                                        scope.launch {
                                            actions?.captureLibrarySeatWebToken(tokenInTarget)?.let { snap ->
                                                sessionState = LibrarySeatSessionState.Authenticated(snap)
                                                refreshSeatOverviewAsync()
                                            }
                                        }
                                    }
                                    if (OfficialServiceRoutePolicy.isSchoolCasAuthUrl(targetUrl)) {
                                        pendingReturnToSeatSelection = !openOfficialManagement
                                        val now = System.currentTimeMillis()
                                        val manualCaptchaRequired =
                                            (sessionState as? LibrarySeatSessionState.AuthError)?.requiresManualVerification == true
                                        if (actions != null &&
                                            prefs?.hasSavedCredentials == true &&
                                            !manualCaptchaRequired &&
                                            now - lastSilentReloginAttemptMs > 15_000L
                                        ) {
                                            lastSilentReloginAttemptMs = now
                                            triggerSilentSessionEnsure(
                                                forceRefresh = true,
                                                reasonHint = "Cookie 已过期，正在后台自动重登…"
                                            )
                                            return true
                                        }
                                    }
                                    return SafeWebNavigationPolicy.shouldBlockNavigation(request, view)
                                }

                                override fun shouldInterceptRequest(
                                    view: WebView?,
                                    request: WebResourceRequest?
                                ): WebResourceResponse? {
                                    return SafeWebNavigationPolicy.interceptSubresourceIfBlocked(
                                        request = request,
                                        allowCatalogCovers = false
                                    )
                                }

                                override fun onReceivedSslError(
                                    view: WebView?,
                                    handler: SslErrorHandler?,
                                    error: SslError?
                                ) {
                                    SafeWebNavigationPolicy.cancelOnSslError(handler, error)
                                }

                                override fun onPageStarted(
                                    view: WebView?,
                                    url: String?,
                                    favicon: android.graphics.Bitmap?
                                ) {
                                    super.onPageStarted(view, url, favicon)
                                    isLoading = true
                                    if (!url.isNullOrBlank()) {
                                        currentUrl = url
                                    }
                                    val tokenInUrl = if (OfficialServiceRoutePolicy.isLibrarySeatOrigin(url)) {
                                        HautLibrarySeatAuthClient.extractTokenFromUrl(url)
                                    } else {
                                        null
                                    }
                                    if (!tokenInUrl.isNullOrBlank()) {
                                        activeToken = tokenInUrl
                                        scope.launch {
                                            actions?.captureLibrarySeatWebToken(tokenInUrl)?.let { snap ->
                                                sessionState = LibrarySeatSessionState.Authenticated(snap)
                                                refreshSeatOverviewAsync()
                                            }
                                        }
                                    }
                                    if (OfficialServiceRoutePolicy.isSchoolCasAuthUrl(url)) {
                                        pendingReturnToSeatSelection = !openOfficialManagement
                                        val now = System.currentTimeMillis()
                                        val manualCaptchaRequired =
                                            (sessionState as? LibrarySeatSessionState.AuthError)?.requiresManualVerification == true
                                        if (actions != null &&
                                            prefs?.hasSavedCredentials == true &&
                                            !manualCaptchaRequired &&
                                            now - lastSilentReloginAttemptMs > 15_000L
                                        ) {
                                            lastSilentReloginAttemptMs = now
                                            view?.stopLoading()
                                            triggerSilentSessionEnsure(
                                                forceRefresh = true,
                                                reasonHint = "Cookie 已过期，正在后台自动重登…"
                                            )
                                            return
                                        }
                                    }
                                    // 在 wslib 页面脚本执行前预先写入持久化 Token 到 localStorage，防止首屏读取到旧失效 Token
                                    if (OfficialServiceRoutePolicy.isLibrarySeatOrigin(url) && !activeToken.isNullOrBlank()) {
                                        view?.evaluateJavascript(
                                            OfficialWebScripts.buildLibraryTokenSyncScript(
                                                rawToken = activeToken,
                                                navigateToSelectRoom = false
                                            ),
                                            null
                                        )
                                    }
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    super.onPageFinished(view, url)
                                    isLoading = false
                                    if (!url.isNullOrBlank()) {
                                        currentUrl = url
                                    }
                                    val shouldJumpToSelectRoom = pendingReturnToSeatSelection &&
                                        OfficialServiceRoutePolicy.isLibrarySeatIndexDocument(url)
                                    if (shouldJumpToSelectRoom) {
                                        pendingReturnToSeatSelection = false
                                    }
                                    if (OfficialServiceRoutePolicy.isLibrarySeatOrigin(url)) {
                                        view?.evaluateJavascript(
                                            OfficialWebScripts.buildLibraryTokenSyncScript(
                                                rawToken = activeToken,
                                                navigateToSelectRoom = shouldJumpToSelectRoom
                                            ),
                                            null
                                        )
                                        // 用户在网页内完成预约或切换页面后，自动同步顶部原生座位控制台状态
                                        refreshSeatOverviewAsync()
                                    }
                                    SchoolWebSessionManager.persistCookiesAsync()
                                }

                                override fun doUpdateVisitedHistory(
                                    view: WebView?,
                                    url: String?,
                                    isReload: Boolean
                                ) {
                                    super.doUpdateVisitedHistory(view, url, isReload)
                                    if (!url.isNullOrBlank()) {
                                        currentUrl = url
                                    }
                                    // uni-app 选座 H5 采用 #/seatPage/... 单页 Hash 路由切换，不会触发 onPageFinished；
                                    // 在路由变更（如选座成功跳转 AddBeatStatus 或进入 SeatBooking）时立即同步原生座位控制台与倒计时。
                                    if (OfficialServiceRoutePolicy.isLibrarySeatOrigin(url)) {
                                        view?.evaluateJavascript(
                                            OfficialWebScripts.buildLibraryTokenSyncScript(
                                                rawToken = activeToken,
                                                navigateToSelectRoom = false
                                            ),
                                            null
                                        )
                                        refreshSeatOverviewAsync()
                                    }
                                }
                            }
                            loadUrl(officialSeatUrl())
                            webViewRef = this
                        }
                    },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                )
            } else {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = "正在自动登录图书馆选座系统…",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // 底部辅助导航栏：仅在「网页选座」模式下显示（快速选座/定时模式下不占用底部空间）
        if (selectedBookingViewMode == 0) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surface)
                    .border(0.5.dp, MaterialTheme.colorScheme.outlineVariant)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(
                    onClick = {
                        val wv = webViewRef
                        if (wv?.canGoBack() == true) {
                            wv.goBack()
                        } else {
                            onBack()
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier.weight(0.9f)
                ) {
                    Text("后退", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium)
                }

                OutlinedButton(
                    onClick = {
                        refreshSeatOverviewAsync()
                        if (actions != null && prefs?.hasSavedCredentials == true) {
                            lastSilentReloginAttemptMs = System.currentTimeMillis()
                            triggerSilentSessionEnsure(
                                forceRefresh = false,
                                reasonHint = "正在刷新登录状态…"
                            )
                        }
                        webViewRef?.reload()
                    },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier.weight(0.9f)
                ) {
                    Text("刷新", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium)
                }

                FilledTonalButton(
                    onClick = {
                        val wv = webViewRef ?: return@FilledTonalButton
                        if (OfficialServiceRoutePolicy.isLibrarySeatIndexDocument(wv.url)) {
                            wv.evaluateJavascript(
                                OfficialWebScripts.buildLibraryTokenSyncScript(
                                    rawToken = activeToken,
                                    navigateToSelectRoom = true
                                ),
                                null
                            )
                            wv.evaluateJavascript(
                                OfficialWebScripts.LIBRARY_FORCE_CONTINUE_SEATS_SCRIPT,
                                null
                            )
                        } else {
                            pendingReturnToSeatSelection = true
                            wv.loadUrl(OfficialServiceRoutePolicy.buildAuthenticatedSeatBookingUrl(activeToken))
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1.15f)
                ) {
                    Text("选座列表", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium)
                }

                FilledTonalButton(
                    onClick = {
                        refreshSeatOverviewAsync()
                        val wv = webViewRef
                        if (wv != null && OfficialServiceRoutePolicy.isLibrarySeatIndexDocument(wv.url)) {
                            wv.evaluateJavascript(
                                OfficialWebScripts.buildLibraryTokenSyncScript(
                                    rawToken = activeToken,
                                    navigateToSelectRoom = false
                                ),
                                null
                            )
                            wv.evaluateJavascript(
                                OfficialWebScripts.LIBRARY_OPEN_MY_BOOKINGS_SCRIPT,
                                null
                            )
                        } else {
                            pendingReturnToSeatSelection = false
                            wv?.loadUrl(OfficialServiceRoutePolicy.buildAuthenticatedMySeatManageUrl(activeToken))
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier.weight(1.15f)
                ) {
                    Text("我的预约", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium)
                }

                OutlinedButton(
                    onClick = { showClearSessionDialog = true },
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                    modifier = Modifier.weight(0.95f)
                ) {
                    Text("重登", maxLines = 1, softWrap = false, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }

    // 展示学校预约记录与历史，并提供官方管理入口。
    if (showRecordsDialog) {
        val activeItems = remember(seatOverview) {
            val cur = seatOverview?.currentBooking
            val inProg = seatOverview?.inProgressBookings.orEmpty()
            (listOfNotNull(cur) + inProg).distinctBy { it.bookingId }.filter { it.isActive }
        }
        val historyItems = remember(seatOverview) {
            seatOverview?.recentHistory.orEmpty()
        }
        XPeachAlertDialog(
            onDismissRequest = { showRecordsDialog = false },
            title = { Text("我的座位预约与管理") },
            text = {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (activeItems.isEmpty() && historyItems.isEmpty()) {
                        Text(
                            text = if (isRefreshingOverview) "正在同步预约记录…" else "暂无预约记录。您可以在下方网页中选择阅览室与座位发起预约。",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 380.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            if (activeItems.isNotEmpty()) {
                                item {
                                    Text(
                                        text = "当前有效预约",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold,
                                        color = XPeachTheme.readablePrimary
                                    )
                                }
                                items(activeItems, key = { "active_${it.bookingId}" }) { item ->
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(
                                                XPeachTheme.primaryAccentCardColor,
                                                RoundedCornerShape(10.dp)
                                            )
                                            .border(0.75.dp, XPeachTheme.readablePrimary.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                                            .padding(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = item.displaySeatTitle,
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .padding(end = 8.dp)
                                            )
                                            Text(
                                                text = item.status.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = XPeachTheme.readablePrimary,
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                        Text(
                                            text = item.timeWindowText,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            TextButton(
                                                onClick = { openOfficialSeatPage(manageBookings = true) },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                modifier = Modifier.height(30.dp)
                                            ) {
                                                Text("前往学校管理座位", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                }
                            }

                            if (historyItems.isNotEmpty()) {
                                item {
                                    XPeachInsetDivider(verticalPadding = 2.dp)
                                    Text(
                                        text = "最近预约记录（点击可再次预约同区域）",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                                items(historyItems, key = { "his_${it.bookingId}" }) { item ->
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(
                                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                                                RoundedCornerShape(8.dp)
                                            )
                                            .clickable {
                                                val regionId = item.buildingLayerRegionId
                                                showRecordsDialog = false
                                                if (regionId != null && regionId > 0L) {
                                                    webViewRef?.evaluateJavascript(
                                                        "location.hash = '#/seatPage/SelectSeat/SelectSeat?id=$regionId';",
                                                        null
                                                    )
                                                }
                                            }
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = item.displaySeatTitle,
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium
                                            )
                                            Text(
                                                text = item.timeWindowText,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Text(
                                            text = item.status.label,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showRecordsDialog = false
                        val target = currentUrl.takeIf {
                            OfficialServiceRoutePolicy.isAllowedMainFrameUrl(it)
                        } ?: OfficialServiceRoutePolicy.SEAT_BOOKING_ENTRY_URL
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(target)).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            )
                        }
                    }
                ) {
                    Text("系统浏览器打开")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRecordsDialog = false }) {
                    Text("关闭")
                }
            }
        )
    }

    if (showBindCredentialDialog && actions != null) {
        XPeachAlertDialog(
            onDismissRequest = { if (!isSavingCredentials) showBindCredentialDialog = false },
            title = { Text("登录图书馆选座账号") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "请输入学号和统一身份认证密码（与智慧工大、教务系统密码相同），保存后将自动保持登录。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = inputStudentId,
                        onValueChange = { inputStudentId = it.trim() },
                        label = { Text("学号") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Ascii,
                            imeAction = ImeAction.Next
                        ),
                        keyboardActions = KeyboardActions(
                            onNext = { focusManager.moveFocus(FocusDirection.Down) }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = inputPassword,
                        onValueChange = { inputPassword = it },
                        label = { Text("统一身份认证密码") },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        visualTransformation = if (showPasswordPlain) {
                            VisualTransformation.None
                        } else {
                            PasswordVisualTransformation()
                        },
                        trailingIcon = {
                            TextButton(onClick = { showPasswordPlain = !showPasswordPlain }) {
                                Text(
                                    if (showPasswordPlain) "隐藏" else "显示",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        },
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Password,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = { focusManager.clearFocus() }
                        ),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                FilledTonalButton(
                    enabled = !isSavingCredentials && inputStudentId.isNotBlank() && inputPassword.isNotBlank(),
                    shape = RoundedCornerShape(12.dp),
                    onClick = {
                        focusManager.clearFocus()
                        isSavingCredentials = true
                        scope.launch {
                            sessionState = LibrarySeatSessionState.Refreshing("正在登录图书馆选座系统…")
                            val newState = actions.saveLibrarySeatCredentialsAndLogin(
                                studentId = inputStudentId,
                                passwordPlain = inputPassword
                            )
                            isSavingCredentials = false
                            sessionState = newState
                            if (newState is LibrarySeatSessionState.Authenticated) {
                                inputPassword = ""
                                showBindCredentialDialog = false
                                initialWebLoadReady = true
                                applyAuthenticatedTokenToWebView(
                                    rawToken = newState.snapshot.rawToken,
                                    reloadEntryUrl = true
                                )
                                refreshSeatOverviewAsync()
                            }
                        }
                    }
                ) {
                    Text(if (isSavingCredentials) "正在登录…" else "保存并登录")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSavingCredentials,
                    onClick = { showBindCredentialDialog = false }
                ) {
                    Text("取消")
                }
            }
        )
    }

    if (showClearSessionDialog) {
        XPeachAlertDialog(
            onDismissRequest = { showClearSessionDialog = false },
            title = { Text("重新同步登录状态") },
            text = {
                Text("如果网页显示异常或无法选座，点击确定即可清理网页缓存并自动重新登录。")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearSessionDialog = false
                        scope.launch {
                            activeToken = null
                            seatOverview = null
                            actions?.clearLibrarySeatSession()
                            SchoolWebSessionManager.clearAllSchoolWebSessions(webViewRef)
                            pendingReturnToSeatSelection = true
                            if (actions != null && prefs?.hasSavedCredentials == true) {
                                lastSilentReloginAttemptMs = System.currentTimeMillis()
                                triggerSilentSessionEnsure(
                                    forceRefresh = true,
                                    reasonHint = "正在重新登录图书馆选座系统…"
                                )
                            } else {
                                webViewRef?.loadUrl(OfficialServiceRoutePolicy.SEAT_BOOKING_ENTRY_URL)
                            }
                        }
                    }
                ) {
                    Text("重新登录")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearSessionDialog = false }) {
                    Text("取消")
                }
            }
        )
    }
}
