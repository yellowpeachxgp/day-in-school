/*
 * Adapted in part from HAUTPocket (https://github.com/rainthink-vanilla/HAUTPocket)
 * Commit: aa83d6f7200ebde4a816e91191f19d9990563362
 * Copyright (c) 2026 HAUTPocket contributors
 * Licensed under the MIT License (see licenses/HAUTPocket-MIT.txt).
 */
package cn.edu.haut.campus.feature.settings.library.seat.ui

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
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
import cn.edu.haut.campus.core.campusservices.BookingExecutionMode
import cn.edu.haut.campus.core.campusservices.LibrarySeatBookingRecord
import cn.edu.haut.campus.core.campusservices.LibrarySeatBookingStatus
import cn.edu.haut.campus.core.campusservices.LibrarySeatOverviewSnapshot
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionOwner
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionState
import cn.edu.haut.campus.core.campusservices.OfficialServiceRoutePolicy
import cn.edu.haut.campus.core.campusservices.TripleScheduleStage
import cn.edu.haut.campus.core.campusservices.cleanNullLiteral
import cn.edu.haut.campus.feature.settings.library.seat.state.LibrarySeatUiAction
import cn.edu.haut.campus.feature.settings.library.seat.state.LibrarySeatPlanScope
import cn.edu.haut.campus.feature.settings.library.seat.state.LibrarySeatUiState
import cn.edu.haut.campus.feature.settings.library.seat.state.verifiedSchoolOwner
import cn.edu.haut.campus.core.designsystem.XPeachGlassSurface
import cn.edu.haut.campus.core.designsystem.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.XPeachInsetDivider
import cn.edu.haut.campus.core.designsystem.XPeachTheme
import cn.edu.haut.campus.core.designsystem.XPeachSegmentedTabs
import cn.edu.haut.campus.core.designsystem.XPeachStatusDotText
import cn.edu.haut.campus.core.designsystem.XPeachTopBar
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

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
    var selectedBookingViewMode by remember(initialViewMode) {
        mutableIntStateOf(initialViewMode.coerceIn(0, 1))
    }
    var showClearSessionDialog by remember { mutableStateOf(false) }
    var showBindCredentialDialog by remember { mutableStateOf(false) }
    var sessionResult by remember(actions) {
        mutableStateOf<Pair<LibrarySeatSessionOwner?, LibrarySeatSessionState>?>(null)
    }
    var overviewResult by remember(actions) {
        mutableStateOf<Pair<LibrarySeatPlanScope, LibrarySeatOverviewSnapshot>?>(null)
    }
    var loginAttempt by remember(actions) { mutableIntStateOf(0) }
    var clearingSession by remember(actions) { mutableStateOf(false) }
    var isSavingCredentials by remember(actions) { mutableStateOf(false) }
    var awaitingBinding by remember(actions) { mutableStateOf(false) }
    var confirmedBinding by remember(actions) { mutableStateOf<LibrarySeatSessionOwner?>(null) }
    var bindingError by remember(actions) { mutableStateOf<LibrarySeatSessionState.AuthError?>(null) }
    val observedScope = state.planScope
    val candidateOwner = observedScope?.schoolOwner
    val latestCandidate by rememberUpdatedState(candidateOwner)
    val latestCandidateReady by rememberUpdatedState(observedScope != null)
    val currentSession = sessionResult?.takeIf {
        observedScope != null && it.first == candidateOwner &&
            (!awaitingBinding || (confirmedBinding != null && confirmedBinding == candidateOwner))
    }?.second
    val visiblePlans = state.confirmedPlans?.takeIf {
        !isSavingCredentials && !clearingSession &&
            (!awaitingBinding || confirmedBinding != null && confirmedBinding == candidateOwner) &&
            (candidateOwner == null || candidateOwner == currentSession?.verifiedSchoolOwner())
    }
    val planScope = visiblePlans?.scope
    val schoolOwner = planScope?.schoolOwner
    val latestScope by rememberUpdatedState(planScope)
    var showRecordsDialog by remember(actions, planScope) { mutableStateOf(false) }
    val sessionState = when {
        actions == null -> LibrarySeatSessionState.Idle
        isSavingCredentials || clearingSession -> LibrarySeatSessionState.Refreshing()
        awaitingBinding && confirmedBinding == null ->
            bindingError ?: LibrarySeatSessionState.AuthError("无法确认当前学校账号，请重新绑定")
        else -> currentSession ?: LibrarySeatSessionState.Refreshing("正在核对当前账号的预约记录…")
    }
    val seatOverview = overviewResult?.takeIf {
        it.first == planScope && sessionState is LibrarySeatSessionState.Authenticated
    }?.second
    val bookingPlans = visiblePlans?.data?.plans.orEmpty()
    var isRefreshingOverview by remember(actions, planScope) { mutableStateOf(false) }
    var actionFeedbackBanner by remember(actions, planScope) { mutableStateOf<Pair<Boolean, String>?>(null) }
    var nowEpochMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    var inputStudentId by remember { mutableStateOf("") }
    var inputPassword by remember { mutableStateOf("") }
    var showPasswordPlain by remember { mutableStateOf(false) }

    fun openBindingDialog() {
        if (!awaitingBinding) inputStudentId = candidateOwner?.studentNo.orEmpty()
        inputPassword = ""
        showPasswordPlain = false
        showBindCredentialDialog = true
    }

    LaunchedEffect(planScope, confirmedBinding) {
        if (!isSavingCredentials && planScope?.schoolOwner != null && planScope.schoolOwner == confirmedBinding) {
            awaitingBinding = false
        }
    }

    fun refreshSeatOverviewAsync() {
        val repo = actions ?: return
        val requestScope = planScope ?: return
        val requestOwner = schoolOwner ?: return
        val attempt = loginAttempt
        if (isRefreshingOverview || isSavingCredentials || clearingSession) return
        scope.launch {
            isRefreshingOverview = true
            try {
                repo.fetchLibrarySeatOverview(requestOwner).onSuccess { snapshot ->
                    if (latestScope == requestScope && attempt == loginAttempt && !isSavingCredentials) {
                        overviewResult = requestScope to snapshot
                    }
                }
            } finally {
                isRefreshingOverview = false
            }
        }
    }

    fun openOfficialSeatPage(manageBookings: Boolean) {
        showRecordsDialog = false
        val intent = OfficialServiceRoutePolicy.librarySeatManualIntent(manageBookings)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { context.startActivity(intent) }.onFailure {
            actionFeedbackBanner = false to "当前设备无法打开学校官方页面"
        }
    }

    fun triggerSilentSessionEnsure(forceRefresh: Boolean, reasonHint: String) {
        val repo = actions ?: return
        if (isSavingCredentials || awaitingBinding || clearingSession || observedScope == null) return
        val requestOwner = candidateOwner
        val attempt = ++loginAttempt
        sessionResult = requestOwner to LibrarySeatSessionState.Refreshing(reasonHint)
        scope.launch {
            val result = repo.ensureLibrarySeatSession(forceRefresh = forceRefresh)
            if (attempt != loginAttempt || !latestCandidateReady || latestCandidate != requestOwner ||
                isSavingCredentials || awaitingBinding
            ) return@launch
            if (result is LibrarySeatSessionState.Authenticated &&
                (requestOwner == null || result.verifiedSchoolOwner() != requestOwner)
            ) {
                sessionResult = requestOwner to LibrarySeatSessionState.AuthError("当前学校账号尚未核验，请重新登录")
            } else {
                sessionResult = requestOwner to result
            }
        }
    }

    // 自动收起顶部操作反馈提示条（成功提示 5 秒，详细规则说明 9 秒）
    LaunchedEffect(actionFeedbackBanner) {
        val current = actionFeedbackBanner ?: return@LaunchedEffect
        delay(if (current.first) 5_000L else 9_000L)
        actionFeedbackBanner = null
    }

    // 1 秒级实时倒计时与后台状态同步（确保选座后 5 分钟免入馆取消倒计时实时跳动，同时推进三阶段到点提醒）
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
                            actions.advanceBookingPlanStage(
                                plan.id, TripleScheduleStage.FIRE, expectedCloud = planScope?.cloud,
                                expectedPlanGeneration = plan.generation
                            )
                        }
                    }
                    now >= plan.finalCheckAtEpochMillis && now < plan.fireAtEpochMillis && plan.status in setOf("ARMED", "PRECHECK_OK") -> {
                        if (isCloudPlan) {
                            actions.syncWithCampusCloud()
                        } else {
                            actions.advanceBookingPlanStage(
                                plan.id, TripleScheduleStage.FINAL_CHECK, expectedCloud = planScope?.cloud,
                                expectedPlanGeneration = plan.generation
                            )
                        }
                    }
                    now >= plan.precheckAtEpochMillis && now < plan.finalCheckAtEpochMillis && plan.status == "ARMED" -> {
                        if (isCloudPlan) {
                            actions.syncWithCampusCloud()
                        } else {
                            actions.advanceBookingPlanStage(
                                plan.id, TripleScheduleStage.PRECHECK, expectedCloud = planScope?.cloud,
                                expectedPlanGeneration = plan.generation
                            )
                        }
                    }
                }
            }
        }
    }

    LaunchedEffect(actions) {
        runCatching { actions?.syncWithCampusCloud() }
    }
    LaunchedEffect(actions, observedScope != null, candidateOwner, clearingSession, awaitingBinding) {
        if (sessionResult == null || sessionResult?.first != candidateOwner) {
            triggerSilentSessionEnsure(false, "正在核验图书馆登录状态…")
        }
    }
    LaunchedEffect(actions, planScope, sessionState) {
        if (sessionState is LibrarySeatSessionState.Authenticated) refreshSeatOverviewAsync()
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
                    onSelect = { tabIdx -> selectedBookingViewMode = if (tabIdx == 0) 1 else 0 }
                )
            }
        }

        Box(modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)) {
            extensionSlotContent()
        }

        if (actions != null) {
            key(schoolOwner, isSavingCredentials) {
                val state = sessionState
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
                            if (planScope == null && !isSavingCredentials && !clearingSession) {
                                TextButton(
                                    onClick = ::openBindingDialog,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Text("登录学号", style = MaterialTheme.typography.labelSmall)
                                }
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
                                    onClick = ::openBindingDialog,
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
                                onClick = ::openBindingDialog,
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
                                if (observedScope != null && !awaitingBinding) {
                                    TextButton(
                                        onClick = { triggerSilentSessionEnsure(true, "正在重新登录…") },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.height(28.dp)
                                    ) {
                                        Text("重试", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                TextButton(
                                    onClick = ::openBindingDialog,
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.height(28.dp)
                                ) {
                                    Text(if (awaitingBinding) "重新绑定" else "改密码", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }

                        LibrarySeatSessionState.Idle -> Unit
                    }
                }
            }
        }

        // 操作反馈提示条（如：取消预约成功 / 短暂离成功 / 暂离返回成功 / 签退成功）
        if (planScope != null || actionFeedbackBanner != null) AnimatedVisibility(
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
        if (actions != null && planScope != null && sessionState is LibrarySeatSessionState.Authenticated) {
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
            if (visiblePlans != null) {
                key(actions, planScope) {
                    AutomatedLibrarySeatBookingWorkbench(
                        actions = actions,
                        sessionState = sessionState,
                        seatOverview = seatOverview,
                        bookingPlans = bookingPlans,
                        cloudBinding = visiblePlans.data.cloudBinding,
                        onOpenOfficialSelection = { openOfficialSeatPage(manageBookings = false) },
                        onOpenOfficialManagement = { openOfficialSeatPage(manageBookings = true) },
                        onRequireLogin = ::openBindingDialog,
                        onNavigateToXpeachCloud = onNavigateToXpeachCloud,
                        onRefreshSeatOverview = { refreshSeatOverviewAsync() },
                        onFeedback = { ok, msg ->
                            if (latestScope == planScope) actionFeedbackBanner = ok to msg
                        },
                        modifier = Modifier.weight(1f).fillMaxWidth()
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("请在学校官方页面确认学号，再手动办理。")
                FilledTonalButton(onClick = { openOfficialSeatPage(manageBookings = false) }) {
                    Text("前往学校选座")
                }
                OutlinedButton(onClick = { openOfficialSeatPage(manageBookings = true) }) {
                    Text("前往学校管理座位")
                }
                if (actions != null) {
                    TextButton(onClick = { showClearSessionDialog = true }) {
                        Text("清除本机图书馆会话")
                    }
                }
            }
        }
    }

    // 展示学校预约记录与历史，并提供官方管理入口。
    if (showRecordsDialog && sessionState is LibrarySeatSessionState.Authenticated) {
        val activeItems = remember(seatOverview) {
            val cur = seatOverview?.currentBooking
            val inProg = seatOverview?.inProgressBookings.orEmpty()
            (listOfNotNull(cur) + inProg).distinctBy { it.bookingId }.filter { it.isActive }
        }
        val historyItems = remember(seatOverview) {
            seatOverview?.recentHistory.orEmpty()
        }
        LibrarySeatDialog(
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
                                        text = "最近预约记录（点击打开官方选座）",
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
                                            .clickable { openOfficialSeatPage(manageBookings = false) }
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
                    onClick = { openOfficialSeatPage(manageBookings = true) }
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
        LibrarySeatDialog(
            onDismissRequest = { if (!isSavingCredentials) showBindCredentialDialog = false },
            title = { Text("登录图书馆选座账号") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "保存当前学校账号以读取预约记录。官方选座和座位管理请在学校页面办理。",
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
                        val student = inputStudentId.trim()
                        val enteredPassword = inputPassword
                        loginAttempt++
                        sessionResult = null
                        overviewResult = null
                        actionFeedbackBanner = null
                        showRecordsDialog = false
                        confirmedBinding = null
                        bindingError = null
                        awaitingBinding = true
                        isSavingCredentials = true
                        scope.launch {
                            try {
                                val result = actions.saveLibrarySeatCredentialsAndLogin(student, enteredPassword)
                                val verified = result.verifiedSchoolOwner()?.takeIf { it.studentNo == student }
                                if (verified != null) {
                                    confirmedBinding = verified
                                    sessionResult = verified to result
                                    inputPassword = ""
                                    showBindCredentialDialog = false
                                } else {
                                    bindingError = result as? LibrarySeatSessionState.AuthError
                                }
                            } finally {
                                isSavingCredentials = false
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
        LibrarySeatDialog(
            onDismissRequest = { showClearSessionDialog = false },
            title = { Text("清除本机图书馆会话") },
            text = { Text("清除后，再次读取预约记录时会核验当前学校账号。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearSessionDialog = false
                        loginAttempt++
                        sessionResult = null
                        overviewResult = null
                        clearingSession = true
                        scope.launch {
                            try {
                                actions?.clearLibrarySeatSession()
                            } finally {
                                clearingSession = false
                            }
                        }
                    }
                ) {
                    Text("清除本机会话")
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
