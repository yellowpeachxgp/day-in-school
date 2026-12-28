package cn.edu.haut.campus.feature.today

import androidx.lifecycle.ViewModel
import cn.edu.haut.campus.core.model.Term
import cn.edu.haut.campus.feature.today.state.withTerms
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import cn.edu.haut.campus.core.database.CampusRepository
import cn.edu.haut.campus.core.database.withHomeCardWipeState
import cn.edu.haut.campus.core.database.ParcelSyncStatus
import cn.edu.haut.campus.core.database.StationPickup
import cn.edu.haut.campus.core.database.refreshParcels
import cn.edu.haut.campus.core.database.LibraryBookingPlanEntity
import cn.edu.haut.campus.core.database.LibraryDelegationState
import cn.edu.haut.campus.core.domain.ReminderPlanner
import cn.edu.haut.campus.core.model.HAUT_ZONE_ID
import cn.edu.haut.campus.core.model.ReminderEventOverride
import cn.edu.haut.campus.core.model.ReminderKind
import cn.edu.haut.campus.core.model.SnoozeOutcome
import cn.edu.haut.campus.core.model.TimelineOccurrenceState
import cn.edu.haut.campus.core.reminder.ReminderCoordinator
import cn.edu.haut.campus.feature.today.state.TodayUiAction
import cn.edu.haut.campus.feature.today.state.TodayUiEffect
import cn.edu.haut.campus.feature.today.state.TodayUiState
import cn.edu.haut.campus.feature.today.state.TodayWriteCompletion
import cn.edu.haut.campus.feature.today.state.TodayWriteKind
import cn.edu.haut.campus.feature.today.state.TodayWriteOperation
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private val TODAY_FEEDBACK_TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

internal fun todayClassEventKey(termId: String, occurrenceId: String): String =
    "CLASS:" + termId + ":" + occurrenceId

/** 聚合今日页 Repository Flow，并把仓库/提醒写操作集中在一个可测试边界。 */
class TodayViewModel internal constructor(
    private val repository: CampusRepository,
    private val reminderCoordinator: ReminderCoordinator,
    private val writeExecutor: TodayWriteExecutor,
    timelineProjectionFactory: (CoroutineScope, Flow<Term?>) -> TodayTimelineProjection = { projectionScope, viewedTerm ->
        repositoryTodayTimelineProjection(repository, projectionScope, viewedTerm)
    }
) : ViewModel() {
    private class SessionMismatchCancellationException :
        CancellationException("今日页 ViewModel 所属账号会话已不是当前会话")

    private val expectedProfileId: String = repository.profileId
    private val expectedSessionGeneration: Long? = repository.sessionGeneration
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val refreshingParcels = AtomicBoolean(false)
    private val writeSequence = AtomicLong(0L)
    private val layoutAttempt = AtomicLong(0L)

    private val layoutSession = repository.sessionIdentity
    private val _uiState = MutableStateFlow(TodayUiState(layoutSession = layoutSession))
    val uiState = _uiState.asStateFlow()

    private val _effects = MutableSharedFlow<TodayUiEffect>(extraBufferCapacity = 32)
    val effects = _effects.asSharedFlow()

    init {
        val viewedTerm = uiState.map { it.currentTerm }.distinctUntilChanged()
        collect(timelineProjectionFactory(scope, viewedTerm).observeSnapshots()) { value ->
            _uiState.update { state ->
                if (state.currentTerm == value.term) state.copy(timelineEvents = value.events) else state
            }
        }
        collect(repository.termRepository.termsFlow) { value -> _uiState.update { it.withTerms(value) } }
        collect(repository.termRepository.termContextFlow) { context ->
            _uiState.update { it.copy(lockedTermId = context.viewingTermId.takeIf { context.isLockedByUser }) }
        }
        collect(repository.timetableRepository.coursesFlow) { value -> _uiState.update { it.copy(courses = value) } }
        collect(repository.timetableRepository.rulesFlow) { value -> _uiState.update { it.copy(scheduleRules = value) } }
        collect(repository.termRepository.periodTimesFlow) { value -> _uiState.update { it.copy(periodTimes = value) } }
        collect(repository.termRepository.calendarOverridesFlow) { value -> _uiState.update { it.copy(calendarOverrides = value) } }
        collect(repository.timetableRepository.occurrenceOverridesFlow) { value -> _uiState.update { it.copy(occurrenceOverrides = value) } }
        collect(repository.timetableRepository.legacyRestoreReviewTargetsFlow) { value ->
            _uiState.update { it.copy(pendingLegacyRestoreTargets = value) }
        }
        collect(repository.timetableRepository.buildingsFlow) { value -> _uiState.update { it.copy(buildings = value) } }
        collect(repository.examRepository.examSchedulesFlow) { value -> _uiState.update { it.copy(examSchedules = value) } }
        collect(repository.timetableRepository.unscheduledCoursesFlow) { value -> _uiState.update { it.copy(unscheduledCourses = value) } }
        observePreferences()
        collect(repository.campusServicesRepository.activeFocusSessionFlow) { value -> _uiState.update { it.copy(activeFocusSession = value) } }
        collect(repository.campusServicesRepository.completedFocusSessionsFlow) { value -> _uiState.update { it.copy(completedFocusSessions = value) } }
        collect(repository.campusServicesRepository.utilityOnlineRoomsFlow) { value -> _uiState.update { it.copy(onlineRooms = value) } }
        collect(repository.campusServicesRepository.utilityMetersFlow) { value -> _uiState.update { it.copy(utilityMeters = value) } }
        collect(repository.campusServicesRepository.utilityReadingsFlow) { value -> _uiState.update { it.copy(utilityReadings = value) } }
        collect(repository.parcelHubRepository.parcelItemsFlow) { value -> _uiState.update { it.copy(parcelItems = value) } }
        collect(repository.libraryBookingPlanRepository.libraryBookingPlansFlow) { value -> _uiState.update { it.copy(bookingPlans = value) } }
        collect(repository.campusServicesRepository.activeReminderTasksFlow) { value -> _uiState.update { it.copy(activeReminderTasks = value) } }
        collect(repository.campusServicesRepository.reminderEventOverridesFlow) { value -> _uiState.update { it.copy(reminderOverrides = value) } }
    }

    private fun observePreferences() {
        val source = repository.campusServicesRepository.preferencesFlow.withHomeCardWipeState(repository.profileDataWiper)
        val flow = source.catch { failure ->
            if (failure is CancellationException || failure !is Exception) throw failure
            if (isCurrentSession()) {
                _uiState.update {
                    it.copy(
                        preferencesLoaded = false,
                        layoutWipeState = null,
                        preferencesReadFailed = true,
                        preferencesReadEpoch = it.preferencesReadEpoch + 1
                    )
                }
            }
        }
        collect(flow) { frame ->
            _uiState.update {
                if (frame == null) it.copy(preferencesLoaded = false, layoutWipeState = null)
                else it.copy(prefs = frame.first, preferencesLoaded = true, preferencesReadFailed = false, layoutWipeState = frame.second)
            }
        }
    }

    fun onAction(action: TodayUiAction) {
        if (!isCurrentSession()) return
        when (action) {
            TodayUiAction.SyncAcademic -> syncAcademic()
            TodayUiAction.DismissDynamicSyncBanner -> _uiState.update { it.copy(dynamicSyncBanner = null) }
            TodayUiAction.OpenImporter -> emit(TodayUiEffect.NavigateToImporter)
            TodayUiAction.OpenSettings -> emit(TodayUiEffect.NavigateToSettings)
            is TodayUiAction.OpenMapRoom -> emit(TodayUiEffect.NavigateToMapWithRoom(action.room))
            TodayUiAction.OpenFocus -> emit(TodayUiEffect.NavigateToFocus)
            TodayUiAction.OpenElectricity -> emit(TodayUiEffect.NavigateToElectricity)
            TodayUiAction.OpenLibraryCatalog -> emit(TodayUiEffect.NavigateToLibraryCatalog)
            TodayUiAction.OpenLibrarySeats -> emit(TodayUiEffect.NavigateToLibrarySeats)
            TodayUiAction.OpenEmptyClassrooms -> emit(TodayUiEffect.NavigateToEmptyClassrooms)
            TodayUiAction.OpenCommunity -> emit(TodayUiEffect.NavigateToCommunity)
            TodayUiAction.OpenCompetitions -> emit(TodayUiEffect.NavigateToCompetitions)
            TodayUiAction.OpenMoments -> emit(TodayUiEffect.NavigateToMoments)
            TodayUiAction.OpenParcelHub -> emit(TodayUiEffect.NavigateToParcelHub)
            TodayUiAction.OpenGrades -> emit(TodayUiEffect.NavigateToGrades)
            TodayUiAction.OpenTimetable -> emit(TodayUiEffect.NavigateToTimetable)
            is TodayUiAction.MarkParcelPickedUp -> launchOperation {
                val result = repository.parcelHubRepository.markParcelPickedUp(action.parcelId)
                ensureSessionCurrent()
                if (result.updatedCount > 0) emit(TodayUiEffect.RefreshWidgets)
                _uiState.update {
                    it.copy(dynamicSyncBanner = if (result.updatedCount > 0) "已标记取件 1 件，可在快递中心撤销" else "包裹状态已变化，跳过 1 件")
                }
            }
            is TodayUiAction.MarkStationParcelsPickedUp -> {
                // 今日卡片每站最多展示四件。仅转交候选列表，交由快递中心逐件确认。
                val selection = StationPickup.fromVisible(action.stationName, _uiState.value.parcelItems, limit = 4)
                repository.parcelHubRepository.requestPickupConfirmation(selection)
                emit(TodayUiEffect.NavigateToParcelHub)
            }
            TodayUiAction.SyncParcels -> launchOperation {
                if (!refreshingParcels.compareAndSet(false, true)) return@launchOperation
                try {
                    _uiState.update { it.copy(dynamicSyncBanner = "正在同步快递…") }
                    val results = repository.refreshParcels()
                    ensureSessionCurrent()
                    if (results.any { it.status == ParcelSyncStatus.SUCCESS }) emit(TodayUiEffect.RefreshWidgets)
                    val message = results.joinToString("\n") { it.summary() }
                    _uiState.update { it.copy(dynamicSyncBanner = message) }
                } finally {
                    refreshingParcels.set(false)
                }
            }
            is TodayUiAction.StopSeatDelegation -> stopSeatDelegation(action.plan)
            TodayUiAction.DismissSeatStopFeedback -> _uiState.update { it.copy(seatStopFeedback = null) }
            TodayUiAction.RetryPreferences -> if (uiState.value.preferencesReadFailed) {
                _uiState.update { it.copy(preferencesReadFailed = false) }
                observePreferences()
            }
            TodayUiAction.CardEditExpired -> {
                if (!isCurrentLayoutSession()) return
                layoutAttempt.incrementAndGet()
                _uiState.update { it.copy(cardLayoutFeedback = "卡片布局已变化，请重新打开编辑") }
            }
            TodayUiAction.DismissCardLayoutFeedback -> {
                if (isCurrentLayoutSession()) _uiState.update { it.copy(cardLayoutFeedback = null) }
            }
            is TodayUiAction.CommitHomeCardLayout -> {
                // 先拒绝其他会话的编辑，不能让迟到的动作抢占新页面正在排队的提交。
                if (action.edit.session !== layoutSession || !isCurrentLayoutSession()) return
                val attempt = layoutAttempt.incrementAndGet()
                val wipe = action.edit.wipe
                // 重开后可能提交相同布局。事务放行前仍须核对点击顺序，已放行的写入继续完成。
                fun current() = isCurrentLayoutSession() && wipe === repository.profileDataWiper.wipeState.value &&
                    action.edit.matches(uiState.value) && attempt == layoutAttempt.get()
                fun finish(message: String?) {
                    _uiState.update {
                        if (attempt == layoutAttempt.get() && isCurrentLayoutSession()) it.copy(cardLayoutFeedback = message)
                        else it
                    }
                }
                val conflict = "卡片布局未保存，原布局已失效，请重新打开编辑"
                if (wipe == null || !current()) return finish(conflict)
                launchOperation {
                    val committed = try {
                        repository.campusServicesRepository.commitHomeCardLayout(
                            wipe, action.edit.expected, action.replacement, ::current
                        )
                    } catch (_: java.io.IOException) {
                        return@launchOperation finish("卡片布局未保存，请重新打开编辑后重试")
                    }
                    finish(if (committed) null else conflict)
                }
            }
            is TodayUiAction.SetMealRecommendEnabled -> launchOperation {
                repository.campusServicesRepository.setMealRecommendEnabled(action.enabled)
            }
            is TodayUiAction.SaveCanteenDishReview -> launchOperation {
                runCatching {
                    repository.campusServicesRepository.saveCanteenDishReview(
                        canteenBuildingId = action.canteenBuildingId,
                        dishName = action.dishName,
                        stallLocation = action.stallLocation,
                        priceYuan = action.priceYuan,
                        stars = action.stars,
                        tags = action.tags,
                        comment = action.comment
                    )
                }
            }
            is TodayUiAction.DeleteCanteenDishReview -> launchOperation {
                runCatching {
                    repository.campusServicesRepository.deleteCanteenDishReview(action.canteenBuildingId, action.dishName)
                }
            }
            is TodayUiAction.TestMealRecommendation -> launchOperation {
                val ok = runCatching {
                    reminderCoordinator.triggerTestMealRecommendation(action.shuffleOffset)
                }.getOrDefault(false)
                ensureSessionCurrent()
                _uiState.update {
                    it.copy(
                        dynamicSyncBanner = if (ok) "已发送下课食堂推荐通知" else "请先在系统设置中开启通知权限"
                    )
                }
            }
            is TodayUiAction.RestoreCanceledOccurrence -> restoreCanceledOccurrence(action)
            is TodayUiAction.DeleteLegacyOccurrenceOverride -> launchDurableOperation(
                kind = TodayWriteKind.DeleteLegacyOccurrenceOverride,
                operationToken = action.writeToken,
                write = {
                    repository.timetableRepository.deleteOccurrenceOverride(action.overrideId)
                    repository.timetableRepository.removeLegacyRestoreReviewTarget(action.overrideId)
                },
                onSuccess = {
                    _uiState.update { state ->
                        state.copy(
                            pendingLegacyRestoreTargets = state.pendingLegacyRestoreTargets.filterNot { it.id == action.overrideId }
                        )
                    }
                }
            )
            TodayUiAction.ClearLegacyRestoreTargets -> clearLegacyRestoreTargetsDurably()
            is TodayUiAction.ConsumeWriteCompletion -> _uiState.update { state ->
                state.copy(writeCompletions = state.writeCompletions - action.token)
            }
            is TodayUiAction.SelectCurrentTerm -> {
                // 沿用对话框的完成令牌，但不进入写入队列，不改全局学期、提醒或组件。
                val id = writeSequence.incrementAndGet()
                _uiState.update { state ->
                    val exists = state.terms.any { it.id == action.termId }
                    val next = if (exists) state.withTerms(state.terms, action.termId) else state
                    val token = action.writeToken ?: return@update next
                    val completion = TodayWriteCompletion(
                        id, TodayWriteKind.SelectCurrentTerm, token,
                        if (exists) null else "学期已变化，请重新选择"
                    )
                    next.copy(writeCompletions = next.writeCompletions + (token to completion))
                }
            }
            is TodayUiAction.LoadSnoozeOptions -> launchOperation {
                loadSnoozeOptions(action.detailState, action.termId, freshDialogLoad = action.freshDialogLoad)
            }
            is TodayUiAction.ToggleCourseReminder -> launchOperation {
                val occ = action.detailState.occurrence
                val courseScopeKey = "COURSE:" + occ.courseId
                if (action.nextEnabled && !_uiState.value.prefs.reminderConfig.enabled) {
                    repository.campusServicesRepository.updateReminderGlobalConfig { it.copy(enabled = true) }
                }
                repository.campusServicesRepository.upsertReminderEventOverride(
                    ReminderEventOverride(
                        eventScopeKey = courseScopeKey,
                        enabledOverride = action.nextEnabled,
                        leadMinutesOverride = action.leadMinutesOverride,
                        maxSnoozesOverride = action.maxSnoozesOverride,
                        updatedAtEpochMs = System.currentTimeMillis()
                    )
                )
                ensureSessionCurrent()
                updateCourseReminderFeedback(
                    detailState = action.detailState,
                    termId = action.termId,
                    feedback = if (action.nextEnabled) "已开启提醒" else "已关闭提醒"
                )
                loadSnoozeOptions(action.detailState, action.termId, freshDialogLoad = false)
            }
            is TodayUiAction.SetCourseReminderLead -> launchOperation {
                val occ = action.detailState.occurrence
                repository.campusServicesRepository.upsertReminderEventOverride(
                    ReminderEventOverride(
                        eventScopeKey = "COURSE:" + occ.courseId,
                        enabledOverride = true,
                        leadMinutesOverride = action.leadMinutes,
                        maxSnoozesOverride = action.maxSnoozesOverride,
                        updatedAtEpochMs = System.currentTimeMillis()
                    )
                )
                ensureSessionCurrent()
                updateCourseReminderFeedback(
                    detailState = action.detailState,
                    termId = action.termId,
                    feedback = "已设为课前 " + action.leadMinutes + " 分钟提醒"
                )
                loadSnoozeOptions(action.detailState, action.termId, freshDialogLoad = false)
            }
            is TodayUiAction.SnoozeCourseReminder -> launchOperation {
                val event = ReminderPlanner.projectClassOccurrenceToEvent(action.termId, action.detailState.occurrence)
                val outcome = reminderCoordinator.snoozeEventFromUi(
                    event = event,
                    kind = ReminderKind.CLASS_BEFORE,
                    choice = action.choice,
                    now = Instant.now()
                )
                ensureSessionCurrent()
                val feedback = when (outcome) {
                    is SnoozeOutcome.Accepted -> {
                        val t = outcome.triggerAt.atZone(HAUT_ZONE_ID).toLocalTime().format(TODAY_FEEDBACK_TIME_FMT)
                        "将在 " + t + " 再次提醒"
                    }
                    is SnoozeOutcome.AcceptedPendingRepair -> "已设置稍后提醒"
                    is SnoozeOutcome.Rejected -> outcome.reason.userMessage
                    SnoozeOutcome.EventChanged -> "课程时间已变更，请刷新后重试"
                    SnoozeOutcome.ConcurrentlyHandled -> "提醒已更新"
                    SnoozeOutcome.NotFound -> "未找到提醒"
                    SnoozeOutcome.InternalError -> "设置失败"
                }
                updateCourseReminderFeedback(action.detailState, action.termId, feedback)
                loadSnoozeOptions(action.detailState, action.termId, freshDialogLoad = false)
            }
            is TodayUiAction.ChangeRoomOnce -> launchDurableOperation(
                kind = TodayWriteKind.ChangeRoomOnce,
                operationToken = action.writeToken,
                write = {
                    val occ = action.detailState.occurrence
                    require(action.room.isNotBlank() && occ.startPeriod in 1..12 && occ.endPeriod in occ.startPeriod..12) {
                        "请核对教室和节次"
                    }
                    val timetable = repository.timetableRepository
                    val rules = timetable.rulesFlow.first()
                    require(occ.mergedRuleIds.isNotEmpty() && occ.mergedRuleIds.all { id ->
                        rules.any { it.id == id && it.termId == action.termId && it.courseId == occ.courseId }
                    }) { "课程已变化，请重新选择" }
                    timetable.saveSingleDayOccurrenceEdit(
                        occ, action.termId, occ.startPeriod, occ.endPeriod, action.room.trim()
                    )
                }
            )
            is TodayUiAction.CancelClassOccurrence -> launchDurableOperation(
                kind = TodayWriteKind.CancelClassOccurrence,
                operationToken = action.writeToken,
                write = {
                    repository.timetableRepository.cancelClassOccurrenceOnDate(
                        occ = action.detailState.occurrence,
                        termId = action.termId,
                        reason = "单次停课"
                    )
                },
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            dynamicSyncBanner = "已将「" + action.detailState.occurrence.courseName +
                                "」设为单次停课，可在课表卡底部点击「恢复上课」撤销"
                        )
                    }
                }
            )
        }
    }

    @Synchronized
    private fun stopSeatDelegation(plan: LibraryBookingPlanEntity) {
        if (_uiState.value.stoppingSeatPlanId != null) return
        val notSent = "停止请求未发出，请核对账号和预约计划"
        val unknown = "停止结果待查，请到选座页核实，请勿重复提交"
        if (plan !in _uiState.value.bookingPlans ||
            plan.status !in setOf("ARMED", "PRECHECK_OK", "FINAL_CHECK_OK", "EXECUTING", "NEEDS_RECONFIRMATION")
        ) {
            _uiState.update { it.copy(seatStopFeedback = notSent) }
            return
        }
        _uiState.update { it.copy(stoppingSeatPlanId = plan.id, seatStopFeedback = null) }
        launchOperation {
            val feedback = try {
                val result = repository.libraryBookingExecutionEngine.stopBookingDelegation(plan)
                val latest = result.plan
                when (result.state) {
                    LibraryDelegationState.NOT_SENT -> notSent
                    LibraryDelegationState.PROCESSING -> "云端任务处理中，请到选座页核实停止结果"
                    LibraryDelegationState.RESULT_UNKNOWN -> when (latest?.status) {
                        "CANCEL_RESULT_UNKNOWN" -> "退座结果待查，请到选座页核实"
                        "CONFIRMED" -> if (latest.externalBookingId?.startsWith("haut_mock_") == true) {
                            "模拟预约已确认，后续委托是否停止仍待查"
                        } else "预约已确认，后续委托是否停止仍待查"
                        else -> unknown
                    }
                    LibraryDelegationState.STOPPED -> when {
                        latest == null || latest.id != plan.id -> unknown
                        latest.externalBookingId?.startsWith("haut_mock_") == true -> "模拟委托已停止"
                        latest.status == "DELEGATION_STOPPED_SCHOOL_CONFIRMED" -> "委托已停止，学校已确认预约，未发起退座"
                        latest.status == "SCHOOL_CANCELLED" -> "已查到原预约的学校退座回执"
                        latest.status == "CANCELLED" -> "委托已停止，未发起学校退座"
                        else -> unknown
                    }
                }
            } catch (_: Exception) {
                currentCoroutineContext().ensureActive()
                unknown
            }
            ensureSessionCurrent()
            _uiState.update { it.copy(stoppingSeatPlanId = null, seatStopFeedback = feedback) }
        }
    }

    private fun syncAcademic() {
        if (_uiState.value.isDynamicSyncing) return
        launchOperation {
            _uiState.update { it.copy(isDynamicSyncing = true, dynamicSyncBanner = "正在同步…") }
            val result = repository.syncOrchestrator.performDynamicAcademicSync(force = true)
            ensureSessionCurrent()
            _uiState.update { it.copy(isDynamicSyncing = false) }
            if (result == null) {
                _uiState.update { it.copy(dynamicSyncBanner = null) }
                emit(TodayUiEffect.NavigateToImporter)
            } else {
                result.onSuccess {
                    emit(TodayUiEffect.RefreshWidgets)
                    val terms = repository.termRepository.termsFlow.first()
                    val rules = repository.timetableRepository.rulesFlow.first()
                    val exams = repository.examRepository.examSchedulesFlow.first()
                    ensureSessionCurrent()
                    _uiState.update { old ->
                        val next = old.withTerms(terms)
                        val viewed = next.currentTerm
                        val count = rules.filter { it.termId == viewed?.id }.distinctBy { it.courseId }.size
                        val examCount = exams.count { it.termId == viewed?.id }
                        next.copy(dynamicSyncBanner = if (viewed == null) "同步结束，暂无可查看的学期" else {
                            "同步结束时查看 ${viewed.displayName} · $count 门课、$examCount 场考试"
                        })
                    }
                }.onFailure {
                    _uiState.update {
                        it.copy(dynamicSyncBanner = "同步未完成，请检查网络或重新导入。")
                    }
                }
            }
        }
    }

    private fun restoreCanceledOccurrence(action: TodayUiAction.RestoreCanceledOccurrence) {
        val clickTermId = action.termId
        if (clickTermId == null) {
            rejectDurableOperation(
                kind = TodayWriteKind.RestoreCanceledOccurrence,
                operationToken = action.writeToken,
                message = "当前学期尚未就绪，恢复未执行"
            )
            return
        }
        val snapshotOverrides = action.occurrenceOverrides
        val clickedRow = action.overrideId?.let { oid ->
            snapshotOverrides.firstOrNull { it.id == oid }
        }
        val command = when {
            action.undoAdjustment && clickedRow != null && !clickedRow.moveId.isNullOrBlank() -> {
                val move = requireNotNull(clickedRow.moveId)
                CampusRepository.RestoreCommand(
                    commandId = UUID.randomUUID().toString(),
                    accountProfileId = repository.profileId,
                    termId = clickTermId,
                    intent = CampusRepository.RestoreIntent.UNDO_MOVES,
                    selectedMoves = listOf(CampusRepository.SelectedMove(
                        moveId = move,
                        expectedMembers = snapshotOverrides.filter { it.termId == clickTermId && it.moveId == move }
                            .map { CampusRepository.RowIdentity(it.id, it.mutationToken) }
                    ))
                )
            }
            action.overrideId != null && clickedRow == null -> CampusRepository.RestoreCommand(
                commandId = UUID.randomUUID().toString(),
                accountProfileId = repository.profileId,
                termId = clickTermId,
                intent = CampusRepository.RestoreIntent.RESTORE_SELECTION
            )
            clickedRow != null && clickedRow.courseRuleId == null -> CampusRepository.RestoreCommand(
                commandId = UUID.randomUUID().toString(),
                accountProfileId = repository.profileId,
                termId = clickTermId,
                intent = CampusRepository.RestoreIntent.UNPAUSE,
                selectedRows = listOf(
                    CampusRepository.SelectedOverride(
                        id = clickedRow.id,
                        mutationToken = clickedRow.mutationToken,
                        ruleId = null,
                        dateIso = clickedRow.date.toString(),
                        expectedMove = clickedRow.moveId
                            ?.takeIf { it.isNotBlank() }
                            ?.let { CampusRepository.ExpectedMove.Move(it) }
                            ?: CampusRepository.ExpectedMove.NoMove,
                        role = clickedRow.moveRole
                    )
                )
            )
            else -> {
                val hitRows = snapshotOverrides.filter {
                    it.termId == clickTermId && it.courseRuleId != null && it.date == action.date &&
                        if (action.undoAdjustment) {
                            clickedRow != null && clickedRow.courseRuleId != null && it.moveId.isNullOrBlank() &&
                                (it.id == clickedRow.id || it.reason == "MERGED_INTO:${clickedRow.courseRuleId}")
                        } else {
                            it.courseRuleId in action.mergedRuleIds && it.canceled
                        }
                }
                CampusRepository.RestoreCommand(
                    commandId = UUID.randomUUID().toString(),
                    accountProfileId = repository.profileId,
                    termId = clickTermId,
                    intent = CampusRepository.RestoreIntent.RESTORE_SELECTION,
                    selectedRows = hitRows
                        .filter { it.moveId.isNullOrBlank() }
                        .map {
                            CampusRepository.SelectedOverride(
                                id = it.id,
                                mutationToken = it.mutationToken,
                                ruleId = it.courseRuleId,
                                dateIso = it.date.toString(),
                                expectedMove = CampusRepository.ExpectedMove.NoMove,
                                role = it.moveRole
                            )
                        },
                    selectedMoves = hitRows
                        .mapNotNull { it.moveId?.takeIf { move -> move.isNotBlank() } }
                        .distinct()
                        .map { moveId ->
                            CampusRepository.SelectedMove(
                                moveId = moveId,
                                expectedMembers = snapshotOverrides
                                    .filter { it.termId == clickTermId && it.moveId == moveId }
                                    .map { CampusRepository.RowIdentity(it.id, it.mutationToken) }
                            )
                        }
                )
            }
        }
        launchDurableOperation(
            kind = TodayWriteKind.RestoreCanceledOccurrence,
            operationToken = action.writeToken,
            write = {
                val restoreResult = repository.timetableRepository.executeRestoreCommand(command)
                if (restoreResult.status == CampusRepository.OccurrenceCommandStatus.APPLIED &&
                    restoreResult.legacyReviewRequired
                ) {
                    // 完成 journal 与 durable write 同 job 持久化：owner/ViewModel 销毁后仍能重建核对框。
                    repository.timetableRepository.appendLegacyRestoreReviewTargets(
                        restoreResult.legacyAmbiguousTargets
                    )
                }
                restoreResult
            },
            onSuccess = { restoreResult ->
                // 核对列表只以持久 journal + Room 当前行的组合 flow 为真源，避免并发改动后展示陈旧候选。
                val banner = when (restoreResult.status) {
                    CampusRepository.OccurrenceCommandStatus.APPLIED ->
                        if (restoreResult.legacyReviewRequired) {
                            "已恢复「" + action.courseName + "」，检测到可能关联的旧版调入记录，请核对"
                        } else {
                            "已恢复「" + action.courseName + "」原排课"
                        }
                    CampusRepository.OccurrenceCommandStatus.CONFLICT ->
                        "「" + action.courseName + "」记录已变化，未修改，请刷新后重新选择"
                    CampusRepository.OccurrenceCommandStatus.NO_CHANGE ->
                        "「" + action.courseName + "」已是上课状态"
                }
                _uiState.update { it.copy(dynamicSyncBanner = banner) }
            }
        )
    }

    private suspend fun loadSnoozeOptions(
        detailState: TimelineOccurrenceState,
        termId: String,
        freshDialogLoad: Boolean
    ) {
        val event = ReminderPlanner.projectClassOccurrenceToEvent(termId, detailState.occurrence)
        if (freshDialogLoad) {
            _uiState.update {
                it.copy(
                    snoozeOptionsEventKey = null,
                    snoozeOptions = emptyList(),
                    courseReminderFeedbackEventKey = null,
                    courseReminderFeedback = null
                )
            }
        }
        val options = reminderCoordinator.evaluateSnoozeOptionsForEvent(
            event = event,
            kind = ReminderKind.CLASS_BEFORE,
            now = Instant.now()
        )
        ensureSessionCurrent()
        val eventKey = todayClassEventKey(termId, detailState.occurrence.occurrenceId)
        _uiState.update { state ->
            state.copy(
                snoozeOptionsEventKey = eventKey,
                snoozeOptions = options,
                courseReminderFeedbackEventKey = if (freshDialogLoad) {
                    null
                } else {
                    state.courseReminderFeedbackEventKey
                },
                courseReminderFeedback = if (freshDialogLoad) {
                    null
                } else {
                    state.courseReminderFeedback
                }
            )
        }
    }

    private fun updateCourseReminderFeedback(
        detailState: TimelineOccurrenceState,
        termId: String,
        feedback: String
    ) {
        val eventKey = todayClassEventKey(termId, detailState.occurrence.occurrenceId)
        _uiState.update {
            it.copy(
                courseReminderFeedbackEventKey = eventKey,
                courseReminderFeedback = feedback
            )
        }
    }

    /**
     * 把用户写先交给不受组合生命周期限制的耐用执行器，再把完成/失败序列化回 UiState。
     * 成功后的 Android 小组件刷新由 Route 注入的执行器完成；即使此时页面已经离场也不会漏刷。
     */
    private fun <T : Any> launchDurableOperation(
        kind: TodayWriteKind,
        operationToken: String?,
        write: suspend () -> T,
        onSuccess: (T) -> Unit = {}
    ) {
        val generation = expectedSessionGeneration
        if (generation == null || !isCurrentSession()) return
        val id = writeSequence.incrementAndGet()
        val operation = TodayWriteOperation(
            id = id,
            kind = kind,
            token = operationToken?.takeIf { it.isNotBlank() } ?: "viewmodel-write-" + id
        )
        val alreadyKnown = _uiState.value.pendingWrites.any { it.token == operation.token } ||
            _uiState.value.writeCompletions.containsKey(operation.token)
        if (alreadyKnown) return
        _uiState.update { state ->
            state.copy(
                pendingWrites = state.pendingWrites + operation,
                writeCompletions = state.writeCompletions - operation.token
            )
        }
        val job = writeExecutor.enqueue(
            profileId = expectedProfileId,
            sessionGeneration = generation,
            write = write,
            onComplete = { result ->
                if (!isCurrentSession()) return@enqueue
                val failure = result.exceptionOrNull()
                val completion = TodayWriteCompletion(
                    id = operation.id,
                    kind = kind,
                    token = operation.token,
                    errorMessage = failure?.let { writeErrorMessage(it) }
                )
                _uiState.update { state ->
                    state.copy(
                        pendingWrites = state.pendingWrites.filterNot { it.id == operation.id },
                        writeCompletions = state.writeCompletions + (operation.token to completion)
                    )
                }
                result.onSuccess { value -> onSuccess(value) }
            }
        )
        if (job == null) {
            publishDurableFailure(
                operation = operation,
                message = "账号会话尚未就绪，写入未执行"
            )
        }
    }

    /**
     * 「保留待核对」是对 journal 的确认清理，不展示完成 token；仍必须经耐用写边界，
     * 避免用户点击后立刻离场导致清理丢失、下次重建又误报同一批候选。
     */
    private fun clearLegacyRestoreTargetsDurably() {
        val generation = expectedSessionGeneration
        if (generation == null || !isCurrentSession()) return
        writeExecutor.enqueue(
            profileId = expectedProfileId,
            sessionGeneration = generation,
            write = { repository.timetableRepository.clearLegacyRestoreReviewTargets() },
            onComplete = {}
        )
    }

    private fun rejectDurableOperation(
        kind: TodayWriteKind,
        operationToken: String?,
        message: String
    ) {
        val id = writeSequence.incrementAndGet()
        val operation = TodayWriteOperation(
            id = id,
            kind = kind,
            token = operationToken?.takeIf { it.isNotBlank() } ?: "viewmodel-write-" + id
        )
        publishDurableFailure(operation, message)
    }

    private fun publishDurableFailure(
        operation: TodayWriteOperation,
        message: String
    ) {
        val completion = TodayWriteCompletion(
            id = operation.id,
            kind = operation.kind,
            token = operation.token,
            errorMessage = message
        )
        _uiState.update { state ->
            state.copy(
                pendingWrites = state.pendingWrites.filterNot { it.id == operation.id },
                writeCompletions = state.writeCompletions + (operation.token to completion)
            )
        }
    }

    private fun writeErrorMessage(error: Throwable): String =
        error.message?.takeIf { it.isNotBlank() } ?: "写入失败，请重试"

    private fun <T> collect(flow: Flow<T>, update: (T) -> Unit) {
        scope.launch {
            if (!isCurrentSession()) return@launch
            flow.collect { value ->
                ensureSessionCurrent()
                update(value)
                ensureSessionCurrent()
            }
        }
    }

    private fun launchOperation(block: suspend () -> Unit) {
        scope.launch {
            ensureSessionCurrent()
            block()
            ensureSessionCurrent()
        }
    }

    private fun isCurrentLayoutSession(): Boolean =
        layoutSession != null && isCurrentSession() && repository.sessionIdentity === layoutSession

    private fun isCurrentSession(): Boolean =
        expectedSessionGeneration != null &&
            repository.isSessionActive &&
            repository.profileId == expectedProfileId &&
            repository.sessionGeneration == expectedSessionGeneration

    private fun ensureSessionCurrent() {
        if (!isCurrentSession()) {
            val cancellation = SessionMismatchCancellationException()
            scope.cancel(cancellation)
            throw cancellation
        }
    }

    private fun emit(effect: TodayUiEffect) {
        check(_effects.tryEmit(effect)) { "今日页事件缓冲已满" }
    }

    override fun onCleared() {
        scope.cancel()
    }
}
