/*
 * Adapted in part from HAUTPocket (https://github.com/rainthink-vanilla/HAUTPocket)
 * Commit: aa83d6f7200ebde4a816e91191f19d9990563362
 * Copyright (c) 2026 HAUTPocket contributors
 * Licensed under the MIT License (see licenses/HAUTPocket-MIT.txt).
 */
package cn.edu.haut.campus.feature.settings.library.seat.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import cn.edu.haut.campus.core.campusservices.BookingExecutionMode
import cn.edu.haut.campus.core.campusservices.DualEngineReservationPlanner
import cn.edu.haut.campus.core.campusservices.LibraryBookingSchoolWindow
import cn.edu.haut.campus.core.campusservices.LibrarySeatOverviewSnapshot
import cn.edu.haut.campus.core.campusservices.LibrarySeatSessionState
import cn.edu.haut.campus.core.campusservices.LibraryStudyRegionItem
import cn.edu.haut.campus.core.database.CloudIdentityBindingEntity
import cn.edu.haut.campus.core.database.LibraryBookingPlanEntity
import cn.edu.haut.campus.core.database.LibraryDelegationResult
import cn.edu.haut.campus.core.database.LibraryDelegationState
import cn.edu.haut.campus.core.database.LibrarySeatAlarmSubsystem
import cn.edu.haut.campus.core.designsystem.tokens.SpacingTokens
import cn.edu.haut.campus.feature.settings.library.seat.state.BookingSubmissionIdentity
import cn.edu.haut.campus.feature.settings.library.seat.state.LibrarySeatPlanScope
import cn.edu.haut.campus.feature.settings.library.seat.state.LibrarySeatUiAction
import cn.edu.haut.campus.feature.settings.library.seat.state.verifiedSchoolOwner
import cn.edu.haut.campus.feature.settings.library.state.BookingIdentityContext
import cn.edu.haut.campus.feature.settings.library.state.BookingSubmitEvent
import cn.edu.haut.campus.feature.settings.library.state.BookingSubmitPhase
import cn.edu.haut.campus.feature.settings.library.state.LibraryBookingDateState
import cn.edu.haut.campus.feature.settings.library.state.LibraryBookingPlanSubmitter
import cn.edu.haut.campus.feature.settings.library.state.LibraryBookingSubmitStateMachine
import cn.edu.haut.campus.feature.settings.library.state.parseLibrarySeatPreferences
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime

@Composable
internal fun AutomatedLibrarySeatBookingWorkbench(
    actions: LibrarySeatUiAction,
    planScope: LibrarySeatPlanScope,
    sessionState: LibrarySeatSessionState,
    seatOverview: LibrarySeatOverviewSnapshot?,
    bookingPlans: List<LibraryBookingPlanEntity>,
    cloudBinding: CloudIdentityBindingEntity?,
    onOpenOfficialSelection: () -> Unit,
    onOpenOfficialManagement: () -> Unit,
    onRequireLogin: () -> Unit,
    onNavigateToXpeachCloud: (() -> Unit)? = null,
    onRefreshSeatOverview: () -> Unit,
    onFeedback: (Boolean, String) -> Unit,
    modifier: Modifier = Modifier,
    clock: Clock = Clock.system(LibraryBookingSchoolWindow.HAUT.zoneId),
    initialTargetHour: Int? = null,
    initialTargetMinute: Int? = null,
    initialMockDrillStep: Int = 0
) {
    val scope = rememberCoroutineScope()
    var busyPlanIds by remember(planScope) { mutableStateOf(emptySet<String>()) }

    fun handleDelegation(plan: LibraryBookingPlanEntity, verify: Boolean) {
        if (plan.id in busyPlanIds) return
        if (verify) {
            if (planScope.schoolOwner != null) onRefreshSeatOverview()
            if (plan.executionMode != BookingExecutionMode.CLOUD_HOSTED.wireName) {
                if (planScope.schoolOwner == null) onRequireLogin()
                return
            }
        }
        busyPlanIds = busyPlanIds + plan.id
        scope.launch {
            try {
                val result = try {
                    if (verify) actions.verifyBookingDelegation(plan, planScope)
                    else actions.stopBookingDelegation(plan, planScope)
                } catch (_: Exception) {
                    currentCoroutineContext().ensureActive()
                    LibraryDelegationResult(LibraryDelegationState.RESULT_UNKNOWN)
                }
                if (result.plan?.externalBookingId?.startsWith("haut_mock_") == true) {
                    onFeedback(
                        result.state == LibraryDelegationState.STOPPED,
                        if (result.state == LibraryDelegationState.STOPPED) "模拟委托已停止，已取得模拟回执"
                        else "模拟委托结果待查"
                    )
                    return@launch
                }
                when (result.state) {
                    LibraryDelegationState.NOT_SENT -> onFeedback(false, "停止请求未发出，请核对当前账号和任务状态")
                    LibraryDelegationState.PROCESSING -> onFeedback(false, "云端任务处理中，停止结果待查")
                    LibraryDelegationState.RESULT_UNKNOWN -> onFeedback(false, when (result.plan?.status) {
                        "CONFIRMED" -> "学校已确认预约，后续委托是否停止仍待核实"
                        "CANCEL_RESULT_UNKNOWN" -> "学校退座结果待查，请前往学校官方页面核实"
                        else -> "委托结果待查，请核实云端任务和学校记录，请勿重复提交"
                    })
                    LibraryDelegationState.STOPPED -> when (result.plan?.takeIf { it.id == plan.id }?.status) {
                        "DELEGATION_STOPPED_SCHOOL_CONFIRMED" -> onFeedback(true, "委托已停止，学校已确认预约，未发起退座")
                        "CANCELLED" -> onFeedback(true, "委托已停止，未发起学校退座")
                        "SCHOOL_CANCELLED" -> onFeedback(true, "已查到原预约的学校退座回执")
                        else -> onFeedback(false, "停止结果待查，请核实任务状态")
                    }
                }
            } finally {
                busyPlanIds = busyPlanIds - plan.id
            }
        }
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val recentRecord = remember(seatOverview) {
        seatOverview?.currentBooking ?: seatOverview?.recentHistory?.firstOrNull()
    }
    val schoolWindow = remember(sessionState) {
        val schoolId = sessionState.verifiedSchoolOwner()?.schoolId.orEmpty()
        LibraryBookingSchoolWindow.forSchool(schoolId) ?: LibraryBookingSchoolWindow.HAUT
    }
    val defaultTargetTime = remember(schoolWindow) {
        schoolWindow.startsAt.plusHours(1).takeIf { it in schoolWindow } ?: schoolWindow.startsAt
    }

    val selectedMode = BookingExecutionMode.MANUAL_REMINDER
    val submitMachine = remember { LibraryBookingSubmitStateMachine() }
    var savedDateSelection by rememberSaveable { mutableStateOf<String?>(null) }
    val dateState = remember(actions, schoolWindow, clock) {
        val nowInWindow = LocalTime.now(clock)
        val autoInitSelection = if (!nowInWindow.isBefore(schoolWindow.startsAt)) "TOMORROW" else "TODAY"
        LibraryBookingDateState(
            clock = clock,
            initialSelection = savedDateSelection ?: autoInitSelection,
            onDateChanged = { submitMachine.cancelPendingReconfirmation() }
        )
    }
    fun chooseDate(selection: String) {
        savedDateSelection = selection
        dateState.choose(selection)
    }

    var selectedHour by rememberSaveable(initialTargetHour) {
        mutableIntStateOf(initialTargetHour ?: defaultTargetTime.hour)
    }
    var selectedMinute by rememberSaveable(initialTargetMinute) {
        mutableIntStateOf(initialTargetMinute ?: defaultTargetTime.minute)
    }
    var showMoreTimeSlots by rememberSaveable { mutableStateOf(false) }
    var selectedRepeatDays by rememberSaveable { mutableIntStateOf(1) }
    val targetTimeText = remember(selectedHour, selectedMinute) {
        "%02d:%02d".format(selectedHour, selectedMinute)
    }

    val todayDate = dateState.today
    val tomorrowDate = todayDate.plusDays(1)
    val targetDate = dateState.targetDate
    val layoutDate = dateState.layoutDate
    val regions = dateState.regions
    val selectedRegion = dateState.selectedRegion
    val seatSnapshot = dateState.seatSnapshot
    var selectedFloorFilter by remember { mutableStateOf("全部楼层") }
    var selectedSeatPage by remember { mutableIntStateOf(0) }
    val selectedSeatNames = dateState.selectedSeatNames

    var permissionSnapshot by remember { mutableStateOf(LibrarySeatAlarmSubsystem.inspectPermissions(context)) }
    var showPermissionActivationDialog by remember { mutableStateOf(false) }
    var showKnownSeatEditor by rememberSaveable { mutableStateOf(false) }
    var knownArea by rememberSaveable { mutableStateOf("") }
    var knownSeats by rememberSaveable { mutableStateOf("") }

    val submitter = remember(actions) {
        LibraryBookingPlanSubmitter(
            machine = submitMachine,
            identityProvider = {
                val session = actions.snapshotBookingSubmissionIdentity()
                BookingIdentityContext(
                    profileId = session.profileId,
                    cloudUserId = session.cloudUserId,
                    identityGeneration = session.generation,
                    normalizedBase = session.apiBaseUrl,
                    studentNo = session.studentNo
                )
            },
            paramsProvider = {
                dateState.draftParams(
                    engine = selectedMode,
                    time = "%02d:%02d".format(selectedHour, selectedMinute),
                    area = dateState.selectedRegion?.regionName.orEmpty(),
                    repeatDays = selectedRepeatDays
                )
            },
            prepareSubmission = { dateState.prepareSubmission() },
            submitPlan = { snap ->
                actions.createDualEngineBookingPlan(
                    executionMode = snap.engine,
                    targetDate = LocalDate.parse(snap.targetDate),
                    targetTimeText = snap.targetTime,
                    preferredAreaName = snap.areaName,
                    preferredSeatLabel = snap.seatLabel,
                    repeatDays = snap.repeatDays,
                    acceptedPriceMicropeach = snap.acceptedPriceMicropeach,
                    expectedIdentity = BookingSubmissionIdentity(
                        snap.profileId,
                        snap.cloudUserId,
                        snap.identityGeneration,
                        snap.normalizedBase,
                        snap.studentNo
                    )
                ).map { }
            }
        )
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        permissionSnapshot = LibrarySeatAlarmSubsystem.inspectPermissions(context)
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionSnapshot = LibrarySeatAlarmSubsystem.inspectPermissions(context)
                scope.launch {
                    dateState.refreshClock()
                    runCatching { submitter.refreshContext() }
                    runCatching { actions.rescheduleActiveLocalBookingPlans() }
                }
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

    fun requestExactAlarmPermission() {
        runCatching {
            context.startActivity(LibrarySeatAlarmSubsystem.buildExactAlarmSettingsIntent(context))
        }
    }

    fun requestIgnoreBatteryOptimizations() {
        runCatching {
            context.startActivity(LibrarySeatAlarmSubsystem.buildIgnoreBatteryOptimizationsIntent(context))
        }.onFailure {
            runCatching {
                context.startActivity(LibrarySeatAlarmSubsystem.buildBatteryOptimizationListIntent())
            }
        }
    }

    fun reloadStudyRegions(refresh: Boolean = false) {
        scope.launch {
            dateState.loadRegions(recentRecord) { actions.loadLibraryPlanningRegions(it, refresh) }
        }
    }

    fun reloadSeatsForRegion(region: LibraryStudyRegionItem, refresh: Boolean = false) {
        scope.launch {
            dateState.loadSeats(region, recentRecord) { _, date ->
                actions.loadLibraryPlanningSeats(region, date, refresh)
            }
            selectedSeatPage = 0
        }
    }

    fun reportSubmitEvent(ev: BookingSubmitEvent) {
        when (ev) {
            is BookingSubmitEvent.Accepted -> {
                val created = ev.snapshot
                val repeatTag = if (created.repeatDays > 1) "（连续 ${created.repeatDays} 天）" else ""
                onFeedback(true, "已开启到点提醒：${created.targetDate} ${created.targetTime}$repeatTag · ${created.areaName}")
            }
            is BookingSubmitEvent.PriceReconfirmationRequired -> {
                submitter.cancelPendingReconfirmation()
                onFeedback(false, "请前往学校官方入口手动选座")
            }
            is BookingSubmitEvent.Failed -> onFeedback(false, ev.message)
            is BookingSubmitEvent.StaleConfirmationRefused ->
                onFeedback(false, "日期、参数或账号状态已变化，请检查当前选择后重新确认")
            BookingSubmitEvent.Busy, BookingSubmitEvent.StaleResultIgnored -> Unit
        }
    }

    fun saveBookingPlanNow() {
        if (submitMachine.phase == BookingSubmitPhase.SUBMITTING) return
        scope.launch { reportSubmitEvent(submitter.submitNewAttempt()) }
    }

    LaunchedEffect(dateState, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                if (dateState.refreshClock()) submitter.refreshContext()
                delay(1_000L)
            }
        }
    }

    LaunchedEffect(actions, targetDate, layoutDate, sessionState is LibrarySeatSessionState.Authenticated) {
        reloadStudyRegions()
    }

    LaunchedEffect(selectedRegion?.id, selectedRegion?.regionName, targetDate, layoutDate) {
        val region = selectedRegion ?: return@LaunchedEffect
        reloadSeatsForRegion(region)
    }

    val floorOptions = remember(regions) {
        listOf("全部楼层") + regions.map { it.layerName }.filter { it.isNotBlank() }.distinct()
    }
    val filteredRegions = remember(regions, selectedFloorFilter) {
        if (selectedFloorFilter == "全部楼层") regions else regions.filter { it.layerName == selectedFloorFilter }
    }
    val allSeats = seatSnapshot?.seats.orEmpty()
    val seatChunks = remember(allSeats) { allSeats.chunked(60) }
    val currentSeatPageItems = seatChunks.getOrNull(selectedSeatPage).orEmpty()

    val computedScheduleResult = remember(targetTimeText, targetDate, schoolWindow, clock) {
        runCatching {
            DualEngineReservationPlanner.computeSchedule(
                planId = "preview",
                targetDate = targetDate,
                targetTime = DualEngineReservationPlanner.parseTargetLocalTime(targetTimeText),
                nowEpochMillis = clock.millis(),
                schoolWindow = schoolWindow
            )
        }
    }
    val roomLabel = selectedRegion?.regionName.orEmpty()
    val preferredSeatsText = selectedSeatNames.joinToString(", ")

    LaunchedEffect(
        selectedMode, targetDate, targetTimeText, roomLabel, preferredSeatsText,
        selectedRepeatDays, cloudBinding?.cloudUserId, cloudBinding?.profileId,
        cloudBinding?.updatedAtEpochMillis
    ) {
        submitter.refreshContext()
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = SpacingTokens.PageHorizontal, vertical = SpacingTokens.Lg),
        verticalArrangement = Arrangement.spacedBy(SpacingTokens.SectionGap)
    ) {
        LibrarySeatWorkbenchIntroCards(
            sessionState = sessionState,
            cloudBinding = cloudBinding,
            onSyncCloudRecords = {
                scope.launch {
                    if (busyPlanIds.isNotEmpty() || bookingPlans.any { it.needsReadOnlyVerification() }) {
                        onFeedback(false, "有委托结果待查，请在对应任务中核实状态")
                        return@launch
                    }
                    actions.syncWithCampusCloud().fold(
                        onSuccess = { onFeedback(true, "已同步已有云端预约记录") },
                        onFailure = { onFeedback(false, it.message ?: "同步云端记录失败") }
                    )
                }
            },
            onNavigateToXpeachCloud = onNavigateToXpeachCloud,
            onRequireLogin = onRequireLogin
        )

        LibrarySeatMockDrillSection(
            targetTimeText = targetTimeText,
            computedSchedule = computedScheduleResult.getOrNull(),
            initialDrillStep = initialMockDrillStep
        )

        LibrarySeatTaskConfigCard(
            context = context,
            schoolWindow = schoolWindow,
            dateSelection = dateState.selection,
            todayDate = todayDate,
            tomorrowDate = tomorrowDate,
            targetDate = targetDate,
            selectedHour = selectedHour,
            selectedMinute = selectedMinute,
            targetTimeText = targetTimeText,
            showMoreTimeSlots = showMoreTimeSlots,
            selectedRepeatDays = selectedRepeatDays,
            onChooseDate = ::chooseDate,
            onSelectTime = { h, m ->
                selectedHour = h
                selectedMinute = m
            },
            onToggleMoreTimeSlots = { showMoreTimeSlots = !showMoreTimeSlots },
            onSelectRepeatDays = { selectedRepeatDays = it },
            clock = clock
        )

        LibrarySeatRegionPickerCard(
            targetDate = targetDate,
            seatSnapshot = seatSnapshot,
            recentRecord = recentRecord,
            bookingPlans = bookingPlans,
            regions = regions,
            filteredRegions = filteredRegions,
            floorOptions = floorOptions,
            selectedFloorFilter = selectedFloorFilter,
            selectedRegion = selectedRegion,
            isLoadingRegions = dateState.isLoadingRegions,
            regionsLoadError = dateState.regionsLoadError,
            onSelectFloor = { selectedFloorFilter = it },
            onRefreshRegions = { reloadStudyRegions(refresh = true) },
            onOpenKnownSeatEditor = {
                knownArea = dateState.selectedRegion?.regionName.orEmpty()
                knownSeats = dateState.selectedSeatNames.joinToString(", ")
                showKnownSeatEditor = true
            },
            onApplySavedPreference = { area, seats ->
                dateState.selectedRegion = regions.firstOrNull { it.regionName == area }
                    ?: LibraryStudyRegionItem(0, area)
                dateState.selectedSeatNames = parseLibrarySeatPreferences(seats)
            },
            onApplyRecentRecord = { rec ->
                val match = regions.firstOrNull {
                    it.id == rec.buildingLayerRegionId ||
                        it.regionName.contains(rec.regionName) ||
                        rec.regionName.contains(it.regionName)
                }
                dateState.selectedRegion = match ?: LibraryStudyRegionItem(0, rec.regionName)
                if (rec.seatName.isNotBlank()) {
                    dateState.selectedSeatNames = listOf(rec.seatName)
                }
            },
            onSelectRegion = { region ->
                if (selectedRegion?.regionName != region.regionName) {
                    dateState.selectedSeatNames = emptyList()
                    dateState.selectedRegion = region
                }
            },
            onRequireLogin = onRequireLogin
        )

        LibrarySeatNumberPickerCard(
            selectedRegion = selectedRegion,
            sessionState = sessionState,
            selectedSeatNames = selectedSeatNames,
            allSeats = allSeats,
            seatChunks = seatChunks,
            selectedSeatPage = selectedSeatPage,
            currentSeatPageItems = currentSeatPageItems,
            isLoadingSeats = dateState.isLoadingSeats,
            seatsLoadError = dateState.seatsLoadError,
            onRefreshSeats = { selectedRegion?.let { reloadSeatsForRegion(it, refresh = true) } },
            onClearSelectedSeats = { dateState.selectedSeatNames = emptyList() },
            onRemoveSelectedSeat = { seatNo ->
                dateState.selectedSeatNames = selectedSeatNames.filterNot { it == seatNo }
            },
            onRandomPickThree = {
                dateState.selectedSeatNames = allSeats.shuffled().take(3).map { it.seatName }
            },
            onSelectSeatPage = { selectedSeatPage = it },
            onToggleSeat = { seat ->
                val isPicked = seat.seatName in selectedSeatNames
                dateState.selectedSeatNames = when {
                    isPicked -> selectedSeatNames.filterNot { it == seat.seatName }
                    selectedSeatNames.size < 3 -> selectedSeatNames + seat.seatName
                    else -> selectedSeatNames.drop(1) + seat.seatName
                }
            },
            onReloadFallback = {
                val r = selectedRegion
                if (r != null) reloadSeatsForRegion(r) else reloadStudyRegions()
            },
            onRequireLogin = onRequireLogin
        )

        LibrarySeatConfirmAndPermissionsCard(
            permissionSnapshot = permissionSnapshot,
            isReferenceLayout = dateState.isReferenceLayout,
            computedScheduleResult = computedScheduleResult,
            targetDate = targetDate,
            targetTimeText = targetTimeText,
            selectedRepeatDays = selectedRepeatDays,
            roomLabel = roomLabel,
            selectedSeatNames = selectedSeatNames,
            canCreatePlan = dateState.canCreatePlan,
            showPermissionActivationDialog = showPermissionActivationDialog,
            onTestNotification = {
                val ok = LibrarySeatAlarmSubsystem.triggerTestWakeupNotification(context)
                permissionSnapshot = LibrarySeatAlarmSubsystem.inspectPermissions(context)
                if (ok) {
                    onFeedback(true, "已发送测试通知，请查看状态栏")
                } else {
                    requestNotificationPermissionOrSettings()
                }
            },
            onRequestExactAlarm = ::requestExactAlarmPermission,
            onRequestIgnoreBattery = ::requestIgnoreBatteryOptimizations,
            onRequestNotification = ::requestNotificationPermissionOrSettings,
            onTriggerCreatePlan = {
                permissionSnapshot = LibrarySeatAlarmSubsystem.inspectPermissions(context)
                if (!permissionSnapshot.allReady) {
                    showPermissionActivationDialog = true
                } else {
                    saveBookingPlanNow()
                }
            },
            onOpenOfficialSelection = onOpenOfficialSelection,
            onConfirmPermissionDialogProceed = {
                showPermissionActivationDialog = false
                saveBookingPlanNow()
            },
            onDismissPermissionDialog = { showPermissionActivationDialog = false }
        )

        LibrarySeatScheduledPlansCard(
            bookingPlans = bookingPlans,
            onOpenOfficialManagement = onOpenOfficialManagement,
            busyPlanIds = busyPlanIds,
            onStopPlan = { handleDelegation(it, verify = false) },
            onVerifyUnknownPlan = { handleDelegation(it, verify = true) }
        )

        Spacer(modifier = Modifier.height(SpacingTokens.Xl))
    }

    if (showKnownSeatEditor) {
        LibrarySeatKnownEditorDialog(
            knownArea = knownArea,
            knownSeats = knownSeats,
            onAreaChange = { knownArea = it },
            onSeatsChange = { knownSeats = it },
            onConfirm = { area, candidates ->
                dateState.selectedRegion = regions.firstOrNull { it.regionName == area }
                    ?: LibraryStudyRegionItem(0, area)
                dateState.selectedSeatNames = candidates
                showKnownSeatEditor = false
            },
            onDismiss = { showKnownSeatEditor = false }
        )
    }
}
