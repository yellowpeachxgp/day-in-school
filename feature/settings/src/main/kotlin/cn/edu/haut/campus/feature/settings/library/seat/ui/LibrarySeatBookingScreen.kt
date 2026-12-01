/*
 * Adapted in part from HAUTPocket (https://github.com/rainthink-vanilla/HAUTPocket)
 * Commit: aa83d6f7200ebde4a816e91191f19d9990563362
 * Copyright (c) 2026 HAUTPocket contributors
 * Licensed under the MIT License (see licenses/HAUTPocket-MIT.txt).
 */
package cn.edu.haut.campus.feature.settings.library.seat.ui

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import cn.edu.haut.campus.core.campusservices.BookingExecutionMode
import cn.edu.haut.campus.core.campusservices.LibraryBookingSchoolWindow
import cn.edu.haut.campus.core.campusservices.LibrarySeatOverviewSnapshot
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionOwner
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionState
import cn.edu.haut.campus.core.campusservices.OfficialServiceRoutePolicy
import cn.edu.haut.campus.core.campusservices.TripleScheduleStage
import cn.edu.haut.campus.core.designsystem.components.CampusOutlinedButton
import cn.edu.haut.campus.core.designsystem.components.CampusTextButton
import cn.edu.haut.campus.core.designsystem.components.CampusTonalButton
import cn.edu.haut.campus.core.designsystem.components.ProvenanceBadgeKind
import cn.edu.haut.campus.core.designsystem.components.XPeachCard
import cn.edu.haut.campus.core.designsystem.components.XPeachIconButton
import cn.edu.haut.campus.core.designsystem.components.XPeachSegmentedTabs
import cn.edu.haut.campus.core.designsystem.components.XPeachTopBar
import cn.edu.haut.campus.core.designsystem.theme.XPeachTheme
import cn.edu.haut.campus.core.designsystem.tokens.MotionTokens
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.settings.R
import cn.edu.haut.campus.feature.settings.library.seat.state.LibrarySeatPlanScope
import cn.edu.haut.campus.feature.settings.library.seat.state.LibrarySeatUiAction
import cn.edu.haut.campus.feature.settings.library.seat.state.LibrarySeatUiState
import cn.edu.haut.campus.feature.settings.library.seat.state.verifiedSchoolOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Clock

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LibrarySeatBookingScreenContent(
    state: LibrarySeatUiState,
    actions: LibrarySeatUiAction?,
    onBack: () -> Unit,
    initialViewMode: Int = 1,
    onNavigateToXpeachCloud: (() -> Unit)? = null,
    extensionSlotContent: @Composable () -> Unit = {},
    clock: Clock = Clock.system(LibraryBookingSchoolWindow.HAUT.zoneId),
    initialTargetHour: Int? = null,
    initialTargetMinute: Int? = null,
    initialMockDrillStep: Int = 0
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val focusManager = LocalFocusManager.current
    val reducedMotion = XPeachTheme.reducedMotion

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
    var nowEpochMs by remember(clock) { mutableLongStateOf(clock.millis()) }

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

    LaunchedEffect(actionFeedbackBanner) {
        val current = actionFeedbackBanner ?: return@LaunchedEffect
        delay(if (current.first) 5_000L else 9_000L)
        actionFeedbackBanner = null
    }

    LaunchedEffect(actions, sessionState, bookingPlans) {
        if (actions == null) return@LaunchedEffect
        var tickCount = 0
        while (isActive) {
            delay(1_000L)
            val now = clock.millis()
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
                            if (tickCount % 3 == 0) actions.syncWithCampusCloud()
                        } else {
                            actions.advanceBookingPlanStage(
                                plan.id,
                                TripleScheduleStage.FIRE,
                                expectedCloud = planScope?.cloud,
                                expectedPlanGeneration = plan.generation
                            )
                        }
                    }
                    now >= plan.finalCheckAtEpochMillis && now < plan.fireAtEpochMillis && plan.status in setOf("ARMED", "PRECHECK_OK") -> {
                        if (isCloudPlan) {
                            actions.syncWithCampusCloud()
                        } else {
                            actions.advanceBookingPlanStage(
                                plan.id,
                                TripleScheduleStage.FINAL_CHECK,
                                expectedCloud = planScope?.cloud,
                                expectedPlanGeneration = plan.generation
                            )
                        }
                    }
                    now >= plan.precheckAtEpochMillis && now < plan.finalCheckAtEpochMillis && plan.status == "ARMED" -> {
                        if (isCloudPlan) {
                            actions.syncWithCampusCloud()
                        } else {
                            actions.advanceBookingPlanStage(
                                plan.id,
                                TripleScheduleStage.PRECHECK,
                                expectedCloud = planScope?.cloud,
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

    val matrixViewState = state.matrix.toCampusServicesViewState(
        loadingTitle = "正在同步图书馆选座与提醒状态…",
        emptyTitle = "暂无预约与定时提醒记录",
        emptyDescription = "选择目标日期、自定义时刻 T 与偏好座位后即可创建提醒计划。",
        partialProvenance = ProvenanceBadgeKind.SIMULATED,
        onRetry = { triggerSilentSessionEnsure(true, "正在重试核验图书馆登录状态…") },
        onRefresh = { refreshSeatOverviewAsync() },
        onLogin = if (actions != null) ::openBindingDialog else null,
        onOpenOfficial = { openOfficialSeatPage(manageBookings = false) }
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(XPeachTheme.pageContainerBackground)
            .imePadding()
    ) {
        val activePlanCount = bookingPlans.count {
            it.status !in setOf("CANCELLED", "CONFIRMED", "FAILED", "EXPIRED", "SCHOOL_CANCELLED")
        }
        XPeachTopBar(
            title = if (selectedBookingViewMode == 1) {
                stringResource(R.string.settings_libtools_seat_title_reminder)
            } else {
                stringResource(R.string.settings_libtools_seat_title_official)
            },
            subtitle = if (selectedBookingViewMode == 1) {
                stringResource(R.string.settings_libtools_seat_subtitle_reminder)
            } else {
                stringResource(R.string.settings_libtools_seat_subtitle_official)
            },
            badgeText = if (activePlanCount > 0) "待执行 $activePlanCount" else null,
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
            Column(modifier = Modifier.fillMaxSize()) {
                if (actions != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = SpacingTokens.PageHorizontal,
                                vertical = SpacingTokens.Sm
                            )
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

                Box(
                    modifier = Modifier.padding(
                        horizontal = SpacingTokens.PageHorizontal,
                        vertical = SpacingTokens.Sm
                    )
                ) {
                    extensionSlotContent()
                }

                if (actions != null) {
                    key(schoolOwner, isSavingCredentials) {
                        LibrarySeatSessionStatusBar(
                            sessionState = sessionState,
                            hasPlanScope = planScope != null,
                            hasObservedScope = observedScope != null,
                            isSavingCredentials = isSavingCredentials,
                            clearingSession = clearingSession,
                            awaitingBinding = awaitingBinding,
                            onRefreshSession = {
                                triggerSilentSessionEnsure(forceRefresh = true, reasonHint = "正在刷新登录状态…")
                            },
                            onOpenBinding = ::openBindingDialog
                        )
                    }
                }

                if (planScope != null || actionFeedbackBanner != null) {
                    AnimatedVisibility(
                        visible = actionFeedbackBanner != null,
                        enter = expandVertically(MotionTokens.tweenOrSnap(MotionTokens.TrackMs, reducedMotion)) +
                            fadeIn(MotionTokens.tweenOrSnap(MotionTokens.ToggleMs, reducedMotion)),
                        exit = shrinkVertically(MotionTokens.tweenOrSnap(MotionTokens.ToggleMs, reducedMotion)) +
                            fadeOut(MotionTokens.tweenOrSnap(MotionTokens.FastMs, reducedMotion))
                    ) {
                        actionFeedbackBanner?.let { (ok, msg) ->
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        if (ok) MaterialTheme.colorScheme.secondaryContainer
                                        else MaterialTheme.colorScheme.errorContainer
                                    )
                                    .padding(
                                        horizontal = SpacingTokens.PageHorizontal,
                                        vertical = SpacingTokens.Sm
                                    ),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.spacedBy(SpacingTokens.Xs),
                                itemVerticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = msg,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (ok) {
                                        MaterialTheme.colorScheme.onSecondaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onErrorContainer
                                    }
                                )
                                CampusTextButton(
                                    label = "知道了",
                                    onClick = { actionFeedbackBanner = null }
                                )
                            }
                        }
                    }
                }

                if (actions != null && planScope != null && sessionState is LibrarySeatSessionState.Authenticated) {
                    LibrarySeatOverviewStrip(
                        seatOverview = seatOverview,
                        isRefreshingOverview = isRefreshingOverview,
                        nowEpochMs = nowEpochMs,
                        onOpenOfficialManage = { openOfficialSeatPage(manageBookings = true) },
                        onOpenRecords = {
                            refreshSeatOverviewAsync()
                            showRecordsDialog = true
                        }
                    )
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
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth(),
                                clock = clock,
                                initialTargetHour = initialTargetHour,
                                initialTargetMinute = initialTargetMinute,
                                initialMockDrillStep = initialMockDrillStep
                            )
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .navigationBarsPadding()
                            .padding(SpacingTokens.PageHorizontal),
                        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
                    ) {
                        XPeachCard(modifier = Modifier.fillMaxWidth()) {
                            Column(verticalArrangement = Arrangement.spacedBy(SpacingTokens.Md)) {
                                Text(
                                    text = "请在学校官方页面确认学号，再手动办理。",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                CampusServicesAdaptiveActionPair(
                                    primary = { btnMod ->
                                        CampusTonalButton(
                                            label = "前往学校选座",
                                            onClick = { openOfficialSeatPage(manageBookings = false) },
                                            modifier = btnMod
                                        )
                                    },
                                    secondary = { btnMod ->
                                        CampusOutlinedButton(
                                            label = "前往学校管理座位",
                                            onClick = { openOfficialSeatPage(manageBookings = true) },
                                            modifier = btnMod
                                        )
                                    }
                                )
                                if (actions != null) {
                                    CampusTextButton(
                                        label = "清除本机图书馆会话",
                                        onClick = { showClearSessionDialog = true }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRecordsDialog && sessionState is LibrarySeatSessionState.Authenticated) {
        LibrarySeatRecordsDialog(
            seatOverview = seatOverview,
            isRefreshingOverview = isRefreshingOverview,
            onOpenOfficialSeatPage = ::openOfficialSeatPage,
            onDismiss = { showRecordsDialog = false }
        )
    }

    if (showBindCredentialDialog && actions != null) {
        LibrarySeatBindCredentialDialog(
            inputStudentId = inputStudentId,
            inputPassword = inputPassword,
            showPasswordPlain = showPasswordPlain,
            isSavingCredentials = isSavingCredentials,
            focusManager = focusManager,
            onStudentIdChange = { inputStudentId = it },
            onPasswordChange = { inputPassword = it },
            onToggleShowPassword = { showPasswordPlain = !showPasswordPlain },
            onSubmit = {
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
            },
            onDismiss = { showBindCredentialDialog = false }
        )
    }

    if (showClearSessionDialog) {
        LibrarySeatClearSessionDialog(
            onConfirm = {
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
            },
            onDismiss = { showClearSessionDialog = false }
        )
    }
}
